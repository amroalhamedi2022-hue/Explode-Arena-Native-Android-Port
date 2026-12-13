"""Validate the deliverable, including generated rasters, before an APK handoff."""
import hashlib
import json
import sys
from pathlib import Path
from zipfile import ZipFile
from PIL import Image

root = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
with ZipFile(sys.argv[1]) as apk:
    def raster(name):
        with apk.open('assets/levels/' + name) as stream:
            img = Image.open(stream)
            img.load()
            return img

    for i in range(41):
        stem = f'lvl{i:03}'
        base = ('hd/' if i < 18 else 'battle/') + stem
        raw = apk.read('assets/levels/' + stem + '.json')
        assert raw == (root / 'levels' / (stem + '.json')).read_bytes(), stem
        m = json.loads(raw)
        assert hashlib.sha256(raw).hexdigest() == apk.read('assets/levels/' + base + '.sha256').decode().strip(), stem
        scale = 4 if i == 3 else 6
        path = base + ('.png' if i < 18 else '.jpg')
        image = raster(path)
        assert image.mode == 'RGB' and image.size == (m['width']*scale, m['height']*scale), stem
        assert max(image.size) <= 4096 and image.width*image.height <= 8388608, stem
        assert apk.read('assets/levels/' + path) != (root/'levels'/path).read_bytes(), stem
    print('PASS 41 baked scenes, unchanged levels and fingerprints, gate and decode budgets')

    for name in ('hd/lvl003/fieldstone-weathered', 'hd/lvl005/slate-shard',
                 'hd/lvl000/brick-faithful', 'hd/lvl001/brick-faithful', 'hd/lvl010/steel-diamond',
                 'battle/pewter', 'battle/brass', 'battle/garnet', 'battle/ochre', 'battle/split', 'battle/cedar'):
        base = raster(name+'.png')
        contour = base.getchannel('A').point(lambda a: 255 if a >= 128 else 0).tobytes()
        hashes = set()
        for j in range(4):
            sprite = raster(f'{name}-{j}.png')
            assert sprite.size == base.size and sprite.mode == 'RGBA', name
            assert sprite.getchannel('A').point(lambda a: 255 if a >= 128 else 0).tobytes() == contour, name
            hashes.add(hashlib.sha256(sprite.tobytes()).digest())
        assert len(hashes) == 4, name
    print('PASS 44 material variants with registered opaque silhouettes')
    for p in root.rglob('*'):
        if p.is_file() and p.suffix in {'.wav', '.ogg', '.m4a'}:
            assert apk.getinfo('assets/'+p.relative_to(root).as_posix()).compress_type == 0, p
    print('PASS audio assets can be opened by file descriptor')
