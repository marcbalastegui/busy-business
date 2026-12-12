package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The agency desk. The agency itself is the clerk who works at it: the desk only points the player to them. */
public final class AgencyDeskBlock extends Block {
    public static final MapCodec<AgencyDeskBlock> CODEC = simpleCodec(AgencyDeskBlock::new);

    public AgencyDeskBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide) player.displayClientMessage(Component.translatable("busybusiness.desk.talk"), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
