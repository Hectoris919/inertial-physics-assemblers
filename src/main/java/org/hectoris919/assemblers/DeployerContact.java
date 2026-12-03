package org.hectoris919.assemblers;

import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import dev.ryanhcode.sable.Sable;
import dev.simulated_team.simulated.content.blocks.physics_assembler.PhysicsAssemblerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The physical Deployer that delivered a successful use can keep its current detent engaged. */
public interface DeployerContact {
    void inertial$contact(PhysicsAssemblerBlockEntity assembler);

    static void bind(DeployerFakePlayer hand, PhysicsAssemblerBlockEntity assembler) {
        // A fixed Create hand stands just inside the work cell, two blocks along its facing.
        Vec3 look = hand.getLookAngle();
        Direction facing = Direction.getNearest(look.x, look.y, look.z);
        BlockPos source = hand.blockPosition().relative(facing.getOpposite(), 2);
        ServerLevel level = hand.serverLevel();
        if (level.hasChunkAt(source) && level.getBlockEntity(source) instanceof DeployerBlockEntity deployer
                && deployer.getPlayer() == hand) {
            ((DeployerContact) deployer).inertial$contact(assembler);
        }
    }

    static boolean stillAimed(DeployerBlockEntity deployer, PhysicsAssemblerBlockEntity assembler) {
        if (assembler.isRemoved() || assembler.getLevel() != deployer.getLevel()) return false;
        Direction facing = deployer.getBlockState().getValue(DirectionalBlock.FACING);
        BlockPos work = deployer.getBlockPos().relative(facing, 2);
        if (work.equals(assembler.getBlockPos())) return true;
        if (Sable.HELPER.getContaining(deployer) == Sable.HELPER.getContaining(assembler)) return false;
        Vec3 center = deployer.getBlockPos().getCenter();
        Vec3 dir = Vec3.atLowerCornerOf(facing.getNormal());
        var hit = deployer.getLevel().clip(new ClipContext(center.add(dir.scale(1.515625)),
                center.add(dir.scale(2.484375)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, deployer.getPlayer()));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(assembler.getBlockPos());
    }
}
