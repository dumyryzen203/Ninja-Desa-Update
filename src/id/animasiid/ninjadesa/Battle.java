package id.animasiid.ninjadesa;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Mesin pertarungan bergiliran. Murni Java, dipakai PvE dan PvP (host otoritatif). */
public final class Battle {
    public static final int ACT_ATTACK = 0, ACT_SKILL = 1, ACT_CHARGE = 2, ACT_DODGE = 3,
            ACT_ITEM = 4, ACT_RUN = 5, ACT_SURRENDER = 6,
            ACT_TALENT = 7, ACT_SAGE = 8, // v2.8.0 talenta + Mode Alam
            ACT_GEAR = 9; // v2.9.0 ganti perlengkapan tengah pertarungan

    public static final class Action {
        public final int type, arg;
        /** Target rekan lawan mode tim PvP: -1 pemain utama, 0.. rekan. */
        public final int target;
        public Action(int type, int arg) { this(type, arg, -1); }
        public Action(int type, int arg, int target) {
            this.type = type; this.arg = arg; this.target = target;
        }
        /** Format lama "tipe:arg" tetap; target hanya ditambah bila dipilih. */
        public String encode() {
            return target >= 0 ? type + ":" + arg + ":" + target
                    : type + ":" + arg;
        }
        public static Action decode(String s) {
            if (s == null) return null;
            String[] p = s.split(":");
            if (p.length != 2 && p.length != 3) return null;
            try {
                int t = Integer.parseInt(p[0]), a = Integer.parseInt(p[1]);
                int tg = p.length == 3 ? Integer.parseInt(p[2]) : -1;
                if (t < 0 || t > 9 || a < -1 || a > 1000 || tg < -1 || tg > 2)
                    return null;
                return new Action(t, a, tg);
            } catch (NumberFormatException e) { return null; }
        }
    }

    public static final class Fighter {
        public String name;
        public int level, element, gender, hairColor, outfitColor, headbandColor;
        public int maxHp, maxCp, hp, cp, atk, def, dodge;
        public int petId = -1, petLevel = 1;
        public final Map<Integer, Integer> skillLevels = new HashMap<>();
        public final Map<Integer, Integer> cooldowns = new HashMap<>();
        public final Map<Integer, Integer> items = new HashMap<>();
        public int shield = 0, burnTurns = 0, poisonTurns = 0, stunTurns = 0;
        // Status jurus mematikan event v2.2.0.
        public int eventShield = 0, shieldTurns = 0;
        public int reflectTurns = 0, reflectPercent = 0;
        public int guardTurns = 0, guardPercent = 0;
        public int counterTurns = 0, counterPercent = 0, counterDodgeBonus = 0;
        public int eventDotTurns = 0, eventDotStacks = 0, eventDotPower = 0;
        public int chakraSealTurns = 0;
        public int controlTurns = 0, controlImmuneTurns = 0;
        public int nature = 20; // Energi Alam 0..100, terisi tiap giliran
        // Statistik nyata v2.6.0: kritikal & kelincahan dipakai strike(),
        // poin elemen menaikkan damage jurus elemen dan ketahanannya.
        public int critChance = 12;
        public int agility = 20;
        public final int[] elemPoints = new int[5];
        // Status taijutsu/genjutsu v2.6.0.
        public int blindTurns = 0;    // serangan sering meleset
        public int confuseTurns = 0;  // bisa menyerang diri sendiri
        public int atkDownTurns = 0;  // serangan melemah
        public int defDownTurns = 0;  // pertahanan retak
        public int powerUpTurns = 0;  // serangan menguat
        public boolean dodging = false;
        public boolean npc = false;
        // Tampilan lokal v2.0.0 (tidak dikirim lewat protokol PvP):
        // perlengkapan terpasang per slot dan jenis musuh misi.
        public final int[] gear = {-1, -1, -1, -1, -1, -1};
        public int enemyKind = -1; // id misi untuk gambar musuh, -1 = manusia
        /**
         * Atur Jurus v2.3.0/v2.9.0: 8 jurus yang dibawa. Hanya ditegakkan bila
         * loadoutRestricted (pemain dari profil / lawan PvP versi baru yang
         * mengirim loadout). Musuh AI dan lawan PvP versi lama tidak
         * dibatasi agar aturan lama mereka tetap jalan.
         */
        public final int[] loadout = {-1, -1, -1, -1, -1, -1, -1, -1};
        public boolean loadoutRestricted = false;
        // v2.8.0: talenta, item punggung, enchant, Mode Alam, prok atribut.
        public int talentPath = -1, secretPath = -1;
        public final int[] talentLevels = new int[6];
        public final int[] secretLevels = new int[3];
        public int backItem = -1;
        public int enchantWeaponElem = -1, enchantWeaponLv = 0;
        public int enchantArmorElem = -1, enchantArmorLv = 0;
        public int petBranch = -1;
        public int sageTurns = 0, combustionTurns = 0;
        public int purifyChance = 0;
        public int itemsUsed = 0;
        // v2.9.0: rahasia kedua, ganti gear, aksesori gaya.
        public int secret2Path = -1;
        public final int[] secret2Levels = new int[3];
        public boolean gearSwapUsed = false;
        /** Perlengkapan dimiliki di tas (validasi Ganti Gear host PvP). */
        public final java.util.Set<Integer> ownedGear = new java.util.HashSet<>();
        public int styleAccessory = -1;
        public int talentLevel(boolean secret, int node) {
            int[] lv = secret ? secretLevels : talentLevels;
            return node >= 0 && node < lv.length ? lv[node] : 0;
        }
        /** which: 0 utama, 1 rahasia, 2 rahasia kedua. */
        public int talentLevelKind(int which, int node) {
            int[] lv = which == 2 ? secret2Levels
                    : which == 1 ? secretLevels : talentLevels;
            return node >= 0 && node < lv.length ? lv[node] : 0;
        }

        public boolean loadoutContains(int skillId) {
            for (int id : loadout) if (id == skillId) return true;
            return false;
        }

        public boolean alive() { return hp > 0; }
        public int skillLevel(int id) { Integer v = skillLevels.get(id); return v == null ? 0 : v; }
        public int cooldown(int id) { Integer v = cooldowns.get(id); return v == null ? 0 : v; }
        public int itemCount(int id) { Integer v = items.get(id); return v == null ? 0 : v; }
    }

    public static Fighter fromProfile(Profile p, boolean fullVitals) {
        Fighter f = new Fighter();
        f.name = p.name; f.level = p.level; f.element = p.element; f.gender = p.gender;
        f.hairColor = p.hairColor; f.outfitColor = p.outfitColor; f.headbandColor = p.headbandColor;
        f.maxHp = p.maxHp(); f.maxCp = p.maxCp();
        p.clampVitals();
        f.hp = fullVitals ? f.maxHp : Math.max(1, p.hp);
        f.cp = fullVitals ? f.maxCp : p.cp;
        f.atk = p.attack(); f.def = p.defense(); f.dodge = p.dodgeChance();
        f.critChance = p.critChance(); f.agility = p.agility();
        System.arraycopy(p.elemPoints, 0, f.elemPoints, 0, 5);
        f.petId = p.petId; f.petLevel = p.petLevel;
        f.talentPath = p.talentPath; f.secretPath = p.secretPath;
        System.arraycopy(p.talentLevels, 0, f.talentLevels, 0, 6);
        System.arraycopy(p.secretLevels, 0, f.secretLevels, 0, 3);
        f.secret2Path = p.secret2Path;
        System.arraycopy(p.secret2Levels, 0, f.secret2Levels, 0, 3);
        f.styleAccessory = p.styleEquipped[3];
        for (Map.Entry<Integer, Integer> e : p.inventory.entrySet()) {
            GameData.Item it = GameData.item(e.getKey());
            if (it != null && !it.consumable() && e.getValue() > 0)
                f.ownedGear.add(e.getKey());
        }
        for (int id : p.equipped) if (id >= 0) f.ownedGear.add(id);
        if (p.backItem >= 0) f.ownedGear.add(p.backItem);
        f.backItem = p.backItem;
        f.enchantWeaponElem = p.enchantWeaponElem; f.enchantWeaponLv = p.enchantWeaponLv;
        f.enchantArmorElem = p.enchantArmorElem; f.enchantArmorLv = p.enchantArmorLv;
        f.petBranch = p.petId >= 0 ? p.petBranches[p.petId] : -1;
        f.purifyChance = p.purifyChance();
        if (f.talentPath == 3 && f.talentLevels[2] > 0)
            f.shield += 40 + f.talentLevels[2] * 25; // Perisai Roh
        System.arraycopy(p.equipped, 0, f.gear, 0, 6);
        p.sanitizeLoadout();
        System.arraycopy(p.loadout, 0, f.loadout, 0, Profile.LOADOUT_SLOTS);
        f.loadoutRestricted = true;
        f.skillLevels.putAll(p.skills);
        for (Map.Entry<Integer, Integer> e : p.inventory.entrySet()) {
            GameData.Item it = GameData.item(e.getKey());
            if (it != null && it.consumable()) f.items.put(e.getKey(), e.getValue());
        }
        return f;
    }

    public static Fighter enemyForMission(GameData.Mission m) {
        return enemyForMission(m, m.level, -1);
    }

    /** Musuh misi dengan level efektif (skala ulang) dan mode Easy/Hard. */
    public static Fighter enemyForMission(GameData.Mission m, int effLevel, int difficulty) {
        Fighter f = new Fighter();
        int lv = Math.max(1, Math.min(Profile.MAX_LEVEL, effLevel));
        f.name = m.enemy; f.level = lv; f.element = m.enemyElement; f.npc = true;
        f.gender = m.id % 2;
        f.hairColor = new int[]{0xFF263238, 0xFF4E342E, 0xFFB71C1C, 0xFF1A237E, 0xFF33691E}[m.id % 5];
        f.outfitColor = GameData.ELEMENT_COLORS[m.enemyElement];
        f.headbandColor = 0xFF212121;
        double bossMul = m.boss ? 1.55 : 1.0;
        f.maxHp = Math.max(1, (int) ((105 + lv * 19) * bossMul * Exam.hpMul(difficulty, false)));
        f.maxCp = 80 + lv * 10;
        f.hp = f.maxHp; f.cp = f.maxCp;
        f.atk = Math.max(1, (int) ((12 + lv * 3) * (m.boss ? 1.25 : 1.0) * Exam.atkMul(difficulty, false)));
        f.def = Math.max(0, (int) ((3 + lv) * Exam.defMul(difficulty)));
        f.dodge = difficulty == Exam.EASY ? 2 : difficulty == Exam.HARD ? 10 : 5;
        int skillBonus = difficulty == Exam.HARD ? 1 : 0;
        f.skillLevels.put(m.enemyElement * 4, Math.min(5, 1 + lv / 12 + skillBonus));
        if (lv >= 5) f.skillLevels.put(m.enemyElement * 4 + 1, 1 + skillBonus);
        if (lv >= 12) f.skillLevels.put(m.enemyElement * 4 + 2, 1);
        if (m.boss && lv >= 22) f.skillLevels.put(m.enemyElement * 4 + 3, 1);
        f.skillLevels.put(20, 1);
        f.enemyKind = m.id;
        int[] foeWeapons = {10, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 11, 12, 13, 45};
        f.gear[0] = foeWeapons[m.id % foeWeapons.length];
        f.gear[1] = (m.id % 3 == 0) ? 14 + (m.id % 4) : 46 + (m.id % 8);
        f.gear[2] = 18 + (m.id % 4);
        return f;
    }

