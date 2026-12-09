#!/usr/bin/env python3
"""Export a private art reference from the native static layer stack, not gameplay."""
import argparse
import hashlib
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
TILE = 8
CELL = 16


def render(index, output):
    source = (ASSETS / f"levels/lvl{index:03d}.json").read_bytes()
    level = json.loads(source)
    width, height = level["width"], level["height"]
    atlas = Image.open(ASSETS / "tiles_arena.png").convert("RGBA")
    cols = atlas.width // TILE
    backdrop = Image.new("RGBA", (width, height), (0, 0, 0, 255))
    excluded = set(level["brickLayers"])
    for layer_id, layer in enumerate(level["layers"]):
        if layer_id in excluded:
            continue
        for cell, tile in enumerate(layer["tiles"]):
            if tile < 0:
                continue
            position = tile & 0xFFF
            x, y = ((position % cols) * TILE, (position // cols) * TILE)
            image = atlas.crop((x, y, x + TILE, y + TILE))
            if tile & 0x4000:
                image = image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
            if tile & 0x2000:
                image = image.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
            col, row = cell % layer["w"], cell // layer["w"]
            backdrop.alpha_composite(image, (layer["x"] + col * TILE, layer["y"] + row * TILE))
    overlay = Image.new("RGB", (width, height), "black")
    draw = ImageDraw.Draw(overlay)
    for i, flag in enumerate(level["grid"]):
        x, y = i % level["gridW"] * CELL, i // level["gridW"] * CELL
        if flag:
            draw.rectangle((x, y, x + CELL - 1, y + CELL - 1),
                           fill="white" if flag == 1 else "gray")
    backdrop.convert("RGB").save(output / "static-source.png")
    overlay.save(output / "collision-reference.png")
    (output / "contract.json").write_text(json.dumps({
        "level": index, "levelSha256": hashlib.sha256(source).hexdigest(),
        "logicalWidth": width, "logicalHeight": height,
        "brickLayersExcluded": sorted(excluded),
        "collisionReference": {"white": "wall", "gray": "destructible", "black": "walkable or outside grid"},
        "evidence": "offline stock level composition, not a gameplay screenshot"
    }, indent=2) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("index", type=int, choices=range(41))
    parser.add_argument("private_output", type=Path)
    args = parser.parse_args()
    if args.private_output.resolve().is_relative_to(ROOT):
        parser.error("Choose a private output directory outside the repository")
    args.private_output.mkdir(parents=True, exist_ok=False, mode=0o700)
    render(args.index, args.private_output)
