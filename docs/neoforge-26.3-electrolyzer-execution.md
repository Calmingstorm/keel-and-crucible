# N15 LV Electrolyzer execution gate

**Decision: recipe admitted; execution deferred.** PR #60's `33dcfe1af`
registers the LV Electrolyzer definition, block, item and block entity. Its
block entity has neither a server recipe ticker nor machine I/O traits.
PR #56's lookup gives it candidates from the native manager, not a supply of
items, a place to put outputs, or a supply of EU. This patch does not add a
ticker, handlers or any new machine identity.

## Admitted recipe

`gtceu:electrolyzer/bone_meal_electrolysis` is the recipe from
`SeparationRecipes` on pinned main `35b1af9b5`: 3 bone meal in, 1 Calcium
dust out, 96 productive ticks at 26 EU/t (2,496 EU with no retries).
The datapack uses the real type and the registered `gtceu:calcium_dust` form.
Water electrolysis would need the unported Oxygen form and one fluid input
and two distinct fluid outputs. The `electrolyzer` GameTest places the real
block, uses its BE's definition to find the recipe, and checks manager,
registry and snapshot identity, input, output, duration and EU/t.
It does not exercise execution.

## EU source decision

- **Small Sodium Battery** (`gtceu:lv_sodium_battery`) is the smallest real
  candidate for a creative-mode witness. Main's `GTItems` gives it 80,000 EU
  at LV and `ElectricStats.fillItemCategory` provides a genuinely charged
  stack. The 26.3 allowlist does not include the battery, its persistent GT
  charge component and item capability, or `BatterySlotTrait`. Port those
  together with the receiver. Main's receiver is 2,048 EU (64 packets at
  32 EU), so even a full receiver is not enough for one run: the battery
  slot must transfer while working. The charged creative variant would
  not by itself prove survival acquisition or recharging.
- **Basic Combustion Generator** (`gtceu:lv_combustion`) is a candidate for a
  fueled witness. Main's Diesel fuel consumes one mB for 15 ticks at
  32 EU/t, and the fluid is registered in 26.3. The generator, fuel
  execution, LV packet emitter/receiver and a real fueling path still need
  porting. The legacy Creative Energy emitter also requires a real packet
  capability and player configuration; it is not already present.
- **FE is not a substitute.** The N07 tank is an FE storage fixture, not
  an EU generator or converter. Pinned main's converter path is disabled
  by default. Direct FE, a hard-coded charge, or a test-only injection would
  not establish a native gameplay path.

## Execution acceptance criteria

With a real power route available, wire the existing BE into the logical
server tick and expose player or automation item access. For the bounded
item recipe, follow main `RecipeLogic`'s ordering and transitions:

1. Try the previous valid recipe when main would reuse it; otherwise visit
   supported candidates in committed manager order. Revalidate cached
   selection on datapack reload; decline unsupported I/O or behavior before
   mutation. At start check sized input, output space and initial tick I/O;
   consume ordinary inputs once and set progress to zero.
2. Debit the whole tick cost before advancing once. Insufficient power
   waits without charging or advancing; main's retry delay and waiting
   regression are distinct from explicit interruption. An interruption
   clears the job without output or refund of setup inputs.
3. Finish at the required progress, publishing the complete output once.
   Preserve it under backpressure rather than silently voiding it. A repeated
   cycle must pass a new start check. Persist inventory, EU and job state
   together so unload/reload cannot consume inputs or emit outputs twice.
   Specify what happens to in-flight work on a recipe reload.

Prove these with the placed registered machine, real recipe and real power
source, including denied starts, ordered selection, starvation, interruption,
backpressure and unload/reload. Fluid and multi-slot recipes, chance and
conditions, other tick capabilities, overclocking, UI and working sound,
general power networks and FE conversion are excluded from the first proof.
