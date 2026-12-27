package com.oddlabs.tt.player.ai.sim;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the headless training matches measure for each player (AIMatchRunner prints it as a STATS line):
 * <ul>
 * <li>towers: how many it ever raised, how many still stand, how many were manned when looked at, and how many enemy
 * units fell within a tower's reach of one of its manned towers ("tower kills") - the measure of tower placement;</li>
 * <li>pathing: of the units that were walking, the share that had barely moved ten seconds later ("stalled") - the
 * measure of how well its units find their way;</li>
 * <li>the minute of its first kill and of its first building razed.</li>
 * </ul>
 * Only looks; changes nothing in the game.
 */
final class TrainingStats {
    private static final float TOWER_REACH = 16f;
    private static final float STALL_DIST_SQ = 1.5f * 1.5f;

    private final @NonNull World world;
    private final Player @NonNull [] players;
    private final Map<Player, Set<Building>> towers = new HashMap<>();
    private final Map<Player, Integer> tower_kills = new HashMap<>();
    private final Map<Player, Integer> manned_samples = new HashMap<>();
    private final Map<Player, Integer> tower_samples = new HashMap<>();
    private final Map<Player, Integer> walking = new HashMap<>();
    private final Map<Player, Integer> stalled = new HashMap<>();
    private final Map<Unit, float[]> last = new HashMap<>();
    private final Map<Player, Float> first_kill = new HashMap<>();
    private final Map<Player, Map<String, Integer>> stall_by = new HashMap<>();

    TrainingStats(@NonNull World world, Player @NonNull [] players) {
        this.world = world;
        this.players = players;
        World.FallListener before = world.getFallListener();
        world.setFallListener(u -> {
            fell(u);
            if (before != null)
                before.fell(u);
        });
    }

    private void fell(@NonNull Unit victim) {
        for (Player p : players) {
            if (!p.isEnemy(victim.getOwner()))
                continue;
            for (Building t : towers.getOrDefault(p, Set.of()))
                if (!t.isDead() && t.getUnitCount() > 0 && d2(t, victim) < TOWER_REACH * TOWER_REACH) {
                    tower_kills.merge(p, 1, Integer::sum);
                    break;
                }
        }
    }

    /** Every ten seconds of game time. */
    void sample(float minute) {
        for (Player p : players) {
            Set<Building> seen = towers.computeIfAbsent(p, k -> new HashSet<>());
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (s instanceof Building b && !b.isDead() && b.isComplete()
                        && b.getTemplate().getTemplateID() == Race.BUILDING_TOWER) {
                    seen.add(b);
                    tower_samples.merge(p, 1, Integer::sum);
                    if (b.getUnitCount() > 0)
                        manned_samples.merge(p, 1, Integer::sum);
                } else if (s instanceof Unit u && !u.isDead() && !u.isMounted()) {
                    float[] was = last.get(u);
                    if (was != null && was[2] > 0f && u.isMoving()) {
                        walking.merge(p, 1, Integer::sum);
                        float dx = u.getPositionX() - was[0], dy = u.getPositionY() - was[1];
                        if (dx * dx + dy * dy < STALL_DIST_SQ) {
                            stalled.merge(p, 1, Integer::sum);
                            var c = u.getPrimaryController();
                            stall_by.computeIfAbsent(p, k -> new java.util.TreeMap<>()).merge(
                                    (u.isWarrior() ? "w:" : "p:") + (c == null ? "-" : c.getClass().getSimpleName()) + (c instanceof com.oddlabs.tt.model.behaviour.WalkController wc ? far(
                                            u, wc.getTarget()) : ""), 1, Integer::sum);
                        }
                    }
                    last.put(u, new float[]{u.getPositionX(), u.getPositionY(), u.isMoving() ? 1f : 0f});
                }
            }
            if (!first_kill.containsKey(p) && p.getUnitsKilled() > 0)
                first_kill.put(p, minute);
        }
        last.keySet().removeIf(Unit::isDead);
        if (TRACE != null && Math.abs(minute - Math.round(minute)) < 0.01f && minute <= 8f)
            for (Player p : players)
                if (p.getAI() != null && p.getAI().getClass().getSimpleName().equals(TRACE))
                    System.out.println("TRACE " + minute + "m " + trace(p));
    }

    private static final String TRACE = System.getenv("TT_TRACE");

    private static @NonNull String trace(@NonNull Player p) {
        StringBuilder sb = new StringBuilder();
        Map<String, Integer> ctl = new java.util.TreeMap<>();
        for (Selectable<?> s : p.getUnits().getSet()) {
            if (s instanceof Unit u && !u.isDead()) {
                var c = u.getPrimaryController();
                ctl.merge((u.isWarrior() ? "w:" : "p:") + (c == null ? "-" : c.getClass().getSimpleName()), 1,
                        Integer::sum);
            } else if (s instanceof Building b && !b.isDead()) {
                sb.append(b.getTemplate().getTemplateID()).append(b.isComplete() ? "" : "?").append(" in=").append(
                        b.getUnitContainer() != null ? b.getUnitContainer().getNumSupplies() : -1);
                if (b.getTemplate().getTemplateID() == Race.BUILDING_ARMORY) {
                    sb.append(" wood=").append(b.getSupplyContainer(
                            com.oddlabs.tt.landscape.TreeSupply.class).getNumSupplies()).append(" rock=").append(
                                    b.getSupplyContainer(
                                            com.oddlabs.tt.model.RockSupply.class).getNumSupplies()).append(
                                                    " rockAxe=").append(b.getSupplyContainer(
                                                            com.oddlabs.tt.model.weapon.RockAxeWeapon.class).getNumSupplies()).append(
                                                                    " orders=").append(b.getBuildSupplyContainer(
                                                                            com.oddlabs.tt.model.weapon.RockAxeWeapon.class).getNumOrders());
                }
                sb.append("; ");
            }
        }
        return sb + " units " + ctl;
    }

    @NonNull
    String line(@NonNull Player p, @NonNull String ai) {
        Set<Building> seen = towers.getOrDefault(p, Set.of());
        int standing = 0;
        for (Building t : seen)
            if (!t.isDead())
                standing++;
        int ts = tower_samples.getOrDefault(p, 0);
        int w = walking.getOrDefault(p, 0);
        return String.format(
                "STATS %s towers=%d standing=%d manned=%.0f%% tower_kills=%d stalled=%.1f%%(%d) kills=%d lost=%d razed=%d first_kill=%s",
                ai, seen.size(), standing, ts == 0 ? 0f : 100f * manned_samples.getOrDefault(p, 0) / ts,
                tower_kills.getOrDefault(p, 0), w == 0 ? 0f : 100f * stalled.getOrDefault(p, 0) / w, w,
                p.getUnitsKilled(), p.getUnitsLost(), p.getBuildingsDestroyed(),
                first_kill.containsKey(p) ? String.format("%.1fm", first_kill.get(
                        p)) : "-") + " stall_by=" + stall_by.getOrDefault(p, Map.of());
    }

    private static @NonNull String far(@NonNull Unit u, com.oddlabs.tt.util.@NonNull Target t) {
        float dx = t.getPositionX() - u.getPositionX(), dy = t.getPositionY() - u.getPositionY();
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        return d < 4f ? "@near" : d < 12f ? "@mid" : "@far";
    }

    private static float d2(@NonNull Selectable<?> a, @NonNull Selectable<?> b) {
        float dx = a.getPositionX() - b.getPositionX(), dy = a.getPositionY() - b.getPositionY();
        return dx * dx + dy * dy;
    }
}
