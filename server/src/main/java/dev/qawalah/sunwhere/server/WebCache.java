package dev.qawalah.sunwhere.server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * What the pages work out beside a request (0.11): one low-priority thread and one small table, so a stopped machine does
 * not work it all out again. A page takes what is there and never waits. Keys are hashes or rounded places, never a
 * person's words.
 */
final class WebCache {
    private final Store store;
    private final Map<String, String> mem = new ConcurrentHashMap<>();
    private final Set<String> under = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor work = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(2000), r -> {
        Thread t = new Thread(r, "pages");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    }, new ThreadPoolExecutor.DiscardPolicy());

    interface Job { String run() throws Exception; }

    WebCache(Store store) throws SQLException {
        this.store = store;
        try (Connection c = store.open(); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS web_cache(key TEXT PRIMARY KEY, value TEXT NOT NULL, made INTEGER NOT NULL)");
        }
    }

    void stop() { work.shutdownNow(); }

    /** The kept answer, or null; when there is none, {@code job} is put in the queue (once) and kept for next time. */
    String get(String key, boolean keep, Job job) {
        String v = mem.get(key);
        if (v == null && keep) v = read(key);
        if (v != null) return v;
        if (job != null) start(key, keep, job);
        return null;
    }

    private void start(String key, boolean keep, Job job) {
        if (!under.add(key)) return;
        int before = work.getQueue().size();
        if (work.isShutdown() || before >= 2000) {
            under.remove(key);
            return;
        }
        work.execute(() -> {
            try {
                String v = job.run();
                if (v != null) put(key, v, keep);
            } catch (Exception e) {
                System.err.println("pages: " + e.getClass().getSimpleName() + " working something out");
            } finally {
                under.remove(key);
            }
        });
    }

    void put(String key, String value, boolean keep) {
        if (mem.size() > 5000) mem.clear();
        mem.put(key, value);
        if (!keep) return;
        try (Connection c = store.open(); PreparedStatement s = c.prepareStatement("INSERT OR REPLACE INTO web_cache(key,value,made) VALUES(?,?,?)")) {
            s.setString(1, key);
            s.setString(2, value);
            s.setLong(3, Store.now());
            s.executeUpdate();
        } catch (SQLException e) {
            if (!work.isShutdown()) System.err.println("pages: could not keep an answer");
        }
    }

    private String read(String key) {
        try (Connection c = store.open(); PreparedStatement s = c.prepareStatement("SELECT value FROM web_cache WHERE key=?")) {
            s.setString(1, key);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) return null;
                mem.put(key, r.getString(1));
                return r.getString(1);
            }
        } catch (SQLException e) {
            return null;
        }
    }

    /** Drops what is over {@code days} old whose key starts so; it is worked out again when next asked for. */
    void forget(String prefix, int days) {
        try (Connection c = store.open(); PreparedStatement s = c.prepareStatement("DELETE FROM web_cache WHERE key LIKE ? AND made<?")) {
            s.setString(1, prefix + "%");
            s.setLong(2, Store.now() - days * 86400L);
            if (s.executeUpdate() > 0) mem.keySet().removeIf(k -> k.startsWith(prefix));
        } catch (SQLException e) {
            System.err.println("pages: could not clear old answers");
        }
    }

    /** Waits until nothing is left to work out (the tests). */
    void settle() throws InterruptedException {
        for (int i = 0; i < 600 && !under.isEmpty(); i++) Thread.sleep(50);
    }
}
