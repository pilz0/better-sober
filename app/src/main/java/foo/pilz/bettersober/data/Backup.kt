package foo.pilz.bettersober.data

import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.validate
import foo.pilz.bettersober.domain.BackupCrypto
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

object Backup {
  private const val LIMIT = 50 * 1024 * 1024
  private const val MAX_JSON_BYTES = LIMIT - 32 * 1024
  private const val COPY_BUFFER_SIZE = 64 * 1024
  private const val UTF8_CHECK_BUFFER_CHARS = 8192

  fun writePlain(data: Snapshot, output: OutputStream) = write(data, null, output)

  fun writeEncrypted(data: Snapshot, password: CharArray, output: OutputStream) {
    require(password.size >= 8) { "Enter a backup password of at least eight characters." }
    write(data, password, output)
  }

  @OptIn(ExperimentalSerializationApi::class)
  private fun write(data: Snapshot, password: CharArray?, output: OutputStream) {
    val buffer = BoundedByteArrayOutputStream(MAX_JSON_BYTES)
    try {
      Json.encodeToStream(data, buffer)
      val encrypted = password != null
      ZipOutputStream(output).use { zip ->
        // Encrypted data is incompressible. Leave room for the archive envelope.
        zip.setLevel(if (encrypted) 0 else 6)
        zip.putNextEntry(ZipEntry(if (encrypted) "journal.gcm" else "journal.json"))
        if (password == null) {
          zip.write(buffer.buffer(), 0, buffer.length())
        } else {
          val payload = BackupCrypto.encrypt(buffer.buffer(), 0, buffer.length(), password)
          try {
            zip.write(payload)
          } finally {
            payload.fill(0)
          }
        }
        zip.closeEntry()
      }
    } finally {
      buffer.buffer().fill(0, 0, buffer.length())
    }
  }

  @OptIn(ExperimentalSerializationApi::class)
  fun read(input: InputStream, password: CharArray, cacheDir: File? = null): Snapshot {
    val path =
        if (cacheDir != null) Files.createTempFile(cacheDir.toPath(), "journal-import-", ".zip")
        else Files.createTempFile("journal-import-", ".zip")
    val file = path.toFile()
    return try {
      file.outputStream().use { copyArchive(input, it) }
      val (name, payload) = readEntry(file)
      var json = payload
      try {
        if (name == "journal.gcm") json = BackupCrypto.decrypt(payload, password)
        requireValidUtf8(json)
        Json.decodeFromStream<Snapshot>(json.inputStream()).also { it.validate() }
      } finally {
        payload.fill(0)
        if (json !== payload) json.fill(0)
      }
    } finally {
      Files.deleteIfExists(path)
    }
  }

  private fun requireValidUtf8(bytes: ByteArray) {
    val decoder =
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    val input = ByteBuffer.wrap(bytes)
    val output = CharBuffer.allocate(UTF8_CHECK_BUFFER_CHARS)
    while (true) {
      val result = decoder.decode(input, output, true)
      if (result.isError) result.throwException()
      if (result.isUnderflow) break
      output.clear()
    }
    output.clear()
    val flushResult = decoder.flush(output)
    if (flushResult.isError) flushResult.throwException()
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
    // Stream-bounded read prevents OOM from a spoofed central-directory size before verifying CRC.
    return ZipInputStream(file.inputStream().buffered()).use { zip ->
      val local = requireNotNull(zip.nextEntry) { "Missing journal entry." }
      require(local.name == entry.name) { "Mismatched ZIP entry." }
      val out = ByteArrayOutputStream(minOf(entry.size.toInt(), 65_536))
      val buffer = ByteArray(8192)
      var total = 0
      while (true) {
        val count = zip.read(buffer)
        if (count < 0) break
        total += count
        require(total <= LIMIT) { "Backup exceeds 50 MiB." }
        out.write(buffer, 0, count)
      }
      require(total.toLong() == entry.size && local.crc == entry.crc) { "Invalid journal entry." }
      require(zip.nextEntry == null) { "Unexpected additional ZIP entry." }
      entry.name to out.toByteArray()
    }
  }

  private fun copyArchive(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(COPY_BUFFER_SIZE)
    var total = 0
    while (true) {
      val count = input.read(buffer)
      if (count < 0) return
      total += count
      require(total <= LIMIT) { "Backup exceeds 50 MiB." }
      output.write(buffer, 0, count)
    }
  }

  private class BoundedByteArrayOutputStream(private val maxBytes: Int) :
      ByteArrayOutputStream(8192) {
    override fun write(b: Int) {
      require(count + 1 <= maxBytes) { "This backup exceeds 50 MiB." }
      super.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
      require(len <= maxBytes - count) { "This backup exceeds 50 MiB." }
      super.write(b, off, len)
    }

    fun buffer(): ByteArray = buf

    fun length(): Int = count
  }
}
