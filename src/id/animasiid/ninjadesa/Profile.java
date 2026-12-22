package id.animasiid.ninjadesa;

import java.util.HashMap;
import java.util.Map;

/** Profil karakter pemain. Tanpa dependensi Android agar bisa diuji di desktop. */
public final class Profile {
    public String name = "Ninja";
    public int gender = 0; // 0 laki-laki, 1 perempuan
    public int hairColor = 0xFF263238, outfitColor = 0xFF1565C0, headbandColor = 0xFFC62828;
    public int element = 0;
    public int level = 1, xp = 0;
    public int gold = 300, token = 10;
    public int hp = -1, cp = -1; // -1 = penuh
    public int arenaPoints = 0, pvpWins = 0, pvpLosses = 0;
    public long missionsDone = 0L; // bitmask 40 misi
    public final Map<Integer, Integer> skills = new HashMap<>();    // skillId -> level jurus
    public final Map<Integer, Integer> inventory = new HashMap<>(); // itemId -> jumlah
    public final int[] equipped = new int[6];                        // itemId per slot, -1 kosong
    public int petId = -1, petLevel = 1;
    public int petsOwned = 0; // bitmask hewan yang pernah ditangkap
    public int petXp = 0;
    public int forgeWeapon = 0, forgeArmor = 0; // peningkatan Pandai Besi 0..10
    public long createdAt = System.currentTimeMillis();
    // Klan offline (v1.1.0); save lama tanpa kolom ini memakai nilai bawaan.
    public int clanId = -1, clanContribution = 0;
    public int clanMissionWins = 0, clanArenaWins = 0, clanPetsCaught = 0;
    public int clanGoldDonated = 0, clanClaimedTasks = 0;
    // Penanda karakter pernah memakai menu developer/cheat (v1.3.0).
    // Hanya ditampilkan di menu developer, tidak dikirim ke lawan PvP.
    public boolean devUsed = false;

    public Profile() {
        for (int i = 0; i < 6; i++) equipped[i] = -1;
    }

    public static Profile newCharacter(String name, int gender, int hair, int outfit, int headband, int element) {
        Profile p = new Profile();
        p.name = sanitizeName(name);
        p.gender = gender == 1 ? 1 : 0;
        p.hairColor = hair; p.outfitColor = outfit; p.headbandColor = headband;
        p.element = Math.max(0, Math.min(4, element));
        p.skills.put(p.element * 4, 1);      // jurus elemen pertama
        p.skills.put(20, 1);                  // Lempar Kunai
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
        for (int id : equipped) {
            GameData.Item it = GameData.item(id);
            if (it == null) continue;
            sum += which == 0 ? it.atk : which == 1 ? it.def : it.hp;
        }
        return sum;
    }

    public int maxHp() {
        int pet = petId >= 0 ? GameData.PETS[petId].hpBonus + petLevel * 2 : 0;
        return 130 + level * 20 + gearSum(2) + pet;
    }
    public int maxCp() { return 90 + level * 11; }
    public int attack() {
        int pet = petId >= 0 ? GameData.PETS[petId].atkBonus : 0;
        return 14 + level * 3 + gearSum(0) + pet + forgeWeapon * 2;
    }
    public int defense() {
        int passive = skills.containsKey(27) ? 6 + skills.get(27) * 2 : 0;
        return 4 + level + gearSum(1) + passive + forgeArmor * 2;
    }
    public int dodgeChance() { return 5 + (skills.containsKey(26) ? 4 + skills.get(26) * 2 : 0); }

    // Statistik turunan untuk panel profil (v2.0.0). Kelincahan, kritikal,
    // dan pemurnian adalah angka tampilan yang diturunkan dari level,
    // perlengkapan, dan jurus; keseimbangan serta protokol PvP tidak
    // diubah diam-diam (hindar memakai dodgeChance yang memang dipakai
    // pertarungan).
    public int agility() {
        return 20 + level * 2 + gearSum(0) + (equipped[4] >= 0 ? 6 : 0)
                + (skills.containsKey(26) ? 10 : 0);
    }
    public int critChance() {
        int c = 12 + gearSum(0) / 6 + (skills.containsKey(24) ? 3 : 0);
        return Math.max(0, Math.min(45, c));
    }
    public int purifyChance() {
        int c = (skills.containsKey(23) ? 8 : 0) + (skills.containsKey(28) ? 12 : 0)
                + (equipped[5] >= 0 ? 5 : 0) + level / 5;
        return Math.max(0, Math.min(60, c));
    }
    /** Lepas perlengkapan pada slot; false bila slot kosong/tidak sah. */
    public boolean unequipItem(int slot) {
        if (slot < 0 || slot >= equipped.length || equipped[slot] < 0) return false;
        equipped[slot] = -1;
        clampVitals();
        return true;
    }
    public int xpForNext() { return level >= 50 ? Integer.MAX_VALUE : 80 + level * 45; }

