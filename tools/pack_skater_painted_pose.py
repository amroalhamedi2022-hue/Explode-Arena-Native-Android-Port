#!/usr/bin/env python3
"""Register a separately authored Skater 4×4 pose sheet to its exact stock atlas.

Rows 0/1: idle poses. Rows 2/3: skating poses. Columns are stock atlas
directions right/down/left/up. The only original inputs are sprite masks,
geometry and palette constraints; the colored texture comes from the paint.
Usage: python3 tools/pack_skater_painted_pose.py authored-skater.png
"""
import json
import math
import sys

import numpy as np
from PIL import Image

from pack_worker_painted_pose import ANIM, D, H, W, pack, separate


def main():
    sheet = separate(sys.argv[1], set())
    meta = json.loads((ANIM / "meta.json").read_text())
    pal = json.loads((ANIM / "player_palettes.json").read_text())["players"][0]
    palette = np.asarray([tuple(bytes.fromhex(color[1:])) for color in pal], dtype="f")
    folder = ANIM / "hd/arcade01/faithful-skater"
    folder.mkdir(parents=True, exist_ok=True)
    for name, row in (("skater", 0), ("original_18", 2)):
        spec = meta[name]
        assert (spec["w"], spec["h"], spec["frames"], spec["ax"], spec["ay"]) == (W,H,32,8,12)
        idx = np.asarray(Image.open(ANIM/f"{name}_idx.png").convert("RGBA"))
        frames = []
        for f in range(spec["frames"]):
            direction = f // 8
            phase = f % 8
            t = (1 - math.cos((phase - 1)*math.pi/4))*.5
            frames.append(pack(idx[:,f*W:(f+1)*W], palette,
                               sheet[row*4+direction],sheet[(row+1)*4+direction],t))
        Image.fromarray(np.concatenate(frames,axis=1)).save(folder/f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
