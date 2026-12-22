package id.animasiid.ninjadesa;

/**
 * Tata letak layar desa v2.4.1 (kanvas logis 1280x720), murni Java
 * agar bisa diuji di desktop:
 * - Pil event PENDEK di pojok kiri atas, di bawah panel profil.
 * - Menu Atur = ikon gerigi tanpa teks di pojok kanan bawah.
 * - Tidak ada tombol Sembuh (kanan atas) dan tidak ada tombol Tas
 *   di sisi kiri (Tas cukup di bar bawah).
 */
public final class VillageLayout {
    private VillageLayout() {}

    public static final float DW = 1280f, DH = 720f;

    // Panel profil kiri atas.
    public static final float PROFILE_X = 16f, PROFILE_Y = 14f;
    public static final float PROFILE_W = 520f, PROFILE_H = 104f;

    // Pil event pendek tepat di bawah panel profil, pojok kiri atas.
    public static final float EVENT_PILL_X = 16f, EVENT_PILL_Y = 126f;
    public static final float EVENT_PILL_W = 312f, EVENT_PILL_H = 42f;

    // Ikon gerigi Pengaturan: bundar kecil pojok kanan bawah,
    // di kanan bar tombol bawah dan di atas bar XP (16px terbawah).
    public static final float GEAR_CX = 1228f, GEAR_CY = 662f, GEAR_R = 34f;

    // Bar tombol bawah (6 tombol + MISI tengah); ujung kanan 1140,
    // tidak menabrak gerigi (mulai x 1194).
    public static final float BOTTOM_Y = 636f, BOTTOM_H = 56f, BOTTOM_W = 112f;
    public static final float BOTTOM_LEFT_X = 140f, BOTTOM_RIGHT_X = 796f;
    public static final float BOTTOM_STEP = 116f;
    public static final float BOTTOM_RIGHT_END = BOTTOM_RIGHT_X + 2 * BOTTOM_STEP + BOTTOM_W;

    // Atur Jurus TIDAK lagi melayang di sisi layar (v2.5.0): cukup
    // tombol Jurus di bar bawah + jalan pintas sebelum bertarung.
    public static final String BOTTOM_JURUS_ACTION = "openLoadout";

    // Pil ikon emas & token kanan atas (v2.5.0): dua pil terpisah,
    // ikon koin/token + angka, tanpa tulisan panjang.
    public static final float GOLD_PILL_X = 800f, GOLD_PILL_Y = 14f;
    public static final float GOLD_PILL_W = 224f, GOLD_PILL_H = 64f;
    public static final float TOKEN_PILL_X = 1036f, TOKEN_PILL_Y = 14f;
    public static final float TOKEN_PILL_W = 228f, TOKEN_PILL_H = 64f;

    // Tombol PvP sisi kanan tetap; Sembuh di atasnya dihapus v2.4.1.
    public static final float PVP_CX = 1222f, PVP_CY = 294f, PVP_R = 44f;

    /** Id tombol desa yang TIDAK boleh ada lagi sejak v2.4.1. */
    public static boolean isRemovedVillageButton(String id) {
        return "healFree".equals(id) || "building:tas-kiri".equals(id)
                || "building:pengaturan-kiri".equals(id)
                || "loadoutSide".equals(id);
    }
}
