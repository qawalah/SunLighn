package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 4.25 (audit on the phone: a new Amman plan and the Qassim trip on the same days showed each other's shots). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TripsOwnShotsTest {
    private static final long DAY = 86_400_000L, START = 1_796_169_600_000L;

    private static Trip.TripDef trip(String id, String name) {
        Trip.TripDef t = new Trip.TripDef();
        t.id = id;
        t.name = name;
        t.start = START;
        t.days = 3;
        return t;
    }

    private static Trip.Line shot(String id, String city, long t) {
        Trip.Line l = new Trip.Line(id, id, 26.3, 43.9, 26.31, 43.91, 0);
        l.city = city;
        l.timeMs = t;
        return l;
    }

    @Test public void aShotNamedForATripShowsOnlyThere() {
        Trip.TripDef qassim = trip("q", "Qassim, Dec 2 to 4"), amman = trip("a", "Amman, Dec 2 to 4");
        Trip.Line mine = shot("citadel", "Amman", START + DAY);
        mine.trip = "a";
        assertTrue(Trip.holds(amman, mine));
        assertFalse("another trip on the same days does not show it", Trip.holds(qassim, mine));
        Trip.Line loose = shot("loose", "Buraydah", START + DAY);
        // 4.28.4 (audit: deleting a trip spread its shots into every trip on its days): a shot of no trip is in none
        assertFalse("a shot named for no trip shows in no trip", Trip.holds(qassim, loose) || Trip.holds(amman, loose));
    }

    /** 6.42: a shot between two towers lost the second one, and sun and moon together the other body, when it was saved. */
    @Test public void aSavedShotKeepsItsOtherSubjectAndItsLens() {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Trip.Line s = shot("between", "Riyadh", START + DAY);
        s.extras = "[{\"n\":\"Faisaliah\",\"lat\":24.69,\"lon\":46.685,\"h\":267,\"k\":4}]";
        s.hide = s.both = true;
        s.lens = 72;
        String id = Trip.addShot(c, s).id;
        for (Trip.Line l : Trip.loadLines(c)) if (l.id.equals(id)) {
            assertEquals(s.extras, l.extras);
            assertTrue(l.hide && l.both);
            assertEquals(72, l.lens, 0.01);
            return;
        }
        assertTrue("saved", false);
    }

    /** 4.28.4: a shot saved by itself joins the one trip holding its day, once; two trips on that day: neither. */
    @Test public void aShotSavedByItselfJoinsItsOneTripWhenSaved() {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Trip.TripDef a = Trip.addTrip(c, "Amman, Dec 2 to 4", START, 3);
        Trip.Line l = Trip.addShot(c, shot("x", "Amman", START + DAY));
        assertEquals(a.id, l.trip);
        Trip.Line far = Trip.addShot(c, shot("y", "Amman", START + 20 * DAY));
        assertNull("no trip holds its day", far.trip);
        Trip.addTrip(c, "Qassim, Dec 2 to 4", START, 3);
        Trip.Line both = Trip.addShot(c, shot("z", "Amman", START + DAY));
        assertNull("two trips hold its day: it is not ours to choose", both.trip);
        Trip.Line todo = shot("t", "Amman", START + DAY);
        todo.todo = true;
        assertNull(Trip.tripFor(c, todo));
    }

    @Test public void oldShotsGoToTheTripNamedAfterTheirCity() {
        Trip.TripDef qassim = trip("q", "Qassim, Dec 2 to 4"), amman = trip("a", "Amman, Dec 2 to 4");
        Trip.TripDef later = trip("l", "Later");
        later.start = START + 10 * DAY;
        List<Trip.Line> lines = new ArrayList<>(Arrays.asList(shot("1", "Amman", START + DAY), shot("2", "Qassim", START),
                shot("3", "Riyadh", START), shot("4", "Riyadh", START + 11 * DAY)));
        assertTrue(Trip.assignTrips(lines, Arrays.asList(qassim, amman, later)));
        assertEquals("a", lines.get(0).trip);
        assertEquals("q", lines.get(1).trip);
        assertNull("two trips hold it and neither is named after Riyadh: left as it was", lines.get(2).trip);
        assertEquals("one trip holds it", "l", lines.get(3).trip);
    }
}
