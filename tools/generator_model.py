"""Rebuild the original portable generator's Minecraft JSON and pixel atlas (Pillow)."""
from pathlib import Path
import json
from random import Random

from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/immersive_aeronautics"
ID = "immersive_aeronautics:block/magnet_generator"
rng = Random(740)
atlas = Image.new("RGB", (64, 64))
tiles = {}


def material(name, colors, pattern=None):
    """Each tile has a full 16x16 allocation. Similar surfaces share one material."""
    x, y = len(tiles) % 4 * 16, len(tiles) // 4 * 16
    colors = [bytes.fromhex(c) for c in colors.split()]
    if pattern:
        assert all(len(row) == len(pattern[0]) for row in pattern)
        indices = [int(pattern[j % len(pattern)][i % len(pattern[0])], 16)
                   for j in range(16) for i in range(16)]
    else:
        indices = [rng.choice((1, 1, 1, 1, 1, 1, 2, 0)) for _ in range(256)]
    pixels = b"".join(colors[n] for n in indices)
    atlas.paste(Image.frombytes("RGB", (16, 16), pixels), (x, y))
    tiles[name] = (x, y)


# One texel per model unit, including the ports and switch.
material("rail", "353436 3c3b3c 434243")
material("edge", "464549 505053 565658")
material("dark", "212022 292829 302f30")
material("cast", "a29f99 b3b1ab bdbbb6")
material("steel", "777574 82807e 8a8886")
# The filler is pressed into the upper skin, under the centre of an IE pipe.
material("paint", "405b4e 496657 506f5e 587866 668671 222325 383839 575758 737373", [
    "34444444444443", "32222222222222", "22222222222222",
    "22222788722232", "22227666672222", "22226588562222",
    "22222655622222", "22222222232222", "12222222222221", "01111111111110"])
material("tank", "30483f 395548 436555 496e5d 628371 749480", [
    "34454444444443", "23333333333332", "12222222222221", "01111111111110"])
material("coil", "693523 91492c ba683b db8a52", [
    "23", "12", "23", "12", "01"])
material("fan", "232325 373638 525154 686669 898688 a9a7a5", [
    "34444443", "45111154", "31030313", "31030313", "31030313", "25111152", "12222221"])
material("fins", "444345 676668 999794 c4c1bb", [
    "233332", "100001", "222222", "100001"])
material("off", "201f22 353437 514f50 868382 bbb8b2 86371f b85b2d", [
    "23332", "16041", "15021", "01110"])
material("backplate", "3b3a3b 525153 706e6c 93918e 9b9996 a19f9b b3b1ab 522724 75352b 984831", [
    "12222222222221", "35555565555553", "34444322344443",
    "34444378344443", "34444389344443", "34444433444443",
    "34344444444343", "23333333333332", "01111111111110"])
material("crank", "484748 6c6b6b 8b8987 aca9a4 cac6bf", [
    "234432", "341143", "412214", "312213", "231132", "122221"])
material("pipe", "131315 313033 5b5a5c", ["202", "101"])
material("cover", "74716e 96938e afada8 bdbab5 cecbc6", [
    "244443", "313313", "233332", "222222", "212212", "011110"])


def save(path, value):
    path = ROOT / (path + ".json")
    path.parent.mkdir(parents=True, exist_ok=True)
    if "elements" in value:
        head = {k: v for k, v in value.items() if k != "elements"}
        rows = [json.dumps(piece, separators=(",", ":")) for piece in value["elements"]]
        text = json.dumps(head, indent=2)[:-2] + ",\n  \"elements\": [\n    " + ",\n    ".join(rows) + "\n  ]\n}"
    else:
        text = json.dumps(value, indent=2)
    json.loads(text)
    path.write_text(text + "\n", encoding="utf-8", newline="\n")


elements = []


