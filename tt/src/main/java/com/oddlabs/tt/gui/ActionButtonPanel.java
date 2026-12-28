package com.oddlabs.tt.gui;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.camera.GameCamera;
import com.oddlabs.tt.delegate.CameraDelegate;
import com.oddlabs.tt.delegate.PlacingDelegate;
import com.oddlabs.tt.delegate.RallyPointDelegate;
import com.oddlabs.tt.delegate.TargetDelegate;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.input.InputEvent;
import com.oddlabs.tt.input.InputPhase;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.CrewDeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.model.RubberSupply;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.model.SupplyCounter;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.util.Utils;
import com.oddlabs.tt.viewer.Selection;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Supplier;

public final class ActionButtonPanel extends GUIObject implements Animated {
    private static final int GROUP_LEFT_OFFSET = 10;
    private static final int GROUP_BOTTOM_OFFSET = 10;
    private static final int GROUP_RIGHT_OFFSET = 10;
    private static final int GROUP_TOP_OFFSET = 20;

    // Every action handled inside the armory submenus: the spinner rows and the back button.
    // A key bound to any of these keeps that meaning while a submenu is open, even in a
    // submenu without that row, so it never doubles as a submenu switch (see canSwitchSubmenu).
    private static final Set<GameAction> ARMORY_SUBMENU_ACTIONS = EnumSet.of(GameAction.RES_TREE,
            GameAction.RES_TREE_DEC, GameAction.RES_TREE_BATCH, GameAction.RES_TREE_BATCH_DEC, GameAction.RES_ROCK,
            GameAction.RES_ROCK_DEC, GameAction.RES_ROCK_BATCH, GameAction.RES_ROCK_BATCH_DEC, GameAction.RES_IRON,
            GameAction.RES_IRON_DEC, GameAction.RES_IRON_BATCH, GameAction.RES_IRON_BATCH_DEC, GameAction.RES_CHICKEN,
            GameAction.RES_CHICKEN_DEC, GameAction.RES_CHICKEN_BATCH, GameAction.RES_CHICKEN_BATCH_DEC,
            GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC, GameAction.TRAIN_PEON_BATCH,
            GameAction.TRAIN_PEON_BATCH_DEC, GameAction.GAMEPLAY_BACK, GameAction.TRAIN_CHAMPION,
            GameAction.TRAIN_CHAMPION_DEC, GameAction.TRAIN_SCOUT, GameAction.TRAIN_SCOUT_DEC, GameAction.TRAIN_SHAMAN,
            GameAction.TRAIN_SHAMAN_DEC, GameAction.TRAIN_SLINGER, GameAction.TRAIN_SLINGER_DEC,
            GameAction.TRAIN_MELEE_LIGHT, GameAction.TRAIN_MELEE_LIGHT_DEC, GameAction.TRAIN_MELEE_HEAVY,
            GameAction.TRAIN_MELEE_HEAVY_DEC, GameAction.TRAIN_UNIQUE_1, GameAction.TRAIN_UNIQUE_1_DEC,
            GameAction.TRAIN_UNIQUE_2, GameAction.TRAIN_UNIQUE_2_DEC, GameAction.RES_GOLD, GameAction.RES_GOLD_DEC,
            GameAction.RES_CRYSTAL, GameAction.RES_CRYSTAL_DEC, GameAction.RES_HERBS, GameAction.RES_HERBS_DEC,
            GameAction.RES_COAL, GameAction.RES_COAL_DEC,
            GameAction.TRAIN_CRYSTAL, GameAction.TRAIN_CRYSTAL_DEC, GameAction.TRAIN_DIAMOND,
            GameAction.TRAIN_DIAMOND_DEC,
            GameAction.TRAIN_UNIQUE_3, GameAction.TRAIN_UNIQUE_3_DEC, GameAction.CRAFT_CRYSTAL,
            GameAction.CRAFT_CRYSTAL_DEC,
            GameAction.CRAFT_DIAMOND, GameAction.CRAFT_DIAMOND_DEC, GameAction.CRAFT_DARTS, GameAction.CRAFT_DARTS_DEC,
            GameAction.TRAIN_MINOR_GOD, GameAction.TRAIN_MINOR_GOD_DEC, GameAction.TRAIN_MAJOR_GOD,
            GameAction.TRAIN_MAJOR_GOD_DEC,
            GameAction.TRAIN_ELITE_1, GameAction.TRAIN_ELITE_1_DEC, GameAction.TRAIN_ELITE_2,
            GameAction.TRAIN_ELITE_2_DEC,
            GameAction.TRAIN_ELITE_3, GameAction.TRAIN_ELITE_3_DEC);

    private final Group unit_group = new NonFocusGroup();
    private final Group peon_group = new NonFocusGroup();
    private final Group chieftain_group = new NonFocusGroup();
    private final Group tower_group = new NonFocusGroup();
    private final Group quarters_status_group = new NonFocusGroup();
    private final Group quarters_group = new NonFocusGroup();
    private final Group status_group = new NonFocusGroup();
    private final Group armory_group = new NonFocusGroup();
    private final Group ship_group = new NonFocusGroup();
    private final Group harvest_group = new NonFocusGroup();
    private final Group build_group = new NonFocusGroup();
    private final Group army_group = new NonFocusGroup();
    private final Group ship_army_group = new NonFocusGroup();
    private final Group transport_group = new NonFocusGroup();
    // Extended rules
    private final Group research_group = new NonFocusGroup(); // the armory's upgrades
    private final Group shrine_group = new NonFocusGroup();
    private final Group palisade_group = new NonFocusGroup();
    private final boolean extended;
    private boolean current_shrine = false;
    private boolean current_palisade = false;
    private final @NonNull NonFocusIconButton stand_button;
    private final @NonNull NonFocusIconButton palisade_button;
    private final @NonNull NonFocusIconButton shrine_button;
    private final @NonNull RechargeButton magic4_button;
    private final @NonNull RechargeButton magic5_button;
    private final @NonNull NonFocusIconButton research_button;
    private final @NonNull NonFocusIconButton research_back_button;
    private final @NonNull ResearchButton @NonNull [] research_buttons = new ResearchButton[ResearchContainer.NUM_UPGRADES];
    private static final int[] ARMORY_RESEARCH = {ResearchContainer.ARMOR, ResearchContainer.SPEED, ResearchContainer.TOOLS, ResearchContainer.RANGE, ResearchContainer.SMITHING, ResearchContainer.DRILL};
    private final @NonNull DeploySpinner army_champion_button;
    private final @NonNull DeploySpinner army_scout_button;
    private final @NonNull DeploySpinner army_shaman_button;
    private final @NonNull DeploySpinner army_slinger_button;
    private final @NonNull DeploySpinner army_melee_light_button;
    private final @NonNull DeploySpinner army_melee_heavy_button;
    private final @NonNull DeploySpinner army_spinner_button;
    // Extended rules, second batch: race units, race hall, building tiers, the new resources, the 6th spell
    private final Group tier_group = new NonFocusGroup();
    private final Group hall_group = new NonFocusGroup();
    private boolean current_hall = false;
    private final Group forge_group = new NonFocusGroup();
    private final Group dock_group = new NonFocusGroup();
    private final Group market_group = new NonFocusGroup();
    private final Group totem_group = new NonFocusGroup(); // the War Totem's / Rune Stone's upgrades
    private boolean current_dock = false;
    private boolean current_market = false;
    private final @NonNull MarketSpinner @NonNull [] market_buttons = new MarketSpinner[11];
    private @org.jspecify.annotations.Nullable NonFocusIconButton dock_button;
    // the ships a dock builds, and where they sail when they are done
    private @org.jspecify.annotations.Nullable CraftSpinner build_ship_button;
    private @org.jspecify.annotations.Nullable NonFocusIconButton dock_rally_point_button;
    private @org.jspecify.annotations.Nullable NonFocusIconButton bridge_button;
    private @org.jspecify.annotations.Nullable NonFocusIconButton market_button;
    private boolean current_forge = false;
    private boolean current_totem = false;
    private boolean current_tiered = false;
    private final @NonNull TierButton @NonNull [] tier_buttons = new TierButton[4];
    private final @NonNull NonFocusIconButton hall_button;
    private final @NonNull RechargeButton magic6_button;
    private final @NonNull DeploySpinner army_unique1_button;
    private final @NonNull DeploySpinner army_unique2_button;
    // the arsenal
    private final @NonNull DeploySpinner army_crystal_button;
    private final @NonNull DeploySpinner army_diamond_button;
    private final @NonNull DeploySpinner army_unique3_button;
    private final @NonNull DeploySpinner army_minor_god_button;
    private final @NonNull DeploySpinner army_major_god_button;
    private final @NonNull GodButton @NonNull [] god_buttons = new GodButton[2]; // at the race hall
    private final @NonNull DeploySpinner @NonNull [] army_elite_buttons = new DeploySpinner[3];
    private final @NonNull CraftSpinner @NonNull [] craft_buttons = new CraftSpinner[3];
    private static final DeployType[] CRAFTS = {DeployType.CRAFT_CRYSTAL, DeployType.CRAFT_DIAMOND, DeployType.CRAFT_DARTS};
    private final @NonNull StatusIcon @NonNull [] arsenal_status = new StatusIcon[3];
    private static final Class<?>[] ARSENAL = {com.oddlabs.tt.model.weapon.CrystalWeapon.class, com.oddlabs.tt.model.weapon.DiamondWeapon.class, com.oddlabs.tt.model.weapon.DartWeapon.class};
    private final @NonNull NonFocusIconButton forge_button;
    private final @NonNull NonFocusIconButton totem_button;
    private final @NonNull DeploySpinner @NonNull [] harvest_rare_buttons = new DeploySpinner[5];
    private final @NonNull StatusIcon @NonNull [] rare_status = new StatusIcon[5];
    private static final GameAction[] RARE_INC = {GameAction.RES_GOLD, GameAction.RES_CRYSTAL, GameAction.RES_HERBS, GameAction.RES_COAL, GameAction.RES_DIAMOND};
    private static final GameAction[] RARE_DEC = {GameAction.RES_GOLD_DEC, GameAction.RES_CRYSTAL_DEC, GameAction.RES_HERBS_DEC, GameAction.RES_COAL_DEC, GameAction.RES_DIAMOND_DEC};
    private static final DeployType[] RARE_HARVEST = {DeployType.PEON_HARVEST_GOLD, DeployType.PEON_HARVEST_CRYSTAL, DeployType.PEON_HARVEST_HERBS, DeployType.PEON_HARVEST_COAL, DeployType.PEON_HARVEST_DIAMOND};

    private final @NonNull NonFocusIconButton tower_attack_button;
    private final @NonNull NonFocusIconButton tower_exit_button;
    //    private boolean tower_exit_button_disabled;
    private final @NonNull NonFocusIconButton move_button;
    private final @NonNull NonFocusIconButton attack_button;
    private final @NonNull NonFocusIconButton guard_button;
    private final @NonNull NonFocusIconButton patrol_button;
    private final @NonNull NonFocusIconButton gather_repair_button;
    private final @NonNull NonFocusIconButton quarters_button;
    //    private boolean quarters_button_disabled;
    private final @NonNull RechargeButton magic1_button;
    private final @NonNull RechargeButton magic2_button;
    private final @NonNull RechargeButton magic3_button;
    private final @NonNull NonFocusIconButton armory_button;
    //    private boolean armory_button_disabled;
    private final @NonNull NonFocusIconButton tower_button;
    //    private boolean tower_button_disabled;
    private final @NonNull NonFocusIconButton ship_button;
    private final @NonNull NonFocusIconButton harvest_button;
    private final @NonNull NonFocusIconButton build_button;
    private final @NonNull NonFocusIconButton army_button;
    private final @NonNull NonFocusIconButton transport_button;
    private final @NonNull NonFocusIconButton rally_point_button;
    private final @NonNull NonFocusIconButton ship_harvest_button;
    private @Nullable NonFocusIconButton ship_attack_button; // New Tides rules: the crew fights, the chief or all go ashore
    private @Nullable NonFocusIconButton ship_chief_button;
    private @Nullable NonFocusIconButton ship_ashore_button;
    private final @NonNull NonFocusIconButton ship_army_button;
    private final @NonNull NonFocusIconButton ship_rally_point_button;
    private final @NonNull NonFocusIconButton ship_transport_button;
    private final @NonNull NonFocusIconButton ship_sail_button;

    private final @NonNull StatusIcon unit_status;
    private final @NonNull StatusIcon weapon_rock_status;
    private final @NonNull StatusIcon weapon_iron_status;
    private final @NonNull StatusIcon weapon_rubber_status;
    private final @NonNull StatusIcon tree_status;
    private final @NonNull StatusIcon rock_status;
    private final @NonNull StatusIcon iron_status;
    private final @NonNull StatusIcon rubber_status;

    private final @NonNull WatchStatusIcon quarters_unit_status;
    private final @NonNull DeploySpinner quarters_peon_button;
    private final @NonNull ChieftainButton quarters_chieftain_button;
    private final @NonNull NonFocusIconButton quarters_rally_point_button;

    private final @NonNull DeploySpinner harvest_tree_button;
    private final @NonNull DeploySpinner harvest_rock_button;
    private final @NonNull DeploySpinner harvest_iron_button;
    private final @NonNull DeploySpinner harvest_rubber_button;
    private final @NonNull NonFocusIconButton harvest_back_button;

    private final @NonNull BuildSpinner build_weapon_rock_button;
    private final @NonNull BuildSpinner build_weapon_iron_button;
    private final @NonNull BuildSpinner build_weapon_rubber_button;
    private final @NonNull NonFocusIconButton build_back_button;

    private final @NonNull DeploySpinner army_peon_button;
    private final @NonNull DeploySpinner army_warrior_rock_button;
    private final @NonNull DeploySpinner army_warrior_iron_button;
    private final @NonNull DeploySpinner army_warrior_rubber_button;
    private final @NonNull NonFocusIconButton army_back_button;

    private final @NonNull DeploySpinner ship_army_peon_button;
    private final @NonNull DeploySpinner ship_army_warrior_rock_button;
    private final @NonNull DeploySpinner ship_army_warrior_iron_button;
    private final @NonNull DeploySpinner ship_army_warrior_rubber_button;
    private final @NonNull NonFocusIconButton ship_army_chieftain_button;
    private final @NonNull NonFocusIconButton ship_army_back_button;

    private final @NonNull DeploySpinner transport_tree_button;
    private final @NonNull DeploySpinner transport_rock_button;
    private final @NonNull DeploySpinner transport_iron_button;
    private final @NonNull DeploySpinner transport_rubber_button;
    private final @NonNull NonFocusIconButton transport_back_button;
    private static final ResourceBundle bundle = ResourceBundle.getBundle(ActionButtonPanel.class.getName());

    public static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        // an elemental tribe calls its units, buildings and spells by its own names
        String own = tribe_element == ElementalTribe.NONE ? null : ElementalTribe.tip(tribe_element, key);
        if (own != null)
            return args.length > 0 ? own.replace("{0}", String.valueOf(args[0])) : own;
        return Utils.getBundleString(bundle, key, args);
    }

    private static int tribe_element = ElementalTribe.NONE; // of the local player's tribe

    /** An elemental tribe's spells have tips of their own, the others those of their race. */
    private static @NonNull Supplier<String> tribeDesc(@NonNull String key, @NonNull Supplier<String> race_text,
            @NonNull GameAction action) {
        return tribe_element == ElementalTribe.NONE ? race_text : () -> i18n(key) + " (" + getBinding(action) + ")";
    }

    /**
     * One icon for every resource a unit of an elemental tribe costs, after the first {@code keep} icons (its weapons).
     */
    private static @NonNull List<IconQuad> tribeCost(@NonNull Player p, int kind, @NonNull List<IconQuad> icons,
            int keep,
            @NonNull ExtendedIcons ext) {
        if (!ElementalTribe.of(p))
            return icons;
        int[] cost = ElementalTribe.cost(p, kind, null);
        List<IconQuad> all = new ArrayList<>(icons.subList(0, Math.min(keep, icons.size())));
        if (cost != null) {
            if (cost[1] > 0)
                all.add(GUIIcons.getIcons().getRockStatusIcon());
            if (cost[2] > 0)
                all.add(GUIIcons.getIcons().getIronStatusIcon());
            for (int i = 4; i < cost.length; i++)
                if (cost[i] > 0)
                    all.add(ext.getRareStatus(i - 4));
        }
        return all;
    }

    /** Every selected ship lets them out. */
    private void landFromShips(@NonNull DeployType who) {
        for (Selectable<?> s : viewer.getSelection().getCurrentSelection().getSet())
            if (s instanceof Ship ship && !ship.isDead() && ship.getOwner() == viewer.getLocalPlayer())
                viewer.getPeerHub().getPlayerInterface().deployUnits(ship, who, 1);
    }

    private static @NonNull String getBinding(@NonNull GameAction action) {
        return Renderer.getLocalInput().getInputManager().getBindingString(action);
    }

    private final @NonNull GameCamera camera;
    private final @NonNull WorldViewer viewer;
    private final @NonNull Player player;
    private final @NonNull Selection selection;
    private final boolean read_only;

    private @Nullable Group current_submenu = null;
    private boolean update = false;
    private boolean current_quarters = false;
    private boolean current_armory = false;
    private boolean current_ship = false;
    private @Nullable Building current_building;
    private boolean current_unit = false;
    private boolean current_peon = false;
    private @Nullable Unit current_chieftain;
    private boolean current_magic1 = false;
    private boolean current_magic2 = false;
    private boolean current_tower = false;
