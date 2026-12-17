package com.github.dumann089.theatricalextralights.client.colorwheel;

public final class ColorWheelLensColor {
    private ColorWheelLensColor() {}

    public static int resolve(ColorWheelSnapshot snapshot, int fallbackColor) {
        if (snapshot == null || !snapshot.enabled()) return fallbackColor & 0xFFFFFF;
        return snapshot.lensColor();
    }
}
