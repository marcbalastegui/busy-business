package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * The commander golem and the good pillager (DESIGN.md 6, "Entre aldeas", point 7).
 * <p>
 * The commander is an iron golem at the cells' door. While he lives the village gets its golems back, one a day up to
 * one for each eight grown-ups, and he is the one the wanted pay (the mayor sends them to him). Killed, the cells stay
 * empty for some days and no golem comes; then another commander takes his place.
 * <p>
 * The good pillager is an odd neighbour who comes to some villages: he sells crossbows and arrows, and warns when
 * somebody comes with the omen of a raid. In a raid the others go for him first; killed, they mark his house:
 * "TRAITOR" on a sign, and an axe on the wall.
 */
public final class Guardians {
    private Guardians() {}

    public static final String COMMANDER = BusyBusiness.MOD_ID + ":commander";
    public static final String GOOD_PILLAGER = BusyBusiness.MOD_ID + ":good_pillager";
    private static final int EVERY = 100;
    /** Days without a commander after one is killed. */
    public static final int EMPTY_DAYS = 5;
    /** Grown-ups for each golem the commander keeps. */
    private static final int ADULTS_PER_GOLEM = 8;
    /** How far the commander goes from the cells' door before walking back. */
    private static final int BEAT = 20;
    /** From how many grown-ups a village may have a good pillager, and one in how many villages has one. */
    private static final int PILLAGER_FROM = 8;
    private static final int PILLAGER_ONE_IN = 4;
    /** How near somebody with the omen of a raid must come for him to warn. */
    private static final int OMEN_SMELL = 160;
    public static final int CROSSBOW_PRICE = 6;
    public static final int ARROWS = 16;
    public static final int ARROWS_PRICE = 2;

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || v.life.occupied()) continue;
            watch(level, world, v);
        }
    }

    /** The commander and the good pillager of one village look after it. Public for the tests. */
    public static void watch(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        commander(level, world, v);
        goodPillager(level, world, v);
    }

    // ---------------------------------------------------------------- the commander

    /** The commander of this village, if he stands now. */
    public static Optional<IronGolem> commanderOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return commanders(level, v).stream().findFirst();
    }

    private static List<IronGolem> commanders(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(IronGolem.class, new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v) + 32),
                g -> g.isAlive() && g.getPersistentData().contains(COMMANDER)
                        && g.getPersistentData().getLong(COMMANDER) == v.bell.asLong());
    }

    private static void commander(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (!v.town.hasCell()) return;
        int today = ShopService.today(v);
        BlockPos door = v.town.cellOutside();
        if (!Presence.ready(level, door, 2)) return; // he may not be there yet to be seen
        Optional<IronGolem> found = Presence.only(commanders(level, v), door);
        if (found.isEmpty()) {
            if (today < v.commanderBack) return; // the cells are empty for now
            IronGolem g = EntityType.IRON_GOLEM.create(level);
            if (g == null) return;
            BlockPos at = roomForAGolem(level, v.town.commanderPost());
            if (at == null) return; // no room just now: next time
            g.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0);
            g.setCustomName(Component.translatable("busybusiness.commander.name"));
            g.setPersistenceRequired();
            g.getPersistentData().putLong(COMMANDER, v.bell.asLong());
            level.addFreshEntity(g);
            if (v.commanderBack > 0) {
                v.life.chronicle().write(v.life.calendarDay(today), Chronicle.Kind.COMMANDER_NEW, null, "", "", "");
            }
            v.commanderBack = 0;
            world.setDirty();
            return;
        }
        IronGolem g = found.get();
        if (g.isInWall()) {
            // One put against the wall by an earlier version is choking: out of there.
            BlockPos at = roomForAGolem(level, v.town.commanderPost());
            if (at != null) g.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        if (g.getTarget() == null && !Refuge.isShut(v) && !g.blockPosition().closerThan(door, BEAT)) {
            g.getNavigation().moveTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 0.6);
        }
        // Once a day, the golems the village is short of.
        if (v.golemDay == today || !Presence.ready(level, v.bell, 4)) return;
        v.golemDay = today;
        world.setDirty();
        if (hasItsGolems(level, v)) return;
        IronGolem fresh = EntityType.IRON_GOLEM.create(level);
        if (fresh == null) return;
        BlockPos at = roomForAGolem(level, v.bell.offset(3, 0, 3));
        if (at == null) return;
        fresh.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(fresh);
    }

    /** Whether the village has as many golems as it should, its commander and its firefighters apart. */
    private static boolean hasItsGolems(ServerLevel level, ShopWorld.VillageEntry v) {
        int want = Math.max(1, v.village.villagers().size() / ADULTS_PER_GOLEM);
        return level.getEntitiesOfClass(IronGolem.class, new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v)),
                x -> x.isAlive() && !Firefighters.is(x) && !x.getPersistentData().contains(COMMANDER)).size() >= want;
    }

    /**
     * Minecraft's villagers call for a golem whenever five of them have not seen one lately, and in a large village that
     * is all the time: a hundred people had twenty in two days. Not over the village's number, nor while it has no commander.
     */
    public static void onGolemJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof IronGolem g) || !(event.getLevel() instanceof ServerLevel level)
                || g.getSpawnType() != net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED) return;
        ShopService.villageNear(level, g.blockPosition()).filter(v -> v.life != null).ifPresent(v -> {
            if (v.town.hasCell() && ShopService.today(v) < v.commanderBack || hasItsGolems(level, v)) event.setCanceled(true);
        });
    }

    /**
     * The free place on the ground nearest to this one where a golem fits whole: it is wider than a block, and against
     * a wall it chokes (Marc's test, 18 Dec: the commander appeared hurt, or died).
     */
    public static BlockPos roomForAGolem(ServerLevel level, BlockPos near) {
        for (int r = 0; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                        BlockPos at = near.offset(dx, dy, dz);
                        if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)
                                || !level.getFluidState(at).isEmpty()) continue;
                        if (level.noCollision(EntityType.IRON_GOLEM.getSpawnAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5)
                                .inflate(0.15, 0, 0.15))) return at;
                    }
                }
            }
        }
        return null;
    }

    /** Whether the village has a commander standing: then the wanted pay him, not the mayor. */
    public static boolean hasCommander(ServerLevel level, ShopWorld.VillageEntry v) {
        return commanderOf(level, v).isPresent();
    }

    // ---------------------------------------------------------------- the good pillager

    /** He comes to some villages of eight grown-ups or more, once: killed, he does not come back. */
    private static void goodPillager(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        Optional<Villager> him = pillagerOf(level, v);
        if (him.isEmpty() && v.goodPillager.isEmpty() && v.village.villagers().size() >= PILLAGER_FROM
                && Math.floorMod(v.bell.asLong() * 31 + 7, PILLAGER_ONE_IN) == 0) {
            comeToLive(level, world, v);
            return;
        }
        if (him.isEmpty()) return;
        dress(level, him.get(), v.bell);
        warn(level, world, v, him.get());
    }

    /** Clothes as they are worn where he has come to live (Marc, 27 Dec). */
    private static void dress(ServerLevel level, Villager x, BlockPos bell) {
        VillagerType type = Neighbours.looks(level.getBiome(bell));
        if (x.getVillagerData().getType() != type) x.setVillagerData(x.getVillagerData().setType(type));
    }

    /** The good pillager comes to live in the village. Public for the tests (it comes to one village in four). */
    public static Optional<Villager> comeToLive(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        {
            Villager x = EntityType.VILLAGER.create(level);
            if (x == null) return Optional.empty();
            Random random = new Random(v.bell.asLong());
            String name = Names.given(v.life.culture(), random);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, v.bell.offset(-4, 0, 2));
            x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            dress(level, x, v.bell);
            x.setCustomName(Component.translatable("busybusiness.good_pillager.name", name));
            x.setPersistenceRequired();
            x.getPersistentData().putLong(GOOD_PILLAGER, v.bell.asLong());
            level.addFreshEntity(x);
            v.goodPillager = name;
            v.life.chronicle().write(v.life.calendarDay(ShopService.today(v)), Chronicle.Kind.GOOD_PILLAGER_CAME, null, name, "", "");
            world.setDirty();
            return Optional.of(x);
        }
    }

    private static void warn(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Villager x) {
        // A raid: the others go for him first.
        Raid raid = level.getRaidAt(v.bell);
        if (raid != null && raid.isActive()) {
            for (Raider r : raid.getAllRaiders()) if (r.getTarget() == null && r.distanceTo(x) < 48) r.setTarget(x);
        }
        // Somebody with the omen of a raid is coming: he smells it, and says so (once a day).
        int today = ShopService.today(v);
        if (v.omenWarnedDay == today) return;
        for (ServerPlayer p : level.players()) {
            if (!p.blockPosition().closerThan(v.bell, OMEN_SMELL)) continue;
            if (!p.hasEffect(MobEffects.BAD_OMEN) && !p.hasEffect(MobEffects.RAID_OMEN)) continue;
            v.omenWarnedDay = today;
            world.setDirty();
            Component says = Component.translatable("busybusiness.errand.says", x.getCustomName(),
                    Component.translatable("busybusiness.good_pillager.warns"));
            for (ServerPlayer near : level.players()) {
                if (near.blockPosition().closerThan(v.bell, OMEN_SMELL)) near.sendSystemMessage(says);
            }
            level.playSound(null, x.blockPosition(), SoundEvents.PILLAGER_AMBIENT, SoundSource.NEUTRAL, 1f, 1.2f);
            return;
        }
    }

    public static Optional<Villager> pillagerOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v) + 32),
                x -> x.isAlive() && x.getPersistentData().contains(GOOD_PILLAGER)
                        && x.getPersistentData().getLong(GOOD_PILLAGER) == v.bell.asLong()).stream().findFirst();
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(GOOD_PILLAGER)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        long bell = target.getPersistentData().getLong(GOOD_PILLAGER);
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", target.getCustomName(),
                Component.translatable("busybusiness.good_pillager.hello")));
        MutableComponent line = Component.literal(" ")
                .append(option(bell, "crossbow", Component.translatable("busybusiness.good_pillager.crossbow", CROSSBOW_PRICE)))
                .append(" ")
                .append(option(bell, "arrows", Component.translatable("busybusiness.good_pillager.arrows", ARROWS, ARROWS_PRICE)));
        player.sendSystemMessage(line);
    }

    private static Component option(long bell, String what, Component text) {
        return Component.literal("[").append(text).append("]").withStyle(s -> s.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + bell + " " + what))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, text)));
    }

    public static final String COMMAND = BusyBusiness.MOD_ID + "_pillager";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("what", StringArgumentType.word())
                                .executes(ctx -> buy(ctx.getSource().getPlayerOrException(),
                                        LongArgumentType.getLong(ctx, "bell"), StringArgumentType.getString(ctx, "what"))))));
    }

    /** The player buys from him, standing near him: emeralds from their pockets. */
    public static int buy(ServerPlayer player, long bell, String what) {
        ServerLevel level = player.serverLevel();
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(bell));
        Optional<Villager> him = v == null ? Optional.empty() : pillagerOf(level, v);
        if (him.isEmpty() || him.get().distanceTo(player) > 8) return 0;
        boolean bow = what.equals("crossbow");
        int price = bow ? CROSSBOW_PRICE : ARROWS_PRICE;
        if (player.getInventory().countItem(Items.EMERALD) < price) {
            player.displayClientMessage(Component.translatable("busybusiness.estate.no_money", price), true);
            return 0;
        }
        int left = price;
        for (ItemStack s : player.getInventory().items) {
            if (left <= 0) break;
            if (!s.is(Items.EMERALD)) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        ItemStack goods = bow ? new ItemStack(Items.CROSSBOW) : new ItemStack(Items.ARROW, ARROWS);
        if (!player.getInventory().add(goods)) player.drop(goods, false);
        level.playSound(null, him.get().blockPosition(), SoundEvents.VILLAGER_TRADE, SoundSource.NEUTRAL, 1f, 0.8f);
        return 1;
    }

    // ---------------------------------------------------------------- deaths

    public static void onDeath(LivingDeathEvent event) {
        Entity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) return;
        ShopWorld world = ShopWorld.get(level);
        if (dead.getPersistentData().contains(COMMANDER)) {
            ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(dead.getPersistentData().getLong(COMMANDER)));
            if (v == null || v.life == null) return;
            int today = ShopService.today(v);
            v.commanderBack = today + EMPTY_DAYS;
            v.life.chronicle().write(v.life.calendarDay(today), Chronicle.Kind.COMMANDER_FELL, null, "", "", "");
            world.setDirty();
        } else if (dead.getPersistentData().contains(GOOD_PILLAGER)) {
            ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(dead.getPersistentData().getLong(GOOD_PILLAGER)));
            if (v == null || v.life == null) return;
            v.goodPillager = "dead";
            String name = dead.getCustomName() == null ? "" : dead.getCustomName().getString();
            v.life.chronicle().write(v.life.calendarDay(ShopService.today(v)), Chronicle.Kind.TRAITOR_MARKED, null, name, "", "");
            mark(level, dead.blockPosition());
            world.setDirty();
        }
    }

    /**
     * His house is marked: the bed nearest to where he fell, a "TRAITOR" sign on a wall beside it and an axe hung on
     * another. Public for the tests.
     */
    public static Optional<BlockPos> mark(ServerLevel level, BlockPos where) {
        Optional<BlockPos> bed = level.getPoiManager().findClosest(h -> h.is(PoiTypes.HOME), where, 32, PoiManager.Occupancy.ANY);
        BlockPos near = bed.orElse(where);
        boolean sign = false, axe = false;
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-3, 0, -3), near.offset(3, 2, 3))) {
            if (sign && axe) break;
            if (!level.getBlockState(p).isAir()) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos wall = p.relative(d.getOpposite());
                if (!level.getBlockState(wall).isSolidRender(level, wall)) continue;
                if (!sign) {
                    level.setBlockAndUpdate(p, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, d));
                    if (level.getBlockEntity(p) instanceof SignBlockEntity s) {
                        SignText text = new SignText().setMessage(1, Component.literal("TRAITOR"))
                                .setColor(DyeColor.RED).setHasGlowingText(true);
                        s.setText(text, true);
                        s.setWaxed(true);
                        s.setChanged();
                    }
                    sign = true;
                } else if (!axe) {
                    ItemFrame frame = new ItemFrame(level, p, d);
                    frame.setItem(new ItemStack(Items.IRON_AXE), false);
                    frame.setInvulnerable(true);
                    level.addFreshEntity(frame);
                    axe = true;
                }
                break;
            }
        }
        return sign ? Optional.of(near) : Optional.empty();
    }
}
