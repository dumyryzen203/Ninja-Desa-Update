package id.animasiid.ninjadesa;

import java.util.HashMap;
import java.util.Map;

/** Profil karakter pemain. Tanpa dependensi Android agar bisa diuji di desktop. */
public final class Profile {
    public static final int MAX_LEVEL = 100;
    /** Pangkat: 0 Genin, 1 Chunin, 2 Jounin, 3 Anbu, 4 Kage. */
    public static final String[] RANKS = {"Genin", "Chunin", "Jounin", "Anbu", "Kage"};
    /**
     * Level rekomendasi ujian per pangkat saat ini (indeks = rankTier).
     * Sejak v2.2.0 ini hanya panduan kesulitan, BUKAN syarat level dan
     * BUKAN gerbang XP: pangkat murni dari ujian yang benar-benar lulus.
     */
    public static final int[] EXAM_RECOMMENDED = {20, 40, 80, 100, 100};
    /** Nama lama dipertahankan untuk kompatibilitas kode; artinya rekomendasi. */
    public static final int[] EXAM_GATE = EXAM_RECOMMENDED;

    public String name = "Ninja";
    public int gender = 0; // 0 laki-laki, 1 perempuan
    public int hairColor = 0xFF263238, outfitColor = 0xFF1565C0, headbandColor = 0xFFC62828;
    public int element = 0;
    public int level = 1, xp = 0;
    public int gold = 300, token = 10;
    public int hp = -1, cp = -1; // -1 = penuh
    public int arenaPoints = 0, pvpWins = 0, pvpLosses = 0;
    public long missionsDone = 0L; // bitmask 40 misi
    /** Pangkat saat ini 0..4 (Genin..Kage). */
    public int rankTier = 0;
    /** Bit ujian selesai mode Easy/Hard (bit 0 Chunin .. 3 Kage). */
    public int examEasyDone = 0, examHardDone = 0;
    /** Bit misi selesai mode Easy/Hard (40 misi). */
    public long missionEasyDone = 0L, missionHardDone = 0L;
    public final Map<Integer, Integer> skills = new HashMap<>();    // skillId -> level jurus
    public final Map<Integer, Integer> inventory = new HashMap<>(); // itemId -> jumlah
    public final int[] equipped = new int[6];                        // itemId per slot, -1 kosong
    public int petId = -1, petLevel = 1;
    public int petsOwned = 0; // bitmask hewan yang pernah ditangkap
    public int petXp = 0;
    public int forgeWeapon = 0, forgeArmor = 0; // peningkatan Pandai Besi 0..20
    public long createdAt = System.currentTimeMillis();
    // Klan offline (v1.1.0); save lama tanpa kolom ini memakai nilai bawaan.
    public int clanId = -1, clanContribution = 0;
    public int clanMissionWins = 0, clanArenaWins = 0, clanPetsCaught = 0;
    public int clanGoldDonated = 0, clanClaimedTasks = 0;
    // Penanda karakter pernah memakai menu developer/cheat (v1.3.0).
    // Hanya ditampilkan di menu developer, tidak dikirim ke lawan PvP.
    public boolean devUsed = false;
    /** Cheat developer: paksa Acara Terbatas buka untuk tes (tersimpan). */
    public boolean eventForceOpen = false;
    /**
     * Versi aturan pangkat pada save. 2 = aturan v2.2.0 (pangkat hanya
     * dari ujian lulus berurutan, XP bebas). Save lama tanpa penanda ini
     * dimigrasi dari bukti lulus sungguhan di SaveCodec.
     */
    public int rankRuleVersion = 2;
    /**
     * Atur Jurus Pertarungan (v2.3.0, diperluas v2.9.0 jadi 8 slot):
     * jurus yang dibawa bertarung, tersimpan per karakter. -1 = kosong.
     * Serangan senjata dasar, hewan, dan ramuan adalah tombol tetap dan
     * tidak memakan slot. Save lama 6 slot: slot 7-8 diisi otomatis
     * jurus terkuat berikutnya oleh SaveCodec (aman, bisa diganti).
     */
    public static final int LOADOUT_SLOTS = 8;
    public final int[] loadout = new int[LOADOUT_SLOTS];
    /**
     * Poin Elemen v2.6.0: dialokasikan ke Angin/Api/Petir/Air/Tanah
     * (urutan tampilan profil; indeks simpan mengikuti GameData.ELEMENTS
     * 0 Api,1 Air,2 Petir,3 Tanah,4 Angin). Total poin = 2 per level di
     * atas 1 + bonus Latihan Poin; save lama otomatis punya poin sesuai
     * levelnya karena total dihitung dari level, bukan disimpan.
     */
    public final int[] elemPoints = new int[5];
    public int elemBonusPoints = 0;
    public static final int ELEM_POINT_CAP = 50;
    public static final int ELEM_RESET_COST = 300;
    /** Tim Ninja v2.6.0: 2 slot rekan AI desa, -1 kosong. */
    public final int[] teamIds = {-1, -1};
    public int teamOwned = 0; // bitmask rekan yang sudah direkrut
    /** Tanggal klaim Misi Harian terakhir (yyyyMMdd), 0 = belum. */
    public int lastDailyClaim = 0;
    /**
     * Profil Emas Desa v2.7.0: permanen per data permainan lokal.
     * Bendera ini disalin ke semua slot + SharedPreferences oleh
     * MainActivity agar layar slot tahu sebelum karakter dipilih;
     * save lama tanpa kolom ini = Profil Perak (gratis).
     */
    public boolean premiumGold = false;
    /** Elemen tambahan pilihan karakter (maks 2; Perak memakai 1). */
    public final int[] extraElements = {-1, -1};
    /** Tanggal klaim bonus harian Emas / Misi Emas Harian (yyyyMMdd). */
    public int lastGoldDailyClaim = 0;
    public int lastGoldMissionClaim = 0;
    // ---- v2.8.0 (semua opsional di save; save lama = nilai bawaan) ----
    public int backItem = -1;                 // item punggung slot 6
    public int talentPath = -1, secretPath = -1;
    public final int[] talentLevels = new int[6];
    public final int[] secretLevels = new int[3];
    public int talentPoints = 0;
    public int tpTrainingDate = 0, tpTrainingDone = 0;
    public final int[] materials = new int[5];
    public int huntDate = 0, huntBadgesUsed = 0, huntDoneMask = 0;
    public int enchantWeaponElem = -1, enchantWeaponLv = 0;
    public int enchantArmorElem = -1, enchantArmorLv = 0;
    public int scratchDate = 0, scratchStreak = 0, scratchCards = 0, scratchSerial = 0;
    public int taskDate = 0, taskType = 0, taskBase = 0;
    public boolean taskClaimed = false;
    public int statBattles = 0, statWins = 0, statMissions = 0, statArena = 0;
    public int statHunt = 0, statScratch = 0;
    public int achClaimedMask = 0;
    public int clanReputation = 0, clanStamina = 100, clanStaminaDate = 0;
    public int clanSeasonStart = 0;
    public final int[] clanFacilities = new int[4];
    public final int[] petLevels = {1, 1, 1, 1, 1, 1, 1};
    public final int[] petXps = new int[7];
    public final int[] petBranches = {-1, -1, -1, -1, -1, -1, -1};
    public int leagueWeek = 0, leaguePoints = 0, leagueClaimedWeek = -1;
    public int pendingSkill = -1;
    public long pendingUntil = 0;
    // ---- v2.9.0 (semua opsional di save; save lama = nilai bawaan) ----
    /** Talenta Rahasia kedua (Lv.70, jalur berbeda dari rahasia pertama). */
    public int secret2Path = -1;
    public final int[] secret2Levels = new int[3];
    /** Batas rekrut/ganti rekan harian Profil Perak (tanggal perangkat). */
    public int recruitDate = 0, recruitCountToday = 0, lastRecruitId = -1;
    /** Toko Gaya: bitmask gaya dimiliki + gaya terpasang per jenis. */
    public int styleOwnedMask = 0;
    public final int[] styleEquipped = {-1, -1, -1, -1};

