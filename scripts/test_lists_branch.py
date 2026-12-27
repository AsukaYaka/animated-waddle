# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""lists_branch.py 的单测 (不联网). 运行: python3 scripts/test_lists_branch.py"""
import os
import pathlib
import subprocess
import sys
import tempfile

sys.stdout.reconfigure(encoding="utf-8")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lists_branch as lb


def check(name, cond):
    assert cond, name
    print("ok", name)


def run(*args, cwd):
    return subprocess.run(["git", *args], cwd=cwd, check=True, capture_output=True).stdout.decode().strip()


with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
    remote, one, two = (pathlib.Path(tmp) / n for n in ("remote", "one", "two"))
    run("init", "-q", "--bare", str(remote), cwd=tmp)
    for d in (one, two):
        run("init", "-q", str(d), cwd=tmp)
        run("config", "user.name", "t", cwd=d)
        run("config", "user.email", "t@example.com", cwd=d)
        run("remote", "add", "origin", str(remote), cwd=d)

    def commit(where, name, content):
        lb.ROOT = where
        return lb.commit_files({name: content}, "m")

    def push(where):
        run("push", "-q", "origin", "lists", cwd=where)

    first = commit(one, "a.json", b"1")
    push(one)
    second = commit(two, "b.json", b"2")
    check("本地没有时从远端接着", run("rev-parse", "lists^", cwd=two) == first)
    push(two)
    third = commit(one, "c.json", b"3")
    check("本地落后时先快进, 别人改的留着", run("rev-parse", "lists^", cwd=one) == second and run("ls-tree", "--name-only", "lists", cwd=one).split() == ["a.json", "b.json", "c.json"])
    commit(one, "d.json", b"4")
    check("本地有没推的提交时接在它后面", run("rev-parse", "lists^", cwd=one) == third)
    commit(two, "e.json", b"5")
    push(two)
    try:
        commit(one, "f.json", b"6")
        raise AssertionError("应当停下")
    except SystemExit as e:
        check("两边都有新提交时停下", "都有" in str(e))
check("反斜杠路径只取文件名", lb.file_name("C:\\Users\\me\\endpoints.json") == "endpoints.json" and lb.file_name("/tmp/x/endpoints.json") == "endpoints.json")
print("全部通过")
