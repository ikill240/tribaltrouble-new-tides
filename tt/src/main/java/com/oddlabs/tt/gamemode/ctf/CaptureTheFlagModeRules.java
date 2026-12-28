package com.oddlabs.tt.gamemode.ctf;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.SceneryModel;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.behaviour.AttackController;
import com.oddlabs.tt.model.behaviour.Controller;
import com.oddlabs.tt.model.behaviour.HuntController;
import com.oddlabs.tt.model.behaviour.WalkController;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Capture the Flag (TT2): every team has a totem flag at its home. A unit that touches an enemy flag picks it up and
 * carries it; bring it to your own flag while yours stands at home and your team scores. A carrier who falls drops
 * the flag where he fell; its own team takes it home by touching it. First team to three captures wins - and a team
 * wiped out is out as usual.
 * <p>
 * The computer players play it: a share of their warriors guards their own flag (held there, out of their AI's reach),
 * every 30 s a raiding band goes for the nearest enemy flag, a carrier heads straight home, and anyone near their own
 * dropped flag takes it back. Deterministic (fixed order, game time).
 */
public final class CaptureTheFlagModeRules implements GameModeRules {
    public static final int CAPTURES_TO_WIN = 3;
    private static final float TOUCH = 2.5f;
    private static final float GUARD_SHARE = .25f;
    private static final float RAID_SHARE = .35f;
    private static final float RAID_EVERY = 30f;
    private static final float GUARD_REACH = 9f;
    private static final int FLAG_SPRITE = 2;

    private int winning_team = PlayerInfo.TEAM_NEUTRAL;
    private @NonNull String last_status = "";
    private final @NonNull List<@NonNull Flag> flags = new ArrayList<>();

    /** One team's flag. */
    public static final class Flag {
        final int team;
        final float home_x, home_y;
        float x, y;
        @Nullable
        Unit carrier;
        int captures;
        @Nullable
        SceneryModel model;

        Flag(int team, float x, float y) {
            this.team = team;
            this.home_x = this.x = x;
            this.home_y = this.y = y;
        }

        public int getTeam() {
            return team;
        }

        public float getX() {
            return x;
        }

        public float getY() {
            return y;
        }

        public boolean isHome() {
            return carrier == null && x == home_x && y == home_y;
        }

        public @Nullable Unit getCarrier() {
            return carrier;
        }

        public int getCaptures() {
            return captures;
        }
    }

    public @NonNull List<@NonNull Flag> getFlags() {
        return flags;
    }

    public int getWinningTeam() {
        return winning_team;
    }

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        if (winning_team != PlayerInfo.TEAM_NEUTRAL)
            return player.getPlayerInfo().getTeam() == winning_team;
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
    }

    @Override
    public void onGameStart(@NonNull WorldViewer viewer) {
        Label label = new Label("", Skin.getSkin().getHeadlineFont(), 560, Origin.AT_MIDDLE);
        label.setPos((viewer.getGUIRoot().getWidth() - label.getWidth()) / 2, 10);
        viewer.getGUIRoot().addChild(label);
        onWorldStart(viewer.getWorld(), label::setText);
    }

    @Override
    public @NonNull String describe() {
        return last_status;
    }

    @Override
    public void onWorldStart(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
        winning_team = PlayerInfo.TEAM_NEUTRAL;
        last_status = "";
        flags.clear();
        float center = world.getHeightMap().getMetersPerWorld() / 2f;
        for (Player p : world.getPlayers()) {
            int team = p.getPlayerInfo().getTeam();
            if (team == PlayerInfo.TEAM_NEUTRAL || team == World.ZOMBIE_TEAM || flagOf(team) != null)
                continue;
            // the team's first player's start, a little towards the middle (out of the buildings)
            float dx = center - p.getStartX(), dy = center - p.getStartY();
            float d = Math.max(1f, (float) Math.sqrt(dx * dx + dy * dy));
            Flag f = new Flag(team, p.getStartX() + 12f * dx / d, p.getStartY() + 12f * dy / d);
            f.model = new SceneryModel(world, f.x, f.y, 0f, 1f, world.getRacesResources().getTreasures()[FLAG_SPRITE],
                    2f, false, "Flag of team " + (team + 1));
            flags.add(f);
        }
        world.getAnimationManagerGameTime().registerAnimation(new Referee(world, status));
    }

    private @Nullable Flag flagOf(int team) {
        for (Flag f : flags)
            if (f.team == team)
                return f;
        return null;
    }

    private final class Referee implements Animated {
        private final @NonNull World world;
        private final @Nullable Consumer<@NonNull String> status;
        private final List<List<Unit>> guards = new ArrayList<>();
        private float time;
        private float next_check;
        private float next_guard;
        private float next_raid = RAID_EVERY;

        Referee(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
            this.world = world;
            this.status = status;
            for (int i = 0; i < world.getPlayers().length; i++)
                guards.add(new ArrayList<>());
        }

        @Override
        public void animate(float t) {
            time += t;
            if (winning_team != PlayerInfo.TEAM_NEUTRAL || time < next_check)
                return;
            next_check = time + .25f;
            for (Flag f : flags)
                referee(f);
            Player[] players = world.getPlayers();
            if (time >= next_guard) {
                next_guard = time + 3f;
                for (int i = 0; i < players.length; i++)
                    guard(players[i], guards.get(i));
                for (Flag f : flags)
                    carry(f);
            }
            if (world.isExtended())
                for (int i = 0; i < players.length; i++)
                    leadParty(players[i], i);
            if (time >= next_raid) {
                next_raid = time + RAID_EVERY;
                for (Player p : players)
                    raid(p);
            }
            StringBuilder sb = new StringBuilder("Flags:");
            for (Flag f : flags) {
                sb.append("   Team ").append(f.team + 1).append(": ").append(f.captures);
                if (f.carrier != null)
                    sb.append(" [its flag taken]");
                else if (!f.isHome())
                    sb.append(" [its flag dropped]");
            }
            sb.append("  - first to ").append(CAPTURES_TO_WIN);
            if (winning_team != PlayerInfo.TEAM_NEUTRAL)
                sb = new StringBuilder("Team " + (winning_team + 1) + " has captured the flags!");
            String text = sb.toString();
            if (!text.equals(last_status)) {
                last_status = text;
                if (status != null)
                    status.accept(text);
            }
        }

        private void referee(@NonNull Flag f) {
            if (f.carrier != null) {
                Unit c = f.carrier;
                if (c.isDead() || c.isMounted()) {
                    c.setObjectiveHold(false);
                    f.carrier = null; // dropped where he fell
                } else {
                    move(f, c.getPositionX(), c.getPositionY());
                    Flag own = flagOf(c.getOwner().getPlayerInfo().getTeam());
                    if (own != null && own.isHome() && near(c, own.home_x, own.home_y,
                            world.isExtended() ? 10.5f : TOUCH + 1.5f)) {
                        own.captures++;
                        c.setObjectiveHold(false);
                        f.carrier = null;
                        move(f, f.home_x, f.home_y);
                        if (own.captures >= CAPTURES_TO_WIN)
                            winning_team = own.team;
                    }
                }
                return;
            }
            // touched: by an enemy, picked up; by its own team away from home, taken back
            Unit toucher = null;
            for (Player p : world.getPlayers()) {
                int team = p.getPlayerInfo().getTeam();
                if (team == PlayerInfo.TEAM_NEUTRAL || team == World.ZOMBIE_TEAM || (team == f.team && f.isHome()))
                    continue;
                for (Selectable<?> s : p.getUnits().getSet())
                    if (s instanceof Unit u && !u.isDead() && !u.isMounted() && near(u, f.x, f.y, TOUCH)
                            && (toucher == null
                                    || u.getGridY() * 4096 + u.getGridX() < toucher.getGridY() * 4096 + toucher.getGridX()))
                        toucher = u;
            }
            if (toucher == null)
                return;
            if (toucher.getOwner().getPlayerInfo().getTeam() == f.team)
                move(f, f.home_x, f.home_y);
            else
                f.carrier = toucher;
            if (world.isExtended() && toucher.getOwner().getAI() != null) {
                toucher.setObjectiveHold(true);
            }
        }

        private void move(@NonNull Flag f, float x, float y) {
            f.x = x;
            f.y = y;
            if (f.model != null && (Math.abs(f.model.getPositionX() - x) > .5f || Math.abs(
                    f.model.getPositionY() - y) > .5f))
                f.model.setPosition(x, y);
        }

        /** A computer player's carrier runs home; anyone near his team's dropped flag picks it back up. */
        private void carry(@NonNull Flag f) {
            Unit c = f.carrier;
            if (c != null) {
                Player p = c.getOwner();
                Flag own = flagOf(p.getPlayerInfo().getTeam());
                if (p.getAI() != null && own != null && (!c.isMoving() || (world.isExtended()
                        && !(c.getCurrentController() instanceof WalkController))))
                    order(p, new Selectable<?>[]{c}, own.home_x, own.home_y, Action.MOVE);
                return;
            }
            if (f.isHome())
                return;
            for (Player p : world.getPlayers()) {
                if (p.getAI() == null || p.getPlayerInfo().getTeam() != f.team)
                    continue;
                Unit best = null;
                float best_d = 30f * 30f;
                for (Selectable<?> s : p.getUnits().getSet())
                    if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior() && d2(u, f.x,
                            f.y) < best_d) {
                                best_d = d2(u, f.x, f.y);
                                best = u;
                            }
                if (best != null)
                    order(p, new Selectable<?>[]{best}, f.x, f.y, Action.MOVE);
            }
        }

        private void order(@NonNull Player p, Selectable<?> @NonNull [] units, float x, float y,
                @NonNull Action action) {
            p.setDirecting(true);
            try {
                p.setLandscapeTarget(units, UnitGrid.toGridCoordinate(x), UnitGrid.toGridCoordinate(y), action, true);
            } finally {
                p.setDirecting(false);
            }
        }

        private @NonNull List<Unit> warriors(@NonNull Player p) {
            List<Unit> list = new ArrayList<>();
            for (Selectable<?> s : p.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior() && u != p.getChieftain())
                    list.add(u);
            return list;
        }

        /** An AI keeps a share of its warriors by its team's flag. */
        private void guard(@NonNull Player p, @NonNull List<Unit> mine) {
            Flag own = flagOf(p.getPlayerInfo().getTeam());
            if (p.getAI() == null || own == null) {
                for (Unit u : mine)
                    u.setObjectiveHold(false);
                mine.clear();
                return;
            }
            mine.removeIf(u -> {
                if (u.isDead() || u.isMounted() || u == own.carrier) {
                    u.setObjectiveHold(false);
                    return true;
                }
                return false;
            });
            List<Unit> all = warriors(p);
            int quota = (int) (all.size() * GUARD_SHARE);
            while (mine.size() > quota)
                mine.removeLast().setObjectiveHold(false);
            all.removeIf(Unit::isObjectiveHold);
            all.sort(Comparator.<Unit>comparingDouble(u -> d2(u, own.home_x, own.home_y)).thenComparingInt(
                    Unit::getGridY).thenComparingInt(Unit::getGridX));
            for (int k = 0; k < all.size() && mine.size() < quota; k++) {
                all.get(k).setObjectiveHold(true);
                mine.add(all.get(k));
            }
            List<Unit> go = new ArrayList<>();
            for (Unit u : mine)
                if (!u.isMoving() && d2(u, own.home_x, own.home_y) > GUARD_REACH * GUARD_REACH)
                    go.add(u);
            if (world.isExtended() && own.carrier != null) {
                chase(p, own.carrier);
                return;
            }
            if (!go.isEmpty())
                order(p, go.toArray(new Selectable<?>[0]), own.home_x, own.home_y, Action.ATTACK);
        }

        // ---- New Tides: a party that is sent for the flag, and stays on it until it has it or is beaten.
        // The other orders of the computer tribe used to call the raiders off again within seconds.
        private List<Unit> @Nullable [] parties;
        private Flag[] prizes;

        @SuppressWarnings("unchecked")
        private List<Unit> party(int i) {
            if (parties == null) {
                parties = new List[world.getPlayers().length];
                prizes = new Flag[parties.length];
                for (int k = 0; k < parties.length; k++) {
                    parties[k] = new ArrayList<>();
                }
            }
            return parties[i];
        }

        private static boolean fighting(Unit u) {
            Controller c = u.getCurrentController();
            return (c instanceof HuntController) || (c instanceof AttackController);
        }

        private void disband(int i) {
            for (Unit u : party(i)) {
                if (!carries(u)) {
                    u.setObjectiveHold(false);
                }
            }
            party(i).clear();
            prizes[i] = null;
        }

        private boolean carries(Unit u) {
            for (Flag f : flags) {
                if (f.carrier == u) {
                    return true;
                }
            }
            return false;
        }

        private void sendParty(Player p, Flag prey) {
            int i = 0;
            while (world.getPlayers()[i] != p) {
                i++;
            }
            List<Unit> mine = party(i);
            List<Unit> free = warriors(p);
            int all = free.size();
            int want = Math.max(6, (int) (all * .5f));
            if (all < 8 || mine.size() * 2 >= want) {
                return;
            }
            free.removeIf(Unit::isObjectiveHold);
            if (mine.size() + free.size() < 6) {
                return;
            }
            float hx = p.getStartX();
            float hy = p.getStartY();
            free.sort(Comparator.<Unit>comparingDouble(u -> d2(u, hx,
                    hy)).thenComparingInt(Unit::getGridY).thenComparingInt(Unit::getGridX));
            for (int k = 0; k < free.size() && mine.size() < want; k++) {
                Unit u = free.get(k);
                u.setObjectiveHold(true);
                mine.add(u);
            }
            prizes[i] = prey;
            order(p, mine.toArray(new Selectable<?>[0]), prey.x, prey.y, Action.ATTACK);
        }

        private void leadParty(Player p, int i) {
            List<Unit> mine = party(i);
            if (mine.isEmpty()) {
                return;
            }
            mine.removeIf(u -> {
                if (u.isDead() || u.isMounted()) {
                    u.setObjectiveHold(false);
                    return true;
                }
                return carries(u);
            });
            Flag prey = prizes[i];
            if (p.getAI() == null || !p.isAlive() || mine.size() < 2 || prey == null) {
                disband(i);
                return;
            }
            int team = p.getPlayerInfo().getTeam();
            if (prey.carrier != null) {
                if (prey.carrier.getOwner().getPlayerInfo().getTeam() != team) {
                    disband(i);
                    return;
                }
                // one of ours has it: they walk home with him
                escort(p, mine, prey.carrier);
                return;
            }
            if (prey.isHome() && d2(mine.get(0), p.getStartX(), p.getStartY()) < 30f * 30f && time > next_raid - 3f) {
                disband(i);
                return;
            }
            List<Unit> go = new ArrayList<>();
            Unit first = null;
            Unit second = null;
            float best = 28f * 28f;
            float next_best = best;
            for (Unit u : mine) {
                float d = d2(u, prey.x, prey.y);
                if (d < best) {
                    second = first;
                    next_best = best;
                    first = u;
                    best = d;
                } else if (d < next_best) {
                    second = u;
                    next_best = d;
                }
                if (!u.isMoving() && !fighting(u) && d > 36f) {
                    go.add(u);
                }
            }
            if (!go.isEmpty()) {
                order(p, go.toArray(new Selectable<?>[0]), prey.x, prey.y, Action.ATTACK);
            }
            // close by, the two nearest leave the fight to the others and run for it
            if (first != null) {
                order(p, (second != null ? new Selectable<?>[]{first, second} : new Selectable<?>[]{first}), prey.x,
                        prey.y, Action.MOVE);
            }
        }

        private void escort(Player p, List<Unit> mine, Unit carrier) {
            List<Unit> go = new ArrayList<>();
            for (Unit u : mine) {
                if (!fighting(u) && d2(u, carrier.getPositionX(), carrier.getPositionY()) > 64f) {
                    go.add(u);
                }
            }
            if (!go.isEmpty()) {
                order(p, go.toArray(new Selectable<?>[0]), carrier.getPositionX(), carrier.getPositionY(),
                        Action.ATTACK);
            }
        }

        private void chase(Player p, Unit thief) {
            List<Unit> go = new ArrayList<>();
            for (Unit u : warriors(p)) {
                if (!carries(u) && d2(u, thief.getPositionX(), thief.getPositionY()) < 60f * 60f && (!fighting(u)
                        || d2(u, thief.getPositionX(), thief.getPositionY()) < 400f)) {
                    go.add(u);
                }
            }
            if (go.isEmpty()) {
                return;
            }
            p.setDirecting(true);
            try {
                p.setTarget(go.toArray(new Selectable<?>[0]), thief, Action.ATTACK, true);
            } finally {
                p.setDirecting(false);
            }
        }

        /** An AI sends a band at the nearest enemy flag. */
        private void raid(@NonNull Player p) {
            if (p.getAI() == null || !p.isAlive())
                return;
            int team = p.getPlayerInfo().getTeam();
            Flag target = null;
            float best = Float.MAX_VALUE;
            for (Flag f : flags) {
                if (f.team == team || f.carrier != null)
                    continue;
                float d = Math.abs(f.x - p.getStartX()) + Math.abs(f.y - p.getStartY());
                if (d < best) {
                    best = d;
                    target = f;
                }
            }
            if (target == null)
                return;
            if (world.isExtended()) {
                sendParty(p, target);
                return;
            }
            List<Unit> free = warriors(p);
            free.removeIf(Unit::isObjectiveHold);
            int n = (int) Math.ceil(free.size() * RAID_SHARE / (1f - GUARD_SHARE));
            if (n <= 0)
                return;
            final Flag prey = target;
            free.sort(Comparator.<Unit>comparingDouble(u -> d2(u, prey.x, prey.y)).thenComparingInt(
                    Unit::getGridY).thenComparingInt(Unit::getGridX));
            order(p, free.subList(0, Math.min(n, free.size())).toArray(new Selectable<?>[0]), prey.x, prey.y,
                    Action.ATTACK);
        }
    }

    private static boolean near(@NonNull Unit u, float x, float y, float r) {
        return d2(u, x, y) < r * r;
    }

    private static float d2(@NonNull Unit u, float x, float y) {
        float dx = u.getPositionX() - x, dy = u.getPositionY() - y;
        return dx * dx + dy * dy;
    }
}
