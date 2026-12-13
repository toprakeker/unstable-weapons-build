# Hooks CI would like from fabric/ and paper/ (owned by the mod agents)

CI never edits fabric/ or paper/. These would make the server tests cover more and the videos more robust.

1. **Fire without a player** (server tests for player-bound weapons): `/orbital strike <pos> <weapon>` already
   works from the console for nuke, stab, wolf, wither. For railgun, stasis, mafia, thorns and the totems,
   please make the console form do something testable with no player (e.g. railgun: arrows from `<pos>` + 40
   blocks up straight down; stasis: teleport `@e[type=armor_stand,tag=uw_ci,limit=1]` or a `as <entity>`
   argument), or add `/orbital debug fire <weapon> <pos> [as <entity>] [key=value ...]`. Then add
   `server_test` blocks for them in ci/variants.json.
2. **Paper parity**: ci/variants.json runs the same `orbital strike ...` / `orbital give ...` commands on the
   Paper plugin; if Paper's command tree differs, put `"platforms": ["fabric"]` on that test or tell CI the
   Paper spelling.
3. **Strike-done log line**: one INFO line per finished strike, e.g. `[unstableweapons] strike done nuke
   rings at 0 56 0 (205 TNT)`, would let the tests wait for completion instead of polling blocks.
4. **Type ids**: the disabled entries in ci/variants.json guess type ids (`rings`, `wide_circle`, `scatter`,
   `boss type=warden`, `thorns`, `mafia`, `totemstasis`, `nulltotem`, `orbital magazine fire all|sequence`).
   Whoever lands a feature: correct the line and set `"enabled": true` in the same commit.

Status (weapons agent): 1. done: `/orbital debug fire <weapon> <pos> [as <entity>] [key=value ...]` on Fabric and
Paper (variant `console-fire`; railgun from the console comes straight down from 32 blocks up, with an executing
entity from 50 above it); mafia / thorns / totems / barrel stasis are also tested with Carpet fake players
(`server_mods`). 2. same grammar on Paper. 3. done: every weapon logs `strike done <weapon> <variant> at x y z (...)`
(nuke / stab / wither once their tagged entities are gone). 4. ids fixed: `boss` (+ `orbital settings systems boss
type <t>`), `mafia`, `thorns`, `nulltotem`, `stasistotem`, `orbital strike magazine fire all|sequence`.
