package kc.remapfixture;

import java.util.Arrays;
import java.util.List;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Positive control for an interface default that forwards to its inherited Minecraft implementation. */
public final class ForwardingProbe {
    public interface ForwardingEndpoint {
        default BlockPos getBlockPos() {
            return ((BlockEntity) this).getBlockPos();
        }
    }

    public static final class ForwardedEndpoint extends BlockEntity implements ForwardingEndpoint {
        ForwardedEndpoint(BlockPos pos) {
            super(BlockEntityType.CHEST, pos, Blocks.CHEST.defaultBlockState());
        }
    }

    private ForwardingProbe() {}

    public static void main(String[] args) {
        String namespace = args[0];
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        BlockPos pos = new BlockPos(-17, 65, 9);
        ForwardingEndpoint endpoint = new ForwardedEndpoint(pos);
        List<String> defaults = Arrays.stream(ForwardingEndpoint.class.getDeclaredMethods())
                .filter(method -> method.isDefault() && method.getParameterCount() == 0 && method.getReturnType() == BlockPos.class)
                .map(method -> method.getName()).sorted().toList();
        if (!defaults.equals(List.of("getBlockPos"))) {
            throw new AssertionError("Expected forwarding default at stable mod name, got " + defaults);
        }
        BlockPos actual = endpoint.getBlockPos();
        if (!pos.equals(actual)) {
            throw new AssertionError("Expected forwarded position " + pos + ", got " + actual);
        }
        System.out.printf("dispatch ForwardingEndpoint#getBlockPos -> ForwardedEndpoint = %s (%s)%n", actual, namespace);
    }
}
