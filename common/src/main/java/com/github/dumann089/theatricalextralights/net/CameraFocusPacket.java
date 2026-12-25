package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.entities.BroadcastCameraEntity;
import com.github.dumann089.theatricalextralights.entities.CameraFocus;
import dev.architectury.networking.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.function.Supplier;

/** Cliente → servidor: o operador mudou o foco ou a abertura da câmera. */
public class CameraFocusPacket {

    private final int cameraId;
    private final CameraFocus focus;

    public CameraFocusPacket(int cameraId, CameraFocus focus) {
        this.cameraId = cameraId;
        this.focus = focus;
    }

    public static CameraFocusPacket decode(FriendlyByteBuf buf) {
        int cameraId = buf.readVarInt();
        int target = buf.readInt();
        BlockPos point = buf.readBoolean() ? buf.readBlockPos() : null;
        return new CameraFocusPacket(cameraId, new CameraFocus(target, point, buf.readFloat(), buf.readFloat()));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(cameraId);
        buf.writeInt(focus.entityId());
        buf.writeBoolean(focus.point() != null);
        if (focus.point() != null) {
            buf.writeBlockPos(focus.point());
        }
        buf.writeFloat(focus.distance());
        buf.writeFloat(focus.aperture());
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        contextSupplier.get().queue(() -> {
            if (!(contextSupplier.get().getPlayer() instanceof ServerPlayer player)) {
                return;
            }
            Entity entity = player.level().getEntity(cameraId);
            // Só quem está operando a câmera mexe no foco dela.
            if (entity instanceof BroadcastCameraEntity camera && player.getVehicle() == camera) {
                camera.setFocus(focus);
            }
        });
    }
}
