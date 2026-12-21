package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The dealer (DESIGN.md 6, paso 8, decided by Marc on 17 Dec): in towns and cities, at night, a hooded man in some
 * alley sells made-up substances and illegal things. A golem that sees him goes for him: he runs, and that night he
 * does not come back. Like the beerman he is no neighbour and is not saved.
 */
public final class Dealer {
    private Dealer() {}

    public static final String DEALER = BusyBusiness.MOD_ID + ":dealer";
    public static final String COMMAND = BusyBusiness.MOD_ID + "_dealer";
    private static final int EVERY = 20, NEAR = 64, FROM_BELL = 12, TO_BELL = 44;
    /** A golem this near that sees him goes for him; he is gone this many ticks after he starts to run. */
    private static final double GOLEM_SEES = 10;
    private static final int RUNS = 20 * 8;
    /** Things he has on him each night. */
    private static final int STOCK = 5;

    /** What he sells, and for how much. */
    public enum Good {
        HERB_SMOKE(ModContent.HERB_SMOKE::get, 1, 4), MUSHROOM_POWDER(ModContent.MUSHROOM_POWDER::get, 1, 4),
        BITTER_ROOT(ModContent.BITTER_ROOT::get, 1, 5), LOCKPICK(ModContent.LOCKPICK::get, 1, 6),
        POISON(ModContent.POISON::get, 1, 10), LOADED_DICE(ModContent.LOADED_DICE::get, 1, 12),
        FAKE_PASS(ModContent.FAKE_PASS::get, 1, 15), SLEEPING_POWDER(ModContent.SLEEPING_POWDER::get, 1, 8),
        THIEF_CLOAK(ModContent.THIEF_CLOAK::get, 1, 25), FAKE_EMERALD(ModContent.FAKE_EMERALD::get, 4, 2),
        FAKE_SEAL(ModContent.FAKE_SEAL::get, 1, 20);

        final Supplier<Item> item;
        final int count;
        public final int price;

        Good(Supplier<Item> item, int count, int price) {
            this.item = item;
            this.count = count;
            this.price = price;
        }

        ItemStack stack() { return new ItemStack(item.get(), count); }
    }

