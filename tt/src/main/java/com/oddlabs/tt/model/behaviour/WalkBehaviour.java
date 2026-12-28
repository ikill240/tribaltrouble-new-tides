package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.gui.ToolTipBox;
import com.oddlabs.tt.landscape.LandscapeTarget;
import com.oddlabs.tt.model.AttackScanFilter;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.Movable;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.PathTracker;
import com.oddlabs.tt.pathfinder.TargetTrackerAlgorithm;
import com.oddlabs.tt.pathfinder.TrackerAlgorithm;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public final class WalkBehaviour implements Behaviour {
    private static final float WAIT_RETRY_DELAY = 1f / 2f;
    private static final float MAX_WAIT_RETRY_DELAY = 5f;
    // Extended / free-form rules: a blocked walker looks again sooner, and asks an idle friend in its way to step
    // aside, instead of standing for up to five seconds.
    private static final float EXT_WAIT_RETRY_DELAY = 1f / 4f;
    private static final float EXT_MAX_WAIT_RETRY_DELAY = 1.5f;
    private static final int[][] ASIDE = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    // Lets a caller customize what happens when scan() finds an enemy mid-walk, instead of always
    // pushing the plain, unleashed HuntController - GuardController needs this so a chase
    // triggered by this scan still respects its leash (see LeashedHuntController), rather than
    // potentially being pulled arbitrarily far from wherever it's actually supposed to be
    // watching. Defaults to the original HuntController::new below for every other caller, so
    // this is purely additive - nothing about existing behavior changes unless a caller opts in.
    public interface HuntControllerFactory {
        @NonNull
        Controller create(@NonNull Unit unit, @NonNull Selectable<?> target);
    }

    private final @NonNull Unit unit;
    private final @NonNull TrackerAlgorithm tracker_algorithm;
    private final @NonNull AttackScanFilter scan_filter;
    private final boolean scan_attack;
    private final @NonNull HuntControllerFactory hunt_controller_factory;

    private @Nullable Movable blocking_movable;
    private int blocker_x;
    private int blocker_y;
    private float retry_delay_counter;
    private float retry_delay;

    private PathTracker.State state;
    private float blocked_time; // how long the walk has been held up, extended rules
    private int unstick_step; // what has been tried (0 nothing, 1 a new route, 2 the blocker moved)

    public WalkBehaviour(@NonNull Unit unit, @NonNull TrackerAlgorithm tracker_algorithm, boolean scan_attack) {
        this(unit, tracker_algorithm, scan_attack, HuntController::new);
    }

    // Overload taking an explicit HuntControllerFactory - see that interface's own comment for why
    // a caller would want one.
    public WalkBehaviour(@NonNull Unit unit, @NonNull TrackerAlgorithm tracker_algorithm, boolean scan_attack,
            @NonNull HuntControllerFactory hunt_controller_factory) {
        this.unit = unit;
        this.tracker_algorithm = tracker_algorithm;
        this.scan_attack = scan_attack;
        this.hunt_controller_factory = hunt_controller_factory;
        scan_filter = new AttackScanFilter(unit.getOwner(), AttackScanFilter.UNIT_RANGE);
        retry_delay = extendedRules() ? EXT_WAIT_RETRY_DELAY : WAIT_RETRY_DELAY;
        unit.getTracker().setTarget(tracker_algorithm);
    }

    public WalkBehaviour(@NonNull Unit unit, @NonNull Target t, float range, boolean scan_attack) {
        this(unit, new TargetTrackerAlgorithm(unit.getUnitGrid(), range, t), scan_attack);
    }

    // Overload taking an explicit HuntControllerFactory - see that interface's own comment for why
    // a caller would want one.
    public WalkBehaviour(@NonNull Unit unit, @NonNull Target t, float range, boolean scan_attack,
            @NonNull HuntControllerFactory hunt_controller_factory) {
        this(unit, new TargetTrackerAlgorithm(unit.getUnitGrid(), range, t), scan_attack, hunt_controller_factory);
    }

    @Override
    public boolean isBlocking() {
        return state == PathTracker.State.BLOCKED;
    }

    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) {
        tool_tip_box.append("WalkBehaviour: state=");
        tool_tip_box.append(state.toString());
        tool_tip_box.append(" | retry_delay=");
        tool_tip_box.append((long) retry_delay);
        tool_tip_box.append("(");
        tool_tip_box.append((long) retry_delay);
        tool_tip_box.append("s)");
        unit.getTracker().appendToolTip(tool_tip_box);
    }

    private void switchToMoving() {
        unit.switchAnimation(unit.getMetersPerSecond() * unit.hillPace(), Unit.Animation.MOVING);
    }

    @Override
    public @NonNull State animate(float t) {
        if (state == PathTracker.State.BLOCKED || state == PathTracker.State.SOFTBLOCKED)
            blocked_time += t;
        retry_delay_counter -= t;
        boolean blocker_moved = blocking_movable != null && (blocking_movable.getGridX() != blocker_x
                || blocking_movable.getGridY() != blocker_y);
        if (retry_delay_counter > 0 && !blocker_moved) {
            return State.INTERRUPTIBLE;
        }
        retry_delay_counter = 0;
        blocking_movable = null;
        PathTracker tracker = unit.getTracker();
        state = tracker.animate(unit.getMetersPerSecond() * unit.hillPace() * t);
        return switch (state) {
            case OK -> {
                blocked_time = 0;
                unstick_step = 0;
                switchToMoving();
                yield State.UNINTERRUPTIBLE;
            }
            case OK_INTERRUPTIBLE -> {
                blocked_time = 0;
                unstick_step = 0;
                retry_delay = extendedRules() ? EXT_WAIT_RETRY_DELAY : WAIT_RETRY_DELAY;
                switchToMoving();
                scan();
                yield State.INTERRUPTIBLE;
            }
            case DONE -> State.DONE;
            case BLOCKED, SOFTBLOCKED -> {
                Occupant blocker = tracker.getBlocker();
                if (blocker instanceof Movable movable) {
                    blocking_movable = movable;
                    if (!blocking_movable.isDead()) {
                        blocking_movable.markBlocking();
                        blocker_x = blocking_movable.getGridX();
                        blocker_y = blocking_movable.getGridY();
                    } else {
                        blocking_movable = null;
                    }
                }
                if (blocking_movable instanceof Unit friend && extendedRules())
                    askToStepAside(friend, blocked_time > 1.5f); // busy friends too, after a while
                if (unstick_enabled && extendedRules())
                    unstick(tracker);
                scan();
                retry_delay = Math.min(2 * retry_delay,
                        extendedRules() ? EXT_MAX_WAIT_RETRY_DELAY : MAX_WAIT_RETRY_DELAY);
                yield doRetry();
            }
        };
    }

    /** The probes switch the re-routing of held-up walks off to measure what it costs. */
    public static boolean unstick_enabled = true;

    private boolean extendedRules() {
        var world = unit.getOwner().getWorld();
        return world.isExtended() || world.isFreeForm();
    }

    /**
     * Extended rules: an idle unit of ours standing in the way steps to a free cell next to it, to the side of our
     * way rather than ahead of us.
     */
    private void askToStepAside(@NonNull Unit friend, boolean insist) {
        if (friend.isDead() || friend.isMoving() || friend.getOwner().isEnemy(unit.getOwner()))
            return;
        boolean ours = friend.getOwner() == unit.getOwner();
        var c = friend.getCurrentController();
        // idle friends always; after a while also those standing guard or waiting (ours or an ally's) - never one
        // fighting, building or gathering
        boolean idle = c instanceof IdleController;
        boolean standing = c instanceof GuardController || c instanceof DefendController
                || c instanceof WaitRetryController
                || c instanceof PatrolController;
        if (!(idle && (ours || insist)) && !(insist && standing))
            return;
        var grid = unit.getUnitGrid();
        int size = grid.getGridSize();
        float dx = unit.getDirectionX(), dy = unit.getDirectionY();
        int best = -1;
        float best_score = Float.MAX_VALUE;
        for (int i = 0; i < ASIDE.length; i++) {
            int x = friend.getGridX() + ASIDE[i][0], y = friend.getGridY() + ASIDE[i][1];
            if (x < 1 || y < 1 || x >= size - 1 || y >= size - 1 || grid.isGridOccupied(x, y) || grid.getRegion(x,
                    y) == null)
                continue;
            if (x == unit.getGridX() && y == unit.getGridY())
                continue;
            float ahead = ASIDE[i][0] * dx + ASIDE[i][1] * dy; // along our way: worst when straight ahead
            float score = Math.abs(ahead) + (ahead > 0 ? 1f : 0f) + (i >= 4 ? .1f : 0f);
            if (score < best_score) {
                best_score = score;
                best = i;
            }
        }
        if (best < 0) {
            if (insist && idle && ours && unit.getOwner().getWorld().isExtended()) {
                // no room to step aside: they change places
                friend.pushController(new WalkController(friend, new LandscapeTarget(unit.getGridX(), unit.getGridY()),
                        false));
            }
            return;
        }
        friend.pushController(new WalkController(friend, new com.oddlabs.tt.landscape.LandscapeTarget(
                friend.getGridX() + ASIDE[best][0], friend.getGridY() + ASIDE[best][1]), false));
    }

    /**
     * Extended rules: a walk held up for long is helped along - after 2.5 s a new route is worked out around what is
     * in the way now (units and buildings that weren't there when the way was planned), after 6 s again, and the
     * time starts over.
     */
    private void unstick(@NonNull PathTracker tracker) {
        if (unstick_step == 0 && blocked_time > 2.5f || unstick_step == 1 && blocked_time > 6f) {
            unstick_step++;
            tracker.setTarget(tracker_algorithm);
            retry_delay = EXT_WAIT_RETRY_DELAY;
        } else if (unstick_step >= 2 && blocked_time > 10f) {
            unstick_step = 0;
            blocked_time = 0;
        }
    }

    private void scan() {
        if (scan_attack) {
            unit.scanVicinity(scan_filter);
            Selectable<?> s = scan_filter.removeTarget();
            if (s != null) {
                unit.getCurrentController().resetGiveUpCounters();
                unit.pushController(hunt_controller_factory.create(unit, s));
            }
        }
    }

    /*    public final void moveNextAnimate() {
            retry_delay_counter = 0f;
        }
    */
    private @NonNull State doRetry() {
        retry_delay_counter = retry_delay;
        unit.switchToIdleAnimation();
        return State.INTERRUPTIBLE;
    }

    @Override
    public void forceInterrupted() {
    }
}
