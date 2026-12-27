package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.render.SpriteKey;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules only. Coal: fuels fire - the Vikings' Fire Thrower, Fire Axes and iron-tier smelting. Mined like iron
 * and stored at the armory.
 */
public final class CoalSupply extends SupplyModel {
    public static final int INITIAL_SUPPLIES = 25;

    public CoalSupply(@NonNull World world, @NonNull SpriteKey sprite_renderer, float size, int grid_x, int grid_y,
            float x, float y, float rotation, boolean increase) {
        super(world, sprite_renderer, size, grid_x, grid_y, x, y, rotation, INITIAL_SUPPLIES, increase);
    }

    @Override
    public @NonNull Supply respawn() {
        return new CoalSupply(getWorld(), getSpriteRenderer(), getSize(), getGridX(), getGridY(), getPositionX(),
                getPositionY(), 0, false);
    }
}
