package com.github.dumann089.theatricalextralights.client.colorwheel;

import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasColorWheel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

public final class ColorWheelManager {

    private static final Map<BlockEntity, ColorWheelAnimator> ANIMATORS = new WeakHashMap<>();

    private ColorWheelManager() {
    }

    public static synchronized ColorWheelAnimator getAnimator(BlockEntity blockEntity) {
        if (blockEntity == null) {
            throw new IllegalArgumentException("BlockEntity cannot be null");
        }
        return ANIMATORS.computeIfAbsent(blockEntity, ignored -> new ColorWheelAnimator());
    }

    public static ColorWheelSnapshot getSnapshot(Level level, BlockPos pos, float partialTicks) {
        if (level == null || pos == null || !level.isClientSide) {
            return ColorWheelSnapshot.DISABLED;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof HasColorWheel colorWheel)) {
            return ColorWheelSnapshot.DISABLED;
        }
        return colorWheel.getColorWheelSnapshot(partialTicks);
    }

    public static ColorWheelSnapshot getSnapshot(BlockEntity blockEntity, float partialTicks) {
        if (!(blockEntity instanceof HasColorWheel colorWheel)) {
            return ColorWheelSnapshot.DISABLED;
        }
        if (blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide) {
            return ColorWheelSnapshot.DISABLED;
        }
        return colorWheel.getColorWheelSnapshot(partialTicks);
    }

    public static synchronized void remove(BlockEntity blockEntity) {
        if (blockEntity != null) {
            ANIMATORS.remove(blockEntity);
        }
    }

    public static synchronized void clear() {
        ANIMATORS.clear();
    }
}
