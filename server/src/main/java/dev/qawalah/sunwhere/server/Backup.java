package dev.qawalah.sunwhere.server;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A copy of the database a day, in data/backup (0.11: also right after a start when the newest is old, since the machine is
 * stopped between visits and never ran for a day), the last seven; and of the pictures while they are small, the last two.
 * They are on the same disk: README says how to take one off the machine and how to put one back.
 */
final class Backup {
    private static final long OLD_S = 20 * 3600;
    private static final long PICTURES_MAX = 100_000_000;
    /** The copy from before the tables changed holds emails and old password hashes, also of accounts deleted since. */
    private static final long BEFORE_KEPT_S = 30 * 86400L;
    private final Store store;
    private final Config cfg;
    private final Path dir, media;

    Backup(Store store, Config cfg) {
        this.store = store;
        this.cfg = cfg;
        dir = store.file.resolveSibling("backup");
        media = store.media;
    }

    /** Runs every hour; does something only when the newest copy is 20 hours old. */
    void ifOld() {
        Path newest = newest();
        try {
            if (newest != null && Store.now() - Files.getLastModifiedTime(newest).toMillis() / 1000 < OLD_S) return;
        } catch (IOException e) {
            // then make one
        }
        run();
    }

    synchronized boolean run() {
        try {
            String day = LocalDate.now(ZoneOffset.UTC).toString();
            Files.createDirectories(dir);
            for (Path p : named("before-shape-"))
                if (Store.now() - Files.getLastModifiedTime(p).toMillis() / 1000 > BEFORE_KEPT_S) Files.deleteIfExists(p);
            store.backupTo(dir.resolve("sunwhere-" + day + ".db"), cfg.minFreeBytes);
            keep("sunwhere-", 7);
            pictures(dir.resolve("media-" + day + ".zip"));
            keep("media-", 2);
            return true;
        } catch (IOException | RuntimeException e) {
            Errors.add("The backup failed: " + e);
            return false;
        }
    }

    /** The newest database copy, or null. */
    Path newest() {
        List<Path> all = named("sunwhere-");
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    private void pictures(Path zip) throws IOException {
        long n = 0;
        List<Path> files;
        try (Stream<Path> s = Files.walk(media)) {
            files = s.filter(p -> Files.isRegularFile(p) && !p.toString().endsWith(".tmp")).toList();
        }
        for (Path p : files) n += size(p);
        if (files.isEmpty() || n > PICTURES_MAX || Files.getFileStore(dir).getUsableSpace() < 5 * n) return;
        Path tmp = zip.resolveSibling(zip.getFileName() + ".tmp");
        try (OutputStream o = Files.newOutputStream(tmp); ZipOutputStream z = new ZipOutputStream(o)) {
            z.setLevel(0);                                  // pictures do not get smaller
            for (Path p : files) {
                if (!Files.isRegularFile(p)) continue;      // taken down meanwhile
                z.putNextEntry(new ZipEntry(media.relativize(p).toString()));
                Files.copy(p, z);
                z.closeEntry();
            }
        }
        Files.move(tmp, zip, StandardCopyOption.REPLACE_EXISTING);
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    private void keep(String prefix, int n) throws IOException {
        List<Path> all = named(prefix);
        for (int i = 0; i < all.size() - n; i++) Files.deleteIfExists(all.get(i));
    }

    /** By name, which is by day. */
    private List<Path> named(String prefix) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith(prefix) && !p.toString().endsWith(".tmp")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
