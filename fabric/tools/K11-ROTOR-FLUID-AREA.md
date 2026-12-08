# K11: rotor holder and multiblock fluid area

These adapters follow the F07 companion boundary. The Fabric artifact has no real rotor holder or
workable multiblock registrations in this lane. The companion may provide a synchronized stand-in;
it does not validate actual machine gameplay or recipe networking.

## Rotor holder

Main's turbine casing blocks are ordinary static casing blocks. The separate rotor holder selects
formed/unformed hulls, adds a formed 3-by-3 ring, and uses the stock idle/spinning/emissive rotor
models only when formed with a valid rotor. `RotorHolderPartMachine` selects spinning when speed is
positive, including spin-down, and selects the emissive variant from the installed material. The
spinning model replaces the sprite with an animated atlas sprite, not a rotating mesh.

Publish `RotorHolderVisualState.project(...).applyTo(base, materialArgb)` via the F07 render
snapshot and invalidate the client model after publication. A holder's client color provider can
wrap its base provider using `RotorHolderTint.withFallback`, which reads the immutable primary
material color for tint indices 2 and -103 without replacing paint. `worldBounds` describes the
formed ring (even without a rotor) and covers the outer F07 layer depth. These quads still belong
to the holder's chunk section and obey its authored front-face culling; the bounds are not a new
chunk culling API. An out-of-view section at a boundary can still cost the overlapping geometry.

## Fluid area

Main uses the same area behavior for fixed Primitive Blast Furnace lava and recipe-dependent
Large Chemical Bath and Large Mixer fluids. Pass trait offsets relative to the controller in world
axes; the adapter does not rotate them a second time. Pass the upstream recipe fluid selection
(output before input, then first nonempty stack in the selected ingredient), not a tank amount.
There is no F08 recipe binding in this lane. Fixed fluids ignore active state; recipe fluid is
cleared immediately when idle rather than following main's conditional 20-tick cache refresh.

`StockFluidAreaLayout` projects the source-defined controller layouts and the furnace's fixed
lava. Use it from a real trait when calculating offsets from orientation, or pass already synced
offsets directly to `FluidAreaRenderState`. It does not form, tick, or register a machine.

`FluidAreaRenderState` resolves relative faces, the stock inset/fullbright, and the aggregate
world-space bounds. `FluidAreaBlockEntityRenderer` uses the live still sprite and position-
independent variant tint, and maps the fluid layer to the appropriate entity sheet for the current
transparency mode. It enforces the declared 32-block controller distance; main declares that value
but its `shouldRender` only tests for the trait. The port replaces main's mixed absolute/relative
and distance-inflated box with a conservative union of the translated tiles. The renderer needs
the shared `GTBlockEntityRenderers.install()` hooks for frustum culling and duplicate suppression.
Global eligibility is stable by block type, not by active state. A controller still must be loaded.

## Remaining validation

The dedicated `FluidAreaRotorProjectionGameTest` covers projection and bounds; register it in the
shared GameTest entrypoint or invoke its methods from the existing registered suite. Verify the
companion's tint registration, signed tint behavior on the chosen renderer, animated atlas frames,
fluid visibility with an off-screen controller, and reload/transparency parity in coordinated runs.
An absent fluid sprite produces no draw. Static source checks do not establish visual parity.
