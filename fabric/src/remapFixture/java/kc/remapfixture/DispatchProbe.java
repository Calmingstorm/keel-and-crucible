package kc.remapfixture;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Synthetic collisions for K12; never part of the mod. */
public final class DispatchProbe {
    public interface UseHook {
        InteractionResult useOn(UseOnContext context);
    }

    public static final class DualItem extends Item implements UseHook {
        DualItem() {
            super(new Item.Properties());
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            return InteractionResult.SUCCESS;
        }
    }

    public static final class StandaloneHook implements UseHook {
        @Override
        public InteractionResult useOn(UseOnContext context) {
            return InteractionResult.CONSUME;
        }
    }

    public interface Endpoint {
        BlockPos getBlockPos();
    }

    public static final class InheritedEndpoint extends BlockEntity implements Endpoint {
        InheritedEndpoint(BlockPos pos) {
            super(BlockEntityType.CHEST, pos, Blocks.CHEST.defaultBlockState());
        }
        // Intentionally no getBlockPos override. This implements Endpoint only through BlockEntity.
    }

    private DispatchProbe() {}

    private static List<String> declaredNames(Class<?> owner, Class<?> result, Class<?>... parameters) {
        List<String> names = Arrays.stream(owner.getDeclaredMethods())
                .filter(method -> method.getReturnType() == result && Arrays.equals(method.getParameterTypes(), parameters))
                .map(Method::getName).sorted().toList();
        System.out.printf("declarations %s %s%n", owner.getName(), names);
        return names;
    }

    private static void check(Object expected, Object actual, String label) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static <T> void dispatch(String label, T expected, Supplier<T> call) {
        T actual = call.get();
        check(expected, actual, label);
        System.out.printf("dispatch %s = %s%n", label, actual);
    }

    private static DualItem allocateProbeItem() throws ReflectiveOperationException {
        // Vanilla's Item constructor requires an intrusive registry holder, but Bootstrap freezes
        // that registry. This object is only a receiver for the stateless overrides below.
        // Allocate it without the constructor instead of unfreezing or mutating Minecraft's registry.
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        var field = unsafeType.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var allocateInstance = unsafeType.getMethod("allocateInstance", Class.class);
        return DualItem.class.cast(allocateInstance.invoke(field.get(null), DualItem.class));
    }

    private static void checkBrokenEndpoint(Endpoint endpoint) {
        try {
            throw new AssertionError("Endpoint -> InheritedEndpoint unexpectedly returned " + endpoint.getBlockPos());
        } catch (AbstractMethodError expected) {
            String message = expected.getMessage();
            if (message == null || !message.contains(" getBlockPos()") || !message.contains("interface " + Endpoint.class.getName())
                    || !message.contains(InheritedEndpoint.class.getName())) {
                throw expected;
            }
            System.out.printf("dispatch Endpoint -> InheritedEndpoint = AbstractMethodError: %s%n", message);
        }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        String namespace = args[0];
        boolean intermediary = switch (namespace) {
            case "named" -> false;
            case "intermediary" -> true;
            default -> throw new IllegalArgumentException("Unexpected namespace: " + namespace);
        };
        check(intermediary ? "net.minecraft.class_1792" : "net.minecraft.world.item.Item",
                Item.class.getName(), "Minecraft namespace");
        System.out.printf("namespace %s fixture=%s Minecraft=%s%n", namespace,
                DispatchProbe.class.getProtectionDomain().getCodeSource().getLocation(),
                Item.class.getProtectionDomain().getCodeSource().getLocation());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        var useOn = List.of(intermediary ? "method_7884" : "useOn");
        for (Class<?> owner : List.of(Item.class, UseHook.class, DualItem.class, StandaloneHook.class)) {
            check(useOn, declaredNames(owner, InteractionResult.class, UseOnContext.class), owner.getName());
        }
        check(List.of(intermediary ? "method_11016" : "getBlockPos"), declaredNames(BlockEntity.class, BlockPos.class),
                BlockEntity.class.getName());
        check(List.of("getBlockPos"), declaredNames(Endpoint.class, BlockPos.class), Endpoint.class.getName());
        check(List.of(), declaredNames(InheritedEndpoint.class, BlockPos.class), "inherited-only shape");

        var item = allocateProbeItem();
        // These methods ignore the context by design, so no world, player, or launcher is needed.
        dispatch("Item -> DualItem", InteractionResult.SUCCESS, () -> ((Item) item).useOn(null));
        dispatch("UseHook -> DualItem", InteractionResult.SUCCESS, () -> ((UseHook) item).useOn(null));
        dispatch("UseHook -> StandaloneHook", InteractionResult.CONSUME, () -> ((UseHook) new StandaloneHook()).useOn(null));

        var pos = new BlockPos(13, 64, -7);
        var endpoint = new InheritedEndpoint(pos);
        dispatch("BlockEntity -> InheritedEndpoint", pos, () -> ((BlockEntity) endpoint).getBlockPos());
        if (intermediary) {
            checkBrokenEndpoint(endpoint);
        } else {
            dispatch("Endpoint -> InheritedEndpoint", pos, () -> ((Endpoint) endpoint).getBlockPos());
        }
        System.out.println("Fixture verified: " + namespace);
    }
}
