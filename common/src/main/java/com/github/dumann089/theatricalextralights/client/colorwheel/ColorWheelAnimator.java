package com.github.dumann089.theatricalextralights.client.colorwheel;

public final class ColorWheelAnimator {
    public static volatile long TRANSITION_DURATION_MS = 280L;
    public static volatile boolean SHORTEST_PATH = false;

    private float dmxValue;
    private int targetPhysicalSlot = -1;
    private float currentVirtualSlot;
    private float targetVirtualSlot;
    private long startTimeNanos;
    private long durationNanos;
    private boolean initialized;
    private boolean transitioning;
    private ColorWheelLayout activeLayout;

    public ColorWheelAnimator() {
        this(0.0F);
    }

    public ColorWheelAnimator(float initialDmxValue) {
        updateTarget(initialDmxValue);
    }

    public synchronized void updateTarget(int dmxValue) {
        updateTarget((float) dmxValue);
    }

    public synchronized void updateTarget(float dmxValue) {
        if (!Float.isFinite(dmxValue)) return;
        this.dmxValue = clamp(dmxValue, 0.0F, 255.0F);
    }

    public synchronized float snapshotDmxValue() {
        return dmxValue;
    }

    public synchronized ColorWheelSnapshot snapshot(ColorWheelLayout layout) {
        return snapshot(layout, layout == null ? ColorWheelLayout.Mode.SINGLE : layout.defaultMode());
    }

    public synchronized ColorWheelSnapshot snapshot(ColorWheelLayout layout, ColorWheelLayout.Mode mode) {
        if (layout == null || layout.size() == 0) return ColorWheelSnapshot.DISABLED;

        ColorWheelLayout.Mode selectedMode = mode == null ? layout.defaultMode() : mode;
        int requestedSlot = ColorWheelGeometry.findSlotIndex(layout, dmxValue);
        float requestedVirtual = ColorWheelGeometry.virtualSlotForDmx(layout, dmxValue);
        long now = System.nanoTime();

        if (!initialized || activeLayout != layout) {
            activeLayout = layout;
            targetPhysicalSlot = requestedSlot;
            currentVirtualSlot = requestedVirtual;
            targetVirtualSlot = requestedVirtual;
            startTimeNanos = now;
            durationNanos = 0L;
            initialized = true;
            transitioning = false;
            return ColorWheelGeometry.sample(layout, dmxValue, -1, selectedMode);
        }

        if (requestedSlot != targetPhysicalSlot) {
            currentVirtualSlot = transitioning ? getCurrentVirtualSlot(now) : currentVirtualSlot;
            targetPhysicalSlot = requestedSlot;

            float baseVirtual = (float) Math.floor(currentVirtualSlot);
            int basePhysical = SHORTEST_PATH
                    ? Math.floorMod((int) baseVirtual, layout.size())
                    : Math.max(0, Math.min(layout.size() - 1, (int) baseVirtual));

            if (SHORTEST_PATH) {
                int forwardDistance = Math.floorMod(requestedSlot - basePhysical, layout.size());
                int backwardDistance = Math.floorMod(basePhysical - requestedSlot, layout.size());
                int steps = Math.min(forwardDistance, backwardDistance);
                float direction = forwardDistance <= backwardDistance ? 1.0F : -1.0F;
                targetVirtualSlot = baseVirtual + direction * steps;
            } else {
                targetVirtualSlot = requestedSlot;
            }

            float distance = Math.abs(targetVirtualSlot - currentVirtualSlot);
            long durationPerSlotMs = getTransitionDurationMs();
            if (durationPerSlotMs <= 0L || distance <= 0.0001F) {
                durationNanos = 0L;
                currentVirtualSlot = targetVirtualSlot;
                transitioning = false;
            } else {
                durationNanos = Math.max(
                        250_000_000L,
                        Math.round(distance * durationPerSlotMs * 1_000_000.0)
                );
                startTimeNanos = now;
                transitioning = true;
            }
        } else if (!transitioning) {
            // While parked in a slot, the DMX value still controls the exact position
            // inside its sector, including the full-color / split / full-color ranges.
            currentVirtualSlot = requestedVirtual;
            targetVirtualSlot = requestedVirtual;
        }

        if (!transitioning) {
            return ColorWheelGeometry.sample(layout, dmxValue, -1, selectedMode);
        }

        float progress = (now - startTimeNanos) / (float) durationNanos;
        if (progress >= 1.0F) {
            currentVirtualSlot = targetVirtualSlot;
            transitioning = false;
            return ColorWheelGeometry.sample(layout, dmxValue, -1, selectedMode);
        }

        float easedProgress = smoothstep(progress);
        float virtualSlot = currentVirtualSlot
                + (targetVirtualSlot - currentVirtualSlot) * easedProgress;
        return ColorWheelGeometry.sampleVirtualSlot(layout, virtualSlot, selectedMode);
    }

    public synchronized float snapshotVirtualSlot(ColorWheelLayout layout) {
        if (layout == null || layout.size() == 0) return 0.0F;
        if (!initialized || activeLayout != layout) {
            float slot = ColorWheelGeometry.virtualSlotForDmx(layout, dmxValue);
            activeLayout = layout;
            targetPhysicalSlot = ColorWheelGeometry.findSlotIndex(layout, dmxValue);
            currentVirtualSlot = slot;
            targetVirtualSlot = slot;
            initialized = true;
            transitioning = false;
            return slot;
        }
        currentVirtualSlot = transitioning
                ? getCurrentVirtualSlot(System.nanoTime())
                : ColorWheelGeometry.virtualSlotForDmx(layout, dmxValue);
        return currentVirtualSlot;
    }

    public static long getTransitionDurationMs() {
        return Math.max(0L, Math.min(10_000L, TRANSITION_DURATION_MS));
    }

    public static void setTransitionDurationMs(long durationMs) {
        TRANSITION_DURATION_MS = Math.max(0L, Math.min(10_000L, durationMs));
    }

    public static void setShortestPath(boolean shortestPath) {
        SHORTEST_PATH = shortestPath;
    }

    private float getCurrentVirtualSlot(long now) {
        if (!transitioning || durationNanos <= 0L) return targetVirtualSlot;

        float progress = (now - startTimeNanos) / (float) durationNanos;
        if (progress >= 1.0F) {
            transitioning = false;
            currentVirtualSlot = targetVirtualSlot;
            return targetVirtualSlot;
        }

        float easedProgress = smoothstep(progress);
        return currentVirtualSlot + (targetVirtualSlot - currentVirtualSlot) * easedProgress;
    }

    public synchronized void reset() {
        dmxValue = 0.0F;
        targetPhysicalSlot = -1;
        currentVirtualSlot = 0.0F;
        targetVirtualSlot = 0.0F;
        startTimeNanos = 0L;
        durationNanos = 0L;
        initialized = false;
        transitioning = false;
        activeLayout = null;
    }

    private static float smoothstep(float value) {
        float t = clamp(value, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
