package com.github.dumann089.theatricalextralights.client.crowd;

import com.github.dumann089.theatricalextralights.TheatricalExtraLights;
import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Fila do público, esvaziada em UM flush por quadro. É o mesmo padrão do bloom das lentes e do
 * {@code LazyRenderers}: durante o loop de block entities o renderer só ENFILEIRA (posição, luz, matriz); depois,
 * no fim do {@code renderWorldLast} (ver {@code TheatricalClientMixin}), todos são desenhados em sequência no mesmo
 * buffer e há um único {@code endBatch}.
 *
 * <p>Por que isso importa: o {@code BufferSource} do vanilla fecha, envia e desenha o lote toda vez que o
 * {@code RenderType} pedido muda. Num estádio, o loop de block entities alterna entre o público e outros tipos
 * (luzes, treliças...), e cada alternância descarregava o lote do público. Aqui o público inteiro vira um lote só.
 *
 * <p>Se o gancho do flush não estiver rodando (ou der erro), o renderer volta a desenhar direto, como antes.
 */
public final class CrowdBatch {

    private static final int MAX = 262_144;
    private static final long STALE_NS = 2_000_000_000L;

    private static CrowdBlockEntity[] bes = new CrowdBlockEntity[4096];
    private static float[] partials = new float[4096];
    private static int[] lights = new int[4096];
    private static Matrix4f[] poses = new Matrix4f[4096];
    private static int count;

    private static boolean hookSeen;
    private static boolean disabled;
    private static long lastFlushNs;
    private static double camX, camY, camZ;

    private static final PoseStack FLUSH_STACK = new PoseStack();

    private CrowdBatch() {}

    /** true = enfileirado (será desenhado no flush); false = o chamador deve desenhar na hora. */
    public static boolean enqueue(CrowdBlockEntity be, float partialTick, Matrix4f pose, int light) {
        if (disabled || !hookSeen) {
            return false;                       // ainda não vimos um flush rodar: desenha direto
        }
        if (System.nanoTime() - lastFlushNs > STALE_NS) {
            hookSeen = false;                   // o gancho parou de rodar (ex.: outro estado de render): desenha direto
            clear();
            return false;
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (count > 0 && (cam.x != camX || cam.y != camY || cam.z != camZ)) {
            clear();                            // sobra de outra passada de render (outra câmera): não serve
        }
        if (count == 0) {
            camX = cam.x;
            camY = cam.y;
            camZ = cam.z;
        }
        if (count >= MAX) {
            return false;
        }
        if (count == bes.length) {
            int n = bes.length * 2;
            bes = java.util.Arrays.copyOf(bes, n);
            partials = java.util.Arrays.copyOf(partials, n);
            lights = java.util.Arrays.copyOf(lights, n);
            poses = java.util.Arrays.copyOf(poses, n);
        }
        Matrix4f m = poses[count];
        if (m == null) {
            m = new Matrix4f();
            poses[count] = m;
        }
        m.set(pose);                            // cópia de valores: a PoseStack do loop de block entities muda depois
        bes[count] = be;
        partials[count] = partialTick;
        lights[count] = light;
        count++;
        return true;
    }

    /** Chamado uma vez por quadro, no fim do renderWorldLast (via mixin). */
    public static void flush(MultiBufferSource.BufferSource buffers) {
        hookSeen = true;
        lastFlushNs = System.nanoTime();
        if (count == 0 || disabled) {
            return;
        }
        try {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (cam.x != camX || cam.y != camY || cam.z != camZ) {
                return;                         // enfileirado por outra câmera: descarta (finally limpa)
            }
            RenderType type = RenderType.entityCutoutNoCull(CrowdSkinPool.ATLAS);
            VertexConsumer vc = buffers.getBuffer(type);
            PoseStack ps = FLUSH_STACK;
            for (int i = 0; i < count; i++) {
                Matrix4f m = poses[i];
                ps.last().pose().set(m);
                ps.last().normal().set(m);      // só rotação + translação: o 3x3 da pose é a matriz de normais
                CrowdFigureDrawer.draw(bes[i], partials[i], ps, vc, lights[i]);
            }
            buffers.endBatch(type);             // o único flush do público no quadro
        } catch (Throwable t) {
            disabled = true;                    // volta ao desenho direto, sem derrubar o jogo
            TheatricalExtraLights.LOGGER.error("Crowd: batched flush failed; drawing figures directly from now on", t);
        } finally {
            clear();
        }
    }

    private static void clear() {
        for (int i = 0; i < count; i++) {
            bes[i] = null;                      // não reter block entities descarregados
        }
        count = 0;
    }
}
