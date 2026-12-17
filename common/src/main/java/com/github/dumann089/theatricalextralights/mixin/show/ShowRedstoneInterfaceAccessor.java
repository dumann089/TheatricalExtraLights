package com.github.dumann089.theatricalextralights.mixin.show;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(
        targets = "dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity",
        remap = false
)
public interface ShowRedstoneInterfaceAccessor {

    @Accessor(value = "redstoneOutput", remap = false)
    int theatrical$getRedstoneOutput();

    @Accessor(value = "redstoneOutput", remap = false)
    void theatrical$setRedstoneOutput(int value);
}