package com.oddlabs.tt.model;

import com.oddlabs.tt.audio.Audio;
import com.oddlabs.tt.audio.AudioFile;
import com.oddlabs.tt.form.ProgressForm;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.gui.GUIIcons;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.weapon.InstantHitFactory;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.IronSpearWeapon;
import com.oddlabs.tt.model.weapon.LightningCloudFactory;
import com.oddlabs.tt.model.weapon.MagicFactory;
import com.oddlabs.tt.model.weapon.MeleeFactory;
import com.oddlabs.tt.model.weapon.ConvertFactory;
import com.oddlabs.tt.model.weapon.PoisonFogFactory;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RockSpearWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberSpearWeapon;
import com.oddlabs.tt.model.weapon.SonicBlastFactory;
import com.oddlabs.tt.model.weapon.StunFactory;
import com.oddlabs.tt.model.weapon.RallyMagicFactory;
import com.oddlabs.tt.model.weapon.ElementalMagicFactory;
import com.oddlabs.tt.model.weapon.ThrowingFactory;
import com.oddlabs.tt.model.weapon.WeaponFactory;
import com.oddlabs.tt.player.NativeChieftainAI;
import com.oddlabs.tt.player.PlayerSkins;
import com.oddlabs.tt.player.VikingChieftainAI;
import com.oddlabs.tt.procedural.GeneratorDamageSmoke;
import com.oddlabs.tt.procedural.GeneratorHalos;
import com.oddlabs.tt.procedural.GeneratorLightning;
import com.oddlabs.tt.procedural.GeneratorPoison;
import com.oddlabs.tt.procedural.GeneratorSmoke;
import com.oddlabs.tt.render.RenderQueues;
import com.oddlabs.tt.render.ShadowListKey;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.render.Texture;
import com.oddlabs.tt.render.TextureKey;
import com.oddlabs.tt.resource.Resources;
import com.oddlabs.tt.resource.SpriteFile;
import com.oddlabs.tt.resource.TextureFile;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;
import org.lwjgl.opengl.GL11;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Random;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import java.util.stream.IntStream;

public final class RacesResources {
    public static final int QUARTERS_SIZE = 6;//og 5;
    public static final int ARMORY_SIZE = 4;//og 5;
    public static final int TOWER_SIZE = 3;//og 3;
    public static final int SHIP_SIZE = 7;//og 12;
    public static final int MAX_BUILDING_SIZE = IntStream.of(QUARTERS_SIZE, ARMORY_SIZE,
            TOWER_SIZE).max().orElseThrow();
    public static final int QUARTERS_HIT_POINTS = 200;//og 200;
    public static final int ARMORY_HIT_POINTS = 200;//og 200;
    public static final int TOWER_HIT_POINTS = 100;//og 100;
    public static final int SHIP_HIT_POINTS = 350;//og 250;
    public static final int PALISADE_SIZE = 1; // one cell, so the posts of a wall touch
    public static final int SHRINE_SIZE = 4; // the full disc, so the standing stones round it block (units walked through them)
    public static final int PALISADE_HIT_POINTS = 60;
    public static final int BRIDGE_HIT_POINTS = 90; // one span of a bridge (3 x 3 cells)
    public static final int SHRINE_HIT_POINTS = 150;
    public static final int HALL_SIZE = 4; // Spirit Lodge / Mead Hall
    public static final int HALL_HIT_POINTS = 220;
    public static final int CHAMPION_HIT_POINTS = 3;
    public static final int FORGE_SIZE = 4;
    public static final int FORGE_HIT_POINTS = 260;
    public static final int TOTEM_SIZE = 1; // one cell, a post
    public static final int TOTEM_HIT_POINTS = 90;
    public static final int DOCK_SIZE = 4;
    public static final int DOCK_HIT_POINTS = 220;
    public static final int MARKET_SIZE = 4;
    public static final int MARKET_HIT_POINTS = 200;
    public static final int VIKING_CHIEFTAIN_HIT_POINTS = 150;// og 60;
    public static final int NATIVE_CHIEFTAIN_HIT_POINTS = 130;// og 40;

    public static final int RACE_NATIVES = 0;
    public static final int RACE_VIKINGS = 1;
    // a race choice from RACE_ELEMENTAL up is one of the five Elemental tribes (ElementalTribe.choiceRace, ChoiceElement)
    // a race choice of RACE_ELEMENTAL + base race is that race as an Elemental tribe (the third saga's tribe)
    public static final int RACE_ELEMENTAL = 2;
    public static final int NUM_RACE_CHOICES = ElementalTribe.NUM_CHOICES;

    public static int getNumRaceChoices() {
        return com.oddlabs.tt.global.Edition.new_tides ? NUM_RACE_CHOICES : getNumRaces();
    }

    public static @NonNull String getRaceChoiceName(int choice) {
        if (choice >= RACE_ELEMENTAL)
            return ElementalTribe.name(ElementalTribe.choiceElement(choice));
        return getRaceName(choice);
    }

    public static final int NUM_MAGIC = 6;
    public static final int INDEX_MAGIC_ELEMENT = 5; // Healing Rain / Fire Storm (costs crystals)
    public static final int NUM_CLASSIC_MAGIC = 3;
    public static final int INDEX_MAGIC_RALLY = 3; // War Cry / Spirit Dance
    public static final int INDEX_MAGIC_GUARD = 4; // Berserk / Ancestor Shield
    public static final int INDEX_MAGIC_POISON = 0;
    public static final int INDEX_MAGIC_LIGHTNING = 1;
    public static final int INDEX_MAGIC_STUN = 0;
    public static final int INDEX_MAGIC_BLAST = 1;
    public static final int INDEX_MAGIC_CONVERT = 2;

    /** The chicken whirlers' spin: how far round them a blow reaches, and how many besides the one struck. */

    public static final float SPIN_RADIUS = 2.6f;

    public static final int SPIN_VICTIMS = 5;

    public static final float THROW_RANGE = 9f; //og 8

    public static final GeneratorHalos DEFAULT_SHADOW_DESC = new GeneratorHalos(128,
            new float[][]{{0f, 0.75f}, {0.5f, 0f}}, new float[][]{{0.40f, 0f}, {0.41f, 1f}, {0.48f, 1f}, {0.49f, 0f}});

    private static final ResourceBundle bundle = ResourceBundle.getBundle(RacesResources.class.getName());

    private @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    private static final String[] race_names = {Utils.getBundleString(bundle, "natives"), Utils.getBundleString(bundle,
            "vikings")
    };
    private static final int MAX_UNIT_RESOURCES = 1;//og 1;

    private final @NonNull TextureKey[] smoke_textures = new TextureKey[1];
    private final @NonNull TextureKey[] damage_smoke_textures = new TextureKey[1];
    private final @NonNull TextureKey[] poison_textures = new TextureKey[1];
    private final @NonNull TextureKey lightning_texture;
    private final @NonNull TextureKey[] note_textures = new TextureKey[8];
    private final @NonNull TextureKey[] star_textures = new TextureKey[1];
    private final @NonNull Audio @NonNull [] tree_fall_sound;
    private final @NonNull Audio @NonNull [] building_hit_sound;
    private final @NonNull Audio gas_sound;
    private final @NonNull Audio bubbling_sound;
    private final @NonNull Audio lightning_sound;
    private final @NonNull Audio cloud_sound;
    private final @NonNull Audio @NonNull [] stun_sound;
    private final @NonNull Audio @NonNull [] blast_lur_sound;
    private final @NonNull Audio blast_rumble_sound;
    private final @NonNull Audio blast_blast_sound;
    private final @NonNull Audio armory_sound;
    private final @NonNull Audio building_collapse_sound;
    private final Map<@NonNull Class<? extends Supply>, @NonNull Audio[]> harvest_sounds = new HashMap<>();
    private final @NonNull SpriteKey[] wood_fragment_sprites = new SpriteKey[4];
    private final @NonNull SpriteKey[] treasure_sprites = new SpriteKey[6];
    private final @NonNull Race @NonNull [] races;
    private final @NonNull Map<String, PlayerSkins> skins;

    public static boolean isValidRace(int race) {
        return race >= 0 && race < NUM_RACE_CHOICES; // the Elemental choices too
    }

