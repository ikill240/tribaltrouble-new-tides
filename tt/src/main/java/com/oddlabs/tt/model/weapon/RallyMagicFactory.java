package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules, 4th chieftain spell. Vikings: War Cry (faster, quicker throws, harder to hit). Natives: Spirit
 * Dance (heals, longer range, harder to hit). Buffs every friendly unit around the chieftain through the same
 * stackable buff the Chief's Courage uses.
 */
public final class RallyMagicFactory implements MagicFactory {
    private final float hit_radius;
    private final float duration;
    private final float speed_mult;
    private final float extra_range;
    private final float attack_speed_mult;
    private final float combat_mult;
    private final int heal;
    private final boolean vikings;
    private final float seconds_per_anim;
    private final float init_ratio;
    private final float release_ratio;
    private final org.joml.@org.jspecify.annotations.Nullable Vector4f color;

    public RallyMagicFactory(float hit_radius, float duration, float speed_mult, float extra_range,
            float attack_speed_mult, float combat_mult, int heal, boolean vikings, float seconds_per_anim,
            float init_ratio, float release_ratio) {
        this.hit_radius = hit_radius;
        this.duration = duration;
        this.speed_mult = speed_mult;
        this.extra_range = extra_range;
        this.attack_speed_mult = attack_speed_mult;
        this.combat_mult = combat_mult;
        this.heal = heal;
        this.vikings = vikings;
        this.seconds_per_anim = seconds_per_anim;
        this.init_ratio = init_ratio;
        this.release_ratio = release_ratio;
        this.color = null;
    }

    /** Same, with the particle colour of the spell. */
    public RallyMagicFactory(float hit_radius, float duration, float speed_mult, float extra_range,
            float attack_speed_mult, float combat_mult, int heal, boolean vikings, float seconds_per_anim,
            float init_ratio, float release_ratio, org.joml.Vector4f color) {
        this.hit_radius = hit_radius;
        this.duration = duration;
        this.speed_mult = speed_mult;
        this.extra_range = extra_range;
        this.attack_speed_mult = attack_speed_mult;
        this.combat_mult = combat_mult;
        this.heal = heal;
        this.vikings = vikings;
        this.seconds_per_anim = seconds_per_anim;
        this.init_ratio = init_ratio;
        this.release_ratio = release_ratio;
        this.color = color;
    }

    @Override
    public float getHitRadius() {
        return hit_radius;
    }

    @Override
    public float getSecondsPerAnim() {
        return seconds_per_anim;
    }

    @Override
    public float getSecondsPerRelease() {
        return release_ratio * seconds_per_anim;
    }

    @Override
    public float getSecondsPerInit() {
        return init_ratio * seconds_per_anim;
    }

    @Override
    public @NonNull Magic execute(@NonNull Unit src) {
        return new RallyMagic(src, hit_radius, duration, speed_mult, extra_range, attack_speed_mult, combat_mult, heal,
                vikings, color);
    }
}
