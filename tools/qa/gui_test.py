#!/usr/bin/env python3
"""Chest-GUI menus with real players (mineflayer bots, tools/qa/bots.js), Fabric or Paper.

usage: gui_test.py fabric|paper <jar or dist dir> <port> [--only a,b] [--out results.json]

  give       op bot: /orbital opens the main menu; Get tools lists only tools; Get weapons (only weapons) -> Nuke -> Rings -> Smaller (shift: 5 rings) -> Give:
             a fishing rod "Nuke Shot (Rings)" with the lore "Variant: Rings" is in the inventory, the menu closed,
             the log has "menu: GuiOp got 1 nuke rings ... nuke.size=5"
  settings   Weapon settings -> Nuke & Stab: toggle "Keep nuke shapes apart" (config file: false), Explosion size
             left click (11) and shift-right (1), Reset to default (10 / true again); the page shows the new value
  server     Server options: Performance mode on (config file: true), off again; Immortal players picker
  rods       a rod armed with /orbital rods arm shows in My rods; left click fires it (log), Disarm all
  magazine   two queued strikes show in Magazine; Fire all fires both (log); Clear empties it
  safety     shift-click, number key and right click on menu buttons / filler and clicks into the own inventory move
             nothing (no menu item ends up in the bot's inventory or cursor)
  guest      a non-op, non-trusted bot sees only My rods and Help; /orbital help stays text
  multi      two bots with menus open at once stay independent; a bot that disconnects with the menu open leaves no error
Host rules (bench lock, MemAvailable, nice, Xmx2G, 127.0.0.1) as in qalib.py. Server dir ~/test-servers/uw-gui/qa.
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
OP, GUEST = "GuiOp", "GuiGuest"


class Ctx:
    def __init__(self, s, b, r, d, platform):
        self.s, self.b, self.r, self.d, self.platform = s, b, r, d, platform

    def chat(self, who, text, settle=0.8):
        self.b.send(op="chat", name=who, text=text)
        time.sleep(settle)

    def window(self, who):
        m = self.b.mark()
        self.b.send(op="window", name=who)
        return self.b.wait(lambda e: e.get("ev") == "window" and e.get("name") == who, 5, m) or {}

    def wait_window(self, who, title=None, timeout=8.0, gone=False):
        """Polls the bot's open window until its title is `title` (or no window with gone=True)."""
        end = time.time() + timeout
        w = {}
        while time.time() < end:
            w = self.window(who)
            if gone and not w.get("open"):
                return w
            if not gone and w.get("open") and (title is None or w.get("title") == title):
                return w
            time.sleep(0.25)
        return w

    @staticmethod
    def labels(w):
        return [x.get("label") for x in w.get("slots", [])]

    @staticmethod
    def slot_of(w, label):
        for x in w.get("slots", []):
            if x.get("label") == label:
                return x["slot"]
        for x in w.get("slots", []):
            if (x.get("label") or "").startswith(label):
                return x["slot"]
        return None

    def lore_of(self, w, label):
        for x in w.get("slots", []):
            if x.get("label") == label or (x.get("label") or "").startswith(label):
                return x.get("lore") or []
        return []

    def click(self, who, label, mode=0, button=0, title=None, settle=0.5):
        """Clicks the slot named `label` of the open window; waits for the next page when `title` is given."""
        w = self.window(who)
        slot = self.slot_of(w, label)
        if slot is None:
            self.r.check(f"button '{label}' on '{w.get('title')}'", False, str(self.labels(w))[:300])
            return None
        m = self.b.mark()
        self.b.send(op="click", name=who, slot=slot, mode=mode, button=button)
        self.b.wait(lambda e: e.get("name") == who and e.get("ev") in ("clicked", "error"), 5, m)
        time.sleep(settle)
        return self.wait_window(who, title) if title else self.window(who)

    def inv(self, who):
        m = self.b.mark()
        self.b.send(op="inv", name=who)
        return self.b.wait(lambda e: e.get("ev") == "inv" and e.get("name") == who, 5, m) or {}

    def config(self) -> str:
        p = self.d / ("config/unstableweapons.json" if self.platform == "fabric" else "plugins/UnstableWeapons/config.yml")
        try:
            return p.read_text()
        except OSError:
            return ""

    def cfg_value(self, scope, key):
        """A value from the config file as text ('true', '11', ...)."""
        txt = self.config()
        if self.platform == "fabric":
            try:
                j = json.loads(txt)
            except ValueError:
                return None
            sec = j.get("global", {}) if scope == "global" else j.get("systems", {}).get(scope, {})
            v = sec.get(key)
            return None if v is None else str(v).lower()
        # Paper YAML: "<key>: <value>" under global: / systems: <scope>:
        block = txt
        if scope == "global":
            m = re.search(r"(?ms)^global:\n(.*?)(?=^\S)", txt + "\nend:\n")
        else:
            m = re.search(r"(?ms)^  " + re.escape(scope) + r":\n(.*?)(?=^  \S|^\S)", txt + "\nend:\n")
        if m:
            block = m.group(1)
        m = re.search(r"(?m)^\s+'?" + re.escape(key) + r"'?: (.*)$", block)
        return None if not m else m.group(1).strip().strip("'\"").lower()

    def cfg_wait(self, scope, key, want, timeout=5.0):
        end = time.time() + timeout
        v = None
        while time.time() < end:
            v = self.cfg_value(scope, key)
            if v is not None and v.rstrip("0").rstrip(".") == str(want).lower().rstrip("0").rstrip("."):
                return True, v
            time.sleep(0.3)
        return False, v

    def open_main(self, who):
        self.chat(who, "/orbital", 0.3)
        return self.wait_window(who, "Unstable Weapons")


