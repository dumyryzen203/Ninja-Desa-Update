package id.animasiid.ninjadesa;

/**
 * Profil dua tingkat v2.7.0 (konsep umum gratis vs premium, semua
 * nama/lencana orisinal): "Profil Perak" gratis dan "Profil Emas Desa"
 * permanen per data permainan lokal, dibeli sekali pakai token di
 * dalam game. Tanpa iklan dan tanpa pembayaran uang asli.
 * Murni Java agar manfaatnya bisa diuji di desktop.
 */
public final class Premium {
    private Premium() {}

    public static final String SILVER_NAME = "Profil Perak";
    public static final String GOLD_NAME = "Profil Emas Desa";
    public static final int PRICE_TOKEN = 5000;
    public static final int SILVER_SLOTS = 3;
    public static final int GOLD_SLOTS = 6;
    public static final int SILVER_CONSUMABLE_CAP = 40;
    public static final int GOLD_CONSUMABLE_CAP = 80;
    public static final int DAILY_TOKEN = 10;
    public static final int RENAME_SILVER_GOLD = 500;
    public static final int STYLE_SILVER_GOLD = 300;
    /** Diskon Emas untuk rekrut rekan (emas) dan harga token toko/hewan. */
    public static final int DISCOUNT_PERCENT = 20;

    public static int slotCount(boolean gold) {
        return gold ? GOLD_SLOTS : SILVER_SLOTS;
    }

    /** Slot 1-3 selalu terbuka; slot 4-6 hanya Profil Emas. */
    public static boolean slotUnlocked(int slot, boolean gold) {
        return slot >= 0 && slot < slotCount(gold);
    }

    /** Kapasitas tiap jenis ramuan/barang konsumsi. */
    public static int consumableCap(boolean gold) {
        return gold ? GOLD_CONSUMABLE_CAP : SILVER_CONSUMABLE_CAP;
    }

    public static int resetElemCost(boolean gold) {
        return gold ? 0 : Profile.ELEM_RESET_COST;
    }

    public static int renameCost(boolean gold) {
        return gold ? 0 : RENAME_SILVER_GOLD;
    }

    public static int styleCost(boolean gold) {
        return gold ? 0 : STYLE_SILVER_GOLD;
    }

    /** Jumlah elemen jurus yang boleh dipelajari: Perak 2, Emas 3. */
    public static int maxElements(boolean gold) {
        return gold ? 3 : 2;
    }

    /** Harga sesudah diskon Emas 20% (0 tetap 0, minimal 1 bila berbayar). */
    public static int discounted(int price, boolean gold) {
        if (price <= 0 || !gold) return Math.max(0, price);
        return Math.max(1, price * (100 - DISCOUNT_PERCENT) / 100);
    }

    public static int companionPrice(Profile p, int companionId) {
        Team.Companion c = Team.companion(companionId);
        return c == null ? 0 : discounted(c.price, p != null && p.premiumGold);
    }

    /** Beli Profil Emas sekali pakai token dari karakter aktif. */
    public static boolean buyGold(Profile p) {
        if (p == null || p.premiumGold || p.token < PRICE_TOKEN) return false;
        p.token -= PRICE_TOKEN;
        p.premiumGold = true;
        return true;
    }

    /** Bonus harian Emas: 10 token, sekali per tanggal perangkat. */
    public static boolean claimDailyToken(Profile p, int dateKey) {
        if (p == null || !p.premiumGold || dateKey <= 0
                || p.lastGoldDailyClaim == dateKey) return false;
        p.lastGoldDailyClaim = dateKey;
        p.token = Math.min(DevCheat.TOKEN_MAX, p.token + DAILY_TOKEN);
        return true;
    }

    public static boolean dailyTokenClaimed(Profile p, int dateKey) {
        return p != null && p.lastGoldDailyClaim == dateKey;
    }

    /** Misi Emas Harian: hadiah khusus sekali per tanggal perangkat. */
    public static boolean goldMissionClaimed(Profile p, int dateKey) {
        return p != null && p.lastGoldMissionClaim == dateKey;
    }

    public static int goldMissionGold(int playerLevel) {
        return 400 + playerLevel * 40;
    }

    public static int goldMissionXp(int playerLevel) {
        return 120 + playerLevel * 40;
    }

    public static int goldMissionToken() { return 15; }

    /** Baris tabel perbandingan Perak vs Emas untuk UI (Indonesia). */
    public static String[][] comparisonRows() {
        return new String[][]{
            {"Harga", "Gratis", DevCheat.fmt(PRICE_TOKEN) + " token sekali, permanen"},
            {"Slot karakter", SILVER_SLOTS + " slot", GOLD_SLOTS + " slot"},
            {"Kapasitas ramuan", SILVER_CONSUMABLE_CAP + " per jenis",
                    GOLD_CONSUMABLE_CAP + " per jenis"},
            {"Reset poin elemen", Profile.ELEM_RESET_COST + " emas", "Gratis"},
            {"Ganti nama", RENAME_SILVER_GOLD + " emas", "Gratis"},
            {"Ganti gaya rambut/warna", STYLE_SILVER_GOLD + " emas", "Gratis"},
            {"Bonus harian", "Tidak ada", DAILY_TOKEN + " token/hari"},
            {"Misi harian khusus", "Tidak ada", "Misi Emas Harian"},
            {"Diskon rekrut & token toko", "Tidak ada",
                    DISCOUNT_PERCENT + "% (bertanda EMAS)"},
            {"Elemen jurus dipelajari", "2 elemen", "3 elemen"},
            {"Lencana profil", "Perak", "Emas Desa"},
        };
    }
}
