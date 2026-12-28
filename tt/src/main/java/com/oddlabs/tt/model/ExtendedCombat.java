package com.oddlabs.tt.model;

import com.oddlabs.tt.util.Target;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules: what happens around a blow on top of its damage - the race weapons (poison darts and Poison Tips
 * for the Natives, burning axes and Fire Axes for the Vikings), the Berserker's fury and chicken-barbed buildings
 * stinging their attackers back. Called by the weapons right after they hit; does nothing outside the Extended
 * rules.
 */
public final class ExtendedCombat {
    public static final int NONE = 0;
    public static final int UNIQUE_1 = 1; // Blowgunner / Fire Thrower
    public static final int UNIQUE_2 = 2; // Jaguar Warrior / Berserker
    public static final int UNIQUE_3 = 3; // Dart Master / Shield Maiden
    public static final int CRYSTAL = 4; // Crystal Thrower / Crystal Raider
    public static final int DIAMOND = 5; // Diamond Guard
    private static final float SHARD_RADIUS = 2.5f; // a crystal hit splinters onto one more enemy this close
    private static final float SHIELD_BLOCK = .4f; // the Shield Maiden turns this share of thrown weapons

    private static final float REFLECT_RANGE = 30f; // anyone who could have hit it

    private ExtendedCombat() {
    }

    public static boolean isVikings(@NonNull Player p) {
        return p.getRace() == p.getWorld().getRacesResources().getRace(RacesResources.RACE_VIKINGS);
    }

    /** UNIQUE_1 / UNIQUE_2 for the race's own unique units, else NONE. */
    public static int uniqueKind(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        UnitTemplate t = u.getTemplate();
        if (t == race.getUnitTemplate(Race.UNIT_UNIQUE_1))
            return UNIQUE_1;
        if (t == race.getUnitTemplate(Race.UNIT_UNIQUE_2))
            return UNIQUE_2;
        if (t == race.getUnitTemplate(Race.UNIT_UNIQUE_3))
            return UNIQUE_3;
        if (t == race.getUnitTemplate(Race.UNIT_CRYSTAL))
            return CRYSTAL;
        if (t == race.getUnitTemplate(Race.UNIT_DIAMOND))
            return DIAMOND;
        return NONE;
    }

    /** Extra damage before the blow lands: a wounded Berserker hits one harder. */
    public static int adjustDamage(@NonNull Unit src, int damage) {
        if (!src.getOwner().getWorld().isExtended() || damage <= 0)
            return damage;
        damage = Math.max(1, damage + NewTidesStats.damageDelta(src.newTidesRow(), src.getTemplate())); // New Tides damage
        if (isVikings(src.getOwner()) && uniqueKind(src) == UNIQUE_2
                && src.getHitPoints() * 2 <= src.getEffectiveMaxHitPoints())
            damage += 1;
        if (src.getGodKind() != GodPowers.NONE) // stronger with every kill
            damage += GodPowers.bonusDamage(src);
        damage += ElitePowers.bonusDamage(src); // Last Stand, Piercing, a drummer's Fury
        return smith(src, damage);
    }

    /** A melee blow's damage against target: as above, and diamond edges bite into walls. */
    public static int adjustDamage(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        damage = adjustDamage(src, damage);
        if (damage > 0 && src.getOwner().getWorld().isExtended() && target instanceof Building
                && uniqueKind(src) == DIAMOND)
            damage += 2;
        if (damage > 0 && src.getOwner().getWorld().isExtended())
            damage = edge(src, target, damage);
        return fromAbove(src, target,
                brittle(src, target, Counters.apply(src, target, ElementalTribe.bonus(src, target, damage))));
    }

    /**
     * What a blow does to a building that is iced over: iron 1.25 times, crystal 1.5 times, diamond twice
     * as much, a tenth more on top if the weapon burns.
     */
    public static int brittle(Unit src, Selectable<?> target, int damage) {
        if (damage <= 0 || !(target instanceof LandBuilding lb) || !lb.isFrozen()
                || !src.getOwner().getWorld().isExtended()) {
            return damage;
        }
        Race race = src.getOwner().getRace();
        Object t = src.getTemplate();
        java.util.function.IntPredicate is_a = kind -> t == race.getUnitTemplate(kind);
        float f = (is_a.test(Race.UNIT_DIAMOND) ? 2f : (is_a.test(Race.UNIT_CRYSTAL) ? 1.5f : (is_a.test(
                Race.UNIT_WARRIOR_IRON) || is_a.test(Race.UNIT_MELEE_HEAVY) || is_a.test(
                        Race.UNIT_CHAMPION) ? 1.25f : 1f)));
        if (burns(src)) {
            f = (f + 0.1f);
        }
        return brittle(lb, damage, f);
    }

