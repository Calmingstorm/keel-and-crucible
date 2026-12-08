package com.gregtechceu.gtceu.common.item;

import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.GTFluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class GTBucketItem extends BucketItem {
    private final GTFluid source;

    public GTBucketItem(GTFluid source, Properties properties) {
        super(source, properties);
        this.source = source;
    }

    @Override public String getDescriptionId() { return "item.gtceu.bucket"; }
    @Override public Component getDescription() { return Component.translatable(getDescriptionId(), source.getDescription()); }
    @Override public Component getName(ItemStack stack) { return getDescription(); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        source.getAttributes().forEach(attribute -> attribute.appendFluidTooltips(lines::add));
    }

    public boolean canEmptyInto(@Nullable Player player, Level level, BlockPos pos, BlockState state) {
        return source.hasBlock() && state.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, state, source);
    }

    @Override
    public boolean emptyContents(@Nullable Player player, Level level, BlockPos pos, @Nullable BlockHitResult hit) {
        if (!source.hasBlock()) return false;
        var state = level.getBlockState(pos);
        boolean accepts = canEmptyInto(player, level, pos, state);
        if (source.getState() == FluidState.LIQUID) {
            if (!accepts) return super.emptyContents(player, level, pos, hit);
            var container = (LiquidBlockContainer) state.getBlock();
            // Vanilla's placement branch is hard-wired to water. Preserve the accepting block
            // and honor an actual placement refusal instead of consuming the held bucket.
            if (!container.placeLiquid(level, pos, state, source.getSource(false))) return false;
            playEmptySound(player, level, pos);
            return true;
        }
        boolean canEmpty = state.isAir() || state.canBeReplaced(source) || accepts;
        if (!canEmpty) {
            return hit != null && emptyContents(player, level, hit.getBlockPos().relative(hit.getDirection()), null);
        }

        // Native GTFluidType vaporizes a placeable gas or plasma when emptied out of its bucket.
        level.playSound(player, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F,
                2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
        for (int i = 0; i < 8; i++) {
            level.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + level.random.nextDouble(),
                    pos.getY() + level.random.nextDouble(), pos.getZ() + level.random.nextDouble(), 0, 0, 0);
        }
        return true;
    }
}
