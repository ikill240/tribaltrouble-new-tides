package com.oddlabs.tt.player.campaign;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;
import java.util.stream.IntStream;

public final class CampaignState implements Serializable {
    @Serial
    private static final long serialVersionUID = 1;

    public static final int RACE_VIKINGS = 0; // DON'T CHANGE! will ruin serializability
    public static final int RACE_NATIVES = 1;

    public static final int DIFFICULTY_EASY = 1;
    public static final int DIFFICULTY_NORMAL = 0; //Serializable defaults to 0
    public static final int DIFFICULTY_HARD = 2;

    /** The enemy AI choice for the islands' own Easy/Normal/Hard AIs, adapting to the player. */
    public static final int ENEMY_AI_ADAPTIVE = -1;
    public static final int ISLAND_AVAILABLE = 1;
    public static final int ISLAND_UNAVAILABLE = 2;
    public static final int ISLAND_COMPLETED = 3;
    public static final int ISLAND_SEMI_AVAILABLE = 4;
    public static final int ISLAND_HIDDEN = 5;

    private int @NonNull [] island_states; // not final, see restartIslands()

    private int prev_island;
    private int current_island = -1;
    private int num_peons = 10;
    private int num_rock_warriors = 0;
    private int num_iron_warriors = 0;
    private int num_rubber_warriors = 0;
    private boolean has_rubber_weapons = false;
    private boolean has_magic0 = false;
    private boolean has_magic1 = false;

    private @NonNull String name;
    private long date;
    private int race;
    private int difficulty;
    // Which AI plays the campaign's computer opponents and allies: 0 = Standard (the original AdvancedAI tiers the
    // islands ask for), otherwise a PlayerSlot.AI_* constant (Expert/Ultra/Fable/Gauntlet). Saves made before
    // this field existed load it as 0, so existing campaigns play exactly as before.
    private int enemy_ai;
    // The New Tides campaign ("The Rising Tide", SagaCampaign) rather than the race's original one. Older saves load
    // it as false.
    private boolean saga;
    // The New Tides campaign's lasting state (null in older saves): what the tribe has unlocked (model.Unlocks keys),
    // the research it has done, and its home island - resources, units (by unit index) and buildings (type, x, y) -
    // plus the expedition about to sail (units by index, then the 8 resources).
    private int[] saga_unlocked;
    private int[] saga_research;
    private int[] saga_stock;
    private int[] saga_units;
    private int[] saga_buildings;
    private int[] saga_expedition;
    // The islands the tribe has claimed (all but home; flat arrays, older saves load them as null): each island's
    // people (SAGA_UNITS per island), its armory's stock (SAGA_STOCKS per island), its buildings as (island, type, x,
    // y) quadruples, the population it adds (15-30), how much of its wood and stone has been used up (per cent), the
    // allied tribes won over, the voyages made and a raid under way ({island, strength}, or null).
    private int[] saga_isle_units;
    private int[] saga_isle_stock;
    private int[] saga_isle_buildings;
    private int[] saga_isle_cap;
    private int[] saga_isle_depletion;
    private int[] saga_isle_regrow; // when each island's woods were first cut (minutes since 1970), 0: untouched
    private int saga_allies;
    private int saga_voyages;
    private int[] saga_raid;
    // What the tribe has put to use at home (model.Unlocks keys: built, trained, researched there); only these can be
    // used on other islands. Null in older saves (then everything learned counts).
    private int[] saga_established;
    // Where each of a claimed island's people was left: (island, unit, x, y, where) - x, y from the island's start,
    // where = the index of the building it was in (a tower's archer, a worker), -1 outside, -2 aboard a ship.
    private int[] saga_isle_people;
    // The weapons in each island's armories (SAGA_WEAPONS per island: rock, iron, rubber, crystal, diamond, darts;
    // the home is island 0).
    private int[] saga_isle_weapons;
    public static final int SAGA_WEAPONS = 6;
    // The islands held by allied tribes (won together, theirs to keep), how close the tribes are (helping each other
    // makes hiring them cheaper), and whether allies are hired for the next battle.
    private int[] saga_ally_isles;
    private int saga_friendship;
    private int saga_hired;
    private int saga_home; // the island the tribe calls home (the first one until it chooses another)
    public int[] saga_origins;        // island, x, y: where the tribe's camp stands there - buildings are kept relative to it
    public int[] saga_friends;        // island, friendship: every ally tribe (known by its island) counts for itself
    public int[] saga_hired_by;       // the islands of the allies hired for the voyage at hand
    public int[] saga_isle_friend;    // island, whose: the ally tribe whose buildings stand on one of our islands

