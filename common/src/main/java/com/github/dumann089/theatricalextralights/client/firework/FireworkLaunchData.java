
package com.github.dumann089.theatricalextralights.firework;

import com.github.dumann089.theatricalextralights.blockentities.FireworkLauncherBlockEntity;
import com.github.dumann089.theatricalextralights.util.FixtureMountTransform;
import dev.imabad.theatrical.blocks.light.BaseLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class FireworkLaunchData {
    private static final double TUBE_LENGTH = 10.0 / 16.0;
    private static final double TUBE_BASE_HEIGHT = 4.0 / 16.0;

    private final Vec3 localLauncherOrigin;
    private final Vec3 launcherOrigin;
    private final Vec3 launchPosition;
    private final Vec3 localDirection;
    private final Vec3 localRight;
    private final Vec3 localUp;
    private final Vec3 mountX;
    private final Vec3 mountY;
    private final Vec3 mountZ;
    private final float powerMultiplier;

    private FireworkLaunchData(
            Vec3 localLauncherOrigin,
            Vec3 launcherOrigin,
            Vec3 launchPosition,
            Vec3 localDirection,
            Vec3 localRight,
            Vec3 localUp,
            Vec3 mountX,
            Vec3 mountY,
            Vec3 mountZ,
            float powerMultiplier
    ) {
        this.localLauncherOrigin = localLauncherOrigin;
        this.launcherOrigin = launcherOrigin;
        this.launchPosition = launchPosition;
        this.localDirection = localDirection;
        this.localRight = localRight;
        this.localUp = localUp;
        this.mountX = mountX;
        this.mountY = mountY;
        this.mountZ = mountZ;
        this.powerMultiplier = powerMultiplier;
    }

    public static FireworkLaunchData capture(FireworkLauncherBlockEntity launcher) {
        BlockPos pos = launcher.getBlockPos();

        Direction facing = launcher.getBlockState().hasProperty(BaseLightBlock.FACING)
                ? launcher.getBlockState().getValue(BaseLightBlock.FACING).getClockWise()
                : Direction.NORTH;

        float pitch = launcher.getPitchDegrees() * Mth.DEG_TO_RAD;

        double forward = TUBE_LENGTH * Math.cos(pitch);
        double vertical = TUBE_LENGTH * Math.sin(pitch);

        Vec3 localOrigin = new Vec3(
                pos.getX() + 0.5,
                pos.getY() + 0.2,
                pos.getZ() + 0.5
        );

        Vec3 localPosition = new Vec3(
                pos.getX() + 0.5 + facing.getStepX() * forward,
                pos.getY() + TUBE_BASE_HEIGHT + vertical,
                pos.getZ() + 0.5 + facing.getStepZ() * forward
        );

        double yaw = facing.toYRot() * Mth.DEG_TO_RAD;

        Vec3 localDirection = new Vec3(
                -Math.sin(yaw) * Math.cos(pitch),
                Math.sin(pitch),
                Math.cos(yaw) * Math.cos(pitch)
        ).normalize();

        Vec3 referenceUp = Math.abs(localDirection.y) < 0.99
                ? new Vec3(0.0, 1.0, 0.0)
                : new Vec3(1.0, 0.0, 0.0);

        Vec3 localRight = localDirection.cross(referenceUp).normalize();
        Vec3 localUp = localRight.cross(localDirection).normalize();

        Vec3 mountX = transformDirection(launcher, new Vec3(1.0, 0.0, 0.0));
        Vec3 mountY = transformDirection(launcher, new Vec3(0.0, 1.0, 0.0));
        Vec3 mountZ = transformDirection(launcher, new Vec3(0.0, 0.0, 1.0));

        Vec3 transformedOrigin = FixtureMountTransform.transformWorldPoint(
                launcher,
                pos,
                localOrigin
        );

        Vec3 transformedPosition = FixtureMountTransform.transformWorldPoint(
                launcher,
                pos,
                localPosition
        );

        return new FireworkLaunchData(
                localOrigin,
                transformedOrigin,
                transformedPosition,
                localDirection,
                localRight,
                localUp,
                mountX,
                mountY,
                mountZ,
                launcher.getLaunchPowerMultiplier()
        );
    }

    private static Vec3 transformDirection(
            FireworkLauncherBlockEntity launcher,
            Vec3 direction
    ) {
        Vector3f transformed = FixtureMountTransform.transformDirection(
                launcher,
                new Vector3f(
                        (float) direction.x,
                        (float) direction.y,
                        (float) direction.z
                )
        );

        return new Vec3(
                transformed.x,
                transformed.y,
                transformed.z
        ).normalize();
    }

    public Vec3 transformVector(Vec3 vector) {
        return mountX.scale(vector.x)
                .add(mountY.scale(vector.y))
                .add(mountZ.scale(vector.z));
    }

    public Vec3 inverseTransformVector(Vec3 vector) {
        return new Vec3(
                dot(vector, mountX),
                dot(vector, mountY),
                dot(vector, mountZ)
        );
    }

    private static double dot(Vec3 a, Vec3 b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    public Vec3 createVelocity(float launchSpeed, RandomSource random) {
        double driftRight = (random.nextDouble() * 2.0 - 1.0) * 0.20;
        double driftUp = (random.nextDouble() * 2.0 - 1.0) * 0.20;

        return transformVector(
                localDirection.scale(launchSpeed)
                        .add(localRight.scale(driftRight))
                        .add(localUp.scale(driftUp))
        );
    }

    public Vec3 getLocalLauncherOrigin() {
        return localLauncherOrigin;
    }

    public Vec3 getLauncherOrigin() {
        return launcherOrigin;
    }

    public Vec3 getLaunchPosition() {
        return launchPosition;
    }

    public Vec3 getLocalDirection() {
        return localDirection;
    }

    public Vec3 getLocalRight() {
        return localRight;
    }

    public Vec3 getLocalUp() {
        return localUp;
    }

    public Vec3 getDirection() {
        return transformVector(localDirection);
    }

    public Vec3 getRight() {
        return transformVector(localRight);
    }

    public Vec3 getUp() {
        return transformVector(localUp);
    }

    public Vec3 getMountX() {
        return mountX;
    }

    public Vec3 getMountY() {
        return mountY;
    }

    public Vec3 getMountZ() {
        return mountZ;
    }

    public float getPowerMultiplier() {
        return powerMultiplier;
    }
}
