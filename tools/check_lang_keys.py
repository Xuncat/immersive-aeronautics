#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""语言表自洽：中英键集一致、值非空、被引用的翻译键真的存在、没有重复键。

为什么要它
----------
双语界面是这模组的卖点，而缺键的失败方式极其安静：实机把鼠标停在物品上，
才看到一行生硬的 key。JSON 不会报错，日志也不会响。

判据
----
1. en_us.json 与 zh_cn.json 的键集**完全相等**（两个方向都报）。
2. 每个值都是非空字符串。
3. 同一文件里出现重复键 → 失败（json 会静默保留最后一个，等于丢了一半翻译）。
4. data 里所有 {"translate": "..."} 引用必须能在 en_us 中找到。
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib

LANG = os.path.join(lib.ASSETS, lib.NS, "lang")


def no_duplicates(pairs):
    seen = {}
    for key, value in pairs:
        if key in seen:
            raise ValueError("重复键：%s" % key)
        seen[key] = value
    return seen


def load(name):
    path = os.path.join(LANG, name)
    with open(path, "r", encoding="utf-8") as handle:
        return json.load(handle, object_pairs_hook=no_duplicates)


def translations(node, found):
    if isinstance(node, dict):
        for key, value in node.items():
            if key == "translate" and isinstance(value, str):
                found.add(value)
            else:
                translations(value, found)
    elif isinstance(node, list):
        for value in node:
            translations(value, found)
    return found


def main():
    report = lib.Report("lang_keys")
    try:
        en = load("en_us.json")
        zh = load("zh_cn.json")
    except ValueError as error:
        report.fail("语言表读不动：%s" % error)
        return report.finish()

    for name, table in (("en_us.json", en), ("zh_cn.json", zh)):
        for key, value in table.items():
            report.check()
            if not isinstance(value, str) or not value.strip():
                report.fail("%s 的 %s 是空值" % (name, key))

    for key in sorted(set(en) - set(zh)):
        report.check()
        report.fail("zh_cn.json 缺键：%s" % key)
    for key in sorted(set(zh) - set(en)):
        report.check()
        report.fail("en_us.json 缺键：%s" % key)

    used = set()
    for path in lib.iter_json("data"):
        try:
            translations(lib.load_json(path), used)
        except ValueError as error:
            report.fail("%s 不是合法 JSON：%s" % (lib.rel(path), error))
    for key in sorted(used):
        report.check()
        if key not in en:
            report.fail("被引用但不存在的翻译键：%s" % key)
        if key not in zh:
            report.fail("被引用但没有中文的翻译键：%s" % key)
    return report.finish()


if __name__ == "__main__":
    sys.exit(main())
