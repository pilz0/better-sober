package foo.pilz.bettersober.domain

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private val random = SecureRandom()

private fun bytes(count: Int) = ByteArray(count).also(random::nextBytes)

private fun derive(password: CharArray, salt: ByteArray): ByteArray {
  val spec = PBEKeySpec(password, salt, 600_000, 256)
  return try {
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
  } finally {
    spec.clearPassword()
  }
}

object PinHasher {
  fun hash(pin: CharArray): String {
    require(pin.size in 6..16 && pin.all { it in '0'..'9' })
    val salt = bytes(16)
    return Base64.getEncoder().encodeToString(salt + derive(pin, salt))
  }

  fun verify(pin: CharArray, record: String): Boolean =
      runCatching {
            val data = Base64.getDecoder().decode(record)
            data.size == 48 &&
                MessageDigest.isEqual(
                    data.copyOfRange(16, 48),
                    derive(pin, data.copyOfRange(0, 16)),
                )
          }
          .getOrDefault(false)
}

object BackupCrypto {
  private val header = "BSG1".toByteArray(Charsets.US_ASCII)

  fun encrypt(input: ByteArray, password: CharArray): ByteArray =
      encrypt(input, 0, input.size, password)

  fun encrypt(input: ByteArray, offset: Int, length: Int, password: CharArray): ByteArray {
    require(password.isNotEmpty())
    val salt = bytes(16)
    val iv = bytes(12)
    val key = derive(password, salt)
    return try {
      val cipher =
          Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(header)
          }
      val prefixSize = header.size + salt.size + iv.size
      val out = ByteArray(prefixSize + cipher.getOutputSize(length))
      header.copyInto(out, destinationOffset = 0)
      salt.copyInto(out, destinationOffset = header.size)
      iv.copyInto(out, destinationOffset = header.size + salt.size)
      val written = cipher.doFinal(input, offset, length, out, prefixSize)
      if (prefixSize + written == out.size) out else out.copyOf(prefixSize + written)
    } finally {
      key.fill(0)
    }
  }

  fun decrypt(input: ByteArray, password: CharArray): ByteArray {
    require(password.isNotEmpty()) { "Enter the backup password." }
    require(input.size >= 48 && headerMatches(input))
    val key = derive(password, input.copyOfRange(4, 20))
    val iv = input.copyOfRange(20, 32)
    return try {
      Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        updateAAD(header)
        doFinal(input, 32, input.size - 32)
      }
    } finally {
      key.fill(0)
    }
  }

  private fun headerMatches(input: ByteArray): Boolean {
    for (i in header.indices) {
      if (input[i] != header[i]) return false
    }
    return true
  }
}

object PinGuard {
  const val MAX_COOLDOWN_MS = 300_000L

  fun cooldownMillis(failures: Int): Long =
      when {
        failures < 5 -> 0L
        failures == 5 -> 5_000L
        failures == 6 -> 15_000L
        failures == 7 -> 30_000L
        failures == 8 -> 60_000L
        else -> MAX_COOLDOWN_MS
      }

  fun remainingSeconds(prefs: Map<String, String>, nowMillis: Long): Long {
    val rawUntil = prefs["pin_until"]?.toLongOrNull() ?: 0L
    val effectiveUntil = minOf(rawUntil, nowMillis + MAX_COOLDOWN_MS)
    return if (effectiveUntil > nowMillis) (effectiveUntil - nowMillis + 999L) / 1000L else 0L
  }

  fun recordOutcome(
      prefs: Map<String, String>,
      matched: Boolean,
      nowMillis: Long,
  ): Pair<Int, Long> {
    if (matched) return 0 to 0L
    val failures = (prefs["pin_failures"]?.toIntOrNull() ?: 0).coerceAtLeast(0) + 1
    val wait = cooldownMillis(failures)
    return failures to if (wait > 0L) nowMillis + wait else 0L
  }
}
