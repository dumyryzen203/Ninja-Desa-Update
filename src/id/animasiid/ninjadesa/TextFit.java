package id.animasiid.ninjadesa;

/**
 * Penyesuaian teks ke lebar objek (v2.4.1): kecilkan ukuran font
 * sampai muat, lalu potong rapi dengan "…" bila masih terlalu panjang.
 * Murni Java (pengukur lebar disuntikkan) agar bisa diuji di desktop.
 */
public final class TextFit {
    private TextFit() {}

    public interface Measurer {
        float width(String text, float size);
    }

    /** Ukuran font terbesar <= startSize yang membuat teks muat maxWidth. */
    public static float fitSize(String text, float maxWidth, float startSize,
                                float minSize, Measurer m) {
        if (text == null || text.isEmpty() || maxWidth <= 0) return startSize;
        float size = startSize;
        while (size > minSize && m.width(text, size) > maxWidth) size -= 1f;
        return Math.max(minSize, size);
    }

    /** Potong teks dengan "…" sampai muat maxWidth pada ukuran size. */
    public static String ellipsize(String text, float maxWidth, float size, Measurer m) {
        if (text == null) return "";
        if (maxWidth <= 0 || m.width(text, size) <= maxWidth) return text;
        String s = text;
        while (s.length() > 1 && m.width(s + "…", size) > maxWidth)
            s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /** Hasil teks+ukuran yang dijamin muat di dalam objek selebar maxWidth. */
    public static final class Fitted {
        public final String text;
        public final float size;
        Fitted(String text, float size) { this.text = text; this.size = size; }
    }

    public static Fitted fit(String text, float maxWidth, float startSize,
                             float minSize, Measurer m) {
        float size = fitSize(text, maxWidth, startSize, minSize, m);
        return new Fitted(ellipsize(text, maxWidth, size, m), size);
    }
}
