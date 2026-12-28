package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.Weather;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.procedural.Landscape;

// What beats what among the elements, and where, when and in what weather a people is at its best (New Tides only).
public final class Elements {

    /** Damage against the element one beats, and against the one one fears. */
    public static final float STRONG = 1.35f,
            FEEBLE = 0.8f;
    /** Damage on one's own kind of island, at one's own time of day, in weather of one's own element. */
    public static final float HOME = 0.1f,
            HOUR = 0.1f,
            STORMY = 0.2f;

    /** Fire melts ice, ice splits earth, earth grounds lightning, lightning strikes water, water drowns fire. */
    public static int prey(int e) {
        switch (e) {
            case ElementalTribe.EMBER:
                return ElementalTribe.FROST;
            case ElementalTribe.FROST:
                return ElementalTribe.STONE;
            case ElementalTribe.STONE:
                return ElementalTribe.STORM;
            case ElementalTribe.STORM:
                return ElementalTribe.TIDE;
            case ElementalTribe.TIDE:
                return ElementalTribe.EMBER;
        }
        return ElementalTribe.NONE;
    }

    public static float factor(int attacker, int target) {
        if (attacker == ElementalTribe.NONE || target == ElementalTribe.NONE) return 1f;
        return prey(attacker) == target ? STRONG : prey(target) == attacker ? FEEBLE : 1f;
    }

    /**
     * What a unit strikes with: its tribe's element; among the classic tribes the Fire Throwers have fire and the
     * Vikings' gods have thunder.
     */
    public static int ofBlow(Unit src) {
        var p = src.getOwner();
        int e = ElementalTribe.element(p);
        if (e != ElementalTribe.NONE || !ExtendedCombat.isVikings(p)) return e;
        if (src.getGodKind() != GodPowers.NONE) return ElementalTribe.STORM;
        return ExtendedCombat.uniqueKind(src) == ExtendedCombat.UNIQUE_1 ? ElementalTribe.EMBER : ElementalTribe.NONE;
    }

    // ------------------------------------------------------------------ home ground, hour and weather

    public static final int GROUND = 1,
            TIME = 2,
            WEATHER = 4;

    static boolean night(World w) {
        return w.isNightMatch();
    }

    /** Which of the three favours a tribe right now. */
    public static int favours(Player p) {
        var w = p.getWorld();
        if (w == null || !w.isExtended()) return 0;
        int e = ElementalTribe.element(p),
                f = 0;
        var land = w.getTerrainType();
        boolean night = night(w);
        if (e == ElementalTribe.NONE) {
            boolean vik = ExtendedCombat.isVikings(p);
            if (land == (vik ? Landscape.TerrainType.VIKING : Landscape.TerrainType.NATIVE)) f |= GROUND;
            if (vik == night) f |= TIME; // (Vikings by night, Natives by day)
            return f;
        }
        if (land == Landscape.TerrainType.ELEMENTAL) f |= GROUND;
        boolean sun = e == ElementalTribe.EMBER || e == ElementalTribe.STONE;
        if (sun != night) f |= TIME;
        var weather = w.getWeatherEvents();
        if (weather != null && suits(e, weather.getEvent())) f |= WEATHER;
        return f;
    }

    static boolean suits(int e, int ev) {
        switch (e) {
            case ElementalTribe.FROST:
                return ev == Weather.BLIZZARD || ev == Weather.HAIL;
            case ElementalTribe.EMBER:
                return ev == Weather.WILDFIRE || ev == Weather.HEATWAVE || ev == Weather.METEORS;
            case ElementalTribe.STORM:
                return ev == Weather.STORM;
            case ElementalTribe.TIDE:
                return ev == Weather.FLOOD || ev == Weather.FOG;
            case ElementalTribe.STONE:
                return ev == Weather.QUAKE || ev == Weather.TORNADO;
        }
        return false;
    }

    public static float damageOf(int favours) {
        return (1f + ((favours & GROUND) != 0 ? HOME : 0f) + ((favours & TIME) != 0 ? HOUR : 0f) + ((favours & WEATHER) != 0 ? STORMY : 0f));
    }

    /** How much further an Elemental tribe sees: a quarter on its own ground, by its own hour or in its own weather. */
    public static float sight(Player p) {
        return ElementalTribe.element(p) != ElementalTribe.NONE && current(p) != 0 ? 1.25f : 1f;
    }

    /** favours(p), worked out once a second. */
    public static int current(Player p) {
        int now = p.getWorld().getTick() / 50 + 1;
        if (p.getFavoursAt() != now) p.setFavours(favours(p), now);
        return p.getFavours();
    }

    /** The share of a blow's damage that comes from the elements and from home ground, hour and weather. */
    public static float blow(Unit src, Selectable<?> target) {
        float f = damageOf(current(src.getOwner()));
        int e = ofBlow(src);
        return e == ElementalTribe.NONE ? f : f * factor(e, ElementalTribe.element(target.getOwner()));
    }

    /** One line for the unit's card: what helps it here and now. */
    public static String line(Player p) {
        int f = p.getWorld().isExtended() ? current(p) : 0;
        if (f == 0) return null;
        String why = ((f & GROUND) != 0 ? "home ground" : "") + ((f & TIME) != 0 ? ((f & GROUND) != 0 ? ", " : "") + (night(
                p.getWorld()) ? "night" : "day") : "") + ((f & WEATHER) != 0 ? ((f & 3) != 0 ? ", " : "") + "its weather" : "");
        return "+" + Math.round((damageOf(f) - 1f) * 100f) + "% damage (" + why + ")";
    }

    public static String counterLine(Player p) {
        int e = ElementalTribe.element(p);
        if (e == ElementalTribe.NONE) return null;
        int fears = ElementalTribe.NONE;
        for (int i = 1; i < ElementalTribe.NUM; i++) if (prey(i) == e) fears = i;
        return "Beats " + ElementalTribe.name(prey(e)) + ", fears " + ElementalTribe.name(fears);
    }
}
