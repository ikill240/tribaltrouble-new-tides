package com.oddlabs.tt.landscape;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.particle.Lightning;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.util.Color;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * New Tides "Weather" option: now and then nature turns on everyone alike. Calm spells alternate with one of ten
 * events, each lasting from 30 seconds to 3 minutes - a thunderstorm (rain, wind and lightning strikes on whatever
 * stands tallest), an earthquake (a main shock and aftershocks: buildings crack, people stumble), a wildfire
 * (spreading from tree to tree, downwind, until rain or the forest's edge stops it), a tsunami (the sea rises over
 * the beaches and drags back whoever stood there), a tornado (a funnel wandering across the island, smashing what it
 * touches, with a gale that throws thrown weapons off course), a hailstorm (hailstones hurt whoever is caught in the
 * open), a blizzard (snow and cold: everyone outdoors moves and works slower, frostbite), a heatwave (slow, tired
 * workers and trees bursting into flame), thick fog (thrown weapons go astray) and a meteor shower (burning rocks
 * smash into the island).
 * Part of the simulation: it runs from the world tick on the match's own random numbers, so every machine sees the
 * same storm. The renderer reads the getters to draw rain, the darkened sky, the shaking camera, fires, the rising
 * water and the funnel.
 */
public final class Weather {
    public static final int CALM = 0;
    public static final int STORM = 1;
    public static final int QUAKE = 2;
    public static final int WILDFIRE = 3;
    public static final int FLOOD = 4;
    public static final int TORNADO = 5;
    public static final int HAIL = 6;
    public static final int BLIZZARD = 7;
    public static final int HEATWAVE = 8;
    public static final int FOG = 9;
    public static final int METEORS = 10;
    public static final int LAST_EVENT = METEORS;
    /** Every event lasts between these (seconds). */
    private static final float EVENT_MIN = 30f;
    private static final float EVENT_MAX = 180f;

    private static final float FIRST_EVENT_MIN = 150f; // seconds of peace at the start of a match
    private static final float FIRST_EVENT_MAX = 240f;
    private static final float CALM_MIN = 110f;
    private static final float CALM_MAX = 230f;

    private static final float STORM_STRIKE_MIN = 2.2f; // seconds between bolts
    private static final float STORM_STRIKE_MAX = 5.5f;
    private static final float BOLT_HEIGHT = 38f;
    private static final float BOLT_UNIT_RADIUS = 2.2f;
    private static final int BOLT_UNIT_DAMAGE = 3;
    private static final float BOLT_BUILDING_RADIUS = 3.5f;
    private static final int BOLT_BUILDING_DAMAGE = 14;
    private static final float BOLT_SHELTER_CHANCE = .3f;
    private static final float BOLT_IGNITE_CHANCE = .45f;
    private static final float LIGHTNING_TIME = .1f;
    private static final Vector4fc DELTA_COLOR = new Vector4f(0f, 0f, 0f, -1f / LIGHTNING_TIME);

    private static final float QUAKE_RADIUS = 48f;
    private static final float QUAKE_PERIOD = .8f;
    private static final int QUAKE_BUILDING_DAMAGE = 7; // at the epicentre, per tremor, at full strength

    private static final int MAX_FIRES = 48;
    private static final float FIRE_SPREAD_PERIOD = 2f;
    private static final float FIRE_SPREAD_RADIUS = 9f;
    private static final float FIRE_SPREAD_CHANCE = .3f;
    private static final float FIRE_HEAT_RADIUS = 4.5f;

    private static final float FLOOD_RISE = 7f;
    private static final float FLOOD_HOLD = 9f;
    private static final float FLOOD_FALL = 9f;

    private static final float TORNADO_SPEED = 3.6f; // m/s
    private static final float TORNADO_UNIT_RADIUS = 4.5f;
    private static final float TORNADO_BUILDING_RADIUS = 6.5f;
    private static final float TORNADO_PERIOD = .5f;

    private final @NonNull World world;
    private final @NonNull Random random;

    private int event = CALM;
    private float event_time;
    private float event_length;
    private float calm_left;
    private int events = 0;

    private float rain; // 0..1, eased
    private float darkness; // 0..1, eased
    private float wind; // 0..1, eased
    private float wind_x = 1f;
    private float wind_y = 0f;
    private float strike_timer;
    private final List<float[]> pending_bolts = new ArrayList<>(); // {delay, x, y, z, sx, sy}

    private float quake_x;
    private float quake_y;
    private float quake_strength;
    private float quake_timer;

    private final List<TreeSupply> fires = new ArrayList<>();
    private final List<float[]> fire_state = new ArrayList<>(); // {burn left, spread timer, heat timer}
    private float blaze; // seconds since this blaze began: fires stop spreading after a minute and only burn out

    private float flood_peak;
    private float flood_level;
    private float flood_dir_x;
    private float flood_dir_y;
    private float flood_tick;

    private float tornado_x;
    private float tornado_y;
    private float tornado_dx;
    private float tornado_dy;
    private float tornado_timer;
    private boolean tornado;

