package dev.qawalah.sunlighn;

import static org.junit.Assert.assertNotEquals;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 6.33: How you want it's four ready-made pictures, the sun's and the moon's, drawn as tiles to
 * {@code app/build/screens/presets.png} to be looked at. Each must draw the subject (dark or lit) over its sky.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PresetsArtTest {
    @Test public void everyPresetDrawsItsScene() throws Exception {
        Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Ui.Palette p = new Ui.Palette(c);
        int w = Ui.dp(c, 360);
        Bitmap sheet = Bitmap.createBitmap(w, Ui.dp(c, 520), Bitmap.Config.ARGB_8888);
        Canvas all = new Canvas(sheet);
        all.drawColor(p.bg);
        int y = Ui.dp(c, 16);
        for (boolean moon : new boolean[]{false, true}) {
            View grid = Presets.grid(c, p, moon, 0, k -> {});
            grid.measure(View.MeasureSpec.makeMeasureSpec(w - Ui.dp(c, 32), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            grid.layout(0, 0, grid.getMeasuredWidth(), grid.getMeasuredHeight());
            all.save();
            all.translate(Ui.dp(c, 16), y);
            grid.draw(all);
            all.restore();
            y += grid.getMeasuredHeight() + Ui.dp(c, 16);
            for (int k = 0; k < 4; k++) {
                View pic = Presets.picture(c, p, moon, k);
                int pw = Ui.dp(c, 160), ph = Ui.dp(c, 84);
                pic.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY));
                pic.layout(0, 0, pw, ph);
                Bitmap one = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
                pic.draw(new Canvas(one));
                int x = k == 3 ? (int) (pw * 0.66f) : pw / 2;     // the tower's middle
                assertNotEquals("preset " + k + (moon ? " (moon)" : "") + " drew its subject",
                        one.getPixel(x, (int) (ph * 0.7f)), one.getPixel(Ui.dp(c, 4), Ui.dp(c, 4)));
            }
        }
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, "presets.png"))) {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
