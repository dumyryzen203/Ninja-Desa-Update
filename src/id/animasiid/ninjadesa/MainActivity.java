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
            roundRect(c, x, y, w, h, bg);
            strokeRound(c, x, y, w, h, 0xFF4E2A12, 3);
            float size = h > 64 ? 30 : 25;
            while (textWidth(label, size) > w - 18 && size > 16) size -= 2;
            textCenter(c, label, x + w / 2, y + h / 2 + size * 0.36f, size, 0xFFFFFFFF, true);
            buttons.add(new Btn(x, y, w, h, id));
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
            // Langit senja + gunung + pagoda + lentera + kembang api sederhana.
            for (int i = 0; i < 12; i++) {
                int col = blend(0xFF2A1A4A, 0xFFFF8A50, i / 11f);
                paint.setColor(col);
                c.drawRect(0, i * 34, DW, (i + 1) * 34 + 1, paint);
            }
            long t = System.currentTimeMillis();
            for (int i = 0; i < 5; i++) {
                float fx = 180 + i * 240, fy = 80 + (i % 2) * 55;
                float r = 26 + ((t / 28 + i * 37) % 46);
                int col = new int[]{0xFFFFD54F, 0xFFFF8A65, 0xFF81D4FA, 0xFFA5D6A7, 0xFFF48FB1}[i];
                for (int k = 0; k < 10; k++) {
                    double a = k * Math.PI / 5;
                    circle(c, fx + (float) Math.cos(a) * r, fy + (float) Math.sin(a) * r, 4, col);
                }
            }
            paint.setColor(0xFF3E4A6B);
            Path m = new Path();
            m.moveTo(0, 430); m.lineTo(210, 250); m.lineTo(420, 430); m.close();
            c.drawPath(m, paint);
            m.reset();
            m.moveTo(760, 430); m.lineTo(1030, 220); m.lineTo(1280, 430); m.close();
            c.drawPath(m, paint);
            // Pagoda kiri
            for (int i = 0; i < 4; i++) {
                float w = 150 - i * 26, x = 70 + i * 13, y = 400 - i * 62;
                roundRect(c, x + 18, y - 44, w - 36, 46, 0xFFF3E2C7);
                Path roof = new Path();
                roof.moveTo(x - 8, y - 42); roof.lineTo(x + w / 2, y - 78); roof.lineTo(x + w + 8, y - 42); roof.close();
                paint.setColor(0xFF8E2424);
                c.drawPath(roof, paint);
            }
            // Tanah / panggung
            paint.setColor(arena ? 0xFF7A4A21 : 0xFF5D7A35);
            c.drawRect(0, 430, DW, DH - 430, paint);
            paint.setColor(arena ? 0xFF96602C : 0xFF6E8C40);
            c.drawRect(0, 430, DW, 26, paint);
            if (arena) {
                for (int i = 0; i < 9; i++)
                    line(c, i * 160, 456, i * 160 - 90, DH, 0xFF6B3E17, 5);
                // Tumpukan koin emas
                drawCoinPile(c, 120, 640);
                drawCoinPile(c, 1160, 640);
                // Tirai merah-putih + lentera
                for (int i = 0; i < 16; i++) {
                    paint.setColor(i % 2 == 0 ? 0xFFC62828 : 0xFFFFF3E0);
                    c.drawRect(i * 80, 150, 80, 54, paint);
                }
                for (int i = 0; i < 8; i++) drawLantern(c, 90 + i * 160, 238);
            } else {
                for (int i = 0; i < 8; i++) drawLantern(c, 90 + i * 160, 205);
            }
        }

        int blend(int a, int b, float f) {
            int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f);
            int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f);
            int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f);
            return Color.rgb(r, g, bl);
        }

        void drawLantern(Canvas c, float x, float y) {
            line(c, x, y - 42, x, y - 18, 0xFF3E2723, 3);
            paint.setColor(0xFFFF7043);
            c.drawOval(new RectF(x - 17, y - 20, x + 17, y + 22), paint);
            paint.setColor(0xFFFFD54F);
            c.drawOval(new RectF(x - 9, y - 13, x + 9, y + 15), paint);
        }

        void drawCoinPile(Canvas c, float x, float y) {
            for (int i = 0; i < 14; i++) {
                float cx = x + ((i * 37) % 90) - 45;
                float cy = y - (i / 5) * 13 - (i % 3) * 4;
                paint.setColor(0xFFFFC107);
                c.drawOval(new RectF(cx - 20, cy - 8, cx + 20, cy + 8), paint);
                paint.setColor(0xFFFFECB3);
                c.drawOval(new RectF(cx - 13, cy - 5, cx + 13, cy + 3), paint);
            }
        }

        /** Karakter chibi orisinal. facing: 1 kanan, -1 kiri. */
        void drawChibi(Canvas c, float x, float y, float s, int gender, int hair, int outfit,
                       int headband, int facing, boolean hurt, long t) {
            float bob = (float) Math.sin(t / 280.0 + x) * 3f * s;
            y += bob;
            // Bayangan
            paint.setColor(0x55000000);
            c.drawOval(new RectF(x - 44 * s, y + 66 * s, x + 44 * s, y + 84 * s), paint);
            // Kaki
            line(c, x - 12 * s, y + 38 * s, x - 20 * s, y + 72 * s, 0xFF263238, 15 * s);
            line(c, x + 14 * s, y + 38 * s, x + 26 * s * facing, y + 72 * s, 0xFF263238, 15 * s);
            // Badan / pakaian
            Path body = new Path();
            body.moveTo(x - 34 * s, y + 44 * s);
            body.lineTo(x - 26 * s, y - 22 * s);
            body.lineTo(x + 26 * s, y - 22 * s);
            body.lineTo(x + 34 * s, y + 44 * s);
            body.close();
            paint.setColor(outfit);
            c.drawPath(body, paint);
            line(c, x - 28 * s, y + 18 * s, x + 28 * s, y + 18 * s, 0xFFFFD54F, 8 * s);
            line(c, x, y - 20 * s, x + 10 * s * facing, y + 16 * s, 0xFFFFFFFF, 6 * s);
            // Lengan + kunai
            line(c, x + 24 * s * facing, y - 12 * s, x + 52 * s * facing, y + 12 * s, outfit, 15 * s);
            line(c, x - 24 * s * facing, y - 12 * s, x - 44 * s * facing, y + 20 * s, outfit, 15 * s);
            circle(c, x + 54 * s * facing, y + 13 * s, 9 * s, 0xFFFFCC99);
            Path kunai = new Path();
            kunai.moveTo(x + 58 * s * facing, y + 8 * s);
            kunai.lineTo(x + 92 * s * facing, y - 2 * s);
            kunai.lineTo(x + 60 * s * facing, y + 22 * s);
            kunai.close();
            paint.setColor(0xFFCFD8DC);
            c.drawPath(kunai, paint);
            // Kepala besar
            circle(c, x, y - 62 * s, 46 * s, 0xFFFFCC99);
            // Rambut
            paint.setColor(hair);
            if (gender == 1) {
                c.drawOval(new RectF(x - 52 * s, y - 112 * s, x + 52 * s, y - 30 * s), paint);
                circle(c, x, y - 58 * s, 42 * s, 0xFFFFCC99);
                c.drawOval(new RectF(x - 46 * s, y - 110 * s, x + 46 * s, y - 66 * s), paint);
                circle(c, x + 40 * s, y - 96 * s, 15 * s, hair);
            } else {
                for (int i = -2; i <= 2; i++) {
                    Path spike = new Path();
                    spike.moveTo(x + (i * 17 - 13) * s, y - 92 * s);
                    spike.lineTo(x + i * 19 * s, y - 132 * s);
                    spike.lineTo(x + (i * 17 + 15) * s, y - 90 * s);
                    spike.close();
                    c.drawPath(spike, paint);
                }
                c.drawOval(new RectF(x - 46 * s, y - 108 * s, x + 46 * s, y - 72 * s), paint);
            }
            // Ikat kepala
            paint.setColor(headband);
            c.drawRoundRect(new RectF(x - 47 * s, y - 88 * s, x + 47 * s, y - 66 * s), 8 * s, 8 * s, paint);
            roundRect(c, x - 15 * s, y - 86 * s, 30 * s, 18 * s, 0xFFECEFF1);
            circle(c, x, y - 77 * s, 6 * s, 0xFF78909C);
            line(c, x - 44 * s, y - 76 * s, x - 66 * s, y - 40 * s, headband, 8 * s);
            // Wajah
            float ex = 16 * s * facing;
            if (hurt) {
                textCenter(c, "><", x + ex, y - 44 * s, 30 * s, 0xFF263238, true);
            } else {
                circle(c, x - 15 * s + ex * 0.4f, y - 50 * s, 5.5f * s, 0xFF263238);
                circle(c, x + 15 * s + ex * 0.4f, y - 50 * s, 5.5f * s, 0xFF263238);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4 * s);
                paint.setColor(0xFF8D5524);
                c.drawArc(new RectF(x - 11 * s + ex * 0.4f, y - 48 * s, x + 11 * s + ex * 0.4f, y - 28 * s),
                        15, 150, false, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            circle(c, x - 30 * s, y - 38 * s, 7 * s, 0x55FF8A80);
            circle(c, x + 30 * s, y - 38 * s, 7 * s, 0x55FF8A80);
        }

        void drawPet(Canvas c, float x, float y, float s, int petId, long t) {
            if (petId < 0) return;
            GameData.Pet pet = GameData.PETS[petId];
            float bob = (float) Math.sin(t / 220.0) * 5f * s;
            y += bob;
            paint.setColor(0x44000000);
            c.drawOval(new RectF(x - 30 * s, y + 34 * s, x + 30 * s, y + 46 * s), paint);
            paint.setColor(pet.color);
            c.drawOval(new RectF(x - 30 * s, y - 8 * s, x + 30 * s, y + 36 * s), paint);
            circle(c, x + 22 * s, y - 18 * s, 21 * s, pet.color);
            if (pet.kind == 0 || pet.kind == 3) { // telinga
                Path e1 = new Path();
                e1.moveTo(x + 6 * s, y - 34 * s); e1.lineTo(x + 12 * s, y - 54 * s); e1.lineTo(x + 22 * s, y - 36 * s); e1.close();
                c.drawPath(e1, paint);
                Path e2 = new Path();
                e2.moveTo(x + 24 * s, y - 38 * s); e2.lineTo(x + 36 * s, y - 54 * s); e2.lineTo(x + 40 * s, y - 32 * s); e2.close();
                c.drawPath(e2, paint);
            }
            if (pet.kind == 1 || pet.kind == 5) { // sayap
                float flap = (float) Math.sin(t / 120.0) * 14 * s;
                Path w = new Path();
                w.moveTo(x - 6 * s, y);
                w.lineTo(x - 48 * s, y - 34 * s - flap);
                w.lineTo(x - 16 * s, y + 16 * s);
                w.close();
                paint.setColor(blend(pet.color, 0xFFFFFFFF, 0.35f));
                c.drawPath(w, paint);
            }
            if (pet.kind == 4) { // cangkang
                paint.setColor(0xFF5D4037);
                c.drawOval(new RectF(x - 30 * s, y - 22 * s, x + 24 * s, y + 26 * s), paint);
                paint.setColor(0xFF8D6E63);
                c.drawOval(new RectF(x - 20 * s, y - 14 * s, x + 14 * s, y + 18 * s), paint);
            }
            circle(c, x + 29 * s, y - 21 * s, 4 * s, 0xFF263238);
            circle(c, x + 42 * s, y - 13 * s, 4 * s, 0xFF263238);
            line(c, x - 28 * s, y + 8 * s, x - 48 * s, y - 12 * s, pet.color, 9 * s);
        }

        void drawElementIcon(Canvas c, float x, float y, float r, int element) {
            int col = element >= 0 ? GameData.ELEMENT_COLORS[element] : 0xFF616161;
            circle(c, x, y, r, col);
            strokeRound(c, x - r, y - r, r * 2, r * 2, 0xFFFFFFFF, 2);
            String sym = element >= 0 ? new String[]{"Api", "Air", "Ptr", "Tnh", "Ang"}[element] : "Umum";
            textCenter(c, sym, x, y + r * 0.32f, r * 0.62f, 0xFFFFFFFF, true);
        }

        void drawSlots(Canvas c) {
            drawSkyFestival(c, false);
            textCenter(c, "NINJA DESA", 640, 92, 64, 0xFFFFD54F, true);
            textCenter(c, "Jalan Elemen — Full Offline", 640, 132, 30, 0xFFFFF8E1, true);
            Profile shown = slots[selSlot];
            if (shown != null) {
                drawChibi(c, 190, 470, 1.55f, shown.gender, shown.hairColor, shown.outfitColor,
                        shown.headbandColor, 1, false, System.currentTimeMillis());
                if (shown.petId >= 0) drawPet(c, 310, 590, 1.0f, shown.petId, System.currentTimeMillis());
            } else {
                drawChibi(c, 190, 470, 1.55f, 0, 0xFF263238, 0xFF9E9E9E, 0xFF616161, 1, false,
                        System.currentTimeMillis());
            }
            roundRect(c, 380, 180, 820, 400, 0xF2FFF3D6);
            strokeRound(c, 380, 180, 820, 400, 0xFF6D3B12, 5);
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
            roundRect(c, 60, 50, 1160, 620, 0xF2FFF3D6);
            strokeRound(c, 60, 50, 1160, 620, 0xFF6D3B12, 5);
            text(c, "Buat Karakter Ninja", 100, 112, 42, 0xFF4E2A12, true);
            drawChibi(c, 250, 400, 1.7f, newGender, newHair, newOutfit, newHeadband, 1, false,
                    System.currentTimeMillis());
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
                if (i == newElement) strokeRound(c, bx, 562, 128, 64, 0xFFFFFFFF, 6);
                textCenter(c, GameData.ELEMENTS[i], bx + 64, 604, 28, 0xFFFFFFFF, true);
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
                circle(c, cx, y, 30, colors[i]);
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
            for (int i = 0; i < BUILDINGS.length; i++) {
                drawBuilding(c, BUILDING_POS[i][0], BUILDING_POS[i][1], BUILDINGS[i][1], i);
                buttons.add(new Btn(BUILDING_POS[i][0] - 95, BUILDING_POS[i][1] - 130, 190, 190,
                        "building:" + BUILDINGS[i][0]));
            }
            // Karakter pemain di desa
            drawChibi(c, 640, 618, 0.8f, profile.gender, profile.hairColor, profile.outfitColor,
                    profile.headbandColor, 1, false, System.currentTimeMillis());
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

        void drawBuilding(Canvas c, float x, float y, String label, int idx) {
            int[] roofs = {0xFF8E2424, 0xFF1565C0, 0xFFEF6C00, 0xFF6A1B9A,
                    0xFF2E7D32, 0xFF00838F, 0xFFAD1457, 0xFF4E342E};
            // Badan isometrik
            paint.setColor(0xFFF3E2C7);
            Path front = new Path();
            front.moveTo(x - 78, y); front.lineTo(x, y + 34); front.lineTo(x, y + 92); front.lineTo(x - 78, y + 58);
            front.close();
            c.drawPath(front, paint);
            paint.setColor(0xFFE3CDA3);
            Path side = new Path();
            side.moveTo(x, y + 34); side.lineTo(x + 78, y); side.lineTo(x + 78, y + 58); side.lineTo(x, y + 92);
            side.close();
            c.drawPath(side, paint);
            // Atap
            paint.setColor(roofs[idx % roofs.length]);
            Path roof = new Path();
            roof.moveTo(x - 96, y + 4); roof.lineTo(x, y - 58); roof.lineTo(x + 96, y + 4);
            roof.lineTo(x, y + 42); roof.close();
            c.drawPath(roof, paint);
            // Pintu + jendela
            roundRect(c, x - 20, y + 40, 40, 52, 0xFF5D4037);
            roundRect(c, x - 62, y + 26, 26, 26, 0xFFFFECB3);
            roundRect(c, x + 38, y + 26, 26, 26, 0xFFFFECB3);
            // Papan nama
            float w = Math.max(118, textWidth(label, 27) + 34);
            roundRect(c, x - w / 2, y - 104, w, 44, 0xF24E2A12);
            strokeRound(c, x - w / 2, y - 104, w, 44, 0xFFFFD54F, 3);
            textCenter(c, label, x, y - 73, 27, 0xFFFFF8E1, true);
        }

        void drawTopBar(Canvas c) {
            roundRect(c, 16, 14, 520, 104, 0xD92B1A0E);
            strokeRound(c, 16, 14, 520, 104, 0xFFFFD54F, 3);
            circle(c, 72, 66, 42, 0xFFFFF3D6);
            drawChibi(c, 72, 92, 0.42f, profile.gender, profile.hairColor, profile.outfitColor,
                    profile.headbandColor, 1, false, 0);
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
            roundRect(c, x, y, w, h, 0xFF212121);
            float frac = max <= 0 ? 0 : Math.max(0, Math.min(1f, (float) val / max));
            if (frac > 0) roundRect(c, x + 2, y + 2, (w - 4) * frac, h - 4, color);
            textCenter(c, label, x + w / 2, y + h - 4, Math.min(19, h - 1), 0xFFFFFFFF, true);
        }

        static final class Row {
            String title, sub, right, action;
            int iconElement = -2;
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
                    rows.add(new Row("Tentang Izin", "Game offline. Jaringan hanya untuk PvP WiFi lokal "
                            + "dan pembaruan dari GitHub; tanpa iklan/pelacak.", "", ""));
                    break;
            }
            return rows;
        }

        void drawPanel(Canvas c) {
            drawSkyFestival(c, false);
            roundRect(c, 50, 36, 1180, 648, 0xF2FFF3D6);
            strokeRound(c, 50, 36, 1180, 648, 0xFF6D3B12, 5);
            text(c, panelTitle(), 92, 104, 42, 0xFF4E2A12, true);
            text(c, "Emas " + profile.gold + " • Token " + profile.token + " • Lv." + profile.level,
                    700, 100, 28, 0xFF6D4C41, true);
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
                if (r.iconElement >= -1) {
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
                    profile.headbandColor, 1, false, System.currentTimeMillis());
            roundRect(c, 400, 170, 760, 330, 0xFFFFFBEB);
            strokeRound(c, 400, 170, 760, 330, 0xFFBCAAA4, 3);
            drawElementIcon(c, 492, 262, 58, s.element);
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
            roundRect(c, 150, 60, 980, 600, 0xF2FFF3D6);
            strokeRound(c, 150, 60, 980, 600, 0xFF6D3B12, 5);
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

            drawChibi(c, leftX, 470, 1.35f, left.gender, left.hairColor, left.outfitColor,
                    left.headbandColor, 1, leftHurt, now);
            drawChibi(c, rightX, 470, battleMode == 0 && curMission != null && curMission.boss ? 1.55f : 1.35f,
                    right.gender, right.hairColor, right.outfitColor, right.headbandColor, -1, rightHurt, now + 400);
            if (left.petId >= 0) drawPet(c, leftX - 150, 585, 0.95f, left.petId, now);
            if (right.petId >= 0) drawPet(c, rightX + 150, 585, 0.95f, right.petId, now);
            textCenter(c, "Lv." + left.level + " " + left.name, leftX, 300, 28, 0xFFFFFFFF, true);
            textCenter(c, "Lv." + right.level + " " + right.name, rightX, 300, 28, 0xFFFFFFFF, true);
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
                    left.headbandColor, 1, false, 0);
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
                roundRect(c, 340, 210, 600, 250, 0xF2FFF3D6);
                strokeRound(c, 340, 210, 600, 250, 0xFF6D3B12, 5);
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
            circle(c, cx, cy, 52, 0xD94E2A12);
            drawElementIcon(c, cx, cy, 40, me.element);
            for (int i = 0; i < skillIds.length; i++) {
                double ang = -Math.PI / 2 + i * (2 * Math.PI / Math.max(1, skillIds.length));
                float sx = cx + (float) Math.cos(ang) * radius;
                float sy = cy + (float) Math.sin(ang) * radius * 0.82f;
                GameData.Skill s = GameData.skill(skillIds[i]);
                boolean selected = selActionType == Battle.ACT_SKILL && selActionArg == skillIds[i];
                boolean usable = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                        new Battle.Action(Battle.ACT_SKILL, skillIds[i])) == null;
                circle(c, sx, sy, selected ? 46 : 40, usable ? 0xF2FFF3D6 : 0xB3B0A696);
                drawElementIcon(c, sx, sy - 8, 24, s.element);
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

        /** Tombol + panel chat PvP. Hanya tampil saat sesi WiFi aktif. */
        void drawChatOverlay(Canvas c) {
            if (session == null || (battleMode != 3 && screen != S_PVP)) return;
            if (!chatOpen) {
                if (screen == S_BATTLE)
                    button(c, 1050, 398, 190, 56,
                            "Chat" + (chatUnread > 0 ? " (" + chatUnread + ")" : ""), "chatToggle", 0xFF1565C0);
                return;
            }
            roundRect(c, 290, 70, 700, 580, 0xF2FFF3D6);
            strokeRound(c, 290, 70, 700, 580, 0xFF6D3B12, 5);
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
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(6);
            paint.setColor(0xAA4FC3F7);
            float r = 118 + (float) Math.sin(t / 240.0) * 6;
            c.drawCircle(x, y - 20, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        void drawEffect(Canvas c, float x, float y, int kind, float frac, long t) {
            if (frac >= 1f || animActor < 0) return;
            float p = frac;
            switch (kind) {
                case 0: // Api: bola api + percikan
                    circle(c, x, y - 40, 30 + p * 70, 0xAAFF6D00);
                    circle(c, x, y - 40, 18 + p * 42, 0xCCFFD54F);
                    for (int i = 0; i < 12; i++) {
                        double a = i * 0.9 + p * 4;
                        circle(c, x + (float) Math.cos(a) * (40 + p * 110),
                                y - 40 + (float) Math.sin(a) * (30 + p * 80), 7, 0xFFFF9100);
                    }
                    break;
                case 1: // Air/es: duri es dari tanah
                    for (int i = -2; i <= 2; i++) {
                        float bx = x + i * 46;
                        float h = (120 - Math.abs(i) * 22) * Math.min(1f, p * 2);
                        Path spike = new Path();
                        spike.moveTo(bx - 20, y + 110);
                        spike.lineTo(bx, y + 110 - h);
                        spike.lineTo(bx + 20, y + 110);
                        spike.close();
                        paint.setColor(0xCC81D4FA);
                        c.drawPath(spike, paint);
                    }
                    break;
                case 2: // Petir
                    for (int i = 0; i < 3; i++) {
                        float bx = x - 60 + i * 60;
                        Path bolt = new Path();
                        bolt.moveTo(bx, y - 260);
                        bolt.lineTo(bx - 26, y - 130);
                        bolt.lineTo(bx + 8, y - 130);
                        bolt.lineTo(bx - 20, y + 40);
                        bolt.lineTo(bx + 42, y - 110);
                        bolt.lineTo(bx + 6, y - 110);
                        bolt.close();
                        paint.setColor(0xE6FFEB3B);
                        c.drawPath(bolt, paint);
                    }
                    break;
                case 3: // Tanah: batu beterbangan
                    for (int i = 0; i < 8; i++) {
                        float bx = x + ((i * 53) % 180) - 90;
                        float by = y + 90 - p * (120 + (i % 3) * 50);
                        circle(c, bx, by, 16 + (i % 3) * 7, 0xFF8D6E63);
                    }
                    break;
                case 4: // Angin: pusaran hijau
                    for (int ring = 0; ring < 4; ring++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(10 - ring);
                        paint.setColor(0xB366BB6A);
                        float r = 34 + ring * 30 + p * 40;
                        c.drawArc(new RectF(x - r, y - 60 - r * 0.7f, x + r, y - 60 + r * 0.7f),
                                (t / 4 + ring * 70) % 360, 240, false, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    break;
                case -3: // Sembuh: tanda + hijau naik
                    for (int i = 0; i < 6; i++) {
                        float bx = x - 70 + i * 28;
                        float by = y + 40 - p * 150 - (i % 2) * 24;
                        textCenter(c, "+", bx, by, 42, 0xFF66BB6A, true);
                    }
                    break;
                case -4: // Perisai
                    drawShieldBubble(c, x, y + 20, t);
                    break;
                default: // Fisik: garis tebas
                    line(c, x - 80, y - 110 + p * 60, x + 80, y - 30 + p * 60, 0xFFFFFFFF, 10);
                    line(c, x - 70, y - 70 + p * 60, x + 70, y + 10 + p * 60, 0xFFFFD54F, 6);
            }
        }
    }
}
