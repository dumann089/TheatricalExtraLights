package com.github.dumann089.theatricalextralights.client.blockentities;

import com.github.dumann089.theatricalextralights.client.*;
import com.github.dumann089.theatricalextralights.client.gobo.GoboLibrary;
import com.github.dumann089.theatricalextralights.client.render.beam.BeamRenderData;
import com.github.dumann089.theatricalextralights.client.render.beam.BeamSpotState;
import com.github.dumann089.theatricalextralights.client.render.beam.VolumetricBeamRenderer;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.github.dumann089.theatricalextralights.util.FixtureMountTransform;
import com.github.dumann089.theatricalextralights.util.FixtureResizerController;
import com.mojang.blaze3d.vertex.PoseStack;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasColorWheel;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelManager;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.imabad.theatrical.compat.ModCompat;
import net.minecraft.util.Mth;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import dev.imabad.theatrical.blocks.HangableBlock;
import dev.imabad.theatrical.blocks.light.MovingLightBlock;
import dev.imabad.theatrical.client.blockentities.FixtureRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.WeakHashMap;
import java.util.function.Consumer;

public abstract class ExtraLightsFixtureRenderer<T extends BaseLightBlockEntity> extends FixtureRenderer<T> {
    /**
     * Per-block-entity volumetric renderers. Stored here in the base class so every
     * subclass gets cache isolation between multiple placed fixtures for free.
     */
    private final WeakHashMap<T, java.util.Map<Integer, VolumetricBeamRenderer>> volumetricRenderers = new WeakHashMap<>();

    public ExtraLightsFixtureRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    /** Beam is managed in {@code beforeRenderBeam} — avoids the double-render from Theatrical. */
    @Override
    public boolean shouldRenderBeam(T blockEntity) {
        return false;
    }

    /** Pas de faisceau volumétrique parent (disques devant le bloc). */
    @Override
    public void render(T blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource multiBufferSource,
                       int packedLight, int packedOverlay) {
        poseStack.pushPose();
        // renderModel duplicates hang/pan/tilt and never called preparePoseStack — apply mount here
        // so the wrench moves the block model (beams already apply mount in preparePoseStack).
        FixtureMountTransform.apply(poseStack, blockEntity);
        FixtureResizerController.apply(poseStack, blockEntity);
        VertexConsumer vertexConsumer = multiBufferSource.getBuffer(RenderType.cutout());
        BlockState blockState = blockEntity.getBlockState();
        boolean isFlipped = blockEntity.isUpsideDown();
        boolean isHanging = ((HangableBlock) blockState.getBlock()).isHanging(blockEntity.getLevel(), blockEntity.getBlockPos());
        Direction facing = blockState.getValue(MovingLightBlock.FACING);
        renderModel(blockEntity, poseStack, vertexConsumer, facing, partialTick, isFlipped, blockState, isHanging, packedLight, packedOverlay);
        beforeRenderBeam(blockEntity, poseStack, vertexConsumer, multiBufferSource, facing, partialTick, isFlipped, blockState, isHanging, packedLight, packedOverlay);
        poseStack.popPose();
    }

    // ── Central volumetric beam helper ──────────────────────────────────────

    /**
     * Builds a {@link BeamRenderData} from the fixture's current pan/tilt/zoom state and
     * submits it to this block-entity's {@link VolumetricBeamRenderer}.
     *
     * <p>Call this inside your {@code beforeRenderBeam} after the early intensity check.
     * The PoseStack passed in is the one already translated to world-space for this block
     * (i.e. the one you received in {@code beforeRenderBeam}), <strong>before</strong>
     * calling {@code preparePoseStack}.
     *
     * @param blockEntity   the fixture being rendered
     * @param facing        block facing direction
     * @param partialTicks  interpolation factor
     * @param isFlipped     whether the fixture is mounted flipped
     * @param blockState    current block state
     * @param isHanging     whether the fixture is hanging
     * @param lensOffset    local-space offset from the block origin to the lens exit point
     * @param minAngleDeg   minimum cone half-angle in degrees (zoom at 0)
     * @param maxAngleDeg   maximum cone half-angle in degrees (zoom at 255)
     * @param goboLibrary   GoboLibrary entry for this fixture (used for the gobo texture)
     * @param goboSlot      current gobo slot index from the block entity
     * @param widthScale    U-axis scale — 1.0f for circular spots, >1.0f for bar fixtures
     * @param heightScale   V-axis scale — 1.0f for circular spots, <1.0f for bar fixtures
     */

