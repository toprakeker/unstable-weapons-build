# CI, server fire tests and weapon videos

CI runs in GitHub Actions of the **public build mirror** `toprakeker/unstable-weapons-build`. The private source
repo `toprakeker/UnstableWeapons` never runs jobs (every job is guarded by
`github.repository == 'toprakeker/unstable-weapons-build'`). The mirror gets one sanitized commit per sync.

```
push private master -> tools/sync-build-mirror.sh -> mirror commit "sync <private sha>" -> workflow `ci`
   plan          ci/plan.py: validates ci/variants.json, makes the matrices
   build         build.yml: fabric/ (+ common/ unit tests) and paper/ with Java 21, artifact `jars`
   server-tests  server-tests.yml: Fabric + Paper 1.21.11 servers, every weapon fired, asserts (ci/server_test.py)
   videos        videos.yml: one job per variant, real Fabric client, mp4 per variant (ci/video.py) + `video-index`
   wither-parity wither-parity.yml: released Orbital Wither Cannon 1.0.8 jar vs our jar, same config + targets,
                 Fabric + Paper (ci/wither_parity.py; table in the job summary, JSON in `wither-parity-<platform>`)
```

## Sync (every time you want CI)

```
git push origin master
tools/sync-build-mirror.sh            # snapshot origin/master, scan, one commit, push -> CI starts
gh run list -R toprakeker/unstable-weapons-build -L 3
```

Automatic: the orchestration host runs `tools/ci/auto-sync.sh` every 5 minutes (systemd user timer
`uw-mirror-sync.timer`, units in `tools/ci/`). When the shared checkout's `master` head changed, it pushes
master to the private origin (best effort) and syncs it, so every commit an agent lands gets built, tested and
videoed without anyone running the sync by hand. A running CI run is never cancelled; while it runs only the
newest waiting sync is kept (GitHub concurrency). Install: `cp tools/ci/uw-mirror-sync.* ~/.config/systemd/user/
&& systemctl --user daemon-reload && systemctl --user enable --now uw-mirror-sync.timer`; logs:
`journalctl --user -u uw-mirror-sync`.

The snapshot comes from `git archive` (only committed files). Only paths in `tools/build-mirror/filter.rules`
reach the mirror (fabric/, paper/, common/, ci/, testclient/, tools/build-mirror/; the workflows are copied from
`.github/workflows` by `gen-workflow.py`). The scan (gitleaks + greps for LAN addresses, host names, home paths,
tokens, images/binaries, PLAN.md/reference/) aborts the sync before anything is committed. New top-level paths
CI needs must be added to `filter.rules`. Never use `secrets.` in a workflow (the generator refuses).

## Trigger a run by hand

```
gh workflow run ci -R toprakeker/unstable-weapons-build                       # everything
gh workflow run ci -R toprakeker/unstable-weapons-build -f only=nuke-rings,stab-star   # just these variants
gh workflow run ci -R toprakeker/unstable-weapons-build -f server_tests=false            # videos only
gh workflow run ci -R toprakeker/unstable-weapons-build -f videos=false                  # tests only
```

## Fetch videos

```
RUN=$(gh run list -R toprakeker/unstable-weapons-build -w ci -s success -L 1 --json databaseId -q '.[0].databaseId')
gh run download $RUN -R toprakeker/unstable-weapons-build -n video-index -D ci-out/$RUN/index   # index.md
gh run download $RUN -R toprakeker/unstable-weapons-build -n video-nuke-default -D ci-out/$RUN/nuke-default
gh run download $RUN -R toprakeker/unstable-weapons-build -p 'video-*' -D ci-out/$RUN                # all
```

