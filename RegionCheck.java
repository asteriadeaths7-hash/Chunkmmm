package tr.chunkyardimci;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Bir chunk'ın diskte (region/*.mca) zaten tam üretilmiş olup olmadığını
 * Minecraft sınıflarına dokunmadan, sadece dosyayı okuyarak anlar.
 * Böylece daha önce (Chunky ile veya oyunla) üretilmiş alanlar hızla atlanır.
 */
public final class RegionCheck {
    private static final byte[] FULL = "minecraft:full".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    private RegionCheck() {}

    /** Boyutun region klasörü. */
    public static Path regionDir(Path root, String dim) {
        switch (dim) {
            case "minecraft:overworld":
                return root.resolve("region");
            case "minecraft:the_nether":
                return root.resolve("DIM-1").resolve("region");
            case "minecraft:the_end":
                return root.resolve("DIM1").resolve("region");
            default:
                int i = dim.indexOf(':');
                String ns = i < 0 ? "minecraft" : dim.substring(0, i);
                String path = i < 0 ? dim : dim.substring(i + 1);
                return root.resolve("dimensions").resolve(ns).resolve(path).resolve("region");
        }
    }

    /** Chunk diskte var ve durumu "full" ise true. Emin olunamazsa false (yani normal yoldan yüklenir). */
    public static boolean isFull(Path regionDir, int cx, int cz) {
        Path f = regionDir.resolve("r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
        if (!Files.isRegularFile(f)) {
            return false;
        }
        try (RandomAccessFile raf = new RandomAccessFile(f.toFile(), "r")) {
            long len = raf.length();
            if (len < 8192L) {
                return false;
            }
            int idx = (cx & 31) + (cz & 31) * 32;
            raf.seek(4L * idx);
            int loc = raf.readInt();
            int offset = loc >>> 8;
            int sectors = loc & 0xFF;
            if (offset == 0 || sectors == 0) {
                return false;
            }
            long pos = offset * 4096L;
            if (pos + 5L > len) {
                return false;
            }
            raf.seek(pos);
            int length = raf.readInt();
            int comp = raf.readUnsignedByte();
            if (length <= 1 || length > sectors * 4096 || pos + 4L + length > len) {
                return false;
            }
            if ((comp & 128) != 0) {
                return false; // büyük (harici) chunk: normal yoldan yükle
            }
            byte[] data = new byte[length - 1];
            raf.readFully(data);
            byte[] nbt = decompress(comp, data);
            return nbt != null && contains(nbt, FULL);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static byte[] decompress(int type, byte[] data) throws IOException {
        InputStream in;
        switch (type) {
            case 1:
                in = new GZIPInputStream(new ByteArrayInputStream(data));
                break;
            case 2:
                in = new InflaterInputStream(new ByteArrayInputStream(data));
                break;
            case 3:
                return data;
            default:
                return null; // LZ4 vb.: desteklenmiyor, normal yoldan yüklenir
        }
        try (InputStream src = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(16384);
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = src.read(buf)) != -1) {
                total += n;
                if (total > MAX_BYTES) {
                    return null;
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    static boolean contains(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0; i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
