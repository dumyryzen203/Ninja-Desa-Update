package id.animasiid.ninjadesa;

/**
 * Deskriptor gambar & animasi katalog orisinal Ninja Desa v2.0.0.
 *
 * Setiap senjata, pakaian, aksesori, ramuan, jurus, hewan, dan musuh
 * misi punya deskriptor sendiri (bentuk, warna utama/pendamping/aksen,
 * pola, kelangkaan) dan setiap jurus serta senjata punya id animasi
 * serang sendiri. Semua digambar prosedural dengan Canvas di
 * MainActivity; tidak ada aset dari game lain. Kelas ini murni Java
 * (tanpa Android) agar cakupan dan keunikannya bisa diuji di desktop.
 */
public final class CatalogArt {
    private CatalogArt() {}

    // Urutan varian dalam tiap slot mengikuti urutan kemunculan di
    // GameData.ITEMS. Bentuk = slot * 100 + varian, jadi unik per item.
    public static int variantOf(GameData.Item it) {
        int v = 0;
        for (GameData.Item other : GameData.ITEMS) {
            if (other.id == it.id) return v;
            if (other.slot == it.slot) v++;
        }
        return v;
    }

    public static int countSlot(int slot) {
        int n = 0;
        for (GameData.Item it : GameData.ITEMS) if (it.slot == slot) n++;
        return n;
    }

