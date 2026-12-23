package id.animasiid.ninjadesa;

import java.util.ArrayList;
import java.util.List;

/** Data statis game: elemen, jurus, item, misi, hewan. Tanpa dependensi Android. */
public final class GameData {
    private GameData() {}

    public static final String[] ELEMENTS = {"Api", "Air", "Petir", "Tanah", "Angin"};
    public static final int[] ELEMENT_COLORS = {0xFFE65100, 0xFF1565C0, 0xFFF9A825, 0xFF6D4C41, 0xFF2E7D32};
    // Api kuat atas Angin, Angin atas Petir, Petir atas Tanah, Tanah atas Air, Air atas Api.
    private static final int[] STRONG_AGAINST = {4, 0, 3, 1, 2};

    public static double elementMultiplier(int atkElement, int defElement) {
        if (atkElement < 0 || defElement < 0 || atkElement > 4 || defElement > 4) return 1.0;
        if (STRONG_AGAINST[atkElement] == defElement) return 1.35;
        if (STRONG_AGAINST[defElement] == atkElement) return 0.75;
        return 1.0;
    }

    public static final int SKILL_DAMAGE = 0, SKILL_HEAL = 1, SKILL_SHIELD = 2,
            SKILL_STATUS = 3, SKILL_SUMMON = 4, SKILL_PASSIVE = 5;
    /** Kategori Akademi v2.6.0: 0 elemen/umum, 1 taijutsu, 2 genjutsu, 3 event. */
    public static final int CAT_ELEMEN = 0, CAT_TAIJUTSU = 1, CAT_GENJUTSU = 2, CAT_EVENT = 3,
            CAT_KINJUTSU = 4, CAT_SENJUTSU = 5;
    public static final String[] CATEGORY_NAMES = {"Jurus Elemen", "Taijutsu", "Genjutsu",
            "Jurus Event", "Jurus Terlarang", "Jurus Alam"};

    public static final class Skill {
        public final int id, element, type, power, cpCost, cooldown, unlockLevel, statusKind;
        public final String name, desc;
        /** Jurus eksklusif hadiah ujian/misi Hard: tidak dijual di Akademi. */
        public final boolean exclusive;
        /** Jurus mematikan Acara Terbatas: hanya dibeli di event memakai token. */
        public final boolean event;
        /** Harga beli token jurus event; 0 untuk jurus lain. */
        public final int tokenPrice;
        /** Biaya Energi Alam tambahan; 0 bila tidak memakai. */
        public final int natureCost;
        /** Kategori Akademi (lihat CAT_*). */
        public final int category;
        Skill(int id, String name, int element, int type, int power, int cp, int cd,
              int unlock, int statusKind, String desc) {
            this(id, name, element, type, power, cp, cd, unlock, statusKind, desc, false);
        }
        Skill(int id, String name, int element, int type, int power, int cp, int cd,
              int unlock, int statusKind, String desc, boolean exclusive) {
            this(id, name, element, type, power, cp, cd, unlock, statusKind, desc,
                    exclusive, false, 0, (id == 28 || id == 29) ? 50 : 0);
        }
        Skill(int id, String name, int element, int type, int power, int cp, int cd,
              int unlock, int statusKind, String desc, boolean exclusive,
              boolean event, int tokenPrice, int natureCost) {
            this.id = id; this.name = name; this.element = element; this.type = type;
            this.power = power; this.cpCost = cp; this.cooldown = cd;
            this.unlockLevel = unlock; this.statusKind = statusKind; this.desc = desc;
            this.exclusive = exclusive;
            this.event = event;
            this.tokenPrice = tokenPrice;
            this.natureCost = natureCost;
            this.category = event ? CAT_EVENT
                    : id >= 46 && id <= 51 ? CAT_TAIJUTSU
                    : id >= 52 && id <= 57 ? CAT_GENJUTSU
                    : id >= 58 && id <= 62 ? CAT_KINJUTSU
                    : id >= 63 && id <= 65 ? CAT_SENJUTSU : CAT_ELEMEN;
        }
    }

