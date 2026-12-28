package com.oddlabs.tt.player.ai.sim;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.tt.animation.AnimationManager;
import com.oddlabs.tt.audio.AbstractAudioPlayer;
import com.oddlabs.tt.global.GlobalsInit;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.landscape.AudioImplementation;
import com.oddlabs.tt.landscape.LandscapeResources;
import com.oddlabs.tt.landscape.NotificationListener;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.player.AI;
import com.oddlabs.tt.player.AdvancedAI;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.player.ai.ExpertAI;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.RenderQueues;
import com.oddlabs.tt.resource.IslandGenerator;
import com.oddlabs.tt.resource.WorldGenerator;
import com.oddlabs.tt.resource.WorldInfo;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.IOException;

/**
 * Developer harness that plays AI-vs-AI matches without rendering, as fast as the simulation allows.
 *
 * <pre>
 * ./gradlew :tt:aiMatch --args="--games 4 --seed 1 --minutes 30 --a expert --b hard --size large --verbose"
 * </pre>
 *
 * <p>With {@code --vs 3} one A player faces three allied B players ({@code --ffa} puts everyone on their own team); A
 * takes each start position in turn.
 */
public final class AIMatchRunner {
    private static LandscapeResources landscape_resources;
    private static String overrides_a = "";
    private static boolean econ = false;
    /** Log of the material ratio of player 0 to player 1 at the end of the last game; ±3 for an elimination. */
    private static float last_log_ratio;
    private static float score_a;
    // Practice maps: tropical, as many trees and resources as the sliders allow, few hills.
    private static Landscape.TerrainType terrain = Landscape.TerrainType.NATIVE;
    private static float hills = .2f;
    private static float trees = 1f;
    private static float supplies = 1f;
    private static String overrides_b = "";
    /** Archipelago maps (one island per player and some free ones, only reachable by ship). */
    private static boolean archipelago = false;
    private static boolean extended = false;
    private static boolean weather = false;
    /** The game mode (--mode koth|koti|survival); the computer players play its objective. */
    private static com.oddlabs.matchmaking.GameMode game_mode = com.oddlabs.matchmaking.GameMode.STANDARD;
    private static int statues = 5;
    /** Ships each player has had, and their largest crew, for --verbose / the summary. */
    private static final java.util.Map<Player, java.util.Set<com.oddlabs.tt.model.Ship>> ships_seen = new java.util.HashMap<>();
    private static RacesResources races_resources;
    /** Directory for the expert AIs' game logs, as in real games, or null. */
    private static String log_dir;
    /** Race of each player slot: v for vikings, n for natives; slots beyond the string are vikings. */
    private static String races = "vv"; // a letter per tribe: v, n, or f(rost) e(mber) s(torm) t(ide) q(uarry: stone)
    private static int fog_mode; // FogOfWar.ALL_VISIBLE, NORMAL or EXPLORED
    /** In lineup games: each team's material at the end of the last game, and whether teams are ranked by it. */
    private static boolean lineup_mode;
    private static float[] last_team_material = new float[0];

