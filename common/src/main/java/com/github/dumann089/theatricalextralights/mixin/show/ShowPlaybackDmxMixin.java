package com.github.dumann089.theatricalextralights.mixin.show;

import com.github.dumann089.theatricalextralights.show.ShowFixturePlaybackLock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
        targets = "com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity",
        remap = false
)
public abstract class ShowPlaybackDmxMixin {

    @Inject(
            method = "finishDmxUpdate(ZZ)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void theatrical$protectShowPlayback(
            boolean valuesChanged,
            boolean prevAdvanced,
            CallbackInfo ci
    ) {
        BlockEntity blockEntity = (BlockEntity) (Object) this;

        if (ShowFixturePlaybackLock.restore(blockEntity)) {
            ci.cancel();
        }
    }
}