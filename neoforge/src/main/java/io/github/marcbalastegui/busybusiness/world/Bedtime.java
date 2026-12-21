package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The children sleep with their parents (Marc, 21 Dec): at night they go to the bed of one of them and lie down beside
 * them, and they get up when their parent does. They keep no bed of their own, so there is one more for a grown-up.
 */
public final class Bedtime {
    private Bedtime() {}

    /** On a child lying in their parent's bed: Minecraft's own mind is off meanwhile, or it would get them up. */
    private static final String TAG = "busybusiness:with_parents";
    private static final int EVENING = 12000, MORNING = 23900;
    /** This near the bed they climb in; after this many seconds with their parent asleep, they are put there. */
    private static final double NEAR = 2.5;
    private static final int LATE = 45;

    /** Who is lying down, and the parent beside them; and how long the others have been on their way. Not saved. */
    private static final Map<UUID, UUID> ASLEEP = new HashMap<>();
    private static final Map<UUID, Integer> WAITED = new HashMap<>();

    /** Each second. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (Map.Entry<UUID, UUID> e : List.copyOf(ASLEEP.entrySet())) {
            if (!(level.getEntity(e.getKey()) instanceof Villager child)) {
                boolean elsewhere = false; // in another world, that one looks after them
                for (ServerLevel other : level.getServer().getAllLevels()) elsewhere |= other.getEntity(e.getKey()) != null;
                if (!elsewhere) ASLEEP.remove(e.getKey());
                continue;
            }
            BlockPos bed = child.getSleepingPos().orElse(null);
            boolean stays = bed != null && child.isBaby() && !Lives.walking(child.getUUID())
                    && level.getEntity(e.getValue()) instanceof Villager parent && parent.isAlive()
                    && parent.getSleepingPos().filter(bed::equals).isPresent();
            if (!stays) getUp(level, child, e.getValue());
        }
        long time = level.getDayTime() % 24000L;
        if (time < EVENING || time >= MORNING) {
            WAITED.clear();
            return;
        }
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.life.children() == 0 || !level.isLoaded(v.bell) || Feasts.isOn(level, v)) continue;
            for (Person p : v.life.people()) {
                if (p.isChild() && !ASLEEP.containsKey(p.id()) && !v.moves.containsKey(p.id())
                        && level.getEntity(p.id()) instanceof Villager child && child.isAlive() && child.isBaby()
                        && !child.isPassenger() && !Contraband.isAsleep(child) && !Lives.walking(p.id())) toBed(level, p, child);
            }
        }
    }

    private static void toBed(ServerLevel level, Person p, Villager child) {
        Villager parent = null;
        BlockPos bed = null;
        for (UUID id : new UUID[]{p.parentA(), p.parentB()}) {
            if (id == null || !(level.getEntity(id) instanceof Villager x) || !x.isAlive() || Contraband.isAsleep(x)) continue;
            BlockPos at = bedOf(level, x);
            if (at == null || parent != null && (!x.isSleeping() || parent.isSleeping())) continue; // the one already in bed
            parent = x;
            bed = at;
        }
        if (bed == null) return; // neither has a bed: each where they can
        if (child.getBrain().hasMemoryValue(MemoryModuleType.HOME)) Lives.forget(child, MemoryModuleType.HOME);
        boolean abed = parent.getSleepingPos().filter(bed::equals).isPresent();
        int waited = abed ? WAITED.merge(p.id(), 1, Integer::sum) : 0;
        if (abed && (child.position().closerThan(bed.getCenter(), NEAR) || waited > LATE)) {
            WAITED.remove(p.id());
            child.getNavigation().stop();
            child.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            child.startSleeping(bed);
            child.setNoAi(true);
            child.getPersistentData().putBoolean(TAG, true);
            ASLEEP.put(p.id(), parent.getUUID());
            return;
        }
        if (child.isSleeping()) child.stopSleeping(); // in a bed that is not theirs
        if (!child.position().closerThan(bed.getCenter(), NEAR)) {
            child.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(bed, 0.6f, 1));
        }
    }

    /** The bed this grown-up sleeps in, or goes to at night. */
    private static BlockPos bedOf(ServerLevel level, Villager x) {
        BlockPos at = x.getSleepingPos().or(() -> x.getBrain().getMemory(MemoryModuleType.HOME)
                .filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos)).orElse(null);
        return at != null && level.isLoaded(at) && level.getBlockState(at).getBlock() instanceof BedBlock ? at : null;
    }

    private static void getUp(ServerLevel level, Villager child, UUID parent) {
        BlockPos bed = child.getSleepingPos().orElse(null);
        free(child);
        ASLEEP.remove(child.getUUID());
        if (bed == null) return;
        child.stopSleeping();
        // Whoever still lies there keeps the bed taken.
        if (level.getEntity(parent) instanceof Villager x && x.getSleepingPos().filter(bed::equals).isPresent()) {
            BlockState s = level.getBlockState(bed);
            if (s.getBlock() instanceof BedBlock) level.setBlock(bed, s.setValue(BedBlock.OCCUPIED, true), 3);
        }
    }

    private static void free(Villager child) {
        child.setNoAi(false);
        child.getPersistentData().remove(TAG);
    }

    /** Saved while asleep: with a mind of their own again when the world comes back. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof Villager mc
                && mc.getPersistentData().getBoolean(TAG)) {
            free(mc);
            mc.setPose(net.minecraft.world.entity.Pose.STANDING);
            mc.clearSleepingPos();
        }
    }
}
