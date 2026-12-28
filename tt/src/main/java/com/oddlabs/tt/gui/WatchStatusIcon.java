package com.oddlabs.tt.gui;

import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.ReproduceUnitContainer;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.render.GUIRenderer;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;

public final class WatchStatusIcon extends StatusIcon {
    private static final Vector4fc COLOR = new Vector4f(1f, 1f, 1f, .75f);
    private static final Vector4fc FULL_COLOR = new Vector4f(1f, .25f, .2f, .9f);
    private Building building;

    public WatchStatusIcon(int label_width, @NonNull IconQuad icon, @NonNull String tooltip) {
        super(label_width, icon, tooltip);
    }

    public void setUnitContainerBuilding(Building building) {
        this.building = building;
    }

    @Override
    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) {
        super.appendToolTip(tool_tip_box);
        if (building != null && !building.isDead()) {
            SupplyContainer people = building.getOwner().getUnitCountContainer();
            tool_tip_box.append("\n" + ActionButtonPanel.i18n(
                    building.getOwner().isFull() ? "tribe_full" : "tribe_people",
                    people.getNumSupplies(), people.getMaxSupplyCount()));
        }
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        super.renderGeometry(renderer);
        if (!building.isDead() && building.getOwner().isFull()) {
            // the tribe has all the people it may have: a full red disc, and the tip says so
            var full = GUIIcons.getIcons().getWatch(.999f);
            renderer.drawTexture(full.getTexture(), getWidth() - full.getWidth() - 5,
                    (getHeight() - full.getHeight()) / 2, full.getWidth(),
                    full.getHeight(), full.getU1(), full.getV1(), full.getU2(), full.getV2(), FULL_COLOR);
        } else if (!building.isDead() && !building.getChieftainContainer().isTraining()) {
            float progress = ((ReproduceUnitContainer) (building.getUnitContainer())).getBuildProgress();
            var watch = GUIIcons.getIcons().getWatch(progress);
            int x = getWidth() - watch.getWidth();
            int y = (getHeight() - watch.getHeight()) / 2;
            x -= 5; // visual HAX
            renderer.drawTexture(watch.getTexture(), x, y, watch.getWidth(), watch.getHeight(),
                    watch.getU1(), watch.getV1(), watch.getU2(), watch.getV2(), COLOR);
        }
    }
}
