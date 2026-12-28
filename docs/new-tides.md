# New Tides

What this fork adds to Tribal Trouble. New Tides is by [ikill240](https://github.com/ikill240): the idea and the design
of everything listed here, from the new units, buildings and magic to the campaign (see [Credits](#credits)).

Everything below belongs to the *Extended* rules or to an option of its own; with those off, units, buildings, costs and
combat are the original game's.

## The tribes

- **Units.** Champion, scout, slinger, light and heavy melee warriors, shaman and skald, and units of each tribe's own:
  Blowgunner, Jaguar Warrior, Dart Master, Eagle Knight, Hawk Eye, War Drummer and Feather Whirler for the Natives;
  Fire Thrower, Berserker, Shield Maiden, Jarl, Huntress, Horn Bearer and Whirlwind for the Vikings.
- **Buildings.** Palisade, bridge, shrine, dock, market, Spirit Lodge and Mead Hall, Crystal and Rune Forge, War Totem and
  Rune Stone. Buildings can be raised in stone and iron.
- **Resources.** Gold, coal, herbs, crystal and diamond, and weapon tiers made from them.
- **Magic.** Three more magics for each chieftain, several chieftains for one tribe, and gods to call upon: Jaguar Spirit
  and Great Tiki, Valkyrie and Thunder Lord.
- **Counters.** Every unit has a role: throwers, light and heavy infantry, chargers, chicken warriors, spellcasters,
  chieftains, elites and gods. Chicken warriors beat light troops and lose to heavy ones, magic is good against
  chieftains, and all-rounders have neither (`model/Counters.java`).
- **Elemental tribes.** Frostborn, Emberkin, Stormkin, Tidefolk and Stoneborn, to choose in the setup and to meet in the
  campaign, each with units, spells, costs and names of its own. Fire beats ice, water beats fire, lightning beats water,
  earth beats lightning and ice beats earth (`model/ElementalTribe.java`, `model/Elements.java`).
- **Courage.** While the Chief's Courage lasts, a native chief throws lightning and a viking chief blows a blast of wind,
  either on up to three enemies, and melee fighters throw their weapons or break the ground open
  (`model/weapon/CourageAttacks.java`). Only the Chief's Courage does this: it is always over ten seconds before it can be
  called for again, and other boosts, such as a totem, a rally spell or a place on a ship, give them no reach.
- **High ground and missed shots.** From above a throw is surer and longer and a blow harder, from below a little less so.
  A weapon that misses strikes whoever stands behind, a building, the ground or the water.
- **Home ground.** A tribe hits a little harder on its own kind of island, by its own hour (day or night, as the match was
  set) and, if it is elemental, in its own weather.
- **Limits.** Buildings, walls, ships and people have limits of their own, and an upgrade for each.

## The world

- **Free-form building and movement**, without the grid.
- **Weather**: storms, earthquakes, wildfires, tsunamis and tornadoes.
- **The Rift**, a third kind of island, and a map size above Enormous.
- **Ships** beside the new rules: fleets, landings and computer players that sail. A ship at a shore can put its chieftain
  or its whole crew ashore, and its crew fights.
- **Hills.** Every slope can be walked; buildings need level ground as ever. Climbing takes up to 70 percent off the
  speed, the steeper the more, and the way finders count it (`landscape/Hills.java`).
- **Docks.** Ships are built at a dock instead of on open ground. A dock stands on the shore, where there is water deep
  enough beside it, and a tribe can have three. A ship is ordered at the dock, takes the wood and the time it always
  did, and sails to the dock's rally point (`model/Shipyard.java`).
- **Sailing.** Ships plan their way over the deep water, berth beside each other and give way
  (`pathfinder/SeaRoute.java`). Computer tribes load a fleet, sail together, land near the enemy's houses and mend their
  ships at home (`player/NavalCommander.java`).
- **Transfers.** Peons sent off with supplies from an armory or a ship without a rally point take them to the nearest other
  one. When a store is lost, its gatherers work for the next closest.
- **Burning buildings.** A badly damaged building burns until it is mended.
- **Fog of war** (off, normal, or over an explored island), also for the computer players. In New Tides units among trees
  are hard to see, and Far Sight, the last upgrade of the race hall, shows every enemy (`fog/FogOfWar.java`).

## Ways to play

- **Game modes**: King of the Hill, King of the Island, Survival, Zombies, Regicide, Capture the Flag, Magic Rampage and
  Island Wars. The code is in `gamemode/` and `islandwars/`.
- **The New Tides campaign**: three sagas for both tribes (`player/campaign/Saga*`), with allies who each have a name, a
  chief and a friendship of their own, and a home that can move to another island.
- **Computer players**: Expert (`player/ai`), Ultra (`player/ultra`), Fable (`player/fable`) and Gauntlet
  (`player/gauntlet`), and an adaptive difficulty. Under the New Tides rules all of them mix their army by what the enemy
  has, use the new buildings and spells, put towers and walls where the paths are, build bridges and grow their camp into
  a city (`player/Ai*.java`).
- **Map editors**: the 2D editor and the 3D editor in the game (`mapeditor/`), with maps the host sends to those who join.
- **Game options**: starting units, magic costs, health, unit range, resource caps and presets of all of them.

## Playing matches without a window

`com.oddlabs.tt.player.ai.sim.AIMatchRunner` plays computer players against each other as fast as the simulation runs.
Its header lists the options; `--races ef` plays Emberkin against Frostborn and `--fog 1` turns the fog of war on.

## Where the switches are

| What | Where |
|---|---|
| Name, folders, rules ticked at the start | `tt/.../global/Edition.java` |
| Version that keeps games apart | `common/.../util/Compatibility.java` |
| Rules of one game | `common/.../matchmaking/WorldConfig.java`, `tt/.../landscape/WorldParameters.java` |

## Credits

New Tides was created by **ikill240**: its units, buildings, resources, magic and gods, the elemental tribes, the campaign and
Island Wars, the game modes, the computer players, docks and the free-form world.

The map editor was ikill240's idea and started as his 2D editor (`common/.../oddlabs/mapeditor`, September 2026). The 3D
editor inside the game (`tt/.../mapeditor`) builds on code by Melodious-Funk (`mapeditorv2` branch of the official
repository, October 2026), reworked and extended here. Ships and
archipelago come from the official repository.
