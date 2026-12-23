package id.animasiid.ninjadesa;

import java.util.Random;

/**
 * Sistem v2.8.0 hasil pemetaan fitur genre ninja (konsep mekanismenya
 * saja yang menyerupai; semua nama/teks/angka orisinal Ninja Desa):
 * Talenta garis keturunan + Poin Talenta, Rumah Berburu boss harian +
 * material, enchant elemen, Kartu Gosok beruntun, Tugas Harian,
 * Prestasi bertingkat, musim/fasilitas klan, Villa Hewan, Liga Arena.
 * Murni Java agar teruji di desktop.
 */
public final class Saga {
    private Saga() {}

    // ================= Talenta =================
    public static final class Node {
        public final String name, desc;
        public final boolean active;
        public final int cp, cd;
        Node(String name, boolean active, int cp, int cd, String desc) {
            this.name = name; this.active = active; this.cp = cp; this.cd = cd;
            this.desc = desc;
        }
    }
    public static final class Path {
        public final String name, desc;
        public final Node[] nodes;
        Path(String name, String desc, Node[] nodes) {
            this.name = name; this.desc = desc; this.nodes = nodes;
        }
    }
    private static Node p(String n, String d) { return new Node(n, false, 0, 0, d); }
    private static Node a(String n, int cp, int cd, String d) { return new Node(n, true, cp, cd, d); }

    /** 4 jalur Talenta Utama, masing-masing 6 simpul (pasif/aktif). */
    public static final Path[] TALENTS = {
        new Path("Mata Cermin Desa", "Meniru gerak, ilusi, dan pantulan cermin.", new Node[]{
            p("Tajam Pandang", "Pasif: kritikal +1% per tingkat."),
            a("Kilau Cermin", 35, 5, "Damage + membutakan lawan."),
            p("Langkah Bayang", "Pasif: hindar +1% per tingkat."),
            a("Ilusi Berantai", 50, 7, "Damage + bingung + segel chakra."),
            p("Cermin Utuh", "Pasif: peluang memantulkan damage."),
            a("Gerbang Cermin Agung", 80, 10, "Damage sangat besar, dapat melumpuhkan."),
        }),
        new Path("Gerbang Tubuh Desa", "Taijutsu ekstrem yang mengorbankan tenaga.", new Node[]{
            p("Otot Baja", "Pasif: Serang dan Tahan naik per tingkat."),
            a("Pukulan Gerbang Kedua", 20, 4, "Pukulan berat kritikal."),
            p("Napas Panjang", "Pasif: pulih HP tiap giliran."),
            a("Tendangan Gerbang Keempat", 30, 6, "Empat tendangan beruntun."),
            p("Kulit Gunung", "Pasif: damage masuk berkurang."),
            a("Hantaman Gerbang Terakhir", 45, 10, "Damage raksasa, HP sendiri ikut berkurang 8%."),
        }),
        new Path("Meridian Senyap", "Mengunci aliran chakra lawan.", new Node[]{
            p("Aliran Jernih", "Pasif: CP maksimum dan isi chakra naik."),
            a("Tusukan Meridian", 30, 5, "Damage + kuras CP lawan."),
            p("Mata Arus", "Pasif: kelincahan dan hindar naik."),
            a("Segel Arus Balik", 45, 7, "Damage + segel jurus mahal + kabut."),
            p("Pusaran Dalam", "Pasif: Energi Alam terisi lebih cepat."),
            a("Ledakan Meridian", 70, 10, "Damage membesar mengikuti CP lawan."),
        }),
        new Path("Roh Penjaga Desa", "Roh penjaga menyerap dan melindungi.", new Node[]{
            p("Bisik Roh", "Pasif: serangan menyerap sebagian HP."),
            a("Sabetan Roh", 35, 5, "Damage + serap HP."),
            p("Perisai Roh", "Pasif: mulai bertarung dengan perisai."),
            a("Rantai Roh", 50, 8, "Damage + lawan kehilangan giliran."),
            p("Panen Roh", "Pasif: pulih HP/CP tiap giliran."),
            a("Wujud Penjaga Agung", 75, 11, "Sembuh besar + perisai + serangan menguat."),
        }),
    };
    /** 4 jalur Talenta Rahasia (gabungan dua elemen), 3 simpul. */
    public static final Path[] SECRETS = {
        new Path("Lava Desa", "Api + Tanah: kulit lava dan letusan.", new Node[]{
            p("Kulit Lava", "Pasif: memantulkan damage dan tahan Api."),
            a("Semburan Lava", 45, 6, "Damage Api besar + terbakar."),
            a("Gunung Meletus", 75, 10, "Letusan raksasa + bara bertahap."),
        }),
        new Path("Es Danau Cermin", "Air + Angin: kabut es pembeku.", new Node[]{
            p("Kabut Es", "Pasif: hindar naik, tahan Air."),
            a("Duri Es Danau", 45, 6, "Damage Air + dapat membekukan gerak."),
            a("Badai Es Danau", 75, 10, "Badai es besar + lumpuh dan kabut."),
        }),
        new Path("Bayangan Lentera", "Bayangan senyap pemburu titik lemah.", new Node[]{
            p("Senyap Lentera", "Pasif: kritikal dan kelincahan naik."),
            a("Tikaman Bayangan", 40, 6, "Damage kritikal, bonus eksekusi HP rendah."),
            a("Seribu Lentera", 70, 10, "Damage besar + lawan bingung."),
        }),
        new Path("Hutan Hidup Desa", "Air + Tanah: akar penyembuh pengikat.", new Node[]{
            p("Akar Pulih", "Pasif: pulih HP tiap giliran, sembuh lebih besar."),
            a("Akar Pengikat", 45, 7, "Damage + lawan kehilangan giliran."),
            a("Hutan Bangkit", 70, 10, "Sembuh sangat besar + perisai akar."),
        }),
    };
    public static final int[] TP_COST = {5, 10, 20, 35, 55, 80, 110, 150, 200, 260};
    public static final int TALENT_UNLOCK_LEVEL = 40, TALENT_UNLOCK_RANK = 2; // Jounin
    public static final int SECRET_UNLOCK_LEVEL = 50;
    /** Talenta Rahasia kedua v2.9.0: Lv.70 + rahasia pertama dipilih. */
    public static final int SECRET2_UNLOCK_LEVEL = 70;
    public static final int TP_TRAINING_PER_DAY = 3, TP_TRAINING_REWARD = 10;

