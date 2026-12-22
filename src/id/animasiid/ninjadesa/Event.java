package id.animasiid.ninjadesa;

/**
 * Acara terbatas "Festival Segel Langit" (v2.2.0).
 *
 * Jadwal berbasis tanggal lokal perangkat: siklus 14 hari, 10 hari
 * BUKA lalu 4 hari TUTUP. Siklus acuan dimulai 20 Desember 2026,
 * sehingga 20-29 Desember 2026 buka, 30 Desember 2026-2 Januari 2027
 * tutup, lalu buka lagi 3 Januari 2027, dan seterusnya.
 *
 * Delapan jurus mematikan event (id 38..45) hanya bisa dibeli di acara
 * ini memakai token. Upgrade dilakukan di Akademi, juga hanya token.
 * Kelas ini murni Java agar jadwal, harga, dan aturan beli/upgrade bisa
 * diuji di desktop.
 */
public final class Event {
    private Event() {}

    public static final String NAME = "Festival Segel Langit";
    public static final int CYCLE_DAYS = 14;
    public static final int OPEN_DAYS = 10;
    public static final int CLOSED_DAYS = CYCLE_DAYS - OPEN_DAYS;
    /** Hari epoch (hari sejak 1970-01-01) untuk 20 Desember 2026. */
    public static final long EPOCH_DAY = 20807L;
    public static final int FIRST_SKILL_ID = 38;
    public static final int LAST_SKILL_ID = 45;
    public static final int MAX_SKILL_LEVEL = 10; // v2.5.0: 5 -> 10, biaya token mahal

    public static final class Def {
        public final int skillId;
        public final String focus;
        public final int buyToken;
        /** Biaya upgrade Lv.1->2 ... 9->10 (token). */
        public final int[] upgradeToken;
        Def(int skillId, String focus, int buyToken, int[] upgradeToken) {
            this.skillId = skillId;
            this.focus = focus;
            this.buyToken = buyToken;
            this.upgradeToken = upgradeToken;
        }
        public int totalTokenToMax() {
            int total = buyToken;
            for (int cost : upgradeToken) total += cost;
            return total;
        }
    }

    public static final Def[] DEFS = {
        new Def(38, "Fokus Serangan", 12000, new int[]{6000,9000,13000,18000,27000,37800,52200,70200,93600}),
        new Def(39, "Fokus Pertahanan", 7000, new int[]{3500,5500,8000,11000,16500,23100,31900,42900,57200}),
        new Def(40, "Fokus Kritikal Mematikan", 10000, new int[]{5000,7500,11000,15000,22500,31500,43500,58500,78000}),
        new Def(41, "Fokus Pengendali Alur Pertempuran", 12000, new int[]{6000,9000,13000,18000,27000,37800,52200,70200,93600}),
        new Def(42, "Fokus Hisap Kehidupan", 8000, new int[]{4000,6000,8500,12000,18000,25200,34800,46800,62400}),
        new Def(43, "Fokus Racun/Bakar Bertahap", 9000, new int[]{4500,7000,10000,14000,21000,29400,40600,54600,72800}),
        new Def(44, "Fokus Segel Chakra", 8500, new int[]{4500,6500,9500,13000,19500,27300,37700,50700,67600}),
        new Def(45, "Fokus Serangan Balik/Hindar", 9500, new int[]{5000,7500,10500,14500,21750,30450,42050,56550,75400}),
    };

    public static boolean isEventSkill(int skillId) {
        return skillId >= FIRST_SKILL_ID && skillId <= LAST_SKILL_ID;
    }

    public static Def def(int skillId) {
        return isEventSkill(skillId) ? DEFS[skillId - FIRST_SKILL_ID] : null;
    }

    /** Skala efek jurus event: Lv.1=1,0x, Lv.5=2,0x, Lv.10=3,0x. */
    public static double scale(int level) {
        int lv = Math.max(1, Math.min(MAX_SKILL_LEVEL, level));
        return lv <= 5 ? 1.0 + (lv - 1) * 0.25 : 2.0 + (lv - 5) * 0.20;
    }

    public static int scaledPower(int skillId, int level) {
        GameData.Skill s = GameData.skill(skillId);
        return s == null ? 0 : (int) Math.round(s.power * scale(level));
    }

    /** Biaya upgrade dari level saat ini ke level berikutnya; 0 bila maks/tidak sah. */
    public static int upgradeCostToken(int skillId, int currentLevel) {
        Def d = def(skillId);
        if (d == null || currentLevel < 1 || currentLevel >= MAX_SKILL_LEVEL) return 0;
        return d.upgradeToken[currentLevel - 1];
    }

