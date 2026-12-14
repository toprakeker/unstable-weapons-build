# QA report: every /orbital and /oconfig command, Fabric + Paper 1.21.11

Produced by `tools/qa/command_tree.py` (globals agent). An op bot (mineflayer) receives the command graph the
server declares; every executable path under `/orbital` and `/oconfig` is run with good values (tab-completion
suggestions first), with a bad value at every argument, tab completion is checked at every node, and a non-op
player must be refused. Lists the tree completes from (trust, presets, armed rods, immortal players) are filled
first. Fresh servers, latest master (`b3d239d`), run on the test host and in CI
(`.github/workflows/player-tests.yml`, artifact `player-tests-<platform>`, run 49191567043 has the same counts).

| platform | executable paths | checks | failures | of them in the globals area |
|---|---|---|---|---|
| Fabric | 308 | 687 | 2 (1 is a QA false positive, fixed) | 0 |
| Paper  | 308 | 687 | 25 (1 is a QA false positive, fixed) | 0 |

Real-player suites in the same job: `globals_test.py` 76/77 on both platforms in that run (the one miss is a test
step that handed the owner's railgun over but left it in his slot 0; fixed in `9f0bcca`; locally 76/76 on both
platforms before the railgun check was added), `rods_test.py` 80/80, `weapons_test.py` 21/21, no exception in any
server log. The `/oconfig` tree (every key, bad values, `immortality add|remove|list`, `list`, `reset`) has no
finding on either platform; non-op and trusted non-op players are refused `/oconfig` on both.

## Findings (not in the globals area), exact repro

Repro on a fresh server, from the console, player `QaOp` online, nobody called `NoSuchPlayerQa` online.

### rods / core: Paper accepts player selectors that match nobody (23 checks)
Fabric answers `No player was found`; Paper resolves the selector to an empty list and reports success:
- `/orbital give NoSuchPlayerQa stasis` -> `Gave 1 Stasis to 0 player(s), 1 use(s) each` (same for every type,
  every amount / `infinite` variant: `stasis [pos] [amount] [infinite]`, `stasisTotem ...`, `thorns <victims> ...`,
  `nullTotem <victims> ...`, `boss ...`).
- Victims that match nobody are accepted too: `/orbital give QaOp thorns NoSuchPlayerQa` ->
  `Gave 1 Thorns Machine to 1 player(s), 64 use(s) each` (a thorns machine / totem of null linked to nobody);
  same for `nullTotem`.
Fix idea: in Paper `RodCommands` give / link, fail with "No player was found" when the resolved target or victim
list is empty (as Fabric's `EntityArgumentType.getPlayers` does).

### patterns: `stab.roofBlocks` accepts unknown block ids (both platforms)
`/orbital settings systems osc stab roofBlocks zz_not_a_valid_value` -> `stab.roofBlocks set to: zz_not_a_valid_value`.
Unknown ids are silently ignored when the stab runs, so a typo disables the roof stop without a warning.
Fix idea: the same platform registry hook `/oconfig recipe` now uses (`ArsenalSchemas.itemExists`), for blocks.

### QA false positive (fixed in the script, no bug)
`/orbital rods fire zz_not_a_valid_value` "fired" because the bad-value pass had armed a rod with that very id via
`/orbital rods arm <pos> <type> zz_not_a_valid_value` (any new id is valid there). `rods arm` ids are now treated
as free text.

## By design (not reported as failures)
- Free text: `/oconfig deathban message`, `/oconfig death sound id` (resource-pack sounds), `/orbital settings
  displayName <type>`.
- `/oconfig recipe nuke|stab` with an unknown item is now refused ("Unknown item ... in the recipe"; was accepted
  before this pass, fixed in the globals area).
- `/oconfig immortality add` with no matching player answers "No player was found" on both platforms (Paper
  answered nothing before this pass, fixed).
- Inside `execute as <player> run ...` vanilla swallows selector errors of the forked context, so bad player names
  are checked from the console directly.

## How to rerun
```
# on the test host (bench lock, Xmx2G, 127.0.0.1); jar = the built mod / plugin jar
python3 tools/qa/command_tree.py fabric <fabric jar> 25712 --out tree-fabric.json --md tree-fabric.md
python3 tools/qa/command_tree.py paper  <paper jar>  25712 --out tree-paper.json  --md tree-paper.md
python3 tools/qa/qa_report.py report.md tree-fabric.json tree-paper.json globals-fabric.json globals-paper.json
```
