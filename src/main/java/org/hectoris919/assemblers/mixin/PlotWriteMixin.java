package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.hectoris919.assemblers.PlotBoundsUpdates;
import org.hectoris919.assemblers.TransferBounds;
import org.hectoris919.assemblers.TransferGuard;
import dev.ryanhcode.sable.SableCommonEvents;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SableCommonEvents.class, remap = false)
abstract class PlotWriteMixin {
    @Inject(method = "handleBlockChange", at = @At("HEAD"))
    private static void inertial$countWrite(ServerLevel level, LevelChunk chunk, int x, int y, int z,
            BlockState oldState, BlockState newState, CallbackInfo ci) {
        TransferBounds bounds = TransferGuard.activeBounds();
        if (bounds != null) bounds.changed(chunk, x, y, z, oldState, newState);
    }

    @WrapOperation(method = "handleBlockChange", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/sublevel/plot/LevelPlot;updateBoundingBox()V"))
    private static void inertial$updatePlot(LevelPlot plot, Operation<Void> original, ServerLevel level,
            LevelChunk chunk, int x, int y, int z, BlockState oldState, BlockState newState,
            @Local PlotChunkHolder holder) {
        PlotBoundsUpdates updates = TransferGuard.plotUpdates();
        if (updates != null && updates.unaffected(plot, holder, x, y, z, oldState, newState)) return;
        original.call(plot);
        if (updates != null) updates.record(plot);
    }
}
