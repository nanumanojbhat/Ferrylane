import com.android.apksig.ApkSigner;
import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;
import com.android.apksig.ApkVerifier;

public class Sign {
    public static void main(String[] a) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pw = System.getenv("KS_PASS").toCharArray();
        try (FileInputStream in = new FileInputStream(a[0])) { ks.load(in, pw); }
        var signer = new ApkSigner.SignerConfig.Builder("ferrylane", (PrivateKey) ks.getKey("ferrylane", pw),
                List.of((X509Certificate) ks.getCertificate("ferrylane"))).build();
        new ApkSigner.Builder(List.of(signer)).setInputApk(new File(a[1])).setOutputApk(new File(a[2]))
                .setMinSdkVersion(35).setV1SigningEnabled(false).setV2SigningEnabled(true)
                .setV3SigningEnabled(true).build().sign();
        var r = new ApkVerifier.Builder(new File(a[2])).build().verify();
        System.out.println("verified=" + r.isVerified() + " v2=" + r.isVerifiedUsingV2Scheme()
                + " v3=" + r.isVerifiedUsingV3Scheme() + " errors=" + r.getErrors());
        if (!r.isVerified()) System.exit(1);
    }
}