    // Warna utama per slot+varian (bilah/bahan pakaian/botol).
    private static final int[][] PRIMARY = {
        // Senjata: kunai, katana bambu, pedang sungai, pedang penjaga,
        // shuriken bambu, belati arus, tongkat lentera, busur hutan,
        // sabit bulan, cakar baja, rantai jangkar, kipas badai,
        // tombak bambu, kapak kayu, pedang kembar daun, tongkat naga.
        {0xFFCFD8DC, 0xFFD7B98A, 0xFF81D4FA, 0xFFFFD54F,
         0xFFAED581, 0xFF4FC3F7, 0xFF8D5A2B, 0xFF6D4C41,
         0xFFECEFF1, 0xFFB0BEC5, 0xFF78909C, 0xFF66BB6A,
         0xFF9CCC65, 0xFFBCAAA4, 0xFF43A047, 0xFF8E6BC8,
         // v2.1.0: kunai chunin, katana jounin, sabit anbu, tongkat kage,
         // pedang petir, busur bulan, kapak gerbang, pedang lima warna,
         // kunai daun misi, shuriken sungai, kipas lentera, tombak bintang.
         0xFF2E7D32, 0xFF1565C0, 0xFF263238, 0xFFFFF8E1,
         0xFFFFD54F, 0xFFECEFF1, 0xFF6D4C41, 0xFFAD1457,
         0xFF66BB6A, 0xFF29B6F6, 0xFFFFB74D, 0xFF7E57C2},
        // Pakaian: latihan, rompi hijau, jubah festival, jubah kepala,
        // sakura, sungai, lentera, kabut, armor bambu, bara, petir, lima warna.
        {0xFF90A4AE, 0xFF2E7D32, 0xFFAD1457, 0xFF6A1B9A,
         0xFFF48FB1, 0xFF1565C0, 0xFFEF6C00, 0xFF7E7AA8,
         0xFF558B2F, 0xFF263238, 0xFFF9A825, 0xFF37474F,
         // v2.1.0: rompi chunin, jubah jounin, jubah anbu, jubah kage,
         // armor kabut, jubah badai, mantel terakhir, rompi jalan,
         // jubah arus, mantel kabut, jubah bintang.
         0xFF43A047, 0xFF0D47A1, 0xFF212121, 0xFFFFF3D6,
         0xFF78909C, 0xFF00695C, 0xFF4A148C, 0xFF8D5A2B,
         0xFF0277BD, 0xFF5E35B1, 0xFF283593},
        // Ikat kepala
        {0xFFBCAAA4, 0xFF1565C0, 0xFFC62828, 0xFFFFD54F,
         0xFFF48FB1, 0xFF29B6F6, 0xFFFB8C00, 0xFF66BB6A,
         0xFF8E6BC8, 0xFFFFC107},
        // Sarung tangan
        {0xFFD7CCC8, 0xFF8D5A2B, 0xFF78909C, 0xFFF9A825,
         0xFFE65100, 0xFFB3E5FC, 0xFF546E7A, 0xFF6A1B9A,
         0xFF795548, 0xFFFFD54F},
        // Sepatu
        {0xFFA1887F, 0xFF42A5F5, 0xFF37474F, 0xFF66BB6A,
         0xFFF48FB1, 0xFF1E88E5, 0xFFFB8C00, 0xFF00ACC1,
         0xFF5E35B1},
        // Jimat
        {0xFF66BB6A, 0xFF29B6F6, 0xFF8D6E63, 0xFFAB47BC,
         0xFFF48FB1, 0xFFFFB74D, 0xFF4FC3F7, 0xFF8E6BC8,
         // v2.1.0: jimat chunin/jounin/anbu/kage + naga danau
         0xFF43A047, 0xFFCFD8DC, 0xFF263238, 0xFFFFD54F, 0xFF00838F},
        // Ramuan (slot -1 -> indeks 6)
        {0xFFE53935, 0xFFB71C1C, 0xFF1E88E5, 0xFFFFA726, 0xFFAD1457, 0xFF4527A0},
    };
    private static final int[][] SECONDARY = {
        {0xFF5D4037, 0xFF2E7D32, 0xFF01579B, 0xFF6A1B9A,
         0xFF558B2F, 0xFF01579B, 0xFFFFB74D, 0xFF43A047,
         0xFF6A1B9A, 0xFF37474F, 0xFF263238, 0xFFFFD54F,
         0xFF33691E, 0xFF5D4037, 0xFFFFD54F, 0xFFFFD54F,
         0xFFFFD54F, 0xFFCFD8DC, 0xFFCE93D8, 0xFFFFC107,
         0xFF263238, 0xFF7E57C2, 0xFFFFD54F, 0xFF29B6F6,
         0xFFFFFFFF, 0xFFFFECB3, 0xFFC62828, 0xFFFFD54F},
        {0xFFECEFF1, 0xFFA5D6A7, 0xFFFFD54F, 0xFFFFD54F,
         0xFFFFFFFF, 0xFFB3E5FC, 0xFFFFECB3, 0xFFD1C4E9,
         0xFFDCE775, 0xFFE65100, 0xFF263238, 0xFFFFD54F,
         0xFFFFD54F, 0xFFCFD8DC, 0xFFCE93D8, 0xFFFFC107,
         0xFFECEFF1, 0xFF80CBC4, 0xFFFFD54F, 0xFFD7CCC8,
         0xFFB3E5FC, 0xFFD1C4E9, 0xFFFFD54F},
        {0xFF8D6E63, 0xFFBBDEFB, 0xFFFFCDD2, 0xFF8D6E00,
         0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFECB3, 0xFFFFD54F,
         0xFFFFD54F, 0xFF6A1B9A},
        {0xFF8D6E63, 0xFF5D4037, 0xFF37474F, 0xFF263238,
         0xFFFFD54F, 0xFFFFFFFF, 0xFFCFD8DC, 0xFFFFD54F,
         0xFFBCAAA4, 0xFF263238},
        {0xFF6D4C41, 0xFFFFFFFF, 0xFF263238, 0xFFFFFFFF,
         0xFFFFFFFF, 0xFFB3E5FC, 0xFFFFECB3, 0xFFB2EBF2,
         0xFFFFD54F},
        {0xFFC8E6C9, 0xFFB3E5FC, 0xFFD7CCC8, 0xFFF3E5F5,
         0xFFFFFFFF, 0xFFFFECB3, 0xFFE1F5FE, 0xFFFFD54F,
         0xFFFFECB3, 0xFF1565C0, 0xFFCE93D8, 0xFF6A1B9A, 0xFFB2EBF2},
        {0xFFFFCDD2, 0xFFFF8A80, 0xFFBBDEFB, 0xFFFFECB3, 0xFFF8BBD0, 0xFFD1C4E9},
    };

    private static int slotIndex(int slot) { return slot < 0 ? 6 : Math.min(5, slot); }

    public static int primary(GameData.Item it) {
        int[] arr = PRIMARY[slotIndex(it.slot)];
        return arr[Math.floorMod(variantOf(it), arr.length)];
    }

    public static int secondary(GameData.Item it) {
        int[] arr = SECONDARY[slotIndex(it.slot)];
        return arr[Math.floorMod(variantOf(it), arr.length)];
    }

