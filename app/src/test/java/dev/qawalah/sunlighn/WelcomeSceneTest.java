package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 6.8: Welcome's animated picture at its moments (the pin, the line, the sun lined up, dusk, the moon lined up), drawn to
 * {@code app/build/screens/welcome-anim.png} to be looked at. The sun lined up is amber at its place; the moon's moment
 * has a night sky.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WelcomeSceneTest {
    @Test public void theSunThenTheMoonSitOnTheTower() throws Exception {
        Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Ui.Palette p = new Ui.Palette(c);
        Welcome.Scene scene = new Welcome.Scene(c, p);
        int w = Ui.dp(c, 360), h = Ui.dp(c, 340);
        scene.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        scene.layout(0, 0, w, h);
        float[] at = {0.8f, 2.2f, 3.4f, 5.2f, 7.0f, 8.6f, 10.4f, 12.6f};
        Bitmap sheet = Bitmap.createBitmap(w * 4, h * 2, Bitmap.Config.ARGB_8888);
        Canvas all = new Canvas(sheet);
        for (int i = 0; i < at.length; i++) {
            scene.at = at[i];
            Bitmap one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            scene.draw(new Canvas(one));
            all.drawBitmap(one, (i % 4) * w, (i / 4) * h, null);
            if (at[i] == 5.2f) {       // lined up: the sun's amber sits over the tower's top (right of the middle)
                boolean amber = false;
                for (int x = w / 2; x < w * 0.85f && !amber; x += 4)
                    for (int y = h / 8; y < h * 0.6f && !amber; y += 4) amber = near(one.getPixel(x, y), p.amber);
                assertTrue("the sun is drawn by the tower", amber);
            }
            if (at[i] == 10.4f) {      // night: the sky's top is dark
                int px = one.getPixel(w / 10, h / 12);
                assertTrue("a night sky at the moon's moment", Color.red(px) + Color.green(px) + Color.blue(px) < 200);
            }
        }
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, "welcome-anim.png"))) {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private static boolean near(int a, int b) {
        return Math.abs(Color.red(a) - Color.red(b)) < 12 && Math.abs(Color.green(a) - Color.green(b)) < 12
                && Math.abs(Color.blue(a) - Color.blue(b)) < 12;
    }
}
