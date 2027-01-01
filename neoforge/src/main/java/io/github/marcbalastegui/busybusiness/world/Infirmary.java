package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.MatBlock;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Hospital;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.item.RemedyItem;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The hospital of a town in the world (Marc, 27 Dec): its building, the three who work in it and those who lie in its beds.
 * What it buys, whom it takes in and how they heal is the core's ({@link Hospital}). The figures are a proposal.
 */
public final class Infirmary {
    private Infirmary() {}

    static final String ID = "busybusiness:hospital";
    public static final String COMMAND = BusyBusiness.MOD_ID + "_hospital";
    /** Blocks across, over the ground and from the street to the back; and where along the front the door is. */
    static final int W = 21, H = 10, D = 20, DOOR = 5, BEDS = 10;

    /** While it is open, and until when the doctor is out on their visits. */
    private static final int OPENS = 1000, CLOSES = 11000, VISITS_UNTIL = 5000;
    /** Without getting to bed in this long they are put there: sooner if nobody is this near to see it. */
    private static final int LOST = 20 * 45, TOO_LONG = 20 * 120, UNSEEN = 24;
    /** Whoever is hurt in their bed gets up, and does not lie down again for this long. */
    private static final int SCARED = 20 * 20;
    /** With this health or less left after a blow they are wounded, or badly; and the days in bed at home it takes. */
    private static final float WOUNDED = 10, BADLY = 5;
    private static final int DAYS = 4, BAD_DAYS = 8;
    /** What the doctor asks of a player for so much health, and for taking away an ill. */
    private static final int HEALTH_PER_EMERALD = 5, ILL_PRICE = 2;
    private static final double TALK = 8;

    /** On somebody lying in a bed of the hospital: Minecraft's own mind is off meanwhile, or it would get them up. */
    private static final String TAG = "busybusiness:in_hospital";

    private static final class Stay {
        final BlockPos bell;
        final int bed;
        final long since;
        /** Not before this do they lie down (again). */
        long waits;
        /** On their way there. */
        boolean walks;

        Stay(BlockPos bell, int bed, long since) {
            this.bell = bell;
            this.bed = bed;
            this.since = since;
        }
    }

    private static final class Duty {
        final ServerLevel level;
        final BlockPos bell;
        final String trade;
        BlockPos spot, look;
        /** The wounded neighbour the doctor calls on, and who has been seen today. */
        UUID visits;
        final Set<UUID> seen = new HashSet<>();
        long since, until;
        boolean kept;

        Duty(ServerLevel level, BlockPos bell, String trade) {
            this.level = level;
            this.bell = bell;
            this.trade = trade;
        }
    }

    /** None of this is saved: it is worked out again from who is a patient and who works there. */
    private static final Map<UUID, Stay> STAYS = new HashMap<>();
    private static final Map<UUID, Duty> DUTIES = new HashMap<>();
    private static final Set<UUID> HURT = new HashSet<>();

    /** At their work in the hospital, or a patient of it: nobody calls them away. */
    static boolean isBusy(UUID id) { return DUTIES.containsKey(id) || STAYS.containsKey(id); }

    // ---------------------------------------------------------------- the building

    static BoundingBox box(Town.Place p) { return p.box(W, H, D); }

