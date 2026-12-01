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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import foo.pilz.bettersober.data.PhotoBitmapCache
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.domain.PinGuard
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
    PhotoBitmapCache.clear()
    super.onStop()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    enableEdgeToEdge()
    setContent {
      val model: JournalModel = hiltViewModel()
      val prefs by model.prefs.collectAsStateWithLifecycle()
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
                      Home(this@MainActivity, p, intent.getStringExtra("route"), model)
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
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  Column(
      Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
      verticalArrangement = Arrangement.Center,
  ) {
    Heading("Private journal")
    Field("PIN", pin, { pin = it }, true)
    Action("Unlock", pin.isNotEmpty() && !busy) {
      val unlock = activity.beginUnlock(prefs.getValue("pin"))
      val entered = pin.toCharArray()
      val wait = PinGuard.remainingSeconds(prefs, System.currentTimeMillis())
      if (wait > 0) {
        entered.fill('0')
        pin = ""
        status = "Too many attempts. Try again in ${wait}s."
        return@Action
      }
      busy = true
      scope.launch {
        try {
          val match =
              withContext(Dispatchers.Default) {
                try {
                  PinHasher.verify(entered, prefs["pin"].orEmpty())
                } finally {
                  entered.fill('0')
                }
              }
          val nextWait = UserPreferences.recordPinAttempt(activity, match)
          pin = ""
          if (match) unlock()
          else
              status =
                  if (nextWait > 0) "Too many attempts. Try again in ${nextWait}s."
                  else "Check your PIN and try again."
        } finally {
          busy = false
        }
      }
    }
    if (prefs["biometric"] == "On")
        Action("Use biometrics") {
          val unlock = activity.beginUnlock(prefs.getValue("pin"))
          BiometricAuthManager.authenticate(
              activity,
              {
                scope.launch { UserPreferences.recordPinAttempt(activity, true) }
                unlock()
              },
          ) {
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
  val themeMode = p["theme"]
  val dark =
      when (themeMode) {
        "Light" -> false
        "Dark",
        "AMOLED" -> true
        else -> isSystemInDarkTheme()
      }
  val accentKey = p["accent"]
  val dynamic = p["dynamic"]
  val ctx = LocalContext.current
  val colors =
      remember(dark, accentKey, dynamic, themeMode, ctx) {
        val accent = accents[accentKey] ?: accents.values.first()
        val base =
            when {
              dynamic == "On" ->
                  if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
              dark ->
                  darkColorScheme(
                      primary = androidx.compose.ui.graphics.lerp(accent, Color.White, .60f)
                  )
              else ->
                  lightColorScheme(
                      primary = accent,
                      surface = Color(0xfffafaf4),
                      surfaceContainerLow = Color(0xffedf2ea),
                  )
            }
        if (themeMode == "AMOLED") {
          base.copy(background = Color.Black, surface = Color.Black)
        } else base
      }
  MaterialTheme(colorScheme = colors) { Surface(Modifier.fillMaxSize(), content = content) }
}

private val tabs = listOf("Summary", "Milestones", "Calendar", "Workbook", "Settings")
private val glyphs = listOf("◷", "⚑", "▦", "▤", "⚙")
private val lazyRoutes = setOf("All trackers", "Milestones", "Calendar", "Workbook")

@Composable
private fun Home(
    activity: MainActivity,
    prefs: Map<String, String>,
    route: String?,
    model: JournalModel,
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
    mutableStateOf(if (route == "Pledge" || route == "Review") route else "")
  }
  val scope = rememberCoroutineScope()
  val openPage = remember<(String) -> Unit> { { page = it } }
  val j =
      remember(activity, scope, model.db, data, prefs, model.library, openPage) {
        Journal(activity, scope, model.db, data, prefs, model.library, openPage)
      }
  val onboarding = j.data.trackers.isEmpty() || page == "New tracker"
  BackHandler(LocalJournalVisible.current && page.isNotEmpty()) { page = "" }
  val body: @Composable () -> Unit = {
    HomeBody(
        j = j,
        tab = tab,
        page = page,
        onboarding = onboarding,
        showMotivation = route == "Motivation",
    )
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

@Composable
private fun HomeBody(
    j: Journal,
    tab: String,
    page: String,
    onboarding: Boolean,
    showMotivation: Boolean,
) {
  val activeRoute = page.ifEmpty { tab }
  key(tab, page, j.tracker?.id) {
    if (!onboarding && page != "Restore backup" && activeRoute in lazyRoutes) {
      when (activeRoute) {
        "All trackers" -> Dashboard(j)
        "Milestones" -> Milestones(j)
        "Calendar" -> CalendarTab(j)
        "Workbook" -> Workbook(j, showMotivation)
      }
    } else {
      Column(
          Modifier.fillMaxSize()
              .safeDrawingPadding()
              .verticalScroll(rememberScrollState())
              .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (page.isNotEmpty()) Action("‹ Back") { j.open("") }
        if (page == "Restore backup") RestorePage(j)
        else if (onboarding) Onboard(j)
        else
            when (activeRoute) {
              "Summary" -> Summary(j)
              "Review",
              "Pledge" -> CheckIn(j, page, java.time.LocalDate.now())
              "Reset" -> Reset(j)
              "Reason" -> AddReason(j)
              "SOS" -> Toolkit(j)
              "Urge log" -> UrgeForm(j)
              "Settings" -> Settings(j)
            }
        Spacer(Modifier.height(16.dp))
      }
    }
  }
}
