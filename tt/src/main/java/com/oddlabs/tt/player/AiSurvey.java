package com.oddlabs.tt.player;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.pathfinder.UnitGrid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

// New Tides: what a computer tribe knows about the ground. It works out the ways an enemy can come (the best way and
// the ways
// round it), watches where enemy warriors really walk and where its own peons carry goods, and from that knows which
// paths
// matter and where they narrow. Towers go where they cover those paths, walls close a narrow place down to a gate,
// patrols
// walk the main way in, and where water makes the way to an enemy long (or cuts it) the tribe learns bridges and builds
// one.
/**
 * What the ground is like, for all the computer tribes together: one look over the map, a few rows a tick. It also
 * shares out how much searching may be done in a tick, so that many tribes on a big island don't all do it at once.
 */
public class AiSurvey {

    static final int C = AiGround.C,
            ROWS = 8,
            AGAIN = 3750,
            SEARCH = 5000; // (ticks between two looks; squares looked at per tick)
    final UnitGrid grid;
    final int size, w;
    /** The last whole look. Never changed afterwards: the next one makes new ones. */
    public byte[] walk, ore;
    public HashSet<Integer> decks;
    public int version; // 0: none yet
    byte[] new_walk, new_ore;
    HashSet<Integer> new_decks;
    List<Integer> deck_list;
    int row = -1,
            last = -1,
            next,
            left;

    public AiSurvey(UnitGrid grid) {
        this.grid = grid;
        size = grid.getGridSize();
        w = (size + C - 1) / C;
    }

    public static AiSurvey of(World world) {
        if (world.ai_survey == null) world.ai_survey = new AiSurvey(world.getUnitGrid());
        return world.ai_survey;
    }

    /** The ground has changed (a bridge): looks again. Returns the version that will know about it. */
    public int again() {
        next = 0;
        return version + (row >= 0 ? 2 : 1);
    }

    /** How many squares this tribe may search this tick. */
    public int share(int most) {
        int n = Math.min(most, left);
        left -= n;
        return n;
    }

    public void tick(int tick) {
        if (tick == last) return; // (another tribe has been here)
        last = tick;
        left = SEARCH;
        if (row < 0) {
            if (tick < next) return;
            next = tick + AGAIN;
            row = 0;
            new_walk = new byte[w * w];
            new_ore = new byte[w * w];
            new_decks = new LinkedHashSet<>();
            deck_list = new ArrayList<>();
        }
        int end = Math.min(size, row + ROWS);
        for (int y = row; y < end; y++) for (int x = 0; x < size; x++) {
            if (grid.getRegion(x, y) == null) continue;
            int c = x / C + (y / C) * w;
            if (grid.isBridgeDeck(x, y)) {
                if (new_decks.add(c)) deck_list.add(c);
                continue;
            } // (narrow, but a road)
            if (new_walk[c] < 16) new_walk[c]++;
            var o = grid.getOccupant(x, y);
            if (o == null) continue;
            if (o instanceof IronSupply) new_ore[c] += 2;
            else if (o instanceof RockSupply) new_ore[c]++;
        }
        row = end;
        if (row < size) return;
        for (int c : deck_list) {
            if (new_walk[c] < 13) new_walk[c] = 13;
            // (and the strip of shore it ends on)
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                int x = (c % w) + dx,
                        y = c / w + dy;
                if (x >= 0 && y >= 0 && x < w && y < w && new_walk[x + y * w] > 0 && new_walk[x + y * w] < 5)
                    new_walk[x + y * w] = 5;
            }
        }
        walk = new_walk;
        ore = new_ore;
        decks = new_decks;
        version++;
        row = -1;
    }
}
