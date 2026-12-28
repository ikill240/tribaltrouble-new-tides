package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.audio.Audio;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Extended rules: a hand weapon kept, not thrown - the melee warriors (Club Warrior / Spear Guard for the Natives,
 * Axeman / Huscarl for the Vikings) strike whoever is next to them. Damage lands at the release point of the strike
 * like a peon's or a chieftain's blow (InstantHitFactory), but with the weapon's own damage, and buildings take the
 * full blow every time (warriors hack at walls they can't miss). The weapon's type is the one it was made from in the
 * armory, so a melee warrior counts and is returned like a warrior of that weapon.
 */
public final class MeleeFactory extends WeaponFactory {
    private final @NonNull Class<? extends ThrowingWeapon> weapon_type;
    private final int damage;
    private final int building_damage;
    private final @NonNull Audio @NonNull [] sounds;
    private static final float GRAZE_CHANCE = .35f;
    private float spin_radius; // 0 - a plain blow
    private int spin_damage, spin_victims;

    public MeleeFactory(@NonNull Class<? extends ThrowingWeapon> weapon_type, float hit_chance, float release_ratio,
            int damage, int building_damage, @NonNull Audio @NonNull [] sounds) {
        super(hit_chance, 0f, release_ratio);
        this.weapon_type = weapon_type;
        this.damage = damage;
        this.building_damage = building_damage;
        this.sounds = sounds;
    }

    /**
     * A spin attack (the chicken whirlers): every swing also lands on up to {@code victims} enemies besides the one
     * struck, within {@code radius} metres - hit or miss on the one it was aimed at.
     */
    public @NonNull MeleeFactory spin(float radius, int damage, int victims) {
        spin_radius = radius;
        spin_damage = damage;
        spin_victims = victims;
        return this;
    }

    public float getSpinRadius() {
        return spin_radius;
    }

    private void spinAround(@NonNull Unit src, @NonNull Selectable<?> target) {
        com.oddlabs.tt.pathfinder.FindOccupantFilter<Unit> filter = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                src.getPositionX(), src.getPositionY(), spin_radius, src, Unit.class);
        src.getOwner().getWorld().getUnitGrid().scan(filter, src.getGridX(), src.getGridY());
        int n = 0;
        for (Unit u : filter.getResult()) {
            if (n >= spin_victims)
                break;
            if (u == target || u.isDead() || u.isMounted() || !src.getOwner().isEnemy(u.getOwner()))
                continue;
            float dx = u.getPositionX() - src.getPositionX(), dy = u.getPositionY() - src.getPositionY();
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            float inv = len > 0f ? 1f / len : 0f;
            int amount = com.oddlabs.tt.model.ExtendedCombat.adjustDamage(src, u, spin_damage);
            Unit.plain_blow = src.strikesPlainly();
            u.hit(amount, dx * inv, dy * inv, src.getOwner());
            Unit.plain_blow = false;
            com.oddlabs.tt.model.ExtendedCombat.afterHit(src, u, amount);
            n++;
        }
    }

    @Override
    protected void doAttack(boolean hit, @NonNull Unit src, @NonNull Selectable<?> target) {
        if (spin_radius > 0f && !src.isDead())
            spinAround(src, target);
        int amount;
        if (target instanceof Building)
            amount = building_damage;
        else if (hit || src.getOwner().getWorld().getRandom().nextFloat() < GRAZE_CHANCE)
            amount = damage; // up close a dodged blow still lands a third of the time
        else
            return;
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float dir_len_inv = len > 0f ? 1f / len : 0f;
        if (target instanceof Unit) {
            World world = src.getOwner().getWorld();
            world.getAudio().newAudio(new AudioParameters<>(sounds[world.getRandom().nextInt(sounds.length)],
                    target.getPositionX(), target.getPositionY(), target.getPositionZ(),
                    AudioPlayer.AUDIO_RANK_DEATH,
                    AudioPlayer.AUDIO_DISTANCE_DEATH,
                    AudioPlayer.AUDIO_GAIN_DEATH,
                    AudioPlayer.AUDIO_RADIUS_DEATH,
                    1f + (world.getRandom().nextFloat() - .5f) * ((UnitTemplate) target.getTemplate()).getDeathPitch()));
        }
        amount = com.oddlabs.tt.model.ExtendedCombat.adjustDamage(src, target, amount); // Berserker, diamond edges
        Unit.plain_blow = src.strikesPlainly();
        target.hit(amount, dx * dir_len_inv, dy * dir_len_inv, src.getOwner());
        Unit.plain_blow = false;
        com.oddlabs.tt.model.ExtendedCombat.afterHit(src, target, amount);
    }

    public int getDamage() {
        return damage;
    }

    @Override
    public @Nullable Class<? extends ThrowingWeapon> getType() {
        return weapon_type;
    }
}
