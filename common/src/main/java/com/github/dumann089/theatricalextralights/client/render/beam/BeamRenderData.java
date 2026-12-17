package com.github.dumann089.theatricalextralights.client.render.beam;

import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelManager;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import com.github.dumann089.theatricalextralights.util.FramingShutterState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public record BeamRenderData(
        BlockPos fixturePos,
        Vec3 origin,
        Vec3 beamDir,
        Vec3 axisU,
        Vec3 axisV,
        float zoomNorm,
        float scanLen,
        float tanHalfAngle,
        int color,
        float intensity,
        ResourceLocation goboTexture,
        ResourceLocation nextGoboTexture,
        float goboRotation,
        float wheelTransition,
        Level level,
        float widthScale,
        float heightScale,
        float baseRadius,
        FramingShutterState.Snapshot shutters,
        Animation animation,
        ColorWheelSnapshot colorWheel
) {

    public record Animation(ResourceLocation texture, float angleDeg, float offset) {
        public int stateHash() {
            int hash = texture != null ? texture.hashCode() : 0;
            hash = 31 * hash + Float.floatToIntBits(angleDeg);
            hash = 31 * hash + Float.floatToIntBits(offset);
            return hash;
        }
    }

    public BeamRenderData {
        if (colorWheel == null || !colorWheel.enabled()) {
            ColorWheelSnapshot resolved = ColorWheelManager.getSnapshot(level, fixturePos, 0.0F);
            colorWheel = resolved.enabled() ? resolved : ColorWheelSnapshot.DISABLED;
        }
        if (colorWheel.enabled()) {
            color = colorWheel.colorA() & 0xFFFFFF;
        } else {
            color &= 0xFFFFFF;
        }
    }

    public BeamRenderData(
            BlockPos fixturePos,
            Vec3 origin,
            Vec3 beamDir,
            Vec3 axisU,
            Vec3 axisV,
            float zoomNorm,
            float scanLen,
            float tanHalfAngle,
            int color,
            float intensity,
            ResourceLocation goboTexture,
            ResourceLocation nextGoboTexture,
            float goboRotation,
            float wheelTransition,
            Level level,
            float widthScale,
            float heightScale,
            float baseRadius,
            FramingShutterState.Snapshot shutters,
            Animation animation
    ) {
        this(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen, tanHalfAngle,
                color, intensity, goboTexture, nextGoboTexture, goboRotation, wheelTransition,
                level, widthScale, heightScale, baseRadius, shutters, animation, null);
    }

    public BeamRenderData(
            BlockPos fixturePos,
            Vec3 origin,
            Vec3 beamDir,
            Vec3 axisU,
            Vec3 axisV,
            float zoomNorm,
            float scanLen,
            float tanHalfAngle,
            int color,
            float intensity,
            ResourceLocation goboTexture,
            ResourceLocation nextGoboTexture,
            float goboRotation,
            float wheelTransition,
            Level level,
            float widthScale,
            float heightScale,
            float baseRadius,
            FramingShutterState.Snapshot shutters
    ) {
        this(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen, tanHalfAngle,
                color, intensity, goboTexture, nextGoboTexture, goboRotation, wheelTransition,
                level, widthScale, heightScale, baseRadius, shutters, null, null);
    }

    public BeamRenderData(
            BlockPos fixturePos,
            Vec3 origin,
            Vec3 beamDir,
            Vec3 axisU,
            Vec3 axisV,
            float zoomNorm,
            float scanLen,
            float tanHalfAngle,
            int color,
            float intensity,
            ResourceLocation goboTexture,
            ResourceLocation nextGoboTexture,
            float goboRotation,
            float wheelTransition,
            Level level,
            float widthScale,
            float heightScale,
            float baseRadius
    ) {
        this(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen, tanHalfAngle,
                color, intensity, goboTexture, nextGoboTexture, goboRotation, wheelTransition,
                level, widthScale, heightScale, baseRadius, null, null, null);
    }

    public BeamRenderData(
            BlockPos fixturePos,
            Vec3 origin,
            Vec3 beamDir,
            Vec3 axisU,
            Vec3 axisV,
            float zoomNorm,
            float scanLen,
            float tanHalfAngle,
            int color,
            float intensity,
            ResourceLocation goboTexture,
            float goboRotation,
            Level level,
            float widthScale,
            float heightScale
    ) {
        this(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen, tanHalfAngle,
                color, intensity, goboTexture, goboTexture, goboRotation, 0.0F, level,
                widthScale, heightScale, 0.05F, null, null, null);
    }

    public BeamRenderData withShutters(FramingShutterState.Snapshot snapshot) {
        return new BeamRenderData(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen,
                tanHalfAngle, color, intensity, goboTexture, nextGoboTexture, goboRotation,
                wheelTransition, level, widthScale, heightScale, baseRadius, snapshot,
                animation, colorWheel);
    }

    public BeamRenderData withAnimation(Animation anim) {
        return new BeamRenderData(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen,
                tanHalfAngle, color, intensity, goboTexture, nextGoboTexture, goboRotation,
                wheelTransition, level, widthScale, heightScale, baseRadius, shutters,
                anim, colorWheel);
    }

    public BeamRenderData withColorWheel(ColorWheelSnapshot snapshot) {
        return new BeamRenderData(fixturePos, origin, beamDir, axisU, axisV, zoomNorm, scanLen,
                tanHalfAngle, color, intensity, goboTexture, nextGoboTexture, goboRotation,
                wheelTransition, level, widthScale, heightScale, baseRadius, shutters,
                animation, snapshot);
    }

    public boolean hasAnimation() {
        return animation != null && animation.texture() != null;
    }

    public boolean hasShutters() {
        return shutters != null && shutters.isActive();
    }

    public boolean hasColorWheel() {
        return colorWheel != null && colorWheel.enabled();
    }

    public int generateStateHash(int slices) {
        int hash = 17;
        hash = 31 * hash + (fixturePos != null ? fixturePos.hashCode() : 0);
        hash = 31 * hash + (origin != null ? Float.floatToIntBits((float) origin.x) : 0);
        hash = 31 * hash + (origin != null ? Float.floatToIntBits((float) origin.y) : 0);
        hash = 31 * hash + (origin != null ? Float.floatToIntBits((float) origin.z) : 0);
        hash = 31 * hash + (beamDir != null ? Float.floatToIntBits((float) beamDir.x) : 0);
        hash = 31 * hash + (beamDir != null ? Float.floatToIntBits((float) beamDir.y) : 0);
        hash = 31 * hash + (beamDir != null ? Float.floatToIntBits((float) beamDir.z) : 0);
        hash = 31 * hash + Float.floatToIntBits(zoomNorm);
        hash = 31 * hash + Float.floatToIntBits(scanLen);
        hash = 31 * hash + Float.floatToIntBits(tanHalfAngle);
        hash = 31 * hash + color;
        hash = 31 * hash + Float.floatToIntBits(intensity);
        hash = 31 * hash + (goboTexture != null ? goboTexture.hashCode() : 0);
        hash = 31 * hash + (nextGoboTexture != null ? nextGoboTexture.hashCode() : 0);
        hash = 31 * hash + Float.floatToIntBits(goboRotation);
        hash = 31 * hash + Float.floatToIntBits(wheelTransition);
        hash = 31 * hash + slices;
        hash = 31 * hash + Float.floatToIntBits(widthScale);
        hash = 31 * hash + Float.floatToIntBits(heightScale);
        hash = 31 * hash + Float.floatToIntBits(baseRadius);
        hash = 31 * hash + (shutters != null ? shutters.stateHash() : 0);
        hash = 31 * hash + (animation != null ? animation.stateHash() : 0);
        if (colorWheel != null) {
            hash = 31 * hash + (colorWheel.enabled() ? 1 : 0);
            hash = 31 * hash + (colorWheel.split() ? 1 : 0);
            hash = 31 * hash + colorWheel.colorA();
            hash = 31 * hash + colorWheel.colorB();
            hash = 31 * hash + colorWheel.nextColorA();
            hash = 31 * hash + colorWheel.nextColorB();
            hash = 31 * hash + Float.floatToIntBits(colorWheel.blend());
            hash = 31 * hash + Float.floatToIntBits(colorWheel.normalX());
            hash = 31 * hash + Float.floatToIntBits(colorWheel.normalY());
            hash = 31 * hash + Float.floatToIntBits(colorWheel.offset());
            hash = 31 * hash + Float.floatToIntBits(colorWheel.seamWidth());
        }
        return hash;
    }
}
