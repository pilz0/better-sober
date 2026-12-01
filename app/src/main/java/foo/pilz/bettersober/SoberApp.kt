package foo.pilz.bettersober

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import foo.pilz.bettersober.data.Library
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.data.room.AppDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltAndroidApp class SoberApp : Application()

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
  @Provides
  @Singleton
  fun database(@ApplicationContext context: Context): AppDatabase =
      Room.databaseBuilder(context, AppDatabase::class.java, "better-sober.db")
          .addMigrations(AppDatabase.MIGRATION_1_2)
          .build()
}

@HiltViewModel
class JournalModel
@Inject
constructor(
    val db: AppDatabase,
    @ApplicationContext context: Context,
) : ViewModel() {
  val library = Library(context)
  val state =
      db.observeJournal()
          .flowOn(Dispatchers.IO)
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
  val prefs =
      UserPreferences.observe(context)
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  init {
    viewModelScope.launch(Dispatchers.IO) { library.warmUp() }
  }
}
