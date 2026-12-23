package id.animasiid.ninjadesa;

/**
 * Sistem v2.9.0 (semua nama/teks orisinal bahasa Indonesia): Toko Gaya,
 * evolusi & fusi hewan, batas rekrut rekan harian Profil Perak, aturan
 * izin Bluetooth, dan validasi mode tim PvP. Murni Java agar teruji di
 * desktop tanpa Android.
 */
public final class V29 {
    private V29() {}

    // ================= Toko Gaya =================
    /** Jenis gaya: 0 rambut, 1 warna pakaian, 2 ikat kepala, 3 aksesori visual. */
    public static final String[] STYLE_KINDS = {
        "Rambut", "Warna Pakaian", "Ikat Kepala", "Aksesori"};
    public static final class StyleItem {
        public final int id, kind, color, goldPrice, tokenPrice;
        public final boolean goldFree; // gratis khusus Profil Emas Desa
        public final String name, desc;
        StyleItem(int id, int kind, String name, int color, int gold,
                  int token, boolean goldFree, String desc) {
            this.id = id; this.kind = kind; this.name = name;
            this.color = color; this.goldPrice = gold;
            this.tokenPrice = token; this.goldFree = goldFree;
            this.desc = desc;
        }
    }
    public static final StyleItem[] STYLES = {
        // Rambut (0..5): warna rambut baru.
        new StyleItem(0, 0, "Rambut Bara Senja", 0xFFD84315, 800, 0, false,
                "Rambut jingga bara seperti senja di gerbang desa."),
        new StyleItem(1, 0, "Rambut Danau Tenang", 0xFF00838F, 800, 0, false,
                "Rambut biru kehijauan setenang danau cermin."),
        new StyleItem(2, 0, "Rambut Sakura Pagi", 0xFFF48FB1, 1200, 5, false,
                "Rambut merah muda lembut kelopak sakura pagi."),
        new StyleItem(3, 0, "Rambut Perak Kabut", 0xFFB0BEC5, 1500, 8, false,
                "Rambut perak berkilau seperti kabut puncak."),
        new StyleItem(4, 0, "Rambut Emas Lentera", 0xFFFFB300, 0, 0, true,
                "Rambut emas menyala. Gratis Profil Emas Desa."),
        new StyleItem(5, 0, "Rambut Ungu Gerhana", 0xFF4A148C, 2000, 15, false,
                "Rambut ungu gelap gerhana di atas desa."),
        // Warna pakaian (6..11).
        new StyleItem(6, 1, "Pakaian Hutan Bambu", 0xFF2E7D32, 800, 0, false,
                "Pakaian hijau bambu hutan desa."),
        new StyleItem(7, 1, "Pakaian Sungai Jernih", 0xFF0277BD, 800, 0, false,
                "Pakaian biru jernih arus sungai."),
        new StyleItem(8, 1, "Pakaian Pasar Malam", 0xFFAD1457, 1200, 5, false,
                "Pakaian merah muda meriah pasar malam."),
        new StyleItem(9, 1, "Pakaian Gunung Batu", 0xFF5D4037, 1200, 5, false,
                "Pakaian cokelat kokoh gunung batu."),
        new StyleItem(10, 1, "Pakaian Emas Festival", 0xFFF9A825, 0, 0, true,
                "Pakaian emas festival desa. Gratis Profil Emas Desa."),
        new StyleItem(11, 1, "Pakaian Bayangan Malam", 0xFF212121, 2000, 15, false,
                "Pakaian hitam senyap penjaga malam."),
        // Ikat kepala (12..17).
        new StyleItem(12, 2, "Ikat Daun Segar", 0xFF43A047, 600, 0, false,
                "Ikat kepala hijau daun segar."),
        new StyleItem(13, 2, "Ikat Arus Biru", 0xFF1565C0, 600, 0, false,
                "Ikat kepala biru arus sungai."),
        new StyleItem(14, 2, "Ikat Bara Merah", 0xFFC62828, 900, 4, false,
                "Ikat kepala merah bara dapur desa."),
        new StyleItem(15, 2, "Ikat Lentera Jingga", 0xFFEF6C00, 900, 4, false,
                "Ikat kepala jingga lentera pasar malam."),
        new StyleItem(16, 2, "Ikat Emas Desa", 0xFFFFD54F, 0, 0, true,
                "Ikat kepala emas lambang desa. Gratis Profil Emas Desa."),
        new StyleItem(17, 2, "Ikat Ungu Kabut", 0xFF6A1B9A, 1600, 12, false,
                "Ikat kepala ungu kabut puncak."),
        // Aksesori visual (18..23): digambar di komposit karakter 1 bitmap.
        new StyleItem(18, 3, "Kacamata Bintang", 0xFFFFD54F, 1500, 10, false,
                "Kacamata bintang emas yang berkilau."),
        new StyleItem(19, 3, "Syal Lentera", 0xFFEF6C00, 1200, 6, false,
                "Syal jingga hangat berlentera kecil."),
        new StyleItem(20, 3, "Topi Daun Lebar", 0xFF43A047, 1200, 6, false,
                "Topi daun lebar peneduh hutan bambu."),
        new StyleItem(21, 3, "Anting Kristal Arus", 0xFF4FC3F7, 1800, 12, false,
                "Anting kristal biru tetes arus sungai."),
        new StyleItem(22, 3, "Topeng Setengah Bulan", 0xFFECEFF1, 2200, 18, false,
                "Topeng setengah putih bermotif bulan sabit."),
        new StyleItem(23, 3, "Mahkota Mini Emas", 0xFFFFC107, 0, 0, true,
                "Mahkota mini emas desa. Gratis Profil Emas Desa."),
    };

