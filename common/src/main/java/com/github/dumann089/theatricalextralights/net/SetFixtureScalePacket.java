
package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import dev.architectury.networking.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Supplier;

public class SetFixtureScalePacket {

    private final BlockPos pos;
    private final float scaleX;
    private final float scaleY;
    private final float scaleZ;

    public SetFixtureScalePacket(BlockPos pos, float scaleX, float scaleY, float scaleZ) {
        this.pos = pos;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
        this.scaleZ = scaleZ;
    }

    public static SetFixtureScalePacket decode(FriendlyByteBuf buf) {
        return new SetFixtureScalePacket(
                buf.readBlockPos(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat()
        );
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeFloat(scaleX);
        buf.writeFloat(scaleY);
        buf.writeFloat(scaleZ);
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        NetworkManager.PacketContext context = contextSupplier.get();

        context.queue(() -> {
            ServerPlayer player = (ServerPlayer) context.getPlayer();

            if (player.distanceToSqr(
                    pos.getX() + 0.5D,
                    pos.getY() + 0.5D,
                    pos.getZ() + 0.5D
            ) > 64.0D) {
                return;
            }

            BlockEntity blockEntity = player.level().getBlockEntity(pos);

            if (!(blockEntity instanceof ExtraLightsLightBlockEntity fixture)) {
                return;
            }

            fixture.setFixtureScale(scaleX, scaleY, scaleZ);
            fixture.syncFixtureScaleToClients();
        });
    }
}