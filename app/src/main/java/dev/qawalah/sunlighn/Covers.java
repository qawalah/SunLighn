package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * City covers (3.30, owner: "connect to an api to generate city covers"; 3.31: "api only for now"). A banner over each
 * city in Saved, made once per city and kept on the phone: Claude designs a pocket map's cover for the city (its
 * skyline and landmarks as shapes, through the Anthropic SDK with structured output), and the app draws it
 * ({@link #draw}). It uses the owner's own Anthropic API key, kept in this phone's settings, and costs a little of that
 * account's credit per new city. Nothing is asked without a network, and a city is asked once per run of the app.
 * (3.30's free Photo and GPT sources went in 3.31; a phone set to either reads as Off.)
 */
final class Covers {
    private Covers() {}

    static final int OFF = 0, CLAUDE = 2;        // the stored values of 3.30 (1 and 3 were Photo and GPT)
    static final String[] NAMES = {"Off", "Claude"};
    static final int W = 1080, H = 360;       // a 3:1 banner
    static final String CLAUDE_MODEL = "claude-opus-5-5";

    interface Done { void cover(Bitmap b); }

    private static final Map<String, Bitmap> memory = new HashMap<>();
    private static final Set<String> asked = new HashSet<>();
    /** The cities whose cover is being drawn now (3.32: Saved says so). */
    static final Set<String> working = new java.util.LinkedHashSet<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** What went wrong with the last cover asked for, said under the setting; null when it worked. */
    static volatile String lastError;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    static int source(Context c) { return prefs(c).getInt("cover_source", OFF) == CLAUDE ? CLAUDE : OFF; }

    /** On when Claude is chosen and its key is there. */
    static boolean on(Context c) { return source(c) == CLAUDE && !key(c, CLAUDE).isEmpty(); }

    static void setSource(Context c, int s) {
        prefs(c).edit().putInt("cover_source", s).apply();
        asked.clear();
        lastError = null;
    }

    /**
     * The key Claude is asked with: your own when one is kept here, else SunWhere's server (5.17, owner: "embed the api
     * key into the app"; a key inside a public app is taken, so the owner's stays a secret on the server, which asks
     * Claude for the app). Never empty for Claude: pass it to {@link #client}.
     */
    static String key(Context c, int s) {
        if (s != CLAUDE) return "";
        String own = ownKey(c);
        if (!own.isEmpty()) return own;
        return VIA + Social.base(c) + "\n" + prefs(c).getString("social_token", "");
    }

    /** The key typed in Settings, or "" (then Claude is asked through the server). */
    static String ownKey(Context c) { return prefs(c).getString("claude_key", ""); }

    private static final String VIA = "via-server:";

    /** Whether Claude is asked through the server (no key of your own). */
    static boolean viaServer(String key) { return key.startsWith(VIA); }

    /** An Anthropic client for {@link #key}'s answer: straight to Anthropic, or through the server with your account. */
    static com.anthropic.client.AnthropicClient client(String key) {
        AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().timeout(java.time.Duration.ofMinutes(9));
        if (!viaServer(key)) return b.apiKey(key).build();
        String[] parts = key.substring(VIA.length()).split("\n", 2);
        b.baseUrl(parts[0] + "/api/claude").apiKey("sunwhere-server");
        if (parts.length > 1 && !parts[1].isEmpty()) b.putHeader("Authorization", "Bearer " + parts[1]);
        return b.build();
    }

    static void setKey(Context c, int s, String k) {
        prefs(c).edit().putString("claude_key", k.trim()).apply();
        asked.clear();
        lastError = null;
    }

    static boolean needsKey(int s) { return s == CLAUDE; }

    static boolean online(Context c) {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        @SuppressWarnings("deprecation") android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    private static String slug(String city) {
        String s = city.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", "");
        return s.isEmpty() ? "city" : s;
    }

    private static File file(Context c, String city, int s) {
        return new File(new File(c.getFilesDir(), "covers"), slug(city) + "-" + s + ".png");
    }

    /**
     * 5.2.0: Claude's design kept beside the picture, so a trip's cover can draw the skyline at its own size with the disc
     * in its own corner. The file's name carries the prompt's version: a city drawn by an older prompt is drawn again once.
     */
    static final int DESIGN_V = 2;
    private static final Map<String, Design> designs = new HashMap<>();

    private static File designFile(Context c, String city, int s) {
        return new File(new File(c.getFilesDir(), "covers"), slug(city) + "-" + s + "-v" + DESIGN_V + ".json");
    }

    /** Whether this city has a cover drawn by the current prompt (its design is kept). */
    static boolean current(Context c, String city) {
        int s = source(c);
        return s != OFF && city != null && !city.isEmpty() && designFile(c, city, s).isFile();
    }

    /** The city's design by the current prompt, if one is kept; null else. */
    static Design design(Context c, String city) {
        int s = source(c);
        if (s == OFF || city == null || city.isEmpty()) return null;
        String k = s + ":" + city;
        Design d = designs.get(k);
        if (d != null) return d;
        File f = designFile(c, city, s);
        if (!f.isFile()) return null;
        try {
            d = new com.fasterxml.jackson.databind.ObjectMapper()
                    .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                    .readValue(f, Design.class);
        } catch (Exception e) {
            return null;
        }
        if (d != null) designs.put(k, d);
        return d;
    }

    /** The cover already made for this city, if any, without asking anyone. */
    static Bitmap cached(Context c, String city) {
        int s = source(c);
        if (s == OFF) return null;
        String k = s + ":" + city;
        Bitmap b = memory.get(k);
        if (b != null) return b;
        File f = file(c, city, s);
        if (!f.isFile()) return null;
        b = BitmapFactory.decodeFile(f.getPath());
        if (b != null) memory.put(k, b);
        return b;
    }

    /**
     * Makes the city's cover if it has none yet: once per run, only with the setting on (and its key) and a network.
     * The answer comes on the main thread; nothing comes when it fails (the reason is in {@link #lastError}).
     */
    static void make(Context c, String city, double lat, double lon, boolean online, Done done) {
        int s = source(c);
        if (s == OFF || city == null || city.isEmpty() || !online || current(c, city)) return;
        if (needsKey(s) && key(c, s).isEmpty()) return;
        String k = s + ":" + city;
        if (!asked.add(k)) return;
        working.add(city);
        Context app = c.getApplicationContext();
        String apiKey = key(c, s);
        new Thread(() -> {
            Bitmap b = null;
            Design d = null;
            try {
                d = claude(apiKey, city, lat, lon);
                b = drawn(d);
                if (b == null) lastError = "No cover came back for " + city + ".";
            } catch (Throwable e) {                  // never let a cover close the app (3.30: NoSuchMethodError)
                lastError = reason(e);
                if (!expected(e)) CrashLog.caught(app, "cover", e);   // a refused key or no network is no crash
            }
            if (b == null) {
                main.post(() -> {
                    working.remove(city);
                    done.cover(null);                  // Saved shows the reason
                });
                return;
            }
            b = banner(b);
            File f = file(app, city, s);
            //noinspection ResultOfMethodCallIgnored
            f.getParentFile().mkdirs();
            try (OutputStream o = new FileOutputStream(f)) {
                b.compress(Bitmap.CompressFormat.PNG, 100, o);
            } catch (IOException ignored) {
            }
            try {                                       // 5.2.0: the design too, for the trips' covers
                new com.fasterxml.jackson.databind.ObjectMapper().writeValue(designFile(app, city, s), d);
            } catch (Exception ignored) {
            }
            final Design done0 = d;
            lastError = null;
            final Bitmap done1 = b;
            main.post(() -> {
                working.remove(city);
                memory.put(k, done1);
                designs.put(k, done0);
                done.cover(done1);
            });
        }).start();
    }

    /** Draws this city's cover again (3.32, owner: "make it possible to regenerate"): the old one goes first. */
    static void redo(Context c, String city, double lat, double lon, boolean online, Done done) {
        int s = source(c);
        if (s == OFF || city == null || working.contains(city)) return;
        //noinspection ResultOfMethodCallIgnored
        file(c, city, s).delete();
        //noinspection ResultOfMethodCallIgnored
        designFile(c, city, s).delete();
        memory.remove(s + ":" + city);
        designs.remove(s + ":" + city);
        asked.remove(s + ":" + city);
        make(c, city, lat, lon, online, done);
    }

    /** A city renamed in Saved keeps its cover (3.33). */
    static void renameCity(Context c, String from, String to) {
        int s = source(c);
        File f = file(c, from, s);
        if (f.isFile()) //noinspection ResultOfMethodCallIgnored
            f.renameTo(file(c, to, s));
        Bitmap b = memory.remove(s + ":" + from);
        if (b != null) memory.put(s + ":" + to, b);
        File df = designFile(c, from, s);
        if (df.isFile()) //noinspection ResultOfMethodCallIgnored
            df.renameTo(designFile(c, to, s));
        Design d = designs.remove(s + ":" + from);
        if (d != null) designs.put(s + ":" + to, d);
    }

    /**
     * 5.2.1 (owner): who may draw a city's cover again. Anyone for now; later only the server's admin, signed in as admin
     * in the app (ROADMAP.md). Every Redraw key asks this one place.
     */
    static boolean canRedraw(Context c) { return true; }

    /** Asks again for a city whose cover failed earlier in this run (Saved's Make covers). */
    static void retry(Context c, String city) { asked.remove(source(c) + ":" + city); }

    /**
     * Asks for the Anthropic API key (Settings, and Saved's Add city covers). Saved, it turns covers on and runs
     * {@code then}.
     */
    /** Turns City covers on: Claude is always there (your key, or the server's since 5.17). */
    static void askKey(Context c, Ui.Palette p, Runnable then) {
        setSource(c, CLAUDE);
        if (then != null) then.run();
    }

    /**
     * The same key for the AI planner (4.1, {@code covers} false): its own words, and covers are left as they are (asking
     * for a plan must not start spending on covers).
     */
    static void askKey(Context c, Ui.Palette p, Runnable then, boolean covers) {
        android.widget.EditText field = new android.widget.EditText(c);
        Ui.ink(field, p);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setHint("sk-ant-api03-…");
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(c);
        int s = Ui.dp(c, 20);
        wrap.setPadding(s, Ui.dp(c, 4), s, 0);
        wrap.addView(field);
        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Your Anthropic API key")
                .setMessage(covers ? "Claude draws a cover for each city in Saved. The key is kept only on this phone and sent only "
                        + "to Anthropic. Each new city spends about 2 US cents of the key's credit (not a chat plan)."
                        : "The Trip planner asks Claude for the places. The key is kept only on this phone and sent only to "
                        + "Anthropic. Each plan spends a little of the key's credit (not a chat plan).")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String k = field.getText().toString().trim();
                    if (k.isEmpty()) return;
                    if (!looksLikeApiKey(k)) {             // said before any request is spent on it
                        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                                .setTitle("This is not an API key")
                                .setMessage(k.startsWith("sk-ant-oat")
                                        ? "This looks like a Claude subscription's sign-in (Claude Code, Pro or Max). "
                                        + "Other apps cannot use it. Make an API key at console.anthropic.com, API keys: "
                                        + "it starts sk-ant-api and is paid from the Console's credit."
                                        : "An Anthropic key starts sk-ant-. Make one at console.anthropic.com, API keys.")
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }
                    setKey(c, CLAUDE, k);
                    if (covers) setSource(c, CLAUDE);
                    if (then != null) then.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Words for a failure the owner can act on (a wrong key, no credit, no network). */
    /** Failures the owner can act on, said in Saved, not written down as a crash (3.31.1). */
    static boolean expected(Throwable e) {
        // 5.27 (the owner's phone: "Error reading response … Software caused connection abort"): the SDK wraps a dropped
        // connection in its own error; a network failure anywhere in the chain is no crash, and is tried again later
        for (Throwable c = e.getCause(); c != null && c != c.getCause(); c = c.getCause())
            if (c instanceof IOException) return true;
        return e instanceof com.anthropic.errors.UnauthorizedException || e instanceof com.anthropic.errors.PermissionDeniedException
                || e instanceof com.anthropic.errors.RateLimitException || e instanceof IOException
                || e instanceof com.anthropic.errors.AnthropicIoException
                || String.valueOf(e.getMessage()).contains("not set up on this server");
    }

    /**
     * A key from the Anthropic Console starts "sk-ant-api". A Claude subscription's sign-in token (Claude Code, Pro or
     * Max) starts "sk-ant-oat" and is refused by the API ("Invalid bearer token", the owner's phone, 3.31.0).
     */
    static boolean looksLikeApiKey(String k) {
        // 3.31.2: any Anthropic key (sk-ant-api…, sk-ant-usr…: the owner's works in another app sent the same way);
        // only a Claude Code sign-in (sk-ant-oat…) is turned away before asking
        return k != null && k.trim().startsWith("sk-ant-") && !k.trim().startsWith("sk-ant-oat");
    }

    static String reason(Throwable e) {
        String m = String.valueOf(e.getMessage());
        if (e instanceof com.anthropic.errors.UnauthorizedException || m.contains("401"))
            return "Anthropic did not accept the key (" + m.replaceAll(".*\"message\":\"([^\"]*)\".*", "$1")
                    + "). Check it at console.anthropic.com, API keys.";
        if (e instanceof com.anthropic.errors.PermissionDeniedException || m.contains("403"))
            return "The key may not use " + CLAUDE_MODEL + ". Check the key's workspace in the Anthropic Console.";
        // 5.17: the server's own answers when Claude is asked through it
        if (m.contains("are used up") || m.contains("busy for today"))
            return "Today's Claude requests are used up. Try again tomorrow, or add your own key in Settings, Claude.";
        if (m.contains("not set up on this server"))
            return "Claude is not set up on SunWhere's server yet. Add your own key in Settings, Claude.";
        if (e instanceof com.anthropic.errors.RateLimitException || m.contains("429"))
            return "The service is busy or the account is out of credit. It is tried again next time Saved opens.";
        if (e instanceof IOException || e instanceof com.anthropic.errors.AnthropicIoException || expected(e))
            return "The connection dropped while the cover was drawn. It is tried again next time Saved opens.";
        return "The cover could not be made: " + (m.length() > 120 ? m.substring(0, 120) + "…" : m);
    }

    // ---- Claude: a poster designed as shapes ----

    /** One shape of the skyline, in fractions of the skyline's own box (its words for Claude: {@link #schema}). */
    public static final class Shape {
        public String kind;
        public double x;
        public double width;
        public double height;
        public int layer;
    }

    /**
     * A landmark drawn as its own silhouette (3.33, owner: "focus on two main landmarks and two minor"): an SVG path in a
     * 100 x 100 box (x right, y down, the ground at y = 100), placed and sized in the skyline's box like a shape.
     */
    public static final class Landmark {
        public String name;
        public boolean main;
        public String features;   // 5.2.0: what makes it known from afar, said before it is drawn
        public double x;
        public double width;
        public double height;
        public String path;
    }

    /** The skyline Claude designs for a city; the app draws it as a pocket map's cover (owner's picture, 3.30). */
    public static final class Design {
        public List<Landmark> landmarks = new ArrayList<>();
        public List<Shape> shapes = new ArrayList<>();
    }

    static Design claude(String apiKey, String city, double lat, double lon) {
        AnthropicClient client = client(apiKey);
        String prompt = String.format(Locale.US,
                "You are designing the cover of a printed pocket city map of %s (near %.3f, %.3f): a calm row of grey "
                        + "silhouettes standing on one ground line, in the spirit of a classic Braun-era folded map. The "
                        + "cover is small (a phone card about 160 dp tall), so FEW shapes, each one unmistakable.\n\n"
                        + "1. Pick the city's TWO most representative landmarks: the two a visitor would name first "
                        + "(main; a second that is lower may be minor). Real buildings or monuments known from photos "
                        + "(for example Riyadh: Kingdom Centre and Al Faisaliah Tower; Dubai: Burj Khalifa and Burj Al Arab; "
                        + "Paris: the Eiffel Tower and the Arc de Triomphe; Madinah: the Prophet's Mosque with its green "
                        + "dome and its minarets).\n"
                        + "2. For each, first write in 'features' what makes its silhouette recognisable from far away "
                        + "(its outline, proportions, the parts that stick out, the openings), then draw exactly that as "
                        + "an SVG path (M, L, H, V, C, Q, Z, absolute coordinates) in a 100 x 100 box: x to the right, y "
                        + "down, its foot standing on y = 100, filling the box's width and height. Get the proportions "
                        + "right and keep the details that identify it at a small size: Kingdom Centre's tapering sides "
                        + "with a wide inverted parabola cut out of its top third and a thin skybridge across it, Al "
                        + "Faisaliah's pyramid and golden sphere, a fort's crenellations, a TV tower's shaft and pod, a "
                        + "dome's true curve and finial. Openings are inner sub-paths (drawn even-odd). Use 40 to 160 "
                        + "path points; no strokes, only filled outlines; leave out small details that blur when small.\n"
                        + "3. Place them in a skyline box 0 to 1 wide: the taller near the middle (height 0.8 to 1), the "
                        + "other beside it, never overlapping (a clear gap between them), with real proportions (width "
                        + "relative to height, the box being about 2.6 times wider than tall).\n"
                        + "4. Add at most 4 plain filler shapes (low blocks or trees, height under 0.3, far layer), or "
                        + "none: the landmarks must read first. Leave the left end (x below 0.1) empty.",
                city, lat, lon);
        try {
            // The schema is written out here, not derived from Design.class: the SDK's derivation reads
            // Field.getAnnotatedType, which Android does not have (3.30 crashed on the phone; 3.31).
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(CLAUDE_MODEL)
                    .maxTokens(16000L)
                    // A refused request is answered by another model instead of stopping (server-side fallback, beta)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.HIGH)   // 3.33: care over cost
                            .format(JsonOutputFormat.builder().schema(schema()).build()).build())
                    .addUserMessage(prompt)
                    .build();
            Message m = client.messages().create(params);
            if (m.stopReason().map(StopReason.REFUSAL::equals).orElse(false)) {
                lastError = "Claude declined to draw this city.";
                return null;
            }
            StringBuilder text = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(t -> text.append(t.text())));
            return parse(text.toString());
        } finally {
            client.close();
        }
    }

    /** The JSON schema of {@link Design}, by hand (see {@link #claude}). */
    static JsonOutputFormat.Schema schema() {
        Map<String, Object> shape = new java.util.LinkedHashMap<>();
        shape.put("type", "object");
        Map<String, Object> props = new java.util.LinkedHashMap<>();
        props.put("kind", prop("string", "One of: block, tower, spire, dome, minaret, arch (a gateway open at its foot), "
                + "opening (a slim tower with an opening near its top, like Kingdom Centre), mast, wheel, hill, tree, bridge"));
        props.put("x", prop("number", "Horizontal centre within the skyline, 0 (left end) to 1 (right end)"));
        props.put("width", prop("number", "Width as a fraction of the skyline's width, 0.01 to 0.4"));
        props.put("height", prop("number", "Height as a fraction of the skyline's height, 0.05 to 1 (only the signature landmark near 1)"));
        props.put("layer", prop("integer", "Distance: 0 near (darkest, drawn last) to 2 far (palest, drawn first)"));
        shape.put("properties", props);
        shape.put("required", java.util.Arrays.asList("kind", "x", "width", "height", "layer"));
        shape.put("additionalProperties", false);
        Map<String, Object> shapes = new java.util.LinkedHashMap<>();
        shapes.put("type", "array");
        shapes.put("description", "At most 4 plain filler shapes, low and far, or none");
        shapes.put("items", shape);
        Map<String, Object> lm = new java.util.LinkedHashMap<>();
        lm.put("type", "object");
        Map<String, Object> lp = new java.util.LinkedHashMap<>();
        lp.put("name", prop("string", "The landmark's name"));
        lp.put("main", prop("boolean", "true for the one or two main landmarks, false for a minor one"));
        lp.put("features", prop("string", "What makes its silhouette recognisable from far away, said before drawing it"));
        lp.put("x", prop("number", "Horizontal centre within the skyline, 0 to 1"));
        lp.put("width", prop("number", "Width as a fraction of the skyline's width, 0.02 to 0.3"));
        lp.put("height", prop("number", "Height as a fraction of the skyline's height, 0.2 to 1"));
        lp.put("path", prop("string", "SVG path data of its silhouette in a 100 x 100 box, y down, foot on y = 100"));
        lm.put("properties", lp);
        lm.put("required", java.util.Arrays.asList("name", "main", "features", "x", "width", "height", "path"));
        lm.put("additionalProperties", false);
        Map<String, Object> lms = new java.util.LinkedHashMap<>();
        lms.put("type", "array");
        lms.put("description", "Two: the city's two most representative landmarks, side by side, not overlapping");
        lms.put("items", lm);
        Map<String, Object> top = new java.util.LinkedHashMap<>();
        top.put("landmarks", lms);
        top.put("shapes", shapes);
        return JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(top))
                .putAdditionalProperty("required", JsonValue.from(java.util.Arrays.asList("landmarks", "shapes")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build();
    }

    private static Map<String, Object> prop(String type, String description) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("type", type);
        m.put("description", description);
        return m;
    }

    /** Sizes given as 0 to 100 (seen from Claude, 3.32.1) are read as fractions, so the cover is never drawn wrong. */
    static Design scaled(Design d) {
        if (d == null || d.shapes == null) return d;
        double max = 0;
        for (Shape s : d.shapes) if (s != null) max = Math.max(max, Math.max(s.x, Math.max(s.width, s.height)));
        if (max > 1.5) for (Shape s : d.shapes) if (s != null) { s.x /= 100; s.width /= 100; s.height /= 100; }
        if (d.landmarks != null) {
            double lmax = 0;
            for (Landmark l : d.landmarks) if (l != null) lmax = Math.max(lmax, Math.max(l.x, Math.max(l.width, l.height)));
            if (lmax > 1.5) for (Landmark l : d.landmarks) if (l != null) { l.x /= 100; l.width /= 100; l.height /= 100; }
        }
        return d;
    }

    /** Claude's answer as a design; null when it is not one. Unknown fields are ignored. */
    static Design parse(String json) {
        try {
            Design d = new com.fasterxml.jackson.databind.ObjectMapper()
                    .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                    .readValue(json, Design.class) ;
            return scaled(d);
        } catch (Exception e) {
            lastError = "Claude's design could not be read.";
            return null;
        }
    }

    static Bitmap drawn(Design d) {
        if (d == null) return null;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        draw(new Canvas(b), d, W, H);
        return b;
    }

    private static int colour(String hex, int fallback) {
        try {
            return hex == null ? fallback : android.graphics.Color.parseColor(hex.trim());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (android.graphics.Color.red(a) + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * t);
        int g = (int) (android.graphics.Color.green(a) + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * t);
        int bl = (int) (android.graphics.Color.blue(a) + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * t);
        return android.graphics.Color.rgb(r, g, bl);
    }

    static final int PAPER = 0xFFECEBE7, DISC = 0xFFEE5A1E, LINE = 0xFF4A4946;

    /**
     * Draws a design as a pocket map's cover (owner's picture of Braun-style map booklets, 3.30): paper, a large orange
     * quarter disc in the top corner (the sun), the skyline in greys on the right on one ruled line, paler far away and
     * fading towards its foot, over a pale grey band. The city's name is set beside it by Saved, in dark type.
     */
    static void draw(Canvas cv, Design d, int w, int h) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        cv.drawColor(PAPER);
        pt.setColor(DISC);
        cv.drawCircle(w, 0, h * 0.78f, pt);

        float left = w * 0.40f, right = w * 0.97f, base = h * 0.80f, tall = h * 0.66f;
        skyline(cv, d, left, right, base, tall, w * 0.06f, w);
    }

    /** How much wider than tall the skyline's box is on the banner (its 0 to 1 is this many heights wide). */
    static final float SKY_ASPECT = (0.97f - 0.40f) * W / (0.66f * H);

    /**
     * The skyline alone (5.2.0, for a trip's cover at any size): the grey band, the fillers and the landmarks, x placed
     * from {@code left} to {@code right}, each landmark keeping its own shape whatever that span's width, standing on
     * {@code base} and up to {@code tall} high; the ruled line from {@code lineFrom} to {@code lineTo}.
     */
    static void skyline(Canvas cv, Design d, float left, float right, float base, float tall, float lineFrom, float lineTo) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        float refW = tall * SKY_ASPECT;                  // the width the design was made for, at this height
        float sw = Math.min(1f, (right - left) / refW);  // a narrower span shrinks the gaps, never the landmarks' shapes
        float h = tall / 0.66f;
        Path band = new Path();                          // the slanted grey ground under the skyline
        band.moveTo(left - refW * 0.07f * sw, base);
        band.lineTo(lineTo, base);
        band.lineTo(lineTo, base + h * 0.12f);
        band.lineTo(left + refW * 0.17f * sw, base + h * 0.05f);
        band.close();
        pt.setColor(0xFFD3D2CE);
        cv.drawPath(band, pt);

        List<Shape> shapes = d.shapes == null ? new ArrayList<>() : new ArrayList<>(d.shapes);
        shapes.sort((a, b) -> Integer.compare(b.layer, a.layer));          // far first
        int[] tops = {0xFF5E5D5A, 0xFF8E8D89, 0xFFB4B3AF};
        for (Shape s : shapes) {
            if (s == null || s.kind == null) continue;
            int layer = (int) clamp(s.layer, 0, 2);
            pt.setShader(new LinearGradient(0, base - tall, 0, base, tops[layer], mix(tops[layer], PAPER, 0.45f),
                    Shader.TileMode.CLAMP));
            float x = (float) (left + (right - left) * clamp(s.x, 0, 1));
            shape(cv, pt, s.kind.toLowerCase(Locale.ROOT), x, (float) (refW * sw * clamp(s.width, 0.01, 0.4)),
                    (float) (tall * clamp(s.height, 0.05, 1)), base);
        }
        // the landmarks (5.25, owner: "they overlay on top of each other, separate them a bit, and limit them to 2"):
        // the two that matter most, side by side with a gap, each its own silhouette at its own proportions
        List<Landmark> lms = chosen(d);
        int n = lms.size();
        float[] xs = new float[n], ws = new float[n];
        for (int i = 0; i < n; i++) {
            Landmark l = lms.get(i);
            ws[i] = (float) (refW * clamp(l.width, 0.02, 0.35));
            xs[i] = (float) (left + (right - left) * clamp(l.x, 0, 1));
        }
        float[] at = spread(xs, ws, left, lineTo - tall * 0.04f, tall * 0.14f);
        float k = n == 0 ? 1 : at[n];
        for (int i = 0; i < n; i++) {
            Landmark l = lms.get(i);
            Path lp = svgPath(l.path);
            if (lp == null) continue;
            float wd = ws[i] * k;
            float ht = (float) (tall * clamp(l.height, 0.1, 1)) * k;
            float x = at[i];
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(wd / 100f, ht / 100f);
            m.postTranslate(x - wd / 2, base - ht);
            lp.transform(m);
            lp.setFillType(Path.FillType.EVEN_ODD);
            int top = l.main ? 0xFF4F4E4B : 0xFF7E7D79;
            pt.setShader(new LinearGradient(0, base - ht, 0, base, top, mix(top, PAPER, 0.35f), Shader.TileMode.CLAMP));
            cv.drawPath(lp, pt);
        }
        pt.setShader(null);
        pt.setColor(LINE);
        cv.drawRect(lineFrom, base, lineTo, base + Math.max(2, h / 180f), pt);
    }

    /** 5.25: a cover draws at most this many landmarks (owner: "limit them to 2"). */
    static final int MOST_LANDMARKS = 2;

    /**
     * The landmarks a cover draws (5.25): the main ones first, then the tallest, at most {@link #MOST_LANDMARKS}, left
     * to right. A design kept from before (three or four landmarks) is drawn with its two that matter most.
     */
    static List<Landmark> chosen(Design d) {
        List<Landmark> all = new ArrayList<>();
        if (d != null && d.landmarks != null)
            for (Landmark l : d.landmarks) if (l != null && l.path != null && !l.path.trim().isEmpty()) all.add(l);
        all.sort((a, b) -> a.main != b.main ? (a.main ? -1 : 1) : Double.compare(b.height, a.height));
        List<Landmark> out = new ArrayList<>(all.subList(0, Math.min(MOST_LANDMARKS, all.size())));
        out.sort((a, b) -> Double.compare(a.x, b.x));
        return out;
    }

    /**
     * Where shapes stand so none touches the next (5.25): centres {@code xs} (left to right) of widths {@code ws}, moved
     * apart until each is {@code gap} clear of the next and all lie within {@code lo} to {@code hi}; when they cannot
     * fit, every shape is made smaller by the same share. Returns the centres, then that share (1 when they fit).
     */
    static float[] spread(float[] xs, float[] ws, float lo, float hi, float gap) {
        int n = xs.length;
        float[] out = new float[n + 1];
        float total = gap * Math.max(0, n - 1);
        for (float w : ws) total += w;
        float k = total <= 0 || total <= hi - lo ? 1f : Math.max(0.2f, (hi - lo - gap * Math.max(0, n - 1)) / (total - gap * Math.max(0, n - 1)));
        float[] w = new float[n];
        for (int i = 0; i < n; i++) { w[i] = ws[i] * k; out[i] = xs[i]; }
        if (n == 0) { out[0] = 1; return out; }
        // keep the group's middle where it was, then push each apart from its neighbour
        for (int i = 1; i < n; i++) {
            float need = out[i - 1] + w[i - 1] / 2 + gap + w[i] / 2;
            if (out[i] < need) {
                float push = (need - out[i]) / 2;
                for (int j = 0; j < i; j++) out[j] -= push;
                out[i] += push;
            }
        }
        for (int i = n - 1; i >= 0; i--) {                       // inside the right edge
            float max = i == n - 1 ? hi - w[i] / 2 : out[i + 1] - w[i + 1] / 2 - gap - w[i] / 2;
            if (out[i] > max) out[i] = max;
        }
        for (int i = 0; i < n; i++) {                            // and the left
            float min = i == 0 ? lo + w[i] / 2 : out[i - 1] + w[i - 1] / 2 + gap + w[i] / 2;
            if (out[i] < min) out[i] = min;
        }
        out[n] = k;
        return out;
    }

    /**
     * An SVG path's data as a Path (3.33): M L H V C S Q T Z, absolute and relative; an arc (A) is drawn as a line to its
     * end point. Null when nothing could be read.
     */
    static Path svgPath(String d) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[MmLlHhVvCcSsQqTtAaZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
                .matcher(d);
        List<String> tk = new ArrayList<>();
        while (m.find()) tk.add(m.group());
        Path p = new Path();
        float cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char cmd = 0, prev = 0;
        int i = 0, drawn = 0;
        try {
            while (i < tk.size()) {
                String t = tk.get(i);
                if (Character.isLetter(t.charAt(0))) {
                    cmd = t.charAt(0);
                    i++;
                    if (cmd == 'Z' || cmd == 'z') {
                        p.close();
                        cx = sx;
                        cy = sy;
                        prev = cmd;
                        continue;
                    }
                } else if (cmd == 0) return null;
                boolean rel = Character.isLowerCase(cmd);
                float ox = rel ? cx : 0, oy = rel ? cy : 0;
                switch (Character.toUpperCase(cmd)) {
                    case 'M': {
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.moveTo(cx, cy); sx = cx; sy = cy;
                        cmd = rel ? 'l' : 'L';                       // following pairs are lines
                        break;
                    }
                    case 'L': cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++)); p.lineTo(cx, cy); drawn++; break;
                    case 'H': cx = (rel ? cx : 0) + Float.parseFloat(tk.get(i++)); p.lineTo(cx, cy); drawn++; break;
                    case 'V': cy = (rel ? cy : 0) + Float.parseFloat(tk.get(i++)); p.lineTo(cx, cy); drawn++; break;
                    case 'C': {
                        float x1 = ox + Float.parseFloat(tk.get(i++)), y1 = oy + Float.parseFloat(tk.get(i++));
                        float x2 = ox + Float.parseFloat(tk.get(i++)), y2 = oy + Float.parseFloat(tk.get(i++));
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.cubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2; drawn++; break;
                    }
                    case 'S': {
                        boolean c = "CcSs".indexOf(prev) >= 0;
                        float x1 = c ? 2 * cx - lcx : cx, y1 = c ? 2 * cy - lcy : cy;
                        float x2 = ox + Float.parseFloat(tk.get(i++)), y2 = oy + Float.parseFloat(tk.get(i++));
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.cubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2; drawn++; break;
                    }
                    case 'Q': {
                        float x1 = ox + Float.parseFloat(tk.get(i++)), y1 = oy + Float.parseFloat(tk.get(i++));
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.quadTo(x1, y1, cx, cy); lcx = x1; lcy = y1; drawn++; break;
                    }
                    case 'T': {
                        boolean q = "QqTt".indexOf(prev) >= 0;
                        float x1 = q ? 2 * cx - lcx : cx, y1 = q ? 2 * cy - lcy : cy;
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.quadTo(x1, y1, cx, cy); lcx = x1; lcy = y1; drawn++; break;
                    }
                    case 'A': {
                        i += 5;                                       // radii, rotation, flags
                        cx = ox + Float.parseFloat(tk.get(i++)); cy = oy + Float.parseFloat(tk.get(i++));
                        p.lineTo(cx, cy); drawn++; break;
                    }
                    default: return null;
                }
                prev = cmd;
            }
        } catch (RuntimeException e) {                      // a cut-off path: keep what was read
            return drawn > 2 ? p : null;
        }
        return drawn > 2 ? p : null;
    }

    private static void shape(Canvas cv, Paint pt, String kind, float x, float wd, float ht, float base) {
        float l = x - wd / 2, r = x + wd / 2, top = base - ht;
        Path p = new Path();
        switch (kind) {
            case "tower":
                cv.drawRect(x - wd * 0.18f, top + ht * 0.12f, x + wd * 0.18f, base, pt);
                cv.drawRect(l, top + ht * 0.1f, r, top + ht * 0.2f, pt);
                cv.drawRect(x - 2, top, x + 2, top + ht * 0.12f, pt);
                break;
            case "spire":
            case "minaret":
                cv.drawRect(x - wd * 0.25f, top + ht * 0.25f, x + wd * 0.25f, base, pt);
                p.moveTo(x - wd * 0.25f, top + ht * 0.25f);
                p.lineTo(x, top);
                p.lineTo(x + wd * 0.25f, top + ht * 0.25f);
                p.close();
                cv.drawPath(p, pt);
                if (kind.equals("minaret")) cv.drawRect(l + wd * 0.15f, top + ht * 0.4f, r - wd * 0.15f, top + ht * 0.45f, pt);
                break;
            case "dome":
                cv.drawRect(l, top + ht * 0.45f, r, base, pt);
                cv.drawArc(l + wd * 0.1f, top + ht * 0.05f, r - wd * 0.1f, top + ht * 0.85f, 180, 180, true, pt);
                cv.drawRect(x - 1.5f, top, x + 1.5f, top + ht * 0.1f, pt);
                break;
            case "arch":
                p.addRect(l, top, r, base, Path.Direction.CW);
                Path hole = new Path();
                hole.addRect(l + wd * 0.25f, top + ht * 0.45f, r - wd * 0.25f, base, Path.Direction.CW);
                hole.addCircle(x, top + ht * 0.45f, wd * 0.25f, Path.Direction.CW);
                p.op(hole, Path.Op.DIFFERENCE);
                cv.drawPath(p, pt);
                break;
            case "opening": {                            // a slim tower open near its top (Kingdom Centre)
                p.addRect(l, top, r, base, Path.Direction.CW);
                Path gap = new Path();
                float hw = wd * 0.3f, hb = top + ht * 0.35f;
                gap.addRect(x - hw, top - 1, x + hw, hb - hw, Path.Direction.CW);
                gap.addCircle(x, hb - hw, hw, Path.Direction.CW);
                p.op(gap, Path.Op.DIFFERENCE);
                cv.drawPath(p, pt);
                break;
            }
            case "mast":
                p.moveTo(x - wd * 0.3f, base);
                p.lineTo(x, top);
                p.lineTo(x + wd * 0.3f, base);
                p.close();
                cv.drawPath(p, pt);
                break;
            case "wheel": {
                Paint ring = new Paint(pt);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(Math.max(2, wd * 0.05f));
                float rad = Math.min(wd, ht) / 2;
                cv.drawCircle(x, top + rad, rad, ring);
                p.moveTo(x - rad * 0.6f, base);
                p.lineTo(x, top + rad);
                p.lineTo(x + rad * 0.6f, base);
                cv.drawPath(p, ring);
                break;
            }
            case "hill":
                cv.drawArc(l, top, r, base + ht, 180, 180, true, pt);
                break;
            case "tree":
                cv.drawRect(x - wd * 0.06f, base - ht * 0.35f, x + wd * 0.06f, base, pt);
                cv.drawOval(l, top, r, base - ht * 0.25f, pt);
                break;
            case "bridge": {
                Paint line = new Paint(pt);
                line.setStyle(Paint.Style.STROKE);
                line.setStrokeWidth(3);
                cv.drawRect(l, base - ht * 0.18f, r, base - ht * 0.12f, pt);
                cv.drawRect(l + wd * 0.2f - 3, top, l + wd * 0.2f + 3, base, pt);
                cv.drawRect(r - wd * 0.2f - 3, top, r - wd * 0.2f + 3, base, pt);
                p.moveTo(l + wd * 0.2f, top);                // the cable hangs between the two towers
                p.quadTo(x, base - ht * 0.1f, r - wd * 0.2f, top);
                cv.drawPath(p, line);
                break;
            }
            case "block":
                cv.drawRect(l, top, r, base, pt);
                break;
            default:                                     // a kind not in the list is left out
                break;
        }
    }

    // ---- shared ----

    /** Any picture cut to the 3:1 banner from its middle (a little above, where skylines sit) and scaled to it. */
    static Bitmap banner(Bitmap src) {
        if (src.getWidth() == W && src.getHeight() == H) return src;
        float want = (float) W / H;
        int sw = src.getWidth(), sh = src.getHeight();
        Rect from;
        if ((float) sw / sh > want) {
            int cw = Math.round(sh * want);
            from = new Rect((sw - cw) / 2, 0, (sw - cw) / 2 + cw, sh);
        } else {
            int ch = Math.round(sw / want);
            int top = Math.max(0, Math.min(sh - ch, Math.round((sh - ch) * 0.4f)));
            from = new Rect(0, top, sw, top + ch);
        }
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(src, from, new Rect(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }
}
