
package com.github.dumann089.theatricalextralights.show;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.HashSet;
import java.util.Set;

public final class ShowStateCodec {
    private static final Set<String> PRESERVED_KEYS = Set.of(
            "id", "x", "y", "z",
            "network", "channelCount", "channelStartPoint",
            "dmxUniverse", "deviceId", "activePersonality",
            "MountOffsetX", "MountOffsetY", "MountOffsetZ",
            "MountYaw", "MountPitch", "MountRoll",
            "GoboFieldAngle",
            "TrackedEntity", "TrackedPan", "TrackedTilt",
            "Armed", "EmergencyStop",
            "DacId", "ScanHalfAngle", "ProjectionScale",
            "resolution", "smoothing", "activePixels"
    );

    private static final Set<String> VOLATILE_KEYS = Set.of(
            "timer", "distance"
    );

    private ShowStateCodec() {
    }

    public static CompoundTag capture(ExtraLightsLightBlockEntity light) {
        CompoundTag result = light.getUpdateTag().copy();

        for (String key : PRESERVED_KEYS) {
            result.remove(key);
        }

        for (String key : VOLATILE_KEYS) {
            result.remove(key);
        }

        return result;
    }

    public static Set<String> recordableKeys(CompoundTag tag) {
        Set<String> result = new HashSet<>();

        for (String key : tag.getAllKeys()) {
            if (!PRESERVED_KEYS.contains(key) && !VOLATILE_KEYS.contains(key)) {
                result.add(key);
            }
        }

        return result;
    }

    public static CompoundTag mergeForPlayback(
            ExtraLightsLightBlockEntity light,
            CompoundTag recorded,
            Set<String> dynamicKeys
    ) {
        CompoundTag merged = light.getUpdateTag().copy();

        for (String key : dynamicKeys) {
            merged.remove(key);
        }

        for (String key : recorded.getAllKeys()) {
            if (PRESERVED_KEYS.contains(key) || VOLATILE_KEYS.contains(key)) continue;

            Tag value = recorded.get(key);

            if (value != null) {
                merged.put(key, value.copy());
            }
        }

        return merged;
    }
}