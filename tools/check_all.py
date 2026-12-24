#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""构建前检查统一入口。

把 tools/ 下所有 check_*.py 跑一遍，任何一条失败就整体 exit 1，
让 gradle 的 check/build 直接红掉 —— 而不是等到实机才发现。

约定
----
* 文件名 tools/check_*.py 自动纳入（新增检查只要按这个名字放进去）
* 每个脚本退出码 0 = 通过，非 0 = 失败
* 单条超时 300 秒

用法
----
    python tools/check_all.py            # 跑全部
    python tools/check_all.py --list     # 只列出来
    python tools/check_all.py --only doc_refs,lang_keys
    python tools/check_all.py -v         # 失败时打印完整输出
"""
import argparse
import os
import subprocess
import sys
import time

for _stream in (sys.stdout, sys.stderr):
    try:
        _stream.reconfigure(encoding="utf-8", errors="replace")
    except (AttributeError, ValueError):
        pass

HERE = os.path.dirname(os.path.abspath(__file__))
TIMEOUT = 300


def discover():
    return sorted(name for name in os.listdir(HERE)
                  if name.startswith("check_") and name.endswith(".py") and name != "check_all.py")


def run_one(script):
    env = dict(os.environ)
    env["PYTHONIOENCODING"] = "utf-8"
    started = time.time()
    try:
        result = subprocess.run([sys.executable, os.path.join(HERE, script)],
                                capture_output=True, text=True, encoding="utf-8",
                                errors="replace", env=env, timeout=TIMEOUT)
        return result.returncode == 0, (result.stdout or "") + (result.stderr or ""), time.time() - started
    except subprocess.TimeoutExpired:
        return False, "超时（>%d 秒）" % TIMEOUT, time.time() - started


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--list", action="store_true")
    parser.add_argument("--only", default="")
    parser.add_argument("-v", "--verbose", action="store_true")
    args = parser.parse_args()

    scripts = discover()
    if args.only:
        wanted = {item.strip() + ".py" for item in args.only.split(",") if item.strip()}
        scripts = [name for name in scripts if name in wanted]
    if args.list:
        print("会被跑 %d 个：%s" % (len(scripts), ", ".join(scripts)))
        return 0
    if not scripts:
        print("没有找到任何 check_*.py —— 这本身就是异常，检查目录是否对")
        return 1

    failures = []
    for script in scripts:
        ok, output, seconds = run_one(script)
        print("[%s] %-26s %5.1fs" % ("PASS" if ok else "FAIL", script, seconds))
        if not ok:
            failures.append((script, output))

    print("-" * 60)
    if failures:
        print("构建前检查失败 %d / %d" % (len(failures), len(scripts)))
        for script, output in failures:
            print("")
            print("===== %s =====" % script)
            lines = output.strip().splitlines()
            print("\n".join(lines if args.verbose else lines[-25:]))
            if not args.verbose and len(lines) > 25:
                print("（只显示最后 25 行，要看全部加 -v）")
        return 1
    print("构建前检查全部通过（%d 个）" % len(scripts))
    return 0


if __name__ == "__main__":
    sys.exit(main())
