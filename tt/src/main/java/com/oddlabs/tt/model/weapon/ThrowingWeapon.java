package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.Nullable;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.audio.AbstractAudioPlayer;
import com.oddlabs.tt.audio.Audio;
import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.model.Accessories;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.util.StateChecksum;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;

public abstract class ThrowingWeapon extends Accessories implements Animated {
    private static final float GRAVITY = -6 * 9.82f;
    private static final float NO_DETAIL_SIZE = .5f;

    private static final float OFFSET_X = 1.316f;
    private static final float OFFSET_Y = -.347f;
    private static final float OFFSET_Z = 1.382f;

    private final @NonNull AbstractAudioPlayer audio_player;
    private final @NonNull Audio @NonNull [] hit_sounds;
    private final @NonNull Player owner;
    private final boolean hit;
    private final Unit unit;
    private float miss_x = 0.0f;
    private float miss_y = 0.0f;
    private float damage_ratio = 1.0f;

    private @NonNull Selectable<?> target;
    private float start_x;
    private float start_y;
    private float end_x;
    private float end_y;
    private float dir_x;
    private float dir_y;
    private float time_limit;
    private float time;
    private float z_speed;
    private float deterministic_z;

    public ThrowingWeapon(boolean hit, @NonNull Unit src, @NonNull Selectable<?> target,
            @NonNull SpriteKey sprite_renderer, @NonNull Audio throw_sound, @NonNull Audio @NonNull [] hit_sounds) {
        super(target.getOwner().getWorld(), sprite_renderer);
        this.hit = hit;
        this.hit_sounds = hit_sounds;
        this.unit = src;

        owner = src.getOwner();

        setPosition(src.getPositionX() + OFFSET_X * src.getDirectionX() - OFFSET_Y * src.getDirectionY(),
                src.getPositionY() + OFFSET_X * src.getDirectionY() - OFFSET_Y * src.getDirectionX());
        deterministic_z = OFFSET_Z + src.getMountOffset();

        setTarget(target);

        reinsert();
        audio_player = target.getOwner().getWorld().getAudio().newAudio(new AudioParameters<>(
                throw_sound,
                getPositionX(),
                getPositionY(),
                getPositionZ(),
                AudioPlayer.AUDIO_RANK_WEAPON_ATTACK,
                AudioPlayer.AUDIO_DISTANCE_WEAPON_ATTACK,
                AudioPlayer.AUDIO_GAIN_WEAPON_ATTACK,
                AudioPlayer.AUDIO_RADIUS_WEAPON_ATTACK,
                target.getOwner().getWorld().getRandom().nextFloat() * .2f + .9f));
        target.getOwner().getWorld().getAnimationManagerGameTime().registerAnimation(this);

        // stats
        src.getOwner().weaponThrown();
    }

    @Override
    public @NonNull String toString() {
        return "ThrowingWeapon: start_x = " + start_x + " | start_y = " + start_y + " | end_x = " + end_x + " | end_y = " + end_y + " | target = " + target + "  " + super.toString();
    }

    protected final void setTarget(@NonNull Selectable<?> target) {
        if (target instanceof Ship ship) {
            Selectable<?> shipVictim = ship.pickVictim();
            if (shipVictim != null) {
                target = shipVictim;
            }
        }
        this.target = target;
        float hit_error = unit.getHitError();
        float rand_x = owner.getWorld().getRandom().nextFloat() - 0.5f; // kept for a visible miss
        float rand_y = owner.getWorld().getRandom().nextFloat() - 0.5f;
        miss_x = hit_error * rand_x * 2.0f;
        miss_y = hit_error * rand_y * 2.0f;
        float s = target.getSize();
        if (!hit && hit_error == 0f && owner.getWorld().isExtended()) { // a miss lands beside the target
            float ox = rand_x == 0f && rand_y == 0f ? .5f : rand_x; // the two random draws above, re-used
            float oy = rand_y;
            float len = (float) Math.sqrt(ox * ox + oy * oy);
            float dx = target.getPositionX() - getPositionX();
            float dy = target.getPositionY() - getPositionY();
            float spread = .6f + .08f * (float) Math.sqrt(dx * dx + dy * dy); // wider the further it flew
            float r = s * .5f + .4f + spread * (.5f + .5f * Math.abs(ox) * 2f);
            miss_x = ox / len * r;
            miss_y = oy / len * r;
        }
        damage_ratio = 1.0f - Math.min(1.0f, (miss_x * miss_x + miss_y * miss_y) / (s * s));
        updateDirection();
        calcNumUpdatesAndZSpeed();
    }

