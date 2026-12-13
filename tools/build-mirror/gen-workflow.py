#!/usr/bin/env python3
"""Copy the source workflows into the build mirror, with checks.

    gen-workflow.py <source .github/workflows dir> <mirror .github/workflows dir>

The workflows are written for the mirror already (their jobs run only when github.repository is the mirror), so
they are copied verbatim. Fails loudly if a workflow uses repo secrets, a self-hosted runner, or pull_request_target
(the mirror is public), or if the files the CI chain needs are missing.
"""
import re
import shutil
import sys
from pathlib import Path

src, dst = Path(sys.argv[1]), Path(sys.argv[2])
NEEDED = {"ci.yml", "build.yml", "server-tests.yml", "videos.yml"}
files = sorted(p for p in src.glob("*.yml"))
missing = NEEDED - {p.name for p in files}
if missing:
    sys.exit(f"gen-workflow: missing workflows {sorted(missing)}")
for old in dst.glob("*.yml"):
    old.unlink()
for p in files:
    text = p.read_text(encoding="utf-8")
    for pat, why in ((r"secrets\.", "uses repo secrets"), (r"self-hosted", "uses a self-hosted runner"),
                     (r"pull_request_target", "runs on pull_request_target")):
        if re.search(pat, text):
            sys.exit(f"gen-workflow: {p.name} {why}")
    shutil.copy(p, dst / p.name)
ci = (dst / "ci.yml").read_text(encoding="utf-8")
if "github.repository == 'toprakeker/unstable-weapons-build'" not in ci:
    sys.exit("gen-workflow: ci.yml lost its mirror-only guard")
print(f"workflows: {', '.join(p.name for p in files)}")
