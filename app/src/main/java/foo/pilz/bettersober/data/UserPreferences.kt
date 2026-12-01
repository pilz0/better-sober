package foo.pilz.bettersober.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
}
