package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.FloodBlock;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Storms;
import io.github.marcbalastegui.busybusiness.network.StormPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Heavy rain and floods (Marc, 25 Dec), as the {@link Storms} of the region say. The day before, a neighbour cries it
 * in the square and the shopkeepers are told. That day it rains from dawn to dawn: whoever has no umbrella runs home.
 * If it is a flood, at midday the water comes up in the streets that are no higher than most, and it is gone by the
 * midday after; what is in a storeroom at that height rots in part, unless a porter was paid to lift it.
 * With the game rule of the weather switched off there are none, but for the one asked for with the debug command.
 */
public final class Downpours {
    private Downpours() {}

    /** Ticks since the dawn of the day of the storm. */
    static final int RAINS_FROM = 300;
    private static final int RAINS_UNTIL = 24000,
            UP_1 = 5000, UP_2 = 6000, UP_3 = 7000, UP_4 = 7200, UP_5 = 7400, UP_6 = 7600, SOAKED = 7600,
            DOWN_5 = 25600, DOWN_4 = 26400, DOWN_3 = 27200, DOWN_2 = 28000, DOWN_1 = 29500, GONE = 31000, SWEPT = 34000;
    /** From the second level of flood everybody stays at home between these (Marc, 27 Dec); and the eve they shut this early. */
    private static final int HOME_FROM = 2500, HOME_UNTIL = DOWN_2, EVE_SHUTS = 9000, SHUT_FROM = 2;
    /** The hour it jumps to when a flood is asked for now: the water is about to rise. */
    public static final int NOW = 4900;
    /** How deep each level gets: up to 3 within a block, and from there on in the next one too. */
    private static final int[] DEEPEST = {0, 1, 3, 6};
    /** Whoever cannot get home while nobody is this near is there after so long. */
    private static final int LOST = 20 * 35, UNSEEN = 20;
    /** The hours of the crier, and ticks between one cry and the next. */
    private static final int CRIES_FROM = 1000, CRIES_UNTIL = 9000, CRIES_EVERY = 340;
    public static final int PORTER_PRICE = 3;
    /** Chunks looked at each tick while the water moves. */
    private static final int CHUNKS_A_TICK = 3;
    /** Round the bell all is village, and so is this near to a house; how far the water gets in under a roof. */
    private static final int MIDDLE = 56, OFF = 14, INSIDE = 5, EAVES = 2;
    /** How much lower than the street the ground may be and still be flooded, at each level: from there down it runs off. */
    private static final int[] LOWER = {0, 1, 4, 6};
    /** Under a roof, a hole this deep at most is filled to the brim. */
    private static final int HOLE = 3;
    /** Blocks one can see through that the water is looked for in, one over another. */
    private static final int POST = 8;
    /** Ticks the low places take to fill up to the street at first, and to empty at last. */
    private static final int FILLS = 400;
    /** The streets are at most this much higher than the height there is most of, if so much of the ground is up there. */
    private static final int CLIMBS = 2;
    private static final double MOST_OF_IT = 0.55;
    private static final int SHELTERED = 20 * 120;
    /** How fast they run for their lives; every how many ticks one of them falls or cries out, more or less, and how long they are down. */
    private static final float RUNS = 1f;
    private static final int FALLS = 260, CRIES = 130, DOWN = 32;
    /** Who has fallen, and until when. */
    private static final Map<UUID, Long> FELL = new HashMap<>();

    private record Street(int level, int date, int height) {}
    private record Shelter(ServerLevel level, BlockPos bell, BlockPos home, long until, long since) {}

    private static final Map<BlockPos, Street> STREETS = new HashMap<>();
    private static final Map<BlockPos, Integer> SWEEP = new HashMap<>();
    private static final Map<BlockPos, Lake> LAKES = new HashMap<>();
    private static final Map<UUID, Shelter> SHELTERS = new HashMap<>();
    private static final Map<BlockPos, UUID> CRIERS = new HashMap<>();
    /** Who has been told, of what and when. */
    private static final Set<String> TOLD = new HashSet<>();
    /** What each player's side knows of the storm. */
    private static final Map<UUID, StormPayload> SENT = new HashMap<>();
    /** Whether the rain that falls is ours to stop. */
    private static boolean raining;
    /** Whether there is water in the streets of any village. */
    private static volatile boolean up;

    // ---------------------------------------------------------------- when

    /** The storm there is about, and the ticks since the dawn of its day: negative on the eve. */
    record Now(Storms.Storm storm, long since) {}

    static Optional<Now> now(ServerLevel level) { return about(level, ShopWorld.get(level), date(level)).map(s -> new Now(s, since(level, s))); }

    /** It goes on though the clock be set back. */
    private static int date(ServerLevel level) { return ShopWorld.get(level).dateOf(Math.floorDiv(level.getDayTime(), 24000L)); }

    /** The date the storms go by, and whether it pours. For the tests. */
    public static int today(ServerLevel level) { return date(level); }

    public static int today(ServerLevel level, ShopWorld world) { return world.dateOf(Math.floorDiv(level.getDayTime(), 24000L)); }

    public static boolean isPouring(ServerLevel level) { return pours(level, ShopWorld.get(level)); }

    /** The storm about on this date, the day before and the day after included. */
    public static Optional<Storms.Storm> about(ServerLevel level, ShopWorld world, int date) {
        if (level.dimension() != Level.OVERWORLD) return Optional.empty();
        if (world.stormDay >= 0 && Math.abs(date - world.stormDay) <= 1) return Optional.of(new Storms.Storm(world.stormDay, world.stormLevel));
        if (!level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) return Optional.empty();
        return ofSeason(level, date).filter(s -> Math.abs(date - s.day()) <= 1);
    }

    /** The calendar of the villages is a day ahead of the world's days, which start with 0. */
    private static Optional<Storms.Storm> ofSeason(ServerLevel level, int date) {
        return Storms.ofSeason(level.getSeed(), date + 1).map(s -> new Storms.Storm(s.day() - 1, s.level()));
    }

    /** One for this day of the world, whatever the calendar says: for the debug command and the tests. */
    public static void force(ServerLevel level, int date, boolean flood) { force(level, date, flood ? 2 : 0); }

    public static void force(ServerLevel level, int date, int strength) {
        ShopWorld world = ShopWorld.get(level);
        date(level); // if the clock was set back just now, it is known before it is counted from
        world.stormDay = world.asDate(date);
        world.stormLevel = strength;
        STREETS.clear();
        LAKES.clear();
        TOLD.clear();
        world.setDirty();
    }

    /** Where it never rains, or it snows, there is no storm; unless it is asked for by command (Marc, 27 Dec: it did nothing, and did not say so). */
    private static boolean rainsAt(ServerLevel level, ShopWorld.VillageEntry v) {
        int asked = ShopWorld.get(level).stormDay;
        return asked >= 0 && Math.abs(date(level) - asked) <= 1 || itRains(level, v);
    }

    private static boolean itRains(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getBiome(v.bell).value().getPrecipitationAt(v.bell) == Biome.Precipitation.RAIN;
    }