    /** The rows of a table without the one of that key, and with a new one for it when there is one. */
    private static int @NonNull [] pairs(int @Nullable [] all, int key, int width, int @Nullable [] row) {
        IntStream.Builder table = IntStream.builder();
        for (int i = 0; all != null && i + width <= all.length; i += width)
            if (all[i] != key)
                for (int k = 0; k < width; k++)
                    table.add(all[i + k]);
        if (row != null) {
            table.add(key);
            for (int v : row)
                table.add(v);
        }
        return table.build().toArray();
    }

    private static int find(int @Nullable [] all, int key, int width) {
        for (int i = 0; all != null && i + width <= all.length; i += width) {
            if (all[i] == key) {
                return i;
            }
        }
        return -1;
    }

    public int home() {
        return saga_home;
    }

    public int[] getOrigin(int island) {
        int i = find(saga_origins, island, 3);
        return i < 0 ? null : new int[]{saga_origins[i + 1], saga_origins[i + 2]};
    }

    public void setOrigin(int island, int x, int y) {
        saga_origins = pairs(saga_origins, island, 3, new int[]{x, y});
    }

    public void clearOrigin(int island) {
        saga_origins = pairs(saga_origins, island, 3, null);
    }

    public int[] allyIsles() {
        return saga_ally_isles == null ? new int[0] : saga_ally_isles.clone();
    }

    /** How good friends we are with the tribe of that island. */
    public int getFriendship(int ally) {
        int i = find(saga_friends, ally, 2);
        if (i >= 0) {
            return saga_friends[i + 1];
        }
        // (a campaign from before: the friendship all allies had in common, shared out)
        return isAllyIsle(ally) && saga_friends == null ? saga_friendship / Math.max(1, getAllyIsleCount()) : 0;
    }

    public void addFriendship(int ally, int n) {
        if (saga_friends == null) {
            int[] now = allyIsles();
            int[] f = new int[now.length];
            for (int i = 0; i < now.length; i++) {
                f[i] = getFriendship(now[i]);
            }
            saga_friends = new int[0];
            for (int i = 0; i < now.length; i++) {
                saga_friends = pairs(saga_friends, now[i], 2, new int[]{f[i]});
            }
        }
        saga_friends = pairs(saga_friends, ally, 2, new int[]{Math.clamp(getFriendship(ally) + n, 0, 99)});
    }

    public void forgetFriend(int ally) {
        saga_friends = pairs(saga_friends, ally, 2, null);
    }

    public int[] getHiredBy() {
        return saga_hired_by == null ? new int[0] : saga_hired_by;
    }

    public void setHiredBy(int[] allies) {
        saga_hired_by = allies;
    }

    public int getIsleFriend(int island) {
        int i = find(saga_isle_friend, island, 2);
        return i < 0 ? (-2) : saga_isle_friend[i + 1];
    }

    public void setIsleFriend(int island, int friend) {
        saga_isle_friend = pairs(saga_isle_friend, island, 2, new int[]{friend});
    }

    /**
     * The tribe makes another of its islands its home: the stores and most of the people go there, some stay behind.
     */
    public void moveHome(int to, int stay_cap) {
        int from = saga_home;
        if (to == from) {
            return;
        }
        int[] units_from = getIsleUnits(from).clone();
        int[] units_to = getIsleUnits(to).clone();
        int[] stock_from = getIsleStock(from).clone();
        int[] stock_to = getIsleStock(to).clone();
        int[] buildings_from = getIsleBuildings(from);
        int[] buildings_to = getIsleBuildings(to);
        int[] staying = SagaIsland.capped(units_from, Math.min(stay_cap, SagaIsland.sum(units_from) / 4));
        for (int u = 0; u < units_to.length; u++) {
            units_to[u] += units_from[u] - staying[u];
        }
        for (int i = 0; i < stock_to.length; i++) {
            int left = stock_from[i] / 10;
            stock_to[i] += stock_from[i] - left;
            stock_from[i] = left;
        }
        setIsleBuildings(to, new int[0]);
        saga_home = to;
        setIsleBuildings(from, buildings_from);
        setSagaBuildings(buildings_to);
        setIsleUnits(from, staying);
        setIsleUnits(to, units_to);
        setIsleStock(from, stock_from);
        setIsleStock(to, stock_to);
        saga_expedition = null;
    }