    /** Boss penguji pada level rekomendasi ujian. */
    public static Fighter enemyForExam(int examIndex, int difficulty) {
        Exam.Def d = Exam.def(examIndex);
        return enemyForExam(examIndex, difficulty,
                d == null ? 20 : d.recommendedLevel);
    }

    /**
     * Boss penguji ujian pangkat: level boss = maks(level rekomendasi,
     * level karakter), jadi Lv.100 tetap tertantang dan karakter level
     * rendah menghadapi boss selevel rekomendasi.
     */
    public static Fighter enemyForExam(int examIndex, int difficulty, int playerLevel) {
        Exam.Def d = Exam.def(examIndex);
        Fighter f = new Fighter();
        int lv = d == null ? 20 : Math.max(d.recommendedLevel,
                Math.min(Profile.MAX_LEVEL, Math.max(1, playerLevel)));
        f.name = d == null ? "Penguji" : d.bossName;
        f.level = lv; f.element = d == null ? 0 : d.element; f.npc = true;
        f.gender = examIndex % 2;
        f.hairColor = new int[]{0xFF1B5E20, 0xFF0D47A1, 0xFF212121, 0xFF4E342E}[Math.max(0, Math.min(3, examIndex))];
        f.outfitColor = new int[]{0xFF2E7D32, 0xFF1565C0, 0xFF263238, 0xFFFFF8E1}[Math.max(0, Math.min(3, examIndex))];
        f.headbandColor = 0xFFFFD54F;
        f.maxHp = Math.max(1, (int) ((105 + lv * 19) * 1.8 * Exam.hpMul(difficulty, true)));
        f.maxCp = 90 + lv * 11;
        f.hp = f.maxHp; f.cp = f.maxCp;
        f.atk = Math.max(1, (int) ((12 + lv * 3) * 1.15 * Exam.atkMul(difficulty, true)));
        f.def = Math.max(0, (int) ((3 + lv + lv / 4) * Exam.defMul(difficulty)));
        f.dodge = difficulty == Exam.EASY ? 3 : difficulty == Exam.HARD ? 12 : 7;
        int tier = Math.min(3, lv / 25);
        for (int i = 0; i <= tier; i++)
            f.skillLevels.put(f.element * 4 + i, Math.min(5, 1 + lv / 30 + (difficulty == Exam.HARD ? 1 : 0)));
        f.skillLevels.put(20, 2);
        if (lv >= 40) f.skillLevels.put(24, 1);
        if (lv >= 80) f.skillLevels.put(25, 1);
        f.enemyKind = 100 + Math.max(0, Math.min(3, examIndex)); // gambar boss ujian
        f.gear[0] = d == null ? 10 : d.easyWeaponId;
        f.gear[1] = d == null ? 14 : d.hardClothesId;
        f.gear[2] = 18 + Math.max(0, Math.min(3, examIndex));
        f.gear[5] = d == null ? 30 : d.hardAmuletId;
        return f;
    }

    public static Fighter arenaOpponent(int playerLevel, int arenaPoints, Random rng) {
        int tier = Math.min(6, arenaPoints / 100);
        int level = Math.max(1, Math.min(Profile.MAX_LEVEL, playerLevel + tier - 1 + rng.nextInt(3)));
        Fighter f = new Fighter();
        String[] names = {"Raka Angin", "Sari Bara", "Bimo Arus", "Tania Petir", "Dewi Batu",
                "Galih Daun", "Nara Kabut", "Putra Lentera"};
        f.name = names[rng.nextInt(names.length)];
        f.level = level; f.element = rng.nextInt(5); f.npc = true; f.gender = rng.nextInt(2);
        f.hairColor = new int[]{0xFF263238, 0xFF6A1B9A, 0xFFAD1457, 0xFF00695C}[rng.nextInt(4)];
        f.outfitColor = GameData.ELEMENT_COLORS[f.element];
        f.headbandColor = 0xFFFFD54F;
        f.maxHp = 130 + level * 20 + tier * 30;
        f.maxCp = 90 + level * 11;
        f.hp = f.maxHp; f.cp = f.maxCp;
        f.atk = 14 + level * 3 + tier * 2;
        f.def = 4 + level + tier;
        f.dodge = 6 + tier;
        f.skillLevels.put(f.element * 4, 2);
        if (level >= 5) f.skillLevels.put(f.element * 4 + 1, 1);
        if (level >= 12) f.skillLevels.put(f.element * 4 + 2, 1);
        f.skillLevels.put(20, 1);
        if (tier >= 2) { f.petId = rng.nextInt(6); f.petLevel = Math.min(Profile.MAX_LEVEL, level); }
        int[] arenaWeapons = {10, 11, 12, 13, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45};
        f.gear[0] = arenaWeapons[rng.nextInt(arenaWeapons.length)];
        f.gear[1] = rng.nextBoolean() ? 14 + rng.nextInt(4) : 46 + rng.nextInt(8);
        f.gear[2] = 18 + rng.nextInt(4);
        f.gear[5] = 30 + rng.nextInt(4);
        return f;
    }

    public final Fighter[] f = new Fighter[2];
    /**
     * Tim Ninja v2.6.0: rekan pemain (allies) dan musuh tambahan
     * (foesExtra) di misi tim/tingkat. Kosong di PvP 1v1 dan misi biasa.
     * Aksi mereka dijalankan lewat applyTeamAction oleh UI bergantian.
     */
    public final java.util.List<Fighter> allies = new java.util.ArrayList<>();
    public final java.util.List<Fighter> foesExtra = new java.util.ArrayList<>();
    /** Petarung terakhir yang beraksi di luar f[0]/f[1] (animasi UI). */
    public Fighter lastTeamActor = null;
    public int turn;               // 0 atau 1
    public int winner = -1;        // -1 belum, 0/1 pemenang, 2 kabur (pemain 0 kabur) / seri
    public int round = 1;
    public String lastLog = "";
    public int lastEventKind = -1; // elemen efek terakhir, -2 fisik, -3 sembuh, -4 perisai
    public int lastDamage = 0;
    public int lastActor = -1;
    public int lastActionType = -1, lastActionArg = -1; // untuk animasi lokal
    public boolean lastCrit = false;
    public int lastReflectDamage = 0, lastCounterDamage = 0;
    /**
     * PvP melawan versi lama: jurus event terkunci. Host otoritatif
     * menegakkan ini; UI tamu/host menampilkan alasan terkunci.
     */
    public boolean eventSkillsAllowed = true;
    /** Batas ramuan per pertarungan (PvP v2.8.0: 5); 0 = tanpa batas. */
    public int itemLimit = 0;
    /** Mode tim PvP v2.9.0: pemain utama tumbang = tim kalah. */
    public boolean teamMode = false;
    /** Ganti Gear diizinkan (terkunci vs lawan versi lama di PvP). */
    public boolean gearSwapAllowed = true;
    private final Random rng;
    public final boolean allowRun;

    public Battle(Fighter a, Fighter b, long seed, boolean allowRun) {
        f[0] = a; f[1] = b;
        this.rng = new Random(seed);
        this.allowRun = allowRun;
        this.turn = 0;
    }

    public boolean finished() { return winner != -1; }

