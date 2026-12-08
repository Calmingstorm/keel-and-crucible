# ModularUI Modern: K&C NeoForge 26.3 port

This is corresponding source for K&C's experimental NeoForge 26.3 build of brachy's ModularUI Modern, not the legacy library and not a release. Keep the library separate and replaceable. The supplied LGPL v3 license is in `LICENSE`. Keep original authorship and notices.

- Official upstream: <https://github.com/GregTechCEu/ModularUI-Modern>; 1.21.1 ancestor `7ea7292ffca915bb2f52a39fb0d3f71bb6ab10be`.
- Source base: <https://github.com/ajtn123/ModularUI-Modern/tree/2a5faed58bbafa05bfe129c3e8847191dad511ed> (the 26.1.2 port, not a published 26.3 artifact). Both carry the same LGPL v3 license file.
- K&C changes, 2026-12-07 to 2026-12-08: NeoForge 26.3 build and port, then moved from the K13 spike into the K&C multi-project build. The build excludes upstream demo entry points and optional viewer, Curios and Sodium integrations. Compare against the pinned source base above for the port delta.
- Corresponding source: `modularui-26.3/` in the [K&C repository](https://github.com/Calmingstorm/keel-and-crucible), in the exact revision the binary was built from. Build the standalone JAR with `./gradlew :modularui-26.3:jar :modularui-26.3:sourcesJar` on Java 25. K&C does not shade this library; use a compatible standalone JAR in NeoForge's `mods/` directory.
- Third-party runtime: EvalEx 3.6.0 (Apache-2.0), nested once in the library JAR. Its upstream source is at <https://github.com/ezylang/EvalEx/tree/3.6.0>. No optional integration or test controller is nested.

No source or work product was contributed upstream.
