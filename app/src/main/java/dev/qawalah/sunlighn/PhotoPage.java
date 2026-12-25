package dev.qawalah.sunlighn;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * 6.52, From a photo: a photo you took, read back into the shot it is ({@link PhotoShot}). The picture on top, where a tap
 * marks the sun (or the moon) and the subject's top; the map under it, where you stood and what you photographed; then what
 * the photo said (when, the lens), each to be put right. What is missing is asked for one thing at a time, in the line over
 * the main key. The photo itself never leaves the phone.
 */
final class PhotoPage extends OverPage {
    interface Host {
        void styleMap(MapView m);
        /** The shot is read: open it. */
        void openPhotoShot(State s);
        /** {lat, lon, zoom} of the map as it is, for a photo that names no place. */
        double[] mapNow();
        boolean online();
    }

    /** All that makes the page, kept so Back from the shot comes back to it as it was. */
    static final class State {
        final PhotoShot shot;
        final Bitmap photo;
        final Uri uri;
        int mark = SUN;          // what a tap on the photo places
        boolean spot;            // a tap on the map places your spot, not the subject
        boolean bodyChosen;      // the sun or the moon was picked by hand
        boolean looked;          // the way was searched for a subject, and nothing fits
        State(PhotoShot shot, Bitmap photo, Uri uri) {
            this.shot = shot;
            this.photo = photo;
            this.uri = uri;
        }
    }

    private static final int SUN = 0, MOON = 1, TOP = 2;
    private static final double LOOK = 3000;              // how far the subject is looked for by itself, metres

    private final State st;
    private final PhotoShot s;
    private final Host host;
    private final Picture picture;
    private final LinearLayout marks, mapHead, facts;
    private final TextView ask, sum, open;
    private final Ui.Note found;
    private final MapView map;
    private final android.widget.EditText search;
    private int generation;
    private boolean zoneAsked, zonePending;      // the place's time zone: asked for once a spot; still on its way
    private boolean openThen, gone;              // Open the shot was tapped before it came; the page is closed

    static void show(Activity a, Ui.Palette p, State st, Host host) { new PhotoPage(a, p, st, host).show(); }

    // ---- reading the file ----

