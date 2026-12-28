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
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

// Stage 2 of play-style-aware AI: a classic epsilon-greedy contextual bandit. The "context" is which
// PlayerStyleContext bucket the human opponent currently falls into (see PlayerStyleProfile +
// PlayerStyleContext); the "arms" are the fixed set of AiBehaviorProfile postures. Over many
// matches, this learns which posture tends to win against players in each style bucket, without
// needing a training pipeline, labeled data, or anything beyond the match's own win/loss result -
// the exploration/exploitation trade-off epsilon-greedy provides is what makes a bandit the right
// tool here rather than just "always pick whatever won last time" (which would get stuck on the
// first arm that happens to win once, including by luck).
//
// This is still not a trained model in the deep-learning sense - no gradients, no features beyond
// one discrete context - but it is genuinely learning (accumulating and acting on statistics across
// matches), which distinguishes it from AdaptiveAIProfile's fixed-formula EMA rebalancer. It is the
// natural extension point if a real model is added later: the context could become a feature vector
// instead of one enum, and arm selection could become an argmax over a learned value function
// instead of a lookup table - the calling convention (selectArm(context) / recordOutcome(context,
// arm, reward)) wouldn't need to change.
public final class AiBehaviorBandit {
    private static final Logger logger = Logger.getLogger(AiBehaviorBandit.class.getName());

    // Chance of picking a uniformly random arm instead of the current best-known one for this
    // context, so the bandit keeps sampling arms it hasn't settled on yet rather than permanently
    // committing to whichever happened to win first.
    private static final float EPSILON = 0.2f;
    // Optimistic initial value for an arm with zero recorded matches in a context: higher than any
    // real win-rate can average out to be, so every arm gets tried at least once per context before
    // exploitation kicks in, on top of epsilon's ongoing exploration.
    private static final float OPTIMISTIC_INITIAL_VALUE = 1.0f;

    private static @org.jspecify.annotations.Nullable AiBehaviorBandit instance;

    private final @NonNull Random random = new Random();
    // Keyed by "<context>.<arm>" -> running match count and average reward (1.0 = AI won that
    // match, 0.0 = AI lost). Flat maps rather than a 2D structure since (context, arm) pairs are a
    // small, fixed, known set - a properties file with composite keys is simplest to read/write/
    // hand-inspect.
    private final java.util.Map<@NonNull String, Integer> counts = new java.util.LinkedHashMap<>();
    private final java.util.Map<@NonNull String, Float> averages = new java.util.LinkedHashMap<>();

    private AiBehaviorBandit() {
    }

    public static synchronized @NonNull AiBehaviorBandit get() {
        if (instance == null) {
            instance = new AiBehaviorBandit();
            instance.load();
        }
        return instance;
    }

    // Picks a behavior profile for the given context: with probability EPSILON, a uniformly random
    // arm (exploration); otherwise the arm with the highest running average reward recorded so far
    // for this context, with ties (including "never tried" arms, which all share
    // OPTIMISTIC_INITIAL_VALUE) broken by enum order (exploitation).
    public @NonNull AiBehaviorProfile selectArm(@NonNull PlayerStyleContext context) {
        return selectArm(context, -1);
    }

    /**
     * As above, for an AI starting at the given difficulty: what was learned at that difficulty first (from this
     * computer's games, on top of the trained prior shipped with the game), the difficulty-blind statistics when that
     * difficulty has none yet.
     */
    public @NonNull AiBehaviorProfile selectArm(@NonNull PlayerStyleContext context, int difficulty) {
        AiBehaviorProfile[] arms = AiBehaviorProfile.values();
        if (forced_arm != null)
            return forced_arm;
        if (random.nextFloat() < EPSILON)
            return arms[random.nextInt(arms.length)];
        boolean tiered = false;
        for (AiBehaviorProfile a : arms)
            tiered |= counts.containsKey(key(context, difficulty, a));
        int d = tiered ? difficulty : -1;
        AiBehaviorProfile best = arms[0];
        float best_value = averageFor(context, d, best);
        for (int i = 1; i < arms.length; i++) {
            float value = averageFor(context, d, arms[i]);
            if (value > best_value) {
                best = arms[i];
                best_value = value;
            }
        }
        return best;
    }

    // Feeds one match's outcome back in - call once per match, from the same context and arm that
    // selectArm() returned for it. reward is 1.0 for a win, 0.0 for a loss; incremental running mean
    // rather than a stored history, since only the average is ever needed.
    public void recordOutcome(@NonNull PlayerStyleContext context, @NonNull AiBehaviorProfile arm, float reward) {
        recordOutcome(context, -1, arm, reward);
    }

    /** A game's result, kept both for the AI's starting difficulty and difficulty-blind. */
    public void recordOutcome(@NonNull PlayerStyleContext context, int difficulty, @NonNull AiBehaviorProfile arm,
            float reward) {
        record(key(context, -1, arm), reward, 0f);
        if (difficulty >= 0)
            record(key(context, difficulty, arm), reward, MIN_STEP[Math.clamp(difficulty, 0, MIN_STEP.length - 1)]);
        save();
    }

