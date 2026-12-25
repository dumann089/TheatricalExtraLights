package com.github.dumann089.theatricalextralights.show;

import com.github.dumann089.theatricalextralights.net.ShowPlaybackPacket;
import com.github.dumann089.theatricalextralights.util.BlockEntitySync;
import com.github.dumann089.theatricalextralights.util.TheatricalNetworkAccess;
import dev.architectury.event.events.common.TickEvent;
import dev.imabad.theatrical.api.dmx.BelongsToNetwork;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.UUID;

public final class ShowPlaybackManager {
    private static final int MAX_FILE_BYTES = ShowRecording.MAX_COMPRESSED_BYTES;
    private static final int MAX_CHUNKS =
            (MAX_FILE_BYTES + ShowPlaybackPacket.CHUNK_BYTES - 1)
                    / ShowPlaybackPacket.CHUNK_BYTES;

    private static final int UPLOAD_TIMEOUT_TICKS = 600;

    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();
    private static final Map<UUID, Playback> PLAYBACKS = new HashMap<>();

    /** Shows já carregados pelo Show Master, esperando o disparo junto com o resto. */
    private static final Map<UUID, Playback> ARMED = new HashMap<>();

    private static boolean registered;

    private ShowPlaybackManager() {
    }

    private static final class Upload {
        final int totalSize;
        final int totalChunks;
        final boolean loop;
        final int createdTick;
        boolean armOnly;
        final byte[][] chunks;

        int receivedCount;
        int receivedBytes;

        Upload(int totalSize, int totalChunks, boolean loop, int createdTick) {
            this.totalSize = totalSize;
            this.totalChunks = totalChunks;
            this.loop = loop;
            this.createdTick = createdTick;
            this.chunks = new byte[totalChunks][];
        }
    }

    private static final class Playback {
        ServerPlayer owner;
        final ServerLevel level;
        final ShowRecording recording;
        final BlockPos[] targets;
        final List<Set<String>> dynamicKeys;
        final boolean loop;

        int currentTick;
        int frameIndex;
        boolean warnedApplyError;

        Playback(
                ServerPlayer owner,
                ServerLevel level,
                ShowRecording recording,
                BlockPos[] targets,
                List<Set<String>> dynamicKeys,
                boolean loop
        ) {
            this.owner = owner;
            this.level = level;
            this.recording = recording;
            this.targets = targets;
            this.dynamicKeys = dynamicKeys;
            this.loop = loop;
        }
    }

    public static void registerEvents() {
        if (registered) return;
        registered = true;
        TickEvent.SERVER_POST.register(ShowPlaybackManager::tick);
    }

    public static void beginUpload(
            ServerPlayer player,
            int totalSize,
            int totalChunks,
            boolean loop,
            boolean armOnly
    ) {
        if (!player.mayBuild()) return;

        int expectedChunks = totalSize <= 0
                ? 0
                : (totalSize + ShowPlaybackPacket.CHUNK_BYTES - 1)
                / ShowPlaybackPacket.CHUNK_BYTES;

        if (totalSize <= 0
                || totalSize > MAX_FILE_BYTES
                || totalChunks <= 0
                || totalChunks > MAX_CHUNKS
                || totalChunks != expectedChunks) {
            message(player, "Invalid show transfer.");
            return;
        }

        Upload upload = new Upload(totalSize, totalChunks, loop, player.getServer().getTickCount());
        upload.armOnly = armOnly;
        UPLOADS.put(player.getUUID(), upload);
    }

    public static void acceptChunk(
            ServerPlayer player,
            int chunkIndex,
            byte[] data
    ) {
        UUID playerId = player.getUUID();
        Upload upload = UPLOADS.get(playerId);

        if (upload == null) return;

        if (!player.mayBuild()) {
            UPLOADS.remove(playerId);
            return;
        }

        if (data == null
                || data.length <= 0
                || data.length > ShowPlaybackPacket.CHUNK_BYTES
                || chunkIndex < 0
                || chunkIndex >= upload.totalChunks) {
            UPLOADS.remove(playerId);
            message(player, "Invalid show chunk.");
            return;
        }

        if (upload.chunks[chunkIndex] != null) return;

        int expectedLength = chunkIndex == upload.totalChunks - 1
                ? upload.totalSize - chunkIndex * ShowPlaybackPacket.CHUNK_BYTES
                : ShowPlaybackPacket.CHUNK_BYTES;

        if (data.length != expectedLength) {
            UPLOADS.remove(playerId);
            message(player, "Invalid show chunk length.");
            return;
        }

        upload.chunks[chunkIndex] = Arrays.copyOf(data, data.length);
        upload.receivedCount++;
        upload.receivedBytes += data.length;

        if (upload.receivedBytes > upload.totalSize) {
            UPLOADS.remove(playerId);
            message(player, "Invalid show size.");
            return;
        }

        if (upload.receivedCount != upload.totalChunks) return;

        UPLOADS.remove(playerId);

        if (upload.receivedBytes != upload.totalSize) {
            message(player, "Incomplete show transfer.");
            return;
        }

        byte[] bytes = new byte[upload.totalSize];
        int offset = 0;

        for (byte[] chunk : upload.chunks) {
            if (chunk == null) {
                message(player, "Incomplete show transfer.");
                return;
            }

            System.arraycopy(chunk, 0, bytes, offset, chunk.length);
            offset += chunk.length;
        }

        try {
            ShowRecording recording = ShowRecording.fromCompressedBytes(bytes);

            if (recording == null || !recording.isValid()) {
                message(player, "Invalid or unsupported show.");
                return;
            }

            startPlayback(player, recording, upload.loop, upload.armOnly);
        } catch (IOException | RuntimeException e) {
            message(player, "Could not read show file.");
        }
    }

