package org.hectoris919.assemblers;

import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.world.level.block.state.BlockState;

/** Avoids repeating a union of every plot chunk when this edit provably leaves the union intact. */
public final class PlotBoundsUpdates {
    private LevelPlot last;
    private final BoundingBox3i bounds = new BoundingBox3i();

    void invalidate() { last = null; }

    public void record(LevelPlot plot) {
        BoundingBox3ic current = plot.getBoundingBox();
        last = current == BoundingBox3i.EMPTY ? null : plot;
        if (last != null) bounds.set(current);
    }

    public boolean unaffected(LevelPlot plot, PlotChunkHolder holder, int x, int y, int z,
            BlockState before, BlockState after) {
        // Require a native union in this scope. Rebuild if another caller changed the bounds.
        if (plot != last || !bounds.equals(plot.getBoundingBox())) return false;
        if (x < bounds.minX || x > bounds.maxX || y < bounds.minY || y > bounds.maxY
                || z < bounds.minZ || z > bounds.maxZ) return false;
        if (!after.isAir() || before.isAir()) return true;

        // An interior removal cannot touch an outer face. For boundary removals the holder
        // has already processed the change and can often still witness each affected face.
        if (x > bounds.minX && x < bounds.maxX && y > bounds.minY && y < bounds.maxY
                && z > bounds.minZ && z < bounds.maxZ) return true;
        BoundingBox3ic local = holder.getBoundingBox();
        return local != null
                && (x != bounds.minX || local.minX() == (x & 15))
                && (x != bounds.maxX || local.maxX() == (x & 15))
                && (y != bounds.minY || local.minY() == y)
                && (y != bounds.maxY || local.maxY() == y)
                && (z != bounds.minZ || local.minZ() == (z & 15))
                && (z != bounds.maxZ || local.maxZ() == (z & 15));
    }
}
