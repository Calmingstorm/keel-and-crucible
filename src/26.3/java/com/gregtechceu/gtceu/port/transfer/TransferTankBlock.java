package com.gregtechceu.gtceu.port.transfer;

import com.gregtechceu.gtceu.port.NeoForgePort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Opt-in port slice, distinct from the existing GT tank and valve save IDs. */
public final class TransferTankBlock extends BaseEntityBlock {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NeoForgePort.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NeoForgePort.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, NeoForgePort.MOD_ID);

    public static final String ID = "n07_transfer_tank";
    public static final DeferredBlock<TransferTankBlock> BLOCK = BLOCKS.registerBlock(ID, TransferTankBlock::new,
            () -> Properties.ofFullCopy(Blocks.IRON_BLOCK).noLootTable());
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransferTankBlockEntity>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register(ID, () -> new BlockEntityType<>(TransferTankBlockEntity::new, BLOCK.get()));

    static {
        ITEMS.registerSimpleBlockItem(BLOCK);
    }

    private TransferTankBlock(Properties properties) {
        super(properties);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(TransferTankBlock::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, BLOCK_ENTITY.get(), TransferTankBlockEntity::fluid);
        event.registerBlockEntity(Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), TransferTankBlockEntity::energy);
    }

    @Override
    public TransferTankBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TransferTankBlockEntity(pos, state);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof TransferTankBlockEntity tank ? tank.comparatorSignal() : 0;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                         InteractionHand hand, BlockHitResult hit) {
        if (hit.getDirection() != Direction.DOWN || !stack.is(Items.BUCKET) || stack.getCount() != 1 ||
                player.hasInfiniteMaterials()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof TransferTankBlockEntity tank)) {
            return InteractionResult.PASS;
        }
        try (var transaction = Transaction.openRoot()) {
            if (tank.fillBucket(new HeldBucket(player, hand), transaction)) {
                transaction.commit();
                return InteractionResult.SUCCESS_SERVER;
            }
        }
        return InteractionResult.FAIL;
    }
}