    public static boolean talentUnlocked(Profile pr) {
        return pr.level >= TALENT_UNLOCK_LEVEL && pr.rankTier >= TALENT_UNLOCK_RANK;
    }
    public static boolean chooseTalent(Profile pr, int path) {
        if (path < 0 || path >= TALENTS.length || pr.talentPath >= 0
                || !talentUnlocked(pr)) return false;
        pr.talentPath = path;
        return true;
    }
    public static boolean chooseSecret(Profile pr, int path) {
        if (path < 0 || path >= SECRETS.length || pr.secretPath >= 0
                || pr.level < SECRET_UNLOCK_LEVEL) return false;
        pr.secretPath = path;
        return true;
    }
    /** Jalur rahasia kedua: Lv.70, rahasia pertama sudah dipilih, jalur beda. */
    public static boolean chooseSecret2(Profile pr, int path) {
        if (path < 0 || path >= SECRETS.length || pr.secret2Path >= 0
                || pr.secretPath < 0 || path == pr.secretPath
                || pr.level < SECRET2_UNLOCK_LEVEL) return false;
        pr.secret2Path = path;
        return true;
    }
    /** Biaya TP menaikkan simpul dari tingkat cur ke cur+1; -1 bila maks. */
    public static int nodeCost(int cur) {
        return cur < 0 || cur >= 10 ? -1 : TP_COST[cur];
    }
    public static boolean nodePrereqOk(int[] levels, int node) {
        return node <= 0 || levels[node - 1] >= 5;
    }
    public static boolean upgradeTalentNode(Profile pr, boolean secret, int node) {
        return upgradeTalentNodeKind(pr, secret ? 1 : 0, node);
    }
    /** which: 0 utama, 1 rahasia pertama, 2 rahasia kedua (v2.9.0). */
    public static boolean upgradeTalentNodeKind(Profile pr, int which, int node) {
        int[] levels = which == 2 ? pr.secret2Levels
                : which == 1 ? pr.secretLevels : pr.talentLevels;
        Path path = which == 2
                ? (pr.secret2Path >= 0 ? SECRETS[pr.secret2Path] : null)
                : which == 1
                ? (pr.secretPath >= 0 ? SECRETS[pr.secretPath] : null)
                : (pr.talentPath >= 0 ? TALENTS[pr.talentPath] : null);
        if (path == null || node < 0 || node >= path.nodes.length) return false;
        if (!nodePrereqOk(levels, node)) return false;
        int cost = nodeCost(levels[node]);
        if (cost < 0 || pr.talentPoints < cost) return false;
        pr.talentPoints -= cost;
        levels[node]++;
        return true;
    }
    /** Reset talenta: token, 70% TP kembali, jalur bisa dipilih ulang. */
    public static int talentResetCost(Profile pr) { return pr.premiumGold ? 100 : 200; }
    public static boolean resetTalent(Profile pr) {
        if (pr.talentPath < 0 && pr.secretPath < 0 && pr.secret2Path < 0)
            return false;
        int cost = talentResetCost(pr);
        if (pr.token < cost) return false;
        pr.token -= cost;
        int refund = 0;
        for (int lv : pr.talentLevels) for (int i = 0; i < lv; i++) refund += TP_COST[i];
        for (int lv : pr.secretLevels) for (int i = 0; i < lv; i++) refund += TP_COST[i];
        for (int lv : pr.secret2Levels) for (int i = 0; i < lv; i++) refund += TP_COST[i];
        pr.talentPoints += refund * 70 / 100;
        pr.talentPath = -1; pr.secretPath = -1; pr.secret2Path = -1;
        java.util.Arrays.fill(pr.talentLevels, 0);
        java.util.Arrays.fill(pr.secretLevels, 0);
        java.util.Arrays.fill(pr.secret2Levels, 0);
        return true;
    }
    public static int talentLevelSum(Profile pr) {
        int n = 0;
        for (int v : pr.talentLevels) n += v;
        for (int v : pr.secretLevels) n += v;
        for (int v : pr.secret2Levels) n += v;
        return n;
    }

