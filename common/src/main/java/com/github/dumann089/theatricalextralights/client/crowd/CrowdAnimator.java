package com.github.dumann089.theatricalextralights.client.crowd;

import com.github.dumann089.theatricalextralights.crowd.CrowdPersonality;
import com.github.dumann089.theatricalextralights.crowd.CrowdSettings;
import net.minecraft.util.Mth;

/**
 * Animações procedurais do público (sem keyframes, tudo por seno). Cada bloco usa a própria
 * {@link CrowdPersonality}: fase, andamento, amplitude e estilo diferentes, e várias frequências lentas
 * incomensuráveis; por isso, mesmo com centenas de blocos, não surge sincronia.
 *
 * <p>Convenção do modelo (como no vanilla): xRot negativo levanta o braço para a frente/cima (-PI = reto para
 * cima); com o braço levantado, zRot negativo abre o braço direito para fora e zRot positivo abre o esquerdo.
 * yRot negativo no braço direito (positivo no esquerdo) leva a mão para o centro.
 */
public final class CrowdAnimator {

    /** Quanto o boneco desce para sentar no chão (as pernas ficam horizontais). */
    private static final float SIT_DROP = 0.58f;
    private static final float STEP_EXTRA = 0.5f;

    private CrowdAnimator() {}

    public static void compute(CrowdPersonality p, CrowdSettings s, double seconds, CrowdPose o) {
        o.reset();
        double t = seconds * p.tempo + p.phase;
        boolean sit = s.posture == CrowdSettings.Posture.SITTING;
        // modulação lenta da "energia" de cada pessoa
        float energy = 0.85f + 0.15f * sn(cyc(t, 0.043 + 0.01 * p.r1));

        if (sit) {
            CrowdPose.set(o.rLeg, -1.4137f, 0.3142f, 0.0785f);
            CrowdPose.set(o.lLeg, -1.4137f, -0.3142f, -0.0785f);
            o.yOffset = -(SIT_DROP + (s.seatOnStep ? STEP_EXTRA : 0f));
        }

        // olhar "solto" (o renderer anula a parte de yaw quando há alvo, via pose.headY * 0)
        o.headY = sn(cyc(t, 0.071)) * 0.35f + sn(cyc(t, 0.029 + 0.01 * p.r2)) * 0.30f;
        o.headX = sn(cyc(t, 0.053)) * 0.10f;

        switch (s.mood) {
            case CALM -> calm(p, t, sit, energy, o);
            case PARTY -> party(p, t, sit, energy, o);
            case FRENZY -> frenzy(p, t, sit, energy, o);
            default -> relaxed(p, t, sit, o);
        }
    }

    // ------------------------------------------------------------------ RELAXED

    private static void relaxed(CrowdPersonality p, double t, boolean sit, CrowdPose o) {
        float br = sn(cyc(t, 0.23)) * 0.02f;
        float sw = sn(cyc(t, 0.09 + 0.03 * p.r1)) * 0.04f;
        o.bodyZ = sw * 0.6f;

        if (sit) {
            float lean = sn(cyc(t, 0.05 + 0.02 * p.r2)) * 0.05f;
            o.bodyX = -0.04f + lean;
            CrowdPose.set(o.rArm, -0.9f + sn(cyc(t, 0.17)) * 0.05f, -0.12f, 0.06f + br);
            CrowdPose.set(o.lArm, -0.9f + sn(cyc(t + 0.7, 0.17)) * 0.05f, 0.12f, -0.06f - br);
            return;
        }

        switch (p.relaxedStyle) {
            case 0 -> {
                CrowdPose.set(o.rArm, 0.03f + sn(cyc(t, 0.17)) * 0.04f, 0f, 0.07f + br);
                CrowdPose.set(o.lArm, 0.03f + sn(cyc(t + 0.7, 0.17)) * 0.04f, 0f, -0.07f - br);
            }
            case 1 -> { // mãos na frente
                CrowdPose.set(o.rArm, -0.55f + sw, -0.35f, 0.05f);
                CrowdPose.set(o.lArm, -0.55f - sw, 0.35f, -0.05f);
            }
            default -> { // mãos para trás
                CrowdPose.set(o.rArm, 0.35f, 0.2f, 0.08f);
                CrowdPose.set(o.lArm, 0.35f, -0.2f, -0.08f);
            }
        }
        // troca o peso de uma perna para a outra, devagar
        float shift = sn(cyc(t, 0.06 + 0.02 * p.r2));
        CrowdPose.set(o.rLeg, shift * 0.05f, 0f, 0.03f + Math.max(0f, shift) * 0.04f);
        CrowdPose.set(o.lLeg, -shift * 0.05f, 0f, -0.03f - Math.max(0f, -shift) * 0.04f);
    }

