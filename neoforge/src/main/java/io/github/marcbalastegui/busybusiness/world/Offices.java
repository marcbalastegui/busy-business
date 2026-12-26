package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.phys.AABB;

import java.util.Optional;

/**
 * The offices the game cannot go without (Marc's test, 18 Dec: the clerk was killed and there was nobody to register a
 * company with). At dawn, a desk without its clerk or its banker gets a new one, come from elsewhere; and a town hall
 * without a mayor, its mayor. A day without the office is the price of not looking after them.
 */
public final class Offices {
    private Offices() {}

    /** Somebody may be missing: it is seen to as soon as the village can be. Public for the game tests. */
    public static void expect(ShopWorld.VillageEntry v) { v.officesDue = true; }

    /**
     * Whoever is missing comes once enough of the village is there to know it. Whoever arrives at a new one only has the
     * near side of it yet, and it was left without a clerk nor a banker until the next day (Marc, 26 Dec).
     */
    public static void tend(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!v.officesDue || !canSee(level, v)) return;
        v.officesDue = false;
        fill(level, v);
    }

    /** Enough of the village: they are in the town hall all day, and if not, not far from it. */
    private static boolean canSee(ServerLevel level, ShopWorld.VillageEntry v) {
        return v.life != null && !v.life.occupied() && Neighbours.inView(level, v.bell, Math.min(IN_SIGHT, ShopService.radius(v)))
                && (!v.town.hasHall() || Neighbours.inView(level, v.town.hall.origin(), 24));
    }

    private static final int IN_SIGHT = 64;

    /** Returns how many came. Public for the game tests. */
    public static int fill(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!canSee(level, v)) return 0;
        int came = 0;
        if (fill(level, v, ModContent.CLERK.get(), ModContent.AGENCY_DESK_POI.getKey(), "clerk")) came++;
        if (fill(level, v, ModContent.BANKER.get(), ModContent.BANK_DESK_POI.getKey(), "banker")) came++;
        if (v.town.hasHall() && v.town.mayorMoved && !isThere(level, v, ModContent.MAYOR.get())) {
            // As when the hall was built: Town brings one to the desk, and gives them the bed.
            v.town.mayorMoved = false;
            v.town.mayorHomed = false;
            Town.settle(level, v);
            came++;
        }
        if (came > 0) ShopWorld.get(level).setDirty();
        return came;
    }

    private static boolean isThere(ServerLevel level, ShopWorld.VillageEntry v, VillagerProfession trade) {
        return !level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v)),
                mc -> mc.isAlive() && !mc.isBaby() && mc.getVillagerData().getProfession() == trade).isEmpty();
    }

    private static boolean fill(ServerLevel level, ShopWorld.VillageEntry v, VillagerProfession trade,
                                ResourceKey<PoiType> desk, String name) {
        if (isThere(level, v, trade)) return false;
        var poi = level.getPoiManager();
        // A desk nobody works at may still be spoken for: by somebody without a trade who was going to take it and
        // never did (a baby, in Minecraft). With nobody in the trade, it is free for the one who comes.
        Optional<BlockPos> free = poi.findClosest(h -> h.is(desk), v.bell, ShopService.radius(v), PoiManager.Occupancy.ANY);
        if (free.isEmpty()) return false;
        if (poi.getFreeTickets(free.get()) == 0) poi.release(free.get());
        BlockPos at = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos s = CustomerVisits.standable(level, free.get().relative(d));
            if (s != null) at = s;
        }
        if (at == null) at = free.get().above();
        Villager mc = EntityType.VILLAGER.create(level);
        if (mc == null) return false;
        mc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        mc.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, new AgeableMob.AgeableMobGroupData(false));
        mc.setVillagerData(mc.getVillagerData().setType(VillagerType.byBiome(level.getBiome(at))).setProfession(trade).setLevel(1));
        mc.setVillagerXp(1); // keeps the trade even if the desk were lost
        if (!level.addFreshEntity(mc)) return false;
        poi.take(h -> h.is(desk), (h, p) -> p.equals(free.get()), free.get(), 1);
        mc.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), free.get()));
        mc.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        Component told = Component.translatable("busybusiness.office.new." + name);
        level.players().stream().filter(p -> p.blockPosition().closerThan(v.bell, 96)).forEach(p -> p.sendSystemMessage(told));
        return true;
    }
}
