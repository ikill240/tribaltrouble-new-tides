package com.oddlabs.tt.gui;

import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.model.Counters;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.Elements;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.GodPowers;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.weapon.MeleeFactory;
import com.oddlabs.tt.model.weapon.WeaponFactory;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ResourceBundle;

/**
 * The unit card in tooltips (TT2): a unit's health, damage, reach and speed, its battlefield role and which roles it
 * counters (and is countered by) - for the armory's training buttons and for a unit under the mouse.
 */
public final class UnitInfoText {
    private static final ResourceBundle bundle = ResourceBundle.getBundle(UnitInfoText.class.getName());

    public static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    private UnitInfoText() {
    }

    /** The unit a training (deploy) order makes, or -1. */
    public static int unitFor(@Nullable DeployType type) {
        if (type == null)
            return -1;
        return switch (type) {
            case ROCK_WARRIOR -> Race.UNIT_WARRIOR_ROCK;
            case IRON_WARRIOR -> Race.UNIT_WARRIOR_IRON;
            case RUBBER_WARRIOR -> Race.UNIT_WARRIOR_RUBBER;
            case PEON -> Race.UNIT_PEON;
            case CHAMPION -> Race.UNIT_CHAMPION;
            case SCOUT -> Race.UNIT_SCOUT;
            case SHAMAN -> Race.UNIT_SHAMAN;
            case SLINGER -> Race.UNIT_SLINGER;
            case MELEE_LIGHT -> Race.UNIT_MELEE_LIGHT;
            case MELEE_HEAVY -> Race.UNIT_MELEE_HEAVY;
            case UNIQUE_1 -> Race.UNIT_UNIQUE_1;
            case UNIQUE_2 -> Race.UNIT_UNIQUE_2;
            case CRYSTAL_WARRIOR -> Race.UNIT_CRYSTAL;
            case DIAMOND_GUARD -> Race.UNIT_DIAMOND;
            case UNIQUE_3 -> Race.UNIT_UNIQUE_3;
            case MINOR_GOD -> Race.UNIT_MINOR_GOD;
            case MAJOR_GOD -> Race.UNIT_MAJOR_GOD;
            case ELITE_1 -> Race.UNIT_ELITE_1;
            case ELITE_2 -> Race.UNIT_ELITE_2;
            case ELITE_3 -> Race.UNIT_ELITE_3;
            case SPINNER -> Race.UNIT_SPINNER;
            default -> -1;
        };
    }

    private static int damage(@NonNull WeaponFactory f) {
        if (f instanceof MeleeFactory m)
            return m.getDamage();
        Class<?> t = f.getType();
        String n = t == null ? "" : t.getSimpleName();
        return n.startsWith("Rock") ? 1 : n.startsWith("Diamond") ? 4 : n.startsWith("Crystal") ? 3 : 2;
    }

    /** "Health 12 Damage 2 Reach 18 m Speed 4.2" for a race's unit. */
    public static @NonNull String statsLine(@NonNull UnitTemplate t) {
        return statsLine(t, t.getMaxHitPoints() * (t.getAbilities().isWarrior() ? 4 : 2)); // (TT2 health)
    }

    private static @NonNull String statsLine(@NonNull UnitTemplate t, int hp) {
        return statsLine(t, hp, null);
    }

    /** As the game plays it: a New Tides unit's stats from its NewTidesStats row (null: RacesResources'). */
    public static @NonNull String statsLine(@NonNull UnitTemplate t, float @Nullable [] row) {
        int hp = row != null && row[com.oddlabs.tt.model.NewTidesStats.HEALTH] > 0f && !t.getAbilities().hasAbilities(
                com.oddlabs.tt.model.Abilities.MAGIC) ? Math.round(
                        row[com.oddlabs.tt.model.NewTidesStats.HEALTH]) : t.getMaxHitPoints() * (t.getAbilities().isWarrior() ? 4 : 2);
        return statsLine(t, hp, row);
    }

    private static @NonNull String statsLine(@NonNull UnitTemplate t, int hp, float @Nullable [] row) {
        WeaponFactory f = t.getWeaponFactory();
        int dmg = row != null ? Math.round(row[com.oddlabs.tt.model.NewTidesStats.DAMAGE]) : damage(f);
        float reach = row != null && row[com.oddlabs.tt.model.NewTidesStats.REACH] > 0f
                && f.getRange() > 1f ? row[com.oddlabs.tt.model.NewTidesStats.REACH] : f.getRange();
        float speed = row != null
                && row[com.oddlabs.tt.model.NewTidesStats.SPEED] > 0f ? row[com.oddlabs.tt.model.NewTidesStats.SPEED] : t.getMetersPerSecond();
        return i18n("stats", hp, dmg, reach <= 1f ? i18n("melee") : i18n("reach", Math.round(reach)),
                String.format("%.1f", speed));
    }