def menu_items_leaked(inv) -> list[str]:
    names = {"Get weapons", "Get tools", "My rods", "Magazine", "Weapon settings", "Tool settings", "Server options", "Help",
             "Close", " ", "Back"}
    leaked = [i.get("label") for i in inv.get("items", []) if i.get("label") in names]
    cur = inv.get("cursor")
    if cur and cur.get("label") in names:
        leaked.append("cursor:" + cur.get("label"))
    return leaked


# ---------------------------------------------------------------------------------------------- tests

def t_give(c):
    s, r = c.s, c.r
    s.send(f"clear {OP}")
    time.sleep(0.6)
    w = c.open_main(OP)
    r.check("give: bare /orbital opens the main menu", w.get("title") == "Unstable Weapons", str(w.get("title")))
    lab = c.labels(w)
    r.check("give: op sees every main button", all(x in lab for x in
            ("Get weapons", "Get tools", "My rods", "Magazine", "Weapon settings", "Tool settings", "Server options", "Help")),
            str(lab))
    w = c.click(OP, "Get tools", title="Get tools")
    r.check("give: tool picker lists mafia, thorns, stasis, the totems, magazine and no weapon", w is not None and all(
            x in c.labels(w) for x in ("Mafia Rod", "Thorns Machine", "Stasis Rod", "Stasis Totem", "Totem of Null", "Magazine Rod"))
            and not any(x in c.labels(w) for x in ("Nuke", "Wither Cannon")), str(c.labels(w) if w else None))
    c.click(OP, "Back", title="Unstable Weapons")
    w = c.click(OP, "Get weapons", title="Get weapons")
    r.check("give: weapon picker opens", w.get("title") == "Get weapons", str(w.get("title")))
    r.check("give: weapon picker lists the weapons and no tool", all(x in c.labels(w) for x in
            ("Nuke", "Stab", "Wither Cannon", "Orbital Wolves", "Railgun", "Boss Cannon", "Sonic Resonator"))
            and not any(x in c.labels(w) for x in ("Thorns Machine", "Stasis Rod", "Mafia Rod")), str(c.labels(w)))
    w = c.click(OP, "Nuke", title="Nuke: pick a variant")
    r.check("give: nuke variants page", all(x in c.labels(w) for x in
            ("Default", "Rings", "Mushroom", "Supernova", "Redstone", "Compressed")), str(c.labels(w)))
    r.check("give: variant lore says what it does", any("even rings" in l.lower() for l in c.lore_of(w, "Rings")),
            str(c.lore_of(w, "Rings")))
    w = c.click(OP, "Rings", title="Nuke (Rings)")
    r.check("give: amount page", w.get("title") == "Nuke (Rings)" and "Give" in c.labels(w), str(c.labels(w)))
    w = c.click(OP, "Smaller", mode=1)  # shift: -5 rings
    time.sleep(0.4)
    w = c.window(OP)
    r.check("give: size selector shift-click 10 -> 5", "Explosion size: 5" in c.labels(w), str(c.labels(w)))
    m = s.mark()
    c.click(OP, "Give")
    gone = c.wait_window(OP, gone=True, timeout=5)
    r.check("give: menu closes after Give", not gone.get("open"), str(gone.get("title")))
    rods, inv = [], {}
    for _ in range(12):  # the bot sees the slot update a moment after the screen closed
        time.sleep(0.5)
        inv = c.inv(OP)
        rods = [i for i in inv.get("items", []) + inv.get("via_window", []) if i.get("item") == "fishing_rod"]
        if rods:
            break
    data = " ".join(s.run(f"data get entity {OP} Inventory", 0.8))
    r.check("give: server: a fishing rod named 'Nuke Shot (Rings)' with 'Variant: Rings' lore in the inventory",
            "fishing_rod" in data and "Nuke Shot (Rings)" in data and "Variant: Rings" in data, data[-400:])
    errs = [e for e in c.b.events if e.get("ev") == "error"][-2:]
    r.check("give: the player sees the rod 'Nuke Shot (Rings)'", any(i.get("label") == "Nuke Shot (Rings)" for i in rods),
            (str(rods) if rods else str(inv) + str(errs))[:400])
    r.check("give: the player sees the lore 'Variant: Rings'",
            any(any("Variant: Rings" in l for l in i.get("lore", [])) for i in rods), str(rods)[:300])
    r.check("give: server log 'menu: GuiOp got 1 nuke rings ... nuke.size=5'",
            s.wait_for(rf"menu: {OP} got 1 nuke rings.*nuke\.size=5", 5, m) is not None)
    if c.platform == "fabric":
        n = s.query(f"execute if items entity {OP} container.* minecraft:fishing_rod[minecraft:custom_data~"
                    "{unstableweapons:{overrides:{\"nuke.type\":\"rings\",\"nuke.size\":\"5\"}}}]")
        r.check("give: item data carries nuke.type=rings, nuke.size=5 (execute if items)", n >= 1, str(n))


