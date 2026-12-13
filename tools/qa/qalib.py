"""Shared helpers for the tools/qa scripts: a throwaway Fabric / Paper 1.21.11 server driven through its console,
and mineflayer bots (tools/qa/bots.js) as real players. Runs on the test host (never on the orchestration Pi).

Host rules: holds ~/.bench.lock for the whole run, refuses to start under 3500 MB MemAvailable, nice 19, Xmx2G,
binds 127.0.0.1, deletes the world on every run. Server dirs: ~/test-servers/uw-qa/<platform> (jars and libraries
are copied once from ~/test-servers/arsenal-skel/<platform>, see README.md).
"""
from __future__ import annotations

import fcntl
import json
import os
import re
import shutil
import subprocess
import threading
import time
from pathlib import Path

HOME = Path(os.path.expanduser("~"))
JAVA = os.environ.get("QA_JAVA", "/usr/lib/jvm/java-21-openjdk-amd64/bin/java")
HERE = Path(__file__).resolve().parent
# flat world: bedrock y=-64, dirt -63..-62, grass -61 -> players stand at y=-60
GEN = ('{"biome"\\:"minecraft\\:plains","layers"\\:[{"block"\\:"minecraft\\:bedrock","height"\\:1},'
       '{"block"\\:"minecraft\\:dirt","height"\\:2},{"block"\\:"minecraft\\:grass_block","height"\\:1}]}')
GROUND = -61
STAND = -60
if os.environ.get("QA_CI"):  # the CI flat world (ci/lib/mcserver.py): grass on top at y=56
    GROUND, STAND = 56, 57


def bench_lock(max_wait: float = 7200):
    if os.environ.get("QA_CI"):
        return None
    lock = open(HOME / ".bench.lock", "a")
    end = time.time() + max_wait
    while True:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            return lock
        except OSError:
            if time.time() > end:
                raise SystemExit("bench lock busy")
            time.sleep(0.5)


def mem_available_mb() -> int:
    for line in open("/proc/meminfo"):
        if line.startswith("MemAvailable:"):
            return int(line.split()[1]) // 1024
    return 0


CI = bool(os.environ.get("QA_CI"))


def prepare_ci(platform: str, jars_dir: str, port: int) -> tuple[Path, list[str]]:
    """GitHub Actions: the CI server builder (ci/lib/mcserver.py, downloads the server jars); jars_dir = dist/."""
    import sys
    sys.path.insert(0, str(HERE.parent.parent / "ci" / "lib"))
    import mcserver as mc  # noqa: E402
    sdir = Path(os.environ.get("RUNNER_TEMP", "/tmp")) / f"uw-qa-{platform}"
    cmd = mc.prepare_server(platform, sdir, Path(jars_dir), view_distance=6)
    props = (sdir / "server.properties").read_text()
    props = re.sub(r"server-port=\d+", f"server-port={port}", props).replace("difficulty=peaceful", "difficulty=easy")
    (sdir / "server.properties").write_text(props)
    return sdir, cmd


