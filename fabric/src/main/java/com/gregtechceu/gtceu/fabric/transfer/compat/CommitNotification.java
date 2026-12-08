package com.gregtechceu.gtceu.fabric.transfer.compat;

import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

import java.util.Objects;

/** One participant per trait, so multiple touched tanks publish once at final commit. */
public final class CommitNotification extends SnapshotParticipant<Boolean> {
    private final Runnable publish;

    public CommitNotification(Runnable publish) { this.publish = Objects.requireNonNull(publish); }

    @Override protected Boolean createSnapshot() { return Boolean.TRUE; }
    @Override protected void readSnapshot(Boolean ignored) {}
    @Override protected void onFinalCommit() { publish.run(); }
}
