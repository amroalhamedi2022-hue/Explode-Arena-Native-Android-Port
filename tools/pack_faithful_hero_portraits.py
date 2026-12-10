"""Register newly painted hero portraits on the original menu pose silhouettes."""
from pathlib import Path
import argparse
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt,map_coordinates

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"
NAMES=("worker","girl","fatman","skater")
S=6

def fit(ref,picture):
    stock=np.asarray(ref)[...,3] >= 128
    source=picture.convert("RGBA")
    crop=source.getchannel("A").point(lambda v:255 if v>100 else 0).getbbox()
    if crop is None:
        raise ValueError("Missing painted alpha")
    x,y,x2,y2=ref.getchannel("A").getbbox()
    sw,sh=x2-x,y2-y
    im=np.asarray(source.crop(crop).resize((sw*S,sh*S),Image.Resampling.LANCZOS))
    preview=np.asarray(Image.fromarray(im[...,3]).resize((sw,sh),Image.Resampling.BOX))>=100
    actual=stock[y:y2,x:x2]
    score=np.count_nonzero(preview & actual)/np.count_nonzero(preview | actual)
    if score<.80:
        raise ValueError(f"Pose differs from stock; contour IoU {score:.3f}")
    # Match the drawn silhouette using row-wise seam registration, then reapply the original
    # silhouette. All visible RGB is sampled from the new illustration, never the old pixels.
    dst_foot=np.pad(stock,2)
    d=distance_transform_edt(dst_foot)-distance_transform_edt(~dst_foot)
    d-=np.where(dst_foot,.5,-.5)
    yy,xx=np.mgrid[:ref.height*S,:ref.width*S]
    scaled=map_coordinates(d,[1.5+(yy+.5)/S,1.5+(xx+.5)/S],order=3,mode="nearest")
    a=np.clip(.5+scaled*S/1.25,0,1)
    a=a*a*(3-2*a)
    rgb=np.zeros((ref.height*S,ref.width*S,3),float)
    sf=im[...,3]>=110
    nearest=distance_transform_edt(~sf,return_distances=False,return_indices=True)
    fill=im[tuple(nearest)][...,:3]
    for row in range(sh*S):
        dy=y*S+row
        old=np.flatnonzero(a[dy,x*S:x2*S]>.45)
        gen=np.flatnonzero(sf[row])
        target=np.arange(sw*S)
        if len(old)>1 and len(gen)>1:
            # Use a bounded adjustment only: newly authored features should not be crushed.
            width=(gen[-1]-gen[0])/(old[-1]-old[0])
            if .70<=width<=1.38:
                mapped=gen[0]+(target-old[0])*width
                target=.78*mapped+.22*target
        target=np.clip(target,0,sw*S-1)
        for c in range(3):
            rgb[dy,x*S:x2*S,c]=np.interp(target,np.arange(sw*S),fill[row,:,c])
    # No alpha or spill beyond the original packed logical bounding box.
    a[:y*S]=0;a[y2*S:]=0;a[:,:x*S]=0;a[:,x2*S:]=0
    rgba=np.concatenate([rgb,a[...,None]*255],axis=2).clip(0,255).astype(np.uint8)
    rgba[rgba[...,3]==0,:3]=0
    return Image.fromarray(rgba),score

def main():
    p=argparse.ArgumentParser()
    p.add_argument("paint",nargs=4,help="new worker, girl, fatman and skater illustrations, in that order")
    args=p.parse_args()
    out=ASSETS / "menu" / "hero-hd"
    out.mkdir(exist_ok=True)
    for name,paint in zip(NAMES,args.paint):
        ref=Image.open(ASSETS / "anim" / f"art_{name}_idx.png").convert("RGBA")
        packed,score=fit(ref,Image.open(paint))
        packed.save(out / f"{name}.png",optimize=True)
        print(f"{name}: authored pose mask overlap {score:.3f}; registered {packed.size}")

if __name__=="__main__":
    main()
