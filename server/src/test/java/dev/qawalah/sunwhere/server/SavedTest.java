package dev.qawalah.sunwhere.server;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The account's saved shots and trips (0.5): kept, private, checked. */
class SavedTest extends ProfileTest {
    @Test
    void savedIsKeptAndPrivate() throws Exception {
        String t = account("Saver Person", "saver_p");
        R none = call("GET", "/api/me/saved", t, null);
        assertEquals(200, none.status());
        assertEquals(0, none.j().size());
        Map<String, Object> doc = Map.of("lines", List.of(Map.of("id", "s1", "name", "Big Ben", "u", 5)),
                "trips", List.of(Map.of("id", "t1", "name", "London")), "gone", Map.of("s0", 3));
        assertEquals(200, call("PUT", "/api/me/saved", t, doc).status());
        R back = call("GET", "/api/me/saved", t, null);
        assertEquals("Big Ben", back.j().path("lines").get(0).path("name").asText());
        assertEquals(3, back.j().path("gone").path("s0").asInt());
        assertEquals(401, call("GET", "/api/me/saved", null, null).status());
        String other = account("Other Saver", "other_s");
        assertEquals(0, call("GET", "/api/me/saved", other, null).j().size());
        assertEquals(400, call("PUT", "/api/me/saved", t, Map.of("lines", "no")).status());
    }
}
