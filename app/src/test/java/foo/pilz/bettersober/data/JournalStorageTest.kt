package foo.pilz.bettersober.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import foo.pilz.bettersober.data.room.AppDatabase
import foo.pilz.bettersober.data.room.Snapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JournalStorageTest {
  @Test
  fun removingReviewPhotoDeletesOnlyUnreferencedImages() = runBlocking {
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            )
            .build()
    try {
      val sample = journalFixture()
      db.restore(sample)
      val review = sample.reviews.single()
      val replacement = sample.photos.single().copy(id = "replacement")
      db.saveReview(review.copy(photo = replacement.id), replacement)
      assertEquals(sample.photos + replacement, db.snapshot().photos)
      db.saveReview(review.copy(photo = ""), null)
      assertEquals(sample.photos, db.snapshot().photos)
      // The original photo is still shared with a reason. Only the shared row remains in the table.
      val stored =
          db.openHelper.readableDatabase.query("SELECT count(*) FROM Photo").use {
            it.moveToFirst()
            it.getInt(0)
          }
      assertEquals(1, stored)
      db.journal().save(replacement)
      assertEquals(sample.photos, db.snapshot().photos)
    } finally {
      db.close()
    }
  }

  @Test
  fun restoresAllTablesAndRejectsInvalidReplacement() = runBlocking {
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            )
            .build()
    try {
      val sample = journalFixture()
      db.restore(sample)
      assertEquals(sample, db.snapshot())
      val invalid = sample.copy(photos = emptyList())
      assertTrue(runCatching { db.restore(invalid) }.isFailure)
      assertEquals(sample, db.snapshot())
      db.reset(sample.trackers.single().id, 40, 45)
      val updated = db.snapshot()
      assertEquals(2, updated.streaks.size)
      assertEquals(45L, updated.trackers.single().since)
      db.reset(sample.trackers.single().id, 45, 45)
      assertEquals(updated.streaks, db.snapshot().streaks)
      db.restore(Snapshot())
      assertEquals(Snapshot(), db.snapshot())
    } finally {
      db.close()
    }
  }
}
