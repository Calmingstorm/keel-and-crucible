package brachy.modularui.fabric.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;
import java.util.Optional;

/** A registry-backed fluid value for ModularUI displays and tanks. Amounts are in millibuckets. */
public final class FluidStack {

    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);

    /** Nonempty values for declarative UI models. */
    public static final Codec<FluidStack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.FLUID.holderByNameCodec().fieldOf("id").forGetter(FluidStack::getFluidHolder),
            ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(FluidStack::getAmount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(FluidStack::getComponentsPatch)
    ).apply(instance, FluidStack::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, Holder<Fluid>> FLUID_HOLDER_STREAM_CODEC =
            ByteBufCodecs.holderRegistry(Registries.FLUID);

    /** F01-to-F01 widget sync, not a promise of cross-loader wire compatibility. */
    public static final StreamCodec<RegistryFriendlyByteBuf, FluidStack> OPTIONAL_STREAM_CODEC = new StreamCodec<>() {
        @Override
        public FluidStack decode(RegistryFriendlyByteBuf buffer) {
            int amount = buffer.readVarInt();
            if (amount <= 0) return EMPTY;
            Holder<Fluid> fluid = FLUID_HOLDER_STREAM_CODEC.decode(buffer);
            DataComponentPatch components = DataComponentPatch.STREAM_CODEC.decode(buffer);
            return fluid.value() == Fluids.EMPTY ? EMPTY : new FluidStack(fluid, amount, components);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, FluidStack stack) {
            buffer.writeVarInt(stack.getAmount());
            if (!stack.isEmpty()) {
                FLUID_HOLDER_STREAM_CODEC.encode(buffer, stack.getFluidHolder());
                DataComponentPatch.STREAM_CODEC.encode(buffer, stack.getComponentsPatch());
            }
        }
    };

    private final Holder<Fluid> fluid;
    private DataComponentPatch components;
    private int amount;

    public FluidStack(Fluid fluid, int amount) {
        this(fluid.builtInRegistryHolder(), amount);
    }

    public FluidStack(Holder<Fluid> fluid, int amount) {
        this(fluid, amount, DataComponentPatch.EMPTY);
    }

    public FluidStack(Holder<Fluid> fluid, int amount, DataComponentPatch components) {
        this.fluid = Objects.requireNonNull(fluid);
        this.components = Objects.requireNonNull(components);
        setAmount(amount);
    }

    public Fluid getFluid() {
        return getFluidHolder().value();
    }

    public Holder<Fluid> getFluidHolder() {
        return isEmpty() ? Fluids.EMPTY.builtInRegistryHolder() : fluid;
    }

    public DataComponentPatch getComponentsPatch() {
        return isEmpty() ? DataComponentPatch.EMPTY : components;
    }

    public void applyComponents(DataComponentPatch update) {
        if (fluid.value() == Fluids.EMPTY || update.isEmpty()) return;
        DataComponentPatch.Builder merged = DataComponentPatch.builder();
        components.entrySet().forEach(entry -> addComponent(merged, entry.getKey(), entry.getValue()));
        update.entrySet().forEach(entry -> addComponent(merged, entry.getKey(), entry.getValue()));
        components = merged.build();
    }

    @SuppressWarnings("unchecked")
    private static <T> void addComponent(DataComponentPatch.Builder builder, DataComponentType<T> type, Optional<?> value) {
        if (value.isPresent()) builder.set(type, (T) value.get());
        else builder.remove(type);
    }

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = fluid.value() == Fluids.EMPTY ? 0 : Math.max(0, amount);
    }

    public void grow(int amount) {
        setAmount((int) Math.clamp((long) this.amount + amount, 0, Integer.MAX_VALUE));
    }

    public void shrink(int amount) {
        setAmount((int) Math.clamp((long) this.amount - amount, 0, Integer.MAX_VALUE));
    }

    public boolean isEmpty() {
        return amount == 0;
    }

    public FluidStack copy() {
        return copyWithAmount(amount);
    }

    public FluidStack copyWithAmount(int amount) {
        return isEmpty() || amount <= 0 ? EMPTY : new FluidStack(fluid, amount, components);
    }

    public Component getHoverName() {
        Optional<? extends Component> customName = getComponentsPatch().get(DataComponents.CUSTOM_NAME);
        if (customName != null && customName.isPresent()) return customName.get();
        Fluid value = getFluid();
        if (value == Fluids.WATER || value == Fluids.FLOWING_WATER || value == Fluids.LAVA || value == Fluids.FLOWING_LAVA) {
            return value.defaultFluidState().createLegacyBlock().getBlock().getName();
        }
        return Component.translatable(Util.makeDescriptionId("fluid", BuiltInRegistries.FLUID.getKey(value)));
    }

    public static boolean isSameFluidSameComponents(FluidStack first, FluidStack second) {
        return first == second || first != null && second != null
                && first.getFluid() == second.getFluid() && first.getComponentsPatch().equals(second.getComponentsPatch());
    }

    public static boolean matches(FluidStack first, FluidStack second) {
        return first == second || first != null && second != null
                && first.getAmount() == second.getAmount() && isSameFluidSameComponents(first, second);
    }
}
