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
        Lan.State last() { return states.isEmpty() ? null : states.get(states.size() - 1); }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== Data & elemen ==");
        check("40 misi", GameData.MISSIONS.size() == 40);
        check("32 jurus", GameData.SKILLS.size() == 32);
        check("Api kuat atas Angin", GameData.elementMultiplier(0, 4) > 1.3);
        check("Angin lemah lawan Api", GameData.elementMultiplier(4, 0) < 0.8);
        check("Elemen sama netral", GameData.elementMultiplier(2, 2) == 1.0);

        System.out.println("== Profil, level, toko, akademi, hewan ==");
        Profile p = Profile.newCharacter("Raka!@#", 0, 1, 2, 3, 0);
        check("Nama dibersihkan", p.name.equals("Raka"));
        check("Jurus awal elemen+umum", p.skillLevel(0) == 1 && p.skillLevel(20) == 1);
        int lv0 = p.level;
        int ups = p.addXp(100000);
        check("Naik banyak level, maks 50", ups > 0 && p.level == 50);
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
        check("Gelar ujian awal", p.rankTitle().equals("Siswa Desa"));
        p.missionsDone |= (1L << 4) | (1L << 9);
        check("Gelar naik setelah ujian bos", p.rankTitle().equals("Penjaga Desa"));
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
