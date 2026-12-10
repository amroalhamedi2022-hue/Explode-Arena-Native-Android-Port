#!/usr/bin/env python3
"""Register two painted worker sheets to 75 stock animation silhouettes.

Usage: python tools/pack_faithful_worker.py poses.png knockout.png
Pose guide: 4x4 sheet, rows idle 0/4 then walk 1/5, columns atlas direction.
KO guide: 4x3 sheet in stock ordinal order. Both are transparent artworks.
Requires Pillow, NumPy and SciPy for authoring only.
"""
from pathlib import Path
import json
import sys

import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

D, W, H = 8, 16, 24
ANIM = Path(__file__).resolve().parents[1] / "app/src/main/assets/anim"
Y, X = np.mgrid[:H*D, :W*D]
LOW_Y, LOW_X = Y//D, X//D
CENTER = (Y%D == 4) & (X%D == 4)
GROUP_CHANNEL = (np.array((1., .38, .31)), np.array((.18, 1., 1.)),
                 np.array((.82, .88, .97)), np.array((1., .37, .27)),
                 np.array((1., .85, .66)))


def separate(image, ncols, nrows, nframes):
    im = Image.open(image).convert("RGBA")
    cw, ch = im.width/ncols, im.height/nrows
    results = []
    for f in range(nframes):
        x, y = f%ncols, f//ncols
        cell = im.crop(tuple(round(k) for k in (x*cw,y*ch,(x+1)*cw,(y+1)*ch)))
        box = cell.getchannel("A").point(lambda v: 255 if v>=128 else 0).getbbox()
        if not box:
            raise ValueError(f"empty source cell {f} in {image}")
        cell = cell.crop(box)
        if min(cell.size) < 40 or max(cell.size) < 100:
            raise ValueError(f"unexpected small source cell {f} in {image}")
        a = np.asarray(cell.resize((160,192),Image.Resampling.LANCZOS))
        valid = a[:,:,3] >= 144
        if not valid.any(): raise ValueError("art must contain real transparent sprites")
        results.append((a[:,:,:3].astype("f"),valid))
    return results


def bounds(m):
    y,x = np.where(m)
    return min(y),max(y),min(x),max(x)


def compact_spans(m):
    lo = np.full(m.shape[0], np.nan)
    hi = lo.copy()
    for i,row in enumerate(m):
        a = np.flatnonzero(row)
        if a.size: lo[i],hi[i]=a[0],a[-1]
    valid = np.flatnonzero(~np.isnan(lo))
    grid = np.arange(len(lo))
    return (gaussian_filter(np.interp(grid, valid, lo[valid]),1.8),
            gaussian_filter(np.interp(grid, valid, hi[valid]),1.8))


def material_groups(rgb, valid):
    r,g,b = np.moveaxis(rgb,2,0)
    # Identify construction landmarks in the paintings, not fabricated color
    # swatches. The grade may change but features stay spatially coherent.
    rr=np.indices(r.shape)[0]/r.shape[0]
    hat=(r>40)&(r>g*1.36)&(r>b*1.25)&(rr<.55)&valid
    shirt=(g>r*1.29)&(b>r*1.15)&(g>25)&valid
    boot=(r>g*1.47)&(r>b*1.38)&(rr>.55)&valid
    skin=(r>g*1.17)&(g>b*1.19)&(r>59)&(~hat)&(~boot)&valid
    cloth=(~hat)&(~shirt)&(~skin)&(~boot)&(rr>.51)&valid
    groups = [hat,shirt,cloth,boot,skin]
    for i,g in enumerate(groups):
        if g.sum()<20:
            groups[i] = [valid & (rr<.42), valid & (rr>.25) & (rr<.74),
                         valid & (rr>.65), valid & (rr>.63),
                         valid & (rr>.30) & (rr<.76)][i]
    return groups


def project(rgb, valid, group, dst):
    """Warp a complete drawn construction region to a stock pose region.

    Bounds follow the source/project silhouette at each row. Nearest source
    pixels are used only to prevent transparent edges or different colors
    from bleeding into the authored region during remapping.
    """
    if not dst.any(): return np.zeros((*dst.shape,3),"f")
    dy0,dy1,_,_=bounds(dst)
    sy0,sy1,_,_=bounds(group)
    dy=(Y-dy0)/max(1,dy1-dy0)
    sy=np.clip(sy0+dy*(sy1-sy0),0,rgb.shape[0]-1)
    dl,dr=compact_spans(dst)
    sl,sr=compact_spans(group)
    u=np.clip((X-dl[Y])/np.maximum(dr[Y]-dl[Y],1),0,1)
    sx=np.interp(sy,np.arange(len(sl)),sl)*(1-u)+np.interp(sy,np.arange(len(sr)),sr)*u
    nearest=distance_transform_edt(~(group&valid),return_distances=False,return_indices=True)
    extended=rgb[tuple(nearest)]
    return np.stack([map_coordinates(extended[:,:,k],[sy,sx],order=1,mode="nearest") for k in range(3)],2)


def alpha_mask(mask):
    # Smooth within an original texel. The alpha decision at every shipped
    # logical pixel center is held exact without enlarging the character.
    d=distance_transform_edt(mask)-distance_transform_edt(~mask)
    sd=map_coordinates(d.astype("f"),[(Y+.5)/D-.5,(X+.5)/D-.5],order=3,mode="nearest")
    coverage=np.clip(.5+sd*.95,0,1)
    a=coverage[4::D,4::D]
    a[mask]=np.maximum(a[mask],.52)
    a[~mask]=np.minimum(a[~mask],.48)
    return coverage