    private static @NonNull BuildingTemplate createBuildingTemplate(
            @NonNull RenderQueues queues,
            int template_id,
            int type,
            @NonNull String built_name,
            float built_selection_radius,
            float built_selection_height,
            @NonNull String halfbuilt_name,
            float halfbuilt_selection_radius,
            float halfbuilt_selection_height,
            @NonNull String start_name,
            float start_selection_radius,
            float start_selection_height,
            float shadow_diameter,
            float ring_thickness,
            int placing_size,
            float smoke_radius,
            float smoke_height,
            int num_fragments,
            int max_hit_points,
            UnitContainerFactory unit_container_factory,
            @NonNull Abilities abilities,
            float @NonNull [] hit_offset_z,
            float mount_offset,
            float no_detail_size,
            float rally_x,
            float rally_y,
            float rally_z,
            float chimney_x,
            float chimney_y,
            float chimney_z,
            boolean is_vikings,
            @NonNull String name) {
        assert hit_offset_z.length == 3;

        final float ring_mid = 0.38f;
        final float fadeout = 0.005f;
        Supplier<Texture[]> building_shadow_desc = new GeneratorHalos(256, new float[][]{{0.15f, 0.5f}, {0.5f, 0f}},
                new float[][]{{ring_mid - ring_thickness / 2 - fadeout, 0f}, {ring_mid - ring_thickness / 2, 1f}, {ring_mid + ring_thickness / 2, 1f}, {ring_mid + ring_thickness / 2 + fadeout, 0f}});
        ShadowListKey shadow_renderer = queues.registerSelectableShadowList(building_shadow_desc);
        SpriteFile building = new SpriteFile(built_name,
                Globals.NO_MIPMAP_CUTOFF,
                true, false, true, false);
        SpriteFile building_halfbuilt = new SpriteFile(halfbuilt_name,
                Globals.NO_MIPMAP_CUTOFF,
                true, false, true, false);
        SpriteFile building_start = new SpriteFile(start_name,
                Globals.NO_MIPMAP_CUTOFF,
                true, false, true, false);
        SpriteKey built_key = queues.register(building);
        SpriteKey halfbuilt_key = queues.register(building_halfbuilt);
        SpriteKey start_key = queues.register(building_start);
        Map<Building.BuildState, List<SpriteKey>> props = new EnumMap<>(Building.BuildState.class);
        props.put(Building.BuildState.BUILT, queues.getProps(built_key));
        props.put(Building.BuildState.HALFBUILT, queues.getProps(halfbuilt_key));
        props.put(Building.BuildState.START, queues.getProps(start_key));
        return new BuildingTemplate(
                template_id,
                type,
                placing_size,
                smoke_radius,
                smoke_height,
                num_fragments,
                shadow_diameter,
                shadow_renderer,
                built_key,
                built_selection_radius,
                built_selection_height,
                halfbuilt_key,
                halfbuilt_selection_radius,
                halfbuilt_selection_height,
                start_key,
                start_selection_radius,
                start_selection_height,
                max_hit_points,
                unit_container_factory,
                abilities,
                hit_offset_z,
                mount_offset,
                no_detail_size,
                0f,
                rally_x,
                rally_y,
                rally_z,
                chimney_x,
                chimney_y,
                chimney_z,
                is_vikings,
                name,
                props);
    }

    /**
     * What a peon is seen carrying, the resources of New Tides included (they share the models of iron, wood and rock).
     */
    private static @NonNull Map<Class<? extends Supply>, SpriteKey> carriedSupplies(@NonNull RenderQueues queues,
            @NonNull String race) {
        Map<Class<? extends Supply>, SpriteKey> carried = new java.util.HashMap<>(RegistryItems.carried(queues, race));
        SpriteKey ore = carried.get(IronSupply.class);
        carried.put(GoldSupply.class, ore);
        carried.put(CrystalSupply.class, ore);
        carried.put(DiamondSupply.class, ore);
        carried.put(HerbSupply.class, carried.get(TreeSupply.class));
        carried.put(CoalSupply.class, carried.get(RockSupply.class));
        return carried;
    }

    public RacesResources(@NonNull RenderQueues queues) {
        int num_progress = 25;
        ProgressForm.progress(1f / num_progress);
        Map<Class<? extends Supply>, SpriteKey> native_supply_sprite_lists = carriedSupplies(queues, "natives");
        ProgressForm.progress(1f / num_progress);

        ProgressForm.progress(1f / num_progress);
        Map<Class<? extends Supply>, SpriteKey> viking_supply_sprite_lists = carriedSupplies(queues, "vikings");
        ProgressForm.progress(1f / num_progress);

        smoke_textures[0] = queues.registerTexture(new GeneratorSmoke(), 0);
        damage_smoke_textures[0] = queues.registerTexture(new GeneratorDamageSmoke(), 0);
        poison_textures[0] = queues.registerTexture(new GeneratorPoison(), 0);
        lightning_texture = queues.registerTexture(new GeneratorLightning(), 0);

        for (int i = 0; i < note_textures.length; i++) {
            note_textures[i] = queues.registerTexture(new TextureFile("/textures/effects/note" + (i + 1),
                    Globals.COMPRESSED_RGBA_FORMAT,
                    GL11.GL_LINEAR_MIPMAP_LINEAR,
                    GL11.GL_LINEAR,
                    org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE,
                    org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE));
        }

        star_textures[0] = queues.registerTexture(new TextureFile("/textures/effects/star",
                Globals.COMPRESSED_RGBA_FORMAT,
                GL11.GL_LINEAR_MIPMAP_LINEAR,
                GL11.GL_LINEAR,
                org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE,
                org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE));

        Audio death_peon_sound = Resources.findResource(new AudioFile("/sfx/death_peon.ogg"));
        Audio death_viking1_sound = Resources.findResource(new AudioFile("/sfx/death_viking_warrior1.ogg"));
        Audio death_viking2_sound = Resources.findResource(new AudioFile("/sfx/death_viking_warrior2.ogg"));
        Audio death_native1_sound = Resources.findResource(new AudioFile("/sfx/death_native_warrior1.ogg"));
        Audio death_native2_sound = Resources.findResource(new AudioFile("/sfx/death_native_warrior2.ogg"));

        Audio axe_throw_sound = Resources.findResource(new AudioFile("/sfx/weapon_axe.ogg"));
        Audio spear_throw_sound = Resources.findResource(new AudioFile("/sfx/weapon_spear.ogg"));

        tree_fall_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/felling_tree.ogg")), Resources.findResource(new AudioFile("/sfx/felling_palmtree.ogg"))
        };

        ProgressForm.progress(1f / num_progress);

