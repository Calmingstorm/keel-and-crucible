// F04 scratch-owned replacement for the Quantum/Creative Tank display branch only.
// Adapted from GTFluidStorageProvider in Keel & Crucible; LGPL-3.0, see LICENSE.
package net.calmingstorm.kcproof.replay;

import net.calmingstorm.kcproof.compat.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

public final class TankDisplayPolicy {
    private TankDisplayPolicy() {}

    public record View(FluidVariant variant, int amount, int capacity, boolean infinite) {}

    public static View view(FluidStack stored, FluidStack locked, int capacity, boolean creative) {
        boolean empty = stored.isEmpty();
        if (creative && empty) return null;
        FluidVariant variant = empty ? locked.variant() : stored.variant();
        if (variant.isBlank() || capacity <= 0) return null;
        return new View(variant, empty ? 0 : stored.getAmount(), capacity, creative);
    }
}
