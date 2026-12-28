package com.oddlabs.tt.model;

import com.oddlabs.tt.model.weapon.Magic;
import com.oddlabs.tt.model.weapon.MagicFactory;

// ------------------------------------------------------------------------------------------------------------------

public class ElementalSpellFactory implements MagicFactory {

    final int kind;
    final float radius, duration, anim, init, release;

    public ElementalSpellFactory(int kind, float radius, float duration, float anim, float init, float release) {
        this.kind = kind;
        this.radius = radius;
        this.duration = duration;
        this.anim = anim;
        this.init = init;
        this.release = release;
    }

    public float getHitRadius() {
        return radius;
    }

    public float getSecondsPerAnim() {
        return anim;
    }

    public float getSecondsPerInit() {
        return init * anim;
    }

    public float getSecondsPerRelease() {
        return release * anim;
    }

    public Magic execute(Unit src) {
        int focus = src.getOwner().getUpgradeLevel(ResearchContainer.FOCUS);
        return new ElementalSpell(
                kind,
                src,
                radius,
                duration * (ElementalSpell.lasting(kind) ? 1f + 0.3f * focus : 1f)
        );
    }
}