    private void calcNumUpdatesAndZSpeed() {
        start_x = getPositionX();
        start_y = getPositionY();
        updateTarget();
        float dx = end_x - start_x;
        float dy = end_y - start_y;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        time_limit = len / getMetersPerSecond();
        time = 0;
        if (owner.getWorld().isExtended()) {
            // the height is counted from the ground below, which goes up and down with the land: only the aim matters
            float aim = target.getHitOffsetZ() + (target instanceof Unit aimed
                    && !aimed.isDead() ? aimed.getMountOffset() : 0f);
            time_limit = Math.max(time_limit, .05f);
            z_speed = (aim - deterministic_z) / time_limit - GRAVITY * time_limit / 2f;
            return;
        }
        float dest_vec_z = owner.getWorld().getHeightMap().getNearestHeight(end_x,
                end_y) + target.getHitOffsetZ() - (getPositionZ() + deterministic_z);
        z_speed = (dest_vec_z) / time_limit - GRAVITY * time_limit / 2f;
    }

    protected abstract float getMetersPerSecond();

    private void updateTarget() {
        end_x = target.getPositionX() + miss_x;
        end_y = target.getPositionY() + miss_y;
    }

    private void updateDirection() {
        float dx = target.getPositionX() - getPositionX();
        float dy = target.getPositionY() - getPositionY();
        float len = Math.max((float) Math.sqrt(dx * dx + dy * dy), .01f);
        float len_inv = 1f / len;
        dir_x = dx * len_inv;
        dir_y = dy * len_inv;
        setDirection(dir_x, dir_y);
    }

    @Override
    public final void updateChecksum(@NonNull StateChecksum checksum) {
        checksum.update(time);
    }

    @Override
    public final float getOffsetZ() {
        return deterministic_z;
    }

    @Override
    public void animate(float t) {
        if (landed != 0) {
            lie(t);
            return;
        }
        if (!hit && owner.getWorld().isExtended()) {
            astray(t);
            return;
        }
        if (time >= time_limit) {
            hitTarget(hit, owner, target);
            return;
        }

        if (hit) {
            updateTarget();
        }
        time += t;
        float progress = time / time_limit;

        float x;
        float y;
        if (progress < 1f) {
            x = start_x + (end_x - start_x) * progress;
            y = start_y + (end_y - start_y) * progress;
        } else {
            x = end_x;
            y = end_y;
        }

        deterministic_z += z_speed * t;
        z_speed += GRAVITY * t;

        setPosition(x, y);
        reinsert();
        audio_player.setPos(getPositionX(), getPositionY(), getPositionZ());
    }

    // New Tides: a weapon that misses flies on until it strikes something: whoever has stepped in its way, a house
    // behind, the ground, where it sticks for a while, or the water
    private static final int GROUND = 1;
    private static final int WATER = 2;
    private static final float LIES = 4f;
    private static final float SINKS = .35f;
    private static final float STRAY_STRENGTH = .8f;
    /** 0 while it flies, then GROUND or WATER. */
    private int landed;
    private float lies;

    protected boolean sticks() {
        return true;
    }

    protected final boolean hasLanded() {
        return landed != 0;
    }

    private void lie(float t) {
        lies += t;
        if (landed == WATER) {
            deterministic_z -= 3f * t;
            reinsert();
        }
        if (lies >= (landed == WATER ? SINKS : LIES)) {
            owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
            remove();
        }
    }

    private void astray(float t) {
        time += t;
        float progress = time / time_limit;
        float edge = owner.getWorld().getHeightMap().getMetersPerWorld() - 2f;
        float x = Math.clamp(start_x + (end_x - start_x) * progress, 2f, edge);
        float y = Math.clamp(start_y + (end_y - start_y) * progress, 2f, edge);
        deterministic_z += z_speed * t;
        z_speed += GRAVITY * t;
        Selectable<?> struck = inTheWay(x, y);
        if (struck != null) {
            setPosition(x, y);
            damage_ratio = STRAY_STRENGTH;
            hitTarget(true, owner, struck);
            return;
        }
        boolean down = deterministic_z <= 0f || time > time_limit + 2f;
        if (down)
            deterministic_z = 0f;
        setPosition(x, y);
        reinsert();
        if (down)
            hitTarget(false, owner, target);
        else
            audio_player.setPos(getPositionX(), getPositionY(), getPositionZ());
    }

