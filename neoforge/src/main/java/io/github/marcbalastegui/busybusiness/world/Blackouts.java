package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.portal.DimensionTransition;

/** Whoever passes out wakes up by their own bed, with all they carried: somebody took them there (Marc, 28 Dec). */
public final class Blackouts {
    private Blackouts() {}

    /** Whether there is a bed to take them to. Never out of the cells, nor from under a golem that is coming for them. */
    public static boolean hasBed(ServerPlayer player) {
        if (Crimes.isJailed(player.serverLevel(), player) || Crimes.wantedBy(player.serverLevel(), player).isPresent() || player.getRespawnPosition() == null) return false;
        ServerLevel there = player.server.getLevel(player.getRespawnDimension());
        return there != null && there.getBlockState(player.getRespawnPosition()).getBlock() instanceof BedBlock && !bed(player).missingRespawnBlock();
    }

    private static DimensionTransition bed(ServerPlayer player) { return player.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING); }

    /** Takes them there, without a word. False, and they stay where they are, without a bed. */
    static boolean carryToBed(ServerPlayer player) {
        if (!hasBed(player)) return false;
        player.stopRiding();
        player.resetFallDistance();
        player.changeDimension(bed(player));
        return true;
    }

    /** Takes them there and tells them so. False, and they stay where they are, without a bed. */
    public static boolean wakeByBed(ServerPlayer player, Component why) {
        if (!carryToBed(player)) return false;
        player.sendSystemMessage(why);
        return true;
    }
}
