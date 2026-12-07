# F04 owned replacements

The two `TankDisplayPolicy` variants are the exact reviewed F04 fixture inputs.
Their SHA-256 digests are pinned in `../../profiles/`. The projector copies the
chosen variant into `fixtureJava/` only. These files are not Fabric mod sources
and do not implement live Jade integration. The F04 Java test collaborators
that the generated fixtures depend on remain in the F04 scratch project.
