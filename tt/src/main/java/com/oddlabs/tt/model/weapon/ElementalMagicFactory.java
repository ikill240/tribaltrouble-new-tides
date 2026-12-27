package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules, 6th chieftain spell, paid with crystals from an armory as well as the chieftain's energy.
 * Natives: Healing Rain - a soft rain around the chieftain heals and cures his people for a while. Vikings: Fire
 * Storm - embers rain on the enemy around him, setting units and buildings alight.
 */
public final class ElementalMagicFactory implements MagicFactory {
    public static final int CRYSTAL_COST = 2;

    private final float hit_radius;
    private final float duration;
    private final boolean vikings;
    private final float seconds_per_anim;
    private final float init_ratio;
    private final float release_ratio;

    public ElementalMagicFactory(float hit_radius, float duration, boolean vikings, float seconds_per_anim,
            float init_ratio, float release_ratio) {
        this.hit_radius = hit_radius;
        this.duration = duration;
        this.vikings = vikings;
        this.seconds_per_anim = seconds_per_anim;
        this.init_ratio = init_ratio;
        this.release_ratio = release_ratio;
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

    public boolean isVikings() {
        return vikings;
    }

    @Override
    public @NonNull Magic execute(@NonNull Unit src) {
        int focus = src.getOwner().getUpgradeLevel(com.oddlabs.tt.model.ResearchContainer.FOCUS); // Crystal Focus
        return new ElementalMagic(src, hit_radius, duration * (1f + .3f * focus), vikings);
    }
}
