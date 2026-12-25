package com.github.dumann089.theatricalextralights.client;

import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Transição suave de cor e intensidade dos scrollers de gel, com a mesma velocidade das outras fixtures
 * ({@link TheatricalExtraLightsConfig#getColorTransitionSpeed()}, fração do caminho por tick).
 *
 * <p>Nas outras fixtures o suavizado vem do dimmer/RGB do DMX. Nos scrollers a cor sai do gel que está na frente da
 * lente e a intensidade vem por zona, então os valores-alvo são calculados no renderer e passam por aqui. O estado
 * fica por block entity e canal (lentes, luzes), e anda por tempo real, não por quadro.
 */
public final class ScrollerSmoothing {

    public static final int CHANNEL_LENSES = 0;
    public static final int CHANNEL_LIGHTS = 1;
    private static final int CHANNELS = 2;

    private static final Map<BlockEntity, State[]> STATES = new WeakHashMap<>();

    private ScrollerSmoothing() {
    }

    private static final class State {
        float[] value;
        long lastNanos;
    }

    /**
     * Substitui, em {@code values}, o alvo pelo valor suavizado (0..255 por componente).
     * Na primeira chamada, ou se o tamanho mudou, usa o alvo direto.
     */
    public static void smooth(BlockEntity owner, int channel, float[] values) {
        State[] perChannel = STATES.computeIfAbsent(owner, k -> new State[CHANNELS]);
        State state = perChannel[channel];
        long now = System.nanoTime();
        if (state == null || state.value.length != values.length) {
            state = new State();
            state.value = values.clone();
            state.lastNanos = now;
            perChannel[channel] = state;
            return;
        }
        float dt = Math.min(0.25f, Math.max(0f, (now - state.lastNanos) / 1.0e9f));
        state.lastNanos = now;
        float speed = TheatricalExtraLightsConfig.getColorTransitionSpeed();
        // "speed" é a fração por tick (20/s); converte para o tempo real decorrido
        float alpha = speed >= 0.999f ? 1f : 1f - (float) Math.pow(1.0 - speed, dt * 20.0);
        for (int i = 0; i < values.length; i++) {
            float current = state.value[i];
            float next = current + (values[i] - current) * alpha;
            if (Math.abs(values[i] - next) < 0.5f) {
                next = values[i];
            }
            state.value[i] = next;
            values[i] = next;
        }
    }
}
