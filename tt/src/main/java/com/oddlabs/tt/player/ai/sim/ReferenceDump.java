package com.oddlabs.tt.player.ai.sim;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.CraftContainer;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.MultiWeaponDeployContainer;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.TierContainer;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.Unlocks;
import com.oddlabs.tt.model.weapon.MeleeFactory;
import com.oddlabs.tt.model.weapon.WeaponFactory;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The New Tides reference, read off the game itself (headless, AIMatchRunner --dump-reference FILE): every unit and
 * building of both tribes with their stats, what each costs and where it is made, and every upgrade with its levels'
 * costs and times. Written as JSON for the reference document. Sim-only (not ported).
 */
final class ReferenceDump {
    private ReferenceDump() {
    }

    private static final String[] STORES = {"wood", "rock", "iron", "chicken", "gold", "crystal", "herbs", "coal", "diamond"};

    private static String q(String s) {
        return s == null ? "null" : "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private static String cost(int[] c) {
        StringBuilder sb = new StringBuilder("{");
        if (c != null)
            for (int i = 0; i < c.length && i < STORES.length; i++)
                if (c[i] != 0)
                    sb.append(sb.length() > 1 ? "," : "").append(q(STORES[i])).append(':').append(c[i]);
        return sb.append('}').toString();
    }

    private static String weaponName(Class<?> c) {
        return c == null ? null : c.getSimpleName();
    }

    private static LandBuilding build(Player p, int id) {
        UnitGrid grid = p.getWorld().getUnitGrid();
        BuildingTemplate t = p.getRace().getBuildingTemplate(id);
        int sx = UnitGrid.toGridCoordinate(p.getStartX()), sy = UnitGrid.toGridCoordinate(p.getStartY());
        for (int r = 6; r < 120; r++)
            for (int dx = -r; dx <= r; dx += 2)
                for (int dy : new int[]{-r, r}) {
                    int x = sx + dx, y = sy + dy;
                    if (x < 4 || y < 4 || x >= grid.getGridSize() - 4 || y >= grid.getGridSize() - 4)
                        continue;
                    if (!LandBuilding.isPlacingLegal(grid, t, x, y))
                        continue;
                    LandBuilding b = (LandBuilding) t.create(p, x, y);
                    b.place();
                    b.repair(b.getEffectiveMaxHitPoints() * 4);
                    return b;
                }
        return null;
    }

