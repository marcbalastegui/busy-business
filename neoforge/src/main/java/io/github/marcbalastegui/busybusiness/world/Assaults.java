package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Assaults (Marc, 17 Dec): a band of three to five pillagers with no omen and no waves. The core plans them a day
 * ahead ({@link VillageLife#planAssault}), so the good pillager warns the day before and says by which road. On the
 * day, with a player near, the band comes walking from that side and goes for the villagers; killed to the last, the
 * assault is repelled; if some are still standing after a few minutes, they leave with what they took. Unseen (the
 * village far from every player), it is settled by a coin: the golems drove them off or not.
 */
public final class Assaults {
    private Assaults() {}

    public static final String ASSAULTER = BusyBusiness.MOD_ID + ":assaulter";
    private static final int EVERY = 20;
    /** How far from the bell the band shows up. */
    private static final int DISTANCE = 48;
    /** How long they stay before leaving with the loot, in ticks: four minutes. */
    public static final int STAY = 20 * 60 * 4;
    /** How near a player must be for the band to come in sight (else it waits for them, or the day ends). */
    private static final int SIGHT = 128;
    /** How near the bell the warning is heard. */
    private static final int WARNING = 160;

    /** A band in the village now: when it came and who has fought it. Not saved: after a restart it starts over. */
    private static final class Band {
        long since;
        final Set<UUID> heroes = new HashSet<>();
    }

    private static final Map<BlockPos, Band> BANDS = new HashMap<>();

    /** Off in the game tests that do not test this, so that no band turns up in the middle of them. */
    public static boolean automatic = true;

    static void tick(ServerLevel level, ShopWorld world) {
        if (!automatic || level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.life.occupied()) continue;
            int today = ShopService.today(v);
            Random random = new Random(level.getSeed() ^ v.bell.asLong() * 31 ^ today);
            if (v.assaultPlannedOn != today) {
                v.assaultPlannedOn = today;
                v.life.planAssault(today, guarded(level, v), CreepyMan.grateful(world, v, today), random);
                world.setDirty();
            }
            Optional<VillageLife.Assault> plan = v.life.assaultPlanned();
            if (level.isLoaded(v.bell) && plan.isPresent() && plan.get().day() == today) adopt(level, v);
            Band band = BANDS.get(v.bell);
            if (band != null) {
                watch(level, world, v, band);
                continue;
            }
            if (plan.isEmpty()) continue;
            VillageLife.Assault a = plan.get();
            if (today == a.day() - 1) warn(level, v, a);
            if (today > a.day()) {
                // Nobody was there to see it: the golems drove them off, or not.
                end(level, world, v, random.nextBoolean() ? VillageLife.RaidOutcome.REPELLED : VillageLife.RaidOutcome.LOST, Set.of());
                continue;
            }
            long time = level.getDayTime() % 24000;
            if (today == a.day() && time >= 1000 && time < 12000 && level.isLoaded(v.bell)
                    && level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), SIGHT, false) != null) {
                start(level, v, a.from());
            }
        }
    }

    private static boolean guarded(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!level.isLoaded(v.bell)) return true;
        return !level.getEntitiesOfClass(IronGolem.class, new AABB(v.bell).inflate(ShopService.radius(v)),
                g -> g.isAlive() && !Firefighters.is(g)).isEmpty();
    }

    /** The good pillager, if the village has one, says the day before that his own are coming, and by which road. */
    private static void warn(ServerLevel level, ShopWorld.VillageEntry v, VillageLife.Assault a) {
        if (v.assaultWarned == a.day() || !level.isLoaded(v.bell)) return;
        var him = Guardians.pillagerOf(level, v);
        if (him.isEmpty()) return;
        Component says = Component.translatable("busybusiness.errand.says", him.get().getCustomName(),
                Component.translatable("busybusiness.good_pillager.assault", Component.translatable("busybusiness.direction." + a.from())));
        boolean heard = false;
        for (ServerPlayer p : level.players()) {
            if (!p.blockPosition().closerThan(v.bell, WARNING)) continue;
            p.sendSystemMessage(says);
            heard = true;
        }
        if (heard) v.assaultWarned = a.day();
    }

    /** The band comes in sight, walking to the bell from its side. Public for the debug command and the tests. */
    public static List<AbstractIllager> start(ServerLevel level, ShopWorld.VillageEntry v, int from) {
        Random random = new Random(v.bell.asLong() ^ level.getGameTime());
        int dx = from == 1 ? 1 : from == 3 ? -1 : 0, dz = from == 0 ? -1 : from == 2 ? 1 : 0;
        int n = 3 + random.nextInt(3);
        // On the ground, and with a way to the square: one that turned up on the roof of the temple stayed there, and the golems and
        // the creepy man under it (Marc, 1 Jan).
        var way = new net.minecraft.world.phys.Vec3(dx, 0, dz);
        BlockPos square = Muleteers.ground(level, v.bell, way, 6), road = square == null ? null : Muleteers.start(level, v.bell, way, DISTANCE, square);
        for (int i = 0; i < n; i++) {
            PatrollingMonster p = (i == 4 ? EntityType.VINDICATOR : EntityType.PILLAGER).create(level);
            if (p == null) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    v.bell.offset(dx * DISTANCE + (dz != 0 ? i * 2 - n : random.nextInt(3)),
                            0, dz * DISTANCE + (dx != 0 ? i * 2 - n : random.nextInt(3))));
            if (road != null && !road.equals(square)) {
                BlockPos by = road;
                for (int tries = 0; tries < 8; tries++) {
                    BlockPos q = CustomerVisits.standable(level, road.offset(random.nextInt(7) - 3, 0, random.nextInt(7) - 3));
                    if (q == null || !level.getFluidState(q).isEmpty() || !level.canSeeSky(q)) continue;
                    by = q;
                    break;
                }
                at = by;
            }
            p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(p.getType() == EntityType.VINDICATOR ? Items.IRON_AXE : Items.CROSSBOW));
            if (i == 0) {
                p.setPatrolLeader(true);
                p.setItemSlot(EquipmentSlot.HEAD, Raid.getLeaderBannerInstance(level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN)));
                p.setDropChance(EquipmentSlot.HEAD, 0f);
            }
            p.setPatrolTarget(v.bell);
            p.setPersistenceRequired();
            p.getPersistentData().putLong(ASSAULTER, v.bell.asLong());
            level.addFreshEntity(p);
        }
        Band band = new Band();
        band.since = level.getGameTime();
        BANDS.put(v.bell, band);
        level.playSound(null, v.bell, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 3f, 1.2f);
        Component shout = Component.translatable("busybusiness.assault.coming", Component.translatable("busybusiness.direction." + from));
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, SIGHT)) p.displayClientMessage(shout, true);
        }
        return band(level, v);
    }

    /** The band of this village standing now. */
    public static List<AbstractIllager> band(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(AbstractIllager.class, new AABB(v.bell).inflate(ShopService.radius(v) + DISTANCE + 32),
                g -> g.isAlive() && g.getPersistentData().contains(ASSAULTER) && g.getPersistentData().getLong(ASSAULTER) == v.bell.asLong());
    }

    private static void watch(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Band b) {
        if (!level.isLoaded(v.bell)) return;
        List<AbstractIllager> standing = band(level, v);
        if (standing.isEmpty()) {
            end(level, world, v, VillageLife.RaidOutcome.REPELLED, b.heroes);
            return;
        }
        if (level.getGameTime() - b.since > STAY) {
            standing.forEach(net.minecraft.world.entity.Entity::discard);
            end(level, world, v, VillageLife.RaidOutcome.LOST, Set.of());
            return;
        }
        for (AbstractIllager g : standing) {
            if (g.getTarget() == null && g.getNavigation().isDone() && !g.blockPosition().closerThan(v.bell, 8)) {
                g.getNavigation().moveTo(v.bell.getX() + 0.5, v.bell.getY(), v.bell.getZ() + 0.5, 0.8);
            }
        }
    }

    /** The assault is over: the village pays for it. Public for the tests. */
    public static VillageLife.RaidResult end(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v,
                                             VillageLife.RaidOutcome outcome, Set<UUID> heroes) {
        BANDS.remove(v.bell);
        VillageLife.RaidResult r = v.life.assault(ShopService.today(v), outcome, heroes);
        if (level.isLoaded(v.bell)) {
            level.playSound(null, v.bell, outcome == VillageLife.RaidOutcome.REPELLED ? SoundEvents.BELL_BLOCK : SoundEvents.PILLAGER_CELEBRATE,
                    SoundSource.NEUTRAL, 2f, 1f);
        }
        world.setDirty();
        return r;
    }

    /** Whoever kills one of the band fights for the village. */
    public static void onDeath(LivingDeathEvent event) {
        if (!event.getEntity().getPersistentData().contains(ASSAULTER)
                || !(event.getSource().getEntity() instanceof ServerPlayer killer)) return;
        Band b = BANDS.get(BlockPos.of(event.getEntity().getPersistentData().getLong(ASSAULTER)));
        if (b != null) b.heroes.add(killer.getUUID());
    }

    /** After a restart, a band still standing in a village is watched again. */
    static void adopt(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!BANDS.containsKey(v.bell) && !band(level, v).isEmpty()) {
            Band b = new Band();
            b.since = level.getGameTime();
            BANDS.put(v.bell, b);
        }
    }
}
