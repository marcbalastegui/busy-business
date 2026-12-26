package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.FloodBlock;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Storms;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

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
    private static final int RAINS_FROM = 300, RAINS_UNTIL = 24000,
            UP_1 = 5000, UP_2 = 6000, UP_3 = 7000, SOAKED = 7600, DOWN_2 = 28000, DOWN_1 = 29500, GONE = 31000, SWEPT = 34000;
    /** The hours of the crier, and ticks between one cry and the next. */
    private static final int CRIES_FROM = 1000, CRIES_UNTIL = 9000, CRIES_EVERY = 340;
    public static final int PORTER_PRICE = 3;
    /** Chunks looked at each tick while the water moves. */
    private static final int CHUNKS_A_TICK = 2;
    /** Round the bell all is village, and so is this near to a house; how far the water gets in under a roof. */
    private static final int MIDDLE = 56, OFF = 14, INSIDE = 5;
    /** How much lower than the street the ground may be and still be flooded. */
    private static final int LOWER = 6;
    private static final int SHELTERED = 20 * 45;

    private record Street(int level, int date, int height) {}
    private record Shelter(ServerLevel level, BlockPos bell, BlockPos home, long until) {}

    private static final Map<BlockPos, Street> STREETS = new HashMap<>();
    private static final Map<BlockPos, Integer> SWEEP = new HashMap<>();
    private static final Map<UUID, Shelter> SHELTERS = new HashMap<>();
    private static final Map<BlockPos, UUID> CRIERS = new HashMap<>();
    /** Who has been told, of what and when. */
    private static final Set<String> TOLD = new HashSet<>();
    /** Whether the rain that falls is ours to stop. */
    private static boolean raining;

    // ---------------------------------------------------------------- when

    private static int date(ServerLevel level) { return (int) Math.floorDiv(level.getDayTime(), 24000L); }

    /** The storm about on this date, the day before and the day after included. */
    public static Optional<Storms.Storm> about(ServerLevel level, ShopWorld world, int date) {
        if (level.dimension() != Level.OVERWORLD) return Optional.empty();
        if (world.stormDay >= 0 && Math.abs(date - world.stormDay) <= 1) return Optional.of(new Storms.Storm(world.stormDay, world.stormFlood));
        if (!level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) return Optional.empty();
        return ofSeason(level, date).filter(s -> Math.abs(date - s.day()) <= 1);
    }

    /** The calendar of the villages is a day ahead of the world's days, which start with 0. */
    private static Optional<Storms.Storm> ofSeason(ServerLevel level, int date) {
        return Storms.ofSeason(level.getSeed(), date + 1).map(s -> new Storms.Storm(s.day() - 1, s.flood()));
    }

    /** One for this date, whatever the calendar says: for the debug command and the tests. */
    public static void force(ServerLevel level, int date, boolean flood) {
        ShopWorld world = ShopWorld.get(level);
        world.stormDay = date;
        world.stormFlood = flood;
        STREETS.clear();
        TOLD.clear();
        world.setDirty();
    }

    /** Where it never rains, or it snows, there is no storm. */
    private static boolean rainsAt(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getBiome(v.bell).value().getPrecipitationAt(v.bell) == Biome.Precipitation.RAIN;
    }

    private static Storms.Weather weather(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, int date) {
        return about(level, world, date).filter(s -> rainsAt(level, v)).map(s -> Storms.weather(s, date)).orElse(Storms.Weather.FAIR);
    }

    /** Ticks since the dawn of the storm. */
    private static long since(ServerLevel level, Storms.Storm s) { return level.getDayTime() - s.day() * 24000L; }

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
            Storms.Weather w = storm.isEmpty() ? Storms.Weather.FAIR : weather(level, world, v, date);
            if (w != v.village.weather() || w != Storms.Weather.FAIR && level.getGameTime() % 200 == 0) v.village.setWeather(w);
        }
        sky(level, world, here);
        if (storm.isEmpty()) {
            if (!CRIERS.isEmpty()) CRIERS.clear();
            if (!SHELTERS.isEmpty()) SHELTERS.clear();
            // Whoever nobody saw put it away.
            if (level.getGameTime() % 200 < 20) here.forEach(v -> umbrellas(level, world, v));
            return;
        }
        Storms.Storm s = storm.get();
        long t = since(level, s);
        for (ShopWorld.VillageEntry v : here) {
            if (!rainsAt(level, v) || v.life.occupied()) continue;
            if (t < 0) warn(level, world, v, s, t + 24000);
            else {
                CRIERS.remove(v.bell);
                umbrellas(level, world, v);
                if (s.flood() && t >= SOAKED && t < GONE) {
                    for (ShopWorld.ShopEntry e : world.shops.values()) {
                        if (v.bell.equals(e.bell) && e.shop != null && e.soakedDay != s.day() && ShopService.loaded(level, e.counter)) soak(level, world, v, e, s);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- the sky

    private static void sky(ServerLevel level, ShopWorld world, List<ShopWorld.VillageEntry> here) {
        boolean pours = pours(level, world) && here.stream().anyMatch(v -> rainsAt(level, v));
        if (!pours && !raining) return;
        if (pours && !level.getLevelData().isRaining()) level.setWeatherParameters(0, 24000, true, false);
        if (!pours) level.setWeatherParameters(12000, 0, false, false);
        raining = pours;
        // As dark as in a thunderstorm, but with no lightning: that would set the village on fire.
        var dark = new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, pours ? 0.85f : 0);
        for (ServerPlayer p : level.players()) {
            p.connection.send(dark);
            if (pours && level.random.nextInt(35) == 0) p.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.35f, 0.5f + level.random.nextFloat() * 0.2f);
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
            String key = !s.flood() ? "rain" : e.lowShare > 0 ? "flood" : "dry";
            owner.sendSystemMessage(Component.translatable("busybusiness.storm.shop." + key, e.shop.name()));
            if (!key.equals("flood") || e.porterDay == s.day()) continue;
            Component hire = Component.translatable("busybusiness.storm.porter", PORTER_PRICE);
            MutableComponent button = Component.literal("[").append(hire).append("]").withStyle(x -> x.withColor(ChatFormatting.GOLD)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + e.counter.asLong()))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("busybusiness.storm.porter.hint"))));
            owner.sendSystemMessage(button);
        }
        if (time >= CRIES_UNTIL) {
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
                Component.translatable("busybusiness.storm.crier." + (s.flood() ? "flood" : "rain")));
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(who) < 48 && TOLD.add(p.getUUID() + "/" + v.bell.asLong() + "/" + s.day())) p.sendSystemMessage(says);
        }
    }

    /** Who cries it in this village now. */
    public static Optional<Villager> crierOf(ServerLevel level, BlockPos bell) {
        return Optional.ofNullable(CRIERS.get(bell)).map(level::getEntity).filter(Villager.class::isInstance).map(Villager.class::cast);
    }

    // ---------------------------------------------------------------- in the rain

    public static boolean isBusy(UUID id) { return SHELTERS.containsKey(id) || CRIERS.containsValue(id); }

    /** Those with an umbrella put it up when they are out; the others go home. */
    private static void umbrellas(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        boolean pours = pours(level, world);
        long time = Math.floorMod(level.getDayTime(), 24000L), now = level.getGameTime();
        Set<Villager> near = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 48)) near.addAll(level.getEntitiesOfClass(Villager.class, new AABB(p.blockPosition()).inflate(56, 24, 56)));
        }
        for (Villager mc : near) {
            boolean out = pours && mc.isAlive() && !mc.isBaby() && !mc.isSleeping() && level.canSeeSky(mc.blockPosition().above()), has = v.village.hasUmbrella(mc.getUUID());
            ItemStack hand = mc.getMainHandItem();
            if (out && has && hand.isEmpty()) {
                mc.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.UMBRELLA.get()));
                mc.setDropChance(EquipmentSlot.MAINHAND, 0);
            } else if (!(out && has) && hand.is(ModContent.UMBRELLA.get())) mc.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (!out || has || time > 11000 || SHELTERS.containsKey(mc.getUUID())
                    || !Rounds.isAvailable(v, mc) && !(Workers.isOnShift(mc.getUUID()) && Rounds.canGoOn(v, mc))) continue;
            BlockPos home = mc.getBrain().getMemory(MemoryModuleType.HOME).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
            if (home == null || !home.closerThan(mc.blockPosition(), 96)) continue;
            Rounds.callAway(mc);
            SHELTERS.put(mc.getUUID(), new Shelter(level, v.bell, home, now + SHELTERED + level.random.nextInt(SHELTERED)));
        }
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        if (!SHELTERS.isEmpty()) {
            boolean pours = pours(level, world);
            SHELTERS.entrySet().removeIf(e -> {
                Shelter s = e.getValue();
                if (s.level != level) return s.level.getServer() != level.getServer();
                ShopWorld.VillageEntry v = world.villages.get(s.bell);
                if (v == null || !pours || now >= s.until || !(level.getEntity(e.getKey()) instanceof Villager mc) || !Rounds.canGoOn(v, mc)) return true;
                if (level.canSeeSky(mc.blockPosition().above())) {
                    Rounds.walk(mc, s.home, 1);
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
        if (storm.isEmpty() || !storm.get().flood()) return;
        long t = since(level, storm.get());
        if (t < UP_1 || t > SWEPT) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life != null && level.isLoaded(v.bell) && rainsAt(level, v)) sweep(level, v, storm.get(), stage(t));
        }
    }

    // ---------------------------------------------------------------- the water

    /** How deep it is now, 0 to 3. */
    private static int stage(long t) {
        return t < UP_1 || t >= GONE ? 0 : t < UP_2 || t >= DOWN_1 ? 1 : t < UP_3 || t >= DOWN_2 ? 2 : 3;
    }

    /** Whether there should be water about this place now. */
    public static boolean isFlooding(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        Optional<Storms.Storm> s = about(level, world, date(level));
        return s.isPresent() && s.get().flood() && stage(since(level, s.get())) > 0
                && world.villages.values().stream().anyMatch(v -> v.life != null && v.bell.closerThan(pos, ShopService.radius(v) + 48));
    }

    /**
     * The height at which people walk in most of the streets round the bell: the water covers that and what is lower.
     * A yard, a step or a floor above it stays dry.
     */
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
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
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
        STREETS.put(v.bell, new Street(server, date, best));
        return best;
    }

    /** How deep it may get here, 0 to 3: shallower towards the edge of the village, which is no straight line. */
    private static int deepest(ShopWorld.VillageEntry v, int x, int z) {
        double dx = x - v.bell.getX(), dz = z - v.bell.getZ(), in = MIDDLE - Math.sqrt(dx * dx + dz * dz);
        if (in < 9) {
            for (BoundingBox b : v.town.houses) {
                double hx = Math.max(0, Math.max(b.minX() - x, x - b.maxX())), hz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
                if (hx < OFF && hz < OFF) in = Math.max(in, OFF - Math.sqrt(hx * hx + hz * hz));
            }
        }
        in += 2 * Math.sin(x * 0.31) + 2 * Math.cos(z * 0.27);
        return in <= 0 ? 0 : in < 2.5 ? 1 : in < 5 ? 2 : 3;
    }

    private static void sweep(ServerLevel level, ShopWorld.VillageEntry v, Storms.Storm s, int stage) {
        int r = (Math.max(MIDDLE, ShopService.radius(v)) + OFF >> 4) + 1, side = 2 * r + 1, n = SWEEP.merge(v.bell, 1, Integer::sum);
        for (int i = 0; i < CHUNKS_A_TICK; i++) {
            int k = Math.floorMod(n * CHUNKS_A_TICK + i, side * side);
            chunk(level, v, (v.bell.getX() >> 4) - r + k % side, (v.bell.getZ() >> 4) - r + k / side, street(level, v, s.day()), stage);
        }
    }

    /** All of it at once. For the tests. */
    public static void sweepAll(ServerLevel level, ShopWorld.VillageEntry v) {
        about(level, ShopWorld.get(level), date(level)).ifPresent(s -> {
            for (int i = 0; i < 1000; i++) sweep(level, v, s, s.flood() ? stage(since(level, s)) : 0);
        });
    }

    private static void chunk(ServerLevel level, ShopWorld.VillageEntry v, int cx, int cz, int street, int stage) {
        if (level.getChunkSource().getChunkNow(cx, cz) == null) return;
        for (int x = cx << 4; x < (cx + 1) << 4; x++) {
            for (int z = cz << 4; z < (cz + 1) << 4; z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y > street || y < street - LOWER) continue;
                int here = deepest(v, x, z);
                if (here == 0) continue;
                BlockPos p = new BlockPos(x, y, z);
                int depth = Math.min(stage, here);
                if (!put(level, p, depth)) continue;
                // And in under the awnings, and through an open door; not into the neighbours' houses.
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    for (int i = 1; i <= INSIDE; i++) {
                        BlockPos q = p.relative(d, i);
                        if (!level.isLoaded(q) || level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()) <= y
                                || v.town.isHouse(q) || v.town.isBuilding(q) || !put(level, q, depth)) break;
                    }
                }
            }
        }
    }

    /** Only where there is nothing, over ground that holds it. Returns whether there is, or was, water here. */
    private static boolean put(ServerLevel level, BlockPos p, int depth) {
        BlockState is = level.getBlockState(p);
        boolean water = is.is(ModContent.FLOOD.get());
        if (!water && !is.isAir()) return false;
        if (depth == 0) {
            if (water) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            return true;
        }
        if (!water) {
            BlockState under = level.getBlockState(p.below());
            if (!under.isFaceSturdy(level, p.below(), Direction.UP) && !under.is(Blocks.DIRT_PATH) && !under.is(Blocks.FARMLAND)
                    && under.getFluidState().isEmpty()) return false;
        } else if (is.getValue(FloodBlock.DEPTH) == depth) return true;
        level.setBlock(p, ModContent.FLOOD.get().defaultBlockState().setValue(FloodBlock.DEPTH, depth), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }

    // ---------------------------------------------------------------- the goods

    /** Whether the water gets to this storeroom: it is no higher than the street. */
    private static boolean isLow(ServerLevel level, ShopWorld.VillageEntry v, BlockPos storeroom) {
        return storeroom.getY() <= street(level, v, date(level)) && deepest(v, storeroom.getX(), storeroom.getZ()) > 0;
    }

    /** Which part of the shop's goods is at the height of the street: for when nobody is there to see it. */
    static void measure(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ShopWorld.ShopEntry e) {
        if (!level.isLoaded(v.bell)) return;
        int all = 0, low = 0;
        for (StoreroomBlockEntity s : ShopService.storeroomsOf(level, world, e)) {
            boolean wet = isLow(level, v, s.getBlockPos());
            for (int i = 0; i < s.getContainerSize(); i++) {
                ItemStack stack = s.getItem(i);
                if (stack.isEmpty() || !ShopService.isGood(ShopService.goodId(stack))) continue;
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
            if (owner != null) owner.sendSystemMessage(Component.translatable("busybusiness.storm.saved", e.shop.name()));
            return;
        }
        int lost = 0;
        for (StoreroomBlockEntity room : ShopService.storeroomsOf(level, world, e)) {
            if (!isLow(level, v, room.getBlockPos())) continue;
            for (int i = 0; i < room.getContainerSize(); i++) {
                ItemStack stack = room.getItem(i);
                String good = ShopService.goodId(stack);
                if (stack.isEmpty() || !ShopService.isGood(good) || !Storms.spoils(good)) continue;
                int n = (int) (stack.getCount() * Storms.SPOILT + level.random.nextDouble());
                n = e.shop.spoil(good, n);
                room.removeItem(i, n);
                lost += n;
            }
            room.setChanged();
        }
        if (owner != null && lost > 0) owner.sendSystemMessage(Component.translatable("busybusiness.storm.lost", lost, e.shop.name()));
    }

    /**
     * What the storm does to the day a village lives, watched or not: before its shopping, with the prices and the stock
     * of that day already set.
     *
     * @param date the day of the world it was, and {@code calendar} the same in the village's calendar
     */
    static void live(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, List<ShopWorld.ShopEntry> shops, int date, int calendar) {
        Storms.Weather w = weather(level, world, v, date);
        v.village.setWeather(w);
        if (w != Storms.Weather.STORM) return;
        Storms.Storm s = about(level, world, date).orElseThrow();
        v.life.chronicle().write(calendar, s.flood() ? Chronicle.Kind.FLOOD : Chronicle.Kind.STORM, null, "", "", "");
        if (!s.flood()) return;
        v.life.flooded(Storms.SPOILT_IN_STORES);
        for (ShopWorld.ShopEntry e : shops) {
            if (e.soakedDay == s.day()) continue;
            if (ShopService.loaded(level, e.counter) && level.isLoaded(v.bell)) {
                soak(level, world, v, e, s);
                continue;
            }
            e.soakedDay = s.day();
            if (e.porterDay == s.day()) continue;
            for (String good : List.copyOf(e.shop.storedGoods())) {
                if (Storms.spoils(good)) e.shop.spoil(good, (int) Math.round(e.shop.stockOf(good) * e.lowShare * Storms.SPOILT));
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
        if (since(level, s) >= UP_1) {
            player.sendSystemMessage(Component.translatable("busybusiness.storm.porter.late"));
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
        ShopWorld.VillageEntry v = world.villages.get(e.bell);
        if (v != null && v.life != null && ShopService.loaded(level, counter)) {
            Villager who = level.getEntitiesOfClass(Villager.class, new AABB(counter).inflate(48, 12, 48), x -> Rounds.isFree(v, x)).stream()
                    .min(java.util.Comparator.comparingDouble(x -> x.blockPosition().distSqr(counter))).orElse(null);
            if (who != null) {
                Rounds.porter(level, v, who, counter);
                name = v.life.person(who.getUUID()).map(p -> p.name()).orElse("");
            }
        }
        player.sendSystemMessage(name.isEmpty() ? Component.translatable("busybusiness.storm.porter.done", e.shop.name())
                : Component.translatable("busybusiness.storm.porter.goes", name, e.shop.name()));
        return true;
    }

    /** For the debug command. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        ShopWorld world = ShopWorld.get(level);
        int date = date(level);
        StringBuilder out = new StringBuilder("date " + date + ", " + weather(level, world, v, date) + ", street " + street(level, v, date) + ", sheltering " + SHELTERS.size()
                + ", crier " + CRIERS.get(v.bell) + ", umbrellas " + v.village.villagers().stream().filter(x -> v.village.hasUmbrella(x.id())).count() + "; storms:");
        for (int i = 0; i < 4; i++) {
            out.append(ofSeason(level, date + i * 28).map(s -> " day " + s.day() + (s.flood() ? " flood" : " rain")).orElse(" none"));
        }
        return out.toString();
    }
}
