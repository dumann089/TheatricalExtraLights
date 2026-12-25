package com.github.dumann089.theatricalextralights.client.crowd.gpu;

import com.github.dumann089.theatricalextralights.TheatricalExtraLights;
import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdClientState;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdSkinPool;
import com.github.dumann089.theatricalextralights.crowd.CrowdClientRegistry;
import com.github.dumann089.theatricalextralights.crowd.CrowdSettings;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.shaders.Uniform;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL15C;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Público desenhado em GRUPOS, animado na GPU.
 *
 * <p>O caminho antigo recalculava e reenviava os vértices de cada boneco a cada quadro (~200 vértices x 36 bytes por
 * boneco: mais de 100 MB por quadro com dezenas de milhares de bonecos). Aqui cada SEÇÃO de chunk (16x16x16) vira um
 * buffer estático na VRAM, montado uma vez, com a geometria de repouso e os dados fixos de cada boneco. O shader de
 * vértice ({@code crowd_gpu.vsh}, um porte do {@code CrowdAnimator}) calcula a pose a cada quadro a partir do tempo e
 * da configuração. Por quadro, a CPU só ajusta uniformes e dispara um desenho por seção visível: nada é reenviado.
 *
 * <p>O buffer só é refeito quando alguém entra ou sai da seção (ou a cada ~1 min, para atualizar a luz); mudar o
 * clima, a postura ou o alvo do olhar não custa nada.
 *
 * <p>Seguro por construção: se o shader não carregar, ou algo lançar exceção, ou houver shader pack (Iris/Oculus),
 * o modo se desliga e tudo volta ao caminho antigo (block entity + lote). Seções cujo buffer ainda não ficou pronto
 * continuam sendo desenhadas pelo caminho antigo, então o público nunca "some" enquanto os buffers são montados.
 */
public final class CrowdGpu {

    /** Liga/desliga pelo menu (só neste computador). */
    public static boolean enabled = true;
    /** true = shader com gobo e Shimmer (crowd_gpu); false = sem luz dinâmica (crowd_gpu_lite), para comparar o custo. */
    public static boolean lit = true;

    private static final float SECTION_RADIUS = 16.5f;     // meia diagonal da seção + boneco no pulo mais alto
    private static final long BUILD_BUDGET_NS = 6_000_000L;
    private static final long RELIGHT_TICKS = 1200L;       // 1 min

    private static final List<CrowdClientRegistry.Section> VISIBLE = new ArrayList<>();
    private static BufferBuilder builder;
    /** Um programa de shader com os uniformes do público já resolvidos. */
    private static final class Prog {
        final ShaderInstance shader;
        final Uniform section, cur, prev, lookA, lookT, quality;

        Prog(String name) throws java.io.IOException {
            shader = new ShaderInstance(new CrowdShaderProvider(Minecraft.getInstance().getResourceManager()), name, CrowdGpuFormat.FORMAT);
            section = need(shader, "SectionOffset");
            cur = need(shader, "Cur");
            prev = need(shader, "Prev");
            lookA = need(shader, "LookA");
            lookT = need(shader, "LookT");
            // opcional: o ShaderInstance descarta uniforms que o GLSL não usa, e o Quality só é usado com o Shimmer injetado
            quality = shader.getUniform("Quality");
        }

        void close() {
            shader.close();
        }
    }

    private static Prog main;
    /** Variante leve (sem gobo/Shimmer) que só escreve profundidade, no pré-passe do modo com luz. */
    private static Prog depth;
    private static boolean active;

    /** Alcance (blocos) das luzes dinâmicas do Shimmer calculadas por vértice no público; 0 = sem limite, -1 = desligado. */
    public static int shimmerRange = 96;

    /**
     * Máximo de projetores de gobo avaliados por pixel NO PÚBLICO (0 = todos). O laço do gobo roda (n + 3) / 4 grupos de
     * 4 projetores por pixel, então limitar o uniform GoboMaxPerTile só para esta multidão corta o custo sem mexer no
     * shader do gobo (o resto do mundo continua com todos).
     */
    public static int goboCap = 8;

    /**
     * LOD por distância (da câmera ao centro da seção): 0 = perto (tudo), 1 = médio e 2 = longe (sem overlay, sem Shimmer
     * por vértice, gobo limitado). Presets de distância em blocos: {perto até, médio até}.
     */
    public static int lodPreset = 1;
    private static final int[][] LOD_DISTANCES = {{64, 160}, {40, 110}, {24, 70}};

    private static int lodOf(double dist2) {
        int[] d = LOD_DISTANCES[lodPreset];
        return dist2 < (double) d[0] * d[0] ? 0 : (dist2 < (double) d[1] * d[1] ? 1 : 2);
    }

