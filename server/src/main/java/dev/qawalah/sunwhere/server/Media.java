package dev.qawalah.sunwhere.server;

import io.javalin.http.Context;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

/** The pictures (0.11: their own class): checked and cleaned as they come, kept in a folder, streamed as they go. */
final class Media {
    static {
        System.setProperty("java.awt.headless", "true");
        ImageIO.setUseCache(false);
    }

    static final int SIDE_MAX = 4000, PIXELS_MAX = 12_000_000;
    private final Config cfg;
    private final Path root;

    Media(Config cfg) throws IOException {
        this.cfg = cfg;
        root = cfg.dataDir.resolve("media");
        Files.createDirectories(root);
    }

    Path guide(String guide, String name) { return root.resolve(guide).resolve(name); }

    Path photo(String guide, int n) { return guide(guide, "photo-" + n + ".jpg"); }

    Path avatar(String account) { return root.resolve("avatars").resolve(account + ".jpg"); }

    Path result(String id) { return root.resolve("results").resolve(id + ".jpg"); }

    void deleteGuide(String guide) throws IOException {
        Path d = root.resolve(guide);
        if (!Files.isDirectory(d)) return;
        try (Stream<Path> s = Files.list(d)) {
            for (Path p : s.toList()) Files.deleteIfExists(p);
        }
        Files.deleteIfExists(d);
    }

    // ---- coming in

    /** Whether the disk is so full that nothing more is taken in. */
    boolean full() throws IOException { return Files.getFileStore(root).getUsableSpace() < cfg.minFreeBytes; }

    /** Writes a picture for an account, or says why not: the server's disk, or the account's own share of it, is full. */
    void keep(Store store, String account, Path p, byte[] b) throws IOException {
        if (full()) {
            Errors.add("The disk is nearly full: pictures are refused.");
            throw new ApiError(507, "The server is full. Try again later.");
        }
        if (bytesOf(store, account) + b.length > cfg.bytesPerAccount)
            throw new ApiError(507, "Your pictures take all the room an account has. Take a guide or a photo down first.");
        Files.createDirectories(p.getParent());
        Path tmp = p.resolveSibling(p.getFileName() + "." + java.util.UUID.randomUUID() + ".tmp");   // its own: the same picture can come twice at once
        try {
            Files.write(tmp, b);
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** What an account's pictures take: its guides' folders, its results and its avatar. */
    private long bytesOf(Store store, String account) throws IOException {
        long n = size(avatar(account));
        for (var r : store.rows("SELECT id FROM guide WHERE owner=?", account)) {
            Path d = root.resolve((String) r.get("id"));
            if (!Files.isDirectory(d)) continue;
            try (Stream<Path> s = Files.list(d)) {
                for (Path p : s.toList()) n += size(p);
            }
        }
        for (var r : store.rows("SELECT id FROM result WHERE account=? AND photo>0", account)) n += size(result((String) r.get("id")));
        return n;
    }

    private static long size(Path p) throws IOException { return Files.isRegularFile(p) ? Files.size(p) : 0; }

    /**
     * The picture as it may be kept: it opens, it is no bigger than 4000 px a side and 12 MP, and what is not picture (the place, the
     * camera, words) is left out. The pixels are not touched, so nothing is lost. {@code type} is "jpeg" or "png".
     */
    static byte[] clean(byte[] b, String type) {
        byte[] out = type.equals("jpeg") ? jpeg(b) : png(b);
        if (out == null || !opens(out, type)) throw ApiError.bad("That picture does not open. Send it as a " + type.toUpperCase() + ".");
        return out;
    }

    /** One at a time: an open picture is the biggest thing this server ever holds. */
    private static synchronized boolean opens(byte[] b, String type) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return false;
            ImageReader r = it.next();
            try {
                if (!r.getFormatName().equalsIgnoreCase(type)) return false;
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if (w > SIDE_MAX || h > SIDE_MAX || (long) w * h > PIXELS_MAX) throw ApiError.bad("A picture is at most 4000 pixels a side and 12 megapixels.");
                ImageReadParam p = r.getDefaultReadParam();
                int step = Math.max(1, Math.min(w, h) / 64);                    // read whole, kept small
                p.setSourceSubsampling(step, step, 0, 0);
                r.read(0, p);
                return true;
            } finally {
                r.dispose();
            }
        } catch (ApiError e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** A JPEG without its notes (EXIF, XMP, comments; the colour profile stays) and without anything after its end; null when it is broken. */
    private static byte[] jpeg(byte[] b) {
        if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
        out.write(b, 0, 2);
        int i = 2;
        while (i + 3 < b.length || i + 1 < b.length && (b[i + 1] & 0xFF) == 0xD9) {
            if ((b[i] & 0xFF) != 0xFF) return null;
            int m = b[i + 1] & 0xFF;
            if (m == 0xFF) { i++; continue; }                                   // padding
            if (m == 0xD9) {
                out.write(b, i, 2);
                return out.toByteArray();
            }
            int len = (b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF, end = i + 2 + len;
            if (len < 2 || end > b.length) return null;
            boolean profile = m == 0xE2 && len > 14 && new String(b, i + 4, 11, java.nio.charset.StandardCharsets.ISO_8859_1).equals("ICC_PROFILE");
            boolean note = m >= 0xE1 && m <= 0xEF && m != 0xEE && !profile || m == 0xFE;
            if (m == 0xDA) {                                                    // the picture itself, up to the next real marker
                while (end + 1 < b.length && !((b[end] & 0xFF) == 0xFF && (b[end + 1] & 0xFF) != 0 && !((b[end + 1] & 0xF8) == 0xD0))) end++;
            }
            if (!note) out.write(b, i, end - i);
            i = end;
        }
        return null;
    }

    private static final java.util.Set<String> CHUNKS = java.util.Set.of("IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "pHYs");

    /** A PNG with only the parts that make the picture, up to its end; null when it is broken. */
    private static byte[] png(byte[] b) {
        if (b.length < 20 || (b[0] & 0xFF) != 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G') return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
        out.write(b, 0, 8);
        int i = 8;
        while (i + 12 <= b.length) {
            long len = ((long) (b[i] & 0xFF) << 24) | (b[i + 1] & 0xFF) << 16 | (b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF;
            if (i + 12 + len > b.length) return null;
            String t = new String(b, i + 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (CHUNKS.contains(t)) out.write(b, i, (int) len + 12);
            if (t.equals("IEND")) return out.toByteArray();
            i += (int) len + 12;
        }
        return null;
    }

    // ---- going out

    /**
     * Streams a picture. {@code open}: anyone may keep it; else only the one who asked. An address with ?v= never changes, so it is
     * kept for good; the others are asked about again after an hour, and answered 304 when they are the same.
     */
    static void send(Context ctx, Path p, String type, boolean open) throws IOException {
        if (!Files.isRegularFile(p)) throw ApiError.notFound();
        BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
        String tag = "\"" + Long.toString(a.size(), 36) + "-" + Long.toString(a.lastModifiedTime().toMillis(), 36) + "\"";
        String keep = open ? "public" : "private";
        ctx.contentType(type).header("ETag", tag).header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", open && ctx.queryParam("v") != null ? "public, max-age=31536000, immutable" : keep + ", max-age=3600");
        String has = ctx.header("If-None-Match");
        if (has != null && List.of(has.replace("W/", "").split("\\s*,\\s*")).contains(tag)) {
            ctx.status(304);
            return;
        }
        ctx.res().setContentLengthLong(a.size());
        ctx.result(Files.newInputStream(p));
    }
}
