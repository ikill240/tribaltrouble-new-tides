package com.oddlabs.tt.gamemode.zombies;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Zombies (TT2): the dead don't stay down. A player of the dead (added to the world, its own team) owns every risen
 * unit; three seconds after anyone falls - peon, warrior, chieftain or god - it gets up again as a zombie: slow,
 * hard-hitting, and after the nearest of the living. A risen peon or plain warrior is a zombie that only goes for
 * units; a risen special unit (a champion, a race unit, a chieftain, a god..) is a brute that tears down buildings
 * too. More of the dead shamble in from the wilds every 90 s. The last tribe (team) still alive wins - the dead never
 * do. Deterministic (fixed order, the world's random).
 */
public final class ZombieModeRules implements GameModeRules {
    private static final float RISE_SECONDS = 3f;
    private static final float WAVE_SECONDS = 90f;
    private static final float DRIVE_SECONDS = 1.5f;
    private static final float HUNT_RADIUS = 60f;

    private @NonNull String last_status = "";
    /** Skirmish and multiplayer start with a single zombie (patient zero); a campaign island keeps its horde. */
    private boolean campaign_start;

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        if (player.getPlayerInfo().getTeam() == World.ZOMBIE_TEAM)
            return false; // the dead never win
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
    }

    @Override
    public void onGameStart(@NonNull WorldViewer viewer) {
        Label label = new Label("", Skin.getSkin().getHeadlineFont(), 500, Origin.AT_MIDDLE);
        label.setPos((viewer.getGUIRoot().getWidth() - label.getWidth()) / 2, 10);
        viewer.getGUIRoot().addChild(label);
        campaign_start = viewer.getInGameInfo().isCampaign();
        onWorldStart(viewer.getWorld(), label::setText);
        campaign_start = false;
    }

    @Override
    public @NonNull String describe() {
        return last_status;
    }

    @Override
    public void onWorldStart(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
        last_status = "";
        Player dead = world.getZombiePlayer();
        if (dead == null)
            return; // (only a TT2 world has the player of the dead)
        Horde horde = new Horde(world, dead, status, campaign_start);
        world.setFallListener(horde::fell);
        world.getAnimationManagerGameTime().registerAnimation(horde);
    }

    private final class Horde implements Animated {
        private final @NonNull World world;
        private final @NonNull Player dead;
        private final @Nullable Consumer<@NonNull String> status;
        private final List<float[]> rising = new ArrayList<>(); // {seconds left, x, y, brute, race}
        private float time;
        private float drive;
        private float wave_timer = WAVE_SECONDS;
        private int wave;
        private boolean seeded;
        private final boolean campaign;

        Horde(@NonNull World world, @NonNull Player dead, @Nullable Consumer<@NonNull String> status,
                boolean campaign) {
            this.world = world;
            this.dead = dead;
            this.status = status;
            this.campaign = campaign;
        }

        void fell(@NonNull Unit u) {
            if (u.getOwner() == dead || u.isMounted())
                return;
            if ((u.getKilledBy() != dead) && !u.felledPlainly()) {
                return;   // (a chieftain, a god, a special unit or weapon, or magic: he stays down)
            }
            Race race = u.getOwner().getRace();
            UnitTemplate t = u.getTemplate();
            boolean plain = u.getAbilities().hasAbilities(Abilities.HARVEST) || t == race.getUnitTemplate(
                    Race.UNIT_WARRIOR_ROCK)
                    || t == race.getUnitTemplate(Race.UNIT_WARRIOR_IRON) || t == race.getUnitTemplate(
                            Race.UNIT_WARRIOR_RUBBER);
            rising.add(
                    new float[]{RISE_SECONDS, u.getPositionX(), u.getPositionY(), plain ? 0f : 1f, u.getOwner().getPlayerInfo().getRace()});
        }

        private void raise(float x, float y, boolean brute, int race_index) {
            Race race = world.getRacesResources().getRace(race_index);
            new Unit(dead, x, y, null, race.getUnitTemplate(brute ? Race.UNIT_ZOMBIE_BRUTE : Race.UNIT_ZOMBIE));
        }

        @Override
        public void animate(float t) {
            time += t;
            if (!seeded) {
                seeded = true;
                if (campaign)
                    spawnWave(2);
                else
                    spawnDead(1); // one zombie, the rest is up to the fallen
            }
            for (int i = 0; i < rising.size(); i++) {
                float[] r = rising.get(i);
                r[0] -= t;
                if (r[0] > 0f)
                    continue;
                rising.remove(i--);
                raise(r[1], r[2], r[3] > 0f, (int) r[4]);
            }
            wave_timer -= t;
            if (wave_timer <= 0f) {
                wave_timer = WAVE_SECONDS;
                wave++;
                if (campaign) {
                    spawnWave(1 + wave / 2);
                } else {
                    spawnDead(waveSize());
                }
            }
            drive -= t;
            if (drive <= 0f) {
                drive = DRIVE_SECONDS;
                hunt();
            }
            int count = 0;
            for (Selectable<?> s : dead.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead())
                    count++;
            int m = (int) (time / 60f), sec = (int) (time % 60f);
            String text = "Wave " + wave + " - the dead: " + count + " - survived " + m + ":" + (sec < 10 ? "0" : "") + sec;
            if (!text.equals(last_status)) {
                last_status = text;
                if (status != null)
                    status.accept(text);
            }
        }

        // one more each wave, however many tribes there are; from the tenth on they grow with the living tribes
        public int waveSize() {
            if (wave <= SLOW_WAVES) {
                return wave;
            }
            int living = 0;
            for (Player p : world.getPlayers()) {
                if ((p != dead) && p.isAlive()) {
                    living++;
                }
            }
            return SLOW_WAVES + (wave - SLOW_WAVES) * Math.max(1, (living + 1) / 2);
        }

        public static final int SLOW_WAVES = 10;

        /** Each living tribe gets per_player more of the dead, out in the wilds away from every building. */
        private void spawnWave(int per_player) {
            int living = 0;
            for (Player p : world.getPlayers())
                if (p != dead && p.isAlive())
                    living++;
            spawnDead(per_player * living);
        }

        /** count of the dead, out in the wilds away from every building. */
        private void spawnDead(int count) {
            float size = world.getHeightMap().getMetersPerWorld();
            float sea = world.getHeightMap().getSeaLevelMeters();
            for (int n = 0; n < count; n++) {
                for (int tries = 0; tries < 20; tries++) {
                    float x = 12f + world.getRandom().nextFloat() * (size - 24f);
                    float y = 12f + world.getRandom().nextFloat() * (size - 24f);
                    if (world.getHeightMap().getNearestHeight(x, y) <= (sea + 0.5f) || nearBuilding(x, y, 30f)
                            || (world.isExtended() && time < 180f && tries < 16 && nearStart(x, y)))
                        continue;
                    raise(x, y, world.getRandom().nextFloat() < .2f + .05f * wave,
                            world.getRandom().nextInt(2));
                    break;
                }
            }
        }

        // New Tides: not in the middle of a camp that has no building yet
        public boolean nearStart(float x, float y) {
            for (Player p : world.getPlayers()) {
                float dx = (p.getStartX() - x);
                float dy = (p.getStartY() - y);
                if ((p != dead) && (dx * dx + dy * dy) < (75f * 75f)) {
                    return true;
                }
            }
            return false;
        }

        private boolean nearBuilding(float x, float y, float r) {
            for (Player p : world.getPlayers()) {
                if (p == dead)
                    continue;
                for (Selectable<?> s : p.getUnits().getSet())
                    if (s instanceof Building b && !b.isDead()
                            && Math.abs(b.getPositionX() - x) + Math.abs(b.getPositionY() - y) < r)
                        return true;
            }
            return false;
        }

        /** Every idle zombie goes for the nearest living unit (a brute: or building) it can find. */
        private void hunt() {
            List<Unit> zombies = new ArrayList<>();
            for (Selectable<?> s : dead.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMoving()
                        && u.getCurrentController() instanceof com.oddlabs.tt.model.behaviour.IdleController)
                    zombies.add(u); // (fighting ones are left to it)
            for (Unit z : zombies) {
                boolean brute = isBrute(z);
                Selectable<?> prey = nearestLiving(z, brute);
                if (prey == null)
                    continue;
                float dx = prey.getPositionX() - z.getPositionX(), dy = prey.getPositionY() - z.getPositionY();
                if (dx * dx + dy * dy < 4f)
                    continue; // already on it
                dead.setLandscapeTarget(new Selectable<?>[]{z}, UnitGrid.toGridCoordinate(prey.getPositionX()),
                        UnitGrid.toGridCoordinate(prey.getPositionY()), Action.ATTACK, true);
            }
        }

        private boolean isBrute(@NonNull Unit z) {
            for (int r = 0; r < 2; r++)
                if (z.getTemplate() == world.getRacesResources().getRace(r).getUnitTemplate(Race.UNIT_ZOMBIE_BRUTE))
                    return true;
            return false;
        }

        private @Nullable Selectable<?> nearestLiving(@NonNull Unit z, boolean brute) {
            FindOccupantFilter<Unit> units = new FindOccupantFilter<>(z.getPositionX(), z.getPositionY(), HUNT_RADIUS,
                    z,
                    Unit.class);
            world.getUnitGrid().scan(units, z.getGridX(), z.getGridY());
            Selectable<?> best = null;
            float best_d = Float.MAX_VALUE;
            for (Unit u : units.getResult()) {
                if (u.isDead() || u.isMounted() || u.getOwner() == dead)
                    continue;
                float d = d2(u, z);
                if (d < best_d) {
                    best_d = d;
                    best = u;
                }
            }
            if (brute) {
                for (Player p : world.getPlayers()) {
                    if (p == dead)
                        continue;
                    for (Selectable<?> s : p.getUnits().getSet())
                        if (s instanceof Building b && !b.isDead() && d2(b, z) < best_d && d2(b,
                                z) < HUNT_RADIUS * HUNT_RADIUS) {
                                    best_d = d2(b, z);
                                    best = b;
                                }
                }
            }
            return best;
        }

        private float d2(@NonNull Selectable<?> a, @NonNull Selectable<?> b) {
            float dx = a.getPositionX() - b.getPositionX(), dy = a.getPositionY() - b.getPositionY();
            return dx * dx + dy * dy;
        }
    }
}
