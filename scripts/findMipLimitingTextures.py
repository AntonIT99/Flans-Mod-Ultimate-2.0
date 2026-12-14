"""Lists the bundled item and block textures that lower the mipmap level of their atlas.

Minecraft stitches every texture of an atlas at the same mipmap level. A sprite can only be
halved as often as both of its sides stay whole numbers, so a sprite whose width or height is
not a multiple of 2^level lowers the level of the whole atlas and logs, for example:

    Texture flansmod:item/blank with size 4x4 limits mip level from 4 to 2

The game names only the sprites that lower the level further than an earlier one did, so a log
shows a few of them. This script finds all of them in the source trees.

Usage:
    python scripts/findMipLimitingTextures.py              list every limiting texture
    python scripts/findMipLimitingTextures.py --level 4    the mip level to keep (default 4, the game's default)
    python scripts/findMipLimitingTextures.py --check      exit with 1 when any texture limits the level
"""

import argparse
import json
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ATLAS_FOLDERS = ("item", "block")
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


def png_size(path):
    with path.open("rb") as file:
        header = file.read(24)
    if len(header) < 24 or header[:8] != PNG_SIGNATURE or header[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", header[16:24])


def frame_size(path, width, height):
    """An animated texture is stitched one frame at a time; a frame is square unless its .mcmeta says otherwise."""
    meta = path.with_name(path.name + ".mcmeta")
    if not meta.is_file():
        return width, height
    try:
        animation = json.loads(meta.read_text(encoding="utf-8-sig")).get("animation")
    except (ValueError, UnicodeDecodeError):
        return width, height
    if not isinstance(animation, dict):
        return width, height
    frame_width = animation.get("width")
    frame_height = animation.get("height")
    if frame_width is None and frame_height is None:
        side = min(width, height)
        return side, side
    return frame_width or width, frame_height or height


def max_level(width, height):
    """How often both sides can be halved, as Minecraft's SpriteLoader computes it."""
    lowest = min(width & -width, height & -height)
    return lowest.bit_length() - 1


def textures():
    for assets in sorted(ROOT.joinpath("src").rglob("assets")):
        if not assets.is_dir() or "encrypted" in assets.parts:
            continue
        for namespace in sorted(path for path in assets.iterdir() if path.is_dir()):
            for folder in ATLAS_FOLDERS:
                base = namespace / "textures" / folder
                if base.is_dir():
                    yield from sorted(base.rglob("*.png"))


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--level", type=int, default=4, help="mipmap level to keep (default 4)")
    parser.add_argument("--check", action="store_true", help="exit with 1 when a texture limits the level")
    args = parser.parse_args()

    found = []
    for path in textures():
        size = png_size(path)
        if size is None or 0 in size:
            print(f"unreadable PNG: {path.relative_to(ROOT).as_posix()}", file=sys.stderr)
            continue
        width, height = frame_size(path, *size)
        level = max_level(width, height)
        if level < args.level:
            found.append((level, width, height, path.relative_to(ROOT).as_posix()))

    for level, width, height, path in sorted(found):
        print(f"level {level}  {width}x{height}  {path}")
    print(f"{len(found)} texture(s) limit the mip level below {args.level}")
    return 1 if args.check and found else 0


if __name__ == "__main__":
    sys.exit(main())