def prepare(platform: str, jar: str, port: int, root: Path | None = None, extra_props: str = "") -> tuple[Path, list[str]]:
    if CI:
        return prepare_ci(platform, jar, port)
    d = (root or HOME / "test-servers" / "uw-qa") / platform
    src = HOME / "test-servers" / "arsenal-skel" / platform
    d.mkdir(parents=True, exist_ok=True)
    if platform == "fabric":
        for name in ("fabric-server.jar", "libraries", "versions"):
            if not (d / name).exists() and (src / name).exists():
                (shutil.copytree if (src / name).is_dir() else shutil.copy)(src / name, d / name)
    else:
        for name in ("paper.jar", "libraries", "cache", "versions"):
            if not (d / name).exists() and (src / name).exists():
                (shutil.copytree if (src / name).is_dir() else shutil.copy)(src / name, d / name)
    for junk in ("world", "world_nether", "world_the_end", "logs", "config/unstableweapons.json",
                 "plugins/UnstableWeapons", "banned-players.json", "ops.json", "usercache.json"):
        p = d / junk
        if p.is_dir():
            shutil.rmtree(p, ignore_errors=True)
        elif p.exists():
            p.unlink()
    (d / "eula.txt").write_text("eula=true\n")
    (d / "server.properties").write_text(
        f"server-port={port}\nserver-ip=127.0.0.1\nonline-mode=false\nenforce-secure-profile=false\nlevel-type=flat\n"
        f"generator-settings={GEN}\npause-when-empty-seconds=0\nenable-rcon=false\nspawn-protection=0\n"
        "view-distance=6\nsimulation-distance=6\nmax-tick-time=-1\nspawn-monsters=false\nspawn-animals=false\n"
        "level-name=world\nsync-chunk-writes=false\ndifficulty=easy\nallow-flight=true\nmax-players=20\n"
        "entity-broadcast-range-percentage=500\n" + extra_props)
    if platform == "fabric":
        (d / "mods").mkdir(exist_ok=True)
        for f in (d / "mods").iterdir():
            if f.name.startswith("unstableweapons"):
                f.unlink()
        if not any(f.name.startswith("fabric-api") for f in (d / "mods").iterdir()):
            for f in (src / "mods").iterdir():
                if f.name.startswith("fabric-api"):
                    shutil.copy(f, d / "mods")
        shutil.copy(jar, d / "mods")
        cmd = [JAVA, "-Xms512M", "-Xmx2G", "-jar", "fabric-server.jar", "nogui"]
    else:
        (d / "plugins").mkdir(exist_ok=True)
        for f in (d / "plugins").iterdir():
            if f.name.startswith("unstableweapons"):
                f.unlink()
        (d / "plugins" / "bStats").mkdir(exist_ok=True)
        (d / "plugins" / "bStats" / "config.yml").write_text("enabled: false\n")
        shutil.copy(jar, d / "plugins")
        cmd = [JAVA, "-Xms512M", "-Xmx2G", "-Dpaper.disableChannelLimit=true", "-jar", "paper.jar", "--nogui"]
    return d, cmd