    // ================= Material & Rumah Berburu =================
    public static final String[] MATERIALS = {
        "Mineral Bara", "Kristal Arus", "Serpih Petir", "Batu Gunung", "Serat Angin"};
    public static final class Boss {
        public final String name, mechanic;
        public final int element, missionArt;
        public final double hpMul, atkMul;
        Boss(String name, int element, int missionArt, double hpMul, double atkMul,
             String mechanic) {
            this.name = name; this.element = element; this.missionArt = missionArt;
            this.hpMul = hpMul; this.atkMul = atkMul; this.mechanic = mechanic;
        }
    }
    public static final Boss[] HUNT_BOSSES = {
        new Boss("Raksasa Bara Kawah", 0, 39, 3.2, 1.35, "Membakar dan memantulkan serangan."),
        new Boss("Naga Arus Danau Mati", 1, 34, 3.0, 1.30, "Membersihkan efek buruk, menguras CP."),
        new Boss("Garuda Petir Puncak", 2, 29, 2.8, 1.45, "Kritikal besar, sulit dihindari."),
        new Boss("Golem Gunung Tua", 3, 19, 3.8, 1.20, "Perisai batu dan pantulan keras."),
        new Boss("Elang Badai Gerbang", 4, 24, 2.7, 1.40, "Hindar tinggi dan serangan balik."),
        new Boss("Ratu Lentera Pasar Gelap", 0, 24, 3.1, 1.38, "Ilusi bingung dan segel chakra."),
        new Boss("Pertapa Kabut Terakhir", 4, 29, 3.4, 1.42, "Kabut mimpi dan kendali giliran."),
        new Boss("Penjaga Segel Lima Warna", 2, 39, 4.0, 1.50, "Semua jurus elemen tingkat tinggi."),
    };
    public static int huntBadgeCap(Profile pr) { return pr.premiumGold ? 10 : 5; }
    /** 3 boss yang muncul hari ini (rotasi tanggal perangkat). */
    public static int[] huntToday(int todayKey) {
        Random r = new Random(todayKey * 7919L + 13);
        int[] out = new int[3];
        boolean[] used = new boolean[HUNT_BOSSES.length];
        for (int i = 0; i < 3; i++) {
            int b;
            do { b = r.nextInt(HUNT_BOSSES.length); } while (used[b]);
            used[b] = true; out[i] = b;
        }
        return out;
    }
    public static void refreshHunt(Profile pr, int todayKey) {
        if (pr.huntDate != todayKey) {
            pr.huntDate = todayKey;
            pr.huntBadgesUsed = 0;
            pr.huntDoneMask = 0;
        }
    }
    public static boolean huntCanStart(Profile pr, int boss, int todayKey) {
        refreshHunt(pr, todayKey);
        if (boss < 0 || boss >= HUNT_BOSSES.length) return false;
        boolean today = false;
        for (int b : huntToday(todayKey)) if (b == boss) today = true;
        return today && pr.huntBadgesUsed < huntBadgeCap(pr);
    }
    /** Hadiah menang berburu; kembalikan ringkasan. repeat = boss sama hari ini. */
    public static String applyHuntReward(Profile pr, int boss, int todayKey, Random rng) {
        refreshHunt(pr, todayKey);
        boolean repeat = (pr.huntDoneMask & (1 << boss)) != 0;
        pr.huntDoneMask |= (1 << boss);
        Boss b = HUNT_BOSSES[boss];
        int mat = repeat ? 1 : 2 + rng.nextInt(3);
        int mat2 = repeat ? 0 : 1;
        int other = rng.nextInt(5);
        pr.materials[b.element] += mat;
        if (mat2 > 0) pr.materials[other] += mat2;
        int gold = (repeat ? 150 : 400) + pr.level * (repeat ? 4 : 10);
        int token = repeat ? 1 : 4 + pr.level / 25;
        int tp = repeat ? 0 : 5;
        pr.gold += gold; pr.token += token; pr.talentPoints += tp;
        pr.statHunt++;
        return MATERIALS[b.element] + " +" + mat
                + (mat2 > 0 ? ", " + MATERIALS[other] + " +" + mat2 : "")
                + ", emas +" + gold + ", token +" + token
                + (tp > 0 ? ", Poin Talenta +" + tp : "")
                + (repeat ? " (boss sama hari ini: hadiah dikurangi)" : "");
    }

