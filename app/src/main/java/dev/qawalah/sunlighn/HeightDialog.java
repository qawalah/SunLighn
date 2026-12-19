package dev.qawalah.sunlighn;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Asks what the subject is and how tall, so it can be drawn to scale. Used by the viewfinder and by Plan a frame. */
final class HeightDialog {
    private HeightDialog() {}

    interface Done { void set(double metres, int kind); }

    /** {@code required}: the caller cannot do without a height, so there is no "No height" key. */
    static AlertDialog show(Context c0, Ui.Palette p, double height, int startKind, boolean required, Done done) {
        // 6.28 (audit P2-6): paper by day, dark by night and over the viewfinder (its palette is the night one)
        Context c = Ui.dialogContext(c0, p);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int s = Ui.dp(c, 20);
        box.setPadding(s, Ui.dp(c, 8), s, 0);
        EditText metres = new EditText(c);
        metres.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        metres.setSingleLine(true);
        metres.setHint("Height in metres");
        if (height > 0) metres.setText(trim(height));
        final int[] kind = {startKind};
        // What it is: a dropdown (the dialog is its own window, so the platform's dropdown, not PickSheet).
        String[] labels = new String[FrameMath.KINDS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = FrameMath.KINDS[i];
        android.widget.Spinner hs = new android.widget.Spinner(c, android.widget.Spinner.MODE_DROPDOWN);
        android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<>(c,
                android.R.layout.simple_spinner_item, labels);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        hs.setAdapter(ad);
        hs.setContentDescription("Subject");
        hs.setSelection(Math.max(0, Math.min(labels.length - 1, startKind)), false);
        hs.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View v, int idx, long id) {
                if (idx == kind[0]) return;
                kind[0] = idx;
                metres.setText(trim(FrameMath.KIND_HEIGHTS[idx]));   // a usual height, to correct if you know better
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        // 6.26 (owner): "no subject, only a line of sight" is a clear choice at the top, not a small key at the foot
        final android.widget.CheckBox sight = new android.widget.CheckBox(c);
        sight.setText("Line of sight only (no subject height)");
        sight.setTextColor(p.night ? 0xFFFFFFFF : p.text);
        sight.setContentDescription("Line of sight only: the subject has no height");
        sight.setChecked(!required && !(height > 0));
        Runnable sync = () -> { hs.setEnabled(!sight.isChecked()); metres.setEnabled(!sight.isChecked()); hs.setAlpha(sight.isChecked() ? 0.4f : 1f); metres.setAlpha(sight.isChecked() ? 0.4f : 1f); };
        sight.setOnCheckedChangeListener((b, on) -> sync.run());
        if (!required) box.addView(sight);
        box.addView(hs);
        sync.run();
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2);
        ml.topMargin = Ui.dp(c, 12);
        box.addView(metres, ml);
        AlertDialog.Builder b = new AlertDialog.Builder(c0, Ui.dialogTheme(p))
                .setTitle("Subject height")
                .setMessage("What it is and how tall, so it is drawn to scale. Pick what it is for a usual height, or type the real one. Or tick Line of sight only if you are aiming at a spot, not a thing.")
                .setView(box)
                .setPositiveButton("Set", (d, w) -> {
                    if (!required && sight.isChecked()) { done.set(0, kind[0]); return; }
                    double h = 0;
                    try {
                        h = Double.parseDouble(metres.getText().toString().trim());
                    } catch (NumberFormatException ignored) {
                    }
                    // 3.23 (phase 3, B-24): an empty or unreadable height keeps the one there was (it silently meant
                    // "No height"); "No height" is its own key
                    if (!(h > 0)) h = height > 0 ? height : FrameMath.KIND_HEIGHTS[kind[0]];
                    done.set(Math.min(9000, h), kind[0]);
                })
                .setNegativeButton("Cancel", null);
        AlertDialog dialog = b.show();
        // Enter on the number pad sets the height (it moved to "No height")
        metres.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        metres.setOnEditorActionListener((v, action, e) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        return dialog;
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
