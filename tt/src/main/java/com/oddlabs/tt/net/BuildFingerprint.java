package com.oddlabs.tt.net;

import com.oddlabs.net.ARMIEvent;
import com.oddlabs.tt.Main;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * A fingerprint of the game code this computer is running: SHA-256 over every compiled class of the game and common
 * modules, in a fixed order (by class path name), so two computers with the same build get the same value.
 * <p>
 * Multiplayer is lockstep - every computer simulates the whole match and they must stay identical - so players on
 * different builds go out of sync (a checksum mismatch) seconds into the game. The lobby compares fingerprints when a
 * player joins and warns before the match instead (see Server "build check"). Only a warning: class files can differ
 * harmlessly (e.g. compiled by a slightly different JDK), and that shouldn't lock anyone out.
 */
public final class BuildFingerprint {
    public static final String UNKNOWN = "unknown"; // never counted as a mismatch
    private static @Nullable String cached;

    private BuildFingerprint() {
    }

    public static synchronized @NonNull String get() {
        if (cached == null) {
            cached = compute();
            IO.println("Build fingerprint: " + cached);
        }
        return cached;
    }

    /** First 8 characters, for showing to players. */
    public static @NonNull String shortForm(@Nullable String fingerprint) {
        if (fingerprint == null)
            return UNKNOWN;
        return fingerprint.length() > 8 ? fingerprint.substring(0, 8) : fingerprint;
    }

    /** True unless both are known and different. */
    public static boolean matches(@Nullable String a, @Nullable String b) {
        if (a == null || b == null || UNKNOWN.equals(a) || UNKNOWN.equals(b))
            return true;
        return a.equals(b);
    }

    private static @NonNull String compute() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // Main anchors the game module, ARMIEvent the common module (the network code both sides share).
            for (Class<?> anchor : new Class<?>[]{Main.class, ARMIEvent.class}) {
                Path root = codeRoot(anchor);
                if (root == null)
                    return UNKNOWN;
                if (Files.isDirectory(root))
                    hashDirectory(root, digest); // running from the build folder (gradle run)
                else
                    hashJar(root, digest); // running from a packaged jar
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            IO.println("Couldn't compute the build fingerprint: " + e);
            return UNKNOWN;
        }
    }

    private static @Nullable Path codeRoot(@NonNull Class<?> anchor) {
        CodeSource source = anchor.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null)
            return null;
        try {
            return Path.of(source.getLocation().toURI());
        } catch (URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }

    private static void hashDirectory(@NonNull Path root, @NonNull MessageDigest digest) throws IOException {
        List<Path> classes;
        try (Stream<Path> walk = Files.walk(root)) {
            classes = walk.filter(p -> p.toString().endsWith(".class")).sorted(Comparator.comparing(p -> relativeName(
                    root, p))).toList();
        }
        for (Path p : classes) {
            digest.update(relativeName(root, p).getBytes(StandardCharsets.UTF_8));
            digest.update(Files.readAllBytes(p));
        }
    }

    private static void hashJar(@NonNull Path jar_path, @NonNull MessageDigest digest) throws IOException {
        try (JarFile jar = new JarFile(jar_path.toFile())) {
            List<JarEntry> classes = jar.stream().filter(e -> e.getName().endsWith(".class")).sorted(
                    Comparator.comparing(JarEntry::getName)).toList();
            for (JarEntry entry : classes) {
                digest.update(entry.getName().getBytes(StandardCharsets.UTF_8));
                try (InputStream in = jar.getInputStream(entry)) {
                    digest.update(in.readAllBytes());
                }
            }
        }
    }

    // Same on Windows and Linux: forward slashes.
    private static @NonNull String relativeName(@NonNull Path root, @NonNull Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }
}
