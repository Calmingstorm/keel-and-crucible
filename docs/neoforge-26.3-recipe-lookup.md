# NeoForge 26.3: first server GT recipe lookup (N15)

Use `GTRecipeSnapshot.current(server)` and query its `lookup()` on the server.
The typed lookup and by-ID view are built together from the committed recipe
manager on startup and after a global datapack reload. They keep the actual
manager holders, native GT parent type identity, and native recipe registry
registration order. The lookup is per generation, not a mutable catalog on
the registered type singleton. This does not follow NeoForge's separate
priorities for vanilla matching.

`matchingItemInput` is an ordered candidate search for recipes whose ordinary
input is a single sized item ingredient. It delegates item, tag, component and
count matching to the native ingredient. It does not assume a matching item
makes a recipe runnable. Duration, per-tick I/O, conditions and outputs stay
on the original GT recipe. The first two witnesses are the real Compressor
recipe (four sand, 300 ticks, 2 EU/t) and Extractor recipe (one snowball,
250 mB water output, 32 ticks, 4 EU/t).

This slice does not port main's full `RecipeDB`, multi-slot or machine trait
matching, child/proxy generation, recipe start/finish/interruption, inventory
or energy transactions, or multiblock input separation and overclocking.

Run the dedicated server witness offline with Java 25:

```sh
bash tools/locked-gradle-263.sh --offline verifyGameTests -PgameTestId=kc263test:recipe_lookup
```

The test checks native holder identity, ordering, quantities and type isolation
at boot. A disposable datapack overrides the Compressor recipe and introduces an
earlier same-input candidate, then removes both entries on a second reload. The
test checks ordered lookup and native values in each generation, plus retention
of the original snapshot. No test pack is needed by the production lookup.
