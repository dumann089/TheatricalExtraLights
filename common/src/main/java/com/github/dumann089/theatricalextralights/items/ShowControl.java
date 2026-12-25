package com.github.dumann089.theatricalextralights.items;

import com.github.dumann089.theatricalextralights.show.ShowPlaybackManager;
import com.github.dumann089.theatricalextralights.blockentities.VideoSwitcherBlockEntity;
import com.github.dumann089.theatricalextralights.crowd.CrowdNet;
import com.github.dumann089.theatricalextralights.entities.BroadcastCameraEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Lógica do servidor do Show Master: toca ou para câmeras, mesas de corte e o público, tudo no mesmo tick.
 * Quem chama já conferiu que o jogador está com o Show Master na mão.
 */
public final class ShowControl {

    /** Modo de seleção: nenhum, só os indicados, ou todos do mundo. */
    public static final int NONE = 0;
    public static final int LIST = 1;
    public static final int ALL = 2;

    private ShowControl() {
    }

    public record Result(int cameras, int desks, boolean crowd) {
    }

    public static Result apply(ServerPlayer player, boolean start, int cameraMode, int[] cameraIds,
                               int deskMode, long[] deskPositions, boolean crowd, boolean show) {
        ServerLevel level = player.serverLevel();
        boolean play = start;

        int cameras = 0;
        if (cameraMode == ALL) {
            for (BroadcastCameraEntity camera : level.getEntities(EntityTypeTest.forClass(BroadcastCameraEntity.class), e -> true)) {
                cameras += act(camera, play);
            }
        } else if (cameraMode == LIST) {
            for (int id : cameraIds) {
                Entity entity = level.getEntity(id);
                if (entity instanceof BroadcastCameraEntity camera) {
                    cameras += act(camera, play);
                }
            }
        }

        int desks = 0;
        if (deskMode == ALL) {
            desks = VideoSwitcherBlockEntity.playAll(level, play);
        } else if (deskMode == LIST) {
            for (long packed : deskPositions) {
                desks += VideoSwitcherBlockEntity.playOne(level, BlockPos.of(packed), play) ? 1 : 0;
            }
        }

        if (show) {
            if (play) {
                ShowPlaybackManager.startArmed(player);
            } else {
                ShowPlaybackManager.stop(player.getUUID());
            }
        }

        boolean crowdActed = crowd && CrowdNet.playSequence(player, play);
        return new Result(cameras, desks, crowdActed);
    }

    /** Devolve 1 se a câmera tinha algo para tocar (ou parar). */
    private static int act(BroadcastCameraEntity camera, boolean play) {
        if (play) {
            camera.startArmedPlayback();
            return camera.hasPendingPlayback() ? 1 : 0;
        }
        if (camera.hasPendingPlayback()) {
            camera.stopAutoPlayback();
            return 1;
        }
        return 0;
    }
}
