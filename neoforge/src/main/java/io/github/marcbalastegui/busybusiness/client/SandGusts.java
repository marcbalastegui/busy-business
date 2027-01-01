package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.github.marcbalastegui.busybusiness.world.SandGust;
import io.github.marcbalastegui.busybusiness.world.Surge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What a {@link SandGust} looks like (Marc, 1 Jan: no lump, but like the streaks in the air of the storm, only bigger): a bundle
 * of them, longer, thicker and close together, that opens and is gone where it hits. Drawn with the others, in {@link StormSky}.
 */
public final class SandGusts {
    private SandGusts() {}

    private static final int STREAKS = 54, FADES = 9;
    private static final double LONG = 2.6, WIDE = 0.62;

    private record Burst(ClientLevel level, Vec3 at, long since, int seed) {}

    private static final List<Burst> BURSTS = new ArrayList<>();

    public static void burst(Vec3 at, int seed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) BURSTS.add(new Burst(level, at, level.getGameTime(), seed));
    }

    static void draw(BufferBuilder b, ClientLevel level, Vec3 eye, float part, int colour) {
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof SandGust g && g.isAlive()) bundle(b, g.getPosition(part).add(0, g.getBbHeight() / 2, 0).subtract(eye), g.getId(), g.tickCount + part, 0, colour);
        }
        BURSTS.removeIf(x -> x.level != level || level.getGameTime() - x.since >= FADES || level.getGameTime() < x.since);
        for (Burst x : BURSTS) bundle(b, x.at.subtract(eye), x.seed, 0, (level.getGameTime() - x.since + part) / FADES, colour);
    }

    /** @param open from 0, all together, to 1, scattered and gone */
    private static void bundle(BufferBuilder b, Vec3 at, int seed, float time, float open, int colour) {
        double wind = Math.hypot(Surge.WIND_X, Surge.WIND_Z), wx = Surge.WIND_X / wind, wz = Surge.WIND_Z / wind;
        for (int i = 0; i < STREAKS; i++) {
            int m1 = (i * 73428767 + seed * 31 + 11) * 1274126177, m2 = (i * 91278353 + seed * 17 + 5) * 1103515245;
            double r1 = (m1 >>> 8 & 255) / 255.0, r2 = (m1 >>> 16 & 255) / 255.0, r3 = (m2 >>> 8 & 255) / 255.0, r4 = (m2 >>> 16 & 255) / 255.0;
            // Thickest in the middle; the head of it narrower than the tail.
            double along = (r1 - 0.75) * LONG, turn = r2 * Math.PI * 2 + time * 0.12, out = WIDE * r3 * r3 * (0.55 + 0.45 * (0.25 - along / LONG)) + 0.04;
            double side = Math.cos(turn) * out, up = Math.sin(turn) * out;
            if (open > 0) {
                side *= 1 + 3.2 * open;
                up = up * (1 + 2.6 * open) - 0.5 * open * open;
                along += open * (0.4 + 1.6 * r4);
            }
            float x = (float) (at.x + wx * along - wz * side), y = (float) (at.y + up), z = (float) (at.z + wz * along + wx * side);
            double far = Math.sqrt(x * x + y * y + z * z);
            if (far < 0.45) continue;
            float length = (float) ((0.55 + 0.95 * r4) * (1 - 0.6 * open)), thick = (float) (0.016 + 0.03 * r2);
            int alpha = (int) (205 * (0.45 + 0.55 * r1) * (1 - open) * Math.min(1, (far - 0.45) * 1.5));
            float dx = (float) (wx * length), dy = (float) (open * up * 0.5), dz = (float) (wz * length);
            Vector3f across = new Vector3f(dx, dy, dz).cross(x, y, z).normalize(thick);
            if (!across.isFinite() || alpha <= 0) continue;
            b.addVertex(x - dx - across.x, y - dy - across.y, z - dz - across.z).setColor(colour);
            b.addVertex(x - dx + across.x, y - dy + across.y, z - dz + across.z).setColor(colour);
            b.addVertex(x + across.x, y + across.y, z + across.z).setColor(colour | alpha << 24);
            b.addVertex(x - across.x, y - across.y, z - across.z).setColor(colour | alpha << 24);
        }
    }
}
