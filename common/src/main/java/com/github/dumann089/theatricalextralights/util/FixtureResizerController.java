
package com.github.dumann089.theatricalextralights.util;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

public final class FixtureResizerController {

    public static final float MIN_SCALE = 0.10F;
    public static final float MAX_SCALE = 4.00F;
    public static final float DEFAULT_SCALE = 1.00F;
    public static final float SCALE_STEP = 0.05F;

    private FixtureResizerController() {
    }

    public static float clampScale(float value) {
        if (!Float.isFinite(value)) {
            return DEFAULT_SCALE;
        }
        return Mth.clamp(value, MIN_SCALE, MAX_SCALE);
    }

    public static void apply(PoseStack poseStack, BaseLightBlockEntity blockEntity) {
        if (!(blockEntity instanceof ExtraLightsLightBlockEntity fixture)) {
            return;
        }

        float x = fixture.getFixtureScaleX();
        float y = fixture.getFixtureScaleY();
        float z = fixture.getFixtureScaleZ();

        if (x == DEFAULT_SCALE && y == DEFAULT_SCALE && z == DEFAULT_SCALE) {
            return;
        }

        net.minecraft.core.Direction facing =
                blockEntity.getBlockState().getValue(
                        dev.imabad.theatrical.blocks.light.MovingLightBlock.FACING
                );

        float scaleX = x;
        float scaleZ = z;

        if (facing.getAxis() == net.minecraft.core.Direction.Axis.X) {
            scaleX = z;
            scaleZ = x;
        }

        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.scale(scaleX, y, scaleZ);
        poseStack.translate(-0.5F, -0.5F, -0.5F);
    }

    public static void writeNbt(CompoundTag tag, ExtraLightsLightBlockEntity fixture) {
        if (!fixture.hasFixtureScale()) {
            return;
        }

        tag.putFloat("FixtureScaleX", fixture.getFixtureScaleX());
        tag.putFloat("FixtureScaleY", fixture.getFixtureScaleY());
        tag.putFloat("FixtureScaleZ", fixture.getFixtureScaleZ());
    }

    public static void readNbt(CompoundTag tag, ExtraLightsLightBlockEntity fixture) {
        float x = tag.contains("FixtureScaleX")
                ? tag.getFloat("FixtureScaleX") : DEFAULT_SCALE;

        float y = tag.contains("FixtureScaleY")
                ? tag.getFloat("FixtureScaleY") : DEFAULT_SCALE;

        float z = tag.contains("FixtureScaleZ")
                ? tag.getFloat("FixtureScaleZ") : DEFAULT_SCALE;

        fixture.setFixtureScale(x, y, z);
    }
}
