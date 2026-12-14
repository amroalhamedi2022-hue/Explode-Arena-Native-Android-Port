"""Check the asset contracts consumed by Level.load, TileSet.draw, and Anim.draw."""
import hashlib
import json
import struct
import wave
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets"


def png_size(path):
    with path.open("rb") as stream:
        header = stream.read(24)
    if len(header) != 24 or header[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR":
        raise ValueError(f"{path.name}: invalid PNG header")
    return struct.unpack(">II", header[16:24])


def require(condition, message):
    if not condition:
        raise ValueError(message)


def check_levels():
    levels = ASSETS / "levels"
    files = sorted(levels.glob("*.json"))
    require([p.name for p in files] == [f"lvl{i:03}.json" for i in range(41)],
            "Expected all 41 original level IDs")
    tile_width, tile_height = png_size(ASSETS / "tiles_arena.png")
    require(tile_width >= 8 and tile_height >= 8 and tile_width % 8 == tile_height % 8 == 0,
            "Arena atlas must be an 8-pixel tile grid")
    tile_count = (tile_width // 8) * (tile_height // 8)
    for i, path in enumerate(files):
        data = json.loads(path.read_text())
        w, h = data["gridW"], data["gridH"]
        grid, layers = data["grid"], data["layers"]
        require(w > 0 and h > 0 and len(grid) == w*h and set(grid) <= {0, 1, 2},
                f"{path.name}: invalid collision grid")
        bricks = data["brickLayers"]
        require(len(set(bricks)) == len(bricks) and all(0 <= b < len(layers) for b in bricks),
                f"{path.name}: invalid destructible layer index")
        for j, layer in enumerate(layers):
            require(layer["w"] >= 0 and layer["h"] >= 0
                    and len(layer["tiles"]) == layer["w"]*layer["h"],
                    f"{path.name}: layer {j} tile count")
            require(all(v == -1 or (v >= 0 and (v & 0xFFF) < tile_count)
                        for v in layer["tiles"]), f"{path.name}: layer {j} atlas index")
        spawns = [(o["x"]//16, o["y"]//16) for o in data["objects"] if o["kind"] == 63]
        expected = 1 if i < 18 else 2 if i in (20, 38) else 4
        require(len(spawns) == len(set(spawns)) == expected, f"{path.name}: spawn count")
        require(all(0 <= x < w and 0 <= y < h and grid[y*w+x] == 0 for x,y in spawns),
                f"{path.name}: spawn is not on a free cell")
    print(f"PASS {len(files)} levels: layers, atlas, collision grids, and spawns")

    # Full-screen static artwork is optional, but no unregistered/misaligned map ships.
    hd = levels / "hd"
    if hd.exists():
        assets = set(hd.iterdir())
        for candidate in hd.glob("lvl*.png"):
            original = levels / f"{candidate.stem}.json"
            binding = candidate.with_suffix(".sha256")
            require(original.is_file() and binding.is_file(), f"{candidate.name}: no map binding")
            assets.difference_update((candidate, binding))
            raw = original.read_bytes()
            require(binding.read_text().removesuffix("\n") == hashlib.sha256(raw).hexdigest(),
                    f"{candidate.name}: stale map binding")
            geometry = json.loads(raw)
            pw, ph = png_size(candidate)
            w, h = geometry["width"], geometry["height"]
            require(any((pw, ph) == (w*d, h*d) for d in (2, 3, 4, 6, 8)) and
                    max(pw, ph) <= 4096 and pw * ph * 4 <= 32 * 1024 * 1024,
                    f"{candidate.name}: invalid map raster dimensions")
            with candidate.open("rb") as image:
                require(image.read(26)[25:26] == bytes([2]), f"{candidate.name}: expected opaque RGB PNG")
        stage01 = hd / "lvl000"
        if stage01.is_dir():
            check_stage01_bricks(stage01)
            assets.remove(stage01)
        stage02 = hd / "lvl001"
        if stage02.is_dir():
            check_stage02_bricks(stage02)
            assets.remove(stage02)
        stage04 = hd / "lvl003"
        if stage04.is_dir():
            check_stage04_materials(stage04)
            assets.remove(stage04)
        stage06 = hd / "lvl005"
        if stage06.is_dir():
            check_stage06_shard(stage06)
            assets.remove(stage06)
        stage11 = hd / "lvl010"
        if stage11.is_dir():
            check_stage11_steel(stage11)
            assets.remove(stage11)
        stage13 = hd / "lvl012"
        if stage13.is_dir():
            check_stage13_materials(stage13)
            assets.remove(stage13)
        require(not assets, f"Unregistered HD maps: {sorted(p.name for p in assets)}")



def check_stage02_bricks(folder):
    path = folder / "brick-faithful.png"
    require(set(folder.iterdir()) == {path}, "Unregistered Stage 2 brick art")
    raw = (ASSETS / "levels/lvl001.json").read_bytes()
    kernel = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE02_SHA = "{hashlib.sha256(raw).hexdigest()}"' in kernel, "Stale Stage 2 sprite binding")
    level = json.loads(raw)
    require(level["brickLayers"] == [4], "Stage 2 destructible layer moved")
    layer = level["layers"][4]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 2 destructible layer offset changed")
    matched = set()
    for cell, value in enumerate(level["grid"]):
        x, y = cell % level["gridW"], cell // level["gridW"]
        signature = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx]
                          for dy in (0, 1) for dx in (0, 1))
        if signature == (751, 752, 766, 767):
            matched.add(cell)
        require((cell in matched) == (value == 2), "Stage 2 brick mask diverges from the original tile identity")
    require(len(matched) == 65, "Stage 2 brick coverage changed")
    require(png_size(path) == (128, 128), "Stage 2 brick must be 8×")
    alpha = [a for row in png_rgba_rows(path) for a in row[3::4]]
    require(4500 < sum(a >= 128 for a in alpha) < 6500, "Stage 2 silhouette outside the stock footprint budget")
    print("PASS Stage 2 Ultra Texture: 65 registered breakables, exact matching source map")


def check_stage03_bricks():
    raw = (ASSETS / "levels/lvl002.json").read_bytes()
    d = json.loads(raw)
    source = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE03_SHA = "{hashlib.sha256(raw).hexdigest()}"' in source, "Stale Stage 3 binding")
    require(d["brickLayers"] == [3], "Unexpected Stage 3 brick layer")
    l = d["layers"][3]
    require((l["x"], l["y"]) == (0,0), "Unexpected Stage 3 brick origin")
    rows = 0
    for i, value in enumerate(d["grid"]):
        x, y = i % d["gridW"], i // d["gridW"]
        ids = tuple(l["tiles"][(2*y+dy)*l["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        exact = ids == (751,752,766,767)
        require(exact == (value == 2), "Stage 3 brick mask deviates from original")
        rows += exact
    require(rows == 188, "Registered Stage 3 breakable count")
    print("PASS Stage 3 Ultra Texture: 188 independently pinned shared breakables")


def check_stage04_materials(folder):
    raw = (ASSETS / "levels/lvl003.json").read_bytes()
    d = json.loads(raw)
    source = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE04_SHA = "{hashlib.sha256(raw).hexdigest()}"' in source, "Stale Stage 4 binding")
    require(d["brickLayers"] == [6], "Unexpected Stage 4 breakable layer")
    l = d["layers"][6]
    require((l["x"],l["y"]) == (0,0), "Unexpected Stage 4 breakable layer origin")
    signatures = {(219,220,229,230): "sunstone", (558,559,574,575): "fieldstone"}
    count = {k: 0 for k in signatures.values()}
    for i, cell in enumerate(d["grid"]):
        x,y = i % d["gridW"], i // d["gridW"]
        sig = tuple(l["tiles"][(2*y+dy)*l["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((sig in signatures) == (cell == 2), "Stage 4 source material mask mismatch")
        if sig in signatures:
            count[signatures[sig]] += 1
    require(count == {"sunstone":32,"fieldstone":28}, "Unexpected Stage 4 material counts")
    require({p.stem for p in folder.glob("*.png")} == set(count) | {"fieldstone-weathered", "foot-dust", "sunstone-clean", "ground-foreground"}, "Unexpected Stage 4 art family")
    for k in (*count, "fieldstone-weathered", "sunstone-clean"):
        p = folder / f"{k}.png"
        edge = 256 if k == "fieldstone-weathered" else 128
        require(png_size(p) == (edge,edge), f"Stage 4 {k} resolution")
        a = [v for row in png_rgba_rows(p) for v in row[3::4]]
        require(3000 < sum(v >= 128 for v in a) / (edge / 128)**2 < 13900, f"Stage 4 {k} lacks stock-style transparency")
        if k == "fieldstone-weathered":
            visible = [i for i, alpha in enumerate(a) if alpha >= 128]
            xs = [i % edge for i in visible]
            ys = [i // edge for i in visible]
            require((min(xs), min(ys), max(xs)+1, max(ys)+1) == (32,32,224,240),
                    "Fieldstone footprint moved from logical bounds (2,2)-(14,15)")
    require('fieldstone-weathered.png", fieldstone.tiles' in source,
            "Weathered fieldstone must preserve the exact registered source IDs")
    dust = folder / "foot-dust.png"
    require(png_size(dust) == (96,64), "Stage 4 foot dust must be 8x of 12x8")
    rows = [row[3::4] for row in png_rgba_rows(dust)]
    a = [v for row in rows for v in row]
    require(not any([*rows[0], *rows[-1], *(row[0] for row in rows), *(row[-1] for row in rows)]),
            "Foot dust must have fully transparent outer padding")
    require(200 < sum(v >= 24 for v in a) < 2100, "Foot dust is empty or no longer a localized soft sprite")
    require('sunstone-clean.png", sunstone.tiles' in source,
            "Clean blue stone must preserve original 219/220/229/230")
    grass = folder / "ground-foreground.png"
    require(png_size(grass) == (128,128), "Ground foreground atlas requires bounded 8x cell")
    bands = [row[3::4] for row in png_rgba_rows(grass)]
    require(not any([*bands[0], *bands[-1], *(r[0] for r in bands), *(r[-1] for r in bands)]),
            "Foreground grass must have zero alpha outer padding")
    require(sum(x >= 60 for r in bands for x in r) > 500, "Foreground grass must have visible blades")
    print("PASS Stage 4 clean blue stone, weathered fieldstone, bounded grass and dust")



def check_stage05_shared_art():
    raw = (ASSETS / "levels/lvl004.json").read_bytes()
    d = json.loads(raw)
    source = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE05_SHA = "{hashlib.sha256(raw).hexdigest()}"' in source, "Stale Stage 5 map binding")
    require(d["brickLayers"] == [3], "Unexpected Stage 5 breakable layer")
    layer = d["layers"][3]
    require((layer["x"], layer["y"]) == (0, 0), "Unexpected Stage 5 layer origin")
    n = 0
    for i, cell in enumerate(d["grid"]):
        x, y = i % d["gridW"], i // d["gridW"]
        sig = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        shared = sig == (219,220,229,230)
        require(shared == (cell == 2), "Stage 5 sunstone does not match its original cell")
        n += shared
    require(n == 100, "Stage 5 sunstone coverage")
    a = ASSETS / "anim"
    meta = json.loads((a / "meta.json").read_text())
    require(not any((a/f"{name}.png").is_file() for name in ("enemy_10", "enemy_11")) and
            (a/"beetle.png").is_file() and meta["enemy_11"] == meta["enemy_10"] == meta["beetle"],
            "Stage 5 beetle no longer shares the Stage 4 stock atlas and pivot")
    print("PASS Stage 5: 100 exact sunstone cells and stock-shared 16-frame beetle")



def check_stage06_shard(folder):
    raw = (ASSETS / "levels/lvl005.json").read_bytes()
    d = json.loads(raw)
    source = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE06_SHA = "{hashlib.sha256(raw).hexdigest()}"' in source, "Stale Stage 6 map binding")
    require(d["brickLayers"] == [3], "Stage 6 dynamic layer moved")
    layer = d["layers"][3]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 6 dynamic layer origin moved")
    ids = (103, 104, 113, 114)
    matched = 0
    for i, cell in enumerate(d["grid"]):
        x, y = i % d["gridW"], i // d["gridW"]
        sig = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((sig == ids) == (cell == 2), "Stage 6 shard mask no longer matches map")
        matched += sig == ids
    require(matched == 34, "Stage 6 shard count")
    sprite = folder / "slate-shard.png"
    require(set(folder.iterdir()) == {sprite} and png_size(sprite) == (128,128),
            "Stage 6 shard must be registered at 8×")
    tile_path = ASSETS / "tiles_arena.png"
    tiles, authored = png_rgba_rows(tile_path), png_rgba_rows(sprite)
    cols = png_size(tile_path)[0] // 8
    union, overlap = 0, 0
    for y in range(16):
        for x in range(16):
            i = ids[2*(y//8) + x//8]
            old = tiles[(i//cols)*8+y%8][((i%cols)*8+x%8)*4+3] > 128
            new = authored[y*8+4][(x*8+4)*4+3] > 128
            union += old or new
            overlap += old and new
    require(union and overlap / union >= .75, "Stage 6 shard footprint drift")
    print("PASS Stage 6: 34 original dynamic cells and registered 8× slate shard")



def check_stage07_shared_art():
    raw = (ASSETS / "levels/lvl006.json").read_bytes()
    level = json.loads(raw)
    source = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE07_SHA = "{hashlib.sha256(raw).hexdigest()}"' in source, "Stale Stage 7 map binding")
    require(level["brickLayers"] == [6], "Orchard breakable layer moved")
    layer = level["layers"][6]
    require((layer["x"], layer["y"]) == (0, 0), "Orchard breakable layer origin moved")
    count = 0
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        matches = ids == (558,559,574,575)
        require(matches == (cell == 2), "Orchard fieldstone mask differs from stock")
        count += matches
    require(count == 14, "Orchard fieldstone count")
    population = [(o.get("enemyType"), o.get("enemyVariant")) for o in level["objects"] if o["kind"] == 66]
    require(population == [(5, 1), (5, 1)], "Orchard worm source variant changed")
    print("PASS Stage 7: 14 exact fieldstone cells and original shared worm variant")



def check_stage08_shared_art():
    raw = (ASSETS / "levels/lvl007.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE08_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 8 map binding")
    require(level["brickLayers"] == [4], "Keep dynamic layer moved")
    layer = level["layers"][4]
    require((layer["x"], layer["y"]) == (0, 0), "Keep dynamic layer origin moved")
    count = 0
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        exact = ids == (558,559,574,575)
        require(exact == (cell == 2), "Keep fieldstone footprint differs from stock")
        count += exact
    require(count == 37, "Keep fieldstone count")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted(o["key"] for o in level["objects"] if o["kind"] == 69)
    require(keys == [1,2,2] and doors == [1,2,2,3], "Original Stage 8 key/door identities changed")
    a = ASSETS / "anim"
    meta = json.loads((a / "meta.json").read_text())
    require(not any((a/f"{name}.png").is_file() for name in ("enemy_6","enemy_7")) and
            (a/"alien.png").is_file() and meta["enemy_6"] == meta["enemy_7"] == meta["alien"],
            "Stage 8 enemy no longer shares stock alien geometry")
    print("PASS Stage 8: 37 exact fieldstones, original gate IDs and shared alien geometry")



def check_stage09_shared_art():
    raw = (ASSETS / "levels/lvl008.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE09_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 9 binding")
    require(level["brickLayers"] == [1], "Stage 9 dynamic layer moved")
    layer = level["layers"][1]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 9 layer origin moved")
    signatures = {(558,559,574,575): 0, (103,104,113,114): 0}
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((ids in signatures) == (cell == 2), "Stage 9 breakable mask differs from stock")
        if ids in signatures:
            signatures[ids] += 1
    require(signatures == {(558,559,574,575): 23, (103,104,113,114): 6}, "Stage 9 material counts")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted(o["key"] for o in level["objects"] if o["kind"] == 69)
    require(keys == [1,2] and doors == [1,2,3], "Original Stage 9 key/door identities changed")
    print("PASS Stage 9: 23 fieldstones, six slate shards and original gate IDs")



def check_stage10_shared_art():
    raw = (ASSETS / "levels/lvl009.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE10_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 10 binding")
    require(level["brickLayers"] == [2], "Stage 10 dynamic layer moved")
    layer = level["layers"][2]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 10 layer origin moved")
    count = 0
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        exact = ids == (558,559,574,575)
        require(exact == (cell == 2), "Stage 10 fieldstone footprint differs from stock")
        count += exact
    require(count == 150, "Stage 10 fieldstone count")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted(o["key"] for o in level["objects"] if o["kind"] == 69)
    require(keys == doors == [1,2,3], "Original Stage 10 key/door identities changed")
    print("PASS Stage 10: 150 registered fieldstones and three original gate IDs")


def check_stage11_steel(folder):
    raw = (ASSETS / "levels/lvl010.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE11_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 11 binding")
    require(level["brickLayers"] == [4], "Stage 11 dynamic layer moved")
    layer = level["layers"][4]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 11 layer origin moved")
    steel = (1056, 1057, 1066, 1067)
    fieldstone = (558, 559, 574, 575)
    counts = {steel: 0, fieldstone: 0}
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((ids in counts) == (cell == 2), "Stage 11 breakable mask differs from stock")
        if ids in counts:
            counts[ids] += 1
    require(counts == {steel: 13, fieldstone: 8}, "Stage 11 original material counts")
    sprite = folder / "steel-diamond.png"
    require(set(folder.iterdir()) == {sprite} and png_size(sprite) == (128,128), "Stage 11 8× steel sprite")
    tile_path = ASSETS / "tiles_arena.png"
    tiles, authored = png_rgba_rows(tile_path), png_rgba_rows(sprite)
    cols = png_size(tile_path)[0] // 8
    intersection, union = 0, 0
    for y in range(16):
        for x in range(16):
            idx = steel[2*(y//8) + x//8]
            old = tiles[(idx//cols)*8+y%8][((idx%cols)*8+x%8)*4+3] > 128
            new = authored[y*8+4][(x*8+4)*4+3] > 128
            intersection += old and new
            union += old or new
    require(union and intersection / union >= .75, "Stage 11 steel footprint drift")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted((o["key"], o["exit"]) for o in level["objects"] if o["kind"] == 69)
    require(keys == [1,3] and doors == [(1,0),(1,0),(3,1)], "Stage 11 key/door contract")
    print("PASS Stage 11: 13 steel diamonds, eight fieldstones and original exits")


def check_stage12_steel():
    raw = (ASSETS / "levels/lvl011.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE12_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 12 binding")
    require(level["brickLayers"] == [4], "Stage 12 dynamic layer moved")
    layer = level["layers"][4]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 12 layer origin moved")
    steel = (1056, 1057, 1066, 1067)
    count = 0
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        ids = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((ids == steel) == (cell == 2), "Stage 12 steel mask differs from stock")
        count += ids == steel
    require(count == 42, "Stage 12 steel count")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted((o["key"], o["exit"]) for o in level["objects"] if o["kind"] == 69)
    require(keys == [1,2] and doors == [(1,0),(2,1)], "Stage 12 key/door contract")
    print("PASS Stage 12: 42 verified steel diamond cells and unchanged gate contract")


def check_stage13_materials(folder):
    raw = (ASSETS / "levels/lvl012.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE13_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 13 binding")
    require(level["brickLayers"] == [1], "Stage 13 dynamic layer moved")
    layer = level["layers"][1]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 13 layer origin moved")
    teal = (944, 945, 954, 955)
    steel = (1056, 1057, 1066, 1067)
    counts = {teal: 0, steel: 0}
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        sig = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        require((sig in counts) == (cell == 2), "Stage 13 material mask differs from stock")
        if sig in counts:
            counts[sig] += 1
    require(counts == {teal: 33, steel: 43}, "Stage 13 original material counts")
    sprite = folder / "teal-cluster.png"
    require(set(folder.iterdir()) == {sprite} and png_size(sprite) == (128,128), "Stage 13 8× teal sprite")
    tile_path = ASSETS / "tiles_arena.png"
    atlas, painted = png_rgba_rows(tile_path), png_rgba_rows(sprite)
    cols = png_size(tile_path)[0] // 8
    intersection, union = 0, 0
    for y in range(16):
        for x in range(16):
            idx = teal[2*(y//8) + x//8]
            old = atlas[(idx//cols)*8+y%8][((idx%cols)*8+x%8)*4+3] > 128
            new = painted[y*8+4][(x*8+4)*4+3] > 128
            intersection += old and new
            union += old or new
    require(union and intersection / union >= .75, "Stage 13 teal footprint drift")
    keys = sorted(o["key"] for o in level["objects"] if o["kind"] == 68)
    doors = sorted((o["key"], o["exit"]) for o in level["objects"] if o["kind"] == 69)
    require(keys == [1,2,2,3] and doors == [(1,0),(2,0),(2,1),(3,0)], "Stage 13 gate contract")
    print("PASS Stage 13: 43 steel diamonds, 33 matte teal clusters and unchanged gates")


def check_foundry():
    levels = ASSETS / "levels"
    for index in range(18):
        base = f"lvl{index:03d}"
        path = levels / "hd" / f"{base}.png"
        require(path.is_file(), f"Missing adventure backdrop {base}")
        if index < 14:
            continue
        data = json.loads((levels / f"{base}.json").read_bytes())
        require(png_size(path) == (data["width"]*6, data["height"]*6), "Foundry density")
        layer = data["layers"][1]
        for gate in (o for o in data["objects"] if o["kind"] == 69):
            x, y = gate["x"]//16, gate["y"]//16
            require(data["grid"][y*data["gridW"]+x] != 1 and
                    layer["tiles"][2*y*layer["w"]+2*x] < 0, f"Static gate obstruction {base} {x},{y}")
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    for name in ("alien_big", "enemy_8"):
        require(tuple(meta[name][k] for k in ("w","h","frames","ax","ay")) == (32,36,32,16,18),
                "Large runner contract changed")
    sheet = anim / "hd/arcade15/enemy_8-variant3.png"
    require(png_size(sheet) == (4096,144), "Large runner atlas density")
    old, new = png_rgba_rows(anim / "alien_big.png"), png_rgba_rows(sheet)
    poses = set()
    for frame in range(32):
        start = frame * 128 * 4
        pose = b"".join(row[start:start+512] for row in new)
        poses.add(hashlib.sha256(pose).digest())
        require(not any(row[start+3] or row[start+511] for row in new), "Runner touches adjacent frame")
        def body(rows, d):
            return {(x,y) for y in range(36) for x in range(32)
                    if rows[y*d+d//2][((frame*32+x)*d+d//2)*4+3] > 128}
        a, b = body(old,1), body(new,4)
        for axis in (0,1):
            def center(points):
                return sum(p[axis] for p in points) / len(points)
            require(abs(center(a)-center(b)) <= 2, f"Runner centroid drift {frame}")
        require(len(a & b) > len(a | b)*.55, f"Runner silhouette misplaced {frame}")
    require(len(poses) == 32, "Repeated poses in runner cycle")
    print("PASS 18 adventure backdrops, 4 foundry registrations and 32 distinct large runner poses")


def check_final_arcade_stones():
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    for index, count in enumerate((51, 58, 90, 42), start=14):
        raw = (ASSETS / f"levels/lvl{index:03}.json").read_bytes()
        level = json.loads(raw)
        require(f'STAGE{index+1}_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code,
                f"Stage {index+1} fingerprint changed")
        layer = level["layers"][3]
        require(level["brickLayers"] == [3] and (layer["x"], layer["y"]) == (0, 0),
                f"Stage {index+1} dynamic layer moved")
        require(level["grid"].count(2) == count, f"Stage {index+1} stone count changed")
        for i, cell in enumerate(level["grid"]):
            y, x = divmod(i, level["gridW"])
            signature = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx]
                              for dy in (0, 1) for dx in (0, 1))
            require((signature == (751, 752, 766, 767)) == (cell == 2),
                    f"Stage {index+1} stone mask mismatch at {x},{y}")
    print("PASS stages 15-18: 241 shared stones match the original collision cells")


def check_stage14_steel():
    raw = (ASSETS / "levels/lvl013.json").read_bytes()
    level = json.loads(raw)
    code = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE14_SHA = "{hashlib.sha256(raw).hexdigest()}"' in code, "Stale Stage 14 map binding")
    require(level["brickLayers"] == [2], "Stage 14 dynamic layer moved")
    layer = level["layers"][2]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 14 layer origin moved")
    amount = 0
    for i, cell in enumerate(level["grid"]):
        x, y = i % level["gridW"], i // level["gridW"]
        sig = tuple(layer["tiles"][(2*y+dy)*layer["w"]+2*x+dx] for dy in (0,1) for dx in (0,1))
        match = sig == (1056,1057,1066,1067)
        require(match == (cell == 2), "Stage 14 original steel mask drift")
        amount += match
    require(amount == 40, "Stage 14 steel count")
    require(sorted(o["key"] for o in level["objects"] if o["kind"] == 68) == [1,2,3] and
            sorted((o["key"],o["exit"]) for o in level["objects"] if o["kind"] == 69) == [(1,0),(2,0),(3,1)],
            "Stage 14 gate identities changed")
    print("PASS Stage 14: 40 registered steel cells and three original keyed gates")


def check_stage01_bricks(folder):
    path = folder / "brick-0751-0752-0766-0767.png"
    faithful = folder / "brick-faithful.png"
    require(set(folder.iterdir()) == {path, faithful}, "Unregistered stage 1 brick art")
    raw = (ASSETS / "levels/lvl000.json").read_bytes()
    kernel = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    require(f'STAGE_SHA = "{hashlib.sha256(raw).hexdigest()}"' in kernel,
            "Stage 1 brick art was pinned to a different map")
    data = json.loads(raw)
    require(data["brickLayers"] == [6], "Stage 1 destructible layer moved")
    layer = data["layers"][6]
    require((layer["x"], layer["y"]) == (0, 0), "Stage 1 destructible layer offset changed")
    replaced, expected = set(), set()
    for i, cell in enumerate(data["grid"]):
        cx, cy = i % data["gridW"], i // data["gridW"]
        tiles = tuple(layer["tiles"][(2*cy+dy)*layer["w"] + 2*cx+dx]
                      for dy in (0, 1) for dx in (0, 1))
        if tiles == (751, 752, 766, 767):
            replaced.add((cx, cy))
        if cell == 2:
            expected.add((cx, cy))
    require(replaced == expected and len(replaced) == 42,
            "HD sprite would paint a wrong cell or miss an original breakable block")
    require(png_size(path) == (128, 128), "HD brick must be 8× a 16 px cell")
    with path.open("rb") as image:
        require(image.read(26)[25:26] == bytes([6]), "HD brick must be RGBA")
    require(png_size(faithful) == (128,128), "Faithful brick must remain 8× the original cell")
    art = png_rgba_rows(faithful)
    with (ASSETS / "tiles_arena.png").open("rb") as f:
        f.seek(24)
        rgba = f.read(5) == bytes([8,6,0,0,0])
    require(rgba, "Expected stock tile atlas RGBA8")
    atlas = png_rgba_rows(ASSETS/"tiles_arena.png")
    cols = png_size(ASSETS/"tiles_arena.png")[0]//8
    ids=(751,752,766,767)
    brass = []
    for y in range(16):
        for x in range(16):
            tile=ids[y//8*2+x//8]
            source=atlas[tile//cols*8+y%8]
            at=4*(tile%cols*8+x%8)
            new=art[y*8+4]
            bt=4*(x*8+4)
            old_opaque=source[at+3]>=128
            require(old_opaque==(new[bt+3]>=128), "Faithful brick silhouette drift")
            if old_opaque and source[at] > 120 and source[at] - source[at+2] > 25:
                brass.append(tuple(new[bt:bt+3]))
    require(len(brass) == 52, "Stock brick brass-face mask changed")
    r, g, b = (sum(channel)/len(brass) for channel in zip(*brass))
    require(140 <= r <= 188 and 100 <= g <= 150 and r-g >= 22 and g-b >= 35,
            "Faithful brick lost muted yellow-brass material")
    require(sum(max(pixel) >= 230 for pixel in brass) <= 8,
            "Faithful brick has excessive highlight clipping")
    center = art[7*8+4][(8*8+4)*4:][:3]
    require(center[2] > center[1] > center[0], "Faithful brick lost its slate-blue inset")
    print("PASS stage 1 brick sprite: 42 exact mapped cells, stock silhouette, matte brass and slate inset")


def check_stage01_doors(anim, arcade, meta):
    group = arcade / "faithful-doors"
    require({p.name for p in group.iterdir()} == {"door_h.png", "door_v.png"},
            "Stage 1 gate orientation pack incomplete")
    level = json.loads((ASSETS / "levels/lvl000.json").read_text())
    expected = {(13, 0, 3, 1), (8, 10, 1, 0)}
    gates = {(g["x"]//16, g["y"]//16, g["key"], g["exit"])
             for g in level["objects"] if g["kind"] == 69}
    require(gates == expected and all(
        level["grid"][cy*level["gridW"]+cx-1] == 1 and
        level["grid"][cy*level["gridW"]+cx+1] == 1
        for cx, cy, _, _ in gates), "Stage 1 gate identities or orientation changed")
    for name, pins in (("door_h", ((2,15), (21,15))), ("door_v", ((6,2), (6,21)))):
        stock, hd = anim / f"{name}.png", group / f"{name}.png"
        require(tuple(meta[name][k] for k in ("w", "h", "frames", "ax", "ay")) == (24,24,3,12,12),
                f"{name}: stock dimensions, frames or pivot changed")
        require(png_size(hd) == (576,192), f"{name}: not three 8× RGBA poses")
        stock_rows, hd_rows = png_rgba_rows(stock), png_rgba_rows(hd)
        seen = set()
        for frame in range(3):
            filled = covered = 0
            silhouette = []
            for y in range(24):
                for x in range(24):
                    a = 4*(frame*24+x); b = 4*(frame*192+x*8+4)
                    old, new = stock_rows[y][a:a+4], hd_rows[y*8+4][b:b+4]
                    require(new[3] < 128 or old[3] >= 128, f"{name}: opaque pose escaped stock envelope")
                    silhouette.append(new[3] >= 128)
                    rgb = old[:3]
                    if old[3] >= 128 and (max(rgb)-min(rgb) >= 8 or sum(rgb) >= 56*3):
                        filled += 1
                        covered += new[3] >= 128
            require(filled and covered/filled >= .88, f"{name}: authoring lost a large part of the gate")
            require(all(hd_rows[y*8+4][4*(frame*192+x*8+4)+3] >= 225 for x,y in pins),
                    f"{name}: misplaced hinge in frame {frame}")
            seen.add(tuple(silhouette))
        require(len(seen) == 3, f"{name}: gate no longer has three distinct poses")
    print("PASS 2 keyed Stage 1 gates; 6 authored poses stay inside stock bounds with locked hinges")


def check_animation_strips():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    required = {"worm", "alien", "alien_big", "beetle", "bomb", "flag", "base_a", "base_b"}
    present = set()
    files = sorted(anim.glob("*.png"))
    for path in files:
        stem = path.stem.removesuffix("_idx")
        require(stem in meta, f"{path.name}: missing animation metadata")
        frame = meta[stem]
        w, h, count = (frame[k] for k in ("w", "h", "frames"))
        require(w > 0 and h > 0 and count > 0 and 0 <= frame["ax"] <= w and 0 <= frame["ay"] <= h,
                f"{path.name}: invalid frame size, count, or anchor")
        require(png_size(path) == (w*count, h), f"{path.name}: dimensions differ from metadata")
        present.add(stem)
    require(required <= present, f"Missing runtime animation strips: {sorted(required - present)}")
    original = json.loads((ROOT / "docs" / "ctf_original_assets.json").read_text())
    require(meta["ctf_reappear"] == original["ctf_reappear"]["dimensions"]
            and original["ctf_reappear"]["raw_atlas_index"] == 3, "Original atlas 3 geometry changed")
    records = json.loads((ROOT / "docs" / "character_original_sequences.json").read_text())["records"]
    state = next(record for record in records if record["id"] == 8)["states"][8]
    require(state["animation"] == 3 and [c for c in state["commands"] if c[3] == 1] == [[0, 8, 1, 1]],
            "Arcade type 8 original death frame order changed")
    bomb = meta["bomb"]
    hd_bomb = anim / "hd" / "bomb.png"
    require(png_size(hd_bomb) == (bomb["w"] * bomb["frames"] * 8, bomb["h"] * 8)
            and (bomb["ax"], bomb["ay"]) == (8, 8), "HD bomb geometry or pivot mismatch")
    arcade = anim / "hd" / "arcade01"
    contracts = {"door_h": (24, 24, 3, 12, 12), "door_v": (24, 24, 3, 12, 12),
                 "key": (16, 16, 6, 8, 8)}
    fx = {f"flame_{n}": (16, 16, 14, 8, 8)
          for n in ("center", "h", "v", "right", "left", "up", "down")}
    fx["brick_smoke"] = (32, 32, 20, 16, 16)
    require({p.name for p in arcade.iterdir()} == ({f"{name}.png" for name in contracts | fx} | {"plumes", "worker", "actors", "pickups", "deployed", "faithful-flame", "faithful-worker", "faithful-pickups", "faithful-doors", "faithful-effects", "faithful-special", "faithful-skater", "faithful-girl", "faithful-fatman", "faithful-result"}),
            "Missing or unregistered stage 1 object artwork")
    check_stage01_doors(anim, arcade, meta)
    result = arcade / "faithful-result"
    require({p.name for p in result.iterdir()} == {"trophy.png"}, "Unregistered Stage 1 result artwork")
    require(tuple(meta["trophy"][k] for k in ("w","h","frames","ax","ay")) == (64,80,4,32,40),
            "Stage 1 trophy frame count, canvas or pivot changed")
    stock_trophy = png_rgba_rows(anim / "trophy.png")
    painted_trophy = png_rgba_rows(result / "trophy.png")
    require(png_size(result / "trophy.png") == (2048,640), "Expected 8× result trophy strip")
    def alpha_bounds(rows, left, width):
        points = [(x, y) for y,r in enumerate(rows) for x in range(width) if r[(left+x)*4+3]]
        require(points, "Empty trophy animation frame")
        return (min(x for x,y in points), min(y for x,y in points),
                max(x for x,y in points)+1, max(y for x,y in points)+1)
    for frame in range(4):
        expected = tuple(u * 8 for u in alpha_bounds(stock_trophy, frame*64, 64))
        require(alpha_bounds(painted_trophy, frame*512,512) == expected,
                f"Stage 1 trophy frame {frame}: stock bounds changed")
    print("PASS Stage 1 result trophy: 4 painted frames, exact stock positions and bounds, 8× RGBA")
    for name, contract in (contracts | fx).items():
        w, h, count, ax, ay = contract
        m = meta[name]
        require(tuple(m[k] for k in ("w", "h", "frames", "ax", "ay")) == contract,
                f"{name}: original geometry/anchor changed")
        candidate = arcade / f"{name}.png"
        density = 4 if name in fx else 8
        require(png_size(candidate) == (w*count*density, h*density), f"{name}: incorrect HD strip layout")
        with candidate.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{name}: expected RGBA PNG")
    print("PASS stage 1 artwork: two 8× gates, 8× key and eight 4× effects; original frame contracts")
    hero = arcade / "worker"
    require({p.name for p in hero.iterdir()} == {"worker.png", "original_1.png", "death.png"},
            "Expected complete 6× idle and walk artwork for the default Stage 1 worker")
    for name in ("worker", "original_1"):
        m = meta[name]
        require(tuple(m[k] for k in ("w", "h", "frames", "ax", "ay")) == (16, 24, 32, 8, 12),
                f"{name}: worker art is not bound to the original four directions, frames and pivot")
        path = hero / f"{name}.png"
        require(png_size(path) == (3072, 144), f"{name}: invalid 6× worker dimensions")
        with path.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{name}: expected RGBA PNG")
    print("PASS Stage 1 worker: original 32 idle and 32 walk frames, 6× RGBA, unchanged pivot")
    actors = arcade / "actors"
    require({p.name for p in actors.iterdir()} == {"enemy_4.png"}, "Unregistered Stage 1 creature artwork")
    objects = json.loads((ASSETS / "levels/lvl000.json").read_text())["objects"]
    creatures = [(o["enemyType"], o["enemyVariant"]) for o in objects if o["kind"] == 66]
    require(creatures == [(4, 1)] * 4, "Stage 1 creature roster changed")
    for name, path, contract in (
        ("death", hero / "death.png", (16, 24, 11, 8, 12)),
        ("enemy_4", actors / "enemy_4.png", (16, 16, 32, 8, 8)),
    ):
        m = meta[name]
        require(tuple(m[k] for k in ("w", "h", "frames", "ax", "ay")) == contract,
                f"{name}: original geometry or ordering changed")
        w, h, count, _, _ = contract
        require(png_size(path) == (w*count*6, h*6), f"{name}: invalid HD frame dimensions")
        with path.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{name}: expected RGBA PNG")
    print("PASS Stage 1 creature roster, 32 crawler frames and 11 worker knockout frames")

    pickups = arcade / "pickups"
    skins = {"bonus_bomb": 1, "bonus_fire_normal": 3, "bonus_speed": 4,
             "bonus_life": 4, "bonus_fire": 3, "bomb_cross": 3, "bomb_kick": 2, "bonus_random": 16}
    require({p.name for p in pickups.iterdir()} == {f"{n}.png" for n in skins},
            "Missing or unregistered Stage 1 pickup art")
    decoded = 0
    for name, count in skins.items():
        m = meta[name]
        h = 24 if name == "bonus_random" else 16
        require(tuple(m[k] for k in ("w", "h", "frames", "ax", "ay")) == (16, h, count, 8, h//2),
                f"{name}: original pickup geometry or frame count changed")
        path = pickups / f"{name}.png"
        width, height = png_size(path)
        require((width, height) == (96*count, 6*h), f"{name}: invalid HD pickup dimensions")
        with path.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{name}: expected RGBA PNG")
        decoded += width*height*4
    require(decoded <= 2 * 1024 * 1024, "Stage 1 pickup pack exceeds budget")
    print("PASS 8 Stage 1 pickup strips: 36 frames with original anchors, less than 2 MiB decoded")

    deployed = arcade / "deployed"
    cases = {"bomb_cross": ("bomb_cross", (16, 16, 3, 8, 8)),
             "bomb_kick": ("bomb_kick", (16, 16, 2, 8, 8)),
             "crawler_puff": ("puff", (24, 24, 13, 12, 12))}
    require({p.name for p in deployed.iterdir()} == {f"{name}.png" for name in cases},
            "Missing or unregistered Stage 1 special bomb or crawler puff")
    for name, (asset, contract) in cases.items():
        m = meta[asset]
        require(tuple(m[k] for k in ("w", "h", "frames", "ax", "ay")) == contract,
                f"{name}: original deployed animation frame contract changed")
        w, h, count, _, _ = contract
        path = deployed / f"{name}.png"
        require(png_size(path) == (w*count*6, h*6), f"{name}: invalid 6× dimensions")
        with path.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{name}: expected RGBA PNG")
    print("PASS HD deployed remote and kick bombs, plus the 13-frame crawler puff")

    check_faithful_flame(anim, arcade / "faithful-flame")
    check_faithful_worker(anim, arcade / "faithful-worker")
    check_faithful_effects(anim, arcade / "faithful-effects", meta)
    check_faithful_special_bombs(anim, arcade / "faithful-special", meta)
    print(f"PASS {len(files)} bundled animation strips: dimensions, pivots, and required assets")


def png_rgba_rows(path):
    """Decode the bundled non-interlaced RGBA8 atlases without dependencies."""
    data = path.read_bytes()
    w, h = png_size(path)
    require(data[24:29] == bytes([8, 6, 0, 0, 0]), f"{path.name}: unsupported PNG format")
    off, parts = 8, []
    while off + 12 <= len(data):
        length = int.from_bytes(data[off:off+4], "big")
        name = data[off+4:off+8]
        if name == b"IDAT":
            parts.append(data[off+8:off+8+length])
        off += 12 + length
    raw = zlib.decompress(b"".join(parts))
    stride = 4*w
    require(len(raw) == h*(stride+1), f"{path.name}: invalid raw size")
    old, out = bytearray(stride), []
    for i in range(h):
        k = i*(stride+1)
        filt = raw[k]
        require(filt in (0, 1, 2, 3, 4), f"{path.name}: invalid row filter")
        row = bytearray(raw[k+1:k+1+stride])
        if filt:
            for j in range(stride):
                a = row[j-4] if j >= 4 else 0
                b = old[j]
                c = old[j-4] if j >= 4 else 0
                if filt == 1:
                    correction = a
                elif filt == 2:
                    correction = b
                elif filt == 3:
                    correction = (a+b)//2
                else:
                    p = a+b-c
                    pa, pb, pc = abs(p-a), abs(p-b), abs(p-c)
                    correction = a if pa <= pb and pa <= pc else b if pb <= pc else c
                row[j] = (row[j]+correction)&255
        out.append(row)
        old = row
    return out


def check_faithful_flame(anim, folder):
    names = {f"flame_{n}.png" for n in ("center", "h", "v", "up", "down", "left", "right")}
    require({p.name for p in folder.iterdir()} == names, "The faithful flame family is atomic")
    for name in sorted(names):
        require(png_size(folder/name) == (1792, 128), f"{name}: invalid 8× flame layout")
        ref, art = png_rgba_rows(anim/name), png_rgba_rows(folder/name)
        # Pixel-center coverage keeps the authored material inside the source
        # per-frame geometry, even when its subpixel edge is smoothly painted.
        for f in range(14):
            for y in range(16):
                for x in range(16):
                    old = ref[y][(16*f+x)*4+3] >= 128
                    new = art[8*y+4][(128*f+8*x+4)*4+3] >= 128
                    require(old == new, f"{name} frame {f} no longer matches logical pixel {x},{y}")
            # Stock and HD must agree on the palette of the *same frame*.
            # Ignore the antialiasing fringe; phase mismatches and bleached
            # flames would fail this check even with the correct silhouette.
            def visible(rows, start, stop):
                totals = [0, 0, 0]
                count = 0
                for row in rows:
                    for i in range(start*4, stop*4, 4):
                        if row[i+3] >= 128:
                            count += 1
                            for c in range(3):
                                totals[c] += row[i+c]
                return [x/count for x in totals] if count else totals
            a, b = visible(ref,f*16,(f+1)*16), visible(art,f*128,(f+1)*128)
            require(max(abs(p-q) for p,q in zip(a,b)) <= 1.0,
                    f"{name} frame {f} no longer matches stock RGB balance")
    print("PASS 98 faithful flame frames: exact stock logical silhouettes and same-phase RGB palette")



def check_faithful_special_bombs(anim, folder, meta):
    cases = {"bomb_cross": 3, "bomb_kick": 2}
    require({p.name for p in folder.iterdir()} == {n + ".png" for n in cases},
            "Both deployed bomb strips must exist")
    for name,count in cases.items():
        require(tuple(meta[name][k] for k in ("w", "h", "frames", "ax", "ay")) == (16,16,count,8,8),
                f"{name}: original deployed anchor/frame contract changed")
        path=folder/f"{name}.png"
        require(png_size(path)==(128*count,128), f"{name}: invalid 8× dimensions")
        stock,paint=png_rgba_rows(anim/f"{name}.png"),png_rgba_rows(path)
        for frame in range(count):
            a=[0,0,0]; b=[0,0,0]
            n=0
            for y in range(16):
                for x in range(16):
                    i=(frame*16+x)*4
                    j=((frame*16+x)*8+4)*4
                    old,new=stock[y],paint[y*8+4]
                    live=old[i+3]>=128
                    require(live==(new[j+3]>=128), f"{name} {frame}: original frame geometry changed")
                    if live:
                        for c in range(3): a[c]+=old[i+c]; b[c]+=new[j+c]
                        n+=1
            require(n and max(abs(u-v)/n for u,v in zip(a,b)) <= 4, f"{name} {frame}: color identity drifted")
    print("PASS 5 faithful deployed remote/kick poses, stock positions and phases")


def check_faithful_effects(anim, folder, meta):
    cases = {"crawler": ("worm", "enemy_4", 8), "brick_smoke": ("brick_smoke", "brick_smoke", 6),
             "puff": ("puff", "puff", 8)}
    require({p.name for p in folder.iterdir()} == ({n+".png" for n in cases} | {"respawn.png"}), "Effect family mismatch")
    for name,(stock, key, scale) in cases.items():
        require(meta[stock] == meta[key], f"{name}: original metadata mismatch")
        d=meta[key]
        w,h,n=d["w"],d["h"],d["frames"]
        r=png_rgba_rows(anim/f"{stock}.png")
        new=folder/f"{name}.png"
        require(png_size(new)==(w*n*scale,h*scale), f"{name}: frame bounds drift")
        a=png_rgba_rows(new)
        for frame in range(n):
            t=[[0,0,0],[0,0,0]]
            k=0
            for y in range(h):
                for x in range(w):
                    prev=(frame*w+x)*4
                    curr=((frame*w+x)*scale+scale//2)*4
                    b=r[y][prev+3]>=128
                    row=a[y*scale+scale//2]
                    require(b==(row[curr+3]>=128), f"{name} frame {frame}: shape changed")
                    if b:
                        for c in range(3):
                            t[0][c]+=r[y][prev+c]
                            t[1][c]+=row[curr+c]
                        k+=1
            if k:
                require(max(abs(x-y)/k for x,y in zip(*t)) <= 5, f"{name} frame {frame}: palette drift")
    print("PASS 65 faithful crawler, dust and knockout frames retain original anchors, silhouettes and palette")
    d = meta["respawn"]
    require(tuple(d[k] for k in ("w","h","frames","ax","ay")) == (64,64,15,32,32),
            "Respawn must retain the stock layout and anchor")
    target = folder/"respawn.png"
    require(png_size(target)==(3840,256), "Expected 15 transparent 4× respawn frames")
    old, new = png_rgba_rows(anim/"respawn.png"), png_rgba_rows(target)
    masses = []
    for f in range(15):
        reference = [(x,y) for y in range(64) for x in range(64) if old[y][(f*64+x)*4+3]>16]
        l,t,r,b = min(x for x,y in reference),min(y for x,y in reference),max(x for x,y in reference)+1,max(y for x,y in reference)+1
        mass = 0
        for y in range(256):
            for x in range(256):
                j = (f*256+x)*4
                alpha = new[y][j+3]
                if alpha:
                    require(l*4<=x<r*4 and t*4<=y<b*4, f"Respawn {f}: art escapes original footprint")
                    require(new[y][j]==new[y][j+1]==new[y][j+2], f"Respawn {f}: neutral palette changed")
                    mass += alpha
        require(mass > 32, f"Respawn {f}: missing frame")
        masses.append(mass)
    require(masses == sorted(masses[:7]) + sorted(masses[7:], reverse=True),
            "Respawn should swell and fade, not pop")
    print("PASS 15 faithful respawn frames: neutral and original bounds, expanding and fading continuously")



def check_faithful_worker(anim, folder):
    names = {"worker": 32, "original_1": 32, "death": 11}
    require({p.name for p in folder.iterdir()} == {f"{name}.png" for name in names},
            "Faithful worker must include idle, walk, and knockout as one skin")
    pal = [bytes.fromhex(x[1:]) for x in json.loads((anim/"player_palettes.json").read_text())["players"][0]]
    for name, count in names.items():
        path = folder/f"{name}.png"
        require(png_size(path) == (count*128,192), f"{name}: invalid 8× worker layout")
        ref, art = png_rgba_rows(anim/f"{name}_idx.png"), png_rgba_rows(path)
        for f in range(count):
            old_totals, new_totals = [0,0,0], [0,0,0]
            n = 0
            for y in range(24):
                for x in range(16):
                    a, b = (16*f+x)*4, (128*f+8*x+4)*4
                    old, new = ref[y][a+3]>=128, art[8*y+4][b+3]>=128
                    require(old == new, f"{name} frame {f} logical pose changed at {x},{y}")
                    if old:
                        original = pal[ref[y][a]&15]
                        for c in range(3):
                            old_totals[c] += original[c]
                            new_totals[c] += art[8*y+4][b+c]
                        n += 1
            if n:
                require(max(abs(a-b)/n for a,b in zip(old_totals,new_totals))<=5,
                        f"{name} frame {f}: original player's RGB balance drifted")
    print("PASS 75 faithful worker frames: every stock pose, palette band and anchored silhouette preserved")


def check_faithful_pickups():
    anim = ASSETS / "anim"
    folder = anim / "hd" / "arcade01" / "faithful-pickups"
    meta = json.loads((anim / "meta.json").read_text())
    names = {"key", "bomb", "bonus_bomb", "bonus_fire_normal", "bonus_speed", "bonus_life",
             "bonus_fire", "bomb_cross", "bomb_kick", "bonus_random"}
    require({p.stem for p in folder.iterdir()} == names, "Stage 1 icon family must be complete")
    frame_count = 0
    memory = 0
    for name in sorted(names):
        m = meta[name]
        w, h, n = (m[k] for k in ("w", "h", "frames"))
        high = folder / f"{name}.png"
        require(png_size(high) == (w*n*8, h*8), f"{name}: invalid 8× icon strip dimensions")
        old = png_rgba_rows(anim / f"{name}.png")
        art = png_rgba_rows(high)
        frame_count += n
        memory += w*h*n*8*8*4
        for f in range(n):
            cells = [
                (old[y][(f*w+x)*4+3] >= 128, art[8*y+4][(f*w*8+8*x+4)*4+3] >= 128)
                for y in range(h) for x in range(w)
            ]
            intersection = sum(a and b for a, b in cells)
            union = sum(a or b for a, b in cells)
            require(union > 0 and intersection / union >= .75, f"{name} frame {f}: silhouette shifted")
            def palette(rows, start, stop):
                sums = [0, 0, 0]
                count = 0
                for row in rows:
                    for i in range(start*4, stop*4, 4):
                        if row[i+3] >= 128:
                            count += 1
                            for c in range(3):
                                sums[c] += row[i+c]
                return [v / count for v in sums]
            base = palette(old, f*w, (f+1)*w)
            redraw = palette(art, f*w*8, (f+1)*w*8)
            require(max(abs(a-b) for a, b in zip(base, redraw)) <= 1,
                    f"{name} frame {f}: original palette changed")
    require(frame_count == 45 and memory < 4 * 1024 * 1024, "Stage 1 icon budget or frame count drift")
    print(f"PASS {frame_count} faithful icon frames: 8× registered atlas, shape and same-frame palette")

    text = ASSETS / "bitmap_text"
    font = ASSETS / "hud" / "faithful01" / "game_0.png"
    ow, oh = png_size(text / "game_0.png")
    require(png_size(font) == (ow*4, oh*4), "Stage 1 original HUD must keep exact glyph bounds (4×)")
    orig = png_rgba_rows(text / "game_0.png")
    remaster = png_rgba_rows(font)
    glyphs = json.loads((text / "game_0.json").read_text())["glyphs"]
    for glyph in glyphs:
        x, y, w, h = (glyph[k] for k in ("x", "y", "width", "height"))
        for j in range(y, y+h):
            for i in range(x, x+w):
                old = orig[j][4*i+3] >= 128
                new = remaster[4*j+2][(4*i+2)*4+3] >= 128
                require(old == new, f"Stage 1 HUD glyph {glyph['ascii']}: shifted contour")
    print(f"PASS {len(glyphs)} faithful HUD glyphs and original metrics")


def check_arcade_hud():
    slate = ASSETS / "hud/faithful01/blue-slate.png"
    require(png_size(slate) == (384,256), "Stage 1 blue HUD has the wrong surface resolution")
    with slate.open("rb") as f:
        require(f.read(26)[24:26] == bytes([8,2]), "Stage 1 blue HUD surface must be opaque RGB8")
    hud = ASSETS / "hud/arcade01"
    require({p.name for p in hud.iterdir()} == {"socket.png", "cap.png", "action.png"},
            "Arcade control pack must contain all three cutouts")
    for path in hud.glob("*.png"):
        require(png_size(path) == (256, 256), f"{path.name}: invalid control texture size")
        with path.open("rb") as image:
            require(image.read(26)[25:26] == bytes([6]), f"{path.name}: expected RGBA PNG")
    print("PASS stage 1 control reskin: 3 compact transparent cutouts")



def check_title_art():
    definitions = {id: json.loads((ASSETS / "menu" / f"menu{id:03}.json").read_text())["layers"]
                   for id in (3, 10)}
    contracts = {(10, 0): 0x3805387e, (10, 1): 0xa24e3c9e, (10, 3): 0x250539f7,
                 (3, 0): 0x3805387e, (3, 3): 0x2be717f3}
    for (screen, layer), digest in contracts.items():
        d = definitions[screen][layer]
        seq = [d[k] for k in ("x", "y", "w", "h")] + d["tiles"]
        require(zlib.crc32(struct.pack(f">{len(seq)}i", *seq)) == digest,
                f"Menu {screen} layer {layer}: artwork no longer matches the stock definition")
    require(definitions[3][3]["tiles"] == definitions[10][3]["tiles"],
            "Hero and title no longer share the same large prop")
    atlas_path = ASSETS / "tiles_menu.png"
    atlas_w, _ = png_size(atlas_path)
    cols = atlas_w // 8
    atlas = png_rgba_rows(atlas_path)
    decoded = 0
    for i, name in ((0, "sky"), (1, "logo"), (3, "bomb")):
        layer = definitions[10][i]
        w, h = (layer[k] * 8 for k in ("w", "h"))
        image = ASSETS / "menu" / "faithful-hd" / (name + ".png")
        require(png_size(image) == (w*4, h*4), f"{name}: invalid 4× layer")
        decoded += w*h*4*4*4
        with image.open("rb") as f:
            require(f.read(26)[24:26] == bytes([8, 2 if name == "sky" else 6]),
                    f"{name}: wrong opacity contract")
        if name == "sky":
            continue
        art = png_rgba_rows(image)
        intersection, union = 0, 0
        for y in range(h):
            for x in range(w):
                v = layer["tiles"][(y//8)*layer["w"]+x//8]
                old = False
                if v >= 0:
                    j = v & 0xfff
                    fx = 7-x%8 if v&0x4000 else x%8
                    fy = 7-y%8 if v&0x2000 else y%8
                    old = atlas[(j//cols)*8+fy][4*((j%cols)*8+fx)+3] >= 100
                new = sum(art[y*4+sy][4*(x*4+sx)+3]
                          for sy in range(4) for sx in range(4)) >= 1600
                intersection += old and new
                union += old or new
        require(union > 0 and intersection / union >= .92, f"{name}: silhouette drift")
    require(decoded <= 6*1024*1024, "Title artwork exceeds decoded memory budget")
    print("PASS 3 HD menu layers, stock registration, compact memory and alpha silhouettes")



def check_engraved_type():
    folder = ASSETS / "bitmap_text"
    total, count = 0, 0
    for name in ("menu_0", "menu_1", "menu_1_pink", "menu_1_cyan", "game_0", "game_1"):
        art = folder / "faithful-hd" / f"{name}.png"
        w, h = png_size(art)
        total += w*h*4
        rows = png_rgba_rows(art)
        stock = png_rgba_rows(folder / f"{name}.png")
        meta = json.loads((folder / f"{name}.json").read_text())["glyphs"]
        index = json.loads(art.with_suffix(".json").read_text())
        require(index["density"] == 4 and len(index["source"]) == len(meta),
                f"{name}: incomplete 4× font positions")
        occupied = set()
        for i, g in enumerate(meta):
            px, py = index["source"][i]
            ox, oy, gw, gh = (g[k] for k in ("x", "y", "width", "height"))
            require(0 <= px <= w-4*gw and 0 <= py <= h-4*gh,
                    f"{name} glyph {i}: clip outside atlas")
            count += 1
            for y in range(gh):
                for x in range(gw):
                    original = stock[oy+y][4*(ox+x)+3] >= 128
                    ys, xs = py+4*y,px+4*x
                    require((xs,ys) not in occupied, f"{name} glyph {i}: overlap")
                    occupied.add((xs,ys))
                    alpha = sum(sum(rows[ys+dy][4*xs+3:4*(xs+4):4]) for dy in range(4))
                    require(original == (alpha >= 2048), f"{name} glyph {i}: original contour shifted")
        require(any(0 < a < 255 for r in rows for a in r[3::4]), f"{name}: no subpixel edge coverage")
    require(total <= 7*1024*1024, "Decoded typography budget exceeded")
    print(f"PASS {count} packed 4× glyph slots preserve stock logical silhouettes, with antialiased edges")



def check_hero_portraits():
    directory = ASSETS / "menu" / "hero-hd"
    names = {"worker", "girl", "fatman", "skater"}
    require({p.stem for p in directory.glob("*.png")} == names, "Incomplete hero selection artwork")
    decoded = 0
    for name in sorted(names):
        source = ASSETS / "anim" / f"art_{name}_idx.png"
        output = directory / f"{name}.png"
        w,h = png_size(source)
        require(png_size(output) == (6*w,6*h), f"{name}: invalid HD logical extent")
        decoded += 6*w*6*h*4
        stock = png_rgba_rows(source)
        art = png_rgba_rows(output)
        for y in range(h):
            for x in range(w):
                original = stock[y][x*4+3] >= 128
                measured = sum(sum(art[y*6+dy][x*24+3:(x+1)*24:4]) for dy in range(6)) >= 36*128
                require(original == measured, f"{name}: silhouette drift at {x},{y}")
    require(decoded < 2*1024*1024, "Hero portraits exceed decoded base asset budget")
    print("PASS four 6× menu hero portraits, exact stock contours and a sub-2 MiB base memory budget")



def check_menu_accents():
    density = 6
    for name, side, frames in (("menu_bomb", 40, 2), ("menu_spark", 32, 8)):
        original = ASSETS / "anim" / (name + ".png")
        authored = ASSETS / "menu/vfx-hd" / (name + ".png")
        require(png_size(authored) == (side*frames*density, side*density),
                f"{name}: wrong menu frame geometry")
        stock_rows, new_rows = png_rgba_rows(original), png_rgba_rows(authored)
        def channel_moments(rows, left, width):
            energy, peak, mx, my = [0,0,0], [0,0,0], 0, 0
            for y,row in enumerate(rows):
                for x in range(width):
                    p=(x+left)*4
                    alpha=row[p+3]
                    rgb=[row[p+i]*alpha for i in range(3)]
                    weight=sum(rgb)
                    mx+=x*weight
                    my+=y*weight
                    for i in range(3):
                        energy[i]+=rgb[i]
                        peak[i]=max(peak[i],rgb[i])
            total=sum(energy)
            require(total > 0, "Blank visual phase")
            return energy, (mx/total,my/total), peak
        for frame in range(frames):
            if name == "menu_bomb":
                for y in range(side):
                    for x in range(side):
                        orig=stock_rows[y][4*(frame*side+x)+3]>=128
                        off=4*((frame*side+x)*density)+3
                        coverage=sum(sum(new_rows[y*density+j][off:off+4*density:4])
                                     for j in range(density))
                        require(orig == (coverage>=128*density*density), "Menu bomb contour changed")
            else:
                a, center, peak = channel_moments(stock_rows,frame*side,side)
                b, high, authored_peak = channel_moments(new_rows,frame*side*density,side*density)
                require(all(authored_peak[i] <= peak[i]+350 for i in range(3)),
                        f"Menu spark frame {frame}: hot pixels increase beyond the original peak")
                require(all(abs(b[i]/(a[i]*density*density)-1)<.015 for i in range(3)),
                        f"Menu spark frame {frame}: additive palette or brightness drift")
                require(all(abs((high[i]+.5)/density-.5-center[i])<.25 for i in range(2)),
                        f"Menu spark frame {frame}: moving hotspot detached")
    print("PASS menu-only HD prop frames and all eight stock spark color budgets and anchors")


def check_sounds():
    sounds = ASSETS / "sounds"
    required = {
        "alien_death", "bomb_explode1", "bomb_explode2", "bomb_place", "bonus",
        "door_open", "fatman_death", "girl_death", "hero_respawn", "key_collect",
        "menu_abort", "menu_move", "menu_select", "skater_death", "worker_death",
    }
    files = sorted(sounds.glob("*.wav"))
    require(required <= {p.stem for p in files}, "Missing one or more bundled gameplay samples")
    for path in files:
        with wave.open(str(path), "rb") as sample:
            frames, rate = sample.getnframes(), sample.getframerate()
            require(sample.getnchannels() == 1 and sample.getsampwidth() == 2
                    and sample.getcomptype() == "NONE" and 0 < frames < rate * 10,
                    f"{path.name}: invalid mono PCM or exceeds the one-shot tracking window")
            require(len(sample.readframes(frames)) == 2 * frames, f"{path.name}: truncated sample")
    manifest = ROOT / "docs" / "explosion_audio_source.json"
    for record in json.loads(manifest.read_text()):
        path = sounds / record["name"]
        require(hashlib.sha256(path.read_bytes()).hexdigest() == record["output_sha256"],
                f"{path.name}: differs from the verified original conversion")
    print(f"PASS {len(files)} gameplay samples: mono PCM, duration, data and explosion identity")


def check_faithful_touch_cap():
    path = ASSETS / "hud/faithful01/stick-cap.png"
    require(png_size(path) == (256, 256), "Touch cap exceeds or misses exact density")
    rows = png_rgba_rows(path)
    for x, y in ((0, 0), (255, 0), (0, 255), (255, 255), (128, 1)):
        require(rows[y][x*4+3] == 0, "Touch cap paints outside existing circular footprint")
    samples = [rows[y][x*4:x*4+4] for y in range(88, 168, 8) for x in range(88, 168, 8)]
    require(all(a >= 245 and max(r,g,b) <= 110 for r,g,b,a in samples),
            "Touch cap center is cut out or the material is too bright")
    require(len(set(map(bytes,samples))) > 14, "Touch cap has lost its painted material response")
    print("PASS Stage 1 thumb cap: bounded single RGBA texture, clean alpha and restrained matte response")


def check_stage01_actor_footprints():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    root = anim / "hd/arcade01"
    fixtures = (
        ("worker", "faithful-worker/worker.png", 8, 11),
        ("original_1", "faithful-worker/original_1.png", 8, 11),
        ("enemy_4", "faithful-effects/crawler.png", 3, 7),
        ("skater", "faithful-skater/skater.png", 8, 11),
        ("original_18", "faithful-skater/original_18.png", 8, 11),
    )
    total = 0
    for key, asset, min_y, max_y in fixtures:
        w, h, n, ax, ay = [meta[key][f] for f in ("w", "h", "frames", "ax", "ay")]
        rows = png_rgba_rows(root / asset)
        for f in range(n):
            def row(y):
                return {x for x in range(w) if rows[y * 8 + 4][((f * w + x) * 8 + 4) * 4 + 3] >= 128}

            for y in range(h - 1, h // 2 - 1, -1):
                lower = row(y)
                upper = row(y - 1)
                span = lower | upper
                supported = len(lower) > 1 or any(abs(x - u) <= 1 for x in lower for u in upper)
                if not lower or not supported or len(span) < 2:
                    continue
                require(min_y <= y - ay <= max_y, f"{key} pose {f}: contact off its feet")
                center = (min(span) + max(span) + 1) * .5 - ax
                require(abs(center) <= 6, f"{key} pose {f}: contact outside its body")
                break
            else:
                raise ValueError(f"{key} pose {f}: no supported contact")
            total += 1
    require(total == 160, "Unexpected number of Stage 1 living poses")
    print("PASS 160 worker, Skater and crawler poses have supported in-bounds contact")


def check_stage01_skater():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    pal = [tuple(bytes.fromhex(c[1:])) for c in json.loads((anim / "player_palettes.json").read_text())["players"][0]]
    folder = anim / "hd/arcade01/faithful-skater"
    require({p.name for p in folder.iterdir()} == {"skater.png", "original_18.png"}, "Wrong Skater resources")
    for name in ("skater", "original_18"):
        m = meta[name]
        require(tuple(m[k] for k in ("w","h","frames","ax","ay")) == (16,24,32,8,12), "Skater metadata drift")
        before = png_rgba_rows(anim/f"{name}_idx.png")
        path = folder/f"{name}.png"
        require(png_size(path)==(4096,192), "Expected 8× Skater frame geometry")
        after = png_rgba_rows(path)
        for f in range(32):
            desired = [[], [], []]
            observed = [[], [], []]
            for y in range(24):
                for x in range(16):
                    sx = f * 16 + x
                    old = before[y][sx*4:sx*4+4]
                    px = after[y*8+4][(sx*8+4)*4:(sx*8+5)*4]
                    require((old[3]>=128)==(px[3]>=128), f"{name} {f}: stock silhouette drift")
                    if old[3]<128:
                        continue
                    for j in range(3):
                        desired[j].append(pal[old[0]&15][j])
                        observed[j].append(px[j])
            for d,o in zip(desired,observed):
                require(abs(sum(d)-sum(o))/len(d)<=4.5, f"{name} {f}: material palette drift")
    print("PASS 64 Skater idle and skate frames: exact silhouette, palette budget and original pivots")


def check_stage01_girl():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    pal = [tuple(bytes.fromhex(c[1:])) for c in json.loads((anim / "player_palettes.json").read_text())["players"][0]]
    folder = anim / "hd/arcade01/faithful-girl"
    clips = {"girl": 32, **{f"original_{i}": 8 for i in range(6,10)}, "original_10": 16}
    require({p.stem for p in folder.iterdir()} == set(clips), "Wrong girl resources")
    for name, frames in clips.items():
        m = meta[name]
        require(tuple(m[k] for k in ("w","h","frames","ax","ay")) == (16,24,frames,8,12), "Girl metadata drift")
        before = png_rgba_rows(anim/f"{name}_idx.png")
        path = folder/f"{name}.png"
        require(png_size(path)==(frames*128,192), "Expected 8× girl frame geometry")
        after = png_rgba_rows(path)
        for f in range(frames):
            desired = [[], [], []]
            observed = [[], [], []]
            for y in range(24):
                for x in range(16):
                    sx = f * 16 + x
                    old = before[y][sx*4:sx*4+4]
                    px = after[y*8+4][(sx*8+4)*4:(sx*8+5)*4]
                    require((old[3]>=128)==(px[3]>=128), f"{name} {f}: stock silhouette drift")
                    if old[3]<128:
                        continue
                    for j in range(3):
                        desired[j].append(pal[old[0]&15][j])
                        observed[j].append(px[j])
            for d,o in zip(desired,observed):
                require(abs(sum(d)-sum(o))/len(d)<=4.5, f"{name} {f}: material palette drift")
    print("PASS 80 girl idle, directional walk and KO frames: exact silhouettes, palette budget and original pivots")


def check_stage01_fatman():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    pal = [tuple(bytes.fromhex(c[1:])) for c in json.loads((anim / "player_palettes.json").read_text())["players"][0]]
    folder = anim / "hd/arcade01/faithful-fatman"
    clips = {"fatman": 32, **{f"original_{i}": 8 for i in range(12,16)}, "original_16": 16}
    require({p.stem for p in folder.iterdir()} == set(clips), "Wrong Fatman resources")
    for name, frames in clips.items():
        w = 32 if name == "original_16" else 16
        m = meta[name]
        require(tuple(m[k] for k in ("w","h","frames","ax","ay")) == (w,24,frames,w//2,12), "Girl metadata drift")
        before = png_rgba_rows(anim/f"{name}_idx.png")
        path = folder/f"{name}.png"
        require(png_size(path)==(frames*w*8,192), "Expected 8× Fatman frame geometry")
        after = png_rgba_rows(path)
        for f in range(frames):
            desired = [[], [], []]
            observed = [[], [], []]
            for y in range(24):
                for x in range(w):
                    sx = f * w + x
                    old = before[y][sx*4:sx*4+4]
                    px = after[y*8+4][(sx*8+4)*4:(sx*8+5)*4]
                    require((old[3]>=128)==(px[3]>=128), f"{name} {f}: stock silhouette drift")
                    if old[3]<128:
                        continue
                    for j in range(3):
                        desired[j].append(pal[old[0]&15][j])
                        observed[j].append(px[j])
            for d,o in zip(desired,observed):
                require(abs(sum(d)-sum(o))/len(d)<=4.5, f"{name} {f}: material palette drift")
    print("PASS 80 Fatman idle, directional walk and KO frames: exact silhouettes, palette budget and original pivots")


def check_stage02_alien():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    geometry = (24, 24, 32, 12, 12)
    keys = ("w", "h", "frames", "ax", "ay")
    for name in ("alien", "enemy_7"):
        require(tuple(meta[name][k] for k in keys) == geometry, "Stage 2 creature atlas geometry changed")
    path = anim / "hd/arcade02/enemy_7-variant3.png"
    require(png_size(path) == (3072,96), "Stage 2 alpha atlas must fit a 4096-wide texture")
    old, new = png_rgba_rows(anim / "alien.png"), png_rgba_rows(path)
    for frame in range(32):
        union = overlap = greens = 0
        for y in range(24):
            for x in range(frame*24, (frame+1)*24):
                sr = old[y][x*4:x*4+4]
                px = new[y*4+2][(x*4+2)*4:(x*4+3)*4]
                union += sr[3] > 128 or px[3] > 128
                overlap += sr[3] > 128 and px[3] > 128
                greens += px[3] > 128 and px[1] > max(px[0], px[2])
        require(union and overlap / union >= .64 and greens > 75,
                f"Stage 2 enemy {frame}: directional silhouette or emerald palette drift")
    print("PASS Stage 2 enemy_7 variant 3: 32 painted frames, original 24x24 geometry and pivot")


def check_stage04_enemies():
    anim = ASSETS / "anim"
    meta = json.loads((anim / "meta.json").read_text())
    keys = ("w","h","frames","ax","ay")
    for name, original, expected in (
        ("enemy_5","worm",(16,16,32,8,8)),
        ("enemy_10","beetle",(16,18,16,8,9)),
    ):
        require(tuple(meta[name][k] for k in keys) == expected == tuple(meta[original][k] for k in keys),
                f"Stage 4 {name} pivot or cycle changed")
        w,h,frames,_,_ = expected
        p = anim / f"hd/arcade04/{name}-variant1.png"
        require(png_size(p) == (w*frames*8,h*8), f"Stage 4 {name} invalid 8× geometry")
        a,b = png_rgba_rows(anim/f"{original}.png"), png_rgba_rows(p)
        for f in range(frames):
            union = overlap = 0
            for y in range(h):
                for x in range(f*w,(f+1)*w):
                    old = a[y][x*4+3] > 128
                    new = b[y*8+4][(x*8+4)*4+3] > 128
                    union += old or new
                    overlap += old and new
            require(union and overlap / union >= .64, f"Stage 4 {name} pose {f} drift")
    require(tuple(meta["enemy_9"][k] for k in keys) == tuple(meta["enemy_7"][k] for k in keys) ==
            tuple(meta["alien"][k] for k in keys), "Stage 4 shared alien atlas geometry diverged")
    print("PASS Stage 4 worm/beetle: 48 new 8× registered poses and compatible shared alien")


def check_battle_props():
    folder = ASSETS / "levels/battle"
    registry = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    expected = {
        "pewter": (1292, 1293, 1302, 1303),
        "brass": (1176, 1177, 1186, 1187),
        "cedar": (1432, 1433, 1446, 1447),
        "split": (1434, 1435, 1448, 1449),
        "garnet": (1460, 1461, 1472, 1473),
        "ochre": (1482, 1483, 1492, 1493),
    }
    for name, tiles in expected.items():
        path = folder / (name + ".png")
        require(f'Art("levels/battle/{name}.png", intArrayOf{tiles})' in registry, name)
        require(png_size(path) == (128,128), name)
        rows = png_rgba_rows(path)
        require(rows[64][64*4+3] == 255 and rows[0][3] == 0, name)
    for index in (25, 26, 30, 33, 37, 38, 40):
        m = json.loads((ASSETS / f"levels/lvl{index:03}.json").read_bytes())
        layer = m["layers"][m["brickLayers"][0]]
        matched = unmatched = 0
        for i, cell in enumerate(m["grid"]):
            if cell != 2:
                continue
            y, x = divmod(i, m["gridW"])
            x, y = x*2-layer["x"]//8, y*2-layer["y"]//8
            def tile(x, y):
                if 0 <= x < layer["w"] and 0 <= y < layer["h"]:
                    return layer["tiles"][y*layer["w"]+x]
                return -1
            ids = tuple(tile(x+j%2,y+j//2) for j in range(4))
            if ids in expected.values():
                matched += 1
            else:
                unmatched += 1
        totals = {25:56, 26:33, 30:170, 33:44, 37:17, 38:4, 40:13}
        require(matched == totals[index] and unmatched == (2 if index == 33 else 0),
                f"Review battle relief coverage in {index}")
    print("PASS six Battle reliefs selected by four tile IDs")


def check_cast():
    for name in ("worker", "girl", "skater", "fatman"):
        path = ASSETS / "anim/hd/cast" / (name+".png")
        require(png_size(path) == (4096,384), f"{name} pose atlas size")
        rows = png_rgba_rows(path)
        for y in (0,192):
            for x in range(0,4096,128):
                mask = [r[4*x+3:4*(x+128):4] for r in rows[y:y+192]]
                require(not any(mask[0]+mask[-1]) and all(not (r[0] or r[-1]) for r in mask),
                        f"{name} clipped pose at {x}, {y}")
                require(any(max(r)>127 for r in mask[150:]), f"{name} missing ground contact")
    print("PASS 256 rendered hero poses, clear gutters and grounded feet")
    for name,w,h in (("predator",120,120),("brute",128,144)):
        path = ASSETS / "anim/hd/cast" / (name+".png")
        require(png_size(path) == (w*32,h), f"{name} enemy strip")
        rows = png_rgba_rows(path)
        for x in range(0,w*32,w):
            mask = [r[x*4+3:(x+w)*4:4] for r in rows]
            require(not any(mask[0]+mask[-1]) and all(not (r[0] or r[-1]) for r in mask),
                    f"{name} clipped pose at {x}")
            require(any(max(r)>127 for r in mask[-28:]), f"{name} contact missing")
    print("PASS 64 armored creature frames preserve their logical strip sizes")

def check_battle_and_plumes():
    atlas = ASSETS / "anim/hd/arena-symbols.png"
    require(png_size(atlas) == (2048,256), "reward atlas size")
    rows = png_rgba_rows(atlas)
    badges = [b"".join(r[x:x+512] for r in rows[:128]) for x in range(0,8192,512)]
    require(len(set(badges)) == 16 and all(any(b[3::4]) for b in badges), "16 unique reward emblems")
    for row in rows[128+40:]:
        require(row[3:4096:4] == row[4099::4], "remote bomb body silhouette")
    registry = (ROOT / "app/src/main/java/it/pryder/explodearena/ArenaBrickArt.kt").read_text()
    hashes = []
    for index in range(18, 41):
        stem = f"lvl{index:03}"
        source = (ASSETS / f"levels/{stem}.json").read_bytes()
        spec = json.loads(source)
        folder = ASSETS / "levels/battle"
        digest = hashlib.sha256(source).hexdigest()
        hashes.append(digest)
        require((folder / (stem + ".sha256")).read_text() == digest + "\n", f"{stem} registration")
        data = (folder / (stem + ".jpg")).read_bytes()
        require(data[:2] == b"\xff\xd8" and data[-2:] == b"\xff\xd9", f"{stem} incomplete JPEG")
        pos = 2
        while pos < len(data) and data[pos:pos+2] != b"\xff\xc0":
            length = int.from_bytes(data[pos+2:pos+4], "big")
            require(length >= 2, f"{stem} corrupt marker")
            pos += 2 + length
        h, w = struct.unpack_from(">HH", data, pos + 5)
        require((w, h) == (6*spec["width"], 6*spec["height"]), f"{stem} world registration")
        require(w*h*4 <= 32*1024*1024 and max(w,h) <= 4096, f"{stem} raster budget")
    table = registry.split("private val battleHashes = arrayOf(")[1].split(")")[0]
    require([line.split('"')[1] for line in table.splitlines() if '"' in line] == hashes, "Battle hash order")
    print("PASS 23 Battle JPEGs at 6x, exact source bindings and size budgets")

    folder = ASSETS / "anim/hd/arcade01/plumes"
    parts = {}
    for part in ("center","h","v","left","right","up","down"):
        path = folder / f"flame_{part}.png"
        require(png_size(path) == (3584,128), f"{part} plume strip")
        parts[part] = png_rgba_rows(path)
    for f in range(28):
        left = f*512
        right = left+512
        def sides(part):
            rows = parts[part]
            return (b"".join(r[left:left+4] for r in rows), b"".join(r[right-4:right] for r in rows),
                    rows[0][left:right], rows[-1][left:right])
        for axis, first, last, offset in (("h","left","right",0), ("v","up","down",2)):
            seam = sides(axis)[offset]
            for name, side in ((axis,1), ("center",0), ("center",1), (first,1), (last,0)):
                require(sides(name)[offset+side] == seam, f"{name} open seam in frame {f}")
            require(max(seam[3::4]) > 0, f"Empty {axis} frame {f}")
    print("PASS 196 plume frames with continuous RGBA joins for all four directions")


if __name__ == "__main__":
    check_cast()
    check_battle_and_plumes()
    check_battle_props()
    check_stage02_alien()
    check_stage04_enemies()
    check_stage05_shared_art()
    check_stage07_shared_art()
    check_stage08_shared_art()
    check_stage09_shared_art()
    check_stage10_shared_art()
    check_stage12_steel()
    check_stage14_steel()
    check_final_arcade_stones()
    check_foundry()
    check_stage01_skater()
    check_stage01_girl()
    check_stage01_fatman()
    check_stage01_actor_footprints()
    check_faithful_touch_cap()
    check_levels()
    check_stage03_bricks()
    check_animation_strips()
    check_arcade_hud()
    check_faithful_pickups()
    check_sounds()
    check_title_art()
    check_engraved_type()
    check_hero_portraits()
    check_menu_accents()
