package dev.qawalah.sunwhere.server;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The account's cameras (0.3): kept, private, limited. */
class CamerasTest extends ProfileTest {
    @Test
    void camerasAreKeptAndPrivate() throws Exception {
        String t = account("Cam Person", "cam_person");
        R none = call("GET", "/api/me/cameras", t, null);
        assertEquals(200, none.status());
        assertEquals(0, none.j().size());
        List<Map<String, Object>> cams = List.of(Map.of("name", "My phone", "phone", true, "zooms", List.of(0.5, 1, 3)));
        assertEquals(200, call("PUT", "/api/me/cameras", t, Map.of("cameras", cams)).status());
        R back = call("GET", "/api/me/cameras", t, null);
        assertEquals("My phone", back.j().get(0).get("name").asText());
        assertEquals(401, call("GET", "/api/me/cameras", null, null).status());
        String other = account("Other Person", "other_p");
        assertEquals(0, call("GET", "/api/me/cameras", other, null).j().size());
        R big = call("PUT", "/api/me/cameras", t, Map.of("cameras", java.util.Collections.nCopies(13, Map.of("name", "x"))));
        assertEquals(400, big.status());
    }
}