    private static volatile boolean failed;
    private static volatile String lastError = "";

    private static boolean lookOn;
    private static long lookFlipMs;

    // ---- diagnóstico (mostrado no menu)
    private static int statSections, statVisible, statReady, statDrawn, statBuilt, statGl;
    private static int statSamples = -1;
    private static int query = -1;
    private static boolean queryPending, queryActive, queryBroken;

    private static Method irisIsInUse;
    private static Object irisApi;
    private static boolean irisResolved;

    private CrowdGpu() {}

    /** O block entity renderer pergunta: este boneco já é desenhado pelo buffer da GPU (então não desenhe)? */
    public static boolean usesGpu(CrowdBlockEntity be) {
        CrowdClientRegistry.Section s = be.clientSection;
        return active && s != null && s.gpuReady;
    }

    // ------------------------------------------------------------------ gancho (fim do renderWorldLast)

    public static void render(PoseStack ps, Matrix4f proj, Camera camera) {
        try {
            renderInner(ps, proj, camera);
        } catch (Throwable t) {
            try {
                VertexBuffer.unbind();
            } catch (Throwable ignored) {
            }
            fail("render", t);
        }
    }

    private static void renderInner(PoseStack ps, Matrix4f proj, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        statSections = CrowdClientRegistry.sections().size();
        active = enabled && !failed && level != null && !shaderPackActive();
        if (!active || statSections == 0) {
            if (!active) {
                markNotReady();
            }
            VISIBLE.clear();
            statVisible = statReady = statDrawn = 0;
            return;
        }
        if (!ensureShader()) {
            active = false;
            markNotReady();
            return;
        }
        pollQuery();

        Matrix4f view = ps.last().pose();
        Vec3 cam = camera.getPosition();
        boolean perspective = proj.m23() == -1.0f && proj.m00() != 0f && proj.m11() != 0f;

        // ---- seções visíveis (esfera contra o frustum) e limpeza das vazias
        VISIBLE.clear();
        int ready = 0;
        ObjectIterator<CrowdClientRegistry.Section> it = CrowdClientRegistry.sections().iterator();
        while (it.hasNext()) {
            CrowdClientRegistry.Section s = it.next();
            if (s.list.isEmpty()) {
                dispose(s);
                it.remove();
                continue;
            }
            double dx = s.minX + 8 - cam.x;
            double dy = s.minY + 8 - cam.y;
            double dz = s.minZ + 8 - cam.z;
            s.dist2 = dx * dx + dy * dy + dz * dz;
            s.visible = !perspective || sphereVisible(view, proj, (float) dx, (float) dy, (float) dz);
            if (s.visible) {
                VISIBLE.add(s);
            }
            if (s.gpuReady) {
                ready++;
            }
        }
        statReady = ready;
        statVisible = VISIBLE.size();
        VISIBLE.sort(Comparator.comparingDouble(s -> s.dist2));

        // ---- monta/refaz os buffers das seções visíveis, das mais próximas às mais distantes, com orçamento de tempo
        long tick = level.getGameTime();
        long deadline = System.nanoTime() + BUILD_BUDGET_NS;
        int builtNow = 0;
        for (CrowdClientRegistry.Section s : VISIBLE) {
            boolean stale = s.buffer == null || s.builtVersion != s.version || tick - s.builtTick > RELIGHT_TICKS;
            if (!stale) {
                continue;
            }
            if (builtNow > 0 && System.nanoTime() > deadline) {
                break;
            }
            build(s, level, tick);
            builtNow++;
        }
        statBuilt = builtNow;

        // ---- desenho: um draw por seção visível; o shader anima
        RenderType type = RenderType.entityCutoutNoCull(CrowdSkinPool.ATLAS);
        type.setupRenderState();                 // atlas na unidade 0, lightmap na 2, depth, etc.
        int drawn = 0;
        boolean prepass = depth != null;
        try {
            FrameValues fv = frameValues(mc, level, cam);
            if (prepass) {
                // 1) só profundidade, com o shader leve: o gobo (caro, por pixel) não roda em quem fica atrás de outro boneco
                applyFrameValues(depth, fv);
                RenderSystem.colorMask(false, false, false, false);
                drawSections(depth, view, proj, cam, -1, 0);
                RenderSystem.colorMask(true, true, true, true);
                // 2) com luz, testando contra essa profundidade (sem escrever); o offset cobre qualquer diferença de arredondamento
                RenderSystem.depthMask(false);
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(-1.0f, -1.0f);
            }
            applyFrameValues(main, fv);
            beginQuery();
            for (int tier = 0; tier < 3; tier++) {
                // o gobo (por pixel) é o mais caro: longe, menos projetores por pixel
                int base = goboCap > 0 ? goboCap : 16;
                int cap = tier == 0 ? goboCap : Math.min(base, tier == 1 ? 4 : 2);
                drawn += drawSections(main, view, proj, cam, tier, cap);
            }
            endQuery();
        } finally {
            RenderSystem.disablePolygonOffset();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            type.clearRenderState();
        }
        statDrawn = drawn;
        statGl = GlStateManager._getError();
    }

