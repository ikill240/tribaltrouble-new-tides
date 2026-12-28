package com.oddlabs.tt.player;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.gamemode.GameModeRegistry;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.landscape.LandscapeTarget;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Army;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.ReproduceUnitContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.model.RubberSupply;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.SupplyModel;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.WorkerUnitContainer;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.NullController;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.ai.ExpertAI;
import com.oddlabs.tt.player.fable.FableAI;
import com.oddlabs.tt.player.gauntlet.GauntletAI;
import com.oddlabs.tt.player.ultra.UltraAI;
import com.oddlabs.tt.util.Target;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class Player implements PlayerInterface {
    public static final int INITIAL_UNIT_COUNT = Game.DEFAULT_INITIAL_UNIT_COUNT;
    public static final int DEFAULT_MAX_UNIT_COUNT = Game.DEFAULT_MAX_UNIT_COUNT;
    public static final int NEW_TIDES_MAX_UNIT_COUNT = 500; // the default population cap in New Tides
    public static final int DEFAULT_MAX_CHIEFTAINS = 1;

    private final @NonNull World world;
    private final @NonNull PlayerInfo player_info;
    private final Army units = new Army();
    private final @NonNull SupplyContainer unit_count;
    private final SupplyContainer building_count;

    private final @NonNull Vector4fc color;

    private @NonNull PlayerSkins skins = PlayerSkins.NONE; // render-only, never part of the sim

//    private final String team_tip;

    private @Nullable AI ai = null;

    private @Nullable Unit chieftain = null;
    // Additional chieftain-ability units this player controls beyond the single "primary" chieftain
    // tracked above (e.g. gained via the Convert magic). Deliberately kept separate from `chieftain`
    // so every existing call site that assumes one chieftain (training gate, achievements, UI selection
    // binding, removeDying() cleanup) keeps working unmodified - these are purely additive and fully
    // playable/selectable/castable on their own, they just aren't "the" primary chieftain.
    private final java.util.List<@NonNull Unit> extra_chieftains = new java.util.ArrayList<>();
    private int training_chieftain_count = 0;
    private float start_x;
    private float start_y;

    // stats
    private int units_lost;
    private int buildings_lost;
    private int units_killed;
    private int buildings_destroyed;
    private int units_moved;
    private int weapons_thrown;
    private int magics;

    private int tree_harvested;
    private int rock_harvested;
    private int iron_harvested;
    private int rubber_harvested;
    private final int[] rare_harvested = new int[5]; // gold, crystal, herbs, coal, diamond

    // Was a Player-level field here (a single client-side dispatch preference applying to every
    // future order regardless of selection); removed - formation now lives per-unit on Selectable
    // itself (see Selectable.formation's own comment for the full reasoning).
    private boolean can_build_chieftains = true;
    // Gates the automatic Chiefs Courage buff (triggered whenever any magic is successfully cast - see
    // Unit.triggerChiefsCourage()). Defaults to enabled; campaign scenarios can disable it for a race
    // until a later island is unlocked, the same way enableChieftains()/enableMagic() gate other
    // abilities.
    private boolean can_use_chiefs_courage = true;
    private boolean can_repair = true;
    private boolean can_attack = true;
    private final boolean[] can_build = new boolean[Race.NUM_BUILDINGS];
    private boolean can_move = true;
    private boolean can_exit_towers = true;
    private boolean can_use_rubber = true;
    private boolean can_set_rally = true;
    private boolean can_harvest = true;
    private boolean can_build_armies = true;
    private boolean can_build_weapons = true;
    private boolean can_transport = true;
    private final boolean[] can_do_magic = new boolean[RacesResources.NUM_MAGIC];
    // Extended rules: researched upgrade levels and the armory research in progress per upgrade
    private final int[] upgrade_levels = new int[com.oddlabs.tt.model.ResearchContainer.NUM_UPGRADES];
    private final com.oddlabs.tt.model.ResearchContainer[] researching = new com.oddlabs.tt.model.ResearchContainer[com.oddlabs.tt.model.ResearchContainer.NUM_UPGRADES];

    private float hit_bonus;

    private int preferred_speed = World.GAMESPEED_DONTCARE;

    public Player(@NonNull World world, @NonNull PlayerInfo player_info, @NonNull Vector4fc color) {
        this.world = world;
        this.color = color;
        Arrays.fill(can_do_magic, true);
        Arrays.fill(can_build, true);
        this.player_info = player_info;
        this.unit_count = new SupplyContainer(world.getMaxUnitCount());
        this.building_count = new SupplyContainer(world.isExtended() ? Integer.MAX_VALUE : world.getMaxBuildingCount());
//        this.team_tip = i18n("team", new Object[]{Integer.toString(player_info.getTeam() + 1)});
    }

    @Override
    public void changePreferredGamespeed(int delta) {
        int old_speed = getGamespeed();
        int new_speed = Math.clamp(old_speed + delta, Game.GAMESPEED_PAUSE, Game.GAMESPEED_LUDICROUS);
        setPreferredGamespeed(new_speed);
    }

    @Override
    public void setPreferredGamespeed(int speed) {
        if (!World.isValidPreferredGamespeed(speed))
            return;
        if (preferred_speed != speed) {
            int old_speed = preferred_speed;
            this.preferred_speed = speed;
            if (World.isValidGamespeed(preferred_speed) && World.isValidGamespeed(old_speed))
                world.getNotificationListener().playerGamespeedChanged();
            world.gamespeedChanged();
        }
    }

    public int getGamespeed() {
        return World.isValidGamespeed(preferred_speed) ? preferred_speed : world.getGamespeed();
    }

    private void notifyOrder(@Nullable Target target) {
        if (target == null)
            return;
        world.getNotificationListener().playerOrder(this, target.getPositionX(), target.getPositionY());
    }

    @Override
    public void viewCamera(float target_x, float target_y, float target_z, float horiz_angle, float vert_angle) {
        world.getNotificationListener().playerCamera(this, target_x, target_y, target_z, horiz_angle, vert_angle);
    }

    @Override
    public void viewCursor(float x, float y, boolean on_map) {
        world.getNotificationListener().playerCursor(this, x, y, on_map);
    }

    @Override
    public void viewSelection(Selectable<?> @NonNull [] selection) {
        world.getNotificationListener().playerSelection(this, selection);
    }

    @Override
    public void viewMapMode(boolean on) {
        world.getNotificationListener().playerMapMode(this, on);
    }

    @Override
    public void viewTargeting(boolean on) {
        world.getNotificationListener().playerTargeting(this, on);
    }

    @Override
    public void viewPanelMenu(int submenu) {
        world.getNotificationListener().playerPanelMenu(this, submenu);
    }

    @Override
    public void viewPlacing(int building_index, int grid_x, int grid_y, boolean placing) {
        world.getNotificationListener().playerPlacing(this, building_index, grid_x, grid_y, placing);
    }

    @Override
    public void viewSelectionBox(float x1, float y1, float x2, float y2, boolean active) {
        world.getNotificationListener().playerSelectionBox(this, x1, y1, x2, y2, active);
    }

    @Override
    public void viewBeacon(float x, float y) {
        world.getNotificationListener().playerBeacon(this, x, y);
    }

    public int getPreferredGamespeed() {
        return preferred_speed;
    }

    public float getHitBonus() {
        return hit_bonus;
    }

    public void setHitBonus(float bonus) {
        this.hit_bonus = bonus;
    }

    public @NonNull World getWorld() {
        return world;
    }

    public void enableArmies(boolean enabled) {
        can_build_armies = enabled;
    }

    public void enableWeapons(boolean enabled) {
        can_build_weapons = enabled;
    }

    public void enableTransporting(boolean enabled) {
        can_transport = enabled;
    }

    public void enableHarvesting(boolean enabled) {
        can_harvest = enabled;
    }

    public void enableRubber(boolean enabled) {
        can_use_rubber = enabled;
    }

    public void enableChieftains(boolean enabled) {
        can_build_chieftains = enabled;
    }

    // Resolves the formation to actually use for THIS order from the units being ordered, now
    // that formation lives per-unit rather than as one Player-wide setting (see Selectable.
    // formation's own comment). Different units in the same selection could in principle carry
    // different formations (e.g. two separately-formed groups get box-selected together and given
    // one new order together) - picks whichever formation is most common among the selected
    // units' own settings, falling back to Formation.LOOSE (the same default the old player-wide
    // field started at) when none of them have one set yet.
    private @NonNull Formation resolveFormation(Selectable<?> @NonNull [] selection) {
        java.util.Map<Formation, Integer> counts = new java.util.LinkedHashMap<>();
        for (Selectable<?> s : selection) {
            // A unit that died (or changed owner) between the order being issued and executed arrives
            // here as null - the network layer can't hand over a unit that no longer exists. Skipped,
            // like every other loop over a selection already does via isValid(); without this, one dead
            // unit made the whole group's move order throw and get dropped.
            if (!isValid(s))
                continue;
            Formation f = s.getFormation();
            if (f != null)
                counts.merge(f, 1, Integer::sum);
        }
        Formation best = null;
        int best_count = 0;
        for (var entry : counts.entrySet()) {
            if (entry.getValue() > best_count) {
                best_count = entry.getValue();
                best = entry.getKey();
            }
        }
        return best != null ? best : Formation.LOOSE;
    }

    @Override
    public void setFormation(Selectable<?> @NonNull [] selection, @NonNull Formation formation) {
        // Applies to exactly the units passed in, not globally - see Selectable.formation's own
        // comment for why this moved off Player entirely. isValid() gates this the same as every
        // other order-issuing method (ally units included, per the unit-control support), so a
        // human teammate can set formation for an ally AI's units too.
        for (Selectable<?> s : selection) {
            if (isValid(s))
                s.setFormation(formation);
        }
    }

    // See can_use_chiefs_courage field comment.
    public void enableChiefsCourage(boolean enabled) {
        can_use_chiefs_courage = enabled;
    }

    public boolean canUseChiefsCourage() {
        return can_use_chiefs_courage;
    }

    // Tracks how many times THIS player has triggered Chiefs Courage - each use makes the next
    // one's buff magnitude/duration 1.5% stronger (compounding, not additive: use #10 is stronger
    // relative to use #9 by the same 1.5%, not a flat +15% over the base value by then), per the
    // explicit request. Never resets - this is a persistent, permanent escalation for the whole
    // match, not something that decays or resets between casts.
    private int chiefs_courage_uses = 0;

    public int incrementAndGetChiefsCourageUses() {
        return ++chiefs_courage_uses;
    }

    // Minimum simulated game-time (in seconds) between two Chiefs Courage triggers for a given
    // player - previously Chiefs Courage fired on every single successful magic cast with no limit
    // at all. Expressed in the same "simulated seconds" unit as Unit's courage_stacks duration (see
    // Unit.CourageStack), so this cooldown and the buff's own duration speed up/slow down together
    // under game-speed changes instead of drifting relative to each other.
    private static final float CHIEFS_COURAGE_COOLDOWN_SECONDS = 40f; // og 20
    // Remaining cooldown, in the same simulated game-seconds unit as above; <= 0 means ready to
    // trigger again. Decremented once per world tick by World.tick() -> tickChiefsCourageCooldown()
    // (NOT from per-unit doAnimate(), which would decrement it once per UNIT per tick instead of
    // once per tick).
    private float chiefs_courage_cooldown_remaining = 0f; // 0 means ready from the very start of the game

    // Whether this player's Chiefs Courage cooldown has fully elapsed, i.e. a new trigger is
    // allowed right now.
    public boolean isChiefsCourageReady() {
        return chiefs_courage_cooldown_remaining <= 0f;
    }

    // Starts this player's Chiefs Courage cooldown. Deliberately separate from
    // incrementAndGetChiefsCourageUses() (the escalation counter) even though both are driven by
    // the same trigger event, because the cooldown length itself is NOT escalated - only the
    // buff's own magnitude/duration are, per Unit.triggerChiefsCourage().
    public void chiefsCourageTriggered() {
        chiefs_courage_cooldown_remaining = CHIEFS_COURAGE_COOLDOWN_SECONDS;
    }

    // Advances this player's Chiefs Courage cooldown by one world tick's worth of simulated
    // game-time. Called exactly once per world tick from World.tick() - deliberately NOT called
    // from Unit.doAnimate(), since that runs once per UNIT per tick and would decrement a per-PLAYER
    // cooldown far too fast (once per unit instead of once per tick) if hooked in there instead.
    public void tickChiefsCourageCooldown(float t) {
        if (chiefs_courage_cooldown_remaining > 0f)
            chiefs_courage_cooldown_remaining = Math.max(0f, chiefs_courage_cooldown_remaining - t); // clamp at 0 rather than letting it run negative
    }

    public void enableTowerExits(boolean enabled) {
        can_exit_towers = enabled;
    }

    public void enableRepairing(boolean enabled) {
        can_repair = enabled;
    }

    // What the New Tides campaign hasn't unlocked yet (model.Unlocks keys); empty outside the campaign
    private final java.util.BitSet locked = new java.util.BitSet();

    public void lock(int key) {
        locked.set(key);
    }

    public void unlock(int key) {
        locked.clear(key);
    }

    public boolean isLocked(int key) {
        return key >= 0 && locked.get(key);
    }

    public void enableBuilding(int building, boolean enabled) {
        can_build[building] = enabled;
    }

    public void enableAttacking(boolean enabled) {
        can_attack = enabled;
    }

    public void enableRallyPoints(boolean enabled) {
        can_set_rally = enabled;
    }

    public void enableMoving(boolean enabled) {
        can_move = enabled;
    }

    public boolean canTransport() {
        return can_transport;
    }

    public boolean canBuildWeapons() {
        return can_build_weapons;
    }

    public boolean canHarvest() {
        return can_harvest;
    }

    public boolean canBuildArmies() {
        return can_build_armies;
    }

    public boolean canSetRallyPoints() {
        return can_set_rally;
    }

    public boolean canUseRubber() {
        return can_use_rubber;
    }

    public void enableMagic(int magic_index, boolean enabled) {
        can_do_magic[magic_index] = enabled;
    }

    public int getUpgradeLevel(int upgrade) {
        return upgrade_levels[upgrade];
    }

    /** True while one of this player's armories is researching the upgrade. */
    public boolean isResearching(int upgrade) {
        var r = researching[upgrade];
        return r != null && r.isResearching() && !r.getBuilding().isDead();
    }

    public void setResearching(int upgrade, com.oddlabs.tt.model.ResearchContainer container) {
        researching[upgrade] = container;
    }

    public float getUpgradeSpeedMultiplier() {
        int l = upgrade_levels[com.oddlabs.tt.model.ResearchContainer.SPEED];
        return 1f + .1f * Math.min(l, 3) + .05f * Math.max(0, l - 3); // levels 4 and 5 add 5 %
    }

    public float getUpgradeHarvestMultiplier() {
        return 1f + .25f * upgrade_levels[com.oddlabs.tt.model.ResearchContainer.TOOLS];
    }

    public float getUpgradeRangeBonus() {
        int l = upgrade_levels[com.oddlabs.tt.model.ResearchContainer.RANGE];
        return Math.min(l, 3) + .5f * Math.max(0, l - 3); // levels 4 and 5 add half a metre
    }

    public float getUpgradeGrowthMultiplier() {
        return 1f + .3f * upgrade_levels[com.oddlabs.tt.model.ResearchContainer.GROWTH];
    }

    public float getUpgradeTowerRangeBonus() {
        return 2f * upgrade_levels[com.oddlabs.tt.model.ResearchContainer.TOWER_RANGE];
    }

    /** Vikings' Battle Fury: warriors attack 15 % faster per level. */
    public float getUpgradeAttackSpeedMultiplier() {
        int level = upgrade_levels[com.oddlabs.tt.model.ResearchContainer.RACE_2];
        if (level == 0 || !com.oddlabs.tt.model.ExtendedCombat.isVikings(this))
            return 1f;
        return 1f + .15f * level;
    }

    public float getUpgradeLoreMultiplier() {
        return 1f + .25f * upgrade_levels[com.oddlabs.tt.model.ResearchContainer.LORE];
    }

    // (TT2 campaign) research on this island: how far each upgrade may go (null: as far as it goes), and what it costs
    // in per cent of the tables (the home island's research sets the level for the whole campaign, so it costs more).
    // Set before the game starts; not part of multiplayer games.
    private int @Nullable [] research_cap;
    private int research_cost_percent = 100;

    private boolean campaign_tribe; // the New Tides campaign's tribe (Great Tribe means something)

    public void setCampaignTribe(boolean b) {
        campaign_tribe = b;
    }

    public boolean isCampaignTribe() {
        return campaign_tribe;
    }

    public void setResearchCap(int @Nullable [] caps) {
        this.research_cap = caps;
    }

    /** The highest level an upgrade may reach here. */
    public int getResearchCap(int upgrade) {
        int max = com.oddlabs.tt.model.ResearchContainer.getMaxLevel(upgrade);
        return research_cap == null || upgrade >= research_cap.length ? max : Math.min(max, research_cap[upgrade]);
    }

    public void setResearchCostPercent(int percent) {
        this.research_cost_percent = percent;
    }

    public int getResearchCostPercent() {
        return research_cost_percent;
    }

    /** A finished research: one level up (armor also gives every living warrior its extra hit point). */
    public void upgrade(int upgrade) {
        if (upgrade_levels[upgrade] >= com.oddlabs.tt.model.ResearchContainer.getMaxLevel(upgrade))
            return;
        upgrade_levels[upgrade]++;
        if (upgrade == ResearchContainer.GREAT_TRIBE)
            refreshUnitCap();
        if (upgrade == com.oddlabs.tt.model.ResearchContainer.ARMOR) {
            for (Selectable<?> s : units.getSet()) {
                if (s instanceof Unit u && !u.isDead() && u.getAbilities().isWarrior()) // melee warriors too
                    u.heal(1);
            }
        } else if (upgrade == com.oddlabs.tt.model.ResearchContainer.STURDY) { // the peons get their extra hit point now
            for (Selectable<?> s : units.getSet()) {
                if (s instanceof Unit u && !u.isDead() && u.getAbilities().hasAbilities(
                        com.oddlabs.tt.model.Abilities.HARVEST))
                    u.heal(1);
            }
        } else if (upgrade == com.oddlabs.tt.model.ResearchContainer.VIGOR) { // and the chieftain his
            for (Selectable<?> s : units.getSet()) {
                if (s instanceof Unit u && !u.isDead() && u.getAbilities().hasAbilities(
                        com.oddlabs.tt.model.Abilities.MAGIC))
                    u.heal(Math.max(1, Math.round(u.getEffectiveMaxHitPoints() * .2f)));
            }
        }
    }

    public boolean canDoMagic(int magic_index) {
        if (magic_index >= RacesResources.NUM_CLASSIC_MAGIC && !world.isExtended())
            return false;
        return can_do_magic[magic_index];
    }

    public boolean canExitTowers() {
        return can_exit_towers;
    }

    public boolean canAttack() {
        return can_attack;
    }

    public boolean canMove() {
        return can_move;
    }

    public boolean canBuild(int building) {
        // Use the configured limit rather than the hard-coded constant.
        if (building >= Race.NUM_CLASSIC_BUILDINGS && !world.isExtended())
            return false;
        if (world.isExtended() && !withinLimits(building))
            return false;
        if (building == com.oddlabs.tt.model.Race.BUILDING_BRIDGE // learned at the Dock
                && getUpgradeLevel(com.oddlabs.tt.model.ResearchContainer.BRIDGES) == 0)
            return false;
        // (New Tides rules: withinLimits above; ships and walls have limits of their own)
        return can_build[building]
                && (world.isExtended() || getBuildingCountContainer().getNumSupplies() < world.getMaxBuildingCount());
    }

    // TT2: one ship (a fleet of 5 / 10 / 20 with the Dock's Fleet upgrade) and 40 buildings (60 / 90 / 120 with the
    // Quarters' upgrade); walls and ships don't count towards the buildings.
    private static final int[] FLEET_CAP = {1, 5, 10, 20};
    private static final int[] BUILDING_BONUS = {0, 20, 50, 80};
    private static final int[] WALL_CAP = {250, 500, 750, 1000, 1500};

    private int chief_serial;

    /** Counts this player's chiefs as they are made (their names, see ChiefNames). */
    public int nextChiefSerial() {
        return chief_serial++;
    }

    public int getFleetCap() {
        return FLEET_CAP[Math.min(3, getUpgradeLevel(com.oddlabs.tt.model.ResearchContainer.FLEET))];
    }

    public int getBuildingCap() {
        // what the game was set to, and Great Village on top
        return world.getMaxBuildingCount() + BUILDING_BONUS[Math.min(3, getUpgradeLevel(ResearchContainer.BUILDINGS))];
    }

    public int getWallCap() {
        return WALL_CAP[Math.min(4, getUpgradeLevel(ResearchContainer.WALL_LIMIT))];
    }

    /** The buildings the tribe may have, for the computer players: without ships, walls and bridges in New Tides. */
    public int buildingLimit() {
        return world.isExtended() ? getBuildingCap() : world.getMaxBuildingCount();
    }

    /** The buildings the tribe has, counted like {@link #buildingLimit}. */
    public int buildingsUsed() {
        return world.isExtended() ? countOwn(false) : getBuildingCountContainer().getNumSupplies();
    }

    private int own_unit_cap; // the campaign gives the player's tribe a limit of its own on every island

    /** The people the tribe may have: the game's setting, more with Great Tribe (the campaign has its own limits). */
    public int getUnitCap() {
        if (own_unit_cap > 0)
            return own_unit_cap;
        int level = Math.min(4, getUpgradeLevel(ResearchContainer.GREAT_TRIBE));
        return world.isExtended() ? world.getMaxUnitCount() * (100 + 25 * level) / 100 : world.getMaxUnitCount();
    }

    public void setOwnUnitCap(int cap) {
        own_unit_cap = cap;
        refreshUnitCap();
    }

    public boolean hasOwnUnitCap() {
        return own_unit_cap > 0;
    }

    public boolean isFull() {
        return unit_count.getNumSupplies() >= unit_count.getMaxSupplyCount();
    }

    private void refreshUnitCap() {
        int cap = getUnitCap();
        unit_count.setMaxSupplyCount(cap);
        for (Selectable<?> s : units.getSet())
            if (s instanceof LandBuilding b && (b.getUnitContainer() instanceof ReproduceUnitContainer
                    || b.getUnitContainer() instanceof WorkerUnitContainer))
                b.getUnitContainer().setMaxSupplyCount(cap);
    }

    /** How many palisades stand (or are being built). */
    public int countWalls() {
        int n = 0;
        for (Selectable<?> s : units.getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.getTemplate().getTemplateID() == Race.BUILDING_PALISADE)
                n++;
        return n;
    }

    // the most the tribe has numbered, people and buildings (nothing in the rules hangs on it): what is left of a beaten
    // tribe is shown on the map
    private int peak_strength;

    private int strength() {
        return unit_count.getNumSupplies() + (world.isExtended() ? countOwn(false) : building_count.getNumSupplies());
    }

    public void measureStrength() {
        peak_strength = Math.max(peak_strength, strength());
    }

    public boolean nearlyGone() {
        return peak_strength > 0 && strength() * 100 < peak_strength * 3 + 100;
    }

    /**
     * Is this enemy shown on the map from afar? (Far Sight, its own or an ally's, or a tribe that is as good as
     * beaten.)
     */
    public boolean showsOnMap(@NonNull Player enemy) {
        if (enemy.nearlyGone())
            return true;
        for (Player p : world.getPlayers())
            if (p != null && p.hasFarSight() && (p == this || !isEnemy(p)))
                return true;
        return false;
    }

    public boolean hasFarSight() {
        return getUpgradeLevel(ResearchContainer.FAR_SIGHT) > 0;
    }

    /** Ships (building or afloat) and buildings (walls aside) the tribe has now. */
    public int countOwn(boolean ships) {
        int n = 0;
        for (Selectable<?> s : units.getSet())
            if (s instanceof com.oddlabs.tt.model.Building b && !b.isDead()) {
                boolean ship = b instanceof com.oddlabs.tt.model.Ship;
                if (ships ? ship : !ship && b.getTemplate().getTemplateID() != Race.BUILDING_PALISADE
                        && b.getTemplate().getTemplateID() != Race.BUILDING_BRIDGE)
                    n++;
            }
        return n;
    }

    public boolean withinLimits(int building) {
        if (building == Race.BUILDING_PALISADE)
            return countWalls() < getWallCap();
        if (building == Race.BUILDING_BRIDGE)
            return true;
        if (building == Race.BUILDING_SHIP)
            return countOwn(true) + Shipyard.ordered(this) < getFleetCap();
        if (building == Race.BUILDING_DOCK && Shipyard.countDocks(this) >= Shipyard.MOST_DOCKS)
            return false;
        return countOwn(false) < getBuildingCap();
    }

    public boolean canRepair() {
        return can_repair;
    }

    public boolean canBuildChieftains() {
        return can_build_chieftains;
    }

    @Override
    public @NonNull String toString() {
        return player_info.toString();
    }

    public @NonNull PlayerInfo getPlayerInfo() {
        return player_info;
    }

    public void setAI(@Nullable AI ai) {
        this.ai = ai;
    }

    public @Nullable AI getAI() {
        return ai_asleep ? null : ai; // a human in command of a tribe that has a stand-in AI
    }

    // Island Wars: a raided island's tribe always has an AI ready to defend it. While the islander commands it
    // himself the AI sleeps; it wakes when he hands over, or when he has given no order for a while and the other
    // side asks (he has left). Switched only by orders in the lockstep (islandWarsControl), the same tick on every
    // computer.
    private boolean ai_asleep;
    private int last_order_tick = -1;

    /** The stand-in AI, awake or not. */
    public @Nullable AI getStandbyAI() {
        return ai;
    }

    public boolean isAIAsleep() {
        return ai_asleep;
    }

    public void setAIAsleep(boolean asleep) {
        if (ai == null || asleep == ai_asleep)
            return;
        ai_asleep = asleep;
        if (asleep)
            ai.sleep();
        else
            ai.wake();
        last_order_tick = world.getTick();
    }

    /** The ships of this tribe, whoever asks (no fog). */
    public @NonNull List<Ship> getShips() {
        List<Ship> ships = new ArrayList<>();
        for (var s : units.getSet())
            if (s instanceof Ship ship)
                ships.add(ship);
        return ships;
    }

    private void ordered() {
        if (ai_asleep)
            last_order_tick = world.getTick();
    }

    /** Seconds since the islander last gave an order while in command (for the take-over check). */
    public float secondsSinceOrder() {
        return last_order_tick < 0 ? Float.MAX_VALUE : (world.getTick() - last_order_tick) * com.oddlabs.tt.animation.AnimationManager.ANIMATION_SECONDS_PER_TICK;
    }

    /** What is ordered: 0 I take command, 1 my AI takes over, 100 + slot: the AI takes over that tribe (it left). */
    @Override
    public void islandWarsControl(int what) {
        if (world.getGameMode() != com.oddlabs.matchmaking.GameMode.ISLAND_WARS)
            return;
        if (what == 0 || what == 1) {
            setAIAsleep(what == 0);
            return;
        }
        int slot = what - 100;
        Player[] players = world.getPlayers();
        if (slot < 0 || slot >= players.length || players[slot] == this)
            return;
        Player other = players[slot];
        if (other.isAIAsleep() && other.secondsSinceOrder() >= TAKE_OVER_SILENCE)
            other.setAIAsleep(false);
    }

    /** An islander who has given no order for this long may be taken over by his AI at the other side's asking. */
    public static final float TAKE_OVER_SILENCE = 20f;

    // The Expert, Ultra and Fable AIs (integrated from the reference project) were written against the
    // reference's command rules: casting a spell clears the chieftain's order stack first, and a group
    // move order spreads the units over free grid cells. This project changed both for human players
    // (spells keep a standing Guard/Patrol/Follow order alive; moves use formations), and applying those
    // rules to these three AIs changes what their orders do - chieftains resume stale orders after a
    // spell, and units whose formation spot comes back empty don't move at all. Checked per player, so
    // human players and AdvancedAI keep this project's rules. Deterministic on every lockstep client,
    // since each player's AI is fixed at game start.
    // Public: also used by Unit.updateStuckCheck() to leave these AIs' units to the AIs themselves.
    /** A computer tribe that needs a ship and has no dock to build one. */
    public boolean wants_dock;
    /** A computer tribe whose dock is short of wood for the next ship. */
    public boolean saves_wood;
    private boolean naval_commander; // the fleet of an archipelago, one per tribe

    public boolean hasNavalCommander() {
        return naval_commander;
    }

    public void setNavalCommander() {
        naval_commander = true;
    }

    public boolean usesReferenceCommandRules() {
        AI b = ai != null ? ai.brain() : null; // the AI in charge of the tribe now
        return b instanceof ExpertAI || b instanceof UltraAI || b instanceof FableAI || b instanceof GauntletAI;
    }

    public @Nullable Building buildBuilding(int building_type, int grid_x, int grid_y) {
        BuildingSiteScanFilter filter = new BuildingSiteScanFilter(this, getRace().getBuildingTemplate(building_type),
                40, true);
        world.getUnitGrid().scan(filter, grid_x, grid_y);
        List<LandscapeTarget> target_list = filter.getResult();
        Building b = null;
        if (!target_list.isEmpty()) {
            Target t = target_list.getFirst();
            b = getRace().getBuildingTemplate(building_type).create(this, t.getGridX(), t.getGridY());
            if (!b.place()) {
                return null;
            }
            b.repair(b.getTemplate().getMaxHitPoints());
        }
        return b;
    }

    /**
     * Puts a building of a kept camp back on the very spot it stood on: trees and rocks that lie there give way. Null
     * if
     * it can't stand there (any more).
     */
    public @Nullable Building putBack(int building_type, int grid_x, int grid_y) {
        UnitGrid grid = world.getUnitGrid();
        BuildingTemplate template = getRace().getBuildingTemplate(building_type);
        int r = template.getPlacingSize() + 1;
        if (grid_x < r || grid_y < r || grid_x >= grid.getGridSize() - r || grid_y >= grid.getGridSize() - r)
            return null;
        for (int y = grid_y - r; y <= grid_y + r; y++)
            for (int x = grid_x - r; x <= grid_x + r; x++) {
                Occupant occ = grid.getOccupant(x, y);
                if (occ instanceof TreeSupply tree)
                    tree.clearAway();
                else if (occ instanceof SupplyModel supply)
                    supply.removeFromWorld();
            }
        if (!template.isPlacingLegal(grid, grid_x, grid_y)
                && (building_type == Race.BUILDING_BRIDGE || !LandBuilding.stoodThere(grid, template, grid_x, grid_y)))
            return null;
        Building b = template.create(this, grid_x, grid_y);
        b.place();
        b.repair(b.getTemplate().getMaxHitPoints());
        return b;
    }

    public void init(float @NonNull [] starting_location) {
        this.start_x = starting_location[0];
        this.start_y = starting_location[1];
    }

    public @Nullable Selectable<?> findNearestEnemy(int start_x, int start_y) {
        return findNearestEnemy(start_x, start_y, s -> true);
    }

    public @Nullable Selectable<?> findNearestEnemy(int start_x, int start_y, Selectable<?> target) {
        return findNearestEnemy(start_x, start_y, target, Selectable.genericClass());
    }

    public int getStatus() {
        return getUnits().getSet().stream().mapToInt(Selectable::getStatusValue).sum();
    }

    public @Nullable Selectable<?> findNearestEnemy(int start_x, int start_y, Selectable<?> target,
            @NonNull Class<? extends Selectable<?>> type) {
        return findNearestEnemy(start_x, start_y, s -> type.isInstance(s) && s != target);
    }

    public @Nullable Selectable<?> findNearestEnemy(int start_x, int start_y,
            @NonNull Predicate<@NonNull Selectable<?>> filter) {
        int best_dist_squared = Integer.MAX_VALUE;
        Selectable<?> best_target = null;
        for (Player player : world.getPlayers()) {
            if (isEnemy(player)) {
                for (var s : player.getUnits().getSet()) {
                    if (!filter.test(s)) {
                        continue;
                    }
                    int dx = s.getGridX() - start_x;
                    int dy = s.getGridY() - start_y;
                    int dist_squared = dx * dx + dy * dy;
                    if (best_dist_squared > dist_squared) {
                        best_dist_squared = dist_squared;
                        best_target = s;
                    }
                }
            }
        }
        return best_target;
    }

    public @Nullable Selectable<?> findNearestEnemyShip(int start_x, int start_y) {
        return findNearestEnemy(start_x, start_y, null, Ship.class);
    }

    /** The nearest enemy that a ship can reach from the shore: one standing on, or built over, a docking cell. */
    public @Nullable Selectable<?> findNearestEnemyOnBeach(int start_x, int start_y) {
        var dock = getWorld().getHeightMap().getDockGrid();
        int map_size = getWorld().getHeightMap().getGridUnitsPerWorld();
        return findNearestEnemy(start_x, start_y, s -> {
            int size = StrictMath.round(s.getSize());
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    int x = s.getGridX() + i - size / 2;
                    int y = s.getGridY() + j - size / 2;
                    if (x >= 0 && x < map_size && y >= 0 && y < map_size && dock[y][x] != 0)
                        return true;
                }
            }
            return false;
        });
    }

    public @Nullable Selectable<?> findNearestEnemyBuilding(int start_x, int start_y) {
        return findNearestEnemy(start_x, start_y, null, LandBuilding.class);
    }

    public @NonNull Race getRace() {
        return getWorld().getRacesResources().getRace(player_info.getRace());
    }

    public @NonNull PlayerSkins getSkins() {
        return skins;
    }

    /**
     * Draw everything this player owns with these skins; {@link PlayerSkins#NONE} returns them to their templates'.
     * Render-only.
     */
    public void setSkins(@NonNull PlayerSkins skins) {
        this.skins = skins;
    }

    public @NonNull SupplyContainer getUnitCountContainer() {
        SupplyContainer known = FogOfWar.active ? FogOfWar.countFor(this, true) : null;
        return known != null ? known : unit_count;
    }

    public @NonNull SupplyContainer getBuildingCountContainer() {
        SupplyContainer known = FogOfWar.active ? FogOfWar.countFor(this, false) : null;
        return known != null ? known : building_count;
    }

    public void setActiveChieftain(Unit chieftain) {
        this.chieftain = chieftain;
    }

    // Register a chieftain-ability unit gained through conversion (or any other future source)
    // without disturbing the single "primary" chieftain slot above. Dead entries are pruned lazily
    // on read via getExtraChieftains() rather than tracked with listeners, since Player has no
    // per-unit death hook to remove from wired here already.
    public void addExtraChieftain(@NonNull Unit extra) {
        extra_chieftains.add(extra);
    }

    // Returns all additional chieftains still alive, pruning dead ones from the backing list first.
    public @NonNull List<@NonNull Unit> getExtraChieftains() {
        extra_chieftains.removeIf(Unit::isDead);
        return extra_chieftains;
    }

    public @Nullable Building getArmory() {
        Selectable<?>[][] lists = classifyUnits();
        for (Selectable<?>[] list : lists) {
            Selectable<?> s = list[0];
            if (s.getPrimaryController() instanceof NullController && s.getAbilities().hasAbilities(
                    Abilities.BUILD_ARMIES)) {
                return (Building) s;
            }
        }
        return null;
    }

    public @Nullable Building getQuarters() {
        Selectable<?>[][] lists = classifyUnits();
        for (Selectable<?>[] list : lists) {
            Selectable<?> s = list[0];
            if (s.getPrimaryController() instanceof NullController && s.getAbilities().hasAbilities(
                    Abilities.REPRODUCE)) {
                return (Building) s;
            }
        }
        return null;
    }

    public boolean isAlive() {
        return GameModeRegistry.get(world.getGameMode()).isPlayerAlive(this);
    }

    public boolean hasActiveChieftain() {
        return (chieftain != null && !chieftain.isDead()) || !getExtraChieftains().isEmpty();
    }

    public @Nullable Unit getChieftain() {
        return chieftain;
    }

    public void setTrainingChieftain(boolean training_chieftain) {
        if (training_chieftain) {
            training_chieftain_count++;
        } else if (training_chieftain_count > 0) {
            training_chieftain_count--;
        }
    }

    public boolean isTrainingChieftain() {
        return training_chieftain_count > 0;
    }

    // Returns the total number of chieftains this player currently has: the primary chieftain
    // (if alive), all extra chieftains (alive ones only, dead entries are pruned), plus any
    // chieftains currently being trained across all quarters buildings.
    public int getTotalChieftainCount() {
        // Start with the primary chieftain slot: count 1 if it exists and is alive
        int count = (chieftain != null && !chieftain.isDead()) ? 1 : 0;
        // Add all alive extra chieftains (getExtraChieftains prunes dead entries)
        count += getExtraChieftains().size();
        // Add chieftains currently being trained in any quarters building
        count += training_chieftain_count;
        return count;
    }

    // Returns the configured maximum number of chieftains this player can have.
    public int getMaxChieftains() {
        return getWorld().getMaxChieftains();
    }

    // Returns true if the player can train more chieftains without exceeding the total cap.
    public boolean canTrainMoreChieftains() {
        return getTotalChieftainCount() < getMaxChieftains();
    }

    public @NonNull Vector4fc getColor() {
        return color;
    }

    // Team-shared color, distinct from getColor()'s per-player color: every player on the same
    // team returns the SAME color here, used for buildings so allied bases read as one shared
    // color at a glance while individual units still show each player's own distinct color via
    // getColor() - see SelectableVisitor.getTeamColor(Selectable) for where the two get split by
    // Unit vs Building. Falls back to this player's own individual color for a player with no real
    // team (free-for-all, or team_colours somehow shorter than the team index).
    public @NonNull Vector4fc getTeamBuildingColor() {
        int team = player_info.getTeam();
        Vector4fc[] team_colours = Settings.getSettings().team_colours;
        if (team == PlayerInfo.TEAM_NEUTRAL || team < 0 || team >= team_colours.length)
            return color;
        return team_colours[team];
    }

    private boolean hold_weapons; // a computer tribe is saving for something: no new weapons for now

    public void setHoldWeapons(boolean hold) {
        hold_weapons = hold;
    }

    private @Nullable AiVariety variety; // a computer tribe under the New Tides rules

    public @Nullable AiVariety getVariety() {
        return variety;
    }

    public void setVariety(@Nullable AiVariety variety) {
        this.variety = variety;
    }

    @Override
    public void deployUnits(@NonNull Building building, @NonNull DeployType type, int num_units) {
        ordered();
        if (num_units > 0 && !(building instanceof Ship) && !locked.isEmpty() && isLocked(
                com.oddlabs.tt.model.Unlocks.keyFor(type)))
            return; // not learned yet in the campaign
        if (variety != null && num_units > 0 && !(building instanceof Ship && world.isExtended()) && isValid(
                building)) {
            num_units = variety.divert(building, type, num_units);
            if (num_units == 0)
                return; // (a computer tribe: all of them trained as other kinds)
        }
        if (isValid(building))
            building.deployUnits(type, num_units);
    }

    /** An armory or a ship is lost: its gatherers work for the next closest one from now on. */
    public void storeLost(@NonNull Building lost) {
        if (!world.isExtended())
            return;
        List<Unit> theirs = new ArrayList<>();
        for (Selectable<?> s : units.getSet())
            if (s instanceof Unit u && !u.isDead() && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getAssignedBuilding() != null && g.getAssignedBuilding().getBase() == lost.getBase())
                theirs.add(u);
        for (Unit u : theirs) {
            GatherController<?> g = (GatherController<?>) u.getPrimaryController();
            g.reassign(lost);
            if (u.getCurrentController() == g)
                u.decide(); // (on its way there with a load: it turns round now)
        }
    }

    public int getGathererCount(@NonNull Class<? extends Supply> supply_type, Building building) {
        int count = 0;
        for (Selectable<?> s : units.getSet()) {
            if (s instanceof Unit && s.getPrimaryController() instanceof GatherController<?> gather) {
                if (gather.getSupplyType() == supply_type && gather.getAssignedBuilding() == building) {
                    count++;
                }
            }
        }
        return count;
    }

    // Combined form of getGathererCount() above, computing tree/rock/iron/rubber counts for one
    // building in a SINGLE pass over this player's units, rather than four separate full scans.
    // AdvancedAI.nodeGather() previously called getGathererCount() four times per armory (once
    // per resource type), each independently re-iterating every unit this player owns - with a
    // growing army over the course of a match and potentially several under-weaponed armories
    // checked periodically, that compounded into a real, worsening cost as a match went on and
    // unit counts climbed, matching reports of stuttering that gets worse over time specifically
    // under high player/unit counts. Returns {tree, rock, iron, rubber} in that fixed order.
    public int @NonNull [] getGathererCounts(@NonNull Building building) {
        int tree = 0, rock = 0, iron = 0, rubber = 0;
        for (Selectable<?> s : units.getSet()) {
            if (s instanceof Unit && s.getPrimaryController() instanceof GatherController<?> gather
                    && gather.getAssignedBuilding() == building) {
                Class<?> type = gather.getSupplyType();
                if (type == TreeSupply.class) tree++;
                else if (type == RockSupply.class) rock++;
                else if (type == IronSupply.class) iron++;
                else if (type == RubberSupply.class) rubber++;
            }
        }
        return new int[]{tree, rock, iron, rubber};
    }

    @Override
    public void recallGatherers(@NonNull Building building, @NonNull Class<? extends Supply> supply_type, int amount) {
        if (!isValid(building)) return;

        float bx = building.getPositionX();
        float by = building.getPositionY();

        for (int i = 0; i < amount; i++) {
            Unit nearest = null;
            float nearest_dist_sq = Float.MAX_VALUE;

            for (Selectable<?> s : units.getSet()) {
                if (s instanceof Unit unit && s.getPrimaryController() instanceof GatherController<?> gather) {
                    if (gather.getSupplyType() == supply_type && gather.getAssignedBuilding() == building) {
                        float dx = s.getPositionX() - bx;
                        float dy = s.getPositionY() - by;
                        float dist_sq = dx * dx + dy * dy;
                        if (dist_sq < nearest_dist_sq) {
                            nearest_dist_sq = dist_sq;
                            nearest = unit;
                        }
                    }
                }
            }

            if (nearest != null) {
                nearest.initTarget(building, Action.DEFAULT, false);
            } else {
                break;
            }
        }
    }

    @Override
    public void createHarvesters(@NonNull Building building, int num_tree, int num_rock, int num_iron, int num_rubber) {
        if (isValid(building))
            building.createHarvesters(num_tree, num_rock, num_iron, num_rubber);
    }

    @Override
    public void buildRockWeapons(@NonNull Building building, int num_weapons, boolean infinite) {
        if (isValid(building) && !(hold_weapons && num_weapons > 0))
            building.buildWeapons(RockAxeWeapon.class, num_weapons, infinite);
    }

    @Override
    public void buildIronWeapons(@NonNull Building building, int num_weapons, boolean infinite) {
        if (isValid(building) && !(hold_weapons && num_weapons > 0))
            building.buildWeapons(IronAxeWeapon.class, num_weapons, infinite);
    }

    @Override
    public void buildRubberWeapons(@NonNull Building building, int num_weapons, boolean infinite) {
        if (isValid(building) && !(hold_weapons && num_weapons > 0))
            building.buildWeapons(RubberAxeWeapon.class, num_weapons, infinite);
    }

    @Override
    public void doMagic(@NonNull Unit chieftain, int magic) {
        if (isValid(chieftain))
            // Was clear_stack=true, which wipes the chieftain's ENTIRE controller stack before
            // casting - destroying any active Follow/Guard/Patrol/Attack order outright, not just
            // suspending it. Once MagicController finished and popped itself, there was nothing
            // left underneath to resume, so the chieftain fell back to idle - a standing order
            // silently ending the moment a player cast any spell on that chieftain. false (matching
            // every AI call site already using it - VikingChieftainAI/NativeChieftainAI/
            // AdvancedAI) instead pushes MagicController on top of whatever's currently active, so
            // the underlying order resumes normally once the spell finishes.
            chieftain.doMagic(magic, usesReferenceCommandRules()); // false for humans/AdvancedAI (see above), true (the reference's behavior) for Expert/Ultra/Fable
    }

    @Override
    public void exitTower(@NonNull Building building) {
        if (isValid(building))
            building.exitTower();
    }

    @Override
    public void standGround(@NonNull Selectable<?> @NonNull [] units) {
        for (Selectable<?> s : units) {
            if (isValid(s) && s instanceof Unit unit) {
                unit.standGround();
            }
        }
    }

    @Override
    public void trainChieftain(@NonNull Building building, boolean start) {
        if (isValid(building))
            building.trainChieftain(start);
    }

    @Override
    public void deployChieftainFromShip(@NonNull Building building) {
        if (isValid(building) && building instanceof Ship ship)
            ship.deployChieftain();
    }

    @Override
    public void placeBuilding(Selectable<?> @NonNull [] selection, int template_id, int placing_grid_x,
            int placing_grid_y, boolean queue) {
        ordered();
        if (isLocked(com.oddlabs.tt.model.Unlocks.building(template_id)))
            return;
        if (world.isExtended() && (template_id == Race.BUILDING_SHIP || !withinLimits(template_id))) // (docks build ships)
            return;
        Building building = getRace().getBuildingTemplate(template_id).create(this, placing_grid_x, placing_grid_y);
        if (variety != null)
            selection = variety.crew(selection, template_id, placing_grid_x, placing_grid_y);
        notifyOrder(building);

        // Was always initTarget() unconditionally - each shift-click repeat placement immediately took
        // over the builder(s), clearing their controller stack and abandoning whatever they were
        // already building. That meant only the LAST clicked building ever actually got worked on;
        // earlier ones were started (the Building object itself is always created here regardless) but
        // left as an abandoned foundation. queue=true appends this as a queued order instead (same
        // Age-of-Empires-style order queue already used for shift + right click move/attack orders), so
        // repeat-placed buildings get built in the exact order they were clicked.
        for (var selection1 : selection) {
            if (isValid(selection1)) {
                if (queue) {
                    selection1.enqueueTarget(building, Action.DEFAULT, false);
                } else {
                    selection1.initTarget(building, Action.DEFAULT, false);
                }
            }
        }
    }

    @Override
    public void placeBuildingFree(Selectable<?> @NonNull [] selection, int template_id, int placing_grid_x,
            int placing_grid_y, int offset_x, int offset_y, boolean queue) {
        if (isLocked(com.oddlabs.tt.model.Unlocks.building(template_id)))
            return;
        if (world.isExtended() && (template_id == Race.BUILDING_SHIP || !withinLimits(template_id))) // (docks build ships)
            return;
        Building building = getRace().getBuildingTemplate(template_id).create(this, placing_grid_x, placing_grid_y);
        if (building instanceof LandBuilding land)
            land.freeFormOffset(offset_x * .01f, offset_y * .01f);
        for (var unit : selection) {
            if (isValid(unit)) {
                if (queue)
                    unit.enqueueTarget(building, Action.DEFAULT, false);
                else
                    unit.initTarget(building, Action.DEFAULT, false);
            }
        }
    }

    @Override
    public void setRallyPoint(@NonNull Building building, @Nullable Target target) {
        if (isValid(building) && target != null) {
            building.setRallyPoint(target);
            notifyOrder(target);
        }
    }

    @Override
    public void setRallyPoint(@NonNull Building building, int grid_x, int grid_y) {
        setRallyPoint(building, new LandscapeTarget(grid_x, grid_y));
    }

    @Override
    public void setTarget(Selectable<?> @NonNull [] selection, @NonNull Target target, @NonNull Action action,
            boolean aggressive) {
        ordered();
        // Unit.setTarget asserts the target is alive. Buildings can be destroyed between the moment
        // the AI picks them and the moment the order is issued (a construction site blown up while
        // builders are walking to it), which crashed the game. Drop the order instead.
        // The target can arrive as null if it died or was removed before this order executed - nothing left to attack, so the order is simply dropped.
        if (target == null || target.isDead())
            return;
        if (variety != null && target instanceof LandBuilding site && site.getOwner() == this && !site.isComplete())
            selection = variety.crew(selection, site.getTemplate().getTemplateID(), site.getGridX(), site.getGridY());
        if (selection.length == 0) return;
        notifyOrder(target);
        for (Selectable<?> selection1 : selection) {
            if (isValid(selection1)) {
                selection1.initTarget(target, action, aggressive);
            }
        }
    }

    public void killSelection(Selectable<?> @NonNull [] selection) {
        for (Selectable<?> selection1 : selection) {
            if (selection1 != null) {
                selection1.hit(10000, 0f, 1f, this);
            }
        }
    }

    @Override
    public final void setSailingTarget(Selectable<?> @NonNull [] selection, @NonNull Target target) {
        if (selection.length == 0) return;
        notifyOrder(target);
        for (int i = 0; i < selection.length; i++) {
            if (isValid(selection[i]))
                selection[i].initTarget(target, Action.MOVE, false);
        }
    }

    @Override
    public final void setSailingTarget(Selectable<?> @NonNull [] selection, int grid_x, int grid_y) {
        if (selection.length == 0) return;
        int grid_size = world.getUnitGrid().getGridSize();
        if (grid_x < 0 || grid_x >= grid_size || grid_y < 0 || grid_y >= grid_size) return;
        Target target = new LandscapeTarget(grid_x, grid_y);
        notifyOrder(target);
        for (int i = 0; i < selection.length; i++) {
            if (isValid(selection[i]))
                selection[i].initTarget(target, Action.MOVE, false);
        }
    }

    @Override
    public void setLandscapeTarget(Selectable<?> @NonNull [] selection, int grid_x, int grid_y, @NonNull Action action,
            boolean aggressive) {
        ordered();
        if (selection.length == 0)
            return;
        int grid_size = world.getUnitGrid().getGridSize();
        if (grid_x < 0 || grid_x >= grid_size || grid_y < 0 || grid_y >= grid_size)
            return;
        notifyOrder(new LandscapeTarget(grid_x, grid_y));
        if (world.isExtended()) {
            // the place for people is the free land nearest to the click; a ship goes to the water itself, and so do
            // the ones a dock builds
            List<Selectable<?>> people = new ArrayList<>();
            for (Selectable<?> s : selection) {
                if (!(s instanceof Ship) && Shipyard.of(s) == null)
                    people.add(s);
                else if (isValid(s))
                    s.initTarget(new LandscapeTarget(grid_x, grid_y), action, aggressive);
            }
            if (people.isEmpty())
                return;
            if (people.size() < selection.length)
                selection = people.toArray(new Selectable<?>[0]);
        }
        Target[] targets = usesReferenceCommandRules() ? world.getUnitGrid().findGridTargets(grid_x, grid_y,
                selection.length, selection.length != 1) // the reference's move targets
                : computeFormationTargets(selection, grid_x, grid_y);
        for (int i = 0; i < selection.length; i++) {
            if (isValid(selection[i]) && targets[i] != null)
                selection[i].initTarget(targets[i], action, aggressive);
        }
    }

    // Was `world.getUnitGrid().findGridTargets(grid_x, grid_y, selection.length, ...)` - found N
    // valid nearby cells via spiral scan and assigned them in scan-discovery order, which is not a
    // deliberate formation shape, just whatever the scan happened to find first. Now computes real
    // formation offsets (square/diamond/circle/tight/loose, oriented toward the direction of travel)
    // and finds the nearest valid cell to EACH individual offset position - same per-target null
    // safety as the other findGridTargets calls, since any single offset can still
    // legitimately have no valid nearby cell (blocked area, map edge).
    private Target @NonNull [] computeFormationTargets(Selectable<?> @NonNull [] selection, int grid_x, int grid_y) {
        Target[] targets = new Target[selection.length];
        if (selection.length == 1) {
            targets[0] = world.getUnitGrid().findGridTargets(grid_x, grid_y, 1, false)[0];
            return targets;
        }
        // Was a bare reference to the (now-removed) Player-wide `formation` field throughout this
        // method - resolved per-order instead, from whichever units are actually being given this
        // order. See resolveFormation()'s own comment for how it picks one when the selection's
        // units don't all agree.
        Formation formation = resolveFormation(selection);
        // DEFAULT restores the original pre-formation-system behavior exactly: the nearest N valid
        // cells found by a spiral scan around the destination, assigned in whatever order the scan
        // happens to find them - no deliberate shape, no offset math at all.
        if (formation == Formation.DEFAULT) {
            return world.getUnitGrid().findGridTargets(grid_x, grid_y, selection.length, false);
        }
        float avg_x = 0f, avg_y = 0f;
        int valid_count = 0;
        for (Selectable<?> s : selection) {
            if (isValid(s)) {
                avg_x += s.getPositionX();
                avg_y += s.getPositionY();
                valid_count++;
            }
        }
        float dest_x = com.oddlabs.tt.pathfinder.UnitGrid.coordinateFromGrid(grid_x);
        float dest_y = com.oddlabs.tt.pathfinder.UnitGrid.coordinateFromGrid(grid_y);
        float facing_dx = 0f, facing_dy = 0f;
        if (valid_count > 0) {
            avg_x /= valid_count;
            avg_y /= valid_count;
            facing_dx = dest_x - avg_x;
            facing_dy = dest_y - avg_y;
        }
        var offsets = FormationLayout.computeOffsets(
                formation == Formation.BY_TYPE ? Formation.SQUARE : formation,
                selection.length, facing_dx, facing_dy);

        Integer[] selection_order = new Integer[selection.length];
        for (int i = 0; i < selection.length; i++) selection_order[i] = i;

        if (formation == Formation.BY_TYPE) {
            // Front-most offsets (highest projection onto the facing direction) go to the weakest
            // units first (by max hit points - a static, type-based toughness measure, unaffected by
            // current battle damage), with the strongest units filling in behind. Was the reverse
            // (attack-capable units front) - changed per explicit request. A stable sort preserves
            // each group's relative order otherwise, so e.g. multiple peons keep whatever order they
            // were selected in.
            float len = (float) Math.sqrt(facing_dx * facing_dx + facing_dy * facing_dy);
            float dir_x = len > 0.0001f ? facing_dx / len : 0f;
            float dir_y = len > 0.0001f ? facing_dy / len : 0f;
            offsets.sort((a, b) -> Float.compare(
                    b[0] * dir_x + b[1] * dir_y,
                    a[0] * dir_x + a[1] * dir_y));
            Arrays.sort(selection_order, (a, b) -> {
                int a_toughness = isValid(selection[a]) ? unitToughness(selection[a]) : 0;
                int b_toughness = isValid(selection[b]) ? unitToughness(selection[b]) : 0;
                return Integer.compare(a_toughness, b_toughness); // weakest (lowest) sorts first
            });
        }

        for (int i = 0; i < selection.length && i < offsets.size(); i++) {
            float[] offset = offsets.get(i);
            int unit_index = selection_order[i];
            int offset_grid_x = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(dest_x + offset[0]);
            int offset_grid_y = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(dest_y + offset[1]);
            if (offset_grid_x < 0 || offset_grid_x >= world.getUnitGrid().getGridSize() || offset_grid_y < 0
                    || offset_grid_y >= world.getUnitGrid().getGridSize()) {
                // Formation offset landed off the map edge - fall back to the plain destination point
                // instead of leaving this unit with no target at all.
                targets[unit_index] = world.getUnitGrid().findGridTargets(grid_x, grid_y, 1, false)[0];
            } else {
                targets[unit_index] = world.getUnitGrid().findGridTargets(offset_grid_x, offset_grid_y, 1, false)[0];
            }
        }
        if ((world.isExtended() || world.isFreeForm()) && formation != Formation.BY_TYPE)
            return matchTargets(selection, targets);
        return targets;
    }

    /**
     * Extended / free-form rules: hands the formation's places out so each unit goes to a near one (closest pairs
     * first) instead of in selection order, so a group doesn't cross through itself and jam on the way.
     * Grid distances and index tie-breaks: the same on every peer.
     */
    private Target @NonNull [] matchTargets(Selectable<?> @NonNull [] selection, Target @NonNull [] targets) {
        int n = selection.length;
        if (n < 2 || n > 2000)
            return targets;
        long[] keys = new long[n * n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (!isValid(selection[i]))
                continue;
            int ux = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(selection[i].getPositionX());
            int uy = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(selection[i].getPositionY());
            for (int j = 0; j < n; j++) {
                if (targets[j] == null)
                    continue;
                long dx = targets[j].getGridX() - ux, dy = targets[j].getGridY() - uy;
                keys[k++] = ((dx * dx + dy * dy) * n + i) * n + j;
            }
        }
        long[] sorted = Arrays.copyOf(keys, k);
        Arrays.sort(sorted);
        Target[] result = new Target[n];
        boolean[] unit_done = new boolean[n], target_done = new boolean[n];
        for (long key : sorted) {
            int j = (int) (key % n), i = (int) ((key / n) % n);
            if (unit_done[i] || target_done[j])
                continue;
            unit_done[i] = true;
            target_done[j] = true;
            result[i] = targets[j];
        }
        return result;
    }

    // Static, type-based "how tough is this kind of unit" measure for BY_TYPE formation ordering -
    // a unit's own max hit points (unaffected by current battle damage, unlike getHitPoints()), or 0
    // for a non-Unit (e.g. a Building somehow in the selection), which sorts to the very front along
    // with any other unrecognized/invalid entry.
    private static int unitToughness(@NonNull Selectable<?> s) {
        if (s instanceof Unit u)
            return u.getTemplate().getMaxHitPoints();
        return 0;
    }

    @Override
    public void queueTarget(Selectable<?> @NonNull [] selection, @NonNull Target target, @NonNull Action action,
            boolean aggressive) {
        // The target can arrive as null if it died or was removed before this order executed - nothing left to attack, so the order is simply dropped.
        if (target == null || target.isDead())
            return;
        for (Selectable<?> selectable : selection) {
            if (isValid(selectable))
                selectable.enqueueTarget(target, action, aggressive);
        }
    }

    @Override
    public void queueLandscapeTarget(Selectable<?> @NonNull [] selection, int grid_x, int grid_y,
            @NonNull Action action, boolean aggressive) {
        if (selection.length == 0)
            return;
        int grid_size = world.getUnitGrid().getGridSize();
        if (grid_x < 0 || grid_x >= grid_size || grid_y < 0 || grid_y >= grid_size)
            return;
        // Same formation-aware offset computation as setLandscapeTarget() above, reused here so a
        // shift-queued move order is spread the same deliberate way as a direct one.
        Target[] targets = computeFormationTargets(selection, grid_x, grid_y);
        for (int i = 0; i < selection.length; i++) {
            if (isValid(selection[i]) && targets[i] != null)
                selection[i].enqueueTarget(targets[i], action, aggressive);
        }
    }

    /** Set while the ObjectiveDirector gives this AI player's held units their orders. */
    private boolean directing;

    public void setDirecting(boolean directing) {
        this.directing = directing;
    }

    private boolean isValid(@Nullable Selectable<?> s) {
        // units held for a game-mode objective take orders only from the ObjectiveDirector, not from the AI
        if (s instanceof Unit held && held.isObjectiveHold() && !directing && getAI() != null)
            return false;
        // A mounted unit (inside a building or aboard a ship) cannot accept orders - Unit.setTarget
        // asserts on it, which crashed the game when the AI drafted garrisoned units into a defense
        // group.
        if (s instanceof Unit unit && unit.isMounted())
            return false;
        if (s == null || s.isDead())
            return false;
        if (s.getOwner() == this)
            return true;
        // Was strictly getOwner() == this - every order-issuing method here (setTarget,
        // setLandscapeTarget, deployUnits, buildRockWeapons, trainChieftain, ...) funnels through
        // this one check, so that strict form silently rejected EVERY command aimed at an ally's
        // building or unit even once SelectionDelegate/SelectionArmy started letting them be
        // selected and shown in the UI - the click would appear to do something (the button existed,
        // the selection updated) but the actual order never applied, which looks exactly like "the
        // AI is fighting my commands" from the outside: nothing this player does to that
        // selectable ever sticks, because it silently never took effect in the first place, and
        // the owning AI's own logic (never told otherwise) just keeps right on making its own
        // decisions for it uninterrupted. Now accepts anything owned by an ally (not an enemy)
        // too - both units and buildings, since the request was for genuine control of teammates'
        // stuff, not just buildings.
        if (isEnemy(s.getOwner()))
            return false;
        // This IS a cross-player order taking effect - record it on the selectable itself so its
        // owning AdvancedAI can recognize "a human teammate just directly controlled this" and
        // hold off reassigning it for a while (see Selectable.human_override_until_tick's own
        // comment for the full reasoning and why this needs to exist at all). Every order-issuing
        // method funnels through this one check, so this is the single place that needs to record
        // it - nothing else does.
        s.setHumanOverrideUntilTick(world.getTick() + HUMAN_OVERRIDE_TICKS);
        return true;
    }

    // How long (in world ticks) a unit or building stays "recently human-overridden" after a
    // teammate directly commands it - see isValid()'s own comment above for why this exists.
    private static final int HUMAN_OVERRIDE_TICKS = 300;

    public float getStartX() {
        float believed = FogOfWar.active ? FogOfWar.believedStart(this, 0) : Float.NaN;
        return Float.isNaN(believed) ? start_x : believed;
    }

    /** Where the tribe really started, whatever the computer player that is thinking believes. */
    public float realStartX() {
        return start_x;
    }

    public float realStartY() {
        return start_y;
    }

    public void setStartX(float x) {
        start_x = x;
    }

    public float getStartY() {
        float believed = FogOfWar.active ? FogOfWar.believedStart(this, 1) : Float.NaN;
        return Float.isNaN(believed) ? start_y : believed;
    }

    public void setStartY(float y) {
        start_y = y;
    }

    public boolean isEnemy(@NonNull Player other_player) {
        if (other_player.player_info.getTeam() == PlayerInfo.TEAM_NEUTRAL
                || this.player_info.getTeam() == PlayerInfo.TEAM_NEUTRAL) {
            return false;
        }
        return other_player.player_info.getTeam() != this.player_info.getTeam();
    }

    // Whether other_player is a teammate of this player (same non-neutral team), including this
    // player itself. Mirrors isEnemy() above and teamHasBuilding()'s team-comparison pattern -
    // added so friendly, team-wide effects (Chiefs Courage - see Unit.triggerChiefsCourage()) have
    // a single reusable place to check "is this player one of mine or my teammate's".
    public boolean isAlly(@NonNull Player other_player) {
        if (other_player == this) // a player always counts as their own ally
            return true;
        if (this.player_info.getTeam() == PlayerInfo.TEAM_NEUTRAL // neutral players have no teammates, same exclusion isEnemy() uses
                || other_player.player_info.getTeam() == PlayerInfo.TEAM_NEUTRAL) {
            return false;
        }
        return other_player.player_info.getTeam() == this.player_info.getTeam();
    }

    public boolean teamHasBuilding() {
        for (Player player : world.getPlayers()) {
            if (player.getPlayerInfo().getTeam() == player_info.getTeam()
                    && player.getBuildingCountContainer().getNumSupplies() > 0) {
                return true;
            }
        }
        return false;
    }

    public @NonNull Army getUnits() {
        Army known = FogOfWar.active ? FogOfWar.unitsFor(this) : null;
        return known != null ? known : units;
    }

    /** All of the tribe's units and buildings, whatever the computer player that is thinking knows of them. */
    public @NonNull Army realUnits() {
        return units;
    }

    public @NonNull Selectable<?> @NonNull [] @NonNull [] classifyUnits() {
        // A plain loop: the AIs sort their tribes many times a second, and a stream makes several objects per unit.
        Map<String, List<Selectable<?>>> map = new LinkedHashMap<>();
        String last_key = null;
        List<Selectable<?>> last = null;
        for (Selectable<?> u : units.getSet()) {
            String key = u.getPrimaryController().getKey(u.getAbilities().getAbilities());
            if (last == null || !key.equals(last_key)) {
                last = map.computeIfAbsent(key, k -> new ArrayList<>());
                last_key = key;
            }
            last.add(u);
        }
        Selectable<?>[][] lists = new Selectable<?>[map.size()][];
        int i = 0;
        for (List<Selectable<?>> list : map.values())
            lists[i++] = list.toArray(new Selectable<?>[0]);
        return lists;
    }

    public void magicCast() {
        magics++;
    }

    public int getMagics() {
        return magics;
    }

    public void weaponThrown() {
        weapons_thrown++;
    }

    public int getWeaponsThrown() {
        return weapons_thrown;
    }

    public void unitMoved() {
        units_moved++;
    }

    public int getUnitsMoved() {
        return units_moved;
    }

    public void unitLost() {
        units_lost++;
    }

    public int getUnitsLost() {
        return units_lost;
    }

    public void buildingLost() {
        buildings_lost++;
    }

    public int getBuildingsLost() {
        return buildings_lost;
    }

    public void unitKilled() {
        units_killed++;
    }

    public int getUnitsKilled() {
        return units_killed;
    }

    public void buildingDestroyed() {
        buildings_destroyed++;
    }

    public int getBuildingsDestroyed() {
        return buildings_destroyed;
    }

    public void harvested(@NonNull Class<? extends Supply> type) {
        if (type == TreeSupply.class) {
            tree_harvested++;
        } else if (type == RockSupply.class) {
            rock_harvested++;
        } else if (type == IronSupply.class) {
            iron_harvested++;
        } else if (type == RubberSupply.class) {
            rubber_harvested++;
        } else if (com.oddlabs.tt.model.ExtendedResources.isRare(type)) {
            rare_harvested[com.oddlabs.tt.model.ExtendedResources.rareIndex(type)]++;
        } else
            throw new RuntimeException();
    }

    private int element = ElementalTribe.NONE;
    private int favours, favours_at; // Elements: what helps this tribe here and now, and since when

    /** An elemental tribe has units, spells and strengths of its own (see {@link ElementalTribe}). */
    public boolean isElemental() {
        return element != ElementalTribe.NONE;
    }

    public int getElement() {
        return element;
    }

    public void setElement(int element) {
        if (this.element == element)
            return;
        this.element = element;
        if (world.isExtended())
            for (Selectable<?> s : units.getSet())
                if (s instanceof Unit u)
                    u.resetStats();
    }

    /** Makes this an elemental tribe: its blows, armor and reach are two steps ahead from the start. */
    public void makeElemental(int element) {
        setElement(element);
        for (int u : new int[]{ResearchContainer.RACE_1, ResearchContainer.ARMOR, ResearchContainer.RANGE})
            for (int l = 0; l < 2 && getUpgradeLevel(u) < ResearchContainer.MAX_LEVEL; l++)
                upgrade(u);
    }

    public int getFavours() {
        return favours;
    }

    public int getFavoursAt() {
        return favours_at;
    }

    public void setFavours(int favours, int at) {
        this.favours = favours;
        this.favours_at = at;
    }

    /** Extended rules: gold, crystal, herbs and coal gathered (ExtendedResources.RARE order). */
    public int getRareHarvested(int rare_index) {
        return rare_harvested[rare_index];
    }

    public int getTreeHarvested() {
        return tree_harvested;
    }

    public int getRockHarvested() {
        return rock_harvested;
    }

    public int getIronHarvested() {
        return iron_harvested;
    }

    public int getRubberHarvested() {
        return rubber_harvested;
    }
}