    public Profile() {
        for (int i = 0; i < 6; i++) equipped[i] = -1;
        for (int i = 0; i < LOADOUT_SLOTS; i++) loadout[i] = -1;
    }

    public static Profile newCharacter(String name, int gender, int hair, int outfit, int headband, int element) {
        Profile p = new Profile();
        p.name = sanitizeName(name);
        p.gender = gender == 1 ? 1 : 0;
        p.hairColor = hair; p.outfitColor = outfit; p.headbandColor = headband;
        p.element = Math.max(0, Math.min(4, element));
        p.skills.put(p.element * 4, 1);      // jurus elemen pertama
        p.skills.put(20, 1);                  // Lempar Kunai
        p.loadout[0] = p.element * 4;
        p.loadout[1] = 20;
        p.inventory.put(0, 3);
        p.inventory.put(2, 2);
        p.hp = p.maxHp(); p.cp = p.maxCp();
        return p;
    }

    public static String sanitizeName(String n) {
        if (n == null) return "Ninja";
        String s = n.replaceAll("[^A-Za-z0-9 _\\-]", "").trim();
        if (s.isEmpty()) s = "Ninja";
        if (s.length() > 16) s = s.substring(0, 16).trim();
        return s.isEmpty() ? "Ninja" : s;
    }

    private int gearSum(int which) {
        int sum = 0;
        GameData.Item back = GameData.item(backItem);
        if (back != null && back.slot == 6)
            sum += which == 0 ? back.atk : which == 1 ? back.def : back.hp;
        for (int id : equipped) {
            GameData.Item it = GameData.item(id);
            if (it == null) continue;
            sum += which == 0 ? it.atk : which == 1 ? it.def : it.hp;
        }
        return sum;
    }

