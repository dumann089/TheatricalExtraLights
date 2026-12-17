
package com.github.dumann089.theatricalextralights.util;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.github.dumann089.theatricalextralights.compat.SupportCompat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class FixtureMountTransform {
    public static final float MAX_OFFSET = 2.5f;
    public static final float MAX_ANGLE = 180f;
    public static final float CSC_MOUNT_DROP = 0.25f;

    private FixtureMountTransform() {
    }

    public static float clampOffset(float value) {
        return Mth.clamp(value, -MAX_OFFSET, MAX_OFFSET);
    }

    public static float clampAngle(float value) {
        return Mth.clamp(value, -MAX_ANGLE, MAX_ANGLE);
    }

    public static void apply(PoseStack poseStack, BaseLightBlockEntity blockEntity) {
        if (!(blockEntity instanceof ExtraLightsLightBlockEntity mountable)) {
            return;
        }

        if (mountable.hasMountTransform()) {
            poseStack.translate(0.5F, 0.5F, 0.5F);
            poseStack.translate(
                    mountable.getMountOffsetX(),
                    mountable.getMountOffsetY(),
                    mountable.getMountOffsetZ()
            );

            float yaw = mountable.getMountYaw();
            float pitch = mountable.getMountPitch();
            float roll = mountable.getMountRoll();

            if (yaw != 0.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            }

            if (pitch != 0.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            }

            if (roll != 0.0F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
            }

            poseStack.translate(-0.5F, -0.5F, -0.5F);
        }

        if (isOnCscTruss(mountable)) {
            poseStack.translate(0.0F, -CSC_MOUNT_DROP, 0.0F);
        }
    }

    public static boolean isOnCscTruss(ExtraLightsLightBlockEntity mountable) {
        return mountable.getSupportingStructure()
                .map(SupportCompat::isCscTruss)
                .orElse(false);
    }

    public static Vec3 transformWorldPoint(
            ExtraLightsLightBlockEntity mountable,
            BlockPos pos,
            Vec3 worldPoint
    ) {
        Matrix4f matrix = buildMatrix(mountable);

        Vector4f transformed = matrix.transform(new Vector4f(
                (float) (worldPoint.x - pos.getX()),
                (float) (worldPoint.y - pos.getY()),
                (float) (worldPoint.z - pos.getZ()),
                1.0f
        ));

        return new Vec3(
                pos.getX() + transformed.x,
                pos.getY() + transformed.y,
                pos.getZ() + transformed.z
        );
    }

    public static Vector3f transformDirection(
            ExtraLightsLightBlockEntity mountable,
            Vector3f direction
    ) {
        Matrix4f matrix = buildMatrix(mountable);

        Vector4f transformed = matrix.transform(new Vector4f(
                direction.x,
                direction.y,
                direction.z,
                0.0f
        ));

        Vector3f result = new Vector3f(
                transformed.x,
                transformed.y,
                transformed.z
        );

        if (result.lengthSquared() > 1.0e-8f) {
            result.normalize();
        }

        return result;
    }

    private static Matrix4f buildMatrix(ExtraLightsLightBlockEntity mountable) {
        Matrix4f matrix = new Matrix4f().identity();

        matrix.translate(0.5f, 0.5f, 0.5f);
        matrix.translate(
                mountable.getMountOffsetX(),
                mountable.getMountOffsetY(),
                mountable.getMountOffsetZ()
        );

        float yaw = mountable.getMountYaw();
        float pitch = mountable.getMountPitch();
        float roll = mountable.getMountRoll();

        if (yaw != 0.0F) {
            matrix.rotateY((float) Math.toRadians(yaw));
        }

        if (pitch != 0.0F) {
            matrix.rotateX((float) Math.toRadians(pitch));
        }

        if (roll != 0.0F) {
            matrix.rotateZ((float) Math.toRadians(roll));
        }

        matrix.translate(-0.5f, -0.5f, -0.5f);

        if (isOnCscTruss(mountable)) {
            matrix.translate(0.0f, -CSC_MOUNT_DROP, 0.0f);
        }

        return matrix;
    }
}