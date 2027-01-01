package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The muleteer of a fishery (Marc, 31 Dec), with his mule: he comes down the road the afternoon before, sells at dawn to the shops
 * and to nobody else, and is gone at midday. The loads are the core's ({@link Region}): this only shows them to whoever is
 * there, and lets a player rob him. He is not saved: what is on the road brings him.
 */
public final class Muleteers {
    private Muleteers() {}

    public static final String MAN = "muleteer", MULE = "muleteer_mule";
    private static final String OF = Oddfolk.TAG + "_fishery", TO = Oddfolk.TAG + "_bell";
    /** When he comes into sight and when he is indoors; on the day he sells, until when he is in the square. */
    public static final int COMES = 7000, INDOORS = 12800, SELLS = 200, LEAVES = 6000;
    /** How far off he comes into sight, and from how far he is seen. */
    private static final int ROAD = 56, SEEN = 96;
    private static final int FLIGHT = 240;
    private static final double PACE = 0.5, RUN = 0.8;

    private static final class Trip {
        UUID man, mule;
        /** On the road to the village; if not, he is selling. */
        boolean coming;
        BlockPos stop;
        /** He leaves, by midday or in fear, and until when he is still seen. */
        BlockPos away;
        long until;
        boolean robbed;
        /** Where he was when last looked at, and how many times he had not moved on. */
        BlockPos before;
        int stuck;
    }

