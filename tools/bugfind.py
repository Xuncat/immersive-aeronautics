#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""在 BUG 台账里按关键词找历史坑。多词是「都要命中」（AND），不区分大小写。

用法
----
    python tools/bugfind.py 桶 名称
    python tools/bugfind.py 注册项        # 只给一个词就是单条 AND
    python tools/bugfind.py --open 延迟   # 只看未修的条目

为什么不做成脚本自动接进 check：这是给人用的检索器，不是门禁。
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib

LEDGER = os.path.join(lib.ROOT, "docs", "bug-log.md")


def entries(text):
    lines = text.splitlines()
    marks = [(index, int(match.group(1)))
             for index, line in enumerate(lines)
             for match in [re.match(r"^# bug#(\d+)\s*$", line.strip())] if match]
    for position, (start, number) in enumerate(marks):
        end = marks[position + 1][0] if position + 1 < len(marks) else len(lines)
        yield number, "\n".join(lines[start:end]).strip()


def main():
    arguments = [item for item in sys.argv[1:]]
    open_only = "--open" in arguments
    keywords = [item.lower() for item in arguments if not item.startswith("--")]
    if not os.path.isfile(LEDGER):
        print("找不到 docs/bug-log.md")
        return 1
    with open(LEDGER, "r", encoding="utf-8") as handle:
        text = handle.read()

    hits = 0
    for number, body in entries(text):
        lowered = body.lower()
        if open_only and "状态：已修" in body:
            continue
        if keywords and not all(word in lowered for word in keywords):
            continue
        hits += 1
        print(body)
        print()
    scope = "未修的" if open_only else "全部"
    print("命中 %d 条（%s，关键词：%s）" % (hits, scope, " ".join(keywords) or "无"))
    return 0 if hits else 0


if __name__ == "__main__":
    sys.exit(main())
