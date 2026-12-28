package com.oddlabs.tt.gui;

import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.CrewDeployContainer;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.MultiWeaponDeployContainer;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.weapon.CrystalWeapon;
import com.oddlabs.tt.model.weapon.DartWeapon;
import com.oddlabs.tt.model.weapon.DiamondWeapon;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class DeploySpinner extends IconSpinner {
    private final @NonNull PlayerInterface player_interface;
    private final @Nullable Player player;
    private final @Nullable Class<? extends Supply> gather_supply_type;
    private @Nullable Class<?> supply_type;
    private DeployType deploy_type;
    private Building current_building;
    private int num_orders = 0;
    private int order_size = 0;

    public DeploySpinner(@NonNull WorldViewer viewer, @NonNull PlayerInterface player_interface,
            @NonNull ModeIconQuads icon_quad, @NonNull String tool_tip,
            @Nullable List<@NonNull IconQuad> tool_tip_icons,
            @NonNull GameAction action, @NonNull GameAction dec_action, @Nullable Player player,
            @Nullable Class<? extends Supply> gather_supply_type) {
        super(viewer, icon_quad, tool_tip, tool_tip_icons, action, dec_action);
        this.player_interface = player_interface;
        this.player = player;
        this.gather_supply_type = gather_supply_type;
    }

    public void setContainers(@NonNull Building current_building, @NonNull DeployType deploy_type,
            @Nullable Class<?> supply_type) {
        this.current_building = current_building;
        this.deploy_type = deploy_type;
        this.supply_type = supply_type;
        if (!current_building.isDead() && current_building.getDeployContainer(deploy_type) != null) // may have none
            num_orders = current_building.getDeployContainer(deploy_type).getNumOrders();
    }

    @Override
    protected int getDisplayCount() {
        int count = computeCount();
        if (player != null && gather_supply_type != null) {
            count += player.getGathererCount(gather_supply_type, current_building);
        }
        return count;
    }

    @Override
    public int computeCount() {
        if (current_building != null && !current_building.isDead()) {
            DeployContainer deploy_container = current_building.getDeployContainer(deploy_type);
            if (deploy_container == null)
                return 0;
            return Math.min(deploy_container.getMaxSupplyCount(),
                    Math.max(0, deploy_container.getNumSupplies() + getOrderDiff()));
        } else
            return 0;
    }

    @Override
    public boolean renderInfinite() {
        return false;
    }

    public int getOrderDiff() {
        if (current_building != null && !current_building.isDead() && current_building.getDeployContainer(
                deploy_type) != null) {
            return num_orders - current_building.getDeployContainer(deploy_type).getNumOrders();
        } else {
            return 0;
        }
    }

    private void order(int num) {
        if (current_building != null && !current_building.isDead() && num != 0
                && current_building.getDeployContainer(deploy_type) != null)
            player_interface.deployUnits(current_building, deploy_type, num);
    }

    @Override
    protected void increase(int amount) {
        if (current_building == null || current_building.isDead()) { // no building (yet)
            return;
        }

        if (current_building.getDeployContainer(deploy_type) == null) // a building (a ship) that can't deploy this
            return;
        if (current_building instanceof Ship ship) {
            // Handle ships case
            var hr = ship.getShipHR();
            if (hr == null) // a ship not yet built
                return;
            int num_units;
            if (ship.getDeployContainer(deploy_type) instanceof CrewDeployContainer crew) {
                num_units = crew.aboard();
            } else switch (deploy_type) {
                case DeployType.ROCK_WARRIOR, DeployType.IRON_WARRIOR, DeployType.RUBBER_WARRIOR -> {
                    num_units = hr.countUnitsOfType(supply_type);
                }
                case DeployType.PEON, DeployType.PEON_HARVEST_TREE, DeployType.PEON_HARVEST_ROCK,
                        DeployType.PEON_HARVEST_IRON, DeployType.PEON_HARVEST_RUBBER -> {
                            num_units = hr.countPeons();
                        }
                default -> {
                    SupplyContainer held = ship.getSupplyContainer(supply_type); // none for New Tides' stores
                    num_units = held == null ? 0 : Math.min(hr.countPeons(), held.getNumSupplies());
                }
            }
            num_units -= ship.getDeployContainer(deploy_type).getNumSupplies();
            if (order_size + amount > num_units) {
                amount = Math.max(0, num_units - order_size);
            }
            order_size += amount;
            num_orders += amount;
        } else {
            // Handle original building case
            int num_units = current_building.getUnitContainer().getNumSupplies();
            int num_supplies = Integer.MAX_VALUE;
            if (supply_type != null) {
                SupplyContainer held = current_building.getSupplyContainer(supply_type); // may be missing
                num_supplies = held == null ? 0 : held.getNumSupplies();
            }

            if (num_units > getOrderDiff() && num_supplies > getOrderDiff()) {
                if (amount > num_units - getOrderDiff()) {
                    amount = num_units - getOrderDiff();
                }
                if (supply_type != null && amount > num_supplies - getOrderDiff()) {
                    amount = num_supplies - getOrderDiff();
                }
                order_size += amount;
                num_orders += amount;
            }
        }
    }

    @Override
    protected void decrease(int amount) {
        if (current_building == null || current_building.isDead() || current_building.getDeployContainer(
                deploy_type) == null) return;

        if (computeCount() > 0) {
            int num_units = current_building.getDeployContainer(deploy_type).getNumSupplies();

            if (num_units > -getOrderDiff()) {
                if (amount > num_units + getOrderDiff()) {
                    amount = num_units + getOrderDiff();
                }
                order_size -= amount;
                num_orders -= amount;
            }
        } else if (player != null && gather_supply_type != null
                && player.getGathererCount(gather_supply_type, current_building) > 0) {
                    player_interface.recallGatherers(current_building, gather_supply_type, amount);
                    viewer.getPicker().forgetLastOrder();
                }
    }

    @Override
    protected void release() {
        order(order_size);
        order_size = 0;
    }

    @Override
    protected int getOrderSize() {
        return order_size;
    }

    @Override
    protected float getProgress() {
        if (current_building != null && !current_building.isDead() && current_building.getDeployContainer(
                deploy_type) != null)
            return current_building.getDeployContainer(deploy_type).getBuildProgress();
        else
            return 0;
    }

    @Override
    protected boolean isLocked() {
        return deploy_type != null && viewer.getLocalPlayer().isLocked(com.oddlabs.tt.model.Unlocks.keyFor(
                deploy_type));
    }

    @Override
    public boolean hasToolTip() { // a locked one still says what it is
        return true;
    }

    @Override
    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) { // the unit card under the tip
        super.appendToolTip(tool_tip_box);
        if (isLocked())
            tool_tip_box.append(" - " + UnitInfoText.locked());
        int unit = UnitInfoText.unitFor(deploy_type);
        if (unit >= 0 && viewer.getWorld().isExtended()) {
            String uses = usesLine();
            if (uses != null)
                tool_tip_box.append("\n" + uses);
            tool_tip_box.append("\n" + UnitInfoText.forTraining(viewer.getLocalPlayer(), unit));
        }
    }

    /** What one of them takes, and for how long. */
    private @Nullable String usesLine() {
        if (current_building == null || current_building.isDead())
            return null;
        DeployContainer c = current_building.getDeployContainer(deploy_type);
        String key = c == null ? null : weaponKey(c.getDeploySupplyType(), ExtendedCombat.isVikings(
                current_building.getOwner()));
        if (key == null)
            return null;
        int per = c instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : c instanceof RareDeployContainer r ? r.getWeaponsPerUnit() : 1;
        String what = ActionButtonPanel.i18n(key, per);
        if (c instanceof RareDeployContainer rare) {
            String extra = TierButton.costText(rare.getCost());
            if (!extra.isEmpty())
                what += ", " + extra;
        }
        int tenths = Math.round(c.getSecondsPerDeploy() * 10);
        String time = tenths % 10 == 0 ? "" + tenths / 10 : tenths / 10 + "." + tenths % 10;
        return ActionButtonPanel.i18n("train_uses", what, time);
    }

    private static @Nullable String weaponKey(@Nullable Class<?> weapon, boolean vikings) {
        if (weapon == RockAxeWeapon.class)
            return "uses_rock";
        if (weapon == IronAxeWeapon.class)
            return "uses_iron";
        if (weapon == RubberAxeWeapon.class)
            return "uses_chicken";
        if (weapon == CrystalWeapon.class)
            return "uses_crystal";
        if (weapon == DiamondWeapon.class)
            return "uses_diamond";
        if (weapon == DartWeapon.class)
            return vikings ? "uses_firepots" : "uses_darts";
        return null;
    }
}
