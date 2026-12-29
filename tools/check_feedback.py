"""Validate advancement roots, bilingual UI text and positional sound assets."""
import json
import re
from pathlib import Path

MOD = "immersive_aeronautics"
MAIN = Path(__file__).resolve().parents[1] / "src/main"
ASSETS = MAIN / "resources/assets" / MOD
TREE = MAIN / "resources/data" / MOD / "advancement"


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def check():
    keys = set()
    nodes = {p.stem: read(p) for p in TREE.glob("*.json")}
    roots = {k for k, node in nodes.items() if "parent" not in node}
    assert roots == {"root", "moon"}, roots
    for name, node in nodes.items():
        display = node["display"]
        keys.update(display[field]["translate"] for field in ("title", "description"))
        visited = set()
        while name not in roots:
            assert name not in visited, f"Advancement cycle at {name}"
            visited.add(name)
            parent = nodes[name]["parent"]
            assert parent.startswith(MOD + ":"), parent
            name = parent.split(":")[1]
        assert "background" in nodes[name]["display"]

    sounds = read(ASSETS / "sounds.json")
    java = (MAIN / "java/com/immersiveaeronautics/registry/IASounds.java").read_text(encoding="utf-8")
    constants = java.split("enum IASounds {")[1].split(";")[0]
    assert set(sounds) == {s.lower() for s in re.findall(r"\b[A-Z_]+\b", constants)}, "Sound registry mismatch"
    for name, cue in sounds.items():
        keys.add(cue["subtitle"])
        assert cue["sounds"], name
        for sample in cue["sounds"]:
            namespace, path = sample["name"].split(":")
            assert namespace == MOD, name
            audio = (ASSETS / "sounds" / (path + ".ogg")).read_bytes()
            # In the Vorbis identification header, four version bytes precede channel count.
            header = audio.index(b"\x01vorbis", 0, 128)
            assert audio.startswith(b"OggS") and audio[header + 11] == 1, f"Expected mono Vorbis: {name}"

    for language in ("zh_cn", "en_us"):
        translations = read(ASSETS / "lang" / (language + ".json"))
        missing = sorted(k for k in keys if not translations.get(k, "").strip())
        assert not missing, f"{language}: {missing}"
    print(f"{len(nodes)} advancements, {len(sounds)} sound events, {len(keys)} bilingual keys")


if __name__ == "__main__":
    check()
