package com.github.dumann089.theatricalextralights.client.gobo;

import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;

public class GoboWheelAnimator {
    private int targetPhysicalSlot = 0;
    private float currentVirtualSlot = 0f;
    private float targetVirtualSlot = 0f;
    private long startTime = 0;
    private long duration = 1;
    private boolean isAnimating = false;
    private long lastSnapshotFrameKey = Long.MIN_VALUE;
    private float cachedVirtualSlot = 0f;
    private float continuousPosition = Float.NaN;

    private boolean lastIndexedAnimationEnabled =
            TheatricalExtraLightsConfig.isIndexedGoboWheelAnimationEnabled();

    public void setContinuousPosition(float position) {
        continuousPosition = position;
    }

    public boolean isContinuous() {
        return TheatricalExtraLightsConfig.isIndexedGoboWheelAnimationEnabled()
                && !Float.isNaN(continuousPosition);
    }

    public static float positionFromDmx(int raw, int slot, int slotCount) {
        if (slotCount <= 1) {
            return 0f;
        }

        int last = slotCount - 1;

        if (raw < 0) {
            return Math.max(0, Math.min(last, slot));
        }

        float p = Math.max(0, Math.min(255, raw)) * last / 255f;
        float nearest = Math.round(p);
        float dmxStepInSlots = last / 255f;

        if (Math.abs(p - nearest) <= 0.5f * dmxStepInSlots) {
            return nearest;
        }

        return p;
    }

    public static int dmxForSlot(int slot, int slotCount) {
        if (slotCount <= 1) {
            return 0;
        }

        return Math.max(
                0,
                Math.min(255, Math.round(slot * 255f / (slotCount - 1)))
        );
    }

    public void updateTarget(GoboLibrary library, int newTargetSlot) {
        updateTarget(library, newTargetSlot, 150L, true);
    }

    public void updateTarget(
            GoboLibrary library,
            int newTargetSlot,
            long durationPerSlotMs,
            boolean shortestPath
    ) {
        int slotCount = library.getSlotCount();

        boolean indexedEnabled =
                TheatricalExtraLightsConfig.isIndexedGoboWheelAnimationEnabled();

        if (slotCount <= 1) {
            targetPhysicalSlot = 0;
            currentVirtualSlot = 0f;
            targetVirtualSlot = 0f;
            isAnimating = false;
            lastIndexedAnimationEnabled = indexedEnabled;
            return;
        }

        newTargetSlot = Math.max(0, Math.min(slotCount - 1, newTargetSlot));

        // Detect configuration changes while the fixture is running.
        if (indexedEnabled != lastIndexedAnimationEnabled) {

            // Returning to the original non-indexed animation.
            if (!indexedEnabled) {
                float position = !Float.isNaN(continuousPosition)
                        ? Math.max(0f, Math.min(slotCount - 1f, continuousPosition))
                        : (isAnimating
                        ? getCurrentVirtualSlot()
                        : targetVirtualSlot);

                currentVirtualSlot = position;
                targetVirtualSlot = position;

                isAnimating = false;

                // Force the original animation to synchronize with the DMX slot.
                targetPhysicalSlot = -1;
            }

            lastIndexedAnimationEnabled = indexedEnabled;
        }

        // New indexed animation: follow the continuous DMX position directly.
        if (indexedEnabled && !Float.isNaN(continuousPosition)) {
            continuousPosition = Math.max(
                    0f,
                    Math.min(slotCount - 1f, continuousPosition)
            );

            targetPhysicalSlot = newTargetSlot;
            isAnimating = false;
            return;
        }

        // Original animation: transition between physical gobo slots.
        if (targetPhysicalSlot == newTargetSlot) {
            return;
        }

        currentVirtualSlot = isAnimating
                ? getCurrentVirtualSlot()
                : targetVirtualSlot;

        targetPhysicalSlot = newTargetSlot;

        float baseVirtual = (float) Math.floor(currentVirtualSlot);

        int basePhysical = shortestPath
                ? Math.floorMod((int) baseVirtual, slotCount)
                : Math.max(
                0,
                Math.min(slotCount - 1, (int) baseVirtual)
        );

        if (shortestPath) {
            int forwardDistance =
                    (newTargetSlot - basePhysical + slotCount) % slotCount;

            int backwardDistance =
                    (basePhysical - newTargetSlot + slotCount) % slotCount;

            int steps = Math.min(forwardDistance, backwardDistance);

            float direction = forwardDistance <= backwardDistance
                    ? 1f
                    : -1f;

            targetVirtualSlot = baseVirtual + direction * steps;

        } else {
            targetVirtualSlot = newTargetSlot;
        }

        long safeDurationPerSlot = Math.max(1L, durationPerSlotMs);

        duration = Math.max(
                250L,
                Math.round(
                        Math.abs(targetVirtualSlot - currentVirtualSlot)
                                * safeDurationPerSlot
                )
        );

        startTime = System.currentTimeMillis();

        isAnimating = duration > 0L
                && Math.abs(targetVirtualSlot - currentVirtualSlot) > 0.0001f;

        if (!isAnimating) {
            currentVirtualSlot = targetVirtualSlot;
        }

        lastSnapshotFrameKey = Long.MIN_VALUE;
    }

    public float getCurrentVirtualSlot() {
        if (isContinuous()) {
            return continuousPosition;
        }

        if (!isAnimating) {
            return targetVirtualSlot;
        }

        float progress = (float) (
                System.currentTimeMillis() - startTime
        ) / (float) duration;

        if (progress >= 1f) {
            isAnimating = false;
            currentVirtualSlot = targetVirtualSlot;
            return targetVirtualSlot;
        }

        progress = Math.max(0f, progress);

        float ease = progress * progress * (3f - 2f * progress);

        return currentVirtualSlot
                + (targetVirtualSlot - currentVirtualSlot) * ease;
    }

    public float snapshotVirtualSlot() {
        cachedVirtualSlot = getCurrentVirtualSlot();
        return cachedVirtualSlot;
    }

    public int getOutgoingSlot(GoboLibrary library, float virtualSlot) {
        int slotCount = library.getSlotCount();

        if (slotCount <= 1) {
            return 0;
        }

        int slot = (int) Math.floor(virtualSlot);

        return Math.floorMod(slot, slotCount);
    }

    public int getIncomingSlot(GoboLibrary library, float virtualSlot) {
        int slotCount = library.getSlotCount();

        if (slotCount <= 1) {
            return 0;
        }

        return (getOutgoingSlot(library, virtualSlot) + 1) % slotCount;
    }

    public float getShaderProgress(GoboLibrary library, float virtualSlot) {
        if (library.getSlotCount() <= 1) {
            return 0f;
        }

        return virtualSlot - (float) Math.floor(virtualSlot);
    }

    public int getOutgoingSlot(GoboLibrary library) {
        return getOutgoingSlot(library, getCurrentVirtualSlot());
    }

    public int getIncomingSlot(GoboLibrary library) {
        return getIncomingSlot(library, getCurrentVirtualSlot());
    }

    public float getShaderProgress(GoboLibrary library) {
        return getShaderProgress(library, getCurrentVirtualSlot());
    }
}