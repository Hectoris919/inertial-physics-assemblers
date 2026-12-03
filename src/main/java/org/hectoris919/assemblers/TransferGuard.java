package org.hectoris919.assemblers;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.WeakHashMap;

/** Only the assembler currently committing a transfer supplies a size limit. */
public final class TransferGuard {
    private static final ThreadLocal<Check> CURRENT = new ThreadLocal<>();
    private static final WeakHashMap<SubLevel, WeakReference<BlockEntity>> ALIGNING = new WeakHashMap<>();
    private static final int BULK_THRESHOLD = 1024;

    private static final class Check {
        final BlockPos pos;
        final int paid;
        final boolean assembling;
        boolean verified;
        TransferBounds bounds;
        PlotBoundsUpdates plotUpdates;

        Check(BlockPos pos, int paid, boolean assembling) {
            this.pos = pos;
            this.paid = paid;
            this.assembling = assembling;
        }
    }
    private TransferGuard() {}

    public static void run(BlockPos pos, int blocks, boolean assembling, Runnable action) {
        var previous = CURRENT.get();
        // A nested transfer can change the outer plot while its counters are suspended.
        if (previous != null) {
            if (previous.bounds != null) previous.bounds.invalidate();
            if (previous.plotUpdates != null) previous.plotUpdates.invalidate();
        }
        CURRENT.set(new Check(pos, blocks, assembling));
        try { action.run(); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }

    public static void verify(Level level, BoundingBox3ic bounds, Collection<BlockPos> blocks, boolean assembling) {
        var check = CURRENT.get();
        if (check == null || check.assembling != assembling || check.verified) return;
        check.verified = true;
        int actual = StructureSizing.countTransfer(level, bounds, blocks, check.pos);
        if (actual > check.paid) throw new Grew(actual);
        if (actual < BULK_THRESHOLD) return;
        check.plotUpdates = new PlotBoundsUpdates();
        if (!assembling) {
            SubLevel sub = Sable.HELPER.getContaining(level, check.pos);
            if (sub != null) check.bounds = new TransferBounds(sub.getPlot().getLoadedChunks());
        }
    }

    public static TransferBounds activeBounds() {
        Check check = CURRENT.get();
        return check == null ? null : check.bounds;
    }

    public static PlotBoundsUpdates plotUpdates() {
        Check check = CURRENT.get();
        return check == null ? null : check.plotUpdates;
    }

    public static boolean largeAssemblySearch() {
        Check check = CURRENT.get();
        return check != null && check.assembling && !check.verified && check.paid >= BULK_THRESHOLD;
    }

    public static boolean reserve(SubLevel sub, BlockEntity owner) {
        if (sub == null) return true;
        var ref = ALIGNING.get(sub);
        var other = ref == null ? null : ref.get();
        if (other != null && other != owner && !other.isRemoved()) return false;
        ALIGNING.put(sub, new WeakReference<>(owner));
        return true;
    }

    public static void release(SubLevel sub, BlockEntity owner) {
        var ref = ALIGNING.get(sub);
        if (ref != null && ref.get() == owner) ALIGNING.remove(sub);
    }
    public static void clear() { ALIGNING.clear(); CURRENT.remove(); }

    public static final class Grew extends RuntimeException {
        public final int count;
        private Grew(int count) { super(null, null, false, false); this.count = count; }
    }
}
