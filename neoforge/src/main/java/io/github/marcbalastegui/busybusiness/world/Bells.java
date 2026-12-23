package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * One village, one bell. Minecraft puts several bells in some villages, and each one was taken for a village of its
 * own: the same people lived in both, with a name in each (Marc, 18 Dec: the mayor changed name), and there were two
 * town halls. Bells this near are one village, the one known first. Worlds that already have two are put right.
 */
public final class Bells {
    private Bells() {}

    /** Minecraft leaves 128 blocks at least between two villages: bells nearer than this are of the same one. */
    static final int SAME_VILLAGE = 96;
    private static final int EVERY = 100;
    /** Off in the game tests, whose villages are side by side. */
    public static boolean enabled = true;

    /** The bell that stands for the village this bell is in: another one, if a village is already known so near. */
    static BlockPos of(ShopWorld world, BlockPos bell) {
        if (world.villages.containsKey(bell)) return bell;
        // A village laid out in blocks says which of its bells is the one of the square.
        Optional<BlockPos> planned = world.plannedBell(bell);
        if (planned.isPresent()) return planned.get();
        if (!enabled) return bell;
        return world.villages.keySet().stream().filter(b -> b.closerThan(bell, SAME_VILLAGE))
                .min(Comparator.comparingDouble(b -> b.distSqr(bell))).orElse(bell);
    }

    /** Whether there are more bells in the village of this one. */
    static boolean several(ServerLevel level, BlockPos bell) {
        return enabled && level.getPoiManager().getCountInRange(h -> h.is(PoiTypes.MEETING), bell, SAME_VILLAGE,
                PoiManager.Occupancy.ANY) > 1;
    }

    static void tick(ServerLevel level, ShopWorld world) {
        if (!enabled || level.getGameTime() % EVERY != 0) return;
        List<ShopWorld.VillageEntry> all = List.copyOf(world.villages.values());
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                ShopWorld.VillageEntry a = all.get(i), b = all.get(j);
                if (!a.bell.closerThan(b.bell, SAME_VILLAGE) || a.life == null || b.life == null
                        || !Neighbours.inView(level, a.bell, 48) || !Neighbours.inView(level, b.bell, 48)) continue;
                // With companies in both there are two banks and two books: better two villages than losing one.
                if (companies(a) > 0 && companies(b) > 0) continue;
                boolean first = worth(a) >= worth(b);
                join(level, world, first ? a : b, first ? b : a);
                return; // the rest, next time
            }
        }
    }

    private static int companies(ShopWorld.VillageEntry v) { return v.agency == null ? 0 : v.agency.companies().size(); }

    /** Which of the two stays: where the player has a company, then one with a hall, then where they are best known. */
    private static double worth(ShopWorld.VillageEntry v) {
        double fame = v.life.standing().players().stream().mapToDouble(p -> v.life.standing().fame(p)).max().orElse(0);
        return companies(v) * 1e6 + (v.town.hasHall() ? 1e4 : 0) + Math.max(0, fame) * 100 + v.life.people().size();
    }

    /** Everything of {@code gone} goes to {@code stays}. Public for the game tests. */
    public static void join(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry stays, ShopWorld.VillageEntry gone) {
        String name = Regions.name(gone);
        gone.moves.keySet().forEach(stays.moves::remove);
        stays.life.join(gone.life);
        world.region.adopt(Regions.id(gone), Regions.id(stays));
        world.villages.remove(gone.bell);
        world.shops.values().stream().filter(s -> gone.bell.equals(s.bell)).forEach(s -> s.bell = null);
        world.crimes.values().stream().filter(r -> gone.bell.equals(r.bell)).forEach(r -> r.bell = stays.bell);
        // One commander, one beerman, one priest...: those of the bell that goes, go.
        AABB around = new AABB(gone.bell).inflate(ShopService.radius(gone) + 32);
        long key = gone.bell.asLong();
        for (Mob m : level.getEntitiesOfClass(Mob.class, around)) {
            var data = m.getPersistentData();
            if (data.getAllKeys().stream().anyMatch(k -> k.startsWith(BusyBusiness.MOD_ID) && data.contains(k, Tag.TAG_LONG)
                    && data.getLong(k) == key)) m.discard();
        }
        // And one mayor: the one of the other hall goes back to being a neighbour.
        Optional<BlockPos> desk = Town.desk(gone);
        if (desk.isPresent() && stays.town.hasHall() && level.isLoaded(desk.get())) {
            for (Villager mc : level.getEntitiesOfClass(Villager.class, around, TownHallService::isMayor)) {
                if (mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(g -> g.pos().equals(desk.get())).isEmpty()) continue;
                mc.releasePoi(MemoryModuleType.JOB_SITE);
                mc.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
                mc.setVillagerXp(0);
                mc.setVillagerData(mc.getVillagerData().setProfession(VillagerProfession.NONE));
                mc.refreshBrain(level);
            }
            if (level.getBlockState(desk.get()).is(ModContent.TOWN_HALL_DESK.get())) {
                level.setBlock(desk.get(), Blocks.BOOKSHELF.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        ShopService.countVillagers(level, stays);
        Neighbours.refresh(level, stays);
        world.setDirty();
        Component told = Component.translatable("busybusiness.village.joined", name, Regions.name(stays));
        level.players().stream().filter(p -> p.blockPosition().closerThan(stays.bell, 160)).forEach(p -> p.sendSystemMessage(told));
    }
}
