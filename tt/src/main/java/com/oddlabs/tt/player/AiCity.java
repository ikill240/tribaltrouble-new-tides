package com.oddlabs.tt.player;

import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.behaviour.EnterController;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.model.weapon.ThrowingWeapon;
import com.oddlabs.tt.pathfinder.UnitGrid;

import java.util.ArrayList;
import java.util.List;

// New Tides: a computer tribe doesn't stay at one armory and two quarters for the whole match. While it has
// more hands than work (they used to sit in the quarters by the hundred) its camp grows into a city - more quarters,
// more
// armories that all make weapons and warriors, a ring of towers round everything it owns - and it settles at rich
// deposits
// further out, on its own side of the island, so that the ground between becomes its own.
//
// Works for every kind of AI: it runs with the New Tides plan (AiVariety.tick, every 4 s of game time). AdvancedAI runs
// any
// number of armories by itself; for the others the armories added here are run here.
public final class AiCity {

    static final int COLONY_CLEAR = 24; // grid cells between a new settlement and the tribe's nearest house
    final Player owner;
    final ExtendedAIPlan plan;
    final AiVariety variety;
    final AiGround ground;
    final UnitGrid grid;
    final int size;

    private record Job(LandBuilding site, int id, int hands, float until) {
    }

    final List<Job> jobs = new ArrayList<>();
    final List<Unit> free = new ArrayList<>();
    float next_plan, next_run, next_call;
    int turn, idle_turns;

    public AiCity(Player owner, ExtendedAIPlan plan, AiVariety variety, AiGround ground) {
        this.owner = owner;
        this.plan = plan;
        this.variety = variety;
        this.ground = ground;
        grid = owner.getWorld().getUnitGrid();
        size = grid.getGridSize();
    }

    static int dist2(int ax, int ay, int bx, int by) {
        int dx = ax - bx,
                dy = ay - by;
        return dx * dx + dy * dy;
    }

    static int id(LandBuilding b) {
        return ((BuildingTemplate) b.getTemplate()).getTemplateID();
    }

    /** How far the city has got: 0 for the first minutes, then a step every few minutes (slower for the easy AIs). */
    public int stage(float time) {
        float pace = variety.pace();
        float t = time - 330f * pace;
        int s = t < 0f ? 0 : 1 + (int) (t / (170f * pace));
        return Math.min(s, pace > 1.5f ? 3 : pace > 1.1f ? 6 : 10);
    }

    final List<LandBuilding> quarters = new ArrayList<>(),
            armories = new ArrayList<>(),
            towers = new ArrayList<>(),
            houses = new ArrayList<>();

