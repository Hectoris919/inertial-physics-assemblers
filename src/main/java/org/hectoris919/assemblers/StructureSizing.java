package org.hectoris919.assemblers;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlock;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlockEntity;
import dev.simulated_team.simulated.mixin.accessor.ControlledContraptionEntityAccessor;
import dev.simulated_team.simulated.service.SimConfigService;
import dev.simulated_team.simulated.util.assembly.SimAssemblyContraption;
import dev.simulated_team.simulated.util.assembly.SimAssemblyException;
import net.createmod.catnip.data.UniqueLinkedList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Predicate;

/** Main-thread discovery, shared fairly by all actively driven assemblers. */
public final class StructureSizing {
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private StructureSizing() {}

    public static int provisionalSize() {
        return SimConfigService.INSTANCE.server().assembly.maxBlocksMoved.get();
    }

    public static Job start(PhysicsAssemblerBlockEntity assembler) {
        Job job = new Job(assembler);
        QUEUE.addLast(job);
        return job;
    }

    public static void clear() {
        QUEUE.clear();
        TransferGuard.clear();
    }

    public static void tick() {
        long deadline = System.nanoTime() + 2_000_000;
        for (int i = 0; i < 256 && !QUEUE.isEmpty(); i++) {
            Job job = QUEUE.removeFirst();
            if (!job.cancelled && !job.assembler.isRemoved()) {
                try {
                    if (!job.advance()) QUEUE.addLast(job);
                } catch (AssemblyException ex) {
                    job.error = ex;
                    job.done = true;
                }
            }
            if (System.nanoTime() >= deadline) return;
        }
    }

    public static final class Job {
        private final PhysicsAssemblerBlockEntity assembler;
        private GroundWalk ground;
        private PlotCount plot;
        private boolean done, cancelled;
        private int count;
        private AssemblyException error;

        private Job(PhysicsAssemblerBlockEntity assembler) { this.assembler = assembler; }

        public boolean done() { return done; }
        public int count() { return count; }
        public AssemblyException error() { return error; }
        public void cancel() { cancelled = true; }

        private boolean advance() throws AssemblyException {
            ServerLevel level = (ServerLevel) assembler.getLevel();
            if (ground == null && plot == null) {
                var sub = Sable.HELPER.getContaining(assembler);
                if (sub == null) {
                    var start = assembler.getBlockPos().relative(PhysicsAssemblerBlock.getStickyFacing(assembler.getBlockState()));
                    ground = new GroundWalk(level, start);
                } else {
                    plot = new PlotCount(sub);
                }
            }
            if (ground != null) {
                if (!ground.advance(level)) return false;
                var blocks = ground.getBlocks();
                count = blocks.isEmpty() ? 1 : countTransfer(level, BoundingBox3i.from(blocks), blocks, assembler.getBlockPos());
            } else {
                if (!plot.advance()) return false;
                count = withAttachedContraptions(level, plot.sub.getPlot().getBoundingBox(),
                        pos -> Sable.HELPER.getContaining(level, pos) == plot.sub && !level.getBlockState(pos).isAir(),
                        plot.blocks - 1);
            }
            done = true;
            // Drop graph, glue and chunk references as soon as counting finishes.
            ground = null;
            plot = null;
            return true;
        }
    }

    /** The same individual movement and glue checks that Simulated calls in searchMovedStructure. */
    private static final class GroundWalk extends SimAssemblyContraption {
        private final UniqueLinkedList<BlockPos> frontier = new UniqueLinkedList<>();
        private final Set<BlockPos> visited = new HashSet<>();
        private final Set<BlockPos> readOnlyVisited = Collections.unmodifiableSet(visited);
        private int remaining = provisionalSize();

        GroundWalk(ServerLevel level, BlockPos start) {
            super(null, false); // PhysicsAssembler uses includeStart=true and includeEncasingGlue=true.
            addInitialHoneyGlue(level, this, null, start, false);
            var state = level.getBlockState(start);
            if (!state.isAir() && !BlockMovementChecks.isBrittle(state)) frontier.add(start);
        }

        boolean advance(ServerLevel level) throws AssemblyException {
            if (remaining-- <= 0) throw SimAssemblyException.structureTooLarge();
            if (frontier.isEmpty()) return true;
            return !moveBlock(level, frontier, visited, readOnlyVisited);
        }
    }

    private static final class PlotCount {
        private final SubLevel sub;
        private final Iterator<PlotChunkHolder> chunks;
        private LevelChunkSection[] sections;
        private int index;
        private int blocks;

        PlotCount(SubLevel sub) {
            this.sub = sub;
            // Plot holders can change between ticks. The transfer is checked again before it moves anything.
            chunks = new ArrayList<>(sub.getPlot().getLoadedChunks()).iterator();
        }

        boolean advance() {
            if (sections == null || index == sections.length) {
                if (!chunks.hasNext()) return true;
                sections = chunks.next().getTickingChunk().getSections();
                index = 0;
            }
            var section = sections[index++];
            if (!section.hasOnlyAir()) {
                section.getStates().count((state, amount) -> { if (!state.isAir()) blocks += amount; });
            }
            return false;
        }
    }

    public static int countTransfer(Level level, BoundingBox3ic bounds, Collection<BlockPos> blocks, BlockPos assembler) {
        return withAttachedContraptions(level, bounds, blocks::contains,
                blocks.size() - (blocks.contains(assembler) ? 1 : 0));
    }

    private static int withAttachedContraptions(Level level, BoundingBox3ic bounds, Predicate<BlockPos> ownsController, int blocks) {
        AABB search = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(),
                bounds.maxX() + 1.0, bounds.maxY() + 1.0, bounds.maxZ() + 1.0).inflate(2.0);
        long total = blocks;
        for (var entity : level.getEntitiesOfClass(ControlledContraptionEntity.class, search)) {
            var pos = ((ControlledContraptionEntityAccessor) entity).getControllerPos();
            if (ownsController.test(pos) && entity.getContraption() != null) {
                total += entity.getContraption().getBlocks().size();
            }
        }
        return (int) Math.clamp(total, 1L, Integer.MAX_VALUE);
    }
}
