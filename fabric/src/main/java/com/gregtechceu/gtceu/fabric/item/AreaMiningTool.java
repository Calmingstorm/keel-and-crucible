package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.world.item.ItemStack;

/** Opt-in for GT mining items. Ordinary mining still uses Item.mineBlock and the stack's vanilla Tool rules. */
public interface AreaMiningTool {

    MiningArea miningArea(ItemStack stack);

    /** Extra columns, rows and layers relative to the struck face. The item supplies its effective, capped values. */
    record MiningArea(int column, int row, int layer) {

        public static final MiningArea ZERO = new MiningArea(0, 0, 0);

        public MiningArea {
            if (column < 0 || row < 0 || layer < 0) {
                throw new IllegalArgumentException("Negative mining area");
            }
        }
    }
}
