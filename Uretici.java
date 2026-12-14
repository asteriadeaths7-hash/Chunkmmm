package tr.chunkyardimci;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Chunk üretim motoru: tick başına bütçeli üretim, kalıcı ilerleme, sınır uyarısı, komutlar. */
public final class Uretici {
    private static final Logger LOG = LoggerFactory.getLogger("chunk-yardimci");

    /** Çökme ihtimaline karşı açılışta bu kadar chunk geri sarılır (var olanlar hızla atlanır). */
    private static final long GERI_SAR = 4096L;

    private static MinecraftServer server;
    private static Gorev gorev;
    private static Path kokDizin;
    private static Path durumDosyasi;

    private static long tickBasiNs;
    private static double tickOrtalamaMs = 20.0;
    private static long tickSayaci;
    private static long sonrakiIzinNs;
    private static boolean degisti;

    private static long oturumYeni;
    private static long oturumMevcut;
    private static long hizSonNs;
    private static long hizSonDone;
    private static double hiz;

    private static final Map<UUID, Integer> SINIR_SEVIYESI = new HashMap<>();

    private Uretici() {}

    // ------------------------------------------------------------------ yaşam döngüsü

    public static void sunucuAcildi(MinecraftServer s) {
        server = s;
        kokDizin = s.getSavePath(WorldSavePath.ROOT);
        durumDosyasi = kokDizin.resolve("chunkyardimci.properties");
        gorev = Gorev.yukle(durumDosyasi);
        sayaclariSifirla();
        if (gorev != null) {
            if (gorev.bitti()) {
                gorev.calisiyor = false;
            } else {
                gorev.done = Math.max(0L, gorev.done - GERI_SAR);
            }
            degisti = true;
            LOG.info("Kayıtlı üretim görevi bulundu: {} chunk (en yüksek), çalışıyor={}",
                    Math.max(gorev.done, gorev.enYuksek), gorev.calisiyor);
        }
    }

    public static void sunucuKapaniyor(MinecraftServer s) {
        if (s != server) {
            return;
        }
        kaydet();
        gorev = null;
        server = null;
        SINIR_SEVIYESI.clear();
    }

    private static void sayaclariSifirla() {
        oturumYeni = 0L;
        oturumMevcut = 0L;
        hiz = 0.0;
        hizSonNs = 0L;
        hizSonDone = 0L;
        sonrakiIzinNs = 0L;
        tickOrtalamaMs = 20.0;
        tickSayaci = 0L;
        tickBasiNs = 0L;
        SINIR_SEVIYESI.clear();
    }

    // ------------------------------------------------------------------ tick

    public static void tickBasi() {
        tickBasiNs = System.nanoTime();
    }

    public static void tickSonu(MinecraftServer s) {
        if (server == null || s != server) {
            return;
        }
        long simdi = System.nanoTime();
        if (tickBasiNs != 0L) {
            double ms = (simdi - tickBasiNs) / 1_000_000.0;
            tickOrtalamaMs = tickOrtalamaMs * 0.9 + ms * 0.1;
        }
        tickSayaci++;
        Gorev g = gorev;
        if (g != null && g.calisiyor && !g.bitti()) {
            isle(g, simdi);
        }
        if (tickSayaci % 20L == 0L) {
            hizGuncelle();
            if (g != null) {
                sinirKontrol(g);
            }
        }
        if (tickSayaci % 600L == 0L && degisti) {
            kaydet();
        }
    }