    // statusKind: 0 none, 1 burn, 2 poison, 3 stun
    public static final List<Skill> SKILLS = new ArrayList<>();
    static {
        String[][] elNames = {
            {"Semburan Bara", "Lingkaran Api", "Hujan Meteor Kecil", "Naga Bara Desa"},
            {"Pisau Air", "Duri Es Sungai", "Gelombang Pasang", "Naga Air Danau"},
            {"Sengatan Kilat", "Rantai Petir", "Badai Halilintar", "Garuda Petir"},
            {"Pukulan Batu", "Dinding Tanah", "Gempa Kecil", "Raksasa Batu"},
            {"Pusaran Daun", "Tornado Hijau", "Ribuan Pisau Angin", "Elang Badai"},
        };
        String[] elDesc = {
            "Serangan api yang dapat membakar lawan.",
            "Serangan air/es yang dapat membekukan gerak lawan.",
            "Serangan petir cepat yang dapat melumpuhkan lawan.",
            "Serangan tanah berat dengan perisai batu.",
            "Serangan angin berputar yang sulit dihindari.",
        };
        int id = 0;
        for (int e = 0; e < 5; e++) {
            for (int t = 0; t < 4; t++) {
                int power = new int[]{34, 52, 78, 120}[t];
                int cp = new int[]{12, 22, 38, 60}[t];
                int cd = new int[]{0, 2, 3, 5}[t];
                int unlock = new int[]{1, 5, 12, 22}[t];
                int status = (t == 1) ? (e == 0 ? 1 : (e == 1 || e == 2 ? 3 : 0)) : 0;
                int type = (t == 3) ? SKILL_SUMMON : SKILL_DAMAGE;
                if (e == 3 && t == 1) type = SKILL_SHIELD;
                SKILLS.add(new Skill(id++, elNames[e][t], e, type, power, cp, cd, unlock, status,
                        elDesc[e] + " Kekuatan dasar " + power + "."));
            }
        }
        // Jurus umum (20..25)
        SKILLS.add(new Skill(20, "Lempar Kunai", -1, SKILL_DAMAGE, 26, 6, 0, 1, 0, "Lemparan kunai cepat dan murah chakra."));
        SKILLS.add(new Skill(21, "Racun Hutan", -1, SKILL_STATUS, 18, 16, 3, 4, 2, "Meracuni lawan; HP lawan berkurang tiap giliran."));
        SKILLS.add(new Skill(22, "Klon Bayangan", -1, SKILL_SHIELD, 45, 24, 4, 8, 0, "Klon menyerap sebagian serangan lawan."));
        SKILLS.add(new Skill(23, "Napas Pemulihan", -1, SKILL_HEAL, 55, 26, 4, 6, 0, "Memulihkan HP sendiri."));
        SKILLS.add(new Skill(24, "Pukulan Beruntun", -1, SKILL_DAMAGE, 64, 30, 3, 14, 0, "Rangkaian pukulan taijutsu jarak dekat."));
        SKILLS.add(new Skill(25, "Segel Peledak", -1, SKILL_DAMAGE, 92, 44, 5, 18, 0, "Ledakan segel besar, tanpa darah, hanya membuat lawan pusing."));
        // Pasif & mode alam (26..29)
        SKILLS.add(new Skill(26, "Langkah Ringan", -1, SKILL_PASSIVE, 8, 0, 0, 3, 0, "Pasif: peluang menghindar bertambah."));
        SKILLS.add(new Skill(27, "Tubuh Baja", -1, SKILL_PASSIVE, 10, 0, 0, 7, 0, "Pasif: pertahanan bertambah."));
        SKILLS.add(new Skill(28, "Mode Alam Desa", -1, SKILL_HEAL, 90, 55, 6, 25, 0, "Memulihkan HP dan chakra sekaligus."));
        SKILLS.add(new Skill(29, "Aura Penjaga", -1, SKILL_SHIELD, 90, 48, 6, 28, 0, "Aura besar yang melindungi dari serangan. Butuh 50 Energi Alam."));
        SKILLS.add(new Skill(30, "Penghalang Gulungan", -1, SKILL_SHIELD, 70, 34, 5, 10, 0, "Penghalang kertas gulungan yang menahan serangan lawan."));
        SKILLS.add(new Skill(31, "Fokus Alam", -1, SKILL_PASSIVE, 10, 0, 0, 9, 0, "Talent pasif: Energi Alam terisi lebih cepat tiap giliran."));
        // Jurus eksklusif hadiah Ujian Hard (32..35) + misi Hard (36..37).
        // Tidak bisa dibeli/dipelajari di Akademi; hanya dari hadiah.
        SKILLS.add(new Skill(32, "Tarian Daun Ujian", -1, SKILL_DAMAGE, 88, 34, 3, 20, 0,
                "Jurus eksklusif Ujian Chunin Hard: daun berputar membentuk cincin tajam.", true));
        SKILLS.add(new Skill(33, "Rantai Bayangan Jounin", -1, SKILL_STATUS, 125, 48, 4, 40, 3,
                "Jurus eksklusif Ujian Jounin Hard: rantai bayangan mengikat dan melumpuhkan lawan.", true));
        SKILLS.add(new Skill(34, "Sembilan Klon Anbu", -1, SKILL_SUMMON, 185, 68, 5, 80, 0,
                "Jurus eksklusif Ujian Anbu Hard: sembilan klon menyerang bergantian dari segala arah.", true));
        SKILLS.add(new Skill(35, "Segel Lima Elemen Kage", -1, SKILL_DAMAGE, 265, 90, 6, 100, 1,
                "Jurus eksklusif Ujian Kage Hard: segel lima elemen meledak berurutan.", true));
        SKILLS.add(new Skill(36, "Pusaran Gulungan Badai", -1, SKILL_DAMAGE, 105, 40, 4, 25, 0,
                "Jurus eksklusif misi Hard: gulungan badai menyapu arena.", true));
        SKILLS.add(new Skill(37, "Cakar Gerhana Desa", -1, SKILL_DAMAGE, 150, 55, 5, 45, 2,
                "Jurus eksklusif misi Hard: cakaran gerhana beracun dari bayangan bulan.", true));
        // Jurus mematikan Acara Terbatas Festival Segel Langit (38..45).
        // Hanya dibeli di event memakai token mahal; upgrade di Akademi
        // juga token. Semua elemen umum agar bisa dipakai karakter apa pun.
        SKILLS.add(new Skill(38, "Hantaman Langit Retak", -1, SKILL_DAMAGE, 330, 90, 5, 1, 0,
                "Jurus event fokus serangan: satu hantaman langit retak yang sangat mematikan.",
                false, true, 12000, 50));
        SKILLS.add(new Skill(39, "Benteng Cermin Langit", -1, SKILL_SHIELD, 360, 70, 6, 1, 0,
                "Jurus event fokus pertahanan: benteng cermin besar yang mengurangi dan memantulkan serangan.",
                false, true, 7000, 35));
        SKILLS.add(new Skill(40, "Tusukan Bintang Jatuh", -1, SKILL_DAMAGE, 250, 80, 5, 1, 0,
                "Jurus event fokus kritikal mematikan: tusukan bintang jatuh dengan bonus eksekusi.",
                false, true, 10000, 45));
        SKILLS.add(new Skill(41, "Segel Rantai Waktu Desa", -1, SKILL_STATUS, 150, 85, 7, 1, 3,
                "Jurus event pengendali alur pertempuran: rantai waktu membuat musuh kehilangan giliran.",
                false, true, 12000, 60));
        SKILLS.add(new Skill(42, "Akar Bulan Penghisap", -1, SKILL_DAMAGE, 220, 65, 5, 1, 0,
                "Jurus event fokus hisap kehidupan: akar bulan menyerap HP dan chakra dari damage.",
                false, true, 8000, 35));
        SKILLS.add(new Skill(43, "Kabut Bara Beracun", -1, SKILL_STATUS, 190, 75, 6, 1, 2,
                "Jurus event fokus racun/bakar bertahap: kabut bara beracun membakar musuh beberapa giliran.",
                false, true, 9000, 40));
        SKILLS.add(new Skill(44, "Gembok Chakra Langit", -1, SKILL_STATUS, 140, 70, 6, 1, 0,
                "Jurus event fokus segel chakra: menguras CP dan mengunci jurus mahal musuh.",
                false, true, 8500, 40));
        SKILLS.add(new Skill(45, "Bayangan Cermin Pembalas", -1, SKILL_STATUS, 180, 60, 6, 1, 0,
                "Jurus event fokus serangan balik/hindar: postur cermin menghindar dan membalas otomatis.",
                false, true, 9500, 35));
        // ---- v2.6.0 Taijutsu orisinal (46..51): fisik jarak dekat ----
        SKILLS.add(new Skill(46, "Pukulan Gerbang Desa", -1, SKILL_DAMAGE, 58, 18, 2, 6, 0,
                "Taijutsu: pukulan lurus sekuat gerbang desa, peluang kritikal naik."));
        SKILLS.add(new Skill(47, "Tendangan Putar Bambu", -1, SKILL_DAMAGE, 76, 26, 3, 12, 0,
                "Taijutsu: tiga tendangan berputar seperti ruas bambu diterpa angin."));
        SKILLS.add(new Skill(48, "Kuda-Kuda Batu Desa", -1, SKILL_SHIELD, 70, 24, 4, 10, 0,
                "Taijutsu: kuda-kuda kokoh memberi perisai dan mengurangi damage masuk."));
        SKILLS.add(new Skill(49, "Napas Pendekar Pagi", -1, SKILL_HEAL, 70, 28, 4, 14, 0,
                "Taijutsu: atur napas pagi, memulihkan HP dan sebagian chakra."));
        SKILLS.add(new Skill(50, "Siku Petir Senyap", -1, SKILL_DAMAGE, 105, 36, 4, 20, 0,
                "Taijutsu: sikuan senyap secepat kilat dengan kritikal besar."));
        SKILLS.add(new Skill(51, "Hantaman Akar Gunung", -1, SKILL_DAMAGE, 140, 48, 5, 30, 0,
                "Taijutsu: hantaman berat yang meretakkan pertahanan lawan beberapa giliran."));
        // ---- v2.6.0 Genjutsu orisinal (52..57): ilusi pengendali ----
        SKILLS.add(new Skill(52, "Kabut Mimpi Desa", -1, SKILL_STATUS, 45, 24, 4, 8, 0,
                "Genjutsu: kabut mimpi membuat serangan lawan sering meleset."));
        SKILLS.add(new Skill(53, "Lonceng Sunyi Kuil", -1, SKILL_STATUS, 60, 30, 5, 14, 3,
                "Genjutsu: bunyi lonceng sunyi dapat melumpuhkan lawan segiliran."));
        SKILLS.add(new Skill(54, "Taman Bunga Tidur", -1, SKILL_STATUS, 70, 34, 5, 20, 2,
                "Genjutsu: aroma bunga tidur meracuni dan menidurkan lawan."));
        SKILLS.add(new Skill(55, "Cermin Kabut Pagi", -1, SKILL_SHIELD, 85, 36, 5, 26, 0,
                "Genjutsu: cermin kabut memberi perisai dan memantulkan sebagian serangan."));
        SKILLS.add(new Skill(56, "Bisikan Sumur Tua", -1, SKILL_STATUS, 85, 40, 6, 34, 0,
                "Genjutsu: bisikan sumur tua menguras chakra lawan."));
        SKILLS.add(new Skill(57, "Gerbang Mimpi Terbalik", -1, SKILL_STATUS, 120, 52, 6, 45, 0,
                "Genjutsu: mimpi terbalik membuat lawan bingung dan bisa menyerang dirinya."));
        // ---- v2.8.0 Jurus Terlarang orisinal (58..62): token, instan,
        // satu per elemen, naik tingkat di Akademi Lanjutan token+material.
        SKILLS.add(new Skill(58, "Bara Jantung Gunung", 0, SKILL_DAMAGE, 210, 70, 6, 40, 1,
                "Jurus Terlarang Api: bara dari jantung gunung membakar lawan beberapa giliran.",
                false, false, 900, 0));
        SKILLS.add(new Skill(59, "Arus Balik Danau Mati", 1, SKILL_STATUS, 180, 65, 6, 40, 3,
                "Jurus Terlarang Air: arus balik membekukan gerak dan menguras chakra lawan.",
                false, false, 900, 0));
        SKILLS.add(new Skill(60, "Petir Tanpa Awan", 2, SKILL_DAMAGE, 225, 78, 6, 40, 3,
                "Jurus Terlarang Petir: sambaran tanpa awan, kritikal besar dan dapat melumpuhkan.",
                false, false, 1000, 0));
        SKILLS.add(new Skill(61, "Kubur Akar Batu", 3, SKILL_STATUS, 195, 68, 6, 40, 0,
                "Jurus Terlarang Tanah: akar batu mengubur gerak lawan dan meretakkan pertahanan.",
                false, false, 900, 0));
        SKILLS.add(new Skill(62, "Angin Pemotong Bayangan", 4, SKILL_DAMAGE, 200, 60, 5, 40, 0,
                "Jurus Terlarang Angin: bilah angin senyap yang sulit dihindari dan menguras CP.",
                false, false, 950, 0));
        // ---- v2.8.0 Jurus Alam / Senjutsu orisinal (63..65): Lv.80+,
        // memakai Energi Alam; gratis Energi Alam saat Mode Alam aktif.
        SKILLS.add(new Skill(63, "Telapak Gunung Bernyawa", -1, SKILL_DAMAGE, 260, 40, 5, 80, 0,
                "Jurus Alam: telapak energi gunung menghantam dan meretakkan pertahanan. Butuh 40 Energi Alam.",
                false, false, 0, 40));
        SKILLS.add(new Skill(64, "Sungai Penyembuh Alam", -1, SKILL_HEAL, 240, 35, 6, 80, 0,
                "Jurus Alam: sungai energi alam memulihkan HP besar dan membersihkan efek buruk. Butuh 40 Energi Alam.",
                false, false, 0, 40));
        SKILLS.add(new Skill(65, "Badai Seribu Daun Alam", -1, SKILL_STATUS, 230, 45, 6, 80, 2,
                "Jurus Alam: badai daun alam meracuni dan membutakan lawan. Butuh 40 Energi Alam.",
                false, false, 0, 40));
    }

