package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.FloodBlock;
import io.github.marcbalastegui.busybusiness.network.StormPayload;
import io.github.marcbalastegui.busybusiness.world.Surge;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a storm looks like (Marc, 27 Dec: more drops in the sky, waves of some kind): over the game's own rain, sheets of it
 * driven by the wind, a fog that closes in, and on the water in the streets the waves of {@link Surge} with their foam.
 */
public final class StormSky {
    private StormSky() {}

    private static final ResourceLocation RAIN = ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still"), FOAM = ResourceLocation.withDefaultNamespace("block/snow");
    /** Blocks round the player with rain of ours, and with waves; ticks between one look at the water and the next. */
    private static final int RAIN_NEAR = 9, WAVES_NEAR = 30, LOOK_EVERY = 10;
    /** With each level: how far one sees, and how much the rain leans. */
    private static final float[] SEES = {0, 150, 85, 46}, LEANS = {0, 0.12f, 0.35f, 0.6f};
    private static final int MUD = 0x8A7F5C;
    /** Without news for so many ticks, it is over. */
    private static final int STALE = 260;
    private static final float MURKY = 9;

    private static StormPayload now = StormPayload.NONE;
    private static int heard;
    /** How much of it there is, that comes and goes little by little, as of this tick and the one before. */
    private static float rain, before;
    /** The same of the sand in the air; and whether the game has been told that the sky is covered. */
    private static float dust, dustBefore;
    private static boolean covered;
    /** With each level of a sandstorm: from where on nothing is seen, how much is left of the light of day (Marc, 1 Jan: to see less, and a lantern more), the colour of the air, and how many streaks fly by. */
    private static final float[] SEES_SAND = {0, 64, 26, 14}, DIMS = {1, 0.8f, 0.48f, 0.26f};
    private static final int[] AIR = {0xE2C896, 0xE2C896, 0xD0924A, 0x96542A}, GRAIN = {0xE2BE78, 0xE2BE78, 0xE2BE78, 0xD6A05C}, STREAKS = {0, 700, 1500, 2800};
    /** Half the side of the box of air round the player where they are drawn. */
    private static final int STREAKS_NEAR = 14;

    /** One block of water in the street: its corner, how high it is there, and which of its corners must not rise (it would show from the dry side). */
    private record Cell(int x, int z, float y, boolean nw, boolean ne, boolean se, boolean sw) {}

    private static List<Cell> water = List.of();
    /** How much of the noise gets to the player: all of it under the open sky. */
    private static float open = 1;
    /** The water in the streets and the wind with sand, fainter with a roof over one's head. */
    private static final StormSounds.Loop RUNS = new StormSounds.Loop(ModContent.FLOOD_RUNS, () -> now.waves() * 0.2 * open),
            BLOWS = new StormSounds.Loop(ModContent.SAND_BLOWS, () -> dust * 0.3 * open);

    public static void set(StormPayload p) {
        now = p;
        heard = 0;
    }

