#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""文档引用必须是活的：目标存在，而且真的进了库。

为什么要它
----------
2026-12-17 体检：docs/验证 下 22 篇报告里被引用的 81 张图**不在 Git 里**
（盘上 183 个证据文件，只跟踪了 19 个），README 直接链接的第二十批.md 也从未提交。
文档自己不会报错，clone 下来图全裂，而验收报告的价值恰恰在这些证据上。

判据
----
1. 扫 README.md 与 docs/**/*.md 的 Markdown 链接与图片：[文字](target)。
2. 跳过 http(s)、mailto、纯锚点 #x。
3. 目标相对所在文件解析，去掉 #锚点；必须存在于磁盘 → 否则「断链」。
4. 存在但**没进 Git**（且不是 .gitignore 挡住的构建产物）→ 也失败：
   那种文件在新克隆里不存在，等于断链。
5. 被 .gitignore 挡住的目标（build/libs/*.jar 之类）只记 WARN —— 它们本来就该重新生成。
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import checklib as lib

LINK = re.compile(r"\]\(\s*(<[^>]*>|[^)\s]+)")
SKIP = ("http://", "https://", "mailto:", "ftp://", "data:", "file://")
# 行号引用：FactoryMachineTests.java:52 → 只核对 .java 那一半
LINE = re.compile(r"^(.*?):(\d+)(?:-\d+)?$")


def documents():
    yield os.path.join(lib.ROOT, "README.md")
    for directory, _, names in os.walk(os.path.join(lib.ROOT, "docs")):
        for name in sorted(names):
            if name.endswith(".md"):
                yield os.path.join(directory, name)


def main():
    report = lib.Report("doc_refs")
    tracked = lib.tracked_files()
    if tracked is None:
        report.warn("没有 git 或不在仓库里：只查存在性，不查是否入库")
    ignored_targets = set()

    for document in documents():
        if not os.path.isfile(document):
            continue
        with open(document, "r", encoding="utf-8", errors="replace") as handle:
            text = handle.read()
        for match in LINK.finditer(text):
            target = match.group(1).strip()
            if target.startswith("<") and target.endswith(">"):
                target = target[1:-1].strip()
            if not target or target.startswith(SKIP) or target.startswith("#"):
                continue
            target = target.split("#", 1)[0].strip()
            if not target:
                continue
            resolved = os.path.normpath(os.path.join(os.path.dirname(document), target))
            if not os.path.exists(resolved):
                line_reference = LINE.match(target)
                if line_reference:
                    target = line_reference.group(1)
                    resolved = os.path.normpath(os.path.join(os.path.dirname(document), target))
            report.check()
            if not os.path.exists(resolved):
                # 指向 build/ 产物的链接：产物本来就不进库，新克隆里必然不存在。
                # 这是**已知欠账**（每批的 jar 链接），只提醒不阻断 —— 要真修得改成
                # 「不链接产物」或把产物入库，那是另一个决定。
                if lib.ignored(resolved):
                    ignored_targets.add(lib.rel(resolved))
                    continue
                where = lib.rel(document)
                line = text.count("\n", 0, match.start()) + 1
                report.fail("%s:%d 断链 -> %s" % (where, line, target))
                continue
            if tracked is None:
                continue
            relative = lib.rel(resolved)
            if relative.startswith(".."):
                continue
            if relative in tracked:
                continue
            if lib.ignored(resolved):
                ignored_targets.add(relative)
                continue
            where = lib.rel(document)
            line = text.count("\n", 0, match.start()) + 1
            report.fail("%s:%d 目标未入库（新克隆会断） -> %s" % (where, line, relative))

    if ignored_targets:
        examples = "、".join(sorted(ignored_targets)[:3])
        report.warn("%d 个链接指向 Git 忽略的产物（build/*.jar、run/*），新克隆里不存在，只警告：%s …"
                    % (len(ignored_targets), examples))
    return report.finish()


if __name__ == "__main__":
    sys.exit(main())
