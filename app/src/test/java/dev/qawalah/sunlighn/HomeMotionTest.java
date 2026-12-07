package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 5.8: Home's entrance, once a launch. Frames drawn to {@code app/build/screens/home-entrance.png}; at the end every row is
 * settled (fully shown, in its place), so nothing is left half faded.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeMotionTest {
    @Test public void homeSettlesInOnceAndEndsSettled() throws Exception {
        HomeScreen.entranceInTests = true;
        try {
            Activity a = Robolectric.buildActivity(Activity.class).setup().get();
            HomeScreen.Host host = new HomeScreen.Host() {
                @Override public void startTool(int tool) { }
                @Override public void continueTool() { }
                @Override public void setMoon(boolean moon) { }
                @Override public void showSaved() { }
                @Override public void showPeople() { }
                @Override public void showSettings() { }
                @Override public void showHelp() { }
                @Override public void showChooser() { }
                @Override public void ask(String words) { }
            };
            HomeScreen home = new HomeScreen(a, new Ui.Palette(a), host);
            home.setInsets(Ui.dp(a, 24), Ui.dp(a, 16));
            home.refresh(false, null);
            a.setContentView(home);
            ShadowLooper.idleMainLooper();
            View root = home;
            int w = Ui.dp(a, 360), h = Ui.dp(a, 780);
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
            long[] at = {0, 120, 240, 360, 520, 1200};
            Bitmap sheet = Bitmap.createBitmap(w * at.length / 2, h / 2, Bitmap.Config.ARGB_8888);
            Canvas all = new Canvas(sheet);
            for (int f = 0; f < at.length; f++) {
                home.poseForTest(at[f]);
                Bitmap one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas oc = new Canvas(one);
                oc.drawColor(new Ui.Palette(a).bg);
                root.draw(oc);
                all.save();
                all.translate(f * w / 2f, 0);
                all.scale(0.5f, 0.5f);
                all.drawBitmap(one, 0, 0, null);
                all.restore();
            }
            File dir = new File("build/screens");
            dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(new File(dir, "home-entrance.png"))) {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            assertTrue("still moving at 700 ms", home.poseForTest(700));
            assertTrue("settled by 1.2 s", !home.poseForTest(1200));
            ViewGroup scroll = (ViewGroup) home.getChildAt(0);
            ViewGroup content = (ViewGroup) scroll.getChildAt(0);
            assertTrue(content.getChildCount() > 3);
            for (int i = 0; i < content.getChildCount(); i++) {
                assertEquals("row " + i + " fully shown", 1f, content.getChildAt(i).getAlpha(), 0.001f);
                assertEquals("row " + i + " in its place", 0f, content.getChildAt(i).getTranslationY(), 0.001f);
            }
        } finally {
            HomeScreen.entranceInTests = false;
        }
    }
}
