#!/usr/bin/env python3
"""Register a painted 4×4 girl pose board to the original Stage 1 atlas.
Rows 0/1: idle phases 0,3. Rows 2/3: walks at phases 1,5.
The source board is artwork; indexed stock data provide registration and
material constraints only. Original KO and all timing are left untouched.
"""
import json
import math
import sys
import numpy as np
from PIL import Image
import pack_worker_painted_pose as fit

ANIM, D, W, H = fit.ANIM, fit.D, fit.W, fit.H

def source(rgb, valid):
    r,g,b = np.moveaxis(rgb, 2, 0)
    y = fit.Y / fit.CY
    hair = (r > 87) & (g > .76*r) & (r > 1.01*b) & (y < .55)
    fabric = (g > 32) & (g > 1.2*r) & (b > 1.1*r)
    coat = (r > 45) & (r > 1.34*g) & (r > 1.28*b)
    dark = (np.maximum.reduce((r,g,b)) < 78) & (y > .50)
    skin = (r > 64) & (r > 1.07*g) & (g > 1.05*b) & ~hair & ~coat
    return [best if best.sum()>32 else valid & fallback for mask, fallback in
            ((hair,y<.45),(fabric,(y>.25)&(y<.76)),(dark,y>.65),(coat,y>.45),(skin,y<.58))
            for best in [mask & valid]]

def target(old, occupied):
    ids = old[:,:,0]&15
    y = np.mgrid[:H,:W][0]
    hair = ((ids>=1)&(ids<=3)) & (y < fit.bounds(occupied)[0]+8)
    fabric = (ids>=9)&(ids<=14)
    dark = ids==15
    red = (ids>=6)&(ids<=8)
    return [g & occupied for g in (hair,fabric,dark,red,~(hair|fabric|dark|red))]

def confidence(rgb,j):
    r,g,b = np.moveaxis(rgb,2,0)
    if j==0: z=(np.minimum(r,g)-68)/84
    elif j==1: z=(np.minimum(g,b)-r)/38
    elif j==2: z=1-np.maximum.reduce((r,g,b))/104
    elif j==3: z=(r-np.maximum(g,b))/45
    else: z=(r-b)/36
    return np.clip(z,.12,.95)

def main():
    board = fit.separate(sys.argv[1], set())
    fit.material_groups = source
    fit.masks_of_old = target
    fit.hue_confidence = confidence
    pal=json.loads((ANIM/"player_palettes.json").read_text())["players"][0]
    palette=np.asarray([tuple(bytes.fromhex(x[1:])) for x in pal], dtype="f")
    folder=ANIM/"hd/arcade01/faithful-girl"
    folder.mkdir(parents=True,exist_ok=True)
    for n in ["girl"]+[f"original_{i}" for i in range(6,10)]:
        old=np.asarray(Image.open(ANIM/f"{n}_idx.png").convert("RGBA"))
        frames=[]
        for f in range(old.shape[1]//W):
            col=f//8 if n=="girl" else int(n.split("_")[1])-6
            row=0 if n=="girl" else 2
            p=f%8
            t=(1-math.cos((p-1)*math.pi/4))*.5 if row else min(1,p/3)
            frames.append(fit.pack(old[:,f*W:(f+1)*W],palette,board[row*4+col],board[(row+1)*4+col],t))
        Image.fromarray(np.concatenate(frames,axis=1)).save(folder/f"{n}.png", optimize=True)

if __name__ == "__main__":
    main()
