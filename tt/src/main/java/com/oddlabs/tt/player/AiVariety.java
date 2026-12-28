package com.oddlabs.tt.player;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.Counters;
import com.oddlabs.tt.model.CraftContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.GodContainer;
import com.oddlabs.tt.model.GodPowers;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.MarketContainer;
import com.oddlabs.tt.model.MultiWeaponDeployContainer;
import com.oddlabs.tt.model.NewTidesStats;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.Unlocks;
import com.oddlabs.tt.model.behaviour.AttackController;
import com.oddlabs.tt.model.behaviour.EnterController;
import com.oddlabs.tt.model.behaviour.HuntController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.MagicController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.model.behaviour.StunController;
import com.oddlabs.tt.model.behaviour.WalkController;
import com.oddlabs.tt.model.weapon.DiamondWeapon;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// New Tides: what makes the computer tribes play the whole game and not only the classic half of it. The AIs were
// written
// for the original rules: they arm rock, iron and chicken warriors and cast the two or three old spells. This sits
// beside
// ExtendedAIPlan (one per AI tribe, every difficulty) and
// - turns part of each batch of warriors the AI calls up into the other kinds the same weapons can arm,
// - sees to a chieftain, and casts the spells the AI's own play leaves out (rally, guard, the element, the Elemental
// tribes' own spells),
// - builds a shrine and a market, and trades for what the tribe can't dig up,
// - looks at what the enemies field and trains what beats it (the game's own counter table, Counters),
// - and knows the ground (AiGround): towers, walls, bridges and patrols go where the paths that matter are.
// Runs inside the simulation (game time, the world's own numbers only), so replays and network games stay in step.
public class AiVariety {

    final Player owner;
    final ExtendedAIPlan plan;
    final int[] alive = new int[Race.NUM_UNITS];
    int warriors;
    float next_look, next_cast, next_trade, next_chief;

    private final AiGround ground;

    public AiCity city() {
        return city;
    }

    public AiGround ground() {
        return ground;
    }

    public AiVariety(Player owner, ExtendedAIPlan plan) {
        this.owner = owner;
        this.plan = plan;
        ground = new AiGround(owner, plan, this);
        city = new AiCity(owner, plan, this, ground);
    }

    private final AiCity city;

    /** How fast this AI gets round to the new things: the easier ones take longer. */
    public float pace() {
        if (owner.getAI() instanceof AdvancedAI a)
            return a.getDifficulty() <= 0 ? 1.6f : a.getDifficulty() == 1 ? 1.25f : 1f;
        return 1f;
    }

    // ------------------------------------------------------------------ what the enemies field

    final float[] roles = new float[Counters.NUM_ROLES]; // the enemies' warriors by role, those near us counting more
    float foes_total, foe_towers, next_scout;

