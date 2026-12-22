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
        "Paling ringan: gambar dimuat setengah ukuran, partikel dan "
                + "animasi latar dimatikan. Untuk HP yang terasa berat.",
        "Seimbang (bawaan): gambar tiga per empat ukuran, partikel "
                + "sedikit, animasi latar seperlunya.",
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

    /** Jeda gambar ulang animasi: Low lebih jarang agar CPU ringan. */
    public static int frameIntervalMs(int q) {
        switch (sanitize(q)) {
            case LOW: return 120;
            case MEDIUM: return 70;
            default: return 50;
        }
    }
}
