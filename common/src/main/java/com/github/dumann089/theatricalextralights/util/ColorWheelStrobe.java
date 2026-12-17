package com.github.dumann089.theatricalextralights.util;

public final class ColorWheelStrobe {

    private static final float MIN_HZ = 0.5F;
    private static final float MAX_HZ = 10.0F;

    private ColorWheelStrobe() {
    }

    public static float factor(int value, long gameTime) {
        value = Math.max(0, Math.min(255, value));

        if (value <= 0) return 0.0F;
        if (value >= 255) return 1.0F;

        float hz = MIN_HZ + ((value - 1) / 253.0F) * (MAX_HZ - MIN_HZ);
        int period = Math.max(2, Math.round(20.0F / hz));

        long phase = Math.floorMod(gameTime, (long) period);

        return phase < (period + 1) / 2 ? 1.0F : 0.0F;
    }
}