    static void write(World w, String file) throws IOException {
        StringBuilder out = new StringBuilder("{\"races\":[");
        Player[] players = w.getPlayers();
        for (int pi = 0; pi < players.length && pi < 2; pi++) {
            Player p = players[pi];
            Race race = p.getRace();
            boolean vik = com.oddlabs.tt.model.ExtendedCombat.isVikings(p);
            if (pi > 0)
                out.append(',');
            out.append("{\"race\":").append(q(vik ? "Vikings" : "Natives"));
            // what each building makes
            List<String> made = new ArrayList<>();
            StringBuilder buildings = new StringBuilder();
            for (int id = 0; id < Race.NUM_BUILDINGS; id++) {
                BuildingTemplate t = race.getBuildingTemplate(id);
                if (t == null || id == Race.BUILDING_BRIDGE)
                    continue;
                LandBuilding b = id == Race.BUILDING_SHIP ? null : build(p, id);
                if (buildings.length() > 0)
                    buildings.append(',');
                buildings.append("{\"id\":").append(id).append(",\"name\":").append(q(t.getName())).append(
                        ",\"hp\":").append(b != null ? b.getEffectiveMaxHitPoints() : t.getMaxHitPoints()).append(
                                ",\"size\":").append(t.getPlacingSize()).append(",\"placed\":").append(b != null);
                StringBuilder trains = new StringBuilder(), research = new StringBuilder(), tiers = new StringBuilder();
                if (b != null && !b.isDead()) {
                    for (DeployType d : DeployType.values()) {
                        DeployContainer c = b.getDeployContainer(d);
                        if (c == null)
                            continue;
                        int unit = com.oddlabs.tt.gui.UnitInfoText.unitFor(d);
                        if (c instanceof ResearchContainer rc) {
                            int u = rc.getUpgrade();
                            if (research.length() > 0)
                                research.append(',');
                            research.append(u);
                        } else if (c instanceof TierContainer tc) {
                            if (tiers.length() > 0)
                                tiers.append(',');
                            tiers.append("{\"kind\":").append(tc.getKind()).append(",\"cost\":").append(cost(
                                    TierContainer.getCost(tc.getKind()))).append(",\"seconds\":").append(
                                            TierContainer.getSeconds(tc.getKind())).append('}');
                        } else if (c instanceof com.oddlabs.tt.model.GodContainer gc) { // the gods: diamond weapons and an offering
                            made.add("{\"unit\":" + gc.getUnit() + ",\"building\":" + q(
                                    t.getName()) + ",\"seconds\":" + gc.getSeconds() + ",\"weapon\":\"DiamondWeapon\",\"weapons\":" + gc.getWeapons() + ",\"cost\":" + cost(
                                            gc.getCost()) + ",\"limit\":1,\"needs\":null}");
                            if (trains.length() > 0)
                                trains.append(',');
                            trains.append(gc.getUnit());
                        } else if (unit >= 0) {
                            int weapons = c instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : c instanceof RareDeployContainer r ? r.getWeaponsPerUnit() : c.getDeploySupplyType() != null ? 1 : 0;
                            String s = "{\"unit\":" + unit + ",\"building\":" + q(
                                    t.getName()) + ",\"seconds\":" + c.getSecondsPerDeploy() + ",\"weapon\":" + q(
                                            weaponName(
                                                    c.getDeploySupplyType())) + ",\"weapons\":" + weapons + ",\"cost\":" + cost(
                                                            c instanceof RareDeployContainer r ? r.getCost() : null) + ",\"limit\":" + (c instanceof RareDeployContainer r ? r.getLimit() : 0) + ",\"needs\":" + (c instanceof RareDeployContainer r
                                                                    && r.getRequiredBuilding() >= 0 ? q(
                                                                            race.getBuildingTemplate(
                                                                                    r.getRequiredBuilding()).getName()) : "null") + "}";
                            made.add(s);
                            if (trains.length() > 0)
                                trains.append(',');
                            trains.append(unit);
                        } else if (c instanceof CraftContainer cc) {
                            if (trains.length() > 0)
                                trains.append(',');
                            trains.append(q("craft:" + d.name()));
                        }
                    }
                }
                buildings.append(",\"trains\":[").append(trains).append("],\"research\":[").append(research).append(
                        "],\"tiers\":[").append(tiers).append("]}");
            }
            out.append(",\"buildings\":[").append(buildings).append(']');
            out.append(",\"training\":[").append(String.join(",", made)).append(']');
            // the units
            out.append(",\"units\":[");
            for (int k = 0; k < Race.NUM_UNITS; k++) {
                UnitTemplate t = race.getUnitTemplate(k);
                if (k > 0)
                    out.append(',');
                WeaponFactory f = t.getWeaponFactory();
                Abilities a = t.getAbilities();
                float[] row = com.oddlabs.tt.model.NewTidesStats.row(vik, k); // what New Tides plays
                out.append("{\"kind\":").append(k).append(",\"name\":").append(q(t.getName())).append(
                        ",\"stats\":").append(q(com.oddlabs.tt.gui.UnitInfoText.statsLine(t, row))).append(
                                ",\"hp\":").append(t.getMaxHitPoints()).append(",\"speed\":").append(
                                        t.getMetersPerSecond()).append(",\"defense\":").append(
                                                row != null ? row[com.oddlabs.tt.model.NewTidesStats.DODGE] : t.getDefenseChance()).append(
                                                        ",\"hit\":").append(f.getHitChance()).append(
                                                                ",\"range\":").append(f.getRange()).append(
                                                                        ",\"melee\":").append(
                                                                                f instanceof MeleeFactory).append(
                                                                                        ",\"spin\":").append(
                                                                                                f instanceof MeleeFactory m ? m.getSpinRadius() : 0f).append(
                                                                                                        ",\"weapon\":").append(
                                                                                                                q(weaponName(
                                                                                                                        f.getType()))).append(
                                                                                                                                ",\"role\":").append(
                                                                                                                                        q(com.oddlabs.tt.gui.UnitInfoText.counterLines(
                                                                                                                                                com.oddlabs.tt.model.Counters.role(
                                                                                                                                                        race,
                                                                                                                                                        k,
                                                                                                                                                        vik)))).append(
                                                                                                                                                                ",\"magic\":").append(
                                                                                                                                                                        a.hasAbilities(
                                                                                                                                                                                Abilities.MAGIC)).append(
                                                                                                                                                                                        '}');
            }
            out.append("]}");
        }
        out.append("],\"weapons\":{\"rock\":").append(costOf(LandBuilding.COST_ROCK_WEAPON)).append(
                ",\"iron\":").append(costOf(LandBuilding.COST_IRON_WEAPON)).append(",\"chicken\":").append(costOf(
                        LandBuilding.COST_RUBBER_WEAPON)).append(",\"crystal\":").append(cost(
                                CraftContainer.CRYSTAL_COST)).append(",\"diamond\":").append(cost(
                                        CraftContainer.DIAMOND_COST)).append(",\"darts_natives\":").append(cost(
                                                CraftContainer.DARTS_COST_NATIVES)).append(
                                                        ",\"firepots_vikings\":").append(cost(
                                                                CraftContainer.DARTS_COST_VIKINGS)).append('}');
        // the upgrades
        out.append(",\"upgrades\":[");
        for (int u = 0; u < ResearchContainer.NUM_UPGRADES; u++) {
            if (u > 0)
                out.append(',');
            int max = ResearchContainer.getMaxLevel(u);
            out.append("{\"id\":").append(u).append(",\"max\":").append(max).append(",\"levels\":[");
            for (int l = 0; l < max; l++) {
                if (l > 0)
                    out.append(',');
                out.append("{\"natives\":").append(cost(ResearchContainer.getCost(u, l, false))).append(
                        ",\"vikings\":").append(cost(ResearchContainer.getCost(u, l, true))).append(
                                ",\"seconds\":").append(ResearchContainer.getSeconds(l)).append('}');
            }
            out.append("],\"key\":").append(Unlocks.upgrade(u)).append('}');
        }
        out.append("]}");
        Files.writeString(Path.of(file), out.toString());
        System.out.println("REFERENCE written to " + file);
    }

    private static String costOf(com.oddlabs.tt.model.Cost c) {
        StringBuilder sb = new StringBuilder("{");
        Class<?>[] types = c.getSupplyTypes();
        int[] n = c.getSupplyAmounts();
        for (int i = 0; i < types.length; i++) {
            String name = types[i].getSimpleName().replace("Supply", "").toLowerCase();
            if (name.equals("tree"))
                name = "wood";
            if (name.equals("rubber"))
                name = "chicken";
            sb.append(i > 0 ? "," : "").append(q(name)).append(':').append(n[i]);
        }
        return sb.append('}').toString();
    }
}
