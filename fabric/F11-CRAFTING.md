# Fabric 1.21.1 custom crafting

The Fabric base already registers `gtceu:crafting_shaped_strict`,
`gtceu:crafting_shaped_energy_transfer`, and `gtceu:crafting_shaped_fluid_container`.
The four native custom **item** ingredients are now available through Fabric's
`CustomIngredientSerializer`: `gtceu:circuit`, `gtceu:int_provider`,
`gtceu:fluid_container`, and `gtceu:components`. Fabric packs use `fabric:type`
instead of the NeoForge ingredient dispatch key `type`, for example:

```json
{"fabric:type":"gtceu:circuit","configuration":32}
```

The circuit must be a real `gtceu:programmed_circuit` with the specified
`gtceu:circuit_config` (0 through 32 inclusive; the absent component means 0).
Other item components do not affect this predicate. Where recipe content uses
`SizedItemIngredient`, its separate `count` still applies. The circuit item
uses the native model assets and inventory selector. Insertion into native
machine ghost circuit slots and the native LV-circuit conversion recipe still
need their machine and material dependencies.

The two native special crafting serializers not registered by this slice are:

* `gtceu:crafting_facade_cover` (`gtceu:crafting/facade_cover`): the iron plate
  prefix/items and tag, the facade item with a real placement path, and its
  block-state component are not yet present. The existing client model is not
  a cover implementation.
* `gtceu:crafting_tool_head_replace` (`gtceu:crafting/replace_tool_head`): requires
  real electric GT tools, material tool heads, and the tier/material tool factory
  to return the new tool with the old energy state. The electric-item lookup alone
  is not enough.

The dedicated crafting GameTests use a test-only datapack to check that Fabric
resource conditions admit only the true recipe on initial load and reload.
They exercise the circuit and exact component match together in a strict
shaped recipe. This is distinct from the GT machine condition registry.
