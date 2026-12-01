package foo.pilz.bettersober

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import foo.pilz.bettersober.data.room.AppDatabase
import foo.pilz.bettersober.data.room.Tracker
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomSchemaTest {
  @Test
  fun v1RoundTripAndResetPreserveRecord() = runTest {
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            )
            .build()
    try {
      val row = Tracker(name = "Test", category = "Other habits", first = 5, since = 5)
      db.trackers().save(row)
      db.reset(row.id, 10, 12)
      val snapshot = db.snapshot()
      assertEquals(10L, snapshot.streaks.single().end)
      assertEquals(12L, snapshot.trackers.single().since)
      db.restore(snapshot)
      assertEquals(snapshot, db.snapshot())
      val photo = foo.pilz.bettersober.data.room.Photo(id = "keep-photo", jpeg = "aGVsbG8=")
      val review =
          foo.pilz.bettersober.data.room.Review(
              id = "${row.id}/2026-01-01",
              tracker = row.id,
              date = "2026-01-01",
              difficulty = 2,
              mood = "Steady",
              triggers = "",
              activities = "",
              notes = "First",
              photo = photo.id,
          )
      db.saveReviewPreservingPhoto(review, photo)
      db.saveReviewPreservingPhoto(review.copy(notes = "Updated"), null)
      assertEquals(listOf(photo), db.snapshot().photos)
      assertEquals("Updated", db.snapshot().reviews.single().notes)
    } finally {
      db.close()
    }
  }
}
