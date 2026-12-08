package com.gregtechceu.gtceu.port.registrate;

import com.gregtechceu.gtceu.client.model.machine.MachineModelLoader;
import com.gregtechceu.gtceu.port.NeoForgePort;
import com.mojang.logging.LogUtils;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.data.loading.DatagenModLoader;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;

import java.util.Optional;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** 26.3 migration slice of GTRegistration, GTBlocks and CommonProxy; no other GT content is initialized. */
public final class RubberWood {
    private final BlockEntry<Block> planks;
    private final BlockEntry<StandingSignBlock> sign;
    private final BlockEntry<WallSignBlock> wallSign;

    private RubberWood(IEventBus bus) {
        var registrate = REGISTRATE;
        registrate.addRawLang("block.gtceu.lv_electric_furnace", "Basic Electric Furnace");
        var rubberId = NeoForgePort.id("rubber").toString();
        var rubber = WoodType.register(new WoodType(rubberId, BlockSetType.register(new BlockSetType(rubberId))));

        planks = registrate.block("rubber_planks", Block::new)
                .initialProperties(() -> Blocks.SPRUCE_PLANKS)
                .lang("Rubber Planks")
                .tag(BlockTags.PLANKS, BlockTags.MINEABLE_WITH_AXE)
                .item().tag(ItemTags.PLANKS).build()
                .register();

        var wall = registrate.block("rubber_wall_sign", p -> new WallSignBlock(rubber, p))
                .initialProperties(() -> Blocks.SPRUCE_WALL_SIGN)
                .properties(p -> p.overrideDescription("block.gtceu.rubber_wall_sign")
                        .overrideLootTable(Optional.of(ResourceKey.create(Registries.LOOT_TABLE,
                                NeoForgePort.id("blocks/rubber_wall_sign")))))
                .lang("Rubber Wall Sign")
                .tag(BlockTags.WALL_SIGNS, BlockTags.MINEABLE_WITH_AXE)
                .loot((tables, block) -> tables.dropOther(block, signItem()));
        wallSign = wall.register();

        var standing = registrate.block("rubber_sign", p -> new StandingSignBlock(rubber, p))
                .initialProperties(() -> Blocks.SPRUCE_SIGN)
                .lang("Rubber Sign")
                .tag(BlockTags.STANDING_SIGNS, BlockTags.MINEABLE_WITH_AXE);
        var item = standing
                .item((b, p) -> new StandingAndWallBlockItem(b, wallSign.get(), Direction.DOWN, p))
                .properties(p -> p.cookingFuel(ContextIntProviders.COOKING_TIME_WOOD_ITEMS_LARGE).stacksTo(16).signText())
                .tag(ItemTags.SIGNS);
        if (FMLEnvironment.getDist().isClient() && DatagenModLoader.isRunningDataGen()) {
            MachineModelLoader.configureDatagen(registrate);
            RubberWoodModels.configurePipeCores(registrate);
            RubberWoodModels.configureTransferTank(registrate);
            RubberWoodModels.configure(planks, wallSign, wall, standing, item);
            RubberWoodModels.configureAssemblyLine(registrate);
        }
        sign = item.build().register();
        // All gtceu translations share the same generated language files.
        registrate.addRawLang("block.gtceu.assembly_line", "Assembly Line");

        // The original blocks used vanilla SignBlockEntity, so keep the saved minecraft:sign type.
        bus.addListener(this::addSignBlocks);
        bus.addListener(this::verifyRegistration);
    }

    public static void register(IEventBus bus) {
        new RubberWood(bus);
    }

    private StandingAndWallBlockItem signItem() {
        return (StandingAndWallBlockItem) sign.asItem();
    }

    private void addSignBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityTypes.SIGN, sign.get(), wallSign.get());
    }

    private void verifyRegistration(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            var signId = NeoForgePort.id("rubber_sign");
            var wallId = NeoForgePort.id("rubber_wall_sign");
            var planksId = NeoForgePort.id("rubber_planks");
            var typeId = Identifier.withDefaultNamespace("sign");
            var signType = BlockEntityTypes.SIGN;
            var standingState = sign.get().defaultBlockState();
            var wallState = wallSign.get().defaultBlockState();
            if (!signId.equals(BuiltInRegistries.BLOCK.getKey(sign.get()))
                    || !signId.equals(BuiltInRegistries.ITEM.getKey(signItem()))
                    || signItem().getBlock() != sign.get() || wallSign.asItem() != signItem()
                    || !wallId.equals(BuiltInRegistries.BLOCK.getKey(wallSign.get()))
                    || !planksId.equals(BuiltInRegistries.BLOCK.getKey(planks.get()))
                    || !planksId.equals(BuiltInRegistries.ITEM.getKey(planks.asItem()))
                    || !typeId.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(signType))
                    || !signType.isValid(standingState) || !signType.isValid(wallState)
                    || sign.get().newBlockEntity(BlockPos.ZERO, standingState).getType() != signType
                    || wallSign.get().newBlockEntity(BlockPos.ZERO, wallState).getType() != signType) {
                throw new IllegalStateException("K14 N09 rubber wood registry contract failed");
            }
            LogUtils.getLogger().info("K14_N09_READY block={} item={} wall={} planks={} block_entity={}",
                    signId, signId, wallId, planksId, typeId);
        });
    }
}
