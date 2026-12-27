package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.audio.AudioParameters;
import com.oddlabs.tt.audio.AudioPlayer;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

public final class HarvestBehaviour implements Behaviour {
    private static final float SECONDS_PER_ANIMATION_CYCLE = 1f;
    private final @NonNull Supply supply;
    private final @NonNull Unit unit;
    private float anim_time;
    private boolean sound;

    public HarvestBehaviour(@NonNull Unit unit, @NonNull Supply supply) {
        this.unit = unit;
        this.supply = supply;
        unit.aimAtTarget(supply);
        restartAnimation();
    }

    @Override
    public boolean isBlocking() {
        return true;
    }

    @Override
    public @NonNull State animate(float t) {
        float harvest = unit.getOwner().getUpgradeHarvestMultiplier(); // tools upgrade (exactly t without it)
        if (supply instanceof com.oddlabs.tt.model.GoldSupply || supply instanceof com.oddlabs.tt.model.CrystalSupply // prospecting
                || supply instanceof com.oddlabs.tt.model.HerbSupply
                || supply instanceof com.oddlabs.tt.model.CoalSupply
                || supply instanceof com.oddlabs.tt.model.DiamondSupply)
            harvest *= 1f + .3f * unit.getOwner().getUpgradeLevel(com.oddlabs.tt.model.ResearchContainer.PROSPECTING);
        com.oddlabs.tt.landscape.Weather weather = unit.getOwner().getWorld().getWeatherEvents(); // blizzard, heatwave
        if (weather != null)
            harvest *= weather.getHarvestFactor();
        anim_time += t * harvest;
        if (anim_time > unit.getWeaponFactory().getSecondsPerRelease(1f / SECONDS_PER_ANIMATION_CYCLE) && !sound) {
            sound = true;
            unit.getOwner().getWorld().getAudio().newAudio(new AudioParameters<>(
                    unit.getOwner().getWorld().getRacesResources().getHarvestSound(supply.getClass(),
                            unit.getOwner().getWorld().getRandom()),
                    unit.getPositionX(), unit.getPositionY(), unit.getPositionZ(),
                    AudioPlayer.AUDIO_RANK_HARVEST,
                    AudioPlayer.AUDIO_DISTANCE_HARVEST,
                    AudioPlayer.AUDIO_GAIN_HARVEST,
                    AudioPlayer.AUDIO_RADIUS_HARVEST));
            boolean got; // TT2 gatherers count their own blows
            if (unit.getOwner().getWorld().isExtended()) {
                int hits = unit.nextHarvestHit();
                got = hits >= com.oddlabs.tt.model.Supply.HITS_PER_HARVEST && supply.take();
                if (hits >= com.oddlabs.tt.model.Supply.HITS_PER_HARVEST)
                    unit.resetHarvestHits();
            } else
                got = supply.hit();
            if (got) {
                unit.getSupplyContainer().increaseSupply(1, supply.getClass());
                unit.getOwner().harvested(supply.getClass());
            }
        }

        if (anim_time > SECONDS_PER_ANIMATION_CYCLE) {
            restartAnimation();
            if (unit.getSupplyContainer().isSupplyFull() || supply.isEmpty())
                return State.DONE;
        }

        return State.INTERRUPTIBLE;
    }

    private void restartAnimation() {
        unit.switchAnimation(1f / SECONDS_PER_ANIMATION_CYCLE, Unit.Animation.THROWING);
        anim_time = 0;
        sound = false;
    }

    @Override
    public void forceInterrupted() {
    }
}