    public static Skill skill(int id) {
        for (Skill s : SKILLS) if (s.id == id) return s;
        return null;
    }

    public static final String[] SLOTS = {"Senjata", "Pakaian", "Ikat Kepala", "Sarung Tangan", "Sepatu", "Jimat", "Punggung"};

    public static final class Item {
        public final int id, slot, atk, def, hp, price, tokenPrice, heal, chakra;
        public final String name, desc;
        /** Item eksklusif hadiah ujian/misi: tidak dijual di Toko. */
        public final boolean exclusive;
        /** Syarat level karakter untuk memakai; 0 = tanpa syarat. */
        public final int reqLevel;
        Item(int id, String name, int slot, int atk, int def, int hp, int price, int tokenPrice,
             int heal, int chakra, String desc) {
            this(id, name, slot, atk, def, hp, price, tokenPrice, heal, chakra, desc, false);
        }
        Item(int id, String name, int slot, int atk, int def, int hp, int price, int tokenPrice,
             int heal, int chakra, String desc, boolean exclusive) {
            this.id = id; this.name = name; this.slot = slot; this.atk = atk; this.def = def;
            this.hp = hp; this.price = price; this.tokenPrice = tokenPrice;
            this.heal = heal; this.chakra = chakra; this.desc = desc;
            this.exclusive = exclusive;
            this.reqLevel = exclusive ? 0 : reqLevelFor(id);
        }
        /** Syarat level perlengkapan tingkat tinggi (v2.5.0 ditegakkan). */
        static int reqLevelFor(int id) {
            switch (id) {
                case 82: case 86: return 55;
                case 83: case 92: return 65;
                case 84: return 80;
                case 85: return 100;
                case 87: return 70;
                case 88: case 93: case 94: return 90;
                case 89: case 90: case 91: return 60;
                default:
                    if (id >= 105 && id <= 134) return 60 + ((id - 105) % 5) * 10;
                    if (id == 143) return 60;
                    if (id == 144) return 75;
                    if (id == 145) return 90;
                    if (id == 146) return 100;
                    return 0;
            }
        }
        public boolean consumable() { return slot < 0; }
    }

