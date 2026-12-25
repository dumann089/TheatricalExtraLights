package com.github.dumann089.theatricalextralights.client.crowd.gpu;

import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdRig;
import com.github.dumann089.theatricalextralights.client.crowd.CrowdSkinPool;
import com.github.dumann089.theatricalextralights.crowd.CrowdPersonality;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import java.util.Arrays;

/**
 * Monta o buffer ESTÁTICO de uma seção (todos os bonecos dela) no formato {@link CrowdGpuFormat}. A geometria vem do
 * próprio modelo vanilla: cada peça é "gravada" uma vez por skin (posições, UVs e normais exatas) e depois só é
 * copiada, então não há medidas escritas à mão que possam divergir do modelo animado.
 */
public final class CrowdGpuMesher {

    /** Peças na ordem em que são gravadas; as 6 últimas colunas são as camadas de overlay (máscara do SkinPool). */
    private static final int PARTS = 12;
    /** Peça -> peça da pose (0 cabeça, 1 corpo, 2 braço D, 3 braço E, 4 perna D, 5 perna E). */
    private static final int[] POSE_OF = {0, 0, 1, 1, 2, 3, 2, 3, 4, 5, 4, 5};
    /** Peça -> bit de overlay exigido (0 = peça base, sempre desenhada). */
    private static final int[] LAYER_OF = {
            0, CrowdSkinPool.HAT, 0, CrowdSkinPool.JACKET,
            0, 0, CrowdSkinPool.R_SLEEVE, CrowdSkinPool.L_SLEEVE,
            0, 0, CrowdSkinPool.R_PANTS, CrowdSkinPool.L_PANTS};

    /** Geometria local das peças. 8 floats por vértice: xyz (relativo ao pivô), uv, nxyz. */
    public static final class Captured {
        final float[][] data = new float[PARTS][];
        final byte[][] face = new byte[PARTS][];     // por quad
    }

    private CrowdGpuMesher() {}

    // ------------------------------------------------------------------ captura

