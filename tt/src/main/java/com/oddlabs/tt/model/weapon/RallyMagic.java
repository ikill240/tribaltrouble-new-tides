package com.oddlabs.tt.model.weapon;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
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

/** See RallyMagicFactory. One pulse when the spell is released. */
public final class RallyMagic implements Magic {
    private final @NonNull Player owner;
    private final @NonNull RandomVelocityEmitter emitter;
    private float life = 1.5f;
    private boolean done;

    public RallyMagic(@NonNull Unit src, float hit_radius, float duration, float speed_mult, float extra_range,
            float attack_speed_mult, float combat_mult, int heal, boolean vikings, Vector4f color) {
        owner = src.getOwner();
        float x = src.getPositionX(), y = src.getPositionY(), z = src.getPositionZ() + 2f;
        float alpha = 10f;
        float energy = 2.5f;
        emitter = new RandomVelocityEmitter(owner.getWorld(), new Vector3f(x, y, z), 0f, 0f,
                .001f, .001f, .5f, (float) Math.PI,
                -1, 60f,
                new Vector3f(0f, 0f, 7f), new Vector3f(0f, 0f, -3f),
                color != null ? new Vector4f(color.x, color.y, color.z, alpha) : vikings ? new Vector4f(1f, .55f, .3f,
                        alpha) : new Vector4f(.5f, 1f, .6f, alpha),
                new Vector4f(0f, 0f, 0f, -alpha / energy),
                new Vector3f(.35f, .35f, .35f), new Vector3f(.03f, .03f, .03f), energy, 1f,
                GL11.GL_SRC_ALPHA, GL11.GL_ONE,
                owner.getWorld().getRacesResources().getNoteTextures(),
                owner.getWorld().getAnimationManagerGameTime());

        var filter = new FindOccupantFilter<>(x, y, hit_radius, src, Selectable.genericClass());
        UnitGrid unit_grid = owner.getWorld().getUnitGrid();
        unit_grid.scan(filter, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y));
        for (Selectable<?> s : filter.getResult()) {
            if (s instanceof Unit unit && !unit.isDead() && !owner.isEnemy(unit.getOwner())) {
                if (heal > 0)
                    unit.heal(heal);
                unit.applyCourageBuff(duration, speed_mult, extra_range, attack_speed_mult, combat_mult, 0f);
            }
        }
        if (!src.isDead())
            src.applyCourageBuff(duration, speed_mult, extra_range, attack_speed_mult, combat_mult, 0f);
        if (vikings)
            owner.getWorld().getAudio().newAudio(new AudioParameters<>(
                    owner.getWorld().getRacesResources().getStunSound(owner.getWorld().getRandom()), x, y, z,
                    AudioPlayer.AUDIO_RANK_MAGIC, AudioPlayer.AUDIO_DISTANCE_MAGIC, AudioPlayer.AUDIO_GAIN_STUN_LUR,
                    AudioPlayer.AUDIO_RADIUS_STUN_LUR, 1.2f));
    }

    @Override
    public void animate(float t) {
        life -= t;
        if (life <= 0f)
            interrupt();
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
