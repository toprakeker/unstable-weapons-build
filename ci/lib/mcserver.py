"""Shared CI helpers: variants file, placeholders, test server download/setup/console control.

Used by ci/plan.py, ci/server_test.py and ci/video.py. Standard library only (runs on the GitHub runner).
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CACHE = Path(os.environ.get("UW_CI_CACHE", Path.home() / ".cache" / "uw-ci"))
MC_VERSION = "1.21.11"
FABRIC_LOADER = "0.19.3"
FABRIC_INSTALLER = "1.1.2"
FABRIC_API = "0.141.6+1.21.11"
PLAYER = "CIBot"
# Flat test world: bedrock + 116 stone + 3 dirt + grass -> top block at y=56, deep enough for stab holes.
SURFACE_Y = 56
FLAT_SETTINGS = {
    "layers": [
        {"block": "minecraft:bedrock", "height": 1},
        {"block": "minecraft:stone", "height": 116},
        {"block": "minecraft:dirt", "height": 3},
        {"block": "minecraft:grass_block", "height": 1},
    ],
    "biome": "minecraft:plains",
}

# Game rules use the 1.21.11 snake_case ids (doDaylightCycle -> advance_time, ...).
WORLD_SETUP = [
    "gamerule advance_time false",
    "gamerule advance_weather false",
    "gamerule spawn_mobs false",
    "gamerule block_drops false",
    "gamerule entity_drops false",
    "time set 6000",
    "weather clear 1000000",
    "difficulty peaceful",
]


# ---------------------------------------------------------------- variants

def load_variants(path: str | Path | None = None) -> dict:
    p = Path(path or os.environ.get("UW_VARIANTS", ROOT / "ci" / "variants.json"))
    if not p.is_absolute():
        p = ROOT / p
    if not p.exists() and p.name == "variants.json" and (ROOT / "ci" / "standin" / "variants.json").exists():
        print(f"{p} missing, using the stand-in list ci/standin/variants.json", file=sys.stderr)
        p = ROOT / "ci" / "standin" / "variants.json"
    data = json.loads(p.read_text(encoding="utf-8"))
    data["_path"] = str(p)
    ids = set()
    for v in data["variants"]:
        for k in ("id", "weapon", "variant"):
            if k not in v:
                raise SystemExit(f"{p}: variant without '{k}': {v}")
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", v["id"]):
            raise SystemExit(f"{p}: bad id {v['id']!r} (lowercase letters, digits, '-')")
        if v["id"] in ids:
            raise SystemExit(f"{p}: duplicate id {v['id']}")
        ids.add(v["id"])
    return data


def merged(data: dict, v: dict) -> dict:
    """Variant with the file's defaults filled in (camera merged key by key)."""
    out = json.loads(json.dumps(data.get("defaults", {})))
    for k, val in v.items():
        if k == "camera" and isinstance(val, dict):
            out.setdefault("camera", {}).update(val)
        else:
            out[k] = val
    return out


_PH = re.compile(r"\{(x|y|z)([+-]\d+(?:\.\d+)?)?\}")


_TICK_RATE = re.compile(r"^/?tick rate ([0-9.]+)\s*$")


