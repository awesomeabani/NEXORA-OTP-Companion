package local.privacy.lab;

import android.app.*;
import android.content.Context;
import android.content.pm.*;
import android.os.Bundle;
import android.security.keystore.*;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public final class Probe extends Instrumentation {
    private String mode;
    private final Bundle results = new Bundle();
    private static final String PROVIDER = "AndroidKeyStore";
    private static final String BOUND = "lab.bound";
    private static final byte[] THEME = {98,108,117,101}; // blue
    public void onCreate(Bundle args) {
        super.onCreate(args);
        mode = args == null ? "crypto" : args.getString("mode","crypto");
        start();
    }
    private void test(String label, boolean ok) {
        results.putString(label, ok ? "PASS" : "FAIL");
        if (!ok) throw new AssertionError();
    }
    private SecretKey generate(String alias, boolean bound) throws Exception {
        KeyGenerator gen = KeyGenerator.getInstance("AES", PROVIDER);
        KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes("GCM").setEncryptionPaddings("NoPadding");
        if (bound) spec.setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true);
        gen.init(spec.build());
        return gen.generateKey();
    }
    private Cipher encrypt(SecretKey k) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,k);
        return c;
    }
    private byte[] open(SecretKey k, byte[] iv, byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,iv));
        return c.doFinal(data);
    }
    private void crypto(KeyStore ks) throws Exception {
        String alias = UUID.randomUUID().toString();
        try {
            SecretKey k = generate(alias,false);
            test("nonexportable",k.getEncoded()==null);
            Cipher c = encrypt(k);
            byte[] iv=c.getIV(), data=c.doFinal(THEME);
            test("roundtrip",Arrays.equals(THEME,open((SecretKey)ks.getKey(alias,null),iv,data)));
            test("distinctIV",!Arrays.equals(iv,encrypt(k).getIV()));
            data[0]^=1;
            try { open(k,iv,data); test("tamper",false); }
            catch (AEADBadTagException expected) { test("tamper",true); }
            ks.deleteEntry(alias);
            test("missing",!ks.containsAlias(alias));
        } finally { if (ks.containsAlias(alias)) ks.deleteEntry(alias); }
    }
    public void onStart() {
        try {
            Context ctx=getTargetContext();
            PackageInfo info=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),PackageManager.GET_PERMISSIONS);
            test("isolated",ctx.getPackageName().equals("local.privacy.lab") &&
                (info.requestedPermissions==null || info.requestedPermissions.length==0));
            test("backupOff",(info.applicationInfo.flags & ApplicationInfo.FLAG_ALLOW_BACKUP)==0);
            KeyStore ks=KeyStore.getInstance(PROVIDER);
            ks.load(null);
            File marker=new File(ctx.getFilesDir(),"ocean.demo");
            switch(mode) {
                case "crypto": crypto(ks); break;
                case "seed":
                    try(FileOutputStream out=new FileOutputStream(marker)){out.write(THEME);}
                    test("seed",marker.length()==THEME.length); break;
                case "restore": test("markerAbsent",!marker.exists()); break;
                case "prepare":
                    test("unused",!ks.containsAlias(BOUND));
                    generate(BOUND,true);
                    encrypt((SecretKey)ks.getKey(BOUND,null));
                    test("prepared",true); break;
                case "invalidate":
                    test("aliasPresent",ks.containsAlias(BOUND));
                    try { encrypt((SecretKey)ks.getKey(BOUND,null)); test("invalidated",false); }
                    catch (KeyPermanentlyInvalidatedException expected) { test("invalidated",true); }
                    break;
                case "cleanup":
                    if(ks.containsAlias(BOUND)) ks.deleteEntry(BOUND);
                    test("clean",!marker.exists() || marker.delete()); break;
                default: throw new IllegalArgumentException();
            }
            finish(Activity.RESULT_OK,results);
        } catch(Exception | AssertionError e) {
            results.putString("errorType",e.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED,results);
        }
    }
}
