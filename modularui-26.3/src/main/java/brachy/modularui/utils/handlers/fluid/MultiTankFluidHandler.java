package brachy.modularui.utils.handlers.fluid;

import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Storage for several tanks of equal capacity, filling matching tanks before empty ones. */
public class MultiTankFluidHandler extends FluidStacksResourceHandler {

    public MultiTankFluidHandler(int count, int capacity) {
        super(count, capacity);
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        return ResourceHandlerUtil.insertStacking(this, resource, amount, transaction);
    }
}
