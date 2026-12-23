package dev.qawalah.sunwhere.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** The SQLite file and every question asked of it. One connection per call: SQLite opens in microseconds. */
final class Store {
    final Path file, media;
    private final String url;
    /** The database's shape (PRAGMA user_version), kept since 0.11. 0 is anything up to 0.10. */
    static final int SHAPE = 11;

    static final class Account {
        String id, name, handle, bio;
        long created, handleChanged;
        boolean banned;
        long avatar;          // 0.6: when the avatar was set (0: none); the app asks for it again when this changes
    }

    static final class Guide {
        String id, owner, ownerName, title, city, citySlug, country, summary, shotsJson;
        int month, year;
        String level = "link";
        boolean listed, hidden;
        long created, updated;
        double avg;
        int votes;
        long ownerCreated;
        String ownerHandle;
        long ownerAvatar;
        boolean spot;         // 0.11: the publisher was told the page shows where they stand
        int photoMask;        // 0.11: which of photos 1 to 20 there are, bit 0 for the first
        Double lat, lon;      // 0.11: the first shot's subject, rounded to 0.01 degree
        String hiddenBy = "", hiddenReason = "";
        // 0.11: filled for a list at once by fill()
        int[] likeCounts = new int[21];
        boolean[] likedBy = new boolean[21];
        int comments, results, saves;
        List<String> resultBy = new ArrayList<>();
        boolean saved;

        int photos() { return Integer.bitCount(photoMask); }

        boolean hasPhoto(int n) { return n >= 1 && n <= 20 && (photoMask >> (n - 1) & 1) != 0; }
    }

