package com.github.dumann089.theatricalextralights.show;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class ShowRecorder {
    public static final int STAGE_RADIUS = 96;

    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean recording;
    private static long startGameTime;
    private static String recordingDimension = "";
    private static ShowRecording current;

    private static final List<TrackedFixture> tracked = new ArrayList<>();

    private ShowRecorder() {
    }

    private static final class TrackedFixture {
        final BlockPos position;
        final String type;
        CompoundTag previous;

        TrackedFixture(BlockPos position, String type, CompoundTag previous) {
            this.position = position.immutable();
            this.type = type;
            this.previous = previous.copy();
        }
    }

    public static boolean isRecording() {
        return recording;
    }

    public static String getRecordingName() {
        return current == null ? "" : current.name;
    }

    public static int getFixtureCount() {
        return tracked.size();
    }

    public static int getElapsedTicks() {
        Minecraft minecraft = Minecraft.getInstance();

        if (!recording || current == null || minecraft.level == null) {
            return 0;
        }

        long elapsed = minecraft.level.getGameTime() - startGameTime;

        return Math.max(0, Math.min(
                (int) Math.min(Integer.MAX_VALUE, elapsed),
                ShowRecording.MAX_DURATION_TICKS
        ));
    }

    public static boolean start(Minecraft minecraft, String requestedName) {
        if (recording || minecraft.level == null || minecraft.player == null) {
            return false;
        }

        ClientLevel level = minecraft.level;
        BlockPos origin = minecraft.player.blockPosition();

        List<BlockEntity> found = new ArrayList<>();

        int minChunkX = (origin.getX() - STAGE_RADIUS) >> 4;
        int maxChunkX = (origin.getX() + STAGE_RADIUS) >> 4;
        int minChunkZ = (origin.getZ() - STAGE_RADIUS) >> 4;
        int maxChunkZ = (origin.getZ() + STAGE_RADIUS) >> 4;

        long radiusSquared = (long) STAGE_RADIUS * STAGE_RADIUS;

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                ChunkAccess access = level.getChunkSource().getChunk(
                        chunkX,
                        chunkZ,
                        ChunkStatus.FULL,
                        false
                );

                if (!(access instanceof LevelChunk chunk)) continue;

                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!ShowFixtureStateCodec.isSupported(blockEntity)) {
                        continue;
                    }

                    BlockPos pos = blockEntity.getBlockPos();

                    long dx = (long) pos.getX() - origin.getX();
                    long dy = (long) pos.getY() - origin.getY();
                    long dz = (long) pos.getZ() - origin.getZ();

                    if (dx * dx + dz * dz > radiusSquared) continue;
                    if (Math.abs(dy) > STAGE_RADIUS) continue;

                    if (BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType()) == null) {
                        continue;
                    }

                    found.add(blockEntity);
                }
            }
        }

        if (found.isEmpty()) {
            return false;
        }

        found.sort(Comparator.comparingLong(
                blockEntity -> blockEntity.getBlockPos().asLong()
        ));

        ShowRecording newRecording = new ShowRecording();

        String cleanName = requestedName == null || requestedName.isBlank()
                ? "Show"
                : requestedName.trim();

        if (cleanName.length() > 48) {
            cleanName = cleanName.substring(0, 48).trim();
        }

        newRecording.name = cleanName;

        ShowRecording.Frame initialFrame = new ShowRecording.Frame(0);
        List<TrackedFixture> newTracked = new ArrayList<>();

        for (int index = 0; index < found.size(); index++) {
            BlockEntity blockEntity = found.get(index);
            BlockPos pos = blockEntity.getBlockPos();

            String type = BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getKey(blockEntity.getType())
                    .toString();

            CompoundTag snapshot = ShowFixtureStateCodec.capture(blockEntity);

            if (snapshot == null) continue;

            newRecording.fixtures.add(new ShowRecording.Fixture(
                    pos.getX() - origin.getX(),
                    pos.getY() - origin.getY(),
                    pos.getZ() - origin.getZ(),
                    type
            ));

            int fixtureIndex = newRecording.fixtures.size() - 1;

            initialFrame.states.add(
                    new ShowRecording.State(fixtureIndex, snapshot)
            );

            newTracked.add(new TrackedFixture(pos, type, snapshot));
        }

        if (newTracked.isEmpty()) return false;

        ShowRecordingMetadata.writeOrigin(
                initialFrame,
                origin,
                level.dimension().location().toString()
        );

        newRecording.frames.add(initialFrame);
        newRecording.durationTicks = 1;

        current = newRecording;
        tracked.clear();
        tracked.addAll(newTracked);

        startGameTime = level.getGameTime();
        recordingDimension = level.dimension().location().toString();
        recording = true;

        return true;
    }

    public static void tick(Minecraft minecraft) {
        if (!recording || current == null) return;

        if (minecraft.level == null || minecraft.player == null) {
            stopAndSave();
            return;
        }

        String dimension = minecraft.level.dimension().location().toString();

        if (!recordingDimension.equals(dimension)) {
            stopAndSave();
            return;
        }

        long elapsedLong = minecraft.level.getGameTime() - startGameTime;

        if (elapsedLong <= 0) return;

        int elapsed = (int) Math.min(
                elapsedLong,
                ShowRecording.MAX_DURATION_TICKS
        );

        ShowRecording.Frame frame = new ShowRecording.Frame(elapsed);

        for (int index = 0; index < tracked.size(); index++) {
            TrackedFixture fixture = tracked.get(index);

            BlockEntity blockEntity =
                    minecraft.level.getBlockEntity(fixture.position);

            if (!ShowFixtureStateCodec.isSupported(blockEntity)) {
                continue;
            }

            String currentType = BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getKey(blockEntity.getType())
                    .toString();

            if (!fixture.type.equals(currentType)) continue;

            CompoundTag snapshot = ShowFixtureStateCodec.capture(blockEntity);

            if (snapshot == null) continue;

            if (!snapshot.equals(fixture.previous)) {
                frame.states.add(
                        new ShowRecording.State(index, snapshot)
                );

                fixture.previous = snapshot.copy();
            }
        }

        if (!frame.states.isEmpty()) {
            current.frames.add(frame);
        }

        current.durationTicks = elapsed;

        if (elapsed >= ShowRecording.MAX_DURATION_TICKS) {
            stopAndSave();
        }
    }

    public static ShowRecording stop() {
        if (!recording || current == null) return null;

        int elapsed = getElapsedTicks();

        current.durationTicks = Math.max(
                current.durationTicks,
                Math.max(1, elapsed)
        );

        current.durationTicks = Math.min(
                current.durationTicks,
                ShowRecording.MAX_DURATION_TICKS
        );

        ShowRecording result = current;

        current = null;
        tracked.clear();
        recording = false;
        recordingDimension = "";

        return result;
    }

    public static void stopAndSave() {
        ShowRecording result = stop();

        if (result == null) return;

        try {
            ShowRecordingStore.save(result);

            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.literal("Show saved: " + result.name),
                        false
                );
            }
        } catch (IOException e) {
            LOGGER.error("Could not save show recording", e);

            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.literal("Could not save show: " + e.getMessage()),
                        false
                );
            }
        }
    }
}