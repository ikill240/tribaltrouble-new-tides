package com.oddlabs.tt.mods;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Loads one game: a mod's classes and resources first, and the original ones where the mod has none. Each game that is
 * started gets a loader of its own, and with it fresh classes, so nothing of the last one is left in static fields. The
 * libraries stay where they are: LWJGL's native code can be loaded only once.
 */
final class GameLoader extends URLClassLoader {
    static {
        registerAsParallelCapable();
    }

    private static final String GAME_PACKAGES = "com.oddlabs.";

    private final @NonNull ProtectionDomain game;

    GameLoader(@Nullable Path mod) throws IOException {
        super("game", mod == null ? new URL[0] : new URL[]{mod.toUri().toURL()}, GameLoader.class.getClassLoader());
        // The original's place on the disk, for a mod as well: the game looks for the player's files beside it.
        this.game = GameLoader.class.getProtectionDomain();
    }

    @Override
    protected Class<?> loadClass(@NonNull String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(GAME_PACKAGES))
            return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null)
                type = defineGameClass(name);
            if (resolve)
                resolveClass(type);
            return type;
        }
    }

    private @NonNull Class<?> defineGameClass(@NonNull String name) throws ClassNotFoundException {
        try (InputStream in = getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (in == null)
                throw new ClassNotFoundException(name);
            byte[] code = in.readAllBytes();
            return defineClass(name, code, 0, code.length, game);
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    @Override
    public @Nullable URL getResource(@NonNull String name) {
        URL url = findResource(name);
        return url != null ? url : getParent().getResource(name);
    }

    @Override
    public @NonNull Enumeration<@NonNull URL> getResources(@NonNull String name) throws IOException {
        List<URL> urls = new ArrayList<>(Collections.list(findResources(name)));
        urls.addAll(Collections.list(getParent().getResources(name)));
        return Collections.enumeration(urls);
    }
}