    // ------------------------------------------------------------------ CALM (música calma: braços lentos)

    private static void calm(CrowdPersonality p, double t, boolean sit, float energy, CrowdPose o) {
        float k = sn(cyc(t, 0.20 * p.swayMul)) * 0.38f * p.amp * energy;   // balanço lateral bem lento (~5 s)
        float raise = 0.10f * sn(cyc(t, 0.25 * p.swayMul));
        switch (p.calmStyle) {
            case 0 -> { // os dois braços para cima
                CrowdPose.set(o.rArm, -2.8f + raise, 0f, -0.30f + k);
                CrowdPose.set(o.lArm, -2.8f - raise, 0f, 0.30f + k);
            }
            case 1 -> { // um braço para cima, o outro solto
                CrowdPose.set(o.rArm, -2.75f + raise, 0f, -0.28f + k);
                CrowdPose.set(o.lArm, 0.03f, 0f, -0.08f - k * 0.1f);
            }
            default -> { // "isqueiro/celular": um braço levantado quase parado
                CrowdPose.set(o.rArm, -2.35f + raise * 0.5f, 0f, -0.12f + k * 0.4f);
                CrowdPose.set(o.lArm, -0.3f, 0f, -0.08f);
            }
        }
        o.bodyZ = k * 0.12f;
        o.headZ = k * 0.10f;
        o.headX = -0.10f + o.headX * 0.3f;   // olha um pouco para cima, na direção do palco
        if (sit) {
            o.bodyX = -0.03f + 0.05f * sn(cyc(t, 0.1 * p.swayMul));
        } else {
            o.yOffset = sn(cyc(t, 0.40 * p.swayMul)) * 0.008f;
            float step = sn(cyc(t, 0.10 + 0.03 * p.r2));
            CrowdPose.set(o.rLeg, step * 0.04f, 0f, 0.04f);
            CrowdPose.set(o.lLeg, -step * 0.04f, 0f, -0.04f);
        }
    }

    // ------------------------------------------------------------------ PARTY (pulando e celebrando)

    private static void party(CrowdPersonality p, double t, boolean sit, float energy, CrowdPose o) {
        float hz = 2.05f * p.partyHzMul;
        float u = cyc(t, hz);
        float par = 4f * u * (1f - u);                  // parábola do pulo, 0..1
        float jump = p.jumpiness * energy;

        if (!sit) {
            o.yOffset = par * 0.24f * jump;
            CrowdPose.set(o.rLeg, 0.12f - 0.50f * par * jump, 0f, 0.05f);
            CrowdPose.set(o.lLeg, -0.15f * par * jump, 0f, -0.05f);
        } else {
            o.yOffset += par * 0.035f;
            o.bodyX = -0.04f + 0.10f * sn(cyc(t, hz * 0.5));
            o.bodyZ = 0.06f * sn(cyc(t, hz * 0.5 + 0.25));
        }

        switch (p.partyStyle) {
            case 0 -> { // os dois braços para cima, acenando
                CrowdPose.set(o.rArm, -2.85f + 0.28f * sn(u), 0f, -(0.32f + 0.20f * sn(u + 0.25f)));
                CrowdPose.set(o.lArm, -2.85f + 0.28f * sn(u + 0.5f), 0f, 0.32f + 0.20f * sn(u + 0.75f));
            }
            case 1 -> { // soco no ar com um braço
                CrowdPose.set(o.rArm, -2.80f + 0.40f * sn(u), 0f, -0.25f);
                CrowdPose.set(o.lArm, 0.20f * sn(u), 0f, -0.15f - 0.10f * par);
            }
            case 2 -> { // braços alternando, meio tempo
                float a = sn(cyc(t, hz * 0.5));
                CrowdPose.set(o.rArm, -1.75f - 1.15f * a, 0f, -0.20f);
                CrowdPose.set(o.lArm, -1.75f + 1.15f * a, 0f, 0.20f);
            }
            default -> { // palmas
                float c = 0.5f + 0.5f * sn(cyc(t, hz));
                CrowdPose.set(o.rArm, -1.30f, -0.43f * c, 0f);
                CrowdPose.set(o.lArm, -1.30f, 0.43f * c, 0f);
            }
        }
        o.headX = 0.15f * sn(u) - 0.05f;   // balança a cabeça no ritmo
        o.headY *= 0.25f;
        o.headZ = 0.05f * sn(cyc(t, hz * 0.5));
    }

