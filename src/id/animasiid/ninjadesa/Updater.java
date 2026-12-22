package id.animasiid.ninjadesa;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.net.ssl.HttpsURLConnection;

/**
 * Pembaruan di dalam aplikasi lewat repo GitHub PUBLIK
 * dumyryzen203/Ninja-Desa-Update (tanpa token, hemat kuota karena
 * mengunduh patch delta, bukan APK utuh).
 *
 * Token GitHub hanya opsi tersembunyi: bila diisi, unduhan memakai
 * GitHub API contents dengan token itu (untuk repo privat). Token
 * disimpan terenkripsi Android Keystore, tidak pernah di-log dan
 * hanya dikirim ke api.github.com.
 *
 * Keamanan: hanya HTTPS ke host GitHub, manifest divalidasi ketat,
 * SHA-256 patch/APK diverifikasi, package+versi+tanda tangan APK
 * hasil diperiksa sebelum instal ditawarkan. Gagal verifikasi =
 * batal aman; save tidak disentuh.
 */
public final class Updater {
    private static final String PREFS = "ninjadesa_update";
    private static final String KEY_TOKEN = "token_enc";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    private static final String KEYSTORE_ALIAS = "ninjadesa_update_token";
    private static final int MAX_MANIFEST_BYTES = 256 * 1024;

    private Updater() {}

    public interface Callback {
        void onStatus(String msg);
        void onProgress(long done, long total);
        void onManifest(UpdateManifest manifest);
        void onReadyToInstall(File apk, UpdateManifest manifest);
        void onError(String msg);
    }

