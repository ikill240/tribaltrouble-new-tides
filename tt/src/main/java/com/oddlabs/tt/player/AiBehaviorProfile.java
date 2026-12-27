package com.oddlabs.tt.player;

// Stage 2 of play-style-aware AI: a small, fixed set of named behavior profiles ("arms" in the
// bandit sense - see AiBehaviorBandit) that AdvancedAI can be nudged toward. Each is expressed
// purely as multipliers on knobs AdvancedAI already has (attack-stall timing, the warrior count
// required to break a stalemate), rather than new mechanics, so choosing a profile can't put the
// AI into an untested code path - only change how aggressively it uses paths that already exist
// and are already tuned per-difficulty.
public enum AiBehaviorProfile {
    // Control arm: no change from whatever Stage 1's style-based adjustment already produces.
    // Always in the running so the bandit has a safe baseline to compare the others against.
    BALANCED(1.0f, 1.0f),
    // Attacks sooner off a smaller idle army - a rush/pressure posture.
    AGGRESSIVE(0.6f, 0.6f),
    // Waits for a substantially bigger army before committing - a boom/turtle posture.
    ECONOMIC(1.5f, 1.5f),
    // Frequent small commitments rather than one big army - harasses instead of trading evenly.
    HARASSER(0.75f, 0.4f);

    // Multiplies AdvancedAI.getStyleAdjustedStallSeconds()'s result - lower means attacking sooner.
    private final float stall_multiplier;
    // Multiplies AdvancedAI.MIN_WARRIORS_FOR_STALL_ATTACK - lower means willing to commit smaller
    // forces once stalled.
    private final float min_warriors_multiplier;

    AiBehaviorProfile(float stall_multiplier, float min_warriors_multiplier) {
        this.stall_multiplier = stall_multiplier;
        this.min_warriors_multiplier = min_warriors_multiplier;
    }

    public float getStallMultiplier() {
        return stall_multiplier;
    }

    public float getMinWarriorsMultiplier() {
        return min_warriors_multiplier;
    }
}
