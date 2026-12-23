package id.animasiid.ninjadesa;

import java.util.Calendar;
import java.util.Random;

/**
 * Tim Ninja + menu misi tingkat v2.6.0 (orisinal): rekan AI desa yang
 * direkrut pakai emas dan ikut bertarung di misi, misi tingkat
 * C/B/A/S, Misi Harian berganti tanggal perangkat, dan Latihan Poin.
 * Murni Java agar bisa diuji di desktop.
 */
public final class Team {
    private Team() {}

    public static final class Companion {
        public final int id, element, gender, levelOffset, price;
        public final int hairColor, outfitColor, headbandColor;
        public final int[] skillIds;
        public final String name, desc;
        Companion(int id, String name, int element, int gender, int levelOffset,
                  int price, int hair, int outfit, int headband,
                  int[] skillIds, String desc) {
            this.id = id; this.name = name; this.element = element;
            this.gender = gender; this.levelOffset = levelOffset;
            this.price = price; this.hairColor = hair;
            this.outfitColor = outfit; this.headbandColor = headband;
            this.skillIds = skillIds; this.desc = desc;
        }
        /** Level rekan mengikuti level pemain + selisih khasnya. */
        public int levelFor(int playerLevel) {
            return Math.max(1, Math.min(Profile.MAX_LEVEL, playerLevel + levelOffset));
        }
    }

    // Delapan rekan orisinal desa, elemen dan peran berbeda-beda.
    public static final Companion[] COMPANIONS = {
        new Companion(0, "Raka Daun", 4, 0, -2, 800,
                0xFF2E7D32, 0xFF43A047, 0xFFC62828, new int[]{16, 46},
                "Ninja angin lincah dari hutan bambu, pukulan taijutsunya cepat."),
        new Companion(1, "Sari Bara", 0, 1, -1, 1200,
                0xFFB71C1C, 0xFFE65100, 0xFFFFD54F, new int[]{0, 1},
                "Penjaga dapur desa berelemen api, semburannya membakar lawan."),
        new Companion(2, "Bimo Arus", 1, 0, 0, 1800,
                0xFF0D47A1, 0xFF1565C0, 0xFFFFFFFF, new int[]{4, 5, 23},
                "Ninja sungai yang tenang, bisa menyembuhkan di tengah misi."),
        new Companion(3, "Tania Kilat", 2, 1, 1, 2600,
                0xFFF9A825, 0xFF6A1B9A, 0xFF212121, new int[]{8, 9, 50},
                "Pelari petir desa, sikuan senyapnya sering kritikal."),
        new Companion(4, "Dewi Batu", 3, 1, 0, 3200,
                0xFF4E342E, 0xFF6D4C41, 0xFF2E7D32, new int[]{12, 13, 48},
                "Penjaga gerbang berelemen tanah, kuda-kudanya sulit ditembus."),
        new Companion(5, "Nara Kabut", 4, 1, 2, 4500,
                0xFF6A1B9A, 0xFF4527A0, 0xFFFFF8E1, new int[]{52, 53, 17},
                "Ahli genjutsu kabut pagi, membuat musuh meleset dan lumpuh."),
        new Companion(6, "Galih Lentera", 0, 0, 3, 6500,
                0xFF263238, 0xFFAD1457, 0xFFFFD54F, new int[]{2, 47, 49},
                "Penjaga pasar malam, tendangan putar dan napas pemulihnya andal."),
        new Companion(7, "Putri Danau Cermin", 1, 1, 5, 12000,
                0xFFAD1457, 0xFF00838F, 0xFFFFD54F, new int[]{6, 55, 56},
                "Penjaga danau cermin, genjutsu cerminnya memantulkan serangan."),
    };

    public static Companion companion(int id) {
        return id >= 0 && id < COMPANIONS.length ? COMPANIONS[id] : null;
    }

