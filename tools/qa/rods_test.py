#!/usr/bin/env python3
"""End-to-end test of the rod system with real players (mineflayer bots, tools/qa/bots.js), Fabric or Paper.

usage: rods_test.py fabric|paper <jar> <port> [--only a,b] [--out results.json]

Tests (each prints PASS/FAIL):
  multi     unstable mode (default): one player casts 3 stab rods at 3 spots, every bobber stays out, the rods are
            reeled in a different order (2, 1, 3) while looking elsewhere: each fires at ITS bobber and breaks
  persist   rods with 2 uses armed at 3 spots; death (keep_inventory) -> fire one; logout/login -> fire one;
            full server restart -> fire the last; the 2-use rod breaks on its second shot
  infinite  give ... true: never breaks
  hold      the use button held for 3 s (a use every 0.2 s) = cast + one strike like TOS (single-use rod gone;
            an infinite rod does not cast again while held)
  double    two clicks 100 ms apart (wither REEL rod, stab CAST rod; unstable + vanilla mode): one strike each, rod
            used up, no bobber left (Tovek Orbital Strike / Wither Cannon click semantics)
  aim       cast looking at a block 110 away, reel looking away: the strike lands on the looked-at block
  vanilla   /oconfig rod vanilla: fires at the crosshair, one bobber per player
  weapons   nuke, wither, wolf, stasis, boss, thorns, mafia rods each fire at their own bobber (if registered)
  commands  link (+ thorns/stasis linked data), personal displayName / feedback, durability=N, presets
            save/apply/remove/list, settings list/reset, rods list/count/arm/fire/clear, trust/untrust/list
            (non-op refused, trusted allowed, permissions + /oconfig still refused)
Server dir ~/test-servers/uw-rods/<platform> (jars copied from arsenal-skel), world deleted per run.
Host rules (bench lock, MemAvailable, nice, Xmx2G, 127.0.0.1) as in qalib.py.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qalib as q  # noqa: E402

GROUND, STAND = q.GROUND, q.STAND
P = "Rodder"
T = "Trusty"


class Ctx:
    def __init__(self, s, b, r, platform):
        self.s, self.b, self.r, self.platform = s, b, r, platform

    def chat(self, who, text, wait=0.8):
        self.b.send(op="chat", name=who, text=text)
        time.sleep(wait)

    def look(self, who, x, y, z):
        m = self.b.mark()
        self.b.send(op="look", name=who, pos=[x, y, z])
        self.b.wait(lambda e: e.get("ev") == "looked" and e.get("name") == who, 5, m)
        # the rotation reaches the server with the bot's next movement packet: wait until the server has it
        pos = self.entity_data(who, "Pos")
        if pos:
            want = math.degrees(math.atan2(z - pos[2], x - pos[0])) - 90.0
            end = time.time() + 4
            while time.time() < end:
                rot = self.entity_data(who, "Rotation")
                if rot and abs((rot[0] - want + 180.0) % 360.0 - 180.0) < 3.0:
                    break
                time.sleep(0.2)
        time.sleep(0.2)

    def entity_data(self, who, path):
        out = self.s.run(f"data get entity {who} {path}", 0.4)
        for line in out:
            m = re.search(r"entity data: \[(.*)\]", line)
            if m:
                try:
                    return [float(v.strip().rstrip("dfDF")) for v in m.group(1).split(",")]
                except ValueError:
                    return None
        return None

    def slot(self, who, n):
        self.b.send(op="slot", name=who, n=n)
        time.sleep(0.4)

    def use(self, who, wait=0.5):
        self.b.send(op="use", name=who)
        time.sleep(wait)

    def count(self, sel):
        return self.s.query(f"execute if entity {sel}")

    def bobbers(self):
        return self.count("@e[type=minecraft:fishing_bobber,tag=uw_unstable_bobber]")

    def rods_count(self):
        out = self.s.run("orbital rods count", 0.8)
        for line in out:
            m = re.search(r"(\d+) armed rod", line)
            if m:
                return int(m.group(1))
        return -1

    def rods_list(self):
        """[(id8, weapon, x, y, z)] in arming order."""
        out = self.s.run("orbital rods list", 1.0)
        rows = []
        for line in out:
            m = re.search(r"\s([0-9a-f-]{1,8})\s+(\S+)\s+(-?\d+) (-?\d+) (-?\d+)\s+(\S+)", line)
            if m:
                rows.append((m.group(1), m.group(2), int(m.group(3)), int(m.group(4)), int(m.group(5))))
        return rows

    def holds(self, who, slot, item="minecraft:fishing_rod"):
        return self.s.query(f"execute if items entity {who} hotbar.{slot} {item}") > 0

    def fired(self, since, weapon="stab", timeout=8):
        r = self.s.wait_for(rf"fired {weapon} at (-?\d+) (-?\d+) (-?\d+) in (\S+) by (\S+) \((\w+)\)", timeout, since)
        return (int(r.group(1)), int(r.group(2)), int(r.group(3)), r.group(5), r.group(6)) if r else None

    def air_at(self, x, z, timeout=12):
        end = time.time() + timeout
        while time.time() < end:
            if self.s.query(f"execute if block {x} {GROUND} {z} minecraft:air") > 0:
                return True
            time.sleep(1)
        return False

    def msgs(self, since, who, contains, ev="msg"):
        return self.b.got(since, who, ev, contains)


def cast(c, slot, x, z, up=4):
    c.slot(P, slot)
    c.look(P, x + 0.5, STAND + up, z + 0.5)
    c.use(P, 3.5)  # flight + landing


def reel(c, slot, look=(0, STAND, 40), weapon="stab"):
    c.slot(P, slot)
    c.look(P, *look)  # look somewhere else: the strike must follow the bobber, not the crosshair
    m = c.s.mark()
    c.use(P, 0.3)
    return c.fired(m, weapon)


def prep(c, mode="creative"):
    for cmd in (f"gamemode {mode} {P}", f"clear {P}", f"effect give {P} minecraft:resistance infinite 255 true",
                f"tp {P} 0.5 {STAND} 0.5"):
        c.s.send(cmd)
    time.sleep(1)


def near(a, b, tol=1):
    return abs(a[0] - b[0]) <= tol and abs(a[2] - b[2]) <= tol


def t_multi(c):
    r = c.r
    prep(c)
    out = c.s.run("oconfig rod", 0.8)
    r.check("multi: default rod mode is unstable", any("unstable" in l for l in out), " | ".join(out)[-160:])
    c.s.send(f"orbital give {P} stab 3")
    time.sleep(1)
    r.check("multi: 3 stab rods in hotbar 0-2", all(c.holds(P, i) for i in range(3)))
    spots = [(9, 0), (-8, 5), (1, -9)]
    for i, (x, z) in enumerate(spots):
        cast(c, i, x, z)
        r.check(f"multi: after cast {i + 1} there are {i + 1} bobbers out", c.bobbers() == i + 1, f"bobbers={c.bobbers()}")
    rows = c.rods_list()
    r.check("multi: rods list shows 3 armed rods", len(rows) == 3, str(rows))
    if len(rows) != 3:
        return
    pos = [(x, y, z) for _, _, x, y, z in rows]
    d = min(math.dist((pos[i][0], pos[i][2]), (pos[j][0], pos[j][2])) for i in range(3) for j in range(i + 1, 3))
    r.check("multi: the 3 bobbers are at 3 different spots", d >= 3, f"spots={pos} min dist {d:.1f}")
    order = (1, 0, 2)
    for k, slot in enumerate(order):
        f = reel(c, slot)
        r.check(f"multi: reel rod {slot + 1} fires at its own bobber", f is not None and near(f, pos[slot]) and f[4] == "ROD",
                f"fired={f} bobber={pos[slot]}")
        time.sleep(0.5)
        r.check(f"multi: rod {slot + 1} broke after its shot", not c.holds(P, slot))
        if k < 2:
            c.slot(P, order[k + 1])  # Paper drops bobbers while no rod is in hand; they come back with a rod
            time.sleep(1.2)
        r.check(f"multi: {2 - k} bobber(s) left after reel {k + 1}", c.bobbers() == 2 - k, f"bobbers={c.bobbers()}")
        if f:
            r.check(f"multi: stab hole at rod {slot + 1}'s spot", c.air_at(f[0], f[2]))
    r.check("multi: nothing armed at the end", c.rods_count() == 0)


PX = 80  # persist test site: fresh ground, away from the holes of the other tests


def home(c):
    c.s.send(f"tp {P} {PX}.5 {STAND} 0.5")


def t_persist(c, restart):
    r = c.r
    prep(c)
    c.s.send(f"forceload add {PX - 40} -40 {PX + 40} 40")
    home(c)
    time.sleep(1)
    c.s.send("gamerule keep_inventory true")
    c.chat(P, "/orbital settings systems osc durability 2")
    m = c.b.mark()
    c.chat(P, f"/orbital give {P} stab 3")
    r.check("persist: give uses the system durability (osc durability 2)", bool(c.msgs(m, P, "2 use(s) each")),
            str([e.get("text") for e in c.b.events[m:]][-3:]))
    spots = [(PX + 10, 10), (PX - 10, 10), (PX + 10, -10)]
    for i, (x, z) in enumerate(spots):
        cast(c, i, x, z)
    rows = c.rods_list()
    r.check("persist: 3 rods armed", len(rows) == 3, str(rows))
    if len(rows) != 3:
        return
    pos = [(x, y, z) for _, _, x, y, z in rows]
    # death
    c.s.send(f"kill {P}")
    time.sleep(1.5)
    c.b.send(op="respawn", name=P)
    time.sleep(2)
    home(c)
    c.slot(P, 0)
    time.sleep(1.5)
    r.check("persist: 3 rods still armed after death", c.rods_count() == 3)
    r.check("persist: marker bobbers back after respawn", c.bobbers() == 3, f"bobbers={c.bobbers()}")
    f = reel(c, 0)
    r.check("persist: rod 1 fires at its bobber after death", f is not None and near(f, pos[0]), f"fired={f} bobber={pos[0]}")
    time.sleep(0.5)
    r.check("persist: 2-use rod survives its first shot", c.holds(P, 0))
    # logout / login
    c.b.send(op="quit", name=P)
    time.sleep(2)
    r.check("persist: 2 rods armed while logged out", c.rods_count() == 2)
    r.check("persist: player joined again", c.b.join(P))
    time.sleep(1)
    home(c)
    c.slot(P, 1)
    time.sleep(1.5)
    r.check("persist: markers back after re-login", c.bobbers() == 2, f"bobbers={c.bobbers()}")
    f = reel(c, 1)
    r.check("persist: rod 2 fires at its bobber after re-login", f is not None and near(f, pos[1]), f"fired={f} bobber={pos[1]}")
    # restart
    c.b.send(op="quit", name=P)
    time.sleep(1)
    restart()
    r.check("persist: 1 rod armed after a full restart", c.rods_count() == 1)
    r.check("persist: player joined after restart", c.b.join(P))
    time.sleep(1)
    home(c)
    c.slot(P, 2)
    time.sleep(1.5)
    r.check("persist: marker back after restart", c.bobbers() == 1, f"bobbers={c.bobbers()}")
    f = reel(c, 2)
    r.check("persist: rod 3 fires at its bobber after restart", f is not None and near(f, pos[2]), f"fired={f} bobber={pos[2]}")
    # second (last) use of rod 1
    cast(c, 0, PX, 12)
    f = reel(c, 0)
    time.sleep(0.5)
    r.check("persist: rod 1 fires its 2nd use and breaks", f is not None and not c.holds(P, 0), f"fired={f}")
    c.s.send("gamerule keep_inventory false")
    c.chat(P, "/orbital settings systems osc durability 1")


def t_aim(c):
    """Cast while looking at a pillar 110 blocks away, reel looking elsewhere: the strike hits the pillar block."""
    r = c.r
    prep(c)
    c.s.send("forceload add -2 108 2 112")
    time.sleep(1)
    c.s.send(f"fill 0 {GROUND + 1} 110 0 {GROUND + 6} 110 minecraft:stone")
    c.s.send(f"orbital give {P} stab 1 stab.depth=6")
    time.sleep(1)
    c.slot(P, 0)
    c.look(P, 0.5, GROUND + 4.5, 110.5)
    m = c.s.mark()
    c.use(P, 2.0)
    aimed = c.s.wait_for(r"unstable rod \S+ \(stab\) aimed at (-?\d+) (-?\d+) (-?\d+)", 5, m)
    got = (int(aimed.group(1)), int(aimed.group(2)), int(aimed.group(3))) if aimed else None
    r.check("aim: the cast records the looked-at block 110 away", got == (0, GROUND + 4, 110), str(got))
    f = reel(c, 0, look=(-30, STAND, -30))
    r.check("aim: reel looking away fires at the looked-at block", f is not None and (f[0], f[1], f[2]) == (0, GROUND + 4, 110),
            str(f))
    time.sleep(0.5)
    r.check("aim: the rod is gone right after its shot (single use)", not c.holds(P, 0))
    c.s.send("forceload remove -2 108 2 112")


def t_infinite(c):
    r = c.r
    prep(c)
    c.s.send(f"orbital give {P} stab 1 true")
    time.sleep(1)
    for k in range(3):
        cast(c, 0, 8 - 8 * k, 14)
        f = reel(c, 0)
        r.check(f"infinite: shot {k + 1} fired", f is not None, str(f))
    time.sleep(0.5)
    r.check("infinite: rod still there after 3 shots", c.holds(P, 0))


def t_hold(c):
    """A held use button (a use every 0.2 s, as the vanilla client sends it) behaves like Tovek Orbital Strike:
    the cast, then the first repeat reels and fires; a rod that is still there after its shot (infinite) does not
    cast again while the button stays down."""
    r = c.r
    prep(c)
    fired = r"fired stab at .* by " + P + r" \(ROD\)"

    def hold(uses=15):
        m, bm = c.s.mark(), c.b.mark()
        c.b.send(op="hold", name=P, n=uses, every=200)
        c.b.wait(lambda e: e.get("ev") == "held" and e.get("name") == P, uses * 0.2 + 5, bm)
        time.sleep(1.5)
        return sum(1 for line in c.s.log_since(m) if re.search(fired, line))

    c.s.send(f"orbital give {P} stab 1 stab.depth=4")
    time.sleep(1)
    c.slot(P, 0)
    c.look(P, 10.5, GROUND + 0.99, -13.5)
    n = hold()
    r.check("hold: 3 s held on a single-use rod = cast + one strike (TOS)", n == 1, f"strikes={n}")
    r.check("hold: the single-use rod is gone", not c.holds(P, 0))
    r.check("hold: no rod left armed", c.rods_count() == 0, f"armed={c.rods_count()}")
    c.s.send(f"orbital give {P} stab 1 true")
    time.sleep(1)
    c.slot(P, 0)
    # look at the ground: the strike comes 4 ticks after the cast, so without a looked-at block it would land where
    # the bobber is 4 ticks into its flight, next to the player (a crater under the spawn breaks the later tests)
    c.look(P, -11.5, GROUND + 0.99, -13.5)
    n = hold()
    r.check("hold: 3 s held on an unarmed infinite rod = cast + one strike, no loop", n == 1, f"strikes={n}")
    r.check("hold: and no second cast (nothing armed)", c.rods_count() == 0, f"armed={c.rods_count()}")
    time.sleep(1)
    c.use(P, 1.0)  # one click: cast
    r.check("hold: one click casts the infinite rod", c.rods_count() == 1, f"armed={c.rods_count()}")
    n = hold()
    r.check("hold: 3 s held on the armed rod fires exactly one strike", n == 1, f"strikes={n}")
    r.check("hold: and does not cast again", c.rods_count() == 0, f"armed={c.rods_count()}")
    time.sleep(1)
    m = c.s.mark()
    c.use(P, 1.0)  # separate clicks still work: cast ...
    c.use(P, 0.3)  # ... and fire
    r.check("hold: two separate clicks cast and fire", c.fired(m, "stab") is not None)
    r.check("hold: the infinite rod is still there", c.holds(P, 0))


def t_double(c):
    """A fast double click (two uses 100 ms apart, both real packets) casts and fires like Tovek Orbital Strike /
    Wither Cannon: exactly one strike, the single-use rod is gone, no bobber is left. CAST rod (stab) and REEL rod
    (wither cannon), in the unstable (default) and vanilla rod modes."""
    r, s = c.r, c.s
    prep(c)
    # (stand, target) per shot, away from the craters of the other tests (the player must stand on flat ground:
    # from inside a crater the looked-at block is the crater wall)
    spots = {"unstable": [((45, 45), (45, 31)), ((-45, 45), (-45, 31))],
             "vanilla": [((45, -45), (45, -31)), ((-45, -45), (-45, -31))]}
    try:
        for mode in ("unstable", "vanilla"):
            s.send(f"oconfig rod {mode}")
            for (wid, args), ((sx, sz), (x, z)) in zip((("wither", "wither 1 shots=1 radius=12"),
                                                        ("stab", "stab 1 stab.depth=4")), spots[mode]):
                s.send(f"clear {P}")
                # flat ground from the stand to the target, whatever earlier tests blew up there
                z0, z1 = min(sz, z) - 3, max(sz, z) + 3
                s.send(f"fill {sx - 3} {GROUND - 2} {z0} {sx + 3} {GROUND - 1} {z1} minecraft:dirt")
                s.send(f"fill {sx - 3} {GROUND} {z0} {sx + 3} {GROUND} {z1} minecraft:grass_block")
                s.send(f"fill {sx - 3} {GROUND + 1} {z0} {sx + 3} {GROUND + 8} {z1} minecraft:air")
                s.send(f"tp {P} {sx + 0.5} {STAND} {sz + 0.5}")
                time.sleep(0.6)
                s.send(f"orbital give {P} {args}")
                time.sleep(1)
                c.slot(P, 0)
                c.look(P, x + 0.5, GROUND + 0.99, z + 0.5)
                m, bm = s.mark(), c.b.mark()
                c.b.send(op="hold", name=P, n=2, every=100)  # two clicks 100 ms apart
                c.b.wait(lambda e: e.get("ev") == "held" and e.get("name") == P, 5, bm)
                time.sleep(3)  # vanilla mode: a CAST strike lands rod.delay (0.75 s) after the cast
                pat = rf"fired {wid} at (-?\d+) (-?\d+) (-?\d+) in \S+ by {P} \(ROD\)"
                hits = [ln for ln in s.log_since(m) if re.search(pat, ln)]
                tag = f"double ({mode}, {wid})"
                r.check(f"{tag}: exactly one strike", len(hits) == 1, f"strikes={len(hits)}")
                if hits:
                    g = re.search(pat, hits[0])
                    r.check(f"{tag}: at the clicked block", abs(int(g.group(1)) - x) <= 1 and abs(int(g.group(3)) - z) <= 1,
                            f"fired={g.groups()} want=({x}, {z})")
                r.check(f"{tag}: the rod is used up",
                        s.query(f"execute unless items entity {P} container.* minecraft:fishing_rod") > 0)
                r.check(f"{tag}: no bobber left", s.query("execute unless entity @e[type=minecraft:fishing_bobber]") > 0)
                r.check(f"{tag}: nothing armed", c.rods_count() == 0, f"armed={c.rods_count()}")
                s.send("kill @e[type=minecraft:wither_skull]")
                time.sleep(1)
    finally:
        s.send("oconfig rod unstable")


def t_vanilla(c):
    r = c.r
    prep(c)
    c.s.send("oconfig rod vanilla")
    c.s.send(f"orbital give {P} stab 2")
    time.sleep(1)
    c.slot(P, 0)
    c.look(P, 20.5, GROUND + 0.99, 6.5)
    m = c.s.mark()
    c.use(P, 0.3)
    f = c.fired(m)
    r.check("vanilla: fires at the crosshair block", f is not None and near(f, (20, GROUND, 6)), str(f))
    time.sleep(1.0)
    c.slot(P, 1)
    c.look(P, -20.5, GROUND + 0.99, 6.5)
    rot = c.entity_data(P, "Rotation")
    pos = c.entity_data(P, "Pos")
    m = c.s.mark()
    c.use(P, 2.5)
    f = c.fired(m)
    r.check("vanilla: second rod fires at its crosshair", f is not None and near(f, (-21, GROUND, 6)),
            f"{f} server rotation before use {rot} pos {pos}")
    r.check("vanilla: no unstable bobbers / armed rods", c.bobbers() == 0 and c.rods_count() == 0)
    c.s.send("oconfig rod unstable")
    time.sleep(0.5)


def t_commands(c):
    r, s = c.r, c.s
    prep(c)
    # link
    s.send(f"item replace entity {P} hotbar.0 with minecraft:fishing_rod")
    c.slot(P, 0)
    m = c.b.mark()
    c.chat(P, "/orbital link nuke")
    r.check("commands: link turns the held rod into a nuke rod", bool(c.msgs(m, P, "Linked the held item to nuke")))
    s.send(f"item replace entity {P} hotbar.0 with minecraft:fishing_rod")
    m = c.b.mark()
    c.chat(P, "/orbital link stasis 5 70 5")
    stasis_ok = bool(c.msgs(m, P, "Linked the held item to stasis -> 5 70 5"))
    r.check("commands: link stasis stores the coordinates", stasis_ok, str([e.get("text") for e in c.b.events[m:]][-2:]))
    # personal displayName + durability + feedback
    c.chat(P, "/orbital settings displayName stab Doom Stick")
    s.send(f"clear {P}")
    time.sleep(0.6)
    m = c.b.mark()
    c.chat(P, f"/orbital give {P} stab 1 durability=3")
    r.check("commands: give uses the personal display name and a durability=3 override",
            bool(c.msgs(m, P, "Gave 1 Doom Stick")) and bool(c.msgs(m, P, "3 use(s) each")),
            str([e.get("text") for e in c.b.events[m:]][-2:]))
    s.send(f"tp {P} 40.5 {STAND} 40.5")  # fresh ground: a bobber sinking into an old hole never "lands" in time
    time.sleep(1)
    m = c.b.mark()
    cast(c, 0, 46, 46)
    reel(c, 0)
    time.sleep(0.6)
    ab = [e.get("text") for e in c.b.events[m:] if e.get("ev") == "actionbar"]
    if "actionBar" in (Path(__file__).resolve().parent / "bots.js").read_text():
        r.check("commands: feedback on -> action bar 'armed' and 'fired'",
                any("armed" in t for t in ab) and any("fired" in t for t in ab),
                str(ab) + " events: " + str([(e.get("ev"), (e.get("text") or "")[:40]) for e in c.b.events[m:]][-12:]))
    else:
        print("  SKIP feedback action bar check: this bots.js does not report action bar packets", flush=True)
    c.chat(P, "/orbital settings feedback off")
    m = c.b.mark()
    cast(c, 0, 34, 46)
    reel(c, 0)
    time.sleep(0.6)
    ab = [e.get("text") for e in c.b.events[m:] if e.get("ev") == "actionbar" and ("armed" in e.get("text", "") or "fired" in e.get("text", ""))]
    r.check("commands: feedback off -> no rod action bar", not ab, str(ab))
    # presets
    c.chat(P, "/orbital settings preset save five")
    c.chat(P, "/orbital settings reset")
    m = c.b.mark()
    c.chat(P, "/orbital settings feedback")
    r.check("commands: settings reset -> feedback back on", bool(c.msgs(m, P, "feedback = enabled")))
    c.chat(P, "/orbital settings preset apply five")
    m = c.b.mark()
    c.chat(P, "/orbital settings feedback")
    c.chat(P, "/orbital settings displayName stab")
    c.chat(P, "/orbital settings preset list")
    r.check("commands: preset apply restores name + feedback",
            bool(c.msgs(m, P, "feedback = disabled")) and bool(c.msgs(m, P, "displayName.stab = Doom Stick")),
            str([e.get("text") for e in c.b.events[m:]][-4:]))
    r.check("commands: preset list", bool(c.msgs(m, P, "Presets: five")))
    m = c.b.mark()
    c.chat(P, "/orbital settings list")
    r.check("commands: settings list shows personal settings", bool(c.msgs(m, P, "feedback = disabled")))
    c.chat(P, "/orbital settings preset remove five")
    m = c.b.mark()
    c.chat(P, "/orbital settings preset list")
    r.check("commands: preset remove", bool(c.msgs(m, P, "No presets saved")))
    c.chat(P, "/orbital settings reset")
    # rods arm/fire/clear from the console (no item)
    s.send(f"orbital rods arm 30 {GROUND} 0 stab t1")
    s.send(f"orbital rods arm 36 {GROUND} 0 stab t2")
    time.sleep(0.5)
    r.check("commands: rods arm x2 -> count 2", c.rods_count() == 2)
    m = s.mark()
    s.send("orbital rods fire t2")
    f = c.fired(m)
    r.check("commands: rods fire t2 fires at its spot", f is not None and f[0] == 36, str(f))
    r.check("commands: stab hole at t2", c.air_at(36, 0))
    s.send("orbital rods clear")
    time.sleep(0.5)
    r.check("commands: rods clear -> count 0", c.rods_count() == 0)
    # trust
    r.check("commands: second (non-op) player joined", c.b.join(T))
    time.sleep(1)
    s.send(f"deop {T}")
    time.sleep(0.5)
    m = c.b.mark()
    c.chat(T, "/orbital rods list", 1.2)
    r.check("commands: non-op refused /orbital", not c.msgs(m, T, "armed rod"), str([e.get("text") for e in c.b.events[m:]][-2:]))
    s.send(f"orbital permissions trust {T}")
    time.sleep(0.8)
    out = s.run("orbital permissions list", 0.8)
    r.check("commands: permissions list shows the trusted player", any(T in l for l in out), " | ".join(out)[-160:])
    m = c.b.mark()
    c.chat(T, "/orbital rods list", 1.2)
    c.chat(T, f"/orbital give {T} nuke 1", 1.2)
    r.check("commands: trusted non-op can use /orbital", bool(c.msgs(m, T, "armed rod")) and bool(c.msgs(m, T, "Gave 1")),
            str([e.get("text") for e in c.b.events[m:]][-3:]))
    m = c.b.mark()
    c.chat(T, "/orbital permissions list", 1.2)
    c.chat(T, "/oconfig rod vanilla", 1.2)
    out = s.run("oconfig rod", 0.8)
    r.check("commands: trusted still refused permissions + /oconfig",
            not c.msgs(m, T, "Trusted:") and any("unstable" in l for l in out), " | ".join(out)[-120:])
    # give thorns / nullTotem / stasisTotem with linked data (if those weapons exist on this build)
    m = c.b.mark()
    c.chat(P, f"/orbital give {P} thorns {T} 1")
    c.chat(P, f"/orbital give {P} stasis 1 70 1 2 true")
    texts = [e.get("text") or "" for e in c.b.events[m:] if e.get("name") == P]
    thorns_ok = any("Gave 1" in t for t in texts) or any("Unknown weapon 'thorns'" in t for t in texts)
    r.check("commands: give thorns <victim> (or a clear 'unknown weapon' while thorns is not registered)", thorns_ok, str(texts[-3:]))
    r.check("commands: give stasis <pos> <amount> <infinite>", any("Gave 2" in t and "infinite" in t for t in texts), str(texts[-3:]))
    s.send(f"orbital permissions untrust {T}")
    time.sleep(0.8)
    m = c.b.mark()
    c.chat(T, "/orbital rods list", 1.2)
    r.check("commands: untrusted player refused again", not c.msgs(m, T, "armed rod"))
    c.b.send(op="quit", name=T)


def t_weapons(c):
    """Every rod weapon fires through the unstable mode at its own bobber (wither, wolf, stasis, boss, thorns, nuke, resonator)."""
    r, s = c.r, c.s
    prep(c)
    s.send("difficulty easy")
    have = set()
    cases = [("nuke", "nuke 1 nuke.size=1"), ("wither", "wither 1 shots=1 radius=12"), ("wolf", "wolf 1 amount=3"),
             ("stasis", "stasis"), ("boss", "boss 1 amount=1"), ("thorns", f"thorns {P} 1"), ("mafia", "mafia 1"),
             ("resonator", "resonator 1 radius=4")]
    spots = [(12, 12), (-12, 12), (12, -12), (-12, -12), (0, 14), (14, 0), (-14, 0), (0, -14)]
    for (wid, args), (x, z) in zip(cases, spots):
        s.send(f"clear {P}")
        time.sleep(0.6)  # console commands run after the player's packets of the same tick: clear first, then give
        m = c.b.mark()
        c.chat(P, f"/orbital give {P} {args}")
        texts = [e.get("text") or "" for e in c.b.events[m:] if e.get("name") == P]
        if any("Unknown weapon" in t for t in texts):
            print(f"  SKIP weapons: {wid} is not registered on this build", flush=True)
            continue
        have.add(wid)
        s.send(f"tp {P} 0.5 {STAND} 0.5")
        time.sleep(0.5)
        cast(c, 0, x, z)
        rows = [row for row in c.rods_list() if row[1] == wid]
        if not r.check(f"weapons: {wid} rod armed", len(rows) == 1, str(rows)):
            continue
        bob = rows[0][2:]
        f = reel(c, 0, weapon=wid)
        r.check(f"weapons: {wid} fires at its own bobber", f is not None and near(f, bob, 2), f"fired={f} bobber={bob}")
        time.sleep(1)
        s.send("kill @e[type=!minecraft:player]")
    r.check("weapons: at least nuke, wither, wolf, stasis tested", {"nuke", "wither", "wolf", "stasis"} <= have, str(sorted(have)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("platform", choices=["fabric", "paper"])
    ap.add_argument("jar")
    ap.add_argument("port", type=int)
    ap.add_argument("--only", default="")
    ap.add_argument("--out", default="")
    a = ap.parse_args()
    lock = q.bench_lock()
    if not q.CI and q.mem_available_mb() < 3500:
        raise SystemExit(f"only {q.mem_available_mb()} MB available")
    root = Path(os.path.expanduser("~")) / "test-servers" / "uw-rods"
    d, cmd = q.prepare(a.platform, a.jar, a.port, root=root)
    s = q.Server(d, cmd, a.platform)
    r = q.Results(a.platform)
    s.start()
    node_path = os.environ.get("QA_NODE_PATH", str(Path(os.path.expanduser("~")) / "test-servers/uw-globals/bot/node_modules"))
    b = q.Bots(a.port, node_path)
    c = Ctx(s, b, r, a.platform)

    old_errors = []
    old_lines = []

    def restart():
        c.s.stop()
        old_errors.extend(c.s.errors())
        old_lines.extend(c.s.lines)
        time.sleep(2)
        c.s = q.Server(d, cmd, a.platform)
        c.s.start()
        setup_world(c.s)

    def setup_world(srv):
        for cmd_ in ("gamerule advance_time false", "gamerule advance_weather false", "time set 6000",
                     f"setworldspawn 0 {STAND} 0", "forceload add -64 -64 64 64", "gamerule spawn_radius 0",
                     "gamerule spawnRadius 0", "gamerule block_drops false", "gamerule doTileDrops false"):
            srv.send(cmd_)
        time.sleep(3)

    try:
        setup_world(s)
        if not b.join(P):
            r.check("bot joined", False)
            raise SystemExit(1)
        s.send(f"op {P}")
        time.sleep(1)
        only = set(x for x in a.only.split(",") if x)
        tests = [("multi", lambda: t_multi(c)), ("aim", lambda: t_aim(c)), ("infinite", lambda: t_infinite(c)),
                 ("hold", lambda: t_hold(c)),
                 ("vanilla", lambda: t_vanilla(c)),
                 ("commands", lambda: t_commands(c)), ("weapons", lambda: t_weapons(c)),
                 ("persist", lambda: t_persist(c, restart)), ("double", lambda: t_double(c))]
        for name, fn in tests:
            if only and name not in only:
                continue
            print(f"=== {name}", flush=True)
            try:
                fn()
            except Exception as e:  # noqa: BLE001
                r.check(f"{name}: no exception in the test", False, repr(e))
    finally:
        b.close()
        c.s.stop()
        errs = old_errors + c.s.errors()
        r.check("no exceptions / errors in the server log", not errs, " || ".join(errs[:5]))
        res = r.summary()
        print(json.dumps(res, indent=1))
        if a.out:
            Path(a.out).write_text(json.dumps(res, indent=1))
            Path(a.out).with_suffix(".server.log").write_text("\n".join(old_lines + c.s.lines))
        if lock:
            lock.close()
        sys.exit(1 if res["failed"] else 0)


if __name__ == "__main__":
    main()
