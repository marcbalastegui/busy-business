package io.github.marcbalastegui.busybusiness;

import com.google.common.collect.ImmutableSet;
import io.github.marcbalastegui.busybusiness.block.BoundaryStoneBlock;
import io.github.marcbalastegui.busybusiness.block.StationBlock;
import io.github.marcbalastegui.busybusiness.block.WorkDeskBlock;
import io.github.marcbalastegui.busybusiness.item.BankbookItem;
import io.github.marcbalastegui.busybusiness.item.PaperItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import io.github.marcbalastegui.busybusiness.block.ShopPartBlock;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlock;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's blocks, their items and the storeroom's block entity (DESIGN.md 4.4). */
public final class ModContent {
    private ModContent() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BusyBusiness.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BusyBusiness.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BusyBusiness.MOD_ID);
    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, BusyBusiness.MOD_ID);
    /** The darts of the tavern ({@code world/TavernGames}): an arrow's size and sight. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<io.github.marcbalastegui.busybusiness.world.DartEntity>> DART =
            ENTITIES.register("dart", () -> net.minecraft.world.entity.EntityType.Builder
                    .<io.github.marcbalastegui.busybusiness.world.DartEntity>of(
                            io.github.marcbalastegui.busybusiness.world.DartEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).eyeHeight(0.13f).clientTrackingRange(4).updateInterval(20).noSave().noSummon().build("dart"));
    /** The lumps of sand of its worst storms. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<io.github.marcbalastegui.busybusiness.world.SandGust>> SAND_GUST =
            ENTITIES.register("sand_gust", () -> net.minecraft.world.entity.EntityType.Builder
                    .<io.github.marcbalastegui.busybusiness.world.SandGust>of(io.github.marcbalastegui.busybusiness.world.SandGust::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(4).updateInterval(20).noSave().noSummon().fireImmune().build("sand_gust"));
    /** The whirlwinds of the desert ({@code world/Sandstorms}). */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<io.github.marcbalastegui.busybusiness.world.Whirlwind>> WHIRLWIND =
            ENTITIES.register("whirlwind", () -> net.minecraft.world.entity.EntityType.Builder
                    .<io.github.marcbalastegui.busybusiness.world.Whirlwind>of(
                            io.github.marcbalastegui.busybusiness.world.Whirlwind::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(4f, 13f).clientTrackingRange(6).updateInterval(2).noSave().noSummon().fireImmune().build("whirlwind"));
    /** What whoever climbs the greasy pole of the tribe holds on to ({@code world/Poles}). */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<io.github.marcbalastegui.busybusiness.world.PoleGrip>> POLE_GRIP =
            ENTITIES.register("pole_grip", () -> net.minecraft.world.entity.EntityType.Builder
                    .<io.github.marcbalastegui.busybusiness.world.PoleGrip>of(
                            io.github.marcbalastegui.busybusiness.world.PoleGrip::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.1f, 0.1f).clientTrackingRange(6).updateInterval(1).noSave().noSummon().build("pole_grip"));
    public static final DeferredRegister<PoiType> POI_TYPES =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, BusyBusiness.MOD_ID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, BusyBusiness.MOD_ID);
    /** The storeroom's own menu, so it gets its own screen (docs/GUI_TIENDA_Y_PAPELES.md). */
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>,
            net.minecraft.world.inventory.MenuType<io.github.marcbalastegui.busybusiness.block.StoreroomMenu>> STOREROOM_MENU =
            MENUS.register("storeroom", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    io.github.marcbalastegui.busybusiness.block.StoreroomMenu::client));
    /** The lined sash's pockets (DESIGN.md 6, "Delitos"). */
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>,
            net.minecraft.world.inventory.MenuType<io.github.marcbalastegui.busybusiness.item.LinedSashItem.Menu>> SASH_MENU =
            MENUS.register("lined_sash", () -> new net.minecraft.world.inventory.MenuType<>(
                    io.github.marcbalastegui.busybusiness.item.LinedSashItem.Menu::client,
                    net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, BusyBusiness.MOD_ID);

    /** What the village sounds like (world/Ambience): which recordings, in assets/busybusiness/sounds.json. */
    private static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, BusyBusiness.MOD_ID);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>
            MURMUR = sound("village.murmur", 20), CHILDREN = sound("village.children", 24), LAUGH = sound("villager.laugh", 20),
            MUGS = sound("tavern.mugs", 16), HOUR_BELL = sound("village.hour_bell", 112),
            HAMMER_IRON = sound("villager.hammer_iron", 24), HAMMER_STONE = sound("villager.hammer_stone", 20),
            BROOM = sound("villager.broom", 12), CHOIR = sound("temple.choir", 32),
            CALL = sound("villager.call", 40), ANSWER = sound("villager.answer", 40),
            WHISTLE = sound("villager.whistle", 40), MILL = sound("works.mill", 24), FORGING = sound("works.forge", 24),
            FLOOD_RUNS = sound("storm.flood", 16), SAND_BLOWS = sound("storm.sand", 16),
            GUST_FLIES = sound("storm.gust_flies", 24), GUST_HITS = sound("storm.gust_hits", 24), MORTAR = sound("villager.mortar", 16);

    /** @param range how far it is heard, in blocks: the same as attenuation_distance in sounds.json */
    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> sound(String name, float range) {
        return SOUNDS.register(name, id -> net.minecraft.sounds.SoundEvent.createFixedRangeEvent(id, range));
    }

    public static final DeferredBlock<ShopPartBlock> COUNTER = BLOCKS.register("counter",
            () -> new ShopPartBlock(ShopPartBlock.Part.COUNTER, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    /** The water of a flood. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.FloodBlock> FLOOD = BLOCKS.register("flood",
            () -> new io.github.marcbalastegui.busybusiness.block.FloodBlock(BlockBehaviour.Properties.of().replaceable().noCollission().noOcclusion()
                    .instabreak().noLootTable().randomTicks().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
    /** The sand of a storm in the desert, and what the windkeepers put up against it (Marc, 27 Dec); nobody can carry them. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.DriftBlock> DRIFT = BLOCKS.register("drift",
            () -> new io.github.marcbalastegui.busybusiness.block.DriftBlock(BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.SAND).replaceable().noCollission().noOcclusion()
                    .strength(0.2f).sound(net.minecraft.world.level.block.SoundType.SAND).noLootTable().randomTicks().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.ScreenBlock> WINDBREAK = BLOCKS.register("windbreak", () -> screen(false));
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.ScreenBlock> WIND_STAKE = BLOCKS.register("wind_stake", () -> screen(true));

    private static io.github.marcbalastegui.busybusiness.block.ScreenBlock screen(boolean stake) {
        var p = BlockBehaviour.Properties.of().noOcclusion().strength(0.4f).sound(stake ? net.minecraft.world.level.block.SoundType.WOOD : net.minecraft.world.level.block.SoundType.WOOL)
                .noLootTable().randomTicks().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
        return new io.github.marcbalastegui.busybusiness.block.ScreenBlock(stake, stake ? p.noCollission() : p);
    }

    /** A barrel of the shops and the tavern, only for show: nobody's work block. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.CaskBlock> CASK = BLOCKS.register("cask",
            () -> new io.github.marcbalastegui.busybusiness.block.CaskBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL)));
    /** The cloths over the stalls and the terraces of the desert: thin, and they hang from nothing that can be seen. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.AwningBlock> AWNING = BLOCKS.register("awning",
            () -> new io.github.marcbalastegui.busybusiness.block.AwningBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.WHITE_CARPET).noLootTable()));
    public static final DeferredBlock<StoreroomBlock> STOREROOM = BLOCKS.register("storeroom",
            () -> new StoreroomBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL)));
    public static final DeferredBlock<ShopPartBlock> TILL = BLOCKS.register("till",
            () -> new ShopPartBlock(ShopPartBlock.Part.TILL, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredBlock<ShopPartBlock> PRICE_BOARD = BLOCKS.register("price_board",
            () -> new ShopPartBlock(ShopPartBlock.Part.BOARD, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));

    /** The agency clerk's workstation (DESIGN.md 3 and 4.11): a jobless villager takes it and becomes a clerk. */
    public static final DeferredBlock<WorkDeskBlock> AGENCY_DESK = BLOCKS.register("agency_desk",
            () -> new WorkDeskBlock("busybusiness.desk.talk", BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

    public static final DeferredHolder<PoiType, PoiType> AGENCY_DESK_POI = POI_TYPES.register("agency_desk",
            () -> new PoiType(ImmutableSet.copyOf(AGENCY_DESK.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> CLERK = PROFESSIONS.register("clerk",
            () -> new VillagerProfession("clerk", poi -> poi.is(AGENCY_DESK_POI.getKey()),
                    poi -> poi.is(AGENCY_DESK_POI.getKey()), ImmutableSet.of(), ImmutableSet.of(),
                    SoundEvents.VILLAGER_WORK_CARTOGRAPHER));

    /** The banker's workstation (DESIGN.md 4.5): a jobless villager takes it and becomes the village's banker. */
    public static final DeferredBlock<WorkDeskBlock> BANK_DESK = BLOCKS.register("bank_desk",
            () -> new WorkDeskBlock("busybusiness.bank_desk.talk", BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

    public static final DeferredHolder<PoiType, PoiType> BANK_DESK_POI = POI_TYPES.register("bank_desk",
            () -> new PoiType(ImmutableSet.copyOf(BANK_DESK.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> BANKER = PROFESSIONS.register("banker",
            () -> new VillagerProfession("banker", poi -> poi.is(BANK_DESK_POI.getKey()),
                    poi -> poi.is(BANK_DESK_POI.getKey()), ImmutableSet.of(), ImmutableSet.of(),
                    SoundEvents.VILLAGER_WORK_LIBRARIAN));

    /** The mayor's workstation (DESIGN.md 4.6): a jobless villager takes it and becomes the village's mayor. */
    public static final DeferredBlock<WorkDeskBlock> TOWN_HALL_DESK = BLOCKS.register("town_hall_desk",
            () -> new WorkDeskBlock("busybusiness.town_hall_desk.talk", BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS)));

    public static final DeferredHolder<PoiType, PoiType> TOWN_HALL_DESK_POI = POI_TYPES.register("town_hall_desk",
            () -> new PoiType(ImmutableSet.copyOf(TOWN_HALL_DESK.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> MAYOR = PROFESSIONS.register("mayor",
            () -> new VillagerProfession("mayor", poi -> poi.is(TOWN_HALL_DESK_POI.getKey()),
                    poi -> poi.is(TOWN_HALL_DESK_POI.getKey()), ImmutableSet.of(), ImmutableSet.of(),
                    SoundEvents.VILLAGER_WORK_CARTOGRAPHER));

    /** The kiosk's desk (DESIGN.md 5): the old peddler who has a bit of everything sells the magnifier there. */
    public static final DeferredBlock<WorkDeskBlock> KIOSK_DESK = BLOCKS.register("kiosk_desk",
            () -> new WorkDeskBlock("busybusiness.kiosk_desk.talk", BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)));

    public static final DeferredHolder<PoiType, PoiType> KIOSK_DESK_POI = POI_TYPES.register("kiosk_desk",
            () -> new PoiType(ImmutableSet.copyOf(KIOSK_DESK.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> PEDDLER =
            stationTrade("peddler", KIOSK_DESK_POI, SoundEvents.VILLAGER_WORK_CARTOGRAPHER);

    /**
     * The bundle on a stick of who leaves in the exodus column (DESIGN.md 6, "Entre aldeas"): holding it, a villager
     * wears the travel pack on their back. Not to be had by the player.
     */
    // ---------------------------------------------------------------- the tavern (DESIGN.md 6, paso 8)

    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, BusyBusiness.MOD_ID);

    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> DRUNK =
            MOB_EFFECTS.register("drunk", io.github.marcbalastegui.busybusiness.world.DrunkEffect::new);

    /** The hangover: slower, and tired at picking. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> HANGOVER =
            MOB_EFFECTS.register("hangover", () -> new net.minecraft.world.effect.MobEffect(
                    net.minecraft.world.effect.MobEffectCategory.HARMFUL, 0x7A8C5A) {}
                    .addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "hangover_slow"),
                            -0.15, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_BREAK_SPEED,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "hangover_tired"),
                            -0.3, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final DeferredItem<Item> WINE = ITEMS.register("wine",
            () -> new io.github.marcbalastegui.busybusiness.item.DrinkItem(new Item.Properties().stacksTo(16), true));
    public static final DeferredItem<Item> BEER = ITEMS.register("beer",
            () -> new io.github.marcbalastegui.busybusiness.item.DrinkItem(new Item.Properties().stacksTo(16), false));
    public static final DeferredItem<Item> CIDER = ITEMS.register("cider",
            () -> new io.github.marcbalastegui.busybusiness.item.DrinkItem(new Item.Properties().stacksTo(16), true));

    // ---------------------------------------------------------------- what the dealer sells (DESIGN.md 6, paso 8)

    /** Visions: the screen goes purple (and the gibberish man will make sense); seen by client/Trip. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> VISIONS =
            MOB_EFFECTS.register("visions", () -> new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.NEUTRAL, 0x8A4FC0) {});
    /** Paranoia, what visions leave behind: false marks of having been seen. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> PARANOIA =
            MOB_EFFECTS.register("paranoia", () -> new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.HARMFUL, 0x8C2A2A) {});
    /** Euphoria: faster, higher, in colours, and twice as hungry. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> EUPHORIA =
            MOB_EFFECTS.register("euphoria", io.github.marcbalastegui.busybusiness.world.EuphoriaEffect::new);
    /** A steady hand: the lockpick does not break and arrows go straight, all a little slower; seen by client/SteadyHand. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> STEADY_HAND =
            MOB_EFFECTS.register("steady_hand", () -> new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0xD8B070) {}
                    .addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "steady_slow"),
                            -0.1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** What a steady hand leaves behind: hands that shake. It has no icon: it is seen in the hands. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> TREMOR =
            MOB_EFFECTS.register("tremor", () -> new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.HARMFUL, 0x9AA39A) {});

    public static final DeferredItem<Item> HERB_SMOKE = ITEMS.register("herb_smoke",
            () -> new io.github.marcbalastegui.busybusiness.item.SubstanceItem(new Item.Properties().stacksTo(16), VISIONS,
                    20 * 120, net.minecraft.world.item.UseAnim.TOOT_HORN));
    public static final DeferredItem<Item> MUSHROOM_POWDER = ITEMS.register("mushroom_powder",
            () -> new io.github.marcbalastegui.busybusiness.item.SubstanceItem(new Item.Properties().stacksTo(16), EUPHORIA,
                    20 * 90, net.minecraft.world.item.UseAnim.EAT));
    public static final DeferredItem<Item> BITTER_ROOT = ITEMS.register("bitter_root",
            () -> new io.github.marcbalastegui.busybusiness.item.SubstanceItem(new Item.Properties().stacksTo(16), STEADY_HAND,
                    20 * 120, net.minecraft.world.item.UseAnim.EAT));
    public static final DeferredItem<Item> LOCKPICK =
            ITEMS.registerSimpleItem("lockpick", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> POISON =
            ITEMS.registerSimpleItem("poison", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> LOADED_DICE =
            ITEMS.registerSimpleItem("loaded_dice", new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> FAKE_PASS =
            ITEMS.registerSimpleItem("fake_pass", new Item.Properties().stacksTo(1));
    /** Signs a delivery in the name of somebody's store (Marc, 18 Dec). */
    public static final DeferredItem<Item> FAKE_SEAL =
            ITEMS.registerSimpleItem("fake_seal", new Item.Properties().stacksTo(16));
    /** Only to draw what two neighbours carry at a burial ({@code world/Rites}): nobody gets one. */
    public static final DeferredItem<Item> COFFIN =
            ITEMS.registerSimpleItem("coffin", new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> SLEEPING_POWDER =
            ITEMS.registerSimpleItem("sleeping_powder", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> FAKE_EMERALD =
            ITEMS.registerSimpleItem("fake_emerald", new Item.Properties().stacksTo(64));
    /** Worn on the chest: at night they see you at half the distance. */
    public static final DeferredItem<Item> THIEF_CLOAK = ITEMS.register("thief_cloak",
            () -> new io.github.marcbalastegui.busybusiness.item.ThiefCloakItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> TRAVEL_BUNDLE =
            ITEMS.registerSimpleItem("travel_bundle", new Item.Properties().stacksTo(1));
    /** The analyst's magnifier (DESIGN.md 5), from the kiosk. */
    public static final DeferredItem<Item> MAGNIFIER =
            ITEMS.registerSimpleItem("magnifier", new Item.Properties().stacksTo(1));
    /** The exclusive magnifier (DESIGN.md 5): sold at the kiosk only on market day; it also shows who keeps their word. */
    public static final DeferredItem<Item> EXCLUSIVE_MAGNIFIER =
            ITEMS.registerSimpleItem("exclusive_magnifier", new Item.Properties().stacksTo(1)
                    .rarity(net.minecraft.world.item.Rarity.RARE));

    // The producers' work blocks and trades (DESIGN.md 5). Their workers come with the buildings, with the trade for
    // good; a jobless villager takes a free one, as with any work block.

    public static final DeferredBlock<StationBlock> FARM_STATION = BLOCKS.register("farm_station",
            () -> new StationBlock("farm", BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredHolder<PoiType, PoiType> FARM_STATION_POI = stationPoi("farm_station", FARM_STATION);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> FARM_HAND =
            stationTrade("farm_hand", FARM_STATION_POI, SoundEvents.VILLAGER_WORK_FARMER);

    public static final DeferredBlock<StationBlock> BAKERY_STATION = BLOCKS.register("bakery_station",
            () -> new StationBlock("bakery", BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredHolder<PoiType, PoiType> BAKERY_STATION_POI = stationPoi("bakery_station", BAKERY_STATION);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> BAKER =
            stationTrade("baker", BAKERY_STATION_POI, SoundEvents.VILLAGER_WORK_BUTCHER);

    public static final DeferredBlock<StationBlock> QUARRY_STATION = BLOCKS.register("quarry_station",
            () -> new StationBlock("quarry", BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)));
    public static final DeferredHolder<PoiType, PoiType> QUARRY_STATION_POI = stationPoi("quarry_station", QUARRY_STATION);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> QUARRYMAN =
            stationTrade("quarryman", QUARRY_STATION_POI, SoundEvents.VILLAGER_WORK_MASON);

    public static final DeferredBlock<StationBlock> FORGE_STATION = BLOCKS.register("forge_station",
            () -> new StationBlock("forge", BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS)));
    public static final DeferredHolder<PoiType, PoiType> FORGE_STATION_POI = stationPoi("forge_station", FORGE_STATION);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> FOUNDRY_HAND =
            stationTrade("foundry_hand", FORGE_STATION_POI, SoundEvents.VILLAGER_WORK_TOOLSMITH);

    /**
     * The hospital (Marc, 27 Dec). Its people have no work block that anybody could take the trade from: the hospital
     * chooses them ({@code world/Infirmary}).
     */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> DOCTOR = healer("doctor", () -> SoundEvents.VILLAGER_WORK_LIBRARIAN);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> NURSE = healer("nurse", () -> SoundEvents.VILLAGER_WORK_SHEPHERD);
    public static final DeferredHolder<VillagerProfession, VillagerProfession> APOTHECARY = healer("apothecary", () -> MORTAR.get());

    private static DeferredHolder<VillagerProfession, VillagerProfession> healer(String name, java.util.function.Supplier<net.minecraft.sounds.SoundEvent> sound) {
        return PROFESSIONS.register(name, () -> new VillagerProfession(name, poi -> false, poi -> false, ImmutableSet.of(), ImmutableSet.of(), sound.get()));
    }

    public static final DeferredBlock<WorkDeskBlock> APOTHECARY_TABLE = BLOCKS.register("apothecary_table",
            () -> new WorkDeskBlock("busybusiness.apothecary_table.talk", BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)));

    private static DeferredHolder<PoiType, PoiType> stationPoi(String name, DeferredBlock<StationBlock> block) {
        return POI_TYPES.register(name,
                () -> new PoiType(ImmutableSet.copyOf(block.get().getStateDefinition().getPossibleStates()), 1, 1));
    }

    private static DeferredHolder<VillagerProfession, VillagerProfession> stationTrade(String name,
            DeferredHolder<PoiType, PoiType> station, net.minecraft.sounds.SoundEvent sound) {
        return PROFESSIONS.register(name, () -> new VillagerProfession(name, poi -> poi.is(station.getKey()),
                poi -> poi.is(station.getKey()), ImmutableSet.of(), ImmutableSet.of(), sound));
    }

    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType<?>>
            PIECES = DeferredRegister.create(Registries.STRUCTURE_POOL_ELEMENT, BusyBusiness.MOD_ID);
    /** A village building dug into the ground (the quarry). */
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType<?>,
            net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType<
                    io.github.marcbalastegui.busybusiness.world.SunkPoolElement>> SUNK_PIECE = PIECES.register("sunk",
            () -> () -> io.github.marcbalastegui.busybusiness.world.SunkPoolElement.CODEC);

    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, BusyBusiness.MOD_ID);
    /** The villages laid out in blocks (DESIGN.md 6, "Aldeas propias"), and what they are made of. */
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.StructureType<?>,
            net.minecraft.world.level.levelgen.structure.StructureType<io.github.marcbalastegui.busybusiness.world.TownStructure>>
            TOWN_STRUCTURE = STRUCTURES.register("town", () -> () -> io.github.marcbalastegui.busybusiness.world.TownStructure.CODEC);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> TOWN_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, BusyBusiness.MOD_ID);
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType,
            net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> TOWN_GROUND = TOWN_PIECES.register(
            "town_ground", () -> io.github.marcbalastegui.busybusiness.world.TownPieces.Ground::new);
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType,
            net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> TOWN_BLOCK = TOWN_PIECES.register(
            "town_block", () -> io.github.marcbalastegui.busybusiness.world.TownPieces.Block::new);

    /** A boundary stone, one at each corner of the land to buy (DESIGN.md 4.7). */
    public static final DeferredBlock<BoundaryStoneBlock> BOUNDARY_STONE = BLOCKS.register("boundary_stone",
            () -> new BoundaryStoneBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

    /** The table of a neighbour's stall in the market (DESIGN.md 6). */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.StallTableBlock> STALL_TABLE =
            BLOCKS.register("stall_table", () -> new io.github.marcbalastegui.busybusiness.block.StallTableBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)));

    /** A keeper's parcel for a neighbour, an errand (DESIGN.md 6). */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.ParcelItem> PARCEL =
            ITEMS.register("parcel", () -> new io.github.marcbalastegui.busybusiness.item.ParcelItem(
                    new Item.Properties().stacksTo(1)));
    /** The letter of a neighbour (DESIGN.md 6). */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.NeighbourLetterItem> NEIGHBOUR_LETTER =
            ITEMS.register("neighbour_letter", () -> new io.github.marcbalastegui.busybusiness.item.NeighbourLetterItem(
                    new Item.Properties().stacksTo(1)));

    /** The bankbook: given when the account is opened (DESIGN.md 4.5). */
    public static final DeferredItem<BankbookItem> BANKBOOK = ITEMS.register("bankbook",
            () -> new BankbookItem(new Item.Properties().stacksTo(1)));
    /** The letter of introduction the clerk gives, for the bank (DESIGN.md 3). */
    /** The player's copy of a supply contract (DESIGN.md 4.8): only a record, the contract is kept on the server. */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.ReadablePaperItem> SUPPLY_CONTRACT =
            ITEMS.register("supply_contract", () -> new io.github.marcbalastegui.busybusiness.item.ReadablePaperItem(
                    io.github.marcbalastegui.busybusiness.item.ReadablePaperItem.Kind.CONTRACT,
                    new Item.Properties().stacksTo(1)));

    /** The company's cash book (DESIGN.md 4.9): the counter hands it to the owner. */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.CashBookItem> CASH_BOOK =
            ITEMS.register("cash_book", () -> new io.github.marcbalastegui.busybusiness.item.CashBookItem(
                    new Item.Properties().stacksTo(1)));

    /** The guide book (DESIGN.md 5): the clerk gives it for free on registering, and again if it is lost. */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.GuideBookItem> GUIDE_BOOK =
            ITEMS.register("guide_book", () -> new io.github.marcbalastegui.busybusiness.item.GuideBookItem(
                    new Item.Properties().stacksTo(1)));

    /** A licence for one sector (DESIGN.md 4.5): the agency hands it over; what it is worth is kept on the server. */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.ReadablePaperItem> LICENCE =
            ITEMS.register("licence", () -> new io.github.marcbalastegui.busybusiness.item.ReadablePaperItem(
                    io.github.marcbalastegui.busybusiness.item.ReadablePaperItem.Kind.LICENCE,
                    new Item.Properties().stacksTo(1)));

    /**
     * The bars of the village cells (DESIGN.md 6, "Delitos"): like iron bars, but much harder to break (Marc: so
     * that escaping is not easy).
     */
    public static final DeferredBlock<net.minecraft.world.level.block.IronBarsBlock> REINFORCED_BARS =
            BLOCKS.register("reinforced_bars", () -> new net.minecraft.world.level.block.IronBarsBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).strength(40f, 1200f)));

    /** The door of the cells (Marc, 18 Dec): only a golem opens it, and it is as hard as the bars. */
    public static final DeferredBlock<net.minecraft.world.level.block.DoorBlock> CELL_DOOR =
            BLOCKS.register("cell_door", () -> new net.minecraft.world.level.block.DoorBlock(
                    net.minecraft.world.level.block.state.properties.BlockSetType.IRON,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_DOOR).strength(40f, 1200f).noLootTable()));

    /** The wood of the creepy man's house (DESIGN.md 6, paso 8): nobody gets in by breaking it quickly. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> REINFORCED_PLANKS =
            BLOCKS.register("reinforced_planks", () -> new net.minecraft.world.level.block.Block(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS).strength(25f, 1200f)));
    public static final DeferredBlock<net.minecraft.world.level.block.DoorBlock> REINFORCED_DOOR =
            BLOCKS.register("reinforced_door", () -> new net.minecraft.world.level.block.DoorBlock(
                    net.minecraft.world.level.block.state.properties.BlockSetType.DARK_OAK,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_DOOR).strength(25f, 1200f)));
    /** A vagrant's straw bed, and a nomad's roll: beds one lies down on, but no home for anybody. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.MatBlock> STRAW_BED =
            BLOCKS.register("straw_bed", () -> new io.github.marcbalastegui.busybusiness.block.MatBlock(4,
                    BlockBehaviour.Properties.of().strength(0.2f).sound(net.minecraft.world.level.block.SoundType.GRASS).noOcclusion()));
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.MatBlock> BEDROLL =
            BLOCKS.register("bedroll", () -> new io.github.marcbalastegui.busybusiness.block.MatBlock(2,
                    BlockBehaviour.Properties.of().strength(0.2f).sound(net.minecraft.world.level.block.SoundType.WOOL).noOcclusion()));
    /** The hospital's: nobody's home either, or its ten beds would call for ten new neighbours. */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.MatBlock> HOSPITAL_BED =
            BLOCKS.register("hospital_bed", () -> new io.github.marcbalastegui.busybusiness.block.MatBlock(9,
                    BlockBehaviour.Properties.of().strength(0.2f).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<net.minecraft.world.item.BedItem> HOSPITAL_BED_ITEM = ITEMS.register("hospital_bed",
            () -> new net.minecraft.world.item.BedItem(HOSPITAL_BED.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<net.minecraft.world.item.BedItem> STRAW_BED_ITEM = ITEMS.register("straw_bed",
            () -> new net.minecraft.world.item.BedItem(STRAW_BED.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<net.minecraft.world.item.BedItem> BEDROLL_ITEM = ITEMS.register("bedroll",
            () -> new net.minecraft.world.item.BedItem(BEDROLL.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<net.minecraft.world.item.DoubleHighBlockItem> REINFORCED_DOOR_ITEM =
            ITEMS.register("reinforced_door", () -> new net.minecraft.world.item.DoubleHighBlockItem(REINFORCED_DOOR.get(),
                    new Item.Properties()));
    public static final DeferredItem<net.minecraft.world.item.DoubleHighBlockItem> CELL_DOOR_ITEM =
            ITEMS.register("cell_door", () -> new net.minecraft.world.item.DoubleHighBlockItem(CELL_DOOR.get(),
                    new Item.Properties()));

    /** The election board by the town hall (DESIGN.md 6, "Elecciones y leyes"). */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.ElectionBoardBlock> ELECTION_BOARD =
            BLOCKS.register("election_board", () -> new io.github.marcbalastegui.busybusiness.block.ElectionBoardBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS).noOcclusion()
                            .explosionResistance(1200f))); // a creeper at night took it away (Marc's test, 17 Dec)

    /** The evidence chest of the town hall (DESIGN.md 6, "Delitos"). */
    public static final DeferredBlock<io.github.marcbalastegui.busybusiness.block.EvidenceChestBlock> EVIDENCE_CHEST =
            BLOCKS.register("evidence_chest", () -> new io.github.marcbalastegui.busybusiness.block.EvidenceChestBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS).strength(5f, 1200f)));

    /** The key of a villager's house (DESIGN.md 6, "Delitos"): given by who thinks very well of the player, or stolen. */
    public static final DeferredItem<Item> HOUSE_KEY =
            ITEMS.registerSimpleItem("house_key", new Item.Properties().stacksTo(1));
    /** The lined sash (DESIGN.md 6, "Delitos"): what is in its pockets is never taken in the cells. */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.LinedSashItem> LINED_SASH =
            ITEMS.register("lined_sash", () -> new io.github.marcbalastegui.busybusiness.item.LinedSashItem(
                    new Item.Properties().stacksTo(1)));

    /** Waxed cloth and wood: the neighbours buy one when a storm is coming. */
    public static final DeferredItem<Item> UMBRELLA = ITEMS.register("umbrella", () -> new Item(new Item.Properties().stacksTo(16)));

    public static final DeferredItem<Item> SCARF = ITEMS.register("scarf", () -> new Item(new Item.Properties().stacksTo(16)));

    /** What the apothecary makes, and what they make it of. */
    public static final DeferredItem<Item> BANDAGE = remedy("bandage", io.github.marcbalastegui.busybusiness.item.RemedyItem.Kind.BANDAGE, 64);
    public static final DeferredItem<Item> SYRUP = remedy("syrup", io.github.marcbalastegui.busybusiness.item.RemedyItem.Kind.SYRUP, 16);
    public static final DeferredItem<Item> OINTMENT = remedy("ointment", io.github.marcbalastegui.busybusiness.item.RemedyItem.Kind.OINTMENT, 16);
    /** From the fisheries of the coast (Marc, 31 Dec). Until it has its own drawing it wears that of the game's cooked cod. */
    public static final DeferredItem<Item> SALT_COD = ITEMS.register("salt_cod", () -> new Item(new Item.Properties().food(
            new net.minecraft.world.food.FoodProperties.Builder().nutrition(4).saturationModifier(0.5f).build())));
    public static final DeferredItem<Item> HERBS = ITEMS.registerSimpleItem("herbs");

    private static DeferredItem<Item> remedy(String name, io.github.marcbalastegui.busybusiness.item.RemedyItem.Kind kind, int stack) {
        return ITEMS.register(name, () -> new io.github.marcbalastegui.busybusiness.item.RemedyItem(kind, new Item.Properties().stacksTo(stack)));
    }

    /** The nomad's backpack (DESIGN.md 6, paso 8). */
    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.BackpackItem> BACKPACK =
            ITEMS.register("backpack", () -> new io.github.marcbalastegui.busybusiness.item.BackpackItem(
                    new Item.Properties().stacksTo(1)));

    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.ReadablePaperItem> INTRODUCTION_LETTER =
            ITEMS.register("introduction_letter", () -> new io.github.marcbalastegui.busybusiness.item.ReadablePaperItem(
                    io.github.marcbalastegui.busybusiness.item.ReadablePaperItem.Kind.LETTER,
                    new Item.Properties().stacksTo(1)));

    static {
        ITEMS.registerSimpleBlockItem(AGENCY_DESK);
        ITEMS.registerSimpleBlockItem(BANK_DESK);
        ITEMS.registerSimpleBlockItem(TOWN_HALL_DESK);
        ITEMS.registerSimpleBlockItem(KIOSK_DESK);
        ITEMS.registerSimpleBlockItem(APOTHECARY_TABLE);
        ITEMS.registerSimpleBlockItem(FARM_STATION);
        ITEMS.registerSimpleBlockItem(BAKERY_STATION);
        ITEMS.registerSimpleBlockItem(QUARRY_STATION);
        ITEMS.registerSimpleBlockItem(FORGE_STATION);
        ITEMS.registerSimpleBlockItem(BOUNDARY_STONE);
        ITEMS.registerSimpleBlockItem(COUNTER);
        ITEMS.registerSimpleBlockItem(STOREROOM);
        ITEMS.registerSimpleBlockItem(TILL);
        ITEMS.registerSimpleBlockItem(PRICE_BOARD);
        ITEMS.registerSimpleBlockItem(STALL_TABLE);
        ITEMS.registerSimpleBlockItem(REINFORCED_BARS);
        ITEMS.registerSimpleBlockItem(REINFORCED_PLANKS);
        ITEMS.registerSimpleBlockItem(EVIDENCE_CHEST);
        ITEMS.registerSimpleBlockItem(ELECTION_BOARD);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StoreroomBlockEntity>> STOREROOM_ENTITY =
            BLOCK_ENTITIES.register("storeroom",
                    () -> BlockEntityType.Builder.of(StoreroomBlockEntity::new, STOREROOM.get()).build(null));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ENTITIES.register(modBus);
        POI_TYPES.register(modBus);
        PROFESSIONS.register(modBus);
        MENUS.register(modBus);
        PIECES.register(modBus);
        STRUCTURES.register(modBus);
        TOWN_PIECES.register(modBus);
        MOB_EFFECTS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(ModContent::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(WINE);
            event.accept(BEER);
            event.accept(CIDER);
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(MAGNIFIER);
            event.accept(LINED_SASH);
            event.accept(BACKPACK);
            event.accept(UMBRELLA);
            event.accept(SCARF);
            for (var x : java.util.List.of(BANDAGE, SYRUP, OINTMENT, HERBS, SALT_COD)) event.accept(x);
            event.accept(EXCLUSIVE_MAGNIFIER);
            for (var x : java.util.List.of(HERB_SMOKE, MUSHROOM_POWDER, BITTER_ROOT, LOCKPICK, POISON, LOADED_DICE, FAKE_PASS,
                    SLEEPING_POWDER, THIEF_CLOAK, FAKE_EMERALD, FAKE_SEAL)) event.accept(x);
        }
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(STRAW_BED_ITEM);
            event.accept(BEDROLL_ITEM);
            event.accept(HOSPITAL_BED_ITEM);
            event.accept(REINFORCED_PLANKS);
            event.accept(REINFORCED_DOOR_ITEM);
            event.accept(CELL_DOOR_ITEM);
            event.accept(AGENCY_DESK);
            event.accept(BANK_DESK);
            event.accept(TOWN_HALL_DESK);
            event.accept(KIOSK_DESK);
            event.accept(APOTHECARY_TABLE);
            event.accept(FARM_STATION);
            event.accept(BAKERY_STATION);
            event.accept(QUARRY_STATION);
            event.accept(FORGE_STATION);
            event.accept(BOUNDARY_STONE);
            event.accept(COUNTER);
            event.accept(STOREROOM);
            event.accept(TILL);
            event.accept(PRICE_BOARD);
            event.accept(STALL_TABLE);
        }
    }
}