    /** An enemy, or a house of his, that the weapon meets at this place, other than the one it was meant for. */
    private @Nullable Selectable<?> inTheWay(float x, float y) {
        float fx = x - start_x;
        float fy = y - start_y;
        if ((fx * fx + fy * fy) < 6.25f) {
            return null;     // (it has only just left his hand)
        }
        UnitGrid grid = owner.getWorld().getUnitGrid();
        int size = grid.getGridSize();
        int gx = UnitGrid.toGridCoordinate(x);
        int gy = UnitGrid.toGridCoordinate(y);
        for (int layer = 0; layer < 2; layer++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int cx = gx + dx;
                    int cy = gy + dy;
                    if (cx < 0 || cy < 0 || cx >= size || cy >= size) {
                        continue;
                    }
                    Occupant occ = grid.getOccupant(cx, cy, layer);
                    if (occ == null || (occ == target) || !(occ instanceof Selectable<?> s) || s.isDead()
                            || !owner.isEnemy(s.getOwner())) {
                        continue;
                    }
                    if (s instanceof Unit u) {
                        float ux = u.getPositionX() - x;
                        float uy = u.getPositionY() - y;
                        if (deterministic_z <= 1.9f && (ux * ux + uy * uy) <= 0.36f) {
                            return u;
                        }
                    } else if (dx == 0 && dy == 0 && (s instanceof Building)
                            && deterministic_z <= ((1.6f * s.getHitOffsetZ()) + 0.5f)) {
                                return s;
                            }
                }
            }
        }
        return null;
    }

    /** It comes down: it sticks in the ground or falls into the water. */
    private void land() {
        World world = owner.getWorld();
        audio_player.stop();
        float x = getPositionX();
        float y = getPositionY();
        float sea = world.getHeightMap().getSeaLevelMeters();
        boolean wet = world.getHeightMap().getNearestHeight(x, y) < sea
                && !world.getUnitGrid().isBridgeDeck(UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        landed = wet ? WATER : GROUND;
        lies = wet || sticks() ? 0f : LIES - .1f;
        if (wet) { // a spout, and a ring that runs outwards
            CourageAttacks.puff(world, x, y, sea + .1f, 0f, 0f, 5f, 8, 400f, new Vector4f(.85f, .95f, 1f, .7f), .5f,
                    .12f, .7f);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                CourageAttacks.puff(world, x, y, sea + .12f, (float) (2.4 * Math.cos(a)), (float) (2.4 * Math.sin(a)),
                        .02f, 1, 100f, new Vector4f(.8f, .92f, 1f, .4f), .9f, .2f, .5f);
            }
        } else {
            CourageAttacks.puff(world, x, y, getPositionZ() + .1f, 0f, 0f, 1.5f, 4, 400f,
                    new Vector4f(.5f, .42f, .3f, .6f), .5f, .2f, .9f);
        }
    }

    protected void hitTarget(boolean hit, @NonNull Player owner, @NonNull Selectable<?> target) {
        if (!hit && owner.getWorld().isExtended()) {
            land();
            return;
        }
        owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
        audio_player.stop();
        remove();
        if (hit)
            damageTarget(target);
    }

    protected final void damageTarget(@NonNull Selectable<?> target) {
        if (target instanceof Unit) {
            owner.getWorld().getAudio().newAudio(new AudioParameters<>(hit_sounds[owner.getWorld().getRandom().nextInt(
                    hit_sounds.length)], target.getPositionX(), target.getPositionY(), target.getPositionZ(),
                    AudioPlayer.AUDIO_RANK_DEATH,
                    AudioPlayer.AUDIO_DISTANCE_DEATH,
                    AudioPlayer.AUDIO_GAIN_DEATH,
                    AudioPlayer.AUDIO_RADIUS_DEATH,
                    1f + (owner.getWorld().getRandom().nextFloat() - .5f) * ((UnitTemplate) target.getTemplate()).getDeathPitch()));
        }
        int damage = StrictMath.round(getDamage() * damage_ratio);
        if (unit != null) // Weapon Smithing
            damage = com.oddlabs.tt.model.ExtendedCombat.adjustThrown(unit, target, damage); // weapon edges
        Unit.plain_blow = unit != null && unit.strikesPlainly();
        target.hit(damage, dir_x, dir_y, owner);
        Unit.plain_blow = false;
        if (unit != null) // poison / fire / chicken barbs
            com.oddlabs.tt.model.ExtendedCombat.afterHit(unit, target, damage);
    }

    protected abstract int getDamage();

    /** The unit that threw it (the renderer dresses the race units' projectiles). */
    public final Unit getThrower() {
        return unit;
    }

    public final float getZSpeed() {
        return z_speed;
    }

    @Override
    public final float getNoDetailSize() {
        return NO_DETAIL_SIZE;
    }
}