    public CampaignState(int @NonNull [] initial_states) {
        island_states = new int[initial_states.length];
        System.arraycopy(initial_states, 0, island_states, 0, island_states.length);
        name = "";
    }

    public void setIslandState(int index, int state) {
        if (island_states[index] == ISLAND_SEMI_AVAILABLE && state == ISLAND_SEMI_AVAILABLE)
            island_states[index] = ISLAND_AVAILABLE;
        else if (island_states[index] != ISLAND_COMPLETED)
            island_states[index] = state;
    }

    public int getIslandState(int index) {
        /*        for (int i = 0; i < island_states.length; i++)
                    island_states[i] = ISLAND_AVAILABLE;
                island_states[0] = ISLAND_COMPLETED;*/
        return island_states[index];
    }

    public void setCurrentIsland(int current_island) {
        setPrevIsland(this.current_island);
        this.current_island = current_island;
    }

    public int getCurrentIsland() {
        return current_island;
    }

    public void setPrevIsland(int prev_island) {
        this.prev_island = prev_island;
    }

    public int getPrevIsland() {
        return prev_island;
    }

    public void setNumPeons(int num_peons) {
        this.num_peons = num_peons;
    }

    public int getNumPeons() {
        return num_peons;
    }

    public void setNumRockWarriors(int num_rock_warriors) {
        this.num_rock_warriors = num_rock_warriors;
    }

    public int getNumRockWarriors() {
        return num_rock_warriors;
    }

    public void setNumIronWarriors(int num_iron_warriors) {
        this.num_iron_warriors = num_iron_warriors;
    }

    public int getNumIronWarriors() {
        return num_iron_warriors;
    }

    public void setNumRubberWarriors(int num_rubber_warriors) {
        this.num_rubber_warriors = num_rubber_warriors;
    }

    public int getNumRubberWarriors() {
        return num_rubber_warriors;
    }

    public void setHasRubberWeapons(boolean has_rubber_weapons) {
        this.has_rubber_weapons = has_rubber_weapons;
    }

    public boolean hasRubberWeapons() {
        return has_rubber_weapons;
    }

    public void setHasMagic0(boolean has_magic0) {
        this.has_magic0 = has_magic0;
    }

    public boolean hasMagic0() {
        return has_magic0;
    }

    public void setHasMagic1(boolean has_magic1) {
        this.has_magic1 = has_magic1;
    }

    public boolean hasMagic1() {
        return has_magic1;
    }

    public @NonNull String getName() {
        return name;
    }

    public void setName(@NonNull String name) {
        this.name = name;
    }

    public long getDate() {
        return date;
    }

    public void setDate(long date) {
        this.date = date;
    }

    public void setRace(int race) {
        this.race = race;
    }

    public int getRace() {
        return race;
    }

    public void setDifficulty(int difficulty) {
        this.difficulty = difficulty;
    }

    public int getDifficulty() {
        return difficulty;
    }

    public int getEnemyAI() {
        return enemy_ai;
    }

    public void setEnemyAI(int enemy_ai) {
        this.enemy_ai = enemy_ai;
    }

    public boolean isSaga() {
        return saga;
    }

    public void setSaga(boolean saga) {
        this.saga = saga;
    }

    // ---- the New Tides campaign (see SagaCampaign)
    /** The number of islands this state was made for. */
    public int getNumIslands() {
        return island_states.length;
    }

    /** Adds the islands a newer layout has after the old ones (their initial states), keeping the progress. */
    public void growIslands(int @NonNull [] initial_states) {
        if (initial_states.length <= island_states.length)
            return;
        int[] a = initial_states.clone();
        System.arraycopy(island_states, 0, a, 0, island_states.length);
        island_states = a;
    }

    /** Sets an island's state outright (a claimed island lost to raiders is open to win back). */
    public void forceIslandState(int index, int state) {
        island_states[index] = state;
    }

    /** Starts the islands over (a save from an older layout of the New Tides campaign). */
    public void restartIslands(int @NonNull [] initial_states) {
        island_states = initial_states.clone();
        setCurrentIsland(-1);
    }

    public static final int SAGA_STOCKS = 9;
    public static final int SAGA_UNITS = 24; // Race.NUM_UNITS

    private static int @NonNull [] sized(int[] a, int n) {
        if (a != null && a.length == n)
            return a;
        int[] b = new int[n];
        if (a != null)
            System.arraycopy(a, 0, b, 0, Math.min(n, a.length));
        return b;
    }

