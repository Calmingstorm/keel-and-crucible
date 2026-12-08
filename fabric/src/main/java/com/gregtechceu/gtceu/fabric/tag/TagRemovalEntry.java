package com.gregtechceu.gtceu.fabric.tag;

import net.minecraft.tags.TagEntry;

// Carried by the entry itself, so vanilla replace clears additions and removals alike.
public interface TagRemovalEntry {

    TagEntry gtceu$asRemoval();

    boolean gtceu$isRemoval();
}
