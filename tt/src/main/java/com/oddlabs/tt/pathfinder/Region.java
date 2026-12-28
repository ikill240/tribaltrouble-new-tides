package com.oddlabs.tt.pathfinder;

import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.util.DebugRender;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Region extends Node {
    private final Map<Class<?>, List<?>> object_lists = new HashMap<>();
    // Was ArrayList<Region>, making link()'s own r1.neighbours.contains(r2) check an O(n) linear
    // scan - called for every 8-directional neighbor pair across the ENTIRE unit grid (16.7
    // million cells x 8 = ~134 million calls at SIZE_UNREAL's 4096x4096 unit-grid resolution), so
    // this cost compounded directly with both map size AND how many neighbors a given region
    // happened to accumulate (worse on more fragmented/coastal terrain, which large maps produce
    // more of). LinkedHashSet keeps the same "add, then iterate once, in roughly insertion order"
    // usage this class already relies on (see the three plain for-each loops below), while making
    // contains() O(1) instead of O(n) - this was likely a major, if not the primary, contributor
    // to SIZE_UNREAL generation appearing to hang.
    private final Set<Region> neighbours = new LinkedHashSet<>();
    private final java.util.ArrayList<Region> neighbour_list = new java.util.ArrayList<>(); // the same regions in the same order, walked without an iterator by the path search

    private int center_x;
    private int center_y;
    /** New Tides: what the hills in this region add to a way through it, in percent of its length. */
    int climb;

    @Override
    public int getGridX() {
        return center_x;
    }

    @Override
    public int getGridY() {
        return center_y;
    }

    public void setPosition(int center_x, int center_y) {
        this.center_x = center_x;
        this.center_y = center_y;
        graph_version++; // the search's estimates use the centres
    }

    @Override
    public @NonNull String toString() {
        return "Region: " + center_x + " " + center_y;
    }

    @Override
    public @NonNull PathNode newPath() {
        Node graph_node = this;
        assert graph_node != null;
        RegionNode current_node = null;
        while (graph_node != null) {
            current_node = new RegionNode(current_node, (Region) graph_node);
            graph_node = graph_node.getParent();
        }
        return current_node;
    }

    public boolean isNeighbour(@NonNull Region r) {
        return neighbours.contains(r);
    }

    public static void link(@Nullable Region r1, @Nullable Region r2) {
        if (r1 == null || r2 == null || r1 == r2 || r1.neighbours.contains(r2))
            return;
        r1.addNeighbour(r2);
        r2.addNeighbour(r1);
        graph_version++; // cached region paths are out of date
    }

    // ---- region path cache (PathFinder.findPathRegion)
    private static int graph_version;

    /**
     * Whether there is a way at all. A search that finds none looks at every region that can be reached, and people
     * who hunt a ship or lay a bridge asked for one after another. The regions that hang together share a mark.
     */
    public static boolean connected(Region a, Region b) {
        a.markWhole();
        return b.whole_version == graph_version && b.whole == a.whole;
    }

    private int whole;
    private int whole_version = -1;
    private static int wholes;

    private void markWhole() {
        if (whole_version == graph_version) {
            return;
        }
        int mark = ++wholes;
        java.util.ArrayList<Region> open = new java.util.ArrayList<>();
        open.add(this);
        whole = mark;
        whole_version = graph_version;
        for (int i = 0; i < open.size(); i++) {
            java.util.ArrayList<Region> next = open.get(i).neighbour_list;
            for (int k = 0, n = next.size(); k < n; k++) {
                Region r = next.get(k);
                if (r.whole_version != graph_version) {
                    r.whole = mark;
                    r.whole_version = graph_version;
                    open.add(r);
                }
            }
        }
    }

    private static final Region @NonNull [] NO_PATH = new Region[0];
    private static final int MAX_CACHED_PATHS = 48; // per source region
    private java.util.@Nullable HashMap<Region, Region[]> path_cache;
    private int path_cache_version;

    /** The path to dst found earlier (dst, its parent, ... this), NO_PATH if there is none, null if not known. */
    Region @Nullable [] cachedPath(@NonNull Region dst) {
        if (path_cache == null || path_cache_version != graph_version)
            return null;
        return path_cache.get(dst);
    }

    void cachePath(@NonNull Region dst, @Nullable Region end) {
        if (path_cache == null)
            path_cache = new java.util.HashMap<>();
        if (path_cache_version != graph_version || path_cache.size() >= MAX_CACHED_PATHS) {
            path_cache.clear();
            path_cache_version = graph_version;
        }
        if (end == null) {
            path_cache.put(dst, NO_PATH);
            return;
        }
        int n = 0;
        for (Node r = end; r != null; r = r.getParent())
            n++;
        Region[] chain = new Region[n];
        int i = 0;
        for (Node r = end; r != null; r = r.getParent())
            chain[i++] = (Region) r;
        path_cache.put(dst, chain);
    }

    /** The cached path's end, its parent chain set again exactly as the search left it; null for NO_PATH. */
    static @Nullable Region restorePath(Region @NonNull [] chain) {
        if (chain.length == 0)
            return null;
        for (int i = 0; i < chain.length; i++)
            chain[i].restoreParent(i + 1 < chain.length ? chain[i + 1] : null);
        return chain[0];
    }

    public <K> @NonNull List<K> getObjects(Class<? super K> key) {
        // Asking makes no list: one for every kind of thing in every region was a good part of the game's memory.
        @SuppressWarnings("unchecked") List<K> list = (List<K>) object_lists.get(key);
        return list != null ? list : List.of();
    }

    public <K> void registerObject(Class<? super K> key, K object) {
        @SuppressWarnings("unchecked") List<K> list = (List<K>) object_lists.computeIfAbsent(key,
                k -> new ArrayList<>(4));
        list.add(object);
    }

    public <K> void unregisterObject(Class<? super K> key, K object) {
        @SuppressWarnings("unchecked") List<K> list = (List<K>) object_lists.get(key);
        assert list != null : "Unknown key";
        list.remove(object);
    }

    /** Cuts this region off from every neighbour (a bridge's region when the bridge falls). */
    public void unlinkAll() {
        graph_version++;
        for (Region n : neighbours) {
            n.neighbours.remove(this);
            n.neighbour_list.remove(this);
        }
        neighbours.clear();
        neighbour_list.clear();
    }

    private void addNeighbour(Region n) {
        if (neighbours.add(n))
            neighbour_list.add(n);
    }

    @Override
    public boolean addNeighbours(@NonNull PathFinderAlgorithm finder, UnitGrid unit_grid) {
        for (int i = 0, n = neighbour_list.size(); i < n; i++) {
            Region neighbour = neighbour_list.get(i);
            if (unit_grid.open_country) {
                int way = estimateCost(neighbour.getGridX(), neighbour.getGridY());
                way += way * (climb + neighbour.climb) / 200;
                if (!neighbour.isVisited() || neighbour.isBetterFrom(this, way))
                    PathFinder.addToOpenList(finder, neighbour, this, way);
            } else if (!neighbour.isVisited())
                PathFinder.addToOpenList(finder, neighbour, this, estimateCost(neighbour.getGridX(),
                        neighbour.getGridY()));
        }
        return false;
    }

    public void debugRenderConnectionsReset() {
        if (!isVisited())
            return;
        setVisited(false);
        for (Region neighbour : neighbours) {
            neighbour.debugRenderConnectionsReset();
        }
    }

    public void debugRenderConnections(@NonNull HeightMap heightmap) {
        if (isVisited())
            return;
        setVisited(true);
        for (Region neighbour : neighbours) {
            float x1 = UnitGrid.coordinateFromGrid(getGridX());
            float y1 = UnitGrid.coordinateFromGrid(getGridY());
            float z1 = heightmap.getNearestHeight(x1, y1) + 2f;
            float x2 = UnitGrid.coordinateFromGrid(neighbour.getGridX());
            float y2 = UnitGrid.coordinateFromGrid(neighbour.getGridY());
            float z2 = heightmap.getNearestHeight(x2, y2) + 2f;
            DebugRender.drawLine(x1, y1, z1, x2, y2, z2, 1f, 1f, 0f);
            neighbour.debugRenderConnections(heightmap);
        }
    }
}
