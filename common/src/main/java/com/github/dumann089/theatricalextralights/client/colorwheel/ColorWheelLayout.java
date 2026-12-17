package com.github.dumann089.theatricalextralights.client.colorwheel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class ColorWheelLayout {

    public static final int MAX_SLOTS = 16;

    public enum Mode {
        SINGLE,
        HALF,
        SPLIT
    }

    public record Slot(String name, int color, float weight) {
        public Slot {
            name = Objects.requireNonNullElse(name, "Unnamed");
            color &= 0xFFFFFF;
            if (!Float.isFinite(weight) || weight <= 0.0F) {
                throw new IllegalArgumentException("Color wheel slot weight must be finite and greater than zero");
            }
        }
    }

    public static final ColorWheelLayout DEFAULT = new ColorWheelLayout(
            0.0F, 0.008F, 0.0F, Mode.SINGLE,
            new Slot("Open White", 0xFFFFFF, 1.0F)
    );

    private final float transitionWidthDmx;
    private final float seamWidth;
    private final float splitAngleDegrees;
    private final Mode defaultMode;
    private final List<Slot> slots;
    private final float totalWeight;
    private final float minSlotWidthDmx;

    public ColorWheelLayout(
            float transitionWidthDmx,
            float seamWidth,
            float splitAngleDegrees,
            boolean splitByDefault,
            Slot... slots
    ) {
        this(transitionWidthDmx, seamWidth, splitAngleDegrees,
                splitByDefault ? Mode.SPLIT : Mode.SINGLE, slots);
    }

    public ColorWheelLayout(
            float transitionWidthDmx,
            float seamWidth,
            float splitAngleDegrees,
            Mode defaultMode,
            Slot... slots
    ) {
        if (!Float.isFinite(transitionWidthDmx) || transitionWidthDmx < 0.0F || transitionWidthDmx > 255.0F) {
            throw new IllegalArgumentException("Color wheel transition width must be between 0 and 255 DMX values");
        }
        if (!Float.isFinite(seamWidth) || seamWidth < 0.0F) {
            throw new IllegalArgumentException("Color wheel seam width must be finite and non-negative");
        }
        if (!Float.isFinite(splitAngleDegrees)) {
            throw new IllegalArgumentException("Color wheel split angle must be finite");
        }
        if (slots == null || slots.length == 0) {
            throw new IllegalArgumentException("A color wheel must contain at least one slot");
        }
        if (slots.length > MAX_SLOTS) {
            throw new IllegalArgumentException("A color wheel cannot contain more than 16 slots");
        }

        List<Slot> copy = new ArrayList<>(slots.length);
        float weightSum = 0.0F;
        float minWeight = Float.MAX_VALUE;
        for (Slot slot : slots) {
            Slot valid = Objects.requireNonNull(slot, "Color wheel slot cannot be null");
            copy.add(valid);
            weightSum += valid.weight();
            minWeight = Math.min(minWeight, valid.weight());
        }
        if (!Float.isFinite(weightSum) || weightSum <= 0.0F) {
            throw new IllegalArgumentException("Color wheel total slot weight must be finite and greater than zero");
        }

        this.transitionWidthDmx = transitionWidthDmx;
        this.seamWidth = seamWidth;
        this.splitAngleDegrees = splitAngleDegrees;
        this.defaultMode = Objects.requireNonNull(defaultMode, "Color wheel mode cannot be null");
        this.slots = Collections.unmodifiableList(copy);
        this.totalWeight = weightSum;
        this.minSlotWidthDmx = minWeight / weightSum * 256.0F;
    }

    public float transitionWidthDmx() {
        return transitionWidthDmx;
    }

    public float seamWidth() {
        return seamWidth;
    }

    public float splitAngleDegrees() {
        return splitAngleDegrees;
    }

    public float minSlotWidthDmx() {
        return minSlotWidthDmx;
    }

    public Mode defaultMode() {
        return defaultMode;
    }

    public boolean splitByDefault() {
        return defaultMode != Mode.SINGLE;
    }

    public List<Slot> slots() {
        return slots;
    }

    public int size() {
        return slots.size();
    }

    public Slot slot(int index) {
        return slots.get(Math.floorMod(index, slots.size()));
    }

    public float totalWeight() {
        return totalWeight;
    }

    public int openColor() {
        for (Slot slot : slots) {
            String name = slot.name().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("white") || name.contains("open")) {
                return slot.color();
            }
        }
        return 0xFFFFFF;
    }

    public ColorWheelLayout withMode(Mode mode) {
        return new ColorWheelLayout(transitionWidthDmx, seamWidth, splitAngleDegrees,
                mode, slots.toArray(new Slot[0]));
    }

    public ColorWheelLayout withSplit(boolean split) {
        return withMode(split ? Mode.SPLIT : Mode.SINGLE);
    }

    public ColorWheelLayout withSeamWidth(float value) {
        return new ColorWheelLayout(transitionWidthDmx, value, splitAngleDegrees,
                defaultMode, slots.toArray(new Slot[0]));
    }

    public ColorWheelLayout withSplitAngleDegrees(float value) {
        return new ColorWheelLayout(transitionWidthDmx, seamWidth, value,
                defaultMode, slots.toArray(new Slot[0]));
    }

    public ColorWheelLayout withTransitionWidthDmx(float value) {
        return new ColorWheelLayout(value, seamWidth, splitAngleDegrees,
                defaultMode, slots.toArray(new Slot[0]));
    }

    public ColorWheelLayout withSlots(Slot... newSlots) {
        return new ColorWheelLayout(transitionWidthDmx, seamWidth, splitAngleDegrees,
                defaultMode, newSlots);
    }
}
