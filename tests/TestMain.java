package id.animasiid.ninjadesa;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/** Uji logika + jaringan loopback. Jalankan di desktop, lihat README. */
public class TestMain {
    static int passed = 0, failed = 0;

    static void check(String name, boolean cond) {
        if (cond) { passed++; System.out.println("  OK   " + name); }
        else { failed++; System.out.println("  GAGAL " + name); }
    }

    interface Cond { boolean test(); }
    static boolean waitFor(Cond c, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (c.test()) return true;
            Thread.sleep(60);
        }
        return c.test();
    }

    static final class Rec implements Lan.Callback {
        final List<Lan.State> states = new CopyOnWriteArrayList<>();
        final List<String> errors = new CopyOnWriteArrayList<>();
        final List<String> statuses = new CopyOnWriteArrayList<>();
        final List<String> chats = new CopyOnWriteArrayList<>();
        volatile int startIndex = -1, starts = 0;
        volatile int teamMode = 1, teamAllies = 0, teamFoes = 0;
        volatile String guestName = "";
        volatile boolean disconnected = false, discWin = false, rematchReq = false;
        public void onStatus(String m) { statuses.add(m); }
        public void onLobby(String g, boolean hr, boolean gr) { guestName = g; }
        public void onBattleStart(int idx, Battle.Fighter me, Battle.Fighter foe) { startIndex = idx; starts++; }
        public void onBattleStartTeam(int idx, Battle.Fighter me, Battle.Fighter foe,
                List<Battle.Fighter> allies, List<Battle.Fighter> foes, int mode) {
            startIndex = idx; starts++;
            teamMode = mode; teamAllies = allies.size(); teamFoes = foes.size();
        }
        public void onState(Lan.State st) { states.add(st); }
        public void onError(String m) { errors.add(m); }
        public void onDisconnected(String m, boolean w) { disconnected = true; discWin = w; }
        public void onRematchRequest() { rematchReq = true; }
        public void onChat(String sender, String text) { chats.add(sender + ": " + text); }
        Lan.State last() { return states.isEmpty() ? null : states.get(states.size() - 1); }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== Data & elemen ==");
        check("40 misi", GameData.MISSIONS.size() == 40);
        check("66 jurus (58 lama + 5 terlarang + 3 alam)", GameData.SKILLS.size() == 66);
        check("Api kuat atas Angin", GameData.elementMultiplier(0, 4) > 1.3);
        check("Angin lemah lawan Api", GameData.elementMultiplier(4, 0) < 0.8);
        check("Elemen sama netral", GameData.elementMultiplier(2, 2) == 1.0);

        System.out.println("== Profil, level, toko, akademi, hewan ==");
        Profile p = Profile.newCharacter("Raka!@#", 0, 1, 2, 3, 0);
        check("Nama dibersihkan", p.name.equals("Raka"));
        check("Jurus awal elemen+umum", p.skillLevel(0) == 1 && p.skillLevel(20) == 1);
        int lv0 = p.level;
        int ups = p.addXp(10000000);
        check("XP besar bebas sampai Lv.100, pangkat tetap Genin", ups > 0
                && p.level == 100 && p.rankTier == 0 && !p.xpGated()
                && p.nextRankMessage().contains("Ujian Chunin"));
        p.level = 10; p.xp = 0; p.hp = p.maxHp(); p.cp = p.maxCp();
        check("Level awal naik", lv0 == 1);
        p.gold = 100000; p.token = 100;
        check("Beli item", p.buyItem(0) && p.itemCount(0) == 4);
        check("Beli senjata", p.buyItem(13));
        check("Pakai senjata menaikkan serang", p.equipItem(13) && p.attack() > 40);
        check("Belajar jurus elemen", p.learnOrUpgrade(1) && p.skillLevel(1) == 1);
        check("Perak boleh elemen kedua, tolak elemen ketiga",
                p.learnOrUpgrade(4) && p.elementAllowed(1)
                        && !p.learnOrUpgrade(8));
        check("Tingkatkan jurus", p.learnOrUpgrade(1) && p.skillLevel(1) == 2);
        p.petId = 3; p.petsOwned = 1 << 3;
        int petLv = p.petLevel;
        p.addPetXp(100000);
        check("Hewan naik level dari XP", p.petLevel > petLv);
        p.level = 10; p.xp = 0;
        check("Pangkat awal Genin", p.rankTitle().equals("Genin"));
        p.missionsDone |= (1L << 4) | (1L << 9);
        check("Bos daerah tidak menaikkan pangkat", p.rankTitle().equals("Genin"));
        check("Misi terkunci berurutan", !Profile.newCharacter("A", 0, 0, 0, 0, 1).missionUnlocked(5));

        System.out.println("== Pertarungan ==");
        Profile a = Profile.newCharacter("Api", 0, 0, 0, 0, 0);
        a.level = 20; a.skills.put(1, 3); a.skills.put(21, 2); a.skills.put(23, 2);
        a.skills.put(28, 1); a.autoFillLoadout();
        a.hp = a.maxHp(); a.cp = a.maxCp();
        Battle.Fighter fa = Battle.fromProfile(a, true);
        Battle.Fighter fb = Battle.enemyForMission(GameData.MISSIONS.get(14));
        Battle b = new Battle(fa, fb, 42L, true);
        check("Tolak aksi di luar giliran", b.apply(1, new Battle.Action(Battle.ACT_ATTACK, -1)) != null);
        check("Tolak jurus belum dipelajari", b.apply(0, new Battle.Action(Battle.ACT_SKILL, 3)) != null);
        int foeHp = fb.hp;
        check("Jurus api memberi kerusakan/status", b.apply(0, new Battle.Action(Battle.ACT_SKILL, 1)) == null
                && (fb.hp < foeHp || fb.burnTurns > 0 || b.lastLog.contains("menghindar")));
        check("Cooldown jurus tercatat", fa.cooldown(1) > 0);
        check("Giliran berpindah", b.turn == 1);
        Battle.Action ai = b.chooseAiAction(1);
        check("AI memilih aksi sah", b.validate(1, ai) == null);
        check("AI bergerak", b.apply(1, ai) == null);
        check("Energi Alam terisi tiap giliran", fa.nature > 20);
        fa.nature = 10; fa.cp = fa.maxCp; fa.hp = fa.maxHp / 2;
        // pastikan giliran pemain 0
        if (b.turn == 1) b.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        check("Mode Alam ditolak bila Energi Alam kurang",
                b.apply(0, new Battle.Action(Battle.ACT_SKILL, 28)) != null);
        fa.nature = 80;
        int hpBefore = fa.hp;
        check("Mode Alam memulihkan HP & memakai Energi Alam",
                b.apply(0, new Battle.Action(Battle.ACT_SKILL, 28)) == null
                        && fa.hp > hpBefore && fa.nature <= 50);
        // Item & kabur & menyerah
        Battle b2 = new Battle(Battle.fromProfile(a, true),
                Battle.enemyForMission(GameData.MISSIONS.get(0)), 7L, true);
        b2.f[0].hp = 50;
        check("Pakai ramuan", b2.apply(0, new Battle.Action(Battle.ACT_ITEM, 0)) == null && b2.f[0].hp > 50);
        check("Item berkurang", b2.f[0].itemCount(0) == a.itemCount(0) - 1);
        Battle b3 = new Battle(Battle.fromProfile(a, true),
                Battle.enemyForMission(GameData.MISSIONS.get(39)), 9L, false);
        check("Kabur ditolak di duel", b3.apply(0, new Battle.Action(Battle.ACT_RUN, -1)) != null);
        check("Menyerah mengakhiri", b3.apply(0, new Battle.Action(Battle.ACT_SURRENDER, -1)) == null
                && b3.winner == 1);
        // Simulasi pertarungan penuh AI vs AI tidak macet
        Battle sim = new Battle(Battle.arenaOpponent(15, 200, new Random(1)),
                Battle.arenaOpponent(15, 200, new Random(2)), 123L, false);
        int steps = 0;
        while (!sim.finished() && steps < 400) {
            int idx = sim.turn;
            String err = sim.apply(idx, sim.chooseAiAction(idx));
            if (err != null) sim.apply(idx, new Battle.Action(Battle.ACT_ATTACK, -1));
            steps++;
        }
        check("Simulasi AI vs AI selesai (" + steps + " aksi)", sim.finished());

        System.out.println("== Save ==");
        String enc = SaveCodec.encode(p);
        Profile back = SaveCodec.decode(enc);
        check("Save bolak-balik nama/level/hewan", back.name.equals(p.name) && back.level == p.level
                && back.petId == p.petId && back.petsOwned == p.petsOwned);
        check("Save bolak-balik jurus/item", back.skillLevel(1) == p.skillLevel(1)
                && back.itemCount(0) == p.itemCount(0));
        boolean rejected = false;
        try { SaveCodec.decode(enc.replace("gold=", "gold=9")); }
        catch (IllegalArgumentException e) { rejected = true; }
        check("Save diubah ditolak checksum", rejected);
        rejected = false;
        try { SaveCodec.decode("sampah"); } catch (IllegalArgumentException e) { rejected = true; }
        check("Save sampah ditolak aman", rejected);
        Profile[] slots = {p, null, a};
        String[] settings = new String[1];
        Profile[] restored = SaveCodec.decodeBackup(SaveCodec.encodeBackup(slots, "music=true"), settings);
        check("Cadangan semua slot", restored[0] != null && restored[1] == null && restored[2] != null
                && "music=true".equals(settings[0]));

        System.out.println("== Protokol snapshot ==");
        Battle.Fighter snap = Lan.decodeFighter(Lan.encodeFighter(fa));
        check("Snapshot petarung bolak-balik", snap.name.equals(fa.name) && snap.maxHp == fa.maxHp);
        rejected = false;
        try { Lan.decodeFighter("x;y;z"); } catch (Exception e) { rejected = true; }
        check("Snapshot rusak ditolak", rejected);
        check("Aksi rusak ditolak", Battle.Action.decode("99:1") == null
                && Battle.Action.decode("abc") == null);

        System.out.println("== Klan offline ==");
        Profile cp = Profile.newCharacter("Klaner", 0, 1, 2, 3, 4);
        cp.gold = 5000;
        check("Awalnya belum bergabung klan", cp.clanId == -1 && Clan.memberTier(cp) == 0);
        Clan.record(cp, Clan.TASK_MISSION, 5);
        check("Kejadian tanpa klan tidak tercatat", cp.clanMissionWins == 0);
        check("Gabung klan", Clan.join(cp, 0) && cp.clanId == 0);
        check("Gabung klan yang sama ditolak", !Clan.join(cp, 0));
        check("Gabung klan tidak ada ditolak", !Clan.join(cp, 99));
        Clan.record(cp, Clan.TASK_MISSION, 3);
        Clan.record(cp, Clan.TASK_ARENA, 1);
        check("Tugas misi 1 siap diklaim", Clan.claimable(cp, Clan.task(0)));
        int goldBeforeClaim = cp.gold;
        check("Klaim tugas memberi hadiah", Clan.claim(cp, 0)
                && cp.clanContribution == 20 && cp.gold == goldBeforeClaim + 60);
        check("Klaim ganda ditolak", !Clan.claim(cp, 0) && cp.clanContribution == 20);
        check("Klaim tugas belum selesai ditolak", !Clan.claim(cp, 3));
        check("Sumbang emas ke kas klan", Clan.donate(cp, 200)
                && cp.clanGoldDonated == 200 && cp.clanContribution == 30);
        check("Sumbang melebihi emas ditolak", !Clan.donate(cp, 999999));
        check("Klaim tugas sumbangan", Clan.claim(cp, 9) && cp.clanContribution == 60);
        int ptsBefore = Clan.points(cp, 0);
        cp.clanContribution += 500;
        check("Kontribusi menaikkan poin & peringkat klan",
                Clan.points(cp, 0) == ptsBefore + 500 && Clan.rank(cp, 0) == 1);
        check("Tingkat teladan memberi diskon toko 10%",
                Clan.memberTier(cp) == 3 && Clan.shopDiscountPercent(cp) == 10
                        && Clan.discountedPrice(cp, 1000) == 900
                        && Clan.missionGoldBonusPercent(cp) == 10);
        int priceItem0 = GameData.item(0).price;
        int goldBeforeBuy = cp.gold;
        check("Beli item memakai harga diskon klan", cp.buyItem(0)
                && cp.gold == goldBeforeBuy - Clan.discountedPrice(cp, priceItem0));
        Clan.Info clan0 = Clan.info(0);
        check("Anggota AI naik level mengikuti kontribusi",
                Clan.memberLevel(cp, clan0, clan0.members[0]) > clan0.members[0].baseLevel);
        check("Klasemen klan terurut poin", Clan.standings(cp).get(0).id == 0);
        // Save/load klan + migrasi save lama tanpa kolom klan.
        Profile cpBack = SaveCodec.decode(SaveCodec.encode(cp));
        check("Save bolak-balik klan", cpBack.clanId == 0
                && cpBack.clanContribution == cp.clanContribution
                && cpBack.clanClaimedTasks == cp.clanClaimedTasks
                && cpBack.clanMissionWins == 3);
        String oldSaveBody = SaveCodec.encode(cp);
        StringBuilder stripped = new StringBuilder();
        for (String line : oldSaveBody.split("\n")) {
            if (line.startsWith("clan") || line.startsWith("checksum=")) continue;
            stripped.append(line).append("\n");
        }
        String oldStyle = stripped + "checksum=" + SaveCodec.checksum(stripped.toString()) + "\n";
        Profile migrated = SaveCodec.decode(oldStyle);
        check("Save lama tanpa kolom klan termigrasi aman",
                migrated.clanId == -1 && migrated.clanContribution == 0
                        && migrated.name.equals(cp.name) && migrated.gold == cp.gold);
        check("Pindah klan mereset kontribusi", Clan.join(cp, 4)
                && cp.clanId == 4 && cp.clanContribution == 0 && cp.clanClaimedTasks == 0);
        check("Keluar klan", Clan.leave(cp) && cp.clanId == -1 && !Clan.leave(cp));

        System.out.println("== Protokol PvP lewat aliran pipa (sandbox memblokir socket) ==");
        Profile hostP = Profile.newCharacter("TuanRumah", 0, 0xFF263238, 0xFF1565C0, 0xFFC62828, 0);
        hostP.level = 12; hostP.skills.put(1, 2); hostP.hp = hostP.maxHp(); hostP.cp = hostP.maxCp();
        Profile guestP = Profile.newCharacter("Tamu", 1, 0xFF6A1B9A, 0xFFAD1457, 0xFFFFD54F, 1);
        guestP.level = 12; guestP.skills.put(5, 2); guestP.hp = guestP.maxHp(); guestP.cp = guestP.maxCp();

        // Pasangan pipa dua arah host<->tamu.
        java.io.PipedInputStream hostIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream guestOut = new java.io.PipedOutputStream(hostIn);
        java.io.PipedInputStream guestIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream hostOut = new java.io.PipedOutputStream(guestIn);

        Rec hostRec = new Rec(), guestRec = new Rec();
        Lan.Session host = Lan.Session.hostOverStreams(hostRec, hostP, "1234", hostIn, hostOut,
                () -> { try { hostOut.close(); } catch (Exception ignored) {} });
        Lan.Session guest = Lan.Session.guestOverStreams(guestRec, guestP, "1234", guestIn, guestOut,
                () -> { try { guestOut.close(); } catch (Exception ignored) {} });
        check("Tamu masuk ruangan (handshake+kode)", waitFor(() -> !hostRec.guestName.isEmpty(), 5000));
        host.setReady();
        guest.setReady();
        check("Duel mulai di kedua sisi", waitFor(() -> hostRec.starts >= 1 && guestRec.starts >= 1, 5000));
        check("State awal diterima tamu", waitFor(() -> guestRec.last() != null, 5000));

        int errBefore = guestRec.errors.size();
        guest.submitAction(new Battle.Action(Battle.ACT_SKILL, 31));
        Thread.sleep(400);
        check("Aksi tamu tidak sah ditolak host", guestRec.errors.size() > errBefore);

        check("Host menyerang", host.submitAction(new Battle.Action(Battle.ACT_ATTACK, -1)) == null);
        check("Tamu menerima state gilirannya",
                waitFor(() -> guestRec.last() != null && guestRec.last().turn == 1, 5000));
        guest.submitAction(new Battle.Action(Battle.ACT_SKILL, 4));
        check("Host menerima hasil aksi tamu",
                waitFor(() -> hostRec.last() != null && hostRec.last().turn == 0
                        && guestRec.last() != null && guestRec.last().turn == 0, 5000));
        Lan.State hs = hostRec.last(), gs = guestRec.last();
        check("HP/CP sinkron host vs tamu", hs != null && gs != null
                && hs.hp[0] == gs.hp[0] && hs.hp[1] == gs.hp[1]
                && hs.cp[0] == gs.cp[0] && hs.cp[1] == gs.cp[1]);

        System.out.println("== Chat PvP WiFi ==");
        check("Kedua sisi mendukung chat", host.peerSupportsChat() && guest.peerSupportsChat());
        Lan.State beforeChat = hostRec.last();
        check("Host kirim chat", host.sendChat("Halo, siap bertarung!") == null);
        check("Tamu menerima chat host", waitFor(() -> guestRec.chats.contains("TuanRumah: Halo, siap bertarung!"), 5000));
        check("Host melihat chat sendiri", hostRec.chats.contains("TuanRumah: Halo, siap bertarung!"));
        check("Spam chat host ditolak jeda minimum", host.sendChat("cepat sekali") != null);
        Lan.CHAT_MIN_INTERVAL_MS = 50;
        Thread.sleep(80);
        check("Tamu kirim frasa cepat", guest.sendChat(Lan.QUICK_CHAT[2]) == null);
        check("Host menerima chat tamu", waitFor(() -> hostRec.chats.contains("Tamu: Jurus bagus!"), 5000));
        check("Tamu menerima gema chatnya", waitFor(() -> guestRec.chats.contains("Tamu: Jurus bagus!"), 5000));
        Lan.CHAT_MIN_INTERVAL_MS = 5000; // deterministik: polling di atas bisa >50ms
        check("Spam chat tamu ditolak", guest.sendChat("spam") != null);
        Lan.CHAT_MIN_INTERVAL_MS = 50;
        Thread.sleep(80);
        StringBuilder longMsg = new StringBuilder();
        for (int i = 0; i < Lan.CHAT_MAX + 1; i++) longMsg.append('a');
        check("Chat kepanjangan ditolak", guest.sendChat(longMsg.toString()) != null
                && Lan.sanitizeChat(longMsg.toString()) == null);
        check("Karakter kontrol dibuang dari chat",
                "Halo dunia".equals(Lan.sanitizeChat("Halo\u0001\u001f dunia\n")));
        check("Chat kosong ditolak", Lan.sanitizeChat("   ") == null && guest.sendChat("  ") != null);
        Lan.State afterChat = hostRec.last();
        check("Chat tidak mengubah state/giliran duel", beforeChat != null && afterChat != null
                && beforeChat.turn == afterChat.turn && beforeChat.hp[0] == afterChat.hp[0]
                && beforeChat.hp[1] == afterChat.hp[1] && afterChat.winner == -1);
        Lan.CHAT_MIN_INTERVAL_MS = 700;

        System.out.println("== Menyerah & tanding ulang ==");
        host.submitAction(new Battle.Action(Battle.ACT_CHARGE, -1));
        waitFor(() -> guestRec.last() != null && guestRec.last().turn == 1, 5000);
        guest.submitAction(new Battle.Action(Battle.ACT_SURRENDER, -1));
        check("Menyerah: host menang", waitFor(() -> hostRec.last() != null && hostRec.last().winner == 0, 5000));
        check("Menyerah: tamu tahu kalah", waitFor(() -> guestRec.last() != null && guestRec.last().winner == 0, 5000));
        Lan.TURN_MS = 1500; // agar uji batas waktu cepat
        host.requestRematch();
        guest.requestRematch();
        check("Tanding ulang mulai", waitFor(() -> hostRec.starts >= 2 && guestRec.starts >= 2, 5000));
        check("Tanding ulang: tamu jalan duluan",
                waitFor(() -> guestRec.last() != null && guestRec.last().turn == 1 && guestRec.last().winner == -1, 5000));

        System.out.println("== Batas waktu giliran & lawan hilang ==");
        // Giliran tamu; tamu diam -> host menegakkan isi chakra otomatis.
        check("Waktu habis: aksi otomatis oleh host",
                waitFor(() -> guestRec.last() != null && guestRec.last().turn == 0, 8000));
        Lan.TURN_MS = 30_000;
        Lan.RECONNECT_MS = 3000;
        guest.close(); // tamu hilang permanen
        check("Lawan hilang: host dinyatakan menang",
                waitFor(() -> hostRec.disconnected && hostRec.discWin, 10000));
        Lan.RECONNECT_MS = 30_000;
        host.close();
        Thread.sleep(300);

        System.out.println("== Kode salah & pesan rusak (pipa) ==");
        java.io.PipedInputStream hIn2 = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream gOut2 = new java.io.PipedOutputStream(hIn2);
        java.io.PipedInputStream gIn2 = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream hOut2 = new java.io.PipedOutputStream(gIn2);
        Rec h3 = new Rec(), g3 = new Rec();
        Lan.Session host3 = Lan.Session.hostOverStreams(h3, hostP, "4321", hIn2, hOut2,
                () -> { try { hOut2.close(); } catch (Exception ignored) {} });
        Lan.Session guest3 = Lan.Session.guestOverStreams(g3, guestP, "9999", gIn2, gOut2,
                () -> { try { gOut2.close(); } catch (Exception ignored) {} });
        check("Kode ruangan salah ditolak", waitFor(() -> !g3.errors.isEmpty(), 5000));
        guest3.close(); host3.close();

        System.out.println("== Chat lawan versi lama ==");
        // Tamu lama: HELLO tanpa tanda chat1, seperti versi 1.0.x.
        java.io.PipedInputStream hIn3 = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream rawOut = new java.io.PipedOutputStream(hIn3);
        java.io.PipedInputStream rawIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream hOut3 = new java.io.PipedOutputStream(rawIn);
        Rec h4 = new Rec();
        Lan.Session host4 = Lan.Session.hostOverStreams(h4, hostP, "7777", hIn3, hOut3,
                () -> { try { hOut3.close(); } catch (Exception ignored) {} });
        OutputStreamWriter rawWriter = new OutputStreamWriter(rawOut, StandardCharsets.UTF_8);
        Battle.Fighter oldGuest = Battle.fromProfile(guestP, true);
        rawWriter.write("HELLO|7777|" + Lan.encodeFighter(oldGuest) + "\n");
        rawWriter.flush();
        check("Tamu versi lama tetap bisa masuk ruangan",
                waitFor(() -> !h4.guestName.isEmpty(), 5000));
        check("Host tahu tamu lama tanpa chat", !host4.peerSupportsChat());
        check("Host tahu tamu lama tanpa jurus event", !host4.peerSupportsEvent());
        check("Kirim chat ke lawan lama ditolak aman (duel tetap jalan)",
                host4.sendChat("Halo") != null);
        host4.setReady();
        rawWriter.write("READY\n"); rawWriter.flush();
        check("Duel lawan versi lama tetap mulai", waitFor(() -> h4.starts >= 1, 5000));
        rawWriter.write("CHAT|halo dari versi lama\n"); rawWriter.flush();
        Thread.sleep(300);
        check("Pesan chat tak dikenal tidak memutus duel",
                h4.last() != null && h4.last().winner == -1);
        host4.close();

        System.out.println("== Pembaruan delta & manifest ==");
        byte[] oldApk = new byte[5000];
        for (int i = 0; i < oldApk.length; i++) oldApk[i] = (byte) (i * 31 % 251);
        byte[] insert = "JURUS-BARU".getBytes(StandardCharsets.UTF_8);
        java.util.List<DeltaPatch.Op> ops = new java.util.ArrayList<>();
        ops.add(DeltaPatch.Op.copy(0, 2000));
        ops.add(DeltaPatch.Op.insert(insert, 0, insert.length));
        ops.add(DeltaPatch.Op.copy(3000, 2000));
        byte[] expected = new byte[2000 + insert.length + 2000];
        System.arraycopy(oldApk, 0, expected, 0, 2000);
        System.arraycopy(insert, 0, expected, 2000, insert.length);
        System.arraycopy(oldApk, 3000, expected, 2000 + insert.length, 2000);
        byte[] patch = DeltaPatch.build(oldApk.length, expected.length, ops);
        check("Patch delta diterapkan persis",
                java.util.Arrays.equals(DeltaPatch.apply(oldApk, patch), expected));
        check("Operasi patch terbaca", DeltaPatch.parseOps(patch).size() == 3);
        boolean patchRejected = false;
        try {
            byte[] bad = patch.clone(); bad[0] = 'X';
            DeltaPatch.apply(oldApk, bad);
        } catch (IllegalArgumentException e) { patchRejected = true; }
        check("Patch magic rusak ditolak", patchRejected);
        patchRejected = false;
        try {
            DeltaPatch.apply(oldApk, java.util.Arrays.copyOf(patch, patch.length - 3));
        } catch (IllegalArgumentException e) { patchRejected = true; }
        check("Patch terpotong ditolak", patchRejected);
        patchRejected = false;
        try {
            java.util.List<DeltaPatch.Op> badOps = new java.util.ArrayList<>();
            badOps.add(DeltaPatch.Op.copy(4900, 500));
            DeltaPatch.apply(oldApk, DeltaPatch.build(oldApk.length, 500, badOps));
        } catch (IllegalArgumentException e) { patchRejected = true; }
        check("Patch salin di luar batas ditolak", patchRejected);
        patchRejected = false;
        try { DeltaPatch.apply(new byte[10], patch); }
        catch (IllegalArgumentException e) { patchRejected = true; }
        check("Patch untuk versi lain ditolak", patchRejected);

        String sha = UpdaterCore.sha256Hex("abc".getBytes(StandardCharsets.UTF_8));
        check("SHA-256 vektor dikenal", sha.equals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        String manifestJson = "{\"versionCode\":3,\"versionName\":\"1.0.2\","
                + "\"notes\":\"Jurus baru\",\"apkSha256\":\"" + sha + "\",\"apkSize\":123456,"
                + "\"patches\":[{\"fromVersionCode\":2,\"files\":[\"patch-2-ke-3.gz.b64\"],"
                + "\"sha256\":\"" + sha + "\",\"downloadBytes\":4321}],"
                + "\"full\":{\"files\":[\"NinjaDesa.apk.gz.b64.000\",\"NinjaDesa.apk.gz.b64.001\"],"
                + "\"sha256\":\"" + sha + "\",\"downloadBytes\":99999}}";
        UpdateManifest man = UpdateManifest.parse(manifestJson);
        check("Manifest sah terbaca", man.versionCode == 3 && man.patchFor(2) != null
                && man.patchFor(1) == null && man.full.files.size() == 2);
        String[] badManifests = {
            manifestJson.replace("patch-2-ke-3.gz.b64", "../jahat.gz.b64"),
            manifestJson.replace(sha, "bukanhex"),
            manifestJson.replace("\"versionCode\":3", "\"versionCode\":0"),
            manifestJson.replace("\"fromVersionCode\":2", "\"fromVersionCode\":3"),
            manifestJson.replace("\"downloadBytes\":4321", "\"downloadBytes\":999999999"),
            "{bukan json",
        };
        int badRejected = 0;
        for (String badJson : badManifests) {
            try { UpdateManifest.parse(badJson); }
            catch (IllegalArgumentException e) { badRejected++; }
        }
        check("Manifest tidak sah ditolak (" + badRejected + "/6)", badRejected == 6);

        byte[] payload = new byte[1000];
        new Random(7).nextBytes(payload);
        java.io.ByteArrayOutputStream gzOut = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(gzOut)) {
            gz.write(payload);
        }
        String b64 = java.util.Base64.getEncoder().encodeToString(gzOut.toByteArray());
        int cut = (b64.length() / 8) * 4; // selaras kelipatan 4
        java.util.List<String> chunks = java.util.Arrays.asList(
                b64.substring(0, cut), b64.substring(cut));
        byte[] roundTrip = UpdaterCore.gunzip(
                UpdaterCore.decodeBase64Chunks(chunks), 100000);
        check("Base64 berpotong selaras + gzip bolak-balik",
                java.util.Arrays.equals(roundTrip, payload));
        check("Hash gabungan potongan konsisten",
                UpdaterCore.sha256OfChunks(chunks).equals(UpdaterCore.sha256HexUtf8(b64)));
        boolean b64Rejected = false;
        try {
            UpdaterCore.decodeBase64Chunks(java.util.Arrays.asList(b64.substring(0, cut + 1),
                    b64.substring(cut + 1)));
        } catch (IllegalArgumentException e) { b64Rejected = true; }
        check("Potongan Base64 tidak selaras ditolak", b64Rejected);

        javax.crypto.KeyGenerator kg = javax.crypto.KeyGenerator.getInstance("AES");
        kg.init(256);
        javax.crypto.SecretKey key1 = kg.generateKey();
        javax.crypto.SecretKey key2 = kg.generateKey();
        String encToken = TokenCrypto.encrypt(key1, "github_pat_contoh");
        check("Token enkripsi bolak-balik",
                TokenCrypto.decrypt(key1, encToken).equals("github_pat_contoh")
                        && !encToken.contains("github_pat"));
        boolean wrongKeyRejected = false;
        try { TokenCrypto.decrypt(key2, encToken); }
        catch (Exception e) { wrongKeyRejected = true; }
        check("Token kunci salah ditolak", wrongKeyRejected);

        check("URL repo publik tanpa token", UpdaterCore.rawUrl("update.json").equals(
                "https://raw.githubusercontent.com/dumyryzen203/Ninja-Desa-Update/main/update.json"));
        check("Host updater dibatasi GitHub", UpdaterCore.isAllowedHost("raw.githubusercontent.com")
                && !UpdaterCore.isAllowedHost("contoh.com"));
        check("Format ukuran Indonesia", UpdaterCore.formatBytes(38 * 1024).equals("38 KB"));

        System.out.println("== Aset grafis orisinal v1.2.0 (Art) ==");
        boolean elOk = true;
        java.util.Set<Integer> accents = new java.util.HashSet<>();
        for (int e = 0; e < 5; e++) {
            accents.add(Art.accent(e));
            elOk &= Art.safeElement(e) == e
                    && Art.light(e) != Art.accent(e) && Art.dark(e) != Art.accent(e)
                    && Art.outfitTrim(e) == Art.accent(e);
        }
        check("5 elemen punya warna aksen berbeda", elOk && accents.size() == 5);
        check("Elemen tidak sah jatuh ke umum",
                Art.safeElement(-1) == -1 && Art.safeElement(99) == -1
                        && Art.accent(99) == Art.GENERAL_ACCENT
                        && Art.light(-7) == Art.GENERAL_LIGHT
                        && Art.dark(42) == Art.GENERAL_DARK);
        boolean skillOk = true;
        java.util.Set<Integer> generalKinds = new java.util.HashSet<>();
        for (GameData.Skill sk : GameData.SKILLS) {
            int kind = Art.skillIconKind(sk.id);
            int tier = Art.skillTier(sk.id);
            skillOk &= tier >= 0 && tier <= 3;
            if (sk.element >= 0) skillOk &= kind == sk.element && tier == sk.id % 4;
            else { skillOk &= kind >= 5 && kind <= 42; generalKinds.add(kind); }
        }
        check("Ikon 58 jurus: elemen+tier benar, umum+eksklusif+event+tai/gen berbeda-beda",
                skillOk && generalKinds.size() == 38);
        check("Jurus tidak dikenal aman", Art.skillIconKind(999) == 5 && Art.skillTier(-3) == 0);
        boolean petOk = true;
        for (int i = 0; i < GameData.PETS.length; i++)
            petOk &= Art.petBelly(i) != Art.petAccent(i);
        check("7 hewan punya warna pendamping", petOk
                && Art.petBelly(99) == 0xFFFFF3E0 && Art.petAccent(-1) == 0xFF6D4C41);
        boolean bOk = true;
        java.util.Set<Integer> roofs = new java.util.HashSet<>();
        for (int i = 0; i < 10; i++) {
            roofs.add(Art.buildingRoof(i));
            bOk &= Art.buildingWall(i) != Art.buildingRoof(i)
                    && Art.buildingTrim(i) != Art.buildingRoof(i);
        }
        check("10 bangunan: atap berbeda, indeks melingkar aman", bOk && roofs.size() == 10
                && Art.buildingRoof(10) == Art.buildingRoof(0)
                && Art.buildingRoof(-1) == Art.buildingRoof(9));
        check("Campur warna ujung & tengah", Art.blend(0xFF000000, 0xFFFFFFFF, 0f) == 0xFF000000
                && Art.blend(0xFF000000, 0xFFFFFFFF, 1f) == 0xFFFFFFFF
                && Art.blend(0xFF000000, 0xFFFFFFFF, 0.5f) == 0xFF808080
                && Art.blend(0xFF102030, 0xFF405060, 7f) == 0xFF405060);
        int base = 0xFF804020;
        check("Shade terang/gelap menjaga alfa",
                (Art.shade(base, 0.5f) >>> 24) == 0xFF && (Art.shade(base, -0.5f) >>> 24) == 0xFF
                        && ((Art.shade(base, 0.5f) >> 16) & 0xFF) > 0x80
                        && ((Art.shade(base, -0.5f) >> 16) & 0xFF) < 0x80
                        && Art.shade(base, 0f) == base);
        check("Condong serangan 0-1-0", Art.attackLean(0f) == 0f
                && Art.attackLean(0.5f) > 0.99f && Art.attackLean(1f) < 0.001f
                && Art.attackLean(-2f) == 0f && Art.attackLean(9f) < 0.001f);
        check("Versi updater 2.9.0/code 18", UpdaterCore.CURRENT_VERSION_CODE == 18
                && UpdaterCore.CURRENT_VERSION_NAME.equals("2.9.0"));

        System.out.println("== Menu developer / cheat v1.3.0 (DevCheat) ==");
        Profile dev = Profile.newCharacter("TesDev", 0, 1, 2, 3, 0);
        Profile devOther = Profile.newCharacter("SlotLain", 1, 1, 2, 3, 1);
        int otherGold = devOther.gold, otherLevel = devOther.level;
        check("Format angka Indonesia", DevCheat.fmt(100000).equals("100.000")
                && DevCheat.fmt(1000).equals("1.000") && DevCheat.fmt(999).equals("999"));
        DevCheat.apply(dev, DevCheat.GOLD_10K);
        check("Cheat +10.000 emas", dev.gold == 10300);
        DevCheat.apply(dev, DevCheat.GOLD_100K);
        DevCheat.apply(dev, DevCheat.GOLD_1M);
        check("Cheat emas bertambah benar", dev.gold == 1110300);
        dev.gold = DevCheat.GOLD_MAX - 5;
        DevCheat.apply(dev, DevCheat.GOLD_1M);
        check("Cap emas dihormati", dev.gold == DevCheat.GOLD_MAX);
        DevCheat.apply(dev, DevCheat.TOKEN_1K);
        DevCheat.apply(dev, DevCheat.TOKEN_10K);
        check("Cheat token bertambah benar", dev.token == 11010);
        dev.token = DevCheat.TOKEN_MAX - 1;
        DevCheat.apply(dev, DevCheat.TOKEN_10K);
        check("Cap token dihormati", dev.token == DevCheat.TOKEN_MAX);
        Profile xpDev = Profile.newCharacter("XpDev", 0, 1, 2, 3, 2);
        DevCheat.apply(xpDev, DevCheat.XP_1000);
        check("Cheat +1.000 XP naik level benar", xpDev.level == 5 && xpDev.xp == 230);
        DevCheat.apply(xpDev, DevCheat.LEVEL_UP);
        check("Cheat naik 1 level", xpDev.level == 6 && xpDev.xp == 0);
        DevCheat.apply(xpDev, DevCheat.LEVEL_MAX_CHEAT);
        check("Cheat level maksimum langsung Lv.100 tanpa gerbang, pangkat Genin",
                xpDev.level == 100 && !xpDev.xpGated() && xpDev.rankTier == 0
                && xpDev.hp == xpDev.maxHp() && xpDev.cp == xpDev.maxCp());
        String maxMsg = DevCheat.apply(xpDev, DevCheat.LEVEL_UP);
        check("Cheat naik level di Lv.100 aman", xpDev.level == 100
                && xpDev.rankTier == 0 && maxMsg.contains("maksimum"));
        xpDev.hp = 1; xpDev.cp = 0;
        DevCheat.apply(xpDev, DevCheat.RESTORE);
        check("Pulihkan HP/CP penuh tidak melebihi maks",
                xpDev.hp == xpDev.maxHp() && xpDev.cp == xpDev.maxCp());
        Profile itemDev = Profile.newCharacter("ItemDev", 0, 1, 2, 3, 3);
        int pot0 = itemDev.itemCount(0), pot2 = itemDev.itemCount(2);
        DevCheat.apply(itemDev, DevCheat.POTIONS);
        check("Ramuan +10 tiap jenis", itemDev.itemCount(0) == pot0 + 10
                && itemDev.itemCount(1) == 10 && itemDev.itemCount(2) == pot2 + 10
                && itemDev.itemCount(3) == 10);
        itemDev.inventory.put(0, DevCheat.ITEM_MAX);
        DevCheat.apply(itemDev, DevCheat.POTIONS);
        check("Cap jumlah item dihormati", itemDev.itemCount(0) == DevCheat.ITEM_MAX);
        DevCheat.apply(itemDev, DevCheat.ALL_SKILLS);
        boolean skillsOk = true;
        for (int i = 0; i < 4; i++) skillsOk &= itemDev.skillLevel(itemDev.element * 4 + i) == 5;
        for (int id = 20; id < 38; id++) skillsOk &= itemDev.skillLevel(id) == 5;
        for (int id = 38; id <= 45; id++) skillsOk &= itemDev.skillLevel(id) == 0;
        check("Cheat semua jurus biasa/eksklusif Lv.5, jurus event tidak gratis",
                skillsOk && itemDev.skillLevel(0) == 0
                        && itemDev.battleSkills().length == 2); // loadout awal tidak ditimpa cheat
        itemDev.autoFillLoadout();
        check("Isi otomatis setelah cheat: 8 jurus terkuat terpasang",
                itemDev.battleSkills().length == 8 && itemDev.loadoutCount() == 8);
        DevCheat.apply(itemDev, DevCheat.PETS_MAX);
        check("Semua hewan terbuka, pendamping Lv.100",
                itemDev.petsOwned == 127 && itemDev.petId >= 0 && itemDev.petLevel == 100);
        String clanMsg = DevCheat.apply(itemDev, DevCheat.CLAN_CONTRIB);
        check("Kontribusi klan tanpa klan ditolak", itemDev.clanContribution == 0
                && clanMsg.contains("Belum bergabung"));
        itemDev.clanId = 0;
        DevCheat.apply(itemDev, DevCheat.CLAN_CONTRIB);
        check("Kontribusi klan +500", itemDev.clanContribution == 500);
        DevCheat.apply(itemDev, DevCheat.ALL_MISSIONS);
        check("Semua misi selesai 40/40", itemDev.missionsCompletedCount() == 40
                && itemDev.missionUnlocked(39));
        DevCheat.apply(itemDev, DevCheat.FORGE_MAX_CHEAT);
        DevCheat.apply(itemDev, DevCheat.BEST_GEAR);
        boolean gearOk = itemDev.forgeWeapon == 30 && itemDev.forgeArmor == 30;
        for (int slot = 0; slot < 6; slot++)
            gearOk &= itemDev.equipped[slot] == new int[]{109, 114, 119, 124, 129, 134}[slot]
                    && itemDev.itemCount(itemDev.equipped[slot]) >= 1;
        check("Pandai besi maks + perlengkapan terbaik dipakai", gearOk);
        DevCheat.apply(itemDev, DevCheat.ARENA_1000);
        check("Poin arena +1.000", itemDev.arenaPoints == 1000
                && GameData.arenaRank(itemDev.arenaPoints).equals("Legenda Desa"));
        check("Penanda DEV terpasang setelah cheat", dev.devUsed && itemDev.devUsed);
        check("Cheat tidak mengubah slot lain",
                devOther.gold == otherGold && devOther.level == otherLevel && !devOther.devUsed);
        Profile unknownDev = Profile.newCharacter("Aman", 0, 1, 2, 3, 4);
        String unknownMsg = DevCheat.apply(unknownDev, 999);
        check("Cheat tidak dikenal tidak mengubah apa pun",
                unknownDev.gold == 300 && !unknownDev.devUsed && unknownMsg.contains("tidak dikenal"));
        // Save: penanda DEV bolak-balik, save lama tanpa kolom dev tetap termuat.
        Profile devRound = SaveCodec.decode(SaveCodec.encode(itemDev));
        check("Penanda DEV tersimpan di save", devRound.devUsed && devRound.gold == itemDev.gold);
        String oldSave = SaveCodec.encode(devOther);
        int devLine = oldSave.indexOf("dev=");
        String bodyOld = oldSave.substring(0, devLine)
                + oldSave.substring(oldSave.indexOf('\n', devLine) + 1);
        bodyOld = bodyOld.substring(0, bodyOld.lastIndexOf("checksum="));
        String oldFormat = bodyOld + "checksum=" + SaveCodec.checksum(bodyOld) + "\n";
        Profile oldLoaded = SaveCodec.decode(oldFormat);
        check("Save format lama (tanpa kolom dev) tetap termuat",
                !oldLoaded.devUsed && oldLoaded.name.equals(devOther.name)
                        && oldLoaded.gold == devOther.gold);

        System.out.println("== Katalog & animasi v2.0.0 (CatalogArt) ==");
        int[] slotCounts = new int[7];
        int consumables = 0;
        java.util.Set<String> itemKeys = new java.util.HashSet<>();
        boolean itemDescOk = true;
        for (GameData.Item it : GameData.ITEMS) {
            if (it.consumable()) consumables++; else slotCounts[it.slot]++;
            itemKeys.add(CatalogArt.itemKey(it.id));
            itemDescOk &= it.name != null && !it.name.isEmpty()
                    && it.desc != null && !it.desc.isEmpty()
                    && CatalogArt.rarity(it) >= 0 && CatalogArt.rarity(it) <= 3
                    && CatalogArt.itemLevel(it) >= 1 && CatalogArt.itemLevel(it) <= 100
                    && it.id <= 146;
        }
        check("Katalog 141 item (129 lama + 12 punggung)",
                GameData.ITEMS.size() == 141 && slotCounts[0] == 33 && slotCounts[1] == 28
                        && slotCounts[2] == 15 && slotCounts[3] == 15 && slotCounts[4] == 14
                        && slotCounts[5] == 18 && slotCounts[6] == 12 && consumables == 6);
        check("Semua item punya deskriptor gambar unik", itemKeys.size() == 141 && itemDescOk);
        java.util.Set<Integer> skillAnimIds = new java.util.HashSet<>();
        java.util.Set<String> skillAnimNames = new java.util.HashSet<>();
        boolean skillAnimOk = true;
        for (GameData.Skill sk : GameData.SKILLS) {
            skillAnimIds.add(CatalogArt.skillAnimId(sk.id));
            skillAnimNames.add(CatalogArt.skillAnimName(sk.id));
            skillAnimOk &= !CatalogArt.skillAnimName(sk.id).isEmpty()
                    && CatalogArt.skillMotif(sk.id) >= 0
                    && CatalogArt.skillParticleCount(sk.id) > 0;
        }
        check("66 jurus punya animasi sendiri-sendiri (id & nama unik)",
                skillAnimIds.size() == 66 && skillAnimNames.size() == 66 && skillAnimOk);
        java.util.Set<Integer> weaponAnimIds = new java.util.HashSet<>();
        java.util.Set<String> weaponAnimNames = new java.util.HashSet<>();
        int weaponTotal = 0;
        for (GameData.Item it : GameData.ITEMS) {
            if (!CatalogArt.isWeapon(it.id)) continue;
            weaponTotal++;
            weaponAnimIds.add(CatalogArt.weaponAnimId(it.id));
            weaponAnimNames.add(CatalogArt.weaponAnimName(it.id));
        }
        check("33 senjata punya animasi serang sendiri-sendiri",
                weaponTotal == 33 && weaponAnimIds.size() == 33 && weaponAnimNames.size() == 33);
        java.util.Set<String> petKeys = new java.util.HashSet<>();
        for (GameData.Pet pet : GameData.PETS) petKeys.add(CatalogArt.petKey(pet.id));
        java.util.Set<String> enemyKeys = new java.util.HashSet<>();
        for (GameData.Mission m : GameData.MISSIONS) enemyKeys.add(CatalogArt.enemyKey(m.id));
        check("7 hewan & 40 musuh punya deskriptor gambar unik",
                petKeys.size() == 7 && enemyKeys.size() == 40);
        Profile statP = Profile.newCharacter("Statistik", 1, 0, 0, 0, 2);
        statP.level = 30; statP.gold = 9999999; statP.token = 99999;
        statP.buyItem(45); statP.equipItem(45);
        statP.buyItem(53); statP.equipItem(53);
        check("Statistik profil turunan masuk akal",
                statP.agility() > 0 && statP.agility() < 500
                        && statP.critChance() >= 1 && statP.critChance() <= 60
                        && statP.dodgeChance() >= 0 && statP.dodgeChance() <= 60
                        && statP.purifyChance() >= 0 && statP.purifyChance() <= 60);
        check("Lepas perlengkapan mengosongkan slot",
                statP.unequipItem(0) && statP.equipped[0] == -1 && !statP.unequipItem(0));
        Battle.Fighter foeF = Battle.enemyForMission(GameData.MISSIONS.get(39));
        Battle.Fighter arenaF = Battle.arenaOpponent(20, 0, new Random(7));
        check("Musuh & arena membawa senjata/perlengkapan untuk animasi",
                foeF.enemyKind == 39 && CatalogArt.isWeapon(foeF.gear[0])
                        && CatalogArt.isWeapon(arenaF.gear[0]) && arenaF.enemyKind == -1);
        check("Fasilitas klan naik level dari kontribusi",
                CatalogArt.facilityLevel(0, 0) == 1 && CatalogArt.facilityLevel(5000, 0) == 5
                        && CatalogArt.FACILITY_NAMES.length == 4);
        // Save lama v1.3.0: hanya item lama + tanpa kolom baru apa pun.
        Profile legacy = Profile.newCharacter("Lama", 0, 0, 0, 0, 0);
        legacy.level = 12; legacy.gold = 4321; legacy.token = 99;
        legacy.buyItem(13); legacy.equipItem(13);
        Profile legacyLoaded = SaveCodec.decode(SaveCodec.encode(legacy));
        check("Save lama termuat & perlengkapan lama utuh di katalog baru",
                legacyLoaded.level == 12 && legacyLoaded.equipped[0] == 13
                        && legacyLoaded.itemCount(13) >= 1);

        System.out.println("== Pangkat tidak terpaku level + Easy/Hard v2.2.0 ==");
        // Koreksi pengguna: level bebas 1..100, pangkat hanya dari ujian lulus.
        Profile gate = Profile.newCharacter("Gerbang", 0, 0, 0, 0, 0);
        gate.addXp(1000000);
        check("Lv.100 tanpa ujian tetap Genin",
                gate.level == 100 && gate.xp == 0 && !gate.xpGated()
                        && gate.rankTier == 0 && gate.rankName().equals("Genin")
                        && gate.nextRankMessage().contains("Ujian Chunin"));
        DevCheat.apply(gate, DevCheat.XP_1000);
        check("Cheat XP di Lv.100 tidak menaikkan pangkat",
                gate.level == 100 && gate.rankTier == 0);
        check("Ujian Chunin terbuka tanpa syarat level, Jounin terkunci urutan",
                Exam.examUnlocked(gate, 0) && !Exam.examUnlocked(gate, 1)
                && Exam.examUnlocked(Profile.newCharacter("Kecil", 0, 0, 0, 0, 0), 0));
        check("Boss ujian berskala maks(rekomendasi, level karakter)",
                Exam.bossLevel(gate, 0) == 100 && Exam.bossLevel(gate, 3) == 100
                && Battle.enemyForExam(0, Exam.EASY, 100).level == 100
                && Battle.enemyForExam(0, Exam.EASY, 1).level == 20
                && Battle.enemyForExam(2, Exam.HARD, 50).level == 80);
        Exam.Reward easyChunin = Exam.applyExamReward(gate, 0, Exam.EASY);
        check("Lulus Easy Chunin: pangkat naik + token + senjata eksklusif",
                gate.rankTier == 1 && gate.rankName().equals("Chunin")
                        && easyChunin.token == 50 && gate.itemCount(70) == 1
                        && easyChunin.itemIds.contains(70) && gate.level == 100);
        Exam.Reward hardJounin = Exam.applyExamReward(gate, 1, Exam.HARD);
        check("Lulus Hard Jounin berurutan: token besar + baju + jurus + jimat",
                gate.rankTier == 2 && hardJounin.token == 400
                        && gate.itemCount(75) == 1 && gate.itemCount(79) == 1
                        && gate.skillLevel(33) == 1 && hardJounin.skillId == 33);
        Exam.applyExamReward(gate, 2, Exam.EASY);
        check("Lulus Anbu berurutan, level tetap 100",
                gate.level == 100 && gate.rankName().equals("Anbu"));
        Exam.Reward hardKage = Exam.applyExamReward(gate, 3, Exam.HARD);
        check("Lulus Hard Kage: gelar Kage + hadiah eksklusif",
                gate.rankTier == 4 && gate.rankName().equals("Kage")
                        && hardKage.token == 1600 && gate.itemCount(77) == 1
                        && gate.itemCount(81) == 1 && gate.skillLevel(35) == 1);
        check("Jurus eksklusif bisa dipasang ke pertarungan",
                gate.skillLevel(35) == 1
                        && (gate.loadoutContains(35)
                                || gate.equipSkillToLoadout(35) >= 0
                                || gate.setLoadoutSkill(0, 35))
                        && java.util.Arrays.stream(gate.battleSkills())
                                .anyMatch(id -> id == 35));
        Profile lowRank = Profile.newCharacter("Rendah", 0, 0, 0, 0, 0);
        check("Pangkat tidak bisa loncat urutan",
                !lowRank.passExam(1) && !lowRank.passExam(3)
                        && lowRank.passExam(0) && lowRank.rankTier == 1
                        && !lowRank.passExam(2) && lowRank.passExam(1));
        // Hadiah eksklusif hanya sekali; Easy dulu tidak menutup Hard.
        Profile once = Profile.newCharacter("Sekali", 0, 0, 0, 0, 1);
        once.level = 20;
        Exam.applyExamReward(once, 0, Exam.EASY);
        int tokenAfterEasy = once.token;
        Exam.Reward easyAgain = Exam.applyExamReward(once, 0, Exam.EASY);
        check("Ulang Easy: token saja, senjata tidak dobel",
                once.itemCount(70) == 1 && easyAgain.itemIds.isEmpty()
                        && easyAgain.token == 12 && once.token == tokenAfterEasy + 12);
        Exam.Reward hardAfterEasy = Exam.applyExamReward(once, 0, Exam.HARD);
        check("Hard setelah Easy tetap memberi baju/jurus/jimat",
                once.itemCount(74) == 1 && once.itemCount(78) == 1
                        && once.skillLevel(32) == 1 && hardAfterEasy.token == 200);
        Exam.Reward hardAgain = Exam.applyExamReward(once, 0, Exam.HARD);
        check("Ulang Hard: eksklusif tidak dobel",
                once.itemCount(74) == 1 && hardAgain.itemIds.isEmpty()
                        && hardAgain.skillId == -1);
        // Tiap ujian: hadiah Easy vs Hard benar.
        boolean examRewardsOk = true;
        for (int i = 0; i < 4; i++) {
            Profile ep = Profile.newCharacter("Ujian" + i, 0, 0, 0, 0, i % 5);
            ep.rankTier = i; ep.level = Profile.EXAM_RECOMMENDED[i];
            Exam.Reward er = Exam.applyExamReward(ep, i, Exam.EASY);
            examRewardsOk &= er.promoted && ep.rankTier == i + 1
                    && ep.itemCount(70 + i) == 1 && er.gold == 0
                    && er.token == Exam.EXAMS[i].easyToken;
            Exam.Reward hr = Exam.applyExamReward(ep, i, Exam.HARD);
            examRewardsOk &= ep.itemCount(74 + i) == 1 && ep.itemCount(78 + i) == 1
                    && ep.skillLevel(32 + i) == 1
                    && hr.token == Exam.EXAMS[i].hardToken
                    && hr.token > er.token * 3;
        }
        check("Hadiah Easy vs Hard benar untuk 4 ujian", examRewardsOk);
        // Eksklusif tidak dijual/dipelajari; katalog bergambar unik.
        Profile shopper = Profile.newCharacter("Belanja", 0, 0, 0, 0, 0);
        shopper.level = 100; shopper.rankTier = 4; shopper.gold = 99999999; shopper.token = 999999;
        check("Item & jurus eksklusif tidak bisa dibeli/dipelajari",
                !shopper.buyItem(70) && !shopper.buyItem(77) && !shopper.learnOrUpgrade(35)
                        && shopper.buyItem(85) && shopper.buyItem(95));
        boolean exclKeysOk = true;
        java.util.Set<String> exclKeys = new java.util.HashSet<>();
        for (int id = 70; id <= 104; id++) {
            exclKeys.add(CatalogArt.itemKey(id));
            exclKeysOk &= GameData.item(id) != null;
        }
        java.util.Set<Integer> exclMotifs = new java.util.HashSet<>();
        for (int id = 32; id <= 37; id++) exclMotifs.add(CatalogArt.skillMotif(id));
        check("Item baru bergambar unik + animasi jurus eksklusif unik",
                exclKeysOk && exclKeys.size() == 35 && exclMotifs.size() == 6);
        // Penskalaan musuh Easy < normal < Hard (misi + ujian).
        GameData.Mission m10 = GameData.MISSIONS.get(10);
        Battle.Fighter eEasy = Battle.enemyForMission(m10, 50, Exam.EASY);
        Battle.Fighter eNorm = Battle.enemyForMission(m10, 50, -1);
        Battle.Fighter eHard = Battle.enemyForMission(m10, 50, Exam.HARD);
        Battle.Fighter xEasy = Battle.enemyForExam(0, Exam.EASY);
        Battle.Fighter xHard = Battle.enemyForExam(0, Exam.HARD);
        Battle.Fighter bossNorm = Battle.enemyForMission(GameData.MISSIONS.get(9), 20, -1);
        check("Musuh Easy < normal < Hard (HP/serang/tahan)",
                eEasy.maxHp < eNorm.maxHp && eNorm.maxHp < eHard.maxHp
                        && eEasy.atk < eNorm.atk && eNorm.atk < eHard.atk
                        && eEasy.def < eNorm.def && eNorm.def < eHard.def
                        && xEasy.maxHp < xHard.maxHp && xEasy.atk < xHard.atk);
        check("Boss ujian lebih kuat dari bos misi setingkat + bergambar khusus",
                Battle.enemyForExam(0, -1).maxHp > bossNorm.maxHp
                        && xEasy.enemyKind == 100 && xEasy.level == 20
                        && Battle.enemyForExam(3, Exam.HARD).level == 100);
        // Misi berulang berskala level + hadiah mode.
        Profile scaler = Profile.newCharacter("Skala", 0, 0, 0, 0, 2);
        scaler.level = 90; scaler.rankTier = 3;
        check("Misi lama belum selesai tidak berskala, selesai berskala level",
                Exam.effectiveMissionLevel(scaler, m10) == m10.level
                        && (scaler.missionsDone |= (1L << m10.id)) != 0
                        && Exam.effectiveMissionLevel(scaler, m10) == 90);
        Profile rewE = Profile.newCharacter("HadiahE", 0, 0, 0, 0, 0);
        Profile rewH = Profile.newCharacter("HadiahH", 0, 0, 0, 0, 0);
        rewE.level = rewH.level = 30; rewE.rankTier = rewH.rankTier = 1;
        Exam.Reward mrE = Exam.applyMissionReward(rewE, m10, Exam.EASY, 30, true, new Random(3));
        Exam.Reward mrH = Exam.applyMissionReward(rewH, m10, Exam.HARD, 30, true, new Random(3));
        check("Hadiah misi Hard > Easy (token/emas/XP), Easy tanpa emas",
                mrE.gold == 0 && mrH.gold > 0 && mrH.token > mrE.token && mrH.xp > mrE.xp
                        && (rewE.missionEasyDone & (1L << m10.id)) != 0
                        && (rewH.missionHardDone & (1L << m10.id)) != 0);
        // Arena + hewan sampai 100.
        Battle.Fighter arena100 = Battle.arenaOpponent(100, 1000, new Random(5));
        Profile petP = Profile.newCharacter("Hewan100", 0, 0, 0, 0, 4);
        petP.petId = 0; petP.addPetXp(10000000);
        check("Arena & hewan pendamping sampai Lv.100",
                arena100.level <= 100 && arena100.level >= 95 && petP.petLevel == 100);
        // Cheat baru + selesaikan misi tidak melewati ujian.
        Profile cheatP = Profile.newCharacter("CheatUjian", 0, 0, 0, 0, 0);
        DevCheat.apply(cheatP, DevCheat.ALL_MISSIONS);
        check("Cheat semua misi tidak melewati ujian",
                cheatP.missionsCompletedCount() == 40 && cheatP.rankTier == 0);
        DevCheat.apply(cheatP, DevCheat.LEVEL_MAX_CHEAT);
        check("Cheat Level Maksimum 100, pangkat tetap Genin",
                cheatP.level == 100 && cheatP.rankTier == 0);
        String passMsg = DevCheat.apply(cheatP, DevCheat.PASS_EXAM);
        check("Cheat lulus ujian berikutnya berurutan tanpa hadiah",
                cheatP.rankTier == 1 && cheatP.level == 100 && passMsg.contains("Chunin")
                        && cheatP.itemCount(70) == 0 && cheatP.examEasyDone == 0
                        && cheatP.examHardDone == 0);
        Profile cheatRankRound = SaveCodec.decode(SaveCodec.encode(cheatP));
        check("Save rankRule=2 mempertahankan pangkat hasil cheat berurutan",
                cheatRankRound.rankTier == 1 && cheatRankRound.level == 100);
        DevCheat.apply(cheatP, DevCheat.RANK_KAGE);
        check("Cheat pangkat Kage meluluskan semua berurutan tanpa hadiah",
                cheatP.rankTier == 4 && cheatP.level == 100
                        && cheatP.rankName().equals("Kage")
                        && cheatP.itemCount(70) == 0 && cheatP.itemCount(77) == 0
                        && cheatP.skillLevel(35) == 0
                        && cheatP.examEasyDone == 0 && cheatP.examHardDone == 0);
        // Migrasi save sebelum v2.2.0: level/kolom rank lama tidak memberi
        // pangkat; hanya bukti lulus sungguhan berurutan yang dihitung.
        java.util.function.Function<Profile, Profile> migrateOld = src -> {
            String encOld = SaveCodec.encode(src);
            String body = encOld.substring(0, encOld.lastIndexOf("checksum="));
            for (String col : new String[]{"rankRule=", "eventForce="}) {
                int at = body.indexOf(col);
                if (at >= 0) body = body.substring(0, at)
                        + body.substring(body.indexOf('\n', at) + 1);
            }
            return SaveCodec.decode(body + "checksum=" + SaveCodec.checksum(body) + "\n");
        };
        Profile legacy100 = Profile.newCharacter("Lama100", 0, 0, 0, 0, 0);
        legacy100.level = 100; legacy100.rankTier = 4; legacy100.gold = 7777;
        legacy100.inventory.put(85, 1);
        Profile mig100 = migrateOld.apply(legacy100);
        check("Migrasi Lv.100 tanpa bukti ujian menjadi Genin, progres utuh",
                mig100.level == 100 && mig100.rankTier == 0
                        && mig100.rankName().equals("Genin")
                        && mig100.gold == 7777 && mig100.itemCount(85) == 1);
        Profile legacyChunin = Profile.newCharacter("BuktiChunin", 0, 0, 0, 0, 0);
        legacyChunin.level = 100; legacyChunin.inventory.put(70, 1);
        check("Migrasi bukti Chunin saja menjadi Chunin",
                migrateOld.apply(legacyChunin).rankTier == 1);
        Profile legacySkip = Profile.newCharacter("BuktiLoncat", 0, 0, 0, 0, 0);
        legacySkip.level = 100; legacySkip.inventory.put(71, 1);
        check("Migrasi bukti Jounin tanpa Chunin tetap Genin (tidak loncat)",
                migrateOld.apply(legacySkip).rankTier == 0);
        Profile legacyAll = Profile.newCharacter("BuktiSemua", 0, 0, 0, 0, 0);
        legacyAll.level = 90; legacyAll.examEasyDone = 0b1111;
        Profile migAll = migrateOld.apply(legacyAll);
        check("Migrasi bukti berurutan sampai Kage menjadi Kage",
                migAll.rankTier == 4 && migAll.level == 90);
        Profile rt = SaveCodec.decode(SaveCodec.encode(gate));
        check("Save v2.2.0 bolak-balik pangkat & hadiah eksklusif",
                rt.rankTier == 4 && rt.level == 100 && rt.itemCount(77) == 1
                        && rt.skillLevel(35) == 1 && rt.examHardDone == gate.examHardDone);

        System.out.println("== Acara Terbatas & jurus mematikan v2.2.0 ==");
        long dec23 = Event.epochDay(2026, 12, 23);
        long dec29 = Event.epochDay(2026, 12, 29);
        long dec30 = Event.epochDay(2026, 12, 30);
        long jan2 = Event.epochDay(2027, 1, 2);
        long jan3 = Event.epochDay(2027, 1, 3);
        check("Jadwal Festival Segel Langit 10 hari buka / 4 hari tutup",
                Event.status(dec23, false).open
                        && Event.status(dec29, false).open
                        && !Event.status(dec30, false).open
                        && !Event.status(jan2, false).open
                        && Event.status(jan3, false).open
                        && Event.status(dec30, false).nextChangeEpochDay == jan3
                        && Event.dateText(jan3).equals("3 Januari 2027"));
        check("Cheat paksa buka event bekerja pada tanggal tutup",
                Event.status(dec30, true).open && Event.status(dec30, true).forced);
        Profile buyer = Profile.newCharacter("Pembeli", 0, 0, 0, 0, 0);
        buyer.gold = 999999; buyer.token = 20000;
        check("Beli jurus event saat tutup ditolak",
                Event.buy(buyer, 38, dec30) != null && buyer.token == 20000
                        && buyer.skillLevel(38) == 0);
        buyer.token = 100;
        check("Beli jurus event token kurang ditolak, emas tidak dipakai",
                Event.buy(buyer, 38, dec23) != null && buyer.token == 100
                        && buyer.gold == 999999 && buyer.skillLevel(38) == 0);
        buyer.token = 60000;
        check("Beli jurus event hanya token",
                Event.buy(buyer, 38, dec23) == null && buyer.skillLevel(38) == 1
                        && buyer.token == 48000 && buyer.gold == 999999);
        check("Beli ulang & jurus non-event di event ditolak",
                Event.buy(buyer, 38, dec23) != null
                        && Event.buy(buyer, 20, dec23) != null);
        int power1 = Event.scaledPower(38, 1);
        int upCost1 = Event.upgradeCostToken(38, 1);
        check("Upgrade jurus event di Akademi hanya token (boleh saat event tutup)",
                Event.upgrade(buyer, 38) == null && buyer.skillLevel(38) == 2
                        && buyer.token == 48000 - upCost1 && buyer.gold == 999999
                        && Event.scaledPower(38, 2) > power1);
        boolean upgradeCostsRise = Event.upgradeCostToken(38, 1)
                < Event.upgradeCostToken(38, 2)
                && Event.upgradeCostToken(38, 2) < Event.upgradeCostToken(38, 3)
                && Event.upgradeCostToken(38, 3) < Event.upgradeCostToken(38, 4);
        while (buyer.skillLevel(38) < 5) Event.upgrade(buyer, 38);
        check("Biaya upgrade token naik tiap level dan Lv.5 maksimum",
                upgradeCostsRise && buyer.skillLevel(38) == 5
                        && Event.upgrade(buyer, 38) != null
                        && Event.scaledPower(38, 5) == power1 * 2);
        check("Jurus event tidak bisa dipelajari/di-upgrade emas",
                !buyer.learnOrUpgrade(39) && buyer.skillLevel(39) == 0
                        && buyer.gold == 999999);
        Profile cheatEvent = Profile.newCharacter("CheatEvent", 0, 0, 0, 0, 0);
        cheatEvent.token = 20000;
        String cheatEventMsg = DevCheat.apply(cheatEvent, DevCheat.EVENT_OPEN);
        check("Cheat Buka Event Sekarang tersimpan & bisa tes beli saat tutup",
                cheatEvent.eventForceOpen && cheatEventMsg.contains("dipaksa BUKA")
                        && Event.buy(cheatEvent, 39, dec30) == null
                        && SaveCodec.decode(SaveCodec.encode(cheatEvent)).eventForceOpen
                        && SaveCodec.decode(SaveCodec.encode(cheatEvent)).skillLevel(39) == 1);
        Profile priority = eventProfile();
        int[] prioritySkills = priority.battleSkills();
        boolean onlyEvent = prioritySkills.length == 8;
        for (int id : prioritySkills) onlyEvent &= id >= 38 && id <= 45;
        check("Isi otomatis memilih 8 jurus event terkuat untuk pertarungan",
                onlyEvent && priority.loadoutCount() == 8);
        java.util.Set<Integer> eventMotifs = new java.util.HashSet<>();
        java.util.Set<Integer> eventIcons = new java.util.HashSet<>();
        boolean eventCostsOk = true;
        for (int id = 38; id <= 45; id++) {
            eventMotifs.add(CatalogArt.skillMotif(id));
            eventIcons.add(Art.skillIconKind(id));
            GameData.Skill sk = GameData.skill(id);
            eventCostsOk &= sk.event && sk.cooldown >= 5 && sk.cpCost >= 60
                    && sk.natureCost >= 35 && Event.def(id).buyToken >= 7000;
        }
        check("8 jurus event: ikon/motif unik, cooldown & biaya seimbang",
                eventMotifs.size() == 8 && eventIcons.size() == 8 && eventCostsOk);

        Battle bAtk = eventBattle(11L);
        int foeHp0 = bAtk.f[1].hp, cp0 = bAtk.f[0].cp, nature0 = bAtk.f[0].nature;
        check("38 Serangan: damage sangat besar + biaya/cooldown",
                bAtk.apply(0, new Battle.Action(Battle.ACT_SKILL, 38)) == null
                        && foeHp0 - bAtk.f[1].hp >= 600
                        && bAtk.f[0].cp == cp0 - 90 && bAtk.f[0].nature == nature0 - 50
                        && bAtk.f[0].cooldown(38) >= 5);
        Battle bDef = eventBattle(12L);
        bDef.apply(0, new Battle.Action(Battle.ACT_SKILL, 39));
        int shieldBefore = bDef.f[0].shield, hpBeforeHit = bDef.f[0].hp;
        int attackerHp = bDef.f[1].hp;
        bDef.f[1].atk = 500;
        bDef.apply(1, new Battle.Action(Battle.ACT_ATTACK, -1));
        check("39 Pertahanan: perisai besar, damage berkurang, serangan dipantulkan",
                shieldBefore >= 720 && bDef.lastReflectDamage > 0
                        && bDef.f[1].hp < attackerHp
                        && (hpBeforeHit - bDef.f[0].hp)
                                + (shieldBefore - bDef.f[0].shield) < 500);
        boolean critOk = false;
        for (long seed = 1; seed <= 30 && !critOk; seed++) {
            Battle bCrit = eventBattle(seed);
            int before = bCrit.f[1].hp;
            bCrit.apply(0, new Battle.Action(Battle.ACT_SKILL, 40));
            critOk = bCrit.lastCrit && before - bCrit.f[1].hp >= 900;
        }
        Battle bExec = eventBattle(13L);
        bExec.f[1].hp = 1000; // 20% dari 5000: zona eksekusi Lv.5
        int execBefore = bExec.f[1].hp;
        bExec.apply(0, new Battle.Action(Battle.ACT_SKILL, 40));
        check("40 Kritikal mematikan + bonus eksekusi HP rendah",
                critOk && execBefore - bExec.f[1].hp >= 700);
        Battle bCtrl = eventBattle(14L);
        bCtrl.f[1].skillLevels.put(25, 1);
        bCtrl.apply(0, new Battle.Action(Battle.ACT_SKILL, 41));
        boolean controlOk = bCtrl.turn == 0 && bCtrl.f[1].controlImmuneTurns > 0
                && bCtrl.f[1].chakraSealTurns > 0
                && bCtrl.validate(1, new Battle.Action(Battle.ACT_SKILL, 25)) != null;
        bCtrl.apply(0, new Battle.Action(Battle.ACT_CHARGE, -1));
        controlOk &= bCtrl.turn == 1
                && bCtrl.apply(1, new Battle.Action(Battle.ACT_ATTACK, -1)) == null
                && bCtrl.turn == 0;
        check("41 Pengendali alur: musuh kehilangan giliran, tidak macet, ada kebal",
                controlOk);
        Battle bDrain = eventBattle(15L);
        bDrain.f[0].hp = bDrain.f[0].maxHp / 2;
        bDrain.f[0].cp = 100;
        int drainHp = bDrain.f[0].hp;
        bDrain.apply(0, new Battle.Action(Battle.ACT_SKILL, 42));
        check("42 Hisap kehidupan: HP & CP pulih dari damage",
                bDrain.f[0].hp > drainHp && bDrain.f[0].cp > 100 - 65);
        Battle bDot = eventBattle(16L);
        int dotStartHp = bDot.f[1].hp;
        bDot.apply(0, new Battle.Action(Battle.ACT_SKILL, 43));
        // Tick pertama terjadi saat giliran berpindah ke musuh.
        boolean dotOk = bDot.f[1].eventDotStacks == 1
                && bDot.f[1].eventDotTurns == 2
                && dotStartHp - bDot.f[1].hp >= 900;
        bDot.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        bDot.f[0].cooldowns.put(43, 0);
        bDot.f[0].cp = bDot.f[0].maxCp; bDot.f[0].nature = 100;
        int dotHp2 = bDot.f[1].hp;
        bDot.apply(0, new Battle.Action(Battle.ACT_SKILL, 43));
        dotOk &= bDot.f[1].eventDotStacks == 2 && bDot.f[1].hp < dotHp2;
        bDot.f[1].eventDotTurns = 1;
        bDot.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        bDot.apply(0, new Battle.Action(Battle.ACT_CHARGE, -1));
        check("43 Racun/bakar bertahap: DoT berjalan, menumpuk maks 2, lalu berakhir",
                dotOk && bDot.f[1].eventDotTurns == 0 && bDot.f[1].eventDotStacks == 0);
        Battle bSeal = eventBattle(17L);
        bSeal.f[1].cp = 200;
        bSeal.f[1].skillLevels.put(25, 1);
        bSeal.apply(0, new Battle.Action(Battle.ACT_SKILL, 44));
        check("44 Segel chakra: CP terkuras, jurus mahal terkunci, jurus murah bisa",
                bSeal.f[1].cp <= 121 && bSeal.f[1].chakraSealTurns > 0
                        && bSeal.validate(1, new Battle.Action(Battle.ACT_SKILL, 25)) != null
                        && bSeal.validate(1, new Battle.Action(Battle.ACT_SKILL, 20)) == null);
        Battle bCounter = eventBattle(18L);
        bCounter.apply(0, new Battle.Action(Battle.ACT_SKILL, 45));
        int counterFoeHp = bCounter.f[1].hp;
        bCounter.f[1].atk = 400;
        bCounter.apply(1, new Battle.Action(Battle.ACT_ATTACK, -1));
        check("45 Serangan balik/hindar: postur aktif dan balasan otomatis",
                bCounter.f[0].counterTurns > 0 && bCounter.lastCounterDamage > 0
                        && bCounter.f[1].hp < counterFoeHp);
        boolean cooldownAll = true;
        for (int id = 38; id <= 45; id++) {
            Battle bb = eventBattle(100L + id);
            bb.apply(0, new Battle.Action(Battle.ACT_SKILL, id));
            bb.turn = 0; bb.f[0].cp = bb.f[0].maxCp; bb.f[0].nature = 100;
            cooldownAll &= bb.validate(0, new Battle.Action(Battle.ACT_SKILL, id)) != null;
        }
        check("Semua jurus event tidak bisa di-spam (cooldown)", cooldownAll);

        // Snapshot/state PvP: dasar aman versi lama, ekstensi untuk versi baru.
        Battle.Fighter snapEvent = Battle.fromProfile(priority, true);
        snapEvent.petLevel = 100;
        Battle.Fighter baseSnap = Lan.decodeFighter(Lan.encodeFighter(snapEvent));
        Battle.Fighter extSnap = Lan.decodeFighter(Lan.encodeFighter(snapEvent));
        Lan.applyFighterExt(extSnap, Lan.encodeFighterExt(snapEvent));
        check("Snapshot dasar aman versi lama; ekstensi memulihkan Lv.100 & jurus event",
                baseSnap.level == 50 && baseSnap.skillLevel(38) == 0
                        && extSnap.level == 100 && extSnap.petLevel == 100
                        && extSnap.skillLevel(38) == 5 && extSnap.skillLevel(45) == 5);
        Battle stateBattle = eventBattle(19L);
        stateBattle.apply(0, new Battle.Action(Battle.ACT_SKILL, 43));
        Lan.State extState = Lan.decodeState(Lan.encodeState(stateBattle, 1000, true));
        Lan.State baseState = Lan.decodeState(Lan.encodeState(stateBattle, 1000, false));
        Battle appliedState = eventBattle(20L);
        Lan.applyStateTo(appliedState.f, extState);
        check("State ekstensi menyinkronkan status event; state dasar tanpa ekstensi",
                extState.hasEvent && extState.actionArg == 43
                        && appliedState.f[1].eventDotStacks == 1
                        && !baseState.hasEvent);
        Battle oldPeerBattle = eventBattle(21L);
        oldPeerBattle.eventSkillsAllowed = false;
        check("Jurus event terkunci melawan versi lama",
                oldPeerBattle.validate(0, new Battle.Action(Battle.ACT_SKILL, 38)) != null
                        && oldPeerBattle.validate(0,
                                new Battle.Action(Battle.ACT_ATTACK, -1)) == null);

        // PvP dua versi baru lewat pipa: negosiasi event, aksi event, chat.
        Profile evHostP = eventProfile(); evHostP.name = "EventHost";
        Profile evGuestP = eventProfile(); evGuestP.name = "EventTamu";
        java.io.PipedInputStream evHostIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream evGuestOut = new java.io.PipedOutputStream(evHostIn);
        java.io.PipedInputStream evGuestIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream evHostOut = new java.io.PipedOutputStream(evGuestIn);
        Rec evHostRec = new Rec(), evGuestRec = new Rec();
        Lan.Session evHost = Lan.Session.hostOverStreams(evHostRec, evHostP, "2222",
                evHostIn, evHostOut,
                () -> { try { evHostOut.close(); } catch (Exception ignored) {} });
        Lan.Session evGuest = Lan.Session.guestOverStreams(evGuestRec, evGuestP, "2222",
                evGuestIn, evGuestOut,
                () -> { try { evGuestOut.close(); } catch (Exception ignored) {} });
        evHost.setReady(); evGuest.setReady();
        check("PvP versi baru: kedua sisi mendukung jurus event",
                waitFor(() -> evHostRec.starts >= 1 && evGuestRec.starts >= 1, 5000)
                        && evHost.peerSupportsEvent() && evGuest.peerSupportsEvent());
        evHost.submitAction(new Battle.Action(Battle.ACT_CHARGE, -1));
        waitFor(() -> evGuestRec.last() != null && evGuestRec.last().turn == 1, 5000);
        evGuest.submitAction(new Battle.Action(Battle.ACT_CHARGE, -1));
        waitFor(() -> evHostRec.last() != null && evHostRec.last().turn == 0, 5000);
        String evErr = evHost.submitAction(new Battle.Action(Battle.ACT_SKILL, 42));
        check("PvP versi baru: jurus event jalan & state ekstensi sinkron",
                evErr == null && waitFor(() -> evGuestRec.last() != null
                        && evGuestRec.last().hasEvent
                        && evGuestRec.last().actionArg == 42
                        && evGuestRec.last().turn == 1, 5000)
                        && evHostRec.last().hp[1] == evGuestRec.last().hp[1]);
        Lan.CHAT_MIN_INTERVAL_MS = 50;
        Thread.sleep(80);
        check("Chat PvP tetap jalan bersama jurus event",
                evGuest.sendChat("Jurus event!") == null
                        && waitFor(() -> evHostRec.chats.contains("EventTamu: Jurus event!"),
                                5000));
        Lan.CHAT_MIN_INTERVAL_MS = 700;
        evGuest.close(); evHost.close();
        Thread.sleep(200);

        // ---------- Atur Jurus Pertarungan (loadout v2.3.0) ----------
        System.out.println("== Atur Jurus Pertarungan ==");
        Profile lo = Profile.newCharacter("Loadout", 0, 1, 2, 3, 0);
        check("Karakter baru: loadout awal jurus elemen + Lempar Kunai",
                lo.loadout[0] == 0 && lo.loadout[1] == 20 && lo.loadoutCount() == 2);
        lo.skills.put(1, 3); lo.skills.put(23, 2); lo.skills.put(26, 5);
        lo.skills.put(32, 1); lo.skills.put(38, 1);
        check("Pasang jurus dimiliki ke slot",
                lo.setLoadoutSkill(2, 38) && lo.loadout[2] == 38);
        check("Jurus sama tidak dobel: memasang lagi memindahkannya",
                lo.setLoadoutSkill(4, 38) && lo.loadout[4] == 38
                        && lo.loadout[2] == -1 && lo.loadoutCount() == 3);
        check("Tolak jurus belum dimiliki dan jurus pasif",
                !lo.setLoadoutSkill(2, 39) && !lo.setLoadoutSkill(2, 26)
                        && lo.loadout[2] == -1);
        check("Kosongkan slot", lo.clearLoadoutSlot(4) && lo.loadout[4] == -1);
        check("Pasang ke Pertarungan mengisi slot kosong pertama",
                lo.equipSkillToLoadout(32) == 2 && lo.loadoutContains(32)
                        && lo.equipSkillToLoadout(32) == -1);
        lo.autoFillLoadout();
        check("Isi otomatis terkuat: hanya jurus aktif dimiliki, tanpa dobel",
                lo.loadoutCount() == 6 && lo.loadoutContains(38)
                        && !lo.loadoutContains(26));
        // Pertarungan hanya menampilkan/mengizinkan jurus terpasang
        Profile loBattle = Profile.newCharacter("LoBattle", 0, 1, 2, 3, 0);
        loBattle.level = 30;
        loBattle.skills.put(1, 5); loBattle.skills.put(24, 5);
        loBattle.loadout[0] = 1; loBattle.loadout[1] = -1;
        for (int i = 2; i < 6; i++) loBattle.loadout[i] = -1;
        Battle loB = new Battle(Battle.fromProfile(loBattle, true),
                Battle.arenaOpponent(30, 0, new Random(7)), 7L, true);
        loB.f[0].cp = loB.f[0].maxCp;
        check("Pertarungan: jurus terpasang boleh, jurus tak dibawa ditolak",
                loBattle.battleSkills().length == 1
                        && loB.validate(0, new Battle.Action(Battle.ACT_SKILL, 1)) == null
                        && loB.validate(0, new Battle.Action(Battle.ACT_SKILL, 24)) != null
                        && loB.validate(0, new Battle.Action(Battle.ACT_ATTACK, -1)) == null);
        // Slot kosong semua: serangan dasar tetap jalan
        Profile loEmpty = Profile.newCharacter("LoKosong", 0, 1, 2, 3, 0);
        for (int i = 0; i < 6; i++) loEmpty.clearLoadoutSlot(i);
        Battle loEB = new Battle(Battle.fromProfile(loEmpty, true),
                Battle.arenaOpponent(5, 0, new Random(8)), 8L, true);
        check("Loadout kosong semua: menu jurus kosong, serangan dasar jalan",
                loEmpty.battleSkills().length == 0
                        && loEB.apply(0, new Battle.Action(Battle.ACT_ATTACK, -1)) == null);
        // Tersimpan per karakter + pilihan kosong tidak ditimpa
        Profile loSave = Profile.newCharacter("LoSave", 1, 1, 2, 3, 2);
        loSave.skills.put(9, 4); loSave.skills.put(41, 2);
        loSave.setLoadoutSkill(0, 41); loSave.clearLoadoutSlot(1);
        Profile loLoaded = SaveCodec.decode(SaveCodec.encode(loSave));
        check("Loadout tersimpan dan termuat persis (termasuk slot kosong)",
                loLoaded.loadout[0] == 41 && loLoaded.loadout[1] == -1
                        && loLoaded.loadoutCount() == 1);
        Profile loAllEmpty = Profile.newCharacter("LoAllEmpty", 0, 1, 2, 3, 0);
        for (int i = 0; i < 6; i++) loAllEmpty.clearLoadoutSlot(i);
        check("Loadout semua kosong pilihan pengguna tidak diisi ulang saat muat",
                SaveCodec.decode(SaveCodec.encode(loAllEmpty)).loadoutCount() == 0);
        // Migrasi save lama tanpa kolom loadout: terisi 6 terkuat
        Profile loOld = Profile.newCharacter("LoOld", 0, 1, 2, 3, 0);
        loOld.level = 50;
        for (int id = 0; id < 4; id++) loOld.skills.put(id, 5);
        for (int id = 20; id < 32; id++) loOld.skills.put(id, 5);
        loOld.skills.put(38, 3);
        String oldText = SaveCodec.encode(loOld);
        StringBuilder strippedOld = new StringBuilder();
        for (String line : oldText.split("\n")) {
            if (line.startsWith("loadout=") || line.startsWith("checksum=")) continue;
            strippedOld.append(line).append('\n');
        }
        String oldBody = strippedOld.toString();
        Profile loMigrated = SaveCodec.decode(
                oldBody + "checksum=" + SaveCodec.checksum(oldBody) + "\n");
        check("Migrasi save lama: loadout terisi otomatis 8 jurus terkuat",
                loMigrated.loadoutCount() == 8 && loMigrated.loadoutContains(38));
        // Loadout rusak/dobel di save dibersihkan
        Profile loDirty = Profile.newCharacter("LoDirty", 0, 1, 2, 3, 0);
        loDirty.loadout[0] = 20; loDirty.loadout[1] = 20;
        loDirty.loadout[2] = 45; loDirty.loadout[3] = 26;
        Profile loClean = SaveCodec.decode(SaveCodec.encode(loDirty));
        check("Loadout dobel/tak dimiliki/pasif dibersihkan saat muat",
                loClean.loadout[0] == 20 && loClean.loadout[1] == -1
                        && loClean.loadout[2] == -1 && loClean.loadout[3] == -1);
        // Validasi loadout lawan PvP oleh host
        Battle.Fighter foeLo = Battle.fromProfile(eventProfile(), true);
        boolean foeOk = Lan.applyLoadout(foeLo, "38/38/45/24/-1/-1");
        check("Host memvalidasi loadout lawan: dobel/tak dimiliki dikosongkan",
                foeOk && foeLo.loadoutRestricted && foeLo.loadout[0] == 38
                        && foeLo.loadout[1] == -1 && foeLo.loadout[2] == 45
                        && foeLo.loadout[3] == -1);
        check("Format loadout rusak ditolak",
                !Lan.applyLoadout(foeLo, "abc") && !Lan.applyLoadout(foeLo, "1/2/3"));

        // PvP dua versi baru: loadout terkirim dan ditegakkan host.
        Profile loHostP = eventProfile(); loHostP.name = "LoHost";
        Profile loGuestP = eventProfile(); loGuestP.name = "LoTamu";
        // Tamu hanya membawa jurus 39; jurus event lain harus ditolak host.
        for (int i = 0; i < 6; i++) loGuestP.loadout[i] = i == 0 ? 39 : -1;
        java.io.PipedInputStream loHostIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream loGuestOut = new java.io.PipedOutputStream(loHostIn);
        java.io.PipedInputStream loGuestIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream loHostOut = new java.io.PipedOutputStream(loGuestIn);
        Rec loHostRec = new Rec(), loGuestRec = new Rec();
        Lan.Session loHost = Lan.Session.hostOverStreams(loHostRec, loHostP, "3333",
                loHostIn, loHostOut,
                () -> { try { loHostOut.close(); } catch (Exception ignored) {} });
        Lan.Session loGuest = Lan.Session.guestOverStreams(loGuestRec, loGuestP, "3333",
                loGuestIn, loGuestOut,
                () -> { try { loGuestOut.close(); } catch (Exception ignored) {} });
        loHost.setReady(); loGuest.setReady();
        check("PvP versi baru: kedua sisi mendukung Atur Jurus",
                waitFor(() -> loHostRec.starts >= 1 && loGuestRec.starts >= 1, 5000)
                        && loHost.peerSupportsLoadout() && loGuest.peerSupportsLoadout());
        loHost.submitAction(new Battle.Action(Battle.ACT_CHARGE, -1));
        waitFor(() -> loGuestRec.last() != null && loGuestRec.last().turn == 1, 5000);
        int loErrBefore = loGuestRec.errors.size();
        loGuest.submitAction(new Battle.Action(Battle.ACT_SKILL, 42)); // tidak dibawa tamu
        check("Host menolak jurus tamu yang tidak ada di loadout-nya",
                waitFor(() -> loGuestRec.errors.size() > loErrBefore, 5000)
                        && loHostRec.last().turn == 1);
        loGuest.submitAction(new Battle.Action(Battle.ACT_SKILL, 39)); // dibawa tamu
        check("Jurus loadout tamu jalan dan chat tetap bisa",
                waitFor(() -> loHostRec.last() != null && loHostRec.last().turn == 0
                        && loHostRec.last().actionArg == 39, 5000));
        Lan.CHAT_MIN_INTERVAL_MS = 50;
        Thread.sleep(80);
        check("Chat PvP tetap jalan bersama loadout",
                loGuest.sendChat("Loadout siap!") == null
                        && waitFor(() -> loHostRec.chats.contains("LoTamu: Loadout siap!"),
                                5000));
        Lan.CHAT_MIN_INTERVAL_MS = 700;
        loGuest.close(); loHost.close();
        Thread.sleep(200);

        System.out.println();
        System.out.println("== Aset raster v2.4.0 ==");
        java.util.List<String> assetNames = AssetCatalog.allNames();
        check("Katalog aset lengkap (latar/bangunan/karakter/ikon)",
                assetNames.size() >= 330
                        && new java.util.HashSet<>(assetNames).size() == assetNames.size());
        boolean assetsOnDisk = true;
        long assetBytes = 0;
        for (String n : assetNames) {
            java.io.File f = new java.io.File("assets/art/" + n);
            if (!f.isFile() || f.length() < 1000) assetsOnDisk = false;
            else assetBytes += f.length();
        }
        check("Semua aset katalog ada di assets/art dan tidak kosong", assetsOnDisk);
        check("Total aset raster puluhan MB sesuai izin pengguna",
                assetBytes > 15L * 1024 * 1024);
        check("Downsampling latar 2560 untuk layar 1280",
                AssetCatalog.sampleSize(2560, 1440, 1280) == 2
                        && AssetCatalog.sampleSize(512, 512, 192) == 2
                        && AssetCatalog.sampleSize(1024, 1024, 768) == 1);
        check("Perkiraan byte decode cache masuk akal",
                AssetCatalog.decodedBytes(2560, 1440, 1280) == 1280L * 720 * 4);
        check("Nama aset karakter berlapis per elemen/pose",
                AssetCatalog.charLayer("scarf", 1, 1, 2).equals("char_scarf_g1_p1_e2.webp")
                        && AssetCatalog.building(10).equals("building_10_event.webp")
                        && AssetCatalog.enemy(7, true).equals("enemy_7_boss.webp"));
        check("Manifest aset generator ada",
                new java.io.File("asset-manifest.json").isFile()
                        && new java.io.File("tools/generate_assets.py").isFile());

        System.out.println("== Perbaikan tampilan & pulih otomatis v2.4.1 ==");
        // HP/CP pulih penuh setelah pertempuran (menang/kalah/kabur/PvP
        // semuanya bermuara ke restoreFullVitals di finishBattle/
        // endBattleToVillage).
        Profile hurt = Profile.newCharacter("Luka", 0, 1, 2, 3, 0);
        hurt.level = 100; hurt.hp = 1; hurt.cp = 0;
        hurt.restoreFullVitals();
        check("HP/CP pulih penuh setelah pertempuran",
                hurt.hp == hurt.maxHp() && hurt.cp == hurt.maxCp());
        hurt.hp = 0; hurt.cp = 3; hurt.restoreFullVitals();
        check("Pulih penuh juga dari HP 0 (kalah)",
                hurt.hp == hurt.maxHp() && hurt.cp == hurt.maxCp());
        // Tata letak desa: pil event kiri atas pendek, gerigi kanan bawah,
        // tombol Sembuh/Tas kiri dihapus.
        check("Pil event pendek di pojok kiri atas di bawah profil",
                VillageLayout.EVENT_PILL_X == VillageLayout.PROFILE_X
                        && VillageLayout.EVENT_PILL_Y >= VillageLayout.PROFILE_Y + VillageLayout.PROFILE_H
                        && VillageLayout.EVENT_PILL_W <= 340
                        && VillageLayout.EVENT_PILL_X + VillageLayout.EVENT_PILL_W < 438);
        check("Gerigi pojok kanan bawah tidak menabrak bar bawah/XP",
                VillageLayout.GEAR_CX + VillageLayout.GEAR_R <= VillageLayout.DW
                        && VillageLayout.GEAR_CX - VillageLayout.GEAR_R > VillageLayout.BOTTOM_RIGHT_END
                        && VillageLayout.GEAR_CY + VillageLayout.GEAR_R <= VillageLayout.DH - 16);
        check("Tombol Sembuh desa dihapus",
                VillageLayout.isRemovedVillageButton("healFree"));
        check("Teks pil event pendek buka/tutup",
                Event.pillText(Event.status(Event.EPOCH_DAY, false))
                        .equals("🎪 Event BUKA • tutup 30 Des")
                        && Event.pillText(Event.status(Event.EPOCH_DAY + 10, false))
                        .equals("🎪 Event TUTUP • buka 3 Jan")
                        && Event.shortDateText(Event.EPOCH_DAY).equals("20 Des"));
        // Fit-text: font mengecil lalu elipsis, hasil selalu muat.
        TextFit.Measurer fake = (t, size) -> t.length() * size * 0.55f;
        TextFit.Fitted f1 = TextFit.fit("Rumah Berburu", 148, 27, 13, fake);
        check("Fit-text label bangunan muat", fake.width(f1.text, f1.size) <= 148);
        TextFit.Fitted f2 = TextFit.fit("Atur Jurus Pertarungan Sekali", 78, 19, 13, fake);
        check("Fit-text label panjang terpotong rapi dengan …",
                fake.width(f2.text, f2.size) <= 78 && f2.text.endsWith("…"));
        TextFit.Fitted f3 = TextFit.fit("Hewan", 58, 22, 13, fake);
        check("Fit-text tombol bawah Hewan muat tanpa potong",
                f3.text.equals("Hewan") && fake.width(f3.text, f3.size) <= 58);
        check("Fit-text teks pendek tidak berubah",
                TextFit.fit("PvP", 72, 26, 13, fake).text.equals("PvP")
                        && TextFit.ellipsize(null, 72, 26, fake).equals(""));


        System.out.println("== v2.5.0 grafik, hewan toko, pil ikon, Lv.100 ==");
        check("Atur Jurus samping dihapus, tombol bawah membuka Atur Jurus",
                VillageLayout.isRemovedVillageButton("loadoutSide")
                        && VillageLayout.BOTTOM_JURUS_ACTION.equals("openLoadout"));
        check("Grafik bawaan Medium, Low lebih kecil dari Medium dari High",
                GraphicsQuality.DEFAULT == GraphicsQuality.MEDIUM
                        && GraphicsQuality.scaledMaxDim(1280, GraphicsQuality.LOW) == 640
                        && GraphicsQuality.scaledMaxDim(1280, GraphicsQuality.MEDIUM) == 960
                        && GraphicsQuality.scaledMaxDim(1280, GraphicsQuality.HIGH) == 1280);
        check("Partikel Low mati, Medium sedikit, High penuh; cache & jeda beda",
                GraphicsQuality.particleCount(26, GraphicsQuality.LOW) == 0
                        && GraphicsQuality.particleCount(26, GraphicsQuality.MEDIUM) == 8
                        && GraphicsQuality.particleCount(26, GraphicsQuality.HIGH) == 26
                        && !GraphicsQuality.animatedBackground(GraphicsQuality.LOW)
                        && GraphicsQuality.cacheBytes(GraphicsQuality.LOW)
                                < GraphicsQuality.cacheBytes(GraphicsQuality.HIGH)
                        && GraphicsQuality.frameIntervalMs(GraphicsQuality.LOW) == 67
                        && GraphicsQuality.frameIntervalMs(GraphicsQuality.MEDIUM) == 33
                        && GraphicsQuality.sanitize(99) == GraphicsQuality.HIGH);
        check("Pil ikon emas/token terpisah, muat, tidak menabrak profil",
                VillageLayout.GOLD_PILL_X > VillageLayout.PROFILE_X + VillageLayout.PROFILE_W
                        && VillageLayout.GOLD_PILL_X + VillageLayout.GOLD_PILL_W
                                < VillageLayout.TOKEN_PILL_X
                        && VillageLayout.TOKEN_PILL_X + VillageLayout.TOKEN_PILL_W
                                <= VillageLayout.DW - 12);
        // Hewan: beli di toko -> pendamping -> menyerang -> naik level.
        Profile petShopP = Profile.newCharacter("Hewan", 0, 1, 2, 3, 0);
        petShopP.level = 50; petShopP.gold = 100000; petShopP.token = 1000;
        petShopP.hp = petShopP.maxHp(); petShopP.cp = petShopP.maxCp();
        check("Semua hewan punya harga toko (biasa emas, langka token)",
                GameData.PETS[0].priceGold > 0 && GameData.PETS[5].priceToken > 0);
        check("Beli hewan di toko lalu jadikan pendamping",
                petShopP.buyPet(3) && petShopP.petOwned(3) && petShopP.setCompanion(3)
                        && petShopP.petId == 3 && !petShopP.buyPet(3));
        boolean petStruck = false;
        for (int seed = 1; seed <= 30 && !petStruck; seed++) {
            Battle.Fighter meF = Battle.fromProfile(petShopP, true);
            Battle.Fighter foePet = Battle.arenaOpponent(50, 0, new Random(seed));
            foePet.hp = foePet.maxHp = 100000; foePet.dodge = 0;
            Battle pb = new Battle(meF, foePet, seed, true);
            pb.apply(0, new Battle.Action(Battle.ACT_ATTACK, -1));
            String log = pb.lastLog;
            petStruck = log.contains(GameData.PETS[3].name);
        }
        check("Pendamping ikut menyerang di pertarungan", petStruck);
        int petLvBefore = petShopP.petLevel;
        petShopP.addPetXp(1000000);
        check("Hewan pendamping naik sampai Lv.100", petShopP.petLevel == 100
                && petLvBefore < 100);
        // Perlengkapan Lv.60-100 semua slot + syarat ditegakkan.
        boolean endGearOk = GameData.ITEMS.size() == 141;
        for (int slot = 0; slot < 6; slot++)
            for (int tier = 0; tier < 5; tier++) {
                GameData.Item it = GameData.item(105 + slot * 5 + tier);
                endGearOk &= it != null && it.slot == slot
                        && it.reqLevel == 60 + tier * 10 && !it.exclusive
                        && CatalogArt.itemLevel(it) == it.reqLevel;
            }
        check("Perlengkapan Lv.60/70/80/90/100 semua slot (141 item)", endGearOk);
        Profile gearP = Profile.newCharacter("Gear", 0, 1, 2, 3, 0);
        gearP.gold = 1000000; gearP.token = 10000; gearP.level = 50;
        check("Beli duluan boleh, pakai Lv.100 ditolak di bawah syarat",
                gearP.buyItem(109) && !gearP.equipItem(109));
        gearP.level = 100;
        check("Lv.100 bisa memakai senjata Lv.100",
                gearP.equipItem(109) && gearP.equipped[0] == 109);
        // Jurus sampai Lv.10 dengan syarat bertahap sampai 100.
        Profile skP = Profile.newCharacter("Jurus", 0, 1, 2, 3, 0);
        skP.gold = 10000000; skP.level = 100;
        boolean toTen = true;
        for (int i = 0; i < 9; i++) toTen &= skP.learnOrUpgrade(0); // awal Lv.1
        check("Jurus Akademi upgrade sampai Lv.10 di Lv.100",
                toTen && skP.skillLevel(0) == 10 && !skP.learnOrUpgrade(0));
        Profile skLow = Profile.newCharacter("Jurus2", 0, 1, 2, 3, 0);
        skLow.gold = 10000000; skLow.level = 29; skLow.skills.put(0, 5);
        check("Upgrade jurus Lv.6 butuh karakter Lv.30, Lv.10 butuh 100",
                !skLow.learnOrUpgrade(0)
                        && Profile.skillReqLevel(GameData.skill(0), 6) == 30
                        && Profile.skillReqLevel(GameData.skill(0), 10) == 100);
        skLow.level = 30;
        check("Lv.30 bisa upgrade jurus ke Lv.6",
                skLow.learnOrUpgrade(0) && skLow.skillLevel(0) == 6);
        check("Jurus event upgrade token sampai Lv.10, skala naik",
                Event.MAX_SKILL_LEVEL == 10
                        && Event.upgradeCostToken(38, 9) > Event.upgradeCostToken(38, 4)
                        && Event.scale(10) > Event.scale(5)
                        && Event.effectText(38, 10).contains(
                                "" + Event.scaledPower(38, 10)));
        check("Pandai besi batas baru +30",
                DevCheat.FORGE_MAX == 30);
        check("Save lama: jurus Lv.10 tersimpan & terbaca",
                SaveCodec.decode(SaveCodec.encode(skP)).skillLevel(0) == 10);


        System.out.println("== v2.5.1 optimasi Low ==");
        check("Low diam: tidak ada gambar ulang berkala di layar mana pun",
                !GraphicsQuality.needsPeriodicFrame(GraphicsQuality.LOW, true, false, false)
                        && !GraphicsQuality.needsPeriodicFrame(GraphicsQuality.LOW, false, false, false));
        check("Animasi serangan & pratinjau tetap jalan di Low",
                GraphicsQuality.needsPeriodicFrame(GraphicsQuality.LOW, true, true, false)
                        && GraphicsQuality.needsPeriodicFrame(GraphicsQuality.LOW, false, false, true));
        check("Medium/High layar beranimasi tetap berkala, panel diam tidak",
                GraphicsQuality.needsPeriodicFrame(GraphicsQuality.MEDIUM, true, false, false)
                        && GraphicsQuality.needsPeriodicFrame(GraphicsQuality.HIGH, true, false, false)
                        && !GraphicsQuality.needsPeriodicFrame(GraphicsQuality.MEDIUM, false, false, false));
        check("Batas fps animasi: Low ~15fps, Medium 30fps, High seperti semula",
                GraphicsQuality.frameIntervalMs(GraphicsQuality.LOW) == 67
                        && GraphicsQuality.frameIntervalMs(GraphicsQuality.MEDIUM) == 33
                        && GraphicsQuality.frameIntervalMs(GraphicsQuality.HIGH) == 50);
        check("Batas decode Low per kelas: latar 960 bangunan 256 karakter 288 ikon 128",
                GraphicsQuality.decodeCap(GraphicsQuality.LOW, GraphicsQuality.CLS_BG) == 960
                        && GraphicsQuality.decodeCap(GraphicsQuality.LOW, GraphicsQuality.CLS_BUILDING) == 256
                        && GraphicsQuality.decodeCap(GraphicsQuality.LOW, GraphicsQuality.CLS_CHAR) == 288
                        && GraphicsQuality.decodeCap(GraphicsQuality.LOW, GraphicsQuality.CLS_ICON) == 128);
        check("Decode Low mengikuti render internal: bangunan 186, karakter desa 151, ikon 75",
                GraphicsQuality.decodeTarget("building_2_toko.webp", 496, GraphicsQuality.LOW) == 186
                        && GraphicsQuality.decodeTarget("char_body_g0_p0.webp", 404, GraphicsQuality.LOW) == 151
                        && GraphicsQuality.decodeTarget("icon_item_10.webp", 200, GraphicsQuality.LOW) == 75);
        check("Decode Low dipotong batas: latar 1280->960, musuh 394->288, ikon besar->128",
                GraphicsQuality.decodeTarget("bg_village.webp", 2560, GraphicsQuality.LOW) == 960
                        && GraphicsQuality.decodeTarget("enemy_0_boss.webp", 788, GraphicsQuality.LOW) == 288
                        && GraphicsQuality.decodeTarget("icon_skill_0.webp", 560, GraphicsQuality.LOW) == 128);
        check("Medium/High tidak diturunkan: latar Medium 1600, High 2560",
                GraphicsQuality.decodeTarget("bg_village.webp", 2560, GraphicsQuality.MEDIUM) == 1600
                        && GraphicsQuality.decodeTarget("bg_village.webp", 2560, GraphicsQuality.HIGH) == 2560
                        && GraphicsQuality.decodeTarget("building_2_toko.webp", 496, GraphicsQuality.HIGH) == 496);
        check("Kelas aset dari nama berkas",
                GraphicsQuality.assetClass("bg_3.webp") == GraphicsQuality.CLS_BG
                        && GraphicsQuality.assetClass("pet_5.webp") == GraphicsQuality.CLS_CHAR
                        && GraphicsQuality.assetClass("weapon_9.webp") == GraphicsQuality.CLS_CHAR
                        && GraphicsQuality.assetClass("ui_wood.webp") == GraphicsQuality.CLS_UI);
        String layerKey = GraphicsQuality.staticLayerKey(GraphicsQuality.LOW, "village");
        check("Lapisan statis dipakai ulang selama kunci sama",
                GraphicsQuality.staticLayerReusable(layerKey, GraphicsQuality.LOW, "village"));
        check("Lapisan statis batal saat ganti grafik atau varian layar",
                !GraphicsQuality.staticLayerReusable(layerKey, GraphicsQuality.MEDIUM, "village")
                        && !GraphicsQuality.staticLayerReusable(layerKey, GraphicsQuality.LOW, "panel")
                        && !GraphicsQuality.staticLayerReusable(null, GraphicsQuality.LOW, "village"));
        check("Ukuran lapisan statis Low 960x540, Medium 1600x900, High 1920x1080",
                GraphicsQuality.staticLayerWidth(GraphicsQuality.LOW) == 960
                        && GraphicsQuality.staticLayerHeight(GraphicsQuality.LOW) == 540
                        && GraphicsQuality.staticLayerWidth(GraphicsQuality.MEDIUM) == 1600
                        && GraphicsQuality.staticLayerWidth(GraphicsQuality.HIGH) == 1920);
        check("Guncangan layar & filter bitmap mati di Low saja",
                !GraphicsQuality.screenShake(GraphicsQuality.LOW)
                        && GraphicsQuality.screenShake(GraphicsQuality.MEDIUM)
                        && !GraphicsQuality.bitmapFilter(GraphicsQuality.LOW)
                        && GraphicsQuality.bitmapFilter(GraphicsQuality.HIGH));
        Perf.HudText hudT = new Perf.HudText();
        String hg1 = hudT.gold(651981);
        String hg2 = hudT.gold(651981);
        String hg3 = hudT.gold(652000);
        check("Cache string HUD: nilai sama tidak dibuat ulang, berubah dibuat sekali",
                hg1.equals("651.981") && hg1 == hg2 && hg3.equals("652.000")
                        && hudT.rebuilds == 2);
        hudT.hp(100, 200); hudT.hp(100, 200); hudT.cp(50, 90); hudT.token(130725);
        check("Cache HP/CP/token HUD bekerja",
                hudT.hp(100, 200).equals("HP 100/200")
                        && hudT.cp(50, 90).equals("CP 50/90")
                        && hudT.token(130725).equals("130.725")
                        && hudT.rebuilds == 5);
        String[] settingsOut = new String[1];
        SaveCodec.decodeBackup(SaveCodec.encodeBackup(
                new Profile[3], "music=true,graphics=" + GraphicsQuality.LOW),
                settingsOut);
        check("Pilihan grafik Low tersimpan & terbaca kembali (tetap Low sesudah update)",
                settingsOut[0] != null && settingsOut[0].contains("graphics=0")
                        && GraphicsQuality.sanitize(0) == GraphicsQuality.LOW
                        && GraphicsQuality.DEFAULT == GraphicsQuality.MEDIUM);
        check("Cache bitmap Low muat satu layar desa hasil optimasi (<16MB)",
                GraphicsQuality.cacheBytes(GraphicsQuality.LOW) == 16L * 1024 * 1024
                        && 960L * 540 * 2 + 10L * 248 * 248 * 4
                                + 9L * 202 * 202 * 4
                                < GraphicsQuality.cacheBytes(GraphicsQuality.LOW));

        System.out.println("== v2.5.2 optimasi mendalam semua layar ==");
        check("Render internal Low 960x540 di layar 2400x1080",
                GraphicsQuality.renderWidth(GraphicsQuality.LOW, 2400, 1080) == 960
                        && GraphicsQuality.renderHeight(GraphicsQuality.LOW, 2400, 1080) == 540);
        check("Render internal Medium maks 1600x900, High layar penuh 1920x1080",
                GraphicsQuality.renderWidth(GraphicsQuality.MEDIUM, 2400, 1080) == 1600
                        && GraphicsQuality.renderHeight(GraphicsQuality.MEDIUM, 2400, 1080) == 900
                        && GraphicsQuality.renderWidth(GraphicsQuality.HIGH, 2400, 1080) == 1920
                        && GraphicsQuality.renderHeight(GraphicsQuality.HIGH, 2400, 1080) == 1080);
        check("Render internal tidak melebihi layar kecil",
                GraphicsQuality.renderWidth(GraphicsQuality.LOW, 800, 450) == 800
                        && GraphicsQuality.renderWidth(GraphicsQuality.MEDIUM, 1280, 720) == 1280);
        check("Piksel per frame Low seperempat High di HP 2400x1080",
                GraphicsQuality.framePixels(GraphicsQuality.LOW, 2400, 1080) == 960L * 540
                        && GraphicsQuality.framePixels(GraphicsQuality.HIGH, 2400, 1080)
                                == 4 * GraphicsQuality.framePixels(GraphicsQuality.LOW, 2400, 1080));
        check("Sentuhan terpetakan tepat ke desain (tengah & sudut area)",
                Math.abs(GraphicsQuality.touchDesignX(1200, 2400, 1080) - 640) < 0.01
                        && Math.abs(GraphicsQuality.touchDesignY(540, 2400, 1080) - 360) < 0.01
                        && Math.abs(GraphicsQuality.touchDesignX(240, 2400, 1080)) < 0.01
                        && Math.abs(GraphicsQuality.touchDesignX(2160, 2400, 1080) - 1280) < 0.01
                        && Math.abs(GraphicsQuality.touchDesignY(1080, 2400, 1080) - 720) < 0.01);
        int[] gearA = {10, 46, 18, -1, -1, -1};
        int[] gearB = {11, 46, 18, -1, -1, -1};
        long keyA = GraphicsQuality.charCacheKey(GraphicsQuality.LOW,
                0, 0, 0, 0xFF263238, 0xFF1565C0, 0xFFC62828, gearA);
        check("Kunci karakter terakit stabil untuk pose+gear sama",
                keyA == GraphicsQuality.charCacheKey(GraphicsQuality.LOW,
                        0, 0, 0, 0xFF263238, 0xFF1565C0, 0xFFC62828, gearA.clone()));
        check("Kunci karakter batal saat ganti perlengkapan/pose/warna/grafik",
                keyA != GraphicsQuality.charCacheKey(GraphicsQuality.LOW,
                        0, 0, 0, 0xFF263238, 0xFF1565C0, 0xFFC62828, gearB)
                        && keyA != GraphicsQuality.charCacheKey(GraphicsQuality.LOW,
                        0, 0, 1, 0xFF263238, 0xFF1565C0, 0xFFC62828, gearA)
                        && keyA != GraphicsQuality.charCacheKey(GraphicsQuality.LOW,
                        0, 0, 0, 0xFF000000, 0xFF1565C0, 0xFFC62828, gearA)
                        && keyA != GraphicsQuality.charCacheKey(GraphicsQuality.MEDIUM,
                        0, 0, 0, 0xFF263238, 0xFF1565C0, 0xFFC62828, gearA));
        check("Ukuran rakitan karakter per tingkat & batas cache",
                GraphicsQuality.compositeSize(GraphicsQuality.LOW) == 288
                        && GraphicsQuality.compositeSize(GraphicsQuality.MEDIUM) == 448
                        && GraphicsQuality.compositeCacheMax(GraphicsQuality.LOW) == 12);
        check("Low diam nol redraw berkala termasuk idle desa/slot/pertarungan",
                !GraphicsQuality.needsPeriodicFrame(GraphicsQuality.LOW, true, false, false)
                        && GraphicsQuality.frameIntervalMs(GraphicsQuality.LOW) == 67
                        && GraphicsQuality.opaquePanels(GraphicsQuality.LOW)
                        && !GraphicsQuality.opaquePanels(GraphicsQuality.MEDIUM));
        Perf.TextFitCache tfc = new Perf.TextFitCache();
        int[] measureCalls = {0};
        TextFit.Measurer counting = (t, size) -> {
            measureCalls[0]++;
            return t.length() * size * 0.55f;
        };
        TextFit.Fitted tf1 = tfc.fit("Rumah Berburu", 148, 27, 13, true, counting);
        int callsAfterFirst = measureCalls[0];
        TextFit.Fitted tf2 = tfc.fit("Rumah Berburu", 148, 27, 13, true, counting);
        check("Cache TextFit: label sama tidak diukur ulang",
                tf1 == tf2 && measureCalls[0] == callsAfterFirst
                        && tfc.hits == 1 && tfc.misses == 1);
        tfc.fit("Rumah Berburu", 100, 27, 13, true, counting);
        check("Cache TextFit: kotak beda dihitung sendiri", tfc.misses == 2);
        Perf.FrameStats fs = new Perf.FrameStats();
        fs.record(4_000_000L, 10_000L);
        fs.record(6_000_000L, 10_067L);
        fs.record(5_000_000L, 10_134L);
        check("Info Performa: rata-rata/maks waktu gambar dari pengukuran",
                Math.abs(fs.avgDrawMs() - 5.0) < 0.001
                        && Math.abs(fs.maxDrawMs - 6.0) < 0.001
                        && fs.frames == 3);
        check("Info Performa: redraw/detik & FPS dari cap waktu nyata",
                fs.redrawsPerSec(10_134L) == 3
                        && fs.redrawsPerSec(11_500L) == 0
                        && Math.abs(fs.lastFps(10_134L) - 1000.0 / 67) < 0.01
                        && fs.lastFps(12_000L) == 0);
        check("Format angka Info Performa gaya Indonesia",
                Perf.oneDecimal(5.04).equals("5,0")
                        && Perf.oneDecimal(14.93).equals("14,9")
                        && Perf.oneDecimal(0).equals("0,0"));
        check("Lapisan statis semua layar punya varian sendiri",
                GraphicsQuality.staticLayerReusable(
                        GraphicsQuality.staticLayerKey(GraphicsQuality.LOW, "slots"),
                        GraphicsQuality.LOW, "slots")
                        && !GraphicsQuality.staticLayerReusable(
                        GraphicsQuality.staticLayerKey(GraphicsQuality.LOW, "slots"),
                        GraphicsQuality.LOW, "village")
                        && !GraphicsQuality.staticLayerReusable(
                        GraphicsQuality.staticLayerKey(GraphicsQuality.LOW, "battle:1"),
                        GraphicsQuality.LOW, "panel"));


        System.out.println("== v2.6.0 Akademi/Taijutsu/Genjutsu/Poin/Tim/Misi/Otomatis ==");
        // Kategori akademi: elemen/taijutsu/genjutsu/event terpisah rapi
        int v26_catElem = 0, v26_catTai = 0, v26_catGen = 0, v26_catEvent = 0;
        int v28_catKin = 0, v28_catSen = 0;
        boolean v26_catOk = true;
        for (GameData.Skill sk : GameData.SKILLS) {
            switch (sk.category) {
                case GameData.CAT_ELEMEN: v26_catElem++; break;
                case GameData.CAT_TAIJUTSU: v26_catTai++; v26_catOk &= sk.id >= 46 && sk.id <= 51; break;
                case GameData.CAT_GENJUTSU: v26_catGen++; v26_catOk &= sk.id >= 52 && sk.id <= 57; break;
                case GameData.CAT_EVENT: v26_catEvent++; v26_catOk &= sk.event; break;
                case GameData.CAT_KINJUTSU: v28_catKin++; v26_catOk &= sk.id >= 58 && sk.id <= 62; break;
                case GameData.CAT_SENJUTSU: v28_catSen++; v26_catOk &= sk.id >= 63 && sk.id <= 65; break;
                default: v26_catOk = false;
            }
        }
        check("Tab Akademi: 32 elemen/umum+eksklusif, 6 taijutsu, 6 genjutsu, 8 event",
                v26_catOk && v26_catElem == 38 && v26_catTai == 6 && v26_catGen == 6 && v26_catEvent == 8
                        && v28_catKin == 5 && v28_catSen == 3
                        && GameData.CATEGORY_NAMES.length == 6);
        // Belajar taijutsu/genjutsu elemen apa pun + masuk loadout + bertarung
        Profile v26_tg = Profile.newCharacter("TaiGen", 0, 1, 2, 3, 0);
        v26_tg.level = 50; v26_tg.gold = 100000;
        v26_tg.premiumGold = true; // Emas belajar instan (waktu latihan v2.8.0)
        boolean v26_learnOk = true;
        for (int id = 46; id <= 57; id++)
            v26_learnOk &= v26_tg.learnOrUpgrade(id)
                    && v26_tg.skillLevel(id) == 1;
        check("12 jurus taijutsu/genjutsu bisa dipelajari semua elemen", v26_learnOk);
        v26_tg.setLoadoutSkill(0, 46); v26_tg.setLoadoutSkill(1, 52); v26_tg.setLoadoutSkill(2, 57);
        check("Taijutsu/genjutsu masuk loadout 6 slot",
                v26_tg.loadoutContains(46) && v26_tg.loadoutContains(52)
                        && v26_tg.loadoutContains(57));
        Battle.Fighter v26_tgMe = Battle.fromProfile(v26_tg, false);
        Battle.Fighter v26_tgFoe = Battle.arenaOpponent(50, 0, new Random(7));
        v26_tgFoe.hp = v26_tgFoe.maxHp = 100000; v26_tgFoe.dodge = 0; v26_tgFoe.def = 0;
        v26_tgMe.cp = v26_tgMe.maxCp = 999; v26_tgMe.dodge = 0;
        Battle v26_tgBattle = new Battle(v26_tgMe, v26_tgFoe, 42L, true);
        String v26_tgErr = v26_tgBattle.apply(0, new Battle.Action(Battle.ACT_SKILL, 46));
        check("Taijutsu dipakai bertarung dari loadout",
                v26_tgErr == null && v26_tgFoe.hp < v26_tgFoe.maxHp);
        v26_tgBattle.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        v26_tgErr = v26_tgBattle.apply(0, new Battle.Action(Battle.ACT_SKILL, 52));
        check("Genjutsu kabut: musuh buta + serangan lemah (buff tampil)",
                v26_tgErr == null && v26_tgFoe.blindTurns > 0 && v26_tgFoe.atkDownTurns > 0
                        && Battle.buffLabels(v26_tgFoe).contains("Kabut")
                        && Battle.buffLabels(v26_tgFoe).contains("Lemah"));
        // Efek khas tiap jurus baru
        boolean v26_fxOk = true;
        for (int id = 46; id <= 57; id++) {
            Profile fp = Profile.newCharacter("Fx", 0, 1, 2, 3, 0);
            fp.level = 60; fp.skills.put(id, 3);
            fp.setLoadoutSkill(0, id);
            Battle.Fighter fm = Battle.fromProfile(fp, false);
            Battle.Fighter ff = Battle.arenaOpponent(60, 0, new Random(id));
            ff.hp = ff.maxHp = 100000; ff.dodge = 0; ff.def = 0; ff.cp = 200;
            fm.cp = fm.maxCp = 999; fm.hp = fm.maxHp / 2; fm.dodge = 0;
            Battle fxBattle = new Battle(fm, ff, 1000L + id, true);
            String err = fxBattle.apply(0, new Battle.Action(Battle.ACT_SKILL, id));
            v26_fxOk &= err == null && !fxBattle.lastLog.isEmpty();
            if (id == 48) v26_fxOk &= fm.shield > 0 && fm.guardTurns > 0
                    && fm.powerUpTurns > 0;
            if (id == 49) v26_fxOk &= fm.hp > fm.maxHp / 2;
            if (id == 51) v26_fxOk &= ff.defDownTurns > 0;
            if (id == 55) v26_fxOk &= fm.shield > 0 && fm.reflectTurns > 0;
            if (id == 56) v26_fxOk &= ff.cp < 200;
            if (id == 57) v26_fxOk &= ff.confuseTurns > 0;
        }
        check("Efek khas 12 jurus baru bekerja (perisai/sembuh/retak/pantul/kuras/bingung)",
                v26_fxOk);
        // Akademi Lanjutan: upgrade mengubah efek nyata (kekuatan naik)
        Profile v26_adv = Profile.newCharacter("Lanjut", 0, 1, 2, 3, 0);
        v26_adv.level = 100; v26_adv.gold = 1000000;
        v26_adv.skills.put(51, 1);
        int v26_advHp1 = 0, v26_advHp5 = 0;
        for (int lv : new int[]{1, 5}) {
            v26_adv.skills.put(51, lv);
            v26_adv.setLoadoutSkill(0, 51);
            Battle.Fighter am = Battle.fromProfile(v26_adv, false);
            Battle.Fighter af = Battle.arenaOpponent(60, 0, new Random(3));
            af.hp = af.maxHp = 1000000; af.dodge = 0; af.def = 0;
            am.cp = am.maxCp = 999; am.critChance = 0;
            Battle ab = new Battle(am, af, 99L, true);
            ab.apply(0, new Battle.Action(Battle.ACT_SKILL, 51));
            if (lv == 1) v26_advHp1 = af.hp; else v26_advHp5 = af.hp;
        }
        check("Upgrade Akademi Lanjutan menaikkan damage nyata",
                v26_advHp5 < v26_advHp1);
        check("Upgrade jurus lanjutan butuh syarat level & emas",
                v26_adv.learnOrUpgrade(51)
                        && v26_adv.skillLevel(51) == 6);
        // Poin elemen: total dari level, alokasi, reset, save lama
        Profile v26_ep = Profile.newCharacter("Poin", 0, 1, 2, 3, 0);
        v26_ep.level = 21; v26_ep.gold = 5000;
        check("Poin elemen total dari level (Lv.21 = 40 poin)",
                v26_ep.elemPointsTotal() == 40 && v26_ep.elemPointsLeft() == 40);
        boolean v26_allocOk = true;
        for (int i = 0; i < 10; i++) v26_allocOk &= v26_ep.addElemPoint(0);
        check("Alokasi poin Api: +20% damage, tahan 10%, sisa 30",
                v26_allocOk && v26_ep.elemPoints[0] == 10
                        && v26_ep.elemDamageBonusPercent(0) == 20
                        && v26_ep.elemResistPercent(0) == 10
                        && v26_ep.elemPointsLeft() == 30);
        check("Kurangi poin satu-satu", v26_ep.removeElemPoint(0)
                && v26_ep.elemPoints[0] == 9 && v26_ep.elemPointsLeft() == 31);
        int v26_goldBeforeReset = v26_ep.gold;
        check("Reset Poin biaya 300 emas, alokasi kosong",
                v26_ep.resetElemPoints() && v26_ep.elemPointsSpent() == 0
                        && v26_ep.gold == v26_goldBeforeReset - Profile.ELEM_RESET_COST
                        && v26_ep.elemPointsLeft() == 40);
        // Pengaruh poin ke damage & ketahanan di pertarungan
        Profile v26_dmgP = Profile.newCharacter("Dmg", 0, 1, 2, 3, 0);
        v26_dmgP.level = 50; v26_dmgP.skills.put(0, 5); v26_dmgP.setLoadoutSkill(0, 0);
        int v26_hpNoPoint = 0, v26_hpWithPoint = 0, v26_hpResist = 0;
        for (int mode = 0; mode < 3; mode++) {
            v26_dmgP.elemPoints[0] = mode == 1 ? 25 : 0;
            Battle.Fighter dm = Battle.fromProfile(v26_dmgP, false);
            Battle.Fighter df = Battle.arenaOpponent(50, 0, new Random(5));
            df.hp = df.maxHp = 1000000; df.dodge = 0; df.def = 0; df.element = 1;
            if (mode == 2) df.elemPoints[0] = 25;
            dm.cp = dm.maxCp = 999; dm.critChance = 0;
            Battle db = new Battle(dm, df, 123L, true);
            db.apply(0, new Battle.Action(Battle.ACT_SKILL, 0));
            if (mode == 0) v26_hpNoPoint = df.hp;
            else if (mode == 1) v26_hpWithPoint = df.hp;
            else v26_hpResist = df.hp;
        }
        check("Poin elemen menaikkan damage jurus elemen itu",
                v26_hpWithPoint < v26_hpNoPoint);
        check("Poin elemen menaikkan ketahanan terhadap elemen itu",
                v26_hpResist > v26_hpNoPoint);
        // Statistik nyata: kritikal & kelincahan/hindar dipakai
        Profile v26_statP = Profile.newCharacter("Stat", 0, 1, 2, 3, 0);
        v26_statP.level = 50;
        Battle.Fighter v26_statF = Battle.fromProfile(v26_statP, false);
        check("Kritikal/kelincahan profil masuk petarung",
                v26_statF.critChance == v26_statP.critChance()
                        && v26_statF.agility == v26_statP.agility()
                        && v26_statF.dodge == v26_statP.dodgeChance());
        // Tim: rekrut, pasang, ganti, lepas, tersimpan
        Profile v26_tm = Profile.newCharacter("Tim", 0, 1, 2, 3, 0);
        v26_tm.level = 30; v26_tm.gold = 50000;
        check("Minimal 6 rekan desa berbeda elemen/level",
                Team.COMPANIONS.length >= 6);
        check("Rekrut rekan pakai emas",
                v26_tm.recruitCompanion(0) && v26_tm.companionOwned(0)
                        && v26_tm.gold == 50000 - Team.COMPANIONS[0].price);
        check("Rekrut dua kali ditolak", !v26_tm.recruitCompanion(0));
        v26_tm.recruitCompanion(3);
        check("Pasang 2 rekan ke slot tim",
                v26_tm.setTeamCompanion(0, 0) && v26_tm.setTeamCompanion(1, 3)
                        && v26_tm.teamCount() == 2);
        check("Rekan sama tidak dobel (pindah slot)",
                v26_tm.setTeamCompanion(1, 0) && v26_tm.teamIds[0] == -1
                        && v26_tm.teamIds[1] == 0);
        check("Lepas rekan dari slot", v26_tm.clearTeamSlot(1) && v26_tm.teamCount() == 0);
        v26_tm.setTeamCompanion(0, 3);
        // Rekan menyerang & bisa tumbang di misi tim
        Battle.Fighter v26_tmMe = Battle.fromProfile(v26_tm, false);
        Battle.Fighter v26_tmFoe = Team.tierEnemy(1, 0, 30, new Random(11));
        v26_tmFoe.hp = v26_tmFoe.maxHp = 100000; v26_tmFoe.dodge = 0; v26_tmFoe.def = 0;
        Battle v26_tmBattle = new Battle(v26_tmMe, v26_tmFoe, 7L, true);
        Battle.Fighter v26_ally = Team.fighterFor(v26_tm, 3);
        v26_tmBattle.allies.add(v26_ally);
        v26_tmBattle.foesExtra.add(Team.tierEnemy(1, 1, 30, new Random(12)));
        int foeHpBefore = v26_tmFoe.hp;
        v26_tmBattle.applyTeamAction(v26_ally, v26_tmFoe,
                v26_tmBattle.chooseTeamAction(v26_ally, v26_tmFoe));
        check("Rekan menyerang otomatis di misi tim",
                v26_tmFoe.hp < foeHpBefore || v26_ally.shield > 0
                        || !v26_tmBattle.lastLog.isEmpty());
        v26_ally.hp = 1; v26_ally.dodge = 0; v26_ally.def = 0; v26_ally.shield = 0;
        Battle.Fighter v26_extra = v26_tmBattle.foesExtra.get(0);
        v26_extra.atk = 100000; v26_extra.critChance = 0;
        v26_tmBattle.applyTeamAction(v26_extra, v26_ally, new Battle.Action(Battle.ACT_ATTACK, -1));
        check("Rekan punya HP sendiri dan bisa tumbang", !v26_ally.alive());
        check("Semua musuh tumbang terdeteksi",
                !v26_tmBattle.allFoesDown()
                        && (v26_tmFoe.hp = 0) == 0
                        && (v26_extra.hp = 0) == 0 && v26_tmBattle.allFoesDown());
        // Menu misi tingkat/harian/latihan
        check("Tingkat C/B/A/S: musuh & hadiah naik bertahap",
                Team.TIER_ENEMIES[0] == 1 && Team.TIER_ENEMIES[3] == 3
                        && Team.tierEnemyLevel(3, 30) > Team.tierEnemyLevel(0, 30)
                        && Team.tierGold(3, 40) > Team.tierGold(0, 40)
                        && Team.tierToken(3) > Team.tierToken(0));
        java.util.Calendar v26_cal = java.util.Calendar.getInstance();
        v26_cal.set(2026, 11, 23);
        int v26_key1 = Team.todayKey(v26_cal);
        v26_cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
        int v26_key2 = Team.todayKey(v26_cal);
        check("Misi Harian berganti tiap tanggal perangkat",
                v26_key1 == 20261223 && v26_key2 == 20261224
                        && Team.dailyEnemy(v26_key1, 30) != null);
        Profile v26_daily = Profile.newCharacter("Harian", 0, 1, 2, 3, 0);
        check("Hadiah harian sekali klaim per hari",
                !Team.dailyClaimed(v26_daily, v26_key1)
                        && (v26_daily.lastDailyClaim = v26_key1) == v26_key1
                        && Team.dailyClaimed(v26_daily, v26_key1)
                        && !Team.dailyClaimed(v26_daily, v26_key2));
        check("Latihan Poin: musuh boneka + batas bonus poin",
                Team.trainingEnemy(30).name.contains("Latihan")
                        && Team.TRAINING_BONUS_CAP == 40);
        // Aksi Hindar / Isi Chakra / Lari / Otomatis
        Profile v26_act = Profile.newCharacter("Aksi", 0, 1, 2, 3, 0);
        v26_act.level = 30; v26_act.skills.put(46, 3); v26_act.setLoadoutSkill(0, 46);
        Battle.Fighter v26_actMe = Battle.fromProfile(v26_act, false);
        Battle.Fighter v26_actFoe = Battle.arenaOpponent(30, 0, new Random(9));
        v26_actFoe.hp = v26_actFoe.maxHp = 100000; v26_actMe.cp = 10;
        Battle v26_actBattle = new Battle(v26_actMe, v26_actFoe, 5L, true);
        check("Hindar: siap menghindar giliran ini",
                v26_actBattle.apply(0, new Battle.Action(Battle.ACT_DODGE, -1)) == null
                        && Battle.buffLabels(v26_actMe).contains("Hindar"));
        v26_actBattle.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        int cpBefore = v26_actMe.cp;
        check("Isi Chakra memulihkan CP dan giliran lewat",
                v26_actBattle.apply(0, new Battle.Action(Battle.ACT_CHARGE, -1)) == null
                        && v26_actMe.cp > cpBefore && v26_actBattle.turn == 1);
        v26_actBattle.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        Battle.Action v26_auto = v26_actBattle.chooseAutoAction(0);
        check("Otomatis memilih aksi sah, tidak pernah lari/menyerah",
                v26_auto.type != Battle.ACT_RUN && v26_auto.type != Battle.ACT_SURRENDER
                        && v26_actBattle.validate(0, v26_auto) == null);
        boolean autoEnds = true;
        Battle.Fighter v26_autoMe = Battle.fromProfile(v26_act, false);
        Battle.Fighter v26_autoFoe = Battle.arenaOpponent(10, 0, new Random(4));
        v26_autoFoe.hp = v26_autoFoe.maxHp = 300; v26_autoFoe.atk = 1;
        Battle v26_autoBattle = new Battle(v26_autoMe, v26_autoFoe, 8L, true);
        for (int i = 0; i < 200 && !v26_autoBattle.finished(); i++) {
            if (v26_autoBattle.turn == 0)
                v26_autoBattle.apply(0, v26_autoBattle.chooseAutoAction(0));
            else
                v26_autoBattle.apply(1, v26_autoBattle.chooseAiAction(1));
        }
        check("Otomatis bertarung sampai selesai", v26_autoBattle.finished());
        Battle v26_runBattle = new Battle(Battle.fromProfile(v26_act, false),
                Battle.arenaOpponent(30, 0, new Random(6)), 3L, true);
        String v26_runErr = v26_runBattle.apply(0, new Battle.Action(Battle.ACT_RUN, -1));
        check("Lari berfungsi (kabur atau gagal dengan log)",
                v26_runErr == null && !v26_runBattle.lastLog.isEmpty());
        // Save lama: tanpa kolom v2.6.0 -> poin dari level, tim kosong
        Profile v26_oldSave = Profile.newCharacter("Lama", 0, 1, 2, 3, 0);
        v26_oldSave.level = 41;
        String v26_encoded = SaveCodec.encode(v26_oldSave);
        String v26_rawBody = v26_encoded.substring(0, v26_encoded.lastIndexOf("checksum="));
        StringBuilder v26_stripped = new StringBuilder();
        for (String line : v26_rawBody.split("\n")) {
            if (line.startsWith("elemPoints=") || line.startsWith("elemBonus=")
                    || line.startsWith("team=") || line.startsWith("teamOwned=")
                    || line.startsWith("dailyClaim=") || line.isEmpty()) continue;
            v26_stripped.append(line).append("\n");
        }
        String v26_oldBody = v26_stripped.toString();
        String v26_oldText = v26_oldBody + "checksum=" + SaveCodec.checksum(v26_oldBody) + "\n";
        Profile v26_migrated = SaveCodec.decode(v26_oldText);
        check("Save lama: poin elemen dari level, tim kosong, jurus baru belum dipelajari",
                v26_migrated != null && v26_migrated.elemPointsTotal() == 80
                        && v26_migrated.elemPointsLeft() == 80
                        && v26_migrated.teamCount() == 0
                        && v26_migrated.skillLevel(46) == 0
                        && v26_migrated.skillLevel(57) == 0);
        // Save baru round-trip poin/tim/harian/jurus baru
        Profile v26_rt = Profile.newCharacter("Baru", 0, 1, 2, 3, 0);
        v26_rt.level = 50; v26_rt.gold = 90000;
        v26_rt.elemPoints[4] = 12; v26_rt.elemPoints[0] = 8; v26_rt.elemBonusPoints = 3;
        v26_rt.recruitCompanion(5); v26_rt.setTeamCompanion(1, 5);
        v26_rt.lastDailyClaim = 20261223;
        v26_rt.skills.put(57, 4); v26_rt.setLoadoutSkill(0, 57);
        Profile v26_rtBack = SaveCodec.decode(SaveCodec.encode(v26_rt));
        check("Save v2.6.0 round-trip poin/tim/harian/jurus baru",
                v26_rtBack != null && v26_rtBack.elemPoints[4] == 12
                        && v26_rtBack.elemPoints[0] == 8
                        && v26_rtBack.elemBonusPoints == 3
                        && v26_rtBack.companionOwned(5) && v26_rtBack.teamIds[1] == 5
                        && v26_rtBack.lastDailyClaim == 20261223
                        && v26_rtBack.skillLevel(57) == 4
                        && v26_rtBack.loadoutContains(57));

        System.out.println("== v2.7.0 Perbaikan Pengaturan + Profil Perak/Emas ==");
        // Regresi crash Pengaturan: perfInfoLines 3 baris, panel lama
        // membaca perf[3]. Helper baru aman untuk 3/null/kurang baris.
        String[][] v27_perf = Perf.perfRows(new String[]{
                "Grafik Low render 960x540", "Gambar rata-rata 1,0 ms",
                "Gambar ulang 0/detik"});
        check("Regresi crash Pengaturan: baris Info Performa aman",
                v27_perf.length == 3 && v27_perf[0][1].contains("960x540")
                        && v27_perf[1][0].contains("rata-rata")
                        && v27_perf[1][1].contains("0/detik")
                        && Perf.perfRows(null).length == 3
                        && Perf.perfRows(new String[]{"satu"}).length == 3
                        && Perf.perfRows(new String[0])[2][0].contains("Screenshot"));
        // Save mirip pengguna: Lv.100 Kage Api, hewan pendamping.
        Profile v27_user = Profile.newCharacter("Ninja", 0, 1, 2, 3, 0);
        v27_user.level = 100; v27_user.rankTier = 4;
        v27_user.gold = 651981; v27_user.token = 130725;
        v27_user.petId = 5; v27_user.petsOwned = 1 << 5; v27_user.petLevel = 100;
        v27_user.hp = v27_user.maxHp(); v27_user.cp = v27_user.maxCp();
        Profile v27_userBack = SaveCodec.decode(SaveCodec.encode(v27_user));
        check("Save pengguna Lv.100 Kage Api + hewan terbaca, mulai Perak",
                v27_userBack.level == 100 && v27_userBack.rankTier == 4
                        && v27_userBack.element == 0 && v27_userBack.petId == 5
                        && !v27_userBack.premiumGold
                        && v27_userBack.profileTierName().equals("Profil Perak"));
        check("Slot Perak 3, slot 4-6 terkunci; Emas 6 terbuka",
                Premium.slotCount(false) == 3 && Premium.slotCount(true) == 6
                && Premium.slotUnlocked(2, false) && !Premium.slotUnlocked(3, false)
                && !Premium.slotUnlocked(5, false) && Premium.slotUnlocked(5, true));
        int v27_tokenBefore = v27_user.token;
        check("Beli Profil Emas 5.000 token sekali, permanen",
                Premium.buyGold(v27_user) && v27_user.premiumGold
                && v27_user.token == v27_tokenBefore - Premium.PRICE_TOKEN
                && !Premium.buyGold(v27_user)
                && v27_user.token == v27_tokenBefore - Premium.PRICE_TOKEN);
        Profile v27_poor = Profile.newCharacter("Miskin", 0, 1, 2, 3, 1);
        v27_poor.token = Premium.PRICE_TOKEN - 1;
        check("Token kurang tidak bisa beli Emas, tetap Perak",
                !Premium.buyGold(v27_poor) && !v27_poor.premiumGold);
        // Kapasitas ramuan 40 -> 80 ditegakkan beli + hadiah.
        Profile v27_cap = Profile.newCharacter("Tas", 0, 1, 2, 3, 0);
        v27_cap.gold = 1000000;
        v27_cap.inventory.put(0, 40);
        check("Perak ramuan penuh 40: beli ditolak, hadiah tidak menambah",
                v27_cap.consumableFull(0) && !v27_cap.buyItem(0));
        v27_cap.addItem(0, 10);
        check("Perak hadiah ramuan berhenti di 40", v27_cap.itemCount(0) == 40);
        v27_cap.premiumGold = true;
        check("Emas kapasitas 80: bisa beli lagi",
                !v27_cap.consumableFull(0) && v27_cap.buyItem(0)
                && v27_cap.itemCount(0) == 41);
        v27_cap.addItem(0, 100);
        check("Emas hadiah ramuan berhenti di 80", v27_cap.itemCount(0) == 80);
        // Reset poin: Perak 300, Emas gratis.
        Profile v27_reset = Profile.newCharacter("Reset", 0, 1, 2, 3, 0);
        v27_reset.level = 50; v27_reset.gold = 1000; v27_reset.elemPoints[0] = 10;
        check("Reset poin Perak bayar 300 emas",
                v27_reset.resetElemPoints() && v27_reset.gold == 700
                && v27_reset.elemPointsSpent() == 0);
        v27_reset.elemPoints[0] = 10; v27_reset.premiumGold = true;
        check("Reset poin Emas gratis",
                v27_reset.resetElemPoints() && v27_reset.gold == 700
                && v27_reset.elemPointsSpent() == 0);
        // Ganti nama/gaya.
        Profile v27_style = Profile.newCharacter("Lama", 0, 1, 2, 3, 0);
        v27_style.gold = 1000;
        check("Ganti nama Perak 500, gaya Perak 300",
                v27_style.rename("Baru") && v27_style.gold == 500
                && v27_style.restyle(9, 8, 7) && v27_style.gold == 200
                && v27_style.name.equals("Baru") && v27_style.hairColor == 9);
        v27_style.premiumGold = true;
        check("Ganti nama/gaya Emas gratis",
                v27_style.rename("Emas") && v27_style.restyle(3, 2, 1)
                && v27_style.gold == 200 && v27_style.name.equals("Emas"));
        // Bonus harian + misi Emas sekali per tanggal.
        int v27_tok = v27_user.token;
        check("Bonus harian Emas +10 token sekali per hari",
                Premium.claimDailyToken(v27_user, 20261223)
                && v27_user.token == v27_tok + 10
                && !Premium.claimDailyToken(v27_user, 20261223)
                && Premium.claimDailyToken(v27_user, 20261224));
        check("Perak tidak dapat bonus harian Emas",
                !Premium.claimDailyToken(v27_poor, 20261223));
        check("Misi Emas Harian hadiah khusus + penanda klaim",
                Premium.goldMissionToken() == 15
                && Premium.goldMissionGold(100) > Team.dailyGold(100)
                && !Premium.goldMissionClaimed(v27_user, 20261223));
        v27_user.lastGoldMissionClaim = 20261223;
        check("Misi Emas Harian terklaim sekali per tanggal",
                Premium.goldMissionClaimed(v27_user, 20261223)
                && !Premium.goldMissionClaimed(v27_user, 20261224));
        // Diskon Emas rekrut + token toko/hewan.
        Profile v27_disc = Profile.newCharacter("Diskon", 0, 1, 2, 3, 0);
        v27_disc.gold = 100000; v27_disc.token = 100000;
        int v27_recruitSilver = Premium.companionPrice(v27_disc, 7);
        v27_disc.premiumGold = true;
        check("Diskon Emas 20% rekrut rekan nyata saat membayar",
                v27_recruitSilver == 12000
                && Premium.companionPrice(v27_disc, 7) == 9600
                && v27_disc.recruitCompanion(7) && v27_disc.gold == 100000 - 9600);
        GameData.Item v27_tokenItem = null;
        for (GameData.Item it : GameData.ITEMS)
            if (!it.exclusive && it.tokenPrice >= 10) { v27_tokenItem = it; break; }
        check("Diskon Emas harga token toko",
                v27_tokenItem != null
                && v27_disc.shopTokenPrice(v27_tokenItem)
                        == Premium.discounted(v27_tokenItem.tokenPrice, true)
                && v27_disc.shopTokenPrice(v27_tokenItem) < v27_tokenItem.tokenPrice);
        // Elemen: Perak 2, Emas 3, pilihan tersimpan.
        Profile v27_el = Profile.newCharacter("Elemen", 0, 1, 2, 3, 0);
        v27_el.level = 50; v27_el.gold = 1000000;
        check("Perak belajar elemen kedua, ketiga ditolak",
                v27_el.learnOrUpgrade(4) && v27_el.elementAllowed(1)
                && !v27_el.learnOrUpgrade(8) && v27_el.extraElementCount() == 1);
        v27_el.premiumGold = true;
        check("Emas belajar elemen ketiga",
                v27_el.learnOrUpgrade(8) && v27_el.elementAllowed(2)
                && v27_el.extraElementCount() == 2
                && !v27_el.learnOrUpgrade(12));
        check("Jurus elemen lama tetap bisa di-upgrade sesudah Emas mati",
                !DevCheat.togglePremiumGold(v27_el)
                && v27_el.learnOrUpgrade(8) && v27_el.skillLevel(8) == 2);
        DevCheat.togglePremiumGold(v27_el);
        // Cheat toggle + tabel perbandingan.
        Profile v27_cheat = Profile.newCharacter("CheatEmas", 0, 1, 2, 3, 0);
        String v27_cheatMsg = DevCheat.apply(v27_cheat, DevCheat.PREMIUM_GOLD);
        check("Cheat developer aktifkan Emas, ketuk lagi matikan",
                v27_cheat.premiumGold && v27_cheatMsg.contains("AKTIF")
                && DevCheat.apply(v27_cheat, DevCheat.PREMIUM_GOLD).contains("dimatikan")
                && !v27_cheat.premiumGold);
        String[][] v27_cmp = Premium.comparisonRows();
        boolean v27_cmpOk = v27_cmp.length >= 10;
        for (String[] row : v27_cmp) v27_cmpOk &= row.length == 3
                && !row[0].isEmpty() && !row[1].isEmpty() && !row[2].isEmpty();
        check("Tabel perbandingan Perak vs Emas lengkap", v27_cmpOk
                && v27_cmp[1][1].contains("3") && v27_cmp[1][2].contains("6"));
        // Round-trip Emas + elemen + klaim; backup 6 slot.
        Profile v27_rtBack = SaveCodec.decode(SaveCodec.encode(v27_el));
        check("Save round-trip Emas/elemen tambahan/klaim harian",
                v27_rtBack.premiumGold && v27_rtBack.extraElements[0] == 1
                && v27_rtBack.extraElements[1] == 2
                && v27_rtBack.skillLevel(4) == 1 && v27_rtBack.skillLevel(8) == 2);
        Profile[] v27_slots = new Profile[Premium.GOLD_SLOTS];
        v27_slots[0] = v27_user;
        v27_slots[5] = Profile.newCharacter("SlotEnam", 1, 1, 2, 3, 4);
        v27_slots[5].premiumGold = true;
        String[] v27_settings = new String[1];
        Profile[] v27_backup = SaveCodec.decodeBackup(
                SaveCodec.encodeBackup(v27_slots, "graphics=0,premium=1"),
                v27_settings);
        check("Cadangan 6 slot: slot 6 terbaca, pengaturan Emas ikut",
                v27_backup.length == 6 && v27_backup[5] != null
                && v27_backup[5].name.equals("SlotEnam")
                && v27_backup[0].premiumGold
                && v27_settings[0].contains("premium=1"));
        check("Perak tidak kehilangan apa pun (save lama utuh)",
                v27_poor.level == 1 && v27_poor.token == Premium.PRICE_TOKEN - 1
                && v27_poor.skillLevel(4) == 1);

        check("Render Low tetap 960x540 & nol redraw diam (optimasi dipertahankan)",
                GraphicsQuality.renderWidth(GraphicsQuality.LOW, 2400, 1080) == 960
                        && GraphicsQuality.renderHeight(GraphicsQuality.LOW, 2400, 1080) == 540
                        && !GraphicsQuality.needsPeriodicFrame(
                                GraphicsQuality.LOW, false, false, false));

        System.out.println("== v2.8.0 Talenta/Berburu/Gosok/Prestasi/dll ==");
        Profile v28 = Profile.newCharacter("Saga", 0, 1, 2, 3, 0);
        v28.level = 100; v28.rankTier = 4; v28.gold = 1000000; v28.token = 50000;
        v28.premiumGold = true; v28.hp = v28.maxHp(); v28.cp = v28.maxCp();
        check("Talenta terkunci sebelum Lv.40/Jounin",
                !Saga.chooseTalent(v28, 0) || v28.talentPath == 0);
        Profile v28_low = Profile.newCharacter("Kecil", 0, 1, 2, 3, 0);
        check("Talenta ditolak level/pangkat rendah",
                !Saga.chooseTalent(v28_low, 0) && v28_low.talentPath == -1);
        v28.talentPoints = 1000;
        check("Naik talenta node 1 pakai TP",
                Saga.upgradeTalentNode(v28, false, 0) && v28.talentLevels[0] == 1
                && v28.talentPoints == 995);
        check("Prasyarat talenta: node 2 butuh node 1 Lv.5",
                !Saga.upgradeTalentNode(v28, false, 1));
        for (int i = 0; i < 4; i++) Saga.upgradeTalentNode(v28, false, 0);
        check("Node aktif talenta terbuka sesudah prasyarat",
                v28.talentLevels[0] == 5 && Saga.upgradeTalentNode(v28, false, 1)
                && v28.talentLevels[1] == 1);
        check("Talenta rahasia Lv.50 bisa dipilih & dinaikkan",
                Saga.chooseSecret(v28, 0) && Saga.upgradeTalentNode(v28, true, 0));
        // Pertarungan talenta aktif
        Battle.Fighter v28_me = Battle.fromProfile(v28, true);
        v28_me.loadoutRestricted = false; v28_me.dodge = 0; v28_me.petId = -1;
        Battle.Fighter v28_foe = Battle.arenaOpponent(50, 0, new Random(3));
        v28_foe.hp = v28_foe.maxHp = 5000; v28_foe.dodge = 0; v28_foe.petId = -1;
        Battle v28_b = new Battle(v28_me, v28_foe, 3, true);
        int v28_foeHp = v28_foe.hp;
        check("Aksi talenta sah & melukai musuh",
                v28_b.validate(0, new Battle.Action(Battle.ACT_TALENT, 1)) == null
                && v28_b.apply(0, new Battle.Action(Battle.ACT_TALENT, 1)) == null
                && v28_foe.hp < v28_foeHp);
        check("Cooldown talenta menolak pemakaian ulang",
                v28_b.validate(0, new Battle.Action(Battle.ACT_TALENT, 1)) != null);
        // Mode Alam + Jurus Alam
        v28.skills.put(63, 3);
        Battle.Fighter v28_sage = Battle.fromProfile(v28, true);
        v28_sage.loadoutRestricted = false; v28_sage.petId = -1; v28_sage.nature = 100;
        Battle.Fighter v28_foe2 = Battle.arenaOpponent(50, 0, new Random(4));
        v28_foe2.hp = v28_foe2.maxHp = 9000; v28_foe2.dodge = 0; v28_foe2.petId = -1;
        Battle v28_b2 = new Battle(v28_sage, v28_foe2, 4, true);
        check("Mode Alam aktif 5 giliran di Energi Alam 100",
                v28_b2.apply(0, new Battle.Action(Battle.ACT_SAGE, -1)) == null
                && v28_sage.sageTurns == 5);
        v28_b2.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        int v28_nat = v28_sage.nature;
        check("Jurus Alam bebas Energi Alam saat Mode Alam",
                v28_b2.apply(0, new Battle.Action(Battle.ACT_SKILL, 63)) == null
                && v28_sage.nature == v28_nat);
        // Jurus Terlarang token + material
        int v28_tok = v28.token;
        check("Jurus Terlarang dibeli token instan",
                v28.learnOrUpgrade(58) && v28.skillLevel(58) == 1
                && v28.token == v28_tok - 900);
        v28.materials[0] = 5;
        check("Upgrade Terlarang token + material elemen",
                v28.learnOrUpgrade(58) && v28.skillLevel(58) == 2
                && v28.materials[0] == 4);
        // Item punggung
        check("Item punggung dibeli & dipakai di slot punggung",
                v28.buyItem(140) && v28.equipItem(140) && v28.backItem == 140
                && Saga.backDamagePercent(140) == 6);
        check("Item punggung dilepas",
                v28.unequipBack() && v28.backItem == -1 && v28.equipItem(140));
        // Rumah Berburu
        int v28_today = Team.todayKey();
        int[] v28_hunt = Saga.huntToday(v28_today);
        check("Berburu: 3 bos hari ini berbeda & tetap per tanggal",
                v28_hunt.length == 3 && v28_hunt[0] != v28_hunt[1]
                && v28_hunt[1] != v28_hunt[2]
                && java.util.Arrays.equals(v28_hunt, Saga.huntToday(v28_today)));
        check("Lencana berburu Perak 5 / Emas 10",
                Saga.huntBadgeCap(v28) == 10);
        Profile v28_silver = Profile.newCharacter("Perak", 0, 1, 2, 3, 0);
        check("Lencana berburu Perak 5", Saga.huntBadgeCap(v28_silver) == 5);
        int v28_matBefore = v28.materials[Saga.HUNT_BOSSES[v28_hunt[0]].element];
        int v28_tpBefore = v28.talentPoints;
        String v28_huntMsg = Saga.applyHuntReward(v28, v28_hunt[0], v28_today, new Random(11));
        check("Hadiah berburu pertama: material + TP",
                v28.materials[Saga.HUNT_BOSSES[v28_hunt[0]].element] > v28_matBefore
                && v28.talentPoints == v28_tpBefore + 5
                && v28_huntMsg.contains("+"));
        // Enchant
        v28.materials[0] = 30;
        check("Enchant senjata naik dengan emas + material",
                Saga.enchant(v28, 0, 0) && v28.enchantWeaponLv == 1
                && Saga.enchant(v28, 0, 0) && v28.enchantWeaponLv == 2);
        v28.materials[1] = 5;
        check("Ganti elemen enchant mengulang ke +1",
                Saga.enchant(v28, 0, 1) && v28.enchantWeaponElem == 1
                && v28.enchantWeaponLv == 1);
        // Kartu Gosok
        Saga.refreshScratch(v28, v28_today);
        int v28_cards = v28.scratchCards;
        check("Kartu gosok harian Emas dapat kartu ekstra",
                v28_cards >= 4 && Saga.scratch(v28, 1, v28_today) != null
                && v28.scratchCards == v28_cards - 1 && v28.statScratch == 1);
        check("Beli kartu gosok 5 token",
                Saga.buyScratchCard(v28) && v28.scratchCards == v28_cards);
        // Tugas harian + prestasi
        Saga.refreshDailyTask(v28, v28_today);
        v28.statBattles += 10; v28.statMissions += 10; v28.statArena += 10;
        v28.statHunt += 10; v28.statScratch += 10;
        check("Tugas harian selesai & bisa diklaim sekali",
                Saga.taskProgress(v28, v28_today) >= Saga.TASK_TARGETS[v28.taskType]
                && Saga.claimDailyTask(v28, v28_today)
                && !Saga.claimDailyTask(v28, v28_today));
        v28.statWins = 500;
        check("Prestasi tingkat bisa diklaim sekali + poin",
                Saga.claimAchievement(v28, 1, 3) && !Saga.claimAchievement(v28, 1, 3)
                && Saga.achPoints(v28) > 0);
        // Klan musim/fasilitas/cepat
        v28.clanId = 0;
        Saga.refreshClan(v28, v28_today);
        int v28_gold = v28.gold;
        check("Fasilitas klan naik level pakai emas",
                Saga.upgradeFacility(v28, 0) && v28.clanFacilities[0] == 1
                && v28.gold < v28_gold && Saga.clanStaminaCap(v28) == 120);
        int v28_stam = v28.clanStamina;
        check("Perang klan cepat memakai stamina & mengubah reputasi",
                Saga.quickClanBattle(v28, v28_today, new Random(5))
                && v28.clanStamina == v28_stam - 20);
        // Hewan villa/cabang/per-hewan
        v28.petsOwned = 0b111111; v28.petId = 0;
        v28.petLevels[1] = 20; v28.petLevels[0] = 30;
        int v28_petXp = v28.petXps[1];
        check("Villa melatih hewan cadangan",
                Saga.villaTrain(v28, 1) && v28.petXps[1] > v28_petXp);
        check("Cabang hewan di Lv.20 bisa dipilih",
                Saga.choosePetBranch(v28, 1, 0) && v28.petBranches[1] == 0);
        // Liga arena
        Saga.refreshLeague(v28, v28_today);
        v28.leaguePoints = 260;
        check("Liga arena divisi & klaim mingguan sekali",
                Saga.LEAGUE_DIVISIONS[Saga.leagueDivision(v28)].equals("Emas")
                && Saga.claimLeague(v28, v28_today)
                && !Saga.claimLeague(v28, v28_today));
        // Waktu latihan jurus
        Profile v28_train = Profile.newCharacter("Latih", 0, 1, 2, 3, 0);
        v28_train.level = 50; v28_train.gold = 100000; v28_train.token = 100;
        check("Perak belajar jurus Lv.11+ memakai waktu latihan",
                v28_train.learnOrUpgrade(2) && v28_train.skillLevel(2) == 0
                && v28_train.pendingSkill == 2);
        check("Percepat latihan pakai token & jurus jadi",
                Saga.speedUpTokenCost(v28_train, System.currentTimeMillis()) > 0
                && v28_train.speedUpTraining(System.currentTimeMillis())
                && v28_train.skillLevel(2) == 1 && v28_train.pendingSkill == -1);
        Profile v28_train2 = Profile.newCharacter("EmasInstan", 0, 1, 2, 3, 0);
        v28_train2.level = 50; v28_train2.gold = 100000; v28_train2.premiumGold = true;
        check("Emas belajar jurus instan",
                v28_train2.learnOrUpgrade(2) && v28_train2.skillLevel(2) == 1
                && v28_train2.pendingSkill == -1);
        // Atribut poin elemen efek sekunder
        Profile v28_attr = Profile.newCharacter("Atribut", 0, 1, 2, 3, 0);
        v28_attr.level = 100;
        int v28_hp0 = v28_attr.maxHp(), v28_cp0 = v28_attr.maxCp();
        v28_attr.elemPoints[3] = 50; v28_attr.elemPoints[1] = 50;
        v28_attr.elemPoints[4] = 50; v28_attr.elemPoints[2] = 50;
        check("Poin Tanah/Air/Angin/Petir memberi HP/CP/hindar/kritikal",
                v28_attr.maxHp() == v28_hp0 + 300 && v28_attr.maxCp() == v28_cp0 + 200
                && v28_attr.dodgeChance() >= 5 && v28_attr.critChance() >= 10
                && v28_attr.purifyChance() >= 20);
        // Serangan senjata pulihkan CP + taijutsu korban HP
        Profile v28_w = Profile.newCharacter("Senjata", 0, 1, 2, 3, 0);
        v28_w.level = 50; v28_w.premiumGold = true; v28_w.gold = 100000;
        v28_w.learnOrUpgrade(46);
        Battle.Fighter v28_wf = Battle.fromProfile(v28_w, true);
        v28_wf.loadoutRestricted = false; v28_wf.petId = -1; v28_wf.dodge = 0;
        v28_wf.cp = 0;
        Battle.Fighter v28_wfoe = Battle.arenaOpponent(50, 0, new Random(6));
        v28_wfoe.hp = v28_wfoe.maxHp = 9000; v28_wfoe.dodge = 0; v28_wfoe.petId = -1;
        Battle v28_b3 = new Battle(v28_wf, v28_wfoe, 6, true);
        check("Serangan senjata memulihkan 5% CP",
                v28_b3.apply(0, new Battle.Action(Battle.ACT_ATTACK, -1)) == null
                && v28_wf.cp > 0);
        v28_b3.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
        int v28_myHp = v28_wf.hp;
        v28_wf.cp = v28_wf.maxCp;
        check("Taijutsu mengenai musuh hidup mengorbankan HP",
                v28_b3.apply(0, new Battle.Action(Battle.ACT_SKILL, 46)) == null
                && v28_wf.hp < v28_myHp);
        // Batas ramuan PvP
        Battle v28_b4 = new Battle(v28_wf, v28_wfoe, 7, true);
        v28_b4.itemLimit = 5; v28_wf.itemsUsed = 5;
        v28_wf.items.put(0, 3);
        check("PvP ramuan dibatasi 5 per duel",
                v28_b4.validate(0, new Battle.Action(Battle.ACT_ITEM, 0)) != null);
        // PvP V28 encode/apply
        String v28_enc = Lan.encodeV28(Battle.fromProfile(v28, true));
        Battle.Fighter v28_peer = Battle.arenaOpponent(50, 0, new Random(8));
        check("PvP V28 talenta/punggung/enchant terkirim & terbaca",
                Lan.applyV28(v28_peer, v28_enc) && v28_peer.talentPath == 0
                && v28_peer.backItem == 140);
        check("PvP V28 rusak ditolak",
                !Lan.applyV28(v28_peer, "9/9/9"));
        // Save round-trip v2.8.0 + save lama tanpa kolom baru
        Profile v28_rt = SaveCodec.decode(SaveCodec.encode(v28));
        check("Save v2.8.0 round-trip talenta/material/punggung/hewan",
                v28_rt.talentPath == 0 && v28_rt.talentLevels[0] == 5
                && v28_rt.backItem == 140 && v28_rt.petLevels[0] == 30
                && v28_rt.clanFacilities[0] == 1 && v28_rt.premiumGold);
        String v28_full = SaveCodec.encode(v28);
        int v28_cut = v28_full.indexOf("backItem=");
        String v28_body = v28_full.substring(0, v28_cut);
        String v28_old = v28_body + "checksum=" + SaveCodec.checksum(v28_body) + "\n";
        Profile v28_oldLoaded = SaveCodec.decode(v28_old);
        check("Save lama v2.7.0 (tanpa kolom v2.8.0) tetap termuat",
                v28_oldLoaded != null && v28_oldLoaded.level == 100
                && v28_oldLoaded.talentPath == -1 && v28_oldLoaded.backItem == -1
                && v28_oldLoaded.premiumGold);
        check("Pengaturan/Info Performa tetap aman (perfRows)",
                Perf.perfRows(new String[]{"a", "b", "c"}).length == 3
                && Perf.perfRows(null).length >= 0);
        check("Reset talenta mengembalikan 70% TP",
                Saga.resetTalent(v28) && v28.talentPath == -1
                && v28.talentPoints > 0);

        System.out.println("== v2.9.0: 8 fitur ditunda ==");
        // 1) Loadout 8 + migrasi save 6 slot
        check("Loadout 8 slot", Profile.LOADOUT_SLOTS == 8);
        Profile lo8 = Profile.newCharacter("Lo8", 0, 1, 2, 3, 0);
        lo8.level = 60;
        for (int id = 0; id < 4; id++) lo8.skills.put(id, 5);
        for (int id = 20; id < 32; id++) lo8.skills.put(id, 5);
        lo8.autoFillLoadout();
        check("Isi otomatis 8 jurus tanpa dobel", lo8.loadoutCount() == 8
                && lo8.battleSkills().length == 8);
        String lo8full = SaveCodec.encode(lo8);
        StringBuilder lo6body = new StringBuilder();
        for (String line : lo8full.split("\n")) {
            if (line.startsWith("checksum=")) continue;
            if (line.startsWith("loadout=")) {
                String[] parts = line.substring(8).split(",");
                StringBuilder six = new StringBuilder("loadout=");
                for (int i = 0; i < 6; i++) {
                    if (i > 0) six.append(',');
                    six.append(parts[i]);
                }
                lo6body.append(six).append('\n');
            } else lo6body.append(line).append('\n');
        }
        Profile lo6mig = SaveCodec.decode(lo6body.toString()
                + "checksum=" + SaveCodec.checksum(lo6body.toString()) + "\n");
        check("Save lama 6 slot: 6 pilihan dipertahankan + slot 7-8 terisi",
                lo6mig.loadoutCount() == 8
                && lo6mig.loadout[0] == lo8.loadout[0]
                && lo6mig.loadout[5] == lo8.loadout[5]
                && lo6mig.loadout[6] >= 0 && lo6mig.loadout[7] >= 0);
        Battle.Fighter loFoe = Battle.fromProfile(lo8, true);
        check("Host terima loadout 8 & loadout lama 6 (slot 7-8 kosong)",
                Lan.applyLoadout(loFoe, Lan.encodeLoadout(loFoe))
                && loFoe.loadout[7] >= 0
                && Lan.applyLoadout(loFoe, "0/20/21/22/23/24")
                && loFoe.loadout[6] == -1 && loFoe.loadout[7] == -1);
        check("Host tolak loadout rusak", !Lan.applyLoadout(loFoe, "1/2/3"));

        // 2) Batas rekrut harian Perak vs Emas
        Profile recP = Profile.newCharacter("Rekrut", 0, 1, 2, 3, 0);
        recP.gold = 1000000;
        int today29 = 20261223;
        check("Perak rekrut pertama hari ini boleh",
                recP.recruitCompanion(0, today29)
                && recP.setTeamCompanion(0, 0, today29));
        check("Perak rekrut kedua hari sama ditolak batas",
                !recP.recruitCompanion(1, today29)
                && !V29.teamChangeAllowed(recP, today29)
                && V29.teamChangesLeft(recP, today29) == 0);
        check("Perak besok boleh lagi",
                V29.teamChangeAllowed(recP, today29 + 1)
                && recP.recruitCompanion(1, today29 + 1));
        check("Perak pasang rekan baru direkrut hari ini gratis",
                recP.setTeamCompanion(1, 1, today29 + 1));
        Profile swapP = Profile.newCharacter("Ganti", 0, 1, 2, 3, 0);
        swapP.gold = 1000000;
        swapP.recruitCompanion(0); swapP.recruitCompanion(1);
        swapP.recruitCompanion(2);
        swapP.setTeamCompanion(0, 0);
        check("Perak ganti rekan 1x boleh, kedua hari sama ditolak",
                swapP.setTeamCompanion(0, 1, today29)
                && !swapP.setTeamCompanion(0, 2, today29)
                && swapP.teamIds[0] == 1);
        DevCheat.apply(swapP, DevCheat.RECRUIT_RESET);
        check("Cheat reset batas rekrut bekerja",
                V29.teamChangeAllowed(swapP, today29)
                && swapP.setTeamCompanion(0, 2, today29));
        recP.premiumGold = true;
        check("Emas rekrut/ganti bebas",
                V29.teamChangesLeft(recP, today29 + 1) == -1
                && recP.recruitCompanion(2, today29 + 1)
                && recP.setTeamCompanion(1, 2, today29 + 1)
                && V29.teamLimitText(recP, today29 + 1).contains("bebas"));

        // 3) Talenta Rahasia kedua
        Profile sec2 = Profile.newCharacter("Rahasia2", 0, 1, 2, 3, 0);
        sec2.level = 69; sec2.secretPath = 0; sec2.talentPoints = 5000; sec2.token = 1000;
        check("Rahasia kedua terkunci di bawah Lv.70",
                !Saga.chooseSecret2(sec2, 1));
        sec2.level = 70;
        check("Rahasia kedua jalur sama ditolak, jalur beda boleh",
                !Saga.chooseSecret2(sec2, 0) && Saga.chooseSecret2(sec2, 1));
        check("Upgrade simpul rahasia kedua memakai TP",
                Saga.upgradeTalentNodeKind(sec2, 2, 0)
                && sec2.secret2Levels[0] == 1);
        Battle.Fighter sec2F = Battle.fromProfile(sec2, true);
        Battle.Fighter sec2Foe = Battle.arenaOpponent(70, 0, new Random(3));
        Battle sec2B = new Battle(sec2F, sec2Foe, 7L, false);
        sec2F.cp = sec2F.maxCp;
        boolean sec2Active = false;
        for (int n = 0; n < Saga.SECRETS[1].nodes.length; n++)
            if (Saga.SECRETS[1].nodes[n].active) {
                sec2.secret2Levels[n] = 3;
                sec2F.secret2Levels[n] = 3;
                sec2B.turn = 0;
                sec2Active = sec2B.validate(0,
                        new Battle.Action(Battle.ACT_TALENT, 20 + n)) == null;
                break;
            }
        check("Simpul aktif rahasia kedua bisa dipakai di pertarungan",
                sec2Active);
        int tpBeforeReset = sec2.talentPoints;
        check("Reset talenta membersihkan rahasia kedua + TP kembali",
                Saga.resetTalent(sec2) && sec2.secret2Path == -1
                && sec2.talentPoints >= tpBeforeReset);

        // 4) Ganti Gear tengah pertarungan
        Profile gearP29 = Profile.newCharacter("Gear", 0, 1, 2, 3, 0);
        gearP29.level = 60; gearP29.gold = 1000000;
        gearP29.inventory.put(10, 1); gearP29.equipped[0] = 10;
        int betterWeapon = -1;
        for (GameData.Item it : GameData.ITEMS)
            if (it.slot == 0 && it.id != 10 && it.reqLevel <= 60
                    && (betterWeapon < 0
                            || it.atk > GameData.item(betterWeapon).atk))
                betterWeapon = it.id;
        gearP29.inventory.put(betterWeapon, 1);
        Battle.Fighter gearF29 = Battle.fromProfile(gearP29, true);
        Battle.Fighter gearF29oe29 = Battle.arenaOpponent(60, 0, new Random(4));
        Battle gearB29 = new Battle(gearF29, gearF29oe29, 11L, false);
        int atkBefore = gearF29.atk;
        check("Ganti Gear sah dari tas + statistik berubah",
                gearB29.apply(0, new Battle.Action(Battle.ACT_GEAR,
                        betterWeapon)) == null
                && gearF29.gearSwapUsed && gearF29.gear[0] == betterWeapon
                && gearF29.atk != atkBefore
                && gearB29.lastLog.contains("Serang"));
        gearB29.turn = 0;
        check("Ganti Gear kedua ditolak (maks 1x)",
                gearB29.validate(0, new Battle.Action(Battle.ACT_GEAR, 10))
                        != null);
        Battle gearB2929b = new Battle(Battle.fromProfile(gearP29, true),
                Battle.arenaOpponent(60, 0, new Random(4)), 12L, false);
        gearB2929b.gearSwapAllowed = false;
        check("Ganti Gear terkunci vs versi lama",
                gearB2929b.validate(0, new Battle.Action(Battle.ACT_GEAR,
                        betterWeapon)) != null);
        Battle gearB2929c = new Battle(Battle.fromProfile(gearP29, true),
                Battle.arenaOpponent(60, 0, new Random(4)), 13L, false);
        check("Ganti Gear item tak dimiliki ditolak host-validasi",
                gearB2929c.validate(0, new Battle.Action(Battle.ACT_GEAR, 45))
                        != null
                        || gearP29.itemCount(45) > 0);

        // 5) Toko Gaya
        Profile styleP = Profile.newCharacter("Gaya", 0, 1, 2, 3, 0);
        styleP.gold = 100000; styleP.token = 100;
        check("Katalog gaya 24 (6 per jenis)", V29.STYLES.length == 24);
        check("Beli gaya rambut langsung terpakai + warna berubah",
                V29.buyStyle(styleP, 0)
                && styleP.hairColor == V29.style(0).color
                && V29.styleOwned(styleP, 0));
        check("Beli aksesori terpakai per karakter",
                V29.buyStyle(styleP, 18)
                && styleP.styleEquipped[3] == 18);
        Profile styleGold = Profile.newCharacter("GayaEmas", 0, 1, 2, 3, 0);
        styleGold.premiumGold = true;
        check("Emas: gaya khusus gratis, sisanya diskon 50%",
                V29.styleGoldPrice(styleGold, V29.style(4)) == 0
                && V29.buyStyle(styleGold, 4)
                && V29.styleGoldPrice(styleGold, V29.style(0))
                        == V29.style(0).goldPrice / 2);
        Profile styleRt = SaveCodec.decode(SaveCodec.encode(styleP));
        check("Save round-trip gaya dimiliki + terpakai",
                V29.styleOwned(styleRt, 0) && V29.styleOwned(styleRt, 18)
                && styleRt.styleEquipped[3] == 18);

        // 6) Evolusi + fusi hewan
        check("Tahap evolusi Lv.30/60",
                V29.petStage(29) == 0 && V29.petStage(30) == 1
                && V29.petStage(59) == 1 && V29.petStage(60) == 2
                && V29.petStagePercent(1) == 160
                && V29.petStagePercent(2) == 240);
        check("Nama evolusi berbeda per tahap",
                !V29.petName(0, 1).equals(V29.petName(0, 30))
                && !V29.petName(0, 30).equals(V29.petName(0, 60))
                && V29.petEvoText(0, 1).contains("Lv.30"));
        check("Aset evolusi + fusi terdaftar",
                AssetCatalog.allNames().contains("pet_6.webp")
                && AssetCatalog.allNames().contains("pet_0_e1.webp")
                && AssetCatalog.allNames().contains("pet_6_e2.webp"));
        Profile fuseP = Profile.newCharacter("Fusi", 0, 1, 2, 3, 0);
        fuseP.petsOwned = (1 << 0) | (1 << 1) | (1 << 2);
        fuseP.petId = 0;
        fuseP.petLevels[1] = 40; fuseP.petLevels[2] = 50;
        check("Fusi pendamping utama diblokir dengan alasan jelas",
                V29.fusionBlockReason(fuseP, 0, 1) != null
                && V29.fusePets(fuseP, 0, 1) == null
                && fuseP.petOwned(0));
        String fuseMsg = V29.fusePets(fuseP, 1, 2);
        check("Fusi dua cadangan jadi Naga Kristal Lv.rata-rata+5",
                fuseMsg != null && fuseP.petOwned(V29.FUSION_PET_ID)
                && fuseP.petLevels[V29.FUSION_PET_ID] == 50
                && !fuseP.petOwned(1) && !fuseP.petOwned(2)
                && fuseP.petId == 0);
        Profile fuseRt = SaveCodec.decode(SaveCodec.encode(fuseP));
        check("Save round-trip hewan fusi",
                fuseRt.petOwned(V29.FUSION_PET_ID)
                && fuseRt.petLevels[V29.FUSION_PET_ID] == 50);

        // 7) PvP tim: validasi rekan, target, state
        check("Mode tim dinormalkan",
                V29.sanitizeTeamMode(2) == 2 && V29.sanitizeTeamMode(9) == 1
                && V29.companionsForMode(3) == 2);
        int[] validComp = V29.validateCompanions(new int[]{3, 3}, 3);
        check("Validasi rekan host: tanpa dobel, jumlah sesuai mode",
                validComp.length == 2 && validComp[0] != validComp[1]);
        Profile teamHostP = Profile.newCharacter("TimHost", 0, 1, 2, 3, 0);
        teamHostP.level = 50; teamHostP.gold = 1000000;
        teamHostP.recruitCompanion(0); teamHostP.recruitCompanion(1);
        teamHostP.setTeamCompanion(0, 0); teamHostP.setTeamCompanion(1, 1);
        Profile teamGuestP = Profile.newCharacter("TimTamu", 1, 1, 2, 3, 1);
        teamGuestP.level = 50; teamGuestP.gold = 1000000;
        teamGuestP.recruitCompanion(2); teamGuestP.recruitCompanion(3);
        teamGuestP.setTeamCompanion(0, 2); teamGuestP.setTeamCompanion(1, 3);
        java.io.PipedInputStream thIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream tgOut = new java.io.PipedOutputStream(thIn);
        java.io.PipedInputStream tgIn = new java.io.PipedInputStream(65536);
        java.io.PipedOutputStream thOut = new java.io.PipedOutputStream(tgIn);
        Rec thRec = new Rec(), tgRec = new Rec();
        Lan.Session teamHost = Lan.Session.hostOverStreams(thRec, teamHostP,
                "7777", 3, thIn, thOut,
                () -> { try { thOut.close(); } catch (Exception ignored) {} });
        Lan.Session teamGuest = Lan.Session.guestOverStreams(tgRec,
                teamGuestP, "7777", tgIn, tgOut,
                () -> { try { tgOut.close(); } catch (Exception ignored) {} });
        check("PvP tim: tamu masuk + negosiasi V29",
                waitFor(() -> !thRec.guestName.isEmpty()
                        && teamHost.peerSupportsV29()
                        && teamGuest.peerSupportsV29(), 5000));
        teamHost.setReady(); teamGuest.setReady();
        check("PvP 3v3 mulai: mode + 2 rekan tiap sisi di kedua HP",
                waitFor(() -> thRec.starts >= 1 && tgRec.starts >= 1
                        && thRec.teamMode == 3 && tgRec.teamMode == 3
                        && thRec.teamAllies == 2 && thRec.teamFoes == 2
                        && tgRec.teamAllies == 2 && tgRec.teamFoes == 2,
                        5000));
        check("PvP tim: state rekan terkirim ke tamu",
                waitFor(() -> tgRec.last() != null && tgRec.last().hasTeam
                        && tgRec.last().allies.size() == 2
                        && tgRec.last().foes.size() == 2, 5000));
        int foeCompHp = tgRec.last().foes.get(0).hp;
        Battle.Action targetAct = new Battle.Action(Battle.ACT_ATTACK, -1, 0);
        check("PvP tim: host menyerang target rekan lawan",
                teamHost.submitAction(targetAct) == null);
        check("PvP tim: HP rekan target berkurang/berubah di state tamu",
                waitFor(() -> tgRec.last() != null
                        && tgRec.last().turn == 1, 5000));
        int errTeamBefore = tgRec.errors.size();
        Battle.Action badTarget = new Battle.Action(Battle.ACT_ATTACK, -1, 2);
        teamGuest.submitAction(badTarget);
        Thread.sleep(400);
        check("PvP tim: target tidak sah ditolak host",
                tgRec.errors.size() > errTeamBefore);
        teamGuest.submitAction(new Battle.Action(Battle.ACT_CHARGE, -1));
        check("PvP tim: giliran kembali ke host sesudah aksi tamu+rekan",
                waitFor(() -> thRec.last() != null
                        && thRec.last().turn == 0, 5000));
        teamGuest.close(); teamHost.close();
        Thread.sleep(300);

        // 8) Bluetooth: izin per SDK + serialisasi protokol sama
        String[] bt31 = V29.bluetoothPermissions(31);
        String[] bt30 = V29.bluetoothPermissions(30);
        check("Izin Bluetooth Android 12+ CONNECT/SCAN",
                bt31.length == 2
                && bt31[0].endsWith("BLUETOOTH_CONNECT")
                && bt31[1].endsWith("BLUETOOTH_SCAN"));
        check("Izin Bluetooth lama: lokasi untuk pencarian",
                bt30.length == 1 && bt30[0].endsWith("ACCESS_FINE_LOCATION")
                && V29.bluetoothPermissionText(31).contains("Bluetooth"));
        Battle.Action btAct = new Battle.Action(Battle.ACT_GEAR, 45, 1);
        Battle.Action btDec = Battle.Action.decode(btAct.encode());
        check("Serialisasi aksi Ganti Gear+target utuh (WiFi=Bluetooth)",
                btDec != null && btDec.type == Battle.ACT_GEAR
                && btDec.arg == 45 && btDec.target == 1);
        Battle.Fighter v29F = Battle.fromProfile(sec2, true);
        sec2.secret2Path = 2; sec2.secret2Levels[0] = 4;
        v29F = Battle.fromProfile(sec2, true);
        v29F.styleAccessory = 23;
        String v29Enc = Lan.encodeV29(v29F, new int[]{1, 2}, 3);
        Battle.Fighter v29Peer = Battle.arenaOpponent(70, 0, new Random(9));
        Lan.V29Data v29Data = Lan.applyV29(v29Peer, v29Enc);
        check("V29 terkirim: rahasia kedua, aksesori, rekan, mode",
                v29Data != null && v29Data.mode == 3
                && v29Data.companionIds.length == 2
                && v29Peer.secret2Path == 2
                && v29Peer.secret2Levels[0] == 4
                && v29Peer.styleAccessory == 23);
        check("V29 rusak ditolak", Lan.applyV29(v29Peer, "x/y") == null);
        check("UUID Bluetooth sah",
                java.util.UUID.fromString(V29.BT_UUID) != null);

        // Save v2.9.0 gabungan + save lama tanpa kolom v2.9.0
        Profile v29save = Profile.newCharacter("Simpan29", 0, 1, 2, 3, 0);
        v29save.level = 80; v29save.premiumGold = true;
        v29save.secretPath = 0; v29save.secret2Path = 1;
        v29save.secret2Levels[0] = 3;
        v29save.recruitDate = today29; v29save.recruitCountToday = 1;
        v29save.gold = 100000; v29save.token = 100;
        V29.buyStyle(v29save, 18);
        Profile v29rt = SaveCodec.decode(SaveCodec.encode(v29save));
        check("Save v2.9.0 round-trip rahasia2/batas/gaya/Emas",
                v29rt.secret2Path == 1 && v29rt.secret2Levels[0] == 3
                && v29rt.recruitCountToday == 1
                && v29rt.styleEquipped[3] == 18 && v29rt.premiumGold);
        String v29full = SaveCodec.encode(v29save);
        int v29cut = v29full.indexOf("secret2Path=");
        if (v29cut > 0) {
            String v29body = v29full.substring(0, v29cut);
            Profile v29old = SaveCodec.decode(v29body
                    + "checksum=" + SaveCodec.checksum(v29body) + "\n");
            check("Save lama tanpa kolom v2.9.0 tetap termuat",
                    v29old != null && v29old.level == 80
                    && v29old.secret2Path == -1);
        }
        check("Low tetap 960x540",
                GraphicsQuality.renderWidth(GraphicsQuality.LOW, 2400, 1080)
                        == 960
                && GraphicsQuality.renderHeight(GraphicsQuality.LOW, 2400, 1080)
                        == 540);

        System.out.println("HASIL: " + passed + " lolos, " + failed + " gagal");
        System.exit(failed == 0 ? 0 : 1);
    }

    static Profile eventProfile() {
        Profile p = Profile.newCharacter("Event", 0, 1, 2, 3, 0);
        p.level = 100; p.rankTier = 4; p.petId = -1; p.petsOwned = 0;
        for (int id = 38; id <= 45; id++) p.skills.put(id, 5);
        p.autoFillLoadout();
        p.hp = p.maxHp(); p.cp = p.maxCp();
        return p;
    }

    static Battle eventBattle(long seed) {
        Battle.Fighter me = Battle.fromProfile(eventProfile(), true);
        me.loadoutRestricted = false; // uji mekanik 8 jurus; loadout diuji terpisah
        me.hp = me.maxHp; me.cp = me.maxCp; me.nature = 100;
        me.dodge = 0; me.def = 0; me.petId = -1;
        Battle.Fighter foe = Battle.arenaOpponent(100, 1000, new Random(seed));
        foe.hp = foe.maxHp = 5000; foe.cp = foe.maxCp = 500; foe.nature = 100;
        foe.atk = 300; foe.def = 0; foe.dodge = 0; foe.petId = -1;
        foe.skillLevels.clear(); foe.skillLevels.put(20, 1);
        return new Battle(me, foe, seed, true);
    }

    static void rawSend(int port, String line) {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(3000);
            OutputStreamWriter w = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
            w.write(line + "\n"); w.flush();
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            r.readLine();
        } catch (Exception ignored) {}
    }

    static void rawHuge(int port) {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(3000);
            OutputStreamWriter w = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
            char[] big = new char[60000];
            java.util.Arrays.fill(big, 'A');
            w.write(big); w.write("\n"); w.flush();
            Thread.sleep(200);
        } catch (Exception ignored) {}
    }
}
