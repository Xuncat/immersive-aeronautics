"""Check the IE manual index, local links and crafting illustrations in both languages."""
import json
import re
from pathlib import Path

from checklib import ASSETS, DATA, NS, Report


def main():
    report = Report("Engineer’s Manual")
    root = Path(ASSETS) / NS / "manual"
    index = Path(ASSETS) / "immersiveengineering/manual/autoload.json"
    entries = json.loads(index.read_text(encoding="utf-8"))[NS + ":aeronautics"]["entry_list"]
    names = [e["source"].removeprefix(NS + ":") for e in entries]
    if len(set(names)) != len(entries):
        report.fail("duplicate manual entry")
    for folder, suffix in [(root, "*.json"), (root / "zh_cn", "*.txt"), (root / "en_us", "*.txt")]:
        report.check()
        differences = set(names) ^ {p.stem for p in folder.glob(suffix)}
        if differences:
            report.fail(f"{folder} does not match the index: {sorted(differences)}")

    for name in names:
        config = root / (name + ".json")
        if not config.exists():
            continue
        elements = json.loads(config.read_text(encoding="utf-8"))
        for element in elements.values():
            if element["type"] == "crafting" and element["recipe"].startswith(NS + ":"):
                report.check()
                recipe = element["recipe"].split(":", 1)[1]
                if not (Path(DATA) / NS / "recipe" / (recipe + ".json")).is_file():
                    report.fail(f"{name}: missing recipe {recipe}")
        for language in ("zh_cn", "en_us"):
            path = root / language / (name + ".txt")
            if not path.exists():
                continue
            report.check()
            text = path.read_text(encoding="utf-8")
            if len(text.splitlines()) < 3 or any(not page.strip() for page in text.split("<np>")):
                report.fail(f"{path}: missing title, subtitle, or page text")
            anchors = set(re.findall(r"<&([^>]+)>", text))
            if anchors != set(elements) - {"start"}:
                report.fail(f"{path}: illustration anchors do not match {config.name}")
            for target in re.findall(r"<link;" + NS + r":([^;>]+);", text):
                if target not in names:
                    report.fail(f"{path}: unknown chapter {target}")
    return report.finish()


if __name__ == "__main__":
    raise SystemExit(main())