    public void clampVitals() {
        if (hp < 0 || hp > maxHp()) hp = maxHp();
        if (cp < 0 || cp > maxCp()) cp = maxCp();
    }

    /** Tambah XP; kembalikan jumlah level yang naik. */
    public int addXp(int amount) {
        if (amount <= 0 || level >= 50) return 0;
        xp += amount;
        int ups = 0;
        while (level < 50 && xp >= xpForNext()) {
            xp -= xpForNext();
            level++;
            ups++;
        }
        if (level >= 50) xp = 0;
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
    public void addItem(int id, int n) {
        if (GameData.item(id) == null || n == 0) return;
        int v = Math.max(0, itemCount(id) + n);
        if (v == 0) inventory.remove(id); else inventory.put(id, v);
    }

    public boolean buyItem(int id) {
        GameData.Item it = GameData.item(id);
        int price = Clan.discountedPrice(this, it == null ? 0 : it.price);
        if (it == null || gold < price || token < it.tokenPrice) return false;
        gold -= price; token -= it.tokenPrice;
        addItem(id, 1);
        return true;
    }

    public boolean equipItem(int id) {
        GameData.Item it = GameData.item(id);
        if (it == null || it.consumable() || itemCount(id) <= 0) return false;
        equipped[it.slot] = id;
        clampVitals();
        return true;
    }

    public int skillLevel(int id) { Integer v = skills.get(id); return v == null ? 0 : v; }

    public int learnCostGold(GameData.Skill s) { return 120 + s.unlockLevel * 35; }
    public int upgradeCostGold(GameData.Skill s) { return 100 + skillLevel(s.id) * 90 + s.unlockLevel * 20; }

    /** Belajar (level 0->1) atau tingkatkan jurus. Maks level jurus 5. */
    public boolean learnOrUpgrade(int skillId) {
        GameData.Skill s = GameData.skill(skillId);
        if (s == null || level < s.unlockLevel) return false;
        if (s.element >= 0 && s.element != element) return false;
        int cur = skillLevel(skillId);
        if (cur >= 5) return false;
        int cost = cur == 0 ? learnCostGold(s) : upgradeCostGold(s);
        if (gold < cost) return false;
        gold -= cost;
        skills.put(skillId, cur + 1);
        return true;
    }

    /** Hewan pendamping memperoleh XP dari misi/pertarungan dan naik level. */
    public int addPetXp(int amount) {
        if (petId < 0 || amount <= 0) return 0;
        petXp += amount;
        int ups = 0;
        while (petLevel < 50 && petXp >= 60 + petLevel * 40) {
            petXp -= 60 + petLevel * 40;
            petLevel++;
            ups++;
        }
        return ups;
    }

    /** Gelar ujian kenaikan tingkat berdasarkan bos daerah yang dikalahkan. */
    public String rankTitle() {
        int bosses = 0;
        for (int a = 0; a < 8; a++) if (missionDone(a * 5 + 4)) bosses++;
        String[] titles = {"Siswa Desa", "Penjaga Muda", "Penjaga Desa", "Ahli Desa",
                "Ahli Senior", "Master Desa", "Master Senior", "Legenda Desa", "Penjaga Terakhir"};
        return titles[Math.min(titles.length - 1, bosses)];
    }

    /** Daftar jurus aktif yang sudah dipelajari (maks 8 untuk menu radial), elemen dulu. */
    public int[] battleSkills() {
        java.util.List<Integer> list = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int id = element * 4 + i;
            if (skillLevel(id) > 0) list.add(id);
        }
        for (int id = 20; id < 32; id++) {
            GameData.Skill s = GameData.skill(id);
            if (s.type != GameData.SKILL_PASSIVE && skillLevel(id) > 0) list.add(id);
        }
        int n = Math.min(8, list.size());
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = list.get(i);
        return out;
    }
}
