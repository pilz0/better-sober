import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import foo.pilz.bettersober.data.Backup;
import foo.pilz.bettersober.domain.BackupCrypto;
import foo.pilz.bettersober.domain.PinHasher;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public final class BackupFuzzer {
  private BackupFuzzer() {}

  public static void fuzzerTestOneInput(FuzzedDataProvider data) {
    byte mode = data.consumeByte();
    byte[] payload = data.consumeRemainingAsBytes();
    char[] secret = "fuzz-passphrase".toCharArray();

    switch (mode & 0x03) {
      case 0:
        try {
          Backup.INSTANCE.read(new ByteArrayInputStream(payload), secret, null);
        } catch (RuntimeException | java.io.IOException ignored) {
          // Expected validation or archive parsing rejection on untrusted input.
        }
        break;
      case 1:
        try {
          BackupCrypto.INSTANCE.decrypt(payload, secret);
        } catch (RuntimeException | java.security.GeneralSecurityException ignored) {
          // Expected authentication or envelope rejection on corrupted ciphertext.
        }
        break;
      default:
        String record = new String(payload, StandardCharsets.UTF_8);
        PinHasher.INSTANCE.verify("123456".toCharArray(), record);
        break;
    }
  }
}
