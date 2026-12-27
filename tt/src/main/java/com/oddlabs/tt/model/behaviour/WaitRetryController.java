package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules: a worker whose way to a building is blocked (a crowd, a wall, a unit standing in a gap) waits a
 * moment and then the order under it tries again - another path, or the same one once it has cleared - instead of
 * the order being dropped and the peon left standing idle. Pushed on top of the order; pops itself when the wait is
 * over, so the order's decide() runs again. patient peons
 */
public final class WaitRetryController extends Controller {
    private final @NonNull Unit unit;
    private final @NonNull Behaviour wait;
    private float remaining;

    public WaitRetryController(@NonNull Unit unit, float seconds) {
        super(0);
        this.unit = unit;
        this.remaining = seconds;
        this.wait = new Behaviour() {
            @Override
            public @NonNull State animate(float t) {
                unit.switchToIdleAnimation();
                remaining -= t;
                return remaining > 0 ? State.INTERRUPTIBLE : State.DONE;
            }

            @Override
            public boolean isBlocking() {
                return true;
            }

            @Override
            public void forceInterrupted() {
            }
        };
    }

    /** True when patient retrying applies (the Extended rules); the classic rules give up as they always did. */
    public static boolean applies(@NonNull Unit unit) {
        return unit.getOwner().getWorld().isExtended();
    }

    /** A short wait, staggered by position so a crowd doesn't retry all at once (no random draws: deterministic). */
    public static float delay(@NonNull Unit unit) {
        return 1.5f + ((unit.getGridX() * 7 + unit.getGridY() * 3) & 7) * 0.25f;
    }

    @Override
    public void decide() {
        if (remaining <= 0)
            unit.popController();
        else
            unit.setBehaviour(wait);
    }
}