    /**
     * Penjelasan efek yang benar-benar dipakai Battle, per level jurus.
     * Angka di sini harus selalu selaras dengan rumus di Battle.java.
     */
    public static String effectText(int skillId, int level) {
        int lv = Math.max(1, Math.min(MAX_SKILL_LEVEL, level));
        int power = scaledPower(skillId, lv);
        int plv = Math.min(lv, 6); // persen dibatasi agar tidak berlebihan
        switch (skillId) {
            case 38:
                return "Serangan satu target berkekuatan " + power
                        + ". Damage terbesar di antara jurus event.";
            case 39:
                return "Perisai " + power + " selama " + (lv >= 5 ? 4 : 3)
                        + " giliran, damage masuk dikurangi " + (10 + plv * 5)
                        + "%, dan " + (15 + plv * 5) + "% serangan dipantulkan.";
            case 40:
                return "Kekuatan " + power + ", peluang kritikal " + (50 + plv * 5)
                        + "% dengan damage kritikal x" + critMulText(lv)
                        + ". Bila HP musuh " + (15 + plv * 3)
                        + "% atau kurang, bonus eksekusi +" + (40 + plv * 10) + "%.";
            case 41:
                return "Kekuatan " + power
                        + ". Musuh terkena Segel Kendali: kehilangan 1 giliran berikutnya"
                        + " dan jurus di atas 35 CP terkunci " + (1 + lv)
                        + " giliran. Kamu yang mengendalikan tempo.";
            case 42:
                return "Kekuatan " + power + ". Memulihkan HP sebesar " + (30 + plv * 5)
                        + "% damage dan CP sebesar " + (15 + plv * 5) + "% damage.";
            case 43:
                return "Serangan awal berkekuatan " + power
                        + ", lalu Bara Racun membakar " + (3 + plv)
                        + "% HP maks musuh per giliran selama 3 giliran"
                        + " (maks 2 tumpukan).";
            case 44:
                return "Kekuatan " + power + ", menguras " + (35 + lv * 10)
                        + " CP musuh dan mengunci jurus di atas 35 CP selama "
                        + (1 + lv) + " giliran.";
            case 45:
                return "Postur Cermin " + (lv >= 4 ? 3 : 2)
                        + " giliran: peluang hindar +" + (40 + plv * 5)
                        + " poin dan serangan balik otomatis sebesar "
                        + (60 + plv * 14) + "% Serang bila diserang.";
            default:
                return "";
        }
    }

    private static String critMulText(int level) {
        int tenths = 20 + level * 2; // Lv.1 x2,2 ... Lv.5 x3,0
        return (tenths / 10) + "," + (tenths % 10);
    }

    // ---------- Jadwal ----------
    public static final class Status {
        public final boolean open;
        public final boolean forced;
        /** Hari ke-0..13 di dalam siklus 14 hari. */
        public final int cycleDay;
        /** Hari epoch saat status berubah berikutnya (tengah malam lokal). */
        public final long nextChangeEpochDay;
        Status(boolean open, boolean forced, int cycleDay, long nextChangeEpochDay) {
            this.open = open;
            this.forced = forced;
            this.cycleDay = cycleDay;
            this.nextChangeEpochDay = nextChangeEpochDay;
        }
        /** Sisa hari termasuk hari ini sebelum status berubah. */
        public int daysIncludingToday(long todayEpochDay) {
            return (int) Math.max(1, nextChangeEpochDay - todayEpochDay);
        }
    }

    public static Status status(long epochDay, boolean forceOpen) {
        long rel = epochDay - EPOCH_DAY;
        int cycleDay = (int) Math.floorMod(rel, (long) CYCLE_DAYS);
        boolean naturalOpen = cycleDay < OPEN_DAYS;
        long nextChange = naturalOpen
                ? epochDay + (OPEN_DAYS - cycleDay)
                : epochDay + (CYCLE_DAYS - cycleDay);
        return new Status(naturalOpen || forceOpen, forceOpen && !naturalOpen,
                cycleDay, nextChange);
    }

    public static boolean isOpen(long epochDay, boolean forceOpen) {
        return status(epochDay, forceOpen).open;
    }

    /** Hari epoch dari tanggal kalender (algoritma days-from-civil). */
    public static long epochDay(int year, int month, int day) {
        int y = month <= 2 ? year - 1 : year;
        int era = Math.floorDiv(y, 400);
        int yoe = y - era * 400;
        int mp = Math.floorMod(month + 9, 12);
        int doy = (153 * mp + 2) / 5 + day - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097L + doe - 719468L;
    }

