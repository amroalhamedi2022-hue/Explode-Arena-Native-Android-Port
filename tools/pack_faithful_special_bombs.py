#!/usr/bin/env python3
"""Register painted Stage 1 special arcade bomb artwork against the stock atlas."""
import sys
from pathlib import Path
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates, label

ANIM=Path(__file__).resolve().parents[1]/"app/src/main/assets/anim"
ZOOM=8
D=16*ZOOM
Y,X=np.mgrid[:D,:D]
T=[(Y+.5)/ZOOM-.5,(X+.5)/ZOOM-.5]
I,J=Y//ZOOM,X//ZOOM
CENTER=(slice(4,None,8),slice(4,None,8))

def gmask(rgb):
    r,g,b=np.moveaxis(rgb.astype("f"),2,0)
    return (g>35)&(g>r*1.25+10)&(g>b*1.25+10)

def subject(im):
    a=np.asarray(im.convert("RGB"),dtype="f")
    r,g,b=np.moveaxis(a,2,0)
    m=(g>.45*np.minimum(r,b))|((np.maximum(r,b)-g)<28)
    iy,ix=np.where(m)
    a=a[iy.min():iy.max()+1,ix.min():ix.max()+1]
    m=m[iy.min():iy.max()+1,ix.min():ix.max()+1]
    return a,m

def paint_plane(art,mask,h):
    if not (mask.any() and h.any()):
        return np.zeros((D,D,3),dtype="f")
    iy,ix=np.where(mask); y,x=np.where(h)
    clip=art[iy.min():iy.max()+1,ix.min():ix.max()+1]
    inner=mask[iy.min():iy.max()+1,ix.min():ix.max()+1]
    if (~inner).any():
        registered=distance_transform_edt(~inner,return_distances=False,return_indices=True)
        clip=clip[tuple(registered)]
    width=(x.max()-x.min()+1)*ZOOM; height=(y.max()-y.min()+1)*ZOOM
    sheet=np.asarray(Image.fromarray(clip.astype("uint8")).resize((width,height),Image.Resampling.LANCZOS),dtype="f")
    return sheet[np.clip(Y-y.min()*ZOOM,0,height-1),np.clip(X-x.min()*ZOOM,0,width-1)]

def render(frame, art, art_m, shell, shell_m):
    m=frame[:,:,3]>=128
    raw=np.asarray(frame[:,:,:3],dtype="f")
    green=m&gmask(raw)
    labels,n=label(m,structure=np.ones((3,3)))
    sizes=np.bincount(labels[m])
    body=labels==sizes[1:].argmax()+1
    glow=(raw[:,:,0]>=76)&(raw[:,:,1]>=76)&(raw[:,:,2]>=76)
    wick=glow & (np.indices(m.shape)[1]>=9) & body
    details=gmask(art)&art_m
    _,art_x=np.indices(shell_m.shape)
    art_wick=shell_m & (shell.min(axis=2)>=100)&(art_x>shell_m.shape[1]*.63)
    used=body & ~green & ~wick
    subject_map=paint_plane(shell,shell_m&~gmask(shell),body)
    cross=paint_plane(art,details,green)
    wick_art=paint_plane(shell,art_wick,wick)
    wick_art=np.repeat((wick_art @ np.array([.24,.65,.11]))[:,:,None],3,axis=2)
    alpha0=np.asarray(frame[:,:,3],dtype="f")/255.
    sdf=distance_transform_edt(m)-distance_transform_edt(~m)
    a=np.clip(.5+map_coordinates(gaussian_filter(sdf,.36),T,order=1,mode="nearest")*.93,0,1)
    a[CENTER]=alpha0
    nearest=distance_transform_edt(~m,return_distances=False,return_indices=True)
    src=raw[tuple(nearest)]
    rgb=src[I,J].copy()
    # Color boundaries are softly graded inside each existing material, not
    # by blurring the game-scale silhouette or reducing its readable contrast.
    for mask,paint,mix in ((used,subject_map,.86),(green,cross,.78),(wick,wick_art,.62)):
        if not mask.any(): continue
        inside=mask[tuple(nearest)][I,J]
        target=np.stack([map_coordinates(src[:,:,c],T,order=1,mode="nearest") for c in range(3)],axis=2)
        for c in range(3):
            v=paint[:,:,c]*mix+target[:,:,c]*(1-mix)
            desired=raw[:,:,c][mask].mean()
            for _ in range(7):
                v=np.clip(v+desired-v[CENTER][mask].mean(),0,255)
            rgb[:,:,c][inside]=v[inside]
    # Isolated stock motion marks remain short, visible and tightly attached.
    out=np.rint(np.dstack((rgb,a*255))).astype("uint8")
    out[out[:,:,3]==0]=0
    return out

a=Image.open(sys.argv[1]).convert("RGB")
def get(x,y):
    return subject(a.crop((x*a.width//3,y*a.height//2,(x+1)*a.width//3,(y+1)*a.height//2)))
root=ANIM/"hd/arcade01/faithful-special"; root.mkdir(exist_ok=True)
for row,(name,frames) in enumerate((("bomb_cross",3),("bomb_kick",2))):
    data=np.asarray(Image.open(ANIM/f"{name}.png").convert("RGBA"))
    out=[]
    for i in range(frames):
        art,mask=get(i,row)
        shell,shell_m=get(min(i,1),1)
        out.append(render(data[:,i*16:(i+1)*16,:],art,mask,shell,shell_m))
    Image.fromarray(np.concatenate(out,axis=1)).save(root/f"{name}.png",optimize=True)
