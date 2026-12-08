package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.tag.TagRemovalEntry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TagEntry.class)
abstract class TagEntryMixin implements TagRemovalEntry {

    @Shadow
    @Final
    private ResourceLocation id;
    @Shadow
    @Final
    private boolean tag;

    @Unique
    private boolean gtceu$removal;

    @Override
    public TagEntry gtceu$asRemoval() {
        // Removals are optional even when written as required in the datapack.
        TagEntry optional = tag ? TagEntry.optionalTag(id) : TagEntry.optionalElement(id);
        ((TagEntryMixin) (Object) optional).gtceu$removal = true;
        return optional;
    }

    @Override
    public boolean gtceu$isRemoval() {
        return gtceu$removal;
    }
}
