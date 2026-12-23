package id.animasiid.ninjadesa;

/**
 * Alat performa murni Java (diuji di desktop):
 * - HudText: string HUD ter-cache (v2.5.1).
 * - TextFitCache: hasil penyesuaian teks ter-cache (v2.5.2) agar
 *   measureText tidak berulang tiap frame untuk label yang sama.
 * - FrameStats: pengukuran gambar sungguhan untuk Info Performa
 *   di Pengaturan (v2.5.2) — waktu onDraw, FPS, redraw/detik.
 */
public final class Perf {
    private Perf() {}

    public static final class HudText {
        private long goldVal = Long.MIN_VALUE, tokenVal = Long.MIN_VALUE;
        private String goldText = "", tokenText = "";
        private int hpVal = Integer.MIN_VALUE, hpMax = Integer.MIN_VALUE;
        private String hpText = "";
        private int cpVal = Integer.MIN_VALUE, cpMax = Integer.MIN_VALUE;
        private String cpText = "";
        /** Berapa kali string benar-benar dibuat ulang (untuk uji). */
        public int rebuilds = 0;

        public String gold(long v) {
            if (v != goldVal) {
                goldVal = v;
                goldText = DevCheat.fmt(v);
                rebuilds++;
            }
            return goldText;
        }

        public String token(long v) {
            if (v != tokenVal) {
                tokenVal = v;
                tokenText = DevCheat.fmt(v);
                rebuilds++;
            }
            return tokenText;
        }

        public String hp(int v, int max) {
            if (v != hpVal || max != hpMax) {
                hpVal = v; hpMax = max;
                hpText = "HP " + v + "/" + max;
                rebuilds++;
            }
            return hpText;
        }

        public String cp(int v, int max) {
            if (v != cpVal || max != cpMax) {
                cpVal = v; cpMax = max;
                cpText = "CP " + v + "/" + max;
                rebuilds++;
            }
            return cpText;
        }
    }

    /** Cache hasil TextFit: kunci teks+lebar+ukuran+tebal. */
    public static final class TextFitCache {
        private final java.util.LinkedHashMap<String, TextFit.Fitted> map =
                new java.util.LinkedHashMap<>(64, 0.75f, true);
        public int hits = 0, misses = 0;

        public TextFit.Fitted fit(String text, float maxW, float size,
                                  float minSize, boolean bold,
                                  TextFit.Measurer m) {
            String key = (bold ? "b" : "p") + (int) maxW + ":" + (int) size
                    + ":" + (int) minSize + ":" + text;
            TextFit.Fitted f = map.get(key);
            if (f != null) { hits++; return f; }
            misses++;
            f = TextFit.fit(text, maxW, size, minSize, m);
            map.put(key, f);
            if (map.size() > 384) {
                java.util.Iterator<String> it = map.keySet().iterator();
                it.next(); it.remove();
            }
            return f;
        }

        public int size() { return map.size(); }
        public void clear() { map.clear(); }
    }

    /**
     * Statistik frame dari pengukuran nyata di HP pengguna.
     * record() dipanggil sesudah onDraw dengan durasi nanoTime
     * dan cap waktu ms; angka ditampilkan di Info Performa.
     */
    public static final class FrameStats {
        private final long[] stamps = new long[180];
        private int head = 0, count = 0;
        private long totalNs = 0;
        private long lastStampMs = -1;
        public long frames = 0;
        public double lastDrawMs = 0;
        public double maxDrawMs = 0;

        public void record(long durationNs, long nowMs) {
            frames++;
            totalNs += Math.max(0, durationNs);
            lastDrawMs = durationNs / 1_000_000.0;
            if (lastDrawMs > maxDrawMs) maxDrawMs = lastDrawMs;
            stamps[head] = nowMs;
            head = (head + 1) % stamps.length;
            if (count < stamps.length) count++;
            lastStampMs = nowMs;
        }

        public double avgDrawMs() {
            return frames == 0 ? 0 : totalNs / 1_000_000.0 / frames;
        }

        /** Gambar ulang dalam 1 detik terakhir dari cap waktu nyata. */
        public int redrawsPerSec(long nowMs) {
            int n = 0;
            for (int i = 0; i < count; i++)
                if (nowMs - stamps[i] < 1000) n++;
            return n;
        }

        /** FPS dari jeda dua frame terakhir (0 bila diam >1 detik). */
        public double lastFps(long nowMs) {
            if (count < 2 || lastStampMs < 0 || nowMs - lastStampMs > 1000)
                return 0;
            long prev = stamps[(head - 2 + stamps.length) % stamps.length];
            long gap = lastStampMs - prev;
            return gap <= 0 ? 0 : 1000.0 / gap;
        }

        public void reset() {
            head = 0; count = 0; totalNs = 0; frames = 0;
            lastDrawMs = 0; maxDrawMs = 0; lastStampMs = -1;
        }
    }

    /**
     * Baris Info Performa untuk panel Pengaturan: {judul, subjudul}.
     * v2.7.0 perbaikan crash: panel lama membaca perf[3] padahal
     * perfInfoLines hanya mengembalikan 3 baris, sehingga membuka
     * Pengaturan selalu ArrayIndexOutOfBounds di onDraw. Helper ini
     * aman untuk array null/kurang dari 3 baris.
     */
    public static String[][] perfRows(String[] lines) {
        String a = lines != null && lines.length > 0 && lines[0] != null
                ? lines[0] : "Grafik belum terukur";
        String b = lines != null && lines.length > 1 && lines[1] != null
                ? lines[1] : "Gambar belum terukur";
        String c = lines != null && lines.length > 2 && lines[2] != null
                ? lines[2] : "Cache belum terukur";
        return new String[][]{
            {"Info Performa (screenshot untuk laporan)", a},
            {b, c},
            {"Screenshot 3 baris ini bila masih berat.",
                    "Kirim screenshot Pengaturan untuk laporan."},
        };
    }

    /** Format satu angka desimal gaya Indonesia (koma). */
    public static String oneDecimal(double v) {
        long t = Math.round(v * 10);
        return (t / 10) + "," + Math.abs(t % 10);
    }
}
