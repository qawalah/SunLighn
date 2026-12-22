package dev.qawalah.sunwhere.server;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * How passwords are kept (0.11): PBKDF2 with a salt of its own for each, "pbkdf2$rounds$salt$hash". Before 0.11 it was a plain
 * SHA-256; those still open, and are written again the new way at that sign-in.
 */
final class Passwords {
    private Passwords() {}

    /** The tests turn this down (-Dsunwhere.rounds); a kept password names its own rounds. */
    private static final int ROUNDS = Integer.getInteger("sunwhere.rounds", 600_000);
    private static final SecureRandom RND = new SecureRandom();
    /** One takes about half a second of the whole processor: two at a time, so the rest of the server answers. */
    private static final Semaphore ROOM = new Semaphore(2, true);

    static String hash(String password) {
        byte[] salt = new byte[16];
        RND.nextBytes(salt);
        Base64.Encoder e = Base64.getEncoder().withoutPadding();
        return "pbkdf2$" + ROUNDS + "$" + e.encodeToString(salt) + "$" + e.encodeToString(derive(password, salt, ROUNDS));
    }

    /** What was typed as it was kept: the password itself, or an older generated code without its dashes and case; null when neither. */
    static String match(String kept, String typed) {
        String code = Text.normaliseRecovery(typed);
        if (is(kept, typed)) return typed;
        return code.length() == 12 && !code.equals(typed) && is(kept, code) ? code : null;
    }

    static boolean old(String kept) { return !kept.startsWith("pbkdf2$"); }

    private static boolean is(String kept, String text) {
        if (old(kept)) return MessageDigest.isEqual(kept.getBytes(), Text.hash(text).getBytes());
        String[] f = kept.split("\\$");
        if (f.length != 4) return false;
        Base64.Decoder d = Base64.getDecoder();
        return MessageDigest.isEqual(d.decode(f[3]), derive(text, d.decode(f[2]), Integer.parseInt(f[1])));
    }

    private static byte[] derive(String password, byte[] salt, int rounds) {
        try {
            if (!ROOM.tryAcquire(15, TimeUnit.SECONDS)) throw new ApiError(503, "The server is busy. Try again in a minute.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiError(503, "The server is stopping. Try again in a minute.");
        }
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(password.toCharArray(), salt, rounds, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            ROOM.release();
        }
    }
}