    public int maxHp() {
        int pet = petId >= 0 ? (GameData.PETS[petId].hpBonus + petLevel * 2)
                * V29.petStagePercent(V29.petStage(petLevel)) / 100 : 0;
        // Atribut Tanah v2.8.0: +6 HP per poin (maks +300).
        return 130 + level * 20 + gearSum(2) + pet
                + Math.min(50, Math.max(0, elemPoints[3])) * 6;
    }
    public int maxCp() {
        // Atribut Air v2.8.0: +4 CP per poin; Talenta Meridian +6/tingkat.
        int talent = talentPath == 2 ? talentLevels[0] * 6 : 0;
        return 90 + level * 11 + Math.min(50, Math.max(0, elemPoints[1])) * 4 + talent;
    }
    public int attack() {
        int pet = petId >= 0 ? GameData.PETS[petId].atkBonus
                * V29.petStagePercent(V29.petStage(petLevel)) / 100 : 0;
        int talent = talentPath == 1 ? talentLevels[0] * 2 : 0;
        return 14 + level * 3 + gearSum(0) + pet + forgeWeapon * 2 + talent;
    }
    public int defense() {
        int passive = skills.containsKey(27) ? 6 + skills.get(27) * 2 : 0;
        int talent = talentPath == 1 ? talentLevels[0] : 0;
        return 4 + level + gearSum(1) + passive + forgeArmor * 2 + talent;
    }
    public int dodgeChance() {
        // Kelincahan nyata: tiap 25 poin kelincahan = +1% hindar (maks +8).
        // v2.8.0: atribut Angin, item punggung, dan talenta ikut.
        int talent = (talentPath == 0 ? talentLevels[2] : 0)
                + (secretPath == 1 ? secretLevels[0] : 0)
                + (secret2Path == 1 ? secret2Levels[0] : 0);
        return 5 + (skills.containsKey(26) ? 4 + skills.get(26) * 2 : 0)
                + Math.min(8, agility() / 25)
                + Math.min(5, Math.max(0, elemPoints[4]) / 10)
                + Saga.backDodgeBonus(backItem) + talent;
    }

    // Statistik turunan untuk panel profil (v2.0.0). Kelincahan, kritikal,
    // dan pemurnian adalah angka tampilan yang diturunkan dari level,
    // perlengkapan, dan jurus; keseimbangan serta protokol PvP tidak
    // diubah diam-diam (hindar memakai dodgeChance yang memang dipakai
    // pertarungan).
    public int agility() {
        // Atribut Angin v2.8.0: +2 kelincahan per poin.
        int talent = (talentPath == 2 ? talentLevels[2] * 4 : 0)
                + (secretPath == 2 ? secretLevels[0] * 3 : 0)
                + (secret2Path == 2 ? secret2Levels[0] * 3 : 0);
        return 20 + level * 2 + gearSum(0) + (equipped[4] >= 0 ? 6 : 0)
                + (skills.containsKey(26) ? 10 : 0)
                + Math.max(0, elemPoints[4]) * 2 + talent;
    }
    public int critChance() {
        // Atribut Petir v2.8.0: +1% kritikal per 5 poin (maks +10).
        int talent = (talentPath == 0 ? talentLevels[0] : 0)
                + (secretPath == 2 ? secretLevels[0] : 0)
                + (secret2Path == 2 ? secret2Levels[0] : 0);
        int c = 12 + gearSum(0) / 6 + (skills.containsKey(24) ? 3 : 0)
                + Math.min(10, Math.max(0, elemPoints[2]) / 5)
                + Saga.backCritBonus(backItem) + talent;
        return Math.max(0, Math.min(60, c));
    }
    public int purifyChance() {
        // Atribut Air v2.8.0: peluang membersihkan efek buruk kini nyata
        // dipakai Battle tiap awal giliran.
        int c = (skills.containsKey(23) ? 8 : 0) + (skills.containsKey(28) ? 12 : 0)
                + (equipped[5] >= 0 ? 5 : 0) + level / 5
                + Math.max(0, elemPoints[1]) * 2 / 5
                + (Saga.backPassiveKind(backItem) == 7 ? 15 : 0);
        return Math.max(0, Math.min(60, c));
    }
    /** Lepas perlengkapan pada slot; false bila slot kosong/tidak sah. */
    public boolean unequipItem(int slot) {
        if (slot < 0 || slot >= equipped.length || equipped[slot] < 0) return false;
        equipped[slot] = -1;
        clampVitals();
        return true;
    }
    public int xpForNext() { return level >= MAX_LEVEL ? 0 : 80 + level * 45; }

    /** Level rekomendasi ujian berikutnya (panduan, bukan syarat). */
    public int nextExamGate() { return EXAM_RECOMMENDED[Math.max(0, Math.min(4, rankTier))]; }

