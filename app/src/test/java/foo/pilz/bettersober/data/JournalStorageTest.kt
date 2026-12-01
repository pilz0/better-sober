package foo.pilz.bettersober.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import foo.pilz.bettersober.data.room.AppDatabase
import foo.pilz.bettersober.data.room.JournalData
import foo.pilz.bettersober.data.room.Quote
import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.Urge
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
      db.saveReviewPreservingPhoto(
          review.copy(notes = "Edited notes", photo = replacement.id),
          null,
      )
      assertEquals(sample.photos + replacement, db.snapshot().photos)
      assertEquals("Edited notes", db.snapshot().reviews.single().notes)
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

  @Test
  fun migratesV1DatabaseToV2WithAllSecondaryIndices() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(context.cacheDir, "migration-v1-test.db")
    dbFile.delete()
    val callback =
        object : SupportSQLiteOpenHelper.Callback(1) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            createV1Tables(db)
            db.execSQL(
                "INSERT INTO `Tracker` VALUES ('t1', 'Coffee', 'Stimulants', 0, 20, 3.0, 0.0, 0.0, 0.0, 'units')"
            )
            db.execSQL("INSERT INTO `Streak` VALUES ('s1', 't1', 0, 10)")
            db.execSQL("INSERT INTO `Pledge` VALUES ('p1', 't1', '2026-01-01')")
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
    FrameworkSQLiteOpenHelperFactory()
        .create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        .use { it.writableDatabase }

    val migrated =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()
    try {
      val snapshot = migrated.snapshot()
      assertEquals(1, snapshot.trackers.size)
      assertEquals(1, snapshot.streaks.size)
      assertEquals(1, snapshot.pledges.size)
      val indexNames = HashSet<String>()
      migrated.openHelper.readableDatabase
          .query("SELECT name FROM sqlite_master WHERE type = 'index' AND name LIKE 'index_%'")
          .use { cursor ->
            while (cursor.moveToNext()) indexNames.add(cursor.getString(0))
          }
      assertEquals(
          setOf(
              "index_Streak_tracker",
              "index_Reason_tracker",
              "index_Reason_photo",
              "index_Review_tracker_date",
              "index_Review_photo",
              "index_Pledge_tracker_date",
              "index_Urge_tracker_at",
              "index_Goal_tracker",
              "index_Symptom_tracker",
          ),
          indexNames,
      )
    } finally {
      migrated.close()
      dbFile.delete()
    }
  }

  @Test
  fun observeJournalUpdatesIncrementallyAndOmitsPhotos() = runBlocking {
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            )
            .build()
    try {
      val sample = journalFixture()
      db.restore(sample)
      val updates = Channel<JournalData>(Channel.UNLIMITED)
      val job = launch { db.observeJournal().collect { updates.send(it) } }
      try {
        withTimeout(5000) {
          val initial = updates.receive()
          val trackerId = sample.trackers.single().id
          assertTrue(initial.snapshot.photos.isEmpty())
          assertTrue(initial.hasPledge(trackerId, "2026-01-01"))
          assertEquals(1, initial.reasonsFor(trackerId).size)
          assertTrue("m" in initial.checkedSymptomIdsFor(trackerId))
          assertEquals(10L, initial.closedSummaryFor(trackerId).total)

          db.motivation().save(Quote("q2", "Steady", favorite = true, custom = false))
          val next = updates.receive()
          assertSame(initial.reasonsByTracker, next.reasonsByTracker)
          assertEquals(2, next.favoriteQuotes.size)
          assertNotNull(next.quotesById["q2"])
        }
      } finally {
        job.cancel()
      }
    } finally {
      db.close()
    }
  }

  @Test
  fun batchRestorePersistsHundredsOfRows() = runBlocking {
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            )
            .build()
    try {
      val base = journalFixture()
      val trackerId = base.trackers.single().id
      val large =
          base.copy(
              urges =
                  (1..200).map { i ->
                    Urge("u-$i", trackerId, 22L + i, 5, i, "work", "calm", "walk", i % 2 == 0)
                  }
          )
      db.restore(large)
      assertEquals(200, db.snapshot().urges.size)
    } finally {
      db.close()
    }
  }

  @Test
  fun photoBitmapCacheCachesAndEvictsBitmaps() {
    PhotoBitmapCache.clear()
    val bitmap = createBitmap(16, 16)
    val bytes =
        ByteArrayOutputStream().also {
          bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
          bitmap.recycle()
        }
    val photo =
        foo.pilz.bettersober.data.room.Photo(
            id = "cached-photo",
            jpeg = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP),
        )
    assertNull(PhotoBitmapCache.get(photo.id))
    val first = PhotoBitmapCache.decode(photo)
    assertNotNull(first)
    val second = PhotoBitmapCache.decode(photo)
    assertSame(first, second)
    assertSame(first, PhotoBitmapCache.get(photo.id))
    PhotoBitmapCache.clear()
    assertNull(PhotoBitmapCache.get(photo.id))
    assertNull(PhotoBitmapCache.decode(photo.copy(id = "bad", jpeg = "")))
  }

  @Test
  fun librarySharesCachedCatalogAcrossInstances() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val first = Library(context)
    val second = Library(context)
    first.warmUp()
    assertSame(first.presets, second.presets)
    assertSame(first.timelines, second.timelines)
    assertSame(first.workbook, second.workbook)
    assertSame(first.quotes, second.quotes)
    assertTrue(first.presetCategoryByName.isNotEmpty())
    assertTrue(first.phasesByCategory.isNotEmpty())
    assertTrue(first.modulesByTitle.isNotEmpty())
    assertTrue("Favorites" in first.quotePackOptions)
    assertTrue(first.quotesByPack.isNotEmpty())
  }

  private fun createV1Tables(db: SupportSQLiteDatabase) {
    val ddl =
        listOf(
            "CREATE TABLE IF NOT EXISTS `Tracker` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `first` INTEGER NOT NULL, `since` INTEGER NOT NULL, " +
                "`money` REAL NOT NULL, `minutes` REAL NOT NULL, `calories` REAL NOT NULL, " +
                "`units` REAL NOT NULL, `unit` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Streak` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`start` INTEGER NOT NULL, `end` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Reason` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`text` TEXT NOT NULL, `photo` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Photo` (`id` TEXT NOT NULL, `jpeg` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Review` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `mood` TEXT NOT NULL, " +
                "`triggers` TEXT NOT NULL, `activities` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`photo` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Pledge` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Urge` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`at` INTEGER NOT NULL, `intensity` INTEGER NOT NULL, `minutes` INTEGER NOT NULL, " +
                "`triggers` TEXT NOT NULL, `emotion` TEXT NOT NULL, `tactic` TEXT NOT NULL, " +
                "`resisted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Goal` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, `target` REAL NOT NULL, `label` TEXT NOT NULL, " +
                "`note` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Symptom` (`id` TEXT NOT NULL, `tracker` TEXT NOT NULL, " +
                "`phase` INTEGER NOT NULL, `name` TEXT NOT NULL, `checked` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Answer` (`id` TEXT NOT NULL, `exercise` TEXT NOT NULL, " +
                "`response` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `Quote` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                "`favorite` INTEGER NOT NULL, `custom` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    ddl.forEach { db.execSQL(it) }
  }
}
