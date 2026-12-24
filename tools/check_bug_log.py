#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""BUG 台账的格式与可追溯性。

为什么要它
----------
台账的价值全在「一条一个坑 + 编号只增不改 + 根因写清楚」。这三件事全靠人守的话，
半年后就会变成一堆「症状：某机器没反应 / 根因：已修复」—— 等于没有台账。
所以把能机械核对的部分钉住：编号连续、四段齐全、来源可点。

判据
----
1. `docs/bug-log.md` 里每条 `# bug#N` 的编号必须是 1..N 连续递增、不许重复。
2. 每条必须有且只有一个 `症状：` / `根因：` / `修法：` / `来源：`，且冒号后有内容。
3. `来源：` 里点到的仓库路径必须真的存在（文档或源码都行）。
4. `根因` 不许写成「已修复」「已修」「无」「不详」这类空话 —— 那一栏是台账的全部价值。
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib

LEDGER = os.path.join(lib.ROOT, "docs", "bug-log.md")
HEADINGS = ("症状", "根因", "修法", "来源")
EMPTY_EXCUSES = {"已修复", "已修", "无", "不详", "未记录", "略", "-"}
PATH = re.compile(r"[\w./\u4e00-\u9fa5-]+/[\w./\u4e00-\u9fa5-]+")


def entries(text):
    lines = text.splitlines()
    marks = [(index, int(match.group(1)))
             for index, line in enumerate(lines)
             for match in [re.match(r"^# bug#(\d+)\s*$", line.strip())] if match]
    for position, (start, number) in enumerate(marks):
        end = marks[position + 1][0] if position + 1 < len(marks) else len(lines)
        yield number, lines[start + 1:end]


def main():
    report = lib.Report("bug_log")
    if not os.path.isfile(LEDGER):
        report.fail("找不到 docs/bug-log.md")
        return report.finish()
    with open(LEDGER, "r", encoding="utf-8") as handle:
        text = handle.read()

    found = list(entries(text))
    if not found:
        report.fail("台账里一条 # bug#N 都没有")
        return report.finish()

    numbers = [number for number, _ in found]
    report.check()
    expected = list(range(1, len(numbers) + 1))
    if numbers != expected:
        report.fail("编号必须从 1 连续递增且不重复，实际为 %s" % numbers[:12] + ("…" if len(numbers) > 12 else ""))

    for number, body in found:
        fields = {}
        for line in body:
            for name in HEADINGS:
                if line.startswith(name + "："):
                    if name in fields:
                        report.fail("bug#%d 的 %s 出现了两次" % (number, name))
                    fields[name] = line[len(name) + 1:].strip()
        for name in HEADINGS:
            report.check()
            if name not in fields:
                report.fail("bug#%d 缺 %s：" % (number, name))
            elif not fields[name]:
                report.fail("bug#%d 的 %s 是空的" % (number, name))
        root_cause = fields.get("根因", "")
        if root_cause in EMPTY_EXCUSES:
            report.fail("bug#%d 的根因写成了「%s」" % (number, root_cause))
        source = fields.get("来源", "")
        for token in re.split(r"[\s，,；;、（）()]+", source):
            token = token.strip().rstrip("。")
            if not token or token.startswith("http") or "/" not in token:
                continue
            if not PATH.search(token):
                continue
            report.check()
            if not os.path.exists(os.path.join(lib.ROOT, token)):
                report.fail("bug#%d 的来源路径不存在 -> %s" % (number, token))
    return report.finish()


if __name__ == "__main__":
    sys.exit(main())
