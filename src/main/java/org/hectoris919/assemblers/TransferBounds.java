package org.hectoris919.assemblers;

import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Collection;
import java.util.IdentityHashMap;

/** Exact bounds for the source plot during one synchronous disassembly. */
public final class TransferBounds {
    // A null entry is an eligible chunk that has not needed a contraction yet.
    private final IdentityHashMap<LevelChunk, Occupancy> chunks = new IdentityHashMap<>();

    TransferBounds(Collection<PlotChunkHolder> holders) {
        for (PlotChunkHolder holder : holders) chunks.put(holder.getChunk(), null);
    }

    void invalidate() { chunks.replaceAll((chunk, counts) -> null); }

    public boolean tracks(LevelChunk chunk) { return chunks.containsKey(chunk); }

    public void changed(LevelChunk chunk, int x, int y, int z, BlockState oldState, BlockState newState) {
        Occupancy counts = chunks.get(chunk);
        if (counts == null || oldState.isAir() == newState.isAir()) return;
        if (newState.isAir()) counts.remove(x & 15, y, z & 15);
        else counts.add(x & 15, y, z & 15);
    }

    public BoundingBox3i rebuild(LevelChunk chunk) {
        Occupancy counts = chunks.get(chunk);
        if (counts == null) {
            // Sable has already written the new block into the section at this point.
            counts = new Occupancy(chunk);
            chunks.put(chunk, counts);
        }
        return counts.x.empty() ? null : new BoundingBox3i(counts.x.min(), counts.y.min(), counts.z.min(),
                counts.x.max(), counts.y.max(), counts.z.max());
    }

    private static final class Occupancy {
        final PlaneCounts x = new PlaneCounts(0, 16);
        final PlaneCounts z = new PlaneCounts(0, 16);
        final PlaneCounts y;

        Occupancy(LevelChunk chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            y = new PlaneCounts(chunk.getSectionYFromSectionIndex(0) << 4, sections.length << 4);
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection section = sections[i];
                if (section == null || section.hasOnlyAir()) continue;
                int bottom = chunk.getSectionYFromSectionIndex(i) << 4;
                for (int dy = 0; dy < 16; dy++)
                    for (int dz = 0; dz < 16; dz++)
                        for (int dx = 0; dx < 16; dx++)
                            if (!section.getBlockState(dx, dy, dz).isAir()) add(dx, bottom + dy, dz);
            }
        }

        void add(int dx, int worldY, int dz) {
            x.add(dx);
            y.add(worldY);
            z.add(dz);
        }

        void remove(int dx, int worldY, int dz) {
            x.remove(dx);
            y.remove(worldY);
            z.remove(dz);
        }
    }
}
