"""F02 anchor transforms used by the F09 source-pin checker, not a whole-tree port."""

COMPAT = 'com.gregtechceu.gtceu.fabric.transfer.compat.'
TRANSFER = 'com.gregtechceu.gtceu.fabric.transfer.'
BASE = 'src/main/java/com/gregtechceu/gtceu/'
PATHS = frozenset(BASE + name + '.java' for name in (
    'api/machine/trait/notifiable/NotifiableFluidTank',
    'api/machine/trait/notifiable/NotifiableRecipeHandlerTrait',
    'api/machine/trait/ICapabilityTrait',
    'api/transfer/fluid/CustomFluidTank',
    'api/transfer/fluid/IFluidHandlerModifiable',
    'utils/ISubscription',
))


def transform(path, src):
    if path not in PATHS:
        raise ValueError(f'F02_UNKNOWN_SOURCE: {path}')
    name = path.rsplit('/', 1)[-1].removesuffix('.java')
    rules = []

    def replace(rule, old, new='', count=1):
        nonlocal src
        actual = src.count(old)
        if actual != count:
            raise ValueError(f'F02_ANCHOR_COUNT: {rule}: expected {count}, got {actual}: {old!r}')
        src = src.replace(old, new)
        rules.append('f02.' + rule)

    def cut(rule, start, end, replacement=''):
        nonlocal src
        if src.count(start) != 1 or src.count(end) != 1 or src.index(start) >= src.index(end):
            raise ValueError(f'F02_SLICE_ANCHOR: {rule}: {start!r} .. {end!r}')
        src = src[:src.index(start)] + replacement + src[src.index(end):]
        rules.append('f02.' + rule)

    if name in ('CustomFluidTank', 'IFluidHandlerModifiable', 'NotifiableFluidTank'):
        replace('compat.stack', 'import net.neoforged.neoforge.fluids.FluidStack;', f'import {COMPAT}FluidStack;')
    if name in ('CustomFluidTank', 'IFluidHandlerModifiable'):
        suffix = 'templates.FluidTank' if name == 'CustomFluidTank' else 'IFluidHandler'
        replace('compat.handler', f'import net.neoforged.neoforge.fluids.capability.{suffix};',
                f'import {COMPAT}{suffix.rsplit(".", 1)[-1]};')
    if name == 'CustomFluidTank':
        replace('compat.nbt', 'import net.neoforged.neoforge.common.util.INBTSerializable;',
                f'import {COMPAT}INBTSerializable;')
        for anno in ('Getter', 'Setter'):
            replace(f'custom.import.{anno.lower()}', f'import lombok.{anno};\n')
            replace(f'custom.annotation.{anno.lower()}', f'    @{anno}\n')
        replace('custom.explicit-listener-and-opt-in', '    public CustomFluidTank(int capacity) {', '''    private Object fabricOwner;

    public final boolean hasFabricOwner() { return fabricOwner != null; }

    /** Fixed ownership: one leaf may not dispatch to two traits. */
    public final void bindFabricOwner(Object owner, Runnable listener) {
        outsideTransaction();
        if (hasFabricOwner()) throw new IllegalStateException("fluid tank already has an owner");
        this.onContentsChanged = java.util.Objects.requireNonNull(listener);
        this.fabricOwner = java.util.Objects.requireNonNull(owner);
    }

    public Runnable getOnContentsChanged() { return onContentsChanged; }

    public void setOnContentsChanged(Runnable listener) {
        outsideTransaction();
        if (hasFabricOwner()) throw new IllegalStateException("cannot replace an owned tank's listener");
        this.onContentsChanged = java.util.Objects.requireNonNull(listener);
    }

    @Override
    public boolean supportsFabricTransactions() { return getClass() == CustomFluidTank.class; }

    public CustomFluidTank(int capacity) {''')
    if name == 'NotifiableRecipeHandlerTrait':
        cut('listener.omit-machine-imports', 'import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;',
            'import com.gregtechceu.gtceu.utils.ISubscription;')
        replace('listener.import.getter', 'import lombok.Getter;\n\n')
        replace('listener.detach-machine-interface', '<T> extends MachineTrait implements IRecipeHandlerTrait<T>')
        cut('listener.omit-recipe-state-and-stats', '    @SaveField', '    public ISubscription addChangedListener')
    if name == 'NotifiableFluidTank':
        cut('trait.import.omit-machine', 'import com.gregtechceu.gtceu.api.capability.recipe.*;',
            'import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;',
            'import com.gregtechceu.gtceu.api.capability.recipe.IO;\nimport com.gregtechceu.gtceu.api.machine.trait.ICapabilityTrait;\n')
        cut('trait.import.replace-platform', 'import com.gregtechceu.gtceu.utils.GTTransferUtils;',
            f'import {COMPAT}FluidStack;',
            f'import {TRANSFER}AdjacentTransfer;\nimport {TRANSFER}TraitStorage;\n'
            f'import {COMPAT}CommitNotification;\nimport net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;\n'
            'import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;\n'
            'import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;\n'
            'import net.minecraft.core.BlockPos;\nimport net.minecraft.core.Direction;\nimport net.minecraft.server.level.ServerLevel;\n')
        cut('trait.import.omit-generic-recipe', 'import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;',
            'import org.jetbrains.annotations.NotNull;')
        replace('trait.omit-sized-extension', '@ExtensionMethod(SizedIngredientExtensions.class)\n')
        replace('trait.detach-recipe-generic', 'NotifiableRecipeHandlerTrait<SizedFluidIngredient>', 'NotifiableRecipeHandlerTrait')
        replace('trait.remove-generated-accessors', '    @Getter\n', count=5)
        replace('trait.defer-persistence', '    @SaveField\n')
        replace('trait.fixed-slots', '    protected CustomFluidTank[] storages;', '    private final CustomFluidTank[] storages;')
        replace('trait.notification-and-guard', '    public NotifiableFluidTank(int slots, int capacity, IO io, IO capabilityIO) {',
                '''    private final CommitNotification fabricCommit = new CommitNotification(this::onContentsChanged);

    public final CommitNotification fabricCommit() { return fabricCommit; }
    public IO getHandlerIO() { return handlerIO; }
    public IO getCapabilityIO() { return capabilityIO; }
    public Predicate<FluidStack> getFilter() { return filter; }
    public boolean isAllowSameFluids() { return allowSameFluids; }

    /** Subclasses must opt in after reviewing their mutation and notification semantics. */
    protected boolean supportsFabricTransactions() { return getClass() == NotifiableFluidTank.class; }

    public final void requireFabricTransactionalStorage() {
        if (!supportsFabricTransactions()) throw new IllegalArgumentException("trait has not opted into Fabric transactions");
        for (var storage : storages) {
            if (!storage.supportsFabricTransactions()) throw new IllegalArgumentException("tank has not opted into Fabric transactions");
        }
    }

    public final boolean canFabricInsert() {
        if (!canCapInput()) return false;
        for (var storage : storages) if (storage.canFabricInsert()) return true;
        return false;
    }

    public final boolean canFabricExtract() {
        if (!canCapOutput()) return false;
        for (var storage : storages) if (storage.canFabricExtract()) return true;
        return false;
    }

    private void verifyFabricContext(TransactionContext tx) {
        requireFabricTransactionalStorage();
        if (tx == null || Transaction.getCurrentUnsafe() != tx) {
            throw new IllegalStateException("expected the active Fabric transaction");
        }
    }

    public NotifiableFluidTank(int slots, int capacity, IO io, IO capabilityIO) {''')
        replace('trait.unique-slots', '        this.storages = storages.toArray(CustomFluidTank[]::new);',
                '''        this.storages = storages.toArray(CustomFluidTank[]::new);
        Set<CustomFluidTank> unique = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var storage : this.storages) {
            if (!unique.add(Objects.requireNonNull(storage)) || storage.hasFabricOwner()) {
                throw new IllegalArgumentException("duplicate slot tank or tank already owned by another trait");
            }
        }''')
        for receiver in ('this.storages[i]', 'storage'):
            replace('trait.bind-' + ('indexed' if '[' in receiver else 'listed') + '-slot',
                    f'{receiver}.setOnContentsChanged(this::onContentsChanged);',
                    f'{receiver}.bindFabricOwner(this, this::onContentsChanged);')
        cut('trait.defer-recipe-accounting', '    @Override\n    public List<SizedFluidIngredient> handleRecipeInner',
            '    public NotifiableFluidTank setFilter')
        replace('trait.guard-filter-change', '        this.filter = filter;',
                '''        if (Transaction.isOpen()) throw new IllegalStateException("filter change during transfer");
        this.filter = Objects.requireNonNull(filter);''')
        cut('trait.omit-recipe-capability', '    @Override\n    public RecipeCapability<SizedFluidIngredient> getCapability()',
            '    public int getTanks()')
        for signature in ('int getSize()', 'List<Object> getContents()', 'double getTotalContentAmount()'):
            replace('trait.retain-' + signature.split()[-1][:-2], f'    @Override\n    public {signature}', f'    public {signature}')
        replace('trait.bypass-tentative-empty-cache', '    public boolean isEmpty() {', '''    public boolean isEmpty() {
        // A rollback won't notify. Do not cache tentative contents.
        if (Transaction.isOpen()) {
            for (var storage : storages) if (storage.getFluidAmount() != 0) return false;
            return true;
        }''')
        cut('trait.adjacent-bridge', '    public void exportToNearby(', '    //////////////////////////////////////\n    // ******* Capability ********//',
            '''    /** A machine caller supplies its level, position and face policy. Amounts are whole mB. */
    public long exportToNearby(ServerLevel level, BlockPos pos, Direction face, Predicate<FluidVariant> filter, long maxMb) {
        return AdjacentTransfer.pushFluid(level, pos, face, new TraitStorage(this), filter, maxMb);
    }

    public long importFromNearby(ServerLevel level, BlockPos pos, Direction face, Predicate<FluidVariant> filter, long maxMb) {
        return AdjacentTransfer.pullFluid(level, pos, face, new TraitStorage(this), filter, maxMb);
    }

''')
        replace('trait.slot-extraction', '    @Override\n    public FluidStack getFluidInTank', '''    /** A Fabric view can extract only from its own slot, never across the trait. */
    public final FluidStack fabricDrainSlot(int tank, FluidStack stack, TransactionContext tx) {
        verifyFabricContext(tx);
        return canCapOutput() ? storages[tank].drain(stack, FluidAction.EXECUTE, tx, fabricCommit) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack getFluidInTank''')
        for ret, call, guard, method, empty in (
                ('int', 'fillInternal', 'canFabricInsert()', 'fabricInsert', '0'),
                ('FluidStack', 'drainInternal', 'canFabricExtract()', 'fabricExtract', 'FluidStack.EMPTY')):
            old = f'    public {ret} {call}(FluidStack resource, FluidAction action) {{'
            replace('trait.transaction-entry.' + method, old, f'''    public final {ret} {method}(FluidStack resource, TransactionContext tx) {{
        verifyFabricContext(tx);
        return {guard} ? {call}(resource, FluidAction.EXECUTE, tx) : {empty};
    }}

{old}
        return {call}(resource, action, null);
    }}

    private {ret} {call}(FluidStack resource, FluidAction action, TransactionContext tx) {{''')
        for method, call, count in (('fill', 'fill(copied.copy(), action', 2), ('drain', 'drain(candidate, action', 1)):
            replace('trait.transaction-leaf.' + method, call + ')', call + ', tx, tx == null ? null : fabricCommit)', count)

    for forbidden in ('import lombok.', '@SaveField', '@SyncToClient', 'net.neoforged', 'net.minecraftforge'):
        if forbidden in src:
            raise ValueError(f'F02_UNPROJECTED_TOKEN: {name}: {forbidden}')
    return src, rules or ['f02.passthrough']
