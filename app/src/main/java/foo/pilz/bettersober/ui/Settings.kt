package foo.pilz.bettersober.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ContentResolver
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import foo.pilz.bettersober.accents
import foo.pilz.bettersober.data.Backup
import foo.pilz.bettersober.data.Exports
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.domain.PinGuard
import foo.pilz.bettersober.domain.PinHasher
import foo.pilz.bettersober.privacy.BiometricAuthManager
import foo.pilz.bettersober.scheduled.Alarms
import foo.pilz.bettersober.scheduled.reminderKinds
import foo.pilz.bettersober.widget.refreshWidgets
import java.time.LocalTime

@Composable
fun Settings(j: Journal) {
  Heading("Settings")
  Panel {
    Subhead("Appearance")
    Choice("Theme", j.prefs["theme"] ?: "System", listOf("System", "Light", "Dark", "AMOLED")) {
      j.setting("theme", it)
    }
    Choice("Material You", j.prefs["dynamic"] ?: "Off", listOf("Off", "On")) {
      j.setting("dynamic", it)
    }
    Choice("Accent", j.prefs["accent"] ?: "Fern", accents.keys.toList()) { j.setting("accent", it) }
  }
  Panel { PrivacySettings(j) }
  Panel { ReminderSettings(j) }
  Panel { Files(j) }
}

@Composable
private fun PrivacySettings(j: Journal) {
  Subhead("Privacy")
  var pin by remember { mutableStateOf("") }
  val locked = !j.prefs["pin"].isNullOrEmpty()
  if (locked) {
    Field("Current PIN", pin, { pin = it }, true)
    Action("Disable lock", pin.length >= 6) {
      val entered = pin.toCharArray()
      j.change(done = { pin = "" }) {
        try {
          val wait = PinGuard.remainingSeconds(j.prefs, System.currentTimeMillis())
          require(wait == 0L) { "Too many attempts. Try again in ${wait}s." }
          val matched = PinHasher.verify(entered, j.prefs["pin"].orEmpty())
          val nextWait = UserPreferences.recordPinAttempt(j.context, matched)
          require(matched) {
            if (nextWait > 0) "Too many attempts. Try again in ${nextWait}s." else "Incorrect PIN."
          }
          BiometricAuthManager.unenroll()
          UserPreferences.set(j.context, "biometric", "Off")
          UserPreferences.set(j.context, "pin", "")
          refreshWidgets(j.context)
        } finally {
          entered.fill('0')
        }
      }
    }
    Choice("Biometric unlock", j.prefs["biometric"] ?: "Off", listOf("Off", "On")) {
      val selected = it
      j.change {
        if (selected == "On") BiometricAuthManager.enroll(j.context)
        else BiometricAuthManager.unenroll()
        UserPreferences.set(j.context, "biometric", selected)
      }
    }
  } else {
    var repeat by remember { mutableStateOf("") }
    Field("New PIN (6–16 digits)", pin, { pin = it }, true)
    Field("Repeat PIN", repeat, { repeat = it }, true)
    Action("Enable app lock", pin.length in 6..16 && pin.all { it in '0'..'9' } && pin == repeat) {
      val entered = pin.toCharArray()
      j.change {
        val hash =
            try {
              PinHasher.hash(entered)
            } finally {
              entered.fill('0')
            }
        pin = ""
        repeat = ""
        UserPreferences.recordPinAttempt(j.context, true)
        UserPreferences.set(j.context, "pin", hash)
        j.context.getSystemService(NotificationManager::class.java).cancelAll()
        refreshWidgets(j.context)
      }
    }
  }
  Choice("Discreet reminders and widgets", j.prefs["discreet"] ?: "Off", listOf("Off", "On")) {
    j.setting("discreet", it)
  }
}

@Composable
private fun ReminderSettings(j: Journal) {
  Subhead("Reminders")
  val permission =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) j.message("Notifications are disabled in Android settings.")
      }
  val update: (String, String) -> Unit = { kind, value ->
    if (value != "Off" && Build.VERSION.SDK_INT >= 33)
        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    j.change {
      UserPreferences.set(j.context, kind, value)
      Alarms.schedule(j.context, kind, j.prefs + (kind to value))
    }
  }
  reminderKinds.forEach { kind ->
    key(kind) {
      val saved = j.prefs[kind] ?: "Off"
      if (kind == "Milestone")
          Choice("Milestone alerts", saved, listOf("Off", "On")) { update(kind, it) }
      else {
        var time by
            rememberText(
                saved.takeUnless { it == "Off" } ?: if (kind == "Review") "20:00" else "08:00"
            )
        Field("$kind · local time (HH:mm)", time, { time = it })
        Action("Set $kind time", runCatching { LocalTime.parse(time) }.isSuccess) {
          update(kind, time)
        }
        if (saved != "Off") Action("Turn off $kind · $saved") { update(kind, "Off") }
      }
    }
  }
}

