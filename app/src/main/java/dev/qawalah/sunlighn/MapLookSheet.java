package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The map's look (3.8, owner: "I also want to change map style and colors"), opened from the layers key: the style
 * and the colours, each change seen at once on the map above the sheet. Tapping outside, the close key or Back
 * closes it. The same two choices are in Settings.
 */
final class MapLookSheet extends FrameLayout {
    interface Listener {
        void onStyle(int style);
        void onColours(int colours);
        void onClose();
        /** 4.11: the look's map tile where the map is, or null until it has come (then {@link #refresh} is called). */
        android.graphics.Bitmap tile(int style);
        /** 4.11: how a look is graded with these colours, as the map would show it. */
        android.graphics.ColorFilter filter(int style, int colours);
    }

    /** A swatch per colour choice, drawn as two halves: the land and the water it gives. */
    private static final int[][] SWATCH = {
            {0xFFEDEBE4, 0xFFBCD0DE},   // Soft
            {0xFFF2EFE9, 0xFFAAD3DF},   // Natural
            {0xFFEFE3CC, 0xFFC9C2A8},   // Paper
            {0xFFE6E6E6, 0xFFBDBDBD},   // Grey
            {0xFF1E2636, 0xFF14304A},   // Dark
    };

    private final Ui.Palette p;
    private final Listener listener;
    private final String[] styles;
    private int style, colours;
    private final LinearLayout content;
    private int insetBottom;

    MapLookSheet(Context c, Ui.Palette p, String[] styles, int style, int colours, Listener listener) {
        super(c);
        this.p = p;
        this.listener = listener;
        this.styles = styles;
        this.style = style;
        this.colours = colours;
        setBackgroundColor(0x26000000);              // light: the map is to be seen through
        setClickable(true);
        setOnClickListener(v -> listener.onClose());
        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(Ui.shape(c, p.panel, p.line, 22, true));
        content.setClickable(true);
        content.setElevation(Ui.dp(c, 8));
        // 5.1: on a wide screen the card stands at the foot of the map (the right), no wider than a card, and scrolls
        android.widget.ScrollView sc = new android.widget.ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(content, new android.widget.ScrollView.LayoutParams(-1, -2));
        boolean wide = Ui.wide(c);
        LayoutParams cl = new LayoutParams(wide ? Ui.dp(c, 460) : -1, -2, Gravity.BOTTOM | (wide ? Gravity.END : 0));
        if (wide) cl.topMargin = Ui.dp(c, 24);
        addView(sc, cl);
        build();
    }

    void setInsets(int bottom) {
        insetBottom = bottom;
        build();
    }

    private void build() {
        Context c = getContext();
        content.removeAllViews();
        int d = Ui.dp(c, 20);
        content.setPadding(d, Ui.dp(c, 16), d, insetBottom + d);
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "Map look", 22, 700, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.IconButton close = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "Close map look");
        close.setOnClickListener(v -> listener.onClose());
        head.addView(close);
        content.addView(head);

        // 4.11 (owner: "make the map type show a thumbnail like in Google Maps"): each look as a picture of the map
        // here, drawn in it; the colours as the same place in the chosen look, graded each way
        content.addView(Ui.text(c, "Style", 13, 600, p.muted), top(14));
        LinearLayout looks = new LinearLayout(c);
        for (int i = 0; i < styles.length; i++) {
            final int idx = i;
            looks.addView(tile(styles[i], i == style, "Map style: ", listener.tile(i), listener.filter(i, colours), null, () -> {
                style = idx;
                listener.onStyle(idx);
                build();
            }), weight(i));
        }
        content.addView(looks, top(6));

