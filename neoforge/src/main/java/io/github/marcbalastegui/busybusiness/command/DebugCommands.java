package io.github.marcbalastegui.busybusiness.command;

import com.mojang.brigadier.CommandDispatcher;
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

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal(BusyBusiness.MOD_ID)
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("simulate").executes(ctx -> simulate(ctx.getSource())))
                .then(Commands.literal("day").executes(ctx -> day(ctx.getSource())))
                .then(Commands.literal("village").executes(ctx -> village(ctx.getSource()))));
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
