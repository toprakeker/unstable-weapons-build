#!/usr/bin/env python3
"""Weapons agent end-to-end tests with real players (mineflayer bots, tools/qa/bots.js), Fabric or Paper.

usage: weapons_test.py fabric|paper <jar> <port> [--only a,b] [--out results.json]

  mafia      a bot casts a mafia rod at another bot and reels (vanilla rod mode): the hooked bot is teleported
             below the world bottom and dies in the void
  thorns     /orbital thorns <bot>: thorns hits every 20 ticks until the bot dies
  nulltotem  a bot holds a Totem of Null tagged to another bot; /damage pops it: the holder lives, the tagged
             bot goes to the void
  stasistotem  a bot holds a totem linked to coordinates (/orbital give .. stasisTotem x y z); the pop teleports it
  barrel     manual totem stasis: the bot opens a powered barrel and shift-clicks its totem in: a locked copy stays,
             the comparator beside the barrel turns on, the bot keeps the totem; the pop removes the copy
             (comparator off, the inverted lamp on)
Host rules (bench lock, MemAvailable, nice, Xmx2G, 127.0.0.1) as in qalib.py. Server dir ~/test-servers/uw-weapons/qa.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qalib as q  # noqa: E402

GROUND, STAND = q.GROUND, q.STAND


class Ctx:
    def __init__(self, s, b, r):
        self.s, self.b, self.r = s, b, r

    def pos(self, who):
        out = self.s.run(f"data get entity {who} Pos", 0.4)
        for line in out:
            m = re.search(r"entity data: \[(.*)\]", line)
            if m:
                try:
                    return [float(v.strip().rstrip("dD")) for v in m.group(1).split(",")]
                except ValueError:
                    return None
        return None

    def look(self, who, x, y, z):
        m = self.b.mark()
        self.b.send(op="look", name=who, pos=[x, y, z])
        self.b.wait(lambda e: e.get("ev") == "looked" and e.get("name") == who, 5, m)
        time.sleep(0.6)  # the rotation reaches the server with the next movement packet

    def join(self, who, x, z, survival=True):
        if not self.b.join(who):
            self.r.check(f"{who} joined", False)
            return False
        self.s.send(f"tp {who} {x}.5 {STAND} {z}.5")
        if survival:
            self.s.send(f"gamemode survival {who}")
        self.s.send(f"clear {who}")
        time.sleep(1)
        return True

    def died(self, who, since, timeout):
        return self.b.wait(lambda e: e.get("name") == who and e.get("ev") == "death", timeout, since) is not None

    def below_world(self, who, timeout):
        end = time.time() + timeout
        while time.time() < end:
            p = self.pos(who)
            if p and p[1] < GROUND - 60:
                return p
            time.sleep(0.3)
        return None


def t_mafia(c):
    s, b, r = c.s, c.b, c.r
    s.send("oconfig rod vanilla")
    if not (c.join("Mafioso", 0, 0) and c.join("MVictim", 0, 4)):
        return
    s.send("orbital give Mafioso mafia 1")
    b.send(op="slot", name="Mafioso", n=0)
    time.sleep(3.5)  # join invulnerability
    c.look("Mafioso", 0.5, STAND + 0.9, 4.5)
    m = b.mark()
    b.send(op="use", name="Mafioso")
    time.sleep(1.5)
    b.send(op="use", name="Mafioso")
    p = c.below_world("MVictim", 5)
    r.check("mafia: hooked player sent below the world bottom", p is not None, f"pos {p}")
    r.check("mafia: x/z kept (wind charges may push a few blocks)", p is not None and abs(p[0] - 0.5) < 5 and abs(p[2] - 4.5) < 5, f"pos {p}")
    r.check("mafia: victim dies in the void", c.died("MVictim", m, 20))
    r.check("mafia: shooter unharmed", c.pos("Mafioso") is not None and c.pos("Mafioso")[1] > GROUND)


def t_thorns(c):
    s, b, r = c.s, c.b, c.r
    if not c.join("TVictim", 20, 0):
        return
    time.sleep(3.5)
    s.send("effect give TVictim minecraft:hunger 30 255 true")
    m = b.mark()
    t0 = time.time()
    out = s.run("orbital thorns TVictim", 0.6)
    r.check("thorns: command accepted", any("Thorns machine linked" in x for x in out), " | ".join(out[-2:]))
    ok = c.died("TVictim", m, 30)
    r.check("thorns: target dies from the thorns hits", ok, f"after {time.time() - t0:.1f}s")
    time.sleep(1.5)
    r.check("thorns: strike done logged", any("strike done thorns" in x for x in s.lines[-400:]))


def t_nulltotem(c):
    s, b, r = c.s, c.b, c.r
    if not (c.join("NHolder", 40, 0) and c.join("NVictim", 40, 4)):
        return
    s.send("orbital give NHolder nulltotem 1")
    b.send(op="slot", name="NHolder", n=0)
    out = s.run("execute as NHolder run orbital nullTotem tag NVictim", 0.6)
    r.check("nulltotem: tag accepted", any("Tagged 1" in x for x in out), " | ".join(out[-2:]))
    time.sleep(3.5)
    m = b.mark()
    s.send("damage NHolder 100 minecraft:generic")
    p = c.below_world("NVictim", 6)
    r.check("nulltotem: tagged player sent to the void after the pop", p is not None, f"pos {p}")
    r.check("nulltotem: holder survived (totem popped)", not c.died("NHolder", m, 1)
            and (c.pos("NHolder") or [0, -999])[1] >= GROUND)
    r.check("nulltotem: victim dies", c.died("NVictim", m, 20))


def t_stasistotem(c):
    s, b, r = c.s, c.b, c.r
    if not c.join("STHolder", 60, 0):
        return
    s.send(f"orbital give STHolder stasisTotem 80 {STAND} 10")
    b.send(op="slot", name="STHolder", n=0)
    time.sleep(3.5)
    s.send("damage STHolder 100 minecraft:generic")
    end, p = time.time() + 5, None
    while time.time() < end:
        p = c.pos("STHolder")
        if p and abs(p[0] - 80.5) < 1 and abs(p[2] - 10.5) < 1:
            break
        time.sleep(0.3)
    r.check("stasistotem: pop teleports the holder to the linked coordinates",
            p is not None and abs(p[0] - 80.5) < 1 and abs(p[2] - 10.5) < 1, f"pos {p}")


def t_barrel(c):
    s, b, r = c.s, c.b, c.r
    X, Y, Z = 100, STAND, 0
    s.send("oconfig totemStasis enabled")
    for cmd in (f"setblock {X} {Y} {Z + 3} minecraft:barrel[facing=up]", f"setblock {X - 1} {Y} {Z + 3} minecraft:redstone_block",
                f"setblock {X + 1} {Y} {Z + 3} minecraft:comparator[facing=west]", f"setblock {X + 2} {Y} {Z + 3} minecraft:redstone_lamp",
                f"setblock {X + 3} {Y} {Z + 3} minecraft:redstone_wall_torch[facing=east]",
                f"setblock {X + 4} {Y} {Z + 3} minecraft:redstone_lamp"):
        s.send(cmd)
    if not c.join("BHolder", X, Z + 1):
        return
    s.send("item replace entity BHolder hotbar.0 with minecraft:totem_of_undying")
    b.send(op="slot", name="BHolder", n=0)
    time.sleep(3.5)
    c.look("BHolder", X + 0.5, Y + 0.9, Z + 3.0)
    m = b.mark()
    b.send(op="activate_block", name="BHolder", pos=[X, Y, Z + 3])
    opened = b.wait(lambda e: e.get("name") == "BHolder" and e.get("ev") in ("activated", "error"), 8, m)
    time.sleep(1.0)
    m = b.mark()
    b.send(op="click", name="BHolder", slot=54, button=0, mode=1)
    b.wait(lambda e: e.get("name") == "BHolder" and e.get("ev") in ("clicked", "error"), 8, m)
    time.sleep(1.5)
    b.send(op="close", name="BHolder")
    time.sleep(1.0)
    r.check("barrel: the bot opened the barrel", opened is not None and opened.get("ev") == "activated", str(opened))
    armed = s.query(f"execute if block {X + 1} {Y} {Z + 3} minecraft:comparator[powered=true]")
    r.check("barrel: copy stays in the barrel, comparator on", armed > 0)
    r.check("barrel: lamp driven by the comparator is lit", s.query(f"execute if block {X + 2} {Y} {Z + 3} minecraft:redstone_lamp[lit=true]") > 0)
    st = c.b.state("BHolder")
    r.check("barrel: the player keeps the totem", st is not None and st.get("held") == "totem_of_undying", str(st and st.get("held")))
    m = b.mark()
    s.send("damage BHolder 100 minecraft:generic")
    time.sleep(1.5)
    r.check("barrel: holder survived the pop", not c.died("BHolder", m, 0.5))
    r.check("barrel: pop removed the copy (comparator off)", s.query(f"execute if block {X + 1} {Y} {Z + 3} minecraft:comparator[powered=false]") > 0)
    r.check("barrel: inverted lamp turned on", s.query(f"execute if block {X + 4} {Y} {Z + 3} minecraft:redstone_lamp[lit=true]") > 0)
    r.check("barrel: barrel empty", s.query(f"execute unless data block {X} {Y} {Z + 3} Items[0]") > 0)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("platform", choices=["fabric", "paper"])
    ap.add_argument("jar")
    ap.add_argument("port", type=int)
    ap.add_argument("--only", default="")
    ap.add_argument("--out", default="")
    a = ap.parse_args()
    lock = q.bench_lock()  # noqa: F841 - held for the whole run
    if not q.CI and q.mem_available_mb() < 3500:
        raise SystemExit(f"only {q.mem_available_mb()} MB available")
    root = Path(os.path.expanduser("~")) / "test-servers" / "uw-weapons" / "qa"
    d, cmd = q.prepare(a.platform, a.jar, a.port, root=root)
    s = q.Server(d, cmd, a.platform)
    r = q.Results(a.platform)
    s.start()
    node_path = os.environ.get("QA_NODE_PATH", str(Path(os.path.expanduser("~")) / "test-servers/uw-globals/bot/node_modules"))
    b = q.Bots(a.port, node_path)
    c = Ctx(s, b, r)
    try:
        for cmd_ in ("gamerule advance_time false", "gamerule advance_weather false", "time set 6000", "gamerule spawn_mobs false",
                     f"setworldspawn 0 {STAND} 0", "forceload add -16 -16 128 32", "gamerule spawn_radius 0", "difficulty easy"):
            s.send(cmd_)
        time.sleep(3)
        only = set(x for x in a.only.split(",") if x)
        for name, fn in (("mafia", t_mafia), ("thorns", t_thorns), ("nulltotem", t_nulltotem),
                         ("stasistotem", t_stasistotem), ("barrel", t_barrel)):
            if only and name not in only:
                continue
            print(f"=== {name}", flush=True)
            try:
                fn(c)
            except Exception as e:  # noqa: BLE001
                r.check(f"{name}: no exception in the test", False, repr(e))
    finally:
        b.close()
        s.stop()
        errs = s.errors()
        r.check("no exceptions / errors in the server log", not errs, " || ".join(errs[:5]))
    summ = r.summary()
    print(f"weapons {a.platform}: {summ['passed']} passed, {summ['failed']} failed", flush=True)
    if a.out:
        Path(a.out).parent.mkdir(parents=True, exist_ok=True)
        Path(a.out).write_text(json.dumps(summ, indent=1))
    return 1 if summ["failed"] else 0


if __name__ == "__main__":
    sys.exit(main())