    /** Level tertinggi yang boleh dicapai XP: selalu 100, tanpa gerbang ujian. */
    public int xpCapLevel() { return MAX_LEVEL; }

    /**
     * XP tidak lagi tertahan ujian sejak v2.2.0. Metode lama ini selalu
     * false agar tidak ada lagi teks "stuck naik level" yang terpicu.
     */
    public boolean xpGated() { return false; }

    /** Pesan pangkat terpisah dari level, mis. Lv.100 tetap Genin. */
    public String nextRankMessage() {
        if (rankTier >= 4) return "Pangkat tertinggi Kage";
        return "Selesaikan Ujian " + RANKS[rankTier + 1] + " untuk naik pangkat";
    }

    /** Nama lama: sekarang berarti pesan naik pangkat, bukan gerbang XP. */
    public String gateMessage() { return nextRankMessage(); }

    public String rankName() { return RANKS[Math.max(0, Math.min(4, rankTier))]; }

    /**
     * Lulus ujian ke-index (0 Chunin .. 3 Kage). Hanya ujian berikutnya
     * yang bisa diluluskan, berurutan dan tidak bisa loncat, tanpa syarat
     * level. Mengulang ujian lama tidak menurunkan pangkat.
     */
    public boolean passExam(int examIndex) {
        if (examIndex < 0 || examIndex > 3 || rankTier != examIndex) return false;
        rankTier = examIndex + 1;
        return true;
    }

    /**
     * Pangkat migrasi save lama tanpa bukti ujian: selalu Genin sejak
     * v2.2.0. Grandfathering level (Lv.50 lama = Jounin) dicabut;
     * SaveCodec menaikkan pangkat hanya dari bukti lulus sungguhan.
     */
    public static int migratedRank(int level) {
        return 0;
    }

    public void clampVitals() {
        if (hp < 0 || hp > maxHp()) hp = maxHp();
        if (cp < 0 || cp > maxCp()) cp = maxCp();
    }

    /**
     * HP & CP pulih penuh (v2.4.1): dipanggil otomatis setiap
     * pertempuran berakhir — menang, kalah, kabur, ujian, arena,
     * latihan, maupun PvP WiFi. Energi Alam tidak disimpan di profil
     * (selalu mulai dari nilai awal tiap pertarungan), jadi tidak ada
     * yang perlu direset di sini.
     */
    public void restoreFullVitals() {
        hp = maxHp();
        cp = maxCp();
    }

    /**
     * Tambah XP; kembalikan jumlah level yang naik. Level naik bebas
     * 1-100 dari sumber apa pun dan tidak pernah tertahan ujian pangkat:
     * karakter Lv.100 yang belum lulus Chunin tetap Genin.
     */
    public int addXp(int amount) {
        if (amount <= 0 || level >= MAX_LEVEL) return 0;
        xp += amount;
        int ups = 0;
        while (level < MAX_LEVEL && xp >= xpForNext()) {
            xp -= xpForNext();
            level++;
            ups++;
        }
        if (level >= MAX_LEVEL) { level = MAX_LEVEL; xp = 0; }
        if (ups > 0) { hp = maxHp(); cp = maxCp(); }
        return ups;
    }

    public boolean missionDone(int id) { return id >= 0 && id < 40 && (missionsDone & (1L << id)) != 0; }
    public boolean missionUnlocked(int id) {
        if (id <= 0) return true;
        return missionDone(id - 1) || missionDone(id);
    }
    public int missionsCompletedCount() { return Long.bitCount(missionsDone & ((1L << 40) - 1)); }

    public int itemCount(int id) { Integer v = inventory.get(id); return v == null ? 0 : v; }
    /**
     * Tambah/kurangi item. Barang konsumsi dibatasi kapasitas profil
     * (Perak 40, Emas 80 per jenis, v2.7.0) juga saat menerima hadiah;
     * barang yang sudah melebihi batas tidak dihapus, hanya tidak
     * bertambah lagi sampai di bawah batas.
     */
    public void addItem(int id, int n) {
        GameData.Item it = GameData.item(id);
        if (it == null || n == 0) return;
        int v = Math.max(0, itemCount(id) + n);
        if (n > 0 && it.consumable())
            v = Math.min(v, Math.max(itemCount(id),
                    Premium.consumableCap(premiumGold)));
        if (v == 0) inventory.remove(id); else inventory.put(id, v);
    }

    /** Ramuan jenis ini sudah penuh menurut kapasitas profil? */
    public boolean consumableFull(int id) {
        GameData.Item it = GameData.item(id);
        return it != null && it.consumable()
                && itemCount(id) >= Premium.consumableCap(premiumGold);
    }

    /** Harga token toko sesudah diskon Profil Emas (bertanda EMAS di UI). */
    public int shopTokenPrice(GameData.Item it) {
        return it == null ? 0 : Premium.discounted(it.tokenPrice, premiumGold);
    }