//    private boolean[] magic_disabled = new boolean[2];

    public ActionButtonPanel(@NonNull WorldViewer viewer, @NonNull GameCamera camera) {
        this(viewer, camera, viewer.getGUIRoot().getWidth(), viewer.getGUIRoot().getHeight());
    }

    public ActionButtonPanel(final @NonNull WorldViewer viewer, @NonNull GameCamera camera, int width, int height) {
        this(viewer, camera, width, height, viewer.getLocalPlayer(), viewer.getSelection(), false);
    }

    /** The panel for one player's selection; read only means it shows the selection but takes no input. */
    public ActionButtonPanel(final @NonNull WorldViewer viewer, @NonNull GameCamera camera, int width, int height,
            final @NonNull Player player, @NonNull Selection selection, boolean read_only) {
        this.viewer = viewer;
        this.camera = camera;
        this.player = player;
        this.selection = selection;
        this.read_only = read_only;
        RaceIcons race_icons = player.getRace().getIcons();
        this.extended = viewer.getWorld().isExtended();
        ExtendedIcons extended_icons = ExtendedIcons.getIcons();
        Race race = viewer.getLocalPlayer().getRace();
        boolean vikings = race.getIcons() == GUIIcons.getIcons().getVikingIcons();
        PlayerInterface player_interface = viewer.getPeerHub().getPlayerInterface(); // needed earlier
        tribe_element = ElementalTribe.element(viewer.getLocalPlayer());
        Skin skin = Skin.getSkin();
        GUIIcons icons = GUIIcons.getIcons();
        String widest_char = new String(Character.toChars(skin.getEditFont().getWidestCodepoint("0123456789")));
        // Was 3 digits (max 999) - stock/count values here (armory resource counts especially) can
        // comfortably run into the thousands in a long game, and a 3-digit field either truncates
        // or overlaps neighboring UI once a count crosses 999. Widened to 5 digits (max 99999),
        // generous headroom without being so wide it risks crowding the rest of this panel.
        int label_width = skin.getEditFont().getWidth(widest_char.repeat(5));

        move_button = new NonFocusIconButton(race_icons.moveIcon(), GameAction.UNIT_MOVE,
                () -> i18n("move_tip", getBinding(GameAction.UNIT_MOVE)));
        move_button.setIconDisabler(() -> !player.canMove());
        unit_group.addChild(move_button);
        move_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.MOVE)));
        attack_button = new NonFocusIconButton(race_icons.attackIcon(), GameAction.UNIT_ATTACK,
                () -> i18n("attack_tip", getBinding(GameAction.UNIT_ATTACK)));
        attack_button.setIconDisabler(() -> !player.canAttack());
        unit_group.addChild(attack_button);
        attack_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.ATTACK)));
        // Reuse the attack icon for now (per explicit instruction) rather than inventing/guessing
        // at new icon art - swap race_icons.attackIcon() for
        // dedicated guard/patrol icons whenever those exist. Both gated the same way move/attack
        // are (canAttack() - a unit with nothing to guard/patrol with shouldn't show these as
        // available either).
        guard_button = new NonFocusIconButton(extended_icons.get(race, "guard_icon"), GameAction.UNIT_GUARD, // its own icon
                () -> i18n("guard_tip", getBinding(GameAction.UNIT_GUARD)));
        guard_button.setIconDisabler(() -> !viewer.getLocalPlayer().canAttack());
        unit_group.addChild(guard_button);
        guard_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.GUARD)));
        patrol_button = new NonFocusIconButton(extended_icons.get(race, "patrol_icon"), GameAction.UNIT_PATROL, // its own icon
                () -> i18n("patrol_tip", getBinding(GameAction.UNIT_PATROL)));
        patrol_button.setIconDisabler(() -> !viewer.getLocalPlayer().canAttack());
        unit_group.addChild(patrol_button);
        patrol_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.PATROL)));
        stand_button = new NonFocusIconButton(extended_icons.get(race, "stand_icon"), GameAction.STAND_GROUND,
                () -> i18n("stand_tip", getBinding(GameAction.STAND_GROUND)));
        unit_group.addChild(stand_button);
        stand_button.addMouseClickListener((_, _, _, _) -> viewer.getPeerHub().getPlayerInterface().standGround(
                viewer.getSelection().getCurrentSelection().getSet().toArray(new Selectable<?>[0])));
        move_button.place();
        attack_button.place(move_button, Placement.BOTTOM_MID);
        guard_button.place(attack_button, Placement.BOTTOM_MID);
        patrol_button.place(guard_button, Placement.BOTTOM_MID);
        stand_button.place(patrol_button, Placement.BOTTOM_MID);
        unit_group.compileCanvas(GROUP_LEFT_OFFSET, 0, GROUP_RIGHT_OFFSET, GROUP_BOTTOM_OFFSET);

        gather_repair_button = new NonFocusIconButton(race_icons.gatherRepairIcon(), GameAction.UNIT_GATHER,
                () -> i18n("gather_repair_tip", getBinding(GameAction.UNIT_GATHER)));
        peon_group.addChild(gather_repair_button);
        gather_repair_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.GATHER_REPAIR)));
        gather_repair_button.setIconDisabler(() -> !player.canRepair());
        quarters_button = new NonFocusIconButton(race_icons.quartersIcon(), GameAction.UNIT_BUILD_QUARTERS,
                () -> i18n("quarters_tip", getBinding(GameAction.UNIT_BUILD_QUARTERS)));
        peon_group.addChild(quarters_button);
        quarters_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_QUARTERS)));
        quarters_button.setIconDisabler(() -> !player.canBuild(Race.BUILDING_QUARTERS));
        armory_button = new NonFocusIconButton(race_icons.armoryIcon(), GameAction.UNIT_BUILD_ARMORY,
                () -> i18n("armory_tip", getBinding(GameAction.UNIT_BUILD_ARMORY)));
        peon_group.addChild(armory_button);
        armory_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer, camera.getState(),
                Race.BUILDING_ARMORY)));
        armory_button.setIconDisabler(() -> !player.canBuild(Race.BUILDING_ARMORY));
        tower_button = new NonFocusIconButton(race_icons.towerIcon(), GameAction.UNIT_BUILD_TOWER,
                () -> i18n("tower_tip", getBinding(GameAction.UNIT_BUILD_TOWER)));
        peon_group.addChild(tower_button);
        tower_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer, camera.getState(),
                Race.BUILDING_TOWER)));
        tower_button.setIconDisabler(() -> !player.canBuild(Race.BUILDING_TOWER));

        ship_button = new NonFocusIconButton(race_icons.shipIcon(), GameAction.UNIT_BUILD_SHIP, () -> i18n("ship_tip",
                getBinding(GameAction.UNIT_BUILD_SHIP)));
        if (viewer.getWorld().isShipsEnabled()) {
            peon_group.addChild(ship_button);
            ship_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                    camera.getState(),
                    Race.BUILDING_SHIP)));
            ship_button.setIconDisabler(() -> !player.canBuild(Race.BUILDING_SHIP));
            ship_button.setHider(() -> extended); // a dock builds the ships there
        }

        palisade_button = new NonFocusIconButton(extended_icons.get(race, "palisade_icon"),
                GameAction.UNIT_BUILD_PALISADE,
                () -> i18n("palisade_tip", getBinding(GameAction.UNIT_BUILD_PALISADE)));
        palisade_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_PALISADE)));
        palisade_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_PALISADE));
        palisade_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_PALISADE)));
        shrine_button = new NonFocusIconButton(extended_icons.get(race, "shrine_icon"), GameAction.UNIT_BUILD_SHRINE,
                () -> i18n("shrine_tip", getBinding(GameAction.UNIT_BUILD_SHRINE)));
        shrine_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_SHRINE)));
        shrine_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_SHRINE));
        shrine_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_SHRINE)));
        hall_button = new NonFocusIconButton(extended_icons.get(race, "hall_icon"), GameAction.UNIT_BUILD_HALL,
                () -> i18n(vikings ? "mead_hall_tip" : "spirit_lodge_tip", getBinding(GameAction.UNIT_BUILD_HALL)));
        hall_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_HALL)));
        hall_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_HALL));
        hall_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_HALL)));
        forge_button = new NonFocusIconButton(extended_icons.get(race, "forge_icon"), GameAction.UNIT_BUILD_FORGE,
                () -> i18n(vikings ? "rune_forge_tip" : "crystal_forge_tip", getBinding(GameAction.UNIT_BUILD_FORGE)));
        forge_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_FORGE)));
        forge_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_FORGE));
        forge_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_FORGE)));
        totem_button = new NonFocusIconButton(extended_icons.get(race, "totem_icon"), GameAction.UNIT_BUILD_TOTEM,
                () -> i18n(vikings ? "rune_stone_tip" : "war_totem_tip", getBinding(GameAction.UNIT_BUILD_TOTEM)));
        totem_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer,
                camera.getState(), Race.BUILDING_TOTEM)));
        totem_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_TOTEM));
        totem_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_TOTEM)));
        dock_button = new NonFocusIconButton(extended_icons.get(race, "dock_icon"), GameAction.UNIT_BUILD_DOCK,
                () -> i18n("dock_tip", getBinding(GameAction.UNIT_BUILD_DOCK)));
        dock_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer, camera.getState(),
                Race.BUILDING_DOCK)));
        dock_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_DOCK));
        dock_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_DOCK)));
        market_button = new NonFocusIconButton(extended_icons.get(race, "market_icon"), GameAction.UNIT_BUILD_MARKET,
                () -> i18n("market_tip", getBinding(GameAction.UNIT_BUILD_MARKET)));
        market_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer, camera.getState(),
                Race.BUILDING_MARKET)));
        market_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_MARKET));
        market_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_MARKET)));
        bridge_button = new NonFocusIconButton(extended_icons.get(race, "bridge_icon"), GameAction.UNIT_BUILD_BRIDGE,
                () -> i18n("bridge_tip", getBinding(GameAction.UNIT_BUILD_BRIDGE)));
        bridge_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new PlacingDelegate(viewer, camera.getState(),
                Race.BUILDING_BRIDGE)));
        bridge_button.setIconDisabler(() -> !viewer.getLocalPlayer().canBuild(Race.BUILDING_BRIDGE));
        bridge_button.setHider(() -> viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.building(
                Race.BUILDING_BRIDGE))
                || viewer.getLocalPlayer().getUpgradeLevel(ResearchContainer.BRIDGES) == 0);
        gather_repair_button.place();
        quarters_button.place(gather_repair_button, Placement.BOTTOM_MID);
        armory_button.place(quarters_button, Placement.BOTTOM_MID);
        tower_button.place(armory_button, Placement.BOTTOM_MID);
        if (viewer.getWorld().isShipsEnabled()) {
            ship_button.place(tower_button, Placement.BOTTOM_MID);
        }
        if (extended) {
            peon_group.addChild(palisade_button);
            peon_group.addChild(shrine_button);
            palisade_button.place(Globals.SHIPS_ENABLED ? ship_button : tower_button, Placement.BOTTOM_MID);
            shrine_button.place(palisade_button, Placement.BOTTOM_MID);
            peon_group.addChild(hall_button);
            hall_button.place(shrine_button, Placement.BOTTOM_MID);
            peon_group.addChild(forge_button); // a second column
            peon_group.addChild(totem_button);
            forge_button.place(palisade_button, Placement.LEFT_MID, 5);
            totem_button.place(forge_button, Placement.BOTTOM_MID);
            peon_group.addChild(dock_button);
            peon_group.addChild(market_button);
            dock_button.place(totem_button, Placement.BOTTOM_MID);
            market_button.place(dock_button, Placement.BOTTOM_MID);
            peon_group.addChild(bridge_button);
            bridge_button.place(market_button, Placement.BOTTOM_MID);
        }
        peon_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, 0);

        magic1_button = new RechargeButton(player_interface, race_icons.magic1Icon(), GameAction.MAGIC_1,
                tribeDesc("magic1_tip", race_icons.magic1Desc(), GameAction.MAGIC_1), 0);
        chieftain_group.addChild(magic1_button);
//        magic1_button.addMouseClickListener(new MagicListener(0));
        magic2_button = new RechargeButton(player_interface, race_icons.magic2Icon(), GameAction.MAGIC_2,
                tribeDesc("magic2_tip", race_icons.magic2Desc(), GameAction.MAGIC_2), 1);
        chieftain_group.addChild(magic2_button);
