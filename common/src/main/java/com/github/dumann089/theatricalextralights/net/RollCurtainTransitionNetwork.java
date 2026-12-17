
package com.github.dumann089.theatricalextralights.net;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.util.TheatricalNetworkAccess;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class RollCurtainTransitionNetwork {
    private static final ResourceLocation SET_MODE =
            new ResourceLocation(
                    "theatricalextralights",
                    "roll_curtain_set_transition_mode"
            );

    private static boolean registered;

    private RollCurtainTransitionNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;

        NetworkManager.registerReceiver(
                NetworkManager.Side.C2S,
                SET_MODE,
                (buf, context) -> {
                    BlockPos pos = buf.readBlockPos();
                    int modeId = buf.readVarInt();

                    context.queue(() -> {
                        if (!(context.getPlayer() instanceof ServerPlayer player)) {
                            return;
                        }

                        if (player.isSpectator()
                                || player.distanceToSqr(
                                pos.getX() + 0.5,
                                pos.getY() + 0.5,
                                pos.getZ() + 0.5
                        ) > 64.0) {
                            return;
                        }

                        BlockEntity blockEntity = player.level().getBlockEntity(pos);

                        if (!(blockEntity instanceof RollCurtainBlockEntity curtain)) {
                            return;
                        }

                        if (!TheatricalNetworkAccess.canPlayerConfigure(
                                player,
                                player.level(),
                                curtain.getNetworkId()
                        )) {
                            return;
                        }

                        RollCurtainBlockEntity.TransitionMode[] modes =
                                RollCurtainBlockEntity.TransitionMode.values();

                        if (modeId < 0 || modeId >= modes.length) {
                            return;
                        }

                        curtain.setTransitionMode(modes[modeId]);
                    });
                }
        );
    }

    public static void sendMode(
            BlockPos pos,
            RollCurtainBlockEntity.TransitionMode mode
    ) {
        if (mode == null) {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBlockPos(pos);
        buf.writeVarInt(mode.ordinal());

        NetworkManager.sendToServer(SET_MODE, buf);
    }
}
