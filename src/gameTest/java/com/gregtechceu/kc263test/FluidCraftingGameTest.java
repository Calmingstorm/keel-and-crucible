package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.ShapedFluidContainerRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.fluid.ItemAccessFluidHandler;

import java.util.List;
import java.util.function.Supplier;

final class FluidCraftingGameTest {

    private static final ResourceKey<Recipe<?>> RECIPE = ResourceKey.create(Registries.RECIPE,
            GTCEu.id("shaped/treated_wood_planks"));
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("kc263test");
    private static final Supplier<Item> TANK = ITEMS.registerSimpleItem("crafting_tank");
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(
            Registries.DATA_COMPONENT_TYPE, "kc263test");
    private static final Supplier<DataComponentType<SimpleFluidContent>> CONTENT =
            COMPONENTS.registerComponentType("crafting_fluid", builder -> builder.persistent(SimpleFluidContent.CODEC));

    private FluidCraftingGameTest() {}

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(Capabilities.Fluid.ITEM,
                (stack, access) -> new ItemAccessFluidHandler(access, CONTENT.get(), 2000), TANK.get()));
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(GTCEu.id("kc263test:fluid_crafting"), FluidCraftingGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getServer().getRecipeManager();
        var loaded = manager.byKey(RECIPE).orElseThrow().value();
        test.assertTrue(loaded instanceof ShapedFluidContainerRecipe && !loaded.showNotification()
                && loaded.getSerializer() == GTRecipeSerializers.CRAFTING_SHAPED_FLUID_CONTAINER.get(),
                "Wrong loaded treated wood recipe or serializer");
        var recipe = (ShapedFluidContainerRecipe) loaded;
        var declared = recipe.getIngredients().get(4).orElseThrow().getCustomIngredient();
        var source = BuiltInRegistries.FLUID.getValue(GTCEu.id("creosote"));
        var bucket = source.getBucket().getDefaultInstance();
        var output = GTBlocks.TREATED_WOOD_PLANK.asStack(8);
        var input = grid(bucket);
        test.assertTrue(declared instanceof FluidContainerIngredient fluid && fluid.fluid().amount() == 1000
                && fluid.items().anyMatch(holder -> holder.value() == bucket.getItem())
                && manager.getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().id().equals(RECIPE),
                "Live index did not resolve the exact fluid-bearing recipe");

        var labeled = TANK.get().getDefaultInstance();
        labeled.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this name"));
        labeled.set(CONTENT.get(), SimpleFluidContent.copyOf(new FluidStack(source, 1500)));
        var shortTank = labeled.copy();
        shortTank.set(CONTENT.get(), SimpleFluidContent.copyOf(new FluidStack(source, 999)));
        labeled.setCount(2);
        var chargedInput = grid(labeled);
        var displacedBucket = new java.util.ArrayList<>(input.items());
        displacedBucket.set(4, displacedBucket.set(0, bucket));
        var wrongLayout = CraftingInput.of(3, 3, displacedBucket);

        var registries = level.registryAccess();
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var disk = Recipe.DIRECT_CODEC.parse(ops, Recipe.DIRECT_CODEC.encodeStart(ops, loaded).getOrThrow()).getOrThrow();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            Recipe.STREAM_CODEC.encode(buffer, loaded);
            var wire = Recipe.STREAM_CODEC.decode(buffer);
            test.assertTrue(!buffer.isReadable(), "Recipe stream left trailing bytes");
            for (var candidate : List.of(loaded, disk, wire)) {
                test.assertTrue(candidate instanceof ShapedFluidContainerRecipe, "Recipe codec lost its native class");
                var shaped = (ShapedFluidContainerRecipe) candidate;
                test.assertTrue(shaped.matches(input, level) && shaped.matches(chargedInput, level)
                        && !shaped.matches(grid(shortTank), level) && !shaped.matches(grid(Items.WATER_BUCKET.getDefaultInstance()), level)
                        && !shaped.matches(grid(Items.BUCKET.getDefaultInstance()), level)
                        && !shaped.matches(grid(Items.STICK.getDefaultInstance()), level)
                        && !shaped.matches(wrongLayout, level)
                        && ItemStack.matches(shaped.assemble(input), output), "Recipe semantics changed across reload or codec round trip");
                var bucketRemainders = shaped.getRemainingItems(input);
                test.assertTrue(bucketRemainders.get(4).is(Items.BUCKET) && bucketRemainders.stream().filter(x -> !x.isEmpty()).count() == 1,
                        "The Creosote bucket must return an empty bucket in the center slot only");
                var remainder = shaped.getRemainingItems(chargedInput).get(4);
                var contents = remainder.get(CONTENT.get());
                test.assertTrue(remainder.is(TANK.get()) && remainder.getCount() == 1 && contents != null && contents.getAmount() == 500
                        && contents.getFluid() == source && labeled.getCount() == 2 && labeled.get(CONTENT.get()).getAmount() == 1500
                        && remainder.get(DataComponents.CUSTOM_NAME).equals(labeled.get(DataComponents.CUSTOM_NAME)),
                        "Crafting must drain exactly 1000 mB without mutating the supplied stack or unrelated components");
            }
        } finally {
            buffer.release();
        }

        var player = test.makeMockServerPlayerInLevel();
        var menu = new CraftingMenu(1, player.getInventory(),
                ContainerLevelAccess.create(level, test.absolutePos(BlockPos.ZERO)));
        for (int i = 0; i < input.size(); i++) menu.getInputGridSlots().get(i).set(input.getItem(i).copy());
        var slot = menu.getResultSlot();
        test.assertTrue(ItemStack.matches(slot.getItem(), output), "Live crafting menu did not offer eight treated planks");
        slot.onTake(player, slot.remove(8));
        test.assertTrue(menu.getInputGridSlots().get(4).getItem().is(Items.BUCKET)
                && menu.getInputGridSlots().stream().filter(x -> !x.getItem().isEmpty()).count() == 1,
                "Result slot did not consume the eight planks and apply the actual bucket remainder");
        test.succeed();
    }

    private static CraftingInput grid(ItemStack center) {
        var oak = Items.OAK_PLANKS.getDefaultInstance();
        var birch = Items.BIRCH_PLANKS.getDefaultInstance();
        return CraftingInput.of(3, 3, List.of(oak, birch, oak, birch, center, birch, oak, birch, oak));
    }
}
