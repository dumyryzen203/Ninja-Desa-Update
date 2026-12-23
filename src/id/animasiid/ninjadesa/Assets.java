package id.animasiid.ninjadesa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Cache bitmap aset raster dari assets/art/.
 *
 * v2.5.1 (optimasi): bitmap di-decode SEKALI pada ukuran tampil
 * sebenarnya per tingkat grafik (GraphicsQuality.decodeTarget,
 * dengan batas keras per kelas aset), bukan dibulatkan ke atas ke
 * bucket besar. Sebelumnya bangunan tampil 248px ter-decode 512px
 * dan 9 lapisan karakter tampil ~202px masing-masing ter-decode
 * 512px, sehingga satu layar desa melampaui cache Low 16 MB:
 * bitmap dibuang lalu di-decode ulang dari WebP di UI thread
 * hampir setiap frame — penyebab utama rasa berat di Low.
 *
 * Latar opak di Low/Medium memakai RGB_565 (separuh memori).
 * Salinan ukuran lain yang sudah ada dan cukup besar dipakai ulang
 * alih-alih decode duplikat untuk ukuran tampil yang lebih kecil.
 */
public final class Assets {
    private Assets() {}

    private static int quality = GraphicsQuality.DEFAULT;

    /** Tingkat grafik aktif; ganti tingkat membersihkan cache agar ukuran baru berlaku. */
    public static synchronized void setQuality(int q) {
        q = GraphicsQuality.sanitize(q);
        if (q == quality && !CACHE.isEmpty()) return;
        quality = q;
        clear();
    }
    public static synchronized int quality() { return quality; }

    private static final LinkedHashMap<String, Bitmap> CACHE =
            new LinkedHashMap<>(64, 0.75f, true);
    /** Salinan terbesar yang ada per nama aset (untuk pakai ulang). */
    private static final Map<String, Bitmap> BEST = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();
    private static Set<String> present; // daftar berkas assets/art, sekali baca
    private static long cacheBytes = 0;
    /** Jumlah decode sungguhan sejak aplikasi dibuka (Info Performa). */
    private static long decodeCount = 0;
    public static synchronized long decodeCount() { return decodeCount; }

    /** Aset ada di APK? Tanpa decode (dulu cek keberadaan ikut decode). */
    public static synchronized boolean has(Context ctx, String name) {
        if (present == null) {
            present = new HashSet<>();
            try {
                String[] list = ctx.getAssets().list("art");
                if (list != null) for (String f : list) present.add(f);
            } catch (Exception ignored) {}
        }
        return present.contains(name);
    }

    /**
     * Bitmap yang SUDAH ter-decode saja, tanpa decode baru (v2.5.2):
     * dipakai grid katalog saat gulir cepat agar frame gulir tidak
     * tersendat decode ikon; ikon dimuat pada frame sesudah gulir
     * berhenti. Null bila belum ada di cache.
     */
    public static synchronized Bitmap peek(String name, int maxDim) {
        int target = GraphicsQuality.decodeTarget(name, maxDim, quality);
        Bitmap best = BEST.get(name);
        if (best != null && !best.isRecycled()) {
            int longest = Math.max(best.getWidth(), best.getHeight());
            if (longest >= target / 2) return best;
        }
        return null;
    }

    /** Muat aset di muka (pose pertarungan sebelum animasi mulai). */
    public static synchronized void preload(Context ctx, String name, int maxDim) {
        get(ctx, name, maxDim);
    }

    /** Ambil bitmap aset; maxDim = 2x sisi terpanjang yang ditampilkan. */
    public static synchronized Bitmap get(Context ctx, String name, int maxDim) {
        int target = GraphicsQuality.decodeTarget(name, maxDim, quality);
        // Jalur cepat tanpa alokasi kunci string: salinan yang sudah
        // ada dan cukup besar dipakai ulang (kasus terbanyak/frame).
        Bitmap best = BEST.get(name);
        if (best != null && !best.isRecycled()) {
            int longest = Math.max(best.getWidth(), best.getHeight());
            if (longest >= target && longest <= target * 5 / 2) return best;
        }
        String key = name + "@" + target;
        Bitmap hit = CACHE.get(key);
        if (hit != null && !hit.isRecycled()) return hit;
        if (FAILED.contains(key)) return null;
        decodeCount++;
        Bitmap bmp = decode(ctx, name, target);
        if (bmp == null) {
            FAILED.add(key);
            return null;
        }
        CACHE.put(key, bmp);
        cacheBytes += bmp.getByteCount();
        Bitmap oldBest = BEST.get(name);
        if (oldBest == null || oldBest.isRecycled()
                || Math.max(bmp.getWidth(), bmp.getHeight())
                        >= Math.max(oldBest.getWidth(), oldBest.getHeight()))
            BEST.put(name, bmp);
        evict(key);
        return bmp;
    }

    private static Bitmap decode(Context ctx, String name, int target) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getAssets().open("art/" + name)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            boolean opaqueBg = GraphicsQuality.assetClass(name)
                    == GraphicsQuality.CLS_BG
                    && quality != GraphicsQuality.HIGH;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = AssetCatalog.sampleSize(
                    bounds.outWidth, bounds.outHeight, target);
            opts.inPreferredConfig = opaqueBg
                    ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
            Bitmap raw;
            try (InputStream in = ctx.getAssets().open("art/" + name)) {
                raw = BitmapFactory.decodeStream(in, null, opts);
            }
            if (raw == null) return null;
            int longest = Math.max(raw.getWidth(), raw.getHeight());
            // Skala tepat ke target sekali di sini; menggambar sesudah
            // itu tanpa scaling besar per frame. Hasil akhir tidak
            // pernah melebihi batas kelas aset.
            if (longest > target) {
                float f = (float) target / longest;
                int w = Math.max(1, Math.round(raw.getWidth() * f));
                int h = Math.max(1, Math.round(raw.getHeight() * f));
                Bitmap scaled = Bitmap.createScaledBitmap(raw, w, h,
                        GraphicsQuality.bitmapFilter(quality));
                if (scaled != raw) raw.recycle();
                if (opaqueBg && scaled.getConfig() != Bitmap.Config.RGB_565) {
                    Bitmap rgb = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
                    new android.graphics.Canvas(rgb).drawBitmap(scaled, 0, 0, null);
                    scaled.recycle();
                    return rgb;
                }
                return scaled;
            }
            return raw;
        } catch (Exception e) {
            return null;
        }
    }

    private static void evict(String keepKey) {
        Iterator<Map.Entry<String, Bitmap>> it = CACHE.entrySet().iterator();
        while (cacheBytes > GraphicsQuality.cacheBytes(quality) && it.hasNext()) {
            Map.Entry<String, Bitmap> e = it.next();
            if (e.getKey().equals(keepKey)) continue;
            cacheBytes -= e.getValue().getByteCount();
            String name = e.getKey().substring(0, e.getKey().lastIndexOf('@'));
            if (BEST.get(name) == e.getValue()) BEST.remove(name);
            e.getValue().recycle();
            it.remove();
        }
    }

    public static synchronized void clear() {
        for (Bitmap b : CACHE.values()) if (!b.isRecycled()) b.recycle();
        CACHE.clear();
        BEST.clear();
        FAILED.clear();
        cacheBytes = 0;
    }

    public static synchronized long cacheBytes() { return cacheBytes; }
    public static synchronized int cacheCount() { return CACHE.size(); }
}
