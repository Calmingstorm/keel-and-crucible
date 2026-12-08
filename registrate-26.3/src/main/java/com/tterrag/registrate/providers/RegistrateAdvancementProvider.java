package com.tterrag.registrate.providers;

import com.tterrag.registrate.AbstractRegistrate;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class RegistrateAdvancementProvider implements Consumer<AdvancementHolder> {

    private final AbstractRegistrate<?> owner;
    private final BootstrapContext<Advancement> output;

    private RegistrateAdvancementProvider(AbstractRegistrate<?> owner, BootstrapContext<Advancement> output) {
        this.owner = owner;
        this.output = output;
    }

    public static SingleRegistryBootstrap<Advancement> bootstrap(AbstractRegistrate<?> owner) {
        return output -> owner.genData(ProviderType.ADVANCEMENT, new RegistrateAdvancementProvider(owner, output));
    }

    public <T> Holder<T> resolve(ResourceKey<T> key) {
        return output.lookup(key.registryKey()).getOrThrow(key);
    }

    public MutableComponent title(String category, String name, String title) {
        return owner.addLang("advancements", Identifier.fromNamespaceAndPath(category, name), "title", title);
    }

    public MutableComponent desc(String category, String name, String desc) {
        return owner.addLang("advancements", Identifier.fromNamespaceAndPath(category, name), "description", desc);
    }

    @Override
    public void accept(@Nullable AdvancementHolder holder) {
        withConditions(holder, List.of());
    }

    public void withConditions(@Nullable AdvancementHolder holder, List<ICondition> conditions) {
        Objects.requireNonNull(holder, "Cannot accept a null advancement");
        output.register(ResourceKey.create(Registries.ADVANCEMENT, holder.id()), holder.value(), conditions.toArray(ICondition[]::new));
    }

    public String getName() {
        return "Advancements";
    }
}
