package com.oddlabs.tt.model;

import com.oddlabs.tt.model.behaviour.AttackController;
import com.oddlabs.tt.model.behaviour.Controller;
import com.oddlabs.tt.model.behaviour.HuntController;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Extended rules: a warrior in a fight looks round every second. Hacking at a building (or a peon) while enemy warriors
 * close in, it turns on them; fighting a warrior, it switches to one it counters clearly better (Counters) that is no
 * further away. The best target: the counter factor first, then how dangerous it is (its damage per hit point left),
 * then the nearest, then grid order - the same on every computer. The Expert / Ultra / Fable AIs, which steer their
 * own units, are left alone.
 */
public final class CounterTargeting {
    private static final int RADIUS = 8; // grid cells (16 m) around the warrior: throwers attacking from range are seen too
    private static final float BETTER = .2f; // how much better a counter must be to switch from a warrior
    private static final float HOLD = 2.5f; // seconds a new target is kept before it is weighed again

    /** On in every game; the headless probes turn it off to compare. */
    public static boolean enabled = true;
    /** How many times a warrior switched targets (for the probes). */
    public static int switches;

    private CounterTargeting() {
    }

    /** Called about once a second for a warrior of an Extended game; true when it switched targets. */
    static boolean look(@NonNull Unit u) {
        if (!enabled || u.isDead() || u.isMounted() || !u.isWarrior() || u.getOwner().usesReferenceCommandRules())
            return false;
        Controller c = u.getCurrentController();
        Selectable<?> current;
        if (c instanceof HuntController h) {
            if (h.isOrdered() && !h.getTarget().isDead()) // the player said this building
                return false;
            current = h.getTarget();
        } else if (c instanceof AttackController a)
            current = a.getTarget();
        else
            return false;
        if (current == null || current.isDead() || current instanceof Ship)
            return false;
        Unit current_unit = current instanceof Unit cu ? cu : null;
        boolean soft = current_unit == null || !current_unit.isWarrior(); // a building, a peon
        if (!soft && u.retargetHold() > 0f)
            return false;
        Scan scan = new Scan(u);
        u.getUnitGrid().scan(scan, u.getGridX(), u.getGridY());
        Unit best = scan.best;
        if (best == null || best == current)
            return false;
        if (!soft) {
            float now = score(u, current_unit);
            if (scan.best_score < now + BETTER || dist2(u, best) > dist2(u, current_unit) + 4f)
                return false;
        }
        u.setRetargetHold(HOLD);
        switches++;
        u.swapController(new HuntController(u, best));
        return true;
    }

    private static float dist2(@NonNull Unit a, @NonNull Selectable<?> b) {
        float dx = a.getPositionX() - b.getPositionX(), dy = a.getPositionY() - b.getPositionY();
        return dx * dx + dy * dy;
    }

    /** How good a target t is for u: the counter factor, plus a little for how dangerous and how hurt it is. */
    static float score(@NonNull Unit u, @NonNull Unit t) {
        float f = Counters.factor(Counters.role(u), Counters.role(t));
        float hp = Math.max(1, t.getHitPoints());
        float danger = Math.min(1f, (t.isWarrior() ? 2f : .5f) / hp * 4f);
        return f + .15f * danger;
    }

    private static final class Scan implements ScanFilter {
        final @NonNull Unit me;
        @Nullable
        Unit best;
        float best_score = -1f;
        float best_d = Float.MAX_VALUE;

        Scan(@NonNull Unit me) {
            this.me = me;
        }

        @Override
        public int getMinRadius() {
            return 0;
        }

        @Override
        public int getMaxRadius() {
            return RADIUS;
        }

        @Override
        public boolean filter(int grid_x, int grid_y, Occupant occ) {
            if (!(occ instanceof Unit t) || t.isDead() || !t.isWarrior() || !me.getOwner().isEnemy(t.getOwner()))
                return false;
            float s = score(me, t);
            float d = dist2(me, t);
            if (s > best_score + 1e-4f || Math.abs(s - best_score) <= 1e-4f && d < best_d) {
                best_score = s;
                best_d = d;
                best = t;
            }
            return false;
        }
    }
}
