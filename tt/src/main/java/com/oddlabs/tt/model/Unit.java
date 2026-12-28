package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.Hills;
import com.oddlabs.geometry.AnimationInfo;
import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.landscape.LandscapeTarget;
import com.oddlabs.tt.model.behaviour.Controller;
import com.oddlabs.tt.model.behaviour.DefendController;
import com.oddlabs.tt.model.behaviour.DieBehaviour;
import com.oddlabs.tt.model.behaviour.DieController;
import com.oddlabs.tt.model.behaviour.EnterController;
import com.oddlabs.tt.model.behaviour.FollowController;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.GuardController;
import com.oddlabs.tt.model.behaviour.HuntController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.MagicController;
import com.oddlabs.tt.model.behaviour.PatrolController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.model.behaviour.ShipAttackController;
import com.oddlabs.tt.model.behaviour.SittingController;
import com.oddlabs.tt.model.behaviour.StunBehaviour;
import com.oddlabs.tt.model.behaviour.StunController;
import com.oddlabs.tt.model.behaviour.WalkBehaviour;
import com.oddlabs.tt.model.behaviour.WalkController;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.IronSpearWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RockSpearWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberSpearWeapon;
import com.oddlabs.tt.model.weapon.WeaponFactory;
import com.oddlabs.tt.particle.BalancedParametricEmitter;
import com.oddlabs.tt.particle.StunFunction;
import com.oddlabs.tt.pathfinder.Movable;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.PathFinder;
import com.oddlabs.tt.pathfinder.PathTracker;
import com.oddlabs.tt.pathfinder.Region;
import com.oddlabs.tt.pathfinder.TargetRegionFinder;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.util.Target;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Unit extends Selectable<UnitTemplate> implements Occupant, Movable {

    private static final float IDLE_SPEED = 1f / 2.5f;
    private static final float TRANSPORT_SPEED_SCALE = 4f / 5f;

    private static final int PENALTY_INCREMENT = 3;
    private static final int INITIAL_PATH_PENALTY = 5;
    public static final float[] MAX_MAGIC_ENERGY = new float[]{40f, 70f, 90f, 60f, 75f, 80f}; // 6th = Healing Rain / Fire Storm: 4th = War Cry / Spirit Dance;//{40f, 70f, 90f}
    // Only used for the array's LENGTH now (how many magic slots exist) - the actual per-slot cost
    // VALUES are customizable, read from World instead (see getMagicCost() below), so this array's
    // own values are effectively just the fallback defaults if something reads it directly.

    private float getMagicCost(int index) {
        return switch (index) {
            case 0 -> getOwner().getWorld().getMagic1Cost();
            case 1 -> getOwner().getWorld().getMagic2Cost();
            case 2 -> getOwner().getWorld().getMagic3Cost();
            default -> getOwner().getWorld().getExtraMagicCost(index); // the extended magics' cost from the setup
        };
    }

    // One active Chiefs Courage buff instance on this unit. Multiple can be active at once
    // (stacking - see applyCourageBuff()/recomputeCourageTotals()) instead of a second trigger just
    // overwriting whatever buff was already running. speed_mult/attack_speed_mult/combat_mult are
    // stored as absolute multipliers (matching applyCourageBuff()'s existing parameter shape), but
    // recomputeCourageTotals() sums the BONUS portion (value - 1) of each active stack rather than
    // multiplying the multipliers together - multiplying several ~2.5x multipliers together would
    // explode exponentially once stacking is allowed.
    private static final class CourageStack {
        float time_remaining; // ticked down independently per stack in doAnimate(), see below
        final float speed_mult;
        final float range_bonus;
        final float attack_speed_mult;
        final float combat_mult;
        final float cooldown_reduction;
        final boolean chiefs; // the Chief's Courage itself, and not an aura, a spell or a war cry

        CourageStack(float duration, float speed_mult, float range_bonus, float attack_speed_mult,
                float combat_mult, float cooldown_reduction, boolean chiefs) {
            this.time_remaining = duration;
            this.speed_mult = speed_mult;
            this.range_bonus = range_bonus;
            this.attack_speed_mult = attack_speed_mult;
            this.combat_mult = combat_mult;
            this.cooldown_reduction = cooldown_reduction;
            this.chiefs = chiefs;
        }
    }

    // Every currently-active Chiefs Courage buff instance on this unit. A new trigger pushes an
    // ADDITIONAL stack here (see applyCourageBuff()) instead of overwriting whatever was already
    // active, so casting magic again before the previous buff expires stacks on top of it.
    private final List<CourageStack> courage_stacks = new ArrayList<>();

    // Combined totals across every currently-active courage stack, recomputed by
    // recomputeCourageTotals() whenever a stack is added or one expires. These are exactly the
    // fields the rest of the class (getCourageAttackSpeedMultiplier(), getMetersPerSecond(),
    // doAnimate()'s magic-regen loop, etc.) already reads, so nothing downstream needs to change.
    private float courage_time_remaining = 0f;
    private float courage_speed_mult = 1f;
    private float courage_range_bonus = 0f;
    private float courage_attack_speed_mult = 1f;
    private float courage_combat_mult = 1f;
    // Fraction by which this unit's magic energy regen rate is boosted while Chiefs Courage is
    // active - see doAnimate()'s magic-energy loop for where this is actually applied, and
    // triggerChiefsCourage() for how it reaches allies too (not just the caster's own army, unlike
    // the combat buff fields above).
    private float courage_cooldown_reduction = 0f;

    private static final float[] COURAGE_DURATION = new float[]{6f, 9f, 16f}; // indexed by magic_index
    private static final float COURAGE_SPEED_MULT = 2.5f; // og 1.3
    private static final float COURAGE_RANGE_BONUS = 5f; // og 3
    private static final float COURAGE_ATTACK_SPEED_MULT = 2.5f; // og 1.23
    private static final float COURAGE_COMBAT_MULT = 1.75f; // og 1.15
    // New Tides: it grows with every use, but is always over some time before the chieftain can call for it again
    private static final float COURAGE_LONGEST = Player.CHIEFS_COURAGE_COOLDOWN_SECONDS - 10f;
    // Flat magic-cooldown-reduction fraction Chiefs Courage grants to the caster's own army AND
    // their allies (via the ally loop in triggerChiefsCourage()) - see that method's own comments
    // for why this is deliberately NOT part of the escalating buff set.
    private static final float COOLDOWN_REDUCTION = 0.03f;
    // Chiefs Courage now only affects allied units within this radius (world units, same scale as
    // ConvertFactory's ~30f hit_radius) of the casting chieftain, instead of unconditionally
    // buffing every allied unit on the entire map regardless of distance.
    private static final float COURAGE_RADIUS = 80f;

    private float stuck_check_x = Float.NaN;
    private float stuck_check_y = Float.NaN;
    private float stuck_time = 0f;
    // The resource this gatherer last got stuck trying to reach (see GatherController.onStuck()): SupplyFinder skips it
    // so the peon goes somewhere else instead of straight back. Cleared once it starts harvesting anywhere.
    private @Nullable Supply avoided_supply;

    public @Nullable Supply getAvoidedSupply() {
        return avoided_supply;
    }

    public void setAvoidedSupply(@Nullable Supply supply) {
        this.avoided_supply = supply;
    }

    private static final float GATHER_STUCK_DIST_SQ = 4f;
    private static final float GATHER_STUCK_SECONDS = 3f;
    // Separate, longer threshold for the general "any unit, any controller" case below - popping
    // the controller entirely (the generic fallback when a controller doesn't handle onStuck()
    // itself) is a more drastic action than gathering's own "just pick a different resource node",
    // so this stays more conservative to avoid a large group's normal, brief traffic-jam-style
    // congestion while walking together being mistaken for genuinely stuck.
    private static final float GENERAL_STUCK_SECONDS = 5f; // og 8

    public static class Animation { // pure constants holder, never instantiated as an inner class instance; made static per errorprone ClassCanBeStatic warning
        public static final int IDLING = 0;
        public static final int MOVING = 1;
        public static final int THROWING = 2;
        public static final int DYING = 3;
        public static final int MAGIC = 4;
        public static final int THOR = 5;
        public static final int SITTING = 4;
        public static final int STEERING = 5;
        public static final int ROWING_RIGHT = 6;
        public static final int ROWING_LEFT = 7;
    }

    public static final int SPEAR_RELEASE_FRAME = 29;
    public static final int NO_ATTACHMENT = -1;

    private final @Nullable UnitSupplyContainer supply_container;
    private final @NonNull List<SpriteKey> attachments = new ArrayList<>(1); // render-only, never part of the sim
    private final @Nullable String name;
    private final @NonNull PathTracker path_tracker;
    private final float[] magic_energy = new float[MAX_MAGIC_ENERGY.length];
    // Set only on a converted chieftain whose ORIGINAL race differs from the recipient player's own
    // race (see Convert.java) - lets that specific unit cast spells from its own original race instead
    // of always using getOwner().getRace(), which is what actually makes "convert an opposite-race
    // chief -> can use magic from both races" work: your own chieftain still casts your race's spells,
    // and the converted one casts its original race's spells, both selectable and castable normally.
    // Stored as a plain race INDEX (RacesResources.RACE_VIKINGS/RACE_NATIVES) rather than a Race
    // object, since the chief health multiplier (getEffectiveMaxHitPoints() below) also needs an
    // index to look up World.getChiefHealthMultiplier(int), and re-deriving an index from a Race
    // object isn't possible (Race itself doesn't store its own index). -1 means no override.
    private int magic_race_override_index = -1;
    private int last_magic_index = -1;

    private @Nullable BalancedParametricEmitter stun_marker;
    private int hit_points;
    private float @Nullable [] nt_row; // this unit's New Tides stats row (NewTidesStats), looked up once
    private boolean nt_known;
    private int shaman_kind; // extended: 0 = not checked yet, -1 = no, 1 = Natives' Shaman, 2 = Vikings' Skald
    private @Nullable ShamanAura shaman_aura;
    private @Nullable Afflictions afflictions; // poison / fire / the Spirit Lodge's ward
    private float remedy_timer; // Herbal Remedies
    private float time_since_damage = 0f;
    // -1f sentinel means "not yet eligible/started" - mirrors the old AdvancedAI-only
    // chieftain_heal_timers Map's absence-check (a chieftain with no entry yet), but as a per-unit
    // field instead of a per-player Map entry, since this now needs to run for every chieftain
    // regardless of which player (human or AI) controls it - see doAnimate() below.
    private float chieftain_heal_timer = -1f;
    private @NonNull int animation = Animation.IDLING;
    private float anim_speed;
    private float anim_time;
    private int path_penalty;
    private boolean imaginary;
    private boolean counted; // against its tribe's unit limit
    /**
     * unit is in a tower
     */
    private boolean mounted;
    private boolean on_ship = false;
    private float mount_offset = 0;
    private Building mounted_building;
    private float range_bonus;
    private float ship_reach;

    public Unit(@NonNull Player owner, float x, float y, @Nullable Target rally_point,
            @NonNull UnitTemplate unit_template) {
        this(owner, x, y, rally_point, unit_template, null);
    }

    public Unit(@NonNull Player owner, float x, float y, @Nullable Target rally_point,
            @NonNull UnitTemplate unit_template, @Nullable String name) {
        this(owner, x, y, rally_point, unit_template, name, true);
    }

    public Unit(@NonNull Player owner, float x, float y, @Nullable Target rally_point,
            @NonNull UnitTemplate unit_template, @Nullable String name, boolean notify_by_chieftain) {
        this(owner, x, y, rally_point, unit_template, name, notify_by_chieftain, false);
    }

    public Unit(@NonNull Player owner, float x, float y, @Nullable Target rally_point,
            @NonNull UnitTemplate unit_template, @Nullable String name, boolean notify_by_chieftain,
            boolean checkerboard_positions_only) {
        this(owner, x, y, rally_point, unit_template, name, notify_by_chieftain, checkerboard_positions_only, false);
    }

    /**
     * This unit's max HP after applying the chief health-by-race multiplier, for chieftains only -
     * regular units are unaffected (returns the template's base value unchanged). Uses this unit's own
     * EFFECTIVE race (the magic race override if one is set, matching doMagic()'s casting-race logic,
     * or the owner's race otherwise) so a converted chieftain is multiplied by its own original race's
     * setting, not its new owner's. Deliberately a live method, not a cached field, since a converted
     * chieftain's override is only set AFTER construction (see Convert.java) - this always reflects
     * the current override state rather than whatever was true at spawn time.
     */
    /** This unit's row of New Tides stats (NewTidesStats), null in classic games. */
    private @Nullable Player killed_by;

    /** Whose blow ended it, null while it lives or when nobody's did. */
    public @Nullable Player getKilledBy() {
        return killed_by;
    }

    public @Nullable Building getMountedBuilding() {
        return mounted_building;
    }

    /** Its owner became an elemental tribe after it was made: that tribe's stats, at the same share of health. */
    public void resetStats() {
        int before = getEffectiveMaxHitPoints();
        nt_known = false;
        nt_row = null;
        int now = getEffectiveMaxHitPoints();
        if (before > 0 && hit_points > 0 && now != before)
            hit_points = Math.max(1, hit_points * now / before);
    }

    public final float @Nullable [] newTidesRow() {
        if (!nt_known) {
            nt_known = true;
            if (getOwner().getWorld().isExtended() && getOwner().getWorld().getRacesResources() != null) {
                nt_row = ElementalTribe.rowOf(this);
                if (nt_row == null)
                    nt_row = NewTidesStats.lookup(getOwner().getWorld().getRacesResources(), getTemplate());
            }
        }
        return nt_row;
    }

    // for the Zombies mode: was the last blow an ordinary one? Those struck down by a chieftain, a god, a special
    // unit or weapon, or by magic (fire and poison too) stay down. Only an ordinary blow sets plain_blow, and only while it lands.
    public static boolean plain_blow;
    public boolean felled_plainly;

    public boolean felledPlainly() {
        return felled_plainly;
    }

    public boolean strikesPlainly() {
        if (getGodKind() != GodPowers.NONE) {
            return false;
        }
        Race race = getOwner().getRace();
        Object t = getTemplate();
        return (t == race.getUnitTemplate(Race.UNIT_PEON)) || (t == race.getUnitTemplate(Race.UNIT_WARRIOR_ROCK))
                || (t == race.getUnitTemplate(Race.UNIT_WARRIOR_IRON)) || (t == race.getUnitTemplate(
                        Race.UNIT_WARRIOR_RUBBER));
    }

    public final int getEffectiveMaxHitPoints() {
        int base = getTemplate().getMaxHitPoints();
        if (!getAbilities().hasAbilities(Abilities.MAGIC)) {
            boolean ext = getOwner().getWorld().isExtended();
            float[] row = ext ? newTidesRow() : null; // New Tides health from NewTidesStats
            if (row != null && row[NewTidesStats.HEALTH] > 0f) {
                int health = Math.round(row[NewTidesStats.HEALTH]);
                if (god_kind > 0)
                    health += (GodPowers.bonusHitPoints(this, god_kind) / 4) * 4;
                if (getEliteKind() == ElitePowers.KNIGHT)
                    return ElitePowers.hitPoints(this, health + getOwner().getUpgradeLevel(ResearchContainer.ARMOR));
                return health + (getAbilities().isWarrior() ? getOwner().getUpgradeLevel(
                        ResearchContainer.ARMOR) : getAbilities().hasAbilities(
                                Abilities.HARVEST) ? getOwner().getUpgradeLevel(ResearchContainer.STURDY) : 0);
            }
            if (ext && god_kind > 0) // each kill makes a god tougher
                base = base + GodPowers.bonusHitPoints(this, god_kind) / 4;
            if (ext && getEliteKind() == ElitePowers.KNIGHT) // Hardened
                return ElitePowers.hitPoints(this, base * 4 + getOwner().getUpgradeLevel(ResearchContainer.ARMOR));
            return getAbilities().isWarrior() ? base * (ext ? 4 : 1) + getOwner().getUpgradeLevel(
                    ResearchContainer.ARMOR) // armor upgrade; warriors 4x health (was 2x), melee warriors too
                    : base * (ext ? 2 : 1) + (getAbilities().hasAbilities(
                            Abilities.HARVEST) ? getOwner().getUpgradeLevel(ResearchContainer.STURDY) : 0); // every other non-chief unit 2x health; sturdy peons
        }
        int race_index = magic_race_override_index >= 0 ? magic_race_override_index : getOwner().getPlayerInfo().getRace();
        int vigor = getOwner().getUpgradeLevel(ResearchContainer.VIGOR); // chieftain's vigor
        if (vigor > 0)
            return Math.round(base * getOwner().getWorld().getChiefHealthMultiplier(race_index) * (1f + .25f * vigor));
        return Math.round(base * getOwner().getWorld().getChiefHealthMultiplier(race_index));
    }

    public Unit(@NonNull Player owner, float x, float y, @Nullable Target rally_point,
            @NonNull UnitTemplate unit_template, @Nullable String name, boolean notify_by_chieftain,
            boolean checkerboard_positions_only, boolean imaginary) {
        super(owner, unit_template);
        this.name = name;
        this.imaginary = imaginary;
        if (unit_template == owner.getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN))
            chief_serial = owner.nextChiefSerial();
        getAbilities().addAbilities(unit_template.getAbilities());
        register();
        hit_points = getEffectiveMaxHitPoints();
        this.path_tracker = new PathTracker(getUnitGrid(), this);
        UnitSupplyContainerFactory factory = unit_template.getUnitSupplyContainerFactory();
        supply_container = factory != null ? (UnitSupplyContainer) factory.createContainer(this) : null;
        for (String slot : unit_template.getDefaultAttachments()) {
            setAttachment(slot, 0);
        }

        if (!imaginary) {
            findInitialPosition(
                    UnitGrid.toGridCoordinate(x),
                    UnitGrid.toGridCoordinate(y),
                    checkerboard_positions_only,
                    -1);
        }

        pushController(new IdleController(this, new AttackScanFilter(getOwner(), AttackScanFilter.UNIT_RANGE), true));
        if (!getAbilities().hasAbilities(Abilities.MAGIC) && !imaginary) {
            // The game modes may raise units past the tribe's limit (a wave, the dead): those are not counted.
            counted = getOwner().getUnitCountContainer().increaseSupply(1) == 1;
        } else if (notify_by_chieftain) {
            owner.getWorld().getNotificationListener().newSelectableNotification(this);
        }
        if (rally_point != null) {
            Target unit_target;
            if (rally_point instanceof LandscapeTarget) {
                UnitGrid grid = getUnitGrid();
                List<Target> temp_occupants = new ArrayList<>();
                boolean spread = getOwner().getWorld().isExtended(); // deployed units stand a cell apart
                for (var s : getOwner().getUnits().getSet()) {
                    if (s.getCurrentController() instanceof WalkController) {
                        Target target = ((WalkController) s.getCurrentController()).getTarget();
                        for (int oy = spread ? -1 : 0; oy <= (spread ? 1 : 0); oy++)
                            for (int ox = spread ? -1 : 0; ox <= (spread ? 1 : 0); ox++) {
                                int tx = target.getGridX() + ox, ty = target.getGridY() + oy;
                                if (tx < 0 || ty < 0 || tx >= grid.getGridSize() || ty >= grid.getGridSize())
                                    continue;
                                if (!grid.isGridOccupied(tx, ty)) {
                                    grid.occupyGrid(tx, ty, this);
                                    temp_occupants.add(new LandscapeTarget(tx, ty));
                                }
                            }
                    }
                }
                Target found_target = grid.findGridTargets(rally_point.getGridX(), rally_point.getGridY(), 1, true)[0];
                // findGridTargets(...)[0] can legitimately return null when no valid, unoccupied cell is
                // found near the rally point. Falling back to the raw rally_point itself - the same
                // fallback the non-LandscapeTarget branch below already uses - instead of crashing unit
                // spawn/deployment entirely.
                unit_target = found_target != null ? found_target : rally_point;
                for (Target target : temp_occupants) {
                    grid.freeGrid(target.getGridX(), target.getGridY(), this);
                }
            } else
                unit_target = rally_point;

            boolean aggressive = unit_template.getAbilities().isWarrior(); // melee warriors too
            setTarget(unit_target, Action.DEFAULT, aggressive);
        }
    }

    @Override
    protected @NonNull Unit self() {
        return this;
    }

    @Override
    protected final float getZError() {
        if (on_ship) {
            return 0.0f;
        } else {
            return getLandscapeError();
        }
    }

    @Override
    public final void visit(@NonNull ElementVisitor visitor) {
        visitor.visitUnit(this);
    }

    public final @Nullable UnitSupplyContainer getSupplyContainer() {
        return supply_container;
    }

    public final @NonNull List<SpriteKey> getAttachments() {
        return attachments;
    }

    /**
     * Position of the item this unit shows in a slot, or {@link #NO_ATTACHMENT}. Render-only.
     */
    public final int getAttachment(@NonNull String slot) {
        int index = 0;
        for (SpriteKey key : getTemplate().getAttachments().getOrDefault(slot, Map.of()).values()) {
            if (attachments.contains(key))
                return index;
            index++;
        }
        return NO_ATTACHMENT;
    }

    /**
     * Show the item at that position in a slot; any other position leaves the slot empty. Render-only.
     */
    public final void setAttachment(@NonNull String slot, int index) {
        int i = 0;
        for (SpriteKey key : getTemplate().getAttachments().getOrDefault(slot, Map.of()).values()) {
            attachments.remove(key);
            if (i++ == index)
                attachments.add(key);
        }
    }

    @Override
    public final String toString() {
        if (!isDead())
            return "Unit: " + hashCode() + " | getOwner() = " + getOwner() + " | mounted = " + mounted + " | getGridX() = " + getGridX() + " | getGridY() = " + getGridY();
        else
            return super.toString();
    }

    // Was updateGatherStuckCheck(), and its very first line required getPrimaryController()
    // instanceof GatherController - meaning stuck detection only ever existed for peons actively
    // gathering, and every other activity (warriors walking to attack, units following, entering
    // a building, any plain move) had no stuck detection or recovery at all, matching reports of
    // units getting stuck and never getting themselves unstuck. Now applies to any moving unit
    // regardless of controller type: onStuck() (see Controller's own comment) lets a specific
    // controller like GatherController keep handling it its own way (picking a different resource
    // node), and reports back whether it did; if not (the base no-op default, which is every
    // controller except GatherController), popController() is applied as a generic fallback so
    // the unit abandons whatever specific sub-task has it stuck rather than standing there
    // indefinitely - it falls back to whatever's beneath on its controller stack, or goes idle if
    // nothing is. Uses the longer GENERAL_STUCK_SECONDS threshold for that generic fallback
    // specifically (gathering's own recovery, being cheaper/safer, still fires at the original,
    // shorter GATHER_STUCK_SECONDS via the same accumulated stuck_time).
    private void updateStuckCheck(float t) {
        // The Expert, Ultra and Fable AIs were written against the reference project, which has no stuck
        // handling at all - they manage their own units. Cancelling their orders here left those units idle:
        // a big army queuing through a gap moves less than GATHER_STUCK_DIST_SQ in GENERAL_STUCK_SECONDS and
        // looks exactly like "stuck", and the AI still believed the units were on their way, so they stood
        // around until something attacked them. (The gather branch also reassigned their peons to other
        // resources behind the AI's back.) Humans and AdvancedAI keep this check.
        // Narrowed: originally skipped everything for these AIs, which also dropped the gatherer part below - a
        // peon stuck at a crowded resource gets sent to a different one (GatherController.onStuck()), the fix for
        // gatherers piling up - so the new AIs' peons piled up again. Only the general "cancel a stuck order"
        // fallback is skipped for them now; their AIs manage their own armies.
        // Dead or standing still: nothing to check. Must come first - getPrimaryController() asserts the unit is alive,
        // and a unit can die earlier in the same tick. (The original check below was only safe because isMoving() came
        // first; the reference-AI line after this called getPrimaryController() unguarded and crashed the game the
        // first time one of those AIs lost a unit.)
        if (isDead() || !isMoving()) {
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            return;
        }
        if (getOwner().usesReferenceCommandRules() && !(getPrimaryController() instanceof GatherController<?>)) {
            if (getOwner().getWorld().isExtended() && (arrivedInCrowd(t) || lateForSite(t) || nothingToRepair(t)))
                return;
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            return;
        }
        if (!(isMoving() && getPrimaryController() != null)) {
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            return;
        }
        float x = getPositionX();
        float y = getPositionY();
        if (Float.isNaN(stuck_check_x)) {
            stuck_check_x = x;
            stuck_check_y = y;
            return;
        }
        float dx = x - stuck_check_x;
        float dy = y - stuck_check_y;
        if (dx * dx + dy * dy < GATHER_STUCK_DIST_SQ) {
            stuck_time += t;
            boolean is_gathering = getPrimaryController() instanceof GatherController<?>;
            float threshold = is_gathering ? GATHER_STUCK_SECONDS : GENERAL_STUCK_SECONDS;
            if (stuck_time > threshold && isInterruptible()) {
                if (!getPrimaryController().onStuck()) {
                    popController(); // generic fallback; see this method's own comment
                }
                stuck_time = 0f;
                stuck_check_x = x;
                stuck_check_y = y;
            }
        } else {
            stuck_check_x = x;
            stuck_check_y = y;
            stuck_time = 0f;
        }
    }

    // New Tides: on his way to lay a building that somebody else has laid in the meantime, or where
    // another one stands by now. It stands where he wants to
    // go, so he never got there and stood beside it for the rest of the match; now he helps to build it.
    public boolean lateForSite(float t) {
        if (!(getPrimaryController() instanceof PlaceBuildingController pc) || getCurrentController() != pc
                || pc.getBuilding().isDead())
            return false;
        float x = getPositionX();
        float y = getPositionY();
        if (Float.isNaN(stuck_check_x) || x != stuck_check_x || y != stuck_check_y) {
            stuck_check_x = x;
            stuck_check_y = y;
            stuck_time = 0f;
            return true;
        }
        stuck_time += t;
        if (pc.getBuilding().isPlaced() ? stuck_time > 1.5f : stuck_time > 6f) {
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            if (pc.getBuilding().isPlaced()) {
                swapController(new RepairController(this, pc.getBuilding()));
            } else if (!pc.getBuilding().isPlacingLegal()) {
                popController();   // (something else stands there now)
            }
        }
        return true;
    }

    // New Tides: the building he can't get to for the crowd is done, or (computer tribes) has more than enough hands
    public boolean nothingToRepair(float t) {
        if (!(getPrimaryController() instanceof RepairController rc) || getCurrentController() != rc || !isMoving()
                || rc.getBuilding().isDead())
            return false;
        float x = getPositionX();
        float y = getPositionY();
        if (Float.isNaN(stuck_check_x) || x != stuck_check_x || y != stuck_check_y) {
            stuck_check_x = x;
            stuck_check_y = y;
            stuck_time = 0f;
            return true;
        }
        stuck_time += t;
        boolean done = rc.getBuilding().isComplete() && !rc.getBuilding().isDamaged();
        if (stuck_time > (done ? 1.5f : 8f) && (done || getOwner().getAI() != null)) {
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            if (getOwner().getAI() != null || !rc.nextSite()) {
                popController();
            }
        }
        return true;
    }

    /**
     * TT2: an Expert / Ultra / Fable / Gauntlet unit walking to a rally point or an attack spot that has got within a
     * few cells of it and then stood in the crowd there for a few seconds has arrived - the cells round the goal are
     * taken and it would otherwise tread on the spot for good (the training matches found a fifth of these AIs'
     * walking warriors doing that). It stops, as if it had got there. Their other orders stay their AIs' business.
     */
    private boolean arrivedInCrowd(float t) {
        if (!(getPrimaryController() instanceof com.oddlabs.tt.model.behaviour.WalkController walk))
            return false;
        float dx = walk.getTarget().getPositionX() - getPositionX(),
                dy = walk.getTarget().getPositionY() - getPositionY();
        if (dx * dx + dy * dy > CROWD_ARRIVAL_DIST * CROWD_ARRIVAL_DIST)
            return false;
        float x = getPositionX(), y = getPositionY();
        if (Float.isNaN(stuck_check_x)) {
            stuck_check_x = x;
            stuck_check_y = y;
            stuck_time = 0f;
            return true;
        }
        float mx = x - stuck_check_x, my = y - stuck_check_y;
        if (mx * mx + my * my >= GATHER_STUCK_DIST_SQ) {
            stuck_check_x = x;
            stuck_check_y = y;
            stuck_time = 0f;
            return true;
        }
        stuck_time += t;
        if (stuck_time > CROWD_ARRIVAL_SECONDS) {
            stuck_time = 0f;
            stuck_check_x = Float.NaN;
            popController();
        }
        return true;
    }

    private static final float CROWD_ARRIVAL_DIST = 10f;
    private static final float CROWD_ARRIVAL_SECONDS = 3f;

    /**
     * A quarters takes its peons in before they start mending it (what the walls lack, the ones inside don't notice).
     */
    private boolean goesInFirst(@NonNull Target target) {
        return target instanceof LandBuilding b && b.getUnitContainer() != null
                && b.getAbilities().hasAbilities(Abilities.REPRODUCE) && canEnter(target);
    }

    /** Steps aside to the nearest free cell (New Tides: a building goes up where it stands). */
    public void reposition() {
        if (path_tracker != null && getOwner().getWorld().isExtended()) {
            path_tracker.clearPath();   // (it stands somewhere else now: the way it was walking starts anew from there)
        }
        Target spot = getUnitGrid().findGridTargets(UnitGrid.toGridCoordinate(getPositionX()),
                UnitGrid.toGridCoordinate(getPositionY()), 1, true)[0];
        if (spot != null) {
            teleportToCell(spot.getGridX(), spot.getGridY());
        }
    }

    /// Callers must ensure passed cell is vacant.
    @NullMarked
    public void teleportToCell(int gridX, int gridY) {
        free();

        getTracker().clearPath();

        float posX = UnitGrid.coordinateFromGrid(gridX);
        float posY = UnitGrid.coordinateFromGrid(gridY);
        setGridPosition(gridX, gridY);
        setPosition(posX, posY);

        // Orient initially towards world center
        float center = getOwner().getWorld().getHeightMap().getMetersPerWorld() / 2f;
        float dx = center - posX;
        float dy = center - posY;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len > 0) {
            setDirection(dx / len, dy / len);
        }

        occupy();
    }

    private void findInitialPosition(int grid_x, int grid_y, boolean checkerboard_positions_only, int island) {
        Target target = getUnitGrid().findGridTargets(grid_x, grid_y, 1, checkerboard_positions_only, island)[0];
        teleportToCell(target.getGridX(), target.getGridY());
    }

    @Override
    public final int getStatusValue() {
        int tower_factor = 1;
        if (mounted)
            tower_factor = 3;
        return getTemplate().getStatusValue() * tower_factor;
    }

    public final void increaseRange(float amount) {
        assert !isDead();
        range_bonus += amount;
    }

    /** What a place on a ship adds to his reach. It ends when he leaves the ship, whichever way. */
    public final void setShipReach(float reach) {
        if (fightsHandToHand())
            reach = 0f;
        if (reach != ship_reach)
            range_bonus += reach - ship_reach;
        ship_reach = reach;
    }

    @Override
    public final AttackScanFilter.@NonNull Priority getAttackPriority() {
        assert !isDead();
        return getAbilities().hasAbilities(
                Abilities.BUILD) ? AttackScanFilter.Priority.PEON : AttackScanFilter.Priority.WARRIOR;
    }

    @Override
    public final void visit(@NonNull ToolTipVisitor visitor) {
        visitor.visitUnit(this);
    }

    private int chief_serial = -1; // which of its owner's chiefs this is (for a name when it has none)

    public final @Nullable String getName() {
        if (name == null && chief_serial >= 0 && getOwner().getWorld().isExtended())
            return com.oddlabs.tt.player.ChiefNames.of(getOwner(), chief_serial);
        return name;
    }

    public final int getHitPoints() {
        return hit_points;
    }

    public final float getCourageAttackSpeedMultiplier() {
        float volley = mounted && mounted_building != null
                && mounted_building.getTemplate().getTemplateID() == Race.BUILDING_TOWER // volley
                        ? 1f + .2f * getOwner().getUpgradeLevel(ResearchContainer.VOLLEY) : 1f;
        return courage_attack_speed_mult * getOwner().getUpgradeAttackSpeedMultiplier() * volley // Battle Fury, Volley
                * (drum_left > 0f ? ElitePowers.attackSpeed(this) : 1f); // a drummer's beat
    }

    /** Extended rules: poison, fire and slowing on this unit (made on first use). */
    public final @NonNull Afflictions afflictions() {
        if (afflictions == null)
            afflictions = new Afflictions();
        return afflictions;
    }

    public final boolean hasAfflictions() {
        return afflictions != null;
    }

    public final boolean isPoisoned() {
        return afflictions != null && afflictions.isPoisoned();
    }

    public final boolean isBurning() {
        return afflictions != null && afflictions.isBurning();
    }

    public final boolean isSlowed() {
        return afflictions != null && afflictions.isSlowed();
    }

    public final float getCourageCombatMultiplier() {
        return courage_combat_mult;
    }

    /** A boost from an aura, a spell or a war cry. It gives those who fight hand to hand no reach. */
    public final void applyCourageBuff(float duration, float speed_mult, float extra_range, float attack_speed_mult,
            float combat_mult, float cooldown_reduction) {
        addCourage(duration, speed_mult, fightsHandToHand() ? 0f : extra_range, attack_speed_mult, combat_mult,
                cooldown_reduction, false);
    }

    /** New Tides: a chieftain or a fighter who has nothing to throw. */
    private boolean fightsHandToHand() {
        return getOwner().getWorld().isExtended() && getWeaponFactory().getRange() <= 1f;
    }

    /** Only the Chief's Courage lets those who fight hand to hand strike from afar (see CourageAttacks). */
    public final boolean isUnderChiefsCourage() {
        for (CourageStack stack : courage_stacks)
            if (stack.chiefs)
                return true;
        return false;
    }

    private void addCourage(float duration, float speed_mult, float extra_range, float attack_speed_mult,
            float combat_mult, float cooldown_reduction, boolean chiefs) {
        if (isDead())
            return;
        // Pushes a new independent stack instead of overwriting the fields directly - a second
        // trigger while the first buff is still active now ADDS to it rather than resetting it.
        if (getOwner().getWorld().isExtended()) { // at most 10 stacks (12 / 15 with Courage Mastery)
            int cap = courageCap(getOwner());
            while (courage_stacks.size() >= cap) {
                CourageStack oldest = courage_stacks.getFirst();
                for (CourageStack c : courage_stacks)
                    if (c.time_remaining < oldest.time_remaining)
                        oldest = c;
                courage_stacks.remove(oldest);
            }
        }
        courage_stacks.add(new CourageStack(duration, speed_mult, extra_range, attack_speed_mult, combat_mult,
                cooldown_reduction, chiefs));
        recomputeCourageTotals();
    }

    // Recomputes courage_time_remaining/courage_speed_mult/courage_range_bonus/
    // courage_attack_speed_mult/courage_combat_mult/courage_cooldown_reduction from the current
    // courage_stacks list. courage_time_remaining becomes the LONGEST remaining duration across all
    // stacks (so the unit keeps showing/using a buff for as long as any one stack is still active);
    // the multiplier fields are "1 + sum of every active stack's (multiplier - 1) bonus" (additive
    // stacking of the bonus portion, not multiplicative); range_bonus and cooldown_reduction are
    // plain sums since they were already flat bonus values, not multipliers.
    /**
     * How many Chief's Courage stacks a unit can carry (TT2): 10, 12 / 15 with Courage Mastery, 15 in Magic Rampage.
     */
    public static int courageCap(com.oddlabs.tt.player.@NonNull Player p) {
        if (p.getWorld().getGameMode() == com.oddlabs.matchmaking.GameMode.MAGIC_RAMPAGE)
            return 15;
        return switch (p.getUpgradeLevel(com.oddlabs.tt.model.ResearchContainer.COURAGE_MASTERY)) {
            case 0 -> 10;
            case 1 -> 12;
            default -> 15;
        };
    }

    private void recomputeCourageTotals() {
        float longest_remaining = 0f;
        float speed_bonus_sum = 0f;
        float range_bonus_sum = 0f;
        float attack_speed_bonus_sum = 0f;
        float combat_bonus_sum = 0f;
        float cooldown_reduction_sum = 0f;
        for (CourageStack stack : courage_stacks) {
            if (stack.time_remaining > longest_remaining)
                longest_remaining = stack.time_remaining;
            speed_bonus_sum += stack.speed_mult - 1f;
            range_bonus_sum += stack.range_bonus;
            attack_speed_bonus_sum += stack.attack_speed_mult - 1f;
            combat_bonus_sum += stack.combat_mult - 1f;
            cooldown_reduction_sum += stack.cooldown_reduction;
        }
        courage_time_remaining = longest_remaining;
        range_bonus -= courage_range_bonus; // remove the OLD courage range contribution from the shared range_bonus field
        courage_range_bonus = range_bonus_sum;
        range_bonus += courage_range_bonus; // then add back in the freshly-recomputed total
        courage_speed_mult = 1f + speed_bonus_sum;
        courage_attack_speed_mult = 1f + attack_speed_bonus_sum;
        courage_combat_mult = 1f + combat_bonus_sum;
        courage_cooldown_reduction = cooldown_reduction_sum;
    }

    public final float getTimeSinceDamage() {
        return time_since_damage;
    }

    public final void heal(int amount) {
        if (isDead())
            return;
        hit_points = Math.min(hit_points + amount, getEffectiveMaxHitPoints());
    }

    public final void drown() {
        clearOrderQueue();
        if (isDead()) {
            return;
        }
        clearControllerStack();
        setReference(null);
        mounted = false;
        on_ship = false;
        mount_offset = 0;
        if (!imaginary) {
            enable();
        }
        if (supply_container != null) {
            supply_container.resetSupply(LeftPaddle.class);
            supply_container.resetSupply(RightPaddle.class);
        }
        mounted_building = null;
        startDying();
    }

    public final void unmount() {
        assert !isDead();
        clearControllerStack();
        swapController(new IdleController(this, new AttackScanFilter(getOwner(), AttackScanFilter.UNIT_RANGE), true));
        mounted = false;
        on_ship = false;
        mount_offset = 0;
        enable();
        Building entrance = mounted_building.getEntrance();
        int gridX;
        int gridY;
        if (mounted_building.getUnitContainer() instanceof MountUnitContainer) {
            gridX = getGridX();
            gridY = getGridY();
        } else {
            gridX = UnitGrid.toGridCoordinate(entrance.getPositionX());
            gridY = UnitGrid.toGridCoordinate(entrance.getPositionY());
        }
        findInitialPosition(gridX, gridY, false, entrance.getIslandId());
        if (supply_container != null) {
            supply_container.resetSupply(LeftPaddle.class);
            supply_container.resetSupply(RightPaddle.class);
        }
        setShipReach(0f);
        mounted_building = null;
    }

    public final void mount(@NonNull Building building) {
        assert !isDead();
        mounted_building = building;
        mount_offset = building.getTemplate().getMountOffset();
        if (!imaginary) {
            disable();
            free();
        }
        setPosition(building.getPositionX(), building.getPositionY());
        mounted = true;
        clearOrderQueue();
        clearControllerStack();
        swapController(new IdleController(this, new TowerAttackScanFilter(getOwner(), AttackScanFilter.TOWER_RANGE),
                false));
    }

    /**
     * "Stand Ground": clears any current order and makes this unit hold its exact current
     * position, attacking anything that comes within its own attack range but never chasing or
     * moving otherwise. This is deliberately not a new Controller - it's the exact same
     * IdleController(..., can_move=false) mechanism mount(Building) above already uses for
     * tower-mounted units (which also never move, and already auto-attack from a fixed spot for
     * exactly that reason), just applied to a normal ground unit instead of a mounted one.
     * No-ops for units that already can't meaningfully "stand ground": already-mounted units
     * have their own version of this via mount() itself, and non-attacking units (e.g. peons)
     * have no attack behavior for this state to enable.
     */
    public final void standGround() {
        if (mounted || !getAbilities().hasAbilities(Abilities.ATTACK))
            return;
        clearOrderQueue();
        clearControllerStack();
        swapController(new IdleController(this, new AttackScanFilter(getOwner(), AttackScanFilter.UNIT_RANGE),
                false));
    }

    public final void mount(Ship ship, ShipAllocation ship_allocation) {
        assert !isDead();
        mounted_building = ship;
        if (!imaginary) {
            disable();
            free();
        }
        mounted = true;
        on_ship = true;
        setReference(ship);
        clearOrderQueue();
        clearControllerStack();
        switch (ship_allocation.getRole()) {
            case ShipAllocation.FIGHTING:
                swapController(
                        new ShipAttackController(
                                this,
                                ship,
                                new AttackScanFilter(
                                        getOwner(), AttackScanFilter.TOWER_RANGE + 10),
                                ship_allocation));
                break;
            default:
                swapController(new SittingController(this, ship, ship_allocation));
                break;
        }
    }

    // the elites (TT2): experience, their timer, and the beat of a drummer on any warrior (ElitePowers)
    private int elite_kind = -1; // -1 not looked at yet, else ElitePowers.NONE / KNIGHT / MARKSMAN / DRUMMER
    private int elite_xp; // quarter points
    private float elite_timer;
    private int elite_beats;
    private float drum_left;
    private float tower_check;
    private float target_check; // CounterTargeting looks round every second
    private float retarget_hold;

    final float retargetHold() {
        return retarget_hold;
    }

    final void setRetargetHold(float seconds) {
        retarget_hold = seconds;
    }

    private int drum_rank;
    private int fury_hits;

    /** ElitePowers.NONE / KNIGHT / MARKSMAN / DRUMMER. */
    public final int getEliteKind() {
        if (elite_kind < 0)
            elite_kind = getOwner().getWorld().isExtended() ? ElitePowers.kind(this) : ElitePowers.NONE;
        return elite_kind;
    }

    public final int getEliteXp() {
        return elite_xp;
    }

    /** Sets the experience (the campaign keeps its elites' ranks between islands). */
    public final void setEliteXp(int xp) {
        elite_xp = Math.max(0, xp);
    }

    final void addEliteXp(int xp) {
        elite_xp += xp;
    }

    /** Counts the elite's timer up; true (and starts over) each time it passes every seconds. */
    final boolean tickEliteTimer(float t, float every) {
        elite_timer += t;
        if (elite_timer < every)
            return false;
        elite_timer -= every;
        return true;
    }

    final int nextBeat() {
        return elite_beats++;
    }

    /** A drummer's beat reached this warrior: for seconds, at the drummer's rank (the best of two drummers). */
    final void drum(float seconds, int rank) {
        drum_rank = drum_left > 0f ? Math.max(drum_rank, rank) : rank;
        drum_left = Math.max(drum_left, seconds);
    }

    public final boolean isDrummed() {
        return drum_left > 0f;
    }

    public final int getDrumRank() {
        return drum_rank;
    }

    final int nextFuryHit() {
        return fury_hits++;
    }

    // the gods (TT2): kills, and the timers of their powers (GodPowers)
    private int god_kind = -1; // -1 not looked at yet, else GodPowers.NONE / MINOR / MAJOR
    private int god_kills;
    private float god_power_timer;
    private float god_weather_timer;

    /** GodPowers.NONE / MINOR / MAJOR. */
    public final int getGodKind() {
        if (god_kind < 0)
            god_kind = getOwner().getWorld().isExtended() ? GodPowers.kind(this) : GodPowers.NONE;
        return god_kind;
    }

    public final int getGodKills() {
        return god_kills;
    }

    final void addGodKill() {
        god_kills++;
    }

    final float tickGodPower(float t) {
        return god_power_timer += t;
    }

    final void resetGodPower() {
        god_power_timer = 0f;
    }

    final float tickGodWeather(float t) {
        return god_weather_timer += t;
    }

    final void resetGodWeather() {
        god_weather_timer = 0f;
    }

    /** TT2: this gatherer's own blows towards the next unit of a resource (see Supply.take). */
    private int harvest_hits;

    public final int nextHarvestHit() {
        return ++harvest_hits;
    }

    public final void resetHarvestHits() {
        harvest_hits = 0;
    }

    /** Held for a game-mode objective by the ObjectiveDirector: the player's own AI may not order it. */
    private boolean objective_hold;

    public final boolean isObjectiveHold() {
        return objective_hold;
    }

    public final void setObjectiveHold(boolean hold) {
        objective_hold = hold;
    }

    public final boolean isMounted() {
        return mounted;
    }

    // Sends an existing (already deployed) unit back to work gathering a resource. Deployed
    // harvesters get a GatherController at creation time in LandBuilding.createHarvesters, but a
    // peon that has been interrupted - drafted into a defense group, finished a construction site,
    // or whose supply node ran out - drops back to IdleController and previously had no way back
    // into the economy, so the AI's workforce slowly drained into idle units.
    public final <S extends Supply> void initGather(@NonNull Class<S> supply_type, @Nullable Building drop_off) {
        assert !isDead();
        if (mounted)
            return;
        clearOrderQueue();
        clearControllerStack();
        if (drop_off != null && !drop_off.isDead())
            pushController(new GatherController<>(this, null, supply_type, drop_off));
        else
            pushController(new GatherController<>(this, null, supply_type));
    }

    @Override
    public final boolean isEnabled() {
        return !isDead() && !mounted;
    }

    /**
     * New Tides: what a climb leaves of his speed, the way he faces (1 on the flat and downhill, 0.3 up the steepest
     * slope).
     */
    public final float hillPace() {
        if (mounted || !getOwner().getWorld().isExtended())
            return 1f;
        return Hills.pace(getOwner().getWorld().getHeightMap(), getPositionX(), getPositionY(), getDirectionX(),
                getDirectionY());
    }

    public final float getMetersPerSecond() {
        assert !isDead();
        float base;
        float[] row = newTidesRow(); // New Tides speed from NewTidesStats
        float own = row != null
                && row[NewTidesStats.SPEED] > 0f ? row[NewTidesStats.SPEED] : getTemplate().getMetersPerSecond();
        if (getAbilities().hasAbilities(Abilities.HARVEST) && supply_container.getNumSupplies() > 0)
            base = TRANSPORT_SPEED_SCALE * own;
        else
            base = own;
        float slowed = afflictions != null ? afflictions.speedMultiplier() : 1f; // Spirit Lodge ward
        float baskets = getAbilities().hasAbilities(Abilities.HARVEST) ? 1f + .1f * getOwner().getUpgradeLevel(
                ResearchContainer.BASKETS) : 1f;
        com.oddlabs.tt.landscape.Weather weather = getOwner().getWorld().getWeatherEvents(); // blizzard, heatwave
        float climate = weather != null ? weather.getSpeedFactor() : 1f;
        return base * courage_speed_mult * getOwner().getUpgradeSpeedMultiplier() * slowed * baskets * climate; // speed upgrade, baskets
    }

    public final void aimAtTarget(@NonNull Target target) {
        assert !isDead();
        float dx = target.getPositionX() - getPositionX();
        float dy = target.getPositionY() - getPositionY();
        float dir_len_inv = 1f / (float) Math.sqrt(dx * dx + dy * dy);
        dx *= dir_len_inv;
        dy *= dir_len_inv;
        setDirection(dx, dy);
    }

    public final void switchToIdleAnimation() {
        assert !isDead();
        switchAnimation(IDLE_SPEED, Animation.IDLING);
    }

    public final void switchToSittingAnimation() {
        assert !isDead();
        switchAnimation(IDLE_SPEED, Animation.SITTING);
    }

    public final void switchToSteeringAnimation() {
        assert !isDead();
        switchAnimation(IDLE_SPEED, Animation.STEERING);
    }

    public final void switchToRowingRightAnimation() {
        assert !isDead();
        assert supply_container != null;
        switchAnimation(IDLE_SPEED, Animation.ROWING_RIGHT);
        if (supply_container != null) // (a chieftain or caster seated as a rower carries no paddle stock)
            supply_container.increaseSupply(1, RightPaddle.class);
    }

    public final void switchToRowingLeftAnimation() {
        assert !isDead();
        assert supply_container != null;
        switchAnimation(IDLE_SPEED, Animation.ROWING_LEFT);
        if (supply_container != null) // (a chieftain or caster seated as a rower carries no paddle stock)
            supply_container.increaseSupply(1, LeftPaddle.class);
    }

    public final @NonNull WeaponFactory getWeaponFactory() {
        assert !isDead();
        return getTemplate().getWeaponFactory();
    }

    /**
     * New Tides: a throw from above carries further (up to 20 %), one from below not quite so far. Towers have their
     * own bonus.
     */
    private float highGround(@NonNull Target target) {
        if (mounted || getWeaponFactory().getRange() <= 1f || !getOwner().getWorld().isExtended())
            return 1f;
        return 1f + ExtendedCombat.reachFromAbove(this, target);
    }

    public final float getRange(@NonNull Target target) {
        assert !isDead();
        // Multiplier applied here rather than to the raw weapon factory value, since that's a shared,
        // immutable template field used by every unit of this type - applying it at the point of
        // consumption (same technique as the health multipliers) avoids needing to touch
        // RacesResources' large, hardcoded per-unit construction data at all.
        float[] row = newTidesRow(); // a New Tides thrower's reach from NewTidesStats
        float reach = row != null && row[NewTidesStats.REACH] > 0f
                && getWeaponFactory().getRange() > 1f ? row[NewTidesStats.REACH] : getWeaponFactory().getRange();
        return (reach + range_bonus + (getAbilities().hasAbilities(
                Abilities.THROW) ? getOwner().getUpgradeRangeBonus() : 0f) + (elite_kind > 0 ? ElitePowers.rangeBonus(
                        this) : 0f) // Long Shot
                + (mounted && mounted_building != null
                        && mounted_building.getTemplate().getTemplateID() == Race.BUILDING_TOWER ? getOwner().getUpgradeTowerRangeBonus() : 0f) + (mounted
                                && mounted_building instanceof LandBuilding tier_building ? tier_building.getTierRangeBonus() : 0f)) * getOwner().getWorld().getUnitRangeMultiplier() * highGround(
                                        target) // range + tower range upgrades + stone / iron towers
                + target.getSize();
    }

    @Override
    public final float getSize() {
        return 1.9f;
    }

    @Override
    public final @NonNull SpriteKey getSpriteRenderer() {
        return getOwner().getSkins().rendererFor(getTemplate());
    }

    @Override
    public final void doAnimate(float t) {
        time_since_damage += t;
        updateStuckCheck(t); // generalized from gatherer-only to any moving unit - see that method's own comment
        anim_time += anim_speed * t;
        if (isDead() || mounted)
            reinsert();
        getOwner().getWorld().updateGlobalChecksum(animation);

        if (shaman_kind >= 0 && !isDead() && getOwner().getWorld().isExtended()) {
            if (shaman_kind == 0) {
                shaman_kind = -1;
                RacesResources rr = getOwner().getWorld().getRacesResources();
                for (int r = 0; r < RacesResources.getNumRaces(); r++)
                    if (rr.getRace(r).getUnitTemplate(Race.UNIT_SHAMAN) == getTemplate())
                        shaman_kind = r == RacesResources.RACE_VIKINGS ? 2 : 1;
                if (shaman_kind > 0)
                    shaman_aura = new ShamanAura(this, shaman_kind == 2);
            }
            if (shaman_aura != null)
                shaman_aura.animate(t);
        }
        if (afflictions != null && !isDead())
            afflictions.animate(t, this);
        if (!isDead() && getOwner().getWorld().isExtended() && getGodKind() != GodPowers.NONE)
            GodPowers.animate(this, getGodKind(), t);
        if (drum_left > 0f) // a drummer's beat wears off
            drum_left -= t;
        if (retarget_hold > 0f)
            retarget_hold -= t;
        if (!isDead() && getOwner().getWorld().isExtended() && isWarrior() && (target_check += t) >= 1f) {
            target_check = 0f;
            CounterTargeting.look(this);
        }
        if (!isDead() && getCurrentController() instanceof com.oddlabs.tt.model.behaviour.EnterController enter // a tower
                && getOwner().getWorld().isExtended() && (tower_check += t) >= .5f) { // manned meanwhile: on to the next
            tower_check = 0f;
            enter.towerTaken();
        }
        if (!isDead() && getOwner().getWorld().isExtended() && getEliteKind() != ElitePowers.NONE)
            ElitePowers.animate(this, t);
        if (!isDead() && getOwner().getWorld().isExtended() && getOwner().getUpgradeLevel(ResearchContainer.RACE_2) > 0
                && !ExtendedCombat.isVikings(getOwner())) { // Herbal Remedies, a hit point back every 8 (5) s
            remedy_timer += t;
            float every = getOwner().getUpgradeLevel(ResearchContainer.RACE_2) >= 2 ? 5f : 8f;
            if (remedy_timer >= every) {
                remedy_timer -= every;
                heal(1);
            }
        }
        if (spells != null) {
            castWaiting();
        }
        if (getAbilities().hasAbilities(Abilities.MAGIC)) {
            // courage_cooldown_reduction speeds up regen (shorter effective cooldown) rather than
            // reducing the cost itself - e.g. 0.03 means magic charges 3% faster while active, matching
            // "decrease magic cooldown by 3%" more directly than discounting the energy cost would.
            float regen_amount = t * (1f + courage_cooldown_reduction) * getOwner().getUpgradeLoreMultiplier(); // changed (extended): lore upgrade
            for (int i = 0; i < magic_energy.length; i++) {
                increaseMagicEnergy(i, regen_amount);
            }

            // Idle-chieftain heal-over-time. Previously lived ONLY inside AdvancedAI's own tick
            // loop (nodeHealChieftain()), which meant a human player's own chieftain never healed
            // this way at all - only AI-controlled ones did, since AdvancedAI is AI-only logic.
            // Moved here so it runs for every chieftain regardless of who controls it; the world
            // settings driving it (getChieftainHealIdleSeconds()/getChieftainHealAmount()) were
            // already player-agnostic, they just weren't being read anywhere a human player's
            // units would ever hit. Also now checks against getEffectiveMaxHitPoints() (the
            // race-multiplied cap heal() itself already respects) instead of the old check's
            // getTemplate().getMaxHitPoints() (the un-multiplied base) - the old check could
            // incorrectly consider a chieftain "full" and stop healing before it actually reached
            // its true, race-adjusted max HP.
            if (getTimeSinceDamage() < getOwner().getWorld().getChieftainHealIdleSeconds()
                    || getHitPoints() >= getEffectiveMaxHitPoints()) {
                chieftain_heal_timer = -1f; // reset the cadence - see the field's own comment
            } else if (chieftain_heal_timer < 0f) {
                // Just became eligible - heal right away rather than waiting a full extra cadence
                // period on top of the idle threshold already waited for eligibility, matching the
                // original AI-only behavior exactly.
                heal(getOwner().getWorld().getChieftainHealAmount());
                chieftain_heal_timer = 0f;
            } else {
                chieftain_heal_timer += t;
                if (chieftain_heal_timer >= getOwner().getWorld().getChieftainHealIdleSeconds()) {
                    heal(getOwner().getWorld().getChieftainHealAmount());
                    chieftain_heal_timer = 0f;
                }
            }
        }

        if (!courage_stacks.isEmpty()) { // tick every active stack down independently instead of a single shared timer
            boolean any_expired = false;
            var iterator = courage_stacks.iterator();
            while (iterator.hasNext()) {
                CourageStack stack = iterator.next();
                stack.time_remaining -= t;
                if (stack.time_remaining <= 0f) {
                    iterator.remove(); // this stack's duration ran out - drop it and remove its contribution below
                    any_expired = true;
                }
            }
            if (any_expired) // only worth recomputing totals when the active set actually changed
                recomputeCourageTotals();
        }
    }

    public final void increaseMagicEnergy(int index, float amount) {
        magic_energy[index] += amount;
        if (magic_energy[index] > getMagicCost(index)) {
            magic_energy[index] = getMagicCost(index);
        }
    }

    @Override
    public final @NonNull PathTracker getTracker() {
        assert !isDead();
        return path_tracker;
    }

    @Override
    public final void markBlocking() {
        assert !isDead();
        path_penalty = Math.min(path_penalty + PENALTY_INCREMENT, STATIC - 1); // never gets STATIC
    }

    @Override
    public final int getPenalty() {
        assert !isDead();
        return isBlocking() ? Occupant.STATIC : path_penalty;
    }

    @Override
    protected final void removeDying() {
        // Was unconditional: `if (getAbilities().hasAbilities(Abilities.MAGIC)) setActiveChieftain(null);`
        // - that cleared the PRIMARY chieftain slot whenever ANY chieftain-ability unit died, including an
        // extra (converted) chieftain that was never the primary. Killing a converted chieftain would wipe
        // out the reference to a still-alive primary chieftain, which (among other things) made campaign
        // DefeatTrigger fire a false defeat the instant any converted chieftain died. Now only clears the
        // primary slot when this dying unit actually IS the tracked primary. Extra chieftains need no
        // explicit cleanup here - getExtraChieftains() already prunes dead entries lazily on every read.
        if (getAbilities().hasAbilities(Abilities.MAGIC) && getOwner().getChieftain() == this) {
            getOwner().setActiveChieftain(null);
        }
        if (!imaginary) {
            free();
            if (!getAbilities().hasAbilities(Abilities.MAGIC)) {
                if (counted)
                    getOwner().getUnitCountContainer().increaseSupply(-1);
                counted = false;
            }
        }
        if (stun_marker != null) {
            stun_marker.done();
            stun_marker = null;
        }
        super.removeDying();
    }

    public final void removeNow() {
        assert !isDead();
        removeDying();
        remove();
    }

    @Override
    public final void free() {
        assert !isDead();
        UnitGrid unit_grid = getUnitGrid();
        if (unit_grid.getOccupant(getGridX(), getGridY()) == this) {
            unit_grid.freeGrid(getGridX(), getGridY(), this);
        }
        path_penalty = INITIAL_PATH_PENALTY;
    }

    @Override
    public final void occupy() {
        assert !isDead();
        UnitGrid unit_grid = getUnitGrid();
        unit_grid.occupyGrid(getGridX(), getGridY(), this);

        // stats
        getOwner().unitMoved();
    }

    @Override
    public final boolean isMoving() {
        return getCurrentBehaviour() instanceof WalkBehaviour;
    }

    /*    public final void moveNextAnimate() {
        WalkBehaviour behaviour = (WalkBehaviour)getCurrentBehaviour();
        behaviour.moveNextAnimate();
    }
     */
    @Override
    public final void hit(int damage, float direction_x, float direction_y, @NonNull Player owner) {
        if (damage > 0) time_since_damage = 0f;
        super.hit(damage, direction_x, direction_y, owner);
        if (mounted && !on_ship) {
            mounted_building.hit(damage, direction_x, direction_y, owner);
        } else if (!isDead()) {
            hit_points = Math.clamp(hit_points - damage, 0, getEffectiveMaxHitPoints());
            if (hit_points == 0) {
                killed_by = owner;
                felled_plainly = plain_blow;
                owner.unitKilled();
                if (mounted_building instanceof Ship ship) {
                    ship.getShipHR().removeUnit(this);
                    drown();
                } else {
                    startDying();
                    setDirection(-direction_x, -direction_y);
                    getOwner().getWorld().unitFell(this); // the Zombies mode raises the dead
                }
            }
        }
    }

    public final void startDying() {
        getOwner().unitLost();

        mounted = false;
        on_ship = false;
        mount_offset = 0;

        pushController(new DieController(this));
        forceDecide();
        getOwner().getWorld().getAudio().newAudio(
                new AudioParameters(
                        getTemplate().getDeathSound(),
                        getPositionX(),
                        getPositionY(),
                        getPositionZ(),
                        AudioPlayer.AUDIO_RANK_DEATH,
                        AudioPlayer.AUDIO_DISTANCE_DEATH,
                        AudioPlayer.AUDIO_GAIN_DEATH,
                        AudioPlayer.AUDIO_RADIUS_DEATH,
                        1f + (getOwner().getWorld().getRandom().nextFloat() - .5f) * getTemplate().getDeathPitch()));
        removeDying();
    }

    public final void stun(float time) {
        float x = getPositionX() + getTemplate().getStunX() * getDirectionX() + getTemplate().getStunY() * (-getDirectionY());
        float y = getPositionY() + getTemplate().getStunX() * getDirectionY() + getTemplate().getStunY() * getDirectionX();
        float z = getOwner().getWorld().getHeightMap().getNearestHeight(x, y) + getTemplate().getStunZ() + mount_offset;

        if (stun_marker != null) {
            stun_marker.done();
        }
        stun_marker = createStunStar(x, y, z, time, (float) Math.PI / 2);
        pushController(new StunController(this, time));
        forceDecide();
    }

    public final boolean isWarrior() {
        Class type = getTemplate().getWeaponFactory().getType();
        if (type == RockAxeWeapon.class
                || type == IronAxeWeapon.class
                || type == RubberAxeWeapon.class
                || type == RockSpearWeapon.class
                || type == IronSpearWeapon.class
                || type == RubberSpearWeapon.class) {
            return true;
        }
        return false;
    }

    public final boolean isChieftain() {
        return getAbilities().hasAbilities(Abilities.MAGIC);
    }

    private @NonNull BalancedParametricEmitter createStunStar(float x, float y, float z, float time, float velocity) {
        int num_particles = 5;
        return new BalancedParametricEmitter(getOwner().getWorld(),
                new StunFunction(.4f, .15f), new Vector3f(x, y, z),
                velocity, 5f, (float) Math.PI * 2, (float) Math.PI * 2,
                num_particles, 0f, 2f,
                new Vector4f(1f, 1f, 1f, 1f), new Vector4f(0f, 0f, 0f, 0f),
                new Vector3f(.1f, .1f, .1f), new Vector3f(0f, 0f, 0f), time,
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                getOwner().getWorld().getRacesResources().getStarTextures(),
                getOwner().getWorld().getAnimationManagerGameTime());
    }

    public final boolean canAttack(@NonNull Target target, boolean kill_friendly) {
        assert !isDead();
        if (!(target instanceof Selectable<?> selectable) || !getAbilities().hasAbilities(Abilities.ATTACK))
            return false;
        Player target_player = selectable.getOwner();
        return kill_friendly || getOwner().isEnemy(target_player);
    }

    private boolean canBuild(@NonNull Target target) {
        return target instanceof Building building &&
                getAbilities().hasAbilities(Abilities.BUILD) &&
                !building.isPlaced();
    }

    private boolean canGather(@NonNull Target target) {
        return target instanceof Supply && getAbilities().hasAbilities(Abilities.BUILD);
    }

    private @Nullable Building nearestSupplyBuilding(@NonNull Supply supply) {
        UnitGrid grid = getUnitGrid();
        BuildingFinder finder = new BuildingFinder(getOwner(), Abilities.SUPPLY_CONTAINER);
        Region region = PathFinder.findPathRegion(grid, new TargetRegionFinder(grid, finder),
                grid.getRegion(supply.getGridX(), supply.getGridY()));
        Building building = region != null ? finder.getOccupantFromRegion(region, true) : null;
        return building != null ? building.getBase() : null;
    }

    private boolean canRepair(@NonNull Target target, boolean action_repair) {
        return target instanceof Building building &&
                getAbilities().hasAbilities(Abilities.BUILD) &&
                (action_repair || !building.getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)
                        || !building.isComplete()) &&
                // getOwner() == building.getOwner() && building.isPlaced() && building.isDamaged();
                !getOwner().isEnemy(building.getOwner()) && building.isPlaced() && building.isDamaged();
    }

    public boolean canEnter(@NonNull Target target) {
        return target instanceof Building building &&
                (!isChieftain() // a chieftain may board a ship in New Tides
                        || building instanceof Ship || building instanceof ShipProxy) && // its gangway (the proxy on the shore) too
                building.getUnitContainer() != null &&
                // Was `getOwner() == building.getOwner()` - a strict same-owner check that blocked
                // allies from garrisoning each other's towers even though nothing else about a tower
                // is exclusive to its owner (an ally's units already fight alongside you, defend your
                // buildings via nodeDefendAllies(), etc). Scoped specifically to towers
                // (BUILDING_TOWER) rather than every UnitContainer building - Quarters/Armory entry
                // has real per-owner meaning (population accounting, weapon stockpiles) that wasn't
                // part of what was asked for here, so those stay strictly same-owner.
                //
                // Extended to also allow Quarters/Armory, but for a different reason than towers:
                // entering either one already consumes the unit outright and credits the BUILDING
                // OWNER's own supply count (see WorkerUnitContainer.enter()/
                // ReproduceUnitContainer.enter() - both just call unit.removeNow() then
                // increaseSupply(1) on the container, which belongs to the building, not the
                // entering unit). That's exactly what "donate a unit to an ally" means: the unit
                // disappears from the donor's roster and becomes raw material the ally can later
                // deploy as their own new peon/warrior. No new container/controller logic is needed
                // for this - it falls entirely out of relaxing this same ownership check the way
                // towers already were.
                (getOwner() == building.getOwner()
                        || (!getOwner().isEnemy(building.getOwner())
                                && (building.getTemplate().getTemplateID() == Race.BUILDING_TOWER
                                        || building.getTemplate().getTemplateID() == Race.BUILDING_QUARTERS
                                        || building.getTemplate().getTemplateID() == Race.BUILDING_ARMORY))) &&
                building.getUnitContainer().canEnter(this);
    }

    @Override
    public final float getDefenseChance() {
        if (getCurrentController() instanceof StunController)
            return 0;
        float[] row = newTidesRow(); // New Tides dodge from NewTidesStats
        return row != null ? row[NewTidesStats.DODGE] : super.getDefenseChance();
    }

    private void walkToTarget(@NonNull Target target, boolean scan_attack) {
        // findGridTargets(...)[0] can legitimately return null when no valid, unoccupied cell is found
        // near the given target. This is called on every move/attack/interact order in the game, so a
        // crash here would be very high-frequency. Falling back to the original (unrefined) target
        // instead of crashing - if it's genuinely unreachable, normal pathfinding/stuck-detection
        // handles that gracefully rather than a hard NPE.
        Target walkable_target = getUnitGrid().findGridTargets(target.getGridX(), target.getGridY(), 1, false)[0];
        pushController(new WalkController(this, walkable_target != null ? walkable_target : target, scan_attack));
    }

    /**
     * Extended rules: a player's own order to attack a building holds - the warrior hacks at it and isn't drawn off by
     * the enemy warriors round it. The AIs steer their own units and are left as they were.
     */
    private @NonNull HuntController focus(@NonNull HuntController h) {
        Player owner = getOwner();
        if (owner.getWorld().isExtended() && owner.getAI() == null && !owner.usesReferenceCommandRules()
                && h.getTarget() instanceof Building)
            h.ordered();
        return h;
    }

    @Override
    public void setTarget(@NonNull Target target, @NonNull Action action, boolean aggressive) {
        if (target == this)
            return;
        assert !target.isDead() : "Setting dead target";
        assert !mounted;
        // (New Tides: an enemy's ship is the target itself, wherever it goes - not its landing plank, which is
        // gone as soon as the ship moves - and so is the ship of a crew member that was clicked)
        if (getOwner().getWorld().isExtended()) {
            if ((target instanceof Unit sailor) && sailor.isMounted()
                    && (sailor.mounted_building instanceof Ship their) && !their.isDead()) {
                target = their;
            } else if (target instanceof ShipProxy plank) {
                target = plank.getShip();
            }
        }
        boolean enemy_ship = getOwner().getWorld().isExtended() && (target instanceof Ship es) && getOwner().isEnemy(
                es.getOwner());
        if (!enemy_ship && target instanceof Building) {
            target = ((Building) target).getEntrance();
        }
        switch (action) {
            case DEFAULT:
                if (canBuild(target)) {
                    pushController(new PlaceBuildingController(this, (Building) target));
                } else if (canGather(target)) {
                    pushController(new GatherController(this, (Supply) target, ((Supply) target).getClass(),
                            nearestSupplyBuilding((Supply) target)));
                } else if (canRepair(target, false) && !(getOwner().getWorld().isExtended() && goesInFirst(target))) {
                    pushController(new RepairController(this, (Building) target));
                } else if (canEnter(target)) {
                    pushController(new EnterController(this, (Building) target));
                } else if (target instanceof Unit friendly_unit && !getOwner().isEnemy(friendly_unit.getOwner())) {
                    // Right click on your own unit or an ally: follow them indefinitely instead of
                    // walking to their position once and stopping there. Placed after all the more
                    // specific friendly-target interactions above (build/gather/repair/enter all
                    // require non-Unit targets, so this never shadows them) and before canAttack, which
                    // should only ever apply to actual enemies.
                    pushController(new FollowController(this, target, aggressive)); // now respects Settings.aggressive_units instead of silently ignoring it
                } else if (canAttack(target, false)) {
                    pushController(focus(new HuntController(this, (Selectable<?>) target)));
                } else {
                    walkToTarget(target, aggressive);
                }
                break;
            case MOVE:
                if (canEnter(target)) {
                    pushController(new EnterController(this, (Building) target));
                } else {
                    walkToTarget(target, false);
                }
                break;
            case ATTACK:
                if (canAttack(target, true)) {
                    pushController(focus(new HuntController(this, (Selectable<?>) target)));
                } else {
                    walkToTarget(target, true);
                }
                break;
            case GATHER_REPAIR:
                if (canGather(target)) {
                    pushController(new GatherController(this, (Supply) target, ((Supply) target).getClass(),
                            nearestSupplyBuilding((Supply) target)));
                } else if (canRepair(target, true)) {
                    pushController(new RepairController(this, (Building) target));
                }
                break;
            case DEFEND:
                pushController(new DefendController(this, target));
                break;
            case GUARD:
                pushController(new GuardController(this, target));
                break;
            case PATROL:
                // point_a is wherever the unit is standing the moment the order is issued, not
                // re-evaluated later - the patrol route is fixed at order time, matching
                // conventional RTS patrol UX ("patrol from here to there"), not a route that
                // silently shifts if something else moves the unit before the order starts.
                pushController(new PatrolController(this,
                        new com.oddlabs.tt.landscape.LandscapeTarget(getGridX(), getGridY()), target)); // always aggressive now, see PatrolController's own comment for why the "aggressive" parameter was removed
                break;
            default:
                IO.println("Invalid action: " + action);
                break;
        }
    }

    public final void printDebugInfo() {
        IO.println("-----------------------------------");
        IO.println("Primary Controller = " + getPrimaryController());
        if (getAbilities().hasAbilities(Abilities.MAGIC)) {
            IO.println("Hit Points = " + hit_points);
            IO.println("Magic Energy 0 = " + magic_energy[0]);
            IO.println("Magic Energy 1 = " + magic_energy[1]);
            IO.println("Controller = " + getPrimaryController());
        }
    }

    // Uses >= instead of == so that floating-point energy that has been clamped to exactly
    // MAX_MAGIC_ENERGY still passes the check (== on floats is fragile).
    public final boolean canDoMagic(int magic_index) {
        return !isDead() && magic_index >= 0 && magic_index < RacesResources.NUM_MAGIC && getOwner().canDoMagic(
                magic_index) && magic_energy[magic_index] >= getMagicCost(magic_index)
                && (magic_index != RacesResources.INDEX_MAGIC_ELEMENT || elementCost()[5] == 0 // crystals
                        || ExtendedResources.findPayer(getOwner(), null, elementCost()) != null);
    }

    /** The elemental spell's crystals (fewer with Crystal Focus). */
    private int[] elementCost() {
        int crystals = Math.max(0,
                com.oddlabs.tt.model.weapon.ElementalMagicFactory.CRYSTAL_COST - getOwner().getUpgradeLevel(
                        ResearchContainer.FOCUS));
        return new int[]{0, 0, 0, 0, 0, crystals};
    }

    private int smith_hits; // Weapon Smithing counts this warrior's blows

    private int height_hits;

    final int nextHeightHit() {
        return ++height_hits;
    }

    public final int nextSmithHit() {
        return ++smith_hits;
    }

    public final void doMagic(int magic_index, boolean clear_stack) {
        if (canDoMagic(magic_index)) {
            if (clear_stack)
                clearControllerStack();
            // Was unconditionally getOwner().getRace() - a converted opposite-race chieftain would
            // cast using the RECIPIENT PLAYER's race's spells instead of its own original race's, which
            // isn't what "convert an opposite-race chief to gain magic from both races" means. Falls
            // back to the owner's race normally; only overridden for a cross-race converted chieftain
            // (see setMagicRaceOverride() / Convert.java).
            Race casting_race = magic_race_override_index >= 0 ? getOwner().getWorld().getRacesResources().getRace(
                    magic_race_override_index) : getOwner().getRace();
            if (magic_index == RacesResources.INDEX_MAGIC_ELEMENT) { // pay the crystals
                int[] element_cost = elementCost();
                Building payer = element_cost[5] > 0 ? ExtendedResources.findPayer(getOwner(), null,
                        element_cost) : null;
                if (payer != null)
                    ExtendedResources.pay(payer, element_cost, 1);
            }
            var ctlr = new MagicController(this, ElementalTribe.magic(getOwner(), casting_race, magic_index));
            if (getOwner().getWorld().isExtended()) {
                ctlr.magic_index = magic_index;
                if (spells == null)
                    spells = new ArrayList<>();
                spells.add(magic_index);
            }
            getControllerStack().add(ctlr);
            if (getCurrentBehaviour() instanceof StunBehaviour) {
                setShouldDecide(true);
            } else {
                forceDecide();
            }
            magic_energy[magic_index] = 0f;
            last_magic_index = magic_index;

            // stats
            getOwner().magicCast();

            triggerChiefsCourage(magic_index);
        }
    }

    // ---- spells that were ordered and paid for but not cast yet. A new order, a stun, a throw under
    // way or going aboard a ship threw the spell away and its energy with it; now it is cast as soon as it can be, and
    // the order that came after it goes on from there.
    private @Nullable List<Integer> spells;

    public void spellDone(int magic_index) {
        if (spells == null) {
            return;
        }
        for (int i = 0; i < spells.size(); i++) {
            if (spells.get(i) == magic_index) {
                spells.remove(i);
                return;
            }
        }
    }

    public void castWaiting() {
        if (spells == null || spells.isEmpty() || isDead() || mounted) {
            return;
        }
        for (Controller c : getControllerStack()) {
            if ((c instanceof MagicController m) && !m.isDone() || (c instanceof StunController)) {
                return;
            }
        }
        int index = spells.get(0);
        Race race = (magic_race_override_index >= 0 ? getOwner().getWorld().getRacesResources().getRace(
                magic_race_override_index) : getOwner().getRace());
        MagicController again = new MagicController(this, ElementalTribe.magic(getOwner(), race, index));
        again.magic_index = index;
        pushController(again);
    }

    /**
     * Marks this unit as casting spells with a different race's magic than its owner's - set on a
     * converted chieftain whose original race differs from the recipient's own race. Magic
     * ENABLEMENT (Player.canDoMagic()'s campaign-progression gating) is intentionally still checked
     * against the recipient player, not the original race - that gating tracks the player's own
     * campaign progress, not a property of any specific unit they happen to control.
     */
    public final void setMagicRaceOverride(int race_index) {
        this.magic_race_override_index = race_index;
    }

    // Public getter for the same field doMagic() above already reads - needed by the magic button
    // UI (ActionButtonPanel) so it can show the icons/tooltips for whichever race this specific
    // unit is ACTUALLY casting with, rather than always assuming the selection's owner's own race.
    // Without this, a converted chieftain's magic worked correctly server-side but the buttons
    // shown to the player still displayed the recipient's own race's spells - wrong icons, wrong
    // tooltips, and (worse) potentially letting the player click a button that then casts a
    // different spell than the one shown. -1 (the field's default) means "no override - use this
    // unit's owner's own race", matching doMagic()'s own check.
    public final int getMagicRaceOverride() {
        return magic_race_override_index;
    }

    private void triggerChiefsCourage(int magic_index) {
        if (!getOwner().canUseChiefsCourage())
            return; // campaign scenarios can disable this until a later island unlocks it
        if (!getOwner().isChiefsCourageReady()) // new cooldown gate: Chiefs Courage previously fired on every single successful cast with no limit
            return; // still on cooldown from a previous trigger - see Player.CHIEFS_COURAGE_COOLDOWN_SECONDS
        float duration = magic_index >= 0 && magic_index < COURAGE_DURATION.length ? COURAGE_DURATION[magic_index] : 6f;

        // Escalation: each use makes the next one 1.5% stronger, compounding - the FIRST use is
        // the baseline (no bonus yet), matching "each TIME it's used, it increases" reading as
        // "each use after this one gets stronger", not "this very first cast is already boosted".
        // incrementAndGetChiefsCourageUses() returns the count INCLUDING this cast, so subtracting
        // 1 gives "how many previous casts happened before this one".
        int previous_uses = getOwner().incrementAndGetChiefsCourageUses() - 1;
        float escalation = (float) Math.pow(1.015, previous_uses);
        // Multipliers above 1.0 (speed/attack-speed/combat) escalate the BONUS portion (the amount
        // above 1.0), not the whole multiplier - escalating the whole value would also inflate the
        // "no change" baseline itself, which isn't what "the buff gets stronger" should mean.
        // Range bonus and duration have no such baseline to preserve (a flat addition and a
        // duration respectively), so those scale directly.
        float speed_mult = 1f + (COURAGE_SPEED_MULT - 1f) * escalation;
        float attack_speed_mult = 1f + (COURAGE_ATTACK_SPEED_MULT - 1f) * escalation;
        float combat_mult = 1f + (COURAGE_COMBAT_MULT - 1f) * escalation;
        float range_bonus_value = COURAGE_RANGE_BONUS * escalation;
        float escalated_duration = duration * escalation;
        if (getOwner().getWorld().isExtended()) { // Courage Mastery, +25 % per level
            escalated_duration *= 1f + .25f * getOwner().getUpgradeLevel(
                    com.oddlabs.tt.model.ResearchContainer.COURAGE_MASTERY);
            escalated_duration = Math.min(escalated_duration, COURAGE_LONGEST);
        }

        // Reaches every teammate's units too (not just the caster's own army), per explicit
        // request - looping over all world players and filtering by isAlly() (rather than e.g. a
        // dedicated "team roster" list) matches the existing team-comparison pattern already used
        // by Player.teamHasBuilding(). Unified into ONE loop (previously the full combat buff only
        // reached the caster's own army while a separate loop gave allies just the cooldown
        // reduction) - now the whole buff package, including the cooldown reduction, reaches
        // allies alike; applyCourageBuff() stacks rather than overwrites, so this being a single
        // pass per ally doesn't lose anything the old two-loop version had.
        float caster_x = getPositionX(); // the buff now radiates out from wherever the casting chieftain actually is, not the whole map
        float caster_y = getPositionY();
        for (Player player : getOwner().getWorld().getPlayers()) {
            if (!getOwner().isAlly(player)) // skip anyone who isn't the caster or one of the caster's teammates
                continue;
            for (var s : player.getUnits().getSet()) {
                if (s instanceof Unit unit && !unit.isDead()) {
                    // Radius check: Chiefs Courage previously buffed every allied unit on the entire
                    // map unconditionally, regardless of how far away it was from the caster. Now
                    // only allies within COURAGE_RADIUS of the casting chieftain are affected.
                    float dx = unit.getPositionX() - caster_x;
                    float dy = unit.getPositionY() - caster_y;
                    if (dx * dx + dy * dy > COURAGE_RADIUS * COURAGE_RADIUS)
                        continue; // too far away from the caster to feel the effect
                    unit.addCourage(escalated_duration, speed_mult, range_bonus_value,
                            attack_speed_mult, combat_mult, COOLDOWN_REDUCTION, true);
                }
            }
        }

        getOwner().chiefsCourageTriggered(); // starts the cooldown for NEXT time

        float z = getPositionZ() + getHitOffsetZ();
        getOwner().getWorld().getAudio().newAudio(new AudioParameters<>(
                getOwner().getWorld().getRacesResources().getStunSound(getOwner().getWorld().getRandom()),
                getPositionX(), getPositionY(), z,
                AudioPlayer.AUDIO_RANK_MAGIC,
                AudioPlayer.AUDIO_DISTANCE_MAGIC,
                AudioPlayer.AUDIO_GAIN_STUN_LUR,
                AudioPlayer.AUDIO_RADIUS_STUN_LUR,
                1f));
    }

    public final int getLastMagicIndex() {
        return last_magic_index; // for tutorial
    }

    public final float getMagicProgress(int magic_index) {
        return magic_energy[magic_index] / getMagicCost(magic_index);
    }

    public final void switchAnimation(float anim_speed, @NonNull int animation) {
        assert !isDead() || animation == Animation.DYING; // (one struck down by its own blow dies a step later)
        if (supply_container != null) {
            supply_container.resetSupply(LeftPaddle.class);
            supply_container.resetSupply(RightPaddle.class);
        }
        this.anim_speed = anim_speed;
        if (this.animation != animation) {
            this.animation = animation;
            this.anim_time = 0f;
            // Timing reads the template's clips, never a skin's, so skins cannot change how a unit animates.
        } else if (getTemplate().getSpriteRenderer().getAnimationType(
                animation) == AnimationInfo.AnimationType.PLAIN.ordinal()) {
                    this.anim_time = 0f;
                }
    }

    @Override
    public final int getAnimation() {
        return animation;
    }

    @Override
    public final float getAnimationTicks() {
        return anim_time;
    }

    public final void setMountOffset(float offset) {
        mount_offset = offset;
    }

    public final float getMountOffset() {
        assert !isDead();
        return mount_offset;
    }

    @Override
    public final float getOffsetZ() {
        if (mounted)
            return mounted_building.getOffsetZ() + mount_offset;
        else {
            if (isDead()) {
                DieBehaviour die_behaviour = (DieBehaviour) getCurrentBehaviour();
                return die_behaviour.getOffsetZ();
            } else
                return calculateSlopeOffset();
        }
    }

    private float calculateSlopeOffset() {
        // Check surrounding heights to lift unit on slopes
        float r = getSize() * 0.2f; // Check closer to center (feet) to avoid excessive floating
        float x = getPositionX();
        float y = getPositionY();
        var hm = getOwner().getWorld().getHeightMap();

        float h_center = hm.getNearestHeight(x, y);
        float h_max = h_center;

        // Axis-aligned
        h_max = Math.max(h_max, hm.getNearestHeight(x + r, y));
        h_max = Math.max(h_max, hm.getNearestHeight(x - r, y));
        h_max = Math.max(h_max, hm.getNearestHeight(x, y + r));
        h_max = Math.max(h_max, hm.getNearestHeight(x, y - r));

        // Diagonals (approx 0.707 * r)
        float d = r * 0.707f;
        h_max = Math.max(h_max, hm.getNearestHeight(x + d, y + d));
        h_max = Math.max(h_max, hm.getNearestHeight(x - d, y + d));
        h_max = Math.max(h_max, hm.getNearestHeight(x + d, y - d));
        h_max = Math.max(h_max, hm.getNearestHeight(x - d, y - d));

        return Math.max(0f, h_max - h_center);
    }

    public final float getHitError() {
        if (on_ship && mounted_building instanceof Ship ship) {
            if (ship.getShipHR().hasChieftain()) {
                return 0.2f;
            } else {
                return 2.2f;
            }
        } else {
            return 0.0f;
        }
    }

    public final void debugRender() {
        path_tracker.debugRender();
    }
}
