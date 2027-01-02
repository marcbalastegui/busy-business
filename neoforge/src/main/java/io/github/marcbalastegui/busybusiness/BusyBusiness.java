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
    /** The goods and trades of the economy, and its figures (provisional; JSON/datapack later). */
    public static final io.github.marcbalastegui.busybusiness.core.econ.Catalog CATALOG = DefaultCatalog.create();
    public static final io.github.marcbalastegui.busybusiness.core.econ.Tuning TUNING =
            io.github.marcbalastegui.busybusiness.core.econ.Tuning.defaults();
    /** The figures of crime and punishment (DESIGN.md 6, "Delitos"). */
    public static final io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning CRIME =
            io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning.defaults();

    public BusyBusiness(IEventBus modEventBus, ModContainer modContainer) {
        // Game events (commands, ticks, players) go through NeoForge.EVENT_BUS.
        NeoForge.EVENT_BUS.addListener(DebugCommands::register);
        if (System.getProperty("busybusiness.tests") != null) NeoForge.EVENT_BUS.addListener(ShopGameTests::choose);
        // Development only: screenshots of the office screens (run "guiPreview").
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
                && io.github.marcbalastegui.busybusiness.client.GuiPreview.enabled()) {
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.GuiPreview::onTick);
        }
        ModContent.register(modEventBus);
        // Each villager speaks in their own voice (DESIGN.md 6, "VIDA").
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Ambience::onSound);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::screens);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::renderers);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::layers);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::addLayers);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.MagnifierView::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.GuidingStar::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.StormSky::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CarriedLight::onTick);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::skies);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.StormSky::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.StormSky::fog);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.StormSky::colour);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::angles);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::walk);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::eyes);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::asleep);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::asleepOver);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Drunkenness::tick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Visions::tick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.GestureSounds::tick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Choir::tick);
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> io.github.marcbalastegui.busybusiness.client.ElderLayer.forget());
            if (System.getProperty("busybusiness.scene") != null) NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ScenePreview::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ArmView::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CardsView::onClick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CardsView::onChat);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CardsView::onScroll);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CardsView::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.GestureModel::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CardsView::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.DartsTurn::onClick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.DartsTurn::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Eyelids::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Eyelids::render);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Eyelids::renderOver);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Eyelids::walk);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Eyelids::onClick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ArmView::onHand);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ArmView::onPlayer);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ArmView::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.ChildInBed::onRender);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Melting::world);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Melting::trails);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Melting::angles);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Melting::fov);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Neighbours::beforeCow);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Neighbours::afterCow);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::tick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::angles);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::fov);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::walk);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::eyes);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Euphoria::onSound);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::tick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::aim);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::hand);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::turn);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::onSound);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::fov);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.SteadyHand::eyes);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::effects);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Echo::onSource);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.Echo::onStream);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.Echo::onLoad);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.MagnifierKey::register);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.BackpackKey::register);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::models);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::colours);
            modEventBus.addListener(io.github.marcbalastegui.busybusiness.client.ClientSetup::props);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.BackpackKey::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.MagnifierKey::onTick);
            NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.client.CrimeMark::onBreakSpeed);
        }
        modEventBus.addListener(io.github.marcbalastegui.busybusiness.network.Network::register);
        // Drunk, jumping and running end on the ground (DESIGN.md 6, paso 8).
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Tumbles::onJump);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Tumbles::onLeave);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.ShopService::onLevelTick);
        // The village office goes into the villages before any world is generated (DESIGN.md 4.11).
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.OfficeBuilding::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Kiosk::onVillagerTrades);
        // The analyst's magnifier shows what is hidden (DESIGN.md 5).
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Magnifier::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Magnifier::onUseBlock);
        // Before the offices open: crouching, the magnifier marks the clerk or the banker too.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Analyst::onEntityInteract);
        // Holding a boundary stone shows the land it marks, green or red (DESIGN.md 4.7).
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.StoneMarks::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.AgencyService::onEntityInteract);
        // Using a keeper at work opens their store (DESIGN.md 6).
        // Before the keepers, the clerk and the mayor: crouched, a player asks for errands and the letter.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Reputation::onEntityInteract);
        // The tribe barters, and nothing else.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Tribe::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Tribe::onFall);
        // Their greasy pole.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Poles::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Poles::onMount);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Poles::onLogout);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> io.github.marcbalastegui.busybusiness.world.Poles.clear());
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Neighbours::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Neighbours::onDeath);
        // The village's chronicle: the town hall's lectern gives it and it writes itself afresh when opened.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Town::onRightClickItem);
        // Market day: the sellers from outside at the free stalls (DESIGN.md 6).
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Vendors::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Vendors::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Hikers::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Hikers::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Estates::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Estates::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Pillagers::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Pillagers::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Guardians::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Guardians::onGolemJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Firefighters::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Firefighters::onHurt);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Firefighters::onTarget);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Refuge::onTarget);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Assaults::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.CreepyMan::onHurt);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Muleteers::onHurt);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Fisheries::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.CreepyMan::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.CreepyMan::onTarget);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Temple::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Drinks::onExpired);
        // The dealer and what he sells. Before the keys and the trades: what is in hand comes first.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Dealer::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Dealer::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Contraband::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Contraband::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Contraband::onUseItem);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Contraband::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Contraband::onExpired);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Contraband::onShoot);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Tavern::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Tavern::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Temple::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Guardians::onEntityInteract);
        // Crime and punishment (DESIGN.md 6, "Delitos"): before the others, so that paying the mayor or catching a
        // thief comes first.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Elections::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Elections::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Elections::onLogout);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Crimes::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Crimes::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onBreak);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Keys::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Keys::onUseDoor);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Keys::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onCloseContainer);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onHurt);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onDeath);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onLogin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Custody::onMount);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Crimes::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Town::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Town::onBreak);
        // The dice and the darts of the tavern.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.TavernGames::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Rites::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Travellers::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Travellers::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.CardGame::onLogout);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.TavernGames::onAttack);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Brawl::onAttack);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Brawl::onHurt);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.TavernGames::onLeftClick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> io.github.marcbalastegui.busybusiness.world.TavernGames.clear());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> io.github.marcbalastegui.busybusiness.world.Tribe.clear());
        // The great feasts, the horse race and the traditions.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Traditions::onReload);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.TownPlan::onReload);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.TownStructure::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.TownStructure::onServerStopped);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.FarVillages::onServerStopped);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Feasts::onSleep);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Feasts::onSpawn);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Feasts::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.HorseRace::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.HorseRace::onEntityInteract);
        // The auction of the rich village: its stalls, and the hand up.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Auctions::onUseBlock);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Auctions::onLeftClick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Auctions::onAttack);
        // The vagrant, the nomad, the gibberish man and the creepy man; their mats; the errands.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Oddfolk::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Farrier::onEntityJoin);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> io.github.marcbalastegui.busybusiness.world.Farrier.clear());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> io.github.marcbalastegui.busybusiness.world.Caravans.clear());
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Caravans::onLeave);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, io.github.marcbalastegui.busybusiness.world.Oddfolk::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Gibberish::onUseBlock);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Gibberish::onWakeUp);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.block.MatBlock::onSetSpawn);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.block.MatBlock::onPlayerTick);
        // The benches round the fire: their unseen seats.
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Town::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Carters::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Carters::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Lives::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Bedtime::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Infirmary::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(io.github.marcbalastegui.busybusiness.world.Infirmary::onDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, io.github.marcbalastegui.busybusiness.world.Infirmary::onEntityInteract);
        // Touch the core once at startup: if the core jar were missing, this fails loudly here.
        LOGGER.info("Busy Business loaded (core: {} goods, {} professions)",
                CATALOG.goods().size(), CATALOG.professions().size());
    }
}
