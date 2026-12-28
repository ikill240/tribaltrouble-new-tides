package com.oddlabs.tt.model;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.model.weapon.Magic;
import com.oddlabs.tt.particle.Emitter;
import com.oddlabs.tt.particle.RandomVelocityEmitter;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.util.StateChecksum;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;

/** A spell round the place where it was cast: at once (freeze, lances, eruption, quake) or a pulse a second. */
public class ElementalSpell implements Magic {

    public static final int DEEP_FREEZE = 0,
            ICE_LANCES = 1,
            WHITEOUT = 2,
            THUNDERSTORM = 3,
            ASH_CLOUD = 4,
            ERUPTION = 5,
            EARTHQUAKE = 6,
            LAVA_FIELD = 7,
            DEEP_WINTER = 8,
            FIRESTORM = 9,
            THUNDERCLAP = 10,
            SKY_SPEARS = 11,
            SKY_WRATH = 12,
            UNDERTOW = 13,
            GEYSERS = 14,
            CLOUDBURST = 15,
            TIDAL_WAVE = 16,
            SANDSTORM = 17,
            STONE_SPIKES = 18,
            ROCKSLIDE = 19;

    public static boolean lasting(int kind) {
        return (kind == WHITEOUT ||
                kind == THUNDERSTORM ||
                kind == ASH_CLOUD ||
                kind == LAVA_FIELD ||
                kind == DEEP_WINTER ||
                kind == SKY_WRATH ||
                kind == UNDERTOW ||
                kind == CLOUDBURST ||
                kind == SANDSTORM ||
                kind == ROCKSLIDE);
    }

    /** It comes down from above (its emitter hangs 9 m up). */
    public static boolean falls(int kind) {
        return (kind == WHITEOUT ||
                kind == THUNDERSTORM ||
                kind == DEEP_WINTER ||
                kind == SKY_WRATH ||
                kind == CLOUDBURST ||
                kind == ROCKSLIDE);
    }

    /** The element a spell is made of (Elements: what it is strong against). */
    public static int elementOf(int kind) {
        switch (kind) {
            case DEEP_FREEZE:
            case ICE_LANCES:
            case WHITEOUT:
            case DEEP_WINTER:
                return ElementalTribe.FROST;
            case ASH_CLOUD:
            case ERUPTION:
            case LAVA_FIELD:
            case FIRESTORM:
                return ElementalTribe.EMBER;
            case THUNDERSTORM:
            case THUNDERCLAP:
            case SKY_SPEARS:
            case SKY_WRATH:
                return ElementalTribe.STORM;
            case UNDERTOW:
            case GEYSERS:
            case CLOUDBURST:
            case TIDAL_WAVE:
                return ElementalTribe.TIDE;
            default:
                return ElementalTribe.STONE;
        }
    }

    final int kind;
    final Player owner;
    final Unit src;
    final float x, y, radius;
    final RandomVelocityEmitter emitter;
    float life, pulse_time;
    boolean done;

