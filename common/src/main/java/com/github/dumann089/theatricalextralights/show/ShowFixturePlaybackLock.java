package com.github.dumann089.theatricalextralights.show;

import com.github.dumann089.theatricalextralights.mixin.show.ShowRedstoneInterfaceAccessor;
import dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ShowFixturePlaybackLock {
    private record Key(ResourceKey<Level> dimension, BlockPos pos) {
        private Key {
            pos = pos.immutable();
        }
    }

    private record State(UUID owner, CompoundTag tag) {
        private State {
            tag = tag.copy();
        }
    }

    private static final Map<Key, State> LOCKS = new ConcurrentHashMap<>();

    private ShowFixturePlaybackLock() {
    }

    public static void apply(BlockEntity fixture, CompoundTag state, UUID owner) {
        Level level = fixture.getLevel();

        if (level == null || level.isClientSide || state == null || owner == null) {
            return;
        }

        Key key = new Key(level.dimension(), fixture.getBlockPos());
        LOCKS.put(key, new State(owner, state));
        applyState(fixture, state);
    }

    public static boolean restore(BlockEntity fixture) {
        Level level = fixture.getLevel();

        if (level == null || level.isClientSide) {
            return false;
        }

        State state = LOCKS.get(new Key(level.dimension(), fixture.getBlockPos()));

        if (state == null) return false;

        applyState(fixture, state.tag());
        return true;
    }

    private static void applyState(BlockEntity fixture, CompoundTag state) {
        fixture.load(state.copy());
        fixture.setChanged();

        if (fixture instanceof RedstoneInterfaceBlockEntity) {
            ((ShowRedstoneInterfaceAccessor) fixture)
                    .theatrical$setRedstoneOutput(
                            state.getInt(ShowFixtureStateCodec.REDSTONE_OUTPUT)
                    );

            Level level = fixture.getLevel();

            if (level != null && !level.isClientSide) {
                level.updateNeighborsAt(
                        fixture.getBlockPos(),
                        fixture.getBlockState().getBlock()
                );
            }
        }
    }

    public static boolean isLocked(Level level, BlockPos pos) {
        return level != null && LOCKS.containsKey(new Key(level.dimension(), pos));
    }

    public static boolean isLocked(BlockEntity fixture) {
        return fixture != null && isLocked(fixture.getLevel(), fixture.getBlockPos());
    }

    public static void release(UUID owner) {
        if (owner == null) return;

        LOCKS.entrySet().removeIf(
                entry -> entry.getValue().owner().equals(owner)
        );
    }

    public static void release(Level level, BlockPos pos) {
        if (level == null || pos == null) return;
        LOCKS.remove(new Key(level.dimension(), pos));
    }

    public static void clear() {
        LOCKS.clear();
    }
}