    /** Aksen kelangkaan: perunggu, perak, emas, ungu legenda. */
    public static final int[] RARITY_COLORS = {0xFFBCAAA4, 0xFFCFD8DC, 0xFFFFD54F, 0xFFCE93D8};
    public static final String[] RARITY_NAMES = {"Biasa", "Bagus", "Langka", "Legenda"};

    public static int rarity(GameData.Item it) {
        if (it.exclusive) return 3; // hadiah eksklusif selalu Legenda
        if (it.tokenPrice >= 18 || it.price >= 4500) return 3;
        if (it.tokenPrice > 0 || it.price >= 1600) return 2;
        if (it.price >= 650) return 1;
        return 0;
    }

    /** Level saran tampil di kartu (bukan syarat pakai). */
    public static int itemLevel(GameData.Item it) {
        if (it.reqLevel > 0) return it.reqLevel; // syarat resmi v2.5.0
        if (it.id >= 70) {
            // v2.1.0: hadiah ujian/misi + perlengkapan Lv.55-100.
            int[] lv = {20, 40, 80, 100, 20, 40, 80, 100, 20, 40, 80, 100,
                    55, 65, 80, 95, 55, 70, 90, 60, 62, 66, 68, 85, 88,
                    1, 1, 10, 30, 55, 80, 10, 30, 55, 80};
            int i = it.id - 70;
            return i < lv.length ? lv[i] : 100;
        }
        if (it.consumable()) return 1;
        int v = variantOf(it);
        if (it.slot == 0) {
            int[] lv = {1, 5, 12, 20, 3, 8, 10, 14, 16, 18, 22, 24, 26, 30, 34, 40};
            return lv[Math.floorMod(v, lv.length)];
        }
        return Math.min(45, 1 + v * 4 + it.slot);
    }

    /** Pola hiasan 0..5: polos, garis, titik, gelombang, bintang, api. */
    public static int pattern(GameData.Item it) {
        return Math.floorMod(variantOf(it) * 2 + slotIndex(it.slot), 6);
    }

    /** Kunci deskriptor unik untuk pengujian keunikan gambar katalog. */
    public static String itemKey(int itemId) {
        GameData.Item it = GameData.item(itemId);
        if (it == null) return "tidak-ada";
        return it.slot + ":" + variantOf(it) + ":" + primary(it) + ":"
                + secondary(it) + ":" + pattern(it) + ":" + rarity(it);
    }

    // ---------- Animasi senjata ----------
    public static final String[] WEAPON_ANIM_NAMES = {
        "Lempar Kunai Berputar", "Ayunan Katana Bambu", "Tebasan Gelombang Sungai",
        "Tebasan Emas Penjaga", "Shuriken Bambu Kembali", "Tusukan Belati Beruntun",
        "Hantaman Lentera Bercahaya", "Panah Daun Penuntun", "Sabitan Bulan Sabit",
        "Cakaran Tiga Garis", "Ayunan Rantai Jangkar", "Kibasan Pusaran Kipas",
        "Tusukan Tombak Lurus", "Belahan Kapak Mengguncang", "Tarian Pedang Kembar",
        "Semburan Naga Awan",
        // v2.1.0 senjata eksklusif ujian + tingkat tinggi + misi
        "Lempar Kunai Lencana", "Tebasan Katana Komandan", "Sabitan Bayangan Sunyi",
        "Hantaman Segel Lima Warna", "Tebasan Kilat Puncak", "Panah Bulan Purnama",
        "Belahan Gerbang Terakhir", "Tarian Lima Warna", "Lempar Kunai Daun",
        "Shuriken Arus Kembali", "Kibasan Lentera Misi", "Tusukan Bintang Jatuh",
        // v2.5.0 senjata Lv.60-100
        "Tebasan Kabut Gerbang", "Sabitan Gerhana Perak", "Tusukan Bintang Jatuh Agung",
        "Kibasan Segel Langit", "Semburan Naga Langit Desa",
    };
    /** Cara gerak animasi senjata: 0 lempar-kembali, 1 ayun, 2 tusuk,
     *  3 hantam, 4 panah, 5 sabit, 6 cakar, 7 rantai, 8 kibas,
     *  9 belah, 10 kembar, 11 semburan. */
    public static final int[] WEAPON_ANIM_MOTION = {
        0, 1, 1, 1, 0, 2, 3, 4, 5, 6, 7, 8, 2, 9, 10, 11,
        0, 1, 5, 3, 1, 4, 9, 10, 0, 0, 8, 2,
        1, 5, 2, 8, 11,
    };

