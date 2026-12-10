#!/usr/bin/env python3
"""Fit two painted 4x4 sheets to the stock Stage 1 Fatman resource geometry.
Usage: python tools/pack_fatman_painted_pose.py living.png knockout.png
The original art is only a palette, pose-mask and registration constraint.
"""
import json
import math
import sys
import numpy as np
from PIL import Image
import pack_worker_painted_pose as fit

def set_width(w):
    fit.W=w
    fit.CX=w*fit.D
    fit.Y,fit.X=np.mgrid[:fit.CY,:fit.CX]
    fit.LOW_Y=(fit.Y-fit.D//2)/fit.D
    fit.LOW_X=(fit.X-fit.D//2)/fit.D

def main():
    anim=fit.ANIM
    pal=json.loads((anim/"player_palettes.json").read_text())["players"][0]
    palette=np.asarray([tuple(bytes.fromhex(x[1:])) for x in pal],dtype="f")
    out=anim/"hd/arcade01/faithful-fatman"
    out.mkdir(parents=True,exist_ok=True)
    for name in ("fatman",*(f"original_{i}" for i in range(12,17))):
        ko=name=="original_16"
        w=32 if ko else 16
        set_width(w)
        board=fit.separate(sys.argv[2 if ko else 1],set())
        old=np.asarray(Image.open(anim/f"{name}_idx.png").convert("RGBA"))
        frames=[]
        for f in range(old.shape[1]//w):
            if ko:
                a=b=board[f]
                weight=0
            else:
                idle=name=="fatman"
                col=f//8 if idle else int(name.split("_")[1])-12
                a,b=(board[col],board[4+col]) if idle else (board[8+col],board[12+col])
                p=f%8
                weight=min(1,p/4) if idle else (1-math.cos((p-1)*math.pi/4))/2
            frames.append(fit.pack(old[:,f*w:(f+1)*w],palette,a,b,weight))
        Image.fromarray(np.concatenate(frames,axis=1)).save(out/f"{name}.png",optimize=True)
if __name__=="__main__":
    main()