def t_settings(c):
    s, r = c.s, c.r
    c.open_main(OP)
    w = c.click(OP, "Weapon settings", title="Weapon settings")
    r.check("settings: weapon systems page", "Nuke & Stab" in c.labels(w) and "Wither Cannon" in c.labels(w), str(c.labels(w)))
    w = c.click(OP, "Nuke & Stab", title="Nuke & Stab settings")
    r.check("settings: osc page has plain names", all(x in c.labels(w) for x in
            ("Explosion size", "Nuke shape", "Keep nuke shapes apart")), str(c.labels(w)))
    r.check("settings: no dotted key names", not any("." in (x or "") for x in c.labels(w)), str(c.labels(w)))
    before = c.cfg_value("osc", "nuke.isolateStrikes")
    w = c.click(OP, "Keep nuke shapes apart")
    ok, v = c.cfg_wait("osc", "nuke.isolateStrikes", "false")
    r.check("settings: boolean toggle saved to the config file (isolateStrikes false)", ok, f"{before} -> {v}")
    time.sleep(0.3)
    lore = c.lore_of(c.window(OP), "Keep nuke shapes apart")
    r.check("settings: button shows the new value", any(l == "Now: Off" for l in lore), str(lore))
    c.click(OP, "Explosion size")  # +1
    ok, v = c.cfg_wait("osc", "nuke.size", "11")
    r.check("settings: number +1 saved (nuke.size 11)", ok, str(v))
    c.click(OP, "Explosion size", mode=1, button=1)  # shift-right: -10
    ok, v = c.cfg_wait("osc", "nuke.size", "1")
    r.check("settings: shift-right -10 saved (nuke.size 1)", ok, str(v))
    c.click(OP, "Explosion size", button=1)  # -1 at the minimum
    time.sleep(0.5)
    ok, v = c.cfg_wait("osc", "nuke.size", "1", 1.5)
    r.check("settings: clamped at the minimum (still 1)", ok, str(v))
    c.click(OP, "Reset to default")
    ok1, v1 = c.cfg_wait("osc", "nuke.size", "10")
    ok2, v2 = c.cfg_wait("osc", "nuke.isolateStrikes", "true")
    r.check("settings: Reset to default (10, true) saved", ok1 and ok2, f"{v1} {v2}")
    c.b.send(op="close", name=OP)
    time.sleep(0.5)


