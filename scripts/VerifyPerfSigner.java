import com.android.apksig.ApkVerifier;
import java.io.File;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Use the SDK verifier's certificate objects, independent of apksigner CLI text and locale. */
public final class VerifyPerfSigner {
    public static void main(String[] args) throws Exception {
        var result = new ApkVerifier.Builder(new File(args[0])).build().verify();
        if (!result.isVerified() || result.getSignerCertificates().size() != 1) {
            throw new SecurityException("Expected one verified APK signer");
        }
        var certificate = result.getSignerCertificates().get(0);
        var actual = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        var expected = HexFormat.of().parseHex(System.getenv("PERF_CERT_SHA256"));
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new SecurityException("Unexpected APK signing identity");
        }
        System.out.println("Verified signer SHA-256: " + HexFormat.of().formatHex(actual));
    }
}
