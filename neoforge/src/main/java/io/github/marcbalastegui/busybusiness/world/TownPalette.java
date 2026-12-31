package io.github.marcbalastegui.busybusiness.world;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a village of our own is built with in a biome (DESIGN.md 6, "Una aldea, un bioma"). The buildings are drawn with
 * the materials of the plains; here is what goes instead of each. In the datapacks, one file for each kind of village in
 * {@code data/<pack>/town_palette}:
 * <ul>
 * <li>{@code wood}: instead of oak, in everything that is made of it.</li>
 * <li>{@code trees}: the same for the trees, which need not be of the wood the houses are.</li>
 * <li>{@code blocks}: any other block, one by one; from a list, now one and now another.</li>
 * <li>{@code hold}: the ground that is something else until the wild plants of the place have grown, so that no spruce
 * comes up through a roof and no cactus in a yard.</li>
 * <li>{@code palms}: whether the trees of its streets are palms.</li>
 * </ul>
 */
public final class TownPalette {
    /** What replaces a block: its state, and which of its properties are given and not taken from what was there. */
    private record Instead(BlockState state, java.util.Set<Property<?>> given) {
        BlockState of(BlockState was) {
            BlockState out = state;
            for (Property<?> p : was.getProperties()) if (out.hasProperty(p) && !given.contains(p)) out = copy(was, out, p);
            return out;
        }

