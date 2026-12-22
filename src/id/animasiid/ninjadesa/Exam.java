package id.animasiid.ninjadesa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ujian pangkat (Chunin/Jounin/Anbu/Kage), mode Easy/Hard, penskalaan
 * musuh, dan hadiah eksklusif. Murni Java agar bisa diuji di desktop.
 * Semua nama/aset orisinal.
 *
 * Aturan pangkat v2.2.0: level/XP naik bebas 1-100 dan tidak terpaku
 * pangkat. Pangkat hanya naik dari ujian yang benar-benar lulus,
 * berurutan Genin -> Chunin -> Jounin -> Anbu -> Kage. Level 20/40/80/
 * 100 hanya rekomendasi kesulitan; boss berskala mengikuti level
 * karakter bila level karakter lebih tinggi dari rekomendasi.
 *
 * Aturan hadiah:
 * - Easy: token + senjata eksklusif (ujian: pasti saat pertama kali;
 *   misi biasa: peluang) + XP kecil. Tanpa emas.
 * - Hard: token jauh lebih banyak + emas + XP besar + baju/jurus/item
 *   eksklusif (ujian: pasti saat pertama kali; misi biasa: peluang).
 * - Hadiah eksklusif hanya sekali per mode; mengulang memberi
 *   token/emas/XP saja. Lulus Easy tidak menutup hadiah Hard dan
 *   sebaliknya.
 */
public final class Exam {
    public static final int EASY = 0, HARD = 1;

    public static final class Def {
        public final int index, gateLevel, recommendedLevel, element;
        public final String rank, bossName, bossTitle;
        public final int easyWeaponId, hardClothesId, hardSkillId, hardAmuletId;
        public final int easyToken, hardToken, easyXp, hardXp, hardGold;
        Def(int index, String bossName, String bossTitle, int element,
            int easyToken, int hardToken, int easyXp, int hardXp, int hardGold) {
            this.index = index;
            this.recommendedLevel = Profile.EXAM_RECOMMENDED[index];
            this.gateLevel = this.recommendedLevel; // nama lama = rekomendasi
            this.rank = Profile.RANKS[index + 1];
            this.bossName = bossName; this.bossTitle = bossTitle;
            this.element = element;
            this.easyWeaponId = 70 + index;
            this.hardClothesId = 74 + index;
            this.hardSkillId = 32 + index;
            this.hardAmuletId = 78 + index;
            this.easyToken = easyToken; this.hardToken = hardToken;
            this.easyXp = easyXp; this.hardXp = hardXp; this.hardGold = hardGold;
        }
    }

    public static final Def[] EXAMS = {
        new Def(0, "Penguji Daun Raka", "Penguji Ujian Chunin", 4, 50, 200, 300, 900, 1500),
        new Def(1, "Komandan Arus Sari", "Penguji Ujian Jounin", 1, 100, 400, 600, 1800, 3000),
        new Def(2, "Bayangan Topeng Nara", "Penguji Ujian Anbu", 2, 200, 800, 1200, 3600, 6000),
        new Def(3, "Penjaga Segel Lima Warna", "Penguji Ujian Kage", 0, 400, 1600, 0, 0, 12000),
    };

    /** Senjata eksklusif misi Easy per tingkat kesulitan misi (0..3). */
    public static final int[] MISSION_EASY_WEAPONS = {97, 98, 99, 100};
    /** Baju eksklusif misi Hard per tingkat kesulitan misi (0..3). */
    public static final int[] MISSION_HARD_CLOTHES = {101, 102, 103, 104};
    /** Jurus eksklusif misi Hard (bos daerah). */
    public static final int[] MISSION_HARD_SKILLS = {36, 37};

    private Exam() {}

    public static Def def(int index) {
        return index >= 0 && index < EXAMS.length ? EXAMS[index] : null;
    }

    /**
     * Ujian boleh dimainkan bila itu ujian berikutnya atau sudah pernah
     * lulus (untuk hadiah mode lain). Tanpa syarat level, tetapi tidak
     * bisa loncat urutan: Jounin terkunci sebelum Chunin lulus, dst.
     */
    public static boolean examUnlocked(Profile p, int index) {
        Def d = def(index);
        if (p == null || d == null) return false;
        return index <= p.rankTier;
    }

    /** Level boss penguji: maks(level rekomendasi, level karakter). */
    public static int bossLevel(Profile p, int index) {
        Def d = def(index);
        if (d == null) return 20;
        int playerLevel = p == null ? d.recommendedLevel : p.level;
        return Math.max(d.recommendedLevel,
                Math.min(Profile.MAX_LEVEL, Math.max(1, playerLevel)));
    }

