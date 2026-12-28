# Mods

The original game is what starts. **Mods** in the main menu shows a square for it and for every installed mod. Rest the
mouse on a square, or go there with the arrow keys, to see pictures of the game and read what it is about. **Play**
(or a double click) ends the running game and starts the other one in its place; the original is a square like the
others, so it is just as easy to get back.

## Installing one

- **Test a mod from a file...** adds a mod to the page without installing it. Play it from there, and press **Install**
  if you want to keep it.
- **Open mods folder** opens the folder the installed ones are in. Files that you put there show up the next time you
  open the page, and a mod is gone when its file is.

The game looks in `mods` beside the game, for the ones it comes with, and in `mods` in the folder with your settings
(`%APPDATA%\TribalTrouble`, `~/.config/tribaltrouble` or `~/Library/Application Support/TribalTrouble`), which is where
**Install** puts them.

A mod is a program: it can do whatever you can do on your computer. Only start mods from people you trust.

Each mod keeps settings and saved games of its own, in `mod-data` beside the original's, and starts out with a copy of
them. Failures of a mod are not sent to the bug tracker, and if one stops with an error the original game comes back.

From a terminal, `--mod <file>` starts a mod straight away: `./gradlew tt:run --args="--mod my-mod.zip"`.

## Making one

A mod is a zip or jar file (or a folder, while you work on it) with these things in it:

| Contents | What it is for |
|---|---|
| `mod.properties` | What the mod is called and what it is about |
| pictures, `.png` or `.jpg` | The square and the previews |
| `com/oddlabs/...` classes and any resources | Whatever the mod changes |

`mod.properties` is UTF-8 text:

```properties
id=my-mod
title=My Mod
version=1.0
author=Me
summary=One or two sentences that say what is different.
tile=tile.jpg
previews=preview1.jpg,preview2.jpg,preview3.jpg
```

Only the title has to be there. The id tells versions of the same mod apart from other mods. The tile fills a square,
and previews are shown at 16 to 9; other shapes are cut to fit.

### How it is loaded

Every game that is started gets a class loader of its own (`com.oddlabs.tt.mods.GameLoader`). It looks for each class
and resource in the mod first and takes the original where the mod has none. So a mod can be

- resources only: a texture, sound, model or `.properties` file under the same name as the original's;
- a few classes, as long as they fit the version of the game they run in;
- the whole game: all of its classes. This is what a fork wants, because then nothing depends on the original's version.

Libraries always come from the original game. A mod can't bring another version of LWJGL.

### Packing a fork

`tools/scripts/pack_mod.py` compares a changed game with the original and packs what is different:

```bash
./gradlew tt:installDist        # in both source trees
python tools/scripts/pack_mod.py --mod path/to/folder/with/mod.properties \
    --changed fork/tt/build/install/tt/lib/*.jar \
    --original original/tt/build/install/tt/lib/*.jar \
    --output my-mod.zip
```

The pictures and the `mod.properties` in the fork's `tt/src/main/resources/mods/original` are what the fork shows of
itself when it is started on its own. The mod leaves them out, so that folder can also be the one for `--mod`.

Put the file into `mods` at the root of this repository to have it come with the game.

A mod that changes the rules must not play against the original online. Give it another `Compatibility.SIM_VERSION`.