    /** Valores que valem para o quadro inteiro (iguais para todas as seções e para os dois passes). */
    private static final class FrameValues {
        float posture, mood, seat, seconds;
        float prevPosture, prevMood, prevSeat, prevAgeMs;
        float lookOn, lookAge, tx, ty, tz;
    }

    private static final FrameValues FV = new FrameValues();

    private static FrameValues frameValues(Minecraft mc, ClientLevel level, Vec3 cam) {
        FrameValues v = FV;
        CrowdSettings cur = CrowdClientState.settings();
        long nowMs = Util.getMillis();
        float partial = mc.getFrameTime();
        v.posture = cur.posture.ordinal();
        v.mood = cur.mood.ordinal();
        v.seat = cur.seatOnStep ? 1f : 0f;
        v.seconds = (float) ((level.getGameTime() + (double) partial) / 20.0);

        CrowdSettings prev = CrowdClientState.previousIfActive(nowMs);
        if (prev == null) {
            v.prevPosture = v.prevMood = v.prevSeat = 0f;
            v.prevAgeMs = -1f;
        } else {
            v.prevPosture = prev.posture.ordinal();
            v.prevMood = prev.mood.ordinal();
            v.prevSeat = prev.seatOnStep ? 1f : 0f;
            v.prevAgeMs = (float) (nowMs - CrowdClientState.changeMillis());
        }

        Vec3 target = CrowdClientState.globalTarget(level, partial);
        boolean on = target != null;
        if (on != lookOn) {
            lookOn = on;
            lookFlipMs = nowMs;
        }
        v.lookOn = on ? 1f : 0f;
        v.lookAge = Math.min(1000f, (nowMs - lookFlipMs) / 1000f);
        v.tx = on ? (float) (target.x - cam.x) : 0f;
        v.ty = on ? (float) (target.y - cam.y) : 0f;
        v.tz = on ? (float) (target.z - cam.z) : 0f;
        return v;
    }

    private static void applyFrameValues(Prog p, FrameValues v) {
        p.cur.set(v.posture, v.mood, v.seat, v.seconds);
        p.prev.set(v.prevPosture, v.prevMood, v.prevSeat, v.prevAgeMs);
        p.lookA.set(v.lookOn, v.lookAge, 0f, 0f);
        p.lookT.set(v.tx, v.ty, v.tz, 0f);
        if (p.quality != null) {
            float range = shimmerRange < 0 ? 0f : (shimmerRange == 0 ? 1.0e9f : (float) shimmerRange);
        p.quality.set(range, 0f, 0f, 0f);
        }
    }

    /**
     * Um {@code apply()} por passe (como o vanilla faz com os chunks) e, por seção, só o uniform da origem + o draw.
     * Isso também evita repetir o trabalho do gobo/Shimmer (que se penduram no apply) uma vez por seção.
     */
    private static int drawSections(Prog p, Matrix4f view, Matrix4f proj, Vec3 cam, int tier, int goboLimit) {
        boolean any = false;
        for (CrowdClientRegistry.Section s : VISIBLE) {
            if (s.gpuReady && s.buffer != null && (tier < 0 || lodOf(s.dist2) == tier)) {
                any = true;
                break;
            }
        }
        if (!any) {
            return 0;
        }
        ShaderInstance sh = p.shader;
        // o mesmo que VertexBuffer#drawWithShader prepara antes de desenhar
        for (int i = 0; i < 12; ++i) {
            sh.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }
        if (sh.MODEL_VIEW_MATRIX != null) {
            sh.MODEL_VIEW_MATRIX.set(view);
        }
        if (sh.PROJECTION_MATRIX != null) {
            sh.PROJECTION_MATRIX.set(proj);
        }
        if (sh.INVERSE_VIEW_ROTATION_MATRIX != null) {
            sh.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        }
        if (sh.COLOR_MODULATOR != null) {
            sh.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }
        if (sh.FOG_START != null) {
            sh.FOG_START.set(RenderSystem.getShaderFogStart());
        }
        if (sh.FOG_END != null) {
            sh.FOG_END.set(RenderSystem.getShaderFogEnd());
        }
        if (sh.FOG_COLOR != null) {
            sh.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }
        if (sh.FOG_SHAPE != null) {
            sh.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }
        if (sh.TEXTURE_MATRIX != null) {
            sh.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }
        if (sh.GAME_TIME != null) {
            sh.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }
        RenderSystem.setupShaderLights(sh);
        sh.apply();                               // gobo (uniformes + samplers) e Shimmer (UBOs) entram aqui, uma vez

        if (goboLimit > 0) {
            Uniform maxPerTile = sh.getUniform("GoboMaxPerTile");
            if (maxPerTile != null && maxPerTile.getFloatBuffer().get(0) > goboLimit) {
                maxPerTile.set((float) goboLimit);
                maxPerTile.upload();
            }
        }

        int n = 0;
        Uniform offset = p.section;
        for (CrowdClientRegistry.Section s : VISIBLE) {
            if (!s.gpuReady || s.buffer == null) {
                continue;
            }
            int lod = lodOf(s.dist2);
            if (tier >= 0 && lod != tier) {
                continue;
            }
            offset.set((float) (s.minX - cam.x), (float) (s.minY - cam.y), (float) (s.minZ - cam.z), (float) lod);
            offset.upload();
            VertexBuffer vb = (VertexBuffer) s.buffer;
            vb.bind();
            vb.draw();
            n++;
        }
        sh.clear();
        VertexBuffer.unbind();
        return n;
    }

