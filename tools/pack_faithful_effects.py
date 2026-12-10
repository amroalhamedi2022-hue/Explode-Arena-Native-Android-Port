#!/usr/bin/env python3
"""Register painted crawler poses and dust into the existing layout and game clocks."""
from pathlib import Path
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

ANIM=Path(__file__).resolve().parents[1]/"app/src/main/assets/anim"

def paintings(file,rows,cols):
    pic=Image.open(file).convert("RGB")
    result=[]
    for y in range(rows):
        for x in range(cols):
            rgb=np.asarray(pic.crop((x*pic.width//cols,y*pic.height//rows,
                 (x+1)*pic.width//cols,(y+1)*pic.height//rows)),dtype="f")
            r,g,b=np.moveaxis(rgb,2,0)
            clean=(g>.69*np.minimum(r,b)) | (np.maximum(r,b)-g<34)
            if rows*cols==8:
                clean=(g>r*1.1)&(g>b*1.1)
            yy,xx=np.where(clean)
            rgb=rgb[yy.min():yy.max()+1,xx.min():xx.max()+1]
            mask=clean[yy.min():yy.max()+1,xx.min():xx.max()+1]
            fill=distance_transform_edt(~mask,return_distances=False,return_indices=True)
            shape=np.asarray(Image.fromarray(mask).resize((32,32),Image.Resampling.NEAREST),dtype=float)
            result.append((rgb[tuple(fill)],shape,rgb.shape[1]/rgb.shape[0]))
    return result

def plate(frame, recipes, scale, family, index, count):
    h,w=frame.shape[:2]
    y,x=np.mgrid[:h*scale,:w*scale]
    anchor=scale//2
    alpha=frame[:,:,3]/255.
    opaque=alpha>=.5
    if not opaque.any():
        return np.asarray(Image.fromarray(frame).resize((w*scale,h*scale),Image.Resampling.BILINEAR))
    if family=="crawler":
        signed=distance_transform_edt(opaque)-distance_transform_edt(~opaque)
        a=np.clip(.5+map_coordinates(signed,[(y+.5)/scale-.5,(x+.5)/scale-.5],order=1,mode="nearest"),0,1)
    else:
        a=np.clip(map_coordinates(alpha,[(y+.5)/scale-.5,(x+.5)/scale-.5],order=1,mode="nearest"),0,1)
    a[anchor::scale,anchor::scale]=alpha
    nearest=distance_transform_edt(~opaque,return_distances=False,return_indices=True)
    raw=frame[:,:,:3][tuple(nearest)]
    body=opaque
    if family=="crawler":
        body=opaque & (frame[:,:,1]>28) & (frame[:,:,1]>frame[:,:,0]+10)
    if not body.any(): body=opaque
    yy,xx=np.where(body)
    bx,by=xx.min()*scale,yy.min()*scale
    bw,bh=(xx.max()-xx.min()+1)*scale,(yy.max()-yy.min()+1)*scale
    aspect=bw/bh
    def sample(src):
        im=Image.fromarray(src.astype(np.uint8)).resize((bw,bh),Image.Resampling.LANCZOS)
        return np.asarray(im,dtype="f")[np.clip(y-by,0,bh-1),np.clip(x-bx,0,bw-1)]
    if family=="crawler":
        shape=np.asarray(Image.fromarray(body[yy.min():yy.max()+1,xx.min():xx.max()+1])
                         .resize((32,32),Image.Resampling.NEAREST),dtype=float)
        key=min(range(8),key=lambda k: np.mean(abs(recipes[k][1]-shape))+.40*abs(np.log(recipes[k][2]/aspect)))
        finished=sample(recipes[key][0])
        ownbody=body[tuple(nearest)][y//scale,x//scale]
        base=raw[y//scale,x//scale].astype("f")
        # Dark shadow in the stock strip stays a shadow. Newly painted gel
        # occupies only the original body instead of spilling onto the sand.
        for c in range(3):
            f=finished[:,:,c]
            stock=frame[:,:,c][body].mean()
            for _ in range(6):
                f=np.clip(f+stock-f[anchor::scale,anchor::scale][body].mean(),0,255)
            base[:,:,c][ownbody]=f[ownbody]
        rgb=base
        # Keep the old registration but lower its opacity in the sand lighting.
        a=np.where(ownbody,a,a*.60)
        centers=a[anchor::scale,anchor::scale]
        centers[(~body)&opaque]=np.maximum(centers[(~body)&opaque],.515)
    else:
        mix=np.clip((index/(count-1)-.22)/.60,0,1)
        art=sample(recipes[0][0])*(1-mix)+sample(recipes[1][0])*mix
        rgb=np.stack([map_coordinates(raw[:,:,c].astype("f"),[(y+.5)/scale-.5,(x+.5)/scale-.5],
             order=1,mode="nearest") for c in range(3)],axis=2)
        # Preserve each phase's existing white/blue or charcoal grade, while
        # the authored terrain grains and folds supply its new local detail.
        for c in range(3):
            energy=art[:,:,c]
            rgb[:,:,c]=rgb[:,:,c]*.55+.76*(energy-gaussian_filter(energy,scale*.9))
            target=frame[:,:,c][opaque].mean()
            v=rgb[:,:,c]
            for _ in range(6):
                v=np.clip(v+target-v[anchor::scale,anchor::scale][opaque].mean(),0,255)
            rgb[:,:,c]=v
    out=np.rint(np.dstack((rgb,a*255))).astype(np.uint8)
    out[out[:,:,3]==0]=0
    return out

out=ANIM/"hd/arcade01/faithful-effects"
out.mkdir(exist_ok=True)
crawler=paintings(sys.argv[1],2,4)
smoke=paintings(sys.argv[2],2,2)
for stock,name,frames,w,d,art in (
    ("worm","crawler",32,16,8,crawler),("brick_smoke","brick_smoke",20,32,6,smoke[:2]),
    ("puff","puff",13,24,8,smoke[2:])):
    ref=np.asarray(Image.open(ANIM/f"{stock}.png").convert("RGBA"))
    strips=[plate(ref[:,i*w:(i+1)*w],art,d,name,i,frames) for i in range(frames)]
    Image.fromarray(np.concatenate(strips,axis=1)).save(out/f"{name}.png",optimize=True)
