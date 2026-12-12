package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The counter, the till and the price board. They keep nothing themselves: the shop lives in the world's saved
 * data ({@link io.github.marcbalastegui.busybusiness.world.ShopWorld}), found by the counter's position.
 */
public final class ShopPartBlock extends Block {
    public enum Part { COUNTER, TILL, BOARD }

    private final Part part;

    public ShopPartBlock(Part part, Properties properties) {
        super(properties);
        this.part = part;
    }

    public Part part() { return part; }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new ShopPartBlock(part, p));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (part == Part.COUNTER && level instanceof ServerLevel server && placer instanceof ServerPlayer player) {
            ShopService.counterPlaced(server, pos, player, stack);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (part == Part.COUNTER && !state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            ShopService.counterRemoved(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer serverPlayer) {
            switch (part) {
                case COUNTER -> ShopService.openCounter(server, pos, serverPlayer);
                case TILL -> ShopService.openTill(server, pos, serverPlayer);
                case BOARD -> ShopService.openBoard(server, pos, serverPlayer);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
