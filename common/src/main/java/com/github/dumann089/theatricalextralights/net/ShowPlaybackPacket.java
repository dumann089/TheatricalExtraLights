
package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.show.ShowPlaybackManager;
import dev.architectury.networking.NetworkManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

public final class ShowPlaybackPacket {
    public static final int CHUNK_BYTES = 16000;

    public enum Action {
        BEGIN,
        CHUNK,
        STOP,
        /** Igual a BEGIN, mas o show só é carregado; quem dispara é o Show Master. */
        BEGIN_ARMED
    }

    private final Action action;
    private final int totalSize;
    private final int totalChunks;
    private final int chunkIndex;
    private final boolean loop;
    private final byte[] data;

    public ShowPlaybackPacket(
            Action action,
            int totalSize,
            int totalChunks,
            int chunkIndex,
            boolean loop,
            byte[] data
    ) {
        this.action = action;
        this.totalSize = totalSize;
        this.totalChunks = totalChunks;
        this.chunkIndex = chunkIndex;
        this.loop = loop;
        this.data = data == null ? new byte[0] : data.clone();
    }

    public static ShowPlaybackPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        int totalSize = buf.readVarInt();
        int totalChunks = buf.readVarInt();
        int chunkIndex = buf.readVarInt();
        boolean loop = buf.readBoolean();
        int length = buf.readVarInt();

        if (length < 0 || length > CHUNK_BYTES || length > buf.readableBytes()) {
            throw new IllegalArgumentException("Invalid show chunk size");
        }

        byte[] data = new byte[length];
        buf.readBytes(data);

        return new ShowPlaybackPacket(
                action,
                totalSize,
                totalChunks,
                chunkIndex,
                loop,
                data
        );
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeVarInt(totalSize);
        buf.writeVarInt(totalChunks);
        buf.writeVarInt(chunkIndex);
        buf.writeBoolean(loop);
        buf.writeVarInt(data.length);
        buf.writeBytes(data);
    }

    public void handle(Supplier<NetworkManager.PacketContext> contextSupplier) {
        NetworkManager.PacketContext context = contextSupplier.get();

        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player)) return;

            switch (action) {
                case BEGIN -> ShowPlaybackManager.beginUpload(
                        player,
                        totalSize,
                        totalChunks,
                        loop,
                        false
                );

                case BEGIN_ARMED -> ShowPlaybackManager.beginUpload(
                        player,
                        totalSize,
                        totalChunks,
                        loop,
                        true
                );

                case CHUNK -> ShowPlaybackManager.acceptChunk(
                        player,
                        chunkIndex,
                        data
                );

                case STOP -> ShowPlaybackManager.stop(player.getUUID());
            }
        });
    }
}