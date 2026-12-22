package id.animasiid.ninjadesa;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manifest pembaruan (update.json) dari repo GitHub privat.
 * Parser JSON kecil buatan sendiri agar bisa diuji di desktop tanpa
 * dependensi Android. Semua nilai divalidasi ketat: nama berkas tanpa
 * path traversal, hash hex 64, ukuran dalam batas wajar.
 *
 * Contoh:
 * {
 *   "versionCode": 3,
 *   "versionName": "1.0.2",
 *   "notes": "Catatan rilis Bahasa Indonesia",
 *   "apkSha256": "<64 hex>",
 *   "apkSize": 123456,
 *   "patches": [
 *     {"fromVersionCode": 2, "files": ["patch-2-ke-3.gz.b64"],
 *      "sha256": "<64 hex dari gabungan teks b64>", "downloadBytes": 12345}
 *   ],
 *   "full": {"files": ["NinjaDesa.apk.gz.b64.000"], "downloadBytes": 99999,
 *            "sha256": "<64 hex dari gabungan teks b64>"}
 * }
 */
public final class UpdateManifest {
    public static final int MAX_DOWNLOAD_BYTES = 32 * 1024 * 1024;
    public static final int MAX_FILES = 64;

    public final int versionCode;
    public final String versionName;
    public final String notes;
    public final String apkSha256;
    public final long apkSize;
    public final List<Patch> patches;
    public final Full full; // boleh null

    public static final class Patch {
        public final int fromVersionCode;
        public final List<String> files;
        public final String sha256;
        public final long downloadBytes;

        Patch(int from, List<String> files, String sha, long bytes) {
            this.fromVersionCode = from;
            this.files = files;
            this.sha256 = sha;
            this.downloadBytes = bytes;
        }
    }

    public static final class Full {
        public final List<String> files;
        public final String sha256;
        public final long downloadBytes;

        Full(List<String> files, String sha, long bytes) {
            this.files = files;
            this.sha256 = sha;
            this.downloadBytes = bytes;
        }
    }

    private UpdateManifest(int vc, String vn, String notes, String sha, long size,
                           List<Patch> patches, Full full) {
        this.versionCode = vc;
        this.versionName = vn;
        this.notes = notes;
        this.apkSha256 = sha;
        this.apkSize = size;
        this.patches = patches;
        this.full = full;
    }

    /** Patch delta untuk versi terpasang, atau null bila tidak ada. */
    public Patch patchFor(int currentVersionCode) {
        for (Patch p : patches) if (p.fromVersionCode == currentVersionCode) return p;
        return null;
    }

    public static UpdateManifest parse(String json) {
        if (json == null || json.length() > 256 * 1024)
            throw new IllegalArgumentException("manifest kosong/terlalu besar");
        Object root = new Json(json).parseValue();
        Map<String, Object> m = asObject(root, "manifest");
        int vc = (int) reqLong(m, "versionCode", 1, 1_000_000);
        String vn = reqString(m, "versionName", 32);
        if (!vn.matches("[0-9A-Za-z.\\-]{1,32}"))
            throw new IllegalArgumentException("versionName tidak sah");
        String notes = optString(m, "notes", "", 2000);
        String sha = reqSha(m, "apkSha256");
        long size = reqLong(m, "apkSize", 1024, DeltaPatch.MAX_APK_BYTES);

        List<Patch> patches = new ArrayList<>();
        Object pObj = m.get("patches");
        if (pObj != null) {
            List<Object> arr = asArray(pObj, "patches");
            if (arr.size() > 32) throw new IllegalArgumentException("terlalu banyak patch");
            for (Object o : arr) {
                Map<String, Object> pm = asObject(o, "patch");
                int from = (int) reqLong(pm, "fromVersionCode", 1, 1_000_000);
                if (from >= vc) throw new IllegalArgumentException("patch dari versi tidak lebih lama");
                List<String> files = reqFiles(pm);
                String psha = reqSha(pm, "sha256");
                long bytes = reqLong(pm, "downloadBytes", 1, MAX_DOWNLOAD_BYTES);
                patches.add(new Patch(from, files, psha, bytes));
            }
        }
        Full full = null;
        Object fObj = m.get("full");
        if (fObj != null) {
            Map<String, Object> fm = asObject(fObj, "full");
            full = new Full(reqFiles(fm), reqSha(fm, "sha256"),
                    reqLong(fm, "downloadBytes", 1, MAX_DOWNLOAD_BYTES));
        }
        if (patches.isEmpty() && full == null)
            throw new IllegalArgumentException("manifest tanpa patch maupun berkas utuh");
        return new UpdateManifest(vc, vn, notes, sha, size, patches, full);
    }

