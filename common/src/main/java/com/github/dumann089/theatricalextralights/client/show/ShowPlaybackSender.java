
package com.github.dumann089.theatricalextralights.client.show;

import com.github.dumann089.theatricalextralights.net.ModNetworkHandler;
import com.github.dumann089.theatricalextralights.net.ShowPlaybackPacket;
import com.github.dumann089.theatricalextralights.show.ShowRecording;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;

@Environment(EnvType.CLIENT)
public final class ShowPlaybackSender {
    private ShowPlaybackSender() {
    }

    public static void play(ShowRecording recording, boolean loop) {
        send(recording, loop, ShowPlaybackPacket.Action.BEGIN);
    }

    /** Carrega o show no servidor sem tocar (Show Master). */
    public static void arm(ShowRecording recording, boolean loop) {
        send(recording, loop, ShowPlaybackPacket.Action.BEGIN_ARMED);
    }

    private static void send(ShowRecording recording, boolean loop, ShowPlaybackPacket.Action begin) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.getConnection() == null) {
            return;
        }

        if (recording == null || !recording.isValid()) {
            message("Invalid show.");
            return;
        }

        try {
            byte[] bytes = recording.toCompressedBytes();

            if (bytes.length <= 0 || bytes.length > ShowRecording.MAX_COMPRESSED_BYTES) {
                message("Show exceeds the transfer limit.");
                return;
            }

            int chunkSize = ShowPlaybackPacket.CHUNK_BYTES;
            int totalChunks = (bytes.length + chunkSize - 1) / chunkSize;

            ModNetworkHandler.CHANNEL.sendToServer(
                    new ShowPlaybackPacket(
                            begin,
                            bytes.length,
                            totalChunks,
                            0,
                            loop,
                            new byte[0]
                    )
            );

            for (int index = 0; index < totalChunks; index++) {
                int offset = index * chunkSize;
                int length = Math.min(chunkSize, bytes.length - offset);

                byte[] chunk = new byte[length];
                System.arraycopy(bytes, offset, chunk, 0, length);

                ModNetworkHandler.CHANNEL.sendToServer(
                        new ShowPlaybackPacket(
                                ShowPlaybackPacket.Action.CHUNK,
                                0,
                                0,
                                index,
                                loop,
                                chunk
                        )
                );
            }
        } catch (IOException e) {
            message("Could not prepare show: " + e.getMessage());
        }
    }

    public static void stop() {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.getConnection() == null) {
            return;
        }

        ModNetworkHandler.CHANNEL.sendToServer(
                new ShowPlaybackPacket(
                        ShowPlaybackPacket.Action.STOP,
                        0,
                        0,
                        0,
                        false,
                        new byte[0]
                )
        );
    }

    private static void message(String text) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(
                    Component.literal(text),
                    false
            );
        }
    }
}