    public ElementalSpell(int kind, Unit src, float radius, float duration) {
        this.kind = kind;
        this.src = src;
        this.owner = src.getOwner();
        this.radius = radius;
        this.life = duration;
        x = src.getPositionX();
        y = src.getPositionY();
        float z = src.getPositionZ();
        var world = owner.getWorld();
        var rr = world.getRacesResources();
        boolean falls = falls(kind);
        boolean rises = kind == ERUPTION ||
                kind == LAVA_FIELD ||
                kind == ICE_LANCES ||
                kind == FIRESTORM ||
                kind == GEYSERS ||
                kind == TIDAL_WAVE ||
                kind == STONE_SPIKES;
        Vector4f color;
        float dr = 0f;
        switch (kind) {
            case ERUPTION:
            case LAVA_FIELD:
            case FIRESTORM:
                color = new Vector4f(1f, 0.42f, 0.08f, 6f);
                dr = -0.2f;
                break;
            case ASH_CLOUD:
                color = new Vector4f(0.26f, 0.22f, 0.2f, 5f);
                break;
            case EARTHQUAKE:
            case STONE_SPIKES:
            case ROCKSLIDE:
                color = new Vector4f(0.5f, 0.38f, 0.26f, 6f);
                break;
            case SANDSTORM:
                color = new Vector4f(0.78f, 0.62f, 0.38f, 5f);
                break;
            case THUNDERCLAP:
            case SKY_SPEARS:
                color = new Vector4f(1f, 0.95f, 0.6f, 5f);
                break;
            case UNDERTOW:
            case GEYSERS:
            case TIDAL_WAVE:
                color = new Vector4f(0.35f, 0.72f, 0.86f, 6f);
                break;
            case CLOUDBURST:
                color = new Vector4f(0.45f, 0.62f, 0.78f, 4f);
                break;
            case THUNDERSTORM:
            case SKY_WRATH:
                color = new Vector4f(0.42f, 0.5f, 0.72f, 4f);
                break;
            default:
                color = new Vector4f(0.8f, 0.94f, 1f, 6f);
                break;
        }
        float energy = falls ? 1.8f : rises ? 1.4f : 2.4f;
        float up = falls ? -6f : rises ? 7f : 1.2f,
                pull = falls ? -2f : rises ? -8f : -0.4f;
        boolean thick = kind == ASH_CLOUD ||
                kind == EARTHQUAKE ||
                kind == SANDSTORM ||
                kind == STONE_SPIKES ||
                kind == TIDAL_WAVE ||
                kind == UNDERTOW;
        float size = thick ? 0.9f : kind == THUNDERSTORM || kind == SKY_WRATH ? 0.7f : kind == ROCKSLIDE ? 0.6f : 0.35f;
        float grow = thick ? 0.7f : 0.12f;
        boolean add = kind == ERUPTION || kind == LAVA_FIELD || kind == FIRESTORM || kind == THUNDERCLAP
                || kind == SKY_SPEARS;
        emitter = new RandomVelocityEmitter(
                world,
                new Vector3f(x, y, z + (falls ? 9f : 0.4f)),
                0f,
                0f,
                radius * 0.75f,
                1f,
                0.4f,
                (float) Math.PI,
                -1,
                falls ? 110f : 80f,
                new Vector3f(0f, 0f, up),
                new Vector3f(0f, 0f, pull),
                color,
                new Vector4f(0f, dr, 0f, -color.w() / energy),
                new Vector3f(size, size, size),
                new Vector3f(grow, grow, grow),
                energy,
                1f,
                org.lwjgl.opengl.GL11.GL_SRC_ALPHA,
                add ? org.lwjgl.opengl.GL11.GL_ONE : org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA,
                rr.getSmokeTextures(),
                world.getAnimationManagerGameTime()
        );
        emitter.setFxTag(Emitter.FX_ELEMENTAL + kind, radius);
        world.getAudio().newAudio(
                new AudioParameters(
                        kind == ERUPTION ||
                                kind == EARTHQUAKE ||
                                kind == FIRESTORM ||
                                kind == GEYSERS ||
                                kind == TIDAL_WAVE ||
                                kind == STONE_SPIKES ||
                                kind == ROCKSLIDE ? rr.getBlastRumbleSound() : kind == THUNDERSTORM || kind == SKY_WRATH
                                        || kind == CLOUDBURST
                                        || kind == THUNDERCLAP ? rr.getCloudSound() : kind == ASH_CLOUD
                                                || kind == SANDSTORM
                                                || kind == UNDERTOW ? rr.getGasSound() : rr.getBlastBlastSound(),
                        x,
                        y,
                        z,
                        AudioPlayer.AUDIO_RANK_MAGIC,
                        AudioPlayer.AUDIO_DISTANCE_MAGIC,
                        0.8f,
                        1f,
                        1f
                )
        );
        if (!lasting(kind)) pulse();
    }

    public void animate(float t) {
        life -= t;
        pulse_time += t;
        if (lasting(kind) && pulse_time >= 1f) {
            pulse_time -= 1f;
            pulse();
        }
        if (life <= 0f) interrupt();
    }

    void pulse() {
        var filter = new FindOccupantFilter<>(x, y, radius, src, Selectable.genericClass());
        owner.getWorld().getUnitGrid().scan(filter, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        var foes = new ArrayList<Selectable<?>>();
        for (Selectable<?> s : filter.getResult()) {
            if (s.isDead()) continue;
            if (owner.isEnemy(s.getOwner())) foes.add(s);
            else if (kind == LAVA_FIELD && s instanceof Unit mine) mine.heal(1);
            else if (kind == CLOUDBURST) {
                if (s instanceof Unit wet) {
                    wet.heal(1);
                    if (wet.hasAfflictions()) wet.afflictions().douse();
                } else if (s instanceof LandBuilding house) house.afflictions().douse();
            }
        }
        if (kind == ROCKSLIDE) {
            // four boulders a second, each on somebody or something
            while (foes.size() > 4) foes.remove(owner.getWorld().getRandom().nextInt(foes.size()));
        }
        if (kind == THUNDERSTORM || kind == SKY_SPEARS || kind == SKY_WRATH) {
            // bolts, each on some enemy out in the open: two a second, four, or eight at once
            for (int b = 0; b < (kind == THUNDERSTORM ? 2 : kind == SKY_WRATH ? 4 : 8) && foes.size() > 0; b++) {
                int i = owner.getWorld().getRandom().nextInt(foes.size());
                var s = foes.get(i);
                foes.remove(i);
                if (s instanceof Unit u && !u.isDead() && !u.isMounted()) ElementalTribe.spellBolt(owner, u);
            }
            return;
        }
        for (int i = 0; i < foes.size(); i++) {
            var s = foes.get(i);
            if (s.isDead()) continue;
            float dx = s.getPositionX() - x,
                    dy = s.getPositionY() - y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            ElementalTribe.spellHit(kind, owner, s, len > 0f ? dx / len : 0f, len > 0f ? dy / len : 1f);
        }
    }

    public void interrupt() {
        if (done) return;
        done = true;
        emitter.done();
        owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
    }

    public void updateChecksum(StateChecksum checksum) {
    }
}
