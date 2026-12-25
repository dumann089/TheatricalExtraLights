package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.items.ShowControl;
import com.github.dumann089.theatricalextralights.items.ShowMasterItem;
import dev.architectury.networking.NetworkManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

/**
 * Cliente → servidor: toca ou para câmeras, mesas de corte e o público do mundo, tudo no mesmo tick. As gravações
 * das câmeras já foram entregues antes (armadas) em {@link CameraPlaybackPacket}.
 */
public class ShowControlPacket {

    private static final int MAX_LIST = 64;

    private final boolean start;
    private final int cameraMode;
    private final int[] cameraIds;
    private final int deskMode;
    private final long[] deskPositions;
    private final boolean crowd;
    private final boolean show;

    public ShowControlPacket(boolean start, int cameraMode, int[] cameraIds, int deskMode, long[] deskPositions,
                             boolean crowd, boolean show) {
        this.start = start;
        this.cameraMode = cameraMode;
        this.cameraIds = cameraIds;
        this.deskMode = deskMode;
        this.deskPositions = deskPositions;
        this.crowd = crowd;
        this.show = show;
    }

    public static ShowControlPacket decode(FriendlyByteBuf buf) {
        boolean start = buf.readBoolean();
        int cameraMode = buf.readByte();
        int cameraCount = Math.min(buf.readVarInt(), MAX_LIST);
        int[] cameraIds = new int[cameraCount];
        for (int i = 0; i < cameraCount; i++) {
            cameraIds[i] = buf.readVarInt();
        }
        int deskMode = buf.readByte();
        int deskCount = Math.min(buf.readVarInt(), MAX_LIST);
        long[] desks = new long[deskCount];
        for (int i = 0; i < deskCount; i++) {
            desks[i] = buf.readLong();
        }
        return new ShowControlPacket(start, cameraMode, cameraIds, deskMode, desks, buf.readBoolean(), buf.readBoolean());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(start);
        buf.writeByte(cameraMode);
        int cameraCount = Math.min(cameraIds.length, MAX_LIST);
        buf.writeVarInt(cameraCount);
        for (int i = 0; i < cameraCount; i++) {
            buf.writeVarInt(cameraIds[i]);
        }
        buf.writeByte(deskMode);
        int deskCount = Math.min(deskPositions.length, MAX_LIST);
        buf.writeVarInt(deskCount);
        for (int i = 0; i < deskCount; i++) {
            buf.writeLong(deskPositions[i]);
        }
        buf.writeBoolean(crowd);
        buf.writeBoolean(show);
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        contextSupplier.get().queue(() -> {
            if (!(contextSupplier.get().getPlayer() instanceof ServerPlayer player)
                    || !ShowMasterItem.isHolding(player)) {
                return;
            }
            ShowControl.Result result = ShowControl.apply(player, start, cameraMode, cameraIds, deskMode,
                    deskPositions, crowd, show);
            player.displayClientMessage(Component.translatable(start ? "tel.showmaster.play" : "tel.showmaster.stop",
                    result.cameras(), result.desks(),
                    Component.translatable(result.crowd() ? "tel.showmaster.yes" : "tel.showmaster.no")), true);
        });
    }
}
