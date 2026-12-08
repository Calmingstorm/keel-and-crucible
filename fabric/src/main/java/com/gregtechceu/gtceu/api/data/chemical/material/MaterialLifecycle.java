package com.gregtechceu.gtceu.api.data.chemical.material;

import java.util.List;
import java.util.function.Consumer;

/** The registry is already bound when entering verification; no new declarations belong in the edit phase. */
public final class MaterialLifecycle {
    private MaterialLifecycle() {}

    public static void finalizeMaterials(List<Material> declarations, Consumer<List<Material>> postEdit) {
        var materials = List.copyOf(declarations);
        materials.forEach(Material::verifyProperties);
        materials.forEach(Material::verifyInitial);
        postEdit.accept(materials);
        materials.forEach(Material::verifyProperties);
        materials.forEach(Material::verifyFinal);
    }
}
