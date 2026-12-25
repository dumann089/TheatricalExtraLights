package com.github.dumann089.theatricalextralights.client;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.lowdragmc.shimmer.client.postprocessing.PostProcessing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import dev.imabad.theatrical.compat.ModCompat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Lens flare das fixtures (estrela de 8 raios, cor e intensidade da fixture), com o bloom do Shimmer,
 * e o "miolo branco" da lente quando o motor de beam é o raymarch.
 *
 * <p>Fluxo: {@link #submit} é chamado de dentro de {@code renderLensGlow} (matriz = origem da lente,
 * feixe saindo por -Z local, matriz já em espaço de view). Ali só rodam os testes baratos de ângulo;
 * quem passa entra numa fila. {@link #flush} roda uma vez por frame, no fim do {@code renderWorldLast}
 * (TheatricalClientMixin) — ou seja, DEPOIS do passe do raymarch — faz a oclusão por raycast e desenha
 * tudo num lote só: dentro do passe de bloom do Shimmer quando ele existe, ou direto no framebuffer
 * quando não.</p>
 *
 * <p>O flare só aparece quando (1) a câmera está dentro do cone do eixo do feixe, (2) a lente está
 * perto do centro da tela e (3) não há bloco entre a câmera e a lente. Não existe limite de distância.</p>
 */
public final class LensFlareCompat {
    private LensFlareCompat() {}

    /** Cone interno = esta fração do cone externo (dentro dele o flare está a 100%). */
    private static final float INNER_RATIO = 0.35f;
    /** Quanto o núcleo do flare e o miolo são clareados em direção ao branco. */
    private static final float CORE_WHITEN = 0.70f;
    private static final float LENS_CORE_WHITEN = 0.80f;
    private static final int MAX_QUEUE = 4096;
    /**
     * Só descarta entradas de uma fila que ficou sem flush (ex.: renderização fora do mundo). Precisa ser
     * bem maior que a duração de um frame: o Theatrical desenha da fixture mais distante pra mais próxima,
     * então com muitas fixtures as primeiras entradas ficam "velhas" dentro do próprio frame.
     */
    private static final long MAX_AGE_NANOS = 1_000_000_000L;
    /** Quanto atrás da lente (ao longo do feixe) fica a segunda célula tratada como "corpo da fixture". */
    private static final float BODY_DEPTH = 0.45f;
    /** Quanto o quad do flare é puxado para a câmera para não ser escondido pelo corpo da fixture. */
    private static final float FLARE_DEPTH_BIAS = 0.7f;
    private static final int RAYCAST_EVERY_N_FRAMES = 4;
    /** Máximo de raycasts por frame (com centenas de fixtures o resto reaproveita o último resultado). */
    private static final int RAYCAST_BUDGET = 96;

    /** flare = força da estrela; core = força do miolo branco (0 fora do raymarch). */
    private record Entry(float x, float y, float z, float fx, float fy, float fz, int color,
                         float flareHalf, float flare, float coreHalf, float core,
                         float rot, long stamp) {}

    private static final class Occlusion {
        float fade;
        boolean blocked;
        boolean fresh = true;
        int nextCheck;
        int lastSeen;
    }

    private static final List<Entry> QUEUE = new ArrayList<>();
    private static final Map<Long, Occlusion> OCCLUSION = new HashMap<>();
    private static int frame;
    private static int raycastBudget;

    /**
     * @param stack     pose na origem da lente (eixo do feixe = -Z local)
     * @param color     cor RGB da fixture
     * @param lensSize  meia-largura do glow da lente (usado como tamanho mínimo)
     * @param intensity 0..255
     */
    public static void submit(PoseStack stack, int color, float lensSize, float intensity) {
        submit(stack, color, lensSize, intensity, true);
    }

    /**
     * @param withCore falso quando a origem é o centro de um conjunto de lentes (scroller, painel): só a
     *                 estrela, sem o miolo branco, que ficaria entre as lentes.
     */
    public static void submit(PoseStack stack, int color, float lensSize, float intensity, boolean withCore) {
        boolean flareOn = TheatricalExtraLightsConfig.isLensFlareEnabled();
        boolean coreOn = withCore && raymarchCoreActive();
        if (!flareOn && !coreOn) return;

        float frac = Mth.clamp(intensity / 255f, 0f, 1f);
        if (frac < 0.02f || QUEUE.size() >= MAX_QUEUE) return;

        Matrix4f pose = stack.last().pose();
        Vector3f pos = pose.transformPosition(new Vector3f());          // lente, em espaço de view
        Vector3f fwd = pose.transformDirection(new Vector3f(0f, 0f, -1f)).normalize(); // saída do feixe

        float dist = pos.length();
        if (pos.z >= -0.1f || dist < 0.05f) return; // atrás da câmera

        float inv = 1f / dist;
        // cos(ângulo entre o eixo do feixe e a direção lente->câmera): 1 = câmera exatamente no eixo
        float axis = -(fwd.x * pos.x + fwd.y * pos.y + fwd.z * pos.z) * inv;
        // cos(ângulo entre o olhar da câmera e a direção até a lente): 1 = lente no centro da tela
        float gaze = -pos.z * inv;

        float flare = 0f;
        float flareHalf = 0f;
        float axisF = 0f;
        if (flareOn) {
            float axisOuter = TheatricalExtraLightsConfig.getLensFlareAxisAngle();
            float gazeOuter = TheatricalExtraLightsConfig.getLensFlareGazeAngle();
            axisF = smooth(cosDeg(axisOuter), cosDeg(axisOuter * INNER_RATIO), axis);
            float gazeF = smooth(cosDeg(gazeOuter), cosDeg(gazeOuter * INNER_RATIO), gaze);
            flare = frac * axisF * gazeF * TheatricalExtraLightsConfig.getLensFlareIntensity();
            // Tamanho fixo no mundo (só depende da lente e da opção Tamanho): não cresce nem encolhe por conta da
            // distância além da perspectiva normal. Antes passava a ser proporcional à distância depois de alguns
            // blocos, o que fazia o flare mudar de tamanho conforme o jogador se afastava ou se aproximava.
            flareHalf = lensSize * 4f * TheatricalExtraLightsConfig.getLensFlareSize()
                    * (0.55f + 0.45f * axisF);
        }

        float core = 0f;
        if (coreOn) {
            // visível enquanto a câmera estiver do lado da frente da lente; some ao passar para trás do corpo
            core = frac * smooth(-0.15f, 0.35f, axis);
        }

        if (flare <= 0.005f && core <= 0.005f) return;

        // gira devagar conforme a lente anda na tela, como um flare de lente de verdade
        float rot = pos.x * inv * 1.2f;
        QUEUE.add(new Entry(pos.x, pos.y, pos.z, fwd.x, fwd.y, fwd.z, color,
                flareHalf, flare, lensSize * 1.6f, core, rot, System.nanoTime()));
    }

    /**
     * No motor raymarch o glow original da lente (um quad na fila de translucentes) acaba escondido pelo
     * passe do raymarch, que roda no meio do frame. Então o miolo é redesenhado aqui, depois dele.
     */
    private static boolean raymarchCoreActive() {
        return TheatricalExtraLightsConfig.shouldRenderLens()
                && TheatricalExtraLightsConfig.isVolumetricBeamEnabled()
                && TheatricalExtraLightsConfig.isRaymarchEngine()
                && ModShaders.canUseRaymarch();
    }

    /**
     * Uma vez por frame, antes de {@code LensBloomCompat.flushBloomPost()}.
     *
     * @param poseStack a pilha de view recebida por {@code renderWorldLast} (rotação da câmera + bobbing).
     *                  A matriz dela, invertida, leva as posições das lentes de volta ao mundo — usar só
     *                  {@code camera.rotation()} erra por vários blocos quando o view bobbing está ativo.
     */
    public static void flush(PoseStack poseStack) {
        if (QUEUE.isEmpty()) return;
        final List<Entry> batch = new ArrayList<>(QUEUE);
        QUEUE.clear();

        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        Matrix4f viewInverse = new Matrix4f(poseStack.last().pose()).invert();

        frame++;
        raycastBudget = RAYCAST_BUDGET;
        long now = System.nanoTime();
        float step = Math.min(mc.getDeltaFrameTime(), 2f) * 0.25f;

        final List<Entry> visible = new ArrayList<>(batch.size());
        for (Entry e : batch) {
            if (now - e.stamp() > MAX_AGE_NANOS) continue;
            float occ = occlusion(level, camera, viewInverse, e, step);
            float flare = e.flare() * occ;
            float core = e.core() * occ;
            if (flare > 0.01f || core > 0.01f) {
                visible.add(new Entry(e.x(), e.y(), e.z(), e.fx(), e.fy(), e.fz(), e.color(), e.flareHalf(), flare,
                        e.coreHalf(), core, e.rot(), e.stamp()));
            }
        }
        if (frame % 120 == 0) cleanup();
        if (visible.isEmpty()) return;

        if (ModCompat.SHIMMER) {
            // mesmo passe de bloom das lentes: o flare vira fonte de brilho e ganha o halo do Shimmer
            PostProcessing.BLOOM_UNREAL.postEntityForce(source -> drawAll(source, visible));
        } else {
            MultiBufferSource.BufferSource source = mc.renderBuffers().bufferSource();
            drawAll(source, visible);
            source.endBatch(LensFlareRenderTypes.FLARE);
            source.endBatch(LensFlareRenderTypes.CORE);
        }
    }

    // ── Oclusão ─────────────────────────────────────────────────────────────

    private static float occlusion(Level level, Camera camera, Matrix4f viewInverse, Entry e, float step) {
        if (!TheatricalExtraLightsConfig.isLensFlareOcclusion()) return 1f;

        // view -> mundo, exato: inverte a mesma matriz que gerou a posição (inclui bobbing / hurt cam)
        Vec3 camPos = camera.getPosition();
        Vector3f rel = viewInverse.transformPosition(new Vector3f(e.x(), e.y(), e.z()));
        Vec3 lens = camPos.add(rel.x, rel.y, rel.z);
        Vector3f dir = viewInverse.transformDirection(new Vector3f(e.fx(), e.fy(), e.fz())).normalize();

        long key = BlockPos.asLong(Mth.floor(lens.x * 2), Mth.floor(lens.y * 2), Mth.floor(lens.z * 2));
        Occlusion st = OCCLUSION.computeIfAbsent(key, k -> new Occlusion());
        st.lastSeen = frame;

        if (frame >= st.nextCheck) {
            if (raycastBudget > 0) {
                raycastBudget--;
                st.blocked = isBlocked(level, camPos, lens, dir);
                st.nextCheck = frame + RAYCAST_EVERY_N_FRAMES;
            } else if (st.fresh) {
                // sem orçamento e sem histórico: começa escondido (entra em fade quando o raycast rodar),
                // melhor que acender um flare atrás de uma parede
                st.blocked = true;
                st.fade = 0f;
                st.fresh = false;
                st.nextCheck = frame + 1;
            }
        }
        float target = st.blocked ? 0f : 1f;
        if (st.fresh) {
            st.fade = target;
            st.fresh = false;
        } else {
            st.fade += Mth.clamp(target - st.fade, -step, step);
        }
        return st.fade;
    }

    /**
     * Percorre as células entre a câmera e a lente. Só pula a célula da própria fixture (a que contém a
     * lente e a logo atrás dela, no eixo do feixe) e as fixtures em si; qualquer outro bloco cuja forma
     * visual cruze o raio esconde o flare — inclusive um bloco colado na frente da lente.
     */
    private static boolean isBlocked(Level level, Vec3 from, Vec3 lens, Vector3f dir) {
        final BlockPos own1 = BlockPos.containing(lens.x, lens.y, lens.z);
        final BlockPos own2 = BlockPos.containing(lens.x - dir.x * BODY_DEPTH, lens.y - dir.y * BODY_DEPTH,
                lens.z - dir.z * BODY_DEPTH);

        Boolean blocked = BlockGetter.traverseBlocks(from, lens, level, (lvl, pos) -> {
            if (pos.equals(own1) || pos.equals(own2)) return null;
            BlockState state = lvl.getBlockState(pos);
            if (state.isAir()) return null;
            VoxelShape shape = state.getVisualShape(lvl, pos, CollisionContext.empty());
            if (shape.isEmpty() || shape.clip(from, lens, pos) == null) return null;
            // fixtures não escondem o flare umas das outras (rig denso: o de trás continua aceso)
            BlockEntity be = lvl.getBlockEntity(pos);
            if (be instanceof BaseLightBlockEntity || be instanceof ExtraLightsLightBlockEntity) return null;
            return Boolean.TRUE;
        }, lvl -> Boolean.FALSE);
        return blocked != null && blocked;
    }

    private static void cleanup() {
        Iterator<Occlusion> it = OCCLUSION.values().iterator();
        while (it.hasNext()) {
            if (frame - it.next().lastSeen > 120) it.remove();
        }
    }

    // ── Desenho ─────────────────────────────────────────────────────────────

    private static void drawAll(MultiBufferSource source, List<Entry> entries) {
        boolean anyFlare = false;
        boolean anyCore = false;
        for (Entry e : entries) {
            anyFlare |= e.flare() > 0.01f;
            anyCore |= e.core() > 0.01f;
        }
        // um tipo de cada vez: trocar de RenderType fecha o lote anterior
        if (anyFlare) {
            VertexConsumer vc = source.getBuffer(LensFlareRenderTypes.FLARE);
            for (Entry e : entries) {
                if (e.flare() <= 0.01f) continue;
                int cr = (e.color() >> 16) & 0xFF;
                int cg = (e.color() >> 8) & 0xFF;
                int cb = e.color() & 0xFF;
                // camada 1: estrela inteira, na cor da fixture
                emit(vc, e, e.flareHalf(), e.rot(), cr, cg, cb, e.flare());
                // camada 2: núcleo menor e mais branco, por cima
                emit(vc, e, e.flareHalf() * 0.42f, e.rot() + 0.3927f, // +22,5° para os raios não coincidirem
                        LensBloomCompat.whiten(cr, CORE_WHITEN),
                        LensBloomCompat.whiten(cg, CORE_WHITEN),
                        LensBloomCompat.whiten(cb, CORE_WHITEN),
                        e.flare() * 0.9f);
            }
        }
        if (anyCore) {
            VertexConsumer vc = source.getBuffer(LensFlareRenderTypes.CORE);
            for (Entry e : entries) {
                if (e.core() <= 0.01f) continue;
                int cr = (e.color() >> 16) & 0xFF;
                int cg = (e.color() >> 8) & 0xFF;
                int cb = e.color() & 0xFF;
                emit(vc, e, e.coreHalf(), 0f,
                        LensBloomCompat.whiten(cr, LENS_CORE_WHITEN),
                        LensBloomCompat.whiten(cg, LENS_CORE_WHITEN),
                        LensBloomCompat.whiten(cb, LENS_CORE_WHITEN),
                        e.core());
            }
        }
    }

    /** Quad no plano da tela (z de view constante), girado em {@code rot}. Strength >1 vira ganho de cor. */
    private static void emit(VertexConsumer vc, Entry e, float half, float rot, int r, int g, int b, float strength) {
        float a = Math.min(1f, strength);
        float gain = Mth.clamp(strength, 1f, 3f);
        int rr = Math.min(255, (int) (r * gain));
        int gg = Math.min(255, (int) (g * gain));
        int bb = Math.min(255, (int) (b * gain));
        int aa = (int) (a * 255f);

        // O flare agora testa profundidade: o quad é puxado FLARE_DEPTH_BIAS blocos para a câmera (para o corpo da própria
        // fixture não o esconder), escalando o tamanho junto, então na tela ele continua do mesmo tamanho.
        float dist = (float) Math.sqrt(e.x() * e.x() + e.y() * e.y() + e.z() * e.z());
        float k = dist > FLARE_DEPTH_BIAS + 0.5f ? (dist - FLARE_DEPTH_BIAS) / dist : 1f;
        float px = e.x() * k, py = e.y() * k, pz = e.z() * k;
        float c = (float) Math.cos(rot) * half * k;
        float s = (float) Math.sin(rot) * half * k;
        // cantos (-1,1) (1,1) (1,-1) (-1,-1) girados
        vertex(vc, px + (-c - s), py + (-s + c), pz, rr, gg, bb, aa, 0f, 0f);
        vertex(vc, px + ( c - s), py + ( s + c), pz, rr, gg, bb, aa, 1f, 0f);
        vertex(vc, px + ( c + s), py + ( s - c), pz, rr, gg, bb, aa, 1f, 1f);
        vertex(vc, px + (-c + s), py + (-s - c), pz, rr, gg, bb, aa, 0f, 1f);
    }

    private static void vertex(VertexConsumer vc, float x, float y, float z, int r, int g, int b, int a, float u, float v) {
        vc.vertex(x, y, z).color(r, g, b, a).uv(u, v).endVertex();
    }

    // ── Util ────────────────────────────────────────────────────────────────

    private static float cosDeg(float deg) {
        return (float) Math.cos(Math.toRadians(deg));
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
