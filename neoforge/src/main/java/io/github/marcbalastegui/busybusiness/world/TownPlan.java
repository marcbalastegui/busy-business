package io.github.marcbalastegui.busybusiness.world;

import com.google.gson.Gson;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A village laid out in blocks (DESIGN.md 6, "Aldeas propias"), as whoever built it leaves it written: its bell, how
 * far it reaches, which building is which, and its houses and land. When the village comes to life it takes those
 * buildings instead of putting up its own ({@link Town#adopt}).
 *
 * <p>The villages that come with the world write theirs ({@link TownStructure}); for one built by hand it is read from
 * {@code busybusiness_towns.json} in the world's folder, a list of plans.
 */
public final class TownPlan {
    int[] bell;
    /** How far from the bell the village reaches. */
    int radius = ShopService.VILLAGE_RADIUS;
    /** The kind of village it is by the biome it was made for, with whose materials it is built; null if nobody says. */
    String culture;
    List<Piece> pieces = List.of();
    /** Its houses, x, y, z of both corners; and its land, x and z of both corners, where the village builds nothing. */
    List<int[]> houses = List.of(), land = List.of();
    /** The kinds of building it was laid out without, and does without: no two villages have the same (Marc, 27 Dec). */
    List<String> without = List.of();

    static final class Piece {
        /** The id of its {@link TownDesign}. */
        String design;
        /** Where the design's 0, 0, 0 is, and its quarter turns clockwise. */
        int[] at;
        int turn;

        Town.Place place() {
            return new Town.Place(new BlockPos(at[0], at[1], at[2]), Rotation.values()[turn & 3], design);
        }
    }

    private static final String FILE = "busybusiness_towns.json";

    /** The datapacks' town buildings are read with the rest. */
    public static void onReload(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        TownDesign.onReload(event);
        TownLayout.onReload(event);
        TownPalette.onReload(event);
    }

    /** Where the plan of the village of this bell has the building of this kind, if it has one. */
    static java.util.Optional<Town.Place> place(ServerLevel level, BlockPos bell, String kind) {
        return ShopWorld.get(level).plans.stream().filter(p -> p.bell().equals(bell)).flatMap(p -> p.pieces.stream())
                .map(Piece::place).filter(p -> p.design() != null && p.design().kind().equals(kind)).findFirst();
    }

    /** Whether this is in one of the buildings with a use of their own in the plan of the village of this bell: a shop, the theatre... */
    static boolean hasBuildingAt(ServerLevel level, BlockPos bell, BlockPos at) {
        return ShopWorld.get(level).plans.stream().filter(p -> p.bell().equals(bell)).flatMap(p -> p.pieces.stream())
                .map(Piece::place).anyMatch(p -> p.design() != null && !p.design().kind().equals("creepy") && p.box(1, 1, 1).isInside(at));
    }

    /** Whether the village of this bell was laid out to have no building of this kind. */
    static boolean isWithout(ServerLevel level, BlockPos bell, String kind) {
        return ShopWorld.get(level).plans.stream().anyMatch(p -> p.without != null && p.without.contains(kind) && p.bell().equals(bell));
    }

    /** The kind of the village one of whose buildings is drawn from here, if its plan says it. */
    static String cultureAt(ServerLevel level, BlockPos origin) {
        for (TownPlan p : ShopWorld.get(level).plans) {
            for (Piece piece : p.pieces) if (piece.place().origin().equals(origin)) return p.culture;
        }
        return null;
    }

    public BlockPos bell() { return new BlockPos(bell[0], bell[1], bell[2]); }

    List<BoundingBox> houseBoxes() {
        return houses.stream().map(h -> BoundingBox.fromCorners(new BlockPos(h[0], h[1], h[2]), new BlockPos(h[3], h[4], h[5]))).toList();
    }

    List<BoundingBox> landBoxes() {
        return land.stream().map(l -> new BoundingBox(l[0], 0, l[1], l[2], 0, l[3])).toList();
    }

    String write() { return new Gson().toJson(this); }

    /** The plan written in this text. Public for the game tests. */
    public static TownPlan parse(String json) { return new Gson().fromJson(json, TownPlan.class); }

    static List<TownPlan> read(ServerLevel level) {
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return new ArrayList<>();
        Path file = level.getServer().getWorldPath(LevelResource.ROOT).resolve(FILE);
        if (!Files.exists(file)) return new ArrayList<>();
        try {
            List<TownPlan> out = new ArrayList<>(List.of(new Gson().fromJson(Files.readString(file), TownPlan[].class)));
            out.removeIf(p -> p.bell == null || p.bell.length != 3);
            return out;
        } catch (java.io.IOException | RuntimeException e) {
            BusyBusiness.LOGGER.error("The village plans of {} cannot be read: {}", FILE, e.getMessage());
            return new ArrayList<>();
        }
    }
}
