# The Forge 1.20.1 line

This branch carries the art clearance from `main` onto upstream's `1.20.1` branch (base `6b8af7f259`). The two
upstream lines share almost all of their art: 885 of the 901 files in the 1.21 manifest are byte-identical here, so the
same replacements ship at the same paths. What differs, and what was done:

| On 1.20.1 | Done |
| --- | --- |
| `textures/block/multiblock/gcym/mega_blast_furnace/overlay_front*.png` (6) | Byte-identical to the retired Rotary Hearth Furnace overlays on 1.21, so they get the same replacements; their animation files (3 frames, frametime 16) are unchanged. |
| `textures/models/armor/metal_layer_{1,2}{,_overlay}.png` | Not in 1.20.1; no rows. |
| `shaders/core/rendertype_{,entity_}bloom.{vsh,fsh}`, `shaders/program/blur.fsh` | 1.20.1's own versions of the replaced stages. The replacements are the 1.21 ones with 1.20.1's interfaces: `fog_distance(ModelViewMat, pos, shape)`, the entity stage's `IViewRotMat`, and a blur that runs on Minecraft's `blit` vertex stage (1.20.1's `blur.json` has no `gtceu:blur` vertex, so `program/blur.vsh` doesn't ship here). |
| `shaders/program/filter_bloom_color.fsh` | Only on 1.20.1. It came in with the same bloom import (`a54117857`) whose authorship the 1.21 audit didn't accept, so it is replaced too: a new depth comparison that keeps a bloom texel only where its surface is the one the world pass kept. |
| `textures/block/overlay/machine/hpca/damaged{,_advanced}_emissive.png` | Only on 1.20.1: idle emissive layers for HPCA parts, added upstream in #3746 (2025-08-17) on top of the HPCA set that ships unchanged on both lines. Kept with that set. |

The renamed oil fluids, brittle charcoal, industrial TNT side and boat sheets are byte-identical to their 1.21
counterparts, none of which needed replacing.

All eight configured shader programs compile and link with `glslangValidator` (Minecraft 1.20.1's `fog.glsl`,
`light.glsl` and `blit.vsh` expanded), and every uniform they read is declared in their program files. That is a
static check, not a visual comparison.
