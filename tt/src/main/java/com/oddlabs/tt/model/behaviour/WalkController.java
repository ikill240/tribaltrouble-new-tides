package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;

public final class WalkController extends Controller {
    private final @NonNull Unit unit;
    private final @NonNull Target target;
    private final boolean scan_attack;
    /** Extended / free-form rules: how many times a stuck walk has stepped aside and carried on. */
    private int nudges;
    private static final int MAX_NUDGES = 4;
    private static final int[][] SIDESTEPS = {{2, 0}, {0, 2}, {-2, 0}, {0, -2}, {2, 2}, {-2, 2}, {-2, -2}, {2, -2}};

    public WalkController(@NonNull Unit unit, @NonNull Target t, boolean scan_attack) {
        super(1);
        this.unit = unit;
        this.target = t;
        this.scan_attack = scan_attack;
    }

    @Override
    public void decide() {
        if (shouldGiveUp(0))
            unit.popController();
        else
            unit.setBehaviour(new WalkBehaviour(unit, target, 0f, scan_attack));
    }

    /**
     * Extended / free-form rules: a walk that hasn't got anywhere for a while (a crowd in a gap, a unit in the way)
     * steps aside to a free cell a couple of cells off and then carries on, instead of the order being dropped and
     * the unit left standing. Gives up after a few tries, as before. The original rules are unchanged.
     */
    @Override
    public boolean onStuck() {
        var world = unit.getOwner().getWorld();
        if (!world.isExtended() && !world.isFreeForm())
            return false;
        if (nudges >= MAX_NUDGES)
            return false;
        int[] step = SIDESTEPS[(nudges + unit.getGridX() + unit.getGridY()) & 7];
        nudges++;
        UnitGrid grid = unit.getUnitGrid();
        int x = Math.max(1, Math.min(grid.getGridSize() - 2, unit.getGridX() + step[0]));
        int y = Math.max(1, Math.min(grid.getGridSize() - 2, unit.getGridY() + step[1]));
        Target[] free = grid.findGridTargets(x, y, 1, true);
        if (free.length == 0 || free[0] == null)
            return false;
        resetGiveUpCounters();
        WalkController aside = new WalkController(unit, free[0], false);
        aside.nudges = MAX_NUDGES; // stepping aside never steps aside itself
        unit.pushController(aside);
        return true;
    }

    public boolean isAgressive() {
        return scan_attack;
    }

    public @NonNull Target getTarget() {
        return target;
    }
}