def clip_seconds(v: dict) -> float:
    """Length of a variant's video in seconds. The scene runs at the base rate round(20 / slowdown) and the video is
    sped up by 20 / base rate; a `tick rate X` command inside `fire_steps` / `fire_commands` changes the rate of the
    waits after it (rate 1 = slow motion, rate 20 = time-lapse), `wait_ms` is real time."""
    base = max(1, round(20 / max(1, int(v.get("slowdown", 4)))))
    speed = 20 / base
    rate = float(base)
    pre = int(v.get("pre_ticks", 40))
    secs = (pre // 2) / base / speed

    def tick_rate(cmd: str) -> None:
        nonlocal rate
        m = _TICK_RATE.match(cmd.strip())
        if m:
            rate = max(1.0, float(m.group(1)))

    for c in v.get("fire_commands", []) if v.get("fire") == "command" else []:
        tick_rate(c)
    for s in v.get("fire_steps", []) if v.get("fire") == "steps" else []:
        if s.get("op") == "cmd":
            tick_rate(str(s.get("value", "")))
        elif s.get("op") == "wait":
            secs += int(s.get("ticks", 0)) / rate / speed
        elif s.get("op") == "wait_ms":
            secs += int(s.get("ms", 0)) / 1000 / speed
    if v.get("fire") == "rod_cast_reel":
        secs += int(v.get("reel_after_ticks", 20)) / rate / speed
    secs += (int(v.get("effect_ticks", 300)) + pre - pre // 2) / rate / speed
    return secs


def fill(text: str, target: tuple[int, int, int], player: str = PLAYER) -> str:
    """Replace {x} {y} {z}, {x+5} {y-3}, {x+9.5} ... and {player}; other braces (NBT, JSON) stay as they are."""
    def rep(m: re.Match) -> str:
        base = target["xyz".index(m.group(1))]
        off = m.group(2) or "0"
        return str(base + float(off)) if "." in off else str(base + int(off))
    return _PH.sub(rep, text).replace("{player}", player)


def offline_uuid(name: str) -> str:
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6] = (h[6] & 0x0F) | 0x30
    h[8] = (h[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(h)))


# ---------------------------------------------------------------- downloads

def download(url: str, dest: Path, sha256: str | None = None) -> Path:
    dest.parent.mkdir(parents=True, exist_ok=True)
    if not dest.exists():
        tmp = dest.with_suffix(dest.suffix + ".part")
        req = urllib.request.Request(url, headers={"User-Agent": "unstable-weapons-ci"})
        for attempt in range(4):
            try:
                with urllib.request.urlopen(req, timeout=120) as r, open(tmp, "wb") as f:
                    shutil.copyfileobj(r, f)
                break
            except Exception as e:  # noqa: BLE001 - retry any network error
                if attempt == 3:
                    raise
                print(f"download retry {url}: {e}", flush=True)
                time.sleep(3 * (attempt + 1))
        tmp.rename(dest)
    if sha256:
        got = hashlib.sha256(dest.read_bytes()).hexdigest()
        if got != sha256:
            dest.unlink()
            raise SystemExit(f"sha256 mismatch for {url}: {got} != {sha256}")
    return dest


def fabric_server_jar() -> Path:
    url = (f"https://meta.fabricmc.net/v2/versions/loader/{MC_VERSION}/{FABRIC_LOADER}/"
           f"{FABRIC_INSTALLER}/server/jar")
    return download(url, CACHE / f"fabric-server-{MC_VERSION}-{FABRIC_LOADER}.jar")


def fabric_api_jar() -> Path:
    url = (f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{FABRIC_API}/"
           f"fabric-api-{FABRIC_API}.jar")
    return download(url, CACHE / f"fabric-api-{FABRIC_API}.jar")


def paper_server_jar() -> Path:
    api = f"https://fill.papermc.io/v3/projects/paper/versions/{MC_VERSION}/builds/latest"
    req = urllib.request.Request(api, headers={"User-Agent": "unstable-weapons-ci"})
    info = json.load(urllib.request.urlopen(req, timeout=60))
    d = info["downloads"]["server:default"]
    return download(d["url"], CACHE / d["name"], d["checksums"]["sha256"])


# ---------------------------------------------------------------- server

def jars_for(platform: str, jars_dir: Path) -> list[Path]:
    d = Path(jars_dir) / platform
    jars = sorted(p for p in d.glob("*.jar") if not re.search(r"-(sources|dev|javadoc)\.jar$", p.name))
    if not jars:
        raise SystemExit(f"no {platform} jars in {d}")
    return jars


def prepare_server(platform: str, sdir: Path, jars_dir: Path, view_distance: int = 8) -> list[str]:
    """Create a fresh server directory; returns the java command line."""
    if sdir.exists():
        shutil.rmtree(sdir)
    sdir.mkdir(parents=True)
    (sdir / "eula.txt").write_text("eula=true\n")
    props = {
        "online-mode": "false",
        "enforce-secure-profile": "false",
        "level-type": "minecraft\\:flat",
        "generator-settings": json.dumps(FLAT_SETTINGS, separators=(",", ":")).replace(":", "\\:"),
        "generate-structures": "false",
        "spawn-protection": "0",
        "spawn-monsters": "false",
        "spawn-animals": "false",
        "difficulty": "peaceful",
        "view-distance": str(view_distance),
        "simulation-distance": "8",
        "entity-broadcast-range-percentage": "500",
        "max-tick-time": "-1",
        "sync-chunk-writes": "false",
        "motd": "unstable-weapons-ci",
        "server-ip": "127.0.0.1",
        "server-port": os.environ.get("UW_SERVER_PORT", "25565"),  # local runs next to other servers
        "enable-command-block": "true",
        "allow-flight": "true",
        "pause-when-empty-seconds": "-1",
        "level-seed": "1",
    }
    (sdir / "server.properties").write_text("".join(f"{k}={v}\n" for k, v in props.items()))
    (sdir / "ops.json").write_text(json.dumps([{
        "uuid": offline_uuid(PLAYER), "name": PLAYER, "level": 4, "bypassesPlayerLimit": True}]))
    if platform == "fabric":
        jar = fabric_server_jar()
        mods = sdir / "mods"
        mods.mkdir()
        shutil.copy(fabric_api_jar(), mods)
        for j in jars_for("fabric", jars_dir):
            shutil.copy(j, mods)
    elif platform == "paper":
        jar = paper_server_jar()
        plugins = sdir / "plugins"
        plugins.mkdir()
        for j in jars_for("paper", jars_dir):
            shutil.copy(j, plugins)
        # quiet + deterministic: no update checks, no bStats
        (sdir / "plugins" / "bStats").mkdir()
        (sdir / "plugins" / "bStats" / "config.yml").write_text("enabled: false\n")
    else:
        raise SystemExit(f"unknown platform {platform}")
    shutil.copy(jar, sdir / "server.jar")
    java = os.environ.get("JAVA_BIN", "java")
    xmx = os.environ.get("UW_SERVER_XMX", "3G")
    cmd = [java, f"-Xmx{xmx}", "-Dpaper.disableChannelLimit=true", "-DPaper.IgnoreJavaVersion=true",
           "-jar", "server.jar", "--nogui"]
    return cmd


class Server:
    """A dedicated server with its console on stdin; every output line is kept for wait/expect."""

    def __init__(self, sdir: Path, cmd: list[str]):
        self.dir = Path(sdir)
        self.cmd = cmd
        self.lines: list[str] = []
        self.lock = threading.Lock()
        self.proc: subprocess.Popen | None = None

    def start(self, timeout: float = 600) -> None:
        self.out = open(self.dir / "console.log", "w", encoding="utf-8")
        self.proc = subprocess.Popen(self.cmd, cwd=self.dir, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                     stderr=subprocess.STDOUT, text=True, bufsize=1, encoding="utf-8",
                                     errors="replace")
        threading.Thread(target=self._pump, daemon=True).start()
        self.wait_for(r"Done \([0-9.,]+s\)!", timeout)

    def _pump(self) -> None:
        assert self.proc and self.proc.stdout
        for line in self.proc.stdout:
            line = line.rstrip("\n")
            with self.lock:
                self.lines.append(line)
            self.out.write(line + "\n")
            self.out.flush()

    def mark(self) -> int:
        with self.lock:
            return len(self.lines)

    def wait_for(self, pattern: str, timeout: float, since: int = 0) -> re.Match:
        rx = re.compile(pattern)
        end = time.time() + timeout
        i = since
        while time.time() < end:
            with self.lock:
                new = self.lines[i:]
            for line in new:
                i += 1
                m = rx.search(line)
                if m:
                    return m
            if self.proc and self.proc.poll() is not None:
                raise RuntimeError(f"server exited ({self.proc.returncode}) while waiting for {pattern!r}")
            time.sleep(0.2)
        raise TimeoutError(f"timeout ({timeout}s) waiting for {pattern!r}")

    def send(self, command: str) -> None:
        assert self.proc and self.proc.stdin
        print(f"> {command}", flush=True)
        self.proc.stdin.write(command.lstrip("/") + "\n")
        self.proc.stdin.flush()

    def query(self, command: str, timeout: float = 20) -> int:
        """Run an `execute if ...` test; returns the count (0 = failed)."""
        since = self.mark()
        self.send(command)
        m = self.wait_for(r"(?i)Test (passed|failed)(?:[.,] count: (\d+))?", timeout, since)
        if m.group(1).lower() == "failed":
            return 0
        return int(m.group(2) or 1)

    def stop(self, timeout: float = 90) -> int:
        if not self.proc:
            return 0
        if self.proc.poll() is None:
            try:
                self.send("stop")
                self.proc.wait(timeout)
            except Exception:  # noqa: BLE001
                self.proc.kill()
                self.proc.wait(30)
        self.out.close()
        return self.proc.returncode


# ---------------------------------------------------------------- log check

EXC = re.compile(r"(Exception|Error)(:|$)|^\s+at [\w$.]+\(|/ERROR\]|\[ERROR\]|FATAL")
# benign noise of a headless server/client without internet services or audio
BENIGN = [
    r"Unknown or incomplete command", r"Incorrect argument for command", r"<--\[HERE\]",
    r"Unknown game rule", r"gamerule",
    r"Failed to (fetch|retrieve) (profile|user properties)", r"YggdrasilServicesKeyInfo",
    r"Failed to get system info", r"Failed to verify authentication", r"authlib",
    r"OpenAL", r"Sound engine", r"No (audio|sound) device", r"SoundSystem", r"ALC",
    r"Failed to request yggdrasil public key", r"Couldn't (connect|fetch).*(realms|telemetry)",
    r"Realms", r"narrator", r"Narrator", r"Failed to load library .*flite",
    r"Can't keep up!",
]


def scan_log(path: Path, extra_ignore: list[str] | None = None) -> list[str]:
    if not path.exists():
        return [f"missing log {path}"]
    ignore = re.compile("|".join(BENIGN + (extra_ignore or [])))
    bad = []
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if EXC.search(line) and not ignore.search(line):
            bad.append(line)
    return bad
