package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

import java.util.List;
import java.util.Optional;

/**
 * The kiosk (DESIGN.md 5): a stall that comes with some new villages, not all, where an old peddler sells the
 * magnifier. He sells with Minecraft's own trading screen. The template is made by {@code tools/producer_buildings.py}.
 */
public final class Kiosk {
    private Kiosk() {}

    /** One new village in this many tries to have one (provisional). */
    private static final int ONE_IN = 3;
    /** Emeralds for the magnifier (decided by Marc). */
    public static final int MAGNIFIER_PRICE = 5;

    private static final ResourceLocation TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/kiosk");
    private static final StructurePoolElement ELEMENT =
            StructurePoolElement.single(TEMPLATE.toString()).apply(StructureTemplatePool.Projection.RIGID);

    public static boolean isKiosk(StructurePoolElement element) {
        return element == ELEMENT || ELEMENT.toString().equals(element.toString());
    }

    /** The kiosk, if the village being laid out is to have one and has none yet. The office keeps its plot first. */
    public static List<StructurePoolElement> toTry(List<?> pieces) {
        if (!ProducerBuildings.hasOffice(pieces)
                || !(pieces.get(0) instanceof PoolElementStructurePiece first) || !chosen(first.getPosition())
                || pieces.stream().anyMatch(p -> p instanceof PoolElementStructurePiece q && isKiosk(q.getElement()))) {
            return List.of();
        }
        return List.of(ELEMENT);
    }

    /** Always the same for the same village, however many times it is laid out: its first piece decides. */
    private static boolean chosen(BlockPos start) {
        return Math.floorMod(HashCommon.mix(start.asLong() ^ 0x4B494F534BL), ONE_IN) == 0;
    }

    /** What the peddler sells. Always in stock, and always at the same price. */
    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (event.getType() != ModContent.PEDDLER.get()) return;
        event.getTrades().get(1).add((trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, MAGNIFIER_PRICE),
                new ItemStack(ModContent.MAGNIFIER.get()), Integer.MAX_VALUE, 0, 0f));
    }

    /** Debug: puts one up on the free ground nearest to the bell, with its peddler. Empty if there is no room. */
    public static Optional<BlockPos> buildNow(ServerLevel level, ShopWorld.VillageEntry v) {
        StructureTemplate template = level.getStructureManager().getOrCreate(TEMPLATE);
        var size = template.getSize();
        var found = BuildingSite.find(level, v.bell, size.getX(), size.getZ(), size.getY(),
                ProducerBuildings.taken(level, v));
        if (found.isEmpty()) return Optional.empty();
        BuildingSite.Site site = found.get();
        BuildingSite.prepare(level, site, size.getY());
        BlockPos origin = template.getZeroPositionWithTransform(site.corner(), Mirror.NONE, site.rotation());
        template.placeInWorld(level, origin, origin, new StructurePlaceSettings().setRotation(site.rotation())
                .setKnownShape(true).addProcessor(JigsawReplacementProcessor.INSTANCE), level.getRandom(),
                Block.UPDATE_CLIENTS);
        BuildingSite.freeTrapped(level, template.getBoundingBox(new StructurePlaceSettings().setRotation(site.rotation()), origin));
        return Optional.of(origin);
    }
}
