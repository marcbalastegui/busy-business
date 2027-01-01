package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.rich.AuctionHouse;
import io.github.marcbalastegui.busybusiness.core.rich.AuctionTuning;
import io.github.marcbalastegui.busybusiness.core.rich.Bidding;
import io.github.marcbalastegui.busybusiness.core.rich.Lot;
import io.github.marcbalastegui.busybusiness.core.rich.Piece;
import io.github.marcbalastegui.busybusiness.core.rich.Trick;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.InstrumentTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The auction of the rich village, at its theatre (Marc, 28 Dec): once a week the lords sit in the stalls, the
 * auctioneer shows one piece after another, and whoever sits among them raises their hand (the left button) to bid. A
 * piece of one's own can be left with the auctioneer to be sold. Outside loiters the scammer, whom the lords cannot
 * stand, with his three {@link Trick}s. The rules and the figures are the core's ({@link AuctionHouse}); here is only
 * who does what and where. The hours and the words are a proposal.
 */
public final class Auctions {
    private Auctions() {}

    public static final String COMMAND = BusyBusiness.MOD_ID + "_auction";
    static final String AUCTIONEER = "auctioneer", SCAMMER = "scammer";
    private static final String SHOWN = "lot";

    /** For the game tests: other risks. */
    public static AuctionTuning tuning = AuctionTuning.defaults();
    private static final List<Piece> PIECES = Piece.defaults();
    private static final Random RANDOM = new Random();

