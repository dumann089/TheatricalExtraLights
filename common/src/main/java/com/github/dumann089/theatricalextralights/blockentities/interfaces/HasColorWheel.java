package com.github.dumann089.theatricalextralights.blockentities.interfaces;

import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelAnimator;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelLayout;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelLibrary;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelManager;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface HasColorWheel {
    ColorWheelLibrary getColorWheelLibrary();

    default boolean isColorWheelPersonalityActive() {
        ColorWheelLibrary library = getColorWheelLibrary();
        return library != null && library.isEnabled();
    }

    default int getColorWheelDmx() {
        return this instanceof BaseLightBlockEntity light ? light.getRed() : 0;
    }

    default ColorWheelLayout.Mode getColorWheelMode() {
        ColorWheelLibrary library = getColorWheelLibrary();
        return library == null ? ColorWheelLayout.Mode.SINGLE : library.getLayout().defaultMode();
    }

    default ColorWheelSnapshot getColorWheelSnapshot(float partialTicks) {
        ColorWheelLibrary library = getColorWheelLibrary();
        if (library == null || !library.isEnabled() || !isColorWheelPersonalityActive()
                || !(this instanceof BlockEntity blockEntity)) {
            return ColorWheelSnapshot.DISABLED;
        }
        if (blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide) {
            return ColorWheelSnapshot.DISABLED;
        }
        ColorWheelAnimator animator = ColorWheelManager.getAnimator(blockEntity);
        animator.updateTarget(getColorWheelDmx());
        return animator.snapshot(library.getLayout(), getColorWheelMode());
    }
}