    /** "Role: ...", "Strong against: ...", "Weak against: ..." lines. */
    public static @NonNull String counterLines(int role) {
        StringBuilder strong = new StringBuilder(), weak = new StringBuilder();
        for (int r = 0; r < Counters.NUM_ROLES; r++) {
            if (Counters.factor(role, r) > 1f)
                strong.append(strong.isEmpty() ? "" : ", ").append(i18n("role" + r));
            if (Counters.factor(r, role) > 1f)
                weak.append(weak.isEmpty() ? "" : ", ").append(i18n("role" + r));
        }
        StringBuilder sb = new StringBuilder(i18n("role", i18n("role" + role)));
        if (!strong.isEmpty())
            sb.append('\n').append(i18n("strong", strong));
        if (!weak.isEmpty())
            sb.append('\n').append(i18n("weak", weak));
        return sb.toString();
    }

    /** What the tribe's element beats and fears, and what helps it here and now. */
    static String elementLines(Player p) {
        if (!p.getWorld().isExtended()) {
            return "";
        }
        String counter = Elements.counterLine(p), now = Elements.line(p);
        return (counter == null ? "" : "\n" + counter) + (now == null ? "" : "\n" + now);
    }

    /** The card for training a unit (no title line - the spinner's own tip comes first). */
    public static @NonNull String forTraining(@NonNull Player p, int unit) {
        Race race = p.getRace();
        UnitTemplate t = race.getUnitTemplate(unit);
        float[] row = p.getWorld().isExtended() ? ElementalTribe.row(p, unit) : null;
        if (row == null && p.getWorld().isExtended())
            row = com.oddlabs.tt.model.NewTidesStats.row(ExtendedCombat.isVikings(p), unit);
        String card = statsLine(t, row) + "\n" + counterLines(Counters.role(race, unit, ExtendedCombat.isVikings(p)));
        card += elementLines(p);
        if (unit >= Race.UNIT_ELITE_1 && unit <= Race.UNIT_ELITE_3) // what it will learn
            card += "\n" + passivesLine(unit - Race.UNIT_ELITE_1 + 1, 0);
        return card;
    }

    /** "Learns: Hardened (rank 1), Cleave (rank 2), Last Stand (rank 3)" - the ones learned marked. */
    private static @NonNull String passivesLine(int kind, int rank) {
        StringBuilder sb = new StringBuilder();
        for (int r = 1; r <= com.oddlabs.tt.model.ElitePowers.MAX_RANK; r++) {
            if (r > 1)
                sb.append(", ");
            String name = i18n(com.oddlabs.tt.model.ElitePowers.passiveKey(kind, r));
            sb.append(r <= rank ? i18n("elite_learned", name) : i18n("elite_at_rank", name, r));
        }
        return i18n("elite_passives", sb);
    }

    /** The card for a unit in the world. */
    public static @NonNull String forUnit(@NonNull Unit u) {
        StringBuilder sb = new StringBuilder(i18n("health_now", u.getHitPoints(), u.getEffectiveMaxHitPoints()));
        if (u.getGodKind() != GodPowers.NONE)
            sb.append("  ").append(i18n("god_kills", u.getGodKills()));
        if (FogOfWar.hides(u)) {
            sb.append("  ").append(i18n("hidden"));
        }
        int elite = u.getEliteKind(); // rank and experience
        if (elite != com.oddlabs.tt.model.ElitePowers.NONE) {
            int rank = com.oddlabs.tt.model.ElitePowers.rank(u);
            int next = com.oddlabs.tt.model.ElitePowers.nextRankPoints(u);
            sb.append("  ").append(next > 0 ? i18n("elite_rank", rank, com.oddlabs.tt.model.ElitePowers.points(u),
                    next) : i18n("elite_rank_max", rank));
            sb.append('\n').append(passivesLine(elite, rank));
        }
        sb.append('\n').append(statsLine(u.getTemplate(), u.getEffectiveMaxHitPoints(), u.newTidesRow()));
        sb.append('\n').append(counterLines(Counters.role(u)));
        sb.append(elementLines(u.getOwner()));
        return sb.toString();
    }

    /** "Locked - learn it in the campaign". */
    public static @NonNull String locked() {
        return i18n("locked");
    }
}
