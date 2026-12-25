package com.github.dumann089.theatricalextralights.client.camera;

import com.github.dumann089.theatricalextralights.TheatricalExtraLights;
import com.github.dumann089.theatricalextralights.client.broadcast.BroadcastCameraSession;
import com.github.dumann089.theatricalextralights.client.broadcast.SwitcherView;
import com.github.dumann089.theatricalextralights.client.render.pyro.SceneColorCopy;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.github.dumann089.theatricalextralights.entities.BroadcastCameraEntity;
import com.github.dumann089.theatricalextralights.entities.CameraFocus;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Depth of field das câmeras. Todas elas (a câmera do operador, o feed do jumbotron e os passes da mesa de corte)
 * renderizam o mundo NA TELA PRINCIPAL e só depois o resultado é copiado, então um único passe no fim do
 * {@code GameRenderer.renderLevel}, quando a visão é de uma câmera de transmissão, cobre todos (inclusive o jumbotron).
 *
 * <p>O foco segue o {@link CameraFocus} da câmera (alvo, ponto, manual ou automático) e o desfoque segue uma
 * lente fina: cresce com o zoom e com a abertura, e depende da distância ao plano de foco.
 */
public final class DepthOfField {

    private static final double FOCUS_RANGE = 96.0;
    private static final float NEAR = 0.05f;
    /** A escala de 1 bloco = 1 m deixaria o desfoque quase invisível numa tela; este fator o realça. */
    private static final float EXAGGERATION = 6.0f;
    /** Meia altura do sensor simulado (mm, quadro 36x24). */
    private static final float SENSOR_HALF_MM = 12.0f;
    private static final int MAX_VIEWS = 16;

    private static ShaderInstance shader;
    private static boolean failed;
    private static TextureTarget depthCopy;
    private static boolean depthReady;
    /** m11 da projeção da cena capturada: 1 / tan(fov vertical / 2). */
    private static float projectionScale;

    /** Foco suavizado por câmera (chave = UUID), porque vários feeds são renderizados no mesmo quadro. */
    private static final class Focus {
        float distance;
        long lastNanos;
    }

