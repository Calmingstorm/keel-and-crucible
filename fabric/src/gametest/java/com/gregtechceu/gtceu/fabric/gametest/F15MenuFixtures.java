package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuFactory;
import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuHost;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import brachy.modularui.fabric.storage.ItemStackHandler;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

/** Test-only block hosts. Menu construction, UI, slot handling and routing are production code. */
public final class F15MenuFixtures implements ModInitializer {

    static final String MACHINE_PANEL = "f15_machine";
    static final String MULTIBLOCK_PANEL = "f15_multiblock";
    static final String ACTION = "fixture_increment";

    static Block machine;
    static Block controller;
    static Block casing;
    private static BlockEntityType<FixtureEntity> type;

    @Override
    public void onInitialize() {
        machine = Registry.register(BuiltInRegistries.BLOCK, id(MACHINE_PANEL), new HostBlock());
        controller = Registry.register(BuiltInRegistries.BLOCK, id(MULTIBLOCK_PANEL), new HostBlock());
        casing = Registry.register(BuiltInRegistries.BLOCK, id("f15_casing"), new Block(Block.Properties.of()));
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("f15_menu_host"),
                BlockEntityType.Builder.of(FixtureEntity::new, machine, controller).build(null));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", path);
    }

    private static final class HostBlock extends Block implements EntityBlock {

        private HostBlock() {
            super(Properties.of());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new FixtureEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                    BlockHitResult hit) {
            if (player instanceof ServerPlayer owner && level.getBlockEntity(pos) instanceof FixtureEntity host &&
                    FabricBlockMenuFactory.INSTANCE.open(owner, host)) {
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
    }

    static final class FixtureEntity extends BlockEntity implements FabricBlockMenuHost {

        static final int INPUT = 0;
        static final int OUTPUT = 1;

        final ItemStackHandler items = new ItemStackHandler(2);
        private final boolean multiblock;
        int updates;

        private FixtureEntity(BlockPos pos, BlockState state) {
            super(type, pos, state);
            this.multiblock = state.is(controller);
        }

        boolean formed() {
            return !multiblock || (level != null && level.getBlockState(worldPosition.west()).is(casing) &&
                    level.getBlockState(worldPosition.east()).is(casing));
        }

        @Override
        public boolean canUseMenu(ServerPlayer player) {
            return formed();
        }

        @Override
        public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
            syncManager.registerSyncedAction(ACTION, false, true, buf -> updates++);
            var group = new SlotGroup("fixture_items", 2);
            syncManager.registerSlotGroup(group);
            var input = new ModularSlot(items, INPUT).slotGroup(group).filter(stack -> stack.is(Items.RAW_IRON));
            var output = new ModularSlot(items, OUTPUT).slotGroup(group).accessibility(false, true);
            return ModularPanel.defaultPanel(multiblock ? MULTIBLOCK_PANEL : MACHINE_PANEL, 176, 166)
                    .child(new ItemSlot().slot(input).pos(38, 26))
                    .child(new ItemSlot().slot(output).pos(110, 26))
                    .child(SlotGroupWidget.playerInventory(true));
        }
    }
}
