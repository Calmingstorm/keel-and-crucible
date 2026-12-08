# K13: ModularUI Modern on NeoForge 26.3

This is a standalone compatibility spike next to (not in) the Keel & Crucible 1.21.1 build. It compiles the pinned brachy library from source and builds a separate disposable probe. It is not a publishable dependency or a port of K&C's full widget surface. See [source and license notice](SOURCE-NOTICE.md).

```sh
bash locked-gradle.sh --console=plain build probeJar createClientLaunchScript
python3 verify-artifacts.py build/libs/kc-k13-modularui-3.3.1-kc-n01.1.jar \
                            build/libs/kc13-probe-3.3.1-kc-n01.1.jar
```

The wrapper pins Gradle 9.9.1 by SHA-256; the project uses JDK 25, ModDevGradle 2.0.149 and NeoForge 26.3.0.119. `build` includes the inherited codec and color unit tests on ModDevGradle's FML test launcher. Artifacts have separate `modularui` and `kc13probe` mod IDs. EvalEx 3.6.0 is nested once in the library. No YAMC or optional integrations are packaged.

`/kc13panel` is a gamemaster command present only when the probe mod is installed. It opens a real server-created ModularUI panel. The panel uses the shipped ModularUI background, a scroll window with a partially clipped diamond and a hidden second line, and an unclipped label and emerald below it. Scrolling should reveal the bottom of the diamond and then the second line without changing the footer.

`/kc13sync` opens the N05 transfer probe: take 12 cobblestone from the first slot, left-drag the stack across the two empty slots, and verify six in each. The tank is server-seeded at 2,000 mB. `Fill tank` sends a server-only synchronized action; a held empty bucket then takes 1,000 mB in Survival. The viewport and the item and fluid tooltips exercise separate extraction paths at multiple GUI scales. See [runtime harness](tools/README.md).

The test-only `/kc13session mark` records an open menu's ID. Close the screen and open `/kc13sync` again (or reconnect and open it again on the same disposable server). With the new menu open, `/kc13session check` sends the recorded and current IDs through production dispatch on the server thread. `python3 tools/verify-session-log.py <server.log>` verifies that only the current ID ran the action. This fixture tests the decoded dispatch boundary, not replay over the network. The library itself contains neither command nor test controller.
