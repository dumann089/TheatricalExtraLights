package com.github.dumann089.theatricalextralights.client.blockentities;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasGobo;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelManager;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelSnapshot;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.ManualGoboSettings;
import com.github.dumann089.theatricalextralights.client.render.beam.ProfileHeadRender;
import java.util.ArrayList;
import java.util.List;

import com.github.dumann089.theatricalextralights.client.gobo.GoboDirectLightManager;

import com.github.dumann089.theatricalextralights.util.FixtureMountTransform;
import com.github.dumann089.theatricalextralights.util.GoboFieldAngleSupport;
import com.github.dumann089.theatricalextralights.client.CustomGoboLoader;
import com.github.dumann089.theatricalextralights.client.ModShaders;
import com.github.dumann089.theatricalextralights.client.gobo.GoboWheelAnimator;
import com.github.dumann089.theatricalextralights.client.render.beam.FramingShutterRender;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.github.dumann089.theatricalextralights.util.FramingShutterState;
import com.github.dumann089.theatricalextralights.util.GlobalGoboManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import dev.imabad.theatrical.blocks.HangableBlock;
import dev.imabad.theatrical.client.LazyRenderers;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public class GoboGPUProjector {
    private final Vector4f tmpPos = new Vector4f();
    private final Vector4f tmpDir = new Vector4f();
    private final Vector4f tmpU = new Vector4f();
    private final Vector4f tmpV = new Vector4f();

    // ── Scene colour capture ────────────────────────────────────────────────
    // The gobo is projected onto whatever the camera sees: blocks, mobs, players, armor stands,
    // dropped items, anything. There is no single API that returns "the colour of the thing at this
    // screen position" across all of those at once - but by the time this lazy render runs, the game
    // has already drawn all of it (terrain, entities, item frames, everything) into the main render
    // target. Copying that into our own small texture lets the gobo's shader sample "whatever is
    // really there" directly, regardless of what kind of thing it is, instead of guessing from block
    // data alone (which only ever covers blocks).
    private static int sceneColorTextureId = -1;
    private static int sceneColorWidth = -1;
    private static int sceneColorHeight = -1;
    private static Level sceneColorCaptureLevel;
    private static long sceneColorCaptureGameTime = Long.MIN_VALUE;
    private static int sceneColorCapturePartialBits = Integer.MIN_VALUE;
    private static int sceneColorCaptureWidth = -1;
    private static int sceneColorCaptureHeight = -1;
    private static long sceneColorCameraX = Long.MIN_VALUE;
    private static long sceneColorCameraY = Long.MIN_VALUE;
    private static long sceneColorCameraZ = Long.MIN_VALUE;
    private static int sceneColorCameraPitch = Integer.MIN_VALUE;
    private static int sceneColorCameraYaw = Integer.MIN_VALUE;

    private static int ensureSceneColorTexture(int width, int height) {
        if (sceneColorTextureId == -1) {
            sceneColorTextureId = TextureUtil.generateTextureId();
            GlStateManager._bindTexture(sceneColorTextureId);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        if (sceneColorWidth != width || sceneColorHeight != height) {
            GlStateManager._bindTexture(sceneColorTextureId);
            TextureUtil.prepareImage(sceneColorTextureId, width, height);
            sceneColorWidth = width;
            sceneColorHeight = height;

        }
        return sceneColorTextureId;
    }

    /**
     * Snapshots whatever is currently in the colour buffer we are about to draw the gobo into. Must be
     * called BEFORE the gobo's own translucent quad is drawn (so the gobo itself isn't captured) and
     * while that same render target is still the active one (so the copy actually grabs this frame's
     * terrain/entities, not a stale or unrelated buffer). This does not create a read/write hazard:
     * glCopyTexSubImage2D reads the active framebuffer into a *different*, plain texture object - we
     * are not reading from and writing to the same attachment at once.
     */
    private static int captureSceneColor(int width, int height) {
        int id = ensureSceneColorTexture(width, height);
        GlStateManager._bindTexture(id);
        GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
        return id;
    }

    private static int captureSceneColorOncePerFrame(
            int width,
            int height,
            float partialTick,
            Camera camera
    ) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;

        long gameTime = level != null
                ? level.getGameTime()
                : Long.MIN_VALUE;

        Vec3 cameraPos = camera.getPosition();

        long cameraX = Double.doubleToLongBits(cameraPos.x);
        long cameraY = Double.doubleToLongBits(cameraPos.y);
        long cameraZ = Double.doubleToLongBits(cameraPos.z);

        int partialBits = Float.floatToIntBits(partialTick);
        int pitchBits = Float.floatToIntBits(camera.getXRot());
        int yawBits = Float.floatToIntBits(camera.getYRot());

        boolean newFrame =
                sceneColorTextureId == -1
                        || sceneColorCaptureLevel != level
                        || sceneColorCaptureGameTime != gameTime
                        || sceneColorCapturePartialBits != partialBits
                        || sceneColorCaptureWidth != width
                        || sceneColorCaptureHeight != height
                        || sceneColorCameraX != cameraX
                        || sceneColorCameraY != cameraY
                        || sceneColorCameraZ != cameraZ
                        || sceneColorCameraPitch != pitchBits
                        || sceneColorCameraYaw != yawBits;

        if (newFrame) {
            captureSceneColor(width, height);

            sceneColorCaptureLevel = level;
            sceneColorCaptureGameTime = gameTime;
            sceneColorCapturePartialBits = partialBits;
            sceneColorCaptureWidth = width;
            sceneColorCaptureHeight = height;
            sceneColorCameraX = cameraX;
            sceneColorCameraY = cameraY;
            sceneColorCameraZ = cameraZ;
            sceneColorCameraPitch = pitchBits;
            sceneColorCameraYaw = yawBits;
        }

        return sceneColorTextureId;
    }
    /**
     * Resultado do raycast de oclusao por faceta. O mundo cliente so muda entre ticks, e para um
     * fixture parado origem e direcao saem identicas de um frame para o outro: refazer um clip de
     * ate maxGoboDistance blocos a cada frame era trabalho repetido. Qualquer mudanca de origem,
     * direcao, tick ou mundo invalida a entrada.
     */
    private static final class ClipSlot {
        long tick = Long.MIN_VALUE;
        Level level;
        Vec3 start;
        Vec3 end;
        BlockHitResult hit;
    }

    private final List<ClipSlot> clipSlots = new ArrayList<>();

    private static final String THEATRICAL_NAMESPACE = "theatrical";
    private static final String EXTRA_LIGHTS_NAMESPACE = "theatricalextralights";

    private BlockHitResult cachedClip(Level level, int facet, Vec3 start, Vec3 end) {
        while (clipSlots.size() <= facet) {
            clipSlots.add(new ClipSlot());
        }

        ClipSlot c = clipSlots.get(facet);
        long tick = level.getGameTime();

        if (c.hit != null
                && c.tick == tick
                && c.level == level
                && c.start.equals(start)
                && c.end.equals(end)) {
            return c.hit;
        }

        BlockHitResult result = clipIgnoringFixtureBlocks(level, start, end);

        c.tick = tick;
        c.level = level;
        c.start = start;
        c.end = end;
        c.hit = result;
        return result;
    }

    /**
     * Raycasts against normal world collision shapes while treating blocks registered by
     * Theatrical and Theatrical Extra Lights as pass-through geometry for gobo projection only.
     * This does not change block collision, player movement, or world shadows.
     */
    private static BlockHitResult clipIgnoringFixtureBlocks(Level level, Vec3 start, Vec3 end) {
        Vec3 segment = end.subtract(start);
        double segmentLength = segment.length();

        if (segmentLength <= 1.0E-6) {
            return BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end));
        }

        Vec3 rayDirection = segment.scale(1.0 / segmentLength);
        Vec3 clipStart = start;
        double currentProgress = 0.0;
        int maxIterations = (int) Math.min(
                65536L,
                Math.max(32L, (long) Math.ceil(segmentLength * 4.0) + 16L)
        );

        for (int iteration = 0; iteration < maxIterations; iteration++) {
            BlockHitResult hit = level.clip(new ClipContext(
                    clipStart,
                    end,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    null
            ));

            if (hit.getType() == HitResult.Type.MISS) {
                return hit;
            }

            BlockPos hitPos = hit.getBlockPos();
            BlockState hitState = level.getBlockState(hitPos);

            if (!isPassThroughFixtureBlock(hitState)) {
                return hit;
            }

            double hitProgress = hit.getLocation().subtract(start).dot(rayDirection);
            double anchorProgress = Math.max(currentProgress, hitProgress);
            Vec3 anchor = start.add(rayDirection.scale(anchorProgress));
            double distanceToCellExit = distanceToBlockExit(hitPos, anchor, rayDirection);
            double nextProgress = anchorProgress + distanceToCellExit;

            if (nextProgress >= segmentLength) {
                return BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end));
            }

            currentProgress = nextProgress;
            clipStart = start.add(rayDirection.scale(currentProgress));
        }

        // Fail open rather than letting a run of fixture blocks terminate the projection.
        return BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end));
    }

    private static double distanceToBlockExit(BlockPos blockPos, Vec3 point, Vec3 direction) {
        double distanceX = axisExitDistance(point.x, direction.x, blockPos.getX());
        double distanceY = axisExitDistance(point.y, direction.y, blockPos.getY());
        double distanceZ = axisExitDistance(point.z, direction.z, blockPos.getZ());
        double distance = Math.min(distanceX, Math.min(distanceY, distanceZ));

        if (!Double.isFinite(distance) || distance < 0.0) {
            return 1.0E-3;
        }

        return distance + 1.0E-4;
    }

    private static double axisExitDistance(double coordinate, double direction, int blockCoordinate) {
        if (direction > 1.0E-8) {
            return (blockCoordinate + 1.0 - coordinate) / direction;
        }
        if (direction < -1.0E-8) {
            return (blockCoordinate - coordinate) / direction;
        }
        return Double.POSITIVE_INFINITY;
    }

    private static boolean isPassThroughFixtureBlock(BlockState state) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId == null) {
            return false;
        }

        String namespace = blockId.getNamespace();
        return THEATRICAL_NAMESPACE.equals(namespace)
                || EXTRA_LIGHTS_NAMESPACE.equals(namespace);
    }

    public <T extends BlockEntity & HasGobo> void render(T be, MultiBufferSource multiBufferSource, Direction facing, float partialTicks, boolean isFlipped, BlockState blockState, boolean isHanging, Vec3 localLensOffset, float[] panPivot, float[] tiltPivot, float[] structuralTransform, float minAngle, float maxAngle, float smoothPan, float smoothTilt, float baseRadius) {
        if (be.getLevel() == null) return;
        float intensity = be.getPartialIntensity(partialTicks) / 255.0f;
        if (intensity <= 0.0f) return;

        int targetSlot = be.getGobo();
        if (targetSlot < 0) return;

        GoboWheelAnimator animator = be.getGoboAnimator();
        float virtualSlot;
        if (be instanceof ManualGoboSettings manualSettings
                && manualSettings.isGoboScrollDmxControlled()) {
            // Continuous position: channel 2 crossfades adjacent gobo textures just like a real scroller.
            virtualSlot = net.minecraft.util.Mth.clamp(
                    manualSettings.getManualGoboPosition(),
                    0.0F,
                    be.getGoboLibrary().getSlotCount() - 1.0F
            );
        } else {
            animator.updateTarget(be.getGoboLibrary(), targetSlot);
            virtualSlot = animator.snapshotVirtualSlot();
        }

        int outgoingSlot = animator.getOutgoingSlot(be.getGoboLibrary(), virtualSlot);
        int incomingSlot = animator.getIncomingSlot(be.getGoboLibrary(), virtualSlot);
        float wheelTransition = animator.getShaderProgress(be.getGoboLibrary(), virtualSlot);

        ResourceLocation texture = resolveGoboTexture(be, outgoingSlot);
        ResourceLocation nextTexture = resolveGoboTexture(be, incomingSlot);

        if (texture == null) return;
        if (nextTexture == null) nextTexture = texture; // Fallback seguro

        float zoomNorm = be.getPartialZoom(partialTicks) / 255.0F;

        float coneHalfAngle = minAngle
                + zoomNorm * (maxAngle - minAngle);

        if (be instanceof ExtraLightsLightBlockEntity light
                && GoboFieldAngleSupport.supports(light)) {
            float fieldAngle = light.getGoboFieldAngle();
            coneHalfAngle = be instanceof ManualGoboSettings manualSettings
                    ? manualSettings.getManualZoomedHalfAngle(fieldAngle, partialTicks)
                    : fieldAngle * 0.5F;
        }

        coneHalfAngle = net.minecraft.util.Mth.clamp(coneHalfAngle, 0.5F, 89.0F);
        float tanHalfAngle = (float) Math.tan(Math.toRadians(coneHalfAngle));

        float maxDistance = TheatricalExtraLightsConfig.getMaxGoboDistance();
        final float finalBaseRadius = baseRadius;
        final boolean useLegacyGoboProjectorShader = usesLegacyGoboProjectorShader(be);

        PoseStack fixtureStack = new PoseStack();
        applyFixtureOrientation(
                fixtureStack,
                (BaseLightBlockEntity) be,
                facing,
                isFlipped,
                blockState,
                isHanging,
                smoothPan,
                smoothTilt,
                panPivot,
                tiltPivot,
                structuralTransform
        );

        fixtureStack.translate(localLensOffset.x, localLensOffset.y, localLensOffset.z);
        Matrix4f fixtureMatrix = new Matrix4f(fixtureStack.last().pose());

        tmpPos.set(0f, 0f, 0f, 1f);
        fixtureMatrix.transform(tmpPos);
        tmpDir.set(0f, 0f, -1f, 0f);
        fixtureMatrix.transform(tmpDir);
        tmpDir.normalize();
        tmpU.set(1f, 0f, 0f, 0f);
        fixtureMatrix.transform(tmpU);
        tmpU.normalize();
        tmpV.set(0f, 1f, 0f, 0f);
        fixtureMatrix.transform(tmpV);
        tmpV.normalize();

        final Vec3 origin = Vec3.atLowerCornerOf(be.getBlockPos()).add(tmpPos.x(), tmpPos.y(), tmpPos.z());
        Vec3 baseDir = new Vec3(tmpDir.x(), tmpDir.y(), tmpDir.z()).normalize();
        Vec3 baseU = new Vec3(tmpU.x(), tmpU.y(), tmpU.z()).normalize();
        Vec3 baseV = new Vec3(tmpV.x(), tmpV.y(), tmpV.z()).normalize();

        // Prisme (personnalite Profile) : une projection par facette, comme pour le faisceau.
        ColorWheelSnapshot colorWheel = ColorWheelManager.getSnapshot(be, partialTicks);
        List<Vec3[]> frames = ProfileHeadRender.prismFrames(baseDir, baseU, baseV, be, partialTicks);
        intensity *= ProfileHeadRender.prismIntensity(frames.size());
        int facetIdx = 0;
        for (Vec3[] frame : frames) {
            final int facet = facetIdx++;
            final Vec3 beamDir = frame[0];
            final Vec3 axisU = frame[1];
            final Vec3 axisV = frame[2];

            Vec3 rayStart = origin.add(beamDir.scale(0.35f));
            Vec3 rayEnd = origin.add(beamDir.scale(maxDistance));
            BlockHitResult hitResult = cachedClip(be.getLevel(), facet, rayStart, rayEnd);

            final boolean hasOcclusion = hitResult.getType() != HitResult.Type.MISS;
            final Vec3 finalOcclusionPos = hasOcclusion ? hitResult.getLocation() : Vec3.ZERO;

            Direction hitDirection = hasOcclusion ? hitResult.getDirection() : Direction.UP;
            final Vec3 finalOcclusionNormal = new Vec3(hitDirection.getStepX(), hitDirection.getStepY(), hitDirection.getStepZ()).normalize();

            // Le frost adoucit le bord comme un defocus supplementaire.
            final float finalFocus = Math.min(1.0f, (be.getFocus() + be.getFrost()) / 255.0f);
            final float finalIntensity = intensity;
            final float finalTanHalfAngle = tanHalfAngle;
            final float finalMaxDistance = maxDistance;
            final float finalRotation = be.getGoboRotation();
            final ResourceLocation finalTexture = texture;
            final ResourceLocation finalNextTexture = nextTexture;
            final float finalWheelTransition = wheelTransition;
            final FramingShutterState.Snapshot finalShutters = FramingShutterRender.snapshot(be, partialTicks);
            final ResourceLocation animTex = be.getAnimationTexture();
            final com.github.dumann089.theatricalextralights.client.render.beam.BeamRenderData.Animation finalAnimation =
                    animTex == null ? null : new com.github.dumann089.theatricalextralights.client.render.beam.BeamRenderData.Animation(
                            animTex, be.getAnimationAngleDeg(), be.getAnimationOffset(partialTicks));

            final BlockPos finalBlockPos = be.getBlockPos();
            final com.github.dumann089.theatricalextralights.client.render.beam.shadow.BeamShadowOccluders.Snapshot finalShadows =
                    TheatricalExtraLightsConfig.isBeamShadowsEnabled()
                            ? com.github.dumann089.theatricalextralights.client.render.beam.shadow.BeamShadowOccluders.get(
                            be.getLevel(), finalBlockPos, origin, beamDir,
                            (float) (hasOcclusion ? finalOcclusionPos.distanceTo(origin) : maxDistance),
                            (float) (hasOcclusion ? finalOcclusionPos.distanceTo(origin) : maxDistance) * tanHalfAngle + finalBaseRadius)
                            : null;
            final int finalColor = be.getPartialColour(partialTicks) == 0 ? 0xFFFFFF : be.getPartialColour(partialTicks);

            if (GoboDirectLightManager.isEnabled() && !useLegacyGoboProjectorShader) {
                GoboDirectLightManager.submit(
                        origin,
                        beamDir,
                        axisU,
                        axisV,
                        finalBaseRadius,
                        finalTanHalfAngle,
                        finalMaxDistance,
                        finalRotation,
                        finalColor,
                        finalIntensity,
                        finalTexture,
                        finalNextTexture,
                        finalWheelTransition,
                        finalFocus,
                        finalShutters,
                        finalAnimation,
                        hasOcclusion,
                        finalOcclusionPos,
                        finalOcclusionNormal,
                        colorWheel
                );
                continue;
            }

            LazyRenderers.addLazyRender(new LazyRenderers.LazyRenderer() {
                @Override
                public void render(MultiBufferSource.BufferSource bufferSource, PoseStack poseStack, Camera camera, float partialTick) {
                    Minecraft mc = Minecraft.getInstance();
                    ShaderInstance shader = ModShaders.goboProjectorShader;
                    if (shader == null || mc.getMainRenderTarget() == null) return;

                    PoseStack viewStack = new PoseStack();
                    viewStack.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));
                    viewStack.mulPose(Axis.YP.rotationDegrees(camera.getYRot() + 180.0F));
                    Matrix4f viewMatrix = viewStack.last().pose();
                    Vec3 cameraPos = camera.getPosition();

                    tmpPos.set((float)(origin.x - cameraPos.x), (float)(origin.y - cameraPos.y), (float)(origin.z - cameraPos.z), 1.0f);
                    viewMatrix.transform(tmpPos);
                    tmpDir.set((float)beamDir.x, (float)beamDir.y, (float)beamDir.z, 0.0f);
                    viewMatrix.transform(tmpDir);
                    tmpDir.normalize();
                    tmpU.set((float)axisU.x, (float)axisU.y, (float)axisU.z, 0.0f);
                    viewMatrix.transform(tmpU);
                    tmpU.normalize();
                    tmpV.set((float)axisV.x, (float)axisV.y, (float)axisV.z, 0.0f);
                    viewMatrix.transform(tmpV);
                    tmpV.normalize();

                    shader.safeGetUniform("LightPos").set(tmpPos.x(), tmpPos.y(), tmpPos.z());
                    shader.safeGetUniform("LightDir").set(tmpDir.x(), tmpDir.y(), tmpDir.z());
                    shader.safeGetUniform("AxisU").set(tmpU.x(), tmpU.y(), tmpU.z());
                    shader.safeGetUniform("AxisV").set(tmpV.x(), tmpV.y(), tmpV.z());
                    shader.safeGetUniform("TanHalfAngle").set(finalTanHalfAngle);
                    shader.safeGetUniform("MaxLen").set(finalMaxDistance);
                    shader.safeGetUniform("MaxGoboDist").set(finalMaxDistance);
                    shader.safeGetUniform("GoboRotation").set(finalRotation);
                    shader.safeGetUniform("WheelTransition").set(finalWheelTransition);
                    shader.safeGetUniform("Intensity").set(finalIntensity);
                    shader.safeGetUniform("Focus").set(finalFocus);
                    shader.safeGetUniform("GoboBrightness").set(TheatricalExtraLightsConfig.getGoboBrightness());
                    shader.safeGetUniform("SurfaceTintStrength").set(TheatricalExtraLightsConfig.getGoboSurfaceTint());
                    shader.safeGetUniform("BaseRadius").set(finalBaseRadius);
                    FramingShutterRender.applyUniforms(shader, finalShutters);
                    com.github.dumann089.theatricalextralights.client.render.beam.raymarch.RaymarchBeamRenderer.applyAnimationUniforms(shader, finalAnimation);
                    com.github.dumann089.theatricalextralights.client.render.beam.raymarch.RaymarchBeamRenderer.applyShadowUniforms(shader, finalShadows);
                    shader.safeGetUniform("LightPosW").set((float) origin.x, (float) origin.y, (float) origin.z);
                    shader.safeGetUniform("LightDirW").set((float) beamDir.x, (float) beamDir.y, (float) beamDir.z);
                    shader.safeGetUniform("AxisUW").set((float) axisU.x, (float) axisU.y, (float) axisU.z);
                    shader.safeGetUniform("AxisVW").set((float) axisV.x, (float) axisV.y, (float) axisV.z);

                    if (hasOcclusion) {
                        tmpPos.set((float)(finalOcclusionPos.x - cameraPos.x), (float)(finalOcclusionPos.y - cameraPos.y), (float)(finalOcclusionPos.z - cameraPos.z), 1.0f);
                        viewMatrix.transform(tmpPos);
                        shader.safeGetUniform("OcclusionPos").set(tmpPos.x(), tmpPos.y(), tmpPos.z());

                        tmpDir.set((float)finalOcclusionNormal.x, (float)finalOcclusionNormal.y, (float)finalOcclusionNormal.z, 0.0f);
                        viewMatrix.transform(tmpDir);
                        tmpDir.normalize();
                        shader.safeGetUniform("OcclusionNormal").set(tmpDir.x(), tmpDir.y(), tmpDir.z());
                        shader.safeGetUniform("OcclusionEnabled").set(1.0f);
                    } else {
                        shader.safeGetUniform("OcclusionPos").set(0.0f, 0.0f, 0.0f);
                        shader.safeGetUniform("OcclusionNormal").set(0.0f, 1.0f, 0.0f);
                        shader.safeGetUniform("OcclusionEnabled").set(0.0f);
                    }

                    int baseLightColor = colorWheel.enabled() ? 0xFFFFFF : finalColor;
                    int r = (baseLightColor >> 16) & 0xFF;
                    int g = (baseLightColor >> 8) & 0xFF;
                    int b = baseLightColor & 0xFF;
                    shader.safeGetUniform("LightColor").set(r / 255.0f, g / 255.0f, b / 255.0f);
                    com.github.dumann089.theatricalextralights.client.render.beam.raymarch.RaymarchBeamRenderer.applyColorWheelUniforms(shader, colorWheel);
                    shader.safeGetUniform("ScreenSize").set((float)mc.getMainRenderTarget().width, (float)mc.getMainRenderTarget().height);

                    Matrix4f inverseProjection = new Matrix4f(RenderSystem.getProjectionMatrix()).invert();
                    shader.safeGetUniform("InvProjMat").set(inverseProjection);

                    RenderType renderType = ModShaders.getGoboRenderType(finalTexture);
                    renderType.setupRenderState();
                    RenderSystem.disableDepthTest();
                    RenderSystem.depthMask(false);
                    RenderSystem.enableBlend();
                    RenderSystem.setShader(() -> shader);

                    int goboTexture = mc.getTextureManager().getTexture(finalTexture).getId();
                    RenderSystem.setShaderTexture(0, goboTexture);
                    shader.setSampler("Sampler0", goboTexture);

                    int depthTexture = mc.getMainRenderTarget().getDepthTextureId();
                    RenderSystem.setShaderTexture(1, depthTexture);
                    shader.setSampler("Sampler1", depthTexture);

                    int nextGoboTextureId = mc.getTextureManager().getTexture(finalNextTexture).getId();
                    RenderSystem.setShaderTexture(2, nextGoboTextureId);
                    shader.setSampler("Sampler2", nextGoboTextureId);

                    int animTextureId = mc.getTextureManager().getTexture(finalAnimation != null ? finalAnimation.texture() : finalTexture).getId();
                    RenderSystem.setShaderTexture(3, animTextureId);
                    shader.setSampler("Sampler3", animTextureId);

                    int shadowTextureId = finalShadows != null ? finalShadows.textureId() : goboTexture;
                    RenderSystem.setShaderTexture(4, shadowTextureId);
                    shader.setSampler("Sampler4", shadowTextureId);

                    int sceneColorTexture = captureSceneColorOncePerFrame(
                            mc.getMainRenderTarget().width,
                            mc.getMainRenderTarget().height,
                            partialTick,
                            camera
                    );
                    RenderSystem.setShaderTexture(5, sceneColorTexture);
                    shader.setSampler("Sampler5", sceneColorTexture);

                    shader.apply();

                    Tesselator tess = Tesselator.getInstance();
                    BufferBuilder bb = tess.getBuilder();
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    bb.vertex(-1.0f, -1.0f, 0.0f).color(255, 255, 255, 255).uv(0.0f, 0.0f).endVertex();
                    bb.vertex(1.0f, -1.0f, 0.0f).color(255, 255, 255, 255).uv(1.0f, 0.0f).endVertex();
                    bb.vertex(1.0f, 1.0f, 0.0f).color(255, 255, 255, 255).uv(1.0f, 1.0f).endVertex();
                    bb.vertex(-1.0f, 1.0f, 0.0f).color(255, 255, 255, 255).uv(0.0f, 1.0f).endVertex();
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.enableDepthTest();
                    RenderSystem.depthMask(true);
                    renderType.clearRenderState();
                }

                @Override
                public Vec3 getPos(float partialTick) {
                    return finalBlockPos.getCenter();
                }
            });
        }
    }

    private ResourceLocation resolveGoboTexture(HasGobo be, int slot) {
        String customFileName = GlobalGoboManager.getCustomGobo(be.getGoboLibrary(), slot);
        if (customFileName != null) {
            ResourceLocation custom = CustomGoboLoader.getOrCreateCustomGobo(customFileName);
            if (custom != null) return custom;
        }
        ResourceLocation texture = be.getGoboLibrary().getTexture(slot);
        if (texture != null) return texture;
        return new ResourceLocation("theatricalextralights", "textures/gobos/generic_1/open.png");
    }

    private static boolean usesLegacyGoboProjectorShader(HasGobo be) {
        if (!(be instanceof ExtraLightsLightBlockEntity extra)) {
            return false;
        }

        ResourceLocation fixtureId = extra.getFixtureId();
        if (fixtureId == null) {
            return false;
        }

        String path = fixtureId.getPath();
        return path.equals("led_fountain") || path.startsWith("par56_");
    }

    private static void applyFixtureOrientation(
            PoseStack ps,
            BaseLightBlockEntity be,
            Direction facing,
            boolean isFlipped,
            BlockState blockState,
            boolean isHanging,
            float panDeg,
            float tiltDeg,
            float[] pans,
            float[] tilts,
            float[] structuralTransform
    ) {
        FixtureMountTransform.apply(ps, be);

        String fixturePath = "";
        if (be instanceof ExtraLightsLightBlockEntity extra
                && extra.getFixtureId() != null) {
            fixturePath = extra.getFixtureId().getPath();
        }

        boolean negativePanAxis = fixturePath.equals("led_fountain")
                || fixturePath.startsWith("par56_");
        String normalizedFixturePath = fixturePath.replace("_", "").replace("-", "");
        boolean parFixtureOrientation = normalizedFixturePath.equals("parscroller")
                || normalizedFixturePath.startsWith("par1000");

        ps.translate(0.5f, 0f, 0.5f);

        if (isHanging) {
            Direction hangDir = Direction.UP;

            try {
                hangDir = blockState.getValue(HangableBlock.HANG_DIRECTION);
            } catch (Exception ignored) {
            }

            ps.translate(0, 0.5, 0);

            if (hangDir.getAxis() != Direction.Axis.Y) {
                if (hangDir.getAxis() == Direction.Axis.Z) {
                    if (parFixtureOrientation) {
                        ps.mulPose(hangDir == Direction.SOUTH
                                ? Axis.XP.rotationDegrees(-90)
                                : Axis.XP.rotationDegrees(90));
                        ps.mulPose(Axis.YP.rotationDegrees(180));
                    } else {
                        ps.mulPose(Axis.ZP.rotationDegrees(90));
                        ps.mulPose(
                                hangDir == Direction.SOUTH
                                        ? Axis.XP.rotationDegrees(-90)
                                        : Axis.XP.rotationDegrees(90)
                        );
                    }
                } else {
                    ps.mulPose(Axis.ZN.rotationDegrees(
                            hangDir == Direction.EAST ? -90 : 90
                    ));
                }
            }

            ps.translate(0, -0.5, 0);
        }

        ps.mulPose(Axis.YP.rotationDegrees(facing.toYRot()));
        ps.translate(-0.5f, 0f, -0.5f);

        if (isHanging) {
            ps.translate(
                    structuralTransform[0],
                    structuralTransform[1],
                    structuralTransform[2]
            );
            ps.translate(0, -0.08, 0);
        }

        if (isFlipped) {
            ps.translate(0.5f, 0.5f, 0.5f);
            ps.mulPose(Axis.ZP.rotationDegrees(180));
            ps.translate(-0.5f, -0.5f, -0.5f);
        }

        ps.translate(pans[0], pans[1], pans[2]);
        ps.mulPose(
                (negativePanAxis ? Axis.YN : Axis.YP).rotationDegrees(panDeg)
        );
        ps.translate(-pans[0], -pans[1], -pans[2]);

        ps.translate(tilts[0], tilts[1], tilts[2]);

        ps.mulPose(
                isFlipped
                        ? Axis.XP.rotationDegrees(-180)
                        : Axis.XP.rotationDegrees(180)
        );

        ps.mulPose(Axis.XP.rotationDegrees(tiltDeg));
        ps.translate(-tilts[0], -tilts[1], -tilts[2]);
    }

    private static boolean usesNegativePanAxis(
            BaseLightBlockEntity be,
            boolean isFlipped
    ) {
        if (isFlipped) {
            return true;
        }

        if (be instanceof ExtraLightsLightBlockEntity extra) {
            ResourceLocation fixtureId = extra.getFixtureId();

            if (fixtureId != null) {
                String path = fixtureId.getPath();

                return path.equals("led_fountain")
                        || path.startsWith("par56_");
            }
        }

        return false;
    }
}
