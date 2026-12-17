package com.github.dumann089.theatricalextralights.show;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Set;

public final class ShowRecordingMetadata {
    public static final String HAS_ORIGIN = "TEL_ShowHasOrigin";
    public static final String ORIGIN_X = "TEL_ShowOriginX";
    public static final String ORIGIN_Y = "TEL_ShowOriginY";
    public static final String ORIGIN_Z = "TEL_ShowOriginZ";
    public static final String DIMENSION = "TEL_ShowDimension";

    private ShowRecordingMetadata() {
    }

    public static void writeOrigin(
            ShowRecording.Frame frame,
            BlockPos origin,
            String dimension
    ) {
        if (frame == null || frame.states.isEmpty() || origin == null) return;

        CompoundTag data = frame.states.get(0).data;
        data.putBoolean(HAS_ORIGIN, true);
        data.putInt(ORIGIN_X, origin.getX());
        data.putInt(ORIGIN_Y, origin.getY());
        data.putInt(ORIGIN_Z, origin.getZ());
        data.putString(DIMENSION, dimension == null ? "" : dimension);
    }

    public static CompoundTag find(ShowRecording recording) {
        if (recording == null || recording.frames.isEmpty()) return null;

        for (ShowRecording.State state : recording.frames.get(0).states) {
            if (state.fixtureIndex == 0 && state.data.contains(HAS_ORIGIN)) {
                return state.data;
            }
        }

        return null;
    }

    public static boolean hasOrigin(ShowRecording recording) {
        CompoundTag data = find(recording);
        return data != null && data.getBoolean(HAS_ORIGIN);
    }

    public static BlockPos getOrigin(ShowRecording recording) {
        CompoundTag data = find(recording);
        if (data == null || !data.getBoolean(HAS_ORIGIN)) return null;

        return new BlockPos(
                data.getInt(ORIGIN_X),
                data.getInt(ORIGIN_Y),
                data.getInt(ORIGIN_Z)
        );
    }

    public static String getDimension(ShowRecording recording) {
        CompoundTag data = find(recording);
        return data == null ? "" : data.getString(DIMENSION);
    }

    public static void removeFrom(Set<String> keys) {
        keys.remove(HAS_ORIGIN);
        keys.remove(ORIGIN_X);
        keys.remove(ORIGIN_Y);
        keys.remove(ORIGIN_Z);
        keys.remove(DIMENSION);
    }
}