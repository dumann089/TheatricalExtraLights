
package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.client.RollCurtainTextureCache;
import com.github.dumann089.theatricalextralights.util.RollCurtainImageStore;
import com.github.dumann089.theatricalextralights.util.TheatricalNetworkAccess;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.utils.Env;
import dev.architectury.utils.EnvExecutor;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RollCurtainNetwork {
    public static final ResourceLocation UPLOAD_IMAGE =
            new ResourceLocation("theatricalextralights", "roll_curtain_upload");

    public static final ResourceLocation REQUEST_IMAGE =
            new ResourceLocation("theatricalextralights", "roll_curtain_request");

    public static final ResourceLocation IMAGE_DATA =
            new ResourceLocation("theatricalextralights", "roll_curtain_image_data");

    public static final ResourceLocation CONFIGURE =
            new ResourceLocation("theatricalextralights", "roll_curtain_configure");

    public static final ResourceLocation ORDER_IMAGES =
            new ResourceLocation("theatricalextralights", "roll_curtain_order");

    public static final int MAX_IMAGE_BYTES = RollCurtainImageStore.MAX_IMAGE_BYTES;
    public static final int CHUNK_BYTES = 24 * 1024;

    private static final int MAX_CHUNKS =
            (MAX_IMAGE_BYTES + CHUNK_BYTES - 1) / CHUNK_BYTES;

    private static final int MAX_ACTIVE_UPLOADS = 4;
    private static final int MAX_ACTIVE_DOWNLOADS = 8;

    private static final double CONFIG_DISTANCE_SQR = 64.0;
    private static final double IMAGE_DISTANCE_SQR = 256.0 * 256.0;

    private static final long TRANSFER_TIMEOUT_MS = 120_000L;

    /** 2 pieces of 24 KB per tick: about 8 Mbit/s. */
    private static final int CHUNKS_PER_TICK = 2;
    private static final int HOST_CHUNKS_PER_TICK = 200;

    private static final Map<UUID, PendingUpload> SERVER_UPLOADS = new HashMap<>();
    private static final Map<UUID, ImageQueue> SERVER_DOWNLOADS = new HashMap<>();
    private static final Map<UUID, PendingDownload> CLIENT_DOWNLOADS = new HashMap<>();

    private static boolean registered;

    private RollCurtainNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;

        TickEvent.SERVER_POST.register(RollCurtainNetwork::sendWaitingImages);
        PlayerEvent.PLAYER_QUIT.register(player -> {
            SERVER_DOWNLOADS.remove(player.getUUID());
            SERVER_UPLOADS.values().removeIf(upload -> upload.playerId.equals(player.getUUID()));
        });
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            SERVER_DOWNLOADS.clear();
            SERVER_UPLOADS.clear();
        });

        NetworkManager.registerReceiver(
                NetworkManager.Side.C2S,
                UPLOAD_IMAGE,
                (buf, context) -> {
                    UUID transferId = buf.readUUID();
                    BlockPos pos = buf.readBlockPos();
                    String filename = buf.readUtf(128);
                    int totalBytes = buf.readInt();
                    int chunkIndex = buf.readInt();
                    int chunkCount = buf.readInt();
                    byte[] chunk = buf.readByteArray(CHUNK_BYTES);

                    context.queue(() -> {
                        if (context.getPlayer() instanceof ServerPlayer player) {
                            receiveUploadChunk(
                                    player,
                                    transferId,
                                    pos,
                                    filename,
                                    totalBytes,
                                    chunkIndex,
                                    chunkCount,
                                    chunk
                            );
                        }
                    });
                }
        );

        NetworkManager.registerReceiver(
                NetworkManager.Side.C2S,
                REQUEST_IMAGE,
                (buf, context) -> {
                    BlockPos pos = buf.readBlockPos();
                    String filename = buf.readUtf(128);

                    context.queue(() -> {
                        if (context.getPlayer() instanceof ServerPlayer player) {
                            handleImageRequest(player, pos, filename);
                        }
                    });
                }
        );

        NetworkManager.registerReceiver(
                NetworkManager.Side.C2S,
                CONFIGURE,
                (buf, context) -> {
                    BlockPos pos = buf.readBlockPos();
                    float width = buf.readFloat();
                    float height = buf.readFloat();
                    float travelSeconds = buf.readFloat();

                    context.queue(() -> {
                        if (!(context.getPlayer() instanceof ServerPlayer player)) {
                            return;
                        }

                        RollCurtainBlockEntity curtain = getEditableCurtain(player, pos);

                        if (curtain != null) {
                            curtain.applySettings(width, height, travelSeconds);
                        }
                    });
                }
        );

        NetworkManager.registerReceiver(
                NetworkManager.Side.C2S,
                ORDER_IMAGES,
                (buf, context) -> {
                    BlockPos pos = buf.readBlockPos();
                    int count = buf.readVarInt();

                    if (count < 0 || count > RollCurtainBlockEntity.MAX_IMAGES) {
                        return;
                    }

                    List<String> order = new ArrayList<>(count);

                    for (int i = 0; i < count; i++) {
                        order.add(buf.readUtf(128));
                    }

                    context.queue(() -> {
                        if (!(context.getPlayer() instanceof ServerPlayer player)) {
                            return;
                        }

                        RollCurtainBlockEntity curtain = getEditableCurtain(player, pos);

                        if (curtain != null) {
                            curtain.setImageOrder(order);
                        }
                    });
                }
        );

        EnvExecutor.runInEnv(Env.CLIENT, () -> RollCurtainNetwork::registerClientReceivers);
    }

    private static void registerClientReceivers() {
        NetworkManager.registerReceiver(
                NetworkManager.Side.S2C,
                IMAGE_DATA,
                (buf, context) -> {
                    UUID transferId = buf.readUUID();
                    String filename = buf.readUtf(128);
                    int totalBytes = buf.readInt();
                    int chunkIndex = buf.readInt();
                    int chunkCount = buf.readInt();
                    byte[] chunk = buf.readByteArray(CHUNK_BYTES);

                    context.queue(() -> receiveDownloadChunk(
                            transferId,
                            filename,
                            totalBytes,
                            chunkIndex,
                            chunkCount,
                            chunk
                    ));
                }
        );
    }

    private static int expectedChunkCount(int totalBytes) {
        return (totalBytes + CHUNK_BYTES - 1) / CHUNK_BYTES;
    }

    private static int expectedChunkLength(int totalBytes, int chunkIndex) {
        int remaining = totalBytes - chunkIndex * CHUNK_BYTES;
        return Math.min(CHUNK_BYTES, remaining);
    }

    private static void cleanupServerUploads() {
        long now = System.currentTimeMillis();

        Iterator<Map.Entry<UUID, PendingUpload>> iterator =
                SERVER_UPLOADS.entrySet().iterator();

        while (iterator.hasNext()) {
            PendingUpload upload = iterator.next().getValue();

            if (now - upload.lastActivity > TRANSFER_TIMEOUT_MS) {
                iterator.remove();
            }
        }
    }

    private static void cleanupClientDownloads() {
        long now = System.currentTimeMillis();

        Iterator<Map.Entry<UUID, PendingDownload>> iterator =
                CLIENT_DOWNLOADS.entrySet().iterator();

        while (iterator.hasNext()) {
            PendingDownload download = iterator.next().getValue();

            if (now - download.lastActivity > TRANSFER_TIMEOUT_MS) {
                iterator.remove();
                RollCurtainTextureCache.markRequestFailed(download.filename);
            }
        }
    }

    private static void receiveUploadChunk(
            ServerPlayer player,
            UUID transferId,
            BlockPos pos,
            String filename,
            int totalBytes,
            int chunkIndex,
            int chunkCount,
            byte[] chunk
    ) {
        cleanupServerUploads();

        RollCurtainBlockEntity curtain = getEditableCurtain(player, pos);

        if (curtain == null) {
            SERVER_UPLOADS.remove(transferId);
            return;
        }

        if (!RollCurtainBlockEntity.isValidImageName(filename)
                || totalBytes < 8
                || totalBytes > MAX_IMAGE_BYTES
                || chunkCount != expectedChunkCount(totalBytes)
                || chunkCount <= 0
                || chunkCount > MAX_CHUNKS
                || chunkIndex < 0
                || chunkIndex >= chunkCount
                || chunk.length != expectedChunkLength(totalBytes, chunkIndex)) {
            SERVER_UPLOADS.remove(transferId);
            return;
        }

        PendingUpload upload = SERVER_UPLOADS.get(transferId);

        if (upload == null) {
            if (SERVER_UPLOADS.size() >= MAX_ACTIVE_UPLOADS) {
                return;
            }

            upload = new PendingUpload(
                    player.getUUID(),
                    pos.immutable(),
                    filename,
                    totalBytes,
                    chunkCount
            );

            SERVER_UPLOADS.put(transferId, upload);
        } else if (!upload.matches(player, pos, filename, totalBytes, chunkCount)) {
            SERVER_UPLOADS.remove(transferId);
            return;
        }

        upload.lastActivity = System.currentTimeMillis();

        if (upload.chunks[chunkIndex] == null) {
            upload.chunks[chunkIndex] = chunk;
            upload.receivedChunks++;
            upload.receivedBytes += chunk.length;
        }

        if (upload.receivedChunks != upload.chunkCount) {
            return;
        }

        SERVER_UPLOADS.remove(transferId);

        if (upload.receivedBytes != upload.totalBytes) {
            return;
        }

        byte[] completeImage = new byte[upload.totalBytes];
        int offset = 0;

        for (byte[] part : upload.chunks) {
            if (part == null) {
                return;
            }

            System.arraycopy(part, 0, completeImage, offset, part.length);
            offset += part.length;
        }

        MinecraftServer server = player.getServer();

        if (server == null) {
            return;
        }

        if (RollCurtainImageStore.save(server, filename, completeImage)) {
            curtain.addImageFile(filename);
        }
    }

    private static void handleImageRequest(
            ServerPlayer player,
            BlockPos pos,
            String filename
    ) {
        if (!RollCurtainBlockEntity.isValidImageName(filename)) {
            return;
        }

        RollCurtainBlockEntity curtain = getNearbyCurtain(player, pos);

        if (curtain == null || !curtain.getImages().contains(filename)) {
            sendImageFailure(player, filename);
            return;
        }

        MinecraftServer server = player.getServer();

        if (server == null) {
            sendImageFailure(player, filename);
            return;
        }

        SERVER_DOWNLOADS.computeIfAbsent(player.getUUID(), id -> new ImageQueue()).add(filename);
    }

    /** Sends a little of the waiting images at every tick, so that they never fill the connection of a player. */
    private static void sendWaitingImages(MinecraftServer server) {
        Iterator<Map.Entry<UUID, ImageQueue>> iterator = SERVER_DOWNLOADS.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, ImageQueue> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

            if (player == null) {
                iterator.remove();
                continue;
            }

            // The player who hosts the world has no network in between.
            int chunks = server.isSingleplayerOwner(player.getGameProfile())
                    ? HOST_CHUNKS_PER_TICK
                    : CHUNKS_PER_TICK;

            entry.getValue().send(server, player, chunks);

            if (entry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
    }

    private static void sendImageFailure(ServerPlayer player, String filename) {
        FriendlyByteBuf response = new FriendlyByteBuf(Unpooled.buffer());

        response.writeUUID(new UUID(0L, 0L));
        response.writeUtf(filename, 128);
        response.writeInt(0);
        response.writeInt(0);
        response.writeInt(0);
        response.writeByteArray(new byte[0]);

        NetworkManager.sendToPlayer(player, IMAGE_DATA, response);
    }

    private static void sendImageChunk(
            ServerPlayer player,
            UUID transferId,
            String filename,
            byte[] data,
            int index
    ) {
        int start = index * CHUNK_BYTES;
        int end = Math.min(data.length, start + CHUNK_BYTES);

        byte[] chunk = Arrays.copyOfRange(data, start, end);

        FriendlyByteBuf response = new FriendlyByteBuf(Unpooled.buffer());

        response.writeUUID(transferId);
        response.writeUtf(filename, 128);
        response.writeInt(data.length);
        response.writeInt(index);
        response.writeInt(expectedChunkCount(data.length));
        response.writeByteArray(chunk);

        NetworkManager.sendToPlayer(player, IMAGE_DATA, response);
    }

    private static void receiveDownloadChunk(
            UUID transferId,
            String filename,
            int totalBytes,
            int chunkIndex,
            int chunkCount,
            byte[] chunk
    ) {
        cleanupClientDownloads();

        if (!RollCurtainBlockEntity.isValidImageName(filename)) {
            CLIENT_DOWNLOADS.remove(transferId);
            return;
        }

        if (totalBytes == 0 && chunkCount == 0 && chunk.length == 0) {
            if (!transferId.equals(new UUID(0L, 0L))) {
                CLIENT_DOWNLOADS.remove(transferId);
            }

            RollCurtainTextureCache.markRequestFailed(filename);
            return;
        }

        if (totalBytes < 8
                || totalBytes > MAX_IMAGE_BYTES
                || chunkCount != expectedChunkCount(totalBytes)
                || chunkCount <= 0
                || chunkCount > MAX_CHUNKS
                || chunkIndex < 0
                || chunkIndex >= chunkCount
                || chunk.length != expectedChunkLength(totalBytes, chunkIndex)) {
            CLIENT_DOWNLOADS.remove(transferId);
            RollCurtainTextureCache.markRequestFailed(filename);
            return;
        }

        PendingDownload download = CLIENT_DOWNLOADS.get(transferId);

        if (download == null) {
            if (CLIENT_DOWNLOADS.size() >= MAX_ACTIVE_DOWNLOADS) {
                return;
            }

            download = new PendingDownload(filename, totalBytes, chunkCount);
            CLIENT_DOWNLOADS.put(transferId, download);
        } else if (!download.matches(filename, totalBytes, chunkCount)) {
            CLIENT_DOWNLOADS.remove(transferId);
            RollCurtainTextureCache.markRequestFailed(filename);
            return;
        }

        download.lastActivity = System.currentTimeMillis();

        RollCurtainTextureCache.markReceiving(filename);

        if (download.chunks[chunkIndex] == null) {
            download.chunks[chunkIndex] = chunk;
            download.receivedChunks++;
            download.receivedBytes += chunk.length;
        }

        if (download.receivedChunks != download.chunkCount) {
            return;
        }

        CLIENT_DOWNLOADS.remove(transferId);

        if (download.receivedBytes != download.totalBytes) {
            RollCurtainTextureCache.markRequestFailed(filename);
            return;
        }

        byte[] completeImage = new byte[download.totalBytes];
        int offset = 0;

        for (byte[] part : download.chunks) {
            if (part == null) {
                RollCurtainTextureCache.markRequestFailed(filename);
                return;
            }

            System.arraycopy(part, 0, completeImage, offset, part.length);
            offset += part.length;
        }

        RollCurtainTextureCache.acceptImage(filename, completeImage);
    }

    private static RollCurtainBlockEntity getNearbyCurtain(
            ServerPlayer player,
            BlockPos pos
    ) {
        if (player == null || player.isSpectator()) {
            return null;
        }

        if (player.distanceToSqr(
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5
        ) > IMAGE_DISTANCE_SQR) {
            return null;
        }

        BlockEntity blockEntity = player.level().getBlockEntity(pos);

        return blockEntity instanceof RollCurtainBlockEntity curtain
                ? curtain
                : null;
    }

    private static RollCurtainBlockEntity getEditableCurtain(
            ServerPlayer player,
            BlockPos pos
    ) {
        RollCurtainBlockEntity curtain = getNearbyCurtain(player, pos);

        if (curtain == null || player.distanceToSqr(
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5
        ) > CONFIG_DISTANCE_SQR) {
            return null;
        }

        return TheatricalNetworkAccess.canPlayerConfigure(
                player,
                player.level(),
                curtain.getNetworkId()
        ) ? curtain : null;
    }

    public static void uploadImage(BlockPos pos, String filename, byte[] imageData) {
        if (!RollCurtainBlockEntity.isValidImageName(filename)
                || imageData == null
                || imageData.length < 8
                || imageData.length > MAX_IMAGE_BYTES) {
            return;
        }

        UUID transferId = UUID.randomUUID();
        int chunkCount = expectedChunkCount(imageData.length);

        for (int index = 0; index < chunkCount; index++) {
            int start = index * CHUNK_BYTES;
            int end = Math.min(imageData.length, start + CHUNK_BYTES);

            byte[] chunk = Arrays.copyOfRange(imageData, start, end);

            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

            buf.writeUUID(transferId);
            buf.writeBlockPos(pos);
            buf.writeUtf(filename, 128);
            buf.writeInt(imageData.length);
            buf.writeInt(index);
            buf.writeInt(chunkCount);
            buf.writeByteArray(chunk);

            NetworkManager.sendToServer(UPLOAD_IMAGE, buf);
        }
    }

    public static void requestImage(BlockPos pos, String filename) {
        if (!RollCurtainBlockEntity.isValidImageName(filename)) {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBlockPos(pos);
        buf.writeUtf(filename, 128);

        NetworkManager.sendToServer(REQUEST_IMAGE, buf);
    }

    public static void sendConfiguration(
            BlockPos pos,
            float width,
            float height,
            float travelSeconds
    ) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBlockPos(pos);
        buf.writeFloat(width);
        buf.writeFloat(height);
        buf.writeFloat(travelSeconds);

        NetworkManager.sendToServer(CONFIGURE, buf);
    }

    public static void sendImageOrder(BlockPos pos, List<String> images) {
        int count = Math.min(images.size(), RollCurtainBlockEntity.MAX_IMAGES);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBlockPos(pos);
        buf.writeVarInt(count);

        for (int i = 0; i < count; i++) {
            String filename = images.get(i);

            if (!RollCurtainBlockEntity.isValidImageName(filename)) {
                return;
            }

            buf.writeUtf(filename, 128);
        }

        NetworkManager.sendToServer(ORDER_IMAGES, buf);
    }

    public static void clearClientDownloads() {
        CLIENT_DOWNLOADS.clear();
    }

    /** The images that a player waits for, sent one after the other. */
    private static final class ImageQueue {
        private final Set<String> waiting = new LinkedHashSet<>();

        private String filename;
        private UUID transferId;
        private byte[] data;
        private int nextChunk;

        /** An image that is already waiting or on its way is not sent twice. */
        private void add(String name) {
            if (!name.equals(filename)) {
                waiting.add(name);
            }
        }

        private boolean isEmpty() {
            return filename == null && waiting.isEmpty();
        }

        private void send(MinecraftServer server, ServerPlayer player, int chunks) {
            while (chunks > 0 && !isEmpty()) {
                if (filename == null && !startNext(server, player)) {
                    continue;
                }

                sendImageChunk(player, transferId, filename, data, nextChunk++);
                chunks--;

                if (nextChunk == expectedChunkCount(data.length)) {
                    filename = null;
                    data = null;
                }
            }
        }

        private boolean startNext(MinecraftServer server, ServerPlayer player) {
            Iterator<String> names = waiting.iterator();
            String name = names.next();
            names.remove();

            byte[] image = RollCurtainImageStore.read(server, name);

            if (image.length == 0 || image.length > MAX_IMAGE_BYTES) {
                sendImageFailure(player, name);
                return false;
            }

            filename = name;
            data = image;
            transferId = UUID.randomUUID();
            nextChunk = 0;
            return true;
        }
    }

    private static final class PendingUpload {
        private final UUID playerId;
        private final BlockPos pos;
        private final String filename;
        private final int totalBytes;
        private final int chunkCount;
        private final byte[][] chunks;

        private int receivedChunks;
        private int receivedBytes;
        private long lastActivity;

        private PendingUpload(
                UUID playerId,
                BlockPos pos,
                String filename,
                int totalBytes,
                int chunkCount
        ) {
            this.playerId = playerId;
            this.pos = pos;
            this.filename = filename;
            this.totalBytes = totalBytes;
            this.chunkCount = chunkCount;
            this.chunks = new byte[chunkCount][];
            this.lastActivity = System.currentTimeMillis();
        }

        private boolean matches(
                ServerPlayer player,
                BlockPos pos,
                String filename,
                int totalBytes,
                int chunkCount
        ) {
            return playerId.equals(player.getUUID())
                    && this.pos.equals(pos)
                    && this.filename.equals(filename)
                    && this.totalBytes == totalBytes
                    && this.chunkCount == chunkCount;
        }
    }

    private static final class PendingDownload {
        private final String filename;
        private final int totalBytes;
        private final int chunkCount;
        private final byte[][] chunks;

        private int receivedChunks;
        private int receivedBytes;
        private long lastActivity;

        private PendingDownload(String filename, int totalBytes, int chunkCount) {
            this.filename = filename;
            this.totalBytes = totalBytes;
            this.chunkCount = chunkCount;
            this.chunks = new byte[chunkCount][];
            this.lastActivity = System.currentTimeMillis();
        }

        private boolean matches(String filename, int totalBytes, int chunkCount) {
            return this.filename.equals(filename)
                    && this.totalBytes == totalBytes
                    && this.chunkCount == chunkCount;
        }
    }
}
