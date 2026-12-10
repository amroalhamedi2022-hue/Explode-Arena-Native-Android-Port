"""Pack newly authored menu-only art; preserve logical pose and stock light-energy envelopes."""
from pathlib import Path
import argparse
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, map_coordinates, gaussian_filter

ASSETS=Path(__file__).resolve().parents[1]/"app/src/main/assets"
S=6

def emission(picture):
    a=np.asarray(picture.convert("RGBA"),dtype=np.float32)/255
    return a[...,:3]*a[...,3:4]

def stats(e):
    y,x=np.indices(e.shape[:2])
    weight=e.sum(-1)
    total=weight.sum()
    if total<.1:
        raise ValueError("Blank lighting phase")
    cx=(weight*x).sum()/total
    cy=(weight*y).sum()/total
    radius=np.sqrt((weight*((x-cx)**2+(y-cy)**2)).sum()/total)
    return cx,cy,radius

def encode(e):
    energy=e.clip(0,1)
    a=energy.max(-1,keepdims=True)
    rgb=np.divide(energy,a,out=np.zeros_like(energy),where=a>0)
    return Image.fromarray(np.concatenate((rgb,a),axis=-1).__mul__(255).round().astype("uint8"))

def prepare_spark(source, stock):
    sheet=Image.new("RGBA",(32*8*S,32*S))
    w,h=source.size
    y,x=np.mgrid[:32*S,:32*S]
    border=np.minimum.reduce((x+1,32*S-x,y+1,32*S-y))
    edge=np.clip(border/(S*1.5),0,1)
    for i in range(8):
        c,r=i%4,i//4
        frame=source.crop((round(c*w/4),round(r*h/2),round((c+1)*w/4),round((r+1)*h/2)))
        authored=emission(frame)
        stock_frame=emission(stock.crop((i*32,0,(i+1)*32,32)))
        ox,oy,spread=stats(stock_frame)
        gx,gy,scale=stats(authored)
        ratio=spread*S/scale
        dx=(x-(ox+.5)*S+.5)/ratio+gx
        dy=(y-(oy+.5)*S+.5)/ratio+gy
        colored=np.stack([map_coordinates(authored[...,k],[dy,dx],order=1,mode="constant")
                          for k in range(3)],-1)*edge[...,None]
        # Keep each stock phase's actual additive energy, independent of generated exposure.
        target=stock_frame.sum((0,1))*S*S
        peaks=stock_frame.max((0,1))
        for j in range(24):
            colored[...,:2]=np.minimum(peaks[:2],
                colored[...,:2]*target[:2]/np.maximum(.01,colored[...,:2].sum((0,1))))
        # The original is golden at its hottest point, not white. Constrain the blue
        # ceiling in the core and redistribute its remaining energy through the halo.
        core=stock_frame.reshape((-1,3))[stock_frame.sum(2).argmax()]
        red_hot=np.clip((colored[...,0]-.36)/.62,0,1)
        blue_cap=peaks[2]+(core[2]-peaks[2])*(red_hot*red_hot*(3-2*red_hot))
        for j in range(30):
            colored[...,2]=np.minimum(blue_cap,
                colored[...,2]*target[2]/max(.01,colored[...,2].sum()))
        sheet.paste(encode(colored),(i*32*S,0))
    return sheet

def prepare_bomb(source,stock):
    crop=source.getchannel("A").point(lambda a:255 if a>96 else 0).getbbox()
    if not crop:
        raise ValueError("Missing transparent prop")
    out=Image.new("RGBA",(40*2*S,40*S))
    y,x=np.mgrid[:40*S,:40*S]
    for i in range(2):
        ref=stock.crop((i*40,0,(i+1)*40,40))
        a=np.asarray(ref)[...,3]>=128
        bx,by,bR,bB=ref.getchannel("A").getbbox()
        paint=Image.new("RGBA",(40*S,40*S))
        paint.paste(source.crop(crop).resize(((bR-bx)*S,(bB-by)*S),Image.Resampling.LANCZOS),(bx*S,by*S))
        im=np.asarray(paint)
        ink=im[...,3]>=96
        if not ink.any():
            raise ValueError("Missing authored coverage")
        coords=distance_transform_edt(~ink,return_distances=False,return_indices=True)
        rgb=im[tuple(coords)][...,:3].astype(float)/255
        d=np.pad(a,2)
        sd=distance_transform_edt(d)-distance_transform_edt(~d)-np.where(d,.5,-.5)
        shape=map_coordinates(sd,[1.5+(y+.5)/S,1.5+(x+.5)/S],order=3,mode="nearest")
        alpha=np.clip(.5+shape*S/1.4,0,1)
        alpha=alpha*alpha*(3-2*alpha)
        alpha[:by*S]=0;alpha[bB*S:]=0;alpha[:,:bx*S]=0;alpha[:,bR*S:]=0
        # Preserve the original two reflection states without touching the silhouette or wick path.
        base=np.asarray(stock.crop((0,0,40,40)),dtype=float)[...,:3]/255
        diff=np.asarray(ref,dtype=float)[...,:3]/255-base
        for k in range(3):
            delta=gaussian_filter(diff[...,k],.65)
            delta=map_coordinates(delta,[(y+.5)/S-.5,(x+.5)/S-.5],order=1,mode="nearest")
            rgb[...,k]=np.clip(rgb[...,k]+delta*.86,0,1)
        rgba=np.concatenate([rgb,alpha[...,None]],axis=-1)
        rgba[rgba[...,3]<=0,:3]=0
        out.paste(Image.fromarray((rgba*255).round().astype("uint8")),(i*40*S,0))
    return out

def main():
    p=argparse.ArgumentParser()
    p.add_argument("authored_bomb",type=Path)
    p.add_argument("authored_spark_sheet",type=Path)
    args=p.parse_args()
    out=ASSETS/"menu"/"vfx-hd"
    out.mkdir(exist_ok=True)
    prepare_bomb(Image.open(args.authored_bomb).convert("RGBA"),Image.open(ASSETS/"anim/menu_bomb.png")).save(out/"menu_bomb.png",optimize=True)
    prepare_spark(Image.open(args.authored_spark_sheet),Image.open(ASSETS/"anim/menu_spark.png")).save(out/"menu_spark.png",optimize=True)

if __name__=="__main__":
    main()
