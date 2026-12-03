package org.hectoris919.assemblers.mixin;

import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import org.hectoris919.assemblers.DeployerContact;
import org.hectoris919.assemblers.AssemblerControl;
import org.hectoris919.assemblers.InertialAssemblers.Drag;
import org.hectoris919.assemblers.LeverMotion;
import org.hectoris919.assemblers.StructureSizing;
import org.hectoris919.assemblers.TransferGuard;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlockEntity;
import dev.simulated_team.simulated.index.SimStats;
import dev.simulated_team.simulated.util.SimAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = PhysicsAssemblerBlockEntity.class, remap = false)
abstract class AssemblerEntityMixin implements AssemblerControl {
    @Shadow private boolean disassembling;
    @Shadow protected boolean primaryAssembler;
    @Shadow private void assemblyFailed(AssemblyException e) { throw new AssertionError(); }

    @Unique private LeverMotion inertial$motion;
    @Unique private StructureSizing.Job inertial$job;
    @Unique private boolean inertial$sized;
    @Unique private boolean inertial$commit;
    @Unique private boolean inertial$pending;
    @Unique private boolean inertial$resumeEndpoint;
    @Unique private SubLevel inertial$reservation;
    @Unique private UUID inertial$operator;
    @Unique private boolean inertial$driving;
    @Unique private long inertial$leaseUntil;
    @Unique private long inertial$lastStroke = Long.MIN_VALUE;
    @Unique private long inertial$lastSync = Long.MIN_VALUE;
    @Unique private double inertial$sentPosition = Double.NaN;
    @Unique private double inertial$sentTarget = Double.NaN;

    @Unique private boolean inertial$hasSample;
    @Unique private double inertial$samplePos, inertial$sampleSpeed, inertial$sampleTarget, inertial$sampleAccel;
    @Unique private long inertial$sampleTick;

    @Unique private PhysicsAssemblerBlockEntity inertial$self() {
        return (PhysicsAssemblerBlockEntity) (Object) this;
    }

    @Unique private LeverMotion inertial$start() {
        var be = inertial$self();
        if (inertial$motion == null) {
            inertial$motion = new LeverMotion(Sable.HELPER.getContaining(be) != null, StructureSizing.provisionalSize());
        }
        if (!inertial$sized && inertial$job == null) inertial$job = StructureSizing.start(be);
        return inertial$motion;
    }

    @Override public void inertial$grab(ServerPlayer player) {
        if (inertial$pending) return;
        long now = player.level().getGameTime();
        if (inertial$operator != null && !inertial$operator.equals(player.getUUID()) && now < inertial$leaseUntil) return;
        if (!player.getUUID().equals(inertial$operator)) inertial$driving = false;
        inertial$operator = player.getUUID();
        inertial$leaseUntil = now + 24;
    }

    @Override public void inertial$input(ServerPlayer player, int value) {
        if (!player.getUUID().equals(inertial$operator)) return;
        if (value == -1) {
            inertial$releasePlayer();
            return;
        }
        inertial$leaseUntil = player.level().getGameTime() + 24;
        if (inertial$pending || value == Drag.HEARTBEAT) return;
        // Merely opening the control at its resting position does not start a structure scan.
        if (inertial$motion == null && value == (Sable.HELPER.getContaining(inertial$self()) == null ? 0 : Drag.FULL)) return;
        inertial$driving = true;
        inertial$start().drag(value / (double) Drag.FULL);
    }

    @Unique private void inertial$releasePlayer() {
        inertial$operator = null;
        if (inertial$driving && inertial$motion != null && !inertial$pending) inertial$motion.release();
        inertial$driving = false;
    }

    @Override public void inertial$stroke(DeployerFakePlayer hand) {
        if (inertial$pending || inertial$driving) return;
        long now = inertial$self().getLevel().getGameTime();
        if (now == inertial$lastStroke) return;
        inertial$lastStroke = now;
        inertial$start().stroke();
        DeployerContact.bind(hand, inertial$self());
    }

    @Override public boolean inertial$keepContact() {
        if (inertial$pending || inertial$driving || inertial$motion == null || !inertial$motion.automatic()) return false;
        inertial$motion.maintainContact();
        return true;
    }

