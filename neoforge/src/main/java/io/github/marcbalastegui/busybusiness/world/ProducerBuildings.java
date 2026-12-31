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
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The producers' buildings (DESIGN.md 5). Big new villages come with one or two of them, with their workers inside,
 * and in any village the town hall founds more as it grows ({@link #foundIfGrown}). {@code mixin.StructureMixin} lays out the big ones twice ({@link #layOut}), and meanwhile
 * {@code mixin.JigsawPlacerMixin} asks here what else to try on each house plot. Later, when the village lives its days, the companies of the buildings it was made with are
 * opened in its books. The templates are made by {@code tools/producer_buildings.py}.
 */
public final class ProducerBuildings {
    private ProducerBuildings() {}

    /** Adults a new village needs (with the office's, not the producers') for its first and second producer. */
    static final int[] VILLAGERS_FOR = {12, 16};
    /** Adults that come inside the office. */
    private static final int OFFICE_PEOPLE = 3;
    /** Free ground between one producer and the next, for the carts. */
    private static final int APART = 3;
    /** How far from the middle of a building its work blocks may be. */
    private static final int STATION_REACH = 24;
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

    /** How many times a village is laid out again looking for a good place for the same number of producers. */
    private static final int TRIES = 4;
    /** The same for two producers: few villages have room for both, and one is tried next. */
    private static final int TRIES_FOR_TWO = 2;

    /** What a village being laid out keeps plots for. */
    private static final class Plan {
        /** How many producers. */
        final int wanted;
        /** House plots still to leave for houses before the first producer. */
        int skip;

        Plan(int wanted, int skip) {
            this.wanted = wanted;
            this.skip = skip;
        }
    }

    /**
     * The ground heights already worked out for the structure being laid out on this thread. They are what takes
     * the time when a village is laid out again, and the ground is the same every time.
     */
    private static final ThreadLocal<Map<HeightAt, Integer>> HEIGHTS = new ThreadLocal<>();

    private record HeightAt(int x, int z, Heightmap.Types type) {}

    /** The height of the ground here: worked out once per structure being laid out, see {@link #layOut}. */
    public static int height(int x, int z, Heightmap.Types type, IntSupplier workOut) {
        Map<HeightAt, Integer> known = HEIGHTS.get();
        if (known == null) return workOut.getAsInt();
        return known.computeIfAbsent(new HeightAt(x, z, type), at -> workOut.getAsInt());
    }

    /** The plan of the village being laid out on this thread, if it has one. */
    private static final ThreadLocal<Plan> PLAN = new ThreadLocal<>();

    /**
     * Lays out a village, with its producers if it is big. Its villagers are only known once it is finished, and by
     * then there are no plots left: so it is laid out once to count them and, if they are enough, again keeping plots
     * for the producers. That changes the rest of the village, and it may come out small: then it is tried
     * again with the producer on a later plot. Any other structure is laid out once, as always.
     */
    public static StructureStart layOut(Supplier<StructureStart> layout) {
        HEIGHTS.set(new HashMap<>());
        try {
            return layOutWithProducers(layout);
        } finally {
            HEIGHTS.remove();
        }
    }

    private static StructureStart layOutWithProducers(Supplier<StructureStart> layout) {
        StructureStart plain = layout.get();
        if (!plain.isValid() || !hasOffice(plain.getPieces())) return plain;
        int people = adults(plain.getPieces());
        for (int wanted = VILLAGERS_FOR.length; wanted > 0; wanted--) {
            if (people < VILLAGERS_FOR[wanted - 1]) continue;
            for (int turn = 0; turn < (wanted == 1 ? TRIES : TRIES_FOR_TWO); turn++) {
                StructureStart start;
                PLAN.set(new Plan(wanted, turn * 2));
                try {
                    start = layout.get();
                } finally {
                    PLAN.remove();
                }
                // Still a big village without counting the producers' workers.
                if (hasOffice(start.getPieces()) && producersIn(start.getPieces()).size() == wanted
                        && adults(start.getPieces()) >= VILLAGERS_FOR[wanted - 1]) return start;
            }
        }
        return plain;
    }

    /** The producers to try on the next house plot, given the pieces laid out so far. */
    public static List<StructurePoolElement> toTry(List<?> pieces) {
        Plan plan = PLAN.get();
        if (plan == null || !hasOffice(pieces)) return List.of(); // the office comes first: it keeps its plot
        Set<String> placed = producersIn(pieces);
        if (placed.size() >= plan.wanted || plan.skip-- > 0) return List.of();
        List<String> types = new ArrayList<>(ELEMENTS.keySet());
        // Always the same for the same village: where its first piece is decides the order.
        BlockPos start = pieces.get(0) instanceof PoolElementStructurePiece first ? first.getPosition() : BlockPos.ZERO;
        // Mixed first: nearby positions are nearby seeds, and Random starts almost alike for those.
        Collections.shuffle(types, new Random(HashCommon.mix(start.asLong())));
        types.removeAll(placed);
        return types.stream().map(ELEMENTS::get).toList();
    }

    static boolean hasOffice(List<?> pieces) {
        return pieces.stream().anyMatch(p -> p instanceof PoolElementStructurePiece piece
                && OfficeBuilding.isOffice(piece.getElement()));
    }

    private static Set<String> producersIn(List<?> pieces) {
        Set<String> types = new HashSet<>();
        for (Object p : pieces) {
            String type = p instanceof PoolElementStructurePiece piece ? typeOf(piece.getElement()) : null;
            if (type != null) types.add(type);
        }
        return types;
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
     * Opens the companies of the producers' buildings of this village. One needs somebody of its trade
     * among the villagers; if it closed because nobody was left, it opens again as a new company when somebody works
     * there once more. Only with the bell loaded.
     */
    static void openCompanies(ServerLevel level, ShopWorld.VillageEntry v, int today) {
        for (String type : placesOf(level, v).keySet()) {
            if (v.producers.ofType(type).isPresent()) continue;
            String trade = BusyBusiness.CATALOG.producerType(type).orElseThrow().professionId();
            if (v.village.villagers().stream().noneMatch(x -> x.profession().id().equals(trade))) continue;
            UUID id = UUID.nameUUIDFromBytes((type + "@" + v.bell.asLong() + "#" + today).getBytes(StandardCharsets.UTF_8));
            v.producers.open(id, type, new Random(id.getLeastSignificantBits()).nextInt(Producers.NAMES), today);
        }
    }

    /** Where a producer's building stands: the template's origin (street level) and how it is turned. */
    public record Place(BlockPos origin, Rotation rotation, String designId) {
        /** One of the mod's own buildings. */
        Place(BlockPos origin, Rotation rotation) { this(origin, rotation, null); }

        /** A spot of the design (docs/edificios: x across the front, z from the street), y blocks over the floor. */
        BlockPos at(String type, int x, int y, int z) {
            int floor = type.equals("quarry") ? -1 : 0;
            return origin.offset(new BlockPos(x, 0, z).rotate(rotation)).above(floor + y);
        }
    }

    /** The producers' buildings of this village, by type: those it was made with and those founded later. */
    static Map<String, Place> placesOf(ServerLevel level, ShopWorld.VillageEntry v) {
        Map<String, Place> places = new java.util.TreeMap<>();
        for (PoolElementStructurePiece piece : piecesOf(level, v.bell)) {
            String type = typeOf(piece.getElement());
            if (type != null) places.put(type, new Place(piece.getPosition(), piece.getRotation()));
        }
        places.putAll(v.founded);
        return places;
    }

    /** The pieces of the village structure this bell is in. */
    private static List<PoolElementStructurePiece> piecesOf(ServerLevel level, BlockPos bell) {
        List<PoolElementStructurePiece> pieces = new ArrayList<>();
        var structures = level.structureManager();
        structures.getAllStructuresAt(bell).forEach((structure, refs) ->
                structures.fillStartsForStructure(structure, refs, start -> start.getPieces().forEach(p -> {
                    if (p instanceof PoolElementStructurePiece piece) pieces.add(piece);
                })));
        return pieces;
    }

    /** All of the building, its yard included. */
    static BoundingBox box(Place p, String type) {
        if (p.designId() != null) return new Town.Place(p.origin(), p.rotation(), p.designId()).box(1, 1, 1);
        return BoundingBox.fromCorners(p.at(type, 0, -3, 0), p.at(type, 12, 6, 10));
    }

    /** Open ground by the loading bay (the design: at the side, x 11 and 12), best first: on the street, then beside. */
    static List<BlockPos> outsideTheBay(Place place, String type) {
        List<BlockPos> out = new ArrayList<>();
        if (place.designId() != null) {
            TownDesign d = TownDesign.of(place.designId());
            Town.Place at = new Town.Place(place.origin(), place.rotation(), place.designId());
            for (int i = 0; d != null && d.spots().containsKey("cart" + i); i++) out.add(at.spot("cart" + i, 0, 0, 0));
            return out;
        }
        for (int[] p : new int[][] {{11, -2}, {10, -3}, {13, -3}, {8, -3}, {15, 3}, {15, 6}, {11, 13}}) {
            out.add(place.at(type, p[0], 0, p[1])); // the ground is a step below the floor
        }
        return out;
    }

    // ---------------------------------------------------------------- founding one as the village grows

    /**
     * The town hall founds a producer if the village has grown enough and there is free ground for it: the building
     * goes up at dawn and villagers without a trade start to work there. Only with the bell loaded and the
     * villagers just counted.
     */
    static void foundIfGrown(ServerLevel level, ShopWorld.VillageEntry v, int today) {
        if (TownPlan.isWithout(level, v.bell, "producers")) return; // the rich buy it all outside, and the tribe has none
        Map<UUID, String> trades = ShopService.villagersInView(level, v.bell);
        Predicate<UUID> canWork = canWork(v, trades);
        foundPlanned(level, v, today, true);
        Random random = new Random(HashCommon.mix(level.getSeed() ^ v.bell.asLong() * 31 ^ today));
        v.producers.nextToFound(today, placesOf(level, v).keySet(), canWork, random).ifPresent(type -> {
            if (build(level, v, type).isEmpty()) return; // no room today: it is looked for again tomorrow
            ProducerCompany c = v.producers.found(type, today, canWork, random);
            employ(level, v, c);
            announce(level, v, c);
        });
    }

    /**
     * The producers whose building the village was laid out with open as soon as it has who works there, without
     * waiting for one another: the buildings are there already.
     */
    static void foundPlanned(ServerLevel level, ShopWorld.VillageEntry v, int today, boolean tell) {
        for (ProducerType t : BusyBusiness.CATALOG.producerTypes()) {
            Optional<Town.Place> planned = TownPlan.place(level, v.bell, t.id());
            if (v.founded.containsKey(t.id()) || planned.isEmpty()) continue;
            Predicate<UUID> canWork = nearest(level, v, canWork(v, ShopService.villagersInView(level, v.bell)), planned.get());
            if (!v.producers.canFound(t.id(), canWork) || build(level, v, t.id()).isEmpty()) continue;
            ProducerCompany c = v.producers.found(t.id(), today, canWork,
                    new Random(HashCommon.mix(level.getSeed() ^ v.bell.asLong() * 37 ^ t.id().hashCode())));
            employ(level, v, c);
            if (tell) announce(level, v, c);
        }
    }

    /** Of those who can work, the ones who are nearest to the building: such a village is a long walk across. */
    private static Predicate<UUID> nearest(ServerLevel level, ShopWorld.VillageEntry v, Predicate<UUID> canWork, Town.Place p) {
        BlockPos middle = p.box(1, 1, 1).getCenter();
        // Two more than it takes on: it leaves two without work for others to hire.
        return v.village.villagers().stream().filter(x -> x.employer() == null && canWork.test(x.id())
                        && x.profession().id().equals(io.github.marcbalastegui.busybusiness.core.village.Village.JOBLESS)
                        && level.getEntity(x.id()) != null)
                .map(x -> x.id()).sorted(java.util.Comparator.comparingDouble(id -> level.getEntity(id).blockPosition().distSqr(middle)))
                .limit(v.producers.tuning().maxWorkers() + 2).collect(java.util.stream.Collectors.toSet())::contains;
    }

    /** This near to the work block, they are at work. */
    private static final int AT_WORK = 8;

    /**
     * In a village laid out in blocks the workers are given their work block: they look for one by themselves only
     * within 48 blocks, and there it may be further from home.
     */
    static void giveStations(ServerLevel level, ShopWorld.VillageEntry v) {
        v.founded.forEach((type, place) -> {
            ProducerCompany c = place.designId() == null ? null : v.producers.ofType(type).orElse(null);
            if (c == null) return;
            BlockPos middle = new Town.Place(place.origin(), place.rotation(), place.designId()).box(1, 1, 1).getCenter();
            if (!level.isLoaded(middle)) return;
            for (var w : v.producers.workers(c)) {
                if (!(level.getEntity(w.id()) instanceof Villager mc) || mc.isBaby()) continue;
                WayHome.bring(level, mc, net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE,
                        net.minecraft.world.entity.schedule.Activity.WORK, AT_WORK);
                if (mc.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)
                        || mc.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.POTENTIAL_JOB_SITE)) continue;
                level.getPoiManager().take(mc.getVillagerData().getProfession().heldJobSite(), (kind, at) -> true, middle, STATION_REACH)
                        .ifPresent(at -> mc.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE,
                                net.minecraft.core.GlobalPos.of(level.dimension(), at)));
            }
        });
    }

    /**
     * Debug: founds one now, however small the village is, with the jobless villagers there are (the company opens
     * when somebody works there). Empty if it has one already or there is no room.
     */
    public static Optional<Place> foundNow(ServerLevel level, ShopWorld.VillageEntry v, String type) {
        ShopService.countVillagers(level, v);
        if (placesOf(level, v).containsKey(type)) return Optional.empty();
        Optional<Place> place = build(level, v, type);
        if (place.isEmpty()) return place;
        String trade = BusyBusiness.CATALOG.producerType(type).orElseThrow().professionId();
        Predicate<UUID> canWork = canWork(v, ShopService.villagersInView(level, v.bell));
        v.village.villagers().stream().filter(x -> canWork.test(x.id()) && x.employer() == null)
                .limit(v.producers.tuning().maxWorkers()).map(x -> x.id()).toList()
                .forEach(id -> v.village.changeTrade(id, trade));
        openCompanies(level, v, ShopService.today(v));
        v.producers.ofType(type).ifPresent(c -> {
            employ(level, v, c);
            announce(level, v, c);
        });
        return place;
    }

    /** Villagers without a trade in the game too: the books also count as such the trades of other mods. */
    private static Predicate<UUID> canWork(ShopWorld.VillageEntry v, Map<UUID, String> trades) {
        return id -> !Neighbours.isTeen(v, id) && io.github.marcbalastegui.busybusiness.core.village.Village.JOBLESS.equals(trades.get(id));
    }

    /** Puts the building up on the free ground nearest to the bell, and writes it down. Empty if there is none. */
    private static Optional<Place> build(ServerLevel level, ShopWorld.VillageEntry v, String type) {
        Optional<Town.Place> planned = TownPlan.place(level, v.bell, type);
        if (planned.isPresent()) {
            Town.Place p = planned.get();
            p.design().furnish(level, p); // the work blocks go in
            Place place = new Place(p.origin(), p.rotation(), p.designId());
            v.founded.put(type, place);
            ShopWorld.get(level).setDirty();
            return Optional.of(place);
        }
        var id = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/" + type);
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        int sink = type.equals("quarry") ? QUARRY_SINK : 0;
        var size = template.getSize();
        int height = size.getY() - sink;
        var found = BuildingSite.find(level, v.bell, size.getX(), size.getZ(), height, taken(level, v));
        if (found.isEmpty()) return Optional.empty();
        BuildingSite.Site site = found.get();
        BuildingSite.prepare(level, site, height);
        BlockPos origin = template.getZeroPositionWithTransform(site.corner(), Mirror.NONE, site.rotation());
        // Without the people of the template: the village's own villagers work here.
        var settings = new StructurePlaceSettings().setRotation(site.rotation()).setIgnoreEntities(true)
                .setKnownShape(true).addProcessor(JigsawReplacementProcessor.INSTANCE);
        BlockPos from = origin.below(sink);
        template.placeInWorld(level, from, from, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BuildingSite.freeTrapped(level, template.getBoundingBox(settings, from));
        Place place = new Place(origin, site.rotation());
        v.founded.put(type, place);
        ShopWorld.get(level).setDirty();
        return Optional.of(place);
    }

    /** Land where the town hall does not build: the village's own pieces, companies' land and marked land. */
    static List<BoundingBox> taken(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BoundingBox> taken = new ArrayList<>();
        for (PoolElementStructurePiece p : piecesOf(level, v.bell)) {
            taken.add(typeOf(p.getElement()) == null ? p.getBoundingBox() : p.getBoundingBox().inflatedBy(APART));
        }
        v.founded.forEach((type, place) -> taken.add(BoundingBox.fromCorners(place.origin(),
                place.origin().offset(new BlockPos(12, 0, 10).rotate(place.rotation()))).inflatedBy(APART)));
        if (v.market != null) taken.add(v.market.box());
        v.town.taken(taken);
        ShopWorld world = ShopWorld.get(level);
        for (ShopWorld.VillageEntry other : world.villages().values()) {
            other.townHall.plots().stream().filter(p -> p.holder() != null)
                    .forEach(p -> taken.add(new BoundingBox(p.x1(), 0, p.z1(), p.x2(), 0, p.z2())));
        }
        Map<UUID, List<BlockPos>> stones = new HashMap<>();
        world.stones.forEach((pos, owner) -> {
            if (pos.closerThan(v.bell, 2 * ShopService.radius(v))) {
                stones.computeIfAbsent(owner, o -> new ArrayList<>()).add(pos);
                taken.add(new BoundingBox(pos));
            }
        });
        stones.values().forEach(mine -> TownHallService.rectangles(mine)
                .forEach(r -> taken.add(new BoundingBox(r[0], 0, r[1], r[2], 0, r[3]))));
        return taken;
    }

    /** The company's workers take their trade in the game, for good (as a villager who has already traded). */
    private static void employ(ServerLevel level, ShopWorld.VillageEntry v, ProducerCompany c) {
        VillagerProfession trade = net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION
                .get(ResourceLocation.parse(c.type().professionId()));
        for (var w : v.producers.workers(c)) {
            if (!(level.getEntity(w.id()) instanceof Villager mc)
                    || mc.getVillagerData().getProfession() == trade) continue;
            mc.setVillagerData(mc.getVillagerData().setProfession(trade));
            mc.setVillagerXp(Math.max(1, mc.getVillagerXp()));
            mc.refreshBrain(level);
        }
    }

    /** Word gets round: whoever is in the village, or has a company there, hears about it. */
    private static void announce(ServerLevel level, ShopWorld.VillageEntry v, ProducerCompany c) {
        Place place = v.founded.get(c.type().id());
        Component news = Component.translatable("busybusiness.producer.founded", name(c),
                place.origin().getX(), place.origin().getZ()).withStyle(net.minecraft.ChatFormatting.GOLD);
        for (var p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, 2 * ShopService.radius(v))
                    || v.agency != null && v.agency.companyOf(p.getUUID()).isPresent()) p.sendSystemMessage(news);
        }
    }

    /** The company's name, in the player's language. */
    public static MutableComponent name(ProducerCompany c) {
        return Component.translatable(nameKey(c));
    }

    static String nameKey(ProducerCompany c) {
        return "busybusiness.producer." + c.type().id() + ".name." + c.nameIndex();
    }

    /** What a work block says when used: the company that works at it, or what it is for. */
    public static Component describe(ServerLevel level, BlockPos station, String type) {
        var village = ShopService.villageNear(level, station)
                .filter(v -> v.bell.closerThan(station, ShopService.radius(v)));
        var company = village.flatMap(v -> v.producers.ofType(type));
        if (company.isEmpty()) return Component.translatable("busybusiness.station." + type);
        return Component.translatable("busybusiness.station.company", name(company.get()),
                village.get().producers.workers(company.get()).size());
    }
}
