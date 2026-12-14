package tr.chunkyardimci;

/**
 * Merkezden dışa doğru kare halkalar (concentric) halinde chunk sırası.
 * n. sıradaki chunk'ın merkeze göre konumunu doğrudan hesaplar, bu yüzden
 * ilerleme tek bir sayı ("done") ile saklanabilir.
 */
public final class Spiral {
    private Spiral() {}

    /** Yarıçapı (chunk) verilen karenin toplam chunk sayısı. */
    public static long total(int radius) {
        long w = 2L * radius + 1L;
        return w * w;
    }

    /** n. chunk'ın merkeze göre {dx, dz} konumu. */
    public static int[] at(long n) {
        if (n <= 0L) {
            return new int[] {0, 0};
        }
        int r = (int) Math.ceil((Math.sqrt((double) n + 1.0) - 1.0) / 2.0);
        if (r < 1) {
            r = 1;
        }
        while ((2L * r + 1L) * (2L * r + 1L) <= n) {
            r++;
        }
        while (r > 1 && (2L * r - 1L) * (2L * r - 1L) > n) {
            r--;
        }
        long start = (2L * r - 1L) * (2L * r - 1L);
        long i = n - start;
        long side = i / (2L * r);
        int off = (int) (i % (2L * r));
        switch ((int) side) {
            case 0:
                return new int[] {-r + off, -r};
            case 1:
                return new int[] {r, -r + off};
            case 2:
                return new int[] {r - off, r};
            default:
                return new int[] {-r, r - off};
        }
    }

    /** "done" chunk işlendiğinde tamamen biten en büyük halka yarıçapı (hiç yoksa -1). */
    public static int completedRadius(long done) {
        if (done <= 0L) {
            return -1;
        }
        int k = (int) ((Math.sqrt((double) done) - 1.0) / 2.0);
        if (k < 0) {
            k = 0;
        }
        while ((2L * k + 3L) * (2L * k + 3L) <= done) {
            k++;
        }
        while (k >= 0 && (2L * k + 1L) * (2L * k + 1L) > done) {
            k--;
        }
        return k;
    }
}
