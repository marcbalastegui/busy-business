package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * What is not there (DESIGN.md 6, paso 8; Marc, 21 Dec): with visions, a purple villager who stares and is gone when one
 * comes near, or three golems walking in step. They are only on this player's side: the server and the others know
 * nothing of them.
 */
public final class Visions {
    private Visions() {}

    private static final int FIRST = 60, BETWEEN = 160, LASTS = 240;
    private static final double GONE_AT = 5;

    /** Ids of their own, below zero, which the server never gives. */
    private static int nextId = -7_000_000;
    private static ClientLevel world;
    private static final List<LivingEntity> SEEN = new ArrayList<>();
    /** Which way the golems walk; null for the one who stares. */
    private static Vec3 march;
    private static int left, wait = -1, turn;
    private static ResourceLocation purple;

    static boolean is(Entity e) { return e.getId() <= -7_000_000; }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level != world) { // another world: the old one took them with it
            SEEN.clear();
            world = mc.level;
            wait = -1;
        }
        if (mc.level == null || player == null || mc.isPaused()) return;
        if (!player.hasEffect(ModContent.VISIONS)) {
            vanish();
            wait = -1;
            return;
        }
        if (SEEN.isEmpty()) {
            if (wait < 0) wait = FIRST;
            if (wait-- > 0) return;
            if (turn++ % 2 == 0) stare(player);
            else march(player);
            wait = SEEN.isEmpty() ? 20 : BETWEEN + player.getRandom().nextInt(BETWEEN);
            return;
        }
        if (--left <= 0 || SEEN.stream().anyMatch(e -> e.distanceTo(player) < GONE_AT)) {
            vanish();
            return;
        }
        for (LivingEntity e : SEEN) {
            if (march == null) {
                float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - e.getZ(), player.getX() - e.getX())) - 90f;
                face(e, yaw);
                e.setXRot((float) -Math.toDegrees(Math.atan2(player.getEyeY() - e.getEyeY(), Math.sqrt(e.distanceToSqr(player)))));
            } else {
                Vec3 to = e.position().add(march);
                double y = ground(e.getX() + march.x * 4, e.getZ() + march.z * 4);
                e.lerpTo(to.x, e.getY() + Mth.clamp(y - e.getY(), -0.25, 0.25), to.z, yaw(march), 0, 1);
                e.setYHeadRot(yaw(march));
            }
        }
        // In step: all three feet at once.
        if (march != null && left % 14 == 0) sound(SEEN.get(1), SoundEvents.IRON_GOLEM_STEP, 1.4f, 0.6f);
    }

    /** A purple villager a little off to one side, who does not stop looking. */
    private static void stare(LocalPlayer player) {
        double a = Math.toRadians(player.getYRot() + 90 + (player.getRandom().nextBoolean() ? 25 : -25));
        double d = 10 + player.getRandom().nextInt(6);
        march = null;
        if (!appear(EntityType.VILLAGER, player.getX() + Math.cos(a) * d, player.getZ() + Math.sin(a) * d, player)) return;
        sound(SEEN.get(0), SoundEvents.VILLAGER_AMBIENT, 1.5f, 0.4f);
    }

    /** Three golems side by side, crossing in front. */
    private static void march(LocalPlayer player) {
        double a = Math.toRadians(player.getYRot() + 90);
        Vec3 ahead = new Vec3(Math.cos(a), 0, Math.sin(a)), across = new Vec3(-ahead.z, 0, ahead.x);
        if (player.getRandom().nextBoolean()) across = across.scale(-1);
        Vec3 from = player.position().add(ahead.scale(16)).subtract(across.scale(12));
        march = across.scale(0.11);
        for (int i = 0; i < 3; i++) {
            Vec3 at = from.add(ahead.scale(i * 2.5));
            if (!appear(EntityType.IRON_GOLEM, at.x, at.z, player)) {
                vanish();
                return;
            }
            face(SEEN.get(i), yaw(across));
        }
    }

    private static boolean appear(EntityType<? extends LivingEntity> type, double x, double z, LocalPlayer player) {
        double y = ground(x, z);
        LivingEntity e = Math.abs(y - player.getY()) > 8 ? null : type.create(world); // underground they would be on the roof
        if (e == null) return false;
        e.setId(nextId--);
        e.setNoGravity(true);
        e.noPhysics = true;
        e.moveTo(x, y, z, 0, 0);
        world.addEntity(e);
        SEEN.add(e);
        left = LASTS;
        return true;
    }

    private static void vanish() {
        for (LivingEntity e : SEEN) {
            for (int i = 0; i < 12; i++) {
                world.addParticle(ParticleTypes.WITCH, e.getRandomX(0.8), e.getRandomY(), e.getRandomZ(0.8), 0, 0.05, 0);
            }
            world.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        }
        SEEN.clear();
    }

    private static void face(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    private static float yaw(Vec3 way) { return (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f; }

    private static double ground(double x, double z) {
        return world.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
    }

    private static void sound(Entity at, net.minecraft.sounds.SoundEvent what, float volume, float pitch) {
        world.playLocalSound(at.getX(), at.getY(), at.getZ(), what, SoundSource.NEUTRAL, volume, pitch, false);
    }

    /** Minecraft's own villager, in purple: made from whatever texture the player has. */
    static ResourceLocation purple() {
        if (purple != null) return purple;
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation plain = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
        try (var in = mc.getResourceManager().open(plain)) {
            NativeImage image = NativeImage.read(in);
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int c = image.getPixelRGBA(x, y); // alpha, blue, green, red
                    int light = ((c & 255) * 3 + (c >> 8 & 255) * 5 + (c >> 16 & 255) * 2) / 10;
                    int r = Math.min(255, 30 + light * 9 / 10), g = light * 35 / 100, b = Math.min(255, 60 + light * 12 / 10);
                    image.setPixelRGBA(x, y, c & 0xFF000000 | b << 16 | g << 8 | r);
                }
            }
            purple = mc.getTextureManager().register(BusyBusiness.MOD_ID + "_vision", new DynamicTexture(image));
        } catch (java.io.IOException e) {
            purple = plain;
        }
        return purple;
    }
}
