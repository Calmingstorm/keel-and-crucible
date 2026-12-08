# First electric machine: LV Compressor

`gtceu:lv_compressor` registers a [machine definition](MACHINE-PROJECTION.md), block, item, and block entity. It shares the
bronze compressor's transaction-backed item slots, live `gtceu:compressor`
recipe matching, and in-flight job persistence. The shared recipe subset is one
deterministic item input and output, one tick EU input, and no conditions or
parallelism. At LV, the admitted recipes do not overclock: an ULV recipe skips
its first overclock, and LV recipes already match the machine tier. The shipped
sandstone recipe consumes four sand and 600 EU (2 EU for 300 work ticks).

- Native `FabricEuStorage.SIDED` accepts whole packets up to 32 V at 1 A per
  tick across all six sides and the unsided view. Capacity is 2,048 EU. Packet
  and amperage reservations both roll back with the transaction. There is no
  native EU output, steam storage, or direct Team Reborn Energy provider.
- The item output face defaults to the rear and rejects item import, but it
  still accepts EU. Items may be imported on the other faces and exported from
  any face. Output space is checked before input is consumed. Sandstone work
  does not start without EU, and starvation regresses paid progress to one and
  backs off by 60 ticks per failed check, up to 300. EU is not spent during
  backoff or while completed output is blocked.
- Save data persists the two item slots, energy, output, remaining work and
  retry state. The bronze compressor's saved job keys, steam tank, and vent
  behavior are retained. Idle and active models use native art; waiting is active.

Above-LV packets are rejected without transferring EU. NeoForge instead
consumes the packet and can destroy the machine. Environmental hazards, more
tiers, crafting progression, GUI,
battery/circuit slots, configurable item output and auto-output are not in this
slice. No live client rendering verification is claimed.

Run `verifyGameTests` from `fabric/` under `/tmp/kc-jvm.lock2` with Java 21.
The integration test feeds a real F10 converter with Team Reborn Energy,
validates its setting-gated EU transfer into the real LV compressor, and
checks that the compressor itself is not an FE connection.
The [snapshot runbook](tools/registry-snapshot-evidence.md) describes the scoped
LV verifier and the broad progress comparison.