def stock_groups(ids, occupied):
    sy = bounds(occupied)[0]
    red=(ids>=6)&(ids<=8)
    cyan=(ids>=9)&(ids<=14)
    # A heel red accent is distinct from the flat cap.
    split=np.indices(ids.shape)[0] < sy+9
    return np.select([red&split,cyan,ids==15,red&~split],[0,1,2,3],default=4)


def grade(paint, old, core, n):
    # Smooth palette grading: preserve seams, pose-specific cut and highlights
    # from the paint, while keeping exact original color family and enough
    # contrast against the sandy background.
    tone = np.asarray(paint,float)
    target = old[core].mean(axis=0)
    avg=tone[core].mean(axis=0)
    luma=np.sum((tone-avg)*[.22,.69,.09],axis=2)
    if n in (0,1,3):
        # Start from the authored chromatic detail, with the dominant original
        # color directing hue. Avoid flat red/cyan from clipped bright texture.
        body=(tone-avg)*.58+luma[:,:,None]*GROUP_CHANNEL[n]*.36
        # Exact color blocks used to hide the actual seams. Keep a small
        # stock light-direction cue (not the old shading grid).
        edge=np.stack([gaussian_filter(old[:,:,k],3.) for k in range(3)],2)
        body+=(edge-edge[core].mean(axis=0))*.15
        ans=target+body
    elif n == 2:
        ans=target+(tone-avg)*.40+[3,4,5]
    else:
        ans=target+(tone-avg)*.60
    return np.clip(ans,0,255)


def balance(painted, expected, center):
    # Fit the frame's observed color means without flattening its local
    # sculpted details. Near-black stock colors retain restrained authored rim.
    mean=expected[center].mean(axis=0)
    for _ in range(4):
        actual=painted[center].mean(axis=0)
        shift=np.maximum(mean-actual,-8)+np.array([1.2,1.3,1.5])
        painted=np.clip(painted+shift,0,255)
    return painted


def pack(frame, palette, guide_a, guide_b=None, phase=0.):
    ids=(frame[:,:,0]&15)
    occupied=frame[:,:,3]>=128
    out=np.zeros((H*D,W*D,4),np.uint8)
    if not occupied.any():
        return out
    al=alpha_mask(occupied)
    nearest=distance_transform_edt(~occupied,return_distances=False,return_indices=True)
    old=palette[ids[tuple(nearest)]][LOW_Y,LOW_X]
    central=CENTER&occupied[LOW_Y,LOW_X]
    if guide_b is None:
        rgb,mask=guide_a
        layer=project(rgb,mask,mask,al>=.5)
        # Stock final collapse is near black; brightness is relative soot
        # detail rather than a new grey, colored or glowing death effect.
        relative=(layer-layer[central].mean(axis=0))
        paint=balance(np.clip(old+relative*.34+[3,4,5],0,30),old,central)
    else:
        groups=stock_groups(ids,occupied)[tuple(nearest)][LOW_Y,LOW_X]
        rgb_a,mask_a=guide_a
        rgb_b,mask_b=guide_b
        a=material_groups(rgb_a,mask_a)
        b=material_groups(rgb_b,mask_b)
        paint=np.zeros((H*D,W*D,3),"f")
        for n in range(5):
            region=groups==n
            core=region&central
            if not core.any(): continue
            active=region&(al>=.48)
            from_a=project(rgb_a,mask_a,a[n],active)
            from_b=project(rgb_b,mask_b,b[n],active)
            drawn=grade(from_a*(1-phase)+from_b*phase,old,core,n)
            paint[region]=drawn[region]
        # Subpixel blends at material seams only; no global filtering.
        paint=balance(paint,old,central)
        blend=gaussian_filter(paint,(1.15,1.15,0.))
        paint=paint*.82+blend*.18
    out=np.rint(np.dstack((paint, al*255.))).astype(np.uint8)
    out[out[:,:,3]==0]=0
    return out


def main():
    painted=separate(sys.argv[1],4,4,16)
    ko=separate(sys.argv[2],4,3,11)
    palette=np.array([tuple(bytes.fromhex(s[1:])) for s in
        json.loads((ANIM/"player_palettes.json").read_text())["players"][0]],dtype="f")
    target=ANIM/"hd/arcade01/faithful-worker"
    target.mkdir(exist_ok=True)
    for name,n in (("worker",32),("original_1",32),("death",11)):
        ref=np.asarray(Image.open(ANIM/f"{name}_idx.png").convert("RGBA"))
        assert ref.shape==(H,n*W,4)
        frames=[]
        for f in range(n):
            original=ref[:,f*W:(f+1)*W]
            if name=="death":
                frames.append(pack(original,palette,ko[f]))
                continue
            start,step=(0,0) if name=="worker" else (8,1)
            direction=f//8
            phase=(f%8-step)%8
            blend=(1-np.cos(phase*np.pi/4))*.5
            frames.append(pack(original,palette,painted[start+direction],
                               painted[start+4+direction],blend))
        Image.fromarray(np.concatenate(frames,axis=1)).save(target/f"{name}.png",optimize=True)

if __name__=="__main__":
    main()
