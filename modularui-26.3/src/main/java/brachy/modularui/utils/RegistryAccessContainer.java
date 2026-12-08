package brachy.modularui.utils;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSources;
import net.neoforged.neoforge.common.conditions.ICondition;

import lombok.Getter;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NullMarked;

import java.util.Collection;
import java.util.Optional;
import java.util.stream.Stream;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@NullMarked
@Accessors(fluent = true)
public final class RegistryAccessContainer implements RegistryAccess.Frozen {

    public static final RegistryAccessContainer BUILTIN = new RegistryAccessContainer(
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));

    @Getter
    private static RegistryAccessContainer current = BUILTIN;
    private static ICondition.IContext tagContext = ICondition.IContext.TAGS_INVALID;

    @Getter
    private final RegistryAccess access;
    private DamageSources damageSources;

    public RegistryAccessContainer(RegistryAccess access) {
        this.access = access;
        this.damageSources = null;
    }

    @ApiStatus.Internal
    public static void update(RegistryAccess registries, @Nullable ICondition.IContext tagContext) {
        RegistryAccessContainer.current = new RegistryAccessContainer(registries);
        if (tagContext != null) {
            RegistryAccessContainer.tagContext = tagContext;
        }
    }

    public DamageSources damageSources() {
        if (damageSources == null) {
            damageSources = new DamageSources(access);
        }

        return damageSources;
    }

    // region tag context methods

    /**
     * @return the condition context of the last data reload. {@link ICondition.IContext} and
     *         {@link RegistryAccess} both declare {@code registries()} with different types since 26.1, so this class
     *         exposes the context instead of implementing it.
     */
    public static ICondition.IContext conditionContext() {
        return tagContext;
    }

    public <T> boolean isTagLoaded(TagKey<T> key) {
        return tagContext.isTagLoaded(key);
    }

    public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
        return tagContext.getTag(key);
    }

    // endregion

    // region registry access methods

    @Override
    public <E> Optional<Registry<E>> lookup(ResourceKey<? extends Registry<? extends E>> registryKey) {
        return access.lookup(registryKey);
    }

    @Override
    public Stream<RegistryEntry<?>> registries() {
        return access.registries();
    }

    @Override
    public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
        return access.listRegistryKeys();
    }

    // endregion
}
