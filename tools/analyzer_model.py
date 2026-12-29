"""Build the gene analyzer's original pixel atlas, block and inventory models (Pillow)."""
import json
from pathlib import Path
from random import Random

from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/immersive_aeronautics"
NAME = "gene_analyzer"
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


wood = "231812 341f17 44281d 523024 613a2a 764632 905539"
metal = "161519 242225 343234 464344 545253 686462 817c75 99948a bdb5a6"
material("board", wood,
         "6554555555455555", "4434444334444344", "3444443444434444", "1121111111121111",
         "5555655455555455", "4344444334444443", "3344344444334434", "1111112111111111")
material("drawer", wood + " 19181b 363537 5a5857 868177 b7ad92",
         "a85555555555558a", "9843332882343489", "8834337ba7343388", "7812222772222187")
material("rail", "29282a 333234 3c3b3d")
material("edge", "545253 605e5c 666563")
material("iron", "363538 403e41 444345")
material("brass", "775029 916131 ae7e3d d9a857",
         "2321", "2210", "1100")
material("black", "19181c 222124 28272a")
material("deck", metal + " 71827c 98afa4 445629 839246 b1b85b",
         "4555554", "5022205", "5299a25", "699cd96", "59cb995", "5299925", "5022205", "3444443")
material("meter", metal + " dac9a4 b1976c 9c522d db8140",
         "4666664", "6100016", "5092905", "509b905", "5100015", "3212123", "4c37314", "1222221")
material("vents", metal, "45555555", "34344443", "43666634", "33111133", "43666634", "33111133", "33444333", "12222221")
material("lid", metal, "4666664", "6255526", "6555456", "6455556", "6554556", "6555556", "6255526", "3444443")
material("optics", "141718 29302f 54847a b2cfc4", "1111", "1320", "1220", "1000")
material("rim", metal, "34444443", "25111152", "21111112", "12222221")
material("tube", "322d29 60432b 97542d c4773b dfaa62 938265", "55", "34", "23", "12")
material("screw", metal, "353", "626", "343")
material("base", wood, "13222111", "45554554", "34444433", "11112111")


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


# North is the operator's side. A wooden specimen drawer on a steel skid.
box("Skid", [0, 0, 0], [16, 1, 16], "rail", up=None)
box("Drawer", [0, 1, 0], [16, 5, 16], "board", north="drawer", up=None, down=None)
box("Worktop", [0, 5, 0], [16, 6, 16], "base", up="board", down=None)
# Optical bench. Rack carries the head behind the slide. The objective clears the tray.
box("Slide bed", [8, 6, 2], [15, 7, 10], "rail", up="deck", down=None)
box("Foot", [9, 6, 10], [14, 7, 14], "iron", down=None)
box("Column", [10, 7, 10], [13, 13, 13], "iron", north="edge", down=None)
box("Bridge", [10, 11, 8], [13, 13, 10], "iron", up="edge", south=None)
box("Focus wheel", [13, 10, 10], [14, 13, 13], "brass", east="screw", west=None)
box("Head", [9, 10, 4], [14, 13, 8], "iron", up="edge")
box("Objective", [10, 9, 5], [13, 10, 7], "brass", up=None, down="black")
box("Collar", [9.5, 13, 4], [13.5, 14, 8], "brass", down=None)
box("Eyepiece", [9.5, 14, 4], [13.5, 16, 8], "black", up="optics", down=None)
# Moving-coil meter, warm cathode tube and guarded back.
box("Housing", [1, 6, 4], [8, 14, 12], "iron", north="meter", east="vents", west="vents", up="lid", down=None)
box("Trim", [1, 6, 3], [8, 7, 4], "rail", south=None, down=None)
box("Zero adjust", [2, 7, 3], [4, 9, 4], "black", north="screw", south=None)
box("Tube socket", [3, 6, 12], [6, 7, 15], "black", down=None)
box("Tube", [3.5, 7, 12.5], [5.5, 11, 14.5], "tube", up="edge", down=None)
box("Rear cover", [9, 7, 11], [10, 10, 13], "brass", east=None)


def save(folder, data):
    path = ROOT / folder / (NAME + ".json")
    if "elements" in data:
        rows = [json.dumps(part, separators=(",", ":")) for part in data.pop("elements")]
        text = json.dumps(data, indent=2)[:-2] + ',\n  "elements": [\n    ' + ',\n    '.join(rows) + '\n  ]\n}'
    else:
        text = json.dumps(data, indent=2)
    path.write_bytes((text + "\n").encode())


save("models/block", {"parent": "minecraft:block/block", "textures": {"body": ID, "particle": ID}, "elements": elements})
save("models/item", {"parent": ID, "display": {"gui": {"rotation": [30, 225, 0], "scale": [.65, .65, .65]}}})
save("blockstates", {"variants": {"facing=" + side: {"model": ID, "y": i*90}
                                 for i, side in enumerate(("north", "east", "south", "west"))}})
atlas.save(ROOT / "textures/block" / (NAME + ".png"))