    /** Counts the enemies the tribe can see (or knows of): what they are, and how near. */
    void scout(float time) {
        if (time < next_scout) return;
        next_scout = time + 6f;
        for (int i = 0; i < roles.length; i++) roles[i] *= 0.5f; // (it remembers what it met for a while)
        foe_towers = 0f;
        float hx = owner.getStartX(),
                hy = owner.getStartY();
        for (var p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p)) continue;
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (s.isDead()) continue;
                if (s instanceof Unit u) {
                    if (!u.isWarrior() && u.getGodKind() == GodPowers.NONE) continue;
                    float dx = u.getPositionX() - hx,
                            dy = u.getPositionY() - hy;
                    roles[Counters.role(u)] += dx * dx + dy * dy < 110f * 110f ? 2.5f : 1f;
                } else if (
                    s instanceof LandBuilding b &&
                            b.isComplete() &&
                            ((BuildingTemplate) b.getTemplate()).getTemplateID() == Race.BUILDING_TOWER
                ) foe_towers += 1f;
            }
        }
        foes_total = 0f;
        for (int i = 0; i < roles.length; i++) foes_total += roles[i];
    }

    /** Do the enemies come with blades rather than throwers? (Walls and heavy troops are for them.) */
    public boolean rushers() {
        return (foes_total > 6f
                && roles[Counters.LIGHT] + roles[Counters.HEAVY] + roles[Counters.FAST] > 0.35f * foes_total);
    }

    /** How one of our kinds does against what the enemies field: what it deals more, over what it takes more. */
    float edge(int kind) {
        if (foes_total < 4f) return 1f;
        int me = Counters.role(owner.getRace(), kind, ExtendedCombat.isVikings(owner));
        float deal = 0f,
                take = 0f;
        for (int r = 0; r < roles.length; r++) {
            deal += roles[r] * Counters.factor(me, r);
            take += roles[r] * Counters.factor(r, me);
        }
        float e = deal / take;
        if (kind == Race.UNIT_SLINGER) e *= 1f + Math.min(0.3f, foe_towers * 0.04f); // (they outreach towers)
        return e;
    }

    /** How much more (or less) of a kind to train than usual. */
    float lean(int kind) {
        float e = edge(kind) / edge(Race.UNIT_WARRIOR_IRON);
        e = e * e * e;
        return e < 0.35f ? 0.35f : e > 2.6f ? 2.6f : e;
    }

    // ------------------------------------------------------------------ what a unit is good for

    /**
     * What a warrior counts for in a fight, an iron thrower being 1: from its health, damage, dodge and reach. The
     * AIs went by the weapon it holds, so a god or a knight counted for one thrower. 0: not a New Tides warrior.
     */
    public static float worth(Unit u) {
        if (u.isDead() || !u.isWarrior() || !u.getOwner().getWorld().isExtended()) return 0f;
        float[] r = u.newTidesRow();
        if (r == null) return 0f;
        double x = (r[NewTidesStats.HEALTH] * r[NewTidesStats.DAMAGE]) / Math.max(0.15, 1.0 - r[NewTidesStats.DODGE]);
        float v = (float) Math.sqrt(x / 24.5);
        if (r[NewTidesStats.REACH] <= 0f) v = v * 0.8f;
        // (it has to get there first)
        else if (r[NewTidesStats.REACH] >= 11f) v = v * 1.15f;
        return v < 0.3f ? 0.3f : v > 8f ? 8f : v;
    }

    static boolean is(Unit u, int kind) {
        return u.getTemplate() == u.getOwner().getRace().getUnitTemplate(kind);
    }

    /** Is there a way of two tiles left between this site and the next building, rock or ore? */
    public static boolean roomy(UnitGrid grid, BuildingTemplate template, int x, int y) {
        int h = LandBuilding.freeFormDiameter(template.getPlacingSize()) / 2 + 2,
                size = grid.getGridSize();
        for (int dy = -h; dy <= h; dy++) for (int dx = -h; dx <= h; dx++) {
            int cx = x + dx,
                    cy = y + dy;
            if (cx < 0 || cy < 0 || cx >= size || cy >= size) return false;
            var there = grid.getOccupant(cx, cy);
            if (
                there instanceof LandBuilding || there instanceof RockSupply || there instanceof IronSupply
            ) return false;
        }
        return true;
    }

    /** How many build one thing: with a hundred sent to one tower they only jam each other. The nearest go. */
    public Selectable[] crew(Selectable[] all, int building, int x, int y) {
        if (all == null) return all;
        int most = building == Race.BUILDING_PALISADE ? 6 : building == Race.BUILDING_TOWER ? 12 : 30;
        if (all.length <= most) return all;
        // (the first house is for everybody: those in the middle of a big crowd can't get out to the trees, those outside can)
        boolean settled = false;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()) {
                settled = true;
                break;
            }
        if (!settled) return all;
        var keys = new long[all.length];
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null) {
                keys[i] = 100000000L * 100000L + i;
                continue;
            }
            long dx = all[i].getGridX() - x,
                    dy = all[i].getGridY() - y;
            keys[i] = (dx * dx + dy * dy) * 100000L + i;
        }
        Arrays.sort(keys);
        var crew = new Selectable<?>[most];
        for (int i = 0; i < most; i++) crew[i] = all[(int) (keys[i] % 100000L)];
        return crew;
    }

    /** Can it shoot from a tower, and is it the kind to spend there? */
    public static boolean gunner(Unit u) {
        if (!u.getOwner().getWorld().isExtended()) return true;
        return (u.getAbilities().hasAbilities(Abilities.THROW) &&
                u.getGodKind() == GodPowers.NONE &&
                !is(u, Race.UNIT_SHAMAN));
    }

    /** How good a gunner: the reach counts, and the strong ones are better used outside. 0: classic rules. */
    public static int towerScore(Unit u) {
        if (!u.getOwner().getWorld().isExtended()) return 0;
        return is(u, Race.UNIT_WARRIOR_RUBBER) ? 15 : is(u, Race.UNIT_SLINGER) ? 12 : is(u,
                Race.UNIT_WARRIOR_IRON) ? 10 : is(u, Race.UNIT_WARRIOR_ROCK) ? 6 : 4;
    }

    /** Sends idle throwers to the towers that stand empty, the nearest one to each. */
    public void manTowers(Selectable[] towers, Selectable[] idle) {
        var used = new boolean[idle.length];
        for (var t : towers) {
            if (
                !(t instanceof Building b) ||
                        b.isDead() ||
                        b.getUnitContainer() == null ||
                        b.getUnitContainer().isSupplyFull()
            ) continue;
            int best = -1;
            float near = 1e9f;
            for (int i = 0; i < idle.length; i++) {
                if (
                    used[i] || !(idle[i] instanceof Unit u) || u.isDead() || u.isObjectiveHold() || !gunner(u)
                ) continue;
                float dx = u.getPositionX() - b.getPositionX(),
                        dy = u.getPositionY() - b.getPositionY(),
                        d = dx * dx + (float) (dy * dy);
                d = d - towerScore(u) * 60f;
                if (d < near) {
                    near = d;
                    best = i;
                }
            }
            if (best < 0) return;
            used[best] = true;
            owner.setTarget(new Selectable<?>[]{idle[best]}, b, Action.DEFAULT, false);
        }
    }

    /** Whether a warrior is one to walk a beat: not the healers, nor the few that turn a battle. */
    public static boolean patrols(Unit u) {
        return !is(u, Race.UNIT_SHAMAN) && worth(u) < 2.2f;
    }

    /**
     * Of the idle warriors, the ones to send out alone to stand watch or go with gatherers: gods, guards and
     * healers used to be sent off like anyone else, and spent the match there.
     */
    public static Selectable<?>[] watchmen(Player p, Selectable<?>[] idle) {
        if (idle == null || p.getVariety() == null) return idle;
        List<Selectable<?>> l = new ArrayList<>();
        for (Selectable<?> s : idle) if (!(s instanceof Unit u) || patrols(u)) l.add(s);
        return l.toArray(new Selectable<?>[0]);
    }

    /** The warriors in the order they should be sent after gatherers: the quick ones first, no healers. */
    public static List<Unit> raiders(List<Unit> all) {
        List<Unit> quick = new ArrayList<>(),
                rest = new ArrayList<>();
        for (Unit u : all) {
            if (is(u, Race.UNIT_SHAMAN)) continue;
            float[] r = u.newTidesRow();
            if (r != null && r[NewTidesStats.SPEED] >= 5f) quick.add(u);
            else rest.add(u);
        }
        quick.addAll(rest);
        return quick;
    }

    float next_care;

    float next_join;

    /** A chieftain with a spell ready doesn't stand by the houses while his warriors fight near them. */
    void join(Unit chief, float time) {
        if (time < next_join || !(chief.getPrimaryController() instanceof IdleController) || chief.isMoving()) return;
        if (
            chief.getHitPoints() * 2 < chief.getEffectiveMaxHitPoints() ||
                    owner.getWorld().getGameMode() == GameMode.REGICIDE
        ) return;
        boolean any = false;
        for (int i = 0; i < RacesResources.NUM_MAGIC; i++) any |= chief.canDoMagic(i);
        if (!any) return;
        next_join = time + 6f;
        Unit best = null;
        float near = 95f * 95f;
        int fighting = 0;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof Unit u &&
                        !u.isDead() &&
                        !u.isMounted() &&
                        u.isWarrior() &&
                        (u.getCurrentController() instanceof HuntController ||
                                u.getCurrentController() instanceof AttackController)
            ) {
                float dx = u.getPositionX() - chief.getPositionX(),
                        dy = u.getPositionY() - chief.getPositionY(),
                        d = dx * dx + (float) (dy * dy);
                if (d > 95f * 95f) continue;
                fighting++;
                if (d < near) {
                    near = d;
                    best = u;
                }
            }
        if (best == null || fighting < 3 || near < 12f * 12f || best.getIslandId() != chief.getIslandId()) return;
        owner.setLandscapeTarget(new Selectable<?>[]{chief}, best.getGridX(), best.getGridY(), Action.ATTACK, true);
    }

    /** A chieftain who marches with the army and is badly hurt walks home (the harder AIs see to that themselves). */
    void care(float time) {
        next_care = time + 2f;
        if (!(owner.getAI() instanceof AdvancedAI)) return;
        var chief = owner.getChieftain();
        if (chief == null || chief.isDead() || chief.isMounted()) return;
        if (chief.getHitPoints() * 10 > chief.getEffectiveMaxHitPoints() * 3) {
            join(chief, time);
            return;
        }
        var c = chief.getCurrentController();
        if (c instanceof MagicController || c instanceof StunController) return;
        if (chief.getPrimaryController() instanceof WalkController w && !w.isAgressive()) return; // (on his way)
        var home = plan.armory();
        if (home == null) return;
        float dx = chief.getPositionX() - home.getPositionX(),
                dy = chief.getPositionY() - home.getPositionY();
        if (dx * dx + (float) (dy * dy) < 30f * 30f) return;
        owner.setLandscapeTarget(new Selectable<?>[]{chief}, home.getGridX(), home.getGridY(), Action.MOVE, false);
    }

    // ------------------------------------------------------------------ the army's mix

    // kind, how it is ordered, its share of the warriors, how many at most
    static final float MIX_KEEN = 0.62f; // (more when some kind clearly beats what they field)
    static final float MIX = 0.45f; // of every batch at most, so the throwers stay the core of the army
    float credit;

    record Slot(int kind, DeployType type, float share, int most) {
    }

    static final Slot[] ROCK = {new Slot(Race.UNIT_SLINGER, DeployType.SLINGER, 0.13f, 24), new Slot(
            Race.UNIT_MELEE_LIGHT, DeployType.MELEE_LIGHT, 0.1f, 20), new Slot(Race.UNIT_SHAMAN, DeployType.SHAMAN,
                    0.06f, 6), new Slot(Race.UNIT_SCOUT, DeployType.SCOUT, 0.04f, 3),
    };
    static final Slot[] IRON = {new Slot(Race.UNIT_CHAMPION, DeployType.CHAMPION, 0.12f, 20), new Slot(
            Race.UNIT_MELEE_HEAVY, DeployType.MELEE_HEAVY, 0.13f, 24),
    };
    static final Slot[] CHICKEN = {new Slot(Race.UNIT_SPINNER, DeployType.SPINNER, 0.08f, 12)};

    void count() {
        for (int i = 0; i < alive.length; i++) alive[i] = 0;
        warriors = 0;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead()) {
                int k = ElementalTribe.kindOf(u);
                if (k >= 0) alive[k]++;
                if (u.isWarrior()) warriors++;
            }
    }

    /**
     * The AI calls up n warriors of a classic kind: some are trained as another kind that takes the same weapon.
     * Returns how many are left to train as they were asked for.
     */
    public int divert(Building at, DeployType type, int n) {
        var slots = type == DeployType.ROCK_WARRIOR ? ROCK : type == DeployType.IRON_WARRIOR ? IRON : type == DeployType.RUBBER_WARRIOR ? CHICKEN : null;
        if (n > 0 && at != null && !at.isDead() && keepIn(at, type)) return 0;
        if (slots == null || n <= 0 || !(at instanceof LandBuilding b) || b.isDead()) return n;
        if (!owner.getWorld().getAnimationManagerGameTime().isRegistered(plan)) return n; // (the AI sleeps: a person gives the orders)
        count();
        if (warriors < 5) return n;
        n = special(b, slots, n);
        if (n <= 0) return 0;
        var lean = new float[slots.length];
        float most_lean = 0f;
        for (int i = 0; i < slots.length; i++) {
            lean[i] = lean(slots[i].kind);
            if (lean[i] > most_lean) most_lean = lean[i];
        }
        credit = Math.min(credit + n * (most_lean > 1.3f ? MIX_KEEN : MIX), 6f);
        int left = n;
        for (int guard = 0; guard < 12 && left > 0 && credit >= 1f; guard++) {
            int best = -1;
            float lack = 0f;
            int uses = 1;
            for (int i = 0; i < slots.length; i++) {
                var sl = slots[i];
                if (
                    sl.type == null ||
                            alive[sl.kind] >= sl.most * (lean[i] > 1f ? lean[i] : 1f) ||
                            owner.isLocked(Unlocks.keyFor(sl.type))
                ) continue;
                var c = b.getDeployContainer(sl.type);
                if (c == null) continue;
                int per = c instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : 1;
                if (per > left || b.getUnitContainer().getNumSupplies() < 2) continue;
                float want = sl.share * lean[i] * (warriors + 1) - alive[sl.kind] - c.getNumSupplies();
                if (want > lack) {
                    lack = want;
                    best = i;
                    uses = per;
                }
            }
            if (best < 0) break;
            var pick = b.getDeployContainer(slots[best].type);
            int had = pick.getNumSupplies();
            b.deployUnits(slots[best].type, 1);
            if (pick.getNumSupplies() <= had) break; // (no room, or the weapons went elsewhere)
            alive[slots[best].kind]++;
            warriors++;
            left -= uses;
            credit -= uses;
        }
        return left;
    }

    static final DeployType[] ROCK_FINE = {DeployType.ELITE_3},
            IRON_FINE = {DeployType.ELITE_1, DeployType.UNIQUE_2, DeployType.ELITE_2, DeployType.UNIQUE_3},
            CHICKEN_FINE = {DeployType.SPINNER};

    static int kindOf(DeployType t) {
        return t == DeployType.ELITE_1 ? Race.UNIT_ELITE_1 : t == DeployType.ELITE_2 ? Race.UNIT_ELITE_2 : t == DeployType.ELITE_3 ? Race.UNIT_ELITE_3 : t == DeployType.UNIQUE_2 ? Race.UNIT_UNIQUE_2 : t == DeployType.UNIQUE_3 ? Race.UNIT_UNIQUE_3 : Race.UNIT_SPINNER;
    }

    float next_fine,
            wait_until = -1f,
            wait_rest;

    /**
     * The finer troops take several weapons each, and the AI hands out every weapon as it is made: put enough by
     * for the next one the tribe can otherwise afford (for a while), and train it. Returns the weapons left over.
     */
    int special(LandBuilding b, Slot[] slots, int n) {
        float time = plan.time;
        if (fund || time < 200f * pace() || time < next_fine || b.getUnitContainer().getNumSupplies() < 2) return n;
        var kinds = slots == ROCK ? ROCK_FINE : slots == IRON ? IRON_FINE : CHICKEN_FINE;
        int race_units = alive[Race.UNIT_UNIQUE_1] + alive[Race.UNIT_UNIQUE_2] + alive[Race.UNIT_UNIQUE_3];
        // the one that does best against them first
        var order = new ArrayList<>(List.of(kinds));
        for (int i = 1; i < order.size(); i++) for (
                                                    int k = i; k > 0 && edge(kindOf(order.get(k))) > edge(kindOf(
                                                            order.get(k - 1))) * 1.05f; k--
        ) {
            var x = order.get(k);
            order.set(k, order.get(k - 1));
            order.set(k - 1, x);
        }
        for (var t : order) {
            if (owner.isLocked(Unlocks.keyFor(t))) continue;
            var c = b.getDeployContainer(t);
            if (c == null || c.getNumSupplies() > 0) continue;
            Class<?> w = c.getDeploySupplyType();
            if (
                w == null ||
                        w != b.getDeployContainer(
                                slots == ROCK ? DeployType.ROCK_WARRIOR : slots == IRON ? DeployType.IRON_WARRIOR : DeployType.RUBBER_WARRIOR
                        ).getDeploySupplyType()
            ) continue;
            int per;
            if (c instanceof RareDeployContainer r) {
                if (!r.hallReady() || r.room() == 0 || r.affordable() == 0) continue;
                boolean elite = t == DeployType.ELITE_1 || t == DeployType.ELITE_2 || t == DeployType.ELITE_3;
                if (
                    elite ? time < ExtendedAIPlan.ELITE_TIME * pace() : race_units >= Math.max(4, warriors / (lean(
                            kindOf(t)) > 1.3f ? 3 : 4))
                ) continue;
                per = r.getWeaponsPerUnit();
            } else {
                if (
                    time < 300f * pace() || alive[Race.UNIT_SPINNER] >= Math.max(2, Math.min(12, warriors / 12))
                ) continue;
                per = c instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : 1;
            }
            if (b.getSupplyContainer(w).getNumSupplies() >= per) {
                b.deployUnits(t, 1);
                next_fine = time + 6f;
                wait_until = -1f;
                return Math.max(0, Math.min(n, b.getSupplyContainer(w).getNumSupplies()));
            }
            if (time < wait_rest) return n;
            if (wait_until < 0f) wait_until = time + 30f;
            if (time < wait_until) return 0; // (put by for it)
            wait_until = -1f;
            wait_rest = time + 45f;
            return n;
        }
        return n;
    }

    // ------------------------------------------------------------------ the chieftain

    /** Called with the plan, once a tick of game time; looks round about twice a second. */
    public void animate(float time) {
        ground.work(time);
        if (time < next_look) return;
        next_look = time + 0.5f;
        dead(time);
        scout(time);
        ground.watch(time);
        if (time >= next_cast) cast(time);
        if (time >= next_care) care(time);
    }

    // ------------------------------------------------------------------ the dead
    float next_dead;
    final List<Unit> dead_near = new ArrayList<>();
    final List<Unit> free_hands = new ArrayList<>();

    /**
     * Zombies: whoever falls to one gets up as another, so a single one among the workers ends a tribe. Workers can't
     * hurt them but are twice as fast: they go inside, or run. Warriors who stand about go for it, and the first
     * weapons are
     * handed out as they are made.
     */
    void dead(float time) {
        if (time < next_dead) return;
        next_dead = time + 0.5f;
        var world = owner.getWorld();
        var dead = world.getZombiePlayer();
        if (dead == null || world.getGameMode() != GameMode.ZOMBIES || !(owner.getAI() instanceof AdvancedAI)) return;
        dead_near.clear();
        free_hands.clear();
        Building house = null;
        int army = 0;
        LandBuilding smithy = plan.armory();
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s.isDead()) continue;
            if (s instanceof LandBuilding b) {
                if (b.isComplete() && b.getAbilities().hasAbilities(Abilities.REPRODUCE)) house = b;
                continue;
            }
            if (!(s instanceof Unit u) || u.isMounted() || u.getAbilities().hasAbilities(Abilities.MAGIC)) continue;
            if (u.isWarrior()) army++;
            var c = u.getCurrentController();
            if (c instanceof StunController) continue;
            if (u.isWarrior()) {
                if (!u.isObjectiveHold()) free_hands.add(u);
            } else if (u.getAbilities().hasAbilities(Abilities.HARVEST)) free_hands.add(u);
        }
        if (smithy != null && army < 14 && time >= next_arms) {
            next_arms = time + 3f;
            int[] hands = {smithy.getUnitContainer() == null ? 0 : smithy.getUnitContainer().getNumSupplies() - 2};
            arm(smithy, DeployType.IRON_WARRIOR, IronAxeWeapon.class, hands);
            arm(smithy, DeployType.ROCK_WARRIOR, RockAxeWeapon.class, hands);
        }
        for (Selectable<?> s : dead.getUnits().getSet()) if (s instanceof Unit z && !z.isDead()) dead_near.add(z);
        besieged = false;
        if (house != null) for (var z : dead_near)
            besieged |= far(z, house.getPositionX(), house.getPositionY()) < 26f * 26f;
        if (army < 14 && smithy != null && smithy.isComplete() && time >= next_towers) {
            next_towers = time + 3f;
            watchtowers(house, smithy);
        }
        if (free_hands.size() == 0) return;
        for (var u : free_hands) {
            Unit z = null;
            float near = u.isWarrior() ? 40f * 40f : 16f * 16f;
            for (var q : dead_near) {
                float d = far(u, q.getPositionX(), q.getPositionY());
                if (d < near) {
                    near = d;
                    z = q;
                }
            }
            if (z == null || (u.isWarrior() && u.getPrimaryController() instanceof EnterController)) continue;
            boolean running = u.getPrimaryController() instanceof WalkController && u.isMoving();
            if (u.isWarrior()) {
                boolean thrower = u.getAbilities().hasAbilities(Abilities.THROW);
                // throwers are faster than the dead: a few steps back when one comes close, then again a throw
                if (!thrower || near > 3.2f * 3.2f) {
                    if (running && near < 5.5f * 5.5f && thrower) continue;
                    var c = u.getCurrentController();
                    if (!(c instanceof HuntController) && !(c instanceof AttackController)) owner.setTarget(
                            new Selectable<?>[]{u},
                            z,
                            Action.ATTACK,
                            true
                    );
                    continue;
                }
                if (running) continue;
            }
            if (u.getPrimaryController() instanceof EnterController) continue;
            if (u.getPrimaryController() instanceof WalkController && u.isMoving() && near > 6f * 6f) continue; // (running already)
            float zx = u.getPositionX() - z.getPositionX(),
                    zy = u.getPositionY() - z.getPositionY();
            // a house that isn't behind the zombie
            Building to = null;
            float way = 60f * 60f;
            for (int k = 0; k < 2 && !u.isWarrior(); k++) {
                Building b = k == 0 ? house : smithy;
                if (b == null || b.isDead()) continue;
                float hx = b.getPositionX() - u.getPositionX(),
                        hy = b.getPositionY() - u.getPositionY(),
                        d = hx * hx + hy * hy;
                if (d < way && ((float) (hx * zx) + (float) (hy * zy) > 0f || d < near)) {
                    way = d;
                    to = b;
                }
            }
            if (to != null) {
                owner.setTarget(new Selectable<?>[]{u}, to, Action.DEFAULT, false);
                continue;
            }
            float len = (float) Math.sqrt((float) (zx * zx + zy * zy)) + 0.01f;
            var grid = world.getUnitGrid();
            for (int turn = 0; turn < 5; turn++) {
                // straight away from it, else more and more to the side
                float a = turn == 0 ? 0f : turn == 1 ? 0.7f : turn == 2 ? -0.7f : turn == 3 ? 1.4f : -1.4f,
                        side = 1f - (float) ((float) (a * a) * 0.4f);
                float dx = (float) ((float) (zx * side) - (float) (zy * a)) / len,
                        dy = (float) ((float) (zy * side) + (float) (zx * a)) / len;
                int gx = u.getGridX() + (int) (dx * (u.isWarrior() ? 4f : 12f)),
                        gy = u.getGridY() + (int) (dy * (u.isWarrior() ? 4f : 12f));
                if (
                    gx < 2 ||
                            gy < 2 ||
                            gx >= grid.getGridSize() - 2 ||
                            gy >= grid.getGridSize() - 2 ||
                            grid.getRegion(gx, gy) == null
                ) continue;
                owner.setLandscapeTarget(new Selectable<?>[]{u}, gx, gy, Action.MOVE, false);
                break;
            }
        }
    }

    /** The dead are at the door: nobody is sent out of the house to them. */
    boolean besieged;

    public boolean keepIn(Building b, DeployType type) {
        if (!besieged || !b.getAbilities().hasAbilities(Abilities.REPRODUCE)) return false;
        return (type.ordinal() >= DeployType.PEON.ordinal()
                && type.ordinal() <= DeployType.PEON_TRANSPORT_RUBBER.ordinal());
    }

    LandBuilding tower_site;
    final List<LandBuilding> tower_list = new ArrayList<>();

    /** Two towers by the house, each with a thrower in it: the dead go after whoever walks about and don't climb. */
    void watchtowers(Building house, LandBuilding smithy) {
        if (house == null || house.isDead()) return;
        var template = owner.getRace().getBuildingTemplate(Race.BUILDING_TOWER);
        int have = 0;
        tower_list.clear();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding t && !t.isDead() && t.isPlaced() && t.getTemplate() == template) {
                have++;
                tower_list.add(t);
            }
        for (var b : tower_list) {
            // (an order can change the set)
            if (!b.isComplete() || b.getUnitContainer() == null || b.getUnitContainer().getNumSupplies() > 0) continue;
            Unit best = null;
            float near = 60f * 60f;
            for (var u : free_hands) {
                if (!u.isWarrior() || !u.getAbilities().hasAbilities(Abilities.THROW)) continue;
                float d = far(u, b.getPositionX(), b.getPositionY());
                if (d < near) {
                    near = d;
                    best = u;
                }
            }
            if (best == null) continue;
            if (!(best.getPrimaryController() instanceof EnterController)) owner.setTarget(
                    new Selectable<?>[]{best},
                    b,
                    Action.DEFAULT,
                    false
            );
            free_hands.remove(best);
        }
        if (tower_site != null && !tower_site.isDead() && !tower_site.isComplete()) {
            if (tower_site.isPlaced() || plan.time < tower_wait) {
                raise(tower_site);
                return;
            }
            tower_site = null;
        }
        if (have >= 2 || !owner.canBuild(Race.BUILDING_TOWER)) return;
        var grid = owner.getWorld().getUnitGrid();
        int cx = (house.getGridX() * 2 + smithy.getGridX()) / 3,
                cy = (house.getGridY() * 2 + smithy.getGridY()) / 3;
        for (int r = 3; r <= 14; r++) for (int y = cy - r; y <= cy + r; y++) for (
                                                                                  int x = cx - r; x <= cx + r; x += y == cy - r
                                                                                          || y == cy + r ? 1 : 2 * r
        ) {
            if (
                x < 4 ||
                        y < 4 ||
                        x >= grid.getGridSize() - 4 ||
                        y >= grid.getGridSize() - 4 ||
                        grid.getRegion(x, y) == null
            ) continue;
            if (!LandBuilding.isPlacingLegal(grid, template, x, y) || !roomy(grid, template, x, y)) continue;
            tower_site = (LandBuilding) template.create(owner, x, y);
            tower_wait = plan.time + 60f;
            raise(tower_site);
            return;
        }
    }

    float tower_wait, next_towers;

    static boolean on(Unit u, LandBuilding site) {
        return ((u.getPrimaryController() instanceof RepairController r && r.getBuilding() == site) ||
                (u.getPrimaryController() instanceof PlaceBuildingController p && p.getBuilding() == site));
    }

    void raise(LandBuilding site) {
        int lack = 5;
        for (var u : free_hands) if (!u.isWarrior() && on(u, site)) lack--;
        for (; lack > 0; lack--) {
            Unit best = null;
            float near = 45f * 45f;
            for (var u : free_hands) {
                if (u.isWarrior() || u.getPrimaryController() instanceof EnterController || on(u, site)) continue;
                float d = far(u, site.getPositionX(), site.getPositionY());
                if (d < near) {
                    near = d;
                    best = u;
                }
            }
            if (best == null) return;
            owner.setTarget(new Selectable<?>[]{best}, site, Action.DEFAULT, false);
            free_hands.remove(best);
        }
    }

    float next_arms;

    void arm(LandBuilding smithy, DeployType type, Class<?> weapon, int[] hands) {
        var store = smithy.getSupplyContainer(weapon);
        int n = store == null ? 0 : Math.min(store.getNumSupplies(), hands[0]);
        if (n <= 0) return;
        hands[0] -= n;
        owner.deployUnits(smithy, type, n);
    }

    static float far(Selectable<?> s, float x, float y) {
        float dx = s.getPositionX() - x,
                dy = s.getPositionY() - y;
        return dx * dx + dy * dy;
    }

    // ------------------------------------------------------------------ /the dead

    void cast(float time) {
        var chief = owner.getChieftain();
        if (
            chief == null ||
                    chief.isDead() ||
                    chief.isMounted() ||
                    chief.getCurrentController() instanceof MagicController
        ) return;
        if (chief.getCurrentController() instanceof StunController) return;
        boolean any = false;
        for (int i = 1; i < RacesResources.NUM_MAGIC; i++) any |= chief.canDoMagic(i);
        if (!any) return;
        int foes = 0,
                foes_near = 0,
                foes_12 = 0,
                houses = 0,
                friends = 0;
        var filter = new FindOccupantFilter<>(
                chief.getPositionX(),
                chief.getPositionY(),
                30f,
                chief,
                Selectable.genericClass()
        );
        owner.getWorld().getUnitGrid().scan(filter, chief.getGridX(), chief.getGridY());
        for (Selectable<?> s : filter.getResult()) {
            if (s.isDead()) continue;
            float dx = s.getPositionX() - chief.getPositionX(),
                    dy = s.getPositionY() - chief.getPositionY(),
                    d2 = dx * dx + dy * dy;
            if (owner.isEnemy(s.getOwner())) {
                if (s instanceof Unit) {
                    foes++;
                    if (d2 < 400f) foes_near++;
                    if (d2 < 169f) foes_12++;
                } else if (d2 < 400f) houses++;
            } else if (s.getOwner() == owner && s instanceof Unit u && u.isWarrior() && d2 < 400f) friends++;
        }
        if (foes == 0 && houses == 0) return;
        boolean own = ElementalTribe.of(owner);
        boolean pressed = chief.getHitPoints() * 2 < chief.getEffectiveMaxHitPoints(); // (hurt: spend what there is)
        int pick = -1;
        if (chief.canDoMagic(RacesResources.INDEX_MAGIC_ELEMENT) && (foes_12 >= 4 || (pressed && foes_12 >= 2)))
            pick = RacesResources.INDEX_MAGIC_ELEMENT;
        else if (
            own &&
                    chief.canDoMagic(1) &&
                    (foes_near >= 5 || (foes_near >= 2 && houses > 0) || (pressed && foes_near >= 2))
        ) pick = 1;
        else if (chief.canDoMagic(2) && foes_near >= (own ? 6 : 9)) pick = 2;
        else if (
            chief.canDoMagic(RacesResources.INDEX_MAGIC_GUARD) &&
                    friends >= 5 &&
                    foes >= 5 &&
                    (foes >= friends || pressed)
        ) pick = RacesResources.INDEX_MAGIC_GUARD;
        else if (chief.canDoMagic(RacesResources.INDEX_MAGIC_RALLY) && friends >= 6 && (foes >= 4 || houses > 0))
            pick = RacesResources.INDEX_MAGIC_RALLY;
        else if (chief.canDoMagic(RacesResources.INDEX_MAGIC_GUARD) && friends >= 8 && foes >= 6)
            pick = RacesResources.INDEX_MAGIC_GUARD;
        if (pick < 0) return;
        chief.doMagic(pick, false);
        next_cast = time + 5f;
    }

    // ------------------------------------------------------------------ with the plan (every 4 s)

    /** True while the tribe should not spend on lesser things. */
    public boolean tick(LandBuilding armory, float time, boolean saving) {
        float pace = pace();
        if (time >= next_chief && time >= 270f * pace) {
            next_chief = time + 20f;
            chieftain();
        }
        ground.tick(armory, time, saving || craft_hold);
        city.tick(armory, time, saving);
        fund(armory, time);
        // among islands a second ship waits on the Fleet, and that on gold: what the island hasn't got the market gives
        if (
            plan.sea &&
                    owner.getUpgradeLevel(ResearchContainer.FLEET) == 0 &&
                    !owner.isResearching(ResearchContainer.FLEET) &&
                    !owner.isLocked(Unlocks.upgrade(ResearchContainer.FLEET)) &&
                    Shipyard.any(owner)
        ) {
            if (
                time >= plan.next_site[Race.BUILDING_MARKET] && !owner.isLocked(Unlocks.building(Race.BUILDING_MARKET))
            ) plan.buildNear(armory, Race.BUILDING_MARKET);
            if (time >= next_trade) {
                next_trade = time + 8f;
                raise(armory, ResearchContainer.getCost(ResearchContainer.FLEET, 0, owner));
            }
        }
        if (saving) return true;
        if (
            time >= SHRINE_TIME * pace &&
                    time >= plan.next_site[Race.BUILDING_SHRINE] &&
                    !owner.isLocked(Unlocks.building(Race.BUILDING_SHRINE))
        ) plan.buildNear(armory, Race.BUILDING_SHRINE);
        if (
            time >= MARKET_TIME * pace &&
                    time >= plan.next_site[Race.BUILDING_MARKET] &&
                    !owner.isLocked(Unlocks.building(Race.BUILDING_MARKET))
        ) plan.buildNear(armory, Race.BUILDING_MARKET);
        // (a dock teaches bridges, on land too when one would shorten the way)
        if (
            ground.wants_bridge &&
                    owner.getUpgradeLevel(ResearchContainer.BRIDGES) == 0 &&
                    time >= plan.next_site[Race.BUILDING_DOCK] &&
                    !owner.isLocked(Unlocks.building(Race.BUILDING_DOCK))
        ) {
            // (the shore can be too far from the armory for the plan's own search: then where the bridge is to begin)
            var dock = plan.sites[Race.BUILDING_DOCK];
            if (
                (dock == null || dock.isDead()) && !plan.has(Race.BUILDING_DOCK) && owner.canBuild(Race.BUILDING_DOCK)
            ) {
                var at = ground.dockSite(armory);
                if (at != null) plan.sites[Race.BUILDING_DOCK] = at;
            }
            plan.buildNear(armory, Race.BUILDING_DOCK);
        }
        if (time >= next_trade && time >= MARKET_TIME * pace) {
            next_trade = time + 8f;
            trade(armory);
        }
        return masters(armory, time);
    }

    // ------------------------------------------------------------------ saving for a god

    final int[] goal = new int[ExtendedResources.NUM_STORES]; // what the next step towards a god takes
    float fund_since = -1f,
            fund_rest;
    boolean fund;

    /**
     * True while the tribe puts its gold and crystal by for the next step towards a god: no elites, race troops or
     * crystal weapons meanwhile.
     */
    public boolean saves() {
        return fund;
    }

    /**
     * The way to a god is long - two researches, weapons of diamond, the god's own price - and the finer troops ate
     * the gold before it ever got there. A tribe with diamonds and an army on its feet saves for one step at a time.
     */
    void fund(LandBuilding armory, float time) {
        fund = false;
        for (int i = 0; i < goal.length; i++) goal[i] = 0;
        if (time < 420f * pace() || time < fund_rest || ground.alarm() > 1) {
            fund_since = -1f;
            return;
        }
        GodContainer god = null;
        boolean forge = false;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()) {
                int id = ((BuildingTemplate) b.getTemplate()).getTemplateID();
                if (id == Race.BUILDING_FORGE) forge = true;
                if (id != Race.BUILDING_HALL) continue;
                if (
                    b.getDeployContainer(DeployType.MINOR_GOD) instanceof GodContainer a &&
                            !a.isLocked() &&
                            !a.isTaken()
                ) god = a;
                else if (
                    time >= ExtendedAIPlan.MAJOR_GOD_TIME * pace() * 0.8f &&
                            b.getDeployContainer(DeployType.MAJOR_GOD) instanceof GodContainer c &&
                            !c.isLocked() &&
                            !c.isTaken()
                ) god = c;
                if (god != null && god.isWorking()) god = null;
            }
        if (god == null || !forge) {
            fund_since = -1f;
            return;
        }
        int diamonds = plan.stock(armory, ExtendedResources.STORES[ExtendedResources.DIAMOND]),
                blades = plan.stock(armory, DiamondWeapon.class);
        int gems = god.getCost()[ExtendedResources.DIAMOND] + 2 * Math.max(0,
                god.getWeapons() - blades) + (owner.getUpgradeLevel(ResearchContainer.DIAMOND_CRAFT) == 0 &&
                        !owner.isResearching(ResearchContainer.DIAMOND_CRAFT) ? 3 : 0);
        if (diamonds < gems && plan.near[4] == 0) {
            fund_since = -1f;
            return;
        } // (none to be had: they aren't sold)
        count();
        if (warriors < 14) {
            fund_since = -1f;
            return;
        }
        int up = owner.getUpgradeLevel(
                ResearchContainer.CRYSTAL_CRAFT) == 0 ? ResearchContainer.CRYSTAL_CRAFT : owner.getUpgradeLevel(
                        ResearchContainer.DIAMOND_CRAFT) == 0 ? ResearchContainer.DIAMOND_CRAFT : -1;
        if (up >= 0) {
            if (owner.isLocked(Unlocks.upgrade(up)) || owner.getResearchCap(up) <= 0) {
                fund_since = -1f;
                return;
            }
            if (!owner.isResearching(up)) {
                int[] c = ResearchContainer.getCost(up, 0, owner);
                for (int i = 0; i < c.length; i++) goal[i] = c[i];
            }
        } else {
            int[] c = god.getCost();
            for (int i = 0; i < c.length && i < goal.length; i++) goal[i] = c[i];
            int lack = god.getWeapons() - blades;
            if (lack > 0 && armory.getDeployContainer(DeployType.CRAFT_DIAMOND) instanceof CraftContainer w) {
                int[] e = w.getCost();
                for (int i = 0; i < e.length && i < goal.length; i++) goal[i] += e[i] * lack;
            }
        }
        if (fund_since < 0f) fund_since = time;
        if (time - fund_since > 300f) {
            fund_since = -1f;
            fund_rest = time + 120f;
            return;
        }
        fund = true;
        for (int i = 0; i < goal.length; i++) dig[i] = goal[i] > plan.stock(armory, ExtendedResources.STORES[i]);
    }

    final boolean[] dig = new boolean[ExtendedResources.NUM_STORES];

    float craft_since = -1f,
            craft_rest;
    boolean craft_hold;
    static final int[] MASTERS = {ResearchContainer.CRYSTAL_CRAFT, ResearchContainer.DIAMOND_CRAFT},
            BRIDGES_FIRST = {ResearchContainer.BRIDGES, ResearchContainer.CRYSTAL_CRAFT, ResearchContainer.DIAMOND_CRAFT};

    /**
     * Crystal and diamond weapons - and with them the raiders, the guards and the gods - wait on two researches at
     * the forge that anything else in the queue used to come before. They go first, and when only wood, rock or iron is
     * short the weapon makers stop for a moment.
     */
    boolean masters(LandBuilding armory, float time) {
        boolean hold = false;
        for (int up : ground.wants_bridge ? BRIDGES_FIRST : MASTERS) {
            if (owner.getUpgradeLevel(up) > 0) continue;
            var type = up == ResearchContainer.CRYSTAL_CRAFT ? DeployType.RESEARCH_CRYSTAL_CRAFT : up == ResearchContainer.DIAMOND_CRAFT ? DeployType.RESEARCH_DIAMOND_CRAFT : DeployType.RESEARCH_BRIDGES;
            if (owner.isLocked(Unlocks.upgrade(up)) || owner.getResearchCap(up) <= 0) continue;
            if (owner.isResearching(up)) break;
            LandBuilding forge = null;
            ResearchContainer rc = null;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (
                    s instanceof LandBuilding b &&
                            !b.isDead() &&
                            b.isComplete() &&
                            b.getDeployContainer(type) instanceof ResearchContainer c
                ) {
                    forge = b;
                    rc = c;
                    break;
                }
            if (forge == null) continue;
            if (rc.canAfford()) {
                owner.deployUnits(forge, type, 1);
                break;
            }
            int[] cost = ResearchContainer.getCost(up, 0, owner);
            boolean rare = true;
            for (int i = ExtendedResources.GOLD; i < cost.length; i++) if (
                cost[i] > 0 && plan.stock(armory, ExtendedResources.STORES[i]) < cost[i]
            ) rare = false;
            boolean bridge = up == ResearchContainer.BRIDGES; // (dear: save for longer, and sell for the gold, unless the enemy is at the door)
            if (
                bridge ? time >= craft_rest && ground.alarm() == 0 && (rare || market() != null) : rare
                        && time >= craft_rest
            ) {
                if (craft_since < 0f) craft_since = time;
                if (time - craft_since < (bridge ? 90f : 45f)) {
                    hold = true;
                    fill(armory, cost);
                    if (!rare) raise(armory, cost);
                } else {
                    craft_since = -1f;
                    craft_rest = time + (bridge ? 140f : 100f);
                }
            }
            break;
        }
        if (!hold && craft_hold) craft_since = -1f;
        if (hold != craft_hold) {
            craft_hold = hold;
            owner.setHoldWeapons(hold);
        }
        return hold;
    }

    public static final float SHRINE_TIME = 330f,
            MARKET_TIME = 420f;

    /** A tribe whose own play never got round to a chieftain trains one: half the new spells are his. */
    void chieftain() {
        if (owner.hasActiveChieftain() || owner.isTrainingChieftain() || !owner.canBuildChieftains()) return;
        Building best = null;
        int most = 0;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof LandBuilding b &&
                        !b.isDead() &&
                        b.isComplete() &&
                        b.canBuildChieftain() &&
                        b.getUnitContainer().getNumSupplies() > most
            ) {
                most = b.getUnitContainer().getNumSupplies();
                best = b;
            }
        if (best != null) owner.trainChieftain(best, true);
    }

    // ------------------------------------------------------------------ the market

    /** What the tribe wants in store of each rare good, by ExtendedResources index (0: doesn't care). */
    int keep(int good) {
        return fund && good < goal.length && good > ExtendedResources.GOLD ? Math.max(goal[good], usual(good)) : usual(
                good);
    }

    int usual(int good) {
        int e = ElementalTribe.element(owner);
        boolean own = e != ElementalTribe.NONE,
                vik = ExtendedCombat.isVikings(owner);
        if (e > ElementalTribe.EMBER) switch (good) {
            case ExtendedResources.CRYSTAL:
                return e == ElementalTribe.STORM ? 12 : 4;
            case ExtendedResources.HERBS:
                return e == ElementalTribe.TIDE ? 14 : 0;
            case ExtendedResources.COAL:
                return e == ElementalTribe.STONE ? 10 : 0;
            case ExtendedResources.IRON:
                return e == ElementalTribe.TIDE ? 0 : 10;
            default:
                return 0;
        }
        switch (good) {
            case ExtendedResources.CRYSTAL:
                return own ? (vik ? 14 : 4) : 10;
            case ExtendedResources.HERBS:
                return vik ? 0 : 8;
            case ExtendedResources.COAL:
                return own ? (vik ? 0 : 14) : vik ? 8 : 0;
            case ExtendedResources.IRON:
                return own && vik ? 10 : 0;
        }
        return 0;
    }

    void trade(LandBuilding armory) {
        var market = market();
        if (market == null) return;
        var world = owner.getWorld();
        int gold = plan.stock(armory, ExtendedResources.STORES[ExtendedResources.GOLD]);
        // the scarcest good first, while there is gold to spare for the troops
        int buy = -1;
        float need = 0f;
        for (int g : MarketContainer.GOODS) {
            int keep = keep(g);
            if (keep == 0) continue;
            float lack = 1f - plan.stock(armory, ExtendedResources.STORES[g]) / (float) keep;
            if (
                lack > need &&
                        gold >= MarketContainer.buyPrice(world, g) + (fund && g < goal.length && goal[g] > 0 ? 0 : 4)
            ) {
                need = lack;
                buy = g;
            }
        }
        if (buy >= 0 && need > (fund ? 0.01f : 0.3f)) {
            deal(market, buy, 1);
            return;
        }
        // gold lying about while the makers wait for wood, rock or iron
        if (gold >= 16) for (int g = ExtendedResources.WOOD; g <= ExtendedResources.IRON; g++) if (
            plan.stock(armory, ExtendedResources.STORES[g]) < 8
        ) {
            deal(market, g, gold >= 28 ? 3 : 1);
            return;
        }
        if (gold >= (fund ? 40 : 24)) return;
        // short of gold: sell what piles up
        int sell = -1,
                over = 0;
        for (int g : MarketContainer.GOODS) {
            int spare = plan.stock(armory, ExtendedResources.STORES[g]) - (fund ? Math.max(goal[g],
                    g > ExtendedResources.GOLD ? usual(
                            g) / 2 : 0) + 12 : g == ExtendedResources.WOOD ? 45 : g == ExtendedResources.ROCK ? 40 : g == ExtendedResources.IRON ? 40 : g == ExtendedResources.CHICKEN ? 30 : keep(
                                    g) + 12);
            if (spare > over) {
                over = spare;
                sell = g;
            }
        }
        // (a heap goes in bigger loads: hundreds of wood lay about while the tribe had no gold)
        if (sell >= 0 && over >= MarketContainer.LOT) deal(market, sell, -Math.min(6, 1 + over / 60));
    }

    /** Buys the wood, rock, iron and chicken still missing for a cost, as far as the gold goes. */
    void fill(LandBuilding armory, int[] cost) {
        var market = market();
        if (market == null) return;
        var world = owner.getWorld();
        int spare = plan.stock(armory,
                ExtendedResources.STORES[ExtendedResources.GOLD]) - (cost.length > ExtendedResources.GOLD ? cost[ExtendedResources.GOLD] : 0);
        for (int i = 0; i < ExtendedResources.GOLD && i < cost.length; i++) for (
                                                                                 int lack = cost[i] - plan.stock(armory,
                                                                                         ExtendedResources.STORES[i]); lack > 0; lack -= MarketContainer.LOT
        ) {
            int price = MarketContainer.buyPrice(world, i);
            if (price > spare) break;
            spare -= price;
            deal(market, i, 1);
        }
    }

    /** Sells what is left over beside a cost, for the gold in it. */
    void raise(LandBuilding armory, int[] cost) {
        var market = market();
        if (
            market == null ||
                    cost.length <= ExtendedResources.GOLD ||
                    plan.stock(armory, ExtendedResources.STORES[ExtendedResources.GOLD]) >= cost[ExtendedResources.GOLD]
        ) return;
        int sell = -1,
                over = MarketContainer.LOT - 1;
        for (int g : MarketContainer.GOODS) {
            int spare = plan.stock(armory,
                    ExtendedResources.STORES[g]) - (g < cost.length ? cost[g] : 0) - (g == ExtendedResources.CHICKEN ? 10 : 2);
            if (spare > over) {
                over = spare;
                sell = g;
            }
        }
        if (sell >= 0) deal(market, sell, -1);
    }

    LandBuilding market() {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof LandBuilding b &&
                        !b.isDead() &&
                        b.isComplete() &&
                        ((BuildingTemplate) b.getTemplate()).getTemplateID() == Race.BUILDING_MARKET
            ) return b;
        return null;
    }

    void deal(LandBuilding market, int good, int lots) {
        for (int k = DeployType.MARKET_WOOD.ordinal(); k < DeployType.GIFT_WOOD.ordinal(); k++) if (
            market.getDeployContainer(DeployType.values()[k]) instanceof MarketContainer c &&
                    !c.isGift() &&
                    c.getGood() == good
        ) {
            market.deployUnits(DeployType.values()[k], lots);
            return;
        }
    }

    // ------------------------------------------------------------------ gatherers

    /** How many peons should dig for rare good k (gold crystal herbs coal diamond) when it lies near. */
    public int diggers(int k) {
        boolean own = ElementalTribe.of(owner),
                vik = ExtendedCombat.isVikings(owner);
        int n;
        int e = ElementalTribe.element(owner);
        if (e == ElementalTribe.STORM) n = k == 0 ? 3 : k == 1 ? 3 : k == 4 ? 1 : 0;
        else if (e == ElementalTribe.TIDE) n = k == 0 ? 3 : k == 1 ? 1 : k == 2 ? 3 : k == 4 ? 1 : 0;
        else if (e == ElementalTribe.STONE) n = k == 0 ? 2 : k == 3 ? 3 : k == 4 ? 2 : 1;
        else if (own)
            n = vik ? k == 0 ? 2 : k == 1 ? 3 : k == 4 ? 2 : 0 : k == 0 ? 3 : k == 1 ? 1 : k == 2 ? 2 : k == 3 ? 3 : 1;
        else n = k == 0 ? 3 : k == 1 ? 2 : k == 2 ? (vik ? 0 : 2) : k == 3 ? (vik ? 2 : 0) : 1;
        if (fund && dig[ExtendedResources.GOLD + k]) n += 2;
        return pace() > 1.5f ? Math.min(n, 2) : n;
    }
}
