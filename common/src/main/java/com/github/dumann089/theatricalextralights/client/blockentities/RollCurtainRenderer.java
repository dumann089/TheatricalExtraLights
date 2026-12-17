
package com.github.dumann089.theatricalextralights.client.blockentities;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.client.RollCurtainTextureCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.github.dumann089.theatricalextralights.util.FixtureMountTransform;
import com.github.dumann089.theatricalextralights.util.FixtureResizerController;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class RollCurtainRenderer implements BlockEntityRenderer<RollCurtainBlockEntity> {
    private static final float ROLLER_Y = 0.94F;
    private static final float ROLLER_RADIUS = 0.055F;
    private static final float FABRIC_OFFSET = 0.516F;

    private static final int METAL_COLOR = 0xFF777B82;
    private static final int HEM_COLOR = 0xFF44484F;

    private static final ResourceLocation WHITE_TEXTURE =
            new ResourceLocation("minecraft", "textures/block/white_concrete.png");

    public RollCurtainRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            RollCurtainBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        if (blockEntity.getLevel() == null) {
            return;
        }

        poseStack.pushPose();

        try {
            FixtureMountTransform.apply(poseStack, blockEntity);
            FixtureResizerController.apply(poseStack, blockEntity);

            BlockState state = blockEntity.getBlockState();

            Direction facing = state.hasProperty(HorizontalDirectionalBlock.FACING)
                    ? state.getValue(HorizontalDirectionalBlock.FACING)
                    : Direction.SOUTH;

            Direction widthDirection = facing.getClockWise();

            Vec3 axis = new Vec3(
                    widthDirection.getStepX(),
                    0.0,
                    widthDirection.getStepZ()
            );

            Vec3 normal = new Vec3(
                    facing.getStepX(),
                    0.0,
                    facing.getStepZ()
            );

            BlockPos pos = blockEntity.getBlockPos();
            int light = LevelRenderer.getLightColor(blockEntity.getLevel(), pos);

            float width = blockEntity.getPanelWidth();
            float height = blockEntity.getCurtainHeight();

            float deployment = Mth.clamp(
                    blockEntity.getDeployment(partialTick),
                    0.0F,
                    1.0F
            );

            float visibleHeight = height * deployment;

            renderRoller(poseStack, buffer, axis, width, light);

            if (visibleHeight <= 0.001F) {
                return;
            }

            Vec3 planeCenter = new Vec3(
                    0.5 + normal.x * FABRIC_OFFSET,
                    0.0,
                    0.5 + normal.z * FABRIC_OFFSET
            );

            float topY = ROLLER_Y - 0.055F;
            float bottomY = topY - visibleHeight;
            float visibleV = Mth.clamp(visibleHeight / height, 0.0F, 1.0F);

            if (blockEntity.isWipeTransitionActive()) {
                renderWipe(
                        blockEntity,
                        partialTick,
                        poseStack,
                        buffer,
                        planeCenter,
                        axis,
                        normal,
                        width,
                        visibleHeight,
                        visibleV,
                        topY,
                        bottomY,
                        pos,
                        light
                );
            } else {
                renderImageRegion(
                        blockEntity.getCurrentImage(),
                        poseStack,
                        buffer,
                        planeCenter,
                        axis,
                        normal,
                        width,
                        topY,
                        bottomY,
                        0.0F,
                        visibleV,
                        pos,
                        light
                );
            }

            renderHem(poseStack, buffer, axis, width, bottomY, light);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderWipe(
            RollCurtainBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            Vec3 center,
            Vec3 axis,
            Vec3 normal,
            float width,
            float visibleHeight,
            float visibleV,
            float topY,
            float bottomY,
            BlockPos pos,
            int light
    ) {
        float progress = blockEntity.getWipeTransitionProgress(partialTick);

        float wipeHeight = visibleHeight * progress;
        float wipeV = visibleV * progress;
        float wipeY = topY - wipeHeight;

        if (wipeHeight > 0.001F) {
            renderImageRegion(
                    blockEntity.getWipeToImage(),
                    poseStack,
                    buffer,
                    center,
                    axis,
                    normal,
                    width,
                    topY,
                    wipeY,
                    0.0F,
                    wipeV,
                    pos,
                    light
            );
        }

        if (visibleHeight > wipeHeight + 0.001F) {
            renderImageRegion(
                    blockEntity.getWipeFromImage(),
                    poseStack,
                    buffer,
                    center,
                    axis,
                    normal,
                    width,
                    wipeY,
                    bottomY,
                    wipeV,
                    visibleV,
                    pos,
                    light
            );
        }
    }

    private static void renderImageRegion(
            String filename,
            PoseStack poseStack,
            MultiBufferSource buffer,
            Vec3 center,
            Vec3 axis,
            Vec3 normal,
            float width,
            float topY,
            float bottomY,
            float vTop,
            float vBottom,
            BlockPos pos,
            int light
    ) {
        if (bottomY >= topY || vBottom <= vTop) {
            return;
        }

        ResourceLocation texture = filename == null
                ? null
                : RollCurtainTextureCache.getOrRequest(filename, pos);

        VertexConsumer consumer = buffer.getBuffer(
                texture == null
                        ? RenderType.entitySolid(WHITE_TEXTURE)
                        : RenderType.entityCutoutNoCull(texture)
        );

        drawVerticalQuad(
                consumer,
                poseStack,
                center,
                axis,
                normal,
                width,
                topY,
                bottomY,
                0xFFFFFFFF,
                light,
                1.0F,
                vTop,
                0.0F,
                vBottom
        );
    }

    private static void renderRoller(
            PoseStack poseStack,
            MultiBufferSource buffer,
            Vec3 axis,
            float width,
            int light
    ) {
        float halfLength = width * 0.5F + 0.055F;
        float radius = ROLLER_RADIUS;

        float minX;
        float maxX;
        float minZ;
        float maxZ;

        if (Math.abs(axis.x) > 0.5) {
            minX = 0.5F - halfLength;
            maxX = 0.5F + halfLength;
            minZ = 0.5F - radius;
            maxZ = 0.5F + radius;
        } else {
            minX = 0.5F - radius;
            maxX = 0.5F + radius;
            minZ = 0.5F - halfLength;
            maxZ = 0.5F + halfLength;
        }

        drawCuboid(
                buffer.getBuffer(RenderType.entitySolid(WHITE_TEXTURE)),
                poseStack,
                minX,
                ROLLER_Y - radius,
                minZ,
                maxX,
                ROLLER_Y + radius,
                maxZ,
                METAL_COLOR,
                light
        );
    }

    private static void renderHem(
            PoseStack poseStack,
            MultiBufferSource buffer,
            Vec3 axis,
            float width,
            float bottomY,
            int light
    ) {
        float halfLength = width * 0.5F;
        float halfDepth = 0.025F;
        float halfHeight = 0.025F;

        float minX;
        float maxX;
        float minZ;
        float maxZ;

        if (Math.abs(axis.x) > 0.5) {
            minX = 0.5F - halfLength;
            maxX = 0.5F + halfLength;
            minZ = 0.5F - halfDepth;
            maxZ = 0.5F + halfDepth;
        } else {
            minX = 0.5F - halfDepth;
            maxX = 0.5F + halfDepth;
            minZ = 0.5F - halfLength;
            maxZ = 0.5F + halfLength;
        }

        drawCuboid(
                buffer.getBuffer(RenderType.entitySolid(WHITE_TEXTURE)),
                poseStack,
                minX,
                bottomY - halfHeight,
                minZ,
                maxX,
                bottomY + halfHeight,
                maxZ,
                HEM_COLOR,
                light
        );
    }

    private static void drawVerticalQuad(
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 center,
            Vec3 axis,
            Vec3 normal,
            float width,
            float topY,
            float bottomY,
            int color,
            int light,
            float u0,
            float v0,
            float u1,
            float v1
    ) {
        Vec3 leftTop = center
                .add(axis.scale(-width * 0.5))
                .add(0.0, topY, 0.0);

        Vec3 rightTop = center
                .add(axis.scale(width * 0.5))
                .add(0.0, topY, 0.0);

        Vec3 rightBottom = center
                .add(axis.scale(width * 0.5))
                .add(0.0, bottomY, 0.0);

        Vec3 leftBottom = center
                .add(axis.scale(-width * 0.5))
                .add(0.0, bottomY, 0.0);

        drawQuad(
                consumer,
                poseStack,
                leftTop,
                rightTop,
                rightBottom,
                leftBottom,
                normal,
                color,
                light,
                u0,
                v0,
                u1,
                v1
        );
    }

    private static void drawCuboid(
            VertexConsumer consumer,
            PoseStack poseStack,
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            int color,
            int light
    ) {
        Vec3 p000 = new Vec3(minX, minY, minZ);
        Vec3 p001 = new Vec3(minX, minY, maxZ);
        Vec3 p010 = new Vec3(minX, maxY, minZ);
        Vec3 p011 = new Vec3(minX, maxY, maxZ);
        Vec3 p100 = new Vec3(maxX, minY, minZ);
        Vec3 p101 = new Vec3(maxX, minY, maxZ);
        Vec3 p110 = new Vec3(maxX, maxY, minZ);
        Vec3 p111 = new Vec3(maxX, maxY, maxZ);

        drawQuad(consumer, poseStack, p001, p101, p111, p011,
                new Vec3(0, 0, 1), color, light, 0, 0, 1, 1);

        drawQuad(consumer, poseStack, p100, p000, p010, p110,
                new Vec3(0, 0, -1), color, light, 0, 0, 1, 1);

        drawQuad(consumer, poseStack, p000, p001, p011, p010,
                new Vec3(-1, 0, 0), color, light, 0, 0, 1, 1);

        drawQuad(consumer, poseStack, p101, p100, p110, p111,
                new Vec3(1, 0, 0), color, light, 0, 0, 1, 1);

        drawQuad(consumer, poseStack, p010, p011, p111, p110,
                new Vec3(0, 1, 0), color, light, 0, 0, 1, 1);

        drawQuad(consumer, poseStack, p000, p100, p101, p001,
                new Vec3(0, -1, 0), color, light, 0, 0, 1, 1);
    }

    private static void drawQuad(
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 a,
            Vec3 b,
            Vec3 c,
            Vec3 d,
            Vec3 normal,
            int color,
            int light,
            float u0,
            float v0,
            float u1,
            float v1
    ) {
        PoseStack.Pose pose = poseStack.last();

        vertex(consumer, pose, a, color, u0, v0, light, normal);
        vertex(consumer, pose, b, color, u1, v0, light, normal);
        vertex(consumer, pose, c, color, u1, v1, light, normal);
        vertex(consumer, pose, d, color, u0, v1, light, normal);
    }

    private static void vertex(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            Vec3 position,
            int color,
            float u,
            float v,
            int light,
            Vec3 normal
    ) {
        consumer.vertex(
                        pose.pose(),
                        (float) position.x,
                        (float) position.y,
                        (float) position.z
                )
                .color(
                        (color >> 16) & 255,
                        (color >> 8) & 255,
                        color & 255,
                        (color >>> 24) & 255
                )
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(
                        pose.normal(),
                        (float) normal.x,
                        (float) normal.y,
                        (float) normal.z
                )
                .endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(RollCurtainBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 512;
    }
}
