package foo.pilz.bettersober.data

import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.Streak
import foo.pilz.bettersober.data.room.Urge
import foo.pilz.bettersober.data.room.validate
import java.io.ByteArrayOutputStream
import java.nio.charset.CharacterCodingException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupPropertyTest {
  private val data = journalFixture()
  private val t = data.trackers.single()

  @Test
  fun roundTripsEveryTableWithOrWithoutPassword() {
    for (password in listOf("", "test phrase")) {
      val out = ByteArrayOutputStream()
      if (password.isEmpty()) Backup.writePlain(data, out)
      else Backup.writeEncrypted(data, password.toCharArray(), out)
      assertEquals(data, Backup.read(out.toByteArray().inputStream(), password.toCharArray()))
    }
  }

  @Test
  fun encryptedExportWithLostPasswordWritesNothing() {
    val out = ByteArrayOutputStream()
    assertThrows(IllegalArgumentException::class.java) {
      Backup.writeEncrypted(data, charArrayOf(), out)
    }
    assertEquals(0, out.size())
  }

  @Test
  fun restoresOnlyValidRelationshipsAndIntervals() {
    val bad =
        listOf(
            data.copy(version = 9),
            data.copy(trackers = listOf(t.copy(since = Long.MAX_VALUE))),
            data.copy(urges = listOf(data.urges.single().copy(at = Long.MIN_VALUE))),
            data.copy(reviews = data.reviews + data.reviews.single().copy(id = "other")),
            data.copy(pledges = data.pledges + data.pledges.single().copy(id = "other")),
            data.copy(photos = listOf(data.photos.single().copy(jpeg = "a".repeat(1_800_001)))),
            data.copy(trackers = listOf(t, t)),
            data.copy(trackers = emptyList()),
            data.copy(photos = emptyList()),
            data.copy(streaks = listOf(Streak("bad", t.id, 4, 25))),
            data.copy(goals = listOf(data.goals.first().copy(target = -1.0))),
            data.copy(urges = listOf(data.urges.first().copy(intensity = 0))),
        )
    bad.forEach { assertThrows(IllegalArgumentException::class.java) { it.validate() } }
  }

  @Test
  fun rejectsUnknownPathsAndExtraEntries() {
    for (names in
        listOf(
            listOf("../journal.json"),
            listOf("/journal.json"),
            listOf("journal.json", "extra"),
        )) {
      val out = ByteArrayOutputStream()
      ZipOutputStream(out).use { zip ->
        names.forEach {
          zip.putNextEntry(ZipEntry(it))
          zip.write("{}".toByteArray())
          zip.closeEntry()
        }
      }
      assertThrows(IllegalArgumentException::class.java) {
        Backup.read(out.toByteArray().inputStream(), charArrayOf())
      }
    }
  }

  @Test
  fun rejectsTruncatedArchiveAndCleansTemporaryCopy() {
    val out = ByteArrayOutputStream()
    Backup.writePlain(data, out)
    val bytes = out.toByteArray()
    val cache = java.nio.file.Files.createTempDirectory("restore-test").toFile()
    try {
      assertThrows(java.util.zip.ZipException::class.java) {
        Backup.read(bytes.copyOf(bytes.size - 22).inputStream(), charArrayOf(), cache)
      }
      assertEquals(emptyList<String>(), requireNotNull(cache.list()).toList())
    } finally {
      cache.deleteRecursively()
    }
  }

  @Test
  fun limitsInflatedPayload() {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      zip.putNextEntry(ZipEntry("journal.json"))
      val block = ByteArray(1024 * 1024)
      repeat(51) { zip.write(block) }
    }
    assertThrows(IllegalArgumentException::class.java) {
      Backup.read(out.toByteArray().inputStream(), charArrayOf())
    }
  }

  @Test
  fun csvEscapesCellsAndIncludesClosedStreaks() {
    val out = ByteArrayOutputStream()
    Exports.csv(data.copy(trackers = listOf(t.copy(name = "=SUM(\"a\")"))), out)
    val text = out.toString("UTF-8")
    org.junit.Assert.assertTrue(text.contains("'=SUM(\"\"a\"\""))
    listOf("Closed streak", "Current streak", "Review", "Pledge", "Urge").forEach {
      org.junit.Assert.assertTrue(text.contains(it))
    }
  }

  @Test
  fun rejectsInvalidUtf8PayloadAndRoundTripsLargeSnapshot() {
    val invalidZip = ByteArrayOutputStream()
    ZipOutputStream(invalidZip).use { zip ->
      zip.putNextEntry(ZipEntry("journal.json"))
      zip.write(byteArrayOf(0x7B, 0xFF.toByte(), 0x7D))
      zip.closeEntry()
    }
    assertThrows(CharacterCodingException::class.java) {
      Backup.read(invalidZip.toByteArray().inputStream(), charArrayOf())
    }

    val large: Snapshot =
        data.copy(
            urges =
                (1..120).map { i ->
                  Urge("u-$i", t.id, 22L + i, (i % 10) + 1, i, "work, stress", "calm", "walk", true)
                }
        )
    for (password in listOf("", "long secret phrase")) {
      val out = ByteArrayOutputStream()
      if (password.isEmpty()) Backup.writePlain(large, out)
      else Backup.writeEncrypted(large, password.toCharArray(), out)
      assertEquals(large, Backup.read(out.toByteArray().inputStream(), password.toCharArray()))
    }
  }
}
