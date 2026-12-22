package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 0.11: reports, what they hide, and the admin's answers to them. */
class ReportsTest extends Rig {
    private R report(String token, String kind, String id) throws Exception {
        return call("POST", "/api/report", token, Map.of("kind", kind, "id", id, "reason", "Not a real place"));
    }

    /** Everyone has been here for a week and gave an email. */
    private void older() { app.store.update("UPDATE account SET created=created-" + 8 * 86400 + ", email=handle||'@example.com'"); }

    @Test
    void throwawayAccountsHideNothing() throws Exception {
        String o = account("owner");
        publish(o, "guide-0001", "public", "London");
        String[] t = new String[4];
        for (int i = 0; i < 4; i++) {
            t[i] = account("new_" + i);
            assertEquals("{\"ok\":true}", report(t[i], "guide", "guide-0001").text());
        }
        assertEquals(200, call("GET", "/api/guides/guide-0001", null, null).status());
        JsonNode item = admin("GET", "reports", null).j().get("items").get(0);
        assertEquals(4, item.get("reports").size(), "the admin sees them all the same");
        assertEquals("Not a real place", item.get("reports").get(0).get("reason").asText());
        assertEquals("T London", item.get("title").asText());

        older();                                            // a week later they can be believed
        report(t[0], "guide", "guide-0001");
        assertEquals(404, call("GET", "/api/guides/guide-0001", null, null).status());
        JsonNode mine = call("GET", "/api/me/guides", o, null).j().get(0);
        assertEquals("hidden", mine.get("state").asText());
        assertTrue(mine.get("stateReason").asText().contains("reports"));
        assertEquals(200, call("GET", "/api/guides/guide-0001", o, null).status(), "its owner still opens it");
    }

    @Test
    void oneHomeIsOneReport() throws Exception {
        String o = account("owner");
        publish(o, "guide-0001", "public", "London");
        String[] t = new String[3];
        for (int i = 0; i < 3; i++) t[i] = account("near_" + i);
        older();
        for (int i = 0; i < 3; i++) {
            from = "2001:db8:1:2::" + (i + 1);
            report(t[i], "guide", "guide-0001");
        }
        assertEquals(200, call("GET", "/api/guides/guide-0001", null, null).status());
    }

    @Test
    void theAdminAnswers() throws Exception {
        String o = account("owner");
        publish(o, "guide-0001", "public", "London");
        call("PUT", "/api/guides/guide-0001/card", o, Pictures.PNG);
        String[] t = new String[4];
        for (int i = 0; i < 4; i++) t[i] = account("sure_" + i);
        older();
        for (int i = 0; i < 3; i++) report(t[i], "guide", "guide-0001");
        assertEquals(404, call("GET", "/g/guide-0001", null, null).status());
        assertEquals("reports", admin("GET", "reports", null).j().get("items").get(0).get("hiddenBy").asText());
        assertEquals(200, admin("GET", "guides/guide-0001/picture", null).status());
        assertEquals(403, call("GET", "/api/admin/guides/guide-0001/picture", null, null).status());

        assertEquals(204, admin("POST", "guides/guide-0001/clear-reports", null).status());
        assertEquals(200, call("GET", "/g/guide-0001", null, null).status());
        assertEquals(0, admin("GET", "reports", null).j().get("items").size());
        for (int i = 0; i < 4; i++) report(t[i], "guide", "guide-0001");
        assertEquals(200, call("GET", "/g/guide-0001", null, null).status(), "found right once: reports do not hide it again");

        assertEquals(204, admin("POST", "guides/guide-0001/hide", Map.of("reason", "The photo is someone else's.")).status());
        assertEquals("Taken down by SunWhere: The photo is someone else's.", call("GET", "/api/me/guides", o, null).j().get(0).get("stateReason").asText());
        assertEquals(0, admin("GET", "reports", null).j().get("items").size(), "answered");
        assertEquals(204, call("DELETE", "/api/guides/guide-0001", o, null).status());
        assertEquals(403, call("PUT", "/api/guides/guide-0001", o, guide("public", "London")).status(), "not under the same id");
        publish(o, "guide-0002", "public", "London");
        assertEquals(403, call("PUT", "/api/guides/guide-0002/card", o, Pictures.PNG).status(), "nor with the same card");
        assertEquals(204, call("PUT", "/api/guides/guide-0002/card", o, Pictures.make("png", 60, 40)).status());

        JsonNode log = admin("GET", "health", null).j().get("log");
        assertEquals("hide", log.get(0).get("action").asText());
        assertEquals("keep", log.get(1).get("action").asText());
    }

