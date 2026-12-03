package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import com.simibubi.create.content.kinetics.deployer.DeployerHandler;
import dev.ryanhcode.sable.Sable;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DeployerHandler.class, remap = false)
abstract class DeployerUseMixin {
    // Create rewrites a sublevel hit to its guessed work cell immediately after this call.
    // Use the hit's own position for the normal item, permission and block interaction sequence.
    @Inject(method = "activateInner", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/world/phys/BlockHitResult;getBlockPos()Lnet/minecraft/core/BlockPos;"))
    private static void inertial$useAssemblerHit(DeployerFakePlayer hand, Vec3 origin, BlockPos selected,
            Vec3 extension, @Coerce Enum<?> mode, CallbackInfo ci, @Local BlockHitResult hit,
            @Local(argsOnly = true) LocalRef<BlockPos> target) {
        if (!"USE".equals(mode.name()) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = hit.getBlockPos();
        var level = hand.serverLevel();
        if (level.getBlockState(pos).getBlock() instanceof PhysicsAssemblerBlock
                && Sable.HELPER.getContaining(level, pos) != null) target.set(pos);
    }
}
