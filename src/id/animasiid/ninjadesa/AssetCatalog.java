package id.animasiid.ninjadesa;

import java.util.ArrayList;
import java.util.List;

/**
 * Daftar aset raster orisinal v2.4.0 di assets/art/ (dibuat
 * tools/generate_assets.py). Kelas murni Java agar kelengkapan aset
 * dan perhitungan downsampling bisa diuji di desktop.
 */
public final class AssetCatalog {
    private AssetCatalog() {}

    public static final String[] BUILDING_KEYS = {
        "misi", "akademi", "toko", "arena", "hewan", "latihan",
        "markas", "perjalanan", "pandai", "berburu", "event"
    };

    public static String background(String theme) { return "bg_" + theme + ".webp"; }
    public static String building(int idx) {
        return "building_" + idx + "_" + BUILDING_KEYS[idx] + ".webp";
    }
    public static String charLayer(String layer, int gender, int pose, int element) {
        if (layer.equals("scarf") || layer.equals("headband") || layer.equals("plate"))
            return "char_" + layer + "_g" + gender + "_p" + pose + "_e" + element + ".webp";
        if (layer.equals("gloves") || layer.equals("shoes") || layer.equals("amulet"))
            return "char_" + layer + "_g0_p" + pose + ".webp";
        return "char_" + layer + "_g" + gender + "_p" + pose + ".webp";
    }
    public static String weapon(int variant) { return "weapon_" + variant + ".webp"; }
    public static String pet(int id) { return "pet_" + id + ".webp"; }
    /** Gambar evolusi hewan v2.9.0: tahap 1 (Lv.30) / 2 (Lv.60). */
    public static String petEvo(int id, int stage) {
        return stage <= 0 ? pet(id) : "pet_" + id + "_e" + stage + ".webp";
    }
    public static String enemy(int area, boolean boss) {
        return "enemy_" + area + "_" + (boss ? "boss" : "mob") + ".webp";
    }
    public static String itemIcon(int itemId) { return "icon_item_" + itemId + ".webp"; }
    public static String skillIcon(int skillId) { return "icon_skill_" + skillId + ".webp"; }

    /** Semua nama berkas aset yang wajib ada di APK. */
    public static List<String> allNames() {
        List<String> out = new ArrayList<>();
        out.add(background("village"));
        out.add(background("festival"));
        for (int a = 0; a < 8; a++) out.add(background("" + a));
        for (int i = 0; i < BUILDING_KEYS.length; i++) out.add(building(i));
        for (int g = 0; g < 2; g++) {
            for (int pose = 0; pose < 4; pose++) {
                for (String layer : new String[]{"body", "outfit", "hair"})
                    out.add(charLayer(layer, g, pose, 0));
                for (int e = 0; e < 5; e++) {
                    out.add(charLayer("scarf", g, pose, e));
                    out.add(charLayer("headband", g, pose, e));
                    out.add(charLayer("plate", g, pose, e));
                }
            }
        }
        for (int pose = 0; pose < 4; pose++)
            for (String layer : new String[]{"gloves", "shoes", "amulet"})
                out.add(charLayer(layer, 0, pose, 4));
        for (int v = 0; v < 33; v++) out.add(weapon(v));
        for (int i = 0; i < GameData.PETS.length; i++) {
            out.add(pet(i));
            out.add(petEvo(i, 1));
            out.add(petEvo(i, 2));
        }
        for (int a = 0; a < 8; a++) {
            out.add(enemy(a, false));
            out.add(enemy(a, true));
        }
        for (GameData.Item it : GameData.ITEMS) out.add(itemIcon(it.id));
        for (GameData.Skill sk : GameData.SKILLS) out.add(skillIcon(sk.id));
        out.add("ui_parchment.webp");
        out.add("ui_wood.webp");
        out.add("ui_gloss.webp");
        return out;
    }

    /** Faktor downsampling pangkat dua agar sisi terpanjang <= maxDim*2. */
    public static int sampleSize(int w, int h, int maxDim) {
        int sample = 1;
        int longest = Math.max(w, h);
        while (longest / (sample * 2) >= maxDim && sample < 16) sample *= 2;
        return sample;
    }

    /** Perkiraan byte bitmap ARGB sesudah downsampling (untuk cache). */
    public static long decodedBytes(int w, int h, int maxDim) {
        int s = sampleSize(w, h, maxDim);
        return (long) Math.max(1, w / s) * Math.max(1, h / s) * 4L;
    }
}
