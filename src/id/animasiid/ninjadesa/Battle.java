package id.animasiid.ninjadesa;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Mesin pertarungan bergiliran. Murni Java, dipakai PvE dan PvP (host otoritatif). */
public final class Battle {
    public static final int ACT_ATTACK = 0, ACT_SKILL = 1, ACT_CHARGE = 2, ACT_DODGE = 3,
            ACT_ITEM = 4, ACT_RUN = 5, ACT_SURRENDER = 6;

    public static final class Action {
        public final int type, arg;
        public Action(int type, int arg) { this.type = type; this.arg = arg; }
        public String encode() { return type + ":" + arg; }
        public static Action decode(String s) {
            if (s == null) return null;
            String[] p = s.split(":");
            if (p.length != 2) return null;
            try {
                int t = Integer.parseInt(p[0]), a = Integer.parseInt(p[1]);
                if (t < 0 || t > 6 || a < -1 || a > 1000) return null;
                return new Action(t, a);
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
        public boolean dodging = false;
        public boolean npc = false;
        // Tampilan lokal v2.0.0 (tidak dikirim lewat protokol PvP):
        // perlengkapan terpasang per slot dan jenis musuh misi.
        public final int[] gear = {-1, -1, -1, -1, -1, -1};
        public int enemyKind = -1; // id misi untuk gambar musuh, -1 = manusia
        /**
         * Atur Jurus v2.3.0: 6 jurus yang dibawa. Hanya ditegakkan bila
         * loadoutRestricted (pemain dari profil / lawan PvP versi baru yang
         * mengirim loadout). Musuh AI dan lawan PvP versi lama tidak
         * dibatasi agar aturan lama mereka tetap jalan.
         */
        public final int[] loadout = {-1, -1, -1, -1, -1, -1};
        public boolean loadoutRestricted = false;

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
        f.petId = p.petId; f.petLevel = p.petLevel;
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
                if (s.natureCost > 0 && me.nature < s.natureCost)
                    return "Energi Alam belum cukup (butuh " + s.natureCost + ").";
                return null;
            }
            case ACT_ITEM: {
                GameData.Item it = GameData.item(a.arg);
                if (it == null || !it.consumable()) return "Item tidak bisa dipakai.";
                if (me.itemCount(a.arg) <= 0) return "Item habis.";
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
        for (Map.Entry<Integer, Integer> e : new HashMap<>(me.cooldowns).entrySet()) {
            if (e.getValue() > 0) me.cooldowns.put(e.getKey(), e.getValue() - 1);
        }
        me.cp = Math.min(me.maxCp, me.cp + 6);
        me.nature = Math.min(100, me.nature + 20 + (me.skillLevel(31) > 0 ? 10 : 0));
    }

    /** Terapkan aksi; kembalikan null bila berhasil, pesan kesalahan bila ditolak. */
    public String apply(int idx, Action a) {
        String err = validate(idx, a);
        if (err != null) return err;
        Fighter me = f[idx], foe = f[1 - idx];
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
                lastLog = dmg < 0 ? foe.name + " menghindar!" :
                        me.name + " menyerang, " + foe.name + " terkena " + dmg + ".";
                break;
            }
            case ACT_SKILL: {
                GameData.Skill s = GameData.skill(a.arg);
                int lv = me.skillLevel(a.arg);
                me.cp -= s.cpCost;
                if (s.natureCost > 0) me.nature -= s.natureCost;
                if (s.cooldown > 0) me.cooldowns.put(a.arg, s.cooldown + 1);
                double scale = 1.0 + (lv - 1) * 0.18;
                lastEventKind = s.element;
                if (s.event) {
                    lastLog = applyEventSkill(me, foe, s, lv);
                } else if (s.type == GameData.SKILL_HEAL) {
                    int healed = (int) Math.min(s.power * scale + me.level * 2, me.maxHp - me.hp);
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
            dmg = absorbShield(foe, dmg);
            foe.hp = Math.max(0, foe.hp - dmg);
            lastLog += " " + pet.name + " membantu menyerang " + dmg + ".";
        }

        if (!foe.alive() && !me.alive()) {
            winner = 2;
            lastLog += " Keduanya tumbang bersamaan, pertarungan seri!";
            return null;
        }
        if (!foe.alive()) {
            winner = idx;
            lastLog += " " + foe.name + " kalah!";
            return null;
        }
        if (!me.alive()) {
            winner = 1 - idx;
            lastLog += " " + me.name + " kalah!";
            return null;
        }
        endTurn(idx);
        return null;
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
        f.nature = 20;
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
        return strikeEx(me, foe, base, element, mul, 12, 1.6, 0.0, 0.0);
    }

    private int strikeEx(Fighter me, Fighter foe, int base, int element, double mul,
                         int critChance, double critMul,
                         double executeThreshold, double executeBonus) {
        int dodgeChance = foe.dodge + (foe.dodging ? 35 : 0)
                + (foe.counterTurns > 0 ? foe.counterDodgeBonus : 0);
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
        int dmg = (int) Math.max(1, (base - foe.def * 0.55) * em * variance * mul
                * (crit ? critMul : 1.0) * executeMul);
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
