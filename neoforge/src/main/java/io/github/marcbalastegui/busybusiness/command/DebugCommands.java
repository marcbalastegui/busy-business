package io.github.marcbalastegui.busybusiness.command;

import com.mojang.brigadier.CommandDispatcher;
import io.github.marcbalastegui.busybusiness.world.Caravans;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.Scenario;
import io.github.marcbalastegui.busybusiness.core.sim.Simulator;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Debug commands. For now only "/busybusiness simulate", which runs the core
 * simulator on the server and prints a short summary in chat.
 */
public final class DebugCommands {
    private DebugCommands() {}

    /** An assault on the village the player is in: now, or planned for tomorrow (to hear the warning). */
    private static int assault(CommandSourceStack source, boolean now) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        var v = io.github.marcbalastegui.busybusiness.world.Analyst.here(player).orElse(null);
        if (v == null || v.life == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.raid.none"));
            return 0;
        }
        int today = io.github.marcbalastegui.busybusiness.world.ShopService.today(v);
        int from = level.random.nextInt(4);
        v.life.planAssaultFor(now ? today : today + 1, from);
        v.assaultWarned = -1;
        if (now) io.github.marcbalastegui.busybusiness.world.Assaults.start(level, v, from);
        io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level).setDirty();
        source.sendSuccess(() -> Component.translatable(now ? "commands.busybusiness.assault.now" : "commands.busybusiness.assault.tomorrow",
                Component.translatable("busybusiness.direction." + from)), false);
        return 1;
    }

    /** What a raid leaves behind, at the village the player is in, without a raid: repelled (by them), lost, or big and lost. */
    private static int raid(CommandSourceStack source, boolean lost, boolean big) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level);
        var v = io.github.marcbalastegui.busybusiness.world.Analyst.here(player).orElse(null);
        if (v == null || v.life == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.raid.none"));
            return 0;
        }
        var r = io.github.marcbalastegui.busybusiness.world.Pillagers.after(level, world, v,
                lost ? io.github.marcbalastegui.busybusiness.core.life.VillageLife.RaidOutcome.LOST
                        : io.github.marcbalastegui.busybusiness.core.life.VillageLife.RaidOutcome.REPELLED,
                big, lost ? java.util.Set.of() : java.util.Set.of(player.getUUID()));
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.raid.done", r.stolen(),
                io.github.marcbalastegui.busybusiness.core.econ.Money.format(r.treasury()),
                Component.translatable(r.occupied() ? "commands.busybusiness.raid.occupied"
                        : "commands.busybusiness.raid.free")), false);
        return 1;
    }

    /** The estates the mod knows, nearest first: where they are, what they grow, and whether they are for sale. */
    /** The fisheries of this world, the nearest first, with a button to go there. */
    private static int fisheries(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var list = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(player.serverLevel()).fisheries.values().stream().sorted(java.util.Comparator.comparingDouble(e ->
                Math.hypot(e.fishery.x() - player.getX(), e.fishery.z() - player.getZ()))).toList();
        if (list.isEmpty()) source.sendFailure(Component.translatable("commands.busybusiness.fishery.none"));
        for (var e : list) {
            var at = e.origin != null ? e.door() : new BlockPos(e.fishery.x(), 90, e.fishery.z());
            Component go = button(Component.translatable("commands.busybusiness.estates.go"), net.minecraft.ChatFormatting.GREEN,
                    net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + at.getX() + " " + at.getY() + " " + at.getZ(),
                    "chat.coordinates.tooltip");
            source.sendSuccess(() -> Component.translatable("commands.busybusiness.fishery.line", e.fishery.name(), e.fishery.hands(),
                    (int) Math.hypot(e.fishery.x() - player.getX(), e.fishery.z() - player.getZ())).append(" ").append(go), false);
        }
        return list.size();
    }

    /** A fishery on the shore nearest to the player, now. */
    private static int fishery(CommandSourceStack source, boolean large) {
        var level = source.getLevel();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level);
        var e = io.github.marcbalastegui.busybusiness.world.Fisheries.found(level, world, BlockPos.containing(source.getPosition()), large
                ? io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.LARGE : io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.SMALL);
        if (!io.github.marcbalastegui.busybusiness.world.Fisheries.build(level, world, e)) {
            world.fisheries.remove(e.fishery.id());
            source.sendFailure(Component.translatable("commands.busybusiness.fishery.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.fishery.yes", e.fishery.name(), e.door().toShortString()), true);
        return 1;
    }

    /** The muleteer of the nearest fishery comes to the nearest village this afternoon. */
    private static int muleteer(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var level = source.getLevel();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level);
        var e = world.fisheries.values().stream().min(java.util.Comparator.comparingDouble(x ->
                Math.hypot(x.fishery.x() - v.get().bell.getX(), x.fishery.z() - v.get().bell.getZ()))).orElse(null);
        if (e == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.fishery.none"));
            return 0;
        }
        world.region.sendFish(Long.toString(v.get().bell.asLong()), new io.github.marcbalastegui.busybusiness.core.region.Region.FishLoad(
                world.dateOf(level.getDayTime() / 24000L) + 1, e.fishery.id(), 12, 40));
        world.setDirty();
        level.setDayTime(level.getDayTime() / 24000 * 24000 + io.github.marcbalastegui.busybusiness.world.Muleteers.COMES);
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.muleteer.yes", e.fishery.name()), true);
        return 1;
    }

    private static int estates(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(player.serverLevel());
        var list = world.estates.values().stream().sorted(java.util.Comparator.comparingDouble(e ->
                Math.hypot(e.estate.x() - player.getX(), e.estate.z() - player.getZ()))).toList();
        if (list.isEmpty()) source.sendFailure(Component.translatable("commands.busybusiness.estates.none"));
        for (var e : list) {
            var x = e.estate;
            // Where it stands, if it is built; else where it will be when somebody comes near.
            int ex = e.origin != null ? e.origin.getX() + 13 : x.x(), ez = e.origin != null ? e.origin.getZ() - 3 : x.z();
            String y = e.origin != null ? Integer.toString(e.origin.getY() + 1) : "~";
            Component go = button(Component.translatable(e.origin != null ? "commands.busybusiness.estates.go"
                            : "commands.busybusiness.estates.unseen"), net.minecraft.ChatFormatting.GREEN,
                    net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + ex + " " + y + " " + ez,
                    "chat.coordinates.tooltip");
            source.sendSuccess(() -> Component.translatable(x.forSale() ? "commands.busybusiness.estates.row_sale"
                    : "commands.busybusiness.estates.row", x.name(),
                    new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            net.minecraft.resources.ResourceLocation.parse(x.kind().good))).getHoverName(),
                    ex, ez, (int) Math.hypot(ex - player.getX(), ez - player.getZ()), x.stock()).append(" ").append(go), false);
        }
        return list.size();
    }

    /** A hikers' camp near the player now, to see it without waiting. */
    private static int camp(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        var e = io.github.marcbalastegui.busybusiness.world.Hikers.pitchNear(level,
                io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level), player);
        if (e.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.camp.none"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.camp.done", e.get().camp.people().size(),
                e.get().fire.getX(), e.get().fire.getZ()), false);
        return 1;
    }

    /** A storm tomorrow, or today. */
    private static int storm(CommandSourceStack source, int strength, int in) {
        var level = source.getLevel();
        long day = level.getDayTime() / 24000L;
        io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day + in, strength);
        // A flood now is to see the water come up now, not at eleven.
        if (strength > 0 && in == 0) level.setDayTime(day * 24000L + io.github.marcbalastegui.busybusiness.world.Downpours.NOW);
        return storm(source, false);
    }

    private static int storm(CommandSourceStack source, boolean inside) {
        var v = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (v.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        Component report = inside ? Component.literal(io.github.marcbalastegui.busybusiness.world.Downpours.report(source.getLevel(), v.get())
                + "; golems: " + io.github.marcbalastegui.busybusiness.world.Refuge.report(source.getLevel(), v.get())
                + "; " + io.github.marcbalastegui.busybusiness.world.Infirmary.report(source.getLevel(), v.get()))
                : io.github.marcbalastegui.busybusiness.world.Downpours.forecast(source.getLevel(), v.get());
        source.sendSuccess(() -> report, true);
        return 1;
    }

    /** What burns in the village here, and what its firefighters are doing about it. */
    private static int fire(CommandSourceStack source) {
        var v = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (v.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        String report = io.github.marcbalastegui.busybusiness.world.Firefighters.report(source.getLevel(), v.get());
        source.sendSuccess(() -> Component.literal(report), true);
        return 1;
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        io.github.marcbalastegui.busybusiness.world.Hikers.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Estates.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Fisheries.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Guardians.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Downpours.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Temple.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Infirmary.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Farrier.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Caravans.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Tavern.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Dealer.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Forgery.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Vagabonds.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Nomads.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Auctions.register(dispatcher);
        io.github.marcbalastegui.busybusiness.world.Crimes.register(dispatcher);
        dispatcher.register(Commands.literal(BusyBusiness.MOD_ID)
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("simulate").executes(ctx -> simulate(ctx.getSource())))
                .then(Commands.literal("day").executes(ctx -> day(ctx.getSource())))
                .then(Commands.literal("village").executes(ctx -> village(ctx.getSource())))
                .then(Commands.literal("camp").executes(ctx -> camp(ctx.getSource())))
                .then(Commands.literal("storm").executes(ctx -> storm(ctx.getSource(), false))
                        .then(Commands.literal("debug").executes(ctx -> storm(ctx.getSource(), true)))
                        .then(Commands.literal("rain").executes(ctx -> storm(ctx.getSource(), 0, 1))
                                .then(Commands.literal("now").executes(ctx -> storm(ctx.getSource(), 0, 0))))
                        // One lump of sand that goes by, or well aimed.
                        .then(Commands.literal("gust_by").executes(ctx -> {
                            io.github.marcbalastegui.busybusiness.world.SandGust.at(ctx.getSource().getLevel(), ctx.getSource().getPlayerOrException(), 2.5);
                            return 1;
                        }))
                        .then(Commands.literal("gust").executes(ctx -> {
                            io.github.marcbalastegui.busybusiness.world.SandGust.at(ctx.getSource().getLevel(), ctx.getSource().getPlayerOrException(), 0);
                            return 1;
                        }))
                        // The same thing by its name in the desert.
                        .then(Commands.literal("sand").executes(ctx -> storm(ctx.getSource(), 2, 1))
                                .then(Commands.literal("now").executes(ctx -> storm(ctx.getSource(), 2, 0)))
                                .then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 3))
                                        .executes(ctx -> storm(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level"), 1))
                                        .then(Commands.literal("now").executes(ctx -> storm(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level"), 0)))))
                        .then(Commands.literal("flood").executes(ctx -> storm(ctx.getSource(), 2, 1))
                                .then(Commands.literal("now").executes(ctx -> storm(ctx.getSource(), 2, 0)))
                                .then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 3))
                                        .executes(ctx -> storm(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level"), 1))
                                        .then(Commands.literal("now").executes(ctx -> storm(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level"), 0))))))
                .then(Commands.literal("fire").executes(ctx -> fire(ctx.getSource())))
                .then(Commands.literal("estates").executes(ctx -> estates(ctx.getSource())))
                .then(Commands.literal("fishery").executes(ctx -> fisheries(ctx.getSource()))
                        .then(Commands.literal("small").executes(ctx -> fishery(ctx.getSource(), false)))
                        .then(Commands.literal("large").executes(ctx -> fishery(ctx.getSource(), true))))
                .then(Commands.literal("muleteer").executes(ctx -> muleteer(ctx.getSource())))
                .then(Commands.literal("assault")
                        .then(Commands.literal("now").executes(ctx -> assault(ctx.getSource(), true)))
                        .then(Commands.literal("tomorrow").executes(ctx -> assault(ctx.getSource(), false))))
                .then(Commands.literal("raid")
                        .then(Commands.literal("repelled").executes(ctx -> raid(ctx.getSource(), false, false)))
                        .then(Commands.literal("lost").executes(ctx -> raid(ctx.getSource(), true, false)))
                        .then(Commands.literal("big").executes(ctx -> raid(ctx.getSource(), true, true))))
                .then(Commands.literal("letter")
                        .then(Commands.literal("neighbour").executes(ctx -> letter(ctx.getSource(), false)))
                        .then(Commands.literal("honoured").executes(ctx -> letter(ctx.getSource(), true))))
                .then(Commands.literal("dealer").executes(ctx -> dealer(ctx.getSource())))
                .then(Commands.literal("vagrant").executes(ctx -> vagrant(ctx.getSource(), false))
                        .then(Commands.literal("surly").executes(ctx -> vagrant(ctx.getSource(), true)))
                        .then(Commands.literal("wild").executes(ctx -> wild(ctx.getSource(), false))
                                .then(Commands.literal("surly").executes(ctx -> wild(ctx.getSource(), true)))))
                .then(Commands.literal("nomad").executes(ctx -> nomad(ctx.getSource())))
                .then(Commands.literal("gibberish").executes(ctx -> gibberish(ctx.getSource())))
                .then(Commands.literal("farrier").executes(ctx -> farrier(ctx.getSource()))
                        .then(Commands.literal("shoe").executes(ctx -> shoe(ctx.getSource()))))
                .then(Commands.literal("caravan").executes(ctx -> caravan(ctx.getSource()))
                        .then(Commands.literal("bandits").executes(ctx -> bandits(ctx.getSource()))))
                .then(Commands.literal("creepy").executes(ctx -> creepy(ctx.getSource())))
                .then(Commands.literal("errands").executes(ctx -> errands(ctx.getSource())))
                .then(Commands.literal("shopping").executes(ctx -> shopping(ctx.getSource())))
                .then(Commands.literal("gesture").then(Commands.argument("which",
                                com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                java.util.Arrays.stream(io.github.marcbalastegui.busybusiness.world.Gesture.values()).map(g -> g.id()), b))
                        .executes(ctx -> gesture(ctx.getSource(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "which")))))
                .then(Commands.literal("tavern").executes(ctx -> tavern(ctx.getSource())))
                .then(Commands.literal("cards").executes(ctx -> cards(ctx.getSource(), false))
                        .then(Commands.literal("sit").executes(ctx -> cards(ctx.getSource(), true))))
                .then(Commands.literal("travellers").executes(ctx -> travellers(ctx.getSource(), false))
                        .then(Commands.literal("cart").executes(ctx -> travellers(ctx.getSource(), true))))
                .then(Commands.literal("children")
                        .then(Commands.literal("bring").executes(ctx -> {
                            var v = living(ctx.getSource());
                            if (v.isEmpty()) return 0;
                            int came = io.github.marcbalastegui.busybusiness.world.Lives.bringChildren(ctx.getSource().getLevel(), v.get(),
                                    BlockPos.containing(ctx.getSource().getPosition()), 4);
                            ctx.getSource().sendSuccess(() -> Component.translatable("commands.busybusiness.children.bring", came), false);
                            return came;
                        }))
                        .then(Commands.literal("tag").executes(ctx -> children(ctx.getSource(), false)))
                        .then(Commands.literal("follow").executes(ctx -> children(ctx.getSource(), true))))
                .then(Commands.literal("priest")
                        .then(Commands.literal("burial").executes(ctx -> priest(ctx.getSource(), io.github.marcbalastegui.busybusiness.world.Rites.Kind.BURIAL)))
                        .then(Commands.literal("procession").executes(ctx -> priest(ctx.getSource(), io.github.marcbalastegui.busybusiness.world.Rites.Kind.PROCESSION)))
                        .then(Commands.literal("sermon").executes(ctx -> priest(ctx.getSource(), io.github.marcbalastegui.busybusiness.world.Rites.Kind.SERMON))))
                .then(Commands.literal("sound").then(Commands.argument("which",
                                com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                io.github.marcbalastegui.busybusiness.world.Ambience.DEMOS, b))
                        .executes(ctx -> sound(ctx.getSource(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "which")))))
                .then(Commands.literal("feast").executes(ctx -> feast(ctx.getSource()))
                        .then(Commands.literal("parade").executes(ctx -> parade(ctx.getSource()))))
                .then(Commands.literal("race").executes(ctx -> race(ctx.getSource())))
                .then(Commands.literal("auction").executes(ctx -> auction(ctx.getSource())))
                .then(Commands.literal("pole").then(Commands.literal("trust").executes(ctx -> pole(ctx.getSource(), false)))
                        .then(Commands.literal("feast").executes(ctx -> pole(ctx.getSource(), true))))
                .then(Commands.literal("kiosk").executes(ctx -> kiosk(ctx.getSource())))
                .then(Commands.literal("market").executes(ctx -> market(ctx.getSource())))
                .then(Commands.literal("layout").then(Commands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                io.github.marcbalastegui.busybusiness.world.TownStructure.layouts(null), b))
                        .executes(ctx -> layout(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("region").executes(ctx -> region(ctx.getSource())))
                .then(Commands.literal("locate").executes(ctx -> locate(ctx.getSource(), null))
                        .then(Commands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                        io.github.marcbalastegui.busybusiness.world.Regions.places(ctx.getSource().getLevel())
                                                .stream().map(p -> p.name()), b))
                                .executes(ctx -> locate(ctx.getSource(),
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("exodus").executes(ctx -> exodus(ctx.getSource())))
                .then(Commands.literal("neighbours").executes(ctx -> neighbours(ctx.getSource())))
                .then(Commands.literal("calendar").executes(ctx -> calendar(ctx.getSource())))
                .then(Commands.literal("townhall").executes(ctx -> townHall(ctx.getSource(), false))
                        .then(Commands.literal("all").executes(ctx -> townHall(ctx.getSource(), true))))
                .then(Commands.literal("shops").executes(ctx -> shops(ctx.getSource())))
                .then(Commands.literal("breakdown").then(Commands.argument("type", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                BusyBusiness.CATALOG.producerTypes().stream().map(t -> t.id()), b))
                        .executes(ctx -> breakdown(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "type")))))
                .then(Commands.literal("found").then(Commands.argument("type",
                                com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                BusyBusiness.CATALOG.producerTypes().stream().map(t -> t.id()), b))
                        .executes(ctx -> found(ctx.getSource(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "type"))))));
    }

    /** The date in the nearest living village, its market day and its next holiday (DESIGN.md 6). */
    private static int calendar(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()))
                .filter(v -> v.life != null);
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        source.sendSuccess(() -> io.github.marcbalastegui.busybusiness.world.Town.describe(village.get()), false);
        return 1;
    }

    /** Puts up now what the nearest living village lacks of its own town hall: the building, fire and cemetery. */
    private static int townHall(CommandSourceStack source, boolean anySize) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()))
                .filter(v -> v.life != null);
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        io.github.marcbalastegui.busybusiness.world.Town.anySize = anySize;
        java.util.List<String> built;
        try {
            built = io.github.marcbalastegui.busybusiness.world.Town.build(source.getLevel(), village.get());
        } finally {
            io.github.marcbalastegui.busybusiness.world.Town.anySize = false;
        }
        if (built.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.townhall.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.townhall.yes", String.join(", ", built)), true);
        return 1;
    }

    /** Puts up the grocery and the eating house now, and says where they are. */
    private static int shops(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition())).filter(v -> v.life != null);
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        io.github.marcbalastegui.busybusiness.world.Premises.buildAll(source.getLevel(), village.get()).forEach(line -> source.sendSuccess(() -> line, false));
        return 1;
    }

    /** Puts up a kiosk now in the nearest village with a company: otherwise only new villages have one. */
    private static int kiosk(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var at = io.github.marcbalastegui.busybusiness.world.Kiosk.buildNow(source.getLevel(), village.get());
        if (at.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.kiosk.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.kiosk.yes", at.get().toShortString()), true);
        return 1;
    }

    private static java.util.Optional<io.github.marcbalastegui.busybusiness.world.ShopWorld.VillageEntry> living(CommandSourceStack source) {
        var v = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition())).filter(x -> x.life != null);
        if (v.isEmpty()) source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
        return v;
    }

    /** The player becomes a neighbour, or one with honours, of the nearest village now, with the letter. */
    private static int letter(CommandSourceStack source, boolean honoured) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var v = living(source);
        if (v.isEmpty()) return 0;
        int today = ShopService.today(v.get());
        var standing = v.get().life.standing();
        standing.grant(today, player.getUUID(), honoured ? io.github.marcbalastegui.busybusiness.core.life.Standing.Level.HONOURED
                : io.github.marcbalastegui.busybusiness.core.life.Standing.Level.NEIGHBOUR);
        var paper = io.github.marcbalastegui.busybusiness.ModContent.NEIGHBOUR_LETTER.get().of(player.getGameProfile().getName(),
                honoured ? "honoured" : "neighbour", v.get().bell.getX(), v.get().bell.getZ(), today);
        if (!player.getInventory().add(paper)) player.drop(paper, false);
        io.github.marcbalastegui.busybusiness.world.ShopWorld.get(source.getLevel()).setDirty();
        source.sendSuccess(() -> Component.translatable(honoured ? "commands.busybusiness.letter.honoured"
                : "commands.busybusiness.letter.neighbour", io.github.marcbalastegui.busybusiness.world.Regions.name(v.get()),
                (int) Math.floor(standing.fame(player.getUUID()))), true);
        return 1;
    }

    /** Somebody of the nearest village who lives alone loses everything now. */
    private static int vagrant(CommandSourceStack source, boolean surly) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var who = io.github.marcbalastegui.busybusiness.world.Vagabonds.make(source.getLevel(), v.get(), surly);
        if (who.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.vagrant.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.vagrant.yes",
                v.get().life.vagrants().get(who.get()).orElseThrow().name()), true);
        return 1;
    }

    /** A vagrant of the woods lies down near the player now, whatever the biome. */
    private static int wild(CommandSourceStack source, boolean surly) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(source.getLevel());
        var w = io.github.marcbalastegui.busybusiness.world.Woods.camp(source.getLevel(), world, player, surly, false);
        if (w.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.camp.none"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.vagrant.wild", w.get().given + " " + w.get().surname,
                net.minecraft.core.BlockPos.of(w.get().at).toShortString()), true);
        return 1;
    }

    /** The nomad camps near the player now, and takes them for a friend. */
    private static int nomad(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(source.getLevel());
        var at = io.github.marcbalastegui.busybusiness.world.Nomads.camp(source.getLevel(), world, player);
        if (at.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.camp.none"));
            return 0;
        }
        world.odd.friends.put(player.getUUID().toString(), io.github.marcbalastegui.busybusiness.world.Nomads.FRIEND);
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.nomad.yes", at.get().toShortString()), true);
        return 1;
    }

    /** The gibberish man calls on the player now, with an errand. */
    private static int gibberish(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var v = living(source);
        if (v.isEmpty()) return 0;
        io.github.marcbalastegui.busybusiness.world.Gibberish.bring(source.getLevel(), v.get(), source.getPlayerOrException());
        return 1;
    }

    /** He sets to the player's horse, as when told by chat. */
    private static int shoe(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var v = living(source);
        return v.isEmpty() ? 0 : io.github.marcbalastegui.busybusiness.world.Farrier.horse(source.getPlayerOrException(), v.get().bell.asLong());
    }

    /** Where the farrier of this village is. */
    private static int farrier(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var at = io.github.marcbalastegui.busybusiness.world.Farrier.where(v.get());
        if (at.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.farrier.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.farrier.yes", at.get().toShortString()), false);
        return 1;
    }

    /** A caravan comes to this village now, or says where the one there is, and where it goes. */
    private static int caravan(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var level = source.getLevel();
        BlockPos bell = v.get().bell;
        boolean came = Caravans.come(level, io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level), v.get());
        var t = Caravans.trip(level, bell);
        if (t.isEmpty()) {
            var far = Caravans.distances(io.github.marcbalastegui.busybusiness.world.ShopWorld.get(level), v.get());
            boolean near = far.stream().anyMatch(d -> d >= Caravans.tuning.nearest() && d <= Caravans.tuning.furthest());
            source.sendFailure(Component.translatable(near ? "commands.busybusiness.caravan.no_room" : "commands.busybusiness.caravan.nowhere",
                    Caravans.tuning.nearest(), Caravans.tuning.furthest(), far.stream().limit(4).map(String::valueOf).collect(java.util.stream.Collectors.joining(", "))));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(came ? "commands.busybusiness.caravan.yes" : "commands.busybusiness.caravan.there",
                BlockPos.of(t.get().at[0]).toShortString(), t.get().place, t.get().toX + " ~ " + t.get().toZ), false);
        return 1;
    }

    /** The bandits of the player's caravan come out now. */
    private static int bandits(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (Caravans.soon(source.getPlayerOrException())) return 1;
        source.sendFailure(Component.translatable("commands.busybusiness.caravan.none"));
        return 0;
    }

    /** The tavern opens now, with its regulars and the minstrel, whatever the hour. */
    private static int tavern(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.TavernLife.force(source.getLevel(), v.get())) {
            source.sendFailure(Component.translatable("commands.busybusiness.tavern.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.tavern.yes",
                v.get().town.beermanSpot().toShortString()), false);
        return 1;
    }

    /** The card game of the saloon, now and with money to play; {@code sit} also takes the player to their stool. */
    private static int cards(CommandSourceStack source, boolean sit) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.CardGame.force(source.getLevel(), v.get())) {
            source.sendFailure(Component.translatable("commands.busybusiness.cards.no"));
            return 0;
        }
        if (sit && source.getPlayer() != null) io.github.marcbalastegui.busybusiness.world.CardGame.sit(source.getLevel(), v.get(), source.getPlayer());
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.cards.yes"), false);
        return 1;
    }

    /** Somebody comes along the road now, on foot or with a cart, whatever the hour. */
    private static int travellers(CommandSourceStack source, boolean cart) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.Travellers.force(source.getLevel(), v.get(), cart)) {
            source.sendFailure(Component.translatable("commands.busybusiness.travellers.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.travellers.yes",
                v.get().town.tavernDoor().toShortString()), false);
        return 1;
    }

    /** The children near the player play tag now, or go after the player. */
    private static int children(CommandSourceStack source, boolean follow) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var v = living(source);
        if (v.isEmpty()) return 0;
        boolean done = follow ? io.github.marcbalastegui.busybusiness.world.Children.follow(source.getLevel(), v.get(), player)
                : io.github.marcbalastegui.busybusiness.world.Children.play(source.getLevel(), v.get(), player.position());
        if (!done) source.sendFailure(Component.translatable("commands.busybusiness.children.no"));
        else source.sendSuccess(() -> Component.translatable("commands.busybusiness.children." + (follow ? "follow" : "tag")), false);
        return done ? 1 : 0;
    }

    /** The priest holds one of these now, whatever the day. */
    private static int priest(CommandSourceStack source, io.github.marcbalastegui.busybusiness.world.Rites.Kind kind) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.Rites.force(source.getLevel(), v.get(), kind)) {
            source.sendFailure(Component.translatable("commands.busybusiness.priest.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.priest.yes",
                v.get().town.priestSpot().toShortString()), false);
        return 1;
    }

    /** One of the village's sounds by itself, to listen to it. */
    private static int sound(CommandSourceStack source, String which) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (io.github.marcbalastegui.busybusiness.world.Ambience.demo(source.getLevel(), source.getPlayerOrException(), which)) {
            source.sendSuccess(() -> Component.translatable("commands.busybusiness.sound.yes", which), false);
            return 1;
        }
        source.sendFailure(Component.translatable("commands.busybusiness.sound.no"));
        return 0;
    }

    /** Some of the neighbours around set out on their own errands now: sacks, visits, talks. */
    private static int errands(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        int n = io.github.marcbalastegui.busybusiness.world.Rounds.startSome(source.getLevel(), v.get());
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.errands", n), false);
        return n;
    }

    /** The nearest neighbour takes a carrot home and puts it away in the chest. */
    private static int shopping(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var who = io.github.marcbalastegui.busybusiness.world.Rounds.sendHome(source.getLevel(), v.get(), source.getPosition());
        if (who.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.shopping.nobody"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.shopping", who.get().getDisplayName()), false);
        return 1;
    }

    /** Every villager within 16 blocks makes this gesture now; if it is to carry, each a sack of the next size. */
    private static int gesture(CommandSourceStack source, String which) {
        var gesture = java.util.Arrays.stream(io.github.marcbalastegui.busybusiness.world.Gesture.values())
                .filter(g -> g.id().equals(which)).findFirst();
        var near = source.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                new net.minecraft.world.phys.AABB(source.getPosition(), source.getPosition()).inflate(16), x -> !x.isSleeping());
        if (gesture.isEmpty() || near.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.gesture.no"));
            return 0;
        }
        near.sort(java.util.Comparator.comparingDouble(net.minecraft.world.entity.Entity::getX));
        for (int i = 0; i < near.size(); i++) io.github.marcbalastegui.busybusiness.world.Gestures.show(source.getLevel(), near.get(i), gesture.get(), i);
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.gesture.yes", near.size(), which), false);
        return near.size();
    }

    /** Today is the great feast of the nearest village, whatever the date. */
    private static int parade(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.Parade.force(source.getLevel(), v.get())) {
            source.sendFailure(Component.translatable("commands.busybusiness.parade.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.parade.yes",
                io.github.marcbalastegui.busybusiness.world.Town.fire(v.get()).orElseThrow().toShortString()), false);
        return 1;
    }

    private static int feast(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (io.github.marcbalastegui.busybusiness.world.Town.fire(v.get()).isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.feast.no"));
            return 0;
        }
        io.github.marcbalastegui.busybusiness.world.Feasts.force(source.getLevel(), v.get());
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.feast.yes"), true);
        return 1;
    }

    /** Today the nearest village runs its horse race, whatever the date; the track is laid if it has none. */
    private static int race(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.HorseRace.force(source.getLevel(), v.get())) {
            source.sendFailure(Component.translatable("commands.busybusiness.race.no"));
            return 0;
        }
        BlockPos gate = BlockPos.containing(io.github.marcbalastegui.busybusiness.world.HorseRace.spot(v.get(), 1, 0.9));
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.race.yes", gate.toShortString()), true);
        return 1;
    }

    /** The auction of the nearest village now, whatever the day. */
    private static int auction(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        if (!io.github.marcbalastegui.busybusiness.world.Auctions.force(source.getLevel(), v.get())) {
            source.sendFailure(Component.translatable("commands.busybusiness.auction.no"));
            return 0;
        }
        return 1;
    }

    /** The feast of the greasy pole now, with the player in it; or the tribe trusts the player enough to climb it, with new tries. */
    private static int pole(CommandSourceStack source, boolean feast) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var v = living(source);
        if (v.isEmpty()) return 0;
        boolean done = feast ? io.github.marcbalastegui.busybusiness.world.Poles.force(source.getLevel(), v.get(), player)
                : io.github.marcbalastegui.busybusiness.world.Poles.trust(source.getLevel(), v.get(), player);
        if (!done) source.sendFailure(Component.translatable("commands.busybusiness.pole.no"));
        else if (!feast) source.sendSuccess(() -> Component.translatable("commands.busybusiness.pole.trust"), false);
        return done ? 1 : 0;
    }

    /** The creepy man's house in the nearest village now, whatever its size. */
    private static int creepy(CommandSourceStack source) {
        var v = living(source);
        if (v.isEmpty()) return 0;
        var at = io.github.marcbalastegui.busybusiness.world.CreepyMan.build(source.getLevel(), v.get());
        if (at.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.creepy.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.creepy.yes", at.get().toShortString()), true);
        return 1;
    }

    /** Brings the dealer to the nearest village now, whatever its size and the hour, for five minutes. */
    private static int dealer(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty() || village.get().life == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var at = io.github.marcbalastegui.busybusiness.world.Dealer.bring(source.getLevel(), village.get());
        if (at.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.dealer.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.dealer.yes", at.get().toShortString()), true);
        return 1;
    }

    /** Puts the market up now in the nearest village, without waiting for it. */
    /** A village of this layout where one is: it takes the place of whatever stands there. */
    private static int layout(CommandSourceStack source, String name) {
        var at = net.minecraft.core.BlockPos.containing(source.getPosition());
        var bell = io.github.marcbalastegui.busybusiness.world.TownStructure.layOut(source.getLevel(), name,
                name.startsWith("desert_") ? "desert" : name.startsWith("west_") ? "west" : name.startsWith("rich_") ? "rich" : name.startsWith("tribe_") ? "tribe" : null, source.getLevel().getRandom().nextInt(4), at);
        if (bell == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.layout.no", name));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.layout.yes", name, bell.toShortString()), true);
        return 1;
    }

    private static int market(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var site = io.github.marcbalastegui.busybusiness.world.Market.build(source.getLevel(), village.get());
        if (site.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.market.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.market.yes",
                site.get().origin.toShortString()), true);
        return 1;
    }

    /** The nearest village's name and its neighbour villages (DESIGN.md 6, "Entre aldeas"). */
    private static int region(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty() || village.get().life == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var v = village.get();
        var region = io.github.marcbalastegui.busybusiness.world.ShopWorld.get(source.getLevel()).region;
        String id = Long.toString(v.bell.asLong());
        var near = region.neighbours(id);
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.region.head",
                io.github.marcbalastegui.busybusiness.world.Regions.name(v), near.size(), region.coming(id)), false);
        var me = region.member(id).orElse(null);
        if (me == null) return near.size(); // not in the region (only on the test server)
        for (var n : near) {
            source.sendSuccess(() -> Component.translatable(n.id().startsWith("far:")
                    ? "commands.busybusiness.region.row_far" : "commands.busybusiness.region.row", n.name(),
                    (int) Math.hypot(n.x() - me.x(), n.z() - me.z()), region.travelDays(me, n)), false);
        }
        return near.size();
    }

    /** Where a village is, by its name, with its coordinates to click like Minecraft's /locate; without a name, all. */
    private static int locate(CommandSourceStack source, String name) {
        BlockPos from = BlockPos.containing(source.getPosition());
        var places = io.github.marcbalastegui.busybusiness.world.Regions.places(source.getLevel()).stream()
                .filter(p -> name == null || plain(p.name()).startsWith(plain(name)))
                .sorted(java.util.Comparator.comparingDouble(p -> p.at().distSqr(from))).limit(10).toList();
        if (places.isEmpty() && name == null) {
            BlockPos at = unseen(source.getLevel(), from);
            if (at != null) {
                source.sendSuccess(() -> Component.translatable("commands.busybusiness.locate.unseen", coords(at), blocks(from, at), copy(at)), false);
                return 1;
            }
        }
        if (places.isEmpty()) {
            source.sendFailure(name == null ? Component.translatable("commands.busybusiness.village.none")
                    : Component.translatable("commands.busybusiness.locate.none", name));
            return 0;
        }
        for (var p : places) {
            source.sendSuccess(() -> Component.translatable(p.visited() ? "commands.busybusiness.locate.row"
                    : "commands.busybusiness.locate.row_far", p.name(), coords(p.at()), blocks(from, p.at()), copy(p.at())), false);
        }
        return places.size();
    }

    /**
     * The nearest village where nobody has been yet, over the ground, or null: in a new world none is known by name
     * (Marc, 26 Dec: "no encuentra ninguna aldea").
     */
    private static BlockPos unseen(net.minecraft.server.level.ServerLevel level, BlockPos from) {
        BlockPos at = level.findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, from, 100, false);
        if (at == null) return null;
        var chunks = level.getChunkSource();
        return at.atY(chunks.getGenerator().getFirstFreeHeight(at.getX(), at.getZ(),
                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState()) + 1);
    }

    private static int blocks(BlockPos from, BlockPos to) { return (int) Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()); }

    private static String xyz(BlockPos at) { return at.getX() + " " + at.getY() + " " + at.getZ(); }

    private static Component coords(BlockPos at) {
        return button(Component.translatable("chat.coordinates", at.getX(), at.getY(), at.getZ()), net.minecraft.ChatFormatting.GREEN,
                net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + xyz(at), "chat.coordinates.tooltip");
    }

    private static Component copy(BlockPos at) {
        return button(Component.translatable("commands.busybusiness.locate.copy"), net.minecraft.ChatFormatting.AQUA,
                net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD, xyz(at), "chat.copy.click");
    }

    private static Component button(Component text, net.minecraft.ChatFormatting colour,
                                    net.minecraft.network.chat.ClickEvent.Action action, String value, String tip) {
        return net.minecraft.network.chat.ComponentUtils.wrapInSquareBrackets(text).withStyle(s -> s.withColor(colour)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(action, value))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                        net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.translatable(tip))));
    }

    /** Small letters and no accents, so that a name is found however it is typed. */
    private static String plain(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT).trim();
    }

    /** The nearest village empties now, in a column (to test it: DESIGN.md 6, "Entre aldeas"). */
    private static int exodus(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty() || village.get().life == null) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        int left = io.github.marcbalastegui.busybusiness.world.Regions.exodus(source.getLevel(), village.get(), "HUNGER");
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.exodus.done", left), true);
        return left;
    }

    /** Who lives in the nearest village and the stores they keep; it wakes it if nobody had yet. */
    private static int neighbours(CommandSourceStack source) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var v = village.get();
        io.github.marcbalastegui.busybusiness.world.Neighbours.start(source.getLevel(), v);
        for (var p : v.life.people()) {
            source.sendSuccess(() -> io.github.marcbalastegui.busybusiness.world.Neighbours.describe(source.getLevel(), v, p), false);
        }
        for (var s : v.life.stores().all()) {
            source.sendSuccess(() -> io.github.marcbalastegui.busybusiness.world.Neighbours.describe(v, s), false);
        }
        return v.life.people().size();
    }

    /** The producer of this type in the nearest village breaks down now, or is mended if it was broken. */
    private static int breakdown(CommandSourceStack source, String type) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        var company = village.flatMap(v -> v.producers.ofType(type));
        if (company.isEmpty()) {
            source.sendFailure(Component.translatable(village.isEmpty() ? "commands.busybusiness.village.none" : "commands.busybusiness.breakdown.no"));
            return 0;
        }
        var producers = village.get().producers;
        boolean broken = producers.breakDown(company.get(), !producers.inBreakdown(company.get()));
        io.github.marcbalastegui.busybusiness.world.ShopWorld.get(source.getLevel()).setDirty();
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.breakdown." + (broken ? "yes" : "over"),
                io.github.marcbalastegui.busybusiness.world.ProducerBuildings.name(company.get())), false);
        return 1;
    }

    /** Founds a producer now in the nearest village with a company, however small it is. */
    private static int found(CommandSourceStack source, String type) {
        var village = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (village.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        var place = BusyBusiness.CATALOG.producerType(type).isEmpty() ? java.util.Optional.<io.github.marcbalastegui.busybusiness.world.ProducerBuildings.Place>empty()
                : io.github.marcbalastegui.busybusiness.world.ProducerBuildings.foundNow(source.getLevel(), village.get(), type);
        if (place.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.found.no"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.found.yes",
                place.get().origin().toShortString()), true);
        return 1;
    }

    /** Lives one day now in every village with a shop, as if the owners had minded their counters all day. */
    private static int day(CommandSourceStack source) {
        int n = ShopService.liveOneDayEverywhere(source.getLevel());
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.day", n), true);
        return n;
    }

    /** Shows the village nearest to whoever runs the command: its people, their purses, the lonja, the shops. */
    private static int village(CommandSourceStack source) {
        var found = ShopService.villageNear(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (found.isEmpty()) {
            source.sendFailure(Component.translatable("commands.busybusiness.village.none"));
            return 0;
        }
        Village v = found.get().village;
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.village.header",
                found.get().bell.toShortString(), v.day()), false);
        long avg = Math.round(v.villagers().stream().mapToLong(Villager::purse).average().orElse(0));
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.village.people", v.villagers().size(),
                Money.format(avg), Money.format(v.treasury())), false);
        var life = found.get().life;
        if (life != null && life.beds() != Integer.MAX_VALUE) {
            source.sendSuccess(() -> Component.translatable(life.freeBed() ? "commands.busybusiness.village.beds"
                    : "commands.busybusiness.village.no_beds", life.beds(), life.sleepers(), life.children()), false);
        }
        // The trades as Minecraft has them, of the villagers loaded right now.
        Map<String, Long> trades = new TreeMap<>(ShopService.villagersInView(source.getLevel(), found.get().bell)
                .values().stream().collect(Collectors.groupingBy(t -> t, Collectors.counting())));
        trades.forEach((trade, count) -> source.sendSuccess(() -> BusyBusiness.CATALOG.profession(trade).isPresent()
                ? Component.translatable("commands.busybusiness.village.trade", trade, count)
                : Component.translatable("commands.busybusiness.village.trade_unknown", trade, count), false));
        for (var c : found.get().producers.companies()) {
            source.sendSuccess(() -> Component.translatable("commands.busybusiness.village.producer",
                    io.github.marcbalastegui.busybusiness.world.ProducerBuildings.name(c),
                    found.get().producers.workers(c).size()), false);
        }
        for (Good g : BusyBusiness.CATALOG.goods()) {
            source.sendSuccess(() -> Component.translatable("commands.busybusiness.village.lonja",
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse(g.id())).getDescription(),
                    Money.format(v.lonja().price(g.id()))), false);
        }
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.village.shops", v.shops().size()), false);
        return 1;
    }

    private static int simulate(CommandSourceStack source) {
        Catalog catalog = DefaultCatalog.create();
        Tuning tuning = Tuning.defaults();
        source.sendSuccess(() -> Component.translatable("commands.busybusiness.simulate.header"), false);
        int count = 0;
        for (Scenario scenario : Simulator.standardScenarios()) {
            Scenario.Result r = scenario.run(catalog, tuning);
            source.sendSuccess(() -> Component.translatable("commands.busybusiness.simulate.line",
                    r.name(), r.totalSold(), Money.format(r.profit()), Money.format(r.last().averagePurse())), false);
            count++;
        }
        return count;
    }
}
