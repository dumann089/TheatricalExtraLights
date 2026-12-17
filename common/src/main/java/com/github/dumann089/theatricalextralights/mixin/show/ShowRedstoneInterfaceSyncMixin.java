package com.github.dumann089.theatricalextralights.mixin.show;

import com.github.dumann089.theatricalextralights.show.ShowFixtureStateCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
        targets = "dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity",
        remap = false
)
public abstract class ShowRedstoneInterfaceSyncMixin {

    @Unique
    private int theatrical$previousOutput;

    @Inject(
            method = "write(Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At("TAIL"),
            remap = false
    )
    private void theatrical$writeOutput(CompoundTag tag, CallbackInfo ci) {
        int output = ((ShowRedstoneInterfaceAccessor) this)
                .theatrical$getRedstoneOutput();

        tag.putInt(ShowFixtureStateCodec.REDSTONE_OUTPUT, output);
    }

    @Inject(
            method = "read(Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At("TAIL"),
            remap = false
    )
    private void theatrical$readOutput(CompoundTag tag, CallbackInfo ci) {
        if (!tag.contains(ShowFixtureStateCodec.REDSTONE_OUTPUT)) return;

        int output = tag.getInt(ShowFixtureStateCodec.REDSTONE_OUTPUT);

        ((ShowRedstoneInterfaceAccessor) this)
                .theatrical$setRedstoneOutput(output);
    }

    @Inject(
            method = "consume([B)V",
            at = @At("HEAD"),
            remap = false
    )
    private void theatrical$capturePreviousOutput(byte[] data, CallbackInfo ci) {
        theatrical$previousOutput = ((ShowRedstoneInterfaceAccessor) this)
                .theatrical$getRedstoneOutput();
    }

    @Inject(
            method = "consume([B)V",
            at = @At("TAIL"),
            remap = false
    )
    private void theatrical$syncOutput(byte[] data, CallbackInfo ci) {
        int output = ((ShowRedstoneInterfaceAccessor) this)
                .theatrical$getRedstoneOutput();

        if (output == theatrical$previousOutput) return;

        BlockEntity blockEntity = (BlockEntity) (Object) this;
        Level level = blockEntity.getLevel();

        if (level == null || level.isClientSide) return;

        BlockPos pos = blockEntity.getBlockPos();
        blockEntity.setChanged();

        level.sendBlockUpdated(
                pos,
                blockEntity.getBlockState(),
                blockEntity.getBlockState(),
                Block.UPDATE_CLIENTS
        );
    }
}