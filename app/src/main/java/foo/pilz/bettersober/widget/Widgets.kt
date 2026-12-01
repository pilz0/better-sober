package foo.pilz.bettersober.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import foo.pilz.bettersober.MainActivity
import foo.pilz.bettersober.data.Library
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.data.room.AppDatabase
import foo.pilz.bettersober.data.room.Tracker
import foo.pilz.bettersober.domain.DAY
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetStorage {
  fun database(): AppDatabase
}

fun storage(context: Context): AppDatabase =
    EntryPointAccessors.fromApplication(context, WidgetStorage::class.java).database()

enum class WidgetType {
  SINGLE,
  MULTI,
  MOTIVATION,
}

private const val PRIVATE_MESSAGE = "Open for a private check-in"

@OptIn(ExperimentalCoroutinesApi::class)
internal fun widgetMessages(
    type: WidgetType,
    preferences: Flow<Map<String, String>>,
    trackers: Flow<List<Tracker>>,
    quote: () -> String,
): Flow<String> = preferences.flatMapLatest { prefs ->
  when {
    !prefs["pin"].isNullOrEmpty() || prefs["discreet"] == "On" -> flowOf(PRIVATE_MESSAGE)
    type == WidgetType.MOTIVATION -> flowOf(quote())
    else ->
        trackers.map { rows ->
          val selected = rows.firstOrNull { it.id == prefs["selected"] } ?: rows.firstOrNull()
          val shown = if (type == WidgetType.SINGLE) listOfNotNull(selected) else rows.take(4)
          shown
              .joinToString("\n") {
                "${it.name} · ${((Instant.now().epochSecond - it.since) / DAY).coerceAtLeast(0)}d"
              }
              .ifEmpty { "Start your first tracker" }
        }
  }
}

open class JournalWidget(private val type: WidgetType) : GlanceAppWidget() {
  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val messages =
        widgetMessages(
            type,
            UserPreferences.observe(context),
            flow { emitAll(storage(context).trackers().observeTrackers()) },
        ) {
          Library(context).quotes.let {
            it[Math.floorMod(LocalDate.now().toEpochDay(), it.size)].text
          }
        }
    val initial = messages.first()
    provideContent {
      val message by produceState(initial, messages) { messages.collect { value = it } }
      Column(
          GlanceModifier.fillMaxSize()
              .background(Color(0xffdcebe1))
              .padding(12.dp)
              .clickable(actionStartActivity<MainActivity>())
      ) {
        Text("Better Sober")
        Text(message)
      }
    }
  }
}

class SingleWidget : JournalWidget(WidgetType.SINGLE)

class SingleReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget = singleWidget
}

class MultiWidget : JournalWidget(WidgetType.MULTI)

class MultiReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget = multiWidget
}

class MotivationWidget : JournalWidget(WidgetType.MOTIVATION)

class MotivationReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget = motivationWidget
}

private val singleWidget = SingleWidget()
private val multiWidget = MultiWidget()
private val motivationWidget = MotivationWidget()
private val allWidgets = listOf(singleWidget, multiWidget, motivationWidget)

suspend fun refreshWidgets(context: Context) {
  allWidgets.forEach { it.updateAll(context) }
}
