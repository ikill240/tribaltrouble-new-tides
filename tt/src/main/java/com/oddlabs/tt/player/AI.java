package com.oddlabs.tt.player;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.gui.BuildSpinner;
import com.oddlabs.tt.landscape.IslandInfo;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.model.RubberSupply;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.behaviour.DefendController;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.NullController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.WalkController;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public abstract class AI implements Animated {
    private static final float SLEEP_SECONDS = 2f;
    private static final float MIN_SLEEP_SECONDS = 5f;

    private final @NonNull Player owner;
    private int INDEX_IDLE_PEONS = -1;
    private int INDEX_IDLE_CHIEFTAINS = -1;
    private int INDEX_IDLE_WARRIORS = -1;
    private int INDEX_GATHER_TREE_PEONS = -1;
    private int INDEX_GATHER_ROCK_PEONS = -1;
    private int INDEX_GATHER_IRON_PEONS = -1;
    private int INDEX_GATHER_RUBBER_PEONS = -1;
    private int INDEX_ARMORY = -1;
    private int INDEX_QUARTERS = -1;
    //private int INDEX_SECONDQUARTERS;
    private int INDEX_TOWERS = -1;
    private int INDEX_SHIPS = -1;
    private int INDEX_CONSTRUCTION_SITES = -1;
    private int INDEX_PLACE_BUILDING_PEONS = -1;
    private int INDEX_DEFENDING_UNITS = -1;

    private Selectable<?>[][] lists;
    private boolean armory_under_construction = false;
    private boolean quarters_under_construction = false;
    //private boolean secondquarters_under_construction = false;
    private boolean tower_under_construction = false;
    private boolean ship_under_construction = false;
    private boolean found_island = true;
    private @Nullable IslandInfo init_island;
    private int init_contact_x = -1;
    private int init_contact_y = -1;
    private float sleep_time;

    // the AI's helpers, which run on game time (ExtendedAIPlan, ExtendedTactics)
    private final java.util.List<com.oddlabs.tt.animation.Animated> helpers = new java.util.ArrayList<>();

    /** Island Wars: the AI stops while the islander commands his tribe himself (Player.setAIAsleep). */
    public final void sleep() {
        // (the Expert, the Fable and the Gauntlet think in game time: put back where it was)
        thinks_in_game_time = owner.getWorld().getAnimationManagerGameTime().isRegistered(this);
        owner.getWorld().getAnimationManagerRealTime().removeAnimation(this);
        owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
        if (relay != null)
            relay.sleep();
        sleepHelpers();
    }

    private boolean thinks_in_game_time;

    public final void wake() {
        (thinks_in_game_time ? owner.getWorld().getAnimationManagerGameTime() : owner.getWorld().getAnimationManagerRealTime()).registerAnimation(
                this);
        if (relay != null)
            relay.wake();
        wakeHelpers();
    }

    /** A helper of this AI's own, run on game time from now on (and put to sleep with it). */
    protected final void addHelper(com.oddlabs.tt.animation.@NonNull Animated h) {
        helpers.add(h);
        owner.getWorld().getAnimationManagerGameTime().registerAnimation(h);
    }

    private void sleepHelpers() {
        for (com.oddlabs.tt.animation.Animated h : helpers)
            owner.getWorld().getAnimationManagerGameTime().removeAnimation(h);
    }

    private void wakeHelpers() {
        for (com.oddlabs.tt.animation.Animated h : helpers)
            owner.getWorld().getAnimationManagerGameTime().registerAnimation(h);
    }

    // ---- the relay (New Tides' adaptive AI and the Gauntlet): another AI's play takes over the tribe for a while, this
    // one standing by (it keeps being animated, to judge the game and take back or hand on). Decided from the game
    // alone, so the same on every computer of a lockstep game.
    private @Nullable AI relay;
    private final java.util.List<AI> relays = new java.util.ArrayList<>();

    /** The AI whose play is in charge now: this one, or the one it has handed its tribe to. */
    public final @NonNull AI brain() {
        return relay != null ? relay.brain() : this;
    }

    protected final @Nullable AI relay() {
        return relay;
    }

    /**
     * How strong a tribe is, for judging how a game goes: its fighting men by their weapons, its peons and chieftain,
     * and its buildings.
     */
    public static float tribePower(@NonNull Player p) {
        float total = 0f;
        for (Selectable<?> s : p.getUnits().getSet()) {
            if (s instanceof Unit u) {
                if (u.isDead())
                    continue;
                if (u.getAbilities().hasAbilities(Abilities.HARVEST))
                    total += 2f;
                else if (u.getAbilities().hasAbilities(Abilities.MAGIC))
                    total += 25f;
                else if (u.isWarrior())
                    total += warriorPower(u);
            } else if (s instanceof com.oddlabs.tt.model.Building b && !b.isDead()) {
                total += b.getAbilities().hasAbilities(Abilities.REPRODUCE) || b.getAbilities().hasAbilities(
                        Abilities.BUILD_ARMIES) ? 20f : 8f;
            }
        }
        return total;
    }

    private static float warriorPower(@NonNull Unit u) {
        float worth = AiVariety.worth(u);
        if (worth > 0f) {
            return (worth * 10f);   // (New Tides: by what the kind can do)
        }
        Class<?> w = u.getWeaponFactory().getType();
        if (w == com.oddlabs.tt.model.weapon.RockAxeWeapon.class
                || w == com.oddlabs.tt.model.weapon.RockSpearWeapon.class)
            return 5f;
        if (w == com.oddlabs.tt.model.weapon.RubberAxeWeapon.class
                || w == com.oddlabs.tt.model.weapon.RubberSpearWeapon.class)
            return 15f;
        return 10f; // iron, and the New Tides' warriors
    }

    /** The strongest enemy's power. */
    public static float strongestEnemyPower(@NonNull Player owner) {
        float enemy = 0f;
        for (Player p : owner.getWorld().getPlayers())
            if (owner.isEnemy(p) && p.isAlive())
                enemy = Math.max(enemy, tribePower(p));
        return enemy;
    }

    /** Set while an AI is made to be handed a tribe: it gets no helpers of its own (its hander's run on). */
    private static boolean making_brain;

    /** Makes an AI to hand the tribe to: no starting units, no helpers (this AI's own go on working for it). */
    protected static <T extends AI> @NonNull T makeBrain(java.util.function.@NonNull Supplier<T> make) {
        making_brain = true;
        try {
            return make.get();
        } finally {
            making_brain = false;
        }
    }

    /**
     * Hands the tribe to another AI (made with makeBrain - it takes the tribe as it is), or back to this one's own play
     * (null). An AI handed the tribe before is woken rather than made again. This AI's helpers go on either way.
     */
    /**
     * An AI handed a tribe in the middle of a game: its clock set to the game's (its plans and timings are by game
     * time).
     */
    protected void lateStart(float match_seconds) {
    }

    protected final void relayTo(@Nullable AI brain, float match_seconds) {
        if (brain == relay)
            return;
        if (relay != null)
            relay.sleep();
        relay = brain;
        if (brain == null) {
            // (this AI's own play again)
        } else if (relays.contains(brain)) {
            brain.wake();
        } else {
            relays.add(brain); // (made just now: it registered itself and its helpers)
            brain.lateStart(match_seconds);
        }
    }

    public AI(@NonNull Player owner, @Nullable UnitInfo unit_info) {
        this.owner = owner;
        owner.getWorld().getAnimationManagerRealTime().registerAnimation(this);
        reset();
        if (owner.getWorld().isExtended() && !making_brain) // gold, crystal, herbs, coal, tiers, race hall and units
            helpers.add(new ExtendedAIPlan(owner)); // kept, to put to sleep
        if (owner.getWorld().isExtended() && !making_brain && (this instanceof com.oddlabs.tt.player.ai.ExpertAI // patrols, towers,
                || this instanceof com.oddlabs.tt.player.gauntlet.GauntletAI)) // flanking, raids
            helpers.add(new ExtendedTactics(owner, this, this instanceof com.oddlabs.tt.player.gauntlet.GauntletAI));

        if (unit_info != null) {
            int grid_start_x = UnitGrid.toGridCoordinate(owner.getStartX());
            int grid_start_y = UnitGrid.toGridCoordinate(owner.getStartY());
            if (startsOnShips()) {
                List<Ship> ships = Ship.newStartingShips(owner, grid_start_x, grid_start_y,
                        unit_info.numPeonsAndWarriors());
                Ship ship = ships.get(0);
                for (int i = 0; i < unit_info.numPeons(); i++) {
                    Unit unit = new Unit(owner, ship.getPositionX(), ship.getPositionY(), null,
                            owner.getRace().getUnitTemplate(
                                    Race.UNIT_PEON));
                    Ship.board(ships, unit);
                }
                for (int i = 0; i < unit_info.numRockWarriors(); i++) {
                    Unit unit = new Unit(owner, ship.getPositionX(), ship.getPositionY(), null,
                            owner.getRace().getUnitTemplate(
                                    Race.UNIT_WARRIOR_ROCK));
                    Ship.board(ships, unit);
                }
                for (int i = 0; i < unit_info.numIronWarriors(); i++) {
                    Unit unit = new Unit(owner, ship.getPositionX(), ship.getPositionY(), null,
                            owner.getRace().getUnitTemplate(
                                    Race.UNIT_WARRIOR_IRON));
                    Ship.board(ships, unit);
                }
                for (int i = 0; i < unit_info.numRubberWarriors(); i++) {
                    Unit unit = new Unit(owner, ship.getPositionX(), ship.getPositionY(), null,
                            owner.getRace().getUnitTemplate(
                                    Race.UNIT_WARRIOR_RUBBER));
                    Ship.board(ships, unit);
                }
                found_island = false;
            } else {
                if (unit_info.hasQuarters()) {
                    owner.buildBuilding(Race.BUILDING_QUARTERS, grid_start_x, grid_start_y);
                }
                if (unit_info.hasArmory()) {
                    owner.buildBuilding(Race.BUILDING_ARMORY, grid_start_x, grid_start_y);
                }
                for (int i = 0; i < unit_info.numTowers(); i++) {
                    int center = owner.getWorld().getHeightMap().getGridUnitsPerWorld() / 2;
                    int dx = center - grid_start_x;
                    int dy = center - grid_start_y;
                    float inv_dist = 1f / (float) Math.sqrt(dx * dx + dy * dy);
                    int tx = (int) (grid_start_x + 10f * dx * inv_dist);
                    int ty = (int) (grid_start_y + 10f * dy * inv_dist);
                    owner.buildBuilding(Race.BUILDING_TOWER, tx, ty);
                }
                Random random = new Random(42);
                if (unit_info.hasChieftain()) {
                    Target t = getTarget(random);
                    Unit chieftain = new Unit(owner, t.getPositionX(), t.getPositionY(), null,
                            owner.getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN));
                    owner.setActiveChieftain(chieftain);
                }
                for (int i = 0; i < unit_info.numPeons(); i++) {
                    Target t = getTarget(random);
                    new Unit(owner, t.getPositionX(), t.getPositionY(), null, owner.getRace().getUnitTemplate(
                            Race.UNIT_PEON));
                }
                for (int i = 0; i < unit_info.numRockWarriors(); i++) {
                    Target t = getTarget(random);
                    new Unit(owner, t.getPositionX(), t.getPositionY(), null, owner.getRace().getUnitTemplate(
                            Race.UNIT_WARRIOR_ROCK));
                }
                for (int i = 0; i < unit_info.numIronWarriors(); i++) {
                    Target t = getTarget(random);
                    new Unit(owner, t.getPositionX(), t.getPositionY(), null, owner.getRace().getUnitTemplate(
                            Race.UNIT_WARRIOR_IRON));
                }
                for (int i = 0; i < unit_info.numRubberWarriors(); i++) {
                    Target t = getTarget(random);
                    new Unit(owner, t.getPositionX(), t.getPositionY(), null, owner.getRace().getUnitTemplate(
                            Race.UNIT_WARRIOR_RUBBER));
                }
                found_island = true;
            }

        }
    }

    protected boolean startsOnShips() {
        return getOwner().getWorld().getMapSize() == Game.SIZE_ARCHIPELAGO
                && !getOwner().getWorld().isExtended(); // (New Tides starts ashore)
    }

    /**
     * The island the tribe that starts aboard its ships is making for, or has settled; null before it has chosen one.
     */
    protected final @Nullable IslandInfo getInitIsland() {
        return init_island;
    }

    /** The tribe's ships, those still being built included. */
    protected final @NonNull List<Ship> getOwnShips() {
        List<Ship> ships = new ArrayList<>();
        for (Selectable<?> s : getOwner().getUnits().getSet()) {
            if (s instanceof Ship ship && !ship.isDead())
                ships.add(ship);
        }
        return ships;
    }

    /**
     * A tribe that starts aboard its ships sails to the nearest island worth settling and puts everyone ashore; called
     * until {@link #hasFoundIsland()}, and before the AI does anything else.
     */
    protected final void landFirst() {
        List<Ship> ships = new ArrayList<>();
        for (Ship ship : getOwnShips()) {
            if (ship.isComplete())
                ships.add(ship);
        }
        if (ships.isEmpty()) {
            if (hasUnitsAshore()) {
                settleHere();
                setFoundIsland(); // the ship is lost, those who made it to the shore are not
            }
            return;
        }
        if (init_island == null)
            chooseInitIsland(ships.get(0));
        if (init_island == null)
            return;
        boolean landed = true;
        for (Ship ship : ships) {
            if (ship.getEntrance() == ship || ship.getEntrance().getIslandId() != init_island.id()) {
                if (!ship.isMoving())
                    getOwner().setSailingTarget(Selectable.newArray(ship), init_contact_x, init_contact_y);
                landed = false;
            } else if (ship.getShipHR().countUnits() > 0) {
                landed = false;
            }
            if (!landed)
                putAshore(ship);
        }
        if (landed) {
            settleHere();
            setFoundIsland();
        }
    }

    /** From here on the tribe's start is where it came ashore: that is where the AIs plan their bases. */
    private void settleHere() {
        for (Selectable<?> s : getOwner().getUnits().getSet()) {
            if (s instanceof Unit unit && !unit.isDead() && !unit.isMounted()) {
                getOwner().setStartX(unit.getPositionX());
                getOwner().setStartY(unit.getPositionY());
                return;
            }
        }
    }

    private boolean hasUnitsAshore() {
        for (Selectable<?> s : getOwner().getUnits().getSet()) {
            if (s instanceof Unit unit && !unit.isDead() && !unit.isMounted())
                return true;
        }
        return false;
    }

    private void chooseInitIsland(@NonNull Ship ship) {
        // Wood, rock and iron in plenty first; failing that, the nearest shore with any trees at all.
        for (int pass = 0; pass < 2 && init_island == null; pass++) {
            int best_d2 = Integer.MAX_VALUE;
            for (IslandInfo island : getOwner().getWorld().getHeightMap().getIslandInfos()) {
                boolean rich = island.trees() > 25 && island.rocks() > 10 && island.iron() > 10;
                if (!rich && (pass == 0 || island.trees() == 0))
                    continue;
                for (var pt : island.contourPoints()) {
                    int dx = pt[0] - ship.getGridX();
                    int dy = pt[1] - ship.getGridY();
                    int d2 = dx * dx + dy * dy;
                    if (d2 < best_d2) {
                        best_d2 = d2;
                        init_island = island;
                        init_contact_x = pt[0];
                        init_contact_y = pt[1];
                    }
                }
            }
        }
    }

    private void putAshore(@NonNull Ship ship) {
        int peons = ship.getShipHR().countPeons();
        int warriors = ship.getShipHR().countUnits() - peons;
        if (warriors > 0)
            getOwner().deployUnits(ship, DeployType.RUBBER_WARRIOR, warriors);
        if (peons > 0)
            getOwner().deployUnits(ship, DeployType.PEON, peons);
    }

    protected boolean hasFoundIsland() {
        return found_island;
    }

    protected void setFoundIsland() {
        found_island = true;
    }

    protected final @NonNull UnitGrid getUnitGrid() {
        return owner.getWorld().getUnitGrid();
    }

    public final @NonNull Player getOwner() {
        return owner;
    }

    /** True for the "Hard AI" skirmish opponent (used for achievements and difficulty dependent rules). */
    public boolean isHardDifficulty() {
        return false;
    }

    protected final void reclassify() {
        lists = getOwner().classifyUnits();
        classifyIndex(lists);
    }

    protected final @NonNull Selectable<?> @Nullable [] getIdlePeons() {
        return lists == null || INDEX_IDLE_PEONS == -1 ? null : lists[INDEX_IDLE_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getIdleChieftains() {
        return lists == null || INDEX_IDLE_CHIEFTAINS == -1 ? null : lists[INDEX_IDLE_CHIEFTAINS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getIdleWarriors() {
        return lists == null || INDEX_IDLE_WARRIORS == -1 ? null : lists[INDEX_IDLE_WARRIORS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getGatherTreePeons() {
        return lists == null || INDEX_GATHER_TREE_PEONS == -1 ? null : lists[INDEX_GATHER_TREE_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getGatherRockPeons() {
        return lists == null || INDEX_GATHER_ROCK_PEONS == -1 ? null : lists[INDEX_GATHER_ROCK_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getGatherIronPeons() {
        return lists == null || INDEX_GATHER_IRON_PEONS == -1 ? null : lists[INDEX_GATHER_IRON_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getGatherRubberPeons() {
        return lists == null || INDEX_GATHER_RUBBER_PEONS == -1 ? null : lists[INDEX_GATHER_RUBBER_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getArmory() {
        return lists == null || INDEX_ARMORY == -1 ? null : lists[INDEX_ARMORY];
    }

    protected final @NonNull Selectable<?> @Nullable [] getQuarters() {
        return lists == null || INDEX_QUARTERS == -1 ? null : lists[INDEX_QUARTERS];
    }
    //     protected final @NonNull Selectable<?> @Nullable [] getSecondQuarters() {
    //     return INDEX_SECONDQUARTERS == -1 ? null : lists[INDEX_QUARTERS];
    // }

    protected final @NonNull Selectable<?> @Nullable [] getTowers() {
        return lists == null || INDEX_TOWERS == -1 ? null : lists[INDEX_TOWERS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getShips() {
        return lists == null || INDEX_SHIPS == -1 ? null : lists[INDEX_SHIPS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getConstructionSites() {
        return lists == null || INDEX_CONSTRUCTION_SITES == -1 ? null : lists[INDEX_CONSTRUCTION_SITES];
    }

    protected final @NonNull Selectable<?> @Nullable [] getPlaceBuildingPeons() {
        return lists == null || INDEX_PLACE_BUILDING_PEONS == -1 ? null : lists[INDEX_PLACE_BUILDING_PEONS];
    }

    protected final @NonNull Selectable<?> @Nullable [] getDefendingUnits() {
        return lists == null || INDEX_DEFENDING_UNITS == -1 ? null : lists[INDEX_DEFENDING_UNITS];
    }

    private void classifyIndex(@NonNull Selectable<?> @NonNull [] @NonNull [] lists) {
        INDEX_IDLE_PEONS = -1;
        INDEX_IDLE_CHIEFTAINS = -1;
        INDEX_IDLE_WARRIORS = -1;
        INDEX_GATHER_TREE_PEONS = -1;
        INDEX_GATHER_ROCK_PEONS = -1;
        INDEX_GATHER_IRON_PEONS = -1;
        INDEX_GATHER_RUBBER_PEONS = -1;
        INDEX_ARMORY = -1;
        INDEX_QUARTERS = -1;
        //INDEX_SECONDQUARTERS = -1;
        INDEX_TOWERS = -1;
        INDEX_SHIPS = -1;
        INDEX_CONSTRUCTION_SITES = -1;
        INDEX_PLACE_BUILDING_PEONS = -1;
        INDEX_DEFENDING_UNITS = -1;
        for (int i = 0; i < lists.length; i++) {
            Selectable<?> s = lists[i][0];

            if (s.getPrimaryController() instanceof IdleController) {
                if (s.getAbilities().hasAbilities(Abilities.BUILD)) {
                    INDEX_IDLE_PEONS = i;
                } else if (s.getAbilities().hasAbilities(Abilities.MAGIC)) {
                    INDEX_IDLE_CHIEFTAINS = i;
                } else if (s.getAbilities().hasAbilities(Abilities.ATTACK)) {
                    INDEX_IDLE_WARRIORS = i;
                }
            } else if (s.getPrimaryController() instanceof GatherController<?> gc) {
                Class<?> supply_type = gc.getSupplyType();
                if (supply_type == TreeSupply.class) {
                    INDEX_GATHER_TREE_PEONS = i;
                } else if (supply_type == RockSupply.class) {
                    INDEX_GATHER_ROCK_PEONS = i;
                } else if (supply_type == IronSupply.class) {
                    INDEX_GATHER_IRON_PEONS = i;
                } else if (supply_type == RubberSupply.class) {
                    INDEX_GATHER_RUBBER_PEONS = i;
                }
            } else if (s.getPrimaryController() instanceof NullController) {
                if (s.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
                    INDEX_ARMORY = i;
                    armory_under_construction = false;
                    getOwner().buildRockWeapons((Building) s, BuildSpinner.INFINITE_LIMIT, true);
                    getOwner().buildIronWeapons((Building) s, BuildSpinner.INFINITE_LIMIT, true);
                    getOwner().buildRubberWeapons((Building) s, BuildSpinner.INFINITE_LIMIT, true);
                } else if (s.getAbilities().hasAbilities(Abilities.REPRODUCE)) {
                    INDEX_QUARTERS = i;
                    quarters_under_construction = false;
                } else if (s.getAbilities().hasAbilities(Abilities.ATTACK)) {
                    INDEX_TOWERS = i;
                    tower_under_construction = false;
                } else if (s.getAbilities().hasAbilities(Abilities.SAIL)) {
                    INDEX_SHIPS = i;
                    ship_under_construction = false;
                } else {
                    INDEX_CONSTRUCTION_SITES = i;
                }
            } else if (s.getPrimaryController() instanceof PlaceBuildingController) {
                INDEX_PLACE_BUILDING_PEONS = i;
            } else if (s.getPrimaryController() instanceof DefendController) {
                INDEX_DEFENDING_UNITS = i;
            }
        }
        if (INDEX_CONSTRUCTION_SITES == -1 && INDEX_PLACE_BUILDING_PEONS == -1) {
            armory_under_construction = false;
            quarters_under_construction = false;
            //secondquarters_under_construction = false;
            tower_under_construction = false;
            ship_under_construction = false;
        }
    }

    protected final boolean armoryUnderConstruction() {
        return armory_under_construction;
    }

    protected final void setArmoryUnderConstruction(boolean armory_under_construction) {
        this.armory_under_construction = armory_under_construction;
    }

    protected final boolean quartersUnderConstruction() {
        return quarters_under_construction;
    }

    protected final void setQuartersUnderConstruction(boolean quarters_under_construction) {
        this.quarters_under_construction = quarters_under_construction;
    }

    //    protected final boolean secondQuartersUnderConstruction() {
    //    return quarters_under_construction;
    // }

    // protected final void setSecondQuartersUnderConstruction(boolean secondquarters_under_construction) {
    //     this.secondquarters_under_construction = secondquarters_under_construction;
    // }

    protected final boolean towerUnderConstruction() {
        return tower_under_construction;
    }

    protected final void setTowerUnderConstruction(boolean tower_under_construction) {
        this.tower_under_construction = tower_under_construction;
    }

    protected final boolean shipUnderConstruction() {
        return ship_under_construction;
    }

    protected final void setShipUnderConstruction(boolean ship_under_construction) {
        this.ship_under_construction = ship_under_construction;
    }

    private void reset() {
        sleep_time = owner.getWorld().getRandom().nextFloat() * SLEEP_SECONDS + MIN_SLEEP_SECONDS;
    }

    protected final boolean shouldDoAction(float time) {
        sleep_time -= time;
        if (!Globals.run_ai || sleep_time >= 0)
            return false;
        reset();
        return true;
    }

    public final void manTowers(int num_towers) {
        reclassify();
        Selectable<?>[] towers = getTowers();
        Selectable<?>[] idle_warriors = getIdleWarriors();
        if (towers == null || idle_warriors == null)
            return;

        if (owner.getVariety() != null) {
            owner.getVariety().manTowers(towers, idle_warriors);   // (New Tides: throwers, to the towers that stand empty)
            return;
        }
        int length = Math.min(idle_warriors.length, towers.length);
        for (int i = 0; i < length; i++) {
            owner.setTarget(Selectable.newArray(idle_warriors[i]), towers[i], Action.DEFAULT, false);
        }
    }

    public static int attackLandscape(@NonNull Player owner, @NonNull Target target, int num_warriors) {
        int ordered = 0;
        Selectable<?>[][] lists = owner.classifyUnits();
        for (Selectable<?>[] list : lists) {
            Selectable<?> s = list[0];
            if (s instanceof Unit unit && !(s.getPrimaryController() instanceof WalkController
                    && ((WalkController) s.getPrimaryController()).isAgressive())) {
                for (Selectable<?> thrower : list) {
                    if (unit.getAbilities().hasAbilities(Abilities.THROW)) {
                        owner.setLandscapeTarget(Selectable.newArray(thrower), target.getGridX(), target.getGridY(),
                                Action.ATTACK, true);
                        ordered++;
                        if (ordered == num_warriors) {
                            return ordered;
                        }
                    }
                }
            }
        }
        return ordered;
    }

    public static @Nullable Unit getWarrior(@NonNull Player owner) {
        Selectable<?>[][] lists = owner.classifyUnits();
        for (Selectable<?>[] list : lists) {
            Selectable<?> s = list[0];
            if (s instanceof Unit unit && s.getAbilities().hasAbilities(Abilities.THROW)) {
                return unit;
            }
        }
        return null;
    }

    protected final Target getTarget(@NonNull Random random) {
        float RADIUS = 30;
        float target_x = owner.getStartX() + (random.nextFloat() * 2 - 1) * RADIUS;
        float target_y = owner.getStartY() + (random.nextFloat() * 2 - 1) * RADIUS;
        // findGridTargets(...)[0] can legitimately be null when no valid, unoccupied cell is found near
        // the requested point (e.g. this random offset pushed the point out of the map's bounds, which
        // is a real risk for scenarios whose start position sits near a map edge). Falling back to the
        // player's exact start position (always valid) instead of crashing scenario startup entirely.
        Target target = getUnitGrid().findGridTargets(UnitGrid.toGridCoordinate(target_x),
                UnitGrid.toGridCoordinate(target_y), 1, false)[0];
        if (target != null)
            return target;
        return getUnitGrid().findGridTargets(UnitGrid.toGridCoordinate(owner.getStartX()),
                UnitGrid.toGridCoordinate(owner.getStartY()), 1, false)[0];
    }
}