    public static StyleItem style(int id) {
        return id >= 0 && id < STYLES.length ? STYLES[id] : null;
    }
    public static boolean styleOwned(Profile p, int id) {
        return style(id) != null && (p.styleOwnedMask & (1 << id)) != 0;
    }
    /** Harga emas sesudah aturan Profil Emas: gratis sebagian, sisanya diskon 50%. */
    public static int styleGoldPrice(Profile p, StyleItem s) {
        if (s == null) return 0;
        if (p.premiumGold && s.goldFree) return 0;
        return p.premiumGold ? s.goldPrice / 2 : s.goldPrice;
    }
    public static int styleTokenPrice(Profile p, StyleItem s) {
        if (s == null) return 0;
        if (p.premiumGold && s.goldFree) return 0;
        return p.premiumGold ? (s.tokenPrice + 1) / 2 : s.tokenPrice;
    }
    /** Teks harga gaya sesudah aturan Profil Emas. */
    public static String stylePriceText(Profile p, StyleItem s) {
        if (s == null) return "";
        int gold = styleGoldPrice(p, s), token = styleTokenPrice(p, s);
        if (gold == 0 && token == 0) return "Gratis Profil Emas ★";
        StringBuilder b = new StringBuilder();
        if (gold > 0) b.append(DevCheat.fmt(gold)).append(" emas");
        if (token > 0) {
            if (b.length() > 0) b.append(" + ");
            b.append(DevCheat.fmt(token)).append(" token");
        }
        return b.toString();
    }
    /** Beli gaya (sekali, permanen per karakter) lalu langsung dipakai. */
    public static boolean buyStyle(Profile p, int id) {
        StyleItem s = style(id);
        if (s == null || styleOwned(p, id)) return false;
        int gold = styleGoldPrice(p, s), token = styleTokenPrice(p, s);
        if (p.gold < gold || p.token < token) return false;
        p.gold -= gold; p.token -= token;
        p.styleOwnedMask |= (1 << id);
        return equipStyle(p, id);
    }
    /** Pakai gaya yang dimiliki; warna rambut/pakaian/ikat langsung berubah. */
    public static boolean equipStyle(Profile p, int id) {
        StyleItem s = style(id);
        if (s == null || !styleOwned(p, id)) return false;
        p.styleEquipped[s.kind] = id;
        if (s.kind == 0) p.hairColor = s.color;
        else if (s.kind == 1) p.outfitColor = s.color;
        else if (s.kind == 2) p.headbandColor = s.color;
        return true;
    }
    /** Lepas aksesori visual (jenis 3); warna lain tetap seperti terakhir. */
    public static boolean unequipAccessory(Profile p) {
        if (p.styleEquipped[3] < 0) return false;
        p.styleEquipped[3] = -1;
        return true;
    }
    public static void sanitizeStyles(Profile p) {
        p.styleOwnedMask &= (1 << STYLES.length) - 1;
        for (int k = 0; k < 4; k++) {
            int id = p.styleEquipped[k];
            StyleItem s = style(id);
            if (s == null || s.kind != k || !styleOwned(p, id))
                p.styleEquipped[k] = -1;
        }
    }

    // ================= Batas rekrut rekan harian =================
    /**
     * Profil Perak: rekrut rekan baru / mengganti rekan di slot tim
     * maks 1x per hari (tanggal perangkat). Profil Emas bebas.
     * Tim yang sudah terpasang tetap bisa dipakai bertarung; melepas
     * slot dan memindah rekan yang sama antar slot tidak dihitung.
     */
    public static boolean teamChangeAllowed(Profile p, int todayKey) {
        if (p.premiumGold) return true;
        return p.recruitDate != todayKey || p.recruitCountToday < 1;
    }
    public static int teamChangesLeft(Profile p, int todayKey) {
        if (p.premiumGold) return -1; // bebas
        return teamChangeAllowed(p, todayKey) ? 1 : 0;
    }
    static void consumeTeamChange(Profile p, int todayKey) {
        if (p.premiumGold) return;
        if (p.recruitDate != todayKey) {
            p.recruitDate = todayKey;
            p.recruitCountToday = 0;
        }
        p.recruitCountToday++;
    }
    public static String teamLimitText(Profile p, int todayKey) {
        if (p.premiumGold)
            return "Profil Emas Desa: rekrut/ganti rekan bebas setiap hari.";
        return teamChangeAllowed(p, todayKey)
                ? "Profil Perak: sisa rekrut/ganti rekan hari ini 1x."
                : "Profil Perak: batas rekrut/ganti rekan hari ini habis. "
                        + "Tim terpasang tetap bisa bertarung; coba lagi besok.";
    }

