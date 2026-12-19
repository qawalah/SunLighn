package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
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

/** 5.31: Which mode? is a card a mode, each saying what you give and what you get whole (nothing ends in "…"). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ChooseGuideTest {
    @Test public void aCardAModeSaidWhole() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Tutorial g = new Tutorial(a, new Ui.Palette(a), Tutorial.Kind.CHOOSE, () -> { });
        a.setContentView(g);
        int w = Ui.dp(a, 360), h = Ui.dp(a, 780);
        g.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        g.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper();
        g.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        g.layout(0, 0, w, h);
        int n = Tutorial.pages(a, Tutorial.Kind.CHOOSE).length;
        assertEquals(7, n);   // 6.8: the Trip planner, the Shot planner's four answers and Compose it yourself, Now
        HorizontalScrollView pager = null;
        List<View> all = new ArrayList<>();
        collect(g, all);
        for (View v : all) if (v instanceof HorizontalScrollView) pager = (HorizontalScrollView) v;
        for (View v : all) if (v instanceof TextView) {
            TextView t = (TextView) v;
            String s = t.getText().toString().replace("\u00a0·", " ·");
            if (!s.startsWith("You give") && !s.startsWith("You get") && !s.startsWith("It takes")) continue;
            Layout l = t.getLayout();
            assertTrue("laid out: " + s, l != null);
            for (int i = 0; i < l.getLineCount(); i++) assertEquals("not cut: " + s, 0, l.getEllipsisCount(i));
        }
        // 5.32 (owner: "you have to scroll, make it fit"): every card's words and picture fit above the foot
        for (View v : all) if (v instanceof android.widget.ScrollView) {
            View card = ((ViewGroup) v).getChildAt(0);
            assertTrue("fits without scrolling: " + card.getHeight() + " > " + v.getHeight(), card.getHeight() <= v.getHeight());
        }
        float[] at = {1f, 0.3f, 0.62f};   // each picture settled, then on its way
        Bitmap sheet = Bitmap.createBitmap(w / 2 * n, h / 2 * at.length, Bitmap.Config.ARGB_8888);
        Canvas all4 = new Canvas(sheet);
        for (int row = 0; row < at.length; row++)
        for (int i = 0; i < n; i++) {
            g.artAt(at[row]);
            pager.scrollTo(i * pager.getWidth(), 0);
            Bitmap one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas oc = new Canvas(one);
            oc.drawColor(new Ui.Palette(a).bg);
            g.draw(oc);
            all4.save();
            all4.translate(i * w / 2f, row * h / 2f);
            all4.scale(0.5f, 0.5f);
            all4.drawBitmap(one, 0, 0, null);
            all4.restore();
        }
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, "which-mode.png"))) {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    /** A short phone with larger words still fits. */
    @Test @Config(qualifiers = "w360dp-h700dp-xxhdpi", fontScale = 1.15f)
    public void fitsAShortPhoneWithLargerWords() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Tutorial g = new Tutorial(a, new Ui.Palette(a), Tutorial.Kind.CHOOSE, () -> { });
        a.setContentView(g);
        int w = Ui.dp(a, 360), h = Ui.dp(a, 700) - Ui.dp(a, 72);   // less the status and navigation bars
        for (int pass = 0; pass < 2; pass++) {
            g.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            g.layout(0, 0, w, h);
            ShadowLooper.idleMainLooper();
        }
        List<View> all = new ArrayList<>();
        collect(g, all);
        for (View v : all) if (v instanceof android.widget.ScrollView) {
            View card = ((ViewGroup) v).getChildAt(0);
            assertTrue("fits without scrolling: " + card.getHeight() + " > " + v.getHeight(), card.getHeight() <= v.getHeight());
        }
    }

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }
}
