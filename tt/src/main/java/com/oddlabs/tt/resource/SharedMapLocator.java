package com.oddlabs.tt.resource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Finds a map file on whichever computer the game runs on, the same way CustomMapGenerator does for this game's own
 * maps: the host's own path first, then the shared maps folder (CustomMapGenerator.sharedMapsDir()) by file name -
 * accepting a copy only if its SHA-256 fingerprint matches the host's file, since a different file would desync the
 * game. Also does the receiving side of the lobby's map transfer. Created on the host and sent to every player with
 * the game's generator, so it carries the name and fingerprint rather than the map itself.
 * Used by the 3D map editor's maps (mapeditor.SavedMapSource); CustomMapGenerator keeps its own copy of this logic.
 */
public final class SharedMapLocator implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /** Checks a received map is readable before it's saved; throws if not. */
    public interface Validator {
        void check(@NonNull Path file) throws IOException;
    }

    private final @NonNull String host_path;
    private final @NonNull String file_name;
    private final @Nullable String fingerprint; // null only if the host couldn't read its own file

    /** On the host, from the map it picked. */
    public SharedMapLocator(@NonNull Path host_file) {
        this.host_path = host_file.toAbsolutePath().toString();
        this.file_name = host_file.getFileName().toString();
        String fp;
        try {
            fp = fingerprint(host_file);
        } catch (IOException e) {
            fp = null; // resolve() reports the real problem
        }
        this.fingerprint = fp;
    }

    public @NonNull String getFileName() {
        return file_name;
    }

    /** This computer's copy of the map; throws UncheckedIOException (with Main.fail()'s friendly prefix) if none. */
    public @NonNull Path resolve() {
        Path shared_dir = CustomMapGenerator.sharedMapsDir();
        Path host = null;
        try {
            host = Path.of(host_path);
        } catch (InvalidPathException e) {
            // The host's path isn't valid on this operating system - only the shared folder can have it.
        }
        Path mismatched = null;
        for (Path candidate : new Path[]{host, shared_dir.resolve(file_name), shared_dir.resolve(
                alternateFileName())}) {
            if (candidate == null || !Files.isRegularFile(candidate))
                continue;
            if (fingerprint == null)
                return candidate;
            try {
                if (fingerprint.equals(fingerprint(candidate)))
                    return candidate;
            } catch (IOException e) {
                continue;
            }
            mismatched = candidate;
        }
        if (mismatched != null)
            throw new UncheckedIOException(
                    CustomMapGenerator.LOAD_FAILURE_PREFIX + "Your copy of \"" + file_name + "\" (" + mismatched + ") is different from the host's. Every player needs the exact same file - copy the" + " host's version into " + shared_dir + " and join again.",
                    new IOException("map fingerprint mismatch"));
        throw new UncheckedIOException(
                CustomMapGenerator.LOAD_FAILURE_PREFIX + "This game uses the map \"" + file_name + "\", which isn't on this computer. Every player needs their own copy - put " + file_name + " in " + shared_dir + " and join again.",
                new FileNotFoundException(file_name));
    }

    public boolean hasLocalCopy() {
        try {
            resolve();
            return true;
        } catch (UncheckedIOException e) {
            return false;
        }
    }

    public byte @NonNull [] readCompressed() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = Files.newInputStream(resolve()); OutputStream out = new GZIPOutputStream(bytes,
                1 << 16)) {
            in.transferTo(out);
        }
        return bytes.toByteArray();
    }

    /** Unpacks a received map, checks it's the host's exact file and readable, and saves it in the shared folder. */
    public @NonNull Path install(byte @NonNull [] compressed, @NonNull Validator validator) throws IOException {
        Path dir = CustomMapGenerator.sharedMapsDir();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "download-", ".part");
        try {
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed),
                    1 << 16); OutputStream out = Files.newOutputStream(temp)) {
                in.transferTo(out);
            }
            if (fingerprint != null && !fingerprint.equals(fingerprint(temp)))
                throw new IOException("the received map doesn't match the host's file");
            validator.check(temp);
            Path target = dir.resolve(file_name);
            if (Files.exists(target))
                target = dir.resolve(alternateFileName()); // never overwrite a different map
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // "<name>-<first 8 fingerprint chars>.ttmap", for when a different map already has the name.
    private @NonNull String alternateFileName() {
        String tag = fingerprint != null ? fingerprint.substring(0, 8) : "copy";
        int dot = file_name.lastIndexOf('.');
        return dot > 0 ? file_name.substring(0, dot) + "-" + tag + file_name.substring(dot) : file_name + "-" + tag;
    }

    private static @NonNull String fingerprint(@NonNull Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0;)
                digest.update(buffer, 0, n);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
