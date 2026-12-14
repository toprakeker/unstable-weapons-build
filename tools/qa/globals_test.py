#!/usr/bin/env python3
"""End-to-end test of every global (/oconfig) system with real players (mineflayer bots), Fabric or Paper.

usage: globals_test.py fabric|paper <jar> <port> [--only a,b] [--mspt] [--out results.json]

Tests (each prints PASS/FAIL): oconfig surface + persistence across a restart, Smart Immortality (no totem /
totem / kill / removed / nuke), proximity chat + death + join + leave at two distances, death sound, death kick,
deathban kick, pearl disappear on/off, orbital ownership (redirect / owner offline / setting off / owner fires),
OSC multi-dimensional, trust gate (non-op refused), performance mode (item drops on/off; --mspt: size-31 nuke
MSPT with and without). Bots need `npm install mineflayer` in QA_NODE_PATH (default
~/test-servers/uw-globals/bot/node_modules).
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


def tp(s, who, x, z, y=STAND):
    s.send(f"tp {who} {x} {y} {z}")


def prep_player(s, who, mode="survival"):
    for c in (f"gamemode {mode} {who}", f"effect clear {who}", f"clear {who}", f"effect give {who} minecraft:saturation infinite 0 true"):
        s.send(c)


def look_vec(b, who, x, y, z):
    m = b.mark()
    b.send(op="look", name=who, pos=[x, y, z])
    b.wait(lambda e: e.get("ev") == "looked" and e.get("name") == who, 5, m)
    time.sleep(0.4)  # the server sees the new rotation with the bot's next movement packet


def fired_at(s, since, weapon="nuke"):
    r = s.wait_for(rf"fired {weapon} at (-?\d+) (-?\d+) (-?\d+) in (\S+) by (\S+)", 8, since)
    return (int(r.group(1)), int(r.group(2)), int(r.group(3)), r.group(4), r.group(5)) if r else None


def forceload(s, x, z, r=48, dim=None):
    pre = f"execute in {dim} run " if dim else ""
    s.send(f"{pre}forceload add {x - r} {z - r} {x + r} {z + r}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("platform", choices=["fabric", "paper"])
    ap.add_argument("jar")
    ap.add_argument("port", type=int)
    ap.add_argument("--only", default="")
    ap.add_argument("--mspt", action="store_true")
    ap.add_argument("--out", default=None)
    a = ap.parse_args()
    only = {x for x in a.only.split(",") if x}

    def want(t):
        return not only or t in only

    lock = q.bench_lock()  # noqa: F841 (held until exit)
    if not q.CI and q.mem_available_mb() < 3500:
        raise SystemExit(f"only {q.mem_available_mb()} MB available, not starting")
    node_path = os.environ.get("QA_NODE_PATH", str(q.HOME / "test-servers/uw-globals/bot/node_modules"))
    d, cmd = q.prepare(a.platform, a.jar, a.port)
    s = q.Server(d, cmd, a.platform)
    R = q.Results(a.platform)
    b = None
    try:
        s.start()
        for c in ("gamerule send_command_feedback true", "time set day", "weather clear",
                  "gamerule advance_time false", "gamerule show_death_messages true",
                  "gamerule spawn_mobs false", "gamerule spawn_patrols false", "kill @e[type=!minecraft:player]"):
            s.send(c)
        b = q.Bots(a.port, node_path)
        for who in ("Alpha", "Bravo", "Charlie"):
            R.check(f"bot {who} joins", b.join(who))
        s.send("op Alpha")
        time.sleep(1)
        for who in ("Alpha", "Bravo", "Charlie"):
            prep_player(s, who)
        s.run("oconfig rod vanilla")

        # ------------------------------------------------------------------ oconfig surface + defaults
        if want("oconfig"):
            out = "\n".join(s.run("oconfig list", 1.0))
            for frag in ("performanceMode = disabled", "orbitalOwnership = disabled", "pearl.disappear = disabled",
                         "death.sound = enabled", "death.kick = disabled", "messages.proximity = disabled",
                         "messages.proximity.range = 50", "No immortal players"):
                R.check(f"oconfig list shows '{frag}'", frag in out, "" if frag in out else out[-400:])
            for c, exp in (("oconfig performanceMode enabled", "performanceMode set to: enabled"),
                           ("oconfig pearl disappear true", "pearl.disappear set to: enabled"),
                           ("oconfig death kick on", "death.kick set to: enabled"),
                           ("oconfig messages proximity range 75", "messages.proximity.range set to: 75"),
                           ("oconfig orbitalOwnership disabled", "orbitalOwnership set to: disabled"),
                           ("oconfig pearl disappear maybe", "Invalid value"),
                           ("oconfig reset", "global settings reset to defaults")):
                out = "\n".join(s.run(c))
                R.check(f"'{c}' -> '{exp}'", exp in out, "" if exp in out else out[-300:])
            out = "\n".join(s.run("oconfig list"))
            R.check("reset restores defaults", "performanceMode = disabled" in out and "messages.proximity.range = 50" in out)
            s.run("oconfig rod vanilla")
            out = "\n".join(s.run("orbital settings systems osc multi-dimensional"))
            R.check("osc multi-dimensional default enabled", "multi-dimensional = enabled" in out, out[-200:])

        # ------------------------------------------------------------------ trust gate
        if want("trust"):
            m = b.mark()
            b.send(op="chat", name="Bravo", text="/oconfig list")
            time.sleep(1.5)
            refused = [e for e in b.events[m:] if e.get("name") == "Bravo" and e.get("ev") == "msg"]
            texts = " | ".join(e["text"] for e in refused)
            R.check("non-op player is refused /oconfig", any(re.search(r"unknown|incomplete|permission", e["text"], re.I)
                                                              for e in refused) and "performanceMode" not in texts, texts[:300])
            out = "\n".join(s.run("orbital permissions trust Bravo", 1.0))
            trust_ok = not re.search(r"unknown|incorrect", out, re.I)
            if trust_ok:
                m = b.mark()
                b.send(op="chat", name="Bravo", text="/oconfig list")
                time.sleep(1.5)
                texts = " | ".join(e["text"] for e in b.events[m:] if e.get("name") == "Bravo" and e.get("ev") == "msg")
                R.check("trusted non-op player is still refused /oconfig", "performanceMode" not in texts, texts[:300])
                s.run("orbital permissions untrust Bravo")
            else:
                print("  (skip) /orbital permissions trust not available in this build")
            m = b.mark()
            b.send(op="chat", name="Alpha", text="/oconfig death kick")
            time.sleep(1.5)
            texts = " | ".join(e["text"] for e in b.events[m:] if e.get("name") == "Alpha")
            R.check("op player may use /oconfig", "death.kick = " in texts, texts[:300])

        # ------------------------------------------------------------------ Smart Immortality
        if want("immortality"):
            X = 600
            forceload(s, X, 0)
            s.run("gamerule natural_health_regeneration false")
            time.sleep(2)
            tp(s, "Alpha", X, 0)
            prep_player(s, "Alpha")
            s.send("effect clear Alpha")
            out = "\n".join(s.run("oconfig immortality add Alpha"))
            R.check("immortality add", "Alpha is now immortal" in out, out[-200:])
            out = "\n".join(s.run("oconfig immortality add Alpha"))
            R.check("immortality add twice -> already immortal", "already immortal" in out, out[-200:])
            out = "\n".join(s.run("oconfig immortality list"))
            R.check("immortality list", "Immortal players (1): Alpha" in out, out[-200:])
            m = b.mark()
            s.send("damage Alpha 1000 minecraft:generic")
            time.sleep(1.0)
            h = s.health("Alpha")
            R.check("immortal, no totem: 1000 damage leaves half a heart", h == 1.0 and not b.got(m, "Alpha", "death"), f"health={h}")
            s.send("damage Alpha 3 minecraft:generic")
            time.sleep(1.0)
            h = s.health("Alpha")
            R.check("immortal at half a heart: next hit keeps half a heart", h == 1.0 and not b.got(m, "Alpha", "death"), f"health={h}")
            # totem: the totem pops instead
            s.send("effect give Alpha minecraft:instant_health 1 5 true")
            time.sleep(1.0)
            s.send("item replace entity Alpha weapon.offhand with minecraft:totem_of_undying")
            time.sleep(0.6)
            m = b.mark()
            s.send("damage Alpha 1000 minecraft:generic")
            time.sleep(1.2)
            totem_left = s.query("execute if items entity Alpha weapon.offhand minecraft:totem_of_undying")
            h = s.health("Alpha")
            R.check("immortal + totem in hand: lethal hit pops the totem", totem_left == 0 and not b.got(m, "Alpha", "death")
                    and h is not None and h > 0, f"totem_left={totem_left} health={h}")
            s.send("item replace entity Alpha weapon.offhand with minecraft:totem_of_undying")
            s.send("effect give Alpha minecraft:instant_health 1 5 true")
            time.sleep(1.2)
            s.send("damage Alpha 5 minecraft:generic")
            time.sleep(0.8)
            totem_left = s.query("execute if items entity Alpha weapon.offhand minecraft:totem_of_undying")
            R.check("immortal + totem: non-lethal hit keeps the totem", totem_left == 1, f"totem_left={totem_left}")
            s.send("item replace entity Alpha weapon.offhand with minecraft:air")
            # nuke on top of the immortal player
            s.send("effect give Alpha minecraft:instant_health 1 5 true")
            time.sleep(1.0)
            s.run("orbital settings systems osc nuke size 3")
            m = b.mark()
            s.send(f"orbital strike {X} {GROUND} 0 nuke")
            time.sleep(12)
            h = s.health("Alpha")
            R.check("immortal player survives a size-3 nuke on top of him", not b.got(m, "Alpha", "death") and h is not None and h >= 1.0,
                    f"health={h} deaths={len(b.got(m, 'Alpha', 'death'))}")
            s.run("orbital settings systems osc nuke size 10")
            # /kill still kills (bypasses invulnerability)
            m = b.mark()
            s.send("kill Alpha")
            dead = b.wait(lambda e: e.get("name") == "Alpha" and e.get("ev") == "death", 5, m)
            R.check("/kill still kills an immortal player", dead is not None)
            time.sleep(2)
            out = "\n".join(s.run("oconfig immortality remove alpha"))
            R.check("immortality remove (case-insensitive name)", "no longer immortal" in out, out[-200:])
            out = "\n".join(s.run("oconfig immortality remove Nobody"))
            R.check("immortality remove unknown -> error", "Nobody is not immortal" in out, out[-200:])
            tp(s, "Alpha", X, 0)
            prep_player(s, "Alpha")
            time.sleep(1)
            m = b.mark()
            s.send("damage Alpha 1000 minecraft:generic")
            R.check("after removal 1000 damage kills", b.wait(lambda e: e.get("name") == "Alpha" and e.get("ev") == "death", 5, m) is not None)
            time.sleep(2)
            s.run("oconfig immortality add Alpha")  # kept for the restart persistence check
            s.run("gamerule natural_health_regeneration true")

        # ------------------------------------------------------------------ proximity messages
        if want("proximity"):
            X = 1200
            forceload(s, X, 0, 120)
            time.sleep(2)
            s.run("oconfig immortality remove Alpha")
            s.run("oconfig messages proximity enabled")
            s.run("oconfig messages proximity range 20")
            tp(s, "Alpha", X, 0)
            tp(s, "Bravo", X + 10, 0)
            tp(s, "Charlie", X + 100, 0)
            for w in ("Alpha", "Bravo", "Charlie"):
                prep_player(s, w)
            time.sleep(2)
            m = b.mark()
            b.send(op="chat", name="Alpha", text="prox-hello-near")
            time.sleep(2)
            R.check("proximity chat: sender sees it", bool(b.got(m, "Alpha", "msg", "prox-hello-near")))
            R.check("proximity chat: player at 10 blocks sees it", bool(b.got(m, "Bravo", "msg", "prox-hello-near")))
            R.check("proximity chat: player at 100 blocks does not", not b.got(m, "Charlie", "msg", "prox-hello-near"))
            # death message + death sound
            m = b.mark()
            s.send("damage Alpha 1000 minecraft:generic")
            time.sleep(2)
            near = [e["text"] for e in b.got(m, "Bravo", "msg", "Alpha")]
            far = [e["text"] for e in b.got(m, "Charlie", "msg", "Alpha")]
            R.check("proximity death message: near player gets it", bool(near), str(near))
            R.check("proximity death message: far player does not", not far, str(far))
            snd = b.got(m, "Bravo", "sound")
            R.check("death sound heard near the death (death.sound default on)", bool(snd), str([e.get("sound") for e in snd][:3]))
            time.sleep(2)
            # join / leave near Bravo only
            s.send("setworldspawn %d %d 0" % (X, STAND))
            s.run("gamerule spawn_radius 0")
            s.run("gamerule respawn_radius 0")
            tp(s, "Alpha", X + 200, 0)
            time.sleep(1)
            m = b.mark()
            R.check("bot Delta joins", b.join("Delta"))
            time.sleep(2)
            s.send(f"tp Delta {X + 2} {STAND} 0")
            time.sleep(1)
            R.check("proximity join: player near the spawn sees 'Delta joined'", bool(b.got(m, "Bravo", "msg", "Delta joined")))
            R.check("proximity join: far player does not", not b.got(m, "Charlie", "msg", "Delta joined"))
            m = b.mark()
            b.send(op="quit", name="Delta")
            time.sleep(2)
            R.check("proximity leave: near player sees 'Delta left'", bool(b.got(m, "Bravo", "msg", "Delta left")))
            R.check("proximity leave: far player does not", not b.got(m, "Charlie", "msg", "Delta left"))
            # disabled: everyone hears
            s.run("oconfig messages proximity disabled")
            m = b.mark()
            b.send(op="chat", name="Bravo", text="prox-hello-all")
            time.sleep(2)
            R.check("proximity off: far player gets chat again", bool(b.got(m, "Charlie", "msg", "prox-hello-all")))
            s.run("oconfig messages proximity range 50")

        # ------------------------------------------------------------------ death kick / deathban kick
        if want("deathkick"):
            X = 1600
            forceload(s, X, 0)
            time.sleep(1)
            tp(s, "Charlie", X, 0)
            prep_player(s, "Charlie")
            s.run("oconfig death kick enabled")
            m = b.mark()
            sm = s.mark()
            s.send("damage Charlie 1000 minecraft:generic")
            k = b.wait(lambda e: e.get("name") == "Charlie" and e.get("ev") in ("kicked", "end"), 8, m)
            kicked = b.got(m, "Charlie", "kicked")
            logged = s.wait_for(r"Charlie lost connection: You died", 3, sm) is not None
            R.check("death kick: the dead player is kicked ('You died.')",
                    (bool(kicked) and "You died" in kicked[0].get("reason", "")) or (logged and k is not None),
                    f"bot={kicked[:1] or k} server_log={logged}")
            s.run("oconfig death kick disabled")
            time.sleep(2)
            R.check("bot Charlie rejoins", b.join("Charlie"))
            time.sleep(1)
            tp(s, "Charlie", X, 0)
            prep_player(s, "Charlie")
            m = b.mark()
            s.send("damage Charlie 1000 minecraft:generic")
            time.sleep(2)
            R.check("death kick off: not kicked", not b.got(m, "Charlie", "kicked") and bool(b.got(m, "Charlie", "death")))
            time.sleep(1)
            # TOS deathban still works (kick form -2)
            s.run("oconfig deathban enabled")
            s.run("oconfig deathban duration -2")
            prep_player(s, "Charlie")
            m = b.mark()
            s.send("damage Charlie 1000 minecraft:generic")
            b.wait(lambda e: e.get("name") == "Charlie" and e.get("ev") in ("kicked",), 8, m)
            kicked = b.got(m, "Charlie", "kicked")
            R.check("deathban (-2 = kick) kicks with the deathban message", bool(kicked) and "Banned" in kicked[0].get("reason", ""),
                    str(kicked[:1]))
            s.run("oconfig deathban duration 30s")
            time.sleep(2)
            R.check("bot Charlie rejoins after the deathban kick", b.join("Charlie"))
            time.sleep(1)
            prep_player(s, "Charlie")
            m = b.mark()
            s.send("damage Charlie 1000 minecraft:generic")
            b.wait(lambda e: e.get("name") == "Charlie" and e.get("ev") in ("kicked",), 8, m)
            time.sleep(1)
            out = "\n".join(s.run("banlist players", 1.0))
            R.check("deathban 30s bans the player", "Charlie" in out, out[-300:])
            s.run("pardon Charlie")
            s.run("oconfig deathban disabled")
            time.sleep(1)
            R.check("bot Charlie rejoins after pardon", b.join("Charlie"))

        # ------------------------------------------------------------------ pearls
        if want("pearl"):
            X = 2000
            forceload(s, X, 0, 64)
            time.sleep(1)
            for vanish in (False, True):
                out = "\n".join(s.run(f"oconfig pearl disappear {'true' if vanish else 'false'}"))
                gr = "\n".join(s.run("gamerule ender_pearls_vanish_on_death"))
                R.check(f"pearl.disappear {vanish} sets the game rule", (("true" if vanish else "false") in gr.lower()), gr[-150:])
                s.send("kill @e[type=minecraft:ender_pearl]")
                tp(s, "Bravo", X, 0)
                prep_player(s, "Bravo")
                s.send("item replace entity Bravo hotbar.0 with minecraft:ender_pearl 4")
                b.send(op="slot", name="Bravo", n=0)
                time.sleep(1)
                m = b.mark()
                b.send(op="lookdir", name="Bravo", yaw=0, pitch=math.pi / 2)  # straight up
                b.wait(lambda e: e.get("ev") == "looked" and e.get("name") == "Bravo", 5, m)
                time.sleep(0.3)
                b.send(op="use", name="Bravo")
                time.sleep(0.25)
                pearls_before = s.query("execute if entity @e[type=minecraft:ender_pearl]")
                s.send("damage Bravo 1000 minecraft:generic")
                time.sleep(0.8)
                pearls_after = s.query("execute if entity @e[type=minecraft:ender_pearl]")
                if vanish:
                    R.check("pearl disappear on: pearl vanishes when the thrower dies", pearls_before >= 1 and pearls_after == 0,
                            f"before={pearls_before} after={pearls_after}")
                else:
                    R.check("pearl disappear off: pearl persists when the thrower dies", pearls_before >= 1 and pearls_after >= 1,
                            f"before={pearls_before} after={pearls_after}")
                time.sleep(3)
            s.run("oconfig pearl disappear false")

        # ------------------------------------------------------------------ ownership
        if want("ownership"):
            X = 2600
            forceload(s, X, 0, 96)
            time.sleep(2)
            s.run("oconfig rod vanilla")
            s.run("oconfig immortality add Alpha")
            s.run("oconfig immortality add Bravo")
            for w in ("Alpha", "Bravo"):
                prep_player(s, w, "creative")
            tp(s, "Alpha", X, 0)
            tp(s, "Bravo", X, 12)
            time.sleep(1.5)
            look_vec(b, "Alpha", X + 30.5, GROUND + 1, 0.5)   # owner looks east
            look_vec(b, "Bravo", X - 29.5, GROUND + 1, 12.5)  # user looks west

            def owned_rod_to_bravo():
                s.send("clear Alpha minecraft:fishing_rod")
                s.send("clear Bravo minecraft:fishing_rod")
                s.run("orbital give Alpha nuke 1 nuke.size=1")
                s.send("item replace entity Bravo hotbar.0 from entity Alpha hotbar.0")
                b.send(op="slot", name="Bravo", n=0)
                time.sleep(0.8)

            s.run("oconfig orbitalOwnership enabled")
            owned_rod_to_bravo()
            out = "\n".join(s.run("data get entity Bravo Inventory[0]", 0.8))
            R.check("given rod carries its owner (item data owner)", "owner" in out and "Alpha" in out, out[-300:])
            look_vec(b, "Bravo", X - 29.5, GROUND + 1, 12.5)
            m = s.mark()
            bm = b.mark()
            b.send(op="use", name="Bravo")
            f = fired_at(s, m)
            R.check("ownership on: another player's shot lands where the OWNER looks", f is not None and abs(f[0] - (X + 30)) <= 1
                    and abs(f[2]) <= 1, f"fired={f} owner aims {X + 30},0 user aims {X - 30},12")
            R.check("ownership redirect is logged", s.wait_for("orbitalOwnership: Bravo used Alpha's weapon", 3, m) is not None)
            # the action bar can reach the bot after the console line (Paper: one run saw [] here)
            b.wait(lambda e: e.get("name") == "Bravo" and e.get("ev") == "actionbar" and "alpha" in (e.get("text") or "").lower(), 3, bm)
            ab = b.got(bm, "Bravo", "actionbar", "Alpha")
            R.check("user is told where it fired", bool(ab), str([e["text"] for e in ab][:2]))
            b.send(op="use", name="Bravo")  # reel: rod breaks
            time.sleep(6)
            # railgun (ITEM weapon, shoots along the shooter's look): used by Bravo, shot by its owner Alpha
            s.send("clear Alpha")  # the railgun must land in hotbar.0
            s.run("orbital give Alpha railgun 1")
            s.send("item replace entity Bravo hotbar.1 from entity Alpha hotbar.0")
            s.send("clear Alpha minecraft:crossbow")
            b.send(op="slot", name="Bravo", n=1)
            time.sleep(0.8)
            m = s.mark()
            b.send(op="use", name="Bravo")
            r = s.wait_for(r"fired railgun at .* by (\S+) \((\w+)\)", 10, m)
            R.check("ownership on: a railgun used by another player is shot by its owner",
                    r is not None and r.group(1) == "Alpha", r.group(0) if r else "no railgun fired")
            s.send("clear Bravo minecraft:crossbow")
            b.send(op="slot", name="Bravo", n=0)
            # owner fires his own rod: normal
            s.send("clear Alpha minecraft:fishing_rod")
            s.run("orbital give Alpha nuke 1 nuke.size=1")
            b.send(op="slot", name="Alpha", n=0)
            time.sleep(0.6)
            look_vec(b, "Alpha", X + 30.5, GROUND + 1, -24.5)  # fresh ground (no crater on the ray)
            m = s.mark()
            b.send(op="use", name="Alpha")
            f = fired_at(s, m)
            R.check("ownership on: the owner fires at his own crosshair", f is not None and abs(f[0] - (X + 30)) <= 1
                    and abs(f[2] + 25) <= 1, f"fired={f}")
            b.send(op="use", name="Alpha")
            time.sleep(6)
            # ownership off: fires at the user's crosshair
            s.run("oconfig orbitalOwnership disabled")
            look_vec(b, "Alpha", X + 30.5, GROUND + 1, 0.5)
            owned_rod_to_bravo()
            look_vec(b, "Bravo", X - 29.5, GROUND + 1, 12.5)
            m = s.mark()
            b.send(op="use", name="Bravo")
            f = fired_at(s, m)
            R.check("ownership off: shot lands where the user looks", f is not None and abs(f[0] - (X - 30)) <= 1
                    and abs(f[2] - 12) <= 1, f"fired={f}")
            b.send(op="use", name="Bravo")
            time.sleep(6)
            # owner offline: refused, rod kept
            s.run("oconfig orbitalOwnership enabled")
            owned_rod_to_bravo()
            b.send(op="quit", name="Alpha")
            time.sleep(2)
            look_vec(b, "Bravo", X - 29.5, GROUND + 1, 12.5)
            m = s.mark()
            bm = b.mark()
            b.send(op="use", name="Bravo")
            time.sleep(3)
            f = fired_at(s, m)
            kept = s.query("execute if items entity Bravo hotbar.0 minecraft:fishing_rod")
            ab = b.got(bm, "Bravo", "actionbar", "offline")
            R.check("ownership on + owner offline: refused, nothing fires, rod kept", f is None and kept == 1 and bool(ab),
                    f"fired={f} rod_kept={kept} msg={[e['text'] for e in ab][:1]}")
            R.check("bot Alpha rejoins", b.join("Alpha"))
            time.sleep(1)
            # unstable rod mode: cast = bobber out, reel = fire at the bobber; owned by Alpha -> Alpha's crosshair
            s.run("oconfig rod unstable")
            tp(s, "Alpha", X, 0)
            prep_player(s, "Alpha", "creative")
            time.sleep(1)
            look_vec(b, "Alpha", X + 30.5, GROUND + 1, -49.5)  # fresh ground (no crater on the ray)
            owned_rod_to_bravo()
            look_vec(b, "Bravo", X - 9.5, GROUND + 1, 12.5)
            m = s.mark()
            b.send(op="use", name="Bravo")
            time.sleep(3)
            b.send(op="use", name="Bravo")
            f = fired_at(s, m)
            R.check("ownership on, unstable rod: reeling another player's rod fires where the owner looks",
                    f is not None and abs(f[0] - (X + 30)) <= 3 and abs(f[2] + 50) <= 3, f"fired={f} owner aims {X + 30},-50")
            s.run("oconfig rod vanilla")
            s.run("oconfig orbitalOwnership disabled")
            s.send("clear Bravo minecraft:fishing_rod")

        # ------------------------------------------------------------------ multi-dimensional
        if want("multidim"):
            s.send("execute in minecraft:the_nether run forceload add -16 -16 16 16")
            time.sleep(3)
            s.run("orbital settings systems osc multi-dimensional disabled")
            m = s.mark()
            out = "\n".join(s.run("execute in minecraft:the_nether run orbital strike 0 64 0 nuke", 1.5))
            R.check("multi-dimensional off: nuke refused in the Nether", "only works in the Overworld" in out and
                    s.wait_for(r"fired nuke .* in \S*nether\S* by .*TNT", 1, m) is None, out[-200:])
            out = "\n".join(s.run("execute in minecraft:the_nether run orbital strike 0 64 0 stab", 1.5))
            R.check("multi-dimensional off: stab refused in the Nether", "only works in the Overworld" in out, out[-200:])
            s.run("orbital settings systems osc nuke size 1")
            s.run("orbital settings systems osc multi-dimensional enabled")
            m = s.mark()
            s.run("execute in minecraft:the_nether run orbital strike 0 64 0 nuke", 1.5)
            tnt = s.query("execute in minecraft:the_nether if entity @e[type=minecraft:tnt]")
            R.check("multi-dimensional on: nuke fires in the Nether", tnt > 0, f"nether tnt={tnt}")
            s.run("orbital settings systems osc nuke size 10")
            s.send("execute in minecraft:the_nether run forceload remove all")

        # ------------------------------------------------------------------ performance mode: drops
        if want("performance"):
            s.run("orbital settings systems osc nuke size 4")
            counts = {}
            for mode, X in (("off", 3600), ("on", 4200)):
                s.run(f"oconfig performanceMode {'enabled' if mode == 'on' else 'disabled'}")
                forceload(s, X, 0, 96)
                time.sleep(4)
                s.send(f"orbital strike {X} {GROUND} 0 nuke")
                time.sleep(25)
                counts[mode] = s.query(f"execute if entity @e[type=minecraft:item,x={X},y={GROUND},z=0,distance=..120]")
                air = s.query(f"execute if block {X} {GROUND} 0 minecraft:air")
                print(f"   performanceMode {mode}: {counts[mode]} item entities, centre air={air}")
                s.send(f"kill @e[type=minecraft:item,x={X},y={GROUND},z=0,distance=..140]")
            R.check("performance mode off: orbital nuke drops block items", counts["off"] > 10, str(counts))
            R.check("performance mode on: orbital nuke drops no block items", counts["on"] == 0, str(counts))
            s.run("oconfig performanceMode disabled")
            s.run("orbital settings systems osc nuke size 10")

        # ------------------------------------------------------------------ persistence (restart)
        if want("persist"):
            s.run("oconfig immortality add Bravo")
            s.run("oconfig death sound disabled")
            s.run("oconfig messages proximity range 33")
            b.close()
            b = None
            rc = s.stop()
            R.check("server stops cleanly", rc == 0, f"rc={rc}")
            s = q.Server(d, cmd, a.platform)
            s.start()
            out = "\n".join(s.run("oconfig list", 1.0))
            R.check("restart keeps global settings", "death.sound = disabled" in out and "messages.proximity.range = 33" in out, out[-500:])
            R.check("restart keeps the immortal list", "Bravo" in out and "Immortal players" in out, out[-200:])
            s.run("oconfig reset")

        # ------------------------------------------------------------------ MSPT, size-31 nuke
        if a.mspt:
            s.run("oconfig performanceMode disabled")
            res = {}
            for mode, X in (("off", 6000), ("on", 8000)):
                s.run(f"oconfig performanceMode {'enabled' if mode == 'on' else 'disabled'}")
                s.run("orbital settings systems osc nuke size 31")
                for qx in (-240, 0):  # /forceload takes at most 256 chunks per call
                    for qz in (-240, 0):
                        s.send(f"forceload add {X + qx} {qz} {X + qx + 239} {qz + 239}")
                time.sleep(25)
                samples = []
                s.send(f"orbital strike {X} {GROUND} 0 nuke")
                t0 = time.time()
                while time.time() - t0 < 70:
                    v = mspt(s)
                    if v is not None:
                        samples.append(v)
                    time.sleep(2)
                items = s.query(f"execute if entity @e[type=minecraft:item,x={X},y={GROUND},z=0,distance=..300]")
                avgs = [x[0] for x in samples]
                res[mode] = {"samples": samples, "mean_avg": sum(avgs) / len(avgs) if avgs else None,
                             "peak_avg": max(avgs) if avgs else None,
                             "worst_tick": max(x[1] for x in samples) if samples else None, "items": items}
                print(f"   MSPT performanceMode {mode}: {res[mode]}")
                s.send(f"kill @e[type=minecraft:item,x={X},y={GROUND},z=0,distance=..320]")
                s.send("forceload remove all")
                time.sleep(5)
            R.check("MSPT measured for a size-31 nuke with and without performance mode",
                    bool(res.get("off", {}).get("samples")) and bool(res.get("on", {}).get("samples")), json.dumps(
                        {k: {kk: (round(vv, 1) if isinstance(vv, float) else vv) for kk, vv in v.items() if kk != "samples"}
                         for k, v in res.items()}))
            R.items[-1]["mspt"] = res
            s.run("oconfig reset")
    finally:
        if b:
            b.close()
        errs = s.errors() if s.p else []
        R.check("no exceptions / errors in the server log", not errs, "\n".join(errs[:10]))
        s.stop()
    summ = R.summary()
    print(json.dumps({k: v for k, v in summ.items() if k != "results"}))
    if a.out:
        Path(a.out).write_text(json.dumps(summ, indent=1))
        log = d / "logs" / "latest.log"
        if log.exists():
            Path(a.out).with_suffix(".server.log").write_text(log.read_text(errors="replace"))
    return 0 if summ["failed"] == 0 else 1


def mspt(s):
    """(average, worst) tick time in ms the server reports for its recent window
    (Fabric: /tick query average + P99 of the last 100 ticks; Paper: /mspt 5 s avg + 5 s max)."""
    if s.platform == "paper":
        for l in s.run("mspt", 0.8):
            m = re.search(r"(\d+(?:[.,]\d+)?)/(\d+(?:[.,]\d+)?)/(\d+(?:[.,]\d+)?)", l)  # locale may use a comma
            if m:
                return float(m.group(1).replace(",", ".")), float(m.group(3).replace(",", "."))
        return None
    text = " ".join(s.run("tick query", 0.8))
    avg = re.search(r"Average time per tick: (\d+(?:[.,]\d+)?)\s*ms", text)
    p99 = re.search(r"P99: (\d+(?:[.,]\d+)?)\s*ms", text)
    if not avg:
        return None
    f = lambda m: float(m.group(1).replace(",", "."))  # noqa: E731
    return f(avg), f(p99) if p99 else f(avg)


if __name__ == "__main__":
    sys.exit(main())
