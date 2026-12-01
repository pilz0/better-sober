package foo.pilz.bettersober.privacy

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

object BiometricAuthManager {
  private const val ALIAS = "better-sober.unlock"
  private const val STORE = "AndroidKeyStore"

  fun enroll(context: Context) {
    check(
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    ) {
      "Set up a strong biometric in Android settings first."
    }
    KeyGenerator.getInstance("AES", STORE).run {
      init(
          KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setUserAuthenticationRequired(true)
              .setUserAuthenticationParameters(
                  0,
                  KeyProperties.AUTH_BIOMETRIC_STRONG,
              )
              .setInvalidatedByBiometricEnrollment(true)
              .build()
      )
      generateKey()
    }
  }

  fun unenroll() {
    runCatching {
      val keys = KeyStore.getInstance(STORE).apply { load(null) }
      if (keys.containsAlias(ALIAS)) keys.deleteEntry(ALIAS)
    }
  }

  fun authenticate(activity: FragmentActivity, success: () -> Unit, error: (String) -> Unit) {
    val cipher =
        runCatching {
              val keys = KeyStore.getInstance(STORE).apply { load(null) }
              val key = requireNotNull(keys.getKey(ALIAS, null) as? SecretKey)
              Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            }
            .getOrElse {
              error("Use your PIN, then enable biometrics again in Settings.")
              return
            }
    val challenge = ByteArray(32).also(SecureRandom()::nextBytes)
    val callback =
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            val proof = runCatching { result.cryptoObject?.cipher?.doFinal(challenge) }.getOrNull()
            if (proof?.size == challenge.size + 16) success()
            else error("Authentication could not be verified.")
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            error(errString.toString())
          }
        }
    val info =
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Better Sober")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Use PIN")
            .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        .authenticate(info, BiometricPrompt.CryptoObject(cipher))
  }
}
