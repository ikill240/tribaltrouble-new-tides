package com.oddlabs.matchmaking;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import org.jspecify.annotations.NonNull;

import java.io.Serial;

// Mirrors KingOfTheIslandOptions's exact builder/Jackson pattern - see that class's own comment.
// Without this class, GameMode.SURVIVAL had a rules implementation (SurvivalModeRules) and a
// lobby pulldown entry, but no way to actually be represented as a GameModeOptions value at all -
// GameModeOptions is a SEALED interface (see its own doc comment) permitting only StandardOptions
// and KingOfTheIslandOptions, so selecting Survival had nowhere to actually go once a game
// started.
@JsonDeserialize(builder = SurvivalOptions.Builder.class)
public final class SurvivalOptions implements GameModeOptions {
    @Serial
    private static final long serialVersionUID = 1L;

    private final float wave_interval_seconds;
    private final float growth_per_wave;

    private SurvivalOptions(@NonNull Builder b) {
        this.wave_interval_seconds = b.wave_interval_seconds;
        this.growth_per_wave = b.growth_per_wave;
    }

    public static @NonNull Builder builder() {
        return new Builder();
    }

    public static @NonNull SurvivalOptions defaults() {
        return new Builder().build();
    }

    @Override
    public @NonNull GameMode getMode() {
        return GameMode.SURVIVAL;
    }

    public float getWaveIntervalSeconds() {
        return wave_interval_seconds;
    }

    public float getGrowthPerWave() {
        return growth_per_wave;
    }

    @JsonPOJOBuilder(buildMethodName = "build", withPrefix = "")
    public static final class Builder {
        // Defaults match SurvivalModeRules's current hardcoded constants.
        private float wave_interval_seconds = 45f;
        private float growth_per_wave = 2f;

        private Builder() {
        }

        public @NonNull Builder waveIntervalSeconds(float v) {
            this.wave_interval_seconds = v;
            return this;
        }

        public @NonNull Builder growthPerWave(float v) {
            this.growth_per_wave = v;
            return this;
        }

        public @NonNull SurvivalOptions build() {
            return new SurvivalOptions(this);
        }
    }
}
