# unstable-weapons-build

Build mirror for Unstable Weapons (a Minecraft Fabric mod + Paper plugin). This repository only exists so CI
can build, test and record snapshots; development happens elsewhere and no pull requests or issues are taken
here.

Every commit is one snapshot of the source, titled `sync <source commit>`. The `ci` workflow runs:

- `build`: Fabric and Paper jars (Java 21) with unit tests, artifact `jars`
- `server-tests`: Fabric and Paper 1.21.11 dedicated servers, every weapon fired at a flat test world,
  entity/block assertions and a clean server log
- `videos`: one mp4 per weapon and variant, recorded from a real Fabric client under Xvfb (software
  rendering), artifacts `video-<weapon>-<variant>` and `video-index`

All rights reserved, see [LICENSE](LICENSE). The source is visible for build transparency only.
