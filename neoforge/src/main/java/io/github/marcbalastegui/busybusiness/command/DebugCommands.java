package io.github.marcbalastegui.busybusiness.command;

import com.mojang.brigadier.CommandDispatcher;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.Scenario;
import io.github.marcbalastegui.busybusiness.core.sim.Simulator;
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
                .then(Commands.literal("simulate").executes(ctx -> simulate(ctx.getSource()))));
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
