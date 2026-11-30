package foo.pilz.bettersober.domain

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {
  @Test
  fun pinVerifierUsesFreshSaltAndFailsClosed() {
    val pin = "805126".toCharArray()
    val encoded = PinHasher.hash(pin)
    assertNotEquals(encoded, PinHasher.hash(pin))
    assertTrue(PinHasher.verify(pin, encoded))
    assertFalse(PinHasher.verify("000000".toCharArray(), encoded))
    assertFalse(PinHasher.verify(pin, "#invalid"))
    assertFalse(PinHasher.verify(pin, ""))
    assertThrows(IllegalArgumentException::class.java) { PinHasher.hash("short".toCharArray()) }
  }

  @Test
  fun authenticatedEnvelopeRejectsChanges() {
    val pass = "my backup".toCharArray()
    val input = "Unicode Ελληνικά".toByteArray()
    val one = BackupCrypto.encrypt(input, pass)
    assertFalse(one.contentEquals(BackupCrypto.encrypt(input, pass)))
    assertArrayEquals(input, BackupCrypto.decrypt(one, pass))
    assertThrows(AEADBadTagException::class.java) {
      BackupCrypto.decrypt(one, "wrong".toCharArray())
    }
    one[one.lastIndex] = (one.last().toInt() xor 1).toByte()
    assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(one, pass) }
    assertThrows(IllegalArgumentException::class.java) {
      BackupCrypto.decrypt(byteArrayOf(1), pass)
    }
  }
}
