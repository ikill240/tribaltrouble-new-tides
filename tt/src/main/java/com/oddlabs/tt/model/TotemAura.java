package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * The arsenal's small war building, every couple of seconds (fixed scan order, so deterministic):
 * <ul>
 * <li>War Totem (Natives): your warriors close by move 10 % faster and throw a metre further.</li>
 * <li>Rune Stone (Vikings): your warriors close by aim and strike 20 % surer.</li>
 * </ul>
 * Cheap to raise, so a few can mark a battle line.
 * <p>Its upgrades, researched at any totem / stone ( - ):
 * <ul>
 * <li>Rune Reach: the blessing reaches 2 cells further per level.</li>
 * <li>Rune Might: per level, Vikings strike 10 % surer and 5 % faster; Natives move 5 % faster and throw half a metre
 * further.</li>
 * <li>Rune Ward: warriors close by are mended, a hit point every 4 s (every 2 s at level 2).</li>
 * </ul>
 */
final class TotemAura implements ScanFilter {
    static final float PERIOD = 2f;
    static final int RADIUS = 7;

    private final @NonNull LandBuilding totem;
    private final boolean vikings;
    private final List<Selectable<?>> found = new ArrayList<>();
    private float time;
    private int beat; // Rune Ward mends on every 2nd beat at level 1, every beat at level 2

    TotemAura(@NonNull LandBuilding totem, boolean vikings) {
        this.totem = totem;
        this.vikings = vikings;
    }

    void animate(float t) {
        time += t;
        if (time < PERIOD)
            return;
        time -= PERIOD;
        found.clear();
        totem.getUnitGrid().scan(this, totem.getGridX(), totem.getGridY());
        com.oddlabs.tt.player.Player owner = totem.getOwner();
        int might = owner.getUpgradeLevel(ResearchContainer.RUNE_MIGHT);
        int ward = owner.getUpgradeLevel(ResearchContainer.RUNE_WARD);
        boolean mend = ward >= 2 || ward == 1 && (beat & 1) == 0;
        beat++;
        for (Selectable<?> s : found) {
            if (!(s instanceof Unit u) || u.isDead() || !u.isWarrior() || owner.isEnemy(u.getOwner()))
                continue;
            if (vikings)
                u.applyCourageBuff(PERIOD * .99f, 1f, 0f, 1f + .05f * might, 1.2f + .1f * might, 0f);
            else
                u.applyCourageBuff(PERIOD * .99f, 1.1f + .05f * might, 1f + .5f * might, 1f, 1f, 0f);
            if (mend)
                u.heal(1);
        }
        found.clear();
    }

    @Override
    public int getMinRadius() {
        return 0;
    }

    @Override
    public int getMaxRadius() {
        return RADIUS + 2 * totem.getOwner().getUpgradeLevel(ResearchContainer.RUNE_REACH);
    }

    @Override
    public boolean filter(int grid_x, int grid_y, Occupant occ) {
        if (occ instanceof Unit u && !u.isDead() && !found.contains(u))
            found.add(u);
        return false;
    }
}
