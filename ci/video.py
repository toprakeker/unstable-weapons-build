#!/usr/bin/env python3
"""Record one weapon/variant video with a real Fabric 1.21.11 client under Xvfb (Mesa llvmpipe).

    ci/video.py --id nuke-default --jars dist [--out ci-out/videos] [--variants ci/variants.json]

Flow: fresh flat-world Fabric server with the mod -> Xvfb :99 1280x720 -> `gradle runClient` in testclient/
(offline account CIBot, joins 127.0.0.1) -> the driver mod plays scenario.json (built here from the variant) ->
on `sync record` ffmpeg x11grab starts, on `sync stop` it ends -> re-encode: speed restored (the scene is played
with `/tick rate 20/slowdown` so software rendering keeps up), 30 fps, H.264 CRF 23, weapon + variant caption.
Fails on: no `done` from the driver, ffmpeg error, a black/uniform video, or exceptions in the server log.
Outputs <out>/<id>/: video-<id>.mp4, meta.json, thumb-1..3.png, server.log, client.log, scenario.json.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import re
import shutil
import signal
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "lib"))
import mcserver as mc  # noqa: E402

DISPLAY = os.environ.get("UW_DISPLAY", ":99")
W, H = 1280, 720
TARGET = (0, mc.SURFACE_Y, 0)
TITLE = "Unstable Weapons"
FONT = os.environ.get("UW_FONT", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf")

CLIENT_OPTIONS = {
    "renderDistance": 10, "simulationDistance": 8, "entityDistanceScaling": 5.0,
    "pauseOnLostFocus": "false", "renderClouds": '"false"', "enableVsync": "false", "maxFps": 60,
    "guiScale": 2, "fov": 0.0, "graphicsMode": 0, "ao": "true", "biomeBlendRadius": 0,
    "tutorialStep": "none", "onboardAccessibility": "false", "joinedFirstServer": "true",
    "skipMultiplayerWarning": "true", "narrator": 0, "hideServerAddress": "true",
    "realmsNotifications": "false", "soundCategory_master": 0.0, "darkMojangStudiosBackground": "false",
    "hideMatchedNames": "true", "chatVisibility": 0, "telemetryOptInExtra": "false",
    "fullscreen": "false", "showAutosaveIndicator": "false", "particles": 0, "entityShadows": "true",
}


def rel(off) -> list[float]:
    return [TARGET[0] + 0.5 + off[0], TARGET[1] + off[1], TARGET[2] + 0.5 + off[2]]


def build_scenario(v: dict) -> tuple[list[dict], dict]:
    """Driver steps for one variant. Camera modes (variant `camera`):
    oblique  cinematic camera entity at `distance`/`height`/`azimuth` from the target, framing target + `look_dy`;
             the player stands on the ground at `player.offset` (default 28 blocks out, 25 deg off the camera
             line) and aims at `player.aim` (default: the target block)
    fixed    camera entity at target + `pos`, looking at target + `look`; player as above
    player   no camera entity: first/third person from the player at target + `offset`, aiming at
             target + `look_at_offset` (the view is the player's)"""
    S = max(1, int(v.get("slowdown", 4)))
    rate = max(1, round(20 / S))
    cam = v.get("camera", {})
    mode = cam.get("mode", "oblique")
    f = lambda s: mc.fill(s, TARGET)  # noqa: E731
    steps: list[dict] = [{"op": "wait", "ticks": 40}, {"op": "cmd", "value": "tick rate 20"}]
    steps += [{"op": "cmd", "value": f(c)} for c in v.get("player_setup", [])]
    # scene blocks/entities (`setup`) are sent by the server console before the client joins (see main)
    pl = v.get("player", {})
    if mode == "player":
        off = cam.get("offset", pl.get("offset", [0, 1, 0]))
        ppos = rel(off)
        lo = cam.get("look_at_offset", [0, 0, 10])
        aim = [TARGET[0] + 0.5 + lo[0], TARGET[1] + 0.99 + lo[1], TARGET[2] + 0.5 + lo[2]]
        cpos, frame = None, aim
    else:
        if mode == "fixed":
            cpos = rel(cam["pos"])
            frame = rel(cam.get("look", [0, 0, 0]))
        else:
            az = math.radians(cam.get("azimuth", 225))
            d, h = cam.get("distance", 70), cam.get("height", 50)
            cpos = rel([d * math.cos(az), h, d * math.sin(az)])
            frame = rel([0, cam.get("look_dy", 10), 0])
        if "offset" in pl:
            ppos = rel(pl["offset"])
        else:
            paz = math.radians(cam.get("azimuth", 225) + pl.get("azimuth_shift", 25))
            pd = pl.get("distance", 28)
            ppos = rel([round(pd * math.cos(paz)), 1, round(pd * math.sin(paz))])
        a = pl.get("aim", [0, 0, 0])
        # aim at the centre of the block's TOP face, so a shallow ray from far away still hits that block
        aim = [TARGET[0] + 0.5 + a[0], TARGET[1] + 0.99 + a[1], TARGET[2] + 0.5 + a[2]]
    steps += [
        {"op": "cmd", "value": "tp @s %.2f %.2f %.2f" % tuple(ppos)},
        {"op": "wait", "ticks": 5},
        {"op": "fly", "value": False},
        {"op": "look_at", "pos": aim},
    ]
    if cpos is not None:
        steps += [
            {"op": "cmd", "value": "kill @e[type=minecraft:item_display,name=uw_cam]"},
            {"op": "cmd", "value": 'summon minecraft:item_display %.2f %.2f %.2f {CustomName:"uw_cam"}' % tuple(cpos)},
            {"op": "camera", "value": "uw_cam", "timeout_ticks": 200},
            {"op": "look_at", "who": "camera", "pos": frame},
        ]
    steps += [{"op": "wait_terrain", "timeout_ticks": 600}, {"op": "wait", "ticks": 60}]
    steps += [{"op": "cmd", "value": f(c)} for c in v.get("give", [])]
    steps += [
        {"op": "wait", "ticks": 10},
        {"op": "slot", "value": 0},
        {"op": "hud", "value": False},
        {"op": "perspective", "value": v.get("perspective", "first") if cpos is None else "first"},
        {"op": "fov", "value": int(cam.get("fov", 70))},
        {"op": "cmd", "value": f"tick rate {rate}"},
        {"op": "wait", "ticks": 3},
        {"op": "sync", "value": "record"},
        {"op": "wait", "ticks": int(v.get("pre_ticks", 40)) // 2},
        {"op": "look_at", "pos": aim},
    ]
    fire = v.get("fire", "rod_cast")
    if fire == "command":
        fs = [{"op": "cmd", "value": f(c)} for c in v["fire_commands"]]
    elif fire == "rod_cast":
        fs = [{"op": "use"}]
    elif fire == "rod_cast_reel":
        fs = [{"op": "use"}, {"op": "wait", "ticks": int(v.get("reel_after_ticks", 20))}, {"op": "use"}]
    elif fire == "use":
        fs = [{"op": "use"}]
    elif fire == "hold_use":
        fs = [{"op": "hold_use", "ticks": int(v.get("hold_ticks", 30))}, {"op": "wait", "ticks": 5}, {"op": "use"}]
    elif fire == "steps":
        fs = json.loads(f(json.dumps(v["fire_steps"])))
    else:
        raise SystemExit(f"unknown fire mode {fire}")
    steps += fs
    rest = int(v.get("pre_ticks", 40)) - int(v.get("pre_ticks", 40)) // 2
    steps += [
        {"op": "wait", "ticks": int(v.get("effect_ticks", 300)) + rest},
        {"op": "sync", "value": "stop"},
        {"op": "cmd", "value": "tick rate 20"},
        {"op": "quit"},
    ]
    meta = {"slowdown": S, "tick_rate": rate, "speed": 20 / rate, "planned_s": round(mc.clip_seconds(v), 1),
            "camera_mode": mode, "camera_pos": cpos,
            "frame": frame, "player_pos": ppos, "aim": aim}
    return steps, meta


def write_options(run_dir: Path, extra: dict | None = None) -> None:
    """options.txt; `extra` = the variant's `client_options` (e.g. renderDistance 16 to see 120 blocks down a shaft)."""
    run_dir.mkdir(parents=True, exist_ok=True)
    opts = dict(CLIENT_OPTIONS, **(extra or {}))
    (run_dir / "options.txt").write_text("".join(f"{k}:{v}\n" for k, v in opts.items()))


def x11_diag(out: Path, tag: str) -> None:
    """Window tree + one root-window grab, so a black video can be told apart from a misplaced window."""
    env = dict(os.environ, DISPLAY=DISPLAY)
    with open(out / f"x11-{tag}.txt", "w") as f:
        for cmd in (["xwininfo", "-root", "-tree"], ["xdotool", "search", "--name", "Minecraft", "getwindowgeometry"],
                    ["sh", "-c", "ls -la /tmp/.X11-unix; ps -eo pid,args | grep -E '[X]vfb|[j]ava' | cut -c1-200; "
                     "for p in $(pgrep java); do echo \"$p: $(tr '\\0' '\\n' < /proc/$p/environ | grep -E '^(DISPLAY|WAYLAND|XDG_SESSION)')\"; done"]):
            r = subprocess.run(cmd, env=env, capture_output=True, text=True)
            f.write("$ " + " ".join(cmd) + "\n" + r.stdout + r.stderr + "\n")
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "x11grab", "-video_size", f"{W}x{H}", "-i", f"{DISPLAY}+0,0",
                    "-frames:v", "1", str(out / f"x11-{tag}.png")], env=env)
    print((out / f"x11-{tag}.txt").read_text()[:3000], flush=True)


