package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.region.Estate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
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
 * The estates in the country (DESIGN.md 6, "Entre aldeas", point 6). Each village the mod wakes has one estate a few
 * hundred blocks away: wheat, cattle or a vegetable garden. It lives in the core ({@link Estate}) whether its land is
 * loaded or not, and sends its harvest to the nearest villages. The first time a player comes near, it is built on
 * the spot: a fenced field or pen, a shed, the foreman at its door and the hands at work. Talking to the foreman, the
 * player buys in bulk, signs a weekly delivery to their shop or buys the estate.
 */
public final class Estates {
    private Estates() {}

    public static final String TAG = BusyBusiness.MOD_ID + ":estate";
    public static final Estate.Tuning TUNING = Estate.Tuning.defaults();
    private static final int EVERY = 100;
    /** From this near, a player sees it: it is built. */
    private static final int SEEN = 96;
    /** What the player buys in one go, and the weekly delivery. */
    public static final int LOT = 64;
    public static final int WEEKS = 4;

    public static final class Entry {
        public final Estate estate;
        /** Where the field's corner is, once built; null before. */
        public BlockPos origin;
        /** Built, or tried and there was no level ground for it (it lives on all the same). */
        public boolean built;

        public Entry(Estate estate, BlockPos origin, boolean built) {
            this.estate = estate;
            this.origin = origin;
            this.built = built;
        }
    }

    /** The foreman and hands standing now, by estate: not saved (they come back when it is loaded again). */
    private static final Map<String, List<UUID>> STANDING = new HashMap<>();

    // ---------------------------------------------------------------- finding them

