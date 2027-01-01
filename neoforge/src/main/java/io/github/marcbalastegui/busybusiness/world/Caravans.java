package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.caravan.Caravan;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.town.Storms;
import io.github.marcbalastegui.busybusiness.network.StarPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The caravan of the desert (Marc, 28 and 30 Dec): some afternoons a caravaneer waits in the square with three loaded
 * camels. Whoever takes the job walks before them by night to another village, with a star over it to go by, and is paid
 * for the bales that get there. On the way some bandits go for the load. The camels only walk with the player near, so
 * nothing ever walks through land that is not loaded; far away, they wait. Or else he leads ({@link Guide}), for half the
 * pay, and the player rides the second one (Marc, 1 Jan).
 *
 * <p>Like the odd folk they are not saved: what is saved is {@link Trip}, and they are brought again from it.
 */
public final class Caravans {
    private Caravans() {}

    static final String MAN = "caravaneer", BEAST = "caravan", BANDIT = "bandit", FALLEN = "bale";
    public static final String NAME = "busybusiness.caravan.name", COMMAND = BusyBusiness.MOD_ID + "_caravan";
    /** What a camel "holds": as many as the bales it carries, for the client to draw them ({@code BalesLayer}). */
    public static final Item BALE = Items.BROWN_WOOL;

    /** The figures are a proposal of 30 Dec that Marc accepted. The game tests make the way shorter. */
    public static Caravan.Tuning tuning = Caravan.Tuning.defaults();
    /** Off in the game tests that do not test this. */
    public static boolean automatic = true;

    /** They come in the afternoon, set off at nightfall, take nobody later than this, and have to be there by dawn. */
    private static final int COMES = 9000, SETS_OFF = 12600, LAST_CALL = 15000, DAWN = 23500;
    private static final double NEAR = 96, TALK = 8;
    /** Further than this from the player they stop; nearer than that they walk again. */
    private static final double WAITS = 40, GOES_ON = 34;
    /** How near a village's bell is there; and the place where one only heard of should be, which is less exact. */
    private static final double THERE = 36, THEREABOUTS = 64, SAME_PLACE = 160;
    /** How far behind each keeps, and a step of the way. */
    private static final double GAP = 5, STEP = 2;
    /** When he leads: how far one may fall behind before they wait for it, and how long they wait for the fallen bales. */
    private static final double LAGS = 14;
    private static final int PICKS_UP = 20 * 30;
    private static final double SPEED = 0.33, SWIM = 0.2;

    /** Saved as JSON: plain fields only. By the bell of the village it comes from. */
    public static final class Trip {
        /** Who leads them, or null while nobody has taken the job; and whether they are on the way. */
        public String player;
        public boolean going;
        /** The caravaneer finds the way, and the player rides the second camel. */
        public boolean led;
        public String place;
        public int toX, toZ;
        /** The world's day it came, for its nightfall and its dawn. */
        public long day;
        public int[] load;
        /** Where each camel is. */
        public long[] at;
        /** How far it was, how near they have been, and at what distance the bandits wait: 0 once they have come out. */
        public double whole, best, ambush;
    }

    private static final class Bandit {
        final UUID id;
        int hits;
        long idle;
        /** The bale he has knocked down and goes for. */
        UUID after;
        boolean carries, flees;
        long since;
        Vec3 last;

        Bandit(Pillager x) {
            id = x.getUUID();
            since = x.level().getGameTime();
            last = x.position();
        }
    }

    /** What there is of it in the world. */
    private static final class Convoy {
        final ServerLevel level;
        UUID man;
        final UUID[] camels;
        /** Where the player has been, and which step of it each camel goes to. */
        final List<Vec3> trail = new ArrayList<>();
        final int[] next, stuck;
        final Vec3[] last;
        final List<Bandit> bandits = new ArrayList<>();
        final List<UUID> bales = new ArrayList<>();
        boolean waits;
        long asked, scolded;
        /** When the way was last looked for, and when there was a bandit last; only if he leads. */
        long planned, bandit = Long.MIN_VALUE / 2;

        Convoy(ServerLevel level, int camels) {
            this.level = level;
            this.camels = new UUID[camels];
            next = new int[camels];
            stuck = new int[camels];
            last = new Vec3[camels];
        }
    }

    private static final Map<BlockPos, Convoy> CONVOYS = new HashMap<>();
    /** Those who are done, and until when they are still seen. */
    private static final Map<Convoy, Long> DONE = new HashMap<>();

    public static void clear() {
        CONVOYS.clear();
        DONE.clear();
    }