    public static final List<Item> ITEMS = new ArrayList<>();
    static {
        ITEMS.add(new Item(0, "Ramuan HP Kecil", -1, 0, 0, 0, 60, 0, 90, 0, "Memulihkan 90 HP."));
        ITEMS.add(new Item(1, "Ramuan HP Besar", -1, 0, 0, 0, 160, 0, 240, 0, "Memulihkan 240 HP."));
        ITEMS.add(new Item(2, "Pil Chakra", -1, 0, 0, 0, 70, 0, 0, 70, "Memulihkan 70 chakra."));
        ITEMS.add(new Item(3, "Bekal Desa", -1, 0, 0, 0, 0, 4, 160, 80, "Memulihkan 160 HP dan 80 chakra."));
        String[][] gear = {
            {"Kunai Latihan", "Katana Bambu", "Pedang Sungai", "Pedang Penjaga Desa"},
            {"Pakaian Latihan", "Rompi Hijau", "Jubah Festival", "Jubah Kepala Desa"},
            {"Ikat Kain", "Ikat Kepala Biru", "Ikat Kepala Merah", "Ikat Kepala Emas"},
            {"Sarung Tangan Kain", "Sarung Tangan Kulit", "Sarung Tangan Baja", "Sarung Tangan Petir"},
            {"Sandal Kayu", "Sepatu Lari", "Sepatu Senyap", "Sepatu Angin"},
            {"Jimat Daun", "Jimat Sungai", "Jimat Gunung", "Jimat Lima Elemen"},
        };
        int id = 10;
        for (int slot = 0; slot < 6; slot++) {
            for (int tier = 0; tier < 4; tier++) {
                int atk = slot == 0 ? 4 + tier * 7 : (slot == 3 ? tier * 2 : tier);
                int def = slot == 1 ? 3 + tier * 5 : (slot == 4 ? tier * 2 : tier);
                int hp = slot == 2 || slot == 5 ? tier * 25 : tier * 8;
                int price = 150 + tier * tier * 260 + tier * 200;
                int token = tier == 3 ? 25 : 0;
                ITEMS.add(new Item(id++, gear[slot][tier], slot, atk, def, hp, price, token, 0, 0,
                        SLOTS[slot] + " tingkat " + (tier + 1) + ". Serang +" + atk + ", Tahan +" + def + ", HP +" + hp + "."));
            }
        }
        // ---- Katalog besar v2.0.0: tiap entri punya gambar + animasi sendiri ----
        // Senjata tambahan (34..45): bentuk dan cara menyerang berbeda-beda.
        Object[][] weapons = {
            {34, "Shuriken Bambu", 9, 0, 0, 420, 0, "Bintang lempar bambu ringan yang berputar dan kembali ke tangan."},
            {35, "Belati Arus", 13, 0, 0, 780, 0, "Belati pendek biru untuk tusukan cepat beruntun."},
            {36, "Tongkat Lentera", 15, 2, 0, 980, 0, "Tongkat kayu berlentera; hantamannya meninggalkan lingkaran cahaya."},
            {37, "Busur Hutan", 17, 0, 0, 1250, 0, "Busur kayu hutan dengan panah berdaun penuntun."},
            {38, "Sabit Bulan", 20, 0, 0, 1650, 0, "Sabit melengkung perak; sabetannya membentuk bulan sabit."},
            {39, "Cakar Baja", 22, 0, 0, 2100, 0, "Tiga cakar baja untuk cakaran menyilang tiga garis."},
            {40, "Rantai Jangkar", 24, 2, 0, 2600, 0, "Rantai panjang berbandul jangkar yang diayun melingkar."},
            {41, "Kipas Badai", 26, 0, 0, 3200, 0, "Kipas perang besar; kibasannya mendorong pusaran angin."},
            {42, "Tombak Bambu", 29, 0, 0, 3900, 0, "Tombak panjang bambu untuk tusukan lurus menembus barisan."},
            {43, "Kapak Kayu Besar", 32, 0, 10, 4700, 10, "Kapak raksasa penebang; belahannya mengguncang tanah."},
            {44, "Pedang Kembar Daun", 35, 0, 0, 5600, 18, "Sepasang pedang hijau yang menari bergantian kiri-kanan."},
            {45, "Tongkat Naga Awan", 40, 0, 40, 7200, 35, "Tongkat legenda berkepala naga kecil; semburannya berbentuk naga awan."},
        };
        for (Object[] w : weapons)
            ITEMS.add(new Item((int) w[0], (String) w[1], 0, (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], 0, 0, (String) w[7]));
        // Pakaian tambahan (46..53): potongan, warna, dan pola berbeda.
        Object[][] clothes = {
            {46, "Jubah Sakura", 0, 9, 20, 900, 0, "Jubah merah muda bermotif kelopak sakura beterbangan."},
            {47, "Rompi Sungai", 0, 11, 0, 1200, 0, "Rompi biru bergelombang putih seperti arus sungai."},
            {48, "Mantel Lentera", 0, 13, 30, 1600, 0, "Mantel jingga berlentera kecil di ujung lengan."},
            {49, "Jubah Kabut", 0, 15, 0, 2100, 0, "Jubah abu-ungu berlapis kabut yang menyamarkan gerak."},
            {50, "Armor Bambu", 0, 18, 20, 2800, 0, "Pelindung ruas bambu hijau yang lentur dan kuat."},
            {51, "Jubah Bara", 0, 20, 40, 3600, 12, "Jubah hitam-merah bertepi lidah api menyala."},
            {52, "Mantel Petir", 0, 23, 0, 4600, 20, "Mantel kuning bergaris kilat dari bahu ke ujung."},
            {53, "Jubah Lima Warna", 0, 27, 70, 6200, 32, "Jubah legenda bergaris lima warna elemen desa."},
        };
        for (Object[] w : clothes)
            ITEMS.add(new Item((int) w[0], (String) w[1], 1, (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], 0, 0, (String) w[7]));
        // Aksesori tambahan: ikat kepala, sarung tangan, sepatu, jimat.
        Object[][] acc = {
            {54, "Ikat Sakura", 2, 0, 2, 35, 700, 0, "Ikat merah muda berplat kelopak sakura."},
            {55, "Ikat Sungai", 2, 0, 2, 50, 1100, 0, "Ikat biru berplat gelombang dan ekor panjang."},
            {56, "Ikat Lentera", 2, 0, 3, 70, 1700, 8, "Ikat jingga berplat lentera menyala."},
            {57, "Mahkota Daun", 2, 0, 6, 100, 2800, 20, "Mahkota daun emas penjaga gerbang terakhir."},
            {58, "Sarung Bara", 3, 5, 0, 0, 800, 0, "Sarung tangan merah berapi kecil di buku jari."},
            {59, "Sarung Es", 3, 6, 2, 0, 1200, 0, "Sarung tangan biru pucat berlapis kristal es."},
            {60, "Sarung Rantai", 3, 8, 3, 0, 1900, 10, "Sarung tangan berantai baja untuk menangkis."},
            {61, "Sarung Naga", 3, 11, 4, 30, 3200, 22, "Sarung tangan ungu bersisik dan bercakar naga."},
            {62, "Sepatu Sakura", 4, 0, 4, 20, 750, 0, "Sepatu merah muda bersayap kelopak kecil."},
            {63, "Sepatu Arus", 4, 0, 5, 0, 1150, 0, "Sepatu biru bergaris gelombang, ringan di air."},
            {64, "Sepatu Lentera", 4, 0, 7, 30, 1800, 8, "Sepatu jingga berlentera tumit untuk jalan malam."},
            {65, "Sepatu Badai", 4, 0, 9, 50, 3000, 20, "Sepatu hijau bersayap angin, langkahnya berdesir."},
            {66, "Jimat Sakura", 5, 2, 0, 45, 850, 0, "Liontin kelopak sakura merah muda pembawa tenang."},
            {67, "Jimat Lentera", 5, 0, 2, 65, 1400, 0, "Liontin lentera mini yang hangat bercahaya."},
            {68, "Jimat Arus", 5, 3, 0, 85, 2200, 12, "Liontin tetes air biru berputar pelan."},
            {69, "Jimat Naga Awan", 5, 5, 3, 130, 3800, 28, "Liontin naga awan ungu, pusaka penjaga desa."},
        };
        for (Object[] w : acc)
            ITEMS.add(new Item((int) w[0], (String) w[1], (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], (int) w[7], 0, 0, (String) w[8]));
        // ---- v2.1.0: hadiah eksklusif ujian + perlengkapan Lv.55-100 ----
        // Senjata eksklusif Ujian Easy (70..73), satu per pangkat.
        Object[][] examWeapons = {
            {70, "Kunai Lencana Chunin", 30, 0, 20, "Senjata eksklusif Ujian Chunin Easy: kunai berlencana hijau ujian."},
            {71, "Katana Lencana Jounin", 48, 0, 40, "Senjata eksklusif Ujian Jounin Easy: katana biru berlencana perak."},
            {72, "Sabit Bayangan Anbu", 78, 0, 60, "Senjata eksklusif Ujian Anbu Easy: sabit hitam tanpa bunyi."},
            {73, "Tongkat Segel Kage", 115, 5, 120, "Senjata eksklusif Ujian Kage Easy: tongkat segel lima elemen."},
        };
        for (Object[] w : examWeapons)
            ITEMS.add(new Item((int) w[0], (String) w[1], 0, (int) w[2], (int) w[3], (int) w[4],
                    0, 0, 0, 0, (String) w[5], true));
        // Baju eksklusif Ujian Hard (74..77).
        Object[][] examClothes = {
            {74, "Rompi Ujian Chunin", 0, 22, 40, "Baju eksklusif Ujian Chunin Hard: rompi hijau berplat ujian."},
            {75, "Jubah Komandan Jounin", 0, 34, 70, "Baju eksklusif Ujian Jounin Hard: jubah biru tua berlis perak."},
            {76, "Jubah Bayangan Anbu", 0, 52, 110, "Baju eksklusif Ujian Anbu Hard: jubah hitam bermotif topeng bayangan."},
            {77, "Jubah Agung Kage", 0, 75, 200, "Baju eksklusif Ujian Kage Hard: jubah putih-emas berlambang desa."},
        };
        for (Object[] w : examClothes)
            ITEMS.add(new Item((int) w[0], (String) w[1], 1, (int) w[2], (int) w[3], (int) w[4],
                    0, 0, 0, 0, (String) w[5], true));
        // Jimat eksklusif Ujian Hard (78..81).
        Object[][] examAmulets = {
            {78, "Jimat Lencana Chunin", 4, 2, 80, "Item eksklusif Ujian Chunin Hard: liontin lencana hijau."},
            {79, "Jimat Lencana Jounin", 7, 3, 130, "Item eksklusif Ujian Jounin Hard: liontin lencana perak."},
            {80, "Jimat Topeng Anbu", 12, 5, 220, "Item eksklusif Ujian Anbu Hard: liontin topeng bayangan."},
            {81, "Jimat Segel Kage", 18, 8, 360, "Item eksklusif Ujian Kage Hard: liontin segel lima elemen."},
        };
        for (Object[] w : examAmulets)
            ITEMS.add(new Item((int) w[0], (String) w[1], 5, (int) w[2], (int) w[3], (int) w[4],
                    0, 0, 0, 0, (String) w[5], true));
        // Perlengkapan tingkat tinggi yang bisa dibeli (82..96), Lv.55-100.
        Object[][] highGear = {
            {82, "Pedang Petir Puncak", 0, 58, 0, 0, 14000, 45, "Pedang kuning beraliran kilat dari puncak gunung kabut."},
            {83, "Busur Bulan Purnama", 0, 72, 0, 0, 21000, 60, "Busur perak melengkung seperti bulan purnama."},
            {84, "Kapak Gerbang Terakhir", 0, 88, 4, 60, 32000, 80, "Kapak raksasa penjaga gerbang terakhir desa."},
            {85, "Pedang Naga Lima Warna", 0, 108, 0, 100, 50000, 120, "Pedang legenda bergaris lima warna elemen."},
            {86, "Armor Gunung Kabut", 1, 0, 42, 90, 15000, 45, "Armor abu tebal sekuat dinding gunung."},
            {87, "Jubah Badai Danau", 1, 0, 56, 130, 26000, 70, "Jubah biru-hijau bergelombang badai danau cermin."},
            {88, "Mantel Penjaga Terakhir", 1, 0, 72, 190, 42000, 110, "Mantel ungu-emas penjaga gerbang terakhir."},
            {89, "Mahkota Lima Elemen", 2, 0, 10, 180, 18000, 55, "Mahkota berplat lima lambang elemen."},
            {90, "Sarung Tangan Raksasa Batu", 3, 16, 8, 60, 16000, 50, "Sarung tangan batu raksasa gua."},
            {91, "Sepatu Elang Badai", 4, 0, 14, 90, 19000, 55, "Sepatu bersayap elang, langkahnya secepat badai."},
            {92, "Jimat Naga Danau", 5, 10, 4, 240, 20000, 60, "Liontin naga danau cermin berair jernih."},
            {93, "Ikat Kepala Legenda Desa", 2, 2, 14, 260, 34000, 90, "Ikat kepala emas legenda desa."},
            {94, "Sarung Tangan Garuda Petir", 3, 24, 10, 90, 36000, 95, "Sarung tangan bercakar garuda petir."},
        };
        for (Object[] w : highGear)
            ITEMS.add(new Item((int) w[0], (String) w[1], (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], (int) w[7], 0, 0, (String) w[8]));
        ITEMS.add(new Item(95, "Ramuan HP Agung", -1, 0, 0, 0, 900, 0, 900, 0,
                "Memulihkan 900 HP. Untuk pertarungan tingkat tinggi."));
        ITEMS.add(new Item(96, "Pil Chakra Agung", -1, 0, 0, 0, 800, 0, 0, 320,
                "Memulihkan 320 chakra. Untuk jurus tingkat tinggi."));
        // Senjata eksklusif misi Easy per tingkat (97..100) dan
        // baju eksklusif misi Hard per tingkat (101..104).
        Object[][] missionExcl = {
            {97, "Kunai Daun Misi", 0, 18, 0, 0, "Senjata eksklusif misi Easy tingkat awal: kunai berdaun hijau."},
            {98, "Shuriken Sungai Misi", 0, 34, 0, 20, "Senjata eksklusif misi Easy tingkat menengah: shuriken biru arus."},
            {99, "Kipas Lentera Misi", 0, 55, 2, 40, "Senjata eksklusif misi Easy tingkat lanjut: kipas berlentera."},
            {100, "Tombak Bintang Misi", 0, 82, 0, 80, "Senjata eksklusif misi Easy tingkat akhir: tombak berbintang."},
            {101, "Rompi Jalan Desa", 1, 0, 18, 30, "Baju eksklusif misi Hard tingkat awal: rompi cokelat jalan desa."},
            {102, "Jubah Arus Deras", 1, 0, 30, 60, "Baju eksklusif misi Hard tingkat menengah: jubah arus deras."},
            {103, "Mantel Kabut Puncak", 1, 0, 46, 100, "Baju eksklusif misi Hard tingkat lanjut: mantel kabut puncak."},
            {104, "Jubah Bintang Gerbang", 1, 0, 66, 170, "Baju eksklusif misi Hard tingkat akhir: jubah berbintang gerbang."},
        };
        for (Object[] w : missionExcl)
            ITEMS.add(new Item((int) w[0], (String) w[1], (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], 0, 0, 0, 0, (String) w[6], true));
        // ---- v2.5.0: perlengkapan Lv.60/70/80/90/100 SEMUA slot (105..134) ----
        // Urutan per slot lima tingkat; syarat level ditegakkan saat memakai.
        Object[][] endGear = {
            {105, "Katana Gerbang Kabut", 0, 66, 0, 30, 18000, 50, "Katana biru kabut penjaga gerbang Lv.60."},
            {106, "Sabit Gerhana Perak", 0, 80, 0, 50, 26000, 70, "Sabit perak gerhana, sabetannya melengkung dua kali. Lv.70."},
            {107, "Tombak Bintang Jatuh", 0, 96, 2, 70, 38000, 95, "Tombak berbintang yang jatuh dari langit desa. Lv.80."},
            {108, "Kipas Segel Langit", 0, 112, 4, 90, 54000, 130, "Kipas perang bersegel langit, kibasannya badai. Lv.90."},
            {109, "Pedang Naga Langit Desa", 0, 132, 6, 140, 78000, 180, "Pedang pusaka naga langit, senjata toko terkuat. Lv.100."},
            {110, "Armor Ruas Gunung", 1, 0, 48, 110, 17000, 45, "Armor ruas gunung berlapis baja ringan. Lv.60."},
            {111, "Jubah Arus Purnama", 1, 0, 58, 140, 25000, 65, "Jubah arus purnama berkilau perak. Lv.70."},
            {112, "Mantel Bara Gerhana", 1, 0, 68, 175, 36000, 90, "Mantel bara gerhana bertepi api ungu. Lv.80."},
            {113, "Armor Segel Langit", 1, 0, 78, 210, 52000, 125, "Armor bersegel langit, ringan sekuat benteng. Lv.90."},
            {114, "Jubah Agung Naga Langit", 1, 0, 90, 260, 75000, 175, "Jubah agung naga langit, pakaian toko terkuat. Lv.100."},
            {115, "Ikat Gerbang Kabut", 2, 0, 8, 150, 15000, 40, "Ikat kepala gerbang kabut berplat baja. Lv.60."},
            {116, "Mahkota Arus Purnama", 2, 2, 10, 190, 22000, 60, "Mahkota arus purnama berplat perak. Lv.70."},
            {117, "Ikat Bintang Jatuh", 2, 3, 12, 240, 33000, 85, "Ikat berbintang jatuh berplat emas. Lv.80."},
            {118, "Mahkota Segel Langit", 2, 4, 15, 290, 48000, 120, "Mahkota segel langit berlambang lima elemen. Lv.90."},
            {119, "Mahkota Naga Langit Desa", 2, 6, 18, 360, 70000, 170, "Mahkota naga langit, ikat kepala toko terkuat. Lv.100."},
            {120, "Sarung Gerbang Kabut", 3, 18, 6, 40, 15000, 40, "Sarung tangan gerbang kabut berantai baja. Lv.60."},
            {121, "Sarung Arus Purnama", 3, 21, 8, 60, 22000, 60, "Sarung tangan arus purnama berkristal es. Lv.70."},
            {122, "Sarung Bintang Jatuh", 3, 25, 10, 80, 33000, 85, "Sarung tangan bintang jatuh bercakar perak. Lv.80."},
            {123, "Sarung Segel Langit", 3, 29, 12, 100, 48000, 120, "Sarung tangan segel langit berapi ungu. Lv.90."},
            {124, "Sarung Naga Langit Desa", 3, 34, 14, 130, 70000, 170, "Sarung tangan naga langit, terkuat di toko. Lv.100."},
            {125, "Sepatu Gerbang Kabut", 4, 0, 12, 70, 15000, 40, "Sepatu gerbang kabut bersayap kecil. Lv.60."},
            {126, "Sepatu Arus Purnama", 4, 0, 14, 95, 22000, 60, "Sepatu arus purnama meluncur di air. Lv.70."},
            {127, "Sepatu Bintang Jatuh", 4, 0, 16, 120, 33000, 85, "Sepatu bintang jatuh meninggalkan jejak cahaya. Lv.80."},
            {128, "Sepatu Segel Langit", 4, 0, 18, 145, 48000, 120, "Sepatu segel langit berdesir badai. Lv.90."},
            {129, "Sepatu Naga Langit Desa", 4, 0, 21, 180, 70000, 170, "Sepatu naga langit, langkahnya secepat kilat. Lv.100."},
            {130, "Jimat Gerbang Kabut", 5, 8, 3, 200, 16000, 45, "Liontin gerbang kabut berair jernih. Lv.60."},
            {131, "Jimat Arus Purnama", 5, 11, 4, 260, 24000, 65, "Liontin arus purnama berputar pelan. Lv.70."},
            {132, "Jimat Bintang Jatuh", 5, 14, 6, 330, 35000, 90, "Liontin bintang jatuh bercahaya emas. Lv.80."},
            {133, "Jimat Segel Langit", 5, 18, 8, 400, 50000, 125, "Liontin segel langit berlambang lima elemen. Lv.90."},
            {134, "Jimat Naga Langit Desa", 5, 23, 10, 490, 73000, 175, "Liontin naga langit, jimat toko terkuat. Lv.100."},
        };
        for (Object[] w : endGear)
            ITEMS.add(new Item((int) w[0], (String) w[1], (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], (int) w[7], 0, 0, (String) w[8]));
        // ---- v2.8.0 Item Punggung (135..146, slot 6): pasif nyata ----
        Object[][] backItems = {
            {135, "Sayap Daun Desa", 2, 2, 30, 2500, 0, "Punggung: sayap daun. Pasif: hindar +3%."},
            {136, "Tas Gulungan Kecil", 0, 2, 60, 3000, 0, "Punggung: tas gulungan. Pasif: pulih CP tiap giliran."},
            {137, "Lentera Punggung", 3, 0, 40, 4500, 10, "Punggung: lentera hangat. Pasif: pulih HP tiap giliran."},
            {138, "Perisai Kulit Kura", 0, 8, 90, 6500, 15, "Punggung: perisai kura. Pasif: pantulkan sebagian damage."},
            {139, "Sayap Kelelawar Gua", 5, 2, 50, 9000, 25, "Punggung: sayap gua. Pasif: kritikal +4%."},
            {140, "Kipas Raksasa Desa", 7, 3, 70, 13000, 40, "Punggung: kipas raksasa. Pasif: damage jurus +6%."},
            {141, "Guci Air Penyembuh", 0, 4, 120, 16000, 50, "Punggung: guci air jernih. Pasif: penyembuhan +25%."},
            {142, "Roda Segel Kecil", 4, 6, 100, 22000, 70, "Punggung: roda segel. Pasif: peluang membersihkan efek buruk."},
            {143, "Sayap Elang Badai", 9, 4, 90, 30000, 95, "Punggung: sayap elang. Pasif: hindar +6%, kritikal +3%. Syarat Lv.60."},
            {144, "Benteng Bambu Lipat", 2, 14, 180, 42000, 130, "Punggung: benteng bambu. Pasif: pantulan lebih besar. Syarat Lv.75."},
            {145, "Matahari Kecil Festival", 12, 6, 160, 60000, 180, "Punggung: matahari festival. Pasif: pulih HP+CP tiap giliran. Syarat Lv.90."},
            {146, "Sayap Naga Langit", 16, 10, 240, 90000, 260, "Punggung: sayap naga langit. Pasif: damage +10%, hindar +5%. Syarat Lv.100."},
        };
        for (Object[] w : backItems)
            ITEMS.add(new Item((int) w[0], (String) w[1], 6, (int) w[2], (int) w[3], (int) w[4],
                    (int) w[5], (int) w[6], 0, 0, (String) w[7]));
    }