    /** The estate of a village: one, a few hundred blocks away, where the land is not water or mountain. */
    static void lookAround(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        Random random = new Random(level.getSeed() ^ v.bell.asLong() * 2654435761L);
        for (int tries = 0; tries < 6; tries++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int d = 220 + random.nextInt(200);
            BlockPos at = v.bell.offset((int) (Math.cos(angle) * d), 0, (int) (Math.sin(angle) * d));
            if (near(world, at)) continue;
            var biome = level.getBiome(at);
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)
                    || biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL)) continue;
            String culture = Neighbours.culture(level, at);
            Estate.Kind kind = random.nextInt(3) == 0 ? Estate.Kind.GARDEN
                    : culture.equals("plains") || culture.equals("desert") ? Estate.Kind.WHEAT : Estate.Kind.CATTLE;
            String id = "estate:" + at.asLong();
            Estate e = Estate.found(TUNING, id, kind, at.getX(), at.getZ(), culture, level.getSeed() ^ at.asLong(),
                    FarVillages.date(level));
            world.estates.put(id, new Entry(e, null, false));
            world.setDirty();
            return;
        }
    }

    private static boolean near(ShopWorld world, BlockPos at) {
        return world.villages.keySet().stream().anyMatch(b -> flat(b, at) < 200L * 200)
                || world.estates.values().stream().anyMatch(e -> flat(new BlockPos(e.estate.x(), 0, e.estate.z()), at) < 400L * 400);
    }

    private static long flat(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    // ---------------------------------------------------------------- every few seconds

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD || level.getGameTime() % EVERY != 0) return;
        int date = FarVillages.date(level);
        for (Entry e : world.estates.values()) {
            if (e.estate.date() < date) {
                // A few days at a time: after a long while away it catches up in steps.
                var deliveries = e.estate.liveUntil(world.region, BusyBusiness.CATALOG, Math.min(date, e.estate.date() + 3),
                        new Random(level.getSeed() ^ e.estate.id().hashCode() * 31L ^ date));
                for (Estate.Delivery d : deliveries) deliver(level, world, e, d);
                world.setDirty();
            }
            BlockPos centre = new BlockPos(e.estate.x(), level.getSeaLevel(), e.estate.z());
            if (!level.isLoaded(centre) || level.players().stream().noneMatch(p -> flat(p.blockPosition(), centre) < (long) SEEN * SEEN)) {
                continue;
            }
            // Also those of before for which no ground was found: they were listed, and there was nothing there (Marc, 21 Dec).
            if (e.origin == null && LOOKED.getOrDefault(e.estate.id(), Long.MIN_VALUE) <= level.getGameTime() - LOOK_AGAIN) {
                LOOKED.put(e.estate.id(), level.getGameTime());
                build(level, world, e);
            }
            if (e.origin != null && Presence.ready(level, e.origin, 1)) stand(level, e);
        }
    }

    /** A week's delivery goes into the shop's storerooms; what does not fit goes back, and is paid back. */
    private static void deliver(ServerLevel level, ShopWorld world, Entry e, Estate.Delivery d) {
        ShopWorld.ShopEntry shop = world.shops.values().stream()
                .filter(s -> s.shop != null && s.shop.id().equals(d.contract().shop())).findFirst().orElse(null);
        String good = e.estate.kind().good;
        int in = shop == null ? 0 : ShopService.deliverFromOutside(level, world, shop, good, d.units());
        e.estate.undelivered(d.contract(), d.units() - in, BusyBusiness.CATALOG.good(good).baseValue());
    }

    // ---------------------------------------------------------------- building it

    /** When a place was last looked for, by estate: not each few seconds. Not saved. */
    private static final Map<String, Long> LOOKED = new HashMap<>();
    private static final long LOOK_AGAIN = 20 * 60;
    /** How far from where it was heard of it may stand, and how uneven the ground may be: the most level first. */
    private static final int REACH = 42;
    private static final int[] SLOPES = {1, 3, 6};

    /**
     * On the most level ground near where it was heard of; on a slope it is terraced, trees are felled, and if there
     * is nothing but water it is filled in. None only if the land is steeper than that everywhere.
     */
    public static boolean build(ServerLevel level, ShopWorld world, Entry e) {
        e.built = true;
        world.setDirty();
        for (boolean wet : new boolean[] {false, true}) {
            for (int slope : SLOPES) {
                for (int r = 0; r <= REACH; r += 6) {
                    for (int dx = -r; dx <= r; dx += 6) {
                        for (int dz = -r; dz <= r; dz += 6) {
                            if (r > 0 && Math.abs(dx) != r && Math.abs(dz) != r) continue;
                            BlockPos at = new BlockPos(e.estate.x() + dx, 0, e.estate.z() + dz);
                            if (!level.isLoaded(at) || !level.isLoaded(at.offset(16, 0, 9)) || !level.isLoaded(at.offset(-1, 0, -2))
                                    || !level.isLoaded(at.offset(16, 0, -2)) || !level.isLoaded(at.offset(-1, 0, 9))) continue;
                            BlockPos ground = ground(level, at);
                            if (fits(level, ground, slope, wet)) {
                                raise(level, e, ground);
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /** The air just above the ground, or the water: under the trees. */
    private static BlockPos ground(ServerLevel level, BlockPos at) {
        BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        while (p.getY() > level.getMinBuildHeight() + 1 && tree(level.getBlockState(p.below()))) p = p.below();
        return p;
    }

    /** A trunk, its leaves, or the air between them. */
    private static boolean tree(BlockState s) {
        return s.isAir() || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    /** The field (x 0 to 8, z 0 to 8) with its fence, and the shed beside it (x 11 to 15): level enough, and dry. */
    private static boolean fits(ServerLevel level, BlockPos ground, int slope, boolean wet) {
        for (int dx = -1; dx <= 16; dx++) {
            for (int dz = -2; dz <= 9; dz++) {
                BlockPos top = ground(level, ground.offset(dx, 0, dz));
                if (Math.abs(top.getY() - ground.getY()) > slope) return false;
                BlockState below = level.getBlockState(top.below());
                if (below.is(net.minecraft.world.level.block.Blocks.LAVA)) return false;
                if (!wet && (!below.isSolid() || !below.getFluidState().isEmpty())) return false;
            }
        }
        return true;
    }

    /** Builds the estate with the field's corner at {@code g} (the air just above the ground). */
    public static void raise(ServerLevel level, Entry e, BlockPos g) {
        e.origin = g.immutable();
        int y = g.getY();
        // Level the ground first: everything on one height, the grass and flowers cleared.
        for (int dx = -1; dx <= 16; dx++) {
            for (int dz = -2; dz <= 9; dz++) {
                BlockPos col = g.offset(dx, 0, dz);
                for (int up = 0; up <= 24; up++) {
                    BlockState s = level.getBlockState(col.above(up));
                    // The slope over the terrace, and above that only the trees that stood on it.
                    if (!s.isAir() && (up <= 6 || tree(s))) level.setBlock(col.above(up), Blocks.AIR.defaultBlockState(), 2);
                }
                BlockPos floor = col.below();
                for (int down = 0; down <= 8; down++) {
                    BlockState s = level.getBlockState(floor.below(down));
                    if (s.isSolid() && s.getFluidState().isEmpty() && !tree(s)) break;
                    level.setBlock(floor.below(down), (down == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
                }
            }
        }
        Random random = new Random(g.asLong());
        Estate.Kind kind = e.estate.kind();
        if (kind == Estate.Kind.CATTLE) {
            for (int dx = 0; dx <= 8; dx++) {
                for (int dz = 0; dz <= 8; dz++) level.setBlock(g.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
            level.setBlockAndUpdate(g.offset(1, 0, 1), Blocks.WATER_CAULDRON.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            level.setBlockAndUpdate(g.offset(7, 0, 7), Blocks.HAY_BLOCK.defaultBlockState());
            for (int i = 0; i < 2 + e.estate.hands(); i++) {
                Cow cow = EntityType.COW.create(level);
                if (cow == null) continue;
                cow.moveTo(g.getX() + 2.5 + random.nextInt(5), y, g.getZ() + 2.5 + random.nextInt(5), random.nextFloat() * 360, 0);
                cow.setPersistenceRequired();
                level.addFreshEntity(cow);
            }
        } else {
            CropBlock crop = (CropBlock) (kind == Estate.Kind.WHEAT ? Blocks.WHEAT : Blocks.CARROTS);
            for (int dx = 0; dx <= 8; dx++) {
                for (int dz = 0; dz <= 8; dz++) {
                    BlockPos soil = g.offset(dx, -1, dz);
                    if (dx == 4 && dz == 4) {
                        level.setBlockAndUpdate(soil, Blocks.WATER.defaultBlockState());
                        continue;
                    }
                    level.setBlock(soil, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 2);
                    level.setBlock(soil.above(), crop.getStateForAge(2 + random.nextInt(crop.getMaxAge() - 1)), 2);
                }
            }
        }
        // The fence round it, with a gate on the shed's side.
        List<BlockPos> fence = new ArrayList<>();
        for (int d = -1; d <= 9; d++) {
            fence.add(g.offset(d, 0, -1));
            fence.add(g.offset(d, 0, 9));
            fence.add(g.offset(-1, 0, d));
            fence.add(g.offset(9, 0, d));
        }
        for (BlockPos p : fence) level.setBlock(p, Blocks.OAK_FENCE.defaultBlockState(), 2);
        for (BlockPos p : fence) level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        level.setBlockAndUpdate(g.offset(9, 0, 4), Blocks.OAK_FENCE_GATE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, net.minecraft.core.Direction.EAST));
        // The shed: planks with log corners, a door opening to the north, a roof of slabs, hay and a barrel inside.
        for (int dx = 11; dx <= 15; dx++) {
            for (int dz = 0; dz <= 4; dz++) {
                level.setBlock(g.offset(dx, -1, dz), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                boolean wall = dx == 11 || dx == 15 || dz == 0 || dz == 4;
                boolean door = dx == 13 && dz == 0;
                boolean corner = (dx == 11 || dx == 15) && (dz == 0 || dz == 4);
                for (int up = 0; up <= 1; up++) {
                    if (wall && !door) {
                        level.setBlock(g.offset(dx, up, dz), (corner ? Blocks.OAK_LOG : Blocks.OAK_PLANKS).defaultBlockState(), 2);
                    }
                }
                level.setBlock(g.offset(dx, 2, dz), Blocks.OAK_SLAB.defaultBlockState(), 2);
            }
        }
        level.setBlockAndUpdate(g.offset(12, 0, 3), Blocks.HAY_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(g.offset(14, 0, 3), ModContent.CASK.get().defaultBlockState());
        level.setBlockAndUpdate(g.offset(14, 0, 1), Blocks.COMPOSTER.defaultBlockState());
    }

    /** The foreman at the shed's door; the hands at the field's edges, with a hoe (or wheat for the cattle). */
    public static void stand(ServerLevel level, Entry e) {
        int want = 1 + Math.min(3, e.estate.hands());
        BlockPos g = e.origin;
        List<UUID> now = STANDING.computeIfAbsent(e.estate.id(), k -> new ArrayList<>());
        now.clear();
        boolean foremanSeen = false;
        for (Villager v : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(g).inflate(24),
                x -> x.isAlive() && x.getPersistentData().getString(TAG).equals(e.estate.id()))) {
            boolean foreman = v.getPersistentData().getBoolean(TAG + "_foreman");
            if (foreman && foremanSeen || !foreman && now.size() >= want - (foremanSeen ? 0 : 1)) {
                v.discard(); // one too many, from before
                continue;
            }
            foremanSeen |= foreman;
            now.add(v.getUUID());
        }
        BlockPos[] spots = {g.offset(13, 0, -1), g.offset(0, 0, -2), g.offset(4, 0, -2), g.offset(8, 0, -2)};
        boolean hasForeman = foremanSeen;
        for (int i = now.size(); i < want; i++) {
            Villager v = EntityType.VILLAGER.create(level);
            if (v == null) return;
            boolean foreman = !hasForeman;
            hasForeman = true;
            VillagerProfession job = e.estate.kind() == Estate.Kind.CATTLE ? VillagerProfession.BUTCHER : VillagerProfession.FARMER;
            v.setVillagerData(v.getVillagerData().setProfession(job).setLevel(foreman ? 3 : 1)
                    .setType(VillagerType.byBiome(level.getBiome(g))));
            BlockPos at = spots[Math.min(foreman ? 0 : i, spots.length - 1)];
            BlockPos foot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            // The foreman looks out from the door; the hands, at the field.
            float yaw = foreman ? 180f : 0f;
            v.moveTo(at.getX() + 0.5, foot.getY(), at.getZ() + 0.5, yaw, 0);
            v.setYHeadRot(yaw);
            v.setYBodyRot(yaw);
            v.setNoAi(true);
            v.setInvulnerable(true);
            v.setCustomName(foreman ? Component.translatable("busybusiness.estate.foreman", e.estate.name())
                    : Component.translatable("busybusiness.estate.hand"));
            if (!foreman) v.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(e.estate.kind() == Estate.Kind.CATTLE
                    ? Items.WHEAT : Items.IRON_HOE));
            v.getPersistentData().putString(TAG, e.estate.id());
            v.getPersistentData().putBoolean(TAG + "_foreman", foreman);
            level.addFreshEntity(v);
            now.add(v.getUUID());
        }
    }

    /** Who stood there before a restart does not come back: the loaded estate brings them again. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(TAG)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the foreman

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(TAG)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        Entry e = ShopWorld.get(level).estates.get(target.getPersistentData().getString(TAG));
        if (e == null) return;
        if (!target.getPersistentData().getBoolean(TAG + "_foreman")) {
            player.displayClientMessage(Component.translatable("busybusiness.estate.ask_foreman"), true);
            return;
        }
        talk(level, player, e);
    }

    /** What the foreman says: the estate, the barn, and what the player can do (clicks in the chat). */
    public static void talk(ServerLevel level, ServerPlayer player, Entry e) {
        Estate x = e.estate;
        String foreman = Component.translatable("busybusiness.estate.foreman", x.name()).getString();
        long refund = x.takeRefund(player.getUUID());
        if (refund > 0) {
            int em = pay(player, refund);
            say(player, foreman, Component.translatable("busybusiness.estate.refund", em));
        }
        if (!x.knows(player.getUUID())) {
            // An exclusive estate: without the beerman's word, nothing.
            say(player, foreman, Component.translatable("busybusiness.estate.strangers"));
            return;
        }
        Component good = good(x);
        Component owner = x.playerOwner().map(p -> p.equals(player.getUUID())
                        ? (Component) Component.translatable("busybusiness.estate.owner.you")
                        : Component.translatable("busybusiness.estate.owner.player", playerName(level, p)))
                .orElse(Component.literal(x.owner() == null ? "?" : x.owner()));
        say(player, foreman, Component.translatable("busybusiness.estate.hello", x.name(), good, owner, x.hands(), x.stock()));
        for (var c : x.contracts()) {
            if (c.player().equals(player.getUUID())) {
                player.sendSystemMessage(Component.literal("  ").append(Component.translatable("busybusiness.estate.contract",
                        c.units(), good, c.weeksLeft())));
            }
        }
        List<Component> options = new ArrayList<>();
        if (x.stock() >= LOT) {
            int price = emeralds(x.bulkPrice(BusyBusiness.CATALOG, LOT));
            options.add(option(x, "buy", Component.translatable("busybusiness.estate.option.buy", LOT, good, price)));
        }
        if (shopOf(level, player).isPresent()) {
            int price = emeralds(x.bulkPrice(BusyBusiness.CATALOG, LOT * WEEKS));
            options.add(option(x, "sign", Component.translatable("busybusiness.estate.option.sign", LOT, good, WEEKS, price)));
        }
        if (x.forSale()) {
            options.add(option(x, "estate", Component.translatable("busybusiness.estate.option.estate", emeralds(x.price()))));
        }
        if (x.playerOwner().filter(player.getUUID()::equals).isPresent() && x.earned() >= Money.SCALE) {
            options.add(option(x, "collect", Component.translatable("busybusiness.estate.option.collect",
                    (int) (x.earned() / Money.SCALE))));
        }
        if (options.isEmpty()) return;
        MutableComponent line = Component.literal(" ");
        options.forEach(o -> line.append(o).append(" "));
        player.sendSystemMessage(line);
    }

    private static Component good(Estate x) {
        return new ItemStack(ShopService.item(x.kind().good)).getHoverName();
    }

    private static Component option(Estate x, String action, Component text) {
        return Component.literal("[").append(text).append("]").withStyle(s -> s.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + x.id() + " " + action))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, text)));
    }

    private static String playerName(ServerLevel level, UUID id) {
        var p = level.getServer().getPlayerList().getPlayer(id);
        return p != null ? p.getGameProfile().getName() : "?";
    }

    /** The player's shop nearest to them, if they have one: the weekly delivery goes there. */
    private static Optional<ShopWorld.ShopEntry> shopOf(ServerLevel level, ServerPlayer player) {
        return ShopWorld.get(level).shops.values().stream()
                .filter(s -> s.shop != null && player.getUUID().equals(s.owner))
                .min(java.util.Comparator.comparingLong(s -> flat(s.counter, player.blockPosition())));
    }

    private static void say(ServerPlayer player, String who, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", who, what));
    }

    /** Cents in whole emeralds, rounded up: what the player pays. */
    private static int emeralds(long cents) { return (int) Math.max(1, (cents + Money.SCALE - 1) / Money.SCALE); }

    /** The player is paid, in whole emeralds (rounded down). */
    private static int pay(ServerPlayer player, long cents) {
        int em = (int) (cents / Money.SCALE);
        if (em > 0 && !player.getInventory().add(new ItemStack(Items.EMERALD, em))) {
            player.drop(new ItemStack(Items.EMERALD, em), false);
        }
        return em;
    }

    /** Pays the foreman: with fake emeralds in hand, with those first. The nearest village hears of it later. */
    private static boolean charge(ServerPlayer player, int emeralds) {
        ShopWorld.VillageEntry v = ShopWorld.get(player.serverLevel()).villages.values().stream().filter(x -> x.life != null)
                .min(java.util.Comparator.comparingDouble(x -> x.bell.distSqr(player.blockPosition()))).orElse(null);
        return Contraband.pay(player, emeralds, v);
    }

    // ---------------------------------------------------------------- clicked in the chat

    public static final String COMMAND = BusyBusiness.MOD_ID + "_estate";

    /** Anybody may use it, near the estate. */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("estate", StringArgumentType.string())
                        .then(Commands.argument("action", StringArgumentType.word())
                                .executes(ctx -> act(ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "estate"),
                                        StringArgumentType.getString(ctx, "action"))))));
    }

    public static int act(ServerPlayer player, String id, String action) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Entry e = world.estates.get(id);
        if (e == null || e.origin == null || flat(e.origin, player.blockPosition()) > 40L * 40) return 0;
        Estate x = e.estate;
        if (!x.knows(player.getUUID())) return 0;
        String foreman = Component.translatable("busybusiness.estate.foreman", x.name()).getString();
        boolean done = switch (action) {
            case "buy" -> {
                int price = emeralds(x.bulkPrice(BusyBusiness.CATALOG, LOT));
                if (x.stock() < LOT || !charge(player, price)) yield false;
                x.sell(LOT, price * Money.SCALE);
                ItemStack goods = new ItemStack(ShopService.item(x.kind().good), LOT);
                if (!player.getInventory().add(goods)) player.drop(goods, false);
                say(player, foreman, Component.translatable("busybusiness.estate.sold", LOT, good(x)));
                yield true;
            }
            case "sign" -> {
                Optional<ShopWorld.ShopEntry> shop = shopOf(level, player);
                int price = emeralds(x.bulkPrice(BusyBusiness.CATALOG, LOT * WEEKS));
                if (shop.isEmpty() || !charge(player, price)) yield false;
                x.sign(player.getUUID(), shop.get().shop.id(), LOT, WEEKS, price * Money.SCALE);
                say(player, foreman, Component.translatable("busybusiness.estate.signed", LOT, good(x), WEEKS));
                yield true;
            }
            case "estate" -> {
                int price = emeralds(x.price());
                if (!x.forSale() || !charge(player, price)) yield false;
                x.buy(player.getUUID());
                say(player, foreman, Component.translatable("busybusiness.estate.bought", x.name()));
                yield true;
            }
            case "collect" -> {
                if (x.playerOwner().filter(player.getUUID()::equals).isEmpty()) yield false;
                int em = pay(player, x.collectEarnings());
                say(player, foreman, Component.translatable("busybusiness.estate.collected", em));
                yield em > 0;
            }
            default -> false;
        };
        if (done) {
            level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
            world.setDirty();
        }
        return done ? 1 : 0;
    }

    // ---------------------------------------------------------------- saving

    public record Saved(Estate.State estate, Long origin, boolean built) {}

    static Saved save(Entry e) {
        return new Saved(e.estate.snapshot(), e.origin == null ? null : e.origin.asLong(), e.built);
    }

    static Entry load(Saved s) {
        return new Entry(Estate.restore(TUNING, s.estate()), s.origin() == null ? null : BlockPos.of(s.origin()), s.built());
    }
}