    // ---------- token opsional (tersembunyi) ----------
    public static boolean hasToken(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_TOKEN);
    }

    public static void saveToken(Context ctx, String token) throws Exception {
        String enc = TokenCrypto.encrypt(keystoreKey(), token.trim());
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TOKEN, enc).apply();
    }

    public static void deleteToken(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_TOKEN).apply();
    }

    private static String loadToken(Context ctx) {
        try {
            String enc = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_TOKEN, null);
            if (enc == null) return null;
            String token = TokenCrypto.decrypt(keystoreKey(), enc);
            return token.isEmpty() ? null : token;
        } catch (Exception e) {
            return null; // token rusak: anggap tidak ada, jangan crash
        }
    }

    private static SecretKey keystoreKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEYSTORE_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) ks.getEntry(KEYSTORE_ALIAS, null)).getSecretKey();
        }
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return gen.generateKey();
    }

    // ---------- cek otomatis maks 1x/hari ----------
    public static boolean autoCheckDue(Context ctx) {
        long last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_CHECK, 0);
        return System.currentTimeMillis() - last > 24L * 60 * 60 * 1000;
    }

    private static void markChecked(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
    }

    // ---------- jaringan ----------
    private interface Progress { void onBytes(long done); }

    private static byte[] fetch(Context ctx, String fileName, int maxBytes,
                                Progress progress) throws Exception {
        String token = loadToken(ctx);
        String url = token != null ? UpdaterCore.apiUrl(fileName) : UpdaterCore.rawUrl(fileName);
        return fetchUrl(url, token, maxBytes, progress);
    }

    private static byte[] fetchUrl(String url, String token, int maxBytes,
                                   Progress progress) throws Exception {
        String current = url;
        for (int hop = 0; hop <= 5; hop++) {
            URL u = new URL(current);
            if (!"https".equals(u.getProtocol()) || !UpdaterCore.isAllowedHost(u.getHost()))
                throw new IllegalArgumentException("alamat unduhan tidak diizinkan");
            HttpsURLConnection conn = (HttpsURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "NinjaDesa-Updater/1.0.1");
            // Token hanya dikirim ke api.github.com, tidak ke host redirect.
            if (token != null && "api.github.com".equals(u.getHost())) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Accept", "application/vnd.github.raw");
                conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IllegalStateException("pengalihan tanpa alamat");
                current = new URL(u, loc).toString();
                continue;
            }
            if (code == 404)
                throw new IllegalStateException("berkas pembaruan tidak ditemukan di repo");
            if (code == 401 || code == 403)
                throw new IllegalStateException(token != null
                        ? "token GitHub ditolak; periksa atau hapus token di Pengaturan"
                        : "GitHub menolak permintaan; coba lagi nanti");
            if (code != 200)
                throw new IllegalStateException("unduhan gagal (kode " + code + ")");
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (out.size() + n > maxBytes)
                        throw new IllegalArgumentException("unduhan melebihi batas ukuran");
                    out.write(buf, 0, n);
                    if (progress != null) progress.onBytes(out.size());
                }
                return out.toByteArray();
            } finally {
                conn.disconnect();
            }
        }
        throw new IllegalStateException("terlalu banyak pengalihan");
    }

    // ---------- alur utama ----------
    public static void checkForUpdate(final Context ctx, final Handler ui, final Callback cb) {
        new Thread(() -> {
            try {
                post(ui, () -> cb.onStatus("Memeriksa pembaruan…"));
                byte[] data = fetch(ctx, UpdaterCore.MANIFEST_FILE, MAX_MANIFEST_BYTES, null);
                UpdateManifest manifest = UpdateManifest.parse(
                        new String(data, StandardCharsets.UTF_8));
                markChecked(ctx);
                post(ui, () -> cb.onManifest(manifest));
            } catch (Exception e) {
                post(ui, () -> cb.onError(friendly(e)));
            }
        }, "ninjadesa-update-check").start();
    }

    public static void downloadUpdate(final Context ctx, final Handler ui,
                                      final UpdateManifest manifest, final Callback cb) {
        new Thread(() -> {
            try {
                File apk = doDownload(ctx, ui, manifest, cb);
                post(ui, () -> cb.onReadyToInstall(apk, manifest));
            } catch (Exception e) {
                post(ui, () -> cb.onError(friendly(e)));
            }
        }, "ninjadesa-update-download").start();
    }

    private static File doDownload(Context ctx, Handler ui,
                                   UpdateManifest manifest, Callback cb) throws Exception {
        int current = UpdaterCore.CURRENT_VERSION_CODE;
        UpdateManifest.Patch patch = manifest.patchFor(current);
        List<String> files;
        String expectedChunkSha;
        long totalBytes;
        // Pakai patch hanya bila benar-benar lebih kecil dari unduhan utuh.
        boolean delta = patch != null && (manifest.full == null
                || patch.downloadBytes < manifest.full.downloadBytes);
        if (delta) {
            files = patch.files;
            expectedChunkSha = patch.sha256;
            totalBytes = patch.downloadBytes;
            post(ui, () -> cb.onStatus("Mengunduh patch delta "
                    + UpdaterCore.formatBytes(patch.downloadBytes) + "…"));
        } else if (manifest.full != null) {
            files = manifest.full.files;
            expectedChunkSha = manifest.full.sha256;
            totalBytes = manifest.full.downloadBytes;
            post(ui, () -> cb.onStatus("Tidak ada patch untuk versi ini; mengunduh APK utuh "
                    + UpdaterCore.formatBytes(manifest.full.downloadBytes) + "…"));
        } else {
            throw new IllegalStateException(
                    "tidak ada patch untuk versi terpasang dan tidak ada berkas utuh");
        }

        // Unduh semua potongan teks Base64 dengan progres gabungan.
        List<String> chunks = new ArrayList<>();
        long[] doneBase = {0};
        for (String file : files) {
            byte[] data = fetch(ctx, file, UpdateManifest.MAX_DOWNLOAD_BYTES,
                    done -> post(ui, () -> cb.onProgress(doneBase[0] + done, totalBytes)));
            doneBase[0] += data.length;
            chunks.add(new String(data, StandardCharsets.UTF_8));
        }
        if (!UpdaterCore.sha256OfChunks(chunks).equals(expectedChunkSha))
            throw new IllegalStateException("unduhan rusak (hash tidak cocok), dibatalkan");

        byte[] gz = UpdaterCore.decodeBase64Chunks(chunks);
        byte[] payload = UpdaterCore.gunzip(gz,
                delta ? DeltaPatch.MAX_APK_BYTES : DeltaPatch.MAX_APK_BYTES);

        byte[] newApk;
        if (delta) {
            post(ui, () -> cb.onStatus("Menerapkan patch ke aplikasi terpasang…"));
            byte[] oldApk = readInstalledApk(ctx);
            newApk = DeltaPatch.apply(oldApk, payload);
        } else {
            newApk = payload;
        }

        if (newApk.length != manifest.apkSize)
            throw new IllegalStateException("ukuran APK hasil tidak cocok, dibatalkan");
        if (!UpdaterCore.sha256Hex(newApk).equals(manifest.apkSha256))
            throw new IllegalStateException("APK hasil rusak (hash tidak cocok), dibatalkan");

        File dir = new File(ctx.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs())
            throw new IllegalStateException("tidak bisa membuat folder pembaruan");
        File out = new File(dir, "NinjaDesa-update.apk");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(newApk);
        }
        verifyArchive(ctx, out, manifest);
        return out;
    }

    private static byte[] readInstalledApk(Context ctx) throws Exception {
        String sourceDir = ctx.getApplicationInfo().sourceDir;
        File f = new File(sourceDir);
        if (f.length() > DeltaPatch.MAX_APK_BYTES)
            throw new IllegalStateException("APK terpasang terlalu besar");
        try (FileInputStream in = new FileInputStream(f);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /** Periksa package, versi lebih baru, dan tanda tangan sama. */
    private static void verifyArchive(Context ctx, File apk, UpdateManifest manifest) {
        PackageManager pm = ctx.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (archive == null)
            throw new IllegalStateException("APK hasil tidak bisa dibaca Android, dibatalkan");
        if (!UpdaterCore.PACKAGE_NAME.equals(archive.packageName))
            throw new IllegalStateException("package APK hasil berbeda, dibatalkan");
        long archiveVc = Build.VERSION.SDK_INT >= 28
                ? archive.getLongVersionCode() : archive.versionCode;
        if (archiveVc != manifest.versionCode || archiveVc <= UpdaterCore.CURRENT_VERSION_CODE)
            throw new IllegalStateException("versi APK hasil tidak sesuai, dibatalkan");
        try {
            PackageInfo installed = pm.getPackageInfo(ctx.getPackageName(), flags);
            Set<String> a = certDigests(installed);
            Set<String> b = certDigests(archive);
            if (a.isEmpty() || !a.equals(b))
                throw new IllegalStateException("tanda tangan APK hasil berbeda, dibatalkan");
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException("tidak bisa memeriksa tanda tangan aplikasi");
        }
    }

    private static Set<String> certDigests(PackageInfo info) {
        Set<String> out = new HashSet<>();
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            sigs = info.signingInfo.getApkContentsSigners();
        } else {
            sigs = info.signatures;
        }
        if (sigs != null) {
            for (Signature s : sigs) out.add(UpdaterCore.sha256Hex(s.toByteArray()));
        }
        return out;
    }

    // ---------- instalasi ----------
    /**
     * Buka pemasang Android. Mengembalikan false bila izin
     * "instal aplikasi tidak dikenal" belum diberikan (layar
     * pengaturan dibuka; pengguna kembali lalu menekan Instal lagi).
     */
    public static boolean install(Context ctx, File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + ctx.getPackageName()));
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(settings);
            return false;
        }
        Uri uri = new Uri.Builder()
                .scheme("content")
                .authority(ApkProvider.AUTHORITY)
                .appendPath(apk.getName())
                .build();
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
        return true;
    }

    private static void post(Handler ui, Runnable r) {
        if (ui != null) ui.post(r);
        else r.run();
    }

    private static String friendly(Exception e) {
        String msg = e.getMessage();
        if (msg == null || msg.isEmpty()) msg = e.getClass().getSimpleName();
        // Pesan jaringan mentah dibuat ramah; token tidak pernah ada di pesan.
        if (msg.contains("Unable to resolve host") || msg.contains("No address associated"))
            return "tidak ada koneksi internet; game tetap bisa dimainkan offline";
        if (msg.contains("timed out") || msg.contains("timeout"))
            return "koneksi terlalu lambat; coba lagi nanti";
        return msg;
    }
}
