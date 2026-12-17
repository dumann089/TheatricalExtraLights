package com.github.dumann089.theatricalextralights.client.render.beam.raymarch;

import com.github.dumann089.theatricalextralights.client.ModShaders;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelManager;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import com.github.dumann089.theatricalextralights.client.render.beam.BeamRenderData;
import com.github.dumann089.theatricalextralights.client.render.beam.FramingShutterRender;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.imabad.theatrical.client.LazyRenderers;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class BeamTextureConeRenderer extends LazyRenderers.LazyRenderer {

    private static final int MAX_BEAMS = 3000;

    private static final ResourceLocation OPEN_GOBO =
            new ResourceLocation("theatricalextralights", "textures/gobos/generic_1/open.png");

    private static final RenderType RENDER_TYPE = RenderType.create(
            "beam_texture_cone",
            DefaultVertexFormat.POSITION_COLOR_TEX,
            VertexFormat.Mode.QUADS,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> ModShaders.beamTextureConeShader))
                    .setTextureState(RenderStateShard.NO_TEXTURE)
                    .setTransparencyState(ModShaders.PURE_ADDITIVE_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(RenderStateShard.CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final BeamTextureConeRenderer INSTANCE = new BeamTextureConeRenderer();

    private final BeamSlot[] slots = new BeamSlot[MAX_BEAMS];
    private int activeBeamCount;

    private BeamTextureConeRenderer() {
        for (int i = 0; i < MAX_BEAMS; i++) {
            slots[i] = new BeamSlot();
        }
    }

    public static void submit(BeamRenderData data) {
        INSTANCE.enqueue(data);
    }

    private BeamSlot enqueue(BeamRenderData data) {
        if (data == null
                || !TheatricalExtraLightsConfig.isVolumetricBeamEnabled()
                || data.intensity() <= 0.0f
                || !ModShaders.canUseTextureCone()) {
            return null;
        }

        if (activeBeamCount == 0) {
            SceneDepthCopy.beginFrame();
            LazyRenderers.addLazyRender(this);
        }

        int limit = Math.min(
                MAX_BEAMS,
                Math.max(1, TheatricalExtraLightsConfig.getRaymarchMaxBeamsPerFrame())
        );

        if (activeBeamCount >= limit) {
            return null;
        }

        float maxDistance = TheatricalExtraLightsConfig.getVolumetricBeamDistance();
        float length = Math.min(data.scanLen(), maxDistance);

        if (length <= 0.01f) {
            return null;
        }

        Vec3 direction = normalize(data.beamDir());
        if (direction.lengthSqr() < 1.0e-8) {
            return null;
        }

        Vec3 rawU = data.axisU().subtract(direction.scale(data.axisU().dot(direction)));
        if (rawU.lengthSqr() < 1.0e-8) {
            return null;
        }

        Vec3 axisU = normalize(rawU);
        Vec3 axisV = normalize(direction.cross(axisU));

        if (axisV.lengthSqr() < 1.0e-8) {
            return null;
        }

        if (axisV.dot(data.axisV()) < 0.0) {
            axisV = axisV.scale(-1.0);
        }

        float widthScale = Math.max(data.widthScale(), 0.05f);
        float heightScale = Math.max(data.heightScale(), 0.05f);
        float projectedRadius = Math.max(
                Math.max(data.baseRadius(), 0.025f),
                length * Math.max(data.tanHalfAngle(), 1.0e-4f)
        );

        BeamSlot slot = slots[activeBeamCount];

        slot.originX = (float) (data.fixturePos().getX() + data.origin().x);
        slot.originY = (float) (data.fixturePos().getY() + data.origin().y);
        slot.originZ = (float) (data.fixturePos().getZ() + data.origin().z);

        slot.dirX = (float) direction.x;
        slot.dirY = (float) direction.y;
        slot.dirZ = (float) direction.z;

        slot.uX = (float) axisU.x;
        slot.uY = (float) axisU.y;
        slot.uZ = (float) axisU.z;

        slot.vX = (float) axisV.x;
        slot.vY = (float) axisV.y;
        slot.vZ = (float) axisV.z;

        slot.length = length;
        slot.radiusU = Math.max(0.025f, projectedRadius * widthScale);
        slot.radiusV = Math.max(0.025f, projectedRadius * heightScale);

        ColorWheelSnapshot wheel = data.colorWheel();
        if (wheel == null || !wheel.enabled()) {
            ColorWheelSnapshot blockWheel = ColorWheelManager.getSnapshot(
                    data.level(),
                    data.fixturePos(),
                    0.0f
            );
            if (blockWheel.enabled()) {
                wheel = blockWheel;
            }
        }
        slot.colorWheel = wheel != null ? wheel : ColorWheelSnapshot.DISABLED;
        slot.color = slot.colorWheel.enabled()
                ? slot.colorWheel.colorA()
                : data.color() & 0xFFFFFF;

        slot.intensity = data.intensity();
        slot.goboTexture = data.goboTexture() != null ? data.goboTexture() : OPEN_GOBO;
        slot.nextGoboTexture = data.nextGoboTexture() != null
                ? data.nextGoboTexture()
                : slot.goboTexture;
        slot.goboRotation = data.goboRotation();
        slot.wheelTransition = data.wheelTransition();
        slot.shutters = data.shutters();
        slot.animation = data.animation();

        activeBeamCount++;
        return slot;
    }

    @Override
    public void render(
            MultiBufferSource.BufferSource bufferSource,
            PoseStack poseStack,
            Camera camera,
            float partialTick
    ) {
        boolean posePushed = false;

        try {
            if (activeBeamCount == 0) {
                return;
            }

            SceneDepthCopy.flushOpaqueAndCapture(bufferSource);
            bufferSource.endBatch();

            ShaderInstance shader = ModShaders.beamTextureConeShader;
            if (shader == null || !SceneDepthCopy.hasDepth()) {
                return;
            }

            Minecraft mc = Minecraft.getInstance();
            Matrix4f invProj = new Matrix4f(RenderSystem.getProjectionMatrix()).invert();
            Vec3 cameraPos = camera.getPosition();

            poseStack.pushPose();
            posePushed = true;
            poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
            Matrix4f viewMatrix = new Matrix4f(poseStack.last().pose());

            int depthTexture = SceneDepthCopy.getDepthTextureId();
            float screenWidth = mc.getMainRenderTarget().width;
            float screenHeight = mc.getMainRenderTarget().height;

            for (int i = 0; i < activeBeamCount; i++) {
                BeamSlot slot = slots[i];

                Vector4f originVS = transform(viewMatrix, slot.originX, slot.originY, slot.originZ, 1.0f);
                Vector4f directionVS = transform(viewMatrix, slot.dirX, slot.dirY, slot.dirZ, 0.0f);
                Vector4f axisUVS = transform(viewMatrix, slot.uX, slot.uY, slot.uZ, 0.0f);
                Vector4f axisVVS = transform(viewMatrix, slot.vX, slot.vY, slot.vZ, 0.0f);

                directionVS.normalize3();
                axisUVS.normalize3();
                axisVVS.normalize3();

                ColorWheelSnapshot wheel = slot.colorWheel != null
                        ? slot.colorWheel
                        : ColorWheelSnapshot.DISABLED;

                float red = wheel.enabled()
                        ? 1.0f
                        : ((slot.color >> 16) & 255) / 255.0f;
                float green = wheel.enabled()
                        ? 1.0f
                        : ((slot.color >> 8) & 255) / 255.0f;
                float blue = wheel.enabled()
                        ? 1.0f
                        : (slot.color & 255) / 255.0f;

                shader.safeGetUniform("InvProjMat").set(invProj);
                shader.safeGetUniform("BeamOrigin").set(originVS.x, originVS.y, originVS.z);
                shader.safeGetUniform("BeamDir").set(directionVS.x, directionVS.y, directionVS.z);
                shader.safeGetUniform("AxisU").set(axisUVS.x, axisUVS.y, axisUVS.z);
                shader.safeGetUniform("AxisV").set(axisVVS.x, axisVVS.y, axisVVS.z);

                shader.safeGetUniform("BeamLength").set(slot.length);
                shader.safeGetUniform("RadiusU").set(slot.radiusU);
                shader.safeGetUniform("RadiusV").set(slot.radiusV);
                shader.safeGetUniform("BeamColor").set(red, green, blue);
                shader.safeGetUniform("Intensity").set(slot.intensity);

                applyColorWheelUniforms(shader, wheel);

                shader.safeGetUniform("GoboRotation").set(slot.goboRotation);
                shader.safeGetUniform("WheelTransition").set(slot.wheelTransition);

                shader.safeGetUniform("OutlineWidth").set(1.25f);
                shader.safeGetUniform("OutlineStrength").set(3.0f);
                shader.safeGetUniform("DepthSoftness").set(0.04f);
                shader.safeGetUniform("StepCount").set(24);
                shader.safeGetUniform("ScreenSize").set(screenWidth, screenHeight);

                FramingShutterRender.applyUniforms(shader, slot.shutters);
                RaymarchBeamRenderer.applyAnimationUniforms(shader, slot.animation);

                RENDER_TYPE.setupRenderState();
                try {
                    RenderSystem.setShader(() -> shader);

                    RenderSystem.setShaderTexture(0, slot.goboTexture);
                    shader.setSampler("Sampler0", RenderSystem.getShaderTexture(0));

                    RenderSystem.setShaderTexture(1, depthTexture);
                    shader.setSampler("Sampler1", depthTexture);

                    RenderSystem.setShaderTexture(2, slot.nextGoboTexture);
                    shader.setSampler("Sampler2", RenderSystem.getShaderTexture(2));

                    ResourceLocation animationTexture = slot.animation != null
                            && slot.animation.texture() != null
                            ? slot.animation.texture()
                            : OPEN_GOBO;

                    RenderSystem.setShaderTexture(3, animationTexture);
                    shader.setSampler("Sampler3", RenderSystem.getShaderTexture(3));

                    shader.apply();

                    Tesselator tessellator = Tesselator.getInstance();
                    BufferBuilder builder = tessellator.getBuilder();
                    builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);

                    emitProxy(builder, viewMatrix, slot);
                    BufferUploader.drawWithShader(builder.end());
                } finally {
                    RENDER_TYPE.clearRenderState();
                }
            }
        } finally {
            if (posePushed) {
                poseStack.popPose();
            }
            activeBeamCount = 0;
        }
    }

    public static void applyColorWheelUniforms(
            ShaderInstance shader,
            ColorWheelSnapshot wheel
    ) {
        ColorWheelSnapshot state = wheel != null
                ? wheel
                : ColorWheelSnapshot.DISABLED;

        shader.safeGetUniform("ColorWheelEnabled").set(state.enabled() ? 1.0F : 0.0F);
        shader.safeGetUniform("ColorWheelSplit").set(state.split() ? 1.0F : 0.0F);
        shader.safeGetUniform("ColorWheelBlend").set(state.blend());

        shader.safeGetUniform("ColorWheelColorA").set(
                ((state.colorA() >> 16) & 255) / 255.0F,
                ((state.colorA() >> 8) & 255) / 255.0F,
                (state.colorA() & 255) / 255.0F
        );

        shader.safeGetUniform("ColorWheelColorB").set(
                ((state.colorB() >> 16) & 255) / 255.0F,
                ((state.colorB() >> 8) & 255) / 255.0F,
                (state.colorB() & 255) / 255.0F
        );

        shader.safeGetUniform("ColorWheelNextColorA").set(
                ((state.nextColorA() >> 16) & 255) / 255.0F,
                ((state.nextColorA() >> 8) & 255) / 255.0F,
                (state.nextColorA() & 255) / 255.0F
        );

        shader.safeGetUniform("ColorWheelNextColorB").set(
                ((state.nextColorB() >> 16) & 255) / 255.0F,
                ((state.nextColorB() >> 8) & 255) / 255.0F,
                (state.nextColorB() & 255) / 255.0F
        );

        shader.safeGetUniform("ColorWheelNormal").set(state.normalX(), state.normalY());
        shader.safeGetUniform("ColorWheelOffset").set(state.offset());
        shader.safeGetUniform("ColorWheelSeamWidth").set(state.seamWidth());
    }

    private static Vec3 normalize(Vec3 value) {
        double length = value.length();
        return length > 1.0e-8 ? value.scale(1.0 / length) : Vec3.ZERO;
    }

    private static Vector4f transform(Matrix4f matrix, float x, float y, float z, float w) {
        Vector4f result = new Vector4f(x, y, z, w);
        matrix.transform(result);
        return result;
    }

    private static void emitProxy(BufferBuilder builder, Matrix4f matrix, BeamSlot slot) {
        float[][] corners = new float[8][3];

        for (int iz = 0; iz < 2; iz++) {
            for (int iy = 0; iy < 2; iy++) {
                for (int ix = 0; ix < 2; ix++) {
                    float u = ix == 0 ? -slot.radiusU : slot.radiusU;
                    float v = iy == 0 ? -slot.radiusV : slot.radiusV;
                    float z = iz == 0 ? 0.0f : slot.length;

                    int index = ix + iy * 2 + iz * 4;

                    corners[index][0] = slot.originX + slot.uX * u + slot.vX * v + slot.dirX * z;
                    corners[index][1] = slot.originY + slot.uY * u + slot.vY * v + slot.dirY * z;
                    corners[index][2] = slot.originZ + slot.uZ * u + slot.vZ * v + slot.dirZ * z;
                }
            }
        }

        emitQuad(builder, matrix, corners[6], corners[7], corners[5], corners[4]);
        emitQuad(builder, matrix, corners[3], corners[2], corners[0], corners[1]);
        emitQuad(builder, matrix, corners[7], corners[3], corners[1], corners[5]);
        emitQuad(builder, matrix, corners[2], corners[6], corners[4], corners[0]);
        emitQuad(builder, matrix, corners[2], corners[3], corners[7], corners[6]);
        emitQuad(builder, matrix, corners[4], corners[5], corners[1], corners[0]);
    }

    private static void emitQuad(
            BufferBuilder builder,
            Matrix4f matrix,
            float[] p0,
            float[] p1,
            float[] p2,
            float[] p3
    ) {
        builder.vertex(matrix, p0[0], p0[1], p0[2]).color(255, 255, 255, 255).uv(0, 0).endVertex();
        builder.vertex(matrix, p1[0], p1[1], p1[2]).color(255, 255, 255, 255).uv(1, 0).endVertex();
        builder.vertex(matrix, p2[0], p2[1], p2[2]).color(255, 255, 255, 255).uv(1, 1).endVertex();
        builder.vertex(matrix, p3[0], p3[1], p3[2]).color(255, 255, 255, 255).uv(0, 1).endVertex();
    }

    @Override
    public Vec3 getPos(float partialTick) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static final class BeamSlot {
        float originX;
        float originY;
        float originZ;

        float dirX;
        float dirY;
        float dirZ;

        float uX;
        float uY;
        float uZ;

        float vX;
        float vY;
        float vZ;

        float length;
        float radiusU;
        float radiusV;

        int color;
        float intensity;
        ColorWheelSnapshot colorWheel = ColorWheelSnapshot.DISABLED;

        ResourceLocation goboTexture;
        ResourceLocation nextGoboTexture;

        float goboRotation;
        float wheelTransition;

        com.github.dumann089.theatricalextralights.util.FramingShutterState.Snapshot shutters;
        BeamRenderData.Animation animation;
    }
}
