package dev.qawalah.sunlighn;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * 6.23.4 (owner: "some of the map buttons are covered", the Edit buildings key under the sheet): the keys on the map's
 * side stand in a column down its right edge; when the map is too short for all of them, the rest start a second column
 * to its left, from the top, so none goes under the sheet. {@link #setRoom} is the height the map leaves them.
 */
final class MapKeys extends ViewGroup {
    private final int gap;
    private int room = Integer.MAX_VALUE;

    MapKeys(Context c) {
        super(c);
        gap = Ui.dp(c, 8);
        setClipChildren(false);
        setClipToPadding(false);
    }

    /** The height the keys may take; more wrap into a column on the left. */
    void setRoom(int px) {
        px = Math.max(1, px);
        if (px == room) return;
        room = px;
        requestLayout();
    }

    private int[] columns;   // the column of each child

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int n = getChildCount();
        columns = new int[n];
        int col = 0, y = 0, tallest = 0, colWidth = 0, width = 0;
        for (int i = 0; i < n; i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            measureChild(v, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int h = v.getMeasuredHeight();
            if (y > 0 && y + gap + h > room) {   // no room left in this column: start the next one, to the left
                width += colWidth + gap;
                col++;
                y = 0;
                colWidth = 0;
            }
            if (y > 0) y += gap;
            y += h;
            tallest = Math.max(tallest, y);
            colWidth = Math.max(colWidth, v.getMeasuredWidth());
            columns[i] = col;
        }
        width += colWidth;
        setMeasuredDimension(width, tallest);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int n = getChildCount();
        int right = r - l, y = 0, col = 0, colWidth = 0;
        for (int i = 0; i < n; i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            if (columns != null && i < columns.length && columns[i] != col) {
                right -= colWidth + gap;
                col = columns[i];
                y = 0;
                colWidth = 0;
            }
            if (y > 0) y += gap;
            int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
            v.layout(right - w, y, right, y + h);
            y += h;
            colWidth = Math.max(colWidth, w);
        }
    }
}
