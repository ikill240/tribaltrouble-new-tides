# New Tides

What this fork adds to Tribal Trouble. Everything below belongs to the *Extended* rules or to an option of its own; with
those off, units, buildings, costs and combat are the original game's.

## The tribes

- **Units.** Champion, scout, slinger, light and heavy melee warriors, shaman and skald, and units of each tribe's own:
  Blowgunner, Jaguar Warrior, Dart Master, Eagle Knight, Hawk Eye, War Drummer and Feather Whirler for the Natives;
  Fire Thrower, Berserker, Shield Maiden, Jarl, Huntress, Horn Bearer and Whirlwind for the Vikings.
- **Buildings.** Palisade, bridge, shrine, dock, market, Spirit Lodge and Mead Hall, Crystal and Rune Forge, War Totem and
  Rune Stone. Buildings can be raised in stone and iron.
- **Resources.** Gold, coal, herbs, crystal and diamond, and weapon tiers made from them.
- **Magic.** Three more magics for each chieftain, several chieftains for one tribe, and gods to call upon: Jaguar Spirit
  and Great Tiki, Valkyrie and Thunder Lord.
- **Counters.** Every unit is strong against some kinds and weak against others.

## The world

- **Free-form building and movement**, without the grid.
- **Weather**: storms, earthquakes, wildfires, tsunamis and tornadoes.
- **The Rift**, a third kind of island, and a map size above Enormous.
- **Ships** beside the new rules: fleets, landings and computer players that sail.

## Ways to play

- **Game modes**: King of the Hill, King of the Island, Survival, Zombies, Regicide, Capture the Flag, Magic Rampage and
  Island Wars. The code is in `gamemode/` and `islandwars/`.
- **The New Tides campaign**: three sagas for both tribes (`player/campaign/Saga*`).
- **Computer players**: Expert (`player/ai`), Ultra (`player/ultra`), Fable (`player/fable`) and Gauntlet
  (`player/gauntlet`), and an adaptive difficulty.
- **Map editors**: the 2D editor and the 3D editor in the game (`mapeditor/`), with maps the host sends to those who join.
- **Game options**: starting units, magic costs, health, unit range, resource caps and presets of all of them.

## Playing matches without a window

`com.oddlabs.tt.player.ai.sim.AIMatchRunner` plays computer players against each other as fast as the simulation runs.
Its header lists the options.

## Where the switches are

| What | Where |
|---|---|
| Name, folders, rules ticked at the start | `tt/.../global/Edition.java` |
| Version that keeps games apart | `common/.../util/Compatibility.java` |
| Rules of one game | `common/.../matchmaking/WorldConfig.java`, `tt/.../landscape/WorldParameters.java` |

## Credits

The map editor was ikill240's idea and started as his 2D editor (`common/.../oddlabs/mapeditor`, September 2026). The 3D
editor inside the game (`tt/.../mapeditor`) builds on code by Melodious-Funk (`mapeditorv2` branch of the official
repository, October 2026), reworked and extended here. Ships and
archipelago come from the official repository.