    public static boolean isWeapon(int itemId) {
        GameData.Item it = GameData.item(itemId);
        return it != null && it.slot == 0;
    }

    /** Id animasi senjata unik (2000+varian); -1 bila bukan senjata. */
    public static int weaponAnimId(int itemId) {
        if (!isWeapon(itemId)) return -1;
        return 2000 + variantOf(GameData.item(itemId));
    }

    public static String weaponAnimName(int itemId) {
        if (!isWeapon(itemId)) return "Serangan Tangan Kosong";
        return WEAPON_ANIM_NAMES[Math.floorMod(variantOf(GameData.item(itemId)),
                WEAPON_ANIM_NAMES.length)];
    }

    public static int weaponMotion(int itemId) {
        if (!isWeapon(itemId)) return 6;
        return WEAPON_ANIM_MOTION[Math.floorMod(variantOf(GameData.item(itemId)),
                WEAPON_ANIM_MOTION.length)];
    }

    // ---------- Animasi jurus ----------
    public static final String[] SKILL_ANIM_NAMES = {
        // Api 0..3, Air 4..7, Petir 8..11, Tanah 12..15, Angin 16..19
        "Semburan Bara Melengkung", "Lingkaran Api Membesar", "Hujan Meteor Jatuh",
        "Naga Bara Menukik", "Pisau Air Berputar", "Duri Es Menjulang",
        "Gelombang Pasang Menggulung", "Naga Air Melingkar", "Sengatan Kilat Lurus",
        "Rantai Petir Melompat", "Badai Halilintar Turun", "Garuda Petir Menyambar",
        "Pukulan Batu Raksasa", "Dinding Tanah Bangkit", "Gempa Retakan Menyebar",
        "Raksasa Batu Menghantam", "Pusaran Daun Berputar", "Tornado Hijau Berjalan",
        "Ribuan Pisau Angin", "Elang Badai Menukik",
        // Umum 20..31
        "Kunai Beruntun Tiga", "Awan Racun Hijau", "Klon Bayangan Berpisah",
        "Cahaya Napas Pemulihan", "Pukulan Beruntun Cepat", "Ledakan Segel Besar",
        "Jejak Langkah Ringan", "Perisai Tubuh Baja", "Aura Alam Berdaun",
        "Kubah Aura Penjaga", "Penghalang Gulungan Terbuka", "Mata Fokus Alam",
        // Eksklusif ujian Hard 32..35 + misi Hard 36..37
        "Cincin Daun Ujian Berputar", "Rantai Bayangan Mengikat",
        "Sembilan Klon Menyerbu", "Segel Lima Elemen Meledak",
        "Gulungan Badai Menyapu", "Cakar Gerhana Beracun",
        // Jurus mematikan event 38..45
        "Langit Retak Membelah Arena", "Benteng Cermin Langit Berputar",
        "Bintang Jatuh Menusuk Titik Lemah", "Rantai Waktu Mengunci Giliran",
        "Akar Bulan Menghisap Kehidupan", "Kabut Bara Beracun Membakar",
        "Gembok Chakra Langit Mengunci", "Bayangan Cermin Membalas Serangan",
        // Taijutsu 46..51 + Genjutsu 52..57 (v2.6.0, orisinal)
        "Pukulan Gerbang Bergetar", "Tendangan Putar Tiga Bambu",
        "Kuda-Kuda Batu Berdiri Kokoh", "Napas Pagi Mengalir Tenang",
        "Siku Senyap Membelah Udara", "Hantaman Akar Menggetarkan Tanah",
        "Kabut Mimpi Menyelimuti Arena", "Lonceng Sunyi Berdentang Jauh",
        "Kelopak Bunga Tidur Berguguran", "Cermin Kabut Pagi Berkilau",
        "Bisikan Sumur Tua Bergema", "Gerbang Mimpi Berputar Terbalik",
        // Jurus Terlarang 58..62 + Jurus Alam 63..65 (v2.8.0)
        "Bara Jantung Gunung Meletup", "Arus Balik Danau Mati Berputar",
        "Petir Tanpa Awan Menyambar", "Akar Batu Mengubur Arena",
        "Bilah Angin Memotong Bayangan", "Telapak Gunung Bernyawa Menghantam",
        "Sungai Penyembuh Alam Mengalir", "Badai Seribu Daun Alam Berputar",
    };
    /** Motif animasi jurus: 0 semburan, 1 lingkaran, 2 hujan, 3 panggilan,
     *  4 bilah, 5 duri, 6 gelombang, 7 rantai, 8 badai, 9 dinding,
     *  10 gempa, 11 pusaran, 12 tornado, 13 ribuan, 14 lempar,
     *  15 awan status, 16 klon, 17 sembuh, 18 pukulan, 19 ledakan,
     *  20 langkah, 21 baja, 22 alam, 23 kubah, 24 gulungan, 25 fokus,
     *  26 daun ujian, 27 rantai bayangan, 28 sembilan klon, 29 segel lima,
     *  30 gulungan badai, 31 cakar gerhana, 32 langit retak, 33 benteng
     *  cermin, 34 bintang jatuh, 35 rantai waktu, 36 akar bulan,
     *  37 kabut bara, 38 gembok chakra, 39 cermin pembalas. */
    public static final int[] SKILL_MOTIF = {
        0, 1, 2, 3, 4, 5, 6, 3, 14, 7, 8, 3, 18, 9, 10, 3,
        11, 12, 13, 3, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25,
        26, 27, 28, 29, 30, 31,
        32, 33, 34, 35, 36, 37, 38, 39,
        40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51,
        52, 53, 54, 55, 56, 57, 58, 59,
    };

