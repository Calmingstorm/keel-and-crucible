package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.port.NeoForgePort;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** LV furnace presentation slice. Recipe execution and block entity state are not ported here. */
@EventBusSubscriber(modid = NeoForgePort.MOD_ID)
public final class ElectricFurnaceBlock extends HorizontalDirectionalBlock {

    public static final Identifier ID = NeoForgePort.id("lv_electric_furnace");
    private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final EnumProperty<Status> RECIPE_LOGIC_STATUS = EnumProperty.create("recipe_logic_status", Status.class);

    private ElectricFurnaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
                .setValue(RECIPE_LOGIC_STATUS, Status.IDLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RECIPE_LOGIC_STATUS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /**
     * The presentation slice treats a powered rear lever as a visual inhibit.
     * The rendered result depends on one adjacent position, not on a live block entity or
     * a redstone-network traversal. Vanilla client block updates dirty that one-block ring,
     * including adjacent sections, even when this furnace's state has not changed.
     */
    public static boolean showsWorkingOverlay(BlockGetter level, BlockPos pos, BlockState state) {
        if (!state.hasProperty(RECIPE_LOGIC_STATUS) || !state.getValue(RECIPE_LOGIC_STATUS).active) {
            return false;
        }
        BlockState rear = level.getBlockState(pos.relative(state.getValue(FACING).getOpposite()));
        return !rear.is(Blocks.LEVER) || !rear.getValue(BlockStateProperties.POWERED);
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, ID, () -> new ElectricFurnaceBlock(Properties.of()
                .setId(BLOCK_KEY).strength(5.0F, 6.0F).requiresCorrectToolForDrops()));
        event.register(Registries.ITEM, ID, () -> new BlockItem(BuiltInRegistries.BLOCK.getValueOrThrow(BLOCK_KEY),
                new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));
    }

    public enum Status implements StringRepresentable {
        IDLE("idle", false),
        WORKING("working", true),
        WAITING("waiting", true),
        SUSPEND("suspend", false);

        private final String name;
        private final boolean active;

        Status(String name, boolean active) {
            this.name = name;
            this.active = active;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