    void count() {
        quarters.clear();
        armories.clear();
        towers.clear();
        houses.clear();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced()) {
                int id = id(b);
                if (id == Race.BUILDING_TOWER) towers.add(b);
                else if (id != Race.BUILDING_PALISADE && id != Race.BUILDING_BRIDGE) {
                    houses.add(b);
                    if (id == Race.BUILDING_QUARTERS) quarters.add(b);
                    else if (id == Race.BUILDING_ARMORY) armories.add(b);
                }
            }
    }

    static int people(LandBuilding b) {
        return b.isComplete() && b.getUnitContainer() != null ? b.getUnitContainer().getNumSupplies() : 0;
    }

    /** Hands that sit in the houses with nothing to do. */
    int spare() {
        int n = 0;
        for (var q : quarters) n += Math.max(0, people(q) - 14);
        for (var a : armories) n += Math.max(0, people(a) - 24);
        return n;
    }

    /**
     * Is the tribe near its limit of people? Before that every hand in the quarters is worth more there (more people
     * inside, more children) and every warrior at the front.
     */
    public static boolean grown(Player p, float share) {
        var c = p.getUnitCountContainer();
        return c.getNumSupplies() >= share * Math.min(p.getUnitCap(), 600);
    }

    public void tick(LandBuilding armory, float time, boolean saving) {
        crew(time);
        if (time >= next_run) {
            next_run = time + 8f;
            run(armory, time);
        }
        if (saving || time < next_plan) return;
        next_plan = time + 12f;
        int stage = stage(time);
        if (stage == 0 || !grown(owner, 0.7f)) return;
        count();
        if (owner.buildingsUsed() + 2 >= owner.buildingLimit()) return;
        int busy_house = 0,
                busy_tower = 0;
        for (var j : jobs)
            if (j.id() == Race.BUILDING_TOWER) busy_tower++;
            else busy_house++;
        int spare = spare();
        // (a tribe that has work for everybody builds on more slowly, with its woodcutters)
        boolean slow = spare < 25;
        if (slow && ++idle_turns % 5 != 0) return;
        int want_a = 1 + Math.min(4, (stage + 1) / 2),
                want_q = 2 + Math.min(3, stage / 2),
                want_t = 3 + 2 * stage;
        if (busy_house == 0 && (spare >= 60 || slow)) {
            boolean armory_next = armories.size() < want_a && (armories.size() - 1 <= quarters.size() - 2
                    || quarters.size() >= want_q);
            if (armory_next || quarters.size() < want_q) {
                int id = armory_next ? Race.BUILDING_ARMORY : Race.BUILDING_QUARTERS;
                if (owner.canBuild(id)) {
                    // every other armory goes to a deposit further out: the tribe takes the island step by step
                    int[] at = null;
                    boolean colony = armory_next && armories.size() % 2 == 1;
                    if (colony) at = colony(armory);
                    var site = at != null ? site(id, at[0], at[1], 0, 14, armory.getIslandId()) : null;
                    if (site == null) site = site(id, armory.getGridX(), armory.getGridY(), 9, 34,
                            armory.getIslandId());
                    if (site != null) {
                        jobs.add(new Job(site, id, 8, time + 200f));
                        next_call = 0f;
                    }
                }
            }
        }
        if (busy_tower < (stage >= 4 ? 2 : 1) && towers.size() < want_t && owner.canBuild(Race.BUILDING_TOWER)) {
            var site = towerSite(armory);
            if (site != null) {
                jobs.add(new Job(site, Race.BUILDING_TOWER, 5, time + 150f));
                next_call = 0f;
            }
        }
    }

    // ------------------------------------------------------------------ where

    /** The nearest legal place for a building round (cx, cy), with room to walk between the houses if there is any. */
    LandBuilding site(int id, int cx, int cy, int from, int to, int island) {
        var template = owner.getRace().getBuildingTemplate(id);
        for (int pass = 0; pass < 2; pass++) for (int r = from; r <= to; r++) for (
                                                                                   int y = cy - r; y <= cy + r; y++
        ) for (int x = cx - r; x <= cx + r; x += r == 0 || y == cy - r || y == cy + r ? 1 : 2 * r) {
            if (
                x < 5 ||
                        y < 5 ||
                        x >= size - 5 ||
                        y >= size - 5 ||
                        grid.getRegion(x, y) == null ||
                        grid.getIslandId(x, y) != island
            ) continue;
            if (
                !LandBuilding.isPlacingLegal(grid, template, x, y) ||
                        (pass == 0 && !AiVariety.roomy(grid, template, x, y))
            ) continue;
            return (LandBuilding) template.create(owner, x, y);
        }
        return null;
    }

    /** The richest ground a good way from the houses, nearer to us than to any enemy, or null. */
    int[] colony(LandBuilding armory) {
        int c = AiGround.C,
                n = (size + c - 1) / c,
                island = armory.getIslandId();
        var foes = new ArrayList<int[]>();
        for (var p : owner.getWorld().getPlayers())
            if (p != null && owner.isEnemy(p) && p.isAlive()) foes.add(ground.seatOf(p));
        float best = 0f;
        int[] at = null;
        for (int sy = 3; sy < n - 3; sy += 3) for (int sx = 3; sx < n - 3; sx += 3) {
            int gx = sx * c + c / 2,
                    gy = sy * c + c / 2;
            if (
                gx >= size || gy >= size || grid.getRegion(gx, gy) == null || grid.getIslandId(gx, gy) != island
            ) continue;
            int own = Integer.MAX_VALUE;
            for (var h : houses) own = Math.min(own, dist2(h.getGridX(), h.getGridY(), gx, gy));
            if (own < COLONY_CLEAR * COLONY_CLEAR || own > 110 * 110) continue;
            int home = dist2(armory.getGridX(), armory.getGridY(), gx, gy);
            boolean theirs = false;
            for (var f : foes) {
                int d = dist2(f[0], f[1], gx, gy);
                if (d * 2 < home * 3 || d < 50 * 50) {
                    theirs = true;
                    break;
                }
            }
            if (theirs) continue;
            float v = ground.ore(sx, sy, 3);
            if (v < 6f) continue;
            v -= (float) Math.sqrt(own) * 0.12f;
            if (v > best) {
                best = v;
                at = new int[]{gx, gy};
            }
        }
        return at;
    }

    /**
     * The next tower: by a settlement that has none yet, else on the ring round the city where it is most open,
     * the side the enemies live on first.
     */
    LandBuilding towerSite(LandBuilding armory) {
        for (var h : houses) {
            int id = id(h);
            if ((id != Race.BUILDING_ARMORY && id != Race.BUILDING_QUARTERS) || !h.isComplete()) continue;
            boolean guarded = false;
            for (var t : towers)
                if (dist2(t.getGridX(), t.getGridY(), h.getGridX(), h.getGridY()) < 15 * 15) {
                    guarded = true;
                    break;
                }
            if (!guarded) {
                var s = site(Race.BUILDING_TOWER, h.getGridX(), h.getGridY(), 6, 12, h.getIslandId());
                if (s != null) return s;
            }
        }
        float cx = 0f,
                cy = 0f;
        int k = 0;
        for (var h : houses)
            if (dist2(h.getGridX(), h.getGridY(), armory.getGridX(), armory.getGridY()) < 45 * 45) {
                cx += h.getGridX();
                cy += h.getGridY();
                k++;
            }
        if (k == 0) return null;
        cx /= k;
        cy /= k;
        float far = 8f;
        for (var h : houses) {
            float d = (float) Math.sqrt(dist2(h.getGridX(), h.getGridY(), (int) cx, (int) cy));
            if (d < 45f && d > far) far = d;
        }
        var foes = new ArrayList<Double>();
        for (var p : owner.getWorld().getPlayers())
            if (p != null && owner.isEnemy(p) && p.isAlive()) {
                var f = ground.seatOf(p);
                foes.add(StrictMath.atan2(f[1] - cy, f[0] - cx));
            }
        float best = -1f;
        int bx = 0,
                by = 0;
        for (int i = 0; i < 24; i++) {
            double a = (2 * Math.PI * i) / 24;
            int x = (int) (cx + StrictMath.cos(a) * (far + 7f)),
                    y = (int) (cy + StrictMath.sin(a) * (far + 7f));
            if (
                x < 6 ||
                        y < 6 ||
                        x >= size - 6 ||
                        y >= size - 6 ||
                        grid.getRegion(x, y) == null ||
                        grid.getIslandId(x, y) != armory.getIslandId()
            ) continue;
            int near = Integer.MAX_VALUE;
            for (var t : towers) near = Math.min(near, dist2(t.getGridX(), t.getGridY(), x, y));
            if (near < 9 * 9) continue;
            float v = Math.min(30f, (float) Math.sqrt(near));
            for (double f : foes) {
                double d = Math.abs(f - a);
                while (d > Math.PI) d = Math.abs(d - 2 * Math.PI);
                if (d < 1.0) {
                    v += 12f;
                    break;
                }
            }
            if (v > best) {
                best = v;
                bx = x;
                by = y;
            }
        }
        return best < 0f ? null : site(Race.BUILDING_TOWER, bx, by, 0, 6, armory.getIslandId());
    }

    // ------------------------------------------------------------------ hands

    static boolean on(Unit u, LandBuilding site) {
        return ((u.getPrimaryController() instanceof RepairController r && r.getBuilding() == site) ||
                (u.getPrimaryController() instanceof PlaceBuildingController p && p.getBuilding() == site));
    }

    void crew(float time) {
        for (int i = jobs.size() - 1; i >= 0; i--) {
            var b = jobs.get(i).site;
            if (b.isDead() || (b.isPlaced() && b.isComplete()) || time > jobs.get(i).until) jobs.remove(i);
        }
        if (jobs.size() == 0) return;
        free.clear();
        int cutters = 0;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (
                !(s instanceof Unit u) || u.isDead() || u.isMounted() || !u.getAbilities().hasAbilities(Abilities.BUILD)
            ) continue;
            var c = u.getPrimaryController();
            if (c instanceof GatherController<?> g) {
                if (g.getSupplyType() != TreeSupply.class || ++cutters <= 6) continue;
                free.add(u);
            } else if (
                c instanceof IdleController ||
                        c instanceof EnterController ||
                        c instanceof RepairController ||
                        c instanceof PlaceBuildingController
            ) free.add(u);
        }
        int lack_all = 0;
        for (var job : jobs) {
            int lack = job.hands();
            for (var u : free) if (on(u, job.site())) lack--;
            for (; lack > 0; lack--) {
                Unit best = null;
                int near = 70 * 70;
                for (var u : free) {
                    var c = u.getPrimaryController();
                    if (
                        c instanceof RepairController ||
                                c instanceof PlaceBuildingController ||
                                u.getIslandId() != job.site().getIslandId()
                    ) continue;
                    int d = dist2(u.getGridX(), u.getGridY(), job.site().getGridX(), job.site().getGridY());
                    if (d < near) {
                        near = d;
                        best = u;
                    }
                }
                if (best == null) break;
                owner.setTarget(new Selectable<?>[]{best}, job.site(), Action.DEFAULT, false);
                free.remove(best);
            }
            lack_all += lack;
        }
        // nobody about: call some out of the fullest house
        if (lack_all > 0 && time >= next_call) {
            next_call = time + 12f;
            count();
            LandBuilding full = null;
            int most = 0;
            for (var q : quarters) {
                int n = people(q) - 14;
                if (n > most) {
                    most = n;
                    full = q;
                }
            }
            if (full == null) for (var a : armories) {
                int n = people(a) - 24;
                if (n > most) {
                    most = n;
                    full = a;
                }
            }
            if (full != null) owner.deployUnits(full, DeployType.PEON, Math.min(Math.min(lack_all, most), 12));
        }
    }

    // ------------------------------------------------------------------ after a defeat

    float next_refuge = 150f;

    /**
     * No armory (left). With a house and no hands, or with hands and no house, most AIs just stood there until
     * somebody came for them. Hands put up quarters again where they are; warriors alone go down fighting.
     */
    public void refuge(float time) {
        if (time < next_refuge) return;
        next_refuge = time + 15f;
        count();
        for (var h : houses) {
            int id = id(h);
            if (id == Race.BUILDING_QUARTERS || id == Race.BUILDING_ARMORY) return;
        } // (standing or going up: the AI goes on from there)
        var hands = new ArrayList<Selectable<?>>();
        var men = new ArrayList<Selectable<?>>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted()) {
                if (u.getAbilities().hasAbilities(Abilities.BUILD)) hands.add(u);
                else if (u.isWarrior() && u.getPrimaryController() instanceof IdleController) men.add(u);
            }
        if (hands.size() >= 2) {
            if (refuge != null && !refuge.isDead() && time < refuge_until) return;
            refuge = null;
            var lead = hands.get(0);
            if (owner.canBuild(Race.BUILDING_QUARTERS)) refuge = site(
                    Race.BUILDING_QUARTERS,
                    lead.getGridX(),
                    lead.getGridY(),
                    2,
                    40,
                    lead.getIslandId()
            );
            if (refuge == null) return;
            refuge_until = time + 120f;
            owner.setTarget(hands.toArray(new Selectable<?>[0]), refuge, Action.DEFAULT, false);
        } else if (men.size() > 0) {
            var foe = owner.findNearestEnemy(men.get(0).getGridX(), men.get(0).getGridY());
            if (foe != null) owner.setLandscapeTarget(
                    men.toArray(new Selectable<?>[0]),
                    foe.getGridX(),
                    foe.getGridY(),
                    Action.ATTACK,
                    true
            );
        }
    }

    LandBuilding refuge;
    float refuge_until;

    // ------------------------------------------------------------------ the armories the AI itself doesn't run

    static final Class<? extends ThrowingWeapon> ROCK = RockAxeWeapon.class,
            IRON = IronAxeWeapon.class,
            RUBBER = RubberAxeWeapon.class;

    void run(LandBuilding main, float time) {
        var ai = owner.getAI();
        if (ai == null || ai.brain() instanceof AdvancedAI) return;
        count();
        if (armories.size() < 2) return;
        var a = armories.get(turn++ % armories.size());
        if (a == main || !a.isComplete()) return;
        int people = people(a);
        if (people < 25) {
            LandBuilding from = null;
            int most = 0;
            for (var q : quarters)
                if (q.getIslandId() == a.getIslandId()) {
                    int n = people(q) - 14;
                    if (n > most) {
                        most = n;
                        from = q;
                    }
                }
            if (from != null) {
                from.setRallyPoint(a);
                owner.deployUnits(from, DeployType.PEON, Math.min(most, 20));
            }
        }
        if (people < 6) return;
        int[] have = owner.getGathererCounts(a); // tree, rock, iron, chicken
        int[] hands = {people - 5};
        dig(a, DeployType.PEON_HARVEST_TREE, 10 - have[0], hands);
        dig(a, DeployType.PEON_HARVEST_IRON, 9 - have[2], hands);
        dig(a, DeployType.PEON_HARVEST_ROCK, 6 - have[1], hands);
        dig(a, DeployType.PEON_HARVEST_RUBBER, 3 - have[3], hands);
        for (Class<? extends ThrowingWeapon> w : List.of(IRON, RUBBER, ROCK)) {
            var store = a.getSupplyContainer(w);
            var bench = a.getBuildSupplyContainer(w);
            if (
                store != null && bench != null && store.getNumSupplies() < 10 && bench.getNumOrders() == 0
            ) a.buildWeapons(w, 10, false);
        }
        call(a, DeployType.RUBBER_WARRIOR, RUBBER, hands);
        call(a, DeployType.IRON_WARRIOR, IRON, hands);
        call(a, DeployType.ROCK_WARRIOR, ROCK, hands);
    }

    void dig(LandBuilding a, DeployType type, int n, int[] hands) {
        n = Math.min(Math.min(n, hands[0]), 4);
        if (n <= 0) return;
        hands[0] -= n;
        owner.deployUnits(a, type, n);
    }

    void call(LandBuilding a, DeployType type, Class<?> weapon, int[] hands) {
        var store = a.getSupplyContainer(weapon);
        int n = store == null ? 0 : Math.min(store.getNumSupplies(), hands[0]);
        if (n <= 0) return;
        hands[0] -= n;
        owner.deployUnits(a, type, n);
    }
}
