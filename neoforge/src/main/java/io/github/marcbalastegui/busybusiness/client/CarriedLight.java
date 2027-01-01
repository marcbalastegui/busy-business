package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The lantern somebody carries gives light where they go: in the game only blocks do (Marc, 1 Jan). An unseen block of
 * light goes along with them in this client's world alone: the server knows nothing of it, and nothing of it is saved.
 */
public final class CarriedLight {
    private CarriedLight() {}

    private static final int EVERY = 2, FAR = 56, MOST = 12;
    /** Where there is one of ours, for whom. */
    private static final Map<Integer, BlockPos> LIT = new HashMap<>();
    private static ClientLevel where;

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != where) { // those of the other world went with it
            LIT.clear();
            where = mc.level;
        }
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.level.getGameTime() % EVERY != 0) return;
        Set<Integer> here = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (here.size() >= MOST || !(e instanceof Villager v) || v.distanceToSqr(mc.player) > FAR * FAR
                    || !v.getMainHandItem().is(Items.LANTERN) && !GestureModel.item(v).is(Items.LANTERN)) continue;
            here.add(v.getId());
            BlockPos was = LIT.get(v.getId()), at = free(mc.level, v.blockPosition().above());
            if (at == null || at.equals(was) && mc.level.getBlockState(at).is(Blocks.LIGHT)) continue;
            // First the new one, so that it does not blink.
            mc.level.setBlock(at, Blocks.LIGHT.defaultBlockState(), Block.UPDATE_CLIENTS);
            LIT.put(v.getId(), at);
            if (was != null && !was.equals(at)) out(mc.level, was);
        }
        for (int id : Set.copyOf(LIT.keySet())) if (!here.contains(id)) out(mc.level, LIT.remove(id));
    }

    /** There or just over it: only where there is nothing. */
    private static BlockPos free(ClientLevel level, BlockPos p) {
        for (BlockPos q : new BlockPos[] {p, p.above()}) {
            if (level.getBlockState(q).isAir() || LIT.containsValue(q) && level.getBlockState(q).is(Blocks.LIGHT)) return q.immutable();
        }
        return null;
    }

    private static void out(ClientLevel level, BlockPos p) {
        // Two of them may have stood in the same place.
        if (!LIT.containsValue(p) && level.getBlockState(p).is(Blocks.LIGHT)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
