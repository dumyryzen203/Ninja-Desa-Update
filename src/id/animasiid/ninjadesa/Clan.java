package id.animasiid.ninjadesa;

import java.util.ArrayList;
import java.util.List;

/**
 * Klan offline: anggota AI, tugas, kontribusi, dan peringkat antar klan.
 * Semua nama/data orisinal; tanpa server dan tanpa internet.
 * Tanpa dependensi Android agar bisa diuji di desktop.
 */
public final class Clan {
    private Clan() {}

    public static final class Member {
        public final String name;
        public final int baseLevel, element;
        Member(String n, int lv, int el) { name = n; baseLevel = lv; element = el; }
    }

    public static final class Info {
        public final int id, color, emblemElement, basePoints;
        public final String name, leader, motto;
        public final Member[] members;
        Info(int id, String name, String leader, String motto, int color, int emblem,
             int basePoints, Member[] members) {
            this.id = id; this.name = name; this.leader = leader; this.motto = motto;
            this.color = color; this.emblemElement = emblem;
            this.basePoints = basePoints; this.members = members;
        }
    }

    private static Member m(String n, int lv, int el) { return new Member(n, lv, el); }

    public static final Info[] CLANS = {
        new Info(0, "Klan Bambu Hijau", "Tetua Laras", "Lentur diterpa angin, tegak kembali.",
                0xFF2E7D32, 4, 1250, new Member[]{
                m("Sinta", 12, 4), m("Bimo", 10, 3), m("Rani", 9, 1), m("Damar", 8, 0), m("Laras", 18, 4)}),
        new Info(1, "Klan Bara Pagi", "Tetua Agnira", "Api kecil dijaga, api besar diarahkan.",
                0xFFE65100, 0, 1420, new Member[]{
                m("Bagas", 14, 0), m("Kirana", 11, 2), m("Tegar", 10, 3), m("Wulan", 9, 1), m("Agnira", 20, 0)}),
        new Info(2, "Klan Sungai Jernih", "Tetua Tirta", "Jernih pikiran, deras langkah.",
                0xFF1565C0, 1, 1180, new Member[]{
                m("Nila", 11, 1), m("Samudra", 13, 1), m("Prita", 8, 4), m("Galih", 9, 3), m("Tirta", 17, 1)}),
        new Info(3, "Klan Batu Kokoh", "Tetua Wirabumi", "Diam seperti batu, setia seperti gunung.",
                0xFF6D4C41, 3, 1360, new Member[]{
                m("Bara", 12, 3), m("Sari", 10, 0), m("Jati", 11, 3), m("Mega", 9, 2), m("Wirabumi", 19, 3)}),
        new Info(4, "Klan Petir Senja", "Tetua Kilat", "Datang secepat kilat, pergi tanpa jejak.",
                0xFFF9A825, 2, 1510, new Member[]{
                m("Raka", 15, 2), m("Dewi", 12, 4), m("Fajar", 11, 0), m("Intan", 10, 1), m("Kilat", 21, 2)}),
        new Info(5, "Klan Daun Tenang", "Tetua Asri", "Tenang di luar, waspada di dalam.",
                0xFF00897B, 4, 1090, new Member[]{
                m("Ayu", 9, 4), m("Rizki", 10, 1), m("Tania", 8, 2), m("Yoga", 11, 3), m("Asri", 16, 4)}),
    };

    public static Info info(int id) {
        return id >= 0 && id < CLANS.length ? CLANS[id] : null;
    }

    // ---------- Tugas klan bertingkat (sekali klaim per tingkat) ----------
    public static final int TASK_MISSION = 0, TASK_ARENA = 1, TASK_PET = 2, TASK_DONATE = 3;

    public static final class Task {
        public final int id, type, target, points, gold, token, itemId;
        public final String title;
        Task(int id, int type, int target, String title, int points, int gold, int token, int itemId) {
            this.id = id; this.type = type; this.target = target; this.title = title;
            this.points = points; this.gold = gold; this.token = token; this.itemId = itemId;
        }
    }

