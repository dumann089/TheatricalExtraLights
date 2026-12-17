package com.github.dumann089.theatricalextralights.client.colorwheel;

public enum ColorWheelLibrary {
    NONE(ColorWheelLayout.DEFAULT),
    GENERIC_8(new ColorWheelLayout(
            16.0F, 0.012F, 00.0F, ColorWheelLayout.Mode.SPLIT,
            new ColorWheelLayout.Slot("Open White", 0xFFFFFF, 1.0F),
            new ColorWheelLayout.Slot("Red", 0xFF0000, 1.0F),
            new ColorWheelLayout.Slot("Blue", 0x0040FF, 1.0F),
            new ColorWheelLayout.Slot("Green", 0x00FF20, 1.0F),
            new ColorWheelLayout.Slot("Yellow", 0xFFFF00, 1.0F),
            new ColorWheelLayout.Slot("Orange", 0xFF7000, 1.0F),
            new ColorWheelLayout.Slot("Cyan", 0x00E6FF, 1.0F),
            new ColorWheelLayout.Slot("Magenta", 0xFF00DC, 1.0F)
    )),
    GENERIC_16(new ColorWheelLayout(
            16.0F, 0.012F, 00.0F, ColorWheelLayout.Mode.SPLIT,
            new ColorWheelLayout.Slot("Open White", 0xFFFFFF, 1.0F),
            new ColorWheelLayout.Slot("Red", 0xFF0000, 1.0F),
            new ColorWheelLayout.Slot("Deep Red", 0xB00020, 1.0F),
            new ColorWheelLayout.Slot("Orange", 0xFF7400, 1.0F),
            new ColorWheelLayout.Slot("Yellow", 0xFFFF00, 1.0F),
            new ColorWheelLayout.Slot("Amber", 0xFFB000, 1.0F),
            new ColorWheelLayout.Slot("Green", 0x00C83C, 1.0F),
            new ColorWheelLayout.Slot("Dark Green", 0x006B35, 1.0F),
            new ColorWheelLayout.Slot("Cyan", 0x00DFFF, 1.0F),
            new ColorWheelLayout.Slot("Light Blue", 0x65BFFF, 1.0F),
            new ColorWheelLayout.Slot("Blue", 0x0040FF, 1.0F),
            new ColorWheelLayout.Slot("Deep Blue", 0x001B8F, 1.0F),
            new ColorWheelLayout.Slot("Lavender", 0xA58BFF, 1.0F),
            new ColorWheelLayout.Slot("Magenta", 0xFF00D0, 1.0F),
            new ColorWheelLayout.Slot("Pink", 0xFF72B6, 1.0F),
            new ColorWheelLayout.Slot("CTO", 0xFFB36B, 1.0F)
    ));

    private final ColorWheelLayout layout;

    ColorWheelLibrary(ColorWheelLayout layout) {
        if (layout == null) {
            throw new IllegalArgumentException("Color wheel layout cannot be null");
        }
        if (layout.size() > ColorWheelLayout.MAX_SLOTS) {
            throw new IllegalArgumentException("Color wheel libraries support a maximum of 16 slots");
        }
        this.layout = layout;
    }

    public ColorWheelLayout getLayout() { return layout; }
    public int getSlotCount() { return layout.size(); }
    public ColorWheelLayout.Slot getSlot(int slot) { return layout.slot(slot); }
    public int getColor(int slot) { return getSlot(slot).color(); }
    public String getSlotName(int slot) { return getSlot(slot).name(); }
    public boolean isEnabled() { return this != NONE; }
}
