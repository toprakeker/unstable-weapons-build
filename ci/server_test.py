#!/usr/bin/env python3
"""Server fire tests: boot a Fabric or Paper 1.21.11 server with the built jar(s), fire every variant that has a
`server_test` for this platform at its own spot of a flat world, check the expectations, and fail on any
exception in the server log.

    ci/server_test.py --platform fabric|paper --jars dist [--ids a,b,c] [--out ci-out/server-fabric]

Each variant runs at x = 300 * n (z = 0, ground y = 56); `{x} {y} {z}` in the commands is that spot.
`expect` entries are `execute ...` tests polled once a second until they pass (`min` = count needed, default 1)
or `within_s` runs out.
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "lib"))
import mcserver as mc  # noqa: E402


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--platform", required=True, choices=["fabric", "paper"])
    ap.add_argument("--jars", default="dist")
    ap.add_argument("--ids", default="")
    ap.add_argument("--variants", default=None)
    ap.add_argument("--out", default=None)
    a = ap.parse_args()

    data = mc.load_variants(a.variants)
    want = {i for i in a.ids.split(",") if i}
    tests = []
    for v in data["variants"]:
        st = v.get("server_test")
        if not st or v.get("enabled", True) is False:
            continue
        if a.platform not in st.get("platforms", ["fabric", "paper"]):
            continue
        if want and v["id"] not in want:
            continue
        tests.append(v)
    out = Path(a.out or mc.ROOT / "ci-out" / f"server-{a.platform}")
    out.mkdir(parents=True, exist_ok=True)
    if not tests:
        print(f"no server tests for {a.platform} in this group")
        (out / "results.json").write_text("[]")
        return 0

    sdir = Path(mc.CACHE.parent / f"uw-server-{a.platform}")
    cmd = mc.prepare_server(a.platform, sdir, Path(a.jars), view_distance=4)
    if a.platform == "fabric":  # extra server mods a variant needs (e.g. Carpet fake players), see ci/README.md
        for m in {m["file"]: m for v in tests for m in v.get("server_mods", [])}.values():
            shutil.copy(mc.download(m["url"], mc.CACHE / m["file"], m.get("sha256")), sdir / "mods")
    srv = mc.Server(sdir, cmd)
    results = []
    failed = False
    try:
        srv.start()
        for c in mc.WORLD_SETUP:
            srv.send(c)
        time.sleep(2)
        for n, v in enumerate(tests, start=1):
            target = (300 * n, mc.SURFACE_Y, 0)
            st = v["server_test"]
            x = target[0]
            res = {"id": v["id"], "platform": a.platform, "target": target, "checks": [], "ok": True}
            print(f"=== {v['id']} at {target}", flush=True)
            srv.send(f"forceload add {x - 96} -96 {x + 96} 96")
            time.sleep(st.get("load_s", 6))
            # the spot must be ground before firing
            pre = srv.query(f"execute if block {x} {mc.SURFACE_Y} 0 minecraft:grass_block")
            if not pre:
                res["checks"].append({"check": "ground present before fire", "ok": False})
                res["ok"] = False
            since = srv.mark()
            for c in st.get("setup", []) + st["run"]:
                if c.startswith("sleep "):  # pseudo command: wait N seconds (fake players spawning, chunks)
                    time.sleep(float(c.split()[1]))
                    continue
                if c.startswith("wait-log "):  # pseudo command: wait until the server logged this text (this variant)
                    srv.wait_for(re.escape(mc.fill(c[len("wait-log "):], target)), float(st.get("wait_log_s", 1800)), since)
                    continue
                srv.send(mc.fill(c, target))
            for e in st.get("expect", []):
                q = mc.fill(e["run"], target)
                need = e.get("min", 1)
                end = time.time() + e.get("within_s", 30)
                best = 0
                while True:
                    try:
                        best = max(best, srv.query(q))
                    except TimeoutError:
                        pass
                    if best >= need or time.time() > end:
                        break
                    time.sleep(1)
                ok = best >= need
                res["checks"].append({"check": q, "need": need, "got": best, "ok": ok})
                print(f"  {'PASS' if ok else 'FAIL'} {q} -> {best} (need {need})", flush=True)
                res["ok"] &= ok
            for e in st.get("expect_log", []):  # regex that must appear in the server log after this test started
                pat = mc.fill(e["log"], target)
                if "count" in e:  # exactly this many matching lines, counted `within_s` seconds from now
                    time.sleep(float(e.get("within_s", 5)))
                    with srv.lock:
                        hits = [ln for ln in srv.lines[since:] if re.search(pat, ln)]
                    ok = len(hits) == int(e["count"])
                    res["checks"].append({"check": "log count: " + pat, "need": int(e["count"]), "got": len(hits), "ok": ok})
                    print(f"  {'PASS' if ok else 'FAIL'} log /{pat}/ x{len(hits)} (need exactly {e['count']})", flush=True)
                    res["ok"] &= ok
                    continue
                try:
                    hit = srv.wait_for(pat, float(e.get("within_s", 30)), since)
                    ok = True
                    print(f"  log: {hit.string.strip()[-300:]}", flush=True)
                except TimeoutError:
                    ok = False
                res["checks"].append({"check": "log: " + pat, "need": 1, "got": int(ok), "ok": ok})
                print(f"  {'PASS' if ok else 'FAIL'} log /{pat}/", flush=True)
                res["ok"] &= ok
            time.sleep(st.get("settle_s", 5))
            for c in st.get("teardown", []):  # put back global settings the test changed
                srv.send(mc.fill(c, target))
            srv.send(f"forceload remove {x - 96} -96 {x + 96} 96")
            results.append(res)
            failed |= not res["ok"]
    except Exception as e:  # noqa: BLE001
        print(f"ERROR {e}", flush=True)
        failed = True
        results.append({"error": str(e)})
    finally:
        rc = srv.stop()
        print(f"server exit {rc}")
    for name in ("logs/latest.log", "console.log"):
        if (sdir / name).exists():
            shutil.copy(sdir / name, out / Path(name).name)
    bad = mc.scan_log(sdir / "logs" / "latest.log", data.get("log_ignore"))
    if bad:
        print("EXCEPTIONS/ERRORS in latest.log:")
        print("\n".join(bad[:80]))
        failed = True
    (out / "results.json").write_text(json.dumps({"results": results, "log_errors": bad}, indent=1))
    summary = "\n".join(f"| {a.platform} | {r.get('id', '?')} | {'pass' if r.get('ok') else 'FAIL'} | "
                        + "; ".join(f"{c.get('got', '')}/{c.get('need', '')}" for c in r.get("checks", [])) + " |"
                        for r in results)
    if "GITHUB_STEP_SUMMARY" in __import__("os").environ:
        with open(__import__("os").environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write(f"### Server tests ({a.platform})\n\n| platform | variant | result | counts |\n|---|---|---|---|\n"
                    + summary + f"\n\nlog errors: {len(bad)}\n")
    print("FAILED" if failed else "ALL PASSED")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
