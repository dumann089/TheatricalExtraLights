package com.github.dumann089.theatricalextralights.crowd;

/**
 * "Personalidade" fixa de cada bloco, derivada da semente sorteada quando o bloco é colocado. É o que impede
 * o público de ficar sincronizado: cada um tem fase, andamento, amplitude e estilo de gesto próprios.
 */
public final class CrowdPersonality {

    /** Deslocamento de tempo em segundos (só para ninguém começar junto; pequeno para manter precisão na GPU). */
    public final float phase;
    /** Multiplicador de andamento: 0,88 a 1,14. */
    public final float tempo;
    /** Amplitude dos gestos: 0,8 a 1,2. */
    public final float amp;
    /** Altura relativa do pulo: 0,55 a 1,0. */
    public final float jumpiness;
    /** Velocidade de giro ao olhar um alvo: 0,6 a 1,4. */
    public final float turnSpeed;
    /** Multiplicador da frequência do balanço lento. */
    public final float swayMul;
    /** 1 = pula a cada batida; 0,5 = pula a cada duas batidas. */
    public final float partyHzMul;
    public final int relaxedStyle;
    public final int calmStyle;
    public final int partyStyle;
    public final float r1;
    public final float r2;

    public CrowdPersonality(int seed) {
        this.phase = rnd(seed, 1) * 64f;
        this.tempo = 0.88f + rnd(seed, 2) * 0.26f;
        this.amp = 0.8f + rnd(seed, 3) * 0.4f;
        this.jumpiness = 0.55f + rnd(seed, 4) * 0.45f;
        this.turnSpeed = 0.6f + rnd(seed, 5) * 0.8f;
        this.swayMul = 0.8f + rnd(seed, 6) * 0.4f;
        this.partyHzMul = rnd(seed, 7) < 0.2f ? 0.5f : 1.0f;
        this.relaxedStyle = Math.min(2, (int) (rnd(seed, 8) * 3f));
        this.calmStyle = Math.min(2, (int) (rnd(seed, 9) * 3f));
        this.partyStyle = Math.min(3, (int) (rnd(seed, 10) * 4f));
        this.r1 = rnd(seed, 11);
        this.r2 = rnd(seed, 12);
    }

    /** Hash tipo splitmix64 -> [0, 1). */
    public static float rnd(int seed, int salt) {
        long z = (seed * 0x9E3779B97F4A7C15L) + (salt * 0xBF58476D1CE4E5B9L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= (z >>> 31);
        return (z >>> 40) / (float) (1 << 24);
    }
}
