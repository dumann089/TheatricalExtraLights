package com.github.dumann089.theatricalextralights.client.colorwheel;

public final class ColorWheelRenderContext {

    private static final ThreadLocal<ColorWheelSnapshot> CURRENT = new ThreadLocal<>();

    private ColorWheelRenderContext() {
    }

    public static void set(ColorWheelSnapshot snapshot) {
        CURRENT.set(snapshot != null ? snapshot : ColorWheelSnapshot.DISABLED);
    }

    public static ColorWheelSnapshot current() {
        ColorWheelSnapshot snapshot = CURRENT.get();
        return snapshot != null ? snapshot : ColorWheelSnapshot.DISABLED;
    }

    public static void clear() {
        CURRENT.remove();
    }
}