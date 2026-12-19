package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 6.8 (owner: "revise the tutorial reflecting the new app modes"): every guide, each card fitting a short phone with
 * larger words, its points never cut; each guide's cards drawn settled and on their way to
 * {@code app/build/screens/guide-<kind>.png}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h700dp-xxhdpi", fontScale = 1.15f)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AllGuidesTest {
    @Test public void everyGuideFitsAndIsDrawn() throws Exception {
        List<String> over = new ArrayList<>();   // 6.11: every card that does not fit, named, not only the first
        for (Tutorial.Kind kind : Tutorial.Kind.values()) {
            Activity a = Robolectric.buildActivity(Activity.class).setup().get();
            Tutorial g = new Tutorial(a, new Ui.Palette(a), kind, () -> { });
            a.setContentView(g);
            int w = Ui.dp(a, 360), h = Ui.dp(a, 700) - Ui.dp(a, 72);   // less the status and navigation bars
            for (int pass = 0; pass < 2; pass++) {
                g.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                g.layout(0, 0, w, h);
                ShadowLooper.idleMainLooper();
            }
            List<View> all = new ArrayList<>();
            collect(g, all);
            HorizontalScrollView pager = null;
            for (View v : all) {
                if (v instanceof HorizontalScrollView) pager = (HorizontalScrollView) v;
                if (v instanceof android.widget.ScrollView) {
                    View card = ((ViewGroup) v).getChildAt(0);
                    if (card.getHeight() > v.getHeight()) over.add(kind + " " + firstWords(card) + ": " + card.getHeight() + " > " + v.getHeight());
                }
                if (v instanceof TextView && v.isShown()) {
                    Layout l = ((TextView) v).getLayout();
                    if (l == null) continue;
                    for (int i = 0; i < l.getLineCount(); i++)
                        assertTrue(kind + " not cut: " + ((TextView) v).getText(), l.getEllipsisCount(i) == 0);
                }
            }
            int n = Tutorial.pages(a, kind).length;
            float[] at = {1f, 0.3f, 0.62f};
            Bitmap sheet = Bitmap.createBitmap(Math.max(1, w / 2 * n), h / 2 * at.length, Bitmap.Config.ARGB_8888);
            Canvas sc = new Canvas(sheet);
            for (int row = 0; row < at.length; row++)
                for (int i = 0; i < n; i++) {
                    g.artAt(at[row]);
                    if (pager != null) pager.scrollTo(i * pager.getWidth(), 0);
                    Bitmap one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas oc = new Canvas(one);
                    oc.drawColor(new Ui.Palette(a).bg);
                    g.draw(oc);
                    sc.save();
                    sc.translate(i * w / 2f, row * h / 2f);
                    sc.scale(0.5f, 0.5f);
                    sc.drawBitmap(one, 0, 0, null);
                    sc.restore();
                }
            File dir = new File("build/screens");
            dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(new File(dir, "guide-" + kind.name().toLowerCase() + ".png"))) {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
        assertTrue("each card fits without scrolling: " + over, over.isEmpty());
    }

    private static String firstWords(View v) {
        List<View> in = new ArrayList<>();
        collect(v, in);
        for (View t : in) if (t instanceof TextView && ((TextView) t).getText().length() > 0) return ((TextView) t).getText().toString().replace("\u00a0·", " ·");
        return "?";
    }

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }
}
