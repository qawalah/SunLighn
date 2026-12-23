package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 0.11: a token for each phone, passwords, handles and mail. */
class SessionsTest extends Rig {
    private R signIn(String name, String password, String device) throws Exception {
        return call("POST", "/api/accounts/recover", null, Map.of("name", name, "password", password, "device", device));
    }

    @Test
    void twoPhonesStaySignedIn() throws Exception {
        String one = account("omar");
        R r = signIn("omar", "pass-omar", "Pixel 8");
        assertEquals(200, r.status(), "the 6.39 app reads 200");
        String two = r.j().get("token").asText();
        JsonNode l = call("GET", "/api/me/sessions", two, null).j();
        assertEquals(2, l.size());
        JsonNode mine = l.get(0).get("current").asBoolean() ? l.get(0) : l.get(1), other = l.get(0) == mine ? l.get(1) : l.get(0);
        assertEquals("Pixel 8", mine.get("device").asText());
        assertFalse(other.get("current").asBoolean());
        assertFalse(l.toString().contains("hash"));
        assertEquals(404, call("DELETE", "/api/me/sessions/" + other.get("id").asText(), account("sara"), null).status(), "nobody else's");
        assertEquals(204, call("DELETE", "/api/me/sessions/" + other.get("id").asText(), two, null).status());
        assertEquals(401, call("GET", "/api/me", one, null).status());
        assertEquals(204, call("POST", "/api/me/signout", two, null).status());
        assertEquals(401, call("GET", "/api/me", two, null).status());
    }

    @Test
    void aNewPasswordSignsTheOthersOut() throws Exception {
        String one = account("omar"), two = signIn("omar", "pass-omar", "").j().get("token").asText();
        assertEquals(403, call("PUT", "/api/me/password", two, Map.of("old", "not this one", "new", "another one")).status());
        assertEquals(400, call("PUT", "/api/me/password", two, Map.of("old", "pass-omar", "new", "short")).status());
        assertEquals(204, call("PUT", "/api/me/password", two, Map.of("old", "pass-omar", "new", "another one")).status());
        assertEquals(200, call("GET", "/api/me", two, null).status());
        assertEquals(401, call("GET", "/api/me", one, null).status());
        assertEquals(403, signIn("omar", "pass-omar", "").status());
        String three = signIn("omar", "another one", "").j().get("token").asText();
        assertEquals(204, call("DELETE", "/api/me/sessions", three, null).status());
        assertEquals(401, call("GET", "/api/me", two, null).status());
        assertEquals(200, call("GET", "/api/me", three, null).status());
    }

    @Test
    void passwordsAreKeptSaltedAndOldOnesAreWrittenAgain() throws Exception {
        account("omar");
        account("sara");
        String a = app.store.passwordOf(app.store.byHandle("omar").id);
        assertTrue(a.matches("pbkdf2\\$\\d+\\$[^$]+\\$[^$]+"), a);
        // as 0.10 kept them: a chosen password as typed, a generated code without its dashes
        String omar = app.store.byHandle("omar").id, sara = app.store.byHandle("sara").id;
        app.store.setPassword(omar, Text.hash("My own Pass 42"));
        app.store.setPassword(sara, Text.hash("K7QM2XPD9TRW"));
        assertEquals(403, signIn("omar", "my own pass 42", "").status());
        assertFalse(app.store.passwordOf(omar).startsWith("pbkdf2$"));
        assertEquals(200, signIn("omar", "My own Pass 42", "").status());
        assertEquals(200, call("POST", "/api/accounts/recover", null, Map.of("name", "N sara", "recovery", "k7qm-2xpd-9trw")).status());
        for (String id : List.of(omar, sara)) assertTrue(app.store.passwordOf(id).startsWith("pbkdf2$"));
        assertEquals(200, signIn("omar", "My own Pass 42", "").status());
        assertEquals(200, call("POST", "/api/accounts/recover", null, Map.of("name", "sara", "recovery", "K7QM-2XPD-9TRW")).status());
    }

    @Test
    void tenWrongPasswordsCloseTheDoorForAnHour() throws Exception {
        account("omar");
        account("sara");
        from = "10.9.9.7";
        for (int i = 0; i < 10; i++) assertEquals(403, signIn("omar", "guess number " + i, "").status());
        assertEquals(429, signIn("omar", "pass-omar", "").status(), "from that address");
        from = null;
        assertEquals(200, signIn("sara", "pass-sara", "").status());
    }

    /** L6: a name that is someone's handle. */
    @Test
    void aNameLikeAHandleDoesNotStandInTheWay() throws Exception {
        account("omar");
        assertEquals(201, call("POST", "/api/accounts", null, Map.of("name", "omar", "handle", "someone_else", "password", "their password")).status());
        assertEquals("omar", signIn("omar", "pass-omar", "").j().get("handle").asText());
        assertEquals("someone_else", signIn("omar", "their password", "").j().get("handle").asText());
        assertEquals("omar", signIn("@omar", "pass-omar", "").j().get("handle").asText());
    }