def t_server(c):
    s, r = c.s, c.r
    c.open_main(OP)
    w = c.click(OP, "Server options", title="Server options")
    lab = c.labels(w)
    r.check("server: options page", all(x in lab for x in ("Rod mode", "Performance mode", "Weapon ownership",
            "Proximity messages", "Kick on death", "Pearls vanish on death", "Works in every dimension",
            "Totem stasis (barrels)", "Immortal players")), str(lab))
    c.click(OP, "Performance mode")
    ok, v = c.cfg_wait("global", "performanceMode", "true")
    r.check("server: Performance mode on saved", ok, str(v))
    c.click(OP, "Performance mode")
    ok, v = c.cfg_wait("global", "performanceMode", "false")
    r.check("server: Performance mode off again", ok, str(v))
    w = c.click(OP, "Immortal players", title="Immortal players")
    r.check("server: immortal picker lists the online players", OP in c.labels(w), str(c.labels(w)))
    m = s.mark()
    c.click(OP, OP)
    r.check("server: immortal picker adds the player", s.wait_for(f"menu: {OP} set immortality of {OP} on", 5, m) is not None)
    out = s.run("oconfig immortality list", 0.8)
    r.check("server: /oconfig immortality list shows it", any(OP in l for l in out), " | ".join(out)[-200:])
    c.click(OP, OP)
    c.b.send(op="close", name=OP)
    time.sleep(0.5)


def t_rods(c):
    s, r = c.s, c.r
    s.send("orbital rods clear")
    s.send("orbital settings systems osc nuke size 1")
    time.sleep(0.5)
    c.chat(OP, f"/orbital rods arm 40 {GROUND} 40 nuke guirod1", 1.0)
    w = c.open_main(OP)
    w = c.click(OP, "My rods", title="My rods")
    lore = c.lore_of(w, "Nuke")
    r.check("rods: My rods lists the armed rod with its target", any(f"Target: 40 {GROUND + 1} 40" in l or
            f"Target: 40 {GROUND} 40" in l for l in lore), str(c.labels(w)) + str(lore))
    m = s.mark()
    c.click(OP, "Nuke")  # left click: fire
    r.check("rods: left click fires the rod", s.wait_for(r"fired nuke at 40 ", 8, m) is not None)
    time.sleep(0.5)
    r.check("rods: fired rod left the list", "Nuke" not in c.labels(c.window(OP)), str(c.labels(c.window(OP))))
    c.chat(OP, f"/orbital rods arm 60 {GROUND} 60 nuke guirod2", 0.6)
    c.chat(OP, f"/orbital rods arm 62 {GROUND} 60 nuke guirod3", 0.6)
    c.b.send(op="close", name=OP)
    time.sleep(0.4)
    c.open_main(OP)
    c.click(OP, "My rods", title="My rods")
    c.click(OP, "Disarm all")
    time.sleep(0.5)
    r.check("rods: Disarm all empties the list", "No armed rods" in c.labels(c.window(OP)), str(c.labels(c.window(OP))))
    out = " ".join(s.run("orbital rods count", 0.8))
    r.check("rods: rods count 0", re.search(r"\b0 armed rod", out) is not None, out[-120:])
    c.b.send(op="close", name=OP)
    s.send("orbital settings systems osc reset")
    time.sleep(3)


