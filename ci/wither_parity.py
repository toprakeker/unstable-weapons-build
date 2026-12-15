#!/usr/bin/env python3
"""Wither cannon parity: Orbital Wither Cannon 1.0.8 (the released jar) vs Unstable Weapons, same settings.

    python3 ci/wither_parity.py --platform fabric|paper --jars dist --old <OrbitalWitherCannon jar> --out ci-out/parity

Two fresh flat 1.21.11 servers, one after the other: one with the old mod only, one with Unstable Weapons only.
Both get the SAME Wither Cannon config file (config/withercannon.json / plugins/WitherCannon/config.yml): the old
mod reads it, Unstable Weapons imports it once (the migration; checked in its own config file). Then every scenario
fires at its own spot with `withercannon fire x y z <radius> <shots>` / `orbital wither fire x y z <radius> <shots>`
and is measured the same way on both servers:

  - the strike's own log line (copied code on both sides): salvos, skulls exploded, extra blasts, salvo interval,
    first impact tick, total ticks
  - skulls per salvo = exploded / salvos, checked against 1500 * (radius / 57)^2 (Wither Cannon density rule)
  - blocks destroyed: air blocks below the surface around the spot (counted with `fill ... replace air`)
  - spread: how far from the target the surface (grass layer) was blown away, along x and z (both sides);
    the rim skulls land at the radius, their blasts (own + extra) reach some blocks further

Exact on both sides: salvos, skulls exploded, extra blasts, salvo interval, first impact tick. Explosions are random
in vanilla, so blocks destroyed may differ by 10 % and the spread by 3 blocks. Also asserted: salvos = shots and
the spread follows the radius (scenarios with different radius / shots give different strikes).
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "lib"))
import mcserver  # noqa: E402

Y = mcserver.SURFACE_Y  # grass at y=56, the strike point is the top face (y=57)
# config of the law lobby backend (tuned values) except radius / shots, which every scenario passes itself
WC_CONFIG = {"shots": 10, "skulls": 1500, "radius": 57.0, "flightTicks": 20, "maxLiveSkulls": 15000,
             "extraBlastPower": 4.0, "range": 400.0}
# (id, x, radius arg, shots arg); radius / shots 0 = the config value, like /withercannon fire
SCENARIOS = [
    ("r20-s3", 0, 20, 3),
    ("r35-s2", 600, 35, 2),
    ("default-r57-s1", 1200, 0, 1),
]
DONE = re.compile(r"wither cannon strike done(?: \(\w+\))?: (\d+) salvos, (?:(\d+) skulls spawned, )?(\d+) (?:skulls )?exploded "
                  r"\((\d+) extra blasts\), (\d+) left their lane.*?first impact at tick (-?\d+), salvo interval (\d+) ticks, "
                  r"total (\d+) ticks")
FILLED = re.compile(r"Successfully filled (\d+) block|No blocks were filled|filled (\d+) block")


def radius_of(r: float) -> float:
    return WC_CONFIG["radius"] if r <= 0 else max(4.0, r)


def skulls_for(r: float) -> int:
    ref = WC_CONFIG["radius"]
    return int(max(20, min(2500, round(WC_CONFIG["skulls"] * (r / ref) * (r / ref)))))


def fill_count(srv: mcserver.Server, x1, y1, z1, x2, y2, z2, block="minecraft:glass") -> int:
    since = srv.mark()
    srv.send(f"fill {x1} {y1} {z1} {x2} {y2} {z2} {block} replace minecraft:air")
    m = srv.wait_for(r"Successfully filled (\d+) block|No blocks were filled|[Tt]oo many blocks", 30, since)
    if "oo many" in m.group(0):
        raise SystemExit(f"fill too large: {x1} {y1} {z1} {x2} {y2} {z2}")
    return int(m.group(1)) if m.group(1) else 0


def measure(srv: mcserver.Server, x: int, reach: int) -> dict:
    """Spread along x / z on the grass layer, then blocks destroyed below the surface."""
    lo, hi = -reach, reach
    # rows on the grass layer (y=Y): one fill per x row -> count of removed surface blocks in that row
    rows_x = {dx: fill_count(srv, x + dx, Y, lo, x + dx, Y, hi) for dx in range(lo, hi + 1)}
    # columns on the dirt layer just below (y=Y-1) per z, so the x rows above do not hide them
    rows_z = {dz: fill_count(srv, x + lo, Y - 1, dz, x + hi, Y - 1, dz) for dz in range(lo, hi + 1)}
    surface = sum(rows_x.values())
    dirt_layer = sum(rows_z.values())
    deep = 0
    step = 16
    for ax in range(lo, hi + 1, step):
        for az in range(lo, hi + 1, step):
            deep += fill_count(srv, x + ax, Y - 40, az, x + min(hi, ax + step - 1), Y - 2, min(hi, az + step - 1))

    def extent(rows: dict) -> dict:
        hit = [d for d, n in rows.items() if n > 0]
        return {"min": min(hit) if hit else 0, "max": max(hit) if hit else 0}

    ex, ez = extent(rows_x), extent(rows_z)
    spread = max(abs(ex["min"]), ex["max"], abs(ez["min"]), ez["max"])
    return {"blocks_destroyed": surface + dirt_layer + deep, "surface_removed": surface, "spread": spread,
            "extent_x": ex, "extent_z": ez}


def run_side(side: str, platform: str, jars_dir: Path, out: Path) -> dict:
    sdir = out / f"{platform}-{side}"
    cmd = mcserver.prepare_server(platform, sdir, jars_dir, view_distance=4)
    port = os.environ.get("UW_PARITY_PORT")  # local runs next to other servers; CI keeps 25565
    if port:
        props = sdir / "server.properties"
        props.write_text(props.read_text().replace("server-port=25565", f"server-port={port}"))
    if platform == "fabric":
        (sdir / "config").mkdir(exist_ok=True)
        (sdir / "config" / "withercannon.json").write_text(json.dumps(WC_CONFIG, indent=2))
    else:
        d = sdir / "plugins" / "WitherCannon"
        d.mkdir(parents=True, exist_ok=True)
        (d / "config.yml").write_text("".join(f"{k}: {v}\n" for k, v in WC_CONFIG.items()))
    srv = mcserver.Server(sdir, cmd)
    res: dict = {"side": side, "scenarios": {}}
    try:
        srv.start()
        for c in mcserver.WORLD_SETUP:
            srv.send(c)
        if side == "uw":
            res["uw_config"] = uw_config(sdir, platform)
        for sid, x, r, shots in SCENARIOS:
            reach = int(radius_of(r)) + 25  # skull + extra blasts reach ~10 blocks past the rim
            srv.send(f"forceload add {x - reach - 16} {-reach - 16} {x + reach + 16} {reach + 16}")
            time.sleep(3)
            since = srv.mark()
            fire = "withercannon fire" if side == "old" else "orbital wither fire"
            srv.send(f"{fire} {x}.5 {Y + 1} 0.5 {r} {shots}")
            m = srv.wait_for(DONE.pattern, 900, since)
            line = m.group(0)
            salvos, _, exploded, extra, strays, first, interval, total = (
                int(g) if g is not None else None for g in m.groups())
            time.sleep(2)  # last blasts / falling blocks
            meas = measure(srv, x, reach)
            res["scenarios"][sid] = {"line": line, "salvos": salvos, "exploded": exploded, "extra_blasts": extra,
                                     "strays": strays, "first_impact": first, "interval": interval, "total": total,
                                     "per_salvo": exploded // max(1, salvos), **meas}
            print(f"[{platform} {side}] {sid}: {res['scenarios'][sid]}", flush=True)
            srv.send(f"forceload remove {x - reach - 16} {-reach - 16} {x + reach + 16} {reach + 16}")
    finally:
        srv.stop()
    bad = mcserver.scan_log(sdir / "logs" / "latest.log")
    res["log_errors"] = bad[:20]
    return res


def uw_config(sdir: Path, platform: str) -> dict:
    if platform == "fabric":
        tree = json.loads((sdir / "config" / "unstableweapons.json").read_text())
        return {"withercannon": tree["systems"]["withercannon"], "migrations": tree.get("migrations", [])}
    text = (sdir / "plugins" / "UnstableWeapons" / "config.yml").read_text()
    sect = text.split("withercannon:", 1)[1]
    vals = {}
    for ln in sect.splitlines()[1:]:
        if not ln.startswith("    "):
            break
        k, _, v = ln.strip().partition(":")
        vals[k.strip().strip("'\"")] = v.strip()
    return {"withercannon": vals, "migrations": ["withercannon-1.0.8"] if "withercannon-1.0.8" in text else []}


def compare(platform: str, old: dict, uw: dict) -> list[str]:
    fails = []
    cfg = uw.get("uw_config", {})
    wc = cfg.get("withercannon", {})
    for k in ("flightTicks", "maxLiveSkulls", "extraBlastPower", "range", "skulls", "radius", "shots"):
        if float(wc.get(k, "nan")) != float(WC_CONFIG[k]):
            fails.append(f"migration: UW {k}={wc.get(k)} != withercannon config {WC_CONFIG[k]}")
    if "withercannon-1.0.8" not in cfg.get("migrations", []):
        fails.append("migration marker missing in the UW config")
    for sid, x, r, shots in SCENARIOS:
        o, u = old["scenarios"].get(sid), uw["scenarios"].get(sid)
        if not o or not u:
            fails.append(f"{sid}: missing result")
            continue
        exp_shots = WC_CONFIG["shots"] if shots <= 0 else shots
        exp_per = skulls_for(radius_of(r))
        for name, side in (("old", o), ("uw", u)):
            if side["salvos"] != exp_shots:
                fails.append(f"{sid} {name}: {side['salvos']} salvos, expected {exp_shots}")
            if side["per_salvo"] != exp_per:
                fails.append(f"{sid} {name}: {side['per_salvo']} skulls per salvo, expected {exp_per}")
            if side["extra_blasts"] != side["exploded"]:
                fails.append(f"{sid} {name}: {side['extra_blasts']} extra blasts for {side['exploded']} skulls")
            if not (radius_of(r) <= side["spread"] <= radius_of(r) + 20):
                fails.append(f"{sid} {name}: spread {side['spread']} not near radius {radius_of(r)}")
        for k in ("salvos", "exploded", "extra_blasts", "interval", "first_impact"):
            if o[k] != u[k]:
                fails.append(f"{sid}: {k} old {o[k]} != uw {u[k]}")
        if abs(o["total"] - u["total"]) > 10:
            fails.append(f"{sid}: total ticks old {o['total']} vs uw {u['total']}")
        if abs(o["spread"] - u["spread"]) > 3:
            fails.append(f"{sid}: spread old {o['spread']} vs uw {u['spread']}")
        if abs(o["blocks_destroyed"] - u["blocks_destroyed"]) > 0.10 * max(o["blocks_destroyed"], 1):
            fails.append(f"{sid}: blocks destroyed old {o['blocks_destroyed']} vs uw {u['blocks_destroyed']} (> 10 %)")
    # the settings change the strike: radius 20 vs 35 vs 57 -> growing spread and skulls; shots 3 vs 2 vs 1
    s = uw["scenarios"]
    if all(k in s for k in ("r20-s3", "r35-s2", "default-r57-s1")):
        if not (s["r20-s3"]["spread"] < s["r35-s2"]["spread"] < s["default-r57-s1"]["spread"]):
            fails.append("uw: spread does not grow with the radius")
        if [s[k]["salvos"] for k in ("r20-s3", "r35-s2", "default-r57-s1")] != [3, 2, 1]:
            fails.append("uw: salvos do not follow shots")
    for name, side in (("old", old), ("uw", uw)):
        if side.get("log_errors"):
            fails.append(f"{name}: errors in latest.log: {side['log_errors'][:3]}")
    return fails


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--platform", required=True, choices=["fabric", "paper"])
    ap.add_argument("--jars", required=True, help="dir with fabric/ and paper/ Unstable Weapons jars")
    ap.add_argument("--old", required=True, help="Orbital Wither Cannon 1.0.8 jar for this platform")
    ap.add_argument("--out", default="ci-out/parity")
    a = ap.parse_args()
    out = Path(a.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    old_jars = out / "old-jars"
    (old_jars / a.platform).mkdir(parents=True, exist_ok=True)
    shutil.copy(a.old, old_jars / a.platform)
    old = run_side("old", a.platform, old_jars, out)
    uw = run_side("uw", a.platform, Path(a.jars).resolve(), out)
    fails = compare(a.platform, old, uw)
    report = {"platform": a.platform, "config": WC_CONFIG, "scenarios": SCENARIOS, "old": old, "uw": uw,
              "fails": fails}
    (out / f"parity-{a.platform}.json").write_text(json.dumps(report, indent=2))
    print("\n| scenario | side | salvos | skulls/salvo | exploded | extra blasts | interval | first impact | total | spread | blocks destroyed |")
    print("|---|---|---|---|---|---|---|---|---|---|---|")
    for sid, *_ in SCENARIOS:
        for name, side in (("1.0.8", old), ("UW", uw)):
            r = side["scenarios"].get(sid)
            if r:
                print(f"| {sid} | {name} | {r['salvos']} | {r['per_salvo']} | {r['exploded']} | {r['extra_blasts']} | "
                      f"{r['interval']} | {r['first_impact']} | {r['total']} | {r['spread']} | {r['blocks_destroyed']} |")
    if fails:
        print("\nFAIL:\n  " + "\n  ".join(fails))
        sys.exit(1)
    print(f"\nwither parity {a.platform}: OK")


if __name__ == "__main__":
    main()
