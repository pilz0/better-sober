package foo.pilz.bettersober.scheduled

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import foo.pilz.bettersober.MainActivity
import foo.pilz.bettersober.R
import foo.pilz.bettersober.data.Library
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.domain.MilestoneEngine
import foo.pilz.bettersober.domain.ReminderSchedule
import foo.pilz.bettersober.widget.storage
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

val reminderKinds = listOf("Pledge", "Review", "Milestone", "Motivation")
private const val CHANNEL = "checkins"
private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

object Alarms {
  suspend fun schedule(context: Context, kind: String, settings: Map<String, String>) {
    val intent = Intent(context, BootCompletedReceiver::class.java).setAction(kind)
    val sender = PendingIntent.getBroadcast(context, reminderKinds.indexOf(kind), intent, FLAGS)
    val alarms = context.getSystemService(AlarmManager::class.java)
    alarms.cancel(sender)
    val time = settings[kind]?.takeUnless { it == "Off" } ?: return
    val now = Instant.now()
    val next =
        if (kind == "Milestone") {
          storage(context)
              .trackers()
              .trackers()
              .mapNotNull { tracker ->
                MilestoneEngine.next(now.epochSecond - tracker.since)?.let {
                  Instant.ofEpochSecond(tracker.since + it)
                }
              }
              .minOrNull() ?: return
        } else {
          val parsed = parseReminderTime(time) ?: return
          ReminderSchedule.next(now, parsed, ZoneId.systemDefault())
        }
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), sender)
  }

  fun notify(context: Context, kind: String, prefs: Map<String, String>) {
    if (
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    )
        return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Check-ins", NotificationManager.IMPORTANCE_DEFAULT)
    )
    val discreet = !prefs["pin"].isNullOrEmpty() || prefs["discreet"] == "On"
    val title = if (discreet) "Check-in" else kind
    val route = Intent(context, MainActivity::class.java).putExtra("route", kind)
    val open = PendingIntent.getActivity(context, reminderKinds.indexOf(kind), route, FLAGS)
    val body =
        when {
          discreet -> "Open to continue."
          kind == "Motivation" -> Library(context).quotes.random().text
          kind == "Milestone" -> "Take a moment to reflect on your progress."
          else -> "Your check-in is ready."
        }
    val note =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.mark)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, if (discreet) "Open" else "Open $kind", open)
    manager.notify(reminderKinds.indexOf(kind), note.build())
  }
}

internal fun parseReminderTime(value: String): LocalTime? =
    runCatching { LocalTime.parse(value) }.getOrNull()

internal fun remindersToSchedule(action: String?): List<String> =
    when (action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED -> reminderKinds
      in reminderKinds -> listOf(requireNotNull(action))
      else -> emptyList()
    }

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val kinds = remindersToSchedule(intent.action)
    if (kinds.isEmpty()) return
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val prefs = UserPreferences.observe(context).first()
        val kind = intent.action
        if (kind in reminderKinds && kind != null && prefs[kind] != null && prefs[kind] != "Off") {
          Alarms.notify(context, kind, prefs)
        }
        kinds.forEach { Alarms.schedule(context, it, prefs) }
      } finally {
        pending.finish()
      }
    }
  }
}