    /**
     * Publie la geometrie du cone pour que la tache lumineuse s'y cale.
     *
     * <p>Appele uniquement par les projecteurs dont le cone <b>varie</b> : les lyres a focus,
     * quand l'angle max depasse l'angle min, et les lyres a gobo, dont le zoom ouvre le cone de
     * 1 a 19 degres. Les appareils a cone fixe — les PAR, dont l'angle min egale l'angle max —
     * ne publient rien et gardent le dimensionnement d'origine de Theatrical, tout comme les
     * strobes et blinders, qui surchargent deja {@code getLightSpread()}.
     *
     * <p>Publie sans condition de rendu : la tache depend de la geometrie du cone, pas de ce qui
     * est effectivement dessine. Un projecteur dont le faisceau s'eteint avant l'obstacle eclaire
     * quand meme la surface.
     */
    protected void publishCone(T blockEntity, BeamRenderData data) {
        if (blockEntity.getLevel() == null) return;
        BeamSpotState.publish(
                data.fixturePos(),
                data.tanHalfAngle(),
                data.baseRadius(),
                Math.max(data.widthScale(), data.heightScale()),
                blockEntity.getLevel().getGameTime()
        );
    }

    protected void submitVolumetricBeam(
            T blockEntity,
            PoseStack beamPose,      // ← es PoseStack, NO Direction
            float partialTicks,
            float minAngleDeg,
            float maxAngleDeg,
            GoboLibrary goboLibrary,
            int goboSlot,
            float focusNorm,
            float widthScale,
            float heightScale,
            int beamIndex,
            int customColor,
            float customIntensity,
            float baseRadius
    ) {
        submitVolumetricBeam(blockEntity, beamPose, partialTicks, minAngleDeg, maxAngleDeg, goboLibrary, goboSlot,
                focusNorm, widthScale, heightScale, beamIndex, customColor, customIntensity, baseRadius,
                (float) blockEntity.getDistance());
    }

    /** Meme chose, avec une longueur de faisceau imposee (bornee par l'appelant a la distance de l'obstacle). */
    protected void submitVolumetricBeam(
            T blockEntity,
            PoseStack beamPose,
            float partialTicks,
            float minAngleDeg,
            float maxAngleDeg,
            GoboLibrary goboLibrary,
            int goboSlot,
            float focusNorm,
            float widthScale,
            float heightScale,
            int beamIndex,
            int customColor,
            float customIntensity,
            float baseRadius,
            float length
    ) {
        if (!TheatricalExtraLightsConfig.isVolumetricBeamEnabled() || customIntensity <= 0.0f) return;

        org.joml.Matrix4f headMatrix = beamPose.last().pose();
        Vec3 origin = new Vec3(headMatrix.m30(), headMatrix.m31(), headMatrix.m32());
        Vec3 axisU = new Vec3(headMatrix.m00(), headMatrix.m01(), headMatrix.m02()).normalize();
        Vec3 axisV = new Vec3(headMatrix.m10(), headMatrix.m11(), headMatrix.m12()).normalize();
        Vec3 beamDir = new Vec3(-headMatrix.m20(), -headMatrix.m21(), -headMatrix.m22()).normalize();

        float tanHalfAngle = (float) Math.tan(Math.toRadians(minAngleDeg + focusNorm * (maxAngleDeg - minAngleDeg)));
        ResourceLocation goboTexture = (goboLibrary != null) ? goboLibrary.getTexture(goboSlot) : new ResourceLocation("theatricalextralights", "textures/gobos/generic_1/open.png");

        ColorWheelSnapshot colorWheel = ColorWheelSnapshot.DISABLED;

        if (blockEntity instanceof HasColorWheel hasColorWheel) {
            ColorWheelSnapshot snapshot = hasColorWheel.getColorWheelSnapshot(partialTicks);

            if (snapshot != null) {
                colorWheel = snapshot;
            }
        }

        int beamColor = colorWheel.enabled() ? 0xFFFFFF : customColor;

        BeamRenderData renderData = new BeamRenderData(
                blockEntity.getBlockPos(),
                origin,
                beamDir,
                axisU,
                axisV,
                focusNorm,
                length,
                tanHalfAngle,
                beamColor,
                customIntensity,
                goboTexture,
                goboTexture,
                0.0F,
                0.0F,
                blockEntity.getLevel(),
                widthScale,
                heightScale,
                baseRadius
        ).withColorWheel(colorWheel);

        // Cone variable = lyre a focus. Un PAR a minAngleDeg == maxAngleDeg et ne publie rien.
        if (maxAngleDeg > minAngleDeg + 1.0e-3f) {
            publishCone(blockEntity, renderData);
        }

        volumetricRenderers.computeIfAbsent(blockEntity, k -> new java.util.HashMap<>())
                .computeIfAbsent(beamIndex, k -> new VolumetricBeamRenderer())
                .render(renderData, new PoseStack());
    }
    // ── Strobes ─────────────────────────────────────────────────────────────

