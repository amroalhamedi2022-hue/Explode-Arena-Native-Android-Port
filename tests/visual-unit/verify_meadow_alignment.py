"""Offline registration check against authentic static courtyard layers (Pillow/NumPy/SciPy)."""
from pathlib import Path
import json
import numpy as np
from scipy import ndimage as nd
from scipy.optimize import linear_sum_assignment
from PIL import Image, ImageOps

ASSETS=Path(__file__).resolve().parents[2]/'app/src/main/assets'
level=json.loads((ASSETS/'levels/lvl003.json').read_text())
size=(level['width'],level['height'])
atlas=Image.open(ASSETS/'tiles_arena.png').convert('RGBA')
columns=atlas.width//8
reference=Image.new('RGBA',size,(0,0,0,255))
for j,layer in enumerate(level['layers']):
    if j in level['brickLayers']:
        continue
    for n,v in enumerate(layer['tiles']):
        if v<0: continue
        k=v&4095
        x,y=k%columns*8,k//columns*8
        tile=atlas.crop((x,y,x+8,y+8))
        if v&0x4000: tile=ImageOps.mirror(tile)
        if v&0x2000: tile=ImageOps.flip(tile)
        reference.alpha_composite(tile,(layer['x']+n%layer['w']*8,layer['y']+n//layer['w']*8))

def centers(image):
    # Interior only: exclude fixed outer walls and ignore destructible layer.
    a=np.asarray(image.convert('RGB').resize(size,Image.Resampling.BOX),dtype=np.int16)[30:147,35:148]
    red,green,blue=a.transpose(2,0,1)
    mask=(blue>red+10)&(green>red+7)&(blue>green-7)
    labels,count=nd.label(mask,np.ones((3,3)))
    index=np.arange(1,count+1)
    areas=nd.sum_labels(mask,labels,index)
    return np.asarray([(x+35,y+30) for (y,x),a in
        zip(nd.center_of_mass(mask,labels,index),areas) if a>=8])

stock=centers(reference)
version=centers(Image.open(ASSETS/'levels/hd/lvl003.png'))
assert len(stock)==len(version)==16
d=np.linalg.norm(stock[:,None]-version[None,:],axis=2)
i,j=linear_sum_assignment(d)
worst,mean=d[i,j].max(),d[i,j].mean()
assert worst<=.65, f'Static blue inlay drift: {worst:.3f} logical px'
print(f'PASS 16 stock-derived fixed inlays: max {worst:.3f}, mean {mean:.3f} logical px')
