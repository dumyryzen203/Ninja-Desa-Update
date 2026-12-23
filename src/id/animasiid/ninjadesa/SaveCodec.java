package id.animasiid.ninjadesa;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/** Serialisasi save teks dengan checksum. Save rusak/terpotong ditolak dengan aman. */
public final class SaveCodec {
    private SaveCodec() {}
    public static final String HEADER = "NINJADESA-SAVE-1";

    public static String encode(Profile p) {
        StringBuilder b = new StringBuilder();
        b.append(HEADER).append('\n');
        put(b, "name", p.name);
        put(b, "gender", p.gender); put(b, "hair", p.hairColor);
        put(b, "outfit", p.outfitColor); put(b, "headband", p.headbandColor);
        put(b, "element", p.element); put(b, "level", p.level); put(b, "xp", p.xp);
        put(b, "gold", p.gold); put(b, "token", p.token);
        put(b, "hp", p.hp); put(b, "cp", p.cp);
        put(b, "arena", p.arenaPoints); put(b, "pvpW", p.pvpWins); put(b, "pvpL", p.pvpLosses);
        put(b, "missions", p.missionsDone);
        put(b, "pet", p.petId); put(b, "petLevel", p.petLevel); put(b, "petsOwned", p.petsOwned); put(b, "petXp", p.petXp);
        put(b, "forgeW", p.forgeWeapon); put(b, "forgeA", p.forgeArmor);
        put(b, "created", p.createdAt);
        put(b, "clan", p.clanId); put(b, "clanContrib", p.clanContribution);
        put(b, "clanMissions", p.clanMissionWins); put(b, "clanArena", p.clanArenaWins);
        put(b, "clanPets", p.clanPetsCaught); put(b, "clanDonated", p.clanGoldDonated);
        put(b, "clanClaimed", p.clanClaimedTasks);
        put(b, "dev", p.devUsed ? 1 : 0);
        // Acara Terbatas + aturan pangkat v2.2.0 (opsional untuk save lama).
        put(b, "eventForce", p.eventForceOpen ? 1 : 0);
        put(b, "rankRule", 2);
        // Pangkat/ujian/mode (v2.1.0) opsional agar save lama tetap terbaca.
        put(b, "rank", p.rankTier);
        put(b, "examEasy", p.examEasyDone); put(b, "examHard", p.examHardDone);
        put(b, "missionEasy", p.missionEasyDone); put(b, "missionHard", p.missionHardDone);
        StringBuilder eq = new StringBuilder();
        for (int i = 0; i < 6; i++) { if (i > 0) eq.append(','); eq.append(p.equipped[i]); }
        put(b, "equipped", eq.toString());
        put(b, "skills", encodeMap(p.skills));
        put(b, "inventory", encodeMap(p.inventory));
        // Atur Jurus Pertarungan v2.9.0: 8 slot, -1 kosong. Selalu ditulis
        // (termasuk semua kosong) agar pilihan pengguna tidak ditimpa migrasi.
        StringBuilder lo = new StringBuilder();
        for (int i = 0; i < Profile.LOADOUT_SLOTS; i++) {
            if (i > 0) lo.append(',');
            lo.append(p.loadout[i]);
        }
        put(b, "loadout", lo.toString());
        // v2.6.0: poin elemen, tim ninja, misi harian (opsional save lama).
        StringBuilder ep = new StringBuilder();
        for (int i = 0; i < 5; i++) { if (i > 0) ep.append(','); ep.append(p.elemPoints[i]); }
        put(b, "elemPoints", ep.toString());
        put(b, "elemBonus", p.elemBonusPoints);
        put(b, "team", p.teamIds[0] + "," + p.teamIds[1]);
        put(b, "teamOwned", p.teamOwned);
        put(b, "dailyClaim", p.lastDailyClaim);
        // v2.7.0 Profil Emas + elemen tambahan (opsional save lama).
        put(b, "premiumGold", p.premiumGold ? 1 : 0);
        put(b, "extraElements", p.extraElements[0] + "," + p.extraElements[1]);
        put(b, "goldDailyClaim", p.lastGoldDailyClaim);
        put(b, "goldMissionClaim", p.lastGoldMissionClaim);
        // v2.8.0 opsional: save lama tanpa kolom ini memakai bawaan.
        put(b, "backItem", p.backItem);
        put(b, "talentPath", p.talentPath); put(b, "secretPath", p.secretPath);
        put(b, "talentLevels", join(p.talentLevels));
        put(b, "secretLevels", join(p.secretLevels));
        put(b, "talentPoints", p.talentPoints);
        put(b, "tpTrainDate", p.tpTrainingDate); put(b, "tpTrainDone", p.tpTrainingDone);
        put(b, "materials", join(p.materials));
        put(b, "huntDate", p.huntDate); put(b, "huntBadges", p.huntBadgesUsed);
        put(b, "huntDone", p.huntDoneMask);
        put(b, "enchW", p.enchantWeaponElem + "," + p.enchantWeaponLv);
        put(b, "enchA", p.enchantArmorElem + "," + p.enchantArmorLv);
        put(b, "scratchDate", p.scratchDate); put(b, "scratchStreak", p.scratchStreak);
        put(b, "scratchCards", p.scratchCards); put(b, "scratchSerial", p.scratchSerial);
        put(b, "taskDate", p.taskDate); put(b, "taskType", p.taskType);
        put(b, "taskBase", p.taskBase); put(b, "taskClaimed", p.taskClaimed ? 1 : 0);
        put(b, "statBattles", p.statBattles); put(b, "statWins", p.statWins);
        put(b, "statMissions", p.statMissions); put(b, "statArena", p.statArena);
        put(b, "statHunt", p.statHunt); put(b, "statScratch", p.statScratch);
        put(b, "achMask", p.achClaimedMask);
        put(b, "clanRep", p.clanReputation); put(b, "clanStamina", p.clanStamina);
        put(b, "clanStaminaDate", p.clanStaminaDate);
        put(b, "clanSeason", p.clanSeasonStart);
        put(b, "clanFacilities", join(p.clanFacilities));
        put(b, "petLevels", join(p.petLevels));
        put(b, "petXps", join(p.petXps));
        put(b, "petBranches", join(p.petBranches));
        put(b, "leagueWeek", p.leagueWeek); put(b, "leaguePoints", p.leaguePoints);
        put(b, "leagueClaimed", p.leagueClaimedWeek);
        put(b, "pendingSkill", p.pendingSkill); put(b, "pendingUntil", p.pendingUntil);
        // v2.9.0 opsional: rahasia kedua, batas rekrut, toko gaya.
        put(b, "secret2Path", p.secret2Path);
        put(b, "secret2Levels", join(p.secret2Levels));
        put(b, "recruitDate", p.recruitDate);
        put(b, "recruitCount", p.recruitCountToday);
        put(b, "lastRecruit", p.lastRecruitId);
        put(b, "styleOwned", p.styleOwnedMask);
        put(b, "styleEquipped", join(p.styleEquipped));
        String body = b.toString();
        return body + "checksum=" + checksum(body) + "\n";
    }

