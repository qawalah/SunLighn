package dev.qawalah.sunwhere.server;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** 0.11: bodies, pictures, the disk, limits, backups. */
class SafetyTest extends Rig {
    /** H2: the app sends the list itself. */
    @Test
    void camerasComeAsAList() throws Exception {
        String a = account("aya");
        List<Map<String, Object>> cams = List.of(Map.of("name", "GH4", "crop", 2));
        assertEquals(200, call("PUT", "/api/me/cameras", a, cams).status());
        assertEquals("GH4", call("GET", "/api/me/cameras", a, null).j().get(0).get("name").asText());
        assertEquals(200, call("PUT", "/api/me/cameras", a, Map.of("cameras", cams)).status());
        assertEquals(400, call("PUT", "/api/me/cameras", a, Map.of("other", 1)).status());
    }

    /** H6: a body with no length said is measured as it comes. */
    @Test
    void aBodyIsMeasuredAsItComes() throws Exception {
        String a = account("aya");
        HttpRequest.BodyPublisher endless = HttpRequest.BodyPublishers.ofInputStream(() -> new InputStream() {
            long left = 3_000_000;
            @Override public int read() { return left-- > 0 ? ' ' : -1; }
            @Override public int read(byte[] b, int o, int n) {
                if (left <= 0) return -1;
                int k = (int) Math.min(n, left);
                java.util.Arrays.fill(b, o, o + k, (byte) ' ');
                left -= k;
                return k;
            }
        });
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(base + "/api/me/cameras")).header("Authorization", "Bearer " + a)
                .PUT(endless).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(413, r.statusCode(), r.body());
        assertEquals(413, call("PUT", "/api/me/profile", a, Map.of("bio", "x".repeat(300_000))).status());
    }

    @Test
    void picturesAreOpenedAndCleaned() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        String to = "/api/guides/guide-0001/photos/1";
        assertEquals(400, call("PUT", to, a, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, '<', 'h', 't', 'm', 'l', '>'}).status());
        assertEquals(400, call("PUT", to, a, java.util.Arrays.copyOf(Pictures.JPEG, Pictures.JPEG.length / 2)).status(), "half a picture");
        assertEquals(400, call("PUT", to, a, Pictures.make("jpg", 4100, 10)).status(), "too wide");
        // with a place in it and a page hung on its end
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(Pictures.JPEG, 0, 2);
        byte[] exif = "Exif\0\0 GPS 51.5011 -0.1201".getBytes(StandardCharsets.UTF_8);
        b.write(new byte[]{(byte) 0xFF, (byte) 0xE1, 0, (byte) (exif.length + 2)});
        b.write(exif);
        b.write(Pictures.JPEG, 2, Pictures.JPEG.length - 2);
        b.write("<script>".getBytes(StandardCharsets.UTF_8));
        assertEquals(204, call("PUT", to, a, b.toByteArray()).status());
        assertArrayEquals(Pictures.JPEG, call("GET", "/g/guide-0001/photo/1.jpg", null, null).bytes(), "the picture itself, nothing else");
        assertEquals(400, call("PUT", "/api/guides/guide-0001/card", a, Pictures.JPEG).status());
    }

    /** M10. */
    @Test
    void picturesAreAskedAboutAgain() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        call("PUT", "/api/guides/guide-0001/photos/1", a, Pictures.JPEG);
        R r = call("GET", "/g/guide-0001/photo/1.jpg", null, null);
        assertEquals("nosniff", r.head("x-content-type-options"));
        assertEquals(String.valueOf(Pictures.JPEG.length), r.head("content-length"));
        R same = call("GET", "/g/guide-0001/photo/1.jpg", null, null, "If-None-Match", r.head("etag"));
        assertEquals(304, same.status());
        assertEquals(0, same.bytes().length);
        assertTrue(call("GET", "/g/guide-0001/photo/1.jpg?v=9", null, null).head("cache-control").contains("immutable"));
        publish(a, "guide-0001", "friends", "London");
        assertTrue(call("GET", "/g/guide-0001/photo/1.jpg?v=9", a, null).head("cache-control").startsWith("private"));
    }

    /** M2. */
    @Test
    void aPictureNeverBringsAGuideBack() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        publish(a, "guide-0001", "public", "Paris");
        assertTrue(app.store.setPhoto("guide-0001", 1, true));
        assertEquals("Paris", app.store.guide("guide-0001").city);
        app.store.deleteGuide("guide-0001");
        assertFalse(app.store.setPhoto("guide-0001", 1, true));
        assertNull(app.store.guide("guide-0001"));
    }

    @Test
    void roomForPicturesHasAnEnd() throws Exception {
        String a = account("aya"), b = account("bader");
        publish(a, "guide-0001", "public", "London");
        publish(b, "guide-0002", "public", "London");
        cfg.bytesPerAccount = Pictures.JPEG.length + 10;
        assertEquals(204, call("PUT", "/api/guides/guide-0001/photos/1", a, Pictures.JPEG).status());
        assertEquals(507, call("PUT", "/api/guides/guide-0001/photos/2", a, Pictures.JPEG).status());
        assertEquals(204, call("PUT", "/api/guides/guide-0002/photos/1", b, Pictures.JPEG).status());
        cfg.minFreeBytes = Long.MAX_VALUE;
        assertEquals("The server is full. Try again later.", call("PUT", "/api/guides/guide-0002/photos/2", b, Pictures.JPEG).j().get("error").asText());
    }

    @Test
    void aHomeIsOneAddress() {
        assertEquals(RateLimit.net("2001:db8:1:2::1"), RateLimit.net("2001:db8:1:2:ffff:1:2:3"));
        assertNotEquals(RateLimit.net("2001:db8:1:2::1"), RateLimit.net("2001:db8:1:3::1"));
        assertEquals("10.0.0.1", RateLimit.net("10.0.0.1"));
        assertEquals("10.0.0.1", RateLimit.net("::ffff:10.0.0.1"));
        assertEquals("not:an address", RateLimit.net("not:an address"));
    }

    @Test
    void aCopyIsMadeWhenTheLastIsOld() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        call("PUT", "/api/guides/guide-0001/photos/1", a, Pictures.JPEG);
        app.backup.ifOld();
        assertNotNull(app.backup.newest());
        try (Stream<java.nio.file.Path> s = Files.list(dir.resolve("backup"))) {
            assertEquals(2, s.count(), "the database and the pictures");
        }
        long at = Files.getLastModifiedTime(app.backup.newest()).toMillis();
        app.backup.ifOld();
        assertEquals(at, Files.getLastModifiedTime(app.backup.newest()).toMillis(), "a new one is not made again");
        for (int i = 10; i < 20; i++) Files.writeString(dir.resolve("backup/sunwhere-2020-01-" + i + ".db"), "old");
        app.backup.run();
        try (Stream<java.nio.file.Path> s = Files.list(dir.resolve("backup"))) {
            assertEquals(7, s.filter(p -> p.toString().endsWith(".db")).count());
        }
        // the copy opens as a database of its own
        java.nio.file.Path back = Files.createDirectories(dir.resolve("back"));
        Files.copy(app.backup.newest(), back.resolve("sunwhere.db"));
        assertEquals("T London", new Store(back).guide("guide-0001").title);
    }

    /** On a full disk the server cannot start again: nothing fills the last of it. */
    @Test
    void aNearlyFullDiskTakesNothingMore() throws Exception {
        String a = account("aya");
        Map<String, Object> one = Map.of("lines", List.of(Map.of("id", "s1", "name", "Big Ben")), "trips", List.of());
        assertEquals(200, call("PUT", "/api/me/saved", a, one).status());
        cfg.minFreeBytes = Long.MAX_VALUE;
        assertEquals(507, call("PUT", "/api/me/saved", a, Map.of("lines", List.of(Map.of("id", "s1", "name", "Big Ben at sunset")), "trips", List.of())).status());
        assertEquals("Big Ben", call("GET", "/api/me/saved", a, null).j().at("/lines/0/name").asText());
        assertEquals(200, call("PUT", "/api/me/saved", a, Map.of("lines", List.of(), "trips", List.of())).status(), "taking a shot out still works");
        assertFalse(app.backup.run());
        try (Stream<java.nio.file.Path> s = Files.list(dir.resolve("backup"))) { assertEquals(0, s.count()); }
        cfg.minFreeBytes = 0;
        assertTrue(app.backup.run());
    }

    @Test
    void theCopyFromBeforeTheChangeGoesAfterAMonth() throws Exception {
        java.nio.file.Path old = Files.createDirectories(dir.resolve("backup")).resolve("before-shape-11.db");
        Files.writeString(old, "old");
        app.backup.run();
        assertTrue(Files.exists(old));
        Files.setLastModifiedTime(old, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 31 * App.DAY));
        app.backup.run();
        assertFalse(Files.exists(old));
    }

    @Test
    void aCopyIsPutBackAtTheNextStart() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        app.store.backupTo(dir.resolve("restore.tmp"));
        publish(a, "guide-0001", "public", "Paris");
        Files.move(dir.resolve("restore.tmp"), dir.resolve("restore.db"));
        again();
        assertEquals("London", app.store.guide("guide-0001").city);
        assertFalse(Files.exists(dir.resolve("restore.db")));
        java.nio.file.Path aside = Files.createDirectories(dir.resolve("aside"));
        Files.copy(dir.resolve("before-restore.db"), aside.resolve("sunwhere.db"));
        assertEquals("Paris", new Store(aside).guide("guide-0001").city);
        again();
        assertEquals("London", app.store.guide("guide-0001").city);
    }

    @Test
    void aPhotoGoesWithItsSmallCopy() throws Exception {
        String a = account("aya");
        publish(a, "guide-0001", "public", "London");
        assertEquals(204, call("PUT", "/api/guides/guide-0001/photos/1", a, Pictures.JPEG).status());
        assertEquals(200, call("GET", "/g/guide-0001/photo/1-800.jpg", null, null).status());
        try (Stream<java.nio.file.Path> s = Files.list(dir.resolve("media/guide-0001"))) { assertEquals(2, s.count()); }
        assertEquals(204, call("DELETE", "/api/guides/guide-0001/photos/1", a, null).status());
        try (Stream<java.nio.file.Path> s = Files.list(dir.resolve("media/guide-0001"))) { assertEquals(0, s.count()); }
    }
}