    public static Item item(int id) {
        for (Item i : ITEMS) if (i.id == id) return i;
        return null;
    }

    public static final class Pet {
        public final int id, atkBonus, hpBonus, power, color, kind;
        /** Harga di Toko tab Hewan: yang biasa emas, yang langka token. */
        public final int priceGold, priceToken;
        public final String name, desc;
        Pet(int id, String name, int atk, int hp, int power, int color, int kind, String desc) {
            this.id = id; this.name = name; this.atkBonus = atk; this.hpBonus = hp;
            this.power = power; this.color = color; this.kind = kind; this.desc = desc;
            int[][] prices = {{2500, 0}, {3500, 0}, {3000, 0}, {9000, 40}, {12000, 60}, {0, 450}, {0, 0}};
            this.priceGold = prices[id][0];
            this.priceToken = prices[id][1];
        }
    }

    // kind: 0 kucing, 1 burung, 2 katak, 3 rubah, 4 kura, 5 naga kecil
    public static final Pet[] PETS = {
        new Pet(0, "Kucing Bara", 3, 20, 10, 0xFFFF8A65, 0, "Kucing oranye lincah dari dapur desa."),
        new Pet(1, "Burung Sungai", 4, 15, 12, 0xFF4FC3F7, 1, "Burung biru yang suka berputar di atas arena."),
        new Pet(2, "Katak Daun", 3, 45, 9, 0xFF81C784, 2, "Katak hijau pembawa keberuntungan."),
        new Pet(3, "Rubah Senja", 7, 30, 16, 0xFFFF7043, 3, "Rubah cepat dengan ekor berapi kecil."),
        new Pet(4, "Kura Gunung", 2, 90, 8, 0xFFA1887F, 4, "Kura kuat, cangkangnya seperti perisai."),
        new Pet(5, "Naga Kecil Awan", 10, 60, 22, 0xFFBA68C8, 5, "Naga kecil penjaga gerbang desa."),
        // v2.9.0 hewan langka hasil fusi dua hewan cadangan di Villa;
        // tidak dijual di toko dan tidak bisa ditangkap di misi.
        new Pet(6, "Naga Kristal Desa", 16, 110, 34, 0xFF80DEEA, 5,
                "Naga kristal langka hasil fusi dua hewan cadangan di Villa Hewan."),
    };

