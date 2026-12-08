package com.tterrag.registrate.providers.generators;

import com.tterrag.registrate.AbstractRegistrate;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.Set;

/** Register with the datagen registry gatherer, not the pack's DataProvider list. */
public class RegistrateRecipeRunner implements MultiRegistryBootstrap {

	final AbstractRegistrate<?> owner;

	private final ThreadLocal<RegistrateRecipeProvider> provider = new ThreadLocal<>();

	public RegistrateRecipeRunner(AbstractRegistrate<?> owner) {
		this.owner = owner;
	}

	@Override
	public Set<ResourceKey<? extends Registry<?>>> requestedRegistries() {
		return Set.of(Registries.RECIPE, Registries.ADVANCEMENT);
	}

	@Override
	public void run(BootstrapGetter registries) {
		var current = new RegistrateRecipeProvider(this, registries.get(Registries.RECIPE), registries.get(Registries.ADVANCEMENT));
		provider.set(current);
		try {
			current.buildRecipes();
		} finally {
			provider.remove();
		}
	}

	/** Only available on the thread currently running this bootstrap's callbacks. */
	public RegistrateRecipeProvider getRecipeProvider() {
		var current = provider.get();
		if (current == null) throw new IllegalStateException("Recipe Provider is not available now");
		return current;
	}

}
