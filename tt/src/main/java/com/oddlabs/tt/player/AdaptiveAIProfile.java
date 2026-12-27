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

// Persisted, single-number estimate of how the human player has historically fared against the AI,
// used only by the "Adaptive AI difficulty" toggle (WorldParameters.isAdaptiveAiEnabled()) to seed a
// new adaptive AI's STARTING difficulty tier. This class deliberately does only that one job now -
// the richer, segmented (per race/map-size/difficulty) attack-pattern learning (first-attack timing,
// which building gets hit, attack force size, attack frequency) lives in the sibling class
// PlayerBehaviorProfile, which is what actually biases AdvancedAI's in-match behaviour. Splitting
// them keeps "one overall number that seeds a starting tier" and "many segmented behavioural stats"
// as two clearly separate concerns instead of one file doing both.
//
// This is a small heuristic rebalancer, not a trained model - there is no training pipeline, feature
// store, or labeled dataset anywhere in this codebase to learn from, so "adaptive" here means "seeded
// by the player's own win/loss history, then self-tuned live within a match" (see
// AdvancedAI.nodeAdaptiveDifficulty()), not literal machine learning. Calling it "AI" in the UI refers
// to the game's AI opponent, not to any ML technique used to adjust it.
//
// skill_rating lives on [0, 1]: 0 means the player has struggled even against Easy AI, 1 means they've
// been dominating Hard AI, 0.5 (the default, matching a player with no history yet) maps to Normal.
// Updated once per match, in the direction of the result, using a simple exponential-moving-average
// step (LEARNING_RATE) rather than a hard win/loss counter, so a single unusual match (e.g. an early
// disconnect, or a stomp against a much weaker/stronger opponent) can't swing the seed too far on its
// own, but a consistent trend still shifts it within a handful of games.
public final class AdaptiveAIProfile {
    private static final Logger logger = Logger.getLogger(AdaptiveAIProfile.class.getName());

    private static final float DEFAULT_SKILL_RATING = 0.5f;
    private static final float LEARNING_RATE = 0.15f;
    // Below this rating, adaptive AI seeds at Easy; above the upper bound, it seeds at Hard; in
    // between, Normal. Kept as named constants rather than a straight 1/3-2/3 split so the bands can be
    // retuned independently of the EMA step size above.
    private static final float EASY_SEED_CEILING = 0.35f;
    private static final float HARD_SEED_FLOOR = 0.65f;

    private static @org.jspecify.annotations.Nullable AdaptiveAIProfile instance;

    private float skill_rating = DEFAULT_SKILL_RATING;

    private AdaptiveAIProfile() {
    }

    // Lazily loaded singleton - there's exactly one human player per client, so one profile per
    // installation (per Steam account, via Globals' steamPrefixed()) is the right scope for this
    // single overall number. Segmented data lives in PlayerBehaviorProfile instead.
    public static synchronized @NonNull AdaptiveAIProfile get() {
        if (instance == null) {
            instance = new AdaptiveAIProfile();
            instance.load();
        }
        return instance;
    }

    // Restores skill_rating to its fresh-install default and immediately saves, so the reset
    // persists rather than reverting the next time the profile happens to reload - a human
    // pressing "reset" expects the seed to have genuinely forgotten their history, not just look
    // reset for the current session.
    public synchronized void reset() {
        skill_rating = DEFAULT_SKILL_RATING;
        for (int d = 0; d < 4; d++)
            tier_memory[d] = d;
        save();
    }

    public float getSkillRating() {
        return skill_rating;
    }

    // Starting difficulty index (AdvancedAI.DIFFICULTY_EASY/NORMAL/HARD) an adaptive AI should seed
    // from before its first live rebalance check. Returns a raw int (rather than importing
    // AdvancedAI's constants, which would create a circular reference back to this class once
    // AdvancedAI calls get()) - the values below match AdvancedAI.DIFFICULTY_EASY=0/NORMAL=1/HARD=2
    // exactly; a comment at that call site cross-references this one.
    public int getSeedDifficulty() {
        if (skill_rating < EASY_SEED_CEILING)
            return 0; // AdvancedAI.DIFFICULTY_EASY
        if (skill_rating > HARD_SEED_FLOOR)
            return 2; // AdvancedAI.DIFFICULTY_HARD
        return 1; // AdvancedAI.DIFFICULTY_NORMAL
    }