    private float flood_rise = FLOOD_RISE; // the tsunami's phases, scaled to its length
    private float flood_hold = FLOOD_HOLD;
    private float flood_fall = FLOOD_FALL;
    private float shock_time; // the current tremor of an earthquake (main shock or aftershock)
    private float shock_length;
    private float next_shock;
    private float shock_strength;
    private float hazard_timer; // hail, frost and heat strikes
    private final List<float[]> meteors = new ArrayList<>(); // {time to impact, x, y, z, from x, from y}
    private float meteor_timer;

    // what the weather has done, for the probe and the end-of-match stats
    private int units_hit;
    private int buildings_hit;
    private int trees_lost;
    private int sheltered_killed;
    private int meteors_fallen;

    public int getUnitsHit() {
        return units_hit;
    }

    public int getBuildingsHit() {
        return buildings_hit;
    }

    public int getTreesLost() {
        return trees_lost;
    }

    public int getShelteredKilled() {
        return sheltered_killed;
    }

    public int getMeteorsFallen() {
        return meteors_fallen;
    }

    /** False for a weather called up only by the gods (the match's Weather option off): no events of its own. */
    private boolean natural = true;
    /** Where a summoned event is aimed (NaN: anywhere). */
    private float focus_x = Float.NaN;
    private float focus_y = Float.NaN;
    private static final float FOCUS_SPREAD = 18f;
    private static final float FOCUS_TARGETS = 25f;

    /** A weather with no events of its own, for the gods to call up. */
    public static @NonNull Weather summonedOnly(@NonNull World world) {
        Weather w = new Weather(world);
        w.natural = false;
        w.calm_left = Float.MAX_VALUE;
        return w;
    }

    /** A god's event, aimed at (x, y): it replaces whatever is under way. */
    public void summon(int kind, float x, float y) {
        forceEvent(kind);
        focus_x = x;
        focus_y = y;
        if (kind == QUAKE) {
            quake_x = x;
            quake_y = y;
        }
    }

    public boolean isFocused() {
        return !Float.isNaN(focus_x);
    }

    public float getFocusX() {
        return focus_x;
    }

    public float getFocusY() {
        return focus_y;
    }

    /** A lone bolt out of the sky at (x, y), for a god's power (drawing and sound only). */
    public static void bolt(@NonNull World world, float x, float y) {
        RacesResources rr = world.getRacesResources();
        if (rr == null)
            return;
        float z = world.getHeightMap().getNearestHeight(x, y);
        new Lightning(world, new Vector3f(x + 3f, y - 2f, z + BOLT_HEIGHT), new Vector3f(x, y, z), .5f, 15, Color.WHITE,
                DELTA_COLOR, rr.getLightningTexture(), LIGHTNING_TIME, world.getAnimationManagerGameTime());
        world.getAudio().newAudio(new AudioParameters<>(rr.getLightningSound(), x, y, z, AudioPlayer.AUDIO_RANK_MAGIC,
                AudioPlayer.AUDIO_DISTANCE_MAGIC, AudioPlayer.AUDIO_GAIN_LIGHTNING,
                AudioPlayer.AUDIO_RADIUS_LIGHTNING));
    }

    public Weather(@NonNull World world) {
        this.world = world;
        this.random = world.getRandom();
        calm_left = FIRST_EVENT_MIN + random.nextFloat() * (FIRST_EVENT_MAX - FIRST_EVENT_MIN);
        float a = random.nextFloat() * 6.2831855f;
        wind_x = (float) Math.cos(a);
        wind_y = (float) Math.sin(a);
    }

    // ---- what the renderer reads -------------------------------------------------------------------------------

    public int getEvent() {
        return event;
    }

    public float getEventTime() {
        return event_time;
    }

    public float getEventLength() {
        return event_length;
    }

    public float getCalmLeft() {
        return event == CALM ? calm_left : 0f;
    }

    public int getEventCount() {
        return events;
    }

    public float getRain() {
        return rain;
    }

    public float getDarkness() {
        return darkness;
    }

    public float getWind() {
        return wind;
    }

    public float getWindX() {
        return wind_x;
    }

    public float getWindY() {
        return wind_y;
    }

    public float getQuakeX() {
        return quake_x;
    }

    public float getQuakeY() {
        return quake_y;
    }

    public float getQuakeStrength() {
        return event == QUAKE ? shock_strength * quakeEnvelope() : 0f;
    } // the current tremor

    public @NonNull List<TreeSupply> getFires() {
        return fires;
    }

    public float getFloodLevel() {
        return flood_level;
    }

    public float getFloodDirX() {
        return flood_dir_x;
    }

    public float getFloodDirY() {
        return flood_dir_y;
    }

    public boolean hasTornado() {
        return tornado;
    }

    public float getTornadoX() {
        return tornado_x;
    }

    public float getTornadoY() {
        return tornado_y;
    }

    public float getTornadoStrength() {
        return tornado ? Math.min(1f, Math.min(event_time / 4f, (event_length - event_time) / 4f)) : 0f;
    }

    /** How strong the current hail / blizzard / heatwave / fog / meteor shower is, 0..1 (eases in and out). */
    public float getIntensity() {
        return event >= HAIL ? envelope() : event == STORM ? stormEnvelope() : 0f;
    }