        private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
            return to.setValue(p, from.getValue(p));
        }
    }

    private static final TownPalette NONE = new TownPalette();
    private static volatile Map<String, TownPalette> all = Map.of();

    private final Map<Block, List<Instead>> blocks = new HashMap<>(), trees = new HashMap<>();
    /** From the ground to what stands for it, and back. */
    private final Map<Block, Block> hold = new HashMap<>(), held = new HashMap<>();
    private boolean palms;

    boolean hasPalms() { return palms; }

    /** The one of this kind of village; if there is none, everything stays as it was drawn. */
    static TownPalette of(String culture) { return culture == null ? NONE : all.getOrDefault(culture, NONE); }

    /** What goes here instead of this block. The same one each time it is asked. */
    BlockState swap(BlockState was, BlockPos at, boolean tree) {
        List<Instead> found = tree ? trees.get(was.getBlock()) : null;
        if (found == null) found = blocks.get(was.getBlock());
        if (found == null) return was;
        int i = found.size() == 1 ? 0 : RandomSource.create(Mth.getSeed(at)).nextInt(found.size());
        return found.get(i).of(was);
    }

    BlockState swap(BlockState was, BlockPos at) { return swap(was, at, false); }

    /** The same while the world is being made: see {@code hold}. */
    BlockState early(BlockState now) {
        Block b = hold.get(now.getBlock());
        return b == null ? now : b.defaultBlockState();
    }

    boolean isHeld(BlockState s) { return held.containsKey(s.getBlock()); }
    /** The ground this one was standing for. */
    BlockState released(BlockState s) { return held.get(s.getBlock()).defaultBlockState(); }

    /**
     * For the game tests: what is wrong with the materials of the biomes, for every block the villages are drawn with. Oak
     * must not be left in any, nor a ground where wild plants would grow while the world is made (on sand, only the cactus of the desert).
     */
    public static List<String> faults(net.minecraft.server.level.ServerLevel level) {
        List<String> out = new ArrayList<>();
        for (String culture : List.of("desert", "savanna", "taiga", "snowy", "west", "rich", "tribe")) faults(level, culture, out);
        return out.stream().distinct().toList();
    }

    private static void faults(net.minecraft.server.level.ServerLevel level, String culture, List<String> out) {
        java.util.Set<BlockState> drawn = new java.util.HashSet<>();
        var blocks = level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        for (String name : TownLayout.blockNames(culture)) {
            var file = level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town/" + name))
                    .save(new net.minecraft.nbt.CompoundTag());
            for (var t : file.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                drawn.add(net.minecraft.nbt.NbtUtils.readBlockState(blocks, (net.minecraft.nbt.CompoundTag) t));
            }
        }
        if (drawn.size() < 100) out.add("only " + drawn.size() + " blocks to look at");
        TownPalette p = all.get(culture);
        if (p == null) {
            out.add("no materials for " + culture);
            return;
        }
        for (BlockState was : drawn) {
            if (was.isAir()) continue; // a block of this name there is not
            for (int i = 0; i < 12; i++) {
                for (boolean tree : new boolean[] {false, true}) {
                    BlockState now = p.swap(was, new BlockPos(i * 7, 64, i * 13), tree), early = p.early(now);
                    String to = culture + ": " + was + " is " + now;
                    if (BuiltInRegistries.BLOCK.getKey(now.getBlock()).getPath().matches("(stripped_)?oak_.*")) out.add(to);
                    if (p.isHeld(now)) out.add(to + ", which stands for something else");
                    if (early.is(net.minecraft.tags.BlockTags.DIRT) || culture.equals("desert") && early.is(net.minecraft.tags.BlockTags.SAND)) out.add(to + ", where wild plants grow");
                    if (early != now && p.released(early).getBlock() != now.getBlock()) out.add(to + " and does not come back");
                    for (Property<?> q : was.getProperties()) {
                        if (now.hasProperty(q) && !now.getValue(q).equals(was.getValue(q))) out.add(to + ", turned another way");
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- reading them

    static void onReload(AddReloadListenerEvent event) {
        event.addListener(new SimpleJsonResourceReloadListener(new Gson(), "town_palette") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                Map<String, TownPalette> out = new HashMap<>();
                files.forEach((id, json) -> {
                    try {
                        out.put(id.getPath(), read(GsonHelper.convertToJsonObject(json, "town palette")));
                    } catch (RuntimeException | CommandSyntaxException e) {
                        BusyBusiness.LOGGER.error("The town palette {} cannot be read: {}", id, e.getMessage());
                    }
                });
                all = Map.copyOf(out);
            }
        });
    }

    private static TownPalette read(JsonObject j) throws CommandSyntaxException {
        TownPalette p = new TownPalette();
        p.palms = GsonHelper.getAsBoolean(j, "palms", false);
        if (j.has("wood")) wood(p.blocks, GsonHelper.getAsString(j, "wood"));
        if (j.has("trees")) wood(p.trees, GsonHelper.getAsString(j, "trees"));
        for (var e : GsonHelper.getAsJsonObject(j, "blocks", new JsonObject()).entrySet()) {
            List<Instead> list = new ArrayList<>();
            if (e.getValue().isJsonArray()) for (JsonElement one : e.getValue().getAsJsonArray()) list.add(instead(one.getAsString()));
            else list.add(instead(e.getValue().getAsString()));
            p.blocks.put(instead(e.getKey()).state.getBlock(), List.copyOf(list));
        }
        for (var e : GsonHelper.getAsJsonObject(j, "hold", new JsonObject()).entrySet()) {
            Block ground = instead(e.getKey()).state.getBlock(), stands = instead(e.getValue().getAsString()).state.getBlock();
            p.hold.put(ground, stands);
            if (p.held.put(stands, ground) != null) throw new IllegalArgumentException(e.getValue() + " stands for two");
        }
        return p;
    }

    /** Each thing made of oak, of this wood. */
    private static void wood(Map<Block, List<Instead>> into, String wood) {
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (!id.getNamespace().equals("minecraft") || !(id.getPath().startsWith("oak_") || id.getPath().startsWith("stripped_oak_"))) continue;
            BuiltInRegistries.BLOCK.getOptional(id.withPath(id.getPath().replace("oak_", wood + "_")))
                    .ifPresent(b -> into.put(BuiltInRegistries.BLOCK.get(id), List.of(new Instead(b.defaultBlockState(), java.util.Set.of()))));
        }
    }

    private static Instead instead(String block) throws CommandSyntaxException {
        var r = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), block, false);
        return new Instead(r.blockState(), java.util.Set.copyOf(r.properties().keySet()));
    }
}