    /** Whether it gets here at all: as rain or, in the desert, as sand (Marc, 27 Dec). */
    private static boolean comes(ServerLevel level, ShopWorld.VillageEntry v) { return Sandstorms.is(v) || rainsAt(level, v); }

    private static boolean isWet(ServerLevel level, ShopWorld.VillageEntry v) { return !Sandstorms.is(v) && rainsAt(level, v); }

    /** Whether it spoils what is badly kept here: a flood does, and so does a sandstorm from the second level. */
    private static boolean hurts(ShopWorld.VillageEntry v, Storms.Storm s) { return Sandstorms.is(v) ? s.level() >= 2 : s.flood(); }

    private static boolean spoils(ShopWorld.VillageEntry v, String good) {
        return Sandstorms.is(v) ? BusyBusiness.CATALOG.good(good).sector().equals(DefaultCatalog.FOOD) : Storms.spoils(good);
    }

    private static Storms.Weather weather(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, int date) {
        return about(level, world, date).filter(s -> comes(level, v)).map(s -> Storms.weather(s, date)).orElse(Storms.Weather.FAIR);
    }

    /** Ticks since the dawn of the storm. */
    private static long since(ServerLevel level, Storms.Storm s) { return (date(level) - s.day()) * 24000L + Math.floorMod(level.getDayTime(), 24000L); }

