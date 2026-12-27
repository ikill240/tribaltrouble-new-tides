package com.oddlabs.tt.model;

import com.oddlabs.tt.audio.Audio;
import com.oddlabs.tt.gui.RaceIcons;
import com.oddlabs.tt.model.weapon.MagicFactory;
import com.oddlabs.tt.player.ChieftainAI;
import com.oddlabs.tt.render.SpriteKey;
import org.jspecify.annotations.NonNull;

public final class Race {
    public static final int BUILDING_QUARTERS = 0;
    public static final int BUILDING_ARMORY = 1;
    public static final int BUILDING_TOWER = 2;
    public static final int BUILDING_SHIP = 3;
    // Extended rules only (WorldParameters.isExtended())
    public static final int BUILDING_PALISADE = 4;
    public static final int BUILDING_SHRINE = 5;
    public static final int NUM_CLASSIC_BUILDINGS = 4;
    public static final int BUILDING_HALL = 6; // Natives' Spirit Lodge / Vikings' Mead Hall
    public static final int BUILDING_FORGE = 7; // Natives' Crystal Forge / Vikings' Rune Forge
    public static final int BUILDING_TOTEM = 8; // Natives' War Totem / Vikings' Rune Stone
    public static final int BUILDING_DOCK = 9; // ship upgrades, repairs ships nearby
    public static final int BUILDING_MARKET = 10; // trade with gold, gifts to allies
    public static final int BUILDING_BRIDGE = 11; // a span across water, land to land
    public static final int NUM_BUILDINGS = 12;

    public static final int UNIT_WARRIOR_ROCK = 0;
    public static final int UNIT_WARRIOR_IRON = 1;
    public static final int UNIT_WARRIOR_RUBBER = 2;
    public static final int UNIT_PEON = 3;
    public static final int UNIT_CHIEFTAIN = 4;
    // Extended rules only
    public static final int UNIT_CHAMPION = 5;
    public static final int UNIT_SCOUT = 6;
    public static final int UNIT_SHAMAN = 7; // Natives' Shaman / Vikings' Skald
    public static final int UNIT_SLINGER = 8;
    public static final int UNIT_MELEE_LIGHT = 9; // Natives' Club Warrior / Vikings' Axeman
    public static final int UNIT_MELEE_HEAVY = 10; // Natives' Spear Guard / Vikings' Huscarl
    public static final int UNIT_UNIQUE_1 = 11; // Natives' Blowgunner / Vikings' Fire Thrower
    public static final int UNIT_UNIQUE_2 = 12; // Natives' Jaguar Warrior / Vikings' Berserker
    public static final int UNIT_CRYSTAL = 13; // Crystal Thrower / Crystal Raider (crystal weapons)
    public static final int UNIT_DIAMOND = 14; // Diamond Guard (diamond weapons)
    public static final int UNIT_UNIQUE_3 = 15; // Natives' Dart Master / Vikings' Shield Maiden
    public static final int UNIT_MINOR_GOD = 16; // Natives' Jaguar Spirit / Vikings' Valkyrie
    public static final int UNIT_MAJOR_GOD = 17; // Natives' Great Tiki / Vikings' Thunder Lord
    public static final int UNIT_ZOMBIE = 18; // Zombies - slow, hits hard, only goes for the living
    public static final int UNIT_ZOMBIE_BRUTE = 19; // a risen special unit - tears down buildings too
    public static final int UNIT_ELITE_1 = 20; // Natives' Eagle Knight / Vikings' Jarl - learns passives as he fights
    public static final int UNIT_ELITE_2 = 21; // Natives' Hawk Eye / Vikings' Huntress
    public static final int UNIT_ELITE_3 = 22; // Natives' War Drummer / Vikings' Horn Bearer
    public static final int UNIT_SPINNER = 23; // Natives' Feather Whirler / Vikings' Whirlwind - chicken-armed, spins through a crowd
    public static final int NUM_UNITS = 24;

    private final @NonNull BuildingTemplate[] buildings = new BuildingTemplate[NUM_BUILDINGS];
    private final @NonNull UnitTemplate[] units = new UnitTemplate[NUM_UNITS];
    private final @NonNull SpriteKey rally_point;
    private final @NonNull RaceIcons icons;
    private final @NonNull Audio attack_notification;
    private final @NonNull Audio building_notification;
    private final @NonNull MagicFactory @NonNull [] magic_factory;
    private final @NonNull ChieftainAI chieftain_ai;
    private final @NonNull String music_path;

