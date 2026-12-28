package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.ElitePowers;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.GodPowers;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.particle.Lightning;
import com.oddlabs.tt.particle.RandomVelocityEmitter;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.util.Color;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * The Chief's Courage gives everybody some metres of reach. Those who carry nothing to throw used to strike people down
 * without anything to be seen. Now a native chieftain calls down lightning and a viking one blows a blast of wind from
 * his lur, either on up to three enemies; the diamond guards and the elites strike the ground so that it breaks open in
 * front of them; berserkers and shield bearers throw two at once, and everybody else throws the weapon in his hand.
 */
public final class CourageAttacks {

    public static final int MOST = 3;
    public static final float ARM = 1.2f; // so near it is an ordinary blow
    public static final float SPRING = 8f; // the lightning jumps so far
    public static final int BOLT = 3;
    public static final int BOLT_NEXT = 2;
    public static final int WIND = 2;
    public static final int SHOCK = 2;
    public static final int ON_BUILDING = 4;

    /** Answers false when this is a matter for his ordinary weapon. */
    public static boolean strike(Unit src, Selectable<?> target, float factor) {
        if (
            src.getCourageStacks() == 0 ||
                    !src.getOwner().getWorld().isExtended() ||
                    target == null ||
                    target.isDead() ||
                    src.getWeaponFactory().getRange() > 1f
        ) {
            return false;
        }
        boolean vikings = ExtendedCombat.isVikings(src.getOwner());
        boolean chief = src.getAbilities().hasAbilities(Abilities.MAGIC) || src.getGodKind() != GodPowers.NONE;
        if (chief) {
            if (vikings) {
                wind(src, target, factor);
            } else {
                lightning(src, target, factor);
            }
            return true;
        }
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float reach = ARM + target.getSize();
        if (src.isMounted() || dx * dx + dy * dy <= reach * reach) {
            return false;
        }
        int kind = ExtendedCombat.uniqueKind(src);
        if (kind == ExtendedCombat.DIAMOND || src.getEliteKind() != ElitePowers.NONE) {
            shock(src, target, factor);
            return true;
        }
        ThrowingFactory hurl = weaponOf(src);
        if (hurl == null) {
            return false;
        }
        hurl.attack(src, target, factor);
        if (kind == ExtendedCombat.UNIQUE_2 || kind == ExtendedCombat.UNIQUE_3) {
            List<Unit> next = near(src, target, target, SPRING, 1, false);
            hurl.attack(src, next.isEmpty() ? target : next.get(0), 0.8f * factor);
        }
        return true;
    }

    /** The warriors of his tribe who throw what he holds in his hand. */
    private static ThrowingFactory weaponOf(Unit src) {
        Class<?> type = src.getWeaponFactory().getType();
        Race race = src.getOwner().getRace();
        int like = Race.UNIT_WARRIOR_ROCK;
        if (type == IronAxeWeapon.class || type == IronSpearWeapon.class) {
            like = Race.UNIT_WARRIOR_IRON;
        } else if (type == RubberAxeWeapon.class || type == RubberSpearWeapon.class) {
            like = Race.UNIT_WARRIOR_RUBBER;
        }
        return race.getUnitTemplate(like).getWeaponFactory() instanceof ThrowingFactory thrown ? thrown : null;
    }

