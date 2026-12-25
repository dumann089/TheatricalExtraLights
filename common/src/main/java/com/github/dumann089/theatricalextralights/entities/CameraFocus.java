package com.github.dumann089.theatricalextralights.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * Ajuste de foco de uma câmera. Prioridade: entidade alvo, ponto fixo, distância manual; sem nenhum, autofoco.
 *
 * @param entityId entidade seguida pelo foco (-1 = nenhuma)
 * @param point    bloco em que o foco foi travado (null = nenhum)
 * @param distance foco manual em blocos (0 = desligado)
 * @param aperture número f: menor = mais desfoque
 */
public record CameraFocus(int entityId, @Nullable BlockPos point, float distance, float aperture) {

    public static final float[] APERTURES = {1.4f, 2f, 2.8f, 4f, 5.6f, 8f, 11f, 16f};
    public static final float DEFAULT_APERTURE = 2.8f;
    public static final float MIN_DISTANCE = 0.5f;
    public static final float MAX_DISTANCE = 256f;

    public CameraFocus {
        entityId = Math.max(-1, entityId);
        distance = Float.isFinite(distance) && distance > 0f ? Mth.clamp(distance, MIN_DISTANCE, MAX_DISTANCE) : 0f;
        aperture = Float.isFinite(aperture)
                ? Mth.clamp(aperture, APERTURES[0], APERTURES[APERTURES.length - 1]) : DEFAULT_APERTURE;
    }

    /** Modos do foco gravado num quadro de gravação (ver {@code BroadcastCameraEntity.PB_FOCUS_MODE}). */
    public static final int RECORDED_AUTO = 0;
    public static final int RECORDED_POINT = 1;
    public static final int RECORDED_MANUAL = 2;

    /**
     * Foco de um quadro de gravação. Um alvo gravado (entidade ou bloco) vira a posição dele no mundo, e aqui essa
     * posição é convertida na distância ao longo do eixo da lente (é essa a profundidade que o foco usa), então o
     * foco acompanha o alvo mesmo que ele não exista mais ou a câmera tenha andado.
     *
     * @param eye   posição da lente neste instante
     * @param yaw   direção da lente (graus)
     * @param pitch inclinação da lente (graus)
     */
    public static CameraFocus fromRecording(float mode, float x, float y, float z, float distance, float aperture,
                                            Vec3 eye, float yaw, float pitch) {
        float focusDistance = 0f;
        if (Math.round(mode) == RECORDED_POINT && Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)) {
            Vec3 look = Vec3.directionFromRotation(pitch, yaw);
            double depth = (x - eye.x) * look.x + (y - eye.y) * look.y + (z - eye.z) * look.z;
            focusDistance = depth >= MIN_DISTANCE ? (float) depth : 0f; // atrás da lente: volta ao autofoco
        } else if (Math.round(mode) == RECORDED_MANUAL) {
            focusDistance = distance;
        }
        return new CameraFocus(-1, null, focusDistance, aperture);
    }

    public CameraFocus auto() {
        return new CameraFocus(-1, null, 0f, aperture);
    }

    public CameraFocus onEntity(int id) {
        return new CameraFocus(id, null, 0f, aperture);
    }

    public CameraFocus onPoint(BlockPos pos) {
        return new CameraFocus(-1, pos, 0f, aperture);
    }

    public CameraFocus manual(float blocks) {
        return new CameraFocus(-1, null, Math.max(MIN_DISTANCE, blocks), aperture);
    }

    /** Anda {@code steps} posições na escala de aberturas. */
    public CameraFocus stepAperture(int steps) {
        int nearest = 0;
        for (int i = 1; i < APERTURES.length; i++) {
            if (Math.abs(APERTURES[i] - aperture) < Math.abs(APERTURES[nearest] - aperture)) {
                nearest = i;
            }
        }
        return new CameraFocus(entityId, point, distance,
                APERTURES[Mth.clamp(nearest + steps, 0, APERTURES.length - 1)]);
    }
}