    /**
     * Flash vu de la camera : face emissive et coeur surexpose (si {@code drawFace}), puis halo.
     * A appeler depuis un LazyRenderer.
     *
     * @param headTransform place une pose locale au bloc sur la tete (preparePoseStack, etc.)
     */
    protected void renderStrobeFlash(MultiBufferSource.BufferSource bufferSource, PoseStack viewPose, Camera camera,
                                     T blockEntity, Consumer<PoseStack> headTransform,
                                     StrobeVisualEffects.Face face, int color, float level, boolean drawFace) {
        if (level <= 0f) return;
        Vec3 blockOffset = Vec3.atLowerCornerOf(blockEntity.getBlockPos()).subtract(camera.getPosition());

        if (drawFace) {
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            viewPose.pushPose();
            viewPose.translate(blockOffset.x, blockOffset.y, blockOffset.z);
            headTransform.accept(viewPose);
            face.apply(viewPose);
            StrobeVisualEffects.renderFace(bufferSource, viewPose, face, r, g, b, (int) (Math.min(1f, level) * 255f));
            StrobeVisualEffects.renderHotCore(bufferSource, viewPose, face, color, level);
            viewPose.popPose();
        }

        PoseStack faceWorld = new PoseStack();
        faceWorld.translate(blockOffset.x, blockOffset.y, blockOffset.z);
        headTransform.accept(faceWorld);
        face.apply(faceWorld);
        StrobeVisualEffects.renderHalo(bufferSource, viewPose, camera, faceWorld, color, level);
    }

    // ── Vertex helpers ──────────────────────────────────────────────────────

    // BEAM_VANILLA
    private static void addVertexPC(VertexConsumer vc, Matrix4f m,
                                    int r, int g, int b, int a,
                                    float x, float y, float z) {
        vc.vertex(m, x, y, z)
                .color(r, g, b, a)
                .endVertex();
    }

    // BEAM_SHADERS
    private static void addVertexPCTL(VertexConsumer vc, Matrix4f m,
                                      int r, int g, int b, int a,
                                      float x, float y, float z) {
        vc.vertex(m, x, y, z)
                .color(r, g, b, a)
                .endVertex();
    }

    public static void addBeamVertex(VertexConsumer vc, Matrix4f m,
                                      int r, int g, int b, int a,
                                      float x, float y, float z) {
        if (Beam2DRenderTypes.isShadersActive()) {
            addVertexPCTL(vc, m, r, g, b, a, x, y, z);
        } else {
            addVertexPC(vc, m, r, g, b, a, x, y, z);
        }
    }

    private static void addLensVertex(VertexConsumer vc, Matrix4f m,
                                      int r, int g, int b, int a,
                                      float x, float y, float z,
                                      float u, float v) {
        vc.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .uv2(LightTexture.FULL_BRIGHT)
                .endVertex();
    }

    /** Blends a color channel toward white. amount=0 keeps the color, 1 = pure white. */
    private static int whiten(int channel, float amount) {
        return (int) Math.min(255, channel + (255 - channel) * amount);
    }

    // ── Beam 2D ─────────────────────────────────────────────────────────────

    protected void renderLightBeam2D(VertexConsumer builder, PoseStack stack, T tileEntityFixture, Camera camera, float alpha, float beamSize, float length, int color, float focusMultiplier) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float intensity = 0.65f;
        int a = (int) (alpha * 255 * intensity);

