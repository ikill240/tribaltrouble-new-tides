package com.oddlabs.tt.player.campaign;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.form.CampaignDialogForm;
import com.oddlabs.tt.gui.CampaignIcons;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.SagaCampaignIcons;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.steam.SteamManager;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * "The Rising Tide" - the Tribal Trouble 2: New Tides campaign. The home island and twenty more on the campaign's own
 * sea chart, plus six hidden islands found from the ones next to them, played by either tribe. The tribe starts with
 * what the original story ends with and learns everything New Tides adds island by island.
 * <p>
 * Every island won is claimed: its buildings, part of its people and of its stock stay there. The tribe's population
 * ({@link #tribeMax}: 500, raised by Great Tribe to 1000 on the far sea and 2000 in the Rift) is shared out: the home
 * holds 40 %, the other claimed islands the rest by their size. The first island won is the home,
 * where the tribe gathers, builds and learns between voyages; any claimed island can be visited the same way. Their
 * wood and stone come back only very slowly. Once {@link #RAIDS_AFTER} islands besides home are held, raiders come: at
 * an island while the tribe is there, and on the sea chart, where the tribe can sail to defend, send its allies (and
 * watch) or leave it to the garrison. An island lost to raiders must be won back. Losing an island's battle loses the
 * people and supplies that sailed there. The islands are described in {@link SagaMissions} and played by
 * {@link SagaIsland}.
 */
public final class SagaCampaign extends Campaign {
    public static final int MAX_UNITS = 60;
    /** The faces (see {@link SagaCampaignIcons}). */
    static final int FACE_CHIEF = 0, FACE_ADVISOR = 1, FACE_WARRIOR = 2, FACE_KIN = 3, FACE_RIVAL = 4, FACE_ORACLE = 5;
    /** The last island of the story (the hidden ones come after it in the list). */
    public static final int FINAL_ISLAND = 20;
    /** The first island, which becomes the tribe's home once won. */
    public static final int HOME = SagaMissions.HOME;
    /** The tribe's population by Great Tribe level (two levels open on the far sea, four in the Rift). */
    static final int @NonNull [] TRIBE_POPULATION = {500, 750, 1000, 1500, 2000};
    static final int HOME_SHARE_PERCENT = 40;
    /** Islands held besides home before raiders come. */
    static final int RAIDS_AFTER = 3;
    /**
     * How the next game on a raided island is fought: by the player; with the allies, the island's own chief commanding
     * the tribe's warriors (to watch); or by the island's chief alone (to watch).
     */
    static final int DEFEND_NONE = 0, DEFEND_SELF = 1, DEFEND_ALLY = 2, DEFEND_AUTO = 3;
    /** Sailing to help an allied tribe defend its own island. */
    static final int DEFEND_HELP = 4;
    /** The chart pages (the chapters). */
    public static final int NUM_PAGES = 3;

    private static final int[] INITIAL_STATES = initialStates();

    private final @NonNull SagaIsland @NonNull [] islands;
    private int defense = DEFEND_NONE;

    private static int @NonNull [] initialStates() {
        int[] s = new int[SagaMissions.COUNT];
        java.util.Arrays.fill(s, CampaignState.ISLAND_UNAVAILABLE);
        for (int i : SagaMissions.HIDDEN)
            s[i] = CampaignState.ISLAND_HIDDEN;
        s[HOME] = CampaignState.ISLAND_AVAILABLE;
        return s;
    }

    private final int @NonNull [] chapter_of = new int[SagaMissions.COUNT];
    private int page = -1;

    public SagaCampaign(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, int race) {
        this(network, gui_root, newState(race));
    }

    private static @NonNull CampaignState newState(int race) {
        CampaignState state = new CampaignState(INITIAL_STATES);
        state.setRace(race);
        state.setSaga(true);
        state.setHasRubberWeapons(true);
        state.setHasMagic0(true);
        state.setHasMagic1(true);
        return state;
    }

    public SagaCampaign(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, CampaignState campaign_state) {
        super(campaign_state);
        // the chieftains know their two first spells and the tribe its chicken weapons from the start of the saga (a
        // save from before these were set, or written by the classic campaign's rules, had them off)
        campaign_state.setHasRubberWeapons(true);
        campaign_state.setHasMagic0(true);
        campaign_state.setHasMagic1(true);
        if (campaign_state.getNumIslands() >= 21 && campaign_state.getNumIslands() < SagaMissions.COUNT)
            campaign_state.growIslands(INITIAL_STATES); // (an older layout: the islands added since are appended)
        else if (campaign_state.getNumIslands() != SagaMissions.COUNT) // (a save from the first, 15-island version)
            campaign_state.restartIslands(INITIAL_STATES);
        SagaMission[] missions = SagaMissions.all();
        islands = new SagaIsland[missions.length];
        for (int i = 0; i < missions.length; i++) {
            islands[i] = new SagaIsland(this, missions[i]);
            chapter_of[i] = missions[i].chapter;
        }
        // what the islands already won teach, learned again: unlocks added to a mission after it was won (the rune stone's
        // upgrades, the chicken whirlers) reach older saves too
        for (int i = 0; i < missions.length && i < campaign_state.getNumIslands(); i++)
            if (campaign_state.getIslandState(i) == CampaignState.ISLAND_COMPLETED)
                for (int k : missions[i].unlocks)
                    campaign_state.sagaUnlock(k);
        if (campaign_state.getSagaEstablished() == null) // (an older save: what it learned so far counts as put to use)
            campaign_state.setSagaEstablished(campaign_state.getSagaUnlocked().clone());
        openChapters();
        repairRoutes();
        if (getState().getCurrentIsland() == -1) {
            startIsland(network, gui_root, 0);
        }
    }

    /** The chapter (chart page) an island belongs to. */
    public int chapterOf(int island) {
        return island >= 0 && island < chapter_of.length ? chapter_of[island] : 0;
    }

    /** Whether a chapter is finished (its last island won). */
    public boolean chapterDone(int chapter) {
        return isClaimed(SagaMissions.CHAPTER_END[chapter]);
    }

    /** Whether a chart page can be looked at (one of its islands is known). */
    public boolean pageOpen(int p) {
        for (int i = 0; i < chapter_of.length; i++)
            if (chapter_of[i] == p) {
                int st = getState().getIslandState(i);
                if (st != CampaignState.ISLAND_UNAVAILABLE && st != CampaignState.ISLAND_HIDDEN)
                    return true;
            }
        return false;
    }

    /** The chart page shown (that of the island the tribe is at, until another is picked). */
    public int getPage() {
        if (page < 0 || !pageOpen(page)) {
            int cur = getState().getCurrentIsland();
            page = cur >= 0 ? chapterOf(cur) : 0;
            if (!pageOpen(page))
                page = 0;
        }
        return page;
    }

    public void setPage(int p) {
        page = p;
    }

    /** A chart page's name: the seas follow the tribe (the Vikings sail south first, the Natives north). */
    public @NonNull String pageName(int p) {
        if (p >= 2)
            return SagaIsland.i18n("page_rift");
        boolean tropical = (p == 0) != isNativeTribe();
        return SagaIsland.i18n(tropical ? "page_tropical" : "page_northern");
    }

    /** The chart's style for a page: 0 tropical, 1 northern, 2 the Rift. */
    public int pageStyle(int p) {
        if (p >= 2)
            return 2;
        return (p == 0) != isNativeTribe() ? 0 : 1;
    }

    /**
     * Opens the next chapter once the one before is finished: the second after the first, the third (the Elemental
     * Rift, where the Vikings and the Natives fight side by side) once the Natives' campaign has finished its first two
     * chapters - in this campaign or another one (a lasting setting). Returns whether a chapter opened just now.
     */
    boolean openChapters() {
        CampaignState state = getState();
        boolean opened = false;
        if (chapterDone(0) && state.getIslandState(SagaMissions.CHAPTER_START[1]) == CampaignState.ISLAND_UNAVAILABLE) {
            state.setIslandState(SagaMissions.CHAPTER_START[1], CampaignState.ISLAND_AVAILABLE);
            opened = true;
        }
        if (chapterDone(0) && chapterDone(1) && isNativeTribe()
                && !com.oddlabs.tt.global.Settings.getSettings().saga_rift_open) {
            com.oddlabs.tt.global.Settings.getSettings().saga_rift_open = true;
            com.oddlabs.tt.global.Settings.getSettings().save();
        }
        if (chapterDone(1) && com.oddlabs.tt.global.Settings.getSettings().saga_rift_open
                && state.getIslandState(SagaMissions.CHAPTER_START[2]) == CampaignState.ISLAND_UNAVAILABLE) {
            state.setIslandState(SagaMissions.CHAPTER_START[2], CampaignState.ISLAND_AVAILABLE);
            opened = true;
        }
        return opened;
    }

    /**
     * Opens every island the islands already won lead to (a save made before the chart's routes changed could leave
     * the next island shut although the ones before it were won): an island one won island opens is open; one that two
     * won islands half-open is open, one won island half-opens it; hidden islands a won island reveals are found.
     */
    void repairRoutes() {
        CampaignState state = getState();
        int[] halves = new int[islands.length];
        for (int i = 0; i < islands.length; i++) {
            if (state.getIslandState(i) != CampaignState.ISLAND_COMPLETED)
                continue;
            SagaMission m = islands[i].mission();
            for (int k : m.opens)
                if (k < islands.length && state.getIslandState(k) == CampaignState.ISLAND_UNAVAILABLE
                        || k < islands.length && state.getIslandState(k) == CampaignState.ISLAND_SEMI_AVAILABLE)
                    state.forceIslandState(k, CampaignState.ISLAND_AVAILABLE);
            for (int k : m.half_opens)
                if (k < islands.length)
                    halves[k]++;
            for (int k : m.reveals)
                if (k < islands.length && state.getIslandState(k) == CampaignState.ISLAND_HIDDEN)
                    state.forceIslandState(k, CampaignState.ISLAND_AVAILABLE);
        }
        for (int k = 0; k < islands.length; k++) {
            int st = state.getIslandState(k);
            if (halves[k] >= 2 && (st == CampaignState.ISLAND_UNAVAILABLE || st == CampaignState.ISLAND_SEMI_AVAILABLE))
                state.forceIslandState(k, CampaignState.ISLAND_AVAILABLE);
            else if (halves[k] == 1 && st == CampaignState.ISLAND_UNAVAILABLE)
                state.forceIslandState(k, CampaignState.ISLAND_SEMI_AVAILABLE);
        }
        // the home is always there to go back to (or to win first)
        if (state.getIslandState(HOME) == CampaignState.ISLAND_UNAVAILABLE || state.getIslandState(
                HOME) == CampaignState.ISLAND_HIDDEN)
            state.forceIslandState(HOME, CampaignState.ISLAND_AVAILABLE);
    }

    boolean isNativeTribe() {
        return getState().getRace() == CampaignState.RACE_NATIVES;
    }

    @Override
    public @NonNull CampaignIcons getIcons() {
        return SagaCampaignIcons.get(isNativeTribe(), getPage(), pageStyle(getPage()));
    }

    /** The island the tribe calls home. */
    public int home() {
        return getState().home();
    }

    /** The first island has been won: it is the tribe's home. */
    public boolean hasHome() {
        return isClaimed(home());
    }

    public boolean isClaimed(int island) {
        return getState().getIslandState(island) == CampaignState.ISLAND_COMPLETED && !getState().isAllyIsle(island);
    }

    /** An island won together with an allied tribe: it is theirs (the tribe can help defend it). */
    public boolean isAllyIsle(int island) {
        if (island >= SagaIsland.JOINED) {
            return getState().isAllyIsle(island);   // (a chief who joined us: no island to lose)
        }
        return getState().getIslandState(island) == CampaignState.ISLAND_COMPLETED && getState().isAllyIsle(island);
    }

    /** Gold to hire that allied tribe for a battle: less the better friends we are. */
    public int hireFee(int ally) {
        return Math.max(15, 100 - 10 * getState().getFriendship(ally));
    }

    /** Chiefs who would have joined us on islands won before they did (a campaign from before). */
    void grantJoined() {
        for (int i = 0; i < SagaMissions.COUNT && i < islands.length; i++) {
            int a = SagaIsland.JOINED + i;
            if (islands[i].mission().joins && getState().getIslandState(i) == CampaignState.ISLAND_COMPLETED
                    && !getState().isAllyIsle(a)) {
                getState().setAllyIsle(a, true);
                getState().addFriendship(a, 1);
                getState().addSagaAlly();
            }
        }
    }

    /** The allies that can be asked for help on an island (not the one that lives there). */
    public int[] allies(int except) {
        grantJoined();
        return IntStream.of(getState().allyIsles()).filter(a -> a != except && isAllyIsle(a)).toArray();
    }

    private int @NonNull [] defenders = new int[0];

    /** The allies chosen to help defend (DEFEND_ALLY). */
    int @NonNull [] getDefenders() {
        return defenders;
    }

    void setDefenders(int @NonNull [] who) {
        defenders = who;
    }

    public Form hireForm(int island, Runnable next) {
        return new ChooseAlliesForm(this, SagaIsland.i18n("hire_header"), SagaIsland.i18n("hire_text",
                getState().getSagaStock()[ExtendedResources.GOLD]), allies(island), true, SagaIsland.i18n("hire_yes"),
                SagaIsland.i18n("hire_no"), who -> {
                    getState().setHiredBy(who);
                    for (int a : who) {
                        getState().addFriendship(a, 1);
                    }
                    next.run();
                }, next);
    }

    public boolean canBeHome(int island) {
        return island != home() && isClaimed(island);
    }

    public void makeHome(GUIRoot gui_root, int island) {
        int old = home();
        getState().moveHome(island, minimumCap(old));
        save(gui_root);
        gui_root.addModalForm(new CampaignDialogForm(SagaIsland.i18n("home_moved_header"), SagaIsland.i18n("home_moved",
                islands[island].missionHeader(), islands[old].missionHeader()), getIcons().getFaces()[FACE_ADVISOR],
                Origin.AT_START, () -> {
                }, false));
    }

    /**
     * How many people an island can always keep, by its size: the tribe's number shared out over a dozen islands left
     * some thirty a piece, and the quarters stood still.
     */
    public int minimumCap(int island) {
        int size = islands[island].mission().size;
        return (size >= 2048 ? 300 : (size >= 1024 ? 220 : (size >= 512 ? 160 : 110)));
    }

    /** Whether the allies can be hired for an island: they are there to ask, and it has more than one enemy tribe. */
    boolean canHire(int island) {
        if (allies(island).length == 0 || island < 0 || island >= islands.length || isClaimed(island)
                || getState().isAllyIsle(island))
            return false;
        int enemies = 0;
        for (SagaMission.Rival r : islands[island].mission().rivals)
            if (r.team() != 0)
                enemies++;
        return enemies >= 2;
    }

    /** Islands held besides home. */
    int claims() {
        int n = 0;
        for (int i = 0; i < islands.length; i++)
            if (i != home() && isClaimed(i))
                n++;
        return n;
    }

    /** How far Great Tribe can go now: two levels once the far sea is open, all four once the Rift is. */
    public int greatTribeLimit() {
        return pageOpen(2) ? 4 : pageOpen(1) ? 2 : 0;
    }

    /** The whole tribe's population, over all its islands. */
    public int tribeMax() {
        int l = Math.min(getState().getSagaResearch()[ResearchContainer.GREAT_TRIBE], greatTribeLimit());
        return TRIBE_POPULATION[Math.clamp(l, 0, TRIBE_POPULATION.length - 1)];
    }

    /** The home's population: 40 % of the tribe's. */
    public int homeCap() {
        return Math.max(minimumCap(home()), tribeMax() * HOME_SHARE_PERCENT / 100);
    }

    /** An island's size, for its share of the population: 1 for 256 up to 8 for 2048. */
    int weight(int island) {
        return Math.max(1, islands[island].mission().size / 256);
    }

    /**
     * The people a claimed island (besides the home) holds: the other 60 % of the tribe's population, shared by size
     * among the claimed islands - and for an island about to be claimed, its share once it is.
     */
    public int isleCap(int island) {
        if (island == home())
            return homeCap();
        int total = weight(island);
        for (int i = 0; i < islands.length; i++)
            if (i != island && i != home() && isClaimed(i))
                total += weight(i);
        return Math.max(minimumCap(island), tribeMax() * (100 - HOME_SHARE_PERCENT) / 100 * weight(island) / total);
    }

    private int visiting = -1; // the allied island the tribe is sailing to, to build beside them

    /** Whether the next game on this island is a stay on an allied island (once). */
    boolean takeVisit(int island) {
        boolean v = visiting == island;
        visiting = -1;
        return v;
    }

    /** The defence chosen for the next game on the raided island (once). */
    int takeDefense(int island) {
        int[] raid = getState().getSagaRaid();
        int d = raid != null && raid[0] == island ? defense : DEFEND_NONE;
        defense = DEFEND_NONE;
        return d;
    }

    /** Whether the island now being played is one the tribe holds (Set sail in the game menu). */
    public boolean canSetSail() {
        int current = getState().getCurrentIsland();
        return current >= 0 && current < islands.length && islands[current].isHolding();
    }

    @Override
    public void islandChosen(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, int number) {
        if (getState().isAllyIsle(number)) { // an ally's island: theirs (raids on it come to the chart)
            // OK sails there to build beside them (an outpost the island keeps), Cancel stays
            Runnable sail = () -> {
                visiting = number;
                startIsland(network, gui_root, number);
            };
            boolean with_expedition = hasHome() && (getState().getSagaHomePopulation() > 0 || hasStock());
            Runnable go = with_expedition ? () -> gui_root.addModalForm(new ExpeditionForm(gui_root, getState(),
                    chapterOf(number), sail)) : sail;
            gui_root.addModalForm(new AllyIsleForm(this, gui_root, number, go));
            return;
        }
        boolean claimed = isClaimed(number);
        getState().setHiredBy(new int[0]);
        defenders = new int[0];
        Runnable go = () -> startIsland(network, gui_root, number);
        boolean ask = number != home() && hasHome() && (getState().getSagaHomePopulation() > 0 || hasStock());
        Runnable expedition = ask ? () -> gui_root.addModalForm(new ExpeditionForm(gui_root, getState(), chapterOf(
                number), go)) : go;
        Runnable next = !claimed && canHire(number) ? () -> gui_root.addModalForm(hireForm(number,
                expedition)) : expedition;
        if (claimed && canBeHome(number)) {
            gui_root.addModalForm(new HoldingForm(this, gui_root, number, next));
            return;
        }
        Form dialog = new CampaignDialogForm(claimed ? SagaIsland.holdingHeader(this,
                number) : islands[number].getHeader(),
                claimed ? SagaIsland.holdingDescription(this, number) : islands[number].getDescription(),
                null,
                Origin.AT_START,
                next, true);
        gui_root.addModalForm(dialog);
    }

    private boolean hasStock() {
        for (int s : getState().getSagaStock())
            if (s > 0)
                return true;
        return false;
    }

    /** Leaves a claimed island for the sea chart, keeping what was built, gathered and learned there. */
    public void setSail(@NonNull WorldViewer viewer) {
        int current = getState().getCurrentIsland();
        islands[current].keepHolding();
        afterVoyage(current);
        leave(viewer, SagaIsland.i18n("set_sail_done"));
    }

    /** As above, from the island's own game. */
    public void setSail() {
        int current = getState().getCurrentIsland();
        var viewer = current >= 0 ? islands[current].getViewer() : null;
        if (viewer != null)
            setSail(viewer);
    }

    /** The Market's order for supplies from home (see SagaIsland.sendForSupplies). */
    public boolean canSendForSupplies() {
        int current = getState().getCurrentIsland();
        return current >= 0 && current < islands.length && islands[current].canSendForSupplies();
    }

    public void sendForSupplies() {
        int current = getState().getCurrentIsland();
        if (current >= 0 && current < islands.length)
            islands[current].sendForSupplies();
    }

    @NonNull
    String setSailText() {
        return SagaIsland.i18n("set_sail");
    }

    @Override
    protected void onDefeated() {
        int current = getState().getCurrentIsland();
        if (current >= 0 && current < islands.length) {
            islands[current].lost();
            afterVoyage(current);
        }
    }

    /**
     * After every voyage: the claimed islands' woods and quarries grow back a little (very slowly), and once enough
     * islands are held, raiders may fall on one of them (the sea chart asks what to do).
     */
    void afterVoyage(int left) {
        CampaignState state = getState();
        state.addSagaVoyage();
        openChapters();
        repairRoutes();
        for (int i = 0; i < islands.length; i++)
            if (i != left && isClaimed(i)) {
                state.setIsleDepletion(i, state.getIsleDepletion(i) - 3);
                if (i != home())
                    tend(i);
            }
        int claims = claims();
        if (claims < RAIDS_AFTER || state.getSagaRaid() != null)
            return;
        Random r = new Random(state.getSagaVoyages() * 7919L + claims * 131L + state.getDifficulty());
        int chance = Math.min(60, 30 + 6 * (claims - RAIDS_AFTER));
        if (r.nextInt(100) >= chance)
            return;
        int[] held = new int[islands.length];
        int n = 0;
        for (int i = 0; i < islands.length; i++)
            if (i != left && (isClaimed(i) || isAllyIsle(i))) // (the allies' islands are raided too)
                held[n++] = i;
        if (n == 0)
            return;
        int strength = Math.min(6, 1 + (claims - RAIDS_AFTER) / 2 + state.getSagaVoyages() / 10);
        state.setSagaRaid(new int[]{held[r.nextInt(n)], strength});
    }

    /**
     * A claimed island while the tribe is away: its own chief runs it - the people there have children (up to the
     * island's room) and gather a little wood, stone and food.
     */
    private void tend(int island) {
        CampaignState state = getState();
        int[] g = state.getIsleUnits(island);
        int n = 0;
        for (int v : g)
            n += v;
        int cap = isleCap(island);
        if (n > 0 && n < cap)
            g[Race.UNIT_PEON] += Math.min(Math.max(2, cap / 40), cap - n);
        state.setIsleUnits(island, g);
        int[] st = state.getIsleStock(island);
        int workers = Math.min(10, g[Race.UNIT_PEON]);
        st[0] += 2 * workers; // wood
        st[1] += workers;     // rock
        st[3] += workers / 2; // chicken
        state.setIsleStock(island, st);
    }

    private boolean finale_shown;

    /** Whether the end of the story is still to be told (once, the first time the chart opens after it). */
    public boolean firstTimeFinale() {
        if (finale_shown || getState().getPrevIsland() == FINAL_ISLAND)
            return false;
        finale_shown = true;
        return true;
    }

    /**
     * The news when a chapter has just been finished (once, the first time the chart opens after it), or null: the far
     * sea opens after the first; after the second the Rift opens, or waits for the Natives; after the third the story
     * is over. The chart then shows the new page.
     */
    public @org.jspecify.annotations.Nullable String chapterNews() {
        int cur = getState().getCurrentIsland();
        for (int c = 0; c < SagaMissions.CHAPTER_END.length; c++) {
            int end = SagaMissions.CHAPTER_END[c];
            if (cur != end || !isClaimed(end) || finale_shown || getState().getPrevIsland() == end)
                continue;
            finale_shown = true;
            openChapters();
            String tribe = isNativeTribe() ? "_natives" : "_vikings";
            if (c == 0) {
                page = 1;
                return SagaIsland.i18n("chapter1_done" + tribe);
            }
            if (c == 1) {
                if (getState().getIslandState(SagaMissions.CHAPTER_START[2]) != CampaignState.ISLAND_UNAVAILABLE) {
                    page = 2;
                    return SagaIsland.i18n("chapter2_done_rift");
                }
                return SagaIsland.i18n("chapter2_done_wait");
            }
            return SagaIsland.i18n("chapter3_done");
        }
        return null;
    }

    /** The name of an island (its mission's title, or Home). */
    @NonNull
    SagaIsland island(int i) {
        return islands[i];
    }

    @NonNull
    String islandName(int island) {
        if (island >= SagaIsland.JOINED) {
            island -= SagaIsland.JOINED;
            return islands[island].missionHeader();
        }
        return (island == home() ? SagaIsland.i18n("home_name",
                islands[island].missionHeader()) : islands[island].missionHeader());
    }

    /** The sea chart is up: a raid under way asks what to do. */
    public void onChart(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root) {
        int[] raid = getState().getSagaRaid();
        if (raid == null || !isClaimed(raid[0]) && !isAllyIsle(raid[0])) {
            getState().setSagaRaid(null);
            return;
        }
        gui_root.addModalForm(new RaidForm(this, network, gui_root, raid[0], raid[1], isAllyIsle(raid[0])));
    }

    /** Sail to the raided island and fight (DEFEND_SELF), or fight beside the allies sent there (DEFEND_ALLY). */
    void defend(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, int island, int how) {
        Runnable go = () -> {
            defense = how;
            if (how == DEFEND_ALLY)
                for (int a : defenders) {
                    getState().addFriendship(a, 1);
                }
            startIsland(network, gui_root, island);
        };
        boolean ask = (how == DEFEND_SELF || how == DEFEND_HELP) && island != home()
                && (getState().getSagaHomePopulation() > 0 || hasStock());
        if (ask)
            gui_root.addModalForm(new ExpeditionForm(gui_root, getState(), chapterOf(island), go));
        else
            go.run();
    }

    float helpOf(int[] who) {
        float f = 0f;
        for (int a : who) {
            f += 6f + 0.5f * Math.min(20, getState().getFriendship(a));
        }
        return f;
    }

    /**
     * Settles a raid without playing it: the garrison, its towers and walls, and the allies if sent, against the
     * raiders. Lost: the island must be won back, and whoever can reach a boat gets home.
     */
    void resolve(@NonNull GUIRoot gui_root, int island, int strength, boolean allies) {
        CampaignState state = getState();
        if (isAllyIsle(island)) { // the allies on their own island
            float defence = (14f + state.getFriendship(island));
            boolean held = new Random(
                    state.getSagaVoyages() * 31L + island * 977L + strength).nextFloat() < defence / (defence + 5f + 5f * strength);
            if (!held) {
                state.setAllyIsle(island, false);
                state.forceIslandState(island, CampaignState.ISLAND_AVAILABLE);
                state.loseSagaAlly();
                state.forgetFriend(island);
            }
            state.setSagaRaid(null);
            save(gui_root);
            gui_root.addModalForm(new CampaignDialogForm(SagaIsland.i18n("raid_header"),
                    SagaIsland.i18n(held ? "ally_raid_held" : "ally_raid_lost", islandName(island)),
                    getIcons().getFaces()[held ? FACE_CHIEF : FACE_ADVISOR], Origin.AT_START, () -> {
                    }, true));
            return;
        }
        int[] g = state.getIsleUnits(island);
        int warriors = 0;
        for (int u = 0; u < g.length; u++)
            if (SagaIsland.isWarrior(u))
                warriors += g[u];
        int towers = 0, buildings = 0;
        int[] b = state.getIsleBuildings(island);
        for (int i = 0; i + 2 < b.length; i += 3) {
            buildings++;
            if (b[i] % 100 == Race.BUILDING_TOWER || b[i] % 100 == Race.BUILDING_PALISADE)
                towers++;
        }
        float defence = warriors * 1.3f + g[Race.UNIT_PEON] * .3f + towers * 3f + buildings * .4f + (allies ? helpOf(
                defenders) : 0f);
        float attack = 5f + 5f * strength;
        Random r = new Random(state.getSagaVoyages() * 31L + island * 977L + strength);
        boolean held = r.nextFloat() < defence / (defence + attack);
        String text;
        if (held) {
            int lost = 0;
            for (int u = 0; u < g.length; u++)
                if (SagaIsland.isWarrior(u) && g[u] > 0) {
                    int k = (int) (g[u] * (.15f + .2f * r.nextFloat()));
                    g[u] -= k;
                    lost += k;
                }
            state.setIsleUnits(island, g);
            if (allies)
                for (int a : defenders) {
                    state.addFriendship(a, 1);
                }
            text = SagaIsland.i18n(allies ? "raid_held_allies" : "raid_held", islandName(island), lost);
        } else {
            int fled = loseIsland(island, .3f);
            text = SagaIsland.i18n("raid_lost", islandName(island), fled);
        }
        state.setSagaRaid(null);
        save(gui_root);
        gui_root.addModalForm(new CampaignDialogForm(SagaIsland.i18n("raid_header"), text,
                getIcons().getFaces()[held ? FACE_CHIEF : FACE_ADVISOR], Origin.AT_START, () -> {
                }, true));
    }

    /**
     * An island falls to raiders: it is open to win back, its buildings and stock are gone, and a share of its people
     * (those who reached a boat) get home. The home itself can fall: its people flee too. Returns how many got away.
     */
    int loseIsland(int island, float escape) {
        CampaignState state = getState();
        if (island == home()) {
            // the tribe has other islands: the biggest becomes its people, and who gets away goes there
            int next = -1;
            for (int i = 0; i < islands.length; i++) {
                if (i != island && isClaimed(i) && (next < 0 || weight(i) > weight(next))) {
                    next = i;
                }
            }
            if (next >= 0) {
                int[] was = state.getSagaUnits().clone();
                int[] stores = state.getSagaStock().clone();
                Arrays.fill(state.getSagaUnits(), 0);
                Arrays.fill(state.getSagaStock(), 0);
                state.moveHome(next, 0);
                int[] there = state.getSagaUnits();
                int[] store = state.getSagaStock();
                int got = 0;
                for (int u = 0; u < was.length; u++) {
                    int k = (int) (((was[u] * escape)));
                    there[u] += k;
                    got += k;
                }
                for (int i = 0; i < stores.length; i++) {
                    store[i] += stores[i] / 4;
                }
                state.clearIsle(island);
                state.forceIslandState(island, CampaignState.ISLAND_AVAILABLE);
                return got;
            }
        }
        int[] g = state.getIsleUnits(island);
        int[] people = state.getSagaUnits();
        int fled = 0;
        if (island != home()) {
            int room = homeCap() - state.getSagaHomePopulation();
            for (int u = 0; u < g.length; u++) {
                int k = Math.min(Math.max(0, room), (int) (g[u] * escape));
                people[u] += k;
                room -= k;
                fled += k;
            }
        } else {
            for (int u = 0; u < people.length; u++) {
                int k = (int) (people[u] * escape);
                fled += k;
                people[u] = k;
            }
        }
        if (island != home())
            state.clearIsle(island);
        else {
            state.setSagaBuildings(new int[0]);
            java.util.Arrays.fill(state.getSagaStock(), 0);
        }
        state.forceIslandState(island, CampaignState.ISLAND_AVAILABLE);
        return fled;
    }

    @Override
    public @NonNull CharSequence getCurrentObjective() {
        if (getState().getCurrentIsland() != -1) {
            return islands[getState().getCurrentIsland()].getCurrentObjective();
        }
        throw new IllegalStateException("No current island");
    }

    @Override
    public void startIsland(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, int number) {
        if (!hasHome() || number == home() && isClaimed(home()))
            getState().clearSagaExpedition(); // (no expedition from a home that isn't there yet, nor to it)
        getState().setCurrentIsland(number);
        SteamManager.setCampaignRichPresence("New Tides");
        SteamManager.setInActiveWorld(true);
        islands[number].chosen(network, gui_root);
    }
}
