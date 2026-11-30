package foo.pilz.bettersober.data.room

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Dao
interface TrackersDao {
  @Query("SELECT * FROM `Tracker` ORDER BY rowid") suspend fun trackers(): List<Tracker>

  @Query("SELECT * FROM `Tracker` ORDER BY rowid") fun observeTrackers(): Flow<List<Tracker>>

  @Upsert suspend fun save(row: Tracker)

  @Query("DELETE FROM `Tracker`") suspend fun clearTracker()

  @Query("SELECT * FROM `Streak` ORDER BY rowid") suspend fun streaks(): List<Streak>

  @Upsert suspend fun save(row: Streak)

  @Query("DELETE FROM `Streak`") suspend fun clearStreak()

  @Query("SELECT * FROM `Reason` ORDER BY rowid") suspend fun reasons(): List<Reason>

  @Upsert suspend fun save(row: Reason)

  @Query("DELETE FROM `Reason`") suspend fun clearReason()
}

@Dao
interface JournalDao {
  @Query(
      "SELECT * FROM Photo WHERE id IN (SELECT photo FROM Review UNION SELECT photo FROM Reason) ORDER BY rowid"
  )
  suspend fun photos(): List<Photo>

  @Query(
      "DELETE FROM Photo WHERE id NOT IN (SELECT photo FROM Review UNION SELECT photo FROM Reason)"
  )
  suspend fun deleteUnusedPhotos()

  @Upsert suspend fun save(row: Photo)

  @Query("DELETE FROM `Photo`") suspend fun clearPhoto()

  @Query("SELECT * FROM `Review` ORDER BY rowid") suspend fun reviews(): List<Review>

  @Upsert suspend fun save(row: Review)

  @Query("DELETE FROM `Review`") suspend fun clearReview()

  @Query("SELECT * FROM `Pledge` ORDER BY rowid") suspend fun pledges(): List<Pledge>

  @Upsert suspend fun save(row: Pledge)

  @Query("DELETE FROM `Pledge`") suspend fun clearPledge()

  @Query("SELECT * FROM `Urge` ORDER BY rowid") suspend fun urges(): List<Urge>

  @Upsert suspend fun save(row: Urge)

  @Query("DELETE FROM `Urge`") suspend fun clearUrge()
}

@Dao
interface MilestonesDao {
  @Query("SELECT * FROM `Goal` ORDER BY rowid") suspend fun goals(): List<Goal>

  @Upsert suspend fun save(row: Goal)

  @Query("DELETE FROM `Goal`") suspend fun clearGoal()

  @Query("SELECT * FROM `Symptom` ORDER BY rowid") suspend fun symptoms(): List<Symptom>

  @Upsert suspend fun save(row: Symptom)

  @Query("DELETE FROM `Symptom`") suspend fun clearSymptom()
}

@Dao
interface WorkbookDao {
  @Query("SELECT * FROM `Answer` ORDER BY rowid") suspend fun answers(): List<Answer>

  @Upsert suspend fun save(row: Answer)

  @Query("DELETE FROM `Answer`") suspend fun clearAnswer()
}

@Dao
interface MotivationDao {
  @Query("SELECT * FROM `Quote` ORDER BY rowid") suspend fun quotes(): List<Quote>

  @Upsert suspend fun save(row: Quote)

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
    version = 1,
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
    data.trackers.forEach { trackers().save(it) }
    data.streaks.forEach { trackers().save(it) }
    data.reasons.forEach { trackers().save(it) }
    data.photos.forEach { journal().save(it) }
    data.reviews.forEach { journal().save(it) }
    data.pledges.forEach { journal().save(it) }
    data.urges.forEach { journal().save(it) }
    data.goals.forEach { milestones().save(it) }
    data.symptoms.forEach { milestones().save(it) }
    data.answers.forEach { workbook().save(it) }
    data.quotes.forEach { motivation().save(it) }
    journal().deleteUnusedPhotos()
  }

  suspend fun saveReview(review: Review, photo: Photo?) = withTransaction {
    require(review.photo == photo?.id.orEmpty())
    photo?.let { journal().save(it) }
    journal().save(review)
    journal().deleteUnusedPhotos()
  }

  suspend fun reset(id: String, at: Long, restart: Long) = withTransaction {
    val row = trackers().trackers().first { it.id == id }
    if (restart == row.since && at == restart) return@withTransaction
    require(at >= row.since && restart >= at)
    trackers().save(Streak(tracker = id, start = row.since, end = at))
    trackers().save(row.copy(since = restart))
  }
}
