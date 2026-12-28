"""Pack a changed game as a mod for the Mods page (see docs/mods.md).

    python tools/scripts/pack_mod.py --mod DIR --changed PATH... --original PATH... --output my-mod.zip

--mod       a folder with the mod.properties and the pictures it names
--changed   jars or folders of the changed game: tt.jar, common.jar and the converted assets
--original  the same ones of the original game

The mod gets all of the changed game's classes, so that it never mixes with those of another version, and the resources
that are new or not the same as the original's.
"""
import argparse
import os
import sys
import zipfile

SKIPPED = ("META-INF/", "module-info.class", "mods/original/")
EPOCH = (1980, 1, 1, 0, 0, 0)  # the same contents make the same file


def entries(path):
    """Yields (name, function that reads it) for everything in a jar or folder."""
    if os.path.isdir(path):
        for folder, _, files in os.walk(path):
            for file in files:
                full = os.path.join(folder, file)
                yield os.path.relpath(full, path).replace(os.sep, "/"), lambda full=full: open(full, "rb").read()
    else:
        archive = zipfile.ZipFile(path)
        for info in archive.infolist():
            if not info.is_dir():
                yield info.filename, lambda info=info: archive.read(info)


def collect(paths):
    result = {}
    for path in paths:
        if not os.path.exists(path):
            sys.exit(f"{path} does not exist")
        for name, read in entries(path):
            if not name.startswith(SKIPPED):
                result.setdefault(name, read)  # as on a class path, the first one counts
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--mod", required=True)
    parser.add_argument("--changed", required=True, nargs="+")
    parser.add_argument("--original", required=True, nargs="+")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    original = collect(args.original)
    contents = {name: read() for name, read in entries(args.mod)}
    if "mod.properties" not in contents:
        sys.exit(f"No mod.properties in {args.mod}")
    for name, read in collect(args.changed).items():
        data = read()
        if (name.startswith("com/oddlabs/") and name.endswith(".class")) or name not in original or original[name]() != data:
            contents.setdefault(name, data)

    with zipfile.ZipFile(args.output, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name in sorted(contents, key=lambda name: (name != "mod.properties", name)):
            info = zipfile.ZipInfo(name, EPOCH)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            archive.writestr(info, contents[name])
    print(f"{args.output}: {len(contents)} files, {os.path.getsize(args.output) / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