    /** The hours: when both of them are about, and when the auction may begin and has to be over (ticks of the day). */
    private static final int ABOUT_FROM = 500, ABOUT_UNTIL = 12500, FROM = 7000, UNTIL = 10500, DUSK = 12500;
    private static final double NEAR = 64, TOLD = 96, LIVE_NEAR = 110, HEARD = 40, REACH = 10, SAW = 16;
    /** They come in no less and no more than this, and with most of them there it does not wait for the rest (ticks). */
    private static final int COME_LEAST = 100, COME_ENOUGH = 20 * 30, COME_MOST = 20 * 75;
    /** A piece is shown before anybody bids; a lord thinks this long, and as much more; between one call and the next; and after the hammer. */
    private static final int SHOW = 110, THINK = 28, THINK_MORE = 26, CALL = 38, REST = 90;
    /** Hands go up no oftener than this, nor just after sitting down. */
    private static final int HAND = 10, SETTLE = 15;
    private static final int FEWEST = 3;
    /** Whoever is on the way when it begins has this long to sit down (ticks). */
    private static final int LATE = 1200;
    /** How much further than usual they see their way to the theatre (blocks). */
    private static final AttributeModifier FAR = new AttributeModifier(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "to_the_auction"), 96, AttributeModifier.Operation.ADD_VALUE);
    /** From this near to their seat they sit down on it. */
    private static final double SIT_FROM = 1.7, STALL = 0.5;
    /** Up to how much he bids for what one sells, over its value. */
    private static final List<Integer> FALSE_TO = List.of(120, 150);
    private static final int COPIES = 3;

    /** What has been arranged with the scammer for a piece. */
    static final class Deal {
        Trick trick;
        UUID player;
        long falseTo;
    }

    /** One village's auction, as it is saved: plain fields only. */
    static final class Saved {
        AuctionHouse.State house;
        /** The last date it lived, the last it was told of and the last it was held. */
        int date = Integer.MIN_VALUE, told = Integer.MIN_VALUE, held = Integer.MIN_VALUE;
        /** By the piece's id: the very thing the player left, and what was arranged for it. */
        Map<String, String> goods = new HashMap<>();
        Map<String, Deal> deals = new HashMap<>();
        /** By player: what waits for them at the auctioneer's, what they owe the scammer (emeralds), and the last day they were seen with him. */
        Map<String, List<String>> kept = new HashMap<>();
        Map<String, Integer> debts = new HashMap<>(), seen = new HashMap<>();
        transient AuctionHouse live;

        AuctionHouse house() {
            if (live == null) live = house == null ? new AuctionHouse(tuning, PIECES, RANDOM) : AuctionHouse.restore(tuning, PIECES, house);
            return live;
        }
    }

    /** Saved with the world as JSON, by the village's bell. */
    static final class State {
        Map<String, Saved> villages = new HashMap<>();
    }

    static String json(State state) {
        state.villages.values().forEach(s -> s.house = s.house().snapshot());
        return Nbt.json(state);
    }

    private enum Stage { GATHER, SHOW, BID, REST }

    private record Later(long when, UUID who, java.util.function.Consumer<Villager> what) {}

    private static final class Session {
        final ServerLevel level;
        final ShopWorld.VillageEntry v;
        final Town.Place at;
        final Saved saved;
        final boolean forced;
        final List<UUID> people = new ArrayList<>();
        final Map<UUID, BlockPos> seats = new HashMap<>();
        /** Which neighbour is each of the lords of the core. */
        final Map<UUID, UUID> lords = new HashMap<>();
        final Map<UUID, Long> hands = new HashMap<>();
        final Map<UUID, Integer> swings = new HashMap<>();
        final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        Stage stage = Stage.GATHER;
        /** Until when those who were not in time may still come in. */
        long late;
        long since, next;
        int called, number, of;
        Lot lot;
        ItemStack stack = ItemStack.EMPTY;
        Bidding bidding;
        Deal deal;
        ItemEntity shown;
        /** Whom everybody looks at for a moment. */
        UUID looked;
        long lookFrom, lookUntil;
        /** What each will do in a moment: nobody does it at the same time as the rest (Marc, 31 Dec). */
        final List<Later> later = new ArrayList<>();

        Session(ServerLevel level, ShopWorld.VillageEntry v, Town.Place at, Saved saved, boolean forced) {
            this.level = level;
            this.v = v;
            this.at = at;
            this.saved = saved;
            this.forced = forced;
            this.since = level.getGameTime();
        }
    }

    private static final Map<BlockPos, Session> SESSIONS = new HashMap<>();

    /** Whether this villager is at an auction now. */
    static boolean isIn(UUID id) {
        for (Session s : SESSIONS.values()) if (s.people.contains(id)) return true;
        return false;
    }

    static Optional<Town.Place> theatre(ServerLevel level, ShopWorld.VillageEntry v) { return TownPlan.place(level, v.bell, "theatre"); }

    private static Saved saved(ServerLevel level, ShopWorld.VillageEntry v) {
        return ShopWorld.get(level).auctions.villages.computeIfAbsent(v.bell.toShortString(), k -> new Saved());
    }

    private static int date(ShopWorld.VillageEntry v) { return v.life.calendarDay(ShopService.today(v)); }

    private static int hour(ServerLevel level) { return (int) Math.floorMod(level.getDayTime(), 24000L); }

    private static BlockPos stage(Town.Place p) { return p.spot("stage", 10, 2, 5); }

    private static BlockPos door(Town.Place p) { return p.spot("door", 10, 0, 22); }

    /** Which way the stage is from the stalls. */
    private static Direction ahead(Town.Place p) { return p.facing("stage", Direction.SOUTH).getOpposite(); }

    // ---------------------------------------------------------------- once a second

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % 20 != 0) return;
        for (Session s : List.copyOf(SESSIONS.values())) if (s.level.getServer() != level.getServer()) SESSIONS.remove(s.v.bell);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            Town.Place at = theatre(level, v).orElse(null);
            if (at == null || at.design() == null) continue;
            Saved s = saved(level, v);
            live(world, s, date(v));
            BlockPos stage = stage(at);
            if (!Presence.ready(level, stage, 1)) continue;
            int hour = hour(level);
            boolean on = SESSIONS.containsKey(v.bell), near = Oddfolk.playerNear(level, stage, NEAR), about = near && hour >= ABOUT_FROM && hour < ABOUT_UNTIL && !Pillagers.occupied(v);
            person(level, v, AUCTIONEER, stage, at.facing("stage", Direction.SOUTH), about || on);
            if (!on) person(level, v, SCAMMER, corner(level, at), at.rotation().rotate(Direction.SOUTH), about);
            if (on) continue;
            boolean today = s.house().isToday() && s.held != s.date;
            if (today && hour < UNTIL && s.told != s.date && Oddfolk.playerNear(level, v.bell, TOLD)) {
                s.told = s.date;
                tell(level, v, TOLD, Component.translatable("busybusiness.auction.today", Regions.name(v), s.house().lots().size()));
            }
            if (today && near && hour >= FROM && hour < UNTIL && !Pillagers.occupied(v)) begin(level, v, at, false);
        }
    }

    /** The days that have gone by, at most a couple of months of them. */
    private static void live(ShopWorld world, Saved s, int date) {
        if (s.date == date) return;
        if (s.date != Integer.MIN_VALUE) {
            for (int d = Math.max(s.date, date - 60); d < date; d++) s.house().nextDay(RANDOM);
        }
        s.date = date;
        forget(s);
        world.setDirty();
    }

    /** What had been arranged for pieces that are no longer there. */
    private static void forget(Saved s) {
        var there = s.house().lots().stream().map(l -> l.id().toString()).toList();
        s.deals.keySet().retainAll(there);
        s.goods.keySet().retainAll(there);
    }

    /** One of the two in their place while they should be, and nobody there while they should not. */
    private static void person(ServerLevel level, ShopWorld.VillageEntry v, String kind, BlockPos where, Direction looks, boolean wanted) {
        UUID id = idOf(v, kind);
        Entity there = level.getEntity(id);
        if (!wanted) {
            if (Oddfolk.is(there, kind)) there.discard();
            return;
        }
        Villager mc;
        if (there instanceof Villager x) mc = x;
        else {
            if (there != null) return;
            mc = Oddfolk.stand(level, id, kind, Component.translatable("busybusiness." + kind + ".name"), where.getX() + 0.5, where.getY(), where.getZ() + 0.5);
            Oddfolk.turn(mc, looks.toYRot());
        }
        if (!mc.blockPosition().equals(where)) mc.setPos(where.getX() + 0.5, where.getY(), where.getZ() + 0.5);
        if (!SESSIONS.containsKey(v.bell)) Oddfolk.watch(level, mc, 7);
    }

    private static UUID idOf(ShopWorld.VillageEntry v, String kind) {
        return UUID.nameUUIDFromBytes((v.bell.toShortString() + "/" + kind).getBytes(StandardCharsets.UTF_8));
    }

    /** He is not let in: he waits by a corner of the front. */
    private static BlockPos corner(ServerLevel level, Town.Place at) {
        for (int[] c : new int[][] {{17, 22}, {3, 22}, {18, 23}, {2, 23}, {14, 22}}) {
            BlockPos p = at.at(c[0], 0, c[1]);
            for (int dy : new int[] {0, -1, 1}) {
                BlockPos q = CustomerVisits.standable(level, p.above(dy));
                if (q != null && Math.abs(q.getY() - p.getY()) <= 1) return q;
            }
        }
        return door(at);
    }

    private static void tell(ServerLevel level, ShopWorld.VillageEntry v, double reach, Component what) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.blockPosition().closerThan(v.bell, reach)) p.sendSystemMessage(what);
    }

    // ---------------------------------------------------------------- it begins

    /** Held now, whatever the day and the hour ({@code /busybusiness auction}). */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v) {
        Town.Place at = v.life == null ? null : theatre(level, v).orElse(null);
        if (at == null || at.design() == null || SESSIONS.containsKey(v.bell) || !Presence.ready(level, stage(at), 1)) return false;
        Saved s = saved(level, v);
        live(ShopWorld.get(level), s, date(v));
        for (int i = 0; i <= tuning.every() && s.house().lots().isEmpty(); i++) s.house().nextDay(RANDOM);
        person(level, v, AUCTIONEER, stage(at), at.facing("stage", Direction.SOUTH), true);
        return begin(level, v, at, true);
    }

    private static boolean begin(ServerLevel level, ShopWorld.VillageEntry v, Town.Place at, boolean forced) {
        Saved saved = saved(level, v);
        Session s = new Session(level, v, at, saved, forced);
        BlockPos stage = stage(at);
        List<Villager> free = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (level.getEntity(p.id()) instanceof Villager mc && mc.blockPosition().closerThan(stage, LIVE_NEAR) && Rounds.isAvailable(v, mc)) free.add(mc);
        }
        free.sort(Comparator.comparingDouble(mc -> mc.blockPosition().distSqr(stage)));
        List<BlockPos> stalls = new ArrayList<>();
        for (int[] c : at.design().pews()) stalls.add(at.at(c[0], c[1], c[2]));
        // One place in each row by the aisle is left for whoever comes to bid.
        List<BlockPos> places = new ArrayList<>(stalls);
        places.removeIf(p -> stalls.indexOf(p) % 10 == 4 || stalls.indexOf(p) % 10 == 5 || Town.isTaken(level, p));
        if (free.size() < FEWEST || places.isEmpty()) return false;
        for (Villager mc : free.subList(0, Math.min(places.size(), free.size()))) {
            Rounds.callAway(mc);
            // From a bedroom upstairs at the other end of the avenue, they would not find the way.
            var far = mc.getAttribute(Attributes.FOLLOW_RANGE);
            if (far != null) far.addOrUpdateTransientModifier(FAR);
            s.seats.put(mc.getUUID(), places.get(s.people.size()));
            s.people.add(mc.getUUID());
        }
        s.of = saved.house().lots().size();
        SESSIONS.put(v.bell, s);
        hide(s);
        Ambience.strike(level, v.bell, 3);
        tell(level, v, TOLD, Component.translatable("busybusiness.auction.gather"));
        return true;
    }

    private static List<ServerPlayer> audience(Session s) {
        BlockPos stage = stage(s.at);
        return s.level.players().stream().filter(p -> !p.isSpectator() && p.blockPosition().closerThan(stage, HEARD)).toList();
    }

    private static Optional<Villager> auctioneer(Session s) { return s.level.getEntity(idOf(s.v, AUCTIONEER)) instanceof Villager x ? Optional.of(x) : Optional.empty(); }

    private static void says(Session s, Component what) {
        auctioneer(s).ifPresent(x -> {
            Gestures.play(s.level, x, Gesture.TALK, 40);
            Ambience.say(s.level, x, 0.8f);
        });
        audience(s).forEach(p -> Oddfolk.say(p, Component.translatable("busybusiness.auctioneer.name"), what));
    }

    private static void sound(Session s, SoundEvent sound, float volume, float pitch) {
        s.level.playSound(null, stage(s.at), sound, SoundSource.NEUTRAL, volume, pitch);
    }

    private static void next(Session s, Stage stage) {
        s.stage = stage;
        s.since = s.level.getGameTime();
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (Session s : List.copyOf(SESSIONS.values())) {
            if (s.level != level) continue;
            if (world.villages.get(s.v.bell) != s.v || s.v.life == null || interrupted(s)) {
                end(s, false);
                continue;
            }
            if (s.stage != Stage.GATHER) attend(s);
            doLater(s);
            switch (s.stage) {
                case GATHER -> gather(s);
                case SHOW -> show(s);
                case BID -> bid(s);
                case REST -> { if (level.getGameTime() - s.since > REST) nextLot(s); }
            }
            if (SESSIONS.get(s.v.bell) == s) bar(s);
        }
    }

    /** Pillagers, somebody hurt, nobody to see it, or the day is over. */
    private static boolean interrupted(Session s) {
        s.people.removeIf(id -> !(s.level.getEntity(id) instanceof Villager mc) || !mc.isAlive());
        return s.people.isEmpty() || Pillagers.occupied(s.v) || s.level.isRaided(s.v.bell) || !s.forced && hour(s.level) >= DUSK
                || !Oddfolk.playerNear(s.level, stage(s.at), NEAR * 1.5)
                || s.people.stream().anyMatch(id -> s.level.getEntity(id) instanceof Villager mc && mc.hurtTime > 0 && mc.getLastHurtByMob() != null);
    }

    /** Through the door and into their stall. */
    private static void gather(Session s) {
        long t = s.level.getGameTime() - s.since;
        int there = 0;
        for (UUID id : List.copyOf(s.people)) if (s.level.getEntity(id) instanceof Villager mc && come(s, mc)) there++;
        if (t < COME_LEAST || there < s.people.size() && t < (there * 4 >= s.people.size() * 3 ? COME_ENOUGH : COME_MOST)) return;
        BusyBusiness.LOGGER.info("The auction begins with {} in the stalls after {} ticks, and {} on their way", there, t, s.people.size() - there);
        if (there < FEWEST) {
            end(s, false);
            return;
        }
        // The lords are always the same neighbours, as long as they come in time.
        List<UUID> who = s.people.stream().filter(id -> s.level.getEntity(id) instanceof Villager mc && mc.isPassenger()).sorted().toList();
        s.late = s.level.getGameTime() + LATE;
        int i = 0;
        for (UUID lord : s.saved.house().lords().keySet().stream().sorted().toList()) if (i < who.size()) s.lords.put(lord, who.get(i++));
        says(s, Component.translatable("busybusiness.auction.welcome", s.of));
        audience(s).forEach(p -> p.sendSystemMessage(Component.translatable("busybusiness.auction.how")));
        next(s, Stage.REST);
        s.since -= REST / 3;
    }

    /** Through the door and into their stall, looking at the stage; true once they sit. */
    private static boolean come(Session s, Villager mc) {
        BlockPos door = door(s.at), seat = s.seats.get(mc.getUUID());
        if (mc.isPassenger() && mc.position().closerThan(Vec3.atCenterOf(seat), 1.5)) {
            look(s, mc);
            return true;
        }
        Rites.own(s.level, mc);
        Vec3 before = Vec3.atBottomCenterOf(seat.relative(ahead(s.at)));
        if (!s.at.inside().isInside(mc.blockPosition()) && !mc.blockPosition().closerThan(door, 5)) Rites.go(s.level, mc, Vec3.atBottomCenterOf(door), 0.6, 100);
        else if (mc.position().closerThan(before, 0.8) || mc.position().closerThan(Vec3.atBottomCenterOf(seat), SIT_FROM)) {
            mc.getNavigation().stop();
            Town.sit(s.level, mc, seat, ahead(s.at), STALL);
        } else {
            // Down the aisle to their row and along it, never over the backs of the stalls.
            boolean alongX = ahead(s.at).getAxis() == Direction.Axis.X;
            Vec3 middle = Vec3.atBottomCenterOf(stage(s.at));
            boolean inRow = Math.abs(alongX ? mc.getX() - before.x : mc.getZ() - before.z) < 0.7;
            Rites.go(s.level, mc, inRow ? before : alongX ? new Vec3(before.x, before.y, middle.z) : new Vec3(middle.x, before.y, before.z), 0.5, 40);
        }
        return false;
    }

    /**
     * Each at their own pace (Marc, 31 Dec: they all turned at once, and then stood still). Most turn to whoever has just
     * bid, some at once and some late, and one or another does not care; the rest of the time their eyes wander.
     */
    private static void look(Session s, Villager mc) {
        long now = s.level.getGameTime();
        int own = mc.getUUID().hashCode() * 0x9E3779B9 >>> 8;
        int each = 45 + own % 60; // how long they look at one thing
        long turn = (now + own % 997) / each;
        int now1 = new java.util.Random(own * 31L + turn).nextInt(1000), about = new java.util.Random(own * 17L + s.lookFrom).nextInt(1000);
        Vec3 eyes = mc.getEyePosition(), to = null;
        float speed = 4 + now1 % 7;
        if (s.looked != null && !s.looked.equals(mc.getUUID()) && about % 5 != 0
                && now >= s.lookFrom + 3 + about % 22 && now < s.lookUntil + 5 + about % 35) {
            Entity whom = s.level.getEntity(s.looked);
            if (whom != null) {
                to = whom.getEyePosition();
                speed = 6 + about % 11;
            }
        }
        if (to == null) {
            Vec3 ahead = Vec3.atLowerCornerOf(ahead(s.at).getNormal()), aside = new Vec3(-ahead.z, 0, ahead.x);
            if (now1 < 420) to = Vec3.atCenterOf(stage(s.at)).add(0, 1, 0);
            else if (now1 < 620 && s.shown != null && s.shown.isAlive()) to = s.shown.position();
            else if (now1 < 780) to = eyes.add(ahead.scale(1.5)).add(aside.scale(now1 % 2 == 0 ? 2 : -2)); // to the neighbour
            else if (now1 < 880) to = eyes.add(ahead.scale(2)).add(0, -1.6, 0); // their lap
            else to = eyes.add(ahead.scale(4)).add(aside.scale(now1 % 5 - 2)).add(0, now1 % 3 - 0.5, 0);
        }
        mc.getLookControl().setLookAt(to.x, to.y, to.z, speed, speed);
        // Now and then a hand moves too.
        if ((now + own) % each == 0 && RANDOM.nextInt(7) == 0 && s.stage != Stage.GATHER) {
            Gesture g = switch (RANDOM.nextInt(4)) { case 0 -> Gesture.SCRATCH; case 1 -> Gesture.SHRUG; default -> Gesture.TALK; };
            Gestures.play(s.level, mc, g, 25 + RANDOM.nextInt(30));
        }
    }

    /** So many of each hundred of those seated do this, each when it comes to them. */
    private static void some(Session s, int ofHundred, int within, java.util.function.Consumer<Villager> what) {
        for (UUID id : s.people) if (RANDOM.nextInt(100) < ofHundred) s.later.add(new Later(s.level.getGameTime() + 2 + RANDOM.nextInt(within), id, what));
    }

    private static void doLater(Session s) {
        long now = s.level.getGameTime();
        List<Later> due = s.later.stream().filter(x -> x.when <= now).toList();
        s.later.removeAll(due);
        for (Later x : due) if (s.level.getEntity(x.who) instanceof Villager mc && mc.isAlive()) x.what.accept(mc);
    }

    /** Somebody has it: some laugh, some talk about it, some shrug and some do nothing. */
    private static void react(Session s, Villager mc) {
        Gesture g = switch (RANDOM.nextInt(6)) { case 0, 1 -> Gesture.LAUGH; case 2, 3 -> Gesture.TALK; case 4 -> Gesture.POINT; default -> Gesture.SHRUG; };
        Gestures.play(s.level, mc, g, 20 + RANDOM.nextInt(30));
        if (g == Gesture.LAUGH) s.level.playSound(null, mc, SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.5f, 0.85f + RANDOM.nextFloat() * 0.35f);
    }

    private static void lookAt(Session s, UUID whom, int ticks) {
        s.looked = whom;
        s.lookFrom = s.level.getGameTime();
        s.lookUntil = s.level.getGameTime() + ticks;
    }

    /** Those seated look on; whoever was not in time comes in meanwhile, or gives up. */
    private static void attend(Session s) {
        for (UUID id : List.copyOf(s.people)) {
            if (!(s.level.getEntity(id) instanceof Villager mc)) continue;
            if (come(s, mc) || s.level.getGameTime() < s.late) continue;
            if (s.at.inside().isInside(mc.blockPosition())) { // caught between two rows, a step away
                Town.sit(s.level, mc, s.seats.get(id), ahead(s.at), STALL);
                continue;
            }
            BusyBusiness.LOGGER.info("{} does not get to the auction: at {}, their stall at {}", mc.getName().getString(), mc.blockPosition().subtract(s.v.bell).toShortString(),
                    s.seats.get(id).subtract(s.v.bell).toShortString());
            leave(s, mc);
        }
    }

    // ---------------------------------------------------------------- one piece after another

    private static void nextLot(Session s) {
        List<Lot> left = s.saved.house().lots();
        if (left.isEmpty()) {
            end(s, true);
            return;
        }
        s.lot = left.get(0);
        s.number++;
        s.stack = stackOf(s.level, s.saved, s.lot);
        s.deal = s.saved.deals.get(s.lot.id().toString());
        s.bidding = null;
        s.called = 0;
        BlockPos on = s.at.spot("lot", 12, 3, 5);
        s.shown = new ItemEntity(s.level, on.getX() + 0.5, on.getY() + 0.1, on.getZ() + 0.5, s.stack.copy(), 0, 0, 0);
        s.shown.setNoGravity(true);
        s.shown.setNeverPickUp();
        s.shown.setUnlimitedLifetime();
        s.shown.setInvulnerable(true);
        s.shown.getPersistentData().putString(Oddfolk.TAG, SHOWN);
        s.level.addFreshEntity(s.shown);
        sound(s, SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1);
        long opens = s.lot.least() > 0 ? s.lot.least() : tuning.opensAt(s.lot.piece());
        says(s, Component.translatable(s.lot.seller() == null ? "busybusiness.auction.lot" : "busybusiness.auction.lot.of", s.number, s.of, name(s.level, s.stack),
                emeralds(opens), s.lot.seller() == null ? "" : playerName(s.level, s.lot.seller())));
        next(s, Stage.SHOW);
    }

    private static void show(Session s) {
        long t = s.level.getGameTime() - s.since;
        if (t == SHOW / 2 && s.deal != null) enters(s);
        if (t < SHOW) return;
        s.bidding = s.saved.house().open(s.lot, s.deal == null ? null : s.deal.trick, s.deal == null ? 0 : s.deal.falseTo, RANDOM);
        s.next = s.level.getGameTime() + THINK;
        next(s, Stage.BID);
    }

    private static void bid(Session s) {
        long now = s.level.getGameTime();
        for (ServerPlayer p : audience(s)) if (raised(s, p)) hand(s, p);
        if (s.deal != null && s.deal.trick == Trick.SCENE) scene(s, now);
        if (now < s.next) return;
        Optional<UUID> who = s.called > 0 && RANDOM.nextInt(3) > 0 && s.bidding.leader().isPresent() ? Optional.empty() : s.bidding.next(RANDOM);
        if (who.isPresent()) {
            s.called = 0;
            s.next = now + THINK + RANDOM.nextInt(THINK_MORE);
            Entity body = Bidding.SCAMMER.equals(who.get()) ? s.level.getEntity(idOf(s.v, SCAMMER)) : s.level.getEntity(s.lords.getOrDefault(who.get(), who.get()));
            if (body instanceof Villager mc) {
                Gestures.play(s.level, mc, Gesture.WAVE, 16 + RANDOM.nextInt(18));
                Ambience.say(s.level, mc, 0.9f);
                lookAt(s, mc.getUUID(), 24);
            }
            sound(s, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1.2f);
            return;
        }
        s.called++;
        s.next = now + CALL;
        if (s.called < 3) {
            says(s, Component.translatable("busybusiness.auction.going." + s.called, s.bidding.leader().isPresent() ? emeralds(s.bidding.price()) : emeralds(s.bidding.asks())));
            return;
        }
        // Nobody was given the time to think again: once more round the stalls before the hammer.
        if (s.bidding.next(RANDOM).isPresent()) {
            s.called = 0;
            return;
        }
        hammer(s);
    }

    // ---------------------------------------------------------------- a player's hand

    /** Whether they have just raised it: the arm goes up with the left button. */
    private static boolean raised(Session s, ServerPlayer p) {
        int now = p.swinging ? p.swingTime : Integer.MAX_VALUE, before = s.swings.getOrDefault(p.getUUID(), Integer.MAX_VALUE);
        s.swings.put(p.getUUID(), now);
        if (!p.swinging || before != Integer.MAX_VALUE && now >= before) return false;
        if (!isSeated(s, p) || p.getVehicle().tickCount < SETTLE) return false;
        long t = s.level.getGameTime();
        if (t - s.hands.getOrDefault(p.getUUID(), -100L) < HAND) return false;
        s.hands.put(p.getUUID(), t);
        return true;
    }

    private static boolean isSeated(Session s, ServerPlayer p) { return p.getVehicle() != null && p.getVehicle().getTags().contains(Town.SEAT) && s.at.inside().isInside(p.getVehicle().blockPosition()); }

    private static int purse(ServerPlayer p) { return p.getAbilities().instabuild ? 100000 : p.getInventory().countItem(Items.EMERALD); }

    /** A player bids. */
    private static void hand(Session s, ServerPlayer p) {
        UUID me = p.getUUID();
        String no = s.saved.house().isBanned(me) ? "banned" : me.equals(s.lot.seller()) ? "own" : me.equals(s.bidding.leader().orElse(null)) ? "leading"
                : purse(p) < emeralds(s.bidding.asks()) ? "poor" : null;
        if (no != null || !s.bidding.bid(me, Money.emeralds(purse(p)))) {
            p.displayClientMessage(Component.translatable("busybusiness.auction.no." + (no == null ? "poor" : no), emeralds(s.bidding.asks())), true);
            return;
        }
        s.called = 0;
        s.next = s.level.getGameTime() + THINK + RANDOM.nextInt(THINK_MORE);
        lookAt(s, me, 30);
        sound(s, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1.4f);
    }

    /** Above, what is on sale, for how much and whose it is now; below, what the next hand means. */
    private static void bar(Session s) {
        List<ServerPlayer> here = s.stage == Stage.GATHER ? List.of() : audience(s);
        for (ServerPlayer p : List.copyOf(s.bar.getPlayers())) if (!here.contains(p)) s.bar.removePlayer(p);
        here.forEach(s.bar::addPlayer);
        if (s.lot == null || here.isEmpty()) {
            s.bar.setVisible(false);
            return;
        }
        s.bar.setVisible(s.stage != Stage.REST);
        Component what = name(s.level, s.stack);
        long now = s.level.getGameTime();
        if (s.bidding == null) {
            s.bar.setName(Component.translatable("busybusiness.auction.bar.soon", what));
            s.bar.setProgress(1);
            return;
        }
        s.bar.setName(s.bidding.leader().isEmpty() ? Component.translatable("busybusiness.auction.bar.opens", what, emeralds(s.bidding.asks()))
                : Component.translatable("busybusiness.auction.bar", what, emeralds(s.bidding.price()), whoIs(s, s.bidding.leader().get())));
        s.bar.setProgress(Math.clamp((3 - s.called) / 3f, 0f, 1f));
        s.bar.setColor(s.called >= 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
        if (s.stage != Stage.BID || now % 10 != 0) return;
        for (ServerPlayer p : here) {
            if (now - s.hands.getOrDefault(p.getUUID(), -100L) < 30 && !p.getUUID().equals(s.bidding.leader().orElse(null))) continue; // the answer to their hand stays a moment
            String key = s.saved.house().isBanned(p.getUUID()) ? "no.banned" : p.getUUID().equals(s.lot.seller()) ? "no.own" : p.getUUID().equals(s.bidding.leader().orElse(null)) ? "yours"
                    : isSeated(s, p) ? "hint" : "sit";
            p.displayClientMessage(Component.translatable("busybusiness.auction." + key, emeralds(s.bidding.asks()), purse(p)), true);
        }
    }

    private static Component whoIs(Session s, UUID who) {
        if (Bidding.SCAMMER.equals(who)) return Component.translatable("busybusiness.auction.stranger");
        if (s.lords.containsKey(who)) return Component.literal(Crimes.nameOf(s.v, s.lords.get(who)));
        return s.saved.house().lords().containsKey(who) ? Component.translatable("busybusiness.auction.box") : Component.literal(playerName(s.level, who));
    }

    private static String playerName(ServerLevel level, UUID id) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
        if (p != null) return p.getGameProfile().getName();
        var cache = level.getServer().getProfileCache();
        return cache == null ? "?" : cache.get(id).map(com.mojang.authlib.GameProfile::getName).orElse("?");
    }

    // ---------------------------------------------------------------- the hammer

    private static void hammer(Session s) {
        AuctionHouse house = s.saved.house();
        Lot lot = s.lot;
        UUID by = s.deal == null ? null : s.deal.player, seller = lot.seller();
        AuctionHouse.Outcome o = house.close(s.bidding, s.deal == null ? null : s.deal.trick, by, RANDOM);
        UUID cheat = lot.copy() ? seller : by;
        s.saved.deals.remove(lot.id().toString());
        s.saved.goods.remove(lot.id().toString());
        sound(s, SoundEvents.WOOD_PLACE, 2, 0.6f);
        if (s.shown != null) s.shown.discard();
        int price = emeralds(o.price()), hisPart = o.toScammer() <= 0 ? 0 : Math.max(1, emeralds(o.toScammer()));
        ServerPlayer buyer = o.buyer() == null ? null : s.level.getServer().getPlayerList().getPlayer(o.buyer());
        boolean lord = o.buyer() != null && house.lords().containsKey(o.buyer());
        if (o.caught()) {
            caught(s, cheat, o.fame());
            if (seller != null && !lot.copy()) keep(s, seller, s.stack); // the thing itself is good
        } else if (o.buyer() == null) {
            says(s, Component.translatable("busybusiness.auction.unsold", name(s.level, s.stack)));
            if (seller != null && !lot.copy()) keep(s, seller, s.stack);
        } else if (!lord && (buyer == null || purse(buyer) < price)) {
            // They bid with what they no longer have.
            hisPart = 0;
            says(s, Component.translatable("busybusiness.auction.no_money", whoIs(s, o.buyer())));
            if (seller != null && !lot.copy()) keep(s, seller, s.stack);
        } else {
            says(s, Component.translatable("busybusiness.auction.sold", name(s.level, s.stack), price, whoIs(s, o.buyer())));
            some(s, 55, 50, mc -> react(s, mc));
            if (buyer != null && !lord) {
                pay(buyer, price);
                keep(s, o.buyer(), s.stack);
            }
            if (seller != null) {
                int gets = emeralds(o.toSeller());
                keep(s, seller, new ItemStack(Items.EMERALD, gets));
                if (s.level.getPlayerByUUID(seller) instanceof ServerPlayer p) p.sendSystemMessage(Component.translatable("busybusiness.auction.yours_sold", gets, price - gets));
            }
        }
        if (cheat != null && hisPart > 0) owes(s, cheat, hisPart);
        exits(s);
        ShopWorld.get(s.level).setDirty();
        next(s, Stage.REST);
    }

    /** Everybody turns on them: out for some weeks, and it is talked about. */
    private static void caught(Session s, UUID cheat, double fame) {
        // Something of their own may be waiting its turn: it does not go up, but it is theirs.
        Lot own = own(s.saved.house(), cheat);
        if (own != null) {
            if (!own.copy()) keep(s, cheat, stackOf(s.level, s.saved, own));
            s.saved.house().withdraw(cheat);
            forget(s.saved);
        }
        says(s, Component.translatable("busybusiness.auction.caught." + (s.lot.copy() ? "copy" : "trick"), playerName(s.level, cheat)));
        sound(s, SoundEvents.VILLAGER_NO, 2, 0.8f);
        some(s, 85, 40, mc -> {
            mc.setUnhappyCounter(40);
            s.level.broadcastEntityEvent(mc, (byte) 13);
            if (RANDOM.nextInt(3) == 0) Gestures.play(s.level, mc, Gesture.POINT, 25 + RANDOM.nextInt(25));
        });
        lookAt(s, cheat, REST);
        s.v.life.standing().deed(ShopService.today(s.v), cheat, s.people, fame);
        if (s.level.getPlayerByUUID(cheat) instanceof ServerPlayer p) p.sendSystemMessage(Component.translatable("busybusiness.auction.out", tuning.banned()));
        s.of = s.number + s.saved.house().lots().size();
    }

    private static void pay(ServerPlayer p, int emeralds) {
        if (p.getAbilities().instabuild || emeralds <= 0) return;
        p.getInventory().clearOrCountMatchingItems(x -> x.is(Items.EMERALD), emeralds, p.inventoryMenu.getCraftSlots());
    }

    /** What the scammer is owed: from what they carry, and what is missing is written down. */
    private static void owes(Session s, UUID player, int emeralds) {
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(player);
        int now = p == null ? 0 : Math.min(emeralds, purse(p));
        if (p != null) {
            pay(p, now);
            Oddfolk.say(p, Component.translatable("busybusiness.scammer.name"), Component.translatable("busybusiness.scammer.my_part", emeralds));
        }
        if (now < emeralds) s.saved.debts.merge(player.toString(), emeralds - now, Integer::sum);
    }

    /** Theirs: in the hand if they are here; if not, the auctioneer keeps it. */
    private static void keep(Session s, UUID player, ItemStack stack) {
        if (stack.isEmpty()) return;
        // More than one stack of emeralds could not be written down.
        for (int most = stack.getMaxStackSize(); stack.getCount() > most; stack = stack.copyWithCount(stack.getCount() - most)) keep(s, player, stack.copyWithCount(most));
        if (s.level.getPlayerByUUID(player) instanceof ServerPlayer p && p.isAlive() && p.blockPosition().closerThan(stage(s.at), HEARD)) Oddfolk.give(p, stack.copy());
        else s.saved.kept.computeIfAbsent(player.toString(), k -> new ArrayList<>()).add(write(s.level, stack));
    }

    // ---------------------------------------------------------------- the end

    private static void leave(Session s, Villager mc) {
        s.people.remove(mc.getUUID());
        Town.getUp(mc);
        var far = mc.getAttribute(Attributes.FOLLOW_RANGE);
        if (far != null) far.removeModifier(FAR.id());
        Rites.free(s.level, mc);
    }

    /** @param whole whether every piece has been up; if not, what is left goes up again today, if there is time */
    private static void end(Session s, boolean whole) {
        SESSIONS.remove(s.v.bell);
        if (!whole) {
            BusyBusiness.LOGGER.info("The auction is cut short at {} after {} ticks: {} people, the village still there {}, pillagers {}, raid {}, hour {}, player near {}, hurt {}", s.stage, s.level.getGameTime() - s.since, s.people.size(),
                    ShopWorld.get(s.level).villages.get(s.v.bell) == s.v, Pillagers.occupied(s.v), s.level.isRaided(s.v.bell), hour(s.level), Oddfolk.playerNear(s.level, stage(s.at), NEAR * 1.5),
                    s.people.stream().map(s.level::getEntity).filter(e -> e instanceof Villager mc && mc.hurtTime > 0).map(e -> e.getName().getString() + " by " + ((Villager) e).getLastHurtByMob()).toList());
        }
        for (UUID id : List.copyOf(s.people)) if (s.level.getEntity(id) instanceof Villager mc) leave(s, mc);
        if (s.shown != null) s.shown.discard();
        s.bar.removeAllPlayers();
        hide(s);
        if (whole) {
            if (!s.forced) s.saved.held = s.saved.date;
            says(s, Component.translatable("busybusiness.auction.over"));
        } else if (s.stage != Stage.GATHER) tell(s.level, s.v, TOLD, Component.translatable("busybusiness.auction.cut"));
        ShopWorld.get(s.level).setDirty();
    }

    // ---------------------------------------------------------------- the scammer at work

    private static Optional<Villager> scammer(Session s) { return s.level.getEntity(idOf(s.v, SCAMMER)) instanceof Villager x ? Optional.of(x) : Optional.empty(); }

    private static void hide(Session s) { scammer(s).ifPresent(Entity::discard); }

    /** For a false bid he slips in at the back; for a scene, he walks down the aisle. */
    private static void enters(Session s) {
        if (s.deal.trick == Trick.FORGERY) return;
        boolean scene = s.deal.trick == Trick.SCENE;
        BlockPos at = scene ? s.at.at(10, 1, 11) : s.at.at(10, 1, 16);
        person(s.level, s.v, SCAMMER, at, ahead(s.at), true);
        scammer(s).ifPresent(x -> x.setCustomName(Component.translatable(scene ? "busybusiness.scammer.name" : "busybusiness.auction.stranger")));
    }

    private static void scene(Session s, long now) {
        Villager him = scammer(s).orElse(null);
        if (him == null) return;
        long t = now - s.since;
        lookAt(s, him.getUUID(), 40);
        Oddfolk.turn(him, him.getYRot() + (t % 40 < 20 ? 9 : -9));
        Gestures.hold(s.level, him, t % 200 < 100 ? Gesture.SHRUG : Gesture.POINT);
        if (t % 70 != 0) return;
        Ambience.say(s.level, him, 1.4f);
        s.level.sendParticles(ParticleTypes.ANGRY_VILLAGER, him.getX(), him.getY() + 2.1, him.getZ(), 3, 0.4, 0.2, 0.4, 0);
        audience(s).forEach(p -> Oddfolk.say(p, him.getCustomName(), Component.translatable("busybusiness.scammer.scene." + (1 + t / 70 % 4))));
    }

    private static void exits(Session s) { if (s.deal != null) scammer(s).ifPresent(x -> Oddfolk.vanish(s.level, x)); }

    // ---------------------------------------------------------------- talking with the auctioneer

    static void talk(ServerLevel level, ServerPlayer player, Entity target, String kind) {
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.values().stream().filter(x -> x.life != null && idOf(x, kind).equals(target.getUUID())).findFirst().orElse(null);
        if (v == null) return;
        if (kind.equals(SCAMMER)) scammer(level, player, v, target);
        else auctioneer(level, player, v);
    }

    private static final Component HOUSE = Component.translatable("busybusiness.auctioneer.name"), HIM = Component.translatable("busybusiness.scammer.name");

    private static void auctioneer(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        Saved s = saved(level, v);
        AuctionHouse house = s.house();
        UUID me = player.getUUID();
        List<String> kept = s.kept.remove(me.toString());
        if (kept != null) {
            for (String k : kept) Oddfolk.give(player, read(level, k));
            Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.kept"));
            ShopWorld.get(level).setDirty();
        }
        if (house.isBanned(me)) {
            Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.banned"));
            return;
        }
        if (SESSIONS.containsKey(v.bell)) {
            Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.busy"));
            return;
        }
        Lot mine = own(house, me);
        Piece piece = pieceOf(player.getMainHandItem()).orElse(null);
        Oddfolk.say(player, HOUSE, house.isToday() && s.held != s.date && hour(level) < UNTIL ? Component.translatable("busybusiness.auctioneer.today")
                : Component.translatable("busybusiness.auctioneer.next", house.daysToNext() == 0 ? tuning.every() : house.daysToNext()));
        for (Lot l : house.lots()) {
            player.sendSystemMessage(Component.translatable("busybusiness.auctioneer.lot", name(level, stackOf(level, s, l)), emeralds(l.least() > 0 ? l.least() : tuning.opensAt(l.piece()))));
        }
        if (mine != null) {
            Oddfolk.options(player, List.of(option("back", Component.translatable("busybusiness.auctioneer.back"), Component.translatable("busybusiness.auctioneer.back.hint"))));
        } else if (piece != null) {
            Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.sell", player.getMainHandItem().getHoverName(), Math.round(tuning.fee() * 100)));
            Oddfolk.options(player, List.of(
                    option("sell 0", Component.translatable("busybusiness.auctioneer.any", emeralds(tuning.opensAt(piece))), Component.translatable("busybusiness.auctioneer.any.hint")),
                    option("sell 1", Component.translatable("busybusiness.auctioneer.least", emeralds(piece.value())), Component.translatable("busybusiness.auctioneer.least.hint"))));
        } else {
            MutableComponent all = Component.empty();
            for (Piece p : PIECES) (all.getSiblings().isEmpty() ? all : all.append(", ")).append(new ItemStack(ShopService.item(p.good())).getHoverName());
            Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.bring", all));
        }
    }

    private static Lot own(AuctionHouse house, UUID player) { return house.lots().stream().filter(l -> player.equals(l.seller())).findFirst().orElse(null); }

    private static Optional<Piece> pieceOf(ItemStack stack) {
        return stack.isEmpty() ? Optional.empty() : PIECES.stream().filter(p -> stack.is(ShopService.item(p.good()))).findFirst();
    }

    private static MutableComponent option(String what, Component text, Component hint) { return Oddfolk.option(COMMAND + " " + what, text, hint); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("what", StringArgumentType.word())
                .executes(ctx -> choose(ctx, 0)).then(Commands.argument("which", IntegerArgumentType.integer(0, 1000))
                        .executes(ctx -> choose(ctx, IntegerArgumentType.getInteger(ctx, "which"))))));
    }

    private static int choose(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, int which) throws CommandSyntaxException {
        return choose(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "what"), which) ? 1 : 0;
    }

    /** What a player answers to either of the two. Public for the game tests. */
    public static boolean choose(ServerPlayer player, String what, int which) {
        ServerLevel level = player.serverLevel();
        boolean house = what.equals("sell") || what.equals("back");
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null || !v.bell.closerThan(player.blockPosition(), 200)) continue;
            if (!(level.getEntity(idOf(v, house ? AUCTIONEER : SCAMMER)) instanceof Villager x) || x.distanceTo(player) > REACH || SESSIONS.containsKey(v.bell)) continue;
            Saved s = saved(level, v);
            boolean done = house ? leaves(level, player, s, what, which) : arranges(level, player, v, s, what, which);
            if (done) ShopWorld.get(level).setDirty();
            return done;
        }
        return false;
    }

    private static boolean leaves(ServerLevel level, ServerPlayer player, Saved s, String what, int which) {
        AuctionHouse house = s.house();
        UUID me = player.getUUID();
        if (what.equals("back")) {
            Lot mine = own(house, me);
            if (mine == null) return false;
            ItemStack back = mine.copy() ? ItemStack.EMPTY : stackOf(level, s, mine);
            house.withdraw(me);
            forget(s);
            if (!back.isEmpty()) Oddfolk.give(player, back);
            Oddfolk.say(player, HOUSE, Component.translatable(mine.copy() ? "busybusiness.auctioneer.withdrawn.copy" : "busybusiness.auctioneer.withdrawn"));
            return true;
        }
        ItemStack held = player.getMainHandItem();
        Piece piece = pieceOf(held).orElse(null);
        if (piece == null) return false;
        Lot lot = house.consign(me, piece, which == 0 ? 0 : piece.value(), false, RANDOM).orElse(null);
        if (lot == null) return false;
        s.goods.put(lot.id().toString(), write(level, held.copyWithCount(1)));
        held.shrink(1);
        Oddfolk.say(player, HOUSE, Component.translatable("busybusiness.auctioneer.taken"));
        return true;
    }

    // ---------------------------------------------------------------- talking with the scammer

    private static void scammer(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Entity him) {
        Saved s = saved(level, v);
        AuctionHouse house = s.house();
        UUID me = player.getUUID();
        if (SESSIONS.containsKey(v.bell)) return;
        frowned(level, player, v, s, him);
        int debt = s.debts.getOrDefault(me.toString(), 0);
        if (debt > 0) {
            Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.debt", debt));
            Oddfolk.options(player, List.of(option("pay", Component.translatable("busybusiness.scammer.pay", debt), Component.translatable("busybusiness.scammer.pay.hint"))));
            return;
        }
        if (house.isBanned(me)) {
            Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.banned"));
            return;
        }
        Lot mine = own(house, me);
        if (mine != null && mine.copy() || s.deals.values().stream().anyMatch(d -> me.equals(d.player))) {
            Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.arranged"));
            return;
        }
        Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.hello", Math.round(tuning.share() * 100)));
        List<MutableComponent> options = new ArrayList<>();
        for (Trick t : Trick.values()) {
            String key = t.name().toLowerCase(java.util.Locale.ROOT);
            options.add(option(key, Component.translatable("busybusiness.scammer." + key), Component.translatable("busybusiness.scammer." + key + ".hint", percent(house.risk(me, t)))));
        }
        Oddfolk.options(player, options);
    }

    private static int percent(double x) { return (int) Math.round(x * 100); }

    /** Just being seen with him does no good, once a day. */
    private static void frowned(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Saved s, Entity him) {
        if (Integer.valueOf(s.date).equals(s.seen.get(player.getUUID().toString()))) return;
        List<UUID> saw = level.getEntitiesOfClass(Villager.class, him.getBoundingBox().inflate(SAW), mc -> mc.isAlive() && !mc.isBaby() && !mc.isSleeping()
                && v.life.person(mc.getUUID()).isPresent() && mc.hasLineOfSight(player)).stream().map(Entity::getUUID).toList();
        if (saw.isEmpty()) return;
        s.seen.put(player.getUUID().toString(), s.date);
        v.life.standing().deed(ShopService.today(v), player.getUUID(), saw, tuning.talked());
        player.sendSystemMessage(Component.translatable("busybusiness.scammer.seen", Crimes.nameOf(v, saw.get(0))));
        ShopWorld.get(level).setDirty();
    }

    private static boolean arranges(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Saved s, String what, int which) {
        AuctionHouse house = s.house();
        UUID me = player.getUUID();
        if (what.equals("pay")) {
            int debt = s.debts.getOrDefault(me.toString(), 0);
            if (debt <= 0 || purse(player) < debt) {
                player.displayClientMessage(Component.translatable("busybusiness.scammer.short", debt), true);
                return false;
            }
            pay(player, debt);
            s.debts.remove(me.toString());
            Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.paid"));
            return true;
        }
        Lot mine = own(house, me);
        if (house.isBanned(me) || s.debts.containsKey(me.toString()) || mine != null && mine.copy() || s.deals.values().stream().anyMatch(d -> me.equals(d.player))) return false;
        List<MutableComponent> options = new ArrayList<>();
        switch (what) {
            case "false_bid" -> {
                if (mine == null) {
                    Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.false_bid.first"));
                    return false;
                }
                if (which > 0 && FALSE_TO.contains(which)) return deal(player, s, mine, Trick.FALSE_BID, mine.piece().value() * which / 100);
                Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.false_bid.how"));
                for (int to : FALSE_TO) options.add(option("false_bid " + to, Component.translatable("busybusiness.scammer.false_bid.to", emeralds(mine.piece().value() * to / 100)),
                        Component.translatable("busybusiness.scammer.false_bid.to.hint")));
            }
            case "forgery" -> {
                if (mine != null) {
                    Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.forgery.one"));
                    return false;
                }
                List<Piece> can = copies(v, s);
                if (which > 0 && which <= can.size()) return copy(player, s, can.get(which - 1));
                Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.forgery.how"));
                for (int i = 0; i < can.size(); i++) options.add(option("forgery " + (i + 1), Component.translatable("busybusiness.scammer.forgery.of",
                                new ItemStack(ShopService.item(can.get(i).good())).getHoverName(), copyCost(house, can.get(i))),
                        Component.translatable("busybusiness.scammer.forgery.of.hint", emeralds(can.get(i).value()))));
            }
            case "scene" -> {
                List<Lot> can = house.lots().stream().filter(l -> !me.equals(l.seller()) && !s.deals.containsKey(l.id().toString())).toList();
                if (which > 0 && which <= can.size()) return deal(player, s, can.get(which - 1), Trick.SCENE, 0);
                Oddfolk.say(player, HIM, Component.translatable(can.isEmpty() ? "busybusiness.scammer.scene.none" : "busybusiness.scammer.scene.how"));
                for (int i = 0; i < can.size(); i++) options.add(option("scene " + (i + 1), name(level, stackOf(level, s, can.get(i))),
                        Component.translatable("busybusiness.scammer.scene.hint.one")));
            }
            default -> { return false; }
        }
        Oddfolk.options(player, options);
        return false;
    }

    private static boolean deal(ServerPlayer player, Saved s, Lot lot, Trick trick, long falseTo) {
        if (s.deals.containsKey(lot.id().toString())) return false;
        Deal d = new Deal();
        d.trick = trick;
        d.player = player.getUUID();
        d.falseTo = falseTo;
        s.deals.put(lot.id().toString(), d);
        Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer." + trick.name().toLowerCase(java.util.Locale.ROOT) + ".done"));
        return true;
    }

    /** Those he can make this week. */
    private static List<Piece> copies(ShopWorld.VillageEntry v, Saved s) {
        List<Piece> all = new ArrayList<>(PIECES);
        java.util.Collections.shuffle(all, new Random(v.bell.asLong() * 31 + (s.house().day() + tuning.every() - 1) / tuning.every()));
        return all.subList(0, COPIES);
    }

    private static int copyCost(AuctionHouse house, Piece p) { return Math.max(1, emeralds(house.copyCost(p))); }

    /** It never goes through the player's hands, or it would be of use as if it were good: he leaves it himself, in their name. */
    private static boolean copy(ServerPlayer player, Saved s, Piece piece) {
        int cost = copyCost(s.house(), piece);
        if (purse(player) < cost) {
            player.displayClientMessage(Component.translatable("busybusiness.scammer.short", cost), true);
            return false;
        }
        Lot lot = s.house().consign(player.getUUID(), piece, 0, true, RANDOM).orElse(null);
        if (lot == null) return false;
        s.goods.put(lot.id().toString(), write(player.serverLevel(), fresh(player.serverLevel(), piece)));
        pay(player, cost);
        Oddfolk.say(player, HIM, Component.translatable("busybusiness.scammer.forgery.done"));
        return true;
    }

    // ---------------------------------------------------------------- the things

    private static int emeralds(long cents) { return (int) Math.round(cents / (double) Money.SCALE); }

    private static String write(ServerLevel level, ItemStack stack) { return stack.save(level.registryAccess()).toString(); }

    private static ItemStack read(ServerLevel level, String text) {
        try {
            return ItemStack.parseOptional(level.registryAccess(), TagParser.parseTag(text));
        } catch (CommandSyntaxException e) {
            BusyBusiness.LOGGER.error("Something kept at the auction cannot be read: {}", text);
            return ItemStack.EMPTY;
        }
    }

    /** The very thing that is sold: whatever was left, or one of the house's, which is the same one all week. */
    private static ItemStack stackOf(ServerLevel level, Saved s, Lot lot) {
        String text = s.goods.computeIfAbsent(lot.id().toString(), k -> write(level, fresh(level, lot.piece())));
        return read(level, text);
    }

    private static ItemStack fresh(ServerLevel level, Piece piece) {
        ItemStack stack = new ItemStack(ShopService.item(piece.good()));
        if (stack.getItem() instanceof InstrumentItem) {
            var horns = level.registryAccess().registryOrThrow(Registries.INSTRUMENT).getTag(InstrumentTags.GOAT_HORNS);
            horns.flatMap(h -> h.getRandomElement(level.getRandom())).ifPresent(h -> stack.set(DataComponents.INSTRUMENT, h));
        }
        return stack;
    }

    /** All the discs have the same name: with it, what they play. */
    private static Component name(ServerLevel level, ItemStack stack) {
        var plays = stack.get(DataComponents.JUKEBOX_PLAYABLE);
        if (plays == null) return stack.getHoverName();
        return plays.song().unwrap(level.registryAccess()).<Component>map(song -> stack.getHoverName().copy().append(" (").append(song.value().description()).append(")"))
                .orElse(stack.getHoverName());
    }

    // ---------------------------------------------------------------- the stalls

    /** A stall of the theatre is for sitting, like the benches round the fire. */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || player.isShiftKeyDown() || player.isPassenger() || !TavernLife.isStool(level, event.getPos())) return;
        BlockPos pos = event.getPos();
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (!v.bell.closerThan(pos, 200)) continue;
            Town.Place at = theatre(level, v).orElse(null);
            if (at == null || at.design() == null || at.design().pews().stream().noneMatch(c -> at.at(c[0], c[1], c[2]).equals(pos))) continue;
            if (!Town.sit(level, player, pos, ahead(at), STALL)) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
    }

    /** With the hand up nobody hits their neighbour, nor breaks the stall in front. */
    private static boolean bidding(Entity e) {
        return e instanceof ServerPlayer p && p.isPassenger() && SESSIONS.values().stream().anyMatch(s -> s.level == p.level() && isSeated(s, p));
    }

    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) { if (bidding(event.getEntity())) event.setCanceled(true); }

    public static void onAttack(AttackEntityEvent event) { if (bidding(event.getEntity())) event.setCanceled(true); }

    // ---------------------------------------------------------------- for the game tests

    /** What is on sale now at this village's auction and how far it is, or empty if there is none. */
    public static Optional<Bidding> now(BlockPos bell) { return Optional.ofNullable(SESSIONS.get(bell)).map(s -> s.stage == Stage.BID ? s.bidding : null); }

    public static boolean isOn(BlockPos bell) { return SESSIONS.containsKey(bell); }

    /** How many neighbours were called to it. For the game tests. */
    public static int called(BlockPos bell) { return SESSIONS.containsKey(bell) ? SESSIONS.get(bell).people.size() : 0; }

    public static int seated(ServerLevel level, BlockPos bell) {
        Session s = SESSIONS.get(bell);
        return s == null ? 0 : (int) s.people.stream().filter(id -> level.getEntity(id) instanceof Villager mc && mc.isPassenger()).count();
    }

    /** The rules of this village's auction, as they stand. */
    public static AuctionHouse house(ServerLevel level, ShopWorld.VillageEntry v) { return saved(level, v).house(); }

    /** Where to stand to talk to either of them, and an empty stall. */
    public static BlockPos place(ServerLevel level, ShopWorld.VillageEntry v, String which) {
        Town.Place at = theatre(level, v).orElseThrow();
        return which.equals("stall") ? at.at(8, 1, 12) : which.equals(SCAMMER) ? corner(level, at) : stage(at);
    }

    /** Written and read again, as when the world is closed. */
    public static void reload(ServerLevel level) {
        ShopWorld w = ShopWorld.get(level);
        w.auctions = Nbt.json(json(w.auctions), State.class);
    }
}