def part(name, start, end, skin, **faces):
    x, y, z = (b - a for a, b in zip(start, end))
    assert min(start) >= 0 and max(end) <= 16 and min(x, y, z) > 0, name
    for other in elements:
        assert any(a >= b1 or a1 >= b for a, b, a1, b1 in zip(start, end, other["from"], other["to"])), (name, other["name"])
    obj = {"name": name, "from": start, "to": end, "faces": {}}
    for face, w, h in (("up", x, z), ("down", x, z), ("north", x, y), ("south", x, y), ("west", z, y), ("east", z, y)):
        mat = faces.get(face, skin)
        if mat is None:
            continue
        assert w <= 16 and h <= 16 and int(w) == w and int(h) == h, (name, face)
        u, v = tiles["off" if mat == "lamp" else mat]
        obj["faces"][face] = {"texture": "#lamp" if mat == "lamp" else "#body",
                              "uv": [u/4, v/4, (u+w)/4, (v+h)/4]}
    elements.append(obj)


# Two bent side rails and a braced base supporting the engine and alternator.
for x in (0, 15):
    part("skid", [x, 0, 1], [x+1, 1, 16], "rail", up="edge")
    for z in (1, 15):
        part("upright", [x, 1, z], [x+1, 15, z+1], "rail", up=None, down=None)
    part("handle", [x, 15, 1], [x+1, 16, 16], "rail", up="edge")
    part("tank saddle", [x, 11, 2], [x+1, 13, 15], "rail", north=None, south=None)
for z in (1, 15):
    part("crossbar", [1, 0, z], [15, 1, z+1], "rail", up="edge", east=None, west=None)
for x in (3, 11):
    part("bearer", [x, 0, 2], [x+2, 1, 15], "rail", up="edge", north=None, south=None)
    for z in (5, 9):
        part("mount", [x, 1, z], [x+2, 3, z+2], "steel", up=None, down=None)

# Axial drive, with a recessed copper band and a ventilated end bell on the west.
part("bell", [1, 3, 4], [2, 10, 12], "rail", west="fan", up="edge", east=None)
part("alternator", [2, 3, 4], [5, 10, 12], "steel", west=None, up="cast")
part("winding", [5, 4, 5], [7, 9, 11], "coil", east=None, west=None)
part("coupling", [7, 3, 4], [8, 10, 12], "edge", up="steel")
part("crankcase", [8, 3, 4], [14, 9, 12], "cast", north="cover", south="cover", west=None)
part("flywheel", [14, 3, 5], [15, 9, 11], "steel", east="crank", west=None)
part("head", [8, 9, 5], [14, 11, 11], "fins", down=None, up="steel")
part("switch", [1, 5, 2], [6, 9, 4], "rail", north="lamp", up="edge")

# Flush cable termination on the rear skin at (8, 8, 16). The exhaust stays inside the frame.
part("terminal plate", [1, 3, 15], [15, 12, 16], "edge", south="backplate", west=None, east=None)
part("plate return", [1, 11, 13], [12, 12, 15], "edge", south=None, west=None)
part("silencer", [12, 5, 12], [15, 10, 15], "edge", up="edge", south=None)
part("exhaust", [12, 10, 13], [15, 12, 15], "rail", down=None, south=None, up="pipe")
part("tank", [1, 12, 3], [15, 16, 13], "tank", up="paint", down="rail")

# Both lamp states share geometry. The on-state remaps only the light's material.
out = ROOT / "textures/block/magnet_generator.png"
atlas.save(out)
lit = atlas.copy()
u, v = tiles["off"]
for y in (1, 2):
    lit.putpixel((u+1, v+y), (255, 235, 134) if y == 1 else (250, 151, 47))
lit.save(out.with_name("magnet_generator_on.png"))
save("models/block/magnet_generator", {"parent": "minecraft:block/block", "textures": {
    "particle": ID, "body": ID, "lamp": ID}, "elements": elements})
save("models/block/magnet_generator_on", {"parent": ID, "textures": {"lamp": ID + "_on"}})
save("models/item/magnet_generator", {"parent": ID, "display": {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [.64, .64, .64]}}})
save("blockstates/magnet_generator", {"variants": {
    f"facing={face},lit={lit}": {"model": ID + ("_on" if lit == "true" else ""), "y": rot}
    for face, rot in zip(("north", "east", "south", "west"), (0, 90, 180, 270)) for lit in ("false", "true")}})
