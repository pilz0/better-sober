package foo.pilz.bettersober.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import foo.pilz.bettersober.data.Library
import foo.pilz.bettersober.data.LocalPhotoStore
import foo.pilz.bettersober.data.PhotoBitmapCache
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.data.room.AppDatabase
import foo.pilz.bettersober.data.room.JournalData
import foo.pilz.bettersober.data.room.Photo
import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.Tracker
import foo.pilz.bettersober.domain.StreakCalculator
import foo.pilz.bettersober.scheduled.Alarms
import foo.pilz.bettersober.widget.refreshWidgets
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val LocalJournalVisible = androidx.compose.runtime.staticCompositionLocalOf { false }

@Stable
class Journal(
    val context: Context,
    val scope: CoroutineScope,
    val db: AppDatabase,
    val journalData: JournalData,
    val prefs: Map<String, String>,
    val library: Library,
    val open: (String) -> Unit,
) {
  val data: Snapshot
    get() = journalData.snapshot

  val tracker =
      data.trackers.firstOrNull { it.id == prefs["selected"] } ?: data.trackers.firstOrNull()

  fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

  fun change(done: () -> Unit = {}, action: suspend () -> Unit) {
    scope.launch {
      try {
        withContext(Dispatchers.IO) { action() }
        done()
      } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
      } catch (error: Exception) {
        message(error.localizedMessage ?: "Could not complete this change.")
      }
    }
  }

  fun setting(key: String, value: String) = change {
    UserPreferences.set(context, key, value)
    if (key == "pin" || key == "discreet" || key == "selected") {
      context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
      refreshWidgets(context)
    }
  }

  suspend fun trackerChanged() {
    Alarms.schedule(context, "Milestone", prefs)
    refreshWidgets(context)
  }

  fun history(t: Tracker, now: Long) =
      StreakCalculator.history(
          t.first,
          t.since,
          now,
          journalData.closedSummaryFor(t.id),
      )
}

@Composable
fun ScreenLazyColumn(back: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
  LazyColumn(
      Modifier.fillMaxSize().safeDrawingPadding(),
      contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 36.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (back != null) {
      item(key = "screen_back") { Action("‹ Back", click = back) }
    }
    content()
  }
}

fun number(value: Double): String = String.format(Locale.getDefault(), "%,.2f", value)

fun now() = Instant.now().epochSecond

@Composable
fun Heading(title: String) {
  Text(title, style = MaterialTheme.typography.headlineMedium)
}

@Composable
fun Subhead(title: String) {
  Text(title, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun Action(label: String, enabled: Boolean = true, click: () -> Unit) {
  OutlinedButton(onClick = click, enabled = enabled) { Text(label) }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = false) {
  if (secret) {
    val state = remember { TextFieldState(value) }
    val handler by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { handler(it) } }
    LaunchedEffect(value) {
      if (value.isEmpty() && state.text.isNotEmpty()) state.edit { replace(0, length, "") }
    }
    OutlinedSecureTextField(
        state,
        Modifier.fillMaxWidth(),
        textObfuscationMode = TextObfuscationMode.Hidden,
        label = { Text(label) },
    )
  } else OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })
}

@Composable
fun Choice(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    OutlinedButton({ expanded = true }) { Text("$label · $value  ▾") }
    if (LocalJournalVisible.current)
        DropdownMenu(expanded, { expanded = false }) {
          options.forEach {
            DropdownMenuItem(
                text = { Text(it) },
                onClick = {
                  expanded = false
                  onSelect(it)
                },
            )
          }
        }
  }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
  Card(
      Modifier.fillMaxWidth(),
      colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
        Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
  }
}

@Composable
fun Picture(photo: Photo?) {
  val cached = remember(photo?.id, photo?.jpeg) { photo?.id?.let(PhotoBitmapCache::get) }
  var bitmap by remember(photo?.id, photo?.jpeg) { mutableStateOf(cached) }
  LaunchedEffect(photo?.id, photo?.jpeg) {
    if (photo == null) {
      bitmap = null
    } else if (bitmap == null) {
      bitmap = withContext(Dispatchers.Default) { PhotoBitmapCache.decode(photo) }
    }
  }
  bitmap?.let {
    Image(
        it,
        "Personal photo",
        Modifier.fillMaxWidth().height(160.dp),
        contentScale = ContentScale.Crop,
    )
  }
}

@Composable
fun StoredPicture(db: AppDatabase, photoId: String) {
  if (photoId.isEmpty()) return
  val cached = remember(photoId) { PhotoBitmapCache.get(photoId) }
  var bitmap by remember(photoId) { mutableStateOf(cached) }
  LaunchedEffect(db, photoId) {
    if (bitmap == null) {
      val photo = withContext(Dispatchers.IO) { db.journal().photoById(photoId) }
      bitmap = photo?.let { withContext(Dispatchers.Default) { PhotoBitmapCache.decode(it) } }
    }
  }
  bitmap?.let {
    Image(
        it,
        "Personal photo",
        Modifier.fillMaxWidth().height(160.dp),
        contentScale = ContentScale.Crop,
    )
  }
}

@Composable
fun PhotoField(j: Journal, value: Photo?, change: (Photo?) -> Unit) {
  val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null)
            j.scope.launch {
              runCatching { withContext(Dispatchers.IO) { LocalPhotoStore.import(j.context, uri) } }
                  .onSuccess(change)
                  .onFailure { j.message("That photo could not be opened.") }
            }
      }
  Picture(value)
  Action("Choose photo") {
    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
  }
  if (value != null) Action("Remove photo") { change(null) }
}

@Composable
fun StoredPhotoField(
    j: Journal,
    photoId: String,
    pendingPhoto: Photo?,
    change: (Photo?) -> Unit,
) {
  val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null)
            j.scope.launch {
              runCatching { withContext(Dispatchers.IO) { LocalPhotoStore.import(j.context, uri) } }
                  .onSuccess(change)
                  .onFailure { j.message("That photo could not be opened.") }
            }
      }
  if (pendingPhoto != null) Picture(pendingPhoto) else StoredPicture(j.db, photoId)
  Action("Choose photo") {
    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
  }
  if (pendingPhoto != null || photoId.isNotEmpty()) Action("Remove photo") { change(null) }
}

@Composable fun rememberText(initial: String = "") = rememberSaveable { mutableStateOf(initial) }