    // ---------------------------------------------------------------- every tick

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            now = StormPayload.NONE;
            rain = before = dust = dustBefore = 0;
            covered = false;
            water = List.of();
            Surge.client = 0;
            return;
        }
        if (mc.isPaused()) return;
        if (++heard > STALE) now = StormPayload.NONE;
        before = rain;
        rain = Mth.approach(rain, now.rain(), 0.02f);
        dustBefore = dust;
        dust = Mth.approach(dust, now.dust(), 0.012f);
        open = mc.level.canSeeSky(BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition())) ? 1 : 0.35f;
        RUNS.tick(mc);
        BLOWS.tick(mc);
        sand(mc);
        push(mc);
        Surge.client = now.waves();
        if (now.waves() == 0) water = List.of();
        else if (mc.player.tickCount % LOOK_EVERY == 0) look(mc.level, mc.player.blockPosition());
        if (rain < 0.2f) return;
        RandomSource random = mc.level.random;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        boolean out = mc.level.canSeeSky(BlockPos.containing(eye));
        for (int i = 0; i < rain * 22; i++) {
            BlockPos p = BlockPos.containing(eye.x + random.nextInt(29) - 14, 0, eye.z + random.nextInt(29) - 14);
            int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
            if (Math.abs(y - eye.y) < 12) mc.level.addParticle(ParticleTypes.RAIN, p.getX() + random.nextDouble(), y + 0.1, p.getZ() + random.nextDouble(), 0, 0, 0);
        }
        if (mc.player.tickCount % 90 == 0 && now.rain() > 0) { // the wind, lower the worse
            mc.level.playLocalSound(eye.x, eye.y + 4, eye.z, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, (out ? 0.16f : 0.06f) * now.rain(), 0.75f - 0.1f * now.rain() + random.nextFloat() * 0.1f, false);
        }
        waves(mc, random);
    }

    /** What is left of the day in a sandstorm: all of it without one. */
    private static float dims() {
        int n = Mth.clamp(Mth.ceil(dust), 1, 3);
        return Mth.lerp(Mth.clamp(dust - (n - 1), 0, 1), DIMS[n - 1], DIMS[n]);
    }

    /** The light of the sky is dimmed by the sand, and not that of a lamp: {@code lamp} goes from 0 to 15. */
    static void dim(int lamp, org.joml.Vector3f colours) {
        if (dust > 0.02f) colours.mul(Mth.lerp((float) Math.pow(lamp / 15.0, 1.4), dims(), 1));
    }

    /** With each level, how hard the wind pushes whoever is out in it; how much is left of it in the lee of something, and for who crouches. */
    private static final double[] PUSHES = {0, 0.006, 0.017, 0.032};
    private static final double LEE = 0.15, CROUCHED = 0.25, IN_THE_AIR = 0.3;

    /** It pushes the player along, in gusts (Marc, 1 Jan): not under a roof, and hardly behind a wall or a windbreak. */
    private static void push(Minecraft mc) {
        var me = mc.player;
        if (dust < 0.2f || mc.screen != null || me.isSpectator() || me.getAbilities().flying || me.isPassenger() || me.isSleeping() || me.isInWater() || me.onClimbable()
                || !mc.level.canSeeSky(me.blockPosition().above())) return;
        int n = Mth.clamp(Mth.ceil(dust), 1, 3);
        double time = mc.level.getGameTime(), gust = 0.75 + 0.35 * Math.sin(time * 0.045) + 0.3 * Math.sin(time * 0.13 + 1.7);
        double much = Mth.lerp(dust - (n - 1), PUSHES[n - 1], PUSHES[n]) * Math.max(0.15, gust);
        for (int i = 1; i <= 3; i++) {
            BlockPos p = BlockPos.containing(me.getX() - Surge.WIND_X * i, me.getY() + 1, me.getZ() - Surge.WIND_Z * i);
            if (!mc.level.getBlockState(p).getCollisionShape(mc.level, p).isEmpty()) {
                much *= LEE;
                break;
            }
        }
        if (me.isCrouching()) much *= CROUCHED;
        if (!me.onGround()) much *= IN_THE_AIR;
        me.setDeltaMovement(me.getDeltaMovement().add(Surge.WIND_X * much, 0, Surge.WIND_Z * much));
    }

    /** The wind of a sandstorm, and no sun to be seen through it. */
    private static void sand(Minecraft mc) {
        if (dust > 0 || covered) {
            covered = dust > 0;
            mc.level.setRainLevel(Math.max(now.rain() > 0 ? 1 : 0, Math.min(1, dust * 0.8f)));
        }
        if (dust < 0.2f) return;
        RandomSource random = mc.level.random;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        // Off the ground, where there is sand to blow.
        for (int i = 0; i < dust * 5; i++) {
            BlockPos p = BlockPos.containing(eye.x + random.nextInt(33) - 16, 0, eye.z + random.nextInt(33) - 16);
            int y = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ());
            BlockState s = mc.level.getBlockState(p.atY(y - 1));
            if (Math.abs(y - eye.y) > 10 || !s.is(ModContent.DRIFT.get()) && !s.is(net.minecraft.tags.BlockTags.SAND)) continue;
            mc.level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.SAND.defaultBlockState()),
                    p.getX() + random.nextDouble(), y + 0.1, p.getZ() + random.nextDouble(), Surge.WIND_X * 0.3, 0.12, Surge.WIND_Z * 0.3);
        }
    }

    /** Foam where one breaks, and its noise when it gets to the player. */
    private static void waves(Minecraft mc, RandomSource random) {
        if (now.waves() < 2 || water.isEmpty()) return;
        double time = mc.level.getGameTime();
        for (int i = 0; i < 60 * now.waves(); i++) {
            Cell c = water.get(random.nextInt(water.size()));
            double x = c.x + random.nextDouble(), z = c.z + random.nextDouble();
            if (Surge.crest(x, z, time) < 0.5) continue;
            double y = c.y + Surge.height(x, z, time, now.waves());
            mc.level.addParticle(ParticleTypes.SPLASH, x, y, z, Surge.WIND_X * 0.3, 0.2, Surge.WIND_Z * 0.3);
            if (now.waves() == 3 && random.nextInt(5) == 0) mc.level.addParticle(ParticleTypes.POOF, x, y + 0.1, z, Surge.WIND_X * 0.12, 0.05, Surge.WIND_Z * 0.12);
        }
        Vec3 me = mc.player.position();
        if (Surge.crest(me.x, me.z, time) >= 0.3 && Surge.crest(me.x, me.z, time - 1) < 0.3) {
            mc.level.playLocalSound(me.x, me.y, me.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.WEATHER, 0.22f * now.waves(), 0.55f + random.nextFloat() * 0.15f, false);
        }
    }

    private static void look(ClientLevel level, BlockPos at) {
        int n = 2 * WAVES_NEAR + 3;
        float[][] high = new float[n][n]; // the top of the water, or: 0 open and dry, -1 a wall
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = at.getX() - WAVES_NEAR - 1 + i, z = at.getZ() - WAVES_NEAR - 1 + k;
                for (int y = now.street() + 2; y >= now.street() - 7; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    if (!s.is(ModContent.FLOOD.get()) && s.getFluidState().is(FluidTags.WATER)) { // in a slab, or a pond
                        high[i][k] = y + 14 / 16f;
                        break;
                    }
                    if (s.is(ModContent.FLOOD.get())) {
                        high[i][k] = y + switch (s.getValue(FloodBlock.DEPTH)) { case 1 -> 4; case 2 -> 9; case 3 -> 14; default -> 16; } / 16f;
                        break;
                    }
                    if (y <= now.street() + 1 && s.blocksMotion()) {
                        high[i][k] = Float.NEGATIVE_INFINITY;
                        break;
                    }
                }
            }
        }
        List<Cell> out = new ArrayList<>();
        for (int i = 1; i < n - 1; i++) {
            for (int k = 1; k < n - 1; k++) {
                float y = high[i][k];
                if (y == 0 || y == Float.NEGATIVE_INFINITY) continue;
                out.add(new Cell(at.getX() - WAVES_NEAR - 1 + i, at.getZ() - WAVES_NEAR - 1 + k, y,
                        still(high, i, k), still(high, i + 1, k), still(high, i + 1, k + 1), still(high, i, k + 1)));
            }
        }
        water = out;
    }

    /** Whether the game's water has to look like the flood's here: that of the streets, not that of a well or the sea. */
    public static boolean isMuddy(BlockAndTintGetter level, BlockPos p) {
        if (now.waves() == 0) return level.getBlockState(p).is(ModContent.FLOOD.get());
        BlockState s = level.getBlockState(p);
        return s.is(ModContent.FLOOD.get()) || p.getY() >= now.street() - 7 && p.getY() <= now.street() + 1
                && s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED);
    }

    public static int mud() { return MUD; }

    /** Whether the corner before this block, to the north and west, touches open dry ground. */
    private static boolean still(float[][] high, int i, int k) {
        return high[i][k] == 0 || high[i - 1][k] == 0 || high[i][k - 1] == 0 || high[i - 1][k - 1] == 0;
    }

    // ---------------------------------------------------------------- drawn

    public static void onRenderLevel(RenderLevelStageEvent event) {
        boolean waves = event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && !water.isEmpty();
        boolean drops = event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && rain > 0.05f;
        boolean sand = event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && dust > 0.05f;
        if (!waves && !drops && !sand) return;
        float part = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (waves) drawWaves(event.getCamera(), part);
        if (drops) drawRain(event.getCamera(), part);
        if (sand) drawSand(event.getCamera(), part);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void draw(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static float light(ClientLevel level, float part) { return 0.25f + 0.6f * level.getSkyDarken(part); }

    /** How much of the day there is, whatever covers the sun: 0 at night, 1 by day. */
    private static float day(ClientLevel level, float part) { return Mth.clamp(Mth.cos(level.getTimeOfDay(part) * Mth.TWO_PI) * 2 + 0.5f, 0, 1); }

    private static void drawWaves(Camera camera, float part) {
        Minecraft mc = Minecraft.getInstance();
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        Vec3 eye = camera.getPosition();
        double time = mc.level.getGameTime() + (double) part;
        float light = light(mc.level, part);
        for (boolean foam : new boolean[] {false, true}) sheet(mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(foam ? FOAM : WATER), eye, time, light, foam);
    }

    /** The whole of the water, or the foam over it. */
    private static void sheet(TextureAtlasSprite sprite, Vec3 eye, double time, float light, boolean foam) {
        if (foam && now.waves() < 2) return;
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Cell c : water) {
            double far = Math.max(Math.abs(c.x + 0.5 - eye.x), Math.abs(c.z + 0.5 - eye.z));
            float seen = (float) Mth.clamp((WAVES_NEAR - far) / 6, 0, 1);
            if (seen == 0 || foam && Surge.crest(c.x + 0.5, c.z + 0.5, time) < 0.2) continue;
            corner(b, c, eye, c.x, c.z, c.nw, time, light, seen, foam, sprite.getU0(), sprite.getV0());
            corner(b, c, eye, c.x, c.z + 1, c.sw, time, light, seen, foam, sprite.getU0(), sprite.getV1());
            corner(b, c, eye, c.x + 1, c.z + 1, c.se, time, light, seen, foam, sprite.getU1(), sprite.getV1());
            corner(b, c, eye, c.x + 1, c.z, c.ne, time, light, seen, foam, sprite.getU1(), sprite.getV0());
        }
        draw(b);
    }

    private static void corner(BufferBuilder b, Cell c, Vec3 eye, int x, int z, boolean still, double time, float light, float seen, boolean white, float u, float v) {
        double up = still ? 0 : Surge.height(x, z, time, now.waves()) * seen, crest = still ? 0 : Surge.crest(x, z, time);
        // In streaks: thick on top of it, and torn to shreds down its back.
        int mix = (x * 73428767 ^ z * 91278353) * 1274126177;
        double torn = (mix >>> 8 & 255) / 255.0, front = crest - Surge.crest(x, z, time - 5);
        float foam = (float) Mth.clamp((crest - 0.33 - 0.32 * torn + front * 0.7) * 2.2, 0, 1) * (0.55f + 0.45f * (float) torn);
        // Lighter the higher it is: the crest catches what light there is.
        float lit = Math.min(1, light * (float) (1 + 0.7 * crest));
        int colour = 0, alpha = (int) ((white ? 225 * foam : 185) * seen), shade = (int) (255 * Math.min(1, light * 1.35f));
        for (int shift = 16; shift >= 0; shift -= 8) colour = colour << 8 | (white ? shade : (int) ((MUD >> shift & 255) * lit));
        b.addVertex((float) (x - eye.x), (float) (c.y + (white ? 0.04 : 0.02) + up - eye.y), (float) (z - eye.z)).setUv(u, v).setColor(colour | alpha << 24);
    }

    /** Streaks along the wind, each always on the same line, through a box of air that goes with the player. */
    private static void drawSand(Camera camera, float part) {
        Minecraft mc = Minecraft.getInstance();
        float much = Mth.lerp(part, dustBefore, dust), light = (0.35f + 0.65f * mc.level.getSkyDarken(part)) * (0.4f + 0.6f * dims());
        int worse = Mth.clamp(Mth.ceil(much), 1, 3), side = 2 * STREAKS_NEAR;
        Vec3 eye = camera.getPosition();
        double time = mc.level.getGameTime() % 24000 + (double) part;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int grain = GRAIN[worse], colour = 0, lighter = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            colour = colour << 8 | (int) ((grain >> shift & 255) * light);
            lighter = lighter << 8 | (int) Math.min(255, (grain >> shift & 255) * light * 1.25f);
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = (int) (STREAKS[worse] * Math.min(1, much - worse + 1.4f));
        for (int i = 0; i < n; i++) {
            int m1 = (i * 73428767 + 11) * 1274126177, m2 = (i * 91278353 + 5) * 1103515245, m3 = (i * 418711 + 3) * 1274126177;
            double speed = 0.35 + (m3 >>> 8 & 255) / 255.0 * 0.4 + 0.18 * worse;
            double x = Mth.positiveModulo((m1 >>> 8 & 0xFFFF) / 65536.0 * side + time * speed * Surge.WIND_X - eye.x, side) - STREAKS_NEAR;
            double z = Mth.positiveModulo((m2 >>> 8 & 0xFFFF) / 65536.0 * side + time * speed * Surge.WIND_Z - eye.z, side) - STREAKS_NEAR;
            double y = Mth.positiveModulo((m3 >>> 16 & 0x7FFF) / 32768.0 * 12 - time * 0.03 + Math.sin(time * 0.07 + i) * 0.2 - eye.y, 12) - 4;
            double far = Math.sqrt(x * x + y * y + z * z);
            if (far < 0.8 || far > STREAKS_NEAR) continue;
            p.set(eye.x + x, eye.y + y, eye.z + z);
            if (p.getY() < mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ())) continue;
            float length = (0.3f + (m2 >>> 4 & 15) / 15f * 0.5f) * (0.5f + 0.5f * worse), thick = 0.012f + (m1 >>> 4 & 15) / 15f * 0.014f;
            int alpha = (int) (150 * Math.min(1, much) * (1 - far / STREAKS_NEAR * 0.6));
            // From nothing at its tail to all of it at the head; flat to whoever looks.
            float dx = (float) Surge.WIND_X * length, dz = (float) Surge.WIND_Z * length;
            var up = new org.joml.Vector3f(dx, -0.05f * length, dz).cross((float) x, (float) y, (float) z).normalize(thick);
            if (!up.isFinite()) continue;
            float px = (float) x, py = (float) y, pz = (float) z;
            b.addVertex(px - dx - up.x, py + 0.05f * length - up.y, pz - dz - up.z).setColor(colour);
            b.addVertex(px - dx + up.x, py + 0.05f * length + up.y, pz - dz + up.z).setColor(colour);
            b.addVertex(px + up.x, py + up.y, pz + up.z).setColor(colour | alpha << 24);
            b.addVertex(px - up.x, py - up.y, pz - up.z).setColor(colour | alpha << 24);
        }
        SandGusts.draw(b, mc.level, eye, part, lighter);
        draw(b);
    }

    private static void drawRain(Camera camera, float part) {
        Minecraft mc = Minecraft.getInstance();
        float much = Mth.lerp(part, before, rain);
        int worse = Mth.clamp(Mth.ceil(much), 1, 3), sheets = worse + 1;
        float lean = LEANS[worse] * Math.min(1, much), light = light(mc.level, part);
        RenderSystem.setShaderTexture(0, RAIN);
        Vec3 eye = camera.getPosition();
        int ex = Mth.floor(eye.x), ez = Mth.floor(eye.z);
        float time = mc.level.getGameTime() % 24000 + part;
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int shade = (int) (200 * light + 40), colour = shade - 20 << 16 | shade - 8 << 8 | shade;
        for (int x = ex - RAIN_NEAR; x <= ex + RAIN_NEAR; x++) {
            for (int z = ez - RAIN_NEAR; z <= ez + RAIN_NEAR; z++) {
                int ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                double low = Math.max(ground, eye.y - 8), high = Math.max(ground, eye.y + 11);
                if (high - low < 0.5) continue;
                for (int s = 0; s < sheets; s++) {
                    int mix = x * 3121 + z * 45238971 + s * 418711;
                    mix = mix * mix * 7919 + mix;
                    float dx = (mix >> 4 & 15) / 15f, dz = (mix >> 8 & 15) / 15f, speed = 0.09f + (mix >> 12 & 7) * 0.008f + worse * 0.012f, shift = (mix >> 16 & 31) / 31f;
                    double px = x + dx - eye.x, pz = z + dz - eye.z, far = Math.sqrt(px * px + pz * pz);
                    if (far > RAIN_NEAR || far < 0.6) continue;
                    float alpha = (float) (1 - far * far / (RAIN_NEAR * RAIN_NEAR)) * 0.55f * Math.min(1, much);
                    int c = (int) (alpha * 255) << 24 | colour;
                    // Across the way it is looked at, as the game's; the top of it is where the wind brings it from.
                    float ax = (float) (-pz / far * 0.5), az = (float) (px / far * 0.5), h = (float) (high - low);
                    float ox = (float) (-Surge.WIND_X * lean * h), oz = (float) (-Surge.WIND_Z * lean * h);
                    float y0 = (float) (low - eye.y), y1 = (float) (high - eye.y), v = -time * speed + shift, v1 = v - h * 0.25f;
                    float u = (mix >> 20 & 3) * 0.25f;
                    b.addVertex((float) px + ox - ax, y1, (float) pz + oz - az).setUv(u, v1).setColor(c);
                    b.addVertex((float) px + ox + ax, y1, (float) pz + oz + az).setUv(u + 1, v1).setColor(c);
                    b.addVertex((float) px + ax, y0, (float) pz + az).setUv(u + 1, v).setColor(c);
                    b.addVertex((float) px - ax, y0, (float) pz - az).setUv(u, v).setColor(c);
                }
            }
        }
        draw(b);
    }

    // ---------------------------------------------------------------- the air

    public static void fog(ViewportEvent.RenderFog event) {
        float much = Mth.lerp((float) event.getPartialTick(), before, rain);
        if (now.waves() > 0 && event.getType() == FogType.WATER) { // under it one sees no further than this
            event.setNearPlaneDistance(0);
            event.setFarPlaneDistance(MURKY);
            event.setCanceled(true);
            return;
        }
        float sand = Mth.lerp((float) event.getPartialTick(), dustBefore, dust);
        if (sand > 0.02f && event.getType() == FogType.NONE) {
            boolean sky = event.getMode() == FogRenderer.FogMode.FOG_SKY;
            int n = Mth.clamp(Mth.ceil(sand), 1, 3);
            float all = event.getFarPlaneDistance(), from = n == 1 ? Math.max(all, SEES_SAND[1]) : SEES_SAND[n - 1], to = Math.min(all, Mth.lerp(sand - (n - 1), from, SEES_SAND[n]));
            // The sky is as much the colour of the air as the end of the street.
            event.setFarPlaneDistance(sky ? Mth.lerp(Math.min(1, sand), all, 6) : to);
            event.setNearPlaneDistance(sky ? 0 : Math.min(event.getNearPlaneDistance(), n == 1 ? to * 0.1f : 0));
            event.setCanceled(true);
            return;
        }
        if (much < 0.02f || event.getType() != FogType.NONE || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        int worse = Mth.clamp(Mth.ceil(much), 1, 3);
        float from = worse == 1 ? event.getFarPlaneDistance() : SEES[worse - 1], far = Math.min(event.getFarPlaneDistance(), Mth.lerp(much - (worse - 1), from, SEES[worse]));
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.12f));
        event.setCanceled(true);
    }

    public static void colour(ViewportEvent.ComputeFogColor event) {
        if (now.waves() > 0 && event.getCamera().getFluidInCamera() == FogType.WATER) {
            float light = light((ClientLevel) event.getCamera().getEntity().level(), (float) event.getPartialTick()) * 0.6f;
            event.setRed((MUD >> 16 & 255) / 255f * light);
            event.setGreen((MUD >> 8 & 255) / 255f * light);
            event.setBlue((MUD & 255) / 255f * light);
            return;
        }
        if (dust > 0.02f && event.getCamera().getFluidInCamera() == FogType.NONE) {
            float sand = Mth.lerp((float) event.getPartialTick(), dustBefore, dust), light = (0.06f + 0.94f * day((ClientLevel) event.getCamera().getEntity().level(), (float) event.getPartialTick())) * (0.25f + 0.75f * dims());
            int n = Mth.clamp(Mth.ceil(sand), 1, 3), from = AIR[n - 1], to = AIR[n];
            float in = sand - (n - 1), all = Math.min(1, sand);
            event.setRed(Mth.lerp(all, event.getRed(), Mth.lerp(in, from >> 16 & 255, to >> 16 & 255) / 255f * light));
            event.setGreen(Mth.lerp(all, event.getGreen(), Mth.lerp(in, from >> 8 & 255, to >> 8 & 255) / 255f * light));
            event.setBlue(Mth.lerp(all, event.getBlue(), Mth.lerp(in, from & 255, to & 255) / 255f * light));
            return;
        }
        if (rain < 0.02f || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        ClientLevel level = (ClientLevel) event.getCamera().getEntity().level();
        float much = Math.min(1, rain / 3), light = light(level, (float) event.getPartialTick());
        // Lightning: the whole of the air lights up, unless the player has asked the game for no flashes.
        if (level.getSkyFlashTime() > 0 && !Minecraft.getInstance().options.hideLightningFlash().get()) light = 1.5f;
        event.setRed(Mth.lerp(much, event.getRed(), 0.40f * light));
        event.setGreen(Mth.lerp(much, event.getGreen(), 0.43f * light));
        event.setBlue(Mth.lerp(much, event.getBlue(), 0.46f * light));
    }
}