def t_safety(c):
    s, r = c.s, c.r
    s.send(f"clear {OP}")
    time.sleep(0.5)
    w = c.open_main(OP)
    size = w.get("size") or 27
    slot = c.slot_of(w, "Get weapons")
    for mode, button, what in ((1, 0, "shift-click"), (0, 1, "right click on filler"), (2, 0, "number key 1")):
        target = slot if what != "right click on filler" else 0
        m = c.b.mark()
        c.b.send(op="click", name=OP, slot=target, mode=mode, button=button)
        c.b.wait(lambda e: e.get("name") == OP and e.get("ev") in ("clicked", "error"), 5, m)
        time.sleep(0.6)
    # a click into the own inventory part of the window (first own slot) and back into the menu
    m = c.b.mark()
    c.b.send(op="click", name=OP, slot=size, mode=0, button=0)
    c.b.wait(lambda e: e.get("name") == OP and e.get("ev") in ("clicked", "error"), 5, m)
    time.sleep(0.6)
    c.b.send(op="close", name=OP)
    time.sleep(0.8)
    inv = c.inv(OP)
    leaked = menu_items_leaked(inv)
    r.check("safety: no menu item reached the inventory or cursor", not leaked, str(leaked))
    w = c.open_main(OP)
    r.check("safety: menu still works afterwards", w.get("title") == "Unstable Weapons")
    c.b.send(op="close", name=OP)
    time.sleep(0.4)


def t_guest(c):
    s, r = c.s, c.r
    if not c.b.join(GUEST):
        r.check("guest: joined", False)
        return
    s.send(f"deop {GUEST}")
    s.send(f"tp {GUEST} 4.5 {STAND} 4.5")
    time.sleep(1.5)
    w = c.open_main(GUEST)
    lab = c.labels(w)
    r.check("guest: menu opens for a non-op", w.get("title") == "Unstable Weapons", str(w.get("title")))
    r.check("guest: sees My rods and Help", "My rods" in lab and "Help" in lab, str(lab))
    r.check("guest: no settings / server options / get weapons", not any(x in lab for x in
            ("Weapon settings", "Tool settings", "Server options", "Get weapons", "Get tools", "Magazine")), str(lab))
    c.b.send(op="close", name=GUEST)
    time.sleep(0.4)
    m = c.b.mark()
    c.chat(GUEST, "/orbital help", 1.2)
    texts = [e.get("text", "") for e in c.b.events[m:] if e.get("name") == GUEST and e.get("ev") == "msg"]
    r.check("guest: /orbital help stays text", any("Unstable Weapons" in t for t in texts), str(texts)[-200:])


def t_multi(c):
    s, r = c.s, c.r
    c.open_main(OP)
    wg = c.open_main(GUEST)
    c.click(OP, "Get weapons", title="Get weapons")
    wo = c.window(OP)
    wg = c.window(GUEST)
    r.check("multi: two open menus are independent", wo.get("title") == "Get weapons" and wg.get("title") == "Unstable Weapons",
            f"{wo.get('title')} / {wg.get('title')}")
    m = s.mark()
    c.b.send(op="quit", name=GUEST)
    time.sleep(2)
    errs = [l for l in s.log_since(m) if re.search(r"ERROR|Exception", l)]
    r.check("multi: disconnect with an open menu logs no error", not errs, " | ".join(errs)[:300])
    c.click(OP, "Back", title="Unstable Weapons")
    r.check("multi: the other menu still works", c.window(OP).get("title") == "Unstable Weapons")
    c.b.send(op="close", name=OP)


