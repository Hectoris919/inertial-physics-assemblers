package org.hectoris919.assemblers.mixin;

import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import org.hectoris919.assemblers.AssemblerControl;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PhysicsAssemblerBlock.class, remap = false)
abstract class AssemblerBlockMixin {
    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void inertial$use(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
                             CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof AssemblerControl control)) return;
        if (player instanceof DeployerFakePlayer hand) {
            control.inertial$stroke(hand);
            cir.setReturnValue(InteractionResult.SUCCESS);
        } else if (player instanceof ServerPlayer sp && !sp.isSpectator()) {
            control.inertial$grab(sp);
        }
    }
}
