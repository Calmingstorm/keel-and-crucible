# Reviewed projection profiles

`baseline.json` is the F05 build profile. `native_commit` pins exactly the K&C Git
snapshot used for input; `baseline` records the F04 reviewed starting point. The
build reads selected blobs from that commit, not from `HEAD` or the working tree.
The selected paths must agree in the pinned tree, `HEAD`, index and on-disk bytes.
Other paths, including Fabric edits, do not have to be clean. Checkouts with line
ending conversion or sparse checkout must still supply the selected files as
byte-identical regular files. Fetch the reviewed history if the pin is absent.

From the K&C root:

```sh
python3 fabric/tools/project.py
python3 fabric/tools/project.py --check
python3 fabric/tools/check_projection.py
```

The default destination is `fabric/build/projection/`. `java/` contains the
vanilla-only `GTBlockStateProperties`; `resources/` contains the verbatim Chinese
locale map. Those are the only two runtime outputs. `fixtureJava/` contains five
F04 proof files that depend on scratch collaborators; neither that tree nor the
owned policy under `fabric/owned/fixtures/` is production Java. `ledger.json`
records the Git pins, tool/profile hashes, all input and output hashes, and the
rules applied. A successful repeat leaves a current tree untouched. A failed
review or snapshot guard does not replace previous output.

When advancing the native pin, review the diff from `baseline` to the proposed
`native_commit`. Every changed path in that range needs a classification, even
if no output is planned. Review omitted or overridden code and the excluded
parts of slices before updating hashes. Updating only Fabric code does not
require repinning. The allowlist covers this slice, not the whole native project,
and the Java checks complement rather than replace compilation and runtime tests.

## F09 fluid transactions

`fluid-storage.json` is a separate six-file profile pinned to the native F02
snapshot. `gradle/fluid-storage.gradle` adds only its `java/` directory to the
Fabric main source set; it does not change the baseline or compile `fixtureJava/`.
The same projector enforces pin, HEAD, index and worktree agreement, plus exact
source hashes, checked F02 anchors and an import allowlist. The output ledger
hashes the anchor module as well as the common projector and profile.

```sh
python3 fabric/tools/project.py --profile fabric/profiles/fluid-storage.json \
    --out fabric/build/projection-fluid-storage --check
python3 -m unittest discover -s fabric/tools -p test_project_fluid_storage.py
```

The projection retains native tank routing, IO contracts and listener dispatch,
but not the machine binding, recipe accounting or save/sync annotations. Both
projections use the `IO` enum from `f08-recipes.json`. Concrete providers in this
task are GameTest fixtures; production bindings land with their machines. The F04
`fluid.json` below is a different profile for replaying recipe-input grouping.

## Retained F04 replays

F04 tested five cherry-picks from GTCEu `1.21` at
`7cc39c93a43ff996c94aa9d6c0b817c62f56d5b5`, starting from K&C
`d57b438ce119d802f69c3af4895a7d3d0fb80885`. The table lists the upstream change and
its replay commit in order:

| Upstream | Replay commit | Review |
| --- | --- | --- |
| `b2124dfd5` (#5658) | `ca211342111e7a74d8eff772681155b74d1270e4` | Lathe null guard falls inside the existing selected method. |
| `affe0d9c0` (#5669) | `4dd504da3661b1b19df064fa10bc2f4961a2f68c` | `fluid-prereq.json`: two anchors replace the stale one; the excluded region and five unported paths were reviewed. |
| `c29486724` (#5706) | `ba1e475974ed4c489ef77a22e28452538cbda248` | `fluid.json`: same fluid rules and fixture adapter; the item counterpart gets a reviewed omission digest. |
| `7cc39c93a` (#5720) | `3246f1ee308ced6dde5f36867b3bd9317973b06b` | Real provider change requires a new owned Jade display-policy review, not actual Jade integration. |
| `d49b4309a` (#5740) | `a3b2d19d9de77d70de61c65afb29115316f2d7d3` | `replay.json`: final profile, including the Jade policy and copied locale. |

The replay commits and F04 Java fixture collaborators remain in the original
scratch repository, not on the production branch. Baseline builds and checks
do not need it. To rerun the projection checks with the scratch objects:

```sh
python3 fabric/tools/check_projection.py --replay-repo /path/to/kc-f04-merge/replay
```

For an individual stage, use a checkout whose selected paths match that
stage's `native_commit`, pass it to `project.py --repo`, choose the corresponding
`--profile`, and set `--out fabric/build/projection-replay` to leave the build's
default projection alone.
