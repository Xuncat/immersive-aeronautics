#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""数据引用链闭合：配方 / 掉落表 / 标签 / 进度里点到的 id 和标签必须真的存在。

为什么要它
----------
「删了注册项忘了引用方」在这条线上崩在最难受的地方：进游戏直接炸在
Registry Loading: Unbound values。而 id 拼错一半是**什么都不发生**：
配方永远匹配不上、方块挖了不掉自己、标签少一项导致机器拒收。

判据
----
1. {"id": "ns:path"} / {"item": "ns:path"} 且 ns 是本模组 → 必须有对应的语言键
   （block./item./fluid./biome./dimension./entity. 之一），说明它确实注册过。
2. {"tag": "ns:path"} 且 ns 是本模组 → data/<ns>/tags/item|block|fluid/path.json 必须存在。
3. 标签文件 values 里的 "#ns:path" 是标签引用，裸 id 走第 1 条。稀土标签仅匹配稀土注册表。
4. 进度的 parent 必须存在；criteria 里 conditions.recipe 指向的配方必须存在。

原版与前置模组的命名空间一律跳过：内容不在本仓，离线核对不了，猜就是误报。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib

REGISTRY_KINDS = ("block", "item", "fluid", "biome", "dimension", "entity")
TAG_KINDS = ("item", "block", "fluid")


def registered_names(kinds=REGISTRY_KINDS):
    """语言键推出来的「本模组注册过的名字」。双语齐全本来就是硬要求，
    所以它同时也是注册表的离线代理。"""
    keys = lib.load_json(os.path.join(lib.ASSETS, lib.NS, "lang", "en_us.json")).keys()
    names = set()
    for key in keys:
        for kind in kinds:
            prefix = "%s.%s." % (kind, lib.NS)
            if key.startswith(prefix):
                name = key[len(prefix):]
                if name.endswith(".name"):
                    name = name[: -len(".name")]
                names.add(name)
    return names


def tag_file(name, kind_hint=None):
    kinds = (kind_hint,) if kind_hint else TAG_KINDS
    for kind in kinds:
        candidate = os.path.join(lib.DATA, lib.NS, "tags", kind, *name.split("/")) + ".json"
        if os.path.isfile(candidate):
            return candidate
    return None


def main():
    report = lib.Report("recipe_refs")
    known = registered_names()
    elements = registered_names(("rare_earth",))
    element_tags = os.path.join(lib.NS, "rare_earth")

    def check_id(ident, where, names=known):
        namespace, name = lib.split_id(ident)
        if namespace != lib.NS:
            return
        report.check()
        if name not in names:
            report.fail("%s 引用的 %s 没有语言键（未注册或拼错）" % (where, ident))

    def check_tag(reference, where, kind_hint=None):
        namespace, name = lib.split_id(reference)
        if namespace != lib.NS:
            return
        report.check()
        if not tag_file(name, kind_hint):
            report.fail("%s 引用的标签不存在 -> %s" % (where, reference))

    def walk(node, where):
        if isinstance(node, dict):
            for key, value in node.items():
                if key in ("id", "item") and isinstance(value, str):
                    check_id(value, where)
                elif key == "tag" and isinstance(value, str):
                    check_tag(value, where)
                else:
                    walk(value, where)
        elif isinstance(node, list):
            for value in node:
                walk(value, where)

    for namespace in (lib.NS, "minecraft", "immersiveengineering", "immersivetechnology", "c"):
        for path in lib.iter_json("data", namespace):
            where = lib.rel(path)
            try:
                data = lib.load_json(path)
            except ValueError as error:
                report.fail("%s 不是合法 JSON：%s" % (where, error))
                continue
            walk(data, where)
            if "tags" in path.replace(os.sep, "/").split("/"):
                is_element = os.path.join("tags", element_tags) + os.sep in path
                for entry in (data.get("values") or []) if isinstance(data, dict) else []:
                    if not isinstance(entry, str):
                        continue
                    if entry.startswith("#"):
                        check_tag(entry[1:], where, element_tags if is_element else None)
                    else:
                        check_id(entry, where, elements if is_element else known)

    for path in lib.iter_json("data", lib.NS, "advancement"):
        try:
            data = lib.load_json(path)
        except ValueError as error:
            report.fail("%s 不是合法 JSON：%s" % (lib.rel(path), error))
            continue
        where = lib.rel(path)
        parent = data.get("parent")
        if isinstance(parent, str) and lib.split_id(parent)[0] == lib.NS:
            report.check()
            name = lib.split_id(parent)[1]
            if not os.path.isfile(os.path.join(lib.DATA, lib.NS, "advancement",
                                               *name.split("/")) + ".json"):
                report.fail("%s 的 parent 不存在 -> %s" % (where, parent))
        for criterion in (data.get("criteria") or {}).values():
            recipe = ((criterion or {}).get("conditions") or {}).get("recipe")
            if isinstance(recipe, str) and lib.split_id(recipe)[0] == lib.NS:
                report.check()
                name = lib.split_id(recipe)[1]
                if not os.path.isfile(os.path.join(lib.DATA, lib.NS, "recipe",
                                                   *name.split("/")) + ".json"):
                    report.fail("%s 的判据指向不存在的配方 -> %s" % (where, recipe))
    return report.finish()


if __name__ == "__main__":
    sys.exit(main())
