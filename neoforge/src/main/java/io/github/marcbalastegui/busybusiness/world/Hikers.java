package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.region.Camp;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Hikers' camps in the wild (DESIGN.md 6, "Entre aldeas", point 5): now and then, near a player who walks far from
 * the villages, two or three hikers pitch a tent by a fire for a few days. Talking to them, they tell the news of the
 * villages around; offered food, they buy it; and the one looking for a home goes to the village the player says.
 * The core keeps the camp ({@link Camp}); here are the tent, the fire and the hikers.
 */
public final class Hikers {
    private Hikers() {}

    public static final String TAG = BusyBusiness.MOD_ID + ":hiker";
    public static final Camp.Tuning TUNING = Camp.Tuning.defaults();
    /** Seconds between looks for a place to camp near each player. */
    private static final int CHECK_EVERY_TICKS = 20 * 30;
    /** Chance, each look, of a camp near a player far from everything: about one every 20 minutes of walking. */
    public static double chance = 1 / 40.0;
    /** No camp this near a village, nor two camps this near each other. */
    private static final int FAR_FROM_VILLAGES = 250;
    private static final int FAR_FROM_CAMPS = 400;
    /** How near the camp the player must be to recommend a village. */
    private static final int TALKING = 16;

    /** A camp in the world: what the core knows, and where its tent and fire stand. */
    public static final class Entry {
        public final Camp camp;
        public final BlockPos fire;
        public final List<BlockPos> blocks;
        public int lastAte;

        public Entry(Camp camp, BlockPos fire, List<BlockPos> blocks, int lastAte) {
            this.camp = camp;
            this.fire = fire;
            this.blocks = blocks;
            this.lastAte = lastAte;
        }
    }

    /** The hikers standing now, by hiker: not saved (they come back when the camp is loaded again). */
    private static final Map<UUID, UUID> STANDING = new HashMap<>();

    public static void clear() { STANDING.clear(); }