    public Race(
            @NonNull BuildingTemplate quarters,
            @NonNull BuildingTemplate armory,
            @NonNull BuildingTemplate tower,
            @NonNull BuildingTemplate ship,
            @NonNull BuildingTemplate palisade,
            @NonNull BuildingTemplate shrine,
            @NonNull BuildingTemplate hall,
            @NonNull BuildingTemplate forge,
            @NonNull BuildingTemplate totem,
            @NonNull BuildingTemplate dock,
            @NonNull BuildingTemplate market,
            @NonNull BuildingTemplate bridge,
            @NonNull UnitTemplate warrior_rock,
            @NonNull UnitTemplate warrior_iron,
            @NonNull UnitTemplate warrior_rubber,
            @NonNull UnitTemplate peon,
            @NonNull UnitTemplate chieftain,
            @NonNull UnitTemplate champion,
            @NonNull UnitTemplate scout,
            @NonNull UnitTemplate shaman,
            @NonNull UnitTemplate slinger,
            @NonNull UnitTemplate melee_light,
            @NonNull UnitTemplate melee_heavy,
            @NonNull UnitTemplate unique_1,
            @NonNull UnitTemplate unique_2,
            @NonNull UnitTemplate crystal,
            @NonNull UnitTemplate diamond,
            @NonNull UnitTemplate unique_3,
            @NonNull UnitTemplate minor_god,
            @NonNull UnitTemplate major_god,
            @NonNull UnitTemplate zombie,
            @NonNull UnitTemplate zombie_brute,
            @NonNull UnitTemplate elite_1,
            @NonNull UnitTemplate elite_2,
            @NonNull UnitTemplate elite_3,
            @NonNull UnitTemplate spinner,
            @NonNull SpriteKey rally_point,
            @NonNull RaceIcons icons,
            @NonNull Audio attack_notification,
            @NonNull Audio building_notification,
            @NonNull MagicFactory @NonNull [] magic_factory,
            @NonNull ChieftainAI chieftain_ai,
            @NonNull String music_path) {
        buildings[BUILDING_QUARTERS] = quarters;
        buildings[BUILDING_ARMORY] = armory;
        buildings[BUILDING_TOWER] = tower;
        buildings[BUILDING_SHIP] = ship;
        buildings[BUILDING_PALISADE] = palisade;
        buildings[BUILDING_SHRINE] = shrine;
        buildings[BUILDING_HALL] = hall;
        buildings[BUILDING_FORGE] = forge;
        buildings[BUILDING_TOTEM] = totem;
        buildings[BUILDING_DOCK] = dock;
        buildings[BUILDING_MARKET] = market;
        buildings[BUILDING_BRIDGE] = bridge;
        for (int i = 0; i < buildings.length; i++) {
            assert buildings[i].getTemplateID() == i;
        }
        units[UNIT_WARRIOR_ROCK] = warrior_rock;
        units[UNIT_WARRIOR_IRON] = warrior_iron;
        units[UNIT_WARRIOR_RUBBER] = warrior_rubber;
        units[UNIT_PEON] = peon;
        units[UNIT_CHIEFTAIN] = chieftain;
        units[UNIT_CHAMPION] = champion;
        units[UNIT_SCOUT] = scout;
        units[UNIT_SHAMAN] = shaman;
        units[UNIT_SLINGER] = slinger;
        units[UNIT_MELEE_LIGHT] = melee_light;
        units[UNIT_MELEE_HEAVY] = melee_heavy;
        units[UNIT_UNIQUE_1] = unique_1;
        units[UNIT_UNIQUE_2] = unique_2;
        units[UNIT_CRYSTAL] = crystal;
        units[UNIT_DIAMOND] = diamond;
        units[UNIT_UNIQUE_3] = unique_3;
        units[UNIT_MINOR_GOD] = minor_god;
        units[UNIT_MAJOR_GOD] = major_god;
        units[UNIT_ZOMBIE] = zombie;
        units[UNIT_ZOMBIE_BRUTE] = zombie_brute;
        units[UNIT_ELITE_1] = elite_1;
        units[UNIT_ELITE_2] = elite_2;
        units[UNIT_ELITE_3] = elite_3;
        units[UNIT_SPINNER] = spinner;
        this.rally_point = rally_point;
        this.icons = icons;
        this.attack_notification = attack_notification;
        this.building_notification = building_notification;
        this.magic_factory = magic_factory;
        this.chieftain_ai = chieftain_ai;
        this.music_path = music_path;
    }

    public @NonNull BuildingTemplate getBuildingTemplate(int index) {
        return buildings[index];
    }

    public @NonNull UnitTemplate getUnitTemplate(int index) {
        return units[index];
    }

    public @NonNull SpriteKey getRallyPoint() {
        return rally_point;
    }

    public @NonNull RaceIcons getIcons() {
        return icons;
    }

    public @NonNull Audio getAttackNotificationAudio() {
        return attack_notification;
    }

    public @NonNull Audio getBuildingNotificationAudio() {
        return building_notification;
    }

    public @NonNull MagicFactory getMagicFactory(int i) {
        return magic_factory[i];
    }

    public @NonNull ChieftainAI getChieftainAI() {
        return chieftain_ai;
    }

    public @NonNull String getMusicPath() {
        return music_path;
    }
}
