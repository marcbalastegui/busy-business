package io.github.marcbalastegui.busybusiness.world;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * How a village of our own is laid out (DESIGN.md 6, "Aldeas propias"): which blocks of buildings it has, where each one
 * stands and the streets between them, seen from its bell and not turned. In the datapacks, one file each in
 * {@code data/<pack>/town_layout}; the blocks they are made of are in {@code town_block} and their buildings in the
 * structure templates {@code town/<block>}.
 *
 * @param radius how far from the bell it reaches
 * @param blocks its blocks; the first one is the square
 * @param x      where the street map begins
 * @param z      the same
 * @param cells  the street map, a row for each z: w pavement, s street, L lamp and T tree on the pavement, p country path
 * @param cultures the kinds of village it is for; with none, for those that have no layouts of their own
 * @param without  the kinds of building ({@link TownDesign#kind}) this village does not have, nor puts up later
 */
record TownLayout(int radius, List<Spot> blocks, int x, int z, List<String> cells, List<String> cultures, List<String> without) {

    /** A block of buildings: the corner of the ground it takes, and its quarter turns clockwise. */
    record Spot(String name, int x, int z, int turn) {}

    /**
     * What a block of buildings is.
     *
     * @param w       its size, not turned
     * @param d       the same
     * @param designs the {@link TownDesign}s in it, all with their 0, 0, 0 in its corner
     * @param houses  the boxes of its houses (a, y, b, a, y, b)
     * @param bell    where the village's bell is, if it is in this one
     * @param trees   which logs of its template are of trees and not of houses, in the template's own frame
     */
    record Blk(int w, int d, List<String> designs, List<int[]> houses, int[] bell, java.util.Set<BlockPos> trees) {
        int width(int turn) { return turn % 2 == 0 ? w : d; }
        int depth(int turn) { return turn % 2 == 0 ? d : w; }
    }

    private static volatile Map<ResourceLocation, TownLayout> layouts = Map.of();
    private static volatile Map<String, Blk> blks = Map.of();

    static TownLayout of(ResourceLocation id) { return layouts.get(id); }
    /** All of them, always in the same order: the world's seed picks one. */
    static List<ResourceLocation> all() { return List.copyOf(layouts.keySet()); }

    /** Those for this kind of village: its own if it has any, and if not those that are nobody's (Marc, 27 Dec: a desert is no plains). */
    static List<ResourceLocation> allFor(String culture) {
        List<ResourceLocation> own = new ArrayList<>(), common = new ArrayList<>();
        layouts.forEach((id, l) -> {
            if (l.cultures.isEmpty()) common.add(id);
            else if (l.cultures.contains(culture)) own.add(id);
        });
        return own.isEmpty() ? common : own;
    }

    static boolean hasOwn(String culture) { return layouts.values().stream().anyMatch(l -> l.cultures.contains(culture)); }

    /** The blocks of the villages of this kind. */
    static java.util.Set<String> blockNames(String culture) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (ResourceLocation id : allFor(culture)) for (Spot s : layouts.get(id).blocks) out.add(s.name());
        return out;
    }
    static Blk blk(String name) { return blks.get(name); }

    char cell(int cx, int cz) {
        int row = cz - z, col = cx - x;
        if (row < 0 || row >= cells.size() || col < 0) return '.';
        String s = cells.get(row);
        return col < s.length() ? s.charAt(col) : '.';
    }

    static void onReload(AddReloadListenerEvent event) {
        event.addListener(new Loader<>("town_block", TownLayout::readBlock, m -> {
            Map<String, Blk> out = new TreeMap<>();
            m.forEach((id, b) -> out.put(id.getPath(), b));
            blks = out;
        }));
        event.addListener(new Loader<>("town_layout", TownLayout::readLayout, m -> layouts = m));
    }

    private static final class Loader<T> extends SimpleJsonResourceReloadListener {
        private final String folder;
        private final Function<JsonObject, T> reader;
        private final java.util.function.Consumer<Map<ResourceLocation, T>> keep;

        Loader(String folder, Function<JsonObject, T> reader, java.util.function.Consumer<Map<ResourceLocation, T>> keep) {
            super(new Gson(), folder);
            this.folder = folder;
            this.reader = reader;
            this.keep = keep;
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, T> out = new TreeMap<>();
            files.forEach((id, json) -> {
                try {
                    out.put(id, reader.apply(GsonHelper.convertToJsonObject(json, folder)));
                } catch (RuntimeException e) {
                    BusyBusiness.LOGGER.error("The {} {} cannot be read: {}", folder, id, e.getMessage());
                }
            });
            keep.accept(out);
        }
    }

    private static Blk readBlock(JsonObject j) {
        int[] size = ints(j.getAsJsonArray("size"));
        List<String> designs = new ArrayList<>();
        j.getAsJsonArray("designs").forEach(e -> designs.add(e.getAsString()));
        List<int[]> houses = new ArrayList<>();
        j.getAsJsonArray("houses").forEach(e -> houses.add(ints(e.getAsJsonArray())));
        java.util.Set<BlockPos> trees = new java.util.HashSet<>();
        GsonHelper.getAsJsonArray(j, "trees", new JsonArray()).forEach(e -> {
            int[] at = ints(e.getAsJsonArray());
            trees.add(new BlockPos(at[0], at[1], at[2]));
        });
        return new Blk(size[0], size[1], designs, houses, j.has("bell") ? ints(j.getAsJsonArray("bell")) : null, trees);
    }

    private static TownLayout readLayout(JsonObject j) {
        List<Spot> spots = new ArrayList<>();
        j.getAsJsonArray("pieces").forEach(e -> {
            JsonArray a = e.getAsJsonArray();
            spots.add(new Spot(a.get(0).getAsString(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt() & 3));
        });
        List<String> cells = new ArrayList<>();
        j.getAsJsonArray("cells").forEach(e -> cells.add(e.getAsString()));
        int[] corner = ints(j.getAsJsonArray("corner"));
        return new TownLayout(GsonHelper.getAsInt(j, "radius"), List.copyOf(spots), corner[0], corner[1], List.copyOf(cells), words(j, "culture"), words(j, "without"));
    }

    private static List<String> words(JsonObject j, String key) {
        List<String> out = new ArrayList<>();
        GsonHelper.getAsJsonArray(j, key, new JsonArray()).forEach(e -> out.add(e.getAsString()));
        return List.copyOf(out);
    }

    private static int[] ints(JsonArray a) {
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
        return out;
    }
}
