package com.oddlabs.tt.player;

import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.render.Renderer;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

// Stage 1 of a play-style-aware AI: a persisted, low-dimensional summary of how a human opponent
// tends to play, derived purely from counters Player already maintains (units_killed/lost,
// buildings_destroyed/lost, and the four harvest counters) - no new instrumentation of combat or
// gather code was needed. This is deliberately a hand-tuned heuristic, not a trained model, for the
// same reason AdaptiveAIProfile is: there is no training pipeline or labeled dataset in this
// codebase yet. The intent is for this to be the feature source a real model (or a contextual
// bandit choosing among AdvancedAI behavior profiles) is layered on top of later, once enough
// signal like this exists to make training meaningful.
//
// Two complementary-but-independently-tracked axes:
// - aggression: how much of the player's activity is combat (dealing OR taking losses) vs.
// gathering, sampled as a rate and smoothed with an EMA so a single skirmish
// doesn't swing the reading.
// - economy_focus: the inverse lean - high when the player spends most of their activity
// harvesting rather than fighting.
// Both live on [0, 1] and are seeded at 0.5 (neutral) for a player with no history, matching
// AdaptiveAIProfile's convention for its skill_rating default.
//
// Scope is intentionally the same as AdaptiveAIProfile: one profile per installation. A per-race or
// per-opponent breakdown would need real design work (see AdaptiveAIProfile's own note on this) and
// isn't worth building until there's a concrete consumer that needs it.
public final class PlayerStyleProfile {
    private static final Logger logger = Logger.getLogger(PlayerStyleProfile.class.getName());

    private static final float DEFAULT_AXIS_VALUE = 0.5f;
    // How much weight a single fresh sample gets when blended into the running EMA. Lower than
    // AdaptiveAIProfile's LEARNING_RATE (0.15) because this samples many times per match
    // (every SAMPLE_INTERVAL_SECONDS) rather than once per match - a higher rate here would let the
    // reading swing wildly within a single game based on short bursts of fighting or gathering.
    private static final float SAMPLE_WEIGHT = 0.08f;
    // How often update() actually takes a sample; calls between intervals are a cheap no-op so
    // callers can invoke this every tick without needing their own throttle, the same convenience
    // AdvancedAI.nodeAdaptiveDifficulty() provides for its own interval.
    private static final float SAMPLE_INTERVAL_SECONDS = 20f;

    private static @org.jspecify.annotations.Nullable PlayerStyleProfile instance;

    private float aggression = DEFAULT_AXIS_VALUE;
    private float economy_focus = DEFAULT_AXIS_VALUE;

    // Snapshot of the subject's cumulative counters as of the last sample, so update() can work from
    // deltas (a rate) instead of raw totals. -1 means "no snapshot yet" - the very first call after
    // a profile is attached to a match only primes these rather than computing a (misleadingly huge)
    // delta against zero.
    private int prev_units_killed = -1;
    private int prev_units_lost = -1;
    private int prev_buildings_destroyed = -1;
    private int prev_buildings_lost = -1;
    private int prev_harvested = -1;
    private float time_since_sample = 0f;

    private PlayerStyleProfile() {
    }

    /** A fresh measure, kept nowhere (training: one opponent's style in one game). */
    public static @NonNull PlayerStyleProfile fresh() {
        return new PlayerStyleProfile();
    }

    // Lazily loaded singleton, same lifecycle as AdaptiveAIProfile.get().
    public static synchronized @NonNull PlayerStyleProfile get() {
        if (instance == null) {
            instance = new PlayerStyleProfile();
            instance.load();
        }
        return instance;
    }

    // 0 = purely economic in recent play, 1 = purely combat-focused, 0.5 = no history / balanced.
    public float getAggression() {
        return aggression;
    }

    public float getEconomyFocus() {
        return economy_focus;
    }