    /** README, Backups: {@code restore.db} put beside the database takes its place at the next start, when nothing has the old one open. */
    private void putBack(Path dir) throws IOException {
        Path back = dir.resolve("restore.db");
        if (!Files.isRegularFile(back)) return;
        if (Files.exists(file)) for (String end : new String[]{"-wal", "-shm"}) Files.deleteIfExists(dir.resolve("before-restore.db" + end));
        for (String end : new String[]{"", "-wal", "-shm"}) {       // cut short half way, the next start goes on where it was
            Path old = dir.resolve("sunwhere.db" + end);
            if (Files.exists(old)) Files.move(old, dir.resolve("before-restore.db" + end), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(back, file);
        Errors.add("The database was put back from restore.db; the one before is before-restore.db.");
    }

    Store(Path dir) throws SQLException, IOException {
        Files.createDirectories(dir);
        file = dir.resolve("sunwhere.db");
        media = dir.resolve("media");
        putBack(dir);
        url = "jdbc:sqlite:" + file.toAbsolutePath();
        int shape = count("PRAGMA user_version");
        boolean old = shape < SHAPE && count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='account'") > 0;
        if (shape > SHAPE) Errors.add("The database was made by a newer server (shape " + shape + ").");
        if (old) {                                          // 0.11: a copy before the tables change, to go back to
            try {
                backupTo(dir.resolve("backup").resolve("before-shape-" + SHAPE + ".db"), 20_000_000);
            } catch (IllegalStateException e) {
                Errors.add("No copy of the database could be made before its tables change: " + e.getMessage());
            }
        }
        try (Connection c = open(); Statement s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("CREATE TABLE IF NOT EXISTS account(id TEXT PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE,"
                    + " token_hash TEXT NOT NULL, recovery_hash TEXT NOT NULL, created INTEGER NOT NULL)");
            s.execute("CREATE INDEX IF NOT EXISTS account_token ON account(token_hash)");
            s.execute("CREATE TABLE IF NOT EXISTS handle_kept(handle TEXT PRIMARY KEY, account TEXT NOT NULL, until INTEGER NOT NULL)");   // 0.11
            migrateAccounts(c);
            s.execute("CREATE TABLE IF NOT EXISTS guide(id TEXT PRIMARY KEY, owner TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " title TEXT NOT NULL, city TEXT NOT NULL, city_slug TEXT NOT NULL, country TEXT NOT NULL DEFAULT '',"
                    + " month INTEGER NOT NULL, year INTEGER NOT NULL, summary TEXT NOT NULL DEFAULT '', shots TEXT NOT NULL,"
                    + " listed INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL, updated INTEGER NOT NULL)");
            migrateGuides(c);
            s.execute("CREATE INDEX IF NOT EXISTS guide_city ON guide(city_slug, year DESC, month DESC)");
            s.execute("CREATE TABLE IF NOT EXISTS follow(follower TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " followee TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, created INTEGER NOT NULL, PRIMARY KEY(follower, followee))");
            s.execute("CREATE INDEX IF NOT EXISTS follow_followee ON follow(followee)");
            s.execute("CREATE TABLE IF NOT EXISTS friend(a TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " b TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, state TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(a, b))");
            s.execute("CREATE TABLE IF NOT EXISTS block(blocker TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " blocked TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, created INTEGER NOT NULL, PRIMARY KEY(blocker, blocked))");
            s.execute("CREATE TABLE IF NOT EXISTS like_(account TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " guide TEXT NOT NULL REFERENCES guide(id) ON DELETE CASCADE, photo INTEGER NOT NULL, created INTEGER NOT NULL,"
                    + " PRIMARY KEY(account, guide, photo))");
            s.execute("CREATE INDEX IF NOT EXISTS like_guide ON like_(guide)");
            s.execute("CREATE TABLE IF NOT EXISTS rating(guide_id TEXT NOT NULL REFERENCES guide(id) ON DELETE CASCADE,"
                    + " account_id TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, stars INTEGER NOT NULL,"
                    + " PRIMARY KEY(guide_id, account_id))");
            // 0.8: comments on a guide, and what happened to you (likes, follows, friends, comments)
            s.execute("CREATE TABLE IF NOT EXISTS comment(id TEXT PRIMARY KEY, guide TEXT NOT NULL REFERENCES guide(id) ON DELETE CASCADE,"
                    + " account TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, text TEXT NOT NULL, created INTEGER NOT NULL)");
            s.execute("CREATE INDEX IF NOT EXISTS comment_guide ON comment(guide, created)");
            s.execute("CREATE TABLE IF NOT EXISTS activity(id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " recipient TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE, actor TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,"
                    + " kind TEXT NOT NULL, guide TEXT REFERENCES guide(id) ON DELETE CASCADE, created INTEGER NOT NULL, seen INTEGER NOT NULL DEFAULT 0)");
            s.execute("CREATE INDEX IF NOT EXISTS activity_recipient ON activity(recipient, id DESC)");
        }
        if (shape < SHAPE) Shape11.make(this, old);
    }

    Connection open() throws SQLException {
        Properties p = new Properties();
        p.setProperty("busy_timeout", "5000");
        p.setProperty("foreign_keys", "true");
        return DriverManager.getConnection(url, p);
    }

    static RuntimeException wrap(SQLException e) { return new IllegalStateException(e); }

    // ---- accounts

    /** Makes an account, its password already hashed; null when the name is taken. */
    Account createAccount(String name, String password, String handle) {
        Account a = new Account();
        a.id = Text.id();
        a.name = name;
        a.created = now();
        a.bio = "";
        try (Connection c = open()) {
            a.handle = handle != null ? handle : freeHandle(c, Text.handleFrom(name));
            try (PreparedStatement s = c.prepareStatement(
                    "INSERT INTO account(id,name,token_hash,recovery_hash,created,handle,bio,handle_changed,banned) VALUES(?,?,'',?,?,?,'',0,0)")) {
                s.setString(1, a.id);
                s.setString(2, name);
                s.setString(3, password);
                s.setLong(4, a.created);
                s.setString(5, a.handle);
                s.executeUpdate();
            }
            return a;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return null;
            throw wrap(e);
        }
    }

    /** The account a token was given to (0.11: one of its sessions). Notes, at most once an hour, that the phone was here. */
    Account byToken(String token) {
        String hash = Text.hash(token);
        Account a = account("SELECT " + ACCOUNT_COLS + " FROM account WHERE id=(SELECT account FROM session WHERE token_hash=?)", hash);
        if (a != null) {
            long now = now();
            if (count("SELECT COUNT(*) FROM session WHERE token_hash=? AND last_seen<?", hash, now - 3600) > 0)
                update("UPDATE session SET last_seen=? WHERE token_hash=?", now, hash);
        }
        return a;
    }

    Account byId(String id) { return account("SELECT " + ACCOUNT_COLS + " FROM account WHERE id=?", id); }

    // ---- sessions (0.11): a token for each phone, so signing in on a second one leaves the first signed in

    /** The most phones an account can be signed in on; the one unused longest goes first. */
    static final int SESSIONS = 20;

    void newSession(String account, String token, String device) {
        update("INSERT INTO session(token_hash,id,account,device,created,last_seen) VALUES(?,?,?,?,?,?)",
                Text.hash(token), Text.id(), account, device, now(), now());
        update("DELETE FROM session WHERE account=? AND token_hash NOT IN (SELECT token_hash FROM session WHERE account=?"
                + " ORDER BY last_seen DESC, rowid DESC LIMIT " + SESSIONS + ")", account, account);
    }

    List<java.util.Map<String, Object>> sessions(String account, String token) {
        return rows("SELECT id, device, created, last_seen AS lastSeen, token_hash=? AS current FROM session WHERE account=?"
                + " ORDER BY last_seen DESC, rowid DESC", Text.hash(token), account);
    }

    boolean endSession(String account, String id) { return update("DELETE FROM session WHERE account=? AND id=?", account, id) > 0; }

    void signOut(String token) { update("DELETE FROM session WHERE token_hash=?", Text.hash(token)); }

    /** Signs every phone out but the one with this token (null: all of them). */
    void endOthers(String account, String token) {
        update("DELETE FROM session WHERE account=? AND token_hash<>?", account, token == null ? "" : Text.hash(token));
    }

    /** Sessions nobody used for over a year, short links nobody opened, and yearly leftovers. */
    void tidy() {
        long now = now();
        update("DELETE FROM session WHERE last_seen<?", now - 400 * 86400L);
        update("DELETE FROM link WHERE seen<?", now - Links.KEPT_DAYS * 86400L);         // 0.12: short links nobody opened
        update("DELETE FROM handle_kept WHERE until<?", now);
        update("DELETE FROM claude_usage WHERE who<>'all' AND day<?", java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(40).toString());
    }

    // ---- passwords (0.11: Passwords.java)

    String passwordOf(String id) { return text("SELECT recovery_hash FROM account WHERE id=?", id); }

    void setPassword(String id, String hash) { update("UPDATE account SET recovery_hash=? WHERE id=?", hash, id); }

    /** Who may be meant by a sign-in's name: the one with that handle, then the one with that name. */
    List<Account> named(String name) {
        List<Account> out = new ArrayList<>();
        Account h = byHandle(name.startsWith("@") ? name.substring(1) : name);
        Account n = account("SELECT " + ACCOUNT_COLS + " FROM account WHERE name=?", name);
        if (h != null) out.add(h);
        if (n != null && (h == null || !h.id.equals(n.id))) out.add(n);
        return out;
    }

    // ---- email and password reset (5.6)

    /** Sets (or, with null, clears) an account's email; false when another account has it. */
    boolean setEmail(String id, String email) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement("UPDATE account SET email=? WHERE id=?")) {
            s.setString(1, email);
            s.setString(2, id);
            s.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return false;
            throw wrap(e);
        }
    }