    // ================= Enchant elemen =================
    public static final int ENCHANT_MAX = 10;
    public static int enchantGoldCost(int cur) { return 300 + cur * 350 + cur * cur * 60; }
    public static int enchantMatCost(int cur) { return 1 + cur / 3; }
    /** which 0 senjata, 1 pelindung. Ganti elemen mereset tingkat ke 1. */
    public static boolean enchant(Profile pr, int which, int element) {
        if (which < 0 || which > 1 || element < 0 || element > 4) return false;
        int curElem = which == 0 ? pr.enchantWeaponElem : pr.enchantArmorElem;
        int curLv = which == 0 ? pr.enchantWeaponLv : pr.enchantArmorLv;
        boolean same = curElem == element;
        int nextLv = same ? curLv + 1 : 1;
        if (nextLv > ENCHANT_MAX) return false;
        int gold = enchantGoldCost(same ? curLv : 0);
        int mat = enchantMatCost(same ? curLv : 0);
        if (pr.gold < gold || pr.materials[element] < mat) return false;
        pr.gold -= gold; pr.materials[element] -= mat;
        if (which == 0) { pr.enchantWeaponElem = element; pr.enchantWeaponLv = nextLv; }
        else { pr.enchantArmorElem = element; pr.enchantArmorLv = nextLv; }
        return true;
    }