    // Feeds one tick's worth of elapsed time toward the next sample. Safe to call every animate()
    // tick - internally a no-op until SAMPLE_INTERVAL_SECONDS has accumulated. `subject` is whichever
    // Player this profile is tracking (normally the human opponent, from the AI's point of view).
    public void update(@NonNull Player subject, float t) {
        time_since_sample += t;
        if (time_since_sample < SAMPLE_INTERVAL_SECONDS)
            return;
        float elapsed = time_since_sample;
        time_since_sample = 0f;

        int units_killed = subject.getUnitsKilled();
        int units_lost = subject.getUnitsLost();
        int buildings_destroyed = subject.getBuildingsDestroyed();
        int buildings_lost = subject.getBuildingsLost();
        int harvested = subject.getTreeHarvested() + subject.getRockHarvested() + subject.getIronHarvested() + subject.getRubberHarvested();

        if (prev_units_killed < 0) {
            // First sample for this subject - just prime the snapshot, nothing to compute a rate
            // from yet.
            prev_units_killed = units_killed;
            prev_units_lost = units_lost;
            prev_buildings_destroyed = buildings_destroyed;
            prev_buildings_lost = buildings_lost;
            prev_harvested = harvested;
            return;
        }

        // "Combat activity" counts the player's own losses alongside kills/destructions dealt,
        // deliberately not just kills - a player who's aggressively engaging and losing units is
        // still playing an aggressive style, not an economic one.
        int combat_delta = Math.max(0, units_killed - prev_units_killed) + Math.max(0,
                units_lost - prev_units_lost) + Math.max(0, buildings_destroyed - prev_buildings_destroyed) + Math.max(
                        0, buildings_lost - prev_buildings_lost);
        int harvest_delta = Math.max(0, harvested - prev_harvested);

        prev_units_killed = units_killed;
        prev_units_lost = units_lost;
        prev_buildings_destroyed = buildings_destroyed;
        prev_buildings_lost = buildings_lost;
        prev_harvested = harvested;

        if (combat_delta == 0 && harvest_delta == 0)
            return; // nothing happened this window (e.g. game paused) - don't dilute the EMA with a
                                                                // meaningless neutral sample

        float combat_rate = combat_delta / elapsed;
        float harvest_rate = harvest_delta / elapsed;
        // Ratio rather than absolute rates, so this reads the same whether sampled from a slow or
        // fast game speed, or from a player who's simply been playing for a long time.
        float aggression_sample = combat_rate / (combat_rate + harvest_rate);

        aggression = aggression + SAMPLE_WEIGHT * (aggression_sample - aggression);
        economy_focus = economy_focus + SAMPLE_WEIGHT * ((1f - aggression_sample) - economy_focus);
        aggression = Math.clamp(aggression, 0f, 1f);
        economy_focus = Math.clamp(economy_focus, 0f, 1f);
        save();
    }

    private @org.jspecify.annotations.Nullable Path file() {
        Path dir = Renderer.getLocalInput() == null ? null : Renderer.getLocalInput().getGameDir(); // no game folder headless
        return dir == null ? null : dir.resolve(Globals.getPlayerStyleProfileFileName());
    }

    private void load() {
        Path file = file();
        if (file == null || !Files.exists(file)) // no game folder (headless) - keep the defaults
            return; // no history yet - keep the neutral defaults
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to read player style profile from " + file + "; using default.", e);
            return;
        }
        try {
            aggression = Math.clamp(
                    Float.parseFloat(props.getProperty("aggression", Float.toString(DEFAULT_AXIS_VALUE))), 0f, 1f);
            economy_focus = Math.clamp(
                    Float.parseFloat(props.getProperty("economy_focus", Float.toString(DEFAULT_AXIS_VALUE))), 0f,
                    1f);
        } catch (NumberFormatException e) {
            logger.log(Level.WARNING, "Invalid value in " + file + "; using defaults.", e);
            aggression = DEFAULT_AXIS_VALUE;
            economy_focus = DEFAULT_AXIS_VALUE;
        }
    }

    private void save() {
        Properties props = new Properties();
        props.setProperty("aggression", Float.toString(aggression));
        props.setProperty("economy_focus", Float.toString(economy_focus));
        Path file = file();
        if (file == null) // no game folder (headless)
            return;
        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, Instant.now().toString());
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to write player style profile to " + file, e);
        }
    }
}
