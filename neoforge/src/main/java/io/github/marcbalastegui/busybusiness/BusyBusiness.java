package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.command.DebugCommands;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * Entry point of the mod. NeoForge creates this class once when the game starts.
 * This layer stays thin: it only translates Minecraft into core objects and back.
 */
@Mod(BusyBusiness.MOD_ID)
public final class BusyBusiness {
    public static final String MOD_ID = "busybusiness";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BusyBusiness(IEventBus modEventBus, ModContainer modContainer) {
        // Game events (commands, ticks, players) go through NeoForge.EVENT_BUS.
        NeoForge.EVENT_BUS.addListener(DebugCommands::register);
        // Touch the core once at startup: if the core jar were missing, this fails loudly here.
        var catalog = DefaultCatalog.create();
        LOGGER.info("Busy Business loaded (core: {} goods, {} professions)",
                catalog.goods().size(), catalog.professions().size());
    }
}