    // ================= Evolusi & fusi hewan =================
    public static final int PET_EVO1_LEVEL = 30, PET_EVO2_LEVEL = 60;
    /** Tahap evolusi dari level hewan: 0 dasar, 1 di Lv.30, 2 di Lv.60. */
    public static int petStage(int petLevel) {
        return petLevel >= PET_EVO2_LEVEL ? 2
                : petLevel >= PET_EVO1_LEVEL ? 1 : 0;
    }
    private static final String[][] PET_EVO_NAMES = {
        {"Kucing Bara", "Kucing Bara Agung", "Raja Kucing Bara"},
        {"Burung Sungai", "Elang Sungai Jernih", "Garuda Danau Cermin"},
        {"Katak Daun", "Katak Daun Raksasa", "Penjaga Rawa Daun"},
        {"Rubah Senja", "Rubah Senja Sembilan Api", "Ratu Rubah Lentera"},
        {"Kura Gunung", "Kura Gunung Berlumut Emas", "Benteng Kura Abadi"},
        {"Naga Kecil Awan", "Naga Awan Desa", "Naga Langit Penjaga Desa"},
        {"Naga Kristal Desa", "Naga Kristal Agung", "Naga Kristal Abadi"},
    };
    public static String petName(int petId, int petLevel) {
        if (petId < 0 || petId >= PET_EVO_NAMES.length)
            return petId >= 0 && petId < GameData.PETS.length
                    ? GameData.PETS[petId].name : "Hewan";
        return PET_EVO_NAMES[petId][petStage(petLevel)];
    }
    /** Pengali statistik hewan per tahap evolusi (persen). */
    public static int petStagePercent(int stage) {
        return stage >= 2 ? 240 : stage == 1 ? 160 : 100;
    }
    public static String petEvoText(int petId, int petLevel) {
        int stage = petStage(petLevel);
        if (stage >= 2) return "Evolusi akhir tercapai (Lv.60+).";
        int need = stage == 0 ? PET_EVO1_LEVEL : PET_EVO2_LEVEL;
        return "Berevolusi menjadi " + PET_EVO_NAMES[petId][stage + 1]
                + " di Lv." + need + " (sekarang Lv." + petLevel + ").";
    }
    /** Hewan langka hasil fusi (id 6); tidak dijual, hanya dari fusi Villa. */
    public static final int FUSION_PET_ID = 6;
    /**
     * Fusi dua hewan cadangan di Villa menjadi Naga Kristal Desa.
     * Kedua hewan harus dimiliki, berbeda, dan BUKAN pendamping utama
     * (pendamping tidak pernah terhapus diam-diam). Pemanggil UI wajib
     * meminta konfirmasi dulu. Bila Naga Kristal sudah dimiliki, fusi
     * menaikkan levelnya +5. @return pesan hasil, atau null bila ditolak.
     */
    public static String fusePets(Profile p, int a, int b) {
        if (a == b || a < 0 || b < 0
                || a >= GameData.PETS.length || b >= GameData.PETS.length)
            return null;
        if (a == FUSION_PET_ID || b == FUSION_PET_ID) return null;
        if (!p.petOwned(a) || !p.petOwned(b)) return null;
        if (a == p.petId || b == p.petId) return null; // pendamping aman
        int avg = (p.petLevels[a] + p.petLevels[b]) / 2;
        boolean already = p.petOwned(FUSION_PET_ID);
        p.petsOwned &= ~(1 << a);
        p.petsOwned &= ~(1 << b);
        p.petsOwned |= (1 << FUSION_PET_ID);
        if (already) {
            p.petLevels[FUSION_PET_ID] = Math.min(Profile.MAX_LEVEL,
                    p.petLevels[FUSION_PET_ID] + 5);
        } else {
            p.petLevels[FUSION_PET_ID] = Math.max(1,
                    Math.min(Profile.MAX_LEVEL, avg + 5));
            p.petXps[FUSION_PET_ID] = 0;
            p.petBranches[FUSION_PET_ID] = -1;
        }
        p.clampVitals();
        return petName(FUSION_PET_ID, p.petLevels[FUSION_PET_ID])
                + " Lv." + p.petLevels[FUSION_PET_ID]
                + (already ? " menguat dari fusi!" : " lahir dari fusi!");
    }
    public static String fusionBlockReason(Profile p, int a, int b) {
        if (a < 0 || b < 0) return "Pilih dua hewan cadangan dulu.";
        if (a == b) return "Pilih dua hewan yang berbeda.";
        if (a == FUSION_PET_ID || b == FUSION_PET_ID)
            return "Naga Kristal tidak bisa difusikan lagi.";
        if (!p.petOwned(a) || !p.petOwned(b))
            return "Kedua hewan harus sudah dimiliki.";
        if (a == p.petId || b == p.petId)
            return "Pendamping utama tidak bisa difusikan. "
                    + "Ganti pendamping dulu bila memang ingin memakainya.";
        return null;
    }

