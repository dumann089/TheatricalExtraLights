package com.github.dumann089.theatricalextralights.show;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.github.dumann089.theatricalextralights.mixin.show.ShowRedstoneInterfaceAccessor;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.HashSet;
import java.util.Set;

public final class ShowFixtureStateCodec {
    public static final String REDSTONE_OUTPUT = "TEL_ShowRedstoneOutput";

    private static final Set<String> THEATRICAL_PRESERVED_KEYS = Set.of(
            "id",
            "x",
            "y",
            "z",
            "distance",
            "timer",
            "channelCount",
            "channelStartPoint",
            "dmxUniverse",
            "deviceId",
            "network",
            "networkId",
            "universe",
            "channelStart",
            "activePersonality"
    );

    private ShowFixtureStateCodec() {
    }

    public static boolean isSupported(BlockEntity blockEntity) {
        return blockEntity instanceof BaseLightBlockEntity
                || blockEntity instanceof RedstoneInterfaceBlockEntity;
    }

    public static CompoundTag capture(BlockEntity blockEntity) {
        if (blockEntity instanceof ExtraLightsLightBlockEntity fixture) {
            return ShowStateCodec.capture(fixture);
        }

        if (blockEntity instanceof RedstoneInterfaceBlockEntity) {
            CompoundTag result = new CompoundTag();
            result.putInt(
                    REDSTONE_OUTPUT,
                    ((ShowRedstoneInterfaceAccessor) blockEntity)
                            .theatrical$getRedstoneOutput()
            );
            return result;
        }

        if (blockEntity instanceof BaseLightBlockEntity light) {
            CompoundTag source = light.getUpdateTag();
            CompoundTag result = new CompoundTag();

            for (String key : source.getAllKeys()) {
                if (THEATRICAL_PRESERVED_KEYS.contains(key)) continue;
                result.put(key, source.get(key).copy());
            }

            return result;
        }

        return null;
    }

    public static Set<String> recordableKeys(String type, CompoundTag data) {
        if (type == null || data == null) return Set.of();

        if (type.endsWith(":redstone_interface")) {
            return data.contains(REDSTONE_OUTPUT)
                    ? Set.of(REDSTONE_OUTPUT)
                    : Set.of();
        }

        if (type.startsWith("theatrical:")) {
            Set<String> keys = new HashSet<>();

            for (String key : data.getAllKeys()) {
                if (!THEATRICAL_PRESERVED_KEYS.contains(key)) {
                    keys.add(key);
                }
            }

            ShowRecordingMetadata.removeFrom(keys);
            return Set.copyOf(keys);
        }

        Set<String> keys = new HashSet<>(
                ShowStateCodec.recordableKeys(data)
        );

        ShowRecordingMetadata.removeFrom(keys);
        return Set.copyOf(keys);
    }

    public static CompoundTag mergeForPlayback(
            BlockEntity blockEntity,
            CompoundTag recorded,
            Set<String> dynamicKeys
    ) {
        if (blockEntity instanceof ExtraLightsLightBlockEntity fixture) {
            return ShowStateCodec.mergeForPlayback(
                    fixture,
                    recorded,
                    dynamicKeys
            );
        }

        CompoundTag merged = blockEntity.getUpdateTag();

        if (blockEntity instanceof RedstoneInterfaceBlockEntity) {
            merged.putInt(
                    REDSTONE_OUTPUT,
                    ((ShowRedstoneInterfaceAccessor) blockEntity)
                            .theatrical$getRedstoneOutput()
            );
        }

        for (String key : dynamicKeys) {
            merged.remove(key);

            if (recorded.contains(key)) {
                merged.put(key, recorded.get(key).copy());
            }
        }

        return merged;
    }
}