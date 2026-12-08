package com.gregtechceu.gtceu.api.data.chemical.material.info;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/** The original flag graph, restricted to flags whose required properties are active on 26.3. */
public class MaterialFlags {

    private final Set<MaterialFlag> flags = new HashSet<>();

    public MaterialFlags addFlags(MaterialFlag... flags) {
        this.flags.addAll(Arrays.asList(flags));
        return this;
    }

    public void verify(Material material) {
        flags.addAll(flags.stream()
                .map(flag -> flag.verifyFlag(material))
                .flatMap(Collection::stream)
                .collect(Collectors.toSet()));
    }

    public boolean hasFlag(MaterialFlag flag) {
        return flags.contains(flag);
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        flags.forEach(flag -> text.append(flag).append('\n'));
        return text.toString();
    }

    public static final MaterialFlag DISABLE_MATERIAL_RECIPES = new MaterialFlag.Builder("disable_material_recipes")
            .build();

    @Deprecated
    public static final MaterialFlag NO_UNIFICATION = DISABLE_MATERIAL_RECIPES;

    public static final MaterialFlag DECOMPOSITION_BY_ELECTROLYZING = new MaterialFlag.Builder(
            "decomposition_by_electrolyzing").build();
    public static final MaterialFlag DECOMPOSITION_BY_CENTRIFUGING = new MaterialFlag.Builder(
            "decomposition_by_centrifuging").build();
    public static final MaterialFlag DISABLE_DECOMPOSITION = new MaterialFlag.Builder("disable_decomposition").build();
    public static final MaterialFlag EXPLOSIVE = new MaterialFlag.Builder("explosive").build();
    public static final MaterialFlag FLAMMABLE = new MaterialFlag.Builder("flammable").build();
    public static final MaterialFlag STICKY = new MaterialFlag.Builder("sticky").build();
    public static final MaterialFlag PHOSPHORESCENT = new MaterialFlag.Builder("phosphorescent").build();
    public static final MaterialFlag FIRE_RESISTANT = new MaterialFlag.Builder("fire_resistant").build();

    public static final MaterialFlag GENERATE_PLATE = new MaterialFlag.Builder("generate_plate")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_DENSE = new MaterialFlag.Builder("generate_dense")
            .requireFlags(GENERATE_PLATE).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_ROD = new MaterialFlag.Builder("generate_rod")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_BOLT_SCREW = new MaterialFlag.Builder("generate_bolt_screw")
            .requireFlags(GENERATE_ROD).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_FRAME = new MaterialFlag.Builder("generate_frame")
            .requireFlags(GENERATE_ROD).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_GEAR = new MaterialFlag.Builder("generate_gear")
            .requireFlags(GENERATE_PLATE, GENERATE_ROD).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag GENERATE_LONG_ROD = new MaterialFlag.Builder("generate_long_rod")
            .requireFlags(GENERATE_ROD).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag FORCE_GENERATE_BLOCK = new MaterialFlag.Builder("force_generate_block")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag EXCLUDE_BLOCK_CRAFTING_RECIPES = new MaterialFlag.Builder(
            "exclude_block_crafting_recipes").requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag EXCLUDE_PLATE_COMPRESSOR_RECIPE = new MaterialFlag.Builder(
            "exclude_plate_compressor_recipe").requireFlags(GENERATE_PLATE).requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag EXCLUDE_BLOCK_CRAFTING_BY_HAND_RECIPES = new MaterialFlag.Builder(
            "exclude_block_crafting_by_hand_recipes").requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag MORTAR_GRINDABLE = new MaterialFlag.Builder("mortar_grindable")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag NO_WORKING = new MaterialFlag.Builder("no_working")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag NO_SMASHING = new MaterialFlag.Builder("no_smashing")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag NO_SMELTING = new MaterialFlag.Builder("no_smelting")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag NO_ORE_SMELTING = new MaterialFlag.Builder("no_ore_smelting")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag BLAST_FURNACE_CALCITE_DOUBLE = new MaterialFlag.Builder("blast_furnace_calcite_double")
            .requireProps(PropertyKey.DUST).build();
    public static final MaterialFlag BLAST_FURNACE_CALCITE_TRIPLE = new MaterialFlag.Builder("blast_furnace_calcite_triple")
            .requireProps(PropertyKey.DUST).build();

    public static final MaterialFlag GENERATE_FOIL = new MaterialFlag.Builder("generate_foil")
            .requireFlags(GENERATE_PLATE).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_RING = new MaterialFlag.Builder("generate_ring")
            .requireFlags(GENERATE_ROD).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_SPRING = new MaterialFlag.Builder("generate_spring")
            .requireFlags(GENERATE_LONG_ROD).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_SPRING_SMALL = new MaterialFlag.Builder("generate_spring_small")
            .requireFlags(GENERATE_ROD).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_SMALL_GEAR = new MaterialFlag.Builder("generate_small_gear")
            .requireFlags(GENERATE_PLATE, GENERATE_ROD).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_FINE_WIRE = new MaterialFlag.Builder("generate_fine_wire")
            .requireFlags(GENERATE_FOIL).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_ROTOR = new MaterialFlag.Builder("generate_rotor")
            .requireFlags(GENERATE_BOLT_SCREW, GENERATE_RING, GENERATE_PLATE).requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag GENERATE_ROUND = new MaterialFlag.Builder("generate_round")
            .requireProps(PropertyKey.INGOT).build();
    public static final MaterialFlag IS_MAGNETIC = new MaterialFlag.Builder("is_magnetic")
            .requireProps(PropertyKey.INGOT).build();

    public static final MaterialFlag CRYSTALLIZABLE = new MaterialFlag.Builder("crystallizable")
            .requireProps(PropertyKey.GEM).build();
    public static final MaterialFlag GENERATE_LENS = new MaterialFlag.Builder("generate_lens")
            .requireFlags(GENERATE_PLATE).requireProps(PropertyKey.GEM).build();
}
