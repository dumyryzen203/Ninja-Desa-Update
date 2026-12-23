package id.animasiid.ninjadesa;

/**
 * Menu developer / cheat untuk tes (v1.3.0). Murni Java tanpa Android
 * agar bisa diuji di desktop.
 *
 * Cheat hanya mengubah data lokal karakter yang sedang aktif. Protokol
 * PvP WiFi tidak diubah dan tidak ada buff cheat khusus pertarungan:
 * yang berubah adalah data karakter itu sendiri (emas, level, jurus,
 * dan sebagainya), persis untuk keperluan tes developer.
 *
 * Semua nilai dibatasi cap yang sama dengan batas save di SaveCodec,
 * jadi hasil cheat selalu bisa disimpan dan dimuat lagi.
 */
public final class DevCheat {
    private DevCheat() {}

    // Cap aman, selaras dengan batas decode di SaveCodec.
    public static final int GOLD_MAX = 100_000_000;
    public static final int TOKEN_MAX = 10_000_000;
    public static final int ITEM_MAX = 9_999;
    public static final int LEVEL_MAX = Profile.MAX_LEVEL;
    public static final int PET_LEVEL_MAX = Profile.MAX_LEVEL;
    public static final int SKILL_MAX = 5;
    public static final int CLAN_CONTRIB_MAX = 1_000_000;
    public static final int ARENA_MAX = 1_000_000;
    public static final int FORGE_MAX = 30;

    // ID cheat yang dipakai tombol UI (cheat:<id>).
    public static final int GOLD_10K = 1, GOLD_100K = 2, GOLD_1M = 3;
    public static final int TOKEN_1K = 4, TOKEN_10K = 5;
    public static final int XP_1000 = 6, LEVEL_UP = 7, LEVEL_MAX_CHEAT = 8;
    public static final int RESTORE = 9, POTIONS = 10, ALL_SKILLS = 11;
    public static final int PETS_MAX = 12, CLAN_CONTRIB = 13;
    public static final int ALL_MISSIONS = 14, FORGE_MAX_CHEAT = 15;
    public static final int BEST_GEAR = 16, ARENA_1000 = 17;
    public static final int PASS_EXAM = 18, RANK_KAGE = 19;
    public static final int EVENT_OPEN = 20;
    public static final int PREMIUM_GOLD = 21;
    public static final int TALENT_POINTS = 22, MATERIALS = 23;
    public static final int SCRATCH_CARDS = 24, DAILY_RESET = 25;
    public static final int RECRUIT_RESET = 26, STYLES_ALL = 27;

