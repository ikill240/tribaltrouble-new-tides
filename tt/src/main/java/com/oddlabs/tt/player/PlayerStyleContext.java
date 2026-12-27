package com.oddlabs.tt.player;

import org.jspecify.annotations.NonNull;

// A contextual bandit needs a small, discrete set of contexts to key its statistics on - a
// continuous aggression value in [0, 1] would mean every match is (almost) a brand new context with
// no accumulated statistics to learn from. Three buckets is deliberately coarse: enough to
// distinguish "plays aggressively" from "plays economically" from "no strong lean / not enough
// history yet", without fragmenting the limited number of matches any one player will contribute
// across too many contexts to ever build up meaningful statistics in each.
public enum PlayerStyleContext {
    LOW_AGGRESSION,
    MEDIUM_AGGRESSION,
    HIGH_AGGRESSION;

    private static final float LOW_CEILING = 0.4f;
    private static final float HIGH_FLOOR = 0.6f;

    public static @NonNull PlayerStyleContext fromAggression(float aggression) {
        if (aggression < LOW_CEILING)
            return LOW_AGGRESSION;
        if (aggression > HIGH_FLOOR)
            return HIGH_AGGRESSION;
        return MEDIUM_AGGRESSION; // covers both "genuinely balanced" and "no history yet (0.5)"
    }
}