@Composable
private fun Files(j: Journal) {
  Subhead("Backups and reports")
  Text(
      "A journal backup includes all trackers, photos and entries. Your PIN and device preferences stay on this device."
  )
  var pass by remember { mutableStateOf("") }
  var kind by rememberText("Plain ZIP")
  val types = listOf("Plain ZIP", "Encrypted ZIP", "CSV", "A4 PDF")
  Choice("Export format", kind, types) { kind = it }
  Field("Backup password", pass, { pass = it }, true)
  val mime =
      when (kind) {
        "CSV" -> "text/csv"
        "A4 PDF" -> "application/pdf"
        else -> "application/zip"
      }
  var pendingFormat by rememberText()
  val export =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val format = pendingFormat
        pendingFormat = ""
        val password = pass
        if (uri != null && format == "Encrypted ZIP" && password.length < 8) {
          j.message("Re-enter the backup password and export again.")
        } else if (uri != null && format in types)
            j.change(
                done = {
                  pass = ""
                  j.message("Export saved")
                }
            ) {
              val data = j.db.snapshot()
              require(uri.scheme == ContentResolver.SCHEME_CONTENT) {
                "Unsupported file location."
              }
              requireNotNull(j.context.contentResolver.openOutputStream(uri, "wt")).use { out ->
                when (format) {
                  "CSV" -> Exports.csv(data, out)
                  "A4 PDF" -> Exports.pdf(data, out)
                  "Encrypted ZIP" -> {
                    val chars = password.toCharArray()
                    try {
                      Backup.writeEncrypted(data, chars, out)
                    } finally {
                      chars.fill('\u0000')
                    }
                  }
                  "Plain ZIP" -> Backup.writePlain(data, out)
                  else -> error("Unknown export format.")
                }
              }
            }
      }
  Action("Export", kind != "Encrypted ZIP" || pass.length >= 8) {
    pendingFormat = kind
    export.launch(
        "better-sober." +
            when (kind) {
              "CSV" -> "csv"
              "A4 PDF" -> "pdf"
              else -> "zip"
            }
    )
  }
  if (kind == "Encrypted ZIP") Text("Use a password of at least eight characters.")
  RestoreBackup(j, pass) { pass = "" }
}

@Composable
private fun RestoreBackup(j: Journal, pass: String, clearPassword: () -> Unit) {
  var pending by remember { mutableStateOf<Snapshot?>(null) }
  val pick =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null)
            j.change {
              require(uri.scheme == ContentResolver.SCHEME_CONTENT) {
                "Unsupported file location."
              }
              val chars = pass.toCharArray()
              val result =
                  try {
                    requireNotNull(j.context.contentResolver.openInputStream(uri)).use {
                      Backup.read(it, chars, j.context.cacheDir)
                    }
                  } finally {
                    chars.fill('\u0000')
                  }
              pending = result
            }
      }
  Action("Restore from ZIP") {
    pick.launch(
        arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")
    )
  }
  if (LocalJournalVisible.current)
      pending?.let { data ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Replace this journal?") },
            text = {
              Text(
                  "The backup contains ${data.trackers.size} trackers and ${data.reviews.size} reviews. " +
                      "Restoring replaces all journal entries on this device."
              )
            },
            confirmButton = {
              TextButton({
                pending = null
                j.change(
                    done = {
                      clearPassword()
                      j.message("Journal restored")
                      j.open("")
                    }
                ) {
                  j.db.restore(data)
                  j.trackerChanged()
                }
              }) {
                Text("Replace journal")
              }
            },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } },
        )
      }
}

@Composable
fun RestorePage(j: Journal) {
  Heading("Restore journal")
  var password by remember { mutableStateOf("") }
  Field("Password for encrypted ZIP", password, { password = it }, true)
  RestoreBackup(j, password) { password = "" }
}
