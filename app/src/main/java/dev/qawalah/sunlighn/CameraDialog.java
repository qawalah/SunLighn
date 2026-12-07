package dev.qawalah.sunlighn;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The camera form (4.8), shared by the AI planner and the profile (5.5): a phone's zooms or a camera's sensor and lenses. */
final class CameraDialog {
    private CameraDialog() {}

    static void show(Context c, Ui.Palette p, int index, java.util.function.Consumer<String> say, Runnable render) {
        List<Cameras.Camera> all = Cameras.load(c);
        Cameras.Camera cam = index >= 0 ? all.get(index) : Cameras.usualPhone();
        if (index < 0 && !all.isEmpty()) cam.name = "Camera " + (all.size() + 1);
        LinearLayout form = new LinearLayout(c);
        form.setOrientation(LinearLayout.VERTICAL);
        int s = Ui.dp(c, 20);
        form.setPadding(s, Ui.dp(c, 8), s, 0);
        EditText name = new EditText(c);
        Ui.ink(name, p);
        name.setSingleLine(true);
        name.setHint("Name, like My phone");
        name.setText(cam.name);
        form.addView(name);
        final boolean[] phone = {cam.phone};
        final int[] sensor = {cam.sensor};
        EditText zooms = new EditText(c);
        Ui.ink(zooms, p);
        zooms.setSingleLine(true);
        zooms.setHint("Zooms, like 0.5, 1, 3, 5");
        StringBuilder zb = new StringBuilder();
        for (double z : cam.zooms) zb.append(zb.length() > 0 ? ", " : "").append(Cameras.zoom(z).replace("x", ""));
        zooms.setText(cam.phone ? zb.toString() : "0.5, 1, 3");
        EditText lenses = new EditText(c);
        Ui.ink(lenses, p);
        lenses.setSingleLine(true);
        lenses.setHint("Lenses, like 24-70, 70-200, 50");
        StringBuilder lb = new StringBuilder();
        for (double[] l : cam.lenses) lb.append(lb.length() > 0 ? ", " : "").append(Cameras.lens(l).replace(" mm", ""));
        lenses.setText(lb.toString());
        // 4.8 (owner: "the sensor menu appears beneath"): the app's own list draws behind a dialog, so here the sensor is
        // picked from a small system list that opens on top of it
        TextView sensorRow = Ui.button(c, p, "Sensor: " + Cameras.SENSORS[cam.sensor], false);
        sensorRow.setContentDescription("Sensor: " + Cameras.SENSORS[cam.sensor]);
        sensorRow.setOnClickListener(v -> new AlertDialog.Builder(c, p.night ? AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Sensor")
                .setSingleChoiceItems(Cameras.SENSORS, sensor[0], (d, w) -> {
                    sensor[0] = w;
                    sensorRow.setText("Sensor: " + Cameras.SENSORS[w]);
                    sensorRow.setContentDescription("Sensor: " + Cameras.SENSORS[w]);
                    d.dismiss();
                })
                .show());
        Runnable show = () -> {
            zooms.setVisibility(phone[0] ? android.view.View.VISIBLE : android.view.View.GONE);
            sensorRow.setVisibility(phone[0] ? android.view.View.GONE : android.view.View.VISIBLE);
            lenses.setVisibility(phone[0] ? android.view.View.GONE : android.view.View.VISIBLE);
        };
        LinearLayout kind = Ui.segmented(c, p, new String[]{"Phone", "Camera"}, phone[0] ? 0 : 1, i -> {
            phone[0] = i == 0;
            show.run();
        });
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2);
        kl.topMargin = Ui.dp(c, 10);
        form.addView(kind, kl);
        form.addView(zooms, kl);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.dp(c, 10);
        form.addView(sensorRow, sl);
        form.addView(lenses);
        show.run();
        new AlertDialog.Builder(c, p.night ? AlertDialog.THEME_DEVICE_DEFAULT_DARK : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle(index < 0 ? "Add a camera" : "Your camera")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    Cameras.Camera out = new Cameras.Camera();
                    String n = name.getText().toString().trim();
                    out.name = n.isEmpty() ? (phone[0] ? "My phone" : "My camera") : n;
                    out.phone = phone[0];
                    if (phone[0]) {
                        double[] z = Cameras.parseZooms(zooms.getText().toString());
                        out.zooms = z == null ? new double[]{1} : z;
                    } else {
                        out.sensor = sensor[0];
                        out.lenses = Cameras.parseLenses(lenses.getText().toString());
                        if (out.lenses.isEmpty()) {
                            say.accept("Write the lenses as 24-70, 70-200 or 50.");
                            return;
                        }
                    }
                    List<Cameras.Camera> now = Cameras.load(c);
                    List<Integer> set = new ArrayList<>(Cameras.chosenSet(c, now.size()));
                    if (index >= 0 && index < now.size()) now.set(index, out);
                    else {
                        now.add(out);
                        if (now.size() == 1) set.clear();                 // the first one replaces the guess
                        set.add(now.size() - 1);                         // a new camera is taken at once
                    }
                    Cameras.save(c, now);
                    Cameras.chooseSet(c, set);
                    render.run();
                })
                .setNeutralButton(index >= 0 ? "Remove" : null, index < 0 ? null : (d, w) -> {
                    List<Cameras.Camera> now = Cameras.load(c);
                    if (index >= now.size()) return;
                    int before = now.size();
                    now.remove(index);
                    Cameras.save(c, now);
                    Cameras.removed(c, index, before);
                    render.run();
                })
                .setNegativeButton("Cancel", (d, w) -> render.run())
                .setOnCancelListener(d -> render.run())
                .show();
    }
}