        length += 2.5f;
        float endSize = beamSize + (tileEntityFixture.getFocus() * focusMultiplier);

        stack.pushPose();

        Matrix4f inverseMatrix = new Matrix4f(stack.last().pose()).invert();
        org.joml.Vector4f toCameraLocal = inverseMatrix.transform(new org.joml.Vector4f(0, 0, 0, 1));

        float angle = 0;
        if (Math.abs(toCameraLocal.x) > 0.001f || Math.abs(toCameraLocal.y) > 0.001f) {
            angle = (float) Math.atan2(toCameraLocal.y, toCameraLocal.x);
        }

        stack.mulPose(new org.joml.Quaternionf().rotateZ(angle - (float)(Math.PI / 2)));

        Matrix4f m = stack.last().pose();

        addBeamVertex(builder, m, r, g, b, a, -beamSize, 0,  0);
        addBeamVertex(builder, m, r, g, b, a,  beamSize, 0,  0);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);

        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, a,  beamSize, 0,  0);
        addBeamVertex(builder, m, r, g, b, a, -beamSize, 0,  0);

        stack.popPose();
    }

    protected void renderLightBeam2DForwardOnly(VertexConsumer builder, PoseStack stack, T tileEntityFixture,
                                                Camera camera, float alpha, float beamSize, float length,
                                                int color, float focusMultiplier) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float intensity = 0.65f;
        int a = (int) (alpha * 255 * intensity);

        length += 2.5f;
        float endSize = beamSize + (tileEntityFixture.getFocus() * focusMultiplier);
        float nearClip = 0.35f;
        float nearSize = beamSize * 0.55f;

        stack.pushPose();

        Matrix4f inverseMatrix = new Matrix4f(stack.last().pose()).invert();
        org.joml.Vector4f toCameraLocal = inverseMatrix.transform(new org.joml.Vector4f(0, 0, 0, 1));

        float angle = 0;
        if (Math.abs(toCameraLocal.x) > 0.001f || Math.abs(toCameraLocal.y) > 0.001f) {
            angle = (float) Math.atan2(toCameraLocal.y, toCameraLocal.x);
        }

        stack.mulPose(new org.joml.Quaternionf().rotateZ(angle - (float) (Math.PI / 2)));

        Matrix4f m = stack.last().pose();

        addBeamVertex(builder, m, r, g, b, a, -nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, a,  nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);

        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, a,  nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, a, -nearSize, 0, -nearClip);

        stack.popPose();
    }

    protected void renderLightBeam2DFixedForward(VertexConsumer builder, PoseStack stack, T tileEntityFixture,
                                                 float alpha, float beamSize, float length,
                                                 int color, float focusMultiplier) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float intensity = 0.65f;
        int a = (int) (alpha * 255 * intensity);

        length += 2.5f;
        float endSize = beamSize + (tileEntityFixture.getFocus() * focusMultiplier);
        float nearClip = 0.35f;
        float nearSize = beamSize * 0.55f;

        Matrix4f m = stack.last().pose();

        addBeamVertex(builder, m, r, g, b, a, -nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, a,  nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);

        addBeamVertex(builder, m, r, g, b, 0, -endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, 0,  endSize,  0, -length);
        addBeamVertex(builder, m, r, g, b, a,  nearSize, 0, -nearClip);
        addBeamVertex(builder, m, r, g, b, a, -nearSize, 0, -nearClip);
    }

    protected void renderLightBeam4DForwardOnly(VertexConsumer builder, PoseStack stack, T tileEntityFixture,
                                                float partialTicks, float alpha, float beamSize,
                                                float length, int color, float focusMultiplier) {
        float endMultiplier = 1 + tileEntityFixture.getFocus() * length * focusMultiplier;

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float intensity = 0.65f;
        int a = (int) (alpha * 255 * intensity);

        Matrix4f m = stack.last().pose();

        length += 4.0f;
        float end = endMultiplier;
        float nearClip = 0.35f;
        float near = beamSize * 0.55f;
        float nearEnd = near * end;

        addBeamVertex(builder, m, r, g, b, 0,  nearEnd,  nearEnd, -length);
        addBeamVertex(builder, m, r, g, b, a,  near,     near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, a,  near,    -near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, 0,  nearEnd, -nearEnd, -length);

        addBeamVertex(builder, m, r, g, b, 0, -nearEnd, -nearEnd, -length);
        addBeamVertex(builder, m, r, g, b, a, -near,    -near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, a, -near,     near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, 0, -nearEnd,  nearEnd, -length);

        addBeamVertex(builder, m, r, g, b, 0, -nearEnd,  nearEnd, -length);
        addBeamVertex(builder, m, r, g, b, a, -near,     near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, a,  near,     near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, 0,  nearEnd,  nearEnd, -length);

        addBeamVertex(builder, m, r, g, b, 0,  nearEnd, -nearEnd, -length);
        addBeamVertex(builder, m, r, g, b, a,  near,    -near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, a, -near,    -near,    -nearClip);
        addBeamVertex(builder, m, r, g, b, 0, -nearEnd, -nearEnd, -length);
    }


    protected int resolveLensColor(T blockEntity, float partialTicks, int rgbColor) {
        ColorWheelSnapshot wheel = ColorWheelManager.getSnapshot(blockEntity, partialTicks);

        if (!wheel.enabled()) {
            return rgbColor & 0xFFFFFF;
        }

        int colorA = ColorWheelSnapshot.mixRgb(
                wheel.colorA(),
                wheel.nextColorA(),
                wheel.blend()
        );

        if (!wheel.split()) {
            return colorA;
        }

        int colorB = ColorWheelSnapshot.mixRgb(
                wheel.colorB(),
                wheel.nextColorB(),
                wheel.blend()
        );

        float halfSeam = Math.max(wheel.seamWidth() * 0.5F, 1.0E-4F);
        float centerDistance = -wheel.offset();

        float blend = colorWheelSmoothstep(
                -halfSeam,
                halfSeam,
                centerDistance
        );

        return ColorWheelSnapshot.mixRgb(colorA, colorB, blend);
    }

    private static float colorWheelSmoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ── Beam 4D ─────────────────────────────────────────────────────────────

    protected void renderLightBeam4D(VertexConsumer builder, PoseStack stack, T tileEntityFixture,
                                     float partialTicks, float alpha, float beamSize,
                                     float length, int color, float focusMultiplier) {

        float endMultiplier = 1 + tileEntityFixture.getFocus() * length * focusMultiplier;

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float intensity = 0.65f;
        int a = (int) (alpha * 255 * intensity);

        Matrix4f m = stack.last().pose();

        length += 4.0f;
        float end = endMultiplier;

        addBeamVertex(builder, m, r, g, b, 0,  beamSize * end,  beamSize * end, -length);
        addBeamVertex(builder, m, r, g, b, a,  beamSize,        beamSize,        0);
        addBeamVertex(builder, m, r, g, b, a,  beamSize,       -beamSize,        0);
        addBeamVertex(builder, m, r, g, b, 0,  beamSize * end, -beamSize * end, -length);

        addBeamVertex(builder, m, r, g, b, 0, -beamSize * end, -beamSize * end, -length);
        addBeamVertex(builder, m, r, g, b, a, -beamSize,       -beamSize,        0);
        addBeamVertex(builder, m, r, g, b, a, -beamSize,        beamSize,        0);
        addBeamVertex(builder, m, r, g, b, 0, -beamSize * end,  beamSize * end, -length);

        addBeamVertex(builder, m, r, g, b, 0, -beamSize * end,  beamSize * end, -length);
        addBeamVertex(builder, m, r, g, b, a, -beamSize,        beamSize,        0);
        addBeamVertex(builder, m, r, g, b, a,  beamSize,        beamSize,        0);
        addBeamVertex(builder, m, r, g, b, 0,  beamSize * end,  beamSize * end, -length);

        addBeamVertex(builder, m, r, g, b, 0,  beamSize * end, -beamSize * end, -length);
        addBeamVertex(builder, m, r, g, b, a,  beamSize,       -beamSize,        0);
        addBeamVertex(builder, m, r, g, b, a, -beamSize,       -beamSize,        0);
        addBeamVertex(builder, m, r, g, b, 0, -beamSize * end, -beamSize * end, -length);
    }

    // ── Gobo ────────────────────────────────────────────────────────────────

    protected void renderGoboBeams(VertexConsumer builder, PoseStack stack,
                                   T tileEntityFixture, Camera camera,
                                   float alpha, float beamSize, float length, int color,
                                   float focusMultiplier, int beamCount, float spreadAngle) {

        float goboBeamSize = beamSize * 0.4f;

        for (int i = 0; i < beamCount; i++) {
            float baseAngle = ((float) i / beamCount) * (float)(Math.PI * 2);

            stack.pushPose();
            stack.mulPose(new org.joml.Quaternionf().rotateZ(baseAngle));
            stack.mulPose(new org.joml.Quaternionf().rotateX(spreadAngle));

            if (TheatricalExtraLightsConfig.shouldRender2DBeam()) {
                renderLightBeam2D(builder, stack, tileEntityFixture, camera, alpha, goboBeamSize, length, color, focusMultiplier);
            } else {
                renderLightBeam4D(builder, stack, tileEntityFixture, 0f, alpha, goboBeamSize, length, color, focusMultiplier);
            }

            stack.popPose();
        }
    }

    // ── Lens ────────────────────────────────────────────────────────────────

    protected void renderLens(MultiBufferSource multiBufferSource, PoseStack poseStack, float alpha, int color, float size, float translateX, float translateY, float translateZ) {
        if (!TheatricalExtraLightsConfig.shouldRenderLens()) return;

        VertexConsumer lensConsumer = multiBufferSource.getBuffer(LensRenderTypes.LENS);

        final float LENS_WHITEN = 0.65f;

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a  = (int) (alpha * 255);
        int lr = whiten(r, LENS_WHITEN);
        int lg = whiten(g, LENS_WHITEN);
        int lb = whiten(b, LENS_WHITEN);

        poseStack.pushPose();
        poseStack.translate(translateX, translateY, translateZ);

        Matrix4f m1 = poseStack.last().pose();

        addLensVertex(lensConsumer, m1, lr, lg, lb, a, -size,  size, 0f, 0f, 0f);
        addLensVertex(lensConsumer, m1, lr, lg, lb, a,  size,  size, 0f, 1f, 0f);
        addLensVertex(lensConsumer, m1, lr, lg, lb, a,  size, -size, 0f, 1f, 1f);
        addLensVertex(lensConsumer, m1, lr, lg, lb, a, -size, -size, 0f, 0f, 1f);

        poseStack.popPose();
    }

    // ── Lens Glow ───────────────────────────────────────────────────────────
    protected void renderLensGlow(VertexConsumer builder, PoseStack stack, int color, float size, float intensity) {
        final boolean shimmerActive = ModCompat.SHIMMER;
        final float GLOW_WHITEN = shimmerActive ? 0.80f : 0.0f;
        final float intensityFrac = Mth.clamp(intensity / 255f, 0f, 1f);

        // Color original de la lente.
        int cr = (color >> 16) & 0xFF;
        int cg = (color >> 8) & 0xFF;
        int cb = color & 0xFF;

        // Color del bloom usado por Shimmer.
        int pr = (int) (cr * intensityFrac);
        int pg = (int) (cg * intensityFrac);
        int pb = (int) (cb * intensityFrac);

        // Con Shimmer, conservar el núcleo blanquecino original.
        // Sin Shimmer, usar directamente el color real de la lente.
        int r = LensBloomCompat.whiten(cr, GLOW_WHITEN);
        int g = LensBloomCompat.whiten(cg, GLOW_WHITEN);
        int b = LensBloomCompat.whiten(cb, GLOW_WHITEN);
        int a = (int) (255 * intensityFrac);

        // Bloom: só o quad de cor pura. O miolo claro (mesmo tamanho, mesma cor, mais clara) fica sem bloom e é
        // desenhado no fim do frame, depois do raymarch e de todos os beams (ver LensBloomCompat.queueLensCore).
        if (shimmerActive) {
            LensBloomCompat.renderBloomedQuad(stack, pr, pg, pb, size);
        }
        LensBloomCompat.queueLensCore(stack, r, g, b, a, size);

        // Lens flare: so aparece quando a camera olha direto pra lente (ver LensFlareCompat).
        LensFlareCompat.submit(stack, color, size, intensity);
    }
}