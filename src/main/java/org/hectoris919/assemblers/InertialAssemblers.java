package org.hectoris919.assemblers;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.NotNull;

@Mod("inertial_assemblers")
public final class InertialAssemblers {
    public InertialAssemblers(IEventBus bus) {
        bus.addListener(InertialAssemblers::register);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> StructureSizing.tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> StructureSizing.clear());
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(Drag.TYPE, Drag.CODEC, (input, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer player) || player.isSpectator()
                    || input.value < Drag.HEARTBEAT || input.value > Drag.FULL
                    || !player.canInteractWithBlock(input.pos, 2)) return;
            var level = player.serverLevel();
            if (level.hasChunkAt(input.pos) && level.getBlockEntity(input.pos) instanceof AssemblerControl control) {
                control.inertial$input(player, input.value);
            }
        });
    }

    public record Drag(BlockPos pos, short value) implements CustomPacketPayload {
        public static final int FULL = 10000;
        public static final short HEARTBEAT = -2;
        public static final Type<Drag> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("inertial_assemblers", "drag"));
        public static final StreamCodec<ByteBuf, Drag> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Drag::pos, ByteBufCodecs.SHORT, Drag::value, Drag::new);
        @Override public @NotNull Type<Drag> type() { return TYPE; }
    }
}