    // ---------- validasi ----------
    static boolean isSha256(String s) {
        if (s == null || s.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }

    static boolean isSafeFileName(String s) {
        if (s == null || s.isEmpty() || s.length() > 128) return false;
        if (s.contains("..") || s.startsWith(".") || s.startsWith("-")) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object o, String what) {
        if (!(o instanceof Map)) throw new IllegalArgumentException(what + " bukan objek JSON");
        return (Map<String, Object>) o;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asArray(Object o, String what) {
        if (!(o instanceof List)) throw new IllegalArgumentException(what + " bukan larik JSON");
        return (List<Object>) o;
    }

    private static long reqLong(Map<String, Object> m, String key, long min, long max) {
        Object v = m.get(key);
        if (!(v instanceof Number)) throw new IllegalArgumentException(key + " hilang/bukan angka");
        double d = ((Number) v).doubleValue();
        if (d != Math.floor(d) || d < min || d > max)
            throw new IllegalArgumentException(key + " di luar batas");
        return (long) d;
    }

    private static String reqString(Map<String, Object> m, String key, int maxLen) {
        Object v = m.get(key);
        if (!(v instanceof String) || ((String) v).isEmpty() || ((String) v).length() > maxLen)
            throw new IllegalArgumentException(key + " hilang/terlalu panjang");
        return (String) v;
    }

    private static String optString(Map<String, Object> m, String key, String def, int maxLen) {
        Object v = m.get(key);
        if (v == null) return def;
        if (!(v instanceof String) || ((String) v).length() > maxLen)
            throw new IllegalArgumentException(key + " tidak sah");
        return (String) v;
    }

    private static String reqSha(Map<String, Object> m, String key) {
        String s = reqString(m, key, 64).toLowerCase(java.util.Locale.ROOT);
        if (!isSha256(s)) throw new IllegalArgumentException(key + " bukan SHA-256 hex");
        return s;
    }

    private static List<String> reqFiles(Map<String, Object> m) {
        List<String> files = new ArrayList<>();
        Object single = m.get("file");
        if (single != null) {
            if (!(single instanceof String) || !isSafeFileName((String) single))
                throw new IllegalArgumentException("nama berkas tidak aman");
            files.add((String) single);
            return files;
        }
        Object arrObj = m.get("files");
        if (arrObj == null) throw new IllegalArgumentException("daftar berkas hilang");
        List<Object> arr = asArray(arrObj, "files");
        if (arr.isEmpty() || arr.size() > MAX_FILES)
            throw new IllegalArgumentException("jumlah berkas tidak wajar");
        for (Object o : arr) {
            if (!(o instanceof String) || !isSafeFileName((String) o))
                throw new IllegalArgumentException("nama berkas tidak aman");
            files.add((String) o);
        }
        return files;
    }

    // ---------- parser JSON minimal ----------
    static final class Json {
        private final String s;
        private int pos;

        Json(String s) { this.s = s; }

        Object parseValue() {
            Object v = value();
            ws();
            if (pos != s.length()) throw new IllegalArgumentException("sisa teks setelah JSON");
            return v;
        }

        private void ws() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        private char peek() {
            ws();
            if (pos >= s.length()) throw new IllegalArgumentException("JSON terpotong");
            return s.charAt(pos);
        }

        private Object value() {
            char c = peek();
            switch (c) {
                case '{': return object();
                case '[': return array();
                case '"': return string();
                case 't': expect("true"); return Boolean.TRUE;
                case 'f': expect("false"); return Boolean.FALSE;
                case 'n': expect("null"); return null;
                default: return number();
            }
        }

        private void expect(String lit) {
            if (!s.startsWith(lit, pos)) throw new IllegalArgumentException("JSON tidak sah");
            pos += lit.length();
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            pos++; // {
            if (peek() == '}') { pos++; return m; }
            while (true) {
                String key = string();
                if (peek() != ':') throw new IllegalArgumentException("JSON: ':' hilang");
                pos++;
                m.put(key, value());
                char c = peek();
                if (c == ',') { pos++; continue; }
                if (c == '}') { pos++; return m; }
                throw new IllegalArgumentException("JSON: ',' atau '}' hilang");
            }
        }

        private List<Object> array() {
            List<Object> list = new ArrayList<>();
            pos++; // [
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(value());
                char c = peek();
                if (c == ',') { pos++; continue; }
                if (c == ']') { pos++; return list; }
                throw new IllegalArgumentException("JSON: ',' atau ']' hilang");
            }
        }

        private String string() {
            if (peek() != '"') throw new IllegalArgumentException("JSON: string diharapkan");
            pos++;
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (pos >= s.length()) throw new IllegalArgumentException("JSON: string terpotong");
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("JSON: escape terpotong");
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length())
                                throw new IllegalArgumentException("JSON: \\u terpotong");
                            int code = Integer.parseInt(s.substring(pos, pos + 4), 16);
                            pos += 4;
                            sb.append((char) code);
                            break;
                        default:
                            throw new IllegalArgumentException("JSON: escape tidak dikenal");
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Number number() {
            int start = pos;
            while (pos < s.length() && "+-0123456789.eE".indexOf(s.charAt(pos)) >= 0) pos++;
            if (start == pos) throw new IllegalArgumentException("JSON: nilai tidak dikenal");
            try {
                return Double.parseDouble(s.substring(start, pos));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("JSON: angka tidak sah");
            }
        }
    }
}