    // Called once per match (from GameOverTrigger) when at least one adaptive AI opponent took part.
    // player_won is from the human's perspective: true if the local player was the one left standing.
    // ---- the tier an adaptive AI needed (New Tides: 0-3 its own play at Easy..Insane, 4 the Expert's, 5 the Gauntlet's),
    // kept for each difficulty it can start at: the next game opens there. The higher the difficulty it started at,
    // the bigger the step each game takes - it learns faster.
    private static final float[] TIER_LEARNING = {0.4f, 0.5f, 0.65f, 0.8f};
    private static final int TOP_TIER = 5;
    /** Marks a packed set of opening tiers (the host's, shared with every computer of a multiplayer game). */
    public static final int PACKED = 1 << 20;
    private final float[] tier_memory = {0f, 1f, 2f, 3f};

    /** The tier an adaptive AI started at this difficulty opens the game at. */
    public int openingTier(int start) {
        int d = Math.clamp(start, 0, 3);
        return Math.clamp(Math.round(tier_memory[d]), d, TOP_TIER);
    }

    /** All four opening tiers in one number (PACKED set), for the world parameters of a multiplayer game. */
    public int packedOpeningTiers() {
        int packed = PACKED;
        for (int d = 0; d < 4; d++)
            packed |= openingTier(d) << (3 * d);
        return packed;
    }

    /** The opening tier for a start difficulty from a packed set, or -1 when the number isn't one. */
    public static int unpackOpeningTier(int packed, int start) {
        if ((packed & PACKED) == 0)
            return -1;
        int d = Math.clamp(start, 0, 3);
        return Math.clamp((packed >> (3 * d)) & 7, d, TOP_TIER);
    }

    /**
     * A game over: the highest tier the AI got to and whether it won. A win at a tier says a little less was enough; a
     * loss, that one more was needed.
     */
    public void recordTierNeeded(int start, int top_tier, boolean ai_won) {
        int d = Math.clamp(start, 0, 3);
        float needed = Math.clamp(ai_won ? top_tier - 0.5f : top_tier + 1f, d, TOP_TIER);
        tier_memory[d] += TIER_LEARNING[d] * (needed - tier_memory[d]);
        save();
    }

    public void recordMatchResult(boolean player_won) {
        if (player_won) {
            skill_rating += LEARNING_RATE * (1f - skill_rating);
        } else {
            skill_rating -= LEARNING_RATE * skill_rating;
        }
        skill_rating = Math.clamp(skill_rating, 0f, 1f);
        save();
    }

    private @org.jspecify.annotations.Nullable Path file() {
        return (Renderer.getLocalInput() == null
                || Renderer.getLocalInput().getGameDir() == null ? null : Renderer.getLocalInput().getGameDir().resolve(
                        Globals.getAdaptiveAiProfileFileName())) /*changed (training): no game folder headless*/;
    }

    private void load() {
        Path file = file();
        if (file == null) // headless, no game folder
            return;
        if (!Files.exists(file))
            return; // no history yet - keep the default rating
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to read adaptive AI profile from " + file + "; using default.", e);
            return;
        }
        try {
            skill_rating = Math.clamp(
                    Float.parseFloat(props.getProperty("skill_rating", Float.toString(DEFAULT_SKILL_RATING))), 0f,
                    1f);
        } catch (NumberFormatException e) {
            logger.log(Level.WARNING, "Invalid skill_rating in " + file + "; using default.", e);
            skill_rating = DEFAULT_SKILL_RATING;
        }
        for (int d = 0; d < 4; d++) {
            try {
                tier_memory[d] = Math.clamp(Float.parseFloat(props.getProperty("tier_memory." + d, Integer.toString(
                        d))), d, TOP_TIER);
            } catch (NumberFormatException e) {
                tier_memory[d] = d;
            }
        }
    }

    private void save() {
        Properties props = new Properties();
        props.setProperty("skill_rating", Float.toString(skill_rating));
        for (int d = 0; d < 4; d++)
            props.setProperty("tier_memory." + d, Float.toString(tier_memory[d]));
        Path file = file();
        if (file == null) // headless, no game folder
            return;
        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, Instant.now().toString());
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to write adaptive AI profile to " + file, e);
        }
    }
}
