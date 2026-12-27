package com.oddlabs.tt.gamemode;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.gamemode.koth.KingOfTheIslandModeRules;
import com.oddlabs.tt.gamemode.koth.KingOfTheHillModeRules;
import com.oddlabs.tt.gamemode.standard.StandardModeRules;
import com.oddlabs.tt.gamemode.survival.SurvivalModeRules;
import org.jspecify.annotations.NonNull;

import java.util.EnumMap;
import java.util.Map;

/**
 * Lookup from {@link GameMode} to its {@link GameModeRules}. Built-in modes register in the static initializer;
 * adding a mode means adding a put() here plus the rules class.
 */
public final class GameModeRegistry {
    private static final @NonNull Map<@NonNull GameMode, @NonNull GameModeRules> REGISTRY = new EnumMap<>(
            GameMode.class);

    static {
        REGISTRY.put(GameMode.STANDARD, new StandardModeRules());
        REGISTRY.put(GameMode.KING_OF_THE_ISLAND, new KingOfTheIslandModeRules());
        REGISTRY.put(GameMode.KING_OF_THE_HILL, new KingOfTheHillModeRules());
        REGISTRY.put(GameMode.SURVIVAL, new SurvivalModeRules());
        REGISTRY.put(GameMode.ZOMBIES, new com.oddlabs.tt.gamemode.zombies.ZombieModeRules());
        REGISTRY.put(GameMode.REGICIDE, new com.oddlabs.tt.gamemode.regicide.RegicideModeRules());
        REGISTRY.put(GameMode.CAPTURE_THE_FLAG, new com.oddlabs.tt.gamemode.ctf.CaptureTheFlagModeRules());
        REGISTRY.put(GameMode.MAGIC_RAMPAGE, new com.oddlabs.tt.gamemode.rampage.MagicRampageModeRules());
        REGISTRY.put(GameMode.ISLAND_WARS, new com.oddlabs.tt.islandwars.IslandWarsRules());
    }

    private GameModeRegistry() {
    }

    public static @NonNull GameModeRules get(@NonNull GameMode mode) {
        GameModeRules rules = REGISTRY.get(mode);
        if (rules == null) {
            throw new IllegalStateException("No rules registered for mode: " + mode);
        }
        return rules;
    }

    public static boolean isRegistered(@NonNull GameMode mode) {
        return REGISTRY.containsKey(mode);
    }
}