    /** Meteors still in the air: {seconds to impact, x, y, ground z, from x, from y}. For the renderer. */
    public @NonNull List<float[]> getMeteors() {
        return meteors;
    }

    /** Thrown weapons fly worse in a gale, hail, a blizzard and thick fog (ExtendedCombat). */
    public float getAccuracyFactor() {
        float k = event >= HAIL ? envelope() : 0f;
        float f = 1f - .22f * wind - (event == FOG ? .35f * k : 0f) - (event == HAIL ? .12f * k : 0f) - (event == BLIZZARD ? .15f * k : 0f);
        return Math.max(.4f, f);
    }

    /** People outdoors move slower in a blizzard or a heatwave (Unit.getMetersPerSecond). */
    public float getSpeedFactor() {
        if (event == BLIZZARD)
            return 1f - .3f * envelope();
        if (event == HEATWAVE)
            return 1f - .15f * envelope();
        return 1f;
    }

    /** Gathering is slower in a blizzard or a heatwave (HarvestBehaviour). */
    public float getHarvestFactor() {
        if (event == BLIZZARD)
            return 1f - .25f * envelope();
        if (event == HEATWAVE)
            return 1f - .15f * envelope();
        return 1f;
    }

    // ---- the clock ----------------------------------------------------------------------------------------------

    public void animate(float t) {
        if (t <= 0f)
            return;
        float k = event >= HAIL ? envelope() : 0f;
        float want_rain = event == STORM ? stormEnvelope() : event == HAIL ? .6f * k : 0f;
        float want_dark = event == STORM ? .85f * stormEnvelope() : event == TORNADO ? .55f * getTornadoStrength() : event == HAIL ? .6f * k : event == BLIZZARD ? .5f * k : event == FOG ? .3f * k : event == METEORS ? .35f * k : 0f;
        float want_wind = event == STORM ? .45f * stormEnvelope() : event == TORNADO ? getTornadoStrength() : event == WILDFIRE ? .3f : event == BLIZZARD ? .8f * k : event == HAIL ? .4f * k : event == HEATWAVE ? .15f * k : 0f;
        rain = ease(rain, want_rain, t * .25f);
        darkness = ease(darkness, want_dark, t * .2f);
        wind = ease(wind, want_wind, t * .3f);

        if (event == CALM) {
            calm_left -= t;
            if (calm_left <= 0f)
                startEvent();
        } else {
            event_time += t;
            switch (event) {
                case STORM -> storm(t);
                case QUAKE -> quake(t);
                case FLOOD -> flood(t);
                case TORNADO -> tornado(t);
                case HAIL -> hail(t);
                case BLIZZARD -> blizzard(t);
                case HEATWAVE -> heatwave(t);
                case METEORS -> meteorShower(t);
                default -> {
                }
            }
            // a wildfire lasts at least half a minute, then until its fires are out (at most its length and a half)
            if (event == WILDFIRE ? (fires.isEmpty() && event_time >= EVENT_MIN)
                    || event_time >= event_length * 1.5f : event_time >= event_length)
                endEvent();
        }
        bolts(t);
        burn(t);
        meteors(t);
    }