    @Test
    void commentsResultsAndPeople() throws Exception {
        String o = account("owner"), a = account("aya");
        publish(o, "guide-0001", "public", "London");
        String c = call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "Buy my watch")).j().get(0).get("id").asText();
        call("PUT", "/api/results/result-0001", a, Map.of("guide", "guide-0001"));
        call("PUT", "/api/results/result-0001/photo", a, Pictures.JPEG);
        String[] t = new String[3];
        for (int i = 0; i < 3; i++) t[i] = account("sure_" + i);
        older();
        assertEquals(400, report(a, "comment", c).status(), "not your own");
        assertEquals(404, report(o, "comment", "nothing-here").status());
        assertEquals(400, report(o, "city", "london").status());
        for (String x : t) {
            report(x, "comment", c);
            report(x, "result", "result-0001");
            assertEquals(200, report(x, "person", "aya").status());
        }
        assertEquals(0, call("GET", "/api/guides/guide-0001/comments", null, null).j().size());
        assertEquals(0, call("GET", "/api/guides/guide-0001", null, null).j().get("comments").asInt());
        assertEquals(0, call("GET", "/api/guides/guide-0001/results", null, null).j().size());
        assertEquals(404, call("GET", "/r/result-0001.jpg", null, null).status());
        assertEquals(200, call("GET", "/api/people/aya", null, null).status(), "a person is only listed");
        assertEquals(3, admin("GET", "reports", null).j().get("items").size());

        assertEquals(204, admin("POST", "comments/" + c + "/clear-reports", null).status());
        assertEquals(1, call("GET", "/api/guides/guide-0001/comments", null, null).j().size());
        assertEquals(204, admin("DELETE", "comments/" + c, null).status());
        assertEquals(0, call("GET", "/api/guides/guide-0001/comments", null, null).j().size());
        assertEquals(204, admin("POST", "comments/" + c + "/unhide", null).status());
        assertEquals(1, call("GET", "/api/guides/guide-0001/comments", null, null).j().size());
        assertEquals(204, admin("POST", "accounts/aya/ban", null).status());
        assertEquals(1, admin("GET", "reports", null).j().get("items").size(), "the result still waits");
        assertEquals(404, admin("POST", "comments/none-such/hide", null).status());
        assertEquals(404, admin("POST", "cities/london/hide", null).status());
    }

    @Test
    void theAdminLooksRound() throws Exception {
        String o = account("owner"), a = account("aya");
        call("PUT", "/api/me/email", a, Map.of("email", "aya@example.com"));
        for (int i = 0; i < 55; i++) publish(o, "guide-10" + (10 + i), i % 5 == 0 ? "link" : "public", i < 5 ? "Paris" : "London");
        call("POST", "/api/guides/guide-1011/comments", a, Map.of("text", "Hello"));
        JsonNode g = admin("GET", "guides", null).j();
        assertEquals(50, g.get("items").size());
        assertTrue(g.get("more").asBoolean());
        JsonNode last = g.get("items").get(49);
        assertEquals(5, admin("GET", "guides?before=" + last.get("updated") + "&after=" + last.get("id").asText(), null).j().get("items").size());
        assertEquals(5, admin("GET", "guides?q=paris", null).j().get("items").size());
        assertEquals(11, admin("GET", "guides?filter=link", null).j().get("items").size());
        assertEquals(0, admin("GET", "guides?filter=hidden", null).j().get("items").size());
        assertEquals("aya", admin("GET", "people?q=aya@ex", null).j().get(0).get("handle").asText());
        JsonNode p = admin("GET", "people/aya", null).j();
        assertEquals("Hello", p.get("commentRows").get(0).get("words").asText());
        assertFalse(p.toString().contains("aya@example.com"), "an address is searched for, not shown");
        assertEquals(1, admin("GET", "comments", null).j().size());
        JsonNode s = admin("GET", "stats", null).j();
        assertEquals(30, s.get("days").size());
        assertEquals(2, s.get("days").get(29).get("accounts").asInt());
        assertEquals(2, s.get("accounts").get("active_7d").asInt());
        int before = s.get("requests_today").asInt();
        call("GET", "/healthz", null, null);
        assertEquals(before + 1, admin("GET", "stats", null).j().get("requests_today").asInt(), "the health check is not a request");
        again();
        assertTrue(admin("GET", "stats", null).j().get("requests_today").asInt() > before, "kept over a restart");
        JsonNode h = admin("POST", "backup", null).j();
        assertTrue(h.get("backup_at").asLong() > 0 && h.get("backup_bytes").asLong() > 0);
        assertEquals("0.11", h.get("version").asText());
    }

    /** From a guide's web page, without an account: the admin reads them, and they hide nothing. */
    @Test
    void reportsFromTheWebPage() throws Exception {
        String o = account("owner");
        publish(o, "guide-0001", "public", "London");
        publish(o, "guide-0002", "public", "London");
        for (int i = 0; i < 5; i++)
            assertEquals(200, call("POST", "/g/guide-0001/report", null, "reason=Not+there", "Content-Type", "application/x-www-form-urlencoded").status());
        report(account("aya"), "guide", "guide-0002");
        assertEquals(200, call("GET", "/g/guide-0001", null, null).status());
        JsonNode l = admin("GET", "reports", null).j().get("items");
        assertEquals("guide-0002", l.get(0).get("id").asText(), "one with a name before five without");
        assertEquals(5, l.get(1).get("reports").size());
        assertTrue(l.get(1).get("reports").get(0).has("web"));
        assertEquals("Not there", l.get(1).get("reports").get(0).get("reason").asText());
        assertEquals(6, admin("GET", "stats", null).j().get("open_reports").asInt());
        assertEquals(204, admin("POST", "guides/guide-0001/hide", null).status());
        assertEquals(1, admin("GET", "reports", null).j().get("items").size());
        assertEquals(204, admin("POST", "guides/guide-0001/unhide", Map.of("undo", true)).status());
        assertEquals(2, admin("GET", "reports", null).j().get("items").size(), "Undo puts the reports back too");
        assertEquals(204, admin("POST", "guides/guide-0001/clear-reports", null).status());
        assertEquals(1, admin("GET", "reports", null).j().get("items").size());
        assertEquals(200, call("GET", "/g/guide-0001", null, null).status());
    }

    /** M4. */
    @Test
    void wrongTokensAreCounted() throws Exception {
        from = "10.99.0.1";
        for (int i = 0; i < 10; i++) assertEquals(403, call("GET", "/api/admin/stats", null, null, "X-Admin-Token", "guess" + i).status());
        assertEquals(429, call("GET", "/api/admin/stats", null, null, "X-Admin-Token", cfg.adminToken).status());
        from = "10.99.0.2";
        assertEquals(200, admin("GET", "stats", null).status());
    }
}
