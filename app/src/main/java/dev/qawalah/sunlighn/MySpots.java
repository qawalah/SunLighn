package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 6.20 (owner: "allow me to save a spot, with a label, like office or observation deck"): places of your own, by name,
 * kept on this phone. Saved from a point step's "Save this spot", picked from the search's "Your spots".
 */
final class MySpots {
    private MySpots() {}

    /** Within this of a spot, a point is that spot (metres). */
    static final double SAME_M = 15;

    static final class Spot {
        String name;
        final double lat, lon;
        Spot(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    static List<Spot> load(Context c) {
        List<Spot> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("my_spots", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Spot(o.getString("n"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void save(Context c, List<Spot> spots) {
        JSONArray a = new JSONArray();
        try {
            for (Spot s : spots) a.put(new JSONObject().put("n", s.name).put("lat", s.lat).put("lon", s.lon));
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("my_spots", a.toString()).apply();
    }

    /** The spot at this point, or null. */
    static Spot at(Context c, double lat, double lon) {
        Spot best = null;
        double bd = SAME_M;
        for (Spot s : load(c)) {
            double d = Astro.distance(lat, lon, s.lat, s.lon);
            if (d <= bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    /** Adds a spot (newest first); one already at this point takes the new name. */
    static void add(Context c, String name, double lat, double lon) {
        List<Spot> all = load(c);
        for (int i = all.size() - 1; i >= 0; i--)
            if (Astro.distance(lat, lon, all.get(i).lat, all.get(i).lon) <= SAME_M) all.remove(i);
        all.add(0, new Spot(name, lat, lon));
        save(c, all);
    }

    static void rename(Context c, Spot spot, String name) {
        List<Spot> all = load(c);
        for (Spot s : all) if (s.lat == spot.lat && s.lon == spot.lon) s.name = name;
        save(c, all);
    }

    static void remove(Context c, Spot spot) {
        List<Spot> all = load(c);
        for (int i = all.size() - 1; i >= 0; i--)
            if (all.get(i).lat == spot.lat && all.get(i).lon == spot.lon) all.remove(i);
        save(c, all);
    }

    /** The spots whose name holds the words (accents and case ignored); all of them for empty words. */
    static List<Spot> matching(Context c, String words) {
        String q = fold(words.trim());
        List<Spot> out = new ArrayList<>();
        for (Spot s : load(c)) if (q.isEmpty() || fold(s.name).contains(q)) out.add(s);
        return out;
    }

    /** Asks for a spot's name ("Office", "Observation deck"); an empty name is refused. */
    static void ask(Context c, Ui.Palette p, String now, java.util.function.Consumer<String> done) {
        android.widget.EditText e = new android.widget.EditText(c);
        e.setSingleLine(true);
        e.setHint("Office, Observation deck\u2026");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if (now != null) {
            e.setText(now);
            e.setSelection(now.length());
        }
        Ui.ink(e, p);
        android.widget.FrameLayout box = new android.widget.FrameLayout(c);
        int pad = Ui.dp(c, 20);
        box.setPadding(pad, Ui.dp(c, 8), pad, 0);
        box.addView(e);
        int theme = p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT;
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(c, theme)
                .setTitle(now == null ? "Save this spot" : "Rename the spot")
                .setView(box)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();
        d.setOnShowListener(x -> d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = e.getText().toString().trim();
            if (name.isEmpty()) {
                e.setError("Give it a name");
                return;
            }
            d.dismiss();
            done.accept(name);
        }));
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        e.requestFocus();
    }

    private static String fold(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
