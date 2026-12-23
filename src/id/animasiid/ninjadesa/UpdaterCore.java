package id.animasiid.ninjadesa;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Inti pembaruan yang bebas dependensi Android (bisa diuji di desktop):
 * konstanta repo, penggabungan Base64 berpotong, gzip, dan SHA-256.
 *
 * Repo pembaruan bersifat PUBLIK, jadi unduhan default tanpa token lewat
 * raw.githubusercontent.com. Token GitHub hanya opsi tersembunyi bila
 * suatu saat repo dijadikan privat lagi.
 */
public final class UpdaterCore {
    public static final String REPO_OWNER = "dumyryzen203";
    public static final String REPO_NAME = "Ninja-Desa-Update";
    public static final String REPO_BRANCH = "main";
    public static final String MANIFEST_FILE = "update.json";

    /** Versi aplikasi ini; naikkan bersama AndroidManifest.xml tiap rilis. */
    public static final int CURRENT_VERSION_CODE = 16;
    public static final String CURRENT_VERSION_NAME = "2.7.0";
    public static final String PACKAGE_NAME = "id.animasiid.ninjadesa";

    private UpdaterCore() {}

    /** URL publik tanpa token (default). */
    public static String rawUrl(String fileName) {
        if (!UpdateManifest.isSafeFileName(fileName))
            throw new IllegalArgumentException("nama berkas tidak aman");
        return "https://raw.githubusercontent.com/" + REPO_OWNER + "/" + REPO_NAME
                + "/" + REPO_BRANCH + "/" + fileName;
    }

    /** URL GitHub API contents (hanya bila token opsional diisi). */
    public static String apiUrl(String fileName) {
        if (!UpdateManifest.isSafeFileName(fileName))
            throw new IllegalArgumentException("nama berkas tidak aman");
        return "https://api.github.com/repos/" + REPO_OWNER + "/" + REPO_NAME
                + "/contents/" + fileName + "?ref=" + REPO_BRANCH;
    }

    /** Host yang boleh dihubungi updater (semua HTTPS, semua GitHub). */
    public static boolean isAllowedHost(String host) {
        if (host == null) return false;
        switch (host) {
            case "raw.githubusercontent.com":
            case "api.github.com":
            case "media.githubusercontent.com":
            case "objects.githubusercontent.com":
            case "codeload.github.com":
                return true;
            default:
                return false;
        }
    }

    /**
     * Gabungkan potongan teks Base64 lalu decode sekali.
     * Pelajaran FileBebas: potongan dibuat selaras kelipatan 4 dan
     * aplikasi menggabungkan dulu sebelum decode, jadi tidak ada
     * potongan yang terpotong di tengah kuantum Base64.
     */
    public static byte[] decodeBase64Chunks(List<String> chunks) {
        if (chunks == null || chunks.isEmpty())
            throw new IllegalArgumentException("tidak ada potongan Base64");
        StringBuilder sb = new StringBuilder();
        for (String chunk : chunks) {
            if (chunk == null) throw new IllegalArgumentException("potongan kosong");
            String clean = chunk.replaceAll("\\s+", "");
            if (clean.length() % 4 != 0)
                throw new IllegalArgumentException("potongan Base64 tidak selaras kelipatan 4");
            sb.append(clean);
        }
        try {
            return Base64.getDecoder().decode(sb.toString());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Base64 tidak sah");
        }
    }

    /** Buka gzip dengan batas ukuran hasil. */
    public static byte[] gunzip(byte[] gz, int maxBytes) throws Exception {
        if (gz == null || gz.length == 0) throw new IllegalArgumentException("gzip kosong");
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(gz));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > maxBytes)
                    throw new IllegalArgumentException("hasil gzip terlalu besar");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 tidak tersedia", e);
        }
    }

    public static String sha256HexUtf8(String text) {
        return sha256Hex(text.getBytes(StandardCharsets.UTF_8));
    }

    /** SHA-256 gabungan teks potongan (sesuai manifest). */
    public static String sha256OfChunks(List<String> chunks) {
        StringBuilder sb = new StringBuilder();
        for (String c : chunks) sb.append(c.replaceAll("\\s+", ""));
        return sha256HexUtf8(sb.toString());
    }

    /** Ukuran ramah Bahasa Indonesia, mis. "38 KB" / "1,2 MB". */
    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024.0) + " KB";
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(java.util.Locale.ROOT, "%.1f MB", mb).replace('.', ',');
    }
}
