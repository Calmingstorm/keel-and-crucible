# K11 item rendering checks (client companion only)

The companion registers inert items under `kc_f07_test:k11_item_*`. The existing F07 staging script follows their model references and copies the stock GT tool/machine models and texture dependencies from the hash-pinned K&C release. The cell fixture uses the stock cell JSON at a fixture ID. No stock art is duplicated into the production Fabric JAR. The companion's component data is test-only and does not implement storage or tools.

The production client calls `GTItemModels.register()` and routes `neoforge:fluid_container` model JSON to `FluidCellModels.read`. The companion calls `K11ItemFixture.register()` in common init and `K11ItemFixtureClient.register()` in client init. Use one call each, not duplicate Fabric entrypoints. Future registry work should bind the real items through `registerGeneratedTool` (or `registerTool` with authored models), `FluidCellModels.registerCell`, `registerQuantumChest` and `registerQuantumTank`. Static machine items still use the F07 custom model alias without a second renderer.

## Capture protocol

For the native held-item match, use first-person Creative, FOV 50, view bob and dynamic FOV disabled, 1280×720, clear noon, and the smooth-stone platform from F03. Use `/tp @s 10.5 100 -4.5 0 8`. Leave the HUD visible: suppressing it also suppresses the first-person hand in 1.21.1. Wait for item-equip animation after each command and capture without moving. Run before adding nearby BER props to keep the background matched.

| `/k11item` case | Expected item or change |
| --- | --- |
| `clear` | Both hands empty; useful background reference |
| `wrench` | Stock steel wrench head and secondary overlay |
| `powered_wrench` | Same steel palette over the stock LV electric wrench, with untinted power unit |
| `empty` | Stock empty fluid cell; no liquid geometry |
| `water` | Same cell with water still sprite and variant tint |
| `lava` | Same cell with stock orange compensation and fullbright liquid |
| `variant` | Same cell with the F07 synthetic variant's translucent ARGB |
| `tank` | IV quantum tank shell alone |
| `tank_water` | Same tank with 3 buckets of 8, at 37.5%, and 3k readout |
| `chest` | IV quantum chest shell alone |
| `chest_diamond` | Same chest with rotating diamond and 1k readout |

Match `wrench`, `empty`, `water`, and `tank` against `gtceu:steel_wrench`, `gtceu:fluid_cell`, `gtceu:fluid_cell[gtceu:fluid_content={id:"minecraft:water",amount:1000}]` and `gtceu:iv_quantum_tank`, respectively. Additional cases are Fabric coverage unless the native equivalent was also captured. For a reload check, capture `empty`/`water`, issue a resource reload, recapture both at the same camera, and inspect the new `[kc-k11-item] PASS` log entry. Do not compare animation frames byte-for-byte for water animation or the rotating chest contents.

The probe checks actual post-reload tool tint indices and providers, the cell base and its emitted fluid quad sprite bounds/material/color/light, sequence isolation between stacks, and the machine dispatch wrapper and FRAPI shell. Pixel parity, buffer composition, and nested item rendering still need the capture run. This is not a generic NeoForge `fluid_container` implementation: only the GT cells' base/window/cover schema is supported; other parent families, arbitrary gas flips and loader extensions are not ported. The production cell uses the current client atlas/variant handlers and the active FRAPI implementation. Without FRAPI it displays only the static base. Custom GT fluid light which is not reflected in the fluid's Fabric block state is not inferred, and non-vanilla renderer/shader compatibility is not asserted.
