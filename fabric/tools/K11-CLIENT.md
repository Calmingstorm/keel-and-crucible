# K11 packaged client: block entities, items, and bloom

Use the isolated [F07 launcher and staging protocol](F07-CLIENT.md) with K11's
production JAR and its separately built companion. Reproduce K11 by running
`python3 -u tools/k11_client_capture.py --out /home/odin/projects/kc-f07-client/captures-k11-new`
from `fabric/` while the isolated client is in its staged integrated world. The
optional positional suites are `items`, `ber`, and `bloom`. A new disposable world
is recommended; previous photo-box blocks can otherwise linger. The companion
and its assets are not included in the shipped K&C artifact.

- [BER projections, culling, and fixture scenes](K11-BER.md)
- [Held items and component-based fixtures](f07-client-companion/K11-ITEMS.md)
- Bloom is a vanilla `PostChain` that does not occupy the vanilla entity-outline,
  accessibility, or Fabulous chain slots. The build keeps the K&C shader bodies
  and aliases only their program JSON references; 1.21.1 vanilla cannot address a
  namespaced `EffectInstance`. Source quads come from the block's FRAPI emission,
  including connected-texture replacements and inherited face metadata. The mask
  samples opaque depth before the Fabulous combine overwrites it. Fabulous
  needs the bloom chain before its combine; the regular path composites at
  the end of the world stage. Both run before the hand and HUD. The ModularUI
  projection gives all depth-enabled targets the same packed format, so the
  vanilla Fabulous depth copies work while retaining GUI stencil support.
  This deliberately is not NeoForge's chunk-layer hack.
- The base draw stays fullbright and observes the authored blend mode even when
  bloom is disabled. Explicit sprite `bloom` overrides the default for emissive
  quads. `-Dgtceu.fabric.bloom=disabled|unreal|unity` selects the initial mode;
  `GTBloom.configure` is the client config seam. The fixture command
  `k11graphics <fancy|fabulous> <disabled|unreal|unity>` switches modes for A/B
  tests. A renderer must provide FRAPI; shader-pack pipelines detected through
  Iris opt out. The mask replay is range/budget limited, and the last-stage
  approach does not promise intersection parity through arbitrary translucent
  geometry or dynamic BER/item bloom.
- The dark-room camera uses the same feet position, pitch, FOV, framebuffer, and
  world-light-free lamp as NeoForge. Compare outside the lamp as well as inside:
  a dark backdrop must brighten with bloom and the lamp must already be bright
  when bloom is disabled. Test both graphics modes, then reload resources and
  capture again. A fullbright-only image is a failing bloom check.

The real gameplay types, components, and publishers still have to be bound when
present on the integration branch. These fixtures are not proof of machine
recipes, fluid storage rules, network scheduling, or a release-ready Fabric mod.