Each `video-<id>` artifact holds `video-<id>.mp4` (1280x720, 30 fps, H.264 CRF 23, caption "Unstable Weapons |
weapon - variant"), `meta.json` and a thumbnail. `logs-video-<id>` has the server/client logs, the scenario and
three thumbnails. Artifacts are kept 90 days. `ci-out/` is gitignored.

## Add a weapon or variant (one line in ci/variants.json)

```json
{"id": "nuke-rings", "weapon": "Nuke", "variant": "rings",
 "give": ["orbital give {player} nuke 1 nuke.type=rings"],
 "camera": {"distance": 75, "height": 60, "look_dy": 20}, "effect_ticks": 320,
 "server_test": {"run": ["orbital strike {x} {y} {z} nuke"],
                 "expect": [{"run": "execute if block {x} {y} {z} minecraft:air", "within_s": 40}]}}
```

Planned entries are already in the file with `"enabled": false`: set `true` (and fix ids/commands) in the same
commit as the feature. Run `python3 ci/plan.py --list` to validate. Fields (defaults at the top of the file):

| Field | Meaning |
|---|---|
| `id` | unique, `[a-z0-9-]`, `<weapon>-<variant>`; artifact = `video-<id>` |
| `weapon`, `variant` | caption text |
| `enabled` | `false` = skipped everywhere |
| `video` | `false` = server test only |
| `setup` | console commands before the client joins (blocks, mobs, settings) |
| `player_setup` | commands the player runs first (default: clear, creative, night vision, `oconfig rod vanilla` so rod videos fire at the crosshair; the Unstable rod videos set `oconfig rod unstable` themselves) |
| `give` | commands that put the weapon in hotbar slot 0 (`orbital give {player} ...`) |
| `fire` | `rod_cast` (one right click), `rod_cast_reel` (cast, wait `reel_after_ticks`, reel), `use` (one click, crossbow), `hold_use` (hold `hold_ticks`, then click), `command` (`fire_commands` list), `steps` (`fire_steps`: raw driver steps, see below) |
| `camera` | `mode: oblique` (default; `distance`, `height`, `azimuth` degrees, `look_dy` = frame centre above target; `fov`), `mode: fixed` (`pos`, `look` offsets from the target) or `mode: player` (the view is the player's: stand at target+`offset`, look at target+`look_at_offset`) |
| `player` | for `oblique`/`fixed`: where the shooter stands (`offset` from the target, or `distance` + `azimuth_shift` from the camera line) and what it aims at (`aim`, a block offset; the ray hits that block's top face) |
| `perspective` | `player` mode only: `first`, `back` (third person, shows the player), `front` |
| `pre_ticks`, `effect_ticks` | game ticks recorded before firing / after firing. Clip length (`mc.clip_seconds`, 6-75 s): every wait counts at the tick rate it runs at, so a `fire_steps` `tick rate 1` makes slow motion and `tick rate 20` a time-lapse; `effect_ticks` run at the last rate set |
| `slowdown` | the scene runs at `/tick rate 20/slowdown` and the video is sped back up, so software rendering keeps up; 4 is normal, 8 for thousands of entities |
| `caption` | optional second caption line |
| `server_test` | `platforms` (default fabric+paper), `setup`, `run` (fire commands), `expect` list of `execute if ...` tests polled until `min` (default 1) within `within_s`, `expect_log` list of `{"log": regex, "within_s"}` that must show up in the server log (placeholders filled; with `"count": n` the regex must match exactly n lines, counted `within_s` seconds after the other checks), `teardown` (commands after the checks: put back global settings the test changed) |
| `server_mods` | extra Fabric server mods for this variant's server (video) / the Fabric server-test server: `[{"file", "url", "sha256"}]`, e.g. Carpet for fake players (`player X spawn`, `player X use once`) |
| `platform` | video only: `fabric` (default) or `paper` - the same Fabric client then joins a Paper server with the plugin |
| `video_checks` | video only: checks after the driver finished, on the still running server (the job fails on a miss): `expect` (`execute if ...` polled like a server test) and `expect_log` (regex over the whole server log, `count` = exactly n lines). The client has left by then: store player state from the scenario (`cmd` step `execute store success score #x obj unless items entity @s ...`) and test the score |
| `client_options`, `server_view_distance` | video only: `options.txt` overrides and the server's view distance (default 10). The client renders min(renderDistance, server view distance) chunks and fog ends there (x 16 blocks, also straight down): `{"renderDistance": 20}` + `server_view_distance: 16` let a high camera see the bedrock floor 120+ blocks below a stab |

Camera choice: `oblique`/`fixed` render from an invisible `item_display` named `uw_cam` (cinematic, steady), but
vanilla never draws the local player unless the camera is on it, so the shooter is invisible there. Use
`mode: player` + `perspective: back` when the player is the effect (wolves around the player, stasis teleport).

`setup` (video and server test) may contain the pseudo command `sleep <seconds>` (e.g. after spawning fake players);
a server test `run` also `wait-log <text>` (placeholders filled; waits up to `wait_log_s`, default 1800, for that server log line, e.g.
`wait-log stab columns done`, so the test does not `forceload remove` a shape that is still digging).

Placeholders: `{x} {y} {z}` = target block (videos: 0 56 0, top of the flat world; server tests: one spot per
variant), offsets like `{x+5}` / `{y-3}`, `{player}` = the CI player `CIBot` (op, offline account).

Driver steps (`fire_steps`, also what ci/video.py generates): `{"op": "cmd", "value": "..."}`,
`{"op": "wait", "ticks": N}`, `{"op": "wait_ms", "ms": N}`, `{"op": "look_at", "pos": [x, y, z], "ticks": N}`,
`{"op": "rotate", "yaw": a, "pitch": b}`, `{"op": "slot", "value": n}`, `{"op": "use"}`,
`{"op": "hold_use", "ticks": N}`, `{"op": "fly", "value": true}`, `{"op": "perspective", "value": "back"}`,
`{"op": "camera", "value": "uw_cam2"}` (a named `item_display` summoned in `setup`), `{"op": "fov", "value": 50}`,
`{"op": "click_name", "value": "Give", "type": "QUICK_MOVE"}` (click the slot of the open screen whose item has that
name: chest menus; `type` default PICKUP, `button` 0/1).
Cuts: `{"op": "sync", "value": "pause"}` stops the recording, `{"op": "sync", "value": "resume"}` starts a new
segment (joined at the end); `{"op": "sync", "value": "wait-log:<text>", "timeout_ms": N}` waits until the server log
shows `<text>` (e.g. `wait-log:stab columns done` while a shaped stab digs for minutes, recording paused).
Placeholders work inside them too.

## How a video is made (ci/video.py)

1. Fresh Fabric 1.21.11 server (Fabric API + the mod jar) with a flat world (bedrock, 116 stone, 3 dirt, grass:
   top at y=56), daytime, clear weather, peaceful, no drops, `entity-broadcast-range-percentage=500`.
2. Xvfb `:99` 1280x720, Mesa llvmpipe. `gradle runClient` in `testclient/` starts a real client (Fabric Loader,
   offline name CIBot) that joins `127.0.0.1` (`--quickPlayMultiplayer`). `options.txt`: render distance 10,
   no clouds, fast graphics, sound off, entity distance 500 %.
3. The driver mod `testclient/` (`ScenarioDriver`) plays `scenario.json`: setup commands, teleport to the camera,
   wait for terrain, give the weapon, hide the HUD, `/tick rate 20/slowdown`, `sync record` (ffmpeg x11grab
   starts), fire with a real right click (`interactItem`, the same path as the mouse), wait, `sync stop`.
4. ffmpeg re-encodes: speed restored (`setpts=PTS/slowdown`), 30 fps, caption, CRF 23. The job fails if the
   driver did not finish, the frames are blank, or the server log has exceptions.

Local trial (not on the Pi; a desktop Linux box with Java 21, Gradle 9.2, Xvfb, ffmpeg):
`python3 ci/video.py --id nuke-default --jars dist` with `dist/fabric/<mod>.jar`.

## Server fire tests (ci/server_test.py)

`python3 ci/server_test.py --platform fabric --jars dist` boots the server, places each variant at x = 300 * n,
forceloads it, runs `server_test.run`, polls `expect`, and fails on any ERROR/exception line in latest.log
(benign headless noise is listed in `ci/lib/mcserver.py`; add per-file patterns in `log_ignore`).
Weapons that need a player (railgun, stasis, mafia, totems) only get a server test once a command can fire them
without one (see ci/NEEDS.md); until then their video job is the end-to-end test.

## Real-player tests (.github/workflows/player-tests.yml)

One job per platform runs mineflayer bots (`tools/qa/bots.js`, Node 22) against a fresh Fabric / Paper server built
by `ci/lib/mcserver.py` (`QA_CI=1`): `tools/qa/globals_test.py` (every /oconfig system end to end), the size-31
MSPT measurement (`--mspt`, report only), `tools/qa/command_tree.py` (whole /orbital + /oconfig tree; report only,
summarised in `ci/QA-REPORT.md`), `tools/qa/rods_test.py`, `tools/qa/weapons_test.py`, `tools/qa/gui_test.py` (chest menus: bots read the open window with
the `window` op and click slots by item name). Results and server logs:
artifact `player-tests-<platform>` (`globals-*.json`, `mspt-*.json`, `tree-*.json`, ...).

## Stand-in profile

`ci/standin/variants.json` (`"jars": "standin"`) records the released Tovek Orbital Strike 1.0.3 and Orbital
Wither Cannon 1.0.8 jars (mirror release `standin-jars`, sha256 in `ci/standin/jars.sha256`); it proved the
pipeline before the mod built. Run it with `-f variants=ci/standin/variants.json`.
