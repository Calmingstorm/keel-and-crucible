package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The persisted item pipe. Transfer handlers and route caches are deliberately not constructed. */
public final class ItemPipeBlockEntity extends PipeBlockEntity {

    public ItemPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ItemPipeRegistration.ITEM_PIPE.get(), pos, state);
    }
}
