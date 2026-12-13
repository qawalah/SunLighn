package dev.qawalah.sunlighn;

import static org.junit.Assert.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 6.9 (owner: "setting his gear then sign up while still keeping his changes"): the gear set on the phone before an
 * account is merged with the account's, never written over it.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CamerasMergeTest {
    private static Cameras.Camera phone(String name, double... zooms) {
        Cameras.Camera c = new Cameras.Camera();
        c.name = name;
        c.phone = true;
        c.zooms = zooms;
        return c;
    }

    private static Cameras.Camera camera(String name, int sensor, double lo, double hi) {
        Cameras.Camera c = new Cameras.Camera();
        c.name = name;
        c.sensor = sensor;
        c.lenses.add(new double[]{lo, hi});
        return c;
    }

    private static List<String> names(List<Cameras.Camera> cams) {
        List<String> out = new ArrayList<>();
        for (Cameras.Camera c : cams) out.add(c.name);
        return out;
    }

    @Test public void thePhonesComeFirstThenTheAccountsNotAlreadyThere() {
        List<Cameras.Camera> mine = Collections.singletonList(phone("My phone", 0.5, 1, 3));
        List<Cameras.Camera> account = Arrays.asList(phone("Pixel", 0.5, 1, 3), camera("A7C", 0, 24, 70));
        assertEquals(Arrays.asList("My phone", "A7C"), names(Cameras.merge(mine, account)));
    }

    @Test public void anEmptySideTakesTheOther() {
        List<Cameras.Camera> account = Arrays.asList(camera("GH4", 2, 12, 35));
        assertEquals(Collections.singletonList("GH4"), names(Cameras.merge(new ArrayList<>(), account)));
        List<Cameras.Camera> mine = Arrays.asList(phone("My phone", 1, 3));
        assertEquals(Collections.singletonList("My phone"), names(Cameras.merge(mine, new ArrayList<>())));
    }

    /** Skip, set the gear, then sign in to an account with its own camera: both are kept, here and in the account. */
    @Test public void signingInMergesTheGearSetBefore() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sunlighn", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        StubServer stub = new StubServer();
        try {
            Social.setBase(c, stub.url());
            Cameras.save(c, Collections.singletonList(phone("My phone", 0.5, 1, 3)));
            stub.on("GET /api/me/cameras", 200, Cameras.toJson(Collections.singletonList(camera("A7C", 0, 24, 70))).toString());
            stub.on("PUT /api/me/cameras", 204, "");
            stub.on("GET /api/me/saved", 200, "{\"lines\":[],\"trips\":[],\"gone\":{}}");
            stub.on("PUT /api/me/saved", 204, "");
            c.getSharedPreferences("sunlighn", android.content.Context.MODE_PRIVATE).edit().putString("social_token", "tok-tok-tok-tok").commit();
            Social.syncNow(c);
            assertEquals(Arrays.asList("My phone", "A7C"), names(Cameras.load(c)));
            assertTrue("the merged list goes up", stub.saw("PUT /api/me/cameras"));
            int put = stub.seen.indexOf("PUT /api/me/cameras");
            String sent = stub.bodies.get(put);
            assertEquals(Arrays.asList("My phone", "A7C"), names(Cameras.fromJson(sent)));
        } finally {
            stub.stop();
        }
    }

    @Test public void sameNameOtherLensesAreTwoCameras() {
        List<Cameras.Camera> mine = Arrays.asList(camera("Main", 0, 24, 70));
        List<Cameras.Camera> account = Arrays.asList(camera("Main", 0, 70, 200));
        assertEquals(2, Cameras.merge(mine, account).size());
    }
}
