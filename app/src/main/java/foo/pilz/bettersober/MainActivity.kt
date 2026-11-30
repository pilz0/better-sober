package foo.pilz.bettersober

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import foo.pilz.bettersober.data.Library
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.domain.PinHasher
import foo.pilz.bettersober.privacy.BiometricAuthManager
import foo.pilz.bettersober.ui.Action
import foo.pilz.bettersober.ui.AddReason
import foo.pilz.bettersober.ui.CalendarTab
import foo.pilz.bettersober.ui.CheckIn
import foo.pilz.bettersober.ui.Dashboard
import foo.pilz.bettersober.ui.Field
import foo.pilz.bettersober.ui.Heading
import foo.pilz.bettersober.ui.Journal
import foo.pilz.bettersober.ui.LocalJournalVisible
import foo.pilz.bettersober.ui.Milestones
import foo.pilz.bettersober.ui.Onboard
import foo.pilz.bettersober.ui.Reset
import foo.pilz.bettersober.ui.RestorePage
import foo.pilz.bettersober.ui.Settings
import foo.pilz.bettersober.ui.Summary
import foo.pilz.bettersober.ui.Toolkit
import foo.pilz.bettersober.ui.UrgeForm
import foo.pilz.bettersober.ui.Workbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
  private var unlockedPin by mutableStateOf<String?>(null)

  private var lockGeneration = 0L

  internal fun beginUnlock(pinRecord: String): () -> Unit {
    val generation = lockGeneration
    return {
      if (generation == lockGeneration && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
          unlockedPin = pinRecord
    }
  }

  override fun onStop() {
    lockGeneration++
    unlockedPin = null
    super.onStop()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    enableEdgeToEdge()
    setContent {
      val prefs by
          remember { UserPreferences.observe(this) }
              .collectAsStateWithLifecycle(initialValue = null)
      prefs?.let { p ->
        SoberTheme(p) {
          val visible = p["pin"].isNullOrEmpty() || p["pin"] == unlockedPin
          var started by remember { mutableStateOf(false) }
          LaunchedEffect(visible) { if (visible) started = true }
          Box {
            if (visible || started) {
              Layout(
                  content = {
                    CompositionLocalProvider(LocalJournalVisible provides visible) {
                      Home(this@MainActivity, p, intent.getStringExtra("route"))
                    }
                  }
              ) { children, bounds ->
                val child = if (visible) children.singleOrNull()?.measure(bounds) else null
                layout(bounds.maxWidth, bounds.maxHeight) { child?.place(0, 0) }
              }
            }
            if (!visible) Unlock(this@MainActivity, p)
          }
        }
      }
    }
  }
}

@Composable
private fun Unlock(activity: MainActivity, prefs: Map<String, String>) {
  var pin by remember { mutableStateOf("") }
  var status by remember { mutableStateOf("") }
  val scope = rememberCoroutineScope()
  Column(
      Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
      verticalArrangement = Arrangement.Center,
  ) {
    Heading("Private journal")
    Field("PIN", pin, { pin = it }, true)
    Action("Unlock", pin.isNotEmpty()) {
      val unlock = activity.beginUnlock(prefs.getValue("pin"))
      val entered = pin.toCharArray()
      scope.launch {
        val match =
            withContext(Dispatchers.Default) {
              try {
                PinHasher.verify(entered, prefs["pin"].orEmpty())
              } finally {
                entered.fill('0')
              }
            }
        pin = ""
        if (match) unlock() else status = "Check your PIN and try again."
      }
    }
    if (prefs["biometric"] == "On")
        Action("Use biometrics") {
          BiometricAuthManager.authenticate(activity, activity.beginUnlock(prefs.getValue("pin"))) {
            status = it
          }
        }
    Text(status)
  }
}

val accents =
    mapOf(
        "Fern" to Color(0xff316951),
        "Sea" to Color(0xff206678),
        "Plum" to Color(0xff81446a),
        "Clay" to Color(0xff915035),
        "Indigo" to Color(0xff50599c),
    )

@Composable
private fun SoberTheme(p: Map<String, String>, content: @Composable () -> Unit) {
  val dark =
      when (p["theme"]) {
        "Light" -> false
        "Dark",
        "AMOLED" -> true
        else -> isSystemInDarkTheme()
      }
  val accent = accents[p["accent"]] ?: accents.values.first()
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val colors =
      when {
        p["dynamic"] == "On" ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark ->
            darkColorScheme(primary = androidx.compose.ui.graphics.lerp(accent, Color.White, .60f))
        else ->
            lightColorScheme(
                primary = accent,
                surface = Color(0xfffafaf4),
                surfaceContainerLow = Color(0xffedf2ea),
            )
      }
  MaterialTheme(
      colorScheme =
          if (p["theme"] == "AMOLED") colors.copy(background = Color.Black, surface = Color.Black)
          else colors
  ) {
    Surface(Modifier.fillMaxSize(), content = content)
  }
}

private val tabs = listOf("Summary", "Milestones", "Calendar", "Workbook", "Settings")
private val glyphs = listOf("◷", "⚑", "▦", "▤", "⚙")

@Composable
private fun Home(
    activity: MainActivity,
    prefs: Map<String, String>,
    route: String?,
    model: JournalModel = hiltViewModel(),
) {
  val snapshot by model.state.collectAsStateWithLifecycle()
  val data = snapshot ?: return
  var tab by rememberSaveable {
    mutableStateOf(
        when (route) {
          "Milestone" -> "Milestones"
          "Motivation" -> "Workbook"
          else -> "Summary"
        }
    )
  }
  var page by rememberSaveable {
    mutableStateOf(if (route in listOf("Pledge", "Review")) route.orEmpty() else "")
  }
  val library = remember { Library(activity) }
  val j = Journal(activity, rememberCoroutineScope(), model.db, data, prefs, library) { page = it }
  val onboarding = data.trackers.isEmpty() || page == "New tracker"
  BackHandler(LocalJournalVisible.current && page.isNotEmpty()) { page = "" }
  val body: @Composable () -> Unit = {
    key(tab, page, j.tracker?.id) {
      Column(
          Modifier.fillMaxSize()
              .safeDrawingPadding()
              .verticalScroll(rememberScrollState())
              .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (page.isNotEmpty()) Action("‹ Back") { page = "" }
        if (page == "Restore backup") RestorePage(j)
        else if (onboarding) Onboard(j)
        else
            when (page.ifEmpty { tab }) {
              "Summary" -> Summary(j)
              "All trackers" -> Dashboard(j)
              "Review",
              "Pledge" -> CheckIn(j, page, java.time.LocalDate.now())
              "Reset" -> Reset(j)
              "Reason" -> AddReason(j)
              "SOS" -> Toolkit(j)
              "Urge log" -> UrgeForm(j)
              "Milestones" -> Milestones(j)
              "Calendar" -> CalendarTab(j)
              "Workbook" -> Workbook(j, route == "Motivation")
              "Settings" -> Settings(j)
            }
        Spacer(Modifier.height(16.dp))
      }
    }
  }
  if (onboarding || page.isNotEmpty()) body()
  else
      NavigationSuiteScaffold(
          navigationSuiteItems = {
            tabs.forEachIndexed { i, name ->
              item(
                  selected = name == tab,
                  onClick = { tab = name },
                  icon = { Text(glyphs[i]) },
                  label = { Text(name) },
              )
            }
          }
      ) {
        body()
      }
}