    /** M1: the code ran for 20 days; and the tries are counted before the code is looked at. */
    @Test
    void aResetCodeRunsOutAndHasFiveTries() throws Exception {
        List<String> mails = new ArrayList<>();
        Mailer.sink = (to, text) -> mails.add(text);
        try {
            String t = account("omar");
            call("PUT", "/api/me/email", t, Map.of("email", "omar@example.com"));
            call("POST", "/api/accounts/forgot", null, Map.of("email", "omar@example.com"));
            long left = app.store.count("SELECT reset_expires FROM account WHERE handle='omar'") - Store.now();
            assertTrue(left > 1700 && left <= 1800, "30 minutes, not " + left);
            String code = mails.get(0).replaceAll("(?s).*code is (\\d{6}).*", "$1");
            for (int i = 0; i < 5; i++)
                assertEquals(403, call("POST", "/api/accounts/reset", null, Map.of("email", "omar@example.com", "code", "x", "password", "a new password")).status());
            assertEquals(403, call("POST", "/api/accounts/reset", null, Map.of("email", "omar@example.com", "code", code, "password", "a new password")).status(), "five tries");
            call("POST", "/api/accounts/forgot", null, Map.of("email", "omar@example.com"));
            code = mails.get(1).replaceAll("(?s).*code is (\\d{6}).*", "$1");
            R ok = call("POST", "/api/accounts/reset", null, Map.of("email", "omar@example.com", "code", code, "password", "a new password"));
            assertEquals(200, ok.status());
            assertEquals(401, call("GET", "/api/me", t, null).status());
            assertEquals(200, call("GET", "/api/me", ok.j().get("token").asText(), null).status());
        } finally {
            Mailer.sink = null;
        }
    }

    /** A stranger who types wrong passwords all day keeps nobody out but themselves. */
    @Test
    void wrongPasswordsLockOutWhoTypesThem() throws Exception {
        String t = account("omar");
        for (int i = 0; i < 12; i++) app.limits.allow("wrong:" + app.store.byHandle("omar").id + ":10.9.9.9", 10, App.HOUR);
        from = "10.9.9.9";
        assertEquals(429, signIn("omar", "pass-omar", "").status());
        from = null;
        assertEquals(200, signIn("omar", "pass-omar", "").status());
        for (int i = 0; i < 9; i++) assertEquals(403, signIn("omar", "wrong pass " + i, "").status());
        from = "10.9.9.8";
        for (int i = 0; i < 10; i++) assertEquals(403, signIn("omar", "wrong pass " + i, "").status());
        assertEquals(429, signIn("omar", "pass-omar", "").status());
        from = null;
        assertEquals(200, signIn("omar", "pass-omar", "").status());
        // from everywhere together there is an end too, but the owner can still change it
        for (int i = 0; i < 200; i++) app.limits.allow("wrong:" + app.store.byHandle("omar").id, 200, App.HOUR);
        assertEquals(429, signIn("omar", "pass-omar", "").status());
        assertEquals(204, call("PUT", "/api/me/password", t, Map.of("old", "pass-omar", "new", "another one")).status());
    }

    /** Asked for again, by anyone, the code in the mail still works. */
    @Test
    void aResetCodeStillGoodIsSentAgain() throws Exception {
        List<String> mails = new ArrayList<>();
        Mailer.sink = (to, text) -> mails.add(text);
        try {
            call("PUT", "/api/me/email", account("omar"), Map.of("email", "omar@example.com"));
            from = "10.9.9.9";
            for (int i = 0; i < 4; i++) assertEquals(i < 3 ? 200 : 429, call("POST", "/api/accounts/forgot", null, Map.of("email", "omar@example.com")).status());
            from = null;
            assertEquals(200, call("POST", "/api/accounts/forgot", null, Map.of("email", "omar@example.com")).status());
            assertEquals(4, mails.size());
            assertEquals(1, new java.util.HashSet<>(mails).size());
            String code = mails.get(0).replaceAll("(?s).*code is (\\d{6}).*", "$1");
            assertEquals(200, call("POST", "/api/accounts/reset", null, Map.of("email", "omar@example.com", "code", code, "password", "a new password")).status());
            call("POST", "/api/accounts/forgot", null, Map.of("email", "omar@example.com"));
            assertNotEquals(mails.get(0), mails.get(4), "used up: a new one");
        } finally {
            Mailer.sink = null;
        }
    }

    @Test
    void anEmailAlreadyUsedIsSaid() throws Exception {
        assertEquals("a@example.com", call("POST", "/api/accounts", null, Map.of("name", "One", "password", "12345678", "email", "a@example.com")).j().get("email").asText());
        JsonNode two = call("POST", "/api/accounts", null, Map.of("name", "Two", "password", "12345678", "email", "a@example.com")).j();
        assertTrue(two.get("email").isNull());
        assertTrue(two.get("emailNote").asText().contains("another account"));
    }

    /** L4. */
    @Test
    void aHandleGivenUpIsKeptForItsLastOwner() throws Exception {
        String o = account("omar"), s = account("sara");
        assertEquals(200, call("PUT", "/api/me/profile", o, Map.of("handle", "omar_new")).status());
        assertEquals(409, call("PUT", "/api/me/profile", s, Map.of("handle", "omar")).status());
        assertEquals(409, call("POST", "/api/accounts", null, Map.of("name", "X y", "handle", "omar")).status());
        assertFalse(call("GET", "/api/handles/omar", s, null).j().get("free").asBoolean());
        assertTrue(call("GET", "/api/handles/omar", o, null).j().get("free").asBoolean());
        app.store.update("UPDATE handle_kept SET until=1");
        assertEquals(200, call("PUT", "/api/me/profile", s, Map.of("handle", "omar")).status());
    }

    @Test
    void statusAndVersion() throws Exception {
        assertEquals("0.12", call("GET", "/api/version", null, null).j().get("version").asText());
        JsonNode s = call("GET", "/api/status", null, null).j();
        assertEquals("0.12", s.get("version").asText());
        assertFalse(s.get("claude").asBoolean());
        assertFalse(s.get("mail").asBoolean());
        assertTrue(s.get("features").toString().contains("\"results\""));
        assertEquals("ok", call("GET", "/healthz", null, null).text());
    }
}
