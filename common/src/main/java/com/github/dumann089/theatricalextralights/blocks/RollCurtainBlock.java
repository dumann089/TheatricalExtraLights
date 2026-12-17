package com.github.dumann089.theatricalextralights.blocks;

import com.github.dumann089.theatricalextralights.TheatricalExtraLightsScreens;
import com.github.dumann089.theatricalextralights.blockentities.BlockEntities;
import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.net.OpenExtraLightsScreenPacket;
import dev.imabad.theatrical.blocks.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class RollCurtainBlock extends ExtraLightsLightBlock {

    public RollCurtainBlock() {
        super(Properties.of()
                .requiresCorrectToolForDrops()
                .strength(3, 3)
                .noOcclusion()
                .isValidSpawn(Blocks::neverAllowSpawn)
                .mapColor(MapColor.METAL)
                .sound(SoundType.METAL)
                .pushReaction(PushReaction.DESTROY));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RollCurtainBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(HANGING,
                context.getClickedFace() == Direction.DOWN
                        || isHanging(context.getLevel(), context.getClickedPos()));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HANGING)) {
            return isHanging(level, pos);
        }
        return !level.getBlockState(pos.below()).isAir();
    }

    @Override
    public Direction getLightFacing(Direction hangDirection, Player player) {
        if (hangDirection == Direction.UP) {
            return player.getDirection();
        }
        return player.getDirection().getOpposite();
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (type != BlockEntities.ROLL_CURTAIN.get()) {
            return null;
        }
        return (lvl, pos, blockState, be) ->
                RollCurtainBlockEntity.tick(lvl, pos, blockState, (RollCurtainBlockEntity) be);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        InteractionResult result = super.use(state, level, pos, player, hand, hit);

        if (result != InteractionResult.PASS) {
            return result;
        }

        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            new OpenExtraLightsScreenPacket(pos, TheatricalExtraLightsScreens.ROLL_CURTAIN)
                    .sendTo(serverPlayer);
        }

        return InteractionResult.SUCCESS;
    }
}