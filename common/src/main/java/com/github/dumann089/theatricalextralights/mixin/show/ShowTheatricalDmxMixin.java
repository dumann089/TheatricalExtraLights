package com.github.dumann089.theatricalextralights.mixin.show;

import com.github.dumann089.theatricalextralights.show.ShowFixturePlaybackLock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
        targets = {
                "dev.imabad.theatrical.blockentities.light.MovingLightBlockEntity",
                "dev.imabad.theatrical.blockentities.light.MovingWashBlockEntity",
                "dev.imabad.theatrical.blockentities.light.FresnelBlockEntity",
                "dev.imabad.theatrical.blockentities.light.LEDPanelBlockEntity",
                "dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity"
        },
        remap = false
)
public abstract class ShowTheatricalDmxMixin {

    @Inject(
            method = "consume([B)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void theatrical$lockShow(byte[] dmxValues, CallbackInfo ci) {
        BlockEntity blockEntity = (BlockEntity) (Object) this;

        if (ShowFixturePlaybackLock.isLocked(blockEntity)) {
            ci.cancel();
        }
    }
}