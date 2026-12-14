package io.github.marcbalastegui.busybusiness;

import com.google.common.collect.ImmutableSet;
import io.github.marcbalastegui.busybusiness.block.BoundaryStoneBlock;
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
    public static final DeferredRegister<PoiType> POI_TYPES =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, BusyBusiness.MOD_ID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, BusyBusiness.MOD_ID);
    /** The storeroom's own menu, so it gets its own screen (docs/GUI_TIENDA_Y_PAPELES.md). */
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>,
            net.minecraft.world.inventory.MenuType<io.github.marcbalastegui.busybusiness.block.StoreroomMenu>> STOREROOM_MENU =
            MENUS.register("storeroom", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    io.github.marcbalastegui.busybusiness.block.StoreroomMenu::client));
    public static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, BusyBusiness.MOD_ID);

    public static final DeferredBlock<ShopPartBlock> COUNTER = BLOCKS.register("counter",
            () -> new ShopPartBlock(ShopPartBlock.Part.COUNTER, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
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

    /** A boundary stone, one at each corner of the land to buy (DESIGN.md 4.7). */
    public static final DeferredBlock<BoundaryStoneBlock> BOUNDARY_STONE = BLOCKS.register("boundary_stone",
            () -> new BoundaryStoneBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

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

    public static final DeferredItem<io.github.marcbalastegui.busybusiness.item.ReadablePaperItem> INTRODUCTION_LETTER =
            ITEMS.register("introduction_letter", () -> new io.github.marcbalastegui.busybusiness.item.ReadablePaperItem(
                    io.github.marcbalastegui.busybusiness.item.ReadablePaperItem.Kind.LETTER,
                    new Item.Properties().stacksTo(1)));

    static {
        ITEMS.registerSimpleBlockItem(AGENCY_DESK);
        ITEMS.registerSimpleBlockItem(BANK_DESK);
        ITEMS.registerSimpleBlockItem(TOWN_HALL_DESK);
        ITEMS.registerSimpleBlockItem(BOUNDARY_STONE);
        ITEMS.registerSimpleBlockItem(COUNTER);
        ITEMS.registerSimpleBlockItem(STOREROOM);
        ITEMS.registerSimpleBlockItem(TILL);
        ITEMS.registerSimpleBlockItem(PRICE_BOARD);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StoreroomBlockEntity>> STOREROOM_ENTITY =
            BLOCK_ENTITIES.register("storeroom",
                    () -> BlockEntityType.Builder.of(StoreroomBlockEntity::new, STOREROOM.get()).build(null));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        POI_TYPES.register(modBus);
        PROFESSIONS.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(ModContent::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(AGENCY_DESK);
            event.accept(BANK_DESK);
            event.accept(TOWN_HALL_DESK);
            event.accept(BOUNDARY_STONE);
            event.accept(COUNTER);
            event.accept(STOREROOM);
            event.accept(TILL);
            event.accept(PRICE_BOARD);
        }
    }
}
