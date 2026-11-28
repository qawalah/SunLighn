package dev.qawalah.sunlighn;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your cameras (4.2, owner 2026-11-28: "cameras can be saved in user profile"). A phone with its zooms, or a camera with
 * its sensor and lenses. Kept on this phone, and in the account's profile on the server once signed in
 * ({@link Social#putCameras}), so they follow the person. The AI planner plans for the one chosen. Every length here is
 * a full-frame one (what the rest of the app speaks): a phone's 1x is about 24 mm, an APS-C lens of 50 mm about 75 mm.
 */
final class Cameras {
    private Cameras() {}

    /** The sensors offered and their crop factors. */
    static final String[] SENSORS = {"Full frame", "APS-C", "Micro Four Thirds", "1-inch"};
    static final double[] CROPS = {1.0, 1.5, 2.0, 2.7};

    static final class Camera {
        String name;
        boolean phone;
        double[] zooms = {1};               // a phone: 0.5, 1, 3, 5
        int sensor;                         // a camera: into SENSORS
        List<double[]> lenses = new ArrayList<>();   // a camera: {from, to} mm as marked on the lens

        /** The full-frame lengths this camera can take, {shortest, longest} mm, kept within the app's 14 to 400. */
        double[] range() {
            double lo = Double.MAX_VALUE, hi = 0;
            if (phone) {
                for (double z : zooms) {
                    lo = Math.min(lo, z * 24);
                    hi = Math.max(hi, z * 24);
                }
            } else {
                double crop = CROPS[Math.max(0, Math.min(CROPS.length - 1, sensor))];
                for (double[] l : lenses) {
                    lo = Math.min(lo, l[0] * crop);
                    hi = Math.max(hi, l[1] * crop);
                }
            }
            if (hi == 0) return new double[]{24, 24};
            return new double[]{Math.max(14, Math.min(400, lo)), Math.max(14, Math.min(400, hi))};
        }

        /** "Phone, 0.5x 1x 3x" or "APS-C, 18-55 mm, 70-300 mm": what Claude and the screen are told. */
        String describe() {
            StringBuilder b = new StringBuilder();
            if (phone) {
                b.append("Phone, zooms");
                for (double z : zooms) b.append(' ').append(zoom(z));
            } else {
                b.append(SENSORS[Math.max(0, Math.min(SENSORS.length - 1, sensor))]);
                if (lenses.isEmpty()) b.append(", no lens given");
                for (double[] l : lenses) b.append(", ").append(lens(l));
            }
            return b.toString();
        }
    }

    static String zoom(double z) {
        return Math.abs(z - Math.round(z)) < 0.01 ? Math.round(z) + "x" : String.format(Locale.US, "%.1fx", z);
    }

    static String lens(double[] l) {
        return l[0] == l[1] ? fmt(l[0]) + " mm" : fmt(l[0]) + "-" + fmt(l[1]) + " mm";
    }

    private static String fmt(double v) {
        return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(Locale.US, "%.1f", v);
    }

    /** "0.5, 1, 3x, 5": the zooms, smallest first; nothing readable gives null. */
    static double[] parseZooms(String text) {
        List<Double> out = new ArrayList<>();
        Matcher m = Pattern.compile("(\\d+(?:[.,]\\d+)?)").matcher(text == null ? "" : text);
        while (m.find()) {
            double z = Double.parseDouble(m.group(1).replace(',', '.'));
            if (z >= 0.3 && z <= 30 && !out.contains(z)) out.add(z);
        }
        if (out.isEmpty()) return null;
        java.util.Collections.sort(out);
        double[] a = new double[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    /** "24-70, 70-200mm, 50": the lenses; a single number is a prime. Nothing readable gives an empty list. */
    static List<double[]> parseLenses(String text) {
        List<double[]> out = new ArrayList<>();
        Matcher m = Pattern.compile("(\\d{1,4}(?:\\.\\d+)?)\\s*(?:mm)?\\s*(?:[-–to]+\\s*(\\d{1,4}(?:\\.\\d+)?))?")
                .matcher(text == null ? "" : text);
        while (m.find()) {
            double a = Double.parseDouble(m.group(1));
            double b = m.group(2) == null ? a : Double.parseDouble(m.group(2));
            if (a < 4 || b > 2000) continue;
            out.add(new double[]{Math.min(a, b), Math.max(a, b)});
        }
        return out;
    }

    // ---- kept on this phone ----

    static JSONArray toJson(List<Camera> cams) {
        JSONArray a = new JSONArray();
        try {
            for (Camera c : cams) {
                JSONObject o = new JSONObject().put("name", c.name).put("phone", c.phone);
                if (c.phone) {
                    JSONArray z = new JSONArray();
                    for (double v : c.zooms) z.put(v);
                    o.put("zooms", z);
                } else {
                    o.put("sensor", SENSORS[Math.max(0, Math.min(SENSORS.length - 1, c.sensor))]);
                    JSONArray ls = new JSONArray();
                    for (double[] l : c.lenses) ls.put(new JSONArray().put(l[0]).put(l[1]));
                    o.put("lenses", ls);
                }
                a.put(o);
            }
        } catch (JSONException ignored) {
        }
        return a;
    }

    static List<Camera> fromJson(String json) {
        List<Camera> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json == null || json.isEmpty() ? "[]" : json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Camera c = new Camera();
                c.name = o.optString("name", "Camera");
                c.phone = o.optBoolean("phone", false);
                JSONArray z = o.optJSONArray("zooms");
                if (z != null && z.length() > 0) {
                    c.zooms = new double[z.length()];
                    for (int k = 0; k < z.length(); k++) c.zooms[k] = z.getDouble(k);
                }
                String s = o.optString("sensor", SENSORS[0]);
                for (int k = 0; k < SENSORS.length; k++) if (SENSORS[k].equalsIgnoreCase(s)) c.sensor = k;
                JSONArray ls = o.optJSONArray("lenses");
                if (ls != null) {
                    for (int k = 0; k < ls.length(); k++) {
                        JSONArray l = ls.getJSONArray(k);
                        c.lenses.add(new double[]{l.getDouble(0), l.getDouble(l.length() > 1 ? 1 : 0)});
                    }
                }
                out.add(c);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    static List<Camera> load(Context c) { return fromJson(prefs(c).getString("cameras", "[]")); }

    /** Saves on this phone, and in the account's profile when signed in (waits for a network if there is none). */
    static void save(Context c, List<Camera> cams) {
        String json = toJson(cams).toString();
        prefs(c).edit().putString("cameras", json).putBoolean("cameras_dirty", true).apply();
        Social.putCameras(c);
    }

    /** The camera chosen for the planner, into the list; -1 when there are none. */
    static int chosen(Context c, int count) {
        if (count == 0) return -1;
        return Math.max(0, Math.min(count - 1, prefs(c).getInt("camera_pick", 0)));
    }

    static void choose(Context c, int i) { prefs(c).edit().putInt("camera_pick", i).apply(); }

    /** A first camera when there is none: the phone in the hand, with the zooms most phones have. */
    static Camera usualPhone() {
        Camera c = new Camera();
        c.name = "My phone";
        c.phone = true;
        c.zooms = new double[]{0.5, 1, 3};
        return c;
    }
}
