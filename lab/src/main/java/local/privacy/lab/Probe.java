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
    private static final String ALIAS = "lab.8n.theme";
    private static final UUID PROCESS = UUID.randomUUID();

    private int boot(Context ctx) {
        return android.provider.Settings.Global.getInt(ctx.getContentResolver(),
                android.provider.Settings.Global.BOOT_COUNT, -1);
    }

    private void hardware(SecretKey key) {
        String status = "UNVERIFIED";
        try {
            KeyInfo info = (KeyInfo) SecretKeyFactory.getInstance("AES", PROVIDER)
                    .getKeySpec(key, KeyInfo.class);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                int level = info.getSecurityLevel();
                results.putInt("securityLevel", level);
                if (level == KeyProperties.SECURITY_LEVEL_STRONGBOX ||
                        level == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT) status = "PASS";
                else if (level == KeyProperties.SECURITY_LEVEL_SOFTWARE) status = "FAIL";
            } else {
                status = info.isInsideSecureHardware() ? "PASS" : "FAIL";
            }
        } catch (GeneralSecurityException | RuntimeException unavailable) {
            results.putString("hardwareReason", unavailable.getClass().getSimpleName());
        }
        results.putString("hardwareBacked", status);
    }

    private void persistent(Context ctx, KeyStore ks, File file) throws Exception {
        android.util.AtomicFile store = new android.util.AtomicFile(file);
        int now = boot(ctx);
        if ("create".equals(mode)) {
            test("fresh", !file.exists() && !ks.containsAlias(ALIAS));
            SecretKey key = generate(ALIAS, false);
            Cipher cipher = encrypt(key);
            byte[] iv = cipher.getIV();
            test("ivLength", iv.length == 12);
            byte[] plain = java.nio.ByteBuffer.allocate(24)
                    .putLong(PROCESS.getMostSignificantBits()).putLong(PROCESS.getLeastSignificantBits())
                    .putInt(now).put(THEME).array();
            byte[] sealed = cipher.doFinal(plain);
            FileOutputStream out = store.startWrite();
            try {
                out.write(iv);
                out.write(sealed);
                store.finishWrite(out);
            } catch (IOException failure) {
                store.failWrite(out);
                throw failure;
            }
        }
        test("keyPresent", ks.containsAlias(ALIAS));
        SecretKey key = (SecretKey) ks.getKey(ALIAS, null);
        test("nonexportable", key != null && key.getEncoded() == null);
        hardware(key);
        test("recordSize", file.length() == 52);
        byte[] record = store.readFully();
        byte[] iv = Arrays.copyOf(record, 12);
        byte[] sealed = Arrays.copyOfRange(record, 12, record.length);
        java.nio.ByteBuffer data = java.nio.ByteBuffer.wrap(open(key, iv, sealed));
        UUID writer = new UUID(data.getLong(), data.getLong());
        int previous = data.getInt();
        byte[] value = new byte[4];
        data.get(value);
        test("authenticatedTheme", Arrays.equals(value, THEME));
        sealed[0] ^= 1;
        try { open(key, iv, sealed); test("tamper", false); }
        catch (AEADBadTagException expected) { test("tamper", true); }
        if (!"create".equals(mode)) {
            test("newProcess", !writer.equals(PROCESS));
            if (previous < 0 || now < 0) results.putString(mode, "UNVERIFIED");
            else test(mode, "reboot".equals(mode) ? now > previous : now == previous);
        }
    }

    private void policy(Context ctx) throws Exception {
        results.putString("cloudRestore", "UNVERIFIED");
        results.putString("magicTransfer", "UNVERIFIED");
        if (android.os.Build.VERSION.SDK_INT < 31) {
            results.putString("extractionRules", "UNVERIFIED");
            return;
        }
        try (android.content.res.XmlResourceParser xml =
                     ctx.getResources().getXml(R.xml.data_extraction_rules)) {
            String section = "";
            Set<String> missing = new HashSet<>();
            for (String group : new String[]{"cloud-backup", "device-transfer"})
                for (String domain : new String[]{"root","file","database","sharedpref","external",
                        "device_root","device_file","device_database","device_sharedpref"})
                    missing.add(group + "/" + domain);
            while (xml.next() != xml.END_DOCUMENT) {
                if (xml.getEventType() != xml.START_TAG) continue;
                if (xml.getDepth() == 2) section = xml.getName();
                if (xml.getDepth() == 3 && "exclude".equals(xml.getName())
                        && ".".equals(xml.getAttributeValue(null,"path")))
                    missing.remove(section + "/" + xml.getAttributeValue(null,"domain"));
            }
            test("extractionRules", missing.isEmpty());
        }
    }

    public void onStart() {
        try {
            Context ctx=getTargetContext();
            PackageInfo info=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),PackageManager.GET_PERMISSIONS);
            test("isolated",ctx.getPackageName().equals("local.privacy.lab.n8") &&
                (info.requestedPermissions==null || info.requestedPermissions.length==0));
            test("backupOff",(info.applicationInfo.flags & ApplicationInfo.FLAG_ALLOW_BACKUP)==0);
            KeyStore ks=KeyStore.getInstance(PROVIDER);
            ks.load(null);
            File marker=new File(ctx.getFilesDir(),"ocean.demo");
            File encrypted = new File(ctx.getNoBackupFilesDir(), "theme.gcm");
            switch(mode) {
                case "create":
                case "restart":
                case "reboot": persistent(ctx, ks, encrypted); break;
                case "policy": policy(ctx); break;
                case "destination":
                    policy(ctx);
                    test("noMarker", !marker.exists());
                    test("noCiphertext", !encrypted.exists());
                    test("noKey", !ks.containsAlias(ALIAS));
                    break;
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
            results.putString("execution","FAIL");
            results.putString("errorType",e.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED,results);
        }
    }
}
