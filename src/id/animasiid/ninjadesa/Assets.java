package id.animasiid.ninjadesa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Cache bitmap aset raster v2.4.0 dari assets/art/.
 *
 * Bitmap didecode dengan downsampling sesuai ukuran tampil dan cache
 * LRU dibatasi byte, supaya RAM HP kelas Infinix NOTE 30 aman: latar
 * 2560px tidak pernah didecode penuh untuk ikon kecil, dan aset yang
 * lama tidak dipakai dibebaskan. Bila aset gagal dimuat, pemanggil
 * memakai gambar prosedural lama sebagai cadangan.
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
    private static final Set<String> FAILED = new HashSet<>();
    private static long cacheBytes = 0;

    /** Ambil bitmap aset; maxDim = sisi terpanjang yang dibutuhkan (px desain x skala). */
    public static synchronized Bitmap get(Context ctx, String name, int maxDim) {
        maxDim = GraphicsQuality.scaledMaxDim(maxDim, quality);
        int bucket = maxDim <= 192 ? 192 : maxDim <= 384 ? 384
                : maxDim <= 768 ? 768 : maxDim <= 1280 ? 1280 : 2048;
        String key = name + "@" + bucket;
        Bitmap hit = CACHE.get(key);
        if (hit != null && !hit.isRecycled()) return hit;
        if (FAILED.contains(key)) return null;
        Bitmap bmp = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getAssets().open("art/" + name)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new Exception("aset kosong");
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = AssetCatalog.sampleSize(bounds.outWidth, bounds.outHeight, bucket);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = ctx.getAssets().open("art/" + name)) {
                bmp = BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Exception e) {
            bmp = null;
        }
        if (bmp == null) {
            FAILED.add(key);
            return null;
        }
        CACHE.put(key, bmp);
        cacheBytes += bmp.getByteCount();
        evict(key);
        return bmp;
    }

    private static void evict(String keepKey) {
        Iterator<Map.Entry<String, Bitmap>> it = CACHE.entrySet().iterator();
        while (cacheBytes > GraphicsQuality.cacheBytes(quality) && it.hasNext()) {
            Map.Entry<String, Bitmap> e = it.next();
            if (e.getKey().equals(keepKey)) continue;
            cacheBytes -= e.getValue().getByteCount();
            e.getValue().recycle();
            it.remove();
        }
    }

    public static synchronized void clear() {
        for (Bitmap b : CACHE.values()) if (!b.isRecycled()) b.recycle();
        CACHE.clear();
        FAILED.clear();
        cacheBytes = 0;
    }

    public static synchronized long cacheBytes() { return cacheBytes; }
    public static synchronized int cacheCount() { return CACHE.size(); }
}
