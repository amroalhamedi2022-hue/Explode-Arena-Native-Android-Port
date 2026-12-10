#!/usr/bin/env python3
"""Register the authored complete brass block to the four matched stock tiles."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, map_coordinates

root=Path(__file__).resolve().parents[1]/"app/src/main/assets"
atlas=Image.open(root/"tiles_arena.png").convert("RGBA")
stock=Image.new("RGBA",(16,16))
for i,tile in enumerate((751,752,766,767)):
    x,y=tile%(atlas.width//8)*8,tile//(atlas.width//8)*8
    stock.paste(atlas.crop((x,y,x+8,y+8)),(i%2*8,i//2*8))
src=np.asarray(stock)
mask=src[:,:,3]>=128
iy,ix=np.where(mask)
paint=Image.open(sys.argv[1]).convert("RGBA")
paint=paint.crop(paint.getchannel("A").point(lambda v: 255 if v>=128 else 0).getbbox())
r=np.asarray(paint.resize((8*(ix.max()-ix.min()+1),8*(iy.max()-iy.min()+1)),Image.Resampling.LANCZOS))
paint=np.asarray(r[:,:,:3][tuple(distance_transform_edt(r[:,:,3]<128,return_distances=False,
                                                        return_indices=True))],dtype=float)
y,x=np.mgrid[:128,:128]
s=distance_transform_edt(mask)-distance_transform_edt(~mask)
alpha=np.clip(.5+map_coordinates(s,[(y+.5)/8-.5,(x+.5)/8-.5],order=1,mode="nearest"),0,1)
alpha[4::8,4::8]=mask
rgb=paint[np.clip(y-iy.min()*8,0,paint.shape[0]-1),np.clip(x-ix.min()*8,0,paint.shape[1]-1)]
for c in range(3):
    channel=rgb[:,:,c]
    stock_mean=src[:,:,c][mask].mean()
    for _ in range(5):
        channel=np.clip(channel+stock_mean-channel[4::8,4::8][mask].mean(),0,255)
    rgb[:,:,c]=channel
arr=np.rint(np.dstack((rgb,alpha*255))).astype("uint8")
arr[arr[:,:,3]==0]=0
Image.fromarray(arr).save(root/"levels/hd/lvl000/brick-faithful.png",optimize=True)
