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
        volatile String guestName = "";
        volatile boolean disconnected = false, discWin = false, rematchReq = false;
        public void onStatus(String m) { statuses.add(m); }
        public void onLobby(String g, boolean hr, boolean gr) { guestName = g; }
        public void onBattleStart(int idx, Battle.Fighter me, Battle.Fighter foe) { startIndex = idx; starts++; }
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
        check("38 jurus (32 lama + 6 eksklusif)", GameData.SKILLS.size() == 38);
        check("Api kuat atas Angin", GameData.elementMultiplier(0, 4) > 1.3);
        check("Angin lemah lawan Api", GameData.elementMultiplier(4, 0) < 0.8);
        check("Elemen sama netral", GameData.elementMultiplier(2, 2) == 1.0);

        System.out.println("== Profil, level, toko, akademi, hewan ==");
        Profile p = Profile.newCharacter("Raka!@#", 0, 1, 2, 3, 0);
        check("Nama dibersihkan", p.name.equals("Raka"));
        check("Jurus awal elemen+umum", p.skillLevel(0) == 1 && p.skillLevel(20) == 1);
        int lv0 = p.level;
        int ups = p.addXp(100000);
        check("XP besar tertahan gerbang Chunin Lv.20", ups > 0 && p.level == 20
                && p.xp == p.xpForNext() && p.xpGated());
        p.level = 10; p.xp = 0; p.hp = p.maxHp(); p.cp = p.maxCp();
        check("Level awal naik", lv0 == 1);
        p.gold = 100000; p.token = 100;
        check("Beli item", p.buyItem(0) && p.itemCount(0) == 4);
        check("Beli senjata", p.buyItem(13));
        check("Pakai senjata menaikkan serang", p.equipItem(13) && p.attack() > 40);
        check("Belajar jurus elemen", p.learnOrUpgrade(1) && p.skillLevel(1) == 1);
        check("Tolak jurus elemen lain", !p.learnOrUpgrade(4));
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
        a.skills.put(28, 1); a.hp = a.maxHp(); a.cp = a.maxCp();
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
            else { skillOk &= kind >= 5 && kind <= 22; generalKinds.add(kind); }
        }
        check("Ikon 38 jurus: elemen+tier benar, umum+eksklusif berbeda-beda",
                skillOk && generalKinds.size() == 18);
        check("Jurus tidak dikenal aman", Art.skillIconKind(999) == 5 && Art.skillTier(-3) == 0);
        boolean petOk = true;
        for (int i = 0; i < GameData.PETS.length; i++)
            petOk &= Art.petBelly(i) != Art.petAccent(i);
        check("6 hewan punya warna pendamping", petOk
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
        check("Versi updater 2.1.0/code 7", UpdaterCore.CURRENT_VERSION_CODE == 7
                && UpdaterCore.CURRENT_VERSION_NAME.equals("2.1.0"));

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
        check("Cheat level maksimum berhenti di gerbang Chunin 20",
                xpDev.level == 20 && xpDev.xpGated() && xpDev.xp == xpDev.xpForNext()
                && xpDev.hp == xpDev.maxHp() && xpDev.cp == xpDev.maxCp());
        String maxMsg = DevCheat.apply(xpDev, DevCheat.LEVEL_UP);
        check("Cheat naik level tertahan gerbang", xpDev.level == 20
                && maxMsg.contains("Ujian Chunin"));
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
        for (int id = 20; id < 32; id++) skillsOk &= itemDev.skillLevel(id) == 5;
        check("Semua jurus elemen sendiri+umum Lv.5, elemen lain tertutup",
                skillsOk && itemDev.skillLevel(0) == 0 && itemDev.battleSkills().length == 8);
        DevCheat.apply(itemDev, DevCheat.PETS_MAX);
        check("Semua hewan terbuka, pendamping Lv.100",
                itemDev.petsOwned == 63 && itemDev.petId >= 0 && itemDev.petLevel == 100);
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
        boolean gearOk = itemDev.forgeWeapon == 20 && itemDev.forgeArmor == 20;
        for (int slot = 0; slot < 6; slot++)
            gearOk &= itemDev.equipped[slot] == new int[]{73, 77, 93, 94, 91, 81}[slot]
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
        int[] slotCounts = new int[6];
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
                    && it.id <= 104;
        }
        check("Katalog 99 item (28 senjata, 23 pakaian, aksesori, 6 ramuan)",
                GameData.ITEMS.size() == 99 && slotCounts[0] == 28 && slotCounts[1] == 23
                        && slotCounts[2] == 10 && slotCounts[3] == 10 && slotCounts[4] == 9
                        && slotCounts[5] == 13 && consumables == 6);
        check("Semua item punya deskriptor gambar unik", itemKeys.size() == 99 && itemDescOk);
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
        check("38 jurus punya animasi sendiri-sendiri (id & nama unik)",
                skillAnimIds.size() == 38 && skillAnimNames.size() == 38 && skillAnimOk);
        java.util.Set<Integer> weaponAnimIds = new java.util.HashSet<>();
        java.util.Set<String> weaponAnimNames = new java.util.HashSet<>();
        int weaponTotal = 0;
        for (GameData.Item it : GameData.ITEMS) {
            if (!CatalogArt.isWeapon(it.id)) continue;
            weaponTotal++;
            weaponAnimIds.add(CatalogArt.weaponAnimId(it.id));
            weaponAnimNames.add(CatalogArt.weaponAnimName(it.id));
        }
        check("28 senjata punya animasi serang sendiri-sendiri",
                weaponTotal == 28 && weaponAnimIds.size() == 28 && weaponAnimNames.size() == 28);
        java.util.Set<String> petKeys = new java.util.HashSet<>();
        for (GameData.Pet pet : GameData.PETS) petKeys.add(CatalogArt.petKey(pet.id));
        java.util.Set<String> enemyKeys = new java.util.HashSet<>();
        for (GameData.Mission m : GameData.MISSIONS) enemyKeys.add(CatalogArt.enemyKey(m.id));
        check("6 hewan & 40 musuh punya deskriptor gambar unik",
                petKeys.size() == 6 && enemyKeys.size() == 40);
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

        System.out.println("== Level 100, ujian pangkat, Easy/Hard v2.1.0 ==");
        // Gerbang 20/40/80 dari XP besar + cheat, lulus membuka gerbang.
        Profile gate = Profile.newCharacter("Gerbang", 0, 0, 0, 0, 0);
        gate.addXp(1000000);
        check("Gerbang Chunin: stuck Lv.20 XP penuh",
                gate.level == 20 && gate.xp == gate.xpForNext() && gate.xpGated()
                        && gate.gateMessage().contains("Ujian Chunin"));
        DevCheat.apply(gate, DevCheat.XP_1000);
        check("Cheat XP tidak melewati gerbang", gate.level == 20 && gate.xp == gate.xpForNext());
        check("Ujian Chunin terbuka di Lv.20", Exam.examUnlocked(gate, 0)
                && !Exam.examUnlocked(gate, 1));
        Exam.Reward easyChunin = Exam.applyExamReward(gate, 0, Exam.EASY);
        check("Lulus Easy Chunin: pangkat naik + token + senjata eksklusif",
                gate.rankTier == 1 && gate.rankName().equals("Chunin")
                        && easyChunin.token == 50 && gate.itemCount(70) == 1
                        && easyChunin.itemIds.contains(70) && !gate.xpGated());
        gate.addXp(1000000);
        check("Gerbang Jounin: stuck Lv.40", gate.level == 40 && gate.xpGated()
                && gate.gateMessage().contains("Ujian Jounin"));
        Exam.Reward hardJounin = Exam.applyExamReward(gate, 1, Exam.HARD);
        check("Lulus Hard Jounin: token besar + baju + jurus + jimat eksklusif",
                gate.rankTier == 2 && hardJounin.token == 400
                        && gate.itemCount(75) == 1 && gate.itemCount(79) == 1
                        && gate.skillLevel(33) == 1 && hardJounin.skillId == 33);
        gate.addXp(1000000);
        check("Gerbang Anbu: stuck Lv.80", gate.level == 80 && gate.xpGated()
                && gate.gateMessage().contains("Ujian Anbu"));
        Exam.applyExamReward(gate, 2, Exam.EASY);
        gate.addXp(1000000);
        check("Cap Lv.100 sebelum ujian Kage", gate.level == 100 && gate.xp == 0
                && gate.rankName().equals("Anbu") && !gate.xpGated());
        Exam.Reward hardKage = Exam.applyExamReward(gate, 3, Exam.HARD);
        check("Lulus Hard Kage: gelar Kage + hadiah eksklusif",
                gate.rankTier == 4 && gate.rankName().equals("Kage")
                        && hardKage.token == 1600 && gate.itemCount(77) == 1
                        && gate.itemCount(81) == 1 && gate.skillLevel(35) == 1);
        check("Jurus eksklusif tampil di menu pertarungan",
                java.util.Arrays.stream(gate.battleSkills()).anyMatch(id -> id == 35));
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
            ep.rankTier = i; ep.level = Profile.EXAM_GATE[i];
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
        String passMsg = DevCheat.apply(cheatP, DevCheat.PASS_EXAM);
        check("Cheat lulus ujian berikutnya membuka gerbang",
                cheatP.rankTier == 1 && cheatP.level == 20 && passMsg.contains("Chunin")
                        && cheatP.itemCount(70) == 0);
        DevCheat.apply(cheatP, DevCheat.RANK_KAGE);
        check("Cheat pangkat Kage Lv.100",
                cheatP.rankTier == 4 && cheatP.level == 100 && cheatP.rankName().equals("Kage"));
        // Migrasi save lama: Lv.50 = Jounin, Lv.20 persis belum Chunin.
        Profile legacy50 = Profile.newCharacter("Lama50", 0, 0, 0, 0, 0);
        legacy50.level = 50;
        String enc50 = SaveCodec.encode(legacy50);
        String body50 = enc50.substring(0, enc50.lastIndexOf("checksum="));
        for (String col : new String[]{"rank=", "examEasy=", "examHard=",
                "missionEasy=", "missionHard="}) {
            int migA = body50.indexOf(col);
            if (migA >= 0) body50 = body50.substring(0, migA)
                    + body50.substring(body50.indexOf(10, migA) + 1);
        }
        Profile mig50 = SaveCodec.decode(body50 + "checksum=" + SaveCodec.checksum(body50) + "\n");
        check("Migrasi save lama Lv.50 = Jounin, gerbang Anbu 80",
                mig50.rankTier == 2 && mig50.rankName().equals("Jounin")
                        && mig50.nextExamGate() == 80 && !mig50.xpGated());
        Profile legacy20 = Profile.newCharacter("Lama20", 0, 0, 0, 0, 0);
        legacy20.level = 20; legacy20.xp = 9999;
        String enc20 = SaveCodec.encode(legacy20);
        String body20 = enc20.substring(0, enc20.lastIndexOf("checksum="));
        for (String col : new String[]{"rank=", "examEasy=", "examHard=",
                "missionEasy=", "missionHard="}) {
            int bi = body20.indexOf(col);
            if (bi >= 0) body20 = body20.substring(0, bi)
                    + body20.substring(body20.indexOf('\n', bi) + 1);
        }
        Profile mig20 = SaveCodec.decode(body20 + "checksum=" + SaveCodec.checksum(body20) + "\n");
        check("Migrasi save lama Lv.20 persis belum lulus Chunin (XP tertahan)",
                mig20.rankTier == 0 && mig20.xpGated() && mig20.xp <= mig20.xpForNext());
        // Save baru bolak-balik pangkat/ujian/mode + item/jurus eksklusif.
        Profile rt = SaveCodec.decode(SaveCodec.encode(gate));
        check("Save v2.1.0 bolak-balik pangkat & hadiah eksklusif",
                rt.rankTier == 4 && rt.level == 100 && rt.itemCount(77) == 1
                        && rt.skillLevel(35) == 1 && rt.examHardDone == gate.examHardDone);

        System.out.println();
        System.out.println("HASIL: " + passed + " lolos, " + failed + " gagal");
        System.exit(failed == 0 ? 0 : 1);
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
