package com.oddlabs.tt.mods;

import com.oddlabs.tt.global.Globals;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The installed mods: everything in the folder {@code mods} beside the game, and in the one of that name where the game
 * keeps the player's files.
 */
public final class ModLibrary {
    private static final Logger logger = Logger.getLogger(ModLibrary.class.getName());
    private static final String FOLDER = "mods";
    /** Another folder with mods, for running the game out of its source tree. */
    private static final String EXTRA_FOLDER_PROPERTY = "com.oddlabs.tt.mods.path";
    private static final String PLAYER_FOLDERS = "mod-data";
    /**
     * The player's own folder. A property, because every game of a run sees the same one, whatever its own files are.
     */
    private static final String FOLDER_PROPERTY = "com.oddlabs.tt.mods.folder";

    private ModLibrary() {
    }

    /**
     * {@return where the running game keeps the player's files} That is the original's folder for the original, and one
     * of its own for every mod, so that no mod writes over the original's settings and saved games. A mod starts out
     * with a copy of them. One that goes by a name of its own has a folder of its own already.
     *
     * @param game_dir the folder that goes with the running game's name
     */
    public static @NonNull Path getPlayerFolder(@NonNull Path game_dir) {
        Mod mod = GameLauncher.getCurrent();
        if (mod == null || System.getProperty(FOLDER_PROPERTY) == null)
            System.setProperty(FOLDER_PROPERTY, game_dir.resolve(FOLDER).toAbsolutePath().toString());
        if (mod == null || !Globals.GAME_NAME.equals(GameLauncher.getOriginalName()))
            return game_dir;
        Path folder = game_dir.resolve(PLAYER_FOLDERS).resolve(getFolderName(mod.id()));
        if (Files.isDirectory(folder))
            return folder;
        try {
            Files.createDirectories(folder);
            try (DirectoryStream<Path> files = Files.newDirectoryStream(game_dir, Files::isRegularFile)) {
                for (Path file : files)
                    Files.copy(file, folder.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
            return folder;
        } catch (IOException e) {
            logger.log(Level.WARNING, "No folder for " + mod.title(), e);
            return Files.isWritable(folder) ? folder : game_dir;
        }
    }

    /** {@return a mod's id with nothing in it that a file name can't have} */
    private static @NonNull String getFolderName(@NonNull String id) {
        String name = id.replaceAll("[^A-Za-z0-9_-]", "_");
        return name.isEmpty() ? "_" : name;
    }

    /** {@return the folder that new mods go to, made if it isn't there yet} */
    public static @NonNull Path getFolder() throws IOException {
        String folder = System.getProperty(FOLDER_PROPERTY);
        return Files.createDirectories(folder != null ? Path.of(folder) : Path.of(FOLDER).toAbsolutePath());
    }

    /** {@return the folder that new mods go to, for telling the player} */
    public static @NonNull String describeFolder() {
        return System.getProperty(FOLDER_PROPERTY, FOLDER);
    }

    /** {@return whether a mod is there every time, and not just a file that somebody wants to try} */
    public static boolean isInstalled(@NonNull Mod mod) {
        return mod.file() == null || folders().stream().anyMatch(folder -> folder.equals(mod.file().getParent()));
    }

    /** {@return the original game and then the installed mods by their titles} */
    public static @NonNull List<@NonNull Mod> list() {
        Map<String, Mod> mods = new LinkedHashMap<>();
        for (Path folder : folders())
            for (Mod mod : list(folder))
                mods.putIfAbsent(mod.id(), mod); // the player's own copy comes before the one beside the game
        List<Mod> result = new ArrayList<>(mods.values());
        result.sort(Comparator.comparing(mod -> mod.title().toLowerCase(Locale.ROOT)));
        try {
            result.addFirst(Mod.original());
        } catch (IOException e) {
            logger.log(Level.SEVERE, "The original game does not describe itself", e);
        }
        return result;
    }

    /** {@return the installed mod with this id, or null} */
    static @Nullable Mod find(@NonNull String id) {
        for (Mod mod : list())
            if (!mod.isOriginal() && mod.id().equals(id))
                return mod;
        return null;
    }

    /**
     * Copies a mod to the player's folder, over an older one with the same id. A folder becomes a zip file.
     * {@return the installed mod}
     */
    public static @NonNull Mod install(@NonNull Mod mod) throws IOException {
        Path file = mod.file();
        if (file == null || isInstalled(mod))
            return mod;
        Path target = getFolder().resolve(file.getFileName() + (Files.isDirectory(file) ? ".zip" : ""));
        Mod old = find(mod.id());
        if (old != null && Files.isRegularFile(old.file()) && getFolder().equals(old.file().getParent()))
            target = old.file();
        // All of it or nothing: half a mod would still show up on the page.
        Path part = target.resolveSibling(target.getFileName() + ".part");
        try {
            if (Files.isDirectory(file))
                pack(file, part);
            else
                Files.copy(file, part, StandardCopyOption.REPLACE_EXISTING);
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
        GameLauncher.moved(mod, target);
        return Mod.read(target);
    }

    private static void pack(@NonNull Path folder, @NonNull Path target) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target)); Stream<Path> files = Files.walk(
                folder)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                out.putNextEntry(new ZipEntry(folder.relativize(file).toString().replace(File.separatorChar, '/')));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
    }

    static boolean isModFile(@NonNull Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return Files.isRegularFile(file) ? name.endsWith(".zip") || name.endsWith(".jar") : Files.isRegularFile(
                file.resolve(Mod.DESCRIPTION));
    }

    private static @NonNull List<@NonNull Path> folders() {
        List<Path> folders = new ArrayList<>();
        String own = System.getProperty(FOLDER_PROPERTY);
        if (own != null)
            folders.add(Path.of(own));
        folders.add(Path.of(FOLDER).toAbsolutePath());
        String extra = System.getProperty(EXTRA_FOLDER_PROPERTY);
        if (extra != null)
            folders.add(Path.of(extra).toAbsolutePath());
        Path beside = GameLauncher.getProgramFolder();
        if (beside != null) {
            folders.add(beside.resolve(FOLDER));
            if (beside.getParent() != null) // jpackage puts the jars into a folder of their own
                folders.add(beside.getParent().resolve(FOLDER));
        }
        return folders;
    }

    private static @NonNull List<@NonNull Mod> list(@NonNull Path folder) {
        List<Mod> mods = new ArrayList<>();
        if (!Files.isDirectory(folder))
            return mods;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, ModLibrary::isModFile)) {
            for (Path file : files) {
                try {
                    mods.add(Mod.read(file));
                } catch (IOException e) {
                    logger.log(Level.WARNING, "Not a mod: " + file, e);
                }
            }
        } catch (IOException e) {
            logger.log(Level.WARNING, "Can't look into " + folder, e);
        }
        return mods;
    }
}
