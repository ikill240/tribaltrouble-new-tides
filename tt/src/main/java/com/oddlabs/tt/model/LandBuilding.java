package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.LandscapeTarget;
import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.gui.BuildSpinner;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.behaviour.AttackController;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.HaulController;
import com.oddlabs.tt.model.behaviour.NullController;
import com.oddlabs.tt.model.behaviour.StunController;
import com.oddlabs.tt.model.behaviour.TransferUnitController;
import com.oddlabs.tt.model.weapon.DartWeapon;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.IronSpearWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RockSpearWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberSpearWeapon;
import com.oddlabs.tt.model.weapon.ThrowingWeapon;
import com.oddlabs.tt.particle.LinearEmitter;
import com.oddlabs.tt.particle.RandomAccelerationEmitter;
import com.oddlabs.tt.particle.RandomVelocityEmitter;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.util.Point;
import com.oddlabs.tt.util.Target;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class LandBuilding extends Building {
    private static final float REMOVE_DELAY = 1f / 10f;

    private static final int PLACING_BORDER = 1;
    private static final int MAX_SUPPLY_COUNT = 100000;//og 200

    @SuppressWarnings({"unchecked"})
    public static final Cost COST_ROCK_WEAPON = new Cost(new Class[]{TreeSupply.class, RockSupply.class},
            new int[]{2, 1});
    @SuppressWarnings({"unchecked"})
    public static final Cost COST_IRON_WEAPON = new Cost(new Class[]{TreeSupply.class, IronSupply.class},
            new int[]{2, 1});
    @SuppressWarnings({"unchecked"})
    public static final Cost COST_RUBBER_WEAPON = new Cost(
            new Class[]{TreeSupply.class, RockSupply.class, IronSupply.class, RubberSupply.class},
            new int[]{2, 1, 1, 1});

    private static final float DAMAGED_PARTICLE_ALPHA = 3f;
    // Extended rules: the race units' extra cost per unit [natives / vikings][wood, rock, iron, chicken, gold, crystal, herbs, coal]
    static final int[][] UNIQUE_1_COST = {{0, 0, 0, 0, 0, 0, 3, 0}, {0, 0, 0, 0, 0, 0, 0, 3}}; // herbs / coal
    static final int[][] UNIQUE_2_COST = {{0, 0, 0, 0, 3, 2, 0, 0}, {0, 0, 0, 0, 5, 0, 0, 0}}; // gold + crystal / gold
    static final int[] NO_COST = new int[ExtendedResources.NUM_STORES];
    // Dart Master: two bundles of blowdarts and a crystal; Shield Maiden: an iron weapon and two gold
    static final int[][] UNIQUE_3_COST = {{0, 0, 0, 0, 1, 2, 0, 0}, {0, 0, 0, 0, 3, 1, 0, 0}};
    // the gods: a diamond weapon and a great offering - minor: 6 gold, 4 crystal; major: 12 gold, 10 crystal and
    // 6 herbs (Natives) / 6 coal (Vikings)
    static final int[] MINOR_GOD_COST = {0, 0, 0, 0, 8, 4, 0, 0, 1};
    // the elites: an iron (rock for the drummer) weapon and an offering - gold, crystal and herbs (Natives) / coal (Vikings)
    static final int[][] ELITE_1_COST = {{0, 0, 0, 0, 6, 1, 2, 0}, {0, 0, 0, 0, 6, 1, 0, 2}};
    static final int[] ELITE_2_COST = {0, 0, 0, 0, 5, 2, 0, 0};
    static final int[][] ELITE_3_COST = {{0, 0, 0, 0, 4, 1, 3, 0}, {0, 0, 0, 0, 4, 1, 0, 3}};
    public static final int ELITE_BASE_LIMIT = 2;
    static final int[][] MAJOR_GOD_COST = {{0, 0, 0, 0, 15, 10, 6, 0, 2}, {0, 0, 0, 0, 15, 10, 0, 6, 2}};

    // Maximum number of chieftains a single quarters building can produce. Change this value to
    // allow each quarters to produce more or fewer chieftains.
    public static final int DEFAULT_MAX_CHIEFTAINS_PER_QUARTERS = 10;

    private final Map<@NonNull Class<?>, @NonNull SupplyContainer> supply_containers = new HashMap<>();
    private final Map<@NonNull Class<?>, @NonNull BuildProductionContainer> build_containers = new HashMap<>();
    private @Nullable ShrineAura shrine_aura;
    private int armor_hits;
    private int tier; // 0 wood, 1 stone, 2 iron, 3 rune-carved / crystal-bound (tiers)
    private boolean chicken_barbs;
    private int reflect_hits;
    private @Nullable Afflictions afflictions; // burning
    private @Nullable HallAura hall_aura;
    private @Nullable TotemAura totem_aura;
    private @Nullable DockAura dock_aura;
    /** The ships on order at this dock (New Tides). */
    @Nullable
    Shipyard yard;

    private int armorLevel() {
        if (!getOwner().getWorld().isExtended())
            return 0;
        int id = getTemplate().getTemplateID();
        int level = tier; // stone and iron shrug off hits too
        if (id == Race.BUILDING_TOWER)
            level += getOwner().getUpgradeLevel(ResearchContainer.TOWER_ARMOR);
        else if (id == Race.BUILDING_PALISADE || id == Race.BUILDING_SHRINE)
            level += getOwner().getUpgradeLevel(ResearchContainer.WALLS);
        return Math.min(level, 3);
    }

    /** Extended rules: 0 wood, 1 stone, 2 iron (see TierContainer). */
    public int getTier() {
        return tier;
    }

    /** Rebuilt in better materials: more hit points (and as many more now as the max went up). */
    public void setTier(int new_tier) {
        int old_max = getEffectiveMaxHitPoints();
        boolean complete = build_points == old_max;
        tier = new_tier;
        int new_max = getEffectiveMaxHitPoints();
        if (complete)
            build_points = new_max;
        setHitPoints(hit_points + (new_max - old_max));
        reinsert();
    }

    /** A kept building gets back what was researched for it: whole, at its tier. */
    public void restoreTier(int t, boolean barbs) {
        chicken_barbs |= barbs;
        if (t > tier) {
            setTier(Math.min(t, 3));
        }
    }

    public boolean hasChickenBarbs() {
        return chicken_barbs;
    }

    public void setChickenBarbs() {
        chicken_barbs = true;
    }

    /** Every other hit taken by a chicken-barbed building stings back. */
    public boolean nextReflect() {
        return (++reflect_hits & 1) == 0;
    }

    /** Stone / iron towers: warriors inside throw further. */
    public float getTierRangeBonus() {
        return getTemplate().getTemplateID() == Race.BUILDING_TOWER ? 1.5f * tier : 0f;
    }

    public @NonNull Afflictions afflictions() {
        if (afflictions == null)
            afflictions = new Afflictions();
        return afflictions;
    }

    // ---- a building that burns down: below a tenth of its strength it catches fire by itself, and goes on
    // losing strength until it has been repaired above three tenths; ice makes its walls brittle
    public static final float SMOULDER_BELOW = 0.1f;
    public static final float SMOULDER_UNTIL = 0.3f;
    public static final float SMOULDER_PERIOD = 4f;
    public boolean smoulders;
    public float smoulder_time;
    public float brittle_rest;
    public Player last_hit_by;

    public boolean isFrozen() {
        return afflictions != null && afflictions.isFrozen();
    }

    /** In flames, whoever or whatever lit them. */
    public boolean isAblaze() {
        return smoulders || isBurning();
    }

    void smoulder(float t) {
        if (!isComplete()) {     // a building site starts with next to no strength: it isn't a ruin
            smoulders = false;
            if (!isBurning())
                return;
        }
        int max = getEffectiveMaxHitPoints();
        if (!smoulders && isComplete()) {
            smoulders = hit_points < (SMOULDER_BELOW * max);
            smoulder_time = 0f;
        } else if (hit_points > (SMOULDER_UNTIL * max)) {
            smoulders = false;
        }
        if (!isAblaze()) {
            return;
        }
        smoulder_time += t;
        if (smoulder_time < SMOULDER_PERIOD) {
            return;
        }
        smoulder_time -= SMOULDER_PERIOD;
        int loss = Math.max(1, max / 250);
        if (loss < hit_points) {
            setHitPoints(hit_points - loss);
        } else {
            for (int i = 0; i < 4 && !isDead(); i++) {     // (armour turns a blow aside now and then)
                hit(hit_points, 0f, 1f, (last_hit_by != null ? last_hit_by : getOwner()));
            }
        }
    }

    public boolean isBurning() {
        return afflictions != null && afflictions.isBurning();
    }

    private final Map<@NonNull DeployType, @NonNull DeployContainer> deploy_containers = new EnumMap<>(
            DeployType.class);

    private @Nullable LinearEmitter damaged_emitter = null;
    private @Nullable LinearEmitter production_emitter = null;

    private @Nullable ChieftainContainer chieftain_container = null;
    // How many chieftains this specific quarters building has already produced. Used to enforce
    // a per-quarters limit.
    private int chieftains_produced = 0;
    private @Nullable WeaponsProducer weapons_producer = null;
    private float remove_delay = 0;
    private int hit_points = 1;
    private int build_points = 0;
    private float[][] old_landscape_heights;
    private int pad_x; // the flattened pad's first height point
    private int pad_y;

    private Target rally_point = this;
    private boolean is_training_chieftain = false;

    public LandBuilding(@NonNull Player owner, @NonNull BuildingTemplate template, int grid_x, int grid_y) {
        super(owner, template);
        setGridPosition(grid_x, grid_y);
        UnitGrid unit_grid = getUnitGrid();
        float x = UnitGrid.coordinateFromGrid(grid_x);
        float y = UnitGrid.coordinateFromGrid(grid_y);
        setPosition(x, y);
        if (template.getTemplateID() == Race.BUILDING_DOCK) { // its pier leads to the open sea
            float[] seaward = Shipyard.seaward(unit_grid, grid_x, grid_y);
            setDirection(seaward[0], seaward[1]);
        }
        pushController(new NullController(this));
    }

    // Emitters register with the world in their constructors and read the building's `z`, so
    // create them only after `reinsert()` has picked up the flattened height in `place()`.
    private void createEmitters() {
        /*
           Vector3f position, float offset_z, float uv_angle,
           float emitter_radius, float emitter_height, float angle_bound, float angle_max_jump,
           int num_particles, float particles_per_second,
           Vector3f velocity, Vector3f acceleration,
           Vector4f color, Vector4f delta_color,
           Vector3f particle_radius, Vector3f growth_rate, int energy, float friction,
           int src_blend_func, int dst_blend_func,
           Texture texture
        */
        damaged_emitter = new RandomVelocityEmitter(getOwner().getWorld(), new Vector3f(getPositionX(), getPositionY(),
                getPositionZ() + getHitOffsetZ()), 0f, 0f,
                0.01f, 0.01f, 0.5f, .7f,
                -1, 4f,
                new Vector3f(0f, 0f, 5f), new Vector3f(0f, 0f, 0f),
                new Vector4f(.3f, .3f, .3f, DAMAGED_PARTICLE_ALPHA), new Vector4f(0f, 0f, 0f, 0f),
                new Vector3f(1.5f, 1.5f, 1.5f), new Vector3f(.6f, .6f, .6f), 1.5f, .75f,
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                getOwner().getWorld().getRacesResources().getDamageSmokeTextures(),
                getOwner().getWorld().getAnimationManagerRealTime());
        damaged_emitter.stop();

        float xc = getPositionX() + getTemplate().getChimneyX();
        float yc = getPositionY() + getTemplate().getChimneyY();
        float zc = getPositionZ() + getTemplate().getChimneyZ();

        float energy = 4f;
        float alpha = .6f;
        production_emitter = new RandomAccelerationEmitter(getOwner().getWorld(), new Vector3f(xc, yc, zc), 0f,
                0.01f, 0.01f, 1.5f, 0.1f,
                -1, 6f,
                new Vector3f(0f, 0f, 1.3f), new Vector3f(0f, 0f, .25f), .7f,
                new Vector4f(.35f, .35f, .35f, alpha), new Vector4f(0f, 0f, 0f, -alpha / energy),
                new Vector3f(.3f, .3f, .3f), new Vector3f(.5f, .5f, .5f), energy, 1f,
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                getOwner().getWorld().getRacesResources().getSmokeTextures(),
                getOwner().getWorld().getAnimationManagerRealTime());
        production_emitter.stop();
    }

    @Override
    public void visit(@NonNull ElementVisitor visitor) {
        visitor.visitBuilding(this);
    }

    public boolean hasRallyPoint() {
        return rally_point != this;
    }

    public Target getRallyPoint() {
        return rally_point;
    }

    @Override
    protected void doAnimate(float t) {
        if (!isDead()) {
            UnitContainer unit_container = getUnitContainer();
            if (unit_container != null)
                unit_container.animate(t);
            if (weapons_producer != null) {
                weapons_producer.animate(t);
            }

            int num_deploying = 0;
            for (DeployContainer deploy_container : deploy_containers.values()) {
                if (deploy_container.getNumSupplies() > 0 && deploy_container != yard) {
                    num_deploying++;
                }
            }
            if (num_deploying > 0) {
                float amount = t / num_deploying;
                for (DeployContainer deploy_container : deploy_containers.values()) {
                    if (deploy_container.getNumSupplies() > 0 && deploy_container != yard) {
                        deploy_container.deploy(amount);
                    }
                }
            }
            if (shrine_aura != null)
                shrine_aura.animate(t);
            if (hall_aura != null)
                hall_aura.animate(t);
            if (totem_aura != null)
                totem_aura.animate(t);
            if (dock_aura != null)
                dock_aura.animate(t);
            if (yard != null)
                yard.deploy(t); // (the shipwrights don't wait for what is being studied)
            if (afflictions != null && !isDead()) // burning
                afflictions.animate(t, this);
            if (!isDead() && getOwner().getWorld().isExtended())
                smoulder(t);
        }

        if (remove_delay > 0) {
            remove_delay -= t;
            if (remove_delay <= 0) {
                remove();
                Objects.requireNonNull(damaged_emitter).done();
                Objects.requireNonNull(production_emitter).done();
                if (weapons_producer != null)
                    weapons_producer.stopSound();
                float energy = 3f;
                float fade_speed = 2.5f;

                new RandomVelocityEmitter(getOwner().getWorld(), new Vector3f(getPositionX(), getPositionY(),
                        getPositionZ()), 0f,
                        getTemplate().getSmokeRadius(), getTemplate().getSmokeHeight(), 0.05f, (float) Math.PI,
                        getTemplate().getNumFragments(), getTemplate().getNumFragments(),
                        new Vector3f(0f, 0f, 5f), new Vector3f(0f, 0f, -25f),
                        new Vector4f(1f, 1f, 1f, energy * fade_speed), new Vector4f(0f, 0f, 0f, -fade_speed),
                        new Vector3f(1f, 1f, 1f), new Vector3f(0f, 0f, 0f), energy, .75f,
                        getOwner().getWorld().getRacesResources().getWoodFragments(),
                        getOwner().getWorld().getAnimationManagerRealTime());
            }
        }
    }

    public @Nullable UnitContainer getUnitContainer() {
        assert !isDead();
        return (UnitContainer) getSupplyContainer(Unit.class);
    }

    public @Nullable SupplyContainer getSupplyContainer(@NonNull Class<?> key) {
        assert !isDead();
        return supply_containers.get(key);
    }

    public @Nullable BuildSupplyContainer getBuildSupplyContainer(@NonNull Class<?> key) {
        assert !isDead();
        return build_containers.get(key);
    }

    public DeployContainer getDeployContainer(DeployType type) {
        assert !isDead();
        return deploy_containers.get(type);
    }

    public @Nullable ChieftainContainer getChieftainContainer() {
        assert !isDead();
        return chieftain_container;
    }

    // Returns how many chieftains this quarters building has produced so far.
    public int getChieftainsProduced() {
        return chieftains_produced;
    }

    // Returns the per-quarters chieftain limit, read from the world settings.
    public int getMaxChieftainsPerQuarters() {
        return getOwner().getWorld().getMaxChieftainsPerQuarters();
    }

    @Override
    public boolean isEnabled() {
        return !isDead();
    }

    public int getUnitCount() {
        assert !isDead();
        return getUnitContainer().getNumSupplies();
    }

    public boolean canExitTower() {
        return !isDead() && getAbilities().hasAbilities(Abilities.ATTACK) && getUnitContainer().getNumSupplies() > 0
                && getOwner().canExitTowers() &&
                !(((MountUnitContainer) getUnitContainer()).getUnit().getCurrentController() instanceof StunController);
    }

    public void exitTower() {
        assert !isDead();
        UnitContainer container = getUnitContainer();
        if (canExitTower() && hasExitCell()) {
            Unit unit = container.exit();
            if (unit != null)
                getOwner().getWorld().getNotificationListener().unitExitedTower(this, unit);
        }
    }

    public void deployUnits(@NonNull DeployType type, int num_units) {
        assert !isDead();
        getOwner().getWorld().updateGlobalChecksum(type.ordinal());
        getOwner().getWorld().updateGlobalChecksum(num_units);
        DeployContainer container = getDeployContainer(type); // a container this building doesn't have is ignored
        if (container != null)
            container.orderSupply(num_units);
    }

    /** Extended rules: peons sent out to gather gold, crystal, herbs or coal. */
    public void createRareHarvesters(@NonNull Class<? extends Supply> supply_type, int amount) {
        assert !isDead();
        createHarvesters(supply_type, amount);
    }

    public void createHarvesters(int num_tree, int num_rock, int num_iron, int num_rubber) {
        assert !isDead();
        createHarvesters(TreeSupply.class, num_tree);
        createHarvesters(RockSupply.class, num_rock);
        createHarvesters(IronSupply.class, num_iron);
        createHarvesters(RubberSupply.class, num_rubber);
    }

    private void createHarvesters(@NonNull Class<? extends Supply> supply_type, int amount) {
        Race race = getOwner().getRace();
        for (int i = 0; i < amount; i++) {
            getUnitContainer().prepareDeploy(-1);
            getUnitContainer().exit();
            Unit unit = createUnit(null, race.getUnitTemplate(Race.UNIT_PEON));
            unit.pushController(new GatherController<>(unit, null, supply_type, this));
        }
    }

    public void buildWeapons(@NonNull Class<? extends ThrowingWeapon> type, int num_weapons, boolean infinite) {
        assert !isDead();
        if (infinite)
            getOwner().getWorld().updateGlobalChecksum(num_weapons);
        else
            getOwner().getWorld().updateGlobalChecksum(1000000);
        ((BuildProductionContainer) getBuildSupplyContainer(type)).orderSupply(num_weapons, infinite);
    }

    public boolean canBuildChieftain() {
        // Check per-quarters limit: this building must not have already produced its max chieftains.
        // Also check the player's total chieftain cap across all quarters and sources.
        return !isDead() && chieftain_container != null && getOwner().canBuildChieftains() && !is_training_chieftain
                && chieftains_produced < getMaxChieftainsPerQuarters()
                && getOwner().canTrainMoreChieftains();
    }

    public boolean canStopChieftain() {
        return !isDead() && chieftain_container != null && chieftain_container.isTraining();
    }

    public void trainChieftain(boolean start) {
        if (canBuildChieftain() && start) {
            chieftain_container.startTraining();
            getOwner().setTrainingChieftain(true);
            is_training_chieftain = true;
        } else if (canStopChieftain() && !start) {
            chieftain_container.stopTraining();
            getOwner().setTrainingChieftain(false);
            is_training_chieftain = false;
        }
    }

    public void deployChieftain() {
        chieftain_container.stopTraining();
        getOwner().setTrainingChieftain(false);
        is_training_chieftain = false;
        // Increment this building's chieftain production counter so the per-quarters limit is enforced.
        chieftains_produced++;
        Unit chieftain = createUnit(null, getOwner().getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN));
        if (getOwner().hasActiveChieftain()) {
            getOwner().addExtraChieftain(chieftain);
        } else {
            getOwner().setActiveChieftain(chieftain);
        }
    }

    private @NonNull Unit createUnit(Target rally_point, @NonNull UnitTemplate template) {
        if (getOwner().getWorld().isExtended()) { // new units step out a little way from the walls
            float[] at = spawnPoint(rally_point);
            return new Unit(getOwner(), at[0], at[1], rally_point, template, null, true, true);
        }
        return new Unit(getOwner(), getPositionX(), getPositionY(), rally_point, template, null, true, true);
    }

    /**
     * Extended rules: units enter, drop off and come out about one cell further out than a classic building's
     * footprint edge (the footprint itself is smaller): quarters / armory 5 cells from the centre, towers, shrines and
     * halls 3.
     */
    @Override
    public float getInteractDistance() {
        if (!getOwner().getWorld().isExtended())
            return 0f;
        int size = getTemplate().getPlacingSize();
        return size >= 4 ? 5f : size == 3 ? 3f : 0f; // a classic quarters / armory's door is 4 cells out, a tower's 2
    }

    private static final int[][] SPAWN_DIRS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
    private int spawn_index;

    /** Where a new unit appears: on the ring, towards the rally point, otherwise going round. */
    private float @NonNull [] spawnPoint(@Nullable Target rally_point) {
        float r = getInteractDistance() * HeightMap.METERS_PER_UNIT_GRID;
        int best = spawn_index++ % SPAWN_DIRS.length;
        if (rally_point != null && rally_point != this) {
            float rx = rally_point.getPositionX() - getPositionX(), ry = rally_point.getPositionY() - getPositionY();
            float best_dot = -Float.MAX_VALUE;
            for (int i = 0; i < SPAWN_DIRS.length; i++) {
                float dot = (rx * SPAWN_DIRS[i][0] + ry * SPAWN_DIRS[i][1]) / (SPAWN_DIRS[i][0] != 0
                        && SPAWN_DIRS[i][1] != 0 ? 1.4142135f : 1f);
                if (dot > best_dot) {
                    best_dot = dot;
                    best = i;
                }
            }
        }
        float k = SPAWN_DIRS[best][0] != 0 && SPAWN_DIRS[best][1] != 0 ? .70710677f : 1f;
        float x = getPositionX() + SPAWN_DIRS[best][0] * k * r, y = getPositionY() + SPAWN_DIRS[best][1] * k * r;
        float max = getOwner().getWorld().getHeightMap().getMetersPerWorld() - HeightMap.METERS_PER_UNIT_GRID;
        x = Math.max(HeightMap.METERS_PER_UNIT_GRID, Math.min(max, x));
        y = Math.max(HeightMap.METERS_PER_UNIT_GRID, Math.min(max, y));
        return new float[]{x, y};
    }

    public void createArmy(int num_peon, int num_rock, int num_iron, int num_rubber) {
        assert !isDead();
        createArmy(num_peon, Race.UNIT_PEON);
        createArmy(num_rock, Race.UNIT_WARRIOR_ROCK);
        createArmy(num_iron, Race.UNIT_WARRIOR_IRON);
        createArmy(num_rubber, Race.UNIT_WARRIOR_RUBBER);
    }

    @Override
    public void createUnits(int unit_template, int amount) {
        assert !isDead();
        createArmy(amount, unit_template);
    }

    private void createArmy(int amount, int template) {
        Race race = getOwner().getRace();
        checkRallyPoint();
        for (int i = 0; i < amount; i++) {
            getUnitContainer().prepareDeploy(-1);
            getUnitContainer().exit();
            Unit unit = createUnit(hasRallyPoint() ? rally_point : null, race.getUnitTemplate(template));
            if (getAbilities().hasAbilities(Abilities.REPRODUCE) && !hasRallyPoint()) {
                unit.pushController(new TransferUnitController(unit));
            }
        }
    }

    public void createTransporters(int num_tree, int num_rock, int num_iron, int num_rubber) {
        assert !isDead();
        createTransporters(num_tree, TreeSupply.class);
        createTransporters(num_rock, RockSupply.class);
        createTransporters(num_iron, IronSupply.class);
        createTransporters(num_rubber, RubberSupply.class);
    }

    private void checkRallyPoint() {
        if (hasRallyPoint() && rally_point.isDead())
            rally_point = this;
    }

    /** A load without a rally point goes to the nearest other armory or ship. */
    void haulOff(Unit unit) {
        if (!hasRallyPoint() && getOwner().getWorld().isExtended()) {
            unit.pushController(new HaulController(unit, this));
        }
    }

    private void createTransporters(int amount, Class<? extends Supply> supply) {
        Race race = getOwner().getRace();
        checkRallyPoint();
        for (int i = 0; i < amount; i++) {
            getUnitContainer().prepareDeploy(-1);
            getUnitContainer().exit();
            Unit unit = createUnit(hasRallyPoint() ? rally_point : null, race.getUnitTemplate(Race.UNIT_PEON));
            unit.getSupplyContainer().increaseSupply(unit.getSupplyContainer().getMaxSupplyCount(), supply);
            haulOff(unit);
            //    getSupplyContainer(supply).increaseSupply(-unit.getSupplyContainer().getMaxSupplyCount());
            //    getSupplyContainer(supply).prepareDeploy(-unit.getSupplyContainer().getMaxSupplyCount());
        }

    }

    /**
     * This building's max HP after applying the building health multiplier. Deliberately a live
     * method rather than a cached field, same reasoning as Unit.getEffectiveMaxHitPoints() - keeps a
     * single source of truth rather than risking a stale cached value if the setting were ever changed
     * mid-game (e.g. via a future in-game settings change).
     */
    @Override
    public final int getEffectiveMaxHitPoints() {
        int max = Math.round(getTemplate().getMaxHitPoints() * getOwner().getWorld().getBuildingHealthMultiplier());
        return tier == 0 ? max : max * (tier + 2) / 2; // stone x1.5, iron x2, rune x2.5 (tiers)
    }

    /** Construction progress in hit points (equal to the max once built). */
    public int getBuildPoints() {
        return build_points;
    }

    public boolean isDamaged() {
        assert !isDead();
        return hit_points > 0 && hit_points < getEffectiveMaxHitPoints();
    }

    public int getHitPoints() {
        return hit_points;
    }

    /** A New Tides armory's training slot for a race unit: its time and weapons from NewTidesStats. */
    private @NonNull DeployContainer train(@NonNull DeployType type, boolean vikings, int kind,
            @NonNull Class<?> weapon) {
        int defaults = kind == Race.UNIT_CHAMPION || kind == Race.UNIT_SHAMAN || kind == Race.UNIT_SPINNER ? 2 : 1;
        float defaultSeconds = kind == Race.UNIT_CHAMPION ? 3f : kind == Race.UNIT_SCOUT
                || kind == Race.UNIT_MELEE_LIGHT ? .75f : kind == Race.UNIT_SHAMAN ? 4f : kind == Race.UNIT_MELEE_HEAVY ? 1.5f : kind == Race.UNIT_CRYSTAL ? 1.75f : kind == Race.UNIT_SPINNER ? 2.5f : 1f;
        float seconds = NewTidesStats.trainSeconds(vikings, kind, defaultSeconds);
        int weapons = NewTidesStats.weapons(vikings, kind, defaults);
        return weapons > 1 ? new MultiWeaponDeployContainer(this, seconds, type, weapon, weapons) : new DeployContainer(
                this, seconds, type, weapon);
    }

    private void setHitPoints(int new_hit_points) {
        final float MIN_ENERGY = 3f;
        final float MAX_ENERGY = 5f;
        Objects.requireNonNull(damaged_emitter);
        final int START_SMOKE = getEffectiveMaxHitPoints() / 2;
        hit_points = Math.max(Math.min(new_hit_points, getEffectiveMaxHitPoints()), 0);
        if (build_points == getEffectiveMaxHitPoints() && hit_points < START_SMOKE) {
            float energy = MIN_ENERGY + ((1 - (float) hit_points / (START_SMOKE)) * (MAX_ENERGY - MIN_ENERGY));
            damaged_emitter.start();
            damaged_emitter.setDeltaColor(new Vector4f(0f, 0f, 0f, -DAMAGED_PARTICLE_ALPHA / energy));
            damaged_emitter.setEnergy(energy);
        } else {
            damaged_emitter.stop();
        }
    }

    public void repair(int amount) {
        assert !isDead();
        assert isPlaced();
        if (!isDamaged())
            return;

        setHitPoints(hit_points + amount);
        if (build_points < getEffectiveMaxHitPoints()) {
            build_points = Math.min(build_points + amount, getEffectiveMaxHitPoints());
            reinsert();
            if (build_points == getEffectiveMaxHitPoints()) {
                if (isBridge()) // finished - walkable now
                    BridgeSpan.open(this);
                getOwner().getWorld().getNotificationListener().newSelectableNotification(this);
                getAbilities().addAbilities(getTemplate().getAbilities());
                supply_containers.put(Unit.class, getTemplate().getUnitContainerFactory().createContainer(this));
                if (getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)) {
                    SupplyContainer tree_supply = new SupplyContainer(MAX_SUPPLY_COUNT);
                    SupplyContainer rock_supply = new SupplyContainer(MAX_SUPPLY_COUNT);
                    SupplyContainer iron_supply = new SupplyContainer(MAX_SUPPLY_COUNT);
                    SupplyContainer rubber_supply = new SupplyContainer(MAX_SUPPLY_COUNT);
                    supply_containers.put(TreeSupply.class, tree_supply);
                    supply_containers.put(RockSupply.class, rock_supply);
                    supply_containers.put(IronSupply.class, iron_supply);
                    supply_containers.put(RubberSupply.class, rubber_supply);

                    SupplyContainer rock_weapon_container = new SupplyContainer(MAX_SUPPLY_COUNT);
                    supply_containers.put(RockAxeWeapon.class, rock_weapon_container);
                    supply_containers.put(RockSpearWeapon.class, rock_weapon_container);
                    SupplyContainer iron_weapon_container = new SupplyContainer(MAX_SUPPLY_COUNT);
                    supply_containers.put(IronAxeWeapon.class, iron_weapon_container);
                    supply_containers.put(IronSpearWeapon.class, iron_weapon_container);
                    SupplyContainer rubber_weapon_container = new SupplyContainer(MAX_SUPPLY_COUNT);
                    supply_containers.put(RubberAxeWeapon.class, rubber_weapon_container);
                    supply_containers.put(RubberSpearWeapon.class, rubber_weapon_container);

                    BuildProductionContainer rock_axe_weapon = new BuildProductionContainer(BuildSpinner.INFINITE_LIMIT,
                            rock_weapon_container,
                            this,
                            COST_ROCK_WEAPON,
                            40f);
                    BuildProductionContainer iron_axe_weapon = new BuildProductionContainer(BuildSpinner.INFINITE_LIMIT,
                            iron_weapon_container,
                            this,
                            COST_IRON_WEAPON,
                            80f);
                    BuildProductionContainer rubber_axe_weapon = new BuildProductionContainer(
                            BuildSpinner.INFINITE_LIMIT,
                            rubber_weapon_container,
                            this,
                            COST_RUBBER_WEAPON,
                            120f);
                    build_containers.put(RockAxeWeapon.class, rock_axe_weapon);
                    build_containers.put(IronAxeWeapon.class, iron_axe_weapon);
                    build_containers.put(RubberAxeWeapon.class, rubber_axe_weapon);
                    BuildProductionContainer[] production_containers = new BuildProductionContainer[]{rock_axe_weapon, iron_axe_weapon, rubber_axe_weapon};

                    weapons_producer = new WeaponsProducer(this, (WorkerUnitContainer) getUnitContainer(),
                            production_containers, Objects.requireNonNull(production_emitter));

                    deploy_containers.put(DeployType.ROCK_WARRIOR, new DeployContainer(this, 1f,
                            DeployType.ROCK_WARRIOR, RockAxeWeapon.class));
                    deploy_containers.put(DeployType.IRON_WARRIOR, new DeployContainer(this, 1.5f,
                            DeployType.IRON_WARRIOR, IronAxeWeapon.class));
                    deploy_containers.put(DeployType.RUBBER_WARRIOR, new DeployContainer(this, 2f,
                            DeployType.RUBBER_WARRIOR, RubberAxeWeapon.class));
                    deploy_containers.put(DeployType.PEON, new DeployContainer(this, .5f, DeployType.PEON, null));
                    deploy_containers.put(DeployType.PEON_HARVEST_TREE, new DeployContainer(this, .5f,
                            DeployType.PEON_HARVEST_TREE, null));
                    deploy_containers.put(DeployType.PEON_TRANSPORT_TREE, new DeployContainer(this, .5f,
                            DeployType.PEON_TRANSPORT_TREE, TreeSupply.class));
                    deploy_containers.put(DeployType.PEON_HARVEST_ROCK, new DeployContainer(this, .5f,
                            DeployType.PEON_HARVEST_ROCK, null));
                    deploy_containers.put(DeployType.PEON_TRANSPORT_ROCK, new DeployContainer(this, .5f,
                            DeployType.PEON_TRANSPORT_ROCK, RockSupply.class));
                    deploy_containers.put(DeployType.PEON_HARVEST_IRON, new DeployContainer(this, .5f,
                            DeployType.PEON_HARVEST_IRON, null));
                    deploy_containers.put(DeployType.PEON_TRANSPORT_IRON, new DeployContainer(this, .5f,
                            DeployType.PEON_TRANSPORT_IRON, IronSupply.class));
                    deploy_containers.put(DeployType.PEON_HARVEST_RUBBER, new DeployContainer(this, .5f,
                            DeployType.PEON_HARVEST_RUBBER, null));
                    deploy_containers.put(DeployType.PEON_TRANSPORT_RUBBER, new DeployContainer(this, .5f,
                            DeployType.PEON_TRANSPORT_RUBBER, RubberSupply.class));
                    if (getOwner().getWorld().isExtended()) {
                        for (Class<? extends Supply> rare : ExtendedResources.RARE) // gold, crystal, herbs, coal
                            supply_containers.put(rare, new SupplyContainer(MAX_SUPPLY_COUNT));
                        deploy_containers.put(DeployType.PEON_HARVEST_GOLD, new DeployContainer(this, .5f,
                                DeployType.PEON_HARVEST_GOLD, null));
                        deploy_containers.put(DeployType.PEON_HARVEST_CRYSTAL, new DeployContainer(this, .5f,
                                DeployType.PEON_HARVEST_CRYSTAL, null));
                        deploy_containers.put(DeployType.PEON_HARVEST_HERBS, new DeployContainer(this, .5f,
                                DeployType.PEON_HARVEST_HERBS, null));
                        deploy_containers.put(DeployType.PEON_HARVEST_COAL, new DeployContainer(this, .5f,
                                DeployType.PEON_HARVEST_COAL, null));
                        deploy_containers.put(DeployType.PEON_HARVEST_DIAMOND, new DeployContainer(this, .5f,
                                DeployType.PEON_HARVEST_DIAMOND, null));
                        // the race's own units (need a finished race hall): Blowgunner / Fire Thrower,
                        // Jaguar Warrior / Berserker
                        boolean vikings = ExtendedCombat.isVikings(getOwner());
                        // the arsenal: crafted weapons and the warriors who use them
                        supply_containers.put(com.oddlabs.tt.model.weapon.CrystalWeapon.class, new SupplyContainer(
                                MAX_SUPPLY_COUNT));
                        supply_containers.put(com.oddlabs.tt.model.weapon.DiamondWeapon.class, new SupplyContainer(
                                MAX_SUPPLY_COUNT));
                        supply_containers.put(com.oddlabs.tt.model.weapon.DartWeapon.class, new SupplyContainer(
                                MAX_SUPPLY_COUNT));
                        for (DeployType craft : new DeployType[]{DeployType.CRAFT_CRYSTAL, DeployType.CRAFT_DIAMOND, DeployType.CRAFT_DARTS})
                            deploy_containers.put(craft, CraftContainer.create(this, craft));
                        // (train times and weapons per unit: NewTidesStats)
                        deploy_containers.put(DeployType.CRYSTAL_WARRIOR, train(DeployType.CRYSTAL_WARRIOR, vikings,
                                Race.UNIT_CRYSTAL,
                                com.oddlabs.tt.model.weapon.CrystalWeapon.class));
                        deploy_containers.put(DeployType.DIAMOND_GUARD, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_DIAMOND, 2.5f), // a Forge must stand
                                DeployType.DIAMOND_GUARD, com.oddlabs.tt.model.weapon.DiamondWeapon.class,
                                NewTidesStats.weapons(vikings, Race.UNIT_DIAMOND, 1), NO_COST, Race.BUILDING_FORGE));
                        deploy_containers.put(DeployType.UNIQUE_3,
                                (vikings ? (DeployContainer) (new RareDeployContainer(this, NewTidesStats.trainSeconds(
                                        vikings,
                                        Race.UNIT_UNIQUE_3, 2f), DeployType.UNIQUE_3, IronAxeWeapon.class,
                                        NewTidesStats.weapons(vikings, Race.UNIT_UNIQUE_3, 1), ElementalTribe.cost(
                                                getOwner(),
                                                Race.UNIT_UNIQUE_3, UNIQUE_3_COST[1]),
                                        Race.BUILDING_HALL)) : (DeployContainer) (new RareDeployContainer(this,
                                                NewTidesStats.trainSeconds(vikings,
                                                        Race.UNIT_UNIQUE_3, 1.75f), DeployType.UNIQUE_3,
                                                DartWeapon.class,
                                                NewTidesStats.weapons(vikings, Race.UNIT_UNIQUE_3, 2),
                                                ElementalTribe.cost(getOwner(),
                                                        Race.UNIT_UNIQUE_3, UNIQUE_3_COST[0]), Race.BUILDING_HALL))));
                        deploy_containers.put(DeployType.ELITE_1, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_ELITE_1, 3f), DeployType.ELITE_1,
                                IronAxeWeapon.class, NewTidesStats.weapons(vikings, Race.UNIT_ELITE_1, 1),
                                ElementalTribe.cost(getOwner(), Race.UNIT_ELITE_1, ELITE_1_COST[(vikings ? 1 : 0)]),
                                Race.BUILDING_TOTEM).limit(ELITE_BASE_LIMIT));
                        deploy_containers.put(DeployType.ELITE_2, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_ELITE_2, 2.5f), DeployType.ELITE_2,
                                IronAxeWeapon.class, NewTidesStats.weapons(vikings, Race.UNIT_ELITE_2, 1),
                                ElementalTribe.cost(getOwner(), Race.UNIT_ELITE_2, ELITE_2_COST),
                                Race.BUILDING_TOTEM).limit(ELITE_BASE_LIMIT));
                        deploy_containers.put(DeployType.ELITE_3, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_ELITE_3, 2.5f), DeployType.ELITE_3,
                                RockAxeWeapon.class, NewTidesStats.weapons(vikings, Race.UNIT_ELITE_3, 1),
                                ElementalTribe.cost(getOwner(), Race.UNIT_ELITE_3, ELITE_3_COST[(vikings ? 1 : 0)]),
                                Race.BUILDING_TOTEM).limit(ELITE_BASE_LIMIT));
                        deploy_containers.put(DeployType.UNIQUE_1, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_UNIQUE_1, 1.25f),
                                DeployType.UNIQUE_1, com.oddlabs.tt.model.weapon.DartWeapon.class,
                                NewTidesStats.weapons(vikings, Race.UNIT_UNIQUE_1, 1), NO_COST, Race.BUILDING_HALL));
                        deploy_containers.put(DeployType.UNIQUE_2, new RareDeployContainer(this,
                                NewTidesStats.trainSeconds(vikings, Race.UNIT_UNIQUE_2, 2f), DeployType.UNIQUE_2,
                                IronAxeWeapon.class, NewTidesStats.weapons(vikings, Race.UNIT_UNIQUE_2, 1),
                                ElementalTribe.cost(getOwner(), Race.UNIT_UNIQUE_2, UNIQUE_2_COST[(vikings ? 1 : 0)]),
                                Race.BUILDING_HALL));
                        deploy_containers.put(DeployType.CHAMPION, train(DeployType.CHAMPION, vikings,
                                Race.UNIT_CHAMPION, IronAxeWeapon.class));
                        deploy_containers.put(DeployType.SCOUT, train(DeployType.SCOUT, vikings, Race.UNIT_SCOUT,
                                RockAxeWeapon.class));
                        deploy_containers.put(DeployType.RESEARCH_ARMOR, new ResearchContainer(this,
                                DeployType.RESEARCH_ARMOR, ResearchContainer.ARMOR));
                        deploy_containers.put(DeployType.RESEARCH_SPEED, new ResearchContainer(this,
                                DeployType.RESEARCH_SPEED, ResearchContainer.SPEED));
                        deploy_containers.put(DeployType.RESEARCH_TOOLS, new ResearchContainer(this,
                                DeployType.RESEARCH_TOOLS, ResearchContainer.TOOLS));
                        deploy_containers.put(DeployType.RESEARCH_RANGE, new ResearchContainer(this,
                                DeployType.RESEARCH_RANGE, ResearchContainer.RANGE));
                        deploy_containers.put(DeployType.RESEARCH_SMITHING, new ResearchContainer(this,
                                DeployType.RESEARCH_SMITHING, ResearchContainer.SMITHING));
                        deploy_containers.put(DeployType.RESEARCH_DRILL, new ResearchContainer(this,
                                DeployType.RESEARCH_DRILL, ResearchContainer.DRILL));
                        // Shaman / Skald: two rock weapons, a while to train; Slinger: one rock weapon
                        deploy_containers.put(DeployType.SHAMAN, train(DeployType.SHAMAN, vikings, Race.UNIT_SHAMAN,
                                RockAxeWeapon.class));
                        deploy_containers.put(DeployType.SLINGER, train(DeployType.SLINGER, vikings, Race.UNIT_SLINGER,
                                RockAxeWeapon.class));
                        // Melee warriors: a rock weapon for the light one, an iron one for the heavy one
                        deploy_containers.put(DeployType.MELEE_LIGHT, train(DeployType.MELEE_LIGHT, vikings,
                                Race.UNIT_MELEE_LIGHT, RockAxeWeapon.class));
                        deploy_containers.put(DeployType.MELEE_HEAVY, train(DeployType.MELEE_HEAVY, vikings,
                                Race.UNIT_MELEE_HEAVY, IronAxeWeapon.class));
                        // the chicken whirler: chicken weapons
                        deploy_containers.put(DeployType.SPINNER, train(DeployType.SPINNER, vikings, Race.UNIT_SPINNER,
                                RubberAxeWeapon.class));
                    }
                } else if (getAbilities().hasAbilities(Abilities.REPRODUCE)) {
                    chieftain_container = new ChieftainContainer(this);
                    deploy_containers.put(DeployType.PEON, new DeployContainer(this, .5f, DeployType.PEON, null));
                }
                if (getTemplate().getTemplateID() == Race.BUILDING_SHRINE)
                    shrine_aura = new ShrineAura(this);
                if (getTemplate().getTemplateID() == Race.BUILDING_HALL)
                    hall_aura = new HallAura(this, ExtendedCombat.isVikings(getOwner()));
                if (getTemplate().getTemplateID() == Race.BUILDING_TOTEM)
                    totem_aura = new TotemAura(this, ExtendedCombat.isVikings(getOwner()));
                if (getTemplate().getTemplateID() == Race.BUILDING_DOCK)
                    dock_aura = new DockAura(this);
                if (getOwner().getWorld().isExtended()) { // every building can be rebuilt in stone, then iron
                    deploy_containers.put(DeployType.UPGRADE_STONE, new TierContainer(this, DeployType.UPGRADE_STONE,
                            TierContainer.STONE));
                    deploy_containers.put(DeployType.UPGRADE_IRON, new TierContainer(this, DeployType.UPGRADE_IRON,
                            TierContainer.IRON));
                    deploy_containers.put(DeployType.UPGRADE_CHICKEN, new TierContainer(this,
                            DeployType.UPGRADE_CHICKEN,
                            TierContainer.CHICKEN));
                    deploy_containers.put(DeployType.UPGRADE_RUNE, new TierContainer(this, DeployType.UPGRADE_RUNE,
                            TierContainer.RUNE));
                }
                if (getOwner().getWorld().isExtended()) { // upgrades researched at every building
                    switch (getTemplate().getTemplateID()) {
                        case Race.BUILDING_QUARTERS -> {
                            deploy_containers.put(DeployType.RESEARCH_GROWTH,
                                    new ResearchContainer(this, DeployType.RESEARCH_GROWTH, ResearchContainer.GROWTH));
                            deploy_containers.put(DeployType.RESEARCH_STURDY,
                                    new ResearchContainer(this, DeployType.RESEARCH_STURDY, ResearchContainer.STURDY));
                            deploy_containers.put(DeployType.RESEARCH_BASKETS,
                                    new ResearchContainer(this, DeployType.RESEARCH_BASKETS,
                                            ResearchContainer.BASKETS));
                            deploy_containers.put(DeployType.RESEARCH_VIGOR,
                                    new ResearchContainer(this, DeployType.RESEARCH_VIGOR, ResearchContainer.VIGOR));
                            deploy_containers.put(DeployType.RESEARCH_BUILDINGS, new ResearchContainer(this,
                                    DeployType.RESEARCH_BUILDINGS, ResearchContainer.BUILDINGS));
                            deploy_containers.put(DeployType.RESEARCH_GREAT_TRIBE, new ResearchContainer(this,
                                    DeployType.RESEARCH_GREAT_TRIBE, ResearchContainer.GREAT_TRIBE));
                        }
                        case Race.BUILDING_TOWER -> {
                            deploy_containers.put(DeployType.RESEARCH_TOWER_RANGE, new ResearchContainer(this,
                                    DeployType.RESEARCH_TOWER_RANGE, ResearchContainer.TOWER_RANGE));
                            deploy_containers.put(DeployType.RESEARCH_TOWER_ARMOR, new ResearchContainer(this,
                                    DeployType.RESEARCH_TOWER_ARMOR, ResearchContainer.TOWER_ARMOR));
                            deploy_containers.put(DeployType.RESEARCH_VOLLEY, new ResearchContainer(this,
                                    DeployType.RESEARCH_VOLLEY, ResearchContainer.VOLLEY));
                        }
                        case Race.BUILDING_SHRINE -> {
                            deploy_containers.put(DeployType.RESEARCH_BLESSING, new ResearchContainer(this,
                                    DeployType.RESEARCH_BLESSING, ResearchContainer.BLESSING));
                            deploy_containers.put(DeployType.RESEARCH_LORE, new ResearchContainer(this,
                                    DeployType.RESEARCH_LORE, ResearchContainer.LORE));
                            deploy_containers.put(DeployType.RESEARCH_ARCANE_POWER, new ResearchContainer(this,
                                    DeployType.RESEARCH_ARCANE_POWER, ResearchContainer.ARCANE_POWER));
                            deploy_containers.put(DeployType.RESEARCH_COURAGE_MASTERY, new ResearchContainer(this,
                                    DeployType.RESEARCH_COURAGE_MASTERY, ResearchContainer.COURAGE_MASTERY));
                        }
                        case Race.BUILDING_PALISADE -> {
                            deploy_containers.put(DeployType.RESEARCH_WALLS,
                                    new ResearchContainer(this, DeployType.RESEARCH_WALLS, ResearchContainer.WALLS));
                            deploy_containers.put(DeployType.RESEARCH_STAKES,
                                    new ResearchContainer(this, DeployType.RESEARCH_STAKES, ResearchContainer.STAKES));
                            deploy_containers.put(DeployType.RESEARCH_WALL_LIMIT, new ResearchContainer(this,
                                    DeployType.RESEARCH_WALL_LIMIT, ResearchContainer.WALL_LIMIT));
                        }
                        case Race.BUILDING_FORGE -> { // learning the special weapons, a better edge for each
                            DeployType[] types = {DeployType.RESEARCH_CRYSTAL_CRAFT, DeployType.RESEARCH_DIAMOND_CRAFT, DeployType.RESEARCH_ROCK_EDGE, DeployType.RESEARCH_IRON_TEMPER, DeployType.RESEARCH_CHICKEN_BOUNCE, DeployType.RESEARCH_CRYSTAL_FACET, DeployType.RESEARCH_DIAMOND_EDGE};
                            for (int k = 0; k < types.length; k++)
                                deploy_containers.put(types[k], new ResearchContainer(this, types[k],
                                        ResearchContainer.CRYSTAL_CRAFT + k));
                        }
                        case Race.BUILDING_TOTEM -> { // the totem's / stone's own upgrades
                            deploy_containers.put(DeployType.RESEARCH_RUNE_REACH, new ResearchContainer(this,
                                    DeployType.RESEARCH_RUNE_REACH, ResearchContainer.RUNE_REACH));
                            deploy_containers.put(DeployType.RESEARCH_RUNE_MIGHT, new ResearchContainer(this,
                                    DeployType.RESEARCH_RUNE_MIGHT, ResearchContainer.RUNE_MIGHT));
                            deploy_containers.put(DeployType.RESEARCH_RUNE_WARD, new ResearchContainer(this,
                                    DeployType.RESEARCH_RUNE_WARD, ResearchContainer.RUNE_WARD));
                        }
                        case Race.BUILDING_DOCK -> { // ships and their upgrades
                            yard = new Shipyard(this);
                            deploy_containers.put(DeployType.BUILD_SHIP, yard);
                            deploy_containers.put(DeployType.RESEARCH_SHIP_OARS, new ResearchContainer(this,
                                    DeployType.RESEARCH_SHIP_OARS, ResearchContainer.SHIP_OARS));
                            deploy_containers.put(DeployType.RESEARCH_SHIP_HULL, new ResearchContainer(this,
                                    DeployType.RESEARCH_SHIP_HULL, ResearchContainer.SHIP_HULL));
                            deploy_containers.put(DeployType.RESEARCH_FLEET, new ResearchContainer(this,
                                    DeployType.RESEARCH_FLEET, ResearchContainer.FLEET));
                            deploy_containers.put(DeployType.RESEARCH_CARGO, new ResearchContainer(this,
                                    DeployType.RESEARCH_CARGO, ResearchContainer.CARGO));
                            deploy_containers.put(DeployType.RESEARCH_BRIDGES, new ResearchContainer(this,
                                    DeployType.RESEARCH_BRIDGES, ResearchContainer.BRIDGES));
                        }
                        case Race.BUILDING_MARKET -> { // trading and gifts
                            for (int k = DeployType.MARKET_WOOD.ordinal(); k <= DeployType.GIFT_GOLD.ordinal(); k++) {
                                DeployType type = DeployType.values()[k];
                                deploy_containers.put(type, new MarketContainer(this, type));
                            }
                        }
                        case Race.BUILDING_HALL -> { // the race upgrades
                            boolean vik = ExtendedCombat.isVikings(getOwner()); // and the gods, one at a time
                            deploy_containers.put(DeployType.MINOR_GOD, new GodContainer(this, DeployType.MINOR_GOD,
                                    Race.UNIT_MINOR_GOD, NewTidesStats.weapons(vik, Race.UNIT_MINOR_GOD, 1),
                                    ElementalTribe.cost(getOwner(), Race.UNIT_MINOR_GOD, MINOR_GOD_COST),
                                    NewTidesStats.trainSeconds(vik, Race.UNIT_MINOR_GOD, 40f)));
                            deploy_containers.put(DeployType.MAJOR_GOD, new GodContainer(this, DeployType.MAJOR_GOD,
                                    Race.UNIT_MAJOR_GOD, NewTidesStats.weapons(vik, Race.UNIT_MAJOR_GOD, 2),
                                    ElementalTribe.cost(getOwner(), Race.UNIT_MAJOR_GOD, MAJOR_GOD_COST[(vik ? 1 : 0)]),
                                    NewTidesStats.trainSeconds(vik, Race.UNIT_MAJOR_GOD, 70f)));
                            deploy_containers.put(DeployType.RESEARCH_RACE_1, new ResearchContainer(this,
                                    DeployType.RESEARCH_RACE_1, ResearchContainer.RACE_1));
                            deploy_containers.put(DeployType.RESEARCH_RACE_2, new ResearchContainer(this,
                                    DeployType.RESEARCH_RACE_2, ResearchContainer.RACE_2));
                            deploy_containers.put(DeployType.RESEARCH_FOCUS, new ResearchContainer(this,
                                    DeployType.RESEARCH_FOCUS, ResearchContainer.FOCUS));
                            deploy_containers.put(DeployType.RESEARCH_PROSPECTING, new ResearchContainer(this,
                                    DeployType.RESEARCH_PROSPECTING, ResearchContainer.PROSPECTING));
                            deploy_containers.put(DeployType.RESEARCH_ELITE_RANKS, new ResearchContainer(this,
                                    DeployType.RESEARCH_ELITE_RANKS, ResearchContainer.ELITE_RANKS));
                            deploy_containers.put(DeployType.RESEARCH_ELITE_TRAINING, new ResearchContainer(this,
                                    DeployType.RESEARCH_ELITE_TRAINING, ResearchContainer.ELITE_TRAINING));
                            deploy_containers.put(DeployType.RESEARCH_FAR_SIGHT, new ResearchContainer(this,
                                    DeployType.RESEARCH_FAR_SIGHT, ResearchContainer.FAR_SIGHT));
                        }
                        default -> {
                        }
                    }
                }
            }
        }
    }

    public static boolean isPlacingLegal(@NonNull Player owner, @NonNull BuildingTemplate template, int grid_x,
            int grid_y) {
        return isPlacingLegal(owner, owner.getWorld().getUnitGrid(), template, grid_x, grid_y);
    }

    /** As above for nobody in particular: whoever stands there steps aside. */
    public static boolean isPlacingLegal(@NonNull UnitGrid unit_grid, @NonNull BuildingTemplate template, int grid_x,
            int grid_y) {
        return isPlacingLegal(null, unit_grid, template, grid_x, grid_y);
    }

    private static boolean isPlacingLegal(@Nullable Player owner, @NonNull UnitGrid unit_grid,
            @NonNull BuildingTemplate template, int grid_x, int grid_y) {
        if (unit_grid.open_country && template.getTemplateID() == Race.BUILDING_DOCK
                && !unit_grid.isShore(grid_x, grid_y))
            return false; // a dock stands at the water
        if (unit_grid.open_country && template.getTemplateID() == Race.BUILDING_DOCK) // cut into the shore, however steep
            return freeFormPlacingLegal(unit_grid, grid_x, grid_y, template.getPlacingSize(), true, true);
        if (template.hasCompactFootprint() && (unit_grid.getHeightMap().getWorld().isFreeForm()
                || unit_grid.getHeightMap().getWorld().isExtended()))
            return freeFormPlacingLegal(unit_grid, grid_x, grid_y, template.getPlacingSize(), true, false);
        return doIsPlacingLegal(owner, unit_grid, grid_x, grid_y, template.getPlacingSize());
    }

    // TT2 bridges: a finished span's own region (BridgeSpan)
    private com.oddlabs.tt.pathfinder.@Nullable Region bridge_region;

    com.oddlabs.tt.pathfinder.@Nullable Region bridgeRegion() {
        return bridge_region;
    }

    void setBridgeRegion(com.oddlabs.tt.pathfinder.@Nullable Region region) {
        bridge_region = region;
    }

    private int bridge_sea_mask; // which of its cells were shallows to ships before it

    int bridgeSeaMask() {
        return bridge_sea_mask;
    }

    void setBridgeSeaMask(int mask) {
        bridge_sea_mask = mask;
    }

    /** Standing (partly) on a bridge's deck. */
    private boolean onBridgeDeck() {
        var grid = getUnitGrid();
        for (int dy = -2; dy <= 2; dy++)
            for (int dx = -2; dx <= 2; dx++)
                if (grid.isBridgeDeck(getGridX() + dx, getGridY() + dy))
                    return true;
        return false;
    }

    private boolean isBridge() {
        return getTemplate().getType() == BuildingTemplate.TYPE_BRIDGE;
    }

    public boolean isPlacingLegal() {
        if (isBridge())
            return !isDead() && getOwner().canBuild(getTemplate().getTemplateID())
                    && BridgeSpan.isPlacingLegal(getUnitGrid(), getGridX(), getGridY());
        if (roundFootprint()) // all the cells it will take, not the smaller square
            return !isDead() && getOwner().canBuild(getTemplate().getTemplateID())
                    && isPlacingLegal(getOwner(), getUnitGrid(), getTemplate(), getGridX(), getGridY());
        return !isDead() && getOwner().canBuild(getTemplate().getTemplateID()) &&
                doIsPlacingLegal(getOwner(), getUnitGrid(), getGridX(), getGridY(),
                        getTemplate().getPlacingSize() - PLACING_BORDER);
    }

    public boolean isPlaced() {
        assert !isDead();
        return build_points != 0;
    }

    public boolean isComplete() {
        return build_points == getEffectiveMaxHitPoints();
    }

    @Override
    public float getHitOffsetZ() {
        return getTemplate().getHitOffsetZ(getRenderLevel().ordinal());
    }

    /**
     * Free-form rule: is cell (x, y) of an n x n footprint inside the round footprint (the circle inscribed in the
     * square)? Always true in the classic rules.
     */
    static boolean inRoundFootprint(boolean free_form, int x, int y, int n) {
        if (!free_form)
            return true;
        int dx2 = 2 * x - (n - 1), dy2 = 2 * y - (n - 1); // doubled offsets from the centre (integer maths)
        int r2 = n + 1; // doubled radius n/2 + 1/2 ... squared below with a little slack for n > 3
        return dx2 * dx2 + dy2 * dy2 <= r2 * r2 - (n > 3 ? 2 * n : 0);
    }

    /**
     * Free-form rule: the diameter, in cells, of the round footprint a building of this placing size occupies. Smaller
     * than the classic square (which also keeps a free border around it), so buildings sit closer together and
     * towers take little more ground than their own posts.
     */
    public static int freeFormDiameter(int placing_size) {
        return switch (placing_size) {
            case 6, 5 -> 5; // quarters about as wide as the house itself (was 7)
            case 4 -> 5;
            case 3 -> 3;
            case 2 -> 1;
            default -> Math.max(1, 2 * placing_size - 3);
        };
    }

    /** Free-form rule: is the cell (dx, dy) cells from the centre inside a round footprint n cells across? */
    static boolean inFreeFormFootprint(int dx, int dy, int n) {
        return inFreeFormFootprint(dx, dy, n, false);
    }

    /**
     * compact: the disc without its four pairs of side cells (a rounded diamond, ~1 m less across) - for buildings
     * whose model is smaller than the full disc, so there is no blocked ground round them nobody can see.
     */
    static boolean inFreeFormFootprint(int dx, int dy, int n, boolean compact) {
        int r2 = n * n - (n == 3 ? 2 : 0) - (compact && n == 5 ? 6 : 0); // n = 3: a plus sign (a tower's posts), wider: a disc
        return 4 * (dx * dx + dy * dy) <= r2;
    }

    private static boolean freeFormPlacingLegal(@NonNull UnitGrid unit_grid, int grid_x, int grid_y, int size) {
        return freeFormPlacingLegal(unit_grid, grid_x, grid_y, size, false, false);
    }

    private static boolean freeFormPlacingLegal(@NonNull UnitGrid unit_grid, int grid_x, int grid_y, int size,
            boolean compact, boolean on_slope) {
        int n = freeFormDiameter(size);
        int h = n / 2;
        int gsize = unit_grid.getGridSize();
        for (int dy = -h; dy <= h; dy++) {
            for (int dx = -h; dx <= h; dx++) {
                if (!inFreeFormFootprint(dx, dy, n, compact))
                    continue;
                int cx = grid_x + dx;
                int cy = grid_y + dy;
                if (cx >= gsize || cy >= gsize || cx < 0 || cy < 0)
                    return false;
                var occ = unit_grid.getOccupant(cx, cy);
                if (occ != null && !(occ instanceof Unit))
                    return false;
                boolean room = on_slope ? unit_grid.getHeightMap().canBuildOnSlope(cx,
                        cy) : unit_grid.getHeightMap().canBuild(cx, cy, 1);
                if (!room && !unit_grid.isBridgeDeck(cx, cy)) // towers on a deck
                    return false;
            }
        }
        return true;
    }

    /**
     * A building that was standing here may stand here again whatever the ground looks like now (its
     * neighbours levelled it in another order the first time): only the sea and other buildings are in the way.
     */
    public static boolean stoodThere(UnitGrid unit_grid, BuildingTemplate template, int grid_x, int grid_y) {
        int n = freeFormDiameter(template.getPlacingSize());
        int h = n / 2;
        for (int dy = -h; dy <= h; dy++) {
            for (int dx = -h; dx <= h; dx++) {
                if (!inFreeFormFootprint(dx, dy, n, template.hasCompactFootprint())) {
                    continue;
                }
                Occupant occ = unit_grid.getOccupant(grid_x + dx, grid_y + dy);
                if (occ != null && !(occ instanceof Unit) || unit_grid.getRegion(grid_x + dx, grid_y + dy) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    public static boolean doIsPlacingLegal(@Nullable Player owner, @NonNull UnitGrid unit_grid, int grid_x, int grid_y,
            int size) {
        boolean free_form = unit_grid.getHeightMap().getWorld().isFreeForm();
        if (free_form || unit_grid.getHeightMap().getWorld().isExtended()) // the smaller round footprints in Extended games too
            return freeFormPlacingLegal(unit_grid, grid_x, grid_y, size);
        if (!free_form && !unit_grid.getHeightMap().canBuild(grid_x, grid_y, size)) // round check below
            return false;

        int gsize = unit_grid.getGridSize();

        for (int y = 0; y < size * 2 - 1; y++) {
            for (int x = 0; x < size * 2 - 1; x++) {
                if (!inRoundFootprint(free_form, x, y, size * 2 - 1))
                    continue;
                int cx = grid_x + x - (size - 1);
                int cy = grid_y + y - (size - 1);
                if (cx >= gsize || cy >= gsize || cx < 0 || cy < 0) {
                    return false;
                }
                var occ = unit_grid.getOccupant(cx, cy);
                // (New Tides asks whoever stands there to step aside, whoever's they are)
                if (occ != null && !(occ instanceof Unit unit && (owner == null || unit.getOwner() == owner))) {
                    return false;
                }
                if (free_form && !unit_grid.getHeightMap().canBuild(cx, cy, 1))
                    return false;
            }
        }
        return true;
    }

    private int getFootprintSize() {
        return getTemplate().getPlacingSize() * 2 - 1;
    }

    // The footprint is the placing area inset by `PLACING_BORDER`.
    private int getFootprintMinX() {
        return getGridX() - getFootprintSize() / 2 + PLACING_BORDER;
    }

    private int getFootprintMaxX() {
        return getGridX() + getFootprintSize() / 2 - PLACING_BORDER;
    }

    private int getFootprintMinY() {
        return getGridY() - getFootprintSize() / 2 + PLACING_BORDER;
    }

    private int getFootprintMaxY() {
        return getGridY() + getFootprintSize() / 2 - PLACING_BORDER;
    }

    private boolean isInFootprint(Point p) {
        return (getFootprintMinX() <= p.x() && p.x() <= getFootprintMaxX()
                && getFootprintMinY() <= p.y() && p.y() <= getFootprintMaxY());
    }

    @NullMarked
    private record FootprintContents(List<Unit> ownUnits, int vacantCellCount) {
    }

    /// Other players' units may not be displaced; returns null if the footprint contains one.
    private @Nullable FootprintContents scanFootprint() {
        UnitGrid unitGrid = getUnitGrid();
        List<Unit> ownUnits = new ArrayList<>();
        int vacantCellCount = 0;
        int minX = getFootprintMinX();
        int maxX = getFootprintMaxX();
        int minY = getFootprintMinY();
        int maxY = getFootprintMaxY();
        for (int gridY = minY; gridY <= maxY; gridY++) {
            for (int gridX = minX; gridX <= maxX; gridX++) {
                var occ = unitGrid.getOccupant(gridX, gridY);
                if (occ instanceof Unit unit) {
                    if (unit.getOwner() != getOwner()) {
                        return null;
                    }
                    ownUnits.add(unit);
                } else if (occ == null) {
                    vacantCellCount++;
                }
            }
        }
        return new FootprintContents(ownUnits, vacantCellCount);
    }

    /// Keys every unit standing in the footprint to a vacant cell outside it, without altering
    /// the grid. Returns null if any unit has nowhere to go.
    @NullMarked
    private @Nullable Map<Unit, Point> makeDisplacementPlan(FootprintContents footprint) {
        UnitGrid unitGrid = getUnitGrid();
        int island = unitGrid.getIslandId(getGridX(), getGridY());
        Map<Unit, Point> displacementPlan = new LinkedHashMap<>();
        Set<Point> claimedCells = new LinkedHashSet<>();
        List<Unit> ownUnits = footprint.ownUnits();
        for (int i = 0; i < ownUnits.size(); i++) {
            Unit unit = ownUnits.get(i);
            int budget = footprint.vacantCellCount() + i + 1;
            @Nullable Target[] targets = unitGrid.findGridTargets(
                    UnitGrid.toGridCoordinate(unit.getPositionX()),
                    UnitGrid.toGridCoordinate(unit.getPositionY()),
                    budget,
                    false,
                    island
            );
            Point cell = findVacantCellOutsideFootprint(targets, claimedCells);
            if (cell == null) {
                return null;
            }
            displacementPlan.put(unit, cell);
            claimedCells.add(cell);
        }
        return displacementPlan;
    }

    @NullMarked
    private @Nullable Point findVacantCellOutsideFootprint(
            @Nullable Target[] targets,
            Set<Point> claimedCells
    ) {
        for (Target target : targets) {
            if (target == null) {
                return null;
            }
            Point cell = new Point(target.getGridX(), target.getGridY());
            if (isInFootprint(cell) || claimedCells.contains(cell)) {
                continue;
            }
            return cell;
        }
        return null;
    }

    private boolean displaceUnitsInFootprint() {
        FootprintContents footprint = scanFootprint();
        if (footprint == null) {
            return false;
        }
        Map<Unit, Point> displacementPlan = makeDisplacementPlan(footprint);
        if (displacementPlan == null) {
            return false;
        }
        for (Unit unit : footprint.ownUnits()) {
            Point cell = Objects.requireNonNull(displacementPlan.get(unit));
            unit.teleportToCell(cell.x(), cell.y());
        }
        return true;
    }

    public boolean place() {
        assert !isDead();
        assert isPlacingLegal();

        if (roundFootprint() || isBridge()) {
            placeRound();
            createEmitters();
            return true;
        }
        if (!displaceUnitsInFootprint()) {
            return false;
        }

        register();
        occupy();
        flattenLandscape();
        int result = getOwner().getBuildingCountContainer().increaseSupply(1);
        assert (result == 1) : "Too many buildings";
        build_points = 1;
        reinsert();

        createEmitters();

        return true;
    }

    @Override
    public AttackScanFilter.@NonNull Priority getAttackPriority() {
        return getAbilities().hasAbilities(
                Abilities.ATTACK) ? AttackScanFilter.Priority.TOWER : getAbilities().hasAbilities(
                        Abilities.BUILD_ARMIES) ? AttackScanFilter.Priority.ARMORY : AttackScanFilter.Priority.QUARTERS;
    }

    @Override
    protected void setTarget(@NonNull Target target, @NonNull Action action, boolean aggressive) {
        if (getAbilities().hasAbilities(Abilities.ATTACK)) {
            if (target != this) {
                Unit unit = ((MountUnitContainer) getUnitContainer()).getUnit();
                boolean kill_friendly = action == Action.ATTACK;
                if (unit != null && unit.canAttack(target, kill_friendly))
                    unit.pushGivenOrder(new AttackController(unit, (Selectable<?>) target).ordered());
            }
        } else {
            setRallyPoint(target);
        }
    }

    /** (TT2) A wall in an Extended game: it doesn't count towards the player's buildings. */
    private boolean wallUncounted() {
        return getWorld().isExtended() && (getTemplate().getTemplateID() == Race.BUILDING_PALISADE || isBridge());
    }

    /** New Tides' way: whoever stands in the round footprint steps aside as it is occupied. */
    private void placeRound() {
        assert !isDead();
        assert isPlacingLegal();
        register();
        occupy();
        if (!isBridge() && !onBridgeDeck()) // the sea bed stays as it is (a span, a tower on one)
            flattenLandscape();
        if (!wallUncounted()) { // walls don't count towards the buildings
            int result = getOwner().getBuildingCountContainer().increaseSupply(1);
            assert (result == 1) : "Too many buildings";
        }
        build_points = 1;
        reinsert();
    }

    @Override
    public float getSize() {
        if (isBridge())
            return BridgeSpan.SIZE;
        float radius = roundFootprint() // the smaller round footprint
                ? (freeFormDiameter(getTemplate().getPlacingSize()) + 1) / 2 : (getTemplate().getPlacingSize() - 1);
        return (float) Math.sqrt(2) * radius + .1f;
    }

    @Override
    public int getPenalty() {
        assert !isDead();
        return Occupant.STATIC;
    }

    @Override
    protected void removeDying() {
        if (yard != null)
            yard.scrap();
        if (isBridge()) // whoever stands on it falls in
            BridgeSpan.close(this);

        new RandomVelocityEmitter(getOwner().getWorld(), new Vector3f(getPositionX(), getPositionY(), getPositionZ()),
                0f, 0f,
                getTemplate().getSmokeRadius(), getTemplate().getSmokeHeight(), 1f, 1f,
                30, 400f,
                new Vector3f(0f, 0f, .1f), new Vector3f(0f, 0f, -2.5f),
                new Vector4f(1f, .8f, .6f, 1f), new Vector4f(0f, 0f, 0f, -1f),
                new Vector3f(1f, 1f, 1f), new Vector3f(7.5f, 7.5f, 7.5f), 1, 0.75f,
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                getOwner().getWorld().getRacesResources().getSmokeTextures(),
                getOwner().getWorld().getAnimationManagerRealTime());

        remove_delay = REMOVE_DELAY;
        getOwner().getWorld().getAudio().newAudio(new AudioParameters<>(
                getOwner().getWorld().getRacesResources().getBuildingCollapseSound(), getPositionX(), getPositionY(),
                getPositionZ(), AudioPlayer.AUDIO_RANK_BUILDING_COLLAPSE, AudioPlayer.AUDIO_DISTANCE_BUILDING_COLLAPSE,
                AudioPlayer.AUDIO_GAIN_BUILDING_COLLAPSE, AudioPlayer.AUDIO_RADIUS_BUILDING_COLLAPSE));
        if (getUnitContainer() != null) {
            while (getUnitContainer().getNumSupplies() > 0) {
                Unit unit = getUnitContainer().exit();
                if (unit != null)
                    unit.removeNow();
            }
        }
        SupplyContainer worker_container = getBuildSupplyContainer(Unit.class);
        if (worker_container != null) {
            int result = getOwner().getUnitCountContainer().increaseSupply(-worker_container.getNumSupplies());
            assert result == -worker_container.getNumSupplies();
        }
        for (DeployContainer deploy_container : deploy_containers.values()) {
            if (!deploy_container.countsPeople())
                continue;
            int result = getOwner().getUnitCountContainer().increaseSupply(-deploy_container.getNumSupplies());
            assert result == -deploy_container.getNumSupplies();
        }
        free();
        if (old_landscape_heights != null) // nothing to undo where nothing was flattened
            undoLandscape();
        int result = wallUncounted() ? -1 : getOwner().getBuildingCountContainer().increaseSupply(-1); // walls aren't counted
        assert result == -1;
        super.removeDying();
        if (getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)) getOwner().storeLost(this);
    }

    public boolean isValidRallyPoint(Target t) {
        if (!(t instanceof Building b))
            return false;
        return getOwner() == b.getOwner() && b.getAbilities().hasAbilities(Abilities.RALLY_TO);
    }

    public void setRallyPoint(@NonNull Target target) {
        if (!getOwner().canSetRallyPoints())
            return;
        if (isValidRallyPoint(target)) {
            rally_point = target;
        } else if (yard != null) {
            rally_point = new LandscapeTarget(target.getGridX(), target.getGridY()); // for ships
        } else {
            // findGridTargets(...)[0] can legitimately return null when no valid, unoccupied cell is
            // found near the requested point. Previously this was assigned straight into rally_point
            // unconditionally, which could set it to null (the field is not @Nullable and defaults to
            // `this`) - every caller of getRallyPoint()/hasRallyPoint() downstream assumes a real
            // Target. Now simply leaves the existing rally point unchanged when no valid replacement is
            // found, instead of corrupting it.
            Target found = getUnitGrid().findGridTargets(target.getGridX(), target.getGridY(), 1, false)[0];
            if (found != null)
                rally_point = found;
        }
    }

    @Override
    public @NonNull BuildState getRenderLevel() {
        return build_points == getEffectiveMaxHitPoints() ? BuildState.BUILT : (float) build_points / getEffectiveMaxHitPoints() < .5 ? BuildState.START : BuildState.HALFBUILT;
    }

    @Override
    public @NonNull SpriteKey getSpriteRenderer() {
        return getOwner().getSkins().rendererFor(getTemplate(), getRenderLevel());
    }

    @Override
    public void visit(@NonNull ToolTipVisitor visitor) {
        visitor.visitBuilding(this);
    }

    /** The smaller round footprints: free-form and Extended games. */
    private boolean roundFootprint() {
        return getOwner().getWorld().isFreeForm() || getOwner().getWorld().isExtended();
    }

    private void flattenLandscape() {
        if (roundFootprint()) {
            flattenRoundPad();
            return;
        }
        int size = getTemplate().getPlacingSize();
        int height_points = (size - PLACING_BORDER) * 2;
        int offset_x = getGridX() - (size - 1);
        int offset_y = getGridY() - (size - 1);
        float total_height = 0;
        old_landscape_heights = new float[height_points][height_points];
        for (int y = 0; y < height_points; y++) {
            for (int x = 0; x < height_points; x++) {
                float old_height = getOwner().getWorld().getHeightMap().getWrappedHeight(offset_x + x + PLACING_BORDER,
                        offset_y + y + PLACING_BORDER);
                old_landscape_heights[y][x] = old_height;
                total_height += old_height;
            }
        }

        float new_height = total_height / (height_points * height_points);
        boolean free_form = getOwner().getWorld().isFreeForm();
        for (int y = 0; y < height_points; y++) {
            for (int x = 0; x < height_points; x++) {
                float h = new_height;
                if (free_form) { // a round, feathered pad instead of a square one
                    int dx2 = 2 * x - (height_points - 1), dy2 = 2 * y - (height_points - 1);
                    int d2 = dx2 * dx2 + dy2 * dy2, r2 = height_points * height_points;
                    if (d2 > r2)
                        continue;
                    if (d2 * 2 > r2)
                        h = old_landscape_heights[y][x] + (new_height - old_landscape_heights[y][x]) * ((float) (r2 - d2) / (float) (r2 - r2 / 2));
                }
                getOwner().getWorld().getHeightMap().editHeight(offset_x + x + PLACING_BORDER,
                        offset_y + y + PLACING_BORDER, h);
            }
        }
    }

    private void undoLandscape() {
        if (roundFootprint()) {
            for (int y = 0; y < old_landscape_heights.length; y++)
                for (int x = 0; x < old_landscape_heights[y].length; x++)
                    getOwner().getWorld().getHeightMap().editHeight(pad_x + x, pad_y + y, old_landscape_heights[y][x]);
            return;
        }
        int size = getTemplate().getPlacingSize();
        int offset_x = getGridX() - (size - 1);
        int offset_y = getGridY() - (size - 1);
        for (int y = 0; y < old_landscape_heights.length; y++) {
            for (int x = 0; x < old_landscape_heights[y].length; x++) {
                getOwner().getWorld().getHeightMap().editHeight(offset_x + x + PLACING_BORDER,
                        offset_y + y + PLACING_BORDER, old_landscape_heights[y][x]);
            }
        }
    }

    /**
     * Free-form rule: a round pad under the round footprint, levelled to the average height inside and feathered
     * out to the old ground over its outer ring.
     */
    private void flattenRoundPad() {
        int n = freeFormDiameter(getTemplate().getPlacingSize());
        int points = n + 3; // height points (cell corners) under the footprint plus one ring of feathering
        pad_x = getGridX() - (points - 1) / 2;
        pad_y = getGridY() - (points - 1) / 2;
        var heightmap = getOwner().getWorld().getHeightMap();
        old_landscape_heights = new float[points][points];
        float total = 0f;
        int count = 0;
        float c = (points - 1) * .5f;
        float inner = n * .5f;
        float outer = inner + 1.5f;
        for (int y = 0; y < points; y++) {
            for (int x = 0; x < points; x++) {
                float h = heightmap.getWrappedHeight(pad_x + x, pad_y + y);
                old_landscape_heights[y][x] = h;
                float d2 = (x - c) * (x - c) + (y - c) * (y - c);
                if (d2 <= inner * inner) {
                    total += h;
                    count++;
                }
            }
        }
        float level = count > 0 ? total / count : heightmap.getWrappedHeight(getGridX(), getGridY());
        if (Shipyard.isDock(this) && getUnitGrid().isShore(getGridX(), getGridY()))
            level = Math.min(level, heightmap.getSeaLevelMeters() + Shipyard.PIER);
        for (int y = 0; y < points; y++) {
            for (int x = 0; x < points; x++) {
                float d = (float) Math.sqrt((x - c) * (x - c) + (y - c) * (y - c));
                if (d >= outer)
                    continue;
                float old = old_landscape_heights[y][x];
                float h = d <= inner ? level : old + (level - old) * ((outer - d) / (outer - inner));
                heightmap.editHeight(pad_x + x, pad_y + y, h);
            }
        }
    }

    /**
     * Free-form rule: the building stands exactly where it was put down, up to a cell's width off its cell's centre
     * (the footprint still covers whole cells). Called before it is placed.
     */
    public void freeFormOffset(float dx, float dy) {
        if (!getOwner().getWorld().isFreeForm() || isPlaced())
            return;
        float limit = HeightMap.METERS_PER_UNIT_GRID * .49f; // stays within its own cell
        setPosition(UnitGrid.coordinateFromGrid(getGridX()) + Math.max(-limit, Math.min(limit, dx)),
                UnitGrid.coordinateFromGrid(getGridY()) + Math.max(-limit, Math.min(limit, dy)));
    }

    @SuppressWarnings("unchecked")
    private void occupy() {
        if (isBridge()) { // a span closes the water to ships
            BridgeSpan.occupy(this);
            return;
        }
        UnitGrid grid = getUnitGrid();
        grid.getRegion(getGridX(), getGridY()).registerObject(Building.class, this);
        if (roundFootprint()) {
            int n = freeFormDiameter(getTemplate().getPlacingSize());
            Set<Unit> trapped = new LinkedHashSet<Unit>();
            for (int dy = -(n / 2); dy <= n / 2; dy++)
                for (int dx = -(n / 2); dx <= n / 2; dx++) {
                    if (!inFreeFormFootprint(dx, dy, n, getTemplate().hasCompactFootprint()))
                        continue;
                    var occ = grid.getOccupant(getGridX() + dx, getGridY() + dy);
                    if (occ instanceof Unit unit) {
                        trapped.add(unit);
                        unit.free();
                    }
                    grid.occupyGrid(getGridX() + dx, getGridY() + dy, this);
                }
            for (Unit unit : trapped)
                unit.reposition();
            return;
        }
        int minX = getFootprintMinX();
        int maxX = getFootprintMaxX();
        int minY = getFootprintMinY();
        int maxY = getFootprintMaxY();
        for (int gridY = minY; gridY <= maxY; gridY++) {
            for (int gridX = minX; gridX <= maxX; gridX++) {
                grid.occupyGrid(gridX, gridY, this);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void free() {
        if (isBridge()) {
            BridgeSpan.close(this);
            BridgeSpan.free(this);
            return;
        }
        UnitGrid grid = getUnitGrid();
        grid.getRegion(getGridX(), getGridY()).unregisterObject(Building.class, this);
        if (roundFootprint()) {
            int n = freeFormDiameter(getTemplate().getPlacingSize());
            for (int dy = -(n / 2); dy <= n / 2; dy++)
                for (int dx = -(n / 2); dx <= n / 2; dx++)
                    if (inFreeFormFootprint(dx, dy, n, getTemplate().hasCompactFootprint()))
                        grid.freeGrid(getGridX() + dx, getGridY() + dy, this);
            return;
        }
        int minX = getFootprintMinX();
        int maxX = getFootprintMaxX();
        int minY = getFootprintMinY();
        int maxY = getFootprintMaxY();
        for (int gridY = minY; gridY <= maxY; gridY++) {
            for (int gridX = minX; gridX <= maxX; gridX++) {
                grid.freeGrid(gridX, gridY, this);
            }
        }
    }

    @Override
    public void hit(int damage, float dir_x, float dir_y, @NonNull Player owner) {
        super.hit(damage, dir_x, dir_y, owner);
        last_hit_by = owner;
        if (!isDead()) {
            int armor = armorLevel(); // tower / wall armour ignores every 4th (3rd) hit
            if (armor > 0 && damage > 0 && (++armor_hits % (5 - armor)) == 0)
                damage = 0;
            setHitPoints(hit_points - damage);
            World world = getOwner().getWorld();
            world.getAudio().newAudio(new AudioParameters<>(world.getRacesResources().getBuildingHitSound(
                    world.getRandom()), getPositionX(), getPositionY(), getPositionZ(),
                    AudioPlayer.AUDIO_RANK_WEAPON_HIT, AudioPlayer.AUDIO_DISTANCE_WEAPON_HIT,
                    AudioPlayer.AUDIO_GAIN_WEAPON_HIT, AudioPlayer.AUDIO_RADIUS_WEAPON_HIT));
            if (hit_points == 0) {
                // stats
                getOwner().buildingLost();
                owner.buildingDestroyed();
                if (is_training_chieftain)
                    getOwner().setTrainingChieftain(false);
                if (world.isExtended() && owner != getOwner() && owner.isEnemy(getOwner())) // plunder
                    plunder(owner);
                removeDying();
            }
        }
    }

    /** A share of what a building held - its stores, its weapons, the peons inside - goes to whoever razed it. */
    public static final float PLUNDER_SHARE = .3f;

    /** TT2: 30 % of this (dying) building's stores, weapons and peons go to the attacker's nearest armory, if any. */
    private void plunder(@NonNull Player attacker) {
        LandBuilding to = null;
        float best = Float.MAX_VALUE;
        for (Selectable<?> s : attacker.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced() && b.isComplete()
                    && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES) && b.getSupplyContainer(
                            TreeSupply.class) != null) {
                                float dx = b.getPositionX() - getPositionX(), dy = b.getPositionY() - getPositionY();
                                float d = dx * dx + dy * dy;
                                if (d < best) {
                                    best = d;
                                    to = b;
                                }
                            }
        if (to == null)
            return;
        for (Class<?> key : PLUNDER_KEYS) {
            SupplyContainer from = getSupplyContainer(key);
            SupplyContainer into = to.getSupplyContainer(key);
            if (from == null || into == null)
                continue;
            int n = (int) (from.getNumSupplies() * PLUNDER_SHARE);
            if (n > 0)
                into.increaseSupply(Math.min(n, into.getMaxSupplyCount() - into.getNumSupplies()));
        }
        UnitContainer peons = getUnitContainer();
        UnitContainer into = to.getUnitContainer();
        if (peons != null && into != null) {
            int room = attacker.getUnitCap() - attacker.getUnitCountContainer().getNumSupplies();
            int n = Math.min((int) (peons.getNumSupplies() * PLUNDER_SHARE), Math.max(0, room));
            n = into.capAmount(n);
            if (n > 0)
                into.increaseSupply(n); // (a worker container counts them against the attacker's unit limit itself)
        }
    }

    private static final Class<?>[] PLUNDER_KEYS = {TreeSupply.class, RockSupply.class, IronSupply.class, RubberSupply.class, GoldSupply.class, CrystalSupply.class, HerbSupply.class, CoalSupply.class, DiamondSupply.class, RockAxeWeapon.class, IronAxeWeapon.class, RubberAxeWeapon.class, com.oddlabs.tt.model.weapon.CrystalWeapon.class, com.oddlabs.tt.model.weapon.DiamondWeapon.class, com.oddlabs.tt.model.weapon.DartWeapon.class};

    @Override
    public @NonNull String toString() {
        return "Building at " + getGridX() + "," + getGridY();
    }

    public void fillSupplies(@NonNull Class<?> key, int max) {
        SupplyContainer container = getSupplyContainer(key);
        if (container != null) {
            container.increaseSupply(Math.min(container.getMaxSupplyCount() - container.getNumSupplies(), max));
        }
    }

    public void removeSupplies(@NonNull Class<?> key) {
        SupplyContainer container = getSupplyContainer(key);
        if (container != null) {
            container.increaseSupply(-container.getNumSupplies());
        }
    }

    @Override
    public int getStatusValue() {
        return getAbilities().hasAbilities(
                Abilities.REPRODUCE) ? getUnitContainer().getNumSupplies() : getAbilities().hasAbilities(
                        Abilities.BUILD_ARMIES) ? getUnitContainer().getNumSupplies() + getSupplyContainer(
                                RockAxeWeapon.class).getNumSupplies() + getSupplyContainer(
                                        IronAxeWeapon.class).getNumSupplies() * 3 + getSupplyContainer(
                                                RubberAxeWeapon.class).getNumSupplies() * 8 : 0;
    }

    public void printDebugInfo() {
        IO.println("-----------------------------------");
        if (getAbilities().hasAbilities(Abilities.REPRODUCE)) {
            IO.println("Units = " + getUnitContainer().getNumSupplies());
        } else if (getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
            IO.println("Units = " + getUnitContainer().getNumSupplies());
            IO.println("Tree = " + getSupplyContainer(TreeSupply.class).getNumSupplies());
            IO.println("Rock = " + getSupplyContainer(RockSupply.class).getNumSupplies());
            IO.println("Iron = " + getSupplyContainer(IronSupply.class).getNumSupplies());
            IO.println("Rubber = " + getSupplyContainer(RubberSupply.class).getNumSupplies());
            IO.println("Rock Weapons = " + getSupplyContainer(RockAxeWeapon.class).getNumSupplies());
            IO.println("Iron Weapons = " + getSupplyContainer(IronAxeWeapon.class).getNumSupplies());
            IO.println("Rubber Weapons = " + getSupplyContainer(RubberAxeWeapon.class).getNumSupplies());
        }
    }
}