    String emailOf(String id) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement("SELECT email FROM account WHERE id=?")) {
            s.setString(1, id);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getString(1) : null;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    /** Keeps a hashed reset code for the account with this email (30 minutes); false when none has it. */
    boolean startReset(String email, String code) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(
                "UPDATE account SET reset_hash=?, reset_expires=?, reset_tries=0 WHERE email=? AND COALESCE(banned,0)=0")) {
            s.setString(1, Text.hash(code));
            s.setLong(2, now() + 30 * 60);                  // 0.11: seconds (it was 20 days: milliseconds were added)
            s.setString(3, email);
            return s.executeUpdate() > 0;
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    /** Gives a code already sent its 30 minutes again (its tries stay counted); false when it is no longer good. */
    boolean againReset(String email, String code) {
        return update("UPDATE account SET reset_expires=? WHERE email=? AND reset_hash=? AND reset_expires>=? AND reset_tries<5 AND COALESCE(banned,0)=0",
                now() + 30 * 60, email, Text.hash(code), now()) > 0;
    }

    /** The account when the code is right and fresh (five tries a code, counted before it is looked at); the code is then used up. */
    Account finishReset(String email, String code) {
        if (update("UPDATE account SET reset_tries=reset_tries+1 WHERE email=? AND reset_hash IS NOT NULL AND reset_expires>=? AND reset_tries<5",
                email, now()) == 0) return null;
        String id = text("SELECT id FROM account WHERE email=? AND reset_hash=?", email, Text.hash(code));
        if (id == null || update("UPDATE account SET reset_hash=NULL, reset_expires=0, reset_tries=0 WHERE id=? AND reset_hash IS NOT NULL", id) == 0) return null;
        return byId(id);
    }

    static final String ACCOUNT_COLS = "id,name,created,handle,COALESCE(bio,''),COALESCE(handle_changed,0),COALESCE(banned,0),COALESCE(avatar,0)";

    Account byHandle(String handle) {
        return handle == null ? null : account("SELECT " + ACCOUNT_COLS + " FROM account WHERE handle=?", handle.toLowerCase(java.util.Locale.ROOT));
    }

    /** Adds the people columns to a 0.1 database and gives every account a unique handle (the order they were made). */
    private void migrateAccounts(Connection c) throws SQLException {
        java.util.Set<String> have = new java.util.HashSet<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("PRAGMA table_info(account)")) {
            while (r.next()) have.add(r.getString("name"));
        }
        try (Statement s = c.createStatement()) {
            if (!have.contains("handle")) s.execute("ALTER TABLE account ADD COLUMN handle TEXT");
            if (!have.contains("bio")) s.execute("ALTER TABLE account ADD COLUMN bio TEXT NOT NULL DEFAULT ''");
            if (!have.contains("handle_changed")) s.execute("ALTER TABLE account ADD COLUMN handle_changed INTEGER NOT NULL DEFAULT 0");
            if (!have.contains("banned")) s.execute("ALTER TABLE account ADD COLUMN banned INTEGER NOT NULL DEFAULT 0");
            if (!have.contains("email")) s.execute("ALTER TABLE account ADD COLUMN email TEXT");
            if (!have.contains("reset_hash")) s.execute("ALTER TABLE account ADD COLUMN reset_hash TEXT");
            if (!have.contains("reset_expires")) s.execute("ALTER TABLE account ADD COLUMN reset_expires INTEGER NOT NULL DEFAULT 0");
            if (!have.contains("reset_tries")) s.execute("ALTER TABLE account ADD COLUMN reset_tries INTEGER NOT NULL DEFAULT 0");
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS account_email ON account(email) WHERE email IS NOT NULL");
            if (!have.contains("cameras")) s.execute("ALTER TABLE account ADD COLUMN cameras TEXT NOT NULL DEFAULT '[]'");
            if (!have.contains("saved")) s.execute("ALTER TABLE account ADD COLUMN saved TEXT NOT NULL DEFAULT '{}'");
            if (!have.contains("avatar")) s.execute("ALTER TABLE account ADD COLUMN avatar INTEGER NOT NULL DEFAULT 0");
        }
        List<String[]> todo = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT id,name FROM account WHERE handle IS NULL ORDER BY created,id")) {
            while (r.next()) todo.add(new String[]{r.getString(1), r.getString(2)});
        }
        for (String[] a : todo) {
            String h = freeHandle(c, Text.handleFrom(a[1]));
            try (PreparedStatement p = c.prepareStatement("UPDATE account SET handle=? WHERE id=?")) {
                p.setString(1, h);
                p.setString(2, a[0]);
                p.executeUpdate();
            }
        }
        try (Statement s = c.createStatement()) {
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS account_handle ON account(handle)");
        }
    }

    /** 0.1 guides had a listed flag; 0.2 has a level (link, public, friends). */
    private void migrateGuides(Connection c) throws SQLException {
        boolean has = false, spot = false;
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("PRAGMA table_info(guide)")) {
            while (r.next()) {
                if ("level".equals(r.getString("name"))) has = true;
                if ("spot".equals(r.getString("name"))) spot = true;
            }
        }
        if (!spot) {
            try (Statement s = c.createStatement()) {
                s.execute("ALTER TABLE guide ADD COLUMN spot INTEGER NOT NULL DEFAULT 0");
            }
        }
        if (!has) {
            try (Statement s = c.createStatement()) {
                s.execute("ALTER TABLE guide ADD COLUMN level TEXT");
                s.execute("UPDATE guide SET level = CASE WHEN listed=1 THEN 'public' ELSE 'link' END");
            }
        }
    }

    /** The first of base, base1, base2 ... that nobody has (and that is not a reserved word). */
    private String freeHandle(Connection c, String base) throws SQLException {
        for (int i = 0; ; i++) {
            String suffix = i == 0 ? "" : String.valueOf(i);
            String h = base.length() + suffix.length() > 20 ? base.substring(0, 20 - suffix.length()) + suffix : base + suffix;
            if (!Text.validHandle(h)) continue;
            try (PreparedStatement p = c.prepareStatement("SELECT 1 FROM account WHERE handle=? UNION SELECT 1 FROM handle_kept WHERE handle=? AND until>?")) {
                p.setString(1, h);
                p.setString(2, h);
                p.setLong(3, now());
                try (ResultSet r = p.executeQuery()) {
                    if (!r.next()) return h;
                }
            }
        }
    }

    /** The account's own cameras (0.3, the AI planner): a JSON list the phone writes, private to the account. */
    String cameras(Account me) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT COALESCE(cameras,'[]') FROM account WHERE id=?")) {
            p.setString(1, me.id);
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : "[]"; }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    void setCameras(Account me, String json) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("UPDATE account SET cameras=? WHERE id=?")) {
            p.setString(1, json);
            p.setString(2, me.id);
            p.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The account's saved shots and trips (0.5): one JSON document the phones merge, private to the account. */
    String saved(Account me) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT COALESCE(saved,'{}') FROM account WHERE id=?")) {
            p.setString(1, me.id);
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : "{}"; }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    void setSaved(Account me, String json) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("UPDATE account SET saved=? WHERE id=?")) {
            p.setString(1, json);
            p.setString(2, me.id);
            p.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A handle changes at most once in this many days (the first change after sign-up is free). */
    static final long HANDLE_DAYS = 30;

    /** 0.11: a handle given up is kept for its last owner this long, so an old link never opens someone else. */
    static final long KEPT_DAYS = 90;

    /** Whether someone else gave this handle up lately ({@code me} may be null). */
    boolean handleKept(String handle, String me) {
        return exists("SELECT 1 FROM handle_kept WHERE handle=? AND until>? AND account<>?", handle, now(), me == null ? "" : me);
    }

    /** Changes the handle, name and bio (null = leave) all or nothing. Throws ApiError with the reason. */
    void setProfile(Account me, String handle, String name, String bio) {
        long now = now();
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try {
                if (handle != null && !handle.equals(me.handle)) {
                    if (!Text.validHandle(handle)) throw ApiError.bad("A handle is 3 to 20 lowercase letters, digits or underscores, and not a reserved word.");
                    if (handleKept(handle, me.id)) throw new ApiError(409, "That handle is taken.");
                    int changed;
                    try (PreparedStatement p = c.prepareStatement("UPDATE account SET handle=?, handle_changed=? WHERE id=?"
                            + " AND (COALESCE(handle_changed,0)=0 OR handle_changed<=?)")) {
                        p.setString(1, handle);
                        p.setLong(2, now);
                        p.setString(3, me.id);
                        p.setLong(4, now - HANDLE_DAYS * 86400L);
                        changed = p.executeUpdate();
                    } catch (SQLException e) {
                        if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) throw new ApiError(409, "That handle is taken.");
                        throw e;
                    }
                    if (changed == 0) throw ApiError.tooMany("A handle can change once in 30 days.");
                    try (PreparedStatement p = c.prepareStatement("INSERT OR REPLACE INTO handle_kept(handle,account,until) VALUES(?,?,?)")) {
                        p.setString(1, me.handle);
                        p.setString(2, me.id);
                        p.setLong(3, now + KEPT_DAYS * 86400L);
                        p.executeUpdate();
                    }
                }
                if (name != null && !name.equals(me.name)) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE account SET name=? WHERE id=?")) {
                        p.setString(1, name);
                        p.setString(2, me.id);
                        p.executeUpdate();
                    } catch (SQLException e) {
                        if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) throw new ApiError(409, "That name is taken.");
                        throw e;
                    }
                }
                if (bio != null) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE account SET bio=? WHERE id=?")) {
                        p.setString(1, bio);
                        p.setString(2, me.id);
                        p.executeUpdate();
                    }
                }
                c.commit();
            } catch (RuntimeException | SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    private Account account(String sql, String... args) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setString(i + 1, args[i]);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) return null;
                Account a = new Account();
                a.id = r.getString(1);
                a.name = r.getString(2);
                a.created = r.getLong(3);
                a.handle = r.getString(4);
                a.bio = r.getString(5);
                a.handleChanged = r.getLong(6);
                a.banned = r.getInt(7) != 0;
                a.avatar = r.getLong(8);
                return a;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    /** The ids of the account's guides, then the account itself is gone with its ratings and reports. */
    List<String> deleteAccount(String id) {
        List<String> guides = new ArrayList<>();
        try (Connection c = open()) {
            try (PreparedStatement s = c.prepareStatement("SELECT id FROM guide WHERE owner=?")) {
                s.setString(1, id);
                try (ResultSet r = s.executeQuery()) {
                    while (r.next()) guides.add(r.getString(1));
                }
            }
            try (PreparedStatement s = c.prepareStatement("DELETE FROM account WHERE id=?")) {
                s.setString(1, id);
                s.executeUpdate();
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
        return guides;
    }

    // ---- guides

    static final String GUIDE_COLS = "g.id,g.owner,a.name,g.title,g.city,g.city_slug,g.country,g.summary,g.shots,g.month,g.year,"
            + "g.listed,g.hidden,g.created,g.updated,a.created,"
            + "COALESCE((SELECT AVG(stars) FROM rating WHERE guide_id=g.id),0),"
            + "(SELECT COUNT(*) FROM rating WHERE guide_id=g.id),"
            + "COALESCE(g.level,'link'),a.handle,COALESCE(a.avatar,0),g.spot,g.photos,g.lat,g.lon,g.hidden_by,g.hidden_reason";
    static final String GUIDE_FROM = " FROM guide g JOIN account a ON a.id=g.owner ";

    private static Guide readGuide(ResultSet r) throws SQLException {
        Guide g = new Guide();
        g.id = r.getString(1);
        g.owner = r.getString(2);
        g.ownerName = r.getString(3);
        g.title = r.getString(4);
        g.city = r.getString(5);
        g.citySlug = r.getString(6);
        g.country = r.getString(7);
        g.summary = r.getString(8);
        g.shotsJson = r.getString(9);
        g.month = r.getInt(10);
        g.year = r.getInt(11);
        g.listed = r.getInt(12) != 0;
        g.hidden = r.getInt(13) != 0;
        g.created = r.getLong(14);
        g.updated = r.getLong(15);
        g.ownerCreated = r.getLong(16);
        g.avg = r.getDouble(17);
        g.votes = r.getInt(18);
        g.level = r.getString(19);
        g.ownerHandle = r.getString(20);
        g.ownerAvatar = r.getLong(21);
        g.spot = r.getInt(22) != 0;
        g.photoMask = r.getInt(23);
        g.lat = r.getObject(24) == null ? null : (Double) r.getDouble(24);
        g.lon = r.getObject(25) == null ? null : (Double) r.getDouble(25);
        g.hiddenBy = r.getString(26);
        g.hiddenReason = r.getString(27);
        g.listed = "public".equals(g.level);
        return g;
    }

    Guide guide(String id) {
        List<Guide> l = guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.id=?", id);
        return l.isEmpty() ? null : l.get(0);
    }

    List<Guide> guides(String sql, Object... args) {
        List<Guide> out = new ArrayList<>();
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) out.add(readGuide(r));
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
        return out;
    }

    /** Inserts or updates; the caller has checked the owner. */
    void saveGuide(Guide g) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(
                "INSERT INTO guide(id,owner,title,city,city_slug,country,month,year,summary,shots,listed,created,updated,level,spot,lat,lon)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET title=excluded.title,"
                        + " city=excluded.city, city_slug=excluded.city_slug, country=excluded.country, month=excluded.month,"
                        + " year=excluded.year, summary=excluded.summary, shots=excluded.shots, listed=excluded.listed,"
                        + " updated=excluded.updated, level=excluded.level, spot=excluded.spot, lat=excluded.lat, lon=excluded.lon")) {
            s.setString(1, g.id);
            s.setString(2, g.owner);
            s.setString(3, g.title);
            s.setString(4, g.city);
            s.setString(5, g.citySlug);
            s.setString(6, g.country);
            s.setInt(7, g.month);
            s.setInt(8, g.year);
            s.setString(9, g.summary);
            s.setString(10, g.shotsJson);
            s.setInt(11, "public".equals(g.level) ? 1 : 0);
            s.setLong(12, g.created);
            s.setLong(13, g.updated);
            s.setString(14, g.level);
            s.setInt(15, g.spot ? 1 : 0);
            s.setObject(16, g.lat);
            s.setObject(17, g.lon);
            s.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    /** 0.11: a picture of the guide changed. Only the time (a whole save undid an edit made meanwhile); false when it is gone. */
    boolean touch(String id) { return update("UPDATE guide SET updated=? WHERE id=?", now(), id) > 0; }

    /** 0.11: photo {@code n} is there, or not any more; false when the guide is gone. */
    boolean setPhoto(String id, int n, boolean there) {
        int bit = 1 << (n - 1);
        return update("UPDATE guide SET updated=?, photos=" + (there ? "photos|?" : "photos&~?") + " WHERE id=?", now(), bit, id) > 0;
    }

    boolean deleteGuide(String id) {
        return update("DELETE FROM guide WHERE id=?", id) > 0;
    }

    /** Listed, visible guides of a city (or every city), newest first. Guides of accounts still in their hold wait. */
    List<Guide> listed(String citySlug, long holdUntilCreatedBefore, int limit) { return listed(citySlug, null, holdUntilCreatedBefore, limit); }

    /** The same as {@code viewer} may see it: without whom they blocked and who blocked them. */
    List<Guide> listed(String citySlug, String viewer, long holdUntilCreatedBefore, int limit) {
        String sql = "SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=?1" + UNBLOCKED
                + (citySlug == null ? "" : " AND g.city_slug=?3") + " ORDER BY g.year DESC, g.month DESC, g.updated DESC LIMIT " + limit;
        String v = viewer == null ? "" : viewer;
        return citySlug == null ? guides(sql, holdUntilCreatedBefore, v) : guides(sql, holdUntilCreatedBefore, v, citySlug);
    }

    /** A person's public, visible guides, newest first (the hold applies as in the city pages). */
    List<Guide> publicOf(String owner, long holdUntilCreatedBefore) {
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.owner=? AND g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=?"
                + " ORDER BY g.year DESC, g.month DESC, g.updated DESC LIMIT 100", owner, holdUntilCreatedBefore);
    }

    /** A person's guides another sees (5.10, People's profile page): public ones, and friends-level ones for a friend. */
    List<Guide> seenBy(String owner, String viewer, boolean friend, long holdUntilCreatedBefore) {
        if (owner.equals(viewer)) return mine(owner);
        String levels = friend ? "g.level IN ('public','friends')" : "g.level='public'";
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.owner=? AND " + levels + " AND g.hidden=0 AND a.banned=0 AND a.created<=?"
                + " ORDER BY g.year DESC, g.month DESC, g.updated DESC LIMIT 100", owner, holdUntilCreatedBefore);
    }

    /** Every guide a person made, any level, newest first (their own list: People, Me). */
    List<Guide> mine(String owner) {
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.owner=? ORDER BY g.updated DESC LIMIT 100", owner);
    }

    /** City names with how many guides each: {slug, name, count}, the most guides first. */
    List<String[]> cities(long holdUntilCreatedBefore) {
        List<String[]> out = new ArrayList<>();
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(
                "SELECT g.city_slug, MIN(g.city), COUNT(*) FROM guide g JOIN account a ON a.id=g.owner"
                        + " WHERE g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=? GROUP BY g.city_slug ORDER BY COUNT(*) DESC, MIN(g.city) LIMIT 500")) {
            s.setLong(1, holdUntilCreatedBefore);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) out.add(new String[]{r.getString(1), r.getString(2), String.valueOf(r.getInt(3))});
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
        return out;
    }

    /** 0.11: guides whose title, city, country or author has these words, the ones this viewer may open, newest first. */
    List<Guide> searchGuides(String like, String slug, String viewer, long holdUntilCreatedBefore, int limit) {
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.hidden=0 AND a.banned=0"
                + " AND (g.title LIKE ?1 ESCAPE '\\' OR g.city LIKE ?1 ESCAPE '\\' OR g.country LIKE ?1 ESCAPE '\\' OR g.city_slug LIKE ?5 OR a.name LIKE ?1 ESCAPE '\\' OR a.handle LIKE ?1 ESCAPE '\\')"
                + " AND (g.owner=?2 OR (g.level='public' AND a.created<=?3) OR (g.level='friends' AND " + FRIENDS + "))" + UNBLOCKED
                + " ORDER BY g.level='public' DESC, g.updated DESC, g.id LIMIT ?4", "%" + like + "%", viewer == null ? "" : viewer,
                holdUntilCreatedBefore, limit, "%" + slug + "%");
    }

    /** ?2 is the viewer: the guide's owner is their friend. */
    static final String FRIENDS = "g.owner IN (SELECT CASE WHEN a=?2 THEN b ELSE a END FROM friend WHERE state='accepted' AND (a=?2 OR b=?2))";
    /** ?2 is the viewer (or ''): account a is not blocked either way. */
    static final String UNBLOCKED = " AND a.id NOT IN (SELECT blocked FROM block WHERE blocker=?2) AND a.id NOT IN (SELECT blocker FROM block WHERE blocked=?2)";

    boolean accountBanned(String id) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT COALESCE(banned,0) FROM account WHERE id=?")) {
            p.setString(1, id);
            try (ResultSet r = p.executeQuery()) {
                return r.next() && r.getInt(1) != 0;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    // ---- follow, friends, block (people design, task 3)

    boolean areFriends(String a, String b) {
        return exists("SELECT 1 FROM friend WHERE state='accepted' AND ((a=? AND b=?) OR (a=? AND b=?))", a, b, b, a);
    }

    /** Blocked in either direction. */
    boolean blocked(String a, String b) {
        return exists("SELECT 1 FROM block WHERE (blocker=? AND blocked=?) OR (blocker=? AND blocked=?)", a, b, b, a);
    }

    boolean blockedBy(String blocker, String blocked) {
        return exists("SELECT 1 FROM block WHERE blocker=? AND blocked=?", blocker, blocked);
    }

    boolean following(String a, String b) { return exists("SELECT 1 FROM follow WHERE follower=? AND followee=?", a, b); }

    boolean pending(String from, String to) {
        return exists("SELECT 1 FROM friend WHERE state='pending' AND a=? AND b=?", from, to);
    }

    void follow(String a, String b, boolean on) {
        if (on) update("INSERT OR IGNORE INTO follow(follower,followee,created) VALUES(?,?,?)", a, b, now());
        else update("DELETE FROM follow WHERE follower=? AND followee=?", a, b);
    }

    /** Asks (or, when the other asked first, accepts). Returns "pending" or "friends". */
    String friendRequest(String a, String b) {
        if (areFriends(a, b)) return "friends";
        if (pending(b, a)) {
            update("UPDATE friend SET state='accepted' WHERE a=? AND b=?", b, a);
            return "friends";
        }
        update("INSERT OR IGNORE INTO friend(a,b,state,created) VALUES(?,?,'pending',?)", a, b, now());
        return "pending";
    }

    /** Cancels, declines or ends a friendship: whichever there is between the two. */
    void friendRemove(String a, String b) {
        update("DELETE FROM friend WHERE (a=? AND b=?) OR (a=? AND b=?)", a, b, b, a);
    }

    void block(String blocker, String blocked, boolean on) {
        if (on) {
            update("INSERT OR IGNORE INTO block(blocker,blocked,created) VALUES(?,?,?)", blocker, blocked, now());
            update("DELETE FROM follow WHERE (follower=? AND followee=?) OR (follower=? AND followee=?)", blocker, blocked, blocked, blocker);
            friendRemove(blocker, blocked);
        } else update("DELETE FROM block WHERE blocker=? AND blocked=?", blocker, blocked);
    }

    int count(String sql, Object... args) {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
            try (ResultSet r = p.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    boolean exists(String sql, Object... args) { return count("SELECT COUNT(*) FROM (" + sql + ")", args) > 0; }

    /** Rows of {handle, name} for a query whose first two columns are those. */
    List<String[]> people(String sql, Object... args) {
        List<String[]> out = new ArrayList<>();
        try (Connection c = open(); PreparedStatement p = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
            try (ResultSet r = p.executeQuery()) {
                boolean third = r.getMetaData().getColumnCount() >= 3;
                while (r.next()) out.add(new String[]{r.getString(1), r.getString(2), third ? String.valueOf(r.getLong(3)) : "0"});
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
        return out;
    }

    /** Public stats of a person: guides (public), cities, likes received (task 4), followers, following, friends. */
    java.util.Map<String, Object> stats(String id) {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("guides", count("SELECT COUNT(*) FROM guide WHERE owner=? AND level='public' AND hidden=0", id));
        m.put("cities", count("SELECT COUNT(DISTINCT city_slug) FROM guide WHERE owner=? AND level='public' AND hidden=0", id));
        m.put("likes", likesReceived(id));
        m.put("followers", count("SELECT COUNT(*) FROM follow WHERE followee=?", id));
        m.put("following", count("SELECT COUNT(*) FROM follow WHERE follower=?", id));
        m.put("friends", count("SELECT COUNT(*) FROM friend WHERE state='accepted' AND (a=? OR b=?)", id, id));
        return m;
    }

    int likesReceived(String id) {
        return count("SELECT COUNT(*) FROM like_ l JOIN guide g ON g.id=l.guide WHERE g.owner=?", id);
    }

    /** 0.6: the time the avatar was set, or 0 when it was taken off. */
    void setAvatar(String id, long when) { update("UPDATE account SET avatar=? WHERE id=?", when, id); }

    // ---- likes (task 4)

    void like(String account, String guide, int photo, boolean on) {
        if (on) update("INSERT OR IGNORE INTO like_(account,guide,photo,created) VALUES(?,?,?,?)", account, guide, photo, now());
        else update("DELETE FROM like_ WHERE account=? AND guide=? AND photo=?", account, guide, photo);
    }

    /** Counts for a guide: index 0 the guide, 1 to 20 its photos (0.11; it was 1 to 3). */
    int[] likeCounts(String guide) {
        int[] out = new int[21];
        for (java.util.Map<String, Object> r : rows("SELECT photo, COUNT(*) AS n FROM like_ WHERE guide=? AND photo BETWEEN 0 AND 20 GROUP BY photo", guide))
            out[num(r.get("photo"))] = num(r.get("n"));
        return out;
    }

    /**
     * 0.11: what a guide's card says besides the guide itself, for a whole list in six questions (it was five connections a
     * guide): likes, comments, results and saves, counted as this viewer may see them.
     */
    void fill(List<Guide> gs, String viewer, long holdUntilCreatedBefore) {
        if (gs.isEmpty()) return;
        java.util.Map<String, Guide> by = new java.util.HashMap<>();
        StringBuilder ids = new StringBuilder("[");
        for (Guide g : gs) {
            by.put(g.id, g);
            ids.append(ids.length() > 1 ? "," : "").append('"').append(g.id).append('"');     // an id is letters, digits, - and _
        }
        String in = " IN (SELECT value FROM json_each(?1))", list = ids.append(']').toString(), v = viewer == null ? "" : viewer;
        for (java.util.Map<String, Object> r : rows("SELECT guide, photo, COUNT(*) AS n, MAX(account=?2) AS mine FROM like_ WHERE guide" + in
                + " AND photo BETWEEN 0 AND 20 GROUP BY guide, photo", list, v)) {
            Guide g = by.get(r.get("guide"));
            g.likeCounts[num(r.get("photo"))] = num(r.get("n"));
            g.likedBy[num(r.get("photo"))] = num(r.get("mine")) != 0;
        }
        for (java.util.Map<String, Object> r : rows("SELECT c.guide AS guide, COUNT(*) AS n FROM comment c JOIN account a ON a.id=c.account"
                + " WHERE c.guide" + in + " AND c.hidden=0 AND a.banned=0" + UNBLOCKED + " GROUP BY c.guide", list, v))
            by.get(r.get("guide")).comments = num(r.get("n"));
        for (java.util.Map<String, Object> r : rows("SELECT r.guide AS guide, a.name AS name FROM result r JOIN account a ON a.id=r.account"
                + " WHERE r.guide" + in + Results.SHOWN + UNBLOCKED + " ORDER BY r.photo DESC, r.rowid DESC", list, v, holdUntilCreatedBefore)) {
            Guide g = by.get(r.get("guide"));
            g.results++;
            String name = String.valueOf(r.get("name"));
            if (g.resultBy.size() < 3 && !g.resultBy.contains(name)) g.resultBy.add(name);
        }
        for (java.util.Map<String, Object> r : rows("SELECT s.guide AS guide, SUM(s.account<>g.owner) AS n, MAX(s.account=?2) AS mine FROM save_ s"
                + " JOIN guide g ON g.id=s.guide WHERE s.guide" + in + " GROUP BY s.guide", list, v)) {
            Guide g = by.get(r.get("guide"));
            g.saves = num(r.get("n"));
            g.saved = num(r.get("mine")) != 0;
        }
    }

    /**
     * 0.9: a page of the feed (public guides of people I follow, public and friends-level ones of my friends), newest first: the guides after the one last shown ({@code before}, its updated in seconds,
     * and {@code after}, its id: guides changed in the same second go by id).
     */
    List<Guide> feed(String me, long before, String after, int limit) {
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.hidden=0 AND a.banned=0 AND g.owner<>?1"
                + " AND (g.updated<?2 OR (g.updated=?2 AND g.id>?3)) AND ("
                + "(g.level='public' AND g.owner IN (SELECT followee FROM follow WHERE follower=?1))"
                + " OR (g.level IN ('public','friends') AND g.owner IN (SELECT CASE WHEN a=?1 THEN b ELSE a END FROM friend WHERE state='accepted' AND (a=?1 OR b=?1)))"
                + ") AND g.owner NOT IN (SELECT blocked FROM block WHERE blocker=?1) AND g.owner NOT IN (SELECT blocker FROM block WHERE blocked=?1)"
                + " ORDER BY g.updated DESC, g.id LIMIT " + limit, me, before, after);
    }

    /** 0.9: Explore, a page: everyone's public guides after the one last shown (as {@link #feed}), newest first. */
    List<Guide> explore(String viewer, long holdUntilCreatedBefore, long before, String after, int limit) {
        // 0.11: blocked people are left out before the page is cut (a short page read as the end)
        return guides("SELECT " + GUIDE_COLS + GUIDE_FROM + "WHERE g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=?1"
                + " AND (g.updated<?3 OR (g.updated=?3 AND g.id>?4))" + UNBLOCKED + " ORDER BY g.updated DESC, g.id LIMIT " + limit,
                holdUntilCreatedBefore, viewer == null ? "" : viewer, before, after);
    }

    /** Bans or unbans by handle; false when there is no such account. */
    boolean setBanned(String handle, boolean banned) {
        return update("UPDATE account SET banned=? WHERE handle=?", banned ? 1 : 0, handle.toLowerCase(java.util.Locale.ROOT)) > 0;
    }

    /** City names with their public guide counts, the most first (no hold: this is for the admin). */
    List<String[]> topCities(int limit) {
        List<String[]> out = new ArrayList<>();
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT MIN(city), COUNT(*) FROM guide WHERE level='public' AND hidden=0"
                + " GROUP BY city_slug ORDER BY COUNT(*) DESC, MIN(city) LIMIT " + limit); ResultSet r = p.executeQuery()) {
            while (r.next()) out.add(new String[]{r.getString(1), String.valueOf(r.getInt(2))});
        } catch (SQLException e) {
            throw wrap(e);
        }
        return out;
    }

    // ---- comments and activity (0.8)

    /** Adds a comment (0.11: under {@code parent} when it answers one); returns its id. */
    String addComment(String guide, String account, String text, String parent) {
        String id = Text.id();
        update("INSERT INTO comment(id,guide,account,text,created,parent) VALUES(?,?,?,?,?,?)", id, guide, account, text, now(), parent);
        return id;
    }

    /**
     * The newest comments of a guide, shown oldest first, leaving out people blocked either way with the viewer and banned
     * accounts. {@code before}: a comment's id, for the ones older than it (0.11: it was the oldest 200, so the 201st never showed).
     */
    List<java.util.Map<String, Object>> comments(String guide, String viewer, String before, int limit) {
        List<java.util.Map<String, Object>> out = rows("SELECT c.id AS id, a.handle AS handle, a.name AS name, a.avatar AS avatar, c.text AS text,"
                + " c.created AS created, c.parent AS parent, c.account=?2 AS mine FROM comment c JOIN account a ON a.id=c.account"
                + " WHERE c.guide=?1 AND c.hidden=0 AND a.banned=0" + UNBLOCKED
                + " AND (?3='' OR (c.created,c.rowid)<(SELECT created,rowid FROM comment WHERE id=?3))"
                + " ORDER BY c.created DESC, c.rowid DESC LIMIT " + limit, guide, viewer == null ? "" : viewer, before == null ? "" : before);
        java.util.Collections.reverse(out);
        return out;
    }

    /** {guide, author} of a comment that shows, or null. */
    String[] comment(String id) {
        List<java.util.Map<String, Object>> r = rows("SELECT guide, account FROM comment WHERE id=? AND hidden=0", id);
        return r.isEmpty() ? null : new String[]{(String) r.get(0).get("guide"), (String) r.get(0).get("account")};
    }

    boolean deleteComment(String id) { return update("DELETE FROM comment WHERE id=?", id) > 0; }

    /** Says something happened to {@code recipient}. A like or a follow said again replaces the old one (no stacks of the same). */
    void activity(String recipient, String actor, String kind, String guide) {
        if (recipient == null || recipient.equals(actor)) return;
        if (!"comment".equals(kind) && !"reply".equals(kind) && !"result".equals(kind)) unsay(recipient, actor, kind, guide);
        update("INSERT INTO activity(recipient,actor,kind,guide,created) VALUES(?,?,?,?,?)", recipient, actor, kind, guide, now());
    }

    /** Takes back a like or a follow that was undone. */
    void unsay(String recipient, String actor, String kind, String guide) {
        if (guide == null) update("DELETE FROM activity WHERE recipient=? AND actor=? AND kind=? AND guide IS NULL", recipient, actor, kind);
        else update("DELETE FROM activity WHERE recipient=? AND actor=? AND kind=? AND guide=?", recipient, actor, kind, guide);
    }

    boolean said(String recipient, String actor, String kind, String guide) {
        return exists("SELECT 1 FROM activity WHERE recipient=? AND actor=? AND kind=? AND guide=?", recipient, actor, kind, guide);
    }

    /**
     * The activity a person is shown (?1 their id, ?2 again, ?3 the hold): nothing from banned people or anyone blocked either way
     * (0.11: the count too). An app from before 0.11 knows six kinds; an answer to a comment on your own guide is a comment to it.
     */
    private static String activityFrom(boolean all) {
        return " FROM activity x JOIN account a ON a.id=x.actor LEFT JOIN guide g ON g.id=x.guide WHERE x.recipient=?1 AND a.banned=0" + UNBLOCKED
                + " AND (x.kind<>'result' OR a.created<=?3)"
                + (all ? "" : " AND (x.kind IN ('like','comment','follow','friend_ask','friend_ok') OR (x.kind='reply' AND g.owner=?1))");
    }

    /** What happened to a person, newest first, with who did it and the guide's title. */
    List<java.util.Map<String, Object>> activityOf(String recipient, boolean all, long holdUntilCreatedBefore, int limit) {
        return rows("SELECT x.id AS id, " + (all ? "x.kind" : "CASE x.kind WHEN 'reply' THEN 'comment' ELSE x.kind END")
                + " AS kind, x.created AS created, x.seen AS seen, a.handle AS handle, a.name AS name,"
                + " a.avatar AS avatar, x.guide AS guide, g.title AS title" + activityFrom(all)
                + " ORDER BY x.id DESC LIMIT " + limit, recipient, recipient, holdUntilCreatedBefore);
    }

    int unread(String recipient, boolean all, long holdUntilCreatedBefore) {
        return count("SELECT COUNT(*)" + activityFrom(all) + " AND x.seen=0", recipient, recipient, holdUntilCreatedBefore);
    }

    void markSeen(String recipient) { update("UPDATE activity SET seen=1 WHERE recipient=? AND seen=0", recipient); }

    /** Rows as column label to value. */
    List<java.util.Map<String, Object>> rows(String sql, Object... args) {
        List<java.util.Map<String, Object>> out = new ArrayList<>();
        try (Connection c = open(); PreparedStatement p = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
            try (ResultSet r = p.executeQuery()) {
                java.sql.ResultSetMetaData md = r.getMetaData();
                while (r.next()) {
                    java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                    for (int i = 1; i <= md.getColumnCount(); i++) m.put(md.getColumnLabel(i), r.getObject(i));
                    out.add(m);
                }
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
        return out;
    }

    // ---- ratings

    void rate(String guide, String account, int stars) {
        update("INSERT INTO rating(guide_id,account_id,stars) VALUES(?,?,?) ON CONFLICT(guide_id,account_id) DO UPDATE SET stars=excluded.stars",
                guide, account, stars);
    }

    // ---- plumbing

    /** A number from a row, 0 when there is none. */
    static int num(Object o) { return o instanceof Number n ? n.intValue() : 0; }

    /** The first column of the first row as text, or null. */
    String text(String sql, Object... args) {
        List<java.util.Map<String, Object>> r = rows(sql, args);
        Object o = r.isEmpty() ? null : r.get(0).values().iterator().next();
        return o == null ? null : o.toString();
    }

    int update(String sql, Object... args) {
        try (Connection c = open(); PreparedStatement s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            return s.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    /** A copy of the whole database, made while it is in use (VACUUM INTO). */
    void backupTo(Path target) { backupTo(target, 0); }

    /** Leaves at least {@code floor} bytes of the disk free, or makes no copy: on a full disk the server cannot even start. */
    void backupTo(Path target, long floor) {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");         // 0.11: a copy cut short never counts as one
        try {
            Files.createDirectories(target.getParent());
            Files.deleteIfExists(tmp);
            long size = Files.exists(file) ? Files.size(file) : 0;
            if (Files.getFileStore(target.getParent()).getUsableSpace() - 2 * size < floor) throw new IOException("the disk is nearly full");
            try (Connection c = open(); Statement s = c.createStatement()) {
                s.execute("VACUUM INTO '" + tmp.toAbsolutePath().toString().replace("'", "''") + "'");
            }
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (SQLException | IOException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException left) {
                // the next copy of the day clears it
            }
            throw new IllegalStateException(e);
        }
    }

    static long now() { return System.currentTimeMillis() / 1000L; }
}
