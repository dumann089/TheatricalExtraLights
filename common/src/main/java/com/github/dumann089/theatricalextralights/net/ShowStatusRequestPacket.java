package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.blockentities.VideoSwitcherBlockEntity;
import com.github.dumann089.theatricalextralights.crowd.CrowdNet;
import com.github.dumann089.theatricalextralights.crowd.CrowdSequence;
import com.github.dumann089.theatricalextralights.items.ShowMasterItem;
import dev.architectury.networking.NetworkManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Cliente → servidor: pede o estado das mesas de corte e do público para o menu do Show Master. */
public class ShowStatusRequestPacket {

    public ShowStatusRequestPacket() {
    }

    public static ShowStatusRequestPacket decode(FriendlyByteBuf buf) {
        return new ShowStatusRequestPacket();
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        contextSupplier.get().queue(() -> {
            if (!(contextSupplier.get().getPlayer() instanceof ServerPlayer player)
                    || !ShowMasterItem.isHolding(player)) {
                return;
            }
            List<ShowStatusPacket.Desk> desks = new ArrayList<>();
            for (VideoSwitcherBlockEntity desk : VideoSwitcherBlockEntity.loadedIn(player.serverLevel())) {
                desks.add(new ShowStatusPacket.Desk(desk.getBlockPos(), desk.getSequenceSize(), desk.isPlaying()));
            }
            CrowdSequence.Status crowd = CrowdNet.sequenceStatus(player.server);
            ModNetworkHandler.CHANNEL.sendToPlayer(player, new ShowStatusPacket(
                    desks, crowd.steps, crowd.playing, CrowdNet.canControlSequence(player)));
        });
    }
}