    private static String join(int[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) { if (i > 0) b.append(','); b.append(a[i]); }
        return b.toString();
    }
    private static void put(StringBuilder b, String k, Object v) {
        b.append(k).append('=').append(v).append('\n');
    }

    private static String encodeMap(Map<Integer, Integer> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : m.entrySet()) {
            if (b.length() > 0) b.append(',');
            b.append(e.getKey()).append(':').append(e.getValue());
        }
        return b.toString();
    }

    public static String checksum(String body) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(body.getBytes(StandardCharsets.UTF_8));
            StringBuilder h = new StringBuilder();
            for (int i = 0; i < 8; i++) h.append(String.format("%02x", d[i] & 0xff));
            return h.toString();
        } catch (Exception e) {
            return "0";
        }
    }

    /** @throws IllegalArgumentException bila format/checksum/nilai tidak sah. */
    public static Profile decode(String text) {
        if (text == null || text.length() > 200_000) throw new IllegalArgumentException("Save kosong/terlalu besar");
        int cut = text.lastIndexOf("checksum=");
        if (cut < 0) throw new IllegalArgumentException("Checksum tidak ada");
        String body = text.substring(0, cut);
        String sum = text.substring(cut + 9).trim().split("\\s")[0];
        if (!checksum(body).equals(sum)) throw new IllegalArgumentException("Checksum tidak cocok");
        String[] lines = body.split("\n");
        if (lines.length < 2 || !HEADER.equals(lines[0].trim()))
            throw new IllegalArgumentException("Kepala save tidak dikenal");
        Map<String, String> kv = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int eq = lines[i].indexOf('=');
            if (eq > 0) kv.put(lines[i].substring(0, eq).trim(), lines[i].substring(eq + 1).trim());
        }
        Profile p = new Profile();
        p.name = Profile.sanitizeName(req(kv, "name"));
        p.gender = range(num(kv, "gender"), 0, 1);
        p.hairColor = num(kv, "hair"); p.outfitColor = num(kv, "outfit"); p.headbandColor = num(kv, "headband");
        p.element = range(num(kv, "element"), 0, 4);
        p.level = range(num(kv, "level"), 1, Profile.MAX_LEVEL);
        p.xp = range(num(kv, "xp"), 0, 1_000_000);
        p.gold = range(num(kv, "gold"), 0, 100_000_000);
        p.token = range(num(kv, "token"), 0, 10_000_000);
        p.hp = num(kv, "hp"); p.cp = num(kv, "cp");
        p.arenaPoints = range(num(kv, "arena"), 0, 1_000_000);
        p.pvpWins = range(num(kv, "pvpW"), 0, 1_000_000);
        p.pvpLosses = range(num(kv, "pvpL"), 0, 1_000_000);
        p.missionsDone = numL(kv, "missions") & ((1L << 40) - 1);
        p.petId = range(num(kv, "pet"), -1, GameData.PETS.length - 1);
        p.petLevel = range(num(kv, "petLevel"), 1, Profile.MAX_LEVEL);
        p.petsOwned = kv.containsKey("petsOwned") ? range(num(kv, "petsOwned"), 0, (1 << GameData.PETS.length) - 1) : (p.petId >= 0 ? (1 << p.petId) : 0);
        p.petXp = kv.containsKey("petXp") ? range(num(kv, "petXp"), 0, 1000000) : 0;
        p.forgeWeapon = kv.containsKey("forgeW") ? range(num(kv, "forgeW"), 0, 30) : 0;
        p.forgeArmor = kv.containsKey("forgeA") ? range(num(kv, "forgeA"), 0, 30) : 0;
        p.createdAt = numL(kv, "created");
        // Kolom klan (v1.1.0) opsional: save 1.0.0/1.0.1 tetap terbaca.
        p.clanId = kv.containsKey("clan") ? range(num(kv, "clan"), -1, Clan.CLANS.length - 1) : -1;
        p.clanContribution = optRange(kv, "clanContrib", 0, 1000000);
        p.clanMissionWins = optRange(kv, "clanMissions", 0, 1000000);
        p.clanArenaWins = optRange(kv, "clanArena", 0, 1000000);
        p.clanPetsCaught = optRange(kv, "clanPets", 0, 100000);
        p.clanGoldDonated = optRange(kv, "clanDonated", 0, 100000000);
        p.clanClaimedTasks = optRange(kv, "clanClaimed", 0, (1 << Clan.TASKS.length) - 1);
        // Penanda cheat developer (v1.3.0) opsional: save lama tetap terbaca.
        p.devUsed = kv.containsKey("dev") && range(num(kv, "dev"), 0, 1) == 1;
        p.eventForceOpen = kv.containsKey("eventForce")
                && range(num(kv, "eventForce"), 0, 1) == 1;
        int rankRule = kv.containsKey("rankRule")
                ? range(num(kv, "rankRule"), 0, 99) : 0;
        int storedRank = kv.containsKey("rank")
                ? range(num(kv, "rank"), 0, 4) : 0;
        // Pangkat sementara; keputusan akhir setelah item/jurus terbaca,
        // karena migrasi save lama memakai bukti hadiah ujian yang dimiliki.
        p.rankTier = storedRank;
        p.examEasyDone = optRange(kv, "examEasy", 0, 15);
        p.examHardDone = optRange(kv, "examHard", 0, 15);
        long missionMask = (1L << 40) - 1;
        p.missionEasyDone = kv.containsKey("missionEasy")
                ? numL(kv, "missionEasy") & missionMask : 0L;
        p.missionHardDone = kv.containsKey("missionHard")
                ? numL(kv, "missionHard") & missionMask : 0L;
        // XP naik bebas sejak v2.2.0; hanya level maksimum yang mengosongkan XP.
        if (p.level >= Profile.MAX_LEVEL) p.xp = 0;
        if (p.clanId < 0) {
            p.clanContribution = 0; p.clanMissionWins = 0; p.clanArenaWins = 0;
            p.clanPetsCaught = 0; p.clanGoldDonated = 0; p.clanClaimedTasks = 0;
        }
        String[] eq = req(kv, "equipped").split(",");
        if (eq.length != 6) throw new IllegalArgumentException("Perlengkapan rusak");
        for (int i = 0; i < 6; i++) {
            int id = parse(eq[i]);
            GameData.Item it = GameData.item(id);
            p.equipped[i] = (it != null && it.slot == i) ? id : -1;
        }
        decodeMap(req(kv, "skills"), p.skills, 0, 65, 1, 10);
        decodeMap(req(kv, "inventory"), p.inventory, 0, 199, 1, 9999);
        // Migrasi pangkat v2.2.0. Save aturan baru (rankRule>=2) dipercaya
        // apa adanya, termasuk hasil cheat lulus ujian berurutan. Save
        // sebelum v2.2.0 tidak lagi memakai grandfathering level dan kolom
        // rank lama tidak dipercaya: pangkat ditentukan berurutan dari
        // bukti lulus sungguhan (penanda selesai Easy/Hard atau hadiah
        // eksklusif ujian yang dimiliki). Tanpa bukti Chunin, karakter
        // Lv.100 pun mulai lagi sebagai Genin; level/item/progres lain utuh.
        if (rankRule >= 2) {
            p.rankTier = storedRank;
        } else {
            p.rankTier = 0;
            for (int i = 0; i < 4; i++) {
                boolean evidence = (p.examEasyDone & (1 << i)) != 0
                        || (p.examHardDone & (1 << i)) != 0
                        || p.itemCount(70 + i) > 0
                        || p.itemCount(74 + i) > 0
                        || p.itemCount(78 + i) > 0
                        || p.skillLevel(32 + i) > 0;
                if (!evidence) break;
                p.rankTier = i + 1;
            }
        }
        p.rankRuleVersion = 2;
        if (p.skills.isEmpty()) p.skills.put(p.element * 4, 1);
        // Loadout v2.3.0/v2.9.0 (8 slot). Save lama tanpa kolom ini:
        // isi otomatis 8 jurus terkuat. Save 6 slot (v2.8.0 ke bawah):
        // 6 pilihan pengguna dipertahankan, slot 7-8 diisi otomatis
        // jurus terkuat berikutnya yang belum terpasang (aman, bisa
        // diganti di Atur Jurus). Save 8 slot dihormati apa adanya.
        if (kv.containsKey("loadout")) {
            String[] parts = kv.get("loadout").split(",", -1);
            for (int i = 0; i < Profile.LOADOUT_SLOTS; i++) {
                int id = i < parts.length ? parse(parts[i]) : -1;
                p.loadout[i] = range(id, -1, 65);
            }
            p.sanitizeLoadout();
            if (parts.length <= 6) {
                java.util.List<Integer> owned = p.ownedBattleSkills();
                owned.sort((x, y) -> {
                    int d = p.skillStrength(y) - p.skillStrength(x);
                    return d != 0 ? d : x - y;
                });
                for (int id : owned) {
                    int slot = p.firstEmptyLoadoutSlot();
                    if (slot < 0) break;
                    if (slot >= 6 && !p.loadoutContains(id))
                        p.loadout[slot] = id;
                }
            }
        } else {
            p.autoFillLoadout();
        }
        // v2.6.0 opsional: save lama tanpa kolom ini mulai dengan poin
        // elemen belum dialokasikan (total sesuai level), tim kosong.
        if (kv.containsKey("elemPoints")) {
            String[] parts = kv.get("elemPoints").split(",", -1);
            for (int i = 0; i < 5 && i < parts.length; i++)
                p.elemPoints[i] = range(parse(parts[i]), 0, Profile.ELEM_POINT_CAP);
        }
        p.elemBonusPoints = optRange(kv, "elemBonus", 0, Team.TRAINING_BONUS_CAP);
        p.sanitizeElemPoints();
        if (kv.containsKey("team")) {
            String[] parts = kv.get("team").split(",", -1);
            for (int i = 0; i < 2 && i < parts.length; i++)
                p.teamIds[i] = range(parse(parts[i]), -1, Team.COMPANIONS.length - 1);
        }
        p.teamOwned = optRange(kv, "teamOwned", 0, (1 << Team.COMPANIONS.length) - 1);
        p.sanitizeTeam();
        p.lastDailyClaim = optRange(kv, "dailyClaim", 0, 99999999);
        p.premiumGold = kv.containsKey("premiumGold")
                && range(num(kv, "premiumGold"), 0, 1) == 1;
        if (kv.containsKey("extraElements")) {
            String[] parts = kv.get("extraElements").split(",", -1);
            for (int i = 0; i < 2 && i < parts.length; i++)
                p.extraElements[i] = range(parse(parts[i]), -1, 4);
        }
        p.sanitizeExtraElements();
        p.lastGoldDailyClaim = optRange(kv, "goldDailyClaim", 0, 99999999);
        p.lastGoldMissionClaim = optRange(kv, "goldMissionClaim", 0, 99999999);
        // v2.8.0 opsional; nilai rusak ditolak seperti kolom lain,
        // kecuali daftar yang dirapikan (sanitize) agar save editan
        // tidak menjatuhkan karakter.
        if (kv.containsKey("backItem")) {
            int id = range(num(kv, "backItem"), -1, 199);
            GameData.Item it = GameData.item(id);
            p.backItem = it != null && it.slot == 6 ? id : -1;
        }
        p.talentPath = kv.containsKey("talentPath")
                ? range(num(kv, "talentPath"), -1, Saga.TALENTS.length - 1) : -1;
        p.secretPath = kv.containsKey("secretPath")
                ? range(num(kv, "secretPath"), -1, Saga.SECRETS.length - 1) : -1;
        readArray(kv, "talentLevels", p.talentLevels, 0, 10);
        readArray(kv, "secretLevels", p.secretLevels, 0, 10);
        if (p.talentPath < 0) java.util.Arrays.fill(p.talentLevels, 0);
        if (p.secretPath < 0) java.util.Arrays.fill(p.secretLevels, 0);
        p.talentPoints = optRange(kv, "talentPoints", 0, 1000000);
        p.tpTrainingDate = optRange(kv, "tpTrainDate", 0, 99999999);
        p.tpTrainingDone = optRange(kv, "tpTrainDone", 0, 99);
        readArray(kv, "materials", p.materials, 0, 100000);
        p.huntDate = optRange(kv, "huntDate", 0, 99999999);
        p.huntBadgesUsed = optRange(kv, "huntBadges", 0, 99);
        p.huntDoneMask = optRange(kv, "huntDone", 0, 255);
        readPair(kv, "enchW", p, true);
        readPair(kv, "enchA", p, false);
        p.scratchDate = optRange(kv, "scratchDate", 0, 99999999);
        p.scratchStreak = optRange(kv, "scratchStreak", 0, 6);
        p.scratchCards = optRange(kv, "scratchCards", 0, 99);
        p.scratchSerial = optRange(kv, "scratchSerial", 0, 1000000);
        p.taskDate = optRange(kv, "taskDate", 0, 99999999);
        p.taskType = optRange(kv, "taskType", 0, Saga.TASK_NAMES.length - 1);
        p.taskBase = optRange(kv, "taskBase", 0, 1000000);
        p.taskClaimed = kv.containsKey("taskClaimed")
                && range(num(kv, "taskClaimed"), 0, 1) == 1;
        p.statBattles = optRange(kv, "statBattles", 0, 1000000);
        p.statWins = optRange(kv, "statWins", 0, 1000000);
        p.statMissions = optRange(kv, "statMissions", 0, 1000000);
        p.statArena = optRange(kv, "statArena", 0, 1000000);
        p.statHunt = optRange(kv, "statHunt", 0, 1000000);
        p.statScratch = optRange(kv, "statScratch", 0, 1000000);
        p.achClaimedMask = optRange(kv, "achMask", 0, Integer.MAX_VALUE);
        p.clanReputation = optRange(kv, "clanRep", 0, 1000000);
        p.clanStamina = kv.containsKey("clanStamina")
                ? range(num(kv, "clanStamina"), 0, 500) : 100;
        p.clanStaminaDate = optRange(kv, "clanStaminaDate", 0, 99999999);
        p.clanSeasonStart = optRange(kv, "clanSeason", 0, 99999999);
        readArray(kv, "clanFacilities", p.clanFacilities, 0, Saga.FACILITY_MAX);
        if (kv.containsKey("petLevels")) {
            readArray(kv, "petLevels", p.petLevels, 1, Profile.MAX_LEVEL);
            readArray(kv, "petXps", p.petXps, 0, 1000000);
            readArray(kv, "petBranches", p.petBranches, -1, 2);
            if (p.petId >= 0) {
                p.petLevel = p.petLevels[p.petId];
                p.petXp = p.petXps[p.petId];
            }
        } else if (p.petId >= 0) {
            // Migrasi: level hewan pendamping lama menjadi level per hewan.
            p.petLevels[p.petId] = p.petLevel;
            p.petXps[p.petId] = p.petXp;
        }
        p.leagueWeek = optRange(kv, "leagueWeek", 0, 100000);
        p.leaguePoints = optRange(kv, "leaguePoints", 0, 1000000);
        p.leagueClaimedWeek = kv.containsKey("leagueClaimed")
                ? range(num(kv, "leagueClaimed"), -1, 100000) : -1;
        p.pendingSkill = kv.containsKey("pendingSkill")
                ? range(num(kv, "pendingSkill"), -1, 65) : -1;
        p.pendingUntil = kv.containsKey("pendingUntil")
                ? numL(kv, "pendingUntil") : 0;
        if (p.pendingSkill >= 0 && GameData.skill(p.pendingSkill) == null) {
            p.pendingSkill = -1; p.pendingUntil = 0;
        }
        // v2.9.0 opsional; save lama memakai nilai bawaan.
        p.secret2Path = kv.containsKey("secret2Path")
                ? range(num(kv, "secret2Path"), -1, Saga.SECRETS.length - 1) : -1;
        readArray(kv, "secret2Levels", p.secret2Levels, 0, 10);
        if (p.secret2Path < 0 || p.secret2Path == p.secretPath) {
            p.secret2Path = -1;
            java.util.Arrays.fill(p.secret2Levels, 0);
        }
        p.recruitDate = optRange(kv, "recruitDate", 0, 99999999);
        p.recruitCountToday = optRange(kv, "recruitCount", 0, 99);
        p.lastRecruitId = kv.containsKey("lastRecruit")
                ? range(num(kv, "lastRecruit"), -1, Team.COMPANIONS.length - 1) : -1;
        p.styleOwnedMask = optRange(kv, "styleOwned", 0,
                (1 << V29.STYLES.length) - 1);
        readArray(kv, "styleEquipped", p.styleEquipped, -1, V29.STYLES.length - 1);
        V29.sanitizeStyles(p);
        p.clampVitals();
        if (p.hp <= 0) p.hp = 1;
        return p;
    }

    private static void readArray(Map<String, String> kv, String k, int[] out,
                                  int lo, int hi) {
        if (!kv.containsKey(k)) return;
        String[] parts = kv.get(k).split(",", -1);
        for (int i = 0; i < out.length && i < parts.length; i++)
            out[i] = range(parse(parts[i]), lo, hi);
    }
    private static void readPair(Map<String, String> kv, String k, Profile p,
                                 boolean weapon) {
        if (!kv.containsKey(k)) return;
        String[] parts = kv.get(k).split(",", -1);
        if (parts.length != 2) throw new IllegalArgumentException("Enchant rusak");
        int elem = range(parse(parts[0]), -1, 4);
        int lv = range(parse(parts[1]), 0, Saga.ENCHANT_MAX);
        if (weapon) { p.enchantWeaponElem = elem; p.enchantWeaponLv = lv; }
        else { p.enchantArmorElem = elem; p.enchantArmorLv = lv; }
    }
    private static String req(Map<String, String> kv, String k) {
        String v = kv.get(k);
        if (v == null) throw new IllegalArgumentException("Kolom hilang: " + k);
        return v;
    }
    private static int parse(String s) {
        try { return Integer.parseInt(s.trim()); }
        catch (Exception e) { throw new IllegalArgumentException("Angka rusak: " + s); }
    }
    private static int num(Map<String, String> kv, String k) { return parse(req(kv, k)); }
    private static long numL(Map<String, String> kv, String k) {
        try { return Long.parseLong(req(kv, k).trim()); }
        catch (Exception e) { throw new IllegalArgumentException("Angka rusak: " + k); }
    }
    private static int optRange(Map<String, String> kv, String k, int lo, int hi) {
        return kv.containsKey(k) ? range(num(kv, k), lo, hi) : 0;
    }
    private static int range(int v, int lo, int hi) {
        if (v < lo || v > hi) throw new IllegalArgumentException("Nilai di luar batas: " + v);
        return v;
    }
    private static void decodeMap(String s, Map<Integer, Integer> out, int kLo, int kHi, int vLo, int vHi) {
        if (s.isEmpty()) return;
        for (String part : s.split(",")) {
            String[] kv = part.split(":");
            if (kv.length != 2) throw new IllegalArgumentException("Peta rusak");
            int k = range(parse(kv[0]), kLo, kHi);
            int v = range(parse(kv[1]), vLo, vHi);
            out.put(k, v);
        }
    }

    /** Gabungan cadangan semua slot + pengaturan. */
    public static String encodeBackup(Profile[] slots, String settingsLine) {
        StringBuilder b = new StringBuilder("NINJADESA-BACKUP-1\n");
        b.append("settings=").append(settingsLine == null ? "" : settingsLine.replace('\n', ' ')).append('\n');
        for (int i = 0; i < slots.length; i++) {
            b.append("SLOT ").append(i).append('\n');
            if (slots[i] != null) b.append(encode(slots[i]));
            b.append("ENDSLOT\n");
        }
        return b.toString();
    }

    public static Profile[] decodeBackup(String text, String[] settingsOut) {
        if (text == null || text.length() > 1_000_000 || !text.startsWith("NINJADESA-BACKUP-1"))
            throw new IllegalArgumentException("Berkas cadangan tidak dikenal");
        Profile[] out = new Profile[Premium.GOLD_SLOTS];
        for (String line : text.split("\n")) {
            if (line.startsWith("settings=") && settingsOut != null && settingsOut.length > 0)
                settingsOut[0] = line.substring(9);
        }
        for (int i = 0; i < Premium.GOLD_SLOTS; i++) {
            String start = "SLOT " + i + "\n";
            int a = text.indexOf(start);
            if (a < 0) continue;
            int b = text.indexOf("ENDSLOT", a);
            if (b < 0) throw new IllegalArgumentException("Cadangan terpotong");
            String chunk = text.substring(a + start.length(), b).trim();
            if (!chunk.isEmpty()) out[i] = decode(chunk + "\n");
        }
        return out;
    }
}
