package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Pillager raids and what they leave behind (DESIGN.md 6, "Entre aldeas", point 7). Minecraft runs the raid; when it is
 * over, the village pays for it in the core ({@link VillageLife#raid}): repelled, a little taken and some days of fear,
 * and fame for whoever killed raiders; lost, much taken, a house set on fire and, after a big raid with people left,
 * the pillagers keep the village: they stand guard around the bell, and nobody trades or votes there until the player
 * kills them all.
 */
public final class Pillagers {
    private Pillagers() {}

    public static final String OCCUPIER = BusyBusiness.MOD_ID + ":occupier";
    /** From this raid omen on (Bad Omen III, or an ominous bottle as strong), a raid is big. */
    public static final int BIG_OMEN = 3;
    private static final int EVERY = 20;
    /** Seconds a house burns before the fire is put out. */
    private static final int BURNING_TICKS = 20 * 15;

    /** A raid under way at a village: who has fought for it, and how big it is. */
    private static final class Tracked {
        final ServerLevel level;
        final BlockPos bell;
        final boolean big;
        final Set<UUID> heroes = new HashSet<>();
        int groupsSpawned;

        Tracked(ServerLevel level, BlockPos bell, boolean big) {
            this.level = level;
            this.bell = bell;
            this.big = big;
        }
    }

    private static final Map<Integer, Tracked> RAIDS = new HashMap<>();
    /** Fires to put out, by the game tick they go out at. */
    private static final List<Map.Entry<Long, List<BlockPos>>> FIRES = new ArrayList<>();

    // ---------------------------------------------------------------- every second

    static void tick(ServerLevel level, ShopWorld world) {
        putOut(level);
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            Raid raid = level.getRaidAt(v.bell);
            // Not one already over: Minecraft keeps it for half a minute of celebration, and it was counted again each
            // second (Marc's test, 21 Dec: thirty raids in the chronicle for one).
            if (raid != null && raid.isStarted() && !raid.isOver() && !RAIDS.containsKey(raid.getId())) {
                RAIDS.put(raid.getId(), new Tracked(level, v.bell, raid.getRaidOmenLevel() >= BIG_OMEN));
            }
            if (v.life.occupied() && level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), 48, false) != null
                    && guards(level, v).isEmpty()) {
                // The guards are gone without anybody killing them (peaceful, or a command): the village is free.
                free(level, world, v, null);
            }
        }
        for (var it = RAIDS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Tracked t = e.getValue();
            if (t.level != level) continue; // each world has its own raids
            Raid raid = level.getRaids().get(e.getKey());
            if (raid != null && !raid.isOver() && !raid.isStopped()) {
                t.groupsSpawned = raid.getGroupsSpawned();
                continue;
            }
            it.remove();
            VillageLife.RaidOutcome outcome;
            if (raid != null && raid.isVictory()) outcome = VillageLife.RaidOutcome.REPELLED;
            else if (raid != null && raid.isLoss() || t.groupsSpawned > 0) outcome = VillageLife.RaidOutcome.LOST;
            else continue; // stopped before it began
            ShopWorld.VillageEntry v = world.villages.get(t.bell);
            if (v != null && v.life != null) after(level, world, v, outcome, t.big, t.heroes);
        }
    }

    /** Whoever kills a raider fights for the village; whoever kills the last guard frees it. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        if (event.getEntity() instanceof Raider r && killer != null) {
            // By now Minecraft has already taken them out of their raid: it is the one going on there.
            Raid raid = r.getCurrentRaid() != null ? r.getCurrentRaid() : level.getRaidAt(r.blockPosition());
            Tracked t = raid == null ? null : RAIDS.get(raid.getId());
            if (t != null && t.level == level) t.heroes.add(killer.getUUID());
        }
        if (event.getEntity().getPersistentData().contains(OCCUPIER)) {
            BlockPos bell = BlockPos.of(event.getEntity().getPersistentData().getLong(OCCUPIER));
            ShopWorld world = ShopWorld.get(level);
            ShopWorld.VillageEntry v = world.villages.get(bell);
            if (v == null || v.life == null || !v.life.occupied()) return;
            if (guards(level, v).stream().allMatch(g -> g == event.getEntity())) free(level, world, v, killer);
        }
    }

    // ---------------------------------------------------------------- after the raid

    /**
     * The raid is over: the village pays for it. Public for the debug command, to see it without a raid.
     *
     * @return what the core says it did
     */
    public static VillageLife.RaidResult after(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v,
                                               VillageLife.RaidOutcome outcome, boolean big, Set<UUID> heroes) {
        int today = ShopService.today(v);
        VillageLife.RaidResult r = v.life.raid(today, outcome, big, heroes);
        if (outcome == VillageLife.RaidOutcome.LOST) {
            burn(level, v);
            if (r.occupied()) occupy(level, v, big);
            else Lives.record(v, r.events(), today);
        }
        world.setDirty();
        return r;
    }

    /** One house set on fire: a few of its burning blocks near a bed, put out after a while. */
    private static void burn(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BlockPos> beds = level.getPoiManager().findAll(h -> h.is(PoiTypes.HOME), p -> true, v.bell,
                ShopService.radius(v), PoiManager.Occupancy.ANY).toList();
        if (beds.isEmpty()) return;
        Random random = new Random(level.getSeed() ^ v.bell.asLong() ^ level.getGameTime());
        BlockPos bed = beds.get(random.nextInt(beds.size()));
        List<BlockPos> lit = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-3, 0, -3), bed.offset(3, 5, 3))) {
            if (lit.size() >= 6) break;
            BlockPos above = p.above();
            if (!level.getBlockState(p).isFlammable(level, p, net.minecraft.core.Direction.UP)
                    || !level.getBlockState(above).isAir() || random.nextInt(3) != 0) continue;
            level.setBlockAndUpdate(above, BaseFireBlock.getState(level, above));
            lit.add(above.immutable());
        }
        if (!lit.isEmpty()) {
            FIRES.add(Map.entry(level.getGameTime() + BURNING_TICKS, List.of(bed.immutable())));
            level.playSound(null, bed, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1f, 0.8f);
        }
    }

    /** The fires burnt long enough: what is still burning around the house goes out. */
    private static void putOut(ServerLevel level) {
        for (var it = FIRES.iterator(); it.hasNext(); ) {
            var f = it.next();
            if (level.getGameTime() < f.getKey()) continue;
            it.remove();
            for (BlockPos bed : f.getValue()) {
                for (BlockPos p : BlockPos.betweenClosed(bed.offset(-10, -3, -10), bed.offset(10, 10, 10))) {
                    if (level.getBlockState(p).is(Blocks.FIRE)) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    // ---------------------------------------------------------------- the occupied village

    /** How far from the bell the guards go. */
    private static final int GUARD_ROUND = 12;
    private static final double GUARD_HEALTH = 36;
    /** Whether this is one of those who hold a village. */
    static boolean holds(net.minecraft.world.entity.Entity x) { return x.getPersistentData().contains(OCCUPIER); }

    /** Four more than before (Marc, 21 Dec: three to five more). */
    public static final int BIG_GUARD = 14, SMALL_GUARD = 10;

    /**
     * The pillagers stay: guards around the bell, the captain with the banner. They keep to the square and fight
     * golems and players (Marc's test, 17 Dec: standing still, one golem killed them all), not the villagers left.
     */
    private static void occupy(ServerLevel level, ShopWorld.VillageEntry v, boolean big) {
        int n = big ? BIG_GUARD : SMALL_GUARD;
        Random random = new Random(v.bell.asLong());
        for (int i = 0; i < n; i++) {
            AbstractIllager guard = (i % 4 == 3 ? EntityType.VINDICATOR : EntityType.PILLAGER).create(level);
            if (guard == null) continue;
            double a = Math.PI * 2 * i / n;
            int r = 3 + random.nextInt(4);
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    v.bell.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
            float yaw = (float) Math.toDegrees(a) - 90f; // looking out
            guard.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
            guard.setYHeadRot(yaw);
            guard.setYBodyRot(yaw);
            guard.setPersistenceRequired();
            if (guard instanceof net.minecraft.world.entity.monster.Pillager) {
                guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
            } else {
                guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            }
            if (i == 0) {
                guard.setItemSlot(EquipmentSlot.HEAD, Raid.getLeaderBannerInstance(
                        level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN)));
                guard.setDropChance(EquipmentSlot.HEAD, 0f);
            }
            guard.getPersistentData().putLong(OCCUPIER, v.bell.asLong());
            arm(guard);
            guard.setHealth(guard.getMaxHealth());
            level.addFreshEntity(guard);
        }
        level.playSound(null, v.bell, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 4f, 0.8f);
    }

    /** What a guard does: keep to the square round the bell and fight who comes for it, never the villagers. */
    private static void arm(AbstractIllager guard) {
        BlockPos bell = BlockPos.of(guard.getPersistentData().getLong(OCCUPIER));
        // Harder to kill than those of a raid, now that the golems fight back (Marc, 18 Dec; the figures are provisional).
        var health = guard.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(GUARD_HEALTH);
        guard.setNoAi(false); // the guards of worlds from before stood still
        guard.restrictTo(bell, GUARD_ROUND);
        guard.targetSelector.removeAllGoals(g -> true);
        guard.targetSelector.addGoal(1, new HurtByTargetGoal(guard, Raider.class).setAlertOthers());
        guard.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(guard, Player.class, true));
        guard.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(guard, IronGolem.class, true));
        guard.goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(guard, 1.0));
    }

    /** The guards are made anew each time they are loaded: what they do is put back then. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractIllager g
                && g.getPersistentData().contains(OCCUPIER) && event.loadedFromDisk()) arm(g);
    }

    /** The guards of an occupied village that are standing now. */
    public static List<AbstractIllager> guards(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(AbstractIllager.class,
                new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v)),
                g -> g.isAlive() && g.getPersistentData().contains(OCCUPIER)
                        && g.getPersistentData().getLong(OCCUPIER) == v.bell.asLong());
    }

    private static void free(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ServerPlayer player) {
        v.life.liberate(ShopService.today(v), player == null ? null : player.getUUID());
        level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 1f);
        world.setDirty();
    }

    /** Whether the pillagers hold the village where this villager lives (nobody trades there). */
    public static boolean occupied(ShopWorld.VillageEntry v) {
        return v.life != null && v.life.occupied();
    }

    /** For the debug command and the tests: the guards round the bell now. */
    public static Optional<Integer> standingGuards(ServerLevel level, ShopWorld.VillageEntry v) {
        return v.life == null ? Optional.empty() : Optional.of(guards(level, v).size());
    }
}
