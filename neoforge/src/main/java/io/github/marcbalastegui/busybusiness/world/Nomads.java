package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.datafixers.util.Pair;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The nomad (DESIGN.md 6, paso 8): unlike the hikers, he gives places. One at a time in the world, camping alone far
 * from the villages with his bed roll. Food and talk on a couple of days make him a friend, and then he leads the
 * player on foot to a village heard of, to an estate or to something old. He stops when the player falls behind and
 * camps at night, never stays, and gives his spare roll the first time they arrive.
 */
public final class Nomads {
    private Nomads() {}

    public static final String COMMAND = BusyBusiness.MOD_ID + "_nomad";
    /** Chance every half minute that he camps near a player far from everything. */
    public static double chance = 1 / 60.0;
    private static final int LOOK_EVERY = 20 * 30;
    /** Days he stays in a place, and after arriving somewhere with the player. */
    private static final int STAYS = 4, STAYS_THERE = 1;
    /** Favours (a meal and a talk, each once a day) until he is a friend. */
    public static final int FRIEND = 3;
    /** Further than this from the player he waits; this near the place, they are there; steps ahead he aims at. */
    private static final int WAITS = 20, ARRIVED = 28, STEP = 14;
    /** Seconds without getting anywhere after which he is taken a little ahead (a cliff, a river). */
    private static final int STUCK = 10;
    /** How far the old places are looked for, in the structures' own cells. */
    private static final int RUIN_CELLS = 4;
    private static final List<ResourceKey<Structure>> RUINS = List.of(BuiltinStructures.DESERT_PYRAMID,
            BuiltinStructures.JUNGLE_TEMPLE, BuiltinStructures.WOODLAND_MANSION, BuiltinStructures.IGLOO,
            BuiltinStructures.SWAMP_HUT, BuiltinStructures.PILLAGER_OUTPOST);

    /** Saved as JSON. */
    public static final class Nomad {
        public String name;
        public long at;
        /** The last day he stays here, if he leads nobody. */
        public int until;
        /** The foot of his roll and his fire, or 0 while he walks. */
        public long roll, fire;
        /** Whom he leads, where to, and what is there. */
        public String leads;
        public int toX, toZ;
        public String what, place;
    }