class Server:
    def __init__(self, d: Path, cmd: list[str], platform: str):
        self.d, self.cmd, self.platform = d, cmd, platform
        self.lines: list[str] = []
        self.p = None

    def start(self, timeout: float = 300):
        self.p = subprocess.Popen(["nice", "-n", "19"] + self.cmd, cwd=self.d, stdin=subprocess.PIPE,
                                  stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
        threading.Thread(target=self._pump, daemon=True).start()
        self.wait_for(r"Done \(", timeout)

    def _pump(self):
        for line in self.p.stdout:
            self.lines.append(line.rstrip())

    def mark(self) -> int:
        return len(self.lines)

    def wait_for(self, pattern: str, timeout: float, since: int = 0, flags=re.I):
        rx = re.compile(pattern, flags)
        end = time.time() + timeout
        while time.time() < end:
            for i in range(since, len(self.lines)):
                m = rx.search(self.lines[i])
                if m:
                    return m
            if self.p.poll() is not None:
                raise RuntimeError("server exited")
            time.sleep(0.05)
        return None

    def send(self, c: str):
        self.p.stdin.write(c.lstrip("/") + "\n")
        self.p.stdin.flush()

    def run(self, c: str, settle: float = 0.6) -> list[str]:
        """Sends a console command and returns the log lines printed in the next {settle} seconds."""
        m = self.mark()
        self.send(c)
        time.sleep(settle)
        return [strip(x) for x in self.lines[m:]]

    def query(self, c: str, timeout: float = 10) -> int:
        """`execute if ...` -> count (0 when the test failed)."""
        m = self.mark()
        self.send(c)
        r = self.wait_for(r"Test (passed|failed)(?:[.,] count: (\d+))?", timeout, m)
        if r is None:
            raise TimeoutError(c)
        if r.group(1).lower() == "failed":
            return 0
        return int(r.group(2) or 1)

    def health(self, player: str) -> float | None:
        m = self.mark()
        self.send(f"data get entity {player} Health")
        r = self.wait_for(rf"{player} has the following entity data: ([-\d.]+)f?", 10, m)
        return float(r.group(1)) if r else None

    def log_since(self, m: int) -> list[str]:
        return [strip(x) for x in self.lines[m:]]

    def stop(self, timeout: float = 90) -> int:
        if not self.p or self.p.poll() is not None:
            return self.p.returncode if self.p else -1
        self.send("stop")
        try:
            return self.p.wait(timeout)
        except subprocess.TimeoutExpired:
            self.p.kill()
            return -9

    def errors(self) -> list[str]:
        bad = []
        for i, l in enumerate(self.lines):
            if re.search(r"(Exception|\bERROR\]|/ERROR\]|Caused by)", l) and not re.search(
                    r"(Failed to (load|read) .*(banned|ops|whitelist|usercache)|Disconnecting|lost connection|"
                    r"Ambiguity between arguments|Mixin.*conflict|Can't keep up)", l):
                bad.append(l)
        return bad


ANSI = re.compile(r"\x1b\[[0-9;]*m|§.")


def strip(s: str) -> str:
    return ANSI.sub("", s)


class Bots:
    def __init__(self, port: int, node_path: str):
        env = dict(os.environ, NODE_PATH=node_path)
        self.port = port
        self.events: list[dict] = []
        self.p = subprocess.Popen(["nice", "-n", "19", "node", str(HERE / "bots.js")], stdin=subprocess.PIPE,
                                  stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1, env=env)
        threading.Thread(target=self._pump, daemon=True).start()

    def _pump(self):
        for line in self.p.stdout:
            line = line.strip()
            try:
                ev = json.loads(line)
            except ValueError:
                ev = {"ev": "raw", "text": line}
            ev["t"] = time.time()
            if "text" in ev:
                ev["text"] = strip(ev["text"])
            self.events.append(ev)

    def mark(self) -> int:
        return len(self.events)

    def send(self, **c):
        self.p.stdin.write(json.dumps(c) + "\n")
        self.p.stdin.flush()

    def wait(self, pred, timeout: float = 10, since: int = 0):
        end = time.time() + timeout
        while time.time() < end:
            for e in self.events[since:]:
                if pred(e):
                    return e
            time.sleep(0.05)
        return None

    def got(self, since: int, name: str, ev: str, contains: str = "") -> list[dict]:
        return [e for e in self.events[since:] if e.get("name") == name and e.get("ev") == ev
                and contains.lower() in (e.get("text") or e.get("reason") or e.get("sound") or "").lower()]

    def join(self, name: str, timeout: float = 40) -> bool:
        m = self.mark()
        self.send(op="join", name=name, port=self.port)
        return self.wait(lambda e: e.get("name") == name and e.get("ev") in ("spawn", "kicked", "end"), timeout, m) \
            is not None and bool(self.got(m, name, "spawn"))

    def state(self, name: str):
        m = self.mark()
        self.send(op="state", name=name)
        return self.wait(lambda e: e.get("ev") == "state" and e.get("name") == name, 5, m)

    def close(self):
        try:
            self.send(op="exit")
            self.p.wait(5)
        except Exception:  # noqa: BLE001
            self.p.kill()


class Results:
    def __init__(self, platform: str):
        self.platform = platform
        self.items: list[dict] = []

    def check(self, name: str, ok: bool, detail: str = "") -> bool:
        self.items.append({"test": name, "ok": bool(ok), "detail": detail})
        print(f"  {'PASS' if ok else 'FAIL'} [{self.platform}] {name}" + (f" -- {detail}" if detail else ""), flush=True)
        return ok

    def summary(self) -> dict:
        return {"platform": self.platform, "passed": sum(i["ok"] for i in self.items),
                "failed": sum(not i["ok"] for i in self.items), "results": self.items}