    /** Up to so many enemies, the nearest to the one struck first; ahead: only those before the attacker. */
    private static List<Unit> near(
            Unit src,
            Selectable<?> from,
            Selectable<?> not,
            float radius,
            int most,
            boolean ahead
    ) {
        World world = src.getOwner().getWorld();
        FindOccupantFilter<Unit> filter = new FindOccupantFilter<>(
                from.getPositionX(),
                from.getPositionY(),
                radius + from.getSize(),
                src,
                Unit.class
        );
        world.getUnitGrid().scan(filter, from.getGridX(), from.getGridY());
        float ax = not.getPositionX() - src.getPositionX();
        float ay = not.getPositionY() - src.getPositionY();
        float a = Math.max(0.01f, (float) Math.sqrt(ax * ax + ay * ay));
        List<Unit> found = new ArrayList<>();
        float[] distance = new float[most];
        for (Unit u : filter.getResult()) {
            if (u == not || u.isDead() || u.isMounted() || !src.getOwner().isEnemy(u.getOwner())) {
                continue;
            }
            if (ahead) {
                float ux = u.getPositionX() - src.getPositionX();
                float uy = u.getPositionY() - src.getPositionY();
                float ul = Math.max(0.01f, (float) Math.sqrt(ux * ux + uy * uy));
                if ((ux * ax + uy * ay) / (ul * a) < 0.8f) {
                    continue;
                }
            }
            float dx = u.getPositionX() - from.getPositionX();
            float dy = u.getPositionY() - from.getPositionY();
            float d = dx * dx + dy * dy;
            int at = found.size();
            while (at > 0 && distance[at - 1] > d) {
                at--;
            }
            if (at >= most) {
                continue;
            }
            if (found.size() == most) {
                found.remove(most - 1);
            }
            for (int i = Math.min(most - 1, found.size()); i > at; i--) {
                distance[i] = distance[i - 1];
            }
            distance[at] = d;
            found.add(at, u);
        }
        return found;
    }

    private static boolean lands(Unit src, Selectable<?> target, float factor) {
        float accuracy = 0.8f + src.getOwner().getHitBonus();
        return (src.getOwner().getWorld().getRandom().nextFloat() < ExtendedCombat.hitChance(src, target, factor,
                accuracy, true, null));
    }

    private static void blow(Unit src, Selectable<?> target, int damage) {
        if (target.isDead()) {
            return;
        }
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float len = Math.max(0.01f, (float) Math.sqrt(dx * dx + dy * dy));
        if (target instanceof Building) {
            damage = ON_BUILDING;
        }
        damage = ExtendedCombat.adjustDamage(src, target, damage);
        target.hit(damage, dx / len, dy / len, src.getOwner());
        ExtendedCombat.afterHit(src, target, damage);
    }

    private static float groundAt(World world, float x, float y) {
        return Math.max(world.getHeightMap().getSeaLevelMeters(), world.getHeightMap().getNearestHeight(x, y));
    }

    // ---- the native chieftain
    private static void lightning(Unit src, Selectable<?> target, float factor) {
        World world = src.getOwner().getWorld();
        float x = src.getPositionX();
        float y = src.getPositionY();
        float z = src.getPositionZ() + 2.4f;
        boolean hit = lands(src, target, factor);
        List<Unit> more = near(src, target, target, SPRING, MOST - 1, false);
        float tx = target.getPositionX();
        float ty = target.getPositionY();
        if (!hit) {
            // into the ground beside him
            tx = tx + 3f * (world.getRandom().nextFloat() - 0.5f);
            ty = ty + 3f * (world.getRandom().nextFloat() - 0.5f);
        }
        float tz = groundAt(world, tx, ty) + (hit ? target.getHitOffsetZ() : 0f);
        bolt(world, x, y, z, tx, ty, tz, 0.35f);
        bolt(world, x, y, z, tx, ty, tz, 0.2f);
        world.getAudio().newAudio(
                new AudioParameters<>(
                        world.getRacesResources().getLightningSound(),
                        tx,
                        ty,
                        tz,
                        AudioPlayer.AUDIO_RANK_MAGIC,
                        AudioPlayer.AUDIO_DISTANCE_MAGIC,
                        AudioPlayer.AUDIO_GAIN_LIGHTNING,
                        AudioPlayer.AUDIO_RADIUS_LIGHTNING
                )
        );
        if (!hit) {
            return;
        }
        blow(src, target, BOLT);
        for (Unit u : more) {
            float ux = u.getPositionX();
            float uy = u.getPositionY();
            float uz = groundAt(world, ux, uy) + u.getHitOffsetZ();
            bolt(world, tx, ty, tz, ux, uy, uz, 0.2f);
            blow(src, u, BOLT_NEXT);
            tx = ux;
            ty = uy;
            tz = uz;
        }
    }

    private static void bolt(World world, float x0, float y0, float z0, float x1, float y1, float z1, float width) {
        new Lightning(
                world,
                new Vector3f(x0, y0, z0),
                new Vector3f(x1, y1, z1),
                width,
                9,
                Color.WHITE,
                LightningCloud.DELTA_COLOR,
                world.getRacesResources().getLightningTexture(),
                LightningCloud.LIGHTNING_TIME,
                world.getAnimationManagerGameTime()
        );
    }

