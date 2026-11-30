package foo.pilz.bettersober.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.preferences by preferencesDataStore("settings")

object UserPreferences {
  fun observe(context: Context) =
      context.preferences.data.map { prefs ->
        prefs.asMap().entries.associate { it.key.name to it.value.toString() }
      }

  suspend fun set(context: Context, key: String, value: String) {
    context.preferences.edit { it[stringPreferencesKey(key)] = value }
  }
}
