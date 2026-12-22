package dev.qawalah.sunwhere.server;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;

/** Counts events per key in a sliding window, in memory (one machine; a restart forgives everyone; what costs money is counted in the database). */
final class RateLimit {
    private final ConcurrentHashMap<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

    private static final int KEYS = 100_000;

    /** Whether the key has had {@code max} in the window; nothing is recorded (0.11, for counting only what went wrong). */
    boolean full(String key, int max, long windowMs) {
        ArrayDeque<Long> q = hits.get(key);
        if (q == null) return false;
        long now = System.currentTimeMillis();
        synchronized (q) {
            return q.stream().filter(t -> now - t <= windowMs).count() >= max;
        }
    }

    /**
     * 0.11: the network an address belongs to: an IPv4 address itself, the first half of an IPv6 one (a home or a phone has a whole
     * /64 to pick from, so counting addresses counted nothing).
     */
    static String net(String ip) {
        if (ip == null || !ip.contains(":") || !ip.matches("[0-9A-Fa-f:.]{2,45}")) return String.valueOf(ip);
        try {
            byte[] b = java.net.InetAddress.getByName(ip).getAddress();              // a written address: nothing is looked up
            if (b.length == 4) return java.net.InetAddress.getByAddress(b).getHostAddress();
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 8; i++) s.append(String.format("%02x", b[i]));
            return s + "/64";
        } catch (java.net.UnknownHostException e) {
            return ip;
        }
    }

    /** Records one event; false (and not recorded) when the key already had {@code max} in the last {@code windowMs}. */
    boolean allow(String key, int max, long windowMs) {
        long now = System.currentTimeMillis();
        if (hits.size() > KEYS) sweep();                    // 0.11: a flood of addresses does not fill the memory
        if (hits.size() > KEYS) hits.clear();
        ArrayDeque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > windowMs) q.pollFirst();
            if (q.size() >= max) return false;
            q.addLast(now);
            return true;
        }
    }

    /** Drops keys with nothing recent, so the map does not grow for ever. */
    void sweep() {
        long now = System.currentTimeMillis();
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return e.getValue().isEmpty() || now - e.getValue().peekLast() > 86_400_000L;
            }
        });
    }
}