    /**
     * The least a game moves an average kept for a difficulty: recent games count for more at the higher ones, so a
     * player's change of style is picked up sooner (it learns faster).
     */
    private static final float[] MIN_STEP = {0.05f, 0.1f, 0.15f, 0.25f};

    private void record(@NonNull String key, float reward, float min_step) {
        int count = counts.getOrDefault(key, 0) + 1;
        float previous_average = averages.getOrDefault(key, OPTIMISTIC_INITIAL_VALUE);
        float new_average = previous_average + (reward - previous_average) * Math.max(1f / count, min_step);
        counts.put(key, count);
        averages.put(key, new_average);
    }

    private float averageFor(@NonNull PlayerStyleContext context, int difficulty, @NonNull AiBehaviorProfile arm) {
        return averages.getOrDefault(key(context, difficulty, arm), OPTIMISTIC_INITIAL_VALUE);
    }

    private static @NonNull String key(@NonNull PlayerStyleContext context, int difficulty,
            @NonNull AiBehaviorProfile arm) {
        return context.name() + (difficulty >= 0 ? ".d" + difficulty : "") + "." + arm.name();
    }

    // ---- training (headless): an arm forced for a game, and the statistics written out as the shipped prior
    private static @org.jspecify.annotations.Nullable AiBehaviorProfile forced_arm;
    /** A prior's games count as at most this many each, so a player's own games soon outweigh it. */
    private static final int PRIOR_WEIGHT = 6;
    private static final String PRIOR = "/com/oddlabs/tt/player/adaptive_prior.properties";

    public static void forceArm(@org.jspecify.annotations.Nullable AiBehaviorProfile arm) {
        forced_arm = arm;
    }

    /** Starts the statistics over (training). */
    public void clear() {
        counts.clear();
        averages.clear();
    }

    public void exportTo(@NonNull Path path) throws IOException {
        Properties props = new Properties();
        for (var e : counts.entrySet())
            props.setProperty(e.getKey() + ".count", Integer.toString(e.getValue()));
        for (var e : averages.entrySet())
            props.setProperty(e.getKey() + ".average", Float.toString(e.getValue()));
        try (OutputStream out = Files.newOutputStream(path)) {
            props.store(out, "trained headless (AIMatchRunner --train-adaptive)");
        }
    }

    /** The trained prior shipped with the game: what the AI starts from before this computer's own games. */
    private void loadPrior() {
        Properties props = new Properties();
        try (InputStream in = AiBehaviorBandit.class.getResourceAsStream(PRIOR)) {
            if (in == null)
                return;
            props.load(in);
        } catch (IOException | RuntimeException e) {
            return;
        }
        for (String name : props.stringPropertyNames()) {
            if (!name.endsWith(".count"))
                continue;
            String key = name.substring(0, name.length() - ".count".length());
            String avg = props.getProperty(key + ".average");
            if (avg == null)
                continue;
            try {
                counts.put(key, Math.min(PRIOR_WEIGHT, Integer.parseInt(props.getProperty(name).trim())));
                averages.put(key, Float.parseFloat(avg.trim()));
            } catch (NumberFormatException e) {
                // skip
            }
        }
    }

    private @org.jspecify.annotations.Nullable Path file() {
        return (Renderer.getLocalInput() == null
                || Renderer.getLocalInput().getGameDir() == null ? null : Renderer.getLocalInput().getGameDir().resolve(
                        Globals.getAiBehaviorBanditFileName())) /*changed (training): no game folder headless*/;
    }

    private void load() {
        loadPrior();
        Path file = file();
        if (file == null) // headless, no game folder
            return;
        if (!Files.exists(file))
            return; // no history yet - every (context, arm) starts at the optimistic default
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to read AI behavior bandit stats from " + file + "; starting fresh.",
                    e);
            return;
        }
        for (PlayerStyleContext context : PlayerStyleContext.values())
            for (int d = -1; d <= AdvancedAI.DIFFICULTY_INSANE; d++) // per difficulty too
                for (AiBehaviorProfile arm : AiBehaviorProfile.values()) {
                    String key = key(context, d, arm);
                    String count_str = props.getProperty(key + ".count");
                    String average_str = props.getProperty(key + ".average");
                    if (count_str == null || average_str == null)
                        continue; // never recorded - keep the optimistic default
                    try {
                        counts.put(key, Integer.parseInt(count_str));
                        averages.put(key, Float.parseFloat(average_str));
                    } catch (NumberFormatException e) {
                        logger.log(Level.WARNING, "Invalid bandit stats for " + key + " in " + file + "; skipping.", e);
                    }
                }
    }

    private void save() {
        Properties props = new Properties();
        for (var entry : counts.entrySet()) {
            props.setProperty(entry.getKey() + ".count", Integer.toString(entry.getValue()));
        }
        for (var entry : averages.entrySet()) {
            props.setProperty(entry.getKey() + ".average", Float.toString(entry.getValue()));
        }
        Path file = file();
        if (file == null) // headless, no game folder
            return;
        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, Instant.now().toString());
        } catch (IOException e) {
            logger.log(Level.WARNING, "Failed to write AI behavior bandit stats to " + file, e);
        }
    }
}
