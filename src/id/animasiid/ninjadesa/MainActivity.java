package id.animasiid.ninjadesa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Ninja Desa: Jalan Elemen — RPG ninja orisinal, full offline + PvP WiFi LAN. */
public class MainActivity extends Activity {
    GameView view;
    static final int REQ_EXPORT = 41, REQ_IMPORT = 42;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "crash.txt"));
                o.write((e.toString() + "\n").getBytes(StandardCharsets.UTF_8));
                for (StackTraceElement el : e.getStackTrace())
                    o.write((el.toString() + "\n").getBytes(StandardCharsets.UTF_8));
                o.close();
            } catch (Exception ignored) {}
            System.exit(1);
        });
        view = new GameView(this);
        setContentView(view);
        view.loadAll();
        Sound.startMusic();
    }

    @Override protected void onPause() {
        super.onPause();
        if (view != null) view.saveCurrent();
        Sound.stopMusic();
    }

    @Override protected void onResume() {
        super.onResume();
        Sound.startMusic();
        if (view != null) view.invalidate();
    }

    @Override protected void onDestroy() {
        if (view != null) view.shutdown();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (view != null && view.handleBack()) return;
        super.onBackPressed();
    }

    void exportBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, "ninja-desa-cadangan.txt");
        startActivityForResult(i, REQ_EXPORT);
    }

    void importBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_IMPORT);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                o.write(view.makeBackup().getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Cadangan tersimpan.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Gagal menyimpan cadangan.", Toast.LENGTH_LONG).show();
            }
        } else if (req == REQ_IMPORT) {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[4096];
                int n;
                while ((n = r.read(buf)) > 0) {
                    sb.append(buf, 0, n);
                    if (sb.length() > 1_000_000) throw new IllegalArgumentException("terlalu besar");
                }
                view.applyBackup(sb.toString());
                Toast.makeText(this, "Cadangan dipulihkan.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Berkas cadangan tidak sah.", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ================= GameView =================
    static final class GameView extends View {
        static final int S_SLOTS = 0, S_CREATE = 1, S_VILLAGE = 2, S_PANEL = 3,
                S_BATTLE = 4, S_PVP = 5;
        static final float DW = 1280f, DH = 720f;

        final MainActivity act;
        final Handler handler = new Handler(Looper.getMainLooper());
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final List<Btn> buttons = new ArrayList<>();
        final Random rng = new Random();

        int screen = S_SLOTS;
        final Profile[] slots = new Profile[3];
        final boolean[] slotCorrupt = new boolean[3];
        int selSlot = 0;
        Profile profile;
        String toastMsg = "";
        long toastUntil = 0;

        // Buat karakter
        String newName = "Ninja";
        int newGender = 0, newElement = 0;
        int newHair = 0xFF263238, newOutfit = 0xFF1565C0, newHeadband = 0xFFC62828;

        // Panel
        String panel = "";
        int panelScroll = 0, panelArg = -1;
        float dragStartY = -1, dragScrollStart = 0;
        boolean dragged = false;

        // Pertarungan
        Battle battle;
        int battleMode = 0; // 0 misi, 1 arena, 2 latihan, 3 pvp
        GameData.Mission curMission;
        int selActionType = Battle.ACT_ATTACK, selActionArg = -1;
        String battleNote = "";
        boolean resultDone = false, capturedPet = false;
        long animStart = 0;
        int animActor = -1, animKind = -2;
        String resultText = "";

        // PvP
        Lan.Session session;
        int myPvpIndex = 0;
        String pvpStatus = "", pvpCode = "", foeName = "";
        boolean hostReady = false, guestReady = false, iAmHost = false;
        boolean rematchAsked = false;
        // Chat PvP WiFi (riwayat sesi saja, tidak disimpan)
        final List<String> chatLog = new ArrayList<>();
        boolean chatOpen = false;
        int chatUnread = 0;
        List<Lan.Room> rooms = new ArrayList<>();
        boolean searching = false;
        WifiManager.MulticastLock multicastLock;
        long pvpDeadlineUi = 0;

        boolean vibrateOn = true;

        // Pembaruan dalam aplikasi (repo GitHub publik, patch delta)
        String updateStatus = "Versi terpasang " + UpdaterCore.CURRENT_VERSION_NAME
                + ". Tekan Periksa Pembaruan.";
        UpdateManifest updateManifest;
        boolean updateBusy = false;
        File downloadedUpdateApk;

        static final class Btn {
            final RectF r; final String id;
            Btn(float x, float y, float w, float h, String id) {
                r = new RectF(x, y, x + w, y + h); this.id = id;
            }
        }

        GameView(MainActivity act) {
            super(act);
            this.act = act;
            setFocusable(true);
            SharedPreferences sp = act.getSharedPreferences("ninjadesa", Context.MODE_PRIVATE);
            Sound.musicOn = sp.getBoolean("music", true);
            Sound.sfxOn = sp.getBoolean("sfx", true);
            vibrateOn = sp.getBoolean("vibrate", true);
            // Animasi halus ~30fps hanya saat perlu.
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    if (screen == S_BATTLE || screen == S_VILLAGE || screen == S_SLOTS)
                        invalidate();
                    handler.postDelayed(this, 50);
                }
            }, 50);
        }

        // ---------- Simpan/muat ----------
        File slotFile(int i) { return new File(act.getFilesDir(), "save" + i + ".dat"); }

        void loadAll() {
            for (int i = 0; i < 3; i++) {
                slots[i] = null; slotCorrupt[i] = false;
                File f = slotFile(i);
                if (!f.exists()) continue;
                try {
                    slots[i] = SaveCodec.decode(readFile(f));
                } catch (Exception e) {
                    File bak = new File(act.getFilesDir(), "save" + i + ".bak");
                    try {
                        slots[i] = SaveCodec.decode(readFile(bak));
                        toast("Save slot " + (i + 1) + " dipulihkan dari cadangan.");
                    } catch (Exception e2) {
                        slotCorrupt[i] = true;
                    }
                }
            }
            if (Updater.autoCheckDue(act)) checkUpdate(true);
            if (new File(act.getFilesDir(), "crash.txt").exists()) {
                toast("Game sempat tertutup karena kesalahan. Progres terakhir tetap tersimpan.");
                new File(act.getFilesDir(), "crash.txt").delete();
            }
            invalidate();
        }

        String readFile(File f) throws Exception {
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] data = new byte[(int) Math.min(f.length(), 300_000)];
                int off = 0, n;
                while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                return new String(data, 0, off, StandardCharsets.UTF_8);
            }
        }

        void saveSlot(int i) {
            if (slots[i] == null) return;
            try {
                File f = slotFile(i);
                if (f.exists()) {
                    File bak = new File(act.getFilesDir(), "save" + i + ".bak");
                    try (FileInputStream in = new FileInputStream(f);
                         FileOutputStream o = new FileOutputStream(bak)) {
                        byte[] buf = new byte[8192]; int n;
                        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                    }
                }
                File tmp = new File(act.getFilesDir(), "save" + i + ".tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) {
                    o.write(SaveCodec.encode(slots[i]).getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(f)) {
                    try (FileOutputStream o = new FileOutputStream(f)) {
                        o.write(SaveCodec.encode(slots[i]).getBytes(StandardCharsets.UTF_8));
                    }
                }
                slotCorrupt[i] = false;
            } catch (Exception ignored) {}
        }

        void saveCurrent() {
            if (profile != null) saveSlot(selSlot);
        }

        String makeBackup() {
            return SaveCodec.encodeBackup(slots,
                    "music=" + Sound.musicOn + ",sfx=" + Sound.sfxOn + ",vibrate=" + vibrateOn);
        }

        void applyBackup(String text) {
            String[] settings = new String[1];
            Profile[] restored = SaveCodec.decodeBackup(text, settings);
            for (int i = 0; i < 3; i++) {
                slots[i] = restored[i];
                if (slots[i] != null) saveSlot(i);
                else slotFile(i).delete();
            }
            if (settings[0] != null) {
                Sound.musicOn = !settings[0].contains("music=false");
                Sound.sfxOn = !settings[0].contains("sfx=false");
                vibrateOn = !settings[0].contains("vibrate=false");
                persistSettings();
            }
            profile = null;
            screen = S_SLOTS;
            invalidate();
        }

        void toast(String m) {
            toastMsg = m;
            toastUntil = System.currentTimeMillis() + 3500;
            invalidate();
        }

        void buzz(int ms) {
            if (!vibrateOn) return;
            try {
                Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(ms);
            } catch (Exception ignored) {}
        }

        void persistSettings() {
            act.getSharedPreferences("ninjadesa", Context.MODE_PRIVATE).edit()
                    .putBoolean("music", Sound.musicOn)
                    .putBoolean("sfx", Sound.sfxOn)
                    .putBoolean("vibrate", vibrateOn).apply();
        }

        // ---------- Pembaruan dalam aplikasi ----------
        Updater.Callback updateCallback(final boolean auto) {
            return new Updater.Callback() {
                public void onStatus(String msg) {
                    updateStatus = msg;
                    invalidate();
                }
                public void onProgress(long done, long total) {
                    int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
                    updateStatus = "Mengunduh pembaruan… " + UpdaterCore.formatBytes(done)
                            + " dari " + UpdaterCore.formatBytes(total) + " (" + pct + "%)";
                    invalidate();
                }
                public void onManifest(UpdateManifest m) {
                    updateBusy = false;
                    if (m.versionCode <= UpdaterCore.CURRENT_VERSION_CODE) {
                        updateManifest = null;
                        updateStatus = "Sudah versi terbaru (" + UpdaterCore.CURRENT_VERSION_NAME + ").";
                    } else {
                        updateManifest = m;
                        UpdateManifest.Patch p = m.patchFor(UpdaterCore.CURRENT_VERSION_CODE);
                        String size = p != null
                                ? "Patch delta hanya " + UpdaterCore.formatBytes(p.downloadBytes)
                                : m.full != null
                                        ? "Unduhan utuh " + UpdaterCore.formatBytes(m.full.downloadBytes)
                                        : "Ukuran unduhan belum diketahui";
                        updateStatus = "Ada versi " + m.versionName + ". " + size
                                + " (APK utuh " + UpdaterCore.formatBytes(m.apkSize) + "). "
                                + m.notes;
                        if (auto) toast("Pembaruan " + m.versionName + " tersedia di Pengaturan.");
                    }
                    invalidate();
                }
                public void onReadyToInstall(File apk, UpdateManifest m) {
                    updateBusy = false;
                    downloadedUpdateApk = apk;
                    updateStatus = "Pembaruan " + m.versionName
                            + " terunduh & terverifikasi. Tekan Pasang Pembaruan.";
                    toast("Pembaruan siap dipasang.");
                    invalidate();
                }
                public void onError(String msg) {
                    updateBusy = false;
                    updateStatus = "Pembaruan gagal: " + msg;
                    if (!auto) toast("Pembaruan gagal: " + msg);
                    invalidate();
                }
            };
        }

        void checkUpdate(boolean auto) {
            if (updateBusy) return;
            updateBusy = true;
            if (!auto) updateStatus = "Memeriksa pembaruan…";
            Updater.checkForUpdate(act, handler, updateCallback(auto));
            invalidate();
        }

        void downloadUpdate() {
            if (updateBusy || updateManifest == null) return;
            updateBusy = true;
            downloadedUpdateApk = null;
            Updater.downloadUpdate(act, handler, updateManifest, updateCallback(false));
            invalidate();
        }

        void installUpdate() {
            if (downloadedUpdateApk == null || !downloadedUpdateApk.isFile()) {
                toast("Unduh pembaruan dulu.");
                return;
            }
            saveCurrent();
            try {
                boolean opened = Updater.install(act, downloadedUpdateApk);
                updateStatus = opened
                        ? "Ikuti pemasang Android, lalu ketuk Instal. Save tetap aman."
                        : "Izinkan \u201cinstal aplikasi tidak dikenal\u201d untuk Ninja Desa, "
                                + "kembali, lalu tekan Pasang Pembaruan lagi.";
            } catch (Exception e) {
                updateStatus = "Tidak bisa membuka pemasang: " + e.getMessage();
            }
            invalidate();
        }

        void askToken() {
            // Opsi tersembunyi saja; repo publik tidak butuh token.
            EditText et = new EditText(act);
            et.setSingleLine(true);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            et.setHint("Tempel token GitHub (opsional)");
            new AlertDialog.Builder(act)
                    .setTitle("Token GitHub (opsional)")
                    .setMessage("Repo pembaruan bersifat publik, jadi token TIDAK wajib. "
                            + "Isi hanya bila repo dijadikan privat. Token disimpan "
                            + "terenkripsi di HP ini dan jangan dibagikan ke siapa pun.")
                    .setView(et)
                    .setPositiveButton("Simpan", (d, w) -> {
                        String token = et.getText().toString().trim();
                        if (token.isEmpty()) return;
                        try {
                            Updater.saveToken(act, token);
                            updateStatus = "Token opsional tersimpan terenkripsi.";
                        } catch (Exception e) {
                            updateStatus = "Token gagal disimpan.";
                        }
                        invalidate();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        }

        void shutdown() {
            saveCurrent();
            closeSession();
            handler.removeCallbacksAndMessages(null);
        }

        boolean handleBack() {
            switch (screen) {
                case S_CREATE: screen = S_SLOTS; break;
                case S_PANEL: screen = S_VILLAGE; break;
                case S_VILLAGE: saveCurrent(); screen = S_SLOTS; profile = null; break;
                case S_PVP: closeSession(); screen = S_VILLAGE; break;
                case S_BATTLE:
                    if (battleMode == 3) { closeSession(); }
                    endBattleToVillage(false);
                    break;
                default: return false;
            }
            invalidate();
            return true;
        }

        // ---------- Sentuhan ----------
        float scale = 1f, offX = 0, offY = 0;

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = (e.getX() - offX) / scale;
            float y = (e.getY() - offY) / scale;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                dragStartY = y; dragScrollStart = panelScroll; dragged = false;
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                if (screen == S_PANEL && dragStartY >= 0 && Math.abs(y - dragStartY) > 14) {
                    dragged = true;
                    panelScroll = Math.max(0, (int) (dragScrollStart - (y - dragStartY)));
                    invalidate();
                }
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                if (!dragged) {
                    for (int i = buttons.size() - 1; i >= 0; i--) {
                        Btn b = buttons.get(i);
                        if (b.r.contains(x, y)) {
                            Sound.sfx(0);
                            onButton(b.id);
                            invalidate();
                            return true;
                        }
                    }
                }
                dragStartY = -1;
                return true;
            }
            return true;
        }

        void onButton(String id) {
            try {
                handleButton(id);
            } catch (Exception e) {
                toast("Terjadi kesalahan kecil, game tetap berjalan.");
            }
        }

        void openPanel(String name) {
            panel = name; panelScroll = 0; panelArg = -1;
            screen = S_PANEL;
        }

        void handleButton(String id) {
            if (id.startsWith("slot:")) { selSlot = Integer.parseInt(id.substring(5)); return; }
            if (id.equals("create")) { screen = S_CREATE; return; }
            if (id.equals("play")) {
                if (slots[selSlot] == null) { screen = S_CREATE; return; }
                profile = slots[selSlot];
                profile.clampVitals();
                screen = S_VILLAGE;
                toast("Selamat datang kembali, " + profile.name + "!");
                return;
            }
            if (id.equals("deleteSlot")) { confirmDeleteSlot(); return; }
            if (id.equals("backSlots")) { saveCurrent(); screen = S_SLOTS; return; }
            if (id.equals("editName")) { askText("Nama ninja", newName, s -> newName = Profile.sanitizeName(s)); return; }
            if (id.startsWith("gender:")) { newGender = Integer.parseInt(id.substring(7)); return; }
            if (id.startsWith("element:")) { newElement = Integer.parseInt(id.substring(8)); return; }
            if (id.startsWith("hair:")) { newHair = (int) Long.parseLong(id.substring(5), 16); return; }
            if (id.startsWith("outfit:")) { newOutfit = (int) Long.parseLong(id.substring(7), 16); return; }
            if (id.startsWith("headband:")) { newHeadband = (int) Long.parseLong(id.substring(9), 16); return; }
            if (id.equals("confirmCreate")) {
                Profile p = Profile.newCharacter(newName, newGender, newHair, newOutfit, newHeadband, newElement);
                slots[selSlot] = p;
                profile = p;
                saveSlot(selSlot);
                screen = S_VILLAGE;
                toast("Karakter " + p.name + " dibuat. Selamat berlatih!");
                Sound.sfx(4);
                return;
            }
            if (id.startsWith("building:")) { openPanel(id.substring(9)); return; }
            if (id.equals("toVillage")) { screen = S_VILLAGE; return; }
            if (id.equals("scrollUp")) { panelScroll = Math.max(0, panelScroll - 320); return; }
            if (id.equals("scrollDown")) { panelScroll += 320; return; }
            if (id.startsWith("mission:")) {
                int mid = Integer.parseInt(id.substring(8));
                startMission(GameData.MISSIONS.get(mid));
                return;
            }
            if (id.startsWith("skillDetail:")) {
                panel = "jurus"; panelArg = Integer.parseInt(id.substring(12)); panelScroll = 0;
                return;
            }
            if (id.equals("learnSkill")) {
                GameData.Skill s = GameData.skill(panelArg);
                if (profile.learnOrUpgrade(panelArg)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(s.name + " sekarang level " + profile.skillLevel(panelArg) + ".");
                } else {
                    toast(profile.level < s.unlockLevel ? "Butuh level " + s.unlockLevel + "." :
                            profile.skillLevel(panelArg) >= 5 ? "Sudah level maksimum." : "Emas tidak cukup.");
                }
                return;
            }
            if (id.equals("previewSkill")) { startTraining(panelArg); return; }
            if (id.startsWith("buy:")) {
                int itemId = Integer.parseInt(id.substring(4));
                GameData.Item buyIt = GameData.item(itemId);
                if (buyIt != null && !buyIt.consumable() && profile.itemCount(itemId) > 0) {
                    toast("Perlengkapan itu sudah kamu miliki.");
                } else if (profile.buyItem(itemId)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(GameData.item(itemId).name + " dibeli.");
                } else toast("Emas/token tidak cukup.");
                return;
            }
            if (id.startsWith("equip:")) {
                int itemId = Integer.parseInt(id.substring(6));
                if (profile.equipItem(itemId)) { saveCurrent(); toast(GameData.item(itemId).name + " dipakai."); }
                return;
            }
            if (id.startsWith("useItem:")) {
                int itemId = Integer.parseInt(id.substring(8));
                GameData.Item it = GameData.item(itemId);
                if (it != null && profile.itemCount(itemId) > 0) {
                    profile.addItem(itemId, -1);
                    profile.clampVitals();
                    profile.hp = Math.min(profile.maxHp(), profile.hp + it.heal);
                    profile.cp = Math.min(profile.maxCp(), profile.cp + it.chakra);
                    saveCurrent(); Sound.sfx(3);
                    toast(it.name + " dipakai.");
                }
                return;
            }
            if (id.equals("healFree")) {
                profile.hp = profile.maxHp(); profile.cp = profile.maxCp();
                saveCurrent(); Sound.sfx(3);
                toast("HP dan chakra pulih penuh. Gratis!");
                return;
            }
            if (id.equals("forge:weapon") || id.equals("forge:armor")) {
                boolean weapon = id.endsWith("weapon");
                int cur = weapon ? profile.forgeWeapon : profile.forgeArmor;
                int cost = 200 + cur * 180;
                if (cur >= 10) toast("Sudah tingkat maksimum.");
                else if (profile.gold < cost) toast("Emas tidak cukup (" + cost + ").");
                else {
                    profile.gold -= cost;
                    if (weapon) profile.forgeWeapon++; else profile.forgeArmor++;
                    saveCurrent(); Sound.sfx(6);
                    toast((weapon ? "Senjata" : "Pelindung") + " ditingkatkan ke +" + (cur + 1) + ".");
                }
                return;
            }
            if (id.equals("arenaAi")) { startArena(); return; }
            if (id.equals("training")) { startTraining(-1); return; }
            if (id.startsWith("petSet:")) {
                int petId = Integer.parseInt(id.substring(7));
                if ((profile.petsOwned & (1 << petId)) != 0) {
                    profile.petId = petId;
                    profile.clampVitals();
                    saveCurrent();
                    toast(GameData.PETS[petId].name + " menjadi pendamping.");
                }
                return;
            }
            if (id.startsWith("area:")) {
                openPanel("misi");
                panelScroll = Integer.parseInt(id.substring(5)) * 5 * 86;
                return;
            }
            if (id.equals("toggleMusic")) {
                Sound.musicOn = !Sound.musicOn; persistSettings();
                if (Sound.musicOn) Sound.startMusic(); else Sound.stopMusic();
                return;
            }
            if (id.equals("toggleSfx")) { Sound.sfxOn = !Sound.sfxOn; persistSettings(); return; }
            if (id.equals("toggleVibrate")) { vibrateOn = !vibrateOn; persistSettings(); buzz(40); return; }
            if (id.equals("checkUpdate")) { checkUpdate(false); return; }
            if (id.equals("downloadUpdate")) { downloadUpdate(); return; }
            if (id.equals("installUpdate")) { installUpdate(); return; }
            if (id.equals("tokenSet")) { askToken(); return; }
            if (id.equals("tokenDelete")) {
                Updater.deleteToken(act);
                updateStatus = "Token opsional dihapus. Pembaruan tetap jalan tanpa token.";
                return;
            }
            if (id.startsWith("cheat:")) {
                int cheatId = Integer.parseInt(id.substring(6));
                String hasil = DevCheat.apply(profile, cheatId);
                saveCurrent(); Sound.sfx(6); buzz(30);
                toast(hasil);
                return;
            }
            if (id.equals("exportSave")) { act.exportBackup(); return; }
            if (id.equals("importSave")) { act.importBackup(); return; }
            if (id.startsWith("clanJoin:")) {
                int cid = Integer.parseInt(id.substring(9));
                Clan.Info ci = Clan.info(cid);
                if (ci == null) return;
                if (profile.clanId < 0) {
                    if (Clan.join(profile, cid)) {
                        saveCurrent(); Sound.sfx(4);
                        toast("Selamat bergabung dengan " + ci.name + "!");
                    }
                } else if (profile.clanId != cid) {
                    new AlertDialog.Builder(act)
                            .setTitle("Pindah ke " + ci.name + "?")
                            .setMessage("Kontribusi dan tugas di klan lama akan hangus. "
                                    + "Kamu mulai dari nol di klan baru.")
                            .setPositiveButton("Pindah", (d, w) -> {
                                if (Clan.join(profile, cid)) {
                                    saveCurrent(); Sound.sfx(4);
                                    toast("Kamu kini anggota " + ci.name + ".");
                                }
                                invalidate();
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                }
                return;
            }
            if (id.equals("clanLeave")) {
                Clan.Info ci = Clan.info(profile.clanId);
                new AlertDialog.Builder(act)
                        .setTitle("Keluar dari " + (ci == null ? "klan" : ci.name) + "?")
                        .setMessage("Kontribusi dan tugas klan akan hangus.")
                        .setPositiveButton("Keluar", (d, w) -> {
                            Clan.leave(profile);
                            saveCurrent();
                            toast("Kamu keluar dari klan.");
                            invalidate();
                        })
                        .setNegativeButton("Batal", null)
                        .show();
                return;
            }
            if (id.startsWith("clanClaim:")) {
                int tid = Integer.parseInt(id.substring(10));
                Clan.Task t = Clan.task(tid);
                if (t != null && Clan.claim(profile, tid)) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Hadiah tugas diterima: +" + t.points + " poin kontribusi"
                            + (t.gold > 0 ? ", +" + t.gold + " emas" : "")
                            + (t.token > 0 ? ", +" + t.token + " token" : "") + ".");
                } else toast("Tugas belum bisa diklaim.");
                return;
            }
            if (id.equals("clanDonate")) {
                if (Clan.donate(profile, 100)) {
                    saveCurrent(); Sound.sfx(6);
                    toast("Terima kasih! 100 emas masuk kas klan (+5 kontribusi).");
                } else toast("Emas tidak cukup untuk sumbangan 100.");
                return;
            }
            if (id.equals("chatToggle")) {
                chatOpen = !chatOpen;
                if (chatOpen) chatUnread = 0;
                return;
            }
            if (id.equals("chatClose")) { chatOpen = false; return; }
            if (id.startsWith("chatQuick:")) {
                int qi = Integer.parseInt(id.substring(10));
                if (qi >= 0 && qi < Lan.QUICK_CHAT.length) sendChatUi(Lan.QUICK_CHAT[qi]);
                return;
            }
            if (id.equals("chatWrite")) {
                askText("Pesan untuk lawan (maks 120 huruf)", "", txt -> sendChatUi(txt));
                return;
            }
            if (id.equals("pvpOpen")) { openPvpLobby(); return; }
            if (id.equals("pvpHost")) { startHost(); return; }
            if (id.equals("pvpSearch")) { searchRooms(); return; }
            if (id.equals("pvpManual")) { askManualJoin(); return; }
            if (id.startsWith("joinRoom:")) {
                int idx = Integer.parseInt(id.substring(9));
                if (idx >= 0 && idx < rooms.size()) {
                    Lan.Room r = rooms.get(idx);
                    askText("Kode ruangan " + r.hostName, "", code -> joinRoom(r.ip, r.port, code.trim()));
                }
                return;
            }
            if (id.equals("pvpReady")) {
                if (session != null) session.setReady();
                return;
            }
            if (id.equals("pvpCancel")) { closeSession(); screen = S_VILLAGE; return; }
            // Pertarungan
            if (id.startsWith("selSkill:")) {
                selActionType = Battle.ACT_SKILL;
                selActionArg = Integer.parseInt(id.substring(9));
                return;
            }
            if (id.startsWith("selAction:")) {
                selActionType = Integer.parseInt(id.substring(10));
                selActionArg = -1;
                return;
            }
            if (id.startsWith("selItem:")) {
                selActionType = Battle.ACT_ITEM;
                selActionArg = Integer.parseInt(id.substring(8));
                return;
            }
            if (id.equals("doAction")) { doBattleAction(); return; }
            if (id.equals("capture")) { tryCapture(); return; }
            if (id.equals("battleLeave")) {
                if (battleMode == 3) closeSession();
                endBattleToVillage(true);
                return;
            }
            if (id.equals("rematch")) {
                if (session != null) {
                    session.requestRematch();
                    battleNote = "Menunggu lawan menyetujui tanding ulang…";
                }
                return;
            }
        }

        void sendChatUi(String text) {
            if (session == null) { toast("Belum tersambung ke lawan."); return; }
            String err = session.sendChat(text);
            if (err != null) toast(err);
            invalidate();
        }

        interface TextCb { void onText(String s); }

        void askText(String title, String initial, TextCb cb) {
            EditText et = new EditText(act);
            et.setText(initial);
            et.setSingleLine(true);
            et.setInputType(InputType.TYPE_CLASS_TEXT);
            new AlertDialog.Builder(act)
                    .setTitle(title)
                    .setView(et)
                    .setPositiveButton("OK", (d, w) -> { cb.onText(et.getText().toString()); invalidate(); })
                    .setNegativeButton("Batal", null)
                    .show();
        }

        void confirmDeleteSlot() {
            if (slots[selSlot] == null && !slotCorrupt[selSlot]) return;
            new AlertDialog.Builder(act)
                    .setTitle("Hapus karakter slot " + (selSlot + 1) + "?")
                    .setMessage("Progres karakter ini akan hilang permanen.")
                    .setPositiveButton("Hapus", (d, w) -> {
                        slots[selSlot] = null;
                        slotCorrupt[selSlot] = false;
                        slotFile(selSlot).delete();
                        new File(act.getFilesDir(), "save" + selSlot + ".bak").delete();
                        if (profile != null) profile = null;
                        invalidate();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        }

        // ---------- Pertarungan PvE ----------
        void startMission(GameData.Mission m) {
            if (!profile.missionUnlocked(m.id)) { toast("Selesaikan misi sebelumnya dulu."); return; }
            curMission = m;
            battleMode = 0;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me, Battle.enemyForMission(m), rng.nextLong(), true);
            battle.lastLog = m.name + " — kalahkan " + m.enemy + "!";
            beginBattleUi();
        }

        void startArena() {
            curMission = null;
            battleMode = 1;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            Battle.Fighter foe = Battle.arenaOpponent(profile.level, profile.arenaPoints, rng);
            battle = new Battle(me, foe, rng.nextLong(), true);
            battle.lastLog = "Arena: " + profile.name + " melawan " + foe.name + "!";
            beginBattleUi();
        }

        void startTraining(int skillId) {
            curMission = null;
            battleMode = 2;
            Battle.Fighter me = Battle.fromProfile(profile, true);
            Battle.Fighter dummy = new Battle.Fighter();
            dummy.name = "Target Latihan";
            dummy.level = profile.level; dummy.element = (profile.element + 1) % 5; dummy.npc = true;
            dummy.gender = 0; dummy.hairColor = 0xFF795548;
            dummy.outfitColor = 0xFF8D6E63; dummy.headbandColor = 0xFF5D4037;
            dummy.maxHp = 9999; dummy.maxCp = 999; dummy.hp = dummy.maxHp; dummy.cp = dummy.maxCp;
            dummy.atk = 1; dummy.def = 0; dummy.dodge = 0;
            dummy.skillLevels.put(20, 1);
            if (skillId >= 0 && me.skillLevel(skillId) <= 0) me.skillLevels.put(skillId, 1);
            battle = new Battle(me, dummy, rng.nextLong(), true);
            battle.lastLog = "Latihan bebas. Coba jurusmu pada target!";
            beginBattleUi();
            if (skillId >= 0) {
                selActionType = Battle.ACT_SKILL;
                selActionArg = skillId;
            }
        }

        void beginBattleUi() {
            resultDone = false;
            capturedPet = false;
            resultText = "";
            battleNote = "";
            selActionType = Battle.ACT_ATTACK;
            selActionArg = -1;
            screen = S_BATTLE;
            invalidate();
        }

        boolean myTurn() {
            if (battle == null || battle.finished()) return false;
            return battleMode == 3 ? battle.turn == myPvpIndex : battle.turn == 0;
        }

        void doBattleAction() {
            if (battle == null || battle.finished() || !myTurn()) return;
            Battle.Action a = new Battle.Action(selActionType, selActionArg);
            if (battleMode == 3) {
                if (session == null) return;
                String err = session.submitAction(a);
                if (err != null) battleNote = err;
                else battleNote = "Aksi terkirim…";
                invalidate();
                return;
            }
            String err = battle.apply(0, a);
            if (err != null) { battleNote = err; invalidate(); return; }
            battleNote = "";
            playAnim(0);
            syncProfileFromBattle();
            if (battle.finished()) { finishBattle(); return; }
            handler.postDelayed(this::aiTurn, 950);
            invalidate();
        }

        void aiTurn() {
            if (screen != S_BATTLE || battle == null || battle.finished() || battle.turn != 1) return;
            if (battleMode == 2) {
                // Target latihan hanya mengisi chakra, tidak menyerang balik keras.
                battle.apply(1, new Battle.Action(Battle.ACT_CHARGE, -1));
                battle.lastLog = "Target latihan tetap berdiri. Lanjutkan jurusmu!";
            } else {
                Battle.Action a = battle.chooseAiAction(1);
                String err = battle.apply(1, a);
                if (err != null) battle.apply(1, new Battle.Action(Battle.ACT_ATTACK, -1));
            }
            playAnim(1);
            syncProfileFromBattle();
            if (battle.finished()) finishBattle();
            invalidate();
        }

        void playAnim(int actor) {
            animActor = actor;
            animKind = battle != null ? battle.lastEventKind : -2;
            animStart = System.currentTimeMillis();
            Sound.sfx(animKind == -3 ? 3 : animKind >= 0 ? 2 : 1);
            if (battle != null && battle.lastDamage > 0) buzz(35);
        }

        void tryCapture() {
            if (battleMode != 0 || curMission == null || curMission.petId < 0) return;
            if (battle == null || battle.finished() || !myTurn()) return;
            if ((profile.petsOwned & (1 << curMission.petId)) != 0) {
                battleNote = "Hewan ini sudah kamu miliki.";
                return;
            }
            Battle.Fighter foe = battle.f[1];
            double hpFrac = (double) foe.hp / foe.maxHp;
            if (hpFrac > 0.35) {
                battleNote = "Lemahkan dulu sampai HP lawan di bawah 35%.";
                invalidate();
                return;
            }
            int chance = (int) (85 - hpFrac * 100);
            if (rng.nextInt(100) < chance) {
                capturedPet = true;
                battle.winner = 0;
                battle.lastLog = GameData.PETS[curMission.petId].name + " berhasil ditangkap!";
                Sound.sfx(4);
                finishBattle();
            } else {
                battleNote = "Hewan itu lolos! Coba lagi.";
                battle.apply(0, new Battle.Action(Battle.ACT_DODGE, -1));
                syncProfileFromBattle();
                handler.postDelayed(this::aiTurn, 950);
            }
            invalidate();
        }

        void syncProfileFromBattle() {
            if (profile == null || battle == null || battleMode == 2 || battleMode == 3) return;
            Battle.Fighter me = battle.f[0];
            profile.hp = Math.max(0, me.hp);
            profile.cp = me.cp;
            for (int id = 0; id < 4; id++) {
                int inBattle = me.itemCount(id);
                int inProfile = profile.itemCount(id);
                if (inBattle < inProfile) profile.addItem(id, inBattle - inProfile);
            }
            saveCurrent();
        }

        void finishBattle() {
            if (resultDone || battle == null) return;
            resultDone = true;
            StringBuilder r = new StringBuilder();
            if (battleMode == 0 && curMission != null) {
                if (battle.winner == 0) {
                    boolean first = !profile.missionDone(curMission.id);
                    profile.missionsDone |= (1L << curMission.id);
                    int xp = curMission.xpReward() * (first ? 1 : 1) / (first ? 1 : 2);
                    int gold = curMission.goldReward() / (first ? 1 : 2);
                    int clanBonus = gold * Clan.missionGoldBonusPercent(profile) / 100;
                    gold += clanBonus;
                    Clan.record(profile, Clan.TASK_MISSION, 1);
                    if (capturedPet) Clan.record(profile, Clan.TASK_PET, 1);
                    int token = first ? curMission.tokenReward() : 0;
                    int ups = profile.addXp(xp);
                    profile.gold += gold;
                    profile.token += token;
                    if (rng.nextInt(100) < 35) {
                        int drop = rng.nextInt(3);
                        profile.addItem(drop, 1);
                        r.append("Dapat ").append(GameData.item(drop).name).append(". ");
                    }
                    if (capturedPet && curMission.petId >= 0) {
                        profile.petsOwned |= (1 << curMission.petId);
                        if (profile.petId < 0) profile.petId = curMission.petId;
                        r.append(GameData.PETS[curMission.petId].name).append(" kini pendampingmu! ");
                    }
                    int petUps = profile.addPetXp(30 + curMission.level * 4);
                    if (petUps > 0 && profile.petId >= 0)
                        r.append(GameData.PETS[profile.petId].name).append(" naik level hewan! ");
                    if (clanBonus > 0) r.append("Bonus klan +").append(clanBonus).append(" emas. ");
                    r.append("Menang! XP +").append(xp).append(", emas +").append(gold);
                    if (token > 0) r.append(", token +").append(token);
                    if (ups > 0) r.append(". Naik level ke ").append(profile.level).append("!");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu kabur. Progres tidak hilang.");
                } else {
                    r.append("Kalah. Kembali ke desa dan sembuh gratis di Markas.");
                    profile.hp = Math.max(1, profile.maxHp() / 4);
                    Sound.sfx(5);
                }
            } else if (battleMode == 1) {
                if (battle.winner == 0) {
                    Clan.record(profile, Clan.TASK_ARENA, 1);
                    int pts = 25 + rng.nextInt(16);
                    profile.arenaPoints += pts;
                    profile.gold += 120;
                    profile.token += 3;
                    profile.addPetXp(40);
                    int ups = profile.addXp(60 + profile.level * 8);
                    r.append("Menang arena! Poin +").append(pts).append(", emas +120, token +3.");
                    if (ups > 0) r.append(" Naik level ke ").append(profile.level).append("!");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu meninggalkan arena.");
                } else {
                    profile.arenaPoints = Math.max(0, profile.arenaPoints - 10);
                    profile.hp = Math.max(1, profile.maxHp() / 4);
                    r.append("Kalah di arena. Poin -10.");
                    Sound.sfx(5);
                }
            } else if (battleMode == 3) {
                Battle.Fighter mine = battle.f[myPvpIndex];
                for (int id = 0; id < 4; id++) {
                    int diff = profile.itemCount(id) - mine.itemCount(id);
                    if (diff > 0) profile.addItem(id, -diff);
                }
                if (battle.winner == myPvpIndex) {
                    profile.pvpWins++;
                    profile.gold += 100;
                    r.append("Menang duel WiFi! Emas +100.");
                    Sound.sfx(4);
                } else {
                    profile.pvpLosses++;
                    r.append("Kalah duel WiFi. Latih lagi jurusmu!");
                    Sound.sfx(5);
                }
                profile.hp = profile.maxHp();
                profile.cp = profile.maxCp();
            } else {
                r.append("Latihan selesai.");
            }
            resultText = r.toString();
            profile.clampVitals();
            saveCurrent();
            invalidate();
        }

        void endBattleToVillage(boolean keepResult) {
            battle = null;
            curMission = null;
            screen = S_VILLAGE;
            invalidate();
        }

        // ---------- PvP WiFi ----------
        void acquireMulticast() {
            try {
                WifiManager wm = (WifiManager) act.getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);
                if (wm != null && (multicastLock == null || !multicastLock.isHeld())) {
                    multicastLock = wm.createMulticastLock("ninjadesa-lan");
                    multicastLock.setReferenceCounted(false);
                    multicastLock.acquire();
                }
            } catch (Exception ignored) {}
        }

        void releaseMulticast() {
            try {
                if (multicastLock != null && multicastLock.isHeld()) multicastLock.release();
            } catch (Exception ignored) {}
        }

        void openPvpLobby() {
            closeSession();
            chatLog.clear(); chatOpen = false; chatUnread = 0;
            pvpStatus = "Buat ruangan, atau cari ruangan teman di WiFi yang sama.\n" +
                    "Bisa juga satu HP menyalakan hotspot, HP lain bergabung ke hotspot itu (tanpa internet).";
            foeName = "";
            hostReady = guestReady = false;
            rooms = new ArrayList<>();
            screen = S_PVP;
        }

        Lan.Callback pvpCallback() {
            return new Lan.Callback() {
                @Override public void onStatus(String msg) {
                    handler.post(() -> { pvpStatus = msg; battleNote = msg; invalidate(); });
                }
                @Override public void onLobby(String guest, boolean hr, boolean gr) {
                    handler.post(() -> {
                        foeName = guest; hostReady = hr; guestReady = gr;
                        invalidate();
                    });
                }
                @Override public void onBattleStart(int myIndex, Battle.Fighter me, Battle.Fighter foe) {
                    handler.post(() -> {
                        myPvpIndex = myIndex;
                        battleMode = 3;
                        Battle.Fighter a = myIndex == 0 ? me : foe;
                        Battle.Fighter b = myIndex == 0 ? foe : me;
                        battle = new Battle(a, b, 1L, false);
                        battle.lastLog = "Duel WiFi dimulai!";
                        beginBattleUi();
                        battleMode = 3;
                    });
                }
                @Override public void onState(Lan.State st) {
                    handler.post(() -> {
                        if (battle == null) return;
                        Lan.applyStateTo(battle.f, st);
                        battle.turn = st.turn;
                        battle.winner = st.winner;
                        battle.round = st.round;
                        battle.lastLog = st.log;
                        battle.lastEventKind = st.eventKind;
                        battle.lastDamage = st.damage;
                        battle.lastActor = st.actor;
                        pvpDeadlineUi = System.currentTimeMillis() + st.remainMs;
                        if (st.actor >= 0) playAnim(st.actor);
                        battleNote = "";
                        if (st.winner != -1) finishBattle();
                        invalidate();
                    });
                }
                @Override public void onError(String msg) {
                    handler.post(() -> { pvpStatus = msg; battleNote = msg; toast(msg); invalidate(); });
                }
                @Override public void onDisconnected(String msg, boolean iWin) {
                    handler.post(() -> {
                        pvpStatus = msg;
                        if (battle != null && !battle.finished() && screen == S_BATTLE) {
                            battle.winner = iWin ? myPvpIndex : 1 - myPvpIndex;
                            battle.lastLog = msg;
                            finishBattle();
                        }
                        toast(msg);
                        invalidate();
                    });
                }
                @Override public void onChat(String sender, String text) {
                    handler.post(() -> {
                        chatLog.add(sender + ": " + text);
                        while (chatLog.size() > 30) chatLog.remove(0);
                        if (!chatOpen) chatUnread++;
                        Sound.sfx(0);
                        invalidate();
                    });
                }
                @Override public void onRematchRequest() {
                    handler.post(() -> {
                        rematchAsked = true;
                        battleNote = "Lawan meminta tanding ulang. Tekan Tanding Ulang untuk setuju.";
                        invalidate();
                    });
                }
            };
        }

        void startHost() {
            closeSession();
            acquireMulticast();
            iAmHost = true;
            myPvpIndex = 0;
            pvpCode = String.format("%04d", 1000 + rng.nextInt(9000));
            hostReady = guestReady = false;
            foeName = "";
            pvpStatus = "Membuat ruangan…";
            session = Lan.Session.host(pvpCallback(), profile, pvpCode, Lan.TCP_PORT);
            invalidate();
        }

        void searchRooms() {
            if (searching) return;
            searching = true;
            acquireMulticast();
            pvpStatus = "Mencari ruangan di jaringan ini…";
            invalidate();
            new Thread(() -> {
                List<Lan.Room> found = Lan.discover(Lan.UDP_PORT, 2800, null);
                handler.post(() -> {
                    searching = false;
                    rooms = found;
                    pvpStatus = found.isEmpty()
                            ? "Tidak ada ruangan ditemukan. Pastikan WiFi sama, atau pakai IP manual."
                            : "Ketuk ruangan teman, lalu masukkan kode yang tampil di HP-nya.";
                    invalidate();
                });
            }, "nd-search").start();
        }

        void askManualJoin() {
            askText("Alamat IP HP pembuat ruangan (contoh 192.168.1.5)", "", ip ->
                    askText("Kode ruangan", "", code -> joinRoom(ip.trim(), Lan.TCP_PORT, code.trim())));
        }

        void joinRoom(String ip, int port, String code) {
            if (ip == null || ip.isEmpty() || code == null || code.isEmpty()) {
                toast("IP dan kode harus diisi.");
                return;
            }
            closeSession();
            acquireMulticast();
            iAmHost = false;
            myPvpIndex = 1;
            hostReady = guestReady = false;
            pvpStatus = "Menghubungi " + ip + "…";
            session = Lan.Session.guest(pvpCallback(), profile, ip, port, code);
            invalidate();
        }

        void closeSession() {
            if (session != null) {
                session.close();
                session = null;
            }
            releaseMulticast();
        }

        // ---------- Gambar ----------
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            buttons.clear();
            scale = Math.min(getWidth() / DW, getHeight() / DH);
            offX = (getWidth() - DW * scale) / 2f;
            offY = (getHeight() - DH * scale) / 2f;
            c.drawColor(0xFF1B120B);
            c.save();
            c.translate(offX, offY);
            c.scale(scale, scale);
            c.clipRect(0, 0, DW, DH);
            switch (screen) {
                case S_SLOTS: drawSlots(c); break;
                case S_CREATE: drawCreate(c); break;
                case S_VILLAGE: drawVillage(c); break;
                case S_PANEL: drawPanel(c); break;
                case S_BATTLE: drawBattle(c); break;
                case S_PVP: drawPvp(c); break;
            }
            if (System.currentTimeMillis() < toastUntil && !toastMsg.isEmpty()) {
                float w = Math.min(900, 60 + textWidth(toastMsg, 26));
                roundRect(c, (DW - w) / 2, DH - 86, w, 58, 0xE62B1A0E);
                strokeRound(c, (DW - w) / 2, DH - 86, w, 58, 0xFFFFD54F, 3);
                textCenter(c, toastMsg, DW / 2, DH - 48, 26, 0xFFFFF8E1, true);
            }
            c.restore();
        }

        float textWidth(String s, float size) {
            paint.setTextSize(size);
            paint.setFakeBoldText(false);
            return paint.measureText(s);
        }

        void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextSize(size);
            paint.setFakeBoldText(bold);
            paint.setTextAlign(Paint.Align.LEFT);
            c.drawText(s == null ? "" : s, x, y, paint);
        }

        void textCenter(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextSize(size);
            paint.setFakeBoldText(bold);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(s == null ? "" : s, x, y, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        void roundRect(Canvas c, float x, float y, float w, float h, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawRoundRect(new RectF(x, y, x + w, y + h), 18, 18, paint);
        }

        void strokeRound(Canvas c, float x, float y, float w, float h, int color, float width) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setColor(color);
            c.drawRoundRect(new RectF(x, y, x + w, y + h), 18, 18, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        void circle(Canvas c, float x, float y, float r, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawCircle(x, y, r, paint);
        }

        void line(Canvas c, float x1, float y1, float x2, float y2, int color, float w) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(color);
            c.drawLine(x1, y1, x2, y2, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        void button(Canvas c, float x, float y, float w, float h, String label, String id, int bg) {
            roundRect(c, x + 3, y + 5, w, h, 0x66000000);
            roundRect(c, x, y, w, h, bg);
            roundRect(c, x + 3, y + 3, w - 6, h * 0.46f, Art.shade(bg, 0.28f));
            strokeRound(c, x, y, w, h, 0xFF4E2A12, 3);
            strokeRound(c, x + 5, y + 5, w - 10, h - 10, 0x66FFFFFF, 2);
            circle(c, x + 14, y + 14, 4, 0xCCFFD54F);
            circle(c, x + w - 14, y + 14, 4, 0xCCFFD54F);
            float size = h > 64 ? 30 : 25;
            while (textWidth(label, size) > w - 18 && size > 16) size -= 2;
            textCenter(c, label, x + w / 2 + 2, y + h / 2 + size * 0.36f + 2, size, 0x66000000, true);
            textCenter(c, label, x + w / 2, y + h / 2 + size * 0.36f, size, 0xFFFFFFFF, true);
            buttons.add(new Btn(x, y, w, h, id));
        }

        void oval(Canvas c, float cx, float cy, float rx, float ry, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawOval(new RectF(cx - rx, cy - ry, cx + rx, cy + ry), paint);
        }

        void poly(Canvas c, int color, float... pts) {
            Path path = new Path();
            path.moveTo(pts[0], pts[1]);
            for (int i = 2; i + 1 < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawPath(path, paint);
        }

        void strokeCircle(Canvas c, float x, float y, float r, int color, float w) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w);
            paint.setColor(color);
            c.drawCircle(x, y, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        /** Panel perkamen orisinal: gradasi kertas, bingkai ganda, sudut gulungan. */
        void parchment(Canvas c, float x, float y, float w, float h) {
            roundRect(c, x + 6, y + 8, w, h, 0x66000000);
            for (int i = 0; i < 8; i++) {
                int col = blend(0xFFFFF6DC, 0xFFF3DFB2, i / 7f);
                paint.setColor(col);
                float sy = y + h * i / 8f;
                c.drawRect(x + 8, sy, x + w - 8, sy + h / 8f + 1, paint);
            }
            roundRect(c, x, y, w, h, 0x14FFF3D6);
            strokeRound(c, x, y, w, h, 0xFF6D3B12, 5);
            strokeRound(c, x + 10, y + 10, w - 20, h - 20, 0xFFC89B5A, 2);
            // Gulungan kayu di kiri/kanan + hiasan sudut
            roundRect(c, x - 8, y + 14, 18, h - 28, 0xFF8D5A2B);
            roundRect(c, x + w - 10, y + 14, 18, h - 28, 0xFF8D5A2B);
            circle(c, x + 1, y + 12, 11, 0xFF6D3B12);
            circle(c, x + 1, y + h - 12, 11, 0xFF6D3B12);
            circle(c, x + w - 1, y + 12, 11, 0xFF6D3B12);
            circle(c, x + w - 1, y + h - 12, 11, 0xFF6D3B12);
            circle(c, x + 26, y + 26, 5, 0xFFC62828);
            circle(c, x + w - 26, y + 26, 5, 0xFFC62828);
            circle(c, x + 26, y + h - 26, 5, 0xFFC62828);
            circle(c, x + w - 26, y + h - 26, 5, 0xFFC62828);
        }

        void wrapText(Canvas c, String s, float x, float y, float maxW, float size, int color, int maxLines) {
            if (s == null) return;
            String[] words = s.split(" ");
            StringBuilder lineB = new StringBuilder();
            int lines = 0;
            for (String w : words) {
                String trial = lineB.length() == 0 ? w : lineB + " " + w;
                if (textWidth(trial, size) > maxW && lineB.length() > 0) {
                    text(c, lineB.toString(), x, y + lines * (size + 6), size, color, false);
                    lines++;
                    if (lines >= maxLines) return;
                    lineB = new StringBuilder(w);
                } else {
                    lineB = new StringBuilder(trial);
                }
            }
            if (lineB.length() > 0 && lines < maxLines)
                text(c, lineB.toString(), x, y + lines * (size + 6), size, color, false);
        }

        void drawSkyFestival(Canvas c, boolean arena) {
            // Latar orisinal berlapis: langit senja, matahari, awan, gunung
            // bersalju, rumah jauh, pagoda, pohon, tanah bertekstur, lentera.
            for (int i = 0; i < 16; i++) {
                int col = blend(0xFF241447, arena ? 0xFFFF7E47 : 0xFFFF9E57, i / 15f);
                paint.setColor(col);
                c.drawRect(0, i * 27, DW, (i + 1) * 27 + 1, paint);
            }
            long t = System.currentTimeMillis();
            // Bintang awal malam + matahari rendah
            for (int i = 0; i < 36; i++) {
                float sx = (i * 173) % 1280, sy = 18 + (i * 47) % 130;
                circle(c, sx, sy, (i % 3 == 0) ? 2.6f : 1.6f, 0x99FFF8E1);
            }
            circle(c, 1085, 118, 86, 0x33FFD54F);
            circle(c, 1085, 118, 58, 0xFFFFD54F);
            circle(c, 1085, 118, 46, 0xFFFFECB3);
            drawCloud(c, 220 + (t / 90) % 60, 84, 1f);
            drawCloud(c, 620 - (t / 120) % 50, 58, 0.75f);
            drawCloud(c, 900 + (t / 140) % 40, 150, 0.6f);
            // Kembang api festival
            for (int i = 0; i < 5; i++) {
                float fx = 180 + i * 240, fy = 80 + (i % 2) * 55;
                float r = 26 + ((t / 28 + i * 37) % 46);
                int col = new int[]{0xFFFFD54F, 0xFFFF8A65, 0xFF81D4FA, 0xFFA5D6A7, 0xFFF48FB1}[i];
                for (int k = 0; k < 10; k++) {
                    double a = k * Math.PI / 5;
                    circle(c, fx + (float) Math.cos(a) * r, fy + (float) Math.sin(a) * r, 4, col);
                    line(c, fx, fy, fx + (float) Math.cos(a) * r * 0.72f,
                            fy + (float) Math.sin(a) * r * 0.72f, (col & 0x00FFFFFF) | 0x55000000, 2);
                }
                circle(c, fx, fy, 5, 0xFFFFF8E1);
            }
            // Gunung jauh + salju, lalu bukit dekat
            poly(c, 0xFF46538A, -40, 432, 230, 238, 500, 432);
            poly(c, 0xFFF3E9FF, 196, 266, 230, 238, 266, 268, 246, 258, 230, 274, 214, 256);
            poly(c, 0xFF3E4A7A, 720, 432, 1030, 212, 1330, 432);
            poly(c, 0xFFF3E9FF, 992, 244, 1030, 212, 1070, 246, 1048, 236, 1030, 254, 1012, 234);
            poly(c, 0xFF5A6B4F, 300, 432, 560, 318, 830, 432);
            // Rumah-rumah jauh bersiluet dengan jendela menyala
            for (int i = 0; i < 7; i++) {
                float hx = 330 + i * 96, hy = 404 - (i % 2) * 16;
                paint.setColor(0xFF4A3550);
                c.drawRect(hx, hy, hx + 58, hy + 30, paint);
                poly(c, 0xFF33253F, hx - 8, hy + 2, hx + 29, hy - 24, hx + 66, hy + 2);
                paint.setColor(0xFFFFD54F);
                c.drawRect(hx + 12, hy + 10, hx + 22, hy + 20, paint);
                c.drawRect(hx + 36, hy + 10, hx + 46, hy + 20, paint);
            }
            // Pagoda kiri berdetail
            for (int i = 0; i < 4; i++) {
                float w = 156 - i * 27, x = 64 + i * 13.5f, y = 402 - i * 62;
                roundRect(c, x + 20, y - 44, w - 40, 46, i % 2 == 0 ? 0xFFF6E7C8 : 0xFFEFDCB4);
                roundRect(c, x + w / 2 - 13, y - 36, 26, 30, 0xFFFFC95E);
                line(c, x + w / 2, y - 36, x + w / 2, y - 6, 0xFF8D5A2B, 3);
                poly(c, 0xFF8E2424, x - 12, y - 40, x + w / 2, y - 82, x + w + 12, y - 40,
                        x + w - 6, y - 30, x + 6, y - 30);
                poly(c, 0xFFB23A3A, x + 8, y - 44, x + w / 2, y - 78, x + w - 8, y - 44);
            }
            circle(c, 142, 128, 9, 0xFFFFD54F);
            line(c, 142, 150, 142, 136, 0xFFFFD54F, 5);
            drawTree(c, 1196, 448, 1.15f, 0xFF2E6B34);
            drawTree(c, 1128, 462, 0.8f, 0xFF3E7D3A);
            // Tanah / panggung arena
            paint.setColor(arena ? 0xFF7A4A21 : 0xFF55702F);
            c.drawRect(0, 430, DW, DH - 430, paint);
            paint.setColor(arena ? 0xFF96602C : 0xFF6E8C40);
            c.drawRect(0, 430, DW, 26, paint);
            if (arena) {
                for (int i = 0; i < 10; i++)
                    line(c, i * 160, 456, i * 160 - 90, DH, 0xFF6B3E17, 5);
                for (int i = 0; i < 5; i++)
                    line(c, 0, 500 + i * 52, DW, 500 + i * 52, 0x336B3E17, 4);
                oval(c, 640, 596, 430, 76, 0xFF8A5527);
                strokeCircle(c, 640, 596, 430, 0xFFC89B5A, 4);
                oval(c, 640, 596, 300, 50, 0xFF96602C);
                drawCoinPile(c, 120, 640);
                drawCoinPile(c, 1160, 640);
                // Tirai festival + tali lentera
                for (int i = 0; i < 16; i++) {
                    paint.setColor(i % 2 == 0 ? 0xFFC62828 : 0xFFFFF3E0);
                    c.drawRect(i * 80, 150, 80, 54, paint);
                    poly(c, i % 2 == 0 ? 0xFF9E1B1B : 0xFFE8DCC4,
                            i * 80, 204, i * 80 + 80, 204, i * 80 + 40, 226);
                }
                drawLanternString(c, 238);
            } else {
                // Rumput, bunga, dan batu pijakan
                for (int i = 0; i < 46; i++) {
                    float gx = (i * 113) % 1260 + 10, gy = 468 + (i * 61) % 230;
                    line(c, gx, gy, gx - 5, gy - 14, 0xFF7FA653, 3);
                    line(c, gx + 6, gy, gx + 11, gy - 12, 0xFF8FB45E, 3);
                    if (i % 5 == 0) circle(c, gx + 16, gy - 8, 5,
                            new int[]{0xFFF48FB1, 0xFFFFD54F, 0xFFFFFFFF}[i % 3]);
                }
                drawLanternString(c, 205);
            }
        }

        void drawCloud(Canvas c, float x, float y, float s) {
            oval(c, x, y, 72 * s, 24 * s, 0x66FFF3E0);
            oval(c, x - 42 * s, y + 8 * s, 46 * s, 18 * s, 0x55FFF3E0);
            oval(c, x + 46 * s, y + 8 * s, 50 * s, 19 * s, 0x55FFF3E0);
            oval(c, x + 4 * s, y - 14 * s, 44 * s, 22 * s, 0x77FFF8E1);
        }

        void drawLanternString(Canvas c, float y) {
            for (int i = 0; i < 8; i++) {
                float x1 = 10 + i * 160, x2 = x1 + 160;
                line(c, x1, y - 46, (x1 + x2) / 2, y - 26, 0xFF3E2723, 3);
                line(c, (x1 + x2) / 2, y - 26, x2, y - 46, 0xFF3E2723, 3);
                drawLantern(c, 90 + i * 160, y);
            }
        }

        void drawTree(Canvas c, float x, float y, float s, int leaf) {
            line(c, x, y, x - 6 * s, y - 92 * s, 0xFF5D4037, 17 * s);
            line(c, x - 4 * s, y - 58 * s, x - 44 * s, y - 104 * s, 0xFF5D4037, 10 * s);
            line(c, x - 4 * s, y - 70 * s, x + 40 * s, y - 118 * s, 0xFF5D4037, 10 * s);
            circle(c, x - 46 * s, y - 118 * s, 42 * s, Art.shade(leaf, -0.12f));
            circle(c, x + 44 * s, y - 128 * s, 46 * s, leaf);
            circle(c, x, y - 158 * s, 56 * s, Art.shade(leaf, 0.10f));
            circle(c, x - 20 * s, y - 176 * s, 30 * s, Art.shade(leaf, 0.22f));
            for (int i = 0; i < 7; i++)
                circle(c, x + ((i * 37) % 90 - 45) * s, y - (112 + (i * 23) % 70) * s, 6 * s, 0xFFF48FB1);
        }

        void drawBush(Canvas c, float x, float y, float s) {
            oval(c, x, y, 42 * s, 20 * s, 0xFF3E7D3A);
            oval(c, x - 26 * s, y + 4 * s, 28 * s, 16 * s, 0xFF356B32);
            oval(c, x + 27 * s, y + 4 * s, 29 * s, 16 * s, 0xFF4C8A44);
            circle(c, x - 14 * s, y - 8 * s, 5 * s, 0xFFFFD54F);
            circle(c, x + 16 * s, y - 4 * s, 5 * s, 0xFFF48FB1);
        }

        int blend(int a, int b, float f) {
            return Art.blend(a, b, f);
        }

        void drawLantern(Canvas c, float x, float y) {
            circle(c, x, y, 30, 0x33FFB74D);
            line(c, x, y - 42, x, y - 20, 0xFF3E2723, 3);
            oval(c, x, y, 18, 22, 0xFFFF7043);
            oval(c, x, y, 11, 15, 0xFFFFD54F);
            oval(c, x - 4, y - 5, 5, 8, 0xFFFFF3C4);
            line(c, x - 18, y - 8, x + 18, y - 8, 0xFFD84315, 3);
            line(c, x - 18, y + 9, x + 18, y + 9, 0xFFD84315, 3);
            roundRect(c, x - 8, y - 25, 16, 7, 0xFF6D3B12);
            line(c, x, y + 22, x, y + 38, 0xFFC62828, 4);
            circle(c, x, y + 41, 4, 0xFFFFD54F);
        }

        void drawCoinPile(Canvas c, float x, float y) {
            oval(c, x, y + 10, 62, 14, 0x44000000);
            for (int i = 0; i < 16; i++) {
                float cx = x + ((i * 37) % 96) - 48;
                float cy = y - (i / 5) * 13 - (i % 3) * 4;
                oval(c, cx, cy, 21, 9, 0xFFF9A825);
                oval(c, cx, cy - 2, 18, 7, 0xFFFFC107);
                oval(c, cx, cy - 3, 10, 4, 0xFFFFECB3);
            }
            circle(c, x + 6, y - 46, 13, 0xFFFFC107);
            textCenter(c, "G", x + 6, y - 40, 16, 0xFF8D6E00, true);
        }

        /** Karakter chibi orisinal. facing: 1 kanan, -1 kiri. */
        void drawChibi(Canvas c, float x, float y, float s, int gender, int hair, int outfit,
                       int headband, int facing, boolean hurt, long t) {
            drawChibi(c, x, y, s, gender, hair, outfit, headband, facing, hurt, t, -1, 0);
        }

        /**
         * Karakter chibi orisinal v1.2.0: syal & trim sesuai elemen, rompi
         * berlapis, ikat pinggang berknot, kantong gulungan, balutan kaki,
         * sandal, pelindung lengan, kunai bercincin, rambut ber-highlight,
         * kuncir+ pita (perempuan), wajah berekspresi. pose: 0 diam,
         * 1 menyerang (condong + lengan terangkat), 2 kena (mundur).
         */
        void drawChibi(Canvas c, float x, float y, float s, int gender, int hair, int outfit,
                       int headband, int facing, boolean hurt, long t, int element, int pose) {
            float bob = (float) Math.sin(t / 280.0 + x) * 3f * s;
            y += bob;
            int trim = Art.outfitTrim(element);
            int outfitDark = Art.shade(outfit, -0.30f);
            int outfitLight = Art.shade(outfit, 0.22f);
            float lean = pose == 1 ? 10f * s * facing : pose == 2 ? -8f * s * facing : 0f;
            float sway = (float) Math.sin(t / 240.0 + x) * 4f * s;
            // Bayangan lembut berlapis
            oval(c, x, y + 76 * s, 52 * s, 11 * s, 0x33000000);
            oval(c, x, y + 75 * s, 40 * s, 8 * s, 0x44000000);
            // Syal elemen berkibar di belakang
            poly(c, Art.shade(trim, -0.18f),
                    x - 8 * s * facing, y - 30 * s,
                    x - (58 * s + sway) * facing, y - 8 * s + sway,
                    x - 66 * s * facing, y + 16 * s + sway,
                    x - 18 * s * facing, y + 6 * s);
            poly(c, trim,
                    x - 6 * s * facing, y - 34 * s,
                    x - (48 * s + sway) * facing, y - 18 * s + sway * 0.6f,
                    x - 52 * s * facing, y + 2 * s + sway * 0.6f,
                    x - 14 * s * facing, y - 2 * s);
            // Kaki: celana, balutan, sandal
            float step = pose == 1 ? 16f * s : 0f;
            line(c, x - 13 * s, y + 36 * s, x - 22 * s, y + 68 * s, 0xFF37474F, 16 * s);
            line(c, x + 14 * s, y + 36 * s, x + (26 * s + step) * facing, y + 68 * s, 0xFF37474F, 16 * s);
            line(c, x - 20 * s, y + 58 * s, x - 24 * s, y + 68 * s, 0xFFECEFF1, 13 * s);
            line(c, x + (23 * s + step) * facing, y + 58 * s, x + (26 * s + step) * facing, y + 68 * s,
                    0xFFECEFF1, 13 * s);
            oval(c, x - 24 * s, y + 73 * s, 15 * s, 6 * s, 0xFF6D4C41);
            oval(c, x + (29 * s + step) * facing, y + 73 * s, 15 * s, 6 * s, 0xFF6D4C41);
            // Badan: jubah luar, rompi dalam, kerah V
            poly(c, outfitDark,
                    x - 37 * s + lean * 0.4f, y + 48 * s, x - 29 * s + lean, y - 24 * s,
                    x + 29 * s + lean, y - 24 * s, x + 37 * s + lean * 0.4f, y + 48 * s);
            poly(c, outfit,
                    x - 33 * s + lean * 0.4f, y + 44 * s, x - 26 * s + lean, y - 22 * s,
                    x + 26 * s + lean, y - 22 * s, x + 33 * s + lean * 0.4f, y + 44 * s);
            poly(c, outfitLight,
                    x - 26 * s + lean, y - 22 * s, x + lean, y + 8 * s,
                    x + 26 * s + lean, y - 22 * s, x + 14 * s + lean, y - 22 * s,
                    x + lean, y - 2 * s, x - 14 * s + lean, y - 22 * s);
            poly(c, 0xFFFFF3D6,
                    x - 13 * s + lean, y - 22 * s, x + lean, y + 4 * s, x + 13 * s + lean, y - 22 * s);
            // Lambang elemen kecil di dada
            drawGlyph(c, x + lean, y + 2 * s, 9 * s, element, trim);
            // Ikat pinggang + knot + kantong gulungan
            line(c, x - 31 * s, y + 20 * s, x + 31 * s, y + 20 * s, 0xFF4E342E, 11 * s);
            line(c, x - 31 * s, y + 17 * s, x + 31 * s, y + 17 * s, trim, 4 * s);
            circle(c, x + lean, y + 20 * s, 7 * s, 0xFFFFD54F);
            roundRect(c, x - 34 * s, y + 24 * s, 20 * s, 24 * s, 0xFF8D5A2B);
            roundRect(c, x - 34 * s, y + 24 * s, 20 * s, 8 * s, 0xFF6D3B12);
            oval(c, x + 26 * s, y + 30 * s, 8 * s, 13 * s, 0xFFFFF3D6);
            line(c, x + 26 * s, y + 20 * s, x + 26 * s, y + 40 * s, 0xFFC62828, 4 * s);
            // Lengan belakang + pelindung
            line(c, x - 24 * s * facing + lean, y - 12 * s, x - 46 * s * facing, y + 18 * s, outfitDark, 16 * s);
            line(c, x - 40 * s * facing, y + 8 * s, x - 46 * s * facing, y + 18 * s, 0xFF90A4AE, 13 * s);
            circle(c, x - 48 * s * facing, y + 21 * s, 9 * s, 0xFFFFCC99);
            // Lengan depan (terangkat saat menyerang) + kunai bercincin
            float hx = x + (pose == 1 ? 66 : 54) * s * facing + lean;
            float hy = y + (pose == 1 ? -26 : 13) * s;
            line(c, x + 24 * s * facing + lean, y - 12 * s, hx, hy, outfit, 16 * s);
            line(c, x + (pose == 1 ? 52 : 42) * s * facing + lean, y + (pose == 1 ? -20 : 4) * s,
                    hx, hy, 0xFFB0BEC5, 13 * s);
            circle(c, hx, hy, 9.5f * s, 0xFFFFCC99);
            float kx = hx + 34 * s * facing, ky = hy - (pose == 1 ? 16 : 10) * s;
            poly(c, 0xFFECEFF1, hx + 4 * s * facing, hy - 6 * s, kx, ky, hx + 6 * s * facing, hy + 10 * s);
            poly(c, 0xFFB0BEC5, hx + 4 * s * facing, hy + 2 * s, kx, ky, hx + 6 * s * facing, hy + 10 * s);
            line(c, hx - 2 * s * facing, hy + 2 * s, hx + 8 * s * facing, hy - 2 * s, 0xFF5D4037, 6 * s);
            strokeCircle(c, hx - 8 * s * facing, hy + 8 * s, 7 * s, 0xFF78909C, 3.5f * s);
            if (pose == 1) { // garis gerak serangan
                line(c, hx - 30 * s * facing, hy - 22 * s, hx + 6 * s * facing, hy - 30 * s, 0xAAFFFFFF, 4 * s);
                line(c, hx - 36 * s * facing, hy + 16 * s, hx + 2 * s * facing, hy + 10 * s, 0x88FFD54F, 4 * s);
            }
            float cx = x + lean;
            // Kuncir perempuan di belakang kepala
            if (gender == 1) {
                oval(c, cx - 50 * s * facing, y - 62 * s + sway * 0.5f, 17 * s, 38 * s, hair);
                oval(c, cx - 54 * s * facing, y - 52 * s + sway * 0.5f, 9 * s, 26 * s, Art.shade(hair, 0.25f));
            }
            // Kepala + telinga + garis tepi lembut
            circle(c, cx - 45 * s, y - 56 * s, 10 * s, 0xFFFFCC99);
            circle(c, cx + 45 * s, y - 56 * s, 10 * s, 0xFFFFCC99);
            circle(c, cx, y - 62 * s, 47 * s, 0xFFFFCC99);
            oval(c, cx, y - 30 * s, 34 * s, 16 * s, 0xFFFFD9B0);
            // Rambut
            paint.setColor(hair);
            if (gender == 1) {
                c.drawOval(new RectF(cx - 53 * s, y - 114 * s, cx + 53 * s, y - 28 * s), paint);
                circle(c, cx, y - 56 * s, 43 * s, 0xFFFFCC99);
                c.drawOval(new RectF(cx - 47 * s, y - 112 * s, cx + 47 * s, y - 66 * s), paint);
                // Poni bergelombang + highlight
                for (int i = -2; i <= 2; i++)
                    oval(c, cx + i * 18 * s, y - 78 * s, 13 * s, 12 * s, hair);
                oval(c, cx - 18 * s, y - 98 * s, 20 * s, 9 * s, Art.shade(hair, 0.35f));
                circle(c, cx + 42 * s * facing, y - 98 * s, 14 * s, hair);
                // Pita elemen
                poly(c, trim, cx + 42 * s * facing, y - 104 * s, cx + 64 * s * facing, y - 118 * s,
                        cx + 62 * s * facing, y - 94 * s);
                poly(c, Art.shade(trim, -0.2f), cx + 42 * s * facing, y - 104 * s,
                        cx + 58 * s * facing, y - 86 * s, cx + 38 * s * facing, y - 88 * s);
                circle(c, cx + 42 * s * facing, y - 104 * s, 6 * s, 0xFFFFD54F);
            } else {
                float[] spikeH = {118, 136, 128, 140, 116};
                for (int i = -2; i <= 2; i++) {
                    poly(c, hair,
                            cx + (i * 17 - 14) * s, y - 90 * s,
                            cx + (i * 19 + (i == 0 ? 4 : 0)) * s, y - spikeH[i + 2] * s,
                            cx + (i * 17 + 16) * s, y - 88 * s);
                    poly(c, Art.shade(hair, 0.30f),
                            cx + (i * 17 - 6) * s, y - 94 * s,
                            cx + i * 19 * s, y - (spikeH[i + 2] - 12) * s,
                            cx + (i * 17 + 6) * s, y - 92 * s);
                }
                c.drawOval(new RectF(cx - 47 * s, y - 110 * s, cx + 47 * s, y - 70 * s), paint);
                oval(c, cx - 16 * s, y - 100 * s, 19 * s, 8 * s, Art.shade(hair, 0.35f));
            }
            // Ikat kepala: kain, plat logam, lambang elemen, ekor berkibar
            line(c, cx - 44 * s, y - 74 * s, cx - (68 * s + sway) * facing, y - 34 * s + sway, headband, 9 * s);
            line(c, cx - 42 * s, y - 68 * s, cx - (60 * s + sway) * facing, y - 26 * s + sway,
                    Art.shade(headband, -0.25f), 7 * s);
            paint.setColor(headband);
            c.drawRoundRect(new RectF(cx - 48 * s, y - 90 * s, cx + 48 * s, y - 66 * s), 9 * s, 9 * s, paint);
            line(c, cx - 46 * s, y - 87 * s, cx + 46 * s, y - 87 * s, Art.shade(headband, 0.35f), 4 * s);
            roundRect(c, cx - 17 * s, y - 88 * s, 34 * s, 20 * s, 0xFFCFD8DC);
            strokeRound(c, cx - 17 * s, y - 88 * s, 34 * s, 20 * s, 0xFF78909C, 2.5f * s);
            drawGlyph(c, cx, y - 78 * s, 7.5f * s, element, Art.dark(element));
            circle(c, cx - 13 * s, y - 78 * s, 2.2f * s, 0xFF78909C);
            circle(c, cx + 13 * s, y - 78 * s, 2.2f * s, 0xFF78909C);
            // Wajah
            float ex = 7 * s * facing;
            if (hurt) {
                textCenter(c, "><", cx + ex, y - 42 * s, 30 * s, 0xFF263238, true);
                oval(c, cx + ex, y - 28 * s, 7 * s, 5 * s, 0xFF8D5524);
                // Bintang pusing
                for (int i = 0; i < 3; i++) {
                    double a = t / 160.0 + i * 2.1;
                    textCenter(c, "✦", cx + (float) Math.cos(a) * 34 * s,
                            y - 112 * s + (float) Math.sin(a) * 10 * s, 20 * s, 0xFFFFD54F, true);
                }
            } else {
                // Alis, mata besar ber-highlight, hidung, mulut
                line(c, cx - 23 * s + ex, y - 60 * s, cx - 8 * s + ex, y - 62 * s, 0xFF4E342E, 4 * s);
                line(c, cx + 8 * s + ex, y - 62 * s, cx + 23 * s + ex, y - 60 * s, 0xFF4E342E, 4 * s);
                oval(c, cx - 16 * s + ex, y - 48 * s, 7 * s, 10 * s, 0xFF263238);
                oval(c, cx + 16 * s + ex, y - 48 * s, 7 * s, 10 * s, 0xFF263238);
                circle(c, cx - 18 * s + ex, y - 52 * s, 2.6f * s, 0xFFFFFFFF);
                circle(c, cx + 14 * s + ex, y - 52 * s, 2.6f * s, 0xFFFFFFFF);
                circle(c, cx - 13 * s + ex, y - 43 * s, 1.6f * s, 0xFFB3E5FC);
                circle(c, cx + 19 * s + ex, y - 43 * s, 1.6f * s, 0xFFB3E5FC);
                line(c, cx + ex, y - 42 * s, cx - 2 * s + ex, y - 36 * s, 0xFFD89A62, 3 * s);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4 * s);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(0xFF8D5524);
                c.drawArc(new RectF(cx - 11 * s + ex, y - 44 * s, cx + 11 * s + ex, y - 24 * s),
                        20, 140, false, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            oval(c, cx - 31 * s, y - 36 * s, 9 * s, 6 * s, 0x66FF8A80);
            oval(c, cx + 31 * s, y - 36 * s, 9 * s, 6 * s, 0x66FF8A80);
        }

        /**
         * Hewan pendamping orisinal per jenis: kucing bergaris+lonceng,
         * burung berparuh+jambul, katak berbintik, rubah berekor besar,
         * kura bercangkang berpola, naga kecil bertanduk+bersayap.
         */
        void drawPet(Canvas c, float x, float y, float s, int petId, long t) {
            if (petId < 0 || petId >= GameData.PETS.length) return;
            GameData.Pet pet = GameData.PETS[petId];
            float bob = (float) Math.sin(t / 220.0) * 5f * s;
            float wag = (float) Math.sin(t / 150.0) * 8f * s;
            y += bob;
            int belly = Art.petBelly(petId);
            int accent = Art.petAccent(petId);
            oval(c, x, y + 42 * s, 36 * s, 8 * s, 0x44000000);
            switch (pet.kind) {
                case 0: { // Kucing Bara
                    line(c, x - 26 * s, y + 16 * s, x - 52 * s, y - 14 * s + wag, pet.color, 11 * s);
                    circle(c, x - 52 * s, y - 14 * s + wag, 8 * s, belly);
                    oval(c, x, y + 14 * s, 32 * s, 24 * s, pet.color);
                    oval(c, x + 6 * s, y + 20 * s, 20 * s, 16 * s, belly);
                    for (int i = 0; i < 3; i++)
                        line(c, x - 16 * s + i * 14 * s, y - 2 * s, x - 12 * s + i * 14 * s, y + 12 * s,
                                accent, 5 * s);
                    oval(c, x - 16 * s, y + 36 * s, 11 * s, 6 * s, belly);
                    oval(c, x + 20 * s, y + 36 * s, 11 * s, 6 * s, belly);
                    circle(c, x + 26 * s, y - 16 * s, 23 * s, pet.color);
                    poly(c, pet.color, x + 8 * s, y - 30 * s, x + 13 * s, y - 54 * s, x + 24 * s, y - 34 * s);
                    poly(c, pet.color, x + 30 * s, y - 36 * s, x + 42 * s, y - 54 * s, x + 46 * s, y - 30 * s);
                    poly(c, 0xFFF8BBD0, x + 13 * s, y - 34 * s, x + 15 * s, y - 46 * s, x + 21 * s, y - 35 * s);
                    poly(c, 0xFFF8BBD0, x + 35 * s, y - 36 * s, x + 41 * s, y - 46 * s, x + 43 * s, y - 33 * s);
                    oval(c, x + 30 * s, y - 6 * s, 13 * s, 9 * s, belly);
                    circle(c, x + 20 * s, y - 20 * s, 4 * s, 0xFF263238);
                    circle(c, x + 36 * s, y - 20 * s, 4 * s, 0xFF263238);
                    poly(c, 0xFFE57373, x + 26 * s, y - 12 * s, x + 33 * s, y - 12 * s, x + 29.5f * s, y - 7 * s);
                    line(c, x + 38 * s, y - 9 * s, x + 54 * s, y - 13 * s, 0xFF8D6E63, 2.5f * s);
                    line(c, x + 38 * s, y - 5 * s, x + 54 * s, y - 3 * s, 0xFF8D6E63, 2.5f * s);
                    circle(c, x + 24 * s, y + 4 * s, 6 * s, 0xFFFFD54F); // lonceng
                    break;
                }
                case 1: { // Burung Sungai
                    float flap = (float) Math.sin(t / 110.0) * 16 * s;
                    poly(c, accent, x - 24 * s, y + 18 * s, x - 56 * s, y + 34 * s, x - 20 * s, y + 32 * s);
                    oval(c, x, y + 12 * s, 30 * s, 25 * s, pet.color);
                    oval(c, x + 8 * s, y + 18 * s, 19 * s, 17 * s, belly);
                    poly(c, Art.shade(pet.color, -0.18f),
                            x - 8 * s, y - 2 * s, x - 50 * s, y - 36 * s - flap, x - 14 * s, y + 20 * s);
                    poly(c, Art.shade(pet.color, 0.18f),
                            x - 6 * s, y + 2 * s, x - 38 * s, y - 24 * s - flap, x - 10 * s, y + 16 * s);
                    circle(c, x + 24 * s, y - 16 * s, 21 * s, pet.color);
                    oval(c, x + 28 * s, y - 8 * s, 13 * s, 10 * s, belly);
                    for (int i = 0; i < 3; i++)
                        line(c, x + 16 * s + i * 7 * s, y - 34 * s,
                                x + 10 * s + i * 9 * s, y - 52 * s, accent, 6 * s);
                    poly(c, 0xFFFFA726, x + 40 * s, y - 20 * s, x + 60 * s, y - 13 * s, x + 40 * s, y - 6 * s);
                    circle(c, x + 28 * s, y - 20 * s, 4.5f * s, 0xFF263238);
                    circle(c, x + 29.5f * s, y - 21.5f * s, 1.6f * s, 0xFFFFFFFF);
                    oval(c, x + 16 * s, y - 12 * s, 6 * s, 4 * s, 0x66FF8A80);
                    line(c, x - 4 * s, y + 36 * s, x - 6 * s, y + 44 * s, 0xFFFFA726, 4 * s);
                    line(c, x + 12 * s, y + 36 * s, x + 12 * s, y + 44 * s, 0xFFFFA726, 4 * s);
                    break;
                }
                case 2: { // Katak Daun
                    oval(c, x - 30 * s, y + 30 * s, 17 * s, 10 * s, Art.shade(pet.color, -0.15f));
                    oval(c, x + 32 * s, y + 30 * s, 17 * s, 10 * s, Art.shade(pet.color, -0.15f));
                    oval(c, x, y + 10 * s, 38 * s, 28 * s, pet.color);
                    oval(c, x + 4 * s, y + 18 * s, 24 * s, 18 * s, belly);
                    circle(c, x - 18 * s, y - 16 * s, 13 * s, pet.color);
                    circle(c, x + 20 * s, y - 16 * s, 13 * s, pet.color);
                    circle(c, x - 18 * s, y - 17 * s, 8 * s, 0xFFFFFFFF);
                    circle(c, x + 20 * s, y - 17 * s, 8 * s, 0xFFFFFFFF);
                    circle(c, x - 16 * s, y - 17 * s, 4.5f * s, 0xFF263238);
                    circle(c, x + 22 * s, y - 17 * s, 4.5f * s, 0xFF263238);
                    for (int i = 0; i < 5; i++)
                        circle(c, x + ((i * 29) % 52 - 26) * s, y + ((i * 17) % 22 - 4) * s, 5 * s, accent);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(4 * s);
                    paint.setColor(0xFF33691E);
                    c.drawArc(new RectF(x - 4 * s, y - 8 * s, x + 30 * s, y + 12 * s), 15, 130, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    oval(c, x - 28 * s, y + 4 * s, 8 * s, 5 * s, 0x66FF8A80);
                    // Daun di kepala
                    poly(c, 0xFF43A047, x + 2 * s, y - 26 * s, x + 30 * s, y - 44 * s, x + 34 * s, y - 20 * s);
                    line(c, x + 4 * s, y - 27 * s, x + 30 * s, y - 40 * s, 0xFF2E7D32, 3 * s);
                    break;
                }
                case 3: { // Rubah Senja
                    oval(c, x - 44 * s, y + 2 * s + wag * 0.4f, 24 * s, 17 * s, pet.color);
                    oval(c, x - 58 * s, y - 4 * s + wag * 0.4f, 13 * s, 11 * s, belly);
                    oval(c, x, y + 14 * s, 32 * s, 23 * s, pet.color);
                    oval(c, x + 10 * s, y + 18 * s, 19 * s, 16 * s, belly);
                    oval(c, x - 16 * s, y + 36 * s, 11 * s, 6 * s, accent);
                    oval(c, x + 20 * s, y + 36 * s, 11 * s, 6 * s, accent);
                    circle(c, x + 26 * s, y - 14 * s, 23 * s, pet.color);
                    poly(c, pet.color, x + 7 * s, y - 28 * s, x + 10 * s, y - 58 * s, x + 24 * s, y - 33 * s);
                    poly(c, pet.color, x + 30 * s, y - 34 * s, x + 44 * s, y - 58 * s, x + 47 * s, y - 28 * s);
                    poly(c, accent, x + 12 * s, y - 34 * s, x + 13 * s, y - 50 * s, x + 20 * s, y - 35 * s);
                    poly(c, accent, x + 35 * s, y - 36 * s, x + 42 * s, y - 50 * s, x + 43 * s, y - 33 * s);
                    poly(c, belly, x + 24 * s, y - 8 * s, x + 56 * s, y - 2 * s, x + 26 * s, y + 8 * s);
                    circle(c, x + 52 * s, y - 2 * s, 5 * s, 0xFF263238);
                    oval(c, x + 26 * s, y - 18 * s, 5 * s, 7 * s, 0xFF263238);
                    circle(c, x + 27.5f * s, y - 20 * s, 1.8f * s, 0xFFFFFFFF);
                    circle(c, x + 16 * s, y + 6 * s, 6 * s, 0xFFFF7043); // api kecil di dada
                    circle(c, x + 16 * s, y + 8 * s, 3.5f * s, 0xFFFFD54F);
                    break;
                }
                case 4: { // Kura Gunung
                    oval(c, x - 24 * s, y + 34 * s, 13 * s, 8 * s, pet.color);
                    oval(c, x + 18 * s, y + 34 * s, 13 * s, 8 * s, pet.color);
                    circle(c, x + 40 * s, y + 8 * s, 16 * s, 0xFFA5C48B);
                    oval(c, x + 46 * s, y + 14 * s, 10 * s, 7 * s, belly);
                    circle(c, x + 44 * s, y + 4 * s, 4 * s, 0xFF263238);
                    oval(c, x + 36 * s, y + 12 * s, 5 * s, 3.5f * s, 0x66FF8A80);
                    oval(c, x - 4 * s, y + 8 * s, 40 * s, 30 * s, 0xFF5D4037);
                    oval(c, x - 4 * s, y + 4 * s, 34 * s, 25 * s, 0xFF795548);
                    oval(c, x - 4 * s, y + 2 * s, 20 * s, 15 * s, 0xFF8D6E63);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        oval(c, x - 4 * s + (float) Math.cos(a) * 27 * s,
                                y + 4 * s + (float) Math.sin(a) * 18 * s, 8 * s, 6 * s, 0xFF6D4C41);
                    }
                    // Lumut + bunga kecil di cangkang
                    oval(c, x - 22 * s, y - 16 * s, 14 * s, 8 * s, 0xFF66BB6A);
                    circle(c, x - 26 * s, y - 22 * s, 5 * s, 0xFFF48FB1);
                    circle(c, x - 14 * s, y - 20 * s, 4 * s, 0xFFFFD54F);
                    poly(c, pet.color, x - 44 * s, y + 16 * s, x - 58 * s, y + 24 * s, x - 42 * s, y + 28 * s);
                    break;
                }
                default: { // Naga Kecil Awan
                    float flap = (float) Math.sin(t / 130.0) * 14 * s;
                    poly(c, Art.shade(pet.color, -0.10f),
                            x - 10 * s, y - 4 * s, x - 56 * s, y - 44 * s - flap,
                            x - 34 * s, y - 8 * s, x - 48 * s, y + 8 * s, x - 14 * s, y + 14 * s);
                    line(c, x - 26 * s, y + 16 * s, x - 54 * s, y + 30 * s + wag, pet.color, 11 * s);
                    poly(c, accent, x - 54 * s, y + 30 * s + wag, x - 70 * s, y + 14 * s + wag,
                            x - 66 * s, y + 38 * s + wag);
                    oval(c, x, y + 12 * s, 30 * s, 25 * s, pet.color);
                    oval(c, x + 8 * s, y + 16 * s, 18 * s, 18 * s, belly);
                    for (int i = 0; i < 3; i++)
                        line(c, x - 4 * s, y + (6 + i * 10) * s, x + 20 * s, y + (6 + i * 10) * s,
                                Art.shade(belly, -0.18f), 3.5f * s);
                    oval(c, x - 14 * s, y + 36 * s, 11 * s, 6 * s, accent);
                    oval(c, x + 20 * s, y + 36 * s, 11 * s, 6 * s, accent);
                    circle(c, x + 26 * s, y - 16 * s, 22 * s, pet.color);
                    oval(c, x + 34 * s, y - 6 * s, 14 * s, 10 * s, belly);
                    circle(c, x + 44 * s, y - 10 * s, 3 * s, accent);
                    // Tanduk + telinga sirip + kumis awan
                    poly(c, 0xFFFFECB3, x + 12 * s, y - 32 * s, x + 6 * s, y - 56 * s, x + 22 * s, y - 36 * s);
                    poly(c, 0xFFFFECB3, x + 32 * s, y - 34 * s, x + 36 * s, y - 58 * s, x + 42 * s, y - 32 * s);
                    poly(c, accent, x + 6 * s, y - 18 * s, x - 12 * s, y - 28 * s, x + 4 * s, y - 4 * s);
                    line(c, x + 42 * s, y - 4 * s, x + 60 * s, y - 10 * s + wag * 0.5f, 0xFFFFFFFF, 3.5f * s);
                    oval(c, x + 24 * s, y - 20 * s, 5.5f * s, 8 * s, 0xFF263238);
                    circle(c, x + 25.5f * s, y - 23 * s, 2 * s, 0xFFFFFFFF);
                    oval(c, x + 14 * s, y - 10 * s, 6 * s, 4 * s, 0x66FF8A80);
                    circle(c, x + 18 * s, y + 2 * s, 6 * s, 0xFF81D4FA); // permata awan
                    break;
                }
            }
        }

        /** Lambang elemen orisinal: api, tetes air, petir, batu, daun, pusaran umum. */
        void drawGlyph(Canvas c, float x, float y, float r, int element, int color) {
            switch (Art.safeElement(element)) {
                case 0: // Api berlapis
                    poly(c, color, x, y - r, x + r * 0.72f, y + r * 0.25f,
                            x + r * 0.38f, y + r * 0.95f, x - r * 0.38f, y + r * 0.95f,
                            x - r * 0.72f, y + r * 0.25f);
                    poly(c, 0xFFFFD54F, x + r * 0.12f, y - r * 0.25f, x + r * 0.42f, y + r * 0.45f,
                            x, y + r * 0.85f, x - r * 0.34f, y + r * 0.4f);
                    break;
                case 1: // Tetes air
                    poly(c, color, x, y - r, x + r * 0.68f, y + r * 0.35f,
                            x, y + r, x - r * 0.68f, y + r * 0.35f);
                    oval(c, x, y + r * 0.42f, r * 0.62f, r * 0.55f, color);
                    oval(c, x - r * 0.24f, y + r * 0.28f, r * 0.18f, r * 0.30f, 0xCCFFFFFF);
                    break;
                case 2: // Petir
                    poly(c, color, x + r * 0.28f, y - r, x - r * 0.55f, y + r * 0.18f,
                            x - r * 0.02f, y + r * 0.18f, x - r * 0.30f, y + r,
                            x + r * 0.62f, y - r * 0.22f, x + r * 0.05f, y - r * 0.22f);
                    break;
                case 3: // Batu gunung
                    poly(c, color, x - r * 0.9f, y + r * 0.85f, x - r * 0.25f, y - r * 0.55f,
                            x + r * 0.18f, y - r, x + r * 0.9f, y + r * 0.85f);
                    poly(c, Art.shade(color, 0.35f), x + r * 0.18f, y - r,
                            x + r * 0.9f, y + r * 0.85f, x + r * 0.18f, y + r * 0.85f);
                    poly(c, 0xFFFFFFFF, x - r * 0.02f, y - r * 0.72f, x + r * 0.18f, y - r,
                            x + r * 0.40f, y - r * 0.66f, x + r * 0.18f, y - r * 0.52f);
                    break;
                case 4: // Daun angin
                    poly(c, color, x - r * 0.75f, y + r * 0.8f, x - r * 0.55f, y - r * 0.35f,
                            x + r * 0.75f, y - r * 0.85f, x + r * 0.55f, y + r * 0.35f,
                            x - r * 0.2f, y + r * 0.75f);
                    line(c, x - r * 0.62f, y + r * 0.72f, x + r * 0.58f, y - r * 0.66f,
                            Art.shade(color, -0.35f), Math.max(2f, r * 0.14f));
                    break;
                default: // Pusaran umum
                    for (int i = 0; i < 3; i++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(Math.max(2.5f, r * 0.20f));
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        paint.setColor(color);
                        float rr = r * (0.95f - i * 0.28f);
                        c.drawArc(new RectF(x - rr, y - rr, x + rr, y + rr), i * 70, 230, false, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    circle(c, x, y, r * 0.18f, color);
            }
        }

        void drawElementIcon(Canvas c, float x, float y, float r, int element) {
            circle(c, x + 2, y + 3, r, 0x55000000);
            circle(c, x, y, r, Art.dark(element));
            circle(c, x, y, r * 0.86f, Art.accent(element));
            oval(c, x - r * 0.30f, y - r * 0.42f, r * 0.42f, r * 0.26f, 0x55FFFFFF);
            strokeCircle(c, x, y, r, 0xFFFFF3D6, Math.max(2f, r * 0.10f));
            drawGlyph(c, x, y, r * 0.58f, element, 0xFFFFFFFF);
        }

        /** Ikon jurus: lencana elemen + lambang khas + titik tingkat + jenis. */
        void drawSkillIcon(Canvas c, float x, float y, float r, GameData.Skill s) {
            if (s == null) { drawElementIcon(c, x, y, r, -1); return; }
            circle(c, x + 2, y + 3, r, 0x55000000);
            circle(c, x, y, r, Art.dark(s.element));
            circle(c, x, y, r * 0.88f, Art.accent(s.element));
            circle(c, x, y, r * 0.70f, Art.light(s.element));
            oval(c, x - r * 0.28f, y - r * 0.44f, r * 0.40f, r * 0.24f, 0x66FFFFFF);
            strokeCircle(c, x, y, r, 0xFFFFD54F, Math.max(2f, r * 0.11f));
            int kind = Art.skillIconKind(s.id);
            if (kind <= 4) {
                drawGlyph(c, x, y, r * 0.52f, s.element, Art.dark(s.element));
            } else {
                drawGeneralSkillGlyph(c, x, y, r * 0.55f, kind);
            }
            // Penanda jenis jurus di pojok kanan bawah
            float bx = x + r * 0.72f, by = y + r * 0.72f;
            circle(c, bx, by, r * 0.34f, 0xFFFFF3D6);
            strokeCircle(c, bx, by, r * 0.34f, 0xFF6D3B12, Math.max(1.5f, r * 0.07f));
            switch (s.type) {
                case GameData.SKILL_HEAL:
                    textCenter(c, "+", bx, by + r * 0.20f, r * 0.52f, 0xFF2E7D32, true);
                    break;
                case GameData.SKILL_SHIELD:
                    poly(c, 0xFF1565C0, bx, by - r * 0.24f, bx + r * 0.20f, by - r * 0.14f,
                            bx + r * 0.16f, by + r * 0.14f, bx, by + r * 0.26f,
                            bx - r * 0.16f, by + r * 0.14f, bx - r * 0.20f, by - r * 0.14f);
                    break;
                case GameData.SKILL_SUMMON:
                    textCenter(c, "★", bx, by + r * 0.20f, r * 0.48f, 0xFFF9A825, true);
                    break;
                case GameData.SKILL_PASSIVE:
                    drawGlyph(c, bx, by, r * 0.24f, 4, 0xFF2E7D32);
                    break;
                case GameData.SKILL_STATUS:
                    circle(c, bx, by, r * 0.16f, 0xFF6A1B9A);
                    circle(c, bx - r * 0.14f, by - r * 0.14f, r * 0.09f, 0xFFAB47BC);
                    break;
                default:
                    poly(c, 0xFFC62828, bx - r * 0.18f, by + r * 0.20f, bx + r * 0.20f, by - r * 0.20f,
                            bx + r * 0.06f, by + r * 0.02f, bx + r * 0.20f, by + r * 0.20f);
            }
            // Titik tingkat emas di bawah lencana
            int tier = Art.skillTier(s.id);
            for (int i = 0; i <= tier; i++)
                circle(c, x + (i - tier / 2f) * r * 0.30f, y + r * 0.92f, r * 0.10f, 0xFFFFD54F);
        }

        /** Lambang jurus umum 20..31 (kind 5..16), semua digambar sendiri. */
        void drawGeneralSkillGlyph(Canvas c, float x, float y, float r, int kind) {
            int ink = 0xFF4527A0;
            switch (kind) {
                case 5: // Kunai
                    poly(c, 0xFF78909C, x - r * 0.2f, y + r * 0.2f, x + r * 0.85f, y - r * 0.85f,
                            x + r * 0.2f, y + r * 0.55f);
                    line(c, x - r * 0.55f, y + r * 0.55f, x - r * 0.1f, y + r * 0.1f, 0xFF5D4037, r * 0.28f);
                    strokeCircle(c, x - r * 0.68f, y + r * 0.68f, r * 0.26f, 0xFF78909C, r * 0.16f);
                    break;
                case 6: // Racun hutan: botol
                    roundRect(c, x - r * 0.45f, y - r * 0.25f, r * 0.9f, r * 1.05f, 0xFF6A1B9A);
                    roundRect(c, x - r * 0.22f, y - r * 0.75f, r * 0.44f, r * 0.55f, 0xFF8D5A2B);
                    circle(c, x - r * 0.15f, y + r * 0.25f, r * 0.16f, 0xFFCE93D8);
                    circle(c, x + r * 0.18f, y + r * 0.5f, r * 0.12f, 0xFFCE93D8);
                    break;
                case 7: // Klon bayangan: dua siluet
                    circle(c, x - r * 0.35f, y - r * 0.35f, r * 0.42f, 0xFF9575CD);
                    circle(c, x + r * 0.35f, y - r * 0.35f, r * 0.42f, ink);
                    oval(c, x - r * 0.35f, y + r * 0.55f, r * 0.42f, r * 0.38f, 0xFF9575CD);
                    oval(c, x + r * 0.35f, y + r * 0.55f, r * 0.42f, r * 0.38f, ink);
                    break;
                case 8: // Napas pemulihan
                    textCenter(c, "+", x, y + r * 0.55f, r * 1.7f, 0xFF2E7D32, true);
                    drawGlyph(c, x + r * 0.55f, y - r * 0.55f, r * 0.42f, 4, 0xFF66BB6A);
                    break;
                case 9: // Pukulan beruntun: kepalan
                    oval(c, x, y + r * 0.15f, r * 0.72f, r * 0.62f, 0xFFFFCC99);
                    for (int i = 0; i < 4; i++)
                        circle(c, x + (i - 1.5f) * r * 0.38f, y - r * 0.42f, r * 0.24f, 0xFFFFCC99);
                    line(c, x - r * 0.85f, y - r * 0.1f, x - r * 0.45f, y - r * 0.1f, ink, r * 0.18f);
                    line(c, x - r * 0.85f, y + r * 0.3f, x - r * 0.45f, y + r * 0.3f, ink, r * 0.18f);
                    break;
                case 10: // Segel peledak: gulungan + ledak
                    roundRect(c, x - r * 0.55f, y - r * 0.75f, r * 1.1f, r * 1.5f, 0xFFFFF3D6);
                    strokeRound(c, x - r * 0.55f, y - r * 0.75f, r * 1.1f, r * 1.5f, 0xFFC62828, r * 0.14f);
                    textCenter(c, "✸", x, y + r * 0.45f, r * 1.25f, 0xFFC62828, true);
                    break;
                case 11: // Langkah ringan: sepatu + angin
                    poly(c, ink, x - r * 0.8f, y + r * 0.45f, x - r * 0.8f, y - r * 0.5f,
                            x - r * 0.1f, y - r * 0.5f, x + r * 0.15f, y + r * 0.1f,
                            x + r * 0.85f, y + r * 0.45f);
                    line(c, x - r * 0.9f, y - r * 0.75f, x - r * 0.2f, y - r * 0.75f, 0xFF66BB6A, r * 0.2f);
                    break;
                case 12: // Tubuh baja: perisai dada
                    poly(c, 0xFF78909C, x, y - r * 0.9f, x + r * 0.75f, y - r * 0.55f,
                            x + r * 0.6f, y + r * 0.45f, x, y + r * 0.95f,
                            x - r * 0.6f, y + r * 0.45f, x - r * 0.75f, y - r * 0.55f);
                    poly(c, 0xFFCFD8DC, x, y - r * 0.9f, x + r * 0.75f, y - r * 0.55f,
                            x + r * 0.6f, y + r * 0.45f, x, y + r * 0.95f);
                    break;
                case 13: // Mode alam: daun + matahari
                    circle(c, x, y - r * 0.25f, r * 0.45f, 0xFFFFD54F);
                    drawGlyph(c, x, y + r * 0.45f, r * 0.62f, 4, 0xFF2E7D32);
                    break;
                case 14: // Aura penjaga: cincin aura
                    strokeCircle(c, x, y, r * 0.82f, 0xFF29B6F6, r * 0.24f);
                    strokeCircle(c, x, y, r * 0.52f, 0xFF81D4FA, r * 0.18f);
                    circle(c, x, y, r * 0.22f, ink);
                    break;
                case 15: // Penghalang gulungan
                    roundRect(c, x - r * 0.8f, y - r * 0.8f, r * 1.6f, r * 1.6f, 0xFFFFF3D6);
                    strokeRound(c, x - r * 0.8f, y - r * 0.8f, r * 1.6f, r * 1.6f, ink, r * 0.14f);
                    line(c, x - r * 0.5f, y - r * 0.35f, x + r * 0.5f, y - r * 0.35f, ink, r * 0.16f);
                    line(c, x - r * 0.5f, y, x + r * 0.5f, y, ink, r * 0.16f);
                    line(c, x - r * 0.5f, y + r * 0.35f, x + r * 0.5f, y + r * 0.35f, ink, r * 0.16f);
                    break;
                default: // Fokus alam: mata + daun
                    oval(c, x, y, r * 0.9f, r * 0.55f, 0xFFFFFFFF);
                    circle(c, x, y, r * 0.34f, 0xFF2E7D32);
                    circle(c, x, y, r * 0.16f, 0xFF263238);
                    drawGlyph(c, x + r * 0.55f, y - r * 0.62f, r * 0.4f, 4, 0xFF66BB6A);
            }
        }

        void drawSlots(Canvas c) {
            drawSkyFestival(c, false);
            textCenter(c, "NINJA DESA", 643, 95, 64, 0xAA000000, true);
            textCenter(c, "NINJA DESA", 640, 92, 64, 0xFFFFD54F, true);
            for (int i = 0; i < 5; i++) drawElementIcon(c, 520 + i * 60, 158, 20, i);
            textCenter(c, "Jalan Elemen — Full Offline", 640, 132, 30, 0xFFFFF8E1, true);
            Profile shown = slots[selSlot];
            if (shown != null) {
                drawChibi(c, 190, 470, 1.55f, shown.gender, shown.hairColor, shown.outfitColor,
                        shown.headbandColor, 1, false, System.currentTimeMillis(), shown.element, 0);
                if (shown.petId >= 0) drawPet(c, 310, 590, 1.0f, shown.petId, System.currentTimeMillis());
            } else {
                drawChibi(c, 190, 470, 1.55f, 0, 0xFF263238, 0xFF9E9E9E, 0xFF616161, 1, false,
                        System.currentTimeMillis());
            }
            parchment(c, 380, 180, 820, 400);
            text(c, "Pilih Karakter", 420, 232, 36, 0xFF4E2A12, true);
            for (int i = 0; i < 3; i++) {
                float y = 256 + i * 104;
                boolean sel = i == selSlot;
                roundRect(c, 420, y, 740, 90, sel ? 0xFFFFE082 : 0xFFFFFBEB);
                strokeRound(c, 420, y, 740, 90, sel ? 0xFFC62828 : 0xFFBCAAA4, sel ? 5 : 3);
                buttons.add(new Btn(420, y, 740, 90, "slot:" + i));
                if (slotCorrupt[i]) {
                    text(c, "Slot " + (i + 1) + ": save rusak", 450, y + 40, 30, 0xFFB71C1C, true);
                    text(c, "Hapus slot ini untuk membuat karakter baru.", 450, y + 72, 24, 0xFF5D4037, false);
                } else if (slots[i] == null) {
                    text(c, "Slot " + (i + 1) + ": Buat Karakter", 450, y + 56, 32, 0xFF5D4037, true);
                } else {
                    Profile p = slots[i];
                    drawElementIcon(c, 478, y + 45, 30, p.element);
                    text(c, p.name + "  Lv." + p.level, 526, y + 40, 32, 0xFF3E2723, true);
                    text(c, (p.gender == 1 ? "Perempuan" : "Laki-laki") + " • Elemen " +
                            GameData.ELEMENTS[p.element] + " • Misi selesai " + p.missionsCompletedCount() + "/40",
                            526, y + 72, 24, 0xFF6D4C41, false);
                }
            }
            button(c, 880, 606, 320, 76, shown != null ? "▶ MAIN" : "BUAT KARAKTER",
                    shown != null ? "play" : "create", 0xFF2E7D32);
            if (shown != null || slotCorrupt[selSlot])
                button(c, 560, 606, 280, 76, "Hapus Slot", "deleteSlot", 0xFF8E2424);
            text(c, "Tanpa internet • Tanpa login • PvP lewat WiFi lokal", 60, 690, 24, 0xFFFFF8E1, true);
        }

        void drawCreate(Canvas c) {
            drawSkyFestival(c, false);
            parchment(c, 60, 50, 1160, 620);
            text(c, "Buat Karakter Ninja", 100, 112, 42, 0xFF4E2A12, true);
            drawChibi(c, 250, 400, 1.7f, newGender, newHair, newOutfit, newHeadband, 1, false,
                    System.currentTimeMillis(), newElement, 0);
            drawElementIcon(c, 250, 590, 36, newElement);
            textCenter(c, GameData.ELEMENTS[newElement], 250, 652, 28, 0xFF4E2A12, true);

            float x = 470;
            text(c, "Nama:", x, 176, 28, 0xFF4E2A12, true);
            button(c, x + 110, 140, 380, 58, newName, "editName", 0xFF6D4C41);
            text(c, "Tampilan:", x, 246, 28, 0xFF4E2A12, true);
            button(c, x + 150, 212, 210, 56, newGender == 0 ? "✓ Laki-laki" : "Laki-laki", "gender:0",
                    newGender == 0 ? 0xFF1565C0 : 0xFF8D6E63);
            button(c, x + 380, 212, 210, 56, newGender == 1 ? "✓ Perempuan" : "Perempuan", "gender:1",
                    newGender == 1 ? 0xFFAD1457 : 0xFF8D6E63);

            int[] hairs = {0xFF263238, 0xFF4E342E, 0xFFB71C1C, 0xFF6A1B9A, 0xFF1565C0, 0xFFF9A825};
            int[] outfits = {0xFF1565C0, 0xFFC62828, 0xFF2E7D32, 0xFF6A1B9A, 0xFFEF6C00, 0xFF263238};
            int[] bands = {0xFFC62828, 0xFF1565C0, 0xFF2E7D32, 0xFFFFD54F, 0xFF6A1B9A, 0xFF212121};
            drawSwatches(c, x, 306, "Rambut:", hairs, newHair, "hair:");
            drawSwatches(c, x, 380, "Pakaian:", outfits, newOutfit, "outfit:");
            drawSwatches(c, x, 454, "Ikat kepala:", bands, newHeadband, "headband:");

            text(c, "Elemen:", x, 548, 28, 0xFF4E2A12, true);
            for (int i = 0; i < 5; i++) {
                float bx = x + i * 142;
                roundRect(c, bx, 562, 128, 64, GameData.ELEMENT_COLORS[i]);
                roundRect(c, bx + 3, 565, 122, 28, Art.shade(GameData.ELEMENT_COLORS[i], 0.25f));
                if (i == newElement) strokeRound(c, bx, 562, 128, 64, 0xFFFFFFFF, 6);
                drawGlyph(c, bx + 26, 594, 17, i, 0xFFFFFFFF);
                textCenter(c, GameData.ELEMENTS[i], bx + 78, 604, 27, 0xFFFFFFFF, true);
                buttons.add(new Btn(bx, 562, 128, 64, "element:" + i));
            }
            String[] strong = {"kuat atas Angin", "kuat atas Api", "kuat atas Tanah", "kuat atas Air", "kuat atas Petir"};
            text(c, "Elemen " + GameData.ELEMENTS[newElement] + " " + strong[newElement] + ".",
                    x, 656, 24, 0xFF6D4C41, false);
            button(c, 880, 84, 300, 66, "✓ BUAT", "confirmCreate", 0xFF2E7D32);
            button(c, 880, 160, 300, 56, "Kembali", "backSlots", 0xFF8D6E63);
        }

        void drawSwatches(Canvas c, float x, float y, String label, int[] colors, int selected, String prefix) {
            text(c, label, x, y + 12, 26, 0xFF4E2A12, true);
            for (int i = 0; i < colors.length; i++) {
                float cx = x + 190 + i * 82;
                circle(c, cx + 2, y + 3, 30, 0x44000000);
                circle(c, cx, y, 30, colors[i]);
                oval(c, cx - 10, y - 13, 13, 8, 0x55FFFFFF);
                strokeCircle(c, cx, y, 30, 0xFF6D3B12, 3);
                if (colors[i] == selected) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(6);
                    paint.setColor(0xFFC62828);
                    c.drawCircle(cx, y, 34, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                buttons.add(new Btn(cx - 36, y - 36, 72, 72, prefix + Integer.toHexString(colors[i])));
            }
        }

        static final String[][] BUILDINGS = {
            {"misi", "Misi"}, {"akademi", "Akademi"}, {"toko", "Toko"}, {"arena", "Arena"},
            {"hewan", "Hewan"}, {"latihan", "Latihan"}, {"markas", "Markas"}, {"perjalanan", "Perjalanan"},
            {"pandai", "Pandai Besi"}, {"berburu", "Rumah Berburu"},
        };
        static final float[][] BUILDING_POS = {
            {215, 315}, {430, 262}, {650, 295}, {870, 262}, {1085, 315},
            {215, 512}, {430, 470}, {650, 512}, {870, 470}, {1085, 512},
        };

        void drawVillage(Canvas c) {
            drawSkyFestival(c, false);
            // Jalan desa isometrik
            paint.setColor(0xFFC9A86A);
            Path road = new Path();
            road.moveTo(120, 720); road.lineTo(560, 430); road.lineTo(760, 430); road.lineTo(1180, 720);
            road.close();
            c.drawPath(road, paint);
            // Batu pijakan + tepi jalan
            for (int i = 0; i < 7; i++) {
                float ry = 462 + i * 38, rw = 46 + i * 13;
                oval(c, 640 - rw, ry, 30 + i * 4, 10 + i, 0xFFB89B62);
                oval(c, 640 + rw, ry, 30 + i * 4, 10 + i, 0xFFB89B62);
                oval(c, 640, ry + 16, 34 + i * 5, 11 + i, 0xFFD8BC7E);
            }
            // Pohon, semak, pagar, lentera batu di antara bangunan
            drawTree(c, 118, 420, 0.85f, 0xFF2E6B34);
            drawTree(c, 1168, 420, 0.85f, 0xFF7A4A8C);
            drawBush(c, 322, 430, 1f); drawBush(c, 958, 430, 1f);
            drawBush(c, 322, 620, 1.1f); drawBush(c, 958, 620, 1.1f);
            drawBush(c, 540, 404, 0.8f); drawBush(c, 740, 404, 0.8f);
            for (int i = 0; i < 6; i++) {
                float fx = 150 + i * 196;
                line(c, fx, 664, fx, 626, 0xFF8D5A2B, 7);
                line(c, fx + 30, 664, fx + 30, 626, 0xFF8D5A2B, 7);
                line(c, fx - 6, 638, fx + 36, 638, 0xFFA06A35, 6);
            }
            drawStoneLantern(c, 500, 586);
            drawStoneLantern(c, 780, 586);
            for (int i = 0; i < BUILDINGS.length; i++) {
                drawBuilding(c, BUILDING_POS[i][0], BUILDING_POS[i][1], BUILDINGS[i][1], i);
                buttons.add(new Btn(BUILDING_POS[i][0] - 95, BUILDING_POS[i][1] - 130, 190, 190,
                        "building:" + BUILDINGS[i][0]));
            }
            // Karakter pemain di desa
            drawChibi(c, 640, 618, 0.8f, profile.gender, profile.hairColor, profile.outfitColor,
                    profile.headbandColor, 1, false, System.currentTimeMillis(), profile.element, 0);
            if (profile.petId >= 0)
                drawPet(c, 730, 652, 0.7f, profile.petId, System.currentTimeMillis());

            drawTopBar(c);
            // Ikon samping kiri/kanan
            String[][] left = {{"tas", "Tas"}, {"pengaturan", "Atur"}};
            for (int i = 0; i < left.length; i++) {
                float y = 190 + i * 104;
                circle(c, 58, y, 44, 0xE64E2A12);
                textCenter(c, left[i][1], 58, y + 9, 24, 0xFFFFD54F, true);
                buttons.add(new Btn(8, y - 50, 100, 100, "building:" + left[i][0]));
            }
            circle(c, 1222, 190, 44, 0xE62E7D32);
            textCenter(c, "Sembuh", 1222, 199, 22, 0xFFFFFFFF, true);
            buttons.add(new Btn(1172, 140, 100, 100, "healFree"));
            circle(c, 1222, 294, 44, 0xE66A1B9A);
            textCenter(c, "PvP", 1222, 303, 26, 0xFFFFFFFF, true);
            buttons.add(new Btn(1172, 244, 100, 100, "pvpOpen"));
            // Menu melingkar bawah tengah
            circle(c, 640, 676, 46, 0xFFC62828);
            strokeRound(c, 594, 630, 92, 92, 0xFFFFD54F, 4);
            textCenter(c, "MISI", 640, 686, 26, 0xFFFFFFFF, true);
            buttons.add(new Btn(590, 626, 100, 94, "building:misi"));
            // Bar XP paling bawah
            paint.setColor(0xFF3E2723);
            c.drawRect(0, DH - 16, DW, DH, paint);
            float frac = profile.level >= 50 ? 1f :
                    Math.min(1f, (float) profile.xp / profile.xpForNext());
            paint.setColor(0xFFFF9800);
            c.drawRect(0, DH - 16, DW * frac, DH, paint);
        }

        void drawStoneLantern(Canvas c, float x, float y) {
            oval(c, x, y + 34, 24, 7, 0x44000000);
            roundRect(c, x - 7, y - 6, 14, 40, 0xFF90A4AE);
            roundRect(c, x - 17, y - 34, 34, 30, 0xFFB0BEC5);
            roundRect(c, x - 10, y - 28, 20, 18, 0xFFFFD54F);
            poly(c, 0xFF78909C, x - 24, y - 34, x, y - 54, x + 24, y - 34);
            circle(c, x, y - 58, 6, 0xFF90A4AE);
        }

        void drawBuilding(Canvas c, float x, float y, String label, int idx) {
            int roof = Art.buildingRoof(idx);
            int wall = Art.buildingWall(idx);
            int trim = Art.buildingTrim(idx);
            oval(c, x, y + 96, 104, 18, 0x44000000);
            // Fondasi batu
            poly(c, 0xFF8D8D84, x - 84, y + 62, x, y + 98, x + 84, y + 62, x + 84, y + 78,
                    x, y + 112, x - 84, y + 78);
            for (int i = 0; i < 5; i++)
                oval(c, x - 60 + i * 30, y + 82 + Math.abs(i - 2) * -4, 13, 7, 0xFF75756C);
            // Badan isometrik: muka terang, sisi teduh, balok kayu
            poly(c, wall, x - 78, y, x, y + 34, x, y + 94, x - 78, y + 60);
            poly(c, Art.shade(wall, -0.16f), x, y + 34, x + 78, y, x + 78, y + 60, x, y + 94);
            line(c, x - 78, y + 2, x - 78, y + 60, 0xFF8D5A2B, 7);
            line(c, x, y + 34, x, y + 94, 0xFF8D5A2B, 7);
            line(c, x + 78, y + 2, x + 78, y + 60, 0xFF79502A, 7);
            line(c, x - 78, y + 30, x, y + 62, 0x668D5A2B, 5);
            line(c, x, y + 62, x + 78, y + 30, 0x6679502A, 5);
            // Jendela kisi menyala
            drawWindow(c, x - 52, y + 34);
            drawWindow(c, x + 40, y + 34);
            // Pintu + tirai noren warna trim + pegangan
            roundRect(c, x - 21, y + 42, 42, 52, 0xFF5D4037);
            roundRect(c, x - 21, y + 42, 42, 18, trim);
            line(c, x - 7, y + 42, x - 7, y + 60, Art.shade(trim, -0.3f), 3);
            line(c, x + 7, y + 42, x + 7, y + 60, Art.shade(trim, -0.3f), 3);
            circle(c, x + 13, y + 74, 4, 0xFFFFD54F);
            // Atap genteng berlapis + bubungan + ujung melengkung
            poly(c, Art.shade(roof, -0.28f), x - 100, y + 8, x, y - 58, x + 100, y + 8,
                    x, y + 46);
            poly(c, roof, x - 96, y + 2, x, y - 60, x + 96, y + 2, x, y + 40);
            poly(c, Art.shade(roof, 0.18f), x - 96, y + 2, x, y - 60, x, y + 40);
            for (int i = 1; i <= 3; i++) {
                float f = i / 4f;
                line(c, x - 96 + 96 * f, y + 2 - 62 * f + 40 * f, x + 96 - 96 * f, y + 2 - 62 * f + 40 * f,
                        Art.shade(roof, -0.22f), 3.5f);
                line(c, x - 96 * (1 - f), y + 2 + 38 * f, x + 96 * (1 - f), y + 2 + 38 * f,
                        Art.shade(roof, -0.18f), 3f);
            }
            line(c, x - 30, y - 42, x + 30, y - 42, Art.shade(roof, -0.35f), 10);
            circle(c, x - 34, y - 44, 8, trim);
            circle(c, x + 34, y - 44, 8, trim);
            circle(c, x, y - 66, 9, 0xFFFFD54F);
            // Bendera kecil / cerobong sesuai bangunan
            if (idx == 8) { // Pandai Besi: cerobong + asap
                roundRect(c, x + 48, y - 52, 20, 38, 0xFF78909C);
                long t = System.currentTimeMillis();
                for (int i = 0; i < 3; i++) {
                    float ph = ((t / 26 + i * 34) % 70);
                    circle(c, x + 58 + ph * 0.25f, y - 62 - ph, 8 + ph * 0.16f, 0x66ECEFF1);
                }
            } else {
                line(c, x + 62, y - 30, x + 62, y - 74, 0xFF5D4037, 5);
                float wav = (float) Math.sin(System.currentTimeMillis() / 260.0 + idx) * 4;
                poly(c, trim, x + 62, y - 74, x + 96, y - 66 + wav, x + 62, y - 54);
            }
            // Papan nama kayu + lambang bangunan
            float w = Math.max(132, textWidth(label, 27) + 62);
            roundRect(c, x - w / 2 + 3, y - 101, w, 46, 0x55000000);
            roundRect(c, x - w / 2, y - 106, w, 46, 0xFF5A3517);
            roundRect(c, x - w / 2 + 4, y - 102, w - 8, 17, 0xFF7A4A21);
            strokeRound(c, x - w / 2, y - 106, w, 46, 0xFFFFD54F, 3);
            drawBuildingGlyph(c, x - w / 2 + 27, y - 83, 17, idx);
            textCenter(c, label, x + 16, y - 74, 27, 0xFFFFF8E1, true);
            line(c, x - 30, y - 60, x - 18, y - 42, 0xFF5D4037, 4);
            line(c, x + 30, y - 60, x + 18, y - 42, 0xFF5D4037, 4);
        }

        void drawWindow(Canvas c, float x, float y) {
            roundRect(c, x - 15, y - 14, 30, 30, 0xFF8D5A2B);
            roundRect(c, x - 11, y - 10, 22, 22, 0xFFFFE9A8);
            line(c, x, y - 10, x, y + 12, 0xFF8D5A2B, 3);
            line(c, x - 11, y + 1, x + 11, y + 1, 0xFF8D5A2B, 3);
            oval(c, x - 4, y - 4, 6, 4, 0x88FFFFFF);
        }

        /** Lambang papan nama tiap bangunan, digambar sendiri. */
        void drawBuildingGlyph(Canvas c, float x, float y, float r, int idx) {
            circle(c, x, y, r, 0xFFFFF3D6);
            strokeCircle(c, x, y, r, 0xFFC89B5A, 2.5f);
            float q = r * 0.62f;
            switch (idx) {
                case 0: // Misi: gulungan
                    roundRect(c, x - q * 0.7f, y - q, q * 1.4f, q * 2, 0xFFFFFFFF);
                    strokeRound(c, x - q * 0.7f, y - q, q * 1.4f, q * 2, 0xFFC62828, 2.5f);
                    line(c, x - q * 0.4f, y - q * 0.4f, x + q * 0.4f, y - q * 0.4f, 0xFF6D4C41, 2.5f);
                    line(c, x - q * 0.4f, y + q * 0.1f, x + q * 0.4f, y + q * 0.1f, 0xFF6D4C41, 2.5f);
                    break;
                case 1: // Akademi: buku
                    poly(c, 0xFF1565C0, x - q, y - q * 0.8f, x, y - q * 0.45f, x, y + q * 0.9f, x - q, y + q * 0.55f);
                    poly(c, 0xFF42A5F5, x + q, y - q * 0.8f, x, y - q * 0.45f, x, y + q * 0.9f, x + q, y + q * 0.55f);
                    break;
                case 2: // Toko: koin
                    circle(c, x, y, q, 0xFFFFC107);
                    strokeCircle(c, x, y, q * 0.68f, 0xFFF9A825, 3);
                    textCenter(c, "G", x, y + q * 0.42f, q * 1.15f, 0xFF8D6E00, true);
                    break;
                case 3: // Arena: dua kunai bersilang
                    line(c, x - q, y + q, x + q * 0.6f, y - q * 0.6f, 0xFF78909C, 5);
                    line(c, x + q, y + q, x - q * 0.6f, y - q * 0.6f, 0xFF78909C, 5);
                    poly(c, 0xFFB0BEC5, x + q * 0.35f, y - q * 0.85f, x + q, y - q, x + q * 0.85f, y - q * 0.35f);
                    poly(c, 0xFFB0BEC5, x - q * 0.35f, y - q * 0.85f, x - q, y - q, x - q * 0.85f, y - q * 0.35f);
                    break;
                case 4: // Hewan: jejak kaki
                    oval(c, x, y + q * 0.4f, q * 0.62f, q * 0.5f, 0xFF2E7D32);
                    circle(c, x - q * 0.75f, y - q * 0.25f, q * 0.3f, 0xFF2E7D32);
                    circle(c, x - q * 0.25f, y - q * 0.6f, q * 0.3f, 0xFF2E7D32);
                    circle(c, x + q * 0.3f, y - q * 0.6f, q * 0.3f, 0xFF2E7D32);
                    circle(c, x + q * 0.78f, y - q * 0.25f, q * 0.3f, 0xFF2E7D32);
                    break;
                case 5: // Latihan: target
                    circle(c, x, y, q, 0xFFFFFFFF);
                    circle(c, x, y, q * 0.68f, 0xFFC62828);
                    circle(c, x, y, q * 0.38f, 0xFFFFFFFF);
                    circle(c, x, y, q * 0.18f, 0xFFC62828);
                    break;
                case 6: // Markas: bendera klan
                    line(c, x - q * 0.6f, y - q, x - q * 0.6f, y + q, 0xFF5D4037, 4);
                    poly(c, 0xFFAD1457, x - q * 0.6f, y - q, x + q, y - q * 0.55f, x - q * 0.6f, y - q * 0.05f);
                    circle(c, x - q * 0.05f, y - q * 0.52f, q * 0.22f, 0xFFFFD54F);
                    break;
                case 7: // Perjalanan: papan arah
                    line(c, x, y - q, x, y + q, 0xFF5D4037, 5);
                    poly(c, 0xFF8D5A2B, x - q, y - q * 0.85f, x + q * 0.55f, y - q * 0.85f,
                            x + q, y - q * 0.45f, x + q * 0.55f, y - q * 0.05f, x - q, y - q * 0.05f);
                    poly(c, 0xFFA06A35, x + q, y + q * 0.15f, x - q * 0.55f, y + q * 0.15f,
                            x - q, y + q * 0.5f, x - q * 0.55f, y + q * 0.85f, x + q, y + q * 0.85f);
                    break;
                case 8: // Pandai besi: landasan + palu
                    poly(c, 0xFF546E7A, x - q, y + q * 0.15f, x + q, y + q * 0.15f,
                            x + q * 0.45f, y + q * 0.55f, x + q * 0.45f, y + q,
                            x - q * 0.45f, y + q, x - q * 0.45f, y + q * 0.55f);
                    line(c, x - q * 0.15f, y - q * 0.05f, x + q * 0.55f, y - q * 0.85f, 0xFF8D5A2B, 5);
                    roundRect(c, x + q * 0.3f, y - q * 1.05f, q * 0.75f, q * 0.45f, 0xFF78909C);
                    break;
                default: // Rumah berburu: busur
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(4.5f);
                    paint.setColor(0xFF33691E);
                    c.drawArc(new RectF(x - q * 0.9f, y - q, x + q * 0.9f, y + q), -70, 140, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    line(c, x + q * 0.31f, y - q * 0.94f, x + q * 0.31f, y + q * 0.94f, 0xFFBCAAA4, 2.5f);
                    line(c, x - q * 0.7f, y, x + q * 0.55f, y, 0xFF8D5A2B, 4);
                    poly(c, 0xFF78909C, x + q * 0.4f, y - q * 0.22f, x + q * 0.95f, y, x + q * 0.4f, y + q * 0.22f);
            }
        }

        void drawTopBar(Canvas c) {
            roundRect(c, 16, 14, 520, 104, 0xD92B1A0E);
            strokeRound(c, 16, 14, 520, 104, 0xFFFFD54F, 3);
            circle(c, 72, 66, 42, 0xFFFFF3D6);
            drawChibi(c, 72, 92, 0.42f, profile.gender, profile.hairColor, profile.outfitColor,
                    profile.headbandColor, 1, false, 0, profile.element, 0);
            text(c, profile.name + "  Lv." + profile.level, 128, 48, 30, 0xFFFFF8E1, true);
            drawBar(c, 128, 58, 380, 20, profile.hp, profile.maxHp(), 0xFFE53935, "HP " + profile.hp + "/" + profile.maxHp());
            drawBar(c, 128, 84, 380, 18, profile.cp, profile.maxCp(), 0xFF1E88E5, "CP " + profile.cp + "/" + profile.maxCp());
            roundRect(c, 880, 14, 384, 64, 0xD92B1A0E);
            strokeRound(c, 880, 14, 384, 64, 0xFFFFD54F, 3);
            circle(c, 922, 46, 17, 0xFFFFC107);
            text(c, "" + profile.gold, 948, 57, 30, 0xFFFFECB3, true);
            circle(c, 1092, 46, 17, 0xFFBA68C8);
            text(c, "" + profile.token, 1118, 57, 30, 0xFFE1BEE7, true);
        }

        void drawBar(Canvas c, float x, float y, float w, float h, int val, int max, int color, String label) {
            roundRect(c, x, y, w, h, 0xFF1B120B);
            float frac = max <= 0 ? 0 : Math.max(0, Math.min(1f, (float) val / max));
            if (frac > 0) {
                float fw = Math.max(h - 4, (w - 4) * frac);
                roundRect(c, x + 2, y + 2, fw, h - 4, Art.shade(color, -0.22f));
                roundRect(c, x + 2, y + 2, fw, (h - 4) * 0.55f, Art.shade(color, 0.25f));
                circle(c, x + 2 + fw - 3, y + h / 2, Math.max(2f, h * 0.22f), 0x88FFFFFF);
            }
            for (int i = 1; i < 5; i++)
                line(c, x + w * i / 5f, y + 3, x + w * i / 5f, y + h - 3, 0x55000000, 2);
            strokeRound(c, x, y, w, h, 0xFFFFD54F, 2);
            textCenter(c, label, x + w / 2 + 1, y + h - 3, Math.min(19, h - 1), 0xAA000000, true);
            textCenter(c, label, x + w / 2, y + h - 4, Math.min(19, h - 1), 0xFFFFFFFF, true);
        }

        static final class Row {
            String title, sub, right, action;
            int iconElement = -2;
            int iconSkill = -1;
            boolean dim = false;
            Row(String t, String s, String r, String a) { title = t; sub = s; right = r; action = a; }
        }

        String panelTitle() {
            switch (panel) {
                case "misi": return "Papan Misi";
                case "akademi": return "Akademi Jurus";
                case "jurus": return "Detail Jurus";
                case "toko": return "Toko Desa";
                case "tas": return "Tas & Perlengkapan";
                case "arena": return "Arena & PvP WiFi";
                case "hewan": return "Hewan Pendamping";
                case "latihan": return "Tempat Latihan";
                case "markas": return "Markas & Profil";
                case "klan": return "Klan Desa (Offline)";
                case "perjalanan": return "Perjalanan Antar Daerah";
                case "pengaturan": return "Pengaturan";
                case "developer": return "Mode Developer (Cheat Tes)";
                case "pandai": return "Pandai Besi";
                case "berburu": return "Rumah Berburu Bos";
                default: return "Desa";
            }
        }

        List<Row> panelRows() {
            List<Row> rows = new ArrayList<>();
            switch (panel) {
                case "misi":
                    for (GameData.Mission m : GameData.MISSIONS) {
                        boolean unlocked = profile.missionUnlocked(m.id);
                        boolean done = profile.missionDone(m.id);
                        Row r = new Row((m.boss ? "★ Ujian Kenaikan Tingkat — " : "") + m.name + " — " + m.enemy,
                                m.area + " • Lv." + m.level + " • " + m.desc,
                                done ? "Selesai ✓" : unlocked ? "Main ▶" : "Terkunci",
                                unlocked ? "mission:" + m.id : "");
                        r.iconElement = m.enemyElement;
                        r.dim = !unlocked;
                        rows.add(r);
                    }
                    break;
                case "akademi":
                    for (GameData.Skill s : GameData.SKILLS) {
                        if (s.element >= 0 && s.element != profile.element) continue;
                        int lv = profile.skillLevel(s.id);
                        Row r = new Row(s.name + (lv > 0 ? "  Lv." + lv : ""),
                                (s.element >= 0 ? GameData.ELEMENTS[s.element] : "Umum") +
                                        " • CP " + s.cpCost + " • Tunggu " + s.cooldown +
                                        " • Syarat Lv." + s.unlockLevel,
                                lv >= 5 ? "Maks" : lv > 0 ? "Tingkatkan" : "Pelajari",
                                "skillDetail:" + s.id);
                        r.iconElement = s.element;
                        r.iconSkill = s.id;
                        r.dim = profile.level < s.unlockLevel && lv == 0;
                        rows.add(r);
                    }
                    break;
                case "toko":
                    for (GameData.Item it : GameData.ITEMS) {
                        int shownPrice = Clan.discountedPrice(profile, it.price);
                        String price = it.price > 0 ? shownPrice + " emas"
                                + (shownPrice < it.price ? " (diskon klan)" : "") : "";
                        if (it.tokenPrice > 0) price += (price.isEmpty() ? "" : " + ") + it.tokenPrice + " token";
                        Row r = new Row(it.name + "  (punya " + profile.itemCount(it.id) + ")",
                                it.desc, price, "buy:" + it.id);
                        rows.add(r);
                    }
                    break;
                case "tas": {
                    StringBuilder eq = new StringBuilder();
                    for (int i = 0; i < 6; i++) {
                        GameData.Item it = GameData.item(profile.equipped[i]);
                        eq.append(GameData.SLOTS[i]).append(": ")
                          .append(it == null ? "-" : it.name).append("   ");
                    }
                    rows.add(new Row("Dipakai sekarang", eq.toString(), "", ""));
                    for (GameData.Item it : GameData.ITEMS) {
                        int n = profile.itemCount(it.id);
                        if (n <= 0) continue;
                        boolean equipped = !it.consumable() && profile.equipped[it.slot] == it.id;
                        Row r = new Row(it.name + " x" + n, it.desc,
                                it.consumable() ? "Pakai" : equipped ? "Dipakai ✓" : "Pakai",
                                it.consumable() ? "useItem:" + it.id : "equip:" + it.id);
                        rows.add(r);
                    }
                    if (rows.size() == 1)
                        rows.add(new Row("Tas kosong", "Beli item di Toko atau selesaikan misi.", "", ""));
                    break;
                }
                case "arena":
                    rows.add(new Row("Peringkatmu: " + GameData.arenaRank(profile.arenaPoints) +
                            " (" + profile.arenaPoints + " poin)",
                            "Menang PvP WiFi: " + profile.pvpWins + " • Kalah: " + profile.pvpLosses, "", ""));
                    rows.add(new Row("Lawan Ninja AI", "Duel arena offline, hadiah emas + token.", "Bertarung ▶", "arenaAi"));
                    rows.add(new Row("PvP WiFi Lokal", "Duel 1 lawan 1 dengan teman di WiFi/hotspot yang sama.", "Buka ▶", "pvpOpen"));
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra sebelum bertarung.", "Sembuh", "healFree"));
                    break;
                case "hewan":
                    for (GameData.Pet pet : GameData.PETS) {
                        boolean owned = (profile.petsOwned & (1 << pet.id)) != 0;
                        Row r = new Row(pet.name + (profile.petId == pet.id ? "  (pendamping)" : ""),
                                pet.desc + " Serang +" + pet.atkBonus + ", HP +" + pet.hpBonus + "." +
                                        (profile.petId == pet.id ? " Lv." + profile.petLevel + ", XP " + profile.petXp + "." : ""),
                                owned ? (profile.petId == pet.id ? "Aktif ✓" : "Jadikan pendamping")
                                        : "Tangkap di misi " + (pet.id + 1) + "-3",
                                owned ? "petSet:" + pet.id : "");
                        r.dim = !owned;
                        rows.add(r);
                    }
                    break;
                case "latihan":
                    rows.add(new Row("Latihan Bebas", "Uji jurus pada target latihan tanpa risiko.", "Mulai ▶", "training"));
                    rows.add(new Row("Pratinjau Jurus", "Buka Akademi, pilih jurus, tekan Lihat Efek.", "Akademi", "building:akademi"));
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra.", "Sembuh", "healFree"));
                    break;
                case "markas": {
                    rows.add(new Row(profile.name + " — Lv." + profile.level + " • " + profile.rankTitle() + " • Elemen " + GameData.ELEMENTS[profile.element],
                            "Serang " + profile.attack() + " • Tahan " + profile.defense() +
                                    " • HP " + profile.maxHp() + " • CP " + profile.maxCp() +
                                    " • Hindar " + profile.dodgeChance() + "%", "", ""));
                    Clan.Info myClan = Clan.info(profile.clanId);
                    rows.add(new Row(myClan == null ? "Klan Desa (Offline)" :
                                    myClan.name + " — peringkat " + Clan.rank(profile, myClan.id),
                            myClan == null
                                    ? "Bergabung dengan klan berisi anggota AI, kerjakan tugas, raih hadiah."
                                    : "Kontribusimu " + profile.clanContribution + " poin • "
                                            + Clan.tierName(Clan.memberTier(profile)) + ". " + Clan.benefitText(profile),
                            "Buka ▶", "building:klan"));
                    rows.add(new Row("Rumah Sakit Desa", "Sembuh HP & chakra, selalu gratis.", "Sembuh", "healFree"));
                    rows.add(new Row("Pengaturan & Cadangan", "Musik, suara, getaran, ekspor/impor save.", "Buka", "building:pengaturan"));
                    rows.add(new Row("Keluar ke Slot Karakter", "Progres tersimpan otomatis.", "Keluar", "backSlots"));
                    break;
                }
                case "klan": {
                    Clan.Info mine = Clan.info(profile.clanId);
                    if (mine == null) {
                        rows.add(new Row("Pilih klan untuk bergabung",
                                "Anggota AI, tugas berhadiah, peringkat antar klan. Tanpa internet.", "", ""));
                        for (Clan.Info ci : Clan.standings(profile)) {
                            Row r = new Row(ci.name + " — peringkat " + Clan.rank(profile, ci.id),
                                    "Pemimpin " + ci.leader + " • " + ci.members.length + " anggota • "
                                            + Clan.points(profile, ci.id) + " poin • \u201c" + ci.motto + "\u201d",
                                    "Gabung", "clanJoin:" + ci.id);
                            r.iconElement = ci.emblemElement;
                            rows.add(r);
                        }
                    } else {
                        rows.add(new Row(mine.name + " — peringkat " + Clan.rank(profile, mine.id)
                                        + " dari " + Clan.CLANS.length + " klan",
                                "Poin klan " + Clan.points(profile, mine.id) + " • Pemimpin " + mine.leader
                                        + " • \u201c" + mine.motto + "\u201d", "", ""));
                        rows.add(new Row("Kontribusimu: " + profile.clanContribution + " poin — "
                                        + Clan.tierName(Clan.memberTier(profile)),
                                Clan.benefitText(profile), "", ""));
                        rows.add(new Row("Sumbang 100 emas ke kas klan",
                                "Dapat +5 poin kontribusi dan memajukan tugas sumbangan.",
                                "Sumbang", "clanDonate"));
                        for (Clan.Task t : Clan.TASKS) {
                            boolean done = Clan.claimed(profile, t);
                            boolean ready = Clan.claimable(profile, t);
                            int prog = Math.min(Clan.progress(profile, t), t.target);
                            Row r = new Row("Tugas: " + t.title + " (" + prog + "/" + t.target + ")",
                                    "Hadiah +" + t.points + " kontribusi"
                                            + (t.gold > 0 ? ", +" + t.gold + " emas" : "")
                                            + (t.token > 0 ? ", +" + t.token + " token" : "")
                                            + (t.itemId >= 0 ? ", +" + GameData.item(t.itemId).name : ""),
                                    done ? "Selesai ✓" : ready ? "Klaim ▶" : "Berjalan",
                                    ready ? "clanClaim:" + t.id : "");
                            r.dim = done;
                            rows.add(r);
                        }
                        rows.add(new Row("Anggota klan", "Mereka berlatih dan naik level bersamamu.", "", ""));
                        for (Clan.Member mem : mine.members) {
                            Row r = new Row(mem.name + " — Lv." + Clan.memberLevel(profile, mine, mem),
                                    "Elemen " + GameData.ELEMENTS[mem.element]
                                            + (mem.name.equals(mine.leader.replace("Tetua ", "")) ? " • Pemimpin klan" : " • Anggota"),
                                    "", "");
                            r.iconElement = mem.element;
                            rows.add(r);
                        }
                        rows.add(new Row(profile.name + " — Lv." + profile.level + " (kamu)",
                                "Elemen " + GameData.ELEMENTS[profile.element] + " • "
                                        + Clan.tierName(Clan.memberTier(profile)), "", ""));
                        rows.add(new Row("Peringkat antar klan", "Poin berubah seiring progres dan kontribusimu.", "", ""));
                        for (Clan.Info ci : Clan.standings(profile)) {
                            Row r = new Row(Clan.rank(profile, ci.id) + ". " + ci.name
                                            + (ci.id == mine.id ? " (klanmu)" : ""),
                                    Clan.points(profile, ci.id) + " poin • Pemimpin " + ci.leader,
                                    ci.id == mine.id ? "" : "Pindah", ci.id == mine.id ? "" : "clanJoin:" + ci.id);
                            r.iconElement = ci.emblemElement;
                            rows.add(r);
                        }
                        rows.add(new Row("Keluar dari klan", "Kontribusi dan tugas klan akan hangus.",
                                "Keluar", "clanLeave"));
                    }
                    break;
                }
                case "perjalanan": {
                    String[] areas = {"Akademi Desa", "Hutan Bambu", "Sungai Jernih", "Gua Batu",
                            "Pasar Malam", "Gunung Kabut", "Danau Cermin", "Gerbang Terakhir"};
                    for (int a = 0; a < 8; a++) {
                        int done = 0;
                        for (int s = 0; s < 5; s++) if (profile.missionDone(a * 5 + s)) done++;
                        Row r = new Row(areas[a], "Misi selesai " + done + "/5 • Level musuh " +
                                (1 + a * 5) + "-" + (5 + a * 5), "Lihat misi", "area:" + a);
                        rows.add(r);
                    }
                    break;
                }
                case "pandai": {
                    int costW = 200 + profile.forgeWeapon * 180;
                    int costA = 200 + profile.forgeArmor * 180;
                    rows.add(new Row("Tingkatkan Senjata +" + profile.forgeWeapon + "/10",
                            "Serang permanen +" + (profile.forgeWeapon * 2) + ". Berikutnya " + costW + " emas.",
                            profile.forgeWeapon >= 10 ? "Maks" : "Tingkatkan", "forge:weapon"));
                    rows.add(new Row("Tingkatkan Pelindung +" + profile.forgeArmor + "/10",
                            "Pertahanan permanen +" + (profile.forgeArmor * 2) + ". Berikutnya " + costA + " emas.",
                            profile.forgeArmor >= 10 ? "Maks" : "Tingkatkan", "forge:armor"));
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra.", "Sembuh", "healFree"));
                    break;
                }
                case "berburu":
                    for (GameData.Mission m : GameData.MISSIONS) {
                        if (!m.boss) continue;
                        boolean unlocked = profile.missionUnlocked(m.id);
                        Row r = new Row("★ Berburu " + m.enemy,
                                m.area + " • Lv." + m.level + " • Ujian kenaikan tingkat daerah ini.",
                                unlocked ? "Berburu ▶" : "Terkunci",
                                unlocked ? "mission:" + m.id : "");
                        r.iconElement = m.enemyElement;
                        r.dim = !unlocked;
                        rows.add(r);
                    }
                    break;
                case "developer": {
                    profile.clampVitals();
                    String xpText = profile.level >= DevCheat.LEVEL_MAX
                            ? "XP maksimum"
                            : "XP " + DevCheat.fmt(profile.xp) + "/" + DevCheat.fmt(profile.xpForNext());
                    rows.add(new Row(profile.name + " — Lv." + profile.level
                                    + " • " + GameData.ELEMENTS[profile.element]
                                    + (profile.devUsed ? " • DEV" : ""),
                            xpText + " • HP " + profile.hp + "/" + profile.maxHp()
                                    + " • CP " + profile.cp + "/" + profile.maxCp()
                                    + " • Emas " + DevCheat.fmt(profile.gold)
                                    + " • Token " + DevCheat.fmt(profile.token),
                            "", ""));
                    rows.add(new Row("Cheat hanya untuk tes developer",
                            "Mengubah karakter aktif ini saja dan langsung tersimpan. "
                                    + "Slot lain dan protokol PvP tidak diubah.",
                            "", ""));
                    rows.add(new Row("+10.000 Emas", "Emas sekarang " + DevCheat.fmt(profile.gold) + ".", "Cheat ▶", "cheat:" + DevCheat.GOLD_10K));
                    rows.add(new Row("+100.000 Emas", "Untuk tes toko dan pandai besi.", "Cheat ▶", "cheat:" + DevCheat.GOLD_100K));
                    rows.add(new Row("+1.000.000 Emas", "Batas aman emas " + DevCheat.fmt(DevCheat.GOLD_MAX) + ".", "Cheat ▶", "cheat:" + DevCheat.GOLD_1M));
                    rows.add(new Row("+1.000 Token", "Token sekarang " + DevCheat.fmt(profile.token) + ".", "Cheat ▶", "cheat:" + DevCheat.TOKEN_1K));
                    rows.add(new Row("+10.000 Token", "Batas aman token " + DevCheat.fmt(DevCheat.TOKEN_MAX) + ".", "Cheat ▶", "cheat:" + DevCheat.TOKEN_10K));
                    rows.add(new Row("+1.000 XP", "Level naik lewat jalur normal. " + xpText + ".", "Cheat ▶", "cheat:" + DevCheat.XP_1000));
                    rows.add(new Row("Naik 1 Level", "Sekarang Lv." + profile.level + " dari maks " + DevCheat.LEVEL_MAX + ".", "Cheat ▶", "cheat:" + DevCheat.LEVEL_UP));
                    rows.add(new Row("Level Maksimum (" + DevCheat.LEVEL_MAX + ")", "HP & CP ikut pulih penuh.", "Cheat ▶", "cheat:" + DevCheat.LEVEL_MAX_CHEAT));
                    rows.add(new Row("Pulihkan HP & CP Penuh", "HP " + profile.hp + "/" + profile.maxHp() + " • CP " + profile.cp + "/" + profile.maxCp() + ".", "Cheat ▶", "cheat:" + DevCheat.RESTORE));
                    rows.add(new Row("Ramuan +10 Semua Jenis", "HP Kecil x" + profile.itemCount(0) + " • HP Besar x" + profile.itemCount(1) + " • Pil Chakra x" + profile.itemCount(2) + " • Bekal x" + profile.itemCount(3) + ".", "Cheat ▶", "cheat:" + DevCheat.POTIONS));
                    rows.add(new Row("Buka Semua Jurus Level 5", "Jurus elemen " + GameData.ELEMENTS[profile.element] + " + jurus umum. Elemen lain tetap terkunci.", "Cheat ▶", "cheat:" + DevCheat.ALL_SKILLS));
                    rows.add(new Row("Semua Hewan + Pendamping Lv.50",
                            profile.petId >= 0
                                    ? "Pendamping " + GameData.PETS[profile.petId].name + " Lv." + profile.petLevel + "."
                                    : "Belum ada pendamping; hewan pertama jadi pendamping.",
                            "Cheat ▶", "cheat:" + DevCheat.PETS_MAX));
                    rows.add(new Row("Kontribusi Klan +500",
                            profile.clanId >= 0
                                    ? "Kontribusi sekarang " + DevCheat.fmt(profile.clanContribution) + " poin."
                                    : "Belum bergabung klan; gabung dulu di Markas > Klan.",
                            "Cheat ▶", "cheat:" + DevCheat.CLAN_CONTRIB));
                    rows.add(new Row("Selesaikan Semua Misi (40)", "Selesai " + profile.missionsCompletedCount() + "/40 • Gelar " + profile.rankTitle() + ". Misi tetap bisa dimainkan ulang.", "Cheat ▶", "cheat:" + DevCheat.ALL_MISSIONS));
                    rows.add(new Row("Pandai Besi Maksimum +10", "Senjata +" + profile.forgeWeapon + " • Pelindung +" + profile.forgeArmor + ".", "Cheat ▶", "cheat:" + DevCheat.FORGE_MAX_CHEAT));
                    rows.add(new Row("Perlengkapan Terbaik + Dipakai", "Tingkat tertinggi tiap slot. Serang " + profile.attack() + " • Tahan " + profile.defense() + ".", "Cheat ▶", "cheat:" + DevCheat.BEST_GEAR));
                    rows.add(new Row("Poin Arena +1.000", "Sekarang " + DevCheat.fmt(profile.arenaPoints) + " poin (" + GameData.arenaRank(profile.arenaPoints) + ").", "Cheat ▶", "cheat:" + DevCheat.ARENA_1000));
                    break;
                }
                case "pengaturan":
                    rows.add(new Row("Musik: " + (Sound.musicOn ? "Nyala" : "Mati"),
                            "Musik orisinal yang dibuat di dalam game.", "Ubah", "toggleMusic"));
                    rows.add(new Row("Efek suara: " + (Sound.sfxOn ? "Nyala" : "Mati"),
                            "Suara serangan, jurus, dan tombol.", "Ubah", "toggleSfx"));
                    rows.add(new Row("Getaran: " + (vibrateOn ? "Nyala" : "Mati"),
                            "Getaran kecil saat terkena serangan.", "Ubah", "toggleVibrate"));
                    rows.add(new Row("Ekspor Cadangan Save", "Simpan semua slot ke berkas pilihanmu.", "Ekspor", "exportSave"));
                    rows.add(new Row("Impor Cadangan Save", "Pulihkan slot dari berkas cadangan.", "Impor", "importSave"));
                    rows.add(new Row("Pembaruan — versi " + UpdaterCore.CURRENT_VERSION_NAME,
                            updateStatus, updateBusy ? "Tunggu…" : "Periksa", "checkUpdate"));
                    if (updateManifest != null && downloadedUpdateApk == null) {
                        UpdateManifest.Patch p = updateManifest.patchFor(UpdaterCore.CURRENT_VERSION_CODE);
                        long dl = p != null ? p.downloadBytes
                                : updateManifest.full != null ? updateManifest.full.downloadBytes : 0;
                        rows.add(new Row("Unduh & Perbarui ke " + updateManifest.versionName,
                                (p != null ? "Patch delta hemat kuota: " : "Unduhan utuh: ")
                                        + UpdaterCore.formatBytes(dl) + ". Save tetap aman.",
                                "Unduh", "downloadUpdate"));
                    }
                    if (downloadedUpdateApk != null)
                        rows.add(new Row("Pasang Pembaruan",
                                "Sudah terverifikasi. Ketuk Instal di pemasang Android.",
                                "Pasang", "installUpdate"));
                    rows.add(new Row("Token GitHub (opsional)",
                            Updater.hasToken(act)
                                    ? "Token tersimpan terenkripsi. Ketuk untuk mengganti."
                                    : "Tidak wajib: repo pembaruan publik.",
                            Updater.hasToken(act) ? "Ganti" : "Isi", "tokenSet"));
                    if (Updater.hasToken(act))
                        rows.add(new Row("Hapus Token GitHub",
                                "Pembaruan tetap jalan tanpa token.", "Hapus", "tokenDelete"));
                    rows.add(new Row("Mode Developer (Cheat Tes)",
                            "Emas, token, XP, level, jurus, hewan untuk tes. Hanya karakter ini.",
                            "Buka ▶", "building:developer"));
                    rows.add(new Row("Tentang Izin", "Game offline. Jaringan hanya untuk PvP WiFi lokal "
                            + "dan pembaruan dari GitHub; tanpa iklan/pelacak.", "", ""));
                    break;
            }
            return rows;
        }

        void drawPanel(Canvas c) {
            drawSkyFestival(c, false);
            parchment(c, 50, 36, 1180, 648);
            text(c, trimTo(panelTitle(), 42, 540), 92, 104, 42, 0xFF4E2A12, true);
            String headerGold = "Emas " + DevCheat.fmt(profile.gold);
            String headerToken = "Token " + DevCheat.fmt(profile.token) + " • Lv." + profile.level;
            text(c, headerGold, 1044 - textWidth(headerGold, 24) - 8, 84,
                    24, 0xFF6D4C41, true);
            text(c, headerToken, 1044 - textWidth(headerToken, 24) - 8, 114,
                    24, 0xFF6D4C41, true);
            button(c, 1060, 58, 140, 58, "✕ Tutup", "toVillage", 0xFF8E2424);

            if (panel.equals("jurus")) { drawSkillDetail(c); return; }

            List<Row> rows = panelRows();
            float top = 140, rowH = 86, viewH = 500;
            int contentH = rows.size() * (int) rowH;
            int maxScroll = Math.max(0, contentH - (int) viewH);
            panelScroll = Math.max(0, Math.min(panelScroll, maxScroll));
            c.save();
            c.clipRect(70, top, 1210, top + viewH);
            for (int i = 0; i < rows.size(); i++) {
                float y = top + i * rowH - panelScroll;
                if (y + rowH < top || y > top + viewH) continue;
                Row r = rows.get(i);
                roundRect(c, 84, y + 5, 1090, rowH - 10, r.dim ? 0xFFE8DCC4 : 0xFFFFFBEB);
                strokeRound(c, 84, y + 5, 1090, rowH - 10, 0xFFBCAAA4, 2);
                float tx = 112;
                if (r.iconSkill >= 0) {
                    drawSkillIcon(c, 140, y + rowH / 2, 28, GameData.skill(r.iconSkill));
                    tx = 186;
                } else if (r.iconElement >= -1) {
                    drawElementIcon(c, 140, y + rowH / 2, 27, r.iconElement);
                    tx = 186;
                }
                text(c, trimTo(r.title, 30, 820), tx, y + 36, 30, r.dim ? 0xFF8D6E63 : 0xFF3E2723, true);
                text(c, trimTo(r.sub, 24, 820), tx, y + 68, 24, 0xFF6D4C41, false);
                if (!r.right.isEmpty())
                    textCenter(c, r.right, 1064, y + rowH / 2 + 10, 26,
                            r.dim ? 0xFF8D6E63 : 0xFF2E7D32, true);
                if (r.action != null && !r.action.isEmpty())
                    buttons.add(new Btn(84, Math.max(top, y + 5), 1090,
                            Math.min(rowH - 10, top + viewH - Math.max(top, y + 5)), r.action));
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 1184, 150, 44, 90, "▲", "scrollUp", 0xFF6D4C41);
                button(c, 1184, 540, 44, 90, "▼", "scrollDown", 0xFF6D4C41);
                textCenter(c, "geser untuk menggulir", 640, 676, 22, 0xFF6D4C41, false);
            }
        }

        String trimTo(String s, float size, float maxW) {
            if (s == null) return "";
            if (textWidth(s, size) <= maxW) return s;
            while (s.length() > 4 && textWidth(s + "…", size) > maxW)
                s = s.substring(0, s.length() - 1);
            return s + "…";
        }

        void drawSkillDetail(Canvas c) {
            GameData.Skill s = GameData.skill(panelArg);
            if (s == null) return;
            int lv = profile.skillLevel(s.id);
            drawChibi(c, 230, 430, 1.45f, profile.gender, profile.hairColor, profile.outfitColor,
                    profile.headbandColor, 1, false, System.currentTimeMillis(), profile.element, 1);
            parchment(c, 400, 170, 760, 330);
            drawSkillIcon(c, 492, 262, 58, s);
            text(c, s.name, 580, 238, 40, 0xFF3E2723, true);
            text(c, (s.element >= 0 ? "Elemen " + GameData.ELEMENTS[s.element] : "Jurus umum") +
                    " • Level jurus " + lv + "/5", 580, 282, 27, 0xFF6D4C41, false);
            text(c, "Biaya chakra: " + s.cpCost + "   Waktu tunggu: " + s.cooldown + " giliran" +
                    "   Kekuatan: " + s.power, 440, 348, 27, 0xFF4E2A12, true);
            wrapText(c, s.desc, 440, 396, 680, 27, 0xFF5D4037, 3);
            String cost = lv >= 5 ? "Sudah maksimum" :
                    lv == 0 ? "Biaya belajar " + profile.learnCostGold(s) + " emas (syarat Lv." + s.unlockLevel + ")" :
                            "Biaya tingkatkan " + profile.upgradeCostGold(s) + " emas";
            text(c, cost, 440, 478, 26, 0xFF2E7D32, true);
            button(c, 400, 540, 340, 76, lv == 0 ? "Pelajari" : "Tingkatkan", "learnSkill", 0xFF2E7D32);
            button(c, 770, 540, 340, 76, "Lihat Efek", "previewSkill", 0xFF1565C0);
            button(c, 92, 596, 240, 64, "← Akademi", "building:akademi", 0xFF8D6E63);
        }

        void drawPvp(Canvas c) {
            drawSkyFestival(c, true);
            parchment(c, 150, 60, 980, 600);
            textCenter(c, "PvP WiFi Lokal 1 Lawan 1", 640, 132, 44, 0xFF4E2A12, true);
            wrapText(c, pvpStatus, 220, 196, 840, 27, 0xFF5D4037, 4);
            if (session == null) {
                button(c, 250, 330, 360, 84, "Buat Ruangan", "pvpHost", 0xFF2E7D32);
                button(c, 670, 330, 360, 84, searching ? "Mencari…" : "Cari Ruangan", "pvpSearch", 0xFF1565C0);
                button(c, 460, 440, 360, 76, "Gabung via IP Manual", "pvpManual", 0xFF6A1B9A);
                float y = 536;
                for (int i = 0; i < Math.min(2, rooms.size()); i++) {
                    Lan.Room r = rooms.get(i);
                    button(c, 300, y, 680, 58, "Ruangan " + r.hostName + " (" + r.ip + ")",
                            "joinRoom:" + i, 0xFFEF6C00);
                    y += 68;
                }
            } else {
                if (iAmHost && !pvpCode.isEmpty())
                    textCenter(c, "Kode ruangan: " + pvpCode, 640, 330, 52, 0xFFC62828, true);
                textCenter(c, foeName.isEmpty() ? "Menunggu lawan masuk…" : "Lawan: " + foeName,
                        640, 392, 34, 0xFF3E2723, true);
                boolean myReady = iAmHost ? hostReady : guestReady;
                boolean foeReady = iAmHost ? guestReady : hostReady;
                textCenter(c, "Kamu: " + (myReady ? "SIAP ✓" : "belum siap") +
                        "   •   Lawan: " + (foeReady ? "SIAP ✓" : "belum siap"),
                        640, 444, 30, 0xFF6D4C41, true);
                button(c, 460, 486, 360, 84, myReady ? "Menunggu lawan…" : "SIAP!", "pvpReady",
                        myReady ? 0xFF8D6E63 : 0xFF2E7D32);
            }
            button(c, 190, 580, 220, 62, "Batal", "pvpCancel", 0xFF8E2424);
            if (session != null)
                button(c, 440, 580, 220, 62,
                        "Chat" + (chatUnread > 0 ? " (" + chatUnread + ")" : ""), "chatToggle", 0xFF1565C0);
            drawChatOverlay(c);
            text(c, "Tanpa internet: cukup WiFi/hotspot yang sama.", 720, 620, 24, 0xFF6D4C41, false);
        }

        void drawBattle(Canvas c) {
            drawSkyFestival(c, true);
            if (battle == null) {
                textCenter(c, "Memuat pertarungan…", 640, 360, 36, 0xFFFFFFFF, true);
                return;
            }
            long now = System.currentTimeMillis();
            Battle.Fighter left = battle.f[0], right = battle.f[1];
            float animFrac = Math.min(1f, (now - animStart) / 650f);
            float lunge = animFrac < 1f ? (float) Math.sin(animFrac * Math.PI) * 130f : 0f;
            float leftX = 300 + (animActor == 0 ? lunge : 0);
            float rightX = 980 - (animActor == 1 ? lunge : 0);
            boolean leftHurt = animActor == 1 && animFrac < 0.8f && battle.lastDamage > 0;
            boolean rightHurt = animActor == 0 && animFrac < 0.8f && battle.lastDamage > 0;

            // Aura elemen di belakang petarung yang sedang beraksi
            if (animFrac < 1f && animActor >= 0) {
                Battle.Fighter actor = battle.f[animActor];
                float ax = animActor == 0 ? leftX : rightX;
                float auraR = 118 + Art.attackLean(animFrac) * 46;
                circle(c, ax, 452, auraR, (Art.accent(actor.element) & 0x00FFFFFF) | 0x33000000);
                strokeCircle(c, ax, 452, auraR, (Art.accent(actor.element) & 0x00FFFFFF) | 0xAA000000, 6);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + now / 300.0;
                    drawGlyph(c, ax + (float) Math.cos(a) * auraR,
                            452 + (float) Math.sin(a) * auraR * 0.82f, 15, actor.element,
                            Art.light(actor.element));
                }
            }
            drawChibi(c, leftX, 470, 1.35f, left.gender, left.hairColor, left.outfitColor,
                    left.headbandColor, 1, leftHurt, now, left.element,
                    animActor == 0 && animFrac < 1f ? 1 : leftHurt ? 2 : 0);
            drawChibi(c, rightX, 470, battleMode == 0 && curMission != null && curMission.boss ? 1.55f : 1.35f,
                    right.gender, right.hairColor, right.outfitColor, right.headbandColor, -1, rightHurt, now + 400,
                    right.element, animActor == 1 && animFrac < 1f ? 1 : rightHurt ? 2 : 0);
            if (left.petId >= 0) drawPet(c, leftX - 150, 585, 0.95f, left.petId, now);
            if (right.petId >= 0) drawPet(c, rightX + 150, 585, 0.95f, right.petId, now);
            drawNamePlate(c, leftX, 286, "Lv." + left.level + " " + left.name, left.element);
            drawNamePlate(c, rightX, 286, "Lv." + right.level + " " + right.name, right.element);
            drawStatusIcons(c, leftX, 252, left, now);
            drawStatusIcons(c, rightX, 252, right, now);
            if (left.shield > 0) drawShieldBubble(c, leftX, 470, now);
            if (right.shield > 0) drawShieldBubble(c, rightX, 470, now);
            drawEffect(c, animActor == 0 ? rightX : leftX, 450, animKind, animFrac, now);
            if (battle.lastDamage > 0 && animFrac < 0.9f) {
                float tx = animActor == 0 ? rightX : leftX;
                textCenter(c, "-" + battle.lastDamage, tx, 330 - animFrac * 60, 46, 0xFFFF5252, true);
            }

            // HUD kiri atas: potret + HP merah + CP biru + XP oranye
            roundRect(c, 16, 14, 470, 128, 0xD92B1A0E);
            strokeRound(c, 16, 14, 470, 128, 0xFFFFD54F, 3);
            circle(c, 68, 78, 44, 0xFFFFF3D6);
            drawChibi(c, 68, 104, 0.44f, left.gender, left.hairColor, left.outfitColor,
                    left.headbandColor, 1, false, 0, left.element, 0);
            text(c, left.name + " Lv." + left.level, 124, 48, 29, 0xFFFFF8E1, true);
            drawBar(c, 124, 58, 340, 22, left.hp, left.maxHp, 0xFFE53935, "HP " + left.hp + "/" + left.maxHp);
            drawBar(c, 124, 86, 340, 20, left.cp, left.maxCp, 0xFF1E88E5, "CP " + left.cp + "/" + left.maxCp);
            drawBar(c, 124, 112, 340, 14, left.nature, 100, 0xFF43A047, "Energi Alam " + left.nature + "/100");
            // HUD kanan atas: musuh + Tangkap
            roundRect(c, 820, 14, 444, 104, 0xD92B1A0E);
            strokeRound(c, 820, 14, 444, 104, 0xFFFFD54F, 3);
            text(c, right.name + " Lv." + right.level, 844, 50, 28, 0xFFFFF8E1, true);
            drawBar(c, 844, 62, 300, 22, right.hp, right.maxHp, 0xFFE53935, "HP " + right.hp + "/" + right.maxHp);
            drawBar(c, 844, 90, 300, 16, right.cp, right.maxCp, 0xFF1E88E5, "CP " + right.cp);
            if (battleMode == 0 && curMission != null && curMission.petId >= 0 &&
                    (profile.petsOwned & (1 << curMission.petId)) == 0 && !battle.finished()) {
                button(c, 1156, 58, 100, 52, "Tangkap", "capture", 0xFF2E7D32);
            }
            // Tengah atas: ronde + giliran + waktu PvP
            String turnText = battle.finished() ? "Selesai" :
                    "Ronde " + battle.round + " • Giliran " + battle.f[battle.turn].name;
            if (battleMode == 3 && !battle.finished()) {
                long remain = Math.max(0, (pvpDeadlineUi - now) / 1000);
                turnText += " • " + remain + " dtk";
            }
            roundRect(c, 440, 16, 400, 52, 0xB32B1A0E);
            textCenter(c, trimTo(turnText, 26, 380), 640, 52, 26, 0xFFFFD54F, true);
            if (battleMode == 3) {
                Battle.Fighter mine = battle.f[myPvpIndex];
                textCenter(c, "Energi Alam kamu: " + mine.nature + "/100", 640, 96, 24, 0xFFA5D6A7, true);
            }

            // Bar ungu bawah + log
            paint.setColor(0xFF4A148C);
            c.drawRect(0, DH - 54, DW, DH, paint);
            paint.setColor(0xFF7B1FA2);
            float xpFrac = profile != null && profile.level < 50 ?
                    Math.min(1f, (float) profile.xp / profile.xpForNext()) : 1f;
            c.drawRect(0, DH - 54, DW * xpFrac, DH - 46, paint);
            textCenter(c, trimTo(battle.lastLog, 27, 1120), 640, DH - 16, 27, 0xFFFFFFFF, true);

            if (battle.finished()) {
                parchment(c, 340, 210, 600, 250);
                boolean iWon = battleMode == 3 ? battle.winner == myPvpIndex : battle.winner == 0;
                textCenter(c, battle.winner == 2 ? "KABUR" : iWon ? "MENANG!" : "KALAH",
                        640, 292, 56, iWon ? 0xFF2E7D32 : 0xFFB71C1C, true);
                wrapText(c, resultText, 390, 342, 500, 27, 0xFF5D4037, 3);
                if (battleMode == 3) {
                    button(c, 390, 396, 240, 56, "Tanding Ulang", "rematch", 0xFF1565C0);
                    button(c, 660, 396, 240, 56, "Ke Desa", "battleLeave", 0xFF2E7D32);
                } else {
                    button(c, 500, 396, 280, 56, "Ke Desa", "battleLeave", 0xFF2E7D32);
                }
                drawChatOverlay(c);
                return;
            }

            if (!myTurn()) {
                textCenter(c, battleMode == 3 ? "Menunggu giliran lawan…" : "Musuh bergerak…",
                        640, 150, 30, 0xFFFFF8E1, true);
                if (!battleNote.isEmpty())
                    textCenter(c, trimTo(battleNote, 25, 900), 640, 190, 25, 0xFFFFD54F, true);
                drawChatOverlay(c);
                return;
            }

            // Menu jurus radial di tengah
            Battle.Fighter me = battle.f[battleMode == 3 ? myPvpIndex : 0];
            int[] skillIds = profile != null ? profile.battleSkills() : new int[0];
            float cx = 640, cy = 392, radius = 118;
            circle(c, cx, cy, 56, 0xD94E2A12);
            strokeCircle(c, cx, cy, 56, 0xFFFFD54F, 4);
            for (int i = 0; i < 5; i++) {
                double a = -Math.PI / 2 + i * 2 * Math.PI / 5;
                drawGlyph(c, cx + (float) Math.cos(a) * 47, cy + (float) Math.sin(a) * 47,
                        9, i, i == me.element ? 0xFFFFD54F : 0xFFBCAAA4);
            }
            drawElementIcon(c, cx, cy, 38, me.element);
            for (int i = 0; i < skillIds.length; i++) {
                double ang = -Math.PI / 2 + i * (2 * Math.PI / Math.max(1, skillIds.length));
                float sx = cx + (float) Math.cos(ang) * radius;
                float sy = cy + (float) Math.sin(ang) * radius * 0.82f;
                GameData.Skill s = GameData.skill(skillIds[i]);
                boolean selected = selActionType == Battle.ACT_SKILL && selActionArg == skillIds[i];
                boolean usable = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                        new Battle.Action(Battle.ACT_SKILL, skillIds[i])) == null;
                circle(c, sx, sy + 3, selected ? 46 : 40, 0x55000000);
                circle(c, sx, sy, selected ? 46 : 40, usable ? 0xF2FFF3D6 : 0xB3B0A696);
                strokeCircle(c, sx, sy, selected ? 46 : 40,
                        selected ? 0xFFC62828 : 0xFFC89B5A, selected ? 5 : 3);
                drawSkillIcon(c, sx, sy - 10, 25, s);
                textCenter(c, trimTo(s.name, 17, 84), sx, sy + 34, 17, 0xFF3E2723, true);
                int cd = me.cooldown(skillIds[i]);
                if (cd > 0) textCenter(c, "" + cd, sx, sy + 6, 34, 0xFFB71C1C, true);
                else textCenter(c, s.cpCost + " CP", sx, sy + 16, 16, 0xFF1565C0, true);
                buttons.add(new Btn(sx - 46, sy - 46, 92, 92, "selSkill:" + skillIds[i]));
            }
            // Slot aksi di bawah lingkaran
            String[][] actions = {
                {"Serang", "" + Battle.ACT_ATTACK}, {"Hindar", "" + Battle.ACT_DODGE},
                {"Isi Chakra", "" + Battle.ACT_CHARGE}, {"Kabur", "" + Battle.ACT_RUN},
            };
            for (int i = 0; i < actions.length; i++) {
                if (i == 3 && battleMode == 3) continue;
                float bx = 356 + i * 148;
                boolean selected = selActionType == Integer.parseInt(actions[i][1]);
                button(c, bx, 548, 136, 54, actions[i][0], "selAction:" + actions[i][1],
                        selected ? 0xFFC62828 : 0xFF6D4C41);
            }
            // Item cepat
            int itemSlot = 0;
            for (int itemId = 0; itemId < 4; itemId++) {
                int n = me.itemCount(itemId);
                if (n <= 0) continue;
                float bx = 84 + itemSlot * 118;
                boolean selected = selActionType == Battle.ACT_ITEM && selActionArg == itemId;
                button(c, bx, 548, 108, 54,
                        (itemId <= 1 ? "HP" : itemId == 2 ? "CP" : "Bekal") + " x" + n,
                        "selItem:" + itemId, selected ? 0xFF2E7D32 : 0xFF8D6E63);
                itemSlot++;
            }
            // Tooltip pilihan + tombol AKSI
            String tip = selectedTip(me);
            roundRect(c, 300, 120, 680, 58, 0xD9FFFFFF);
            textCenter(c, trimTo(tip, 25, 650), 640, 157, 25, 0xFF3E2723, true);
            if (!battleNote.isEmpty())
                textCenter(c, trimTo(battleNote, 24, 900), 640, 208, 24, 0xFFFF5252, true);
            button(c, 1050, 540, 190, 72, "AKSI!", "doAction", 0xFF2E7D32);
            if (battleMode == 3)
                button(c, 1050, 470, 190, 56, "Menyerah", "selAction:" + Battle.ACT_SURRENDER, 0xFF8E2424);
            drawChatOverlay(c);
        }

        void drawNamePlate(Canvas c, float x, float y, String label, int element) {
            float w = Math.max(170, textWidth(label, 27) + 64);
            roundRect(c, x - w / 2 + 3, y - 24, w, 42, 0x66000000);
            roundRect(c, x - w / 2, y - 27, w, 42, 0xE62B1A0E);
            strokeRound(c, x - w / 2, y - 27, w, 42, Art.accent(element), 3);
            drawElementIcon(c, x - w / 2 + 24, y - 6, 16, element);
            textCenter(c, label, x + 14, y + 4, 27, 0xFFFFF8E1, true);
        }

        /** Ikon status: terbakar, racun, lumpuh, perisai, menghindar. */
        void drawStatusIcons(Canvas c, float x, float y, Battle.Fighter f, long t) {
            String[] icons = new String[5];
            int[] cols = new int[5];
            int n = 0;
            if (f.burnTurns > 0) { icons[n] = "Api"; cols[n++] = 0xFFFF6D00; }
            if (f.poisonTurns > 0) { icons[n] = "Racun"; cols[n++] = 0xFF7CB342; }
            if (f.stunTurns > 0) { icons[n] = "Lumpuh"; cols[n++] = 0xFFFFD600; }
            if (f.shield > 0) { icons[n] = "Perisai"; cols[n++] = 0xFF29B6F6; }
            if (f.dodging) { icons[n] = "Hindar"; cols[n++] = 0xFF66BB6A; }
            for (int i = 0; i < n; i++) {
                float ix = x + (i - (n - 1) / 2f) * 92;
                float bob = (float) Math.sin(t / 200.0 + i) * 3;
                roundRect(c, ix - 42, y - 16 + bob, 84, 32, 0xE62B1A0E);
                strokeRound(c, ix - 42, y - 16 + bob, 84, 32, cols[i], 2.5f);
                circle(c, ix - 28, y + bob, 7, cols[i]);
                textCenter(c, icons[i], ix + 8, y + 7 + bob, 19, 0xFFFFF8E1, true);
            }
        }

        /** Tombol + panel chat PvP. Hanya tampil saat sesi WiFi aktif. */
        void drawChatOverlay(Canvas c) {
            if (session == null || (battleMode != 3 && screen != S_PVP)) return;
            if (!chatOpen) {
                if (screen == S_BATTLE)
                    button(c, 1050, 398, 190, 56,
                            "Chat" + (chatUnread > 0 ? " (" + chatUnread + ")" : ""), "chatToggle", 0xFF1565C0);
                return;
            }
            parchment(c, 290, 70, 700, 580);
            textCenter(c, "Chat dengan " + (foeName.isEmpty() ? "lawan" : foeName), 640, 118, 32, 0xFF4E2A12, true);
            button(c, 884, 86, 86, 44, "Tutup", "chatClose", 0xFF8E2424);
            float y = 168;
            if (!session.peerSupportsChat() && !foeName.isEmpty()) {
                textCenter(c, "Lawan memakai versi lama tanpa chat.", 640, y, 24, 0xFFB71C1C, true);
                y += 34;
            }
            int from = Math.max(0, chatLog.size() - 6);
            if (chatLog.isEmpty())
                textCenter(c, "Belum ada pesan. Sapa lawanmu!", 640, y + 20, 26, 0xFF6D4C41, false);
            for (int i = from; i < chatLog.size(); i++) {
                text(c, trimTo(chatLog.get(i), 26, 640), 322, y + 20, 26, 0xFF3E2723, false);
                y += 38;
            }
            for (int i = 0; i < Lan.QUICK_CHAT.length; i++) {
                float bx = 322 + (i % 3) * 218;
                float by = 428 + (i / 3) * 56;
                button(c, bx, by, 206, 48, Lan.QUICK_CHAT[i], "chatQuick:" + i, 0xFFEF6C00);
            }
            button(c, 440, 548, 400, 62, "Tulis Pesan…", "chatWrite", 0xFF2E7D32);
        }

        String selectedTip(Battle.Fighter me) {
            switch (selActionType) {
                case Battle.ACT_ATTACK: return "Serangan biasa dengan senjata. Tekan AKSI!";
                case Battle.ACT_DODGE: return "Bersiap menghindar: peluang hindar naik besar.";
                case Battle.ACT_CHARGE: return "Isi chakra untuk jurus berikutnya.";
                case Battle.ACT_RUN: return "Coba kabur dari pertarungan.";
                case Battle.ACT_SURRENDER: return "Menyerah dari duel ini.";
                case Battle.ACT_ITEM: {
                    GameData.Item it = GameData.item(selActionArg);
                    return it == null ? "" : it.name + ": " + it.desc;
                }
                case Battle.ACT_SKILL: {
                    GameData.Skill s = GameData.skill(selActionArg);
                    if (s == null) return "";
                    String err = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                            new Battle.Action(Battle.ACT_SKILL, selActionArg));
                    return s.name + " • " + s.cpCost + " CP" +
                            (s.id == 28 || s.id == 29 ? " • 50 Energi Alam" : "") +
                            (err != null ? " • " + err : " • Tekan AKSI!");
                }
                default: return "";
            }
        }

        void drawShieldBubble(Canvas c, float x, float y, long t) {
            float r = 118 + (float) Math.sin(t / 240.0) * 6;
            circle(c, x, y - 20, r, 0x1A4FC3F7);
            strokeCircle(c, x, y - 20, r, 0xAA4FC3F7, 6);
            strokeCircle(c, x, y - 20, r * 0.86f, 0x664FC3F7, 3);
            for (int i = 0; i < 6; i++) {
                double a = t / 500.0 + i * Math.PI / 3;
                circle(c, x + (float) Math.cos(a) * r, y - 20 + (float) Math.sin(a) * r, 7, 0xCCB3E5FC);
            }
            oval(c, x - r * 0.42f, y - 20 - r * 0.52f, r * 0.30f, r * 0.16f, 0x55FFFFFF);
        }

        void drawEffect(Canvas c, float x, float y, int kind, float frac, long t) {
            if (frac >= 1f || animActor < 0) return;
            float p = frac;
            float fade = 1f - p * 0.55f;
            switch (kind) {
                case 0: { // Api: lidah api + bola + percikan + asap
                    for (int i = -2; i <= 2; i++) {
                        float fx = x + i * 42;
                        float fh = (90 - Math.abs(i) * 18) * (0.5f + p);
                        poly(c, 0xCCFF6D00, fx - 26, y + 96, fx, y + 96 - fh * 1.7f, fx + 26, y + 96);
                        poly(c, 0xCCFFD54F, fx - 14, y + 96, fx, y + 96 - fh * 1.15f, fx + 14, y + 96);
                    }
                    circle(c, x, y - 40, 30 + p * 70, 0x88FF6D00);
                    circle(c, x, y - 40, 18 + p * 42, 0xAAFFD54F);
                    for (int i = 0; i < 16; i++) {
                        double a = i * 0.9 + p * 4;
                        circle(c, x + (float) Math.cos(a) * (40 + p * 120),
                                y - 40 + (float) Math.sin(a) * (30 + p * 90),
                                4 + (i % 3) * 2.5f, i % 2 == 0 ? 0xFFFF9100 : 0xFFFFD54F);
                    }
                    for (int i = 0; i < 4; i++)
                        circle(c, x - 40 + i * 28, y - 120 - p * 70 - i * 12, 14 + i * 5, 0x44616161);
                    break;
                }
                case 1: { // Air/es: gelombang, tetes, duri es
                    for (int i = -2; i <= 2; i++) {
                        float bx = x + i * 46;
                        float h = (130 - Math.abs(i) * 22) * Math.min(1f, p * 2);
                        poly(c, 0xCC81D4FA, bx - 21, y + 112, bx, y + 112 - h, bx + 21, y + 112);
                        poly(c, 0xEEFFFFFF, bx - 8, y + 112, bx, y + 112 - h, bx + 7, y + 112);
                    }
                    for (int ring = 0; ring < 3; ring++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(8 - ring * 2);
                        paint.setColor(0xAA29B6F6);
                        float r = 46 + ring * 36 + p * 56;
                        c.drawArc(new RectF(x - r, y + 58 - r * 0.32f, x + r, y + 58 + r * 0.32f),
                                0, 360, false, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 14; i++) {
                        float dx = x + ((i * 61) % 220) - 110;
                        float dy = y - 130 + ((i * 47) % 160) + p * 90;
                        drawGlyph(c, dx, dy, 10 + (i % 3) * 3, 1, 0xCC4FC3F7);
                    }
                    break;
                }
                case 2: { // Petir: sambaran bercabang + kilat
                    circle(c, x, y - 70, 90 + p * 60, 0x33FFEB3B);
                    for (int i = 0; i < 3; i++) {
                        float bx = x - 60 + i * 60;
                        poly(c, 0x66FFEB3B, bx - 14, y - 262, bx + 16, y - 262, bx - 30, y + 44, bx + 6, y + 44);
                        poly(c, 0xE6FFEB3B, bx, y - 260, bx - 26, y - 130, bx + 8, y - 130,
                                bx - 20, y + 42, bx + 42, y - 110, bx + 6, y - 110);
                        poly(c, 0xFFFFFFFF, bx - 2, y - 240, bx - 16, y - 132, bx + 2, y - 132,
                                bx - 10, y + 10, bx + 24, y - 108, bx + 2, y - 108);
                        line(c, bx - 8, y - 150, bx - 52, y - 104, 0xCCFFEB3B, 5);
                        line(c, bx + 4, y - 84, bx + 48, y - 48, 0xCCFFEB3B, 5);
                    }
                    for (int i = 0; i < 10; i++)
                        textCenter(c, "✦", x - 100 + (i * 43) % 200, y - 40 + (i * 37) % 130,
                                24, 0xFFFFF59D, true);
                    break;
                }
                case 3: { // Tanah: batu bersudut, retakan, debu
                    for (int i = 0; i < 9; i++) {
                        float bx = x + ((i * 53) % 200) - 100;
                        float by = y + 96 - p * (130 + (i % 3) * 56);
                        float r = 15 + (i % 3) * 8;
                        poly(c, i % 2 == 0 ? 0xFF8D6E63 : 0xFF6D4C41,
                                bx - r, by + r * 0.6f, bx - r * 0.4f, by - r, bx + r * 0.7f, by - r * 0.7f,
                                bx + r, by + r * 0.5f, bx, by + r);
                        poly(c, 0xFFA1887F, bx - r * 0.4f, by - r, bx + r * 0.7f, by - r * 0.7f, bx, by);
                    }
                    for (int i = 0; i < 5; i++)
                        line(c, x, y + 108, x + (i - 2) * 62, y + 128 + Math.abs(i - 2) * 8,
                                0xFF4E342E, 5);
                    for (int i = 0; i < 6; i++)
                        oval(c, x - 90 + i * 36, y + 104 - p * 26, 26, 12, 0x55BCAAA4);
                    break;
                }
                case 4: { // Angin: pusaran + daun beterbangan
                    for (int ring = 0; ring < 4; ring++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(11 - ring * 2);
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        paint.setColor(ring % 2 == 0 ? 0xB366BB6A : 0x99A5D6A7);
                        float r = 36 + ring * 32 + p * 44;
                        c.drawArc(new RectF(x - r, y - 56 - r * 0.72f, x + r, y - 56 + r * 0.72f),
                                (t / 4 + ring * 70) % 360, 235, false, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 12; i++) {
                        double a = t / 190.0 + i * 0.85;
                        float r = 52 + (i % 4) * 30 + p * 30;
                        drawGlyph(c, x + (float) Math.cos(a) * r,
                                y - 56 + (float) Math.sin(a) * r * 0.72f,
                                11 + (i % 3) * 3, 4, i % 2 == 0 ? 0xFF66BB6A : 0xFFA5D6A7);
                    }
                    break;
                }
                case -3: { // Sembuh: tanda + dan daun naik
                    circle(c, x, y - 30, 70 + p * 40, 0x2266BB6A);
                    for (int i = 0; i < 7; i++) {
                        float bx = x - 78 + i * 26;
                        float by = y + 46 - p * 160 - (i % 2) * 26;
                        textCenter(c, "+", bx, by, 44, 0xFF66BB6A, true);
                        if (i % 2 == 0) drawGlyph(c, bx + 16, by - 26, 11, 4, 0xFFA5D6A7);
                    }
                    break;
                }
                case -4: // Perisai
                    drawShieldBubble(c, x, y + 20, t);
                    break;
                default: { // Fisik: tebasan berlapis + bintang benturan
                    line(c, x - 92, y - 118 + p * 66, x + 92, y - 26 + p * 66, 0x88FFFFFF, 16);
                    line(c, x - 84, y - 112 + p * 66, x + 84, y - 32 + p * 66, 0xFFFFFFFF, 8);
                    line(c, x - 76, y - 66 + p * 66, x + 76, y + 14 + p * 66, 0xFFFFD54F, 6);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3 + p * 2;
                        textCenter(c, "✦", x + (float) Math.cos(a) * (44 + p * 56),
                                y - 50 + (float) Math.sin(a) * (36 + p * 44), 26, 0xFFFFD54F, true);
                    }
                }
            }
        }
    }
}
