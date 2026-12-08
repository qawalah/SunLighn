package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** 5.20 (owner): a subject with a mapped outline is drawn in its own shape, not as a pictogram. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class OwnSubjectTest {
    @Test public void aWideLowSubjectIsDrawnInItsMappedShape() throws Exception {
        double lat = 29.9753, lon = 31.1376;                    // You, east of a long low block 150 m west
        double[] sub = Astro.destination(lat, lon, 270, 150);
        Buildings.Area a0 = new Buildings.Area(lat, lon, 270, Collections.emptyList());
        double se = a0.east(sub[1]), sn = a0.north(sub[0]);
        // a 60 m by 12 m footprint running east to west round the subject, height guessed
        Buildings.B own = new Buildings.B(new double[] {se - 6, se + 6, se + 6, se - 6},
                new double[] {sn - 30, sn - 30, sn + 30, sn + 30}, 9, true);
        Buildings.Area a = new Buildings.Area(lat, lon, 270, Collections.singletonList(own));
        Bitmap with = draw(a, lat, lon, sub, "61-own-subject"), without = draw(null, lat, lon, sub, "61-pictogram-subject");
        int cols = 0;      // columns where the two differ: the mapped block spreads 22 degrees, the pictogram a few
        for (int x = 0; x < with.getWidth(); x++)
            for (int y = 0; y < with.getHeight(); y++)
                if (with.getPixel(x, y) != without.getPixel(x, y)) { cols++; break; }
        assertTrue("the subject is drawn in its mapped shape across " + cols + " columns", cols > with.getWidth() / 4);
    }

    private Bitmap draw(Buildings.Area a, double lat, double lon, double[] sub, String name) throws Exception {
        FrameView v = new FrameView(RuntimeEnvironment.getApplication());
        v.setLens(35, true);
        v.setAim(270, 4, false);
        v.setSubject(270, 150, 20, 3, 270, false, -FrameMath.EYE);
        v.setBodies(250, 20, 0, -30, 0.5, true);
        if (a != null) v.setBuildings(a, lat, lon, sub[0], sub[1]);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1500, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 1500);
        Bitmap bm = Bitmap.createBitmap(1080, 1500, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bm));
        java.io.File dir = new java.io.File("build/screens");
        dir.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, name + ".png"))) {
            bm.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        return bm;
    }
}
