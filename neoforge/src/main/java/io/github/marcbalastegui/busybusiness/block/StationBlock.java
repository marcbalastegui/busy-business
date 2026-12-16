package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import io.github.marcbalastegui.busybusiness.world.ProducerBuildings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The work block of a producer company (DESIGN.md 5), one kind for each type. Used, it says whose it is. */
public final class StationBlock extends Block {
    private final String typeId;

    /** @param typeId the producer type of the core's catalogue that works here */
    public StationBlock(String typeId, Properties properties) {
        super(properties);
        this.typeId = typeId;
    }

    /** The producer type of the core's catalogue that works here. */
    public String typeId() { return typeId; }

    @Override
    protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new StationBlock(typeId, p)); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            player.displayClientMessage(ProducerBuildings.describe(server, pos, typeId), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
