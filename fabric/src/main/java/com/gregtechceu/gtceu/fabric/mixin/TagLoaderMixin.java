package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialFluids;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import com.gregtechceu.gtceu.fabric.tag.TagRemovalEntry;

import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.tag.v1.FabricTagFile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Mixin(TagLoader.class)
abstract class TagLoaderMixin<T> {

    @Shadow @Final private String directory;

    @Unique
    private static final Codec<List<TagEntry>> gtceu$REMOVALS = TagEntry.CODEC.listOf()
            .optionalFieldOf("remove", List.of()).codec();

    /** Native MixinHelpers.generateGTDynamicTags appends this after all pack definitions. */
    @Inject(method = "load", at = @At("RETURN"))
    private void gtceu$appendDynamicTags(ResourceManager resources,
            CallbackInfoReturnable<Map<ResourceLocation, List<TagLoader.EntryWithSource>>> callback) {
        if ("tags/item".equals(directory)) {
            GTMaterialItems.appendItemTags(callback.getReturnValue());
            GTMaterialBlocks.appendItemTags(callback.getReturnValue());
        }
        if ("tags/fluid".equals(directory)) GTMaterialFluids.appendFluidTags(callback.getReturnValue());
        if ("tags/block".equals(directory)) GTMaterialBlocks.appendBlockTags(callback.getReturnValue());
        if (!"tags/block".equals(directory) || ConfigHolder.INSTANCE.machines.requireGTToolsForBlocks) return;
        var tags = callback.getReturnValue();
        for (String tool : List.of("wrench", "wire_cutter")) {
            var fallback = FabricRegistryBootstrap.id("mineable/pickaxe_or_" + tool);
            // Do not create a required reference when the underlying content isn't in the pack stack.
            if (tags.containsKey(fallback)) {
                tags.computeIfAbsent(BlockTags.MINEABLE_WITH_PICKAXE.location(), ignored -> new ArrayList<>())
                        .add(new TagLoader.EntryWithSource(TagEntry.tag(fallback), "GTCEu Custom Tags"));
            }
        }
    }

    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/DataResult;getOrThrow()Ljava/lang/Object;"))
    private Object gtceu$appendPackRemovals(Object decoded, @Local JsonElement json) {
        TagFile file = (TagFile) decoded;
        // Parse before vanilla applies replace, so a malformed definition cannot clear older packs.
        List<TagEntry> removals = gtceu$REMOVALS.parse(JsonOps.INSTANCE, json).getOrThrow();
        List<TagEntry> fabricRemovals = ((FabricTagFile) (Object) file).remove();
        if (removals.isEmpty() && fabricRemovals.isEmpty()) return file;

        List<TagEntry> entries = new ArrayList<>(file.entries());
        for (TagEntry entry : removals) entries.add(((TagRemovalEntry) (Object) entry).gtceu$asRemoval());
        for (TagEntry entry : fabricRemovals) entries.add(((TagRemovalEntry) (Object) entry).gtceu$asRemoval());

        // Keep Fabric's decoded entries too, but do not send them through its second, pack-ID-based
        // merge. Inlining both kinds here ties them to the actual definition, including replace.
        return new TagFile(entries, file.replace());
    }

    @WrapMethod(method = "build(Lnet/minecraft/tags/TagEntry$Lookup;Ljava/util/List;)Lcom/mojang/datafixers/util/Either;")
    private Either<Collection<TagLoader.EntryWithSource>, Collection<T>> gtceu$applyRemovals(
            TagEntry.Lookup<T> lookup, List<TagLoader.EntryWithSource> entries,
            Operation<Either<Collection<TagLoader.EntryWithSource>, Collection<T>>> original) {
        if (entries.stream().noneMatch(TagLoaderMixin::gtceu$isRemoval)) return original.call(lookup, entries);

        // The vanilla dependency sorter still sees optional nested removals and builds their
        // referenced tags before this method. Resolve all entries in pack-stack order.
        var values = new LinkedHashSet<T>();
        var missing = new ArrayList<TagLoader.EntryWithSource>();
        for (var entry : entries) {
            if (!entry.entry().build(lookup, gtceu$isRemoval(entry) ? values::remove : values::add)) missing.add(entry);
        }
        return missing.isEmpty() ? Either.right(List.copyOf(values)) : Either.left(missing);
    }

    @Unique
    private static boolean gtceu$isRemoval(TagLoader.EntryWithSource entry) {
        return ((TagRemovalEntry) (Object) entry.entry()).gtceu$isRemoval();
    }
}