    // ---------------------------------------------------------------- once a second

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        CONVOYS.values().removeIf(c -> c.level.getServer() != level.getServer());
        DONE.entrySet().removeIf(e -> {
            if (e.getKey().level != level || level.getGameTime() < e.getValue()) return e.getKey().level.getServer() != level.getServer();
            vanish(e.getKey());
            return true;
        });
        payDebts(level, world);
        long day = Math.floorDiv(level.getDayTime(), 24000L);
        int hour = (int) Math.floorMod(level.getDayTime(), 24000L);
        if (automatic) {
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                if (!Sandstorms.is(v) || hour < COMES || hour >= SETS_OFF || world.odd.caravans.containsKey(key(v.bell))
                        || world.odd.caravanDays.getOrDefault(key(v.bell), -1L) == day || !Caravan.comesOn((int) day, v.bell.asLong(), tuning)
                        || v.village.weather() != Storms.Weather.FAIR || Pillagers.occupied(v)
                        || !Presence.ready(level, v.bell, 1) || !Oddfolk.playerNear(level, v.bell, NEAR)) continue;
                come(level, world, v);
            }
        }
        for (String key : List.copyOf(world.odd.caravans.keySet())) {
            BlockPos bell = BlockPos.of(Long.parseLong(key));
            Trip t = world.odd.caravans.get(key);
            if (t.load.length != tuning.camels()) { // the figures have changed since
                world.odd.caravans.remove(key);
                continue;
            }
            long past = level.getDayTime() - t.day * 24000L;
            if (t.player == null) {
                if (past >= LAST_CALL || past < 0) leave(level, world, bell, "busybusiness.caravan.leaves");
                else present(level, bell, t);
                continue;
            }
            if (past >= DAWN || past < 0) {
                finish(level, world, bell, t, false);
                continue;
            }
            if (!present(level, bell, t)) continue;
            ServerPlayer p = leader(level, t);
            if (!t.going) {
                if (past >= SETS_OFF && p != null) setOff(level, world, bell, t, p);
            } else if (p != null) onTheWay(level, world, bell, t, p);
        }
    }

    private static String key(BlockPos bell) { return Long.toString(bell.asLong()); }

    private static ServerPlayer leader(ServerLevel level, Trip t) {
        return level.getPlayerByUUID(UUID.fromString(t.player)) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() ? p : null;
    }

    // ---------------------------------------------------------------- in the square

    /** One comes to this village now, whatever the day. False if there is nowhere to go or no room. Public for the command and the tests. */
    public static boolean come(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        String key = key(v.bell);
        if (world.odd.caravans.containsKey(key)) return false;
        Optional<Caravan.Place> to = Caravan.where(v.bell.getX(), v.bell.getZ(), places(world, v), tuning);
        List<BlockPos> room = to.isEmpty() ? List.of() : room(level, v.bell);
        if (room.isEmpty()) return false;
        Trip t = new Trip();
        t.place = to.get().name();
        t.toX = to.get().x();
        t.toZ = to.get().z();
        t.day = Math.floorDiv(level.getDayTime(), 24000L);
        t.load = Caravan.load(tuning);
        t.at = room.stream().mapToLong(BlockPos::asLong).toArray();
        world.odd.caravans.put(key, t);
        world.odd.caravanDays.put(key, t.day);
        world.setDirty();
        present(level, v.bell, t);
        return true;
    }

    private static List<Caravan.Place> places(ShopWorld world, ShopWorld.VillageEntry v) {
        List<Caravan.Place> out = new ArrayList<>();
        world.far.values().forEach(f -> out.add(new Caravan.Place(f.name(), f.x(), f.z())));
        for (ShopWorld.VillageEntry o : world.villages.values()) {
            if (o != v && o.life != null) out.add(new Caravan.Place(Regions.name(o), o.bell.getX(), o.bell.getZ()));
        }
        return out;
    }

    /** How far the known villages are from this one, the nearest first, in blocks. For the command. */
    public static List<Integer> distances(ShopWorld world, ShopWorld.VillageEntry v) {
        return places(world, v).stream().map(p -> (int) Math.hypot(p.x() - v.bell.getX(), p.z() - v.bell.getZ())).sorted().toList();
    }

    /** Room for the camels in a row near the bell, on level ground under the sky. */
    private static List<BlockPos> room(ServerLevel level, BlockPos bell) {
        List<BlockPos> starts = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(-22, 0, -22), bell.offset(22, 0, 22))) {
            if (Oddfolk.flat(p, bell) >= 25) starts.add(p.immutable());
        }
        starts.sort(Comparator.comparingLong(p -> Oddfolk.flat(p, bell)));
        for (BlockPos s : starts) {
            BlockPos first = Oddfolk.surface(level, s);
            if (Math.abs(first.getY() - bell.getY()) > 5 || !clear(level, first)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                List<BlockPos> row = new ArrayList<>(List.of(first));
                for (int i = 1; i < tuning.camels(); i++) {
                    BlockPos p = Oddfolk.surface(level, s.relative(d, 4 * i));
                    if (p.getY() == first.getY() && clear(level, p)) row.add(p);
                }
                if (row.size() == tuning.camels()) return row;
            }
        }
        return List.of();
    }

    private static boolean clear(ServerLevel level, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 2, 1))) {
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty() || !level.getFluidState(q).isEmpty()) return false;
            if (q.getY() == p.getY() && !level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP)) return false;
        }
        return true;
    }

    /** They are there, if somebody is near enough to see it. Brings back whoever is missing. */
    private static boolean present(ServerLevel level, BlockPos bell, Trip t) {
        BlockPos head = BlockPos.of(t.at[0]);
        if (!Presence.ready(level, head, 1) || !Oddfolk.playerNear(level, head, NEAR)) return false;
        Convoy c = CONVOYS.computeIfAbsent(bell.immutable(), k -> new Convoy(level, t.load.length));
        for (int i = 0; i < c.camels.length; i++) {
            if (camel(c, i) == null && !Presence.ready(level, BlockPos.of(t.at[i]), 1)) return false;
            if (camel(c, i) == null) c.camels[i] = bring(level, bell, t, i).getUUID();
        }
        if (man(c) == null) {
            Camel first = camel(c, 0);
            Villager x = Oddfolk.stand(level, null, MAN, Component.translatable(NAME), first.getX(), first.getY(), first.getZ());
            x.setVillagerData(x.getVillagerData().setType(VillagerType.DESERT));
            x.getPersistentData().putLong(Oddfolk.TAG + "_bell", bell.asLong());
            c.man = x.getUUID();
            if (t.going) {
                List<Entity> others = List.copyOf(first.getPassengers());
                others.forEach(Entity::stopRiding);
                x.startRiding(first, true);
            }
            else {
                BlockPos beside = beside(level, first);
                x.moveTo(beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5);
            }
        }
        if (!t.going) Oddfolk.watch(level, man(c), 10);
        return true;
    }

    private static BlockPos beside(ServerLevel level, Camel first) {
        for (Direction d : List.of(first.getDirection(), first.getDirection().getClockWise(), first.getDirection().getCounterClockWise(), first.getDirection().getOpposite())) {
            BlockPos p = CustomerVisits.standable(level, first.blockPosition().relative(d, 2));
            if (p != null) return p;
        }
        return first.blockPosition();
    }

    private static Camel bring(ServerLevel level, BlockPos bell, Trip t, int i) {
        BlockPos p = BlockPos.of(t.at[i]);
        Camel x = EntityType.CAMEL.create(level);
        x.getPersistentData().putString(Oddfolk.TAG, BEAST);
        x.getPersistentData().putLong(Oddfolk.TAG + "_bell", bell.asLong());
        x.setInvulnerable(true);
        x.setPersistenceRequired();
        x.setTamed(true);
        x.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED);
        x.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(48);
        BlockPos other = BlockPos.of(t.at[i == 0 ? Math.min(1, t.at.length - 1) : i - 1]);
        float yaw = (float) Math.toDegrees(Math.atan2(other.getZ() - p.getZ(), other.getX() - p.getX())) - 90f + (i == 0 ? 180 : 0);
        x.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
        x.setYBodyRot(yaw);
        x.setYHeadRot(yaw);
        x.equipSaddle(new ItemStack(Items.SADDLE), null);
        show(x, t.load[i]);
        if (t.led) lead(x);
        bringing = true;
        level.addFreshEntity(x);
        bringing = false;
        if (!t.going) x.sitDown();
        return x;
    }

    private static boolean bringing;

    /** A camel of a caravan that nobody is bringing: saved with the player who rode it, and there are others in its place by now. */
    static boolean isStray(Entity e) { return !bringing && Oddfolk.is(e, BEAST); }

    /** What it has in the other "hand" tells the client too that the player does not steer it. */
    private static void lead(Camel x) { x.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.LEAD)); }

    public static boolean isLed(Camel x) { return x.getOffhandItem().is(Items.LEAD); }

    /** Nobody is saved riding one of them. */
    public static void onLeave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (Oddfolk.is(event.getEntity().getVehicle(), BEAST)) event.getEntity().stopRiding();
    }

    /** As many bales as it carries now. */
    private static void show(Camel x, int bales) { if (x != null) x.setItemSlot(EquipmentSlot.MAINHAND, bales == 0 ? ItemStack.EMPTY : new ItemStack(BALE, bales)); }

    private static Camel camel(Convoy c, int i) { return c.camels[i] != null && c.level.getEntity(c.camels[i]) instanceof Camel x && x.isAlive() ? x : null; }

    private static Villager man(Convoy c) { return c.man != null && c.level.getEntity(c.man) instanceof Villager x && x.isAlive() ? x : null; }

    private static void vanish(Convoy c) {
        for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) Oddfolk.vanish(c.level, camel(c, i));
        if (man(c) != null) Oddfolk.vanish(c.level, man(c));
        for (UUID id : c.bales) if (c.level.getEntity(id) != null) c.level.getEntity(id).discard();
        for (Bandit b : c.bandits) if (c.level.getEntity(b.id) != null) Oddfolk.vanish(c.level, c.level.getEntity(b.id));
    }

    private static void leave(ServerLevel level, ShopWorld world, BlockPos bell, String why) {
        world.odd.caravans.remove(key(bell));
        world.setDirty();
        Convoy c = CONVOYS.remove(bell);
        if (c == null) return;
        Villager x = man(c);
        if (x != null && level.getNearestPlayer(x, 16) instanceof ServerPlayer p) say(p, Component.translatable(why));
        vanish(c);
    }

    // ---------------------------------------------------------------- talking

    private static void say(ServerPlayer player, Component what) { Oddfolk.say(player, Component.translatable(NAME), what); }

    static void talk(ServerLevel level, ServerPlayer player, Entity target) {
        BlockPos bell = BlockPos.of(target.getPersistentData().getLong(Oddfolk.TAG + "_bell"));
        Trip t = ShopWorld.get(level).odd.caravans.get(key(bell));
        if (t == null) {
            say(player, Component.translatable("busybusiness.caravan.bye"));
        } else if (t.player == null) {
            int far = (int) Math.round(Math.hypot(t.toX - bell.getX(), t.toZ - bell.getZ()) / 50) * 50;
            say(player, Component.translatable("busybusiness.caravan.hello", t.place, far));
            say(player, Component.translatable("busybusiness.caravan.pay", Caravan.left(t.load), emeralds(tuning.perBale()), emeralds(tuning.whole())));
            say(player, Component.translatable("busybusiness.caravan.pay.led"));
            Oddfolk.options(player, List.of(Oddfolk.option(COMMAND + " take " + bell.asLong(), Component.translatable("busybusiness.caravan.take"),
                    Component.translatable("busybusiness.caravan.take.tip")), Oddfolk.option(COMMAND + " ride " + bell.asLong(), Component.translatable("busybusiness.caravan.ride"),
                    Component.translatable("busybusiness.caravan.ride.tip"))));
        } else if (!t.player.equals(player.getUUID().toString())) {
            say(player, Component.translatable("busybusiness.caravan.taken"));
        } else if (t.led && target instanceof Camel) {
            if (!mount(player, bell)) say(player, Component.translatable("busybusiness.caravan.yours"));
        } else {
            say(player, Component.translatable((t.going ? "busybusiness.caravan.on" : "busybusiness.caravan.dusk") + (t.led ? ".led" : ""), t.place));
        }
    }

    /** The player gets on the second camel, from whichever they touch. Public for the game tests. */
    public static boolean mount(ServerPlayer player, BlockPos bell) {
        Convoy c = CONVOYS.get(bell);
        Camel x = c == null ? null : camel(c, Math.min(1, c.camels.length - 1));
        return x != null && !player.isPassenger() && x.getPassengers().isEmpty() && x.distanceTo(player) < TALK && player.startRiding(x, true);
    }

    private static int emeralds(long money) { return (int) (money / Money.emeralds(1)); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.literal("take").then(Commands.argument("bell", LongArgumentType.longArg())
                .executes(ctx -> take(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell")))))
                .then(Commands.literal("ride").then(Commands.argument("bell", LongArgumentType.longArg())
                .executes(ctx -> take(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"), true)))));
    }

    /** The player takes the job. Public for the game tests. */
    public static int take(ServerPlayer player, long at) { return take(player, at, false); }

    /** @param led it is the caravaneer who leads, and the player rides */
    public static int take(ServerPlayer player, long at, boolean led) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        BlockPos bell = BlockPos.of(at);
        Trip t = world.odd.caravans.get(key(bell));
        Convoy c = CONVOYS.get(bell);
        if (t == null || c == null || t.player != null || man(c) == null || man(c).distanceTo(player) > TALK || !player.isAlive() || player.isSpectator()) return 0;
        String me = player.getUUID().toString();
        if (world.odd.caravans.values().stream().anyMatch(o -> me.equals(o.player))) {
            say(player, Component.translatable("busybusiness.caravan.one"));
            return 0;
        }
        t.player = me;
        t.led = led;
        if (led) for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) lead(camel(c, i));
        world.setDirty();
        long past = level.getDayTime() - t.day * 24000L;
        if (past < SETS_OFF) say(player, Component.translatable(led ? "busybusiness.caravan.dusk.led" : "busybusiness.caravan.dusk", t.place));
        else setOff(level, world, bell, t, player);
        return 1;
    }

    // ---------------------------------------------------------------- on the way

    private static void setOff(ServerLevel level, ShopWorld world, BlockPos bell, Trip t, ServerPlayer p) {
        Convoy c = CONVOYS.get(bell);
        if (c == null || camel(c, 0) == null) return;
        if (camel(c, 0).distanceTo(p) > WAITS / 2) { // they wait for the player
            if (level.getGameTime() - c.asked >= 1200) say(p, Component.translatable("busybusiness.caravan.come"));
            if (level.getGameTime() - c.asked >= 1200) c.asked = level.getGameTime();
            return;
        }
        t.going = true;
        t.whole = t.best = away(t, camel(c, 0));
        t.ambush = t.whole * (1 - Caravan.ambush(new Random(bell.asLong() ^ t.day * 7919)));
        world.setDirty();
        for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null && camel(c, i).isCamelSitting()) camel(c, i).standUp();
        if (man(c) != null) man(c).startRiding(camel(c, 0), true);
        c.scolded = level.getGameTime();
        say(p, Component.translatable(t.led ? "busybusiness.caravan.sets_off.led" : "busybusiness.caravan.sets_off", t.place));
        level.playSound(null, camel(c, 0).blockPosition(), SoundEvents.CAMEL_STAND, SoundSource.NEUTRAL, 1f, 1f);
        star(p, t);
    }

    private static void star(ServerPlayer p, Trip t) {
        if (p.connection.hasChannel(StarPayload.TYPE)) PacketDistributor.sendToPlayer(p, t == null ? StarPayload.NONE : new StarPayload(true, t.toX, t.toZ));
    }

    private static double away(Trip t, Entity e) { return Math.hypot(t.toX + 0.5 - e.getX(), t.toZ + 0.5 - e.getZ()); }

    private static void onTheWay(ServerLevel level, ShopWorld world, BlockPos bell, Trip t, ServerPlayer p) {
        Convoy c = CONVOYS.get(bell);
        Camel first = camel(c, 0);
        if (first == null) return;
        long now = level.getGameTime();
        for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) t.at[i] = camel(c, i).blockPosition().asLong();
        world.setDirty();
        star(p, t);
        // One it was only heard of may be real by now: its bell is the place.
        ShopWorld.VillageEntry real = world.villages.values().stream().filter(v -> !v.bell.equals(bell) && Math.hypot(v.bell.getX() - t.toX, v.bell.getZ() - t.toZ) < SAME_PLACE)
                .min(Comparator.comparingDouble(v -> Math.hypot(v.bell.getX() - t.toX, v.bell.getZ() - t.toZ))).orElse(null);
        if (real != null && (real.bell.getX() != t.toX || real.bell.getZ() != t.toZ)) {
            t.toX = real.bell.getX();
            t.toZ = real.bell.getZ();
            t.best = away(t, first);
        }
        double left = away(t, first);
        if (left < (real != null ? THERE : THEREABOUTS)) {
            finish(level, world, bell, t, true);
            return;
        }
        double far = first.distanceTo(p);
        c.waits = far > (c.waits ? GOES_ON : WAITS);
        if (c.waits) {
            if (now - c.asked >= 200) {
                c.asked = now;
                say(p, Component.translatable(t.led ? "busybusiness.caravan.waits.led" : "busybusiness.caravan.waits"));
            }
            return;
        }
        if (!t.led && left > t.best + tuning.strays() && now - c.scolded >= 300) {
            c.scolded = now;
            say(p, Component.translatable("busybusiness.caravan.lost." + (1 + level.random.nextInt(3))));
            t.best = left;
        }
        t.best = Math.min(t.best, left);
        if (t.ambush > 0 && left < t.ambush && level.getDifficulty() != Difficulty.PEACEFUL && ambush(level, c, first)) {
            t.ambush = 0;
            say(p, Component.translatable(t.led ? "busybusiness.caravan.bandits.led" : "busybusiness.caravan.bandits"));
        }
    }

    /** They are paid for what is there; at dawn, for half of what is left. */
    private static void finish(ServerLevel level, ShopWorld world, BlockPos bell, Trip t, boolean there) {
        int bales = Caravan.left(t.load);
        int pay = emeralds(Caravan.pay(bales, there, t.led, tuning));
        world.odd.caravans.remove(key(bell));
        world.odd.owed.put(t.player, new Owed(pay, bales, there, t.place));
        world.setDirty();
        payDebts(level, world);
        Convoy c = CONVOYS.remove(bell);
        if (c == null) return;
        for (int i = 0; i < c.camels.length; i++) {
            if (camel(c, i) == null) continue;
            camel(c, i).getNavigation().stop();
            for (Entity e : List.copyOf(camel(c, i).getPassengers())) if (e instanceof ServerPlayer) e.stopRiding();
        }
        for (UUID id : c.bales) if (level.getEntity(id) != null) level.getEntity(id).discard();
        c.bales.clear();
        if (!there) {
            vanish(c);
            return;
        }
        Villager x = man(c);
        if (x != null && camel(c, 0) != null) {
            x.stopRiding();
            BlockPos beside = beside(level, camel(c, 0));
            x.moveTo(beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5);
            level.playSound(null, x.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 1f);
        }
        for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) camel(c, i).sitDown();
        DONE.put(c, level.getGameTime() + 20 * 45);
    }

    /** What a player has earned and has not been given: they may be away at dawn. Saved. */
    public static final class Owed {
        public int emeralds, bales;
        public boolean there;
        public String place;

        public Owed() {}

        Owed(int emeralds, int bales, boolean there, String place) {
            this.emeralds = emeralds;
            this.bales = bales;
            this.there = there;
            this.place = place;
        }
    }

    private static void payDebts(ServerLevel level, ShopWorld world) {
        for (String who : List.copyOf(world.odd.owed.keySet())) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(who));
            if (p == null || !p.isAlive()) continue;
            Owed o = world.odd.owed.remove(who);
            world.setDirty();
            star(p, null);
            String what = !o.there ? "busybusiness.caravan.dawn" : o.bales == 0 ? "busybusiness.caravan.empty"
                    : o.bales == tuning.camels() * tuning.each() ? "busybusiness.caravan.whole" : "busybusiness.caravan.there";
            say(p, Component.translatable(what, o.place, o.bales, o.emeralds));
            for (int left = o.emeralds; left > 0; left -= 64) Oddfolk.give(p, new ItemStack(Items.EMERALD, Math.min(64, left)));
        }
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(CONVOYS.keySet())) {
            Convoy c = CONVOYS.get(bell);
            Trip t = world.odd.caravans.get(key(bell));
            if (c.level != level) continue;
            if (t == null) { // the village was forgotten
                vanish(c);
                CONVOYS.remove(bell);
                continue;
            }
            for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) quiet(level, camel(c, i));
            if (!t.going) continue;
            ServerPlayer p = leader(level, t);
            if (p != null && t.led) plan(level, c, t);
            else if (p != null) mark(c, p);
            for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) walk(level, c, i, p, t.led);
            bandits(level, world, c, t);
            if (p != null) pickUp(level, world, c, t, p);
        }
        for (Convoy c : DONE.keySet()) {
            if (c.level != level) continue;
            for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) quiet(level, camel(c, i));
            bandits(level, world, c, null);
        }
    }

    /** A camel's own mind would have it wander off, or sit down. */
    @SuppressWarnings("unchecked")
    private static void quiet(ServerLevel level, Camel x) {
        var brain = x.getBrain();
        if (x.tickCount > 1 && brain.getRunningBehaviors().isEmpty()) return;
        ((net.minecraft.world.entity.ai.Brain<Camel>) brain).stopAll(level, x);
        brain.removeAllBehaviors();
    }

    /** Remembers where the player goes: the camels walk in their steps, one behind the other. */
    private static void mark(Convoy c, ServerPlayer p) {
        Entity e = p.getRootVehicle();
        if (!e.onGround() && !p.getAbilities().flying && !e.isInWater()) return;
        Vec3 at = p.getAbilities().flying || e.isInWater() ? Vec3.atBottomCenterOf(Oddfolk.surface(c.level, p.blockPosition())) : e.position();
        Vec3 last = c.trail.isEmpty() ? null : c.trail.get(c.trail.size() - 1);
        if (last != null && last.distanceTo(at) < STEP) return;
        if (last != null && last.distanceTo(at) > 48) { // a pearl, or a command: from here on
            c.trail.clear();
            java.util.Arrays.fill(c.next, 0);
        }
        c.trail.add(at);
    }

    /** When he leads: the next stretch, before the last one is over. */
    private static void plan(ServerLevel level, Convoy c, Trip t) {
        long now = level.getGameTime();
        if (!c.bandits.isEmpty()) c.bandit = now;
        Camel first = camel(c, 0);
        if (first == null || c.trail.size() - 1 - c.next[0] > 6 || now < c.planned) return;
        c.planned = now + 20;
        if (c.trail.isEmpty()) c.trail.add(first.position());
        c.trail.addAll(Guide.ahead(level, c.trail.get(c.trail.size() - 1), t.toX, t.toZ, c.trail));
    }

    /** When he leads, he stops for the player, for those behind, and for the bandits: until they have gone, and a while for what has fallen. */
    private static boolean halts(Convoy c, ServerPlayer p, long now) {
        if (p == null || c.waits || !c.bandits.isEmpty() || !c.bales.isEmpty() && now - c.bandit < PICKS_UP || c.next[0] >= c.trail.size() - 1) return true;
        for (int i = 1; i < c.camels.length; i++) {
            if (camel(c, i) != null && camel(c, i - 1) != null && camel(c, i).distanceTo(camel(c, i - 1)) > LAGS) return true;
        }
        return false;
    }

    private static void walk(ServerLevel level, Convoy c, int i, ServerPlayer p, boolean led) {
        Camel x = camel(c, i);
        Entity ahead = i > 0 ? camel(c, i - 1) : led ? null : p;
        long now = level.getGameTime();
        if (x.isInWater() && x.getFluidHeight(FluidTags.WATER) > 0.4) x.getJumpControl().jump();
        double gap = ahead == null ? 0 : x.position().subtract(ahead.position()).horizontalDistance();
        if (led && i == 0 ? halts(c, p, now) : ahead == null || c.waits && i == 0 || gap < GAP || c.trail.isEmpty()) {
            x.getNavigation().stop();
            c.stuck[i] = 0;
            return;
        }
        if (x.isCamelSitting()) x.standUp();
        if (x.isInPoseTransition()) return;
        if (x.isEating()) x.setEating(false); // on grass they would stop to graze
        int most = i == 0 ? c.trail.size() - 1 : Math.max(0, c.next[i - 1]);
        // The furthest of the steps near it, so that whoever goes round in circles is not followed all the way round.
        for (int k = Math.min(most, c.next[i] + 12); k > c.next[i]; k--) {
            if (x.position().subtract(c.trail.get(k)).horizontalDistance() < 3) {
                c.next[i] = k;
                break;
            }
        }
        int to = Math.min(most, c.next[i] + 2);
        double speed = gap > 20 ? 1.6 : gap > 14 ? 1.3 : gap > 8 ? 1.15 : 1;
        if (x.isInWater() && x.getFluidHeight(FluidTags.WATER) > 0.4) swim(x, c.trail.get(to));
        else if (now % 8 == i || x.getNavigation().isDone()) {
            Vec3 goal = c.trail.get(to);
            x.getNavigation().moveTo(goal.x, goal.y, goal.z, speed);
        }
        x.getNavigation().setSpeedModifier(speed);
        if (now % 20 != 0) return;
        boolean on = c.last[i] == null || x.position().subtract(c.last[i]).horizontalDistance() > 0.7;
        c.last[i] = x.position();
        c.stuck[i] = on ? 0 : c.stuck[i] + 1;
        if (c.stuck[i] < 5) return;
        // No way through for something so big: to where the player has stood.
        c.stuck[i] = 0;
        c.next[i] = to;
        Vec3 goal = c.trail.get(to);
        x.teleportTo(goal.x, goal.y, goal.z);
    }

    /** Through a river straight along the player's way: by themselves they hardly get on in water. */
    private static void swim(Camel x, Vec3 to) {
        Vec3 way = to.subtract(x.position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01) return;
        x.getNavigation().stop();
        way = way.normalize().scale(SWIM);
        double up = x.horizontalCollision ? 0.3 : x.getDeltaMovement().y; // up the bank
        x.setDeltaMovement(way.x, up, way.z);
        x.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f);
        x.setYBodyRot(x.getYRot());
    }

    // ---------------------------------------------------------------- the bandits

    /** They come out of the dark, from one side. False if there is no room for them here. */
    private static boolean ambush(ServerLevel level, Convoy c, Camel first) {
        for (int tries = 0; tries < 12; tries++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            List<BlockPos> room = new ArrayList<>();
            for (int k = -1; k <= 1; k++) {
                BlockPos guess = BlockPos.containing(first.getX() + Math.cos(a + k * 0.15) * 22, first.getY(), first.getZ() + Math.sin(a + k * 0.15) * 22);
                if (!level.isLoaded(guess)) continue;
                BlockPos p = Oddfolk.surface(level, guess);
                if (Math.abs(p.getY() - first.getY()) < 8 && level.getFluidState(p.below()).isEmpty() && CustomerVisits.standable(level, p) != null) room.add(p);
            }
            if (room.size() < 3) continue;
            for (BlockPos p : room) {
                Pillager x = EntityType.PILLAGER.create(level);
                x.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
                x.getPersistentData().putString(Oddfolk.TAG, BANDIT);
                x.setCustomName(Component.translatable("busybusiness.caravan.bandit"));
                x.setPersistenceRequired();
                x.goalSelector.removeAllGoals(g -> true);
                x.targetSelector.removeAllGoals(g -> true);
                x.setCanJoinRaid(false);
                x.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
                x.setDropChance(EquipmentSlot.MAINHAND, 0);
                x.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(48);
                level.addFreshEntity(x);
                c.bandits.add(new Bandit(x));
            }
            level.playSound(null, room.get(1), SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 2f, 0.9f);
            return true;
        }
        return false;
    }

    /** Each goes for a bale, and not for the player: he knocks it down, picks it up and runs away with it. */
    private static void bandits(ServerLevel level, ShopWorld world, Convoy c, Trip t) {
        long now = level.getGameTime();
        for (Bandit b : List.copyOf(c.bandits)) {
            if (!(level.getEntity(b.id) instanceof Pillager x) || !x.isAlive()) {
                if (b.carries && t != null) fall(level, c, b.last);
                c.bandits.remove(b);
                continue;
            }
            b.last = x.position();
            Camel first = camel(c, 0);
            if (t == null || first == null || now - b.since > 20 * 60 || b.hits >= 3 && b.after == null) b.flees = true;
            if (b.carries || b.flees) {
                Vec3 from = first == null ? x.position().add(1, 0, 0) : first.position();
                if (x.position().distanceTo(from) > 44 || now - b.since > 20 * 90) {
                    Oddfolk.vanish(level, x); // and the bale with him, if he has one
                    c.bandits.remove(b);
                } else if (now % 10 == 0 || x.getNavigation().isDone()) {
                    Vec3 off = x.position().subtract(from).multiply(1, 0, 1);
                    off = off.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : off.normalize();
                    BlockPos to = Oddfolk.surface(level, BlockPos.containing(x.position().add(off.scale(12))));
                    x.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, b.carries ? 0.94 : 1.05);
                }
                continue;
            }
            if (now < b.idle) continue;
            if (b.after != null) {
                Entity bale = level.getEntity(b.after);
                if (bale == null) b.after = null; // the player was quicker
                else if (x.position().distanceTo(bale.position()) < 1.6) {
                    bale.discard();
                    c.bales.remove(b.after);
                    b.after = null;
                    b.carries = true;
                    x.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BALE));
                    x.setDropChance(EquipmentSlot.MAINHAND, 0);
                    level.playSound(null, x.blockPosition(), SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1f, 1.1f);
                } else go(x, bale.position(), now, 1);
                continue;
            }
            int near = -1;
            for (int i = 0; i < c.camels.length; i++) {
                if (camel(c, i) != null && t.load[i] > 0 && (near < 0 || x.distanceToSqr(camel(c, i)) < x.distanceToSqr(camel(c, near)))) near = i;
            }
            if (near < 0) {
                b.flees = true;
                continue;
            }
            Camel prey = camel(c, near);
            x.getLookControl().setLookAt(prey, 30, 30);
            if (x.position().subtract(prey.position()).horizontalDistance() > 2.4) {
                go(x, prey.position(), now, 1.1);
                continue;
            }
            x.getNavigation().stop();
            x.swing(InteractionHand.MAIN_HAND);
            Caravan.drop(t.load, near);
            world.setDirty();
            show(prey, t.load[near]);
            level.playSound(null, prey.blockPosition(), SoundEvents.CAMEL_HURT, SoundSource.NEUTRAL, 1f, 1f);
            Vec3 off = prey.position().subtract(x.position()).multiply(1, 0, 1).normalize().yRot(1.5f).scale(2.2);
            b.after = fall(level, c, prey.position().add(off));
            b.hits++;
            b.idle = now + 30;
        }
    }

    private static void go(Mob x, Vec3 to, long now, double speed) { if (now % 5 == 0 || x.getNavigation().isDone()) x.getNavigation().moveTo(to.x, to.y, to.z, speed); }

    /** A bale on the ground, for whoever gets there first. */
    private static UUID fall(ServerLevel level, Convoy c, Vec3 at) {
        BlockPos p = CustomerVisits.standable(level, BlockPos.containing(at));
        if (p == null) p = Oddfolk.surface(level, BlockPos.containing(at));
        Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
        CompoundTag tag = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(Blocks.BROWN_WOOL.defaultBlockState()));
        d.load(Cart.shape(tag, 0.6f)); // a display's block and shape can only be set this way
        d.getPersistentData().putString(Oddfolk.TAG, FALLEN);
        d.moveTo(at.x, p.getY(), at.z, level.random.nextFloat() * 90, 0);
        level.addFreshEntity(d);
        level.playSound(null, p, SoundEvents.WOOL_BREAK, SoundSource.NEUTRAL, 1f, 0.8f);
        c.bales.add(d.getUUID());
        return d.getUUID();
    }

    /** By walking over it: it goes back onto the nearest camel with room. */
    private static void pickUp(ServerLevel level, ShopWorld world, Convoy c, Trip t, ServerPlayer p) {
        for (UUID id : List.copyOf(c.bales)) {
            Entity bale = level.getEntity(id);
            if (bale == null) continue;
            if (level.getGameTime() % 10 == 0) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()), bale.getX(), bale.getY() + 0.9, bale.getZ(), 2, 0.2, 0.1, 0.2, 0);
            }
            if (bale.position().distanceTo(p.position()) > 1.6) continue;
            int near = 0;
            for (int i = 1; i < c.camels.length; i++) {
                if (camel(c, i) != null && (camel(c, near) == null || p.distanceToSqr(camel(c, i)) < p.distanceToSqr(camel(c, near)))) near = i;
            }
            if (camel(c, near) == null || camel(c, near).distanceTo(p) > WAITS) continue;
            int on = Caravan.putBack(t.load, near, tuning);
            if (on < 0) continue;
            world.setDirty();
            bale.discard();
            c.bales.remove(id);
            show(camel(c, on), t.load[on]);
            level.playSound(null, p.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1f, 1f);
            p.displayClientMessage(Component.translatable("busybusiness.caravan.bales", Caravan.left(t.load), tuning.camels() * tuning.each()), true);
        }
    }

    // ---------------------------------------------------------------- for the command and the game tests

    public static Optional<Trip> trip(ServerLevel level, BlockPos bell) { return Optional.ofNullable(ShopWorld.get(level).odd.caravans.get(key(bell))); }

    public static List<Camel> camels(BlockPos bell) {
        Convoy c = CONVOYS.get(bell);
        List<Camel> out = new ArrayList<>();
        if (c != null) for (int i = 0; i < c.camels.length; i++) if (camel(c, i) != null) out.add(camel(c, i));
        return out;
    }

    public static Optional<Villager> him(BlockPos bell) { return Optional.ofNullable(CONVOYS.get(bell)).map(Caravans::man); }

    public static List<Pillager> bandits(ServerLevel level, BlockPos bell) {
        Convoy c = CONVOYS.get(bell);
        return c == null ? List.of() : c.bandits.stream().map(b -> level.getEntity(b.id)).filter(Pillager.class::isInstance).map(Pillager.class::cast).toList();
    }

    public static List<Entity> fallen(ServerLevel level, BlockPos bell) {
        Convoy c = CONVOYS.get(bell);
        return c == null ? List.of() : c.bales.stream().map(level::getEntity).filter(java.util.Objects::nonNull).toList();
    }

    /** The player takes the one there is by them. */
    public static void takeAny(ServerPlayer player) { for (BlockPos bell : List.copyOf(CONVOYS.keySet())) take(player, bell.asLong()); }

    /** And rides it: takes the job if nobody has, and gets on. */
    public static void rideAny(ServerPlayer player) {
        for (BlockPos bell : List.copyOf(CONVOYS.keySet())) {
            take(player, bell.asLong(), true);
            mount(player, bell);
        }
    }

    /** The bandits of this player's caravan come out at the next step, even if they had already. */
    public static boolean soon(ServerPlayer player) {
        String me = player.getUUID().toString();
        for (Trip t : ShopWorld.get(player.serverLevel()).odd.caravans.values()) {
            if (!t.going || !me.equals(t.player)) continue;
            t.ambush = Double.MAX_VALUE;
            return true;
        }
        return false;
    }
}
