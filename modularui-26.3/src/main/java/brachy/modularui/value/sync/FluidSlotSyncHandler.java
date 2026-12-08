package brachy.modularui.value.sync;

import brachy.modularui.utils.MouseData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.SoundAction;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.transfer.IndexModifier;
import net.neoforged.neoforge.transfer.RangedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

@Accessors(fluent = true, chain = true)
public class FluidSlotSyncHandler extends ValueSyncHandler<RegistryFriendlyByteBuf, FluidStack, FluidSlotSyncHandler> {

    public static final int SYNC_CLICK = 1;
    public static final int SYNC_SCROLL = 2;
    public static final int SYNC_CONTROLS_AMOUNT = 3;

    private @NotNull FluidStack cache = FluidStack.EMPTY;
    @Getter
    private final ResourceHandler<FluidResource> fluidTank;
    private final ResourceHandler<FluidResource> indexedTank;
    private final IndexModifier<FluidResource> modifier;
    @Getter
    private final int tankIndex;
    @Getter
    @Setter
    private boolean canFillSlot = true, canDrainSlot = true, phantom = false;
    @Getter
    private boolean controlsAmount = true;
    @Nullable
    private FluidStack lastStoredPhantomFluid;

    public FluidSlotSyncHandler(FluidStacksResourceHandler fluidTank) {
        this(fluidTank, fluidTank::set, 0);
    }

    public FluidSlotSyncHandler(ResourceHandler<FluidResource> fluidTank, IndexModifier<FluidResource> modifier,
                                int index) {
        this.fluidTank = Objects.requireNonNull(fluidTank);
        this.modifier = Objects.requireNonNull(modifier);
        this.tankIndex = Objects.checkIndex(index, fluidTank.size());
        this.indexedTank = RangedResourceHandler.ofSingleIndex(fluidTank, index);
        allowC2S();
    }

    private FluidStack sourceValue() {
        return FluidUtil.getStack(this.fluidTank, this.tankIndex);
    }

    @Nullable
    @Override
    public FluidStack getValue() {
        return this.cache;
    }

    @Override
    public void setValue(@NotNull FluidStack value, boolean setSource, boolean sync) {
        if (setSource) {
            FluidResource resource = FluidResource.of(value);
            int amount = value.isEmpty() || !this.fluidTank.isValid(this.tankIndex, resource) ? 0 :
                    Math.min(value.getAmount(), this.fluidTank.getCapacityAsInt(this.tankIndex, resource));
            if (amount == 0) {
                resource = FluidResource.EMPTY;
            }
            this.modifier.set(this.tankIndex, resource, amount);
            this.cache = sourceValue();
        } else {
            this.cache = value.copy();
        }
        onValueChanged();
        if (sync) sync();
    }

    public boolean needsSync() {
        return !FluidStack.matches(sourceValue(), this.cache);
    }

    @Override
    public boolean updateCacheFromSource(boolean isFirstSync) {
        if (isFirstSync || needsSync()) {
            setValue(sourceValue(), false, false);
            return true;
        }
        return false;
    }

    @Override
    public Class<FluidStack> getValueType() {
        return FluidStack.class;
    }

    @Override
    public void notifyUpdate() {
        setValue(sourceValue(), false, true);
    }

