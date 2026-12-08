package com.tterrag.registrate.providers.loot;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.nullness.NonNullConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import org.apache.commons.lang3.function.TriFunction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class RegistrateLootTableProvider implements SingleRegistryBootstrap<LootTable> {

    public interface LootType<T extends RegistrateLootTables> {

        LootType<RegistrateBlockLootTables> BLOCK = register("block", LootContextParamSets.BLOCK, RegistrateBlockLootTables::new);
        LootType<RegistrateEntityLootTables> ENTITY = register("entity", LootContextParamSets.ENTITY, RegistrateEntityLootTables::new);

        T getLootCreator(LootTableSubProvider.Context output, AbstractRegistrate<?> parent, Consumer<T> callback);

        ContextKeySet getLootSet();

        static <T extends RegistrateLootTables> LootType<T> register(String name, ContextKeySet set, TriFunction<LootTableSubProvider.Context, AbstractRegistrate<?>, Consumer<T>, T> factory) {
            LootType<T> type = new LootType<>() {
                @Override
                public T getLootCreator(LootTableSubProvider.Context output, AbstractRegistrate<?> parent, Consumer<T> callback) {
                    return factory.apply(output, parent, callback);
                }

                @Override
                public ContextKeySet getLootSet() {
                    return set;
                }
            };
            synchronized (LOOT_TYPES) {
                LOOT_TYPES.put(name, type);
            }
            return type;
        }
    }

    private static final Map<String, LootType<?>> LOOT_TYPES = new LinkedHashMap<>();

    private final AbstractRegistrate<?> parent;

    private Multimap<LootType<?>, Consumer<RegistrateLootTables>> specialLootActions = LinkedHashMultimap.create();
    private Multimap<ContextKeySet, Consumer<BiConsumer<ResourceKey<LootTable>, LootTable.Builder>>> lootActions = LinkedHashMultimap.create();
    @Nullable
    private BootstrapContext<LootTable> context;

    public RegistrateLootTableProvider(AbstractRegistrate<?> parent) {
        this.parent = parent;
    }

    /** Returns the context for the current loot bootstrap. */
    public synchronized BootstrapContext<LootTable> getContext() {
        if (context == null) {
            throw new IllegalStateException("Loot lookups are only available during bootstrap");
        }
        return context;
    }

    public <T> Holder<T> resolve(ResourceKey<T> key) {
        return getContext().lookup(key.registryKey()).getOrThrow(key);
    }

    @SuppressWarnings("unchecked")
    public synchronized <T extends RegistrateLootTables> void addLootAction(LootType<T> type, NonNullConsumer<T> action) {
        this.specialLootActions.put(type, (Consumer<RegistrateLootTables>) action);
    }

    public synchronized void addLootAction(ContextKeySet set, Consumer<BiConsumer<ResourceKey<LootTable>, LootTable.Builder>> action) {
        this.lootActions.put(set, action);
    }

    private LootTableProvider.SubProviderEntry subProvider(LootType<?> type) {
        return new LootTableProvider.SubProviderEntry(
            output -> type.getLootCreator(output, parent, creator -> specialLootActions.get(type).forEach(action -> action.accept(creator))),
            type.getLootSet());
    }

    @Override
    public synchronized void run(BootstrapContext<LootTable> context) {
        if (this.context != null) {
            throw new IllegalStateException("Loot bootstrap is already running");
        }

        // NeoForge can reuse this bootstrap for global and per-mod registry builds.
        // Keep actions configured before bootstrap without accumulating actions from genData on subsequent runs.
        var configuredSpecialActions = specialLootActions;
        var configuredActions = lootActions;
        specialLootActions = LinkedHashMultimap.create(configuredSpecialActions);
        lootActions = LinkedHashMultimap.create(configuredActions);
        this.context = context;
        try {
            parent.genData(ProviderType.LOOT, this);
            List<LootTableProvider.SubProviderEntry> entries = new ArrayList<>();
            // Initialize and include the built-ins even when there were no typed callbacks.
            entries.add(subProvider(LootType.BLOCK));
            entries.add(subProvider(LootType.ENTITY));
            List<LootType<?>> registeredTypes;
            synchronized (LOOT_TYPES) {
                registeredTypes = List.copyOf(LOOT_TYPES.values());
            }
            registeredTypes.stream().filter(type -> type != LootType.BLOCK && type != LootType.ENTITY)
                .forEach(type -> entries.add(subProvider(type)));
            lootActions.asMap().forEach((set, actions) -> entries.add(new LootTableProvider.SubProviderEntry(
                output -> () -> actions.forEach(action -> action.accept(output::accept)), set)));
            new LootTableProvider(Set.of(), entries).run(context);
        } finally {
            this.context = null;
            specialLootActions = configuredSpecialActions;
            lootActions = configuredActions;
        }
    }
}