    private static void startPlayback(
            ServerPlayer player,
            ShowRecording recording,
            boolean loop,
            boolean armOnly
    ) {
        if (!player.mayBuild()) return;

        UUID ownerId = player.getUUID();
        stop(ownerId);

        boolean hasSavedOrigin = ShowRecordingMetadata.hasOrigin(recording);

        BlockPos origin = hasSavedOrigin
                ? ShowRecordingMetadata.getOrigin(recording)
                : player.blockPosition();

        if (origin == null) {
            message(player, "Show has invalid Stage coordinates.");
            return;
        }

        ServerLevel level = resolveRecordingLevel(
                player,
                recording,
                hasSavedOrigin
        );

        if (level == null) {
            message(player, "The recorded Stage dimension is not available.");
            return;
        }

        BlockPos[] targets = new BlockPos[recording.fixtures.size()];
        int matched = 0;

        for (int index = 0; index < recording.fixtures.size(); index++) {
            ShowRecording.Fixture fixture = recording.fixtures.get(index);

            BlockPos target = origin.offset(
                    fixture.x,
                    fixture.y,
                    fixture.z
            );

            BlockEntity blockEntity = getBlockEntityAt(level, target);

            if (!ShowFixtureStateCodec.isSupported(blockEntity)) {
                continue;
            }

            String currentType = BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getKey(blockEntity.getType())
                    .toString();

            if (!fixture.type.equals(currentType)) continue;

            if (blockEntity instanceof BelongsToNetwork networked) {
                UUID networkId = networked.getNetworkId();

                if (networkId != null
                        && !UUIDUtil.NULL.equals(networkId)
                        && !TheatricalNetworkAccess.canPlayerConfigure(
                        player,
                        level,
                        networkId
                )) {
                    continue;
                }
            }

            targets[index] = target.immutable();
            matched++;
        }

        if (matched == 0) {
            message(
                    player,
                    hasSavedOrigin
                            ? "No compatible fixtures found at the recorded Stage coordinates."
                            : "Legacy show: stand at its original recording position to play it."
            );
            return;
        }

        if (hasFixtureConflict(level, targets)) {
            message(player, "Another show is already controlling one or more fixtures.");
            return;
        }

        List<Set<String>> dynamicKeys = buildDynamicKeys(recording);

        Playback playback = new Playback(
                player,
                level,
                recording,
                targets,
                dynamicKeys,
                loop
        );

        ARMED.put(ownerId, playback);

        if (!armOnly) {
            startArmed(player);
        }
    }

    /** Dispara o show carregado. O Show Master chama no mesmo tick das câmeras, mesas e público. */
    public static boolean startArmed(ServerPlayer player) {
        UUID ownerId = player.getUUID();
        Playback playback = ARMED.remove(ownerId);

        if (playback == null || !player.mayBuild()) return false;

        if (hasFixtureConflict(playback.level, playback.targets)) {
            message(player, "Another show is already controlling one or more fixtures.");
            return false;
        }

        playback.owner = player;
        PLAYBACKS.put(ownerId, playback);
        applyDueFrames(playback);

        long matched = Arrays.stream(playback.targets).filter(java.util.Objects::nonNull).count();
        message(
                player,
                "Playing: " + playback.recording.name
                        + " (" + matched + "/" + playback.recording.fixtures.size()
                        + " fixtures)"
        );
        return true;
    }

    private static ServerLevel resolveRecordingLevel(
            ServerPlayer player,
            ShowRecording recording,
            boolean hasSavedOrigin
    ) {
        if (!hasSavedOrigin) {
            return player.serverLevel();
        }

        String dimension = ShowRecordingMetadata.getDimension(recording);

        if (dimension == null || dimension.isBlank()) {
            return player.serverLevel();
        }

        ResourceLocation location = ResourceLocation.tryParse(dimension);
        if (location == null) return null;

        ResourceKey<Level> dimensionKey =
                ResourceKey.create(Registries.DIMENSION, location);

        return player.getServer().getLevel(dimensionKey);
    }

