package id.animasiid.ninjadesa;

/**
 * Pengaturan grafik Low/Medium/High (v2.5.0), murni Java agar bisa
 * diuji di desktop. Pengguna merasa game berat di Infinix NOTE 30,
 * jadi bawaan pembaruan ini Medium: aset dimuat lebih kecil dan
 * partikel dikurangi, pengguna bisa naik ke High kapan pun.
 */
public final class GraphicsQuality {
    private GraphicsQuality() {}

    public static final int LOW = 0, MEDIUM = 1, HIGH = 2;
    public static final int DEFAULT = MEDIUM;
    public static final String[] NAMES = {"Low", "Medium", "High"};
    public static final String[] DESCS = {
        "Paling ringan: layar diam tidak digambar ulang, gambar "
                + "seukuran tampil, partikel/animasi latar mati.",
        "Seimbang (bawaan): gambar lebih tajam, partikel sedikit, "
                + "animasi latar seperlunya.",
        "Penuh seperti sebelumnya: gambar resolusi penuh, partikel "
                + "dan animasi latar lengkap.",
    };

    public static int sanitize(int q) {
        return q < LOW ? LOW : q > HIGH ? HIGH : q;
    }

    /** Skala ukuran decode aset (permille): Low 1/2, Medium 3/4, High penuh. */
    public static int assetScalePermille(int q) {
        switch (sanitize(q)) {
            case LOW: return 500;
            case MEDIUM: return 750;
            default: return 1000;
        }
    }

    /** Ukuran decode efektif untuk kebutuhan maxDim pada tingkat q. */
    public static int scaledMaxDim(int maxDim, int q) {
        return Math.max(96, maxDim * assetScalePermille(q) / 1000);
    }

    /** Jumlah partikel dari jumlah dasar: Low 0, Medium 1/3, High penuh. */
    public static int particleCount(int base, int q) {
        switch (sanitize(q)) {
            case LOW: return 0;
            case MEDIUM: return Math.max(1, base / 3);
            default: return base;
        }
    }

    /** Animasi latar (kelopak, kunang-kunang, awan bergerak) aktif? */
    public static boolean animatedBackground(int q) {
        return sanitize(q) != LOW;
    }

    /** Batas cache bitmap: Low kecil, Medium sedang, High seperti v2.4.1. */
    public static long cacheBytes(int q) {
        switch (sanitize(q)) {
            case LOW: return 16L * 1024 * 1024;
            case MEDIUM: return 32L * 1024 * 1024;
            default: return 56L * 1024 * 1024;
        }
    }

    /**
     * Jeda gambar ulang SAAT animasi berjalan (v2.5.1): Low 50 ms
     * (~20 fps), Medium 33 ms (~30 fps), High 50 ms seperti semula.
     * Saat layar diam tidak ada gambar ulang berkala di Low sama
     * sekali (lihat needsPeriodicFrame) — itulah penghemat terbesar.
     */
    public static int frameIntervalMs(int q) {
        switch (sanitize(q)) {
            case LOW: return 50;
            case MEDIUM: return 33;
            default: return 50;
        }
    }

    /**
     * Perlukah menggambar ulang berkala sekarang? Animasi yang sedang
     * berjalan (serangan, pratinjau) selalu perlu di semua tingkat.
     * Layar diam yang hanya beranimasi latar (desa/slot/pertarungan
     * menunggu giliran): Low TIDAK, Medium/High ya.
     */
    public static boolean needsPeriodicFrame(int q, boolean animatedScreen,
                                             boolean animActive,
                                             boolean previewActive) {
        if (animActive || previewActive) return true;
        if (sanitize(q) == LOW) return false;
        return animatedScreen;
    }

    // ---- Kelas aset untuk batas decode (v2.5.1) ----
    public static final int CLS_BG = 0, CLS_BUILDING = 1, CLS_CHAR = 2,
            CLS_ICON = 3, CLS_UI = 4;