    public static void main(String[] args) throws IOException {
        int games = 1;
        int seed = 1;
        int minutes = 30;
        String a = "expert";
        String b = "hard";
        String dump_dir = null;
        boolean verbose = false;
        String battle = null;
        int size = 1024;
        int vs = 1;
        boolean ffa = false;
        String lineup = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--games" -> games = Integer.parseInt(args[++i]);
                case "--seed" -> seed = Integer.parseInt(args[++i]);
                case "--minutes" -> minutes = Integer.parseInt(args[++i]);
                case "--a" -> a = args[++i];
                case "--b" -> b = args[++i];
                case "--dump" -> dump_dir = args[++i];
                case "--verbose" -> verbose = true;
                case "--econ" -> econ = true;
                case "--sites" -> ExpertAI.debugSites(true);
                case "--battle" -> battle = args[++i];
                case "--terrain" -> terrain = args[++i].equals(
                        "northern") ? Landscape.TerrainType.VIKING : Landscape.TerrainType.NATIVE;
                case "--hills" -> hills = Float.parseFloat(args[++i]);
                case "--trees" -> trees = Float.parseFloat(args[++i]);
                case "--supplies" -> supplies = Float.parseFloat(args[++i]);
                case "--pa" -> overrides_a = args[++i];
                case "--pb" -> overrides_b = args[++i];
                case "--races" -> races = args[++i];
                case "--fog" -> fog_mode = Integer.parseInt(args[++i]);
                case "--log" -> log_dir = args[++i];
                case "--vs" -> vs = Integer.parseInt(args[++i]);
                case "--ffa" -> ffa = true;
                case "--archipelago" -> archipelago = true;
                case "--extended" -> extended = true;
                case "--islandwars" -> island_wars_probe = true;
                case "--dump-reference" -> dump_reference = args[++i];
                case "--no-adaptive-memory" -> no_adaptive_memory = true;
                case "--gauntlet-open" -> com.oddlabs.tt.player.gauntlet.GauntletAI.forced_opening = Integer.parseInt(
                        args[++i]);
                case "--no-unstick" -> com.oddlabs.tt.model.behaviour.WalkBehaviour.unstick_enabled = false; // to measure it
                case "--train-adaptive" -> train_adaptive = Integer.parseInt(args[++i]);
                case "--train-out" -> train_out = args[++i];
                case "--train-diffs" -> train_diffs = args[++i]; // e.g. 0,1 (a share of the work)
                case "--train-opps" -> train_opps = args[++i]; // e.g. easy,hard
                case "--weather" -> weather = true;
                case "--mode" -> game_mode = switch (args[++i]) {
                    case "koth", "hill" -> com.oddlabs.matchmaking.GameMode.KING_OF_THE_HILL;
                    case "koti", "island" -> com.oddlabs.matchmaking.GameMode.KING_OF_THE_ISLAND;
                    case "survival" -> com.oddlabs.matchmaking.GameMode.SURVIVAL;
                    case "zombies" -> com.oddlabs.matchmaking.GameMode.ZOMBIES;
                    case "regicide" -> com.oddlabs.matchmaking.GameMode.REGICIDE;
                    case "ctf", "flag" -> com.oddlabs.matchmaking.GameMode.CAPTURE_THE_FLAG;
                    case "rampage", "magic" -> com.oddlabs.matchmaking.GameMode.MAGIC_RAMPAGE;
                    default -> com.oddlabs.matchmaking.GameMode.STANDARD;
                };
                case "--statues" -> statues = Integer.parseInt(args[++i]);
                case "--lineup" -> lineup = args[++i];
                case "--size" -> size = switch (args[++i]) {
                    case "small" -> 256;
                    case "medium" -> 512;
                    case "enormous" -> 2048;
                    case "unreal" -> 4096;
                    case "huge" -> 3072; // a test size
                    default -> 1024;
                };
                default -> throw new IllegalArgumentException("unknown flag " + args[i]);
            }
        }
        ExpertAI.debug = verbose;
        ExpertAI.strict = true;
        Settings.setSettings(new Settings());
        initHiddenContext();
        GlobalsInit.init();
        RenderQueues queues = new RenderQueues();
        landscape_resources = World.loadCommon(queues);
        races_resources = World.loadInGame(queues);

        if (train_adaptive > 0) { // the adaptive AI's postures, per difficulty and opponent style
            trainAdaptive(train_adaptive, seed, minutes, size);
            System.exit(0);
        }
        if (dump_reference != null) { // every unit, building and upgrade, read off the game
            World rw = islandWarsWorld(seed, 1024, Game.SIZE_LARGE, null);
            ReferenceDump.write(rw, dump_reference);
            System.exit(0);
        }
        if (island_wars_probe) { // a home island built up by an AI, then raided
            islandWarsProbe(seed, minutes, size);
            System.exit(0);
        }
        if (battle != null) {
            BattleLab.run(createWorld(seed, size), battle.split(","));
            System.exit(0);
        }
        if (lineup != null) {
            playLineup(lineup, games, seed, minutes, size, dump_dir, verbose);
            System.exit(0);
        }
        int wins_a = 0;
        int wins_b = 0;
        int n = vs + 1;
        for (int g = 0; g < games; g++) {
            // Rotate A through the start positions so no AI always gets the same one.
            int a_slot = g % n;
            int game_seed = seed + g / n;
            String[] ais = new String[n];
            int[] teams = new int[n];
            for (int i = 0; i < n; i++) {
                ais[i] = i == a_slot ? a : b;
                teams[i] = ffa ? i : i == a_slot ? 0 : 1;
            }
            int result = play(game_seed, minutes, ais, teams, a_slot, size, dump_dir, verbose);
            int winner = result == -1 ? 0 : result == teams[a_slot] ? 1 : 2;
            score_a += last_log_ratio;
            if (winner == 1)
                wins_a++;
            else if (winner == 2)
                wins_b++;
            System.out.println(
                    "GAME " + g + " seed=" + game_seed + " swap=" + (a_slot != 0) + " slot=" + a_slot + " winner=" + (winner == 1 ? a + "(A)" : winner == 2 ? b + "(B)" : "draw"));
        }
        System.out.println(
                "SUMMARY " + a + "(A) " + wins_a + " - " + wins_b + " " + b + "(B), draws " + (games - wins_a - wins_b) + String.format(
                        " score %+.2f", score_a / games));
        System.exit(0);
    }

    /**
     * Team games from a lineup like {@code "expert,expert/class:x.UltraAI,class:x.UltraAI"}: teams separated by '/',
     * players within a team by ','. The players rotate through the start positions from game to game, so over as many
     * games as there are players each takes every position once.
     */
    private static void playLineup(String lineup, int games, int seed, int minutes, int size, String dump_dir,
            boolean verbose) throws IOException {
        lineup_mode = true;
        String[] team_specs = lineup.split("/");
        java.util.List<String> order = new java.util.ArrayList<>();
        java.util.List<Integer> order_teams = new java.util.ArrayList<>();
        String[] names = new String[team_specs.length];
        for (int t = 0; t < team_specs.length; t++) {
            String[] members = team_specs[t].split(",");
            StringBuilder name = new StringBuilder();
            for (String m : members) {
                order.add(m);
                order_teams.add(t);
                name.append(name.length() == 0 ? "" : "+").append(label(m));
            }
            names[t] = name.toString();
        }
        int n = order.size();
        int[] wins = new int[team_specs.length];
        int draws = 0;
        for (int g = 0; g < games; g++) {
            int shift = g % n;
            int game_seed = seed + g / n;
            String[] ais = new String[n];
            int[] teams = new int[n];
            for (int i = 0; i < n; i++) {
                ais[i] = order.get((i + shift) % n);
                teams[i] = order_teams.get((i + shift) % n);
            }
            int winner = play(game_seed, minutes, ais, teams, 0, size, dump_dir, verbose);
            if (winner >= 0)
                wins[winner]++;
            else
                draws++;
            StringBuilder material = new StringBuilder();
            for (int t = 0; t < last_team_material.length; t++)
                material.append(String.format(" %s=%.0f", names[t], last_team_material[t]));
            System.out.println(
                    "GAME " + g + " seed=" + game_seed + " shift=" + shift + " winner=" + (winner >= 0 ? "team" + winner + "(" + names[winner] + ")" : "draw") + " material" + material);
        }
        StringBuilder line = new StringBuilder("LINEUP");
        for (int t = 0; t < names.length; t++)
            line.append(" team").append(t).append("(").append(names[t]).append(")=").append(wins[t]);
        line.append(" draws=").append(draws).append(" games=").append(games);
        System.out.println(line);
    }

    private static World createWorld(int seed, int size) {
        WorldGenerator generator = new IslandGenerator(size, terrain, 0f, trees, supplies, seed * seed, false);
        PlayerInfo[] infos = new PlayerInfo[]{new PlayerInfo(0, RacesResources.RACE_VIKINGS, "red"), new PlayerInfo(1,
                RacesResources.RACE_VIKINGS, "blue")};
        // Game.DEFAULT_INITIAL_UNIT_COUNT/DEFAULT_MAX_UNIT_COUNT/DEFAULT_MAX_BUILDING_COUNT don't
        // exist anywhere in this codebase. Using the same plain values TerrainMenu's own lobby
        // defaults to (20 initial units, 250 max units, 20 max buildings) instead of inventing new
        // named constants just for this one tool.
        WorldParameters params = WorldParameters.builder().initialGameSpeed(Game.GAMESPEED_NORMAL).mapcode(
                "").initialUnitCount(20).maxUnitCount(250).mapSize(
                        Game.SIZE_LARGE).maxBuildingCount(20).build(); // .ships(...) removed: WorldParameters.Builder has no such method at all
        // generate() takes two more parameters now (team_together, player_teams) - false/null for
        // "no real roster to group", matching this tool's two independent AI test players.
        WorldInfo world_info = generator.generate(infos.length, params.getInitialUnitCount(), .5f, false, null);
        AudioImplementation audio = audio_params -> new AbstractAudioPlayer(null, audio_params) {
        };
        // newWorld() also takes a player_colors array (Vector4fc[], one entry per player) now,
        // between player_infos and fog. Built the same way WorldViewer.java builds it (indexing
        // Settings' own team_colours palette), just by each test player's own index directly since
        // this tool has no lobby slots at all.
        org.joml.Vector4fc[] team_colours = com.oddlabs.tt.global.Settings.getSettings().team_colours;
        org.joml.Vector4fc[] player_colors = new org.joml.Vector4fc[infos.length];
        for (int i = 0; i < infos.length; i++)
            player_colors[i] = team_colours[i];
        return World.newWorld(audio, landscape_resources, races_resources, new NotificationListener() {
        }, params, world_info, generator.getTerrainType(), infos, generator.getFogInfo(), player_colors);
    }

    private static int raceOf(int slot) {
        return switch (slot < races.length() ? races.charAt(slot) : 'v') {
            case 'n' -> RacesResources.RACE_NATIVES;
            case 'f' -> ElementalTribe.choiceOf(ElementalTribe.FROST);
            case 'e' -> ElementalTribe.choiceOf(ElementalTribe.EMBER);
            case 's' -> ElementalTribe.choiceOf(ElementalTribe.STORM);
            case 't' -> ElementalTribe.choiceOf(ElementalTribe.TIDE);
            case 'q' -> ElementalTribe.choiceOf(ElementalTribe.STONE);
            default -> RacesResources.RACE_VIKINGS;
        };
    }

    /**
     * Plays one game and returns the winning team, or -1 for a draw. Sets last_log_ratio from the point of view of
     * the player in a_slot.
     */
    private static int play(int seed, int minutes, String[] ais, int[] teams, int a_slot, int size, String dump_dir,
            boolean verbose) throws IOException {
        WorldGenerator generator = new IslandGenerator(size, terrain, hills, trees, supplies, seed * seed,
                archipelago).withShipStarts(!extended);
        PlayerInfo[] infos = new PlayerInfo[ais.length];
        for (int i = 0; i < ais.length; i++)
            infos[i] = new PlayerInfo(teams[i], raceOf(i), label(ais[i]) + "#" + i);
        int map_size = archipelago ? Game.SIZE_ARCHIPELAGO : switch (size) {
            case 256 -> Game.SIZE_SMALL;
            case 512 -> Game.SIZE_MEDIUM;
            case 2048 -> Game.SIZE_ENORMOUS;
            default -> Game.SIZE_LARGE;
        };
        WorldParameters params = WorldParameters.builder().initialGameSpeed(Game.GAMESPEED_NORMAL).mapcode(
                "").initialUnitCount(20).maxUnitCount(extended ? Player.NEW_TIDES_MAX_UNIT_COUNT : 250).mapSize( // New Tides' own cap
                        map_size).maxBuildingCount(extended ? 40 : 20).fogOfWar(fog_mode).extended(
                                extended).weatherEvents(weather).mode(game_mode).kothStatueCount(statues).build();
        WorldInfo world_info = generator.generate(infos.length, params.getInitialUnitCount(), .5f, false, null);
        AudioImplementation audio = audio_params -> new AbstractAudioPlayer(null, audio_params) {
        };
        org.joml.Vector4fc[] team_colours = com.oddlabs.tt.global.Settings.getSettings().team_colours;
        org.joml.Vector4fc[] player_colors = new org.joml.Vector4fc[infos.length];
        for (int i = 0; i < infos.length; i++)
            player_colors[i] = team_colours[i];
        World world = World.newWorld(audio, landscape_resources, races_resources, new NotificationListener() {
        }, params, world_info, generator.getTerrainType(), infos, generator.getFogInfo(), player_colors);
        // UnitInfo gained a numTowers field (between numQuarters and hasChieftain) - inserted 0 for
        // it in the correct position rather than just appending a 9th argument at the end.
        UnitInfo unit_info = new UnitInfo(false, false, 0, 0, false, params.getInitialUnitCount(), 0, 0, 0);
        Player[] all_players = world.getPlayers();
        // the slots' players (a Zombies world adds the player of the dead after them)
        Player[] players = java.util.Arrays.copyOf(all_players, Math.min(all_players.length, ais.length));
        for (int i = 0; i < players.length; i++)
            players[i].setAI(create(ais[i], players[i], unit_info));
        com.oddlabs.tt.gamemode.GameModeRules mode_rules = com.oddlabs.tt.gamemode.GameModeRegistry.get(game_mode);
        mode_rules.onWorldStart(world, verbose ? text -> System.out.println("MODE " + text) : null);
        TrainingStats stats = new TrainingStats(world, players);
        last_players = players;
        for (Player p : players)
            if (log_dir != null && p.getAI() instanceof ExpertAI expert)
                expert.logTo(java.nio.file.Path.of(log_dir, "game_" + seed));
        if (dump_dir != null) {
            MapDump.write(world, new File(dump_dir, "map_" + seed + "_start.png"), 2);
            for (int i = 0; i < players.length; i++) {
                int sx = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(players[i].getStartX());
                int sy = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(players[i].getStartY());
                MapDump.write(world, new File(dump_dir, "area_" + seed + "_p" + i + ".png"), 3, sx - 128, sy - 128,
                        256);
            }
        }
        long start = System.nanoTime();
        int ticks_per_minute = (int) (60f / AnimationManager.ANIMATION_SECONDS_PER_TICK);
        int winner = -1;
        int tick;
        for (tick = 0; tick < minutes * ticks_per_minute; tick++) {
            world.tick(AnimationManager.ANIMATION_SECONDS_PER_TICK);
            if (style_meter != null && style_subject >= 0 && style_subject < players.length)
                style_meter.update(players[style_subject], AnimationManager.ANIMATION_SECONDS_PER_TICK);
            if (tick % (ticks_per_minute / 6) == 0)
                stats.sample(tick / (float) ticks_per_minute);
            if (tick % (ticks_per_minute / 2) == 0 && tick >= 5 * ticks_per_minute) {
                java.util.Set<Integer> alive = new java.util.LinkedHashSet<>();
                for (int i = 0; i < players.length; i++)
                    if (players[i].isAlive() && hasBase(players[i]))
                        alive.add(teams[i]);
                if (alive.size() <= 1) {
                    winner = alive.isEmpty() ? -1 : alive.iterator().next();
                    break;
                }
            }
            if (econ && tick % ticks_per_minute == 0 && tick > 0) {
                int minute = tick / ticks_per_minute;
                if (minute % 2 == 0) {
                    StringBuilder line = new StringBuilder(String.format("ECON seed=%d m=%d", seed, minute));
                    for (Player p : players)
                        line.append(String.format(" %s=%.0f/%d", p, potential(p),
                                p.getUnitCountContainer().getNumSupplies()));
                    System.out.println(line);
                }
            }
            if (verbose && tick % ticks_per_minute == 0) {
                System.out.println("t=" + tick / ticks_per_minute + "m");
                for (Player p : players)
                    System.out.println("   " + p + ": " + summary(p));
            }
            if (dump_dir != null && ExpertAI.debug_battle != null && tick % 100 == 0) {
                int[] b = ExpertAI.debug_battle;
                ExpertAI.debug_battle = null;
                MapDump.write(world, new File(dump_dir, "battle_" + seed + "_" + tick / 50 + "s.png"), 6, b[0] - 40,
                        b[1] - 40, 80);
            }
            if (dump_dir != null && verbose && tick % ticks_per_minute == 0 && tick > 0 && tick <= 6 * ticks_per_minute)
                for (int i = 0; i < players.length; i++) {
                    int sx = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(players[i].getStartX());
                    int sy = com.oddlabs.tt.pathfinder.UnitGrid.toGridCoordinate(players[i].getStartY());
                    MapDump.write(world, new File(dump_dir,
                            "base_" + seed + "_p" + i + "_" + tick / ticks_per_minute + "m.png"), 6, sx - 64, sy - 64,
                            128);
                }
        }
        // Material of A's team against everyone else.
        float v0 = 0f;
        float v1 = 0f;
        int other_team = -1;
        for (int i = 0; i < players.length; i++) {
            if (teams[i] == teams[a_slot]) {
                v0 += material(players[i]);
            } else {
                v1 += material(players[i]);
                other_team = teams[i];
            }
        }
        last_log_ratio = winner == teams[a_slot] ? 3f : winner != -1 ? -3f : Math.clamp((float) Math.log(
                (v0 + 1f) / (v1 + 1f)), -3f, 3f);
        if (lineup_mode) {
            int nt = 0;
            for (int t : teams)
                nt = Math.max(nt, t + 1);
            last_team_material = new float[nt];
            for (int i = 0; i < players.length; i++)
                last_team_material[teams[i]] += material(players[i]);
            if (winner == -1) {
                // Out of time: the team with clearly more material than any other wins.
                int best = 0;
                for (int t = 1; t < nt; t++)
                    if (last_team_material[t] > last_team_material[best])
                        best = t;
                boolean clear = true;
                for (int t = 0; t < nt; t++)
                    if (t != best && last_team_material[best] <= 1.5f * last_team_material[t])
                        clear = false;
                if (clear)
                    winner = best;
            }
        } else if (winner == -1) {
            // Out of time: the side with clearly more material wins.
            if (v0 > 1.5f * v1)
                winner = teams[a_slot];
            else if (v1 > 1.5f * v0)
                winner = other_team;
        }
        for (int i = 0; i < players.length; i++) // what it needed, for the next game of the run
            if (players[i].getAI() instanceof AdvancedAI ad && ad.isAdaptive() && !no_adaptive_memory)
                com.oddlabs.tt.player.AdaptiveAIProfile.get().recordTierNeeded(ad.getStartDifficulty(), ad.getTopTier(),
                        winner == teams[i]);
        if (extended) // the Expert / Gauntlet field craft so far (all games of this run)
            System.out.println(
                    "TACTICS patrolled=" + com.oddlabs.tt.player.ExtendedTactics.stat_patrolled + " towers=" + com.oddlabs.tt.player.ExtendedTactics.stat_towers + " flanks=" + com.oddlabs.tt.player.ExtendedTactics.stat_flanks + " raids=" + com.oddlabs.tt.player.ExtendedTactics.stat_raids);
        System.out.println("END t=" + String.format("%.1f",
                tick / (float) ticks_per_minute) + "m" + (game_mode != com.oddlabs.matchmaking.GameMode.STANDARD ? " " + game_mode + ": " + mode_rules.describe() : ""));
        for (Player p : players)
            System.out.println("   " + p + ": " + summary(p));
        for (Player p : players) // the plays a Gauntlet went through
            if (p.getAI() instanceof com.oddlabs.tt.player.gauntlet.GauntletAI g)
                System.out.println("   COUNCIL " + p + " " + g.getPlayTrail());
        for (Player p : players) // where the adaptive AIs climbed to
            if (p.getAI() instanceof AdvancedAI ad && ad.isAdaptive())
                System.out.println(
                        "   ADAPT " + p + " start=" + ad.getStartDifficulty() + " tier=" + ad.getTier() + " top=" + ad.getTopTier() + " trail=" + ad.getTierTrail());
        if (dump_dir != null)
            MapDump.write(world, new File(dump_dir, "map_" + seed + "_end.png"), 2);
        for (int i = 0; i < players.length; i++)
            System.out.println("   " + stats.line(players[i], label(ais[i]) + "#" + i + "/t" + teams[i]));
        System.out.println("elapsed " + (System.nanoTime() - start) / 1_000_000 + "ms");
        for (Player p : players) {
            AI ai = p.getAI();
            if (ai != null) {
                world.getAnimationManagerGameTime().removeAnimation(ai);
                world.getAnimationManagerRealTime().removeAnimation(ai);
            }
        }
        return winner;
    }

    /** A player whose armory and quarters are all gone has lost for practical purposes. */
    private static boolean hasBase(Player p) {
        if (p.getUnitCountContainer().getNumSupplies() > 12)
            return true;
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof Building b && b.isComplete() && b.getTemplate().getTemplateID() != Race.BUILDING_TOWER)
                return true;
        return false;
    }

    private static float material(Player p) {
        return p.getUnitCountContainer().getNumSupplies() + 15f * p.getBuildingCountContainer().getNumSupplies() + potential(
                p);
    }

    /** Warriors outside plus weapons ready in armories, weighted like the AI weighs them. */
    static float potential(Player p) {
        float s = 0f;
        for (Selectable<?> sel : p.getUnits().getSet()) {
            if (sel instanceof Unit u && u.getAbilities().hasAbilities(Abilities.THROW)) {
                Class<?> t = u.getWeaponFactory().getType();
                s += t == com.oddlabs.tt.model.weapon.RubberAxeWeapon.class ? 2f : t == com.oddlabs.tt.model.weapon.RockAxeWeapon.class ? .6f : 1f;
            } else if (sel instanceof Building b && b.isComplete()
                    && b.getTemplate().getTemplateID() == Race.BUILDING_ARMORY) {
                        int workers = b.getUnitContainer().getNumSupplies();
                        int c = Math.min(workers, b.getSupplyContainer(
                                com.oddlabs.tt.model.weapon.RubberAxeWeapon.class).getNumSupplies());
                        int i = Math.min(workers - c, b.getSupplyContainer(
                                com.oddlabs.tt.model.weapon.IronAxeWeapon.class).getNumSupplies());
                        int r = Math.min(workers - c - i, b.getSupplyContainer(
                                com.oddlabs.tt.model.weapon.RockAxeWeapon.class).getNumSupplies());
                        s += 2f * c + i + .6f * r;
                    } else if (sel instanceof Building b && b.isComplete()
                            && b.getTemplate().getTemplateID() == Race.BUILDING_TOWER && b.getUnitCount() > 0) {
                                s += 4f;
                            }
        }
        return s;
    }

    private static String summary(Player p) {
        int warriors = 0;
        int peons = 0;
        for (Selectable<?> s : p.getUnits().getSet()) {
            if (s instanceof Unit u) {
                if (u.getAbilities().hasAbilities(Abilities.THROW))
                    warriors++;
                else if (u.getAbilities().hasAbilities(Abilities.HARVEST))
                    peons++;
            }
        }
        int home = -1;
        int off_island = 0;
        var grid = p.getWorld().getUnitGrid();
        for (Selectable<?> sel : p.getUnits().getSet())
            if (sel instanceof com.oddlabs.tt.model.LandBuilding b && !b.isDead()
                    && b.getTemplate().getTemplateID() == com.oddlabs.tt.model.Race.BUILDING_QUARTERS) {
                        home = b.getIslandId();
                        break;
                    }
        int ships = 0;
        int crew = 0;
        for (Selectable<?> sel : p.getUnits().getSet()) {
            if (sel instanceof com.oddlabs.tt.model.Ship ship && !ship.isDead()) {
                ships++;
                crew += ship.getShipHR() != null ? ship.getShipHR().countUnits() : 0;
                ships_seen.computeIfAbsent(p, k -> new java.util.HashSet<>()).add(ship);
            } else if (sel instanceof Unit u && !u.isDead() && !u.isMounted() && home >= 0
                    && grid.getIslandId(u.getGridX(), u.getGridY()) != home)
                off_island++;
        }
        int seen = ships_seen.containsKey(p) ? ships_seen.get(p).size() : 0;
        String s = "ships=" + ships + "(ever " + seen + ", crew " + crew + ") away=" + off_island + " " + String.format(
                "pot=%.0f ", potential(
                        p)) + "units=" + p.getUnitCountContainer().getNumSupplies() + " bld=" + p.getBuildingCountContainer().getNumSupplies() + " out(w=" + warriors + " p=" + peons + ") kills=" + p.getUnitsKilled() + " lost=" + p.getUnitsLost() + " bdes=" + p.getBuildingsDestroyed() + (p.hasActiveChieftain() ? " CHIEF" : "");
        if (p.getAI() instanceof ExpertAI expert)
            s += "\n      " + expert.debugStatus();
        if (archipelago) {
            java.util.Map<String, Integer> ctl = new java.util.TreeMap<>();
            for (Selectable<?> sel : p.getUnits().getSet())
                if (sel instanceof Unit u && !u.isDead() && u.isWarrior() && !u.isMounted())
                    ctl.merge(
                            u.getPrimaryController() == null ? "-" : u.getPrimaryController().getClass().getSimpleName(),
                            1, Integer::sum);
            s += "\n      warriors by controller " + ctl;
            com.oddlabs.tt.model.LandBuilding q = null;
            for (Selectable<?> sel : p.getUnits().getSet())
                if (sel instanceof com.oddlabs.tt.model.LandBuilding b && !b.isDead()
                        && b.getTemplate().getTemplateID() == com.oddlabs.tt.model.Race.BUILDING_QUARTERS) {
                            q = b;
                            break;
                        }
            for (Selectable<?> sel : p.getUnits().getSet())
                if (sel instanceof com.oddlabs.tt.model.Ship ship && !ship.isDead()) {
                    int d = q == null ? -1 : (int) Math.sqrt(
                            (ship.getGridX() - q.getGridX()) * (ship.getGridX() - q.getGridX()) + (ship.getGridY() - q.getGridY()) * (ship.getGridY() - q.getGridY()));
                    s += "\n      ship at " + ship.getGridX() + "," + ship.getGridY() + (ship.isComplete() ? "" : " UNBUILT") + " hp " + ship.getHitPoints() + (ship.isMoving() ? " moving" : " still") + (ship.getShipHR() != null ? " crew " + ship.getShipHR().countUnits() + " peons " + ship.getShipHR().countPeons() : "") + " from quarters " + d;
                }
        }
        if (false) {
        }
        if (archipelago && p.getAI() instanceof com.oddlabs.tt.player.AdvancedAI adv)
            s += "\n      ships:" + adv.debugShips();
        return s;
    }

    private static boolean island_wars_probe;
    private static String dump_reference;
    private static int train_adaptive;
    private static boolean no_adaptive_memory; // every game of the run starts afresh
    private static String train_out = "adaptive_prior.properties";
    private static String train_diffs = "0,1,2,3";
    private static String train_opps = "easy,normal,hard,expert";
    private static Player[] last_players; // the players of the last game played
    private static com.oddlabs.tt.player.PlayerStyleProfile style_meter; // the opponent's style in this game
    private static int style_subject = -1;

    /**
     * Trains the adaptive AI's posture choice (AiBehaviorBandit) headless: for every difficulty it can start at and
     * every opponent (the AIs stand in for players of different styles), each posture is played {@code games} times.
     * The opponent's style is measured in the game the way the AI measures a player's, and the result (won 1, lost 0,
     * else by the material left) is filed under that style and the AI's starting difficulty. The statistics are written
     * out as the prior shipped with the game.
     */
    private static void trainAdaptive(int games, int seed, int minutes, int size) throws IOException {
        com.oddlabs.tt.player.AiBehaviorBandit bandit = com.oddlabs.tt.player.AiBehaviorBandit.get();
        bandit.clear();
        String[] opponents = train_opps.split(",");
        String[] diff_names = {"easy", "normal", "hard", "insane"};
        int n = 0;
        for (String ds : train_diffs.split(","))
            for (String opp : opponents)
                for (com.oddlabs.tt.player.AiBehaviorProfile arm : com.oddlabs.tt.player.AiBehaviorProfile.values())
                    for (int g = 0; g < games; g++) {
                        int d = Integer.parseInt(ds.trim());
                        com.oddlabs.tt.player.AiBehaviorBandit.forceArm(arm);
                        int a_slot = g % 2;
                        String[] ais = new String[2];
                        ais[a_slot] = "adaptive" + d;
                        ais[1 - a_slot] = opp;
                        int[] teams = {0, 1};
                        style_meter = com.oddlabs.tt.player.PlayerStyleProfile.fresh();
                        style_subject = 1 - a_slot;
                        int game_seed = seed + n++;
                        int winner = play(game_seed, minutes, ais, teams, a_slot, size, null, false);
                        float aggression = style_meter.getAggression();
                        com.oddlabs.tt.player.PlayerStyleContext context = com.oddlabs.tt.player.PlayerStyleContext.fromAggression(
                                aggression);
                        float reward = winner == teams[a_slot] ? 1f : winner >= 0 ? 0f : .5f + .5f * (float) Math.tanh(
                                last_log_ratio);
                        if (last_players[a_slot].getStandbyAI() instanceof AdvancedAI ai) {
                            ai.setTrainingContext(context);
                            ai.recordBanditOutcome(reward);
                        }
                        System.out.println(String.format(
                                "TRAIN start=%s vs %s posture=%s seed=%d style=%.2f(%s) reward=%.2f",
                                diff_names[d], opp, arm, game_seed, aggression, context, reward));
                    }
        com.oddlabs.tt.player.AiBehaviorBandit.forceArm(null);
        style_meter = null;
        style_subject = -1;
        bandit.exportTo(java.nio.file.Path.of(train_out));
        System.out.println("TRAINED " + n + " games -> " + train_out);
    }

    private static World islandWarsWorld(int seed, int size, int map_size, String setup) { // null setup - a plain New Tides game
        WorldGenerator generator = new IslandGenerator(size, terrain, .5f, .6f, .5f, seed, false);
        PlayerInfo[] infos = {new PlayerInfo(0, RacesResources.RACE_VIKINGS, "raider"), new PlayerInfo(1,
                RacesResources.RACE_NATIVES, "islander")};
        WorldParameters params = WorldParameters.builder().initialGameSpeed(Game.GAMESPEED_NORMAL).mapcode(
                "island-wars").initialUnitCount(6).maxUnitCount(1000).mapSize(map_size).maxBuildingCount(200).extended(
                        true).mode(
                                setup == null ? com.oddlabs.matchmaking.GameMode.STANDARD : com.oddlabs.matchmaking.GameMode.ISLAND_WARS).islandWars(
                                        setup == null ? "" : setup).build();
        WorldInfo world_info = generator.generate(infos.length, params.getInitialUnitCount(), 0f, false, null);
        AudioImplementation audio = audio_params -> new AbstractAudioPlayer(null, audio_params) {
        };
        org.joml.Vector4fc[] colours = {com.oddlabs.tt.global.Settings.getSettings().team_colours[0], com.oddlabs.tt.global.Settings.getSettings().team_colours[1]};
        return World.newWorld(audio, landscape_resources, races_resources, new NotificationListener() {
        }, params, world_info, generator.getTerrainType(), infos, generator.getFogInfo(), colours);
    }

    /**
     * Island Wars, headless: an AI builds up the island (slot 1) for {@code minutes}; its layout is saved as a home
     * island; then that island is raided (slot 0 lands with an upgraded war band, slot 1's AI defends) and the raid's
     * clock, damage, loot and the AI hand-over (sleep, the islander going quiet, the take-over) are reported.
     */
    private static void islandWarsProbe(int seed, int minutes, int size) {
        int map_size = size == 256 ? Game.SIZE_SMALL : size == 512 ? Game.SIZE_MEDIUM : size == 2048 ? Game.SIZE_ENORMOUS : Game.SIZE_LARGE;
        int tpm = (int) (60f / AnimationManager.ANIMATION_SECONDS_PER_TICK);
        com.oddlabs.tt.islandwars.HomeIsland island = new com.oddlabs.tt.islandwars.HomeIsland("islander");
        island.race = 0;
        island.size = map_size == Game.SIZE_SMALL ? 0 : map_size == Game.SIZE_MEDIUM ? 1 : 2;
        island.treasury[0] = 900;
        island.treasury[1] = 12;
        island.treasury[2] = 40;
        island.upgrades[com.oddlabs.tt.islandwars.IslandUpgrades.MASONS] = 1;
        island.upgrades[com.oddlabs.tt.islandwars.IslandUpgrades.WAR_BAND] = 2;
        // the home: the islander's AI builds for a while
        com.oddlabs.tt.islandwars.IslandWarsSetup home = com.oddlabs.tt.islandwars.IslandWarsSetup.home(island);
        World hw = islandWarsWorld(seed, size, map_size, "");
        Player builder = hw.getPlayers()[1];
        builder.setAI(new AdvancedAI(builder, new UnitInfo(true, true, 0, 0, false, 12, 0, 0, 0),
                AdvancedAI.DIFFICULTY_HARD));
        for (int t = 0; t < minutes * tpm; t++)
            hw.tick(AnimationManager.ANIMATION_SECONDS_PER_TICK);
        island.buildings = com.oddlabs.tt.islandwars.IslandWarsRules.layout(builder);
        System.out.println(
                "HOME built " + island.buildings.length / 4 + " buildings in " + minutes + " min: " + com.oddlabs.tt.islandwars.HomeIsland.ints(
                        island.buildings));
        // the raid
        int[] raider_up = new int[com.oddlabs.tt.islandwars.IslandUpgrades.NUM];
        raider_up[com.oddlabs.tt.islandwars.IslandUpgrades.RAIDING_FLEET] = 3;
        raider_up[com.oddlabs.tt.islandwars.IslandUpgrades.WAR_BAND] = 3;
        raider_up[com.oddlabs.tt.islandwars.IslandUpgrades.VETERANS] = 1;
        com.oddlabs.tt.islandwars.IslandWarsSetup raid = com.oddlabs.tt.islandwars.IslandWarsSetup.raid(island,
                raider_up, "raider", false);
        World rw = islandWarsWorld(seed, size, map_size, raid.encode());
        Player raider = rw.getPlayers()[0], islander = rw.getPlayers()[1];
        raider.setAI(new AdvancedAI(raider, raid.unitInfo(0), AdvancedAI.DIFFICULTY_HARD));
        islander.setAI(new AdvancedAI(islander, raid.unitInfo(1), AdvancedAI.DIFFICULTY_HARD));
        com.oddlabs.tt.gamemode.GameModeRules rules = com.oddlabs.tt.gamemode.GameModeRegistry.get(
                com.oddlabs.matchmaking.GameMode.ISLAND_WARS);
        rules.onWorldStart(rw, text -> System.out.println("RAID " + text));
        System.out.println("RAID start: raider " + summary(raider) + " | islander " + summary(islander));
        com.oddlabs.tt.islandwars.IslandWarsRules.Raid r = com.oddlabs.tt.islandwars.IslandWarsRules.currentRaid();
        int t;
        for (t = 0; t < 12 * tpm && r != null && !r.isOver(); t++) {
            rw.tick(AnimationManager.ANIMATION_SECONDS_PER_TICK);
            if (t == tpm) { // the islander takes command (his AI sleeps) and then gives no orders
                islander.islandWarsControl(0);
                System.out.println(
                        "CONTROL 1:00 islander takes command: AI asleep=" + islander.isAIAsleep() + " getAI=" + islander.getAI());
            }
            if (t == tpm + tpm / 6) { // 10 s later the raider asks: too soon, refused
                raider.islandWarsControl(101);
                System.out.println(
                        "CONTROL 1:10 raider asks the AI to take over (too soon): asleep=" + islander.isAIAsleep());
            }
            if (t == 2 * tpm) { // a minute of silence: the take-over is granted
                raider.islandWarsControl(101);
                System.out.println(
                        "CONTROL 2:00 raider asks again after 60 s of silence: asleep=" + islander.isAIAsleep());
            }
            if (t % tpm == 0)
                System.out.println("t=" + t / tpm + "m " + r.getStatus() + " | raider " + summary(
                        raider) + " | islander " + summary(islander));
        }
        if (r != null)
            System.out.println("END " + String.format("%.1f",
                    t / (float) tpm) + "m over=" + r.isOver() + " damage=" + r.getDamage() + " raider_won=" + r.attackerWon() + " loot=" + com.oddlabs.tt.islandwars.HomeIsland.ints(
                            r.loot()) + " alive: raider=" + raider.isAlive() + " islander=" + islander.isAlive());
        // the island's books after the raid
        long now = 1_800_000_000_000L;
        island.lose(r != null ? r.loot() : new int[3], "raider", now);
        if (r != null && r.getDamage() >= com.oddlabs.tt.islandwars.HomeIsland.SHIELD_DAMAGE)
            island.shield_until = now + com.oddlabs.tt.islandwars.HomeIsland.SHIELD_MILLIS;
        System.out.println("ISLAND after: treasury " + com.oddlabs.tt.islandwars.HomeIsland.ints(
                island.treasury) + " shielded=" + island.isShielded(now + 1) + " audit=" + island.audit());
        com.oddlabs.tt.islandwars.HomeIsland fresh = new com.oddlabs.tt.islandwars.HomeIsland("fresh");
        System.arraycopy(com.oddlabs.tt.islandwars.HomeIsland.START_TREASURY, 0, fresh.treasury, 0, 3);
        fresh.earn('W', new int[]{80, 1, 6}, "x", 1);
        boolean bought = fresh.buyUpgrade(0, 2);
        System.out.println("LEDGER fresh: bought=" + bought + " audit=" + fresh.audit());
        fresh.treasury[0] += 5000;
        System.out.println("LEDGER cheated: audit=" + fresh.audit());
        com.oddlabs.tt.islandwars.HomeIsland back = com.oddlabs.tt.islandwars.HomeIsland.fromPeer(island.encode());
        System.out.println("ROUNDTRIP audit=" + back.audit() + " same=" + back.encode().equals(island.encode()));
    }

    private static AI create(String type, Player p, UnitInfo unit_info) {
        return switch (type) {
            case "expert" -> new ExpertAI(p, unit_info);
            case "expertA" -> ExpertAI.withOverrides(p, unit_info, overrides_a);
            case "expertB" -> ExpertAI.withOverrides(p, unit_info, overrides_b);
            case "hard" -> new AdvancedAI(p, unit_info, AdvancedAI.DIFFICULTY_HARD);
            case "normal" -> new AdvancedAI(p, unit_info, AdvancedAI.DIFFICULTY_NORMAL);
            case "easy" -> new AdvancedAI(p, unit_info, AdvancedAI.DIFFICULTY_EASY);
            case "adaptive" -> new AdvancedAI(p, unit_info, AdvancedAI.DIFFICULTY_NORMAL, true,
                    AdvancedAI.DIFFICULTY_NORMAL); // retunes itself live
            case "adaptive0", "adaptive1", "adaptive2", "adaptive3" -> { // adaptive, starting at a difficulty
                int d = type.charAt(8) - '0';
                yield new AdvancedAI(p, unit_info, d, true, d);
            }
            case "relay4", "relay5" -> { // an adaptive AI handing its tribe to the Expert's / Gauntlet's play at once
                AdvancedAI ai = new AdvancedAI(p, unit_info, AdvancedAI.DIFFICULTY_INSANE, true,
                        AdvancedAI.DIFFICULTY_INSANE);
                ai.startAtTier(type.charAt(5) - '0');
                yield ai;
            }
            case "ultra" -> createByClass("class:com.oddlabs.tt.player.ultra.UltraAI", p, unit_info);
            case "fable" -> createByClass("class:com.oddlabs.tt.player.fable.FableAI", p, unit_info);
            case "gauntlet" -> createByClass("class:com.oddlabs.tt.player.gauntlet.GauntletAI:", p, unit_info);
            default -> createByClass(type, p, unit_info);
        };
    }

    /**
     * {@code class:<fully.qualified.Name>} or {@code class:<Name>:<params>}: any AI with a public (Player, UnitInfo)
     * or (Player, UnitInfo, String) constructor, such as another project's AI compiled onto the classpath.
     */
    private static AI createByClass(String type, Player p, UnitInfo unit_info) {
        if (!type.startsWith("class:"))
            throw new IllegalArgumentException("unknown ai " + type);
        String spec = type.substring("class:".length());
        int colon = spec.indexOf(':');
        String name = colon < 0 ? spec : spec.substring(0, colon);
        try {
            Class<?> c = Class.forName(name);
            if (colon >= 0)
                return (AI) c.getConstructor(Player.class, UnitInfo.class, String.class).newInstance(p, unit_info,
                        spec.substring(colon + 1));
            return (AI) c.getConstructor(Player.class, UnitInfo.class).newInstance(p, unit_info);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("cannot create " + type, e);
        }
    }

    /** Short player name for an AI spec: the class's simple name for class specs. */
    private static String label(String type) {
        if (type.equals("expert"))
            return "Expert";
        if (type.equals("hard"))
            return "Hard";
        if (!type.startsWith("class:"))
            return type;
        String spec = type.substring("class:".length());
        int colon = spec.indexOf(':');
        String name = colon < 0 ? spec : spec.substring(0, colon);
        // Other projects' AIs by project, not class: fable's is called HardAI, easily mistaken for the stock one.
        if (name.contains(".fable."))
            return "Fable";
        if (name.contains(".ultra."))
            return "Ultra";
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static void initHiddenContext() {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!GLFW.glfwInit())
            throw new IllegalStateException("glfwInit failed");
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 1);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
        long window = GLFW.glfwCreateWindow(64, 64, "ai-sim", MemoryUtil.NULL, MemoryUtil.NULL);
        if (window == MemoryUtil.NULL)
            throw new IllegalStateException("could not create hidden window");
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
    }

    private AIMatchRunner() {
    }
}
