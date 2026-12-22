package dev.qawalah.sunwhere.server;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Small real pictures for the tests (0.11: what does not open is refused). */
final class Pictures {
    private Pictures() {}

    static final byte[] JPEG = make("jpg", 48, 32), PNG = make("png", 48, 32);

    static byte[] make(String type, int w, int h) {
        try {
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < Math.min(w, h); i++) im.setRGB(i, i, 0xD9640A);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(im, type, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
