package com.github.dumann089.theatricalextralights.client.blockentities;

import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdBatch;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdFigureDrawer;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdSkinPool;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Membro do público. Aqui só se decide SE desenha (recorte por frustum) e se ENFILEIRA para o flush único do quadro
 * ({@link CrowdBatch}); a animação e o desenho de cada boneco ficam em {@link CrowdFigureDrawer}.
 *
 * <p>Se o lote não estiver disponível, desenha direto no buffer do vanilla (comportamento antigo).
 */
public class CrowdRenderer implements BlockEntityRenderer<CrowdBlockEntity> {

    /** Desliga o recorte por frustum se algum mod de câmera/shader causar sumiço de bonecos. */
    public static boolean frustumCulling = true;

    /** Esfera que cobre o boneco inteiro, inclusive no pulo mais alto e sentado no degrau. */
    private static final float CULL_RADIUS = 2.0f;
    private static final float CENTER_X = 0.5f;
    private static final float CENTER_Y = 0.85f;
    private static final float CENTER_Z = 0.5f;

    public CrowdRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Seções já desenhadas pelo buffer da GPU não passam pelo block entity renderer. */
    @Override
    public boolean shouldRender(CrowdBlockEntity be, net.minecraft.world.phys.Vec3 cameraPos) {
        return !com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpu.usesGpu(be);
    }

    /** Sem limite de distância: o público aparece até onde o mundo renderiza (o vanilla cortava em 64 blocos). */
    @Override
    public int getViewDistance() {
        return 4096;
    }

    @Override
    public void render(CrowdBlockEntity be, float partialTick, PoseStack ps, MultiBufferSource buffers,
                       int light, int overlay) {
        if (be.getLevel() == null) {
            return;
        }
        if (frustumCulling && outsideView(ps)) {
            be.clientLastMillis = 0L;   // ao reaparecer, o olhar já nasce certo (sem girar na cara do jogador)
            return;
        }
        if (CrowdBatch.enqueue(be, partialTick, ps.last().pose(), light)) {
            return;                      // será desenhado no flush único do quadro
        }
        CrowdFigureDrawer.draw(be, partialTick, ps,
                buffers.getBuffer(RenderType.entityCutoutNoCull(CrowdSkinPool.ATLAS)), light);
    }

    /**
     * Esfera contra o frustum da projeção em perspectiva atual. A matriz de modelo/visão já inclui a rotação da
     * câmera e a translação até o bloco, então o centro do boneco vira coordenada de olho. Em projeção que não
     * é perspectiva (mapas de sombra, por exemplo) nunca recorta.
     */
    private static boolean outsideView(PoseStack ps) {
        Matrix4f proj = RenderSystem.getProjectionMatrix();
        if (proj.m23() != -1.0f || proj.m00() == 0f || proj.m11() == 0f) {
            return false;
        }
        Matrix4f mv = ps.last().pose();
        float x = mv.m00() * CENTER_X + mv.m10() * CENTER_Y + mv.m20() * CENTER_Z + mv.m30();
        float y = mv.m01() * CENTER_X + mv.m11() * CENTER_Y + mv.m21() * CENTER_Z + mv.m31();
        float z = mv.m02() * CENTER_X + mv.m12() * CENTER_Y + mv.m22() * CENTER_Z + mv.m32();
        if (z > CULL_RADIUS) {
            return true;                                   // atrás da câmera
        }
        float depth = -z;
        float tanH = 1f / proj.m00();
        float tanV = 1f / proj.m11();
        float reachX = depth * tanH + CULL_RADIUS * Mth.sqrt(1f + tanH * tanH);
        float reachY = depth * tanV + CULL_RADIUS * Mth.sqrt(1f + tanV * tanV);
        return Math.abs(x) > reachX || Math.abs(y) > reachY;
    }
}
