#!/usr/bin/env python3
"""Merge QA results (command_tree.py / globals_test.py JSON, Fabric + Paper) into one markdown report.

usage: qa_report.py <out.md> <result.json> [<result.json> ...] [--title "..."] [--note "..."]
Failures are grouped by owning area (guessed from the command path) with the exact command to reproduce.
"""
from __future__ import annotations

import argparse
import json
import re
from collections import defaultdict
from pathlib import Path

AREAS = [
    (r"^oconfig\b", "globals (/oconfig)"),
    (r"^orbital settings systems osc (nuke|stab|explosion|damage|power)", "patterns (OSC settings)"),
    (r"^orbital (give|link|rods|permissions|settings (feedback|durability|displayName|preset|list|reset))", "rods / core"),
    (r"^orbital (strike|wolf|thorns|nullTotem|nullify|magazine|debug|wither|boss|mafia)", "weapons"),
    (r"^orbital settings systems", "weapons (system settings)"),
    (r"^orbital", "orbital (other)"),
]


def area(cmd: str) -> str:
    for rx, name in AREAS:
        if re.search(rx, cmd):
            return name
    return "other"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("inputs", nargs="+")
    ap.add_argument("--title", default="QA report: /orbital + /oconfig on Fabric and Paper 1.21.11")
    ap.add_argument("--note", action="append", default=[])
    a = ap.parse_args()
    lines = [f"# {a.title}", ""] + [f"{n}  " for n in a.note] + [""]
    summary = []
    groups: dict[str, list[str]] = defaultdict(list)
    for p in a.inputs:
        d = json.loads(Path(p).read_text())
        plat = d.get("platform", "?")
        res = d.get("results", [])
        if "checks" in d:  # command tree
            summary.append(f"| {plat} | command tree | {d.get('paths', '?')} paths, {d['checks']} checks | {d['failed']} |")
            for r in res:
                if r["ok"]:
                    continue
                cmd = r["command"]
                out = " | ".join(x[-170:] for x in r.get("out", [])[-2:]).replace("`", "'")
                groups[area(cmd)].append(f"- [{plat}] **{r['kind']}** `/{cmd}` -> {r['why']}" + (f"  \n  output: `{out}`" if out else ""))
        else:  # globals_test
            summary.append(f"| {plat} | globals (real players) | {d.get('passed', 0) + d.get('failed', 0)} checks | {d.get('failed', 0)} |")
            for r in res:
                if not r["ok"]:
                    groups["globals (/oconfig)"].append(f"- [{plat}] **globals_test** {r['test']}: {r['detail'][:300]}")
    lines += ["| platform | suite | size | failures |", "|---|---|---|---|"] + summary + [""]
    if not groups:
        lines.append("No failures.")
    for g in sorted(groups):
        lines += [f"## {g}", ""] + groups[g] + [""]
    Path(a.out).write_text("\n".join(lines) + "\n")
    print(f"wrote {a.out}: {sum(len(v) for v in groups.values())} failures")


if __name__ == "__main__":
    main()
