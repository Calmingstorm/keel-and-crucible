package com.tterrag.registrate.providers;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

import org.jspecify.annotations.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DataProviderInitializer {

	private final List<java.util.function.Consumer<GatherDataRegistryEntriesEvent>> datapackBootstraps = new ArrayList<>();

	private final Map<ProviderType<?>, ProviderType<? extends RegistrateLookupFillerProvider>> providerDependencies = new ConcurrentHashMap<>();

	public DataProviderInitializer() {
		addDependency(ProviderType.ITEM_TAGS, ProviderType.BLOCK_TAGS);
	}

	public void gatherRegistries(GatherDataRegistryEntriesEvent event) {
		datapackBootstraps.forEach(bootstrap -> bootstrap.accept(event));
	}

	protected List<Sorted> getSortedProviders(boolean client) {
		List<Sorted> ans = new ArrayList<>();
		Set<ProviderType<?>> added = new HashSet<>();
		List<Map.Entry<String, ProviderType<?>>> remain = new ArrayList<>(RegistrateDataProvider.TYPES.entrySet());
		remain.removeIf(e -> RegistrateDataProvider.CLIENT_TYPES.contains(e.getValue()) != client);
		while (!remain.isEmpty()) {
			if (!remain.removeIf(e -> {
				ProviderType<?> type = e.getValue();
				var parent = providerDependencies.get(type);
				if (parent == null || added.contains(parent)) {
					ans.add(new Sorted(e.getKey(), type, parent));
					added.add(type);
					return true;
				}
				return false;
			})) throw new IllegalStateException("Looping dependency detected: " + remain);
		}
		return ans;
	}

	public <T> void add(ResourceKey<? extends Registry<T>> registry, SingleRegistryBootstrap<T> provider) {
		datapackBootstraps.add(event -> event.add(registry, provider));
	}

	public void add(MultiRegistryBootstrap provider) {
		datapackBootstraps.add(event -> event.add(provider));
	}

	public void addDependency(ProviderType<?> dependent, ProviderType<? extends RegistrateLookupFillerProvider> parent) {
		var old = providerDependencies.put(dependent, parent);
		if (old != null) throw new IllegalStateException("Providers can have only 1 prerequisite");
	}

	public record Sorted(
			String id, ProviderType<?> type,
			@Nullable ProviderType<? extends RegistrateLookupFillerProvider> parent
	) {
	}

}