    // ================= Bluetooth: aturan izin =================
    /**
     * Izin runtime yang harus diminta saat fitur Bluetooth dipakai.
     * Android 12+ (API 31): BLUETOOTH_CONNECT + BLUETOOTH_SCAN.
     * Di bawahnya izin Bluetooth lama bersifat normal (di manifest),
     * tetapi pencarian perangkat butuh lokasi presisi (API 23-30).
     */
    public static String[] bluetoothPermissions(int sdkInt) {
        if (sdkInt >= 31) return new String[]{
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_SCAN"};
        if (sdkInt >= 23) return new String[]{
            "android.permission.ACCESS_FINE_LOCATION"};
        return new String[0];
    }
    public static boolean bluetoothPermissionOk(int sdkInt,
                                                java.util.Set<String> granted) {
        for (String perm : bluetoothPermissions(sdkInt))
            if (granted == null || !granted.contains(perm)) return false;
        return true;
    }
    public static String bluetoothPermissionText(int sdkInt) {
        return sdkInt >= 31
                ? "Izinkan Bluetooth (perangkat terdekat) agar bisa "
                        + "membuat/mencari ruangan Bluetooth."
                : "Izinkan lokasi agar pencarian perangkat Bluetooth "
                        + "bisa menemukan HP teman di dekatmu.";
    }
    /** UUID layanan RFCOMM Ninja Desa (tetap, sama di kedua HP). */
    public static final String BT_UUID =
            "8f2c4a10-6d3e-4b7a-9c1f-2e5a7b9d0c34";
    public static final String BT_SERVICE_NAME = "NinjaDesaPvP";

    // ================= Mode tim PvP =================
    /** Mode PvP: 1 = 1v1, 2 = 2v2 (pemain+1 rekan), 3 = 3v3 (pemain+2). */
    public static int sanitizeTeamMode(int mode) {
        return mode == 2 || mode == 3 ? mode : 1;
    }
    public static int companionsForMode(int mode) {
        return sanitizeTeamMode(mode) - 1;
    }
    public static String teamModeName(int mode) {
        return sanitizeTeamMode(mode) + "v" + sanitizeTeamMode(mode);
    }
    /**
     * Validasi daftar rekan kiriman lawan (host otoritatif): id sah,
     * tanpa dobel, jumlah sesuai mode. Rekan yang kurang diisi dari
     * daftar berikutnya yang sah; hasil selalu tepat companionsForMode.
     * @return array id rekan tervalidasi, atau null bila mode 1v1.
     */
    public static int[] validateCompanions(int[] ids, int mode) {
        int need = companionsForMode(mode);
        if (need <= 0) return new int[0];
        int[] out = new int[need];
        java.util.Arrays.fill(out, -1);
        int n = 0;
        if (ids != null) {
            for (int id : ids) {
                if (n >= need) break;
                if (Team.companion(id) == null) continue;
                boolean dup = false;
                for (int v : out) if (v == id) dup = true;
                if (!dup) out[n++] = id;
            }
        }
        // Kekurangan rekan: isi rekan desa pertama yang belum dipakai,
        // agar mode tim tetap jalan walau tim lawan belum lengkap.
        for (int id = 0; n < need && id < Team.COMPANIONS.length; id++) {
            boolean dup = false;
            for (int v : out) if (v == id) dup = true;
            if (!dup) out[n++] = id;
        }
        return out;
    }
    /** Rekan tim pemain sendiri untuk mode ini (dari slot tim terpasang). */
    public static int[] myCompanionIds(Profile p, int mode) {
        int need = companionsForMode(mode);
        int[] ids = new int[need];
        java.util.Arrays.fill(ids, -1);
        int n = 0;
        p.sanitizeTeam();
        for (int cid : p.teamIds) {
            if (n >= need) break;
            if (p.companionOwned(cid)) ids[n++] = cid;
        }
        return validateCompanions(ids, mode);
    }
}
