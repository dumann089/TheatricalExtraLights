package com.github.dumann089.theatricalextralights.blockentities.interfaces;

import com.github.dumann089.theatricalextralights.client.gobo.GoboLibrary;
import com.github.dumann089.theatricalextralights.client.gobo.GoboWheelAnimator;

public interface HasGobo extends HasExtendedBeamChannels {

    /** Slot del gobo (0 = primer elemento de la rueda). */
    @Override
    int getGobo();

    /** Vitesse de rotation du gobo 0–255. */
    @Override
    int getGoboSpin();

    /** Librería de gobos del fixture. */
    GoboLibrary getGoboLibrary();

    /** Rotación acumulada del gobo en grados (animada en lightTick). */
    float getGoboRotation();

    GoboWheelAnimator getGoboAnimator();

    /**
     * Posição contínua da roda em slots (0..n-1), função direta do DMX: nos valores inteiros o gobo aparece inteiro
     * e estático, entre eles aparece parte de cada vizinho. NaN (padrão) = a fixture não tem {@code goboPos} e a roda
     * continua animando por tempo de um slot para o outro (Par56, LED Fountain).
     */
    default float getGoboPos() {
        return Float.NaN;
    }

    /** Duración de transición por posición de rueda, en milisegundos. */
    default long getGoboWheelStepDurationMs() {
        return 150L;
    }

    /** true para ruedas lineales tipo scroller; false para ruedas circulares. */
    default boolean isGoboWheelLinear() {
        return false;
    }

    /** Zoom DMX 0-255 → apertura del cono. */
    int getZoom();

    /** Zoom interpolado para partialTicks. */
    float getPartialZoom(float partialTicks);

    /** Intensidad interpolada 0-255. */
    float getPartialIntensity(float partialTicks);

    /** Color RGB suavizado (transición), empaquetado. */
    default int getPartialColour(float partialTicks) {
        return getColour();
    }

    /** Color RGB empaquetado. */
    int getColour();

    /** Focus DMX 0-255 → dureza del borde. */
    int getFocus();

    /** Pan interpolado en grados. */
    float getPartialPanDeg(float partialTicks);

    /** Tilt interpolado en grados. */
    float getPartialTiltDeg(float partialTicks);

    /** Frost 0-255 (personnalite Profile), 0 sinon. */
    default int getFrost() {
        return 0;
    }

    /** Nombre de faisceaux du prisme (1 = pas de prisme). */
    default int getPrismFacets() {
        return 1;
    }

    /** Angle du prisme en degres, interpole. */
    default float getPrismAngleDeg(float partialTicks) {
        return 0f;
    }

    /** Texture de la roue d'animation devant la porte, null = hors faisceau. */
    default net.minecraft.resources.ResourceLocation getAnimationTexture() {
        return null;
    }

    /** Orientation de la roue d'animation en degres. */
    default float getAnimationAngleDeg() {
        return 0f;
    }

    /** Defilement de la roue d'animation en tuiles, interpole. */
    default float getAnimationOffset(float partialTicks) {
        return 0f;
    }
}
