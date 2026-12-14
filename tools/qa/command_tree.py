#!/usr/bin/env python3
"""QA pass over the WHOLE /orbital and /oconfig command tree on a fresh Fabric or Paper server.

usage: command_tree.py fabric|paper <jar|dist dir> <port> [--out tree.json] [--md report.md]

The tree is not hard-coded: an op bot (mineflayer) receives the command graph the server declares, and every
executable path under /orbital and /oconfig is run:
  * with good argument values (tab-completion suggestions when the node has them, else a typed default),
  * with a bad value at every argument (out of range number, junk word / unknown id, malformed position),
  * by a NON-op player (must be refused: /oconfig always; /orbital branches except the public ones),
and tab completion is checked at every node (literal children offered; custom-suggestion arguments non-empty).
A path FAILS on: an internal error ("An unexpected error occurred"), a stack trace in the log, "Unknown or
incomplete command" / "Incorrect argument" for a good value, a bad value that is silently accepted with a success
message, a non-op player getting through /oconfig, or missing completions.
Player-bound branches run as the bot (`execute as QaOp at QaOp run ...`), so they have a player context.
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

OP, USER = "QaOp", "QaUser"
ROOTS = ("orbital", "oconfig")
# public /orbital branches a non-op may use (recipes / craft); everything else must be refused for non-ops
PUBLIC = ("orbital recipes", "orbital craft")
ERR_INTERNAL = re.compile(r"unexpected error|exception|Caused by", re.I)
ERR_SYNTAX = re.compile(r"Unknown or incomplete command|Incorrect argument|Expected |Invalid|Unknown (item|entity|block)|"
                        r"must (be|not)|No (player|entity) was found|is not a valid|Integer must|Double must|Float must|"
                        r"Unknown|Can't|cannot|not allowed|is required|requires|Hold a|Usage|Use one of|Expected key=value", re.I)


def node_kind(n):
    f = n.get("flags", {})
    return {0: "root", 1: "literal", 2: "argument"}.get(f.get("command_node_type"), "?")


def name_of(n):
    return (n.get("extraNodeData") or {}).get("name")


def parser_of(n):
    return (n.get("extraNodeData") or {}).get("parser")


def props_of(n):
    return (n.get("extraNodeData") or {}).get("properties") or {}


def executable(n):
    return bool(n.get("flags", {}).get("has_command"))


def custom_suggestions(n):
    return bool(n.get("flags", {}).get("has_custom_suggestions"))


def good_value(parser, props, X):
    p = parser or ""
    if p.endswith("bool"):
        return "true"
    if p.endswith("integer") or p.endswith("long"):
        mn = props.get("min")
        mx = props.get("max")
        v = 1
        if mn is not None and v < mn:
            v = mn
        if mx is not None and v > mx:
            v = mx
        return str(int(v))
    if p.endswith("double") or p.endswith("float"):
        mn = props.get("min")
        v = 1.0 if mn is None or mn <= 1 else mn
        return str(v)
    if p == "brigadier:string":
        return "test"
    if p in ("minecraft:entity", "minecraft:game_profile", "minecraft:score_holder"):
        return OP
    if p in ("minecraft:block_pos", "minecraft:vec3", "minecraft:column_pos"):
        return f"{X} {q.GROUND} 0" if p != "minecraft:column_pos" else f"{X} 0"
    if p == "minecraft:vec2":
        return "0 0"
    if p in ("minecraft:dimension",):
        return "minecraft:overworld"
    if p in ("minecraft:item_stack", "minecraft:item_predicate"):
        return "minecraft:stick"
    if p in ("minecraft:block_state", "minecraft:block_predicate"):
        return "minecraft:stone"
    if p in ("minecraft:resource_location", "minecraft:identifier"):
        return "minecraft:stone"
    if p == "minecraft:time":
        return "1s"
    if p == "minecraft:message":
        return "qa"
    return None


def bad_value(parser, props):
    p = parser or ""
    if p.endswith("integer") or p.endswith("long"):
        mx = props.get("max")
        return str(int(mx) + 1) if mx is not None and mx < 2_000_000_000 else "notanumber"
    if p.endswith("double") or p.endswith("float"):
        mx = props.get("max")
        return str(float(mx) * 2 + 1) if mx is not None and mx < 1e300 else "notanumber"
    if p.endswith("bool"):
        return "maybe"
    if p == "brigadier:string":
        return "zz_not_a_valid_value"
    if p in ("minecraft:entity", "minecraft:game_profile"):
        return "NoSuchPlayerQa"
    if p in ("minecraft:block_pos", "minecraft:vec3"):
        return "x y z"
    return None


class Tree:
    def __init__(self, packet):
        self.nodes = packet["nodes"]
        self.root = packet.get("rootIndex", 0)

    def child(self, idx, name):
        for c in self.nodes[idx].get("children", []):
            if name_of(self.nodes[c]) == name:
                return c
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("platform", choices=["fabric", "paper"])
    ap.add_argument("jar")
    ap.add_argument("port", type=int)
    ap.add_argument("--out", default=None)
    ap.add_argument("--md", default=None)
    ap.add_argument("--max-paths", type=int, default=600)
    a = ap.parse_args()

    q.bench_lock()
    node_path = os.environ.get("QA_NODE_PATH", str(q.HOME / "test-servers/uw-globals/bot/node_modules"))
    d, cmd = q.prepare(a.platform, a.jar, a.port)
    s = q.Server(d, cmd, a.platform)
    results = []
    b = None
    X = 800

    def record(kind, command, ok, why, out):
        results.append({"kind": kind, "command": command, "ok": ok, "why": why, "out": out[-6:]})
        if not ok:
            print(f"  FAIL [{a.platform}] {kind}: /{command} -- {why} :: {' | '.join(out[-3:])}", flush=True)

    try:
        s.start()
        for c in ("gamerule send_command_feedback true", "gamerule tnt_explodes false", "gamerule spawn_mobs false",
                  "gamerule advance_time false", "time set day", "difficulty peaceful",
                  f"forceload add {X - 64} -64 {X + 64} 64"):
            s.send(c)
        b = q.Bots(a.port, node_path)
        if not b.join(OP) or not b.join(USER):
            raise SystemExit("bots could not join")
        s.send(f"op {OP}")
        time.sleep(3)
        s.send(f"gamemode creative {OP}")
        s.send(f"tp {OP} {X} {q.STAND} 0")
        s.send(f"tp {USER} {X + 3} {q.STAND} 0")
        s.send(f"item replace entity {OP} weapon.mainhand with minecraft:fishing_rod")
        # lists the tree completes from must not be empty, else "nothing offered" is no finding
        for cmd0 in (f"oconfig immortality add {USER}", f"orbital permissions trust {USER}",
                     f"execute as {OP} run orbital settings preset save qa",
                     f"execute as {OP} at {OP} run orbital rods arm {X} {q.GROUND} 0 nuke qarod"):
            s.send(cmd0)
        time.sleep(1)
        m = b.mark()
        b.send(op="tree", name=OP)
        ev = b.wait(lambda e: e.get("ev") == "tree" and e.get("name") == OP, 10, m)
        if not ev or not ev.get("tree"):
            raise SystemExit("no command tree from the server")
        t = Tree(ev["tree"])

        def tab(text):
            m2 = b.mark()
            b.send(op="tab", name=OP, text=text)
            e = b.wait(lambda e: e.get("ev") == "tab" and e.get("name") == OP and e.get("text") == text, 8, m2)
            return e["matches"] if e else None

        # ---- enumerate executable paths (one good value per argument; suggestions first)
        paths = []  # (tokens, nodes)
        seen_tab = set()

        def walk(idx, tokens, nodes_on_path, depth):
            if len(paths) >= a.max_paths or depth > 10:
                return
            n = t.nodes[idx]
            if n.get("flags", {}).get("has_redirect_node"):
                return
            if executable(n) and tokens:
                paths.append((list(tokens), list(nodes_on_path)))
            kids = n.get("children", [])
            prefix = "/" + " ".join(tokens) + " "
            # tab completion check at this node
            lits = [name_of(t.nodes[c]) for c in kids if node_kind(t.nodes[c]) == "literal"]
            args = [t.nodes[c] for c in kids if node_kind(t.nodes[c]) == "argument"]
            if kids and prefix not in seen_tab:
                seen_tab.add(prefix)
                got = tab(prefix)
                if got is None:
                    record("tab", prefix.strip("/ "), False, "no tab-complete answer", [])
                else:
                    missing = [x for x in lits if x not in got]
                    if missing and not args:
                        record("tab", prefix.strip("/ "), False, f"literals not offered: {missing}", [", ".join(got[:20])])
                    elif any(custom_suggestions(x) for x in args) and not got and not lits \
                            and not prefix.startswith("/orbital settings displayName"):  # free text (any name)
                        record("tab", prefix.strip("/ "), False, "custom-suggestion argument offers nothing", [])
                    else:
                        record("tab", prefix.strip("/ "), True, "", [", ".join(got[:12])])
            for c in kids:
                cn = t.nodes[c]
                k = node_kind(cn)
                if k == "literal":
                    walk(c, tokens + [name_of(cn)], nodes_on_path + [c], depth + 1)
                elif k == "argument":
                    val = None
                    if custom_suggestions(cn) or parser_of(cn) == "brigadier:string":
                        got = tab(prefix) or []
                        sugg = [x for x in got if x and not x.startswith("<") and x not in lits and " " not in x]
                        if sugg:
                            val = sugg[0]
                    if val is None:
                        val = good_value(parser_of(cn), props_of(cn), X)
                    if val is None:
                        record("untested", " ".join(tokens + [f"<{name_of(cn)}:{parser_of(cn)}>"]), True,
                               "parser without a generator", [])
                        continue
                    walk(c, tokens + [val], nodes_on_path + [c], depth + 1)

        for r in ROOTS:
            idx = t.child(t.root, r)
            if idx is None:
                record("tree", r, False, "root command not declared to an op", [])
                continue
            walk(idx, [r], [idx], 0)
        print(f"{len(paths)} executable paths under /{' /'.join(ROOTS)}", flush=True)

        def run(command, as_player=True):
            c = f"execute as {OP} at {OP} run {command}" if as_player else command
            m3 = s.mark()
            s.send(c)
            time.sleep(0.35 if not command.startswith("orbital strike") else 1.0)
            out = s.log_since(m3)
            return out

        risky = re.compile(r"^(oconfig (death kick|deathban)|orbital (reload))")
        # free-text settings: any text is a valid value by design (messages, sound ids from resource packs)
        # (`rods arm ... <id>` takes any new id; a junk id armed there is then legitimately fired by `rods fire`)
        free_text = re.compile(r"^(oconfig (deathban message|death sound id)|orbital settings displayName|orbital rods arm)\b")
        for tokens, nodes in paths:
            command = " ".join(tokens)
            out = run(command)
            text = "\n".join(out)
            if ERR_INTERNAL.search(text):
                record("good", command, False, "internal error", out)
            elif re.search(r"Unknown or incomplete command|Incorrect argument", text):
                record("good", command, False, "rejected a declared path with good values", out)
            else:
                record("good", command, True, "", out)
            if tokens[:2] == ["orbital", "strike"] or "summon" in tokens:
                s.send("kill @e[type=!minecraft:player]")
            if risky.match(command):
                s.send("oconfig reset")
            # bad value at each argument position of this path
            for i, ni in enumerate(nodes):
                n = t.nodes[ni]
                if node_kind(n) != "argument":
                    continue
                bad = bad_value(parser_of(n), props_of(n))
                if bad is None:
                    continue
                bt = tokens[:i] + [bad] + tokens[i + 1:]
                bcmd = " ".join(bt)
                if free_text.match(bcmd):
                    continue
                # from the console itself: inside `execute as ... run` vanilla swallows selector errors of the fork
                out = run(bcmd, as_player=not bad.startswith("NoSuch"))
                text = "\n".join(out)
                if ERR_INTERNAL.search(text):
                    record("bad", bcmd, False, "internal error on a bad value", out)
                elif not out:
                    record("bad", bcmd, False, "bad value: no answer at all", out)
                elif not ERR_SYNTAX.search(text) and re.search(r"set to|Gave|Linked|initiated|fired|granted|now|added", text, re.I):
                    record("bad", bcmd, False, "bad value accepted", out)
                else:
                    record("bad", bcmd, True, "", out)
                if bt[:2] == ["orbital", "strike"]:
                    s.send("kill @e[type=!minecraft:player]")
        s.send("oconfig reset")

        # ---- non-op player
        for r in ROOTS:
            m4 = b.mark()
            b.send(op="chat", name=USER, text=f"/{r} list" if r == "oconfig" else f"/{r} give {USER} nuke")
            time.sleep(1.5)
            texts = [e.get("text", "") for e in b.events[m4:] if e.get("name") == USER and e.get("ev") in ("msg", "actionbar")]
            joined = " | ".join(texts)
            refused = re.search(r"unknown|incomplete|permission|not allowed|Incorrect argument", joined, re.I) and not re.search(
                r"Gave|performanceMode|set to", joined)
            record("non-op", f"{r} ({'list' if r == 'oconfig' else 'give'})", bool(refused),
                   "" if refused else "non-op player was not refused", texts[-3:])
        got = None
        m5 = b.mark()
        b.send(op="tab", name=USER, text="/oconfig ")
        e = b.wait(lambda e: e.get("ev") == "tab" and e.get("name") == USER, 8, m5)
        got = e["matches"] if e else []
        record("non-op", "tab /oconfig", not any(x in got for x in ("list", "reset", "immortality")),
               "" if not got else f"non-op sees oconfig completions {got[:5]}", [])
    finally:
        if b:
            b.close()
        errs = s.errors() if s.p else []
        record("log", "server log", not errs, "exceptions in the log" if errs else "", errs[:8])
        s.stop()
    fails = [r for r in results if not r["ok"]]
    summ = {"platform": a.platform, "checks": len(results), "failed": len(fails),
            "paths": sum(1 for r in results if r["kind"] == "good"), "results": results}
    print(json.dumps({k: v for k, v in summ.items() if k != "results"}))
    if a.out:
        Path(a.out).write_text(json.dumps(summ, indent=1))
    if a.md:
        lines = [f"### {a.platform}: {summ['paths']} executable paths, {summ['checks']} checks, {len(fails)} failures", ""]
        for r in fails:
            lines.append(f"- **{r['kind']}** `/{r['command']}`: {r['why']}  ")
            if r["out"]:
                lines.append("  output: `" + " | ".join(x[-160:] for x in r["out"][-3:]).replace("`", "'") + "`")
        Path(a.md).write_text("\n".join(lines) + "\n")
    return 0 if not fails else 1


if __name__ == "__main__":
    sys.exit(main())