    /** Buat petarung rekan untuk misi (level mengikuti pemain). */
    public static Battle.Fighter fighterFor(Profile p, int companionId) {
        return fighterForLevel(companionId, p.level);
    }
    /** Petarung rekan dari level pemilik (PvP tim: sama di kedua HP). */
    public static Battle.Fighter fighterForLevel(int companionId, int playerLevel) {
        Companion c = companion(companionId);
        if (c == null) return null;
        Battle.Fighter f = new Battle.Fighter();
        int lv = c.levelFor(playerLevel);
        f.name = c.name; f.level = lv; f.element = c.element; f.npc = true;
        f.gender = c.gender; f.hairColor = c.hairColor;
        f.outfitColor = c.outfitColor; f.headbandColor = c.headbandColor;
        f.maxHp = 120 + lv * 19;
        f.maxCp = 90 + lv * 11;
        f.hp = f.maxHp; f.cp = f.maxCp;
        f.atk = 13 + lv * 3;
        f.def = 4 + lv;
        f.dodge = 7;
        f.critChance = 12;
        f.agility = 24 + lv * 2;
        for (int sid : c.skillIds) {
            GameData.Skill s = GameData.skill(sid);
            if (s != null) f.skillLevels.put(sid, Math.min(5, 1 + lv / 20));
        }
        f.skillLevels.put(20, 1);
        int[] weapons = {44, 36, 35, 39, 40, 41, 43, 45};
        f.gear[0] = weapons[c.id % weapons.length];
        f.gear[1] = 46 + (c.id % 8);
        f.gear[2] = 18 + (c.id % 4);
        // Poin elemen rekan: fokus elemennya sendiri.
        f.elemPoints[c.element] = Math.min(Profile.ELEM_POINT_CAP, lv / 2);
        return f;
    }

    // ---------- Misi tingkat C/B/A/S ----------
    public static final String[] TIER_NAMES = {"Tingkat C", "Tingkat B", "Tingkat A", "Tingkat S"};
    /** Selisih level musuh dari level pemain per tingkat. */
    public static final int[] TIER_LEVEL_OFF = {-5, 0, 8, 18};
    /** Jumlah musuh per tingkat (tim melawan lebih dari satu). */
    public static final int[] TIER_ENEMIES = {1, 2, 2, 3};

    public static int tierEnemyLevel(int tier, int playerLevel) {
        int t = Math.max(0, Math.min(3, tier));
        return Math.max(1, Math.min(Profile.MAX_LEVEL, playerLevel + TIER_LEVEL_OFF[t]));
    }
    public static int tierGold(int tier, int enemyLevel) {
        int t = Math.max(0, Math.min(3, tier));
        return (int) ((60 + enemyLevel * 18) * (1.0 + t * 0.7));
    }
    public static int tierXp(int tier, int enemyLevel) {
        int t = Math.max(0, Math.min(3, tier));
        return (int) ((50 + enemyLevel * 24) * (1.0 + t * 0.6));
    }
    public static int tierToken(int tier) {
        return new int[]{1, 3, 6, 12}[Math.max(0, Math.min(3, tier))];
    }

    private static final String[][] TIER_FOES = {
        {"Pengganggu Jalan Desa", "Pencuri Buah Kebun", "Boneka Latihan Liar"},
        {"Ninja Ranting Gelap", "Penjaga Jembatan Bayangan", "Pemburu Gulungan"},
        {"Komandan Kabut", "Ninja Cermin Danau", "Pengawal Pasar Gelap"},
        {"Penjaga Gerbang Terakhir", "Bayangan Lima Warna", "Raksasa Kabut Puncak"},
    };

