#!/usr/bin/env python3
"""Fit a complete 4×4 hand-painted worker sheet to the original pose atlas.

Usage: python tools/pack_worker_painted_pose.py painted.png [flip_cell ...]
Requires Pillow, SciPy, NumPy for authoring only. Does not change the old
KO atlas, bone timing, metadata, palette definitions, or physics.
"""
from pathlib import Path
import json
import sys

import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

ROOT = Path(__file__).resolve().parents[1]
ANIM = ROOT / "app/src/main/assets/anim"
D, W, H = 8, 16, 24
Y, X = np.mgrid[:D*H, :D*W]
LOW_Y, LOW_X = (Y-D//2)/D, (X-D//2)/D
CY, CX = 8*H, 8*W


def separate(path, flips):
    sheet = Image.open(path).convert("RGBA")
    if sheet.getchannel("A").getextrema() != (0, 255):
        raise ValueError("Expected RGBA artwork with real transparent gutters")
    result = []
    for row in range(4):
        for col in range(4):
            x0, x1 = col*sheet.width//4, (col+1)*sheet.width//4
            y0, y1 = row*sheet.height//4, (row+1)*sheet.height//4
            cell = sheet.crop((x0, y0, x1, y1))
            bounds = cell.getchannel("A").point(lambda a: 255 if a>=178 else 0).getbbox()
            if not bounds or min(bounds[2]-bounds[0],bounds[3]-bounds[1]) < 40:
                raise ValueError(f"Missing authored figure at row {row}, column {col}")
            fig = cell.crop(bounds)
            if row*4+col in flips:
                fig = fig.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
            a = np.asarray(fig.resize((CX,CY),Image.Resampling.LANCZOS))
            result.append((a[:,:,:3].astype(np.float32),a[:,:,3]>160))
    return result


def sample(a, sy, sx, order=1):
    return map_coordinates(a, (sy,sx), order=order, mode="nearest", prefilter=order>1)


def material_groups(rgb, valid):
    r,g,b=np.moveaxis(rgb,2,0)
    y=np.mgrid[:CY,:CX][0]/CY
    hats=(r>39)&(r>1.40*g)&(r>1.40*b)&(y<.56)&valid
    shirt=(g>31)&(g>1.15*r)&(b>1.08*r)&valid
    heel=(r>1.33*g)&(r>1.38*b)&(y>.57)&valid
    skin=(r>59)&(r>1.13*g)&(g>1.10*b)&(~hats)&(~heel)&valid
    boot=(~hats)&(~shirt)&(~heel)&(~skin)&(y>.52)&valid
    fallbacks=(valid&(y<.45),valid&(y>.25)&(y<.76),
               valid&(y>.62),valid&(y>.64),valid&(y>.26)&(y<.75))
    return [a if a.sum()>32 else f for a,f in zip((hats,shirt,boot,heel,skin),fallbacks)]


def bounds(a):
    j,i=np.where(a)
    return j.min(),j.max(),i.min(),i.max()


def span(mask,sigma=3.0):
    lo,hi=np.full(mask.shape[0],np.nan),np.full(mask.shape[0],np.nan)
    for i,row in enumerate(mask):
        cols=np.flatnonzero(row)
        if cols.size: lo[i],hi[i]=cols[0],cols[-1]
    axis=np.arange(len(lo))
    has=axis[~np.isnan(lo)]
    return tuple(gaussian_filter(np.interp(axis,has,v[has]),sigma) for v in (lo,hi))


def solid_extend(rgb, mask):
    near=distance_transform_edt(~mask,return_distances=False,return_indices=True)
    return rgb[tuple(near)]


def rgb_sample(rgb,sy,sx):
    return np.stack([sample(rgb[:,:,k],sy,sx) for k in range(3)],axis=2)


def alpha_for_stock(mask):
    # Interpolate a smoothed, continuous coverage curve; constraints are set
    # on the *field* before interpolation, never stamped onto output pixels.
    # Fractional edges follow these contours rather than a staircase path.
    mask=np.asarray(mask,bool)
    field=gaussian_filter(mask.astype(np.float32),.57,mode="constant")-.5
    field=np.where(mask,np.maximum(field,.062),np.minimum(field,-.062))
    fine=sample(field,LOW_Y,LOW_X,3)
    a=np.clip((fine+.17)/.34,0,1)
    return a*a*(3-2*a)


def masks_of_old(frame,occupied):
    ids=frame[:,:,0]&15
    y=np.mgrid[:H,:W][0]
    r=(ids>=6)&(ids<=8)
    caps=r&(y<bounds(occupied)[0]+8)
    shirt=(ids>=9)&(ids<=14)
    boots=ids==15
    heels=r&(~caps)
    return [v&occupied for v in (caps,shirt,boots,heels,~(caps|shirt|boots|heels))]


def y_control(mask,hats,shirt):
    y0,y1,_,_=bounds(mask)
    if hats.any():
        cap=np.clip(np.percentile(np.where(hats)[0],86),y0+.18*(y1-y0),y0+.53*(y1-y0))
    else:
        cap=y0+.31*(y1-y0)
    if shirt.any():
        waist=np.clip(np.percentile(np.where(shirt)[0],90),cap+.14*(y1-y0),y0+.78*(y1-y0))
    else:
        waist=y0+.67*(y1-y0)
    return np.array((y0,cap,waist,y1))


def geometric_project(rgb, valid, groups, target, mids):
    """Fit full painted forms: cap baseline, jacket waist, feet, row silhouette."""
    source_y=y_control(valid,*groups[:2])
    target_y=y_control(target,*mids[:2])
    sy=np.interp(Y,target_y,source_y)
    dl,dr=span(target,2.20)
    sl,sr=span(valid,3.0)
    sl=np.interp(sy,np.arange(len(sl)),sl)
    sr=np.interp(sy,np.arange(len(sr)),sr)
    u=np.clip((X-dl[Y])/np.maximum(1,dr[Y]-dl[Y]),0,1)
    sx=sl*(1-u)+sr*u
    return rgb_sample(solid_extend(rgb,valid),sy,sx)


def material_project(rgb,mask,src,dst):
    sy0,sy1,_,_=bounds(src)
    dy0,dy1,_,_=bounds(dst)
    sy=np.clip(sy0+(Y-dy0)*((sy1-sy0)/max(1,dy1-dy0)),0,CY-1)
    dl,dr=span(dst,2.4)
    sl,sr=span(src,2.8)
    u=np.clip((X-dl[Y])/np.maximum(dr[Y]-dl[Y],1),0,1)
    sx=np.interp(sy,np.arange(CY),sl)*(1-u)+np.interp(sy,np.arange(CY),sr)*u
    return rgb_sample(solid_extend(rgb,src&mask),sy,sx)


def hue_confidence(c,j):
    r,g,b=np.moveaxis(c,2,0)
    if j in (0,3): z=(r-np.maximum(g,b))/42
    elif j==1: z=(np.minimum(g,b)-r)/37
    elif j==2: z=1-np.maximum.reduce((r,g,b))/100
    else: z=(r-b)/36
    return np.clip(z,.12,.96)


def fit(guide,target,groups):
    rgb,mask=guide
    source=material_groups(rgb,mask)
    whole=geometric_project(rgb,mask,source,target,groups)
    # Region channels maintain identity and sleeve continuity under large
    # animation pose deviations, with an organic crossfade between features.
    return [(whole*hue_confidence(whole,j)[:,:,None] +
             material_project(rgb,mask,source[j],g)*(1-hue_confidence(whole,j)[:,:,None]))
            if g.any() else np.zeros((*target.shape,3),"f") for j,g in enumerate(groups)]


def pack(old, palette, guide0, guide1, t):
    m=old[:,:,3]>=128
    if not m.any(): return np.zeros((CY,CX,4),np.uint8)
    reference=palette[old[:,:,0]&15]
    a=alpha_for_stock(m)
    shape=a>.47
    low=masks_of_old(old,m)
    constraints=[sample(g.astype(np.float32),LOW_Y,LOW_X) for g in low]
    geometry=[(g>.33)&shape for g in constraints]
    # Mild overlap of regions produces smooth color curves at subtexel
    # intersections; cap and jacket do not meet on a square pixel boundary.
    mixes=np.array([gaussian_filter(g,1.65) for g in constraints])
    nearest=distance_transform_edt(~m,return_distances=False,return_indices=True)
    low_masks=np.stack(low,axis=-1)
    nearest_g=low_masks[tuple(nearest)]
    for j in range(5):
        mixes[j]+=.025*sample(nearest_g[:,:,j].astype("f"),LOW_Y,LOW_X)
    mixes/=np.maximum(mixes.sum(axis=0),.0001)
    # Keep the main fabric folds from the authored whole figures.
    first=fit(guide0,shape,geometry)
    second=fit(guide1,shape,geometry)
    painted=np.zeros((CY,CX,3),"f")
    for j,g in enumerate(geometry):
        if not low[j].any(): continue
        piece=first[j]*(1-t)+second[j]*t
        z=reference[low[j]].mean(axis=0)
        if not g.any(): g=shape
        avg=piece[g].mean(axis=0)
        exp=(piece-avg)*([.73,.70,.72,.66,.66][j])
        if j==2:
            z=z+np.array((5,5,6))
        painted+=np.clip(z+exp,0,255)*mixes[j,:,:,None]
    # Match stock frame-average brightness and hue without bringing any old
    # RGB pixel staircase back into the new atlas.
    desired=reference[m].mean(axis=0)
    for _ in range(5):
        observed=painted[D//2::D,D//2::D][m].mean(axis=0)
        painted=np.clip(painted+(desired-observed)+[1.15,1.30,1.50],0,255)
    out=np.rint(np.dstack((painted, a*255))).astype(np.uint8)
    out[out[:,:,3]==0]=0
    return out


def main():
    atlas=separate(sys.argv[1],{int(i) for i in sys.argv[2:]})
    pal=json.loads((ANIM/"player_palettes.json").read_text())["players"][0]
    palette=np.asarray([tuple(bytes.fromhex(s[1:])) for s in pal],dtype="f")
    for name,row,phase0 in (("worker",0,0),("original_1",2,1)):
        original=np.asarray(Image.open(ANIM/f"{name}_idx.png").convert("RGBA"))
        frames=[]
        for i in range(32):
            facing=i//8
            phase=(i%8-phase0)%8
            z=(1-np.cos(phase*np.pi/4))/2
            a=atlas[row*4+facing]; b=atlas[(row+1)*4+facing]
            frames.append(pack(original[:,i*W:(i+1)*W],palette,a,b,z))
        target=ANIM/"hd/arcade01/faithful-worker"/f"{name}.png"
        Image.fromarray(np.concatenate(frames,axis=1)).save(target,optimize=True)

if __name__ == "__main__":
    main()