    public boolean buyItem(int id) {
        GameData.Item it = GameData.item(id);
        int price = Clan.discountedPrice(this, it == null ? 0 : it.price);
        if (it == null || it.exclusive || gold < price
                || token < shopTokenPrice(it) || consumableFull(id)) return false;
        gold -= price; token -= shopTokenPrice(it);
        addItem(id, 1);
        return true;
    }

    public boolean equipItem(int id) {
        GameData.Item it = GameData.item(id);
        if (it == null || it.consumable() || itemCount(id) <= 0) return false;
        if (level < it.reqLevel) return false; // syarat level v2.5.0
        if (it.slot == 6) backItem = id; // item punggung v2.8.0
        else equipped[it.slot] = id;
        clampVitals();
        return true;
    }
    public boolean unequipBack() {
        if (backItem < 0) return false;
        backItem = -1;
        clampVitals();
        return true;
    }

    public int skillLevel(int id) { Integer v = skills.get(id); return v == null ? 0 : v; }

    public int learnCostGold(GameData.Skill s) { return 120 + s.unlockLevel * 35; }
    public int upgradeCostGold(GameData.Skill s) {
        int cur = Math.max(1, skillLevel(s.id));
        // Biaya naik tajam di tingkat tinggi (v2.5.0 sampai Lv.10).
        return 100 + cur * 90 + s.unlockLevel * 20 + Math.max(0, cur - 4) * 900;
    }

    /** Level jurus maksimum Akademi (v2.5.0: 5 -> 10). */
    public static final int MAX_SKILL_LEVEL = 10;

    /** Syarat level karakter untuk menaikkan jurus ke nextLv (sampai 100). */
    public static int skillReqLevel(GameData.Skill s, int nextLv) {
        if (nextLv <= 1) return s.unlockLevel;
        int[] req = {0, 0, 0, 0, 0, 0, 30, 45, 60, 80, 100};
        return Math.max(s.unlockLevel, req[Math.min(10, nextLv)]);
    }

    /**
     * Belajar (0->1) atau tingkatkan jurus sampai Lv.10. Jurus eksklusif
     * yang sudah dimiliki boleh di-upgrade emas di Akademi (tidak bisa
     * dipelajari dari nol); jurus event tetap token lewat Event.
     */
    public boolean learnOrUpgrade(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        if (s == null || s.event) return false;
        int cur = skillLevel(skillId);
        if (s.exclusive && cur <= 0) return false;
        if (level < skillReqLevel(s, cur + 1)) return false;
        // v2.7.0: Perak boleh 2 elemen, Emas 3 elemen. Jurus yang
        // sudah dimiliki selalu boleh di-upgrade (tidak dikunci lagi);
        // belajar jurus elemen baru mencatat elemen tambahan pilihan
        // bila slot elemennya masih tersedia.
        if (s.element >= 0 && s.element != element && cur <= 0
                && !chooseExtraElement(s.element)) return false;
        if (cur >= MAX_SKILL_LEVEL) return false;
        // Jurus Terlarang v2.8.0: beli/naik tingkat memakai token
        // (+ material elemen saat naik tingkat), selalu instan.
        if (s.category == GameData.CAT_KINJUTSU) {
            int tokenCost = cur == 0 ? s.tokenPrice
                    : 80 + cur * 60;
            int matCost = cur == 0 ? 0 : 1 + cur / 3;
            if (token < tokenCost) return false;
            if (s.element >= 0 && materials[s.element] < matCost) return false;
            token -= tokenCost;
            if (s.element >= 0) materials[s.element] -= matCost;
            skills.put(skillId, cur + 1);
            return true;
        }
        int cost = cur == 0 ? learnCostGold(s) : upgradeCostGold(s);
        if (gold < cost) return false;
        // Waktu latihan v2.8.0: belajar jurus syarat Lv.11+ butuh waktu
        // nyata untuk Profil Perak; Profil Emas instan. Jurus terlarang
        // dan event selalu instan. Biaya dibayar di muka.
        if (cur == 0 && !premiumGold && Saga.trainingMinutes(s) > 0) {
            if (pendingSkill >= 0) return false;
            gold -= cost;
            pendingSkill = skillId;
            pendingUntil = System.currentTimeMillis()
                    + Saga.trainingMinutes(s) * 60000L;
            return true;
        }
        gold -= cost;
        skills.put(skillId, cur + 1);
        return true;
    }

    /** Latihan jurus selesai? Klaim bila waktunya sudah lewat. */
    public boolean claimTraining(long nowMs) {
        if (pendingSkill < 0 || nowMs < pendingUntil) return false;
        skills.put(pendingSkill, Math.max(1, skillLevel(pendingSkill)));
        pendingSkill = -1; pendingUntil = 0;
        return true;
    }
    /** Percepat latihan dengan token (5 token per jam sisa). */
    public boolean speedUpTraining(long nowMs) {
        if (pendingSkill < 0) return false;
        int cost = Saga.speedUpTokenCost(this, nowMs);
        if (token < cost) return false;
        token -= cost;
        pendingUntil = nowMs;
        return claimTraining(nowMs);
    }
    public boolean cancelTraining() {
        if (pendingSkill < 0) return false;
        GameData.Skill s = GameData.skill(pendingSkill);
        if (s != null) gold += learnCostGold(s) / 2;
        pendingSkill = -1; pendingUntil = 0;
        return true;
    }

