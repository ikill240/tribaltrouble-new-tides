package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.render.SpriteKey;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules only. Diamonds: the rarest deposit, found by some rock fields. Paid for diamond weapons, the
 * diamond upgrades and the greatest of the new buildings' upgrades; mined slowly and stored at the armory.
 */
public final class DiamondSupply extends SupplyModel {
    public static final int INITIAL_SUPPLIES = 12;

    public DiamondSupply(@NonNull World world, @NonNull SpriteKey sprite_renderer, float size, int grid_x, int grid_y,
            float x, float y, float rotation, boolean increase) {
        super(world, sprite_renderer, size, grid_x, grid_y, x, y, rotation, INITIAL_SUPPLIES, increase);
    }

    @Override
    public @NonNull Supply respawn() {
        return new DiamondSupply(getWorld(), getSpriteRenderer(), getSize(), getGridX(), getGridY(), getPositionX(),
                getPositionY(), 0, false);
    }
}