    /** Indeks ujian berikutnya yang belum lulus, -1 bila sudah Kage. */
    public static int nextExamIndex(Profile p) {
        return p == null || p.rankTier >= 4 ? -1 : p.rankTier;
    }

    public static String difficultyName(int difficulty) {
        return difficulty == HARD ? "Hard (Susah)" : "Easy (Mudah)";
    }

    // ---- Penskalaan musuh ----
    /** Pengali HP musuh: Easy 0,65 / Hard 1,45 (ujian Hard 1,35 agar tetap bisa dikalahkan). */
    public static double hpMul(int difficulty, boolean exam) {
        if (difficulty == EASY) return exam ? 0.60 : 0.65;
        if (difficulty == HARD) return exam ? 1.35 : 1.45;
        return 1.0; // normal (acuan uji)
    }
    public static double atkMul(int difficulty, boolean exam) {
        if (difficulty == EASY) return exam ? 0.60 : 0.65;
        if (difficulty == HARD) return exam ? 1.25 : 1.30;
        return 1.0;
    }
    public static double defMul(int difficulty) {
        if (difficulty == EASY) return 0.70;
        if (difficulty == HARD) return 1.15;
        return 1.0;
    }

    /**
     * Level efektif musuh misi: penyelesaian pertama memakai level misi;
     * mengulang misi yang sudah selesai menskalakan musuh mengikuti level
     * karakter, jadi misi lama tetap menemani sampai Lv.100.
     */
    public static int effectiveMissionLevel(Profile p, GameData.Mission m) {
        if (p == null || m == null) return m == null ? 1 : m.level;
        if (!p.missionDone(m.id)) return m.level;
        return Math.max(m.level, Math.min(Profile.MAX_LEVEL, p.level));
    }

    /** Tingkat hadiah eksklusif misi 0..3 dari level efektif. */
    public static int missionTier(int effectiveLevel) {
        if (effectiveLevel >= 60) return 3;
        if (effectiveLevel >= 35) return 2;
        if (effectiveLevel >= 18) return 1;
        return 0;
    }

    // ---- Hadiah ----
    public static final class Reward {
        public int xp, gold, token;
        public final List<Integer> itemIds = new ArrayList<>();
        public int skillId = -1;
        public boolean promoted;
        public String summary() {
            StringBuilder sb = new StringBuilder();
            if (xp > 0) sb.append("+").append(xp).append(" XP  ");
            if (gold > 0) sb.append("+").append(gold).append(" emas  ");
            if (token > 0) sb.append("+").append(token).append(" token  ");
            for (int id : itemIds) {
                GameData.Item it = GameData.item(id);
                if (it != null) sb.append("★ ").append(it.name).append("  ");
            }
            if (skillId >= 0) {
                GameData.Skill s = GameData.skill(skillId);
                if (s != null) sb.append("★ Jurus ").append(s.name).append("  ");
            }
            return sb.toString().trim();
        }
    }

    /**
     * Terapkan hadiah kemenangan ujian. Pangkat naik hanya bila ini ujian
     * berikutnya; XP hadiah naik bebas tanpa gerbang. Hadiah eksklusif
     * hanya pada penyelesaian pertama per mode.
     */
    public static Reward applyExamReward(Profile p, int index, int difficulty) {
        Def d = def(index);
        Reward r = new Reward();
        if (p == null || d == null) return r;
        boolean first = difficulty == HARD
                ? (p.examHardDone & (1 << index)) == 0
                : (p.examEasyDone & (1 << index)) == 0;
        r.promoted = p.passExam(index);
        if (difficulty == HARD) {
            p.examHardDone |= (1 << index);
            r.token = first ? d.hardToken : d.hardToken / 4;
            r.gold = first ? d.hardGold : d.hardGold / 4;
            r.xp = first ? d.hardXp : d.hardXp / 4;
            if (first) {
                grantItem(p, r, d.hardClothesId);
                grantItem(p, r, d.hardAmuletId);
                if (p.skillLevel(d.hardSkillId) == 0) {
                    p.skills.put(d.hardSkillId, 1);
                    r.skillId = d.hardSkillId;
                }
            }
        } else {
            p.examEasyDone |= (1 << index);
            r.token = first ? d.easyToken : d.easyToken / 4;
            r.gold = 0;
            r.xp = first ? d.easyXp : d.easyXp / 4;
            if (first) grantItem(p, r, d.easyWeaponId);
        }
        p.token += r.token;
        p.gold += r.gold;
        if (r.xp > 0) p.addXp(r.xp);
        return r;
    }

