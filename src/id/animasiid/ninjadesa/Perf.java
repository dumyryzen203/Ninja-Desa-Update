package id.animasiid.ninjadesa;

/**
 * Cache string HUD (v2.5.1): angka emas/token/HP/CP yang terformat
 * hanya dibuat ulang saat nilainya berubah, bukan setiap frame
 * gambar. Murni Java agar bisa diuji di desktop; penghitung
 * {@link #rebuilds} membuktikan cache benar-benar dipakai.
 */
public final class Perf {
    private Perf() {}

    public static final class HudText {
        private long goldVal = Long.MIN_VALUE, tokenVal = Long.MIN_VALUE;
        private String goldText = "", tokenText = "";
        private int hpVal = Integer.MIN_VALUE, hpMax = Integer.MIN_VALUE;
        private String hpText = "";
        private int cpVal = Integer.MIN_VALUE, cpMax = Integer.MIN_VALUE;
        private String cpText = "";
        /** Berapa kali string benar-benar dibuat ulang (untuk uji). */
        public int rebuilds = 0;

        public String gold(long v) {
            if (v != goldVal) {
                goldVal = v;
                goldText = DevCheat.fmt(v);
                rebuilds++;
            }
            return goldText;
        }

        public String token(long v) {
            if (v != tokenVal) {
                tokenVal = v;
                tokenText = DevCheat.fmt(v);
                rebuilds++;
            }
            return tokenText;
        }

        public String hp(int v, int max) {
            if (v != hpVal || max != hpMax) {
                hpVal = v; hpMax = max;
                hpText = "HP " + v + "/" + max;
                rebuilds++;
            }
            return hpText;
        }

        public String cp(int v, int max) {
            if (v != cpVal || max != cpMax) {
                cpVal = v; cpMax = max;
                cpText = "CP " + v + "/" + max;
                rebuilds++;
            }
            return cpText;
        }
    }
}
