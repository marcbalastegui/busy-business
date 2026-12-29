package io.github.marcbalastegui.busybusiness.world;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the mod has to know of a building somebody designed, to use it as the village's town hall, cells, temple...:
 * where the desk is, where one is locked up, where the priest stands. In the datapacks, one file each in
 * {@code data/<pack>/town_building/<name>.json}, in the building's own frame: a and b over the ground, y up from the
 * ground, as {@link Town.Place} turns them. The buildings the mod puts up by itself need none: {@link Town} knows them.
 *
 * @param kind    what the village uses it as: hall, cell, temple, tavern, creepy, cemetery, square, stable,
 *                grocery, eatery ({@link Premises}, which puts up the whole building from {@code furnish}), refuge ({@link Refuge}, the same), hospital ({@link Infirmary}, the same),
 *                market (its stalls are the places stall0, stall1...) or a type of producer (farm, bakery...; cart0,
 *                cart1... are where its carts set off)
 * @param box     the whole building, from one corner to the other (a, y, b, a, y, b)
 * @param inside  the room that matters (the cell itself, the nave), or null
 * @param spots   the places, by name
 * @param facing  which way what is at a place looks, by its name
 * @param pews    where they stand to pray, best first
 * @param graves  the gravestones (a, y, b), each with the side of its sign in {@code graveSigns}
 * @param furnish the blocks of the mod, and what they need round them: put when the village takes the building
 */
record TownDesign(String kind, int[] box, int[] inside, Map<String, int[]> spots, Map<String, Direction> facing,
                  List<int[]> pews, List<int[]> graves, List<Direction> graveSigns, List<Fill> furnish) {

    /** One kind of block from one corner to the other. */
    record Fill(String block, int[] box) {}

    private static volatile Map<ResourceLocation, TownDesign> all = Map.of();

    static TownDesign of(String id) { return id == null ? null : all.get(ResourceLocation.parse(id)); }

    /** This building as they have it in this kind of village ({@code grocery_desert}), if there is such a one; if not, itself. */
    static String idFor(String id, String culture) { return culture != null && all.containsKey(ResourceLocation.parse(id + "_" + culture)) ? id + "_" + culture : id; }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() { super(new Gson(), "town_building"); }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, TownDesign> out = new HashMap<>();
            files.forEach((id, json) -> {
                try {
                    out.put(id, read(GsonHelper.convertToJsonObject(json, "town building")));
                } catch (RuntimeException e) {
                    BusyBusiness.LOGGER.error("The town building {} cannot be read: {}", id, e.getMessage());
                }
            });
            all = Map.copyOf(out);
        }
    }

    static void onReload(AddReloadListenerEvent event) { event.addListener(new Loader()); }

    private static TownDesign read(JsonObject j) {
        Map<String, int[]> spots = new HashMap<>();
        Map<String, Direction> facing = new HashMap<>();
        GsonHelper.getAsJsonObject(j, "spots", new JsonObject()).entrySet()
                .forEach(e -> spots.put(e.getKey(), numbers(e.getValue().getAsJsonArray(), 0, 3)));
        GsonHelper.getAsJsonObject(j, "facing", new JsonObject()).entrySet()
                .forEach(e -> facing.put(e.getKey(), direction(e.getValue().getAsString())));
        List<int[]> pews = new ArrayList<>(), graves = new ArrayList<>();
        List<Direction> signs = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(j, "pews", new JsonArray())) pews.add(numbers(e.getAsJsonArray(), 0, 3));
        for (JsonElement e : GsonHelper.getAsJsonArray(j, "graves", new JsonArray())) {
            graves.add(numbers(e.getAsJsonArray(), 0, 3));
            signs.add(direction(e.getAsJsonArray().get(3).getAsString()));
        }
        List<Fill> furnish = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(j, "furnish", new JsonArray())) {
            JsonArray a = e.getAsJsonArray();
            int[] from = numbers(a, 1, 3), to = a.size() > 4 ? numbers(a, 4, 3) : from;
            furnish.add(new Fill(a.get(0).getAsString(), new int[] {from[0], from[1], from[2], to[0], to[1], to[2]}));
        }
        return new TownDesign(GsonHelper.getAsString(j, "kind"), numbers(GsonHelper.getAsJsonArray(j, "box"), 0, 6),
                j.has("inside") ? numbers(GsonHelper.getAsJsonArray(j, "inside"), 0, 6) : null, Map.copyOf(spots),
                Map.copyOf(facing), List.copyOf(pews), List.copyOf(graves), List.copyOf(signs), List.copyOf(furnish));
    }

    private static int[] numbers(JsonArray a, int from, int n) {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = a.get(from + i).getAsInt();
        return out;
    }

    private static Direction direction(String name) {
        Direction d = Direction.byName(name);
        if (d == null) throw new IllegalArgumentException("no such side: " + name);
        return d;
    }

    /** Puts the mod's blocks in the building. Doing it again mends whatever was broken of them. */
    void furnish(ServerLevel level, Town.Place p) { furnish(level, p, TownPlan.cultureAt(level, p.origin())); }

    /** The same with the materials of this kind of village: drawn in spruce or dark oak, it is of the wood they have there. */
    void furnish(ServerLevel level, Town.Place p, String culture) {
        var blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        TownPalette palette = TownPalette.of(culture);
        boolean anyWood = (kind.equals("grocery") || kind.equals("eatery") || kind.equals("refuge") || kind.equals("hospital")) && culture != null && !culture.equals(io.github.marcbalastegui.busybusiness.core.life.Names.PLAINS);
        List<BlockPos> put = new ArrayList<>();
        for (Fill f : furnish) {
            BlockState state;
            try {
                state = BlockStateParser.parseForBlock(blocks, anyWood ? f.block.replaceAll("minecraft:(spruce|dark_oak)_", "minecraft:oak_") : f.block, false).blockState();
            } catch (CommandSyntaxException e) {
                BusyBusiness.LOGGER.error("No such block in a town building: {}", f.block);
                continue;
            }
            int[] b = f.box;
            for (int a = b[0]; a <= b[3]; a++) {
                for (int y = b[1]; y <= b[4]; y++) {
                    for (int c = b[2]; c <= b[5]; c++) {
                        BlockPos at = p.at(a, y, c);
                        BlockState turned = palette.swap(state, at).rotate(level, at, p.rotation());
                        // As it is, without its neighbours having a say: half a door or half a bed would vanish.
                        if (!level.getBlockState(at).equals(turned)) {
                            level.setBlock(at, turned, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                            put.add(at);
                        }
                    }
                }
            }
        }
        // Then bars and fences join up with what is round them.
        for (BlockPos at : put) {
            BlockState s = level.getBlockState(at), fitted = Block.updateFromNeighbourShapes(s, level, at);
            if (!fitted.isAir() && fitted != s) level.setBlock(at, fitted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