    /** Hewan pendamping memperoleh XP dari misi/pertarungan dan naik level. */
    public int addPetXp(int amount) {
        if (petId < 0 || amount <= 0) return 0;
        int ups = addPetXpTo(petId, amount);
        petLevel = petLevels[petId];
        petXp = petXps[petId];
        return ups;
    }
    /** XP per hewan v2.8.0 (Villa Hewan melatih hewan cadangan). */
    public int addPetXpTo(int id, int amount) {
        if (id < 0 || id >= GameData.PETS.length || amount <= 0) return 0;
        petXps[id] += amount;
        int ups = 0;
        while (petLevels[id] < MAX_LEVEL
                && petXps[id] >= 60 + petLevels[id] * 40) {
            petXps[id] -= 60 + petLevels[id] * 40;
            petLevels[id]++;
            ups++;
        }
        if (petLevels[id] >= MAX_LEVEL) petXps[id] = 0;
        if (id == petId) { petLevel = petLevels[id]; petXp = petXps[id]; }
        return ups;
    }

    // ---------- Hewan di Toko (v2.5.0) ----------
    public boolean petOwned(int id) {
        return id >= 0 && id < GameData.PETS.length && (petsOwned & (1 << id)) != 0;
    }

    /** Beli hewan di Toko tab Hewan (emas dan/atau token). */
    public boolean buyPet(int id) {
        if (id < 0 || id >= GameData.PETS.length || petOwned(id)) return false;
        GameData.Pet pet = GameData.PETS[id];
        int price = Clan.discountedPrice(this, pet.priceGold);
        int tokenPrice = Premium.discounted(pet.priceToken, premiumGold);
        if (gold < price || token < tokenPrice) return false;
        gold -= price; token -= tokenPrice;
        petsOwned |= (1 << id);
        return true;
    }

    /** Jadikan hewan dimiliki sebagai pendamping pertarungan. */
    public boolean setCompanion(int id) {
        if (!petOwned(id)) return false;
        petId = id;
        petLevel = petLevels[id];
        petXp = petXps[id];
        clampVitals();
        return true;
    }

    /** Gelar pangkat resmi berdasarkan ujian yang sudah diluluskan. */
    /** Gelar pangkat resmi: Genin/Chunin/Jounin/Anbu/Kage. */
    public String rankTitle() {
        return rankName();
    }

    // ---------- Atur Jurus Pertarungan (loadout v2.3.0) ----------

    /** Jurus boleh dipasang: dimiliki dan bukan pasif. */
    public boolean canEquipSkill(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        return s != null && s.type != GameData.SKILL_PASSIVE && skillLevel(skillId) > 0;
    }

    /** Semua jurus dimiliki yang bisa dipasang (biasa, eksklusif, event). */
    public java.util.List<Integer> ownedBattleSkills() {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (GameData.Skill s : GameData.SKILLS)
            if (canEquipSkill(s.id)) out.add(s.id);
        return out;
    }

    /** Skor kekuatan untuk "Isi Otomatis Terkuat" dan migrasi save lama. */
    public int skillStrength(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        if (s == null) return 0;
        int lv = Math.max(1, skillLevel(skillId));
        int score = (int) (s.power * (1.0 + (lv - 1) * 0.22));
        if (s.event) score += 160;
        else if (s.exclusive) score += 70;
        if (s.element == element) score += 24;
        if (s.type == GameData.SKILL_HEAL || s.type == GameData.SKILL_SHIELD) score += 18;
        return score;
    }

    public int loadoutSlotOf(int skillId) {
        for (int i = 0; i < LOADOUT_SLOTS; i++) if (loadout[i] == skillId) return i;
        return -1;
    }

    public boolean loadoutContains(int skillId) { return loadoutSlotOf(skillId) >= 0; }

    public int firstEmptyLoadoutSlot() {
        for (int i = 0; i < LOADOUT_SLOTS; i++) if (loadout[i] < 0) return i;
        return -1;
    }

    public int loadoutCount() {
        int n = 0;
        for (int id : loadout) if (canEquipSkill(id)) n++;
        return n;
    }

    /**
     * Pasang jurus ke slot. Jurus yang sama tidak bisa dobel: memasang
     * jurus yang sudah terpasang di slot lain memindahkannya ke slot ini.
     * @return false bila slot/jurus tidak sah atau jurus belum dimiliki.
     */
    public boolean setLoadoutSkill(int slot, int skillId) {
        if (slot < 0 || slot >= LOADOUT_SLOTS || !canEquipSkill(skillId)) return false;
        int old = loadoutSlotOf(skillId);
        if (old == slot) return true;
        if (old >= 0) loadout[old] = -1;
        loadout[slot] = skillId;
        return true;
    }