    /** Id animasi jurus unik (1000+id); -1 bila jurus tidak dikenal. */
    public static int skillAnimId(int skillId) {
        return GameData.skill(skillId) == null ? -1 : 1000 + skillId;
    }

    public static String skillAnimName(int skillId) {
        if (GameData.skill(skillId) == null) return "Jurus Tidak Dikenal";
        return SKILL_ANIM_NAMES[skillId];
    }

    public static int skillMotif(int skillId) {
        if (GameData.skill(skillId) == null) return 0;
        return SKILL_MOTIF[skillId];
    }

    /** Jumlah proyektil/partikel utama animasi, beda per jurus. */
    public static int skillParticleCount(int skillId) {
        if (GameData.skill(skillId) == null) return 6;
        return 5 + (skillId * 7) % 14;
    }

    // ---------- Hewan & musuh ----------
    /** Pola hewan 0..5 mengikuti jenisnya (garis, sayap, bintik, ekor,
     *  cangkang, sisik) agar deskriptor tiap hewan unik. */
    public static String petKey(int petId) {
        if (petId < 0 || petId >= GameData.PETS.length) return "tidak-ada";
        GameData.Pet p = GameData.PETS[petId];
        return p.kind + ":" + p.color + ":" + Art.petBelly(petId) + ":" + Art.petAccent(petId);
    }

    /** Bentuk musuh misi unik per misi: daerah*10 + urutan lawan. */
    public static int enemyShape(int missionId) {
        if (missionId < 0 || missionId >= GameData.MISSIONS.size()) return -1;
        return (missionId / 5) * 10 + (missionId % 5);
    }

    public static String enemyKey(int missionId) {
        if (missionId < 0 || missionId >= GameData.MISSIONS.size()) return "tidak-ada";
        GameData.Mission m = GameData.MISSIONS.get(missionId);
        return enemyShape(missionId) + ":" + m.enemyElement + ":" + (m.boss ? 1 : 0)
                + ":" + m.enemy;
    }

    // ---------- Fasilitas klan (tampilan panel klan) ----------
    public static final String[] FACILITY_NAMES = {
        "Dapur Klan", "Pemandian Air Hangat", "Aula Latihan", "Perpustakaan Gulungan",
    };
    public static final String[] FACILITY_DESC = {
        "Menghangatkan anggota sebelum misi.",
        "Memulihkan semangat setelah duel.",
        "Tempat anggota AI berlatih bersama.",
        "Gulungan tugas dan peta daerah desa.",
    };

    /** Level fasilitas 1..5 dari kontribusi pemain (tampilan panel). */
    public static int facilityLevel(int contribution, int facilityIdx) {
        int base = 1 + Math.min(3, Math.max(0, contribution) / 150);
        return Math.min(5, base + (facilityIdx == 0 && contribution >= 400 ? 1 : 0));
    }
}