    // Every direct invocation, including Simulated's original release packet, passes through this gate.
    @Inject(method = "assembleOrDisassemble", at = @At("HEAD"), cancellable = true)
    private void inertial$gate(CallbackInfo ci) {
        if (!inertial$commit) ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inertial$tick(CallbackInfo ci) {
        if (inertial$operator == null && inertial$motion == null) return;
        var be = inertial$self();
        if (be.isRemoved() || !(be.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        ServerPlayer player = inertial$operator == null ? null : level.getServer().getPlayerList().getPlayer(inertial$operator);
        if (inertial$operator != null && (player == null || player.level() != level || !player.isAlive()
                || player.isSpectator() || now >= inertial$leaseUntil || !player.canInteractWithBlock(be.getBlockPos(), 2))) {
            inertial$releasePlayer();
            player = null;
        }
        var motion = inertial$motion;
        if (motion == null) return;
        var sub = Sable.HELPER.getContaining(be);
        if (motion.assembled() != (sub != null)) {
            inertial$reset();
            return;
        }
        if (inertial$pending) {
            if (!disassembling) inertial$reset(); // Alignment stopped without moving the block.
            return;
        }
        if (motion.atRestAtHome()) {
            inertial$finishIdle();
            return;
        }
        if (!inertial$sized && inertial$job == null) inertial$job = StructureSizing.start(be);
        if (inertial$job != null && inertial$job.done()) {
            if (inertial$job.error() != null) {
                assemblyFailed(inertial$job.error());
                inertial$reset();
                return;
            }
            int count = inertial$job.count();
            if (count > motion.blocks()) {
                motion.resizeCarryingTravel(count);
                if (inertial$resumeEndpoint && !motion.automatic() && !inertial$driving) motion.release();
                inertial$resumeEndpoint = false;
            } else {
                motion.setSize(count);
            }
            inertial$job = null;
            inertial$sized = true;
        }
        if (!inertial$resumeEndpoint && !inertial$driving && now != inertial$lastStroke) motion.idleTick();
        motion.step();
        be.setChanged();
        if (inertial$sized && motion.atOppositeEnd()) {
            inertial$resumeEndpoint = false;
            inertial$beginTransfer(be, sub, inertial$driving ? player : null);
            return;
        }
        boolean changed = motion.position() != inertial$sentPosition || motion.target() != inertial$sentTarget;
        if (changed && (inertial$lastSync == Long.MIN_VALUE || now - inertial$lastSync >= 3
                || motion.position() == motion.target() || motion.target() != inertial$sentTarget)) {
            inertial$sync(now);
        }
    }

    @Unique private void inertial$beginTransfer(PhysicsAssemblerBlockEntity be, SubLevel sub, ServerPlayer player) {
        if (!TransferGuard.reserve(sub, be)) {
            inertial$reset();
            return;
        }
        inertial$reservation = sub;
        inertial$pending = true;
        inertial$commit = true;
        try {
            TransferGuard.run(be.getBlockPos(), inertial$motion.blocks(), sub == null, be::assembleOrDisassemble);
        } catch (TransferGuard.Grew grew) {
            primaryAssembler = false; // This branch only occurs in the ground-to-plot call.
            inertial$grew(grew.count);
            return;
        } finally {
            inertial$commit = false;
        }
        if (player != null && (be.isRemoved() || disassembling)) SimStats.INTERACT_WITH_ASSEMBLER.awardTo(player);
        if (be.isRemoved()) {
            inertial$unlock();
        } else if (!disassembling) {
            inertial$reset();
        } else {
            inertial$sync(be.getLevel().getGameTime());
        }
    }

    @Redirect(method = "placeIntoWorld", at = @At(value = "INVOKE",
            target = "Ldev/simulated_team/simulated/util/SimAssemblyHelper;disassembleSubLevel(Lnet/minecraft/world/level/Level;Ldev/ryanhcode/sable/sublevel/SubLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Rotation;Z)V"))
    private void inertial$place(Level level, SubLevel sub, BlockPos anchor, BlockPos goal, Rotation rotation, boolean sound) {
        if (inertial$motion == null || !inertial$pending) return;
        try {
            TransferGuard.run(anchor, inertial$motion.blocks(), false,
                    () -> SimAssemblyHelper.disassembleSubLevel(level, sub, anchor, goal, rotation, sound));
        } catch (TransferGuard.Grew grew) {
            inertial$grew(grew.count);
        }
        // Simulated removes its alignment constraint immediately after this call.
    }

    @Inject(method = "placeIntoWorld", at = @At("RETURN"))
    private void inertial$retireEmptyPlot(CallbackInfo ci) {
        // Sable releases the rigid body during transfer, then ordinarily unregisters the plot next tick.
        // A save in that interval visits the obsolete body. Finish Sable's own removal after alignment cleanup.
        var sub = inertial$reservation;
        if (sub == null || !sub.isRemoved()) return;
        var bounds = sub.getPlot().getBoundingBox();
        if (bounds.maxX() >= bounds.minX()) return;
        var container = SubLevelContainer.getContainer(sub.getLevel());
        if (container != null && container.getSubLevel(sub.getUniqueId()) == sub) {
            container.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
        }
        inertial$unlock();
    }

    @Unique private void inertial$grew(int blocks) {
        inertial$pending = false;
        inertial$unlock();
        inertial$motion.resizeCarryingTravel(blocks);
        if (!inertial$motion.automatic() && !inertial$driving) inertial$motion.release();
        inertial$self().setChanged();
        inertial$sync(inertial$self().getLevel().getGameTime());
    }

    @Unique private void inertial$unlock() {
        if (inertial$reservation != null) TransferGuard.release(inertial$reservation, inertial$self());
        inertial$reservation = null;
    }

    @Unique private void inertial$finishIdle() {
        // Keep a player's live grip when their lever happens to be resting at home.
        UUID owner = inertial$operator;
        boolean driving = inertial$driving;
        inertial$reset();
        inertial$operator = owner;
        inertial$driving = driving;
    }

    @Inject(method = "setParent", at = @At("RETURN"))
    private void inertial$adoptMovedBlock(Level level, CallbackInfo ci) {
        if (level.isClientSide || inertial$motion == null) return;
        if (inertial$motion.assembled() != (Sable.HELPER.getContaining(inertial$self()) != null)) {
            // afterMove runs on the destination block after its source NBT has been copied.
            inertial$clear();
            inertial$self().setChanged();
        }
    }

    @Unique private void inertial$clear() {
        inertial$unlock();
        if (inertial$job != null) inertial$job.cancel();
        inertial$job = null;
        inertial$sized = false;
        inertial$resumeEndpoint = false;
        inertial$pending = false;
        inertial$operator = null;
        inertial$driving = false;
        inertial$motion = null;
        inertial$sentPosition = Double.NaN;
        inertial$sentTarget = Double.NaN;
        inertial$lastSync = Long.MIN_VALUE;
    }

    @Unique private void inertial$reset() {
        inertial$clear();
        var be = inertial$self();
        be.setChanged();
        be.sendData();
    }

    @Unique private void inertial$sync(long now) {
        inertial$lastSync = now;
        inertial$sentPosition = inertial$motion.position();
        inertial$sentTarget = inertial$motion.target();
        inertial$self().sendData();
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void inertial$save(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (inertial$motion == null) return;
        var m = inertial$motion;
        var data = new CompoundTag();
        data.putBoolean("Assembled", m.assembled());
        data.putDouble("Position", m.position());
        data.putDouble("Velocity", m.velocity());
        if (clientPacket) {
            data.putDouble("Target", m.target());
            data.putDouble("Acceleration", m.acceleration());
        } else {
            data.putInt("Blocks", m.blocks());
            data.putBoolean("Deployer", m.automatic());
            data.putInt("Strokes", m.strokes());
            data.putInt("Idle", m.idleTicks());
            data.putBoolean("Aligning", inertial$pending || inertial$resumeEndpoint);
        }
        tag.put("inertialAssembler", data);
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void inertial$load(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        var be = inertial$self();
        if (clientPacket) {
            inertial$hasSample = tag.contains("inertialAssembler");
            if (inertial$hasSample) {
                var data = tag.getCompound("inertialAssembler");
                inertial$samplePos = data.getDouble("Position");
                inertial$sampleSpeed = data.getDouble("Velocity");
                inertial$sampleAccel = data.getDouble("Acceleration");
                inertial$sampleTarget = data.getDouble("Target");
                inertial$sampleTick = be.getLevel() == null ? 0 : be.getLevel().getGameTime();
            } else if (be.getLevel() != null && be.getLevel().isClientSide && !be.isVirtual()) {
                be.clientFlickLeverTo(Sable.HELPER.getContaining(be) != null);
                be.jerkLever();
            }
        } else if (tag.contains("inertialAssembler")) {
            var data = tag.getCompound("inertialAssembler");
            inertial$motion = new LeverMotion(data.getBoolean("Assembled"), data.getInt("Blocks"));
            inertial$motion.restore(data.getDouble("Position"), data.getDouble("Velocity"), data.getBoolean("Deployer"),
                    data.getInt("Strokes"), data.getInt("Idle"));
            inertial$resumeEndpoint = data.getBoolean("Aligning");
            if (inertial$resumeEndpoint && !inertial$motion.automatic()) {
                inertial$motion.drag(1 - inertial$motion.home());
            }
            inertial$sized = false;
        }
    }

    @Inject(method = "getClientAngle", at = @At("HEAD"), cancellable = true)
    private void inertial$angle(float partial, CallbackInfoReturnable<Float> cir) {
        var level = inertial$self().getLevel();
        if (!inertial$hasSample || level == null || inertial$self().isVirtual()) return;
        double age = Math.clamp(level.getGameTime() - inertial$sampleTick + partial, 0.0, 3.0);
        double gap = inertial$sampleTarget - inertial$samplePos;
        double delta = gap == 0 ? 0 : age * (inertial$sampleSpeed + 0.5 * Math.copySign(inertial$sampleAccel, gap) * age);
        if (Math.signum(delta) == Math.signum(gap) && Math.abs(delta) > Math.abs(gap)) delta = gap;
        cir.setReturnValue((float) (45.0 * Math.clamp(inertial$samplePos + delta, 0.0, 1.0)));
    }
}
