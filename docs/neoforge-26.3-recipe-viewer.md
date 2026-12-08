# NeoForge 26.3 recipe viewer snapshot (N16)

This first slice targets NeoForge `26.3.0.119`. The server registers a
listener for `OnDatapackSyncEvent` and calls `sendRecipes` for the already
registered Compressor and Extractor types. NeoForge calls that event for a
joining player and after a successful reload, and selects recipes from the
committed manager. Its existing play payload uses `RecipeHolder.STREAM_CODEC`;
K&C defines no additional packet. A datapack can supply recipes of these types
under any namespace. Recipes of other types are not requested by K&C.

`ClientGTRecipeViewer` is a `Dist.CLIENT` subscriber with no common/server
references to it. It publishes `current()` from `RecipesReceivedEvent` before
normal-priority listeners run, replaces the entire snapshot even when the sync
is empty, and clears it on client logout. Consumers should reacquire `current()`
after a recipe sync rather than retain old entries across connections. The
snapshot uses native holder IDs; it never binds GT recipe IDs or writes server
indexes. Entries are sorted by type ID and then recipe ID and contain display
category, duration, item/fluid slot displays and quantities, raw slot chances,
and EU/t totals (voltage and amperage). They are display data, not a re-creation
of matching logic, conditions, or machine execution. Resolve slot displays with
the current level's `SlotDisplayContext` and the item or fluid content factory.

Recipe property sets are the vanilla mechanism for slot eligibility, not for
carrying these recipe records. This slice registers no property sets, recipe
book entries, UI, or external viewer plugins.

## Witnesses

```sh
bash tools/locked-gradle-263.sh --offline build verifyGameTests -PgameTestId=kc263test:recipe_viewer_sync
```

The no-player dedicated GameTest observes the real reload event, round-trips
NeoForge's own recipe payload in a buffer, and applies the same projection as
the client. It checks the two canonical recipes, omission of shaped crafting,
an addon ID of a scoped type, recipe removal/restoration, and that a failed
reload does not fire a sync. This is not a network or client test.

`runRecipeViewerClient` is an opt-in test-mod launch, not part of the release
JAR. Run it with the same locked Gradle wrapper in an isolated Xvfb session with
no egress, offline dev credentials, and pre-cached Minecraft assets. In
`build/run/recipeViewerClient/options.txt`, set `onboardAccessibility:false`,
`tutorialStep:none`, and `fullscreen:false`. If the NeoForge early window fails
to create a GLX visual in Xvfb, set `earlyWindowControl = false` in that run's
`config/fml.toml`; the game renderer can then fall back to Vulkan. The probe
opens a disposable flat singleplayer world, waits for the real integrated server's
in-memory connection to publish the snapshot, masks the Extractor recipe on
reload, checks logout cleanup, and opens a second integrated world to check a
fresh snapshot without the mask.
It never publishes to LAN or connects to a dedicated server. Use a bounded
timeout and require the `N16 client second join` marker; a boot or a Gradle exit
without that marker is not a pass. Remote authenticated multiplayer, vanilla
clients, and external viewer integration are not covered.
