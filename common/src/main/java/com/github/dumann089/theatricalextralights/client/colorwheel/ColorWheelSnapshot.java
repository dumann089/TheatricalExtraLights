package com.github.dumann089.theatricalextralights.client.colorwheel;

public record ColorWheelSnapshot(
        boolean enabled,
        boolean split,
        int colorA,
        int colorB,
        int nextColorA,
        int nextColorB,
        float blend,
        float normalX,
        float normalY,
        float offset,
        float seamWidth
) {
    public static final ColorWheelSnapshot DISABLED = new ColorWheelSnapshot(
            false, false, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF,
            0.0F, 1.0F, 0.0F, 0.0F, 0.008F
    );

    public ColorWheelSnapshot(
            boolean enabled,
            boolean split,
            int colorA,
            int colorB,
            float normalX,
            float normalY,
            float offset,
            float seamWidth
    ) {
        this(enabled, split, colorA, colorB, colorA, colorB, 0.0F,
                normalX, normalY, offset, seamWidth);
    }

    public ColorWheelSnapshot {
        colorA &= 0xFFFFFF;
        colorB &= 0xFFFFFF;
        nextColorA &= 0xFFFFFF;
        nextColorB &= 0xFFFFFF;
        if (!Float.isFinite(blend)) blend = 0.0F;
        blend = clamp(blend, 0.0F, 1.0F);
        if (!Float.isFinite(normalX)) normalX = 1.0F;
        if (!Float.isFinite(normalY)) normalY = 0.0F;
        if (!Float.isFinite(offset)) offset = 0.0F;
        if (!Float.isFinite(seamWidth) || seamWidth < 0.0F) seamWidth = 0.0F;
    }

    public static ColorWheelSnapshot single(int color) {
        int c = color & 0xFFFFFF;
        return new ColorWheelSnapshot(true, false, c, c, c, c,
                0.0F, 1.0F, 0.0F, 0.0F, 0.0F);
    }

    public int effectiveColor() {
        return mixRgb(colorA, nextColorA, blend);
    }

    /** Average visible aperture color, used by the physical lens and its glow. */
    public int lensColor() {
        int a = mixRgb(colorA, nextColorA, blend);
        if (!enabled || !split) return a;

        int b = mixRgb(colorB, nextColorB, blend);
        float boundary = clamp(offset, -1.0F, 1.0F);
        float bCoverage;
        if (offset <= -1.0F) {
            bCoverage = 1.0F;
        } else if (offset >= 1.0F) {
            bCoverage = 0.0F;
        } else {
            bCoverage = (float) ((Math.acos(boundary)
                    - boundary * Math.sqrt(Math.max(0.0F, 1.0F - boundary * boundary))) / Math.PI);
        }
        return mixRgb(a, b, bCoverage);
    }

    public static int mixRgb(int from, int to, float amount) {
        float t = clamp(amount, 0.0F, 1.0F);
        int r = Math.round(((from >> 16) & 255) * (1.0F - t) + ((to >> 16) & 255) * t);
        int g = Math.round(((from >> 8) & 255) * (1.0F - t) + ((to >> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0F - t) + (to & 255) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
