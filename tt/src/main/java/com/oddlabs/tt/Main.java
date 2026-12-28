package com.oddlabs.tt;

import com.oddlabs.tt.bugreport.BugReporter;
import com.oddlabs.tt.event.LocalEventQueue;
import com.oddlabs.tt.mods.GameLauncher;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.steam.SteamManager;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Main {
    private static final Logger logger = Logger.getLogger(Main.class.getName());
    private static final ResourceBundle bundle = ResourceBundle.getBundle(Main.class.getName());

    private static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    /** Reports a failure the game keeps running after. */
    public static void fail(@NonNull Throwable t) {
        fail(t, false);
    }

    /**
     * Reports a failure the game exits after, offering to send a bug report. The event log is ended in the process,
     * so the game must not keep running afterwards.
     */
    public static void failFatal(@NonNull Throwable t) {
        fail(t, true);
    }

    private static void fail(@NonNull Throwable t, boolean fatal) {
        logger.log(Level.SEVERE, "Critical Failure", t);

        if (!Boolean.getBoolean("com.oddlabs.tt.developer")) {
            // A custom map that couldn't be loaded (usually: a multiplayer client doesn't have the host's map,
            // or has a different copy) - CustomMapGenerator's message already says exactly what to do, so show
            // that instead of a raw exception. Looked up before the cause chain is unwrapped below.
            String custom_map_problem = null;
            for (Throwable c = t; c != null && custom_map_problem == null; c = c.getCause()) {
                if (c instanceof java.io.UncheckedIOException && c.getMessage() != null
                        && c.getMessage().startsWith(com.oddlabs.tt.resource.CustomMapGenerator.LOAD_FAILURE_PREFIX))
                    custom_map_problem = c.getMessage().substring(
                            com.oddlabs.tt.resource.CustomMapGenerator.LOAD_FAILURE_PREFIX.length());
            }
            while (t.getCause() != null) {
                t = t.getCause();
            }
            String error = i18n("error");
            String error_msg;
            // OutOfMemoryError's own toString() is just "java.lang.OutOfMemoryError: Java heap
            // space" - meaningless to a player, and unlike every other failure here it isn't really
            // "a bug in this specific action", it's a hard resource ceiling that different actions
            // can hit under different conditions (bigger maps, longer sessions). Give it a message
            // that actually suggests something the player can do about it, same spirit as the
            // "error_message" bundle string.
            if (custom_map_problem != null) {
                error_msg = i18n("error_custom_map", custom_map_problem);
            } else if (t instanceof OutOfMemoryError) {
                error_msg = i18n("error_out_of_memory");
            } else {
                try {
                    error_msg = i18n("error_message", t.toString());
                } catch (IllegalArgumentException e) {
                    // Fallback if message formatting fails (e.g. quotes in exception message)
                    error_msg = "Error: " + t;
                }
            }
            logger.log(Level.SEVERE, error + ": " + error_msg);
            // Replays are reproductions of an already reported run; don't report them again.
            // A mod's failures are for whoever made it.
            if (fatal && GameLauncher.getCurrent() == null
                    && !LocalEventQueue.getQueue().getDeterministic().isPlayback()) {
                if (messageBox(error, error_msg + "\n\n" + i18n("send_report"), "yesno", "error") == 1)
                    sendReport(t);
            } else {
                messageBox(error, error_msg, "ok", "error");
            }
        }
    }

    private static void sendReport(@NonNull Throwable t) {
        LocalEventQueue queue = LocalEventQueue.getQueue();
        Path event_log = queue.getEventLogFile();
        try {
            // Usually already ended by Renderer.cleanup(), but not when the crash happened during startup.
            queue.close();
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "Could not end the event log", e);
        }
        if (event_log != null && !Files.isRegularFile(event_log))
            event_log = null;
        try {
            String id = BugReporter.submit(t, event_log);
            messageBox(i18n("report_sent_title"), i18n("report_sent", id), "ok", "info");
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "Could not send bug report", e);
            messageBox(i18n("error"), i18n("report_failed"), "ok", "warning");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** @return 1 for ok/yes, 0 for cancel/no */
    private static int messageBox(@NonNull String title, @NonNull String message, @NonNull String dialog_type,
            @NonNull String icon_type) {
        return TinyFileDialogs.tinyfd_messageBox(withoutQuotes(title), withoutQuotes(message), dialog_type, icon_type,
                1);
    }

    /**
     * tinyfd refuses to show text containing ASCII quotes (it shows "INVALID MESSAGE WITH QUOTES" instead), so swap
     * them for typographic ones.
     */
    private static @NonNull String withoutQuotes(@NonNull String text) {
        StringBuilder result = new StringBuilder(text.length());
        boolean open = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                result.append(open ? '“' : '”');
                open = !open;
            } else if (c == '\'') {
                result.append('’');
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    public static void shutdown(int status) {
        close();
        logger.info("Exiting");
        System.exit(status);
    }

    private static void close() {
        SteamManager.shutdown();
        Renderer.getRenderer().close();
    }

    static void main(@NonNull String @NonNull... args) {
        System.exit(GameLauncher.run(args));
    }

    /** Runs one game, which {@link GameLauncher} starts in a class loader of its own. {@return the exit status} */
    static int play(@NonNull String @NonNull... args) {
        int status = 1;
        try {
            SteamManager.init();
            logger.info("Starting game....");
            Renderer.getRenderer().run(args);
            status = 0;
        } catch (Throwable t) {
            failFatal(t);
        } finally {
            close();
        }
        return status;
    }
}