    // ------------------------------------------------------------------ FRENZY (festa muito mais intensa)

    /**
     * Pulo ~2,4x mais alto (até ~0,6 bloco), mais rápido, pernas chutando alternadas, braços varrendo o ar com
     * o dobro de amplitude e a cabeça balançando forte ("headbang"). Os 4 estilos de braço continuam sendo
     * sorteados por pessoa, então a multidão não faz todo o mesmo gesto.
     */
    private static void frenzy(CrowdPersonality p, double t, boolean sit, float energy, CrowdPose o) {
        float hz = 2.7f;
        float u = cyc(t, hz);
        float par = 4f * u * (1f - u);
        float jump = (0.78f + 0.22f * p.jumpiness) * (0.88f + 0.12f * energy);
        float land = (float) Math.pow(1f - par, 6);             // perto do chão: agacha um pouco
        float alt = sn(cyc(t, hz * 0.5));                         // qual perna chuta neste pulo

        if (!sit) {
            o.yOffset = par * 0.58f * jump - 0.05f * land;
            CrowdPose.set(o.rLeg, -0.15f - 0.85f * par * (0.55f + 0.45f * alt), 0f, 0.12f);
            CrowdPose.set(o.lLeg, -0.15f - 0.85f * par * (0.55f - 0.45f * alt), 0f, -0.12f);
            o.bodyX = 0.14f * sn(u + 0.2f);
            o.bodyZ = 0.10f * alt;
        } else {
            o.yOffset += par * 0.12f * jump;                      // quicando no assento
            CrowdPose.set(o.rLeg, -1.4137f + 0.30f * sn(u), 0.3142f, 0.0785f);
            CrowdPose.set(o.lLeg, -1.4137f - 0.30f * sn(u), -0.3142f, -0.0785f);
            o.bodyX = -0.02f + 0.18f * sn(u);
            o.bodyZ = 0.10f * alt;
        }

        switch (p.partyStyle) {
            case 0 -> { // os dois braços para cima, balançando
                CrowdPose.set(o.rArm, -2.75f + 0.45f * sn(2f * u), 0f, -(0.45f + 0.35f * sn(u + 0.25f)));
                CrowdPose.set(o.lArm, -2.75f + 0.45f * sn(2f * u + 0.5f), 0f, 0.45f + 0.35f * sn(u + 0.75f));
            }
            case 1 -> { // socos alternados, rápidos
                float a = sn(u);
                CrowdPose.set(o.rArm, -1.95f - 1.05f * a, 0f, -0.30f);
                CrowdPose.set(o.lArm, -1.95f + 1.05f * a, 0f, 0.30f);
            }
            case 2 -> { // braços girando
                CrowdPose.set(o.rArm, -2.2f + 0.95f * sn(u), 0f, -(0.55f - 0.55f * sn(u + 0.25f)));
                CrowdPose.set(o.lArm, -2.2f + 0.95f * sn(u + 0.5f), 0f, 0.55f - 0.55f * sn(u + 0.75f));
            }
            default -> { // "air guitar" com a cabeça batendo
                CrowdPose.set(o.rArm, -1.1f + 0.35f * sn(2f * u), -0.35f, 0.1f);
                CrowdPose.set(o.lArm, -1.35f + 0.25f * sn(2f * u + 0.3f), 0.5f, -0.1f);
            }
        }
        o.headX = 0.55f * sn(u) - 0.05f;
        o.headY *= 0.1f;
        o.headZ = 0.18f * alt;
    }

    // ------------------------------------------------------------------ util

    /** Fração de ciclo em [0,1) usando double (não perde precisão com o tempo de jogo alto). */
    private static float cyc(double t, double hz) {
        double c = (t * hz) % 1.0;
        if (c < 0) {
            c += 1.0;
        }
        return (float) c;
    }

    private static float sn(float cycle) {
        return Mth.sin(cycle * Mth.TWO_PI);
    }
}
