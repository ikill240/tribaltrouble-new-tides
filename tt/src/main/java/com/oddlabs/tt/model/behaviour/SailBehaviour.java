package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.gui.ToolTipBox;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.pathfinder.ShipTrajectory;
import com.oddlabs.tt.pathfinder.ShipTrajectoryPoint;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;

public final class SailBehaviour implements Behaviour {
    private static final float SHIP_SPEED = 0.45f;
    private ShipTrajectoryPoint next_pose = null;

    private final Ship ship;
    private final Target target;

    private int prev_target_x = 0;
    private int prev_target_y = 0;

    private ShipTrajectory trajectory = null;

    private boolean blocked = false;
    private float waited; // (New Tides) for another ship to get out of the way
    private int detours;
    private float since_plan;
    /** New Tides: what the sail alone gives, however few there are to row. */
    private static final float SAIL_SPEED = 3f;
    private static final float WAIT_FRIEND = 4f;
    private static final float WAIT_FOE = 8f;
    private boolean stuck = false;

    public SailBehaviour(Ship ship, Target t) {
        this.ship = ship;
        this.target = t;
    }

    public void replanIfNeeded() {
        boolean no_traj = (trajectory == null || !trajectory.exists());
        boolean ship_moved = (target instanceof Ship) && (prev_target_x != target.getGridX()
                || prev_target_y != target.getGridY());
        if (no_traj || ship_moved) {
            this.trajectory = new ShipTrajectory(ship, target);
            if (ship.getUnitGrid().open_country) {
                this.next_pose = null;
                this.since_plan = 0f;
            }
            this.prev_target_x = target.getGridX();
            this.prev_target_y = target.getGridY();
        }
    }

    public final boolean isBlocking() {
        return blocked;
    }

    public final boolean isStuck() {
        return stuck;
    }

    public final ShipTrajectory getTrajectory() {
        return trajectory;
    }

    public void appendToolTip(ToolTipBox tool_tip_box) {
        tool_tip_box.append("SailBehaviour: ");
        if (blocked) {
            tool_tip_box.append("BLOCKED");
        } else {
            tool_tip_box.append("MOVING");
        }
    }

    @Override
    public @NonNull State animate(float t) {
        if (ship.isDead()) {
            return State.DONE;
        }

        if (t == 0.0f) {
            return State.UNINTERRUPTIBLE;
        }

        boolean extended = ship.getOwner().getWorld().isExtended();
        since_plan += t;
        // (one who chases somebody doesn't plan anew with every step of his)
        if (!extended || trajectory == null || since_plan > 1f)
            replanIfNeeded();

        ship.setLayer(UnitGrid.SEA);

        if (trajectory == null || !trajectory.exists()) {
            ship.endTrip();
            return State.INTERRUPTIBLE;
        }

        int rowers = ship.getShipHR().countRowers() + 1;

        if (next_pose == null) {
            float speed = rowers * SHIP_SPEED * (ship.getShipHR().hasChieftain() ? 2 : 1);
            if (extended) // sail and oars
                speed = Math.max(SAIL_SPEED, speed) * 1f + .15f * ship.getOwner().getUpgradeLevel(
                        com.oddlabs.tt.model.ResearchContainer.SHIP_OARS);
            next_pose = trajectory.advance(speed * t);
        }

        if (trajectory.reachedGoal()) {
            ship.endTrip();
            return State.DONE;
        }

        ShipTrajectoryPoint fromPoint = new ShipTrajectoryPoint(ship);

        var grid = ship.getUnitGrid();
        if (fromPoint.distanceTo(next_pose) > 0.0001f) {
            var blockingShip = ShipTrajectory.checkShipsCollision(grid, ship, fromPoint, next_pose.moved(8));
            if (extended) {
                if (blockingShip != null) {
                    if (!passes(blockingShip, t))
                        return State.UNINTERRUPTIBLE;
                } else if (waited > 0f) {
                    waited -= .5f * t;
                    blocked = false;
                    if (waited <= 0f) {
                        waited = 0f;
                        detours = 0;
                    }
                }
            } else if (blockingShip != null) {
                // If it's an enemy ship, stand your ground and fight! Do not escape!
                // Otherwise if it's one of your own or an ally, let it pass.
                if (blockingShip.getOwner().getPlayerInfo().getTeam() == ship.getOwner().getPlayerInfo().getTeam()) {
                    stuck = true;
                    ship.reportStuck();
                }
                return State.INTERRUPTIBLE;
            }
            if (!extended && ShipTrajectory.checkLandCollision(grid, fromPoint, next_pose)) {
                stuck = true;
                ship.reportStuck();
                return State.INTERRUPTIBLE;
            }
        }

        ship.free();
        ship.setPosition(next_pose.positionX, next_pose.positionY);
        ship.setGridPosition(next_pose.gridX, next_pose.gridY);
        ship.setDirection(next_pose.directionX, next_pose.directionY);
        next_pose = null;
        ship.occupy();

        return State.UNINTERRUPTIBLE;
    }

    /**
     * New Tides: another ship is in the way. The trip used to end there and then, wherever that was. Now the ship
     * waits a moment, looks for a way round, and if the other one still doesn't move they slip past each other.
     */
    private boolean passes(@NonNull Ship other, float t) {
        blocked = true;
        waited += t;
        if (waited > .75f + 1.5f * detours && detours < 3) {
            detours++;
            ShipTrajectory round = new ShipTrajectory(ship, target, true);
            if (round.exists()) {
                trajectory = round;
                next_pose = null;
                return false;
            }
        }
        return waited > (ship.getOwner().isEnemy(other.getOwner()) ? WAIT_FOE : WAIT_FRIEND);
    }

    public final void forceInterrupted() {
    }
}