    // ---------------------------------------------------------------- every few seconds

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        int date = FarVillages.date(level);
        for (Entry e : List.copyOf(world.camps.values())) {
            if (e.camp.gone(date)) {
                if (level.isLoaded(e.fire)) strike(level, world, e);
                continue;
            }
            while (e.lastAte < date) {
                e.camp.eat();
                e.lastAte++;
                world.setDirty();
            }
            if (level.isLoaded(e.fire) && level.getNearestPlayer(e.fire.getX(), e.fire.getY(), e.fire.getZ(), 96, false) != null) {
                if (Presence.ready(level, e.fire)) stand(level, e);
            }
        }
        if (!Regions.enabled) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || level.random.nextDouble() >= chance || nearAnything(world, p.blockPosition())) continue;
            pitchNear(level, world, p);
        }
    }

    static boolean nearAnything(ShopWorld world, BlockPos at) {
        long v = (long) FAR_FROM_VILLAGES * FAR_FROM_VILLAGES, c = (long) FAR_FROM_CAMPS * FAR_FROM_CAMPS;
        return world.villages.keySet().stream().anyMatch(b -> flat(b, at) < v)
                || world.far.values().stream().anyMatch(f -> flat(new BlockPos(f.x(), 0, f.z()), at) < v)
                || world.camps.values().stream().anyMatch(e -> flat(e.fire, at) < c);
    }

    private static long flat(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    // ---------------------------------------------------------------- pitching and striking the camp

    /** A camp 24 to 40 blocks from the player, on open level ground; none if there is no such place. */
    public static Optional<Entry> pitchNear(ServerLevel level, ShopWorld world, ServerPlayer player) {
        for (int tries = 0; tries < 8; tries++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            int d = 24 + level.random.nextInt(17);
            BlockPos at = player.blockPosition().offset((int) (Math.cos(angle) * d), 0, (int) (Math.sin(angle) * d));
            if (!level.isLoaded(at)) continue;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (fits(level, ground)) return Optional.of(pitch(level, world, ground));
        }
        return Optional.empty();
    }

    /** Level, dry, open ground for the fire and the tent beside it. */
    static boolean fits(ServerLevel level, BlockPos ground) {
        for (int dx = -2; dx <= 5; dx++) {
            for (int dz = -2; dz <= 3; dz++) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ground.offset(dx, 0, dz));
                if (Math.abs(top.getY() - ground.getY()) > 1) return false;
                BlockState below = level.getBlockState(top.below());
                if (!below.isSolid() || !below.getFluidState().isEmpty()) return false;
            }
        }
        return true;
    }

    /** The camp at {@code ground}: the fire there, the tent three blocks east, the hikers around the fire. */
    public static Entry pitch(ServerLevel level, ShopWorld world, BlockPos ground) {
        int date = FarVillages.date(level);
        String id = "camp:" + ground.asLong();
        String culture = Neighbours.culture(level, ground);
        Camp camp = Camp.pitch(TUNING, id, ground.getX(), ground.getZ(), culture, date,
                new Random(level.getSeed() ^ ground.asLong() * 31 + date));
        List<BlockPos> placed = new ArrayList<>();
        set(level, ground, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), placed);
        BlockState cloth = (culture.equals("desert") || culture.equals("savanna") ? Blocks.ORANGE_WOOL
                : culture.equals("snowy") || culture.equals("taiga") ? Blocks.BROWN_WOOL : Blocks.WHITE_WOOL).defaultBlockState();
        // A ridge tent: two walls leaning in, open at the ends.
        BlockPos tent = ground.east(4);
        for (int dz = -1; dz <= 1; dz++) {
            set(level, tent.offset(-1, 0, dz), cloth, placed);
            set(level, tent.offset(1, 0, dz), cloth, placed);
            set(level, tent.offset(0, 1, dz), cloth, placed);
        }
        Entry e = new Entry(camp, ground, placed, date);
        world.camps.put(id, e);
        world.setDirty();
        stand(level, e);
        return e;
    }

    private static void set(ServerLevel level, BlockPos at, BlockState state, List<BlockPos> placed) {
        if (!level.getBlockState(at).canBeReplaced()) return;
        level.setBlockAndUpdate(at, state);
        placed.add(at.immutable());
    }

    /** They have gone: the hikers, the tent and the fire, what is left of them. */
    private static void strike(ServerLevel level, ShopWorld world, Entry e) {
        for (Camp.Hiker h : e.camp.people()) {
            UUID mc = STANDING.remove(h.id());
            Entity x = mc == null ? null : level.getEntity(mc);
            if (x != null) x.discard();
        }
        for (BlockPos p : e.blocks) {
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.CAMPFIRE) || s.is(Blocks.WHITE_WOOL) || s.is(Blocks.ORANGE_WOOL) || s.is(Blocks.BROWN_WOOL)) {
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }
        world.camps.remove(e.camp.id());
        world.setDirty();
    }

    /** The hikers still at the camp stand round the fire. */
    private static void stand(ServerLevel level, Entry e) {
        List<Camp.Hiker> here = e.camp.atCamp();
        for (int i = 0; i < here.size(); i++) {
            Camp.Hiker h = here.get(i);
            Optional<WanderingTrader> there = Presence.only(level.getEntitiesOfClass(WanderingTrader.class,
                    new net.minecraft.world.phys.AABB(e.fire).inflate(12), x -> x.isAlive() && x.getPersistentData().hasUUID(TAG)
                            && x.getPersistentData().getUUID(TAG).equals(h.id())), e.fire);
            if (there.isPresent()) {
                STANDING.put(h.id(), there.get().getUUID());
                continue;
            }
            WanderingTrader w = EntityType.WANDERING_TRADER.create(level);
            if (w == null) return;
            double a = Math.PI * 2 * i / here.size() + Math.PI / 2;
            double x = e.fire.getX() + 0.5 + Math.cos(a) * 2, z = e.fire.getZ() + 0.5 + Math.sin(a) * 2;
            float yaw = (float) Math.toDegrees(Math.atan2(e.fire.getZ() + 0.5 - z, e.fire.getX() + 0.5 - x)) - 90f;
            w.moveTo(x, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z)).getY(),
                    z, yaw, 0);
            w.setYHeadRot(yaw);
            w.setYBodyRot(yaw);
            w.setNoAi(true);
            w.setInvulnerable(true);
            w.setDespawnDelay(0);
            w.setCustomName(Component.translatable("busybusiness.hiker.name", h.name()));
            w.getPersistentData().putUUID(TAG, h.id());
            w.getPersistentData().putString(TAG + "_camp", e.camp.id());
            level.addFreshEntity(w);
            STANDING.put(h.id(), w.getUUID());
        }
    }

    /** A hiker left over from before a restart does not come back: the loaded camp brings them again. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().hasUUID(TAG)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- talking to them

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().hasUUID(TAG)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        ShopWorld world = ShopWorld.get(level);
        Entry e = world.camps.get(target.getPersistentData().getString(TAG + "_camp"));
        UUID id = target.getPersistentData().getUUID(TAG);
        Optional<Camp.Hiker> hiker = e == null ? Optional.empty()
                : e.camp.people().stream().filter(h -> h.id().equals(id)).findFirst();
        if (hiker.isEmpty()) return;
        ItemStack hand = player.getMainHandItem();
        Optional<Good> food = foodOf(hand);
        if (food.isPresent()) sell(level, world, player, e, hiker.get(), hand, food.get());
        else talk(world, player, e, hiker.get());
    }

    static Optional<Good> foodOf(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return BusyBusiness.CATALOG.foods().stream().filter(g -> g.id().equals(id)).findFirst()
                .filter(g -> DefaultCatalog.FOOD.equals(g.sector()));
    }

    /** The player offers the food in their hand: they buy what they want and can pay, in whole emeralds. */
    private static void sell(ServerLevel level, ShopWorld world, ServerPlayer player, Entry e, Camp.Hiker h,
                             ItemStack hand, Good food) {
        int date = FarVillages.date(level);
        long price = e.camp.price(food.baseValue());
        // Whole emeralds: they buy in lots worth at least one.
        int lot = (int) Math.max(1, Math.ceil((double) Money.SCALE / price));
        int offered = hand.getCount() / lot * lot;
        int taken = offered == 0 ? 0 : e.camp.buy(date, offered, food.baseValue(), food.meals()) / lot * lot;
        if (taken <= 0) {
            say(player, h, Component.translatable(offered == 0 ? "busybusiness.hiker.too_little"
                    : e.camp.wants(date) <= 0 ? "busybusiness.hiker.enough" : "busybusiness.hiker.no_money", lot));
            return;
        }
        int emeralds = (int) (taken * price / Money.SCALE);
        hand.shrink(taken);
        if (emeralds > 0 && !player.getInventory().add(new ItemStack(Items.EMERALD, emeralds))) {
            player.drop(new ItemStack(Items.EMERALD, emeralds), false);
        }
        say(player, h, Component.translatable("busybusiness.hiker.bought", taken, hand.getHoverName(), emeralds));
        level.playSound(null, player.blockPosition(), SoundEvents.WANDERING_TRADER_YES, SoundSource.NEUTRAL, 1f, 1f);
        world.setDirty();
    }

    /** What they know of the villages around; and the one looking for a home asks where to go. */
    private static void talk(ShopWorld world, ServerPlayer player, Entry e, Camp.Hiker h) {
        List<Camp.News> news = e.camp.news(world.region);
        say(player, h, Component.translatable(news.isEmpty() ? "busybusiness.hiker.news.none" : "busybusiness.hiker.hello"));
        for (Camp.News n : news) {
            player.sendSystemMessage(Component.literal("  ").append(Component.translatable(
                    "busybusiness.hiker.news." + n.kind().name().toLowerCase(java.util.Locale.ROOT), n.village(), n.days())));
        }
        if (!h.settler() || e.camp.settler().isEmpty()) return;
        MutableComponent ask = Component.translatable("busybusiness.hiker.looking");
        for (Camp.News n : news) {
            ask.append(" ").append(Component.literal("[" + n.village() + "]").withStyle(s -> s
                    .withColor(ChatFormatting.GOLD)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                            "/" + COMMAND + " " + e.camp.id() + " " + n.id()))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            Component.translatable("busybusiness.hiker.recommend", n.village())))));
        }
        say(player, h, ask);
    }

    private static void say(ServerPlayer player, Camp.Hiker h, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", h.name(), what));
    }

    // ---------------------------------------------------------------- recommending a village

    public static final String COMMAND = BusyBusiness.MOD_ID + "_recommend";

    /** Clicked in the chat: anybody may use it, near the camp. */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("camp", StringArgumentType.string())
                        .then(Commands.argument("village", StringArgumentType.string())
                                .executes(ctx -> recommend(ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "camp"),
                                        StringArgumentType.getString(ctx, "village"))))));
    }

    public static int recommend(ServerPlayer player, String campId, String village) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Entry e = world.camps.get(campId);
        if (e == null || flat(e.fire, player.blockPosition()) > (long) TALKING * TALKING) return 0;
        Optional<Camp.Hiker> who = e.camp.settler();
        Optional<String> name = world.region.member(village).map(m -> m.name());
        if (who.isEmpty() || name.isEmpty()) return 0;
        Optional<Integer> days = e.camp.recommend(world.region, village, FarVillages.date(level), LifeTuning.defaults(),
                new Random(level.random.nextLong()));
        if (days.isEmpty()) {
            say(player, who.get(), Component.translatable("busybusiness.hiker.wont", name.get()));
            return 0;
        }
        say(player, who.get(), Component.translatable("busybusiness.hiker.goes", name.get(), days.get()));
        UUID mc = STANDING.remove(who.get().id());
        if (mc != null && level.getEntity(mc) instanceof WanderingTrader w) {
            level.sendParticles(ParticleTypes.POOF, w.getX(), w.getY() + 1, w.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
            w.discard();
        }
        world.setDirty();
        return 1;
    }

    // ---------------------------------------------------------------- saving

    public record Saved(Camp.State camp, long fire, long[] blocks, int lastAte) {}

    static Saved save(Entry e) {
        return new Saved(e.camp.snapshot(), e.fire.asLong(), e.blocks.stream().mapToLong(BlockPos::asLong).toArray(),
                e.lastAte);
    }

    static Entry load(Saved s) {
        List<BlockPos> blocks = new ArrayList<>();
        for (long b : s.blocks()) blocks.add(BlockPos.of(b));
        return new Entry(Camp.restore(TUNING, s.camp()), BlockPos.of(s.fire()), blocks, s.lastAte());
    }
}