    /** Puts it up by a street, if there is room. Public for the game tests and the debug command. */
    public static Optional<BlockPos> build(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.hospital == null) {
            String id = TownDesign.idFor(ID, v.life.culture());
            TownDesign d = TownDesign.of(id);
            if (d == null) return Optional.empty();
            var found = BuildingSite.byTheStreet(level, v.bell, W, D, H, DOOR, ProducerBuildings.taken(level, v));
            if (found.isEmpty()) return Optional.empty();
            BuildingSite.Site site = found.get();
            BuildingSite.prepare(level, site, H);
            Town.Place p = new Town.Place(StructureTemplate.getZeroPositionWithTransform(site.corner(), Mirror.NONE, site.rotation(), W, D), site.rotation(), id);
            d.furnish(level, p, v.life.culture());
            BuildingSite.freeTrapped(level, box(p));
            v.town.hospital = p;
            Premises.path(level, p, DOOR);
            Town.write(level, p.spot("sign", 0, 0, 0), Component.empty(), Component.translatable("busybusiness.hospital.name"));
            v.life.hospital().open();
            ShopWorld.get(level).setDirty();
        }
        return Optional.of(v.town.hospital.spot("door", 0, 0, 0));
    }

    /** The head of one of its beds. For the game tests too. */
    public static BlockPos bed(ShopWorld.VillageEntry v, int i) { return v.town.hospital.spot("bed" + i, 0, 0, 0); }

    public static boolean isInside(ShopWorld.VillageEntry v, BlockPos at) { return v.town.hospital != null && box(v.town.hospital).isInside(at); }

    // ---------------------------------------------------------------- who works in it

    private static VillagerProfession trade(String id) {
        return switch (id) {
            case Hospital.DOCTOR -> ModContent.DOCTOR.get();
            case Hospital.NURSE -> ModContent.NURSE.get();
            default -> ModContent.APOTHECARY.get();
        };
    }

    /**
     * Whoever is missing: one of the village's own who has no trade, and only if there are some to spare somebody from
     * outside. Returns how many there are new. Public for the game tests.
     */
    public static int staff(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.hospital == null) return 0;
        int came = 0;
        for (String id : Hospital.STAFF) {
            if (v.life.hospital().staff(id).isPresent()) continue;
            VillagerProfession trade = trade(id);
            if (!level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v)),
                    mc -> mc.isAlive() && mc.getVillagerData().getProfession() == trade).isEmpty()) continue; // just come: in the books tomorrow
            List<Villager> idle = v.village.villagers().stream()
                    .filter(x -> x.employer() == null && x.profession().id().equals(io.github.marcbalastegui.busybusiness.core.village.Village.JOBLESS)
                            && !Neighbours.isTeen(v, x.id()) && v.life.stores().of(x.id()).isEmpty() && !v.moves.containsKey(x.id()))
                    .map(x -> level.getEntity(x.id())).filter(e -> e instanceof Villager mc && mc.isAlive() && !mc.isBaby() && !mc.isNoAi()
                            && !StaffService.hasTag(mc) && mc.getVillagerData().getProfession() == VillagerProfession.NONE)
                    .map(e -> (Villager) e).sorted(Comparator.comparing(Villager::getUUID)).toList();
            Villager mc;
            if (!idle.isEmpty()) {
                mc = idle.get(0);
                Lives.forget(mc, MemoryModuleType.POTENTIAL_JOB_SITE);
                mc.setVillagerData(mc.getVillagerData().setProfession(trade).setLevel(1));
                v.village.changeTrade(mc.getUUID(), id);
            } else {
                BlockPos at = v.town.hospital.spot("nurse", 5, 0, 9);
                mc = EntityType.VILLAGER.create(level);
                if (mc == null) continue;
                mc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                mc.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, new AgeableMob.AgeableMobGroupData(false));
                mc.setVillagerData(mc.getVillagerData().setType(Neighbours.looks(level.getBiome(at))).setProfession(trade).setLevel(1));
                if (!level.addFreshEntity(mc)) continue;
            }
            mc.setVillagerXp(1); // there is no work block to keep the trade by
            came++;
            Component told = Component.translatable("busybusiness.hospital.new." + id.substring(id.indexOf(':') + 1));
            level.players().stream().filter(p -> p.blockPosition().closerThan(v.bell, 96)).forEach(p -> p.sendSystemMessage(told));
        }
        if (came > 0) ShopWorld.get(level).setDirty();
        return came;
    }

    // ---------------------------------------------------------------- once a second

    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime(), time = Math.floorMod(level.getDayTime(), 24000L);
        Set<UUID> on = new HashSet<>(), in = new HashSet<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            recover(level, v);
            int today = ShopService.today(v);
            if (v.town.hospital == null) {
                if (Market.automatic && v.town.hasHall() && v.hospitalTried != today && v.life.size() != VillageLife.Size.VILLAGE
                        && (v.town.refuge != null || v.town.refugeTried == today) && Neighbours.inView(level, v.bell, 48)) {
                    v.hospitalTried = today; // after the shops and the refuge have had their choice of the ground
                    build(level, v);
                }
                continue;
            }
            if (!level.isLoaded(box(v.town.hospital).getCenter())) continue;
            if (v.hospitalStaffed != today && !v.life.occupied() && Neighbours.inView(level, v.bell, Math.min(64, ShopService.radius(v)))) {
                v.hospitalStaffed = today;
                staff(level, v);
            }
            for (UUID id : v.life.hospital().patients()) {
                if (!(level.getEntity(id) instanceof Villager mc) || !mc.isAlive() || StaffService.hasTag(mc) || v.moves.containsKey(id)) continue;
                in.add(id);
                Stay s = STAYS.computeIfAbsent(id, k -> new Stay(v.bell, freeBed(v), now));
                if (s.bed >= 0) lie(level, v, s, mc, now);
            }
            if (time < OPENS || time >= CLOSES || v.life.occupied() || Downpours.keepsHome(level, v) || Sweepers.isOn(level, v)) continue;
            for (String trade : Hospital.STAFF) {
                v.life.hospital().staff(trade).ifPresent(x -> {
                    if (!(level.getEntity(x.id()) instanceof Villager mc) || !mc.isAlive() || mc.isNoAi() || v.moves.containsKey(x.id())) return;
                    on.add(x.id());
                    Duty d = DUTIES.computeIfAbsent(x.id(), k -> new Duty(level, v.bell, trade));
                    work(level, v, d, mc, time, now);
                });
            }
        }
        STAYS.entrySet().removeIf(e -> {
            if (in.contains(e.getKey())) return false;
            if (!(level.getEntity(e.getKey()) instanceof Villager mc)) return elsewhere(level, e.getKey());
            getUp(mc);
            return true;
        });
        DUTIES.entrySet().removeIf(e -> {
            if (e.getValue().level != level) return e.getValue().level.getServer() != level.getServer();
            if (on.contains(e.getKey())) return false;
            if (e.getValue().kept && level.getEntity(e.getKey()) instanceof Villager mc) CustomerVisits.release(mc);
            return true;
        });
    }

    /** Neither here nor in another world. */
    private static boolean elsewhere(ServerLevel level, UUID id) {
        for (ServerLevel other : level.getServer().getAllLevels()) if (other.getEntity(id) != null) return false;
        return true;
    }

    /** Whose wound has healed is as well as ever: Minecraft's villagers do not get their health back by themselves. */
    private static void recover(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Person p : v.life.people()) {
            if (p.isWounded()) HURT.add(p.id());
            else if (HURT.contains(p.id()) && level.getEntity(p.id()) instanceof Villager mc) {
                HURT.remove(p.id());
                mc.setHealth(mc.getMaxHealth());
            }
        }
    }

    // ---------------------------------------------------------------- the patients

    private static int freeBed(ShopWorld.VillageEntry v) {
        for (int i = 0; i < BEDS; i++) {
            int bed = i;
            if (STAYS.values().stream().noneMatch(s -> s.bell.equals(v.bell) && s.bed == bed)) return i;
        }
        return -1;
    }

    /** Where one stands beside a bed: the aisle at its foot. */
    private static BlockPos beside(ShopWorld.VillageEntry v, int bed) {
        int[] s = v.town.hospital.design() == null ? null : v.town.hospital.design().spots().get("bed" + bed);
        return s == null ? bed(v, bed) : v.town.hospital.at(s[0] < DOOR ? s[0] + 2 : s[0] - 2, s[1], s[2]);
    }

    private static void lie(ServerLevel level, ShopWorld.VillageEntry v, Stay s, Villager mc, long now) {
        BlockPos bed = bed(v, s.bed);
        if (mc.isSleeping() && mc.getSleepingPos().filter(bed::equals).isPresent()) {
            MatBlock.lower(mc, bed);
            s.walks = false;
            if (now % 100 < 20) mc.heal(1);
            return;
        }
        if (mc.getPersistentData().getBoolean(TAG)) { // hurt, or the bed is gone
            getUp(mc);
            s.waits = now + SCARED;
        }
        s.walks = false;
        if (now < s.waits || mc.isTrading() || mc.isPassenger() || Hazards.isFleeing(mc.getUUID()) || mc.hurtTime > 0
                || !(level.getBlockState(bed).getBlock() instanceof MatBlock)) return;
        BlockPos side = beside(v, s.bed);
        long gone = now - Math.max(s.since, s.waits);
        boolean there = mc.position().closerThan(Vec3.atBottomCenterOf(side), 1.6) || mc.position().closerThan(Vec3.atBottomCenterOf(bed), 2);
        boolean seen = level.players().stream().anyMatch(p -> !p.isSpectator() && (p.distanceTo(mc) < UNSEEN || p.blockPosition().closerThan(bed, UNSEEN)));
        if (there || gone > (seen ? TOO_LONG : LOST)) {
            if (mc.isSleeping()) mc.stopSleeping(); // in their own bed
            mc.getNavigation().stop();
            mc.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            mc.startSleeping(bed);
            mc.setNoAi(true);
            mc.getPersistentData().putBoolean(TAG, true);
            MatBlock.lower(mc, bed);
        } else {
            if (mc.isSleeping()) mc.stopSleeping();
            s.walks = true;
        }
    }

    private static void getUp(Villager mc) {
        boolean lay = mc.getPersistentData().getBoolean(TAG);
        free(mc);
        if (lay && mc.isSleeping()) mc.stopSleeping();
        if (!lay) CustomerVisits.release(mc);
    }

    private static void free(Villager mc) {
        if (!mc.getPersistentData().getBoolean(TAG)) return;
        mc.setNoAi(false);
        mc.getPersistentData().remove(TAG);
    }

    /** Saved while in bed: with a mind of their own again when the world comes back. If they are still ill, they lie down again. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.loadedFromDisk() || !(event.getEntity() instanceof Villager mc)
                || !mc.getPersistentData().getBoolean(TAG)) return;
        free(mc);
        mc.setPose(Pose.STANDING);
        mc.clearSleepingPos();
    }

    /** A bad blow, whoever or whatever it comes from, is a wound. */
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Villager mc) || !(mc.level() instanceof ServerLevel level) || event.getNewDamage() <= 0
                || !mc.isAlive() || mc.getHealth() > WOUNDED) return;
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null || v.life.person(mc.getUUID()).isEmpty()) continue;
            v.life.wound(mc.getUUID(), mc.getHealth() <= BADLY ? BAD_DAYS : DAYS);
            ShopWorld.get(level).setDirty();
            return;
        }
    }

    // ---------------------------------------------------------------- at work

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        STAYS.forEach((id, s) -> {
            ShopWorld.VillageEntry v = world.villages.get(s.bell);
            if (!s.walks || v == null || v.town.hospital == null || !(level.getEntity(id) instanceof Villager mc) || mc.isNoAi() || mc.hurtTime > 0) return;
            mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            Lives.openDoors(level, mc);
            CustomerVisits.hold(mc, beside(v, s.bed), bed(v, s.bed));
        });
        DUTIES.forEach((id, d) -> {
            if (d.level != level || d.spot == null || !(level.getEntity(id) instanceof Villager mc)) return;
            ShopWorld.VillageEntry v = world.villages.get(d.bell);
            boolean keeps = v != null && v.life != null && !Gestures.isScared(mc) && mc.hurtTime == 0 && !Rounds.isBusy(id) && Rounds.canGoOn(v, mc);
            if (!keeps) {
                if (d.kept && !mc.isTrading()) CustomerVisits.release(mc);
                d.kept = false;
                return;
            }
            d.kept = true;
            mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            Lives.openDoors(level, mc);
            CustomerVisits.hold(mc, d.spot, d.look);
        });
    }

    private static void work(ServerLevel level, ShopWorld.VillageEntry v, Duty d, Villager mc, long time, long now) {
        if (d.visits != null) {
            Optional<Villager> ill = calls(level, v, d.visits);
            if (ill.isEmpty() || time >= VISITS_UNTIL || now - d.since > TOO_LONG) d.visits = null;
            else if (mc.distanceTo(ill.get()) < 2.6) {
                if (d.until == 0) {
                    d.until = now + 20 * 6;
                    d.spot = mc.blockPosition();
                    CustomerVisits.stay(ill.get());
                }
                d.look = ill.get().blockPosition().above();
                CustomerVisits.look(ill.get(), mc.blockPosition().above());
                if (now < d.until) return;
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, ill.get().getX(), ill.get().getY() + 1.2, ill.get().getZ(), 6, 0.3, 0.4, 0.3, 0);
                d.seen.add(d.visits);
                d.visits = null;
            } else {
                BlockPos at = CustomerVisits.standable(level, ill.get().blockPosition());
                d.until = 0;
                d.spot = at == null ? ill.get().blockPosition() : at;
                d.look = ill.get().blockPosition().above();
                return;
            }
            d.spot = null;
        }
        boolean there = d.spot != null && mc.position().closerThan(Vec3.atBottomCenterOf(d.spot), 0.95);
        if (d.spot != null && d.until == 0 && there) d.until = now + 20 * 8 + level.random.nextInt(20 * 20);
        if (d.spot != null && (d.until == 0 ? now - d.since < LOST : now < d.until)) return;
        if (d.spot != null && d.until == 0 && !isInside(v, mc.blockPosition())
                && level.players().stream().noneMatch(p -> !p.isSpectator() && p.distanceTo(mc) < UNSEEN)) {
            mc.moveTo(Vec3.atBottomCenterOf(v.town.hospital.spot("nurse", 5, 0, 9))); // lost on the way in
            mc.getNavigation().stop();
        }
        next(level, v, d, mc, time, now);
    }

    /** A neighbour who is wounded at home, in reach. */
    private static Optional<Villager> calls(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        return v.life.person(id).filter(p -> p.isWounded() && !v.life.hospital().isPatient(id)).map(p -> level.getEntity(id))
                .filter(e -> e instanceof Villager x && x.isAlive() && !x.isPassenger()).map(e -> (Villager) e);
    }

    private static void next(ServerLevel level, ShopWorld.VillageEntry v, Duty d, Villager mc, long time, long now) {
        d.since = now;
        d.until = 0;
        d.visits = null;
        if (d.trade.equals(Hospital.DOCTOR) && time < VISITS_UNTIL) {
            Optional<Person> ill = v.life.people().stream().filter(p -> !d.seen.contains(p.id()) && calls(level, v, p.id()).isPresent())
                    .min(Comparator.comparingDouble(p -> level.getEntity(p.id()).distanceToSqr(mc)));
            if (ill.isPresent()) {
                d.visits = ill.get().id();
                d.spot = level.getEntity(d.visits).blockPosition();
                d.look = d.spot.above();
                return;
            }
        }
        List<Integer> taken = STAYS.values().stream().filter(s -> s.bell.equals(v.bell) && s.bed >= 0).map(s -> s.bed).toList();
        double luck = level.random.nextDouble();
        boolean ward = d.trade.equals(Hospital.NURSE) ? luck < 0.85 : d.trade.equals(Hospital.DOCTOR) && !taken.isEmpty() && luck < 0.5;
        if (ward) {
            int bed = taken.isEmpty() ? level.random.nextInt(BEDS) : taken.get(level.random.nextInt(taken.size()));
            d.spot = beside(v, bed);
            d.look = bed(v, bed);
        } else if (d.trade.equals(Hospital.APOTHECARY) && luck < 0.25) {
            d.spot = v.town.hospital.spot("garden", 13, 0, 8);
            d.look = d.spot.relative(net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(level.random), 2);
        } else {
            String at = d.trade.substring(d.trade.indexOf(':') + 1);
            d.spot = v.town.hospital.spot(at, 5, 0, 9);
            d.look = v.town.hospital.spot(at + "_look", 5, 0, 5);
        }
    }

    // ---------------------------------------------------------------- the players

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager mc) || event.getEntity().isSecondaryUseActive()) return;
        VillagerProfession trade = mc.getVillagerData().getProfession();
        if (trade != ModContent.DOCTOR.get() && trade != ModContent.NURSE.get() && trade != ModContent.APOTHECARY.get()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        ShopWorld.VillageEntry v = villageOf(level, mc);
        if (v == null || v.town.hospital == null) {
            say(player, mc, v, Component.translatable("busybusiness.hospital.none"));
            return;
        }
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1f, mc.getVoicePitch());
        if (trade == ModContent.DOCTOR.get()) doctor(player, mc, v);
        else if (trade == ModContent.NURSE.get()) nurse(player, mc, v);
        else apothecary(level, player, mc, v);
    }

    /** Whoever has just come is in no books yet: the village they stand in. */
    private static ShopWorld.VillageEntry villageOf(ServerLevel level, Villager mc) {
        return Reputation.villageOf(level, mc.getUUID()).orElseGet(() -> ShopService.villageNear(level, mc.blockPosition())
                .filter(v -> v.life != null && v.bell.closerThan(mc.blockPosition(), ShopService.radius(v))).orElse(null));
    }

    private static void say(ServerPlayer player, Villager mc, ShopWorld.VillageEntry v, Component what) {
        Component name = v == null ? mc.getDisplayName() : v.life.person(mc.getUUID()).<Component>map(p -> Component.literal(p.name())).orElse(mc.getDisplayName());
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", name, what));
    }

    /** What it costs a player to be made well; 0 if nothing is the matter. */
    public static int price(ServerPlayer player) {
        int missing = Math.round(player.getMaxHealth() - player.getHealth());
        return (missing + HEALTH_PER_EMERALD - 1) / HEALTH_PER_EMERALD + (RemedyItem.isIll(player) ? ILL_PRICE : 0);
    }

    private static void doctor(ServerPlayer player, Villager mc, ShopWorld.VillageEntry v) {
        int price = price(player);
        if (price == 0) {
            say(player, mc, v, Component.translatable("busybusiness.hospital.doctor.well"));
            return;
        }
        say(player, mc, v, Component.translatable("busybusiness.hospital.doctor.ill", price).append(" ")
                .append(button(Component.translatable("busybusiness.hospital.doctor.button"), "heal " + v.bell.asLong(),
                        Component.translatable("busybusiness.hospital.doctor.button.tip"))));
    }

    private static MutableComponent button(MutableComponent text, String command, Component tip) {
        return text.withStyle(st -> st.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, tip)));
    }

    private static void nurse(ServerPlayer player, Villager mc, ShopWorld.VillageEntry v) {
        Hospital h = v.life.hospital();
        Component names = Component.literal(String.join(", ", h.patients().stream().flatMap(id -> v.life.person(id).stream()).map(Person::name).toList()));
        say(player, mc, v, h.beds() == 0 ? Component.translatable("busybusiness.hospital.nurse.closed")
                : h.patients().isEmpty() ? Component.translatable("busybusiness.hospital.nurse.empty")
                : Component.translatable("busybusiness.hospital.nurse.beds", h.patients().size(), h.beds(), names));
    }

    private static Component goodName(String good) { return new net.minecraft.world.item.ItemStack(ShopService.item(good)).getHoverName(); }

    private static void apothecary(ServerLevel level, ServerPlayer player, Villager mc, ShopWorld.VillageEntry v) {
        Hospital h = v.life.hospital();
        MutableComponent left = Component.translatable("busybusiness.hospital.apothecary.meals", h.stockOf(io.github.marcbalastegui.busybusiness.core.village.Village.FOOD));
        for (String good : List.of(io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.BANDAGE, io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.SYRUP,
                io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.OINTMENT)) left.append(", " + h.stockOf(good) + " ").append(goodName(good));
        say(player, mc, v, Component.translatable("busybusiness.hospital.apothecary.stock", left));
        int today = ShopService.today(v);
        for (Hospital.Contract c : h.contracts()) {
            if (c.player().equals(player.getUUID())) player.sendSystemMessage(Component.translatable("busybusiness.hospital.contract.mine", goodName(c.good()),
                    c.perDay(), Money.format(c.price()), Math.max(0, c.lastDay() - today + 1)).withStyle(ChatFormatting.GRAY));
        }
        List<ShopWorld.ShopEntry> shops = ShopWorld.get(level).shops.values().stream()
                .filter(s -> s.shop != null && v.bell.equals(s.bell) && s.owner.equals(player.getUUID())).toList();
        List<MutableComponent> lines = new ArrayList<>();
        Set<String> offered = new HashSet<>();
        for (ShopWorld.ShopEntry s : shops) {
            for (Hospital.Offer o : h.offers(s.shop)) {
                if (!offered.add(o.good())) continue;
                lines.add(Component.literal(" ").append(button(Component.translatable("busybusiness.hospital.contract.button", goodName(o.good()), o.perDay(), Money.format(o.price())),
                        "sign " + v.bell.asLong() + " " + s.counter.asLong() + " \"" + o.good() + "\"",
                        Component.translatable("busybusiness.hospital.contract.tip", s.shop.name(), h.tuning().missesToBreak()))));
            }
        }
        if (lines.isEmpty()) {
            say(player, mc, v, Component.translatable("busybusiness.hospital.apothecary." + (shops.stream().noneMatch(s ->
                    BusyBusiness.CATALOG.goods().stream().anyMatch(g -> s.shop.covers(g.sector()) && !g.sector().equals("tools"))) ? "no_shop" : "covered")));
            return;
        }
        say(player, mc, v, Component.translatable("busybusiness.hospital.apothecary.need", h.tuning().contractDays()));
        lines.forEach(player::sendSystemMessage);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.literal("heal").then(Commands.argument("bell", LongArgumentType.longArg())
                        .executes(ctx -> heal(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell")))))
                .then(Commands.literal("sign").then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("counter", LongArgumentType.longArg()).then(Commands.argument("good", StringArgumentType.string())
                                .executes(ctx -> sign(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"),
                                        LongArgumentType.getLong(ctx, "counter"), StringArgumentType.getString(ctx, "good"))))))));
    }

    /** The one with this trade, if the player stands before them; or null. */
    private static Villager near(ServerPlayer player, ShopWorld.VillageEntry v, VillagerProfession trade) {
        return player.serverLevel().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(TALK),
                mc -> mc.isAlive() && mc.getVillagerData().getProfession() == trade && villageOf(player.serverLevel(), mc) == v).stream().findFirst().orElse(null);
    }

    private static ShopWorld.VillageEntry open(ServerPlayer player, long bell) {
        ShopWorld.VillageEntry v = ShopWorld.get(player.serverLevel()).villages.get(BlockPos.of(bell));
        return v == null || v.life == null || v.town.hospital == null ? null : v;
    }

    /** The doctor makes the player well, for what it costs now. Public for the tests. */
    public static int heal(ServerPlayer player, long bell) {
        ShopWorld.VillageEntry v = open(player, bell);
        Villager doctor = v == null ? null : near(player, v, ModContent.DOCTOR.get());
        int price = price(player);
        if (doctor == null || price == 0 || !player.isAlive()) return 0;
        if (!player.getAbilities().instabuild) {
            if (!Contraband.pay(player, price, v)) return 0;
        }
        v.village.addToTreasury(Money.emeralds(price));
        player.setHealth(player.getMaxHealth());
        RemedyItem.cure(player);
        say(player, doctor, v, Component.translatable("busybusiness.hospital.doctor.done"));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.NEUTRAL, 1f, 1f);
        ShopWorld.get(player.serverLevel()).setDirty();
        return price;
    }

    /** The player signs to supply one good from that shop of theirs. Public for the tests. */
    public static int sign(ServerPlayer player, long bell, long counter, String good) {
        ShopWorld world = ShopWorld.get(player.serverLevel());
        ShopWorld.VillageEntry v = open(player, bell);
        ShopWorld.ShopEntry s = world.shops.get(BlockPos.of(counter));
        Villager apothecary = v == null ? null : near(player, v, ModContent.APOTHECARY.get());
        if (apothecary == null || s == null || s.shop == null || !v.bell.equals(s.bell) || !s.owner.equals(player.getUUID())) return 0;
        // It comes for the first of it tonight already.
        Optional<Hospital.Contract> c = v.life.hospital().sign(ShopService.today(v) - 1, player.getUUID(), s.shop, good);
        say(player, apothecary, v, c.<Component>map(x -> Component.translatable("busybusiness.hospital.contract.signed", goodName(good), x.perDay(),
                Money.format(x.price()), v.life.hospital().tuning().contractDays())).orElse(Component.translatable("busybusiness.hospital.contract.gone")));
        if (c.isPresent()) player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.NEUTRAL, 1f, 1f);
        world.setDirty();
        return c.isPresent() ? 1 : 0;
    }

    /** After the village's evening: what it took is noted at the counter, and what went wrong is told to the owner. */
    static void tell(ServerLevel level, ShopWorld.VillageEntry v, List<ShopWorld.ShopEntry> shops) {
        for (Hospital.Notice n : v.life.hospital().takeNotices()) {
            Component good = goodName(n.good());
            String kind = n.kind().name().toLowerCase(java.util.Locale.ROOT);
            Component line = switch (n.kind()) {
                case DELIVERED -> Component.translatable("busybusiness.hospital.note." + kind, good, n.units(), Money.format(n.cents()));
                case MISSED -> Component.translatable("busybusiness.hospital.note." + kind, good, n.units());
                default -> Component.translatable("busybusiness.hospital.note." + kind, good);
            };
            shops.stream().filter(s -> s.owner.equals(n.player()) && s.shop.covers(BusyBusiness.CATALOG.good(n.good()).sector())).findFirst().ifPresent(s -> {
                s.supplyNotes.add(line);
                if (n.kind() == Hospital.Notice.Kind.DELIVERED) s.supplyCards.add(new CounterPayload.Note(n.good(),
                        Component.translatable("busybusiness.hospital.name"), "hospital", "+" + Money.format(n.cents()), line));
            });
            if (n.kind() == Hospital.Notice.Kind.DELIVERED) continue;
            if (level.getServer().getPlayerList().getPlayer(n.player()) instanceof ServerPlayer p) p.sendSystemMessage(line);
        }
    }

    /** For the debug command and the game tests. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        Hospital h = v.life.hospital();
        StringBuilder out = new StringBuilder("hospital " + (v.town.hospital == null ? "none" : v.town.hospital.spot("door", 0, 0, 0).toShortString()) + ", beds " + h.beds());
        for (UUID id : h.patients()) {
            Stay s = STAYS.get(id);
            out.append("; patient ").append(v.life.person(id).map(p -> p.name() + " wound " + p.woundDays() + " hunger " + p.hunger()).orElse("?")).append(" bed ").append(s == null ? "-" : s.bed)
                    .append(level.getEntity(id) instanceof Villager mc ? " at " + mc.blockPosition().toShortString() + (mc.isSleeping() ? " lying" : "") : " away");
        }
        DUTIES.forEach((id, d) -> {
            if (d.bell.equals(v.bell) && level.getEntity(id) instanceof Villager mc) out.append("; ").append(d.trade).append(" at ").append(mc.blockPosition().toShortString())
                    .append(" to ").append(d.spot == null ? "-" : d.spot.toShortString()).append(d.visits == null ? "" : " visiting");
        });
        return out.toString();
    }
}