def t_magazine(c):
    s, r = c.s, c.r
    s.send("orbital settings systems osc nuke size 1")
    time.sleep(0.4)
    c.chat(OP, "/orbital strike magazine clear", 0.6)
    c.chat(OP, f"/orbital strike magazine add 70 {GROUND} 70 nuke", 0.6)
    c.chat(OP, f"/orbital strike magazine add 74 {GROUND} 70 nuke", 0.6)
    c.open_main(OP)
    w = c.click(OP, "Magazine", title="Magazine")
    lab = c.labels(w)
    r.check("magazine: lists the queued strikes", "#1 Nuke" in lab and "#2 Nuke" in lab, str(lab))
    r.check("magazine: fire all / in sequence / clear buttons", all(x in lab for x in ("Fire all", "Fire in sequence", "Clear")), str(lab))
    m = s.mark()
    c.click(OP, "Fire all")
    r.check("magazine: Fire all fires both strikes", s.wait_for(r"fired nuke at 74 ", 8, m) is not None
            and s.wait_for(r"fired nuke at 70 ", 8, m) is not None)
    c.click(OP, "Clear")
    time.sleep(0.5)
    r.check("magazine: Clear empties it", "Magazine is empty" in c.labels(c.window(OP)), str(c.labels(c.window(OP))))
    c.b.send(op="close", name=OP)
    s.send("orbital settings systems osc reset")
    time.sleep(3)


TESTS = (("give", t_give), ("settings", t_settings), ("server", t_server), ("rods", t_rods), ("magazine", t_magazine),
         ("safety", t_safety), ("guest", t_guest), ("multi", t_multi))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("platform", choices=["fabric", "paper"])
    ap.add_argument("jar")
    ap.add_argument("port", type=int)
    ap.add_argument("--only", default="")
    ap.add_argument("--out", default="")
    a = ap.parse_args()
    lock = q.bench_lock()  # noqa: F841 (held until exit)
    if not q.CI and q.mem_available_mb() < 3500:
        raise SystemExit(f"only {q.mem_available_mb()} MB available")
    root = Path(os.path.expanduser("~")) / "test-servers" / "uw-gui" / "qa"
    d, cmd = q.prepare(a.platform, a.jar, a.port, root=root)
    s = q.Server(d, cmd, a.platform)
    r = q.Results(a.platform)
    s.start()
    node_path = os.environ.get("QA_NODE_PATH", str(Path(os.path.expanduser("~")) / "test-servers/uw-globals/bot/node_modules"))
    b = q.Bots(a.port, node_path)
    c = Ctx(s, b, r, d, a.platform)
    try:
        for cmd_ in ("gamerule advance_time false", "gamerule advance_weather false", "time set 6000", "gamerule spawn_mobs false",
                     f"setworldspawn 0 {STAND} 0", "forceload add -16 -16 96 96", "gamerule spawn_radius 0"):
            s.send(cmd_)
        time.sleep(2)
        if not b.join(OP):
            r.check(f"{OP} joined", False)
        else:
            s.send(f"op {OP}")
            s.send(f"tp {OP} 0.5 {STAND} 0.5")
            s.send(f"gamemode creative {OP}")
            time.sleep(1.5)
            only = set(x for x in a.only.split(",") if x)
            for name, fn in TESTS:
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
    print(f"gui {a.platform}: {summ['passed']} passed, {summ['failed']} failed", flush=True)
    if a.out:
        Path(a.out).parent.mkdir(parents=True, exist_ok=True)
        Path(a.out).write_text(json.dumps(summ, indent=1))
    return 1 if summ["failed"] else 0


if __name__ == "__main__":
    sys.exit(main())
