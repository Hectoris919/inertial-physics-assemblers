package org.hectoris919.assemblers.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import org.hectoris919.assemblers.InertialAssemblers.Drag;
import dev.simulated_team.simulated.api.sound.SimSoundEntry;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlockEntity;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerGUIHandler;
import dev.simulated_team.simulated.index.SimSoundEvents;
import dev.simulated_team.simulated.util.hold_interaction.BlockHoldInteraction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PhysicsAssemblerGUIHandler.class, remap = false)
abstract class AssemblerGuiMixin extends BlockHoldInteraction {
    @Shadow public static float animatedValue;
    @Shadow public static float lastAnimatedValue;
    @Unique private static final ResourceLocation inertial$targetRing = ResourceLocation.fromNamespaceAndPath(
            "inertial_assemblers", "textures/gui/physics_assembler_ring.png");
    @Unique private int inertial$lastInput;
    @Unique private long inertial$nextHeartbeat;
    @Unique private int inertial$lastSoundBand = -1;

    @Inject(method = "startHold", at = @At("TAIL"))
    private void inertial$start(Level level, Player player, BlockPos pos, CallbackInfo ci) {
        if (level.getBlockEntity(pos) instanceof PhysicsAssemblerBlockEntity be) {
            animatedValue = lastAnimatedValue = be.getClientAngle(1) / 45f;
        }
        inertial$lastInput = Math.round(animatedValue * Drag.FULL);
        inertial$nextHeartbeat = 0;
        inertial$lastSoundBand = -1;
    }

    @WrapWithCondition(method = "activeOnMouseMove", at = @At(value = "INVOKE",
            target = "Ldev/simulated_team/simulated/api/sound/SimSoundEntry;playAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Vec3i;FFZ)V"), require = 2)
    private boolean inertial$muteTargetSound(SimSoundEntry sound, Level level, Vec3i pos, float volume, float pitch, boolean fade) {
        return false;
    }

    @Inject(method = "activeTick", at = @At("HEAD"), cancellable = true)
    private void inertial$send(Level level, LocalPlayer player, CallbackInfoReturnable<Boolean> cir) {
        var pos = getInteractionPos();
        if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof PhysicsAssemblerBlockEntity)
                || !BlockHoldInteraction.inInteractionRange(player, pos.getCenter(), 2)) {
            cir.setReturnValue(true);
            return;
        }
        if (Minecraft.getInstance().options.hideGui) inertial$lastSoundBand = -1;
        int input = Math.round(animatedValue * Drag.FULL);
        long now = level.getGameTime();
        if (input != inertial$lastInput || now >= inertial$nextHeartbeat) {
            short value = input == inertial$lastInput ? Drag.HEARTBEAT : (short) input;
            PacketDistributor.sendToServer(new Drag(pos, value));
            inertial$lastInput = input;
            inertial$nextHeartbeat = now + 8;
        }
        cir.setReturnValue(false);
    }

    @Inject(method = "release", at = @At("HEAD"), cancellable = true)
    private void inertial$release(CallbackInfo ci) {
        // The hold manager invokes stop() on release, interruption and target changes.
        ci.cancel();
    }

    @Override public void stop() {
        var pos = getInteractionPos();
        if (pos != null && Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new Drag(pos, (short) -1));
        }
        super.stop();
    }

    @Redirect(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
    private float inertial$renderHandle(float partial, float previous, float current) {
        var level = Minecraft.getInstance().level;
        var pos = getInteractionPos();
        if (pos != null && level != null && level.getBlockEntity(pos) instanceof PhysicsAssemblerBlockEntity be) {
            float position = be.getClientAngle(partial) / 45f;
            inertial$playHandleSounds(level, pos, position);
            return position;
        }
        inertial$lastSoundBand = -1;
        return animatedValue;
    }

    @Unique private void inertial$playHandleSounds(Level level, BlockPos pos, float position) {
        // Simulated quantizes the slider with round(value * 4). Seed from the first visible frame.
        int band = Math.round(position * 4f);
        if (inertial$lastSoundBand == -1) {
            inertial$lastSoundBand = band;
            return;
        }
        int direction = Integer.compare(band, inertial$lastSoundBand);
        while (inertial$lastSoundBand != band) {
            inertial$lastSoundBand += direction;
            var sound = inertial$lastSoundBand == 0 || inertial$lastSoundBand == 4
                    ? SimSoundEvents.ASSEMBLER_SHIFT : SimSoundEvents.ASSEMBLER_TICK;
            // A frame can span several crossings. Use each intermediate crossing's own pitch.
            float at = inertial$lastSoundBand == band ? position : (inertial$lastSoundBand - 0.5f * direction) / 4f;
            sound.playAt(level, pos, 0.5f, 0.8f + 0.3f * at, false);
        }
    }

    @Inject(method = "renderOverlay", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void inertial$drawTargetRing(GuiGraphics graphics, int width, int height, boolean hidden, CallbackInfo ci,
            @Local(ordinal = 0) float physicalPosition) {
        // Simulated's pose is at the top-left of its 18 x 14 handle. The supplied 20 x 16
        // ring extends one GUI pixel on each side. Keep the fractional 51-pixel travel.
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(0f, 51f * (physicalPosition - animatedValue), 0f);
        graphics.blit(inertial$targetRing, -1, -1, 0f, 0f, 20, 16, 20, 16);
        pose.popPose();
    }
}