    // ---- the viking chieftain
    private static void wind(Unit src, Selectable<?> target, float factor) {
        World world = src.getOwner().getWorld();
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float len = Math.max(0.01f, (float) Math.sqrt(dx * dx + dy * dy));
        dx = dx / len;
        dy = dy / len;
        float x = src.getPositionX() + 0.9f * dx;
        float y = src.getPositionY() + 0.9f * dy;
        float z = src.getPositionZ() + 1.7f;
        float speed = (len + 2f) / 0.45f;
        puff(
                world,
                x,
                y,
                z,
                dx * speed,
                dy * speed,
                1.2f,
                16,
                160f,
                new Vector4f(0.88f, 0.94f, 1f, 0.5f),
                0.45f,
                0.45f,
                3.2f
        );
        world.getAudio().newAudio(
                new AudioParameters<>(
                        world.getRacesResources().getBlastLurSound(world.getRandom()),
                        x,
                        y,
                        z,
                        AudioPlayer.AUDIO_RANK_MAGIC,
                        AudioPlayer.AUDIO_DISTANCE_MAGIC,
                        0.5f * AudioPlayer.AUDIO_GAIN_BLAST_LUR,
                        AudioPlayer.AUDIO_RADIUS_BLAST_LUR,
                        1.35f
                )
        );
        List<Unit> more = near(src, src, target, len + 3f, MOST - 1, true);
        if (lands(src, target, factor)) {
            blown(src, target);
        }
        for (Unit u : more) {
            if (lands(src, u, factor)) {
                blown(src, u);
            }
        }
    }

    private static void blown(Unit src, Selectable<?> target) {
        blow(src, target, WIND);
        if (target instanceof Unit u && !u.isDead()) {
            u.afflictions().slow(1.5f); // (he leans against it)
        }
    }

    // ---- the diamond guards and the elites
    private static void shock(Unit src, Selectable<?> target, float factor) {
        World world = src.getOwner().getWorld();
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float len = Math.max(0.01f, (float) Math.sqrt(dx * dx + dy * dy));
        int steps = Math.clamp((int) (len / 2f), 2, 6);
        for (int i = 1; i <= steps; i++) {
            float px = src.getPositionX() + (dx * i) / steps;
            float py = src.getPositionY() + (dy * i) / steps;
            puff(
                    world,
                    px,
                    py,
                    groundAt(world, px, py) + 0.2f,
                    0f,
                    0f,
                    4f,
                    5,
                    200f,
                    new Vector4f(0.55f, 0.47f, 0.36f, 0.75f),
                    0.6f,
                    0.35f,
                    1.6f
            );
        }
        List<Unit> more = near(src, src, target, len + 2f, MOST - 1, true);
        if (lands(src, target, factor)) {
            blow(src, target, SHOCK);
        }
        for (Unit u : more) {
            if (lands(src, u, factor)) {
                blow(src, u, SHOCK);
            }
        }
    }

    /** Some puffs of smoke, dust or spray that fly off with this speed. */
    public static void puff(
            World world,
            float x,
            float y,
            float z,
            float vx,
            float vy,
            float vz,
            int number,
            float per_second,
            Vector4f color,
            float energy,
            float size,
            float growth
    ) {
        new RandomVelocityEmitter(
                world,
                new Vector3f(x, y, z),
                0f,
                0f,
                0.35f,
                0.25f,
                0.8f,
                1.2f,
                number,
                per_second,
                new Vector3f(vx, vy, vz),
                new Vector3f(0f, 0f, 0f),
                color,
                new Vector4f(0f, 0f, 0f, -color.w() / energy),
                new Vector3f(size, size, size),
                new Vector3f(growth, growth, growth),
                energy,
                0.75f,
                GL11.GL_SRC_ALPHA,
                GL11.GL_ONE_MINUS_SRC_ALPHA,
                world.getRacesResources().getSmokeTextures(),
                world.getAnimationManagerGameTime()
        );
    }
}
