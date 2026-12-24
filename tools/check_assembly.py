#!/usr/bin/env python3
"""核对工作台占格与一套航天服的两级用料。配方的真实匹配和装配机查询由 GameTest 验证。"""
from collections import Counter
from pathlib import Path

import checklib as lib


def ingredients(recipe):
    if "pattern" in recipe:
        return [recipe["key"][c] for row in recipe["pattern"] for c in row if c != " "]
    return recipe["ingredients"]


def main():
    report = lib.Report("assembly")
    recipes = {}
    for path in lib.iter_json("data", lib.NS, "recipe"):
        recipe = lib.load_json(path)
        if recipe["type"] not in {"minecraft:crafting_shaped", "minecraft:crafting_shapeless",
                                  "immersiveengineering:turn_and_copy"}:
            continue
        name = Path(path).stem
        recipes[name] = recipe
        inputs = ingredients(recipe)
        report.check()
        if len(inputs) == 9 and any(part != inputs[0] for part in inputs):
            report.fail(f"{lib.rel(path)} 混合材料占满九格，请按功能拆成配件再装配")
        elif 5 < len(inputs) < 9 and name != "aerospace_alloy_fence":
            report.warn(f"{lib.rel(path)} 占用 {len(inputs)} 格，请复核结构或批量生产的理由")

    # Only expand the two assembly stages. A plate or a roll of fabric is already a factory product.
    def materials(name):
        result = Counter()
        for part in ingredients(recipes[name]):
            key = part.get("item") or part.get("items") or part.get("tag")
            result[key.removeprefix(lib.NS + ":")] += 1
        return result

    components = Counter()
    for piece in ("space_helmet", "space_suit", "space_leggings", "space_boots"):
        components.update(materials(piece))
    report.check()
    if components != Counter(suit_liner=4, composite_plating=6, sealed_visor=1, oxygen_tank=1):
        report.fail(f"航天服配件与整套清单不一致 {components}")
        return report.finish()

    total = Counter()
    for part, count in components.items():
        batches, surplus = divmod(count, recipes[part]["result"].get("count", 1))
        report.check()
        if surplus:
            report.fail(f"{part} 无法整批配齐一套航天服")
        for material, quantity in materials(part).items():
            total[material] += quantity * batches
    support = lib.load_json(Path(lib.DATA) / lib.NS / "tags/item/suit_reinforcements.json")
    report.check()
    if set(support["values"]) != {f"{lib.NS}:aerospace_fabric", f"{lib.NS}:aramid_fabric"}:
        report.fail("内衬承力层应可选航空复合布或芳纶布")
    expected = Counter(suit_reinforcements=4, insulating_liner=8, plate_ptfe=8,
                       chemical_resistant_seal=7, ingot_titanium=3, reinforced_aviation_glass=1)
    expected["c:plates/aerospace_alloy"] = 6
    report.check()
    if total != expected:
        report.fail(f"整套航天服用料变化，增加 {total - expected}，减少 {expected - total}")
    print(f"工作台配方 {len(recipes)} 条")
    return report.finish()


if __name__ == "__main__":
    raise SystemExit(main())
