package foo.pilz.bettersober.data.room

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import foo.pilz.bettersober.data.PhotoBitmapCache
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Dao
interface TrackersDao {
  @Query("SELECT * FROM `Tracker` ORDER BY rowid") suspend fun trackers(): List<Tracker>

  @Query("SELECT * FROM `Tracker` WHERE id = :id LIMIT 1")
  suspend fun trackerById(id: String): Tracker?

  @Query("SELECT * FROM `Tracker` ORDER BY rowid") fun observeTrackers(): Flow<List<Tracker>>

  @Upsert suspend fun save(row: Tracker)

  @Upsert suspend fun saveTrackers(rows: List<Tracker>)

  @Query("DELETE FROM `Tracker`") suspend fun clearTracker()

  @Query("SELECT * FROM `Streak` ORDER BY rowid") suspend fun streaks(): List<Streak>

  @Upsert suspend fun save(row: Streak)

  @Upsert suspend fun saveStreaks(rows: List<Streak>)

  @Query("DELETE FROM `Streak`") suspend fun clearStreak()

  @Query("SELECT * FROM `Reason` ORDER BY rowid") suspend fun reasons(): List<Reason>

  @Upsert suspend fun save(row: Reason)

  @Upsert suspend fun saveReasons(rows: List<Reason>)

  @Query("DELETE FROM `Reason`") suspend fun clearReason()
}

@Dao
interface JournalDao {
  @Query(
      "SELECT * FROM Photo WHERE id IN " +
          "(SELECT photo FROM Review WHERE photo != '' UNION " +
          "SELECT photo FROM Reason WHERE photo != '') ORDER BY rowid"
  )
  suspend fun photos(): List<Photo>

  @Query("SELECT * FROM `Photo` WHERE id = :id LIMIT 1") suspend fun photoById(id: String): Photo?

  @Query("SELECT EXISTS(SELECT 1 FROM `Photo` WHERE id = :id)")
  suspend fun photoExists(id: String): Boolean

  @Query(
      "DELETE FROM Photo WHERE id NOT IN " +
          "(SELECT photo FROM Review WHERE photo != '' UNION " +
          "SELECT photo FROM Reason WHERE photo != '')"
  )
  suspend fun deleteUnusedPhotos()

  @Upsert suspend fun save(row: Photo)

  @Upsert suspend fun savePhotos(rows: List<Photo>)

  @Query("DELETE FROM `Photo`") suspend fun clearPhoto()

  @Query("SELECT * FROM `Review` ORDER BY rowid") suspend fun reviews(): List<Review>

  @Upsert suspend fun save(row: Review)

  @Upsert suspend fun saveReviews(rows: List<Review>)

  @Query("DELETE FROM `Review`") suspend fun clearReview()

  @Query("SELECT * FROM `Pledge` ORDER BY rowid") suspend fun pledges(): List<Pledge>

  @Upsert suspend fun save(row: Pledge)

  @Upsert suspend fun savePledges(rows: List<Pledge>)

  @Query("DELETE FROM `Pledge`") suspend fun clearPledge()

  @Query("SELECT * FROM `Urge` ORDER BY rowid") suspend fun urges(): List<Urge>

  @Upsert suspend fun save(row: Urge)

  @Upsert suspend fun saveUrges(rows: List<Urge>)

  @Query("DELETE FROM `Urge`") suspend fun clearUrge()
}

@Dao
interface MilestonesDao {
  @Query("SELECT * FROM `Goal` ORDER BY rowid") suspend fun goals(): List<Goal>

  @Upsert suspend fun save(row: Goal)

  @Upsert suspend fun saveGoals(rows: List<Goal>)

  @Query("DELETE FROM `Goal`") suspend fun clearGoal()

  @Query("SELECT * FROM `Symptom` ORDER BY rowid") suspend fun symptoms(): List<Symptom>

  @Upsert suspend fun save(row: Symptom)

  @Upsert suspend fun saveSymptoms(rows: List<Symptom>)

  @Query("DELETE FROM `Symptom`") suspend fun clearSymptom()
}

@Dao
interface WorkbookDao {
  @Query("SELECT * FROM `Answer` ORDER BY rowid") suspend fun answers(): List<Answer>

  @Upsert suspend fun save(row: Answer)

  @Upsert suspend fun saveAnswers(rows: List<Answer>)

  @Query("DELETE FROM `Answer`") suspend fun clearAnswer()
}

@Dao
interface MotivationDao {
  @Query("SELECT * FROM `Quote` ORDER BY rowid") suspend fun quotes(): List<Quote>

  @Upsert suspend fun save(row: Quote)

  @Upsert suspend fun saveQuotes(rows: List<Quote>)

  @Query("DELETE FROM `Quote`") suspend fun clearQuote()
}

