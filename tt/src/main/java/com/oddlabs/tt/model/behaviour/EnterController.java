package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.MountUnitContainer;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.ShipProxy;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitSupplyContainer;
import com.oddlabs.tt.model.weapon.ThrowingFactory;
import com.oddlabs.tt.model.weapon.ThrowingWeapon;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public final class EnterController extends Controller {
    private final @NonNull Building building;
    private final @NonNull Unit unit;
    // Stuck while walking to the building (e.g. peons queuing at the side of the Quarters nearest them): re-route up
    // to this many times - a fresh path can lead round to a free side - before letting the stuck check cancel the order.
    // Before this, the stuck check cancelled the order on the first stall, leaving peons standing at the door.
    private static final int MAX_STUCK_REROUTES = 3;
    private int stuck_reroutes;

    public EnterController(@NonNull Unit unit, @NonNull Building building) {
        super(1);
        this.unit = unit;
        this.building = building.getEntrance();
    }

    // Finds the nearest OTHER building of the exact same template as `full_tower`, owned by the
    // same player OR an ally (matches Unit.canEnter()'s own ally-towers relaxation - see that
    // method's comment for why this is scoped to towers specifically), that still has room for
    // `unit` - used when a unit's ordered tower is already occupied, so an overflow unit from a
    // multi-unit "mount this tower" order doesn't just give up in place; it looks for the next-
    // nearest tower of the same type instead, across the unit owner's own AND allied towers.
    // Deliberately scoped to towers specifically (MountUnitContainer, capacity 1) rather than every
    // building type EnterController handles - a Quarters/Armory being "full" (of a different,
    // incompatible meaning for those container types) should keep the existing give-up behavior
    // unchanged.
    private static @Nullable Building findNearestAvailableTower(@NonNull Unit unit, @NonNull Building full_tower) {
        Building nearest = null;
        float nearest_dist2 = Float.MAX_VALUE;
        // Scans every player in the world, not just unit.getOwner(), so allied towers are
        // considered too - see the class comment above.
        for (Player player : unit.getWorld().getPlayers()) {
            if (player != unit.getOwner() && unit.getOwner().isEnemy(player))
                continue; // only the unit's own player or an ally - never scan an enemy's towers
            for (Selectable<?> s : player.getUnits().getSet()) {
                if (s.isDead() || !(s instanceof Building candidate) || candidate == full_tower)
                    continue;
                if (candidate.getTemplate().getTemplateID() != full_tower.getTemplate().getTemplateID())
                    continue;
                if (!(candidate.getUnitContainer() instanceof MountUnitContainer)
                        || !candidate.getUnitContainer().canEnter(unit))
                    continue;
                float dx = candidate.getPositionX() - unit.getPositionX();
                float dy = candidate.getPositionY() - unit.getPositionY();
                float dist2 = dx * dx + dy * dy;
                if (dist2 < nearest_dist2) {
                    nearest_dist2 = dist2;
                    nearest = candidate;
                }
            }
        }
        return nearest;
    }

    private int waits;

    @Override
    public void decide() {
        if (building.isDead()) {
            unit.popController();
        } else if (unit.isCloseEnough(0f, building) || near()) {
            if (building.getUnitContainer() != null && building.getUnitContainer().canEnter(unit)) {
                UnitSupplyContainer unitSupply = unit.getSupplyContainer();
                int numSupply = (unitSupply != null) ? unitSupply.getNumSupplies() : 0;
                if (building.getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)) {
                    if (unit.getAbilities().hasAbilities(Abilities.HARVEST) && numSupply > 0) {
                        Class type = unitSupply.getSupplyType();
                        com.oddlabs.tt.model.SupplyContainer store = building.getSupplyContainer(type); // a building that doesn't store this kind keeps the load with the peon
                        if (store != null) {
                            store.increaseSupply(numSupply);
                            unitSupply.increaseSupply(-numSupply, type);
                        }
                    }
                    if (unit.getWeaponFactory() instanceof ThrowingFactory
                            || unit.getWeaponFactory() instanceof com.oddlabs.tt.model.weapon.MeleeFactory) { // a melee warrior hands its weapon back too
                        Class<? extends ThrowingWeapon> type = unit.getWeaponFactory().getType();
                        com.oddlabs.tt.model.SupplyContainer weapons = building.getSupplyContainer(type); // the race units' weapons have no rack of their own
                        if (weapons != null)
                            weapons.increaseSupply(1);
                    }
                }
                building.getUnitContainer().enter(unit);
            } else if (unit.getOwner().usesReferenceCommandRules()) {
                // Expert/Ultra/Fable units: the reference rule - can't get in, give up. Those AIs were written
                // against it and manage their own garrisons; the eject-and-redirect handling below moved their
                // units into towers they never chose (or out of ones they did), leaving units idle and the AI's
                // bookkeeping out of step. See Player.usesReferenceCommandRules().
                unit.popController();
            } else if (building.getUnitContainer() instanceof MountUnitContainer mount_container
                    && mount_container.isSupplyFull()
                    && unit.getAbilities().hasAbilities(Abilities.THROW)) {
                        // This specific tower is full, but the arriving unit is otherwise eligible to mount
                        // it (has THROW - canEnter()'s only other condition). This branch is reached both
                        // by a direct right-click on this exact tower AND by a unit an AI dispatched to
                        // what WAS an empty tower that became occupied by the time it actually walked here
                        // - there is no way to distinguish those two cases at this level (both are just "a
                        // unit was ordered to walk to and enter this building"), so the same rule has to
                        // serve both. Earlier this only protected a MOUNTED unit that was recently given a
                        // direct player order, and gave up entirely (rather than looking elsewhere) when
                        // that protection applied - two real bugs: the protection window expiring meant
                        // the AI would later boot a good, deliberately-placed unit for a worse one with no
                        // check at all, and giving up outright (instead of falling through to look for a
                        // different tower, exactly like the branch below does) meant a unit could stop
                        // finding anywhere to go the instant one specific tower filled up. Now always
                        // compares strength (by max HP, the same "toughness" proxy Player.unitToughness()
                        // uses elsewhere) with no time-limited exception: replace only if the arriving unit
                        // is actually stronger, and otherwise fall through to the exact same nearest-
                        // available-tower search the branch below uses - so this tower filling up never
                        // strands a unit that has nowhere else it could reasonably go, and an existing
                        // deliberately-placed occupant is never downgraded once, whether that check happens
                        // seconds or minutes after it was placed.
                        Unit mounted = mount_container.getUnit();
                        // Never eject a unit that belongs to an Expert/Ultra/Fable player - that AI placed it there and
                        // doesn't expect anyone else to remove it (the arriving unit is redirected instead).
                        boolean arriving_is_stronger = mounted != null
                                && !mounted.getOwner().usesReferenceCommandRules()
                                && unit.getTemplate().getMaxHitPoints() > mounted.getTemplate().getMaxHitPoints();
                        if (arriving_is_stronger) {
                            mount_container.exit();
                            building.getUnitContainer().enter(unit);
                        } else {
                            Building next_tower = findNearestAvailableTower(unit, building);
                            if (next_tower != null) {
                                unit.swapController(new EnterController(unit, next_tower));
                            } else {
                                unit.popController();
                            }
                        }
                    } else if (building.getUnitContainer() instanceof MountUnitContainer
                            && building.getTemplate().getTemplateID() == Race.BUILDING_TOWER) {
                                // Reached when this tower isn't full but the arriving unit still can't enter it
                                // (lacks THROW) - look for a different tower of the same type this unit CAN use,
                                // same as the fallback above.
                                Building next_tower = findNearestAvailableTower(unit, building);
                                if (next_tower != null) {
                                    unit.swapController(new EnterController(unit, next_tower));
                                } else {
                                    unit.popController();
                                }
                            } else {
                                unit.popController();
                            }
        } else {
            if (shouldGiveUp(0)) {
                // blocked on the way in: wait and try again (New Tides: not for ever, for a ship that has sailed or a door nobody gets to)
                if (WaitRetryController.applies(unit) && !(unit.getOwner().getWorld().isExtended()
                        && ++waits > (building instanceof Ship || building instanceof ShipProxy ? 3 : 12))) {
                    resetGiveUpCounters();
                    unit.pushController(new WaitRetryController(unit, WaitRetryController.delay(unit)));
                } else
                    unit.popController();
            } else
                unit.setBehaviour(new WalkBehaviour(unit, building, building.getInteractDistance(), false));
        }
    }

    /**
     * Extended rules, checked every half second on the way: the tower this unit is walking to has been manned by
     * another (who would stay) - turn now for the nearest tower still empty, instead of walking all the way there
     * first.
     */
    public void towerTaken() {
        if (building.isDead() || !(building.getUnitContainer() instanceof MountUnitContainer mount)
                || !mount.isSupplyFull() || unit.isMounted() || !unit.getAbilities().hasAbilities(Abilities.THROW)
                || unit.getOwner().usesReferenceCommandRules()
                || building.getTemplate().getTemplateID() != Race.BUILDING_TOWER)
            return;
        Unit mounted = mount.getUnit();
        if (mounted == unit)
            return;
        if (mounted != null && !mounted.getOwner().usesReferenceCommandRules()
                && unit.getTemplate().getMaxHitPoints() > mounted.getTemplate().getMaxHitPoints())
            return; // a stronger unit still takes the tower over when it gets there
        Building next_tower = findNearestAvailableTower(unit, building);
        if (next_tower != null)
            unit.swapController(new EnterController(unit, next_tower));
        else
            unit.popController();
    }

    /** Extended rules: close enough a little way out from the building. */
    private boolean near() {
        float d = building.getInteractDistance();
        return d > 0f && unit.isCloseEnough(d, building);
    }

    @Override
    public boolean onStuck() {
        if (building.isDead() || ++stuck_reroutes > MAX_STUCK_REROUTES)
            return false; // give up: the stuck check cancels the order
        unit.setBehaviour(new WalkBehaviour(unit, building, building.getInteractDistance(), false));
        return true;
    }
}
