package foo.pilz.bettersober.data

import foo.pilz.bettersober.data.room.Answer
import foo.pilz.bettersober.data.room.Goal
import foo.pilz.bettersober.data.room.Photo
import foo.pilz.bettersober.data.room.Quote
import foo.pilz.bettersober.data.room.Reason
import foo.pilz.bettersober.data.room.Symptom
import foo.pilz.bettersober.data.room.validate
import foo.pilz.bettersober.domain.BackupCrypto
import foo.pilz.bettersober.domain.PinGuard
import foo.pilz.bettersober.domain.PinHasher
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFuzzTest {
  private val sample = journalFixture()

  @Test
  fun fuzzedArchiveInputsNeverAllocateUnboundedMemoryOrSucceed() {
    val random = Random(0x50BE2)
    val pass = "fuzz-password".toCharArray()
    repeat(250) { index ->
      val length = if (index == 0) 0 else random.nextInt(1, 2048)
      val bytes = random.nextBytes(length)
      assertThrows(Exception::class.java) { Backup.read(bytes.inputStream(), pass) }
    }
  }

  @Test
  fun spoofedCentralDirectorySizeIsRejectedWithoutEagerAllocation() {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      zip.putNextEntry(ZipEntry("journal.json"))
      zip.write("{}".toByteArray())
      zip.closeEntry()
    }
    val bytes = out.toByteArray()
    // Locate the ZIP Central Directory file header signature PK\x01\x02 (0x02014B50).
    val cdOffset =
        (0..bytes.size - 46).first { i ->
          bytes[i] == 0x50.toByte() &&
              bytes[i + 1] == 0x4B.toByte() &&
              bytes[i + 2] == 0x01.toByte() &&
              bytes[i + 3] == 0x02.toByte()
        }
    // Patch uncompressed size (+24 little-endian) to 50 MiB while keeping the tiny 2-byte stream.
    ByteBuffer.wrap(bytes, cdOffset + 24, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(50 * 1024 * 1024)
    assertThrows(IllegalArgumentException::class.java) {
      Backup.read(bytes.inputStream(), charArrayOf())
    }
  }

  @Test
  fun fuzzedEncryptedEnvelopesAndEmptyPasswordFailClosed() {
    val random = Random(0x50BE3)
    val pass = "secret-backup-key".toCharArray()
    val validZip =
        ByteArrayOutputStream().also { Backup.writeEncrypted(sample, pass, it) }.toByteArray()
    assertThrows(IllegalArgumentException::class.java) {
      BackupCrypto.decrypt(validZip, charArrayOf())
    }
    assertThrows(IllegalArgumentException::class.java) {
      Backup.read(validZip.inputStream(), charArrayOf())
    }
    val envelope = BackupCrypto.encrypt("{\"version\":1}".toByteArray(), pass)
    val regions = listOf(0 until 4, 4 until 32, 32 until envelope.size)
    for (region in regions) {
      val mutated = envelope.copyOf()
      val pos = random.nextInt(region.first, region.last + 1)
      mutated[pos] = (mutated[pos].toInt() xor (1 shl random.nextInt(8))).toByte()
      val threw =
          runCatching { BackupCrypto.decrypt(mutated, pass) }
              .exceptionOrNull()
              ?.let { it is IllegalArgumentException || it is GeneralSecurityException } ?: false
      assertTrue("Expected failure mutating byte $pos of BSG1 envelope", threw)
    }
    val corruptZip = ByteArrayOutputStream()
    ZipOutputStream(corruptZip).use { zip ->
      zip.putNextEntry(ZipEntry("journal.gcm"))
      val badEnvelope = envelope.copyOf()
      badEnvelope[badEnvelope.lastIndex] = (badEnvelope.last().toInt() xor 0xFF).toByte()
      zip.write(badEnvelope)
      zip.closeEntry()
    }
    val zipThrew =
        runCatching { Backup.read(corruptZip.toByteArray().inputStream(), pass) }
            .exceptionOrNull()
            ?.let {
              it is GeneralSecurityException || it is IllegalArgumentException || it is IOException
            } ?: false
    assertTrue(zipThrew)
  }

  @Test
  fun pinGuardEnforcesBackoffClampsSkewAndResetsOnSuccess() {
    val t0 = 1_700_000_000_000L
    var prefs = emptyMap<String, String>()
    repeat(4) {
      val (failures, until) = PinGuard.recordOutcome(prefs, matched = false, nowMillis = t0)
      prefs = mapOf("pin_failures" to failures.toString(), "pin_until" to until.toString())
      assertEquals(0L, PinGuard.remainingSeconds(prefs, t0))
    }
    val expectedDelays = listOf(5L, 15L, 30L, 60L, 300L, 300L)
    for (expected in expectedDelays) {
      val (failures, until) = PinGuard.recordOutcome(prefs, matched = false, nowMillis = t0)
      prefs = mapOf("pin_failures" to failures.toString(), "pin_until" to until.toString())
      assertEquals(expected, PinGuard.remainingSeconds(prefs, t0))
    }
    // Clock jumped backward -> clamp remaining wait to MAX_COOLDOWN_MS (300s).
    val skewed = mapOf("pin_until" to (t0 + 999_999_999L).toString())
    assertEquals(300L, PinGuard.remainingSeconds(skewed, t0))
    assertEquals(0 to 0L, PinGuard.recordOutcome(prefs, matched = true, nowMillis = t0))
    val record = PinHasher.hash("123456".toCharArray())
    repeat(4) {
      val candidate = Random(it).nextInt(100_000, 999_999).toString().toCharArray()
      if (!candidate.contentEquals("123456".toCharArray())) {
        assertFalse(PinHasher.verify(candidate, record))
      }
    }
  }

  @Test
  fun snapshotValidationRejectsBlankIdsInvalidBase64AndInvalidMetadata() {
    val t = sample.trackers.single()
    val bad =
        listOf(
            sample.copy(trackers = listOf(t.copy(id = " "))),
            sample.copy(trackers = listOf(t.copy(category = " "))),
            sample.copy(trackers = listOf(t.copy(unit = ""))),
            sample.copy(streaks = listOf(sample.streaks.single().copy(id = ""))),
            sample.copy(reasons = listOf(Reason("", t.id, "Health"))),
            sample.copy(photos = listOf(Photo("", "aGVsbG8="))),
            sample.copy(photos = listOf(Photo("photo", "not-valid-base64!@#"))),
            sample.copy(photos = listOf(Photo("photo", ""))),
            sample.copy(reviews = listOf(sample.reviews.single().copy(mood = " "))),
            sample.copy(pledges = listOf(sample.pledges.single().copy(id = ""))),
            sample.copy(urges = listOf(sample.urges.single().copy(id = " "))),
            sample.copy(goals = listOf(Goal("g", t.id, "Time", 10.0, " "))),
            sample.copy(symptoms = listOf(Symptom("m", t.id, -1, "Tension", true))),
            sample.copy(answers = listOf(Answer("", "ABC", "Plan"))),
            sample.copy(quotes = listOf(Quote(" ", "Breathe", true, true))),
        )
    bad.forEach { snapshot ->
      assertThrows(IllegalArgumentException::class.java) { snapshot.validate() }
    }
  }

  @Test
  fun csvNeutralizesFormulaTriggersPipesTabsAndNewlines() {
    val payloads =
        listOf("=1+1", "+CMD()", "-2+3", "@SUM(1)", "\t=1", "|cmd", " =1+1", "ok\r\n=CMD")
    for (payload in payloads) {
      val cell = Exports.csvCell(payload)
      assertFalse(cell.contains('\r') || cell.contains('\n'))
      assertTrue(cell.startsWith("\"'") || payload == "ok\r\n=CMD")
    }
    val out = ByteArrayOutputStream()
    Exports.csv(
        sample.copy(
            reviews = listOf(sample.reviews.single().copy(notes = "line1\r\n=EVIL()\nline2")),
            trackers = listOf(sample.trackers.single().copy(name = "|pipe")),
        ),
        out,
    )
    val csv = out.toString("UTF-8")
    assertTrue(csv.contains("\"'|pipe\""))
    assertTrue(csv.contains("line1 =EVIL() line2"))
    assertFalse(csv.contains("\n=EVIL"))
  }
}
