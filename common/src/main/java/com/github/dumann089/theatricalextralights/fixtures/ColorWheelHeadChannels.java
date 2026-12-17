package com.github.dumann089.theatricalextralights.fixtures;

import dev.imabad.theatrical.api.dmx.DMXPersonality;
import dev.imabad.theatrical.fixtures.SharedSlots;

public final class ColorWheelHeadChannels {

    public static final int TOTAL_CHANNELS = 9;

    public static final DMXPersonality PERSONALITY_9CH =
            new DMXPersonality(TOTAL_CHANNELS, "9ch - Color Wheel")
                    .addSlot(SharedSlots.INTENSITY)
                    .addSlot(ExtraLightsSlots.COLOR_WHEEL)
                    .addSlot(ExtraLightsSlots.SHUTTER_STROBE)
                    .addSlot(SharedSlots.FOCUS)
                    .addSlot(SharedSlots.PAN)
                    .addSlot(SharedSlots.TILT)
                    .addSlot(ExtraLightsSlots.GOBO_WHEEL)
                    .addSlot(ExtraLightsSlots.ZOOM)
                    .addSlot(ExtraLightsSlots.GOBO_ROTATION);

    private ColorWheelHeadChannels() {
    }
}