    private static float ease(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    private float stormEnvelope() {
        float in = Math.min(1f, event_time / 10f);
        float out = Math.min(1f, Math.max(0f, (event_length - event_time) / 10f));
        return Math.min(in, out);
    }

    /** The current tremor's envelope (main shock or aftershock): up fast, a steady shake, dying away. */
    private float quakeEnvelope() {
        float x = shock_length > 0f ? shock_time / shock_length : 1f; // per tremor
        return x < .15f ? x / .15f : x > .7f ? Math.max(0f, (1f - x) / .3f) : 1f;
    }

    /** Hail, blizzard, heatwave, fog, meteors: 12 s in, 12 s out. */
    private float envelope() {
        float in = Math.min(1f, event_time / 12f);
        float out = Math.min(1f, Math.max(0f, (event_length - event_time) / 12f));
        return Math.min(in, out);
    }

    /** 30 seconds to 3 minutes. */
    private float randomLength() {
        return EVENT_MIN + random.nextFloat() * (EVENT_MAX - EVENT_MIN);
    }

    private void startEvent() {
        boolean north = world.getTerrainType() == com.oddlabs.tt.procedural.Landscape.TerrainType.VIKING;
        // storm, quake, wildfire, tsunami, tornado, hail, blizzard, heatwave, fog, meteors
        int[] weights = {22, 12, 12, hasSea() ? 12 : 0, 14, 12, north ? 16 : 4, north ? 4 : 14, 12, 8};
        int sum = 0;
        for (int w : weights)
            sum += w;
        int roll = random.nextInt(sum);
        int pick = 0;
        while (roll >= weights[pick]) {
            roll -= weights[pick];
            pick++;
        }
        startEvent(pick + 1);
    }

    /** Starts the given event now (STORM .. METEORS), ending the one under way. For tests and the debug key. */
    public void forceEvent(int kind) {
        if (kind < STORM || kind > LAST_EVENT)
            return;
        if (event != CALM)
            endEvent();
        startEvent(kind);
    }

    private void startEvent(int kind) {
        events++;
        event_time = 0f;
        event = kind;
        switch (event) {
            case STORM -> {
                event_length = randomLength();
                strike_timer = 6f;
                float a = random.nextFloat() * 6.2831855f;
                wind_x = (float) Math.cos(a);
                wind_y = (float) Math.sin(a);
            }
            case QUAKE -> {
                event_length = randomLength(); // a main shock and aftershocks (was one 7-14 s quake)
                float[] p = randomLand();
                quake_x = p[0];
                quake_y = p[1];
                quake_strength = .55f + random.nextFloat() * .45f;
                quake_timer = 0f;
                shock_time = 0f;
                shock_length = 8f + random.nextFloat() * 5f;
                shock_strength = quake_strength;
                next_shock = shock_length + 6f + random.nextFloat() * 14f;
            }
            case WILDFIRE -> {
                event_length = randomLength();
                int sparks = 1 + random.nextInt(3);
                for (int i = 0; i < sparks; i++) {
                    float[] p = randomLand();
                    TreeSupply tree = nearestTree(p[0], p[1], 40f);
                    if (tree != null)
                        ignite(tree);
                }
                if (fires.isEmpty())
                    event = CALM; // nothing to burn on this map: try again later
            }
            case FLOOD -> {
                event_length = randomLength();
                flood_rise = event_length * .2f;
                flood_hold = event_length * .55f;
                flood_fall = event_length - flood_rise - flood_hold;
                flood_peak = 2.2f + random.nextFloat() * 1.4f;
                float a = random.nextFloat() * 6.2831855f;
                flood_dir_x = (float) Math.cos(a);
                flood_dir_y = (float) Math.sin(a);
                flood_tick = 0f;
            }
            case TORNADO -> {
                event_length = randomLength();
                float[] p = randomLand();
                tornado_x = p[0];
                tornado_y = p[1];
                float a = random.nextFloat() * 6.2831855f;
                tornado_dx = (float) Math.cos(a);
                tornado_dy = (float) Math.sin(a);
                wind_x = tornado_dx;
                wind_y = tornado_dy;
                tornado_timer = 0f;
                tornado = true;
            }
            case HAIL, BLIZZARD, HEATWAVE, FOG -> {
                event_length = randomLength();
                hazard_timer = 0f;
                float a = random.nextFloat() * 6.2831855f;
                wind_x = (float) Math.cos(a);
                wind_y = (float) Math.sin(a);
            }
            case METEORS -> {
                event_length = randomLength();
                meteor_timer = 4f;
            }
            default -> {
            }
        }
        if (event == CALM)
            calm_left = 30f;
    }

    private void endEvent() {
        event = CALM;
        tornado = false;
        flood_level = 0f;
        quake_strength = 0f;
        shock_strength = 0f;
        focus_x = Float.NaN;
        focus_y = Float.NaN;
        calm_left = natural ? CALM_MIN + random.nextFloat() * (CALM_MAX - CALM_MIN) : Float.MAX_VALUE;
    }

    // ---- thunderstorm -------------------------------------------------------------------------------------------

    private void storm(float t) {
        strike_timer -= t;
        if (strike_timer > 0f)
            return;
        strike_timer = STORM_STRIKE_MIN + random.nextFloat() * (STORM_STRIKE_MAX - STORM_STRIKE_MIN);
        float roll = random.nextFloat();
        float x;
        float y;
        if (roll < .5f) {
            Selectable<?> s = randomTarget();
            if (s == null)
                return;
            x = s.getPositionX();
            y = s.getPositionY();
        } else if (roll < .8f) {
            float[] p = randomLand();
            TreeSupply tree = nearestTree(p[0], p[1], 20f);
            if (tree != null) {
                x = tree.getPositionX();
                y = tree.getPositionY();
            } else {
                x = p[0];
                y = p[1];
            }
        } else {
            float[] p = randomLand();
            x = p[0];
            y = p[1];
        }
        strike(x, y);
    }

    /** A natural bolt: three return strokes down one channel, then the damage where it grounds. */
    private void strike(float x, float y) {
        float z = world.getHeightMap().getNearestHeight(x, y);
        float sx = x + (random.nextFloat() - .5f) * 14f;
        float sy = y + (random.nextFloat() - .5f) * 14f;
        pending_bolts.add(new float[]{0f, x, y, z, sx, sy});
        pending_bolts.add(new float[]{.09f, x, y, z, sx, sy});
        pending_bolts.add(new float[]{.21f, x, y, z, sx, sy});
        RacesResources rr = world.getRacesResources();
        if (rr != null)
            world.getAudio().newAudio(new AudioParameters<>(rr.getLightningSound(), x, y, z,
                    AudioPlayer.AUDIO_RANK_MAGIC, AudioPlayer.AUDIO_DISTANCE_MAGIC * 2f,
                    AudioPlayer.AUDIO_GAIN_LIGHTNING, AudioPlayer.AUDIO_RADIUS_LIGHTNING * 2f));
        Unit arc_from = null;
        for (Selectable<?> s : near(x, y, Math.max(BOLT_UNIT_RADIUS, BOLT_BUILDING_RADIUS))) {
            float dx = s.getPositionX() - x;
            float dy = s.getPositionY() - y;
            float d2 = dx * dx + dy * dy;
            if (s instanceof LandBuilding b) {
                if (d2 < BOLT_BUILDING_RADIUS * BOLT_BUILDING_RADIUS && !b.isDead()) {
                    sheltered_killed += ExtendedCombat.killOccupants(b, null, BOLT_SHELTER_CHANCE, 1);
                    if (!b.isDead())
                        hurt(b, BOLT_BUILDING_DAMAGE, 0f, 1f);
                }
            } else if (s instanceof Unit u && d2 < BOLT_UNIT_RADIUS * BOLT_UNIT_RADIUS && !u.isDead()) {
                hurt(u, BOLT_UNIT_DAMAGE, 0f, 1f);
                arc_from = arc_from == null ? u : arc_from;
            }
        }
        if (arc_from != null) { // the bolt leaps on to whoever touches the struck one
            var hm = world.getHeightMap();
            RacesResources res = world.getRacesResources();
            for (Unit[] arc : ExtendedCombat.chainLightning(world, null, arc_from, BOLT_UNIT_DAMAGE, 3)) {
                units_hit++;
                if (res != null)
                    new Lightning(world, new Vector3f(arc[0].getPositionX(), arc[0].getPositionY(),
                            hm.getNearestHeight(arc[0].getPositionX(), arc[0].getPositionY()) + 1.2f),
                            new Vector3f(arc[1].getPositionX(), arc[1].getPositionY(),
                                    hm.getNearestHeight(arc[1].getPositionX(), arc[1].getPositionY()) + .8f),
                            .2f, 6, Color.WHITE, DELTA_COLOR, res.getLightningTexture(), LIGHTNING_TIME,
                            world.getAnimationManagerGameTime());
            }
        }
        TreeSupply tree = nearestTree(x, y, 2.5f);
        if (tree != null && random.nextFloat() < BOLT_IGNITE_CHANCE * (1f - .6f * rain))
            ignite(tree);
    }

    private void bolts(float t) {
        if (pending_bolts.isEmpty())
            return;
        RacesResources rr = world.getRacesResources();
        for (int i = 0; i < pending_bolts.size(); i++) {
            float[] b = pending_bolts.get(i);
            b[0] -= t;
            if (b[0] > 0f)
                continue;
            pending_bolts.remove(i--);
            if (rr == null)
                continue;
            new Lightning(world, new Vector3f(b[4], b[5], b[3] + BOLT_HEIGHT), new Vector3f(b[1], b[2], b[3]), .5f,
                    15, Color.WHITE, DELTA_COLOR, rr.getLightningTexture(), LIGHTNING_TIME,
                    world.getAnimationManagerGameTime());
        }
    }

    // ---- earthquake ---------------------------------------------------------------------------------------------

    private void quake(float t) {
        // a main shock, then aftershocks near it, weaker each time, until the event is over
        shock_time += t;
        if (event_time >= next_shock && event_time < event_length - 6f) {
            shock_time = 0f;
            shock_length = 5f + random.nextFloat() * 4f;
            shock_strength = quake_strength * (.45f + random.nextFloat() * .35f);
            quake_x += (random.nextFloat() - .5f) * 50f;
            quake_y += (random.nextFloat() - .5f) * 50f;
            float max = world.getHeightMap().getMetersPerWorld() - 10f;
            quake_x = Math.max(10f, Math.min(max, quake_x));
            quake_y = Math.max(10f, Math.min(max, quake_y));
            next_shock = event_time + shock_length + 8f + random.nextFloat() * 16f;
        }
        quake_timer += t;
        if (quake_timer < QUAKE_PERIOD)
            return;
        quake_timer -= QUAKE_PERIOD;
        float strength = shock_strength * quakeEnvelope();
        if (strength <= .05f)
            return;
        float r = QUAKE_RADIUS * (.6f + .4f * strength);
        for (Selectable<?> s : near(quake_x, quake_y, r)) {
            float dx = s.getPositionX() - quake_x;
            float dy = s.getPositionY() - quake_y;
            float k = 1f - (float) Math.sqrt(dx * dx + dy * dy) / r;
            if (k <= 0f || s.isDead())
                continue;
            if (s instanceof LandBuilding b) {
                int damage = Math.round(QUAKE_BUILDING_DAMAGE * strength * k);
                if (damage > 0)
                    hurt(b, damage, 0f, 1f);
                if (!b.isDead() && random.nextFloat() < .05f * strength * k)
                    sheltered_killed += ExtendedCombat.killOccupants(b, null, 1f, 1); // a beam comes down
            } else if (s instanceof Unit u && !u.isMounted()) {
                float roll = random.nextFloat();
                if (roll < .12f * strength * k)
                    u.stun(1.2f);
                else if (roll < .17f * strength * k)
                    hurt(u, 1, 0f, 1f);
            }
        }
        if (random.nextFloat() < .35f * strength) {
            TreeSupply tree = nearestTree(quake_x + (random.nextFloat() - .5f) * r,
                    quake_y + (random.nextFloat() - .5f) * r, 6f);
            if (tree != null) {
                tree.destroyByNature();
                trees_lost++;
            }
        }
    }

    // ---- wildfire -----------------------------------------------------------------------------------------------

    private void ignite(@NonNull TreeSupply tree) {
        if (tree.isDead() || fires.contains(tree) || fires.size() >= MAX_FIRES)
            return;
        if (fires.isEmpty())
            blaze = 0f;
        fires.add(tree);
        fire_state.add(new float[]{11f + random.nextFloat() * 9f, FIRE_SPREAD_PERIOD * random.nextFloat(), 0f});
    }

    public boolean isBurning(@NonNull TreeSupply tree) {
        return fires.contains(tree);
    }

    private void burn(float t) {
        if (fires.isEmpty())
            return;
        blaze += t;
        int n = fires.size();
        for (int i = 0; i < n && i < fires.size(); i++) {
            TreeSupply tree = fires.get(i);
            float[] st = fire_state.get(i);
            st[0] -= t * (1f + 2f * rain); // rain puts fires out sooner
            if (st[0] <= 0f || tree.isDead()) {
                if (!tree.isDead()) {
                    tree.destroyByNature();
                    trees_lost++;
                }
                fires.remove(i);
                fire_state.remove(i);
                i--;
                n--;
                continue;
            }
            st[1] -= t;
            // a lightning fire spreads for a minute; a wildfire for its whole length but the last 15 s
            boolean spreading = event == WILDFIRE ? event_time < Math.max(20f, event_length - 15f) : blaze < 60f;
            if (st[1] <= 0f && spreading) {
                st[1] += FIRE_SPREAD_PERIOD;
                for (TreeSupply other : trees(tree.getPositionX(), tree.getPositionY(), FIRE_SPREAD_RADIUS)) {
                    if (other == tree || other.isDead() || fires.contains(other))
                        continue;
                    float dx = other.getPositionX() - tree.getPositionX();
                    float dy = other.getPositionY() - tree.getPositionY();
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    float downwind = len > 0f ? (dx * wind_x + dy * wind_y) / len : 0f;
                    float chance = FIRE_SPREAD_CHANCE * (1f + wind * 1.5f * downwind) * (1f - .8f * rain);
                    if (random.nextFloat() < chance)
                        ignite(other);
                }
            }
            st[2] -= t;
            if (st[2] <= 0f) {
                st[2] += 1.5f;
                for (Selectable<?> s : near(tree.getPositionX(), tree.getPositionY(), FIRE_HEAT_RADIUS)) {
                    if (s.isDead())
                        continue;
                    if (s instanceof LandBuilding b)
                        b.afflictions().burn(4f, 2, b.getOwner());
                    else if (s instanceof Unit u && !u.isMounted())
                        u.afflictions().burn(3f, 1, u.getOwner());
                }
            }
        }
    }

    // ---- tsunami ------------------------------------------------------------------------------------------------

    private boolean hasSea() {
        return world.getHeightMap().getSeaLevelMeters() > 0f;
    }

    private void flood(float t) {
        float x = event_time;
        float level;
        if (x < flood_rise) // phases scaled to the event's length
            level = (float) Math.sin(x / flood_rise * Math.PI / 2);
        else if (x < flood_rise + flood_hold)
            level = 1f;
        else
            level = Math.max(0f, 1f - (x - flood_rise - flood_hold) / flood_fall);
        flood_level = flood_peak * level;
        flood_tick += t;
        if (flood_tick < 1f)
            return;
        flood_tick -= 1f;
        float sea = world.getHeightMap().getSeaLevelMeters();
        float water = sea + flood_level;
        for (Player p : world.getPlayers()) {
            for (Selectable<?> s : new ArrayList<>(p.getUnits().getSet())) {
                if (s.isDead())
                    continue;
                float ground = world.getHeightMap().getNearestHeight(s.getPositionX(), s.getPositionY());
                float depth = water - ground;
                if (depth <= .25f || ground < sea - .5f)
                    continue; // dry, or out at sea already (ships ride it out)
                if (s instanceof Unit u && !u.isMounted()) {
                    hurt(u, depth > 1f ? 2 : 1, flood_dir_x, flood_dir_y);
                    if (!u.isDead() && depth > .8f && random.nextFloat() < .25f)
                        u.stun(1f);
                } else if (s instanceof LandBuilding b) {
                    hurt(b, depth > 1f ? 5 : 2, 0f, 1f);
                }
            }
        }
    }

    // ---- tornado ------------------------------------------------------------------------------------------------

    private void tornado(float t) {
        // wander: turn a little at random, bounce off the edges and the sea
        float turn = (random.nextFloat() - .5f) * 1.2f * t;
        float c = (float) Math.cos(turn);
        float s = (float) Math.sin(turn);
        float ndx = tornado_dx * c - tornado_dy * s;
        float ndy = tornado_dx * s + tornado_dy * c;
        tornado_dx = ndx;
        tornado_dy = ndy;
        float nx = tornado_x + tornado_dx * TORNADO_SPEED * t;
        float ny = tornado_y + tornado_dy * TORNADO_SPEED * t;
        HeightMap hm = world.getHeightMap();
        float max = hm.getMetersPerWorld() - 8f;
        if (nx < 8f || ny < 8f || nx > max || ny > max || hm.getNearestHeight(nx, ny) < hm.getSeaLevelMeters()) {
            tornado_dx = -tornado_dx;
            tornado_dy = -tornado_dy;
        } else {
            tornado_x = nx;
            tornado_y = ny;
        }
        wind_x = tornado_dx;
        wind_y = tornado_dy;
        tornado_timer += t;
        if (tornado_timer < TORNADO_PERIOD)
            return;
        tornado_timer -= TORNADO_PERIOD;
        float strength = getTornadoStrength();
        if (strength <= .1f)
            return;
        for (Selectable<?> sel : near(tornado_x, tornado_y, TORNADO_BUILDING_RADIUS)) {
            if (sel.isDead())
                continue;
            float dx = sel.getPositionX() - tornado_x;
            float dy = sel.getPositionY() - tornado_y;
            float d2 = dx * dx + dy * dy;
            if (sel instanceof LandBuilding b) {
                sheltered_killed += ExtendedCombat.killOccupants(b, null, .08f * strength, 2);
                if (!b.isDead())
                    hurt(b, Math.max(1, Math.round(9 * strength)), 0f, 1f);
            } else if (sel instanceof Unit u && !u.isMounted() && d2 < TORNADO_UNIT_RADIUS * TORNADO_UNIT_RADIUS) {
                hurt(u, 2, tornado_dx, tornado_dy);
                if (!u.isDead() && random.nextFloat() < .5f)
                    u.stun(1.5f);
            }
        }
        TreeSupply tree = nearestTree(tornado_x, tornado_y, 4f);
        if (tree != null && random.nextFloat() < .6f * strength) {
            tree.destroyByNature();
            trees_lost++;
        }
    }

    // ---- hailstorm, blizzard, heatwave, meteor shower

    /** Units out in the open (not in a tower or a ship). */
    private @NonNull List<Unit> outdoors() {
        List<Unit> list = new ArrayList<>();
        for (Player p : world.getPlayers())
            for (Selectable<?> s : p.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted())
                    list.add(u);
        return list;
    }

    private void hail(float t) {
        hazard_timer += t;
        if (hazard_timer < 1f)
            return;
        hazard_timer -= 1f;
        float k = envelope();
        // a peon has 2 hit points: over a whole hailstorm about one in three people outdoors is hit once
        for (Unit u : outdoors())
            if (random.nextFloat() < .004f * k)
                hurt(u, 1, 0f, 1f);
        for (Player p : world.getPlayers())
            for (Selectable<?> s : new ArrayList<>(p.getUnits().getSet()))
                if (s instanceof LandBuilding b && !b.isDead() && random.nextFloat() < .1f * k)
                    hurt(b, 2, 0f, 1f);
    }

    private void blizzard(float t) {
        hazard_timer += t;
        if (hazard_timer < 3f)
            return;
        hazard_timer -= 3f;
        float k = envelope();
        for (Unit u : outdoors())
            if (random.nextFloat() < .008f * k)
                hurt(u, 1, 0f, 1f); // frostbite: about one in five people outdoors over a long blizzard
        // and now and then a building ices over: brittle until it thaws
        for (Player p : world.getPlayers()) {
            if (ElementalTribe.of(p) && ElementalTribe.frost(p)) {
                continue;
            }
            for (Selectable<?> s : new ArrayList<>(p.getUnits().getSet())) {
                if ((s instanceof LandBuilding b) && !b.isDead() && random.nextFloat() < (0.04f * k)) {
                    b.afflictions().freeze(15f);
                }
            }
        }
    }

    private void heatwave(float t) {
        hazard_timer += t;
        if (hazard_timer < 6f)
            return;
        hazard_timer -= 6f;
        if (random.nextFloat() < .35f * envelope()) { // tinder-dry: a tree bursts into flame somewhere
            float[] p = randomLand();
            TreeSupply tree = nearestTree(p[0], p[1], 30f);
            if (tree != null)
                ignite(tree);
        }
    }

    private void meteorShower(float t) {
        meteor_timer -= t;
        if (meteor_timer > 0f || event_time > event_length - 4f)
            return;
        meteor_timer = 2.5f + random.nextFloat() * 4.5f;
        float x;
        float y;
        Selectable<?> s = random.nextFloat() < .4f ? randomTarget() : null;
        if (s != null) {
            x = s.getPositionX() + (random.nextFloat() - .5f) * 10f;
            y = s.getPositionY() + (random.nextFloat() - .5f) * 10f;
        } else {
            float[] p = randomLand();
            x = p[0];
            y = p[1];
        }
        float max = world.getHeightMap().getMetersPerWorld() - 2f;
        x = Math.max(2f, Math.min(max, x));
        y = Math.max(2f, Math.min(max, y));
        float z = world.getHeightMap().getNearestHeight(x, y);
        float a = random.nextFloat() * 6.2831855f;
        meteors.add(new float[]{2.2f, x, y, z, x + (float) Math.cos(a) * 60f, y + (float) Math.sin(a) * 60f});
    }

    private void meteors(float t) {
        for (int i = 0; i < meteors.size(); i++) {
            float[] m = meteors.get(i);
            m[0] -= t;
            if (m[0] > 0f)
                continue;
            meteors.remove(i--);
            impact(m[1], m[2], m[3]);
        }
    }

    private void impact(float x, float y, float z) {
        meteors_fallen++;
        RacesResources rr = world.getRacesResources();
        if (rr != null)
            world.getAudio().newAudio(new AudioParameters<>(rr.getLightningSound(), x, y, z,
                    AudioPlayer.AUDIO_RANK_MAGIC, AudioPlayer.AUDIO_DISTANCE_MAGIC * 2f,
                    AudioPlayer.AUDIO_GAIN_LIGHTNING, AudioPlayer.AUDIO_RADIUS_LIGHTNING * 2f));
        for (Selectable<?> s : near(x, y, 5f)) {
            if (s.isDead())
                continue;
            float dx = s.getPositionX() - x;
            float dy = s.getPositionY() - y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (s instanceof LandBuilding b) {
                sheltered_killed += ExtendedCombat.killOccupants(b, null, .25f, 1);
                if (!b.isDead())
                    hurt(b, 22, 0f, 1f);
            } else if (s instanceof Unit u && !u.isMounted() && d < 4f) {
                hurt(u, d < 2f ? 4 : 2, d > 0f ? dx / d : 0f, d > 0f ? dy / d : 1f);
                if (!u.isDead())
                    u.stun(1.5f);
            }
        }
        for (TreeSupply tree : trees(x, y, 3.5f)) {
            if (tree.isDead())
                continue;
            if (random.nextFloat() < .5f)
                ignite(tree);
            else {
                tree.destroyByNature();
                trees_lost++;
            }
        }
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private void hurt(@NonNull Selectable<?> s, int damage, float dx, float dy) {
        if (s instanceof Unit)
            units_hit++;
        else
            buildings_hit++;
        Unit.plain_blow = true;
        s.hit(damage, dx, dy, s.getOwner());
        Unit.plain_blow = false;
    }

    private @NonNull List<Selectable<?>> near(float x, float y, float r) {
        var filter = new FindOccupantFilter<>(x, y, r, null, Selectable.genericClass());
        world.getUnitGrid().scan(filter, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        List<Selectable<?>> result = new ArrayList<>();
        for (Selectable<?> s : filter.getResult())
            result.add(s);
        return result;
    }

    private @NonNull List<TreeSupply> trees(float x, float y, float r) {
        TreeScanFilter filter = new TreeScanFilter(x, y, r);
        world.getUnitGrid().scan(filter, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        return filter.getResult();
    }

    private @Nullable TreeSupply nearestTree(float x, float y, float r) {
        TreeSupply best = null;
        float best_d = Float.MAX_VALUE;
        for (TreeSupply tree : trees(x, y, r)) {
            if (tree.isDead())
                continue;
            float dx = tree.getPositionX() - x;
            float dy = tree.getPositionY() - y;
            float d = dx * dx + dy * dy;
            if (d < best_d) {
                best_d = d;
                best = tree;
            }
        }
        return best;
    }

    private float @NonNull [] randomLand() {
        HeightMap hm = world.getHeightMap();
        float size = hm.getMetersPerWorld();
        float sea = hm.getSeaLevelMeters();
        if (!Float.isNaN(focus_x)) { // a summoned event lands around its target
            for (int i = 0; i < 12; i++) {
                float tx = Math.max(10f, Math.min(size - 10f,
                        focus_x + (random.nextFloat() - .5f) * 2f * FOCUS_SPREAD));
                float ty = Math.max(10f, Math.min(size - 10f,
                        focus_y + (random.nextFloat() - .5f) * 2f * FOCUS_SPREAD));
                if (hm.getNearestHeight(tx, ty) > sea + .5f)
                    return new float[]{tx, ty};
            }
            return new float[]{focus_x, focus_y};
        }
        float x = size * .5f;
        float y = size * .5f;
        for (int i = 0; i < 24; i++) {
            float tx = 10f + random.nextFloat() * (size - 20f);
            float ty = 10f + random.nextFloat() * (size - 20f);
            x = tx;
            y = ty;
            if (hm.getNearestHeight(tx, ty) > sea + .5f)
                break;
        }
        return new float[]{x, y};
    }

    private @Nullable Selectable<?> randomTarget() {
        List<Selectable<?>> all = new ArrayList<>();
        for (Player p : world.getPlayers())
            for (Selectable<?> s : p.getUnits().getSet())
                if (!s.isDead() && !(s instanceof Unit u && u.isMounted()) && (Float.isNaN(focus_x) // near a summoned event's target
                        || Math.abs(s.getPositionX() - focus_x) + Math.abs(s.getPositionY() - focus_y) < FOCUS_TARGETS))
                    all.add(s);
        if (all.isEmpty())
            return null;
        // the tallest things draw the lightning: buildings count three times
        int pick = random.nextInt(all.size());
        Selectable<?> s = all.get(pick);
        if (!(s instanceof LandBuilding) && random.nextFloat() < .4f) {
            for (int i = 0; i < 3; i++) {
                Selectable<?> o = all.get(random.nextInt(all.size()));
                if (o instanceof LandBuilding)
                    return o;
            }
        }
        return s;
    }
}
