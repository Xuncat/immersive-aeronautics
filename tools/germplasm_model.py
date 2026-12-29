"""Build the germplasm crate's original pixel atlas, block and inventory models (Pillow)."""
import json
from pathlib import Path
from random import Random

from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/immersive_aeronautics"
NAME = "germplasm_crate"
ID = "immersive_aeronautics:block/" + NAME
atlas = Image.new("RGB", (64, 64))
tiles, elements = {}, []


def material(key, palette, *rows):
    # Each swatch starts on a separate 16px grid cell. Shared faces intentionally reuse it.
    colors = [bytes.fromhex(s) for s in palette.split()]
    rng = Random(key)
    assert len(tiles) < 16 and key not in tiles
    assert not rows or all(len(r) == len(rows[0]) for r in rows)
    u, v = len(tiles) % 4 * 16, len(tiles) // 4 * 16
    pixels = []
    for y in range(16):
        for x in range(16):
            n = int(rows[y % len(rows)][x % len(rows[0])], 16) if rows else rng.choice([0, 1, 1, 1, 1, 1, 2])
            pixels.append(colors[n])
    atlas.paste(Image.frombytes("RGB", (16, 16), b"".join(pixels)), (u, v))
    tiles[key] = (u, v)


# Folded steel, oiled edges, card stock and a restrained brass label frame.
steel = "19181b 242226 302e30 3a393b 484749 575554 696762 807c74 9c968a"
card = steel + " 613f24 926634 b7884e d4b67e e1cca0 f2e2bc"
material("side", steel,
         "655555555555556", "532222222222225", "425554555555523",
         "424444443444523", "425444444444523", "424444444444523",
         "424445444444523", "424444444544523", "424344444444523",
         "424444444444523", "424444544444523", "423333333333423",
         "435555555555534", "322222222222223")
material("back", steel, "6666666666666666", "4633333333333364",
         "4434444444444344", "4444454444344444", "4444444444444544",
         "4444443444444444", "4444444444444444", "4444444444454444",
         "4444445444444444", "4444444444444344", "4444444444444444",
         "4434444444444444", "4633333333333364", "2222222222222222")
material("top", steel, "7777777777777777", "7533333333333356",
         "7324444444444235", "7345555555555435", "7345555455555435",
         "7345555555555435", "7345555555555435", "7345555555555435",
         "7345555554555435", "7345555555555435", "7345555555555435",
         "7345555555555435", "7345554555555435", "7326666666666235",
         "6533333333333355", "5555555555555555")
material("rim", steel, "5755555555555575")
material("foot", steel, "3333333333333333")
material("seam", "1a191c 1e1c20 222023")
material("rail", "383538 454345 504d4b")
material("drawer", steel, "66666666666666", "54444544444443", "54444444454443", "32222222222222")
material("handle", steel, "787776", "455544")
material("lug", steel, "53", "24")
material("edge", "555354 65615d 76726b")
for i, row in enumerate(["bddc9", "bdcd9", "bcdd9"]):
    material("tag"+str(i), card, "beeea", row)
material("brown", "533e2c 694e32 826238")


def box(name, start, end, skin, **faces):
    x, y, z = (b-a for a, b in zip(start, end))
    assert min(start) >= 0 and max(end) <= 16 and min(x, y, z) > 0, name
    for part in elements:
        assert any(a >= d or c >= b for a, b, c, d in zip(start, end, part["from"], part["to"])), name
    part = {"name": name, "from": start, "to": end, "faces": {}}
    for face, w, h in [("up", x, z), ("down", x, z), ("north", x, y), ("south", x, y),
                       ("west", z, y), ("east", z, y)]:
        key = faces.get(face, skin)
        if key is None:
            continue
        u, v = tiles[key]
        uv = [u/4, v/4, (u+w)/4, (v+h)/4]
        assert max(uv) <= 16 and uv[2]-uv[0] == w/4 and uv[3]-uv[1] == h/4
        part["faces"][face] = {"texture": "#body", "uv": uv}
    elements.append(part)


# The front is recessed into the carcass so pulls stay inside the block.
box("Plinth", [0, 0, 0], [16, 1, 16], "foot", north="rim", up="rail")
box("Cabinet", [0, 1, 2], [16, 15, 16], "side", north="seam", south="back", up=None, down=None)
box("Lid", [0, 15, 0], [16, 16, 16], "rim", up="top", down="rail")
for x in (0, 15):
    box("Fold", [x, 1, 0], [x+1, 15, 2], "rail", north="edge", up=None, down=None, south=None)
for y in (1, 14):
    box("Lip", [1, y, 0.5], [15, y+1, 2], "rail", north="rail", south=None)
for i, y in enumerate((2, 6, 10)):
    box("Sample drawer", [1, y, 1], [15, y+4, 2], "rail", north="drawer", south=None)
    box("Label", [9, y+1, .75], [14, y+3, 1], "brown", north="tag"+str(i), south=None)
    for x in (3, 7):
        box("Handle mount", [x, y+1, .5], [x+1, y+3, 1], "lug", south=None)
    box("Pull", [3, y+1.5, 0], [8, y+2.5, .5], "rail", north="handle", up="edge", down="seam")


def save(folder, data):
    path = ROOT / folder / (NAME + ".json")
    if "elements" in data:
        rows = [json.dumps(part, separators=(",", ":")) for part in data.pop("elements")]
        text = json.dumps(data, indent=2)[:-2] + ',\n  "elements": [\n    ' + ',\n    '.join(rows) + '\n  ]\n}'
    else:
        text = json.dumps(data, indent=2)
    path.write_bytes((text + "\n").encode())


save("models/block", {"parent": "minecraft:block/block", "textures": {"body": ID, "particle": ID}, "elements": elements})
save("models/item", {"parent": ID, "display": {"gui": {"rotation": [30, 225, 0], "scale": [.6, .6, .6]}}})
save("blockstates", {"variants": {"facing=" + side: {"model": ID, "y": i*90}
                                 for i, side in enumerate(("north", "east", "south", "west"))}})
atlas.save(ROOT / "textures/block" / (NAME + ".png"))

# The standalone indexer icon lives in scripts/generate-item-sprites.mjs.
