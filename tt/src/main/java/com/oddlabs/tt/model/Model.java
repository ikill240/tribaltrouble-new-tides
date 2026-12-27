package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.util.BoundingBox;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

public abstract class Model extends Element<Model> {
    private final @NonNull World world;

    protected Model(@NonNull World world) {
        super(Objects.requireNonNull(world, "world").getElementRoot());
        this.world = world;
    }

    @Override
    protected @NonNull Model self() {
        return this;
    }

    public float getShadowDiameter() {
        return 0f;
    }

    public float getShadowFade() {
        return 0f;
    }

    public float getOffsetZ() {
        return 0f;
    }

    public int getAnimation() {
        return 0;
    }

    public float getAnimationTicks() {
        return 0f;
    }

    public float getNoDetailSize() {
        return 0f;
    }

    public abstract @Nullable SpriteKey getSpriteRenderer();

    private void updateBounds() {
        float x = getPositionX();
        float y = getPositionY();
        float z = getPositionZ();
        BoundingBox unit_bounds = getSpriteRenderer().getBounds(getAnimation());
        float error = getZError();
        setBounds(unit_bounds.bmin_x + x, unit_bounds.bmax_x + x, unit_bounds.bmin_y + y, unit_bounds.bmax_y + y,
                unit_bounds.bmin_z + z - error, unit_bounds.bmax_z + z + error);
    }

    protected float getZError() {
        return 0f;
    }

    protected final float getLandscapeError() {
        return world.getHeightMap().getLeafFromCoordinates(getPositionX(), getPositionY()).getMaxError();
    }

    public final @NonNull World getWorld() {
        return world;
    }

    @Override
    public void setPosition(float x, float y) {
        super.setPosition(x, y);
        reinsert();
    }

    /**
     * update positions related to model position
     */
    protected void onReinsert() {
        // No-op by default
    }

    /** How far a bridge's deck stands above the water (metres). */
    public static final float BRIDGE_DECK = .45f;

    protected final void reinsert() {
        if (isRegistered()) {
            Element ref = getReference();
            if (ref == null) {
                float sea = world.getHeightMap().getSeaLevelMeters();
                float z = Math.max(sea, world.getHeightMap().getNearestHeight(getPositionX(), getPositionY()));
                if (z == sea && world.isExtended() && world.getUnitGrid().isBridgeDeck( // on the deck, not in the water
                        com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(getPositionX()),
                        com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(getPositionY())))
                    z += BRIDGE_DECK;
                setPositionZ(z + getOffsetZ());
            } else {
                setPositionZ(ref.getPositionZ() + getOffsetZ());
            }
            updateBounds();
            reregister();
        }
    }
}