    /** Validasi aksi untuk petarung idx pada gilirannya. Null bila sah, pesan bila tidak. */
    public String validate(int idx, Action a) {
        if (finished()) return "Pertarungan sudah selesai.";
        if (a == null) return "Aksi tidak dikenal.";
        if (idx != turn) return "Bukan giliranmu.";
        Fighter me = f[idx];
        switch (a.type) {
            case ACT_ATTACK: case ACT_CHARGE: case ACT_DODGE: case ACT_SURRENDER:
                return null;
            case ACT_RUN:
                return allowRun ? null : "Tidak bisa kabur dari duel ini.";
            case ACT_SKILL: {
                GameData.Skill s = GameData.skill(a.arg);
                if (s == null) return "Jurus tidak dikenal.";
                if (me.skillLevel(a.arg) <= 0) return "Jurus belum dipelajari.";
                if (s.type == GameData.SKILL_PASSIVE) return "Jurus pasif tidak bisa dipakai langsung.";
                if (me.loadoutRestricted && !me.loadoutContains(a.arg))
                    return "Jurus itu tidak dibawa bertarung. Pasang dulu di menu Atur Jurus.";
                if (s.event && !eventSkillsAllowed)
                    return "Jurus event terkunci melawan versi lama. "
                            + "Minta lawan memperbarui game agar jurus mematikan bisa dipakai.";
                if (me.cooldown(a.arg) > 0) return "Jurus masih menunggu " + me.cooldown(a.arg) + " giliran.";
                if (me.chakraSealTurns > 0 && s.cpCost > 35)
                    return "Chakra tersegel " + me.chakraSealTurns
                            + " giliran: jurus di atas 35 CP terkunci.";
                if (me.cp < s.cpCost) return "Chakra tidak cukup.";
                if (s.natureCost > 0 && me.sageTurns <= 0
                        && me.nature < s.natureCost)
                    return "Energi Alam belum cukup (butuh " + s.natureCost + ").";
                return null;
            }
            case ACT_TALENT: {
                int which = a.arg >= 20 ? 2 : a.arg >= 10 ? 1 : 0;
                int node = a.arg - which * 10;
                Saga.Path path = which == 2
                        ? (me.secret2Path >= 0 ? Saga.SECRETS[me.secret2Path] : null)
                        : which == 1
                        ? (me.secretPath >= 0 ? Saga.SECRETS[me.secretPath] : null)
                        : (me.talentPath >= 0 ? Saga.TALENTS[me.talentPath] : null);
                if (path == null) return which == 2
                        ? "Talenta Rahasia kedua belum dipilih (Lv.70)."
                        : "Talenta belum dipilih di menu Talenta.";
                if (node < 0 || node >= path.nodes.length) return "Simpul talenta tidak dikenal.";
                Saga.Node nd = path.nodes[node];
                if (!nd.active) return "Simpul itu pasif, selalu aktif.";
                if (me.talentLevelKind(which, node) <= 0)
                    return "Simpul talenta belum dipelajari (butuh Poin Talenta).";
                if (me.cooldown(1000 + a.arg) > 0)
                    return "Talenta masih menunggu " + me.cooldown(1000 + a.arg) + " giliran.";
                if (me.cp < nd.cp) return "Chakra tidak cukup untuk talenta.";
                return null;
            }
            case ACT_SAGE: {
                if (me.level < 80) return "Mode Alam terbuka di Lv.80.";
                if (me.sageTurns > 0) return "Mode Alam sudah aktif.";
                if (me.nature < 100)
                    return "Energi Alam harus penuh 100 (sekarang " + me.nature + ").";
                return null;
            }
            case ACT_GEAR: {
                if (!gearSwapAllowed)
                    return "Ganti Gear terkunci melawan versi lama. "
                            + "Minta lawan memperbarui game ke v2.9.0.";
                if (me.gearSwapUsed)
                    return "Ganti Gear hanya 1x per pertarungan, sudah dipakai.";
                GameData.Item it = GameData.item(a.arg);
                if (it == null || it.consumable())
                    return "Perlengkapan itu tidak bisa diganti di pertarungan.";
                if (!me.ownedGear.contains(a.arg))
                    return "Perlengkapan itu tidak ada di tasmu.";
                if (me.level < it.reqLevel)
                    return it.name + " butuh Lv." + it.reqLevel + ".";
                int cur = it.slot == 6 ? me.backItem : me.gear[it.slot];
                if (cur == a.arg) return it.name + " sudah terpasang.";
                return null;
            }
            case ACT_ITEM: {
                GameData.Item it = GameData.item(a.arg);
                if (it == null || !it.consumable()) return "Item tidak bisa dipakai.";
                if (me.itemCount(a.arg) <= 0) return "Item habis.";
                if (itemLimit > 0 && me.itemsUsed >= itemLimit)
                    return "Batas ramuan PvP " + itemLimit + " per pertarungan tercapai.";
                return null;
            }
            default: return "Aksi tidak dikenal.";
        }
    }

    private void tickStart(Fighter me) {
        int dmg = 0;
        if (me.burnTurns > 0) { dmg += Math.max(4, me.maxHp / 18); me.burnTurns--; }
        if (me.poisonTurns > 0) { dmg += Math.max(3, me.maxHp / 24); me.poisonTurns--; }
        if (me.eventDotTurns > 0 && me.eventDotStacks > 0) {
            int dot = me.eventDotPower * me.eventDotStacks;
            dmg += dot;
            me.eventDotTurns--;
            if (me.eventDotTurns <= 0) {
                me.eventDotTurns = 0;
                me.eventDotStacks = 0;
                me.eventDotPower = 0;
            }
            lastLog += " Bara Racun membakar " + me.name + " sebesar " + dot + ".";
        }
        if (dmg > 0) {
            me.hp = Math.max(0, me.hp - dmg);
            lastLog += " " + me.name + " terkena efek berkelanjutan " + dmg + ".";
        }
        // Postur pertahanan/serangan balik berkurang di awal giliran pemilik,
        // setelah sempat menghadapi serangan lawan.
        if (me.reflectTurns > 0 && --me.reflectTurns <= 0) {
            me.reflectTurns = 0; me.reflectPercent = 0;
        }
        if (me.guardTurns > 0 && --me.guardTurns <= 0) {
            me.guardTurns = 0; me.guardPercent = 0;
        }
        if (me.counterTurns > 0 && --me.counterTurns <= 0) {
            me.counterTurns = 0; me.counterPercent = 0; me.counterDodgeBonus = 0;
        }
        if (me.shieldTurns > 0 && --me.shieldTurns <= 0) {
            me.shieldTurns = 0;
            if (me.eventShield > 0) {
                me.shield = Math.max(0, me.shield - me.eventShield);
                me.eventShield = 0;
            }
        }
        if (me.controlImmuneTurns > 0) me.controlImmuneTurns--;
        tickStatusTurns(me);
        for (Map.Entry<Integer, Integer> e : new HashMap<>(me.cooldowns).entrySet()) {
            if (e.getValue() > 0) me.cooldowns.put(e.getKey(), e.getValue() - 1);
        }
        // v2.8.0 Pemurnian atribut Air: peluang membersihkan efek buruk.
        if ((me.burnTurns > 0 || me.poisonTurns > 0 || me.blindTurns > 0
                || me.confuseTurns > 0 || me.atkDownTurns > 0
                || me.defDownTurns > 0 || me.chakraSealTurns > 0)
                && me.purifyChance > 0 && rng.nextInt(100) < me.purifyChance) {
            me.burnTurns = me.poisonTurns = me.blindTurns = 0;
            me.confuseTurns = me.atkDownTurns = me.defDownTurns = 0;
            me.chakraSealTurns = 0;
            lastLog += " " + me.name + " memurnikan efek buruk!";
        }
        // v2.8.0 regenerasi item punggung + talenta pasif.
        if (me.alive()) {
            int regenHp = 0, regenCp = 0;
            int bk = Saga.backPassiveKind(me.backItem);
            if (bk == 2 || bk == 8) regenHp += Math.max(4, me.maxHp / 40);
            if (bk == 1 || bk == 8) regenCp += 8;
            if (me.talentPath == 1) regenHp += me.talentLevels[2] * 4;
            if (me.talentPath == 3) {
                regenHp += me.talentLevels[4] * 3;
                regenCp += me.talentLevels[4] * 2;
            }
            if (me.secretPath == 3) regenHp += me.secretLevels[0] * 5;
            if (me.secret2Path == 3) regenHp += me.secret2Levels[0] * 5;
            if (regenHp > 0) me.hp = Math.min(me.maxHp, me.hp + regenHp);
            if (regenCp > 0) me.cp = Math.min(me.maxCp, me.cp + regenCp);
        }
        int chargeGain = 6 + (me.talentPath == 2 ? me.talentLevels[0] : 0);
        me.cp = Math.min(me.maxCp, me.cp + chargeGain);
        if (me.sageTurns > 0) {
            me.sageTurns--;
            if (me.sageTurns <= 0) {
                me.nature = 0;
                lastLog += " Mode Alam " + me.name + " berakhir.";
            }
        } else {
            int natureGain = 20 + (me.skillLevel(31) > 0 ? 10 : 0)
                    + (me.talentPath == 2 ? me.talentLevels[4] * 3 : 0);
            me.nature = Math.min(100, me.nature + natureGain);
        }
    }

    static void tickStatusTurns(Fighter me) {
        if (me.blindTurns > 0) me.blindTurns--;
        if (me.confuseTurns > 0) me.confuseTurns--;
        if (me.atkDownTurns > 0) me.atkDownTurns--;
        if (me.defDownTurns > 0) me.defDownTurns--;
        if (me.powerUpTurns > 0) me.powerUpTurns--;
    }

    /** Terapkan aksi; kembalikan null bila berhasil, pesan kesalahan bila ditolak. */
    public String apply(int idx, Action a) {
        return apply(idx, a, null);
    }