    private static UUID entity;
    private static Vec3 last = Vec3.ZERO;
    private static int still, asked;

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        Nomad n = world.odd.nomad;
        if (n == null) {
            if (!Regions.enabled || level.getGameTime() % LOOK_EVERY != 0) return;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || level.random.nextDouble() >= chance || Hikers.nearAnything(world, p.blockPosition())) continue;
                if (camp(level, world, p).isPresent()) return;
            }
            return;
        }
        BlockPos at = BlockPos.of(n.at);
        if (n.leads == null && FarVillages.date(level) > n.until) {
            if (n.roll == 0 || level.isLoaded(at)) leave(level, world);
            return;
        }
        ServerPlayer led = n.leads == null ? null
                : level.getPlayerByUUID(UUID.fromString(n.leads)) instanceof ServerPlayer p ? p : null;
        if (!level.isLoaded(at) || !Oddfolk.playerNear(level, at, 96)) return;
        Villager mc = there(level, n, at);
        boolean walks = n.leads != null && led != null && !Keys.isNight(level);
        if (!walks) {
            if (n.roll == 0) settle(level, world, n, mc);
            Optional<BlockPos> head = n.roll == 0 || n.roll == -1 ? Optional.empty()
                    : Oddfolk.head(level, ModContent.BEDROLL.get(), BlockPos.of(n.roll));
            boolean asleep = Keys.isNight(level) && head.isPresent();
            if (head.isPresent()) Oddfolk.sleep(mc, head.get(), asleep);
            if (!asleep) {
                mc.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                Oddfolk.watch(level, mc, 16);
            }
            return;
        }
        if (n.roll != 0 || n.fire != 0) strike(level, n, mc);
        walk(level, world, n, mc, led);
    }

    private static Villager there(ServerLevel level, Nomad n, BlockPos at) {
        if (entity != null && level.getEntity(entity) instanceof Villager mc && mc.isAlive()) return mc;
        Villager mc = Oddfolk.stand(level, null, "nomad", Component.translatable("busybusiness.nomad.name", n.name),
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModContent.TRAVEL_BUNDLE.get()));
        entity = mc.getUUID();
        return mc;
    }

    // ---------------------------------------------------------------- his camp

    /** He camps near this player, 20 to 36 blocks away on level ground; nowhere if there is no such place. */
    public static Optional<BlockPos> camp(ServerLevel level, ShopWorld world, ServerPlayer player) {
        for (int tries = 0; tries < 12; tries++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            int d = 20 + level.random.nextInt(17);
            BlockPos guess = player.blockPosition().offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            if (!level.isLoaded(guess)) continue;
            BlockPos ground = Oddfolk.surface(level, guess);
            if (!Hikers.fits(level, ground)) continue;
            if (world.odd.nomad != null) leave(level, world);
            Nomad n = new Nomad();
            // Always the same man: he remembers his friends.
            Random seed = new Random(level.getSeed() * 31 + 7);
            n.name = Names.given(Names.PLAINS, seed);
            n.at = ground.asLong();
            n.until = FarVillages.date(level) + STAYS;
            world.odd.nomad = n;
            world.setDirty();
            settle(level, world, n, there(level, n, ground));
            return Optional.of(ground);
        }
        return Optional.empty();
    }

    /** Rolls out the bed and lights the fire, where there is room. */
    private static void settle(ServerLevel level, ShopWorld world, Nomad n, Villager mc) {
        mc.setNoAi(true);
        BlockPos at = Oddfolk.surface(level, mc.blockPosition());
        n.at = at.asLong();
        for (int i = 0; i < 4 && n.roll == 0; i++) {
            BlockPos foot = Oddfolk.surface(level, at.offset(i < 2 ? 2 : -2, 0, i % 2 == 0 ? 1 : -1));
            if (Math.abs(foot.getY() - at.getY()) <= 2 && Oddfolk.lay(level, ModContent.BEDROLL.get(), foot).isPresent()) {
                n.roll = foot.asLong();
            }
        }
        BlockPos fire = Oddfolk.surface(level, at.offset(0, 0, 2));
        if (n.fire == 0 && level.getBlockState(fire).canBeReplaced() && level.getBlockState(fire).getFluidState().isEmpty()
                && level.getBlockState(fire.below()).isSolid()) {
            level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            n.fire = fire.asLong();
        }
        if (n.roll == 0) n.roll = -1; // no room for it: he sits the night out
        world.setDirty();
    }

    private static void strike(ServerLevel level, Nomad n, Villager mc) {
        if (mc != null) mc.stopSleeping();
        if (n.roll != 0 && n.roll != -1) Oddfolk.pickUp(level, ModContent.BEDROLL.get(), BlockPos.of(n.roll));
        if (n.fire != 0 && level.getBlockState(BlockPos.of(n.fire)).is(Blocks.CAMPFIRE)) {
            level.setBlockAndUpdate(BlockPos.of(n.fire), Blocks.AIR.defaultBlockState());
        }
        n.roll = 0;
        n.fire = 0;
    }

    private static void leave(ServerLevel level, ShopWorld world) {
        Nomad n = world.odd.nomad;
        if (level.isLoaded(BlockPos.of(n.at))) strike(level, n, null);
        if (entity != null && level.getEntity(entity) != null) Oddfolk.vanish(level, level.getEntity(entity));
        entity = null;
        world.odd.nomad = null;
        world.setDirty();
    }

    // ---------------------------------------------------------------- on the way

    private static void walk(ServerLevel level, ShopWorld world, Nomad n, Villager mc, ServerPlayer led) {
        n.at = mc.blockPosition().asLong();
        world.setDirty();
        Vec3 to = new Vec3(n.toX + 0.5 - mc.getX(), 0, n.toZ + 0.5 - mc.getZ());
        if (to.horizontalDistance() < ARRIVED) {
            arrive(level, world, n, mc, led);
            return;
        }
        if (led.distanceTo(mc) > WAITS) {
            mc.getNavigation().stop();
            mc.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            mc.setNoAi(true);
            Oddfolk.watch(level, mc, 64);
            still = 0;
            if (asked++ % 20 == 0) Oddfolk.say(led, mc.getDisplayName(), Component.translatable("busybusiness.nomad.waits"));
            return;
        }
        asked = 0;
        mc.setNoAi(false);
        Vec3 dir = to.normalize();
        still = mc.position().distanceTo(last) < 0.6 ? still + 1 : 0;
        last = mc.position();
        if (still >= STUCK) {
            BlockPos ahead = Oddfolk.surface(level, BlockPos.containing(mc.position().add(dir.scale(8))));
            mc.teleportTo(ahead.getX() + 0.5, ahead.getY(), ahead.getZ() + 0.5);
            still = 0;
        }
        BlockPos aim = Oddfolk.surface(level, BlockPos.containing(mc.position().add(dir.scale(STEP))));
        mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(aim, 0.65f, 1));
    }

    private static void arrive(ServerLevel level, ShopWorld world, Nomad n, Villager mc, ServerPlayer led) {
        Oddfolk.say(led, mc.getDisplayName(), Component.translatable("busybusiness.nomad.arrived." + n.what, n.place));
        if (world.odd.rolls.add(led.getUUID().toString())) {
            Oddfolk.give(led, new ItemStack(ModContent.BEDROLL_ITEM.get()));
            Oddfolk.say(led, mc.getDisplayName(), Component.translatable("busybusiness.nomad.roll"));
        }
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 1f);
        n.leads = null;
        n.until = FarVillages.date(level) + STAYS_THERE;
        settle(level, world, n, mc);
    }

    // ---------------------------------------------------------------- talking

    static void talk(ServerLevel level, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        Nomad n = world.odd.nomad;
        if (n == null) return;
        Component name = Component.translatable("busybusiness.nomad.name", n.name);
        String me = player.getUUID().toString();
        if (n.leads != null) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.on_the_way"));
            return;
        }
        boolean food = Hikers.foodOf(player.getMainHandItem()).isPresent();
        boolean favour = favour(world, me, food ? "food" : "talk", FarVillages.date(level));
        if (food) {
            if (favour) player.getMainHandItem().consume(1, player);
            Oddfolk.say(player, name, Component.translatable(favour ? "busybusiness.nomad.thanks" : "busybusiness.nomad.full"));
        } else {
            Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.tale."
                    + Math.floorMod(FarVillages.date(level), 4)));
        }
        int friend = world.odd.friends.getOrDefault(me, 0);
        if (friend < FRIEND) {
            player.sendSystemMessage(Component.translatable("busybusiness.nomad.stranger", friend, FRIEND));
            return;
        }
        Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.where"));
        List<MutableComponent> options = new ArrayList<>();
        for (String what : List.of("village", "estate", "ruin")) {
            options.add(Oddfolk.option(COMMAND + " " + what, Component.translatable("busybusiness.nomad.to." + what),
                    Component.translatable("busybusiness.nomad.to.hint")));
        }
        Oddfolk.options(player, options);
    }

    /** A meal or a talk: each counts once a day. */
    private static boolean favour(ShopWorld world, String player, String what, int date) {
        String key = player + "/" + what;
        if (world.odd.favours.getOrDefault(key, -1) == date) return false;
        world.odd.favours.put(key, date);
        world.odd.friends.merge(player, 1, Integer::sum);
        world.setDirty();
        return true;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("what", StringArgumentType.word())
                .executes(ctx -> go(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "what")))));
    }

    /** They set off. Public for the game tests. */
    public static int go(ServerPlayer player, String what) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Nomad n = world.odd.nomad;
        if (n == null || n.leads != null || Oddfolk.flat(BlockPos.of(n.at), player.blockPosition()) > 12 * 12
                || world.odd.friends.getOrDefault(player.getUUID().toString(), 0) < FRIEND) return 0;
        Component name = Component.translatable("busybusiness.nomad.name", n.name);
        BlockPos from = BlockPos.of(n.at);
        Optional<Goal> goal = switch (what) {
            case "village" -> world.far.values().stream().map(f -> new Goal(new BlockPos(f.x(), 0, f.z()), f.name()))
                    .min(java.util.Comparator.comparingLong(g -> Oddfolk.flat(g.at, from)));
            case "estate" -> world.estates.values().stream().filter(e -> !e.built)
                    .map(e -> new Goal(new BlockPos(e.estate.x(), 0, e.estate.z()), e.estate.name()))
                    .min(java.util.Comparator.comparingLong(g -> Oddfolk.flat(g.at, from)));
            case "ruin" -> ruin(level, from);
            default -> Optional.empty();
        };
        if (goal.isEmpty()) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.knows_none"));
            return 0;
        }
        n.leads = player.getUUID().toString();
        n.toX = goal.get().at.getX();
        n.toZ = goal.get().at.getZ();
        n.what = what;
        n.place = goal.get().name;
        still = 0;
        asked = 0;
        world.setDirty();
        Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.sets_off",
                Math.round(Math.sqrt(Oddfolk.flat(goal.get().at, from)) / 10) * 10));
        if (Keys.isNight(level)) Oddfolk.say(player, name, Component.translatable("busybusiness.nomad.at_dawn"));
        return 1;
    }

    private record Goal(BlockPos at, String name) {}

    /** The nearest old place he knows of. Its name is kept out: he says only that it is old. */
    private static Optional<Goal> ruin(ServerLevel level, BlockPos from) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder.Reference<Structure>> set = RUINS.stream().flatMap(k -> registry.getHolder(k).stream()).toList();
        if (set.isEmpty()) return Optional.empty();
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, HolderSet.direct(set), from, RUIN_CELLS, false);
        return Optional.ofNullable(found).map(f -> new Goal(f.getFirst(), ""));
    }
}
