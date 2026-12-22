package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The tables of server 0.11, made once (all or nothing), and what a 0.10 database holds carried over to them. */
final class Shape11 {
    private Shape11() {}

    static void make(Store store, boolean old) throws SQLException {
        try (Connection c = store.open()) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                column(c, "guide", "spot", "INTEGER NOT NULL DEFAULT 0");
                column(c, "guide", "photos", "INTEGER NOT NULL DEFAULT 0");
                column(c, "guide", "lat", "REAL");
                column(c, "guide", "lon", "REAL");
                column(c, "guide", "hidden_by", "TEXT NOT NULL DEFAULT ''");
                column(c, "guide", "hidden_reason", "TEXT NOT NULL DEFAULT ''");
                column(c, "comment", "parent", "TEXT");
                column(c, "comment", "hidden", "INTEGER NOT NULL DEFAULT 0");
                for (String sql : TABLES) s.execute(sql);
                if (old) carry(store, c, s);
                s.execute("PRAGMA user_version=" + Store.SHAPE);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }

    private static final String ACCOUNT = "TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE", GUIDE = "TEXT NOT NULL REFERENCES guide(id) ON DELETE CASCADE";

    private static final String[] TABLES = {
            // a token for each phone
            "CREATE TABLE IF NOT EXISTS session(token_hash TEXT PRIMARY KEY, id TEXT NOT NULL UNIQUE, account " + ACCOUNT + ","
                    + " device TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL, last_seen INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS session_account ON session(account)",
            // what Claude cost, a row a day for everyone ('all') and one for each account or address (as a hash)
            "CREATE TABLE IF NOT EXISTS claude_usage(day TEXT NOT NULL, who TEXT NOT NULL, calls INTEGER NOT NULL, tokens_in INTEGER NOT NULL DEFAULT 0,"
                    + " tokens_out INTEGER NOT NULL DEFAULT 0, usd_micros INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(day, who))",
            // people's own photos from a guide's spot, and guides kept
            "CREATE TABLE IF NOT EXISTS result(id TEXT PRIMARY KEY, guide " + GUIDE + ", shot INTEGER NOT NULL, account " + ACCOUNT + ","
                    + " words TEXT NOT NULL DEFAULT '', taken INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL,"
                    + " photo INTEGER NOT NULL DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0)",
            "CREATE INDEX IF NOT EXISTS result_guide ON result(guide)", "CREATE INDEX IF NOT EXISTS result_account ON result(account)",
            "CREATE TABLE IF NOT EXISTS save_(account " + ACCOUNT + ", guide " + GUIDE + ", trip INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL,"
                    + " PRIMARY KEY(account, guide))",
            "CREATE INDEX IF NOT EXISTS save_guide ON save_(guide)",
            // reports of anything (kind: guide, comment, result, person), and those the admin found wrong
            "CREATE TABLE IF NOT EXISTS flag(kind TEXT NOT NULL, target TEXT NOT NULL, account " + ACCOUNT + ", reason TEXT NOT NULL,"
                    + " created INTEGER NOT NULL, net TEXT NOT NULL DEFAULT '', done INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(kind, target, account))",
            "CREATE INDEX IF NOT EXISTS flag_account ON flag(account)",
            "CREATE TABLE IF NOT EXISTS cleared(kind TEXT NOT NULL, target TEXT NOT NULL, PRIMARY KEY(kind, target))",
            "CREATE TRIGGER IF NOT EXISTS gone_guide AFTER DELETE ON guide BEGIN DELETE FROM flag WHERE kind='guide' AND target=OLD.id;"
                    + " DELETE FROM cleared WHERE kind='guide' AND target=OLD.id; END",
            "CREATE TRIGGER IF NOT EXISTS gone_comment AFTER DELETE ON comment BEGIN DELETE FROM flag WHERE kind='comment' AND target=OLD.id;"
                    + " DELETE FROM cleared WHERE kind='comment' AND target=OLD.id; END",
            "CREATE TRIGGER IF NOT EXISTS gone_result AFTER DELETE ON result BEGIN DELETE FROM flag WHERE kind='result' AND target=OLD.id;"
                    + " DELETE FROM cleared WHERE kind='result' AND target=OLD.id; END",
            "CREATE TRIGGER IF NOT EXISTS gone_account AFTER DELETE ON account BEGIN DELETE FROM flag WHERE kind='person' AND target=OLD.id;"
                    + " DELETE FROM cleared WHERE kind='person' AND target=OLD.id; END",
            // a guide taken down stays known when it is deleted, so it cannot be put up again
            "CREATE TABLE IF NOT EXISTS moderation(guide_id TEXT PRIMARY KEY, owner TEXT NOT NULL, reason TEXT NOT NULL, by TEXT NOT NULL,"
                    + " at INTEGER NOT NULL, card TEXT NOT NULL DEFAULT '')",
            "CREATE INDEX IF NOT EXISTS moderation_card ON moderation(card)",
            "CREATE TABLE IF NOT EXISTS admin_log(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, action TEXT NOT NULL, target TEXT NOT NULL, note TEXT NOT NULL DEFAULT '')",
            "CREATE TABLE IF NOT EXISTS daily(day TEXT PRIMARY KEY, requests INTEGER NOT NULL DEFAULT 0)",
            // questions that read a whole table
            "CREATE INDEX IF NOT EXISTS guide_owner ON guide(owner)", "CREATE INDEX IF NOT EXISTS guide_new ON guide(level, updated DESC)",
            "CREATE INDEX IF NOT EXISTS friend_b ON friend(b)", "CREATE INDEX IF NOT EXISTS block_blocked ON block(blocked)",
            "CREATE INDEX IF NOT EXISTS rating_account ON rating(account_id)", "CREATE INDEX IF NOT EXISTS comment_account ON comment(account)",
            "CREATE INDEX IF NOT EXISTS activity_actor ON activity(actor)", "CREATE INDEX IF NOT EXISTS activity_guide ON activity(guide)",
    };

