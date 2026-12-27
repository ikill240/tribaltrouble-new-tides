package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.particle.RandomVelocityEmitter;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;
import org.lwjgl.opengl.GL11;

/** See ElementalMagicFactory. Pulses once a second where it was cast until it runs out. */
public final class ElementalMagic implements Magic {
    private static final float PULSE = 1f;

    private final @NonNull Player owner;
    private final @NonNull Unit src;
    private final float x;
    private final float y;
    private final float radius;
    private final boolean vikings;
    private final @NonNull RandomVelocityEmitter emitter;
    private float life;
    private float pulse_time;
    private boolean done;

    public ElementalMagic(@NonNull Unit src, float radius, float duration, boolean vikings) {
        this.src = src;
        this.owner = src.getOwner();
        this.x = src.getPositionX();
        this.y = src.getPositionY();
        this.radius = radius;
        this.vikings = vikings;
        this.life = duration;
        float z = src.getPositionZ();
        var rr = owner.getWorld().getRacesResources();
        float alpha = vikings ? 6f : 4f;
        float energy = vikings ? 1.6f : 1.4f;
        if (vikings) // embers falling and glowing out
            emitter = new RandomVelocityEmitter(owner.getWorld(), new Vector3f(x, y, z + 9f), 0f, 0f,
                    radius * .8f, 1f, .4f, (float) Math.PI,
                    -1, 90f,
                    new Vector3f(0f, 0f, -6f), new Vector3f(0f, 0f, -4f),
                    new Vector4f(1f, .45f, .1f, alpha), new Vector4f(0f, -.2f, 0f, -alpha / energy),
                    new Vector3f(.3f, .3f, .3f), new Vector3f(.15f, .15f, .15f), energy, 1f,
                    GL11.GL_SRC_ALPHA, GL11.GL_ONE, rr.getSmokeTextures(),
                    owner.getWorld().getAnimationManagerGameTime());
        else // a soft green-blue rain
            emitter = new RandomVelocityEmitter(owner.getWorld(), new Vector3f(x, y, z + 9f), 0f, 0f,
                    radius * .8f, 1f, .2f, (float) Math.PI,
                    -1, 110f,
                    new Vector3f(0f, 0f, -10f), new Vector3f(0f, 0f, -6f),
                    new Vector4f(.45f, .9f, 1f, alpha), new Vector4f(0f, 0f, 0f, -alpha / energy),
                    new Vector3f(.12f, .12f, .25f), new Vector3f(0f, 0f, .05f), energy, 1f,
                    GL11.GL_SRC_ALPHA, GL11.GL_ONE, rr.getPoisonTextures(),
                    owner.getWorld().getAnimationManagerGameTime());
        emitter.setFxTag(
                vikings ? com.oddlabs.tt.particle.Emitter.FX_EMBER_STORM : com.oddlabs.tt.particle.Emitter.FX_HEALING_RAIN,
                radius);
    }

    @Override
    public void animate(float t) {
        life -= t;
        pulse_time += t;
        if (pulse_time >= PULSE) {
            pulse_time -= PULSE;
            pulse();
        }
        if (life <= 0f)
            interrupt();
    }

    private void pulse() {
        var filter = new FindOccupantFilter<>(x, y, radius, src, Selectable.genericClass());
        UnitGrid grid = owner.getWorld().getUnitGrid();
        grid.scan(filter, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        for (Selectable<?> s : filter.getResult()) {
            if (s.isDead())
                continue;
            boolean enemy = owner.isEnemy(s.getOwner());
            if (vikings) {
                if (!enemy)
                    continue;
                if (s instanceof Unit u)
                    u.afflictions().burn(3f, 1, owner);
                else if (s instanceof LandBuilding b)
                    b.afflictions().burn(3f, 3, owner);
            } else if (!enemy && s instanceof Unit u) {
                u.heal(1);
                if (u.hasAfflictions())
                    u.afflictions().cure();
            }
        }
        if (!vikings && !src.isDead())
            src.heal(1);
    }

    @Override
    public void interrupt() {
        if (done)
            return;
        done = true;
        emitter.done();
        owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
    }
}