        content.addView(Ui.text(c, "Colours", 13, 600, p.muted), top(18));
        LinearLayout row = new LinearLayout(c);
        android.graphics.Bitmap here = listener.tile(style);
        for (int i = 0; i < MainActivity.MAP_COLOURS.length; i++) {
            final int idx = i;
            row.addView(tile(MainActivity.MAP_COLOURS[i], i == colours, "Map colours: ", here, listener.filter(style, i),
                    SWATCH[i], () -> {
                        colours = idx;
                        listener.onColours(idx);
                        build();
                    }), weight(i));
        }
        content.addView(row, top(6));
    }

    /** The tiles came: the pictures again. */
    void refresh() { build(); }

    private LinearLayout.LayoutParams weight(int i) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
        if (i > 0) l.setMarginStart(Ui.dp(getContext(), 10));
        return l;
    }

    /**
     * A thumbnail key: a square picture with rounded corners and its name under it; the chosen one ringed in the accent and
     * named in bold (Google Maps' map type). Until the map's tile has come, the colours' swatch (or a plain square).
     */
    private View tile(String name, boolean on, String what, android.graphics.Bitmap bmp, android.graphics.ColorFilter filter,
                      int[] swatch, Runnable pick) {
        Context c = getContext();
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout frame = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
        };
        int ring = Ui.dp(c, 3);
        GradientDrawable border = Ui.shape(c, 0, 0, 14, false);
        border.setStroke(on ? ring : Math.max(1, Ui.dp(c, 1)), on ? p.accent : p.line);
        frame.setForeground(border);
        frame.setPadding(on ? ring + Ui.dp(c, 2) : Ui.dp(c, 1), on ? ring + Ui.dp(c, 2) : Ui.dp(c, 1),
                on ? ring + Ui.dp(c, 2) : Ui.dp(c, 1), on ? ring + Ui.dp(c, 2) : Ui.dp(c, 1));
        View pic;
        if (bmp != null) {
            android.widget.ImageView iv = new android.widget.ImageView(c);
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bmp);
            if (filter != null) iv.setColorFilter(filter);
            iv.setBackground(Ui.shape(c, p.raised, 0, on ? 10 : 13, false));
            iv.setClipToOutline(true);
            pic = iv;
        } else if (swatch != null) {
            pic = new Swatch(c, swatch, p.night, true);
        } else {
            pic = new View(c);
            pic.setBackground(Ui.shape(c, p.raised, 0, 13, false));
        }
        pic.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(pic, new LayoutParams(-1, -1));
        t.addView(frame, new LinearLayout.LayoutParams(-1, -2));
        TextView label = Ui.text(c, name, 12, on ? 700 : 500, on ? p.accent : p.text);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = Ui.dp(c, 6);
        t.addView(label, ll);
        t.setClickable(true);
        Ui.pressable(t);
        t.setContentDescription(what + name + (on ? ", chosen" : ""));
        t.setOnClickListener(v -> pick.run());
        return t;
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), dp);
        return l;
    }

    /** A round swatch, its lower right the water colour. */
    private static final class Swatch extends View {
        private final int[] colours;
        private final boolean night, square;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Swatch(Context c, int[] colours, boolean night, boolean square) {
            super(c);
            this.colours = colours;
            this.night = night;
            this.square = square;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float r = getWidth() / 2f;
            android.graphics.Path clip = new android.graphics.Path();
            if (square) {
                float rr = 12 * getResources().getDisplayMetrics().density;
                clip.addRoundRect(0, 0, getWidth(), getHeight(), rr, rr, android.graphics.Path.Direction.CW);
            } else clip.addCircle(r, r, r, android.graphics.Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            paint.setColor(colours[0]);
            cv.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setColor(colours[1]);
            android.graphics.Path water = new android.graphics.Path();
            water.moveTo(getWidth(), getHeight() * 0.35f);
            water.lineTo(getWidth(), getHeight());
            water.lineTo(getWidth() * 0.3f, getHeight());
            water.close();
            cv.drawPath(water, paint);
            cv.restore();
            if (square) return;                          // the tile draws its own border
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1, getResources().getDisplayMetrics().density));
            paint.setColor(night ? 0x73FFFFFF : 0x33000000);   // the Dark swatch stays seen at night
            cv.drawCircle(r, r, r - paint.getStrokeWidth() / 2, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }
    }
}
