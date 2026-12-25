package com.github.dumann089.theatricalextralights.client.crowd;

/** Pose calculada para um frame. Ângulos em radianos, no espaço do modelo de jogador do Minecraft. */
public final class CrowdPose {
    /** Deslocamento vertical em blocos (negativo = mais baixo). */
    public float yOffset;
    public float bodyX, bodyZ;
    /** Somado à direção do olhar. */
    public float headX, headY, headZ;
    /** Cada array é {xRot, yRot, zRot}. */
    public final float[] rArm = new float[3];
    public final float[] lArm = new float[3];
    public final float[] rLeg = new float[3];
    public final float[] lLeg = new float[3];

    public void reset() {
        yOffset = 0f;
        bodyX = bodyZ = 0f;
        headX = headY = headZ = 0f;
        set(rArm, 0f, 0f, 0f);
        set(lArm, 0f, 0f, 0f);
        set(rLeg, 0f, 0f, 0f);
        set(lLeg, 0f, 0f, 0f);
    }

    /**
     * Mistura: this = from + (this - from) * w. Na entrada, {@code this} guarda a pose de DESTINO e {@code from}
     * a de ORIGEM; w = 0 dá a origem, w = 1 dá o destino. É assim que a troca de animação fica suave.
     */
    public void blendFrom(CrowdPose from, float w) {
        yOffset = lerp(from.yOffset, yOffset, w);
        bodyX = lerp(from.bodyX, bodyX, w);
        bodyZ = lerp(from.bodyZ, bodyZ, w);
        headX = lerp(from.headX, headX, w);
        headY = lerp(from.headY, headY, w);
        headZ = lerp(from.headZ, headZ, w);
        blend(from.rArm, rArm, w);
        blend(from.lArm, lArm, w);
        blend(from.rLeg, rLeg, w);
        blend(from.lLeg, lLeg, w);
    }

    private static void blend(float[] from, float[] to, float w) {
        for (int i = 0; i < 3; i++) {
            to[i] = lerp(from[i], to[i], w);
        }
    }

    private static float lerp(float a, float b, float w) {
        return a + (b - a) * w;
    }

    static void set(float[] a, float x, float y, float z) {
        a[0] = x;
        a[1] = y;
        a[2] = z;
    }
}
