package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.hectoris919.assemblers.TransferBounds;
import org.hectoris919.assemblers.TransferGuard;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlotChunkHolder.class, remap = false)
abstract class PlotChunkBoundsMixin {
    @Shadow @Final private LevelChunk chunk;
    @Shadow private BoundingBox3i boundingBox;

    @WrapOperation(method = "handleBlockChange", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/sublevel/plot/PlotChunkHolder;buildBoundingBox()V"))
    private void inertial$contract(PlotChunkHolder holder, Operation<Void> original) {
        TransferBounds bounds = TransferGuard.activeBounds();
        if (bounds != null && bounds.tracks(chunk)) boundingBox = bounds.rebuild(chunk);
        else original.call(holder);
    }
}
