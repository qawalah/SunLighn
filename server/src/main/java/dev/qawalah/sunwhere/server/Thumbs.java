package dev.qawalah.sunwhere.server;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Smaller pictures for the pages (0.11): a photo 800 px wide and the preview card as a JPEG, made the first time they are asked for
 * and kept beside the original; and the drawn preview for a page with no picture of its own. One at a time, so a big
 * photo never fills a small machine; what cannot be read is served as it came.
 */
final class Thumbs {
    static { System.setProperty("java.awt.headless", "true"); }

    private final Map<String, byte[]> drawn = new ConcurrentHashMap<>();

    /** The small copy's path, made if it is missing or older than the original; the original when it cannot be made. */
    Path small(Path original, Path small, int width) throws IOException {
        if (fresh(original, small)) return small;
        synchronized (this) {
            if (fresh(original, small)) return small;
            try {
                BufferedImage im = read(original, width);
                if (im == null) return original;
                Path tmp = small.resolveSibling(small.getFileName() + ".tmp");
                Files.write(tmp, jpeg(im));
                Files.move(tmp, small, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return small;
            } catch (IOException | RuntimeException e) {
                return original;
            }
        }
    }

    private static boolean fresh(Path original, Path small) throws IOException {
        return Files.isRegularFile(small) && Files.getLastModifiedTime(small).compareTo(Files.getLastModifiedTime(original)) >= 0;
    }

    /** {width, height} from the file's head, or null. */
    static int[] size(Path p) {
        try (ImageInputStream in = ImageIO.createImageInputStream(p.toFile())) {
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            ImageReader r = it.next();
            try {
                r.setInput(in, true, true);
                return new int[]{r.getWidth(0), r.getHeight(0)};
            } finally {
                r.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static BufferedImage read(Path p, int width) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(p.toFile())) {
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            ImageReader r = it.next();
            try {
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if ((long) w * h > 40_000_000L) return null;                     // too big to open here
                ImageReadParam q = r.getDefaultReadParam();
                int step = Math.max(1, w / (2 * width));                         // read at twice the size at most, then scale
                q.setSourceSubsampling(step, step, 0, 0);
                BufferedImage im = r.read(0, q);
                int tw = Math.min(width, im.getWidth()), th = Math.max(1, (int) Math.round((double) im.getHeight() * tw / im.getWidth()));
                BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = out.createGraphics();
                g.setColor(new Color(0xECEBE7));
                g.fillRect(0, 0, tw, th);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(im, 0, 0, tw, th, null);
                g.dispose();
                return out;
            } finally {
                r.dispose();
            }
        }
    }

    static byte[] jpeg(BufferedImage im) throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam q = w.getDefaultWriteParam();
            q.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            q.setCompressionQuality(0.82f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (javax.imageio.stream.ImageOutputStream o = ImageIO.createImageOutputStream(out)) {
                w.setOutput(o);
                w.write(null, new IIOImage(im, null, null), q);
            }
            return out.toByteArray();
        } finally {
            w.dispose();
        }
    }

    /**
     * The preview for a page with no picture of its own, 1200 x 675: the sky, the body at its height over a tower, a skyline. No
     * words (the preview's title says them) and nothing about the shot but its light, so the address gives nothing away.
     */
    byte[] sky(boolean moon, int alt) throws IOException {
        String key = (moon ? "m" : "s") + alt;
        byte[] kept = drawn.get(key);
        if (kept != null) return kept;
        synchronized (this) {
            byte[] out = jpeg(paint(moon, alt));
            drawn.put(key, out);
            return out;
        }
    }

    /** {@link #sky} before it is a JPEG. */
    static BufferedImage paint(boolean moon, int alt) {
        int w = 1200, h = 675, hz = 520;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        String[] c = Cover.sky(moon, alt);
        g.setPaint(new GradientPaint(0, 0, Color.decode(c[0]), 0, hz * 0.62f, Color.decode(c[1])));
        g.fillRect(0, 0, w, (int) (hz * 0.62) + 1);
        g.setPaint(new GradientPaint(0, hz * 0.62f, Color.decode(c[1]), 0, hz, Color.decode(c[2])));
        g.fillRect(0, (int) (hz * 0.62), w, h);
        double x = 600, y = hz - 62 - Math.max(-2, Math.min(alt, 45)) * 7.5, r = 62;
        for (int i = 12; i > 0; i--) {
            g.setColor(new Color(moon ? 0xC9 : 0xFF, moon ? 0xC2 : 0xE3, moon ? 0xEE : 0xA8, 12));
            double q = r + i * 12;
            g.fill(new Ellipse2D.Double(x - q, y - q, 2 * q, 2 * q));
        }
        g.setColor(Color.decode(moon ? "#EFECFA" : "#FFD98A"));
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
        Random rnd = new Random(41);
        g.setColor(Color.decode(moon ? "#12152A" : "#2A2634"));
        for (int bx = 0; bx < w; ) {
            int bw = 46 + rnd.nextInt(90), top = hz - 20 - rnd.nextInt(96);
            g.fillRect(bx, top, bw, h - top);
            bx += bw;
        }
        g.setColor(Color.decode(moon ? "#0B0D1C" : "#1A1722"));
        int top = (int) Math.max(150, Math.min(hz - 130, y + r - 12));
        g.fillPolygon(new int[]{570, 578, 600, 622, 630}, new int[]{h, hz - 60, top, hz - 60, h}, 5);
        g.dispose();
        return im;
    }

    private final Map<String, byte[]> cards = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) { return size() > 100; }
    };

    /** 0.12: a shared shot's or trip's preview ({@link LinkCard}), the last hundred kept. */
    synchronized byte[] card(String title, List<Moment> moments) throws IOException {
        String key = cardKey(title, moments);
        byte[] out = cards.get(key);
        if (out != null) return out;
        BufferedImage im;
        try {
            im = LinkCard.draw(title, moments);
        } catch (RuntimeException | LinkageError e) {        // a machine without its font files or library: the picture goes without words
            Errors.add("A link's picture has no words: " + e);
            im = LinkCard.sky(moments.isEmpty() ? null : moments.get(0));
        }
        cards.put(key, out = jpeg(im));
        return out;
    }

    /** What the picture says: another when a time zone was found or a moment has passed since. */
    static String cardKey(String title, List<Moment> moments) {
        StringBuilder b = new StringBuilder(title);
        for (Moment m : moments) b.append('\n').append(m.shot.code).append(' ').append(m.at).append(' ').append(m.zone);
        return Text.hash(b.toString()).substring(0, 20);
    }
}
