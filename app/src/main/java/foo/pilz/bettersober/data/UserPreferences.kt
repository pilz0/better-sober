package foo.pilz.bettersober.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import foo.pilz.bettersober.domain.PinGuard
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.preferences by preferencesDataStore("settings")

object UserPreferences {
  private fun store(context: Context) = (context.applicationContext ?: context).preferences

  fun observe(context: Context) =
      store(context)
          .data
          .map { prefs -> prefs.asMap().entries.associate { it.key.name to it.value.toString() } }
          .distinctUntilChanged()

  suspend fun set(context: Context, key: String, value: String) {
    store(context).edit { it[stringPreferencesKey(key)] = value }
  }

  suspend fun recordPinAttempt(
      context: Context,
      matched: Boolean,
      nowMillis: Long = System.currentTimeMillis(),
  ): Long {
    var nextUntil = 0L
    store(context).edit { prefs ->
      val current = prefs.asMap().entries.associate { it.key.name to it.value.toString() }
      val (failures, until) = PinGuard.recordOutcome(current, matched, nowMillis)
      nextUntil = until
      if (failures == 0) {
        prefs.remove(stringPreferencesKey("pin_failures"))
        prefs.remove(stringPreferencesKey("pin_until"))
      } else {
        prefs[stringPreferencesKey("pin_failures")] = failures.toString()
        if (until > 0L) prefs[stringPreferencesKey("pin_until")] = until.toString()
        else prefs.remove(stringPreferencesKey("pin_until"))
      }
    }
    return if (nextUntil > nowMillis) (nextUntil - nowMillis + 999L) / 1000L else 0L
  }
}
