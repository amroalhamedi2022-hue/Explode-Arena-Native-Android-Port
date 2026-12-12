"""Map existing authored courtyard pixels back to 16 stock inlay anchors.

This is asset preparation, not an at-runtime transform or a new texture generator.
Usage: python realign_meadow.py original-authored.png aligned.png
Coordinates are logical world pixels; all sampling happens at 4x.
"""
import sys
import numpy as np
from scipy.interpolate import RBFInterpolator
from scipy.ndimage import map_coordinates
from PIL import Image

STOCK = [(87.5,56),(87.5,120),(55,87.5),(119,87.5),(87.5,39.5),
         (39.6,87.5),(135.5,87.5),(87.5,135.5),(55.5,55.5),(119.5,55.5),
         (55.5,119.5),(119.5,119.5),(71.5,71.5),(103.5,71.5),(71.5,103.5),(103.5,103.5)]
DRIFTED = [(89,56.5),(89,121.5),(56.1,89),(121.2,89.1),(89.1,40),
           (40.5,88.5),(138.2,88.3),(89.2,137.2),(56.8,55.6),(121.8,55.8),
           (56.4,121.4),(121.7,121.3),(72.9,72),(105.5,72),(72.9,104.7),(105.4,104.9)]
L,T,R,B=27,30,147,147

def align(source):
    a=np.asarray(source.convert('RGB'))
    assert a.shape==(1280,1568,3)
    edge=[(x,y) for x in np.linspace(L,R,10) for y in (T,B)]
    edge += [(x,y) for x in (L,R) for y in np.linspace(T,B,12)[1:-1]]
    pts=np.asarray(STOCK+edge)
    shifts=np.asarray(DRIFTED+edge)-pts
    field=RBFInterpolator(pts,shifts,kernel='thin_plate_spline',smoothing=0)
    yy,xx=np.mgrid[T*4:B*4,L*4:R*4]
    xy=np.column_stack(((xx.ravel()+.5)/4-.5,(yy.ravel()+.5)/4-.5))
    displacement=field(xy).reshape((*xx.shape,2))
    blend=np.minimum.reduce([(xx-L*4)/10,(R*4-1-xx)/10,(yy-T*4)/10,(B*4-1-yy)/10, np.ones(xx.shape)])
    coords=[yy+4*displacement[...,1]*blend,xx+4*displacement[...,0]*blend]
    out=a.copy()
    out[T*4:B*4,L*4:R*4]=np.stack([map_coordinates(a[...,i],coords,order=1,mode='nearest') for i in range(3)],axis=-1)
    return Image.fromarray(out)

if __name__=='__main__':
    align(Image.open(sys.argv[1])).save(sys.argv[2],optimize=True)