    public static final class Mission {
        public final int id, level, enemyElement, petId;
        public final String name, area, enemy, desc;
        public final boolean boss;
        Mission(int id, String name, String area, String enemy, int level, int enemyElement,
                boolean boss, int petId, String desc) {
            this.id = id; this.name = name; this.area = area; this.enemy = enemy;
            this.level = level; this.enemyElement = enemyElement; this.boss = boss;
            this.petId = petId; this.desc = desc;
        }
        public int xpReward() { return 40 + level * 22 + (boss ? 120 : 0); }
        public int goldReward() { return 50 + level * 16 + (boss ? 180 : 0); }
        public int tokenReward() { return boss ? 6 : (id % 4 == 3 ? 2 : 0); }
    }

    public static final List<Mission> MISSIONS = new ArrayList<>();
    static {
        String[] areas = {"Akademi Desa", "Hutan Bambu", "Sungai Jernih", "Gua Batu",
                "Pasar Malam", "Gunung Kabut", "Danau Cermin", "Gerbang Terakhir"};
        String[][] foes = {
            {"Boneka Latihan", "Siswa Jahil", "Penjaga Gerbang", "Guru Bayangan", "Kepala Latihan"},
            {"Serigala Bambu", "Pencuri Buah", "Ninja Ranting", "Beruang Madu", "Raja Hutan Kecil"},
            {"Kepiting Sungai", "Ninja Arus", "Ular Air", "Penjaga Jembatan", "Ratu Arus"},
            {"Kelelawar Gua", "Golem Kecil", "Ninja Batu", "Penambang Gelap", "Raksasa Gua"},
            {"Copet Pasar", "Ninja Lentera", "Penjual Palsu", "Pengawal Gelap", "Bos Pasar Malam"},
            {"Elang Kabut", "Ninja Puncak", "Kambing Gunung", "Penjaga Kuil", "Pertapa Kabut"},
            {"Ikan Koi Raksasa", "Ninja Cermin", "Bayangan Danau", "Penjaga Dermaga", "Naga Danau Kecil"},
            {"Penjaga Gerbang", "Ninja Lima Warna", "Klon Penjaga", "Komandan Bayangan", "Penjaga Terakhir"},
        };
        String[] tasks = {"Latihan dasar", "Jaga jalan desa", "Antar gulungan penting", "Usir pengganggu", "Ujian daerah"};
        int id = 0;
        for (int a = 0; a < 8; a++) {
            for (int s = 0; s < 5; s++) {
                int level = 1 + a * 5 + s;
                boolean boss = s == 4;
                int pet = (s == 2 && a < 6) ? a : -1;
                MISSIONS.add(new Mission(id, tasks[s] + " " + (a + 1) + "-" + (s + 1), areas[a],
                        foes[a][s], level, (a + s) % 5, boss, pet,
                        "Kalahkan " + foes[a][s] + " di " + areas[a] + "." +
                        (pet >= 0 ? " Hewan " + PETS[pet].name + " bisa ditangkap di misi ini." : "")));
                id++;
            }
        }
    }

    public static final String[] ARENA_RANKS = {
        "Pemula", "Siswa", "Penjaga", "Pemburu", "Ahli", "Master", "Legenda Desa"
    };

    public static String arenaRank(int points) {
        int idx = Math.min(ARENA_RANKS.length - 1, Math.max(0, points / 100));
        return ARENA_RANKS[idx];
    }
}