    /** The photo and what it says, or null when it is no picture. Never on the main thread. */
    static State read(Context c, Uri uri) {
        PhotoShot shot = null;
        for (Uri from : new Uri[]{original(c, uri), uri}) {
            if (from == null) continue;
            try (InputStream in = c.getContentResolver().openInputStream(from)) {
                if (in == null) continue;
                android.media.ExifInterface e = new android.media.ExifInterface(in);
                PhotoShot r = PhotoShot.read(e::getAttribute);
                if (shot == null || !shot.hasYou() && r.hasYou()) shot = r;
                if (shot.hasYou()) break;
            } catch (IOException | RuntimeException ignored) {
                // the other way in, or a picture that says nothing
            }
        }
        Bitmap b = null;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            byte[] jpeg = in == null ? null : Photos.clean(in);
            if (jpeg != null) b = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        } catch (IOException | RuntimeException ignored) {
        }
        if (b == null) return null;
        if (shot == null) shot = PhotoShot.read(k -> null);
        shot.width = b.getWidth();
        shot.height = b.getHeight();
        if (shot.hasYou()) shot.declination(new android.hardware.GeomagneticField((float) shot.youLat, (float) shot.youLon, 0,
                shot.timeMs > 0 ? shot.timeMs : System.currentTimeMillis()).getDeclination());
        shot.chooseBody();
        State st = new State(shot, b, uri);
        st.mark = st.shot.up(shot.moon) || !shot.hasYou() || shot.timeMs == 0 ? shot.moon ? MOON : SUN : TOP;
        return st;
    }

    /** Android 10 and later hand photos over without their place: the original is asked for, which the permission allows. */
    private static Uri original(Context c, Uri uri) {
        if (Build.VERSION.SDK_INT < 29) return null;
        try {
            Uri media = android.provider.MediaStore.AUTHORITY.equals(uri.getAuthority()) ? uri : android.provider.MediaStore.getMediaUri(c, uri);
            return media == null ? null : android.provider.MediaStore.setRequireOriginal(media);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- the page ----

    private PhotoPage(Activity a, Ui.Palette p, State st, Host host) {
        super(a, p, "From a photo", false);
        this.st = st;
        this.s = st.shot;
        this.host = host;
        picture = new Picture(a);
        int w = Math.min(a.getResources().getDisplayMetrics().widthPixels, Ui.dp(a, Ui.PAGE_MAX_DP)) - Ui.dp(a, 32);
        int tall = Math.min(Ui.dp(a, 270), (int) (a.getResources().getDisplayMetrics().heightPixels * 0.36f));
        body.addView(picture, new LinearLayout.LayoutParams(-1, Math.min(tall, w * st.photo.getHeight() / Math.max(1, st.photo.getWidth()))));
        marks = column(a);
        body.addView(marks, under(a, 8));

        TextView where = Ui.text(a, "On the map", 17, 700, p.text);
        Ui.asHeading(where);
        body.addView(where, under(a, 20));
        search = new android.widget.EditText(a);
        search.setBackground(Ui.shape(a, p.panel, p.line, 12, false));
        search.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0);
        search.setMinHeight(Ui.dp(a, 48));
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(p.text);
        search.setHintTextColor(p.muted);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v, id, e) -> {
            find(search.getText().toString().trim());
            return true;
        });
        mapHead = column(a);
        body.addView(mapHead, under(a, 8));
        map = new MapView(a);
        map.setTilesScaledToDpi(true);
        map.setMultiTouchControls(true);
        map.setDestroyMode(false);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMinZoomLevel(3.0);
        map.setMaxZoomLevel(19.0);
        host.styleMap(map);
        map.getOverlays().add(new Marks());
        FrameLayout frame = new FrameLayout(a) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {      // the page does not scroll under a finger on the map
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return super.dispatchTouchEvent(e);
            }
        };
        frame.setBackground(Ui.shape(a, p.panel, p.line, 14, false));
        frame.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        frame.setClipToOutline(true);
        frame.addView(map, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, Ui.dp(a, 250));
        ml.topMargin = Ui.dp(a, 8);
        body.addView(frame, ml);
        found = Ui.note(a, p, Ui.Icon.INFO, "");
        body.addView(found, under(a, 8));
        body.addView(search, under(a, 10));
        search.getLayoutParams().height = Ui.dp(a, 48);

        facts = column(a);
        body.addView(facts, under(a, 16));
        body.addView(Ui.note(a, p, Ui.Icon.INFO, "The photo stays on this phone."), under(a, 12));

        sum = Ui.text(a, "", 15, 600, p.text);
        foot.addView(sum, under(a, 0));
        ask = Ui.text(a, "", 13.5f, 400, p.muted);
        foot.addView(ask, under(a, 2));
        open = Ui.button(a, p, "Open the shot", true);
        open.setOnClickListener(v -> {
            String missing = s.missing();
            if (missing == null && zonePending) {               // an hour off is another picture: the answer is waited for
                openThen = true;
                open.setText("Checking the time there…");
            } else if (missing == null) openShot();
            else android.widget.Toast.makeText(a, missing, android.widget.Toast.LENGTH_SHORT).show();
        });
        foot.addView(open, under(a, 10));

        double[] at = host.mapNow();
        map.getController().setZoom(s.hasYou() ? 15.5 : Math.min(17, at[2]));
        map.getController().setCenter(new GeoPoint(s.hasYou() ? s.youLat : at[0], s.hasYou() ? s.youLon : at[1]));
        map.addOnFirstLayoutListener((v, l, t, r, b) -> {
            fit();
            if (!s.hasYou()) toMap();                  // the place is what is wanted first
        });
        paint();
        look();
    }

    /** The map in sight: what is wanted next is on it. */
    private void toMap() {
        post(() -> ((android.widget.ScrollView) body.getParent()).smoothScrollTo(0, Math.max(0, mapHead.getTop() - Ui.dp(a, 44))));
    }

    private void openShot() {
        host.openPhotoShot(st);
        close();
    }

    @Override void closed() {
        gone = true;
        generation++;
        try {
            map.onDetach();
        } catch (IllegalArgumentException ignored) {      // never drawn: nothing to let go of
        }
    }

    private String body() { return s.moon ? "moon" : "sun"; }

    private TimeZone tz() { return s.hasYou() ? Zones.of(a, s.youLat, s.youLon) : TimeZone.getDefault(); }

    /** Everything that says how it stands now. */
    private void paint() {
        s.zone(tz());                                  // nothing when the photo names its own
        paintMarks();
        paintMap();
        paintFacts();
        String missing = s.missing();
        open.setAlpha(missing == null ? 1f : 0.45f);
        if (missing == null) {
            double d = Astro.distance(s.youLat, s.youLon, s.subLat, s.subLon);
            String who = s.subName == null ? "your subject" : s.subName;
            sum.setText("You stood " + Fmt.distance(d) + " " + Astro.compass(Astro.bearing(s.subLat, s.subLon, s.youLat, s.youLon)) + " of " + who + ".");
            ask.setText(bodyLine(who));
        } else {
            sum.setText(missing);
            ask.setText(s.hasYou() && s.timeMs > 0 ? bodyLine(null) : "Android may hide a photo's place from apps. Put it in by hand and the rest follows.");
        }
        map.invalidate();
        picture.invalidate();
    }

    /** "The sun was 4° up, 10° to the right of Big Ben." */
    private String bodyLine(String who) {
        double[] b = s.body(s.moon);
        String up = b[1] < -0.5 ? "below the horizon" : Fmt.up(b[1]);
        String lit = s.moon ? ", " + Math.round(Astro.moonLit(s.timeMs) * 100) + "% lit" : "";
        String line = "The " + body() + " was " + up + lit;
        if (who == null) return line + ", in the " + Astro.compass(b[0]) + ".";
        double off = s.beside();
        if (Math.abs(off) > 120) return line + ", behind you.";
        String beside = Fmt.beside(off, who);
        return line + (beside.isEmpty() ? ", right behind " + who : ", " + beside) + ".";
    }

    // ---- marks on the photo ----

    private void paintMarks() {
        marks.removeAllViews();
        boolean known = s.hasYou() && s.timeMs > 0, sun = !known || s.up(false), moon = known && s.up(true);
        List<String> names = new ArrayList<>();
        List<Integer> what = new ArrayList<>();
        if (sun) { names.add("Sun"); what.add(SUN); }
        if (moon) { names.add("Moon"); what.add(MOON); }
        names.add("Subject's top");
        what.add(TOP);
        if (!what.contains(st.mark)) st.mark = what.get(0);
        if (what.size() > 1) {
            LinearLayout pick = Ui.segmented(a, p, names.toArray(new String[0]), what.indexOf(st.mark), i -> {
                st.mark = what.get(i);
                if (st.mark != TOP && (st.mark == MOON) != s.moon) {
                    s.moon = st.mark == MOON;
                    st.bodyChosen = true;
                    s.sunX = Double.NaN;             // it was the other one's place
                    look();
                }
                paint();
            });
            pick.setContentDescription("A tap on the photo marks: " + names.get(what.indexOf(st.mark)));
            marks.addView(pick, new LinearLayout.LayoutParams(-1, -2));
        }
        String words = st.mark == TOP ? s.hasTop() ? "Tap again to move the mark." : "Tap the top of what you photographed."
                : s.hasSun() ? "That says which way you looked. Tap again to move it."
                : "Tap the " + body() + " in the photo, if it shows: it says exactly which way you looked.";
        TextView t = Ui.text(a, words, 13.5f, 400, p.muted);
        t.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        marks.addView(t, under(a, 6));
    }

    private void marked(double x, double y) {
        if (st.mark == TOP) {
            if (!s.hasTop()) toMap();                  // the subject that way is on it
            s.topX = x;
            s.topY = y;
        } else {
            s.sunX = x;
            s.sunY = y;
            if (!s.hasTop()) st.mark = TOP;            // the next thing to say
        }
        if (s.subPicked) byPhoto();
        paint();
        look();
    }

    /** The photo as it is, whole; a tap marks. */
    private final class Picture extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF at = new RectF();
        private final Path corner = new Path();
        private float downX, downY;

        Picture(Context c) {
            super(c);
            setClickable(true);
            setContentDescription("Your photo. Tap where the sun is, then the top of your subject");
            setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
            setBackground(Ui.shape(c, p.raised, 0, 14, false));
            setClipToOutline(true);
        }

        private void fitPhoto() {
            float k = Math.min(getWidth() / (float) st.photo.getWidth(), getHeight() / (float) st.photo.getHeight());
            float w = st.photo.getWidth() * k, h = st.photo.getHeight() * k;
            at.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        }

        @Override protected void onDraw(Canvas c) {
            fitPhoto();
            c.drawBitmap(st.photo, null, at, paint);
            float k = getResources().getDisplayMetrics().density;
            if (s.hasSun()) {
                float x = at.left + (float) s.sunX * at.width(), y = at.top + (float) s.sunY * at.height();
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(5 * k);
                paint.setColor(0x80000000);
                c.drawCircle(x, y, 18 * k, paint);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(s.moon ? 0xFFD9C9FF : 0xFFFFC44D);
                c.drawCircle(x, y, 18 * k, paint);
            }
            if (s.hasTop()) {                                   // a bracket sitting on the top
                float x = at.left + (float) s.topX * at.width(), y = at.top + (float) s.topY * at.height();
                corner.reset();
                corner.moveTo(x - 16 * k, y + 8 * k);
                corner.lineTo(x - 16 * k, y);
                corner.lineTo(x + 16 * k, y);
                corner.lineTo(x + 16 * k, y + 8 * k);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(5 * k);
                paint.setColor(0x80000000);
                c.drawPath(corner, paint);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(0xFFFFFFFF);
                c.drawPath(corner, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
            }
            return super.onTouchEvent(e);
        }

        @Override public boolean performClick() {
            super.performClick();
            fitPhoto();
            if (at.contains(downX, downY)) marked((downX - at.left) / at.width(), (downY - at.top) / at.height());
            return true;
        }
    }

    // ---- the map ----

    private void paintMap() {
        mapHead.removeAllViews();
        if (!s.hasYou()) st.spot = true;
        mapHead.addView(Ui.segmented(a, p, new String[]{"Your spot", "Subject"}, st.spot ? 0 : 1, i -> {
            st.spot = i == 0;
            paint();
        }), new LinearLayout.LayoutParams(-1, -2));
        search.setHint(st.spot ? "Search where you stood" : "Search your subject");
        map.setContentDescription(st.spot ? "Map: tap where you stood" : "Map: tap your subject");
        String note;
        if (st.spot) note = s.hasYou() ? "From the photo. Tap the map to put it right." : "Tap where you stood.";
        else if (s.hasSubject()) note = (s.subPicked ? "" : "Found: ") + (s.subName == null ? s.subPicked ? "Your subject" : "a building" : s.subName)
                + (s.subHeight > 0 ? ", " + Fmt.height(s.subHeight) + " tall" : "") + ". Wrong? Tap another.";
        else if (st.looked) note = "Nothing found that way. Tap your subject on the map.";
        else note = s.camera() == null ? "Tap your subject. It says which way you looked." : "Tap your subject on the map.";
        found.setText(note);
    }

    private void tapped(double lat, double lon, String name, double height) {
        if (st.spot) {
            s.youLat = lat;
            s.youLon = lon;
            st.spot = false;
            zoneAsked = zonePending = false;
            if (!st.bodyChosen) s.chooseBody();
        } else {
            s.subLat = lat;
            s.subLon = lon;
            s.subPicked = true;
            s.subName = name;
            s.subHeight = height;
            if (height <= 0) byPhoto();
        }
        paint();
        look();
    }

    private void byPhoto() {
        double h = s.heightByPhoto();
        if (h > 0) s.subHeight = h;
    }

    private void find(String words) {
        Ui.hideKeyboard(this);
        if (words.isEmpty()) return;
        if (!host.online()) {
            android.widget.Toast.makeText(a, "Searching needs a network. Tap the map instead.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        final int g = generation;
        final double[] near = {map.getMapCenter().getLatitude(), map.getMapCenter().getLongitude()};
        Places.search(words, near, s.hasYou(), places -> {
            if (g != generation) return;
            if (places == null || places.isEmpty()) {
                android.widget.Toast.makeText(a, places == null ? "The search got no answer. Try again." : "Nothing found. Try another name.", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            int n = Math.min(6, places.size());
            String[] names = new String[n], lines = new String[n];
            for (int i = 0; i < n; i++) {
                names[i] = places.get(i).name;
                lines[i] = Places.heading(places.get(i));
            }
            PickSheet.open(a, p, st.spot ? "Where you stood" : "Your subject", names, lines, null, null, null, -1, i -> {
                Places.Place pl = places.get(i);
                boolean spot = st.spot;
                search.setText("");
                tapped(pl.lat, pl.lon, pl.name, pl.height);
                if (spot) map.getController().setCenter(new GeoPoint(pl.lat, pl.lon));
                fit();
            });
        });
    }

    /** You and the subject in sight; you alone, close in. */
    private void fit() {
        if (!s.hasYou() || map.getWidth() == 0) return;
        if (!s.hasSubject()) {
            map.getController().setZoom(15.5);
            map.getController().setCenter(new GeoPoint(s.youLat, s.youLon));
            return;
        }
        double n = Math.max(s.youLat, s.subLat), so = Math.min(s.youLat, s.subLat), e = Math.max(s.youLon, s.subLon), w = Math.min(s.youLon, s.subLon);
        if (e - w > 180) return;
        double pad = Math.max(n - so, (e - w) * Math.cos(Math.toRadians(n))) * 0.25 + 0.0008;
        map.zoomToBoundingBox(new BoundingBox(Math.min(85, n + pad), Math.min(180, e + pad), Math.max(-85, so - pad), Math.max(-180, w - pad)), false, Ui.dp(a, 14));
    }

    /** You, the way the camera looked and how wide, the way to the sun, the subject. */
    private final class Marks extends Overlay {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wedge = new Path();

        @Override public void draw(Canvas c, MapView m, boolean shadow) {
            if (shadow || !s.hasYou()) return;
            float k = getResources().getDisplayMetrics().density, far = (float) Math.hypot(m.getWidth(), m.getHeight()) * 1.5f;
            Point y = m.getProjection().toPixels(new GeoPoint(s.youLat, s.youLon), null);
            double[] cam = s.camera();
            paint.setPathEffect(null);
            paint.setStrokeCap(Paint.Cap.ROUND);
            if (cam != null) {
                double half = Math.toDegrees(Math.atan(Math.abs(s.inLens(1, 0.5)[0])));
                float len = Math.min(far, 170 * k);
                wedge.reset();
                wedge.moveTo(y.x, y.y);
                for (int i = 0; i <= 8; i++) {
                    double r = Math.toRadians(cam[0] - half + half * 2 * i / 8);
                    wedge.lineTo(y.x + (float) Math.sin(r) * len, y.y - (float) Math.cos(r) * len);
                }
                wedge.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(p.accent, 0x33));
                c.drawPath(wedge, paint);
            }
            int bodyInk = s.moon ? p.violet : p.amber;
            if (s.timeMs > 0 && s.body(s.moon)[1] > -1) {
                double r = Math.toRadians(s.body(s.moon)[0]);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setColor(bodyInk);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * k, 5 * k}, 0));
                c.drawLine(y.x, y.y, y.x + (float) Math.sin(r) * far, y.y - (float) Math.cos(r) * far, paint);
                paint.setPathEffect(null);
            }
            if (s.hasSubject()) {
                Point b = m.getProjection().toPixels(new GeoPoint(s.subLat, s.subLon), null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3 * k);
                paint.setColor(p.text);
                c.drawLine(y.x, y.y, b.x, b.y, paint);
                FrameView.subjectDot(c, paint, b.x, b.y, k);
            }
            FrameScreen.youDot(c, paint, y.x, y.y, k);
        }

        @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView m) {
            GeoPoint g = (GeoPoint) m.getProjection().fromPixels((int) e.getX(), (int) e.getY());
            tapped(g.getLatitude(), g.getLongitude(), null, 0);
            return true;
        }
    }

    // ---- what the photo said ----

    private void paintFacts() {
        facts.removeAllViews();
        boolean time = s.timeMs > 0;
        fact(Ui.Icon.CLOCK, "Taken", time ? Fmt.date(a, s.timeMs, tz()) + " · " + Fmt.time(a, s.timeMs, tz()) : "Not in the photo: set it",
                time && s.zoneGuessed ? !s.hasYou() || Zones.known(a, s.youLat, s.youLon) ? "The clock of the place." : zonePending ? "Checking the time zone there…"
                        : "By this phone's time zone: the place's is not known." : null, this::askTime);
        fact(Ui.Icon.CAMERA, "Lens", Math.round(s.lensUsed()) + " mm · " + Spots.phoneZoom(s.lensUsed()),
                s.lens > 0 ? null : "Not in the photo: a phone's main camera.", this::askLens);
        double[] c = s.camera();
        if (c != null) fact(Ui.Icon.NORTH, "Looking", Astro.compass(c[0]) + " · " + Math.round(c[0]) % 360 + "°",
                s.wayBy() == PhotoShot.BY_SUN ? "By the " + body() + " in the photo." : s.wayBy() == PhotoShot.BY_MAP ? "By your subject on the map."
                        : "By the phone's compass, which can be 10° off.", null);
    }

    private void fact(Ui.Icon icon, String name, String value, String line, Runnable change) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, 52));
        android.widget.ImageView ic = new android.widget.ImageView(a);
        ic.setImageDrawable(Ui.icon(a, icon, p.muted));
        row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
        LinearLayout words = column(a);
        words.addView(Ui.text(a, name + "  " + value, 15, 600, p.text));
        if (line != null) words.addView(Ui.text(a, line, 13, 400, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(a, 12));
        row.addView(words, wl);
        if (change != null) {
            TextView k = Ui.text(a, "Change", 14, 600, p.accent);
            row.addView(k);
            row.setClickable(true);
            Ui.pressable(row);
            Ui.asButton(row);
            row.setContentDescription(name + ": " + value + ". Change it");
            row.setOnClickListener(v -> change.run());
        }
        facts.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void askTime() {
        TimeZone tz = tz();
        Calendar k = Calendar.getInstance(tz);
        if (s.timeMs > 0) k.setTimeInMillis(s.timeMs);
        DatePickerDialog d = new DatePickerDialog(a, Ui.dialogTheme(p), (v, y, mo, dd) -> new TimePickerDialog(a, Ui.dialogTheme(p), (t, h, mi) -> {
            s.typed(y, mo, dd, h, mi);
            took();
        }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(a)).show(),
                k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH));
        d.getDatePicker().setMaxDate(System.currentTimeMillis());
        d.show();
    }

    private void took() {
        s.zone(tz());
        if (!st.bodyChosen) s.chooseBody();
        paint();
        look();
    }

    private static final int[] LENSES = {13, 16, 20, 24, 26, 28, 35, 48, 50, 70, 85, 105, 120, 135, 200, 300, 400};

    private void askLens() {
        String[] names = new String[LENSES.length];
        int now = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = LENSES[i] + " mm · " + Spots.phoneZoom(LENSES[i]);
            if (LENSES[i] == Math.round(s.lensUsed())) now = i;
        }
        PickSheet.open(a, p, "Lens, full-frame mm", names, null, now, i -> {
            s.lens = LENSES[i];
            paint();
            look();
        });
    }

    // ---- the subject found, its height and its name ----

    /** Off the main thread: the place's time zone, the building the camera looked at, and what it is called. */
    private void look() {
        final int g = ++generation;
        st.looked = false;
        if (!s.hasYou()) return;
        // The zone is waited for only when the photo names none: its moment, so where the sun stood, hangs on it
        final boolean zone = !Zones.known(a, s.youLat, s.youLon), first = zone && s.zoneGuessed && !zoneAsked;
        final double[] top = s.top();
        final boolean online0 = host.online();
        if (online0 && first) zoneAsked = zonePending = true;
        final boolean picked = s.subPicked, named = s.subName != null, online = online0;
        final double la = s.youLat, lo = s.youLon, pla = s.subLat, plo = s.subLon, slack = s.slack(), byPhoto = s.heightByPhoto();
        new Thread(() -> {
            if (online && first) {
                Zones.fetchNow(a, la, lo);
                a.runOnUiThread(() -> {
                    if (gone || la != s.youLat || lo != s.youLon) return;
                    zonePending = false;
                    s.zone(tz());
                    if (openThen && s.missing() == null) {
                        openShot();
                        return;
                    }
                    openThen = false;
                    open.setText("Open the shot");
                    paint();
                    look();                                    // with the right moment
                });
                return;
            }
            PhotoShot.Thing t = null;
            double tall = 0;
            boolean asked = false;
            if (picked) {
                Buildings.Raw b = Buildings.buildingAt(a, pla, plo, 15);
                if (b != null && !b.guessed) tall = b.height;       // the map's own height; else the photo's; else a guess
                else if (byPhoto > 0) tall = byPhoto;
                else if (b != null) tall = b.height;
            } else if (top != null) {
                double[] far = Astro.destination(la, lo, top[0], LOOK);
                Buildings.Area area = Buildings.loadNow(a, la, lo, far[0], far[1], true);
                t = PhotoShot.along(area, la, lo, top[0], top[1], slack);
                asked = area != null;
            }
            final PhotoShot.Thing thing = t;
            final double height = tall;
            final boolean none = asked && t == null;
            double nla = t != null ? t.lat : pla, nlo = t != null ? t.lon : plo;
            a.runOnUiThread(() -> {
                if (g != generation) return;
                s.zone(tz());
                if (!picked) {
                    st.looked = none;
                    if (thing != null || none) {
                        s.subLat = thing == null ? Double.NaN : thing.lat;
                        s.subLon = thing == null ? Double.NaN : thing.lon;
                        s.subName = null;
                        s.subHeight = thing == null ? 0 : thing.height;
                        if (thing != null && thing.guessed) byPhoto();
                    }
                } else if (!named && height > 0) s.subHeight = height;
                if (!st.bodyChosen && !s.hasSun()) s.chooseBody();
                paint();
                fit();
            });
            if (online && zone && Zones.fetchNow(a, la, lo) != null) a.runOnUiThread(() -> { if (g == generation) paint(); });
            if (!online || Double.isNaN(nla) || picked && named) return;
            String name = Places.thingNow(nla, nlo);
            if (name != null) a.runOnUiThread(() -> {
                if (g != generation) return;
                s.subName = name;
                paint();
            });
        }, "photo-look").start();
    }

    // ---- for the screen tests ----

    void tapPhotoForTest(double x, double y) { marked(x, y); }
    void tapMapForTest(double lat, double lon) { tapped(lat, lon, null, 0); }
    void setTimeForTest(int y, int mo, int d, int h, int mi) {
        s.typed(y, mo, d, h, mi);
        took();
    }
    PhotoShot shotForTest() { return s; }
}
