package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.ProducerType;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The producers' buildings in new villages (DESIGN.md 5): big villages come with one or two of them, with their
 * workers inside. While a village is being laid out, {@code mixin.JigsawPlacerMixin} asks here what else to try on
 * each house plot. Later, when the village lives its days, the companies of the buildings it was made with are
 * opened in its books. The templates are made by {@code tools/producer_buildings.py}.
 */
public final class ProducerBuildings {
    private ProducerBuildings() {}

    /** Villagers already laid out (adults, with the office's) when a village may get its first and second producer. */
    static final int[] VILLAGERS_FOR = {12, 16};
    /** Adults that come inside the office. */
    private static final int OFFICE_PEOPLE = 3;
    /** The quarry's layers under street level: the floor of its pit and the floor of its yard. */
    private static final int QUARRY_SINK = 2;

    /**
     * Each producer type's building as a piece of a village. Not "legacy" pieces like the office: those leave the
     * ground where the template has air, and the quarry's pit would come filled in.
     */
    private static final Map<String, StructurePoolElement> ELEMENTS = new LinkedHashMap<>();

    static {
        for (ProducerType t : BusyBusiness.CATALOG.producerTypes()) {
            var template = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/" + t.id());
            ELEMENTS.put(t.id(), t.id().equals("quarry") ? SunkPoolElement.of(template, QUARRY_SINK)
                    : StructurePoolElement.single(template.toString()).apply(StructureTemplatePool.Projection.RIGID));
        }
    }

    /** The producer type whose building this piece is, or null. Pieces read from a saved world count too. */
    public static String typeOf(StructurePoolElement element) {
        for (var e : ELEMENTS.entrySet()) {
            if (e.getValue() == element || e.getValue().toString().equals(element.toString())) return e.getKey();
        }
        return null;
    }

    // ---------------------------------------------------------------- laying out a new village

    /** The producers to try on the next house plot, given the pieces laid out so far: none if it is still small. */
    public static List<StructurePoolElement> toTry(List<?> pieces) {
        int people = adults(pieces);
        if (people < VILLAGERS_FOR[0]) return List.of();
        Set<String> placed = new HashSet<>();
        boolean office = false;
        for (Object p : pieces) {
            if (p instanceof PoolElementStructurePiece piece && typeOf(piece.getElement()) != null) {
                placed.add(typeOf(piece.getElement()));
            }
            if (p instanceof PoolElementStructurePiece piece && OfficeBuilding.isOffice(piece.getElement())) office = true;
        }
        if (!office) return List.of(); // the office comes first: it keeps its plot
        if (placed.size() >= VILLAGERS_FOR.length || people < VILLAGERS_FOR[placed.size()]) return List.of();
        List<String> types = new ArrayList<>(ELEMENTS.keySet());
        // Always the same for the same village: where its first piece is decides the order.
        BlockPos start = pieces.get(0) instanceof PoolElementStructurePiece first ? first.getPosition() : BlockPos.ZERO;
        // Mixed first: nearby positions are nearby seeds, and Random starts almost alike for those.
        Collections.shuffle(types, new Random(HashCommon.mix(start.asLong())));
        types.removeAll(placed);
        return types.stream().map(ELEMENTS::get).toList();
    }

    /** The adult villagers in the pieces laid out so far. */
    public static int adults(List<?> pieces) {
        int n = 0;
        for (Object p : pieces) {
            if (!(p instanceof PoolElementStructurePiece piece)) continue;
            String name = piece.getElement().toString();
            if (name.contains("/villagers/") && !name.contains("/villagers/baby")) n++;
            else if (OfficeBuilding.isOffice(piece.getElement())) n += OFFICE_PEOPLE;
        }
        return n;
    }

    // ---------------------------------------------------------------- the companies

    /**
     * Opens the companies of the producers' buildings this village was made with. One needs somebody of its trade
     * among the villagers; if it closed because nobody was left, it opens again as a new company when somebody works
     * there once more. Only with the bell loaded.
     */
    static void openCompanies(ServerLevel level, ShopWorld.VillageEntry v, int today) {
        for (String type : buildingsOf(level, v.bell)) {
            if (v.producers.ofType(type).isPresent()) continue;
            String trade = BusyBusiness.CATALOG.producerType(type).orElseThrow().professionId();
            if (v.village.villagers().stream().noneMatch(x -> x.profession().id().equals(trade))) continue;
            UUID id = UUID.nameUUIDFromBytes((type + "@" + v.bell.asLong() + "#" + today).getBytes(StandardCharsets.UTF_8));
            v.producers.open(id, type, new Random(id.getLeastSignificantBits()).nextInt(Producers.NAMES), today);
        }
    }

    /** The types of the producers' buildings in the village structure this bell is in. */
    public static Set<String> buildingsOf(ServerLevel level, BlockPos bell) {
        Set<String> types = new java.util.TreeSet<>();
        var structures = level.structureManager();
        structures.getAllStructuresAt(bell).forEach((structure, refs) ->
                structures.fillStartsForStructure(structure, refs, start -> start.getPieces().forEach(p -> {
                    if (p instanceof PoolElementStructurePiece piece && typeOf(piece.getElement()) != null) {
                        types.add(typeOf(piece.getElement()));
                    }
                })));
        return types;
    }

    /** The company's name, in the player's language. */
    public static MutableComponent name(ProducerCompany c) {
        return Component.translatable("busybusiness.producer." + c.type().id() + ".name." + c.nameIndex());
    }

    /** What a work block says when used: the company that works at it, or what it is for. */
    public static Component describe(ServerLevel level, BlockPos station, String type) {
        var village = ShopService.villageNear(level, station)
                .filter(v -> v.bell.closerThan(station, ShopService.VILLAGE_RADIUS));
        var company = village.flatMap(v -> v.producers.ofType(type));
        if (company.isEmpty()) return Component.translatable("busybusiness.station." + type);
        return Component.translatable("busybusiness.station.company", name(company.get()),
                village.get().producers.workers(company.get()).size());
    }
}
