# K11 block entity renderer boundary (Fabric 1.21.1)

Production renders projections supplied by a synchronized block entity. Neither feedback into
gameplay nor a registry alias for a real machine is part of the renderer. The F07 companion is
disposable and is not on a production source set. Its blockstate aliases refer to stock models;
`f07_client_assets.py` follows those references against the hash-pinned K&C reference JAR.

## Registration and culling

- Call `GTBlockEntityRenderers.install()` once on the production client. Register providers with
  the actual BE types when those types exist. A type hosting more than one effect can combine
  providers with `GTBlockEntityRenderers.combine`; check each effect's visibility separately.
- Publish new values after the synchronized gameplay fields are applied. Keep the off-screen
  predicate stable for a given block type so vanilla's compiled section/global lists do not need
  a rebuild on every state change. Fabric's world-render frustum supplies a world-space AABB
  test at dispatch. Global effects use per-frame, render-thread deduplication because vanilla
  can encounter the same BE in both compiled and global lists. The real culling/frustum path
  still needs to be validated under supported alternate renderers.
- Tank/chest/readout are local. Assembly lines and plants follow main's local policy, with
  directional beam bounds and world-space plant bounds respectively. Fluid area, central
  monitor and fusion can be global; the fluid area applies its declared 32-block limit and fusion
  64. Main's central monitor overrides the default distance gate with formed-state checking;
  the Fabric path does not add a new distance limit. A missing frame frustum fails open.
- Quantum, super and creative tanks share the same two-sided window/fluid renderer. Provide
  transfer droplets, a long-sized capacity/amount, and the displayed variant's gas flag. The
  renderer gets a current atlas sprite and uses the native opacity rule. Only the display number
  is converted from droplets to mB. A locked empty tank shows `*`, a creative display shows `∞`.
- Main's rotors are authored multipart chunk models with an animated spinning texture. Boiler
  fire is a chunk-model substitution on parts one layer in relative-down from the controller.
  Use `RotorHolderVisualState` and `BoilerPartVisual` with the respective chunk publisher; neither
  has a BER. Placed drums are opaque and have no fluid BER; main's drum preview is an item
  decorator, not a placed effect.
- Computer Monitor cover lines are resolved by the publisher and rendered fullbright. The
  central monitor consumes resolved text, image and graphic projections; its module UI,
  placeholder evaluation and networking are not implemented at this boundary. F07's FRAPI
  facade renderer still emits translucent full-block facades on the chunk path, unlike main's
  special BER split. Do not add a second facade renderer without suppressing the chunk geometry.
- Fusion has the ordinary visible ring and fade, not a bloom draw. Unknown modded plant head/body
  and stem fruit relationships can be supplied by the publisher; vanilla `renderSingleBlock`
  does not implement the NeoForge-specific model-data and layer extensions.

## Disposable fixtures

Hook `BerFixture.install()` in `Scene.onInitialize()` and `BerFixtureClient.install()` in
`SceneClient.onInitializeClient()`. Run `/f07scene setup`, then `/k11ber setup`. Use clear noon,
FOV 50 with dynamic FOV disabled, 1280x720, spectator, and hide HUD. Positions below are feet
coordinates for `/tp`, with yaw and pitch in degrees. Log lines `K11 BER client snapshot`
witness receipt on the client; do not treat those lines as proof of drawn pixels.

| View | Command `/k11ber …` | X Y Z Yaw Pitch |
| --- | --- | --- |
| IV Quantum Tank | `tank empty`, `partial`, `full`, `lava`, `locked` | `5.5 99.23 -2.35 0 6.96826` |
| LV Super Tank | `super empty`, `partial`, `full`, `lava`, `locked` | `3.5 99.23 -2.35 0 6.96826` |
| IV Quantum Chest | `chest empty`, `diamond`, `locked` | `7.5 99.23 -2.35 0 6.96826` |
| Bronze Drum | `drum empty`, `partial` (negative control) | `9.5 99.23 -2.35 0 6.96826` |
| IV Rotor Holder | `rotor empty`, `idle`, `working`, `emissive` | `19.5 101.7 -4.5 0 10` |
| Bronze Boiler parts | `boiler idle`, `working` | `24.5 100.2 -5.4 0 3` |
| Monitor content | `monitor idle`, `working` | `27.5 100 -5.5 0 1` |
| Fusion ring | `fusion idle`, `working` | `35.5 105 -7.5 0 24` |
| Fluid area | `area idle`, `working` | `50.5 102 -4.5 0 27` |

For reload checks, capture before changing the variant, repeat after the relevant packet and
resource reload, then compare after restoration at the same camera. The chest rotation is
time-dependent. Static boiler and rotor fixtures demonstrate model selection, not a formed
multiblock. Dedicated projection checks are in `TankBoilerProjectionGameTest`,
`MonitorFusionProjectionGameTest`, `FluidAreaRotorProjectionGameTest`, and
`BootstrapGameTest.machineDetailSnapshotIsolation`.
