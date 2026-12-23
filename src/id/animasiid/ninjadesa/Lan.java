package id.animasiid.ninjadesa;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * PvP WiFi LAN 1v1. Host otoritatif: tamu hanya mengirim aksi,
 * host memvalidasi dan menyiarkan state hasil. Murni java.net agar
 * bisa diuji loopback di desktop.
 */
public final class Lan {
    private Lan() {}
    public static final int TCP_PORT = 47474;
    public static final int UDP_PORT = 47475;
    public static final int MAX_LINE = 8192;
    public static volatile long TURN_MS = 30_000;
    public static volatile long RECONNECT_MS = 30_000;
    // Chat PvP: batas panjang dan jeda minimum anti-spam (ms).
    public static final int CHAT_MAX = 120;
    public static volatile long CHAT_MIN_INTERVAL_MS = 700;
    public static final String[] QUICK_CHAT = {
        "Halo!", "Semangat!", "Jurus bagus!", "Ayo tanding ulang", "Hampir saja!", ":-)"
    };

    /**
     * Bersihkan pesan chat: buang karakter kontrol, rapikan spasi tepi.
     * @return teks bersih, atau null bila kosong / lebih dari CHAT_MAX karakter.
     */
    public static String sanitizeChat(String raw) {
        if (raw == null) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch < 0x20 || ch == 0x7f) continue; // karakter kontrol dibuang
            b.append(ch);
        }
        String t = b.toString().trim();
        if (t.isEmpty() || t.length() > CHAT_MAX) return null;
        return t;
    }

    // ---------- Snapshot petarung ----------
    /**
     * Snapshot dasar yang aman dibaca versi lama: level/hewan dibatasi
     * 50 dan jurus di atas id 31 tidak dimasukkan. Data sebenarnya untuk
     * lawan v2.2.0 dikirim terpisah sebagai ekstensi event1 lewat pesan
     * READY (tamu) dan LOBBY (host), yang diabaikan versi lama.
     */
    public static String encodeFighter(Battle.Fighter f) {
        StringBuilder b = new StringBuilder();
        b.append(enc(f.name)).append(';')
         .append(Math.max(1, Math.min(50, f.level))).append(';').append(f.element).append(';')
         .append(f.gender).append(';').append(f.hairColor).append(';').append(f.outfitColor).append(';')
         .append(f.headbandColor).append(';').append(f.maxHp).append(';').append(f.maxCp).append(';')
         .append(f.hp).append(';').append(f.cp).append(';').append(f.atk).append(';').append(f.def)
         .append(';').append(f.dodge).append(';').append(f.petId).append(';')
         .append(Math.max(1, Math.min(50, f.petLevel))).append(';');
        Map<Integer, Integer> legacySkills = new HashMap<>();
        for (Map.Entry<Integer, Integer> e : f.skillLevels.entrySet())
            if (e.getKey() >= 0 && e.getKey() <= 31) legacySkills.put(e.getKey(), e.getValue());
        if (legacySkills.isEmpty()) legacySkills.put(20, 1);
        Map<Integer, Integer> legacyItems = new HashMap<>();
        for (Map.Entry<Integer, Integer> e : f.items.entrySet())
            if (e.getKey() >= 0 && e.getKey() <= 99) legacyItems.put(e.getKey(), e.getValue());
        b.append(encodeMap(legacySkills)).append(';').append(encodeMap(legacyItems));
        return b.toString();
    }

    /** Ekstensi v2.2.0: level/hewan sebenarnya, semua jurus, item, perlengkapan. */
    public static String encodeFighterExt(Battle.Fighter f) {
        StringBuilder gear = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            if (i > 0) gear.append('/');
            gear.append(f.gear[i]);
        }
        return "x1," + f.level + "," + f.petLevel + ","
                + encodeMap(f.skillLevels).replace(',', '/') + ","
                + encodeMap(f.items).replace(',', '/') + "," + gear;
    }

    /** Terapkan ekstensi v2.2.0 ke snapshot dasar. Abaikan bila rusak. */
    public static boolean applyFighterExt(Battle.Fighter f, String ext) {
        if (f == null || ext == null || ext.isEmpty() || ext.length() > 3000) return false;
        try {
            String[] p = ext.split(",", -1);
            if (p.length != 6 || !"x1".equals(p[0])) return false;
            int level = range(parse(p[1]), 1, Profile.MAX_LEVEL);
            int petLevel = range(parse(p[2]), 1, Profile.MAX_LEVEL);
            Map<Integer, Integer> skills = new HashMap<>();
            Map<Integer, Integer> items = new HashMap<>();
            decodeMap(p[3].replace("/", ","), skills, 0, 65, 1, 10);
            decodeMap(p[4].replace('/', ','), items, 0, 199, 0, 999);
            if (skills.isEmpty()) return false;
            String[] gear = p[5].split("/", -1);
            if (gear.length != 6) return false;
            int[] gearValues = new int[6];
            for (int i = 0; i < 6; i++) gearValues[i] = range(parse(gear[i]), -1, 199);
            f.level = level;
            f.petLevel = petLevel;
            f.skillLevels.clear();
            f.skillLevels.putAll(skills);
            f.items.clear();
            f.items.putAll(items);
            System.arraycopy(gearValues, 0, f.gear, 0, 6);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Loadout Atur Jurus v2.3.0 dikirim sebagai pesan LOADOUT terpisah
     * ("LOADOUT|id/id/..."), bukan mengubah format ekstensi lama, agar
     * lawan v2.2.0 tetap bisa membaca ekstensi event dan chat. Host
     * mengumumkan dukungan dengan mengirim LOADOUT lebih dulu; tamu
     * hanya membalas LOADOUT bila host mendukung, jadi host lama tidak
     * pernah menerima pesan tak dikenal.
     */
    public static String encodeLoadout(Battle.Fighter f) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Profile.LOADOUT_SLOTS; i++) {
            if (i > 0) b.append('/');
            b.append(f.loadout[i]);
        }
        return b.toString();
    }

    /**
     * Terapkan loadout lawan dengan validasi host: hanya jurus yang
     * benar-benar dimiliki lawan, bukan pasif, tanpa dobel. Entri tidak
     * sah dikosongkan. @return false bila format rusak total.
     */
    public static boolean applyLoadout(Battle.Fighter f, String text) {
        if (f == null || text == null || text.isEmpty() || text.length() > 200) return false;
        String[] parts = text.split("/", -1);
        // Lawan lama mengirim 6 slot: slot 7-8 kosong (terkunci vs lama).
        if (parts.length != 6 && parts.length != Profile.LOADOUT_SLOTS)
            return false;
        int[] values = new int[Profile.LOADOUT_SLOTS];
        java.util.Arrays.fill(values, -1);
        try {
            for (int i = 0; i < parts.length; i++) values[i] = range(parse(parts[i]), -1, 65);
        } catch (Exception e) {
            return false;
        }
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < values.length; i++) {
            int id = values[i];
            GameData.Skill s = GameData.skill(id);
            boolean ok = id >= 0 && s != null
                    && s.type != GameData.SKILL_PASSIVE
                    && f.skillLevel(id) > 0 && seen.add(id);
            f.loadout[i] = ok ? id : -1;
        }
        f.loadoutRestricted = true;
        return true;
    }

    /** Ekstensi v2.8.0: talenta, punggung, enchant, cabang hewan, poin elemen. */
    public static String encodeV28(Battle.Fighter f) {
        StringBuilder b = new StringBuilder();
        b.append(f.talentPath).append('/').append(f.secretPath);
        for (int v : f.talentLevels) b.append('/').append(v);
        for (int v : f.secretLevels) b.append('/').append(v);
        b.append('/').append(f.backItem)
         .append('/').append(f.enchantWeaponElem).append('/').append(f.enchantWeaponLv)
         .append('/').append(f.enchantArmorElem).append('/').append(f.enchantArmorLv)
         .append('/').append(f.petBranch).append('/').append(f.purifyChance);
        for (int v : f.elemPoints) b.append('/').append(v);
        return b.toString();
    }
    public static boolean applyV28(Battle.Fighter f, String text) {
        if (f == null || text == null || text.length() > 300) return false;
        try {
            String[] p = text.split("/", -1);
            if (p.length != 23) return false;
            int[] v = new int[23];
            for (int i = 0; i < 23; i++) v[i] = parse(p[i]);
            f.talentPath = range(v[0], -1, Saga.TALENTS.length - 1);
            f.secretPath = range(v[1], -1, Saga.SECRETS.length - 1);
            for (int i = 0; i < 6; i++) f.talentLevels[i] = range(v[2 + i], 0, 10);
            for (int i = 0; i < 3; i++) f.secretLevels[i] = range(v[8 + i], 0, 10);
            GameData.Item back = GameData.item(v[11]);
            f.backItem = back != null && back.slot == 6 ? v[11] : -1;
            f.enchantWeaponElem = range(v[12], -1, 4);
            f.enchantWeaponLv = range(v[13], 0, Saga.ENCHANT_MAX);
            f.enchantArmorElem = range(v[14], -1, 4);
            f.enchantArmorLv = range(v[15], 0, Saga.ENCHANT_MAX);
            f.petBranch = range(v[16], -1, 2);
            f.purifyChance = range(v[17], 0, 60);
            for (int i = 0; i < 5; i++) f.elemPoints[i] = range(v[18 + i], 0, 50);
            if (f.talentPath == 3 && f.talentLevels[2] > 0 && f.shield <= 0)
                f.shield += 40 + f.talentLevels[2] * 25;
            return true;
        } catch (Exception e) { return false; }
    }

    /** Data ekstensi v2.9.0 hasil baca lawan. */
    public static final class V29Data {
        public int mode = 1;
        public int[] companionIds = new int[0];
    }
    /**
     * Ekstensi v2.9.0: talenta rahasia kedua, aksesori gaya, daftar
     * perlengkapan tas (validasi Ganti Gear), rekan tim, mode tim host.
     * Hanya dikirim ke lawan yang mengumumkan dukungan V29 lebih dulu
     * (host mengumumkan; tamu membalas), jadi versi lama tidak pernah
     * menerima pesan ini dan fitur v2.9.0 terkunci melawannya.
     */
    public static String encodeV29(Battle.Fighter f, int[] companionIds,
                                   int mode) {
        StringBuilder b = new StringBuilder();
        b.append(f.secret2Path);
        for (int v : f.secret2Levels) b.append('/').append(v);
        b.append('/').append(f.styleAccessory).append('/');
        boolean first = true;
        for (int id : f.ownedGear) {
            if (!first) b.append('-');
            b.append(id); first = false;
        }
        if (first) b.append('-');
        b.append('/');
        if (companionIds == null || companionIds.length == 0) b.append('-');
        else for (int i = 0; i < companionIds.length; i++) {
            if (i > 0) b.append('-');
            b.append(companionIds[i]);
        }
        b.append('/').append(V29.sanitizeTeamMode(mode));
        return b.toString();
    }
    public static V29Data applyV29(Battle.Fighter f, String text) {
        if (f == null || text == null || text.length() > 2000) return null;
        try {
            String[] p = text.split("/", -1);
            if (p.length != 8) return null;
            int secret2 = range(parse(p[0]), -1, Saga.SECRETS.length - 1);
            int[] levels = new int[3];
            for (int i = 0; i < 3; i++) levels[i] = range(parse(p[1 + i]), 0, 10);
            int accessory = range(parse(p[4]), -1, V29.STYLES.length - 1);
            java.util.Set<Integer> gear = new java.util.HashSet<>();
            if (!"-".equals(p[5])) {
                for (String part : p[5].split("-", -1)) {
                    int id = range(parse(part), 0, 199);
                    GameData.Item it = GameData.item(id);
                    if (it != null && !it.consumable()) gear.add(id);
                }
            }
            V29Data data = new V29Data();
            if (!"-".equals(p[6])) {
                String[] ids = p[6].split("-", -1);
                if (ids.length > 2) return null;
                data.companionIds = new int[ids.length];
                for (int i = 0; i < ids.length; i++)
                    data.companionIds[i] = range(parse(ids[i]), -1,
                            Team.COMPANIONS.length - 1);
            }
            data.mode = V29.sanitizeTeamMode(parse(p[7]));
            f.secret2Path = secret2;
            System.arraycopy(levels, 0, f.secret2Levels, 0, 3);
            V29.StyleItem acc = V29.style(accessory);
            f.styleAccessory = acc != null && acc.kind == 3 ? accessory : -1;
            f.ownedGear.clear();
            f.ownedGear.addAll(gear);
            for (int id : f.gear) if (id >= 0) f.ownedGear.add(id);
            if (f.backItem >= 0) f.ownedGear.add(f.backItem);
            return data;
        } catch (Exception e) { return null; }
    }

    public static Battle.Fighter decodeFighter(String s) {
        if (s == null || s.length() > 4000) throw new IllegalArgumentException("Snapshot terlalu besar");
        String[] p = s.split(";", -1);
        if (p.length != 18) throw new IllegalArgumentException("Snapshot rusak");
        Battle.Fighter f = new Battle.Fighter();
        f.name = Profile.sanitizeName(dec(p[0]));
        f.level = range(parse(p[1]), 1, Profile.MAX_LEVEL);
        f.element = range(parse(p[2]), 0, 4);
        f.gender = range(parse(p[3]), 0, 1);
        f.hairColor = parse(p[4]); f.outfitColor = parse(p[5]); f.headbandColor = parse(p[6]);
        f.maxHp = range(parse(p[7]), 50, 20000);
        f.maxCp = range(parse(p[8]), 30, 10000);
        f.hp = range(parse(p[9]), 1, f.maxHp);
        f.cp = range(parse(p[10]), 0, f.maxCp);
        f.atk = range(parse(p[11]), 1, 2000);
        f.def = range(parse(p[12]), 0, 2000);
        f.dodge = range(parse(p[13]), 0, 60);
        f.petId = range(parse(p[14]), -1, 5);
        f.petLevel = range(parse(p[15]), 1, Profile.MAX_LEVEL);
        decodeMap(p[16], f.skillLevels, 0, 65, 1, 10);
        decodeMap(p[17], f.items, 0, 199, 0, 999);
        if (f.skillLevels.isEmpty()) throw new IllegalArgumentException("Tidak ada jurus");
        return f;
    }

    private static String encodeMap(Map<Integer, Integer> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : m.entrySet()) {
            if (b.length() > 0) b.append(',');
            b.append(e.getKey()).append(':').append(e.getValue());
        }
        return b.toString();
    }
    private static void decodeMap(String s, Map<Integer, Integer> out, int kLo, int kHi, int vLo, int vHi) {
        if (s == null || s.isEmpty()) return;
        if (s.length() > 2000) throw new IllegalArgumentException("Peta terlalu besar");
        for (String part : s.split(",")) {
            String[] kv = part.split(":");
            if (kv.length != 2) throw new IllegalArgumentException("Peta rusak");
            out.put(range(parse(kv[0]), kLo, kHi), range(parse(kv[1]), vLo, vHi));
        }
    }
    private static int parse(String s) {
        try { return Integer.parseInt(s.trim()); }
        catch (Exception e) { throw new IllegalArgumentException("Angka rusak"); }
    }
    private static int range(int v, int lo, int hi) {
        if (v < lo || v > hi) throw new IllegalArgumentException("Nilai di luar batas");
        return v;
    }
    static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }
    static String dec(String s) {
        try { return URLDecoder.decode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }

    // ---------- State pertarungan ----------
    public static final class State {
        public int turn, winner, round, eventKind, damage, actor;
        public long remainMs;
        public String log = "";
        public final int[] hp = new int[2], cp = new int[2], shield = new int[2];
        public final int[] burn = new int[2], poison = new int[2], stun = new int[2];
        public final boolean[] dodging = new boolean[2];
        public final int[] nature = new int[2];
        public final List<Map<Integer, Integer>> cooldowns = new ArrayList<>();
        public final List<Map<Integer, Integer>> items = new ArrayList<>();
        // Ekstensi status jurus event v2.2.0 (hanya bila lawan mendukung).
        public boolean hasEvent = false;
        public int actionType = -1, actionArg = -1;
        public boolean crit = false;
        public int reflectDamage = 0, counterDamage = 0;
        public final int[] eventShield = new int[2], shieldTurns = new int[2];
        public final int[] reflectTurns = new int[2], reflectPercent = new int[2];
        public final int[] guardTurns = new int[2], guardPercent = new int[2];
        public final int[] counterTurns = new int[2], counterPercent = new int[2];
        public final int[] counterDodgeBonus = new int[2];
        public final int[] eventDotTurns = new int[2], eventDotStacks = new int[2];
        public final int[] eventDotPower = new int[2];
        public final int[] chakraSealTurns = new int[2];
        public final int[] controlTurns = new int[2], controlImmuneTurns = new int[2];
        // Ekstensi v2.9.0: rekan tim + perlengkapan pemain utama.
        public boolean hasTeam = false;
        public final List<FighterSnap> allies = new ArrayList<>();
        public final List<FighterSnap> foes = new ArrayList<>();
        public final int[][] mainGear = new int[2][6];
        public final int[] mainBack = {-1, -1};
        public final boolean[] gearSwapUsed = new boolean[2];
        public final int[] mainAtk = new int[2], mainDef = new int[2];
        public final int[] mainMaxHp = new int[2];
        State() { cooldowns.add(new HashMap<>()); cooldowns.add(new HashMap<>()); items.add(new HashMap<>()); items.add(new HashMap<>()); }
    }
    /** Cuplikan keadaan satu rekan tim untuk sinkronisasi tamu. */
    public static final class FighterSnap {
        public int hp, cp, shield, burn, poison, stun, nature;
        public boolean dodging;
        public final Map<Integer, Integer> cooldowns = new HashMap<>();
        public final Map<Integer, Integer> items = new HashMap<>();
    }

    static String encodeState(Battle b, long remainMs) {
        return encodeState(b, remainMs, true);
    }

    /**
     * State dasar selalu aman untuk versi lama (cooldown jurus di atas 31
     * disaring). Ekstensi status event hanya ditambahkan bila lawan
     * mendukung event1; versi lama tidak pernah menerima bagian itu.
     */
    static String encodeState(Battle b, long remainMs, boolean includeEvent) {
        return encodeState(b, remainMs, includeEvent, false);
    }
    static String encodeState(Battle b, long remainMs, boolean includeEvent,
                              boolean includeTeam) {
        StringBuilder s = new StringBuilder();
        s.append(b.turn).append(';').append(b.winner).append(';').append(b.round).append(';')
         .append(b.lastEventKind).append(';').append(b.lastDamage).append(';').append(b.lastActor)
         .append(';').append(Math.max(0, remainMs)).append(';').append(enc(b.lastLog));
        for (int i = 0; i < 2; i++) {
            Battle.Fighter f = b.f[i];
            Map<Integer, Integer> cooldowns = new HashMap<>();
            Map<Integer, Integer> items = new HashMap<>();
            for (Map.Entry<Integer, Integer> e : f.cooldowns.entrySet())
                if (includeEvent || (e.getKey() >= 0 && e.getKey() <= 31))
                    cooldowns.put(e.getKey(), e.getValue());
            for (Map.Entry<Integer, Integer> e : f.items.entrySet())
                if (includeEvent || (e.getKey() >= 0 && e.getKey() <= 99))
                    items.put(e.getKey(), e.getValue());
            s.append('|').append(f.hp).append(',').append(f.cp).append(',').append(f.shield).append(',')
             .append(f.burnTurns).append(',').append(f.poisonTurns).append(',').append(f.stunTurns)
             .append(',').append(f.dodging ? 1 : 0).append(',').append(encodeMap(cooldowns).replace(',', '/'))
             .append(',').append(encodeMap(items).replace(',', '/')).append(',').append(f.nature);
        }
        if (includeEvent) {
            s.append("|x1,").append(b.lastActionType).append(',').append(b.lastActionArg)
             .append(',').append(b.lastCrit ? 1 : 0)
             .append(',').append(b.lastReflectDamage)
             .append(',').append(b.lastCounterDamage);
            for (int i = 0; i < 2; i++) {
                Battle.Fighter f = b.f[i];
                s.append(';').append(f.eventShield).append(',').append(f.shieldTurns)
                 .append(',').append(f.reflectTurns).append(',').append(f.reflectPercent)
                 .append(',').append(f.guardTurns).append(',').append(f.guardPercent)
                 .append(',').append(f.counterTurns).append(',').append(f.counterPercent)
                 .append(',').append(f.counterDodgeBonus)
                 .append(',').append(f.eventDotTurns).append(',').append(f.eventDotStacks)
                 .append(',').append(f.eventDotPower)
                 .append(',').append(f.chakraSealTurns)
                 .append(',').append(f.controlTurns).append(',').append(f.controlImmuneTurns);
            }
        }
        if (includeTeam) {
            // Bagian v2.9.0 hanya untuk lawan v2.9.0: keadaan rekan
            // kedua tim + perlengkapan/statistik pemain utama sesudah
            // Ganti Gear, agar layar tamu sama persis dengan host.
            s.append("|t1;");
            appendSnaps(s, b.allies);
            s.append(';');
            appendSnaps(s, b.foesExtra);
            for (int i = 0; i < 2; i++) {
                Battle.Fighter f = b.f[i];
                s.append(';');
                for (int g = 0; g < 6; g++) {
                    if (g > 0) s.append(',');
                    s.append(f.gear[g]);
                }
                s.append(',').append(f.backItem)
                 .append(',').append(f.gearSwapUsed ? 1 : 0)
                 .append(',').append(f.atk).append(',').append(f.def)
                 .append(',').append(f.maxHp);
            }
        }
        return s.toString();
    }
    private static void appendSnaps(StringBuilder s,
                                    List<Battle.Fighter> fighters) {
        if (fighters.isEmpty()) { s.append('-'); return; }
        for (int i = 0; i < fighters.size(); i++) {
            if (i > 0) s.append('~');
            Battle.Fighter f = fighters.get(i);
            s.append(f.hp).append(',').append(f.cp).append(',')
             .append(f.shield).append(',').append(f.burnTurns).append(',')
             .append(f.poisonTurns).append(',').append(f.stunTurns)
             .append(',').append(f.dodging ? 1 : 0).append(',')
             .append(encodeMap(f.cooldowns).replace(',', '/')).append(',')
             .append(encodeMap(f.items).replace(',', '/')).append(',')
             .append(f.nature);
        }
    }
    private static void decodeSnaps(String text, List<FighterSnap> out) {
        if ("-".equals(text) || text.isEmpty()) return;
        for (String part : text.split("~", -1)) {
            String[] p = part.split(",", -1);
            if (p.length != 10) throw new IllegalArgumentException("Rekan rusak");
            FighterSnap snap = new FighterSnap();
            snap.hp = range(parse(p[0]), 0, 20000);
            snap.cp = range(parse(p[1]), 0, 10000);
            snap.shield = range(parse(p[2]), 0, 20000);
            snap.burn = range(parse(p[3]), 0, 20);
            snap.poison = range(parse(p[4]), 0, 20);
            snap.stun = range(parse(p[5]), 0, 20);
            snap.dodging = parse(p[6]) != 0;
            decodeMap(p[7].replace("/", ","), snap.cooldowns, 0, 1022, 0, 20);
            decodeMap(p[8].replace('/', ','), snap.items, 0, 199, 0, 999);
            snap.nature = range(parse(p[9]), 0, 100);
            out.add(snap);
        }
        if (out.size() > 2) throw new IllegalArgumentException("Rekan berlebih");
    }

    public static State decodeState(String s) {
        if (s == null || s.length() > MAX_LINE) throw new IllegalArgumentException("State terlalu besar");
        String[] parts = s.split("\\|", -1);
        if (parts.length < 3 || parts.length > 5)
            throw new IllegalArgumentException("State rusak");
        String[] h = parts[0].split(";", -1);
        if (h.length != 8) throw new IllegalArgumentException("State rusak");
        State st = new State();
        st.turn = range(parse(h[0]), 0, 1);
        st.winner = range(parse(h[1]), -1, 2);
        st.round = range(parse(h[2]), 1, 10000);
        st.eventKind = range(parse(h[3]), -4, 4);
        st.damage = range(parse(h[4]), 0, 100000);
        st.actor = range(parse(h[5]), -1, 1);
        st.remainMs = Math.max(0, Math.min(120000, Long.parseLong(h[6].trim())));
        st.log = dec(h[7]);
        if (st.log.length() > 500) st.log = st.log.substring(0, 500);
        for (int i = 0; i < 2; i++) {
            String[] p = parts[1 + i].split(",", -1);
            if (p.length != 10) throw new IllegalArgumentException("State petarung rusak");
            st.hp[i] = range(parse(p[0]), 0, 20000);
            st.cp[i] = range(parse(p[1]), 0, 10000);
            st.shield[i] = range(parse(p[2]), 0, 20000);
            st.burn[i] = range(parse(p[3]), 0, 20);
            st.poison[i] = range(parse(p[4]), 0, 20);
            st.stun[i] = range(parse(p[5]), 0, 20);
            st.dodging[i] = parse(p[6]) != 0;
            decodeMap(p[7].replace("/", ","), st.cooldowns.get(i), 0, 1022, 0, 20);
            decodeMap(p[8].replace('/', ','), st.items.get(i), 0, 199, 0, 999);
            st.nature[i] = range(parse(p[9]), 0, 100);
        }
        if (parts.length >= 4 && parts[3].startsWith("x1")) {
            String[] ext = parts[3].split(";", -1);
            if (ext.length != 3) throw new IllegalArgumentException("Ekstensi state rusak");
            String[] hExt = ext[0].split(",", -1);
            if (hExt.length != 6 || !"x1".equals(hExt[0]))
                throw new IllegalArgumentException("Ekstensi state rusak");
            st.hasEvent = true;
            st.actionType = range(parse(hExt[1]), -1, 9);
            st.actionArg = range(parse(hExt[2]), -1, 1000);
            st.crit = parse(hExt[3]) != 0;
            st.reflectDamage = range(parse(hExt[4]), 0, 100000);
            st.counterDamage = range(parse(hExt[5]), 0, 100000);
            for (int i = 0; i < 2; i++) {
                String[] p = ext[1 + i].split(",", -1);
                if (p.length != 15) throw new IllegalArgumentException("Status event rusak");
                st.eventShield[i] = range(parse(p[0]), 0, 20000);
                st.shieldTurns[i] = range(parse(p[1]), 0, 20);
                st.reflectTurns[i] = range(parse(p[2]), 0, 20);
                st.reflectPercent[i] = range(parse(p[3]), 0, 100);
                st.guardTurns[i] = range(parse(p[4]), 0, 20);
                st.guardPercent[i] = range(parse(p[5]), 0, 100);
                st.counterTurns[i] = range(parse(p[6]), 0, 20);
                st.counterPercent[i] = range(parse(p[7]), 0, 300);
                st.counterDodgeBonus[i] = range(parse(p[8]), 0, 100);
                st.eventDotTurns[i] = range(parse(p[9]), 0, 20);
                st.eventDotStacks[i] = range(parse(p[10]), 0, 2);
                st.eventDotPower[i] = range(parse(p[11]), 0, 20000);
                st.chakraSealTurns[i] = range(parse(p[12]), 0, 20);
                st.controlTurns[i] = range(parse(p[13]), 0, 20);
                st.controlImmuneTurns[i] = range(parse(p[14]), 0, 20);
            }
        }
        for (int pi = 3; pi < parts.length; pi++) {
            if (!parts[pi].startsWith("t1;")) continue;
            String[] team = parts[pi].split(";", -1);
            if (team.length != 5)
                throw new IllegalArgumentException("State tim rusak");
            st.hasTeam = true;
            decodeSnaps(team[1], st.allies);
            decodeSnaps(team[2], st.foes);
            for (int i = 0; i < 2; i++) {
                String[] g = team[3 + i].split(",", -1);
                if (g.length != 11)
                    throw new IllegalArgumentException("Gear state rusak");
                for (int k = 0; k < 6; k++)
                    st.mainGear[i][k] = range(parse(g[k]), -1, 199);
                st.mainBack[i] = range(parse(g[6]), -1, 199);
                st.gearSwapUsed[i] = parse(g[7]) != 0;
                st.mainAtk[i] = range(parse(g[8]), 0, 3000);
                st.mainDef[i] = range(parse(g[9]), 0, 3000);
                st.mainMaxHp[i] = range(parse(g[10]), 1, 30000);
            }
        }
        return st;
    }

    /** Terapkan state lengkap termasuk rekan tim + gear (v2.9.0). */
    public static void applyStateTo(Battle battle, State st) {
        applyStateTo(battle.f, st);
        if (!st.hasTeam) return;
        applySnaps(battle.allies, st.allies);
        applySnaps(battle.foesExtra, st.foes);
        for (int i = 0; i < 2; i++) {
            System.arraycopy(st.mainGear[i], 0, battle.f[i].gear, 0, 6);
            battle.f[i].backItem = st.mainBack[i];
            battle.f[i].gearSwapUsed = st.gearSwapUsed[i];
            battle.f[i].atk = st.mainAtk[i];
            battle.f[i].def = st.mainDef[i];
            battle.f[i].maxHp = st.mainMaxHp[i];
            if (battle.f[i].hp > battle.f[i].maxHp)
                battle.f[i].hp = battle.f[i].maxHp;
        }
    }
    private static void applySnaps(List<Battle.Fighter> fighters,
                                   List<FighterSnap> snaps) {
        for (int i = 0; i < fighters.size() && i < snaps.size(); i++) {
            Battle.Fighter f = fighters.get(i);
            FighterSnap snap = snaps.get(i);
            f.hp = Math.min(f.maxHp, snap.hp);
            f.cp = Math.min(f.maxCp, snap.cp);
            f.shield = snap.shield;
            f.burnTurns = snap.burn; f.poisonTurns = snap.poison;
            f.stunTurns = snap.stun; f.dodging = snap.dodging;
            f.nature = snap.nature;
            f.cooldowns.clear(); f.cooldowns.putAll(snap.cooldowns);
            f.items.clear(); f.items.putAll(snap.items);
        }
    }

    public static void applyStateTo(Battle.Fighter[] fighters, State st) {
        for (int i = 0; i < 2; i++) {
            Battle.Fighter f = fighters[i];
            f.hp = Math.min(f.maxHp, st.hp[i]);
            f.cp = Math.min(f.maxCp, st.cp[i]);
            f.shield = st.shield[i];
            f.burnTurns = st.burn[i]; f.poisonTurns = st.poison[i]; f.stunTurns = st.stun[i];
            f.dodging = st.dodging[i];
            f.nature = st.nature[i];
            f.cooldowns.clear(); f.cooldowns.putAll(st.cooldowns.get(i));
            f.items.clear(); f.items.putAll(st.items.get(i));
            if (st.hasEvent) {
                f.eventShield = st.eventShield[i]; f.shieldTurns = st.shieldTurns[i];
                f.reflectTurns = st.reflectTurns[i]; f.reflectPercent = st.reflectPercent[i];
                f.guardTurns = st.guardTurns[i]; f.guardPercent = st.guardPercent[i];
                f.counterTurns = st.counterTurns[i]; f.counterPercent = st.counterPercent[i];
                f.counterDodgeBonus = st.counterDodgeBonus[i];
                f.eventDotTurns = st.eventDotTurns[i]; f.eventDotStacks = st.eventDotStacks[i];
                f.eventDotPower = st.eventDotPower[i];
                f.chakraSealTurns = st.chakraSealTurns[i];
                f.controlTurns = st.controlTurns[i];
                f.controlImmuneTurns = st.controlImmuneTurns[i];
            }
        }
    }

    // ---------- Penemuan ruangan (UDP) ----------
    public static final class Room {
        public final String ip, hostName;
        public final int port;
        Room(String ip, String hostName, int port) { this.ip = ip; this.hostName = hostName; this.port = port; }
    }

    /** Penjawab discovery di sisi host. Tutup dengan close(). */
    public static final class DiscoveryResponder implements Runnable {
        private final String hostName;
        private final int tcpPort, udpPort;
        private volatile boolean running = true;
        private DatagramSocket socket;
        public DiscoveryResponder(String hostName, int tcpPort, int udpPort) {
            this.hostName = hostName; this.tcpPort = tcpPort; this.udpPort = udpPort;
        }
        public void run() {
            try {
                socket = new DatagramSocket(udpPort);
                socket.setBroadcast(true);
                byte[] buf = new byte[256];
                while (running) {
                    DatagramPacket in = new DatagramPacket(buf, buf.length);
                    socket.receive(in);
                    String msg = new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8);
                    if (!"NDQ1".equals(msg.trim())) continue;
                    String reply = "NDR1|" + enc(hostName) + "|" + tcpPort;
                    byte[] out = reply.getBytes(StandardCharsets.UTF_8);
                    socket.send(new DatagramPacket(out, out.length, in.getAddress(), in.getPort()));
                }
            } catch (Exception ignored) {
                // Port sibuk / ditutup: discovery mati, IP manual tetap bisa.
            }
        }
        public void close() {
            running = false;
            if (socket != null) socket.close();
        }
    }

    /** Cari ruangan: broadcast + (opsional) alamat langsung untuk uji loopback. */
    public static List<Room> discover(int udpPort, int waitMs, String directIp) {
        Map<String, Room> found = new HashMap<>();
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(300);
            byte[] q = "NDQ1".getBytes(StandardCharsets.UTF_8);
            try {
                socket.send(new DatagramPacket(q, q.length,
                        InetAddress.getByName("255.255.255.255"), udpPort));
            } catch (Exception ignored) {}
            if (directIp != null) {
                try {
                    socket.send(new DatagramPacket(q, q.length,
                            InetAddress.getByName(directIp), udpPort));
                } catch (Exception ignored) {}
            }
            long end = System.currentTimeMillis() + waitMs;
            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < end) {
                try {
                    DatagramPacket in = new DatagramPacket(buf, buf.length);
                    socket.receive(in);
                    String msg = new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8);
                    String[] p = msg.split("\\|", -1);
                    if (p.length == 3 && "NDR1".equals(p[0])) {
                        int port = parse(p[2]);
                        if (port > 0 && port < 65536) {
                            String ip = in.getAddress().getHostAddress();
                            found.put(ip + ":" + port, new Room(ip, Profile.sanitizeName(dec(p[1])), port));
                        }
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
        } finally {
            if (socket != null) socket.close();
        }
        return new ArrayList<>(found.values());
    }

    // ---------- Sesi PvP ----------
    public interface Callback {
        void onStatus(String msg);
        void onLobby(String guestName, boolean hostReady, boolean guestReady);
        void onBattleStart(int myIndex, Battle.Fighter me, Battle.Fighter foe);
        /** Mode tim v2.9.0: allies = rekan sisi 0, foes = rekan sisi 1. */
        default void onBattleStartTeam(int myIndex, Battle.Fighter me,
                                       Battle.Fighter foe,
                                       List<Battle.Fighter> allies,
                                       List<Battle.Fighter> foes, int mode) {
            onBattleStart(myIndex, me, foe);
        }
        void onState(State state);
        void onError(String msg);
        void onDisconnected(String msg, boolean iWinByDisconnect);
        void onRematchRequest();
        void onChat(String sender, String text);
    }

    public static final class Session {
        private final Callback cb;
        private final boolean host;
        private final Profile myProfile;
        private final String code;
        private final int port;
        private volatile boolean closed = false;
        private ServerSocket server;
        private Socket socket;
        private Runnable transportCloser;
        private BufferedReader in;
        private BufferedWriter out;
        private final Object writeLock = new Object();
        private final Object battleLock = new Object();

        private Battle battle;
        private Battle.Fighter myFighter, foeFighter;
        private boolean myReady = false, foeReady = false;
        private String foeName = "";
        private String token = "";
        private String hostIp = "";
        private volatile long turnDeadline = 0;
        private volatile long guestGoneSince = 0;
        private boolean rematchMine = false, rematchFoe = false;
        private volatile boolean peerChat = false; // lawan mendukung chat (versi >= 1.1.0)
        private volatile boolean peerEvent = false; // lawan mendukung jurus event v2.2.0
        private volatile boolean peerLoadout = false; // lawan mendukung Atur Jurus v2.3.0
        private volatile String peerLoadoutText = "";
        private volatile boolean peerV28 = false; // lawan mendukung v2.8.0
        private volatile String peerV28Text = "";
        private volatile boolean peerV29 = false; // lawan mendukung v2.9.0
        private volatile String peerV29Text = "";
        private volatile int[] peerCompanionIds = new int[0];
        private volatile int teamMode = 1; // host memilih, tamu mengikuti
        private volatile boolean noReconnect = false; // transport Bluetooth
        private volatile long guestJoinedAt = 0;
        private volatile String peerExt = "";
        private volatile String localExt = "";
        private volatile long lastMyChatAt = 0, lastGuestChatAt = 0;
        private boolean resultReported = false;
        private DiscoveryResponder responder;
        private Thread timerThread;

        private Session(Callback cb, boolean host, Profile profile, String code, int port) {
            this.cb = cb; this.host = host; this.myProfile = profile; this.code = code; this.port = port;
        }

        public static Session host(Callback cb, Profile profile, String code,
                                   int port, int mode) {
            Session s = new Session(cb, true, profile, code, port);
            s.teamMode = V29.sanitizeTeamMode(mode);
            s.token = UUID.randomUUID().toString();
            Thread t = new Thread(s::hostLoop, "nd-host");
            t.setDaemon(true); t.start();
            s.startTimer();
            return s;
        }
        public static Session host(Callback cb, Profile profile, String code, int port) {
            return host(cb, profile, code, port, 1);
        }

        public static Session guest(Callback cb, Profile profile, String ip, int port, String code) {
            Session s = new Session(cb, false, profile, code, port);
            s.hostIp = ip;
            Thread t = new Thread(s::guestConnect, "nd-guest");
            t.setDaemon(true); t.start();
            return s;
        }

        public boolean isHost() { return host; }
        public String foeName() { return foeName; }

        private String localExtension() {
            // Selalu hitung ulang: pengguna bisa mengubah Atur Jurus /
            // perlengkapan di lobi sebelum menekan Siap.
            localExt = encodeFighterExt(Battle.fromProfile(myProfile, true));
            return localExt;
        }

        private String localLoadout() {
            return encodeLoadout(Battle.fromProfile(myProfile, true));
        }
        private String localV28() {
            return encodeV28(Battle.fromProfile(myProfile, true));
        }
        private String localV29() {
            return encodeV29(Battle.fromProfile(myProfile, true),
                    V29.myCompanionIds(myProfile, teamMode), teamMode);
        }
        /** Mode tim pilihan host (1/2/3); tamu mengikuti pengumuman host. */
        public void setTeamMode(int mode) {
            if (!host) return;
            teamMode = V29.sanitizeTeamMode(mode);
            synchronized (battleLock) {
                if (battle == null && out != null) lobbyUpdate();
            }
        }
        public int teamMode() { return teamMode; }

        private void status(String m) { try { cb.onStatus(m); } catch (Exception ignored) {} }
        private void error(String m) { try { cb.onError(m); } catch (Exception ignored) {} }

        private void send(String line) {
            synchronized (writeLock) {
                if (out == null || closed) return;
                try {
                    out.write(line);
                    out.write('\n');
                    out.flush();
                } catch (IOException ignored) {}
            }
        }

        private String readLimited() throws IOException {
            StringBuilder b = new StringBuilder();
            int c;
            while ((c = in.read()) != -1) {
                if (c == '\n') return b.toString().trim();
                if (c != '\r') {
                    b.append((char) c);
                    if (b.length() > MAX_LINE) throw new IOException("Pesan terlalu besar");
                }
            }
            return b.length() == 0 ? null : b.toString().trim();
        }

        private void attach(Socket s) throws IOException {
            socket = s;
            s.setTcpNoDelay(true);
            attachStreams(s.getInputStream(), s.getOutputStream(), () -> {
                try { s.close(); } catch (Exception ignored) {}
            });
        }

        private void attachStreams(InputStream input, OutputStream output, Runnable closer) {
            transportCloser = closer;
            in = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        }

        /**
         * Sesi host/tamu di atas aliran pipa dalam satu proses.
         * Dipakai uji desktop di lingkungan yang memblokir socket;
         * protokol dan logika otoritatifnya sama persis dengan jalur socket.
         */
        public static Session hostOverStreams(Callback cb, Profile profile,
                                       String code, int mode,
                                       InputStream input, OutputStream output,
                                       Runnable closer) {
            Session s = new Session(cb, true, profile, code, TCP_PORT);
            s.teamMode = V29.sanitizeTeamMode(mode);
            s.noReconnect = true;
            s.token = UUID.randomUUID().toString();
            s.attachStreams(input, output, closer);
            s.startTimer();
            Thread t = new Thread(() -> {
                try {
                    String first = s.readLimited();
                    if (first == null) return;
                    String[] p = first.split("\\|", 4);
                    if (!"HELLO".equals(p[0]) || p.length < 3 || !code.equals(p[1])) {
                        s.send("ERROR|" + enc("Kode ruangan salah."));
                        return;
                    }
                    Battle.Fighter guestFighter = decodeFighter(p[2]);
                    s.peerChat = p.length > 3 && "chat1".equals(p[3]);
                    synchronized (s.battleLock) {
                        s.foeFighter = guestFighter;
                        s.guestJoinedAt = System.currentTimeMillis();
                        s.foeName = guestFighter.name;
                        s.send("WELCOME|" + s.token + "|" + enc(profile.name) + "|chat1");
                        s.lobbyUpdate();
                    }
                    s.readGuestLoop();
                } catch (Exception e) {
                    s.send("ERROR|" + enc("Data karakter tidak sah."));
                }
            }, "nd-host-pipe");
            t.setDaemon(true); t.start();
            return s;
        }

        static Session hostOverStreams(Callback cb, Profile profile, String code,
                                       InputStream input, OutputStream output, Runnable closer) {
            return hostOverStreams(cb, profile, code, 1, input, output, closer);
        }
        public static Session guestOverStreams(Callback cb, Profile profile,
                                        String code,
                                        InputStream input, OutputStream output,
                                        Runnable closer) {
            Session s = new Session(cb, false, profile, code, TCP_PORT);
            s.noReconnect = true;
            s.attachStreams(input, output, closer);
            Battle.Fighter me = Battle.fromProfile(profile, true);
            s.localExt = encodeFighterExt(me);
            s.send("HELLO|" + code + "|" + encodeFighter(me) + "|chat1");
            Thread t = new Thread(s::readHostLoop, "nd-guest-pipe");
            t.setDaemon(true); t.start();
            return s;
        }

        // ----- Host -----
        private void hostLoop() {
            try {
                server = new ServerSocket(port);
                responder = new DiscoveryResponder(myProfile.name, port, UDP_PORT);
                Thread rt = new Thread(responder, "nd-discovery");
                rt.setDaemon(true); rt.start();
                status("Ruangan dibuat. Kode: " + code + ". Menunggu lawan…");
                while (!closed) {
                    Socket s = server.accept();
                    Thread t = new Thread(() -> handleGuestSocket(s), "nd-guest-conn");
                    t.setDaemon(true); t.start();
                }
            } catch (Exception e) {
                if (!closed) error("Tidak bisa membuat ruangan: " + e.getMessage());
            }
        }

        private void handleGuestSocket(Socket s) {
            BufferedReader rin = null;
            try {
                s.setSoTimeout(15000);
                rin = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String first = readLimitedFrom(rin);
                if (first == null) { s.close(); return; }
                String[] p = first.split("\\|", 4);
                if ("REJOIN".equals(p[0]) && p.length >= 2) {
                    synchronized (battleLock) {
                        if (battle != null && !battle.finished() && token.equals(p[1])) {
                            attach(s);
                            s.setSoTimeout(0);
                            guestGoneSince = 0;
                            turnDeadline = System.currentTimeMillis() + TURN_MS;
                            send("LOBBY|1|1|event1|" + localExtension());
                            send("LOADOUT|" + encodeLoadout(battle.f[0]));
                            send("V28|" + encodeV28(battle.f[0]));
                            if (peerV29) send("V29|" + localV29());
                            send(startMessage());
                            broadcastState();
                            status(foeName + " tersambung kembali.");
                            readGuestLoop();
                            return;
                        }
                    }
                    writeRaw(s, "ERROR|Sesi tidak ditemukan.");
                    s.close();
                    return;
                }
                if (!"HELLO".equals(p[0]) || p.length < 3) {
                    writeRaw(s, "ERROR|Pesan tidak dikenal.");
                    s.close();
                    return;
                }
                if (!code.equals(p[1])) {
                    writeRaw(s, "ERROR|Kode ruangan salah.");
                    s.close();
                    return;
                }
                Battle.Fighter guestFighter;
                try {
                    guestFighter = decodeFighter(p[2]);
                } catch (Exception e) {
                    writeRaw(s, "ERROR|Data karakter tidak sah.");
                    s.close();
                    return;
                }
                peerChat = p.length > 3 && "chat1".equals(p[3]);
                synchronized (battleLock) {
                    if (foeFighter != null && battle == null) {
                        writeRaw(s, "ERROR|Ruangan sudah penuh.");
                        s.close();
                        return;
                    }
                    foeFighter = guestFighter;
                    guestJoinedAt = System.currentTimeMillis();
                    foeName = guestFighter.name;
                    foeReady = false;
                    attach(s);
                    s.setSoTimeout(0);
                    send("WELCOME|" + token + "|" + enc(myProfile.name) + "|chat1");
                    status(foeName + " masuk ruangan.");
                    lobbyUpdate();
                }
                readGuestLoop();
            } catch (Exception e) {
                try { s.close(); } catch (Exception ignored) {}
            }
        }

        private String readLimitedFrom(BufferedReader r) throws IOException {
            StringBuilder b = new StringBuilder();
            int c;
            while ((c = r.read()) != -1) {
                if (c == '\n') return b.toString().trim();
                if (c != '\r') {
                    b.append((char) c);
                    if (b.length() > MAX_LINE) throw new IOException("Pesan terlalu besar");
                }
            }
            return b.length() == 0 ? null : b.toString().trim();
        }

        private void writeRaw(Socket s, String line) {
            try {
                BufferedWriter w = new BufferedWriter(
                        new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
                w.write(line); w.write('\n'); w.flush();
            } catch (Exception ignored) {}
        }

        private void lobbyUpdate() {
            // Ekstensi event1 diabaikan tamu versi lama (hanya membaca
            // dua field siap), tetapi memberi tamu baru data host lengkap.
            send("LOBBY|" + (myReady ? 1 : 0) + "|" + (foeReady ? 1 : 0)
                    + "|event1|" + localExtension());
            // Pengumuman dukungan Atur Jurus; tamu lama mengabaikan pesan ini.
            send("LOADOUT|" + localLoadout());
            send("V28|" + localV28());
            // Pengumuman v2.9.0 + mode tim; tamu lama mengabaikannya,
            // tamu v2.9.0 membalas V29-nya sendiri.
            send("V29|" + localV29());
            try { cb.onLobby(foeName, myReady, foeReady); } catch (Exception ignored) {}
        }

        private void readGuestLoop() {
            try {
                String line;
                while (!closed && (line = readLimited()) != null) {
                    handleGuestMessage(line);
                }
            } catch (Exception ignored) {
            }
            onGuestGone();
        }

        private void onGuestGone() {
            if (closed) return;
            synchronized (battleLock) {
                if (battle != null && !battle.finished()) {
                    guestGoneSince = System.currentTimeMillis();
                    status("Koneksi lawan terputus. Menunggu sambung lagi 30 detik…");
                    return; // timer akan memutuskan
                }
                if (battle == null) {
                    foeFighter = null; foeName = ""; foeReady = false;
                    status("Lawan keluar. Menunggu lawan lain… Kode: " + code);
                    try { cb.onLobby("", myReady, false); } catch (Exception ignored) {}
                }
            }
        }

        private void handleGuestMessage(String line) {
            if (line.length() > MAX_LINE) return;
            String[] p = line.split("\\|", 3);
            try {
                switch (p[0]) {
                    case "READY":
                        synchronized (battleLock) {
                            // Tamu baru mengirim READY|event1|ekstensi;
                            // tamu lama hanya READY dan jurus event terkunci.
                            if (p.length > 2 && "event1".equals(p[1])) {
                                peerEvent = true;
                                peerExt = p[2];
                            }
                            // READY polos sesudah negosiasi ekstensi
                            // (mis. pemicu mulai dari V29) tidak boleh
                            // menurunkan dukungan event yang sudah
                            // terbukti pada sesi yang sama.
                            foeReady = true;
                            lobbyUpdate();
                            maybeStartBattle();
                        }
                        break;
                    case "LOADOUT":
                        // Loadout tamu versi baru; divalidasi host saat
                        // pertarungan dimulai (hanya jurus dimiliki, tanpa dobel).
                        synchronized (battleLock) {
                            peerLoadout = true;
                            peerLoadoutText = p.length > 1 ? p[1] : "";
                            // Tamu menekan Siap sebelum pengumuman loadout
                            // tiba: duel bisa sudah mulai. Terapkan ke duel
                            // berjalan hanya bila belum terbatas; perubahan
                            // loadout di tengah duel tetap berlaku duel
                            // berikutnya.
                            if (battle != null && !battle.f[1].loadoutRestricted)
                                applyLoadout(battle.f[1], peerLoadoutText);
                        }
                        break;
                    case "V28":
                        synchronized (battleLock) {
                            peerV28 = true;
                            peerV28Text = p.length > 1 ? p[1] : "";
                            if (battle != null) applyV28(battle.f[1], peerV28Text);
                        }
                        break;
                    case "V29":
                        synchronized (battleLock) {
                            peerV29 = true;
                            peerV29Text = p.length > 1 ? p[1] : "";
                            Battle.Fighter target = battle != null
                                    ? battle.f[1] : foeFighter;
                            if (target != null) {
                                V29Data data = applyV29(target, peerV29Text);
                                if (data != null)
                                    peerCompanionIds = data.companionIds;
                            }
                            maybeStartBattle();
                        }
                        break;
                    case "ACTION": {
                        Battle.Action a = p.length > 1 ? Battle.Action.decode(p[1]) : null;
                        synchronized (battleLock) {
                            if (battle == null) { send("ERROR|Pertarungan belum mulai."); break; }
                            String err = hostApply(1, a);
                            if (err != null) send("ERROR|" + enc(err));
                            else afterAction();
                        }
                        break;
                    }
                    case "CHAT": {
                        // Host memvalidasi lalu meneruskan; chat tidak menyentuh state duel.
                        String text = p.length > 1 ? sanitizeChat(dec(p[1])) : null;
                        long now = System.currentTimeMillis();
                        if (text == null) { send("ERROR|" + enc("Pesan chat tidak sah.")); break; }
                        if (now - lastGuestChatAt < CHAT_MIN_INTERVAL_MS) {
                            send("ERROR|" + enc("Chat terlalu cepat, tunggu sebentar."));
                            break;
                        }
                        lastGuestChatAt = now;
                        String sender = foeName.isEmpty() ? "Lawan" : foeName;
                        send("CHAT|" + enc(sender) + "|" + enc(text));
                        try { cb.onChat(sender, text); } catch (Exception ignored) {}
                        break;
                    }
                    case "REMATCH":
                        synchronized (battleLock) {
                            rematchFoe = true;
                            try { cb.onRematchRequest(); } catch (Exception ignored) {}
                            maybeRematch();
                        }
                        break;
                    case "BYE":
                        throw new IOException("Lawan keluar");
                    case "PING":
                        send("PONG");
                        break;
                    default:
                        send("ERROR|Pesan tidak dikenal.");
                }
            } catch (Exception e) {
                send("ERROR|Pesan tidak sah.");
            }
        }

        /** Rekan tim tervalidasi host untuk satu sisi. */
        private List<Battle.Fighter> buildCompanions(int[] ids, int mode,
                                                     int ownerLevel) {
            List<Battle.Fighter> out = new ArrayList<>();
            for (int id : V29.validateCompanions(ids, mode)) {
                Battle.Fighter ally = Team.fighterForLevel(id, ownerLevel);
                if (ally != null) out.add(ally);
            }
            return out;
        }
        private int[] companionIdsOf(List<Battle.Fighter> fighters,
                                     int[] fallbackIds, int mode) {
            // Id rekan disimpan dari daftar tervalidasi saat mulai;
            // untuk START ulang cukup kirim daftar yang sama.
            return V29.validateCompanions(fallbackIds, mode);
        }
        private int[] hostCompanionIds = new int[0];
        private int[] guestCompanionIds = new int[0];
        private int battleTeamMode = 1;

        /** Pesan START; mode tim hanya ditambah untuk lawan v2.9.0. */
        private String startMessage() {
            String base = "START|1|" + encodeFighter(battle.f[1])
                    + "|" + encodeFighter(battle.f[0]);
            if (!peerV29 || battleTeamMode <= 1) return base;
            return base + "|" + battleTeamMode
                    + "|" + joinIds(hostCompanionIds)
                    + "|" + joinIds(guestCompanionIds);
        }
        private static String joinIds(int[] ids) {
            if (ids == null || ids.length == 0) return "-";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < ids.length; i++) {
                if (i > 0) b.append('-');
                b.append(ids[i]);
            }
            return b.toString();
        }
        static int[] parseIds(String text) {
            if (text == null || "-".equals(text) || text.isEmpty())
                return new int[0];
            String[] parts = text.split("-", -1);
            int[] out = new int[Math.min(2, parts.length)];
            for (int i = 0; i < out.length; i++) {
                try { out[i] = Integer.parseInt(parts[i]); }
                catch (Exception e) { out[i] = -1; }
            }
            return out;
        }
        /**
         * Kunci fitur v2.9.0 melawan versi lama di salinan petarung
         * duel ini saja (save/loadout tersimpan tidak berubah):
         * slot jurus 7-8 kosong, rahasia kedua nonaktif, Ganti Gear
         * dan mode tim terkunci dengan penjelasan di UI.
         */
        private void lockV29Features(Battle.Fighter f) {
            f.loadout[6] = -1;
            f.loadout[7] = -1;
            f.secret2Path = -1;
            java.util.Arrays.fill(f.secret2Levels, 0);
        }

        private void maybeStartBattle() {
            if (!host || battle != null || !myReady || !foeReady || foeFighter == null) return;
            // Beri waktu negosiasi V29 selesai bila kedua pemain
            // menekan Siap sangat cepat; timer mencoba lagi tiap
            // 500 ms. Lawan lama: duel mulai sesudah jeda singkat ini.
            if (!peerV29 && guestJoinedAt > 0
                    && System.currentTimeMillis() - guestJoinedAt < 1200)
                return;
            myFighter = Battle.fromProfile(myProfile, true);
            localExt = encodeFighterExt(myFighter);
            Battle.Fighter guest = foeFighter;
            if (peerEvent) applyFighterExt(guest, peerExt);
            if (peerLoadout) applyLoadout(guest, peerLoadoutText);
            if (peerV28) applyV28(guest, peerV28Text);
            if (peerV29) {
                V29Data data = applyV29(guest, peerV29Text);
                if (data != null) peerCompanionIds = data.companionIds;
            }
            guest.hp = guest.maxHp; guest.cp = guest.maxCp;
            battle = new Battle(myFighter, guest, System.nanoTime(), false);
            battle.eventSkillsAllowed = peerEvent;
            battle.itemLimit = 5; // batas ramuan PvP v2.8.0
            battle.gearSwapAllowed = peerV29;
            battleTeamMode = peerV29 ? V29.sanitizeTeamMode(teamMode) : 1;
            if (!peerV29) {
                lockV29Features(myFighter);
                lockV29Features(guest);
                if (teamMode > 1)
                    status("Mode tim " + V29.teamModeName(teamMode)
                            + " terkunci: lawan versi lama. Duel 1v1 dimulai; "
                            + "minta lawan memperbarui ke v2.9.0.");
            }
            battle.teamMode = battleTeamMode > 1;
            hostCompanionIds = V29.myCompanionIds(myProfile, battleTeamMode);
            guestCompanionIds = V29.validateCompanions(peerCompanionIds,
                    battleTeamMode);
            if (battle.teamMode) {
                battle.allies.addAll(buildCompanions(hostCompanionIds,
                        battleTeamMode, myFighter.level));
                battle.foesExtra.addAll(buildCompanions(guestCompanionIds,
                        battleTeamMode, guest.level));
            }
            battle.lastLog = (battle.teamMode
                    ? "Duel tim " + V29.teamModeName(battleTeamMode) + " dimulai! "
                    : "Duel dimulai! ")
                    + myFighter.name + " melawan " + guest.name + ".";
            resultReported = false;
            rematchMine = rematchFoe = false;
            turnDeadline = System.currentTimeMillis() + TURN_MS;
            send(startMessage());
            try {
                cb.onBattleStartTeam(0, myFighter, guest,
                        battle.allies, battle.foesExtra, battleTeamMode);
            } catch (Exception ignored) {}
            broadcastState();
        }

        private void maybeRematch() {
            if (!host || battle == null || !battle.finished() || !rematchMine || !rematchFoe) return;
            Battle.Fighter a = battle.f[0], b = battle.f[1];
            List<Battle.Fighter> allies = battle.allies;
            List<Battle.Fighter> foes = battle.foesExtra;
            Battle.resetForRematch(a);
            Battle.resetForRematch(b);
            for (Battle.Fighter f : allies) Battle.resetForRematch(f);
            for (Battle.Fighter f : foes) Battle.resetForRematch(f);
            // Loadout terbaru dari lobi berlaku pada tanding ulang.
            applyLoadout(a, localLoadout());
            if (peerLoadout) applyLoadout(b, peerLoadoutText);
            if (peerV28) applyV28(b, peerV28Text);
            if (peerV29) applyV29(b, peerV29Text);
            // Perlengkapan hasil Ganti Gear duel lalu tidak dibawa:
            // salinan host dibangun ulang dari profil tersimpan.
            Battle.Fighter fresh = Battle.fromProfile(myProfile, true);
            System.arraycopy(fresh.gear, 0, a.gear, 0, 6);
            a.backItem = fresh.backItem;
            a.atk = fresh.atk; a.def = fresh.def; a.maxHp = fresh.maxHp;
            a.hp = a.maxHp; a.dodge = fresh.dodge;
            a.critChance = fresh.critChance;
            battle = new Battle(a, b, System.nanoTime(), false);
            battle.allies.addAll(allies);
            battle.foesExtra.addAll(foes);
            battle.eventSkillsAllowed = peerEvent;
            battle.itemLimit = 5;
            battle.gearSwapAllowed = peerV29;
            battle.teamMode = battleTeamMode > 1;
            if (!peerV29) { lockV29Features(a); lockV29Features(b); }
            battle.turn = 1; // tamu mulai duluan pada tanding ulang
            battle.lastLog = "Tanding ulang dimulai!";
            resultReported = false;
            rematchMine = rematchFoe = false;
            turnDeadline = System.currentTimeMillis() + TURN_MS;
            send(startMessage());
            try {
                cb.onBattleStartTeam(0, a, b, battle.allies,
                        battle.foesExtra, battleTeamMode);
            } catch (Exception ignored) {}
            broadcastState();
        }

        /**
         * Terapkan aksi di host (otoritatif) termasuk langkah rekan AI
         * mode tim sesudah aksi pemain utama sisi itu. Target rekan
         * lawan divalidasi host; target tidak sah ditolak.
         */
        private String hostApply(int idx, Battle.Action a) {
            if (battle == null) return "Pertarungan belum mulai.";
            if (a == null) return "Aksi tidak dikenal.";
            Battle.Fighter target = null;
            if (a.target >= 0) {
                if (!battle.teamMode)
                    return "Target rekan hanya untuk mode tim 2v2/3v3.";
                List<Battle.Fighter> foes = idx == 0
                        ? battle.foesExtra : battle.allies;
                if (a.target >= foes.size() || !foes.get(a.target).alive())
                    return "Target rekan itu sudah tumbang atau tidak sah.";
                target = foes.get(a.target);
            }
            String err = battle.apply(idx, a, target);
            if (err != null) return err;
            if (battle.teamMode && !battle.finished()) {
                StringBuilder log = new StringBuilder(battle.lastLog);
                List<Battle.Fighter> mine = idx == 0
                        ? battle.allies : battle.foesExtra;
                List<Battle.Fighter> foes = new ArrayList<>();
                foes.add(battle.f[1 - idx]);
                foes.addAll(idx == 0 ? battle.foesExtra : battle.allies);
                for (Battle.Fighter ally : mine) {
                    if (battle.finished() || !ally.alive()) continue;
                    Battle.Fighter foe = null;
                    for (Battle.Fighter cand : foes)
                        if (cand.alive() && (foe == null
                                || cand.hp * foe.maxHp < foe.hp * cand.maxHp))
                            foe = cand;
                    if (foe == null) break;
                    battle.applyTeamAction(ally, foe,
                            battle.chooseTeamAction(ally, foe));
                    log.append(" | ").append(battle.lastLog);
                }
                battle.lastLog = log.toString();
                battle.lastActor = idx;
            }
            return null;
        }

        private void afterAction() {
            turnDeadline = System.currentTimeMillis() + TURN_MS;
            broadcastState();
        }

        private void broadcastState() {
            if (battle == null) return;
            long remain = Math.max(0, turnDeadline - System.currentTimeMillis());
            String payload = encodeState(battle, remain, peerEvent, peerV29);
            send("STATE|" + payload);
            try {
                cb.onState(decodeState(encodeState(battle, remain, true, true)));
            } catch (Exception ignored) {}
        }

        private void startTimer() {
            timerThread = new Thread(() -> {
                while (!closed) {
                    try { Thread.sleep(500); } catch (InterruptedException e) { return; }
                    synchronized (battleLock) {
                        if (battle == null) { maybeStartBattle(); continue; }
                        if (battle.finished()) continue;
                        long now = System.currentTimeMillis();
                        if (guestGoneSince > 0 && now - guestGoneSince > RECONNECT_MS) {
                            battle.winner = 0;
                            battle.lastLog = foeName + " tidak tersambung kembali. " +
                                    myProfile.name + " menang.";
                            guestGoneSince = 0;
                            try { cb.onState(decodeState(encodeState(battle, 0, true, true))); }
                            catch (Exception ignored) {}
                            try { cb.onDisconnected("Lawan tidak tersambung kembali.", true); }
                            catch (Exception ignored) {}
                            continue;
                        }
                        if (guestGoneSince == 0 && turnDeadline > 0 && now > turnDeadline) {
                            int idx = battle.turn;
                            String err = hostApply(idx, new Battle.Action(Battle.ACT_CHARGE, -1));
                            if (err == null) {
                                battle.lastLog = "Waktu habis! " + battle.f[idx].name +
                                        " otomatis mengisi chakra.";
                                afterAction();
                            } else {
                                turnDeadline = now + TURN_MS;
                            }
                        }
                    }
                }
            }, "nd-timer");
            timerThread.setDaemon(true);
            timerThread.start();
        }

        // ----- Guest -----
        private void guestConnect() {
            try {
                Socket s = new Socket();
                s.connect(new java.net.InetSocketAddress(hostIp, port), 8000);
                attach(s);
                Battle.Fighter me = Battle.fromProfile(myProfile, true);
                localExt = encodeFighterExt(me);
                send("HELLO|" + code + "|" + encodeFighter(me) + "|chat1");
                status("Menghubungi ruangan…");
                readHostLoop();
            } catch (Exception e) {
                if (!closed) error("Tidak bisa terhubung ke " + hostIp + ": " + e.getMessage());
            }
        }

        private void readHostLoop() {
            boolean battleActive = false;
            try {
                String line;
                while (!closed && (line = readLimited()) != null) {
                    String[] p = line.split("\\|", 4);
                    try {
                        switch (p[0]) {
                            case "WELCOME":
                                token = p.length > 1 ? p[1] : "";
                                foeName = p.length > 2 ? dec(p[2]) : "";
                                peerChat = p.length > 3 && "chat1".equals(p[3]);
                                status("Masuk ruangan " + foeName + ". Tekan Siap.");
                                break;
                            case "LOBBY": {
                                boolean hr = p.length > 1 && "1".equals(p[1]);
                                boolean gr = p.length > 2 && "1".equals(p[2]);
                                if (p.length > 3 && p[3].startsWith("event1|")) {
                                    peerEvent = true;
                                    peerExt = p[3].substring(7);
                                }
                                try { cb.onLobby(foeName, hr, gr); } catch (Exception ignored) {}
                                break;
                            }
                            case "LOADOUT":
                                // Host mendukung Atur Jurus v2.3.0.
                                boolean firstLoadout = !peerLoadout;
                                peerLoadout = true;
                                peerLoadoutText = p.length > 1 ? p[1] : "";
                                if (firstLoadout && myReady && !battleActive) {
                                    // Siap ditekan sebelum pengumuman tiba:
                                    // kirim loadout lalu READY ulang agar host
                                    // menegakkannya sejak duel dimulai.
                                    send("LOADOUT|" + localLoadout());
                                    send("READY|event1|" + localExtension());
                                }
                                break;
                            case "V28":
                                boolean firstV28 = !peerV28;
                                peerV28 = true;
                                peerV28Text = p.length > 1 ? p[1] : "";
                                if (firstV28 && myReady && !battleActive) {
                                    send("V28|" + localV28());
                                    send("READY|event1|" + localExtension());
                                }
                                break;
                            case "V29": {
                                // Host mengumumkan v2.9.0 + mode tim:
                                // adopsi mode (host otoritatif), balas
                                // V29 sendiri.
                                boolean firstV29 = !peerV29;
                                peerV29 = true;
                                peerV29Text = p.length > 1 ? p[1] : "";
                                Battle.Fighter probe = foeFighter != null
                                        ? foeFighter : new Battle.Fighter();
                                V29Data data = applyV29(probe, peerV29Text);
                                if (data != null) {
                                    teamMode = data.mode;
                                    peerCompanionIds = data.companionIds;
                                }
                                send("V29|" + localV29());
                                if (firstV29 && myReady)
                                    send("READY|event1|" + localExtension());
                                try { cb.onLobby(foeName, foeReady, myReady); }
                                catch (Exception ignored) {}
                                break;
                            }
                            case "START": {
                                // START tim v2.9.0 punya field tambahan
                                // sesudah kedua petarung.
                                p = line.split("\\|", 8);
                                Battle.Fighter me = decodeFighter(p[2]);
                                Battle.Fighter foe = decodeFighter(p[3]);
                                applyFighterExt(me, localExtension());
                                // Loadout sendiri dari profil (bisa berubah di lobi).
                                applyLoadout(me, localLoadout());
                                if (peerEvent) applyFighterExt(foe, peerExt);
                                if (peerLoadout) applyLoadout(foe, peerLoadoutText);
                                applyV28(me, localV28());
                                if (peerV28) applyV28(foe, peerV28Text);
                                applyV29(me, localV29());
                                if (peerV29) applyV29(foe, peerV29Text);
                                myFighter = me; foeFighter = foe;
                                battleActive = true;
                                resultReported = false;
                                rematchMine = rematchFoe = false;
                                int mode = p.length > 4
                                        ? V29.sanitizeTeamMode(
                                                Integer.parseInt(p[4])) : 1;
                                List<Battle.Fighter> allies = new ArrayList<>();
                                List<Battle.Fighter> foes = new ArrayList<>();
                                if (mode > 1 && p.length > 6) {
                                    for (int id : V29.validateCompanions(
                                            parseIds(p[5]), mode)) {
                                        Battle.Fighter f = Team
                                                .fighterForLevel(id, foe.level);
                                        if (f != null) allies.add(f);
                                    }
                                    for (int id : V29.validateCompanions(
                                            parseIds(p[6]), mode)) {
                                        Battle.Fighter f = Team
                                                .fighterForLevel(id, me.level);
                                        if (f != null) foes.add(f);
                                    }
                                }
                                try {
                                    cb.onBattleStartTeam(1, me, foe,
                                            allies, foes, mode);
                                } catch (Exception ignored) {}
                                break;
                            }
                            case "STATE": {
                                State st = decodeState(line.substring(6));
                                if (st.winner != -1) battleActive = false;
                                try { cb.onState(st); } catch (Exception ignored) {}
                                break;
                            }
                            case "ERROR":
                                error(p.length > 1 ? dec(p[1]) : "Kesalahan ruangan.");
                                if (!battleActive && token.isEmpty()) return;
                                break;
                            case "CHAT": {
                                String sender = p.length > 1 ? Profile.sanitizeName(dec(p[1])) : "Lawan";
                                String text = p.length > 2 ? sanitizeChat(dec(p[2])) : null;
                                if (text != null) {
                                    try { cb.onChat(sender, text); } catch (Exception ignored) {}
                                }
                                break;
                            }
                            case "REMATCH_REQ":
                                try { cb.onRematchRequest(); } catch (Exception ignored) {}
                                break;
                            case "PONG":
                                break;
                            case "BYE":
                                throw new IOException("Ruangan ditutup");
                            default:
                                break;
                        }
                    } catch (Exception e) {
                        error("Pesan ruangan tidak sah, diabaikan.");
                    }
                }
            } catch (Exception ignored) {
            }
            if (closed) return;
            if (noReconnect) {
                // Bluetooth: tidak ada sambung ulang otomatis.
                try { cb.onDisconnected("Koneksi Bluetooth terputus. "
                        + "Buat/gabung ruang Bluetooth lagi untuk duel baru.",
                        false); }
                catch (Exception ignored) {}
            } else if (battleActive && !token.isEmpty()) {
                reconnectLoop();
            } else {
                try { cb.onDisconnected("Koneksi ke ruangan terputus.", false); }
                catch (Exception ignored) {}
            }
        }

        private void reconnectLoop() {
            status("Koneksi terputus. Mencoba sambung lagi…");
            long end = System.currentTimeMillis() + RECONNECT_MS;
            while (!closed && System.currentTimeMillis() < end) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                try {
                    Socket s = new Socket();
                    s.connect(new java.net.InetSocketAddress(hostIp, port), 3000);
                    attach(s);
                    send("REJOIN|" + token);
                    status("Tersambung kembali!");
                    readHostLoop();
                    return;
                } catch (Exception ignored) {
                }
            }
            if (!closed) {
                try { cb.onDisconnected("Gagal tersambung kembali dalam 30 detik.", false); }
                catch (Exception ignored) {}
            }
        }

        // ----- Aksi dari UI -----
        public void setReady() {
            myReady = true;
            if (host) {
                synchronized (battleLock) {
                    lobbyUpdate();
                    maybeStartBattle();
                }
            } else {
                // Loadout hanya dikirim bila host mengumumkan dukungan
                // (pesan LOADOUT), agar host lama tidak menerima pesan
                // tak dikenal. Urutan socket menjamin host menerimanya
                // sebelum READY.
                if (peerLoadout) send("LOADOUT|" + localLoadout());
                if (peerV28) send("V28|" + localV28());
                if (peerV29) send("V29|" + localV29());
                // Host lama mengabaikan field tambahan ini; host baru
                // memakainya untuk negosiasi jurus event.
                send("READY|event1|" + localExtension());
            }
        }

        /** @return pesan kesalahan bila aksi ditolak lokal (host), null bila terkirim/diterapkan. */
        public String submitAction(Battle.Action a) {
            if (host) {
                synchronized (battleLock) {
                    if (battle == null) return "Pertarungan belum mulai.";
                    String err = hostApply(0, a);
                    if (err != null) return err;
                    afterAction();
                    return null;
                }
            } else {
                send("ACTION|" + a.encode());
                return null;
            }
        }

        /**
         * Pengguna mengubah Atur Jurus di lobi: umumkan loadout terbaru.
         * Host menyiarkan ulang; tamu mengirim ulang hanya bila host
         * mendukung. Duel yang sedang berjalan tidak berubah; loadout
         * baru berlaku pada duel/tanding ulang berikutnya.
         */
        public void refreshLoadout() {
            if (closed) return;
            if (host) {
                synchronized (battleLock) { lobbyUpdate(); }
            } else if (peerLoadout) {
                send("LOADOUT|" + localLoadout());
                if (peerV28) send("V28|" + localV28());
                if (peerV29) send("V29|" + localV29());
            }
        }

        public boolean peerSupportsChat() { return peerChat; }
        public boolean peerSupportsEvent() { return peerEvent; }
        public boolean peerSupportsLoadout() { return peerLoadout; }
        public boolean peerSupportsV28() { return peerV28; }
        public boolean peerSupportsV29() { return peerV29; }

        /**
         * Kirim pesan chat ke lawan. Hanya antar dua HP sesi ini.
         * @return pesan kesalahan Bahasa Indonesia, atau null bila terkirim.
         */
        public String sendChat(String raw) {
            String text = sanitizeChat(raw);
            if (text == null)
                return "Pesan kosong atau lebih dari " + CHAT_MAX + " karakter.";
            if (closed || out == null) return "Belum tersambung ke lawan.";
            if (!peerChat)
                return "Lawan memakai versi lama tanpa chat. Duel tetap bisa jalan.";
            long now = System.currentTimeMillis();
            if (now - lastMyChatAt < CHAT_MIN_INTERVAL_MS)
                return "Chat terlalu cepat, tunggu sebentar.";
            lastMyChatAt = now;
            if (host) {
                send("CHAT|" + enc(myProfile.name) + "|" + enc(text));
                try { cb.onChat(myProfile.name, text); } catch (Exception ignored) {}
            } else {
                // Tamu menunggu gema dari host setelah divalidasi.
                send("CHAT|" + enc(text));
            }
            return null;
        }

        public void requestRematch() {
            rematchMine = true;
            if (host) {
                send("REMATCH_REQ");
                synchronized (battleLock) { maybeRematch(); }
            } else {
                send("REMATCH");
            }
        }

        /** Untuk uji: putuskan socket tanpa menutup sesi (simulasi WiFi putus). */
        void simulateDropForTest() {
            try { if (transportCloser != null) transportCloser.run(); } catch (Exception ignored) {}
            try { if (socket != null) socket.close(); } catch (Exception ignored) {}
        }

        public void close() {
            if (closed) return;
            closed = true;
            try { send("BYE"); } catch (Exception ignored) {}
            if (responder != null) responder.close();
            try { if (transportCloser != null) transportCloser.run(); } catch (Exception ignored) {}
            try { if (socket != null) socket.close(); } catch (Exception ignored) {}
            try { if (server != null) server.close(); } catch (Exception ignored) {}
        }
    }

    public static final List<String> KNOWN_TYPES = new CopyOnWriteArrayList<>(
            java.util.Arrays.asList("HELLO", "REJOIN", "READY", "ACTION", "REMATCH", "BYE", "PING", "CHAT",
                    "WELCOME", "LOBBY", "START", "STATE", "ERROR", "REMATCH_REQ", "PONG", "LOADOUT", "V28", "V29"));
}