    public static final Task[] TASKS = {
        new Task(0, TASK_MISSION, 1, "Menang 1 misi untuk klan", 20, 60, 0, -1),
        new Task(1, TASK_MISSION, 3, "Menang 3 misi untuk klan", 40, 120, 1, -1),
        new Task(2, TASK_MISSION, 6, "Menang 6 misi untuk klan", 70, 220, 2, 0),
        new Task(3, TASK_MISSION, 12, "Menang 12 misi untuk klan", 120, 400, 4, 2),
        new Task(4, TASK_ARENA, 1, "Menang 1 duel arena", 25, 80, 1, -1),
        new Task(5, TASK_ARENA, 3, "Menang 3 duel arena", 55, 180, 2, -1),
        new Task(6, TASK_ARENA, 6, "Menang 6 duel arena", 100, 320, 4, 1),
        new Task(7, TASK_PET, 1, "Tangkap 1 hewan pendamping", 45, 150, 2, -1),
        new Task(8, TASK_PET, 2, "Tangkap 2 hewan pendamping", 90, 300, 4, 3),
        new Task(9, TASK_DONATE, 200, "Sumbang total 200 emas ke kas klan", 30, 0, 1, -1),
        new Task(10, TASK_DONATE, 1000, "Sumbang total 1.000 emas ke kas klan", 90, 0, 5, -1),
        new Task(11, TASK_MISSION, 25, "Menang 25 misi untuk klan", 200, 700, 8, 3),
    };

    public static Task task(int id) {
        return id >= 0 && id < TASKS.length ? TASKS[id] : null;
    }

    public static int progress(Profile p, Task t) {
        switch (t.type) {
            case TASK_MISSION: return p.clanMissionWins;
            case TASK_ARENA: return p.clanArenaWins;
            case TASK_PET: return p.clanPetsCaught;
            case TASK_DONATE: return p.clanGoldDonated;
            default: return 0;
        }
    }

    public static boolean claimed(Profile p, Task t) {
        return (p.clanClaimedTasks & (1 << t.id)) != 0;
    }

    public static boolean claimable(Profile p, Task t) {
        return p.clanId >= 0 && !claimed(p, t) && progress(p, t) >= t.target;
    }

    /** Klaim hadiah tugas. Klaim ganda dan tugas belum selesai ditolak. */
    public static boolean claim(Profile p, int taskId) {
        Task t = task(taskId);
        if (t == null || !claimable(p, t)) return false;
        p.clanClaimedTasks |= (1 << t.id);
        p.clanContribution += t.points;
        p.gold += t.gold;
        p.token += t.token;
        if (t.itemId >= 0) p.addItem(t.itemId, 1);
        return true;
    }

    // ---------- Gabung / keluar / pindah ----------
    private static void resetClanProgress(Profile p) {
        p.clanContribution = 0;
        p.clanMissionWins = 0;
        p.clanArenaWins = 0;
        p.clanPetsCaught = 0;
        p.clanGoldDonated = 0;
        p.clanClaimedTasks = 0;
    }

    /** Bergabung (atau pindah) ke klan. Kontribusi mulai dari nol di klan baru. */
    public static boolean join(Profile p, int clanId) {
        if (info(clanId) == null || p.clanId == clanId) return false;
        p.clanId = clanId;
        resetClanProgress(p);
        return true;
    }

    public static boolean leave(Profile p) {
        if (p.clanId < 0) return false;
        p.clanId = -1;
        resetClanProgress(p);
        return true;
    }

    /** Catat kejadian untuk tugas klan; hanya bila sedang bergabung. */
    public static void record(Profile p, int type, int amount) {
        if (p == null || p.clanId < 0 || amount <= 0) return;
        switch (type) {
            case TASK_MISSION: p.clanMissionWins += amount; break;
            case TASK_ARENA: p.clanArenaWins += amount; break;
            case TASK_PET: p.clanPetsCaught += amount; break;
            case TASK_DONATE: p.clanGoldDonated += amount; break;
            default: break;
        }
    }

