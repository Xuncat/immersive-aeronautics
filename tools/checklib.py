#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""构建前检查的共用零件。**不是**检查器本身（文件名不以 check_ 开头，不会被 check_all 收进去）。

一件事只做一次：路径常量、JSON 读取、git 跟踪状态、失败汇总。检查器只写下自己的判据。
"""
import json
import os
import subprocess
import sys

# 子进程打印 ✅/❌ 在 GBK 控制台会抛 UnicodeEncodeError ——
# 那时正是「检查失败、最需要看诊断」的时刻。强制 UTF-8，不可用就退回 replace。
for _stream in (sys.stdout, sys.stderr):
    try:
        _stream.reconfigure(encoding="utf-8", errors="replace")
    except (AttributeError, ValueError):
        pass

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets")
DATA = os.path.join(RES, "data")
NS = "immersive_aeronautics"

# 这些命名空间的内容不在本仓里（原版 / 前置模组），无法离线核对，
# 一律跳过而不是猜。要新增依赖时往这里加。
FOREIGN = {"minecraft", "c", "immersiveengineering", "immersivetechnology",
           "immersivepetroleum", "immersiveconvergence", "neoforge", "jei", "forge"}


def rel(path):
    try:
        return os.path.relpath(path, ROOT).replace(os.sep, "/")
    except ValueError:
        return path


def load_json(path):
    with open(path, "r", encoding="utf-8") as handle:
        return json.load(handle)


def iter_json(*parts):
    base = os.path.join(RES, *parts)
    if not os.path.isdir(base):
        return
    for directory, _, names in os.walk(base):
        for name in sorted(names):
            if name.endswith(".json"):
                yield os.path.join(directory, name)


def split_id(value):
    """'ns:path' -> ('ns', 'path')；没有冒号按 minecraft 处理。"""
    if ":" in value:
        namespace, path = value.split(":", 1)
        return namespace, path
    return "minecraft", value


_tracked = None


def tracked_files():
    """git 跟踪的文件集合。没有 git（或没装）时返回 None，调用方据此降级。"""
    global _tracked
    if _tracked is not None:
        return _tracked or None
    try:
        out = subprocess.run(["git", "-C", ROOT, "ls-files", "-z"],
                             capture_output=True, check=True).stdout.decode("utf-8", "replace")
        _tracked = {p for p in out.split("\0") if p}
    except (OSError, subprocess.CalledProcessError):
        _tracked = set()
    return _tracked or None


def ignored(path):
    """该路径是否被 .gitignore 挡住（构建产物、运行目录）。挡住的只警告不阻断。"""
    try:
        result = subprocess.run(["git", "-C", ROOT, "check-ignore", "-q", rel(path)],
                                capture_output=True)
        return result.returncode == 0
    except OSError:
        return False


class Report:
    """失败汇总。有任何一条 fail 就以 1 退出，让 gradle 红掉。"""

    def __init__(self, name):
        self.name = name
        self.failures = []
        self.warnings = []
        self.checks = 0

    def check(self):
        self.checks += 1

    def fail(self, message):
        self.failures.append(message)

    def warn(self, message):
        self.warnings.append(message)

    def finish(self):
        for message in self.warnings:
            print("WARN  " + message)
        for message in self.failures:
            print("FAIL  " + message)
        if self.failures:
            print("%s: %d / %d 项失败" % (self.name, len(self.failures), self.checks))
            return 1
        print("%s: ALL PASS (%d 项)" % (self.name, self.checks))
        return 0


def png_at(namespace, texture_path):
    return os.path.join(ASSETS, namespace, "textures", *texture_path.split("/")) + ".png"
