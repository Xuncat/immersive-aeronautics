#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""资源引用闭合：blockstate -> model -> texture，own 命名空间一环都不能缺。

为什么要它
----------
缺一个 model 或缺一张 png，游戏里表现为「紫黑格子」或整块不渲染，
而**编译通过、日志不响**——只有站到那个方块前面才看得见。
本轮刚手写了 13 个 blockstate、15 个方块模型、18 张方块贴图，正是这类错误的温床。

判据
----
1. blockstates/*.json：variants / multipart 里每个 model（含 multipart 的 apply 列表）
   在本命名空间内必须存在 assets/<ns>/models/<path>.json。
2. models/**：parent 若是本命名空间，必须存在；textures 里的引用：
   * "#key" —— 该 key 必须在本模型或其父链的 textures 里定义过；
   * "<ns>:<path>" —— 本命名空间必须是 assets/<ns>/textures/<path>.png；若不是 png 也要报。
3. 原版与前置模组的命名空间一律跳过（内容不在本仓，离线无法核对）。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib


def model_path(namespace, path):
    return os.path.join(lib.ASSETS, namespace, "models", *path.split("/")) + ".json"


def own(namespace):
    return namespace == lib.NS


def models_in_blockstate(document):
    """variants / multipart 里出现的所有 model 引用。"""
    found = []
    for key in ("variants", "multipart"):
        block = document.get(key)
        if not block:
            continue
        if key == "variants" and isinstance(block, dict):
            for value in block.values():
                for entry in (value if isinstance(value, list) else [value]):
                    if isinstance(entry, dict) and "model" in entry:
                        found.append(entry["model"])
        if key == "multipart" and isinstance(block, list):
            for part in block:
                apply = part.get("apply") if isinstance(part, dict) else None
                for entry in (apply if isinstance(apply, list) else [apply]):
                    if isinstance(entry, dict) and "model" in entry:
                        found.append(entry["model"])
    return found


def texture_keys(document, seen=None):
    """本模型及其父链里定义过的 texture key（只走本仓里的父模型）。"""
    seen = seen or set()
    keys = set((document.get("textures") or {}).keys())
    parent = document.get("parent")
    if parent:
        namespace, path = lib.split_id(parent)
        if own(namespace):
            target = model_path(namespace, path)
            if os.path.isfile(target) and target not in seen:
                seen.add(target)
                keys |= texture_keys(lib.load_json(target), seen)
    return keys


def main():
    report = lib.Report("asset_refs")
    model_cache = {}

    def load_model(namespace, path):
        target = model_path(namespace, path)
        if target not in model_cache:
            model_cache[target] = lib.load_json(target)
        return model_cache[target]

    # ① blockstate -> model
    for document in lib.iter_json("assets", lib.NS, "blockstates"):
        try:
            data = lib.load_json(document)
        except ValueError as error:
            report.fail("%s 不是合法 JSON：%s" % (lib.rel(document), error))
            continue
        for reference in models_in_blockstate(data):
            report.check()
            namespace, path = lib.split_id(reference)
            if not own(namespace):
                continue
            if not os.path.isfile(model_path(namespace, path)):
                report.fail("%s 引用的模型不存在 -> %s" % (lib.rel(document), reference))

    # ② model -> parent / textures
    for document in lib.iter_json("assets", lib.NS, "models"):
        try:
            data = lib.load_json(document)
        except ValueError as error:
            report.fail("%s 不是合法 JSON：%s" % (lib.rel(document), error))
            continue
        parent = data.get("parent")
        if parent:
            report.check()
            namespace, path = lib.split_id(parent)
            if own(namespace) and not os.path.isfile(model_path(namespace, path)):
                report.fail("%s 的父模型不存在 -> %s" % (lib.rel(document), parent))
        for key, value in (data.get("textures") or {}).items():
            report.check()
            if isinstance(value, str) and value.startswith("#"):
                if value[1:] not in texture_keys(data):
                    report.fail("%s 的 texture %s 指向未定义的 key %s"
                                % (lib.rel(document), key, value))
                continue
            if not isinstance(value, str):
                report.fail("%s 的 texture %s 不是字符串" % (lib.rel(document), key))
                continue
            namespace, path = lib.split_id(value)
            if not own(namespace):
                continue
            target = lib.png_at(namespace, path)
            if not os.path.isfile(target):
                report.fail("%s 的 texture %s 指向不存在的贴图 -> %s"
                            % (lib.rel(document), key, value))
    return report.finish()


if __name__ == "__main__":
    sys.exit(main())
