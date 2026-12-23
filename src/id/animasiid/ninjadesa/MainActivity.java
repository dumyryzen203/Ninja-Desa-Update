package id.animasiid.ninjadesa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Rect;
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
                String layar = view == null ? "awal" : view.screenName();
                o.write(("layar=" + layar + " | " + e.getClass().getSimpleName()
                        + ": " + String.valueOf(e.getMessage()) + "\n")
                        .getBytes(StandardCharsets.UTF_8));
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
        if (view != null) { view.saveCurrent(); view.setActive(false); }
        Sound.stopMusic();
    }

    @Override protected void onResume() {
        super.onResume();
        Sound.startMusic();
        if (view != null) { view.setActive(true); view.invalidate(); }
    }

    @Override protected void onDestroy() {
        if (view != null) view.shutdown();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (view != null && view.handleBack()) return;
        super.onBackPressed();
    }

    static final int REQ_BT = 43;

    @Override public void onRequestPermissionsResult(int req,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(req, permissions, grantResults);
        if (req == REQ_BT && view != null)
            view.onBluetoothPermissionResult(grantResults);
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
        final List<Btn> btnPool = new ArrayList<>();
        final Random rng = new Random();
        // v2.5.1 optimasi: objek gambar dipakai ulang (nol alokasi
        // per frame di jalur panas), string HUD ter-cache, lapisan
        // statis offscreen, dan penjadwal gambar-ulang-saat-perlu.
        final RectF tmpRect = new RectF();
        final RectF tmpBmpRect = new RectF();
        final Path tmpPath = new Path();
        final Perf.HudText hud = new Perf.HudText();
        final Perf.TextFitCache textFitCache = new Perf.TextFitCache();
        final Perf.FrameStats frameStats = new Perf.FrameStats();
        final java.util.Map<Integer, LightingColorFilter> tintCache =
                new java.util.HashMap<>();
        // v2.5.2: permukaan render internal (Low 960x540) untuk
        // SEMUA layar — slot/login, desa, menu, pertarungan.
        Bitmap renderSurface;
        int renderW = 0, renderH = 0;
        long decodeAtScreenOpen = 0;
        int lastScreenForDecode = -1;
        // Lapisan statis per varian layar (desa/panel/slot/buat/
        // pertarungan/PvP) agar kembali ke layar lama tidak
        // menggambar ulang latar+panel dari nol.
        final java.util.LinkedHashMap<String, Bitmap> staticLayers =
                new java.util.LinkedHashMap<>(8, 0.75f, true);
        // Karakter terakit satu bitmap per pose+perlengkapan.
        final java.util.LinkedHashMap<Long, Bitmap> charComposites =
                new java.util.LinkedHashMap<>(16, 0.75f, true);
        final java.util.Map<String, String[]> wrapCache =
                new java.util.HashMap<>();
        final int[][] foeGearCache = new int[40][];
        List<Row> rowsCache;
        String rowsCachePanel = "";
        java.util.List<GameData.Skill> skillListCache;
        int skillListCacheTab = -1, skillListCacheElem = -1;
        long skillListCacheOwnedSig = -1;
        java.util.List<Integer> ownedSkillsCache;
        long ownedSkillsSig = -1;
        boolean viewActive = true;
        boolean frameScheduled = false;
        final Runnable frameTick = new Runnable() {
            @Override public void run() {
                frameScheduled = false;
                if (!viewActive) return;
                GameView.super.invalidate();
                scheduleFrame();
            }
        };

        int screen = S_SLOTS;
        final Profile[] slots = new Profile[Premium.GOLD_SLOTS];
        final boolean[] slotCorrupt = new boolean[Premium.GOLD_SLOTS];
        /** Profil Emas Desa tingkat akun lokal (v2.7.0). */
        boolean premiumGold = false;
        /** Ringkasan crash terakhir untuk ditampilkan di Pengaturan. */
        String lastCrashSummary = "";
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
        // Katalog v2.0.0: tab toko, item terpilih, pratinjau animasi.
        int shopTab = 0; // 0 semua, 1 senjata, 2 pakaian, 3 aksesori, 4 ramuan, 5 hewan
        int selPetId = 0;
        int graphicsQuality = GraphicsQuality.DEFAULT; // Medium bawaan v2.5.0
        int academyTab = 0; // kategori akademi: 0 elemen,1 taijutsu,2 genjutsu,3 event,4 lanjutan
        int academyElem = -1; // tab elemen terpilih (-1 = elemen pemain)
        int academyPage = 0;
        int selCompanion = 0; // rekan terpilih di panel Tim
        int teamSlotSel = 0;
        boolean autoBattle = false; // Otomatis v2.6.0
        boolean seqBusy = false; // urutan aksi rekan/musuh tambahan berjalan
        int battleModeSub = -1; // tingkat misi / tanggal harian
        int selItemId = 10;
        int previewKind = -1; // 0 jurus, 1 senjata
        int previewId = -1;
        long previewStart = 0;
        // Atur Jurus Pertarungan v2.3.0: slot terpilih + tujuan kembali.
        int loadoutSlotSel = 0;
        String loadoutReturnPanel = "";
        boolean loadoutReturnPvp = false;
        int trainingSkillId = -1;
        int pendingPvpActionType = -1, pendingPvpActionArg = -1;
        // v2.9.0: target rekan PvP tim, overlay Ganti Gear, fusi,
        // gaya, mode tim + Bluetooth.
        int selTarget = -1; // -1 pemain utama lawan, 0.. rekan lawan
        boolean gearOverlayOpen = false;
        int gearOverlayScroll = 0;
        int fusionSelA = -1, fusionSelB = -1;
        int styleTab = 0; // 0 rambut 1 pakaian 2 ikat 3 aksesori
        int pvpTeamMode = 1;
        boolean btMode = false;
        List<BtPvp.DeviceInfo> btDevices = new ArrayList<>();
        String pendingBtAction = "";
        String pendingBtAddress = "";
        float dragStartY = -1, dragScrollStart = 0;
        boolean dragged = false;

        // Pertarungan
        Battle battle;
        int battleMode = 0; // 0 misi, 1 arena, 2 latihan, 3 pvp, 4 ujian pangkat
        GameData.Mission curMission;
        int curDifficulty = Exam.EASY; // mode misi/ujian yang sedang berjalan
        int curExam = -1, curEffLevel = 1;
        // Pilihan mode sebelum misi/ujian (panel "mode").
        int pendingMissionId = -1, pendingExam = -1;
        // Hadiah hasil pertarungan untuk ditampilkan bergambar.
        final java.util.List<Integer> resultItemIds = new ArrayList<>();
        int resultSkillId = -1, resultToken = 0;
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
            final RectF r = new RectF();
            String id = "";
            Btn set(float x, float y, float w, float h, String id) {
                r.set(x, y, x + w, y + h); this.id = id; return this;
            }
        }

        /** Daftarkan tombol sentuh memakai objek dari pool (tanpa alokasi). */
        void addBtn(float x, float y, float w, float h, String id) {
            int n = buttons.size();
            Btn b;
            if (n < btnPool.size()) b = btnPool.get(n);
            else { b = new Btn(); btnPool.add(b); }
            buttons.add(b.set(x, y, w, h, id));
        }

        GameView(MainActivity act) {
            super(act);
            this.act = act;
            setFocusable(true);
            SharedPreferences sp = act.getSharedPreferences("ninjadesa", Context.MODE_PRIVATE);
            Sound.musicOn = sp.getBoolean("music", true);
            Sound.sfxOn = sp.getBoolean("sfx", true);
            vibrateOn = sp.getBoolean("vibrate", true);
            graphicsQuality = GraphicsQuality.sanitize(
                    sp.getInt("graphics", GraphicsQuality.DEFAULT));
            premiumGold = sp.getBoolean("premiumGold", false);
            lastCrashSummary = sp.getString("lastCrash", "");
            Assets.setQuality(graphicsQuality);
            // v2.5.2: TIDAK memakai LAYER_TYPE_HARDWARE. Hardware
            // acceleration tetap aktif (manifest), tetapi layer
            // View layar-penuh memaksa render target 2400x1080
            // digambar + dikomposit ulang tiap invalidate.
            setLayerType(LAYER_TYPE_NONE, null);
        }

        /**
         * v2.5.1: gambar ulang HANYA saat perlu. Sebelumnya timer
         * menggambar ulang seluruh layar desa/slot/pertarungan tiap
         * 120 ms di Low walau diam total (8,3x/detik x belasan
         * bitmap besar). Sekarang: Low diam = 0 gambar ulang;
         * animasi serangan/pratinjau berjalan pada batas fps
         * tingkat grafik; toast dijadwalkan sekali saat habis;
         * hitung mundur PvP diperbarui 2x/detik. Sentuhan dan
         * perubahan keadaan tetap memanggil invalidate() seperti
         * biasa, yang sekaligus menjadwalkan frame berikutnya
         * bila memang masih ada animasi.
         */
        @Override public void invalidate() {
            super.invalidate();
            scheduleFrame();
        }

        void setActive(boolean active) {
            viewActive = active;
            if (!active) {
                handler.removeCallbacks(frameTick);
                frameScheduled = false;
            } else {
                scheduleFrame();
            }
        }

        void scheduleFrame() {
            if (!viewActive || frameScheduled) return;
            long now = System.currentTimeMillis();
            boolean animActive = screen == S_BATTLE && battle != null
                    && now - animStart < 1000;
            boolean previewActive = screen == S_PANEL && previewKind >= 0;
            boolean animatedScreen = screen == S_VILLAGE || screen == S_SLOTS
                    || screen == S_BATTLE || screen == S_PVP;
            long delay = -1;
            if (GraphicsQuality.needsPeriodicFrame(graphicsQuality,
                    animatedScreen, animActive, previewActive)) {
                delay = GraphicsQuality.frameIntervalMs(graphicsQuality);
            } else if (screen == S_BATTLE && battleMode == 3
                    && battle != null && !battle.finished()) {
                delay = 500; // hitung mundur giliran PvP
            } else if (now < toastUntil) {
                delay = toastUntil - now + 16; // sekali, saat toast hilang
            }
            if (delay < 0) return;
            frameScheduled = true;
            handler.postDelayed(frameTick, delay);
        }

        // ---------- Simpan/muat ----------
        File slotFile(int i) { return new File(act.getFilesDir(), "save" + i + ".dat"); }

        String screenName() {
            switch (screen) {
                case S_SLOTS: return "slot karakter";
                case S_CREATE: return "buat karakter";
                case S_VILLAGE: return "desa";
                case S_PANEL: return "panel " + panel;
                case S_BATTLE: return "pertarungan";
                case S_PVP: return "PvP WiFi/Bluetooth";
                default: return "layar " + screen;
            }
        }

        /** Samakan bendera Emas ke akun + semua slot, simpan permanen. */
        void setPremiumGold(boolean gold, boolean saveAll) {
            premiumGold = gold;
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] != null) {
                    slots[i].premiumGold = gold;
                    if (saveAll) saveSlot(i);
                }
            }
            if (profile != null) profile.premiumGold = gold;
            persistSettings();
        }

        void loadAll() {
            for (int i = 0; i < slots.length; i++) {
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
            // Profil Emas permanen per data lokal: prefs ATAU save
            // mana pun yang menandainya (mis. sesudah impor cadangan).
            boolean gold = premiumGold;
            for (Profile p : slots) if (p != null && p.premiumGold) gold = true;
            setPremiumGold(gold, false);
            if (Updater.autoCheckDue(act)) checkUpdate(true);
            File crashFile = new File(act.getFilesDir(), "crash.txt");
            if (crashFile.exists()) {
                try {
                    String text = readFile(crashFile);
                    String first = text.split("\n")[0].trim();
                    if (!first.isEmpty()) {
                        lastCrashSummary = first.length() > 180
                                ? first.substring(0, 180) : first;
                        persistSettings();
                    }
                } catch (Exception ignored) {}
                toast("Game sempat tertutup karena kesalahan. Progres terakhir tetap tersimpan.");
                crashFile.delete();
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
                    "music=" + Sound.musicOn + ",sfx=" + Sound.sfxOn + ",vibrate=" + vibrateOn
                    + ",graphics=" + graphicsQuality
                    + ",premium=" + (premiumGold ? 1 : 0));
        }

        void applyBackup(String text) {
            String[] settings = new String[1];
            Profile[] restored = SaveCodec.decodeBackup(text, settings);
            for (int i = 0; i < slots.length && i < restored.length; i++) {
                slots[i] = restored[i];
                if (slots[i] != null) saveSlot(i);
                else slotFile(i).delete();
            }
            if (settings[0] != null) {
                Sound.musicOn = !settings[0].contains("music=false");
                Sound.sfxOn = !settings[0].contains("sfx=false");
                vibrateOn = !settings[0].contains("vibrate=false");
                for (int q = 0; q <= 2; q++)
                    if (settings[0].contains("graphics=" + q)) graphicsQuality = q;
                Assets.setQuality(graphicsQuality);
                if (settings[0].contains("premium=1")) premiumGold = true;
                persistSettings();
            }
            boolean gold = premiumGold;
            for (Profile p : slots) if (p != null && p.premiumGold) gold = true;
            setPremiumGold(gold, true);
            profile = null;
            screen = S_SLOTS;
            invalidate();
        }

        void toast(String m) {
            toastMsg = m;
            toastUntil = System.currentTimeMillis() + 3500;
            invalidate(); // sekaligus menjadwalkan penghapusan toast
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
                    .putBoolean("vibrate", vibrateOn)
                    .putInt("graphics", graphicsQuality)
                    .putBoolean("premiumGold", premiumGold)
                    .putString("lastCrash", lastCrashSummary).apply();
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
            frameScheduled = false;
            for (Bitmap b : staticLayers.values())
                if (!b.isRecycled()) b.recycle();
            staticLayers.clear();
            for (Bitmap b : charComposites.values())
                if (!b.isRecycled()) b.recycle();
            charComposites.clear();
            if (renderSurface != null) { renderSurface.recycle(); renderSurface = null; }
        }

        boolean handleBack() {
            switch (screen) {
                case S_CREATE: screen = S_SLOTS; break;
                case S_PANEL:
                    if (panel.equals("aturjurus")) closeLoadout();
                    else screen = S_VILLAGE;
                    break;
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
            float x = GraphicsQuality.touchDesignX(e.getX(), getWidth(), getHeight());
            float y = GraphicsQuality.touchDesignY(e.getY(), getWidth(), getHeight());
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
                boolean wasDragged = dragged;
                dragStartY = -1;
                dragged = false;
                if (wasDragged) invalidate(); // muat ikon placeholder
                return true;
            }
            return true;
        }

        void onButton(String id) {
            try {
                handleButton(id);
                rowsCache = null; // keadaan berubah: baris panel dibangun ulang sekali
            } catch (Exception e) {
                toast("Terjadi kesalahan kecil, game tetap berjalan.");
            }
        }

        void openPanel(String name) {
            rowsCache = null;
            if (profile != null) {
                int today = Team.todayKey();
                Saga.refreshScratch(profile, today);
                Saga.refreshDailyTask(profile, today);
                Saga.refreshHunt(profile, today);
                Saga.refreshClan(profile, today);
                Saga.refreshLeague(profile, today);
                if (profile.claimTraining(System.currentTimeMillis())) {
                    saveCurrent();
                    toast("Latihan selesai! Jurus baru sudah dipelajari.");
                }
            }
            panel = name; panelScroll = 0; panelArg = -1;
            previewKind = -1; previewId = -1;
            if (name.equals("toko")) selItemId = 10;
            if (name.equals("tas") && profile != null) {
                selItemId = profile.equipped[0] >= 0 ? profile.equipped[0] : 0;
            }
            if (name.equals("akademi") && profile != null) {
                academyTab = 0;
                academyElem = profile.element;
                academyPage = 0;
                panelArg = profile.element * 4;
            }
            if (name.equals("event")) panelArg = Event.FIRST_SKILL_ID;
            if (name.equals("aturjurus") && profile != null) {
                loadoutSlotSel = Math.max(0, profile.firstEmptyLoadoutSlot());
                panelArg = profile.loadout[loadoutSlotSel] >= 0
                        ? profile.loadout[loadoutSlotSel]
                        : profile.ownedBattleSkills().isEmpty() ? -1
                                : profile.ownedBattleSkills().get(0);
            }
            screen = S_PANEL;
        }

        /** Buka Atur Jurus mengingat layar asal (desa/panel mode/lobi PvP). */
        void openLoadout() {
            loadoutReturnPvp = screen == S_PVP;
            loadoutReturnPanel = screen == S_PANEL ? panel : "";
            openPanel("aturjurus");
        }

        void closeLoadout() {
            previewKind = -1; previewId = -1;
            if (loadoutReturnPvp) {
                loadoutReturnPvp = false;
                screen = S_PVP;
            } else if (!loadoutReturnPanel.isEmpty()) {
                panel = loadoutReturnPanel;
                loadoutReturnPanel = "";
                panelScroll = 0;
                screen = S_PANEL;
            } else {
                screen = S_VILLAGE;
            }
        }

        /** Simpan loadout + beri tahu sesi PvP bila sedang di lobi. */
        void loadoutChanged(String msg) {
            saveCurrent();
            if (session != null) session.refreshLoadout();
            if (msg != null) toast(msg);
        }

        void handleButton(String id) {
            if (id.startsWith("slot:")) {
                selSlot = Math.max(0, Math.min(slots.length - 1,
                        Integer.parseInt(id.substring(5))));
                return;
            }
            if (id.equals("premiumLocked")) {
                toast("Slot 4-6 perlu Profil Emas Desa. Masuk karakter, buka Profil > Profil Emas.");
                return;
            }
            if (id.equals("create")) {
                if (!Premium.slotUnlocked(selSlot, premiumGold)) {
                    toast("Slot ini terkunci: perlu Profil Emas Desa.");
                    return;
                }
                screen = S_CREATE; return;
            }
            if (id.equals("play")) {
                if (!Premium.slotUnlocked(selSlot, premiumGold)) {
                    toast("Karakter slot ini aman tersimpan, tetapi perlu Profil Emas Desa untuk dimainkan.");
                    return;
                }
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
                p.premiumGold = premiumGold;
                slots[selSlot] = p;
                profile = p;
                saveSlot(selSlot);
                screen = S_VILLAGE;
                toast("Karakter " + p.name + " dibuat. Selamat berlatih!");
                Sound.sfx(4);
                return;
            }
            if (id.equals("openLoadout")) { openLoadout(); return; }
            if (id.equals("loadoutBack")) { closeLoadout(); return; }
            if (id.startsWith("loadoutSlot:")) {
                loadoutSlotSel = Integer.parseInt(id.substring(12));
                int cur = profile.loadout[loadoutSlotSel];
                if (cur >= 0) panelArg = cur;
                return;
            }
            if (id.startsWith("loadoutPick:")) {
                int skillId = Integer.parseInt(id.substring(12));
                panelArg = skillId;
                if (profile.setLoadoutSkill(loadoutSlotSel, skillId)) {
                    Sound.sfx(6); buzz(25);
                    loadoutChanged(GameData.skill(skillId).name
                            + " terpasang di Slot " + (loadoutSlotSel + 1) + ".");
                    int next = profile.firstEmptyLoadoutSlot();
                    if (next >= 0) loadoutSlotSel = next;
                } else toast("Jurus itu belum dimiliki.");
                return;
            }
            if (id.startsWith("loadoutDetail:")) {
                panelArg = Integer.parseInt(id.substring(14));
                previewKind = -1; previewId = -1;
                return;
            }
            if (id.equals("loadoutEquip")) {
                if (profile.setLoadoutSkill(loadoutSlotSel, panelArg)) {
                    Sound.sfx(6); buzz(25);
                    loadoutChanged(GameData.skill(panelArg).name
                            + " terpasang di Slot " + (loadoutSlotSel + 1) + ".");
                    int next = profile.firstEmptyLoadoutSlot();
                    if (next >= 0) loadoutSlotSel = next;
                } else toast("Jurus itu belum dimiliki.");
                return;
            }
            if (id.startsWith("loadoutEquipSkill:")) {
                int skillId = Integer.parseInt(id.substring(18));
                int slot = profile.equipSkillToLoadout(skillId);
                if (slot >= 0) {
                    Sound.sfx(6); buzz(25);
                    loadoutChanged(GameData.skill(skillId).name
                            + " dipasang ke pertarungan (Slot " + (slot + 1) + ").");
                } else if (profile.loadoutContains(skillId)) {
                    toast("Jurus itu sudah terpasang di Slot "
                            + (profile.loadoutSlotOf(skillId) + 1) + ".");
                } else toast("8 slot jurus penuh. Atur di menu Atur Jurus.");
                return;
            }
            if (id.equals("loadoutClear")) {
                profile.clearLoadoutSlot(loadoutSlotSel);
                loadoutChanged("Slot " + (loadoutSlotSel + 1) + " dikosongkan.");
                return;
            }
            if (id.equals("loadoutAuto")) {
                profile.autoFillLoadout();
                Sound.sfx(6);
                loadoutChanged("8 slot diisi jurus terkuat yang kamu miliki.");
                return;
            }
            if (id.startsWith("building:")) { openPanel(id.substring(9)); return; }
            if (id.equals("toVillage")) {
                if (panel.equals("aturjurus")) closeLoadout();
                else screen = S_VILLAGE;
                return;
            }
            if (id.equals("scrollUp")) { panelScroll = Math.max(0, panelScroll - 320); return; }
            if (id.equals("scrollDown")) { panelScroll += 320; return; }
            if (id.startsWith("mission:")) {
                // Pilih Easy/Hard dulu sebelum misi dimulai.
                pendingMissionId = Integer.parseInt(id.substring(8));
                pendingExam = -1;
                panel = "mode"; panelScroll = 0;
                return;
            }
            if (id.startsWith("exam:")) {
                pendingExam = Integer.parseInt(id.substring(5));
                pendingMissionId = -1;
                panel = "mode"; panelScroll = 0;
                return;
            }
            if (id.startsWith("startMode:")) {
                int diff = Integer.parseInt(id.substring(10));
                if (pendingExam >= 0) startExam(pendingExam, diff);
                else if (pendingMissionId >= 0)
                    startMission(GameData.MISSIONS.get(pendingMissionId), diff);
                return;
            }
            if (id.equals("backMisi")) { openPanel("misi"); return; }
            if (id.startsWith("skillDetail:")) {
                panel = "jurus"; panelArg = Integer.parseInt(id.substring(12)); panelScroll = 0;
                return;
            }
            if (id.startsWith("academyTab:")) {
                academyTab = Integer.parseInt(id.substring(11));
                panelScroll = 0;
                previewKind = -1; previewId = -1;
                if (academyTab == 3) {
                    panelArg = -1;
                    for (int sid = Event.FIRST_SKILL_ID; sid <= Event.LAST_SKILL_ID; sid++)
                        if (profile.skillLevel(sid) > 0) { panelArg = sid; break; }
                } else {
                    panelArg = profile.element * 4;
                }
                return;
            }
            if (id.equals("eventBuy")) { confirmEventBuy(panelArg); return; }
            if (id.equals("eventUpgrade")) { confirmEventUpgrade(panelArg); return; }
            if (id.equals("eventToAcademy")) {
                int chosen = Event.isEventSkill(panelArg)
                        ? panelArg : Event.FIRST_SKILL_ID;
                openPanel("akademi");
                academyTab = 3;
                panelArg = chosen;
                if (profile.skillLevel(panelArg) <= 0) {
                    panelArg = -1;
                    for (int sid = Event.FIRST_SKILL_ID; sid <= Event.LAST_SKILL_ID; sid++)
                        if (profile.skillLevel(sid) > 0) { panelArg = sid; break; }
                }
                return;
            }

            if (id.startsWith("academyElem:")) {
                academyElem = Integer.parseInt(id.substring(12));
                academyPage = 0;
                skillListCache = null;
                invalidate();
                return;
            }
            if (id.equals("academyPrev") || id.equals("academyNext")) {
                academyPage += id.equals("academyNext") ? 1 : -1;
                if (academyPage < 0) academyPage = 0;
                invalidate();
                return;
            }
            if (id.equals("academyResetLoadout")) {
                for (int i = 0; i < Profile.LOADOUT_SLOTS; i++) profile.loadout[i] = -1;
                saveCurrent();
                toast("Slot jurus pertarungan dikosongkan. Pasang lagi lewat tombol Pasang.");
                invalidate();
                return;
            }
            if (id.equals("premiumBuy")) {
                if (premiumGold) toast("Profil Emas Desa sudah aktif permanen.");
                else if (profile == null) toast("Masuk karakter dulu untuk membeli Profil Emas.");
                else if (profile.token < Premium.PRICE_TOKEN)
                    toast("Token kurang: Profil Emas Desa butuh "
                            + DevCheat.fmt(Premium.PRICE_TOKEN) + " token (kamu "
                            + DevCheat.fmt(profile.token) + ").");
                else new AlertDialog.Builder(act)
                        .setTitle("Beli Profil Emas Desa?")
                        .setMessage("Sekali bayar " + DevCheat.fmt(Premium.PRICE_TOKEN)
                                + " token, permanen untuk data permainan ini. "
                                + "Tanpa iklan dan tanpa uang asli.")
                        .setPositiveButton("Beli", (d, w) -> {
                            if (Premium.buyGold(profile)) {
                                setPremiumGold(true, true);
                                saveCurrent(); Sound.sfx(4);
                                toast("Profil Emas Desa aktif! 6 slot karakter terbuka.");
                            } else toast("Token tidak cukup.");
                            invalidate();
                        })
                        .setNegativeButton("Batal", null).show();
                invalidate();
                return;
            }
            if (id.equals("premiumDaily")) {
                int today = Team.todayKey();
                if (!premiumGold) toast("Bonus harian khusus Profil Emas Desa.");
                else if (Premium.claimDailyToken(profile, today)) {
                    saveCurrent(); Sound.sfx(6);
                    toast("Bonus Emas harian diklaim: +" + Premium.DAILY_TOKEN + " token.");
                } else toast("Bonus Emas hari ini sudah diklaim. Kembali besok.");
                invalidate();
                return;
            }
            if (id.equals("missionGoldDaily")) {
                if (!premiumGold) {
                    toast("Misi Emas Harian khusus Profil Emas Desa.");
                    openPanel("premium");
                } else startGoldDailyMission();
                return;
            }
            if (id.equals("renameProfile")) {
                int cost = Premium.renameCost(premiumGold);
                askText("Ganti nama (" + (cost == 0 ? "gratis Emas" : cost + " emas") + ")",
                        profile.name, name -> {
                            if (profile.rename(name)) {
                                saveCurrent();
                                toast("Nama sekarang " + profile.name + ".");
                            } else toast("Emas kurang untuk ganti nama (" + cost + ").");
                        });
                return;
            }
            if (id.equals("restyleProfile")) {
                int[] hairs = {0xFF263238, 0xFF4E342E, 0xFFB71C1C, 0xFF6A1B9A, 0xFF1565C0, 0xFFF9A825};
                int[] outfits = {0xFF1565C0, 0xFFC62828, 0xFF2E7D32, 0xFF6A1B9A, 0xFFEF6C00, 0xFF263238};
                int[] bands = {0xFFC62828, 0xFF1565C0, 0xFF2E7D32, 0xFFFFD54F, 0xFF6A1B9A, 0xFF212121};
                int idx = 0;
                for (int i = 0; i < hairs.length; i++)
                    if (hairs[i] == profile.hairColor) idx = i;
                int next = (idx + 1) % hairs.length;
                int cost = Premium.styleCost(premiumGold);
                if (profile.restyle(hairs[next], outfits[next], bands[next])) {
                    clearRenderCaches(); saveCurrent(); Sound.sfx(6);
                    toast("Gaya diganti" + (cost == 0 ? " gratis (Emas)." : " (-" + cost + " emas)."));
                } else toast("Emas kurang untuk ganti gaya (" + cost + ").");
                invalidate();
                return;
            }
            if (id.startsWith("extraElem:")) {
                int el = Integer.parseInt(id.substring(10));
                if (profile.chooseExtraElement(el)) {
                    saveCurrent();
                    toast("Elemen tambahan: " + GameData.ELEMENTS[el]
                            + ". Jurusnya bisa dipelajari di Akademi.");
                } else toast(premiumGold
                        ? "Sudah 3 elemen (maksimum Emas)."
                        : "Profil Perak maks 2 elemen. Emas boleh 3 elemen.");
                invalidate();
                return;
            }
            if (id.equals("crashClear")) {
                lastCrashSummary = "";
                persistSettings();
                toast("Catatan crash terakhir dihapus.");
                invalidate();
                return;
            }
            if (id.startsWith("elemPlus:") || id.startsWith("elemMinus:")) {
                int el = Integer.parseInt(id.substring(id.indexOf(':') + 1));
                boolean ok = id.startsWith("elemPlus:")
                        ? profile.addElemPoint(el) : profile.removeElemPoint(el);
                if (ok) saveCurrent();
                else toast(id.startsWith("elemPlus:")
                        ? "Poin tersisa habis atau elemen ini sudah maksimum 50."
                        : "Belum ada poin di elemen ini.");
                invalidate();
                return;
            }
            if (id.equals("elemReset")) {
                if (profile.elemPointsSpent() <= 0) {
                    toast("Belum ada poin elemen yang dialokasikan.");
                } else if (profile.resetElemPoints()) {
                    saveCurrent();
                    toast(premiumGold ? "Poin elemen direset gratis (Profil Emas)."
                            : "Poin elemen direset (-" + Profile.ELEM_RESET_COST + " emas).");
                } else {
                    toast("Emas kurang: Reset Poin butuh " + Profile.ELEM_RESET_COST + " emas.");
                }
                invalidate();
                return;
            }
            if (id.startsWith("selCompanion:")) {
                selCompanion = Integer.parseInt(id.substring(13));
                invalidate();
                return;
            }
            if (id.startsWith("teamSlot:")) {
                teamSlotSel = Integer.parseInt(id.substring(9));
                invalidate();
                return;
            }
            if (id.startsWith("recruit:")) {
                int cid = Integer.parseInt(id.substring(8));
                Team.Companion comp = Team.companion(cid);
                int today = Team.todayKey();
                if (comp != null && !profile.companionOwned(cid)
                        && !V29.teamChangeAllowed(profile, today)) {
                    toast("Batas harian Profil Perak: rekrut/ganti rekan "
                            + "maks 1x per hari. Tim yang terpasang tetap "
                            + "bisa bertarung; coba besok atau pakai "
                            + "Profil Emas (bebas).");
                } else if (comp != null
                        && profile.recruitCompanion(cid, today)) {
                    int free = profile.teamIds[0] < 0 ? 0
                            : profile.teamIds[1] < 0 ? 1 : -1;
                    if (free >= 0)
                        profile.setTeamCompanion(free, cid, today);
                    saveCurrent();
                    toast(comp.name + " bergabung dengan timmu!");
                } else {
                    toast("Emas kurang untuk merekrut rekan ini.");
                }
                invalidate();
                return;
            }
            if (id.startsWith("teamSet:")) {
                int cid = Integer.parseInt(id.substring(8));
                int today = Team.todayKey();
                if (profile.setTeamCompanion(teamSlotSel, cid, today)) {
                    saveCurrent();
                    toast(Team.companion(cid).name + " masuk slot tim "
                            + (teamSlotSel + 1) + ".");
                } else {
                    toast("Batas harian Profil Perak: ganti rekan maks "
                            + "1x per hari. Tim terpasang tetap bisa "
                            + "bertarung; coba besok atau Profil Emas.");
                }
                invalidate();
                return;
            }
            if (id.equals("teamClear")) {
                profile.clearTeamSlot(teamSlotSel);
                saveCurrent();
                toast("Slot tim " + (teamSlotSel + 1) + " dikosongkan.");
                invalidate();
                return;
            }
            if (id.startsWith("missionTier:")) {
                startTierMission(Integer.parseInt(id.substring(12)));
                return;
            }
            if (id.equals("missionDaily")) { startDailyMission(); return; }
            if (id.equals("missionTraining")) { startTrainingPoints(); return; }
            if (id.equals("autoToggle")) {
                if (battleMode == 3) {
                    toast("Otomatis tidak dipakai di PvP.");
                } else {
                    autoBattle = !autoBattle;
                    toast(autoBattle ? "Otomatis NYALA: jurus dipilih sendiri."
                            : "Otomatis mati.");
                    if (autoBattle) scheduleAutoStep();
                }
                invalidate();
                return;
            }
            if (id.equals("learnSkill")) {
                GameData.Skill s = GameData.skill(panelArg);
                if (s == null) return;
                if (s.event) {
                    if (profile.skillLevel(s.id) > 0) confirmEventUpgrade(s.id);
                    else openPanel("event");
                    return;
                }
                if (profile.learnOrUpgrade(panelArg)) {
                    saveCurrent(); Sound.sfx(6);
                    if (profile.pendingSkill == panelArg)
                        toast(s.name + " mulai dilatih "
                                + Saga.trainingMinutes(s) + " menit. "
                                + "Profil Emas belajar instan; atau percepat dengan token.");
                    else
                        toast(s.name + " sekarang level "
                                + profile.skillLevel(panelArg) + ".");
                } else {
                    int req = Profile.skillReqLevel(s, profile.skillLevel(panelArg) + 1);
                    toast(s.exclusive && profile.skillLevel(panelArg) <= 0
                            ? "Jurus eksklusif: hanya dari hadiah ujian/misi Hard."
                            : profile.level < req ? "Butuh level karakter " + req + "." :
                            profile.skillLevel(panelArg) >= Profile.MAX_SKILL_LEVEL
                                    ? "Sudah level maksimum Lv.10."
                                    : s.element >= 0 && !profile.elementAllowed(s.element)
                                            ? (premiumGold
                                                    ? "Sudah 3 elemen (maksimum Emas)."
                                                    : "Profil Perak maks 2 elemen; Profil Emas boleh 3.")
                                            : s.category == GameData.CAT_KINJUTSU
                                                    ? "Token/material Jurus Terlarang kurang."
                                                    : profile.pendingSkill >= 0
                                                            && profile.skillLevel(panelArg) == 0
                                                            ? "Satu jurus sedang dilatih. Selesaikan/percepat dulu."
                                                            : "Emas tidak cukup.");
                }
                return;
            }
            if (id.equals("previewSkill")) { startTraining(panelArg); return; }
            if (id.startsWith("tab:")) { shopTab = Integer.parseInt(id.substring(4)); panelScroll = 0; return; }
            if (id.startsWith("cardItem:")) { selItemId = Integer.parseInt(id.substring(9)); previewKind = -1; return; }
            if (id.startsWith("cardSkill:")) { panelArg = Integer.parseInt(id.substring(10)); previewKind = -1; return; }
            if (id.startsWith("previewWeapon:")) {
                previewKind = 1; previewId = Integer.parseInt(id.substring(14));
                previewStart = System.currentTimeMillis(); Sound.sfx(2); return;
            }
            if (id.startsWith("previewSkillAnim:")) {
                previewKind = 0; previewId = Integer.parseInt(id.substring(17));
                previewStart = System.currentTimeMillis(); Sound.sfx(2); return;
            }
            if (id.equals("stopPreview")) { previewKind = -1; previewId = -1; return; }
            if (id.startsWith("unequip:")) {
                int slot = Integer.parseInt(id.substring(8));
                boolean ok = slot == 6 ? profile.unequipBack()
                        : profile.unequipItem(slot);
                if (ok) { saveCurrent(); toast(GameData.SLOTS[slot] + " dilepas."); }
                return;
            }
            if (id.startsWith("buy:")) {
                int itemId = Integer.parseInt(id.substring(4));
                GameData.Item buyIt = GameData.item(itemId);
                if (buyIt != null && !buyIt.consumable() && profile.itemCount(itemId) > 0) {
                    toast("Perlengkapan itu sudah kamu miliki.");
                } else if (profile.buyItem(itemId)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(GameData.item(itemId).name + " dibeli.");
                } else toast(buyIt != null && profile.consumableFull(itemId)
                        ? "Tas penuh: maks " + Premium.consumableCap(premiumGold)
                                + " per jenis ramuan (" + profile.profileTierName() + ")."
                        : "Emas/token tidak cukup.");
                return;
            }
            if (id.startsWith("equip:")) {
                int itemId = Integer.parseInt(id.substring(6));
                if (profile.equipItem(itemId)) { saveCurrent(); toast(GameData.item(itemId).name + " dipakai."); }
                else {
                    GameData.Item eq = GameData.item(itemId);
                    toast(eq != null && profile.level < eq.reqLevel
                            ? eq.name + " butuh Lv." + eq.reqLevel + " (kamu Lv." + profile.level + ")."
                            : "Belum dimiliki.");
                }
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
                int cost = 200 + cur * 180 + cur * cur * 40; // naik sampai +30 (v2.5.0)
                if (cur >= DevCheat.FORGE_MAX) toast("Sudah tingkat maksimum.");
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
            if (id.startsWith("cardPet:")) { selPetId = Integer.parseInt(id.substring(8)); return; }
            if (id.startsWith("petBuy:")) {
                int petId = Integer.parseInt(id.substring(7));
                if (profile.petOwned(petId)) toast(GameData.PETS[petId].name + " sudah dimiliki.");
                else if (profile.buyPet(petId)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(GameData.PETS[petId].name + " dibeli! Ketuk Jadikan Pendamping.");
                } else toast("Emas/token tidak cukup untuk hewan itu.");
                return;
            }
            if (id.equals("petShopGo")) { shopTab = 5; openPanel("toko"); return; }
            if (id.equals("petBattleInfo")) {
                toast(profile.petId >= 0
                        ? GameData.PETS[profile.petId].name + " Lv." + profile.petLevel
                                + " ikut menyerang setelah serangan/jurusmu (65%)."
                        : "Beli hewan di Toko tab Hewan, lalu jadikan pendamping.");
                return;
            }
            if (id.equals("petShopHint")) {
                toast("Belum punya pendamping. Beli hewan di Toko tab Hewan.");
                return;
            }
            if (id.equals("goldPill")) {
                toast("Emas: " + DevCheat.fmt(profile.gold) + " — untuk beli perlengkapan, jurus, hewan.");
                return;
            }
            if (id.equals("tokenPill")) {
                toast("Token: " + DevCheat.fmt(profile.token) + " — untuk barang langka dan jurus event.");
                return;
            }
            if (id.startsWith("graphics:")) {
                graphicsQuality = GraphicsQuality.sanitize(
                        Integer.parseInt(id.substring(9)));
                Assets.setQuality(graphicsQuality); // cache dibersihkan, langsung berlaku
                clearRenderCaches(); // lapisan statis + karakter terakit dibangun ulang
                persistSettings();
                toast("Grafik " + GraphicsQuality.NAMES[graphicsQuality] + " aktif.");
                invalidate();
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
                if (cheatId == DevCheat.PREMIUM_GOLD)
                    setPremiumGold(profile.premiumGold, true);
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
            // ---- v2.8.0 ----
            if (id.startsWith("talentChoose:")) {
                int path = Integer.parseInt(id.substring(13));
                if (Saga.chooseTalent(profile, path)) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Talenta Utama: " + Saga.TALENTS[path].name + "!");
                } else toast("Talenta terkunci atau sudah dipilih.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("secretChoose:")) {
                int path = Integer.parseInt(id.substring(13));
                if (Saga.chooseSecret(profile, path)) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Talenta Rahasia: " + Saga.SECRETS[path].name + "!");
                } else toast("Talenta Rahasia terkunci (Lv.50) atau sudah dipilih.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("secret2Choose:")) {
                int path = Integer.parseInt(id.substring(14));
                if (Saga.chooseSecret2(profile, path)) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Talenta Rahasia Kedua: " + Saga.SECRETS[path].name + "!");
                } else toast("Rahasia kedua butuh Lv." + Saga.SECRET2_UNLOCK_LEVEL
                        + ", rahasia pertama dipilih, dan jalur berbeda.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("talentUp:")) {
                String[] pp = id.split(":");
                int which = Integer.parseInt(pp[1]);
                int node = Integer.parseInt(pp[2]);
                if (Saga.upgradeTalentNodeKind(profile, which, node)) {
                    saveCurrent(); Sound.sfx(6);
                    Saga.Path path = which == 0
                            ? Saga.TALENTS[profile.talentPath]
                            : Saga.SECRETS[which == 1
                                    ? profile.secretPath
                                    : profile.secret2Path];
                    toast(path.nodes[node].name + " naik tingkat!");
                } else toast("Poin Talenta kurang atau syarat simpul belum terpenuhi.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("talentReset")) {
                if (Saga.resetTalent(profile)) {
                    saveCurrent(); toast("Talenta direset. Pilih jalur baru.");
                } else toast("Token kurang untuk reset talenta.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("tpTraining")) { startTpTraining(); return; }
            if (id.startsWith("hunt:")) {
                startHunt(Integer.parseInt(id.substring(5))); return;
            }
            if (id.startsWith("enchant:")) {
                String[] pp = id.split(":");
                int which = Integer.parseInt(pp[1]);
                int el = Integer.parseInt(pp[2]);
                if (Saga.enchant(profile, which, el)) {
                    saveCurrent(); Sound.sfx(6);
                    toast((which == 0 ? "Senjata" : "Pelindung") + " enchant "
                            + GameData.ELEMENTS[el] + " berhasil!");
                } else toast("Emas/material kurang, atau sudah maksimum.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("scratch:")) {
                int spot = Integer.parseInt(id.substring(8));
                Saga.Prize pz = Saga.scratch(profile, spot, Team.todayKey());
                if (pz != null) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Kartu Gosok: dapat " + pz.label + "!");
                } else toast("Kartu Gosok habis.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("scratchBuy")) {
                if (Saga.buyScratchCard(profile)) {
                    saveCurrent(); toast("Kartu Gosok +1 (5 token).");
                } else toast("Token kurang atau kartu sudah 12.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("taskClaim")) {
                if (Saga.claimDailyTask(profile, Team.todayKey())) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Tugas Harian diklaim: emas, 3 token, 5 Poin Talenta!");
                } else toast("Tugas Harian belum selesai.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("achClaim:")) {
                String[] pp = id.split(":");
                if (Saga.claimAchievement(profile, Integer.parseInt(pp[1]),
                        Integer.parseInt(pp[2]))) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Hadiah prestasi diklaim!");
                } else toast("Prestasi belum tercapai.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("leagueClaim")) {
                if (Saga.claimLeague(profile, Team.todayKey())) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Hadiah Liga Arena mingguan diklaim!");
                } else toast("Poin liga belum 50 atau sudah diklaim minggu ini.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("clanBattle")) { startClanBattle(); return; }
            if (id.equals("clanQuick")) {
                boolean hadStamina = profile.clanStamina >= Saga.CLAN_BATTLE_STAMINA;
                boolean win = Saga.quickClanBattle(profile, Team.todayKey(), rng);
                if (!hadStamina) toast("Stamina klan kurang.");
                else {
                    saveCurrent(); Sound.sfx(win ? 4 : 5);
                    toast(win ? "Perang Klan Cepat MENANG! Reputasi +15."
                            : "Perang Klan Cepat kalah. Reputasi -10.");
                }
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("clanFacility:")) {
                int idx = Integer.parseInt(id.substring(13));
                if (Saga.upgradeFacility(profile, idx)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(Saga.FACILITIES[idx] + " naik ke Lv."
                            + profile.clanFacilities[idx] + "!");
                } else toast("Emas kurang atau fasilitas sudah maksimum.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("clanSeasonClaim")) {
                String msg = Saga.claimSeason(profile, Team.todayKey());
                if (msg != null) { saveCurrent(); Sound.sfx(4); toast(msg); }
                else toast("Musim klan belum selesai.");
                rowsCache = null; invalidate(); return;
            }
            if (id.startsWith("petVilla:")) {
                int petId = Integer.parseInt(id.substring(9));
                int before = profile.petLevels[petId];
                if (Saga.villaTrain(profile, petId)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(GameData.PETS[petId].name + " dilatih di Villa"
                            + (profile.petLevels[petId] > before
                                    ? ", naik ke Lv." + profile.petLevels[petId] + "!"
                                    : "."));
                } else toast(profile.petId == petId
                        ? "Pendamping naik level dari pertarungan, bukan Villa."
                        : "Emas kurang atau hewan belum dimiliki.");
                invalidate(); return;
            }
            if (id.startsWith("petBranch:")) {
                int petId = Integer.parseInt(id.substring(10));
                int next = (profile.petBranches[petId] + 1) % 3;
                if (Saga.choosePetBranch(profile, petId, next)) {
                    saveCurrent(); Sound.sfx(6);
                    toast(GameData.PETS[petId].name + " cabang "
                            + Saga.PET_BRANCHES[next] + ".");
                } else toast("Cabang hewan terbuka di Lv.20 hewan (sekarang Lv."
                        + profile.petLevels[petId] + ").");
                invalidate(); return;
            }
            if (id.equals("trainingSpeed")) {
                if (profile.speedUpTraining(System.currentTimeMillis())) {
                    saveCurrent(); Sound.sfx(4);
                    toast("Latihan dipercepat, jurus dipelajari!");
                } else toast("Token kurang untuk mempercepat latihan.");
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("trainingCancel")) {
                if (profile.cancelTraining()) {
                    saveCurrent(); toast("Latihan dibatalkan, separuh emas kembali.");
                }
                rowsCache = null; invalidate(); return;
            }
            if (id.equals("selTalent")) {
                // Ketuk berulang: putar pilihan jurus aktif talenta.
                int[] opts = talentActionOptions();
                if (opts.length == 0) {
                    toast(profile.talentPath < 0
                            ? "Pilih Talenta dulu di Markas > Talenta (Lv.40+Jounin)."
                            : "Belum ada simpul aktif talenta yang dipelajari.");
                    return;
                }
                int cur = selActionType == Battle.ACT_TALENT ? selActionArg : -1;
                int next = opts[0];
                for (int i = 0; i < opts.length; i++)
                    if (opts[i] == cur) next = opts[(i + 1) % opts.length];
                selActionType = Battle.ACT_TALENT;
                selActionArg = next;
                invalidate(); return;
            }
            if (id.equals("selSage")) {
                selActionType = Battle.ACT_SAGE;
                selActionArg = -1;
                invalidate(); return;
            }
            // ---- v2.9.0: Toko Gaya ----
            if (id.startsWith("styleTab:")) {
                styleTab = Integer.parseInt(id.substring(9));
                panelScroll = 0; invalidate(); return;
            }
            if (id.startsWith("styleBuy:")) {
                int sid = Integer.parseInt(id.substring(9));
                V29.StyleItem st = V29.style(sid);
                if (st == null) return;
                if (V29.styleOwned(profile, sid)) {
                    if (V29.equipStyle(profile, sid)) {
                        clearRenderCaches(); saveCurrent(); Sound.sfx(6);
                        toast(st.name + " dipakai.");
                    }
                } else if (V29.buyStyle(profile, sid)) {
                    clearRenderCaches(); saveCurrent(); Sound.sfx(4);
                    toast(st.name + " dibeli dan langsung dipakai!");
                } else {
                    toast("Belum cukup: " + V29.stylePriceText(profile, st)
                            + " (emas " + DevCheat.fmt(profile.gold)
                            + ", token " + DevCheat.fmt(profile.token) + ")."
                            + (premiumGold ? "" : " Profil Emas diskon 50%/"
                                    + "gratis sebagian."));
                }
                invalidate(); return;
            }
            if (id.equals("styleAccOff")) {
                V29.unequipAccessory(profile);
                clearRenderCaches(); saveCurrent();
                toast("Aksesori dilepas.");
                invalidate(); return;
            }
            // ---- v2.9.0: Fusi hewan di Villa ----
            if (id.startsWith("fusionPick:")) {
                int petId = Integer.parseInt(id.substring(11));
                if (fusionSelA == petId) fusionSelA = -1;
                else if (fusionSelB == petId) fusionSelB = -1;
                else if (fusionSelA < 0) fusionSelA = petId;
                else if (fusionSelB < 0) fusionSelB = petId;
                else fusionSelB = petId;
                invalidate(); return;
            }
            if (id.equals("fusionGo")) { confirmFusion(); return; }
            // ---- v2.9.0: Ganti Gear + target tim ----
            if (id.equals("gearOverlay")) {
                if (battle != null && battleMode == 3 && session != null
                        && !session.peerSupportsV29()) {
                    battleNote = "Ganti Gear terkunci melawan versi lama. "
                            + "Minta lawan memperbarui ke v2.9.0.";
                } else if (battle != null
                        && battle.f[battleMode == 3 ? myPvpIndex : 0]
                                .gearSwapUsed) {
                    battleNote = "Ganti Gear sudah dipakai 1x di "
                            + "pertarungan ini.";
                } else {
                    gearOverlayOpen = true; gearOverlayScroll = 0;
                }
                invalidate(); return;
            }
            if (id.equals("gearClose")) {
                gearOverlayOpen = false; invalidate(); return;
            }
            if (id.equals("gearScrollUp")) {
                gearOverlayScroll = Math.max(0, gearOverlayScroll - 300);
                invalidate(); return;
            }
            if (id.equals("gearScrollDown")) {
                gearOverlayScroll += 300; invalidate(); return;
            }
            if (id.startsWith("gearPick:")) {
                selActionType = Battle.ACT_GEAR;
                selActionArg = Integer.parseInt(id.substring(9));
                gearOverlayOpen = false;
                invalidate(); return;
            }
            if (id.startsWith("selTarget:")) {
                selTarget = Integer.parseInt(id.substring(10));
                Battle.Fighter foe = targetFighter();
                battleNote = foe == null
                        ? "Target: pemain utama lawan."
                        : "Target: " + foe.name + " (rekan lawan).";
                invalidate(); return;
            }
            // ---- v2.9.0: mode tim + Bluetooth PvP ----
            if (id.startsWith("pvpMode:")) {
                int mode = Integer.parseInt(id.substring(8));
                if (session != null && !iAmHost) {
                    pvpStatus = "Mode tim ditentukan pembuat ruangan (host). "
                            + "Mode sekarang: "
                            + V29.teamModeName(session.teamMode()) + ".";
                } else {
                    pvpTeamMode = V29.sanitizeTeamMode(mode);
                    if (session != null && iAmHost)
                        session.setTeamMode(pvpTeamMode);
                    pvpStatus = "Mode " + V29.teamModeName(pvpTeamMode)
                            + (pvpTeamMode > 1
                                    ? ": kamu + " + (pvpTeamMode - 1)
                                            + " rekan AI dari timmu. "
                                            + "Lawan harus v2.9.0."
                                    : ": duel biasa.");
                }
                invalidate(); return;
            }
            if (id.equals("btHost")) { startBluetoothHost(); return; }
            if (id.equals("btSearch")) { searchBluetooth(); return; }
            if (id.equals("btVisible")) {
                try { act.startActivity(BtPvp.discoverableIntent()); }
                catch (Exception e) {
                    pvpStatus = "Tidak bisa meminta terlihat. Nyalakan "
                            + "Bluetooth dan izinkan perangkat terdekat.";
                }
                invalidate(); return;
            }
            if (id.startsWith("btJoin:")) {
                int idx = Integer.parseInt(id.substring(7));
                if (idx >= 0 && idx < btDevices.size()) {
                    BtPvp.DeviceInfo d = btDevices.get(idx);
                    askText("Kode ruangan " + d.name, "",
                            code -> joinBluetooth(d.address, code.trim()));
                }
                return;
            }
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

        long todayEpochDay() {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            return Event.epochDay(cal.get(java.util.Calendar.YEAR),
                    cal.get(java.util.Calendar.MONTH) + 1,
                    cal.get(java.util.Calendar.DAY_OF_MONTH));
        }

        Event.Status eventStatus() {
            return Event.status(todayEpochDay(), profile != null && profile.eventForceOpen);
        }

        String eventCountdownText() {
            Event.Status st = eventStatus();
            java.util.Calendar now = java.util.Calendar.getInstance();
            java.util.Calendar midnight = (java.util.Calendar) now.clone();
            midnight.set(java.util.Calendar.HOUR_OF_DAY, 0);
            midnight.set(java.util.Calendar.MINUTE, 0);
            midnight.set(java.util.Calendar.SECOND, 0);
            midnight.set(java.util.Calendar.MILLISECOND, 0);
            midnight.add(java.util.Calendar.DAY_OF_MONTH, 1);
            long ms = Math.max(0, midnight.getTimeInMillis() - now.getTimeInMillis());
            long hours = ms / 3600000L;
            long minutes = (ms % 3600000L) / 60000L;
            int days = st.daysIncludingToday(todayEpochDay());
            if (st.forced)
                return "DIPAKSA BUKA oleh cheat developer (tersimpan)";
            if (st.open)
                return "BUKA — tutup dalam " + days + " hari ("
                        + Event.dateText(st.nextChangeEpochDay) + "), hari ini sisa "
                        + hours + " jam " + minutes + " menit";
            return "TUTUP — buka lagi " + Event.dateText(st.nextChangeEpochDay)
                    + " (" + days + " hari lagi), hari ini sisa "
                    + hours + " jam " + minutes + " menit";
        }

        void confirmEventBuy(int skillId) {
            GameData.Skill s = GameData.skill(skillId);
            Event.Def d = Event.def(skillId);
            if (s == null || d == null) return;
            if (profile.skillLevel(skillId) > 0) {
                toast(s.name + " sudah dimiliki Lv." + profile.skillLevel(skillId)
                        + ". Upgrade di Akademi memakai token.");
                return;
            }
            Event.Status st = eventStatus();
            if (!st.open) {
                toast(Event.NAME + " sedang tutup. Buka lagi "
                        + Event.dateText(st.nextChangeEpochDay) + ".");
                return;
            }
            if (profile.token < d.buyToken) {
                toast("Token tidak cukup: butuh " + DevCheat.fmt(d.buyToken)
                        + ", kamu punya " + DevCheat.fmt(profile.token)
                        + ". Tidak bisa memakai emas.");
                return;
            }
            new AlertDialog.Builder(act)
                    .setTitle("Beli " + s.name + "?")
                    .setMessage(d.focus + "\n" + Event.effectText(skillId, 1)
                            + "\n\nHarga: " + DevCheat.fmt(d.buyToken) + " token"
                            + "\nTokenmu: " + DevCheat.fmt(profile.token)
                            + " -> " + DevCheat.fmt(profile.token - d.buyToken)
                            + "\nHanya token, tidak bisa emas. Upgrade berikutnya "
                            + "di Akademi juga memakai token mahal.")
                    .setPositiveButton("Beli dengan Token", (dlg, w) -> {
                        String err = Event.buy(profile, skillId, todayEpochDay());
                        if (err == null) {
                            saveCurrent(); Sound.sfx(6); buzz(40);
                            toast(s.name + " Lv.1 dibeli dengan "
                                    + DevCheat.fmt(d.buyToken) + " token!");
                        } else toast(err);
                        invalidate();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        }

        void confirmEventUpgrade(int skillId) {
            GameData.Skill s = GameData.skill(skillId);
            Event.Def d = Event.def(skillId);
            if (s == null || d == null) return;
            int lv = profile.skillLevel(skillId);
            if (lv <= 0) {
                toast(s.name + " belum dimiliki. Beli dulu di Acara Terbatas.");
                openPanel("event");
                panelArg = skillId;
                return;
            }
            if (lv >= Event.MAX_SKILL_LEVEL) {
                toast(s.name + " sudah level maksimum Lv.10.");
                return;
            }
            int cost = Event.upgradeCostToken(skillId, lv);
            if (profile.token < cost) {
                toast("Token tidak cukup: butuh " + DevCheat.fmt(cost)
                        + ", kamu punya " + DevCheat.fmt(profile.token)
                        + ". Tidak bisa memakai emas.");
                return;
            }
            new AlertDialog.Builder(act)
                    .setTitle("Upgrade " + s.name + " Lv." + lv + " -> Lv." + (lv + 1) + "?")
                    .setMessage("Sekarang: " + Event.effectText(skillId, lv)
                            + "\n\nBerikutnya: " + Event.effectText(skillId, lv + 1)
                            + "\n\nBiaya: " + DevCheat.fmt(cost) + " token"
                            + "\nTokenmu: " + DevCheat.fmt(profile.token)
                            + " -> " + DevCheat.fmt(profile.token - cost)
                            + "\nHanya token, tidak bisa emas.")
                    .setPositiveButton("Upgrade dengan Token", (dlg, w) -> {
                        String err = Event.upgrade(profile, skillId);
                        if (err == null) {
                            saveCurrent(); Sound.sfx(6); buzz(40);
                            toast(s.name + " sekarang Lv."
                                    + profile.skillLevel(skillId) + "!");
                        } else toast(err);
                        invalidate();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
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
        void startMission(GameData.Mission m, int difficulty) {
            if (!profile.missionUnlocked(m.id)) { toast("Selesaikan misi sebelumnya dulu."); return; }
            curMission = m;
            curExam = -1;
            curDifficulty = difficulty;
            curEffLevel = Exam.effectiveMissionLevel(profile, m);
            battleMode = 0;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me, Battle.enemyForMission(m, curEffLevel, difficulty),
                    rng.nextLong(), true);
            battle.lastLog = m.name + " [" + Exam.difficultyName(difficulty) + "] — kalahkan "
                    + m.enemy + " Lv." + curEffLevel + "!";
            addTeamAllies();
            beginBattleUi();
        }

        void startExam(int examIndex, int difficulty) {
            Exam.Def d = Exam.def(examIndex);
            if (d == null || !Exam.examUnlocked(profile, examIndex)) {
                toast("Ujian terkunci urutan. Selesaikan ujian sebelumnya dulu; "
                        + "pangkat tidak bisa loncat.");
                return;
            }
            curMission = null;
            curExam = examIndex;
            curDifficulty = difficulty;
            curEffLevel = Exam.bossLevel(profile, examIndex);
            battleMode = 4;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me, Battle.enemyForExam(examIndex, difficulty, profile.level),
                    rng.nextLong(), true);
            battle.lastLog = "Ujian " + d.rank + " [" + Exam.difficultyName(difficulty)
                    + "] — kalahkan " + d.bossName + "!";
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
            trainingSkillId = skillId;
            if (skillId >= 0 && !me.loadoutContains(skillId)) {
                // Hanya salinan petarung latihan: jurus pratinjau bisa dicoba
                // sebelum dipasang, loadout tersimpan tidak berubah.
                int slot = 0;
                for (int i = 0; i < me.loadout.length; i++)
                    if (me.loadout[i] < 0) { slot = i; break; }
                me.loadout[slot] = skillId;
            }
            battle = new Battle(me, dummy, rng.nextLong(), true);
            battle.lastLog = "Latihan bebas. Coba jurusmu pada target!";
            beginBattleUi();
            if (skillId >= 0) {
                selActionType = Battle.ACT_SKILL;
                selActionArg = skillId;
            }
        }


        /** Rekan tim terpasang ikut bertarung di misi (v2.6.0). */
        void addTeamAllies() {
            if (battle == null || profile == null) return;
            profile.sanitizeTeam();
            for (int cid : profile.teamIds) {
                Battle.Fighter ally = Team.fighterFor(profile, cid);
                if (ally != null) battle.allies.add(ally);
            }
        }

        void startTierMission(int tier) {
            curMission = null;
            curExam = -1;
            battleMode = 5;
            battleModeSub = tier;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            int count = Team.TIER_ENEMIES[tier];
            battle = new Battle(me, Team.tierEnemy(tier, 0, profile.level, rng),
                    rng.nextLong(), true);
            for (int i = 1; i < count; i++)
                battle.foesExtra.add(Team.tierEnemy(tier, i, profile.level, rng));
            addTeamAllies();
            battle.lastLog = "Misi " + Team.TIER_NAMES[tier] + " — kalahkan "
                    + count + " musuh bersama timmu!";
            beginBattleUi();
        }

        void startDailyMission() {
            curMission = null;
            curExam = -1;
            battleMode = 6;
            battleModeSub = Team.todayKey();
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me,
                    Team.dailyEnemy(battleModeSub, profile.level),
                    rng.nextLong(), true);
            battle.foesExtra.add(Team.tierEnemy(1, 1, profile.level, rng));
            addTeamAllies();
            battle.lastLog = "Misi Harian: " + Team.dailyTaskName(battleModeSub) + "!";
            beginBattleUi();
        }

        /** Misi harian tambahan khusus Profil Emas Desa (v2.7.0). */
        void startGoldDailyMission() {
            curMission = null;
            curExam = -1;
            battleMode = 8;
            battleModeSub = Team.todayKey();
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me,
                    Team.dailyEnemy(battleModeSub + 1, profile.level),
                    rng.nextLong(), true);
            battle.f[1].name = "Penjaga Gerbang Emas";
            battle.f[1].maxHp = (int) (battle.f[1].maxHp * 1.25);
            battle.f[1].hp = battle.f[1].maxHp;
            battle.foesExtra.add(Team.tierEnemy(2, 1, profile.level, rng));
            addTeamAllies();
            battle.lastLog = "Misi Emas Harian: kalahkan Penjaga Gerbang Emas!";
            beginBattleUi();
        }

        void startTrainingPoints() {
            curMission = null;
            curExam = -1;
            battleMode = 7;
            battleModeSub = -1;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            battle = new Battle(me, Team.trainingEnemy(profile.level),
                    rng.nextLong(), true);
            addTeamAllies();
            battle.lastLog = "Latihan Poin — kalahkan boneka latihan untuk "
                    + "+1 poin elemen bonus!";
            beginBattleUi();
        }

        /** Latihan Poin Talenta v2.8.0: 3x sehari, +10 TP. */
        void startTpTraining() {
            int today = Team.todayKey();
            if (profile.tpTrainingDate != today) {
                profile.tpTrainingDate = today;
                profile.tpTrainingDone = 0;
            }
            if (profile.tpTrainingDone >= Saga.TP_TRAINING_PER_DAY) {
                toast("Latihan Poin Talenta hari ini sudah habis. Kembali besok.");
                return;
            }
            curMission = null;
            curExam = -1;
            battleMode = 11;
            battleModeSub = today;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            Battle.Fighter foe = Team.trainingEnemy(profile.level);
            foe.name = "Penjaga Latihan Talenta";
            foe.maxHp = (int) (foe.maxHp * 1.6); foe.hp = foe.maxHp;
            foe.atk = (int) (foe.atk * 1.2);
            battle = new Battle(me, foe, rng.nextLong(), true);
            addTeamAllies();
            battle.lastLog = "Latihan Poin Talenta — kalahkan penjaga untuk +"
                    + Saga.TP_TRAINING_REWARD + " Poin Talenta!";
            beginBattleUi();
        }

        /** Rumah Berburu v2.8.0: boss dunia harian + material. */
        void startHunt(int bossId) {
            int today = Team.todayKey();
            if (!Saga.huntCanStart(profile, bossId, today)) {
                toast("Boss itu tidak muncul hari ini atau lencana berburu habis.");
                return;
            }
            Saga.refreshHunt(profile, today);
            profile.huntBadgesUsed++;
            saveCurrent();
            Saga.Boss b = Saga.HUNT_BOSSES[bossId];
            curMission = null;
            curExam = -1;
            battleMode = 10;
            battleModeSub = bossId;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            GameData.Mission art = GameData.MISSIONS.get(b.missionArt);
            Battle.Fighter foe = Battle.enemyForMission(art, profile.level, Exam.HARD);
            foe.name = b.name;
            foe.element = b.element;
            foe.maxHp = (int) (foe.maxHp * b.hpMul); foe.hp = foe.maxHp;
            foe.atk = (int) (foe.atk * b.atkMul);
            foe.def = (int) (foe.def * 1.3);
            foe.dodge = Math.min(30, foe.dodge + 6);
            foe.critChance = 18;
            foe.purifyChance = 25;
            foe.elemPoints[b.element] = 30;
            foe.skillLevels.clear();
            for (int t = 0; t < 4; t++)
                foe.skillLevels.put(b.element * 4 + t, 3);
            foe.skillLevels.put(20, 3);
            if (profile.level >= 40) foe.skillLevels.put(58 + b.element, 2);
            battle = new Battle(me, foe, rng.nextLong(), true);
            addTeamAllies();
            battle.lastLog = "Rumah Berburu: " + b.name + " Lv." + profile.level
                    + "! " + b.mechanic;
            beginBattleUi();
        }

        /** Perang Klan 3v3 v2.8.0 dengan bonus fasilitas. */
        void startClanBattle() {
            int today = Team.todayKey();
            Saga.refreshClan(profile, today);
            if (profile.clanId < 0) { toast("Gabung klan dulu."); return; }
            if (profile.clanStamina < Saga.CLAN_BATTLE_STAMINA) {
                toast("Stamina klan kurang (butuh " + Saga.CLAN_BATTLE_STAMINA + ").");
                return;
            }
            profile.clanStamina -= Saga.CLAN_BATTLE_STAMINA;
            saveCurrent();
            curMission = null;
            curExam = -1;
            battleMode = 9;
            Clan.Info foeClan = Clan.CLANS[(profile.clanId + 1
                    + rng.nextInt(Clan.CLANS.length - 1)) % Clan.CLANS.length];
            battleModeSub = foeClan.id;
            Battle.Fighter me = Battle.fromProfile(profile, false);
            // Bonus fasilitas musim ini.
            me.maxHp = me.maxHp * (100 + profile.clanFacilities[1] * 10) / 100;
            me.hp = me.maxHp;
            me.maxCp = me.maxCp * (100 + profile.clanFacilities[2] * 10) / 100;
            me.cp = me.maxCp;
            me.atk = me.atk * (100 + profile.clanFacilities[3] * 8) / 100;
            battle = new Battle(me,
                    Team.tierEnemy(2, 0, profile.level, rng), rng.nextLong(), true);
            battle.f[1].name = foeClan.members[0].name + " (" + foeClan.name + ")";
            for (int i = 1; i < 3; i++) {
                Battle.Fighter e = Team.tierEnemy(2, i, profile.level, rng);
                e.name = foeClan.members[i % foeClan.members.length].name
                        + " (" + foeClan.name + ")";
                battle.foesExtra.add(e);
            }
            addTeamAllies();
            // Lengkapi tim jadi 3v3 dengan anggota klan bila rekan kurang.
            Clan.Info mine = Clan.info(profile.clanId);
            int memberIdx = 0;
            while (battle.allies.size() < 2 && mine != null
                    && memberIdx < mine.members.length) {
                Battle.Fighter ally = Team.tierEnemy(1, memberIdx,
                        profile.level, rng);
                ally.name = mine.members[memberIdx].name + " (klanmu)";
                ally.element = mine.members[memberIdx].element;
                battle.allies.add(ally);
                memberIdx++;
            }
            battle.lastLog = "Perang Klan 3v3 melawan " + foeClan.name + "!";
            beginBattleUi();
        }

        /** Argumen ACT_TALENT yang sudah dipelajari (utama + rahasia). */
        int[] talentActionOptions() {
            java.util.List<Integer> out = new ArrayList<>();
            if (profile == null) return new int[0];
            if (profile.talentPath >= 0) {
                Saga.Path path = Saga.TALENTS[profile.talentPath];
                for (int n = 0; n < path.nodes.length; n++)
                    if (path.nodes[n].active && profile.talentLevels[n] > 0)
                        out.add(n);
            }
            if (profile.secretPath >= 0) {
                Saga.Path path = Saga.SECRETS[profile.secretPath];
                for (int n = 0; n < path.nodes.length; n++)
                    if (path.nodes[n].active && profile.secretLevels[n] > 0)
                        out.add(10 + n);
            }
            if (profile.secret2Path >= 0) {
                Saga.Path path = Saga.SECRETS[profile.secret2Path];
                for (int n = 0; n < path.nodes.length; n++)
                    if (path.nodes[n].active && profile.secret2Levels[n] > 0)
                        out.add(20 + n);
            }
            int[] arr = new int[out.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
            return arr;
        }

        /**
         * Musuh utama tumbang tetapi musuh tambahan masih hidup:
         * majukan musuh berikutnya, pertarungan belum selesai.
         */
        boolean promoteExtraFoe() {
            if (battle == null || battle.winner != 0 || battle.allFoesDown())
                return false;
            for (Battle.Fighter e : battle.foesExtra) {
                if (e.alive() && e != battle.f[1]) {
                    battle.f[1] = e;
                    battle.winner = -1;
                    battle.lastLog += " " + e.name + " maju menggantikan!";
                    return true;
                }
            }
            return false;
        }

        void playAnimTeam(Battle.Fighter actor) {
            animActor = battle.allies.contains(actor) ? 0 : 1;
            animKind = battle.lastEventKind;
            animStart = System.currentTimeMillis();
            Sound.sfx(animKind == -3 ? 3 : animKind >= 0 ? 2 : 1);
            if (battle.lastDamage > 0) buzz(35);
        }

        /** Setelah aksi pemain: rekan menyerang bergantian. */
        void allyStep(int idx) {
            if (screen != S_BATTLE || battle == null) { seqBusy = false; return; }
            if (battle.finished()) { seqBusy = false; finishBattle(); return; }
            while (idx < battle.allies.size() && !battle.allies.get(idx).alive())
                idx++;
            if (idx >= battle.allies.size()) {
                if (battle.turn == 1) {
                    handler.postDelayed(this::aiTurn, 700);
                } else {
                    seqBusy = false;
                    scheduleAutoStep();
                    invalidate();
                }
                return;
            }
            Battle.Fighter ally = battle.allies.get(idx);
            Battle.Fighter target = battle.f[1].alive() ? battle.f[1] : null;
            if (target == null)
                for (Battle.Fighter e : battle.foesExtra)
                    if (e.alive()) { target = e; break; }
            if (target == null) { seqBusy = false; finishBattle(); return; }
            battle.applyTeamAction(ally, target,
                    battle.chooseTeamAction(ally, target));
            playAnimTeam(ally);
            promoteExtraFoe();
            invalidate();
            if (battle.finished()) { seqBusy = false; finishBattle(); return; }
            final int next = idx + 1;
            handler.postDelayed(() -> allyStep(next), 850);
        }

        /** Setelah musuh utama: musuh tambahan menyerang bergantian. */
        void extraStep(int idx) {
            if (screen != S_BATTLE || battle == null) { seqBusy = false; return; }
            if (battle.finished()) { seqBusy = false; finishBattle(); return; }
            while (idx < battle.foesExtra.size()
                    && (!battle.foesExtra.get(idx).alive()
                            || battle.foesExtra.get(idx) == battle.f[1]))
                idx++;
            if (idx >= battle.foesExtra.size()) {
                seqBusy = false;
                scheduleAutoStep();
                invalidate();
                return;
            }
            Battle.Fighter foe = battle.foesExtra.get(idx);
            Battle.Fighter target = battle.f[0];
            java.util.List<Battle.Fighter> aliveAllies = new ArrayList<>();
            for (Battle.Fighter a : battle.allies) if (a.alive()) aliveAllies.add(a);
            if (!aliveAllies.isEmpty() && rng.nextInt(100) < 50)
                target = aliveAllies.get(rng.nextInt(aliveAllies.size()));
            battle.applyTeamAction(foe, target,
                    battle.chooseTeamAction(foe, target));
            playAnimTeam(foe);
            syncProfileFromBattle();
            invalidate();
            if (battle.finished()) { seqBusy = false; finishBattle(); return; }
            final int next = idx + 1;
            handler.postDelayed(() -> extraStep(next), 850);
        }

        /** Otomatis: AI memilih aksi pemain sampai pertarungan selesai. */
        void scheduleAutoStep() {
            if (!autoBattle) return;
            handler.postDelayed(() -> {
                if (!autoBattle || screen != S_BATTLE || battle == null
                        || battle.finished() || battleMode == 3 || seqBusy
                        || !myTurn()) return;
                Battle.Action a = battle.chooseAutoAction(0);
                selActionType = a.type;
                selActionArg = a.arg;
                doBattleAction();
            }, 850);
        }

        void beginBattleUi() {
            resultDone = false;
            capturedPet = false;
            resultText = "";
            resultItemIds.clear();
            resultSkillId = -1;
            resultToken = 0;
            battleNote = "";
            selActionType = Battle.ACT_ATTACK;
            selActionArg = -1;
            seqBusy = false;
            screen = S_BATTLE;
            preloadBattleAssets();
            invalidate();
            scheduleAutoStep();
        }

        /**
         * Muat pose kedua petarung + hewan + ikon jurus SEBELUM
         * animasi pertama, agar tidak ada decode di tengah animasi
         * (sumber patah-patah v2.5.1). Karakter dirakit jadi satu
         * bitmap per pose di sini juga.
         */
        void preloadBattleAssets() {
            if (battle == null) return;
            for (int i = 0; i < 2; i++) {
                Battle.Fighter f = battle.f[i];
                for (int pose = 0; pose < 4; pose++)
                    compositeCharBitmap(f.gender, f.hairColor, f.outfitColor,
                            f.headbandColor, f.element, pose, f.gear,
                            f.styleAccessory);
                if (f.petId >= 0)
                    Assets.preload(act, AssetCatalog.petEvo(f.petId,
                            V29.petStage(f.petLevel)), 296);
                if (f.enemyKind >= 0 && f.enemyKind < 40) {
                    int area = f.enemyKind / 5;
                    Assets.preload(act, AssetCatalog.enemy(area,
                            f.enemyKind % 5 == 4 || battleMode == 4), 660);
                }
                for (int id : f.loadout)
                    if (id >= 0) Assets.preload(act, AssetCatalog.skillIcon(id), 100);
            }
            for (Battle.Fighter f : battle.allies)
                for (int pose = 0; pose < 4; pose++)
                    compositeCharBitmap(f.gender, f.hairColor, f.outfitColor,
                            f.headbandColor, f.element, pose, f.gear);
            for (Battle.Fighter f : battle.foesExtra)
                for (int pose = 0; pose < 4; pose++)
                    compositeCharBitmap(f.gender, f.hairColor, f.outfitColor,
                            f.headbandColor, f.element, pose, f.gear);
            int bgArea = battleMode == 0 && curMission != null
                    ? curMission.id / 5 : -1;
            Assets.preload(act, AssetCatalog.background(
                    bgArea >= 0 ? "" + bgArea : "festival"), 2560);
        }

        boolean myTurn() {
            if (battle == null || battle.finished() || seqBusy) return false;
            return battleMode == 3 ? battle.turn == myPvpIndex : battle.turn == 0;
        }

        /** Rekan lawan yang sedang ditarget (mode tim), null = utama. */
        Battle.Fighter targetFighter() {
            if (battle == null || selTarget < 0) return null;
            java.util.List<Battle.Fighter> foes = battleMode == 3
                    ? (myPvpIndex == 0 ? battle.foesExtra : battle.allies)
                    : battle.foesExtra;
            if (selTarget >= foes.size()) return null;
            Battle.Fighter f = foes.get(selTarget);
            return f != null && f.alive() && f != battle.f[1] ? f : null;
        }

        /** Simpan perlengkapan hasil Ganti Gear ke profil. */
        void persistGearSwap(Battle.Fighter me) {
            if (profile == null || me == null || !me.gearSwapUsed) return;
            boolean changed = false;
            for (int slot = 0; slot < 6; slot++) {
                if (me.gear[slot] >= 0
                        && profile.equipped[slot] != me.gear[slot]
                        && profile.itemCount(me.gear[slot]) > 0) {
                    profile.equipped[slot] = me.gear[slot];
                    changed = true;
                }
            }
            if (me.backItem >= 0 && profile.backItem != me.backItem
                    && profile.itemCount(me.backItem) > 0) {
                profile.backItem = me.backItem;
                changed = true;
            }
            if (changed) clearRenderCaches();
        }

        void doBattleAction() {
            if (battle == null || battle.finished() || !myTurn()) return;
            int actTarget = battle.teamMode && selTarget >= 0
                    && (selActionType == Battle.ACT_ATTACK
                            || selActionType == Battle.ACT_SKILL
                            || selActionType == Battle.ACT_TALENT)
                    ? selTarget : -1;
            Battle.Action a = new Battle.Action(selActionType,
                    selActionArg, actTarget);
            if (battleMode == 3) {
                if (session == null) return;
                if ((a.type == Battle.ACT_TALENT || a.type == Battle.ACT_SAGE
                        || (a.type == Battle.ACT_SKILL && a.arg >= 58))
                        && !session.peerSupportsV28()) {
                    battleNote = "Talenta/Jurus Terlarang/Alam/Mode Alam terkunci "
                            + "melawan versi lama. Minta lawan memperbarui game.";
                    invalidate();
                    return;
                }
                if (!session.peerSupportsV29()
                        && (a.type == Battle.ACT_GEAR
                                || (a.type == Battle.ACT_TALENT
                                        && a.arg >= 20)
                                || a.target >= 0)) {
                    battleNote = "Ganti Gear, Talenta Rahasia Kedua, dan "
                            + "mode tim terkunci melawan versi lama. "
                            + "Minta lawan memperbarui ke v2.9.0.";
                    invalidate();
                    return;
                }
                if (a.type == Battle.ACT_SKILL && a.arg >= 32
                        && !session.peerSupportsEvent()) {
                    battleNote = Event.isEventSkill(a.arg)
                            ? "Jurus event terkunci melawan versi lama. Minta lawan memperbarui game."
                            : "Jurus baru terkunci melawan versi lama. Minta lawan memperbarui game.";
                    invalidate();
                    return;
                }
                pendingPvpActionType = a.type; pendingPvpActionArg = a.arg;
                String err = session.submitAction(a);
                if (err != null) battleNote = err;
                else battleNote = "Aksi terkirim…";
                invalidate();
                return;
            }
            Battle.Fighter tgt = a.target >= 0 ? targetFighter() : null;
            String err = battle.apply(0, a, tgt);
            if (err != null) { battleNote = err; invalidate(); return; }
            battleNote = "";
            playAnim(0);
            syncProfileFromBattle();
            promoteExtraFoe();
            if (battle.finished()) { finishBattle(); return; }
            seqBusy = true;
            handler.postDelayed(() -> allyStep(0), 900);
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
            if (battle.finished()) { seqBusy = false; finishBattle(); }
            else if (battle.turn == 1) {
                // Segel Kendali bisa membuat giliran pemain terlewat dan
                // musuh bergerak lagi; jadwalkan agar tidak macet.
                handler.postDelayed(this::aiTurn, 950);
            } else {
                handler.postDelayed(() -> extraStep(0), 800);
            }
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
                seqBusy = true;
                handler.postDelayed(() -> allyStep(0), 900);
            }
            invalidate();
        }

        void syncProfileFromBattle() {
            if (profile == null || battle == null || battleMode == 2 || battleMode == 3) return;
            Battle.Fighter me = battle.f[0];
            profile.hp = Math.max(0, me.hp);
            profile.cp = me.cp;
            for (int id : new int[]{0, 1, 2, 3, 95, 96}) {
                int inBattle = me.itemCount(id);
                int inProfile = profile.itemCount(id);
                if (inBattle < inProfile) profile.addItem(id, inBattle - inProfile);
            }
            persistGearSwap(me);
            saveCurrent();
        }

        void finishBattle() {
            if (resultDone || battle == null) return;
            resultDone = true;
            StringBuilder r = new StringBuilder();
            // Statistik v2.8.0 untuk Tugas Harian & Prestasi.
            if (battleMode != 2) {
                profile.statBattles++;
                boolean iWonStats = battleMode == 3
                        ? battle.winner == myPvpIndex : battle.winner == 0;
                if (iWonStats) profile.statWins++;
            }
            if (battleMode == 4 && curExam >= 0) {
                Exam.Def d = Exam.def(curExam);
                if (battle.winner == 0) {
                    int levelBefore = profile.level;
                    Exam.Reward rw = Exam.applyExamReward(profile, curExam, curDifficulty);
                    resultItemIds.addAll(rw.itemIds);
                    resultSkillId = rw.skillId;
                    resultToken = rw.token;
                    Clan.record(profile, Clan.TASK_MISSION, 1);
                    int petUps = profile.addPetXp(40 + curEffLevel * 4);
                    if (rw.promoted)
                        r.append("LULUS! Pangkatmu sekarang ").append(profile.rankName()).append(". ");
                    else
                        r.append("Ujian ").append(d.rank).append(" selesai lagi. ");
                    r.append("Hadiah ").append(Exam.difficultyName(curDifficulty))
                            .append(": ").append(rw.summary()).append(". ");
                    if (profile.level > levelBefore)
                        r.append("Naik level ke ").append(profile.level).append("! ");
                    if (petUps > 0 && profile.petId >= 0)
                        r.append(GameData.PETS[profile.petId].name).append(" naik level hewan! ");
                    if (profile.rankTier < 4) r.append(profile.nextRankMessage()).append(".");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu mundur dari ujian. Boleh dicoba lagi kapan saja, tanpa hukuman.");
                } else {
                    r.append("Belum lulus ujian ").append(d.rank)
                            .append(". Perkuat perlengkapan, lalu coba lagi.");
                    Sound.sfx(5);
                }
            } else if (battleMode == 0 && curMission != null) {
                if (battle.winner == 0) {
                    boolean firstMode = curDifficulty == Exam.HARD
                            ? (profile.missionHardDone & (1L << curMission.id)) == 0
                            : (profile.missionEasyDone & (1L << curMission.id)) == 0;
                    profile.missionsDone |= (1L << curMission.id);
                    profile.statMissions++;
                    int levelBefore = profile.level;
                    Exam.Reward rw = Exam.applyMissionReward(profile, curMission,
                            curDifficulty, curEffLevel, firstMode, rng);
                    resultItemIds.addAll(rw.itemIds);
                    resultSkillId = rw.skillId;
                    resultToken = rw.token;
                    int clanBonus = rw.gold * Clan.missionGoldBonusPercent(profile) / 100;
                    if (clanBonus > 0) { profile.gold += clanBonus; rw.gold += clanBonus; }
                    Clan.record(profile, Clan.TASK_MISSION, 1);
                    if (capturedPet) Clan.record(profile, Clan.TASK_PET, 1);
                    // Ramuan acak hanya mode Hard; Easy hanya token+senjata+XP kecil.
                    if (curDifficulty == Exam.HARD && rng.nextInt(100) < 35) {
                        int drop = rng.nextInt(3);
                        profile.addItem(drop, 1);
                        resultItemIds.add(drop);
                    }
                    if (capturedPet && curMission.petId >= 0) {
                        profile.petsOwned |= (1 << curMission.petId);
                        if (profile.petId < 0) profile.petId = curMission.petId;
                        r.append(GameData.PETS[curMission.petId].name).append(" kini pendampingmu! ");
                    }
                    int petUps = profile.addPetXp(30 + curEffLevel * 4);
                    if (petUps > 0 && profile.petId >= 0)
                        r.append(GameData.PETS[profile.petId].name).append(" naik level hewan! ");
                    if (clanBonus > 0) r.append("Bonus klan +").append(clanBonus).append(" emas. ");
                    r.append("Menang [").append(Exam.difficultyName(curDifficulty))
                            .append("]! ").append(rw.summary()).append(".");
                    if (profile.level > levelBefore)
                        r.append(" Naik level ke ").append(profile.level).append("!");
                    if (profile.rankTier < 4) r.append(" ").append(profile.nextRankMessage()).append(".");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu kabur. Progres tidak hilang.");
                } else {
                    r.append("Kalah. Kembali ke desa.");
                    Sound.sfx(5);
                }
            } else if (battleMode == 1) {
                if (battle.winner == 0) {
                    Clan.record(profile, Clan.TASK_ARENA, 1);
                    profile.statArena++;
                    Saga.refreshLeague(profile, Team.todayKey());
                    profile.leaguePoints += 25;
                    int pts = 25 + rng.nextInt(16);
                    int gold = 120 + profile.level * 6;
                    int token = 3 + profile.level / 20;
                    profile.arenaPoints += pts;
                    profile.gold += gold;
                    profile.token += token;
                    resultToken = token;
                    profile.addPetXp(40 + profile.level * 2);
                    int ups = profile.addXp(60 + profile.level * 10);
                    r.append("Menang arena! Poin +").append(pts)
                            .append(", emas +").append(gold)
                            .append(", token +").append(token).append(".");
                    if (ups > 0) r.append(" Naik level ke ").append(profile.level).append("!");
                    if (profile.rankTier < 4) r.append(" ").append(profile.nextRankMessage()).append(".");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu meninggalkan arena.");
                } else {
                    profile.arenaPoints = Math.max(0, profile.arenaPoints - 10);
                    r.append("Kalah di arena. Poin -10.");
                    Sound.sfx(5);
                }

            } else if (battleMode == 5 || battleMode == 6 || battleMode == 7
                    || battleMode == 8) {
                if (battle.winner == 0) {
                    int levelBefore = profile.level;
                    int gold, xp, token;
                    if (battleMode == 5) {
                        int el = Team.tierEnemyLevel(battleModeSub, profile.level);
                        gold = Team.tierGold(battleModeSub, el);
                        xp = Team.tierXp(battleModeSub, el);
                        token = Team.tierToken(battleModeSub);
                        r.append("Menang Misi ").append(Team.TIER_NAMES[battleModeSub])
                                .append(" bersama tim! ");
                    } else if (battleMode == 6) {
                        if (!Team.dailyClaimed(profile, battleModeSub)) {
                            gold = Team.dailyGold(profile.level);
                            xp = Team.dailyXp(profile.level);
                            token = Team.dailyToken();
                            profile.lastDailyClaim = battleModeSub;
                            r.append("Misi Harian selesai, hadiah harian diklaim! ");
                        } else {
                            gold = 60 + profile.level * 4;
                            xp = 40 + profile.level * 8;
                            token = 0;
                            r.append("Misi Harian selesai lagi (hadiah harian "
                                    + "sudah diklaim hari ini). ");
                        }
                    } else if (battleMode == 8) {
                        if (premiumGold
                                && !Premium.goldMissionClaimed(profile, battleModeSub)) {
                            gold = Premium.goldMissionGold(profile.level);
                            xp = Premium.goldMissionXp(profile.level);
                            token = Premium.goldMissionToken();
                            profile.lastGoldMissionClaim = battleModeSub;
                            r.append("Misi Emas Harian selesai, hadiah Emas diklaim! ");
                        } else {
                            gold = 80 + profile.level * 5;
                            xp = 50 + profile.level * 9;
                            token = 2;
                            r.append("Misi Emas Harian selesai lagi (hadiah khusus "
                                    + "sudah diklaim hari ini). ");
                        }
                    } else {
                        gold = 50 + profile.level * 5;
                        xp = 45 + profile.level * 9;
                        token = 1;
                        if (profile.elemBonusPoints < Team.TRAINING_BONUS_CAP) {
                            profile.elemBonusPoints++;
                            r.append("Latihan Poin berhasil: +1 poin elemen bonus "
                                    + "(total bonus ").append(profile.elemBonusPoints)
                                    .append(")! Alokasikan di Profil. ");
                        } else {
                            r.append("Latihan Poin selesai (bonus poin sudah "
                                    + "maksimum ").append(Team.TRAINING_BONUS_CAP)
                                    .append("). ");
                        }
                    }
                    int clanBonus = gold * Clan.missionGoldBonusPercent(profile) / 100;
                    gold += clanBonus;
                    profile.gold += gold;
                    profile.token += token;
                    resultToken = token;
                    Clan.record(profile, Clan.TASK_MISSION, 1);
                    profile.addPetXp(30 + profile.level * 3);
                    profile.addXp(xp);
                    r.append("Emas +").append(gold).append(", XP +").append(xp);
                    if (token > 0) r.append(", token +").append(token);
                    r.append(".");
                    if (clanBonus > 0) r.append(" (termasuk bonus klan ")
                            .append(clanBonus).append(" emas)");
                    if (profile.level > levelBefore)
                        r.append(" Naik level ke ").append(profile.level)
                                .append("! Poin elemen bertambah.");
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu kabur bersama tim. Progres tidak hilang.");
                } else {
                    r.append("Timmu kalah. Kembali ke desa, coba lagi.");
                    Sound.sfx(5);
                }
            } else if (battleMode == 9 || battleMode == 10 || battleMode == 11) {
                if (battle.winner == 0) {
                    if (battleMode == 11) {
                        if (profile.tpTrainingDate == battleModeSub)
                            profile.tpTrainingDone++;
                        profile.talentPoints += Saga.TP_TRAINING_REWARD;
                        int gold = 100 + profile.level * 5;
                        profile.gold += gold;
                        profile.addXp(50 + profile.level * 8);
                        profile.addPetXp(30 + profile.level * 3);
                        r.append("Latihan Poin Talenta berhasil: +")
                                .append(Saga.TP_TRAINING_REWARD)
                                .append(" Poin Talenta (total ")
                                .append(profile.talentPoints)
                                .append("), emas +").append(gold).append(".");
                    } else if (battleMode == 10) {
                        String reward = Saga.applyHuntReward(profile,
                                battleModeSub, Team.todayKey(), rng);
                        profile.addXp(80 + profile.level * 12);
                        profile.addPetXp(50 + profile.level * 4);
                        r.append("Boss Rumah Berburu kalah! ").append(reward).append(".");
                    } else {
                        Saga.applyClanBattleResult(profile, true, false);
                        profile.addXp(70 + profile.level * 10);
                        profile.addPetXp(40 + profile.level * 3);
                        r.append("Perang Klan 3v3 MENANG! Reputasi +25 (total ")
                                .append(profile.clanReputation)
                                .append("), emas +300, token +3.");
                    }
                    Sound.sfx(4);
                } else if (battle.winner == 2) {
                    r.append("Kamu kabur. Progres tidak hilang.");
                } else {
                    if (battleMode == 9) {
                        Saga.applyClanBattleResult(profile, false, false);
                        r.append("Perang Klan kalah. Reputasi -10 (total ")
                                .append(profile.clanReputation).append(").");
                    } else {
                        r.append(battleMode == 10
                                ? "Boss terlalu kuat. Perkuat talenta/tim, coba lagi."
                                : "Latihan belum berhasil. Coba lagi.");
                    }
                    Sound.sfx(5);
                }
            } else if (battleMode == 3) {
                Battle.Fighter mine = battle.f[myPvpIndex];
                persistGearSwap(mine);
                for (int id = 0; id < 4; id++) {
                    int diff = profile.itemCount(id) - mine.itemCount(id);
                    if (diff > 0) profile.addItem(id, -diff);
                }
                if (battle.winner == myPvpIndex) {
                    profile.pvpWins++;
                    profile.gold += 100;
                    r.append("Menang duel PvP! Emas +100.");
                    Sound.sfx(4);
                } else {
                    profile.pvpLosses++;
                    r.append("Kalah duel PvP. Latih lagi jurusmu!");
                    Sound.sfx(5);
                }
                profile.hp = profile.maxHp();
                profile.cp = profile.maxCp();
            } else {
                r.append("Latihan selesai.");
            }
            // v2.4.1: HP & CP otomatis pulih penuh setiap pertempuran
            // berakhir (menang/kalah/kabur/ujian/arena/latihan/PvP).
            profile.restoreFullVitals();
            r.append(" HP & CP pulih penuh.");
            resultText = r.toString();
            profile.clampVitals();
            saveCurrent();
            invalidate();
        }

        void endBattleToVillage(boolean keepResult) {
            // Keluar dari pertempuran (tombol kembali, kabur, latihan
            // selesai, hasil ditutup): HP & CP pulih penuh dan tersimpan.
            if (profile != null) {
                profile.restoreFullVitals();
                saveCurrent();
                toast("HP & CP pulih penuh");
            }
            battle = null;
            curMission = null;
            seqBusy = false;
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
            btMode = false;
            btDevices = new ArrayList<>();
            pvpStatus = "Pilih mode 1v1/2v2/3v3 (host menentukan), lalu buat "
                    + "ruangan WiFi/Bluetooth atau cari ruangan teman.\n"
                    + "WiFi: jaringan/hotspot yang sama. Bluetooth: HP berdekatan, "
                    + "tanpa WiFi. Mode tim + fitur v2.9.0 perlu lawan v2.9.0.";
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
                    onBattleStartTeam(myIndex, me, foe,
                            new ArrayList<>(), new ArrayList<>(), 1);
                }
                @Override public void onBattleStartTeam(int myIndex,
                        Battle.Fighter me, Battle.Fighter foe,
                        List<Battle.Fighter> allies,
                        List<Battle.Fighter> foes, int mode) {
                    handler.post(() -> {
                        myPvpIndex = myIndex;
                        battleMode = 3;
                        Battle.Fighter a = myIndex == 0 ? me : foe;
                        Battle.Fighter b = myIndex == 0 ? foe : me;
                        battle = new Battle(a, b, 1L, false);
                        battle.allies.addAll(allies);
                        battle.foesExtra.addAll(foes);
                        battle.teamMode = mode > 1;
                        battle.gearSwapAllowed = session != null
                                && session.peerSupportsV29();
                        battle.eventSkillsAllowed = session != null
                                && session.peerSupportsEvent();
                        battle.lastLog = mode > 1
                                ? "Duel tim " + V29.teamModeName(mode)
                                        + " dimulai! Pemain utama tumbang = tim kalah."
                                : "Duel PvP dimulai!";
                        selTarget = -1;
                        gearOverlayOpen = false;
                        beginBattleUi();
                        battleMode = 3;
                    });
                }
                @Override public void onState(Lan.State st) {
                    handler.post(() -> {
                        if (battle == null) return;
                        Lan.applyStateTo(battle, st);
                        battle.turn = st.turn;
                        battle.winner = st.winner;
                        battle.round = st.round;
                        battle.lastLog = st.log;
                        battle.lastEventKind = st.eventKind;
                        battle.lastDamage = st.damage;
                        battle.lastActor = st.actor;
                        if (st.hasEvent) {
                            battle.lastActionType = st.actionType;
                            battle.lastActionArg = st.actionArg;
                            battle.lastCrit = st.crit;
                            battle.lastReflectDamage = st.reflectDamage;
                            battle.lastCounterDamage = st.counterDamage;
                        } else if (st.actor == myPvpIndex) {
                            battle.lastActionType = pendingPvpActionType;
                            battle.lastActionArg = pendingPvpActionArg;
                        } else {
                            battle.lastActionType = -1; battle.lastActionArg = -1;
                        }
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
            btMode = false;
            session = Lan.Session.host(pvpCallback(), profile, pvpCode,
                    Lan.TCP_PORT, pvpTeamMode);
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
            btMode = false;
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
            BtPvp.stopDiscovery(act);
            BtPvp.closeAll();
            releaseMulticast();
        }

        // ---------- PvP Bluetooth v2.9.0 ----------
        boolean bluetoothPermissionOk() {
            for (String perm : V29.bluetoothPermissions(
                    android.os.Build.VERSION.SDK_INT)) {
                if (act.checkSelfPermission(perm)
                        != PackageManager.PERMISSION_GRANTED)
                    return false;
            }
            return true;
        }

        /** Minta izin saat fitur dipakai; aksi dilanjutkan sesudahnya. */
        boolean ensureBluetooth(String action, String address) {
            String reason = BtPvp.unavailableReason(act);
            if (reason != null) {
                pvpStatus = reason;
                if (!BtPvp.isEnabled(act)) {
                    try { act.startActivity(BtPvp.enableIntent()); }
                    catch (Exception ignored) {}
                }
                invalidate();
                return false;
            }
            if (!bluetoothPermissionOk()) {
                pendingBtAction = action;
                pendingBtAddress = address == null ? "" : address;
                pvpStatus = V29.bluetoothPermissionText(
                        android.os.Build.VERSION.SDK_INT);
                act.requestPermissions(V29.bluetoothPermissions(
                        android.os.Build.VERSION.SDK_INT), REQ_BT);
                invalidate();
                return false;
            }
            return true;
        }

        void onBluetoothPermissionResult(int[] grantResults) {
            handler.post(() -> {
                boolean ok = grantResults.length > 0;
                for (int r : grantResults)
                    if (r != PackageManager.PERMISSION_GRANTED) ok = false;
                String action = pendingBtAction;
                String address = pendingBtAddress;
                pendingBtAction = "";
                pendingBtAddress = "";
                if (!ok) {
                    pvpStatus = "Izin Bluetooth ditolak, jadi PvP Bluetooth "
                            + "tidak bisa jalan. Izinkan perangkat "
                            + "terdekat/Bluetooth di Pengaturan HP, atau "
                            + "pakai PvP WiFi.";
                    toast("Izin Bluetooth ditolak.");
                    invalidate();
                    return;
                }
                if (action.equals("host")) startBluetoothHost();
                else if (action.equals("search")) searchBluetooth();
                else if (action.equals("join"))
                    askText("Kode ruangan Bluetooth", "",
                            code -> joinBluetooth(address, code.trim()));
                invalidate();
            });
        }

        BtPvp.Listener btListener() {
            return new BtPvp.Listener() {
                @Override public void onStatus(String msg) {
                    handler.post(() -> { pvpStatus = msg; invalidate(); });
                }
                @Override public void onSession(Lan.Session s) {
                    handler.post(() -> {
                        session = s;
                        pvpStatus = "Bluetooth tersambung! Tekan SIAP.";
                        invalidate();
                    });
                }
                @Override public void onDevices(List<BtPvp.DeviceInfo> devices) {
                    handler.post(() -> { btDevices = devices; invalidate(); });
                }
                @Override public void onError(String msg) {
                    handler.post(() -> {
                        pvpStatus = msg; toast(msg); invalidate();
                    });
                }
            };
        }

        void startBluetoothHost() {
            if (!ensureBluetooth("host", "")) return;
            closeSession();
            btMode = true;
            iAmHost = true;
            myPvpIndex = 0;
            pvpCode = String.format("%04d", 1000 + rng.nextInt(9000));
            hostReady = guestReady = false;
            foeName = "";
            BtPvp.host(act, pvpCallback(), profile, pvpCode,
                    pvpTeamMode, btListener());
            invalidate();
        }

        void searchBluetooth() {
            if (!ensureBluetooth("search", "")) return;
            btMode = true;
            btDevices = BtPvp.pairedDevices(act);
            if (btDevices.isEmpty())
                pvpStatus = "Belum ada perangkat berpasangan. Mencari "
                        + "perangkat sekitar… lawan harus membuat ruang "
                        + "Bluetooth dan HP-nya terlihat.";
            BtPvp.discover(act, btListener());
            invalidate();
        }

        void joinBluetooth(String address, String code) {
            if (code == null || code.isEmpty()) {
                toast("Kode ruangan harus diisi.");
                return;
            }
            if (!ensureBluetooth("join", address)) return;
            closeSession();
            btMode = true;
            iAmHost = false;
            myPvpIndex = 1;
            hostReady = guestReady = false;
            pvpStatus = "Menyambungkan Bluetooth…";
            BtPvp.join(act, address, pvpCallback(), profile, code,
                    btListener());
            invalidate();
        }

        /** Konfirmasi fusi hewan: bahan hilang, pendamping diblokir. */
        void confirmFusion() {
            String reason = V29.fusionBlockReason(profile, fusionSelA,
                    fusionSelB);
            if (reason != null) { toast(reason); invalidate(); return; }
            String a = GameData.PETS[fusionSelA].name;
            String b = GameData.PETS[fusionSelB].name;
            int resultLevel = Math.min(100,
                    (profile.petLevels[fusionSelA]
                            + profile.petLevels[fusionSelB]) / 2 + 5);
            new AlertDialog.Builder(act)
                    .setTitle("Fusi Hewan di Villa?")
                    .setMessage(a + " + " + b + " akan MENYATU menjadi "
                            + GameData.PETS[V29.FUSION_PET_ID].name
                            + " Lv." + resultLevel + ".\n\n"
                            + a + " dan " + b + " akan HILANG dari "
                            + "koleksimu (bisa dibeli/ditangkap lagi nanti). "
                            + "Hewan pendamping utama tidak bisa difusi.")
                    .setPositiveButton("Fusi!", (d, w) -> {
                        String msg = V29.fusePets(profile, fusionSelA,
                                fusionSelB);
                        if (msg != null) {
                            saveCurrent(); Sound.sfx(4);
                            selPetId = V29.FUSION_PET_ID;
                            fusionSelA = fusionSelB = -1;
                            toast(msg);
                        } else toast("Fusi gagal: hewan tidak memenuhi syarat.");
                        invalidate();
                    })
                    .setNegativeButton("Batal", null).show();
        }

        // ---------- Gambar ----------
        @Override protected void onDraw(Canvas c) {
            long drawStartNs = System.nanoTime();
            super.onDraw(c);
            buttons.clear();
            int vw = getWidth(), vh = getHeight();
            if (vw <= 0 || vh <= 0) return;
            scale = GraphicsQuality.screenScale(vw, vh);
            offX = (vw - DW * scale) / 2f;
            offY = (vh - DH * scale) / 2f;
            if (screen != lastScreenForDecode) {
                lastScreenForDecode = screen;
                decodeAtScreenOpen = Assets.decodeCount();
            }
            // v2.5.2: seluruh adegan (slot/login, desa, menu,
            // pertarungan, PvP) digambar ke permukaan internal
            // Low 960x540 / Medium maks 1600x900 / High layar penuh,
            // lalu diskalakan SEKALI ke layar. Di HP 2400x1080 ini
            // memotong piksel raster Low dari 2,07 jt ke 0,52 jt.
            int rw = GraphicsQuality.renderWidth(graphicsQuality, vw, vh);
            int rh = GraphicsQuality.renderHeight(graphicsQuality, vw, vh);
            if (renderSurface == null || renderSurface.isRecycled()
                    || rw != renderW || rh != renderH) {
                if (renderSurface != null) renderSurface.recycle();
                renderW = rw; renderH = rh;
                renderSurface = Bitmap.createBitmap(rw, rh,
                        graphicsQuality == GraphicsQuality.HIGH
                                ? Bitmap.Config.ARGB_8888
                                : Bitmap.Config.RGB_565);
            }
            Canvas ic = new Canvas(renderSurface);
            ic.scale(rw / DW, rh / DH);
            ic.clipRect(0, 0, DW, DH);
            switch (screen) {
                case S_SLOTS: drawSlots(ic); break;
                case S_CREATE: drawCreate(ic); break;
                case S_VILLAGE: drawVillage(ic); break;
                case S_PANEL: drawPanel(ic); break;
                case S_BATTLE: drawBattle(ic); break;
                case S_PVP: drawPvp(ic); break;
            }
            if (System.currentTimeMillis() < toastUntil && !toastMsg.isEmpty()) {
                float w = Math.min(900, 60 + textWidth(toastMsg, 26));
                roundRect(ic, (DW - w) / 2, DH - 86, w, 58,
                        graphicsQuality == GraphicsQuality.LOW
                                ? 0xFF2B1A0E : 0xE62B1A0E);
                strokeRound(ic, (DW - w) / 2, DH - 86, w, 58, 0xFFFFD54F, 3);
                textFitCenter(ic, toastMsg, DW / 2, DH - 48, w - 36, 26, 0xFFFFF8E1, true);
            }
            c.drawColor(0xFF1B120B);
            bmpPaint.setAlpha(255);
            bmpPaint.setColorFilter(null);
            // Skala akhir: Low tanpa filter (murah), Medium/High halus.
            bmpPaint.setFilterBitmap(graphicsQuality != GraphicsQuality.LOW);
            tmpBmpRect.set(offX, offY, offX + DW * scale, offY + DH * scale);
            c.drawBitmap(renderSurface, null, tmpBmpRect, bmpPaint);
            frameStats.record(System.nanoTime() - drawStartNs,
                    System.currentTimeMillis());
        }

        /** Bersihkan cache render saat ganti tingkat grafik. */
        void clearRenderCaches() {
            for (Bitmap b : staticLayers.values())
                if (!b.isRecycled()) b.recycle();
            staticLayers.clear();
            for (Bitmap b : charComposites.values())
                if (!b.isRecycled()) b.recycle();
            charComposites.clear();
            textFitCache.clear();
            wrapCache.clear();
            rowsCache = null;
            if (renderSurface != null) { renderSurface.recycle(); renderSurface = null; }
            renderW = 0; renderH = 0;
        }

        /** Baris Info Performa dari pengukuran nyata di HP ini. */
        String[] perfInfoLines() {
            long now = System.currentTimeMillis();
            int rw = renderW > 0 ? renderW
                    : GraphicsQuality.renderWidth(graphicsQuality,
                            Math.max(320, getWidth()), Math.max(180, getHeight()));
            int rh = rw * 9 / 16;
            double cacheMb = (Assets.cacheBytes()
                    + compositeBytes()) / 1048576.0;
            return new String[]{
                "Grafik " + GraphicsQuality.NAMES[graphicsQuality]
                        + " • render " + rw + "x" + rh
                        + " • layar " + getWidth() + "x" + getHeight(),
                "Gambar rata-rata " + Perf.oneDecimal(frameStats.avgDrawMs())
                        + " ms • maks " + Perf.oneDecimal(frameStats.maxDrawMs)
                        + " ms • FPS terakhir "
                        + Perf.oneDecimal(frameStats.lastFps(now)),
                "Gambar ulang " + frameStats.redrawsPerSec(now)
                        + "/detik • cache bitmap " + Perf.oneDecimal(cacheMb)
                        + " MB • decode layar ini "
                        + (Assets.decodeCount() - decodeAtScreenOpen),
            };
        }

        long compositeBytes() {
            long n = 0;
            for (Bitmap b : charComposites.values())
                if (!b.isRecycled()) n += b.getByteCount();
            for (Bitmap b : staticLayers.values())
                if (!b.isRecycled()) n += b.getByteCount();
            if (renderSurface != null && !renderSurface.isRecycled())
                n += renderSurface.getByteCount();
            return n;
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

        // Pengukur lebar TextFit dibuat sekali, dipakai ulang.
        final TextFit.Measurer measurerBold = (t, size) -> {
            paint.setTextSize(size);
            paint.setFakeBoldText(true);
            return paint.measureText(t == null ? "" : t);
        };
        final TextFit.Measurer measurerPlain = (t, size) -> {
            paint.setTextSize(size);
            paint.setFakeBoldText(false);
            return paint.measureText(t == null ? "" : t);
        };

        TextFit.Measurer measurer(final boolean bold) {
            return bold ? measurerBold : measurerPlain;
        }

        /** Teks tengah yang dijamin muat selebar maxW (font mengecil/…). */
        void textFitCenter(Canvas c, String s, float x, float y, float maxW,
                           float size, int color, boolean bold) {
            TextFit.Fitted f = textFitCache.fit(s, maxW, size, 13, bold, measurer(bold));
            textCenter(c, f.text, x, y, f.size, color, bold);
        }

        /** Teks kiri yang dijamin muat selebar maxW (font mengecil/…). */
        void textFit(Canvas c, String s, float x, float y, float maxW,
                     float size, int color, boolean bold) {
            TextFit.Fitted f = textFitCache.fit(s, maxW, size, 13, bold, measurer(bold));
            text(c, f.text, x, y, f.size, color, bold);
        }

        void roundRect(Canvas c, float x, float y, float w, float h, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            tmpRect.set(x, y, x + w, y + h);
            c.drawRoundRect(tmpRect, 18, 18, paint);
        }

        void strokeRound(Canvas c, float x, float y, float w, float h, int color, float width) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setColor(color);
            tmpRect.set(x, y, x + w, y + h);
            c.drawRoundRect(tmpRect, 18, 18, paint);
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
            boolean low = graphicsQuality == GraphicsQuality.LOW;
            if (!low) roundRect(c, x + 3, y + 5, w, h, 0x66000000);
            roundRect(c, x, y, w, h, bg);
            if (!low) {
                // Kilau tombol hanya Medium/High (Low: opak datar).
                if (!drawBmp(c, "ui_gloss.webp", x + 3, y + 3, w - 6, h - 6, 0, 110))
                    roundRect(c, x + 3, y + 3, w - 6, h * 0.46f, Art.shade(bg, 0.28f));
                strokeRound(c, x + 5, y + 5, w - 10, h - 10, 0x66FFFFFF, 2);
                circle(c, x + 14, y + 14, 4, 0xCCFFD54F);
                circle(c, x + w - 14, y + 14, 4, 0xCCFFD54F);
            }
            strokeRound(c, x, y, w, h, 0xFF4E2A12, 3);
            float size = h > 64 ? 30 : 25;
            TextFit.Fitted f = textFitCache.fit(label, w - 18, size, 14, true, measurer(true));
            if (!low)
                textCenter(c, f.text, x + w / 2 + 2, y + h / 2 + f.size * 0.36f + 2, f.size, 0x66000000, true);
            textCenter(c, f.text, x + w / 2, y + h / 2 + f.size * 0.36f, f.size, 0xFFFFFFFF, true);
            addBtn(x, y, w, h, id);
        }

        void oval(Canvas c, float cx, float cy, float rx, float ry, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            tmpRect.set(cx - rx, cy - ry, cx + rx, cy + ry);
            c.drawOval(tmpRect, paint);
        }

        void poly(Canvas c, int color, float... pts) {
            tmpPath.reset();
            tmpPath.moveTo(pts[0], pts[1]);
            for (int i = 2; i + 1 < pts.length; i += 2) tmpPath.lineTo(pts[i], pts[i + 1]);
            tmpPath.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            c.drawPath(tmpPath, paint);
        }

        void strokeCircle(Canvas c, float x, float y, float r, int color, float w) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w);
            paint.setColor(color);
            c.drawCircle(x, y, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        // ---------- Aset raster v2.4.0, dioptimasi v2.5.1 ----------
        final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

        Bitmap bmp(String name, int maxDim) {
            return Assets.get(act, name, maxDim);
        }

        /** Aset ada? Tanpa decode (cek lama ikut men-decode salinan lain). */
        boolean assetExists(String name) {
            return Assets.has(act, name);
        }

        /** Gambar aset raster terentang ke kotak; false bila aset gagal dimuat. */
        boolean drawBmp(Canvas c, String name, float x, float y, float w, float h,
                        int tint, int alpha) {
            Bitmap b = bmp(name, (int) Math.max(w, h) * 2);
            if (b == null) return false;
            bmpPaint.setAlpha(alpha);
            bmpPaint.setFilterBitmap(GraphicsQuality.bitmapFilter(graphicsQuality));
            if (tint == 0) {
                bmpPaint.setColorFilter(null);
            } else {
                LightingColorFilter f = tintCache.get(tint);
                if (f == null) {
                    if (tintCache.size() > 64) tintCache.clear();
                    f = new LightingColorFilter(tint, 0);
                    tintCache.put(tint, f);
                }
                bmpPaint.setColorFilter(f);
            }
            tmpBmpRect.set(x, y, x + w, y + h);
            c.drawBitmap(b, null, tmpBmpRect, bmpPaint);
            bmpPaint.setColorFilter(null);
            bmpPaint.setAlpha(255);
            return true;
        }

        interface StaticDrawer { void draw(Canvas c); }

        /**
         * Lapisan statis offscreen (v2.5.1): latar + bangunan/label
         * desa, latar pertarungan, atau latar+perkamen panel digambar
         * SEKALI ke satu bitmap lalu dipakai ulang tiap frame sampai
         * tingkat grafik/varian berubah. Per frame cukup 1 bitmap
         * lapisan + elemen dinamis, bukan belasan bitmap besar.
         * Penggambar statis tidak boleh mendaftarkan tombol.
         */
        void drawStaticLayer(Canvas c, String variant, StaticDrawer drawer) {
            String key = GraphicsQuality.staticLayerKey(graphicsQuality, variant);
            Bitmap layer = staticLayers.get(key);
            if (layer == null || layer.isRecycled()) {
                int lw = GraphicsQuality.staticLayerWidth(graphicsQuality);
                int lh = GraphicsQuality.staticLayerHeight(graphicsQuality);
                layer = Bitmap.createBitmap(lw, lh,
                        graphicsQuality == GraphicsQuality.HIGH
                                ? Bitmap.Config.ARGB_8888
                                : Bitmap.Config.RGB_565);
                Canvas lc = new Canvas(layer);
                lc.scale(lw / DW, lh / DH);
                drawer.draw(lc);
                staticLayers.put(key, layer);
                int max = graphicsQuality == GraphicsQuality.LOW ? 6
                        : graphicsQuality == GraphicsQuality.MEDIUM ? 4 : 2;
                while (staticLayers.size() > max) {
                    java.util.Iterator<java.util.Map.Entry<String, Bitmap>> it =
                            staticLayers.entrySet().iterator();
                    java.util.Map.Entry<String, Bitmap> e = it.next();
                    if (e.getValue() != layer && !e.getValue().isRecycled())
                        e.getValue().recycle();
                    it.remove();
                }
            }
            bmpPaint.setAlpha(255);
            bmpPaint.setColorFilter(null);
            bmpPaint.setFilterBitmap(GraphicsQuality.bitmapFilter(graphicsQuality));
            tmpBmpRect.set(0, 0, DW, DH);
            c.drawBitmap(layer, null, tmpBmpRect, bmpPaint);
        }

        boolean drawBmp(Canvas c, String name, float x, float y, float w, float h) {
            return drawBmp(c, name, x, y, w, h, 0, 255);
        }

        /**
         * Ikon katalog saat gulir: hanya bitmap yang sudah ada;
         * yang belum jadi placeholder murah dan dimuat sesudah
         * gulir berhenti (frame berikutnya), bukan decode di
         * tengah gerakan gulir.
         */
        boolean drawIconMaybePeek(Canvas c, String name, float x, float y,
                                  float w, float h) {
            if (dragged && screen == S_PANEL) {
                Bitmap b = Assets.peek(name, (int) Math.max(w, h) * 2);
                if (b == null) {
                    roundRect(c, x + w * 0.18f, y + h * 0.18f,
                            w * 0.64f, h * 0.64f, 0xFFE8DCC4);
                    return true;
                }
                bmpPaint.setAlpha(255);
                bmpPaint.setColorFilter(null);
                bmpPaint.setFilterBitmap(
                        GraphicsQuality.bitmapFilter(graphicsQuality));
                tmpBmpRect.set(x, y, x + w, y + h);
                c.drawBitmap(b, null, tmpBmpRect, bmpPaint);
                return true;
            }
            return drawBmp(c, name, x, y, w, h);
        }

        /**
         * Karakter sprite berlapis resolusi tinggi: syal elemen, badan,
         * baju (tint warna terpasang), sarung/sepatu/jimat, rambut
         * (tint), ikat kepala (tint), senjata terpasang. Mengembalikan
         * false bila aset tidak ada -> gambar prosedural lama dipakai.
         */
        /**
         * v2.5.2: karakter dirakit SEKALI jadi satu bitmap per
         * pose+perlengkapan+warna, lalu per frame cukup 1 bitmap
         * (sebelumnya 9-11 lapisan bitmap alpha besar per karakter
         * per frame — di desa, slot, HUD, dan pertarungan).
         * Kotak desain rakitan 448x352, titik asal (190,232).
         */
        Bitmap compositeCharBitmap(int gender, int hair, int outfit,
                                   int headband, int element, int pose,
                                   int[] gear) {
            return compositeCharBitmap(gender, hair, outfit, headband,
                    element, pose, gear, -1);
        }

        /** Komposit 1 bitmap termasuk aksesori Toko Gaya v2.9.0. */
        Bitmap compositeCharBitmap(int gender, int hair, int outfit,
                                   int headband, int element, int pose,
                                   int[] gear, int accessory) {
            int el = element >= 0 && element < 5 ? element : 4;
            int pIdx = Math.max(0, Math.min(3, pose));
            if (!assetExists(AssetCatalog.charLayer("body", gender, pIdx, el)))
                return null;
            long key = GraphicsQuality.charCacheKey(graphicsQuality, gender,
                    el, pIdx, hair, outfit, headband, gear, accessory);
            Bitmap hit = charComposites.get(key);
            if (hit != null && !hit.isRecycled()) return hit;
            int px = GraphicsQuality.compositeSize(graphicsQuality);
            int ph = px * 352 / 448;
            Bitmap bmp = Bitmap.createBitmap(px, ph, Bitmap.Config.ARGB_8888);
            Canvas cc = new Canvas(bmp);
            cc.scale(px / 448f, px / 448f);
            cc.translate(190, 232);
            drawAccessory(cc, 0, 0, 1f, accessory, true);
            drawCharLayers(cc, 0, 0, 1f, gender, hair, outfit, headband,
                    1, false, 0, el, pIdx, gear);
            drawAccessory(cc, 0, 0, 1f, accessory, false);
            charComposites.put(key, bmp);
            int max = GraphicsQuality.compositeCacheMax(graphicsQuality);
            while (charComposites.size() > max) {
                java.util.Iterator<java.util.Map.Entry<Long, Bitmap>> it =
                        charComposites.entrySet().iterator();
                java.util.Map.Entry<Long, Bitmap> e = it.next();
                if (e.getValue() != bmp && !e.getValue().isRecycled())
                    e.getValue().recycle();
                it.remove();
            }
            return bmp;
        }

        boolean drawCharSprite(Canvas c, float x, float y, float s, int gender, int hair,
                               int outfit, int headband, int facing, boolean hurt, long t,
                               int element, int pose, int[] gear) {
            return drawCharSprite(c, x, y, s, gender, hair, outfit, headband,
                    facing, hurt, t, element, pose, gear, -1);
        }

        boolean drawCharSprite(Canvas c, float x, float y, float s, int gender, int hair,
                               int outfit, int headband, int facing, boolean hurt, long t,
                               int element, int pose, int[] gear, int accessory) {
            int pIdx = pose == 3 ? 3 : hurt || pose == 2 ? 2 : pose == 1 ? 1 : 0;
            Bitmap comp = compositeCharBitmap(gender, hair, outfit, headband,
                    element, pIdx, gear, accessory);
            if (comp == null) return false;
            float bob = pIdx == 3 || graphicsQuality == GraphicsQuality.LOW
                    && pose == 0 && !hurt
                    ? (pIdx == 3 ? 0 : (float) Math.sin(t / 280.0 + x) * 3f * s)
                    : (float) Math.sin(t / 280.0 + x) * 3f * s;
            bmpPaint.setAlpha(255);
            bmpPaint.setColorFilter(null);
            bmpPaint.setFilterBitmap(GraphicsQuality.bitmapFilter(graphicsQuality));
            c.save();
            c.translate(x, y + bob);
            if (facing < 0) c.scale(-1, 1);
            tmpBmpRect.set(-190f * s, -232f * s, 258f * s, 120f * s);
            c.drawBitmap(comp, null, tmpBmpRect, bmpPaint);
            c.restore();
            return true;
        }

        /** Lapisan asli karakter; hanya untuk merakit bitmap komposit. */
        boolean drawCharLayers(Canvas c, float x, float y, float s, int gender, int hair,
                               int outfit, int headband, int facing, boolean hurt, long t,
                               int element, int pose, int[] gear) {
            int el = element >= 0 && element < 5 ? element : 4;
            int pIdx = pose == 3 ? 3 : hurt || pose == 2 ? 2 : pose == 1 ? 1 : 0;
            String bodyName = AssetCatalog.charLayer("body", gender, pIdx, el);
            if (!assetExists(bodyName)) return false;
            float bob = pIdx == 3 ? 0 : (float) Math.sin(t / 280.0 + x) * 3f * s;
            float size = 252f * s;
            float dx = -size / 2f, dy = y + bob + 86f * s - size;
            int outfitCol = outfit, bandCol = headband;
            if (gear != null && gear.length > 1 && GameData.item(gear[1]) != null)
                outfitCol = CatalogArt.primary(GameData.item(gear[1]));
            if (gear != null && gear.length > 2 && GameData.item(gear[2]) != null)
                bandCol = CatalogArt.primary(GameData.item(gear[2]));
            c.save();
            c.translate(x, 0);
            if (facing < 0) c.scale(-1, 1);
            drawBmp(c, AssetCatalog.charLayer("scarf", gender, pIdx, el), dx, dy, size, size);
            drawBmp(c, bodyName, dx, dy, size, size);
            drawBmp(c, AssetCatalog.charLayer("outfit", gender, pIdx, el), dx, dy, size, size,
                    outfitCol, 255);
            if (gear != null && gear.length > 1 && GameData.item(gear[1]) != null) {
                GameData.Item cloth = GameData.item(gear[1]);
                drawPattern(c, -34f * s, y + bob - 6f * s, 68f * s, 52f * s,
                        CatalogArt.pattern(cloth), CatalogArt.secondary(cloth));
            }
            if (gear != null && gear.length > 4 && GameData.item(gear[4]) != null)
                drawBmp(c, AssetCatalog.charLayer("shoes", 0, pIdx, el), dx, dy, size, size,
                        CatalogArt.primary(GameData.item(gear[4])), 255);
            if (gear != null && gear.length > 3 && GameData.item(gear[3]) != null)
                drawBmp(c, AssetCatalog.charLayer("gloves", 0, pIdx, el), dx, dy, size, size,
                        CatalogArt.primary(GameData.item(gear[3])), 255);
            if (gear != null && gear.length > 5 && GameData.item(gear[5]) != null)
                drawBmp(c, AssetCatalog.charLayer("amulet", 0, pIdx, el), dx, dy, size, size,
                        CatalogArt.primary(GameData.item(gear[5])), 255);
            drawBmp(c, AssetCatalog.charLayer("hair", gender, pIdx, el), dx, dy, size, size,
                    hair, 255);
            drawBmp(c, AssetCatalog.charLayer("headband", gender, pIdx, el), dx, dy, size, size,
                    bandCol, 255);
            drawBmp(c, AssetCatalog.charLayer("plate", gender, pIdx, el), dx, dy, size, size);
            if (gear != null && gear.length > 0 && CatalogArt.isWeapon(gear[0])) {
                float hx = (pIdx == 1 ? 92f : 62f) * s;
                float hy = y + bob + (pIdx == 1 ? -48f : 24f) * s;
                float ws = 168f * s;
                c.save();
                c.translate(hx, hy);
                c.rotate(pIdx == 1 ? -22 : 14);
                drawBmp(c, AssetCatalog.weapon(CatalogArt.variantOf(GameData.item(gear[0]))),
                        -ws * 0.38f, -ws / 2f, ws, ws);
                c.restore();
            }
            c.restore();
            return true;
        }

        /** Panel perkamen orisinal: gradasi kertas, bingkai ganda, sudut gulungan. */
        void parchment(Canvas c, float x, float y, float w, float h) {
            if (graphicsQuality == GraphicsQuality.LOW && screen == S_BATTLE) {
                // Panel hasil pertarungan digambar tiap frame: Low
                // cukup bidang opak + bingkai, tanpa tumpukan bitmap.
                roundRect(c, x, y, w, h, 0xFFFFF3D6);
                strokeRound(c, x, y, w, h, 0xFF6D3B12, 5);
                strokeRound(c, x + 10, y + 10, w - 20, h - 20, 0xFFC89B5A, 2);
                return;
            }
            if (assetExists("ui_parchment.webp")) {
                if (graphicsQuality != GraphicsQuality.LOW)
                    roundRect(c, x + 6, y + 10, w, h, 0x77000000);
                drawBmp(c, "ui_wood.webp", x - 14, y - 12, w + 28, h + 24);
                drawBmp(c, "ui_parchment.webp", x, y, w, h);
                strokeRound(c, x, y, w, h, 0xFF6D3B12, 5);
                strokeRound(c, x + 10, y + 10, w - 20, h - 20, 0xFFC89B5A, 2);
                circle(c, x + 26, y + 26, 5, 0xFFC62828);
                circle(c, x + w - 26, y + 26, 5, 0xFFC62828);
                circle(c, x + 26, y + h - 26, 5, 0xFFC62828);
                circle(c, x + w - 26, y + h - 26, 5, 0xFFC62828);
                return;
            }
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
            String key = (int) maxW + ":" + (int) size + ":" + maxLines + ":" + s;
            String[] lines = wrapCache.get(key);
            if (lines == null) {
                java.util.List<String> out = new ArrayList<>();
                String[] words = s.split(" ");
                StringBuilder lineB = new StringBuilder();
                for (String w : words) {
                    String trial = lineB.length() == 0 ? w : lineB + " " + w;
                    if (textWidth(trial, size) > maxW && lineB.length() > 0) {
                        out.add(lineB.toString());
                        if (out.size() >= maxLines) break;
                        lineB = new StringBuilder(w);
                    } else {
                        lineB = new StringBuilder(trial);
                    }
                }
                if (lineB.length() > 0 && out.size() < maxLines)
                    out.add(lineB.toString());
                lines = out.toArray(new String[0]);
                if (wrapCache.size() > 256) wrapCache.clear();
                wrapCache.put(key, lines);
            }
            for (int i = 0; i < lines.length; i++)
                text(c, lines[i], x, y + i * (size + 6), size, color, false);
        }

        void drawSkyFestival(Canvas c, boolean arena) {
            if (drawBmp(c, AssetCatalog.background(arena ? "festival" : "village"),
                    0, 0, DW, DH)) return;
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
            long cloudT = GraphicsQuality.animatedBackground(graphicsQuality) ? t : 0;
            drawCloud(c, 220 + (cloudT / 90) % 60, 84, 1f);
            drawCloud(c, 620 - (cloudT / 120) % 50, 58, 0.75f);
            drawCloud(c, 900 + (cloudT / 140) % 40, 150, 0.6f);
            // Kembang api festival (mati di Low)
            for (int i = 0; i < (GraphicsQuality.animatedBackground(graphicsQuality) ? 5 : 0); i++) {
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
            // Burung jauh + garis punggung gunung
            for (int i = 0; i < 5; i++) {
                float bx = 300 + i * 150 + (t / 60 + i * 40) % 70;
                float by = 120 + (i % 3) * 34;
                float flap = (float) Math.sin(t / 160.0 + i) * 5;
                line(c, bx - 13, by + flap, bx, by - 4, 0xAA2B1A3E, 3.5f);
                line(c, bx, by - 4, bx + 13, by + flap, 0xAA2B1A3E, 3.5f);
            }
            line(c, 230, 238, 120, 360, 0x665A6BA8, 4);
            line(c, 1030, 212, 900, 356, 0x665A6BA8, 4);
            line(c, 560, 318, 430, 404, 0x556E8C40, 4);
            drawTree(c, 1196, 448, 1.15f, 0xFF2E6B34);
            drawTree(c, 1128, 462, 0.8f, 0xFF3E7D3A);
            // Kelopak sakura beterbangan (desa) / kunang-kunang (arena);
            // Low mematikan, Medium mengurangi (v2.5.0).
            for (int i = 0; i < GraphicsQuality.particleCount(22, graphicsQuality); i++) {
                float px = (i * 173 + t / 14) % 1300 - 10;
                float py = 180 + (i * 61 + t / 30) % 430;
                if (arena) {
                    circle(c, px, py, 3.2f, 0xCCFFD54F);
                } else {
                    oval(c, px, py, 7, 4.5f, 0xCCF8BBD0);
                    oval(c, px - 2, py - 2, 3.5f, 2.5f, 0xFFFCE4EC);
                }
            }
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
            oval(c, x, y + 4 * s, 44 * s, 9 * s, 0x33000000);
            line(c, x, y, x - 6 * s, y - 92 * s, 0xFF5D4037, 17 * s);
            line(c, x - 4 * s, y - 8 * s, x - 8 * s, y - 70 * s, 0xFF795548, 5 * s);
            line(c, x + 4 * s, y - 20 * s, x - 2 * s, y - 58 * s, 0xFF4E342E, 4 * s);
            line(c, x - 4 * s, y - 58 * s, x - 44 * s, y - 104 * s, 0xFF5D4037, 10 * s);
            line(c, x - 4 * s, y - 70 * s, x + 40 * s, y - 118 * s, 0xFF5D4037, 10 * s);
            circle(c, x - 46 * s, y - 118 * s, 42 * s, Art.shade(leaf, -0.12f));
            circle(c, x + 44 * s, y - 128 * s, 46 * s, leaf);
            circle(c, x, y - 158 * s, 56 * s, Art.shade(leaf, 0.10f));
            circle(c, x - 20 * s, y - 176 * s, 30 * s, Art.shade(leaf, 0.22f));
            for (int i = 0; i < 7; i++)
                circle(c, x + ((i * 37) % 90 - 45) * s, y - (112 + (i * 23) % 70) * s, 6 * s, 0xFFF48FB1);
            // Daun kecil berlapis + titik cahaya di tajuk
            for (int i = 0; i < 14; i++) {
                float lx = x + ((i * 41) % 116 - 58) * s;
                float ly = y - (104 + (i * 29) % 86) * s;
                oval(c, lx, ly, 10 * s, 7 * s,
                        Art.shade(leaf, i % 3 == 0 ? 0.32f : i % 3 == 1 ? 0.14f : -0.08f));
            }
            circle(c, x - 30 * s, y - 150 * s, 5 * s, 0xFFFFD54F);
            circle(c, x + 36 * s, y - 122 * s, 5 * s, 0xFFFFD54F);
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
            if (drawCharSprite(c, x, y, s, gender, hair, outfit, headband, facing, hurt, t,
                    element, pose, null)) return;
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
            // Rumbai + titik motif di ujung syal berkibar
            for (int i = 0; i < 4; i++) {
                float fx = x - (58 * s + sway - i * 3 * s) * facing;
                line(c, fx, y + 8 * s + sway, fx - 6 * s * facing, y + 24 * s + sway,
                        Art.shade(trim, -0.25f), 3.5f * s);
                circle(c, x - (30 + i * 9) * s * facing, y - 16 * s + sway * 0.6f,
                        2.6f * s, 0xAAFFFFFF);
            }
            // Kaki: celana, balutan, sandal
            float step = pose == 1 ? 16f * s : 0f;
            line(c, x - 13 * s, y + 36 * s, x - 22 * s, y + 68 * s, 0xFF37474F, 16 * s);
            line(c, x + 14 * s, y + 36 * s, x + (26 * s + step) * facing, y + 68 * s, 0xFF37474F, 16 * s);
            line(c, x - 20 * s, y + 58 * s, x - 24 * s, y + 68 * s, 0xFFECEFF1, 13 * s);
            line(c, x + (23 * s + step) * facing, y + 58 * s, x + (26 * s + step) * facing, y + 68 * s,
                    0xFFECEFF1, 13 * s);
            oval(c, x - 24 * s, y + 73 * s, 15 * s, 6 * s, 0xFF6D4C41);
            oval(c, x + (29 * s + step) * facing, y + 73 * s, 15 * s, 6 * s, 0xFF6D4C41);
            // Balutan bersilang + tali sandal + lipatan celana
            line(c, x - 27 * s, y + 56 * s, x - 17 * s, y + 68 * s, 0xFFB0BEC5, 3 * s);
            line(c, x - 17 * s, y + 56 * s, x - 27 * s, y + 68 * s, 0xFFB0BEC5, 3 * s);
            line(c, x + (20 * s + step) * facing, y + 56 * s,
                    x + (30 * s + step) * facing, y + 68 * s, 0xFFB0BEC5, 3 * s);
            line(c, x + (30 * s + step) * facing, y + 56 * s,
                    x + (20 * s + step) * facing, y + 68 * s, 0xFFB0BEC5, 3 * s);
            line(c, x - 24 * s, y + 70 * s, x - 18 * s, y + 62 * s, 0xFF8D5A2B, 3.5f * s);
            line(c, x - 18 * s, y + 44 * s, x - 22 * s, y + 56 * s, 0xFF263238, 3 * s);
            line(c, x + 18 * s, y + 44 * s, x + (22 * s + step) * facing, y + 56 * s,
                    0xFF263238, 3 * s);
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
            // Jahitan kerah V + lipatan kain + bayangan sisi baju
            for (int i = 0; i < 4; i++) {
                line(c, x - (12 - i * 3) * s + lean, y + (-19 + i * 6) * s,
                        x - (8 - i * 3) * s + lean, y + (-17 + i * 6) * s, trim, 3 * s);
                line(c, x + (12 - i * 3) * s + lean, y + (-19 + i * 6) * s,
                        x + (8 - i * 3) * s + lean, y + (-17 + i * 6) * s, trim, 3 * s);
            }
            poly(c, (outfitDark & 0x00FFFFFF) | 0x55000000,
                    x + 18 * s + lean, y - 20 * s, x + 33 * s + lean * 0.4f, y + 44 * s,
                    x + 22 * s + lean * 0.4f, y + 44 * s, x + 12 * s + lean, y - 6 * s);
            line(c, x - 20 * s + lean, y + 8 * s, x - 24 * s + lean, y + 40 * s,
                    outfitDark, 3.5f * s);
            line(c, x + 20 * s + lean, y + 8 * s, x + 24 * s + lean, y + 40 * s,
                    outfitDark, 3.5f * s);
            line(c, x - 33 * s + lean * 0.4f, y + 42 * s, x + 33 * s + lean * 0.4f,
                    y + 42 * s, trim, 4.5f * s);
            // Lambang elemen kecil di dada
            drawGlyph(c, x + lean, y + 2 * s, 9 * s, element, trim);
            // Ikat pinggang + knot + kantong gulungan
            line(c, x - 31 * s, y + 20 * s, x + 31 * s, y + 20 * s, 0xFF4E342E, 11 * s);
            line(c, x - 31 * s, y + 17 * s, x + 31 * s, y + 17 * s, trim, 4 * s);
            circle(c, x + lean, y + 20 * s, 7 * s, 0xFFFFD54F);
            roundRect(c, x - 34 * s, y + 24 * s, 20 * s, 24 * s, 0xFF8D5A2B);
            roundRect(c, x - 34 * s, y + 24 * s, 20 * s, 8 * s, 0xFF6D3B12);
            circle(c, x - 24 * s, y + 36 * s, 3.5f * s, 0xFFFFD54F);
            line(c, x - 31 * s, y + 44 * s, x - 17 * s, y + 44 * s, 0xFFFFD54F, 2.5f * s);
            oval(c, x + 26 * s, y + 30 * s, 8 * s, 13 * s, 0xFFFFF3D6);
            oval(c, x + 26 * s, y + 21 * s, 6 * s, 4 * s, 0xFFE8DCC4);
            strokeCircle(c, x + 26 * s, y + 21 * s, 3.5f * s, 0xFFC89B5A, 2 * s);
            line(c, x + 26 * s, y + 20 * s, x + 26 * s, y + 40 * s, 0xFFC62828, 4 * s);
            circle(c, x + lean, y + 20 * s, 3.5f * s, 0xFF8D6E00);
            // Lengan belakang + pelindung
            line(c, x - 24 * s * facing + lean, y - 12 * s, x - 46 * s * facing, y + 18 * s, outfitDark, 16 * s);
            line(c, x - 40 * s * facing, y + 8 * s, x - 46 * s * facing, y + 18 * s, 0xFF90A4AE, 13 * s);
            line(c, x - 38 * s * facing, y + 4 * s, x - 44 * s * facing, y + 14 * s, trim, 5 * s);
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
            line(c, cx - 15 * s, y - 84 * s, cx + 15 * s, y - 84 * s, 0x88FFFFFF, 2.5f * s);
            // Telinga dalam, bayangan leher, helai rambut lepas berayun
            oval(c, cx - 45 * s, y - 56 * s, 4.5f * s, 6 * s, 0xFFE8A87C);
            oval(c, cx + 45 * s, y - 56 * s, 4.5f * s, 6 * s, 0xFFE8A87C);
            oval(c, cx, y - 18 * s, 20 * s, 7 * s, 0x33D89A62);
            float hairSway = (float) Math.sin(t / 300.0 + x) * 3f * s;
            line(c, cx - 40 * s, y - 82 * s, cx - 46 * s + hairSway, y - 48 * s,
                    Art.shade(hair, 0.18f), 5 * s);
            line(c, cx + 40 * s, y - 82 * s, cx + 46 * s + hairSway, y - 48 * s,
                    Art.shade(hair, 0.18f), 5 * s);
            line(c, cx - 24 * s, y - 96 * s, cx - 30 * s + hairSway, y - 74 * s,
                    Art.shade(hair, 0.38f), 4 * s);
            line(c, cx + 22 * s, y - 98 * s, cx + 28 * s + hairSway, y - 76 * s,
                    Art.shade(hair, 0.38f), 4 * s);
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
                oval(c, cx - 16 * s + ex, y - 48 * s, 8 * s, 11 * s, 0xFFFFFFFF);
                oval(c, cx + 16 * s + ex, y - 48 * s, 8 * s, 11 * s, 0xFFFFFFFF);
                oval(c, cx - 16 * s + ex, y - 48 * s, 6 * s, 9.5f * s, Art.accent(element));
                oval(c, cx + 16 * s + ex, y - 48 * s, 6 * s, 9.5f * s, Art.accent(element));
                oval(c, cx - 16 * s + ex, y - 48 * s, 3.6f * s, 6.5f * s, 0xFF263238);
                oval(c, cx + 16 * s + ex, y - 48 * s, 3.6f * s, 6.5f * s, 0xFF263238);
                if (gender == 1) { // bulu mata
                    line(c, cx - 23 * s + ex, y - 54 * s, cx - 27 * s + ex, y - 58 * s,
                            0xFF263238, 3.5f * s);
                    line(c, cx + 23 * s + ex, y - 54 * s, cx + 27 * s + ex, y - 58 * s,
                            0xFF263238, 3.5f * s);
                }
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
        /**
         * Aksesori visual Toko Gaya (orisinal, digambar prosedural di
         * dalam komposit 1 bitmap): sayap/ekor di belakang badan,
         * kacamata/syal/mahkota/aura di depan.
         */
        void drawAccessory(Canvas c, float x, float y, float s,
                           int accessory, boolean behind) {
            V29.StyleItem st = V29.style(accessory);
            if (st == null || st.kind != 3) return;
            int col = st.color;
            switch (accessory) {
                case 18: // Kacamata Bintang
                    if (behind) return;
                    circle(c, x - 30 * s, y - 72 * s, 24 * s, 0x66B3E5FC);
                    circle(c, x + 30 * s, y - 72 * s, 24 * s, 0x66B3E5FC);
                    strokeCircle(c, x - 30 * s, y - 72 * s, 24 * s, col, 6 * s);
                    strokeCircle(c, x + 30 * s, y - 72 * s, 24 * s, col, 6 * s);
                    line(c, x - 6 * s, y - 74 * s, x + 6 * s, y - 74 * s,
                            col, 6 * s);
                    textCenter(c, "★", x - 54 * s, y - 88 * s, 30 * s,
                            0xFFFFD54F, true);
                    textCenter(c, "★", x + 54 * s, y - 88 * s, 30 * s,
                            0xFFFFD54F, true);
                    break;
                case 19: { // Syal Lentera
                    if (behind) return;
                    oval(c, x, y - 34 * s, 48 * s, 13 * s, col);
                    oval(c, x, y - 22 * s, 44 * s, 12 * s, 0xFFFF8F00);
                    roundRect(c, x + 28 * s, y - 18 * s, 24 * s, 58 * s, col);
                    circle(c, x + 40 * s, y + 52 * s, 13 * s, 0xFFFFD54F);
                    circle(c, x + 40 * s, y + 52 * s, 7 * s, 0xFFFF8F00);
                    break;
                }
                case 20: // Topi Daun Lebar
                    if (behind) return;
                    oval(c, x, y - 118 * s, 96 * s, 22 * s, col);
                    oval(c, x, y - 132 * s, 52 * s, 30 * s, 0xFF2E7D32);
                    line(c, x - 88 * s, y - 118 * s, x + 88 * s, y - 118 * s,
                            0xFF1B5E20, 4 * s);
                    circle(c, x + 62 * s, y - 128 * s, 10 * s, 0xFFF48FB1);
                    circle(c, x - 58 * s, y - 124 * s, 8 * s, 0xFFFFD54F);
                    break;
                case 21: // Anting Kristal Arus
                    if (behind) return;
                    poly(c, col, x - 58 * s, y - 62 * s, x - 44 * s,
                            y - 34 * s, x - 58 * s, y - 8 * s, x - 72 * s,
                            y - 34 * s);
                    poly(c, col, x + 58 * s, y - 62 * s, x + 72 * s,
                            y - 34 * s, x + 58 * s, y - 8 * s, x + 44 * s,
                            y - 34 * s);
                    circle(c, x - 58 * s, y - 66 * s, 6 * s, 0xFFFFFFFF);
                    circle(c, x + 58 * s, y - 66 * s, 6 * s, 0xFFFFFFFF);
                    break;
                case 22: // Topeng Setengah Bulan
                    if (behind) return;
                    oval(c, x + 26 * s, y - 72 * s, 42 * s, 52 * s, col);
                    oval(c, x + 30 * s, y - 80 * s, 10 * s, 7 * s,
                            0xFF263238);
                    textCenter(c, "☾", x + 34 * s, y - 40 * s, 34 * s,
                            0xFF6A1B9A, true);
                    break;
                case 23: // Mahkota Mini Emas
                    if (behind) return;
                    poly(c, 0xFFFFC107,
                            x - 52 * s, y - 118 * s, x - 52 * s, y - 158 * s,
                            x - 26 * s, y - 132 * s, x, y - 168 * s,
                            x + 26 * s, y - 132 * s, x + 52 * s, y - 158 * s,
                            x + 52 * s, y - 118 * s);
                    circle(c, x, y - 132 * s, 10 * s, 0xFFE53935);
                    circle(c, x - 34 * s, y - 130 * s, 7 * s, 0xFF1E88E5);
                    circle(c, x + 34 * s, y - 130 * s, 7 * s, 0xFF43A047);
                    break;
                default:
                    break;
            }
        }

        void drawPet(Canvas c, float x, float y, float s, int petId, long t) {
            drawPetStage(c, x, y, s, petId, 0, t);
        }

        /** Hewan dengan tahap evolusi (gambar + ukuran naik per tahap). */
        void drawPetStage(Canvas c, float x, float y, float s, int petId,
                          int stage, long t) {
            if (petId < 0 || petId >= GameData.PETS.length) return;
            String asset = AssetCatalog.petEvo(petId, stage);
            if (assetExists(asset)) {
                float bobP = (float) Math.sin(t / 220.0) * 5f * s;
                float size = 148f * s * (stage == 2 ? 1.22f
                        : stage == 1 ? 1.11f : 1f);
                drawBmp(c, asset, x - size / 2f,
                        y + bobP + 50f * s - size, size, size);
                return;
            }
            drawPetProcedural(c, x, y, s, petId, t);
        }

        void drawPetProcedural(Canvas c, float x, float y, float s, int petId, long t) {
            if (petId < 0 || petId >= GameData.PETS.length) return;
            if (assetExists(AssetCatalog.pet(petId))) {
                float bobP = (float) Math.sin(t / 220.0) * 5f * s;
                float size = 148f * s;
                drawBmp(c, AssetCatalog.pet(petId), x - size / 2f,
                        y + bobP + 50f * s - size, size, size);
                return;
            }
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
            boolean rasterIcon = drawBmp(c, AssetCatalog.skillIcon(s.id),
                    x - r * 1.08f, y - r * 1.08f, r * 2.16f, r * 2.16f);
            if (!rasterIcon) {
            circle(c, x + 2, y + 3, r, 0x55000000);
            circle(c, x, y, r, s.event ? 0xFF4A148C : Art.dark(s.element));
            circle(c, x, y, r * 0.88f, s.event ? 0xFFAB47BC : Art.accent(s.element));
            circle(c, x, y, r * 0.70f, s.event ? 0xFFE1BEE7 : Art.light(s.element));
            oval(c, x - r * 0.28f, y - r * 0.44f, r * 0.40f, r * 0.24f, 0x66FFFFFF);
            strokeCircle(c, x, y, r, 0xFFFFD54F, Math.max(2f, r * 0.11f));
            int kind = Art.skillIconKind(s.id);
            if (kind <= 4) {
                drawGlyph(c, x, y, r * 0.52f, s.element, Art.dark(s.element));
            } else {
                drawGeneralSkillGlyph(c, x, y, r * 0.55f, kind);
            }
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
            int tier = s.event ? 3 : Art.skillTier(s.id);
            for (int i = 0; i <= tier; i++)
                circle(c, x + (i - tier / 2f) * r * 0.30f, y + r * 0.92f, r * 0.10f, 0xFFFFD54F);
        }

        /** Lambang jurus umum/eksklusif/event (kind 5..30), digambar sendiri. */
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
                case 17: // Tarian Daun Ujian: cincin daun
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        drawGlyph(c, x + (float) Math.cos(a) * r * 0.62f,
                                y + (float) Math.sin(a) * r * 0.62f, r * 0.34f, 4, 0xFF2E7D32);
                    }
                    textCenter(c, "🏅", x, y + r * 0.3f, r * 0.8f, 0xFF2E7D32, true);
                    break;
                case 18: // Rantai Bayangan: mata rantai
                    for (int i = 0; i < 5; i++)
                        strokeCircle(c, x + (i - 2) * r * 0.36f, y + (i % 2 == 0 ? -1 : 1) * r * 0.22f,
                                r * 0.24f, 0xFF263238, r * 0.14f);
                    break;
                case 19: // Sembilan Klon: tiga topeng
                    for (int i = -1; i <= 1; i++) {
                        oval(c, x + i * r * 0.55f, y, r * 0.30f, r * 0.42f, 0xFFFFF3D6);
                        oval(c, x + i * r * 0.55f - r * 0.11f, y - r * 0.12f, r * 0.07f, r * 0.11f, 0xFF263238);
                        oval(c, x + i * r * 0.55f + r * 0.11f, y - r * 0.12f, r * 0.07f, r * 0.11f, 0xFF263238);
                    }
                    break;
                case 20: // Segel Lima Elemen: lima titik elemen
                    for (int i = 0; i < 5; i++) {
                        double a = -Math.PI / 2 + i * 2 * Math.PI / 5;
                        circle(c, x + (float) Math.cos(a) * r * 0.58f,
                                y + (float) Math.sin(a) * r * 0.58f, r * 0.26f, Art.accent(i));
                    }
                    textCenter(c, "✸", x, y + r * 0.32f, r * 0.9f, 0xFF6A1B9A, true);
                    break;
                case 21: // Gulungan Badai: gulungan + garis badai
                    roundRect(c, x - r * 0.85f, y - r * 0.8f, r * 0.55f, r * 1.6f, 0xFFFFF3D6);
                    strokeRound(c, x - r * 0.85f, y - r * 0.8f, r * 0.55f, r * 1.6f, 0xFF0277BD, r * 0.12f);
                    for (int i = 0; i < 3; i++)
                        line(c, x - r * 0.1f, y + (i - 1) * r * 0.45f,
                                x + r * 0.85f, y + (i - 1) * r * 0.45f - r * 0.18f, 0xFF0277BD, r * 0.18f);
                    break;
                case 22: // Cakar Gerhana: bulan + cakaran
                    circle(c, x - r * 0.3f, y - r * 0.35f, r * 0.42f, 0xFFFFF8E1);
                    circle(c, x - r * 0.12f, y - r * 0.48f, r * 0.36f, ink);
                    for (int i = -1; i <= 1; i++)
                        line(c, x - r * 0.7f, y + i * r * 0.34f, x + r * 0.8f,
                                y + i * r * 0.34f + r * 0.3f, 0xFF558B2F, r * 0.16f);
                    break;
                case 23: // Hantaman Langit Retak: retakan langit + tinju meteor
                    poly(c, 0xFFFFD54F, x - r * 0.15f, y - r * 0.95f, x + r * 0.18f, y - r * 0.28f,
                            x - r * 0.08f, y - r * 0.18f, x + r * 0.35f, y + r * 0.42f,
                            x - r * 0.18f, y + r * 0.02f, x - r * 0.5f, y + r * 0.28f,
                            x - r * 0.34f, y - r * 0.22f, x - r * 0.72f, y - r * 0.42f);
                    circle(c, x + r * 0.48f, y + r * 0.58f, r * 0.34f, 0xFFEF6C00);
                    circle(c, x + r * 0.48f, y + r * 0.58f, r * 0.18f, 0xFFFFF8E1);
                    break;
                case 24: // Benteng Cermin Langit: perisai cermin berlapis
                    poly(c, 0xFFB3E5FC, x, y - r * 0.9f, x + r * 0.72f, y - r * 0.55f,
                            x + r * 0.58f, y + r * 0.45f, x, y + r * 0.92f,
                            x - r * 0.58f, y + r * 0.45f, x - r * 0.72f, y - r * 0.55f);
                    poly(c, 0xFFFFFFFF, x, y - r * 0.62f, x + r * 0.42f, y - r * 0.38f,
                            x + r * 0.34f, y + r * 0.3f, x, y + r * 0.62f,
                            x - r * 0.34f, y + r * 0.3f, x - r * 0.42f, y - r * 0.38f);
                    line(c, x - r * 0.3f, y + r * 0.42f, x + r * 0.34f, y - r * 0.42f,
                            0xFF81D4FA, r * 0.16f);
                    break;
                case 25: // Tusukan Bintang Jatuh: bintang + lintasan tajam
                    textCenter(c, "★", x - r * 0.38f, y - r * 0.18f, r * 1.15f,
                            0xFFFFD54F, true);
                    poly(c, 0xFFFFFFFF, x - r * 0.12f, y + r * 0.18f,
                            x + r * 0.95f, y + r * 0.88f, x + r * 0.18f, y + r * 0.48f);
                    line(c, x - r * 0.75f, y - r * 0.82f, x - r * 0.38f, y - r * 0.48f,
                            0xFFFF8F00, r * 0.18f);
                    break;
                case 26: // Segel Rantai Waktu: jam + rantai
                    strokeCircle(c, x, y, r * 0.66f, 0xFF4A148C, r * 0.18f);
                    line(c, x, y, x, y - r * 0.48f, 0xFF4A148C, r * 0.16f);
                    line(c, x, y, x + r * 0.42f, y + r * 0.22f, 0xFF4A148C, r * 0.16f);
                    for (int i = 0; i < 4; i++)
                        strokeCircle(c, x - r * 0.78f + i * r * 0.52f,
                                y + r * 0.78f - (i % 2) * r * 0.18f,
                                r * 0.2f, 0xFF78909C, r * 0.12f);
                    break;
                case 27: // Akar Bulan Penghisap: bulan + akar
                    circle(c, x - r * 0.28f, y - r * 0.42f, r * 0.46f, 0xFFFFF8E1);
                    circle(c, x - r * 0.08f, y - r * 0.56f, r * 0.4f, ink);
                    for (int i = -1; i <= 1; i++) {
                        line(c, x + i * r * 0.32f, y + r * 0.05f,
                                x + i * r * 0.58f, y + r * 0.88f, 0xFF33691E, r * 0.18f);
                        drawGlyph(c, x + i * r * 0.58f, y + r * 0.82f, r * 0.28f,
                                4, 0xFF66BB6A);
                    }
                    textCenter(c, "+", x + r * 0.58f, y - r * 0.28f, r * 0.8f,
                            0xFF2E7D32, true);
                    break;
                case 28: // Kabut Bara Beracun: kabut ungu + bara
                    for (int i = 0; i < 5; i++)
                        circle(c, x + (i - 2) * r * 0.36f,
                                y + (i % 2 == 0 ? -r * 0.18f : r * 0.12f),
                                r * 0.42f, i % 2 == 0 ? 0xFF7B1FA2 : 0xFFAB47BC);
                    for (int i = 0; i < 4; i++)
                        drawGlyph(c, x + (i - 1.5f) * r * 0.42f, y + r * 0.58f,
                                r * 0.3f, 0, 0xFFFF7043);
                    break;
                case 29: // Gembok Chakra Langit: gembok + segel
                    roundRect(c, x - r * 0.58f, y - r * 0.05f, r * 1.16f, r * 0.95f,
                            0xFFFFD54F);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(r * 0.2f); paint.setColor(0xFF78909C);
                    c.drawArc(new RectF(x - r * 0.45f, y - r * 0.85f,
                            x + r * 0.45f, y + r * 0.15f), 180, 180, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    circle(c, x, y + r * 0.34f, r * 0.2f, 0xFF4A148C);
                    line(c, x, y + r * 0.42f, x, y + r * 0.72f, 0xFF4A148C, r * 0.16f);
                    break;
                case 30: // Bayangan Cermin Pembalas: dua siluet berlawanan
                    circle(c, x - r * 0.42f, y - r * 0.38f, r * 0.34f, 0xFF263238);
                    oval(c, x - r * 0.42f, y + r * 0.42f, r * 0.38f, r * 0.5f, 0xFF263238);
                    circle(c, x + r * 0.42f, y - r * 0.38f, r * 0.34f, 0xFFB3E5FC);
                    oval(c, x + r * 0.42f, y + r * 0.42f, r * 0.38f, r * 0.5f, 0xFFB3E5FC);
                    line(c, x, y - r * 0.85f, x, y + r * 0.88f, 0xFFFFD54F, r * 0.14f);
                    break;
                case 31: // Pukulan gerbang: kepalan + gerbang desa
                    poly(c, 0xFF8D5A2B, x - r * 0.85f, y - r * 0.75f, x + r * 0.85f, y - r * 0.75f,
                            x + r * 0.6f, y - r * 0.45f, x - r * 0.6f, y - r * 0.45f);
                    oval(c, x, y + r * 0.25f, r * 0.62f, r * 0.55f, 0xFFFFCC99);
                    for (int i = 0; i < 4; i++)
                        circle(c, x + (i - 1.5f) * r * 0.34f, y - r * 0.18f, r * 0.22f, 0xFFFFCC99);
                    break;
                case 32: // Tendangan putar bambu: kaki + ruas bambu
                    for (int i = 0; i < 3; i++)
                        roundRect(c, x - r * 0.8f + i * r * 0.55f, y - r * 0.8f,
                                r * 0.3f, r * 1.5f, i % 2 == 0 ? 0xFF66BB6A : 0xFF2E7D32);
                    poly(c, ink, x - r * 0.7f, y + r * 0.55f, x + r * 0.75f, y - r * 0.35f,
                            x + r * 0.85f, y + r * 0.05f, x - r * 0.35f, y + r * 0.85f);
                    break;
                case 33: // Kuda-kuda batu: dua kaki kokoh + batu
                    poly(c, 0xFF78909C, x - r * 0.75f, y + r * 0.8f, x - r * 0.3f, y - r * 0.15f,
                            x + r * 0.05f, y + r * 0.8f);
                    poly(c, 0xFF546E7A, x + r * 0.05f, y + r * 0.8f, x + r * 0.4f, y - r * 0.15f,
                            x + r * 0.8f, y + r * 0.8f);
                    circle(c, x, y - r * 0.5f, r * 0.34f, 0xFFFFD54F);
                    break;
                case 34: // Napas pendekar: lingkaran napas + plus
                    strokeCircle(c, x, y, r * 0.72f, 0xFF66BB6A, r * 0.2f);
                    strokeCircle(c, x, y, r * 0.42f, 0xFFA5D6A7, r * 0.16f);
                    textCenter(c, "+", x, y + r * 0.38f, r * 1.1f, 0xFF2E7D32, true);
                    break;
                case 35: // Siku senyap: siku tajam + kilat kecil
                    poly(c, 0xFFFFCC99, x - r * 0.8f, y - r * 0.65f, x + r * 0.25f, y - r * 0.05f,
                            x - r * 0.8f, y + r * 0.6f, x - r * 0.35f, y);
                    drawGlyph(c, x + r * 0.55f, y - r * 0.35f, r * 0.45f, 2, 0xFFFFD54F);
                    break;
                case 36: // Hantaman akar gunung: akar + retakan
                    for (int i = -1; i <= 1; i++)
                        line(c, x + i * r * 0.3f, y - r * 0.8f, x + i * r * 0.62f,
                                y + r * 0.45f, 0xFF33691E, r * 0.2f);
                    poly(c, 0xFF4E342E, x - r * 0.85f, y + r * 0.85f, x - r * 0.2f, y + r * 0.4f,
                            x + r * 0.15f, y + r * 0.7f, x + r * 0.5f, y + r * 0.35f,
                            x + r * 0.85f, y + r * 0.85f);
                    break;
                case 37: // Kabut mimpi: awan + bulan sabit
                    circle(c, x + r * 0.35f, y - r * 0.45f, r * 0.4f, 0xFFFFF8E1);
                    circle(c, x + r * 0.55f, y - r * 0.58f, r * 0.34f, ink);
                    for (int i = 0; i < 4; i++)
                        circle(c, x + (i - 1.5f) * r * 0.42f, y + r * 0.35f, r * 0.38f,
                                i % 2 == 0 ? 0xFFB39DDB : 0xFF9575CD);
                    break;
                case 38: // Lonceng sunyi: lonceng kuil
                    poly(c, 0xFFFFD54F, x - r * 0.55f, y + r * 0.45f, x - r * 0.35f, y - r * 0.45f,
                            x + r * 0.35f, y - r * 0.45f, x + r * 0.55f, y + r * 0.45f);
                    roundRect(c, x - r * 0.7f, y + r * 0.4f, r * 1.4f, r * 0.22f, 0xFF8D5A2B);
                    circle(c, x, y + r * 0.78f, r * 0.18f, 0xFF6D3B12);
                    break;
                case 39: // Bunga tidur: kelopak melingkar
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        oval(c, x + (float) Math.cos(a) * r * 0.45f,
                                y + (float) Math.sin(a) * r * 0.45f,
                                r * 0.34f, r * 0.24f, 0xFFF48FB1);
                    }
                    circle(c, x, y, r * 0.26f, 0xFFFFD54F);
                    break;
                case 40: // Cermin kabut: cermin oval berkilau
                    oval(c, x, y, r * 0.62f, r * 0.85f, 0xFFB3E5FC);
                    oval(c, x - r * 0.18f, y - r * 0.3f, r * 0.2f, r * 0.34f, 0xFFFFFFFF);
                    strokeCircle(c, x, y, r * 0.8f, 0xFFFFD54F, r * 0.12f);
                    break;
                case 41: // Bisikan sumur: sumur + gelombang suara
                    roundRect(c, x - r * 0.62f, y - r * 0.1f, r * 1.24f, r * 0.85f, 0xFF78909C);
                    oval(c, x, y - r * 0.12f, r * 0.62f, r * 0.2f, 0xFF263238);
                    for (int i = 0; i < 3; i++)
                        strokeCircle(c, x, y - r * 0.55f, r * (0.25f + i * 0.22f),
                                0xFF9575CD, r * 0.1f);
                    break;
                case 42: // Gerbang mimpi terbalik: gerbang ungu terbalik
                    poly(c, 0xFF6A1B9A, x - r * 0.85f, y + r * 0.75f, x + r * 0.85f, y + r * 0.75f,
                            x + r * 0.55f, y + r * 0.42f, x - r * 0.55f, y + r * 0.42f);
                    roundRect(c, x - r * 0.62f, y - r * 0.7f, r * 0.24f, r * 1.15f, 0xFF4527A0);
                    roundRect(c, x + r * 0.38f, y - r * 0.7f, r * 0.24f, r * 1.15f, 0xFF4527A0);
                    circle(c, x, y - r * 0.2f, r * 0.24f, 0xFFCE93D8);
                    break;
                default: // Fokus alam: mata + daun
                    oval(c, x, y, r * 0.9f, r * 0.55f, 0xFFFFFFFF);
                    circle(c, x, y, r * 0.34f, 0xFF2E7D32);
                    circle(c, x, y, r * 0.16f, 0xFF263238);
                    drawGlyph(c, x + r * 0.55f, y - r * 0.62f, r * 0.4f, 4, 0xFF66BB6A);
            }
        }

        // ================= Katalog gambar orisinal v2.0.0 =================
        /** Bingkai kartu katalog dengan warna kelangkaan + kilau. */
        void catalogFrame(Canvas c, float x, float y, float w, float h, int rarity, boolean sel) {
            roundRect(c, x + 3, y + 5, w, h, 0x55000000);
            // Gradasi kertas tiga tingkat + kilau diagonal agar tidak datar
            roundRect(c, x, y, w, h, sel ? 0xFFFFE082 : 0xFFFFFBEB);
            roundRect(c, x + 4, y + h * 0.55f, w - 8, h * 0.42f,
                    sel ? 0xFFFFD54F : 0xFFF7E7C3);
            roundRect(c, x + 6, y + 6, w - 12, h * 0.52f, 0xFFF3E5C8);
            poly(c, 0x33FFFFFF, x + 10, y + h - 10, x + w * 0.42f, y + 8,
                    x + w * 0.62f, y + 8, x + w * 0.3f, y + h - 10);
            strokeRound(c, x, y, w, h, sel ? 0xFFC62828 : CatalogArt.RARITY_COLORS[rarity], sel ? 5 : 4);
            strokeRound(c, x + 6, y + 6, w - 12, h - 12, 0xFFBCAAA4, 2);
            // Rivet emas di sudut + titik kelangkaan
            circle(c, x + 13, y + h - 13, 4, 0xFFC89B5A);
            circle(c, x + w - 13, y + h - 13, 4, 0xFFC89B5A);
            circle(c, x + w - 13, y + 13, 4, 0xFFC89B5A);
            for (int i = 0; i <= rarity; i++) {
                circle(c, x + 16 + i * 16, y + 16, 5, CatalogArt.RARITY_COLORS[rarity]);
                circle(c, x + 14 + i * 16, y + 14, 2, 0xCCFFFFFF);
            }
        }

        /** Pola hiasan pakaian/item: garis, titik, gelombang, bintang, api. */
        void drawPattern(Canvas c, float x, float y, float w, float h, int pattern, int color) {
            int col = (color & 0x00FFFFFF) | 0xAA000000;
            switch (pattern) {
                case 1:
                    for (int i = 0; i < 4; i++)
                        line(c, x + 6, y + h * (0.22f + i * 0.2f), x + w - 6,
                                y + h * (0.22f + i * 0.2f), col, 4);
                    break;
                case 2:
                    for (int i = 0; i < 8; i++)
                        circle(c, x + w * (0.18f + (i % 4) * 0.22f),
                                y + h * (0.28f + (i / 4) * 0.42f), 5, col);
                    break;
                case 3:
                    for (int r = 0; r < 3; r++)
                        for (int i = 0; i < 4; i++) {
                            float wx = x + w * (0.16f + i * 0.24f), wy = y + h * (0.3f + r * 0.26f);
                            paint.setStyle(Paint.Style.STROKE);
                            paint.setStrokeWidth(4); paint.setColor(col);
                            c.drawArc(new RectF(wx - 12, wy - 8, wx + 12, wy + 10), 0, 180, false, paint);
                            paint.setStyle(Paint.Style.FILL);
                        }
                    break;
                case 4:
                    for (int i = 0; i < 5; i++)
                        textCenter(c, "✦", x + w * (0.2f + (i % 3) * 0.3f),
                                y + h * (0.34f + (i / 3) * 0.4f), 22, col, true);
                    break;
                case 5:
                    for (int i = 0; i < 4; i++) {
                        float fx = x + w * (0.2f + i * 0.2f);
                        poly(c, col, fx - 10, y + h - 6, fx, y + h * 0.45f, fx + 10, y + h - 6);
                    }
                    break;
                default:
                    line(c, x + w / 2, y + 8, x + w / 2, y + h - 8, col, 4);
            }
        }

        /**
         * Gambar besar satu item katalog. Setiap entri berbeda bentuk:
         * 16 senjata, 12 pakaian, 8 ikat, 8 sarung, 8 sepatu, 8 jimat,
         * 4 ramuan — semua digambar prosedural sendiri.
         */
        void drawItemArt(Canvas c, float cx, float cy, float s, int itemId) {
            GameData.Item it = GameData.item(itemId);
            if (it == null) return;
            float iconSize = 122f * s;
            if (drawIconMaybePeek(c, AssetCatalog.itemIcon(itemId),
                    cx - iconSize / 2f, cy - iconSize / 2f, iconSize, iconSize)) return;
            int v = CatalogArt.variantOf(it);
            int pri = CatalogArt.primary(it), sec = CatalogArt.secondary(it);
            int dark = Art.shade(pri, -0.32f), light = Art.shade(pri, 0.30f);
            oval(c, cx, cy + 52 * s, 52 * s, 10 * s, 0x33000000);
            if (it.slot == 0) { drawWeaponArt(c, cx, cy, s, v, pri, sec); return; }
            if (it.slot == 1) {
                // Jubah/rompi: potongan lengan & ujung beda per varian + pola.
                float sleeve = (v % 3) * 10 * s;
                poly(c, dark, cx - 34 * s, cy + 52 * s, cx - 26 * s, cy - 34 * s,
                        cx + 26 * s, cy - 34 * s, cx + 34 * s, cy + 52 * s);
                poly(c, pri, cx - 30 * s, cy + 48 * s, cx - 23 * s, cy - 32 * s,
                        cx + 23 * s, cy - 32 * s, cx + 30 * s, cy + 48 * s);
                poly(c, pri, cx - 24 * s, cy - 28 * s, cx - (52 * s + sleeve), cy + 18 * s,
                        cx - 34 * s, cy + 30 * s, cx - 26 * s, cy + 4 * s);
                poly(c, pri, cx + 24 * s, cy - 28 * s, cx + (52 * s + sleeve), cy + 18 * s,
                        cx + 34 * s, cy + 30 * s, cx + 26 * s, cy + 4 * s);
                poly(c, sec, cx - 16 * s, cy - 32 * s, cx, cy - 2 * s, cx + 16 * s, cy - 32 * s);
                poly(c, 0xFFFFF3D6, cx - 9 * s, cy - 32 * s, cx, cy - 12 * s, cx + 9 * s, cy - 32 * s);
                drawPattern(c, cx - 28 * s, cy + 2 * s, 56 * s, 44 * s,
                        CatalogArt.pattern(it), sec);
                line(c, cx - 30 * s, cy + 18 * s, cx + 30 * s, cy + 18 * s, 0xFF4E342E, 9 * s);
                circle(c, cx, cy + 18 * s, 7 * s, 0xFFFFD54F);
                if (v == 7) { // jubah kabut: lapisan tembus pandang
                    oval(c, cx - 26 * s, cy + 44 * s, 30 * s, 12 * s, 0x66D1C4E9);
                    oval(c, cx + 24 * s, cy + 50 * s, 32 * s, 12 * s, 0x55D1C4E9);
                }
                if (v == 8) for (int i = 0; i < 4; i++) // ruas bambu
                    line(c, cx - 28 * s, cy - 12 * s + i * 16 * s, cx + 28 * s,
                            cy - 12 * s + i * 16 * s, dark, 5 * s);
                if (v >= 12) { // emblem pangkat/tingkat baju v2.1.0 di dada
                    circle(c, cx, cy - 6 * s, 15 * s, 0xFFFFF3D6);
                    strokeCircle(c, cx, cy - 6 * s, 15 * s, sec, 4 * s);
                    textCenter(c, v < 16 ? "🏅" : "★", cx, cy + 1 * s, 17 * s, sec, true);
                    if (v == 14) { // topeng bayangan Anbu
                        oval(c, cx, cy + 34 * s, 13 * s, 17 * s, 0xFFFFF3D6);
                        oval(c, cx - 5 * s, cy + 30 * s, 3.5f * s, 6 * s, 0xFF263238);
                        oval(c, cx + 5 * s, cy + 30 * s, 3.5f * s, 6 * s, 0xFF263238);
                    }
                    if (v == 15) for (int i = 0; i < 5; i++) // jubah Kage lima elemen
                        drawGlyph(c, cx - 40 * s + i * 20 * s, cy + 44 * s, 10 * s, i,
                                Art.accent(i));
                }
                if (v == 11) for (int i = 0; i < 5; i++) // lima warna elemen
                    line(c, cx - 26 * s + i * 13 * s, cy + 46 * s, cx - 20 * s + i * 13 * s,
                            cy + 24 * s, Art.accent(i), 7 * s);
                return;
            }
            if (it.slot == 2) {
                // Ikat kepala: kain, plat bentuk beda, ekor berkibar.
                line(c, cx - 40 * s, cy + 2 * s, cx - 66 * s, cy + 44 * s, pri, 12 * s);
                line(c, cx - 34 * s, cy + 8 * s, cx - 50 * s, cy + 50 * s, dark, 9 * s);
                paint.setColor(pri);
                c.drawRoundRect(new RectF(cx - 52 * s, cy - 26 * s, cx + 52 * s, cy + 12 * s),
                        12 * s, 12 * s, paint);
                line(c, cx - 48 * s, cy - 20 * s, cx + 48 * s, cy - 20 * s, light, 6 * s);
                drawPattern(c, cx - 50 * s, cy - 24 * s, 100 * s, 34 * s,
                        CatalogArt.pattern(it), sec);
                if (v == 7) { // mahkota daun
                    for (int i = -2; i <= 2; i++)
                        poly(c, i % 2 == 0 ? 0xFF43A047 : 0xFFFFD54F,
                                cx + i * 20 * s - 9 * s, cy - 24 * s,
                                cx + i * 20 * s, cy - 58 * s,
                                cx + i * 20 * s + 9 * s, cy - 24 * s);
                }
                roundRect(c, cx - 20 * s, cy - 22 * s, 40 * s, 26 * s, 0xFFCFD8DC);
                strokeRound(c, cx - 20 * s, cy - 22 * s, 40 * s, 26 * s, 0xFF78909C, 3 * s);
                drawGlyph(c, cx, cy - 9 * s, 10 * s, v % 5, Art.dark(v % 5));
                circle(c, cx - 40 * s, cy - 8 * s, 5 * s, sec);
                circle(c, cx + 40 * s, cy - 8 * s, 5 * s, sec);
                return;
            }
            if (it.slot == 3) {
                // Sepasang sarung tangan.
                for (int side = -1; side <= 1; side += 2) {
                    float gx = cx + side * 30 * s;
                    oval(c, gx, cy + 8 * s, 24 * s, 30 * s, pri);
                    oval(c, gx - 7 * s, cy - 4 * s, 12 * s, 16 * s, light);
                    for (int f = 0; f < 4; f++)
                        circle(c, gx + (f - 1.5f) * 12 * s, cy - 28 * s, 8 * s, pri);
                    oval(c, gx + side * 24 * s, cy + 8 * s, 10 * s, 16 * s, pri);
                    roundRect(c, gx - 22 * s, cy + 30 * s, 44 * s, 16 * s, sec);
                    if (v >= 4) circle(c, gx, cy + 2 * s, 8 * s, sec);
                    if (v == 7) for (int f = 0; f < 3; f++) // cakar naga
                        poly(c, 0xFFFFECB3, gx + (f - 1) * 14 * s - 5 * s, cy - 34 * s,
                                gx + (f - 1) * 14 * s, cy - 56 * s,
                                gx + (f - 1) * 14 * s + 5 * s, cy - 34 * s);
                }
                return;
            }
            if (it.slot == 4) {
                // Sepasang sepatu/sandal bersayap sesuai varian.
                for (int side = -1; side <= 1; side += 2) {
                    float gx = cx + side * 34 * s;
                    poly(c, dark, gx - 26 * s, cy + 34 * s, gx - 24 * s, cy - 18 * s,
                            gx + 2 * s, cy - 18 * s, gx + 12 * s, cy + 8 * s,
                            gx + 34 * s, cy + 24 * s, gx + 34 * s, cy + 34 * s);
                    poly(c, pri, gx - 22 * s, cy + 28 * s, gx - 20 * s, cy - 14 * s,
                            gx, cy - 14 * s, gx + 9 * s, cy + 6 * s,
                            gx + 30 * s, cy + 20 * s, gx + 30 * s, cy + 28 * s);
                    line(c, gx - 26 * s, cy + 38 * s, gx + 36 * s, cy + 38 * s, 0xFF4E342E, 8 * s);
                    for (int l = 0; l < 3; l++)
                        line(c, gx - 14 * s, cy - 6 * s + l * 10 * s,
                                gx + 8 * s, cy - 10 * s + l * 10 * s, sec, 4 * s);
                    if (v >= 4) { // sayap kecil
                        poly(c, sec, gx - 20 * s, cy - 8 * s, gx - 46 * s, cy - 34 * s,
                                gx - 38 * s, cy + 2 * s, gx - 16 * s, cy + 8 * s);
                    }
                }
                return;
            }
            if (it.slot == 5) {
                // Jimat liontin: tali + permata bentuk beda per varian.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(5 * s); paint.setColor(0xFF6D4C41);
                c.drawArc(new RectF(cx - 42 * s, cy - 62 * s, cx + 42 * s, cy + 30 * s),
                        15, 150, false, paint);
                paint.setStyle(Paint.Style.FILL);
                circle(c, cx, cy + 18 * s, 34 * s, 0x33FFD54F);
                switch (v % 4) {
                    case 0: drawGlyph(c, cx, cy + 16 * s, 30 * s, 4, pri); break;
                    case 1: drawGlyph(c, cx, cy + 16 * s, 30 * s, 1, pri);
                        oval(c, cx - 10 * s, cy + 8 * s, 9 * s, 14 * s, 0xCCFFFFFF); break;
                    case 2: poly(c, pri, cx - 26 * s, cy + 42 * s, cx, cy - 18 * s,
                            cx + 26 * s, cy + 42 * s);
                        poly(c, light, cx, cy - 18 * s, cx + 26 * s, cy + 42 * s, cx, cy + 42 * s);
                        break;
                    default: circle(c, cx, cy + 16 * s, 28 * s, pri);
                        drawGlyph(c, cx, cy + 16 * s, 19 * s, v % 5, sec);
                }
                circle(c, cx, cy - 14 * s, 8 * s, 0xFFFFD54F);
                textCenter(c, "✦", cx + 34 * s, cy - 8 * s, 24 * s, 0xFFFFD54F, true);
                return;
            }
            // Ramuan habis pakai: botol/pil/bekal berbeda.
            if (v == 3) { // Bekal Desa: kotak bekal + sumpit
                roundRect(c, cx - 46 * s, cy - 6 * s, 92 * s, 52 * s, 0xFF8D5A2B);
                roundRect(c, cx - 46 * s, cy - 22 * s, 92 * s, 24 * s, pri);
                oval(c, cx - 22 * s, cy - 10 * s, 17 * s, 9 * s, 0xFFFFFFFF);
                oval(c, cx + 18 * s, cy - 10 * s, 15 * s, 8 * s, 0xFFA5D6A7);
                circle(c, cx + 2 * s, cy - 12 * s, 8 * s, 0xFFE53935);
                line(c, cx + 8 * s, cy - 44 * s, cx + 44 * s, cy - 8 * s, 0xFF6D4C41, 5 * s);
                line(c, cx + 20 * s, cy - 48 * s, cx + 50 * s, cy - 16 * s, 0xFF6D4C41, 5 * s);
            } else if (v == 2 || v == 5) { // Pil chakra / Pil Chakra Agung
                oval(c, cx, cy + 30 * s, 48 * s, 18 * s, 0xFF37474F);
                oval(c, cx, cy + 20 * s, 48 * s, 16 * s, 0xFF546E7A);
                for (int i = 0; i < 7; i++)
                    circle(c, cx + ((i * 23) % 64 - 32) * s, cy + ((i * 13) % 18) * s,
                            11 * s, i % 2 == 0 ? pri : sec);
                textCenter(c, "✦", cx, cy - 30 * s, 30 * s, 0xFF29B6F6, true);
            } else { // Botol ramuan HP kecil/besar
                float bw = v == 0 ? 30 * s : 44 * s, bh = v == 0 ? 62 * s : 92 * s;
                roundRect(c, cx - 12 * s, cy - bh, 24 * s, 22 * s, 0xFF8D5A2B);
                oval(c, cx, cy + 44 * s - bh / 2, bw, bh / 2, Art.shade(pri, -0.25f));
                oval(c, cx, cy + 40 * s - bh / 2, bw * 0.86f, bh * 0.44f, pri);
                oval(c, cx - bw * 0.35f, cy + 18 * s - bh / 2, bw * 0.28f, bh * 0.24f, 0x88FFFFFF);
                roundRect(c, cx - bw * 0.62f, cy + 8 * s, bw * 1.24f, 30 * s, 0xFFFFF3D6);
                textCenter(c, "+", cx, cy + 32 * s, 34 * s, pri, true);
                circle(c, cx + bw * 0.4f, cy - 6 * s, 5 * s, sec);
                circle(c, cx - bw * 0.3f, cy + 2 * s, 4 * s, sec);
            }
        }

        /** Gambar 16 senjata, masing-masing siluet sendiri. */
        void drawWeaponArt(Canvas c, float cx, float cy, float s, int v, int pri, int sec) {
            int dark = Art.shade(pri, -0.35f), light = Art.shade(pri, 0.35f);
            switch (v) {
                case 0: // Kunai Latihan
                    poly(c, pri, cx - 8 * s, cy + 6 * s, cx + 52 * s, cy - 52 * s, cx + 14 * s, cy + 20 * s);
                    poly(c, light, cx - 2 * s, cy + 2 * s, cx + 52 * s, cy - 52 * s, cx + 14 * s, cy + 20 * s);
                    line(c, cx - 26 * s, cy + 26 * s, cx - 2 * s, cy + 2 * s, sec, 11 * s);
                    strokeCircle(c, cx - 38 * s, cy + 38 * s, 13 * s, 0xFF78909C, 6 * s);
                    break;
                case 1: // Katana Bambu
                    line(c, cx - 46 * s, cy + 42 * s, cx + 48 * s, cy - 48 * s, pri, 15 * s);
                    line(c, cx - 46 * s, cy + 42 * s, cx + 48 * s, cy - 48 * s, light, 6 * s);
                    for (int i = 0; i < 4; i++) {
                        float t = i / 3f;
                        line(c, cx - 30 * s + t * 62 * s, cy + 26 * s - t * 62 * s,
                                cx - 22 * s + t * 62 * s, cy + 34 * s - t * 62 * s, dark, 5 * s);
                    }
                    line(c, cx - 58 * s, cy + 54 * s, cx - 40 * s, cy + 36 * s, sec, 13 * s);
                    circle(c, cx - 34 * s, cy + 40 * s, 10 * s, 0xFF8D5A2B);
                    break;
                case 2: // Pedang Sungai bergelombang
                    for (int i = 0; i < 5; i++) {
                        float t = i / 4f;
                        float bx = cx - 34 * s + t * 82 * s, by = cy + 34 * s - t * 82 * s
                                + (float) Math.sin(t * 9) * 9 * s;
                        circle(c, bx, by, (13 - i) * s, i % 2 == 0 ? pri : light);
                    }
                    poly(c, pri, cx + 40 * s, cy - 58 * s, cx + 62 * s, cy - 62 * s, cx + 48 * s, cy - 38 * s);
                    line(c, cx - 52 * s, cy + 52 * s, cx - 34 * s, cy + 34 * s, sec, 12 * s);
                    circle(c, cx - 30 * s, cy + 30 * s, 11 * s, 0xFFB3E5FC);
                    break;
                case 3: // Pedang Penjaga Desa lebar berpermata
                    poly(c, pri, cx - 26 * s, cy + 30 * s, cx + 30 * s, cy - 56 * s,
                            cx + 56 * s, cy - 30 * s, cx + 2 * s, cy + 44 * s);
                    poly(c, light, cx - 12 * s, cy + 26 * s, cx + 34 * s, cy - 44 * s,
                            cx + 44 * s, cy - 34 * s, cx + 2 * s, cy + 34 * s);
                    line(c, cx - 44 * s, cy + 52 * s, cx - 20 * s, cy + 28 * s, 0xFF4E342E, 13 * s);
                    line(c, cx - 34 * s, cy + 18 * s, cx - 8 * s, cy + 44 * s, sec, 10 * s);
                    circle(c, cx + 8 * s, cy + 8 * s, 10 * s, 0xFFAB47BC);
                    textCenter(c, "✦", cx + 44 * s, cy - 44 * s, 28 * s, 0xFFFFD54F, true);
                    break;
                case 4: // Shuriken Bambu 4 mata
                    for (int i = 0; i < 4; i++) {
                        double a = i * Math.PI / 2 + 0.4;
                        poly(c, pri, cx, cy,
                                cx + (float) Math.cos(a) * 58 * s, cy + (float) Math.sin(a) * 58 * s,
                                cx + (float) Math.cos(a + 0.7) * 30 * s, cy + (float) Math.sin(a + 0.7) * 30 * s);
                    }
                    circle(c, cx, cy, 15 * s, sec);
                    circle(c, cx, cy, 7 * s, 0xFFFFF3D6);
                    break;
                case 5: // Belati Arus
                    poly(c, pri, cx - 14 * s, cy + 18 * s, cx + 58 * s, cy - 34 * s,
                            cx + 30 * s, cy + 30 * s, cx - 2 * s, cy + 34 * s);
                    poly(c, light, cx + 4 * s, cy + 12 * s, cx + 58 * s, cy - 34 * s, cx + 24 * s, cy + 20 * s);
                    line(c, cx - 42 * s, cy + 46 * s, cx - 14 * s, cy + 18 * s, 0xFF4E342E, 12 * s);
                    drawGlyph(c, cx + 14 * s, cy + 8 * s, 13 * s, 1, 0xFFFFFFFF);
                    break;
                case 6: // Tongkat Lentera
                    line(c, cx - 40 * s, cy + 56 * s, cx + 26 * s, cy - 34 * s, pri, 13 * s);
                    line(c, cx + 26 * s, cy - 34 * s, cx + 44 * s, cy - 48 * s, pri, 8 * s);
                    circle(c, cx + 46 * s, cy - 28 * s, 30 * s, 0x44FFB74D);
                    oval(c, cx + 46 * s, cy - 28 * s, 19 * s, 24 * s, sec);
                    oval(c, cx + 46 * s, cy - 28 * s, 11 * s, 16 * s, 0xFFFFD54F);
                    line(c, cx + 30 * s, cy - 36 * s, cx + 62 * s, cy - 36 * s, 0xFFD84315, 4 * s);
                    line(c, cx + 30 * s, cy - 20 * s, cx + 62 * s, cy - 20 * s, 0xFFD84315, 4 * s);
                    break;
                case 7: // Busur Hutan + panah daun
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(11 * s); paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setColor(pri);
                    c.drawArc(new RectF(cx - 58 * s, cy - 62 * s, cx + 34 * s, cy + 62 * s),
                            -72, 144, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    line(c, cx - 8 * s, cy - 58 * s, cx - 8 * s, cy + 58 * s, 0xFFECEFF1, 3.5f * s);
                    line(c, cx - 8 * s, cy, cx + 58 * s, cy, 0xFF8D5A2B, 6 * s);
                    poly(c, 0xFFCFD8DC, cx + 48 * s, cy - 10 * s, cx + 70 * s, cy, cx + 48 * s, cy + 10 * s);
                    poly(c, sec, cx - 8 * s, cy, cx - 30 * s, cy - 16 * s, cx - 26 * s, cy + 2 * s);
                    poly(c, sec, cx - 8 * s, cy, cx - 30 * s, cy + 16 * s, cx - 26 * s, cy - 2 * s);
                    drawGlyph(c, cx - 38 * s, cy - 38 * s, 14 * s, 4, sec);
                    break;
                case 8: // Sabit Bulan
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(17 * s); paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setColor(pri);
                    c.drawArc(new RectF(cx - 52 * s, cy - 62 * s, cx + 58 * s, cy + 48 * s),
                            -38, 215, false, paint);
                    paint.setStrokeWidth(7 * s); paint.setColor(light);
                    c.drawArc(new RectF(cx - 52 * s, cy - 62 * s, cx + 58 * s, cy + 48 * s),
                            -38, 215, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    line(c, cx - 30 * s, cy + 34 * s, cx - 52 * s, cy + 58 * s, 0xFF4E342E, 12 * s);
                    circle(c, cx - 18 * s, cy + 26 * s, 9 * s, sec);
                    textCenter(c, "☾", cx + 30 * s, cy - 34 * s, 34 * s, 0xFFFFD54F, true);
                    break;
                case 9: // Cakar Baja tiga bilah
                    roundRect(c, cx - 30 * s, cy + 6 * s, 60 * s, 34 * s, 0xFF37474F);
                    roundRect(c, cx - 30 * s, cy + 6 * s, 60 * s, 13 * s, 0xFF546E7A);
                    for (int i = -1; i <= 1; i++) {
                        poly(c, pri, cx + i * 22 * s - 8 * s, cy + 8 * s,
                                cx + i * 30 * s, cy - 58 * s,
                                cx + i * 22 * s + 9 * s, cy + 8 * s);
                        poly(c, light, cx + i * 22 * s, cy + 4 * s,
                                cx + i * 30 * s, cy - 58 * s,
                                cx + i * 22 * s + 9 * s, cy + 8 * s);
                    }
                    circle(c, cx, cy + 24 * s, 8 * s, 0xFFFFD54F);
                    break;
                case 10: // Rantai Jangkar
                    for (int i = 0; i < 9; i++) {
                        float t = i / 8f;
                        float bx = cx - 52 * s + t * 92 * s;
                        float by = cy + 44 * s - t * 66 * s + (float) Math.sin(t * 6.2) * 15 * s;
                        strokeCircle(c, bx, by, 9 * s, pri, 5 * s);
                    }
                    float ax = cx + 48 * s, ay = cy - 26 * s;
                    line(c, ax, ay - 30 * s, ax, ay + 26 * s, dark, 11 * s);
                    line(c, ax - 20 * s, ay - 16 * s, ax + 20 * s, ay - 16 * s, dark, 9 * s);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(10 * s); paint.setColor(dark);
                    c.drawArc(new RectF(ax - 28 * s, ay - 6 * s, ax + 28 * s, ay + 44 * s),
                            15, 150, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    poly(c, dark, ax - 34 * s, ay + 18 * s, ax - 16 * s, ay + 12 * s, ax - 24 * s, ay + 34 * s);
                    poly(c, dark, ax + 34 * s, ay + 18 * s, ax + 16 * s, ay + 12 * s, ax + 24 * s, ay + 34 * s);
                    break;
                case 11: // Kipas Badai
                    for (int i = 0; i < 7; i++) {
                        double a = Math.toRadians(-78 + i * 26);
                        float ex = cx + (float) Math.sin(a) * 66 * s;
                        float ey = cy + 34 * s - (float) Math.cos(a) * 66 * s;
                        poly(c, i % 2 == 0 ? pri : light, cx, cy + 34 * s,
                                ex - 13 * s, ey, ex + 13 * s, ey);
                        line(c, cx, cy + 34 * s, ex, ey, dark, 4 * s);
                    }
                    drawGlyph(c, cx, cy - 12 * s, 20 * s, 4, 0xFFFFFFFF);
                    circle(c, cx, cy + 36 * s, 11 * s, sec);
                    line(c, cx, cy + 44 * s, cx - 8 * s, cy + 62 * s, 0xFFC62828, 6 * s);
                    break;
                case 12: // Tombak Bambu
                    line(c, cx - 52 * s, cy + 56 * s, cx + 34 * s, cy - 30 * s, pri, 12 * s);
                    for (int i = 0; i < 4; i++) {
                        float t = i / 3f;
                        line(c, cx - 40 * s + t * 58 * s, cy + 44 * s - t * 58 * s,
                                cx - 32 * s + t * 58 * s, cy + 52 * s - t * 58 * s, dark, 5 * s);
                    }
                    poly(c, 0xFFCFD8DC, cx + 28 * s, cy - 24 * s, cx + 66 * s, cy - 62 * s,
                            cx + 44 * s, cy - 8 * s);
                    poly(c, sec, cx + 30 * s, cy - 28 * s, cx + 52 * s, cy - 50 * s,
                            cx + 40 * s, cy - 14 * s, cx + 22 * s, cy - 16 * s);
                    break;
                case 13: // Kapak Kayu Besar
                    line(c, cx - 44 * s, cy + 58 * s, cx + 22 * s, cy - 36 * s, 0xFF6D4C41, 14 * s);
                    poly(c, pri, cx + 6 * s, cy - 58 * s, cx + 62 * s, cy - 44 * s,
                            cx + 58 * s, cy + 8 * s, cx + 14 * s, cy - 2 * s);
                    poly(c, light, cx + 34 * s, cy - 52 * s, cx + 62 * s, cy - 44 * s,
                            cx + 58 * s, cy + 8 * s, cx + 30 * s, cy - 4 * s);
                    line(c, cx + 10 * s, cy - 44 * s, cx + 30 * s, cy - 16 * s, sec, 7 * s);
                    circle(c, cx + 18 * s, cy - 30 * s, 8 * s, 0xFF5D4037);
                    break;
                case 14: // Pedang Kembar Daun
                    for (int side = -1; side <= 1; side += 2) {
                        poly(c, pri, cx + side * 8 * s, cy + 26 * s,
                                cx + side * 58 * s, cy - 52 * s,
                                cx + side * 30 * s, cy + 34 * s);
                        poly(c, light, cx + side * 16 * s, cy + 20 * s,
                                cx + side * 58 * s, cy - 52 * s,
                                cx + side * 30 * s, cy + 26 * s);
                        line(c, cx + side * 4 * s, cy + 42 * s, cx + side * 16 * s, cy + 24 * s,
                                0xFF4E342E, 10 * s);
                        drawGlyph(c, cx + side * 30 * s, cy - 6 * s, 12 * s, 4, 0xFFFFFFFF);
                    }
                    circle(c, cx, cy + 40 * s, 9 * s, sec);
                    break;
                case 16: case 17: case 18: case 19: case 20: case 21:
                case 22: case 23: case 24: case 25: case 26: case 27: {
                    // Senjata v2.1.0: siluet dasar + lencana/emblem khas
                    // tiap varian (warna katalognya juga berbeda).
                    int[] baseShape = {0, 1, 8, 6, 3, 7, 13, 14, 0, 4, 11, 12};
                    drawWeaponArt(c, cx, cy, s, baseShape[v - 16], pri, sec);
                    // Lencana pangkat/tingkat di pangkal senjata
                    circle(c, cx - 34 * s, cy + 40 * s, 17 * s, 0xFFFFF3D6);
                    strokeCircle(c, cx - 34 * s, cy + 40 * s, 17 * s, sec, 4 * s);
                    textCenter(c, v < 20 ? "🏅" : "★", cx - 34 * s, cy + 47 * s,
                            20 * s, sec, true);
                    if (v == 18) { // topeng bayangan Anbu
                        oval(c, cx + 34 * s, cy - 40 * s, 20 * s, 26 * s, 0xFFFFF3D6);
                        oval(c, cx + 27 * s, cy - 46 * s, 5 * s, 8 * s, 0xFF263238);
                        oval(c, cx + 41 * s, cy - 46 * s, 5 * s, 8 * s, 0xFF263238);
                        line(c, cx + 26 * s, cy - 28 * s, cx + 42 * s, cy - 28 * s, 0xFF263238, 4 * s);
                    } else if (v == 19 || v == 23) { // lima lambang elemen
                        for (int i = 0; i < 5; i++)
                            drawGlyph(c, cx - 40 * s + i * 20 * s, cy - 58 * s, 11 * s, i,
                                    Art.accent(i));
                    } else if (v == 20) { // kilat petir
                        poly(c, 0xFFFFD600, cx + 30 * s, cy - 62 * s, cx + 12 * s, cy - 24 * s,
                                cx + 28 * s, cy - 24 * s, cx + 16 * s, cy + 6 * s,
                                cx + 46 * s, cy - 34 * s, cx + 30 * s, cy - 34 * s);
                    } else if (v == 21) { // bulan purnama
                        circle(c, cx + 40 * s, cy - 48 * s, 18 * s, 0xFFFFF8E1);
                        circle(c, cx + 34 * s, cy - 54 * s, 5 * s, 0xFFD7CCC8);
                        circle(c, cx + 46 * s, cy - 40 * s, 4 * s, 0xFFD7CCC8);
                    } else if (v == 24) { // daun misi
                        drawGlyph(c, cx + 36 * s, cy - 40 * s, 20 * s, 4, 0xFF2E7D32);
                    } else if (v == 26) { // lentera misi
                        oval(c, cx + 40 * s, cy - 44 * s, 15 * s, 19 * s, 0xFFFFB74D);
                        oval(c, cx + 40 * s, cy - 44 * s, 8 * s, 13 * s, 0xFFFFD54F);
                    } else if (v == 27) { // bintang misi
                        textCenter(c, "★", cx + 42 * s, cy - 38 * s, 36 * s, 0xFFFFD54F, true);
                    } else {
                        textCenter(c, "✦", cx + 40 * s, cy - 42 * s, 30 * s, sec, true);
                    }
                    break;
                }
                default: // Tongkat Naga Awan
                    line(c, cx - 42 * s, cy + 58 * s, cx + 24 * s, cy - 30 * s, 0xFF5E35B1, 14 * s);
                    for (int i = 0; i < 4; i++) {
                        float t = i / 3f;
                        circle(c, cx - 30 * s + t * 46 * s, cy + 44 * s - t * 62 * s, 7 * s, sec);
                    }
                    circle(c, cx + 40 * s, cy - 42 * s, 25 * s, pri);
                    oval(c, cx + 52 * s, cy - 32 * s, 16 * s, 11 * s, 0xFFF3E5F5);
                    poly(c, 0xFFFFECB3, cx + 26 * s, cy - 60 * s, cx + 20 * s, cy - 84 * s, cx + 38 * s, cy - 64 * s);
                    poly(c, 0xFFFFECB3, cx + 48 * s, cy - 62 * s, cx + 54 * s, cy - 86 * s, cx + 60 * s, cy - 60 * s);
                    oval(c, cx + 38 * s, cy - 46 * s, 6 * s, 9 * s, 0xFF263238);
                    circle(c, cx + 40 * s, cy - 49 * s, 2.5f * s, 0xFFFFFFFF);
                    oval(c, cx + 18 * s, cy - 58 * s, 20 * s, 10 * s, 0xAAFFFFFF);
                    oval(c, cx + 62 * s, cy - 58 * s, 18 * s, 9 * s, 0x88FFFFFF);
                    circle(c, cx + 58 * s, cy - 18 * s, 9 * s, 0xFF81D4FA);
                    break;
            }
        }

        /** Gambar besar jurus: motif tiap jurus berbeda komposisi. */
        void drawSkillArt(Canvas c, float cx, float cy, float s, int skillId) {
            GameData.Skill sk = GameData.skill(skillId);
            if (sk == null) return;
            float iconSize = 140f * s;
            if (drawIconMaybePeek(c, AssetCatalog.skillIcon(skillId),
                    cx - iconSize / 2f, cy - iconSize / 2f, iconSize, iconSize)) return;
            int el = sk.element;
            int acc = sk.event ? 0xFFAB47BC : Art.accent(el);
            circle(c, cx, cy, 62 * s, (acc & 0x00FFFFFF) | 0x2E000000);
            strokeCircle(c, cx, cy, 62 * s, acc, 4 * s);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                circle(c, cx + (float) Math.cos(a) * 62 * s,
                        cy + (float) Math.sin(a) * 62 * s, 4 * s, 0xFFFFD54F);
            }
            drawSkillMotif(c, cx, cy, s, skillId, 0.62f, 1);
            drawSkillIcon(c, cx + 46 * s, cy + 46 * s, 24 * s, sk);
        }

        /**
         * Motif visual jurus pada titik (cx,cy); frac 0..1 menggerakkan
         * partikel/proyektil. Dipakai ikon besar, pratinjau, dan dampak
         * pertarungan agar tiap jurus terlihat berbeda.
         */
        void drawSkillMotif(Canvas c, float cx, float cy, float s, int skillId,
                            float frac, int facing) {
            GameData.Skill sk = GameData.skill(skillId);
            if (sk == null) return;
            int motif = CatalogArt.skillMotif(skillId);
            int acc = sk.event ? 0xFFAB47BC : Art.accent(sk.element);
            int light = sk.event ? 0xFFE1BEE7 : Art.light(sk.element);
            int dark = sk.event ? 0xFF4A148C : Art.dark(sk.element);
            int n = CatalogArt.skillParticleCount(skillId);
            float p = Math.max(0f, Math.min(1f, frac));
            switch (motif) {
                case 0: // Semburan: kerucut partikel ke arah lawan
                    for (int i = 0; i < n; i++) {
                        float t = (i / (float) n + p * 0.4f) % 1f;
                        float px = cx + facing * (t * 78 - 30) * s;
                        float py = cy + (float) Math.sin(i * 2.4) * (8 + t * 34) * s;
                        drawGlyph(c, px, py, (16 - t * 7) * s, sk.element,
                                i % 2 == 0 ? acc : 0xFFFFD54F);
                    }
                    break;
                case 1: // Lingkaran membesar di tanah
                    for (int ring = 0; ring < 3; ring++) {
                        float r = (24 + ring * 20 + p * 22) * s;
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth((8 - ring * 2) * s);
                        paint.setColor(ring % 2 == 0 ? acc : 0xFFFFD54F);
                        c.drawOval(new RectF(cx - r, cy + 34 * s - r * 0.34f,
                                cx + r, cy + 34 * s + r * 0.34f), paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                    for (int i = 0; i < n; i++) {
                        double a = i * 2 * Math.PI / n + p * 2;
                        drawGlyph(c, cx + (float) Math.cos(a) * 56 * s,
                                cy + 30 * s + (float) Math.sin(a) * 20 * s - p * 34 * s,
                                12 * s, sk.element, acc);
                    }
                    break;
                case 2: // Hujan dari langit
                    for (int i = 0; i < n; i++) {
                        float px = cx + ((i * 37) % 120 - 60) * s;
                        float py = cy - 70 * s + ((i * 29 + (int) (p * 130)) % 130) * s;
                        line(c, px - facing * 12 * s, py - 26 * s, px, py, light, 5 * s);
                        drawGlyph(c, px, py, 13 * s, sk.element, acc);
                    }
                    oval(c, cx, cy + 52 * s, 58 * s, 13 * s, (acc & 0x00FFFFFF) | 0x66000000);
                    break;
                case 3: // Panggilan: siluet hewan/naga elemen menukik
                    drawSummonSilhouette(c, cx, cy - 8 * s, s, sk.element, facing, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4 + p * 3;
                        circle(c, cx + (float) Math.cos(a) * 58 * s,
                                cy + (float) Math.sin(a) * 44 * s, 5 * s, light);
                    }
                    break;
                case 4: // Bilah berputar
                    for (int i = 0; i < 3; i++) {
                        double a = p * 6 + i * 2.1;
                        float px = cx + (float) Math.cos(a) * 38 * s;
                        float py = cy + (float) Math.sin(a) * 30 * s;
                        poly(c, acc, px, py - 26 * s, px + facing * 30 * s, py + 8 * s,
                                px - facing * 8 * s, py + 22 * s);
                        poly(c, 0xFFFFFFFF, px, py - 18 * s, px + facing * 20 * s, py + 4 * s,
                                px, py + 12 * s);
                    }
                    break;
                case 5: // Duri menjulang dari tanah
                    for (int i = -3; i <= 3; i++) {
                        float bx = cx + i * 19 * s;
                        float h = (86 - Math.abs(i) * 13) * Math.min(1f, p * 1.8f) * s;
                        poly(c, acc, bx - 13 * s, cy + 54 * s, bx, cy + 54 * s - h,
                                bx + 13 * s, cy + 54 * s);
                        poly(c, 0xFFFFFFFF, bx - 5 * s, cy + 54 * s, bx, cy + 54 * s - h,
                                bx + 5 * s, cy + 54 * s);
                    }
                    break;
                case 6: // Gelombang menggulung
                    for (int i = 0; i < 4; i++) {
                        float wx = cx - 58 * s + i * 34 * s + p * 18 * s * facing;
                        oval(c, wx, cy + 26 * s - i * 13 * s, 34 * s, 30 * s,
                                i % 2 == 0 ? acc : light);
                    }
                    oval(c, cx + 52 * s * facing, cy - 22 * s, 24 * s, 20 * s, 0xFFFFFFFF);
                    for (int i = 0; i < n; i++)
                        drawGlyph(c, cx + ((i * 31) % 110 - 55) * s,
                                cy - 34 * s + ((i * 17) % 40) * s, 10 * s, 1, light);
                    break;
                case 7: // Rantai petir melompat antar titik
                    float px0 = cx - 62 * s * facing, py0 = cy - 44 * s;
                    for (int i = 1; i <= 5; i++) {
                        float px1 = cx + (-62 + i * 25) * s * facing;
                        float py1 = cy + (i % 2 == 0 ? -44 : 26) * s;
                        line(c, px0, py0, px1, py1, 0xFFFFEB3B, 8 * s);
                        line(c, px0, py0, px1, py1, 0xFFFFFFFF, 3.5f * s);
                        circle(c, px1, py1, 8 * s, 0xFFFFD54F);
                        px0 = px1; py0 = py1;
                    }
                    break;
                case 8: // Badai: awan + sambaran turun
                    oval(c, cx - 28 * s, cy - 48 * s, 38 * s, 20 * s, 0xFF455A64);
                    oval(c, cx + 24 * s, cy - 52 * s, 42 * s, 22 * s, 0xFF546E7A);
                    oval(c, cx, cy - 62 * s, 36 * s, 20 * s, 0xFF607D8B);
                    for (int i = -1; i <= 1; i++) {
                        float bx = cx + i * 38 * s;
                        poly(c, 0xFFFFEB3B, bx + 8 * s, cy - 36 * s, bx - 14 * s, cy + 8 * s,
                                bx + 2 * s, cy + 8 * s, bx - 10 * s, cy + 52 * s,
                                bx + 24 * s, cy - 2 * s, bx + 6 * s, cy - 2 * s);
                    }
                    break;
                case 9: // Dinding bangkit
                    for (int row = 0; row < 4; row++)
                        for (int col = 0; col < 4; col++) {
                            float bx = cx - 54 * s + col * 28 * s + (row % 2) * 12 * s;
                            float by = cy + 48 * s - row * 26 * s * Math.min(1f, p * 1.7f);
                            roundRect(c, bx, by - 22 * s, 26 * s, 22 * s,
                                    (row + col) % 2 == 0 ? acc : dark);
                            strokeRound(c, bx, by - 22 * s, 26 * s, 22 * s, 0xFF4E342E, 2.5f * s);
                        }
                    drawGlyph(c, cx, cy - 34 * s, 20 * s, 3, light);
                    break;
                case 10: // Gempa retakan
                    for (int i = 0; i < 6; i++) {
                        float ex = cx + (i - 2.5f) * 30 * s;
                        line(c, cx, cy + 46 * s, ex, cy + 62 * s, 0xFF4E342E, 6 * s);
                        line(c, ex, cy + 62 * s, ex + 16 * s, cy + 50 * s, 0xFF4E342E, 4 * s);
                    }
                    for (int i = 0; i < n; i++) {
                        float bx = cx + ((i * 43) % 116 - 58) * s;
                        float by = cy + 30 * s - p * (40 + (i % 4) * 22) * s;
                        poly(c, i % 2 == 0 ? acc : dark, bx - 11 * s, by + 8 * s,
                                bx, by - 13 * s, bx + 12 * s, by + 7 * s);
                    }
                    break;
                case 11: // Pusaran daun
                    for (int ring = 0; ring < 4; ring++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth((9 - ring * 1.6f) * s);
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        paint.setColor(ring % 2 == 0 ? acc : light);
                        float r = (20 + ring * 16 + p * 14) * s;
                        c.drawArc(new RectF(cx - r, cy - r * 0.8f, cx + r, cy + r * 0.8f),
                                (p * 360 + ring * 70) % 360, 225, false, paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                    for (int i = 0; i < n; i++) {
                        double a = p * 6 + i * 0.9;
                        drawGlyph(c, cx + (float) Math.cos(a) * 52 * s,
                                cy + (float) Math.sin(a) * 40 * s, 11 * s, 4, acc);
                    }
                    break;
                case 12: // Tornado berjalan
                    for (int i = 0; i < 6; i++) {
                        float ty = cy + 52 * s - i * 19 * s;
                        float w = (14 + i * 10) * s;
                        oval(c, cx + (float) Math.sin(p * 9 + i) * 10 * s, ty, w, 11 * s,
                                i % 2 == 0 ? acc : light);
                    }
                    for (int i = 0; i < 8; i++) {
                        double a = p * 8 + i;
                        drawGlyph(c, cx + (float) Math.cos(a) * (30 + i * 4) * s,
                                cy + 34 * s - i * 13 * s, 10 * s, 4, dark);
                    }
                    break;
                case 13: // Ribuan bilah angin
                    for (int i = 0; i < n + 6; i++) {
                        float bx = cx + ((i * 29 + (int) (p * 90)) % 124 - 62) * s;
                        float by = cy + ((i * 41) % 104 - 52) * s;
                        poly(c, i % 2 == 0 ? acc : light, bx - 18 * s * facing, by + 6 * s,
                                bx + 20 * s * facing, by - 8 * s, bx + 6 * s * facing, by + 10 * s);
                    }
                    break;
                case 14: // Lempar lurus berjejak
                    for (int i = 0; i < 3; i++) {
                        float t = Math.max(0f, Math.min(1f, p * 1.3f - i * 0.16f));
                        float bx = cx + facing * (-58 + t * 116) * s;
                        float by = cy + (i - 1) * 26 * s - t * 12 * s;
                        line(c, bx - facing * 34 * s, by + 8 * s, bx, by, light, 5 * s);
                        if (sk.element == 2) {
                            drawGlyph(c, bx, by, 17 * s, 2, 0xFFFFEB3B);
                        } else {
                            poly(c, 0xFFCFD8DC, bx - 6 * s, by + 8 * s,
                                    bx + facing * 30 * s, by - 8 * s, bx + 8 * s, by + 14 * s);
                            strokeCircle(c, bx - facing * 14 * s, by + 12 * s, 7 * s,
                                    0xFF78909C, 4 * s);
                        }
                    }
                    break;
                case 15: // Awan racun
                    for (int i = 0; i < 7; i++)
                        circle(c, cx + ((i * 31) % 96 - 48) * s,
                                cy + ((i * 19) % 56 - 28) * s - p * 16 * s,
                                (20 + (i % 3) * 8) * s, i % 2 == 0 ? 0xAA7CB342 : 0xAA9CCC65);
                    for (int i = 0; i < n; i++)
                        circle(c, cx + ((i * 37) % 104 - 52) * s,
                                cy + 40 * s - p * 80 * s - (i % 3) * 12 * s, 6 * s, 0xFF558B2F);
                    textCenter(c, "☠", cx, cy + 16 * s, 44 * s, 0xFF33691E, true);
                    break;
                case 16: // Klon berpisah
                    for (int i = -1; i <= 1; i++) {
                        float gx = cx + i * (26 + p * 30) * s;
                        int col = i == 0 ? dark : (acc & 0x00FFFFFF) | 0x88000000;
                        circle(c, gx, cy - 30 * s, 20 * s, col);
                        oval(c, gx, cy + 18 * s, 22 * s, 30 * s, col);
                        circle(c, gx - 7 * s, cy - 32 * s, 3.5f * s, 0xFFFFFFFF);
                        circle(c, gx + 7 * s, cy - 32 * s, 3.5f * s, 0xFFFFFFFF);
                    }
                    break;
                case 17: // Sembuh: cahaya + daun naik
                    circle(c, cx, cy, (34 + p * 26) * s, 0x3366BB6A);
                    for (int i = 0; i < n; i++) {
                        float bx = cx + ((i * 27) % 96 - 48) * s;
                        float by = cy + 48 * s - p * 96 * s - (i % 3) * 14 * s;
                        textCenter(c, "+", bx, by, 36 * s, 0xFF43A047, true);
                        if (i % 2 == 0) drawGlyph(c, bx + 18 * s, by - 18 * s, 11 * s, 4, 0xFFA5D6A7);
                    }
                    break;
                case 18: // Pukulan: kepalan raksasa / beruntun
                    int fists = sk.element == 3 ? 1 : 4;
                    for (int i = 0; i < fists; i++) {
                        float t = Math.max(0f, Math.min(1f, p * 1.4f - i * 0.18f));
                        float bx = cx + facing * (-46 + t * 84) * s;
                        float by = cy + (fists == 1 ? 0 : (i % 2 == 0 ? -24 : 22)) * s;
                        float r = (fists == 1 ? 34 : 21) * s;
                        oval(c, bx, by, r, r * 0.85f, sk.element == 3 ? acc : 0xFFFFCC99);
                        for (int f = 0; f < 4; f++)
                            circle(c, bx + (f - 1.5f) * r * 0.42f, by - r * 0.72f, r * 0.30f,
                                    sk.element == 3 ? dark : 0xFFFFCC99);
                        line(c, bx - facing * 52 * s, by, bx - facing * r, by, light, 6 * s);
                    }
                    break;
                case 19: // Ledakan segel
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6;
                        float r1 = 18 * s, r2 = (34 + p * 42) * s;
                        line(c, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                                cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2,
                                i % 2 == 0 ? 0xFFFF6D00 : 0xFFFFD54F, 8 * s);
                    }
                    circle(c, cx, cy, (20 + p * 22) * s, 0xFFFFD54F);
                    circle(c, cx, cy, (12 + p * 12) * s, 0xFFFFFFFF);
                    roundRect(c, cx - 16 * s, cy - 52 * s, 32 * s, 44 * s, 0xFFFFF3D6);
                    textCenter(c, "✸", cx, cy - 18 * s, 34 * s, 0xFFC62828, true);
                    break;
                case 20: // Langkah ringan: jejak + garis angin
                    for (int i = 0; i < 5; i++) {
                        float bx = cx + (-52 + i * 26) * s * facing;
                        float by = cy + 36 * s - (i % 2) * 30 * s;
                        oval(c, bx, by, 13 * s, 7 * s, i % 2 == 0 ? acc : light);
                        line(c, bx - 30 * s * facing, by - 16 * s, bx, by - 16 * s, light, 5 * s);
                    }
                    drawGlyph(c, cx + 40 * s * facing, cy - 38 * s, 18 * s, 4, acc);
                    break;
                case 21: // Tubuh baja: perisai dada membesar
                    float r = (30 + p * 26) * s;
                    poly(c, 0xFF78909C, cx, cy - r, cx + r * 0.85f, cy - r * 0.6f,
                            cx + r * 0.65f, cy + r * 0.5f, cx, cy + r,
                            cx - r * 0.65f, cy + r * 0.5f, cx - r * 0.85f, cy - r * 0.6f);
                    poly(c, 0xFFCFD8DC, cx, cy - r, cx + r * 0.85f, cy - r * 0.6f,
                            cx + r * 0.65f, cy + r * 0.5f, cx, cy + r);
                    drawGlyph(c, cx, cy, r * 0.42f, 3, 0xFF546E7A);
                    break;
                case 22: // Mode alam: matahari + daun berputar
                    circle(c, cx, cy - 22 * s, 28 * s, 0xFFFFD54F);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4 + p * 2;
                        line(c, cx + (float) Math.cos(a) * 34 * s, cy - 22 * s + (float) Math.sin(a) * 34 * s,
                                cx + (float) Math.cos(a) * 48 * s, cy - 22 * s + (float) Math.sin(a) * 48 * s,
                                0xFFFFB300, 6 * s);
                    }
                    for (int i = 0; i < n; i++) {
                        double a = p * 5 + i * 0.8;
                        drawGlyph(c, cx + (float) Math.cos(a) * 54 * s,
                                cy + 16 * s + (float) Math.sin(a) * 34 * s, 12 * s, 4, 0xFF43A047);
                    }
                    break;
                case 23: // Kubah aura
                    drawShieldBubble(c, cx, cy + 16 * s, System.currentTimeMillis());
                    drawGlyph(c, cx, cy - 6 * s, 24 * s, -1, acc);
                    break;
                case 24: // Penghalang gulungan terbuka
                    float w = (30 + p * 44) * s;
                    roundRect(c, cx - w, cy - 54 * s, w * 2, 108 * s, 0xFFFFF3D6);
                    strokeRound(c, cx - w, cy - 54 * s, w * 2, 108 * s, dark, 4 * s);
                    oval(c, cx - w, cy, 10 * s, 56 * s, 0xFF8D5A2B);
                    oval(c, cx + w, cy, 10 * s, 56 * s, 0xFF8D5A2B);
                    for (int i = 0; i < 4; i++)
                        line(c, cx - w * 0.7f, cy - 32 * s + i * 22 * s,
                                cx + w * 0.7f, cy - 32 * s + i * 22 * s, dark, 5 * s);
                    drawGlyph(c, cx, cy, 20 * s, -1, acc);
                    break;
                case 26: // Tarian Daun Ujian: cincin daun berputar + lencana
                    for (int i = 0; i < 12; i++) {
                        double a = p * 7 + i * Math.PI / 6;
                        drawGlyph(c, cx + (float) Math.cos(a) * 58 * s,
                                cy + (float) Math.sin(a) * 46 * s, 15 * s, 4,
                                i % 2 == 0 ? 0xFF43A047 : 0xFFA5D6A7);
                    }
                    circle(c, cx, cy, 22 * s, 0xFFFFF3D6);
                    strokeCircle(c, cx, cy, 22 * s, 0xFF2E7D32, 5 * s);
                    textCenter(c, "🏅", cx, cy + 8 * s, 24 * s, 0xFF2E7D32, true);
                    break;
                case 27: // Rantai Bayangan Jounin: rantai melingkar mengikat
                    for (int i = 0; i < 14; i++) {
                        double a = p * 4 + i * Math.PI / 7;
                        strokeCircle(c, cx + (float) Math.cos(a) * 56 * s,
                                cy + (float) Math.sin(a) * 44 * s, 10 * s, 0xFF263238, 6 * s);
                    }
                    oval(c, cx, cy + 10 * s, 24 * s, 32 * s, 0x88263238);
                    circle(c, cx, cy - 30 * s, 18 * s, 0x88263238);
                    textCenter(c, "⛓", cx, cy + 16 * s, 36 * s, 0xFFCFD8DC, true);
                    break;
                case 28: // Sembilan Klon Anbu: sembilan siluet menyerbu
                    for (int i = 0; i < 9; i++) {
                        float gx = cx + ((i % 3) - 1) * 52 * s
                                + facing * (p * 30 - 15) * s * ((i % 3) - 1);
                        float gy = cy + ((i / 3) - 1) * 44 * s;
                        int col = i == 4 ? 0xFF263238 : 0x99263238;
                        circle(c, gx, gy - 16 * s, 13 * s, col);
                        oval(c, gx, gy + 14 * s, 15 * s, 19 * s, col);
                        oval(c, gx, gy - 16 * s, 10 * s, 13 * s, 0xFFFFF3D6);
                        oval(c, gx - 4 * s, gy - 19 * s, 2.5f * s, 4 * s, 0xFF263238);
                        oval(c, gx + 4 * s, gy - 19 * s, 2.5f * s, 4 * s, 0xFF263238);
                    }
                    break;
                case 29: // Segel Lima Elemen Kage: lima lambang meledak berurutan
                    for (int i = 0; i < 5; i++) {
                        double a = -Math.PI / 2 + i * 2 * Math.PI / 5 + p * 2;
                        float rr = (26 + p * 42) * s;
                        float gx = cx + (float) Math.cos(a) * rr;
                        float gy = cy + (float) Math.sin(a) * rr * 0.85f;
                        circle(c, gx, gy, 21 * s, Art.accent(i));
                        drawGlyph(c, gx, gy, 14 * s, i, 0xFFFFFFFF);
                    }
                    circle(c, cx, cy, (16 + p * 18) * s, 0xFFFFD54F);
                    textCenter(c, "✸", cx, cy + 12 * s, 36 * s, 0xFF6A1B9A, true);
                    break;
                case 30: // Pusaran Gulungan Badai: gulungan + tornado
                    roundRect(c, cx - 58 * s, cy - 52 * s, 34 * s, 104 * s, 0xFFFFF3D6);
                    strokeRound(c, cx - 58 * s, cy - 52 * s, 34 * s, 104 * s, 0xFF0277BD, 4 * s);
                    for (int i = 0; i < 6; i++) {
                        float yy = cy - 44 * s + i * 17 * s;
                        float ww = (14 + i * 8 + p * 12) * s;
                        line(c, cx + 34 * s - ww, yy, cx + 34 * s + ww, yy,
                                i % 2 == 0 ? 0xFF29B6F6 : 0xFFB3E5FC, 8 * s);
                    }
                    drawGlyph(c, cx - 41 * s, cy, 15 * s, 1, 0xFF0277BD);
                    break;
                case 31: // Cakar Gerhana: bulan gerhana + tiga cakaran
                    circle(c, cx - 26 * s, cy - 30 * s, 30 * s, 0xFFFFF8E1);
                    circle(c, cx - 14 * s, cy - 38 * s, 26 * s, 0xFF263238);
                    for (int i = -1; i <= 1; i++) {
                        line(c, cx - 44 * s, cy + (10 + i * 26) * s,
                                cx + 56 * s, cy + (34 + i * 26) * s, 0xFF7CB342, 11 * s);
                        line(c, cx - 44 * s, cy + (10 + i * 26) * s,
                                cx + 56 * s, cy + (34 + i * 26) * s, 0xFFFFFFFF, 4 * s);
                    }
                    break;
                case 32: { // Hantaman Langit Retak: meteor retak jatuh membelah arena
                    float mx = cx - facing * (70 - p * 90) * s;
                    float my = cy - (84 - p * 72) * s;
                    line(c, mx - facing * 70 * s, my - 54 * s, mx, my, 0xFFFFD54F, 13 * s);
                    line(c, mx - facing * 52 * s, my - 66 * s, mx, my, 0xFFEF6C00, 7 * s);
                    circle(c, mx, my, 30 * s, 0xFFEF6C00);
                    circle(c, mx, my, 19 * s, 0xFFFFF8E1);
                    poly(c, 0xFF4A148C, mx - 18 * s, my - 28 * s, mx + 4 * s, my - 4 * s,
                            mx - 10 * s, my + 2 * s, mx + 18 * s, my + 28 * s,
                            mx + 2 * s, my + 8 * s, mx - 24 * s, my + 18 * s);
                    if (p > 0.55f) {
                        for (int i = 0; i < n; i++) {
                            double a = i * 2 * Math.PI / n;
                            line(c, cx, cy + 42 * s,
                                    cx + (float) Math.cos(a) * 78 * s,
                                    cy + 42 * s + (float) Math.sin(a) * 24 * s,
                                    i % 2 == 0 ? 0xFFFFD54F : 0xFFAB47BC, 5 * s);
                        }
                    }
                    break;
                }
                case 33: { // Benteng Cermin Langit: kubah cermin berputar + pantulan
                    for (int ring = 0; ring < 3; ring++) {
                        float rr = (58 + ring * 17 + (float) Math.sin(p * 6.28) * 4) * s;
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth((8 - ring * 2) * s);
                        paint.setColor(ring == 1 ? 0xFFFFD54F : 0xFF81D4FA);
                        c.drawArc(new RectF(cx - rr, cy - rr, cx + rr, cy + rr),
                                p * 360 + ring * 55, 235, false, paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                    poly(c, 0x88B3E5FC, cx, cy - 72 * s, cx + 54 * s, cy - 34 * s,
                            cx + 42 * s, cy + 48 * s, cx, cy + 76 * s,
                            cx - 42 * s, cy + 48 * s, cx - 54 * s, cy - 34 * s);
                    line(c, cx - 36 * s, cy + 44 * s, cx + 40 * s, cy - 46 * s,
                            0xFFFFFFFF, 7 * s);
                    break;
                }
                case 34: { // Tusukan Bintang Jatuh: bintang menukik ke titik lemah
                    float sx = cx - facing * (86 - p * 96) * s;
                    float sy = cy - (78 - p * 58) * s;
                    line(c, sx - facing * 78 * s, sy - 42 * s, sx, sy, 0xFFFF8F00, 10 * s);
                    textCenter(c, "★", sx, sy + 22 * s, 72 * s, 0xFFFFD54F, true);
                    poly(c, 0xFFFFFFFF, sx, sy + 12 * s,
                            cx + facing * 44 * s, cy + 8 * s, sx + facing * 18 * s, sy + 34 * s);
                    strokeCircle(c, cx + facing * 28 * s, cy, (18 + p * 22) * s,
                            0xFFC62828, 5 * s);
                    line(c, cx + facing * 8 * s, cy, cx + facing * 48 * s, cy,
                            0xFFC62828, 4 * s);
                    break;
                }
                case 35: { // Segel Rantai Waktu: jam berhenti + rantai mengunci
                    strokeCircle(c, cx, cy - 8 * s, 54 * s, 0xFF4A148C, 11 * s);
                    strokeCircle(c, cx, cy - 8 * s, 42 * s, 0xFFFFD54F, 4 * s);
                    line(c, cx, cy - 8 * s, cx, cy - 46 * s, 0xFF4A148C, 8 * s);
                    line(c, cx, cy - 8 * s, cx + 34 * s, cy + 10 * s, 0xFF4A148C, 8 * s);
                    for (int i = 0; i < 7; i++) {
                        float lx = cx - 78 * s + i * 26 * s;
                        float ly = cy + 54 * s - (i % 2) * 14 * s - p * 10 * s;
                        strokeCircle(c, lx, ly, 15 * s, 0xFF78909C, 6 * s);
                    }
                    for (int i = 0; i < n; i++) {
                        double a = i * 2 * Math.PI / n - p * 1.5;
                        circle(c, cx + (float) Math.cos(a) * 72 * s,
                                cy - 8 * s + (float) Math.sin(a) * 72 * s,
                                5 * s, 0xFFAB47BC);
                    }
                    break;
                }
                case 36: { // Akar Bulan Penghisap: akar menarik cahaya kehidupan
                    circle(c, cx - 44 * s, cy - 58 * s, 28 * s, 0xFFFFF8E1);
                    circle(c, cx - 32 * s, cy - 66 * s, 24 * s, 0xFF4A148C);
                    for (int i = -2; i <= 2; i++) {
                        float bx = cx + i * 28 * s;
                        line(c, bx, cy + 62 * s, bx + (float) Math.sin(p * 6 + i) * 18 * s,
                                cy - 28 * s, 0xFF33691E, 9 * s);
                        drawGlyph(c, bx, cy - 34 * s, 15 * s, 4, 0xFF66BB6A);
                    }
                    for (int i = 0; i < n; i++) {
                        float t = (i / (float) n + p) % 1f;
                        circle(c, cx + facing * (70 - t * 110) * s,
                                cy + 34 * s - t * 74 * s, (7 - t * 3) * s,
                                i % 2 == 0 ? 0xFF66BB6A : 0xFFFFD54F);
                    }
                    textCenter(c, "+", cx + 52 * s, cy - 42 * s, 44 * s, 0xFF2E7D32, true);
                    break;
                }
                case 37: { // Kabut Bara Beracun: kabut ungu membakar perlahan
                    for (int i = 0; i < n; i++) {
                        float px = cx + ((i * 41) % 150 - 75) * s
                                + (float) Math.sin(p * 6 + i) * 12 * s;
                        float py = cy + ((i * 29) % 92 - 46) * s;
                        circle(c, px, py, (20 + (i % 4) * 7) * s,
                                i % 2 == 0 ? 0x997B1FA2 : 0x99AB47BC);
                        if (i % 3 == 0)
                            drawGlyph(c, px, py + 18 * s, 15 * s, 0, 0xFFFF7043);
                    }
                    oval(c, cx, cy + 58 * s, 76 * s, 16 * s, 0x664A148C);
                    break;
                }
                case 38: { // Gembok Chakra Langit: gembok raksasa menutup chakra
                    float drop = (1f - Math.min(1f, p * 1.4f)) * 54 * s;
                    roundRect(c, cx - 52 * s, cy - 6 * s - drop, 104 * s, 82 * s,
                            0xFFFFD54F);
                    strokeRound(c, cx - 52 * s, cy - 6 * s - drop, 104 * s, 82 * s,
                            0xFF8D6E00, 5 * s);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(13 * s); paint.setColor(0xFF78909C);
                    c.drawArc(new RectF(cx - 38 * s, cy - 78 * s - drop,
                            cx + 38 * s, cy + 8 * s - drop), 180, 180, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    circle(c, cx, cy + 28 * s - drop, 15 * s, 0xFF4A148C);
                    line(c, cx, cy + 36 * s - drop, cx, cy + 60 * s - drop,
                            0xFF4A148C, 9 * s);
                    for (int i = 0; i < 5; i++)
                        drawGlyph(c, cx - 64 * s + i * 32 * s, cy + 82 * s,
                                12 * s, i, Art.accent(i));
                    break;
                }
                case 39: { // Bayangan Cermin Pembalas: bayangan siap membalas
                    float off = (float) Math.sin(p * 6.28) * 18 * s;
                    circle(c, cx - 42 * s + off, cy - 42 * s, 27 * s, 0xFF263238);
                    oval(c, cx - 42 * s + off, cy + 28 * s, 34 * s, 50 * s, 0xFF263238);
                    circle(c, cx + 42 * s - off, cy - 42 * s, 27 * s, 0xFFB3E5FC);
                    oval(c, cx + 42 * s - off, cy + 28 * s, 34 * s, 50 * s, 0xFFB3E5FC);
                    line(c, cx, cy - 82 * s, cx, cy + 82 * s, 0xFFFFD54F, 7 * s);
                    poly(c, 0xFFFFFFFF, cx - 8 * s, cy - 4 * s,
                            cx + facing * 78 * s, cy - 34 * s,
                            cx + facing * 30 * s, cy + 22 * s);
                    break;
                }
                case 40: { // Pukulan gerbang: kepalan meluncur + gelombang
                    float px = cx + facing * (p * 90 - 45) * s;
                    oval(c, px, cy, 34 * s, 28 * s, 0xFFFFCC99);
                    for (int i = 0; i < 4; i++)
                        circle(c, px + facing * 26 * s, cy + (i - 1.5f) * 16 * s, 11 * s, 0xFFFFCC99);
                    for (int i = 0; i < 3; i++)
                        strokeCircle(c, cx + facing * 62 * s, cy, (18 + i * 20 + p * 16) * s,
                                0xFFFFD54F, 5 * s);
                    break;
                }
                case 41: { // Tendangan putar: tiga busur kaki berputar
                    for (int i = 0; i < 3; i++) {
                        double a = p * 6.28 + i * 2.09;
                        float px = cx + (float) Math.cos(a) * 56 * s;
                        float py = cy + (float) Math.sin(a) * 40 * s;
                        poly(c, 0xFF66BB6A, px - 26 * s, py, px + 26 * s, py - 12 * s,
                                px + 26 * s, py + 12 * s);
                    }
                    strokeCircle(c, cx, cy, 62 * s, 0xFFA5D6A7, 5 * s);
                    break;
                }
                case 42: { // Kuda-kuda batu: batu bangkit di kaki
                    for (int i = -2; i <= 2; i++) {
                        float h = (34 + (2 - Math.abs(i)) * 22) * s * Math.min(1f, p * 1.6f);
                        poly(c, i % 2 == 0 ? 0xFF78909C : 0xFF546E7A,
                                cx + i * 34 * s - 20 * s, cy + 66 * s,
                                cx + i * 34 * s, cy + 66 * s - h,
                                cx + i * 34 * s + 20 * s, cy + 66 * s);
                    }
                    strokeCircle(c, cx, cy - 34 * s, 30 * s, 0xFFFFD54F, 6 * s);
                    break;
                }
                case 43: { // Napas pendekar: lingkaran napas membesar
                    for (int i = 0; i < 3; i++)
                        strokeCircle(c, cx, cy, (22 + i * 24 + p * 18) * s,
                                i % 2 == 0 ? 0xFF66BB6A : 0xFFA5D6A7, 6 * s);
                    textCenter(c, "+", cx, cy + 24 * s, 62 * s, 0xFF2E7D32, true);
                    break;
                }
                case 44: { // Siku senyap: garis siku + kilat
                    float px = cx + facing * (p * 80 - 40) * s;
                    poly(c, 0xFFFFCC99, px - facing * 52 * s, cy - 44 * s,
                            px + facing * 34 * s, cy, px - facing * 52 * s, cy + 44 * s,
                            px - facing * 18 * s, cy);
                    drawGlyph(c, px + facing * 52 * s, cy - 34 * s, 26 * s, 2, 0xFFFFD54F);
                    break;
                }
                case 45: { // Hantaman akar: akar menghantam + retakan
                    for (int i = -2; i <= 2; i++)
                        line(c, cx + i * 24 * s, cy - 76 * s,
                                cx + i * 42 * s, cy + 40 * s, 0xFF33691E, 11 * s);
                    poly(c, 0xFF4E342E, cx - 84 * s, cy + 78 * s, cx - 30 * s, cy + 38 * s,
                            cx + 8 * s, cy + 64 * s, cx + 44 * s, cy + 34 * s,
                            cx + 84 * s, cy + 78 * s);
                    break;
                }
                case 46: { // Kabut mimpi: awan ungu + bulan
                    for (int i = 0; i < n; i++) {
                        float px = cx + ((i * 43) % 150 - 75) * s
                                + (float) Math.sin(p * 5 + i) * 14 * s;
                        float py = cy + ((i * 31) % 90 - 45) * s;
                        circle(c, px, py, (18 + (i % 4) * 7) * s,
                                i % 2 == 0 ? 0x99B39DDB : 0x999575CD);
                    }
                    circle(c, cx + 48 * s, cy - 56 * s, 24 * s, 0xFFFFF8E1);
                    circle(c, cx + 60 * s, cy - 64 * s, 20 * s, 0xFF4527A0);
                    break;
                }
                case 47: { // Lonceng sunyi: lonceng + gelombang suara
                    float sway = (float) Math.sin(p * 12) * 10 * s;
                    poly(c, 0xFFFFD54F, cx - 40 * s + sway, cy + 34 * s,
                            cx - 24 * s + sway, cy - 40 * s,
                            cx + 24 * s + sway, cy - 40 * s,
                            cx + 40 * s + sway, cy + 34 * s);
                    roundRect(c, cx - 52 * s + sway, cy + 30 * s, 104 * s, 16 * s, 0xFF8D5A2B);
                    circle(c, cx + sway, cy + 62 * s, 13 * s, 0xFF6D3B12);
                    for (int i = 0; i < 3; i++)
                        strokeCircle(c, cx, cy - 8 * s, (44 + i * 26 + p * 14) * s,
                                0xFFB39DDB, 5 * s);
                    break;
                }
                case 48: { // Bunga tidur: kelopak gugur
                    for (int i = 0; i < n; i++) {
                        float px = cx + ((i * 47) % 150 - 75) * s
                                + (float) Math.sin(p * 7 + i * 2) * 16 * s;
                        float py = cy - 74 * s + ((i * 37 + (int) (p * 140)) % 140) * s;
                        oval(c, px, py, 15 * s, 9 * s, i % 2 == 0 ? 0xFFF48FB1 : 0xFFF8BBD0);
                    }
                    circle(c, cx, cy + 58 * s, 14 * s, 0xFFFFD54F);
                    break;
                }
                case 49: { // Cermin kabut: cermin oval + pantulan cahaya
                    oval(c, cx, cy, 48 * s, 68 * s, 0xFFB3E5FC);
                    oval(c, cx - 14 * s, cy - 26 * s, 15 * s, 28 * s, 0xFFFFFFFF);
                    strokeCircle(c, cx, cy, 72 * s, 0xFFFFD54F, 6 * s);
                    poly(c, 0x88FFFFFF, cx + 10 * s, cy + 30 * s,
                            cx + facing * 86 * s, cy - 20 * s,
                            cx + 34 * s, cy + 48 * s);
                    break;
                }
                case 50: { // Bisikan sumur: sumur + gelombang naik
                    roundRect(c, cx - 54 * s, cy + 6 * s, 108 * s, 66 * s, 0xFF78909C);
                    oval(c, cx, cy + 4 * s, 54 * s, 16 * s, 0xFF263238);
                    for (int i = 0; i < 3; i++)
                        strokeCircle(c, cx, cy - 30 * s - p * 22 * s,
                                (20 + i * 24) * s, 0xFF9575CD, 5 * s);
                    break;
                }
                case 51: { // Gerbang mimpi terbalik: gerbang berputar
                    float rot = (float) Math.sin(p * 6.28) * 12 * s;
                    poly(c, 0xFF6A1B9A, cx - 78 * s + rot, cy + 62 * s,
                            cx + 78 * s + rot, cy + 62 * s,
                            cx + 48 * s + rot, cy + 30 * s, cx - 48 * s + rot, cy + 30 * s);
                    roundRect(c, cx - 58 * s - rot, cy - 66 * s, 22 * s, 100 * s, 0xFF4527A0);
                    roundRect(c, cx + 36 * s - rot, cy - 66 * s, 22 * s, 100 * s, 0xFF4527A0);
                    circle(c, cx, cy - 18 * s, 20 * s, 0xFFCE93D8);
                    strokeCircle(c, cx, cy - 18 * s, 34 * s, 0xFFB39DDB, 5 * s);
                    break;
                }
                default: // Fokus alam: mata + daun
                    oval(c, cx, cy, 58 * s, 34 * s, 0xFFFFFFFF);
                    strokeCircle(c, cx, cy, 30 * s, 0xFF2E7D32, 5 * s);
                    circle(c, cx, cy, (14 + p * 8) * s, 0xFF43A047);
                    circle(c, cx, cy, 8 * s, 0xFF263238);
                    circle(c, cx - 6 * s, cy - 8 * s, 4 * s, 0xFFFFFFFF);
                    drawGlyph(c, cx + 44 * s, cy - 44 * s, 18 * s, 4, 0xFF66BB6A);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3 + p * 2;
                        circle(c, cx + (float) Math.cos(a) * 64 * s,
                                cy + (float) Math.sin(a) * 46 * s, 5 * s, 0xFFA5D6A7);
                    }
            }
        }

        /** Siluet panggilan elemen: naga/garuda/raksasa/elang orisinal. */
        void drawSummonSilhouette(Canvas c, float cx, float cy, float s, int element,
                                  int facing, float p) {
            int acc = Art.accent(element), light = Art.light(element), dark = Art.dark(element);
            float dive = (float) Math.sin(Math.min(1f, p) * Math.PI) * 18 * s;
            float x = cx, y = cy - dive;
            if (element == 3) { // Raksasa batu
                oval(c, x, y + 26 * s, 44 * s, 48 * s, acc);
                oval(c, x, y + 18 * s, 32 * s, 36 * s, light);
                circle(c, x, y - 34 * s, 28 * s, acc);
                circle(c, x - 10 * s, y - 38 * s, 5 * s, 0xFFFFD54F);
                circle(c, x + 10 * s, y - 38 * s, 5 * s, 0xFFFFD54F);
                line(c, x - 38 * s, y, x - 68 * s, y + 40 * s, dark, 24 * s);
                line(c, x + 38 * s, y, x + 68 * s * facing, y - 26 * s, dark, 24 * s);
                circle(c, x + 70 * s * facing, y - 28 * s, 17 * s, acc);
                for (int i = 0; i < 5; i++)
                    poly(c, dark, x - 30 * s + i * 15 * s, y - 52 * s,
                            x - 22 * s + i * 15 * s, y - 74 * s,
                            x - 14 * s + i * 15 * s, y - 52 * s);
                return;
            }
            // Badan melengkung bersayap (naga/garuda/elang sesuai elemen)
            for (int i = 0; i < 6; i++) {
                float t = i / 5f;
                float bx = x + facing * (-58 + t * 104) * s;
                float by = y + (float) Math.sin(t * 4.2 + p * 4) * 20 * s;
                circle(c, bx, by, (24 - i * 2.4f) * s, i % 2 == 0 ? acc : dark);
                oval(c, bx, by + 8 * s, (15 - i) * s, 9 * s, light);
            }
            float hx = x + 56 * s * facing, hy = y - 6 * s;
            circle(c, hx, hy, 25 * s, acc);
            poly(c, light, hx + 12 * s * facing, hy - 4 * s, hx + 44 * s * facing, hy + 6 * s,
                    hx + 12 * s * facing, hy + 14 * s);
            circle(c, hx + 8 * s * facing, hy - 8 * s, 5 * s, 0xFF263238);
            // Sayap besar
            float flap = (float) Math.sin(p * 18) * 16 * s;
            poly(c, dark, x - 6 * s, y - 14 * s, x - 62 * s, y - 66 * s - flap,
                    x - 30 * s, y - 8 * s, x - 52 * s, y + 16 * s, x - 2 * s, y + 14 * s);
            poly(c, acc, x + 16 * s, y - 16 * s, x + 30 * s, y - 72 * s - flap,
                    x + 44 * s, y - 18 * s, x + 24 * s, y + 8 * s);
            if (element == 0 || element == 1) { // tanduk naga
                poly(c, 0xFFFFECB3, hx - 8 * s * facing, hy - 20 * s,
                        hx - 20 * s * facing, hy - 46 * s, hx + 6 * s * facing, hy - 24 * s);
                line(c, hx + 30 * s * facing, hy + 8 * s, hx + 52 * s * facing, hy + 2 * s,
                        0xFFFFFFFF, 4 * s);
            } else { // jambul burung petir/angin
                for (int i = 0; i < 3; i++)
                    line(c, hx - 6 * s * facing, hy - 20 * s,
                            hx - (22 + i * 8) * s * facing, hy - (44 - i * 6) * s, dark, 7 * s);
            }
            drawGlyph(c, x, y + 2 * s, 20 * s, element, 0xFFFFFFFF);
        }

        /**
         * Animasi serang senjata dari titik asal ke sasaran; tiap senjata
         * beda gerak, jejak, dan dampak. frac 0..1.
         */
        void drawWeaponAnim(Canvas c, float fromX, float fromY, float toX, float toY,
                            float s, int weaponId, float frac, int facing) {
            int motion = CatalogArt.weaponMotion(weaponId);
            GameData.Item it = GameData.item(weaponId);
            int pri = it == null ? 0xFFCFD8DC : CatalogArt.primary(it);
            int sec = it == null ? 0xFFFFD54F : CatalogArt.secondary(it);
            float p = Math.max(0f, Math.min(1f, frac));
            float midX = (fromX + toX) / 2, midY = (fromY + toY) / 2;
            switch (motion) {
                case 0: { // Lempar berputar, shuriken kembali
                    boolean boomerang = weaponId == 34;
                    float t = boomerang ? (p < 0.55f ? p / 0.55f : 1f - (p - 0.55f) / 0.45f)
                            : Math.min(1f, p * 1.25f);
                    float bx = fromX + (toX - fromX) * t;
                    float by = fromY + (toY - fromY) * t - (float) Math.sin(t * Math.PI) * 46 * s;
                    line(c, bx - facing * 56 * s, by + 14 * s, bx, by, sec, 5 * s);
                    c.save(); c.translate(bx, by); c.rotate(p * 720 * facing);
                    drawWeaponArt(c, 0, 0, s * 0.72f, CatalogArt.variantOf(it), pri, sec);
                    c.restore();
                    break;
                }
                case 4: { // Panah daun melengkung
                    float t = Math.min(1f, p * 1.3f);
                    float bx = fromX + (toX - fromX) * t;
                    float by = fromY + (toY - fromY) * t - (float) Math.sin(t * Math.PI) * 90 * s;
                    line(c, bx - facing * 62 * s, by + 18 * s, bx, by, 0xFF8D5A2B, 7 * s);
                    poly(c, 0xFFCFD8DC, bx, by - 11 * s, bx + facing * 30 * s, by, bx, by + 11 * s);
                    drawGlyph(c, bx - facing * 62 * s, by + 18 * s, 15 * s, 4, sec);
                    for (int i = 0; i < 6; i++)
                        circle(c, bx - facing * i * 26 * s, by + 10 * s + i * 5 * s, 4 * s, sec);
                    break;
                }
                case 2: { // Tusuk lurus berulang (belati/tombak)
                    int hits = weaponId == 35 ? 3 : 1;
                    for (int i = 0; i < hits; i++) {
                        float t = Math.max(0f, Math.min(1f, p * 1.5f - i * 0.22f));
                        float bx = fromX + (toX - fromX) * t;
                        float by = toY + (i - (hits - 1) / 2f) * 34 * s;
                        line(c, bx - facing * 92 * s, by, bx, by, pri, 10 * s);
                        poly(c, 0xFFFFFFFF, bx, by - 12 * s, bx + facing * 36 * s, by, bx, by + 12 * s);
                        line(c, bx - facing * 120 * s, by, bx - facing * 92 * s, by, sec, 6 * s);
                    }
                    break;
                }
                case 7: { // Rantai melengkung berbandul
                    float swing = (float) Math.sin(p * Math.PI);
                    float bx = fromX + (toX - fromX) * Math.min(1f, p * 1.2f);
                    float by = toY - swing * 70 * s;
                    for (int i = 0; i < 10; i++) {
                        float t = i / 9f;
                        float lx = fromX + (bx - fromX) * t;
                        float ly = fromY + (by - fromY) * t + (float) Math.sin(t * Math.PI) * 44 * s;
                        strokeCircle(c, lx, ly, 10 * s, pri, 5 * s);
                    }
                    drawWeaponArt(c, bx + facing * 26 * s, by + 22 * s, s * 0.8f, 10, pri, sec);
                    break;
                }
                case 8: { // Kibasan kipas: pusaran berjalan
                    for (int i = 0; i < 4; i++) {
                        float t = Math.max(0f, Math.min(1f, p * 1.25f - i * 0.13f));
                        float bx = fromX + (toX - fromX) * t;
                        drawSkillMotif(c, bx, toY, s * 0.72f, 16, t, facing);
                    }
                    break;
                }
                case 11: { // Semburan naga awan
                    drawSkillMotif(c, midX, midY, s * 1.05f, 3, p, facing);
                    for (int i = 0; i < 8; i++) {
                        float t = (i / 8f + p * 0.5f) % 1f;
                        circle(c, fromX + (toX - fromX) * t,
                                toY + (float) Math.sin(i * 2.2) * 30 * s,
                                (8 + t * 12) * s, i % 2 == 0 ? 0xAAFFFFFF : 0xAA81D4FA);
                    }
                    break;
                }
                case 10: { // Pedang kembar: dua tebasan menyilang
                    for (int side = -1; side <= 1; side += 2) {
                        float off = side * 44 * s * (1 - p);
                        line(c, toX - facing * 84 * s, toY + off - 70 * s,
                                toX + facing * 84 * s, toY - off + 54 * s, pri, 13 * s);
                        line(c, toX - facing * 84 * s, toY + off - 70 * s,
                                toX + facing * 84 * s, toY - off + 54 * s, 0xFFFFFFFF, 5 * s);
                    }
                    drawGlyph(c, toX, toY, 24 * s, 4, sec);
                    break;
                }
                case 6: { // Cakar/tangan: tiga garis cakaran
                    for (int i = -1; i <= 1; i++) {
                        float y0 = toY + i * 34 * s;
                        line(c, toX - facing * 78 * s, y0 - 44 * s + p * 30 * s,
                                toX + facing * 66 * s, y0 + 34 * s, pri, 10 * s);
                        line(c, toX - facing * 78 * s, y0 - 44 * s + p * 30 * s,
                                toX + facing * 66 * s, y0 + 34 * s, 0xFFFFFFFF, 4 * s);
                    }
                    break;
                }
                case 5: { // Sabitan bulan sabit
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(20 * s); paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setColor(pri);
                    float r = (54 + p * 44) * s;
                    c.drawArc(new RectF(toX - r, toY - r, toX + r, toY + r),
                            facing > 0 ? -120 + p * 90 : 30 - p * 90, 190, false, paint);
                    paint.setStrokeWidth(8 * s); paint.setColor(0xFFFFFFFF);
                    c.drawArc(new RectF(toX - r, toY - r, toX + r, toY + r),
                            facing > 0 ? -120 + p * 90 : 30 - p * 90, 190, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    textCenter(c, "☾", toX, toY - 58 * s, 40 * s, sec, true);
                    break;
                }
                case 3: { // Hantaman tongkat lentera: lingkaran cahaya
                    float bx = fromX + (toX - fromX) * Math.min(1f, p * 1.3f);
                    drawWeaponArt(c, bx, toY - 30 * s, s * 0.9f, 6, pri, sec);
                    for (int ring = 0; ring < 3; ring++)
                        strokeCircle(c, toX, toY, (26 + ring * 26 + p * 30) * s,
                                ring % 2 == 0 ? 0xFFFFB74D : 0xFFFFD54F, 6 * s);
                    break;
                }
                case 9: { // Belahan kapak + guncangan
                    float ang = -70 + p * 130;
                    c.save(); c.translate(toX - facing * 30 * s, toY - 20 * s);
                    c.rotate(facing * ang * 0.45f);
                    drawWeaponArt(c, 0, 0, s * 1.05f, 13, pri, sec);
                    c.restore();
                    if (p > 0.55f) drawSkillMotif(c, toX, toY + 30 * s, s * 0.8f, 14, p, facing);
                    break;
                }
                default: { // Ayunan pedang: busur tebasan + jejak elemen senjata
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    float r = (86 + p * 36) * s;
                    paint.setStrokeWidth(22 * s); paint.setColor((pri & 0x00FFFFFF) | 0x99000000);
                    c.drawArc(new RectF(toX - r, toY - r, toX + r, toY + r),
                            facing > 0 ? -105 + p * 80 : 15 - p * 80, 150, false, paint);
                    paint.setStrokeWidth(9 * s); paint.setColor(0xFFFFFFFF);
                    c.drawArc(new RectF(toX - r, toY - r, toX + r, toY + r),
                            facing > 0 ? -105 + p * 80 : 15 - p * 80, 150, false, paint);
                    paint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 7; i++) {
                        double a = Math.toRadians((facing > 0 ? -80 : 260) + i * 22 + p * 60);
                        circle(c, toX + (float) Math.cos(a) * r,
                                toY + (float) Math.sin(a) * r, 6 * s, sec);
                    }
                    drawWeaponArt(c, midX, midY - 46 * s, s * 0.62f,
                            it == null ? 0 : CatalogArt.variantOf(it), pri, sec);
                }
            }
            // Bintang dampak bersama di sasaran pada akhir animasi
            if (p > 0.62f) {
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + p * 3;
                    textCenter(c, "✦", toX + (float) Math.cos(a) * (36 + p * 42) * s,
                            toY + (float) Math.sin(a) * (30 + p * 34) * s,
                            26 * s, 0xFFFFD54F, true);
                }
            }
        }

        /** Karakter memakai perlengkapan terpasang (senjata di tangan,
         *  pola pakaian, ikat, sarung, sepatu, jimat). */
        void drawChibiGear(Canvas c, float x, float y, float s, int gender, int hair,
                           int outfit, int headband, int facing, boolean hurt, long t,
                           int element, int pose, int[] gear) {
            drawChibiGear(c, x, y, s, gender, hair, outfit, headband, facing,
                    hurt, t, element, pose, gear, -1);
        }

        void drawChibiGear(Canvas c, float x, float y, float s, int gender, int hair,
                           int outfit, int headband, int facing, boolean hurt, long t,
                           int element, int pose, int[] gear, int accessory) {
            if (drawCharSprite(c, x, y, s, gender, hair, outfit, headband, facing, hurt, t,
                    element, pose, gear, accessory)) return;
            drawAccessory(c, x, y, s, accessory, true);
            int outfitCol = outfit, bandCol = headband;
            if (gear != null && gear.length > 1 && GameData.item(gear[1]) != null)
                outfitCol = CatalogArt.primary(GameData.item(gear[1]));
            if (gear != null && gear.length > 2 && GameData.item(gear[2]) != null)
                bandCol = CatalogArt.primary(GameData.item(gear[2]));
            drawChibi(c, x, y, s, gender, hair, outfitCol, bandCol, facing, hurt, t, element, pose);
            if (gear == null) return;
            float bob = (float) Math.sin(t / 280.0 + x) * 3f * s;
            float yy = y + bob;
            float lean = pose == 1 ? 10f * s * facing : pose == 2 ? -8f * s * facing : 0f;
            // Pola pakaian terpasang di dada/perut
            if (gear.length > 1 && GameData.item(gear[1]) != null) {
                GameData.Item cloth = GameData.item(gear[1]);
                drawPattern(c, x - 26 * s + lean, yy + 4 * s, 52 * s, 40 * s,
                        CatalogArt.pattern(cloth), CatalogArt.secondary(cloth));
            }
            // Jimat liontin di dada
            if (gear.length > 5 && GameData.item(gear[5]) != null) {
                GameData.Item amu = GameData.item(gear[5]);
                line(c, x - 14 * s + lean, yy - 18 * s, x + lean, yy + 6 * s, 0xFF6D4C41, 3.5f * s);
                line(c, x + 14 * s + lean, yy - 18 * s, x + lean, yy + 6 * s, 0xFF6D4C41, 3.5f * s);
                circle(c, x + lean, yy + 12 * s, 16 * s, 0x33FFD54F);
                circle(c, x + lean, yy + 12 * s, 10 * s, CatalogArt.primary(amu));
                oval(c, x - 3 * s + lean, yy + 8 * s, 4 * s, 6 * s, 0x99FFFFFF);
                drawGlyph(c, x + lean, yy + 12 * s, 7 * s, CatalogArt.variantOf(amu) % 5,
                        CatalogArt.secondary(amu));
            }
            // Sarung tangan di kedua tangan
            if (gear.length > 3 && GameData.item(gear[3]) != null) {
                int gc = CatalogArt.primary(GameData.item(gear[3]));
                float hx = x + (pose == 1 ? 66 : 54) * s * facing + lean;
                float hy = yy + (pose == 1 ? -26 : 13) * s;
                circle(c, hx, hy, 12 * s, gc);
                circle(c, x - 48 * s * facing, yy + 21 * s, 11 * s, gc);
                // Buku jari + pelat sarung tangan
                for (int f = 0; f < 3; f++) {
                    circle(c, hx + (f - 1) * 7 * s * facing, hy - 8 * s, 3.6f * s,
                            Art.shade(gc, 0.35f));
                    circle(c, x - 48 * s * facing + (f - 1) * 6 * s, yy + 14 * s,
                            3.2f * s, Art.shade(gc, 0.35f));
                }
                drawGlyph(c, hx, hy + 2 * s, 6 * s, element, 0xFFFFD54F);
            }
            // Sepatu terpasang
            if (gear.length > 4 && GameData.item(gear[4]) != null) {
                int sc = CatalogArt.primary(GameData.item(gear[4]));
                float step = pose == 1 ? 16f * s : 0f;
                oval(c, x - 24 * s, yy + 73 * s, 17 * s, 7 * s, sc);
                oval(c, x + (29 * s + step) * facing, yy + 73 * s, 17 * s, 7 * s, sc);
                // Sol + tali silang sepatu
                line(c, x - 40 * s, yy + 78 * s, x - 8 * s, yy + 78 * s, 0xFF4E342E, 4 * s);
                line(c, x + (13 * s + step) * facing, yy + 78 * s,
                        x + (45 * s + step) * facing, yy + 78 * s, 0xFF4E342E, 4 * s);
                line(c, x - 32 * s, yy + 68 * s, x - 16 * s, yy + 74 * s, 0xFFFFF3D6, 3 * s);
                line(c, x + (21 * s + step) * facing, yy + 68 * s,
                        x + (37 * s + step) * facing, yy + 74 * s, 0xFFFFF3D6, 3 * s);
            }
            // Senjata terpasang di tangan depan (bentuk sesuai katalog)
            if (gear.length > 0 && CatalogArt.isWeapon(gear[0])) {
                float hx = x + (pose == 1 ? 66 : 54) * s * facing + lean;
                float hy = yy + (pose == 1 ? -26 : 13) * s;
                c.save();
                c.translate(hx + 22 * s * facing, hy - 8 * s);
                if (facing < 0) c.scale(-1, 1);
                c.rotate(pose == 1 ? -18 : 12);
                GameData.Item w = GameData.item(gear[0]);
                drawWeaponArt(c, 0, 0, s * 0.58f, CatalogArt.variantOf(w),
                        CatalogArt.primary(w), CatalogArt.secondary(w));
                c.restore();
            }
            drawAccessory(c, x, y, s, accessory, false);
        }

        void drawProfileChibi(Canvas c, float x, float y, float s, Profile p,
                              int facing, int pose, long t) {
            drawChibiGear(c, x, y, s, p.gender, p.hairColor, p.outfitColor,
                    p.headbandColor, facing, false, t, p.element, pose,
                    p.equipped, p.styleEquipped[3]);
        }

        /**
         * Gambar musuh misi: 40 bentuk berbeda (daerah x urutan lawan),
         * bos bermahkota dan lebih besar. Semua orisinal prosedural.
         */
        void drawEnemy(Canvas c, float x, float y, float s, int missionId,
                       int element, boolean boss, boolean hurt, long t) {
            if (missionId < 0) return;
            int area = missionId / 5, foe = missionId % 5;
            if (foe != 1 && foe != 3
                    && assetExists(AssetCatalog.enemy(area, foe == 4 || boss))) {
                float bobE = (float) Math.sin(t / 240.0 + x) * 4f * s;
                float size = (foe == 4 || boss ? 330f : 292f) * s;
                c.save();
                if (hurt) c.translate(-8f * s, 0);
                drawBmp(c, AssetCatalog.enemy(area, foe == 4 || boss),
                        x - size / 2f, y + bobE + 94f * s - size, size, size);
                c.restore();
                if (boss && foe != 4)
                    textCenter(c, "★", x, y - 118 * s, 36 * s, 0xFFFFD54F, true);
                return;
            }
            float bob = (float) Math.sin(t / 240.0 + x) * 4f * s;
            y += bob;
            int acc = Art.accent(element), dark = Art.dark(element), light = Art.light(element);
            int[] areaCols = {0xFF8D6E63, 0xFF558B2F, 0xFF29B6F6, 0xFF78909C,
                    0xFFEF6C00, 0xFF90A4AE, 0xFF4FC3F7, 0xFF6A1B9A};
            int body = areaCols[area % areaCols.length];
            oval(c, x, y + 78 * s, 58 * s, 12 * s, 0x44000000);
            // Jenis tubuh dari urutan lawan: boneka/hewan kecil, manusia,
            // hewan berkaki empat, penjaga besar, bos raksasa.
            if (foe == 1 || foe == 3) {
                // Ninja musuh manusia dengan warna daerah + senjata misi
                int[] gear = foeGearCache[missionId];
                if (gear == null) {
                    gear = new int[6];
                    java.util.Arrays.fill(gear, -1);
                    int[] foeWeapons = {10, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 11, 12, 13, 45};
                    gear[0] = foeWeapons[missionId % foeWeapons.length];
                    gear[1] = 46 + (missionId % 8);
                    gear[2] = 18 + (missionId % 4);
                    foeGearCache[missionId] = gear;
                }
                drawChibiGear(c, x, y, s, missionId % 2, dark, body, 0xFF212121,
                        -1, hurt, t, element, hurt ? 2 : 0, gear);
            } else if (foe == 0 || foe == 2) {
                // Makhluk daerah: badan oval, telinga/tanduk/sirip per daerah
                oval(c, x, y + 30 * s, 52 * s, 40 * s, body);
                oval(c, x - 8 * s, y + 42 * s, 34 * s, 26 * s, light);
                circle(c, x - 34 * s, y - 18 * s, 34 * s, body);
                oval(c, x - 44 * s, y - 4 * s, 20 * s, 14 * s, light);
                circle(c, x - 46 * s, y - 24 * s, 6 * s, 0xFF263238);
                circle(c, x - 22 * s, y - 26 * s, 5 * s, 0xFF263238);
                if (hurt) textCenter(c, "><", x - 34 * s, y - 14 * s, 30 * s, 0xFF263238, true);
                // Ciri daerah
                switch (area) {
                    case 0: // boneka latihan: jahitan + target
                        line(c, x - 60 * s, y - 34 * s, x - 10 * s, y + 8 * s, 0xFF5D4037, 4 * s);
                        circle(c, x + 8 * s, y + 26 * s, 17 * s, 0xFFFFFFFF);
                        circle(c, x + 8 * s, y + 26 * s, 11 * s, 0xFFC62828);
                        circle(c, x + 8 * s, y + 26 * s, 5 * s, 0xFFFFFFFF);
                        break;
                    case 1: // hutan: telinga runcing + daun
                        poly(c, body, x - 62 * s, y - 38 * s, x - 56 * s, y - 74 * s, x - 36 * s, y - 44 * s);
                        poly(c, body, x - 24 * s, y - 46 * s, x - 12 * s, y - 76 * s, x - 2 * s, y - 42 * s);
                        drawGlyph(c, x + 18 * s, y + 8 * s, 18 * s, 4, 0xFF2E7D32);
                        break;
                    case 2: // sungai: sirip + capit/gelombang
                        poly(c, acc, x - 30 * s, y - 46 * s, x - 6 * s, y - 78 * s, x + 8 * s, y - 40 * s);
                        circle(c, x - 66 * s, y + 22 * s, 17 * s, 0xFFFF7043);
                        circle(c, x + 52 * s, y + 30 * s, 14 * s, 0xFFFF7043);
                        break;
                    case 3: // gua: sayap kelelawar / kristal
                        poly(c, dark, x + 20 * s, y - 6 * s, x + 78 * s, y - 52 * s,
                                x + 58 * s, y + 4 * s, x + 76 * s, y + 30 * s, x + 26 * s, y + 30 * s);
                        poly(c, 0xFFB3E5FC, x - 8 * s, y - 44 * s, x + 4 * s, y - 76 * s, x + 16 * s, y - 42 * s);
                        break;
                    case 4: // pasar: lentera di kepala
                        drawLantern(c, x - 34 * s, y - 66 * s);
                        circle(c, x + 26 * s, y + 16 * s, 15 * s, 0xFFFFC107);
                        textCenter(c, "G", x + 26 * s, y + 22 * s, 20 * s, 0xFF8D6E00, true);
                        break;
                    case 5: // gunung: tanduk kambing/elang
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(8 * s); paint.setColor(0xFFECEFF1);
                        c.drawArc(new RectF(x - 66 * s, y - 72 * s, x - 22 * s, y - 28 * s),
                                90, 220, false, paint);
                        c.drawArc(new RectF(x - 30 * s, y - 74 * s, x + 14 * s, y - 30 * s),
                                230, 220, false, paint);
                        paint.setStyle(Paint.Style.FILL);
                        break;
                    case 6: // danau: sisik + kumis koi
                        for (int i = 0; i < 6; i++)
                            oval(c, x - 6 * s + (i % 3) * 24 * s, y + 8 * s + (i / 3) * 24 * s,
                                    13 * s, 9 * s, i % 2 == 0 ? 0xFFFF8A65 : 0xFFFFFFFF);
                        line(c, x - 60 * s, y - 2 * s, x - 86 * s, y - 14 * s, 0xFFFFFFFF, 4 * s);
                        line(c, x - 60 * s, y + 8 * s, x - 84 * s, y + 16 * s, 0xFFFFFFFF, 4 * s);
                        break;
                    default: // gerbang: topeng penjaga
                        oval(c, x - 34 * s, y - 20 * s, 27 * s, 31 * s, 0xFFFFF3D6);
                        circle(c, x - 44 * s, y - 26 * s, 5 * s, 0xFFC62828);
                        circle(c, x - 24 * s, y - 26 * s, 5 * s, 0xFFC62828);
                        line(c, x - 46 * s, y - 6 * s, x - 22 * s, y - 6 * s, 0xFF6D3B12, 5 * s);
                }
                // Gigi kecil, cakar, sisik perut, kilau mata
                for (int i = 0; i < 3; i++)
                    poly(c, 0xFFFFFFFF, x - 56 * s + i * 13 * s, y + 4 * s,
                            x - 50 * s + i * 13 * s, y + 16 * s,
                            x - 44 * s + i * 13 * s, y + 4 * s);
                for (int i = 0; i < 4; i++)
                    oval(c, x - 24 * s + (i % 2) * 30 * s, y + 30 * s + (i / 2) * 20 * s,
                            15 * s, 9 * s, (light & 0x00FFFFFF) | 0x66000000);
                circle(c, x - 48 * s, y - 26 * s, 2.2f * s, 0xFFFFFFFF);
                circle(c, x - 24 * s, y - 28 * s, 2 * s, 0xFFFFFFFF);
                oval(c, x - 58 * s, y - 8 * s, 8 * s, 5 * s, 0x55FF8A80);
                // Kaki/ekor
                oval(c, x - 30 * s, y + 70 * s, 17 * s, 9 * s, dark);
                oval(c, x + 28 * s, y + 70 * s, 17 * s, 9 * s, dark);
                for (int i = 0; i < 3; i++) {
                    poly(c, 0xFFFFECB3, x - 42 * s + i * 12 * s, y + 74 * s,
                            x - 36 * s + i * 12 * s, y + 84 * s, x - 30 * s + i * 12 * s, y + 74 * s);
                    poly(c, 0xFFFFECB3, x + 16 * s + i * 12 * s, y + 74 * s,
                            x + 22 * s + i * 12 * s, y + 84 * s, x + 28 * s + i * 12 * s, y + 74 * s);
                }
                line(c, x + 48 * s, y + 34 * s, x + 76 * s, y + 2 * s + (float) Math.sin(t / 180.0) * 8 * s,
                        body, 13 * s);
                drawGlyph(c, x + 12 * s, y + 34 * s, 16 * s, element, acc);
            } else {
                // Bos daerah: raksasa bermahkota + aura elemen
                circle(c, x, y + 4 * s, 92 * s, (acc & 0x00FFFFFF) | 0x2E000000);
                strokeCircle(c, x, y + 4 * s, 92 * s, acc, 5 * s);
                oval(c, x, y + 34 * s, 56 * s, 52 * s, body);
                oval(c, x, y + 44 * s, 38 * s, 36 * s, light);
                circle(c, x, y - 38 * s, 42 * s, body);
                oval(c, x, y - 22 * s, 28 * s, 18 * s, light);
                if (hurt) {
                    textCenter(c, "><", x, y - 34 * s, 38 * s, 0xFF263238, true);
                } else {
                    oval(c, x - 16 * s, y - 46 * s, 8 * s, 11 * s, 0xFF263238);
                    oval(c, x + 16 * s, y - 46 * s, 8 * s, 11 * s, 0xFF263238);
                    line(c, x - 26 * s, y - 62 * s, x - 8 * s, y - 56 * s, 0xFF263238, 6 * s);
                    line(c, x + 26 * s, y - 62 * s, x + 8 * s, y - 56 * s, 0xFF263238, 6 * s);
                }
                // Mahkota emas + permata elemen
                poly(c, 0xFFFFD54F, x - 38 * s, y - 70 * s, x - 38 * s, y - 98 * s,
                        x - 18 * s, y - 80 * s, x, y - 104 * s, x + 18 * s, y - 80 * s,
                        x + 38 * s, y - 98 * s, x + 38 * s, y - 70 * s);
                drawGlyph(c, x, y - 82 * s, 13 * s, element, dark);
                // Lengan besar + senjata bos
                line(c, x - 48 * s, y + 6 * s, x - 84 * s, y + 44 * s, dark, 26 * s);
                line(c, x + 48 * s, y + 6 * s, x + 80 * s, y - 30 * s, dark, 26 * s);
                circle(c, x - 86 * s, y + 48 * s, 17 * s, body);
                int bossWeapon = new int[]{13, 43, 45, 42, 40, 38, 44, 45}[area % 8];
                GameData.Item bw = GameData.item(bossWeapon);
                c.save(); c.translate(x + 86 * s, y - 44 * s); c.scale(-1, 1);
                drawWeaponArt(c, 0, 0, s * 0.8f, CatalogArt.variantOf(bw),
                        CatalogArt.primary(bw), CatalogArt.secondary(bw));
                c.restore();
                // Pelat zirah dada + jubah belakang + sabuk permata
                poly(c, dark, x - 52 * s, y - 10 * s, x - 78 * s, y + 78 * s,
                        x - 30 * s, y + 84 * s, x - 26 * s, y + 10 * s);
                poly(c, dark, x + 52 * s, y - 10 * s, x + 78 * s, y + 78 * s,
                        x + 30 * s, y + 84 * s, x + 26 * s, y + 10 * s);
                for (int i = 0; i < 3; i++)
                    oval(c, x, y + 14 * s + i * 20 * s, 34 * s - i * 5 * s, 12 * s,
                            (dark & 0x00FFFFFF) | 0x55000000);
                line(c, x - 40 * s, y + 66 * s, x + 40 * s, y + 66 * s, 0xFF4E342E, 10 * s);
                drawGlyph(c, x, y + 66 * s, 11 * s, element, 0xFFFFD54F);
                drawGlyph(c, x, y + 38 * s, 24 * s, element, acc);
                oval(c, x - 34 * s, y + 82 * s, 22 * s, 10 * s, dark);
                oval(c, x + 34 * s, y + 82 * s, 22 * s, 10 * s, dark);
            }
            if (boss && foe != 4) {
                textCenter(c, "★", x, y - 104 * s, 36 * s, 0xFFFFD54F, true);
            }
        }

        void drawSlots(Canvas c) {
            drawStaticLayer(c, "slots6", lc -> {
                drawSkyFestival(lc, false);
                parchment(lc, 380, 176, 820, 528);
            });
            textCenter(c, "NINJA DESA", 643, 95, 64, 0xAA000000, true);
            textCenter(c, "NINJA DESA", 640, 92, 64, 0xFFFFD54F, true);
            for (int i = 0; i < 5; i++) drawElementIcon(c, 520 + i * 60, 158, 20, i);
            textCenter(c, "Jalan Elemen — Full Offline", 640, 132, 30, 0xFFFFF8E1, true);
            Profile shown = slots[selSlot];
            if (shown != null) {
                drawProfileChibi(c, 190, 452, 1.4f, shown, 1, 0, System.currentTimeMillis());
                if (shown.petId >= 0) drawPetStage(c, 300, 566, 0.9f, shown.petId, V29.petStage(shown.petLevel), System.currentTimeMillis());
            } else {
                drawChibi(c, 190, 452, 1.4f, 0, 0xFF263238, 0xFF9E9E9E, 0xFF616161, 1, false,
                        System.currentTimeMillis());
            }
            drawPremiumBadge(c, 96, 606, premiumGold);
            text(c, "Pilih Karakter", 420, 216, 34, 0xFF4E2A12, true);
            textFit(c, premiumGold ? "6 slot Profil Emas Desa terbuka"
                            : "3 slot Perak • slot 4-6 Profil Emas Desa",
                    700, 214, 440, 20, premiumGold ? 0xFF8D6E00 : 0xFF607D8B, true);
            for (int i = 0; i < slots.length; i++) {
                float y = 228 + i * 68;
                boolean sel = i == selSlot;
                boolean locked = !Premium.slotUnlocked(i, premiumGold);
                roundRect(c, 420, y, 740, 60,
                        locked ? 0xFFE8DCC4 : sel ? 0xFFFFE082 : 0xFFFFFBEB);
                strokeRound(c, 420, y, 740, 60,
                        sel ? 0xFFC62828 : locked ? 0xFF90A4AE : 0xFFBCAAA4,
                        sel ? 5 : 3);
                addBtn(420, y, 740, 60, locked && slots[i] == null
                        ? "premiumLocked" : "slot:" + i);
                if (slotCorrupt[i]) {
                    textFit(c, "Slot " + (i + 1) + ": save rusak", 450, y + 38,
                            680, 27, 0xFFB71C1C, true);
                } else if (slots[i] == null) {
                    textFit(c, locked
                                    ? "Slot " + (i + 1) + ": Terkunci — perlu Profil Emas Desa"
                                    : "Slot " + (i + 1) + ": Buat Karakter",
                            450, y + 39, 680, 27,
                            locked ? 0xFF78909C : 0xFF5D4037, true);
                } else {
                    Profile p = slots[i];
                    drawElementIcon(c, 468, y + 30, 22, p.element);
                    textFit(c, p.name + "  Lv." + p.level + " • " + p.rankName()
                                    + (locked ? "  (terkunci Emas)" : ""),
                            506, y + 27, 630, 27, 0xFF3E2723, true);
                    textFit(c, (p.gender == 1 ? "Perempuan" : "Laki-laki")
                                    + " • Elemen " + GameData.ELEMENTS[p.element]
                                    + " • Misi selesai " + p.missionsCompletedCount() + "/40",
                            506, y + 51, 630, 20, 0xFF6D4C41, false);
                }
            }
            boolean selLocked = !Premium.slotUnlocked(selSlot, premiumGold);
            button(c, 880, 640, 280, 52,
                    selLocked ? "PERLU EMAS" : shown != null ? "▶ MAIN" : "BUAT KARAKTER",
                    selLocked ? "premiumLocked" : shown != null ? "play" : "create",
                    selLocked ? 0xFFEF6C00 : 0xFF2E7D32);
            if (shown != null || slotCorrupt[selSlot])
                button(c, 560, 640, 280, 52, "Hapus Slot", "deleteSlot", 0xFF8E2424);
            text(c, "Tanpa internet • Tanpa login • PvP WiFi lokal", 60, 692, 22, 0xFFFFF8E1, true);
        }

        void drawCreate(Canvas c) {
            drawStaticLayer(c, "create", lc -> {
                drawSkyFestival(lc, false);
                parchment(lc, 60, 50, 1160, 620);
            });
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
                addBtn(bx, 562, 128, 64, "element:" + i);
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
                addBtn(cx - 36, y - 36, 72, 72, prefix + Integer.toHexString(colors[i]));
            }
        }

        static final String[][] BUILDINGS = {
            {"tim", "Misi"}, {"akademi", "Akademi"}, {"toko", "Toko"}, {"arena", "Arena"},
            {"hewan", "Hewan"}, {"latihan", "Latihan"}, {"markas", "Markas"}, {"perjalanan", "Perjalanan"},
            {"pandai", "Pandai Besi"}, {"berburu", "Rumah Berburu"},
        };
        static final float[][] BUILDING_POS = {
            {215, 315}, {430, 262}, {650, 295}, {870, 262}, {1085, 315},
            {215, 512}, {430, 470}, {650, 512}, {870, 470}, {1085, 512},
        };

        /** Ikon gerigi Pengaturan digambar sendiri (tanpa teks). */
        void drawGearIcon(Canvas c, float cx, float cy, float r) {
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float x1 = cx + (float) Math.cos(a) * r * 0.72f;
                float y1 = cy + (float) Math.sin(a) * r * 0.72f;
                float x2 = cx + (float) Math.cos(a) * r;
                float y2 = cy + (float) Math.sin(a) * r;
                line(c, x1, y1, x2, y2, 0xFFFFD54F, r * 0.42f);
            }
            circle(c, cx, cy, r * 0.78f, 0xFFFFD54F);
            circle(c, cx, cy, r * 0.38f, 0xFF4E2A12);
            circle(c, cx - r * 0.22f, cy - r * 0.22f, r * 0.16f, 0xFFFFF3D6);
        }

        void drawVillageStatic(Canvas c) {
            boolean rasterBg = assetExists(AssetCatalog.background("village"));
            drawSkyFestival(c, false);
            if (!rasterBg) {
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
            for (int i = 0; i < 18; i++) {
                float gx = 180 + (i * 67) % 920, gy = 470 + (i * 43) % 220;
                line(c, gx, gy, gx + 16, gy + 7, 0xFF9C7B4A, 3);
                line(c, gx + 30, gy + 18, gx + 44, gy + 12, 0xFF9C7B4A, 3);
            }
            // Pohon, semak, pagar, lentera batu di antara bangunan
            drawTree(c, 118, 420, 0.85f, 0xFF2E6B34);
            drawTree(c, 1168, 420, 0.85f, 0xFF7A4A8C);
            drawTree(c, 330, 372, 0.62f, 0xFFF48FB1);
            drawTree(c, 950, 372, 0.62f, 0xFFF8BBD0);
            drawTree(c, 96, 618, 0.7f, 0xFFF48FB1);
            drawTree(c, 1186, 618, 0.7f, 0xFFF48FB1);
            // Bendera festival + kios kecil di tepi jalan
            for (int i = 0; i < 7; i++) {
                float fx = 300 + i * 113;
                float fy = 402 - (float) Math.sin(i / 6f * Math.PI) * 26;
                poly(c, GameData.ELEMENT_COLORS[i % 5], fx, fy, fx + 34, fy, fx + 17, fy + 30);
            }
            line(c, 286, 396, 994, 396, 0xFF6D4C41, 3);
            drawStall(c, 392, 612, 0xFFC62828);
            drawStall(c, 888, 612, 0xFF1565C0);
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
            }
            for (int i = 0; i < BUILDINGS.length; i++)
                drawBuilding(c, BUILDING_POS[i][0], BUILDING_POS[i][1], BUILDINGS[i][1], i);
        }

        void drawVillage(Canvas c) {
            // Latar + 10 bangunan + papan nama: lapisan statis sekali
            // gambar (v2.5.1); tombol bangunan didaftarkan tiap frame.
            drawStaticLayer(c, "village", lc -> drawVillageStatic(lc));
            for (int i = 0; i < BUILDINGS.length; i++)
                addBtn(BUILDING_POS[i][0] - 95, BUILDING_POS[i][1] - 130, 190, 190,
                        "building:" + BUILDINGS[i][0]);
            // Karakter pemain di desa
            drawProfileChibi(c, 640, 618, 0.8f, profile, 1, 0, System.currentTimeMillis());
            if (profile.petId >= 0)
                drawPetStage(c, 730, 652, 0.7f, profile.petId,
                        V29.petStage(profile.petLevel),
                        System.currentTimeMillis());

            drawTopBar(c);
            // Pil Acara Terbatas PENDEK di pojok kiri atas, di bawah
            // panel profil (v2.4.1) — tidak lagi menutupi bar HP/CP.
            Event.Status ev = eventStatus();
            roundRect(c, VillageLayout.EVENT_PILL_X, VillageLayout.EVENT_PILL_Y,
                    VillageLayout.EVENT_PILL_W, VillageLayout.EVENT_PILL_H,
                    ev.open ? 0xE64A148C : 0xE64E342E);
            strokeRound(c, VillageLayout.EVENT_PILL_X, VillageLayout.EVENT_PILL_Y,
                    VillageLayout.EVENT_PILL_W, VillageLayout.EVENT_PILL_H, 0xFFFFD54F, 3);
            textFitCenter(c, Event.pillText(ev),
                    VillageLayout.EVENT_PILL_X + VillageLayout.EVENT_PILL_W / 2,
                    VillageLayout.EVENT_PILL_Y + 29,
                    VillageLayout.EVENT_PILL_W - 24, 23,
                    ev.open ? 0xFFFFF8E1 : 0xFFFFCC80, true);
            addBtn(VillageLayout.EVENT_PILL_X, VillageLayout.EVENT_PILL_Y,
                    VillageLayout.EVENT_PILL_W, VillageLayout.EVENT_PILL_H, "building:event");
            // Atur Jurus melayang sisi layar DIHAPUS v2.5.0 (permintaan
            // pengguna): cukup tombol Jurus di bar bawah + pintas pra-bertarung.
            // PvP sisi kanan tetap (tombol Sembuh di atasnya dihapus v2.4.1:
            // HP/CP kini pulih otomatis setelah pertempuran).
            circle(c, VillageLayout.PVP_CX, VillageLayout.PVP_CY, VillageLayout.PVP_R, 0xE66A1B9A);
            strokeCircle(c, VillageLayout.PVP_CX, VillageLayout.PVP_CY, VillageLayout.PVP_R,
                    0xFFFFD54F, 3);
            textFitCenter(c, "PvP", VillageLayout.PVP_CX, VillageLayout.PVP_CY + 9, 72, 26,
                    0xFFFFFFFF, true);
            addBtn(VillageLayout.PVP_CX - 50, VillageLayout.PVP_CY - 50, 100, 100,
                    "pvpOpen");
            // Menu melingkar bawah tengah
            circle(c, 640, 676, 46, 0xFFC62828);
            strokeRound(c, 594, 630, 92, 92, 0xFFFFD54F, 4);
            textFitCenter(c, "MISI", 640, 686, 80, 26, 0xFFFFFFFF, true);
            addBtn(590, 626, 100, 94, "building:tim");
            // Menu ikon bawah: jalan pintas ke katalog (Tas cukup di sini,
            // tombol Tas sisi kiri dihapus v2.4.1).
            String[][] bottom = {{"akademi", "Jurus"}, {"toko", "Toko"}, {"tas", "Tas"},
                    {"hewan", "Hewan"}, {"markas", "Profil"}, {"klan", "Klan"}};
            for (int i = 0; i < bottom.length; i++) {
                float bx = i < 3 ? VillageLayout.BOTTOM_LEFT_X + i * VillageLayout.BOTTOM_STEP
                        : VillageLayout.BOTTOM_RIGHT_X + (i - 3) * VillageLayout.BOTTOM_STEP;
                roundRect(c, bx, VillageLayout.BOTTOM_Y, VillageLayout.BOTTOM_W,
                        VillageLayout.BOTTOM_H, 0xE64E2A12);
                strokeRound(c, bx, VillageLayout.BOTTOM_Y, VillageLayout.BOTTOM_W,
                        VillageLayout.BOTTOM_H, 0xFFFFD54F, 2);
                if (bottom[i][0].equals("akademi"))
                    drawSkillIcon(c, bx + 24, 664, 16, GameData.skill(profile.element * 4));
                else if (bottom[i][0].equals("toko") || bottom[i][0].equals("tas"))
                    drawItemArt(c, bx + 24, 664, 0.3f, profile.equipped[0] >= 0 ? profile.equipped[0] : 10);
                else if (bottom[i][0].equals("hewan") && profile.petId >= 0)
                    drawPetStage(c, bx + 24, 670, 0.34f, profile.petId, V29.petStage(profile.petLevel), System.currentTimeMillis());
                else drawElementIcon(c, bx + 24, 664, 16, profile.element);
                textFit(c, bottom[i][1], bx + 46, 674, VillageLayout.BOTTOM_W - 54, 22,
                        0xFFFFD54F, true);
                addBtn(bx, VillageLayout.BOTTOM_Y, VillageLayout.BOTTOM_W,
                        VillageLayout.BOTTOM_H, bottom[i][0].equals("akademi")
                                ? VillageLayout.BOTTOM_JURUS_ACTION
                                : "building:" + bottom[i][0]);
            }
            // Pengaturan: ikon gerigi tanpa teks, pojok kanan bawah saja.
            circle(c, VillageLayout.GEAR_CX, VillageLayout.GEAR_CY, VillageLayout.GEAR_R,
                    0xE64E2A12);
            strokeCircle(c, VillageLayout.GEAR_CX, VillageLayout.GEAR_CY, VillageLayout.GEAR_R,
                    0xFFFFD54F, 3);
            drawGearIcon(c, VillageLayout.GEAR_CX, VillageLayout.GEAR_CY, 21);
            addBtn(VillageLayout.GEAR_CX - 38, VillageLayout.GEAR_CY - 38, 76, 76,
                    "building:pengaturan");
            // Bar XP paling bawah
            paint.setColor(0xFF3E2723);
            c.drawRect(0, DH - 16, DW, DH, paint);
            float frac = profile.level >= Profile.MAX_LEVEL ? 1f :
                    Math.min(1f, (float) profile.xp / Math.max(1, profile.xpForNext()));
            paint.setColor(0xFFFF9800);
            c.drawRect(0, DH - 16, DW * frac, DH, paint);
            int nextExam = Exam.nextExamIndex(profile);
            if (nextExam >= 0 && profile.level >= Exam.EXAMS[nextExam].recommendedLevel) {
                roundRect(c, 300, 100, 680, 52, 0xE64A148C);
                strokeRound(c, 300, 100, 680, 52, 0xFFFFD54F, 3);
                textFitCenter(c, "🏅 Lv." + profile.level + " • " + profile.rankName()
                                + " — " + profile.nextRankMessage() + " — ketuk MISI",
                        640, 134, 644, 24, 0xFFFFFFFF, true);
                addBtn(300, 100, 680, 52, "building:tim");
            }
        }

        void drawStall(Canvas c, float x, float y, int roof) {
            oval(c, x, y + 44, 62, 10, 0x33000000);
            roundRect(c, x - 52, y, 104, 42, 0xFFA06A35);
            roundRect(c, x - 52, y, 104, 10, 0xFF8D5A2B);
            for (int i = 0; i < 4; i++) circle(c, x - 36 + i * 24, y - 8, 10,
                    new int[]{0xFFE53935, 0xFFFF9800, 0xFF7CB342, 0xFFFFD54F}[i]);
            poly(c, roof, x - 66, y - 22, x + 66, y - 22, x + 46, y - 50, x - 46, y - 50);
            for (int i = 0; i < 4; i++)
                poly(c, 0xFFFFF3D6, x - 48 + i * 30, y - 23, x - 34 + i * 30, y - 23,
                        x - 40 + i * 30, y - 48, x - 52 + i * 30, y - 48);
            oval(c, x - 58, y - 4, 11, 14, 0xFFFF7043);
            oval(c, x - 58, y - 4, 6, 9, 0xFFFFD54F);
            oval(c, x + 58, y - 4, 11, 14, 0xFFFFD54F);
            oval(c, x + 58, y - 4, 6, 9, 0xFFFFF3C4);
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
            if (assetExists(AssetCatalog.building(idx))) {
                float size = 248f;
                drawBmp(c, AssetCatalog.building(idx), x - size / 2f, y + 116 - size, size, size);
                float w = Math.min(214, Math.max(132, textWidth(label, 27) + 62));
                roundRect(c, x - w / 2 + 3, y - 101, w, 46, 0x55000000);
                if (!drawBmp(c, "ui_wood.webp", x - w / 2, y - 106, w, 46))
                    roundRect(c, x - w / 2, y - 106, w, 46, 0xFF5A3517);
                strokeRound(c, x - w / 2, y - 106, w, 46, 0xFFFFD54F, 3);
                drawBuildingGlyph(c, x - w / 2 + 27, y - 83, 17, idx);
                textFitCenter(c, label, x + 17, y - 73, w - 66, 27, 0x55000000, true);
                textFitCenter(c, label, x + 16, y - 74, w - 66, 27, 0xFFFFF8E1, true);
                return;
            }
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
            // Tekstur papan dinding + retak fondasi batu
            for (int i = 1; i <= 3; i++) {
                line(c, x - 78 + i * 19, y + 8 + i * 8, x - 78 + i * 19, y + 52 + i * 8,
                        0x338D5A2B, 3);
                line(c, x + i * 19, y + 42 - i * 8, x + i * 19, y + 86 - i * 8,
                        0x3379502A, 3);
            }
            line(c, x - 44, y + 76, x - 30, y + 88, 0xFF5A5A52, 3);
            line(c, x + 26, y + 84, x + 42, y + 74, 0xFF5A5A52, 3);
            oval(c, x, y + 100, 30, 7, 0xFF9E9E94);
            // Jendela kisi menyala
            drawWindow(c, x - 52, y + 34);
            drawWindow(c, x + 40, y + 34);
            // Pintu + tirai noren warna trim + pegangan
            roundRect(c, x - 21, y + 42, 42, 52, 0xFF5D4037);
            roundRect(c, x - 21, y + 42, 42, 18, trim);
            line(c, x - 7, y + 42, x - 7, y + 60, Art.shade(trim, -0.3f), 3);
            line(c, x + 7, y + 42, x + 7, y + 60, Art.shade(trim, -0.3f), 3);
            circle(c, x + 13, y + 74, 4, 0xFFFFD54F);
            // Lampion gantung di sisi pintu + pot bunga + anak tangga
            drawLantern(c, x + 38, y + 52);
            poly(c, 0xFFB5533C, x - 52, y + 84, x - 34, y + 84, x - 38, y + 100, x - 48, y + 100);
            circle(c, x - 48, y + 78, 8, 0xFF43A047);
            circle(c, x - 38, y + 76, 8, 0xFF66BB6A);
            circle(c, x - 43, y + 72, 5, 0xFFF48FB1);
            roundRect(c, x - 28, y + 94, 56, 9, 0xFFA1887F);
            roundRect(c, x - 34, y + 103, 68, 9, 0xFF8D7B6B);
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
            // Garis genteng vertikal mengikuti lereng atap
            for (int i = -3; i <= 3; i++) {
                if (i == 0) continue;
                line(c, x + i * 13, y - 48 + Math.abs(i) * 4, x + i * 26, y + 16,
                        Art.shade(roof, -0.16f), 3);
            }
            line(c, x - 30, y - 42, x + 30, y - 42, Art.shade(roof, -0.35f), 10);
            for (int i = -2; i <= 2; i++)
                circle(c, x + i * 13, y - 42, 4.5f, Art.shade(roof, 0.22f));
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
            float w = Math.min(214, Math.max(132, textWidth(label, 27) + 62));
            roundRect(c, x - w / 2 + 3, y - 101, w, 46, 0x55000000);
            roundRect(c, x - w / 2, y - 106, w, 46, 0xFF5A3517);
            roundRect(c, x - w / 2 + 4, y - 102, w - 8, 17, 0xFF7A4A21);
            strokeRound(c, x - w / 2, y - 106, w, 46, 0xFFFFD54F, 3);
            drawBuildingGlyph(c, x - w / 2 + 27, y - 83, 17, idx);
            circle(c, x - w / 2 + 8, y - 98, 3.5f, 0xFFFFD54F);
            circle(c, x + w / 2 - 8, y - 98, 3.5f, 0xFFFFD54F);
            circle(c, x - w / 2 + 8, y - 68, 3.5f, 0xFFFFD54F);
            circle(c, x + w / 2 - 8, y - 68, 3.5f, 0xFFFFD54F);
            textFitCenter(c, label, x + 17, y - 73, w - 66, 27, 0x55000000, true);
            textFitCenter(c, label, x + 16, y - 74, w - 66, 27, 0xFFFFF8E1, true);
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
            textFit(c, profile.name + "  Lv." + profile.level + " " + profile.rankName(),
                    128, 48, 195, 28, 0xFFFFF8E1, true);
            // Lencana Perak/Emas di HUD desa (v2.7.0), ketuk untuk tabel.
            drawPremiumBadge(c, 330, 22, premiumGold);
            addBtn(330, 22, premiumGold ? 196 : 168, 40, "building:premium");
            drawBar(c, 128, 58, 380, 20, profile.hp, profile.maxHp(), 0xFFE53935, hud.hp(profile.hp, profile.maxHp()));
            drawBar(c, 128, 84, 380, 18, profile.cp, profile.maxCp(), 0xFF1E88E5, hud.cp(profile.cp, profile.maxCp()));
            // Pil ikon emas & token (v2.5.0): ikon + angka, tanpa tulisan
            // panjang; ketuk pil untuk keterangan.
            roundRect(c, VillageLayout.GOLD_PILL_X, VillageLayout.GOLD_PILL_Y,
                    VillageLayout.GOLD_PILL_W, VillageLayout.GOLD_PILL_H, 0xD92B1A0E);
            strokeRound(c, VillageLayout.GOLD_PILL_X, VillageLayout.GOLD_PILL_Y,
                    VillageLayout.GOLD_PILL_W, VillageLayout.GOLD_PILL_H, 0xFFFFC107, 3);
            circle(c, VillageLayout.GOLD_PILL_X + 34, 46, 19, 0xFFFFC107);
            circle(c, VillageLayout.GOLD_PILL_X + 34, 46, 13, 0xFFFFE082);
            textFitCenter(c, "G", VillageLayout.GOLD_PILL_X + 34, 54, 24, 20,
                    0xFF8D5A00, true);
            textFit(c, hud.gold(profile.gold), VillageLayout.GOLD_PILL_X + 62, 57,
                    VillageLayout.GOLD_PILL_W - 74, 30, 0xFFFFECB3, true);
            addBtn(VillageLayout.GOLD_PILL_X, VillageLayout.GOLD_PILL_Y,
                    VillageLayout.GOLD_PILL_W, VillageLayout.GOLD_PILL_H, "goldPill");
            roundRect(c, VillageLayout.TOKEN_PILL_X, VillageLayout.TOKEN_PILL_Y,
                    VillageLayout.TOKEN_PILL_W, VillageLayout.TOKEN_PILL_H, 0xD92B1A0E);
            strokeRound(c, VillageLayout.TOKEN_PILL_X, VillageLayout.TOKEN_PILL_Y,
                    VillageLayout.TOKEN_PILL_W, VillageLayout.TOKEN_PILL_H, 0xFFBA68C8, 3);
            poly(c, 0xFFBA68C8, VillageLayout.TOKEN_PILL_X + 34, 24,
                    VillageLayout.TOKEN_PILL_X + 54, 46, VillageLayout.TOKEN_PILL_X + 34, 68,
                    VillageLayout.TOKEN_PILL_X + 14, 46);
            poly(c, 0xFFE1BEE7, VillageLayout.TOKEN_PILL_X + 34, 32,
                    VillageLayout.TOKEN_PILL_X + 46, 46, VillageLayout.TOKEN_PILL_X + 34, 60,
                    VillageLayout.TOKEN_PILL_X + 22, 46);
            textFit(c, hud.token(profile.token), VillageLayout.TOKEN_PILL_X + 62, 57,
                    VillageLayout.TOKEN_PILL_W - 74, 30, 0xFFE1BEE7, true);
            addBtn(VillageLayout.TOKEN_PILL_X, VillageLayout.TOKEN_PILL_Y,
                    VillageLayout.TOKEN_PILL_W, VillageLayout.TOKEN_PILL_H, "tokenPill");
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
            textFitCenter(c, label, x + w / 2 + 1, y + h - 3, w - 14,
                    Math.min(19, h - 1), 0xAA000000, true);
            textFitCenter(c, label, x + w / 2, y + h - 4, w - 14,
                    Math.min(19, h - 1), 0xFFFFFFFF, true);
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
                case "misi": return "Papan Misi & Ujian Pangkat";
                case "tim": return "Tim Ninja Saya";
                case "mode": return pendingExam >= 0 ? "Pilih Mode Ujian" : "Pilih Mode Misi";
                case "akademi": return "Akademi Jurus";
                case "event": return "Acara Terbatas — " + Event.NAME;
                case "jurus": return "Detail Jurus";
                case "aturjurus": return "Atur Jurus Pertarungan";
                case "toko": return "Toko Desa";
                case "tas": return "Tas & Perlengkapan";
                case "arena": return "Arena & PvP WiFi/Bluetooth";
                case "hewan": return "Hewan, Evolusi & Villa";
                case "gaya": return "Toko Gaya";
                case "latihan": return "Tempat Latihan";
                case "markas": return "Markas & Profil";
                case "klan": return "Klan Desa (Offline)";
                case "perjalanan": return "Perjalanan Antar Daerah";
                case "pengaturan": return "Pengaturan";
                case "premium": return "Profil Perak vs Emas Desa";
                case "developer": return "Mode Developer (Cheat Tes)";
                case "pandai": return "Pandai Besi";
                case "berburu": return "Rumah Berburu Bos Harian";
                case "talenta": return "Talenta Garis Keturunan";
                case "gosok": return "Kartu Gosok Harian";
                case "prestasi": return "Prestasi & Tugas Harian";
                default: return "Desa";
            }
        }

        Row talentNodeRow(boolean secret, int node) {
            return talentNodeRowKind(secret ? 1 : 0, node);
        }

        Row talentNodeRowKind(int which, int node) {
            Saga.Path path = which == 0 ? Saga.TALENTS[profile.talentPath]
                    : Saga.SECRETS[which == 1 ? profile.secretPath
                            : profile.secret2Path];
            Saga.Node nd = path.nodes[node];
            int[] levels = which == 0 ? profile.talentLevels
                    : which == 1 ? profile.secretLevels
                            : profile.secret2Levels;
            int lv = levels[node];
            boolean prereq = Saga.nodePrereqOk(levels, node);
            int cost = Saga.nodeCost(lv);
            String right = lv >= 10 ? "Maks ✓"
                    : !prereq ? "Butuh simpul sebelumnya Lv.5"
                    : cost + " TP ▶";
            Row r = new Row((nd.active ? "⚔ " : "✦ ") + nd.name + "  Lv." + lv + "/10",
                    nd.desc + (nd.active
                            ? " Biaya " + nd.cp + " CP, tunggu " + nd.cd
                                    + " giliran. Tombol Talenta di pertarungan."
                            : " Selalu aktif."),
                    right,
                    prereq && lv < 10
                            ? "talentUp:" + which + ":" + node : "");
            r.dim = !prereq;
            return r;
        }

        List<Row> panelRows() {
            List<Row> rows = new ArrayList<>();
            switch (panel) {
                case "misi": {
                    int nextExam = Exam.nextExamIndex(profile);
                    rows.add(new Row("Lv." + profile.level + " • Pangkat: " + profile.rankName()
                                    + (nextExam >= 0
                                            ? " • Ujian berikutnya: "
                                                    + Exam.EXAMS[nextExam].rank
                                                    + " (rekomendasi Lv."
                                                    + Exam.EXAMS[nextExam].recommendedLevel + ")"
                                            : " • Pangkat tertinggi"),
                            "Level naik bebas sampai 100. Pangkat hanya naik dari ujian "
                                    + "berurutan yang benar-benar lulus. "
                                    + profile.nextRankMessage() + ".",
                            "", ""));
                    for (Exam.Def d : Exam.EXAMS) {
                        boolean open = Exam.examUnlocked(profile, d.index);
                        boolean easyDone = (profile.examEasyDone & (1 << d.index)) != 0;
                        boolean hardDone = (profile.examHardDone & (1 << d.index)) != 0;
                        boolean passed = profile.rankTier > d.index;
                        int bossLv = Exam.bossLevel(profile, d.index);
                        Row r = new Row("🏅 Ujian " + d.rank + " — " + d.bossName,
                                d.bossTitle + " • Rekomendasi Lv." + d.recommendedLevel
                                        + " • Boss Lv." + bossLv
                                        + (passed ? " • Sudah lulus"
                                                : open ? " • TERBUKA: lulus untuk naik pangkat ke "
                                                        + d.rank
                                                        : " • Terkunci urutan: lulus ujian sebelumnya dulu")
                                        + " • Easy " + (easyDone ? "✓" : "—")
                                        + " Hard " + (hardDone ? "✓" : "—"),
                                open ? "Pilih Mode ▶" : "Terkunci urutan",
                                open ? "exam:" + d.index : "");
                        r.iconElement = d.element;
                        r.dim = !open;
                        rows.add(r);
                    }
                    for (GameData.Mission m : GameData.MISSIONS) {
                        boolean unlocked = profile.missionUnlocked(m.id);
                        boolean easyDone = (profile.missionEasyDone & (1L << m.id)) != 0;
                        boolean hardDone = (profile.missionHardDone & (1L << m.id)) != 0;
                        int eff = Exam.effectiveMissionLevel(profile, m);
                        Row r = new Row((m.boss ? "★ Bos Daerah — " : "") + m.name + " — " + m.enemy,
                                m.area + " • Lv." + eff
                                        + (eff != m.level ? " (skala ulang)" : "")
                                        + " • Easy " + (easyDone ? "✓" : "—")
                                        + " Hard " + (hardDone ? "✓" : "—")
                                        + " • " + m.desc,
                                unlocked ? "Pilih Mode ▶" : "Terkunci",
                                unlocked ? "mission:" + m.id : "");
                        r.iconElement = m.enemyElement;
                        r.dim = !unlocked;
                        rows.add(r);
                    }
                    break;
                }
                case "akademi":
                    for (GameData.Skill s : GameData.SKILLS) {
                        if (s.event) continue; // jurus event hanya di Acara Terbatas/Akademi tab event
                        if (s.element >= 0 && s.element != profile.element) continue;
                        int lv = profile.skillLevel(s.id);
                        Row r = new Row(s.name + (lv > 0 ? "  Lv." + lv : ""),
                                (s.element >= 0 ? GameData.ELEMENTS[s.element] : "Umum") +
                                        " • CP " + s.cpCost + " • Tunggu " + s.cooldown +
                                        " • Syarat Lv." + s.unlockLevel,
                                s.exclusive ? (lv > 0 ? "Eksklusif ✓" : "Eksklusif ★")
                                        : lv >= 10 ? "Maks" : lv > 0 ? "Tingkatkan" : "Pelajari",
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
                        boolean equipped = !it.consumable() && it.slot >= 0
                        && (it.slot == 6 ? profile.backItem == it.id
                                : profile.equipped[it.slot] == it.id);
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
                            "Menang PvP: " + profile.pvpWins + " • Kalah: " + profile.pvpLosses, "", ""));
                    rows.add(new Row("Lawan Ninja AI", "Duel arena offline, hadiah emas + token.", "Bertarung ▶", "arenaAi"));
                    rows.add(new Row("PvP WiFi & Bluetooth",
                            "1v1, 2v2, 3v3 dengan rekan AI timmu. WiFi/hotspot sama atau Bluetooth berdekatan.",
                            "Buka ▶", "pvpOpen"));
                    rows.add(new Row("Atur Jurus Pertarungan",
                            "Pilih 8 jurus yang dibawa ke arena/PvP. Sekarang terpasang "
                                    + profile.loadoutCount() + "/8.",
                            "Atur ▶", "openLoadout"));
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra sebelum bertarung.", "Sembuh", "healFree"));
                    Saga.refreshLeague(profile, Team.todayKey());
                    rows.add(new Row("Liga Arena Mingguan: Divisi "
                                    + Saga.LEAGUE_DIVISIONS[Saga.leagueDivision(profile)]
                                    + " (" + profile.leaguePoints + " poin)",
                            "Menang arena AI menambah poin liga. Klaim hadiah mingguan "
                                    + "mulai 50 poin: token, emas, Poin Talenta.",
                            profile.leagueClaimedWeek == profile.leagueWeek
                                    ? "Sudah diklaim" : "Klaim ▶", "leagueClaim"));
                    rows.add(new Row("Aturan PvP",
                            "Maksimal 5 ramuan. Ganti Gear 1x, slot jurus 7-8, "
                                    + "Rahasia Kedua, dan mode tim terkunci vs versi lama.",
                            "", ""));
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
                case "latihan": {
                    int todayTp = Team.todayKey();
                    int doneTp = profile.tpTrainingDate == todayTp
                            ? profile.tpTrainingDone : 0;
                    rows.add(new Row("Latihan Poin Talenta (" + doneTp + "/"
                                    + Saga.TP_TRAINING_PER_DAY + " hari ini)",
                            "Kalahkan penjaga latihan: +" + Saga.TP_TRAINING_REWARD
                                    + " Poin Talenta. Poin Talenta kamu: "
                                    + profile.talentPoints + ".",
                            doneTp >= Saga.TP_TRAINING_PER_DAY ? "Habis hari ini"
                                    : "Mulai ▶", "tpTraining"));
                    rows.add(new Row("Talenta Garis Keturunan",
                            profile.talentPath >= 0
                                    ? Saga.TALENTS[profile.talentPath].name
                                            + " • total tingkat " + Saga.talentLevelSum(profile)
                                    : "Pilih jalur talenta di Lv.40 + pangkat Jounin.",
                            "Buka ▶", "building:talenta"));
                    rows.add(new Row("Latihan Bebas", "Uji jurus pada target latihan tanpa risiko.", "Mulai ▶", "training"));
                    rows.add(new Row("Pratinjau Jurus", "Buka Akademi, pilih jurus, tekan Lihat Efek.", "Akademi", "building:akademi"));
                    rows.add(new Row("Atur Jurus Pertarungan",
                            "Pilih 8 jurus yang dibawa bertarung. Sekarang terpasang "
                                    + profile.loadoutCount() + "/8.",
                            "Atur ▶", "openLoadout"));
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra.", "Sembuh", "healFree"));
                    break;
                }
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
                    rows.add(new Row("Atur Jurus Pertarungan",
                            "Pilih 6 jurus yang dibawa ke misi/ujian/arena/PvP. Terpasang "
                                    + profile.loadoutCount() + "/8.",
                            "Atur ▶", "openLoadout"));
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
                        int todayC = Team.todayKey();
                        Saga.refreshClan(profile, todayC);
                        rows.add(new Row("Musim Klan hari ke-"
                                        + Math.min(Saga.seasonDay(profile, todayC), Saga.SEASON_DAYS)
                                        + "/" + Saga.SEASON_DAYS
                                        + " • Reputasi " + profile.clanReputation
                                        + " • Stamina " + profile.clanStamina + "/"
                                        + Saga.clanStaminaCap(profile),
                                Saga.seasonEnded(profile, todayC)
                                        ? "Musim selesai! Klaim hadiah reputasi, fasilitas direset."
                                        : "Perang Klan 3v3 menaikkan reputasi. Hadiah akhir musim "
                                                + "berdasarkan reputasi; fasilitas direset musim baru.",
                                Saga.seasonEnded(profile, todayC) ? "Klaim Musim ▶" : "",
                                Saga.seasonEnded(profile, todayC) ? "clanSeasonClaim" : ""));
                        rows.add(new Row("Perang Klan 3v3 (manual)",
                                "Kamu + 2 rekan melawan 3 anggota klan lawan. "
                                        + "Stamina -" + Saga.CLAN_BATTLE_STAMINA
                                        + ", menang reputasi +25.",
                                profile.clanStamina >= Saga.CLAN_BATTLE_STAMINA
                                        ? "Perang ▶" : "Stamina kurang",
                                profile.clanStamina >= Saga.CLAN_BATTLE_STAMINA
                                        ? "clanBattle" : ""));
                        rows.add(new Row("Perang Klan Cepat",
                                "Hasil dihitung sistem dari kekuatan timmu. "
                                        + "Stamina -" + Saga.CLAN_BATTLE_STAMINA
                                        + ", menang reputasi +15.",
                                profile.clanStamina >= Saga.CLAN_BATTLE_STAMINA
                                        ? "Cepat ▶" : "Stamina kurang",
                                profile.clanStamina >= Saga.CLAN_BATTLE_STAMINA
                                        ? "clanQuick" : ""));
                        for (int i = 0; i < 4; i++) {
                            int flv = profile.clanFacilities[i];
                            Row fr = new Row("Fasilitas: " + Saga.FACILITIES[i]
                                            + " Lv." + flv + "/" + Saga.FACILITY_MAX,
                                    Saga.FACILITY_DESCS[i]
                                            + (flv >= Saga.FACILITY_MAX ? ""
                                                    : " Naik tingkat: "
                                                            + DevCheat.fmt(Saga.facilityCost(flv))
                                                            + " emas."),
                                    flv >= Saga.FACILITY_MAX ? "Maks" : "Tingkatkan ▶",
                                    flv >= Saga.FACILITY_MAX ? "" : "clanFacility:" + i);
                            rows.add(fr);
                        }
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
                    int costW = 200 + profile.forgeWeapon * 180 + profile.forgeWeapon * profile.forgeWeapon * 40;
                    int costA = 200 + profile.forgeArmor * 180 + profile.forgeArmor * profile.forgeArmor * 40;
                    rows.add(new Row("Tingkatkan Senjata +" + profile.forgeWeapon + "/" + DevCheat.FORGE_MAX,
                            "Serang permanen +" + (profile.forgeWeapon * 2) + ". Berikutnya " + costW + " emas (maks +" + DevCheat.FORGE_MAX + ").",
                            profile.forgeWeapon >= DevCheat.FORGE_MAX ? "Maks" : "Tingkatkan", "forge:weapon"));
                    rows.add(new Row("Tingkatkan Pelindung +" + profile.forgeArmor + "/" + DevCheat.FORGE_MAX,
                            "Pertahanan permanen +" + (profile.forgeArmor * 2) + ". Berikutnya " + costA + " emas (maks +" + DevCheat.FORGE_MAX + ").",
                            profile.forgeArmor >= DevCheat.FORGE_MAX ? "Maks" : "Tingkatkan", "forge:armor"));
                    StringBuilder mat = new StringBuilder("Material: ");
                    for (int i = 0; i < 5; i++)
                        mat.append(Saga.MATERIALS[i]).append(" x")
                           .append(profile.materials[i]).append(i < 4 ? " • " : "");
                    rows.add(new Row("Material Rumah Berburu", mat.toString(), "", ""));
                    for (int which = 0; which < 2; which++) {
                        int curElem = which == 0 ? profile.enchantWeaponElem
                                : profile.enchantArmorElem;
                        int curLv = which == 0 ? profile.enchantWeaponLv
                                : profile.enchantArmorLv;
                        rows.add(new Row("Enchant " + (which == 0 ? "Senjata" : "Pelindung")
                                        + (curElem >= 0
                                                ? ": " + GameData.ELEMENTS[curElem]
                                                        + " +" + curLv + "/" + Saga.ENCHANT_MAX
                                                : ": belum ada"),
                                which == 0
                                        ? "Peluang damage elemen tambahan + status saat menyerang."
                                        : "Mengurangi damage elemen itu 2% per tingkat.",
                                "", ""));
                        for (int el = 0; el < 5; el++) {
                            boolean same = curElem == el;
                            int gold = Saga.enchantGoldCost(same ? curLv : 0);
                            int mc = Saga.enchantMatCost(same ? curLv : 0);
                            Row r = new Row((same ? "Naikkan " : "Enchant ")
                                            + (which == 0 ? "Senjata" : "Pelindung")
                                            + " elemen " + GameData.ELEMENTS[el],
                                    "Biaya " + DevCheat.fmt(gold) + " emas + "
                                            + mc + " " + Saga.MATERIALS[el]
                                            + " (punya " + profile.materials[el] + ")"
                                            + (same ? "" : ". Ganti elemen mulai lagi dari +1."),
                                    same && curLv >= Saga.ENCHANT_MAX ? "Maks" : "Enchant ▶",
                                    "enchant:" + which + ":" + el);
                            r.iconElement = el;
                            rows.add(r);
                        }
                    }
                    rows.add(new Row("Sembuh Gratis", "Pulihkan HP & chakra.", "Sembuh", "healFree"));
                    break;
                }
                case "berburu": {
                    int todayH = Team.todayKey();
                    Saga.refreshHunt(profile, todayH);
                    rows.add(new Row("Lencana Berburu hari ini: "
                                    + (Saga.huntBadgeCap(profile) - profile.huntBadgesUsed)
                                    + "/" + Saga.huntBadgeCap(profile)
                                    + (profile.premiumGold ? " (Emas)" : " (Perak)"),
                            "3 boss dunia muncul tiap hari, level mengikuti levelmu. "
                                    + "Hadiah: material, token, Poin Talenta. Bawa tim 2 rekan!",
                            "", ""));
                    for (int bossId : Saga.huntToday(todayH)) {
                        Saga.Boss b = Saga.HUNT_BOSSES[bossId];
                        boolean done = (profile.huntDoneMask & (1 << bossId)) != 0;
                        boolean can = Saga.huntCanStart(profile, bossId, todayH);
                        Row r = new Row("★ " + b.name + " — Lv." + profile.level,
                                "Elemen " + GameData.ELEMENTS[b.element] + " • " + b.mechanic
                                        + " Jatuh: " + Saga.MATERIALS[b.element]
                                        + (done ? " • Sudah dikalahkan hari ini (hadiah dikurangi)"
                                                : " • Hadiah penuh hari ini"),
                                can ? "Berburu ▶" : "Lencana habis",
                                can ? "hunt:" + bossId : "");
                        r.iconElement = b.element;
                        r.dim = !can;
                        rows.add(r);
                    }
                    rows.add(new Row("Bos Daerah (misi lama)",
                            "Bos daerah dari papan misi, pilih Easy/Hard.", "", ""));
                    for (GameData.Mission m : GameData.MISSIONS) {
                        if (!m.boss) continue;
                        boolean unlocked = profile.missionUnlocked(m.id);
                        Row r = new Row("★ Berburu " + m.enemy,
                                m.area + " • Lv." + Exam.effectiveMissionLevel(profile, m)
                                        + " • Bos daerah; pilih Easy/Hard. Hard berpeluang jurus eksklusif.",
                                unlocked ? "Berburu ▶" : "Terkunci",
                                unlocked ? "mission:" + m.id : "");
                        r.iconElement = m.enemyElement;
                        r.dim = !unlocked;
                        rows.add(r);
                    }
                    break;
                }
                case "talenta": {
                    rows.add(new Row("Poin Talenta: " + profile.talentPoints,
                            "Didapat dari Latihan Poin Talenta (3x/hari), Rumah Berburu, "
                                    + "Kartu Gosok, Tugas Harian, dan Prestasi. "
                                    + "Simpul berikutnya terbuka bila simpul sebelumnya Lv.5.",
                            "Latihan ▶", "building:latihan"));
                    if (profile.talentPath < 0) {
                        rows.add(new Row(Saga.talentUnlocked(profile)
                                        ? "Pilih Talenta Utama (permanen, bisa direset token)"
                                        : "Talenta Utama terkunci: butuh Lv."
                                                + Saga.TALENT_UNLOCK_LEVEL + " + pangkat Jounin",
                                "Kamu Lv." + profile.level + " pangkat "
                                        + profile.rankName() + ".",
                                "", ""));
                        for (int i = 0; i < Saga.TALENTS.length; i++) {
                            Saga.Path path = Saga.TALENTS[i];
                            Row r = new Row(path.name, path.desc
                                            + " 6 simpul pasif/aktif sampai Lv.10.",
                                    Saga.talentUnlocked(profile) ? "Pilih ▶" : "Terkunci",
                                    Saga.talentUnlocked(profile) ? "talentChoose:" + i : "");
                            r.dim = !Saga.talentUnlocked(profile);
                            rows.add(r);
                        }
                    } else {
                        Saga.Path path = Saga.TALENTS[profile.talentPath];
                        rows.add(new Row("Talenta Utama: " + path.name, path.desc, "", ""));
                        for (int n = 0; n < path.nodes.length; n++)
                            rows.add(talentNodeRow(false, n));
                    }
                    if (profile.secretPath < 0) {
                        rows.add(new Row(profile.level >= Saga.SECRET_UNLOCK_LEVEL
                                        ? "Pilih Talenta Rahasia (gabungan elemen)"
                                        : "Talenta Rahasia terkunci: butuh Lv."
                                                + Saga.SECRET_UNLOCK_LEVEL,
                                "3 simpul pasif/aktif sampai Lv.10.", "", ""));
                        for (int i = 0; i < Saga.SECRETS.length; i++) {
                            Saga.Path path = Saga.SECRETS[i];
                            Row r = new Row(path.name, path.desc,
                                    profile.level >= Saga.SECRET_UNLOCK_LEVEL
                                            ? "Pilih ▶" : "Terkunci",
                                    profile.level >= Saga.SECRET_UNLOCK_LEVEL
                                            ? "secretChoose:" + i : "");
                            r.dim = profile.level < Saga.SECRET_UNLOCK_LEVEL;
                            rows.add(r);
                        }
                    } else {
                        Saga.Path path = Saga.SECRETS[profile.secretPath];
                        rows.add(new Row("Talenta Rahasia: " + path.name, path.desc, "", ""));
                        for (int n = 0; n < path.nodes.length; n++)
                            rows.add(talentNodeRow(true, n));
                    }
                    if (profile.secretPath >= 0 && profile.secret2Path < 0) {
                        boolean can2 = profile.level
                                >= Saga.SECRET2_UNLOCK_LEVEL;
                        rows.add(new Row(can2
                                        ? "Pilih Talenta Rahasia Kedua (jalur berbeda)"
                                        : "Talenta Rahasia Kedua terkunci: butuh Lv."
                                                + Saga.SECRET2_UNLOCK_LEVEL,
                                "Jalur rahasia tambahan 3 simpul sampai Lv.10. "
                                        + "Di PvP terkunci melawan versi lama.",
                                "", ""));
                        for (int i = 0; i < Saga.SECRETS.length; i++) {
                            if (i == profile.secretPath) continue;
                            Saga.Path path = Saga.SECRETS[i];
                            Row r = new Row(path.name + " (Kedua)", path.desc,
                                    can2 ? "Pilih ▶" : "Terkunci",
                                    can2 ? "secret2Choose:" + i : "");
                            r.dim = !can2;
                            rows.add(r);
                        }
                    } else if (profile.secret2Path >= 0) {
                        Saga.Path path = Saga.SECRETS[profile.secret2Path];
                        rows.add(new Row("Talenta Rahasia Kedua: " + path.name,
                                path.desc, "", ""));
                        for (int n = 0; n < path.nodes.length; n++)
                            rows.add(talentNodeRowKind(2, n));
                    }
                    if (profile.talentPath >= 0 || profile.secretPath >= 0
                            || profile.secret2Path >= 0)
                        rows.add(new Row("Reset Talenta ("
                                        + Saga.talentResetCost(profile) + " token)",
                                "Semua jalur (utama + 2 rahasia) dipilih ulang, 70% Poin Talenta kembali.",
                                "Reset ▶", "talentReset"));
                    rows.add(new Row("Mode Alam (Lv.80+)",
                            "Energi Alam penuh 100 -> tombol Mode Alam di pertarungan: "
                                    + "5 giliran damage +15%, Jurus Alam bebas Energi Alam. "
                                    + "Jurus Alam dipelajari di Akademi tab Lanjutan.",
                            "Akademi ▶", "building:akademi"));
                    break;
                }
                case "gosok": {
                    int todayG = Team.todayKey();
                    Saga.refreshScratch(profile, todayG);
                    rows.add(new Row("Kartu Gosok: " + profile.scratchCards
                                    + " kartu • Beruntun " + profile.scratchStreak + " hari",
                            "Login beruntun memberi kartu lebih banyak (maks 6/hari"
                                    + (profile.premiumGold ? " + 3 Emas" : "")
                                    + "). Lewat sehari, beruntun mulai lagi. "
                                    + "Pilih 1 dari 3 titik tiap kartu.",
                            "", ""));
                    for (int spot = 0; spot < 3; spot++) {
                        Row r = new Row("🎟 Titik Gosok " + (spot + 1),
                                profile.scratchCards > 0
                                        ? "Hadiah acak: emas, token, Poin Talenta, material, XP, atau hadiah besar."
                                        : "Kartu habis. Kembali besok atau beli kartu tambahan.",
                                profile.scratchCards > 0 ? "Gosok ▶" : "Habis",
                                profile.scratchCards > 0 ? "scratch:" + spot : "");
                        r.dim = profile.scratchCards <= 0;
                        rows.add(r);
                    }
                    rows.add(new Row("Beli kartu tambahan (5 token)",
                            "Maksimal menyimpan 12 kartu.", "Beli ▶", "scratchBuy"));
                    rows.add(new Row("Tugas Harian & Prestasi",
                            "Target harian dan prestasi bertingkat berhadiah token/Poin Talenta.",
                            "Buka ▶", "building:prestasi"));
                    break;
                }
                case "prestasi": {
                    int todayP = Team.todayKey();
                    Saga.refreshDailyTask(profile, todayP);
                    int prog = Saga.taskProgress(profile, todayP);
                    int target = Saga.TASK_TARGETS[profile.taskType];
                    rows.add(new Row("Tugas Harian: " + Saga.TASK_NAMES[profile.taskType]
                                    + " (" + Math.min(prog, target) + "/" + target + ")",
                            "Hadiah: " + (200 + profile.level * 15)
                                    + " emas, 3 token, 5 Poin Talenta. Berganti tiap hari.",
                            profile.taskClaimed ? "Sudah diklaim ✓"
                                    : prog >= target ? "Klaim ▶" : "Berjalan",
                            !profile.taskClaimed && prog >= target ? "taskClaim" : ""));
                    rows.add(new Row("Poin Prestasi: " + Saga.achPoints(profile),
                            "Prestasi bertingkat dari pertarungan, misi, arena, berburu, "
                                    + "gosok, pandai besi, dan jurus. Hadiah token/emas/Poin Talenta.",
                            "", ""));
                    for (int i = 0; i < Saga.ACH_NAMES.length; i++) {
                        int counter = Saga.achCounter(profile, i);
                        for (int tier = 0; tier < 4; tier++) {
                            boolean claimed = Saga.achClaimed(profile, i, tier);
                            boolean ready = !claimed
                                    && counter >= Saga.ACH_TIERS[i][tier];
                            if (claimed && tier < 3
                                    && Saga.achClaimed(profile, i, tier + 1)) continue;
                            Row r = new Row(Saga.ACH_NAMES[i] + " tingkat " + (tier + 1)
                                            + " (" + Math.min(counter, Saga.ACH_TIERS[i][tier])
                                            + "/" + Saga.ACH_TIERS[i][tier] + ")",
                                    "Hadiah " + (5 + tier * 10) + " token, "
                                            + (300 + tier * 700) + " emas, "
                                            + (5 + tier * 10) + " Poin Talenta.",
                                    claimed ? "Selesai ✓" : ready ? "Klaim ▶" : "Berjalan",
                                    ready ? "achClaim:" + i + ":" + tier : "");
                            r.dim = claimed;
                            rows.add(r);
                            if (!claimed) break; // tampilkan tingkat berikutnya saja
                        }
                    }
                    rows.add(new Row("Kartu Gosok Harian",
                            "Kartu tersisa " + profile.scratchCards
                                    + ", beruntun " + profile.scratchStreak + " hari.",
                            "Buka ▶", "building:gosok"));
                    break;
                }
                case "developer": {
                    profile.clampVitals();
                    String xpText = profile.level >= DevCheat.LEVEL_MAX
                            ? "XP maksimum"
                            : "XP " + DevCheat.fmt(profile.xp) + "/" + DevCheat.fmt(profile.xpForNext());
                    rows.add(new Row(profile.name + " — Lv." + profile.level
                                    + " • " + profile.rankName()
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
                    rows.add(new Row("Naik 1 Level", "Sekarang Lv." + profile.level + " " + profile.rankName() + " dari maks " + DevCheat.LEVEL_MAX + ". Pangkat tidak berubah.", "Cheat ▶", "cheat:" + DevCheat.LEVEL_UP));
                    rows.add(new Row("Level Maksimum (" + DevCheat.LEVEL_MAX + ")",
                            "Level bebas sampai 100 tanpa gerbang. Pangkat tetap " + profile.rankName() + " sampai ujian lulus. HP & CP pulih.",
                            "Cheat ▶", "cheat:" + DevCheat.LEVEL_MAX_CHEAT));
                    rows.add(new Row("Lulus Ujian Berikutnya",
                            profile.rankTier >= 4 ? "Sudah Kage."
                                    : "Lulus Ujian " + Profile.RANKS[profile.rankTier + 1]
                                            + " berurutan tanpa bertarung, tanpa syarat level, tanpa hadiah eksklusif.",
                            "Cheat ▶", "cheat:" + DevCheat.PASS_EXAM));
                    rows.add(new Row("Pangkat Kage Lv.100",
                            "Semua ujian dianggap lulus berurutan untuk tes, tanpa hadiah eksklusif.",
                            "Cheat ▶", "cheat:" + DevCheat.RANK_KAGE));
                    rows.add(new Row("Pulihkan HP & CP Penuh", "HP " + profile.hp + "/" + profile.maxHp() + " • CP " + profile.cp + "/" + profile.maxCp() + ".", "Cheat ▶", "cheat:" + DevCheat.RESTORE));
                    rows.add(new Row("Ramuan +10 Semua Jenis", "HP Kecil x" + profile.itemCount(0) + " • HP Besar x" + profile.itemCount(1) + " • Pil Chakra x" + profile.itemCount(2) + " • Bekal x" + profile.itemCount(3) + ".", "Cheat ▶", "cheat:" + DevCheat.POTIONS));
                    rows.add(new Row("Buka Semua Jurus Biasa/Eksklusif Level 5", "Jurus elemen " + GameData.ELEMENTS[profile.element] + " + umum + eksklusif ujian/misi. Jurus event TIDAK dibuka gratis.", "Cheat ▶", "cheat:" + DevCheat.ALL_SKILLS));
                    rows.add(new Row("Buka Event Sekarang",
                            profile.eventForceOpen
                                    ? "Acara Terbatas sedang DIPAKSA BUKA (tersimpan). Ketuk untuk mematikan paksa buka."
                                    : "Paksa Festival Segel Langit buka untuk tes beli jurus event. Tersimpan di save.",
                            "Cheat ▶", "cheat:" + DevCheat.EVENT_OPEN));
                    rows.add(new Row("Semua Hewan + Pendamping Lv." + DevCheat.PET_LEVEL_MAX,
                            profile.petId >= 0
                                    ? "Pendamping " + GameData.PETS[profile.petId].name + " Lv." + profile.petLevel + "."
                                    : "Belum ada pendamping; hewan pertama jadi pendamping.",
                            "Cheat ▶", "cheat:" + DevCheat.PETS_MAX));
                    rows.add(new Row("Kontribusi Klan +500",
                            profile.clanId >= 0
                                    ? "Kontribusi sekarang " + DevCheat.fmt(profile.clanContribution) + " poin."
                                    : "Belum bergabung klan; gabung dulu di Markas > Klan.",
                            "Cheat ▶", "cheat:" + DevCheat.CLAN_CONTRIB));
                    rows.add(new Row("Selesaikan Semua Misi (40)", "Selesai " + profile.missionsCompletedCount() + "/40 • Pangkat tetap " + profile.rankTitle() + " (ujian TIDAK dilewati).", "Cheat ▶", "cheat:" + DevCheat.ALL_MISSIONS));
                    rows.add(new Row("Pandai Besi Maksimum +" + DevCheat.FORGE_MAX, "Senjata +" + profile.forgeWeapon + " • Pelindung +" + profile.forgeArmor + ".", "Cheat ▶", "cheat:" + DevCheat.FORGE_MAX_CHEAT));
                    rows.add(new Row("Perlengkapan Terbaik + Dipakai", "Tingkat tertinggi tiap slot. Serang " + profile.attack() + " • Tahan " + profile.defense() + ".", "Cheat ▶", "cheat:" + DevCheat.BEST_GEAR));
                    rows.add(new Row("Poin Arena +1.000", "Sekarang " + DevCheat.fmt(profile.arenaPoints) + " poin (" + GameData.arenaRank(profile.arenaPoints) + ").", "Cheat ▶", "cheat:" + DevCheat.ARENA_1000));
                    rows.add(new Row("Profil Emas Desa (tes)",
                            premiumGold ? "Sedang AKTIF. Ketuk untuk mematikan (slot 4-6 terkunci lagi, karakter tidak dihapus)."
                                    : "Sedang Perak. Ketuk untuk mengaktifkan Emas tanpa token demi tes.",
                            "Cheat ▶", "cheat:" + DevCheat.PREMIUM_GOLD));
                    rows.add(new Row("+1.000 Poin Talenta",
                            "Sekarang " + DevCheat.fmt(profile.talentPoints) + " TP.",
                            "Cheat ▶", "cheat:" + DevCheat.TALENT_POINTS));
                    rows.add(new Row("Semua Material +30",
                            "Untuk tes enchant dan Jurus Terlarang.",
                            "Cheat ▶", "cheat:" + DevCheat.MATERIALS));
                    rows.add(new Row("Kartu Gosok +6",
                            "Sekarang " + profile.scratchCards + " kartu.",
                            "Cheat ▶", "cheat:" + DevCheat.SCRATCH_CARDS));
                    rows.add(new Row("Reset Batas Harian",
                            "Lencana berburu, latihan TP, tugas harian, stamina klan, rekrut rekan.",
                            "Cheat ▶", "cheat:" + DevCheat.DAILY_RESET));
                    rows.add(new Row("Reset Batas Rekrut Rekan",
                            V29.teamLimitText(profile, Team.todayKey()),
                            "Cheat ▶", "cheat:" + DevCheat.RECRUIT_RESET));
                    rows.add(new Row("Buka Semua Gaya Toko Gaya",
                            "24 gaya rambut/pakaian/ikat/aksesori untuk tes.",
                            "Cheat ▶", "cheat:" + DevCheat.STYLES_ALL));
                    break;
                }
                case "pengaturan": {
                    // v2.7.0 PERBAIKAN CRASH: dulu baris ketiga membaca
                    // perf[3] padahal perfInfoLines hanya 3 baris,
                    // jadi membuka Pengaturan selalu crash di onDraw.
                    // Sekarang lewat Perf.perfRows yang aman + tiap
                    // bagian dibungkus agar satu baris gagal tidak
                    // menjatuhkan game.
                    try {
                        for (String[] pr : Perf.perfRows(perfInfoLines()))
                            rows.add(new Row(pr[0], pr[1], "", ""));
                    } catch (Exception e) {
                        rows.add(new Row("Info Performa",
                                "Belum bisa diukur di layar ini.", "", ""));
                    }
                    try {
                        rows.add(new Row(profile.profileTierName()
                                        + (premiumGold ? " ★ AKTIF" : " (gratis)"),
                                premiumGold
                                        ? "6 slot, ramuan 80, bonus harian, 3 elemen."
                                        : "Profil Emas Desa: " + DevCheat.fmt(Premium.PRICE_TOKEN)
                                                + " token sekali, permanen.",
                                premiumGold ? "Lihat" : "Beli/Lihat",
                                "building:premium"));
                        int today = Team.todayKey();
                        rows.add(new Row("Bonus Harian Profil Emas",
                                !premiumGold ? "Khusus Profil Emas Desa."
                                        : Premium.dailyTokenClaimed(profile, today)
                                                ? "Sudah diklaim hari ini."
                                                : "Klaim +" + Premium.DAILY_TOKEN + " token hari ini.",
                                premiumGold && !Premium.dailyTokenClaimed(profile, today)
                                        ? "Klaim" : "", "premiumDaily"));
                    } catch (Exception ignored) {}
                    if (lastCrashSummary != null && !lastCrashSummary.isEmpty())
                        rows.add(new Row("Crash terakhir (untuk laporan)",
                                lastCrashSummary, "Hapus", "crashClear"));
                    for (int q = 0; q <= 2; q++)
                        rows.add(new Row("Grafik " + GraphicsQuality.NAMES[q]
                                        + (graphicsQuality == q ? "  ✓ AKTIF" : ""),
                                GraphicsQuality.DESCS[q],
                                graphicsQuality == q ? "Aktif" : "Pakai",
                                "graphics:" + q));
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
                            "Emas, token, XP, level, pangkat, jurus, event, hewan untuk tes. Hanya karakter ini.",
                            "Buka ▶", "building:developer"));
                    rows.add(new Row("Tentang Izin", "Game offline. Jaringan hanya untuk PvP WiFi lokal "
                            + "dan pembaruan dari GitHub; tanpa iklan/pelacak.", "", ""));
                    break;
                }
            }
            return rows;
        }

        // ================= Panel katalog v2.0.0 =================
        java.util.List<GameData.Item> catalogCache;
        String catalogCachePanel = "";
        int catalogCacheTab = -1;
        long catalogCacheOwnedSig = -1;

        java.util.List<GameData.Item> catalogItems() {
            // Daftar katalog di-cache: hanya dibangun ulang bila
            // panel/tab/isi tas berubah, bukan tiap frame gulir.
            long ownedSig = 0;
            if (panel.equals("tas"))
                for (GameData.Item it : GameData.ITEMS)
                    ownedSig = ownedSig * 31 + profile.itemCount(it.id);
            if (catalogCache != null && catalogCachePanel.equals(panel)
                    && catalogCacheTab == shopTab
                    && catalogCacheOwnedSig == ownedSig)
                return catalogCache;
            java.util.List<GameData.Item> out = new ArrayList<>();
            for (GameData.Item it : GameData.ITEMS) {
                if (panel.equals("toko") && it.exclusive) continue; // eksklusif tidak dijual
                if (panel.equals("tas") && profile.itemCount(it.id) <= 0) continue;
                boolean match;
                switch (shopTab) {
                    case 1: match = it.slot == 0; break;
                    case 2: match = it.slot == 1; break;
                    case 3: match = it.slot >= 2 && it.slot <= 5; break;
                    case 4: match = it.consumable(); break;
                    case 6: match = it.slot == 6; break;
                    default: match = true;
                }
                if (match) out.add(it);
            }
            catalogCache = out;
            catalogCachePanel = panel;
            catalogCacheTab = shopTab;
            catalogCacheOwnedSig = ownedSig;
            return out;
        }

        String priceText(GameData.Item it) {
            if (it.exclusive) return "Eksklusif — tidak dijual";
            int shown = Clan.discountedPrice(profile, it.price);
            String price = it.price > 0 ? DevCheat.fmt(shown) + " emas"
                    + (shown < it.price ? " (diskon klan)" : "") : "";
            if (it.tokenPrice > 0) {
                int tp = profile.shopTokenPrice(it);
                price += (price.isEmpty() ? "" : " + ") + tp + " token"
                        + (tp < it.tokenPrice ? " (diskon EMAS)" : "");
            }
            return price.isEmpty() ? "Gratis" : price;
        }

        /** Panggung pratinjau animasi jurus/senjata (berputar 1,4 detik). */
        void drawPreviewStage(Canvas c, float x, float y, float w, float h) {
            roundRect(c, x, y, w, h, 0xFF2B1A3E);
            strokeRound(c, x, y, w, h, 0xFFFFD54F, 3);
            for (int i = 0; i < 14; i++)
                circle(c, x + 20 + (i * 53) % (int) (w - 40), y + 16 + (i * 29) % 60,
                        2.5f, 0xAAFFF8E1);
            oval(c, x + w / 2, y + h - 22, w * 0.44f, 16, 0xFF7A4A21);
            float frac = ((System.currentTimeMillis() - previewStart) % 1400) / 1400f;
            float ax = x + 74, ay = y + h - 78;
            float tx = x + w - 74, ty = y + h - 78;
            // Target latihan di kanan
            line(c, tx, ty + 52, tx, ty - 34, 0xFF8D5A2B, 10);
            circle(c, tx, ty - 44, 34, 0xFFFFFFFF);
            circle(c, tx, ty - 44, 24, 0xFFC62828);
            circle(c, tx, ty - 44, 13, 0xFFFFFFFF);
            circle(c, tx, ty - 44, 6, 0xFFC62828);
            drawProfileChibi(c, ax, ay, 0.78f, profile, 1, frac < 0.85f ? 1 : 0,
                    System.currentTimeMillis());
            if (previewKind == 0) {
                GameData.Skill sk = GameData.skill(previewId);
                if (sk != null && (sk.type == GameData.SKILL_HEAL
                        || sk.type == GameData.SKILL_SHIELD || sk.type == GameData.SKILL_PASSIVE
                        || sk.id == 39 || sk.id == 45)) {
                    drawSkillMotif(c, ax, ay - 30, 0.95f, previewId, frac, 1);
                } else {
                    float px = ax + (tx - ax) * Math.min(1f, frac * 1.25f);
                    drawSkillMotif(c, px, ay - 44, 0.95f, previewId, frac, 1);
                }
                textCenter(c, CatalogArt.skillAnimName(previewId), x + w / 2, y + 30,
                        24, 0xFFFFD54F, true);
            } else if (previewKind == 1) {
                drawWeaponAnim(c, ax + 40, ay - 44, tx, ty - 44, 0.95f, previewId, frac, 1);
                textCenter(c, CatalogArt.weaponAnimName(previewId), x + w / 2, y + 30,
                        24, 0xFFFFD54F, true);
            }
            button(c, x + w - 104, y + 8, 96, 40, "Berhenti", "stopPreview", 0xFF8E2424);
        }

        void drawCatalogTabs(Canvas c) {
            String[] tabs = {"Semua", "Senjata", "Pakaian", "Aksesori",
                    "Ramuan", "Hewan", "Punggung"};
            for (int i = 0; i < tabs.length; i++) {
                float bx = 84 + i * 102;
                button(c, bx, 140, 96, 48, tabs[i], "tab:" + i,
                        shopTab == i ? 0xFFC62828 : 0xFF6D4C41);
            }
        }

        /** Toko & Tas: grid kartu bergambar + panel detail kanan. */
        void drawItemCatalog(Canvas c) {
            drawCatalogTabs(c);
            if (panel.equals("toko") && shopTab == 5) { drawPetShop(c); return; }
            java.util.List<GameData.Item> items = catalogItems();
            if (GameData.item(selItemId) == null && !items.isEmpty()) selItemId = items.get(0).id;
            float top = 200, cardW = 164, cardH = 162, gap = 10;
            int cols = 4;
            int rowsN = (items.size() + cols - 1) / cols;
            int contentH = rowsN * (int) (cardH + gap);
            int maxScroll = Math.max(0, contentH - 440);
            panelScroll = Math.max(0, Math.min(panelScroll, maxScroll));
            c.save();
            c.clipRect(80, top, 792, top + 444);
            if (items.isEmpty())
                textCenter(c, panel.equals("tas") ? "Belum ada item di kategori ini."
                        : "Tidak ada item.", 436, top + 120, 28, 0xFF6D4C41, true);
            for (int i = 0; i < items.size(); i++) {
                GameData.Item it = items.get(i);
                float x = 84 + (i % cols) * (cardW + gap);
                float y = top + (i / cols) * (cardH + gap) - panelScroll;
                if (y + cardH < top || y > top + 444) continue;
                boolean sel = it.id == selItemId;
                catalogFrame(c, x, y, cardW, cardH, CatalogArt.rarity(it), sel);
                drawItemArt(c, x + cardW / 2, y + 62, 0.82f, it.id);
                textCenter(c, trimTo(it.name, 20, cardW - 14), x + cardW / 2, y + 126,
                        20, 0xFF3E2723, true);
                boolean equipped = !it.consumable() && it.slot >= 0
                        && (it.slot == 6 ? profile.backItem == it.id
                                : profile.equipped[it.slot] == it.id);
                String status = equipped ? "Terpasang ✓"
                        : profile.itemCount(it.id) > 0 ? "Dimiliki x" + profile.itemCount(it.id)
                        : priceText(it);
                textCenter(c, "Lv." + CatalogArt.itemLevel(it) + " • "
                                + CatalogArt.RARITY_NAMES[CatalogArt.rarity(it)],
                        x + cardW / 2, y + 148, 17, 0xFF6D4C41, false);
                roundRect(c, x + 8, y + cardH - 4, cardW - 16, 2, 0x00000000);
                addBtn(x, Math.max(top, y), cardW,
                        Math.min(cardH, top + 444 - Math.max(top, y)), "cardItem:" + it.id);
                textCenter(c, trimTo(status, 17, cardW - 12), x + cardW / 2, y + 108, 17,
                        equipped || profile.itemCount(it.id) > 0 ? 0xFF2E7D32 : 0xFFB7791F, true);
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 752, 210, 40, 80, "▲", "scrollUp", 0xFF6D4C41);
                button(c, 752, 550, 40, 80, "▼", "scrollDown", 0xFF6D4C41);
            }
            drawItemDetail(c, 804, 140, 386, 504);
        }

        void drawItemDetail(Canvas c, float x, float y, float w, float h) {
            GameData.Item it = GameData.item(selItemId);
            roundRect(c, x, y, w, h, 0xFFFFFBEB);
            strokeRound(c, x, y, w, h, 0xFFC89B5A, 3);
            if (it == null) {
                textCenter(c, "Pilih item", x + w / 2, y + 80, 28, 0xFF6D4C41, true);
                return;
            }
            boolean previewing = previewKind == 1 && previewId == it.id;
            if (previewing) {
                drawPreviewStage(c, x + 14, y + 14, w - 28, 196);
            } else {
                catalogFrame(c, x + 14, y + 14, w - 28, 196, CatalogArt.rarity(it), false);
                drawItemArt(c, x + w / 2, y + 104, 1.35f, it.id);
                if (!it.consumable() && it.slot < 6) {
                    // Karakter memakai item ini (pratinjau tampilan)
                    int[] gear = profile.equipped.clone();
                    gear[it.slot] = it.id;
                    drawChibiGear(c, x + 66, y + 150, 0.62f, profile.gender, profile.hairColor,
                            profile.outfitColor, profile.headbandColor, 1, false,
                            System.currentTimeMillis(), profile.element, 0, gear);
                }
            }
            float ty = y + 248;
            textCenter(c, trimTo(it.name, 32, w - 30), x + w / 2, ty, 32, 0xFF3E2723, true);
            ty += 32;
            textCenter(c, (it.consumable() ? "Ramuan" : GameData.SLOTS[it.slot])
                            + " • Lv." + CatalogArt.itemLevel(it) + " • "
                            + CatalogArt.RARITY_NAMES[CatalogArt.rarity(it)]
                            + (it.exclusive ? " • Eksklusif ★" : ""),
                    x + w / 2, ty, 22, 0xFF6D4C41, false);
            ty += 34;
            String stats = it.consumable()
                    ? "HP +" + it.heal + " • Chakra +" + it.chakra
                    : "Serang +" + it.atk + " • Tahan +" + it.def + " • HP +" + it.hp;
            textCenter(c, stats, x + w / 2, ty, 25, 0xFF4E2A12, true);
            ty += 14;
            wrapText(c, it.desc, x + 24, ty + 24, w - 48, 22, 0xFF5D4037, 3);
            ty += 92;
            boolean equipped = !it.consumable() && it.slot >= 0
                        && (it.slot == 6 ? profile.backItem == it.id
                                : profile.equipped[it.slot] == it.id);
            int owned = profile.itemCount(it.id);
            textCenter(c, equipped ? "Sedang terpasang ✓"
                            : owned > 0 ? "Dimiliki x" + owned
                                    + (it.reqLevel > 0 && profile.level < it.reqLevel
                                            ? " • Butuh Lv." + it.reqLevel : "")
                            : "Harga: " + priceText(it)
                                    + (it.reqLevel > 0 ? " • Syarat Lv." + it.reqLevel : ""),
                    x + w / 2, ty, 24, 0xFF2E7D32, true);
            float by = y + h - 64;
            if (panel.equals("toko")) {
                if (!it.consumable() && owned > 0) {
                    button(c, x + 18, by, 168, 52, equipped ? "Terpasang" : "Pakai",
                            "equip:" + it.id, equipped ? 0xFF8D6E63 : 0xFF1565C0);
                } else {
                    button(c, x + 18, by, 168, 52, "Beli", "buy:" + it.id, 0xFF2E7D32);
                }
            } else {
                if (it.consumable()) {
                    button(c, x + 18, by, 168, 52, "Gunakan", "useItem:" + it.id, 0xFF2E7D32);
                } else if (equipped) {
                    button(c, x + 18, by, 168, 52, "Lepas", "unequip:" + it.slot, 0xFF8E2424);
                } else {
                    button(c, x + 18, by, 168, 52, "Pakai", "equip:" + it.id, 0xFF1565C0);
                }
            }
            if (CatalogArt.isWeapon(it.id)) {
                button(c, x + w - 186, by, 168, 52, "▶ Pratinjau",
                        "previewWeapon:" + it.id, 0xFF6A1B9A);
            } else {
                button(c, x + w - 186, by, 168, 52, "Ke Toko", "building:toko", 0xFF6D4C41);
            }
        }

        /** Akademi: tab jurus biasa/eksklusif dan tab Jurus Event dimiliki. */
        /**
         * Akademi v2.6.0 seperti gambar referensi (tata letak generik,
         * semua nama/gambar orisinal): panel kiri karakter + Jurus
         * Dipelajari + Pasang/Upgrade/Reset, tab kategori Jurus Elemen /
         * Taijutsu / Genjutsu / Jurus Event / Akademi Lanjutan, tab
         * elemen Angin/Api/Petir/Air/Tanah, baris jurus berhalaman,
         * detail besar di kanan.
         */
        void drawSkillCatalog(Canvas c) {
            if (academyElem < 0) academyElem = profile.element;
            // Panel kiri: karakter pemain
            roundRect(c, 84, 140, 196, 504, 0xFFFFFBEB);
            strokeRound(c, 84, 140, 196, 504, 0xFFC89B5A, 3);
            drawSkyMini(c, 94, 150, 176, 190);
            drawProfileChibi(c, 182, 306, 0.92f, profile, 1, 0,
                    System.currentTimeMillis());
            textCenter(c, trimTo(profile.name, 18, 176), 182, 362, 24,
                    0xFF3E2723, true);
            int learned = 0;
            for (GameData.Skill sk : GameData.SKILLS)
                if (profile.skillLevel(sk.id) > 0) learned++;
            textCenter(c, "Jurus Dipelajari", 182, 396, 21, 0xFF6D4C41, true);
            textCenter(c, learned + " / " + GameData.SKILLS.size(), 182, 430, 34,
                    0xFFC62828, true);
            button(c, 98, 448, 168, 52, "Pasang", "openLoadout", 0xFF2E7D32);
            button(c, 98, 508, 168, 52, "Upgrade", "learnSkill", 0xFF1565C0);
            if (profile.pendingSkill >= 0) {
                GameData.Skill pend = GameData.skill(profile.pendingSkill);
                long remainMin = Math.max(0,
                        (profile.pendingUntil - System.currentTimeMillis()) / 60000L);
                button(c, 98, 568, 168, 52,
                        "Latihan " + (pend == null ? "" : pend.name)
                                + " " + remainMin + " mnt • Percepat",
                        "trainingSpeed", 0xFFEF6C00);
            } else {
                button(c, 98, 568, 168, 52, "Reset Slot", "academyResetLoadout",
                        0xFF6D4C41);
            }
            // Tab kategori
            String[] cats = {"Elemen", "Taijutsu", "Genjutsu",
                    "Event", "Terlarang", "Lanjutan"};
            float tx = 292;
            for (int i = 0; i < cats.length; i++) {
                float w = new float[]{80, 84, 88, 68, 92, 92}[i];
                button(c, tx, 140, w, 46, cats[i], "academyTab:" + i,
                        academyTab == i ? 0xFFC62828 : 0xFF6D4C41);
                tx += w + 10;
            }
            float listTop = 196;
            if (academyTab == 0) {
                // Tab elemen urutan gambar: Angin, Api, Petir, Air, Tanah
                int[] order = {4, 0, 2, 1, 3};
                float ex = 292;
                for (int el : order) {
                    boolean sel = academyElem == el;
                    roundRect(c, ex, 192, 94, 44,
                            sel ? GameData.ELEMENT_COLORS[el] : 0xFFFFFBEB);
                    strokeRound(c, ex, 192, 94, 44, 0xFFC89B5A, sel ? 4 : 2);
                    drawElementIcon(c, ex + 24, 214, 15, el);
                    text(c, GameData.ELEMENTS[el], ex + 44, 223, 21,
                            sel ? 0xFFFFFFFF : 0xFF3E2723, true);
                    addBtn(ex, 192, 94, 44, "academyElem:" + el);
                    ex += 101.5f;
                }
                listTop = 246;
            }
            // Daftar jurus kategori terpilih (cache per tab+elemen)
            long ownedSig = academyTab * 100L + academyElem;
            for (GameData.Skill sk : GameData.SKILLS)
                ownedSig = ownedSig * 31 + profile.skillLevel(sk.id);
            java.util.List<GameData.Skill> skills;
            if (skillListCache != null && skillListCacheTab == academyTab
                    && skillListCacheElem == academyElem
                    && skillListCacheOwnedSig == ownedSig) {
                skills = skillListCache;
            } else {
                skills = new ArrayList<>();
                for (GameData.Skill sk : GameData.SKILLS) {
                    boolean add;
                    switch (academyTab) {
                        case 1: add = sk.category == GameData.CAT_TAIJUTSU; break;
                        case 2: add = sk.category == GameData.CAT_GENJUTSU; break;
                        case 3: add = sk.event; break;
                        case 4: add = sk.category == GameData.CAT_KINJUTSU; break;
                        case 5: add = sk.event || sk.exclusive
                                || sk.category == GameData.CAT_KINJUTSU
                                || sk.category == GameData.CAT_SENJUTSU
                                || sk.id == 50 || sk.id == 51
                                || sk.id == 56 || sk.id == 57; break;
                        default: add = !sk.event
                                && sk.category == GameData.CAT_ELEMEN
                                && (sk.element == academyElem
                                        || sk.element < 0);
                    }
                    if (add) skills.add(sk);
                }
                skillListCache = skills;
                skillListCacheTab = academyTab;
                skillListCacheElem = academyElem;
                skillListCacheOwnedSig = ownedSig;
            }
            boolean argOk = false;
            for (GameData.Skill sk : skills) if (sk.id == panelArg) argOk = true;
            if (!argOk) panelArg = skills.isEmpty() ? -1 : skills.get(0).id;
            int perPage = academyTab == 0 || academyTab == 5 ? 6 : 7;
            int pages = Math.max(1, (skills.size() + perPage - 1) / perPage);
            academyPage = Math.max(0, Math.min(academyPage, pages - 1));
            if (academyTab == 5) {
                textFit(c, "Lanjutan: Jurus Terlarang naik tingkat token+material; Jurus Alam Lv.80.",
                        292, listTop + 18, 500, 19, 0xFF6A1B9A, true);
                listTop += 28;
            }
            float rowH = 54;
            for (int i = 0; i < perPage; i++) {
                int idx = academyPage * perPage + i;
                if (idx >= skills.size()) break;
                GameData.Skill sk = skills.get(idx);
                float y = listTop + i * (rowH + 4);
                int lv = profile.skillLevel(sk.id);
                boolean sel = sk.id == panelArg;
                roundRect(c, 292, y, 500, rowH, sel ? 0xFFFFE082 : 0xFFFFFBEB);
                strokeRound(c, 292, y, 500, rowH,
                        sel ? 0xFFC62828 : 0xFFC89B5A, sel ? 4 : 2);
                drawSkillIcon(c, 326, y + rowH / 2, 22, sk);
                textFit(c, sk.name, 358, y + 24, 238, 21,
                        0xFF3E2723, true);
                String sub = sk.event ? "Event • " + sk.cpCost + " CP"
                        : sk.category == GameData.CAT_KINJUTSU
                                ? "Terlarang " + GameData.ELEMENTS[sk.element] + " • " + sk.cpCost + " CP"
                        : sk.category == GameData.CAT_SENJUTSU
                                ? "Jurus Alam • " + sk.cpCost + " CP + Alam " + sk.natureCost
                        : sk.category == GameData.CAT_TAIJUTSU ? "Taijutsu • " + sk.cpCost + " CP"
                        : sk.category == GameData.CAT_GENJUTSU ? "Genjutsu • " + sk.cpCost + " CP"
                        : sk.element >= 0 ? GameData.ELEMENTS[sk.element] + " • " + sk.cpCost + " CP"
                        : "Umum • " + sk.cpCost + " CP";
                textFit(c, sub, 358, y + 46, 238, 17, 0xFF6D4C41, false);
                String price;
                if (lv > 0) price = "Dipelajari Lv." + lv + "/10 ✓";
                else if (sk.event)
                    price = DevCheat.fmt(Event.def(sk.id).buyToken) + " token";
                else if (sk.category == GameData.CAT_KINJUTSU)
                    price = DevCheat.fmt(sk.tokenPrice) + " token";
                else if (profile.pendingSkill == sk.id) price = "Sedang dilatih…";
                else if (sk.exclusive) price = "Hadiah Hard ★";
                else price = DevCheat.fmt(profile.learnCostGold(sk)) + " emas";
                textFit(c, "Syarat Lv." + sk.unlockLevel, 618, y + 24, 162, 18,
                        profile.level >= sk.unlockLevel ? 0xFF2E7D32 : 0xFFC62828, true);
                textFit(c, price, 618, y + 46, 162, 18,
                        lv > 0 ? 0xFF2E7D32 : 0xFF8D6E00, true);
                addBtn(292, y, 500, rowH, "cardSkill:" + sk.id);
            }
            float navY = 596;
            button(c, 292, navY, 64, 48, "◀", "academyPrev", 0xFF6D4C41);
            textCenter(c, (academyPage + 1) + " / " + pages, 542, navY + 34,
                    26, 0xFF3E2723, true);
            button(c, 728, navY, 64, 48, "▶", "academyNext", 0xFF6D4C41);
            drawSkillDetailSide(c, 804, 140, 386, 504);
        }

        /** Layar Acara Terbatas: jadwal, grid 8 jurus mematikan, detail kanan. */
        void drawEventPanel(Canvas c) {
            Event.Status st = eventStatus();
            roundRect(c, 84, 132, 708, 58, st.open ? 0xFF4A148C : 0xFF4E342E);
            strokeRound(c, 84, 132, 708, 58, 0xFFFFD54F, 3);
            textCenter(c, trimTo(eventCountdownText(), 22, 680), 438, 158,
                    22, 0xFFFFF8E1, true);
            textCenter(c, "Saldo tokenmu: " + DevCheat.fmt(profile.token)
                            + " token • Beli hanya token, upgrade di Akademi",
                    438, 182, 20, 0xFFFFD54F, true);
            if (!Event.isEventSkill(panelArg)) panelArg = Event.FIRST_SKILL_ID;
            float top = 202, cardW = 164, cardH = 150, gap = 10;
            for (int i = 0; i < Event.DEFS.length; i++) {
                Event.Def d = Event.DEFS[i];
                GameData.Skill s = GameData.skill(d.skillId);
                float x = 84 + (i % 4) * (cardW + gap);
                float y = top + (i / 4) * (cardH + gap);
                int lv = profile.skillLevel(s.id);
                catalogFrame(c, x, y, cardW, cardH, 3, s.id == panelArg);
                drawSkillArt(c, x + cardW / 2, y + 54, 0.72f, s.id);
                textCenter(c, trimTo(s.name, 18, cardW - 12), x + cardW / 2, y + 112,
                        18, 0xFF3E2723, true);
                textCenter(c, lv > 0 ? "Dimiliki Lv." + lv + "/10 ✓"
                                : DevCheat.fmt(d.buyToken) + " token",
                        x + cardW / 2, y + 136, 18,
                        lv > 0 ? 0xFF2E7D32 : 0xFF6A1B9A, true);
                addBtn(x, y, cardW, cardH, "cardSkill:" + s.id);
            }
            roundRect(c, 84, 524, 708, 120, 0xFFFFFBEB);
            strokeRound(c, 84, 524, 708, 120, 0xFFC89B5A, 3);
            wrapText(c, Event.scheduleText()
                            + " Saat tutup jurus tidak bisa dibeli, tetapi jurus yang "
                            + "sudah dimiliki tetap bisa dipakai dan di-upgrade di Akademi.",
                    108, 552, 660, 21, 0xFF5D4037, 4);
            drawSkillDetailSide(c, 804, 140, 386, 504);
        }

        void drawSkillDetailSide(Canvas c, float x, float y, float w, float h) {
            GameData.Skill s = GameData.skill(panelArg);
            roundRect(c, x, y, w, h, 0xFFFFFBEB);
            strokeRound(c, x, y, w, h, s != null && s.event ? 0xFF6A1B9A : 0xFFC89B5A, 3);
            if (s == null) {
                textCenter(c, "Pilih jurus", x + w / 2, y + 90, 28, 0xFF6D4C41, true);
                return;
            }
            int lv = profile.skillLevel(s.id);
            if (previewKind == 0 && previewId == s.id) {
                drawPreviewStage(c, x + 14, y + 14, w - 28, 196);
            } else {
                catalogFrame(c, x + 14, y + 14, w - 28, 196,
                        s.event ? 3 : Math.min(3, Art.skillTier(s.id)), false);
                drawSkillArt(c, x + w / 2, y + 104, 1.3f, s.id);
            }
            float ty = y + 248;
            textCenter(c, trimTo(s.name, 30, w - 26), x + w / 2, ty, 30, 0xFF3E2723, true);
            ty += 32;
            String kind = s.event ? Event.def(s.id).focus
                    : s.category == GameData.CAT_KINJUTSU
                            ? "Jurus Terlarang " + GameData.ELEMENTS[s.element]
                    : s.category == GameData.CAT_SENJUTSU ? "Jurus Alam (Lv.80)"
                    : s.category == GameData.CAT_TAIJUTSU ? "Taijutsu (fisik)"
                    : s.category == GameData.CAT_GENJUTSU ? "Genjutsu (ilusi)"
                    : s.element >= 0 ? "Elemen " + GameData.ELEMENTS[s.element] : "Jurus umum";
            textCenter(c, trimTo(kind + " • Level " + lv + "/10", 22, w - 30),
                    x + w / 2, ty, 22, s.event ? 0xFF6A1B9A : 0xFF6D4C41, s.event);
            ty += 34;
            int shownPower = s.event ? Event.scaledPower(s.id, Math.max(1, lv)) : s.power;
            textCenter(c, s.cpCost + " CP"
                            + (s.natureCost > 0 ? " • Alam " + s.natureCost : "")
                            + " • Tunggu " + s.cooldown + " • Kekuatan " + shownPower,
                    x + w / 2, ty, 21, 0xFF4E2A12, true);
            String detail = s.event
                    ? Event.effectText(s.id, Math.max(1, lv))
                            + (lv > 0 && lv < 10
                                    ? " Berikutnya Lv." + (lv + 1) + ": "
                                            + Event.effectText(s.id, lv + 1)
                                    : lv == 0 ? " Lv.10: " + Event.effectText(s.id, 10) : "")
                    : s.desc + (lv > 0 && lv < 10
                            ? " Sekarang Lv." + lv + " kekuatan "
                                    + (int) (s.power * (1 + (lv - 1) * 0.18))
                                    + " → Lv." + (lv + 1) + " kekuatan "
                                    + (int) (s.power * (1 + lv * 0.18))
                                    + " (+18%, syarat Lv."
                                    + Profile.skillReqLevel(s, lv + 1) + ")."
                            : lv == 0 ? " Kekuatan naik +18% tiap level sampai Lv.10."
                            : " Level maksimum.");
            wrapText(c, detail, x + 24, ty + 28, w - 48, 20, 0xFF5D4037, 5);
            String cost;
            if (s.event) {
                Event.Def d = Event.def(s.id);
                cost = lv == 0 ? "Harga: " + DevCheat.fmt(d.buyToken) + " token (hanya event)"
                        : lv >= 10 ? "Dimiliki Lv.10 — level maksimum"
                        : "Dimiliki Lv." + lv + " • Upgrade: "
                                + DevCheat.fmt(Event.upgradeCostToken(s.id, lv)) + " token";
            } else if (s.category == GameData.CAT_KINJUTSU) {
                cost = lv == 0
                        ? "Belajar instan: " + DevCheat.fmt(s.tokenPrice)
                                + " token (syarat Lv." + s.unlockLevel + ")"
                        : lv >= 10 ? "Sudah level maksimum Lv.10"
                        : "Naik tingkat: " + (80 + lv * 60) + " token + "
                                + (1 + lv / 3) + " " + Saga.MATERIALS[s.element]
                                + " (punya " + profile.materials[s.element] + ")";
            } else if (profile.pendingSkill == s.id) {
                long remainMin = Math.max(0,
                        (profile.pendingUntil - System.currentTimeMillis()) / 60000L);
                cost = "Sedang dilatih: sisa " + remainMin + " menit • Percepat "
                        + Saga.speedUpTokenCost(profile, System.currentTimeMillis())
                        + " token";
            } else {
                int reqNext = Profile.skillReqLevel(s, lv + 1);
                int trainMin = lv == 0 && !premiumGold ? Saga.trainingMinutes(s) : 0;
                cost = s.exclusive && lv == 0
                        ? "Eksklusif: menangkan ujian/misi Hard"
                        : lv >= Profile.MAX_SKILL_LEVEL ? "Sudah level maksimum Lv.10"
                        : lv == 0 ? "Belajar: " + DevCheat.fmt(profile.learnCostGold(s))
                                + " emas (syarat Lv." + s.unlockLevel + ")"
                                + (trainMin > 0 ? " • latihan " + trainMin
                                        + " menit (Emas instan)" : "")
                        : "Tingkatkan ke Lv." + (lv + 1) + ": "
                                + DevCheat.fmt(profile.upgradeCostGold(s))
                                + " emas (syarat Lv." + reqNext + ")";
            }
            textCenter(c, trimTo(cost, 22, w - 30), x + w / 2, y + h - 82,
                    22, s.event ? 0xFF6A1B9A : 0xFF2E7D32, true);
            float by = y + h - 64;
            if (s.event && lv == 0 && panel.equals("event")) {
                button(c, x + 12, by, 116, 52, "Beli Token", "eventBuy", 0xFF6A1B9A);
            } else if (s.event && lv > 0) {
                button(c, x + 12, by, 116, 52,
                        panel.equals("event") ? "Akademi" : "Upgrade",
                        panel.equals("event") ? "eventToAcademy" : "eventUpgrade",
                        0xFF6A1B9A);
            } else if (s.event) {
                button(c, x + 12, by, 116, 52, "Ke Event", "building:event", 0xFF6A1B9A);
            } else {
                button(c, x + 12, by, 116, 52,
                        s.exclusive && lv == 0 ? "Eksklusif ★" : lv == 0 ? "Pelajari" : "Tingkatkan",
                        "learnSkill", s.exclusive ? 0xFF6A1B9A : 0xFF2E7D32);
            }
            button(c, x + 136, by, 116, 52, "▶ Pratinjau",
                    "previewSkillAnim:" + s.id, 0xFF6A1B9A);
            boolean canPasang = lv > 0 && s.type != GameData.SKILL_PASSIVE
                    && !profile.loadoutContains(s.id)
                    && profile.firstEmptyLoadoutSlot() >= 0;
            if (canPasang) {
                button(c, x + w - 128, by, 116, 52, "Pasang",
                        "loadoutEquipSkill:" + s.id, 0xFF2E7D32);
            } else if (lv > 0 && profile.loadoutContains(s.id)) {
                button(c, x + w - 128, by, 116, 52,
                        "Di Slot " + (profile.loadoutSlotOf(s.id) + 1) + " ✓",
                        "openLoadout", 0xFF2E7D32);
            } else {
                button(c, x + w - 128, by, 116, 52, "Latihan", "previewSkill", 0xFF1565C0);
            }
        }

        String skillFocusText(GameData.Skill s) {
            if (s.event) return Event.def(s.id).focus;
            if (s.exclusive) return "Eksklusif hadiah";
            return s.element >= 0 ? "Elemen " + GameData.ELEMENTS[s.element] : "Jurus umum";
        }

        /**
         * Atur Jurus Pertarungan v2.3.0: 6 slot di atas, grid semua jurus
         * dimiliki di kiri (ketuk kartu = pasang ke slot terpilih, ketuk
         * ⓘ = detail + pratinjau dulu), detail jurus di kanan.
         */
        void drawLoadoutPanel(Canvas c) {
            profile.sanitizeLoadout();
            text(c, "Ketuk slot, lalu ketuk jurus untuk memasangnya. 8 jurus ini "
                            + "tampil saat bertarung (vs versi lama slot 7-8 terkunci).",
                    84, 134, 23, 0xFF5D4037, false);
            // Delapan slot jurus pertarungan v2.9.0
            float slotW = 128, slotH = 128, gap = 10;
            for (int i = 0; i < Profile.LOADOUT_SLOTS; i++) {
                float x = 84 + i * (slotW + gap);
                float y = 146;
                int skillId = profile.loadout[i];
                GameData.Skill s = GameData.skill(skillId);
                boolean sel = i == loadoutSlotSel;
                catalogFrame(c, x, y, slotW, slotH,
                        s == null ? 0 : s.event ? 3 : Math.min(3, Art.skillTier(skillId)), sel);
                textCenter(c, "SLOT " + (i + 1), x + slotW / 2, y + 26, 20,
                        sel ? 0xFFC62828 : 0xFF6D4C41, true);
                if (s != null) {
                    drawSkillArt(c, x + slotW / 2, y + 58, 0.55f, skillId);
                    textFitCenter(c, s.name, x + slotW / 2, y + 100,
                            slotW - 10, 17, 0xFF3E2723, true);
                    textFitCenter(c, "Lv." + profile.skillLevel(skillId)
                                    + " • " + s.cpCost + " CP • Tunggu "
                                    + s.cooldown,
                            x + slotW / 2, y + 122, slotW - 8, 15,
                            0xFF1565C0, true);
                } else {
                    textCenter(c, "— kosong —", x + slotW / 2, y + 72, 22, 0xFFBCAAA4, true);
                    textFitCenter(c, "ketuk jurus di bawah", x + slotW / 2,
                            y + 102, slotW - 10, 16, 0xFF8D6E63, false);
                }
                addBtn(x, y, slotW, slotH, "loadoutSlot:" + i);
            }
            // Grid jurus dimiliki
            long oSig = profile.element;
            for (GameData.Skill sk : GameData.SKILLS)
                oSig = oSig * 31 + profile.skillLevel(sk.id);
            java.util.List<Integer> owned;
            if (ownedSkillsCache != null && ownedSkillsSig == oSig) {
                owned = ownedSkillsCache;
            } else {
                owned = profile.ownedBattleSkills();
                ownedSkillsCache = owned;
                ownedSkillsSig = oSig;
            }
            float top = 298, cardW = 164, cardH = 138;
            int cols = 4;
            int rowsN = (owned.size() + cols - 1) / cols;
            int maxScroll = Math.max(0, rowsN * (int) (cardH + gap) - 304);
            panelScroll = Math.max(0, Math.min(panelScroll, maxScroll));
            text(c, "Jurus yang kamu miliki (" + owned.size() + ") — terpasang "
                            + profile.loadoutCount() + "/8",
                    84, top - 8, 23, 0xFF4E2A12, true);
            c.save();
            c.clipRect(80, top, 792, top + 304);
            for (int i = 0; i < owned.size(); i++) {
                int skillId = owned.get(i);
                GameData.Skill s = GameData.skill(skillId);
                float x = 84 + (i % cols) * (cardW + gap);
                float y = top + (i / cols) * (cardH + gap) - panelScroll;
                if (y + cardH < top || y > top + 304) continue;
                int inSlot = profile.loadoutSlotOf(skillId);
                catalogFrame(c, x, y, cardW, cardH,
                        s.event ? 3 : Math.min(3, Art.skillTier(skillId)),
                        skillId == panelArg);
                drawSkillArt(c, x + cardW / 2, y + 50, 0.66f, skillId);
                textCenter(c, trimTo(s.name, 18, cardW - 12), x + cardW / 2, y + 98,
                        18, 0xFF3E2723, true);
                textCenter(c, "Lv." + profile.skillLevel(skillId) + " • "
                                + trimTo(skillFocusText(s), 16, 92),
                        x + cardW / 2, y + 120, 16,
                        s.event ? 0xFF6A1B9A : 0xFF6D4C41, s.event);
                if (inSlot >= 0) {
                    roundRect(c, x + 8, y + 8, 74, 30, 0xFF2E7D32);
                    textCenter(c, "Slot " + (inSlot + 1) + " ✓", x + 45, y + 30, 18,
                            0xFFFFFFFF, true);
                }
                addBtn(x, Math.max(top, y), cardW,
                        Math.min(cardH, top + 304 - Math.max(top, y)),
                        "loadoutPick:" + skillId);
                // Tombol detail ⓘ di pojok kanan atas kartu (menang sentuhan).
                circle(c, x + cardW - 24, y + 24, 19, 0xFF1565C0);
                textCenter(c, "i", x + cardW - 24, y + 32, 24, 0xFFFFFFFF, true);
                addBtn(x + cardW - 48, Math.max(top, y), 48, 48,
                        "loadoutDetail:" + skillId);
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 752, 300, 40, 70, "▲", "scrollUp", 0xFF6D4C41);
                button(c, 752, 520, 40, 70, "▼", "scrollDown", 0xFF6D4C41);
            }
            // Detail jurus terpilih + pratinjau sebelum memasang
            float dx = 804, dy = 298, dw = 386, dh = 304;
            GameData.Skill s = GameData.skill(panelArg);
            roundRect(c, dx, dy, dw, dh, 0xFFFFFBEB);
            strokeRound(c, dx, dy, dw, dh,
                    s != null && s.event ? 0xFF6A1B9A : 0xFFC89B5A, 3);
            if (s == null || profile.skillLevel(s.id) <= 0) {
                textCenter(c, "Pilih jurus", dx + dw / 2, dy + 80, 28, 0xFF6D4C41, true);
            } else {
                if (previewKind == 0 && previewId == s.id) {
                    drawPreviewStage(c, dx + 12, dy + 10, dw - 24, 128);
                } else {
                    catalogFrame(c, dx + 12, dy + 10, dw - 24, 128,
                            s.event ? 3 : Math.min(3, Art.skillTier(s.id)), false);
                    drawSkillArt(c, dx + dw / 2, dy + 72, 0.92f, s.id);
                }
                textCenter(c, trimTo(s.name, 27, dw - 26), dx + dw / 2, dy + 168,
                        27, 0xFF3E2723, true);
                textCenter(c, trimTo(skillFocusText(s) + " • Lv."
                                + profile.skillLevel(s.id) + "/10 • " + s.cpCost + " CP"
                                + (s.natureCost > 0 ? " • Alam " + s.natureCost : "")
                                + " • Tunggu " + s.cooldown, 20, dw - 26),
                        dx + dw / 2, dy + 196, 20,
                        s.event ? 0xFF6A1B9A : 0xFF6D4C41, s.event);
                wrapText(c, s.event
                                ? Event.effectText(s.id, profile.skillLevel(s.id)) : s.desc,
                        dx + 22, dy + 224, dw - 44, 19, 0xFF5D4037, 2);
                int inSlot = profile.loadoutSlotOf(s.id);
                button(c, dx + 12, dy + dh - 54, 176, 46,
                        inSlot >= 0 ? "Terpasang Slot " + (inSlot + 1)
                                : "Pasang ke Slot " + (loadoutSlotSel + 1),
                        "loadoutEquip", inSlot >= 0 ? 0xFF2E7D32 : 0xFF6A1B9A);
                button(c, dx + 198, dy + dh - 54, 84, 46, "▶ Lihat",
                        "previewSkillAnim:" + s.id, 0xFF6A1B9A);
                button(c, dx + 292, dy + dh - 54, 82, 46, "Latihan",
                        "previewSkill", 0xFF1565C0);
            }
            // Tombol bawah
            button(c, 84, 616, 300, 54, "✦ Isi Otomatis Terkuat", "loadoutAuto", 0xFF2E7D32);
            button(c, 398, 616, 300, 54, "Kosongkan Slot " + (loadoutSlotSel + 1),
                    "loadoutClear", 0xFF8E2424);
            button(c, 804, 616, 386, 54, "✓ Selesai — Kembali", "loadoutBack", 0xFF1565C0);
        }

        String petPriceText(GameData.Pet pet) {
            String s = pet.priceGold > 0
                    ? DevCheat.fmt(Clan.discountedPrice(profile, pet.priceGold)) + " emas" : "";
            if (pet.priceToken > 0)
                s += (s.isEmpty() ? "" : " + ") + DevCheat.fmt(pet.priceToken) + " token";
            return s;
        }

        /** Toko tab Hewan: 6 hewan dijual; Naga Kristal hanya dari fusi. */
        void drawPetShop(Canvas c) {
            float top = 200, cardW = 222, cardH = 196, gap = 12;
            for (int i = 0; i < 6; i++) {
                GameData.Pet pet = GameData.PETS[i];
                float x = 84 + (i % 3) * (cardW + gap);
                float y = top + (i / 3) * (cardH + gap);
                boolean owned = profile.petOwned(pet.id);
                boolean active = profile.petId == pet.id;
                int stage = owned ? V29.petStage(profile.petLevels[pet.id]) : 0;
                catalogFrame(c, x, y, cardW, cardH, pet.id >= 4 ? 3 : pet.id >= 2 ? 2 : 1,
                        pet.id == selPetId);
                drawPetStage(c, x + cardW / 2, y + 74, 1.0f, pet.id, stage,
                        System.currentTimeMillis());
                textFitCenter(c, V29.petName(pet.id, owned ? profile.petLevels[pet.id] : 1),
                        x + cardW / 2, y + 142, cardW - 14, 23,
                        0xFF3E2723, true);
                textFitCenter(c, active ? "Pendamping Lv." + profile.petLevel + " ✓"
                                : owned ? "Dimiliki ✓"
                                : petPriceText(pet),
                        x + cardW / 2, y + 172, cardW - 16, 20,
                        owned ? 0xFF2E7D32 : 0xFFB7791F, true);
                addBtn(x, y, cardW, cardH, "cardPet:" + pet.id);
            }
            float x = 804, y = 140, w = 386, h = 504;
            roundRect(c, x, y, w, h, 0xFFFFFBEB);
            strokeRound(c, x, y, w, h, 0xFFC89B5A, 3);
            GameData.Pet shown = GameData.PETS[Math.max(0, Math.min(5, selPetId))];
            boolean owned = profile.petOwned(shown.id);
            boolean active = profile.petId == shown.id;
            int stage = owned ? V29.petStage(profile.petLevels[shown.id]) : 0;
            catalogFrame(c, x + 14, y + 14, w - 28, 210, shown.id >= 4 ? 3 : 2, false);
            drawPetStage(c, x + w / 2, y + 112, 1.5f, shown.id, stage,
                    System.currentTimeMillis());
            textFitCenter(c, V29.petName(shown.id, owned ? profile.petLevels[shown.id] : 1), x + w / 2,
                    y + 262, w - 30, 31, 0xFF3E2723, true);
            wrapText(c, shown.desc, x + 28, y + 292, w - 56, 22, 0xFF5D4037, 2);
            textFitCenter(c, V29.petEvoText(shown.id,
                            owned ? profile.petLevels[shown.id] : 1),
                    x + w / 2, y + 356, w - 30, 19, 0xFF6A1B9A, true);
            textCenter(c, "Serang +" + shown.atkBonus + " • HP +" + shown.hpBonus
                            + " • Kekuatan " + shown.power,
                    x + w / 2, y + 388, 24, 0xFF4E2A12, true);
            textFitCenter(c, active ? "Pendamping aktif Lv." + profile.petLevel + "/100 ✓"
                            : owned ? "Dimiliki — siap dibawa bertarung"
                            : "Harga: " + petPriceText(shown),
                    x + w / 2, y + 422, w - 32, 23, 0xFF2E7D32, true);
            if (!owned)
                button(c, x + 58, y + h - 64, w - 116, 52, "Beli Hewan",
                        "petBuy:" + shown.id, 0xFF2E7D32);
            else if (!active)
                button(c, x + 58, y + h - 64, w - 116, 52, "Jadikan Pendamping",
                        "petSet:" + shown.id, 0xFF1565C0);
            else
                button(c, x + 58, y + h - 64, w - 116, 52, "Pendamping ✓",
                        "petShopHint", 0xFF8D6E63);
        }

        /**
         * Hewan + Villa v2.9.0: 7 hewan (termasuk Naga Kristal hasil
         * fusi), evolusi Lv.30/60 terlihat, fusi dua hewan cadangan.
         */
        void drawPetCatalog(Canvas c) {
            float top = 140, cardW = 164, cardH = 168, gap = 10;
            for (int i = 0; i < GameData.PETS.length; i++) {
                GameData.Pet pet = GameData.PETS[i];
                float x = 84 + (i % 4) * (cardW + gap);
                float y = top + (i / 4) * (cardH + gap);
                boolean owned = profile.petOwned(pet.id);
                boolean active = profile.petId == pet.id;
                int stage = owned ? V29.petStage(profile.petLevels[pet.id]) : 0;
                boolean fusionSel = fusionSelA == pet.id || fusionSelB == pet.id;
                catalogFrame(c, x, y, cardW, cardH, pet.id >= 4 ? 3 : pet.id >= 2 ? 2 : 1,
                        pet.id == selPetId);
                if (fusionSel) strokeRound(c, x, y, cardW, cardH,
                        0xFF00ACC1, 5);
                drawPetStage(c, x + cardW / 2, y + 66, 0.92f, pet.id, stage,
                        System.currentTimeMillis());
                textFitCenter(c, V29.petName(pet.id, owned ? profile.petLevels[pet.id] : 1),
                        x + cardW / 2, y + 126, cardW - 10, 19,
                        0xFF3E2723, true);
                textFitCenter(c, active ? "Pendamping Lv." + profile.petLevel + " ✓"
                                : owned ? "Lv." + profile.petLevels[pet.id]
                                        + (stage > 0 ? " • Evolusi " + stage : "")
                                : pet.id == V29.FUSION_PET_ID
                                        ? "Hasil fusi Villa"
                                        : petPriceText(pet) + " di Toko",
                        x + cardW / 2, y + 152, cardW - 10, 17,
                        owned ? 0xFF2E7D32 : 0xFF6D4C41, active);
                addBtn(x, y, cardW, cardH, "cardPet:" + pet.id);
            }
            // Bar fusi Villa di bawah grid.
            float fy = top + 2 * (cardH + gap) + 6;
            roundRect(c, 84, fy, 686, 128, 0xFFE0F2F1);
            strokeRound(c, 84, fy, 686, 128, 0xFF00838F, 3);
            textFit(c, "Fusi Villa: pilih 2 hewan cadangan → "
                            + GameData.PETS[V29.FUSION_PET_ID].name,
                    104, fy + 32, 646, 22, 0xFF004D40, true);
            textFit(c, "Bahan fusi hilang (bisa dibeli/ditangkap lagi). "
                            + "Pendamping utama tidak bisa difusi.",
                    104, fy + 60, 646, 18, 0xFF00695C, false);
            String selText = "Terpilih: "
                    + (fusionSelA >= 0 ? GameData.PETS[fusionSelA].name : "—")
                    + " + "
                    + (fusionSelB >= 0 ? GameData.PETS[fusionSelB].name : "—");
            textFit(c, selText, 104, fy + 92, 400, 20, 0xFF004D40, true);
            button(c, 520, fy + 66, 230, 50, "Fusi Sekarang",
                    "fusionGo", 0xFF00838F);
            // Detail hewan terpilih.
            float x = 804, y = 140, w = 386, h = 504;
            roundRect(c, x, y, w, h, 0xFFFFFBEB);
            strokeRound(c, x, y, w, h, 0xFFC89B5A, 3);
            GameData.Pet shown = GameData.PETS[Math.max(0,
                    Math.min(GameData.PETS.length - 1, selPetId))];
            boolean owned = profile.petOwned(shown.id);
            boolean active = profile.petId == shown.id;
            int stage = owned ? V29.petStage(profile.petLevels[shown.id]) : 0;
            catalogFrame(c, x + 14, y + 14, w - 28, 196, shown.id >= 4 ? 3 : 2, false);
            drawPetStage(c, x + w / 2, y + 104, 1.45f, shown.id, stage,
                    System.currentTimeMillis());
            textFitCenter(c, V29.petName(shown.id, owned ? profile.petLevels[shown.id] : 1), x + w / 2,
                    y + 248, w - 28, 30, 0xFF3E2723, true);
            wrapText(c, shown.desc, x + 28, y + 278, w - 56, 21, 0xFF5D4037, 2);
            textFitCenter(c, V29.petEvoText(shown.id,
                            owned ? profile.petLevels[shown.id] : 1),
                    x + w / 2, y + 338, w - 28, 19, 0xFF6A1B9A, true);
            int pct = V29.petStagePercent(stage);
            textFitCenter(c, "Serang +" + shown.atkBonus * pct / 100
                            + " • HP +" + shown.hpBonus * pct / 100
                            + " • Kekuatan " + shown.power * pct / 100
                            + (stage > 0 ? " (evolusi " + pct + "%)" : ""),
                    x + w / 2, y + 368, w - 28, 22, 0xFF4E2A12, true);
            textFitCenter(c, owned
                            ? "Lv." + profile.petLevels[shown.id] + "/100 • XP "
                                    + profile.petXps[shown.id]
                                    + (profile.petBranches[shown.id] >= 0
                                            ? " • Cabang "
                                                    + Saga.PET_BRANCHES[profile.petBranches[shown.id]]
                                            : " • Cabang di Lv.20")
                                    + (active ? " • Pendamping ✓" : "")
                            : shown.id == V29.FUSION_PET_ID
                                    ? "Hanya dari fusi 2 hewan cadangan di Villa"
                                    : "Beli di Toko tab Hewan: " + petPriceText(shown)
                                            + " (atau tangkap di misi)",
                    x + w / 2, y + 398, w - 28, 19, 0xFF2E7D32, true);
            if (owned && !active)
                button(c, x + 18, y + h - 176, 168, 48,
                        "Villa Latih " + Saga.villaCost(profile, shown.id) + " emas",
                        "petVilla:" + shown.id, 0xFFEF6C00);
            if (owned)
                button(c, x + w - 186, y + h - 176, 168, 48,
                        profile.petBranches[shown.id] >= 0
                                ? "Cabang: " + Saga.PET_BRANCHES[profile.petBranches[shown.id]]
                                : "Pilih Cabang (Lv.20)",
                        "petBranch:" + shown.id, 0xFF6A1B9A);
            if (owned && !active)
                button(c, x + 18, y + h - 118, 168, 48,
                        fusionSelA == shown.id || fusionSelB == shown.id
                                ? "Batal Pilih Fusi" : "Pilih untuk Fusi",
                        "fusionPick:" + shown.id, 0xFF00838F);
            if (owned && !active)
                button(c, x + w - 186, y + h - 118, 168, 48,
                        "Jadikan Pendamping", "petSet:" + shown.id,
                        0xFF1565C0);
            else if (!owned && shown.id != V29.FUSION_PET_ID)
                button(c, x + 58, y + h - 64, w - 116, 52, "Beli di Toko (Tab Hewan)",
                        "petShopGo", 0xFF2E7D32);
            else if (active)
                button(c, x + 58, y + h - 64, w - 116, 52, "Pendamping ✓",
                        "petShopHint", 0xFF8D6E63);
            else
                button(c, x + 58, y + h - 64, w - 116, 52,
                        "Fusi 2 hewan cadangan untuk mendapatkannya",
                        "fusionGo", 0xFF00838F);
        }

        /** Toko Gaya v2.9.0: rambut/pakaian/ikat/aksesori per karakter. */
        void drawStylePanel(Canvas c) {
            String[] tabs = {"Rambut", "Pakaian", "Ikat Kepala", "Aksesori"};
            for (int i = 0; i < 4; i++)
                button(c, 84 + i * 176, 140, 166, 52, tabs[i],
                        "styleTab:" + i,
                        styleTab == i ? 0xFFC62828 : 0xFF6A1B9A);
            textFit(c, premiumGold
                            ? "Profil Emas: 4 gaya gratis, sisanya diskon 50%."
                            : "Beli sekali, permanen per karakter. "
                                    + "Profil Emas diskon 50%/gratis sebagian.",
                    84, 222, 686, 20, 0xFF5D4037, true);
            float top = 240, cardW = 164, cardH = 176, gap = 10;
            int idx = 0;
            for (V29.StyleItem st : V29.STYLES) {
                if (st.kind != styleTab) continue;
                float x = 84 + (idx % 4) * (cardW + gap);
                float y = top + (idx / 4) * (cardH + gap);
                boolean owned = V29.styleOwned(profile, st.id);
                boolean equipped = profile.styleEquipped[st.kind] == st.id;
                catalogFrame(c, x, y, cardW, cardH, 2, equipped);
                if (st.kind == 3) {
                    drawProfileChibi(c, x + cardW / 2, y + 108, 0.62f,
                            profile, 1, 0, System.currentTimeMillis());
                    drawAccessory(c, x + cardW / 2, y + 108, 0.62f,
                            st.id, true);
                    drawAccessory(c, x + cardW / 2, y + 108, 0.62f,
                            st.id, false);
                } else {
                    circle(c, x + cardW / 2, y + 58, 34, st.color);
                    strokeCircle(c, x + cardW / 2, y + 58, 34,
                            0xFF8D6E63, 3);
                    textCenter(c, st.kind == 0 ? "Rambut"
                                    : st.kind == 1 ? "Pakaian" : "Ikat",
                            x + cardW / 2, y + 66, 18, 0xFFFFFFFF, true);
                }
                textFitCenter(c, st.name, x + cardW / 2, y + 128,
                        cardW - 10, 19, 0xFF3E2723, true);
                textFitCenter(c, equipped ? "Terpakai ✓"
                                : owned ? "Dimiliki — ketuk pakai"
                                : V29.stylePriceText(profile, st),
                        x + cardW / 2, y + 156, cardW - 10, 18,
                        equipped || owned ? 0xFF2E7D32 : 0xFFB7791F, true);
                addBtn(x, y, cardW, cardH, "styleBuy:" + st.id);
                idx++;
            }
            // Pratinjau karakter besar kanan.
            float x = 804, y = 140, w = 386, h = 504;
            roundRect(c, x, y, w, h, 0xFFFFFBEB);
            strokeRound(c, x, y, w, h, 0xFFC89B5A, 3);
            drawSkyMini(c, x + 14, y + 14, w - 28, 300);
            drawProfileChibi(c, x + w / 2, y + 268, 1.25f, profile, 1, 0,
                    System.currentTimeMillis());
            textFitCenter(c, profile.name + " • " + profile.profileTierName(),
                    x + w / 2, y + 352, w - 28, 26, 0xFF3E2723, true);
            StringBuilder worn = new StringBuilder();
            for (int kind = 0; kind < 4; kind++) {
                V29.StyleItem st = V29.style(profile.styleEquipped[kind]);
                if (st != null) {
                    if (worn.length() > 0) worn.append(" • ");
                    worn.append(st.name);
                }
            }
            textFitCenter(c, worn.length() == 0
                            ? "Belum memakai gaya Toko Gaya"
                            : worn.toString(),
                    x + w / 2, y + 386, w - 28, 19, 0xFF6A1B9A, true);
            textFitCenter(c, "Emas " + DevCheat.fmt(profile.gold)
                            + " • Token " + DevCheat.fmt(profile.token),
                    x + w / 2, y + 420, w - 28, 22, 0xFF8D6E00, true);
            if (profile.styleEquipped[3] >= 0)
                button(c, x + 58, y + h - 64, w - 116, 52, "Lepas Aksesori",
                        "styleAccOff", 0xFF8E2424);
            else
                button(c, x + 58, y + h - 64, w - 116, 52,
                        "Gaya terlihat di desa, profil & pertarungan",
                        "styleTab:3", 0xFF6A1B9A);
        }

        /** Markas = profil detail: karakter besar berperlengkapan + statistik. */
        /** Lencana orisinal Perak (abu) vs Emas Desa (emas) v2.7.0. */
        void drawPremiumBadge(Canvas c, float x, float y, boolean gold) {
            float w = gold ? 196 : 168, h = 40;
            roundRect(c, x, y, w, h, gold ? 0xFFFFC107 : 0xFFB0BEC5);
            strokeRound(c, x, y, w, h, gold ? 0xFF8D6E00 : 0xFF607D8B, 3);
            // Permata lencana digambar sendiri.
            float cx = x + 26, cy = y + h / 2;
            poly(c, gold ? 0xFFFFF8E1 : 0xFFECEFF1,
                    cx, cy - 13, cx + 11, cy, cx, cy + 13, cx - 11, cy);
            poly(c, gold ? 0xFFFF8F00 : 0xFF90A4AE,
                    cx, cy - 7, cx + 6, cy, cx, cy + 7, cx - 6, cy);
            textFit(c, gold ? "★ EMAS DESA" : "PERAK", x + 46, y + 27,
                    w - 54, 21, gold ? 0xFF4E2A12 : 0xFF37474F, true);
        }

        /** Tabel perbandingan Profil Perak vs Emas Desa (v2.7.0). */
        void drawPremiumPanel(Canvas c) {
            drawPremiumBadge(c, 92, 132, premiumGold);
            textFit(c, premiumGold
                            ? "Profil Emas Desa aktif permanen untuk data ini."
                            : "Kamu memakai Profil Perak (gratis). Emas sekali bayar "
                                    + DevCheat.fmt(Premium.PRICE_TOKEN)
                                    + " token, permanen, tanpa iklan/uang asli.",
                    312, 158, 760, 22, 0xFF5D4037, true);
            float tx = 92, ty = 190, col0 = 330, col1 = 330, col2 = 436;
            roundRect(c, tx, ty, col0 + col1 + col2, 46, 0xFF6D4C41);
            textFit(c, "Manfaat", tx + 18, ty + 31, col0 - 30, 23, 0xFFFFF8E1, true);
            textFit(c, "Profil Perak", tx + col0 + 18, ty + 31, col1 - 30, 23,
                    0xFFECEFF1, true);
            textFit(c, "★ Profil Emas Desa", tx + col0 + col1 + 18, ty + 31,
                    col2 - 30, 23, 0xFFFFD54F, true);
            float ry = ty + 46;
            String[][] rows = Premium.comparisonRows();
            for (int i = 0; i < rows.length; i++) {
                int bg = i % 2 == 0 ? 0xFFFFFBEB : 0xFFF3E5C8;
                roundRect(c, tx, ry, col0 + col1 + col2, 34, bg);
                strokeRound(c, tx, ry, col0 + col1 + col2, 34, 0xFFBCAAA4, 1);
                textFit(c, rows[i][0], tx + 18, ry + 24, col0 - 30, 20,
                        0xFF3E2723, true);
                textFit(c, rows[i][1], tx + col0 + 18, ry + 24, col1 - 30, 20,
                        0xFF455A64, false);
                textFit(c, rows[i][2], tx + col0 + col1 + 18, ry + 24,
                        col2 - 30, 20, 0xFF8D6E00, true);
                ry += 34;
            }
            int today = Team.todayKey();
            if (!premiumGold) {
                button(c, 92, ry + 14, 430, 58,
                        "Beli Emas " + DevCheat.fmt(Premium.PRICE_TOKEN) + " token",
                        "premiumBuy", 0xFFEF6C00);
                textFit(c, "Tokenmu: " + DevCheat.fmt(profile.token),
                        542, ry + 50, 300, 24, 0xFF6A1B9A, true);
            } else {
                button(c, 92, ry + 14, 430, 58,
                        Premium.dailyTokenClaimed(profile, today)
                                ? "Bonus harian sudah diklaim"
                                : "Klaim bonus +" + Premium.DAILY_TOKEN + " token",
                        "premiumDaily", 0xFF2E7D32);
                button(c, 542, ry + 14, 430, 58, "Misi Emas Harian ▶",
                        "missionGoldDaily", 0xFFEF6C00);
            }
        }

        /**
         * Profil v2.6.0 seperti gambar referensi: kiri nama/level/pangkat
         * + bar HP/CP/XP + statistik nyata, tengah Poin Elemen
         * Angin/Api/Petir/Air/Tanah dengan +/-, kanan karakter besar
         * memakai perlengkapan + emas/token.
         */
        void drawProfilePanel(Canvas c) {
            profile.clampVitals();
            profile.sanitizeElemPoints();
            // Kiri: identitas + bar + statistik
            float mx = 84, mw = 380;
            roundRect(c, mx, 140, mw, 504, 0xFFFFFBEB);
            strokeRound(c, mx, 140, mw, 504,
                    premiumGold ? 0xFFFF8F00 : 0xFF90A4AE, premiumGold ? 6 : 3);
            textCenter(c, trimTo(profile.name, 36, mw - 40), mx + mw / 2, 182,
                    36, 0xFF3E2723, true);
            textCenter(c, "Lv." + profile.level + " • " + profile.rankTitle()
                            + " • " + GameData.ELEMENTS[profile.element],
                    mx + mw / 2, 216, 24, 0xFF6D4C41, true);
            drawBar(c, mx + 20, 234, mw - 40, 30, profile.hp, profile.maxHp(),
                    0xFFE53935, "HP " + profile.hp + "/" + profile.maxHp());
            drawBar(c, mx + 20, 272, mw - 40, 28, profile.cp, profile.maxCp(),
                    0xFF1E88E5, "CP " + profile.cp + "/" + profile.maxCp());
            int xpNeed = profile.level >= Profile.MAX_LEVEL ? 1 : profile.xpForNext();
            drawBar(c, mx + 20, 308, mw - 40, 24,
                    profile.level >= Profile.MAX_LEVEL ? xpNeed : profile.xp,
                    xpNeed, 0xFFFF9800,
                    profile.level >= Profile.MAX_LEVEL ? "XP maksimum (Lv.100)"
                            : "XP " + profile.xp + "/" + xpNeed);
            String[][] stats = {
                {"Serang", "" + profile.attack()}, {"Tahan", "" + profile.defense()},
                {"Kelincahan", "" + profile.agility()},
                {"Kritikal", profile.critChance() + "%"},
                {"Hindar", profile.dodgeChance() + "%"},
                {"Pangkat", profile.rankName()},
                {"Misi selesai", profile.missionsCompletedCount() + "/40"},
                {"Arena / PvP", profile.arenaPoints + " poin • "
                        + profile.pvpWins + " menang"},
            };
            float sy = 372;
            for (String[] st : stats) {
                text(c, st[0], mx + 24, sy, 23, 0xFF5D4037, false);
                textFit(c, st[1], mx + mw - 24
                        - measurer(true).width(st[1], 23), sy, 190, 23,
                        0xFF3E2723, true);
                sy += 34;
            }
            // Tengah: Poin Elemen
            float ex = 488, ew = 332;
            roundRect(c, ex, 140, ew, 504, 0xFFFFFBEB);
            strokeRound(c, ex, 140, ew, 504, 0xFF6A1B9A, 3);
            textCenter(c, "Poin Elemen", ex + ew / 2, 182, 30, 0xFF4A148C, true);
            textFitCenter(c, "Poin Tersisa: " + profile.elemPointsLeft()
                            + " (total " + profile.elemPointsTotal() + ")",
                    ex + ew / 2, 216, ew - 24, 23, 0xFFC62828, true);
            textFitCenter(c, "Damage jurus +2%/poin • ketahanan +1%/poin",
                    ex + ew / 2, 244, ew - 24, 17, 0xFF6D4C41, false);
            int[] order = {4, 0, 2, 1, 3}; // Angin Api Petir Air Tanah
            float ey = 262;
            for (int el : order) {
                roundRect(c, ex + 16, ey, ew - 32, 52, 0xFFF3E5C8);
                strokeRound(c, ex + 16, ey, ew - 32, 52, 0xFFC89B5A, 2);
                drawElementIcon(c, ex + 48, ey + 26, 19, el);
                text(c, GameData.ELEMENTS[el], ex + 76, ey + 24, 23,
                        0xFF3E2723, true);
                textFit(c, "+" + profile.elemDamageBonusPercent(el) + "% • tahan "
                                + profile.elemResistPercent(el) + "%",
                        ex + 76, ey + 45, 100, 16, 0xFF6D4C41, false);
                button(c, ex + ew - 148, ey + 5, 42, 42, "−",
                        "elemMinus:" + el, 0xFF6D4C41);
                textCenter(c, "" + profile.elemPoints[el], ex + ew - 84,
                        ey + 35, 26, 0xFFC62828, true);
                button(c, ex + ew - 60, ey + 5, 42, 42, "+",
                        "elemPlus:" + el, 0xFF2E7D32);
                ey += 60;
            }
            button(c, ex + 16, ey + 2, ew - 32, 42,
                    premiumGold ? "Reset Poin (gratis Emas)"
                            : "Reset Poin (" + Profile.ELEM_RESET_COST + " emas)",
                    "elemReset", 0xFF8E2424);
            StringBuilder elems = new StringBuilder("Elemen jurus: ")
                    .append(GameData.ELEMENTS[profile.element]);
            for (int el : profile.extraElements)
                if (el >= 0) elems.append(" + ").append(GameData.ELEMENTS[el]);
            elems.append(" (").append(Premium.maxElements(premiumGold))
                    .append(" elemen ").append(premiumGold ? "Emas" : "Perak")
                    .append(")");
            textFitCenter(c, elems.toString(), ex + ew / 2, ey + 72,
                    ew - 24, 18, 0xFF4A148C, true);
            // Kanan: karakter besar + perlengkapan + saldo
            float gx = 844, gw = 346;
            roundRect(c, gx, 140, gw, 504, 0xFFFFFBEB);
            strokeRound(c, gx, 140, gw, 504, 0xFFC89B5A, 3);
            drawSkyMini(c, gx + 14, 154, gw - 28, 252);
            drawProfileChibi(c, gx + gw / 2, 368, 1.28f, profile, 1, 0,
                    System.currentTimeMillis());
            if (profile.petId >= 0)
                drawPetStage(c, gx + gw - 58, 386, 0.8f, profile.petId,
                        V29.petStage(profile.petLevel),
                        System.currentTimeMillis());
            drawRankBadge(c, gx + gw - 52, 196, 0.72f, profile.rankTier);
            drawPremiumBadge(c, gx + 18, 162, premiumGold);
            addBtn(gx + 18, 162, premiumGold ? 196 : 168, 40, "building:premium");
            for (int slot = 0; slot < 7; slot++) {
                float x = gx + 12 + slot * 47;
                int itemId = slot == 6 ? profile.backItem : profile.equipped[slot];
                GameData.Item it = GameData.item(itemId);
                catalogFrame(c, x, 420, 44, 62,
                        it == null ? 0 : CatalogArt.rarity(it), false);
                if (it != null) drawItemArt(c, x + 22, 446, 0.36f, itemId);
                else textCenter(c, "—", x + 22, 454, 24, 0xFFBCAAA4, true);
                addBtn(x, 420, 44, 62, "building:tas");
            }
            textFitCenter(c, "Perlengkapan + Punggung (ketuk untuk Tas)",
                    gx + gw / 2, 508, gw - 24, 18, 0xFF6D4C41, false);
            textFit(c, "Emas " + DevCheat.fmt(profile.gold), gx + 20, 542, 132,
                    23, 0xFF8D6E00, true);
            textFit(c, "Token " + DevCheat.fmt(profile.token), gx + 20, 580, 132,
                    23, 0xFF6A1B9A, true);
            Clan.Info myClan = Clan.info(profile.clanId);
            button(c, gx + 168, 512, 160, 46,
                    myClan == null ? "Klan Desa" : "Klan: " + myClan.name,
                    "building:klan", 0xFFAD1457);
            button(c, gx + 168, 564, 76, 42, "Jurus", "openLoadout", 0xFF6A1B9A);
            button(c, gx + 252, 564, 76, 42, "Atur", "building:pengaturan",
                    0xFF6D4C41);
            button(c, gx + 14, 600, 160, 38,
                    premiumGold ? "Ganti Nama (gratis)" : "Ganti Nama 500",
                    "renameProfile", 0xFF1565C0);
            button(c, gx + 182, 600, 150, 38, "★ Toko Gaya",
                    "building:gaya", 0xFF6A1B9A);
            // Menu v2.8.0 di bawah panel profil.
            Saga.refreshScratch(profile, Team.todayKey());
            Saga.refreshDailyTask(profile, Team.todayKey());
            button(c, 84, 650, 262, 38,
                    "✦ Talenta" + (profile.talentPath >= 0
                            ? ": " + Saga.TALENTS[profile.talentPath].name : ""),
                    "building:talenta", 0xFF6A1B9A);
            button(c, 356, 650, 262, 38,
                    "🎟 Kartu Gosok (" + profile.scratchCards + ")",
                    "building:gosok", 0xFFEF6C00);
            button(c, 628, 650, 262, 38,
                    "🏆 Prestasi & Tugas Harian", "building:prestasi",
                    0xFF2E7D32);
            button(c, 900, 650, 290, 38,
                    "★ Rumah Berburu Bos", "building:berburu", 0xFFC62828);
        }


        /**
         * Tim Ninja Saya + menu misi gulungan v2.6.0: 2 slot rekan,
         * daftar rekan desa untuk direkrut, dan menu misi Event Khusus /
         * Misi Harian / Latihan Poin / Tingkat S/A/B/C + papan misi lama.
         */
        void drawTeamPanel(Canvas c) {
            profile.sanitizeTeam();
            // Kiri: dua slot tim
            textFit(c, "Rekan ikut bertarung di misi & PvP tim: HP sendiri, "
                            + "menyerang otomatis.",
                    84, 130, 700, 18, 0xFF5D4037, false);
            textFit(c, V29.teamLimitText(profile, Team.todayKey()),
                    84, 662, 700, 19,
                    premiumGold ? 0xFF8D6E00 : 0xFFC62828, true);
            for (int slot = 0; slot < 2; slot++) {
                float x = 84 + slot * 252, y = 144;
                int cid = profile.teamIds[slot];
                Team.Companion comp = Team.companion(cid);
                boolean sel = teamSlotSel == slot;
                roundRect(c, x, y, 240, 192, sel ? 0xFFFFE082 : 0xFFFFFBEB);
                strokeRound(c, x, y, 240, 192, sel ? 0xFFC62828 : 0xFFC89B5A,
                        sel ? 4 : 3);
                textCenter(c, "SLOT REKAN " + (slot + 1), x + 120, y + 28, 20,
                        0xFF6D4C41, true);
                if (comp != null) {
                    drawCompanionChibi(c, comp, x + 120, y + 128, 0.78f);
                    textFitCenter(c, comp.name + " • Lv."
                                    + comp.levelFor(profile.level),
                            x + 120, y + 170, 224, 21, 0xFF3E2723, true);
                    drawElementIcon(c, x + 34, y + 58, 17, comp.element);
                    text(c, GameData.ELEMENTS[comp.element], x + 56, y + 66, 19,
                            0xFF3E2723, true);
                } else {
                    textCenter(c, "— kosong —", x + 120, y + 104, 26,
                            0xFFBCAAA4, true);
                    textCenter(c, "rekrut / pilih rekan di bawah", x + 120,
                            y + 140, 18, 0xFF8D6E63, false);
                }
                addBtn(x, y, 240, 192, "teamSlot:" + slot);
            }
            // Daftar rekan desa
            textFit(c, "Rekan Desa (ketuk untuk detail, rekrut pakai emas):",
                    84, 366, 700, 21, 0xFF4E2A12, true);
            for (int i = 0; i < Team.COMPANIONS.length; i++) {
                Team.Companion comp = Team.COMPANIONS[i];
                float x = 84 + (i % 4) * 128, y = 380 + (i / 4) * 128;
                boolean owned = profile.companionOwned(i);
                boolean inTeam = profile.teamIds[0] == i || profile.teamIds[1] == i;
                catalogFrame(c, x, y, 118, 118,
                        owned ? 2 : 0, selCompanion == i);
                drawCompanionChibi(c, comp, x + 59, y + 62, 0.46f);
                textFitCenter(c, comp.name, x + 59, y + 90, 110, 16,
                        0xFF3E2723, true);
                textFitCenter(c, inTeam ? "Di Tim ✓" : owned ? "Direkrut ✓"
                                : DevCheat.fmt(Premium.companionPrice(profile, comp.id))
                                        + " emas" + (premiumGold ? " EMAS" : ""),
                        x + 59, y + 108, 110, 15,
                        owned ? 0xFF2E7D32 : 0xFF8D6E00, true);
                addBtn(x, y, 118, 118, "selCompanion:" + i);
            }
            // Detail rekan terpilih + aksi
            Team.Companion sel = Team.companion(selCompanion);
            if (sel != null) {
                float dx = 84, dy = 644;
                // (baris aksi di bawah daftar; detail ringkas di kanan slot)
                roundRect(c, 596, 144, 196, 192, 0xFFFFFBEB);
                strokeRound(c, 596, 144, 196, 192, 0xFFC89B5A, 3);
                textCenter(c, trimTo(sel.name, 18, 180), 694, 176, 22,
                        0xFF3E2723, true);
                textCenter(c, GameData.ELEMENTS[sel.element] + " • Lv."
                                + sel.levelFor(profile.level),
                        694, 204, 19, 0xFF6D4C41, true);
                wrapText(c, sel.desc, 610, 224, 168, 16, 0xFF5D4037, 3);
                if (!profile.companionOwned(sel.id)) {
                    button(c, 610, 286, 168, 44,
                            "Rekrut " + DevCheat.fmt(Premium.companionPrice(profile, sel.id))
                                    + (premiumGold ? " EMAS" : ""),
                            "recruit:" + sel.id, 0xFF2E7D32);
                } else if (profile.teamIds[teamSlotSel] == sel.id) {
                    button(c, 610, 286, 168, 44, "Lepas dari Slot",
                            "teamClear", 0xFF8E2424);
                } else {
                    button(c, 610, 286, 168, 44,
                            "Masuk Slot " + (teamSlotSel + 1),
                            "teamSet:" + sel.id, 0xFF2E7D32);
                }
            }
            // Kanan: menu misi gulungan
            float mx = 820, mw = 370;
            roundRect(c, mx, 140, mw, 504, 0xFFFFF3D6);
            strokeRound(c, mx, 140, mw, 504, 0xFF8D5A2B, 4);
            roundRect(c, mx + 10, 150, mw - 20, 44, 0xFF8D5A2B);
            textCenter(c, "MENU MISI", mx + mw / 2, 182, 28, 0xFFFFF8E1, true);
            int today = Team.todayKey();
            boolean claimed = Team.dailyClaimed(profile, today);
            String[][] menu = {
                {"★ Event Khusus", Event.NAME, "building:event"},
                {"★ Misi Emas Harian", premiumGold
                        ? (Premium.goldMissionClaimed(profile, today)
                                ? "Hadiah Emas sudah klaim hari ini"
                                : "Hadiah khusus Emas: " + Premium.goldMissionToken() + " token")
                        : "Khusus Profil Emas Desa", "missionGoldDaily"},
                {"Misi Harian", Team.dailyTaskName(today)
                        + (claimed ? " • hadiah sudah klaim" : " • hadiah "
                                + DevCheat.fmt(Team.dailyGold(profile.level))
                                + " emas + " + Team.dailyToken() + " token"),
                        "missionDaily"},
                {"Latihan Poin", "Menang = +1 poin elemen bonus ("
                        + profile.elemBonusPoints + "/"
                        + Team.TRAINING_BONUS_CAP + ")", "missionTraining"},
                {"Misi Tingkat S", "3 musuh kuat • hadiah terbesar",
                        "missionTier:3"},
                {"Misi Tingkat A", "2 musuh di atas levelmu", "missionTier:2"},
                {"Misi Tingkat B", "2 musuh selevel", "missionTier:1"},
                {"Misi Tingkat C", "1 musuh ringan", "missionTier:0"},
                {"Papan Misi & Ujian", "40 misi daerah + ujian pangkat",
                        "building:misi"},
            };
            float my = 206;
            for (String[] row : menu) {
                roundRect(c, mx + 16, my, mw - 32, 46, 0xFFFFFBEB);
                strokeRound(c, mx + 16, my, mw - 32, 46, 0xFFC89B5A, 2);
                textFit(c, row[0], mx + 32, my + 21, mw - 64, 21, 0xFF3E2723, true);
                textFit(c, row[1], mx + 32, my + 40, mw - 64, 15,
                        0xFF6D4C41, false);
                addBtn(mx + 16, my, mw - 32, 46, row[2]);
                my += 50;
            }
        }

        /** Gambar rekan desa memakai perakit karakter 1 bitmap yang sama. */
        void drawCompanionChibi(Canvas c, Team.Companion comp, float cx,
                                float groundY, float scale) {
            Battle.Fighter f = Team.fighterFor(profile, comp.id);
            drawChibiGear(c, cx, groundY, scale, comp.gender, comp.hairColor,
                    comp.outfitColor, comp.headbandColor, 1, false,
                    System.currentTimeMillis(), comp.element, 0, f.gear);
        }

        void drawSkyMini(Canvas c, float x, float y, float w, float h) {
            for (int i = 0; i < 8; i++) {
                paint.setColor(blend(0xFF7E57C2, 0xFFFFB74D, i / 7f));
                c.drawRect(x, y + h * i / 8f, x + w, y + h * (i + 1) / 8f + 1, paint);
            }
            circle(c, x + w - 52, y + 48, 28, 0xFFFFD54F);
            poly(c, 0xFF46538A, x, y + h - 70, x + w * 0.4f, y + 90, x + w * 0.75f, y + h - 70);
            paint.setColor(0xFF6E8C40);
            c.drawRect(x, y + h - 70, x + w, y + h, paint);
            drawTree(c, x + 42, y + h - 52, 0.62f, 0xFFF48FB1);
            drawTree(c, x + w - 36, y + h - 48, 0.55f, 0xFF2E6B34);
            strokeRound(c, x, y, w, h, 0xFFC89B5A, 3);
        }

        /** Klan detail: fasilitas bergambar di atas, daftar tugas/anggota di bawah. */
        void drawClanPanel(Canvas c) {
            Clan.Info mine = Clan.info(profile.clanId);
            if (mine == null) { drawRowList(c, panelRows(), 140, 504); return; }
            // Kepala klan + fasilitas
            roundRect(c, 84, 140, 1106, 176, 0xFFFFFBEB);
            strokeRound(c, 84, 140, 1106, 176, mine.color, 4);
            circle(c, 156, 214, 52, mine.color);
            drawGlyph(c, 156, 214, 34, mine.emblemElement, 0xFFFFFFFF);
            text(c, mine.name, 228, 196, 36, 0xFF3E2723, true);
            text(c, "Pemimpin " + mine.leader + " • Peringkat " + Clan.rank(profile, mine.id)
                            + " • Poin " + DevCheat.fmt(Clan.points(profile, mine.id))
                            + " • Kontribusimu " + DevCheat.fmt(profile.clanContribution),
                    228, 232, 24, 0xFF6D4C41, false);
            text(c, "“" + mine.motto + "”  •  " + Clan.benefitText(profile),
                    228, 264, 23, 0xFF5D4037, false);
            for (int i = 0; i < 4; i++) {
                float fx = 228 + i * 238;
                int lv = profile.clanFacilities[i];
                roundRect(c, fx, 278, 226, 30, 0xFFF3E5C8);
                strokeRound(c, fx, 278, 226, 30, 0xFFC89B5A, 2);
                drawFacilityIcon(c, fx + 20, 293, i);
                text(c, Saga.FACILITIES[i] + " Lv." + lv, fx + 40, 301,
                        19, 0xFF4E2A12, true);
            }
            drawRowList(c, panelRows(), 328, 316);
        }

        void drawFacilityIcon(Canvas c, float x, float y, int idx) {
            switch (idx) {
                case 0: // Dapur: mangkuk ramen
                    oval(c, x, y + 4, 15, 9, 0xFFC62828);
                    oval(c, x, y, 15, 7, 0xFFFFECB3);
                    line(c, x + 4, y - 12, x + 14, y - 2, 0xFF6D4C41, 3);
                    break;
                case 1: // Pemandian: bak + uap
                    roundRect(c, x - 15, y - 2, 30, 14, 0xFF8D5A2B);
                    oval(c, x, y - 3, 15, 6, 0xFF81D4FA);
                    textCenter(c, "♨", x, y - 10, 20, 0xFF29B6F6, true);
                    break;
                case 2: // Aula latihan: target
                    circle(c, x, y, 13, 0xFFFFFFFF);
                    circle(c, x, y, 9, 0xFFC62828);
                    circle(c, x, y, 4, 0xFFFFFFFF);
                    break;
                default: // Perpustakaan: buku
                    poly(c, 0xFF1565C0, x - 14, y - 11, x, y - 6, x, y + 12, x - 14, y + 7);
                    poly(c, 0xFF42A5F5, x + 14, y - 11, x, y - 6, x, y + 12, x + 14, y + 7);
            }
        }

        /** Daftar baris bergulir (dipakai panel non-katalog & klan). */
        void drawRowList(Canvas c, java.util.List<Row> rows, float top, float viewH) {
            float rowH = 86;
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
                textFit(c, r.title, tx, y + 36, 770, 30,
                        r.dim ? 0xFF8D6E63 : 0xFF3E2723, true);
                textFit(c, r.sub, tx, y + 68, 770, 24, 0xFF6D4C41, false);
                if (!r.right.isEmpty())
                    textFitCenter(c, r.right, 1064, y + rowH / 2 + 10, 196, 26,
                            r.dim ? 0xFF8D6E63 : 0xFF2E7D32, true);
                if (r.action != null && !r.action.isEmpty())
                    addBtn(84, Math.max(top, y + 5), 1090,
                            Math.min(rowH - 10, top + viewH - Math.max(top, y + 5)), r.action);
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 1184, top + 10, 44, 90, "▲", "scrollUp", 0xFF6D4C41);
                button(c, 1184, top + viewH - 100, 44, 90, "▼", "scrollDown", 0xFF6D4C41);
                textCenter(c, "geser untuk menggulir", 640, top + viewH + 32, 22, 0xFF6D4C41, false);
            }
        }


        /** Lencana pangkat orisinal: perisai + bintang bertingkat + nama. */
        void drawRankBadge(Canvas c, float cx, float cy, float s, int rankTier) {
            int[] cols = {0xFF8D6E63, 0xFF2E7D32, 0xFF1565C0, 0xFF263238, 0xFFFFC107};
            int col = cols[Math.max(0, Math.min(4, rankTier))];
            poly(c, col, cx, cy - 44 * s, cx + 36 * s, cy - 28 * s, cx + 30 * s, cy + 22 * s,
                    cx, cy + 46 * s, cx - 30 * s, cy + 22 * s, cx - 36 * s, cy - 28 * s);
            poly(c, 0xFFFFF3D6, cx, cy - 34 * s, cx + 27 * s, cy - 21 * s, cx + 22 * s, cy + 17 * s,
                    cx, cy + 35 * s, cx - 22 * s, cy + 17 * s, cx - 27 * s, cy - 21 * s);
            textCenter(c, rankTier >= 4 ? "👑" : "🏅", cx, cy + 2 * s, 30 * s, col, true);
            for (int i = 0; i <= rankTier; i++)
                textCenter(c, "★", cx + (i - rankTier / 2f) * 17 * s, cy + 30 * s,
                        15 * s, 0xFFF9A825, true);
            textCenter(c, Profile.RANKS[Math.max(0, Math.min(4, rankTier))],
                    cx, cy + 66 * s, 24 * s, 0xFF4E2A12, true);
        }

        /** Layar pilihan Easy/Hard sebelum misi/ujian, lengkap dengan hadiah bergambar. */
        void drawModeChoice(Canvas c) {
            boolean isExam = pendingExam >= 0;
            Exam.Def d = isExam ? Exam.def(pendingExam) : null;
            GameData.Mission m = !isExam && pendingMissionId >= 0
                    ? GameData.MISSIONS.get(pendingMissionId) : null;
            if (d == null && m == null) { panel = "misi"; return; }
            int eff = isExam ? Exam.bossLevel(profile, d.index)
                    : Exam.effectiveMissionLevel(profile, m);
            // Kepala: musuh + keterangan
            if (isExam) {
                drawRankBadge(c, 170, 238, 1.15f, d.index + 1);
                Battle.Fighter boss = Battle.enemyForExam(d.index, Exam.EASY, profile.level);
                drawChibiGear(c, 330, 292, 0.95f, boss.gender, boss.hairColor,
                        boss.outfitColor, boss.headbandColor, -1, false,
                        System.currentTimeMillis(), boss.element, 0, boss.gear);
                textFit(c, "Ujian " + d.rank + " — " + d.bossName, 440, 196, 720, 38, 0xFF3E2723, true);
                wrapText(c, d.bossTitle + " • Boss Lv." + eff
                                + " (rekomendasi Lv." + d.recommendedLevel + ")"
                                + (profile.rankTier > d.index
                                        ? ". Sudah lulus; main lagi untuk hadiah mode lain."
                                        : ". Lulus ujian ini menaikkan pangkat ke "
                                                + d.rank + ". Levelmu tidak menentukan pangkat. "
                                                + "Kalah boleh coba lagi."),
                        440, 238, 720, 26, 0xFF5D4037, 3);
            } else {
                drawEnemy(c, 220, 292, 1.0f, m.id, m.enemyElement, m.boss, false,
                        System.currentTimeMillis());
                textFit(c, m.name + " — " + m.enemy, 360, 196, 800, 38, 0xFF3E2723, true);
                wrapText(c, m.area + " • Musuh Lv." + eff
                                + (eff != m.level ? " (berskala mengikuti levelmu)" : "")
                                + ". " + m.desc,
                        360, 238, 800, 26, 0xFF5D4037, 3);
            }
            textFit(c, "Lv." + profile.level + " • Pangkatmu: " + profile.rankName()
                            + (profile.rankTier < 4 ? " • " + profile.nextRankMessage() : ""),
                    92, 356, 1096, 27, 0xFF6A1B9A, true);
            // Dua kartu mode
            for (int diff = 0; diff <= 1; diff++) {
                float x = diff == 0 ? 92 : 660;
                boolean hard = diff == Exam.HARD;
                roundRect(c, x, 376, 528, 216, hard ? 0xFFFFE0B2 : 0xFFE8F5E9);
                strokeRound(c, x, 376, 528, 216, hard ? 0xFFC62828 : 0xFF2E7D32, 4);
                textCenter(c, hard ? "🔥 HARD (Susah)" : "🍃 EASY (Mudah)",
                        x + 264, 420, 36, hard ? 0xFFB71C1C : 0xFF2E7D32, true);
                textCenter(c, hard ? "Musuh jauh lebih kuat" : "Musuh lebih lemah",
                        x + 264, 452, 25, 0xFF5D4037, false);
                String reward = isExam ? Exam.examRewardText(profile, d.index, diff)
                        : Exam.missionRewardText(m, diff, eff);
                wrapText(c, "Hadiah: " + reward, x + 28, 484, 472, 22, 0xFF3E2723, 3);
                // Gambar hadiah eksklusif mode ini
                if (isExam) {
                    if (hard) {
                        drawItemArt(c, x + 90, 548, 0.55f, d.hardClothesId);
                        drawSkillIcon(c, x + 190, 540, 30, GameData.skill(d.hardSkillId));
                        drawItemArt(c, x + 290, 548, 0.55f, d.hardAmuletId);
                    } else {
                        drawItemArt(c, x + 110, 548, 0.6f, d.easyWeaponId);
                    }
                } else {
                    int tier = Exam.missionTier(eff);
                    drawItemArt(c, x + 110, 548, 0.6f, hard
                            ? Exam.MISSION_HARD_CLOTHES[tier]
                            : Exam.MISSION_EASY_WEAPONS[tier]);
                    if (hard && m.boss)
                        drawSkillIcon(c, x + 220, 540, 30,
                                GameData.skill(Exam.MISSION_HARD_SKILLS[0]));
                }
                button(c, x + 330, 508, 170, 62, hard ? "Mulai Hard ▶" : "Mulai Easy ▶",
                        "startMode:" + diff, hard ? 0xFFC62828 : 0xFF2E7D32);
            }
            button(c, 92, 612, 220, 58, "◀ Kembali", "backMisi", 0xFF6D4C41);
            button(c, 328, 612, 250, 58, "⚔ Atur Jurus (" + profile.loadoutCount() + "/6)",
                    "openLoadout", 0xFF6A1B9A);
            textFit(c, "Hadiah eksklusif hanya sekali per mode; lulus Easy tetap bisa mengambil hadiah Hard.",
                    600, 650, 588, 22, 0xFF6D4C41, false);
        }

        void drawPanel(Canvas c) {
            drawStaticLayer(c, "panel", lc -> {
                drawSkyFestival(lc, false);
                parchment(lc, 50, 36, 1180, 648);
            });
            text(c, trimTo(panelTitle(), 42, 540), 92, 104, 42, 0xFF4E2A12, true);
            String headerGold = "Emas " + hud.gold(profile.gold);
            String headerToken = "Token " + hud.token(profile.token) + " • Lv." + profile.level
                    + " " + profile.rankName();
            TextFit.Fitted hg = textFitCache.fit(headerGold, 380, 24, 15, true, measurer(true));
            text(c, hg.text, 1044 - textWidth(hg.text, hg.size) - 8, 84,
                    hg.size, 0xFF6D4C41, true);
            TextFit.Fitted ht = textFitCache.fit(headerToken, 380, 24, 15, true, measurer(true));
            text(c, ht.text, 1044 - textWidth(ht.text, ht.size) - 8, 114,
                    ht.size, 0xFF6D4C41, true);
            button(c, 1060, 58, 140, 58, "✕ Tutup", "toVillage", 0xFF8E2424);

            if (panel.equals("jurus")) { drawSkillDetail(c); return; }
            if (panel.equals("toko") || panel.equals("tas")) { drawItemCatalog(c); return; }
            if (panel.equals("akademi")) { drawSkillCatalog(c); return; }
            if (panel.equals("tim")) { drawTeamPanel(c); return; }
            if (panel.equals("aturjurus")) { drawLoadoutPanel(c); return; }
            if (panel.equals("event")) { drawEventPanel(c); return; }
            if (panel.equals("hewan")) { drawPetCatalog(c); return; }
            if (panel.equals("gaya")) { drawStylePanel(c); return; }
            if (panel.equals("markas")) { drawProfilePanel(c); return; }
            if (panel.equals("klan")) { drawClanPanel(c); return; }
            if (panel.equals("mode")) { drawModeChoice(c); return; }
            if (panel.equals("premium")) { drawPremiumPanel(c); return; }

            // Baris panel dibangun sekali, bukan tiap frame gulir;
            // Pengaturan dikecualikan agar Info Performa segar.
            List<Row> rows;
            if (!panel.equals("pengaturan") && rowsCache != null
                    && rowsCachePanel.equals(panel)) {
                rows = rowsCache;
            } else {
                rows = panelRows();
                if (!panel.equals("pengaturan")) {
                    rowsCache = rows;
                    rowsCachePanel = panel;
                }
            }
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
                textFit(c, r.title, tx, y + 36, 770, 30, r.dim ? 0xFF8D6E63 : 0xFF3E2723, true);
                textFit(c, r.sub, tx, y + 68, 770, 24, 0xFF6D4C41, false);
                if (!r.right.isEmpty())
                    textFitCenter(c, r.right, 1064, y + rowH / 2 + 10, 196, 26,
                            r.dim ? 0xFF8D6E63 : 0xFF2E7D32, true);
                if (r.action != null && !r.action.isEmpty())
                    addBtn(84, Math.max(top, y + 5), 1090,
                            Math.min(rowH - 10, top + viewH - Math.max(top, y + 5)), r.action);
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 1184, 150, 44, 90, "▲", "scrollUp", 0xFF6D4C41);
                button(c, 1184, 540, 44, 90, "▼", "scrollDown", 0xFF6D4C41);
                textCenter(c, "geser untuk menggulir", 640, 676, 22, 0xFF6D4C41, false);
            }
        }

        String trimTo(String s, float size, float maxW) {
            return textFitCache.fit(s, maxW, size, size, true, measurer(true)).text;
        }

        void drawSkillDetail(Canvas c) {
            GameData.Skill s = GameData.skill(panelArg);
            if (s == null) { panel = "akademi"; return; }
            int lv = profile.skillLevel(s.id);
            // Kiri: gambar besar / panggung pratinjau animasi
            if (previewKind == 0 && previewId == s.id) {
                drawPreviewStage(c, 84, 140, 560, 330);
            } else {
                catalogFrame(c, 84, 140, 560, 330,
                        s.event ? 3 : Math.min(3, Art.skillTier(s.id)), false);
                drawSkillArt(c, 364, 300, 2.0f, s.id);
            }
            textCenter(c, "Animasi: " + CatalogArt.skillAnimName(s.id), 364, 512,
                    27, 0xFF6A1B9A, true);
            drawProfileChibi(c, 150, 610, 0.72f, profile, 1, 0, System.currentTimeMillis());
            wrapText(c, "Ketuk Pratinjau untuk melihat animasi jurus ini berputar di panggung, "
                    + "atau Latihan Efek untuk mencobanya melawan boneka latihan.",
                    210, 566, 430, 23, 0xFF5D4037, 3);
            // Kanan: data jurus
            float x = 690;
            text(c, s.name, x, 196, 44, 0xFF3E2723, true);
            text(c, (s.event ? Event.def(s.id).focus
                            : s.element >= 0 ? "Elemen " + GameData.ELEMENTS[s.element]
                            : "Jurus umum")
                    + " • Level " + lv + "/10"
                    + (s.event ? " • Hanya token" : " • Syarat Lv." + s.unlockLevel),
                    x, 238, 27, 0xFF6D4C41, false);
            String type = s.type == GameData.SKILL_DAMAGE ? "Serangan"
                    : s.type == GameData.SKILL_HEAL ? "Penyembuh"
                    : s.type == GameData.SKILL_SHIELD ? "Perisai"
                    : s.type == GameData.SKILL_PASSIVE ? "Pasif" : "Efek";
            String[][] rows = {
                {"Jenis", s.event ? Event.def(s.id).focus : type},
                {"Biaya chakra", s.cpCost + " CP"
                        + (s.natureCost > 0 ? " + Alam " + s.natureCost : "")},
                {"Waktu tunggu", s.cooldown + " giliran"},
                {"Kekuatan", "" + (s.event
                        ? Event.scaledPower(s.id, Math.max(1, lv)) : s.power)},
                {"Partikel animasi", CatalogArt.skillParticleCount(s.id) + " butir"},
            };
            float ry = 286;
            for (String[] r : rows) {
                text(c, r[0], x, ry, 27, 0xFF5D4037, false);
                text(c, r[1], x + 500 - textWidth(r[1], 27), ry, 27, 0xFF3E2723, true);
                ry += 42;
            }
            wrapText(c, s.event ? Event.effectText(s.id, Math.max(1, lv))
                            + (lv > 0 && lv < 10 ? " Berikutnya: "
                                    + Event.effectText(s.id, lv + 1) : "")
                            : s.desc,
                    x, ry + 12, 500, s.event ? 22 : 26, 0xFF5D4037, s.event ? 5 : 3);
            String cost = s.event
                    ? lv == 0 ? "Beli di event: "
                            + DevCheat.fmt(Event.def(s.id).buyToken) + " token"
                    : lv >= 5 ? "Dimiliki Lv.10 — maksimum"
                    : "Upgrade Akademi: "
                            + DevCheat.fmt(Event.upgradeCostToken(s.id, lv)) + " token"
                    : s.exclusive
                    ? "Jurus eksklusif: hanya dari hadiah ujian/misi Hard"
                    : lv >= 10 ? "Sudah level maksimum"
                    : lv == 0 ? "Belajar: " + profile.learnCostGold(s) + " emas"
                    : "Tingkatkan: " + profile.upgradeCostGold(s) + " emas";
            text(c, cost, x, 596, 28, 0xFF2E7D32, true);
            button(c, x, 616, 156, 56,
                    s.event ? (lv == 0 ? "Ke Event" : "Upgrade Token")
                            : s.exclusive ? "Eksklusif ★"
                            : lv == 0 ? "Pelajari" : "Tingkatkan",
                    s.event && lv > 0 ? "eventUpgrade"
                            : s.event ? "building:event" : "learnSkill",
                    s.event || s.exclusive ? 0xFF6A1B9A : 0xFF2E7D32);
            button(c, x + 166, 616, 110, 56, "▶ Pratinjau",
                    "previewSkillAnim:" + s.id, 0xFF6A1B9A);
            button(c, x + 286, 616, 104, 56, "Latihan", "previewSkill", 0xFF1565C0);
            if (lv > 0 && s.type != GameData.SKILL_PASSIVE
                    && !profile.loadoutContains(s.id)
                    && profile.firstEmptyLoadoutSlot() >= 0) {
                button(c, x + 400, 616, 100, 56, "Pasang ke Pertarungan",
                        "loadoutEquipSkill:" + s.id, 0xFF2E7D32);
            } else if (lv > 0 && profile.loadoutContains(s.id)) {
                button(c, x + 400, 616, 100, 56,
                        "Di Slot " + (profile.loadoutSlotOf(s.id) + 1) + " ✓",
                        "openLoadout", 0xFF2E7D32);
            }
        }

        void drawPvp(Canvas c) {
            drawStaticLayer(c, "pvp", lc -> {
                drawSkyFestival(lc, true);
                parchment(lc, 110, 36, 1060, 648);
            });
            textCenter(c, "PvP WiFi & Bluetooth", 640, 96, 42,
                    0xFF4E2A12, true);
            // Pemilih mode tim: host menentukan, tamu mengikuti host.
            int shownMode = session != null && !iAmHost
                    ? session.teamMode() : pvpTeamMode;
            for (int i = 0; i < 3; i++) {
                int mode = i + 1;
                button(c, 400 + i * 170, 112, 160, 50,
                        V29.teamModeName(mode)
                                + (mode > 1 ? " tim" : " duel"),
                        "pvpMode:" + mode,
                        shownMode == mode ? 0xFFC62828 : 0xFF6D4C41);
            }
            textFitCenter(c, shownMode > 1
                            ? "Tiap pemain + " + (shownMode - 1)
                                    + " rekan AI timnya. Pemain utama tumbang = tim kalah. "
                                    + "Ketuk pelat rekan lawan untuk target."
                            : "Duel 1 lawan 1. Mode tim perlu lawan v2.9.0.",
                    640, 188, 980, 21, 0xFF5D4037, true);
            wrapText(c, pvpStatus, 170, 216, 940, 24, 0xFF5D4037, 3);
            if (session == null) {
                button(c, 170, 292, 300, 66, "Buat Ruang WiFi",
                        "pvpHost", 0xFF2E7D32);
                button(c, 490, 292, 300, 66,
                        searching ? "Mencari…" : "Cari Ruang WiFi",
                        "pvpSearch", 0xFF1565C0);
                button(c, 810, 292, 300, 66, "Gabung IP Manual",
                        "pvpManual", 0xFF6A1B9A);
                button(c, 170, 372, 300, 66, "Buat Ruang Bluetooth",
                        "btHost", 0xFF00838F);
                button(c, 490, 372, 300, 66, "Cari Perangkat BT",
                        "btSearch", 0xFF00838F);
                button(c, 810, 372, 300, 66, "HP Terlihat (BT)",
                        "btVisible", 0xFF00695C);
                float y = 456;
                if (btMode) {
                    if (btDevices.isEmpty())
                        textFitCenter(c, "Belum ada perangkat Bluetooth. "
                                        + "Nyalakan Bluetooth, izinkan perangkat "
                                        + "terdekat, lalu cari lagi.",
                                640, y + 34, 940, 22, 0xFFB71C1C, true);
                    for (int i = 0; i < Math.min(2, btDevices.size()); i++) {
                        BtPvp.DeviceInfo d = btDevices.get(i);
                        button(c, 290, y, 700, 54,
                                (d.paired ? "Berpasangan: " : "Ditemukan: ")
                                        + d.name + " (" + d.address + ")",
                                "btJoin:" + i, 0xFF00838F);
                        y += 62;
                    }
                } else {
                    for (int i = 0; i < Math.min(2, rooms.size()); i++) {
                        Lan.Room r = rooms.get(i);
                        button(c, 290, y, 700, 54,
                                "Ruangan " + r.hostName + " (" + r.ip + ")",
                                "joinRoom:" + i, 0xFFEF6C00);
                        y += 62;
                    }
                }
            } else {
                if (iAmHost && !pvpCode.isEmpty())
                    textCenter(c, "Kode ruangan: " + pvpCode, 640, 330, 50,
                            0xFFC62828, true);
                textFitCenter(c, foeName.isEmpty()
                                ? (btMode ? "Menunggu lawan Bluetooth masuk…"
                                        : "Menunggu lawan masuk…")
                                : "Lawan: " + foeName
                                        + (session.peerSupportsV29()
                                                ? " (v2.9.0)"
                                                : " (versi lama: fitur v2.9.0 terkunci)"),
                        640, 386, 980, 30, 0xFF3E2723, true);
                boolean myReady = iAmHost ? hostReady : guestReady;
                boolean foeReady = iAmHost ? guestReady : hostReady;
                textCenter(c, "Kamu: " + (myReady ? "SIAP ✓" : "belum siap")
                                + "   •   Lawan: "
                                + (foeReady ? "SIAP ✓" : "belum siap"),
                        640, 432, 30, 0xFF6D4C41, true);
                button(c, 460, 460, 360, 76,
                        myReady ? "Menunggu lawan…" : "SIAP!", "pvpReady",
                        myReady ? 0xFF8D6E63 : 0xFF2E7D32);
            }
            button(c, 170, 580, 200, 62, "Batal", "pvpCancel", 0xFF8E2424);
            button(c, 390, 580, 280, 62,
                    "⚔ Atur Jurus (" + profile.loadoutCount() + "/8)",
                    "openLoadout", 0xFF6A1B9A);
            if (session != null)
                button(c, 690, 580, 200, 62,
                        "Chat" + (chatUnread > 0 ? " (" + chatUnread + ")" : ""),
                        "chatToggle", 0xFF1565C0);
            drawChatOverlay(c);
            textFit(c, "Tanpa internet.", 950, 620, 170, 21,
                    0xFF6D4C41, false);
        }


        /**
         * Latar pertarungan berlapis per daerah misi (v2.3.0): siluet khas
         * daerah di belakang petarung + partikel daun/salju/abu/bara.
         * Arena/PvP/latihan memakai festival; ujian memakai tema elemen.
         */
        /** Latar statis pertarungan: SATU latar saja (dulu festival +
         *  latar daerah digambar bertumpuk dua-duanya layar penuh). */
        void drawBattleStatic(Canvas c) {
            int area = battleMode == 0 && curMission != null ? curMission.id / 5 : -1;
            if (area < 0) { drawSkyFestival(c, true); return; }
            drawBattleBackdrop(c, true);
        }

        /** Hanya partikel daerah (latar sudah di lapisan statis). */
        void drawBattleParticlesOnly(Canvas c) {
            if (GraphicsQuality.particleCount(26, graphicsQuality) == 0) return;
            // Gambar partikel saja: latar raster dilewati karena
            // drawBattleBackdrop menggambarnya lagi; jadi partikel
            // digambar langsung di sini dengan rumus yang sama.
            long t = System.currentTimeMillis();
            int area = battleMode == 0 && curMission != null ? curMission.id / 5 : -1;
            if (area < 0) return;
            for (int i = 0; i < GraphicsQuality.particleCount(26, graphicsQuality); i++) {
                float px = (i * 149 + t / (area == 5 ? 26 : 15)) % 1300 - 10;
                float py = 200 + (i * 53 + t / (area == 5 ? 34 : 22)) % 400;
                switch (area) {
                    case 1: case 6:
                        oval(c, px, py, 8, 5, area == 1 ? 0xCC66BB6A : 0xCCF8BBD0);
                        break;
                    case 5: circle(c, px, py, 4, 0xEEFFFFFF); break;
                    case 3: circle(c, px, py, 3, 0xAAFFD54F); break;
                    case 7:
                        circle(c, px, py, 3.6f, i % 2 == 0 ? 0xCCFF7043 : 0xCCFFD54F);
                        break;
                    default: oval(c, px, py, 7, 4.5f, 0xCCF8BBD0);
                }
            }
        }

        void drawBattleBackdrop(Canvas c, boolean staticOnly) {
            long t = System.currentTimeMillis();
            int area = battleMode == 0 && curMission != null ? curMission.id / 5 : -1;
            if (area < 0) return; // festival arena sudah berlapis
            boolean rasterArea = drawBmp(c, AssetCatalog.background("" + area), 0, 0, DW, DH);
            if (!rasterArea) switch (area) {
                case 1: // Hutan Bambu: rumpun bambu beruas
                    for (int i = 0; i < 12; i++) {
                        float bx = 40 + i * 108 + (i % 3) * 18;
                        line(c, bx, 560, bx + 8, 250, i % 2 == 0 ? 0xFF2E7D32 : 0xFF43A047, 13);
                        for (int r = 0; r < 4; r++)
                            line(c, bx - 8, 500 - r * 62, bx + 16, 500 - r * 62, 0xFF1B5E20, 5);
                        poly(c, 0xFF66BB6A, bx + 6, 268, bx + 52, 240, bx + 14, 292);
                        poly(c, 0xFF43A047, bx + 4, 330, bx - 40, 306, bx - 2, 352);
                    }
                    break;
                case 2: // Sungai Jernih: aliran + batu + riak
                    poly(c, 0xFF29B6F6, 0, 520, 420, 470, 900, 520, 1280, 480, 1280, 620, 0, 620);
                    poly(c, 0xFF81D4FA, 0, 545, 460, 500, 920, 545, 1280, 510, 1280, 560, 0, 575);
                    for (int i = 0; i < 9; i++) {
                        float rx = 90 + i * 140 + (t / 18 + i * 30) % 46;
                        oval(c, rx, 540 + (i % 3) * 26, 34, 8, 0xAAFFFFFF);
                        oval(c, 120 + i * 135, 500 + (i % 2) * 18, 30, 15, 0xFF78909C);
                    }
                    break;
                case 3: // Gua Batu: stalaktit + kristal bercahaya
                    for (int i = 0; i < 10; i++) {
                        float sx = 30 + i * 132;
                        poly(c, 0xFF455A64, sx, 150, sx + 34, 150, sx + 17, 250 + (i % 3) * 44);
                        poly(c, 0xFF607D8B, sx + 6, 150, sx + 20, 150, sx + 17, 232 + (i % 3) * 44);
                    }
                    for (int i = 0; i < 7; i++) {
                        float kx = 110 + i * 175;
                        poly(c, 0xFFB3E5FC, kx, 560, kx + 20, 478, kx + 42, 560);
                        poly(c, 0xFFE1F5FE, kx + 20, 478, kx + 42, 560, kx + 22, 560);
                        circle(c, kx + 20, 500, 22, 0x3381D4FA);
                    }
                    break;
                case 4: // Pasar Malam: kios + lentera gantung
                    for (int i = 0; i < 4; i++) {
                        float sx = 130 + i * 330;
                        drawStall(c, sx, 520, new int[]{0xFFC62828, 0xFF1565C0,
                                0xFF2E7D32, 0xFF6A1B9A}[i]);
                    }
                    drawLanternString(c, 300);
                    break;
                case 5: // Gunung Kabut: punggung bersalju + kabut bergeser
                    poly(c, 0xFF546E7A, -60, 560, 300, 300, 660, 560);
                    poly(c, 0xFFECEFF1, 248, 348, 300, 300, 354, 350, 326, 338, 300, 362, 274, 336);
                    poly(c, 0xFF455A64, 620, 560, 980, 280, 1340, 560);
                    poly(c, 0xFFECEFF1, 922, 332, 980, 280, 1040, 334, 1008, 320, 980, 346, 950, 318);
                    for (int i = 0; i < 6; i++) {
                        float fx = (i * 260 + t / 24) % 1400 - 80;
                        oval(c, fx, 452 + (i % 3) * 42, 150, 30, 0x55ECEFF1);
                    }
                    break;
                case 6: // Danau Cermin: danau + teratai + pantulan bulan
                    poly(c, 0xFF4FC3F7, 0, 500, 1280, 470, 1280, 640, 0, 640);
                    poly(c, 0xFFB3E5FC, 0, 530, 1280, 505, 1280, 545, 0, 565);
                    oval(c, 1085, 560, 52, 12, 0x99FFF8E1);
                    for (int i = 0; i < 8; i++) {
                        float lx = 100 + i * 155, ly = 545 + (i % 3) * 30;
                        oval(c, lx, ly, 30, 11, 0xFF43A047);
                        if (i % 2 == 0) circle(c, lx + 8, ly - 8, 8, 0xFFF48FB1);
                    }
                    break;
                case 7: // Gerbang Terakhir: gerbang raksasa + obor
                    roundRect(c, 520, 250, 34, 300, 0xFF8E2424);
                    roundRect(c, 726, 250, 34, 300, 0xFF8E2424);
                    roundRect(c, 470, 214, 340, 40, 0xFFB23A3A);
                    roundRect(c, 500, 300, 280, 28, 0xFF8E2424);
                    poly(c, 0xFF6D1B1B, 450, 218, 640, 168, 830, 218, 790, 238, 490, 238);
                    drawGlyph(c, 640, 234, 17, 4, 0xFFFFD54F);
                    drawLantern(c, 470, 380);
                    drawLantern(c, 810, 380);
                    break;
                default: // Akademi Desa: papan latihan + target
                    for (int i = 0; i < 3; i++) {
                        float tx = 180 + i * 460;
                        line(c, tx, 560, tx, 420, 0xFF8D5A2B, 12);
                        circle(c, tx, 396, 42, 0xFFFFFFFF);
                        circle(c, tx, 396, 30, 0xFFC62828);
                        circle(c, tx, 396, 17, 0xFFFFFFFF);
                        circle(c, tx, 396, 8, 0xFFC62828);
                    }
            }
            if (staticOnly) return;
            // Partikel daerah: daun / salju / abu / bara / kelopak
            for (int i = 0; i < GraphicsQuality.particleCount(26, graphicsQuality); i++) {
                float px = (i * 149 + t / (area == 5 ? 26 : 15)) % 1300 - 10;
                float py = 200 + (i * 53 + t / (area == 5 ? 34 : 22)) % 400;
                switch (area) {
                    case 1: case 6:
                        oval(c, px, py, 8, 5, area == 1 ? 0xCC66BB6A : 0xCCF8BBD0);
                        break;
                    case 5:
                        circle(c, px, py, 4, 0xEEFFFFFF);
                        break;
                    case 3:
                        circle(c, px, py, 3, 0xAAFFD54F);
                        break;
                    case 7:
                        circle(c, px, py, 3.6f, i % 2 == 0 ? 0xCCFF7043 : 0xCCFFD54F);
                        break;
                    default:
                        oval(c, px, py, 7, 4.5f, 0xCCF8BBD0);
                }
            }
        }

        void drawBattle(Canvas c) {
            int bgArea = battleMode == 0 && curMission != null
                    ? curMission.id / 5 : -1;
            drawStaticLayer(c, "battle:" + bgArea, lc -> drawBattleStatic(lc));
            if (bgArea >= 0) drawBattleParticlesOnly(c);
            if (battle == null) {
                textCenter(c, "Memuat pertarungan…", 640, 360, 36, 0xFFFFFFFF, true);
                return;
            }
            long now = System.currentTimeMillis();
            Battle.Fighter left = battle.f[0], right = battle.f[1];
            float animFrac = Math.min(1f, (now - animStart) / 950f);
            // Menerjang hanya untuk senjata jarak dekat; jurus memakai pose merapal.
            boolean melee = battle.lastActionType == Battle.ACT_ATTACK && animActor >= 0
                    && CatalogArt.weaponMotion(battle.f[animActor].gear[0]) != 0
                    && CatalogArt.weaponMotion(battle.f[animActor].gear[0]) != 4
                    && CatalogArt.weaponMotion(battle.f[animActor].gear[0]) != 8
                    && CatalogArt.weaponMotion(battle.f[animActor].gear[0]) != 11;
            float lunge = animFrac < 1f && melee
                    ? (float) Math.sin(animFrac * Math.PI) * 130f : 0f;
            // Getar layar untuk jurus besar / senjata berat
            boolean bigFx = animFrac < 1f && animFrac > 0.55f && (
                    (battle.lastActionType == Battle.ACT_SKILL && battle.lastActionArg >= 0
                            && Art.skillTier(battle.lastActionArg) >= 2)
                    || (battle.lastActionType == Battle.ACT_ATTACK && animActor >= 0
                            && CatalogArt.weaponMotion(battle.f[animActor].gear[0]) == 9));
            if (bigFx && GraphicsQuality.screenShake(graphicsQuality))
                c.translate((float) Math.sin(now / 18.0) * 5f,
                    (float) Math.cos(now / 23.0) * 3f);
            float leftX = 300 + (animActor == 0 ? lunge : 0);
            float rightX = 980 - (animActor == 1 ? lunge : 0);
            boolean leftHurt = animActor == 1 && animFrac < 0.8f && battle.lastDamage > 0;
            boolean rightHurt = animActor == 0 && animFrac < 0.8f && battle.lastDamage > 0;

            // Aura elemen di belakang petarung yang sedang beraksi
            if (animFrac < 1f && animActor >= 0) {
                Battle.Fighter actor = battle.f[animActor];
                float ax = animActor == 0 ? leftX : rightX;
                float auraR = 118 + Art.attackLean(animFrac) * 46;
                if (graphicsQuality != GraphicsQuality.LOW)
                    circle(c, ax, 452, auraR, (Art.accent(actor.element) & 0x00FFFFFF) | 0x33000000);
                strokeCircle(c, ax, 452, auraR, (Art.accent(actor.element) & 0x00FFFFFF) | 0xAA000000, 6);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + now / 300.0;
                    drawGlyph(c, ax + (float) Math.cos(a) * auraR,
                            452 + (float) Math.sin(a) * auraR * 0.82f, 15, actor.element,
                            Art.light(actor.element));
                }
            }
            drawChibiGear(c, leftX, 470, 1.35f, left.gender, left.hairColor, left.outfitColor,
                    left.headbandColor, 1, leftHurt, now, left.element,
                    left.hp <= 0 ? 3 : animActor == 0 && animFrac < 1f ? 1 : leftHurt ? 2 : 0,
                    left.gear, left.styleAccessory);
            float rightScale = (battleMode == 0 && curMission != null && curMission.boss)
                    || battleMode == 4 ? 1.55f : 1.35f;
            if (battleMode == 4 && curExam >= 0) {
                // Boss penguji ujian: manusia berperlengkapan eksklusif + lencana.
                drawChibiGear(c, rightX, 470, rightScale,
                        right.gender, right.hairColor, right.outfitColor, right.headbandColor,
                        -1, rightHurt, now + 400, right.element,
                        right.hp <= 0 ? 3 : animActor == 1 && animFrac < 1f ? 1 : rightHurt ? 2 : 0,
                        right.gear, right.styleAccessory);
                drawRankBadge(c, rightX + 150, 400, 0.8f, curExam + 1);
            } else if (right.enemyKind >= 0 && right.enemyKind < 40) {
                drawEnemy(c, rightX, 470, rightScale, right.enemyKind, right.element,
                        curMission != null && curMission.boss, rightHurt, now + 400);
            } else {
                drawChibiGear(c, rightX, 470, rightScale,
                        right.gender, right.hairColor, right.outfitColor, right.headbandColor,
                        -1, rightHurt, now + 400, right.element,
                        right.hp <= 0 ? 3 : animActor == 1 && animFrac < 1f ? 1 : rightHurt ? 2 : 0,
                        right.gear, right.styleAccessory);
            }
            if (left.petId >= 0 && battle.allies.isEmpty())
                drawPetStage(c, leftX - 150, 585, 0.95f, left.petId,
                        V29.petStage(left.petLevel), now);
            if (right.petId >= 0)
                drawPetStage(c, rightX + 150, 585, 0.95f, right.petId,
                        V29.petStage(right.petLevel), now);
            // Rekan tim (kiri) dan musuh tambahan (kanan) v2.6.0:
            // karakter 1 bitmap terakit, nama+level+bar HP+buff sendiri.
            for (int i = 0; i < battle.allies.size(); i++) {
                Battle.Fighter a = battle.allies.get(i);
                float ax = i == 0 ? 120 : 492;
                boolean acting = battle.lastTeamActor == a && animFrac < 1f;
                drawChibiGear(c, ax, 486, 0.98f, a.gender, a.hairColor,
                        a.outfitColor, a.headbandColor, 1, false, now + i * 300,
                        a.element, a.hp <= 0 ? 3 : acting ? 1 : 0, a.gear);
                drawMiniPlate(c, ax, 318, a);
                drawStatusIcons(c, ax, 282, a, now);
                if (a.shield > 0) drawShieldBubble(c, ax, 486, now);
            }
            for (int i = 0; i < battle.foesExtra.size(); i++) {
                Battle.Fighter e = battle.foesExtra.get(i);
                if (e == right) continue; // sudah digambar sebagai musuh utama
                float ex = i == 0 ? 1160 : 788;
                boolean acting = battle.lastTeamActor == e && animFrac < 1f;
                drawChibiGear(c, ex, 486, 0.98f, e.gender, e.hairColor,
                        e.outfitColor, e.headbandColor, -1, false, now + i * 300,
                        e.element, e.hp <= 0 ? 3 : acting ? 1 : 0, e.gear);
                drawMiniPlate(c, ex, 318, e);
                drawStatusIcons(c, ex, 282, e, now);
                if (e.shield > 0) drawShieldBubble(c, ex, 486, now);
                if (battle.teamMode && e.alive()) {
                    boolean targeted = selTarget == i
                            && (battleMode != 3 || myPvpIndex == 0);
                    if (targeted) {
                        strokeCircle(c, ex, 452, 92, 0xFFFF5252, 6);
                        textCenter(c, "TARGET", ex, 352, 22,
                                0xFFFF5252, true);
                    }
                    addBtn(ex - 78, 296, 156, 250, "selTarget:" + i);
                }
            }
            // Target rekan sisi kiri bila pemain adalah tamu PvP tim.
            if (battle.teamMode && battleMode == 3 && myPvpIndex == 1) {
                for (int i = 0; i < battle.allies.size(); i++) {
                    Battle.Fighter a = battle.allies.get(i);
                    if (!a.alive()) continue;
                    float ax = i == 0 ? 120 : 492;
                    if (selTarget == i) {
                        strokeCircle(c, ax, 452, 92, 0xFFFF5252, 6);
                        textCenter(c, "TARGET", ax, 352, 22,
                                0xFFFF5252, true);
                    }
                    addBtn(ax - 78, 296, 156, 250, "selTarget:" + i);
                }
            }
            drawNamePlate(c, leftX, 286, "Lv." + left.level + " " + left.name, left.element);
            drawNamePlate(c, rightX, 286, "Lv." + right.level + " " + right.name, right.element);
            drawBar(c, leftX - 95, 296, 190, 16, left.hp, left.maxHp,
                    0xFFE53935, "HP " + Math.max(0, left.hp));
            drawBar(c, rightX - 95, 296, 190, 16, right.hp, right.maxHp,
                    0xFFE53935, "HP " + Math.max(0, right.hp));
            drawStatusIcons(c, leftX, 252, left, now);
            drawStatusIcons(c, rightX, 252, right, now);
            // Penanda giliran: segitiga emas di atas yang beraksi/berikutnya
            if (!battle.finished()) {
                float mx2 = seqBusy && battle.lastTeamActor != null
                        ? (battle.allies.contains(battle.lastTeamActor)
                                ? (battle.allies.indexOf(battle.lastTeamActor) == 0 ? 120 : 492)
                                : battle.foesExtra.contains(battle.lastTeamActor)
                                        && battle.lastTeamActor != right
                                                ? (battle.foesExtra.indexOf(battle.lastTeamActor) == 0 ? 1160 : 788)
                                                : rightX)
                        : battle.turn == 0 ? leftX : rightX;
                float bob2 = (float) Math.sin(now / 220.0) * 5;
                poly(c, 0xFFFFD54F, mx2 - 16, 196 + bob2, mx2 + 16, 196 + bob2,
                        mx2, 222 + bob2);
            }
            if (left.shield > 0) drawShieldBubble(c, leftX, 470, now);
            if (right.shield > 0) drawShieldBubble(c, rightX, 470, now);
            drawBattleActionAnim(c, leftX, rightX, animFrac, now);
            if (battle.lastDamage > 0 && animFrac < 0.9f) {
                float tx = animActor == 0 ? rightX : leftX;
                textCenter(c, "-" + battle.lastDamage, tx, 330 - animFrac * 60, 46, 0xFFFF5252, true);
            }

            // HUD kiri atas: potret + HP merah + CP biru + XP oranye
            roundRect(c, 16, 14, 470, 128, 0xD92B1A0E);
            strokeRound(c, 16, 14, 470, 128, 0xFFFFD54F, 3);
            circle(c, 68, 78, 44, 0xFFFFF3D6);
            drawChibiGear(c, 68, 104, 0.44f, left.gender, left.hairColor, left.outfitColor,
                    left.headbandColor, 1, false, 0, left.element, 0, left.gear);
            textFit(c, left.name + " Lv." + left.level
                            + (profile != null ? " " + profile.rankName() : ""),
                    124, 48, 344, 29, 0xFFFFF8E1, true);
            drawBar(c, 124, 58, 340, 22, left.hp, left.maxHp, 0xFFE53935, hud.hp(left.hp, left.maxHp));
            drawBar(c, 124, 86, 340, 20, left.cp, left.maxCp, 0xFF1E88E5, hud.cp(left.cp, left.maxCp));
            drawBar(c, 124, 112, 340, 14, left.nature, 100, 0xFF43A047, "Energi Alam " + left.nature + "/100");
            // HUD kanan atas: musuh + Tangkap
            roundRect(c, 820, 14, 444, 104, 0xD92B1A0E);
            strokeRound(c, 820, 14, 444, 104, 0xFFFFD54F, 3);
            textFit(c, right.name + " Lv." + right.level, 844, 50, 400, 28, 0xFFFFF8E1, true);
            drawBar(c, 844, 62, 300, 22, right.hp, right.maxHp, 0xFFE53935, hud.hp(right.hp, right.maxHp));
            drawBar(c, 844, 90, 300, 16, right.cp, right.maxCp, 0xFF1E88E5, "CP " + right.cp);
            if (battleMode == 0 && curMission != null && curMission.petId >= 0 &&
                    (profile.petsOwned & (1 << curMission.petId)) == 0 && !battle.finished()) {
                button(c, 1156, 58, 100, 52, "Tangkap", "capture", 0xFF2E7D32);
            }
            // Tengah atas: ronde + giliran + waktu PvP
            String turnText = battle.finished() ? "Selesai" :
                    "Ronde " + battle.round + " • Giliran " + battle.f[battle.turn].name;
            if (battleMode == 0 || battleMode == 4)
                turnText += " • " + (curDifficulty == Exam.HARD ? "HARD" : "EASY");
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
            float xpFrac = profile != null && profile.level < Profile.MAX_LEVEL
                    ? Math.min(1f, (float) profile.xp / Math.max(1, profile.xpForNext())) : 1f;
            c.drawRect(0, DH - 54, DW * xpFrac, DH - 46, paint);
            textCenter(c, trimTo(battle.lastLog, 27, 1120), 640, DH - 16, 27, 0xFFFFFFFF, true);

            if (battle.finished()) {
                parchment(c, 290, 170, 700, 360);
                boolean iWon = battleMode == 3 ? battle.winner == myPvpIndex : battle.winner == 0;
                textCenter(c, battle.winner == 2 ? "KABUR" : iWon ? "MENANG!" : "KALAH",
                        640, 242, 54, iWon ? 0xFF2E7D32 : 0xFFB71C1C, true);
                wrapText(c, resultText, 340, 288, 600, 26, 0xFF5D4037, 4);
                // Hadiah bergambar: token, item/baju/senjata, jurus eksklusif.
                int icons = resultItemIds.size() + (resultSkillId >= 0 ? 1 : 0)
                        + (resultToken > 0 ? 1 : 0);
                if (icons > 0) {
                    float ix = 640 - (icons - 1) * 62f;
                    if (resultToken > 0) {
                        circle(c, ix, 420, 30, 0xFFBA68C8);
                        strokeCircle(c, ix, 420, 30, 0xFFFFD54F, 4);
                        textCenter(c, "" + resultToken, ix, 430, 26, 0xFFFFFFFF, true);
                        textCenter(c, "Token", ix, 472, 20, 0xFF6A1B9A, true);
                        ix += 124;
                    }
                    for (int itemId : resultItemIds) {
                        catalogFrame(c, ix - 52, 372, 104, 96, 3, false);
                        drawItemArt(c, ix, 414, 0.62f, itemId);
                        GameData.Item rit = GameData.item(itemId);
                        textCenter(c, rit == null ? "" : trimTo(rit.name, 17, 118),
                                ix, 486, 17, 0xFF3E2723, true);
                        ix += 124;
                    }
                    if (resultSkillId >= 0) {
                        catalogFrame(c, ix - 52, 372, 104, 96, 3, false);
                        drawSkillIcon(c, ix, 414, 34, GameData.skill(resultSkillId));
                        GameData.Skill rsk = GameData.skill(resultSkillId);
                        textCenter(c, rsk == null ? "" : trimTo(rsk.name, 17, 118),
                                ix, 486, 17, 0xFF6A1B9A, true);
                    }
                }
                if (battleMode == 3) {
                    button(c, 390, 478, 240, 52, "Tanding Ulang", "rematch", 0xFF1565C0);
                    button(c, 660, 478, 240, 52, "Ke Desa", "battleLeave", 0xFF2E7D32);
                } else {
                    button(c, 500, 478, 280, 52, "Ke Desa", "battleLeave", 0xFF2E7D32);
                }
                drawChatOverlay(c);
                return;
            }

            if (battleMode != 3)
                button(c, 1050, 150, 190, 56,
                        autoBattle ? "Otomatis: NYALA" : "Otomatis: Mati",
                        "autoToggle", autoBattle ? 0xFF2E7D32 : 0xFF6D4C41);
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
            // Hanya 8 jurus terpasang di Atur Jurus yang tampil.
            int[] skillIds = profile != null ? profile.battleSkills() : new int[0];
            if (battleMode == 2 && trainingSkillId >= 0) {
                boolean shown = false;
                for (int id : skillIds) if (id == trainingSkillId) shown = true;
                if (!shown) {
                    int[] withTraining = new int[skillIds.length + 1];
                    withTraining[0] = trainingSkillId;
                    System.arraycopy(skillIds, 0, withTraining, 1, skillIds.length);
                    skillIds = withTraining;
                }
            }
            if (skillIds.length == 0) {
                roundRect(c, 340, 238, 600, 64, 0xE64A148C);
                strokeRound(c, 340, 238, 600, 64, 0xFFFFD54F, 3);
                textCenter(c, "Belum ada jurus terpasang!", 640, 268, 28, 0xFFFFFFFF, true);
                textCenter(c, "Serangan dasar tetap bisa. Atur di menu Atur Jurus sebelum bertarung.",
                        640, 294, 21, 0xFFFFD54F, false);
            }
            // Bar aksi bawah v2.6.0: Serang/Hindar/Isi Chakra/Lari
            // berikon + slot jurus loadout berikon (gambar 7).
            String[][] actions = {
                {"⚔", "Serang", "" + Battle.ACT_ATTACK},
                {"🛡", "Hindar", "" + Battle.ACT_DODGE},
                {"✦", "Isi Chakra", "" + Battle.ACT_CHARGE},
                {"➤", battleMode == 3 ? "Menyerah" : "Lari",
                        "" + (battleMode == 3 ? Battle.ACT_SURRENDER
                                : Battle.ACT_RUN)},
            };
            for (int i = 0; i < actions.length; i++) {
                float bx = 24 + i * 92;
                int type = Integer.parseInt(actions[i][2]);
                boolean selected = selActionType == type;
                roundRect(c, bx, 540, 86, 86,
                        selected ? 0xFFC62828 : 0xE64E2A12);
                strokeRound(c, bx, 540, 86, 86, 0xFFFFD54F, selected ? 4 : 2);
                textCenter(c, actions[i][0], bx + 43, 584, 36, 0xFFFFF8E1, true);
                textFitCenter(c, actions[i][1], bx + 43, 616, 80, 17, 0xFFFFECB3, true);
                addBtn(bx, 540, 86, 86, "selAction:" + type);
            }
            for (int i = 0; i < 8; i++) {
                float bx = 400 + i * 70;
                boolean has = i < skillIds.length;
                GameData.Skill sk = has ? GameData.skill(skillIds[i]) : null;
                boolean selected = has && selActionType == Battle.ACT_SKILL
                        && selActionArg == skillIds[i];
                boolean usable = has && battle.validate(
                        battleMode == 3 ? myPvpIndex : 0,
                        new Battle.Action(Battle.ACT_SKILL, skillIds[i])) == null;
                boolean versionLocked = has && battleMode == 3
                        && ((skillIds[i] >= 32
                                && (session == null
                                        || !session.peerSupportsEvent()))
                                || (profile != null
                                        && profile.loadoutSlotOf(skillIds[i]) >= 6
                                        && (session == null
                                                || !session.peerSupportsV29())));
                roundRect(c, bx, 540, 64, 86, selected ? 0xFFFFE082
                        : usable ? 0xF2FFF3D6 : 0xB3B0A696);
                strokeRound(c, bx, 540, 64, 86,
                        selected ? 0xFFC62828
                                : sk != null && sk.event ? 0xFFAB47BC : 0xFFC89B5A,
                        selected ? 4 : 2);
                if (sk != null) {
                    drawSkillIcon(c, bx + 32, 570, 21, sk);
                    if (sk.event)
                        textCenter(c, "★", bx + 54, 558, 20, 0xFFFFD54F, true);
                    textFitCenter(c, sk.name, bx + 32, 600, 60, 13,
                            0xFF3E2723, true);
                    int cd = me.cooldown(skillIds[i]);
                    if (versionLocked)
                        textCenter(c, "🔒", bx + 32, 620, 20, 0xFF4A148C, true);
                    else if (cd > 0)
                        textFitCenter(c, "Tunggu " + cd, bx + 32, 620, 60,
                                15, 0xFFB71C1C, true);
                    else
                        textCenter(c, sk.cpCost + " CP", bx + 32, 620, 15,
                                0xFF1565C0, true);
                    addBtn(bx, 540, 64, 86, "selSkill:" + skillIds[i]);
                } else {
                    textCenter(c, "—", bx + 32, 592, 30, 0xFF8D6E63, true);
                    textFitCenter(c, "Slot " + (i + 1), bx + 32, 618, 60,
                            14, 0xFF8D6E63, false);
                }
            }
            // Item cepat di atas bar kiri
            int itemSlot = 0;
            for (int itemId = 0; itemId < 4; itemId++) {
                int n = me.itemCount(itemId);
                if (n <= 0) continue;
                float bx = 24 + itemSlot * 112;
                boolean selected = selActionType == Battle.ACT_ITEM
                        && selActionArg == itemId;
                button(c, bx, 486, 104, 46,
                        (itemId <= 1 ? "HP" : itemId == 2 ? "CP" : "Bekal")
                                + " x" + n,
                        "selItem:" + itemId,
                        selected ? 0xFF2E7D32 : 0xFF8D6E63);
                itemSlot++;
            }
            // Tooltip pilihan + tombol AKSI
            String tip = selectedTip(me);
            roundRect(c, 300, 120, 680, 58, 0xD9FFFFFF);
            textCenter(c, trimTo(tip, 25, 650), 640, 157, 25, 0xFF3E2723, true);
            if (!battleNote.isEmpty())
                textCenter(c, trimTo(battleNote, 24, 900), 640, 208, 24, 0xFFFF5252, true);
            // Tombol Talenta + Mode Alam v2.8.0 (di atas bar jurus).
            int[] talentOpts = talentActionOptions();
            String talentLabel = "✦ Talenta";
            if (selActionType == Battle.ACT_TALENT) {
                int which = selActionArg >= 20 ? 2
                        : selActionArg >= 10 ? 1 : 0;
                int node = selActionArg - which * 10;
                Saga.Path tp = which == 0
                        ? (profile.talentPath >= 0
                                ? Saga.TALENTS[profile.talentPath] : null)
                        : which == 1
                                ? (profile.secretPath >= 0
                                        ? Saga.SECRETS[profile.secretPath] : null)
                                : (profile.secret2Path >= 0
                                        ? Saga.SECRETS[profile.secret2Path] : null);
                if (tp != null && node >= 0 && node < tp.nodes.length)
                    talentLabel = "✦ " + tp.nodes[node].name;
            } else if (talentOpts.length > 0) {
                talentLabel = "✦ Talenta (" + talentOpts.length + ")";
            }
            button(c, 400, 486, 180, 46, talentLabel, "selTalent",
                    selActionType == Battle.ACT_TALENT ? 0xFFC62828 : 0xFF6A1B9A);
            button(c, 588, 486, 180, 46,
                    me.sageTurns > 0 ? "🌿 Mode Alam " + me.sageTurns + " giliran"
                            : "🌿 Mode Alam " + me.nature + "/100",
                    "selSage",
                    selActionType == Battle.ACT_SAGE ? 0xFFC62828
                            : me.nature >= 100 && me.level >= 80
                                    ? 0xFF2E7D32 : 0xFF6D4C41);
            boolean gearLocked = battleMode == 3 && session != null
                    && !session.peerSupportsV29();
            button(c, 776, 486, 180, 46,
                    gearLocked ? "🔒 Ganti Gear"
                            : me.gearSwapUsed ? "Ganti Gear ✓"
                            : selActionType == Battle.ACT_GEAR
                                    && GameData.item(selActionArg) != null
                                    ? "Gear: " + GameData.item(selActionArg).name
                                    : "⚙ Ganti Gear (1x)",
                    "gearOverlay",
                    selActionType == Battle.ACT_GEAR ? 0xFFC62828
                            : gearLocked || me.gearSwapUsed
                                    ? 0xFF8D6E63 : 0xFF00838F);
            // Tombol hewan pendamping (v2.5.0): terlihat aktif / petunjuk beli.
            float petBy = 468;
            roundRect(c, 1050, petBy, 190, 62,
                    me.petId >= 0 ? 0xE62E7D32 : 0xE66D4C41);
            strokeRound(c, 1050, petBy, 190, 62, 0xFFFFD54F, 3);
            if (me.petId >= 0) {
                drawPetStage(c, 1086, petBy + 38, 0.52f, me.petId,
                        V29.petStage(me.petLevel),
                        System.currentTimeMillis());
                textFit(c, V29.petName(me.petId, me.petLevel),
                        1116, petBy + 28, 116, 19, 0xFFFFFFFF, true);
                textFit(c, "Lv." + me.petLevel + " ikut serang", 1116, petBy + 50, 116, 17,
                        0xFFFFECB3, false);
            } else {
                textFitCenter(c, "Hewan: belum ada", 1145, petBy + 27, 176, 19,
                        0xFFFFFFFF, true);
                textFitCenter(c, "Beli hewan di Toko", 1145, petBy + 50, 176, 17,
                        0xFFFFECB3, false);
            }
            addBtn(1050, petBy, 190, 62, "petBattleInfo");
            button(c, 968, 540, 288, 86, "AKSI!", "doAction", 0xFF2E7D32);
            if (gearOverlayOpen) drawGearOverlay(c, me);
            drawChatOverlay(c);
        }

        /** Animasi aksi terakhir: jurus per id, senjata per item, item/isi/hindar. */
        void drawBattleActionAnim(Canvas c, float leftX, float rightX, float frac, long now) {
            if (frac >= 1f || animActor < 0 || battle == null) return;
            Battle.Fighter actor = battle.f[animActor];
            float ax = animActor == 0 ? leftX : rightX;
            float tx = animActor == 0 ? rightX : leftX;
            int dir = animActor == 0 ? 1 : -1;
            int type = battle.lastActionType, arg = battle.lastActionArg;
            if (type == Battle.ACT_SKILL && arg >= 0) {
                GameData.Skill sk = GameData.skill(arg);
                boolean selfFx = sk != null && (sk.type == GameData.SKILL_HEAL
                        || sk.type == GameData.SKILL_SHIELD
                        || sk.type == GameData.SKILL_PASSIVE || arg == 22
                        || arg == 39 || arg == 45);
                if (selfFx) {
                    drawSkillMotif(c, ax, 430, 1.15f, arg, frac, dir);
                } else {
                    // Pose merapal: lingkaran elemen mengecil di tangan, lalu motif meluncur.
                    if (frac < 0.3f) {
                        float r = 46 * (1f - frac / 0.3f * 0.45f);
                        strokeCircle(c, ax + dir * 74, 408, r, Art.accent(actor.element), 6);
                        drawGlyph(c, ax + dir * 74, 408, 20, actor.element, Art.light(actor.element));
                    }
                    float px = ax + (tx - ax) * Math.min(1f, Math.max(0f, (frac - 0.18f) / 0.72f));
                    drawSkillMotif(c, px, 418, 1.15f, arg, frac, dir);
                }
            } else if (type == Battle.ACT_ATTACK) {
                drawWeaponAnim(c, ax + dir * 60, 418, tx, 418, 1.15f,
                        actor.gear[0] >= 0 ? actor.gear[0] : 10, frac, dir);
            } else if (type == Battle.ACT_ITEM && arg >= 0 && arg < 4) {
                drawItemArt(c, ax, 470 - 130 * frac, 0.8f, arg);
                for (int i = 0; i < 8; i++)
                    drawSparkle(c, ax - 60 + i * 17, 430 - frac * 90 - (i % 3) * 18,
                            10, 0xFFA5D6A7);
                textCenter(c, "+", ax, 400 - frac * 70, 44, 0xFF66BB6A, true);
            } else if (type == Battle.ACT_CHARGE) {
                for (int i = 0; i < 7; i++) {
                    float gy = 560 - ((frac * 220 + i * 36) % 220);
                    drawGlyph(c, ax - 66 + i * 22, gy, 13, actor.element, Art.light(actor.element));
                }
                strokeCircle(c, ax, 452, 96 + frac * 30, Art.accent(actor.element), 5);
            } else if (type == Battle.ACT_DODGE) {
                for (int i = 1; i <= (graphicsQuality == GraphicsQuality.LOW ? 0 : 3); i++)
                    drawChibiGear(c, ax - dir * i * 44 * frac, 470, 1.35f, actor.gender,
                            actor.hairColor, actor.outfitColor, actor.headbandColor, dir,
                            false, now, actor.element, 0, actor.gear);
                textCenter(c, "HINDAR!", ax, 320, 34, 0xFF81D4FA, true);
            } else if (type == Battle.ACT_RUN) {
                for (int i = 0; i < 6; i++)
                    oval(c, ax - dir * (30 + i * 26) * frac, 566 - i * 4, 26, 12, 0x88D7CCC8);
            } else {
                // Lawan PvP versi lama: protokol tidak mengirim id aksi, pakai efek elemen.
                drawEffect(c, tx, 450, animKind, frac, now);
            }
        }

        void drawSparkle(Canvas c, float x, float y, float r, int color) {
            poly(c, color, x, y - r, x + r * 0.28f, y - r * 0.28f, x + r, y,
                    x + r * 0.28f, y + r * 0.28f, x, y + r, x - r * 0.28f, y + r * 0.28f,
                    x - r, y, x - r * 0.28f, y - r * 0.28f);
        }

        /** Papan nama kecil + bar HP untuk rekan/musuh tambahan. */
        void drawMiniPlate(Canvas c, float x, float y, Battle.Fighter f) {
            String label = "Lv." + f.level + " " + f.name;
            float w = 156;
            roundRect(c, x - w / 2, y - 22, w, 34, 0xE62B1A0E);
            strokeRound(c, x - w / 2, y - 22, w, 34, Art.accent(f.element), 2.5f);
            drawElementIcon(c, x - w / 2 + 19, y - 5, 13, f.element);
            textFitCenter(c, label, x + 12, y + 2, w - 40, 18,
                    0xFFFFF8E1, true);
            drawBar(c, x - 75, y + 16, 150, 14, Math.max(0, f.hp), f.maxHp,
                    0xFFE53935, "HP " + Math.max(0, f.hp) + "/" + f.maxHp);
        }

        void drawNamePlate(Canvas c, float x, float y, String label, int element) {
            float w = Math.min(196, Math.max(170, measurer(true).width(label, 24) + 56));
            roundRect(c, x - w / 2 + 3, y - 24, w, 42, 0x66000000);
            roundRect(c, x - w / 2, y - 27, w, 42, 0xE62B1A0E);
            strokeRound(c, x - w / 2, y - 27, w, 42, Art.accent(element), 3);
            drawElementIcon(c, x - w / 2 + 24, y - 6, 16, element);
            textFitCenter(c, label, x + 14, y + 4, w - 52, 24, 0xFFFFF8E1, true);
        }

        /** Ikon buff/debuff aktif di atas petarung (v2.6.0). */
        void drawStatusIcons(Canvas c, float x, float y, Battle.Fighter f, long t) {
            java.util.List<String> icons = Battle.buffLabels(f);
            java.util.List<Integer> cols = new ArrayList<>();
            for (String label : icons) {
                int col = label.equals("Api") || label.startsWith("Bara") ? 0xFFFF6D00
                        : label.equals("Racun") || label.equals("Hindar")
                                || label.equals("Kuat") ? 0xFF66BB6A
                        : label.equals("Lumpuh") || label.equals("Segel CP")
                                ? 0xFFFFD600
                        : label.equals("Perisai") || label.equals("Pantul")
                                || label.equals("Kuda-kuda") ? 0xFF29B6F6
                        : label.equals("Kabut") || label.equals("Bingung")
                                || label.equals("Balas") || label.equals("Kendali")
                                ? 0xFFAB47BC
                        : 0xFFBCAAA4;
                cols.add(col);
            }
            int n = icons.size();
            for (int i = 0; i < n; i++) {
                int row = i / 4;
                int col = i % 4;
                int inRow = Math.min(4, n - row * 4);
                float ix = x + (col - (inRow - 1) / 2f) * 92;
                float iy = y + row * 36;
                float bob = (float) Math.sin(t / 200.0 + i) * 3;
                roundRect(c, ix - 42, iy - 16 + bob, 84, 32, 0xE62B1A0E);
                strokeRound(c, ix - 42, iy - 16 + bob, 84, 32, cols.get(i), 2.5f);
                circle(c, ix - 28, iy + bob, 7, cols.get(i));
                textFitCenter(c, icons.get(i), ix + 8, iy + 7 + bob, 56, 18,
                        0xFFFFF8E1, true);
            }
        }

        /** Overlay Ganti Gear: perlengkapan tas yang dimiliki. */
        void drawGearOverlay(Canvas c, Battle.Fighter me) {
            parchment(c, 190, 70, 900, 580);
            textCenter(c, "Ganti Gear (memakai giliran, maks 1x)",
                    640, 122, 34, 0xFF4E2A12, true);
            textFitCenter(c, "Sekarang: Serang " + me.atk + " • Tahan "
                            + me.def + " • HP " + Math.max(0, me.hp)
                            + "/" + me.maxHp
                            + " — statistik berubah langsung sesudah ganti.",
                    640, 158, 860, 22, 0xFF5D4037, true);
            button(c, 990, 86, 86, 44, "Tutup", "gearClose", 0xFF8E2424);
            java.util.List<GameData.Item> items = new ArrayList<>();
            for (GameData.Item it : GameData.ITEMS) {
                if (it.consumable()) continue;
                boolean owned = battleMode == 3
                        ? me.ownedGear.contains(it.id)
                        : profile.itemCount(it.id) > 0;
                if (!owned) continue;
                int cur = it.slot == 6 ? me.backItem : me.gear[it.slot];
                if (cur == it.id) continue;
                items.add(it);
            }
            float top = 182, cardW = 204, cardH = 128, gap = 12;
            int cols = 4;
            int rowsN = (items.size() + cols - 1) / cols;
            int maxScroll = Math.max(0, rowsN * (int) (cardH + gap) - 400);
            gearOverlayScroll = Math.max(0,
                    Math.min(gearOverlayScroll, maxScroll));
            if (items.isEmpty())
                textFitCenter(c, "Tidak ada perlengkapan cadangan di tas. "
                                + "Beli senjata/pelindung/punggung lain di Toko.",
                        640, 320, 820, 24, 0xFFB71C1C, true);
            c.save();
            c.clipRect(214, top, 1066, top + 404);
            for (int i = 0; i < items.size(); i++) {
                GameData.Item it = items.get(i);
                float x = 226 + (i % cols) * (cardW + gap);
                float y = top + (i / cols) * (cardH + gap)
                        - gearOverlayScroll;
                if (y + cardH < top || y > top + 404) continue;
                boolean reqOk = me.level >= it.reqLevel;
                catalogFrame(c, x, y, cardW, cardH, CatalogArt.rarity(it),
                        selActionType == Battle.ACT_GEAR
                                && selActionArg == it.id);
                drawItemArt(c, x + 44, y + 52, 0.62f, it.id);
                textFit(c, it.name, x + 84, y + 38, cardW - 92, 19,
                        0xFF3E2723, true);
                textFit(c, GameData.SLOTS[it.slot], x + 84, y + 64,
                        cardW - 92, 17, 0xFF6D4C41, false);
                textFit(c, reqOk ? "Syarat Lv." + it.reqLevel + " ✓"
                                : "Butuh Lv." + it.reqLevel,
                        x + 84, y + 90, cardW - 92, 17,
                        reqOk ? 0xFF2E7D32 : 0xFFB71C1C, true);
                textFitCenter(c, "Serang +" + it.atk + " • Tahan +" + it.def
                                + " • HP +" + it.hp,
                        x + cardW / 2, y + 118, cardW - 14, 17,
                        0xFF4E2A12, true);
                addBtn(x, Math.max(top, y), cardW,
                        Math.min(cardH, top + 404 - Math.max(top, y)),
                        "gearPick:" + it.id);
            }
            c.restore();
            if (maxScroll > 0) {
                button(c, 1026, 200, 44, 80, "▲", "gearScrollUp",
                        0xFF6D4C41);
                button(c, 1026, 490, 44, 80, "▼", "gearScrollDown",
                        0xFF6D4C41);
            }
            textFitCenter(c, "Ketuk perlengkapan, lalu tekan AKSI! "
                            + "Pilihan tersimpan sesudah pertarungan.",
                    640, 624, 860, 21, 0xFF5D4037, true);
        }

        /** Tombol + panel chat PvP. Hanya tampil saat sesi PvP aktif. */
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
                case Battle.ACT_GEAR: {
                    GameData.Item it = GameData.item(selActionArg);
                    if (it == null) return "Pilih perlengkapan dari tas.";
                    String err = battle.validate(
                            battleMode == 3 ? myPvpIndex : 0,
                            new Battle.Action(Battle.ACT_GEAR, selActionArg));
                    return "Ganti Gear: " + it.name + " ("
                            + GameData.SLOTS[it.slot] + ", Serang +"
                            + it.atk + " Tahan +" + it.def + " HP +"
                            + it.hp + ") memakai giliran, maks 1x. "
                            + (err != null ? err : "Tekan AKSI!");
                }
                case Battle.ACT_TALENT: {
                    int which = selActionArg >= 20 ? 2
                            : selActionArg >= 10 ? 1 : 0;
                    int node = selActionArg - which * 10;
                    Saga.Path tp = profile == null ? null
                            : which == 0 ? (profile.talentPath >= 0
                                    ? Saga.TALENTS[profile.talentPath] : null)
                            : which == 1 ? (profile.secretPath >= 0
                                    ? Saga.SECRETS[profile.secretPath] : null)
                            : (profile.secret2Path >= 0
                                    ? Saga.SECRETS[profile.secret2Path] : null);
                    if (tp == null || node < 0 || node >= tp.nodes.length)
                        return "Talenta belum dipilih.";
                    Saga.Node nd = tp.nodes[node];
                    String err = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                            new Battle.Action(Battle.ACT_TALENT, selActionArg));
                    return "Talenta " + nd.name + " • " + nd.cp + " CP • "
                            + nd.desc + (err != null ? " • " + err
                                    : " • Ketuk lagi Talenta untuk ganti, lalu AKSI!");
                }
                case Battle.ACT_SAGE: {
                    String err = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                            new Battle.Action(Battle.ACT_SAGE, -1));
                    return err != null ? err
                            : "Mode Alam 5 giliran: damage +15%, Jurus Alam bebas Energi Alam. Tekan AKSI!";
                }
                case Battle.ACT_SKILL: {
                    GameData.Skill s = GameData.skill(selActionArg);
                    if (s == null) return "";
                    String err = battle.validate(battleMode == 3 ? myPvpIndex : 0,
                            new Battle.Action(Battle.ACT_SKILL, selActionArg));
                    return s.name + " • " + s.cpCost + " CP" +
                            (s.natureCost > 0 ? " • " + s.natureCost + " Energi Alam" : "") +
                            (s.event ? " • Jurus Event ★" : "") +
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
