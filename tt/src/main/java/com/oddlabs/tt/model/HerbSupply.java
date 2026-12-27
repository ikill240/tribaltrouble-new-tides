package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.render.SpriteKey;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules only. Herbs: healing and poison - the Natives' Blowgunner, Poison Tips and Herbal Remedies. Mined like
 * iron and stored at the armory.
 */
public final class HerbSupply extends SupplyModel {
    public static final int INITIAL_SUPPLIES = 15;

    public HerbSupply(@NonNull World world, @NonNull SpriteKey sprite_renderer, float size, int grid_x, int grid_y,
            float x, float y, float rotation, boolean increase) {
        super(world, sprite_renderer, size, grid_x, grid_y, x, y, rotation, INITIAL_SUPPLIES, increase);
    }

    @Override
    public @NonNull Supply respawn() {
        return new HerbSupply(getWorld(), getSpriteRenderer(), getSize(), getGridX(), getGridY(), getPositionX(),
                getPositionY(), 0, false);
    }
}
