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

  fun encrypt(input: ByteArray, password: CharArray): ByteArray {
    require(password.isNotEmpty())
    val salt = bytes(16)
    val iv = bytes(12)
    return header + salt + iv + crypt(Cipher.ENCRYPT_MODE, input, password, salt, iv)
  }

  fun decrypt(input: ByteArray, password: CharArray): ByteArray {
    require(input.size >= 48 && input.copyOfRange(0, 4).contentEquals(header))
    return crypt(
        Cipher.DECRYPT_MODE,
        input.copyOfRange(32, input.size),
        password,
        input.copyOfRange(4, 20),
        input.copyOfRange(20, 32),
    )
  }

  private fun crypt(
      mode: Int,
      input: ByteArray,
      password: CharArray,
      salt: ByteArray,
      iv: ByteArray,
  ): ByteArray {
    val key = derive(password, salt)
    return try {
      Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        updateAAD(header)
        doFinal(input)
      }
    } finally {
      key.fill(0)
    }
  }
}