    private static final class Recorder implements VertexConsumer {
        float[] buf = new float[8 * 128];
        int n;

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v,
                           int overlay, int light, float nx, float ny, float nz) {
            if (n + 8 > buf.length) {
                buf = Arrays.copyOf(buf, buf.length * 2);
            }
            buf[n++] = x;
            buf[n++] = y;
            buf[n++] = z;
            buf[n++] = u;
            buf[n++] = v;
            buf[n++] = nx;
            buf[n++] = ny;
            buf[n++] = nz;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    public static Captured capture(CrowdRig rig) {
        ModelPart[] parts = {rig.head, rig.hat, rig.body, rig.jacket, rig.rightArm, rig.leftArm, rig.rightSleeve,
                rig.leftSleeve, rig.rightLeg, rig.leftLeg, rig.rightPants, rig.leftPants};
        Captured c = new Captured();
        for (int i = 0; i < PARTS; i++) {
            ModelPart part = parts[i];
            part.xRot = 0f;
            part.yRot = 0f;
            part.zRot = 0f;
            Recorder rec = new Recorder();
            part.render(new PoseStack(), rec, 0, 0);
            float px = part.x / 16f;
            float py = part.y / 16f;
            float pz = part.z / 16f;
            float[] d = Arrays.copyOf(rec.buf, rec.n);
            for (int o = 0; o < d.length; o += 8) {      // o ModelPart já embutiu o pivô nas posições: tira
                d[o] -= px;
                d[o + 1] -= py;
                d[o + 2] -= pz;
            }
            c.data[i] = d;
            byte[] faces = new byte[d.length / 32];
            for (int q = 0; q < faces.length; q++) {
                faces[q] = (byte) faceOf(d[q * 32 + 5], d[q * 32 + 6], d[q * 32 + 7]);
            }
            c.face[i] = faces;
        }
        return c;
    }

    /** Normal alinhada a um eixo -> 0:+x 1:-x 2:+y 3:-y 4:+z 5:-z. */
    static int faceOf(float nx, float ny, float nz) {
        float ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
        if (ax >= ay && ax >= az) {
            return nx >= 0 ? 0 : 1;
        }
        if (ay >= az) {
            return ny >= 0 ? 2 : 3;
        }
        return nz >= 0 ? 4 : 5;
    }

    /**
     * Faces que ficam sempre escondidas dentro/entre as peças e por isso nem vão para o buffer: a de baixo da cabeça
     * (pescoço) e a "de cima" (lado do ombro/quadril) do corpo, braços e pernas. Em y do modelo, +y é para baixo.
     */
    static boolean hiddenFace(int posePart, int face) {
        if (posePart == 0) {
            return face == 2;          // cabeça: +y (embaixo)
        }
        return face == 3;              // corpo, braços, pernas: -y (em cima)
    }

    // ------------------------------------------------------------------ seção

    private static byte b(float unit) {
        return (byte) Math.round(Math.max(0f, Math.min(1f, unit)) * 255f);
    }

    /** Escreve todos os bonecos da lista. Devolve a quantidade de vértices. */
    public static int build(BufferBuilder bb, Iterable<CrowdBlockEntity> list, int minX, int minY, int minZ,
                            java.util.function.ToIntFunction<CrowdBlockEntity> lightOf) {
        int verts = 0;
        for (CrowdBlockEntity be : list) {
            CrowdSkinPool.Skin skin = CrowdSkinPool.get(be.getSeed());
            Captured cap = skin.gpuCapture();
            CrowdPersonality p = be.getPersonality();
            int light = lightOf.applyAsInt(be);
            short blockLight = (short) (light & 0xFFFF);
            short skyLight = (short) ((light >> 16) & 0xFFFF);

            float ix = be.getBlockPos().getX() - minX;
            float iy = be.getBlockPos().getY() - minY;
            float iz = be.getBlockPos().getZ() - minZ;
            float yaw = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();

            byte a0 = b(p.phase / 64f), a1 = b((p.tempo - 0.88f) / 0.26f), a2 = b((p.amp - 0.8f) / 0.4f),
                    a3 = b((p.jumpiness - 0.55f) / 0.45f);
            byte b0 = b((p.turnSpeed - 0.6f) / 0.8f), b1 = b((p.swayMul - 0.8f) / 0.4f),
                    b2 = (byte) (p.partyHzMul < 0.75f ? 255 : 0), b3 = b(p.r1);
            byte c0 = b(p.r2), c1 = (byte) p.relaxedStyle, c2 = (byte) p.calmStyle, c3 = (byte) p.partyStyle;
            byte slim = (byte) (skin.slim ? 1 : 0);

            for (int i = 0; i < PARTS; i++) {
                if (LAYER_OF[i] != 0 && (skin.layers & LAYER_OF[i]) == 0) {
                    continue;
                }
                float[] d = cap.data[i];
                byte[] faces = cap.face[i];
                int pose = POSE_OF[i];
                for (int q = 0; q < faces.length; q++) {
                    int face = faces[q];
                    if (LAYER_OF[i] == 0 && hiddenFace(pose, face)) {
                        continue;
                    }
                    for (int v = 0; v < 4; v++) {
                        int o = q * 32 + v * 8;
                        bb.putFloat(0, d[o]);
                        bb.putFloat(4, d[o + 1]);
                        bb.putFloat(8, d[o + 2]);
                        bb.nextElement();
                        bb.putFloat(0, d[o + 3]);
                        bb.putFloat(4, d[o + 4]);
                        bb.nextElement();
                        bb.putShort(0, blockLight);
                        bb.putShort(2, skyLight);
                        bb.nextElement();
                        bb.putFloat(0, ix);
                        bb.putFloat(4, iy);
                        bb.putFloat(8, iz);
                        bb.putFloat(12, yaw);
                        bb.nextElement();
                        bb.putByte(0, a0);
                        bb.putByte(1, a1);
                        bb.putByte(2, a2);
                        bb.putByte(3, a3);
                        bb.nextElement();
                        bb.putByte(0, b0);
                        bb.putByte(1, b1);
                        bb.putByte(2, b2);
                        bb.putByte(3, b3);
                        bb.nextElement();
                        bb.putByte(0, c0);
                        bb.putByte(1, c1);
                        bb.putByte(2, c2);
                        bb.putByte(3, c3);
                        bb.nextElement();
                        bb.putByte(0, (byte) pose);
                        bb.putByte(1, (byte) face);
                        bb.putByte(2, slim);
                        bb.putByte(3, (byte) (LAYER_OF[i] != 0 ? 1 : 0));   // 1 = overlay (some nos níveis de LOD 1+)
                        bb.nextElement();
                        bb.endVertex();
                        verts++;
                    }
                }
            }
        }
        return verts;
    }
}