    private static final String[] MONTHS = {
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    };

    /** Tanggal Indonesia dari hari epoch, mis. "3 Januari 2027". */
    public static String dateText(long epochDay) {
        long z = epochDay + 719468L;
        long era = Math.floorDiv(z, 146097L);
        long doe = z - era * 146097L;
        long yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
        long y = yoe + era * 400;
        long doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        long mp = (5 * doy + 2) / 153;
        long day = doy - (153 * mp + 2) / 5 + 1;
        long month = mp + (mp < 10 ? 3 : -9);
        long year = y + (month <= 2 ? 1 : 0);
        return day + " " + MONTHS[(int) month - 1] + " " + year;
    }

    private static final String[] MONTHS_SHORT = {
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    };

    /** Tanggal pendek untuk pil event desa, mis. "30 Des". */
    public static String shortDateText(long epochDay) {
        String full = dateText(epochDay); // "30 Desember 2026"
        String[] parts = full.split(" ");
        int month = 1;
        for (int i = 0; i < MONTHS.length; i++)
            if (MONTHS[i].equals(parts[1])) month = i + 1;
        return parts[0] + " " + MONTHS_SHORT[month - 1];
    }

    /** Teks pil event pendek di pojok kiri atas desa (v2.4.1). */
    public static String pillText(Status st) {
        if (st.forced) return "🎪 Event BUKA (tes)";
        return st.open
                ? "🎪 Event BUKA • tutup " + shortDateText(st.nextChangeEpochDay)
                : "🎪 Event TUTUP • buka " + shortDateText(st.nextChangeEpochDay);
    }

    public static String scheduleText() {
        return "Siklus 14 hari: " + OPEN_DAYS + " hari buka, " + CLOSED_DAYS
                + " hari tutup, bergilir mengikuti tanggal perangkat. "
                + "Contoh: 20-29 Desember 2026 buka, 30 Desember 2026-"
                + "2 Januari 2027 tutup, 3 Januari 2027 buka lagi.";
    }

    // ---------- Beli & upgrade (hanya token) ----------
    /**
     * Beli jurus event Lv.1. @return null bila berhasil, pesan kesalahan
     * Bahasa Indonesia bila ditolak. Emas tidak pernah disentuh.
     */
    public static String buy(Profile p, int skillId, long todayEpochDay) {
        Def d = def(skillId);
        GameData.Skill s = GameData.skill(skillId);
        if (p == null || d == null || s == null) return "Jurus event tidak dikenal.";
        if (p.skillLevel(skillId) > 0)
            return s.name + " sudah dimiliki Lv." + p.skillLevel(skillId)
                    + ". Upgrade di Akademi memakai token.";
        Status st = status(todayEpochDay, p.eventForceOpen);
        if (!st.open)
            return NAME + " sedang tutup. Buka lagi " + dateText(st.nextChangeEpochDay)
                    + ". Jurus yang sudah dimiliki tetap bisa dipakai dan di-upgrade.";
        if (p.token < d.buyToken)
            return "Token tidak cukup: butuh " + DevCheat.fmt(d.buyToken)
                    + " token, kamu punya " + DevCheat.fmt(p.token)
                    + " token. Jurus event tidak bisa dibeli dengan emas.";
        p.token -= d.buyToken;
        p.skills.put(skillId, 1);
        return null;
    }

    /**
     * Upgrade jurus event di Akademi memakai token. Boleh dilakukan walau
     * event sedang tutup, asal jurusnya sudah dimiliki.
     * @return null bila berhasil, pesan kesalahan bila ditolak.
     */
    public static String upgrade(Profile p, int skillId) {
        Def d = def(skillId);
        GameData.Skill s = GameData.skill(skillId);
        if (p == null || d == null || s == null) return "Jurus event tidak dikenal.";
        int lv = p.skillLevel(skillId);
        if (lv <= 0)
            return s.name + " belum dimiliki. Beli dulu di Acara Terbatas memakai token.";
        if (lv >= MAX_SKILL_LEVEL) return s.name + " sudah level maksimum (Lv.5).";
        int cost = upgradeCostToken(skillId, lv);
        if (p.token < cost)
            return "Token tidak cukup untuk upgrade: butuh " + DevCheat.fmt(cost)
                    + " token, kamu punya " + DevCheat.fmt(p.token)
                    + " token. Upgrade jurus event tidak bisa memakai emas.";
        p.token -= cost;
        p.skills.put(skillId, lv + 1);
        return null;
    }
}
