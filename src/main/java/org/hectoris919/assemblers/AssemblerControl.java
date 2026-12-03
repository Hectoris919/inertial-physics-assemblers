package org.hectoris919.assemblers;

import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import net.minecraft.server.level.ServerPlayer;

/** Implemented directly on Simulated's block entity. */
public interface AssemblerControl {
    void inertial$grab(ServerPlayer player);
    void inertial$input(ServerPlayer player, int value);
    void inertial$stroke(DeployerFakePlayer hand);
    boolean inertial$keepContact();
}
