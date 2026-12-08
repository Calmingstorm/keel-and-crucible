package com.gregtechceu.gtceu.fabric.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.TagKey;

import com.mojang.datafixers.util.Either;

import java.util.List;
import java.util.Optional;

/** A live union for a composite codec that serializes the original holder sets separately. */
public final class UnionHolderSet<T> extends HolderSet.ListBacked<T> {

    private final List<HolderSet<T>> components;

    public UnionHolderSet(List<HolderSet<T>> components) {
        this.components = List.copyOf(components);
    }

    @Override
    protected List<Holder<T>> contents() {
        return components.stream().flatMap(HolderSet::stream).distinct().toList();
    }

    @Override
    public boolean contains(Holder<T> holder) {
        return components.stream().anyMatch(component -> component.contains(holder));
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
        return components.stream().allMatch(component -> component.canSerializeIn(owner));
    }

    @Override
    public Either<TagKey<T>, List<Holder<T>>> unwrap() {
        return Either.right(contents());
    }

    @Override
    public Optional<TagKey<T>> unwrapKey() {
        return Optional.empty();
    }
}