    /** Sumbang emas ke kas klan: 100 emas = 5 poin kontribusi. */
    public static boolean donate(Profile p, int gold) {
        if (p.clanId < 0 || gold <= 0 || p.gold < gold) return false;
        p.gold -= gold;
        record(p, TASK_DONATE, gold);
        p.clanContribution += gold / 20;
        return true;
    }

    // ---------- Poin, peringkat, anggota AI, manfaat ----------
    /**
     * Poin klan saat ini. Klan pemain bertambah dari kontribusi pemain;
     * klan lain tumbuh deterministik mengikuti progres misi pemain
     * (tanpa acak), jadi peringkat berubah masuk akal seiring bermain.
     */
    public static int points(Profile p, int clanId) {
        Info c = info(clanId);
        if (c == null) return 0;
        int growth = p.missionsCompletedCount() * (6 + clanId * 2)
                + p.arenaPoints / 25;
        int pts = c.basePoints + growth;
        if (p.clanId == clanId) pts += p.clanContribution;
        return pts;
    }

    /** Peringkat klan (1 = teratas) menurut poin saat ini. */
    public static int rank(Profile p, int clanId) {
        int mine = points(p, clanId);
        int r = 1;
        for (Info c : CLANS) {
            if (c.id == clanId) continue;
            int other = points(p, c.id);
            if (other > mine || (other == mine && c.id < clanId)) r++;
        }
        return r;
    }

    /** Urutan klan dari poin tertinggi. */
    public static List<Info> standings(Profile p) {
        List<Info> list = new ArrayList<>();
        for (Info c : CLANS) list.add(c);
        list.sort((a, b) -> {
            int d = points(p, b.id) - points(p, a.id);
            return d != 0 ? d : a.id - b.id;
        });
        return list;
    }

    /** Level anggota AI saat ini: naik perlahan mengikuti kontribusi pemain. */
    public static int memberLevel(Profile p, Info clan, Member member) {
        int bonus = p.clanId == clan.id
                ? Math.min(10, p.clanContribution / 60 + p.clanMissionWins / 4)
                : Math.min(6, p.missionsCompletedCount() / 8);
        return Math.min(50, member.baseLevel + bonus);
    }

    /** Tingkat keanggotaan dari kontribusi: 0 belum, 1 anggota, 2 terpercaya, 3 teladan. */
    public static int memberTier(Profile p) {
        if (p.clanId < 0) return 0;
        if (p.clanContribution >= 400) return 3;
        if (p.clanContribution >= 150) return 2;
        return 1;
    }

    public static String tierName(int tier) {
        switch (tier) {
            case 1: return "Anggota";
            case 2: return "Anggota Terpercaya";
            case 3: return "Anggota Teladan";
            default: return "Belum bergabung";
        }
    }

    /** Diskon harga emas di toko (persen) sesuai tingkat keanggotaan. */
    public static int shopDiscountPercent(Profile p) {
        int tier = memberTier(p);
        return tier >= 3 ? 10 : tier == 2 ? 5 : 0;
    }

    /** Bonus emas hadiah misi (persen) sesuai tingkat keanggotaan. */
    public static int missionGoldBonusPercent(Profile p) {
        int tier = memberTier(p);
        return tier >= 3 ? 10 : tier == 2 ? 5 : 0;
    }

    public static int discountedPrice(Profile p, int price) {
        int d = shopDiscountPercent(p);
        if (price <= 0 || d == 0) return price;
        return Math.max(1, price - price * d / 100);
    }

    public static String benefitText(Profile p) {
        int tier = memberTier(p);
        if (tier == 0) return "Bergabunglah untuk tugas, hadiah, dan manfaat klan.";
        if (tier == 1) return "Manfaat: tugas klan berhadiah. Naikkan kontribusi untuk diskon toko.";
        return "Manfaat: diskon toko " + shopDiscountPercent(p) + "% dan bonus emas misi "
                + missionGoldBonusPercent(p) + "%.";
    }
}
