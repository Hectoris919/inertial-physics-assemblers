package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import org.hectoris919.assemblers.AssemblerControl;
import org.hectoris919.assemblers.DeployerContact;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlockEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

@Mixin(value = DeployerBlockEntity.class, remap = false)
abstract class DeployerCycleMixin implements DeployerContact {
    @Shadow protected boolean redstoneLocked;
    @Shadow protected List<ItemStack> overflowItems;
    @Shadow protected abstract int getTimerSpeed();
    @Unique private PhysicsAssemblerBlockEntity inertial$contact;

    @Override public void inertial$contact(PhysicsAssemblerBlockEntity assembler) {
        inertial$contact = assembler;
    }

    @Inject(method = {"activate", "changeMode", "discardPlayer"}, at = @At("HEAD"))
    private void inertial$endContact(CallbackInfo ci) {
        // Every new hand use must earn contact again through the block's ordinary use callback.
        inertial$contact = null;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target =
            "Lcom/simibubi/create/content/kinetics/deployer/DeployerHandler;shouldActivate(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
    private boolean inertial$checkCycle(boolean canActivate) {
        if (!canActivate) inertial$contact = null;
        return canActivate;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void inertial$maintainContact(CallbackInfo ci) {
        if (inertial$contact == null) return;
        int speed = getTimerSpeed();
        var self = (DeployerBlockEntity) (Object) this;
        if (speed == 0 || redstoneLocked || !overflowItems.isEmpty() || inertial$contact.isRemoved()) {
            inertial$contact = null;
            return;
        }
        // At timer speed 32 or above a complete 2500-unit cycle fits inside five seconds.
        if (speed >= 32) return;
        if (!DeployerContact.stillAimed(self, inertial$contact)
                || !((AssemblerControl) inertial$contact).inertial$keepContact()) inertial$contact = null;
    }
}