    /** Kelas aset dari nama berkas, untuk batas decode per kelas. */
    public static int assetClass(String name) {
        if (name == null) return CLS_UI;
        if (name.startsWith("bg_")) return CLS_BG;
        if (name.startsWith("building_")) return CLS_BUILDING;
        if (name.startsWith("icon_")) return CLS_ICON;
        if (name.startsWith("char_") || name.startsWith("pet_")
                || name.startsWith("enemy_") || name.startsWith("weapon_"))
            return CLS_CHAR;
        return CLS_UI;
    }

    /**
     * Batas keras sisi terpanjang hasil decode per kelas aset.
     * Low dibatasi dekat ukuran tampil nyata di desain 1280x720:
     * latar 960, bangunan 320, karakter/hewan/musuh 384, ikon 160.
     */
    public static int decodeCap(int q, int cls) {
        switch (sanitize(q)) {
            case LOW:
                switch (cls) {
                    case CLS_BG: return 960;
                    case CLS_BUILDING: return 320;
                    case CLS_CHAR: return 384;
                    case CLS_ICON: return 160;
                    default: return 640;
                }
            case MEDIUM:
                switch (cls) {
                    case CLS_BG: return 1280;
                    case CLS_BUILDING: return 512;
                    case CLS_CHAR: return 640;
                    case CLS_ICON: return 256;
                    default: return 1024;
                }
            default:
                switch (cls) {
                    case CLS_BG: return 2560;
                    case CLS_BUILDING: return 1024;
                    case CLS_CHAR: return 1024;
                    case CLS_ICON: return 512;
                    default: return 1024;
                }
        }
    }

    /**
     * Ukuran decode yang benar-benar diminta untuk satu aset.
     * requestMaxDim dari pemanggil = 2x ukuran tampil (desain).
     * Low decode seukuran tampil (1x), Medium 1,5x, High 2x seperti
     * semula, lalu dipotong batas keras kelas aset. Sebelum v2.5.1
     * hasil akhirnya dibulatkan KE ATAS ke bucket 192/384/768/1280
     * dan downsampling membiarkan hasil sampai 2x bucket, sehingga
     * bangunan tampil 248px ter-decode 512px dan lapisan karakter
     * tampil ~202px ter-decode 512px — cache Low 16 MB terlampaui
     * satu layar desa dan bitmap di-decode ulang terus.
     */
    public static int decodeTarget(String name, int requestMaxDim, int q) {
        int display = Math.max(24, requestMaxDim / 2);
        int permille;
        switch (sanitize(q)) {
            case LOW: permille = 1000; break;
            case MEDIUM: permille = 1500; break;
            default: permille = 2000; break;
        }
        int target = Math.max(24, display * permille / 1000);
        return Math.min(target, decodeCap(q, assetClass(name)));
    }

    /** Lebar lapisan statis offscreen (latar+bangunan/panel) per tingkat. */
    public static int staticLayerWidth(int q) {
        switch (sanitize(q)) {
            case LOW: return 960;
            case MEDIUM: return 1280;
            default: return 1600;
        }
    }

    public static int staticLayerHeight(int q) {
        return staticLayerWidth(q) * 9 / 16;
    }

    /**
     * Kunci lapisan statis: berubah hanya bila tingkat grafik atau
     * varian layar berubah, jadi lapisan yang sama dipakai ulang
     * antarframe dan dibangun ulang tepat saat perlu.
     */
    public static String staticLayerKey(int q, String variant) {
        return sanitize(q) + ":" + staticLayerWidth(q) + ":" + variant;
    }

    public static boolean staticLayerReusable(String builtKey, int q,
                                              String variant) {
        return builtKey != null && builtKey.equals(staticLayerKey(q, variant));
    }

    /** Guncangan layar & filter bitmap mahal: mati di Low. */
    public static boolean screenShake(int q) { return sanitize(q) != LOW; }
    public static boolean bitmapFilter(int q) { return sanitize(q) != LOW; }
}