def frame_stats(mp4: Path, t: float) -> tuple[float, float]:
    """Mean and stddev of the grey levels of the frame at t seconds (64x36 thumbnail)."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", f"{t:.2f}", "-i", str(mp4), "-frames:v", "1",
                          "-vf", "scale=64:36,format=gray", "-f", "rawvideo", "-"], capture_output=True).stdout
    if not raw:
        return 0.0, 0.0
    n = len(raw)
    mean = sum(raw) / n
    return mean, math.sqrt(sum((b - mean) ** 2 for b in raw) / n)


def video_checks(srv, v: dict) -> list[str]:
    """`video_checks` of a variant, run on the still running server after the driver finished: `expect` = `execute
    if ...` tests polled until `min` (default 1) within `within_s`, `expect_log` = regex over the whole server log
    (`count`: exactly that many lines). Player state must be stored by the scenario itself (the client has left):
    e.g. a `cmd` step `execute store success score #x obj unless items entity @s container.* minecraft:fishing_rod`."""
    vc = v.get("video_checks") or {}
    errs: list[str] = []
    for e in vc.get("expect", []):
        q = mc.fill(e["run"], TARGET)
        need, best = e.get("min", 1), 0
        end = time.time() + e.get("within_s", 10)
        while True:
            try:
                best = max(best, srv.query(q))
            except TimeoutError:
                pass
            if best >= need or time.time() > end:
                break
            time.sleep(1)
        print(f"[check] {'PASS' if best >= need else 'FAIL'} {q} -> {best} (need {need})", flush=True)
        if best < need:
            errs.append(f"check failed: {q} -> {best} (need {need})")
    for e in vc.get("expect_log", []):
        pat = mc.fill(e["log"], TARGET)
        time.sleep(float(e.get("within_s", 0)))
        with srv.lock:
            hits = [ln for ln in srv.lines if re.search(pat, ln)]
        ok = len(hits) == int(e["count"]) if "count" in e else bool(hits)
        print(f"[check] {'PASS' if ok else 'FAIL'} log /{pat}/ x{len(hits)}"
              + (f" (need exactly {e['count']})" if "count" in e else ""), flush=True)
        if not ok:
            errs.append(f"log check failed: /{pat}/ x{len(hits)}")
    return errs


def main() -> int:
    global DISPLAY
    ap = argparse.ArgumentParser()
    ap.add_argument("--id", required=True)
    ap.add_argument("--jars", default="dist")
    ap.add_argument("--out", default=str(mc.ROOT / "ci-out" / "videos"))
    ap.add_argument("--variants", default=None)
    ap.add_argument("--timeout", type=int, default=4800)
    a = ap.parse_args()

    data = mc.load_variants(a.variants)
    v0 = next((x for x in data["variants"] if x["id"] == a.id), None)
    if v0 is None:
        raise SystemExit(f"no variant {a.id}")
    v = mc.merged(data, v0)
    out = Path(a.out) / a.id
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    work = Path(os.environ.get("RUNNER_TEMP", mc.CACHE.parent)) / f"uw-video-{a.id}"
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)

    steps, meta = build_scenario(v)
    (work / "scenario.json").write_text(json.dumps({"variant": a.id, "steps": steps}, indent=1))
    shutil.copy(work / "scenario.json", out / "scenario.json")

    procs: dict[str, subprocess.Popen] = {}
    srv = None
    ok = False
    reason = ""
    raw = work / "raw.mkv"
    segments: list[Path] = []
    check_errors: list[str] = []
    try:
        # server
        sdir = work / "server"
        srv = mc.Server(sdir, mc.prepare_server(v.get("platform", "fabric"), sdir, Path(a.jars),
                                                view_distance=int(v.get("server_view_distance", 10))))  # "platform": "paper" too
        for m in v.get("server_mods", []):  # e.g. Carpet for a fake player in the scene
            shutil.copy(mc.download(m["url"], mc.CACHE / m["file"], m.get("sha256")), sdir / "mods")
        srv.start()
        for c in mc.WORLD_SETUP:
            srv.send(c)
        srv.send(f"setworldspawn {TARGET[0]} {TARGET[1] + 1} {TARGET[2]}")
        srv.send(f"forceload add {TARGET[0] - 64} {TARGET[2] - 64} {TARGET[0] + 64} {TARGET[2] + 64}")
        time.sleep(10)  # forceloaded chunks must exist before `fill`/`summon`
        for c in v.get("setup", []):
            if c.startswith("sleep "):  # pseudo command, as in server_test.py
                time.sleep(float(c.split()[1]))
                continue
            srv.send(mc.fill(c, TARGET))
        # display
        procs["xvfb"] = subprocess.Popen(["Xvfb", DISPLAY, "-screen", "0", f"{W}x{H}x24", "-nolisten", "tcp",
                                          "-ac"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        time.sleep(2)
        env = dict(os.environ, DISPLAY=DISPLAY, UW_CI_DIR=str(work), LIBGL_ALWAYS_SOFTWARE="1",
                   GALLIUM_DRIVER="llvmpipe", LP_NUM_THREADS=os.environ.get("LP_NUM_THREADS", "3"),
                   UW_CI_USER=mc.PLAYER)
        # Loom wraps runClient in its own `xvfb-run` when it sees a CI environment; we want our display.
        for k in ("CI", "GITHUB_ACTIONS"):
            env.pop(k, None)
        tc = mc.ROOT / "testclient"
        write_options(tc / "run", v.get("client_options"))
        clog = open(out / "client.log", "w")
        gradle = os.environ.get("GRADLE", "gradle")
        procs["client"] = subprocess.Popen([gradle, "runClient", "--no-daemon", "--console=plain", "-q"],
                                           cwd=tc, env=env, stdout=clog, stderr=subprocess.STDOUT,
                                           start_new_session=True)
        status = work / "status"
        seen = 0
        t_end = time.time() + a.timeout
        seg_t0 = None
        capture_s = 0.0
        server_mark = 0
        log_waits: list[str] = []
        while time.time() < t_end:
            if procs["client"].poll() is not None:
                break
            lines = status.read_text().splitlines() if status.exists() else []
            for line in lines[seen:]:
                seen += 1
                ev = line.split(" ", 1)[1] if " " in line else line
                print(f"[driver] {ev}", flush=True)
                if ev == "joined":
                    clog.flush()
                    m = re.search(r"DISPLAY=(:\d+)", (out / "client.log").read_text(errors="replace"))
                    if m and m.group(1) != DISPLAY:
                        print(f"client is on {m.group(1)}, not {DISPLAY}: recording that display", flush=True)
                        DISPLAY = m.group(1)
                    subprocess.run(["xdotool", "search", "--name", "Minecraft", "windowmove", "0", "0"],
                                   env=dict(os.environ, DISPLAY=DISPLAY), capture_output=True)
                    x11_diag(out, "joined")
                if ev in ("sync record", "sync resume"):
                    # `resume` starts a new segment after a `pause` (a cut: e.g. while a stab burst digs for minutes)
                    seg = work / f"raw-{len(segments)}.mkv"
                    segments.append(seg)
                    procs["ffmpeg"] = subprocess.Popen(
                        ["ffmpeg", "-y", "-v", "warning", "-f", "x11grab", "-draw_mouse", "0",
                         "-video_size", f"{W}x{H}", "-framerate", "30", "-i", f"{DISPLAY}+0,0",
                         "-c:v", "libx264", "-preset", "ultrafast", "-crf", "14", "-pix_fmt", "yuv420p",
                         str(seg)], stdin=subprocess.PIPE, stdout=subprocess.DEVNULL,
                        stderr=open(out / f"ffmpeg-capture-{len(segments)}.log", "w"))
                    time.sleep(1.5)
                    if ev == "sync record":
                        x11_diag(out, "record")
                        server_mark = srv.mark()
                    seg_t0 = time.time()
                    (work / ("ack-" + ev.split(" ", 1)[1])).touch()
                elif ev in ("sync stop", "sync pause"):
                    p = procs.pop("ffmpeg", None)
                    if p:
                        try:
                            p.communicate(b"q", timeout=60)
                        except subprocess.TimeoutExpired:
                            p.kill()
                    capture_s += time.time() - (seg_t0 or time.time())
                    meta["capture_s"] = round(capture_s, 1)
                    (work / ("ack-" + ev.split(" ", 1)[1])).touch()
                elif ev.startswith("sync wait-log:"):
                    # the driver waits until the server has logged this text (since recording started)
                    log_waits.append(ev[len("sync "):])
                elif ev == "done":
                    ok = True
                elif ev.startswith("error"):
                    reason = ev
            for w in list(log_waits):
                with srv.lock:
                    hit = any(w[len("wait-log:"):] in ln for ln in srv.lines[server_mark:])
                if hit:
                    print(f"[video] server logged {w[len('wait-log:'):]!r}", flush=True)
                    (work / f"ack-{w}").touch()
                    log_waits.remove(w)
            if ok:
                break
            time.sleep(0.25)
        if not ok:
            reason = reason or ("client exited early" if procs["client"].poll() is not None else "timeout")
        else:
            try:
                procs["client"].wait(60)
            except subprocess.TimeoutExpired:
                pass
            check_errors = video_checks(srv, v)
    finally:
        for name in ("ffmpeg", "client", "xvfb"):
            p = procs.get(name)
            if p and p.poll() is None:
                try:
                    if name == "client":
                        os.killpg(p.pid, signal.SIGTERM)
                    else:
                        p.terminate()
                    p.wait(20)
                except Exception:  # noqa: BLE001
                    p.kill()
        if srv:
            srv.stop()
            for name, dest in (("logs/latest.log", "server.log"), ("console.log", "server-console.log")):
                if (srv.dir / name).exists():
                    shutil.copy(srv.dir / name, out / dest)
        cl = mc.ROOT / "testclient" / "run" / "logs" / "latest.log"
        if cl.exists():
            shutil.copy(cl, out / "client-latest.log")

    errors = list(check_errors)
    if not ok:
        errors.append(f"driver did not finish: {reason}")
    mp4 = out / f"video-{a.id}.mp4"
    segments = [p for p in segments if p.exists() and p.stat().st_size > 0]
    if len(segments) == 1:
        segments[0].rename(raw)
    elif segments:  # cuts: join the segments (same encoder settings, stream copy)
        (work / "segments.txt").write_text("".join(f"file '{p}'\n" for p in segments))
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(work / "segments.txt"),
                        "-c", "copy", str(raw)])
        meta["segments"] = len(segments)
    if raw.exists() and raw.stat().st_size > 0:
        speed = meta["speed"]
        caption = f"{TITLE}  |  {v['weapon']}  -  {v['variant']}"
        sub = v.get("caption", "")
        esc = lambda s: s.replace("\\", "\\\\").replace(":", "\\:").replace("'", "\u2019")  # noqa: E731
        draw = (f"drawtext=fontfile={FONT}:text='{esc(caption)}':x=24:y=20:fontsize=30:fontcolor=white:"
                "box=1:boxcolor=black@0.55:boxborderw=12")
        if sub:
            draw += (f",drawtext=fontfile={FONT}:text='{esc(sub)}':x=24:y=72:fontsize=22:fontcolor=white:"
                     "box=1:boxcolor=black@0.45:boxborderw=8")
        vf = f"setpts=PTS/{speed:.4f},fps=30,scale={W}:{H},{draw}"
        r = subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(raw), "-vf", vf, "-an", "-c:v", "libx264",
                            "-preset", "medium", "-crf", "23", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                            str(mp4)], capture_output=True, text=True)
        if r.returncode != 0:
            errors.append("encode failed: " + r.stderr[-800:])
    else:
        errors.append("no capture")
    dur = 0.0
    if mp4.exists():
        p = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0",
                            str(mp4)], capture_output=True, text=True)
        dur = float(p.stdout.strip() or 0)
        stats = []
        for i, frac in enumerate((0.15, 0.5, 0.85), start=1):
            t = dur * frac
            subprocess.run(["ffmpeg", "-y", "-v", "error", "-ss", f"{t:.2f}", "-i", str(mp4), "-frames:v", "1",
                            "-vf", "scale=640:-2", str(out / f"thumb-{i}.png")])
            stats.append(frame_stats(mp4, t))
        meta["frame_stats"] = [[round(m, 1), round(s, 1)] for m, s in stats]
        if all(s < 6 for _, s in stats) or all(m < 12 for m, _ in stats):
            errors.append(f"video looks blank (grey mean/stddev {meta['frame_stats']})")
        if dur < 5:
            errors.append(f"video too short ({dur:.1f}s)")
    bad = mc.scan_log(out / "server.log", data.get("log_ignore"))
    if bad:
        errors.append(f"{len(bad)} error/exception lines in the server log")
        (out / "server-errors.txt").write_text("\n".join(bad))
    meta.update({"id": a.id, "weapon": v["weapon"], "variant": v["variant"], "duration_s": round(dur, 1),
                 "artifact": f"video-{a.id}", "file": mp4.name, "errors": errors})
    (out / "meta.json").write_text(json.dumps(meta, indent=1))
    print(json.dumps(meta, indent=1))
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as fh:
            fh.write(f"### video {a.id}\n\n{v['weapon']} / {v['variant']}: {dur:.1f} s, "
                     f"{'OK' if not errors else 'FAILED: ' + '; '.join(errors)}\n")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
