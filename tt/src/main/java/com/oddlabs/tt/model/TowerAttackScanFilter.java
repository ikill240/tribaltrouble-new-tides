package com.oddlabs.tt.model;

import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.IronSpearWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberSpearWeapon;
import com.oddlabs.tt.model.weapon.ThrowingWeapon;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Tower-specific target selection, used only for units mounted in a tower (see
 * Unit.mount()/enterBuilding() - not for regular unit-vs-unit combat, which keeps using the plain
 * AttackScanFilter). Priority, highest to lowest:
 *
 * <ol>
 * <li>Ships and other non-Unit Selectables keep their existing getAttackPriority() ordering
 * (SHIP is the single highest tier in that system) - a tower shouldn't ignore a ship in
 * range to instead fixate on a warrior it may not even be able to reach.
 * <li>If more than PEON_RUSH_THRESHOLD enemy peons are in range, target a peon - a mass of
 * peons (a common early rush/harass tactic) is treated as the bigger immediate threat than
 * a single warrior or chief would be.
 * <li>Otherwise, the strongest warrior present: rubber ("chicken") and iron warriors first, then
 * rock warriors.
 * <li>A chieftain, but only once no warriors qualify above - chiefs are high-value but
 * comparatively fragile targets that would otherwise draw tower fire away from the actual
 * warrior threat they're often escorted by.
 * <li>A peon, if that's the only thing in range (below the rush threshold).
 * <li>Any other enemy building (quarters, armory, etc.) via the original priority ordering.
 * </ol>
 */
public final class TowerAttackScanFilter implements TargetPickingScanFilter {
    // How many enemy peons need to be in range before this tower prioritizes hitting one over
    // whatever warrior/chief is also present.
    private static final int PEON_RUSH_THRESHOLD = 4;

    private final int max_range;
    private final @NonNull Player owner;
    private final boolean extended;

    private @Nullable Selectable<?> best_other; // ships, buildings - via original getAttackPriority()
    private AttackScanFilter.@NonNull Priority best_other_priority = AttackScanFilter.Priority.NONE;
    private @Nullable Unit best_rubber_or_iron;
    private @Nullable Unit best_rock;
    private @Nullable Unit best_chief;
    private @Nullable Unit best_peon;
    private int peon_count = 0;

    public TowerAttackScanFilter(@NonNull Player owner, int max_range) {
        this.owner = owner;
        this.max_range = max_range;
        this.extended = owner.getWorld().isExtended();
    }

    public @Nullable Selectable<?> removeTarget() {
        Selectable<?> result;
        boolean warriors = best_rubber_or_iron != null || best_rock != null || best_chief != null
                || peon_count > PEON_RUSH_THRESHOLD;
        if (best_other != null && best_other_priority == AttackScanFilter.Priority.SHIP && !(extended && warriors)) {
            result = best_other; // a ship in range wins - in New Tides after warriors and a chief, see class comment
        } else if (peon_count > PEON_RUSH_THRESHOLD && best_peon != null) {
            result = best_peon;
        } else if (best_rubber_or_iron != null) {
            result = best_rubber_or_iron;
        } else if (best_rock != null) {
            result = best_rock;
        } else if (best_chief != null) {
            result = best_chief;
        } else if (best_peon != null) {
            result = best_peon;
        } else {
            result = best_other;
        }

        best_other = null;
        best_other_priority = AttackScanFilter.Priority.NONE;
        best_rubber_or_iron = null;
        best_rock = null;
        best_chief = null;
        best_peon = null;
        peon_count = 0;
        return result;
    }

    @Override
    public int getMinRadius() {
        return 1;
    }

    @Override
    public int getMaxRadius() {
        return max_range;
    }

    @Override
    public boolean filter(int grid_x, int grid_y, @NonNull Occupant occ) {
        if (!(occ instanceof Selectable<?> s) || s.isDead() || !owner.isEnemy(s.getOwner())
                || FogOfWar.unnoticed(owner, s)) {
            return false;
        }

        if (!(s instanceof Unit unit)) {
            // Buildings, ships, etc. - classified via the shared, existing priority system rather
            // than duplicating it here.
            AttackScanFilter.Priority priority = s.getAttackPriority();
            if (best_other_priority.value < priority.value) {
                best_other_priority = priority;
                best_other = s;
            }
            return false;
        }

        if (unit.getAbilities().hasAbilities(Abilities.MAGIC)) {
            if (best_chief == null) best_chief = unit;
            return false;
        }
        if (unit.getAbilities().hasAbilities(Abilities.HARVEST)) {
            peon_count++;
            if (best_peon == null) best_peon = unit;
            return false;
        }

        Class<? extends ThrowingWeapon> weapon_type = unit.getWeaponFactory().getType();
        if (weapon_type == RubberAxeWeapon.class || weapon_type == RubberSpearWeapon.class
                || weapon_type == IronAxeWeapon.class || weapon_type == IronSpearWeapon.class) {
            if (best_rubber_or_iron == null) best_rubber_or_iron = unit;
        } else {
            // Rock warriors, and any unrecognized weapon type (fail safe by treating it like the
            // lowest warrior tier rather than silently dropping it as a possible target) both fall
            // here - deliberately merged into one branch rather than two identical ones, which
            // errorprone flagged as suspicious duplicate code when they were separate.
            if (best_rock == null) best_rock = unit;
        }
        return false;
    }
}