    /**
     * Aksi dengan target eksplisit (mode tim PvP: rekan lawan).
     * target null / pemain utama = aturan lama. Host memvalidasi target.
     */
    public String apply(int idx, Action a, Fighter target) {
        String err = validate(idx, a);
        if (err != null) return err;
        Fighter me = f[idx];
        Fighter foe = target != null && target.alive() && target != me
                ? target : f[1 - idx];
        lastActor = idx;
        lastActionType = a.type;
        lastActionArg = a.arg;
        lastDamage = 0;
        lastCrit = false;
        lastReflectDamage = 0;
        lastCounterDamage = 0;
        lastEventKind = -2;
        me.dodging = false;

        if (me.controlTurns > 0 && a.type != ACT_SURRENDER) {
            me.controlTurns--;
            me.controlImmuneTurns = 3;
            lastLog = me.name + " terkena Segel Kendali dan kehilangan giliran!";
            endTurn(idx);
            return null;
        }
        if (me.stunTurns > 0 && a.type != ACT_SURRENDER) {
            me.stunTurns--;
            lastLog = me.name + " lumpuh dan kehilangan giliran!";
            endTurn(idx);
            return null;
        }

        if (me.confuseTurns > 0 && a.type != ACT_SURRENDER
                && rng.nextInt(100) < 45) {
            me.confuseTurns--;
            int self = Math.max(1, me.atk / 2);
            self = absorbShield(me, self);
            me.hp = Math.max(0, me.hp - self);
            lastDamage = self;
            lastLog = me.name + " bingung oleh genjutsu dan menyerang dirinya "
                    + self + "!";
            if (!me.alive()) {
                winner = 1 - idx;
                lastLog += " " + me.name + " kalah!";
                return null;
            }
            endTurn(idx);
            return null;
        }

        switch (a.type) {
            case ACT_SURRENDER:
                winner = 1 - idx;
                lastLog = me.name + " menyerah.";
                return null;
            case ACT_RUN: {
                int chance = 55 + (me.level - foe.level) * 3;
                if (rng.nextInt(100) < Math.max(20, Math.min(90, chance))) {
                    winner = 2;
                    lastLog = me.name + " berhasil kabur.";
                } else {
                    lastLog = me.name + " gagal kabur!";
                    endTurn(idx);
                }
                return null;
            }
            case ACT_CHARGE: {
                int gain = 26 + me.level;
                me.cp = Math.min(me.maxCp, me.cp + gain);
                lastEventKind = -3;
                lastLog = me.name + " mengisi chakra +" + gain + ".";
                break;
            }
            case ACT_DODGE:
                me.dodging = true;
                lastLog = me.name + " bersiap menghindar.";
                break;
            case ACT_ITEM: {
                GameData.Item it = GameData.item(a.arg);
                me.itemsUsed++;
                me.items.put(a.arg, me.itemCount(a.arg) - 1);
                int healed = Math.min(it.heal, me.maxHp - me.hp);
                me.hp += healed;
                me.cp = Math.min(me.maxCp, me.cp + it.chakra);
                lastEventKind = -3;
                lastLog = me.name + " memakai " + it.name + " (HP +" + healed + ").";
                break;
            }
            case ACT_ATTACK: {
                int dmg = strike(me, foe, me.atk, -1, 1.0);
                // Serangan senjata memulihkan 5% CP (v2.8.0).
                me.cp = Math.min(me.maxCp, me.cp + Math.max(1, me.maxCp * 5 / 100));
                lastLog = dmg < 0 ? foe.name + " menghindar!" :
                        me.name + " menyerang, " + foe.name + " terkena " + dmg + ".";
                break;
            }
            case ACT_TALENT: {
                lastLog = applyTalent(me, foe, a.arg);
                break;
            }
            case ACT_GEAR: {
                lastLog = applyGearSwap(me, a.arg);
                lastEventKind = -4;
                break;
            }
            case ACT_SAGE: {
                me.sageTurns = 5;
                lastEventKind = -3;
                lastLog = me.name + " masuk MODE ALAM 5 giliran! Damage +15%, "
                        + "Jurus Alam bebas Energi Alam.";
                break;
            }
            case ACT_SKILL: {
                GameData.Skill s = GameData.skill(a.arg);
                int lv = me.skillLevel(a.arg);
                me.cp -= s.cpCost;
                if (s.natureCost > 0 && me.sageTurns <= 0) me.nature -= s.natureCost;
                if (s.cooldown > 0) me.cooldowns.put(a.arg, s.cooldown + 1);
                double scale = 1.0 + (lv - 1) * 0.18;
                lastEventKind = s.element;
                if (s.event) {
                    lastLog = applyEventSkill(me, foe, s, lv);
                } else if (s.id >= 46 && s.id <= 65) {
                    lastLog = applyNewSkill(me, foe, s, lv);
                } else if (s.type == GameData.SKILL_HEAL) {
                    int healed = (int) Math.min((s.power * scale + me.level * 2)
                            * healMul(me), me.maxHp - me.hp);
                    me.hp += healed;
                    if (a.arg == 28) me.cp = Math.min(me.maxCp, me.cp + 60);
                    lastEventKind = -3;
                    lastLog = me.name + " memakai " + s.name + ", HP +" + healed + ".";
                } else if (s.type == GameData.SKILL_SHIELD) {
                    int sh = (int) (s.power * scale + me.def * 2);
                    me.shield += sh;
                    lastEventKind = -4;
                    lastLog = me.name + " memakai " + s.name + ", perisai +" + sh + ".";
                    if (s.element == 3) { // Dinding Tanah juga menyerang kecil
                        int dmg = strike(me, foe, (int) (s.power * 0.5 * scale), s.element, 1.0);
                        if (dmg > 0) lastLog += " " + foe.name + " terkena " + dmg + ".";
                    }
                } else {
                    int base = (int) ((s.power + me.atk * 0.55) * scale);
                    int dmg = strike(me, foe, base, s.element, 1.0);
                    if (dmg < 0) {
                        lastLog = me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!";
                    } else {
                        lastLog = me.name + " memakai " + s.name + "! " + foe.name + " terkena " + dmg + ".";
                        if (s.statusKind == 1 && rng.nextInt(100) < 45) { foe.burnTurns = 3; lastLog += " Terbakar!"; }
                        if (s.statusKind == 2 && rng.nextInt(100) < 70) { foe.poisonTurns = 4; lastLog += " Teracun!"; }
                        if (s.statusKind == 3 && rng.nextInt(100) < 35) { foe.stunTurns = 1; lastLog += " Lumpuh!"; }
                    }
                }
                break;
            }
        }

        // Taijutsu v2.8.0: mengenai lawan yang masih hidup mengorbankan
        // 3% HP (Talenta Gerbang Tubuh mengurangi pengorbanan).
        if (a.type == ACT_SKILL && a.arg >= 46 && a.arg <= 51
                && foe.alive() && me.alive() && lastDamage > 0) {
            int sacrifice = Math.max(1, me.maxHp * 3 / 100);
            if (me.talentPath == 1)
                sacrifice = Math.max(0, sacrifice - me.talentLevels[0] * 4);
            if (sacrifice > 0) {
                me.hp = Math.max(1, me.hp - sacrifice);
                lastLog += " Taijutsu mengorbankan " + sacrifice + " HP.";
            }
        }
        if (lastCrit && !lastLog.contains("Kritis"))
            lastLog += " Kritis mematikan!";
        if (lastReflectDamage > 0)
            lastLog += " Pantulan cermin mengenai " + me.name + " sebesar "
                    + lastReflectDamage + ".";
        if (lastCounterDamage > 0)
            lastLog += " Serangan balik mengenai " + me.name + " sebesar "
                    + lastCounterDamage + ".";

        // Serangan hewan pendamping setelah aksi menyerang/jurus.
        if (!finished() && me.alive() && foe.alive() && me.petId >= 0 &&
                (a.type == ACT_ATTACK || a.type == ACT_SKILL) && rng.nextInt(100) < 65) {
            GameData.Pet pet = GameData.PETS[me.petId];
            int tier = me.petLevel >= 50 ? 5 : me.petLevel >= 25 ? 4 : me.petLevel >= 10 ? 3 : me.petLevel >= 5 ? 2 : 1;
            int dmg = Math.max(1, pet.power * tier / 1 + me.petLevel * 2 - foe.def / 3);
            if (tier >= 3) dmg = dmg * (2 + tier) / 4;
            // Evolusi v2.9.0: Lv.30 damage x1,6, Lv.60 x2,4 + kemampuan.
            int evoStage = V29.petStage(me.petLevel);
            dmg = dmg * V29.petStagePercent(evoStage) / 100;
            if (me.petBranch == 0) dmg = dmg * 140 / 100; // Penyerang
            if (me.petBranch == 2 && me.hp < me.maxHp * 3 / 4) {
                int healed = Math.min(me.maxHp - me.hp, 30 + me.petLevel * 3);
                me.hp += healed;
                lastLog += " " + pet.name + " menyembuhkan " + healed + " HP.";
            } else {
                dmg = absorbShield(foe, dmg);
                foe.hp = Math.max(0, foe.hp - dmg);
                lastLog += " " + V29.petName(me.petId, me.petLevel)
                        + " membantu menyerang " + dmg + ".";
                if (evoStage >= 1 && foe.alive() && rng.nextInt(100) < 30) {
                    // Kemampuan evolusi: status khas jenis hewan.
                    switch (pet.kind) {
                        case 0: case 3: foe.burnTurns = Math.max(foe.burnTurns, 2);
                            lastLog += " Terbakar api evolusi!"; break;
                        case 2: foe.poisonTurns = Math.max(foe.poisonTurns, 3);
                            lastLog += " Teracun lendir evolusi!"; break;
                        case 1: case 5: foe.blindTurns = Math.max(foe.blindTurns, 2);
                            lastLog += " Penglihatan berkabut sayap evolusi!"; break;
                        default: foe.defDownTurns = Math.max(foe.defDownTurns, 2);
                            lastLog += " Pertahanan retak hantaman evolusi!"; break;
                    }
                }
                if (evoStage >= 2 && me.alive()) {
                    int sh = 30 + me.petLevel;
                    me.shield += sh;
                    lastLog += " Aura evolusi akhir memberi perisai +" + sh + ".";
                }
            }
            if (me.petBranch == 1) { // Penjaga
                int sh = 20 + me.petLevel * 2;
                me.shield += sh;
                lastLog += " " + pet.name + " memberi perisai +" + sh + ".";
            }
        }

        if (!foe.alive() && !me.alive() && foe == f[1 - idx]) {
            winner = 2;
            lastLog += " Keduanya tumbang bersamaan, pertarungan seri!";
            return null;
        }
        if (!foe.alive() && foe == f[1 - idx]) {
            // Mode tim: pemain utama tumbang = timnya kalah, walau
            // rekan masih berdiri. PvE tim: musuh tambahan bisa maju
            // (promoteExtraFoe di UI) seperti sebelumnya.
            winner = idx;
            lastLog += " " + foe.name + " kalah!";
            return null;
        }
        if (!foe.alive()) lastLog += " " + foe.name + " tumbang!";
        if (!me.alive()) {
            winner = 1 - idx;
            lastLog += " " + me.name + " kalah!";
            return null;
        }
        endTurn(idx);
        return null;
    }