    private static void column(Connection c, String table, String name, String type) throws SQLException {
        Set<String> have = new HashSet<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (r.next()) have.add(r.getString("name"));
        }
        if (!have.contains(name)) try (Statement s = c.createStatement()) { s.execute("ALTER TABLE " + table + " ADD COLUMN " + name + " " + type); }
    }

    /** What 0.10 kept elsewhere: the one token of each account, the guides' reports, their photos and places. */
    private static void carry(Store store, Connection c, Statement s) throws SQLException {
        s.execute("INSERT OR IGNORE INTO session(token_hash,id,account,device,created,last_seen)"
                + " SELECT token_hash, lower(hex(randomblob(9))), id, '', created, " + Store.now() + " FROM account WHERE token_hash<>''");
        boolean reports;
        try (ResultSet r = s.executeQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='report'")) { reports = r.next(); }
        if (reports) {
            s.execute("INSERT OR IGNORE INTO flag(kind,target,account,reason,created) SELECT 'guide',guide_id,account_id,reason,created FROM report");
            s.execute("DROP TABLE report");
        }
        s.execute("UPDATE account SET reset_hash=NULL, reset_expires=0");        // codes that would have worked for 20 days
        s.execute("UPDATE guide SET hidden_by=CASE WHEN (SELECT COUNT(*) FROM flag WHERE kind='guide' AND target=guide.id)>=3 THEN 'reports' ELSE 'admin' END"
                + " WHERE hidden=1");
        List<String[]> guides = new ArrayList<>();
        try (ResultSet r = s.executeQuery("SELECT id,shots FROM guide")) {
            while (r.next()) guides.add(new String[]{r.getString(1), r.getString(2)});
        }
        ObjectMapper json = new ObjectMapper();
        try (PreparedStatement p = c.prepareStatement("UPDATE guide SET photos=?, lat=?, lon=? WHERE id=?")) {
            for (String[] g : guides) {
                int mask = 0;
                for (int n = 1; n <= App.PHOTO_MAX; n++) if (Files.isRegularFile(store.media.resolve(g[0]).resolve("photo-" + n + ".jpg"))) mask |= 1 << (n - 1);
                double[] at = null;
                try {
                    at = Where.subject(json.readTree(g[1]).path(0).path("code").asText(""));
                } catch (IOException e) {
                    // a guide without a readable shot has no place
                }
                p.setInt(1, mask);
                p.setObject(2, at == null ? null : at[0]);
                p.setObject(3, at == null ? null : at[1]);
                p.setString(4, g[0]);
                p.executeUpdate();
            }
        }
    }
}
