package com.oddlabs.tt.gamemode.rampage;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Magic Rampage (TT2): the one-chieftain rule is lifted. Every tribe starts with three chieftains (up to ten can be
 * trained), their magic comes back three times as fast, and Chief's Courage stacks fifteen high. Win as in a standard
 * game. The computer players use their extra chieftains too: every 6 s an idle extra chieftain goes for the nearest
 * enemy near its tribe's army or base. Deterministic.
 */
public final class MagicRampageModeRules implements GameModeRules {
    public static final int CHIEFTAINS = 10;
    private static final int START_CHIEFTAINS = 3;
    private static final float RECHARGE_BOOST = 2f; // on top of the normal recharge: three times as fast
    private static final float HUNT_RADIUS = 45f;

    private @NonNull String last_status = "";

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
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
            int team = p.getPlayerInfo().getTeam();
            if (team == PlayerInfo.TEAM_NEUTRAL || team == World.ZOMBIE_TEAM)
                continue;
            int have = p.getTotalChieftainCount();
            for (int i = have; i < START_CHIEFTAINS; i++) {
                Unit chief = new Unit(p, p.getStartX() + 3f + 2f * i, p.getStartY() + 3f, null,
                        p.getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN), "Chieftain", false);
                for (int m = 0; m < RacesResources.NUM_MAGIC; m++)
                    chief.increaseMagicEnergy(m, 1000);
                if (!p.hasActiveChieftain() || p.getChieftain() == null)
                    p.setActiveChieftain(chief);
                else
                    p.addExtraChieftain(chief);
            }
        }
        world.getAnimationManagerGameTime().registerAnimation(new Surge(world, status));
    }

    private final class Surge implements Animated {
        private final @NonNull World world;
        private final @Nullable Consumer<@NonNull String> status;
        private float time;
        private float next_hunt = 6f;

        Surge(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
            this.world = world;
            this.status = status;
        }

        @Override
        public void animate(float t) {
            time += t;
            int chiefs = 0;
            for (Player p : world.getPlayers()) {
                for (Unit c : chieftains(p)) {
                    chiefs++;
                    for (int m = 0; m < RacesResources.NUM_MAGIC; m++)
                        c.increaseMagicEnergy(m, RECHARGE_BOOST * t);
                }
            }
            if (time >= next_hunt) {
                next_hunt = time + 6f;
                for (Player p : world.getPlayers())
                    hunt(p);
            }
            String text = "Magic Rampage - chieftains on the field: " + chiefs;
            if (!text.equals(last_status)) {
                last_status = text;
                if (status != null)
                    status.accept(text);
            }
        }

        private @NonNull List<Unit> chieftains(@NonNull Player p) {
            List<Unit> list = new ArrayList<>();
            Unit c = p.getChieftain();
            if (c != null && !c.isDead())
                list.add(c);
            list.addAll(p.getExtraChieftains());
            return list;
        }

        /** An AI's idle extra chieftains go for the nearest enemy unit near home. */
        private void hunt(@NonNull Player p) {
            if (p.getAI() == null)
                return;
            for (Unit c : p.getExtraChieftains()) {
                if (c.isMoving() || c.isMounted())
                    continue;
                Unit prey = null;
                float best = HUNT_RADIUS * HUNT_RADIUS;
                for (Player e : world.getPlayers()) {
                    if (!p.isEnemy(e))
                        continue;
                    for (Selectable<?> s : e.getUnits().getSet())
                        if (s instanceof Unit u && !u.isDead() && !u.isMounted()) {
                            float dx = u.getPositionX() - c.getPositionX(), dy = u.getPositionY() - c.getPositionY();
                            float d = dx * dx + dy * dy;
                            if (d < best) {
                                best = d;
                                prey = u;
                            }
                        }
                }
                if (prey != null)
                    p.setLandscapeTarget(new Selectable<?>[]{c}, UnitGrid.toGridCoordinate(prey.getPositionX()),
                            UnitGrid.toGridCoordinate(prey.getPositionY()), Action.ATTACK, true);
            }
        }
    }
}
