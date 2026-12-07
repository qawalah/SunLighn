package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;

/**
 * 5.7: the AI planner's working scene, every stage at a few moments (the slide in, then the stage's own loop), drawn to
 * {@code app/build/screens/planner-anim-*.png} to be looked at. Each frame must draw something in the stage's middle.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PlannerAnimTest {
    @Test public void everyStageDrawsItsIconAndSlidesIn() throws Exception {
        for (boolean moon : new boolean[]{false, true}) {
            Context c = ApplicationProvider.getApplicationContext();
            PlannerAnim anim = new PlannerAnim(c, new Ui.Palette(c), moon);
            int w = Ui.dp(c, 328), h = Ui.dp(c, 168);
            anim.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            anim.layout(0, 0, w, h);
            long[] at = {0, 150, 330, 700, 1500, 2600};
            Bitmap sheet = Bitmap.createBitmap(w * at.length, h * PlannerAnim.STAGES, Bitmap.Config.ARGB_8888);
            Canvas all = new Canvas(sheet);
            all.drawColor(new Ui.Palette(c).bg);
            for (int s = 0; s < PlannerAnim.STAGES; s++) {
                anim.setStep(s);
                long done = 0;
                for (int f = 0; f < at.length; f++) {
                    ShadowSystemClock.advanceBy(Duration.ofMillis(at[f] - done));
                    done = at[f];
                    Bitmap one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    anim.draw(new Canvas(one));
                    if (f == at.length - 1) {          // settled: the icon's disc is in the middle
                        int px = one.getPixel(w / 2, (int) (h * 0.36f));
                        assertTrue("stage " + s + " drew its disc", Color.alpha(px) > 200);
                    }
                    all.drawBitmap(one, f * w, s * h, null);
                }
            }
            File dir = new File("build/screens");
            dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(new File(dir, "planner-anim-" + (moon ? "moon" : "sun") + ".png"))) {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
    }
}
