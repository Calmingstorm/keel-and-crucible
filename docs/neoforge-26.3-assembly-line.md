# NeoForge 26.3 assembly-line renderer

The partial 26.3 build registers the original `gtceu:assembly_line` controller
block and item with an assembly-line block entity. This ports the upright,
unflipped pair of progressive laser rows from `AssemblyLineRender`. It does not
port multiblock formation, recipe processing, legacy machine saves, configurable
laser color, or bloom. Redstone is the input to this slice's server-side visual
state: power starts a 120-game-tick sweep and the completed rows stay lit until
power is removed. Animation starts again from the first pair on the next pulse.

The renderer extracts direction and interpolated progress into a frame value;
the submitted geometry does not read the world or hold the block entity. Its
render bounds enclose the entire sweep in world space. The renderer enters the
client's global block-entity path so it can be discovered even if the controller's
section is not visible, but NeoForge still tests its bounds against the frustum
and the renderer applies its distance limit to the expanded box. No laser state
is cached across frames or resource reloads.

Use `bash tools/locked-gradle-263.sh verifyGameTests -PgameTestId=kc263test:assembly_line`
to check the server lifecycle, snapshot packets, persistence round trip and the
four directional bounds. This is separate from packaged client checks of actual
rendered frames, frustum culling, resource reload and destruction.
