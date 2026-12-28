package com.oddlabs.tt.mods;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A game to choose on the Mods page: the original one, or a mod. A mod is a zip or jar file (or a folder) with a
 * {@value #DESCRIPTION} that tells what it is, pictures of it, and the classes and resources it adds to the game or
 * puts
 * in the place of the game's own. See docs/mods.md.
 *
 * @param file     the zip file or folder, or null for the original game
 * @param tile     the name of the square picture, or null
 * @param previews the names of the pictures that are shown while the mouse rests on the tile
 */
public record Mod(@NonNull String id, @NonNull String title, @NonNull String version, @NonNull String author,
                  @NonNull String summary, @Nullable Path file, @Nullable String tile,
                  @NonNull List<@NonNull String> previews) {

    public static final String DESCRIPTION = "mod.properties";
    private static final String ORIGINAL = "/mods/original/";
    /** Nothing that a mod describes itself with is anywhere near this size. */
    private static final int MAX_SIZE = 32 * 1024 * 1024;

    public static @NonNull Mod original() throws IOException {
        return read(null);
    }

    /** Reads what a mod says about itself. */
    public static @NonNull Mod read(@Nullable Path file) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = open(file, DESCRIPTION)) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new IOException("Malformed " + DESCRIPTION, e);
        }
        String title = properties.getProperty("title", "").strip();
        if (title.isEmpty())
            throw new IOException(DESCRIPTION + " has no title");
        String id = properties.getProperty("id", title).strip();
        String tile = properties.getProperty("tile", "").strip();
        List<String> previews = Arrays.stream(properties.getProperty("previews", "").split(",")).map(
                String::strip).filter(name -> !name.isEmpty()).toList();
        return new Mod(id, title, properties.getProperty("version", "").strip(), properties.getProperty("author",
                "").strip(), properties.getProperty("summary", "").strip(), file, tile.isEmpty() ? null : tile,
                previews);
    }

    public boolean isOriginal() {
        return file == null;
    }

    /** {@return the contents of one of the mod's files} */
    public byte @NonNull [] load(@NonNull String name) throws IOException {
        try (InputStream in = open(file, name)) {
            byte[] data = in.readNBytes(MAX_SIZE + 1);
            if (data.length > MAX_SIZE)
                throw new IOException(name + " is too big");
            return data;
        }
    }

    private static @NonNull InputStream open(@Nullable Path file, @NonNull String name) throws IOException {
        if (file == null) {
            InputStream in = Mod.class.getResourceAsStream(ORIGINAL + name);
            if (in == null)
                throw new FileNotFoundException(ORIGINAL + name);
            return in;
        }
        if (Files.isDirectory(file)) {
            Path path = file.resolve(name).normalize();
            if (!path.startsWith(file.normalize()))
                throw new IOException(name + " lies outside of the mod");
            return Files.newInputStream(path);
        }
        ZipFile zip = new ZipFile(file.toFile());
        try {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null)
                throw new FileNotFoundException(name + " in " + file.getFileName());
            return new ZipStream(zip, zip.getInputStream(entry));
        } catch (IOException | RuntimeException e) {
            zip.close();
            throw e;
        }
    }

    /** Closes the zip file along with the entry that is read from it. */
    private static final class ZipStream extends java.io.FilterInputStream {
        private final @NonNull ZipFile zip;

        private ZipStream(@NonNull ZipFile zip, @NonNull InputStream in) {
            super(in);
            this.zip = zip;
        }

        @Override
        public void close() throws IOException {
            try (zip) {
                super.close();
            }
        }
    }
}