    public boolean clearLoadoutSlot(int slot) {
        if (slot < 0 || slot >= LOADOUT_SLOTS) return false;
        loadout[slot] = -1;
        return true;
    }

    /**
     * Pasang jurus baru dipelajari/dibeli ke slot kosong pertama
     * (tombol "Pasang ke Pertarungan" di Akademi/event).
     * @return nomor slot, atau -1 bila penuh/sudah terpasang/tidak sah.
     */
    public int equipSkillToLoadout(int skillId) {
        if (!canEquipSkill(skillId) || loadoutContains(skillId)) return -1;
        int slot = firstEmptyLoadoutSlot();
        if (slot < 0) return -1;
        loadout[slot] = skillId;
        return slot;
    }

    /** Isi 8 slot dengan jurus dimiliki terkuat (event/eksklusif didahulukan skornya). */
    public void autoFillLoadout() {
        java.util.List<Integer> owned = ownedBattleSkills();
        owned.sort((a, b) -> {
            int d = skillStrength(b) - skillStrength(a);
            return d != 0 ? d : a - b;
        });
        for (int i = 0; i < LOADOUT_SLOTS; i++)
            loadout[i] = i < owned.size() ? owned.get(i) : -1;
    }

    /** Bersihkan loadout dari jurus tak dimiliki/pasif/dobel (save rusak/editan). */
    public void sanitizeLoadout() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < LOADOUT_SLOTS; i++) {
            int id = loadout[i];
            if (!canEquipSkill(id) || !seen.add(id)) loadout[i] = -1;
        }
    }

    /**
     * Jurus yang dibawa bertarung: hanya isi 8 slot Atur Jurus, urut slot.
     * Jurus dimiliki lain tidak tampil di menu pertarungan.
     */
    public int[] battleSkills() {
        java.util.List<Integer> list = new java.util.ArrayList<>();
        for (int id : loadout) if (canEquipSkill(id)) list.add(id);
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i);
        return out;
    }

    // ---------- Poin Elemen (v2.6.0) ----------
    public int elemPointsTotal() {
        return Math.max(0, (level - 1) * 2) + Math.max(0, elemBonusPoints);
    }
    public int elemPointsSpent() {
        int n = 0;
        for (int v : elemPoints) n += Math.max(0, v);
        return n;
    }
    public int elemPointsLeft() {
        return Math.max(0, elemPointsTotal() - elemPointsSpent());
    }
    public boolean addElemPoint(int element) {
        if (element < 0 || element > 4) return false;
        if (elemPoints[element] >= ELEM_POINT_CAP || elemPointsLeft() <= 0) return false;
        elemPoints[element]++;
        return true;
    }
    public boolean removeElemPoint(int element) {
        if (element < 0 || element > 4 || elemPoints[element] <= 0) return false;
        elemPoints[element]--;
        return true;
    }
    /** Reset alokasi: Perak 300 emas, Profil Emas gratis (v2.7.0). */
    public boolean resetElemPoints() {
        if (elemPointsSpent() <= 0) return true;
        int cost = Premium.resetElemCost(premiumGold);
        if (gold < cost) return false;
        gold -= cost;
        for (int i = 0; i < 5; i++) elemPoints[i] = 0;
        return true;
    }
    /** Bonus damage jurus elemen ini dari poin (persen, maks +100%). */
    public int elemDamageBonusPercent(int element) {
        if (element < 0 || element > 4) return 0;
        return Math.min(100, Math.max(0, elemPoints[element]) * 2);
    }
    /** Ketahanan terhadap elemen ini dari poin (persen, maks 50%). */
    public int elemResistPercent(int element) {
        if (element < 0 || element > 4) return 0;
        return Math.min(50, Math.max(0, elemPoints[element]));
    }
    /** Rapikan alokasi save rusak: batas per elemen dan total poin. */
    public void sanitizeElemPoints() {
        for (int i = 0; i < 5; i++)
            elemPoints[i] = Math.max(0, Math.min(ELEM_POINT_CAP, elemPoints[i]));
        int over = elemPointsSpent() - elemPointsTotal();
        for (int i = 4; i >= 0 && over > 0; i--) {
            int cut = Math.min(elemPoints[i], over);
            elemPoints[i] -= cut;
            over -= cut;
        }
    }

    // ---------- Tim Ninja (v2.6.0) ----------
    public boolean companionOwned(int id) {
        return id >= 0 && id < Team.COMPANIONS.length && (teamOwned & (1 << id)) != 0;
    }
    public boolean recruitCompanion(int id) {
        return recruitCompanion(id, 0);
    }
    /**
     * Rekrut rekan baru. todayKey>0 menegakkan batas harian Profil
     * Perak v2.9.0 (maks 1x rekrut/ganti per hari; Emas bebas).
     * todayKey=0 hanya untuk jalur lama/test internal.
     */
    public boolean recruitCompanion(int id, int todayKey) {
        if (id < 0 || id >= Team.COMPANIONS.length || companionOwned(id)) return false;
        if (todayKey > 0 && !V29.teamChangeAllowed(this, todayKey)) return false;
        int price = Premium.companionPrice(this, id);
        if (gold < price) return false;
        gold -= price;
        teamOwned |= (1 << id);
        if (todayKey > 0) {
            V29.consumeTeamChange(this, todayKey);
            lastRecruitId = id;
        }
        return true;
    }
    /** Pasang rekan ke slot tim; rekan yang sama tidak dobel (pindah slot). */
    public boolean setTeamCompanion(int slot, int id) {
        return setTeamCompanion(slot, id, 0);
    }
    /**
     * Pasang/ganti rekan slot tim dengan batas harian Perak v2.9.0:
     * mengganti isi slot dengan rekan berbeda dihitung 1x; memindah
     * rekan yang sama antar slot, memasang rekan yang baru direkrut
     * hari ini, dan melepas slot tidak dihitung.
     */
    public boolean setTeamCompanion(int slot, int id, int todayKey) {
        if (slot < 0 || slot > 1 || !companionOwned(id)) return false;
        boolean moving = teamIds[1 - slot] == id;
        boolean same = teamIds[slot] == id;
        boolean justRecruited = todayKey > 0 && recruitDate == todayKey
                && lastRecruitId == id;
        if (todayKey > 0 && !moving && !same && !justRecruited
                && !V29.teamChangeAllowed(this, todayKey)) return false;
        if (moving) teamIds[1 - slot] = -1;
        teamIds[slot] = id;
        if (todayKey > 0 && !moving && !same && !justRecruited)
            V29.consumeTeamChange(this, todayKey);
        return true;
    }
    public boolean clearTeamSlot(int slot) {
        if (slot < 0 || slot > 1) return false;
        teamIds[slot] = -1;
        return true;
    }
    public int teamCount() {
        int n = 0;
        for (int id : teamIds) if (companionOwned(id)) n++;
        return n;
    }
    public void sanitizeTeam() {
        for (int i = 0; i < 2; i++)
            if (!companionOwned(teamIds[i])) teamIds[i] = -1;
        if (teamIds[0] >= 0 && teamIds[0] == teamIds[1]) teamIds[1] = -1;
    }

    // ---------- Profil Perak / Emas Desa (v2.7.0) ----------
    public String profileTierName() {
        return premiumGold ? Premium.GOLD_NAME : Premium.SILVER_NAME;
    }

    /** Elemen yang boleh dipelajari: elemen sendiri + tambahan pilihan. */
    public boolean elementAllowed(int el) {
        if (el < 0 || el > 4) return false;
        if (el == element) return true;
        int allowed = Premium.maxElements(premiumGold) - 1;
        for (int i = 0; i < allowed && i < extraElements.length; i++)
            if (extraElements[i] == el) return true;
        return false;
    }

    public int extraElementCount() {
        int n = 0;
        for (int el : extraElements) if (el >= 0 && el != element) n++;
        return n;
    }

    /**
     * Pilih elemen tambahan. Perak 1 tambahan (total 2 elemen),
     * Emas 2 tambahan (total 3). Pilihan tersimpan per karakter.
     */
    public boolean chooseExtraElement(int el) {
        if (el < 0 || el > 4 || el == element) return el == element;
        if (elementAllowed(el)) return true;
        int allowed = Premium.maxElements(premiumGold) - 1;
        for (int i = 0; i < allowed && i < extraElements.length; i++) {
            if (extraElements[i] < 0) { extraElements[i] = el; return true; }
        }
        return false;
    }

    public void sanitizeExtraElements() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < extraElements.length; i++) {
            int el = extraElements[i];
            if (el < 0 || el > 4 || el == element || !seen.add(el))
                extraElements[i] = -1;
        }
    }

    /** Ganti nama: Perak 500 emas, Emas gratis. */
    public boolean rename(String newName) {
        String clean = sanitizeName(newName);
        if (clean.equals(name)) return true;
        int cost = Premium.renameCost(premiumGold);
        if (gold < cost) return false;
        gold -= cost;
        name = clean;
        return true;
    }

    /** Ganti gaya rambut/pakaian/ikat kepala: Perak 300 emas, Emas gratis. */
    public boolean restyle(int hair, int outfit, int headband) {
        if (hair == hairColor && outfit == outfitColor
                && headband == headbandColor) return true;
        int cost = Premium.styleCost(premiumGold);
        if (gold < cost) return false;
        gold -= cost;
        hairColor = hair; outfitColor = outfit; headbandColor = headband;
        return true;
    }
}
