package com.oddlabs.tt.gamemode.survival;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gamemode.ObjectiveDirector;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.PathFinder;
import com.oddlabs.tt.pathfinder.Region;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

// Survival: a endless mode. No win condition - the point is finding out
// how long the local player can hold out against increasingly large waves of enemy reinforcements.
// Rather than building an entirely separate "zombie faction" with its own spawning/targeting logic
// from scratch, this periodically drops a batch of free warriors directly into each existing enemy
// AI player's own army, near that player's own starting position - those units then get picked up
// by that player's OWN AI (any type) on its own next attack-decision cycle exactly like any other
// idle warrior would, with zero new attack/targeting code needed here. The wave only grows in
// size; there's no economy behind it and nothing to gather or produce, so difficulty comes purely
// from mounting numbers rather than the enemy's own economic growth (which still happens too,
// same as any other mode, compounding on top of this).
public final class SurvivalModeRules implements GameModeRules {

    private static final float WAVE_INTERVAL_SECONDS = 60f; // time between waves
    private static final int GROWTH_PER_WAVE = 6; // additional warriors added to each subsequent wave
    // Was 0, so wave 1 spawned nothing and the first warriors only came at the 2-minute mark. Now wave N brings
    // N * GROWTH_PER_WAVE warriors (6, 12, 18, ...).
    private static final int BASE_WAVE_SIZE = GROWTH_PER_WAVE; // wave 1's size
    private static final float SPAWN_SCATTER_RADIUS = 25f; // world units around the reinforced player's own start position

    public static final @NonNull String OPTION_WAVE_INTERVAL = "survival_wave_interval";
    public static final @NonNull String OPTION_GROWTH_PER_WAVE = "survival_growth_per_wave";

    // i18n keys ("survival_wave_interval"/"survival_wave_interval_tip",
    // "survival_growth_per_wave"/"survival_growth_per_wave_tip") need adding to
    // TerrainMenu.properties (all locale files) before this schema renders correctly anywhere -
    // same gap KingOfTheIslandModeRules's own options had before its own i18n keys were added.
    // As with that mode, there is currently no live path from a configured GameModeOptions value
    // back into GameModeRules.onGameStart() (see that class's own note on this same limitation),
    // so WAVE_INTERVAL_SECONDS/GROWTH_PER_WAVE above remain the actual hardcoded values used at
    // runtime regardless of what the lobby control shows, until that wiring exists.
    private static final @NonNull List<@NonNull GameModeOption> OPTIONS = List.of(
            new GameModeOption(OPTION_WAVE_INTERVAL, GameModeOption.Type.FLOAT, WAVE_INTERVAL_SECONDS,
                    "survival_wave_interval", 15f, 180f, null),
            new GameModeOption(OPTION_GROWTH_PER_WAVE, GameModeOption.Type.FLOAT, (float) GROWTH_PER_WAVE,
                    "survival_growth_per_wave", 1f, 10f, null));

    // Per-game mutable state - see KingOfTheIslandModeRules's identical field comment for why this
    // needs resetting in onGameStart() rather than just being initialized once: this same shared
    // instance is reused across every game played in the same process.
    private int wave_number = 0;
    private float time_since_last_wave = 0f;
    private float total_elapsed = 0f;