    /**
     * Jurus taijutsu (46..51) dan genjutsu (52..57) v2.6.0.
     * Efek naik nyata per level jurus (skala 18%/level seperti jurus lain,
     * durasi/persen status ikut naik terbatas).
     */
    private String applyNewSkill(Fighter me, Fighter foe, GameData.Skill s, int lv) {
        double scale = 1.0 + (lv - 1) * 0.18;
        int base = (int) ((s.power + me.atk * 0.55) * scale);
        int plv = Math.min(lv, 6);
        switch (s.id) {
            case 46: { // Pukulan gerbang: kritikal naik
                int dmg = strikeEx(me, foe, base, -1, 1.0,
                        me.critChance + 18 + plv * 3, 1.8, 0, 0);
                return dmg < 0 ? foe.name + " menghindar dari " + s.name + "!"
                        : me.name + " memakai " + s.name + "! " + foe.name
                                + " terkena " + dmg + ".";
            }
            case 47: { // Tendangan putar: tiga pukulan
                int total = 0;
                for (int i = 0; i < 3 && foe.alive(); i++) {
                    int dmg = strike(me, foe, Math.max(1, base / 3), -1, 1.0);
                    if (dmg > 0) total += dmg;
                }
                lastDamage = total;
                return total <= 0 ? foe.name + " menghindar dari semua tendangan!"
                        : me.name + " memakai " + s.name + "! Tiga tendangan mengenai "
                                + foe.name + " total " + total + ".";
            }
            case 48: { // Kuda-kuda: perisai + pengurang damage + kuat
                int sh = (int) (s.power * scale + me.def * 2);
                me.shield += sh;
                me.guardTurns = Math.max(me.guardTurns, 2 + (lv >= 5 ? 1 : 0));
                me.guardPercent = Math.max(me.guardPercent, 15 + plv * 3);
                me.powerUpTurns = Math.max(me.powerUpTurns, 2);
                lastEventKind = -4;
                return me.name + " memakai " + s.name + ", perisai +" + sh
                        + ", damage masuk -" + me.guardPercent
                        + "%, serangan menguat 2 giliran.";
            }
            case 49: { // Napas pendekar: HP + CP
                int healed = (int) Math.min((s.power * scale + me.level * 2)
                        * healMul(me), me.maxHp - me.hp);
                me.hp += healed;
                int cpGain = Math.min(me.maxCp - me.cp, 20 + plv * 5);
                me.cp += cpGain;
                lastEventKind = -3;
                return me.name + " memakai " + s.name + ", HP +" + healed
                        + ", CP +" + cpGain + ".";
            }
            case 50: { // Siku senyap: kritikal besar
                int dmg = strikeEx(me, foe, base, -1, 1.0,
                        me.critChance + 30 + plv * 4, 2.1, 0, 0);
                return dmg < 0 ? foe.name + " menghindar dari " + s.name + "!"
                        : me.name + " memakai " + s.name + "! " + foe.name
                                + " terkena " + dmg + ".";
            }
            case 51: { // Hantaman akar: retakkan pertahanan
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                if (foe.alive()) foe.defDownTurns = Math.max(foe.defDownTurns, 3);
                return me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + ", pertahanannya retak 3 giliran.";
            }
            case 52: { // Kabut mimpi: buta + serang lemah
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                if (foe.alive()) {
                    foe.blindTurns = Math.max(foe.blindTurns, 2 + (lv >= 5 ? 1 : 0));
                    foe.atkDownTurns = Math.max(foe.atkDownTurns, 2);
                }
                return me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + " dan penglihatannya berkabut.";
            }
            case 53: { // Lonceng sunyi: lumpuh
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                String log = me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + ".";
                if (foe.alive() && rng.nextInt(100) < 45 + plv * 6) {
                    foe.stunTurns = Math.max(foe.stunTurns, 1);
                    log += " " + foe.name + " lumpuh segiliran!";
                }
                return log;
            }
            case 54: { // Bunga tidur: racun + tidur
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                String log = me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + ".";
                if (foe.alive()) {
                    foe.poisonTurns = Math.max(foe.poisonTurns, 3);
                    log += " Teracun aroma bunga.";
                    if (rng.nextInt(100) < 35 + plv * 5) {
                        foe.stunTurns = Math.max(foe.stunTurns, 1);
                        log += " " + foe.name + " tertidur!";
                    }
                }
                return log;
            }
            case 55: { // Cermin kabut: perisai + pantul
                int sh = (int) (s.power * scale + me.def * 2);
                me.shield += sh;
                me.reflectTurns = Math.max(me.reflectTurns, 2 + (lv >= 5 ? 1 : 0));
                me.reflectPercent = Math.max(me.reflectPercent, 12 + plv * 4);
                lastEventKind = -4;
                return me.name + " memakai " + s.name + ", perisai +" + sh
                        + ", pantulan " + me.reflectPercent + "%.";
            }
            case 56: { // Bisikan sumur: kuras CP
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                int drained = Math.min(foe.cp, 25 + plv * 8);
                foe.cp -= drained;
                return me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + ", CP terkuras " + drained + ".";
            }
            case 57: { // Mimpi terbalik: bingung
                int dmg = strike(me, foe, base, -1, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                if (foe.alive()) foe.confuseTurns = Math.max(foe.confuseTurns, 3);
                return me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + " dan bingung 3 giliran.";
            }
            case 58: case 59: case 60: case 61: case 62: { // Jurus Terlarang
                int dmg = s.id == 60
                        ? strikeEx(me, foe, base, s.element, 1.0,
                                me.critChance + 25 + plv * 3, 2.0, 0, 0)
                        : strike(me, foe, base, s.element, 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                String log = me.name + " memakai JURUS TERLARANG " + s.name
                        + "! " + foe.name + " terkena " + dmg + ".";
                if (foe.alive()) {
                    if (s.id == 58) { foe.burnTurns = Math.max(foe.burnTurns, 3); log += " Terbakar hebat!"; }
                    if (s.id == 59) {
                        int drained = Math.min(foe.cp, 30 + plv * 8);
                        foe.cp -= drained;
                        if (rng.nextInt(100) < 40 + plv * 5) foe.stunTurns = Math.max(foe.stunTurns, 1);
                        log += " CP terkuras " + drained + ", gerak membeku!";
                    }
                    if (s.id == 60 && rng.nextInt(100) < 35 + plv * 5) {
                        foe.stunTurns = Math.max(foe.stunTurns, 1);
                        log += " Lumpuh tersambar!";
                    }
                    if (s.id == 61) {
                        foe.defDownTurns = Math.max(foe.defDownTurns, 3);
                        foe.atkDownTurns = Math.max(foe.atkDownTurns, 2);
                        log += " Pertahanan retak, serangan melemah!";
                    }
                    if (s.id == 62) {
                        int drained = Math.min(foe.cp, 20 + plv * 6);
                        foe.cp -= drained;
                        foe.blindTurns = Math.max(foe.blindTurns, 2);
                        log += " CP terkuras " + drained + ", penglihatan terpotong kabut!";
                    }
                }
                return log;
            }
            case 63: { // Jurus Alam: telapak gunung
                int dmg = strike(me, foe, base, -1, me.sageTurns > 0 ? 1.25 : 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                if (foe.alive()) foe.defDownTurns = Math.max(foe.defDownTurns, 3);
                return me.name + " memakai JURUS ALAM " + s.name + "! " + foe.name
                        + " terkena " + dmg + ", pertahanan retak.";
            }
            case 64: { // Jurus Alam: sungai penyembuh + purify
                int healed = (int) Math.min((s.power * scale + me.level * 2)
                        * healMul(me), me.maxHp - me.hp);
                me.hp += healed;
                me.burnTurns = me.poisonTurns = me.blindTurns = 0;
                me.confuseTurns = me.atkDownTurns = me.defDownTurns = 0;
                me.chakraSealTurns = 0;
                lastEventKind = -3;
                return me.name + " memakai JURUS ALAM " + s.name + ", HP +"
                        + healed + " dan efek buruk dibersihkan.";
            }
            case 65: { // Jurus Alam: badai daun
                int dmg = strike(me, foe, base, -1, me.sageTurns > 0 ? 1.25 : 1.0);
                if (dmg < 0) return foe.name + " menghindar dari " + s.name + "!";
                if (foe.alive()) {
                    foe.poisonTurns = Math.max(foe.poisonTurns, 3);
                    foe.blindTurns = Math.max(foe.blindTurns, 2);
                }
                return me.name + " memakai JURUS ALAM " + s.name + "! " + foe.name
                        + " terkena " + dmg + ", teracun dan berkabut.";
            }
            default:
                return me.name + " memakai " + s.name + ".";
        }
    }

    /**
     * Ganti Gear v2.9.0: memakai giliran, maks 1x per pertarungan.
     * Statistik langsung berubah sebesar selisih item lama/baru;
     * HP saat ini tidak bertambah (hanya maksimum), dipotong bila
     * maksimum turun di bawah HP saat ini.
     */
    private String applyGearSwap(Fighter me, int itemId) {
        GameData.Item it = GameData.item(itemId);
        int oldId = it.slot == 6 ? me.backItem : me.gear[it.slot];
        GameData.Item old = GameData.item(oldId);
        int dAtk = it.atk - (old == null ? 0 : old.atk);
        int dDef = it.def - (old == null ? 0 : old.def);
        int dHp = it.hp - (old == null ? 0 : old.hp);
        if (it.slot == 6) {
            me.dodge += Saga.backDodgeBonus(itemId) - Saga.backDodgeBonus(oldId);
            me.critChance += Saga.backCritBonus(itemId) - Saga.backCritBonus(oldId);
            me.backItem = itemId;
        } else {
            me.gear[it.slot] = itemId;
        }
        me.atk += dAtk;
        me.def += dDef;
        me.maxHp = Math.max(1, me.maxHp + dHp);
        if (me.hp > me.maxHp) me.hp = me.maxHp;
        me.gearSwapUsed = true;
        return me.name + " mengganti " + GameData.SLOTS[it.slot] + " menjadi "
                + it.name + "! Serang " + me.atk + ", Tahan " + me.def
                + ", HP maks " + me.maxHp + ".";
    }

    /** Pengali penyembuhan: atribut Air + guci punggung + Hutan Hidup. */
    double healMul(Fighter me) {
        double m = 1.0 + Math.min(50, Math.max(0, me.elemPoints[1])) / 100.0;
        if (Saga.backPassiveKind(me.backItem) == 6) m += 0.25;
        if (me.secretPath == 3) m += me.secretLevels[0] * 0.04;
        if (me.secret2Path == 3) m += me.secret2Levels[0] * 0.04;
        return m;
    }

    /** Jurus aktif Talenta: utama 0..5, rahasia 10..12, rahasia kedua 20..22. */
    private String applyTalent(Fighter me, Fighter foe, int arg) {
        int which = arg >= 20 ? 2 : arg >= 10 ? 1 : 0;
        int node = arg - which * 10;
        Saga.Path path = which == 2 ? Saga.SECRETS[me.secret2Path]
                : which == 1 ? Saga.SECRETS[me.secretPath]
                : Saga.TALENTS[me.talentPath];
        Saga.Node nd = path.nodes[node];
        int lv = me.talentLevelKind(which, node);
        me.cp -= nd.cp;
        me.cooldowns.put(1000 + arg, nd.cd + 1);
        double scale = 1.0 + (lv - 1) * 0.22;
        int key = (which > 0 ? 100 : 0)
                + (which == 2 ? me.secret2Path
                        : which == 1 ? me.secretPath : me.talentPath) * 10 + node;
        int base;
        switch (key) {
            case 1: base = (int) ((120 + me.atk * 0.7) * scale); break;
            case 3: base = (int) ((160 + me.atk * 0.8) * scale); break;
            case 5: base = (int) ((300 + me.atk) * scale); break;
            case 11: base = (int) ((140 + me.atk * 0.8) * scale); break;
            case 13: base = (int) ((70 + me.atk * 0.4) * scale); break;
            case 15: base = (int) ((380 + me.atk * 1.1) * scale); break;
            case 21: base = (int) ((110 + me.atk * 0.6) * scale); break;
            case 23: base = (int) ((150 + me.atk * 0.7) * scale); break;
            case 25: base = (int) ((200 + me.atk * 0.7 + foe.cp) * scale); break;
            case 31: base = (int) ((140 + me.atk * 0.7) * scale); break;
            case 33: base = (int) ((170 + me.atk * 0.8) * scale); break;
            case 101: base = (int) ((190 + me.atk * 0.8) * scale); break;
            case 102: base = (int) ((320 + me.atk) * scale); break;
            case 111: base = (int) ((180 + me.atk * 0.8) * scale); break;
            case 112: base = (int) ((300 + me.atk) * scale); break;
            case 121: base = (int) ((190 + me.atk * 0.8) * scale); break;
            case 122: base = (int) ((300 + me.atk) * scale); break;
            case 131: base = (int) ((180 + me.atk * 0.8) * scale); break;
            default: base = (int) ((150 + me.atk * 0.7) * scale); break;
        }
        if (key == 35 || key == 132) { // sembuh + perisai besar
            int healed = (int) Math.min((220 + lv * 40) * healMul(me),
                    me.maxHp - me.hp);
            me.hp += healed;
            int sh = 150 + lv * 35;
            me.shield += sh;
            if (key == 35) me.powerUpTurns = Math.max(me.powerUpTurns, 3);
            lastEventKind = -3;
            return me.name + " memakai TALENTA " + nd.name + ", HP +" + healed
                    + ", perisai +" + sh + ".";
        }
        int element = key == 101 || key == 102 ? 0 : key == 111 || key == 112 ? 1 : -1;
        int dmg;
        if (key == 13) { // empat tendangan
            int total = 0;
            for (int i = 0; i < 4 && foe.alive(); i++) {
                int d = strike(me, foe, Math.max(1, base / 4), -1, 1.0);
                if (d > 0) total += d;
            }
            dmg = total;
            lastDamage = total;
        } else if (key == 11 || key == 121) {
            dmg = strikeEx(me, foe, base, element, 1.0,
                    me.critChance + 30, 2.1, key == 121 ? 0.35 : 0, 0.6);
        } else {
            dmg = strike(me, foe, base, element, 1.0);
        }
        if (dmg < 0)
            return me.name + " memakai TALENTA " + nd.name + ", tetapi "
                    + foe.name + " menghindar!";
        String log = me.name + " memakai TALENTA " + nd.name + "! " + foe.name
                + " terkena " + dmg + ".";
        if (foe.alive()) {
            switch (key) {
                case 1: foe.blindTurns = Math.max(foe.blindTurns, 2); log += " Penglihatan berkabut!"; break;
                case 3:
                    foe.confuseTurns = Math.max(foe.confuseTurns, 3);
                    foe.chakraSealTurns = Math.max(foe.chakraSealTurns, 2);
                    log += " Bingung dan chakra tersegel!"; break;
                case 5:
                    if (rng.nextInt(100) < 50) { foe.stunTurns = 1; log += " Lumpuh!"; }
                    break;
                case 15: {
                    int self = Math.max(1, me.maxHp * 8 / 100);
                    me.hp = Math.max(1, me.hp - self);
                    log += " Gerbang terakhir mengorbankan " + self + " HP.";
                    break;
                }
                case 21: {
                    int drained = Math.min(foe.cp, 35 + lv * 8);
                    foe.cp -= drained;
                    log += " CP terkuras " + drained + ".";
                    break;
                }
                case 23:
                    foe.chakraSealTurns = Math.max(foe.chakraSealTurns, 3);
                    foe.blindTurns = Math.max(foe.blindTurns, 2);
                    log += " Jurus mahal tersegel!"; break;
                case 31: {
                    int healed = Math.min(me.maxHp - me.hp, dmg * 35 / 100);
                    me.hp += healed;
                    log += " Roh menyerap HP +" + healed + ".";
                    break;
                }
                case 33:
                    if (foe.controlImmuneTurns <= 0) {
                        foe.controlTurns = 1;
                        log += " Rantai roh mengunci giliran!";
                    }
                    break;
                case 101: foe.burnTurns = Math.max(foe.burnTurns, 3); log += " Terbakar lava!"; break;
                case 102:
                    foe.burnTurns = Math.max(foe.burnTurns, 3);
                    foe.eventDotStacks = Math.min(2, foe.eventDotStacks + 1);
                    foe.eventDotTurns = 3;
                    foe.eventDotPower = Math.max(8, foe.maxHp * 4 / 100);
                    log += " Bara letusan membakar bertahap!"; break;
                case 111:
                    if (rng.nextInt(100) < 55) { foe.stunTurns = 1; log += " Membeku!"; }
                    break;
                case 112:
                    foe.blindTurns = Math.max(foe.blindTurns, 2);
                    if (rng.nextInt(100) < 45) foe.stunTurns = Math.max(foe.stunTurns, 1);
                    log += " Badai es menyelimuti arena!"; break;
                case 122: foe.confuseTurns = Math.max(foe.confuseTurns, 3); log += " Seribu lentera membingungkan!"; break;
                case 131:
                    if (foe.controlImmuneTurns <= 0) {
                        foe.controlTurns = 1;
                        log += " Akar mengikat giliran!";
                    }
                    break;
                default: break;
            }
        }
        return log;
    }

    /** Semua musuh (utama + tambahan) sudah tumbang? */
    public boolean allFoesDown() {
        if (f[1].alive()) return false;
        for (Fighter e : foesExtra) if (e.alive()) return false;
        return true;
    }

    /**
     * Aksi rekan/musuh tambahan v2.6.0 di luar giliran utama f[0]/f[1].
     * Memakai strike() yang sama (hindar/kritis/poin elemen/perisai).
     * Mengatur winner bila pemain utama tumbang atau semua musuh tumbang.
     * @return log aksi.
     */
    public String applyTeamAction(Fighter me, Fighter foe, Action a) {
        lastTeamActor = me;
        lastActionType = a.type;
        lastActionArg = a.arg;
        lastDamage = 0;
        lastCrit = false;
        lastReflectDamage = 0;
        lastCounterDamage = 0;
        lastEventKind = -2;
        if (me == null || foe == null || !me.alive() || finished()) return lastLog;
        // Efek berkelanjutan + cooldown pemilik di awal aksinya.
        int dot = 0;
        if (me.burnTurns > 0) { dot += Math.max(4, me.maxHp / 18); me.burnTurns--; }
        if (me.poisonTurns > 0) { dot += Math.max(3, me.maxHp / 24); me.poisonTurns--; }
        if (dot > 0) me.hp = Math.max(0, me.hp - dot);
        tickStatusTurns(me);
        for (Map.Entry<Integer, Integer> e : new HashMap<>(me.cooldowns).entrySet())
            if (e.getValue() > 0) me.cooldowns.put(e.getKey(), e.getValue() - 1);
        me.cp = Math.min(me.maxCp, me.cp + 6);
        me.nature = Math.min(100, me.nature + 20);
        if (!me.alive()) {
            lastLog = me.name + " tumbang karena efek berkelanjutan!";
            checkTeamWinner();
            return lastLog;
        }
        if (me.stunTurns > 0 || me.controlTurns > 0) {
            if (me.stunTurns > 0) me.stunTurns--;
            if (me.controlTurns > 0) { me.controlTurns--; me.controlImmuneTurns = 3; }
            lastLog = me.name + " lumpuh dan kehilangan giliran!";
            return lastLog;
        }
        if (me.confuseTurns > 0 && rng.nextInt(100) < 45) {
            me.confuseTurns--;
            int self = absorbShield(me, Math.max(1, me.atk / 2));
            me.hp = Math.max(0, me.hp - self);
            lastDamage = self;
            lastLog = me.name + " bingung dan menyerang dirinya " + self + "!";
            checkTeamWinner();
            return lastLog;
        }
        switch (a.type) {
            case ACT_CHARGE: {
                int gain = 26 + me.level;
                me.cp = Math.min(me.maxCp, me.cp + gain);
                lastEventKind = -3;
                lastLog = me.name + " mengisi chakra +" + gain + ".";
                break;
            }
            case ACT_DODGE:
                me.dodging = true;
                lastLog = me.name + " bersiap menghindar.";
                break;
            case ACT_SKILL: {
                GameData.Skill s = GameData.skill(a.arg);
                int lv = me.skillLevel(a.arg);
                if (s == null || lv <= 0 || me.cp < s.cpCost
                        || me.cooldown(a.arg) > 0) {
                    int dmg = strike(me, foe, me.atk, -1, 1.0);
                    lastLog = dmg < 0 ? foe.name + " menghindar dari " + me.name + "!"
                            : me.name + " menyerang, " + foe.name + " terkena " + dmg + ".";
                    break;
                }
                me.cp -= s.cpCost;
                if (s.cooldown > 0) me.cooldowns.put(a.arg, s.cooldown + 1);
                double scale = 1.0 + (lv - 1) * 0.18;
                lastEventKind = s.element;
                if (s.id >= 46 && s.id <= 65) {
                    lastLog = applyNewSkill(me, foe, s, lv);
                } else if (s.type == GameData.SKILL_HEAL) {
                    int healed = (int) Math.min(s.power * scale + me.level * 2,
                            me.maxHp - me.hp);
                    me.hp += healed;
                    lastEventKind = -3;
                    lastLog = me.name + " memakai " + s.name + ", HP +" + healed + ".";
                } else if (s.type == GameData.SKILL_SHIELD) {
                    int sh = (int) (s.power * scale + me.def * 2);
                    me.shield += sh;
                    lastEventKind = -4;
                    lastLog = me.name + " memakai " + s.name + ", perisai +" + sh + ".";
                } else {
                    int base = (int) ((s.power + me.atk * 0.55) * scale);
                    int dmg = strike(me, foe, base, s.element, 1.0);
                    lastLog = dmg < 0
                            ? me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!"
                            : me.name + " memakai " + s.name + "! " + foe.name
                                    + " terkena " + dmg + ".";
                    if (dmg > 0 && s.statusKind == 1 && rng.nextInt(100) < 45) foe.burnTurns = 3;
                    if (dmg > 0 && s.statusKind == 2 && rng.nextInt(100) < 70) foe.poisonTurns = 4;
                    if (dmg > 0 && s.statusKind == 3 && rng.nextInt(100) < 35) foe.stunTurns = 1;
                }
                break;
            }
            default: {
                int dmg = strike(me, foe, me.atk, -1, 1.0);
                lastLog = dmg < 0 ? foe.name + " menghindar dari " + me.name + "!"
                        : me.name + " menyerang, " + foe.name + " terkena " + dmg + ".";
                break;
            }
        }
        if (!foe.alive()) lastLog += " " + foe.name + " tumbang!";
        if (!me.alive()) lastLog += " " + me.name + " tumbang!";
        checkTeamWinner();
        return lastLog;
    }

    private void checkTeamWinner() {
        if (finished()) return;
        if (!f[0].alive()) {
            winner = 1;
            lastLog += " " + f[0].name + " kalah!";
        } else if (teamMode ? !f[1].alive() : allFoesDown()) {
            winner = 0;
            lastLog += teamMode ? " " + f[1].name + " kalah!"
                    : " Semua musuh kalah!";
        }
    }

    /** AI untuk rekan/musuh tambahan: jurus terkuat yang bisa dipakai. */
    public Action chooseTeamAction(Fighter me, Fighter foe) {
        if (me.hp < me.maxHp * 0.3) {
            for (int id : new int[]{23, 28, 49}) {
                GameData.Skill s = GameData.skill(id);
                if (s != null && me.skillLevel(id) > 0 && me.cp >= s.cpCost
                        && me.cooldown(id) <= 0 && rng.nextInt(100) < 75)
                    return new Action(ACT_SKILL, id);
            }
        }
        int best = -1, bestPower = -1;
        for (Integer id : me.skillLevels.keySet()) {
            GameData.Skill s = GameData.skill(id);
            if (s == null || s.type == GameData.SKILL_PASSIVE || s.event) continue;
            if (me.cp < s.cpCost || me.cooldown(id) > 0) continue;
            if (s.power > bestPower) { bestPower = s.power; best = id; }
        }
        if (best >= 0 && rng.nextInt(100) < 70) return new Action(ACT_SKILL, best);
        if (me.cp < 18 && rng.nextInt(100) < 50) return new Action(ACT_CHARGE, -1);
        return new Action(ACT_ATTACK, -1);
    }

    /** Label buff/debuff aktif untuk ikon di atas petarung. */
    public static java.util.List<String> buffLabels(Fighter f) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (f.shield > 0) out.add("Perisai");
        if (f.guardTurns > 0) out.add("Kuda-kuda");
        if (f.reflectTurns > 0) out.add("Pantul");
        if (f.counterTurns > 0) out.add("Balas");
        if (f.powerUpTurns > 0) out.add("Kuat");
        if (f.dodging) out.add("Hindar");
        if (f.burnTurns > 0) out.add("Api");
        if (f.poisonTurns > 0) out.add("Racun");
        if (f.stunTurns > 0) out.add("Lumpuh");
        if (f.blindTurns > 0) out.add("Kabut");
        if (f.confuseTurns > 0) out.add("Bingung");
        if (f.atkDownTurns > 0) out.add("Lemah");
        if (f.defDownTurns > 0) out.add("Retak");
        if (f.eventDotTurns > 0) out.add("Bara x" + f.eventDotStacks);
        if (f.chakraSealTurns > 0) out.add("Segel CP");
        if (f.controlTurns > 0) out.add("Kendali");
        if (f.controlImmuneTurns > 0) out.add("Kebal");
        if (f.sageTurns > 0) out.add("Mode Alam");
        if (f.combustionTurns > 0) out.add("Bara Siap");
        return out;
    }

    /** Terapkan satu dari delapan jurus mematikan event. */
    private String applyEventSkill(Fighter me, Fighter foe, GameData.Skill s, int lv) {
        int power = Event.scaledPower(s.id, lv);
        int plv = Math.min(lv, 6); // persen dibatasi di tingkat tinggi
        int base = (int) ((s.power + me.atk * 0.55) * Event.scale(lv));
        switch (s.id) {
            case 38: { // Serangan sangat besar satu target
                int dmg = strike(me, foe, base, s.element, 1.0);
                return dmg < 0
                        ? me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!"
                        : me.name + " memakai " + s.name + "! Langit retak, "
                                + foe.name + " terkena " + dmg + ".";
            }
            case 39: { // Pertahanan: perisai + pengurang + pantulan
                int duration = lv >= 5 ? 4 : 3;
                me.shield += power;
                me.eventShield += power;
                me.shieldTurns = Math.max(me.shieldTurns, duration);
                me.reflectTurns = Math.max(me.reflectTurns, duration);
                me.reflectPercent = Math.max(me.reflectPercent, 15 + plv * 5);
                me.guardTurns = Math.max(me.guardTurns, duration);
                me.guardPercent = Math.max(me.guardPercent, 10 + plv * 5);
                lastEventKind = -4;
                return me.name + " memakai " + s.name + ", perisai +" + power
                        + " selama " + duration + " giliran, damage masuk -"
                        + me.guardPercent + "%, pantulan " + me.reflectPercent + "%.";
            }
            case 40: { // Kritikal mematikan + eksekusi HP rendah
                int dmg = strikeEx(me, foe, base, s.element, 1.0,
                        50 + plv * 5, 2.0 + plv * 0.2,
                        (15 + plv * 3) / 100.0, (40 + plv * 10) / 100.0);
                return dmg < 0
                        ? me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!"
                        : me.name + " memakai " + s.name + "! " + foe.name
                                + " terkena " + dmg + ".";
            }
            case 41: { // Pengendali alur: kehilangan giliran + kunci jurus mahal
                int dmg = strike(me, foe, base, s.element, 1.0);
                if (dmg < 0)
                    return me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!";
                String log = me.name + " memakai " + s.name + "! " + foe.name
                        + " terkena " + dmg + ".";
                if (foe.alive() && foe.controlImmuneTurns > 0) {
                    log += " " + foe.name + " sedang kebal Segel Kendali.";
                } else if (foe.alive()) {
                    foe.controlTurns = 1;
                    foe.chakraSealTurns = Math.max(foe.chakraSealTurns, 1 + plv);
                    log += " Segel Kendali aktif: " + foe.name
                            + " akan kehilangan giliran dan jurus mahal terkunci "
                            + foe.chakraSealTurns + " giliran.";
                }
                return log;
            }
            case 42: { // Hisap kehidupan HP + CP
                int dmg = strike(me, foe, base, s.element, 1.0);
                if (dmg < 0)
                    return me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!";
                int healed = Math.min(me.maxHp - me.hp, dmg * (30 + plv * 5) / 100);
                int cpGain = Math.min(me.maxCp - me.cp, dmg * (15 + plv * 5) / 100);
                me.hp += healed;
                me.cp += cpGain;
                return me.name + " memakai " + s.name + "! " + foe.name + " terkena "
                        + dmg + ", HP pulih +" + healed + ", CP pulih +" + cpGain + ".";
            }
            case 43: { // Racun/bakar bertahap, maks 2 tumpukan
                int dmg = strike(me, foe, base, s.element, 1.0);
                if (dmg < 0)
                    return me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!";
                if (foe.alive()) {
                    foe.eventDotStacks = Math.min(2, foe.eventDotStacks + 1);
                    foe.eventDotTurns = 3;
                    foe.eventDotPower = Math.max(8, foe.maxHp * (3 + plv) / 100);
                }
                return me.name + " memakai " + s.name + "! " + foe.name + " terkena "
                        + dmg + " dan Bara Racun x" + foe.eventDotStacks
                        + " selama 3 giliran.";
            }
            case 44: { // Segel chakra: kuras CP + kunci jurus mahal
                int dmg = strike(me, foe, base, s.element, 1.0);
                if (dmg < 0)
                    return me.name + " memakai " + s.name + ", tetapi " + foe.name + " menghindar!";
                int drained = Math.min(foe.cp, 35 + plv * 10);
                foe.cp -= drained;
                if (foe.alive())
                    foe.chakraSealTurns = Math.max(foe.chakraSealTurns, 1 + plv);
                return me.name + " memakai " + s.name + "! " + foe.name + " terkena "
                        + dmg + ", CP terkuras " + drained
                        + ", jurus di atas 35 CP terkunci " + foe.chakraSealTurns
                        + " giliran.";
            }
            case 45: { // Serangan balik / hindar
                int duration = lv >= 4 ? 3 : 2;
                me.counterTurns = Math.max(me.counterTurns, duration);
                me.counterPercent = Math.max(me.counterPercent, 60 + plv * 14);
                me.counterDodgeBonus = Math.max(me.counterDodgeBonus, 40 + plv * 5);
                me.dodging = true;
                lastEventKind = -4;
                return me.name + " memakai " + s.name + ": postur cermin " + duration
                        + " giliran, hindar +" + me.counterDodgeBonus
                        + ", serangan balik " + me.counterPercent + "% Serang.";
            }
            default:
                return me.name + " memakai " + s.name + ".";
        }
    }

    /** Bersihkan semua status untuk tanding ulang PvP. */
    public static void resetForRematch(Fighter f) {
        f.hp = f.maxHp;
        f.cp = f.maxCp;
        f.shield = 0;
        f.burnTurns = f.poisonTurns = f.stunTurns = 0;
        f.eventShield = f.shieldTurns = 0;
        f.reflectTurns = f.reflectPercent = 0;
        f.guardTurns = f.guardPercent = 0;
        f.counterTurns = f.counterPercent = f.counterDodgeBonus = 0;
        f.eventDotTurns = f.eventDotStacks = f.eventDotPower = 0;
        f.chakraSealTurns = 0;
        f.controlTurns = f.controlImmuneTurns = 0;
        f.dodging = false;
        f.blindTurns = f.confuseTurns = f.atkDownTurns = 0;
        f.defDownTurns = f.powerUpTurns = 0;
        f.nature = 20;
        f.sageTurns = 0; f.combustionTurns = 0; f.itemsUsed = 0;
        f.gearSwapUsed = false;
        f.cooldowns.clear();
    }

    private int absorbShield(Fighter foe, int dmg) {
        if (foe.shield > 0) {
            int absorbed = Math.min(foe.shield, dmg);
            foe.shield -= absorbed;
            if (foe.eventShield > 0)
                foe.eventShield = Math.max(0, foe.eventShield - absorbed);
            dmg -= absorbed;
        }
        return dmg;
    }

    /** Damage langsung pantulan/balasan; tidak memicu pantulan berantai. */
    private int directDamage(Fighter target, int dmg) {
        if (dmg <= 0 || !target.alive()) return 0;
        int dealt = absorbShield(target, dmg);
        target.hp = Math.max(0, target.hp - dealt);
        return dealt;
    }

    /** @return kerusakan yang masuk, atau -1 bila menghindar. */
    private int strike(Fighter me, Fighter foe, int base, int element, double mul) {
        return strikeEx(me, foe, base, element, mul,
                Math.max(0, Math.min(60, me.critChance)), 1.6, 0.0, 0.0);
    }

    private int strikeEx(Fighter me, Fighter foe, int base, int element, double mul,
                         int critChance, double critMul,
                         double executeThreshold, double executeBonus) {
        int dodgeChance = foe.dodge + (foe.dodging ? 35 : 0)
                + (foe.counterTurns > 0 ? foe.counterDodgeBonus : 0)
                + (me.blindTurns > 0 ? 30 : 0)
                + Math.max(0, Math.min(10, (foe.agility - me.agility) / 12));
        if (rng.nextInt(100) < dodgeChance) {
            lastDamage = 0;
            // Postur cermin tetap membalas walau serangan berhasil dihindari.
            if (foe.counterTurns > 0 && me.alive()) {
                int counter = Math.max(1, foe.atk * foe.counterPercent / 100);
                lastCounterDamage = directDamage(me, counter);
            }
            return -1;
        }
        double em = GameData.elementMultiplier(element, foe.element);
        double variance = 0.88 + rng.nextDouble() * 0.24;
        boolean crit = rng.nextInt(100) < critChance;
        lastCrit = crit;
        double executeMul = 1.0;
        if (executeThreshold > 0 && foe.maxHp > 0
                && (double) foe.hp / foe.maxHp <= executeThreshold)
            executeMul = 1.0 + executeBonus;
        double atkMul = (me.atkDownTurns > 0 ? 0.72 : 1.0)
                * (me.powerUpTurns > 0 ? 1.28 : 1.0);
        double defEff = foe.def * (foe.defDownTurns > 0 ? 0.55 : 1.0);
        // Poin Elemen v2.6.0: penyerang +2%/poin elemen jurus (maks
        // +100%), bertahan -1%/poin elemen yang sama (maks -50%).
        double elemMul = 1.0;
        if (element >= 0 && element <= 4) {
            elemMul = (1.0 + Math.min(100, Math.max(0, me.elemPoints[element]) * 2) / 100.0)
                    * (1.0 - Math.min(50, Math.max(0, foe.elemPoints[element])) / 100.0);
        }
        // v2.8.0: kritikal Petir, Bara Siap Api, Mode Alam, item
        // punggung, Kulit Gunung, dan enchant pelindung.
        double critMulEff = critMul + Math.min(50, Math.max(0, me.elemPoints[2])) * 0.01;
        double sagaMul = (me.sageTurns > 0 ? 1.15 : 1.0)
                * (me.combustionTurns > 0 ? 1.30 : 1.0);
        if (element >= 0) sagaMul *= 1.0 + Saga.backDamagePercent(me.backItem) / 100.0;
        if (foe.talentPath == 1) sagaMul *= 1.0 - foe.talentLevels[4] * 0.02;
        if (element >= 0 && element == foe.enchantArmorElem)
            sagaMul *= 1.0 - foe.enchantArmorLv * 0.02;
        if (me.combustionTurns > 0) me.combustionTurns = 0;
        int dmg = (int) Math.max(1, (base * atkMul - defEff * 0.55) * em * variance * mul
                * (crit ? critMulEff : 1.0) * executeMul * elemMul * sagaMul);
        if (foe.guardTurns > 0 && foe.guardPercent > 0)
            dmg = Math.max(1, dmg * (100 - foe.guardPercent) / 100);
        int incoming = dmg;
        dmg = absorbShield(foe, dmg);
        foe.hp = Math.max(0, foe.hp - dmg);
        lastDamage = dmg;
        if (foe.reflectTurns > 0 && foe.reflectPercent > 0 && me.alive()) {
            int reflect = Math.max(1, incoming * foe.reflectPercent / 100);
            lastReflectDamage = directDamage(me, reflect);
        }
        if (foe.counterTurns > 0 && me.alive()) {
            int counter = Math.max(1, foe.atk * foe.counterPercent / 100);
            lastCounterDamage = directDamage(me, counter);
        }
        // v2.8.0 prok sesudah pukulan mengenai.
        if (dmg > 0 && me.alive()) {
            // Api: Bara Siap untuk serangan berikutnya.
            if (me.elemPoints[0] > 0
                    && rng.nextInt(1000) < me.elemPoints[0] * 4)
                me.combustionTurns = 1;
            // Tanah + item punggung + Kulit Lava: pantulan.
            int reflectPct = 0;
            if (foe.elemPoints[3] > 0
                    && rng.nextInt(1000) < foe.elemPoints[3] * 4)
                reflectPct = Math.max(reflectPct, 30);
            reflectPct = Math.max(reflectPct, Saga.backReflectPercent(foe.backItem));
            if (foe.secretPath == 0)
                reflectPct = Math.max(reflectPct, foe.secretLevels[0] * 3);
            if (foe.secret2Path == 0)
                reflectPct = Math.max(reflectPct, foe.secret2Levels[0] * 3);
            if (foe.talentPath == 0 && foe.talentLevels[4] > 0
                    && rng.nextInt(100) < foe.talentLevels[4] * 4)
                reflectPct = Math.max(reflectPct, 25);
            if (reflectPct > 0 && foe.alive()) {
                int refl = directDamage(me, Math.max(1, incoming * reflectPct / 100));
                lastReflectDamage += refl;
            }
            // Enchant senjata: damage elemen tambahan + status.
            if (me.enchantWeaponElem >= 0 && me.enchantWeaponLv > 0
                    && foe.alive()
                    && rng.nextInt(100) < 8 + me.enchantWeaponLv * 2) {
                int extra = Math.max(1, dmg * (10 + me.enchantWeaponLv * 2) / 100);
                extra = absorbShield(foe, extra);
                foe.hp = Math.max(0, foe.hp - extra);
                lastDamage += extra;
                dmg += extra;
                switch (me.enchantWeaponElem) {
                    case 0: foe.burnTurns = Math.max(foe.burnTurns, 2); break;
                    case 1: foe.atkDownTurns = Math.max(foe.atkDownTurns, 2); break;
                    case 2: if (rng.nextInt(100) < 30) foe.stunTurns = Math.max(foe.stunTurns, 1); break;
                    case 3: foe.defDownTurns = Math.max(foe.defDownTurns, 2); break;
                    case 4: foe.blindTurns = Math.max(foe.blindTurns, 2); break;
                    default: break;
                }
            }
            // Bisik Roh: serap HP.
            if (me.talentPath == 3 && me.talentLevels[0] > 0) {
                int healed = Math.min(me.maxHp - me.hp,
                        dmg * me.talentLevels[0] * 2 / 100);
                me.hp += healed;
            }
        }
        return dmg;
    }

    private void endTurn(int idx) {
        // Giliran tersegel yang baru selesai dihitung satu giliran segel.
        if (f[idx].chakraSealTurns > 0) f[idx].chakraSealTurns--;
        turn = 1 - idx;
        if (turn == 0) round++;
        int guard = 0;
        while (!finished() && guard++ < 4) {
            Fighter next = f[turn];
            tickStart(next);
            if (!next.alive()) {
                winner = 1 - turn;
                lastLog += " " + next.name + " kalah karena efek berkelanjutan!";
                return;
            }
            if (next.controlTurns <= 0) break;
            // Segel Kendali: musuh kehilangan giliran ini, lalu kebal
            // sementara agar tidak bisa dikunci berantai tanpa henti.
            next.controlTurns--;
            next.controlImmuneTurns = 3;
            lastLog += " " + next.name
                    + " terkena Segel Kendali dan kehilangan giliran! "
                    + f[1 - turn].name + " mengendalikan tempo pertempuran.";
            turn = 1 - turn;
            if (turn == 0) round++;
        }
    }

    /**
     * Pilihan Otomatis v2.6.0 untuk pemain: sembuh saat sekarat, jurus
     * terkuat yang sah (loadout/cooldown/CP/event), isi chakra bila
     * kering, selain itu serang. Tidak pernah kabur/menyerah.
     */
    public Action chooseAutoAction(int idx) {
        Fighter me = f[idx];
        if (me.hp < me.maxHp * 0.3) {
            for (int id : new int[]{23, 28, 49}) {
                if (validate(idx, new Action(ACT_SKILL, id)) == null)
                    return new Action(ACT_SKILL, id);
            }
            for (int itemId : new int[]{1, 95, 0, 3}) {
                if (validate(idx, new Action(ACT_ITEM, itemId)) == null)
                    return new Action(ACT_ITEM, itemId);
            }
        }
        if (validate(idx, new Action(ACT_SAGE, -1)) == null
                && rng.nextInt(100) < 80)
            return new Action(ACT_SAGE, -1);
        // Talenta aktif terkuat yang sah.
        int bestTalent = -1;
        for (int arg = 0; arg <= 22; arg++) {
            if ((arg > 5 && arg < 10) || (arg > 12 && arg < 20)) continue;
            if (validate(idx, new Action(ACT_TALENT, arg)) == null)
                bestTalent = arg;
        }
        if (bestTalent >= 0 && rng.nextInt(100) < 45)
            return new Action(ACT_TALENT, bestTalent);
        int best = -1, bestPower = -1;
        for (Integer id : me.skillLevels.keySet()) {
            GameData.Skill s = GameData.skill(id);
            if (s == null || s.type == GameData.SKILL_PASSIVE) continue;
            if (validate(idx, new Action(ACT_SKILL, id)) != null) continue;
            int score = s.power + (s.event ? 120 : 0);
            if (score > bestPower) { bestPower = score; best = id; }
        }
        if (best >= 0 && rng.nextInt(100) < 82) return new Action(ACT_SKILL, best);
        if (me.cp < 16) return new Action(ACT_CHARGE, -1);
        return new Action(ACT_ATTACK, -1);
    }

    /** AI sederhana untuk musuh/arena. */
    public Action chooseAiAction(int idx) {
        Fighter me = f[idx], foe = f[1 - idx];
        if (me.hp < me.maxHp * 0.28) {
            for (int id : new int[]{23, 28}) {
                if (validate(idx, new Action(ACT_SKILL, id)) == null && rng.nextInt(100) < 75)
                    return new Action(ACT_SKILL, id);
            }
        }
        java.util.List<Integer> usable = new java.util.ArrayList<>();
        for (Integer id : me.skillLevels.keySet()) {
            if (validate(idx, new Action(ACT_SKILL, id)) == null) usable.add(id);
        }
        if (!usable.isEmpty() && rng.nextInt(100) < 68) {
            int best = usable.get(0);
            for (int id : usable) {
                GameData.Skill s = GameData.skill(id);
                GameData.Skill b = GameData.skill(best);
                if (s != null && b != null && s.power > b.power) best = id;
            }
            if (rng.nextInt(100) < 60) return new Action(ACT_SKILL, best);
            return new Action(ACT_SKILL, usable.get(rng.nextInt(usable.size())));
        }
        if (me.cp < 18 && rng.nextInt(100) < 55) return new Action(ACT_CHARGE, -1);
        if (foe.hp < foe.maxHp * 0.2 && rng.nextInt(100) < 25) return new Action(ACT_DODGE, -1);
        return new Action(ACT_ATTACK, -1);
    }
}