    /** Musuh misi tingkat; indeks 0 = musuh utama, sisanya pendamping musuh. */
    public static Battle.Fighter tierEnemy(int tier, int index, int playerLevel, Random rng) {
        int t = Math.max(0, Math.min(3, tier));
        int lv = tierEnemyLevel(t, playerLevel) + (index > 0 ? -2 : 0);
        lv = Math.max(1, lv);
        Battle.Fighter f = new Battle.Fighter();
        f.name = TIER_FOES[t][Math.abs(index) % TIER_FOES[t].length];
        f.level = lv;
        f.element = rng.nextInt(5);
        f.npc = true;
        f.gender = rng.nextInt(2);
        f.hairColor = new int[]{0xFF263238, 0xFF4E342E, 0xFFB71C1C, 0xFF1A237E}[rng.nextInt(4)];
        f.outfitColor = GameData.ELEMENT_COLORS[f.element];
        f.headbandColor = 0xFF212121;
        double mul = index == 0 ? 1.0 + t * 0.18 : 0.72;
        f.maxHp = Math.max(1, (int) ((105 + lv * 19) * mul));
        f.maxCp = 80 + lv * 10;
        f.hp = f.maxHp; f.cp = f.maxCp;
        f.atk = Math.max(1, (int) ((12 + lv * 3) * (index == 0 ? 1.0 + t * 0.08 : 0.85)));
        f.def = 3 + lv;
        f.dodge = 4 + t * 2;
        f.critChance = 10 + t * 2;
        f.agility = 20 + lv * 2;
        f.skillLevels.put(f.element * 4, Math.min(5, 1 + lv / 15));
        if (lv >= 12) f.skillLevels.put(f.element * 4 + 1, 1);
        f.skillLevels.put(20, 1);
        f.enemyKind = 200 + t * 10 + index; // gambar manusia berperlengkapan
        int[] weapons = {10, 34, 35, 37, 38, 39, 40, 42};
        f.gear[0] = weapons[rng.nextInt(weapons.length)];
        f.gear[1] = 46 + rng.nextInt(8);
        f.gear[2] = 18 + rng.nextInt(4);
        return f;
    }

    // ---------- Misi Harian ----------
    /** Kunci tanggal perangkat yyyyMMdd. */
    public static int todayKey(Calendar cal) {
        return cal.get(Calendar.YEAR) * 10000
                + (cal.get(Calendar.MONTH) + 1) * 100
                + cal.get(Calendar.DAY_OF_MONTH);
    }
    public static int todayKey() { return todayKey(Calendar.getInstance()); }

    private static final String[] DAILY_TASKS = {
        "Usir pengganggu pasar pagi", "Jaga gerbang desa semalam",
        "Antar gulungan ke kuil kabut", "Bersihkan sarang serigala bambu",
        "Kawal pedagang lentera", "Periksa danau cermin yang keruh",
        "Latih siswa akademi di hutan",
    };
    public static String dailyTaskName(int dateKey) {
        return DAILY_TASKS[Math.floorMod(dateKey, DAILY_TASKS.length)];
    }
    public static int dailyElement(int dateKey) { return Math.floorMod(dateKey, 5); }
    public static boolean dailyClaimed(Profile p, int dateKey) {
        return p != null && p.lastDailyClaim == dateKey;
    }
    public static int dailyGold(int playerLevel) { return 200 + playerLevel * 25; }
    public static int dailyToken() { return 8; }
    public static int dailyXp(int playerLevel) { return 80 + playerLevel * 30; }

    public static Battle.Fighter dailyEnemy(int dateKey, int playerLevel) {
        Random rng = new Random(dateKey * 31L + 7);
        Battle.Fighter f = tierEnemy(1, 0, playerLevel, rng);
        f.name = "Pengganggu Harian";
        f.element = dailyElement(dateKey);
        f.outfitColor = GameData.ELEMENT_COLORS[f.element];
        f.skillLevels.clear();
        f.skillLevels.put(f.element * 4, Math.min(5, 1 + playerLevel / 15));
        f.skillLevels.put(20, 1);
        return f;
    }

    // ---------- Latihan Poin ----------
    public static final int TRAINING_BONUS_CAP = 40;
    public static Battle.Fighter trainingEnemy(int playerLevel) {
        Random rng = new Random(1234L + playerLevel);
        Battle.Fighter f = tierEnemy(0, 0, playerLevel, rng);
        f.name = "Boneka Latihan Poin";
        f.maxHp = Math.max(60, f.maxHp * 3 / 4);
        f.hp = f.maxHp;
        f.atk = Math.max(1, f.atk * 3 / 4);
        return f;
    }
}
