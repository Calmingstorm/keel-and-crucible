# 26.3 native solid material catalog

This N10b tranche starts at local Bismuth storage `c71874c1c` and integrates
the approved LV Electrolyzer `135d20d3e` before adding new content. The source
and registry comparison is pinned to `main` `35b1af9b5a93baf8b7f2beecd681721cafab24d0`.
No Electrolyzer execution, battery slot, or recipe changes are part of the
catalog tranche.

## Catalog closure

| Complete pinned declaration | Native forms beyond the usual three dusts and storage block |
| --- | --- |
| Antimony | Ingot, nugget, 904 K liquid family |
| Indium | Ingot, nugget, 430 K liquid family |
| Gallium | Ingot, nugget, plate, double plate, foil, 303 K liquid family |
| Tantalum | Ingot, nugget, plate, double plate, foil, fine wire, 3290 K liquid family |
| Zinc | Ingot, nugget, plate, double plate, foil, fine wire, ring, rod, 693 K liquid family |
| Indium Gallium Phosphide | Ingot, nugget, plate, double plate, 350 K liquid family; resolves Indium, Gallium and existing Phosphorus in order |
| Coke | Gem, flawless and exquisite gems, chipped and flawed gems in dev; resolves existing Carbon and keeps the 3,200-tick fuel value per material unit |

The individual builder statements match the pin, including flags, colors,
temperatures and component amounts. `STD_METAL` is the pinned plate flag
group. Flag verification pulls in dependencies, including the rod that Zinc
requires for its ring. Registering the nugget prefix also completes Bismuth's
solid forms. Every new liquid has a source, flowing variant, fluid type and
bucket, but no fluid block. `material_forms` verifies those identities and
temperatures. Solid forms use native prefix generation, material-specific and
parent tags, pinned art and tint layers, harvest tiers, and storage self-drop
loot. Coke's cooking fuel duration scales with the prefix amount, including
28,800 ticks per block and integer truncation for tiny dusts.

`main` forces chipped/flawed gem generation in ModDev even though its
production configuration defaults to off. The port preserves these two
defaults; a user-facing configuration override is not part of this tranche.
The dev-generated common tags use optional entries for these two forms so
the packaged default can load them without dangling required references.

## Live registry comparison

Counts are for `gtceu` IDs, sampled by the native 26.3 `material_catalog`
GameTest and compared with K25's pinned `main` ModDev cold snapshot. Fluids
count both source and flowing variants, not just fluid types.

| Registry | Bismuth base | With approved LV Electrolyzer | With this catalog tranche | Pinned `main` |
| --- | ---: | ---: | ---: | ---: |
| Blocks | 9 | 10 | 17 | 4,362 |
| Items | 185 | 186 | 253 | 9,332 |
| Fluids | 266 | 266 | 278 | 776 |
| Materials | 189 | 189 | 196 | 657 |
| Data component types | 2 | 2 | 2 | 52 |
| Creative tabs | 1 | 2 | 2 | 8 |

The catalog adds seven blocks, seven matching block items, six buckets and
54 generated item forms in ModDev. The 139 live fluid types cover 39 gases
and 100 liquids.

## Deliberate exclusions

- Energy batteries, Creosote, heavy_oil/oil, treated wood, and Bio Hazard
  Sign are separately owned slices; none is pulled in. Coke is the solid
  material, not the Coke Oven machine or its Creosote-producing recipes.
- Lead and Tin require ore, byproducts and other property families; Lead also
  needs hazards, pipes and cables, and Tin needs plasma. Battery Alloy and
  Soldering Alloy depend on those declarations. Gallium Arsenide requires
  Arsenic's hazard-bearing declaration; Nickel Zinc Ferrite needs Nickel,
  Iron and Oxygen. No declaration is shortened to force these rows in.
- Darmstadtium needs the extended metal family (long rod, bolt, screw,
  rotor, dense plate, and small gear); radioactive metals with hazard
  properties need their full hazard behavior. Vanilla-backed gems such as
  Charcoal and Nether Star need the material ignore/unification hooks and
  vanilla tag mappings. Dust-only downstream declarations such as Indium
  Phosphide are not needed to close these solid families.
- Generated processing and compression recipes, the full unification and
  recycling consumers, and Material Items/Blocks/Fluids tabs are not ported
  here. In particular, the pinned icons require Aluminium's ingot,
  Gold's vanilla-block unification, and the Fluid Cell respectively. No
  substitute icon, made-up catalog row, or empty tab was registered.