    /** By fishery and village. */
    private static final Map<String, Trip> TRIPS = new HashMap<>();

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        int date = FarVillages.date(level);
        long time = level.getDayTime() % 24000;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            String id = Regions.id(v);
            boolean near = Oddfolk.playerNear(level, v.bell, SEEN);
            if (near && time >= COMES && time < INDOORS) {
                for (Region.FishLoad l : world.region.fishComing(id)) if (l.date() == date + 1) show(level, world, v, l.from(), true, time);
            } else if (near && time >= SELLS && time < LEAVES) {
                for (String from : world.region.muleteersIn(id)) show(level, world, v, from, false, time);
            }
        }
        TRIPS.values().removeIf(t -> !(level.getEntity(t.man) instanceof Villager) && (t.away != null || !t.robbed));
    }

    private static void show(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, String from, boolean coming, long time) {
        Trip old = TRIPS.get(from + "/" + v.bell.asLong());
        if (old != null && (level.getEntity(old.man) instanceof Villager || old.robbed)) return;
        Fisheries.Entry e = world.fisheries.get(from);
        if (e == null) return;
        Vec3 way = new Vec3(e.fishery.x() - v.bell.getX(), 0, e.fishery.z() - v.bell.getZ()).normalize();
        BlockPos stop = ground(level, v.bell, way, 6);
        // Whoever comes late finds him further on, or there already.
        int road = coming ? (int) Math.max(8, ROAD * (1 - (time - COMES) / 3000.0)) : 6;
        if (stop == null) return;
        BlockPos at = road <= 8 ? stop : start(level, v.bell, way, road, stop);
        Trip t = new Trip();
        t.coming = coming;
        t.stop = stop;
        Villager man = Oddfolk.stand(level, null, MAN, Component.translatable("busybusiness.muleteer.name", e.fishery.name()),
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        man.setVillagerData(man.getVillagerData().setProfession(VillagerProfession.FISHERMAN).setType(Neighbours.looks(level.getBiome(at))));
        man.setInvulnerable(false);
        man.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(80);
        man.getNavigation().setMaxVisitedNodesMultiplier(4);
        Mule mule = EntityType.MULE.create(level);
        mule.moveTo(at.getX() + 0.5 + way.z * 1.5, at.getY(), at.getZ() + 0.5 - way.x * 1.5, man.getYRot(), 0);
        mule.setTamed(true);
        mule.setChest(true);
        mule.setPersistenceRequired();
        mule.removeAllGoals(g -> true);
        mule.getPersistentData().putString(Oddfolk.TAG, MULE);
        for (Entity x : List.of(man, mule)) {
            x.getPersistentData().putString(OF, from);
            x.getPersistentData().putLong(TO, v.bell.asLong());
        }
        level.addFreshEntity(mule);
        t.man = man.getUUID();
        t.mule = mule.getUUID();
        TRIPS.put(from + "/" + v.bell.asLong(), t);
    }

    /** Where he comes into sight: a place with a way to the square, as near the side of the sea and as far off as there is. */
    static BlockPos start(ServerLevel level, BlockPos bell, Vec3 way, int road, BlockPos stop) {
        Villager walker = EntityType.VILLAGER.create(level); // never put in the world: only to look for the way
        walker.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(80);
        walker.getNavigation().setMaxVisitedNodesMultiplier(4);
        walker.setOnGround(true);
        for (int far = road; far > 12; far -= 14) {
            for (int turn = 0; turn < 7; turn++) {
                BlockPos at = ground(level, bell, way.yRot((float) ((turn + 1) / 2 * (turn % 2 == 0 ? 0.35 : -0.35))), far);
                if (at == null) continue;
                walker.moveTo(Vec3.atBottomCenterOf(at));
                var path = walker.getNavigation().createPath(stop, 1);
                if (path != null && path.canReach()) return at;
            }
        }
        return stop;
    }

    /** Somewhere to stand this far from the bell, on the way to the sea; if not there, to one side. */
    static BlockPos ground(ServerLevel level, BlockPos bell, Vec3 way, int far) {
        for (int turn = 0; turn < 12; turn++) {
            Vec3 w = way.yRot((float) ((turn + 1) / 2 * (turn % 2 == 0 ? 0.3 : -0.3)));
            BlockPos at = BlockPos.containing(bell.getX() + 0.5 + w.x * far, bell.getY(), bell.getZ() + 0.5 + w.z * far);
            if (!level.isLoaded(at)) continue;
            // The street, not a roof: near the bell, at its height; further off, on the ground there is.
            BlockPos p = far <= 12 ? null : CustomerVisits.standable(level, Oddfolk.surface(level, at));
            for (int dy = 0; p == null && dy <= 3; dy++) {
                p = CustomerVisits.standable(level, at.above(dy));
                if (p == null) p = CustomerVisits.standable(level, at.below(dy));
            }
            if (p != null && level.getFluidState(p).isEmpty() && level.getFluidState(p.below()).isEmpty()) return p;
        }
        return null;
    }

    /** Every tick: he walks, and the mule after him. */
    static void steer(ServerLevel level) {
        long now = level.getGameTime(), time = level.getDayTime() % 24000;
        for (Trip t : TRIPS.values()) {
            if (!(level.getEntity(t.man) instanceof Villager man)) continue;
            Mule mule = level.getEntity(t.mule) instanceof Mule m ? m : null;
            // In a storm he shelters like everybody else (Marc, 1 Jan: brought to the church, he went back out to the square).
            boolean bad = !t.robbed && t.away == null && Downpours.isBad(level, ShopWorld.get(level).villages.get(BlockPos.of(man.getPersistentData().getLong(TO))));
            if (bad) {
                man.setNoAi(false);
                still(level, man);
                if (Downpours.homeOf(man.getUUID()) instanceof BlockPos home) {
                    shelter(level, man, home, now);
                    follow(man, mule, t, now);
                    continue;
                }
            }
            if (!bad && t.away == null && (t.coming ? time >= INDOORS || time < COMES : time >= LEAVES)) {
                if (t.coming) {
                    // The night, at the inn.
                    gone(level, man, mule);
                    continue;
                }
                leave(level, man, t, 600);
            }
            if (t.away != null && (now >= t.until || man.blockPosition().closerThan(t.away, 3))) {
                gone(level, man, mule);
                continue;
            }
            BlockPos to = t.away != null ? t.away : t.stop;
            boolean there = t.away == null && man.blockPosition().closerThan(to, 2);
            if (there) {
                if (!bad && !man.isNoAi()) {
                    man.getNavigation().stop();
                    man.setNoAi(true);
                }
                if (now % 20 == 0) Oddfolk.watch(level, man, 8);
            } else {
                man.setNoAi(false);
                still(level, man);
                if (now % 100 == 0) {
                    t.stuck = t.before != null && man.blockPosition().closerThan(t.before, 2) ? t.stuck + 1 : 0;
                    t.before = man.blockPosition();
                    if (t.stuck >= 3) {
                        // Ten seconds and more in one place: there is no way after all.
                        if (t.away != null) {
                            gone(level, man, mule);
                            continue;
                        }
                        man.moveTo(Vec3.atBottomCenterOf(t.stop));
                        if (mule != null) mule.moveTo(Vec3.atBottomCenterOf(t.stop));
                        t.stuck = 0;
                    }
                }
                // He waits for the mule, if it falls behind.
                if (!t.robbed && mule != null && mule.distanceTo(man) > 7) man.getNavigation().stop();
                else if (now % 20 == 0 || man.getNavigation().isDone() && now % 5 == 0) walk(man, to, t.robbed ? RUN : PACE);
            }
            follow(man, mule, t, now);
        }
    }

    private static void follow(Villager man, Mule mule, Trip t, long now) {
        if (mule == null || now % 5 != 0) return;
        if (mule.distanceTo(man) > 3) mule.getNavigation().moveTo(man, t.robbed ? 2.2 : 1.5);
        else mule.getNavigation().stop();
    }

    /** The storm says where to ({@link Downpours}), but his legs are moved from here: he has no will of his own. */
    private static void shelter(ServerLevel level, Villager man, BlockPos home, long now) {
        UUID id = man.getUUID();
        if (Windkeepers.isHeld(id) || Refuge.isCarried(man) || Downpours.isDown(level, id)) return;
        boolean under = !level.canSeeSky(man.blockPosition().above());
        if (under && home.closerToCenterThan(man.position(), 3)) {
            man.getNavigation().stop();
            if (now % 20 == 0) Oddfolk.watch(level, man, 8);
            return;
        }
        Villager ahead = Windkeepers.leader(level, man);
        if (ahead != null) {
            if (man.distanceTo(ahead) < 2) man.getNavigation().stop();
            else if (now % 5 == 0) walk(man, ahead.blockPosition(), RUN);
        } else if (Sandstorms.isLost(level, id)) {
            if (now % 24 == 0) walk(man, man.blockPosition().offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4), RUN);
        } else if (now % 20 == 0 || man.getNavigation().isDone() && now % 5 == 0) walk(man, home, under ? PACE : RUN);
    }

    private static void walk(Mob who, BlockPos to, double pace) { who.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, pace); }

    @SuppressWarnings("unchecked")
    static void still(ServerLevel level, Villager man) {
        var brain = (net.minecraft.world.entity.ai.Brain<Villager>) (net.minecraft.world.entity.ai.Brain<?>) man.getBrain();
        brain.stopAll(level, man);
        brain.removeAllBehaviors();
    }

    private static void leave(ServerLevel level, Villager man, Trip t, int ticks) {
        ShopWorld world = ShopWorld.get(level);
        BlockPos bell = BlockPos.of(man.getPersistentData().getLong(TO));
        Vec3 way = Fisheries.byId(world, man.getPersistentData().getString(OF))
                .map(e -> new Vec3(e.fishery.x() - bell.getX(), 0, e.fishery.z() - bell.getZ()).normalize()).orElse(new Vec3(1, 0, 0));
        BlockPos out = ground(level, bell, way, ROAD);
        t.away = out == null ? man.blockPosition() : out;
        t.until = level.getGameTime() + ticks;
    }

    private static void gone(ServerLevel level, Villager man, Mule mule) {
        Oddfolk.vanish(level, man);
        if (mule != null) Oddfolk.vanish(level, mule);
    }

    // ---------------------------------------------------------------- the player

    static void talk(ServerLevel level, ServerPlayer player, Entity target) {
        ShopWorld world = ShopWorld.get(level);
        Fisheries.Entry e = world.fisheries.get(target.getPersistentData().getString(OF));
        if (e == null) return;
        int dx = e.fishery.x() - player.getBlockX(), dz = e.fishery.z() - player.getBlockZ();
        int side = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? 1 : 3 : dz > 0 ? 2 : 0;
        Oddfolk.say(player, Component.translatable("busybusiness.muleteer.name", e.fishery.name()), Component.translatable(
                "busybusiness.muleteer.says", e.fishery.name(), (int) Math.hypot(dx, dz), Component.translatable("busybusiness.direction." + side)));
    }

    /** A blow from a player is a robbery: he drops the load and runs. Nothing else hurts him or his mule. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        Entity hit = event.getEntity();
        if (!Oddfolk.is(hit, MAN) && !Oddfolk.is(hit, MULE) || !(hit.level() instanceof ServerLevel level)
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        event.setCanceled(true);
        if (event.getSource().getEntity() instanceof ServerPlayer player && !player.isSpectator()) rob(level, player, hit);
    }

    /** What he had on the mule; 0 if he had been robbed already or had sold it all. */
    public static int rob(ServerLevel level, ServerPlayer player, Entity hit) {
        ShopWorld world = ShopWorld.get(level);
        String from = hit.getPersistentData().getString(OF);
        BlockPos bell = BlockPos.of(hit.getPersistentData().getLong(TO));
        ShopWorld.VillageEntry v = world.villages.get(bell);
        Trip t = TRIPS.get(from + "/" + bell.asLong());
        if (v == null || t == null || t.robbed) return 0;
        Region.FishLoad load = (t.coming ? world.region.robMuleteer(from, Regions.id(v)) : world.region.robInVillage(from, Regions.id(v))).orElse(null);
        int all = load == null ? 0 : load.fresh() + load.salted();
        t.robbed = true;
        if (level.getEntity(t.man) instanceof Villager man) {
            Oddfolk.say(player, man.getDisplayName(), Component.translatable(all > 0 ? "busybusiness.muleteer.robbed" : "busybusiness.muleteer.empty"));
            level.playSound(null, man.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1.5f, 1f);
            leave(level, man, t, FLIGHT);
        }
        if (all > 0) {
            drop(level, hit, DefaultCatalog.FRESH_FISH, load.fresh());
            drop(level, hit, DefaultCatalog.SALT_FISH, load.salted());
            Fisheries.byId(world, from).ifPresent(e -> e.fishery.robbed());
        }
        if (Crimes.counts(player)) Crimes.caught(level, player, v, Crime.THEFT);
        world.setDirty();
        return all;
    }

    private static void drop(ServerLevel level, Entity at, String good, int units) {
        while (units > 0) {
            ItemStack stack = new ItemStack(ShopService.item(good));
            stack.setCount(Math.min(units, stack.getMaxStackSize()));
            units -= stack.getCount();
            level.addFreshEntity(new ItemEntity(level, at.getX(), at.getY() + 0.8, at.getZ(), stack));
        }
    }
}