    // ================= Item punggung pasif =================
    /** Kode pasif: 0 hindar,1 regenCP,2 regenHP,3 pantul,4 kritikal,
     *  5 damage jurus, 6 sembuh, 7 purify, 8 campuran. */
    public static int backPassiveKind(int itemId) {
        switch (itemId) {
            case 135: case 143: return 0;
            case 136: return 1;
            case 137: return 2;
            case 138: case 144: return 3;
            case 139: return 4;
            case 140: case 146: return 5;
            case 141: return 6;
            case 142: return 7;
            case 145: return 8;
            default: return -1;
        }
    }
    public static int backDodgeBonus(int itemId) {
        return itemId == 135 ? 3 : itemId == 143 ? 6 : itemId == 146 ? 5 : 0;
    }
    public static int backCritBonus(int itemId) {
        return itemId == 139 ? 4 : itemId == 143 ? 3 : 0;
    }
    public static int backDamagePercent(int itemId) {
        return itemId == 140 ? 6 : itemId == 146 ? 10 : 0;
    }
    public static int backReflectPercent(int itemId) {
        return itemId == 138 ? 10 : itemId == 144 ? 18 : 0;
    }

    // ================= Kartu Gosok =================
    public static final int[] SCRATCH_STREAK_CARDS = {0, 1, 2, 3, 3, 4, 6};
    public static void refreshScratch(Profile pr, int todayKey) {
        if (pr.scratchDate == todayKey) return;
        boolean yesterday = pr.scratchDate > 0
                && dayDiff(pr.scratchDate, todayKey) == 1;
        pr.scratchStreak = yesterday ? Math.min(6, pr.scratchStreak + 1) : 1;
        int add = SCRATCH_STREAK_CARDS[pr.scratchStreak] + (pr.premiumGold ? 3 : 0);
        pr.scratchCards = Math.min(12, pr.scratchCards + add);
        pr.scratchDate = todayKey;
    }
    /** Selisih hari dua kunci yyyyMMdd (perkiraan aman lintas bulan). */
    public static int dayDiff(int a, int b) {
        return (int) (epochDay(b) - epochDay(a));
    }
    private static long epochDay(int key) {
        int y = key / 10000, m = (key / 100) % 100, d = key % 100;
        // Algoritme days-from-civil (Howard Hinnant), tanpa dependensi.
        int yy = m <= 2 ? y - 1 : y;
        int era = (yy >= 0 ? yy : yy - 399) / 400;
        int yoe = yy - era * 400;
        int mp = (m + 9) % 12;
        int doy = (153 * mp + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097L + doe - 719468L; // hari sejak 1970-01-01
    }
    public static final class Prize {
        public final int kind, amount; // 0 emas 1 token 2 TP 3 material 4 ramuan 5 XP
        public final String label;
        Prize(int kind, int amount, String label) {
            this.kind = kind; this.amount = amount; this.label = label;
        }
    }
    /** Hadiah titik gosok: deterministik dari benih kartu + titik. */
    public static Prize scratchPrize(long seed, int level) {
        Random r = new Random(seed);
        int roll = r.nextInt(100);
        if (roll < 34) {
            int g = 150 + level * 12 + r.nextInt(200);
            return new Prize(0, g, g + " emas");
        } else if (roll < 52) {
            int t = 2 + r.nextInt(6);
            return new Prize(1, t, t + " token");
        } else if (roll < 66) {
            int tp = 3 + r.nextInt(8);
            return new Prize(2, tp, tp + " Poin Talenta");
        } else if (roll < 80) {
            int m = r.nextInt(5);
            return new Prize(3, m, MATERIALS[m] + " +2");
        } else if (roll < 92) {
            int xp = 60 + level * 14;
            return new Prize(5, xp, xp + " XP");
        } else {
            int t = 20 + r.nextInt(31);
            return new Prize(1, t, t + " token (hadiah besar!)");
        }
    }
    /** Gosok satu titik (0..2). Kembalikan hadiah atau null. */
    public static Prize scratch(Profile pr, int spot, int todayKey) {
        refreshScratch(pr, todayKey);
        if (pr.scratchCards <= 0 || spot < 0 || spot > 2) return null;
        pr.scratchCards--;
        pr.scratchSerial++;
        pr.statScratch++;
        long seed = todayKey * 1000003L + pr.scratchSerial * 97L + spot * 131L;
        Prize pz = scratchPrize(seed, pr.level);
        switch (pz.kind) {
            case 0: pr.gold += pz.amount; break;
            case 1: pr.token += pz.amount; break;
            case 2: pr.talentPoints += pz.amount; break;
            case 3: pr.materials[pz.amount] += 2; break;
            case 5: pr.addXp(pz.amount); break;
            default: break;
        }
        return pz;
    }
    public static boolean buyScratchCard(Profile pr) {
        if (pr.token < 5 || pr.scratchCards >= 12) return false;
        pr.token -= 5; pr.scratchCards++;
        return true;
    }

    // ================= Tugas Harian & Prestasi =================
    public static final String[] TASK_NAMES = {
        "Selesaikan 3 misi apa pun", "Menang arena AI 2 kali",
        "Kalahkan 1 boss Rumah Berburu", "Gosok 2 Kartu Gosok",
        "Selesaikan 4 pertarungan apa pun"};
    public static final int[] TASK_TARGETS = {3, 2, 1, 2, 4};
    public static int taskCounter(Profile pr, int type) {
        switch (type) {
            case 0: return pr.statMissions;
            case 1: return pr.statArena;
            case 2: return pr.statHunt;
            case 3: return pr.statScratch;
            default: return pr.statBattles;
        }
    }
    public static void refreshDailyTask(Profile pr, int todayKey) {
        if (pr.taskDate == todayKey) return;
        pr.taskDate = todayKey;
        pr.taskType = Math.floorMod(todayKey, TASK_NAMES.length);
        pr.taskBase = taskCounter(pr, pr.taskType);
        pr.taskClaimed = false;
    }
    public static int taskProgress(Profile pr, int todayKey) {
        refreshDailyTask(pr, todayKey);
        return Math.max(0, taskCounter(pr, pr.taskType) - pr.taskBase);
    }
    public static boolean claimDailyTask(Profile pr, int todayKey) {
        refreshDailyTask(pr, todayKey);
        if (pr.taskClaimed
                || taskProgress(pr, todayKey) < TASK_TARGETS[pr.taskType]) return false;
        pr.taskClaimed = true;
        pr.gold += 200 + pr.level * 15;
        pr.token += 3;
        pr.talentPoints += 5;
        return true;
    }

    public static final String[] ACH_NAMES = {
        "Petarung Desa", "Pemenang Desa", "Penyelesai Misi", "Bintang Arena",
        "Pemburu Boss", "Penggosok Kartu", "Pandai Besi Rajin", "Pengumpul Jurus"};
    public static final int[][] ACH_TIERS = {
        {10, 50, 200, 500}, {10, 50, 200, 500}, {10, 40, 100, 300},
        {5, 25, 100, 300}, {1, 10, 40, 120}, {3, 15, 50, 150},
        {5, 20, 40, 60}, {5, 15, 30, 50}};
    public static int achCounter(Profile pr, int idx) {
        switch (idx) {
            case 0: return pr.statBattles;
            case 1: return pr.statWins;
            case 2: return pr.statMissions;
            case 3: return pr.statArena;
            case 4: return pr.statHunt;
            case 5: return pr.statScratch;
            case 6: return pr.forgeWeapon + pr.forgeArmor;
            default: return pr.skills.size();
        }
    }
    public static boolean achClaimed(Profile pr, int idx, int tier) {
        return (pr.achClaimedMask & (1 << (idx * 4 + tier))) != 0;
    }
    public static boolean claimAchievement(Profile pr, int idx, int tier) {
        if (idx < 0 || idx >= ACH_NAMES.length || tier < 0 || tier > 3) return false;
        if (achClaimed(pr, idx, tier)) return false;
        if (achCounter(pr, idx) < ACH_TIERS[idx][tier]) return false;
        pr.achClaimedMask |= (1 << (idx * 4 + tier));
        pr.token += 5 + tier * 10;
        pr.gold += 300 + tier * 700;
        pr.talentPoints += 5 + tier * 10;
        return true;
    }
    public static int achPoints(Profile pr) {
        int n = 0;
        for (int i = 0; i < 32; i++)
            if ((pr.achClaimedMask & (1 << i)) != 0) n += 10 + (i % 4) * 10;
        return n;
    }

    // ================= Klan: musim, stamina, fasilitas =================
    public static final String[] FACILITIES = {
        "Kedai Ramen", "Pemandian Air Panas", "Kuil Chakra", "Aula Latihan"};
    public static final String[] FACILITY_DESCS = {
        "Stamina klan maksimum +20 dan pulih lebih banyak tiap hari.",
        "HP maksimum +10% per tingkat saat Perang Klan.",
        "CP maksimum +10% per tingkat saat Perang Klan.",
        "Damage +8% per tingkat saat Perang Klan."};
    public static final int FACILITY_MAX = 3, SEASON_DAYS = 14, CLAN_BATTLE_STAMINA = 20;
    public static int clanStaminaCap(Profile pr) {
        return 100 + pr.clanFacilities[0] * 20;
    }
    public static void refreshClan(Profile pr, int todayKey) {
        if (pr.clanId < 0) return;
        if (pr.clanSeasonStart == 0) {
            pr.clanSeasonStart = todayKey;
            pr.clanStamina = clanStaminaCap(pr);
            pr.clanStaminaDate = todayKey;
            return;
        }
        if (pr.clanStaminaDate != todayKey) {
            int days = Math.max(0, dayDiff(pr.clanStaminaDate, todayKey));
            pr.clanStamina = Math.min(clanStaminaCap(pr),
                    pr.clanStamina + days * (50 + pr.clanFacilities[0] * 15));
            pr.clanStaminaDate = todayKey;
        }
    }
    public static int seasonDay(Profile pr, int todayKey) {
        if (pr.clanSeasonStart == 0) return 1;
        return Math.max(1, dayDiff(pr.clanSeasonStart, todayKey) + 1);
    }
    public static boolean seasonEnded(Profile pr, int todayKey) {
        return pr.clanSeasonStart > 0 && seasonDay(pr, todayKey) > SEASON_DAYS;
    }
    /** Klaim hadiah akhir musim + mulai musim baru (fasilitas reset). */
    public static String claimSeason(Profile pr, int todayKey) {
        if (!seasonEnded(pr, todayKey)) return null;
        int rep = pr.clanReputation;
        int token = rep >= 300 ? 120 : rep >= 200 ? 80 : rep >= 100 ? 45
                : rep >= 40 ? 20 : 5;
        int gold = 500 + rep * 10;
        pr.token += token; pr.gold += gold;
        pr.clanReputation = 0;
        java.util.Arrays.fill(pr.clanFacilities, 0);
        pr.clanSeasonStart = todayKey;
        pr.clanStamina = clanStaminaCap(pr);
        pr.clanStaminaDate = todayKey;
        return "Musim klan selesai! Reputasi " + rep + ": token +" + token
                + ", emas +" + gold + ". Fasilitas direset untuk musim baru.";
    }
    public static int facilityCost(int cur) { return 2000 + cur * 4000; }
    public static boolean upgradeFacility(Profile pr, int idx) {
        if (pr.clanId < 0 || idx < 0 || idx > 3) return false;
        int cur = pr.clanFacilities[idx];
        if (cur >= FACILITY_MAX || pr.gold < facilityCost(cur)) return false;
        pr.gold -= facilityCost(cur);
        pr.clanFacilities[idx]++;
        pr.clanContribution += 10;
        return true;
    }
    /** Perang klan cepat: hasil dihitung dari kekuatan tim + acak. */
    public static boolean quickClanBattle(Profile pr, int todayKey, Random rng) {
        refreshClan(pr, todayKey);
        if (pr.clanId < 0 || pr.clanStamina < CLAN_BATTLE_STAMINA) return false;
        pr.clanStamina -= CLAN_BATTLE_STAMINA;
        int power = pr.level * 3 + pr.attack() + pr.defense() * 2
                + pr.teamCount() * 60 + pr.clanFacilities[3] * 40
                + talentLevelSum(pr) * 3;
        int foePower = pr.level * 3 + 120 + rng.nextInt(160);
        boolean win = power + rng.nextInt(120) >= foePower;
        applyClanBattleResult(pr, win, true);
        return win;
    }
    public static void applyClanBattleResult(Profile pr, boolean win, boolean quick) {
        if (win) {
            pr.clanReputation += quick ? 15 : 25;
            pr.clanContribution += quick ? 8 : 15;
            pr.gold += quick ? 150 : 300;
            pr.token += quick ? 1 : 3;
        } else {
            pr.clanReputation = Math.max(0, pr.clanReputation - 10);
            pr.clanContribution += 3;
        }
    }

    // ================= Villa Hewan =================
    public static final String[] PET_BRANCHES = {"Penyerang", "Penjaga", "Penyembuh"};
    public static int villaCost(Profile pr, int petId) {
        return 200 + pr.petLevels[petId] * 60;
    }
    /** Latih hewan cadangan di villa: emas -> XP hewan itu. */
    public static boolean villaTrain(Profile pr, int petId) {
        if (!pr.petOwned(petId) || petId == pr.petId) return false;
        if (pr.petLevels[petId] >= Profile.MAX_LEVEL) return false;
        int cost = villaCost(pr, petId);
        if (pr.gold < cost) return false;
        pr.gold -= cost;
        pr.addPetXpTo(petId, 150);
        return true;
    }
    public static boolean choosePetBranch(Profile pr, int petId, int branch) {
        if (!pr.petOwned(petId) || branch < 0 || branch > 2) return false;
        if (pr.petLevels[petId] < 20) return false;
        if (pr.petBranches[petId] >= 0 && pr.petBranches[petId] != branch) {
            if (pr.gold < 100) return false;
            pr.gold -= 100;
        }
        pr.petBranches[petId] = branch;
        return true;
    }

    // ================= Liga Arena =================
    public static final String[] LEAGUE_DIVISIONS = {
        "Perunggu", "Perak", "Emas", "Platinum", "Berlian", "Legenda"};
    public static int leagueWeek(int todayKey) {
        return (int) (epochDay(todayKey) / 7);
    }
    public static void refreshLeague(Profile pr, int todayKey) {
        int w = leagueWeek(todayKey);
        if (pr.leagueWeek != w) {
            // Poin minggu lalu hangus bila hadiah belum diklaim minggu itu.
            pr.leagueWeek = w;
            pr.leaguePoints = 0;
        }
    }
    public static int leagueDivision(Profile pr) {
        return Math.min(LEAGUE_DIVISIONS.length - 1, pr.leaguePoints / 100);
    }
    public static boolean claimLeague(Profile pr, int todayKey) {
        refreshLeague(pr, todayKey);
        if (pr.leagueClaimedWeek == pr.leagueWeek || pr.leaguePoints < 50)
            return false;
        pr.leagueClaimedWeek = pr.leagueWeek;
        int div = leagueDivision(pr);
        pr.token += 10 + div * 15;
        pr.gold += 500 + div * 800;
        pr.talentPoints += 5 + div * 5;
        return true;
    }

    // ================= Latihan jurus berwaktu =================
    /** Menit latihan belajar jurus baru; 0 = instan. */
    public static int trainingMinutes(GameData.Skill s) {
        if (s == null || s.event || s.category == GameData.CAT_KINJUTSU) return 0;
        if (s.unlockLevel < 11) return 0;
        return Math.min(360, (s.unlockLevel - 10) * 10);
    }
    public static int speedUpTokenCost(Profile pr, long nowMs) {
        if (pr.pendingSkill < 0) return 0;
        long remainMs = Math.max(0, pr.pendingUntil - nowMs);
        long hours = (remainMs + 3599999L) / 3600000L;
        return (int) Math.max(1, hours * 5);
    }
}
