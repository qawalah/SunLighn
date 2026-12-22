package dev.qawalah.sunwhere.server;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The last errors of this run (0.11), for the admin page; each goes to the log as well. Never a person's words. */
final class Errors {
    private Errors() {}

    private static final int KEPT = 20;
    private static final ArrayDeque<Map<String, Object>> LAST = new ArrayDeque<>();

    static void add(String what) {
        System.err.println(what);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("at", Store.now());
        m.put("what", what.length() > 300 ? what.substring(0, 300) : what);
        synchronized (LAST) {
            LAST.addFirst(m);
            if (LAST.size() > KEPT) LAST.removeLast();
        }
    }

    static List<Map<String, Object>> last() {
        synchronized (LAST) { return new ArrayList<>(LAST); }
    }
}
