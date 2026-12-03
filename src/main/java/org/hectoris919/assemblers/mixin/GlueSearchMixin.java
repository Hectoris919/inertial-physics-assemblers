package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import org.hectoris919.assemblers.TransferGuard;
import dev.simulated_team.simulated.content.entities.honey_glue.HoneyGlueEntity;
import dev.simulated_team.simulated.util.assembly.SimAssemblyContraption;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;

@Mixin(value = SimAssemblyContraption.class, remap = false)
abstract class GlueSearchMixin {
    @Shadow @Final private ObjectOpenHashSet<SuperGlueEntity> glueCache;
    @Shadow @Final private ObjectOpenHashSet<HoneyGlueEntity> honeyGlueCache;

    @Unique private ArrayList<SuperGlueEntity> inertial$candidates;
    @Unique private BlockPos inertial$origin;
    @Unique private int inertial$known;

    @WrapMethod(method = "searchMovedStructure")
    private boolean inertial$beginSearch(Level level, BlockPos start, Operation<Boolean> search) {
        if (!TransferGuard.largeAssemblySearch()) return search.call(level, start);
        inertial$candidates = new ArrayList<>();
        try {
            return search.call(level, start);
        } finally {
            inertial$candidates = null;
            inertial$origin = null;
        }
    }

    @WrapOperation(method = "moveBlock", at = @At(value = "INVOKE", target =
            "Ldev/simulated_team/simulated/util/assembly/SimAssemblyContraption;checkAndCacheGlue(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean inertial$knownConnection(SimAssemblyContraption self, LevelAccessor level, BlockPos pos,
            BlockPos offset, Operation<Boolean> upstream) {
        if (inertial$candidates != null && honeyGlueCache.isEmpty()) {
            // The native walk asks about up to 18 neighbors of the same block. All positive
            // shortcuts use glue already discovered by this walk. Misses still run discovery.
            if (pos != inertial$origin || glueCache.size() != inertial$known) {
                inertial$origin = pos;
                inertial$known = glueCache.size();
                inertial$candidates.clear();
                for (SuperGlueEntity glue : glueCache) {
                    if (glue.contains(pos)) inertial$candidates.add(glue);
                }
            }
            BlockPos target = pos.offset(offset);
            for (int i = 0; i < inertial$candidates.size(); i++) {
                SuperGlueEntity glue = inertial$candidates.get(i);
                if (glueCache.contains(glue) && glue.contains(pos) && glue.contains(target)) return true;
            }
        }
        return upstream.call(self, level, pos, offset);
    }
}
