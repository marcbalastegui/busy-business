package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Whether somebody the mod puts in the world is really missing. A chunk's blocks are there some ticks before its
 * entities: looked for in between, whoever stands there seems gone, and another was brought beside them (Marc's test,
 * 21 Dec: two commanders and three creepy men after dying and coming back).
 */
final class Presence {
    private Presence() {}

    /** Whether the entities of this place are there to be seen. */
    static boolean ready(ServerLevel level, BlockPos at) {
        return level.isLoaded(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)) && level.isPositionEntityTicking(at);
    }

    /** The same for this place, and the chunks up to {@code chunks} away with theirs there, even if nothing moves in them. */
    static boolean ready(ServerLevel level, BlockPos at, int chunks) {
        if (!ready(level, at)) return false;
        for (int x = -chunks; x <= chunks; x++) {
            for (int z = -chunks; z <= chunks; z++) {
                BlockPos p = at.offset(x * 16, 0, z * 16);
                if (!level.isLoaded(p) || !level.areEntitiesLoaded(ChunkPos.asLong(p))) return false;
            }
        }
        return true;
    }

    /** Of several who should be one, the nearest to their place stays; the others, from before, go. */
    static <T extends Entity> Optional<T> only(List<T> found, BlockPos place) {
        Optional<T> one = found.stream().min(Comparator.comparingDouble(e -> e.blockPosition().distSqr(place)));
        for (T e : found) if (e != one.get()) e.discard();
        return one;
    }
}
