package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.api.capability.recipe.IO;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;

import java.util.function.Function;

public record EnergyStack(long voltage, long amperage) {

    public static final EnergyStack EMPTY = new EnergyStack(0, 1);
    public static final EnergyStack MAX = new EnergyStack(Long.MAX_VALUE, 1);

    private static final Codec<EnergyStack> FULL_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.NON_NEGATIVE_LONG.optionalFieldOf("voltage", 0L).forGetter(EnergyStack::voltage),
            ExtraCodecs.POSITIVE_LONG.optionalFieldOf("amperage", 1L).forGetter(EnergyStack::amperage)
    ).apply(instance, EnergyStack::new));

    public static final Codec<EnergyStack> CODEC = Codec.either(ExtraCodecs.NON_NEGATIVE_LONG, FULL_CODEC)
            .xmap(value -> value.map(EnergyStack::new, Function.identity()),
                    stack -> stack.amperage == 1 ? Either.left(stack.voltage) : Either.right(stack));

    public static final StreamCodec<FriendlyByteBuf, EnergyStack> STREAM_CODEC =
            StreamCodec.ofMember(EnergyStack::toNetwork, EnergyStack::fromNetwork);

    public EnergyStack(long voltage) {
        this(voltage, 1);
    }

    public EnergyStack withVoltage(long voltage) {
        return new EnergyStack(voltage, amperage);
    }

    public EnergyStack withAmperage(long amperage) {
        return new EnergyStack(voltage, amperage);
    }

    public long getTotalEU() {
        return voltage * amperage;
    }

    public boolean isEmpty() {
        return voltage <= 0;
    }

    public EnergyStack add(long voltage, long amperage) {
        return addVoltage(voltage).addAmperage(amperage);
    }

    public EnergyStack addVoltage(long voltage) {
        long result = this.voltage + voltage;
        if (result < 0) throw new IllegalArgumentException("Resulting voltage must be >= 0");
        return withVoltage(result);
    }

    public EnergyStack addAmperage(long amperage) {
        long result = this.amperage + amperage;
        if (result < 1) throw new IllegalArgumentException("Resulting amperage must be >= 1");
        return withAmperage(result);
    }

    public EnergyStack multiplyVoltage(long multiplier) {
        if (multiplier < 0) throw new IllegalArgumentException("Multiplier must be >= 0");
        return withVoltage(voltage * multiplier);
    }

    public EnergyStack multiplyVoltage(double multiplier) {
        if (multiplier < 0) throw new IllegalArgumentException("Multiplier must be >= 0");
        return withVoltage((long) (voltage * multiplier));
    }

    public EnergyStack multiplyAmperage(long multiplier) {
        if (multiplier <= 0) throw new IllegalArgumentException("Multiplier must be > 0");
        return withAmperage(amperage * multiplier);
    }

    public static EnergyStack sum(EnergyStack a, EnergyStack b) {
        return a.add(b.voltage, b.amperage);
    }

    public void toNetwork(FriendlyByteBuf buf) {
        if (voltage < 0 || amperage <= 0) throw new EncoderException("Invalid GT energy payload: " + this);
        buf.writeVarLong(voltage);
        buf.writeVarLong(amperage);
    }

    public static EnergyStack fromNetwork(FriendlyByteBuf buf) {
        long voltage = buf.readVarLong();
        long amperage = buf.readVarLong();
        if (voltage < 0 || amperage <= 0) {
            throw new DecoderException("Invalid GT energy payload: " + voltage + "V x " + amperage + "A");
        }
        return new EnergyStack(voltage, amperage);
    }

    /** Signed, directional energy value used where inputs and outputs are represented by one field. */
    public record WithIO(EnergyStack stack, IO io) {

        public static final WithIO EMPTY = new WithIO(EnergyStack.EMPTY, IO.NONE);

        private static final Codec<Long> SIGNED_VOLTAGE = Codec.LONG.validate(voltage -> voltage == Long.MIN_VALUE ?
                DataResult.error(() -> "Energy voltage magnitude exceeds the signed long range") :
                DataResult.success(voltage));

        private static final Codec<WithIO> FULL_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                SIGNED_VOLTAGE.optionalFieldOf("voltage", 0L).forGetter(WithIO::signedVoltage),
                ExtraCodecs.POSITIVE_LONG.optionalFieldOf("amperage", 1L).forGetter(WithIO::amperage)
        ).apply(instance, WithIO::fromVA));

        public static final Codec<WithIO> CODEC = Codec.either(SIGNED_VOLTAGE, FULL_CODEC)
                .xmap(value -> value.map(WithIO::fromVoltage, Function.identity()),
                        value -> value.amperage() == 1 ? Either.left(value.signedVoltage()) : Either.right(value));

        public WithIO {
            if (io == IO.BOTH) throw new IllegalArgumentException("The I/O direction cannot be IO.BOTH");
            if (stack.isEmpty()) io = IO.NONE;
        }

        public WithIO(long voltage, long amperage, IO io) {
            this(new EnergyStack(voltage, amperage), io);
        }

        public static WithIO fromVA(long voltage, long amperage) {
            if (voltage == 0) return EMPTY;
            return new WithIO(Math.absExact(voltage), amperage, voltage > 0 ? IO.IN : IO.OUT);
        }

        public static WithIO fromVoltage(long voltage) {
            return fromVA(voltage, 1);
        }

        public WithIO withStack(EnergyStack stack) {
            return new WithIO(stack, io);
        }

        public WithIO withIo(IO io) {
            return new WithIO(stack, io);
        }

        public boolean isEmpty() {
            return io == IO.NONE || stack.isEmpty();
        }

        public boolean isInput() {
            return io == IO.IN;
        }

        public boolean isOutput() {
            return io == IO.OUT;
        }

        public long voltage() {
            return stack.voltage();
        }

        public long amperage() {
            return stack.amperage();
        }

        public long getTotalEU() {
            return stack.getTotalEU();
        }

        public long signedVoltage() {
            return isInput() ? voltage() : -voltage();
        }
    }
}
