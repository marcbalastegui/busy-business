package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The farrier of the west (Marc, 28 Dec), at the anvil of its stable: he shoes the player's horse, which runs faster for
 * some days, and the mules of the carters who bring the goods to the player's shops there. Like the beerman he is no
 * neighbour and is not saved. The figures are a proposal.
 */
public final class Farrier {
    private Farrier() {}

    public static final String NAME = "busybusiness.farrier.name", COMMAND = BusyBusiness.MOD_ID + "_farrier";
    static final String KIND = "farrier";

    public static final int HORSE_PRICE = 4, MULES_PRICE = 10;
    private static final int HORSE_DAYS = 3, MULES_DAYS = 7;
    private static final double HORSE_FASTER = 0.2, MULES_FASTER = 0.3;

    /** On a shod horse: until when, in the world's time of day. */
    private static final String SHOD = BusyBusiness.MOD_ID + ":shod_until";
    private static final ResourceLocation FASTER = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "horseshoes");

    private static final double NEAR = 48, TALK = 8, REACH = 12, STRAYS = 18;
    /** At the anvil, and at the hooves, in ticks: whole blows of the hammer. */
    private static final int FORGES = 96, SHOES = 64, TOO_LONG = 200;

    private enum Stage { FORGE, GO, SHOE, BACK }

    private static final class Job {
        final ServerLevel level;
        final UUID player, horse;
        final int paid;
        Stage stage = Stage.FORGE;
        long since;
        List<BlockPos> way = List.of();
        int at;

        Job(ServerLevel level, UUID player, UUID horse, int paid) {
            this.level = level;
            this.player = player;
            this.horse = horse;
            this.paid = paid;
            since = level.getGameTime();
        }
    }

    /** By the village's bell. */
    private static final Map<BlockPos, Job> JOBS = new HashMap<>();
    /** The shod horses that are about, to take the shoes off when they wear out. */
    private static final Map<UUID, ServerLevel> SHODS = new HashMap<>();

    public static boolean isAtWork(BlockPos bell) { return JOBS.containsKey(bell); }

    public static void clear() {
        JOBS.clear();
        SHODS.clear();
    }

    // ---------------------------------------------------------------- being there

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.town.stable == null || v.life == null || isAtWork(v.bell)) continue;
            BlockPos at = spot(v);
            if (!Presence.ready(level, at, 1) || !Oddfolk.playerNear(level, at, NEAR)) continue;
            Villager him = him(level, v).orElseGet(() -> stand(level, v));
            // At the anvil by day; looking at whoever comes in the rest of the time.
            long hour = Math.floorMod(level.getDayTime(), 24000L);
            if (Gestures.of(him).isPresent()) continue;
            if (hour > 1000 && hour < 12000 && level.random.nextInt(5) == 0) forge(level, v, him, Gesture.HAMMER.ticks);
            else Oddfolk.watch(level, him, 5);
        }
        SHODS.entrySet().removeIf(e -> {
            if (e.getValue() != level) return e.getValue().getServer() != level.getServer();
            if (!(level.getEntity(e.getKey()) instanceof AbstractHorse horse)) return true; // it comes back when it is loaded
            if (left(level, horse) > 0) return false;
            unshoe(level, horse);
            return true;
        });
    }

    /** Where he works, if the village has a stable. */
    public static Optional<BlockPos> where(ShopWorld.VillageEntry v) { return v.town.stable == null ? Optional.empty() : Optional.of(spot(v)); }

    /** Where a horse is left for him, at the open front. */
    public static BlockPos door(ShopWorld.VillageEntry v) { return v.town.stable.spot("door", 5, 0, 12); }

    static BlockPos spot(ShopWorld.VillageEntry v) { return v.town.stable.spot("farrier", 7, 0, 2); }

    public static Optional<Villager> him(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.stable == null) return Optional.empty();
        return Presence.only(level.getEntitiesOfClass(Villager.class, new AABB(spot(v)).inflate(16), x -> x.isAlive() && Oddfolk.is(x, KIND)), spot(v));
    }

    private static Villager stand(ServerLevel level, ShopWorld.VillageEntry v) {
        Vec3 at = Vec3.atBottomCenterOf(spot(v));
        Villager him = Oddfolk.stand(level, null, KIND, Component.translatable(NAME), at.x, at.y, at.z);
        him.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
        toTheAnvil(v, him);
        return him;
    }

    private static void toTheAnvil(ShopWorld.VillageEntry v, Villager him) { Oddfolk.turn(him, v.town.stable.facing("farrier", Direction.EAST).toYRot()); }

    private static void forge(ServerLevel level, ShopWorld.VillageEntry v, Villager him, int ticks) {
        toTheAnvil(v, him);
        Gestures.play(level, him, Gesture.HAMMER, ticks, Items.IRON_INGOT);
    }

    // ---------------------------------------------------------------- talking

    static void talk(ServerLevel level, ServerPlayer player, Entity target) {
        BlockPos bell = BlockPos.of(target.getPersistentData().getLong(Oddfolk.TAG + "_bell"));
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(bell);
        if (v == null || !(target instanceof Villager him)) return;
        if (isAtWork(bell)) {
            say(player, Component.translatable("busybusiness.farrier.busy"));
            return;
        }
        Oddfolk.watch(level, him, TALK);
        say(player, Component.translatable("busybusiness.farrier.hello"));
        List<MutableComponent> options = new ArrayList<>();
        options.add(Oddfolk.option(COMMAND + " horse " + bell.asLong(), Component.translatable("busybusiness.farrier.horse", HORSE_PRICE),
                Component.translatable("busybusiness.farrier.horse.tip", percent(HORSE_FASTER), HORSE_DAYS)));
        if (hasShop(world, bell, player.getUUID())) {
            options.add(Oddfolk.option(COMMAND + " mules " + bell.asLong(), Component.translatable("busybusiness.farrier.mules", MULES_PRICE),
                    Component.translatable("busybusiness.farrier.mules.tip", percent(MULES_FASTER), MULES_DAYS)));
        }
        Oddfolk.options(player, options);
    }

    private static int percent(double share) { return (int) Math.round(share * 100); }

    private static void say(ServerPlayer player, Component what) { Oddfolk.say(player, Component.translatable(NAME), what); }

    private static boolean hasShop(ShopWorld world, BlockPos bell, UUID player) {
        return world.shops.values().stream().anyMatch(s -> s.shop != null && bell.equals(s.bell) && player.equals(s.owner));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.literal("horse").then(Commands.argument("bell", LongArgumentType.longArg())
                        .executes(ctx -> horse(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell")))))
                .then(Commands.literal("mules").then(Commands.argument("bell", LongArgumentType.longArg())
                        .executes(ctx -> mules(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"))))));
    }

    /** His village, if the player stands before him and he has his hands free. */
    private static ShopWorld.VillageEntry open(ServerPlayer player, long bell) {
        ShopWorld.VillageEntry v = ShopWorld.get(player.serverLevel()).villages.get(BlockPos.of(bell));
        if (v == null || v.life == null || !player.isAlive() || player.isSpectator()) return null;
        if (him(player.serverLevel(), v).filter(x -> x.distanceTo(player) < TALK).isEmpty()) return null;
        if (!isAtWork(v.bell)) return v;
        say(player, Component.translatable("busybusiness.farrier.busy"));
        return null;
    }

    private static boolean pay(ServerPlayer player, int price, ShopWorld.VillageEntry v) {
        if (player.getAbilities().instabuild) return true;
        if (!Contraband.pay(player, price, v)) return false;
        v.village.addToTreasury(Money.emeralds(price));
        ShopWorld.get(player.serverLevel()).setDirty();
        return true;
    }

    /** He shoes the player's horse. Returns whether he sets to it. Public for the game tests. */
    public static int horse(ServerPlayer player, long bell) {
        ShopWorld.VillageEntry v = open(player, bell);
        if (v == null) return 0;
        ServerLevel level = player.serverLevel();
        Villager him = him(level, v).orElseThrow();
        if (player.getVehicle() instanceof AbstractHorse) {
            say(player, Component.translatable("busybusiness.farrier.get_off"));
            return 0;
        }
        AbstractHorse horse = level.getEntitiesOfClass(AbstractHorse.class, him.getBoundingBox().inflate(REACH), x -> isOf(x, player)).stream()
                .min(Comparator.comparingDouble(x -> x.distanceToSqr(him))).orElse(null);
        if (horse == null) {
            say(player, Component.translatable("busybusiness.farrier.no_horse"));
            return 0;
        }
        if (left(level, horse) > 0) {
            say(player, Component.translatable("busybusiness.farrier.horse.shod", days(left(level, horse))));
            return 0;
        }
        if (toTheHorse(level, him, horse).isEmpty()) {
            say(player, Component.translatable("busybusiness.farrier.no_way"));
            return 0;
        }
        if (!pay(player, HORSE_PRICE, v)) return 0;
        begin(level, v, him, new Job(level, player.getUUID(), horse.getUUID(), player.getAbilities().instabuild ? 0 : HORSE_PRICE));
        say(player, Component.translatable("busybusiness.farrier.horse.go"));
        return 1;
    }

    /** And the mules of whoever brings the goods to the player's shops in this village. */
    public static int mules(ServerPlayer player, long bell) {
        ShopWorld.VillageEntry v = open(player, bell);
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        if (v == null || !hasShop(world, v.bell, player.getUUID())) return 0;
        long left = world.odd.mules.getOrDefault(key(v.bell, player.getUUID()), 0L) - level.getDayTime();
        if (left > 0) {
            say(player, Component.translatable("busybusiness.farrier.mules.shod", days(left)));
            return 0;
        }
        if (!pay(player, MULES_PRICE, v)) return 0;
        begin(level, v, him(level, v).orElseThrow(), new Job(level, player.getUUID(), null, player.getAbilities().instabuild ? 0 : MULES_PRICE));
        say(player, Component.translatable("busybusiness.farrier.mules.go"));
        return 1;
    }

    /** The player's own, or the one they bring by the rope if it is nobody's. A llama and a camel have no hooves to shoe. */
    private static boolean isOf(AbstractHorse x, ServerPlayer player) {
        if (!x.isAlive() || x.isBaby() || !x.isTamed() || x instanceof Llama || x instanceof Camel || x.getPersistentData().getBoolean(Carters.TAG)) return false;
        return player.getUUID().equals(x.getOwnerUUID()) || x.getOwnerUUID() == null && x.getLeashHolder() == player;
    }

    private static int days(long ticks) { return (int) Math.max(1, (ticks + 23999) / 24000); }

    // ---------------------------------------------------------------- the work

    private static void begin(ServerLevel level, ShopWorld.VillageEntry v, Villager him, Job job) {
        JOBS.put(v.bell, job);
        forge(level, v, him, FORGES);
    }

    /** The way to beside it, or none. */
    private static List<BlockPos> toTheHorse(ServerLevel level, Villager him, AbstractHorse horse) {
        List<BlockPos> best = List.of();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, horse.blockPosition().relative(d));
            if (p == null || Math.abs(p.getY() - horse.getY()) > 1) continue;
            List<BlockPos> way = TavernGames.way(level, him, p);
            if (!way.isEmpty() && (best.isEmpty() || way.size() < best.size())) best = way;
        }
        return best;
    }

    /** For the game tests: how many steps there are to it. */
    public static int reaches(ServerLevel level, Villager him, AbstractHorse horse) { return toTheHorse(level, him, horse).size(); }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(JOBS.keySet())) {
            Job j = JOBS.get(bell);
            if (j.level != level) {
                if (j.level.getServer() != level.getServer()) JOBS.remove(bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(bell);
            Villager him = v == null ? null : him(level, v).orElse(null);
            if (him == null) { // nobody was there to see it: it is done all the same
                JOBS.remove(bell);
                finish(level, world, bell, j);
            } else step(level, world, v, him, j);
        }
    }

    private static void step(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Villager him, Job j) {
        long t = level.getGameTime() - j.since;
        AbstractHorse horse = j.horse != null && level.getEntity(j.horse) instanceof AbstractHorse x && x.isAlive() ? x : null;
        if (j.horse != null && j.stage != Stage.BACK) {
            if (horse == null || horse.distanceTo(him) > STRAYS) { // taken away: he gives the money back
                refund(level, v, j);
                back(level, him, v, j);
                return;
            }
            if (horse.getControllingPassenger() == null) CustomerVisits.stayPut(horse);
        }
        switch (j.stage) {
            case FORGE -> {
                if (t < FORGES) return;
                if (horse == null) {
                    finish(level, world, v.bell, j);
                    back(level, him, v, j);
                    return;
                }
                j.way = toTheHorse(level, him, horse);
                j.at = 0;
                next(level, j, Stage.GO);
                Gestures.play(level, him, Gesture.HOLD, TOO_LONG, Items.IRON_INGOT);
            }
            case GO -> {
                if (j.at < j.way.size() && t < TOO_LONG) {
                    if (TavernGames.glide(him, j.way.get(j.at))) j.at++;
                    return;
                }
                look(him, horse.position());
                Gestures.play(level, him, Gesture.HAMMER, SHOES, Items.IRON_INGOT);
                next(level, j, Stage.SHOE);
            }
            case SHOE -> {
                if (t % 16 == 15) level.sendParticles(ParticleTypes.CRIT, horse.getX(), horse.getY() + 0.2, horse.getZ(), 5, 0.4, 0.1, 0.4, 0.1);
                if (t < SHOES) return;
                finish(level, world, v.bell, j);
                back(level, him, v, j);
            }
            case BACK -> {
                if (j.at < j.way.size() && t < TOO_LONG && TavernGames.glide(him, j.way.get(j.at))) j.at++;
                if (j.at < j.way.size() && t < TOO_LONG) return;
                him.setPos(Vec3.atBottomCenterOf(spot(v)));
                toTheAnvil(v, him);
                JOBS.remove(v.bell);
            }
        }
    }

    private static void next(ServerLevel level, Job j, Stage stage) {
        j.stage = stage;
        j.since = level.getGameTime();
    }

    private static void back(ServerLevel level, Villager him, ShopWorld.VillageEntry v, Job j) {
        Gestures.stop(level, him);
        j.way = TavernGames.way(level, him, spot(v));
        j.at = 0;
        next(level, j, Stage.BACK);
    }

    private static void look(Villager him, Vec3 at) { Oddfolk.turn(him, (float) Math.toDegrees(Math.atan2(at.z - him.getZ(), at.x - him.getX())) - 90f); }

    private static void refund(ServerLevel level, ShopWorld.VillageEntry v, Job j) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(j.player);
        if (player == null) return;
        if (j.paid > 0) {
            v.village.addToTreasury(-Money.emeralds(j.paid));
            Oddfolk.give(player, new net.minecraft.world.item.ItemStack(Items.EMERALD, j.paid));
        }
        say(player, Component.translatable("busybusiness.farrier.gone"));
    }

    private static void finish(ServerLevel level, ShopWorld world, BlockPos bell, Job j) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(j.player);
        if (j.horse == null) {
            shoeMules(level, world, bell, j.player);
            if (player != null) say(player, Component.translatable("busybusiness.farrier.mules.done", MULES_DAYS));
        } else if (level.getEntity(j.horse) instanceof AbstractHorse horse) {
            shoe(level, horse);
            if (player != null) say(player, Component.translatable("busybusiness.farrier.horse.done", HORSE_DAYS));
        }
    }

    // ---------------------------------------------------------------- the shoes

    private static void shoe(ServerLevel level, AbstractHorse horse) {
        horse.getPersistentData().putLong(SHOD, level.getDayTime() + HORSE_DAYS * 24000L);
        faster(horse, HORSE_FASTER);
        SHODS.put(horse.getUUID(), level);
        level.playSound(null, horse.blockPosition(), SoundEvents.HORSE_STEP_WOOD, SoundSource.NEUTRAL, 1f, 1f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, horse.getX(), horse.getY() + 1, horse.getZ(), 8, 0.6, 0.5, 0.6, 0);
    }

    private static void faster(AbstractHorse horse, double share) {
        var speed = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(FASTER, share, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** How long its shoes last still, in ticks; 0 without them. For the game tests too. */
    public static long left(ServerLevel level, AbstractHorse horse) {
        long until = horse.getPersistentData().getLong(SHOD);
        return until == 0 ? 0 : Math.max(0, until - level.getDayTime());
    }

    private static void unshoe(ServerLevel level, AbstractHorse horse) {
        horse.getPersistentData().remove(SHOD);
        var speed = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(FASTER);
        if (horse.getOwnerUUID() != null && level.getServer().getPlayerList().getPlayer(horse.getOwnerUUID()) instanceof ServerPlayer player && player.distanceTo(horse) < 48) {
            player.displayClientMessage(Component.translatable("busybusiness.farrier.worn"), true);
        }
    }

    /** The modifier is not saved, only until when: without the mod a horse is as it was. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof AbstractHorse horse) || !horse.getPersistentData().contains(SHOD)) return;
        faster(horse, HORSE_FASTER);
        SHODS.put(horse.getUUID(), level);
    }

    private static String key(BlockPos bell, UUID player) { return bell.asLong() + "/" + player; }

    /** From now on, for some days. For the game tests too. */
    public static void shoeMules(ServerLevel level, ShopWorld world, BlockPos bell, UUID player) {
        world.odd.mules.values().removeIf(until -> until <= level.getDayTime());
        world.odd.mules.put(key(bell, player), level.getDayTime() + MULES_DAYS * 24000L);
        world.setDirty();
    }

    /** How much faster than usual the carter of this shop goes: 1 if his mules have no new shoes. For the game tests too. */
    public static double pace(ServerLevel level, ShopWorld world, BlockPos bell, UUID owner) {
        return bell != null && owner != null && world.odd.mules.getOrDefault(key(bell, owner), 0L) > level.getDayTime() ? 1 + MULES_FASTER : 1;
    }

    static void shod(AbstractHorse mule) { faster(mule, MULES_FASTER); }
}