    public int getWaveNumber() {
        return wave_number;
    }

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return OPTIONS;
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        // No special win/loss condition of its own - this mode is purely "how long can you last",
        // so elimination works exactly like standard mode (units, chieftain, or Quarters
        // remaining). The existing GameOverTrigger infrastructure ends the game normally once the
        // local player's whole team is gone - see that class for the team-aware version of this
        // check.
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
    }

    @Override
    public void onGameStart(@NonNull WorldViewer viewer) {
        // Leader/status HUD label, same top-center placement and one-shot-at-creation positioning
        // as KingOfTheIslandModeRules's own status label.
        Label survival_status_label = new Label("", Skin.getSkin().getHeadlineFont(), 400, Origin.AT_MIDDLE);
        survival_status_label.setPos((viewer.getGUIRoot().getWidth() - survival_status_label.getWidth()) / 2, 10);
        viewer.getGUIRoot().addChild(survival_status_label);
        onWorldStart(viewer.getWorld(), survival_status_label::setText); // the simulation half runs headless too
    }

    private @Nullable ObjectiveDirector director;
    private @NonNull String last_status = "";

    @Override
    public @NonNull String describe() {
        return last_status;
    }

    @Override
    public void onWorldStart(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
        wave_number = 0;
        time_since_last_wave = 0f;
        total_elapsed = 0f;
        last_status = "";
        // the computer defenders guard their bases and the waves march on them
        director = ObjectiveDirector.survival(world, p -> isDefender(world, p));

        world.getAnimationManagerGameTime().registerAnimation(new Animated() {
            @Override
            public void animate(float t) {
                total_elapsed += t;
                time_since_last_wave += t;
                if (time_since_last_wave >= WAVE_INTERVAL_SECONDS) {
                    time_since_last_wave = 0f;
                    wave_number++;
                    spawnWave(world, wave_number);
                }

                int minutes = (int) (total_elapsed / 60f);
                int seconds = (int) (total_elapsed % 60f);
                String text = "Wave " + wave_number + " - Survived " + minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
                if (status != null && !text.equals(last_status))
                    status.accept(text);
                last_status = text;
            }
        });
    }

    // Drops a fresh batch of warriors into every AI-controlled enemy of the local player, scattered
    // around that player's own starting position. Deliberately every AI enemy, not just one
    // designated "zombie" player - in a multi-opponent lobby, every enemy grows in lockstep with
    // the wave counter, keeping the pressure escalating from every direction at once rather than
    // only one side of the map.
    // Who gets reinforced: every AI player that is an enemy of at least one human player. Was "enemies of the local
    // player whose AI is an AdvancedAI", which (a) skipped Expert/Ultra/Fable/Gauntlet enemies entirely, so no
    // warriors ever spawned against them, and (b) depended on which player is local - different on each computer
    // in a multiplayer free-for-all, so each machine spawned different units and the game went out of sync.
    // This version gives every computer the same answer, and is identical in singleplayer.
    private void spawnWave(@NonNull World world, int wave) { // no GUI needed
        // New Tides: nobody left to defend, nobody comes; and not more than can walk there
        if (world.isExtended() && !defended(world)) {
            return;
        }
        int wave_size = BASE_WAVE_SIZE + (wave - 1) * GROWTH_PER_WAVE;
        int[] warrior_templates = {Race.UNIT_WARRIOR_ROCK, Race.UNIT_WARRIOR_IRON, Race.UNIT_WARRIOR_RUBBER};

        for (Player p : world.getPlayers()) {
            if (p.getAI() == null || !isEnemyOfADefender(world, p))
                continue; // humans aren't reinforced, nor AIs allied with every human
            if (world.isExtended() && director != null && director.marchingOf(p) > 300) {
                continue;
            }
            Race race = p.getRace();
            float base_x = p.getStartX();
            float base_y = p.getStartY();
            if (world.isExtended() && world.isArchipelago()) {
                float[] beach = landing(world, p);
                if (beach != null) {
                    base_x = beach[0];
                    base_y = beach[1];
                }
            }
            boolean landed = base_x != p.getStartX() || base_y != p.getStartY();
            for (int i = 0; i < wave_size; i++) {
                double angle = 2 * Math.PI * i / wave_size; // evenly spread around the base rather than piled on one spot
                float spawn_x = (base_x + (float) (StrictMath.cos(angle) * (landed ? 6f : SPAWN_SCATTER_RADIUS)));
                float spawn_y = (base_y + (float) (StrictMath.sin(angle) * (landed ? 6f : SPAWN_SCATTER_RADIUS)));
                int template = warrior_templates[i % warrior_templates.length]; // cycles evenly through all three weapon types rather than always the same one
                Unit u = new Unit(p, spawn_x, spawn_y, null, race.getUnitTemplate(template));
                if (director != null) // the wave marches on the defenders
                    director.march(u);
            }
        }
    }

    // New Tides, islands: the waves stood on their own island and never came, more every minute. They land on a
    // defender's island instead, some way from his camp.
    public static float[] landing(World world, Player attacker) {
        Player target = null;
        float best = Float.MAX_VALUE;
        for (Player d : world.getPlayers()) {
            if (!d.isAlive() || !d.isEnemy(attacker) || !isDefender(world, d)) {
                continue;
            }
            float dx = (d.getStartX() - attacker.getStartX());
            float dy = (d.getStartY() - attacker.getStartY());
            float far = (dx * dx + dy * dy);
            if (far < best) {
                best = far;
                target = d;
            }
        }
        if (target == null) {
            return null;
        }
        Building house = target.getQuarters();
        int cx = UnitGrid.toGridCoordinate((house != null
                && !house.isDead() ? house.getPositionX() : target.getStartX()));
        int cy = UnitGrid.toGridCoordinate((house != null
                && !house.isDead() ? house.getPositionY() : target.getStartY()));
        UnitGrid grid = world.getUnitGrid();
        Region home = null;
        for (int k = 0; k < 9 && home == null; k++) {
            home = grid.getRegion(cx + (k % 3 - 1) * 5, cy + (k / 3 - 1) * 5);
        }
        if (home == null) {
            return null;
        }
        // from the side he comes from, and as far out as the island goes (35 to 14 squares)
        double from = StrictMath.atan2((attacker.getStartY() - target.getStartY()),
                (float) (attacker.getStartX() - target.getStartX()));
        for (int r = 35; r >= 14; r -= 3) {
            for (int a = 0; a < 16; a++) {
                double angle = from + (a % 2 == 0 ? a / 2 : -(a + 1) / 2) * (Math.PI / 8);
                int x = cx + (int) (StrictMath.cos(angle) * r);
                int y = cy + (int) (StrictMath.sin(angle) * r);
                if (x < 2 || y < 2 || x >= grid.getGridSize() - 2 || y >= grid.getGridSize() - 2) {
                    continue;
                }
                Region there = grid.getRegion(x, y);
                if (there != null && ((there == home) || PathFinder.findPathRegion(grid, there, home) != null)) {
                    return new float[]{UnitGrid.coordinateFromGrid(x), UnitGrid.coordinateFromGrid(y)};
                }
            }
        }
        return null;
    }

    public static boolean defended(World world) {
        for (Player p : world.getPlayers()) {
            if (p.isAlive() && isDefender(world, p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The players holding out: the humans - or, in a match of computer players only (a headless test, a spectated
     * game), the first player's team.
     */
    public static boolean isDefender(@NonNull World world, @NonNull Player p) {
        boolean humans = false;
        for (Player h : world.getPlayers())
            humans |= h.getAI() == null;
        if (humans)
            return p.getAI() == null;
        Player first = world.getPlayers()[0];
        return p == first || !p.isEnemy(first);
    }

    private static boolean isEnemyOfADefender(@NonNull World world, @NonNull Player ai_player) {
        for (Player d : world.getPlayers())
            if (isDefender(world, d) && d.isEnemy(ai_player))
                return true;
        return false;
    }
}
