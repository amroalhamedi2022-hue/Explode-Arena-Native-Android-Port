"""Reconstruct the original arcade glyph outlines and relief at 4×. Needs pillow, numpy, scipy."""
from pathlib import Path
import json
import numpy as np
from PIL import Image
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"
S = 4
FONT_NAMES = ("menu_0", "menu_1", "menu_1_pink", "menu_1_cyan", "game_0", "game_1")

def field(mask, coords):
    inside, outside = distance_transform_edt(mask), distance_transform_edt(~mask)
    signed = inside - outside - np.where(mask, .5, -.5)
    return map_coordinates(signed, coords, order=3, mode="nearest")

def coverage(field, halfwidth):
    v = np.clip(.5 + field / (2 * halfwidth), 0, 1)
    return v * v * (3 - 2 * v)

def glyph(stock, material, ascii_value, tiny):
    h, w = stock.shape[:2]
    padded = np.pad(stock, ((2, 2), (2, 2), (0, 0))).astype(float)
    # The unused RGB on transparent stock pixels is green: exclude it from tracing.
    opaque = padded[..., 3] >= 128
    if not opaque.any():
        return np.zeros((h*S, w*S, 4), np.uint8)
    colored = opaque & (padded[..., :3].max(axis=-1) > (25 if tiny else 27))
    py, px = np.mgrid[:h*S, :w*S]
    coords = [1.5+(py+.5)/S, 1.5+(px+.5)/S]
    outside = coverage(field(opaque,coords), .24 if tiny else .22)
    depth = np.zeros_like(outside)
    face = np.zeros_like(outside)
    rgb = np.empty((h*S,w*S,3))
    rgb[:] = (8,5,10)  # original near-black shadow, slight warm charcoal tint
    if colored.any():
        depth = field(colored,coords)
        face = coverage(depth, .25)
        face = np.minimum(face, outside)
        nearest = distance_transform_edt(~colored, return_distances=False, return_indices=True)
        role = padded[..., :3][tuple(nearest)]
        # Fresh edge shading on the traced face, not filtered outlines or stretched pixels.
        normal_y, normal_x = np.gradient(gaussian_filter(depth,.6))
        edge = np.exp(-np.maximum(0,depth)/.54)
        light = np.clip(-.50*normal_x+.83*normal_y, -.27, .27)*edge
        neutral_sample = material[(py+ascii_value*29)%material.shape[0],(px+ascii_value*53)%material.shape[1]]
        for i in range(3):
            pigment = map_coordinates(role[...,i],coords,order=1,mode="nearest")
            pigment = pigment*(1+light*(.24 if tiny else .37)+neutral_sample*(.015 if tiny else .075))
            rgb[...,i] = rgb[...,i]*(1-face)+np.clip(pigment,0,255)*face
    # Straight-alpha PNG; only the output coverage is transparent.
    rgb = np.where(outside[...,None]>0,rgb,0)
    return np.concatenate([np.clip(rgb,0,255).astype(np.uint8),
                           np.round(outside*255).astype(np.uint8)[...,None]],axis=-1)

def main():
    # Use the fine painted metal detail from the authored title, not a default noise texture.
    logo = Image.open(ASSETS / "menu/faithful-hd/logo.png").convert("RGB")
    # The crop sits in the center face of the gold letter R, not the stroke or logo border.
    paint = np.asarray(logo.crop((282, 180, 310, 205)).convert("L"),dtype=float)
    detail = paint-gaussian_filter(paint,1.35)
    material = np.clip(detail/18,-1,1)
    folder = ASSETS / "bitmap_text" / "faithful-hd"
    folder.mkdir(exist_ok=True)
    for name in FONT_NAMES:
        stock = np.asarray(Image.open(ASSETS / "bitmap_text" / (name+".png")).convert("RGBA"))
        meta = json.loads((ASSETS / "bitmap_text" / (name+".json")).read_text())
        row_height = max(g["height"] for g in meta["glyphs"])*S+4
        atlas_width=512
        x_dest=y_dest=2
        placements=[]
        for g in meta["glyphs"]:
            w=g["width"]*S
            if x_dest+w+2>atlas_width:
                x_dest=2
                y_dest+=row_height
            placements.append([x_dest,y_dest])
            x_dest+=w+4
        atlas = np.zeros((y_dest+row_height,atlas_width,4),np.uint8)
        for i,g in enumerate(meta["glyphs"]):
            x,y,w,h = (g[key] for key in ("x","y","width","height"))
            if not w or not h:
                continue
            art = glyph(stock[y:y+h,x:x+w],material,32+i,meta["height"]<=10)
            left,top=placements[i]
            atlas[top:top+h*S,left:left+w*S] = art
        Image.fromarray(atlas).save(folder / (name+".png"),optimize=True)
        (folder / (name+".json")).write_text(json.dumps({"density":S,"source":placements},
                                                       separators=(",",":"))+"\n")

if __name__ == "__main__":
    main()