//        magic2_button.addMouseClickListener(new MagicListener(1));
        magic3_button = new RechargeButton(player_interface, race_icons.magic3Icon(), GameAction.MAGIC_3,
                tribeDesc("magic3_tip", race_icons.magic3Desc(), GameAction.MAGIC_3), 2);
        chieftain_group.addChild(magic3_button);
        magic4_button = new RechargeButton(player_interface, extended_icons.get(race, "magic4_icon"),
                GameAction.MAGIC_4,
                () -> i18n(vikings ? "magic4_viking_tip" : "magic4_native_tip", getBinding(GameAction.MAGIC_4)),
                RacesResources.INDEX_MAGIC_RALLY);
        magic5_button = new RechargeButton(player_interface, extended_icons.get(race, "magic5_icon"),
                GameAction.MAGIC_5,
                () -> i18n(vikings ? "magic5_viking_tip" : "magic5_native_tip", getBinding(GameAction.MAGIC_5)),
                RacesResources.INDEX_MAGIC_RALLY + 1);
        magic6_button = new RechargeButton(player_interface, extended_icons.get(race, "magic6_icon"),
                GameAction.MAGIC_6,
                () -> i18n(vikings ? "magic6_viking_tip" : "magic6_native_tip", getBinding(GameAction.MAGIC_6)),
                RacesResources.INDEX_MAGIC_ELEMENT);
        magic1_button.place();
        magic2_button.place(magic1_button, Placement.BOTTOM_MID);
        magic3_button.place(magic2_button, Placement.BOTTOM_MID);
        if (extended) {
            chieftain_group.addChild(magic4_button);
            chieftain_group.addChild(magic5_button);
            magic4_button.place(magic3_button, Placement.BOTTOM_MID);
            magic5_button.place(magic4_button, Placement.BOTTOM_MID);
            chieftain_group.addChild(magic6_button);
            magic6_button.place(magic5_button, Placement.BOTTOM_MID);
        }
        chieftain_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, 0);

        tower_attack_button = new NonFocusIconButton(race_icons.attackIcon(), GameAction.UNIT_ATTACK,
                () -> i18n("attack_tip", getBinding(GameAction.UNIT_ATTACK)));
        tower_group.addChild(tower_attack_button);
        tower_attack_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.ATTACK)));
        tower_exit_button = new NonFocusIconButton(race_icons.towerExitIcon(), GameAction.UNIT_EXIT_TOWER,
                () -> i18n("exit_tip", getBinding(GameAction.UNIT_EXIT_TOWER)));
        tower_group.addChild(tower_exit_button);
        tower_exit_button.addMouseClickListener((_, _, _, _) -> {
            if (current_building != null && !current_building.isDead())
                viewer.getPeerHub().getPlayerInterface().exitTower(current_building);
            removeGroups();
            update = true;
        });
        tower_attack_button.place();
        tower_exit_button.place(tower_attack_button, Placement.BOTTOM_MID);
        // Extended rules: every building researches its own upgrades
        DeployType[] research_types = {DeployType.RESEARCH_ARMOR, DeployType.RESEARCH_SPEED, DeployType.RESEARCH_TOOLS, DeployType.RESEARCH_RANGE, DeployType.RESEARCH_GROWTH, DeployType.RESEARCH_TOWER_RANGE, DeployType.RESEARCH_TOWER_ARMOR, DeployType.RESEARCH_BLESSING, DeployType.RESEARCH_LORE, DeployType.RESEARCH_WALLS, DeployType.RESEARCH_RACE_1, DeployType.RESEARCH_RACE_2, DeployType.RESEARCH_SMITHING, DeployType.RESEARCH_DRILL, DeployType.RESEARCH_STURDY, DeployType.RESEARCH_BASKETS, DeployType.RESEARCH_VOLLEY, DeployType.RESEARCH_STAKES, DeployType.RESEARCH_FOCUS, DeployType.RESEARCH_PROSPECTING, DeployType.RESEARCH_VIGOR, DeployType.RESEARCH_CRYSTAL_CRAFT, DeployType.RESEARCH_DIAMOND_CRAFT, DeployType.RESEARCH_ROCK_EDGE, DeployType.RESEARCH_IRON_TEMPER, DeployType.RESEARCH_CHICKEN_BOUNCE, DeployType.RESEARCH_CRYSTAL_FACET, DeployType.RESEARCH_DIAMOND_EDGE, DeployType.RESEARCH_SHIP_OARS, DeployType.RESEARCH_SHIP_HULL, DeployType.RESEARCH_ARCANE_POWER, DeployType.RESEARCH_COURAGE_MASTERY, DeployType.RESEARCH_FLEET, DeployType.RESEARCH_CARGO, DeployType.RESEARCH_BUILDINGS, DeployType.RESEARCH_ELITE_RANKS, DeployType.RESEARCH_ELITE_TRAINING, DeployType.RESEARCH_GREAT_TRIBE, DeployType.RESEARCH_BRIDGES, DeployType.RESEARCH_RUNE_REACH, DeployType.RESEARCH_RUNE_MIGHT, DeployType.RESEARCH_RUNE_WARD, DeployType.RESEARCH_WALL_LIMIT, DeployType.RESEARCH_FAR_SIGHT};
        String[] research_icons = {"research_armor_icon", "research_speed_icon", "research_tools_icon", "research_range_icon", "research_growth_icon", "research_tower_range_icon", "research_tower_armor_icon", "research_blessing_icon", "research_lore_icon", "research_walls_icon", "research_race1_icon", "research_race2_icon", "research_smithing_icon", "research_drill_icon", "research_sturdy_icon", "research_baskets_icon", "research_volley_icon", "research_stakes_icon", "research_focus_icon", "research_prospecting_icon", "research_vigor_icon", "research_crystal_craft_icon", "research_diamond_craft_icon", "research_rock_edge_icon", "research_iron_temper_icon", "research_chicken_bounce_icon", "research_crystal_facet_icon", "research_diamond_edge_icon", "research_ship_oars_icon", "research_ship_hull_icon", "research_arcane_icon", "research_courage_icon", "research_fleet_icon", "research_cargo_icon", "research_buildings_icon", "research_elite_ranks_icon", "research_elite_training_icon", "research_great_tribe_icon", "research_bridges_icon", "research_rune_reach_icon", "research_rune_might_icon", "research_rune_ward_icon", "research_walls_icon", "research_prospecting_icon"};
        for (int u = 0; u < ResearchContainer.NUM_UPGRADES; u++)
            research_buttons[u] = new ResearchButton(player_interface, viewer.getLocalPlayer(),
                    extended_icons.get(race, research_icons[u]), research_types[u], u);
        if (extended) {
            tower_group.addChild(research_buttons[ResearchContainer.TOWER_RANGE]);
            tower_group.addChild(research_buttons[ResearchContainer.TOWER_ARMOR]);
            research_buttons[ResearchContainer.TOWER_RANGE].place(tower_exit_button, Placement.BOTTOM_MID);
            research_buttons[ResearchContainer.TOWER_ARMOR].place(research_buttons[ResearchContainer.TOWER_RANGE],
                    Placement.BOTTOM_MID);
            tower_group.addChild(research_buttons[ResearchContainer.VOLLEY]);
            research_buttons[ResearchContainer.VOLLEY].place(research_buttons[ResearchContainer.TOWER_ARMOR],
                    Placement.BOTTOM_MID);
        }
        tower_group.compileCanvas();
        shrine_group.addChild(research_buttons[ResearchContainer.BLESSING]);
        shrine_group.addChild(research_buttons[ResearchContainer.LORE]);
        research_buttons[ResearchContainer.BLESSING].place();
        research_buttons[ResearchContainer.LORE].place(research_buttons[ResearchContainer.BLESSING],
                Placement.BOTTOM_MID);
        shrine_group.addChild(research_buttons[ResearchContainer.ARCANE_POWER]);
        shrine_group.addChild(research_buttons[ResearchContainer.COURAGE_MASTERY]);
        research_buttons[ResearchContainer.ARCANE_POWER].place(research_buttons[ResearchContainer.LORE],
                Placement.BOTTOM_MID);
        research_buttons[ResearchContainer.COURAGE_MASTERY].place(research_buttons[ResearchContainer.ARCANE_POWER],
                Placement.BOTTOM_MID);
        shrine_group.compileCanvas();
        palisade_group.addChild(research_buttons[ResearchContainer.WALLS]);
        research_buttons[ResearchContainer.WALLS].place();
        palisade_group.addChild(research_buttons[ResearchContainer.STAKES]);
        research_buttons[ResearchContainer.STAKES].place(research_buttons[ResearchContainer.WALLS],
                Placement.BOTTOM_MID);
        palisade_group.addChild(research_buttons[ResearchContainer.WALL_LIMIT]);
        research_buttons[ResearchContainer.WALL_LIMIT].place(research_buttons[ResearchContainer.STAKES],
                Placement.BOTTOM_MID);
        palisade_group.compileCanvas();
        hall_group.addChild(research_buttons[ResearchContainer.RACE_1]); // the race upgrades
        hall_group.addChild(research_buttons[ResearchContainer.RACE_2]);
        research_buttons[ResearchContainer.RACE_1].place();
        research_buttons[ResearchContainer.RACE_2].place(research_buttons[ResearchContainer.RACE_1],
                Placement.BOTTOM_MID);
        hall_group.addChild(research_buttons[ResearchContainer.FOCUS]);
        hall_group.addChild(research_buttons[ResearchContainer.PROSPECTING]);
        research_buttons[ResearchContainer.FOCUS].place(research_buttons[ResearchContainer.RACE_2],
                Placement.BOTTOM_MID);
        research_buttons[ResearchContainer.PROSPECTING].place(research_buttons[ResearchContainer.FOCUS],
                Placement.BOTTOM_MID);
        hall_group.addChild(research_buttons[ResearchContainer.ELITE_RANKS]); // a second column
        hall_group.addChild(research_buttons[ResearchContainer.ELITE_TRAINING]);
        research_buttons[ResearchContainer.ELITE_RANKS].place(research_buttons[ResearchContainer.RACE_1],
                Placement.LEFT_MID, 5);
        research_buttons[ResearchContainer.ELITE_TRAINING].place(research_buttons[ResearchContainer.ELITE_RANKS],
                Placement.BOTTOM_MID);
        god_buttons[0] = new GodButton(player_interface, extended_icons.get(race, "minor_god_icon"),
                DeployType.MINOR_GOD,
                vikings ? "deploy_valkyrie_tip" : "deploy_jaguar_spirit_tip", GameAction.TRAIN_MINOR_GOD); // called up at the hall
        god_buttons[1] = new GodButton(player_interface, extended_icons.get(race, "major_god_icon"),
                DeployType.MAJOR_GOD,
                vikings ? "deploy_thunder_lord_tip" : "deploy_great_tiki_tip", GameAction.TRAIN_MAJOR_GOD);
        hall_group.addChild(god_buttons[0]);
        hall_group.addChild(god_buttons[1]);
        god_buttons[0].place(research_buttons[ResearchContainer.ELITE_TRAINING], Placement.BOTTOM_MID);
        god_buttons[1].place(god_buttons[0], Placement.BOTTOM_MID);
        hall_group.addChild(research_buttons[ResearchContainer.FAR_SIGHT]);
        research_buttons[ResearchContainer.FAR_SIGHT].place(god_buttons[1], Placement.BOTTOM_MID);
        hall_group.compileCanvas();
        for (int u = ResearchContainer.CRYSTAL_CRAFT; u <= ResearchContainer.DIAMOND_EDGE; u++) { // two columns
            forge_group.addChild(research_buttons[u]);
            if (u == ResearchContainer.CRYSTAL_CRAFT)
                research_buttons[u].place();
            else if (u == ResearchContainer.IRON_TEMPER)
                research_buttons[u].place(research_buttons[ResearchContainer.CRYSTAL_CRAFT], Placement.LEFT_MID, 5);
            else
                research_buttons[u].place(research_buttons[u - 1], Placement.BOTTOM_MID);
        }
        forge_group.compileCanvas();
        for (int u = ResearchContainer.RUNE_REACH; u <= ResearchContainer.RUNE_WARD; u++) {
            totem_group.addChild(research_buttons[u]);
            if (u == ResearchContainer.RUNE_REACH)
                research_buttons[u].place();
            else
                research_buttons[u].place(research_buttons[u - 1], Placement.BOTTOM_MID);
        }
        totem_group.compileCanvas();
        build_ship_button = new CraftSpinner(viewer, player_interface, race_icons.shipIcon(),
                i18n("build_ship_tip", Shipyard.WOOD, getBinding(GameAction.UNIT_BUILD_SHIP)), null,
                GameAction.UNIT_BUILD_SHIP, null, DeployType.BUILD_SHIP);
        dock_group.addChild(build_ship_button);
        dock_rally_point_button = new NonFocusIconButton(race_icons.rallyPointIcon(), GameAction.UNIT_SET_RALLY,
                () -> i18n("rally_point_tip", getBinding(GameAction.UNIT_SET_RALLY)));
        dock_rally_point_button.addMouseClickListener(this::setRallyPoint);
        dock_group.addChild(dock_rally_point_button);
        dock_group.addChild(research_buttons[ResearchContainer.SHIP_OARS]);
        dock_group.addChild(research_buttons[ResearchContainer.SHIP_HULL]);
        research_buttons[ResearchContainer.SHIP_OARS].place();
        research_buttons[ResearchContainer.SHIP_HULL].place(research_buttons[ResearchContainer.SHIP_OARS],
                Placement.BOTTOM_MID);
        dock_group.addChild(research_buttons[ResearchContainer.FLEET]);
        dock_group.addChild(research_buttons[ResearchContainer.CARGO]);
        dock_group.addChild(research_buttons[ResearchContainer.BRIDGES]); // a second column
        research_buttons[ResearchContainer.BRIDGES].place(research_buttons[ResearchContainer.SHIP_OARS],
                Placement.LEFT_MID, 5);
        research_buttons[ResearchContainer.FLEET].place(research_buttons[ResearchContainer.SHIP_HULL],
                Placement.BOTTOM_MID);
        research_buttons[ResearchContainer.CARGO].place(research_buttons[ResearchContainer.FLEET],
                Placement.BOTTOM_MID);
        build_ship_button.place(research_buttons[ResearchContainer.BRIDGES], Placement.BOTTOM_MID);
        dock_rally_point_button.place(build_ship_button, Placement.BOTTOM_MID);
        dock_group.compileCanvas();
        { // buy / sell a column of seven goods, gifts in a second column
            DeployType[] mt = {DeployType.MARKET_WOOD, DeployType.MARKET_ROCK, DeployType.MARKET_IRON, DeployType.MARKET_CHICKEN, DeployType.MARKET_CRYSTAL, DeployType.MARKET_HERBS, DeployType.MARKET_COAL, DeployType.GIFT_WOOD, DeployType.GIFT_ROCK, DeployType.GIFT_IRON, DeployType.GIFT_GOLD};
            ModeIconQuads[] mi = {icons.getTreeIcon(), icons.getRockIcon(), icons.getIronIcon(), icons.getRubberIcon(), extended_icons.get(
                    race, "harvest_crystal_icon"), extended_icons.get(race, "harvest_herbs_icon"), extended_icons.get(
                            race,
                            "harvest_coal_icon"), icons.getTreeIcon(), icons.getRockIcon(), icons.getIronIcon(), extended_icons.get(
                                    race, "harvest_gold_icon")};
            String[] names = {"wood", "rock", "iron", "chicken", "crystal", "herbs", "coal", "wood", "rock", "iron", "gold"};
            GameAction[][] keys = {{GameAction.RES_TREE, GameAction.RES_TREE_DEC}, {GameAction.RES_ROCK, GameAction.RES_ROCK_DEC}, {GameAction.RES_IRON, GameAction.RES_IRON_DEC}, {GameAction.RES_CHICKEN, GameAction.RES_CHICKEN_DEC}, {GameAction.RES_CRYSTAL, GameAction.RES_CRYSTAL_DEC}, {GameAction.RES_HERBS, GameAction.RES_HERBS_DEC}, {GameAction.RES_COAL, GameAction.RES_COAL_DEC}, {GameAction.GIFT_WOOD, GameAction.GIFT_WOOD_DEC}, {GameAction.GIFT_ROCK, GameAction.GIFT_ROCK_DEC}, {GameAction.GIFT_IRON, GameAction.GIFT_IRON_DEC}, {GameAction.GIFT_GOLD, GameAction.GIFT_GOLD_DEC}};
            for (int k = 0; k < mt.length; k++) {
                boolean gift = k >= 7;
                market_buttons[k] = new MarketSpinner(viewer, player_interface, mi[k],
                        i18n(gift ? "market_gift_tip" : "market_trade_tip", i18n("market_" + names[k])), null,
                        keys[k][0], keys[k][1], mt[k]);
                market_group.addChild(market_buttons[k]);
                if (k == 0)
                    market_buttons[k].place();
                else if (k == 7)
                    market_buttons[k].place(market_buttons[0], Placement.LEFT_MID, 5);
                else
                    market_buttons[k].place(market_buttons[k - 1], Placement.BOTTOM_MID);
            }
            market_group.compileCanvas();
        }
        DeployType[] tier_types = {DeployType.UPGRADE_STONE, DeployType.UPGRADE_IRON, DeployType.UPGRADE_CHICKEN, DeployType.UPGRADE_RUNE};
        String[] tier_icons = {"upgrade_stone_icon", "upgrade_iron_icon", "upgrade_chicken_icon", "upgrade_rune_icon"};
        for (int k = 0; k < tier_buttons.length; k++) { // stone, iron, chicken barbs on every building
            tier_buttons[k] = new TierButton(player_interface, extended_icons.get(race, tier_icons[k]), tier_types[k],
                    k);
            tier_group.addChild(tier_buttons[k]);
            if (k == 0)
                tier_buttons[k].place();
            else
                tier_buttons[k].place(tier_buttons[k - 1], Placement.BOTTOM_MID);
        }
        tier_group.compileCanvas();

        unit_status = new StatusIcon(label_width, race_icons.unitStatusIcon(), i18n("units_tip"));
        status_group.addChild(unit_status);
        weapon_rock_status = new StatusIcon(label_width, race_icons.weaponRockStatusIcon(), i18n("rock_weapons_tip"));
        status_group.addChild(weapon_rock_status);
        weapon_iron_status = new StatusIcon(label_width, race_icons.weaponIronStatusIcon(), i18n("iron_weapons_tip"));
        status_group.addChild(weapon_iron_status);
        weapon_rubber_status = new StatusIcon(label_width, race_icons.weaponRubberStatusIcon(), i18n(
                "chicken_weapons_tip"));
        status_group.addChild(weapon_rubber_status);
        tree_status = new StatusIcon(label_width, icons.getTreeStatusIcon(), i18n("tree_resources_tip"));
        status_group.addChild(tree_status);
        rock_status = new StatusIcon(label_width, icons.getRockStatusIcon(), i18n("rock_resources_tip"));
        status_group.addChild(rock_status);
        iron_status = new StatusIcon(label_width, icons.getIronStatusIcon(), i18n("iron_resources_tip"));
        status_group.addChild(iron_status);
        rubber_status = new StatusIcon(label_width, icons.getRubberStatusIcon(), i18n("chicken_resources_tip"));
        status_group.addChild(rubber_status);
        unit_status.place();
        weapon_rock_status.place(unit_status, Placement.BOTTOM_MID);
        weapon_iron_status.place(weapon_rock_status, Placement.BOTTOM_MID);
        weapon_rubber_status.place(weapon_iron_status, Placement.BOTTOM_MID);
        tree_status.place(unit_status, Placement.LEFT_MID, 5);
        rock_status.place(tree_status, Placement.BOTTOM_MID);
        iron_status.place(rock_status, Placement.BOTTOM_MID);
        rubber_status.place(iron_status, Placement.BOTTOM_MID);
        for (int i = 0; i < rare_status.length; i++) { // gold, crystal, herbs, coal
            rare_status[i] = new StatusIcon(label_width, extended_icons.getRareStatus(i),
                    i18n(ExtendedIcons.RARE_NAMES[i] + "_resources_tip"));
            if (extended) {
                status_group.addChild(rare_status[i]);
                if (i == 0)
                    rare_status[i].place(tree_status, Placement.LEFT_MID, 5);
                else
                    rare_status[i].place(rare_status[i - 1], Placement.BOTTOM_MID);
            }
        }
        String[] arsenal_tips = {"crystal_weapons_tip", "diamond_weapons_tip", vikings ? "firepots_weapons_tip" : "darts_weapons_tip"};
        String[] arsenal_icons = {"crystal_weapon_status_icon", "diamond_weapon_status_icon", vikings ? "firepots_status_icon" : "darts_status_icon"};
        for (int i = 0; i < arsenal_status.length; i++) { // the crafted weapons in store
            arsenal_status[i] = new StatusIcon(label_width, extended_icons.getStatus(vikings, arsenal_icons[i]), i18n(
                    arsenal_tips[i])); // race weapon icons
            if (extended) {
                status_group.addChild(arsenal_status[i]);
                if (i == 0) // under the classic weapons (was a column of its own beside the resources)
                    arsenal_status[i].place(weapon_rubber_status, Placement.BOTTOM_MID);
                else
                    arsenal_status[i].place(arsenal_status[i - 1], Placement.BOTTOM_MID);
            }
        }
        status_group.compileCanvas(5, 5, 5, 5);

        quarters_unit_status = new WatchStatusIcon(label_width, race_icons.unitStatusIcon(), i18n("units_tip"));
        quarters_status_group.addChild(quarters_unit_status);
        quarters_unit_status.place();
        quarters_status_group.compileCanvas(5, 5, 5, 5);

        quarters_peon_button = new DeploySpinner(viewer, player_interface, race_icons.peonIcon(), i18n(
                "deploy_peon_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC, null, null);
        quarters_group.addChild(quarters_peon_button);
        quarters_chieftain_button = new ChieftainButton(viewer, player_interface, race_icons.chieftainIcon());
//        if (Settings.getSettings().developer_mode) {
        quarters_group.addChild(quarters_chieftain_button);
//        }
        quarters_rally_point_button = new NonFocusIconButton(race_icons.rallyPointIcon(), GameAction.UNIT_SET_RALLY,
                () -> i18n("rally_point_tip", getBinding(GameAction.UNIT_SET_RALLY)));
        quarters_group.addChild(quarters_rally_point_button);
        quarters_rally_point_button.addMouseClickListener(this::setRallyPoint);
        quarters_peon_button.place();
//        if (Settings.getSettings().developer_mode) {
        quarters_chieftain_button.place(quarters_peon_button, Placement.BOTTOM_MID);
        quarters_rally_point_button.place(quarters_chieftain_button, Placement.BOTTOM_MID);
        if (extended) {
            quarters_group.addChild(research_buttons[ResearchContainer.GROWTH]);
            research_buttons[ResearchContainer.GROWTH].place(quarters_rally_point_button, Placement.BOTTOM_MID);
            int prev = ResearchContainer.GROWTH;
            for (int u : new int[]{ResearchContainer.STURDY, ResearchContainer.BASKETS, ResearchContainer.VIGOR, ResearchContainer.BUILDINGS}) {
                quarters_group.addChild(research_buttons[u]);
                research_buttons[u].place(research_buttons[prev], Placement.BOTTOM_MID);
                prev = u;
            }
            quarters_group.addChild(research_buttons[ResearchContainer.GREAT_TRIBE]); // left of Fertility
            research_buttons[ResearchContainer.GREAT_TRIBE].place(research_buttons[ResearchContainer.GROWTH],
                    Placement.LEFT_MID, 5);
        }
//        } else {
//            quarters_rally_point_button.place(quarters_peon_button, Placement.Placement.BOTTOM_MID);
//        }
        quarters_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        harvest_button = new NonFocusIconButton(icons.getHarvestIcon(), GameAction.PROD_HARVEST,
                () -> i18n("gather_resources_tip", getBinding(GameAction.PROD_HARVEST)));
        harvest_button.setIconDisabler(() -> !player.canHarvest());
        armory_group.addChild(harvest_button);
        harvest_button.addMouseClickListener((_, _, _, _) -> openSubmenu(harvest_group));
        build_button = new NonFocusIconButton(race_icons.buildWeaponsIcon(), GameAction.PROD_WEAPONS,
                () -> i18n("produce_weapons_tip", getBinding(GameAction.PROD_WEAPONS)));
        build_button.setIconDisabler(() -> !player.canBuildWeapons());
        armory_group.addChild(build_button);
        build_button.addMouseClickListener((_, _, _, _) -> {
            openSubmenu(build_group);
            updateCounters();
        });
        army_button = new NonFocusIconButton(race_icons.armyIcon(), GameAction.PROD_ARMY,
                () -> i18n("deploy_army_tip", getBinding(GameAction.PROD_ARMY)));
        army_button.setIconDisabler(() -> !player.canBuildArmies());
        armory_group.addChild(army_button);
        army_button.addMouseClickListener((_, _, _, _) -> openSubmenu(army_group));
        transport_button = new NonFocusIconButton(race_icons.transportIcon(), GameAction.PROD_TRANSPORT,
                () -> i18n("transport_resources_tip", getBinding(GameAction.PROD_TRANSPORT)));
        armory_group.addChild(transport_button);
        transport_button.addMouseClickListener((_, _, _, _) -> openSubmenu(transport_group));
        rally_point_button = new NonFocusIconButton(race_icons.rallyPointIcon(), GameAction.UNIT_SET_RALLY,
                () -> i18n("rally_point_tip", getBinding(GameAction.UNIT_SET_RALLY)));
        rally_point_button.setIconDisabler(() -> !player.canSetRallyPoints());
        armory_group.addChild(rally_point_button);
        rally_point_button.addMouseClickListener(this::setRallyPoint);
        research_button = new NonFocusIconButton(extended_icons.get(race, "research_icon"), GameAction.PROD_RESEARCH,
                () -> i18n("research_tip", getBinding(GameAction.PROD_RESEARCH)));
        research_button.addMouseClickListener((_, _, _, _) -> openSubmenu(research_group));
        harvest_button.place();
        build_button.place(harvest_button, Placement.BOTTOM_MID);
        army_button.place(build_button, Placement.BOTTOM_MID);
        transport_button.place(army_button, Placement.BOTTOM_MID);
        rally_point_button.place(transport_button, Placement.BOTTOM_MID);
        if (extended) {
            armory_group.addChild(research_button);
            research_button.place(rally_point_button, Placement.BOTTOM_MID);
        }
        for (int u : ARMORY_RESEARCH)
            research_group.addChild(research_buttons[u]);
        research_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        research_back_button.addMouseClickListener(this::cancelSubMenu);
        research_group.addChild(research_back_button);
        research_buttons[ARMORY_RESEARCH[0]].place();
        for (int i = 1; i < ARMORY_RESEARCH.length; i++)
            research_buttons[ARMORY_RESEARCH[i]].place(research_buttons[ARMORY_RESEARCH[i - 1]], Placement.BOTTOM_MID);
        research_back_button.place(research_buttons[ARMORY_RESEARCH[ARMORY_RESEARCH.length - 1]], Placement.BOTTOM_MID);
        research_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);
        armory_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        ship_harvest_button = new NonFocusIconButton(icons.getHarvestIcon(), GameAction.PROD_HARVEST, () -> i18n(
                "gather_resources_tip", getBinding(GameAction.PROD_HARVEST)));
        ship_group.addChild(ship_harvest_button);
        ship_harvest_button.addMouseClickListener((_, _, _, _) -> openSubmenu(harvest_group));
        ship_army_button = new NonFocusIconButton(race_icons.armyIcon(), GameAction.PROD_ARMY, () -> i18n(
                "deploy_army_tip", getBinding(GameAction.PROD_ARMY)));
        ship_group.addChild(ship_army_button);
        ship_army_button.addMouseClickListener((_, _, _, _) -> openSubmenu(ship_army_group));
        ship_transport_button = new NonFocusIconButton(race_icons.transportIcon(), GameAction.PROD_TRANSPORT,
                () -> i18n("transport_resources_tip", getBinding(GameAction.PROD_TRANSPORT)));
        ship_group.addChild(ship_transport_button);
        ship_transport_button.addMouseClickListener((_, _, _, _) -> openSubmenu(transport_group));
        ship_rally_point_button = new NonFocusIconButton(race_icons.rallyPointIcon(), GameAction.UNIT_SET_RALLY,
                () -> i18n("rally_point_tip", getBinding(GameAction.UNIT_SET_RALLY)));
        ship_group.addChild(ship_rally_point_button);
        ship_rally_point_button.addMouseClickListener(this::setRallyPoint);
        ship_harvest_button.place();
        ship_army_button.place(ship_harvest_button, Placement.BOTTOM_MID);
        ship_transport_button.place(ship_army_button, Placement.BOTTOM_MID);
        ship_rally_point_button.place(ship_transport_button, Placement.BOTTOM_MID);
        ship_sail_button = new NonFocusIconButton(race_icons.shipIcon(), GameAction.UNIT_MOVE, () -> i18n("sail_tip",
                getBinding(GameAction.UNIT_MOVE)));
        ship_group.addChild(ship_sail_button);
        ship_sail_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                Action.MOVE, true)));
        ship_sail_button.place(ship_rally_point_button, Placement.BOTTOM_MID);
        if (extended) { // attack with the ship; the chief ashore; everybody ashore
            ship_attack_button = new NonFocusIconButton(race_icons.attackIcon(), GameAction.UNIT_ATTACK,
                    () -> i18n("ship_attack_tip", getBinding(GameAction.UNIT_ATTACK)));
            ship_group.addChild(ship_attack_button);
            ship_attack_button.addMouseClickListener((_, _, _, _) -> pushDelegate(new TargetDelegate(viewer, camera,
                    Action.ATTACK, true)));
            ship_attack_button.place(ship_harvest_button, Placement.LEFT_MID, 5);
            ship_chief_button = new NonFocusIconButton(race_icons.chieftainIcon(), null, () -> i18n("ship_chief_tip"));
            ship_group.addChild(ship_chief_button);
            ship_chief_button.addMouseClickListener((_, _, _, _) -> landFromShips(DeployType.CREW_CHIEF));
            ship_chief_button.setIconDisabler(() -> !(current_building instanceof Ship s) || !s.atShore()
                    || !s.hasMagicAboard());
            ship_chief_button.place(ship_attack_button, Placement.BOTTOM_MID);
            ship_ashore_button = new NonFocusIconButton(race_icons.moveIcon(), null, () -> i18n("ship_ashore_tip"));
            ship_group.addChild(ship_ashore_button);
            ship_ashore_button.addMouseClickListener((_, _, _, _) -> landFromShips(DeployType.CREW_ALL));
            ship_ashore_button.setIconDisabler(() -> !(current_building instanceof Ship s) || !s.atShore()
                    || s.getUnitCount() == 0);
            ship_ashore_button.place(ship_chief_button, Placement.BOTTOM_MID);
        }
        ship_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        Player local_player = player;
        harvest_tree_button = new DeploySpinner(viewer, player_interface, icons.getTreeIcon(), i18n("harvest_tree_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.RES_TREE, GameAction.RES_TREE_DEC, local_player,
                TreeSupply.class);
        harvest_group.addChild(harvest_tree_button);
        harvest_rock_button = new DeploySpinner(viewer, player_interface, icons.getRockIcon(), i18n("harvest_rock_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.RES_ROCK, GameAction.RES_ROCK_DEC, local_player,
                RockSupply.class);
        harvest_group.addChild(harvest_rock_button);
        harvest_iron_button = new DeploySpinner(viewer, player_interface, icons.getIronIcon(), i18n("harvest_iron_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.RES_IRON, GameAction.RES_IRON_DEC, local_player,
                IronSupply.class);
        harvest_group.addChild(harvest_iron_button);
        harvest_rubber_button = new DeploySpinner(viewer, player_interface, icons.getRubberIcon(), i18n(
                "harvest_chicken_tip"), List.of(race_icons.unitStatusIcon()), GameAction.RES_CHICKEN,
                GameAction.RES_CHICKEN_DEC, local_player, RubberSupply.class);
        harvest_group.addChild(harvest_rubber_button);
        harvest_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        harvest_back_button.addMouseClickListener(this::cancelSubMenu);
        harvest_group.addChild(harvest_back_button);
        harvest_tree_button.place();
        harvest_rock_button.place(harvest_tree_button, Placement.BOTTOM_MID);
        harvest_iron_button.place(harvest_rock_button, Placement.BOTTOM_MID);
        harvest_rubber_button.place(harvest_iron_button, Placement.BOTTOM_MID);
        harvest_back_button.place(harvest_rubber_button, Placement.BOTTOM_MID);
        for (int i = 0; i < harvest_rare_buttons.length; i++) { // a second column for the new resources
            String n = ExtendedIcons.RARE_NAMES[i];
            harvest_rare_buttons[i] = new DeploySpinner(viewer, player_interface, extended_icons.get(race,
                    "harvest_" + n + "_icon"),
                    i18n("harvest_" + n + "_tip"), List.of(race_icons.unitStatusIcon()), RARE_INC[i], RARE_DEC[i],
                    local_player,
                    com.oddlabs.tt.model.ExtendedResources.RARE[i]);
            if (extended) {
                harvest_group.addChild(harvest_rare_buttons[i]);
                if (i == 0)
                    harvest_rare_buttons[i].place(harvest_tree_button, Placement.LEFT_MID, 5);
                else
                    harvest_rare_buttons[i].place(harvest_rare_buttons[i - 1], Placement.BOTTOM_MID);
            }
        }
        harvest_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        build_weapon_rock_button = new BuildSpinner(viewer, player_interface, race_icons.buildWeaponRockIcon(), i18n(
                "build_rock_tip"), LandBuilding.COST_ROCK_WEAPON.iconList(), GameAction.RES_ROCK,
                GameAction.RES_ROCK_DEC);
        build_group.addChild(build_weapon_rock_button);
        build_weapon_iron_button = new BuildSpinner(viewer, player_interface, race_icons.buildWeaponIronIcon(), i18n(
                "build_iron_tip"), LandBuilding.COST_IRON_WEAPON.iconList(), GameAction.RES_IRON,
                GameAction.RES_IRON_DEC);
        build_group.addChild(build_weapon_iron_button);
        build_weapon_rubber_button = new BuildSpinner(viewer, player_interface, race_icons.buildWeaponRubberIcon(),
                i18n("build_chicken_tip"), LandBuilding.COST_RUBBER_WEAPON.iconList(), GameAction.RES_CHICKEN,
                GameAction.RES_CHICKEN_DEC);
        build_group.addChild(build_weapon_rubber_button);
        build_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        build_back_button.addMouseClickListener(this::cancelSubMenu);
        build_group.addChild(build_back_button);
        build_weapon_rock_button.place();
        build_weapon_iron_button.place(build_weapon_rock_button, Placement.BOTTOM_MID);
        build_weapon_rubber_button.place(build_weapon_iron_button, Placement.BOTTOM_MID);
        build_back_button.place(build_weapon_rubber_button, Placement.BOTTOM_MID);
        if (extended) { // crafting, a second column
            IconQuad crystal_res = extended_icons.getRareStatus(1);
            IconQuad coal_res = extended_icons.getRareStatus(3);
            IconQuad herbs_res = extended_icons.getRareStatus(2);
            craft_buttons[0] = new CraftSpinner(viewer, player_interface, extended_icons.get(race,
                    "craft_crystal_icon"),
                    i18n("craft_crystal_tip"), List.of(icons.getTreeStatusIcon(), icons.getTreeStatusIcon(),
                            icons.getRockStatusIcon(),
                            crystal_res, crystal_res), GameAction.CRAFT_CRYSTAL, GameAction.CRAFT_CRYSTAL_DEC,
                    DeployType.CRAFT_CRYSTAL);
            craft_buttons[1] = new CraftSpinner(viewer, player_interface, extended_icons.get(race,
                    "craft_diamond_icon"),
                    i18n("craft_diamond_tip"), List.of(icons.getTreeStatusIcon(), icons.getTreeStatusIcon(),
                            icons.getIronStatusIcon(),
                            crystal_res, crystal_res, crystal_res, coal_res, coal_res), GameAction.CRAFT_DIAMOND,
                    GameAction.CRAFT_DIAMOND_DEC,
                    DeployType.CRAFT_DIAMOND);
            craft_buttons[2] = new CraftSpinner(viewer, player_interface, extended_icons.get(race, "craft_darts_icon"),
                    i18n(vikings ? "craft_firepots_tip" : "craft_darts_tip"), List.of(icons.getTreeStatusIcon(),
                            vikings ? coal_res : herbs_res), GameAction.CRAFT_DARTS, GameAction.CRAFT_DARTS_DEC,
                    DeployType.CRAFT_DARTS);
            for (int i = 0; i < craft_buttons.length; i++) {
                build_group.addChild(craft_buttons[i]);
                if (i == 0)
                    craft_buttons[i].place(build_weapon_rock_button, Placement.LEFT_MID, 5);
                else
                    craft_buttons[i].place(craft_buttons[i - 1], Placement.BOTTOM_MID);
            }
        }
        build_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        army_peon_button = new DeploySpinner(viewer, player_interface, race_icons.peonIcon(), i18n("deploy_peon_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC, null, null);
        army_group.addChild(army_peon_button);
        army_warrior_rock_button = new DeploySpinner(viewer, player_interface, race_icons.warriorRockIcon(), i18n(
                "deploy_rock_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponRockStatusIcon()), GameAction.RES_ROCK,
                GameAction.RES_ROCK_DEC, null, null);
        army_group.addChild(army_warrior_rock_button);

        army_warrior_iron_button = new DeploySpinner(viewer, player_interface, race_icons.warriorIronIcon(), i18n(
                "deploy_iron_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponIronStatusIcon()), GameAction.RES_IRON,
                GameAction.RES_IRON_DEC, null, null);
        army_group.addChild(army_warrior_iron_button);

        army_warrior_rubber_button = new DeploySpinner(viewer, player_interface, race_icons.warriorRubberIcon(), i18n(
                "deploy_chicken_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponRubberStatusIcon()), GameAction.RES_CHICKEN,
                GameAction.RES_CHICKEN_DEC, null, null);
        army_group.addChild(army_warrior_rubber_button);

        // Extended rules: champions, scouts, shamans / skalds and slingers
        army_champion_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "champion_icon"),
                i18n("deploy_champion_tip"), List.of(race_icons.unitStatusIcon(), race_icons.weaponIronStatusIcon(),
                        race_icons.weaponIronStatusIcon()), GameAction.TRAIN_CHAMPION, GameAction.TRAIN_CHAMPION_DEC,
                null, null);
        army_scout_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "scout_icon"),
                i18n("deploy_scout_tip"), List.of(race_icons.unitStatusIcon(), race_icons.weaponRockStatusIcon()),
                GameAction.TRAIN_SCOUT, GameAction.TRAIN_SCOUT_DEC, null, null);
        army_shaman_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "shaman_icon"),
                i18n(vikings ? "deploy_skald_tip" : "deploy_shaman_tip"), List.of(race_icons.unitStatusIcon(),
                        race_icons.weaponRockStatusIcon(), race_icons.weaponRockStatusIcon()),
                GameAction.TRAIN_SHAMAN, GameAction.TRAIN_SHAMAN_DEC, null, null);
        army_slinger_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "slinger_icon"),
                i18n("deploy_slinger_tip"), List.of(race_icons.unitStatusIcon(), race_icons.weaponRockStatusIcon()),
                GameAction.TRAIN_SLINGER, GameAction.TRAIN_SLINGER_DEC, null, null);
        army_melee_light_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race,
                "melee_light_icon"),
                i18n(vikings ? "deploy_axeman_tip" : "deploy_club_warrior_tip"), List.of(race_icons.unitStatusIcon(),
                        race_icons.weaponRockStatusIcon()), GameAction.TRAIN_MELEE_LIGHT,
                GameAction.TRAIN_MELEE_LIGHT_DEC, null, null);
        army_melee_heavy_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race,
                "melee_heavy_icon"),
                i18n(vikings ? "deploy_huscarl_tip" : "deploy_spear_guard_tip"), List.of(race_icons.unitStatusIcon(),
                        race_icons.weaponIronStatusIcon()), GameAction.TRAIN_MELEE_HEAVY,
                GameAction.TRAIN_MELEE_HEAVY_DEC, null, null);
        IconQuad herbs_or_coal = extended_icons.getRareStatus(vikings ? 3 : 2);
        IconQuad gold_icon = extended_icons.getRareStatus(0);
        army_unique1_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "unique1_icon"),
                i18n(vikings ? "deploy_fire_thrower_tip" : "deploy_blowgunner_tip"), List.of(
                        race_icons.unitStatusIcon(),
                        extended_icons.getStatus(vikings ? "firepots_status_icon" : "darts_status_icon")),
                GameAction.TRAIN_UNIQUE_1, // race ammo
                GameAction.TRAIN_UNIQUE_1_DEC, null, null);
        army_unique2_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "unique2_icon"),
                i18n(vikings ? "deploy_berserker_tip" : "deploy_jaguar_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_UNIQUE_2, vikings ? List.of(race_icons.unitStatusIcon(),
                                race_icons.weaponIronStatusIcon(), gold_icon, gold_icon, gold_icon) : List.of(
                                        race_icons.unitStatusIcon(), race_icons.weaponIronStatusIcon(), gold_icon,
                                        gold_icon,
                                        extended_icons.getRareStatus(1)), 2, extended_icons), GameAction.TRAIN_UNIQUE_2,
                GameAction.TRAIN_UNIQUE_2_DEC, null, null);
        IconQuad crystal_weapon = extended_icons.getStatus(vikings, "crystal_weapon_status_icon"); // race weapon icons
        IconQuad diamond_weapon = extended_icons.getStatus(vikings, "diamond_weapon_status_icon");
        IconQuad dart_weapon = extended_icons.getStatus(vikings ? "firepots_status_icon" : "darts_status_icon");
        army_crystal_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "crystal_icon"),
                i18n(vikings ? "deploy_crystal_raider_tip" : "deploy_crystal_thrower_tip"), List.of(
                        race_icons.unitStatusIcon(),
                        crystal_weapon), GameAction.TRAIN_CRYSTAL, GameAction.TRAIN_CRYSTAL_DEC, null, null);
        army_diamond_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "diamond_icon"),
                i18n("deploy_diamond_guard_tip"), List.of(race_icons.unitStatusIcon(), diamond_weapon),
                GameAction.TRAIN_DIAMOND, GameAction.TRAIN_DIAMOND_DEC, null, null);
        army_unique3_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "unique3_icon"),
                i18n(vikings ? "deploy_shield_maiden_tip" : "deploy_dart_master_tip"),
                tribeCost(viewer.getLocalPlayer(), Race.UNIT_UNIQUE_3, vikings ? List.of(race_icons.unitStatusIcon(),
                        race_icons.weaponIronStatusIcon(), gold_icon, gold_icon) : List.of(race_icons.unitStatusIcon(),
                                dart_weapon, dart_weapon, extended_icons.getRareStatus(1)), 2, extended_icons),
                GameAction.TRAIN_UNIQUE_3, GameAction.TRAIN_UNIQUE_3_DEC, null, null);
        IconQuad herb_or_coal_icon = extended_icons.getRareStatus(vikings ? 3 : 2);
        army_minor_god_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "minor_god_icon"),
                i18n(vikings ? "deploy_valkyrie_tip" : "deploy_jaguar_spirit_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_MINOR_GOD, List.of(race_icons.unitStatusIcon(), diamond_weapon,
                                gold_icon, extended_icons.getRareStatus(1)), 2, extended_icons),
                GameAction.TRAIN_MINOR_GOD,
                GameAction.TRAIN_MINOR_GOD_DEC, null, null);
        army_major_god_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "major_god_icon"),
                i18n(vikings ? "deploy_thunder_lord_tip" : "deploy_great_tiki_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_MAJOR_GOD, List.of(race_icons.unitStatusIcon(), diamond_weapon,
                                diamond_weapon, gold_icon, extended_icons.getRareStatus(1), herb_or_coal_icon), 3,
                        extended_icons),
                GameAction.TRAIN_MAJOR_GOD,
                GameAction.TRAIN_MAJOR_GOD_DEC, null, null);
        // the elites: a weapon and an offering; few at a time (needs a War Totem / Rune Stone)
        IconQuad crystal_icon = extended_icons.getRareStatus(1);
        army_elite_buttons[0] = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "elite1_icon"),
                i18n(vikings ? "deploy_jarl_tip" : "deploy_eagle_knight_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_ELITE_1, List.of(race_icons.unitStatusIcon(),
                                race_icons.weaponIronStatusIcon(), gold_icon, crystal_icon, herb_or_coal_icon), 2,
                        extended_icons),
                GameAction.TRAIN_ELITE_1,
                GameAction.TRAIN_ELITE_1_DEC, null, null);
        army_elite_buttons[1] = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "elite2_icon"),
                i18n(vikings ? "deploy_huntress_tip" : "deploy_hawk_eye_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_ELITE_2, List.of(race_icons.unitStatusIcon(),
                                race_icons.weaponIronStatusIcon(), gold_icon, crystal_icon), 2, extended_icons),
                GameAction.TRAIN_ELITE_2,
                GameAction.TRAIN_ELITE_2_DEC, null, null);
        army_elite_buttons[2] = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "elite3_icon"),
                i18n(vikings ? "deploy_horn_bearer_tip" : "deploy_war_drummer_tip"), tribeCost(viewer.getLocalPlayer(),
                        Race.UNIT_ELITE_3, List.of(race_icons.unitStatusIcon(),
                                race_icons.weaponRockStatusIcon(), gold_icon, crystal_icon, herb_or_coal_icon), 2,
                        extended_icons),
                GameAction.TRAIN_ELITE_3,
                GameAction.TRAIN_ELITE_3_DEC, null, null);
        army_spinner_button = new DeploySpinner(viewer, player_interface, extended_icons.get(race, "spinner_icon"),
                i18n(vikings ? "deploy_whirlwind_tip" : "deploy_feather_whirler_tip"), List.of(
                        race_icons.unitStatusIcon(),
                        race_icons.weaponRubberStatusIcon(), race_icons.weaponRubberStatusIcon()),
                GameAction.TRAIN_SPINNER,
                GameAction.TRAIN_SPINNER_DEC, null, null);
        if (extended) {
            army_group.addChild(army_spinner_button);
            for (DeploySpinner e : army_elite_buttons)
                army_group.addChild(e);
            // (the gods are called up at the race hall now: god_buttons)
            army_group.addChild(army_crystal_button);
            army_group.addChild(army_diamond_button);
            army_group.addChild(army_unique3_button);
            army_group.addChild(army_unique1_button);
            army_group.addChild(army_unique2_button);
            army_group.addChild(army_champion_button);
            army_group.addChild(army_scout_button);
            army_group.addChild(army_shaman_button);
            army_group.addChild(army_slinger_button);
            army_group.addChild(army_melee_light_button);
            army_group.addChild(army_melee_heavy_button);
        }

        army_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        army_back_button.addMouseClickListener(this::cancelSubMenu);
        army_group.addChild(army_back_button);
        army_peon_button.place();
        army_warrior_rock_button.place(army_peon_button, Placement.BOTTOM_MID);
        army_warrior_iron_button.place(army_warrior_rock_button, Placement.BOTTOM_MID);
        army_warrior_rubber_button.place(army_warrior_iron_button, Placement.BOTTOM_MID);
        army_back_button.place(army_warrior_rubber_button, Placement.BOTTOM_MID);
        if (extended) { // a second column, left of the classic rows
            army_champion_button.place(army_peon_button, Placement.LEFT_MID, 5);
            army_scout_button.place(army_champion_button, Placement.BOTTOM_MID);
            army_shaman_button.place(army_scout_button, Placement.BOTTOM_MID);
            army_slinger_button.place(army_shaman_button, Placement.BOTTOM_MID);
            army_melee_light_button.place(army_slinger_button, Placement.BOTTOM_MID);
            army_melee_heavy_button.place(army_melee_light_button, Placement.BOTTOM_MID);
            army_unique1_button.place(army_champion_button, Placement.LEFT_MID, 5); // a third column
            army_unique2_button.place(army_unique1_button, Placement.BOTTOM_MID);
            army_unique3_button.place(army_unique2_button, Placement.BOTTOM_MID);
            army_crystal_button.place(army_unique3_button, Placement.BOTTOM_MID);
            army_diamond_button.place(army_crystal_button, Placement.BOTTOM_MID);
            army_elite_buttons[0].place(army_unique1_button, Placement.LEFT_MID, 5); // a fourth column
            army_elite_buttons[1].place(army_elite_buttons[0], Placement.BOTTOM_MID);
            army_elite_buttons[2].place(army_elite_buttons[1], Placement.BOTTOM_MID);
            army_spinner_button.place(army_elite_buttons[2], Placement.BOTTOM_MID);
        }
        army_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        ship_army_peon_button = new DeploySpinner(viewer, player_interface, race_icons.peonIcon(), i18n(
                "deploy_peon_tip"),
                List.of(race_icons.unitStatusIcon()), GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC, null, null);
        ship_army_group.addChild(ship_army_peon_button);
        ship_army_warrior_rock_button = new DeploySpinner(viewer, player_interface, race_icons.warriorRockIcon(), i18n(
                "deploy_rock_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponRockStatusIcon()), GameAction.RES_ROCK,
                GameAction.RES_ROCK_DEC, null, null);
        ship_army_group.addChild(ship_army_warrior_rock_button);

        ship_army_warrior_iron_button = new DeploySpinner(viewer, player_interface, race_icons.warriorIronIcon(), i18n(
                "deploy_iron_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponIronStatusIcon()), GameAction.RES_IRON,
                GameAction.RES_IRON_DEC, null, null);
        ship_army_group.addChild(ship_army_warrior_iron_button);

        ship_army_warrior_rubber_button = new DeploySpinner(viewer, player_interface, race_icons.warriorRubberIcon(),
                i18n("deploy_chicken_tip"),
                List.of(race_icons.unitStatusIcon(), race_icons.weaponRubberStatusIcon()), GameAction.RES_CHICKEN,
                GameAction.RES_CHICKEN_DEC, null, null);
        ship_army_group.addChild(ship_army_warrior_rubber_button);

        ship_army_chieftain_button = new NonFocusIconButton(race_icons.chieftainIcon(), GameAction.DEPLOY_CHIEFTAIN,
                () -> i18n("deploy_chieftain_tip"));
        ship_army_chieftain_button.setIconDisabler(() -> !current_building.canBuildChieftain());
        ship_army_chieftain_button.addMouseClickListener(this::deployChieftainFromShip);
        ship_army_group.addChild(ship_army_chieftain_button);

        ship_army_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        ship_army_back_button.addMouseClickListener(this::cancelSubMenu);
        ship_army_group.addChild(ship_army_back_button);
        ship_army_peon_button.place();
        ship_army_warrior_rock_button.place(ship_army_peon_button, Placement.BOTTOM_MID);
        ship_army_warrior_iron_button.place(ship_army_warrior_rock_button, Placement.BOTTOM_MID);
        ship_army_warrior_rubber_button.place(ship_army_warrior_iron_button, Placement.BOTTOM_MID);
        ship_army_chieftain_button.place(ship_army_warrior_rubber_button, Placement.BOTTOM_MID);
        ship_army_back_button.place(ship_army_chieftain_button, Placement.BOTTOM_MID);
        ship_army_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        transport_tree_button = new DeploySpinner(viewer, player_interface, icons.getTreeIcon(), i18n(
                "transport_tree_tip"),
                List.of(race_icons.unitStatusIcon(), icons.getTreeStatusIcon()), GameAction.RES_TREE,
                GameAction.RES_TREE_DEC, null, null);
        transport_group.addChild(transport_tree_button);
        transport_rock_button = new DeploySpinner(viewer, player_interface, icons.getRockIcon(), i18n(
                "transport_rock_tip"),
                List.of(race_icons.unitStatusIcon(), icons.getRockStatusIcon()), GameAction.RES_ROCK,
                GameAction.RES_ROCK_DEC, null, null);
        transport_group.addChild(transport_rock_button);
        transport_iron_button = new DeploySpinner(viewer, player_interface, icons.getIronIcon(), i18n(
                "transport_iron_tip"),
                List.of(race_icons.unitStatusIcon(), icons.getIronStatusIcon()), GameAction.RES_IRON,
                GameAction.RES_IRON_DEC, null, null);
        transport_group.addChild(transport_iron_button);
        transport_rubber_button = new DeploySpinner(viewer, player_interface, icons.getRubberIcon(), i18n(
                "transport_chicken_tip"),
                List.of(race_icons.unitStatusIcon(), icons.getRubberStatusIcon()), GameAction.RES_CHICKEN,
                GameAction.RES_CHICKEN_DEC, null, null);
        transport_group.addChild(transport_rubber_button);
        transport_back_button = new NonFocusIconButton(skin.getBackButton(), GameAction.GAMEPLAY_BACK,
                () -> i18n("back_tip", getBinding(GameAction.GAMEPLAY_BACK)));
        transport_back_button.addMouseClickListener(this::cancelSubMenu);
        transport_group.addChild(transport_back_button);
        transport_tree_button.place();
        transport_rock_button.place(transport_tree_button, Placement.BOTTOM_MID);
        transport_iron_button.place(transport_rock_button, Placement.BOTTOM_MID);
        transport_rubber_button.place(transport_iron_button, Placement.BOTTOM_MID);
        transport_back_button.place(transport_rubber_button, Placement.BOTTOM_MID);
        transport_group.compileCanvas(GROUP_LEFT_OFFSET, GROUP_BOTTOM_OFFSET, GROUP_RIGHT_OFFSET, GROUP_TOP_OFFSET);

        setCanFocus(!read_only);
        displayChangedNotify(width, height);
    }

    @Override
    public void doAdd() {
        super.doAdd();
        viewer.getAnimationManagerLocal().registerAnimation(this);
        GUIRoot root = getParentGUIRoot();
        if (root != null) {
            displayChangedNotify(root.getWidth(), root.getHeight());
        }
    }

    @Override
    protected void doRemove() {
        super.doRemove();
        viewer.getAnimationManagerLocal().removeAnimation(this);
    }

    @Override
    public void animate(float t) {
        Building new_building = selection.getCurrentSelection().getBuilding();
        boolean different_building = new_building != current_building;
        current_building = new_building;
        viewer.getRenderer().setSelectedBuilding(new_building);

        Unit new_chieftain = selection.getCurrentSelection().getChieftain();
        boolean different_chieftain = new_chieftain != current_chieftain;
        current_chieftain = new_chieftain;

        int current_num_units = selection.getCurrentSelection().getNumUnits();
        int current_num_peons = selection.getCurrentSelection().getNumBuilders();

        boolean new_quarters = current_building != null && current_building.getAbilities().hasAbilities(
                Abilities.REPRODUCE);
        boolean new_armory = current_building != null && current_building.getAbilities().hasAbilities(
                Abilities.BUILD_ARMIES);
        boolean new_ship = current_building != null && current_building.getAbilities().hasAbilities(Abilities.SAIL);
        boolean new_unit = current_num_units > 0;
        boolean new_peon = current_num_peons > 0;
        boolean new_tower = current_building != null && current_building.getAbilities().hasAbilities(Abilities.ATTACK);
        int template_id = current_building != null
                && current_building.getRenderLevel() == Building.BuildState.BUILT ? current_building.getTemplate().getTemplateID() : -1;
        boolean new_shrine = extended && template_id == Race.BUILDING_SHRINE;
        boolean new_palisade = extended && template_id == Race.BUILDING_PALISADE;
        boolean new_hall = extended && template_id == Race.BUILDING_HALL;
        boolean new_tiered = extended && template_id >= 0 && current_building.getOwner() == viewer.getLocalPlayer()
                && current_building.getDeployContainer(DeployType.UPGRADE_STONE) != null;
        boolean new_magic1 = player.canDoMagic(0);
        boolean new_magic2 = player.canDoMagic(1);
        update = update || different_building || different_chieftain || new_quarters != current_quarters
                || new_armory != current_armory || new_ship != current_ship || new_unit != current_unit
                || new_peon != current_peon || new_tower != current_tower
                || new_shrine != current_shrine || new_palisade != current_palisade
                || new_hall != current_hall || new_tiered != current_tiered
                || (extended && (template_id == Race.BUILDING_FORGE) != current_forge)
                || (extended && (template_id == Race.BUILDING_TOTEM) != current_totem)
                || (extended && (template_id == Race.BUILDING_DOCK) != current_dock)
                || (extended && (template_id == Race.BUILDING_MARKET) != current_market)
                || new_magic1 != current_magic1 || new_magic2 != current_magic2;
        if (update) {
            current_quarters = new_quarters;
            current_armory = new_armory;
            current_ship = new_ship;
            current_tower = new_tower;
            current_unit = new_unit;
            current_peon = new_peon;
            current_shrine = new_shrine;
            current_palisade = new_palisade;
            current_hall = new_hall;
            current_forge = extended && template_id == Race.BUILDING_FORGE;
            current_totem = extended && template_id == Race.BUILDING_TOTEM;
            current_dock = extended && template_id == Race.BUILDING_DOCK;
            current_market = extended && template_id == Race.BUILDING_MARKET
                    && current_building.getOwner() == viewer.getLocalPlayer();
            current_tiered = new_tiered;
            current_magic1 = new_magic1;
            current_magic2 = new_magic2;
            update = false;

            removeGroups();

            if (current_unit) {
                addChild(unit_group);
            }
            if (current_peon) {
                addChild(peon_group);
            }
            if (current_chieftain != null) {
                addChild(chieftain_group);
                updateGroups();
                // A converted chieftain casts using its OWN original race's spells rather than the
                // recipient player's (see Unit.getMagicRaceOverride()/doMagic()) - previously the
                // icons/tooltips on these buttons were fixed to the player's own race regardless,
                // so a converted chief's magic worked correctly but the UI showed the wrong spells
                // entirely (wrong icon, wrong tooltip, and a real risk of the player expecting one
                // spell and getting another). Button ENABLEMENT (canDoMagic, gated by the
                // recipient's own campaign progress) is intentionally unaffected - only which
                // icons/tooltips are displayed changes here.
                RaceIcons chieftain_icons = current_chieftain.getMagicRaceOverride() >= 0 ? viewer.getWorld().getRacesResources().getRace(
                        current_chieftain.getMagicRaceOverride()).getIcons() : player.getRace().getIcons();
                if (player.canDoMagic(0)) {
                    magic1_button.setUnit(current_chieftain);
                    magic1_button.setIcon(chieftain_icons.magic1Icon());
                    magic1_button.setIconDisabler(() -> !current_chieftain.canDoMagic(0));
                    chieftain_group.addChild(magic1_button);
                } else
                    magic1_button.remove();
                if (player.canDoMagic(1)) {
                    magic2_button.setUnit(current_chieftain);
                    magic2_button.setIcon(chieftain_icons.magic2Icon());
                    magic2_button.setIconDisabler(() -> !current_chieftain.canDoMagic(1));
                    chieftain_group.addChild(magic2_button);
                } else
                    magic2_button.remove();
                if (player.canDoMagic(2)) {
                    magic3_button.setUnit(current_chieftain);
                    magic3_button.setIcon(chieftain_icons.magic3Icon());
                    magic3_button.setIconDisabler(() -> !current_chieftain.canDoMagic(2));
                    chieftain_group.addChild(magic3_button);
                } else
                    magic3_button.remove();
                if (extended) { // War Cry / Spirit Dance and Berserk / Ancestor Shield
                    Race magic_race = current_chieftain.getMagicRaceOverride() >= 0 ? viewer.getWorld().getRacesResources().getRace(
                            current_chieftain.getMagicRaceOverride()) : player.getRace();
                    RechargeButton[] extra = {magic4_button, magic5_button, magic6_button}; // + Healing Rain / Fire Storm
                    for (int i = 0; i < extra.length; i++) {
                        int index = RacesResources.INDEX_MAGIC_RALLY + i;
                        RechargeButton b = extra[i];
                        if (player.canDoMagic(index)) {
                            b.setUnit(current_chieftain);
                            b.setIcon(ExtendedIcons.getIcons().get(magic_race, "magic" + (index + 1) + "_icon"));
                            b.setIconDisabler(() -> !current_chieftain.canDoMagic(index));
                            chieftain_group.addChild(b);
                        } else
                            b.remove();
                    }
                }
            }
            if (current_tower) {
                addChild(tower_group);
                tower_attack_button.setIconDisabler(() -> current_building == null
                        || !current_building.getAbilities().hasAbilities(Abilities.ATTACK));
                tower_exit_button.setIconDisabler(() -> current_building == null || !current_building.canExitTower());
                research_buttons[ResearchContainer.TOWER_RANGE].setBuilding(current_building);
                research_buttons[ResearchContainer.TOWER_ARMOR].setBuilding(current_building);
                research_buttons[ResearchContainer.VOLLEY].setBuilding(current_building);
            }
            if (current_shrine) {
                addChild(shrine_group);
                research_buttons[ResearchContainer.BLESSING].setBuilding(current_building);
                research_buttons[ResearchContainer.LORE].setBuilding(current_building);
                research_buttons[ResearchContainer.ARCANE_POWER].setBuilding(current_building);
                research_buttons[ResearchContainer.COURAGE_MASTERY].setBuilding(current_building);
            }
            if (current_palisade) {
                addChild(palisade_group);
                research_buttons[ResearchContainer.WALLS].setBuilding(current_building);
                research_buttons[ResearchContainer.STAKES].setBuilding(current_building);
                research_buttons[ResearchContainer.WALL_LIMIT].setBuilding(current_building);
                research_buttons[ResearchContainer.FAR_SIGHT].setBuilding(current_building);
            }
            if (current_hall) {
                addChild(hall_group);
                research_buttons[ResearchContainer.RACE_1].setBuilding(current_building);
                research_buttons[ResearchContainer.RACE_2].setBuilding(current_building);
                research_buttons[ResearchContainer.FOCUS].setBuilding(current_building);
                research_buttons[ResearchContainer.PROSPECTING].setBuilding(current_building);
                research_buttons[ResearchContainer.ELITE_RANKS].setBuilding(current_building);
                research_buttons[ResearchContainer.ELITE_TRAINING].setBuilding(current_building);
                for (GodButton g : god_buttons)
                    g.setBuilding(current_building);
            }
            if (current_dock) {
                addChild(dock_group);
                build_ship_button.setBuilding(current_building);
                research_buttons[ResearchContainer.SHIP_OARS].setBuilding(current_building);
                research_buttons[ResearchContainer.SHIP_HULL].setBuilding(current_building);
                research_buttons[ResearchContainer.FLEET].setBuilding(current_building);
                research_buttons[ResearchContainer.CARGO].setBuilding(current_building);
                research_buttons[ResearchContainer.BRIDGES].setBuilding(current_building);
            }
            if (current_market) {
                addChild(market_group);
                for (MarketSpinner m : market_buttons)
                    m.setBuilding(current_building);
            }
            if (current_totem) {
                addChild(totem_group);
                for (int u = ResearchContainer.RUNE_REACH; u <= ResearchContainer.RUNE_WARD; u++)
                    research_buttons[u].setBuilding(current_building);
            }
            if (current_forge) {
                addChild(forge_group);
                for (int u = ResearchContainer.CRYSTAL_CRAFT; u <= ResearchContainer.DIAMOND_EDGE; u++)
                    research_buttons[u].setBuilding(current_building);
            }
            if (current_tiered) {
                addChild(tier_group);
                for (TierButton b : tier_buttons)
                    b.setBuilding(current_building);
            }
            if (current_quarters) {
                addChild(quarters_status_group);
                addChild(quarters_group);
                SupplyCounter unit_counter = new SupplyCounter(current_building, Unit.class);
                quarters_unit_status.setCounter(unit_counter);
                quarters_unit_status.setUnitContainerBuilding(current_building);
                quarters_peon_button.setContainers(current_building, DeployType.PEON, null);
                quarters_peon_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
                quarters_chieftain_button.setIconDisabler(() -> current_building != null
                        && !current_building.canBuildChieftain() && !current_building.canStopChieftain());
                quarters_chieftain_button.setBuilding(current_building);
                research_buttons[ResearchContainer.GROWTH].setBuilding(current_building);
                research_buttons[ResearchContainer.STURDY].setBuilding(current_building);
                research_buttons[ResearchContainer.BASKETS].setBuilding(current_building);
                research_buttons[ResearchContainer.VIGOR].setBuilding(current_building);
                research_buttons[ResearchContainer.BUILDINGS].setBuilding(current_building);
                research_buttons[ResearchContainer.GREAT_TRIBE].setBuilding(current_building);
            }
            if (current_armory) {
                addChild(status_group);
                addChild(armory_group);
                if (extended)
                    for (DeploySpinner b : harvest_rare_buttons)
                        if (b.getParent() == null)
                            harvest_group.addChild(b);
                if (player.canUseRubber()) {
                    build_group.addChild(build_weapon_rubber_button);
                    army_group.addChild(army_warrior_rubber_button);
                } else {
                    build_weapon_rubber_button.remove();
                    army_warrior_rubber_button.remove();
                }
                updateCounters();
            }
            if (current_ship) {
                addChild(status_group);
                addChild(ship_group);
                for (DeploySpinner b : harvest_rare_buttons) // ships don't take them
                    b.remove();
                if (player.canUseRubber()) {
                    ship_army_group.addChild(ship_army_warrior_rubber_button);
                } else {
                    ship_army_warrior_rubber_button.remove();
                }
                updateCounters();
            }
            updateGroups();
        }
        updateButtons();
    }

    private void updateButtons() {
        if (current_building != null && current_building.getAbilities().hasAbilities(Abilities.ATTACK)) {
            tower_attack_button.doUpdate();
            tower_exit_button.doUpdate();
            research_buttons[ResearchContainer.TOWER_RANGE].doUpdate();
            research_buttons[ResearchContainer.TOWER_ARMOR].doUpdate();
            research_buttons[ResearchContainer.VOLLEY].doUpdate();
        } else if (current_building != null && current_building.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
            unit_status.doUpdate();
            weapon_rock_status.doUpdate();
            weapon_iron_status.doUpdate();
            weapon_rubber_status.doUpdate();
            tree_status.doUpdate();
            rock_status.doUpdate();
            iron_status.doUpdate();
            rubber_status.doUpdate();

            harvest_button.doUpdate();
            build_button.doUpdate();
            army_button.doUpdate();

            harvest_tree_button.doUpdate();
            harvest_rock_button.doUpdate();
            harvest_iron_button.doUpdate();
            harvest_rubber_button.doUpdate();
            build_weapon_rock_button.doUpdate();
            build_weapon_iron_button.doUpdate();
            build_weapon_rubber_button.doUpdate();
            army_warrior_rubber_button.doUpdate();
            army_warrior_iron_button.doUpdate();
            army_warrior_rock_button.doUpdate();
            army_peon_button.doUpdate();
            transport_tree_button.doUpdate();
            transport_rock_button.doUpdate();
            transport_iron_button.doUpdate();
            transport_rubber_button.doUpdate();
            if (extended) {
                research_button.doUpdate();
                for (int u : ARMORY_RESEARCH)
                    research_buttons[u].doUpdate();
                army_champion_button.doUpdate();
                army_scout_button.doUpdate();
                army_shaman_button.doUpdate();
                army_slinger_button.doUpdate();
                army_melee_light_button.doUpdate();
                army_melee_heavy_button.doUpdate();
                army_unique1_button.doUpdate();
                army_unique2_button.doUpdate();
                army_unique3_button.doUpdate();
                army_crystal_button.doUpdate();
                army_diamond_button.doUpdate();
                for (DeploySpinner e : army_elite_buttons)
                    e.doUpdate();
                army_spinner_button.doUpdate();
                for (CraftSpinner c : craft_buttons)
                    c.doUpdate();
                for (StatusIcon a : arsenal_status)
                    a.doUpdate();
                for (int i = 0; i < rare_status.length; i++) {
                    rare_status[i].doUpdate();
                    harvest_rare_buttons[i].doUpdate();
                }
            }
        } else if (current_building != null && current_building.getAbilities().hasAbilities(Abilities.REPRODUCE)) {
            quarters_unit_status.doUpdate();

            quarters_peon_button.doUpdate();
            quarters_chieftain_button.doUpdate();
            research_buttons[ResearchContainer.GROWTH].doUpdate();
            research_buttons[ResearchContainer.STURDY].doUpdate();
            research_buttons[ResearchContainer.BASKETS].doUpdate();
            research_buttons[ResearchContainer.VIGOR].doUpdate();
            research_buttons[ResearchContainer.BUILDINGS].doUpdate();
            research_buttons[ResearchContainer.GREAT_TRIBE].doUpdate();
        } else if (current_dock) {
            build_ship_button.doUpdate();
            research_buttons[ResearchContainer.SHIP_OARS].doUpdate();
            research_buttons[ResearchContainer.SHIP_HULL].doUpdate();
            research_buttons[ResearchContainer.FLEET].doUpdate();
            research_buttons[ResearchContainer.CARGO].doUpdate();
            research_buttons[ResearchContainer.BRIDGES].doUpdate();
        } else if (current_market) {
            for (MarketSpinner m : market_buttons)
                m.doUpdate();
        } else if (current_forge) {
            for (int u = ResearchContainer.CRYSTAL_CRAFT; u <= ResearchContainer.DIAMOND_EDGE; u++)
                research_buttons[u].doUpdate();
        } else if (current_totem) {
            for (int u = ResearchContainer.RUNE_REACH; u <= ResearchContainer.RUNE_WARD; u++)
                research_buttons[u].doUpdate();
        } else if (current_shrine || current_palisade || current_hall) {
            research_buttons[ResearchContainer.BLESSING].doUpdate();
            research_buttons[ResearchContainer.LORE].doUpdate();
            research_buttons[ResearchContainer.ARCANE_POWER].doUpdate();
            research_buttons[ResearchContainer.COURAGE_MASTERY].doUpdate();
            research_buttons[ResearchContainer.WALLS].doUpdate();
            research_buttons[ResearchContainer.RACE_1].doUpdate();
            research_buttons[ResearchContainer.RACE_2].doUpdate();
            research_buttons[ResearchContainer.STAKES].doUpdate();
            research_buttons[ResearchContainer.FOCUS].doUpdate();
            research_buttons[ResearchContainer.PROSPECTING].doUpdate();
            research_buttons[ResearchContainer.ELITE_RANKS].doUpdate();
            research_buttons[ResearchContainer.ELITE_TRAINING].doUpdate();
        } else if (current_building != null
                && current_building.getAbilities().hasAbilities(Abilities.SAIL)) {
                    unit_status.doUpdate();
                    weapon_rock_status.doUpdate();
                    weapon_iron_status.doUpdate();
                    weapon_rubber_status.doUpdate();
                    tree_status.doUpdate();
                    rock_status.doUpdate();
                    iron_status.doUpdate();
                    rubber_status.doUpdate();

                    ship_harvest_button.doUpdate();
                    ship_army_button.doUpdate();
                    ship_sail_button.doUpdate();

                    harvest_tree_button.doUpdate();
                    harvest_rock_button.doUpdate();
                    harvest_iron_button.doUpdate();
                    harvest_rubber_button.doUpdate();
                    ship_army_warrior_rubber_button.doUpdate();
                    ship_army_warrior_iron_button.doUpdate();
                    ship_army_warrior_rock_button.doUpdate();
                    ship_army_peon_button.doUpdate();
                    ship_army_chieftain_button.doUpdate();
                    transport_tree_button.doUpdate();
                    transport_rock_button.doUpdate();
                    transport_iron_button.doUpdate();
                    transport_rubber_button.doUpdate();
                } else if (current_peon) {
                    quarters_button.doUpdate();
                    armory_button.doUpdate();
                    tower_button.doUpdate();
                    if (viewer.getWorld().isShipsEnabled()) {
                        ship_button.doUpdate();
                    }
                    palisade_button.doUpdate();
                    shrine_button.doUpdate();
                    hall_button.doUpdate();
                }
        if (current_unit) {
            move_button.doUpdate();
            attack_button.doUpdate();
            gather_repair_button.doUpdate();
        }
        if (current_chieftain != null) {
            magic1_button.doUpdate();
            magic2_button.doUpdate();
            magic3_button.doUpdate();
            if (extended) {
                magic4_button.doUpdate();
                magic5_button.doUpdate();
                magic6_button.doUpdate();
            }
        }
        refreshShown(this); // whatever else is shown: the armory's tiers, the hall's gods, later upgrades ...
    }

    private static void refreshShown(@NonNull Renderable of) {
        for (Renderable c = of.getFirstChild(); c != null; c = (Renderable) c.getNext()) {
            switch (c) {
                case IconSpinner spinner -> spinner.doUpdate();
                case NonFocusIconButton button -> button.doUpdate();
                case Group group -> refreshShown(group);
                default -> {
                }
            }
        }
    }

    private void removeGroups() {
        unit_group.remove();
        peon_group.remove();
        chieftain_group.remove();
        tower_group.remove();
        quarters_status_group.remove();
        quarters_group.remove();
        status_group.remove();
        armory_group.remove();
        ship_group.remove();
        harvest_group.remove();
        build_group.remove();
        army_group.remove();
        ship_army_group.remove();
        transport_group.remove();
        research_group.remove();
        shrine_group.remove();
        palisade_group.remove();
        hall_group.remove();
        forge_group.remove();
        totem_group.remove();
        dock_group.remove();
        market_group.remove();
        tier_group.remove();
        current_submenu = null;
    }

    /** Rebinds the spinners to the current building; a read-only copy has no clicks of its own to keep them in step. */
    public void refreshCounters() {
        if (read_only && getSubmenu() != SUBMENU_NONE && (current_armory || current_ship)
                && current_building != null && !current_building.isDead())
            updateCounters();
    }

    private void updateCounters() {
        assert current_building != null : "Building is null";
        SupplyCounter unit_counter = new SupplyCounter(current_building, Unit.class);
        unit_status.setCounter(unit_counter);
        SupplyCounter weapon_rock_counter = new SupplyCounter(current_building, RockAxeWeapon.class);
        weapon_rock_status.setCounter(weapon_rock_counter);
        SupplyCounter weapon_iron_counter = new SupplyCounter(current_building, IronAxeWeapon.class);
        weapon_iron_status.setCounter(weapon_iron_counter);
        SupplyCounter weapon_rubber_counter = new SupplyCounter(current_building, RubberAxeWeapon.class);
        weapon_rubber_status.setCounter(weapon_rubber_counter);
        SupplyCounter tree_counter = new SupplyCounter(current_building, TreeSupply.class);
        tree_status.setCounter(tree_counter);
        SupplyCounter rock_counter = new SupplyCounter(current_building, RockSupply.class);
        rock_status.setCounter(rock_counter);
        SupplyCounter iron_counter = new SupplyCounter(current_building, IronSupply.class);
        iron_status.setCounter(iron_counter);
        SupplyCounter rubber_counter = new SupplyCounter(current_building, RubberSupply.class);
        rubber_status.setCounter(rubber_counter);
        if (extended && current_building.getDeployContainer(DeployType.PEON_HARVEST_GOLD) != null) {
            for (int i = 0; i < rare_status.length; i++) {
                rare_status[i].setCounter(new SupplyCounter(current_building,
                        com.oddlabs.tt.model.ExtendedResources.RARE[i]));
                harvest_rare_buttons[i].setContainers(current_building, RARE_HARVEST[i], null);
                harvest_rare_buttons[i].setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
            }
        }

        harvest_tree_button.setContainers(current_building, DeployType.PEON_HARVEST_TREE, null);
        harvest_tree_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
        harvest_rock_button.setContainers(current_building, DeployType.PEON_HARVEST_ROCK, null);
        harvest_rock_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
        harvest_iron_button.setContainers(current_building, DeployType.PEON_HARVEST_IRON, null);
        harvest_iron_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
        harvest_rubber_button.setContainers(current_building, DeployType.PEON_HARVEST_RUBBER, null);
        harvest_rubber_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);

        build_weapon_rock_button.setBuildSupplyContainer(current_building, RockAxeWeapon.class);
        build_weapon_iron_button.setBuildSupplyContainer(current_building, IronAxeWeapon.class);
        build_weapon_rubber_button.setBuildSupplyContainer(current_building, RubberAxeWeapon.class);

        army_peon_button.setContainers(current_building, DeployType.PEON, null);
        army_peon_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
        army_warrior_rock_button.setContainers(current_building, DeployType.ROCK_WARRIOR, RockAxeWeapon.class);
        army_warrior_rock_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
        army_warrior_iron_button.setContainers(current_building, DeployType.IRON_WARRIOR, IronAxeWeapon.class);
        army_warrior_iron_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_iron_counter));
        army_warrior_rubber_button.setContainers(current_building, DeployType.RUBBER_WARRIOR, RubberAxeWeapon.class);
        army_warrior_rubber_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rubber_counter));

        ship_army_peon_button.setContainers(current_building, DeployType.PEON, null);
        ship_army_peon_button.setIconDisabler(() -> unit_counter.getNumSupplies() == 0);
        ship_army_warrior_rock_button.setContainers(current_building, DeployType.ROCK_WARRIOR, RockAxeWeapon.class);
        ship_army_warrior_rock_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
        ship_army_warrior_iron_button.setContainers(current_building, DeployType.IRON_WARRIOR, IronAxeWeapon.class);
        ship_army_warrior_iron_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_iron_counter));
        ship_army_warrior_rubber_button.setContainers(current_building, DeployType.RUBBER_WARRIOR,
                RubberAxeWeapon.class);
        ship_army_warrior_rubber_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rubber_counter));

        transport_tree_button.setContainers(current_building, DeployType.PEON_TRANSPORT_TREE, TreeSupply.class);
        transport_tree_button.setIconDisabler(() -> suppliesEmpty(unit_counter, tree_counter));
        transport_rock_button.setContainers(current_building, DeployType.PEON_TRANSPORT_ROCK, RockSupply.class);
        transport_rock_button.setIconDisabler(() -> suppliesEmpty(unit_counter, rock_counter));
        transport_iron_button.setContainers(current_building, DeployType.PEON_TRANSPORT_IRON, IronSupply.class);
        transport_iron_button.setIconDisabler(() -> suppliesEmpty(unit_counter, iron_counter));
        transport_rubber_button.setContainers(current_building, DeployType.PEON_TRANSPORT_RUBBER, RubberSupply.class);
        transport_rubber_button.setIconDisabler(() -> suppliesEmpty(unit_counter, rubber_counter));
        if (extended && current_building instanceof Ship crewed && crewed.getShipHR() != null) {
            // the New Tides warriors aboard: the same buttons let them ashore
            DeploySpinner[] kinds = {army_champion_button, army_scout_button, army_shaman_button, army_slinger_button, army_melee_light_button, army_melee_heavy_button, army_unique1_button, army_unique2_button, army_unique3_button, army_crystal_button, army_diamond_button, army_elite_buttons[0], army_elite_buttons[1], army_elite_buttons[2], army_spinner_button};
            for (int k = 0; k < kinds.length; k++) {
                if (crewed.getDeployContainer(CrewDeployContainer.TYPES[k]) instanceof CrewDeployContainer aboard) {
                    kinds[k].setContainers(crewed, CrewDeployContainer.TYPES[k], null);
                    kinds[k].setIconDisabler(() -> crewed.isDead() || aboard.aboard() - aboard.getNumSupplies() <= 0);
                }
            }
            return;
        }

        if (extended && current_building.getDeployContainer(DeployType.CHAMPION) != null) {
            for (int u : ARMORY_RESEARCH)
                research_buttons[u].setBuilding(current_building);
            army_champion_button.setContainers(current_building, DeployType.CHAMPION, IronAxeWeapon.class);
            army_champion_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_iron_counter));
            army_scout_button.setContainers(current_building, DeployType.SCOUT, RockAxeWeapon.class);
            army_scout_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
            army_shaman_button.setContainers(current_building, DeployType.SHAMAN, RockAxeWeapon.class);
            army_shaman_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
            army_slinger_button.setContainers(current_building, DeployType.SLINGER, RockAxeWeapon.class);
            army_slinger_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
            if (current_building.getDeployContainer(DeployType.UNIQUE_1) instanceof RareDeployContainer u1
                    && current_building.getDeployContainer(DeployType.UNIQUE_2) instanceof RareDeployContainer u2) {
                SupplyCounter darts_counter = new SupplyCounter(current_building,
                        com.oddlabs.tt.model.weapon.DartWeapon.class);
                army_unique1_button.setContainers(current_building, DeployType.UNIQUE_1,
                        com.oddlabs.tt.model.weapon.DartWeapon.class);
                army_unique1_button.setIconDisabler(() -> lacking(u1, unit_counter, darts_counter));
                army_unique2_button.setContainers(current_building, DeployType.UNIQUE_2, IronAxeWeapon.class);
                army_unique2_button.setIconDisabler(() -> lacking(u2, unit_counter, weapon_iron_counter));
            }
            if (current_building.getDeployContainer(DeployType.CRYSTAL_WARRIOR) != null) {
                SupplyCounter[] arsenal = new SupplyCounter[ARSENAL.length];
                for (int i = 0; i < ARSENAL.length; i++) {
                    arsenal[i] = new SupplyCounter(current_building, ARSENAL[i]);
                    arsenal_status[i].setCounter(arsenal[i]);
                }
                for (CraftSpinner c : craft_buttons)
                    c.setBuilding(current_building);
                army_crystal_button.setContainers(current_building, DeployType.CRYSTAL_WARRIOR, ARSENAL[0]);
                army_crystal_button.setIconDisabler(() -> suppliesEmpty(unit_counter, arsenal[0]));
                if (current_building.getDeployContainer(DeployType.DIAMOND_GUARD) instanceof RareDeployContainer d
                        && current_building.getDeployContainer(DeployType.UNIQUE_3) instanceof RareDeployContainer u3) {
                    army_diamond_button.setContainers(current_building, DeployType.DIAMOND_GUARD, ARSENAL[1]);
                    army_diamond_button.setIconDisabler(() -> lacking(d, unit_counter, arsenal[1]));
                    boolean vik = com.oddlabs.tt.model.ExtendedCombat.isVikings(current_building.getOwner());
                    Class<?> u3_weapon = vik ? IronAxeWeapon.class : ARSENAL[2];
                    SupplyCounter u3_counter = vik ? weapon_iron_counter : arsenal[2];
                    army_unique3_button.setContainers(current_building, DeployType.UNIQUE_3, u3_weapon);
                    army_unique3_button.setIconDisabler(() -> lacking(u3, unit_counter, u3_counter));
                    { // the gods went to the race hall; the elites stay
                        DeployType[] elite_types = {DeployType.ELITE_1, DeployType.ELITE_2, DeployType.ELITE_3};
                        for (int k = 0; k < elite_types.length; k++) {
                            if (!(current_building.getDeployContainer(elite_types[k]) instanceof RareDeployContainer e))
                                continue;
                            Class<?> w = k == 2 ? RockAxeWeapon.class : IronAxeWeapon.class;
                            SupplyCounter wc = k == 2 ? weapon_rock_counter : weapon_iron_counter;
                            army_elite_buttons[k].setContainers(current_building, elite_types[k], w);
                            army_elite_buttons[k].setIconDisabler(() -> suppliesEmpty(unit_counter, wc)
                                    || !e.hallReady()
                                    || e.affordable() == 0 || e.room() == 0);
                        }
                    }
                }
            }
            if (current_building.getDeployContainer(DeployType.MELEE_LIGHT) != null) {
                army_melee_light_button.setContainers(current_building, DeployType.MELEE_LIGHT, RockAxeWeapon.class);
                army_melee_light_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rock_counter));
                army_melee_heavy_button.setContainers(current_building, DeployType.MELEE_HEAVY, IronAxeWeapon.class);
                army_melee_heavy_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_iron_counter));
            }
            if (current_building.getDeployContainer(DeployType.SPINNER) != null) { // two chicken weapons each
                army_spinner_button.setContainers(current_building, DeployType.SPINNER, RubberAxeWeapon.class);
                army_spinner_button.setIconDisabler(() -> suppliesEmpty(unit_counter, weapon_rubber_counter)
                        || weapon_rubber_counter.getNumSupplies() < 2);
            }
        }
    }

    private static final org.joml.Vector4fc PANEL_BODY = new org.joml.Vector4f(.05f, .07f, .1f, .6f);
    private static final org.joml.Vector4fc PANEL_EDGE = new org.joml.Vector4f(.42f, .5f, .6f, .55f);
    private static final org.joml.Vector4fc PANEL_ACCENT = new org.joml.Vector4f(.9f, .74f, .42f, .9f);

    /** Modern UI: a dark glass panel with a gold top edge behind each group of buttons. */
    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        if (!UiStyle.modern || !UiStyle.panels) // no grey bar behind the buttons unless asked for
            return;
        for (Renderable c = getFirstChild(); c != null; c = (Renderable) c.getNext()) {
            if (!(c instanceof Group g) || g.getWidth() <= 0 || g.getHeight() <= 0)
                continue;
            float x = g.getX() - 5, y = g.getY() - 5, w = g.getWidth() + 10, h = g.getHeight() + 10;
            renderer.drawColoredQuad(x, y, w, h, PANEL_BODY);
            renderer.drawColoredQuad(x, y, w, 1, PANEL_EDGE);
            renderer.drawColoredQuad(x, y, 1, h, PANEL_EDGE);
            renderer.drawColoredQuad(x + w - 1, y, 1, h, PANEL_EDGE);
            renderer.drawColoredQuad(x, y + h - 2, w, 2, PANEL_ACCENT);
        }
    }

    @Override
    public void displayChangedNotify(int width, int height) {
        setDim(width, height);
        updateGroups();
    }

    /** Whether a unit can't be trained now: no peon, weapons, hall, resources or room for it. */
    private static boolean lacking(@NonNull RareDeployContainer c, @NonNull SupplyCounter units,
            @NonNull SupplyCounter weapons) {
        return weapons.getNumSupplies() < c.getWeaponsPerUnit() || units.getNumSupplies() == 0 || !c.hallReady()
                || c.affordable() == 0 || c.room() == 0;
    }

    private void updateGroups() {
        int width = getWidth();
        int height = getHeight();
        unit_group.setPos(width - unit_group.getWidth(), height - unit_group.getHeight());
        peon_group.setPos(width - peon_group.getWidth(), unit_group.getY() - peon_group.getHeight());
        if (current_peon)
            chieftain_group.setPos(width - chieftain_group.getWidth(), peon_group.getY() - chieftain_group.getHeight());
        else
            chieftain_group.setPos(width - chieftain_group.getWidth(), unit_group.getY() - chieftain_group.getHeight());
        // workers, warriors and the chief selected together: what doesn't fit under the top of the window starts a new
        // column beside it
        int column = Math.max(unit_group.getWidth(), current_peon ? peon_group.getWidth() : 0);
        if (current_peon && peon_group.getY() < 0) {
            peon_group.setPos(width - unit_group.getWidth() - peon_group.getWidth(), height - peon_group.getHeight());
            column = unit_group.getWidth() + peon_group.getWidth();
            if (unit_group.getY() >= chieftain_group.getHeight())
                chieftain_group.setPos(width - chieftain_group.getWidth(),
                        unit_group.getY() - chieftain_group.getHeight());
        }
        if (chieftain_group.getY() < 0)
            chieftain_group.setPos(width - column - chieftain_group.getWidth(), height - chieftain_group.getHeight());
        tower_group.setPos(width - tower_group.getWidth(), height - tower_group.getHeight());
        quarters_status_group.setPos(width - quarters_status_group.getWidth(),
                height - quarters_status_group.getHeight());
        quarters_group.setPos(width - quarters_group.getWidth(),
                quarters_status_group.getY() - quarters_group.getHeight());
        status_group.setPos(width - status_group.getWidth(), height - status_group.getHeight());
        armory_group.setPos(width - armory_group.getWidth(), status_group.getY() - armory_group.getHeight());
        ship_group.setPos(width - ship_group.getWidth(), status_group.getY() - ship_group.getHeight());
        harvest_group.setPos(width - harvest_group.getWidth(), status_group.getY() - harvest_group.getHeight());
        build_group.setPos(width - build_group.getWidth(), status_group.getY() - build_group.getHeight());
        army_group.setPos(width - army_group.getWidth(), status_group.getY() - army_group.getHeight());
        ship_army_group.setPos(width - ship_army_group.getWidth(),
                status_group.getY() - ship_army_group.getHeight());
        transport_group.setPos(width - transport_group.getWidth(), status_group.getY() - transport_group.getHeight());
        research_group.setPos(width - research_group.getWidth(), status_group.getY() - research_group.getHeight());
        shrine_group.setPos(width - shrine_group.getWidth(), height - shrine_group.getHeight());
        palisade_group.setPos(width - palisade_group.getWidth(), height - palisade_group.getHeight());
        hall_group.setPos(width - hall_group.getWidth(), height - hall_group.getHeight());
        forge_group.setPos(width - forge_group.getWidth(), height - forge_group.getHeight());
        totem_group.setPos(width - totem_group.getWidth(), height - totem_group.getHeight());
        dock_group.setPos(width - dock_group.getWidth(), height - dock_group.getHeight());
        market_group.setPos(width - market_group.getWidth(), height - market_group.getHeight());
        int left = width; // the building tiers sit left of whatever the building shows
        for (Group g : new Group[]{tower_group, quarters_group, quarters_status_group, status_group, armory_group, shrine_group, palisade_group, hall_group, forge_group, totem_group, dock_group, market_group, harvest_group, build_group, army_group, transport_group, research_group})
            if (g.getParent() == this)
                left = Math.min(left, g.getX());
        tier_group.setPos(left - tier_group.getWidth() - 4, height - tier_group.getHeight());
    }

    @Override
    public void handleInput(@NonNull InputEvent event) {
        if (read_only)
            return;
        InputPhase phase = event.getPhase();
        boolean pressed = phase == InputPhase.PRESSED || phase == InputPhase.REPEAT;
        boolean released = phase == InputPhase.RELEASED;
        boolean repeat = phase == InputPhase.REPEAT;

        if (pressed) {
            if (!repeat) {
                // Re-ordered the submenu openers to come first in the chain, fixed Q not working inside submenus
                if (current_armory && canSwitchSubmenu(event) && event.consumeAction(GameAction.PROD_WEAPONS)) {
                    activate(event, build_button);
                } else if (current_armory && canSwitchSubmenu(event) && event.consumeAction(GameAction.PROD_ARMY)) {
                    activate(event, army_button);
                } else if (current_armory && canSwitchSubmenu(event) && event.consumeAction(
                        GameAction.PROD_TRANSPORT)) {
                            activate(event, transport_button);
                        } else if (current_armory && canSwitchSubmenu(event) && event.consumeAction(
                                GameAction.PROD_HARVEST)) {
                                    activate(event, harvest_button);
                                } else if (current_ship && canSwitchSubmenu(event) && event.consumeAction(
                                        GameAction.PROD_ARMY)) {
                                            activate(event, ship_army_button);
                                        } else if (current_ship && canSwitchSubmenu(event) && event.consumeAction(
                                                GameAction.PROD_TRANSPORT)) {
                                                    activate(event, ship_transport_button);
                                                } else if (current_ship && canSwitchSubmenu(event)
                                                        && event.consumeAction(
                                                                GameAction.PROD_HARVEST)) {
                                                                    activate(event, ship_harvest_button);
                                                                } else if (current_armory && extended
                                                                        && canSwitchSubmenu(event)
                                                                        && event.consumeAction(
                                                                                GameAction.PROD_RESEARCH)) {
                                                                                    activate(event, research_button);
                                                                                } else if (current_unit && current_peon
                                                                                        && extended
                                                                                        && event.consumeAction(
                                                                                                GameAction.UNIT_BUILD_PALISADE)) {
                                                                                                    activate(event,
                                                                                                            palisade_button);
                                                                                                } else if (current_unit
                                                                                                        && current_peon
                                                                                                        && extended
                                                                                                        && event.consumeAction(
                                                                                                                GameAction.UNIT_BUILD_SHRINE)) {
                                                                                                                    activate(
                                                                                                                            event,
                                                                                                                            shrine_button);
                                                                                                                } else
                                                                                                    if (current_chieftain != null
                                                                                                            && extended
                                                                                                            && event.consumeAction(
                                                                                                                    GameAction.MAGIC_4)) {
                                                                                                                        if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                RacesResources.INDEX_MAGIC_RALLY))
                                                                                                                            activate(
                                                                                                                                    event,
                                                                                                                                    magic4_button);
                                                                                                                    } else
                                                                                                        if (current_chieftain != null
                                                                                                                && extended
                                                                                                                && event.consumeAction(
                                                                                                                        GameAction.MAGIC_5)) {
                                                                                                                            if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                    RacesResources.INDEX_MAGIC_RALLY + 1))
                                                                                                                                activate(
                                                                                                                                        event,
                                                                                                                                        magic5_button);
                                                                                                                        } else
                                                                                                            if (current_chieftain != null
                                                                                                                    && extended
                                                                                                                    && event.consumeAction(
                                                                                                                            GameAction.MAGIC_6)) {
                                                                                                                                if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                        RacesResources.INDEX_MAGIC_ELEMENT))
                                                                                                                                    activate(
                                                                                                                                            event,
                                                                                                                                            magic6_button);
                                                                                                                            } else
                                                                                                                if (current_unit
                                                                                                                        && current_peon
                                                                                                                        && extended
                                                                                                                        && event.consumeAction(
                                                                                                                                GameAction.UNIT_BUILD_HALL)) {
                                                                                                                                    activate(
                                                                                                                                            event,
                                                                                                                                            hall_button);
                                                                                                                                }

                                                                                                                // === Normal Unit / Peon Actions ===
                                                                                                                else if ((current_unit
                                                                                                                        || current_ship)
                                                                                                                        && event.consumeAction(
                                                                                                                                GameAction.UNIT_MOVE)) {
                                                                                                                                    // The same binding sails a selected ship, mirroring the sail button in ship_group.
                                                                                                                                    if (current_unit) {
                                                                                                                                        activate(
                                                                                                                                                event,
                                                                                                                                                move_button);
                                                                                                                                    } else
                                                                                                                                        if (current_submenu == null) {
                                                                                                                                            activate(
                                                                                                                                                    event,
                                                                                                                                                    ship_sail_button);
                                                                                                                                        }
                                                                                                                                } else
                                                                                                                    if (current_unit
                                                                                                                            && current_peon
                                                                                                                            && event.consumeAction(
                                                                                                                                    GameAction.UNIT_BUILD_QUARTERS)) {
                                                                                                                                        // Q - Build Quarters with Peon
                                                                                                                                        activate(
                                                                                                                                                event,
                                                                                                                                                quarters_button);
                                                                                                                                    } else
                                                                                                                        if (current_chieftain != null
                                                                                                                                && extended
                                                                                                                                && viewer.getLocalPlayer().canDoMagic(
                                                                                                                                        0)
                                                                                                                                && event.consumeAction(
                                                                                                                                        GameAction.MAGIC_1)) {
                                                                                                                                            // (the first spell and "build a ship" share a key: with the chief in the selection it casts)
                                                                                                                                            activate(
                                                                                                                                                    event,
                                                                                                                                                    magic1_button);
                                                                                                                                        } else
                                                                                                                            if (current_dock
                                                                                                                                    && event.consumeAction(
                                                                                                                                            GameAction.UNIT_BUILD_SHIP)) {
                                                                                                                                                build_ship_button.increase(
                                                                                                                                                        1);
                                                                                                                                                build_ship_button.release();
                                                                                                                                                event.consume();
                                                                                                                                            } else
                                                                                                                                if (current_unit
                                                                                                                                        && current_peon
                                                                                                                                        && event.consumeAction(
                                                                                                                                                GameAction.UNIT_BUILD_SHIP)) {
                                                                                                                                                    if (extended) {
                                                                                                                                                        if (!dock_button.isHidden()
                                                                                                                                                                && !dock_button.isDisabled())
                                                                                                                                                            activate(
                                                                                                                                                                    event,
                                                                                                                                                                    dock_button); // (ships come out of docks)
                                                                                                                                                    } else
                                                                                                                                                        if (viewer.getWorld().isShipsEnabled()) {
                                                                                                                                                            activate(
                                                                                                                                                                    event,
                                                                                                                                                                    ship_button);
                                                                                                                                                        }
                                                                                                                                                } else
                                                                                                                                    if (extended
                                                                                                                                            && current_ship
                                                                                                                                            && current_submenu == null
                                                                                                                                            && event.consumeAction(
                                                                                                                                                    GameAction.UNIT_ATTACK)) {
                                                                                                                                                        activate(
                                                                                                                                                                event,
                                                                                                                                                                ship_attack_button);
                                                                                                                                                    } else
                                                                                                                                        if ((current_unit
                                                                                                                                                || current_tower)
                                                                                                                                                && event.consumeAction(
                                                                                                                                                        GameAction.UNIT_ATTACK)) {
                                                                                                                                                            if (current_unit) {
                                                                                                                                                                activate(
                                                                                                                                                                        event,
                                                                                                                                                                        attack_button);
                                                                                                                                                            } else
                                                                                                                                                                if (current_tower) {
                                                                                                                                                                    activate(
                                                                                                                                                                            event,
                                                                                                                                                                            tower_attack_button);
                                                                                                                                                                }
                                                                                                                                                        } else
                                                                                                                                            if (current_unit
                                                                                                                                                    && event.consumeAction(
                                                                                                                                                            GameAction.UNIT_GUARD)) {
                                                                                                                                                                // A real Guard button now exists (reusing the attack icon - see its own
                                                                                                                                                                // construction comment) - activate() routes through it the same way UNIT_ATTACK
                                                                                                                                                                // routes through attack_button above, so the keyboard shortcut respects the
                                                                                                                                                                // button's own disabled state (!canAttack()) instead of bypassing it via a
                                                                                                                                                                // direct pushDelegate() call.
                                                                                                                                                                activate(
                                                                                                                                                                        event,
                                                                                                                                                                        guard_button);
                                                                                                                                                            } else
                                                                                                                                                if (current_unit
                                                                                                                                                        && event.consumeAction(
                                                                                                                                                                GameAction.UNIT_PATROL)) {
                                                                                                                                                                    activate(
                                                                                                                                                                            event,
                                                                                                                                                                            patrol_button);
                                                                                                                                                                } else
                                                                                                                                                    if ((current_unit
                                                                                                                                                            || current_armory
                                                                                                                                                            || current_ship)
                                                                                                                                                            && (event.consumeAction(
                                                                                                                                                                    GameAction.UNIT_GATHER)
                                                                                                                                                                    || event.consumeAction(
                                                                                                                                                                            GameAction.PROD_HARVEST))) {
                                                                                                                                                                                // G - Gather or Harvest
                                                                                                                                                                                if (current_unit) {
                                                                                                                                                                                    activate(
                                                                                                                                                                                            event,
                                                                                                                                                                                            gather_repair_button);
                                                                                                                                                                                } else
                                                                                                                                                                                    if (current_armory
                                                                                                                                                                                            && current_submenu == null) {
                                                                                                                                                                                                // Legacy gather alias only works from the top level; direct submenu
                                                                                                                                                                                                // switching is reserved for the PROD_HARVEST binding handled above.
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        harvest_button);
                                                                                                                                                                                            } else
                                                                                                                                                                                        if (current_ship
                                                                                                                                                                                                && current_submenu == null) {
                                                                                                                                                                                                    activate(
                                                                                                                                                                                                            event,
                                                                                                                                                                                                            ship_harvest_button);
                                                                                                                                                                                                }
                                                                                                                                                                            } else
                                                                                                                                                        if ((current_peon
                                                                                                                                                                || current_armory
                                                                                                                                                                || current_ship)
                                                                                                                                                                && event.consumeAction(
                                                                                                                                                                        GameAction.UNIT_BUILD_TOWER)) {
                                                                                                                                                                            if (current_peon) {
                                                                                                                                                                                activate(
                                                                                                                                                                                        event,
                                                                                                                                                                                        tower_button);
                                                                                                                                                                            }
                                                                                                                                                                        } else
                                                                                                                                                            if (current_quarters
                                                                                                                                                                    && event.consumeAction(
                                                                                                                                                                            GameAction.TRAIN_CHIEFTAIN)) {
                                                                                                                                                                                activate(
                                                                                                                                                                                        event,
                                                                                                                                                                                        quarters_chieftain_button);
                                                                                                                                                                            } else
                                                                                                                                                                if (current_chieftain != null
                                                                                                                                                                        && event.consumeAction(
                                                                                                                                                                                GameAction.MAGIC_2)) {
                                                                                                                                                                                    if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                                                                            1)) {
                                                                                                                                                                                        activate(
                                                                                                                                                                                                event,
                                                                                                                                                                                                magic2_button);
                                                                                                                                                                                    }
                                                                                                                                                                                } else
                                                                                                                                                                    if (current_chieftain != null
                                                                                                                                                                            && event.consumeAction(
                                                                                                                                                                                    GameAction.MAGIC_3)) {
                                                                                                                                                                                        if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                                                                                2)) {
                                                                                                                                                                                            activate(
                                                                                                                                                                                                    event,
                                                                                                                                                                                                    magic3_button);
                                                                                                                                                                                        }
                                                                                                                                                                                    } else
                                                                                                                                                                        if ((current_armory
                                                                                                                                                                                || current_ship)
                                                                                                                                                                                && current_submenu != null
                                                                                                                                                                                && event.consumeAction(
                                                                                                                                                                                        GameAction.GAMEPLAY_BACK)) {
                                                                                                                                                                                            if (current_submenu == harvest_group)
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        harvest_back_button);
                                                                                                                                                                                            else if (current_submenu == build_group)
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        build_back_button);
                                                                                                                                                                                            else if (current_submenu == army_group)
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        army_back_button);
                                                                                                                                                                                            else if (current_submenu == transport_group)
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        transport_back_button);
                                                                                                                                                                                            else if (current_submenu == research_group)
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        research_back_button);
                                                                                                                                                                                        } else
                                                                                                                                                                            if (current_building == null
                                                                                                                                                                                    && current_peon
                                                                                                                                                                                    && event.consumeAction(
                                                                                                                                                                                            GameAction.UNIT_BUILD_ARMORY)) {
                                                                                                                                                                                                activate(
                                                                                                                                                                                                        event,
                                                                                                                                                                                                        armory_button);
                                                                                                                                                                                            } else
                                                                                                                                                                                if (current_building != null
                                                                                                                                                                                        && event.consumeAction(
                                                                                                                                                                                                GameAction.UNIT_SET_RALLY)) {
                                                                                                                                                                                                    if (current_armory
                                                                                                                                                                                                            && current_submenu == null) {
                                                                                                                                                                                                        activate(
                                                                                                                                                                                                                event,
                                                                                                                                                                                                                rally_point_button);
                                                                                                                                                                                                    } else
                                                                                                                                                                                                        if (current_ship
                                                                                                                                                                                                                && current_submenu == null) {
                                                                                                                                                                                                                    activate(
                                                                                                                                                                                                                            event,
                                                                                                                                                                                                                            ship_rally_point_button);
                                                                                                                                                                                                                } else
                                                                                                                                                                                                            if (current_quarters) {
                                                                                                                                                                                                                activate(
                                                                                                                                                                                                                        event,
                                                                                                                                                                                                                        quarters_rally_point_button);
                                                                                                                                                                                                            } else
                                                                                                                                                                                                                if (current_dock) {
                                                                                                                                                                                                                    activate(
                                                                                                                                                                                                                            event,
                                                                                                                                                                                                                            dock_rally_point_button);
                                                                                                                                                                                                                }
                                                                                                                                                                                                } else
                                                                                                                                                                                    if (current_tower
                                                                                                                                                                                            && event.consumeAction(
                                                                                                                                                                                                    GameAction.UNIT_EXIT_TOWER)) {
                                                                                                                                                                                                        activate(
                                                                                                                                                                                                                event,
                                                                                                                                                                                                                tower_exit_button);
                                                                                                                                                                                                    } else
                                                                                                                                                                                        if (current_chieftain != null
                                                                                                                                                                                                && event.consumeAction(
                                                                                                                                                                                                        GameAction.MAGIC_1)) {
                                                                                                                                                                                                            if (viewer.getLocalPlayer().canDoMagic(
                                                                                                                                                                                                                    0)) {
                                                                                                                                                                                                                activate(
                                                                                                                                                                                                                        event,
                                                                                                                                                                                                                        magic1_button);
                                                                                                                                                                                                            }
                                                                                                                                                                                                        }

                if (event.isConsumed()) return;
            }
            // Repeating Actions (Spinners)
            // Clear remaining actions after a match to prevent global actions (e.g. screenshot)
            // from also firing on the same key combo. Mirrors upstreams return-true behavior.
            if (extendedArmyShortcut(event, true) || extendedHarvestShortcut(event, true))
                return;
            if (current_building != null) {
                var peon = checkResourceAction(event, GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC,
                        GameAction.TRAIN_PEON_BATCH, GameAction.TRAIN_PEON_BATCH_DEC);
                if (peon.active()) {
                    if (current_quarters) {
                        quarters_peon_button.shortcutPressed(peon.decrement(), peon.batch());
                        event.getActions().clear(); // Prevent fallthrough to resource/global handlers when peon shortcut is handled.
                    } else if (current_armory && current_submenu == army_group) {
                        army_peon_button.shortcutPressed(peon.decrement(), peon.batch());
                        event.getActions().clear();
                    } else if (current_ship && current_submenu == ship_army_group) {
                        ship_army_peon_button.shortcutPressed(peon.decrement(), peon.batch());
                        event.getActions().clear();
                    }
                }
                // Chicken/Rubber
                var chicken = checkResourceAction(event, GameAction.RES_CHICKEN, GameAction.RES_CHICKEN_DEC,
                        GameAction.RES_CHICKEN_BATCH, GameAction.RES_CHICKEN_BATCH_DEC);
                if (chicken.active()) {
                    handleArmoryShortcut(true, chicken, harvest_rubber_button, build_weapon_rubber_button,
                            army_warrior_rubber_button, ship_army_warrior_rubber_button,
                            transport_rubber_button);
                    event.getActions().clear();
                }

                // Iron
                var iron = checkResourceAction(event, GameAction.RES_IRON, GameAction.RES_IRON_DEC,
                        GameAction.RES_IRON_BATCH, GameAction.RES_IRON_BATCH_DEC);
                if (iron.active()) {
                    handleArmoryShortcut(true, iron, harvest_iron_button, build_weapon_iron_button,
                            army_warrior_iron_button, ship_army_warrior_iron_button,
                            transport_iron_button);
                    event.getActions().clear();
                }

                var tree = checkResourceAction(event, GameAction.RES_TREE, GameAction.RES_TREE_DEC,
                        GameAction.RES_TREE_BATCH, GameAction.RES_TREE_BATCH_DEC);
                if (tree.active()) {
                    handleArmoryShortcut(true, tree, harvest_tree_button, null, null, null, transport_tree_button);
                    event.getActions().clear();
                }

                var rock = checkResourceAction(event, GameAction.RES_ROCK, GameAction.RES_ROCK_DEC,
                        GameAction.RES_ROCK_BATCH, GameAction.RES_ROCK_BATCH_DEC);
                if (rock.active()) {
                    handleArmoryShortcut(true, rock, harvest_rock_button, build_weapon_rock_button,
                            army_warrior_rock_button, ship_army_warrior_rock_button,
                            transport_rock_button);
                    event.getActions().clear();
                }
            }
        } else if (released) {
            if (extendedArmyShortcut(event, false) || extendedHarvestShortcut(event, false))
                return;
            var chicken = checkResourceAction(event, GameAction.RES_CHICKEN, GameAction.RES_CHICKEN_DEC,
                    GameAction.RES_CHICKEN_BATCH, GameAction.RES_CHICKEN_BATCH_DEC);
            if (chicken.active()) {
                handleArmoryShortcut(false, chicken, harvest_rubber_button, build_weapon_rubber_button,
                        army_warrior_rubber_button, ship_army_warrior_rubber_button,
                        transport_rubber_button);
            } else {
                var peon = checkResourceAction(event, GameAction.TRAIN_PEON, GameAction.TRAIN_PEON_DEC,
                        GameAction.TRAIN_PEON_BATCH, GameAction.TRAIN_PEON_BATCH_DEC);
                if (peon.active()) {
                    if (current_quarters) {
                        quarters_peon_button.shortcutReleased(peon.decrement(), peon.batch());
                        event.getActions().clear(); // Prevent fallthrough to resource/global handlers when peon shortcut is handled.
                    } else if (current_armory && current_submenu == army_group) {
                        army_peon_button.shortcutReleased(peon.decrement(), peon.batch());
                        event.getActions().clear();
                    } else if (current_ship && current_submenu == ship_army_group) {
                        ship_army_peon_button.shortcutReleased(peon.decrement(), peon.batch());
                        event.getActions().clear();
                    }
                } else {
                    var iron = checkResourceAction(event, GameAction.RES_IRON, GameAction.RES_IRON_DEC,
                            GameAction.RES_IRON_BATCH, GameAction.RES_IRON_BATCH_DEC);
                    if (iron.active()) {
                        handleArmoryShortcut(false, iron, harvest_iron_button, build_weapon_iron_button,
                                army_warrior_iron_button, ship_army_warrior_iron_button,
                                transport_iron_button);
                    } else {
                        var rock = checkResourceAction(event, GameAction.RES_ROCK, GameAction.RES_ROCK_DEC,
                                GameAction.RES_ROCK_BATCH, GameAction.RES_ROCK_BATCH_DEC);
                        if (rock.active()) {
                            handleArmoryShortcut(false, rock, harvest_rock_button, build_weapon_rock_button,
                                    army_warrior_rock_button, ship_army_warrior_rock_button,
                                    transport_rock_button);
                        } else {
                            var tree = checkResourceAction(event, GameAction.RES_TREE, GameAction.RES_TREE_DEC,
                                    GameAction.RES_TREE_BATCH, GameAction.RES_TREE_BATCH_DEC);
                            if (tree.active()) {
                                handleArmoryShortcut(false, tree, harvest_tree_button, null, null, null,
                                        transport_tree_button);
                            } else if (event.consumeAction(GameAction.UNIT_BUILD_TOWER) || event.consumeAction(
                                    GameAction.PROD_TRANSPORT)) {
                                        // Legacy transport alias (tower key) only works from the top
                                        // level, so it cannot hijack an open submenu. Direct submenu
                                        // switching is reserved for the PROD_TRANSPORT press handling.
                                        if (current_armory && current_submenu == null) {
                                            transport_button.mouseClickedAll(MouseButton.LEFT, 0, 0, 1);
                                        } else if (current_ship && current_submenu == null) {
                                            ship_transport_button.mouseClickedAll(MouseButton.LEFT, 0, 0, 1);
                                        }
                                    }
                        }
                    }
                }
            }
        }
    }

    /**
     * Extended rules: the harvest submenu's gold / crystal / herbs / coal column (key = one more, Shift = one less).
     */
    private boolean extendedHarvestShortcut(@NonNull InputEvent event, boolean pressed) {
        if (!extended || !current_armory || current_submenu != harvest_group)
            return false;
        for (int i = 0; i < harvest_rare_buttons.length; i++) {
            boolean up = event.consumeAction(RARE_INC[i]);
            boolean down = !up && event.consumeAction(RARE_DEC[i]);
            if (up || down) {
                if (pressed)
                    harvest_rare_buttons[i].shortcutPressed(down, false);
                else
                    harvest_rare_buttons[i].shortcutReleased(down, false);
                event.getActions().clear();
                return true;
            }
        }
        return false;
    }

    /** Extended rules: the armory's champion / scout / shaman / slinger rows (key = one more, Shift = one less). */
    private boolean extendedArmyShortcut(@NonNull InputEvent event, boolean pressed) {
        if (!extended || !current_armory || current_submenu != army_group)
            return false;
        GameAction[] inc = {GameAction.TRAIN_CHAMPION, GameAction.TRAIN_SCOUT, GameAction.TRAIN_SHAMAN, GameAction.TRAIN_SLINGER, GameAction.TRAIN_MELEE_LIGHT, GameAction.TRAIN_MELEE_HEAVY, GameAction.TRAIN_UNIQUE_1, GameAction.TRAIN_UNIQUE_2, GameAction.TRAIN_SPINNER};
        GameAction[] dec = {GameAction.TRAIN_CHAMPION_DEC, GameAction.TRAIN_SCOUT_DEC, GameAction.TRAIN_SHAMAN_DEC, GameAction.TRAIN_SLINGER_DEC, GameAction.TRAIN_MELEE_LIGHT_DEC, GameAction.TRAIN_MELEE_HEAVY_DEC, GameAction.TRAIN_UNIQUE_1_DEC, GameAction.TRAIN_UNIQUE_2_DEC, GameAction.TRAIN_SPINNER_DEC};
        DeploySpinner[] spinners = {army_champion_button, army_scout_button, army_shaman_button, army_slinger_button, army_melee_light_button, army_melee_heavy_button, army_unique1_button, army_unique2_button, army_spinner_button};
        for (int i = 0; i < spinners.length; i++) {
            boolean up = event.consumeAction(inc[i]);
            boolean down = !up && event.consumeAction(dec[i]);
            if (up || down) {
                if (pressed)
                    spinners[i].shortcutPressed(down, false);
                else
                    spinners[i].shortcutReleased(down, false);
                event.getActions().clear();
                return true;
            }
        }
        return false;
    }

    // Fire a shortcut's button and consume the event so sibling actions bound to the same key
    // (and other input handlers) don't also react to the same press.
    private void activate(@NonNull InputEvent event, @NonNull GUIObject button) {
        button.mouseClickedAll(MouseButton.LEFT, 0, 0, 1);
        event.consume();
    }

    private record ResourceAction(boolean active, boolean decrement, boolean batch) {
    }

    private @NonNull ResourceAction checkResourceAction(@NonNull InputEvent event, @NonNull GameAction base,
            @NonNull GameAction dec, @NonNull GameAction batch, @NonNull GameAction batchDec) {
        if (event.consumeAction(base)) return new ResourceAction(true, false, false);
        if (event.consumeAction(dec)) return new ResourceAction(true, true, false);
        if (event.consumeAction(batch)) return new ResourceAction(true, false, true);
        if (event.consumeAction(batchDec)) return new ResourceAction(true, true, true);
        return new ResourceAction(false, false, false);
    }

    private void handleArmoryShortcut(boolean pressed, @NonNull ResourceAction action,
            @Nullable IconSpinner harvestBtn,
            @Nullable IconSpinner buildBtn,
            @Nullable IconSpinner armyBtn,
            @Nullable IconSpinner shipArmyBtn,
            @Nullable IconSpinner transportBtn) {
        if (!current_armory && !current_ship) return;

        IconSpinner target = null;
        if (current_submenu == harvest_group) target = harvestBtn;
        else if (current_submenu == build_group) target = buildBtn;
        else if (current_submenu == army_group) target = armyBtn;
        else if (current_submenu == ship_army_group) target = shipArmyBtn;
        else if (current_submenu == transport_group) target = transportBtn;

        if (target != null) {
            if (pressed) target.shortcutPressed(action.decrement(), action.batch());
            else target.shortcutReleased(action.decrement(), action.batch());
        }
    }

    @Override
    public boolean canHoverBehind() {
        return true;
    }

    public static final int SUBMENU_NONE = 0;
    public static final int SUBMENU_HARVEST = 1;
    public static final int SUBMENU_BUILD = 2;
    public static final int SUBMENU_ARMY = 3;
    public static final int SUBMENU_TRANSPORT = 4;

    public int getSubmenu() {
        if (current_submenu == harvest_group)
            return SUBMENU_HARVEST;
        if (current_submenu == build_group)
            return SUBMENU_BUILD;
        if (current_submenu == army_group)
            return SUBMENU_ARMY;
        if (current_submenu == transport_group)
            return SUBMENU_TRANSPORT;
        return SUBMENU_NONE;
    }

    public void setSubmenu(int submenu) {
        if (submenu == getSubmenu() || (submenu != SUBMENU_NONE && !current_armory && !current_ship))
            return;
        switch (submenu) {
            case SUBMENU_HARVEST -> openSubmenu(harvest_group);
            case SUBMENU_BUILD -> {
                openSubmenu(build_group);
                updateCounters();
            }
            case SUBMENU_ARMY -> openSubmenu(army_group);
            case SUBMENU_TRANSPORT -> openSubmenu(transport_group);
            default -> {
                removeGroups();
                update = true;
            }
        }
    }

    public boolean inHarvestMenu() {
        return current_submenu == harvest_group;
    }

    public boolean inBuildMenu() {
        return current_submenu == build_group;
    }

    public boolean inArmyMenu() {
        return current_submenu == army_group || current_submenu == ship_army_group;
    }

    public boolean inTransportMenu() {
        return current_submenu == transport_group;
    }

    @Override
    public void mouseDragged(@NonNull MouseButton button, int x, int y, int relative_x, int relative_y, int absolute_x,
            int absolute_y) {
        if (getParent() != null)
            getParent().mouseDragged(button, x, y, relative_x, relative_y, absolute_x, absolute_y);
    }

    private void setRallyPoint(@NonNull MouseButton button, int x, int y, int clicks) {
        if (current_building != null && !current_building.isDead()) {
            pushDelegate(new RallyPointDelegate(viewer, camera, current_building));
        }
        removeGroups();
        update = true;
    }

    private void pushDelegate(@NonNull CameraDelegate<?> delegate) {
        var root = viewer.getGUIRoot();
        var current = root.getDelegate();
        if (current instanceof TargetDelegate || current instanceof PlacingDelegate
                || current instanceof RallyPointDelegate) {
            root.removeDelegate(current);
        }
        root.pushDelegate(delegate);
    }

    private void deployChieftainFromShip(@NonNull MouseButton button, int x, int y, int clicks) {
        if (current_ship && current_building instanceof Ship ship) {
            viewer.getPeerHub().getPlayerInterface().deployChieftainFromShip(ship);
        }
    }

    private void cancelSubMenu(@NonNull MouseButton button, int x, int y, int clicks) {
        removeGroups();
        update = true;
    }

    private void openSubmenu(@NonNull Group submenu) {
        if (current_submenu != null)
            current_submenu.remove();
        armory_group.remove();
        ship_group.remove();
        addChild(submenu);
        current_submenu = submenu;
        updateGroups();
    }

    /**
     * A submenu-opening key works from inside another submenu only when its binding doesn't
     * collide with anything the submenus handle (spinners, back). On collision the submenu
     * meaning wins everywhere, so a key bound to a spinner row never switches submenus.
     */
    private boolean canSwitchSubmenu(@NonNull InputEvent event) {
        if (current_submenu == null) return true;
        for (GameAction action : ARMORY_SUBMENU_ACTIONS) {
            if (event.hasAction(action)) return false;
        }
        return true;
    }

    /**
     * Attempts to close the current armory submenu if one is open.
     * Strips GLOBAL_MENU and UI_CANCEL from the event's action set so
     * they don't trigger the pause menu in InGameDelegate.
     *
     * @return true if a submenu was closed
     */
    public boolean tryCloseSubmenu(@NonNull InputEvent event) {
        if ((current_armory || current_ship) && current_submenu != null) {
            event.consumeAction(GameAction.GLOBAL_MENU);
            event.consumeAction(GameAction.UI_CANCEL);
            removeGroups();
            update = true;
            return true;
        }
        return false;
    }

    private boolean suppliesEmpty(@NonNull SupplyCounter @NonNull... counters) {
        return Arrays.stream(counters).anyMatch(c -> c.getNumSupplies() == 0);
    }
}
