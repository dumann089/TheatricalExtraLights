
package com.github.dumann089.theatricalextralights.client.colorwheel;

public final class ColorWheelGeometry {

    private static final float DMX_RANGE = 256.0F;
    private static final float APERTURE_OFFSET = 1.08F;

    private ColorWheelGeometry() {
    }

    public static ColorWheelSnapshot sample(ColorWheelLayout layout, int dmxValue) {
        return sample(layout, (float) dmxValue);
    }

    public static ColorWheelSnapshot sample(ColorWheelLayout layout, float dmxValue) {
        return sample(layout, dmxValue, -1);
    }

    public static ColorWheelSnapshot sample(
            ColorWheelLayout layout,
            float dmxValue,
            int previousSlot
    ) {
        return sample(
                layout,
                dmxValue,
                previousSlot,
                layout == null ? ColorWheelLayout.Mode.SINGLE : layout.defaultMode()
        );
    }

    public static ColorWheelSnapshot sample(
            ColorWheelLayout layout,
            float dmxValue,
            int previousSlot,
            ColorWheelLayout.Mode mode
    ) {
        if (layout == null || layout.size() == 0) {
            return ColorWheelSnapshot.DISABLED;
        }

        float dmx = clamp(dmxValue, 0.0F, 255.0F);
        ColorWheelLayout.Mode selectedMode =
                mode == null ? layout.defaultMode() : mode;

        int slot = findStableSlot(layout, dmx);

        float radians = (float) Math.toRadians(layout.splitAngleDegrees());
        float normalX = (float) Math.cos(radians);
        float normalY = (float) Math.sin(radians);

        if (selectedMode == ColorWheelLayout.Mode.SINGLE) {
            return ColorWheelSnapshot.single(layout.slot(slot).color());
        }

        if (selectedMode == ColorWheelLayout.Mode.HALF) {
            int colorA = layout.slot(slot).color();
            int colorB = layout.openColor();

            return new ColorWheelSnapshot(
                    true,
                    true,
                    colorA,
                    colorB,
                    colorA,
                    colorB,
                    0.0F,
                    normalX,
                    normalY,
                    0.0F,
                    layout.seamWidth()
            );
        }

        Transition transition = findTransition(layout, dmx);

        if (transition == null) {
            return ColorWheelSnapshot.single(layout.slot(slot).color());
        }

        float progress = smoothstep(transition.progress);
        float offset = APERTURE_OFFSET * (1.0F - 2.0F * progress);

        int colorA = layout.slot(transition.fromSlot).color();
        int colorB = layout.slot(transition.toSlot).color();

        return new ColorWheelSnapshot(
                true,
                true,
                colorA,
                colorB,
                colorA,
                colorB,
                0.0F,
                normalX,
                normalY,
                offset,
                layout.seamWidth()
        );
    }

    public static ColorWheelSnapshot sampleVirtualSlot(
            ColorWheelLayout layout,
            float virtualSlot,
            ColorWheelLayout.Mode mode
    ) {
        if (layout == null || layout.size() == 0) {
            return ColorWheelSnapshot.DISABLED;
        }

        float position = Float.isFinite(virtualSlot) ? virtualSlot : 0.0F;
        float dmx = position / layout.totalWeight() * DMX_RANGE;

        return sample(layout, clamp(dmx, 0.0F, 255.0F), -1, mode);
    }

    public static float virtualSlotForDmx(
            ColorWheelLayout layout,
            float dmxValue
    ) {
        if (layout == null || layout.size() == 0) {
            return 0.0F;
        }

        float dmx = clamp(dmxValue, 0.0F, 255.0F);
        return (dmx / DMX_RANGE) * layout.totalWeight();
    }

    public static ColorWheelSnapshot sampleSlot(
            ColorWheelLayout layout,
            int slotIndex,
            ColorWheelLayout.Mode mode
    ) {
        if (layout == null || layout.size() == 0) {
            return ColorWheelSnapshot.DISABLED;
        }

        int index = Math.floorMod(slotIndex, layout.size());
        int colorA = layout.slot(index).color();

        ColorWheelLayout.Mode selectedMode =
                mode == null ? layout.defaultMode() : mode;

        if (selectedMode == ColorWheelLayout.Mode.HALF) {
            int colorB = layout.openColor();

            return new ColorWheelSnapshot(
                    true,
                    true,
                    colorA,
                    colorB,
                    colorA,
                    colorB,
                    0.0F,
                    1.0F,
                    0.0F,
                    0.0F,
                    layout.seamWidth()
            );
        }

        return ColorWheelSnapshot.single(colorA);
    }

    public static int findSlotIndex(ColorWheelLayout layout, float dmxValue) {
        return findSlotIndex(layout, dmxValue, -1);
    }

    public static int findSlotIndex(
            ColorWheelLayout layout,
            float dmxValue,
            int previousSlot
    ) {
        if (layout == null || layout.size() == 0) {
            return -1;
        }

        return findStableSlot(layout, clamp(dmxValue, 0.0F, 255.0F));
    }

    private static int findStableSlot(ColorWheelLayout layout, float dmx) {
        float position = (dmx / DMX_RANGE) * layout.totalWeight();
        float cumulative = 0.0F;

        for (int i = 0; i < layout.size() - 1; i++) {
            float weight = layout.slot(i).weight();
            float boundary = cumulative + weight * 0.5F;

            if (position < boundary) {
                return i;
            }

            cumulative += weight;
        }

        return layout.size() - 1;
    }

    private static Transition findTransition(ColorWheelLayout layout, float dmx) {
        float configuredWidth = layout.transitionWidthDmx();

        if (configuredWidth <= 0.0F || layout.size() < 2) {
            return null;
        }

        float cumulative = 0.0F;
        float totalWeight = layout.totalWeight();

        for (int i = 1; i < layout.size(); i++) {
            float previousWeight = layout.slot(i - 1).weight();
            float nextWeight = layout.slot(i).weight();

            float boundaryUnits = cumulative + previousWeight * 0.5F;
            float boundaryDmx = boundaryUnits / totalWeight * DMX_RANGE;

            float previousWidth = previousWeight / totalWeight * DMX_RANGE;
            float nextWidth = nextWeight / totalWeight * DMX_RANGE;

            float maxWidth = Math.min(previousWidth, nextWidth) * 0.9F;
            float width = Math.min(configuredWidth, maxWidth);

            if (width <= 0.0F) {
                cumulative += previousWeight;
                continue;
            }

            float start = boundaryDmx - width * 0.5F;
            float end = boundaryDmx + width * 0.5F;

            if (dmx >= start && dmx <= end) {
                float progress = clamp(
                        (dmx - start) / width,
                        0.0F,
                        1.0F
                );

                return new Transition(i - 1, i, progress);
            }

            cumulative += previousWeight;
        }

        return null;
    }

    private static float smoothstep(float value) {
        float t = clamp(value, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return min;
        }

        return Math.max(min, Math.min(max, value));
    }

    private record Transition(
            int fromSlot,
            int toSlot,
            float progress
    ) {
    }
}
