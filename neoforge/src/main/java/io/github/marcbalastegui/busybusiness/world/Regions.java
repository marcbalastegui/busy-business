package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.Names;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * The villages of the world as a region (DESIGN.md 6, "Entre aldeas"; the rules are in core's Region): each living
 * village is a member, by its bell, and its mornings and evenings go through the region.
 */
public final class Regions {
    private Regions() {}

    /** Off only in the game tests, whose villages would otherwise be neighbours of each other. */
    public static boolean enabled = true;

    static String id(ShopWorld.VillageEntry v) { return Long.toString(v.bell.asLong()); }

    /** The village's own name, in the style of its biome; always the same for the same bell. */
    public static String name(ShopWorld.VillageEntry v) {
        if (v.placeName != null) return v.placeName;
        return Names.place(v.life == null ? Names.PLAINS : v.life.culture(), v.bell.asLong() * 31 + 7);
    }

    /** A village by its name and where to stand there: over its bell, or on the ground if it is only heard of. */
    public record NamedPlace(String name, BlockPos at, boolean visited) {}

    /** Every village of this world that is known or heard of. */
    public static java.util.List<NamedPlace> places(ServerLevel level) {
        ShopWorld world = ShopWorld.get(level);
        java.util.List<NamedPlace> out = new java.util.ArrayList<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) if (v.life != null) out.add(new NamedPlace(name(v), v.bell.above(), true));
        var chunks = level.getChunkSource();
        world.far.values().forEach(f -> out.add(new NamedPlace(f.name(), new BlockPos(f.x(), chunks.getGenerator().getBaseHeight(
                f.x(), f.z(), net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level,
                chunks.randomState()), f.z()), false)));
        return out;
    }

    /** The tribe keeps to itself: no family comes nor goes, and nobody buys food from it (a proposal). */
    static void join(ShopWorld world, ShopWorld.VillageEntry v) {
        if (enabled && v.life != null && !v.life.isTribe()) world.region.join(id(v), name(v), v.bell.getX(), v.bell.getZ(), v.life);
    }

    /** Before the village's morning: who arrives, what is said of the player, the neighbours' food. */
    static void morning(ServerLevel level, ShopWorld.VillageEntry v, int today) {
        Lives.record(v, ShopWorld.get(level).region.beforeMorning(id(v), today), today);
    }

    /** The whole village leaves today, in a column; how many grown-ups go. */
    public static int exodus(ServerLevel level, ShopWorld.VillageEntry v, String cause) {
        int today = ShopService.today(v);
        var events = v.life.exodus(today, cause);
        Lives.record(v, events, today);
        ShopWorld.get(level).setDirty();
        return (int) events.stream().filter(e -> e.kind() == io.github.marcbalastegui.busybusiness.core.life.LifeEvent.Kind.LEFT).count();
    }

    static void evening(ServerLevel level, ShopWorld.VillageEntry v, int today) {
        ShopWorld.get(level).region.afterEvening(id(v), today);
    }
}