    @Override
    public void write(RegistryFriendlyByteBuf buffer) {
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buffer, this.cache);
    }

    @Override
    public void read(RegistryFriendlyByteBuf buffer) {
        setValue(FluidStack.OPTIONAL_STREAM_CODEC.decode(buffer), true, false);
    }

    @Override
    public void readOnClient(int id, RegistryFriendlyByteBuf buf) {
        if (id == SYNC_VALUE) {
            read(buf);
        } else if (id == SYNC_CONTROLS_AMOUNT) {
            this.controlsAmount = buf.readBoolean();
        }
    }

    @Override
    public void readOnServer(int id, RegistryFriendlyByteBuf buf) {
        if (id == SYNC_VALUE) {
            if (this.phantom) {
                read(buf);
            }
        } else if (id == SYNC_CLICK) {
            if (this.phantom) {
                tryClickPhantom(MouseData.readPacket(buf));
            } else {
                tryClickContainer(MouseData.readPacket(buf));
            }
        } else if (id == SYNC_SCROLL) {
            if (this.phantom) {
                tryScrollPhantom(MouseData.readPacket(buf));
            } else {
                tryScroll(MouseData.readPacket(buf));
            }
        } else if (id == SYNC_CONTROLS_AMOUNT) {
            this.controlsAmount = buf.readBoolean();
        }
    }

    private void tryClickContainer(MouseData mouseData) {
        Player player = getSyncManager().getPlayer();
        int maxAttempts = mouseData.shift() ? player.containerMenu.getCarried().getCount() : 1;
        if (mouseData.isLeftMouseButton()) {
            if (!this.canFillSlot || !transferCursorFluid(player, true, maxAttempts, Integer.MAX_VALUE, true)) {
                if (this.canDrainSlot) transferCursorFluid(player, false, maxAttempts, Integer.MAX_VALUE, true);
            }
        } else if (mouseData.isRightMouseButton() && this.canDrainSlot) {
            transferCursorFluid(player, false, maxAttempts, Integer.MAX_VALUE, true);
        }
    }

    private boolean transferCursorFluid(Player player, boolean intoTank, int maxAttempts, int maxAmount,
                                        boolean sound) {
        FluidStack lastMoved = FluidStack.EMPTY;
        for (int i = 0; i < maxAttempts; i++) {
            ItemAccess cursor = ItemAccess.forPlayerCursor(player, player.containerMenu).oneByOne();
            if (cursor.getAmount() == 0) break;
            var itemFluids = cursor.getCapability(Capabilities.Fluid.ITEM);
            if (itemFluids == null) break;
            // Both the cursor's container exchange and the selected tank are part of the same transaction.
            var moved = ResourceHandlerUtil.moveFirst(intoTank ? itemFluids : this.indexedTank,
                    intoTank ? this.indexedTank : itemFluids, resource -> true, maxAmount, null);
            if (moved == null) break;
            lastMoved = moved.resource().toStack(moved.amount());
        }
        if (sound && !lastMoved.isEmpty()) {
            playSound(player, lastMoved, intoTank ? SoundActions.BUCKET_EMPTY : SoundActions.BUCKET_FILL);
        }
        return !lastMoved.isEmpty();
    }

    public void tryClickPhantom(MouseData mouseData) {
        Player player = getSyncManager().getPlayer();
        FluidStack currentFluid = sourceValue();
        FluidStack cellFluid = FluidUtil.getFirstStackContained(player.containerMenu.getCarried());
        if (mouseData.isLeftMouseButton()) {
            if (this.canFillSlot) {
                if (!cellFluid.isEmpty()) {
                    if (FluidStack.isSameFluidSameComponents(cellFluid, currentFluid)) {
                        if (this.controlsAmount) fillPhantom(cellFluid, cellFluid.getAmount(), false);
                    } else if (fillPhantom(cellFluid, this.controlsAmount ? cellFluid.getAmount() : 1, true)) {
                        this.lastStoredPhantomFluid = sourceValue();
                        playSound(player, cellFluid, SoundActions.BUCKET_FILL);
                    }
                } else if (!currentFluid.isEmpty()) {
                    if (this.controlsAmount) fillPhantom(currentFluid, FluidType.BUCKET_VOLUME, false);
                } else if (this.lastStoredPhantomFluid != null &&
                        fillPhantom(this.lastStoredPhantomFluid, this.controlsAmount ? FluidType.BUCKET_VOLUME : 1,
                                false)) {
                    playSound(player, this.lastStoredPhantomFluid, SoundActions.BUCKET_FILL);
                }
            } else if (this.canDrainSlot) {
                drainSlotPhantom(mouseData.shift(), player, currentFluid, cellFluid);
            }
        } else if (mouseData.isRightMouseButton() && this.canDrainSlot) {
            drainSlotPhantom(mouseData.shift(), player, currentFluid, cellFluid);
        }
    }

    private void drainSlotPhantom(boolean shift, Player player, FluidStack currentFluid,
                                  FluidStack cellFluid) {
        if (currentFluid.isEmpty()) return;
        int amount = currentFluid.getAmount();
        if (this.controlsAmount && !shift) {
            amount = !cellFluid.isEmpty() && FluidStack.isSameFluidSameComponents(cellFluid, currentFluid) ?
                    cellFluid.getAmount() : FluidType.BUCKET_VOLUME;
        }
        drainPhantom(currentFluid, amount);
        if (sourceValue().isEmpty()) {
            playSound(player, currentFluid, SoundActions.BUCKET_EMPTY);
        }
    }

    private boolean fillPhantom(FluidStack fluid, int amount, boolean replace) {
        try (var transaction = Transaction.openRoot()) {
            FluidStack current = sourceValue();
            if (replace && !current.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, current) &&
                    this.indexedTank.extract(FluidResource.of(current), current.getAmount(), transaction) !=
                            current.getAmount()) {
                return false;
            }
            if (this.indexedTank.insert(FluidResource.of(fluid), amount, transaction) == 0) return false;
            transaction.commit();
            return true;
        }
    }

    private void drainPhantom(FluidStack fluid, int amount) {
        try (var transaction = Transaction.openRoot()) {
            this.indexedTank.extract(FluidResource.of(fluid), amount, transaction);
            transaction.commit();
        }
    }

    public void tryScroll(MouseData mouseData) {
        Player player = getSyncManager().getPlayer();
        if (player.containerMenu.getCarried().getCount() != 1) return;

        int amount = 1;
        if (mouseData.shift()) amount *= 10;
        if (mouseData.ctrl()) amount *= 100;
        if (mouseData.alt()) amount *= 1000;

        if (mouseData.isScrollUp() && this.canFillSlot) {
            transferCursorFluid(player, true, 1, amount, false);
        } else if (mouseData.isScrollDown() && this.canDrainSlot) {
            transferCursorFluid(player, false, 1, amount, false);
        }
    }

    public void tryScrollPhantom(MouseData mouseData) {
        FluidStack currentFluid = sourceValue();
        long amount = mouseData.mouseButton();
        if (mouseData.shift()) amount *= 10;
        if (mouseData.ctrl()) amount *= 100;
        if (mouseData.alt()) amount *= 1000;
        if (currentFluid.isEmpty()) {
            if (amount > 0 && this.lastStoredPhantomFluid != null) {
                if (fillPhantom(this.lastStoredPhantomFluid,
                        this.controlsAmount ? (int) Math.min(amount, Integer.MAX_VALUE) : 1, false)) {
                    playSound(getSyncManager().getPlayer(), this.lastStoredPhantomFluid, SoundActions.BUCKET_EMPTY);
                }
            }
            return;
        }
        if (amount > 0 && this.controlsAmount) {
            fillPhantom(currentFluid, (int) Math.min(amount, Integer.MAX_VALUE), false);
        } else if (amount < 0) {
            drainPhantom(currentFluid, (int) Math.min(-amount, Integer.MAX_VALUE));
            if (sourceValue().isEmpty()) {
                playSound(getSyncManager().getPlayer(), currentFluid, SoundActions.BUCKET_EMPTY);
            }
        }
    }

    public void playSound(Player player, FluidStack fluid, SoundAction action) {
        SoundEvent sound = fluid.getFluid().getFluidType().getSound(fluid, action);
        if (sound == null) return;
        // on client, it needs the player to play the sound
        // on server the player is an exception
        player.level().playSound(getSyncManager().isClient() ? player : null, player.getX(), player.getY() + 0.5,
                player.getZ(), sound,
                SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    public FluidSlotSyncHandler controlsAmount(boolean controlsAmount) {
        this.controlsAmount = controlsAmount;
        if (isValid()) {
            sync(SYNC_CONTROLS_AMOUNT, buffer -> buffer.writeBoolean(controlsAmount));
        }
        return this;
    }
}