        building_hit_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/impact_wood1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/impact_wood2.ogg")), Resources.findResource(new AudioFile(
                                "/sfx/impact_wood3.ogg")), Resources.findResource(new AudioFile(
                                        "/sfx/impact_wood4.ogg"))
        };

        gas_sound = Resources.findResource(new AudioFile("/sfx/gas.ogg"));
        bubbling_sound = Resources.findResource(new AudioFile("/sfx/bubbling.ogg"));
        lightning_sound = Resources.findResource(new AudioFile("/sfx/flash.ogg"));
        cloud_sound = Resources.findResource(new AudioFile("/sfx/crackling_cloud.ogg"));

        armory_sound = Resources.findResource(new AudioFile("/sfx/armory.ogg"));

        building_collapse_sound = Resources.findResource(new AudioFile("/sfx/building_crash.ogg"));

        stun_sound = new Audio[]{Resources.findResource(new AudioFile("/sfx/lur_stun1.ogg")), Resources.findResource(
                new AudioFile("/sfx/lur_stun2.ogg")), Resources.findResource(new AudioFile("/sfx/lur_stun3.ogg"))
        };

        blast_lur_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/lur_blast1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/lur_blast2.ogg")), Resources.findResource(new AudioFile("/sfx/lur_blast3.ogg"))
        };
        blast_rumble_sound = Resources.findResource(new AudioFile("/sfx/rumble.ogg"));
        blast_blast_sound = Resources.findResource(new AudioFile("/sfx/lurblast.ogg"));

        Audio[] tree_cut_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/axe_cutting_wood1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/axe_cutting_wood2.ogg")), Resources.findResource(new AudioFile(
                                "/sfx/axe_cutting_wood3.ogg")), Resources.findResource(new AudioFile(
                                        "/sfx/axe_cutting_wood4.ogg")), Resources.findResource(new AudioFile(
                                                "/sfx/axe_cutting_wood5.ogg")), Resources.findResource(new AudioFile(
                                                        "/sfx/axe_cutting_wood6.ogg"))
        };

        Audio[] rock_cut_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/axe_cutting_stone1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/axe_cutting_stone2.ogg")), Resources.findResource(new AudioFile(
                                "/sfx/axe_cutting_stone3.ogg")), Resources.findResource(new AudioFile(
                                        "/sfx/axe_cutting_stone4.ogg")), Resources.findResource(new AudioFile(
                                                "/sfx/axe_cutting_stone5.ogg"))
        };

        Audio[] meat_cut_sound = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/impact_meat1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/impact_meat2.ogg")), Resources.findResource(new AudioFile(
                                "/sfx/impact_meat3.ogg")), Resources.findResource(new AudioFile(
                                        "/sfx/impact_meat4.ogg")), Resources.findResource(new AudioFile(
                                                "/sfx/impact_meat5.ogg"))
        };

        ProgressForm.progress(1f / num_progress);
        harvest_sounds.put(TreeSupply.class, tree_cut_sound);
        harvest_sounds.put(RockSupply.class, rock_cut_sound);
        harvest_sounds.put(IronSupply.class, rock_cut_sound);
        harvest_sounds.put(RubberSupply.class, meat_cut_sound);
        harvest_sounds.put(GoldSupply.class, rock_cut_sound);
        harvest_sounds.put(CrystalSupply.class, rock_cut_sound);
        harvest_sounds.put(HerbSupply.class, tree_cut_sound);
        harvest_sounds.put(CoalSupply.class, rock_cut_sound);
        harvest_sounds.put(DiamondSupply.class, rock_cut_sound);

        BuildingTemplate viking_quarters_template = createBuildingTemplate(
                queues,
                Race.BUILDING_QUARTERS,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/quarters.binsprite",
                3.5f, 7f,
                "/geometry/vikings/quarters_halfbuilt.binsprite",
                3.5f, 6f,
                "/geometry/vikings/quarters_start.binsprite",
                5f, 1f,
                22f, .001f, QUARTERS_SIZE, 6f, 9f, 30, QUARTERS_HIT_POINTS,
                new ReproduceUnitContainerFactory(),
                new Abilities(Abilities.REPRODUCE | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f}, 0f, 6f,
                3.65f, .25f, 8f,
                0f, 0f, 0f,
                true,
                i18n("quarters"));
        ProgressForm.progress(1f / num_progress);
        BuildingTemplate viking_armory_template = createBuildingTemplate(
                queues,
                Race.BUILDING_ARMORY,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/armory.binsprite",
                3.5f, 7f,
                "/geometry/vikings/armory_halfbuilt.binsprite",
                3.5f, 6f,
                "/geometry/vikings/armory_start.binsprite",
                5f, 1f,
                22f, .001f, ARMORY_SIZE, 6f, 9f, 30, ARMORY_HIT_POINTS,
                new WorkerUnitContainerFactory(),
                new Abilities(
                        Abilities.SUPPLY_CONTAINER | Abilities.BUILD_ARMIES | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f}, 0f, 6f,
                0f, 2.25f, 10f,
                .25f, -2.8f, 13.1f,
                true,
                i18n("armory"));
        ProgressForm.progress(1f / num_progress);
        BuildingTemplate viking_tower_template = createBuildingTemplate(
                queues,
                Race.BUILDING_TOWER,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/tower.binsprite",
                1.25f, 11f,
                "/geometry/vikings/tower_halfbuilt.binsprite",
                2f, 7f,
                "/geometry/vikings/tower_start.binsprite",
                2.5f, 1f,
                10f, .009f, TOWER_SIZE, 3f, 12f, 20, TOWER_HIT_POINTS,
                new MountUnitContainerFactory(),
                new Abilities(Abilities.ATTACK | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 2f, 7.5f}, 9.55f, 2.5f,
                .85f, .85f, 9.5f,
                0f, 0f, 0f,
                true,
                i18n("tower"));
        ProgressForm.progress(1f / num_progress);
        BuildingTemplate native_quarters_template = createBuildingTemplate(
                queues,
                Race.BUILDING_QUARTERS,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/quarters.binsprite",
                4f, 8f,
                "/geometry/natives/quarters_halfbuilt.binsprite",
                4f, 6f,
                "/geometry/natives/quarters_start.binsprite",
                5f, 1f,
                16f, .004f, QUARTERS_SIZE, 6f, 9f, 30, QUARTERS_HIT_POINTS,
                new ReproduceUnitContainerFactory(),
                new Abilities(Abilities.REPRODUCE | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f}, 0f, 6f,
                -1.15f, -.77f, 11f,
                0f, 0f, 0f,
                false,
                i18n("quarters"));
        ProgressForm.progress(1f / num_progress);
        BuildingTemplate native_armory_template = createBuildingTemplate(
                queues,
                Race.BUILDING_ARMORY,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/armory.binsprite",
                4f, 8f,
                "/geometry/natives/armory_halfbuilt.binsprite",
                4f, 6f,
                "/geometry/natives/armory_start.binsprite",
                5f, 1f,
                16f, .004f, ARMORY_SIZE, 6f, 9f, 30, ARMORY_HIT_POINTS,
                new WorkerUnitContainerFactory(),
                new Abilities(
                        Abilities.SUPPLY_CONTAINER | Abilities.BUILD_ARMIES | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f}, 0f, 6f,
                0f, -.4f, 12f,
                0f, -1f, 11.5f,
                false,
                i18n("armory"));
        ProgressForm.progress(1f / num_progress);
        BuildingTemplate native_tower_template = createBuildingTemplate(
                queues,
                Race.BUILDING_TOWER,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/tower.binsprite",
                1f, 14f,
                "/geometry/natives/tower_halfbuilt.binsprite",
                1f, 14f,
                "/geometry/natives/tower_start.binsprite",
                1.5f, 2f,
                5f, .025f, TOWER_SIZE, 3f, 12f, 20, TOWER_HIT_POINTS,
                new MountUnitContainerFactory(),
                new Abilities(Abilities.ATTACK | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 11.5f, 11.5f}, 13f, 2.5f,
                .95f, 0f, 13f,
                0f, 0f, 0f,
                false,
                i18n("tower"));
        ProgressForm.progress(1f / num_progress);

        BuildingTemplate native_ship_template = createBuildingTemplate(
                queues,
                Race.BUILDING_SHIP,
                BuildingTemplate.TYPE_SHIP,
                "/geometry/natives/ship.binsprite",
                3.5f,
                7f,
                "/geometry/natives/ship_halfbuilt.binsprite",
                3.5f,
                6f,
                "/geometry/natives/ship_start.binsprite",
                5f,
                1f,
                22f,
                .001f,
                SHIP_SIZE,
                6f,
                9f,
                100,
                SHIP_HIT_POINTS,
                null,
                new Abilities(
                        Abilities.SUPPLY_CONTAINER | Abilities.SAIL | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f},
                1.9f,
                6f,
                -0.5f,
                0.0f,
                3.1f,
                1.0f,
                0.0f,
                5.0f,
                false,
                Utils.getBundleString(bundle, "ship"));
        ProgressForm.progress(1f / num_progress);

        BuildingTemplate viking_ship_template = createBuildingTemplate(
                queues,
                Race.BUILDING_SHIP,
                BuildingTemplate.TYPE_SHIP,
                "/geometry/vikings/ship.binsprite",
                3.5f,
                7f,
                "/geometry/vikings/ship_halfbuilt.binsprite",
                3.5f,
                6f,
                "/geometry/vikings/ship_start.binsprite",
                5f,
                1f,
                22f,
                .001f,
                SHIP_SIZE,
                6f,
                9f,
                100,
                SHIP_HIT_POINTS,
                null,
                new Abilities(
                        Abilities.SUPPLY_CONTAINER | Abilities.SAIL | Abilities.RALLY_TO | Abilities.TARGET),
                new float[]{0f, 1f, 3f},
                1.9f,
                6f,
                -0.5f,
                0.0f,
                3.1f,
                1.0f,
                0.0f,
                5.0f,
                true,
                Utils.getBundleString(bundle, "ship"));
        ProgressForm.progress(1f / num_progress);

        final float shadow_diameter_warrior = 1.9f;
        final float shadow_diameter_peon = 1.6f;
        final float shadow_diameter_chieftain = 2.2f;
        ProgressForm.progress(1f / num_progress);

        SpriteFile sprite_list_warrior = new SpriteFile("/geometry/vikings/warrior.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);

        SpriteFile sprite_list_chieftain = new SpriteFile("/geometry/vikings/chieftain.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);
        SpriteFile sprite_list_native_chieftain = new SpriteFile("/geometry/natives/chieftain.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        SpriteFile sprite_list_peon = new SpriteFile("/geometry/vikings/peon.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);
        SpriteFile sprite_list_native_peon = new SpriteFile("/geometry/natives/peon.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);
        SpriteFile sprite_list_native_warrior = new SpriteFile("/geometry/natives/warrior.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);
        SpriteFile viking_warrior_axe = new SpriteFile("/geometry/vikings/axe.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);
        SpriteFile native_warrior_spear = new SpriteFile("/geometry/natives/spear.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false);
        ProgressForm.progress(1f / num_progress);

        Audio[] unit_hit_sounds = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/impact_meat1.ogg")), Resources.findResource(new AudioFile(
                        "/sfx/impact_meat2.ogg")), Resources.findResource(new AudioFile(
                                "/sfx/impact_meat3.ogg")), Resources.findResource(new AudioFile(
                                        "/sfx/impact_meat4.ogg")), Resources.findResource(new AudioFile(
                                                "/sfx/impact_meat5.ogg"))
        };
        WeaponFactory viking_warrior_rock_weapon = new ThrowingFactory<>(RockAxeWeapon.class, RockAxeWeapon::new, 0.5f,
                THROW_RANGE, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_ROCK),
                axe_throw_sound,
                unit_hit_sounds);
        WeaponFactory viking_warrior_iron_weapon = new ThrowingFactory<>(IronAxeWeapon.class, IronAxeWeapon::new, 0.75f,
                THROW_RANGE, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_IRON),
                axe_throw_sound,
                unit_hit_sounds);
        WeaponFactory viking_warrior_rubber_weapon = new ThrowingFactory<>(RubberAxeWeapon.class, RubberAxeWeapon::new,
                0.95f, THROW_RANGE, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_RUBBER),
                axe_throw_sound,
                unit_hit_sounds);
        WeaponFactory native_warrior_rock_weapon = new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new,
                0.5f, THROW_RANGE, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK),
                spear_throw_sound,
                unit_hit_sounds);
        WeaponFactory native_warrior_iron_weapon = new ThrowingFactory<>(IronSpearWeapon.class, IronSpearWeapon::new,
                0.75f, THROW_RANGE, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_IRON),
                spear_throw_sound,
                unit_hit_sounds);
        WeaponFactory native_warrior_rubber_weapon = new ThrowingFactory<>(RubberSpearWeapon.class,
                RubberSpearWeapon::new, 0.95f, THROW_RANGE, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_RUBBER),
                spear_throw_sound,
                unit_hit_sounds);

        Audio[] native_chieftain_hit_sounds = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/hit3.ogg")), Resources.findResource(new AudioFile("/sfx/hit4.ogg")), Resources.findResource(
                        new AudioFile("/sfx/hit5.ogg")), Resources.findResource(new AudioFile("/sfx/hit6.ogg"))
        };
        Audio[] viking_chieftain_hit_sounds = new Audio[]{Resources.findResource(new AudioFile(
                "/sfx/hit1.ogg")), Resources.findResource(new AudioFile("/sfx/hit2.ogg")), Resources.findResource(
                        new AudioFile("/sfx/hit6.ogg")), Resources.findResource(new AudioFile("/sfx/hit7.ogg"))
        };

        ProgressForm.progress(1f / num_progress);
        ShadowListKey default_shadow_list = queues.registerSelectableShadowList(DEFAULT_SHADOW_DESC);
        UnitTemplate viking_warrior_rock_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                viking_warrior_rock_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_viking1_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .5f,
                i18n("rock_warrior"),
                1,
                0f, 0f, 2f,
                3,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate viking_warrior_iron_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                viking_warrior_iron_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_viking2_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .7f,
                i18n("iron_warrior"),
                1,
                0f, 0f, 2f,
                5,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate viking_warrior_rubber_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                viking_warrior_rubber_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_RUBBER),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_viking2_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .7f,
                i18n("chicken_warrior"),
                1,
                0f, 0f, 2f,
                10,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_warrior_rock_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                native_warrior_rock_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_native1_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .5f,
                i18n("rock_warrior"),
                1,
                0f, 0f, 2f,
                3,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate native_warrior_iron_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                native_warrior_iron_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_native2_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .7f,
                i18n("iron_warrior"),
                1,
                0f, 0f, 2f,
                5,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate native_warrior_rubber_template = new UnitTemplate(.4f,
                1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW),
                4f,
                native_warrior_rubber_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_RUBBER),
                shadow_diameter_warrior,
                default_shadow_list,
                null,
                death_native2_sound,
                .25f,
                new float[]{1.2f},
                1f,
                .7f,
                i18n("chicken_warrior"),
                1,
                0f, 0f, 2f,
                10,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("natives", "warrior"));
        // Extended rules: Champion (heavy, two iron weapons) and Scout (fast skirmisher, one rock weapon)
        WeaponFactory viking_scout_weapon = new ThrowingFactory<>(RockAxeWeapon.class, RockAxeWeapon::new, 0.5f,
                THROW_RANGE * .75f, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_ROCK),
                axe_throw_sound,
                unit_hit_sounds);
        WeaponFactory native_scout_weapon = new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new, 0.5f,
                THROW_RANGE * .75f, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK),
                spear_throw_sound,
                unit_hit_sounds);
        UnitTemplate viking_champion_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 3.4f, viking_warrior_iron_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.35f}, 1f, .8f, i18n("champion"), CHAMPION_HIT_POINTS,
                0f, 0f, 2.2f, 12,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_champion_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 3.4f, native_warrior_iron_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.35f}, 1f, .8f, i18n("champion"),
                CHAMPION_HIT_POINTS, 0f, 0f, 2.2f, 12,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_scout_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 6f, viking_scout_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .3f, new float[]{1.1f}, 1f, .35f, i18n("scout"), 1,
                0f, 0f, 1.9f, 2,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_scout_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 6f, native_scout_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .3f, new float[]{1.1f}, 1f, .35f, i18n("scout"), 1,
                0f, 0f, 1.9f, 2,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        // Slinger: long-range thrower, frail; Shaman (Natives, heals) / Skald (Vikings, battle songs): aura casters
        WeaponFactory viking_slinger_weapon = new ThrowingFactory<>(RockAxeWeapon.class, RockAxeWeapon::new, 0.5f,
                THROW_RANGE * 1.4f, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_ROCK),
                axe_throw_sound,
                unit_hit_sounds);
        WeaponFactory native_slinger_weapon = new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new, 0.5f,
                THROW_RANGE * 1.4f, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK),
                spear_throw_sound,
                unit_hit_sounds);
        UnitTemplate viking_slinger_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4.2f, viking_slinger_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .3f, new float[]{1.1f}, 1f, .3f, i18n("slinger"), 1,
                0f, 0f, 1.9f, 2,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_slinger_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4.2f, native_slinger_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .3f, new float[]{1.1f}, 1f, .3f, i18n("slinger"), 1,
                0f, 0f, 1.9f, 2,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_shaman_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 3.6f, viking_warrior_rock_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .25f, new float[]{1.2f}, 1f, .5f, i18n("skald"), 2,
                0f, 0f, 2f, 6,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_shaman_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 3.6f, native_warrior_rock_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .25f, new float[]{1.2f}, 1f, .5f, i18n("shaman"), 2,
                0f, 0f, 2f, 6,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        // Melee warriors: keep their weapon and strike up close; tougher than throwers, quicker on their feet (light)
        // or slow and heavily built (heavy); they hack at buildings without missing
        UnitTemplate viking_melee_light_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 5f,
                new MeleeFactory(RockAxeWeapon.class, .85f, 29f / 58f, 1, 2, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .25f, new float[]{1.2f}, 1f, .45f, i18n("axeman"), 2,
                0f, 0f, 2f, 3,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_melee_light_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 5f,
                new MeleeFactory(RockSpearWeapon.class, .85f, 46f / 100f, 1, 2, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .25f, new float[]{1.2f}, 1f, .45f, i18n("club_warrior"),
                2,
                0f, 0f, 2f, 3,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_melee_heavy_template = new UnitTemplate(.45f, 1.3f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 3.8f,
                new MeleeFactory(IronAxeWeapon.class, .85f, 29f / 58f, 2, 4, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.3f}, 1f, .65f, i18n("huscarl"), 4,
                0f, 0f, 2.1f, 8,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_melee_heavy_template = new UnitTemplate(.45f, 1.3f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 3.8f,
                new MeleeFactory(IronSpearWeapon.class, .85f, 46f / 100f, 2, 4, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.3f}, 1f, .65f, i18n("spear_guard"),
                4,
                0f, 0f, 2.1f, 8,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        // Extended rules: the races' own units
        // Natives' Blowgunner: poison darts from a little further off, frail; Vikings' Fire Thrower: burning axes
        WeaponFactory native_blowgun_weapon = new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new, 0.6f,
                THROW_RANGE * 1.15f, 46f / 100f,
                queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK),
                spear_throw_sound,
                unit_hit_sounds);
        WeaponFactory viking_fire_weapon = new ThrowingFactory<>(RockAxeWeapon.class, RockAxeWeapon::new, 0.55f,
                THROW_RANGE, 29f / 58f,
                queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_RUBBER),
                axe_throw_sound,
                unit_hit_sounds);
        UnitTemplate native_unique1_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5.2f, native_blowgun_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .3f, new float[]{1.1f}, 1f, .4f, i18n("blowgunner"), 1,
                0f, 0f, 1.9f, 3,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_unique1_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4.6f, viking_fire_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .25f, new float[]{1.2f}, 1f, .35f, i18n("fire_thrower"), 2,
                0f, 0f, 2f, 4,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // Natives' Jaguar Warrior: quick and deadly up close; Vikings' Berserker: hits harder the more he bleeds
        UnitTemplate native_unique2_template = new UnitTemplate(.4f, 1.25f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 6.2f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 2, 3, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.25f}, 1f, .6f, i18n(
                        "jaguar_warrior"), 5,
                0f, 0f, 2.05f, 9,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_unique2_template = new UnitTemplate(.45f, 1.3f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 5.2f,
                new MeleeFactory(IronAxeWeapon.class, .9f, 29f / 58f, 2, 4, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.3f}, 1f, .3f, i18n("berserker"), 6,
                0f, 0f, 2.1f, 9,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // the arsenal's warriors
        // Crystal Thrower / Crystal Raider: crystal weapons hit hard and splinter onto a second enemy
        WeaponFactory native_crystal_weapon = new ThrowingFactory<>(RubberSpearWeapon.class, RubberSpearWeapon::new,
                0.85f,
                THROW_RANGE * 1.1f, 46f / 100f, queues.register(native_warrior_spear, Race.UNIT_WARRIOR_RUBBER),
                spear_throw_sound, unit_hit_sounds);
        WeaponFactory viking_crystal_weapon = new ThrowingFactory<>(RubberAxeWeapon.class, RubberAxeWeapon::new, 0.85f,
                THROW_RANGE * 1.1f, 29f / 58f, queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_RUBBER),
                axe_throw_sound, unit_hit_sounds);
        UnitTemplate native_crystal_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4f, native_crystal_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .25f, new float[]{1.2f}, 1f, .72f, i18n(
                        "crystal_thrower"), 2,
                0f, 0f, 2f, 12,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_crystal_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4f, viking_crystal_weapon,
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .25f, new float[]{1.2f}, 1f, .72f, i18n("crystal_raider"), 2,
                0f, 0f, 2f, 12,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // Diamond Guard: slow and nearly unbreakable; diamond edges bite into walls
        UnitTemplate native_diamond_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 3.6f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 3, 6, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.35f}, 1f, .8f, i18n("diamond_guard"),
                6,
                0f, 0f, 2.2f, 15,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_diamond_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 3.6f,
                new MeleeFactory(IronAxeWeapon.class, .9f, 29f / 58f, 3, 6, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.35f}, 1f, .8f, i18n("diamond_guard"), 6,
                0f, 0f, 2.2f, 15,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // Natives' Dart Master: the longest reach, darts that poison and numb, frail; Vikings' Shield Maiden: turns
        // thrown weapons aside and holds the line
        WeaponFactory native_dart_weapon = new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new, 0.7f,
                THROW_RANGE * 1.35f, 46f / 100f, queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK),
                spear_throw_sound, unit_hit_sounds);
        UnitTemplate native_unique3_template = new UnitTemplate(.35f, 1.1f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 4.8f, native_dart_weapon,
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .3f, new float[]{1.1f}, 1f, .4f, i18n("dart_master"), 1,
                0f, 0f, 1.9f, 7,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_unique3_template = new UnitTemplate(.42f, 1.25f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.2f,
                new MeleeFactory(IronAxeWeapon.class, .85f, 29f / 58f, 2, 3, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .25f, new float[]{1.25f}, 1f, .7f, i18n("shield_maiden"), 5,
                0f, 0f, 2.05f, 9,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // the gods (TT2): one of each per tribe, trained at the armory once the race hall stands; they grow with every
        // kill (GodPowers). Minor: tougher than a chieftain; major: bigger still, with powers and the weather at its call
        UnitTemplate native_minor_god_template = new UnitTemplate(.55f, 1.6f, // the Jaguar Spirit, a pouncing hunter
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 6.4f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 3, 5, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior * 1.3f,
                default_shadow_list, null, death_native2_sound, .1f, new float[]{1.6f}, 1.3f, .55f, i18n(
                        "jaguar_spirit"), 45,
                0f, 0f, 2.6f, 30,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_minor_god_template = new UnitTemplate(.55f, 1.6f, // the Valkyrie, a spear from above
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5.4f,
                new ThrowingFactory<>(IronAxeWeapon.class, IronAxeWeapon::new, .9f, THROW_RANGE * 1.2f, 29f / 58f,
                        queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_IRON), axe_throw_sound, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior * 1.3f,
                default_shadow_list,
                null, death_viking2_sound, .1f, new float[]{1.6f}, 1.3f, .55f, i18n("valkyrie"), 45,
                0f, 0f, 2.6f, 30,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_major_god_template = new UnitTemplate(.8f, 2.4f, // the Great Tiki
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.2f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 5, 10, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior * 1.9f,
                default_shadow_list, null, death_native2_sound, .05f, new float[]{2.4f}, 2f, .6f, i18n("great_tiki"),
                80,
                0f, 0f, 3.6f, 60,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_major_god_template = new UnitTemplate(.8f, 2.4f, // the Thunder Lord
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.2f,
                new MeleeFactory(IronAxeWeapon.class, .9f, 29f / 58f, 5, 10, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior * 1.9f,
                default_shadow_list,
                null, death_viking2_sound, .05f, new float[]{2.4f}, 2f, .6f, i18n("thunder_lord"), 80,
                0f, 0f, 3.6f, 60,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // Zombies mode: the risen dead - slow, hard-hitting, mindless; a brute (a risen special unit) also breaks walls
        UnitTemplate native_zombie_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 2.4f,
                new MeleeFactory(RockSpearWeapon.class, .9f, 46f / 100f, 3, 0, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .4f, new float[]{1.2f}, 1f, .3f, i18n("zombie"), 2,
                0f, 0f, 2f, 2,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_zombie_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 2.4f,
                new MeleeFactory(RockAxeWeapon.class, .9f, 29f / 58f, 3, 0, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .4f, new float[]{1.2f}, 1f, .3f, i18n("zombie"), 2,
                0f, 0f, 2f, 2,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_zombie_brute_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 2.8f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 4, 4, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .35f, new float[]{1.35f}, 1f, .4f, i18n("zombie_brute"),
                4,
                0f, 0f, 2.2f, 5,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_zombie_brute_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 2.8f,
                new MeleeFactory(IronAxeWeapon.class, .9f, 29f / 58f, 4, 4, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .35f, new float[]{1.35f}, 1f, .4f, i18n("zombie_brute"), 4,
                0f, 0f, 2.2f, 5,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate viking_peon_template = new UnitTemplate(.4f,
                1.1f,
                new Abilities(Abilities.BUILD | Abilities.HARVEST | Abilities.ATTACK | Abilities.TARGET),
                5f,
                new InstantHitFactory(1 / 5f, 0f, 11f / 38f, unit_hit_sounds),
                queues.register(sprite_list_peon),
                shadow_diameter_peon,
                default_shadow_list,
                new UnitSupplyContainerFactory(MAX_UNIT_RESOURCES, viking_supply_sprite_lists),
                death_peon_sound,
                .25f,
                new float[]{.7f},
                1f,
                0f,
                i18n("peon"),
                1,
                .1f, 0f, 1.75f,
                1,
                RegistryItems.slots(queues, "vikings", "peon", RegistryItems.DEFAULT_TEXTURE),
                RegistryItems.defaultSlots("vikings", "peon"));
        UnitTemplate native_peon_template = new UnitTemplate(.4f,
                1.1f,
                new Abilities(Abilities.BUILD | Abilities.HARVEST | Abilities.ATTACK | Abilities.TARGET),
                5f,
                new InstantHitFactory(1 / 5f, 0f, 51f / 83f, unit_hit_sounds),
                queues.register(sprite_list_native_peon),
                shadow_diameter_peon,
                default_shadow_list,
                new UnitSupplyContainerFactory(MAX_UNIT_RESOURCES, native_supply_sprite_lists),
                death_peon_sound,
                .25f,
                new float[]{.7f},
                1f,
                0f,
                i18n("peon"),
                1,
                0f, 0f, 1.75f,
                1,
                RegistryItems.slots(queues, "natives", "peon", RegistryItems.DEFAULT_TEXTURE),
                RegistryItems.defaultSlots("natives", "peon"));
        UnitTemplate viking_chieftain_template = new UnitTemplate(.4f,
                1.4f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MAGIC),
                4f,
                new InstantHitFactory(3 / 4f, 0f, 75f / 119f, viking_chieftain_hit_sounds),
                queues.register(sprite_list_chieftain),
                shadow_diameter_chieftain,
                default_shadow_list,
                null,
                death_viking2_sound,
                .15f,
                new float[]{1.7f},
                1f,
                0.5f,
                i18n("chieftain"),
                VIKING_CHIEFTAIN_HIT_POINTS,
                -.07f, .312f, 2.7f,
                40,
                RegistryItems.slots(queues, "vikings", "chieftain", RegistryItems.DEFAULT_TEXTURE),
                RegistryItems.defaultSlots("vikings", "chieftain"));
        UnitTemplate native_chieftain_template = new UnitTemplate(.4f,
                1.4f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MAGIC),
                4f,
                new InstantHitFactory(3 / 4f, 0f, 75f / 129f, native_chieftain_hit_sounds),
                queues.register(sprite_list_native_chieftain),
                shadow_diameter_chieftain,
                default_shadow_list,
                null,
                death_native2_sound,
                .15f,
                new float[]{1.7f},
                1f,
                0.5f,
                i18n("chieftain"),
                NATIVE_CHIEFTAIN_HIT_POINTS,
                .878f, .151f, 2.8f,
                40,
                RegistryItems.slots(queues, "natives", "chieftain", RegistryItems.DEFAULT_TEXTURE),
                RegistryItems.defaultSlots("natives", "chieftain"));

        MagicFactory[] native_magic = new MagicFactory[NUM_MAGIC];
        native_magic[INDEX_MAGIC_POISON] = new PoisonFogFactory(0.9f, 0f, 0.55f, 40f, .5f, 2f, 20f, 10, 5f, 80f / 224f,
                163f / 224f);
        native_magic[INDEX_MAGIC_LIGHTNING] = new LightningCloudFactory(0.9f, 0f, 0.55f, 45f, 1f, 8f, 1f, 30, 18f, 5f,
                80f / 224f, 163f / 224f);
        native_magic[INDEX_MAGIC_CONVERT] = new ConvertFactory(0.9f, 0f, 30f, 5f, 80f / 224f, 163f / 224f, true); // natives' Convert cannot affect enemy chieftains by default; change to true to allow it

        MagicFactory[] viking_magic = new MagicFactory[NUM_MAGIC];
        viking_magic[INDEX_MAGIC_STUN] = new StunFactory(2.57f, 0f, 3.8f, 38f, 30f, 10f, 6f, 57f / 159f, 100f / 159f);
        viking_magic[INDEX_MAGIC_BLAST] = new SonicBlastFactory(2.57f, 0f, 3.8f, 45f, 17f, 2f, 150, 30, .8f, 6f,
                57f / 159f, 100f / 159f);
        viking_magic[INDEX_MAGIC_CONVERT] = new ConvertFactory(2.57f, 0f, 32f, 5f, 57f / 159f, 100f / 159f, true); // vikings' Convert cannot affect enemy chieftains by default; change to true to allow it
        // Extended rules: 4th spell (radius, seconds, speed x, +range, attack speed x, combat x, heal)
        native_magic[INDEX_MAGIC_RALLY] = new RallyMagicFactory(24f, 10f, 1.15f, 2f, 1.2f, 1.35f, 60, false, 5f,
                80f / 224f, 163f / 224f);
        // 5th spell: Natives' Ancestor Shield (much harder to hit), Vikings' Berserk (fast, furious, reckless)
        native_magic[INDEX_MAGIC_GUARD] = new RallyMagicFactory(20f, 7f, .9f, 0f, 1f, 2.4f, 1, false, 5f,
                80f / 224f, 163f / 224f, new org.joml.Vector4f(.55f, .75f, 1f, 1f));
        viking_magic[INDEX_MAGIC_RALLY] = new RallyMagicFactory(24f, 8f, 1.35f, 1f, 1.4f, 1.25f, 0, true, 6f,
                57f / 159f, 100f / 159f);
        viking_magic[INDEX_MAGIC_GUARD] = new RallyMagicFactory(20f, 7f, 1.25f, 0f, 1.8f, .8f, 0, true, 6f,
                57f / 159f, 100f / 159f, new org.joml.Vector4f(1f, .25f, .2f, 1f));
        // Extended rules: 6th spell, paid with crystals (radius, seconds)
        native_magic[INDEX_MAGIC_ELEMENT] = new ElementalMagicFactory(14f, 8f, false, 5f, 80f / 224f, 163f / 224f);
        viking_magic[INDEX_MAGIC_ELEMENT] = new ElementalMagicFactory(12f, 6f, true, 6f, 57f / 159f, 100f / 159f);

        ProgressForm.progress(1f / num_progress);
        GUIIcons icons = GUIIcons.getIcons();
        BuildingTemplate native_palisade_template = createBuildingTemplate(queues, Race.BUILDING_PALISADE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/tower_start.binsprite", 1.5f, 2.5f,
                "/geometry/natives/tower_start.binsprite", 1.5f, 2f,
                "/geometry/natives/tower_start.binsprite", 1.5f, 1f,
                6f, .02f, PALISADE_SIZE, 2f, 4f, 8, PALISADE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 1f, 2f}, 0f, 2.5f,
                0f, 0f, 2.5f,
                0f, 0f, 0f,
                false,
                i18n("palisade"));
        BuildingTemplate native_shrine_template = createBuildingTemplate(queues, Race.BUILDING_SHRINE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/tower_halfbuilt.binsprite", 2f, 7f,
                "/geometry/natives/tower_start.binsprite", 2f, 3f,
                "/geometry/natives/tower_start.binsprite", 2.5f, 1f,
                10f, .009f, SHRINE_SIZE, 3f, 8f, 16, SHRINE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                false,
                i18n("shrine"));
        BuildingTemplate viking_palisade_template = createBuildingTemplate(queues, Race.BUILDING_PALISADE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/tower_start.binsprite", 1.5f, 2.5f,
                "/geometry/vikings/tower_start.binsprite", 1.5f, 2f,
                "/geometry/vikings/tower_start.binsprite", 1.5f, 1f,
                6f, .02f, PALISADE_SIZE, 2f, 4f, 8, PALISADE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 1f, 2f}, 0f, 2.5f,
                0f, 0f, 2.5f,
                0f, 0f, 0f,
                true,
                i18n("palisade"));
        BuildingTemplate viking_shrine_template = createBuildingTemplate(queues, Race.BUILDING_SHRINE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/tower_halfbuilt.binsprite", 2f, 7f,
                "/geometry/vikings/tower_start.binsprite", 2f, 3f,
                "/geometry/vikings/tower_start.binsprite", 2.5f, 1f,
                10f, .009f, SHRINE_SIZE, 3f, 8f, 16, SHRINE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                true,
                i18n("shrine"));
        BuildingTemplate native_hall_template = createBuildingTemplate(queues, Race.BUILDING_HALL,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/tower_halfbuilt.binsprite", 2.5f, 6f,
                "/geometry/natives/tower_start.binsprite", 2.5f, 3f,
                "/geometry/natives/tower_start.binsprite", 2.5f, 1f,
                10f, .009f, HALL_SIZE, 3f, 8f, 16, HALL_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                false,
                i18n("spirit_lodge"));
        BuildingTemplate viking_hall_template = createBuildingTemplate(queues, Race.BUILDING_HALL,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/tower_halfbuilt.binsprite", 2.5f, 6f,
                "/geometry/vikings/tower_start.binsprite", 2.5f, 3f,
                "/geometry/vikings/tower_start.binsprite", 2.5f, 1f,
                10f, .009f, HALL_SIZE, 3f, 8f, 16, HALL_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                true,
                i18n("mead_hall"));
        // the arsenal: the Forge (diamond weapons, faster crafting nearby) and the War Totem / Rune Stone
        BuildingTemplate natives_forge_template = createBuildingTemplate(queues, Race.BUILDING_FORGE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/armory_halfbuilt.binsprite", 2.5f, 6f,
                "/geometry/natives/armory_start.binsprite", 2.5f, 3f,
                "/geometry/natives/armory_start.binsprite", 2.5f, 1f,
                8f, .009f, FORGE_SIZE, 3f, 8f, 16, FORGE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                false,
                i18n("crystal_forge"));
        BuildingTemplate natives_totem_template = createBuildingTemplate(queues, Race.BUILDING_TOTEM,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/tower_start.binsprite", 1.2f, 3f,
                "/geometry/natives/tower_start.binsprite", 1.2f, 1.5f,
                "/geometry/natives/tower_start.binsprite", 1.2f, 1f,
                6f, .02f, TOTEM_SIZE, 1.5f, 4f, 8, TOTEM_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 1f, 2f}, 0f, 2.5f,
                0f, 0f, 2.5f,
                0f, 0f, 0f,
                false,
                i18n("war_totem"));
        BuildingTemplate vikings_forge_template = createBuildingTemplate(queues, Race.BUILDING_FORGE,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/armory_halfbuilt.binsprite", 2.5f, 6f,
                "/geometry/vikings/armory_start.binsprite", 2.5f, 3f,
                "/geometry/vikings/armory_start.binsprite", 2.5f, 1f,
                8f, .009f, FORGE_SIZE, 3f, 8f, 16, FORGE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 5f}, 0f, 2.5f,
                0f, 0f, 6f,
                0f, 0f, 0f,
                true,
                i18n("rune_forge"));
        // the Natives' armory and the Vikings' Rune Forge are drawn smaller than the full round footprint: a rounded
        // diamond, so no blocked ground shows round them
        native_armory_template.setCompactFootprint(true);
        vikings_forge_template.setCompactFootprint(true);
        BuildingTemplate vikings_totem_template = createBuildingTemplate(queues, Race.BUILDING_TOTEM,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/tower_start.binsprite", 1.2f, 3f,
                "/geometry/vikings/tower_start.binsprite", 1.2f, 1.5f,
                "/geometry/vikings/tower_start.binsprite", 1.2f, 1f,
                6f, .02f, TOTEM_SIZE, 1.5f, 4f, 8, TOTEM_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 1f, 2f}, 0f, 2.5f,
                0f, 0f, 2.5f,
                0f, 0f, 0f,
                true,
                i18n("rune_stone"));
        // the Dock (ship upgrades, repairs) and the Market (trade, gifts)
        BuildingTemplate natives_dock_template = createBuildingTemplate(queues, Race.BUILDING_DOCK,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/dock.binsprite", 4.5f, 5f,
                "/geometry/natives/dock_halfbuilt.binsprite", 4.5f, 3f,
                "/geometry/natives/dock_start.binsprite", 4.5f, 1f,
                8f, .009f, DOCK_SIZE, 3f, 6f, 16, DOCK_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 4f}, 0f, 2.5f,
                0f, 0f, 5f,
                0f, 0f, 0f,
                false,
                i18n("dock"));
        BuildingTemplate natives_market_template = createBuildingTemplate(queues, Race.BUILDING_MARKET,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/natives/quarters_start.binsprite", 2.5f, 5f,
                "/geometry/natives/quarters_start.binsprite", 2.5f, 3f,
                "/geometry/natives/quarters_start.binsprite", 2.5f, 1f,
                8f, .009f, MARKET_SIZE, 3f, 6f, 16, MARKET_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 4f}, 0f, 2.5f,
                0f, 0f, 5f,
                0f, 0f, 0f,
                false,
                i18n("market"));
        BuildingTemplate vikings_dock_template = createBuildingTemplate(queues, Race.BUILDING_DOCK,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/dock.binsprite", 4.5f, 5f,
                "/geometry/vikings/dock_halfbuilt.binsprite", 4.5f, 3f,
                "/geometry/vikings/dock_start.binsprite", 4.5f, 1f,
                8f, .009f, DOCK_SIZE, 3f, 6f, 16, DOCK_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 4f}, 0f, 2.5f,
                0f, 0f, 5f,
                0f, 0f, 0f,
                true,
                i18n("dock"));
        BuildingTemplate vikings_market_template = createBuildingTemplate(queues, Race.BUILDING_MARKET,
                BuildingTemplate.TYPE_BUILDING,
                "/geometry/vikings/quarters_start.binsprite", 2.5f, 5f,
                "/geometry/vikings/quarters_start.binsprite", 2.5f, 3f,
                "/geometry/vikings/quarters_start.binsprite", 2.5f, 1f,
                8f, .009f, MARKET_SIZE, 3f, 6f, 16, MARKET_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, 2f, 4f}, 0f, 2.5f,
                0f, 0f, 5f,
                0f, 0f, 0f,
                true,
                i18n("market"));
        // a rounded diamond as well: closer to the water than a full disc could get
        natives_dock_template.setCompactFootprint(true);
        vikings_dock_template.setCompactFootprint(true);
        BuildingTemplate natives_bridge_template = createBuildingTemplate(queues, Race.BUILDING_BRIDGE,
                BuildingTemplate.TYPE_BRIDGE,
                "/geometry/natives/tower_start.binsprite", 2f, 1f,
                "/geometry/natives/tower_start.binsprite", 2f, 1f,
                "/geometry/natives/tower_start.binsprite", 2f, .5f,
                6f, .02f, PALISADE_SIZE, 2f, 4f, 8, BRIDGE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, .5f, 1f}, 0f, 2.5f,
                0f, 0f, 1f,
                0f, 0f, 0f,
                false,
                i18n("bridge"));
        BuildingTemplate vikings_bridge_template = createBuildingTemplate(queues, Race.BUILDING_BRIDGE,
                BuildingTemplate.TYPE_BRIDGE,
                "/geometry/vikings/tower_start.binsprite", 2f, 1f,
                "/geometry/vikings/tower_start.binsprite", 2f, 1f,
                "/geometry/vikings/tower_start.binsprite", 2f, .5f,
                6f, .02f, PALISADE_SIZE, 2f, 4f, 8, BRIDGE_HIT_POINTS,
                new EmptyUnitContainerFactory(),
                new Abilities(Abilities.TARGET),
                new float[]{0f, .5f, 1f}, 0f, 2.5f,
                0f, 0f, 1f,
                0f, 0f, 0f,
                true,
                i18n("bridge"));
        // the elites (TT2): few at a time, they learn passives as they fight (ElitePowers)
        // Eagle Knight / Jarl: a heavy fighter; Hawk Eye / Huntress: the longest throw; War Drummer / Horn Bearer: drives
        // the warriors around him on
        UnitTemplate native_elite1_template = new UnitTemplate(.42f, 1.3f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 5.2f,
                new MeleeFactory(IronSpearWeapon.class, .9f, 46f / 100f, 3, 4, unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.3f}, 1f, .65f, i18n("eagle_knight"),
                7,
                0f, 0f, 2.1f, 14,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_elite1_template = new UnitTemplate(.45f, 1.35f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.8f,
                new MeleeFactory(IronAxeWeapon.class, .9f, 29f / 58f, 3, 5, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.35f}, 1f, .65f, i18n("jarl"), 8,
                0f, 0f, 2.15f, 14,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_elite2_template = new UnitTemplate(.38f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5.2f,
                new ThrowingFactory<>(IronSpearWeapon.class, IronSpearWeapon::new, .85f, THROW_RANGE * 1.3f, 46f / 100f,
                        queues.register(native_warrior_spear, Race.UNIT_WARRIOR_IRON), spear_throw_sound,
                        unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .25f, new float[]{1.2f}, 1f, .5f, i18n("hawk_eye"), 4,
                0f, 0f, 2f, 12,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_elite2_template = new UnitTemplate(.4f, 1.22f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5f,
                new ThrowingFactory<>(IronAxeWeapon.class, IronAxeWeapon::new, .85f, THROW_RANGE * 1.25f, 29f / 58f,
                        queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_IRON), axe_throw_sound, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_IRON), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .25f, new float[]{1.22f}, 1f, .5f, i18n("huntress"), 4,
                0f, 0f, 2f, 12,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_IRON),
                RegistryItems.defaultSlots("vikings", "warrior"));
        UnitTemplate native_elite3_template = new UnitTemplate(.38f, 1.15f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5.4f,
                new ThrowingFactory<>(RockSpearWeapon.class, RockSpearWeapon::new, .6f, THROW_RANGE * .9f, 46f / 100f,
                        queues.register(native_warrior_spear, Race.UNIT_WARRIOR_ROCK), spear_throw_sound,
                        unit_hit_sounds),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list, null, death_native1_sound, .3f, new float[]{1.15f}, 1f, .5f, i18n("war_drummer"),
                4,
                0f, 0f, 1.95f, 10,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_elite3_template = new UnitTemplate(.4f, 1.2f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.THROW), 5.2f,
                new ThrowingFactory<>(RockAxeWeapon.class, RockAxeWeapon::new, .6f, THROW_RANGE * .9f, 29f / 58f,
                        queues.register(viking_warrior_axe, Race.UNIT_WARRIOR_ROCK), axe_throw_sound, unit_hit_sounds),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_ROCK), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking1_sound, .3f, new float[]{1.2f}, 1f, .5f, i18n("horn_bearer"), 4,
                0f, 0f, 2f, 10,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_ROCK),
                RegistryItems.defaultSlots("vikings", "warrior"));
        // the chicken whirlers: two chicken weapons, swung round and round - every blow lands on whoever stands close by
        // too (MeleeFactory.spin). Natives' Feather Whirler (spear), Vikings' Whirlwind (axe)
        UnitTemplate native_spinner_template = new UnitTemplate(.42f, 1.25f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.4f,
                new MeleeFactory(RubberSpearWeapon.class, .85f, 46f / 100f, 2, 4, unit_hit_sounds).spin(SPIN_RADIUS, 2,
                        SPIN_VICTIMS),
                queues.register(sprite_list_native_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list, null, death_native2_sound, .2f, new float[]{1.25f}, 1f, .55f, i18n(
                        "feather_whirler"), 8,
                0f, 0f, 2.1f, 12,
                RegistryItems.slots(queues, "natives", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("natives", "warrior"));
        UnitTemplate viking_spinner_template = new UnitTemplate(.42f, 1.25f,
                new Abilities(Abilities.ATTACK | Abilities.TARGET | Abilities.MELEE), 4.2f,
                new MeleeFactory(RubberAxeWeapon.class, .85f, 29f / 58f, 2, 4, unit_hit_sounds).spin(SPIN_RADIUS, 2,
                        SPIN_VICTIMS),
                queues.register(sprite_list_warrior, Race.UNIT_WARRIOR_RUBBER), shadow_diameter_warrior,
                default_shadow_list,
                null, death_viking2_sound, .2f, new float[]{1.25f}, 1f, .55f, i18n("whirlwind"), 8,
                0f, 0f, 2.1f, 12,
                RegistryItems.slots(queues, "vikings", "warrior", Race.UNIT_WARRIOR_RUBBER),
                RegistryItems.defaultSlots("vikings", "warrior"));
        Race natives_race = new Race(native_quarters_template,
                native_armory_template,
                native_tower_template,
                native_ship_template,
                native_palisade_template,
                native_shrine_template,
                native_hall_template,
                natives_forge_template,
                natives_totem_template,
                natives_dock_template,
                natives_market_template,
                natives_bridge_template,
                native_warrior_rock_template,
                native_warrior_iron_template,
                native_warrior_rubber_template,
                native_peon_template,
                native_chieftain_template,
                native_champion_template,
                native_scout_template,
                native_shaman_template,
                native_slinger_template,
                native_melee_light_template,
                native_melee_heavy_template,
                native_unique1_template,
                native_unique2_template,
                native_crystal_template,
                native_diamond_template,
                native_unique3_template,
                native_minor_god_template,
                native_major_god_template,
                native_zombie_template,
                native_zombie_brute_template,
                native_elite1_template,
                native_elite2_template,
                native_elite3_template,
                native_spinner_template,
                queues.register(new SpriteFile("/geometry/natives/rally_point.binsprite",
                        Globals.NO_MIPMAP_CUTOFF,
                        true, true, true, false)),
                icons.getNativeIcons(),
                Resources.findResource(new AudioFile("/sfx/attacknotify_native.ogg")),
                Resources.findResource(new AudioFile("/sfx/buildingnotify_native.ogg")),
                native_magic,
                new NativeChieftainAI(),
                "/music/native.ogg");
        Race vikings_race = new Race(viking_quarters_template,
                viking_armory_template,
                viking_tower_template,
                viking_ship_template,
                viking_palisade_template,
                viking_shrine_template,
                viking_hall_template,
                vikings_forge_template,
                vikings_totem_template,
                vikings_dock_template,
                vikings_market_template,
                vikings_bridge_template,
                viking_warrior_rock_template,
                viking_warrior_iron_template,
                viking_warrior_rubber_template,
                viking_peon_template,
                viking_chieftain_template,
                viking_champion_template,
                viking_scout_template,
                viking_shaman_template,
                viking_slinger_template,
                viking_melee_light_template,
                viking_melee_heavy_template,
                viking_unique1_template,
                viking_unique2_template,
                viking_crystal_template,
                viking_diamond_template,
                viking_unique3_template,
                viking_minor_god_template,
                viking_major_god_template,
                viking_zombie_template,
                viking_zombie_brute_template,
                viking_elite1_template,
                viking_elite2_template,
                viking_elite3_template,
                viking_spinner_template,
                queues.register(new SpriteFile("/geometry/vikings/rally_point.binsprite",
                        Globals.NO_MIPMAP_CUTOFF,
                        true, true, true, false)),
                icons.getVikingIcons(),
                Resources.findResource(new AudioFile("/sfx/attacknotify_viking.ogg")),
                Resources.findResource(new AudioFile("/sfx/buildingnotify_viking.ogg")),
                viking_magic,
                new VikingChieftainAI(),
                "/music/viking.ogg");
        races = new Race[]{natives_race, vikings_race};
        Set<SpriteKey> carried = new HashSet<>(native_supply_sprite_lists.values());
        carried.addAll(viking_supply_sprite_lists.values());
        skins = RegistryItems.skins(queues, races, carried);

        wood_fragment_sprites[0] = queues.register(new SpriteFile("/geometry/misc/wood_2.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false), 0);
        wood_fragment_sprites[1] = queues.register(new SpriteFile("/geometry/misc/wood_3.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        wood_fragment_sprites[2] = queues.register(new SpriteFile("/geometry/misc/wood_4.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        wood_fragment_sprites[3] = queues.register(new SpriteFile("/geometry/misc/wood_5.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));

        treasure_sprites[0] = queues.register(new SpriteFile("/geometry/misc/icon.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        treasure_sprites[1] = queues.register(new SpriteFile("/geometry/misc/treasure_1.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        treasure_sprites[2] = queues.register(new SpriteFile("/geometry/misc/treasure_2.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        treasure_sprites[3] = queues.register(new SpriteFile("/geometry/misc/treasure_3.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        treasure_sprites[4] = queues.register(new SpriteFile("/geometry/misc/treasure_4.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));
        treasure_sprites[5] = queues.register(new SpriteFile("/geometry/misc/treasure_5.binsprite",
                Globals.NO_MIPMAP_CUTOFF,
                true, true, true, false));

        ProgressForm.progress(1f / num_progress);
        ProgressForm.progress(1f / num_progress);
    }

    public @NonNull TextureKey @NonNull [] getSmokeTextures() {
        return smoke_textures;
    }

    public @NonNull TextureKey @NonNull [] getDamageSmokeTextures() {
        return damage_smoke_textures;
    }

    public @NonNull TextureKey @NonNull [] getPoisonTextures() {
        return poison_textures;
    }

    public @NonNull TextureKey getLightningTexture() {
        return lightning_texture;
    }

    public @NonNull TextureKey @NonNull [] getNoteTextures() {
        return note_textures;
    }

    public @NonNull TextureKey @NonNull [] getStarTextures() {
        return star_textures;
    }

    public @NonNull Audio getHarvestSound(Class<? extends Supply> key, @NonNull Random random) {
        Audio[] sounds = harvest_sounds.get(key);
        return sounds[random.nextInt(sounds.length)];
    }

    public @NonNull Audio @NonNull [] getTreeFallSound() {
        return tree_fall_sound;
    }

    public @NonNull Audio getBuildingHitSound(@NonNull Random random) {
        return building_hit_sound[random.nextInt(building_hit_sound.length)];
    }

    public @NonNull Audio getGasSound() {
        return gas_sound;
    }

    public @NonNull Audio getBubblingSound() {
        return bubbling_sound;
    }

    public @NonNull Audio getLightningSound() {
        return lightning_sound;
    }

    public @NonNull Audio getCloudSound() {
        return cloud_sound;
    }

    public @NonNull Audio getStunSound(@NonNull Random random) {
        return stun_sound[random.nextInt(stun_sound.length)];
    }

    public @NonNull Audio getBlastLurSound(@NonNull Random random) {
        return blast_lur_sound[random.nextInt(blast_lur_sound.length)];
    }

    public @NonNull Audio getBlastRumbleSound() {
        return blast_rumble_sound;
    }

    public @NonNull Audio getBlastBlastSound() {
        return blast_blast_sound;
    }

    public @NonNull Audio getArmorySound() {
        return armory_sound;
    }

    public @NonNull Audio getBuildingCollapseSound() {
        return building_collapse_sound;
    }

    public @NonNull Race getRace(int i) {
        return races[i];
    }

    public @NonNull PlayerSkins getSkins(@NonNull String name) {
        return skins.getOrDefault(name, PlayerSkins.NONE);
    }

    public static @NonNull String getRaceName(int i) {
        return race_names[i];
    }

    public static int getNumRaces() {
        return race_names.length;
    }

    public @NonNull SpriteKey @NonNull [] getWoodFragments() {
        return wood_fragment_sprites;
    }

    public @NonNull SpriteKey @NonNull [] getTreasures() {
        return treasure_sprites;
    }
}
