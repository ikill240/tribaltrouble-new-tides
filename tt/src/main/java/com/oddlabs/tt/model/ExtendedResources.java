package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.render.SpriteKey;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Extended rules: the four extra resources (gold, crystal, herbs, coal) and the armory stores that pay for things.
 * <ul>
 * <li>Where the new deposits lie: next to the map's own rock and iron fields (coal and herbs by the rocks, gold and
 * crystal by the iron), so every start has some within reach. Placed once, right after the classic resources, from
 * the world's random - the classic placement is untouched.</li>
 * <li>Costs over all eight resources ({@link #STORES} order) and who pays: the building itself when it is an armory,
 * else the owner's first armory with enough in store.</li>
 * </ul>
 */
public final class ExtendedResources {
    /** The new resources, in the order the HUD shows them. */
    public static final @NonNull Class<? extends Supply> @NonNull [] RARE = rare();
    /** Every stored resource, in cost-array order: wood, rock, iron, chicken, gold, crystal, herbs, coal. */
    public static final @NonNull Class<? extends Supply> @NonNull [] STORES = stores();
    public static final int WOOD = 0, ROCK = 1, IRON = 2, CHICKEN = 3, GOLD = 4, CRYSTAL = 5, HERBS = 6, COAL = 7;
    public static final int DIAMOND = 8;
    public static final int NUM_STORES = 9;

    private static final int START_CLEARANCE = 9; // cells kept free around every start
    private static final int SEARCH_RADIUS = 7;

    private ExtendedResources() {
    }

    @SuppressWarnings("unchecked")
    private static @NonNull Class<? extends Supply> @NonNull [] rare() {
        return new Class[]{GoldSupply.class, CrystalSupply.class, HerbSupply.class, CoalSupply.class, DiamondSupply.class};
    }

    @SuppressWarnings("unchecked")
    private static @NonNull Class<? extends Supply> @NonNull [] stores() {
        return new Class[]{TreeSupply.class, RockSupply.class, IronSupply.class, RubberSupply.class, GoldSupply.class, CrystalSupply.class, HerbSupply.class, CoalSupply.class, DiamondSupply.class};
    }

    public static boolean isRare(@Nullable Class<?> type) {
        for (Class<?> c : RARE)
            if (c == type)
                return true;
        return false;
    }

    /** Index into {@link #RARE} or -1. */
    public static int rareIndex(@Nullable Class<?> type) {
        for (int i = 0; i < RARE.length; i++)
            if (RARE[i] == type)
                return i;
        return -1;
    }

    // ------------------------------------------------------------------ placement

    public static void placeDeposits(@NonNull World world, @NonNull List<int[]> rocks, @NonNull List<int[]> irons,
            float @NonNull [] @NonNull [] starts) {
        int[][] start_cells = new int[starts.length][];
        for (int i = 0; i < starts.length; i++)
            start_cells[i] = new int[]{UnitGrid.toGridCoordinate(starts[i][0]), UnitGrid.toGridCoordinate(
                    starts[i][1])};
        List<List<int[]>> rock_fields = clusters(rocks);
        List<List<int[]>> iron_fields = clusters(irons);
        int placed = 0;
        // Iron > coal > gold > crystal > diamond, as shares of the map's iron (25 per deposit)
        int iron_total = Math.max(8, irons.size()) * 25;
        List<List<int[]>> coal_f = new ArrayList<>(), herb_f = new ArrayList<>(), diamond_f = new ArrayList<>();
        for (int i = 0; i < rock_fields.size(); i++)
            (i % 3 == 0 ? coal_f : i % 3 == 1 ? herb_f : diamond_f).add(rock_fields.get(i));
        List<List<int[]>> gold_f = new ArrayList<>(), crystal_f = new ArrayList<>();
        for (int i = 0; i < iron_fields.size(); i++)
            (i % 2 == 0 ? gold_f : crystal_f).add(iron_fields.get(i));
        if (diamond_f.isEmpty() && !coal_f.isEmpty())
            diamond_f.add(coal_f.get(coal_f.size() - 1));
        if (crystal_f.isEmpty() && !gold_f.isEmpty())
            crystal_f.add(gold_f.get(gold_f.size() - 1));
        placed += spread(world, coal_f, CoalSupply.class, start_cells,
                iron_total * 55 / 100 / CoalSupply.INITIAL_SUPPLIES);
        for (List<int[]> f : herb_f)
            placed += place(world, f, HerbSupply.class, start_cells, Math.max(2, Math.min(4, f.size() / 3)));
        placed += spread(world, gold_f, GoldSupply.class, start_cells,
                iron_total * 30 / 100 / GoldSupply.INITIAL_SUPPLIES);
        placed += spread(world, crystal_f, CrystalSupply.class, start_cells,
                iron_total * 16 / 100 / CrystalSupply.INITIAL_SUPPLIES);
        placed += spread(world, diamond_f, DiamondSupply.class, start_cells,
                iron_total * 7 / 100 / DiamondSupply.INITIAL_SUPPLIES);
        IO.println("num_rare = " + placed);
    }

    /** Groups positions lying within two cells of each other (in list order, so the same on every client). */
    private static @NonNull List<List<int[]>> clusters(@NonNull List<int[]> positions) {
        Map<Long, Integer> at = new HashMap<>();
        for (int i = 0; i < positions.size(); i++)
            at.put(key(positions.get(i)[0], positions.get(i)[1]), i);
        boolean[] seen = new boolean[positions.size()];
        List<List<int[]>> result = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) {
            if (seen[i])
                continue;
            List<int[]> cluster = new ArrayList<>();
            List<Integer> open = new ArrayList<>();
            open.add(i);
            seen[i] = true;
            for (int o = 0; o < open.size(); o++) {
                int[] p = positions.get(open.get(o));
                cluster.add(p);
                for (int dy = -2; dy <= 2; dy++)
                    for (int dx = -2; dx <= 2; dx++) {
                        Integer j = at.get(key(p[0] + dx, p[1] + dy));
                        if (j != null && !seen[j]) {
                            seen[j] = true;
                            open.add(j);
                        }
                    }
            }
            result.add(cluster);
        }
        return result;
    }

    private static long key(int x, int y) {
        return ((long) y << 32) | (x & 0xffffffffL);
    }

    /**
     * Places about n deposits of a kind over its fields, round the fields in turn (at least one, at most 4 a field).
     */
    private static int spread(@NonNull World world, @NonNull List<List<int[]>> fields,
            @NonNull Class<? extends Supply> type,
            int @NonNull [] @NonNull [] starts, int n) {
        if (fields.isEmpty())
            return 0;
        n = Math.max(1, n);
        int done = 0;
        for (int i = 0; i < fields.size() && done < n; i++) {
            int left = fields.size() - i;
            int want = Math.max(1, Math.min(4, (n - done + left - 1) / left));
            done += place(world, fields.get(i), type, starts, want);
        }
        return done;
    }

    private static int place(@NonNull World world, @NonNull List<int[]> field, @NonNull Class<? extends Supply> type,
            int @NonNull [] @NonNull [] starts, int want) {
        UnitGrid grid = world.getUnitGrid();
        int size = grid.getGridSize();
        long sx = 0, sy = 0;
        for (int[] p : field) {
            sx += p[0];
            sy += p[1];
        }
        int cx = (int) (sx / field.size());
        int cy = (int) (sy / field.size());
        SpriteKey[] sprites = world.getLandscapeResources().getIronFragments();
        int done = 0;
        for (int r = 2; r <= SEARCH_RADIUS && done < want; r++) {
            for (int i = 0; i < 8 * r && done < want; i++) {
                // walk the ring of radius r, starting on the side away from the field's first cell
                int[] c = ring(cx, cy, r, i);
                int x = c[0], y = c[1];
                if (!free(grid, size, x, y, starts))
                    continue;
                float px = UnitGrid.coordinateFromGrid(x) + (world.getRandom().nextFloat() - .5f);
                float py = UnitGrid.coordinateFromGrid(y) + (world.getRandom().nextFloat() - .5f);
                float rotation = world.getRandom().nextFloat() * 360f;
                SpriteKey sprite = sprites[(x + y) % sprites.length];
                if (type == GoldSupply.class)
                    new GoldSupply(world, sprite, 2f, x, y, px, py, rotation, true);
                else if (type == CrystalSupply.class)
                    new CrystalSupply(world, sprite, 2f, x, y, px, py, rotation, true);
                else if (type == DiamondSupply.class)
                    new DiamondSupply(world, sprite, 2f, x, y, px, py, rotation, true);
                else if (type == HerbSupply.class)
                    new HerbSupply(world, sprite, 2f, x, y, px, py, rotation, true);
                else
                    new CoalSupply(world, sprite, 2f, x, y, px, py, rotation, true);
                done++;
                i += 2; // a little apart, not a solid wall
            }
        }
        return done;
    }

    private static int @NonNull [] ring(int cx, int cy, int r, int i) {
        int side = i / (2 * r), t = i % (2 * r);
        return switch (side) {
            case 0 -> new int[]{cx - r + t, cy - r};
            case 1 -> new int[]{cx + r, cy - r + t};
            case 2 -> new int[]{cx + r - t, cy + r};
            default -> new int[]{cx - r, cy + r - t};
        };
    }

    private static boolean free(@NonNull UnitGrid grid, int size, int x, int y, int @NonNull [] @NonNull [] starts) {
        if (x < 3 || y < 3 || x >= size - 3 || y >= size - 3)
            return false;
        if (grid.getRegion(x, y) == null || grid.isGridOccupied(x, y) || grid.isWater(x, y))
            return false;
        for (int[] s : starts)
            if (Math.abs(s[0] - x) < START_CLEARANCE && Math.abs(s[1] - y) < START_CLEARANCE)
                return false;
        // keep paths open: no more than three occupied neighbours
        int blocked = 0;
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++)
                if ((dx != 0 || dy != 0) && (grid.getRegion(x + dx, y + dy) == null || grid.isGridOccupied(x + dx,
                        y + dy)))
                    blocked++;
        return blocked <= 3;
    }

    // ------------------------------------------------------------------ stores

    /** The armory stores of b for every resource (all eight when Extended), or null if it stores nothing. */
    public static boolean hasStores(@NonNull Building b, int @NonNull [] cost) {
        for (int i = 0; i < cost.length && i < STORES.length; i++) {
            if (cost[i] <= 0)
                continue;
            SupplyContainer c = b.getSupplyContainer(STORES[i]);
            if (c == null || c.getNumSupplies() < cost[i])
                return false;
        }
        return true;
    }

    /** here when it stores resources (an armory), else the owner's first armory that can pay (army order). */
    public static @Nullable Building findPayer(@NonNull Player owner, @Nullable Building here, int @NonNull [] cost) {
        if (here != null && here.getSupplyContainer(TreeSupply.class) != null)
            return hasStores(here, cost) ? here : null;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof Building b && !b.isDead() && b.getSupplyContainer(TreeSupply.class) != null
                    && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES) && hasStores(b, cost))
                return b;
        }
        return null;
    }

    /** Takes (sign 1) or gives back (sign -1) cost at payer; giving back stops at what the stores can hold. */
    public static void pay(@NonNull Building payer, int @NonNull [] cost, int sign) {
        for (int i = 0; i < cost.length && i < STORES.length; i++) {
            if (cost[i] <= 0)
                continue;
            SupplyContainer c = payer.getSupplyContainer(STORES[i]);
            if (c != null)
                c.increaseSupply(-sign * cost[i]);
        }
    }

    /** Sum of one resource over all the owner's armories (for the AI and the HUD). */
    public static int stock(@NonNull Player owner, @NonNull Class<?> type) {
        int n = 0;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof Building b && !b.isDead() && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
                SupplyContainer c = b.getSupplyContainer(type);
                if (c != null)
                    n += c.getNumSupplies();
            }
        }
        return n;
    }
}
