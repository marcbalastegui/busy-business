package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Justice;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The gibberish man (DESIGN.md 6, paso 8): some days he wanders about the village talking nonsense, and now and then
 * says something true, wrapped in a riddle: where a chest is buried, or who steals. Some mornings the player wakes to
 * gibberish at the door, and he gives them an errand that sounds absurd and turns out to make sense. Under the
 * visions of the herb smoke, everything he says is clear.
 */
public final class Gibberish {
    private Gibberish() {}

    /** What he asks: to ring the village's bell at night, to give a flower to somebody, or to dig somewhere. */
    public enum Errand { BELL, FLOWER, DIG }

    /** Saved as JSON. */
    public static final class Mission {
        public Errand errand;
        public long bell;
        /** Whom the flower is for. */
        public String who, name;
    }

    /** One day in so many he is about; one talk a day in so many says something true; one morning in so many he calls. */
    private static final int ABOUT = 3, TRUE_ONE_IN = 4;
    public static double knocks = 0.25;
    private static final int NONSENSE = 8;
    /** Ticks he waits at the door, and is about when brought by command. */
    private static final int WAITS = 20 * 120, BROUGHT = 20 * 300;
    /** Rings, and within how many ticks. */
    private static final int RINGS = 3, RINGS_WITHIN = 20 * 10;
    /** Nights nobody steals after the bell; what the one with the flower thinks of the player. */
    private static final int QUIET = 3;
    private static final double FLOWER = 15;
    /** Blocks from the bell at which the chest is buried, and how deep. */
    private static final int CHEST_FROM = 24, CHEST_TO = 52, DEEP = 3;

    /** He stands somewhere now, by the village's bell: not saved. */
    private static final class Visit {
        UUID entity;
        long until;
        /** Whose door he is at, and the door; null when he is just about. */
        UUID player;
        BlockPos door;
    }

    private static final Map<BlockPos, Visit> VISITS = new HashMap<>();
    private static final Map<UUID, int[]> RUNG = new HashMap<>();
    private static final Map<UUID, Long> RUNG_AT = new HashMap<>();

    // ---------------------------------------------------------------- being about

