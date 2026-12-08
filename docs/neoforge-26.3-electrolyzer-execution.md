# N15 LV Electrolyzer execution gate

**Decision: recipe and bounded battery supply admitted; recipe execution is
separate.** PR #60's `33dcfe1af` registers the LV Electrolyzer definition,
block, item and block entity. PR #56's lookup gives it candidates from the
native manager. The existing block entity now ticks the battery slot and
holds recipe EU, but it does not consume ingredients or publish outputs.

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

- **Small Sodium Battery** (`gtceu:lv_sodium_battery`) is the bounded native
  EU source. Like pinned main, it is non-stackable, holds up to 80,000 EU at
  LV and has empty and full variants in the Items creative tab. Charge is
  carried by the stack using `gtceu:energy_content`. Nothing charges a newly
  placed machine or a default item.
- Use the battery on the real LV Electrolyzer to install it. Sneak-use with
  both hands empty to take it back. This moves the actual stack, even in
  creative; breaking the machine also drops the installed stack. The server
  transfers at most 32 EU from it each tick while the buffer is at or below
  main's 33% discharge threshold. Battery and buffer persist with the block
  entity. The LV buffer is 2,048 EU (64 x 32 EU), so the recipe must draw
  from it while the slot is replenishing it. The slot is draw-only; this
  port provides no survival acquisition, external EU routing, FE bridge,
  battery recharging or general electric-item capability.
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

`verifyGameTests -PgameTestId=kc263test:sodium_battery` uses the actual
charged creative variant and the placed machine. It checks item and block
entity serialization, player insertion/ejection and a charged drop on break.
The normal server ticker supplies the buffer while the test debits all 96
ticks at the registered recipe's rate and checks conservation. The test
stands in for recipe demand only; it does not execute the recipe.

## Execution acceptance criteria

Use the existing BE's server-side, all-or-nothing `consumeEu` debit for the
work tick, and add separate ingredient/result storage and access. Do not
use the battery slot as a recipe inventory. For the bounded item recipe,
follow main `RecipeLogic`'s ordering and transitions:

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