    private static void isle(Gorev g, long ilkNs) {
        ServerWorld w = dunya(g.dim);
        if (w == null) {
            return;
        }
        Mod m = Mod.bul(g.mod);
        long toplam = g.toplam();
        Path bolge = RegionCheck.regionDir(kokDizin, g.dim);
        boolean saglikli = tickOrtalamaMs < m.saglikEsikMs;
        long butceNs = m.butceMs * 1_000_000L;
        long baslangic = g.done;
        try {
            while (g.done < toplam) {
                int[] p = Spiral.at(g.done);
                int x = g.cx + p[0];
                int z = g.cz + p[1];
                if (RegionCheck.isFull(bolge, x, z)) {
                    g.done++;
                    oturumMevcut++;
                } else {
                    long t0 = System.nanoTime();
                    if (m.kapili && (!saglikli || t0 < sonrakiIzinNs)) {
                        break;
                    }
                    w.getChunkManager().getChunk(x, z, ChunkStatus.FULL, true);
                    long t1 = System.nanoTime();
                    g.done++;
                    oturumYeni++;
                    sonrakiIzinNs = t1 + (long) (m.dinlenme * (double) (t1 - t0));
                    if (m.tekSeferde) {
                        break;
                    }
                }
                if (System.nanoTime() - ilkNs >= butceNs) {
                    break;
                }
            }
        } catch (RuntimeException e) {
            g.calisiyor = false;
            LOG.error("Chunk üretimi hata verdi, görev duraklatıldı", e);
            yayin("[Chunk] Üretimde hata oluştu, görev duraklatıldı. Ayrıntı: latest.log. Devam için /cy devam",
                    Formatting.RED);
            kaydet();
            return;
        }
        if (g.done != baslangic) {
            degisti = true;
        }
        if (g.done > g.enYuksek) {
            g.enYuksek = g.done;
        }
        if (g.done >= toplam) {
            bitir(g);
        }
    }

    private static void bitir(Gorev g) {
        g.calisiyor = false;
        g.done = g.toplam();
        g.enYuksek = g.done;
        kaydet();
        yayin("[Chunk] Üretim tamamlandı: " + g.toplam() + " chunk hazır (yarıçap " + g.radius
                + " chunk, ~" + (g.radius * 16) + " blok).", Formatting.GREEN);
    }

    private static void hizGuncelle() {
        Gorev g = gorev;
        long simdi = System.nanoTime();
        if (g != null && g.calisiyor && hizSonNs != 0L) {
            double dt = (simdi - hizSonNs) / 1_000_000_000.0;
            if (dt > 0.0) {
                double anlik = Math.max(0.0, (g.done - hizSonDone) / dt);
                hiz = hiz * 0.8 + anlik * 0.2;
            }
        } else {
            hiz = 0.0;
        }
        hizSonNs = simdi;
        hizSonDone = g == null ? 0L : g.done;
    }

    // ------------------------------------------------------------------ sınır uyarısı