@Database(
    entities =
        [
            Tracker::class,
            Streak::class,
            Reason::class,
            Photo::class,
            Review::class,
            Pledge::class,
            Urge::class,
            Goal::class,
            Symptom::class,
            Answer::class,
            Quote::class,
        ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun trackers(): TrackersDao

  abstract fun journal(): JournalDao

  abstract fun milestones(): MilestonesDao

  abstract fun workbook(): WorkbookDao

  abstract fun motivation(): MotivationDao

  suspend fun snapshot() = withTransaction {
    Snapshot(
        trackers = trackers().trackers(),
        streaks = trackers().streaks(),
        reasons = trackers().reasons(),
        photos = journal().photos(),
        reviews = journal().reviews(),
        pledges = journal().pledges(),
        urges = journal().urges(),
        goals = milestones().goals(),
        symptoms = milestones().symptoms(),
        answers = workbook().answers(),
        quotes = motivation().quotes(),
    )
  }

  fun observe() =
      invalidationTracker
          .createFlow(
              "Tracker",
              "Streak",
              "Reason",
              "Photo",
              "Review",
              "Pledge",
              "Urge",
              "Goal",
              "Symptom",
              "Answer",
              "Quote",
          )
          .map { snapshot() }

  fun observeJournal(): Flow<JournalData> = flow {
    var current: JournalData? = null
    invalidationTracker
        .createFlow(
            "Tracker",
            "Streak",
            "Reason",
            "Review",
            "Pledge",
            "Urge",
            "Goal",
            "Symptom",
            "Answer",
            "Quote",
        )
        .collect { invalidated ->
          val changed =
              if (current == null) JournalData.ALL_TABLES
              else invalidated.mapTo(HashSet(invalidated.size)) { it.lowercase(Locale.ROOT) }
          val nextSnapshot = queryChangedTables(current?.snapshot, changed)
          val nextData =
              withContext(Dispatchers.Default) {
                JournalData.update(current, nextSnapshot, changed)
              }
          if (nextData != current) {
            current = nextData
            emit(nextData)
          }
        }
  }

  private suspend fun queryChangedTables(
      previous: Snapshot?,
      changed: Set<String>,
  ): Snapshot = withTransaction {
    val prev = previous
    Snapshot(
        trackers =
            if (prev == null || "tracker" in changed) trackers().trackers() else prev.trackers,
        streaks = if (prev == null || "streak" in changed) trackers().streaks() else prev.streaks,
        reasons = if (prev == null || "reason" in changed) trackers().reasons() else prev.reasons,
        photos = emptyList(),
        reviews = if (prev == null || "review" in changed) journal().reviews() else prev.reviews,
        pledges = if (prev == null || "pledge" in changed) journal().pledges() else prev.pledges,
        urges = if (prev == null || "urge" in changed) journal().urges() else prev.urges,
        goals = if (prev == null || "goal" in changed) milestones().goals() else prev.goals,
        symptoms =
            if (prev == null || "symptom" in changed) milestones().symptoms() else prev.symptoms,
        answers = if (prev == null || "answer" in changed) workbook().answers() else prev.answers,
        quotes = if (prev == null || "quote" in changed) motivation().quotes() else prev.quotes,
    )
  }

  suspend fun restore(data: Snapshot) = withTransaction {
    data.validate()
    trackers().clearTracker()
    trackers().clearStreak()
    trackers().clearReason()
    journal().clearPhoto()
    journal().clearReview()
    journal().clearPledge()
    journal().clearUrge()
    milestones().clearGoal()
    milestones().clearSymptom()
    workbook().clearAnswer()
    motivation().clearQuote()
    if (data.trackers.isNotEmpty()) trackers().saveTrackers(data.trackers)
    if (data.streaks.isNotEmpty()) trackers().saveStreaks(data.streaks)
    if (data.reasons.isNotEmpty()) trackers().saveReasons(data.reasons)
    if (data.photos.isNotEmpty()) journal().savePhotos(data.photos)
    if (data.reviews.isNotEmpty()) journal().saveReviews(data.reviews)
    if (data.pledges.isNotEmpty()) journal().savePledges(data.pledges)
    if (data.urges.isNotEmpty()) journal().saveUrges(data.urges)
    if (data.goals.isNotEmpty()) milestones().saveGoals(data.goals)
    if (data.symptoms.isNotEmpty()) milestones().saveSymptoms(data.symptoms)
    if (data.answers.isNotEmpty()) workbook().saveAnswers(data.answers)
    if (data.quotes.isNotEmpty()) motivation().saveQuotes(data.quotes)
    journal().deleteUnusedPhotos()
    PhotoBitmapCache.clear()
  }

  suspend fun saveReview(review: Review, photo: Photo?) = withTransaction {
    require(review.photo == photo?.id.orEmpty())
    photo?.let { journal().save(it) }
    journal().save(review)
    journal().deleteUnusedPhotos()
  }

  suspend fun saveReviewPreservingPhoto(review: Review, newPhoto: Photo?) = withTransaction {
    if (newPhoto != null) {
      require(review.photo == newPhoto.id)
      journal().save(newPhoto)
    } else if (review.photo.isNotEmpty()) {
      require(journal().photoExists(review.photo))
    }
    journal().save(review)
    journal().deleteUnusedPhotos()
  }

  suspend fun reset(id: String, at: Long, restart: Long) = withTransaction {
    val row = requireNotNull(trackers().trackerById(id))
    if (restart == row.since && at == restart) return@withTransaction
    require(at >= row.since && restart >= at)
    trackers().save(Streak(tracker = id, start = row.since, end = at))
    trackers().save(row.copy(since = restart))
  }

  companion object {
    val MIGRATION_1_2 =
        object : Migration(1, 2) {
          override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_Streak_tracker` ON `Streak` (`tracker`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_Reason_tracker` ON `Reason` (`tracker`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_Reason_photo` ON `Reason` (`photo`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_Review_tracker_date` ON `Review` (`tracker`, `date`)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_Review_photo` ON `Review` (`photo`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_Pledge_tracker_date` ON `Pledge` (`tracker`, `date`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_Urge_tracker_at` ON `Urge` (`tracker`, `at`)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_Goal_tracker` ON `Goal` (`tracker`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_Symptom_tracker` ON `Symptom` (`tracker`)"
            )
          }
        }
  }
}