    private static final Map<UUID, Focus> FOCUS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Focus> eldest) {
            return size() > MAX_VIEWS;
        }
    };

    private DepthOfField() {}

    /** Esta renderização do mundo é a visão de uma câmera de transmissão? */
    public static boolean isCameraView() {
        return BroadcastCameraSession.isActive() || SwitcherView.isActive() || SwitcherView.isExtraPass()
                || SwitcherView.isJumbotronPass();
    }

    /** Chamado logo depois do desenho do mundo, enquanto a profundidade da cena ainda existe. */
    public static void captureDepth() {
        depthReady = false;
        if (failed || !TheatricalExtraLightsConfig.isCameraDofEnabled() || !isCameraView()) {
            return;
        }
        try {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main == null || main.width <= 0 || main.height <= 0 || main.getDepthTextureId() == 0) {
                return;
            }
            projectionScale = RenderSystem.getProjectionMatrix().m11();
            depthReady = copyDepth(main) != 0;
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Chamado no fim de cada {@code GameRenderer.renderLevel}. */
    public static void apply() {
        if (!depthReady) {
            return;
        }
        depthReady = false;
        try {
            applyInner();
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        TheatricalExtraLights.LOGGER.error("Camera depth of field failed; disabling it for this session", t);
        try {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        } catch (Throwable ignored) {
        }
    }

    private static void applyInner() throws java.io.IOException {   // o construtor do ShaderInstance lança IOException
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        RenderTarget main = mc.getMainRenderTarget();
        if (level == null || main == null || depthCopy == null) {
            return;
        }
        BroadcastCameraEntity camera;
        CameraFocus settings;
        BroadcastCameraSession session = BroadcastCameraSession.getActive();
        if (session != null && !SwitcherView.isExtraPass()) {
            camera = session.camera();
            settings = session.focus();
        } else {
            camera = SwitcherView.renderingCamera();
            settings = camera == null ? null : camera.getFocus();
        }
        if (camera == null) {
            return;
        }
        if (shader == null) {
            shader = new ShaderInstance(mc.getResourceManager(), "camera_dof", DefaultVertexFormat.POSITION_TEX);
        }
        float focus = focusDistance(mc, level, camera, settings);

        // não se lê e escreve o mesmo alvo: copia cor e profundidade da tela principal antes
        int colorTex = SceneColorCopy.capture();
        int depthTex = depthCopy.getDepthTextureId();
        if (colorTex == 0 || depthTex == 0) {
            return;
        }

        // Lente fina: raio do círculo de confusão = k * |d - foco| / d, em pixels.
        float focalMm = SENSOR_HALF_MM * projectionScale;
        float focusMm = Math.max(focus * 1000f, focalMm * 2f);
        float cocMm = (focalMm / settings.aperture()) * focalMm / (focusMm - focalMm);
        float k = 0.5f * cocMm / (2f * SENSOR_HALF_MM) * main.height
                * EXAGGERATION * TheatricalExtraLightsConfig.getCameraDofStrength();
        shader.safeGetUniform("Params").set(focus, k, NEAR, mc.gameRenderer.getDepthFar());
        shader.safeGetUniform("Screen").set(1.0f / main.width, 1.0f / main.height, main.height / 1080.0f, 0.0f);

        main.bindWrite(false);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, colorTex);
        RenderSystem.setShaderTexture(1, depthTex);

        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.vertex(-1.0, -1.0, 0.0).uv(0f, 0f).endVertex();
        bb.vertex(1.0, -1.0, 0.0).uv(1f, 0f).endVertex();
        bb.vertex(1.0, 1.0, 0.0).uv(1f, 1f).endVertex();
        bb.vertex(-1.0, 1.0, 0.0).uv(0f, 1f).endVertex();
        BufferUploader.drawWithShader(bb.end());

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static int copyDepth(RenderTarget main) {
        if (depthCopy == null || depthCopy.width != main.width || depthCopy.height != main.height) {
            if (depthCopy != null) {
                depthCopy.destroyBuffers();
            }
            depthCopy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (isStencilEnabled(main)) {
                enableStencil(depthCopy);
            }
        }
        depthCopy.copyDepthFrom(main);
        main.bindWrite(false);
        return depthCopy.getDepthTextureId();
    }

    // isStencilEnabled / enableStencil só existem no Forge, não na API comum: mesma reflexão do SceneDepthCopy
    private static boolean isStencilEnabled(RenderTarget target) {
        try {
            Method method = target.getClass().getMethod("isStencilEnabled");
            Object result = method.invoke(target);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void enableStencil(RenderTarget target) {
        try {
            target.getClass().getMethod("enableStencil").invoke(target);
        } catch (Throwable ignored) {
        }
    }

    /** O que está no centro do quadro (entidade ou bloco), ignorando a própria câmera e quem está junto dela. */
    public static HitResult pick(Minecraft mc) {
        ClientLevel level = mc.level;
        Entity viewer = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        if (level == null || viewer == null) {
            return null;
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 from = cam.getPosition();
        Vector3f look = cam.getLookVector();
        Vec3 to = from.add(look.x() * FOCUS_RANGE, look.y() * FOCUS_RANGE, look.z() * FOCUS_RANGE);
        HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        double reach = block.getType() == HitResult.Type.MISS ? FOCUS_RANGE * FOCUS_RANGE
                : block.getLocation().distanceToSqr(from);
        // O olho fica DENTRO da caixa da própria câmera: sem este filtro o raio acerta a câmera a 0 blocos.
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(viewer, from, to, new AABB(from, to).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && !e.getBoundingBox().contains(from)
                        && !(e.getVehicle() instanceof BroadcastCameraEntity), reach);
        return entity != null ? entity : block;
    }

    /** Distância de foco em uso pela câmera (para o HUD e para começar o foco manual). */
    public static float currentDistance(UUID camera) {
        Focus f = FOCUS.get(camera);
        return f == null ? 8f : f.distance;
    }

    /** Profundidade do alvo ao longo do eixo da lente (é o que o shader compara). */
    private static double depthOf(Camera cam, Vec3 target) {
        Vec3 d = target.subtract(cam.getPosition());
        Vector3f look = cam.getLookVector();
        return d.x * look.x() + d.y * look.y() + d.z * look.z();
    }

    /** Distância de foco em blocos, com transição suave ("puxada de foco"). */
    private static float focusDistance(Minecraft mc, ClientLevel level, BroadcastCameraEntity camera,
                                       CameraFocus settings) {
        Camera cam = mc.gameRenderer.getMainCamera();
        double dist = -1.0;
        if (settings.entityId() >= 0) {
            Entity target = level.getEntity(settings.entityId());
            if (target != null) {
                dist = depthOf(cam, target.getEyePosition(mc.getFrameTime()));
            }
        } else if (settings.point() != null) {
            dist = depthOf(cam, Vec3.atCenterOf(settings.point()));
        } else if (settings.distance() > 0f) {
            dist = settings.distance();
        }
        if (dist < CameraFocus.MIN_DISTANCE) { // automático, ou alvo sumido / atrás da câmera
            HitResult hit = pick(mc);
            dist = hit == null || hit.getType() == HitResult.Type.MISS ? FOCUS_RANGE
                    : depthOf(cam, hit instanceof EntityHitResult eh ? eh.getEntity().getEyePosition(mc.getFrameTime())
                    : hit.getLocation());
        }
        float goal = (float) Math.max(CameraFocus.MIN_DISTANCE, dist);

        long now = System.nanoTime();
        Focus f = FOCUS.get(camera.getUUID());
        if (f == null) {
            f = new Focus();
            f.distance = goal;
            FOCUS.put(camera.getUUID(), f);
        } else {
            float dt = Math.min(0.25f, (now - f.lastNanos) / 1.0e9f);
            f.distance += (goal - f.distance) * (1f - (float) Math.exp(-dt * 5f));
        }
        f.lastNanos = now;
        return f.distance;
    }
}