    // ------------------------------------------------------------------ montagem

    private static void build(CrowdClientRegistry.Section s, ClientLevel level, long tick) {
        if (builder == null) {
            builder = new BufferBuilder(1 << 22);
        }
        builder.begin(VertexFormat.Mode.QUADS, CrowdGpuFormat.FORMAT);
        CrowdGpuMesher.build(builder, s.list, s.minX, s.minY, s.minZ, be -> LevelRenderer.getLightColor(level, be.getBlockPos()));
        BufferBuilder.RenderedBuffer rendered = builder.end();
        VertexBuffer vb = (VertexBuffer) s.buffer;
        if (vb == null) {
            vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
            s.buffer = vb;
        }
        vb.bind();
        vb.upload(rendered);
        VertexBuffer.unbind();
        s.builtVersion = s.version;
        s.builtTick = tick;
        s.gpuReady = true;
    }

    private static boolean ensureShader() {
        if (main != null) {
            return true;
        }
        if (failed) {
            return false;
        }
        try {
            main = new Prog(lit ? "crowd_gpu" : "crowd_gpu_lite");
            depth = lit ? new Prog("crowd_gpu_lite") : null;   // só o modo com luz precisa de pré-passe
            return true;
        } catch (Throwable t) {
            closeShader();
            fail("shader load", t);
            return false;
        }
    }

    private static Uniform need(ShaderInstance shader, String name) {
        Uniform u = shader.getUniform(name);
        if (u == null) {
            throw new IllegalStateException("shader is missing uniform " + name);
        }
        return u;
    }

    // ------------------------------------------------------------------ oclusão (só diagnóstico)

    private static void beginQuery() {
        if (queryBroken || queryPending) {
            return;
        }
        try {
            if (query == -1) {
                query = GL15C.glGenQueries();
            }
            GL15C.glBeginQuery(GL15C.GL_SAMPLES_PASSED, query);
            queryActive = true;
        } catch (Throwable t) {
            queryBroken = true;
        }
    }

    private static void endQuery() {
        if (!queryActive) {
            return;
        }
        try {
            GL15C.glEndQuery(GL15C.GL_SAMPLES_PASSED);
            queryPending = true;
        } catch (Throwable t) {
            queryBroken = true;
        }
        queryActive = false;
    }