    /** The part of a hit point that is left over is kept for the next blow. */
    public static int brittle(LandBuilding lb, int damage, float factor) {
        if (factor <= 1f) {
            return damage;
        }
        lb.brittle_rest = (lb.brittle_rest + (float) (damage * (float) (factor - 1f)));
        int more = (int) (lb.brittle_rest);
        lb.brittle_rest = (lb.brittle_rest - more);
        return damage + more;
    }

    /** Whether a unit's blows set things on fire. */
    static boolean burns(Unit src) {
        Player owner = src.getOwner();
        if (ElementalTribe.of(owner)) {
            return ElementalTribe.element(owner) == ElementalTribe.EMBER;
        }
        return isVikings(owner) && (uniqueKind(src) == UNIQUE_1 || (owner.getUpgradeLevel(ResearchContainer.RACE_1) > 0
                && src.isWarrior() && src.getAbilities().hasAbilities(Abilities.THROW)));
    }

    private static final float ARC_REACH = 2.5f; // a struck unit's lightning leaps to anyone this close (plus sizes)
    private static final float ARC_CHANCE = .75f; // and each leap after the first is a little less likely

    /**
     * TT2: lightning that struck {@code first} leaps on, like a chicken weapon bouncing, to the nearest unit touching
     * it
     * that it hasn't hit yet, up to {@code jumps} times, losing half its damage (at least 1) and some of its chance
     * each
     * leap. A spell's bolt ({@code by} set) leaps only between that player's enemies; a storm's ({@code by} null)
     * between anyone. Returns the leaps as {from, to} pairs, for drawing the arcs.
     */
    public static java.util.@NonNull List<Unit[]> chainLightning(com.oddlabs.tt.landscape.@NonNull World world,
            @org.jspecify.annotations.Nullable Player by, @NonNull Unit first, int damage, int jumps) {
        java.util.List<Unit[]> arcs = new java.util.ArrayList<>();
        if (!world.isExtended())
            return arcs;
        java.util.List<Unit> hit = new java.util.ArrayList<>();
        hit.add(first);
        Unit from = first;
        float chance = ARC_CHANCE;
        for (int j = 0; j < jumps; j++) {
            if (world.getRandom().nextFloat() >= chance)
                break;
            com.oddlabs.tt.pathfinder.FindOccupantFilter<Unit> filter = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                    from.getPositionX(), from.getPositionY(), from.getSize() + ARC_REACH, from, Unit.class);
            world.getUnitGrid().scan(filter, from.getGridX(), from.getGridY());
            Unit best = null;
            float best_d = Float.MAX_VALUE;
            for (Unit u : filter.getResult()) {
                if (u.isDead() || u.isMounted() || hit.contains(u) || (by != null && !by.isEnemy(u.getOwner()))
                        || ElementalTribe.shockProof(u))
                    continue;
                float dx = u.getPositionX() - from.getPositionX(), dy = u.getPositionY() - from.getPositionY();
                float d = dx * dx + dy * dy;
                if (d < best_d) {
                    best_d = d;
                    best = u;
                }
            }
            if (best == null)
                break;
            damage = Math.max(1, damage / 2);
            float len = (float) Math.sqrt(best_d);
            arcs.add(new Unit[]{from, best});
            best.hit(damage, len > 0f ? (best.getPositionX() - from.getPositionX()) / len : 0f,
                    len > 0f ? (best.getPositionY() - from.getPositionY()) / len : 1f,
                    by != null ? by : best.getOwner());
            hit.add(best);
            from = best;
            chance *= .85f;
        }
        return arcs;
    }

    /** A chief's spell never does more than a quarter of its damage to the caster's own side (TT2). */
    public static int magicDamage(@NonNull Player caster, @NonNull Selectable<?> target, int damage) {
        if (!caster.getWorld().isExtended())
            return damage;
        if (caster.isEnemy(target.getOwner())) // Arcane Power, +15 % per level
            return Math.round(damage * (1f + .15f * caster.getUpgradeLevel(ResearchContainer.ARCANE_POWER)));
        return Math.round(damage * .25f);
    }

    /** The Blacksmith's weapon upgrades for src's blow (TT2). */
    private static int edge(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        Player p = src.getOwner();
        int kind = uniqueKind(src);
        Class<?> type = src.getTemplate().getWeaponFactory().getType(); // the thrower may be dead by now
        if (kind == DIAMOND || src.getGodKind() != GodPowers.NONE) {
            int lvl = p.getUpgradeLevel(ResearchContainer.DIAMOND_EDGE);
            if (kind == DIAMOND || lvl > 0)
                damage += kind == DIAMOND ? lvl : lvl / 2;
            return damage;
        }
        if (kind == CRYSTAL)
            return damage;
        if (type == RockAxeWeapon.class || type == com.oddlabs.tt.model.weapon.RockSpearWeapon.class) {
            int lvl = p.getUpgradeLevel(ResearchContainer.ROCK_EDGE);
            if (lvl >= 2 || (lvl == 1 && src.nextSmithHit() % 2 == 0))
                damage += 1;
            if (lvl >= 3 && src.nextSmithHit() % 2 == 0) // a keener edge still
                damage += 1;
        } else if ((type == RubberAxeWeapon.class || type == com.oddlabs.tt.model.weapon.RubberSpearWeapon.class)
                && p.getUpgradeLevel(ResearchContainer.CHICKEN_BOUNCE) >= 3)
            damage += 1;
        return damage;
    }

    /** A thrown weapon's damage, against target: Weapon Smithing and the Blacksmith's edges. */
    public static int adjustThrown(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        damage = adjustThrown(src, damage);
        if (damage <= 0 || !src.getOwner().getWorld().isExtended())
            return damage;
        return fromAbove(src, target,
                brittle(src, target, Counters.apply(src, target, ElementalTribe.bonus(src, target, edge(src, target,
                        damage)))));
    }

    /** A thrown weapon's damage: Weapon Smithing. */
    public static int adjustThrown(@NonNull Unit src, int damage) {
        if (!src.getOwner().getWorld().isExtended() || damage <= 0)
            return damage;
        damage = Math.max(1, damage + NewTidesStats.damageDelta(src.newTidesRow(), src.getTemplate())); // New Tides damage
        if (src.getGodKind() != GodPowers.NONE)
            damage += GodPowers.bonusDamage(src);
        damage += ElitePowers.bonusDamage(src);
        return smith(src, damage);
    }

    /** Weapon Smithing: a warrior's every 3rd (level 1) / 2nd (level 2) blow deals one more. */
    private static int smith(@NonNull Unit src, int damage) {
        int level = src.getOwner().getUpgradeLevel(ResearchContainer.SMITHING);
        if (level == 0 || !src.isWarrior())
            return damage;
        if (level >= 3) // every blow
            return damage + 1;
        return src.nextSmithHit() % (level >= 2 ? 2 : 3) == 0 ? damage + 1 : damage;
    }

    /** Sharpened Stakes: a palisade stings its attacker every other hit (level 1) or every hit (level 2). */
    private static boolean stakes(@NonNull LandBuilding lb) {
        if (lb.getTemplate().getTemplateID() != Race.BUILDING_PALISADE)
            return false;
        int level = lb.getOwner().getUpgradeLevel(ResearchContainer.STAKES);
        return level >= 2 || (level == 1 && lb.nextReflect());
    }

    /** After src's blow of damage landed on target. */
    public static void afterHit(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        var world = src.getOwner().getWorld();
        if (!world.isExtended() || damage <= 0)
            return;
        Player owner = src.getOwner();
        // chicken barbs: every other hit taken stings the attacker
        if (target instanceof LandBuilding lb && !src.isDead() && owner.isEnemy(lb.getOwner())
                && (lb.hasChickenBarbs() ? lb.nextReflect() : stakes(lb))) { // sharpened stakes too
            float dx = src.getPositionX() - lb.getPositionX(), dy = src.getPositionY() - lb.getPositionY();
            if (dx * dx + dy * dy <= REFLECT_RANGE * REFLECT_RANGE) {
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                float inv = len > 0f ? 1f / len : 0f;
                src.hit(Math.max(1, damage / 2), dx * inv, dy * inv, lb.getOwner());
            }
        }
        ElementalTribe.struck(src, target);
        if (src.getEliteKind() != ElitePowers.NONE) // experience, Cleave
            ElitePowers.afterHit(src, target, damage);
        if (target.isDead()) {
            if (target instanceof Unit && src.getGodKind() != GodPowers.NONE) // a kill makes a god grow
                GodPowers.killed(src);
            return;
        }
        if (ElementalTribe.afterHit(src, target, damage)) {
            return;
        }
        int kind = uniqueKind(src);
        boolean thrower = src.getAbilities().hasAbilities(Abilities.THROW) && src.isWarrior();
        if (isVikings(owner)) {
            int fire_axes = owner.getUpgradeLevel(ResearchContainer.RACE_1);
            if (kind == UNIQUE_1 || (thrower && fire_axes > 0)) {
                float seconds = kind == UNIQUE_1 ? 4.5f : 1.5f + 1.5f * fire_axes;
                if (target instanceof Unit u)
                    u.afflictions().burn(seconds, 1, owner);
                else if (target instanceof LandBuilding b)
                    b.afflictions().burn(seconds * 2f, kind == UNIQUE_1 ? 3 : 2, owner);
            }
        } else {
            int poison_tips = owner.getUpgradeLevel(ResearchContainer.RACE_1);
            if (target instanceof Unit u && (kind == UNIQUE_1 || (thrower && poison_tips > 0)))
                u.afflictions().poison(kind == UNIQUE_1 ? 6f : 1.5f + 1.5f * poison_tips, owner);
            if (target instanceof Unit u && kind == UNIQUE_3) { // the Dart Master's darts poison and numb
                u.afflictions().poison(4f, owner);
                u.afflictions().slow(3f);
            }
        }
        if (kind == CRYSTAL && target instanceof Unit)
            shatter(src, target);
    }

    /** A crystal weapon shatters: a splinter strikes the nearest other enemy unit near the target. */
    static void shatter(@NonNull Unit src, @NonNull Selectable<?> target) {
        com.oddlabs.tt.pathfinder.FindOccupantFilter<Unit> filter = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                target.getPositionX(), target.getPositionY(), SHARD_RADIUS, target, Unit.class);
        src.getOwner().getWorld().getUnitGrid().scan(filter, target.getGridX(), target.getGridY());
        java.util.List<Unit> near = new java.util.ArrayList<>();
        for (Unit u : filter.getResult())
            if (u != target && !u.isDead() && !u.isMounted() && src.getOwner().isEnemy(u.getOwner()))
                near.add(u);
        // the nearest first; Crystal Facet (Blacksmith) adds one more splinter per level
        near.sort((a, b) -> {
            float da = d2(a, target), db = d2(b, target);
            if (da != db)
                return da < db ? -1 : 1;
            return a.getGridY() != b.getGridY() ? Integer.compare(a.getGridY(), b.getGridY()) : Integer.compare(
                    a.getGridX(), b.getGridX());
        });
        int shards = 1 + src.getOwner().getUpgradeLevel(ResearchContainer.CRYSTAL_FACET);
        for (int k = 0; k < shards && k < near.size(); k++) {
            Unit u = near.get(k);
            float len = (float) Math.sqrt(d2(u, target));
            u.hit(1, len > 0f ? (u.getPositionX() - target.getPositionX()) / len : 0f,
                    len > 0f ? (u.getPositionY() - target.getPositionY()) / len : 1f, src.getOwner());
        }
    }

    private static float d2(@NonNull Selectable<?> a, @NonNull Selectable<?> b) {
        float dx = a.getPositionX() - b.getPositionX(), dy = a.getPositionY() - b.getPositionY();
        return dx * dx + dy * dy;
    }

    /**
     * Extended rules: lightning and the Vikings' roar reach the units sheltering inside a building - the archer in a
     * tower, the peons in the quarters and armory. Each occupant (up to max) dies with the given chance; a tower's
     * archer is thrown out dead, the counted occupants of the other buildings are simply lost. Only the attacker's
     * enemies' buildings are affected. Returns how many died; does nothing outside the Extended rules.
     */
    public static int killOccupants(@NonNull Selectable<?> target, @org.jspecify.annotations.Nullable Player attacker,
            float chance, int max) {
        if (!(target instanceof LandBuilding b) || b.isDead())
            return 0;
        if (attacker != null && (!attacker.getWorld().isExtended() || !attacker.isEnemy(b.getOwner())))
            return 0; // (no attacker: the weather, which spares nobody)
        UnitContainer c = b.getUnitContainer();
        if (c == null)
            return 0;
        int killed = 0;
        int n = Math.min(c.getNumSupplies(), max);
        for (int i = 0; i < n && c.getNumSupplies() > 0; i++) {
            if (b.getOwner().getWorld().getRandom().nextFloat() >= chance)
                continue;
            Unit u = c.exit();
            if (u != null) {
                if (!u.isDead())
                    u.hit(u.getHitPoints(), 0f, 1f, attacker != null ? attacker : u.getOwner()); // out of the tower, struck down
            } else {
                b.getOwner().unitLost();
                if (attacker != null)
                    attacker.unitKilled();
            }
            killed++;
        }
        return killed;
    }

    // Extended rules: accuracy. A throw loses accuracy the further it flies (spinning axes more than straight spears),
    // a walking or running target is harder to hit (the faster, the harder, and more so far off), and height helps:
    // throwing down from a hill or a tower aims better, throwing uphill worse.
    private static final float CLOSE_RANGE = 2f; // metres: no distance penalty this close
    private static final float SPEAR_FALLOFF = .30f; // lost at full range
    private static final float AXE_FALLOFF = .40f;
    private static final float BUILDING_FALLOFF = .5f; // a building is a big, still target
    private static final float MOVING_NEAR = .10f; // a moving target dodges this much point blank..
    private static final float MOVING_FAR = .35f; // ..and this much at full range, at warrior walking speed
    private static final float MOVING_MELEE = .10f;
    private static final float WALK_SPEED = 4f;
    // the high ground: surer aim (hitChance), a longer throw and a harder blow; from below the other way round, but less
    private static final float RISE_FELT = 2.5f; // meters
    private static final float RISE_FULL = 8f;
    private static final float REACH_PER_METER = .02f;
    private static final float REACH_MOST = .2f;
    private static final float REACH_LEAST = -.1f;

    /** How much higher he stands than the other one, in meters. */
    private static float above(@NonNull Unit src, @NonNull Target target) {
        HeightMap hm = src.getOwner().getWorld().getHeightMap();
        float sea = hm.getSeaLevelMeters();
        return Math.max(sea, hm.getNearestHeight(src.getPositionX(), src.getPositionY())) - Math.max(sea,
                hm.getNearestHeight(target.getPositionX(), target.getPositionY()));
    }

    /** What the difference in height makes of the reach of a thrown weapon, as a share of it. */
    static float reachFromAbove(@NonNull Unit src, @NonNull Target target) {
        return Math.clamp(above(src, target) * REACH_PER_METER, REACH_LEAST, REACH_MOST);
    }

    /** From well above every third or second blow does one more, from well below every fourth or third one less. */
    private static int fromAbove(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        if (damage <= 0 || !src.getOwner().getWorld().isExtended())
            return damage;
        float rise = above(src, target);
        if (rise >= RISE_FELT)
            return src.nextHeightHit() % (rise >= RISE_FULL ? 2 : 3) == 0 ? damage + 1 : damage;
        if (rise <= -RISE_FELT && damage > 1)
            return src.nextHeightHit() % (rise <= -RISE_FULL ? 3 : 4) == 0 ? damage - 1 : damage;
        return damage;
    }

    private static final float HIGH_PER_METER = .025f;
    private static final float HIGH_MAX = .30f;
    private static final float LOW_PER_METER = .02f;
    private static final float LOW_MAX = .20f;
    private static final float TOWER_STEADY = 2f; // replaces the 3x mounted factor of the classic rules (height adds the rest)
    private static final float MIN_HIT = .05f;
    private static final float MELEE_SURE = 1.3f;
    private static final float MAX_HIT = .98f;

    /** How well this kind of unit aims (multiplies the weapon's accuracy) and how well it keeps it at range. */
    private static float skill(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        UnitTemplate t = u.getTemplate();
        if (t == race.getUnitTemplate(Race.UNIT_CHAMPION))
            return 1.1f;
        if (t == race.getUnitTemplate(Race.UNIT_SCOUT))
            return .95f;
        return 1f;
    }

    private static float steadiness(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        UnitTemplate t = u.getTemplate();
        if (t == race.getUnitTemplate(Race.UNIT_SLINGER))
            return .6f; // trained for the long throw
        if (uniqueKind(u) == UNIQUE_1 && !isVikings(u.getOwner()))
            return .7f; // blowgun darts fly true
        if (uniqueKind(u) == UNIQUE_3 && !isVikings(u.getOwner()))
            return .55f; // the Dart Master's even truer
        if (t == race.getUnitTemplate(Race.UNIT_SCOUT))
            return 1.2f; // throws on the run
        return 1f;
    }

    private static boolean isAxe(Class<?> type) {
        return type == RockAxeWeapon.class || type == IronAxeWeapon.class || type == RubberAxeWeapon.class;
    }

    /**
     * The chance that src's blow or throw at target finds its mark under the Extended rules. accuracy is the weapon's
     * own (rock .5, iron .75, rubber .95 ..) plus the AI difficulty bonus, factor the courage (and mounted) factor of
     * the attack, ranged whether the weapon is thrown.
     */
    public static float hitChance(@NonNull Unit src, @NonNull Selectable<?> target, float factor, float accuracy,
            boolean ranged, Class<?> type) {
        HeightMap hm = src.getOwner().getWorld().getHeightMap();
        if (src.isMounted())
            factor = factor / 3f * TOWER_STEADY;
        float acc = accuracy * factor * skill(src);
        if (src.getEliteKind() != ElitePowers.NONE) // Keen Eye
            acc *= ElitePowers.accuracy(src);
        if (type == IronAxeWeapon.class || type == com.oddlabs.tt.model.weapon.IronSpearWeapon.class) // iron temper
            acc *= 1f + .1f * src.getOwner().getUpgradeLevel(ResearchContainer.IRON_TEMPER);
        float dx = target.getPositionX() - src.getPositionX();
        float dy = target.getPositionY() - src.getPositionY();
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float frac = 0f;
        if (ranged) {
            float reach = Math.max(src.getRange(target) - target.getSize(), CLOSE_RANGE + 1f);
            frac = Math.clamp((dist - target.getSize() * .5f - CLOSE_RANGE) / (reach - CLOSE_RANGE), 0f, 1.25f);
            float falloff = (isAxe(type) ? AXE_FALLOFF : SPEAR_FALLOFF) * steadiness(src);
            if (target instanceof Building)
                falloff *= BUILDING_FALLOFF;
            acc *= 1f - falloff * frac;
        }
        if (!ranged) // a blow up close is surer than a throw
            acc *= MELEE_SURE;
        if (target instanceof Unit armoured && Counters.role(src) == Counters.BIRD && Counters.role(
                armoured) == Counters.HEAVY) {
            acc = (acc * 0.5f);   // (a chicken bounces off a good shield)
        }
        if (target instanceof Unit u && u.isMoving()) {
            float speed = Math.min(u.getMetersPerSecond() / WALK_SPEED, 1.6f);
            float dodge = ranged ? MOVING_NEAR + (MOVING_FAR - MOVING_NEAR) * Math.min(frac, 1f) : MOVING_MELEE;
            acc *= 1f - dodge * speed;
        }
        float src_z = hm.getNearestHeight(src.getPositionX(), src.getPositionY()) + src.getMountOffset();
        float dst_z = hm.getNearestHeight(target.getPositionX(), target.getPositionY()) + (target instanceof Unit u
                && !u.isDead() ? u.getMountOffset() : 0f);
        float dz = src_z - dst_z;
        float height = dz >= 0f ? Math.min(dz * HIGH_PER_METER, HIGH_MAX) : Math.max(dz * LOW_PER_METER, -LOW_MAX);
        acc *= 1f + height;
        acc *= 1f - target.getDefenseChance();
        if (ranged && target instanceof Unit tu && uniqueKind(tu) == UNIQUE_3 && isVikings(tu.getOwner()))
            acc *= 1f - SHIELD_BLOCK; // the Shield Maiden's shield
        if (ranged && src.getOwner().getWorld().getWeatherEvents() != null) // a gale throws them off
            acc *= src.getOwner().getWorld().getWeatherEvents().getAccuracyFactor();
        return Math.clamp(acc, MIN_HIT, MAX_HIT);
    }
}
