#!/usr/bin/env python3
"""Combine the per-variant meta.json files into one index.

    ci/index.py <dir with one folder per downloaded video artifact> <out dir> [run url]

Writes <out>/index.md (table: weapon, variant, duration, artifact name, status) and index.json; copies the
first thumbnail of each video next to it as <id>.png.
"""
import json
import shutil
import sys
from pathlib import Path

src, out = Path(sys.argv[1]), Path(sys.argv[2])
run = sys.argv[3] if len(sys.argv) > 3 else ""
out.mkdir(parents=True, exist_ok=True)
rows = []
for meta in sorted(src.rglob("meta.json")):
    m = json.loads(meta.read_text())
    thumb = meta.parent / "thumb-2.png"
    if thumb.exists():
        shutil.copy(thumb, out / f"{m['id']}.png")
    m["has_mp4"] = (meta.parent / m.get("file", "")).exists()
    rows.append(m)
rows.sort(key=lambda m: (m["weapon"], m["variant"]))
lines = ["# Unstable Weapons - weapon videos", ""]
if run:
    lines += [f"Run: {run}", ""]
lines += ["Download one: `gh run download <run id> -R toprakeker/unstable-weapons-build -n video-<id>`; all: "
          "`gh run download <run id> -R toprakeker/unstable-weapons-build -p 'video-*'`.", "",
          "| Weapon | Variant | Length | Artifact | Status |", "|---|---|---|---|---|"]
for m in rows:
    status = "ok" if not m.get("errors") else "FAILED: " + "; ".join(m["errors"])
    if not m["has_mp4"]:
        status = "no mp4; " + status
    lines.append(f"| {m['weapon']} | {m['variant']} | {m.get('duration_s', 0)} s | `{m['artifact']}` | {status} |")
lines += ["", f"{len(rows)} videos, {sum(1 for m in rows if not m.get('errors'))} ok."]
(out / "index.md").write_text("\n".join(lines) + "\n")
(out / "index.json").write_text(json.dumps(rows, indent=1))
print("\n".join(lines))
