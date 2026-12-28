package com.oddlabs.tt.mods;

import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.render.Renderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Starts the original game, and after it whatever was picked on the Mods page, one game after the other in the same
 * process. {@code --mod <file or id>} on the command line starts a mod straight away.
 */
public final class GameLauncher {
    private static final Logger logger = Logger.getLogger(GameLauncher.class.getName());
    private static final String MAIN = "com.oddlabs.tt.Main";
    private static final String MOD_ARGUMENT = "--mod";
    /**
     * What to start next: a mod's file, or nothing for the original. Every game has its own copy of this class, so what
     * one of them picks goes to the launcher by way of the system properties.
     */
    private static final String NEXT_PROPERTY = "com.oddlabs.tt.mods.next";
    private static final String CURRENT_PROPERTY = "com.oddlabs.tt.mods.current";
    private static final String FAILED_PROPERTY = "com.oddlabs.tt.mods.failed";
    private static final String NAME_PROPERTY = "com.oddlabs.tt.mods.original";

    private GameLauncher() {
    }

    /** {@return whether this is a game that was started by the launcher, and not the launcher's own class path} */
    public static boolean isGame() {
        return GameLauncher.class.getClassLoader().getClass().getName().equals(GameLoader.class.getName());
    }

    /** Ends the running game and starts this one. */
    public static void start(@NonNull Mod mod) {
        System.setProperty(NEXT_PROPERTY, mod.file() == null ? "" : mod.file().toAbsolutePath().toString());
        Renderer.shutdown();
    }

    /** {@return the mod that is being played, or null if it is the original game} */
    public static @Nullable Mod getCurrent() {
        String current = System.getProperty(CURRENT_PROPERTY, "");
        if (current.isEmpty())
            return null;
        try {
            return Mod.read(Path.of(current));
        } catch (IOException e) {
            logger.log(Level.WARNING, "The mod is gone: " + current, e);
            return null;
        }
    }

    /** {@return the file of a mod that just failed, or null. It is told only once.} */
    public static @Nullable String takeFailed() {
        return System.clearProperty(FAILED_PROPERTY);
    }

    /** Tells that a mod is in another place now, which may be the one that is being played. */
    static void moved(@NonNull Mod mod, @NonNull Path file) {
        if (isCurrent(mod))
            System.setProperty(CURRENT_PROPERTY, file.toAbsolutePath().toString());
    }

    /** {@return the name that the original game's files go by} */
    static @NonNull String getOriginalName() {
        return System.getProperty(NAME_PROPERTY, Globals.GAME_NAME);
    }

    /** {@return whether this is the game that is being played} */
    public static boolean isCurrent(@NonNull Mod mod) {
        String current = System.getProperty(CURRENT_PROPERTY, "");
        return mod.file() == null ? current.isEmpty() : current.equals(mod.file().toAbsolutePath().toString());
    }

    /** {@return the folder the game's jars or classes are in, or null if it can't be told} */
    static @Nullable Path getProgramFolder() {
        CodeSource source = GameLauncher.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null)
            return null;
        try {
            return Path.of(source.getLocation().toURI()).getParent();
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    /** Runs games until one ends without another having been picked. {@return the exit status} */
    public static int run(@NonNull String @NonNull [] args) {
        List<String> arguments = new ArrayList<>(Arrays.asList(args));
        Path mod = null;
        int at = arguments.indexOf(MOD_ARGUMENT);
        if (at >= 0 && at + 1 < arguments.size()) {
            mod = locate(arguments.get(at + 1));
            arguments.subList(at, at + 2).clear();
        }
        System.setProperty(NAME_PROPERTY, Globals.GAME_NAME);
        while (true) {
            System.clearProperty(NEXT_PROPERTY);
            System.setProperty(CURRENT_PROPERTY, mod == null ? "" : mod.toString());
            int status = play(mod, arguments.toArray(new String[0]));
            String next = System.getProperty(NEXT_PROPERTY);
            if (next == null) {
                if (status == 0 || mod == null)
                    return status;
                logger.warning("Back to the original game after a failure in " + mod);
                System.setProperty(FAILED_PROPERTY, mod.getFileName().toString());
                next = "";
            }
            closeLogFiles();
            mod = next.isEmpty() ? null : Path.of(next);
            arguments.clear(); // they were for the first game
        }
    }

    /** Every game writes a log of its own. */
    private static void closeLogFiles() {
        Logger root = Logger.getLogger("");
        for (Handler handler : root.getHandlers())
            if (handler instanceof FileHandler) {
                root.removeHandler(handler);
                handler.close();
            }
    }

    private static @Nullable Path locate(@NonNull String argument) {
        Path file = Path.of(argument).toAbsolutePath();
        if (Files.exists(file) && ModLibrary.isModFile(file))
            return file;
        Mod mod = ModLibrary.find(argument);
        if (mod == null)
            logger.warning("No mod " + argument + ", starting the original game");
        return mod == null ? null : mod.file();
    }

    /** A mod can be made from a game that has no Mods page. It exits the whole program when it is over. */
    private static @NonNull Method findMain(@NonNull Class<?> type) throws NoSuchMethodException {
        try {
            return type.getDeclaredMethod("play", String[].class);
        } catch (NoSuchMethodException _) {
            return type.getDeclaredMethod("main", String[].class);
        }
    }

    private static int play(@Nullable Path mod, @NonNull String @NonNull [] args) {
        logger.info("Starting " + (mod == null ? "the original game" : mod.toString()));
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try (GameLoader loader = new GameLoader(mod)) {
            thread.setContextClassLoader(loader);
            Method main = findMain(loader.loadClass(MAIN));
            main.setAccessible(true);
            return main.invoke(null, (Object) args) instanceof Integer status ? status : 0;
        } catch (InvocationTargetException e) {
            logger.log(Level.SEVERE, "The game failed", e.getCause());
            return 1;
        } catch (IOException | ReflectiveOperationException | LinkageError e) {
            logger.log(Level.SEVERE, "Can't start " + (mod == null ? "the original game" : mod), e);
            return 1;
        } finally {
            thread.setContextClassLoader(previous);
        }
    }
}
