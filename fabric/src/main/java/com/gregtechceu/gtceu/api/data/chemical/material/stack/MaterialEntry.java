package com.gregtechceu.gtceu.api.data.chemical.material.stack;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;

import java.util.Objects;

public record MaterialEntry(TagPrefix tagPrefix, Material material) {
    public MaterialEntry {
        Objects.requireNonNull(tagPrefix);
        Objects.requireNonNull(material);
    }

    public long getMaterialAmount() {
        return tagPrefix.getMaterialAmount(material);
    }
}