    /** Format angka Indonesia: 100000 -> "100.000". */
    public static String fmt(long v) {
        String s = Long.toString(Math.abs(v));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append('.');
            b.append(s.charAt(i));
        }
        return (v < 0 ? "-" : "") + b;
    }

    private static int cappedAdd(int cur, int amount, int max) {
        long v = (long) Math.max(0, cur) + Math.max(0, amount);
        return (int) Math.min(max, v);
    }

    public static int addGold(Profile p, int amount) {
        p.gold = cappedAdd(p.gold, amount, GOLD_MAX);
        return p.gold;
    }

    public static int addToken(Profile p, int amount) {
        p.token = cappedAdd(p.token, amount, TOKEN_MAX);
        return p.token;
    }

    /** Tambah XP lewat jalur level-up normal; kembalikan level yang naik. */
    public static int addXp(Profile p, int amount) {
        return p.addXp(Math.max(0, amount));
    }

    /** Naik tepat 1 level. false bila sudah Lv.100. Pangkat tidak berubah. */
    public static boolean levelUpOne(Profile p) {
        if (p.level >= LEVEL_MAX) return false;
        int before = p.level;
        p.addXp(p.xpForNext() - p.xp);
        return p.level > before;
    }

    /** Level maksimum 100 bebas, tanpa gerbang ujian pangkat. */
    public static void levelMax(Profile p) {
        p.level = LEVEL_MAX;
        p.xp = 0;
        p.hp = p.maxHp();
        p.cp = p.maxCp();
    }

    /**
     * Cheat khusus tes: lulus ujian berikutnya tanpa bertarung dan tanpa
     * hadiah eksklusif, berurutan satu per satu dan tanpa syarat level.
     * false bila sudah Kage.
     */
    public static boolean passNextExam(Profile p) {
        if (p.rankTier >= 4) return false;
        boolean ok = p.passExam(p.rankTier);
        if (ok) { p.hp = p.maxHp(); p.cp = p.maxCp(); }
        return ok;
    }

    /**
     * Cheat khusus tes: pangkat Kage Lv.100. Semua ujian dianggap lulus
     * berurutan (Chunin, Jounin, Anbu, Kage) tanpa hadiah eksklusif;
     * penanda hadiah mode tidak diubah.
     */
    public static void rankKage(Profile p) {
        while (p.rankTier < 4) p.passExam(p.rankTier);
        p.level = LEVEL_MAX;
        p.xp = 0;
        p.hp = p.maxHp();
        p.cp = p.maxCp();
    }

    /** Paksa Acara Terbatas buka/tutup untuk tes; tersimpan di save. */
    public static boolean toggleEventForceOpen(Profile p) {
        p.eventForceOpen = !p.eventForceOpen;
        return p.eventForceOpen;
    }

    public static void restore(Profile p) {
        p.hp = p.maxHp();
        p.cp = p.maxCp();
    }

    /** +10 tiap ramuan, dibatasi kapasitas profil Perak/Emas (v2.7.0). */
    public static void addPotions(Profile p, int each) {
        for (int id : new int[]{0, 1, 2, 3, 95, 96}) p.addItem(id, each);
    }

    /** Cheat tes: nyala/matikan Profil Emas Desa tanpa token. */
    public static boolean togglePremiumGold(Profile p) {
        p.premiumGold = !p.premiumGold;
        return p.premiumGold;
    }

    /**
     * Buka semua jurus elemen karakter sendiri + jurus umum (20..31) +
     * jurus eksklusif ujian/misi pada level maksimum. Jurus elemen lain
     * dan jurus event mematikan TIDAK dibuka: jurus event tetap harus
     * dibeli memakai token di Acara Terbatas.
     */
    public static int unlockAllSkills(Profile p) {
        int n = 0;
        for (int i = 0; i < 4; i++) {
            p.skills.put(p.element * 4 + i, SKILL_MAX);
            n++;
        }
        for (int id = 20; id < 32; id++) {
            p.skills.put(id, SKILL_MAX);
            n++;
        }
        // Developer juga boleh menguji jurus eksklusif hadiah ujian/misi,
        // tetapi jurus event tidak pernah dibuka gratis oleh cheat ini.
        for (GameData.Skill s : GameData.SKILLS) {
            if (s.exclusive && !s.event) { p.skills.put(s.id, SKILL_MAX); n++; }
        }
        return n;
    }

    /** Semua hewan terbuka; pendamping (atau hewan pertama) level maksimum. */
    public static void petsMax(Profile p) {
        p.petsOwned = (1 << GameData.PETS.length) - 1;
        if (p.petId < 0) p.petId = 0;
        p.petLevel = PET_LEVEL_MAX;
        p.petXp = 0;
        for (int i = 0; i < GameData.PETS.length; i++) { p.petLevels[i] = PET_LEVEL_MAX; p.petXps[i] = 0; }
        p.clampVitals();
    }

    /** +500 kontribusi klan. false bila karakter belum bergabung klan. */
    public static boolean addClanContribution(Profile p, int amount) {
        if (p.clanId < 0) return false;
        p.clanContribution = cappedAdd(p.clanContribution, amount, CLAN_CONTRIB_MAX);
        return true;
    }

    /**
     * Tandai semua 40 misi selesai. TIDAK melewati ujian pangkat dan tidak
     * memberi hadiah eksklusif: pangkat tetap harus diraih lewat ujian
     * berurutan (atau cheat Lulus Ujian Berikutnya).
     */
    public static void completeAllMissions(Profile p) {
        p.missionsDone = (1L << 40) - 1;
    }

    public static void forgeMax(Profile p) {
        p.forgeWeapon = FORGE_MAX;
        p.forgeArmor = FORGE_MAX;
    }

    /** Beri perlengkapan terbaik tiap slot (skor tertinggi) dan pakai. */
    public static void bestGear(Profile p) {
        for (int slot = 0; slot < 6; slot++) {
            int bestId = -1, bestScore = -1;
            for (GameData.Item it : GameData.ITEMS) {
                if (it.slot != slot) continue;
                int score = it.atk * 3 + it.def * 3 + it.hp / 10;
                if (score > bestScore) { bestScore = score; bestId = it.id; }
            }
            if (bestId < 0) continue;
            if (p.itemCount(bestId) < 1) p.inventory.put(bestId, 1);
            p.equipped[slot] = bestId;
        }
        // Item punggung terbaik v2.8.0.
        int bestBack = -1, bestBackScore = -1;
        for (GameData.Item it : GameData.ITEMS) {
            if (it.slot != 6) continue;
            int score = it.atk * 3 + it.def * 3 + it.hp / 10;
            if (score > bestBackScore) { bestBackScore = score; bestBack = it.id; }
        }
        if (bestBack >= 0) {
            if (p.itemCount(bestBack) < 1) p.inventory.put(bestBack, 1);
            p.backItem = bestBack;
        }
        p.clampVitals();
    }

    public static int addArenaPoints(Profile p, int amount) {
        p.arenaPoints = cappedAdd(p.arenaPoints, amount, ARENA_MAX);
        return p.arenaPoints;
    }

    /**
     * Terapkan satu cheat ke karakter aktif dan kembalikan pesan hasil
     * berisi nilai baru untuk ditampilkan ke developer. Karakter ditandai
     * devUsed hanya bila cheat benar-benar diterapkan.
     */
    public static String apply(Profile p, int cheatId) {
        if (p == null) return "Tidak ada karakter aktif.";
        String msg;
        switch (cheatId) {
            case GOLD_10K:
                msg = "Emas +" + fmt(10_000) + ". Sekarang " + fmt(addGold(p, 10_000)) + " emas.";
                break;
            case GOLD_100K:
                msg = "Emas +" + fmt(100_000) + ". Sekarang " + fmt(addGold(p, 100_000)) + " emas.";
                break;
            case GOLD_1M:
                msg = "Emas +" + fmt(1_000_000) + ". Sekarang " + fmt(addGold(p, 1_000_000)) + " emas.";
                break;
            case TOKEN_1K:
                msg = "Token +" + fmt(1_000) + ". Sekarang " + fmt(addToken(p, 1_000)) + " token.";
                break;
            case TOKEN_10K:
                msg = "Token +" + fmt(10_000) + ". Sekarang " + fmt(addToken(p, 10_000)) + " token.";
                break;
            case XP_1000: {
                int ups = addXp(p, 1_000);
                msg = "XP +" + fmt(1_000) + (ups > 0 ? ", naik " + ups + " level" : "")
                        + ". Sekarang Lv." + p.level + " " + p.rankName()
                        + " (XP " + fmt(p.xp) + ").";
                break;
            }
            case LEVEL_UP:
                if (!levelUpOne(p)) return "Sudah level maksimum (" + LEVEL_MAX + ").";
                msg = "Naik 1 level. Sekarang Lv." + p.level + " " + p.rankName()
                        + " (pangkat tidak berubah).";
                break;
            case LEVEL_MAX_CHEAT:
                levelMax(p);
                msg = "Level maksimum bebas. Sekarang Lv." + p.level
                        + " pangkat " + p.rankName()
                        + ", HP " + fmt(p.hp) + ", CP " + fmt(p.cp) + ". "
                        + p.nextRankMessage() + ".";
                break;
            case PASS_EXAM:
                if (!passNextExam(p)) return "Sudah pangkat Kage, tidak ada ujian berikutnya.";
                msg = "Lulus ujian (cheat tes, tanpa hadiah eksklusif). Sekarang pangkat "
                        + p.rankName() + " Lv." + p.level + ".";
                break;
            case RANK_KAGE:
                rankKage(p);
                msg = "Pangkat Kage Lv." + p.level
                        + " (cheat tes: semua ujian dianggap lulus berurutan, "
                        + "tanpa hadiah eksklusif).";
                break;
            case RESTORE:
                restore(p);
                msg = "HP & CP penuh. HP " + fmt(p.hp) + "/" + fmt(p.maxHp())
                        + ", CP " + fmt(p.cp) + "/" + fmt(p.maxCp()) + ".";
                break;
            case POTIONS:
                addPotions(p, 10);
                msg = "Ramuan +10 tiap jenis. Ramuan HP Kecil x" + p.itemCount(0)
                        + ", HP Besar x" + p.itemCount(1)
                        + ", Pil Chakra x" + p.itemCount(2)
                        + ", Bekal Desa x" + p.itemCount(3) + ".";
                break;
            case ALL_SKILLS: {
                int n = unlockAllSkills(p);
                msg = "Semua jurus biasa/eksklusif dibuka: " + n + " jurus level "
                        + SKILL_MAX + ". Jurus event tetap harus dibeli memakai token.";
                break;
            }
            case PETS_MAX:
                petsMax(p);
                msg = "Semua hewan terbuka. Pendamping " + GameData.PETS[p.petId].name
                        + " Lv." + p.petLevel + ".";
                break;
            case CLAN_CONTRIB:
                if (!addClanContribution(p, 500))
                    return "Belum bergabung klan. Gabung dulu di Markas > Klan.";
                msg = "Kontribusi klan +500. Sekarang " + fmt(p.clanContribution) + " poin.";
                break;
            case ALL_MISSIONS:
                completeAllMissions(p);
                msg = "Semua misi selesai: " + p.missionsCompletedCount() + "/40. Pangkat tetap "
                        + p.rankTitle() + " (ujian tidak dilewati cheat ini).";
                break;
            case FORGE_MAX_CHEAT:
                forgeMax(p);
                msg = "Pandai besi maksimum: senjata +" + p.forgeWeapon
                        + ", pelindung +" + p.forgeArmor + ".";
                break;
            case BEST_GEAR:
                bestGear(p);
                msg = "Perlengkapan terbaik dipakai. Serang " + p.attack()
                        + ", Tahan " + p.defense() + ", HP maks " + fmt(p.maxHp()) + ".";
                break;
            case EVENT_OPEN: {
                boolean forced = toggleEventForceOpen(p);
                msg = forced
                        ? "Acara Terbatas dipaksa BUKA untuk tes (tersimpan). "
                                + "Beli jurus event memakai token di menu Acara Terbatas."
                        : "Paksa buka Acara Terbatas dimatikan. Jadwal normal berlaku lagi.";
                break;
            }
            case PREMIUM_GOLD: {
                boolean gold = togglePremiumGold(p);
                msg = gold
                        ? "Profil Emas Desa AKTIF (cheat tes): 6 slot, ramuan 80, "
                                + "reset/ganti nama/gaya gratis, bonus harian, 3 elemen."
                        : "Profil Emas Desa dimatikan (cheat tes), kembali Profil Perak. "
                                + "Karakter slot 4-6 tidak dihapus.";
                break;
            }
            case ARENA_1000:
                msg = "Poin arena +" + fmt(1_000) + ". Sekarang " + fmt(addArenaPoints(p, 1_000))
                        + " poin (" + GameData.arenaRank(p.arenaPoints) + ").";
                break;
            case TALENT_POINTS:
                p.talentPoints = cappedAdd(p.talentPoints, 1000, 1000000);
                msg = "Poin Talenta +1.000. Sekarang " + fmt(p.talentPoints) + ".";
                break;
            case MATERIALS:
                for (int i = 0; i < 5; i++) p.materials[i] += 30;
                msg = "Semua material +30 untuk tes enchant/jurus terlarang.";
                break;
            case SCRATCH_CARDS:
                p.scratchCards = Math.min(12, p.scratchCards + 6);
                msg = "Kartu Gosok +6. Sekarang " + p.scratchCards + " kartu.";
                break;
            case DAILY_RESET:
                p.huntBadgesUsed = 0; p.huntDoneMask = 0;
                p.tpTrainingDone = 0; p.taskClaimed = false;
                p.clanStamina = Saga.clanStaminaCap(p);
                p.recruitCountToday = 0; p.lastRecruitId = -1;
                msg = "Batas harian direset: lencana berburu, latihan TP, tugas, "
                        + "stamina klan, rekrut rekan.";
                break;
            case RECRUIT_RESET:
                p.recruitCountToday = 0; p.lastRecruitId = -1;
                msg = "Batas rekrut/ganti rekan harian direset. "
                        + "Profil Perak bisa rekrut/ganti 1x lagi hari ini.";
                break;
            case STYLES_ALL:
                p.styleOwnedMask = (1 << V29.STYLES.length) - 1;
                msg = "Semua gaya Toko Gaya terbuka untuk tes.";
                break;
            default:
                return "Cheat tidak dikenal.";
        }
        p.devUsed = true;
        return msg;
    }
}
