package com.oddlabs.tt.gamemode.regicide;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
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
 * Regicide (TT2): every tribe starts with its chieftain, and a tribe whose chieftain falls is out. The computer players
 * play it too: a share of their warriors always guards their own chieftain (held, so the AI's own plans can't pull
 * them away - the player's own orders still can), and every 40 s a band of the rest goes for the nearest enemy
 * chieftain. Deterministic.
 */
public final class RegicideModeRules implements GameModeRules {
    private static final float GUARD_SHARE = .35f;
    private static final float HUNT_SHARE = .35f;
    private static final float HUNT_EVERY = 40f;
    private static final float GUARD_REACH = 8f;

    private @NonNull String last_status = "";

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        return player.hasActiveChieftain();
    }

    @Override
    public void onGameStart(@NonNull WorldViewer viewer) {
        Label label = new Label("", Skin.getSkin().getHeadlineFont(), 500, Origin.AT_MIDDLE);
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
        last_status = "";
        for (Player p : world.getPlayers()) {
            if (p.hasActiveChieftain() || p.getPlayerInfo().getTeam() == PlayerInfo.TEAM_NEUTRAL)
                continue;
            Unit chief = new Unit(p, p.getStartX() + 3f, p.getStartY() + 3f, null,
                    p.getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN), "Chieftain", false);
            chief.increaseMagicEnergy(0, 1000);
            chief.increaseMagicEnergy(1, 1000);
            p.setActiveChieftain(chief);
        }
        world.getAnimationManagerGameTime().registerAnimation(new Court(world, status));
    }

    private final class Court implements Animated {
        private final @NonNull World world;
        private final @Nullable Consumer<@NonNull String> status;
        private final List<List<Unit>> guards = new ArrayList<>();
        private float time;
        private float next_guard;
        private float next_hunt = HUNT_EVERY;

        Court(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
            this.world = world;
            this.status = status;
            for (int i = 0; i < world.getPlayers().length; i++)
                guards.add(new ArrayList<>());
        }

        @Override
        public void animate(float t) {
            time += t;
            Player[] players = world.getPlayers();
            if (time >= next_guard) {
                next_guard = time + 3f;
                for (int i = 0; i < players.length; i++)
                    guard(players[i], guards.get(i));
            }
            if (time >= next_hunt) {
                next_hunt = time + HUNT_EVERY;
                for (Player p : players)
                    hunt(p);
            }
            StringBuilder sb = new StringBuilder("Chieftains standing: ");
            int standing = 0;
            for (Player p : players)
                if (p.hasActiveChieftain())
                    standing++;
            sb.append(standing).append(" of ").append(players.length);
            String text = sb.toString();
            if (!text.equals(last_status)) {
                last_status = text;
                if (status != null)
                    status.accept(text);
            }
        }

        private @NonNull List<Unit> warriors(@NonNull Player p) {
            List<Unit> list = new ArrayList<>();
            for (Selectable<?> s : p.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior() && u != p.getChieftain())
                    list.add(u);
            return list;
        }

        /** An AI keeps a share of its warriors by its chieftain. */
        private void guard(@NonNull Player p, @NonNull List<Unit> mine) {
            Unit chief = p.getChieftain();
            if (p.getAI() == null || chief == null || chief.isDead()) {
                for (Unit u : mine)
                    u.setObjectiveHold(false);
                mine.clear();
                return;
            }
            mine.removeIf(u -> {
                if (u.isDead() || u.isMounted()) {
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
            all.sort(Comparator.<Unit>comparingDouble(u -> d2(u, chief)).thenComparingInt(
                    Unit::getGridY).thenComparingInt(Unit::getGridX));
            for (int k = 0; k < all.size() && mine.size() < quota; k++) {
                all.get(k).setObjectiveHold(true);
                mine.add(all.get(k));
            }
            List<Unit> go = new ArrayList<>();
            for (Unit u : mine)
                if (!u.isMoving() && d2(u, chief) > GUARD_REACH * GUARD_REACH)
                    go.add(u);
            if (!go.isEmpty()) {
                p.setDirecting(true);
                try {
                    p.setLandscapeTarget(go.toArray(new Selectable<?>[0]), UnitGrid.toGridCoordinate(
                            chief.getPositionX()),
                            UnitGrid.toGridCoordinate(chief.getPositionY()), Action.ATTACK, true);
                } finally {
                    p.setDirecting(false);
                }
            }
        }

        /** An AI sends a band at the nearest enemy chieftain. */
        private void hunt(@NonNull Player p) {
            if (p.getAI() == null || !p.isAlive())
                return;
            Unit target = null;
            float best = Float.MAX_VALUE;
            for (Player e : world.getPlayers()) {
                Unit c = e.getChieftain();
                if (!p.isEnemy(e) || c == null || c.isDead())
                    continue;
                float d = Math.abs(c.getPositionX() - p.getStartX()) + Math.abs(c.getPositionY() - p.getStartY());
                if (d < best) {
                    best = d;
                    target = c;
                }
            }
            if (target == null)
                return;
            List<Unit> free = warriors(p);
            free.removeIf(Unit::isObjectiveHold);
            int n = (int) Math.ceil(free.size() * HUNT_SHARE / (1f - GUARD_SHARE));
            if (n <= 0)
                return;
            final Unit prey = target;
            free.sort(Comparator.<Unit>comparingDouble(u -> d2(u, prey)).thenComparingInt(
                    Unit::getGridY).thenComparingInt(Unit::getGridX));
            p.setTarget(free.subList(0, Math.min(n, free.size())).toArray(new Selectable<?>[0]), prey, Action.ATTACK,
                    true);
        }

        private float d2(@NonNull Selectable<?> a, @NonNull Selectable<?> b) {
            float dx = a.getPositionX() - b.getPositionX(), dy = a.getPositionY() - b.getPositionY();
            return dx * dx + dy * dy;
        }
    }
}