    static void tick(ServerLevel level, ShopWorld world) {
        long day = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            Visit visit = VISITS.get(v.bell);
            if (visit != null) {
                if (!(level.getEntity(visit.entity) instanceof Villager mc)) {
                    VISITS.remove(v.bell);
                } else if (level.getGameTime() > visit.until || visit.player == null && Keys.isNight(level) && !brought(visit)) {
                    Oddfolk.vanish(level, mc);
                    VISITS.remove(v.bell);
                } else {
                    Oddfolk.watch(level, mc, 12);
                    atTheDoor(level, world, v, visit, mc);
                }
                continue;
            }
            long hour = level.getDayTime() % 24000L;
            if (Regions.enabled && hour > 2000 && hour < 10000 && Math.floorMod(day + v.bell.asLong() * 31, ABOUT) == 0
                    && Oddfolk.playerNear(level, v.bell, 48)) {
                Dealer.alley(level, v, day * 13 + 5).ifPresent(at -> come(level, v, at, 24000));
            }
        }
    }

    private static boolean brought(Visit v) { return v.door != null; }

    private static Visit come(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at, int ticks) {
        Visit old = VISITS.remove(v.bell);
        if (old != null && level.getEntity(old.entity) != null) level.getEntity(old.entity).discard();
        Villager mc = Oddfolk.stand(level, null, "gibberish", Component.translatable("busybusiness.gibberish.name"),
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mc.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
        Visit visit = new Visit();
        visit.entity = mc.getUUID();
        visit.until = level.getGameTime() + ticks;
        VISITS.put(v.bell, visit);
        return visit;
    }

    /** For trying it out ({@code /busybusiness gibberish}): he comes to the player, as if calling on them. */
    public static void bring(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        call(level, v, player, BROUGHT);
    }

    // ---------------------------------------------------------------- at the door in the morning

    /** The player slept until the morning (not who gets up in the middle of the night). */
    public static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.updateLevel() || event.wakeImmediately()) return;
        ServerLevel level = player.serverLevel();
        if (level.getRandom().nextDouble() >= knocks) return;
        Crimes.village(level, player.blockPosition())
                .filter(v -> !ShopWorld.get(level).odd.missions.containsKey(player.getUUID().toString()))
                .ifPresent(v -> call(level, v, player, WAITS));
    }

    /** He stands outside the nearest door (or a few steps away, without one) and talks. Public for the game tests. */
    public static Optional<UUID> call(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int ticks) {
        BlockPos me = player.blockPosition();
        BlockPos door = null;
        for (BlockPos p : BlockPos.withinManhattan(me, 10, 4, 10)) {
            var s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                door = p.immutable();
                break;
            }
        }
        BlockPos at = null;
        if (door != null) {
            Direction out = level.getBlockState(door).getValue(DoorBlock.FACING);
            BlockPos a = door.relative(out), b = door.relative(out.getOpposite());
            // Outside: under the open sky, or if both are, the one further from the player.
            boolean skyA = level.canSeeSky(a.above()), skyB = level.canSeeSky(b.above());
            at = skyA != skyB ? skyA ? a : b : a.distSqr(me) > b.distSqr(me) ? a : b;
            at = CustomerVisits.standable(level, at);
        }
        if (at == null) at = CustomerVisits.standable(level, Oddfolk.surface(level, me.offset(3, 0, 1)));
        if (at == null) return Optional.empty();
        Visit visit = come(level, v, at, ticks);
        visit.player = player.getUUID();
        visit.door = door;
        for (int i = 0; i < 3; i++) {
            BlockPos from = at;
            float pitch = 0.6f + i * 0.35f;
            level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount() + i * 12, () ->
                    level.playSound(null, from, SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.5f, pitch)));
        }
        player.sendSystemMessage(Component.translatable(door != null ? "busybusiness.gibberish.at_the_door"
                : "busybusiness.gibberish.outside"));
        return Optional.of(visit.entity);
    }

    /** The player opened to him: he says what he came for. */
    private static void atTheDoor(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Visit visit, Villager mc) {
        if (visit.player == null || visit.door == null || !(level.getPlayerByUUID(visit.player) instanceof ServerPlayer p)
                || p.distanceTo(mc) > 6) return;
        var s = level.getBlockState(visit.door);
        if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.OPEN)
                && !world.odd.missions.containsKey(p.getUUID().toString())) send(level, v, p, mc);
    }

    // ---------------------------------------------------------------- what he says

    static boolean understands(ServerPlayer player) { return player.hasEffect(ModContent.VISIONS); }

    static void talk(ServerLevel level, ServerPlayer player, Entity target) {
        BlockPos bell = BlockPos.of(target.getPersistentData().getLong(Oddfolk.TAG + "_bell"));
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(bell);
        Visit visit = VISITS.get(bell);
        if (v == null || v.life == null || visit == null) return;
        level.playSound(null, target.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1f, 0.6f);
        Mission has = world.odd.missions.get(player.getUUID().toString());
        if (has != null) {
            tellMission(level, world, player, has);
            return;
        }
        if (player.getUUID().equals(visit.player)) {
            send(level, v, player, target);
            return;
        }
        // The same all day: asking again does not help.
        Random day = new Random(level.getDayTime() / 24000L * 7919 + player.getUUID().getLeastSignificantBits() + bell.asLong());
        if (understands(player) || day.nextInt(TRUE_ONE_IN) == 0) {
            clue(level, world, v, player);
        } else {
            says(player, Component.translatable("busybusiness.gibberish.nonsense." + day.nextInt(NONSENSE)));
        }
    }

    private static void says(ServerPlayer player, Component what) {
        Oddfolk.say(player, Component.translatable("busybusiness.gibberish.name"), what);
    }

    /** Something true: who steals here, or where the chest is. */
    private static void clue(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ServerPlayer player) {
        boolean clear = understands(player);
        Optional<Person> thief = v.life.justice().thefts().stream().filter(t -> !t.caught())
                .flatMap(t -> v.life.person(t.thief()).stream()).findFirst();
        if (thief.isPresent()) {
            says(player, clear ? Component.translatable("busybusiness.gibberish.thief.clear", thief.get().name())
                    : Component.translatable("busybusiness.gibberish.thief", thief.get().given().substring(0, 1),
                    thief.get().surname().substring(0, 1)));
            return;
        }
        Optional<BlockPos> chest = chest(level, world, v);
        if (chest.isEmpty()) {
            says(player, Component.translatable("busybusiness.gibberish.nonsense.0"));
            return;
        }
        says(player, where("busybusiness.gibberish.chest", clear, v.bell, chest.get()));
    }

    /** So many steps towards the rising sun and so many towards the cold; or, clear, the directions and the numbers. */
    private static Component where(String key, boolean clear, BlockPos bell, BlockPos at) {
        int dx = at.getX() - bell.getX(), dz = at.getZ() - bell.getZ();
        String way = clear ? "busybusiness.gibberish.way." : "busybusiness.gibberish.riddle.";
        return Component.translatable(clear ? key + ".clear" : key,
                Math.abs(dx), Component.translatable(way + (dx >= 0 ? "east" : "west")),
                Math.abs(dz), Component.translatable(way + (dz >= 0 ? "south" : "north")));
    }

    // ---------------------------------------------------------------- the errands

    private static void send(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, Entity him) {
        ShopWorld world = ShopWorld.get(level);
        Errand errand = Errand.values()[level.getRandom().nextInt(Errand.values().length)];
        give(level, world, v, player, errand);
    }

    /** Public for the game tests. */
    public static void give(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ServerPlayer player, Errand errand) {
        Mission m = new Mission();
        m.bell = v.bell.asLong();
        m.errand = errand;
        if (errand == Errand.FLOWER) {
            List<Person> people = v.life.people().stream().filter(p -> !p.isChild()
                    && level.getEntity(p.id()) instanceof Villager).toList();
            if (people.isEmpty()) m.errand = Errand.BELL;
            else {
                Person p = people.get(level.getRandom().nextInt(people.size()));
                m.who = p.id().toString();
                m.name = p.name();
            }
        }
        if (m.errand == Errand.DIG && chest(level, world, v).isEmpty()) m.errand = Errand.BELL;
        world.odd.missions.put(player.getUUID().toString(), m);
        world.setDirty();
        tellMission(level, world, player, m);
    }

    private static void tellMission(ServerLevel level, ShopWorld world, ServerPlayer player, Mission m) {
        boolean clear = understands(player);
        String key = "busybusiness.gibberish.errand." + m.errand.name().toLowerCase(java.util.Locale.ROOT);
        Long chest = world.odd.chests.get(String.valueOf(m.bell));
        if (m.errand == Errand.DIG && chest != null) says(player, where(key, clear, BlockPos.of(m.bell), BlockPos.of(chest)));
        else says(player, Component.translatable(clear ? key + ".clear" : key, m.name == null ? "" : m.name));
        player.sendSystemMessage(Component.translatable("busybusiness.gibberish.noted"));
    }

    private static Optional<Mission> mission(ShopWorld world, ServerPlayer player, Errand errand) {
        return Optional.ofNullable(world.odd.missions.get(player.getUUID().toString())).filter(m -> m.errand == errand);
    }

    private static void done(ServerLevel level, ShopWorld world, ServerPlayer player) {
        world.odd.missions.remove(player.getUUID().toString());
        world.setDirty();
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    /** The bell rung three times at night; and the buried chest found. */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getLevel() instanceof ServerLevel level) || player.isSpectator()) return;
        var state = level.getBlockState(event.getPos());
        if (state.is(Blocks.BELL)) ring(level, player, event.getPos());
        else if (state.is(Blocks.CHEST)) found(level, player, event.getPos());
    }

    /** Public for the game tests. */
    public static void ring(ServerLevel level, ServerPlayer player, BlockPos at) {
        ShopWorld world = ShopWorld.get(level);
        Optional<Mission> m = mission(world, player, Errand.BELL);
        ShopWorld.VillageEntry v = m.map(x -> world.villages.get(BlockPos.of(x.bell))).orElse(null);
        if (v == null || v.life == null || !at.closerThan(v.bell, 4) || !Keys.isNight(level)) return;
        int[] times = RUNG.computeIfAbsent(player.getUUID(), k -> new int[1]);
        if (level.getGameTime() - RUNG_AT.getOrDefault(player.getUUID(), 0L) > RINGS_WITHIN) times[0] = 0;
        if (times[0] == 0) RUNG_AT.put(player.getUUID(), level.getGameTime());
        if (++times[0] < RINGS) return;
        RUNG.remove(player.getUUID());
        int today = ShopService.today(v);
        v.life.justice().quiet(today + QUIET);
        player.sendSystemMessage(Component.translatable("busybusiness.gibberish.done.bell", QUIET));
        // Whoever was out with something that was not theirs is caught in the light of the windows.
        v.life.justice().thefts().stream().filter(t -> !t.caught() && v.life.person(t.thief()).isPresent())
                .map(Justice.Theft::thief).findFirst().ifPresent(thief -> {
                    String name = v.life.person(thief).orElseThrow().name();
                    v.life.justice().catchThief(today, thief);
                    player.sendSystemMessage(Component.translatable("busybusiness.gibberish.done.bell_thief", name));
                });
        done(level, world, player);
    }

    /** A flower to whom he said: it was their birthday, nobody remembered, and they tell the player something. */
    static boolean flower(ServerLevel level, ServerPlayer player, Villager mc) {
        ItemStack hand = player.getMainHandItem();
        if (!hand.is(ItemTags.FLOWERS)) return false;
        ShopWorld world = ShopWorld.get(level);
        Optional<Mission> m = mission(world, player, Errand.FLOWER).filter(x -> mc.getUUID().toString().equals(x.who));
        ShopWorld.VillageEntry v = m.map(x -> world.villages.get(BlockPos.of(x.bell))).orElse(null);
        if (v == null || v.life == null) return false;
        hand.consume(1, player);
        v.life.standing().touch(player.getUUID(), mc.getUUID(), FLOWER);
        level.sendParticles(ParticleTypes.HEART, mc.getX(), mc.getY() + 2, mc.getZ(), 5, 0.4, 0.3, 0.4, 0);
        Oddfolk.say(player, mc.getDisplayName(), Component.translatable("busybusiness.gibberish.done.flower"));
        chest(level, world, v).ifPresent(c -> Oddfolk.say(player, mc.getDisplayName(),
                where("busybusiness.gibberish.chest", true, v.bell, c)));
        done(level, world, player);
        return true;
    }

    /** Public for the game tests. */
    public static void found(ServerLevel level, ServerPlayer player, BlockPos at) {
        ShopWorld world = ShopWorld.get(level);
        Optional<String> bell = world.odd.chests.entrySet().stream().filter(e -> e.getValue() == at.asLong())
                .map(Map.Entry::getKey).findFirst();
        if (bell.isEmpty()) return;
        world.odd.chests.remove(bell.get());
        world.setDirty();
        player.sendSystemMessage(Component.translatable("busybusiness.gibberish.done.chest"));
        if (mission(world, player, Errand.DIG).filter(m -> String.valueOf(m.bell).equals(bell.get())).isPresent()) {
            done(level, world, player);
        }
    }

    // ---------------------------------------------------------------- the buried chest

    /** The chest buried round this village: put there the first time somebody speaks of it. Public for the tests. */
    public static Optional<BlockPos> chest(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        String key = String.valueOf(v.bell.asLong());
        Long known = world.odd.chests.get(key);
        if (known != null) {
            BlockPos at = BlockPos.of(known);
            if (!level.isLoaded(at) || level.getBlockState(at).is(Blocks.CHEST)) return Optional.of(at);
            world.odd.chests.remove(key); // somebody dug it up without opening it
        }
        var random = level.getRandom();
        for (int i = 0; i < 60; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = CHEST_FROM + random.nextDouble() * (CHEST_TO - CHEST_FROM);
            BlockPos guess = v.bell.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            if (!level.isLoaded(guess)) continue;
            BlockPos at = Oddfolk.surface(level, guess).below(DEEP);
            if (Crimes.isHouse(level, v, at.above(DEEP)) || !buriable(level, at)) continue;
            level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
            if (level.getBlockEntity(at) instanceof ChestBlockEntity chest) fill(chest, random.nextLong());
            world.odd.chests.put(key, at.asLong());
            world.setDirty();
            return Optional.of(at);
        }
        return Optional.empty();
    }

    /** Wild earth, sand or stone all round, so that nothing shows. */
    private static boolean buriable(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, DEEP - 1, 1))) {
            var s = level.getBlockState(p);
            if (!s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND) && !s.is(BlockTags.BASE_STONE_OVERWORLD)
                    && !s.is(Blocks.SANDSTONE) && !s.is(Blocks.GRAVEL)) return false;
        }
        return true;
    }

    private static void fill(ChestBlockEntity chest, long seed) {
        Random r = new Random(seed);
        List<Item> odd = List.of(Items.SADDLE, Items.NAME_TAG, Items.MUSIC_DISC_13, Items.SPYGLASS, Items.GOLDEN_APPLE);
        chest.setItem(r.nextInt(9), new ItemStack(Items.EMERALD, 6 + r.nextInt(10)));
        chest.setItem(9 + r.nextInt(9), new ItemStack(Items.GOLD_INGOT, 2 + r.nextInt(5)));
        chest.setItem(18 + r.nextInt(9), new ItemStack(odd.get(r.nextInt(odd.size()))));
    }
}
