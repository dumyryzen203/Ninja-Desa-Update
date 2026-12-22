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
        public int nature = 20; // Energi Alam 0..100, terisi tiap giliran
        public boolean dodging = false;
        public boolean npc = false;
        // Tampilan lokal v2.0.0 (tidak dikirim lewat protokol PvP):
        // perlengkapan terpasang per slot dan jenis musuh misi.
        public final int[] gear = {-1, -1, -1, -1, -1, -1};
        public int enemyKind = -1; // id misi untuk gambar musuh, -1 = manusia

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

    /** Boss penguji ujian pangkat: lebih kuat dari bos misi biasa setingkat. */
    public static Fighter enemyForExam(int examIndex, int difficulty) {
        Exam.Def d = Exam.def(examIndex);
        Fighter f = new Fighter();
        int lv = d == null ? 20 : d.gateLevel;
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
                if (me.cooldown(a.arg) > 0) return "Jurus masih menunggu " + me.cooldown(a.arg) + " giliran.";
                if (me.cp < s.cpCost) return "Chakra tidak cukup.";
                if ((a.arg == 28 || a.arg == 29) && me.nature < 50)
                    return "Energi Alam belum cukup (butuh 50).";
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
        if (dmg > 0) {
            me.hp = Math.max(0, me.hp - dmg);
            lastLog += " " + me.name + " terkena efek berkelanjutan " + dmg + ".";
        }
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
        lastEventKind = -2;
        me.dodging = false;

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
                if (a.arg == 28 || a.arg == 29) me.nature -= 50;
                if (s.cooldown > 0) me.cooldowns.put(a.arg, s.cooldown + 1);
                double scale = 1.0 + (lv - 1) * 0.18;
                lastEventKind = s.element;
                if (s.type == GameData.SKILL_HEAL) {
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

        // Serangan hewan pendamping setelah aksi menyerang/jurus.
        if (!finished() && foe.alive() && me.petId >= 0 &&
                (a.type == ACT_ATTACK || a.type == ACT_SKILL) && rng.nextInt(100) < 65) {
            GameData.Pet pet = GameData.PETS[me.petId];
            int tier = me.petLevel >= 50 ? 5 : me.petLevel >= 25 ? 4 : me.petLevel >= 10 ? 3 : me.petLevel >= 5 ? 2 : 1;
            int dmg = Math.max(1, pet.power * tier / 1 + me.petLevel * 2 - foe.def / 3);
            if (tier >= 3) dmg = dmg * (2 + tier) / 4;
            dmg = absorbShield(foe, dmg);
            foe.hp = Math.max(0, foe.hp - dmg);
            lastLog += " " + pet.name + " membantu menyerang " + dmg + ".";
        }

        if (!foe.alive()) {
            winner = idx;
            lastLog += " " + foe.name + " kalah!";
            return null;
        }
        if (!me.alive()) {
            winner = 1 - idx;
            return null;
        }
        endTurn(idx);
        return null;
    }

    private int absorbShield(Fighter foe, int dmg) {
        if (foe.shield > 0) {
            int absorbed = Math.min(foe.shield, dmg);
            foe.shield -= absorbed;
            dmg -= absorbed;
        }
        return dmg;
    }

    /** @return kerusakan yang masuk, atau -1 bila menghindar. */
    private int strike(Fighter me, Fighter foe, int base, int element, double mul) {
        int dodgeChance = foe.dodge + (foe.dodging ? 35 : 0);
        if (rng.nextInt(100) < dodgeChance) { lastDamage = 0; return -1; }
        double em = GameData.elementMultiplier(element, foe.element);
        double variance = 0.88 + rng.nextDouble() * 0.24;
        boolean crit = rng.nextInt(100) < 12;
        int dmg = (int) Math.max(1, (base - foe.def * 0.55) * em * variance * mul * (crit ? 1.6 : 1.0));
        dmg = absorbShield(foe, dmg);
        foe.hp = Math.max(0, foe.hp - dmg);
        lastDamage = dmg;
        if (crit) lastLog = "Kritis! ";
        return dmg;
    }

    private void endTurn(int idx) {
        turn = 1 - idx;
        if (turn == 0) round++;
        Fighter next = f[turn];
        tickStart(next);
        if (!next.alive()) {
            winner = 1 - turn;
            lastLog += " " + next.name + " kalah karena efek berkelanjutan!";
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
