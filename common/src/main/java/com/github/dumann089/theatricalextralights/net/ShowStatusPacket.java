package com.github.dumann089.theatricalextralights.net;

import dev.architectury.networking.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Servidor → cliente: mesas de corte carregadas e estado da sequência do público, para o menu do Show Master. */
public class ShowStatusPacket {

    private static final int MAX_DESKS = 64;

    /** Preenchido pelo cliente: entrega o estado à tela aberta (o pacote fica em código comum). */
    public static volatile Consumer<ShowStatusPacket> clientHook;

    public record Desk(BlockPos pos, int steps, boolean playing) {
    }

    public final List<Desk> desks;
    public final int crowdSteps;
    public final boolean crowdPlaying;
    public final boolean crowdAllowed;

    public ShowStatusPacket(List<Desk> desks, int crowdSteps, boolean crowdPlaying, boolean crowdAllowed) {
        this.desks = desks;
        this.crowdSteps = crowdSteps;
        this.crowdPlaying = crowdPlaying;
        this.crowdAllowed = crowdAllowed;
    }

    public static ShowStatusPacket decode(FriendlyByteBuf buf) {
        int count = Math.min(buf.readVarInt(), MAX_DESKS);
        List<Desk> desks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            desks.add(new Desk(buf.readBlockPos(), buf.readVarInt(), buf.readBoolean()));
        }
        return new ShowStatusPacket(desks, buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
    }

    public void encode(FriendlyByteBuf buf) {
        int count = Math.min(desks.size(), MAX_DESKS);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Desk desk = desks.get(i);
            buf.writeBlockPos(desk.pos());
            buf.writeVarInt(desk.steps());
            buf.writeBoolean(desk.playing());
        }
        buf.writeVarInt(crowdSteps);
        buf.writeBoolean(crowdPlaying);
        buf.writeBoolean(crowdAllowed);
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        contextSupplier.get().queue(() -> {
            Consumer<ShowStatusPacket> hook = clientHook;
            if (hook != null) {
                hook.accept(this);
            }
        });
    }
}
