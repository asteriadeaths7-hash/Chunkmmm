package tr.chunkyardimci;

/** Üretim hızı modları. */
public enum Mod {
    //        komut        ad               bütçe(ms) dinlenme gated  sağlık(ms) tek chunk
    YAVAS("yavas", "yavaş", 4L, 7.0, true, 38.0, true),
    NORMAL("normal", "normal", 15L, 2.0, true, 44.0, true),
    TAM("tam", "tam güç", 60L, 0.0, false, 0.0, false),
    HIZLANDIR("hizlandir", "hızlandırılmış", 250L, 0.0, false, 0.0, false);

    public final String anahtar;
    public final String ad;
    /** Bir sunucu tick'inde üretime ayrılacak en fazla süre (yaklaşık). */
    public final long butceMs;
    /** Bir chunk t sürdüyse, bir sonrakine başlamadan önce t * dinlenme kadar bekle. */
    public final double dinlenme;
    /** Sunucu tick süresi yüksekse (lag) üretimi beklet. */
    public final boolean kapili;
    public final double saglikEsikMs;
    /** Tick başına en fazla bir yeni chunk üret. */
    public final boolean tekSeferde;

    Mod(String anahtar, String ad, long butceMs, double dinlenme, boolean kapili,
        double saglikEsikMs, boolean tekSeferde) {
        this.anahtar = anahtar;
        this.ad = ad;
        this.butceMs = butceMs;
        this.dinlenme = dinlenme;
        this.kapili = kapili;
        this.saglikEsikMs = saglikEsikMs;
        this.tekSeferde = tekSeferde;
    }

    public static Mod bul(String anahtar) {
        for (Mod m : values()) {
            if (m.anahtar.equals(anahtar)) {
                return m;
            }
        }
        return YAVAS;
    }
}