    private static BlockEntity getBlockEntityAt(
            ServerLevel level,
            BlockPos pos
    ) {
        try {
            ChunkPos chunkPos = new ChunkPos(pos);

            level.getChunkSource().getChunk(
                    chunkPos.x,
                    chunkPos.z,
                    ChunkStatus.FULL,
                    true
            );

            return level.getBlockEntity(pos);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static List<Set<String>> buildDynamicKeys(
            ShowRecording recording
    ) {
        List<Set<String>> keys = new ArrayList<>(recording.fixtures.size());

        for (int i = 0; i < recording.fixtures.size(); i++) {
            keys.add(new HashSet<>());
        }

        for (ShowRecording.Frame frame : recording.frames) {
            for (ShowRecording.State state : frame.states) {
                if (state.fixtureIndex < 0
                        || state.fixtureIndex >= keys.size()) {
                    continue;
                }

                String type = recording.fixtures
                        .get(state.fixtureIndex)
                        .type;

                keys.get(state.fixtureIndex).addAll(
                        ShowFixtureStateCodec.recordableKeys(
                                type,
                                state.data
                        )
                );
            }
        }

        List<Set<String>> result = new ArrayList<>(keys.size());

        for (Set<String> keySet : keys) {
            result.add(Set.copyOf(keySet));
        }

        return result;
    }

    private static boolean hasFixtureConflict(
            ServerLevel level,
            BlockPos[] requested
    ) {
        Set<BlockPos> positions = new HashSet<>();

        for (BlockPos pos : requested) {
            if (pos != null) positions.add(pos);
        }

        for (Playback active : PLAYBACKS.values()) {
            if (active.level != level) continue;

            for (BlockPos target : active.targets) {
                if (target != null && positions.contains(target)) {
                    return true;
                }
            }
        }

        return false;
    }

    public static void stop(UUID playerId) {
        if (playerId == null) return;

        PLAYBACKS.remove(playerId);
        ARMED.remove(playerId);
        UPLOADS.remove(playerId);
        ShowFixturePlaybackLock.release(playerId);
    }

    private static void tick(MinecraftServer server) {
        int serverTick = server.getTickCount();

        UPLOADS.entrySet().removeIf(entry ->
                serverTick - entry.getValue().createdTick > UPLOAD_TIMEOUT_TICKS
        );

        Iterator<Map.Entry<UUID, Playback>> iterator =
                PLAYBACKS.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Playback> entry = iterator.next();
            UUID ownerId = entry.getKey();
            Playback playback = entry.getValue();

            ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);

            if (owner == null) {
                ARMED.remove(ownerId);
                iterator.remove();
                ShowFixturePlaybackLock.release(ownerId);
                continue;
            }

            playback.owner = owner;
            playback.currentTick++;

            applyDueFrames(playback);

            if (playback.currentTick >= playback.recording.durationTicks
                    && playback.frameIndex >= playback.recording.frames.size()) {
                if (playback.loop) {
                    playback.currentTick = 0;
                    playback.frameIndex = 0;
                    applyDueFrames(playback);
                } else {
                    iterator.remove();
                    ShowFixturePlaybackLock.release(ownerId);
                    message(owner, "Show finished.");
                }
            }
        }
    }

    private static void applyDueFrames(Playback playback) {
        while (playback.frameIndex < playback.recording.frames.size()) {
            ShowRecording.Frame frame =
                    playback.recording.frames.get(playback.frameIndex);

            if (frame.tick > playback.currentTick) break;

            for (ShowRecording.State state : frame.states) {
                int index = state.fixtureIndex;

                if (index < 0 || index >= playback.targets.length) continue;

                BlockPos pos = playback.targets[index];
                if (pos == null) continue;

                BlockEntity blockEntity = getBlockEntityAt(playback.level, pos);

                if (!ShowFixtureStateCodec.isSupported(blockEntity)) {
                    continue;
                }

                ShowRecording.Fixture fixture =
                        playback.recording.fixtures.get(index);

                String currentType = BuiltInRegistries.BLOCK_ENTITY_TYPE
                        .getKey(blockEntity.getType())
                        .toString();

                if (!fixture.type.equals(currentType)) continue;

                try {
                    CompoundTag merged =
                            ShowFixtureStateCodec.mergeForPlayback(
                                    blockEntity,
                                    state.data,
                                    playback.dynamicKeys.get(index)
                            );

                    ShowFixturePlaybackLock.apply(
                            blockEntity,
                            merged,
                            playback.owner.getUUID()
                    );

                    blockEntity.setChanged();
                    BlockEntitySync.sendData(blockEntity);
                } catch (RuntimeException e) {
                    if (!playback.warnedApplyError) {
                        playback.warnedApplyError = true;
                        message(
                                playback.owner,
                                "Some fixture states could not be applied."
                        );
                    }
                }
            }

            playback.frameIndex++;
        }
    }

    private static void message(ServerPlayer player, String text) {
        player.displayClientMessage(
                Component.literal(text),
                false
        );
    }
}