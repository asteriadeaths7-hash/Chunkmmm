package tr.chunkyardimci;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/** Üretim görevinin kalıcı durumu (dünya klasöründe chunkyardimci.properties). */
public final class Gorev {
    public String dim = "";
    public int cx;
    public int cz;
    public int radius;
    /** Sırayla işlenen chunk sayısı (geri sarılabilir). */
    public long done;
    /** Ulaşılan en yüksek "done" (sınır uyarısı için, geri sarılmaz). */
    public long enYuksek;
    public String mod = "yavas";
    public boolean calisiyor;
    public boolean uyari = true;

    public boolean gecerli() {
        return radius > 0 && dim != null && !dim.isEmpty();
    }

    public long toplam() {
        return Spiral.total(radius);
    }

    public boolean bitti() {
        return gecerli() && done >= toplam();
    }

    public static Gorev yukle(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (IOException e) {
            return null;
        }
        try {
            Gorev g = new Gorev();
            g.dim = p.getProperty("dim", "");
            g.cx = Integer.parseInt(p.getProperty("cx", "0"));
            g.cz = Integer.parseInt(p.getProperty("cz", "0"));
            g.radius = Integer.parseInt(p.getProperty("radius", "0"));
            g.done = Long.parseLong(p.getProperty("done", "0"));
            g.enYuksek = Long.parseLong(p.getProperty("enYuksek", String.valueOf(g.done)));
            g.mod = p.getProperty("mod", "yavas");
            g.calisiyor = Boolean.parseBoolean(p.getProperty("calisiyor", "false"));
            g.uyari = Boolean.parseBoolean(p.getProperty("uyari", "true"));
            if (g.done < 0L) {
                g.done = 0L;
            }
            if (g.enYuksek < g.done) {
                g.enYuksek = g.done;
            }
            return g.gecerli() ? g : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public boolean kaydet(Path file) {
        Properties p = new Properties();
        p.setProperty("dim", dim);
        p.setProperty("cx", String.valueOf(cx));
        p.setProperty("cz", String.valueOf(cz));
        p.setProperty("radius", String.valueOf(radius));
        p.setProperty("done", String.valueOf(done));
        p.setProperty("enYuksek", String.valueOf(enYuksek));
        p.setProperty("mod", mod);
        p.setProperty("calisiyor", String.valueOf(calisiyor));
        p.setProperty("uyari", String.valueOf(uyari));
        Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) {
                p.store(out, "Chunk Yardimci gorev durumu");
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