    public int @NonNull [] getSagaUnlocked() {
        return saga_unlocked == null ? new int[0] : saga_unlocked;
    }

    public boolean isSagaUnlocked(int key) {
        for (int k : getSagaUnlocked())
            if (k == key)
                return true;
        return false;
    }

    public void sagaUnlock(int key) {
        if (isSagaUnlocked(key))
            return;
        int[] a = getSagaUnlocked();
        int[] b = java.util.Arrays.copyOf(a, a.length + 1);
        b[a.length] = key;
        saga_unlocked = b;
    }

    /** Null when the save predates it (everything learned then counts as put to use). */
    public int @org.jspecify.annotations.Nullable [] getSagaEstablished() {
        return saga_established;
    }

    public void setSagaEstablished(int @NonNull [] keys) {
        saga_established = keys;
    }

    public boolean isSagaEstablished(int key) {
        if (saga_established == null)
            return true;
        for (int k : saga_established)
            if (k == key)
                return true;
        return false;
    }

    public void sagaEstablish(int key) {
        if (isSagaEstablished(key))
            return;
        int[] b = java.util.Arrays.copyOf(saga_established, saga_established.length + 1);
        b[saga_established.length] = key;
        saga_established = b;
    }

    /** The weapons kept in an island's armories. */
    public int @NonNull [] getIsleWeapons(int island) {
        saga_isle_weapons = sized(saga_isle_weapons, n() * SAGA_WEAPONS);
        return java.util.Arrays.copyOfRange(saga_isle_weapons, island * SAGA_WEAPONS, (island + 1) * SAGA_WEAPONS);
    }

    public void setIsleWeapons(int island, int @NonNull [] weapons) {
        saga_isle_weapons = sized(saga_isle_weapons, n() * SAGA_WEAPONS);
        for (int i = 0; i < SAGA_WEAPONS && i < weapons.length; i++)
            saga_isle_weapons[island * SAGA_WEAPONS + i] = weapons[i];
    }

