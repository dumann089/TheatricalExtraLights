package com.github.dumann089.theatricalextralights.fixtures;

public record ColorWheelProfileValues(
        int dimmer,
        int colorWheel,
        int shutterStrobe,
        int focus,
        int pan,
        int tilt,
        int gobo,
        int zoom,
        int goboRotation
) {
    public static ColorWheelProfileValues decode(byte[] values, int slotCount) {
        if (values == null || values.length < 9) {
            throw new IllegalArgumentException("ColorWheel profile requires 9 DMX channels");
        }

        slotCount = Math.max(1, slotCount);

        int[] v = new int[9];

        for (int i = 0; i < 9; i++) {
            v[i] = Byte.toUnsignedInt(values[i]);
        }

        int gobo = slotCount <= 1
                ? 0
                : Math.min(
                slotCount - 1,
                Math.max(0, Math.round((v[6] / 255.0F) * (slotCount - 1)))
        );

        return new ColorWheelProfileValues(
                v[0],
                v[1],
                v[2],
                v[3],
                (int) ((v[4] * 360) / 255.0F) - 180,
                (int) ((v[5] * 270) / 255.0F) - 225,
                gobo,
                v[7],
                v[8]
        );
    }
}