package foo.pilz.bettersober.data

import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.validate
import foo.pilz.bettersober.domain.BackupCrypto
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

object Backup {
  private const val LIMIT = 50 * 1024 * 1024

  fun writePlain(data: Snapshot, output: OutputStream) = write(data, null, output)

  fun writeEncrypted(data: Snapshot, password: CharArray, output: OutputStream) {
    require(password.size >= 8) { "Enter a backup password of at least eight characters." }
    write(data, password, output)
  }

  private fun write(data: Snapshot, password: CharArray?, output: OutputStream) {
    val json = Json.encodeToString(data).toByteArray()
    require(json.size <= LIMIT - 32 * 1024) { "This backup exceeds 50 MiB." }
    val encrypted = password != null
    val payload = if (password == null) json else BackupCrypto.encrypt(json, password)
    ZipOutputStream(output).use {
      // Encrypted data is incompressible. Leave room for the archive envelope.
      it.setLevel(if (encrypted) 0 else 6)
      it.putNextEntry(ZipEntry(if (encrypted) "journal.gcm" else "journal.json"))
      it.write(payload)
      it.closeEntry()
    }
  }

  fun read(input: InputStream, password: CharArray, cacheDir: File? = null): Snapshot {
    val file = File.createTempFile("journal-import-", ".zip", cacheDir)
    return try {
      file.outputStream().use { copyArchive(input, it) }
      val (name, payload) = readEntry(file)
      val json = if (name == "journal.gcm") BackupCrypto.decrypt(payload, password) else payload
      Json.decodeFromString<Snapshot>(json.decodeToString(throwOnInvalidSequence = true)).also {
        it.validate()
      }
    } finally {
      file.delete()
    }
  }

  private fun readEntry(file: File): Pair<String, ByteArray> {
    val entry =
        ZipFile(file).use { archive ->
          require(archive.size() == 1) { "Expected a single journal entry." }
          archive.entries().nextElement()
        }
    require(entry.name in setOf("journal.json", "journal.gcm") && !entry.isDirectory) {
      "Unexpected ZIP entry."
    }
    require(entry.size in 0L..LIMIT.toLong()) { "Backup exceeds 50 MiB." }
    // Check the streamed data and CRC against the archive's central directory before restoring.
    return ZipInputStream(file.inputStream().buffered()).use { zip ->
      val local = requireNotNull(zip.nextEntry) { "Missing journal entry." }
      require(local.name == entry.name) { "Mismatched ZIP entry." }
      val payload = ByteArray(entry.size.toInt())
      DataInputStream(zip).readFully(payload)
      require(zip.read() == -1 && local.crc == entry.crc) { "Invalid journal entry." }
      require(zip.nextEntry == null) { "Unexpected additional ZIP entry." }
      entry.name to payload
    }
  }

  private fun copyArchive(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
      val count = input.read(buffer)
      if (count < 0) return
      total += count
      require(total <= LIMIT) { "Backup exceeds 50 MiB." }
      output.write(buffer, 0, count)
    }
  }
}
