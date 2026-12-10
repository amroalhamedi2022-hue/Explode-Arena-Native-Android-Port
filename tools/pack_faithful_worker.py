#!/usr/bin/env python3
"""Pack generated material paintings under the original registered 75 worker poses.

Usage: python tools/pack_faithful_worker.py artwork.png poses.png
The 2×2 artwork contains red cap, cyan shirt, black cloth/leather and ash.
Requires Pillow, NumPy and SciPy for authoring only; the game loads normal PNGs.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

ANIM = Path(__file__).resolve().parents[1] / "app/src/main/assets/anim"
D = 8
W, H = 16, 24

def materials(path):
    raw = Image.open(path).convert("RGB")
    side = min(raw.size)//2
    assert raw.width == raw.height and side>=384, raw.size
    return [np.asarray(raw.crop((x*side+5,y*side+5,(x+1)*side-5,(y+1)*side-5))
                       .resize((160,160),Image.Resampling.LANCZOS),dtype=np.float32)
            for y in range(2) for x in range(2)]

def directional_paintings(path):
    image=Image.open(path).convert("RGB")
    w,h=image.size
    results=[]
    for a in (0,3,1,2):  # verified stock order: right, up, down, left
        x,y=a%2,a//2
        p=np.asarray(image.crop((x*w//2,y*h//2,(x+1)*w//2,(y+1)*h//2)),dtype=np.float32)
        r,g,b=np.moveaxis(p,2,0)
        cap=(r>54)&(r>g*2.0)&(r>b*1.8)&(np.indices(r.shape)[0] < h*.225)
        shirt=(g>42)&(g>r*1.4)&(b>r*1.4)
        plane=np.indices(r.shape)[0]
        trousers=(np.max(p,axis=2)<57)&(plane>np.where(shirt)[0].mean())
        fields=[]
        for mask in (cap,shirt,trousers):
            iy,ix=np.where(mask)
            assert len(iy)>1000
            nearest=distance_transform_edt(~mask,return_distances=False,return_indices=True)
            v=p[tuple(nearest)][iy.min():iy.max()+1,ix.min():ix.max()+1]
            fields.append(np.asarray(Image.fromarray(v.astype(np.uint8)).resize((160,160),Image.Resampling.LANCZOS),
                                     dtype=np.float32))
        results.append(fields)
    return results

def pack(frame, textures, palette, poses=None, death=False):
    src = np.asarray(frame)
    occupied = src[:,:,3] >= 128
    ids = src[:,:,0] & 15
    empty = np.zeros((H*D,W*D,4),np.uint8)
    if not np.any(occupied):
        return empty
    y,x = np.mgrid[:H*D,:W*D]
    ix,iy = x//D,y//D
    nearest = distance_transform_edt(~occupied,return_distances=False,return_indices=True)
    visible_ids = ids[tuple(nearest)]
    # Smooth only the contour, never change its logical pixel-center coverage.
    signed = distance_transform_edt(occupied) - distance_transform_edt(~occupied)
    alpha = np.clip(.5 + map_coordinates(signed.astype("f"),[(y+.5)/D-.5,(x+.5)/D-.5],
                                           order=1,mode="nearest")*.96,0,1)
    alpha[4::D,4::D] = occupied
    material = np.select(((visible_ids>=6)&(visible_ids<=8),(visible_ids>=9)&(visible_ids<=14),
                          visible_ids==15),(0,1,2),default=4)
    if death: material[:]=3
    region = material[iy,ix]
    ref = palette[visible_ids][iy,ix]
    rgb = np.zeros_like(ref)
    centers = (y%D==4)&(x%D==4)&occupied[iy,ix]
    for n in range(5):
        m=region==n
        o=m & (alpha>=.5)
        if not o.any(): continue
        # Use edges only within each uniform material rather than bleeding
        # cyan into the cap or saturation into the black boots.
        weights=gaussian_filter(m.astype(np.float32),2.75)
        base=np.stack([gaussian_filter(ref[:,:,c]*m,2.75)/np.maximum(weights,1e-6) for c in range(3)],axis=2)
        base=base*.78+ref*.22
        yy,xx=np.where(o)
        # Place authored folds in object space, locked to the logical center and
        # to the top of this material to avoid skating across walk cycles.
        ux=np.clip((x-(W*D/2 - 48))/96,0,1)
        uy=np.clip((y-min(yy))/(100 if n==3 else (59 if n in (0,2) else 80)),0,1)
        if n!=4:
            tex=textures[n]
            swatch=np.stack([map_coordinates(tex[:,:,c],[uy*158,ux*158],order=1) for c in range(3)],axis=2)
            # Lock the material colors to palette zero but preserve luminance
            # detail painted in the crops (weave, seams, folds and soot).
            if poses is not None and n<3:
                # Reference-pose highlight/crease layout follows the facing
                # direction and is remapped into each unaltered stock frame.
                pu=np.clip((x-min(xx))/max(1,max(xx)-min(xx)),0,1)
                pv=np.clip((y-min(yy))/max(1,max(yy)-min(yy)),0,1)
                swatch=swatch*.58+np.stack([
                    map_coordinates(poses[n][:,:,c],[pv*158,pu*158],order=1)
                    for c in range(3)],axis=2)*.42
            delta=(swatch-swatch[o].mean(axis=0))
            lum=delta @ np.array((.24,.65,.11)) if n!=0 else delta[:,:,0]
            weight=np.array(((1,.11,.11),(.12,.80,1),(.43,.44,.47),(.35,.36,.38))[n])
            if n in (2,3):
                base+=np.clip(lum[:,:,None]*weight*.82,0,19)
            else:
                base+=lum[:,:,None]*weight*.63
        if n in (0,1,4):
            # Protect the tint of every original shade at its logical center.
            for idx in np.unique(visible_ids[iy,ix][m]):
                q=m & (visible_ids[iy,ix]==idx)
                sample=q & centers
                if sample.any(): base[q]+=palette[idx]-base[sample].mean(axis=0)
        rgb[m]=base[m]
    out=np.dstack((np.clip(rgb,0,255),alpha*255)).round().astype(np.uint8)
    out[out[:,:,3]==0]=0
    return out

def main():
    textures=materials(sys.argv[1])
    directions=directional_paintings(sys.argv[2])
    pal=np.asarray([tuple(bytes.fromhex(x[1:])) for x in
        json.loads((ANIM/"player_palettes.json").read_text())["players"][0]],dtype=np.float32)
    target=ANIM/"hd/arcade01/faithful-worker"
    target.mkdir(exist_ok=True)
    for name,n in (("worker",32),("original_1",32),("death",11)):
        image=Image.open(ANIM/f"{name}_idx.png").convert("RGBA")
        assert image.size==(n*W,H)
        frames=[pack(image.crop((i*W,0,(i+1)*W,H)),textures,pal,
                     poses=None if name=="death" else directions[i//8],death=name=="death")
                for i in range(n)]
        Image.fromarray(np.concatenate(frames,axis=1)).save(target/f"{name}.png",optimize=True)

if __name__ == "__main__":
    main()