    /** Whether the whole village stays at home now: nobody sells, works or goes for a walk in a flood like this. */
    public static boolean keepsHome(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v == null || v.village.weather() == Storms.Weather.FAIR || !comes(level, v)) return false;
        return about(level, ShopWorld.get(level), date(level)).filter(s -> s.level() >= SHUT_FROM).map(s -> since(level, s))
                .filter(t -> t >= HOME_FROM && t < (Sandstorms.is(v) ? Sandstorms.ENDS : HOME_UNTIL)).isPresent(); // the water takes its time to go; the sand stays, and they come out to sweep it
    }

    /** Whether nobody should be out in it now: in the sand, as soon as it blows. */
    static boolean isBad(ServerLevel level, ShopWorld.VillageEntry v) { return keepsHome(level, v) || v != null && Sandstorms.is(v) && Sandstorms.blows(level, v) >= SHUT_FROM; }

    /** Whether they have fallen and are still on the ground. */
    static boolean isDown(ServerLevel level, UUID id) { return FELL.get(id) instanceof Long until && level.getGameTime() < until; }

    /** Whether they shut already: the storm is on, or it is the eve of a bad one and getting late. */
    static boolean shuts(ServerLevel level, ShopWorld.VillageEntry v) {
        return keepsHome(level, v) || Sweepers.isOn(level, v) || v.village.weather() == Storms.Weather.WARNED && Math.floorMod(level.getDayTime(), 24000L) >= EVE_SHUTS
                && about(level, ShopWorld.get(level), date(level)).filter(s -> s.level() >= SHUT_FROM).isPresent();
    }

    /** Whether it pours now. */
    static boolean pours(ServerLevel level, ShopWorld world) {
        return about(level, world, date(level)).map(s -> since(level, s)).filter(t -> t >= RAINS_FROM && t < RAINS_UNTIL).isPresent();
    }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        List<ShopWorld.VillageEntry> here = world.villages.values().stream().filter(v -> v.life != null && level.isLoaded(v.bell)).toList();
        int date = date(level);
        Optional<Storms.Storm> storm = about(level, world, date);
        for (ShopWorld.VillageEntry v : here) {
            v.village.setDry(Sandstorms.is(v));
            Storms.Weather w = storm.isEmpty() ? Storms.Weather.FAIR : weather(level, world, v, date);
            if (w != v.village.weather() || w != Storms.Weather.FAIR && level.getGameTime() % 200 == 0) v.village.setWeather(w);
        }
        sky(level, world, here);
        up = storm.filter(s -> s.flood() && stage(s, since(level, s)) > 0).isPresent();
        if (!up) here.stream().filter(v -> !v.town.drowned.isEmpty()).forEach(v -> drain(level, v));
        Surge.set(storm.filter(s -> stage(s, since(level, s)) > 0).map(Storms.Storm::level).orElse(0));
        for (ShopWorld.VillageEntry v : here) {
            long t = storm.map(s -> since(level, s)).orElse((long) SWEPT);
            // The wind before the water, and for as long as it pours; then, when the streets are dry, they put it all back.
            if (Sandstorms.is(v)) {
                if (storm.isPresent()) Sandstorms.tick(level, v, storm.get(), t);
                else if (level.getGameTime() % 100 < 20) Sandstorms.clear(level, v); // whoever comes back days later finds it swept
                if (!Windkeepers.holdsBack(level, v, t)) Wreckage.mend(level, world, v);
            } else if (t >= HOME_FROM && t < RAINS_UNTIL && rainsAt(level, v)) Wreckage.tick(level, world, v, storm.get().level());
            else if (t < 0 || t >= GONE) Wreckage.mend(level, world, v);
        }
        if (storm.isEmpty()) {
            if (!CRIERS.isEmpty()) CRIERS.clear();
            if (!SHELTERS.isEmpty()) SHELTERS.clear();
            // In the game's own rain too; and whoever nobody saw puts it away.
            if (level.isRaining() || level.getGameTime() % 100 < 20) here.forEach(v -> umbrellas(level, world, v));
            return;
        }
        Storms.Storm s = storm.get();
        long t = since(level, s);
        for (ShopWorld.VillageEntry v : here) {
            if (!comes(level, v) || v.life.occupied()) continue;
            if (t < 0) {
                warn(level, world, v, s, t + 24000);
                umbrellas(level, world, v); // it may rain on the eve as well
            } else {
                CRIERS.remove(v.bell);
                umbrellas(level, world, v);
                if (hurts(v, s) && t >= SOAKED && t < GONE) {
                    for (ShopWorld.ShopEntry e : world.shops.values()) {
                        if (v.bell.equals(e.bell) && e.shop != null && e.soakedDay != s.day() && ShopService.loaded(level, e.counter)) soak(level, world, v, e, s);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- the sky

    private static void sky(ServerLevel level, ShopWorld world, List<ShopWorld.VillageEntry> here) {
        boolean pours = pours(level, world) && here.stream().anyMatch(v -> isWet(level, v));
        tell(level, world, here);
        if (!pours && !raining) return;
        if (pours && !level.getLevelData().isRaining()) level.setWeatherParameters(0, 24000, true, false);
        if (!pours) level.setWeatherParameters(12000, 0, false, false);
        raining = pours;
        // As dark as in a thunderstorm, but not one of the game's: its lightning would set the village on fire.
        int strength = about(level, world, date(level)).map(Storms.Storm::level).orElse(0);
        var dark = new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, !pours ? 0 : strength > 1 ? 1 : 0.85f);
        for (ServerPlayer p : level.players()) {
            p.connection.send(dark);
            if (pours && level.random.nextInt(35 - 9 * strength) == 0) p.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.35f + 0.15f * strength, 0.5f + level.random.nextFloat() * 0.2f);
        }
    }

    /** What the players' side draws: the rain, the fog and the waves. */
    private static void tell(ServerLevel level, ShopWorld world, List<ShopWorld.VillageEntry> here) {
        Optional<Storms.Storm> s = about(level, world, date(level));
        boolean pours = pours(level, world);
        for (ServerPlayer p : level.players()) {
            if (!p.connection.hasChannel(StormPayload.TYPE)) continue;
            ShopWorld.VillageEntry v = s.isEmpty() ? null : here.stream().filter(x -> comes(level, x) && x.bell.closerThan(p.blockPosition(), ShopService.radius(x) + 96)).findFirst().orElse(null);
            StormPayload now = v == null ? StormPayload.NONE : Sandstorms.is(v) ? new StormPayload(0, 0, street(level, v, s.get().day()), Sandstorms.blows(level, v)) : new StormPayload(pours ? Math.max(1, s.get().level()) : 0,
                    stage(s.get(), since(level, s.get())) > 0 ? s.get().level() : 0, street(level, v, s.get().day()), 0);
            StormPayload last = SENT.put(p.getUUID(), now);
            if (now.equals(last == null ? StormPayload.NONE : last) && (now.rain() + now.waves() + now.dust() == 0 || level.getGameTime() % 100 >= 20)) continue;
            PacketDistributor.sendToPlayer(p, now);
        }
    }

    // ---------------------------------------------------------------- the day before

    private static void warn(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Storms.Storm s, long time) {
        if (time < CRIES_FROM) return;
        // The shopkeepers, wherever they are.
        for (ShopWorld.ShopEntry e : world.shops.values()) {
            if (!v.bell.equals(e.bell) || e.shop == null || !(level.getPlayerByUUID(e.owner) instanceof ServerPlayer owner)
                    || !TOLD.add(e.owner + "/" + e.counter.asLong() + "/" + s.day())) continue;
            if (ShopService.loaded(level, e.counter)) measure(level, world, v, e);
            String key = !hurts(v, s) ? "rain" : e.lowShare > 0 ? "flood" : "dry";
            owner.sendSystemMessage(Component.translatable("busybusiness." + of(v) + ".shop." + key + (s.level() == 3 && key.equals("flood") ? ".worst" : ""), e.shop.name()));
            unsold(v, e).ifPresent(owner::sendSystemMessage);
            if (!key.equals("flood") || e.porterDay == s.day()) continue;
            Component hire = Component.translatable("busybusiness." + of(v) + ".porter", PORTER_PRICE);
            MutableComponent button = Component.literal("[").append(hire).append("]").withStyle(x -> x.withColor(ChatFormatting.GOLD)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + e.counter.asLong()))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("busybusiness.storm.porter.hint"))));
            owner.sendSystemMessage(button);
        }
        // Where there are windkeepers, they are the ones to say it.
        if (time >= CRIES_UNTIL || Sandstorms.is(v) && !Windkeepers.of(level, v).isEmpty()) {
            CRIERS.remove(v.bell);
            return;
        }
        Villager crier = CRIERS.get(v.bell) != null && level.getEntity(CRIERS.get(v.bell)) instanceof Villager x && Rounds.canGoOn(v, x) ? x : null;
        if (crier == null) {
            CRIERS.remove(v.bell);
            if (level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), ShopService.radius(v), false) == null) return;
            crier = level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(48, 12, 48), x -> Rounds.isFree(v, x)).stream()
                    .min(java.util.Comparator.comparingDouble(x -> x.blockPosition().distSqr(v.bell))).orElse(null);
            if (crier == null) return;
            CRIERS.put(v.bell, crier.getUUID());
        }
        if (!v.bell.closerToCenterThan(crier.position(), 5)) return;
        if (level.getGameTime() % CRIES_EVERY >= 20) return;
        Villager who = crier;
        for (int i = 0; i < 3; i++) {
            Ambience.later(level, 1 + i * 9, () -> level.playSound(null, who.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1.4f, 1.5f));
        }
        Gestures.play(level, who, Gesture.WAVE);
        Ambience.later(level, 34, () -> {
            Gestures.play(level, who, Gesture.TALK, 80);
            Ambience.say(level, who, 1.4f);
        });
        String name = v.life.person(who.getUUID()).map(p -> p.name()).orElse("");
        Component says = Component.translatable("busybusiness.errand.says", Component.translatable("busybusiness.storm.crier", name),
                Component.translatable(Sandstorms.is(v) ? "busybusiness.sand.crier." + Sandstorms.level(s) : "busybusiness.storm.crier." + (s.level() == 3 ? "worst" : s.flood() ? "flood" : "rain")));
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(who) < 48 && tellOnce(p, v, s)) p.sendSystemMessage(says);
        }
    }

    /** Whether this player has not been told of it yet in this village. */
    static boolean tellOnce(ServerPlayer p, ShopWorld.VillageEntry v, Storms.Storm s) { return TOLD.add(p.getUUID() + "/" + v.bell.asLong() + "/" + s.day()); }

    /** The words for it: of water, or of sand. */
    private static String of(ShopWorld.VillageEntry v) { return Sandstorms.is(v) ? "sand" : "storm"; }

    /** Umbrellas in a shop that does not sell them, for want of the licence or of a price (Marc, 27 Dec: nobody said why). */
    private static Optional<Component> unsold(ShopWorld.VillageEntry v, ShopWorld.ShopEntry e) {
        String umbrella = Sandstorms.is(v) ? DefaultCatalog.SCARF : DefaultCatalog.UMBRELLA;
        int n = e.shop.stockOf(umbrella);
        boolean licence = e.shop.covers(BusyBusiness.CATALOG.good(umbrella).sector());
        return n == 0 || licence && e.shop.prices().containsKey(umbrella) ? Optional.empty()
                : Optional.of(Component.translatable("busybusiness." + of(v) + "." + (licence ? "no_price" : "no_licence"), n, e.shop.name()).withStyle(ChatFormatting.YELLOW));
    }

    /** Who cries it in this village now. */
    public static Optional<Villager> crierOf(ServerLevel level, BlockPos bell) {
        return Optional.ofNullable(CRIERS.get(bell)).map(level::getEntity).filter(Villager.class::isInstance).map(Villager.class::cast);
    }

    // ---------------------------------------------------------------- in the rain

    public static boolean isBusy(UUID id) { return SHELTERS.containsKey(id) || CRIERS.containsValue(id); }

    /**
     * Those with an umbrella put it up when they are out, in any rain (Marc, 27 Dec); the others go home, but only from a
     * storm: it rains so often in Minecraft that the streets would be empty every other day.
     */
    private static void umbrellas(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        boolean sand = Sandstorms.is(v), pours = sand ? Sandstorms.blows(level, v) > 0 : pours(level, world), shut = isBad(level, v); // the sand leaves no time
        long time = Math.floorMod(level.getDayTime(), 24000L), now = level.getGameTime();
        Set<Villager> near = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 48)) near.addAll(level.getEntitiesOfClass(Villager.class, new AABB(p.blockPosition()).inflate(56, 24, 56)));
        }
        for (Villager mc : near) {
            if (Windkeepers.is(mc)) continue;
            boolean out = mc.isAlive() && !mc.isBaby() && !mc.isSleeping() && (pours ? level.canSeeSky(mc.blockPosition().above())
                    : level.isRainingAt(mc.blockPosition().above())), has = v.village.hasCover(mc.getUUID());
            ItemStack hand = mc.getMainHandItem(), chest = mc.getItemBySlot(EquipmentSlot.CHEST);
            // The scarf over the face; whoever lives in the desert has no umbrella.
            if (sand && out && has && chest.isEmpty()) {
                mc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModContent.SCARF.get()));
                mc.setDropChance(EquipmentSlot.CHEST, 0);
            } else if (!(sand && out && has) && chest.is(ModContent.SCARF.get())) mc.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            if (sand && !hand.is(ModContent.UMBRELLA.get())) hand = new ItemStack(ModContent.SCARF.get());
            if (out && has && hand.isEmpty()) {
                mc.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.UMBRELLA.get()));
                mc.setDropChance(EquipmentSlot.MAINHAND, 0);
            } else if ((sand || !(out && has)) && hand.is(ModContent.UMBRELLA.get())) mc.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (shut) {
                if (!SHELTERS.containsKey(mc.getUUID()) && level.canSeeSky(mc.blockPosition().above())) runHome(level, v, mc, now);
                continue;
            }
            if (!pours || !out || has || time > 11000 || SHELTERS.containsKey(mc.getUUID())
                    || !Rounds.isAvailable(v, mc) && !(Workers.isOnShift(mc.getUUID()) && Rounds.canGoOn(v, mc))) continue;
            BlockPos home = mc.getBrain().getMemory(MemoryModuleType.HOME).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
            if (home == null || !home.closerThan(mc.blockPosition(), 96)) continue;
            Rounds.callAway(mc);
            SHELTERS.put(mc.getUUID(), new Shelter(level, v.bell, home, now + SHELTERED + level.random.nextInt(SHELTERED), now));
        }
    }

    /** Whatever they were at, they leave it and run, umbrella or not. */
    private static void runHome(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, long now) {
        if (!mc.isAlive() || mc.isSleeping() || mc.isNoAi() || Windkeepers.is(mc) || StaffService.hasTag(mc) || !Rounds.canGoOn(v, mc)) return;
        BlockPos home = mc.getBrain().getMemory(MemoryModuleType.HOME).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos)
                .filter(p -> p.closerThan(mc.blockPosition(), 128)).orElse(null);
        if (home == null) home = v.town.hasTemple() ? v.town.pews().get(level.random.nextInt(v.town.pews().size())) : v.town.hasHall() ? v.town.hallDoor() : null;
        if (home == null) return;
        Rounds.dropAll(mc);
        SHELTERS.put(mc.getUUID(), new Shelter(level, v.bell, home, Long.MAX_VALUE, now));
        if (Sandstorms.is(v)) Sandstorms.maybeLost(level, v, mc);
        if (level.random.nextInt(3) != 0) return;
        Labels.show(level, mc.position().add(0, mc.getBbHeight() + 0.5, 0), Component.translatable("busybusiness." + of(v) + ".run." + level.random.nextInt(3)));
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 0.7f, 1.1f + level.random.nextFloat() * 0.3f);
    }

    /** Whoever runs home holds on to walls and fences: the water does not take them. */
    static boolean isHomeward(UUID id) { return SHELTERS.containsKey(id); }

    /** Whoever was brought in by a firefighter and was not running home stays where they were left till it is over. */
    static void keepIn(ServerLevel level, BlockPos bell, Villager mc, BlockPos at) {
        if (SHELTERS.containsKey(mc.getUUID())) return;
        Rounds.dropAll(mc);
        SHELTERS.put(mc.getUUID(), new Shelter(level, bell, at, Long.MAX_VALUE, level.getGameTime()));
    }

    /** Where whoever is running home now runs to; null for anybody else. */
    static BlockPos homeOf(UUID id) {
        Shelter s = SHELTERS.get(id);
        return s == null ? null : s.home;
    }

    /** Whether they have been running home for so long and are still in the open. */
    static boolean isOutFor(ServerLevel level, UUID id, int ticks) {
        Shelter s = SHELTERS.get(id);
        return s != null && s.level == level && s.until == Long.MAX_VALUE && level.getGameTime() - s.since > ticks
                && level.getEntity(id) instanceof Villager mc && mc.isAlive() && level.canSeeSky(mc.blockPosition().above());
    }

    static List<Villager> outFor(ServerLevel level, ShopWorld.VillageEntry v, int ticks) {
        return SHELTERS.entrySet().stream().filter(e -> e.getValue().bell.equals(v.bell) && isOutFor(level, e.getKey(), ticks)).map(e -> (Villager) level.getEntity(e.getKey())).toList();
    }

    /** The game's villagers and golems hardly get on in water: these swim for their lives. */
    static void swim(net.minecraft.world.entity.Mob mc) {
        var path = mc.getNavigation().getPath();
        if (!mc.isInWater() || path == null || path.isDone()) return;
        var way = path.getNextEntityPos(mc).subtract(mc.position()).multiply(1, 0, 1);
        if (way.lengthSqr() > 0.01) mc.setDeltaMovement(mc.getDeltaMovement().add(way.normalize().scale(0.03)));
    }

    /**
     * Out in the worst of it nobody walks as if nothing were the matter (Marc, 1 Jan): an arm over the eyes, they cry out, and in the
     * sand they fall, and get up again. Whether they are on the ground now.
     */
    private static boolean despair(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, long now) {
        UUID id = mc.getUUID();
        Long down = FELL.get(id);
        if (!level.canSeeSky(mc.blockPosition().above()) || mc.isInWater()) {
            if (down != null) FELL.remove(id);
            if (Gestures.of(mc).filter(g -> g == Gesture.COVER || g == Gesture.SLUMP).isPresent()) Gestures.stop(level, mc);
            return false;
        }
        boolean sand = Sandstorms.is(v), lost = Sandstorms.isLost(level, id);
        if (down != null && now < down && down - now <= DOWN) {
            CustomerVisits.stay(mc);
            return true;
        }
        if (down != null) {
            FELL.remove(id);
            Gestures.stop(level, mc);
        }
        boolean runs = mc.getDeltaMovement().horizontalDistanceSqr() > 0.002;
        if (sand && runs && mc.onGround() && !Windkeepers.isLed(id) && level.random.nextInt(FALLS) == 0) {
            FELL.put(id, now + DOWN);
            CustomerVisits.stay(mc);
            Gestures.play(level, mc, Gesture.SLUMP, DOWN);
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 0.9f, 0.9f);
            return true;
        }
        if (sand || !mc.getMainHandItem().is(ModContent.UMBRELLA.get())) Gestures.hold(level, mc, Gesture.COVER);
        if (level.random.nextInt(CRIES) == 0) {
            Labels.show(level, mc.position().add(0, mc.getBbHeight() + 0.5, 0), lost ? Component.translatable("busybusiness.sand.lost." + level.random.nextInt(3))
                    : Component.translatable("busybusiness." + of(v) + ".run." + level.random.nextInt(3)));
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1f, 1.1f + level.random.nextFloat() * 0.3f);
        }
        return false;
    }

    /** Faster than on any other day. */
    private static void run(Villager mc, BlockPos to) {
        mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        var now = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
        if (now.isPresent() && now.get().getTarget().currentBlockPosition().equals(to)) return;
        mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new net.minecraft.world.entity.ai.memory.WalkTarget(to, RUNS, 1));
    }

    /** Somewhere to stand in the open near here, in the street; or null. */
    static BlockPos outdoors(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
        BlockPos p = !level.isLoaded(at) ? null : CustomerVisits.standable(level, at.atY(street(level, v)));
        return p != null && level.canSeeSky(p.above()) ? p : null;
    }

    /** Beside the bed, under the roof. */
    static BlockPos indoors(ServerLevel level, BlockPos home) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, home.relative(d));
            if (p != null && !level.canSeeSky(p.above())) return p;
        }
        return null;
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        if (!SHELTERS.isEmpty()) {
            boolean rains = pours(level, world);
            SHELTERS.entrySet().removeIf(e -> {
                Shelter s = e.getValue();
                if (s.level != level) return s.level.getServer() != level.getServer();
                ShopWorld.VillageEntry v = world.villages.get(s.bell);
                boolean pours = v != null && (Sandstorms.is(v) ? Sandstorms.blows(level, v) > 0 : rains);
                if (v == null || !pours && !keepsHome(level, v) || now >= s.until || !(level.getEntity(e.getKey()) instanceof Villager mc) || !Rounds.canGoOn(v, mc)) return true;
                if (Refuge.isCarried(mc)) {
                    CustomerVisits.stay(mc);
                    return false;
                }
                if (Windkeepers.isHeld(mc.getUUID())) {
                    CustomerVisits.stay(mc);
                    return false;
                }
                swim(mc);
                if (s.until == Long.MAX_VALUE && despair(level, v, mc, now)) return false;
                if (Sandstorms.isLost(level, mc.getUUID())) {
                    // Round in circles, looking everywhere.
                    if ((now + mc.getId()) % 24 == 0 && outdoors(level, v, mc.blockPosition().offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4)) instanceof BlockPos some) run(mc, some);
                    return false;
                }
                Villager ahead = Windkeepers.leader(level, mc);
                if (ahead != null) { // close behind the lantern, wherever it goes
                    Lives.openDoors(level, mc);
                    if (mc.distanceTo(ahead) < 2) CustomerVisits.stay(mc);
                    else if (now % 5 == 0) run(mc, ahead.blockPosition());
                    return false;
                }
                if (level.canSeeSky(mc.blockPosition().above())) {
                    if (s.until == Long.MAX_VALUE) {
                        run(mc, s.home);
                        if (now - s.since > LOST && level.getNearestPlayer(mc, UNSEEN) == null && indoors(level, s.home) instanceof BlockPos in) mc.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(in));
                    } else Rounds.walk(mc, s.home, 1);
                    Lives.openDoors(level, mc);
                } else if (s.home.closerToCenterThan(mc.position(), 3)) CustomerVisits.stay(mc);
                else {
                    Rounds.walk(mc, s.home, 1);
                    Lives.openDoors(level, mc);
                }
                return false;
            });
        }
        CRIERS.forEach((bell, id) -> {
            if (!(level.getEntity(id) instanceof Villager mc)) return;
            if (bell.closerToCenterThan(mc.position(), 4)) CustomerVisits.stay(mc);
            else Rounds.walk(mc, bell, 2);
        });
        Optional<Storms.Storm> storm = about(level, world, date(level));
        if (storm.isEmpty()) return;
        long t = since(level, storm.get());
        for (ShopWorld.VillageEntry v : world.villages.values()) if (Sandstorms.is(v) && level.isLoaded(v.bell)) Sandstorms.steer(level, v, storm.get(), t);
        if (!storm.get().flood()) return;
        if (t < UP_1 || t > SWEPT) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life != null && level.isLoaded(v.bell) && isWet(level, v)) sweep(level, v, storm.get(), t);
        }
    }

    // ---------------------------------------------------------------- the water

    /** How deep it is now, 0 to 6: more than anybody's height. */
    private static int stage(Storms.Storm s, long t) {
        return Math.min(DEEPEST[s.level()], t < UP_1 || t >= GONE ? 0 : t < UP_2 || t >= DOWN_1 ? 1 : t < UP_3 || t >= DOWN_2 ? 2
                : t < UP_4 || t >= DOWN_3 ? 3 : t < UP_5 || t >= DOWN_4 ? 4 : t < UP_6 || t >= DOWN_5 ? 5 : 6);
    }

    /** How high it stands now where nothing holds it back, in thirds of a block; the low places fill first and empty last. */
    private static int surface(Storms.Storm s, long t, int street) {
        long still = Math.min(t - UP_1, GONE - t);
        return street * 3 + stage(s, t) - (still >= FILLS ? 0 : (int) ((FILLS - Math.max(0, still)) * 3 * LOWER[s.level()] / FILLS));
    }

    /** Whether there should be water about this place now. */
    public static boolean isFlooding(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        Optional<Storms.Storm> s = about(level, world, date(level));
        return s.isPresent() && s.get().flood() && stage(s.get(), since(level, s.get())) > 0
                && world.villages.values().stream().anyMatch(v -> v.life != null && !Sandstorms.is(v) && v.bell.closerThan(pos, Math.max(ShopService.radius(v) + 48, Lake.REACH + 24)));
    }

    /**
     * The height at which people walk in most of the streets round the bell: the water covers that and what is lower.
     * A yard, a step or a floor above it stays dry.
     */
    static int street(ServerLevel level, ShopWorld.VillageEntry v) { return street(level, v, date(level)); }

    private static int street(ServerLevel level, ShopWorld.VillageEntry v, int date) {
        Street known = STREETS.get(v.bell);
        int server = System.identityHashCode(level);
        if (known != null && known.level == server && Math.abs(known.date - date) <= 2) return known.height;
        Map<Integer, Integer> heights = new HashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -40; x <= 40; x += 2) {
            for (int z = -40; z <= 40; z += 2) {
                p.set(v.bell.getX() + x, 0, v.bell.getZ() + z);
                if (x * x + z * z > 1600 || !level.isLoaded(p)) continue;
                int y = ground(level, v, p.getX(), p.getZ());
                p.setY(y);
                if (Math.abs(y - v.bell.getY()) <= 8 && !v.town.isHouse(p) && !v.town.isBuilding(p)) heights.merge(y, 1, Integer::sum);
            }
        }
        int best = v.bell.getY(), most = 0;
        for (var e : heights.entrySet()) {
            if (e.getValue() > most || e.getValue() == most && e.getKey() < best) {
                best = e.getKey();
                most = e.getValue();
            }
        }
        // In a village on a slope most of it may be higher than that: there was water below and none above (Marc, 27 Dec).
        int all = heights.values().stream().mapToInt(Integer::intValue).sum(), mostly = best;
        while (best < mostly + CLIMBS) {
            int up = best;
            if (heights.entrySet().stream().filter(e -> e.getKey() <= up).mapToInt(Map.Entry::getValue).sum() >= all * MOST_OF_IT) break;
            best++;
        }
        STREETS.put(v.bell, new Street(server, date, best));
        return best;
    }

    /** Where one stands in this column: on the ground under the flood, not on top of it. */
    private static int ground(ServerLevel level, ShopWorld.VillageEntry v, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight()) {
            BlockState s = level.getBlockState(p);
            if (!s.is(ModContent.FLOOD.get()) && !(isSoaked(v, p) && !s.blocksMotion())) break;
            p.move(Direction.DOWN);
        }
        return p.getY() + 1;
    }

    /** How much of a sandstorm gets here, 0 to 6: less towards the edge of the village, which is no straight line. */
    static int deepest(ShopWorld.VillageEntry v, int x, int z) {
        double dx = x - v.bell.getX(), dz = z - v.bell.getZ(), in = MIDDLE - Math.sqrt(dx * dx + dz * dz);
        if (in < 9) {
            for (BoundingBox b : v.town.houses) {
                double hx = Math.max(0, Math.max(b.minX() - x, x - b.maxX())), hz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
                if (hx < OFF && hz < OFF) in = Math.max(in, OFF - Math.sqrt(hx * hx + hz * hz));
            }
        }
        in += 2 * Math.sin(x * 0.31) + 2 * Math.cos(z * 0.27);
        return in <= 0 ? 0 : in < 2.5 ? 1 : in < 5 ? 2 : in < 7 ? 3 : in < 8.5 ? 4 : in < 10 ? 5 : 6;
    }

    private static void sweep(ServerLevel level, ShopWorld.VillageEntry v, Storms.Storm s, long t) {
        int street = street(level, v, s.day()), low = LOWER[s.level()];
        Lake lake = LAKES.get(v.bell);
        int r = (Lake.REACH + 8 >> 4) + 1, side = 2 * r + 1, cx = (v.bell.getX() >> 4) - r, cz = (v.bell.getZ() >> 4) - r;
        if (lake == null || lake.date != s.day() || lake.street != street || lake.low != low) {
            lake = new Lake(v.bell, s.day(), street, low);
            for (int k = 0; k < side * side; k++) look(level, v, lake, cx + k % side, cz + k / side);
            LAKES.put(v.bell, lake);
        }
        int n = SWEEP.merge(v.bell, 1, Integer::sum), surface = stage(s, t) == 0 ? Integer.MIN_VALUE : surface(s, t, street);
        for (int i = 0; i < CHUNKS_A_TICK; i++) {
            int k = Math.floorMod(n * CHUNKS_A_TICK + i, side * side);
            chunk(level, v, lake, cx + k % side, cz + k / side, surface);
        }
    }

    /** All of it at once. For the tests. */
    public static void sweepAll(ServerLevel level, ShopWorld.VillageEntry v) {
        about(level, ShopWorld.get(level), date(level)).ifPresent(s -> {
            for (int i = 0; i < 400; i++) sweep(level, v, s, since(level, s));
        });
    }

    /** The ground of a chunk, for the lake to know. */
    private static boolean look(ServerLevel level, ShopWorld.VillageEntry v, Lake lake, int cx, int cz) {
        if (level.getChunkSource().getChunkNow(cx, cz) == null) return false;
        for (int x = cx << 4; x < (cx + 1) << 4; x++) for (int z = cz << 4; z < (cz + 1) << 4; z++) lake.note(x, z, ground(level, v, x, z));
        return true;
    }

    /** How deep it is in the block at this height, 0 to a whole one, with its top there (in thirds). */
    private static int depth(int top, int y) {
        long over = (long) top - 3L * y;
        return over <= 0 ? 0 : over > 3 ? FloodBlock.FULL : (int) over;
    }

    private static void chunk(ServerLevel level, ShopWorld.VillageEntry v, Lake lake, int cx, int cz, int surface) {
        if (!look(level, v, lake, cx, cz)) return;
        int street = lake.street;
        for (int x = cx << 4; x < (cx + 1) << 4; x++) {
            for (int z = cz << 4; z < (cz + 1) << 4; z++) {
                Integer known = lake.ground(x, z);
                if (known == null || known > street + 1 + POST || known < street - lake.low || !lake.isInside(x, z)) continue;
                int y = known, top = Math.min(surface, lake.top(x, z));
                BlockPos p = new BlockPos(x, y, z);
                // Slabs, steps, fences, lamp posts: the water is in them as well, not only round them (Marc, 27 Dec).
                for (int i = 1; i <= POST && soaks(level, v, p.below(i)); i++) soak(level, v, p.below(i), depth(top, y - i));
                for (int h = y; h <= street + 1; h++) {
                    BlockPos in = p.atY(h);
                    int depth = depth(top, h);
                    if (!put(level, v, in, depth, h > y)) break;
                    // And in under the awnings; of the neighbours' houses, only under the eaves.
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        for (int i = 1; i <= INSIDE; i++) {
                            BlockPos q = in.relative(d, i);
                            Integer there = lake.ground(q.getX(), q.getZ());
                            if (there == null || there <= h || !level.isLoaded(q)) break;
                            boolean house = v.town.isHouse(q) || v.town.isBuilding(q);
                            if (house && (i > EAVES || soaks(level, v, q.relative(d.getOpposite())) && i > 1)
                                    || h > y && depth > 0 && level.getBlockState(q.below()).isAir()
                                    || h == y && !house && !pour(level, v, q, depth) || !put(level, v, q, depth, h > y)) break;
                        }
                    }
                }
            }
        }
    }

    // ---- what is in the way and lets it in

    private static boolean isSoaked(ShopWorld.VillageEntry v, BlockPos p) {
        BlockState was = v.town.drowned.get(p);
        return was != null && was.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    /** Whether the flood can be in the same place as this block, or is already. */
    private static boolean soaks(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.hasProperty(BlockStateProperties.WATERLOGGED) && !s.is(BlockTags.LEAVES)
                && !s.isCollisionShapeFullBlock(level, p) && (!s.getValue(BlockStateProperties.WATERLOGGED) || isSoaked(v, p));
    }

    /** With water in it or without, as deep as it is there. */
    private static void soak(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p, int depth) {
        BlockState s = level.getBlockState(p);
        boolean wet = depth >= FloodBlock.SWIMS;
        if (wet == s.getValue(BlockStateProperties.WATERLOGGED)) return;
        BlockState was = wet ? v.town.drowned.put(p.immutable(), s) : v.town.drowned.remove(p), then = s.setValue(BlockStateProperties.WATERLOGGED, wet);
        // It puts a fire out, and they light it again.
        if (s.hasProperty(BlockStateProperties.LIT)) then = then.setValue(BlockStateProperties.LIT, !wet && was != null && was.is(s.getBlock()) && was.getValue(BlockStateProperties.LIT));
        level.setBlock(p, then, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        ShopWorld.get(level).setDirty();
    }

    /** What was there before the water, whatever has been done to it since. */
    static BlockState dryOf(ShopWorld.VillageEntry v, BlockPos p, BlockState now) { return isSoaked(v, p) ? now.setValue(BlockStateProperties.WATERLOGGED, false) : now; }

    /** Somebody has broken a block with the flood in it: that leaves water of the game's, which would stay. */
    private static void forget(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!isSoaked(v, p) || s.hasProperty(BlockStateProperties.WATERLOGGED)) return;
        v.town.drowned.remove(p);
        if (s.is(Blocks.WATER)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        ShopWorld.get(level).setDirty();
    }

    /** The water of the flood runs nowhere, not even out of a slab: whether whatever would run here has to wait. */
    public static boolean holds(Level level, BlockPos p) { return up && level instanceof ServerLevel here && isFlooding(here, p); }

    /** When it has gone, nothing is left with water in it: the hour may have jumped. */
    private static void drain(ServerLevel level, ShopWorld.VillageEntry v) {
        for (BlockPos p : List.copyOf(v.town.drowned.keySet())) {
            if (!isSoaked(v, p) || !level.isLoaded(p)) continue;
            forget(level, v, p);
            if (soaks(level, v, p)) soak(level, v, p, 0);
        }
    }

    // ----

    /** Down into a hole with something over it. False if there is no bottom to it. */
    private static boolean pour(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p, int depth) {
        int deep = 0;
        for (BlockState s = level.getBlockState(p.below()); s.isAir() || s.is(ModContent.FLOOD.get()); s = level.getBlockState(p.below(deep + 1))) if (++deep > HOLE) return false;
        if (deep > 0 && soaks(level, v, p.below(deep + 1))) soak(level, v, p.below(deep + 1), depth == 0 ? 0 : FloodBlock.FULL);
        for (int i = deep; i > 0; i--) one(level, v, p.below(i), depth == 0 ? 0 : FloodBlock.FULL, true);
        if (deep > 0 && depth == 0) one(level, v, p, 0, true);
        return true;
    }

    /** This deep, over the ground or over more water. Returns whether there is, or was, water here. */
    private static boolean put(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p, int depth, boolean over) {
        if (!over && soaks(level, v, p.below())) { // the street is a slab here: a palm of water is in it, not over it
            soak(level, v, p.below(), depth > 0 ? FloodBlock.FULL : 0);
            if (depth < FloodBlock.SWIMS) depth = 0;
        }
        return one(level, v, p, depth, over);
    }

    /** Plants, torches and carpets: from the knee up the water covers them, and they are there again when it goes. */
    private static boolean isCovered(BlockState s) {
        return !s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getFluidState().isEmpty()
                && (s.getBlock() instanceof BushBlock || s.is(Blocks.TORCH) || s.is(BlockTags.WOOL_CARPETS));
    }

    /** The water leaves this block as it was. */
    public static void dry(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        BlockState was = v == null ? null : v.town.drowned.remove(p);
        level.setBlock(p, was == null ? Blocks.AIR.defaultBlockState() : was, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (was != null) ShopWorld.get(level).setDirty();
    }

    /** Only where there is nothing, over ground that holds it. Returns whether there is, or was, water here. */
    private static boolean one(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p, int depth, boolean over) {
        forget(level, v, p);
        BlockState is = level.getBlockState(p);
        boolean water = is.is(ModContent.FLOOD.get());
        if (soaks(level, v, p)) {
            soak(level, v, p, depth);
            return true;
        }
        if (!water && !is.isAir()) {
            if (depth < FloodBlock.SWIMS || !isCovered(is)) return false;
            v.town.drowned.put(p.immutable(), is);
            ShopWorld.get(level).setDirty();
        }
        if (depth == 0) {
            if (water) dry(level, v, p);
            return true;
        }
        if (over && (!water || is.getValue(FloodBlock.DEPTH) != depth)) {
            level.setBlock(p, ModContent.FLOOD.get().defaultBlockState().setValue(FloodBlock.DEPTH, depth), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            return true;
        }
        if (!water) {
            BlockState under = level.getBlockState(p.below());
            if (!under.isFaceSturdy(level, p.below(), Direction.UP) && !under.is(Blocks.DIRT_PATH) && !under.is(Blocks.FARMLAND)
                    && under.getFluidState().isEmpty() && (depth < FloodBlock.SWIMS || under.isAir())) return false; // so deep, over anything
        } else if (is.getValue(FloodBlock.DEPTH) == depth) return true;
        level.setBlock(p, ModContent.FLOOD.get().defaultBlockState().setValue(FloodBlock.DEPTH, depth), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }

    // ---------------------------------------------------------------- the goods

    /** Whether the water gets to this storeroom: it is no higher than the street. */
    private static boolean isLow(ServerLevel level, ShopWorld.VillageEntry v, BlockPos storeroom) {
        if (Sandstorms.is(v)) return Sandstorms.isOpen(level, storeroom);
        int over = about(level, ShopWorld.get(level), date(level)).filter(s -> s.level() == 3).isPresent() ? 1 : 0;
        return storeroom.getY() <= street(level, v, date(level)) + over && v.bell.closerThan(storeroom.atY(v.bell.getY()), Lake.REACH - 12);
    }

    /** Which part of the shop's goods is at the height of the street: for when nobody is there to see it. */
    static void measure(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ShopWorld.ShopEntry e) {
        if (!level.isLoaded(v.bell)) return;
        int all = 0, low = 0;
        for (StoreroomBlockEntity s : ShopService.storeroomsOf(level, world, e)) {
            boolean wet = isLow(level, v, s.getBlockPos());
            for (int i = 0; i < s.getContainerSize(); i++) {
                ItemStack stack = s.getItem(i);
                if (stack.isEmpty() || !ShopService.isGood(ShopService.goodId(stack)) || Sandstorms.is(v) && !spoils(v, ShopService.goodId(stack))) continue;
                all += stack.getCount();
                if (wet) low += stack.getCount();
            }
        }
        e.lowShare = all == 0 ? 0 : low / (double) all;
    }

    /** The water is in the shop: part of what is in the low storerooms rots. Once a storm. */
    static void soak(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ShopWorld.ShopEntry e, Storms.Storm s) {
        e.soakedDay = s.day();
        world.setDirty();
        ServerPlayer owner = level.getPlayerByUUID(e.owner) instanceof ServerPlayer p ? p : null;
        ShopService.readStorerooms(level, world, e);
        measure(level, world, v, e);
        if (e.lowShare == 0) return;
        if (e.porterDay == s.day()) {
            if (owner != null) owner.sendSystemMessage(Component.translatable("busybusiness." + of(v) + ".saved", e.shop.name()));
            return;
        }
        int lost = 0;
        for (StoreroomBlockEntity room : ShopService.storeroomsOf(level, world, e)) {
            if (!isLow(level, v, room.getBlockPos())) continue;
            for (int i = 0; i < room.getContainerSize(); i++) {
                ItemStack stack = room.getItem(i);
                String good = ShopService.goodId(stack);
                if (stack.isEmpty() || !ShopService.isGood(good) || !spoils(v, good)) continue;
                int n = (int) (stack.getCount() * Storms.spoilt(s.level()) + level.random.nextDouble());
                n = e.shop.spoil(good, n);
                room.removeItem(i, n);
                lost += n;
            }
            room.setChanged();
        }
        if (owner != null && lost > 0) owner.sendSystemMessage(Component.translatable("busybusiness." + of(v) + ".lost", lost, e.shop.name()));
    }

    /**
     * What the storm does to the day a village lives, watched or not: before its shopping, with the prices and the stock
     * of that day already set.
     *
     * @param date the day of the world it was, and {@code calendar} the same in the village's calendar
     */
    static void live(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, List<ShopWorld.ShopEntry> shops, int date, int calendar) {
        date = world.asDate(date);
        Storms.Weather w = weather(level, world, v, date);
        v.village.setDry(Sandstorms.is(v));
        v.village.setWeather(w);
        if (w != Storms.Weather.STORM) return;
        Storms.Storm s = about(level, world, date).orElseThrow();
        v.life.chronicle().write(calendar, Sandstorms.is(v) ? Chronicle.Kind.SANDSTORM : s.flood() ? Chronicle.Kind.FLOOD : Chronicle.Kind.STORM, null, "", "", "");
        if (!hurts(v, s)) return;
        v.life.flooded(Storms.spoiltInStores(s.level()), good -> spoils(v, good));
        for (ShopWorld.ShopEntry e : shops) {
            if (e.soakedDay == s.day()) continue;
            if (ShopService.loaded(level, e.counter) && level.isLoaded(v.bell)) {
                soak(level, world, v, e, s);
                continue;
            }
            e.soakedDay = s.day();
            if (e.porterDay == s.day()) continue;
            for (String good : List.copyOf(e.shop.storedGoods())) {
                if (spoils(v, good)) e.shop.spoil(good, (int) Math.round(e.shop.stockOf(good) * e.lowShare * Storms.spoilt(s.level())));
            }
        }
    }

    // ---------------------------------------------------------------- the porter

    public static final String COMMAND = BusyBusiness.MOD_ID + "_porter";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("counter", LongArgumentType.longArg())
                .executes(ctx -> hire(ctx.getSource().getPlayerOrException(), BlockPos.of(LongArgumentType.getLong(ctx, "counter"))) ? 1 : 0)));
    }

    /** Somebody lifts what is on the floor before the water comes: paid out of the till, or else in hand. Public for the tests. */
    public static boolean hire(ServerPlayer player, BlockPos counter) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry e = world.shops.get(counter);
        Storms.Storm s = about(level, world, date(level)).orElse(null);
        if (e == null || e.shop == null || !e.owner.equals(player.getUUID()) || s == null || !s.flood() || e.porterDay == s.day()) return false;
        ShopWorld.VillageEntry v = world.villages.get(e.bell);
        String words = v == null ? "storm" : of(v);
        if (since(level, s) >= UP_1) {
            player.sendSystemMessage(Component.translatable("busybusiness." + words + ".porter.late"));
            return false;
        }
        if (!e.shop.takeFromTill(Money.emeralds(PORTER_PRICE))) {
            if (player.getInventory().countItem(Items.EMERALD) < PORTER_PRICE) {
                player.displayClientMessage(Component.translatable("busybusiness.estate.no_money", PORTER_PRICE), true);
                return false;
            }
            player.getInventory().clearOrCountMatchingItems(x -> x.is(Items.EMERALD), PORTER_PRICE, player.inventoryMenu.getCraftSlots());
        }
        e.porterDay = s.day();
        world.setDirty();
        String name = "";
        if (v != null && v.life != null && ShopService.loaded(level, counter)) {
            Villager who = level.getEntitiesOfClass(Villager.class, new AABB(counter).inflate(48, 12, 48), x -> Rounds.isFree(v, x)).stream()
                    .min(java.util.Comparator.comparingDouble(x -> x.blockPosition().distSqr(counter))).orElse(null);
            if (who != null) {
                Rounds.porter(level, v, who, counter);
                name = v.life.person(who.getUUID()).map(p -> p.name()).orElse("");
            }
        }
        player.sendSystemMessage(name.isEmpty() ? Component.translatable("busybusiness." + words + ".porter.done", e.shop.name())
                : Component.translatable("busybusiness." + words + ".porter.goes", name, e.shop.name()));
        return true;
    }

    /** For the player: what is coming, in plain words. */
    public static Component forecast(ServerLevel level, ShopWorld.VillageEntry v) {
        ShopWorld world = ShopWorld.get(level);
        int date = date(level);
        Optional<Storms.Storm> next = about(level, world, date).filter(s -> s.day() >= date && comes(level, v));
        for (int i = 0; i < 5 && next.isEmpty() && (Sandstorms.is(v) || itRains(level, v)); i++) next = ofSeason(level, date + i * 28).filter(s -> s.day() >= date);
        MutableComponent out = next.map(s -> {
            Component kind = Component.translatable(Sandstorms.is(v) ? "commands.busybusiness.sand.kind." + Sandstorms.level(s) : "commands.busybusiness.storm.kind." + s.level());
            int in = s.day() - date;
            return in == 0 ? Component.translatable("commands.busybusiness.storm.today", kind)
                    : in == 1 ? Component.translatable("commands.busybusiness.storm.tomorrow", kind)
                    : Component.translatable("commands.busybusiness.storm.in_days", kind, in);
        }).orElseGet(() -> Component.translatable("commands.busybusiness.storm.none"));
        return Sandstorms.is(v) || itRains(level, v) ? out : out.append(" ").append(Component.translatable("commands.busybusiness.storm.dry"));
    }

    /** For the debug command. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        ShopWorld world = ShopWorld.get(level);
        int date = date(level);
        String water = "";
        if (LAKES.get(v.bell) instanceof Lake lake) {
            int wet = 0, dry = 0, uneven = 0;
            for (int x = -Lake.REACH; x <= Lake.REACH; x++) {
                for (int z = -Lake.REACH; z <= Lake.REACH; z++) {
                    BlockPos p = v.bell.offset(x, 0, z);
                    Integer g = lake.ground(p.getX(), p.getZ());
                    if (g == null || g > lake.street || g < lake.street - lake.low || !lake.isInside(p.getX(), p.getZ())) continue;
                    boolean there = !level.getFluidState(p.atY(g)).isEmpty() || level.getBlockState(p.atY(g)).is(ModContent.FLOOD.get()) || isSoaked(v, p.atY(g - 1));
                    if (there) wet++;
                    else dry++;
                    if (there && lake.top(p.getX(), p.getZ()) < lake.street * 3 + 6) uneven++;
                }
            }
            water = ", water over " + wet + " low places of " + (wet + dry) + ", " + uneven + " of them sloping";
        }
        StringBuilder out = new StringBuilder("date " + date + ", " + weather(level, world, v, date) + ", level " + about(level, world, date).map(Storms.Storm::level).orElse(0) + ", street " + street(level, v, date) + water + ", broken " + v.town.broken.size() + ", sheltering " + SHELTERS.size()
                + ", crier " + CRIERS.get(v.bell) + ", umbrellas " + v.village.villagers().stream().filter(x -> v.village.hasCover(x.id())).count() + (Sandstorms.is(v) ? "; " + Sandstorms.report(level, v) : "") + "; storms:");
        for (int i = 0; i < 4; i++) {
            out.append(ofSeason(level, date + i * 28).map(s -> " day " + s.day() + (s.flood() ? " flood " + s.level() : " rain")).orElse(" none"));
        }
        return out.toString();
    }
}