    private static void sinirKontrol(Gorev g) {
        if (!g.uyari) {
            return;
        }
        int k = Spiral.completedRadius(g.enYuksek);
        if (k < 0) {
            return;
        }
        double merkezX = g.cx * 16.0 + 8.0;
        double merkezZ = g.cz * 16.0 + 8.0;
        double kenar = k * 16.0 + 8.0;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!p.getWorld().getRegistryKey().getValue().toString().equals(g.dim)) {
                continue;
            }
            double d = kenar - Math.max(Math.abs(p.getX() - merkezX), Math.abs(p.getZ() - merkezZ));
            int sev = d < 0.0 ? 4 : d <= 100.0 ? 3 : d <= 200.0 ? 2 : d <= 300.0 ? 1 : 0;
            Integer onceki = SINIR_SEVIYESI.get(p.getUuid());
            int once = onceki == null ? 0 : onceki;
            if (sev > once) {
                long kalan = Math.round(d);
                if (sev == 4) {
                    p.sendMessage(Text.literal("[Chunk] Üretilmiş alanın dışındasın; yeni chunklar üretiliyor, kasma olabilir.")
                            .formatted(Formatting.RED), false);
                } else if (sev == 3) {
                    p.sendMessage(Text.literal("[Chunk] Üretilmiş alanın sınırına sadece ~" + kalan
                            + " blok kaldı! Ötesi yeni üretilecek, kasabilir.").formatted(Formatting.RED), false);
                } else {
                    p.sendMessage(Text.literal("[Chunk] Üretilmiş alanın sınırına ~" + kalan + " blok kaldı.")
                            .formatted(sev == 2 ? Formatting.GOLD : Formatting.YELLOW), false);
                }
            }
            SINIR_SEVIYESI.put(p.getUuid(), sev);
        }
    }

    // ------------------------------------------------------------------ komutlar

    public static int baslat(ServerCommandSource src, int yaricap, Integer xBlok, Integer zBlok) {
        if (server == null) {
            return hata(src, "Sunucu hazır değil.");
        }
        ServerWorld w = src.getWorld();
        Vec3d konum = src.getPosition();
        int cx;
        int cz;
        if (xBlok == null || zBlok == null) {
            cx = ((int) Math.floor(konum.x)) >> 4;
            cz = ((int) Math.floor(konum.z)) >> 4;
        } else {
            cx = xBlok >> 4;
            cz = zBlok >> 4;
        }
        Gorev g = new Gorev();
        g.dim = w.getRegistryKey().getValue().toString();
        g.cx = cx;
        g.cz = cz;
        g.radius = yaricap;
        g.done = 0L;
        g.enYuksek = 0L;
        g.mod = Mod.YAVAS.anahtar;
        g.calisiyor = true;
        g.uyari = true;
        gorev = g;
        sayaclariSifirla();
        kaydet();
        bilgi(src, "Üretim başladı. Merkez: " + (cx * 16 + 8) + ", " + (cz * 16 + 8) + " | yarıçap: " + yaricap
                + " chunk (~" + (yaricap * 16) + " blok) | toplam: " + g.toplam() + " chunk | mod: yavaş.",
                Formatting.GREEN);
        bilgi(src, "Hızı değiştirmek için: /cy yavas, /cy normal, /cy tam, /cy hizlandir. Durum: /cy durum",
                Formatting.GRAY);
        bilgi(src, "Daha önce üretilmiş alanlar diskten kontrol edilip hızla atlanır.", Formatting.GRAY);
        if (FabricLoader.getInstance().isModLoaded("chunky")) {
            bilgi(src, "Uyarı: Chunky yüklü. İkisini aynı anda çalıştırma; Chunky görevini /chunky pause ile durdur.",
                    Formatting.YELLOW);
        }
        return 1;
    }

    public static int modAyarla(ServerCommandSource src, Mod m) {
        Gorev g = gorev;
        if (g == null || !g.gecerli()) {
            return hata(src, "Aktif görev yok. Önce: /cy baslat <yaricap>");
        }
        if (g.bitti()) {
            return hata(src, "Görev zaten tamamlandı. Yeni alan için: /cy baslat <yaricap>");
        }
        g.mod = m.anahtar;
        g.calisiyor = true;
        sonrakiIzinNs = 0L;
        kaydet();
        bilgi(src, "Mod: " + m.ad + " | üretim devam ediyor.", Formatting.GREEN);
        if (m == Mod.TAM || m == Mod.HIZLANDIR) {
            bilgi(src, "Sunucu TPS'i belirgin düşer. FPS sınırını 10'a, görüş ve simülasyon mesafesini en aza indir.",
                    Formatting.GRAY);
        }
        return 1;
    }

    public static int dur(ServerCommandSource src) {
        Gorev g = gorev;
        if (g == null || !g.gecerli()) {
            return hata(src, "Aktif görev yok.");
        }
        g.calisiyor = false;
        kaydet();
        bilgi(src, "Duraklatıldı. İlerleme kayıtlı (" + Math.max(g.done, g.enYuksek)
                + " chunk). Devam için: /cy devam", Formatting.YELLOW);
        return 1;
    }

    public static int devam(ServerCommandSource src) {
        Gorev g = gorev;
        if (g == null || !g.gecerli()) {
            return hata(src, "Aktif görev yok. Önce: /cy baslat <yaricap>");
        }
        if (g.bitti()) {
            return hata(src, "Görev zaten tamamlandı.");
        }
        g.calisiyor = true;
        sonrakiIzinNs = 0L;
        kaydet();
        bilgi(src, "Üretim devam ediyor (mod: " + Mod.bul(g.mod).ad + ").", Formatting.GREEN);
        return 1;
    }

    public static int iptal(ServerCommandSource src) {
        if (gorev == null) {
            return hata(src, "Aktif görev yok.");
        }
        gorev = null;
        SINIR_SEVIYESI.clear();
        try {
            Files.deleteIfExists(durumDosyasi);
        } catch (IOException e) {
            LOG.warn("Durum dosyası silinemedi", e);
        }
        bilgi(src, "Görev iptal edildi. Üretilmiş chunklar dünyada kalır.", Formatting.YELLOW);
        return 1;
    }

    public static int uyari(ServerCommandSource src, boolean ac) {
        Gorev g = gorev;
        if (g == null || !g.gecerli()) {
            return hata(src, "Aktif görev yok.");
        }
        g.uyari = ac;
        kaydet();
        bilgi(src, ac ? "Sınır uyarıları açıldı." : "Sınır uyarıları kapatıldı.", Formatting.GREEN);
        return 1;
    }

    public static int durum(ServerCommandSource src) {
        Gorev g = gorev;
        if (g == null || !g.gecerli()) {
            return hata(src, "Aktif bir üretim görevi yok. Başlatmak için: /cy baslat <yaricap>");
        }
        long toplam = g.toplam();
        long sayi = Math.max(g.done, g.enYuksek);
        double yuzde = toplam == 0L ? 0.0 : sayi * 100.0 / toplam;
        String durumYazi = g.bitti() ? "Tamamlandı!" : g.calisiyor ? "Devam ediyor." : "Duraklatıldı.";
        Formatting renk = g.bitti() || g.calisiyor ? Formatting.GREEN : Formatting.YELLOW;
        bilgi(src, sayi + " chunk indirildi. " + durumYazi, renk);
        String eta = "-";
        if (g.calisiyor && !g.bitti() && hiz > 0.05) {
            eta = "~" + sure((long) ((toplam - g.done) / hiz));
        }
        bilgi(src, String.format(Locale.ROOT,
                "Hedef: %d chunk (%%%.2f) | yarıçap: %d chunk (~%d blok) | merkez: %d, %d",
                toplam, yuzde, g.radius, g.radius * 16, g.cx * 16 + 8, g.cz * 16 + 8), Formatting.GRAY);
        bilgi(src, String.format(Locale.ROOT,
                "Mod: %s | hız: %.1f chunk/sn | kalan: %s | bu oturum: %d yeni, %d zaten hazır",
                Mod.bul(g.mod).ad, hiz, eta, oturumYeni, oturumMevcut), Formatting.GRAY);
        return 1;
    }

    // ------------------------------------------------------------------ yardımcılar

    private static ServerWorld dunya(String dim) {
        for (ServerWorld w : server.getWorlds()) {
            if (w.getRegistryKey().getValue().toString().equals(dim)) {
                return w;
            }
        }
        return null;
    }

    private static void kaydet() {
        Gorev g = gorev;
        if (g != null && durumDosyasi != null) {
            if (!g.kaydet(durumDosyasi)) {
                LOG.warn("Görev durumu kaydedilemedi: {}", durumDosyasi);
            }
        }
        degisti = false;
    }

    private static void yayin(String metin, Formatting renk) {
        if (server != null) {
            server.getPlayerManager().broadcast(Text.literal(metin).formatted(renk), false);
        }
    }

    private static void bilgi(ServerCommandSource src, String metin, Formatting renk) {
        src.sendFeedback(() -> Text.literal(metin).formatted(renk), false);
    }

    private static int hata(ServerCommandSource src, String metin) {
        src.sendError(Text.literal(metin));
        return 0;
    }

    private static String sure(long sn) {
        if (sn < 60L) {
            return sn + " sn";
        }
        long dk = sn / 60L;
        if (dk < 60L) {
            return dk + " dk";
        }
        long sa = dk / 60L;
        if (sa < 48L) {
            return sa + " sa " + (dk % 60L) + " dk";
        }
        return (sa / 24L) + " gün";
    }
}