    /** The night he was chased away, by the village's bell; and, brought by command, until when he stays. */
    private static final Map<BlockPos, Long> CHASED = new HashMap<>(), BROUGHT = new HashMap<>();
    /** Running from a golem, and until when. */
    private static final Map<UUID, Long> RUNNING = new HashMap<>();

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        long night = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !Presence.ready(level, v.bell, 3)) continue;
            Optional<Villager> him = Presence.only(dealers(level, v), v.bell);
            boolean brought = BROUGHT.getOrDefault(v.bell, 0L) > level.getGameTime();
            boolean time = brought || Keys.isNight(level) && (Town.anySize || v.life.size() != VillageLife.Size.VILLAGE)
                    && !Long.valueOf(night).equals(CHASED.get(v.bell)) && !Pillagers.occupied(v);
            if (him.isPresent()) {
                Villager mc = him.get();
                if (RUNNING.containsKey(mc.getUUID())) run(level, mc);
                else if (!time) vanish(level, mc);
                else if (golemNear(level, mc).isPresent()) {
                    CHASED.put(v.bell, night);
                    BROUGHT.remove(v.bell);
                    RUNNING.put(mc.getUUID(), level.getGameTime() + RUNS);
                    mc.setNoAi(false);
                    level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1f, 0.7f);
                    run(level, mc);
                }
                continue;
            }
            if (time && level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), NEAR, false) != null) {
                alley(level, v, night).ifPresent(at -> stand(level, v, at));
            }
        }
    }

    public static Optional<Villager> dealerOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return dealers(level, v).stream().findFirst();
    }

    private static java.util.List<Villager> dealers(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.VILLAGE_RADIUS + 32),
                x -> x.isAlive() && x.getPersistentData().contains(DEALER)
                        && x.getPersistentData().getLong(DEALER) == v.bell.asLong());
    }

    private static Optional<IronGolem> golemNear(ServerLevel level, Villager mc) {
        return level.getEntitiesOfClass(IronGolem.class, mc.getBoundingBox().inflate(GOLEM_SEES),
                g -> !Contraband.isAsleep(g) && g.distanceTo(mc) <= GOLEM_SEES && g.hasLineOfSight(mc)).stream().findFirst();
    }

    /** He runs from the nearest golem, which goes after him, and is lost to sight. */
    private static void run(ServerLevel level, Villager mc) {
        if (level.getGameTime() >= RUNNING.get(mc.getUUID())) {
            vanish(level, mc);
            return;
        }
        golemNear(level, mc).ifPresent(g -> {
            g.getNavigation().moveTo(mc, 1.0);
            Vec3 away = mc.position().subtract(g.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            Vec3 to = mc.position().add(away.normalize().scale(12));
            mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(
                    level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(to)), 0.9f, 1));
        });
    }

    private static void vanish(ServerLevel level, Villager mc) {
        RUNNING.remove(mc.getUUID());
        level.sendParticles(ParticleTypes.LARGE_SMOKE, mc.getX(), mc.getY() + 1, mc.getZ(), 20, 0.3, 0.6, 0.3, 0.01);
        mc.discard();
    }

    /** The darkest corner between walls, out in the open, not far from the bell. The same all night. */
    static Optional<BlockPos> alley(ServerLevel level, ShopWorld.VillageEntry v, long night) {
        Random random = new Random(v.bell.asLong() * 31 + night);
        BlockPos best = null;
        double bestScore = -1;
        for (int i = 0; i < 240; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = FROM_BELL + random.nextDouble() * (TO_BELL - FROM_BELL);
            BlockPos p = v.bell.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            if (!level.isLoaded(p)) continue;
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            var ground = level.getBlockState(p.below());
            // On the ground, not on a roof or in somebody's field.
            if (Math.abs(p.getY() - v.bell.getY()) > 8 || !(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND)
                    || ground.is(Blocks.DIRT_PATH) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.SNOW_BLOCK))) continue;
            if (CustomerVisits.standable(level, p) == null) continue;
            int walls = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos side = p.above().relative(d);
                if (level.getBlockState(side).isCollisionShapeFullBlock(level, side)) walls++;
            }
            if (walls == 4) continue;
            double score = walls * 10 + (15 - level.getMaxLocalRawBrightness(p)) / 2.0;
            if (score > bestScore) {
                best = p;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    public static Villager stand(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
        Villager x = EntityType.VILLAGER.create(level);
        x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
        x.setCustomName(Component.translatable("busybusiness.dealer.name"));
        x.setNoAi(true);
        x.setInvulnerable(true);
        float yaw = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) { // looking out of the corner
            if (level.getBlockState(at.above().relative(d)).isAir()) yaw = d.toYRot();
        }
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        x.setYHeadRot(yaw);
        x.setYBodyRot(yaw);
        x.getPersistentData().putLong(DEALER, v.bell.asLong());
        level.addFreshEntity(x);
        return x;
    }

    /** For trying it out ({@code /busybusiness dealer}): he comes now and stays five minutes. */
    public static Optional<BlockPos> bring(ServerLevel level, ShopWorld.VillageEntry v) {
        dealerOf(level, v).ifPresent(x -> vanish(level, x));
        Optional<BlockPos> at = alley(level, v, level.getDayTime() / 24000L);
        at.ifPresent(p -> {
            BROUGHT.put(v.bell, level.getGameTime() + 20 * 60 * 5);
            stand(level, v, p);
        });
        return at;
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(DEALER)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the deal

    /** What he has tonight: always one of the substances, and four other things. */
    public static List<Good> stock(long bell, long night) {
        Random random = new Random(bell * 17 + night * 7919);
        List<Good> out = new ArrayList<>();
        out.add(Good.values()[random.nextInt(3)]);
        List<Good> rest = new ArrayList<>(List.of(Good.values()));
        rest.removeAll(out);
        Collections.shuffle(rest, random);
        out.addAll(rest.subList(0, STOCK - 1));
        return out;
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(DEALER)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || RUNNING.containsKey(target.getUUID())) return;
        long bell = target.getPersistentData().getLong(DEALER);
        say(player, Component.translatable("busybusiness.dealer.hello"));
        for (Good g : stock(bell, player.level().getDayTime() / 24000L)) {
            ItemStack s = g.stack();
            Component name = g.count > 1 ? Component.literal(g.count + " ").append(s.getHoverName()) : s.getHoverName();
            Component what = Component.translatable("busybusiness.dealer.good." + g.name().toLowerCase(Locale.ROOT));
            player.sendSystemMessage(Component.literal(" ").append(Component.literal("[")
                    .append(Component.translatable("busybusiness.dealer.offer", name, g.price)).append("]")
                    .withStyle(x -> x.withColor(ChatFormatting.LIGHT_PURPLE)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + bell + " " + g.ordinal()))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, what)))));
        }
    }

    private static void say(ServerPlayer player, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says",
                Component.translatable("busybusiness.dealer.name"), what));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("good", IntegerArgumentType.integer(0, Good.values().length - 1))
                                .executes(ctx -> buy(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"),
                                        Good.values()[IntegerArgumentType.getInteger(ctx, "good")])))));
    }

    /** The player buys one of tonight's things, beside him. Only good emeralds. Public for the game tests. */
    public static int buy(ServerPlayer player, long bell, Good good) {
        ServerLevel level = player.serverLevel();
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(bell));
        Optional<Villager> him = v == null ? Optional.empty() : dealerOf(level, v);
        if (him.isEmpty() || him.get().distanceTo(player) > 8 || RUNNING.containsKey(him.get().getUUID())
                || !stock(bell, level.getDayTime() / 24000L).contains(good)) return 0;
        if (!player.getAbilities().instabuild) {
            if (player.getInventory().countItem(Items.EMERALD) < good.price) {
                say(player, Component.translatable("busybusiness.dealer.no_money"));
                return 0;
            }
            Contraband.takeGood(player, good.price);
        }
        ItemStack stack = good.stack();
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        level.playSound(null, him.get().blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 1f, 0.8f);
        say(player, Component.translatable("busybusiness.dealer.sold"));
        Contraband.used(player, null);
        return 1;
    }
}
