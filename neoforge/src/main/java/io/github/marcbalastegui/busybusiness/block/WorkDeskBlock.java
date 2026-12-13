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

/**
 * A workstation of the mod's trades (the agency desk, the bank desk). The service is the villager who works at it:
 * the desk only points the player to them.
 */
public final class WorkDeskBlock extends Block {
    private final String talkKey;

    /** @param talkKey what the desk says when used (who to talk to) */
    public WorkDeskBlock(String talkKey, Properties properties) {
        super(properties);
        this.talkKey = talkKey;
    }

    @Override
    protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new WorkDeskBlock(talkKey, p)); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide) player.displayClientMessage(Component.translatable(talkKey), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
