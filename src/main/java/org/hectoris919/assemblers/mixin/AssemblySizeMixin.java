package org.hectoris919.assemblers.mixin;

import org.hectoris919.assemblers.TransferGuard;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.simulated_team.simulated.util.SimAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;

@Mixin(value = SimAssemblyHelper.class, remap = false)
abstract class AssemblySizeMixin {
    @Inject(method = "disassembleAndAddCreateContraptions", at = @At("HEAD"))
    private static void inertial$checkBeforeMoving(Level level, BoundingBox3ic bounds, Collection<BlockPos> blocks,
            boolean assembling, List<AABB> glues, CallbackInfo ci) {
        TransferGuard.verify(level, bounds, blocks, assembling);
    }
}