    private static void pollQuery() {
        if (!queryPending || queryBroken) {
            return;
        }
        try {
            if (GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
                statSamples = GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT);
                queryPending = false;
            }
        } catch (Throwable t) {
            queryBroken = true;
        }
    }

    // ------------------------------------------------------------------ estado / limpeza

    private static void markNotReady() {
        for (CrowdClientRegistry.Section s : CrowdClientRegistry.sections()) {
            s.gpuReady = false;
        }
    }

    private static void dispose(CrowdClientRegistry.Section s) {
        if (s.buffer != null) {
            ((VertexBuffer) s.buffer).close();
            s.buffer = null;
        }
        s.gpuReady = false;
    }

    private static void closeShader() {
        if (main != null) {
            main.close();
        }
        if (depth != null) {
            depth.close();
        }
        main = null;
        depth = null;
    }

    private static void fail(String where, Throwable t) {
        failed = true;
        active = false;
        lastError = where + ": " + t;
        markNotReady();
        TheatricalExtraLights.LOGGER.error("Crowd: GPU rendering failed in {}; falling back to block entities", where, t);
    }

    /** Ao recarregar resource packs: o atlas e o shader mudam, então os buffers (UVs) são refeitos. */
    public static void invalidate() {
        closeShader();
        failed = false;
        lastError = "";
        for (CrowdClientRegistry.Section s : CrowdClientRegistry.sections()) {
            s.version++;
        }
    }

    /** Ao sair do mundo. */
    public static void disposeAll() {
        for (CrowdClientRegistry.Section s : CrowdClientRegistry.sections()) {
            dispose(s);
        }
        CrowdClientRegistry.clear();
        VISIBLE.clear();
        active = false;
    }

    /** Botão do menu: GPU com luzes -> GPU sem luz dinâmica -> padrão (um por um) -> volta. Também tenta de novo se falhou. */
    public static void cycleMode() {
        failed = false;
        lastError = "";
        if (enabled && lit) {
            lit = false;
        } else if (enabled) {
            enabled = false;
            markNotReady();
        } else {
            enabled = true;
            lit = true;
        }
        closeShader();
    }

    /** Botão do menu: distâncias do LOD (Alto / Médio / Baixo). */
    public static void cycleLod() {
        lodPreset = (lodPreset + 1) % LOD_DISTANCES.length;
    }

    public static int[] lodDistances() {
        return LOD_DISTANCES[lodPreset];
    }

    /** Botão do menu: quantos projetores de gobo cada pixel do público avalia. */
    public static void cycleGoboCap() {
        int[] steps = {2, 4, 8, 16, 0};
        int idx = 2;
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] == goboCap) {
                idx = i;
            }
        }
        goboCap = steps[(idx + 1) % steps.length];
    }

    /** Botão do menu: alcance do Shimmer por vértice. */
    public static void cycleShimmerRange() {
        int[] steps = {-1, 32, 64, 96, 160, 0};
        int idx = 0;
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] == shimmerRange) {
                idx = i;
            }
        }
        shimmerRange = steps[(idx + 1) % steps.length];
    }

    /** 0 = GPU com gobo/Shimmer, 1 = GPU sem luz dinâmica, 2 = padrão. */
    public static int mode() {
        return !enabled ? 2 : (lit ? 0 : 1);
    }

    public static boolean hasFailed() {
        return failed;
    }

    public static String lastError() {
        return lastError;
    }

    public static boolean isActive() {
        return active;
    }

    public static String debugLine() {
        String state = failed ? "FAILED" : (!enabled ? "OFF" : (active ? (lit ? "ON+lights" : "ON no-lights") : "idle"));
        return "GPU " + state + " \u00B7 sections " + statSections + " \u00B7 visible " + statVisible + " \u00B7 ready " + statReady
                + " \u00B7 drawn " + statDrawn + " \u00B7 built " + statBuilt
                + " \u00B7 samples " + (statSamples < 0 ? "?" : String.valueOf(statSamples)) + " \u00B7 GL " + statGl;
    }

    // ------------------------------------------------------------------ util

    /** Esfera (já relativa à câmera, em mundo) contra o frustum, pela matriz de visão e a projeção. */
    private static boolean sphereVisible(Matrix4f view, Matrix4f proj, float x, float y, float z) {
        float vx = view.m00() * x + view.m10() * y + view.m20() * z;
        float vy = view.m01() * x + view.m11() * y + view.m21() * z;
        float vz = view.m02() * x + view.m12() * y + view.m22() * z;
        float r = SECTION_RADIUS;
        if (vz > r) {
            return false;                                  // atrás da câmera
        }
        float depth = -vz;
        float tanH = 1f / proj.m00();
        float tanV = 1f / proj.m11();
        float reachX = depth * tanH + r * (float) Math.sqrt(1f + tanH * tanH);
        float reachY = depth * tanV + r * (float) Math.sqrt(1f + tanV * tanV);
        return Math.abs(vx) <= reachX && Math.abs(vy) <= reachY;
    }

    /** Iris/Oculus com shader pack em uso (por reflexão: o mod não depende deles). */
    private static boolean shaderPackActive() {
        if (!irisResolved) {
            irisResolved = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = api.getMethod("getInstance").invoke(null);
                irisIsInUse = api.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) {
                irisApi = null;
                irisIsInUse = null;
            }
        }
        if (irisIsInUse == null) {
            return false;
        }
        try {
            return (Boolean) irisIsInUse.invoke(irisApi);
        } catch (Throwable t) {
            return false;
        }
    }
}
