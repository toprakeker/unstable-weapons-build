#!/usr/bin/env python3
"""Validate ci/variants.json and print the GitHub Actions matrices.

    ci/plan.py [--only id1,id2] [--variants FILE]      # writes videos=, server=, jars= to $GITHUB_OUTPUT
    ci/plan.py --list                                   # human-readable list

videos: one entry per enabled variant ({"id", "name"}); server: one entry per platform x group of up to
UW_SERVER_GROUP (default 6) variants that have a server_test for that platform.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "lib"))
import mcserver as mc  # noqa: E402

FIRE_MODES = {"rod_cast", "rod_cast_reel", "use", "hold_use", "command", "steps"}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--variants", default=None)
    ap.add_argument("--list", action="store_true")
    a = ap.parse_args()
    data = mc.load_variants(a.variants)
    only = {s.strip() for s in a.only.replace(" ", ",").split(",") if s.strip()}
    unknown = only - {v["id"] for v in data["variants"]}
    if unknown:
        raise SystemExit(f"--only names unknown variants: {sorted(unknown)}")
    vids, per_platform = [], {"fabric": [], "paper": []}
    for v in data["variants"]:
        m = mc.merged(data, v)
        if m.get("fire", "rod_cast") not in FIRE_MODES:
            raise SystemExit(f"{v['id']}: fire must be one of {sorted(FIRE_MODES)}")
        if m.get("fire") == "command" and not m.get("fire_commands"):
            raise SystemExit(f"{v['id']}: fire=command needs fire_commands")
        if v.get("enabled", True) is False or (only and v["id"] not in only):
            continue
        waits = sum(int(s.get("ticks", 0)) for s in m.get("fire_steps", []) if s.get("op") == "wait")
        clip = (int(m.get("pre_ticks", 40)) + int(m.get("effect_ticks", 300)) + waits) / 20
        if not 6 <= clip <= 60:
            raise SystemExit(f"{v['id']}: clip would be {clip:.0f}s (keep pre_ticks+effect_ticks+fire_steps waits in 6-60 s)")
        if v.get("video", True):
            vids.append({"id": v["id"], "name": f"{v['weapon']} / {v['variant']}"})
        st = v.get("server_test")
        if st:
            for p in st.get("platforms", ["fabric", "paper"]):
                per_platform[p].append(v["id"])
    size = int(os.environ.get("UW_SERVER_GROUP", "6"))
    server = []
    for p, ids in per_platform.items():
        for i in range(0, len(ids), size):
            chunk = ids[i:i + size]
            server.append({"platform": p, "group": i // size + 1, "ids": ",".join(chunk)})
    if a.list:
        print(f"{data['_path']}: jars={data.get('jars', 'build')}")
        for x in vids:
            print(f"  video  {x['id']:28s} {x['name']}")
        for x in server:
            print(f"  server {x['platform']}#{x['group']}: {x['ids']}")
        return 0
    res = {"videos": json.dumps({"include": vids}), "server": json.dumps({"include": server}),
           "jars": data.get("jars", "build"), "video_count": str(len(vids)), "server_count": str(len(server))}
    for k, val in res.items():
        print(f"{k}={val}")
    if "GITHUB_OUTPUT" in os.environ:
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            for k, val in res.items():
                f.write(f"{k}={val}\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
