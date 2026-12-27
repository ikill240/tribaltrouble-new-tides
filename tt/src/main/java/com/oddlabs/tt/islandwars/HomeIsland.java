package com.oddlabs.tt.islandwars;

import com.oddlabs.tt.render.Renderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Island Wars: a player's home island, kept on the player's own computer (one per profile name). What stands on it,
 * its upgrades, its size, its treasury (gold, diamonds, crystal) and its raid shield, plus a ledger of every gain and
 * every purchase. The file is signed (HMAC-SHA-256 with a key only this computer has), so an edited file is noticed;
 * the ledger lets the other player check that what the island has adds up (see {@link #audit}).
 */
public final class HomeIsland {
    /** A raid that destroys this much of an island gives it a shield. */
    public static final float SHIELD_DAMAGE = .75f;
    public static final long SHIELD_MILLIS = 48L * 3600L * 1000L;
    /** What a new island starts with. */
    public static final int[] START_TREASURY = {200, 2, 6};
    /** The most one Island Wars game can bring in ({gold, diamonds, crystal}); raids may bring in their loot on top. */
    public static final int[] GAME_PRIZE_CAP = {120, 3, 10};
    /** The most one raid can loot. */
    public static final int[] RAID_LOOT_CAP = {2500, 25, 80};
    /** The share of its treasury a raid that levels the island takes. */
    public static final float LOOT_SHARE = .25f;

    public final @NonNull String nick;
    public int race; // 0 Natives, 1 Vikings
    public int terrain; // 0 tropical, 1 northern
    public int seed;
    public int size; // 0..3, IslandUpgrades.SIZE_METERS
    public final int[] treasury = new int[3]; // gold, diamonds, crystal
    public final int[] upgrades = new int[IslandUpgrades.NUM];
    /** What stands on the island: {template, dx, dy, tier} per building, relative to the tribe's start. */
    public int @NonNull [] buildings = new int[0];
    public long shield_until;
    /**
     * How much of the island's wood and stone the stays at home have used up, in per cent, and when it was first cut
     * into (it all grows back REGROW_MILLIS after that).
     */
    public int depletion;
    public long depleted_at;
    public static final long REGROW_MILLIS = 12L * 3600L * 1000L;
    private final List<String> ledger = new ArrayList<>();
    private boolean tampered;

    public HomeIsland(@NonNull String nick) {
        this.nick = nick;
        this.seed = seedOf(nick);
    }

    public static int seedOf(@NonNull String nick) {
        int h = 0x2545F491;
        for (char c : nick.toLowerCase().toCharArray())
            h = h * 31 + c;
        return h & 0x7fffffff;
    }

    public boolean isTampered() {
        return tampered;
    }

    /** The share of the island's woods and quarries there is to harvest (all of it again once they have grown back). */
    public float resourcesLeft(long now) {
        if (depletion > 0 && (depleted_at <= 0 || now - depleted_at >= REGROW_MILLIS || now < depleted_at)) {
            depletion = 0;
            depleted_at = 0;
        }
        return Math.max(.25f, 1f - depletion / 100f);
    }

    /** What a stay at home has used up so far (the clock starts with the first cut). */
    public void setDepletion(int percent, long now) {
        int p = Math.clamp(percent, 0, 75);
        if (p <= 0)
            depleted_at = 0;
        else if (depletion <= 0 || depleted_at <= 0)
            depleted_at = now;
        depletion = p;
    }

    public boolean isShielded(long now) {
        return shield_until > now;
    }

    public int buildingCap() {
        return IslandUpgrades.SIZE_BUILDINGS[size];
    }

    public int metersPerWorld() {
        return IslandUpgrades.SIZE_METERS[size];
    }

    // ---------------------------------------------------------------- treasury

    public boolean canAfford(int @NonNull [] cost) {
        for (int i = 0; i < 3; i++)
            if (treasury[i] < cost[i])
                return false;
        return true;
    }

    /** Buys the next level of an upgrade; false when it is at its top or too dear. */
    public boolean buyUpgrade(int upgrade, long now) {
        int level = upgrades[upgrade];
        if (level >= IslandUpgrades.maxLevel(upgrade))
            return false;
        int[] c = IslandUpgrades.cost(upgrade, level);
        if (!canAfford(c))
            return false;
        for (int i = 0; i < 3; i++)
            treasury[i] -= c[i];
        upgrades[upgrade]++;
        ledger.add(now + ":U:" + upgrade + ":" + upgrades[upgrade]);
        return true;
    }

    public boolean growIsland(long now) {
        if (size >= IslandUpgrades.maxSize())
            return false;
        int[] c = IslandUpgrades.sizeCost(size + 1);
        if (!canAfford(c))
            return false;
        for (int i = 0; i < 3; i++)
            treasury[i] -= c[i];
        size++;
        ledger.add(now + ":Z:" + size);
        return true;
    }

    /**
     * What an Island Wars game brought in (capped); kind 'W' won, 'P' played, 'R' a raid's loot, 'D' a raid held off.
     */
    public void earn(char kind, int @NonNull [] gain, @NonNull String against, long now) {
        int[] cap = kind == 'R' ? RAID_LOOT_CAP : GAME_PRIZE_CAP;
        int[] g = new int[3];
        for (int i = 0; i < 3; i++) {
            g[i] = Math.clamp(gain[i], 0, cap[i]);
            treasury[i] += g[i];
        }
        ledger.add(now + ":" + kind + ":" + g[0] + ":" + g[1] + ":" + g[2] + ":" + clean(against));
    }

    /** Loot a raid carried off. */
    public void lose(int @NonNull [] loss, @NonNull String against, long now) {
        int[] l = new int[3];
        for (int i = 0; i < 3; i++) {
            l[i] = Math.clamp(loss[i], 0, treasury[i]);
            treasury[i] -= l[i];
        }
        ledger.add(now + ":L:" + l[0] + ":" + l[1] + ":" + l[2] + ":" + clean(against));
    }

    /** What a raid can take at most, before the damage share: a quarter of the treasury, capped. */
    public int @NonNull [] lootable() {
        int[] l = new int[3];
        for (int i = 0; i < 3; i++)
            l[i] = Math.min(RAID_LOOT_CAP[i], (int) (treasury[i] * LOOT_SHARE));
        return l;
    }

    private static @NonNull String clean(@NonNull String s) {
        return s.replace(':', '_').replace('\n', ' ').replace('|', '_').replace(';', '_');
    }

    // ---------------------------------------------------------------- the check

    /**
     * Whether the island adds up: the treasury is what the ledger brought in less what it spent and lost, every
     * upgrade level and the island's size were paid for, no game brought in more than a game can, the island holds no
     * more buildings than its size allows. Returns what is wrong, or null. Also used on another player's island.
     */
    public @Nullable String audit() {
        if (tampered)
            return "file edited";
        long[] in = {START_TREASURY[0], START_TREASURY[1], START_TREASURY[2]};
        int[] lv = new int[IslandUpgrades.NUM];
        int sz = 0;
        long last = 0;
        for (String e : ledger) {
            String[] p = e.split(":");
            if (p.length < 3)
                return "bad ledger";
            long t;
            try {
                t = Long.parseLong(p[0]);
            } catch (NumberFormatException x) {
                return "bad ledger";
            }
            if (t < last)
                return "ledger out of order";
            last = t;
            try {
                switch (p[1]) {
                    case "U" -> {
                        int u = Integer.parseInt(p[2]), l = Integer.parseInt(p[3]);
                        if (u < 0 || u >= IslandUpgrades.NUM || l != lv[u] + 1 || l > IslandUpgrades.maxLevel(u))
                            return "upgrade out of turn";
                        int[] c = IslandUpgrades.cost(u, lv[u]);
                        for (int i = 0; i < 3; i++)
                            in[i] -= c[i];
                        lv[u] = l;
                    }
                    case "Z" -> {
                        int s = Integer.parseInt(p[2]);
                        if (s != sz + 1 || s > IslandUpgrades.maxSize())
                            return "size out of turn";
                        int[] c = IslandUpgrades.sizeCost(s);
                        for (int i = 0; i < 3; i++)
                            in[i] -= c[i];
                        sz = s;
                    }
                    case "W", "P", "D", "R" -> {
                        int[] cap = p[1].equals("R") ? RAID_LOOT_CAP : GAME_PRIZE_CAP;
                        for (int i = 0; i < 3; i++) {
                            int g = Integer.parseInt(p[2 + i]);
                            if (g < 0 || g > cap[i])
                                return "a game paid too much";
                            in[i] += g;
                        }
                    }
                    case "L" -> {
                        for (int i = 0; i < 3; i++)
                            in[i] -= Integer.parseInt(p[2 + i]);
                    }
                    default -> {
                        return "bad ledger";
                    }
                }
            } catch (RuntimeException x) {
                return "bad ledger";
            }
            for (long v : in)
                if (v < 0)
                    return "spent more than it had";
        }
        for (int i = 0; i < 3; i++)
            if (in[i] != treasury[i])
                return "treasury doesn't add up";
        for (int u = 0; u < IslandUpgrades.NUM; u++)
            if (lv[u] != upgrades[u])
                return "upgrades not paid for";
        if (sz != size)
            return "size not paid for";
        if (buildings.length / 4 > buildingCap())
            return "too many buildings";
        return null;
    }

    // ---------------------------------------------------------------- text

    /** The whole island as text (for the file, and for the other player in a raid). */
    public @NonNull String encode() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("v", "1");
        m.put("nick", nick);
        m.put("race", Integer.toString(race));
        m.put("terrain", Integer.toString(terrain));
        m.put("seed", Integer.toString(seed));
        m.put("size", Integer.toString(size));
        m.put("treasury", ints(treasury));
        m.put("upgrades", ints(upgrades));
        m.put("buildings", ints(buildings));
        m.put("shield", Long.toString(shield_until));
        m.put("depletion", Integer.toString(depletion));
        m.put("depleted_at", Long.toString(depleted_at));
        m.put("ledger", String.join(";", ledger));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet())
            sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        return sb.toString();
    }

    public static @NonNull HomeIsland decode(@NonNull String text) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq > 0)
                m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
        HomeIsland h = new HomeIsland(m.getOrDefault("nick", "?"));
        h.race = parse(m.get("race"));
        h.terrain = parse(m.get("terrain"));
        h.seed = m.containsKey("seed") ? parse(m.get("seed")) : h.seed;
        h.size = Math.clamp(parse(m.get("size")), 0, IslandUpgrades.maxSize());
        copy(ints(m.get("treasury")), h.treasury);
        copy(ints(m.get("upgrades")), h.upgrades);
        int[] b = ints(m.get("buildings"));
        h.buildings = b.length % 4 == 0 ? b : new int[0];
        try {
            h.shield_until = Long.parseLong(m.getOrDefault("shield", "0").trim());
        } catch (NumberFormatException e) {
            h.shield_until = 0;
        }
        h.depletion = Math.clamp(parse(m.get("depletion")), 0, 75);
        try {
            h.depleted_at = Long.parseLong(m.getOrDefault("depleted_at", "0").trim());
        } catch (NumberFormatException e) {
            h.depleted_at = 0;
        }
        String l = m.getOrDefault("ledger", "");
        if (!l.isEmpty())
            for (String e : l.split(";"))
                h.ledger.add(e);
        return h;
    }

    private static int parse(@Nullable String s) {
        try {
            return s == null ? 0 : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void copy(int @NonNull [] from, int @NonNull [] to) {
        for (int i = 0; i < to.length && i < from.length; i++)
            to[i] = from[i];
    }

    public static @NonNull String ints(int @NonNull [] a) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++)
            sb.append(i == 0 ? "" : ",").append(a[i]);
        return sb.toString();
    }

    public static int @NonNull [] ints(@Nullable String s) {
        if (s == null || s.isBlank())
            return new int[0];
        String[] p = s.trim().split(",");
        int[] a = new int[p.length];
        for (int i = 0; i < p.length; i++)
            a[i] = parse(p[i]);
        return a;
    }

    // ---------------------------------------------------------------- the file

    private static @Nullable Path dir() {
        if (Renderer.getLocalInput() == null || Renderer.getLocalInput().getGameDir() == null)
            return null;
        return Renderer.getLocalInput().getGameDir().resolve("islandwars");
    }

    private static @NonNull String secret() {
        Path d = dir();
        if (d == null)
            return "no-dir";
        Path f = d.resolve("island.key");
        try {
            if (Files.exists(f))
                return Files.readString(f).trim();
            Files.createDirectories(d);
            long x = System.nanoTime() ^ System.currentTimeMillis() * 0x9E3779B97F4A7C15L ^ (long) d.hashCode() << 17;
            java.util.Random r = new java.util.Random(x);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 4; i++)
                sb.append(Long.toHexString(r.nextLong() ^ System.nanoTime()));
            String key = Sha256.hex(Sha256.hash(Sha256.utf8(sb.toString())));
            Files.writeString(f, key);
            return key;
        } catch (Exception e) {
            return "no-key";
        }
    }

    private static @Nullable Path file(@NonNull String nick) {
        Path d = dir();
        return d == null ? null : d.resolve(nick.toLowerCase().replaceAll("[^a-z0-9_]", "_") + ".island");
    }

    /** This profile's island: from its file, or a new one. */
    public static @NonNull HomeIsland load(@NonNull String nick, int race) {
        Path f = file(nick);
        try {
            if (f != null && Files.exists(f)) {
                String text = Files.readString(f);
                int s = text.lastIndexOf("sig=");
                String body = s >= 0 ? text.substring(0, s) : text;
                String sig = s >= 0 ? text.substring(s + 4).trim() : "";
                HomeIsland h = decode(body);
                h.tampered = !sig.equals(Sha256.hmacHex(secret() + "|" + nick.toLowerCase(), body));
                return h;
            }
        } catch (Exception e) {
            // unreadable: a new island
        }
        HomeIsland h = new HomeIsland(nick);
        h.race = race;
        for (int i = 0; i < 3; i++)
            h.treasury[i] = START_TREASURY[i];
        return h;
    }

    public void save() {
        Path f = file(nick);
        if (f == null)
            return;
        try {
            Files.createDirectories(f.getParent());
            String body = encode();
            Files.writeString(f, body + "sig=" + Sha256.hmacHex(secret() + "|" + nick.toLowerCase(), body) + "\n");
        } catch (Exception e) {
            IO.println("Island Wars: couldn't save the island: " + e);
        }
    }

    /** A copy as the other player sees it (the file's own check can't be made there). */
    public static @NonNull HomeIsland fromPeer(@NonNull String text) {
        return decode(text);
    }
}