    private static void grantItem(Profile p, Reward r, int itemId) {
        GameData.Item it = GameData.item(itemId);
        if (it != null && (it.consumable() || p.itemCount(itemId) == 0)) {
            p.addItem(itemId, 1);
            r.itemIds.add(itemId);
        }
    }

    /**
     * Terapkan hadiah kemenangan misi biasa sesuai mode. firstMode =
     * pertama kali menyelesaikan misi ini pada mode tersebut.
     */
    public static Reward applyMissionReward(Profile p, GameData.Mission m,
                                            int difficulty, int effectiveLevel,
                                            boolean firstMode, Random rng) {
        Reward r = new Reward();
        if (p == null || m == null) return r;
        if (rng == null) rng = new Random(1);
        int baseXp = 40 + effectiveLevel * 22 + (m.boss ? 120 : 0);
        int baseGold = 50 + effectiveLevel * 16 + (m.boss ? 180 : 0);
        double repeatMul = firstMode ? 1.0 : 0.6;
        int tier = missionTier(effectiveLevel);
        if (difficulty == EASY) {
            r.xp = (int) (baseXp * 0.5 * repeatMul);
            r.gold = 0;
            r.token = Math.max(1, (int) ((3 + effectiveLevel / 5) * repeatMul));
            int weapon = MISSION_EASY_WEAPONS[tier];
            double chance = firstMode ? 0.40 : 0.20;
            if (p.itemCount(weapon) == 0 && rng.nextDouble() < chance)
                grantItem(p, r, weapon);
        } else {
            r.xp = (int) (baseXp * 1.6 * repeatMul);
            r.gold = (int) (baseGold * 1.8 * repeatMul);
            r.token = Math.max(2, (int) ((10 + effectiveLevel / 2) * repeatMul));
            int clothes = MISSION_HARD_CLOTHES[tier];
            double chance = firstMode ? 0.30 : 0.15;
            if (p.itemCount(clothes) == 0 && rng.nextDouble() < chance)
                grantItem(p, r, clothes);
            if (m.boss) {
                // Jurus eksklusif misi Hard dari bos daerah.
                for (int sid : MISSION_HARD_SKILLS) {
                    if (p.skillLevel(sid) == 0
                            && rng.nextDouble() < (firstMode ? 0.50 : 0.20)) {
                        p.skills.put(sid, 1);
                        r.skillId = sid;
                        break;
                    }
                }
            }
            // Ramuan tingkat tinggi sebagai item eksklusif misi Hard lanjut.
            if (tier >= 2 && rng.nextDouble() < 0.35)
                grantItem(p, r, tier >= 3 ? 95 : 96);
        }
        if (difficulty == EASY) p.missionEasyDone |= (1L << m.id);
        else p.missionHardDone |= (1L << m.id);
        p.token += r.token;
        p.gold += r.gold;
        if (r.xp > 0) p.addXp(r.xp);
        return r;
    }

    /** Ringkasan hadiah ujian untuk layar pilihan mode. */
    public static String examRewardText(Profile p, int index, int difficulty) {
        Def d = def(index);
        if (d == null) return "";
        boolean first = p == null || (difficulty == HARD
                ? (p.examHardDone & (1 << index)) == 0
                : (p.examEasyDone & (1 << index)) == 0);
        if (difficulty == EASY) {
            String w = GameData.item(d.easyWeaponId).name;
            return d.easyToken + " token + senjata eksklusif " + w
                    + (d.easyXp > 0 ? " + " + d.easyXp + " XP" : "")
                    + (first ? "" : " (eksklusif sudah didapat; ulang: token/XP saja)");
        }
        return d.hardToken + " token + " + d.hardGold + " emas"
                + (d.hardXp > 0 ? " + " + d.hardXp + " XP" : "")
                + " + baju " + GameData.item(d.hardClothesId).name
                + " + jurus " + GameData.skill(d.hardSkillId).name
                + " + " + GameData.item(d.hardAmuletId).name
                + (first ? "" : " (eksklusif sudah didapat; ulang: token/emas/XP saja)");
    }

    /** Ringkasan hadiah misi biasa untuk layar pilihan mode. */
    public static String missionRewardText(GameData.Mission m, int difficulty, int effectiveLevel) {
        int tier = missionTier(effectiveLevel);
        if (difficulty == EASY)
            return "Token + peluang senjata eksklusif "
                    + GameData.item(MISSION_EASY_WEAPONS[tier]).name + " + XP kecil";
        return "Token jauh lebih banyak + emas + XP besar + peluang baju eksklusif "
                + GameData.item(MISSION_HARD_CLOTHES[tier]).name
                + (m != null && m.boss ? " + peluang jurus eksklusif" : "");
    }
}
