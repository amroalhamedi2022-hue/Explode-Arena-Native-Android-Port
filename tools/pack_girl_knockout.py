#!/usr/bin/env python3
"""Map 16 individually painted poses to the stock girl knockout sequence."""
import json
import sys
import numpy as np
from PIL import Image
import pack_girl_painted_pose as girl

fit = girl.fit
def main():
    board=fit.separate(sys.argv[1],set())
    fit.material_groups=girl.source
    fit.masks_of_old=girl.target
    fit.hue_confidence=girl.confidence
    anim=girl.ANIM
    pal=json.loads((anim/"player_palettes.json").read_text())["players"][0]
    palette=np.asarray([tuple(bytes.fromhex(x[1:])) for x in pal],dtype="f")
    raw=np.asarray(Image.open(anim/"original_10_idx.png").convert("RGBA"))
    assert raw.shape==(24,16*16,4)
    poses=[fit.pack(raw[:,i*16:(i+1)*16],palette,art,art,0) for i,art in enumerate(board)]
    Image.fromarray(np.concatenate(poses,axis=1)).save(anim/"hd/arcade01/faithful-girl/original_10.png",optimize=True)
if __name__=="__main__":
    main()
