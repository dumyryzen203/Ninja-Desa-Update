package id.animasiid.ninjadesa;

/**
 * Palet dan pemetaan aset grafis orisinal Ninja Desa (v1.2.0).
 *
 * Semua warna, lambang, dan aturan gambar di berkas ini dibuat sendiri
 * untuk proyek ini dan digambar prosedural dengan Canvas di
 * MainActivity. Tidak ada aset gambar/suara/code dari game lain.
 * Kelas ini murni Java (tanpa Android) agar bisa diuji di desktop.
 */
public final class Art {
    private Art() {}

    // Urutan elemen sama dengan GameData.ELEMENTS:
    // 0 Api, 1 Air, 2 Petir, 3 Tanah, 4 Angin, -1 umum.
    public static final int[] ELEMENT_ACCENT = {
        0xFFFF6D00, 0xFF29B6F6, 0xFFFFD600, 0xFFA1887F, 0xFF66BB6A
    };
    public static final int[] ELEMENT_LIGHT = {
        0xFFFFCC80, 0xFFB3E5FC, 0xFFFFF59D, 0xFFD7CCC8, 0xFFC8E6C9
    };
    public static final int[] ELEMENT_DARK = {
        0xFFBF360C, 0xFF01579B, 0xFFF57F17, 0xFF4E342E, 0xFF1B5E20
    };
    public static final int GENERAL_ACCENT = 0xFF8E6BC8;
    public static final int GENERAL_LIGHT = 0xFFE1D5F5;
    public static final int GENERAL_DARK = 0xFF4527A0;

    /** Elemen sah 0..4; nilai lain dianggap jurus umum (-1). */
    public static int safeElement(int element) {
        return element >= 0 && element < ELEMENT_ACCENT.length ? element : -1;
    }

    public static int accent(int element) {
        int e = safeElement(element);
        return e < 0 ? GENERAL_ACCENT : ELEMENT_ACCENT[e];
    }

    public static int light(int element) {
        int e = safeElement(element);
        return e < 0 ? GENERAL_LIGHT : ELEMENT_LIGHT[e];
    }

    public static int dark(int element) {
        int e = safeElement(element);
        return e < 0 ? GENERAL_DARK : ELEMENT_DARK[e];
    }

    /** Warna syal/trim pakaian mengikuti elemen karakter. */
    public static int outfitTrim(int element) {
        return accent(element);
    }

    /**
     * Jenis lambang ikon jurus. Jurus elemen memakai lambang elemennya
     * (0..4); jurus umum/eksklusif/event 20..45 masing-masing punya
     * lambang sendiri (5..30) agar ikon mudah dibedakan.
     */
    public static int skillIconKind(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        if (s == null) return 5;
        if (s.element >= 0) return s.element;
        return 5 + Math.max(0, Math.min(37, s.id - 20)); // 20..57 -> kind 5..42
    }

    /** Tingkat visual jurus 0..3 (jumlah titik emas di ikon). */
    public static int skillTier(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        if (s == null) return 0;
        if (s.element >= 0) return Math.max(0, Math.min(3, s.id % 4));
        if (s.power >= 85) return 3;
        if (s.power >= 55) return 2;
        if (s.power >= 30) return 1;
        return 0;
    }

    /** Warna pendamping hewan (perut/telinga/sayap) per jenis hewan. */
    public static final int[] PET_BELLY = {
        0xFFFFF3E0, 0xFFE1F5FE, 0xFFF1F8E9, 0xFFFFF8E1, 0xFFEFEBE9, 0xFFF3E5F5, 0xFFE0F7FA
    };
    public static final int[] PET_ACCENT = {
        0xFFD84315, 0xFF0277BD, 0xFF33691E, 0xFFBF360C, 0xFF4E342E, 0xFF6A1B9A, 0xFF00838F
    };

    public static int petBelly(int petId) {
        return petId >= 0 && petId < PET_BELLY.length ? PET_BELLY[petId] : 0xFFFFF3E0;
    }

    public static int petAccent(int petId) {
        return petId >= 0 && petId < PET_ACCENT.length ? PET_ACCENT[petId] : 0xFF6D4C41;
    }

    // Sepuluh bangunan desa + warna Acara Terbatas: atap, dinding, trim.
    public static final int[] BUILDING_ROOF = {
        0xFFB71C1C, 0xFF1565C0, 0xFFEF6C00, 0xFF6A1B9A, 0xFF2E7D32,
        0xFF00838F, 0xFFAD1457, 0xFF5D4037, 0xFF37474F, 0xFF33691E
    };
    public static final int[] BUILDING_WALL = {
        0xFFFFF3D6, 0xFFEAF2FB, 0xFFFFF0DC, 0xFFF3EAFB, 0xFFEFF7E4,
        0xFFE6F4F5, 0xFFFBEAF1, 0xFFF1E7D8, 0xFFECEFF1, 0xFFF0F4E2
    };
    public static final int[] BUILDING_TRIM = {
        0xFFFFD54F, 0xFF90CAF9, 0xFFFFCC80, 0xFFCE93D8, 0xFFA5D6A7,
        0xFF80DEEA, 0xFFF48FB1, 0xFFBCAAA4, 0xFFFFAB91, 0xFFC5E1A5
    };

    public static int buildingRoof(int idx) {
        return BUILDING_ROOF[Math.floorMod(idx, BUILDING_ROOF.length)];
    }

    public static int buildingWall(int idx) {
        return BUILDING_WALL[Math.floorMod(idx, BUILDING_WALL.length)];
    }

    public static int buildingTrim(int idx) {
        return BUILDING_TRIM[Math.floorMod(idx, BUILDING_TRIM.length)];
    }

    /** Campur dua warna ARGB; f=0 hasil a, f=1 hasil b. */
    public static int blend(int a, int b, float f) {
        float t = Math.max(0f, Math.min(1f, f));
        int alpha = Math.round(((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (alpha << 24) | (r << 16) | (g << 8) | bl;
    }

    /** Gelapkan (f negatif) atau terangkan (f positif) warna, alfa tetap. */
    public static int shade(int color, float f) {
        int alpha = color & 0xFF000000;
        if (f >= 0) return alpha | (blend(color, 0xFFFFFFFF, Math.min(1f, f)) & 0x00FFFFFF);
        return alpha | (blend(color, 0xFF000000, Math.min(1f, -f)) & 0x00FFFFFF);
    }

    /** Kemiringan badan saat menyerang: 0 di awal/akhir, 1 di tengah. */
    public static float attackLean(float frac) {
        float t = Math.max(0f, Math.min(1f, frac));
        return (float) Math.sin(t * Math.PI);
    }
}