    /** An island's people as (unit, x, y, where) quadruples (empty when not recorded). */
    public int @NonNull [] getIslePeople(int island) {
        int[] all = saga_isle_people == null ? new int[0] : saga_isle_people;
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i + 5 <= all.length; i += 5)
            if (all[i] == island)
                for (int k = 1; k < 5; k++)
                    l.add(all[i + k]);
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        return a;
    }

    public void setIslePeople(int island, int @NonNull [] quads) {
        int[] all = saga_isle_people == null ? new int[0] : saga_isle_people;
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i + 5 <= all.length; i += 5)
            if (all[i] != island)
                for (int k = 0; k < 5; k++)
                    l.add(all[i + k]);
        for (int i = 0; i + 4 <= quads.length; i += 4) {
            l.add(island);
            for (int k = 0; k < 4; k++)
                l.add(quads[i + k]);
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        saga_isle_people = a;
    }

    public int @NonNull [] getSagaResearch() {
        return saga_research = sized(saga_research, 64);
    }

    public int @NonNull [] getSagaStock() {
        return saga_stock = sized(saga_stock, SAGA_STOCKS);
    }

    public int @NonNull [] getSagaUnits() {
        return saga_units = sized(saga_units, SAGA_UNITS);
    }

    public int @NonNull [] getSagaBuildings() {
        return saga_buildings == null ? new int[0] : saga_buildings;
    }

    public void setSagaBuildings(int @NonNull [] buildings) {
        saga_buildings = buildings;
    }

    /** The expedition about to sail: units by index, then the 8 resources (all zero when none). */
    public int @NonNull [] getSagaExpedition() {
        return saga_expedition = sized(saga_expedition, SAGA_UNITS + SAGA_STOCKS);
    }

    public void clearSagaExpedition() {
        saga_expedition = null;
    }

    private int n() {
        return island_states.length;
    }

    /** An island's people by unit index (the home's for island 0). */
    public int @NonNull [] getIsleUnits(int island) {
        if (island == saga_home)
            return getSagaUnits();
        saga_isle_units = sized(saga_isle_units, n() * SAGA_UNITS);
        int[] a = new int[SAGA_UNITS];
        System.arraycopy(saga_isle_units, island * SAGA_UNITS, a, 0, SAGA_UNITS);
        return a;
    }

    public void setIsleUnits(int island, int @NonNull [] units) {
        if (island == saga_home) {
            System.arraycopy(units, 0, getSagaUnits(), 0, SAGA_UNITS);
            return;
        }
        saga_isle_units = sized(saga_isle_units, n() * SAGA_UNITS);
        System.arraycopy(units, 0, saga_isle_units, island * SAGA_UNITS, SAGA_UNITS);
    }

    /** Saves from before the elites kept 20 kinds of unit an island; spread them out to SAGA_UNITS. */
    private void restrideUnits(int old) {
        if (old <= 0 || old == SAGA_UNITS)
            return;
        if (saga_isle_units != null && saga_isle_units.length % old == 0) {
            int k = saga_isle_units.length / old;
            int[] a = new int[k * SAGA_UNITS];
            for (int i = 0; i < k; i++)
                System.arraycopy(saga_isle_units, i * old, a, i * SAGA_UNITS, Math.min(old, SAGA_UNITS));
            saga_isle_units = a;
        }
        if (saga_expedition != null && saga_expedition.length >= old) {
            int[] a = new int[SAGA_UNITS + SAGA_STOCKS];
            System.arraycopy(saga_expedition, 0, a, 0, Math.min(old, SAGA_UNITS));
            System.arraycopy(saga_expedition, old, a, SAGA_UNITS, Math.min(SAGA_STOCKS, saga_expedition.length - old));
            saga_expedition = a;
        }
    }

    /** Older saves kept 8 resources an island; spread them out to SAGA_STOCKS (diamonds start at none). */
    private void restrideStock() {
        if (saga_isle_stock != null && saga_isle_stock.length == n() * 8 && SAGA_STOCKS != 8) {
            int[] a = new int[n() * SAGA_STOCKS];
            for (int i = 0; i < n(); i++)
                System.arraycopy(saga_isle_stock, i * 8, a, i * SAGA_STOCKS, 8);
            saga_isle_stock = a;
        }
    }

    public int @NonNull [] getIsleStock(int island) {
        if (island == saga_home)
            return getSagaStock();
        restrideStock();
        saga_isle_stock = sized(saga_isle_stock, n() * SAGA_STOCKS);
        int[] a = new int[SAGA_STOCKS];
        System.arraycopy(saga_isle_stock, island * SAGA_STOCKS, a, 0, SAGA_STOCKS);
        return a;
    }

    public void setIsleStock(int island, int @NonNull [] stock) {
        if (island == saga_home) {
            System.arraycopy(stock, 0, getSagaStock(), 0, SAGA_STOCKS);
            return;
        }
        restrideStock();
        saga_isle_stock = sized(saga_isle_stock, n() * SAGA_STOCKS);
        System.arraycopy(stock, 0, saga_isle_stock, island * SAGA_STOCKS, Math.min(stock.length, SAGA_STOCKS));
    }

    /** An island's buildings as (type, x, y) triples. */
    public int @NonNull [] getIsleBuildings(int island) {
        if (island == saga_home)
            return getSagaBuildings();
        int[] all = saga_isle_buildings == null ? new int[0] : saga_isle_buildings;
        int count = 0;
        for (int i = 0; i + 4 <= all.length; i += 4)
            if (all[i] == island)
                count++;
        int[] a = new int[count * 3];
        int k = 0;
        for (int i = 0; i + 4 <= all.length; i += 4)
            if (all[i] == island) {
                a[k++] = all[i + 1];
                a[k++] = all[i + 2];
                a[k++] = all[i + 3];
            }
        return a;
    }

    public void setIsleBuildings(int island, int @NonNull [] triples) {
        if (island == saga_home) {
            setSagaBuildings(triples);
            return;
        }
        int[] all = saga_isle_buildings == null ? new int[0] : saga_isle_buildings;
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i + 4 <= all.length; i += 4)
            if (all[i] != island)
                for (int j = 0; j < 4; j++)
                    l.add(all[i + j]);
        for (int i = 0; i + 3 <= triples.length; i += 3) {
            l.add(island);
            l.add(triples[i]);
            l.add(triples[i + 1]);
            l.add(triples[i + 2]);
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        saga_isle_buildings = a;
    }

    /** The population a claimed island adds (0 for one not claimed). */
    public int getIsleCap(int island) {
        saga_isle_cap = sized(saga_isle_cap, n());
        return saga_isle_cap[island];
    }

    public void setIsleCap(int island, int cap) {
        saga_isle_cap = sized(saga_isle_cap, n());
        saga_isle_cap[island] = cap;
    }

    /**
     * The real time an island's cut woods and quarries take to grow back in full: 5 hours on the home island, 3 on
     * the other claimed islands.
     */
    public static final int REGROW_HOME_MINUTES = 5 * 60, REGROW_ISLE_MINUTES = 3 * 60;

    private static int nowMinutes() {
        return (int) (System.currentTimeMillis() / 60000L);
    }

    /** How much of an island's wood and stone is used up, in per cent (none once it has grown back). */
    public int getIsleDepletion(int island) {
        saga_isle_depletion = sized(saga_isle_depletion, n());
        saga_isle_regrow = sized(saga_isle_regrow, n());
        if (saga_isle_depletion[island] > 0) {
            int now = nowMinutes(), since = saga_isle_regrow[island];
            int wait = (island == saga_home ? REGROW_HOME_MINUTES : REGROW_ISLE_MINUTES);
            if (since <= 0 || since > now) // cut before the clock was kept: it runs from now
                saga_isle_regrow[island] = now;
            else if (now - since >= wait) {
                saga_isle_depletion[island] = 0;
                saga_isle_regrow[island] = 0;
            }
        }
        return saga_isle_depletion[island];
    }

    public void setIsleDepletion(int island, int percent) {
        saga_isle_depletion = sized(saga_isle_depletion, n());
        saga_isle_regrow = sized(saga_isle_regrow, n());
        int p = Math.clamp(percent, 0, 90);
        if (p <= 0)
            saga_isle_regrow[island] = 0;
        else if (saga_isle_depletion[island] <= 0 || saga_isle_regrow[island] <= 0)
            saga_isle_regrow[island] = nowMinutes(); // the clock starts with the first cut
        saga_isle_depletion[island] = p;
    }

    /** Forgets everything on an island (lost to raiders). */
    public void clearIsle(int island) {
        setIsleUnits(island, new int[SAGA_UNITS]);
        setIsleStock(island, new int[SAGA_STOCKS]);
        setIsleBuildings(island, new int[0]);
        setIsleCap(island, 0);
        setIslePeople(island, new int[0]);
        setIsleWeapons(island, new int[SAGA_WEAPONS]);
        clearOrigin(island);
    }

    public int getSagaAllies() {
        return saga_allies;
    }

    public void addSagaAlly() {
        saga_allies++;
    }

    public void loseSagaAlly() {
        saga_allies = Math.max(0, saga_allies - 1);
    }

    /** How many islands the allied tribes hold. */
    public int getAllyIsleCount() {
        return saga_ally_isles == null ? 0 : saga_ally_isles.length;
    }

    public boolean isAllyIsle(int island) {
        if (saga_ally_isles != null)
            for (int i : saga_ally_isles)
                if (i == island)
                    return true;
        return false;
    }

    public void setAllyIsle(int island, boolean ally) {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        if (saga_ally_isles != null)
            for (int i : saga_ally_isles)
                if (i != island)
                    l.add(i);
        if (ally)
            l.add(island);
        saga_ally_isles = l.stream().mapToInt(Integer::intValue).toArray();
    }

    public int getSagaFriendship() {
        return saga_friendship;
    }

    public void addSagaFriendship(int n) {
        saga_friendship = Math.max(0, saga_friendship + n);
    }

    public boolean isSagaHired() {
        return saga_hired != 0;
    }

    public void setSagaHired(boolean hired) {
        saga_hired = hired ? 1 : 0;
    }

    public int getSagaVoyages() {
        return saga_voyages;
    }

    public void addSagaVoyage() {
        saga_voyages++;
    }

    /** The raid under way, {island, strength}, or null. */
    public int @org.jspecify.annotations.Nullable [] getSagaRaid() {
        return saga_raid;
    }

    public void setSagaRaid(int @org.jspecify.annotations.Nullable [] raid) {
        saga_raid = raid;
    }

    public int getSagaHomePopulation() {
        int n = 0;
        for (int c : getSagaUnits())
            n += c;
        return n;
    }

    // ---- a plain-text form of the saved campaigns (the Unity client has no Java serialization; the keys of the first
    //      ones match the campaigns.txt an earlier Unity version wrote, which is read if there is nothing newer)

    private static @NonNull String ints(int @org.jspecify.annotations.Nullable [] a) {
        if (a == null)
            return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++)
            sb.append(i == 0 ? "" : ",").append(a[i]);
        return sb.toString();
    }

    private static int @org.jspecify.annotations.Nullable [] ints(@org.jspecify.annotations.Nullable String s) {
        if (s == null || s.isBlank())
            return null;
        String[] p = s.trim().split(",");
        int[] a = new int[p.length];
        for (int i = 0; i < p.length; i++)
            a[i] = Integer.parseInt(p[i].trim());
        return a;
    }

    private void write(@NonNull StringBuilder sb) {
        sb.append("name=").append(name.replace('\n', ' ').replace('\r', ' ')).append('\n');
        sb.append("date=").append(date).append('\n');
        sb.append("race=").append(race).append('\n');
        sb.append("difficulty=").append(difficulty).append('\n');
        sb.append("enemy_ai=").append(enemy_ai).append('\n');
        sb.append("islands=").append(ints(island_states)).append('\n');
        sb.append("current=").append(current_island).append('\n');
        sb.append("prev=").append(prev_island).append('\n');
        sb.append("peons=").append(num_peons).append('\n');
        sb.append("rock=").append(num_rock_warriors).append('\n');
        sb.append("iron=").append(num_iron_warriors).append('\n');
        sb.append("rubber=").append(num_rubber_warriors).append('\n');
        sb.append("rubber_weapons=").append(has_rubber_weapons ? 1 : 0).append('\n');
        sb.append("magic0=").append(has_magic0 ? 1 : 0).append('\n');
        sb.append("magic1=").append(has_magic1 ? 1 : 0).append('\n');
        sb.append("saga=").append(saga ? 1 : 0).append('\n');
        sb.append("saga_unlocked=").append(ints(saga_unlocked)).append('\n');
        sb.append("saga_research=").append(ints(saga_research)).append('\n');
        sb.append("saga_stock=").append(ints(saga_stock)).append('\n');
        sb.append("saga_units=").append(ints(saga_units)).append('\n');
        sb.append("saga_buildings=").append(ints(saga_buildings)).append('\n');
        sb.append("saga_expedition=").append(ints(saga_expedition)).append('\n');
        sb.append("saga_isle_units=").append(ints(saga_isle_units)).append('\n');
        sb.append("saga_unit_stride=").append(SAGA_UNITS).append('\n');
        sb.append("saga_isle_stock=").append(ints(saga_isle_stock)).append('\n');
        sb.append("saga_isle_buildings=").append(ints(saga_isle_buildings)).append('\n');
        sb.append("saga_isle_cap=").append(ints(saga_isle_cap)).append('\n');
        sb.append("saga_isle_depletion=").append(ints(saga_isle_depletion)).append('\n');
        sb.append("saga_isle_regrow=").append(ints(saga_isle_regrow)).append('\n');
        sb.append("saga_allies=").append(saga_allies).append('\n');
        sb.append("saga_voyages=").append(saga_voyages).append('\n');
        sb.append("saga_raid=").append(ints(saga_raid)).append('\n');
        sb.append("saga_established=").append(saga_established == null ? "-" : ints(saga_established)).append('\n');
        sb.append("saga_isle_people=").append(ints(saga_isle_people)).append('\n');
        sb.append("saga_isle_weapons=").append(ints(saga_isle_weapons)).append('\n');
        sb.append("saga_ally_isles=").append(ints(saga_ally_isles)).append('\n');
        sb.append("saga_friendship=").append(saga_friendship).append('\n');
        sb.append("saga_hired=").append(saga_hired).append('\n');
        sb.append("saga_home=").append(saga_home).append('\n');
        sb.append("saga_origins=").append(ints(saga_origins)).append('\n');
        sb.append("saga_friends=").append(saga_friends == null ? "-" : ints(saga_friends)).append('\n');
        sb.append("saga_hired_by=").append(ints(saga_hired_by)).append('\n');
        sb.append("saga_isle_friend=").append(ints(saga_isle_friend)).append('\n');
    }

    private static @NonNull CampaignState read(java.util.@NonNull Map<String, String> m) {
        int[] islands = ints(m.get("islands"));
        CampaignState c = new CampaignState(islands != null ? islands : new int[0]);
        c.name = m.getOrDefault("name", "");
        c.date = Long.parseLong(m.getOrDefault("date", "0").trim());
        c.race = Integer.parseInt(m.getOrDefault("race", "0").trim());
        c.difficulty = Integer.parseInt(m.getOrDefault("difficulty", "0").trim());
        c.enemy_ai = Integer.parseInt(m.getOrDefault("enemy_ai", "0").trim());
        c.current_island = Integer.parseInt(m.getOrDefault("current", "-1").trim());
        c.prev_island = Integer.parseInt(m.getOrDefault("prev", "-1").trim());
        c.num_peons = Integer.parseInt(m.getOrDefault("peons", "10").trim());
        c.num_rock_warriors = Integer.parseInt(m.getOrDefault("rock", "0").trim());
        c.num_iron_warriors = Integer.parseInt(m.getOrDefault("iron", "0").trim());
        c.num_rubber_warriors = Integer.parseInt(m.getOrDefault("rubber", "0").trim());
        c.has_rubber_weapons = "1".equals(m.getOrDefault("rubber_weapons", "0").trim());
        c.has_magic0 = "1".equals(m.getOrDefault("magic0", "0").trim());
        c.has_magic1 = "1".equals(m.getOrDefault("magic1", "0").trim());
        c.saga = "1".equals(m.getOrDefault("saga", "0").trim());
        c.saga_unlocked = ints(m.get("saga_unlocked"));
        c.saga_research = ints(m.get("saga_research"));
        c.saga_stock = ints(m.get("saga_stock"));
        c.saga_units = ints(m.get("saga_units"));
        c.saga_buildings = ints(m.get("saga_buildings"));
        c.saga_expedition = ints(m.get("saga_expedition"));
        c.saga_isle_units = ints(m.get("saga_isle_units"));
        c.saga_isle_stock = ints(m.get("saga_isle_stock"));
        c.saga_isle_buildings = ints(m.get("saga_isle_buildings"));
        c.saga_isle_cap = ints(m.get("saga_isle_cap"));
        c.saga_isle_depletion = ints(m.get("saga_isle_depletion"));
        c.saga_isle_regrow = ints(m.get("saga_isle_regrow"));
        c.saga_allies = Integer.parseInt(m.getOrDefault("saga_allies", "0").trim());
        c.saga_voyages = Integer.parseInt(m.getOrDefault("saga_voyages", "0").trim());
        c.saga_raid = ints(m.get("saga_raid"));
        String est = m.get("saga_established");
        c.saga_established = est == null || est.trim().equals("-") ? null : ints(est);
        if (c.saga_established == null && est != null && !est.trim().equals("-"))
            c.saga_established = new int[0];
        c.saga_isle_people = ints(m.get("saga_isle_people"));
        c.saga_isle_weapons = ints(m.get("saga_isle_weapons"));
        c.saga_ally_isles = ints(m.get("saga_ally_isles"));
        c.saga_friendship = Integer.parseInt(m.getOrDefault("saga_friendship", "0").trim());
        c.saga_hired = Integer.parseInt(m.getOrDefault("saga_hired", "0").trim());
        c.saga_home = Integer.parseInt(m.getOrDefault("saga_home", "0").trim());
        c.saga_origins = ints(m.get("saga_origins"));
        String friends = m.get("saga_friends");
        c.saga_friends = friends == null || friends.trim().equals("-") ? null : Objects.requireNonNullElse(ints(
                friends), new int[0]);
        c.saga_hired_by = ints(m.get("saga_hired_by"));
        c.saga_isle_friend = ints(m.get("saga_isle_friend"));
        c.restrideUnits(Integer.parseInt(m.getOrDefault("saga_unit_stride", "20").trim()));
        return c;
    }

    /** All the campaigns as text: a block of key=value lines each, separated by blank lines. */
    public static @NonNull String encodeAll(@NonNull CampaignState @NonNull [] states) {
        StringBuilder sb = new StringBuilder("# Tribal Trouble campaigns\n");
        for (CampaignState c : states) {
            sb.append('\n');
            c.write(sb);
        }
        return sb.toString();
    }

    public static @NonNull CampaignState @NonNull [] decodeAll(@NonNull String text) {
        java.util.List<CampaignState> list = new java.util.ArrayList<>();
        java.util.Map<String, String> m = new java.util.HashMap<>();
        for (String raw : (text + "\n\n").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                if (m.containsKey("islands"))
                    list.add(read(m));
                m = new java.util.HashMap<>();
                continue;
            }
            if (line.startsWith("#"))
                continue;
            int eq = line.indexOf('=');
            if (eq > 0)
                m.put(line.substring(0, eq).trim(), line.substring(eq + 1));
        }
        if (m.containsKey("islands")) // (split drops the trailing empty lines)
            list.add(read(m));
        return list.toArray(new CampaignState[0]);
    }
}
