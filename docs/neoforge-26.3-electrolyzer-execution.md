# N15: Battery-fed LV Electrolyzer preview

The placed `gtceu:lv_electrolyzer` on NeoForge 26.3 now executes the native
`gtceu:electrolyzer/bone_meal_electrolysis` datapack recipe. It takes three bone
meal and yields one Calcium Dust. Each productive tick costs 26 EU, for 96
ticks and 2,496 EU on an uninterrupted run. The block entity reads the recipe
from the committed GT recipe snapshot; none of those quantities are encoded in
the ticker.

## How to use it

- Install a charged Small Sodium Battery (`gtceu:lv_sodium_battery`) by using
  it on the block. Sneak-use with both hands empty to take it back. The charged
  variant is in the Items creative tab. An empty battery or freshly placed
  machine does not generate power. The battery feeds a persistent 2,048 EU
  buffer, up to 32 EU per tick when the buffer starts at or below 33%.
- Feed bone meal in with a hopper and take Calcium Dust out with another. The
  native NeoForge item capability exposes one insert-only ingredient slot and
  one extract-only result slot on every side. The battery is separate. To
  recover unprocessed inputs without a UI, break the block. Breaking drops the
  remaining input, output and battery, and does not refund setup ingredients
  or preserve EU in the block item.

Only one sized ordinary item input, one guaranteed concrete item result, and
one guaranteed 1 A LV tick-input EU entry are supported. Unsupported recipes are
skipped before mutation. The original machine definition still describes the
main catalog's slot and tank counts; it does not imply that this preview exposes
those inventories. Fluid and multi-slot execution, recipe conditions, chances,
overclocking, parallelism, UIs, working sound, external GT EU routing, FE and
survival battery charging are out of scope.

## Main reference and preview boundaries

Pinned main: `35b1af9b5a93baf8b7f2beecd681721cafab24d0`.

- `SeparationRecipes.java:345–348` defines the bone meal recipe;
  `GTMachines.java:279` registers the Electrolyzer family via
  `SimpleMachineBuilder`. Water electrolysis needs the unported Oxygen form and
  fluid execution.
- `RecipeLogic.java` (`findAndHandleRecipe`, `checkRecipe`, `setupRecipe`,
  `serverTick`, `handleRecipeWorking`, `onRecipeFinish`, `interruptRecipe`)
  drives the ordering here: prefer the previous eligible recipe from the
  current generation, otherwise search committed holders in manager order.
  Start checks input, output room and one tick of EU. Setup consumes the
  ingredient once at progress zero; it doesn't debit EU. Later ticks advance
  only after paying the full rate. Completion may set up the same recipe on
  its final tick, but never pays for the next cycle on that tick.
- A failed power attempt leaves EU untouched, sets WAITING and regresses
  positive progress to one, as main's default `MachineDefinition` specifies.
  It skips 60 ticks before retrying, then 120, up to 300. Main only
  auto-suspends a multiblock for that failure. Re-earned progress costs EU again.
  Explicit interruption or breaking unfinished work yields no result or refund.
- The effective work plan, progress, retry counters, item slots, battery and
  buffer are saved in the same block entity. The running plan is not changed by
  datapack reload, even if its holder changes or disappears. New starts use the
  new generation; the previous-holder preference is not carried across a
  generation change or BE reconstruction. Unlike main, the retry countdown
  survives reconstruction as well. This preview does not load main's
  `MetaMachine` save format or port its trait tick subscriptions.
- Main checks ordinary output room at setup but calls its output handler once
  at completion without retaining a failed insertion. The preview deliberately
  retains a fully paid result if it cannot fit, as required by the N15 execution
  gate. It publishes the whole result when room returns without another debit,
  or drops it once if the block breaks first. Nothing can insert into the result
  slot in normal play; the regression test stages late obstruction during BE
  rehydration.
- Main's `NotifiableEnergyContainer` and `ElectricItem` provide the basis for
  the LV battery rules. The preview charges the buffer before each recipe tick;
  it does not claim main's external packet and amperage behavior.

The separate `electrolyzer` and `sodium_battery` GameTests still verify native
recipe/definition lookup and battery transfer in isolation. The
`electrolyzer_execution*` tests exercise execution through the placed machine.
