package io.github.marcbalastegui.busybusiness;

import com.google.common.collect.ImmutableSet;
import io.github.marcbalastegui.busybusiness.block.AgencyDeskBlock;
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
    public static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, BusyBusiness.MOD_ID);

    public static final DeferredBlock<ShopPartBlock> COUNTER = BLOCKS.register("counter",
            () -> new ShopPartBlock(ShopPartBlock.Part.COUNTER, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredBlock<StoreroomBlock> STOREROOM = BLOCKS.register("storeroom",
            () -> new StoreroomBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL)));
    public static final DeferredBlock<ShopPartBlock> TILL = BLOCKS.register("till",
            () -> new ShopPartBlock(ShopPartBlock.Part.TILL, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredBlock<ShopPartBlock> PRICE_BOARD = BLOCKS.register("price_board",
            () -> new ShopPartBlock(ShopPartBlock.Part.BOARD, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

    /** The agency clerk's workstation (DESIGN.md 3 and 4.11): a jobless villager takes it and becomes a clerk. */
    public static final DeferredBlock<AgencyDeskBlock> AGENCY_DESK = BLOCKS.register("agency_desk",
            () -> new AgencyDeskBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

    public static final DeferredHolder<PoiType, PoiType> AGENCY_DESK_POI = POI_TYPES.register("agency_desk",
            () -> new PoiType(ImmutableSet.copyOf(AGENCY_DESK.get().getStateDefinition().getPossibleStates()), 1, 1));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> CLERK = PROFESSIONS.register("clerk",
            () -> new VillagerProfession("clerk", poi -> poi.is(AGENCY_DESK_POI.getKey()),
                    poi -> poi.is(AGENCY_DESK_POI.getKey()), ImmutableSet.of(), ImmutableSet.of(),
                    SoundEvents.VILLAGER_WORK_CARTOGRAPHER));

    static {
        ITEMS.registerSimpleBlockItem(AGENCY_DESK);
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
        modBus.addListener(ModContent::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(AGENCY_DESK);
            event.accept(COUNTER);
            event.accept(STOREROOM);
            event.accept(TILL);
            event.accept(PRICE_BOARD);
        }
    }
}
