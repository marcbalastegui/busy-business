package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Boundary stones show the land they mark (asked by Marc on 13 Dec, DESIGN.md 4.7): while a player holds a
 * boundary stone, each rectangle of their stones is drawn on the ground with green dust if the mayor would sell it,
 * red if not, with the beds, workstations or bell in the way marked in red. The line over the hotbar says why.
 * <p>
 * Only the player holding the stone sees it (the dust is sent to that player alone). Everything is worked out on the
 * server, with the same checks the mayor uses, so what is green is what can be bought.
 */
public final class StoneMarks {
    private StoneMarks() {}

    /** How often the marks are drawn, in ticks (the dust lasts about a second). */
    private static final int EVERY = 10;
    /** Rectangles with a corner further than this from the player are not drawn. */
    private static final int REACH = 64;
    private static final LandTuning LAND = LandTuning.defaults();
    private static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(0.2f, 0.9f, 0.2f), 1.2f);
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.95f, 0.15f, 0.1f), 1.2f);

    /**
     * One marked rectangle {x1, z1, x2, z2}: why the mayor would not sell it (a key under
     * "busybusiness.town_hall.why.", or "far" with no village near), or null if he would, and what is in the way.
     */
    public record Mark(int[] rect, String why, List<BlockPos> obstacles) {
        public boolean ok() { return why == null; }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % EVERY != 0) return;
        if (!player.getMainHandItem().is(ModContent.BOUNDARY_STONE.asItem())
                && !player.getOffhandItem().is(ModContent.BOUNDARY_STONE.asItem())) return;
        ServerLevel level = player.serverLevel();
        List<Mark> marks = marks(level, player.getUUID(), player.blockPosition());
        for (Mark m : marks) draw(level, player, m);
        if (!marks.isEmpty()) player.displayClientMessage(summary(marks.get(0), marks.size()), true);
    }

    /** The player's marked rectangles near {@code near}, nearest first. */
    public static List<Mark> marks(ServerLevel level, UUID owner, BlockPos near) {
        ShopWorld world = ShopWorld.get(level);
        List<BlockPos> mine = world.stones.entrySet().stream()
                .filter(e -> e.getValue().equals(owner) && Math.abs(e.getKey().getX() - near.getX()) <= REACH
                        && Math.abs(e.getKey().getZ() - near.getZ()) <= REACH)
                .map(java.util.Map.Entry::getKey).toList();
        List<Mark> out = new ArrayList<>();
        for (int[] r : TownHallService.rectangles(mine)) {
            ShopWorld.VillageEntry v = villageFor(world, r);
            if (v == null) {
                out.add(new Mark(r, "far", List.of()));
                continue;
            }
            var company = v.agency == null ? java.util.Optional.<UUID>empty()
                    : v.agency.companyOf(owner).map(c -> c.id());
            if (company.isPresent() && TownHallService.holds(v.townHall, company.get(), r)) continue; // already theirs
            String why = TownHallService.whyNot(level, v.townHall, r);
            out.add(new Mark(r, why, "houses".equals(why) ? TownHallService.obstaclesIn(level, r) : List.of()));
        }
        out.sort(java.util.Comparator.comparingDouble(m -> distance(m.rect(), near)));
        return out;
    }

    /** The village whose mayor deals with this land: all four corners within the stones' reach of its bell. */
    private static ShopWorld.VillageEntry villageFor(ShopWorld world, int[] r) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            int range = TownHallService.STONE_RANGE;
            if (Math.abs(r[0] - v.bell.getX()) <= range && Math.abs(r[2] - v.bell.getX()) <= range
                    && Math.abs(r[1] - v.bell.getZ()) <= range && Math.abs(r[3] - v.bell.getZ()) <= range) {
                return v;
            }
        }
        return null;
    }

    private static double distance(int[] r, BlockPos p) {
        double dx = Math.max(0, Math.max(r[0] - p.getX(), p.getX() - r[2]));
        double dz = Math.max(0, Math.max(r[1] - p.getZ(), p.getZ() - r[3]));
        return dx * dx + dz * dz;
    }

    /** Dust along the edges of the rectangle, on the ground, one puff per block; a column over each obstacle. */
    private static void draw(ServerLevel level, ServerPlayer player, Mark m) {
        DustParticleOptions dust = m.ok() ? GREEN : RED;
        int[] r = m.rect();
        for (int x = r[0]; x <= r[2]; x++) {
            puff(level, player, dust, x, r[1]);
            puff(level, player, dust, x, r[3]);
        }
        for (int z = r[1] + 1; z < r[3]; z++) {
            puff(level, player, dust, r[0], z);
            puff(level, player, dust, r[2], z);
        }
        for (BlockPos p : m.obstacles()) {
            for (int dy = 1; dy <= 3; dy++) {
                level.sendParticles(player, RED, true, p.getX() + 0.5, p.getY() + dy * 0.5, p.getZ() + 0.5,
                        2, 0.15, 0.1, 0.15, 0);
            }
        }
    }

    private static void puff(ServerLevel level, ServerPlayer player, DustParticleOptions dust, int x, int z) {
        if (!level.isLoaded(new BlockPos(x, 0, z))) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        level.sendParticles(player, dust, true, x + 0.5, y + 0.2, z + 0.5, 1, 0, 0, 0, 0);
    }

    /** The line over the hotbar: the nearest rectangle's size and whether it can be bought. */
    static Component summary(Mark m, int count) {
        int[] r = m.rect();
        int w = r[2] - r[0] + 1, d = r[3] - r[1] + 1;
        Component why = m.ok() ? Component.translatable("busybusiness.stones.ok")
                : Component.translatable("busybusiness.stones.why." + m.why(), LAND.minSide(), LAND.maxSide());
        return Component.translatable(count > 1 ? "busybusiness.stones.summary_more" : "busybusiness.stones.summary",
                        w, d, why, count - 1)
                .withStyle(m.ok() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED);
    }
}
