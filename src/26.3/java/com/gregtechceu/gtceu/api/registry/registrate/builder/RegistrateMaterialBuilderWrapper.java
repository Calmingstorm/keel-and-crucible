package com.gregtechceu.gtceu.api.registry.registrate.builder;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.tterrag.registrate.builders.AbstractBuilder;
import com.tterrag.registrate.builders.BuilderCallback;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

public class RegistrateMaterialBuilderWrapper extends
        AbstractBuilder<Material, Material, GTRegistrate, RegistrateMaterialBuilderWrapper> {

    private final UnaryOperator<MaterialBuilder> materialBuilderCallback;

    public RegistrateMaterialBuilderWrapper(GTRegistrate owner, String name, BuilderCallback callback,
                                            UnaryOperator<MaterialBuilder> materialBuilderCallback) {
        super(owner, owner, name, callback, GTRegistries.Keys.MATERIAL);
        this.materialBuilderCallback = materialBuilderCallback;
        lang(Material::getUnlocalizedName, Arrays.stream(name.toLowerCase(Locale.ROOT).split("_"))
                .map(StringUtils::capitalize).collect(Collectors.joining(" ")));
    }

    @Override
    public GTRegistrate getOwner() {
        return (GTRegistrate) super.getOwner();
    }

    @Override
    protected MaterialRegistryEntry createEntryWrapper(DeferredHolder<Material, Material> delegate) {
        return new MaterialRegistryEntry(getOwner(), delegate);
    }

    @Override
    public MaterialRegistryEntry register() {
        return (MaterialRegistryEntry) super.register();
    }

    @Override
    protected Material createEntry() {
        return materialBuilderCallback.apply(new MaterialBuilder(getOwner().makeResourceLocation(getName()), this))
                .createMaterial();
    }
}
