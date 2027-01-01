package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import io.github.marcbalastegui.busybusiness.world.Sack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import static io.github.marcbalastegui.busybusiness.world.Angling.*;

/**
 * What is seen of the fishermen besides their arms: the line and its float, the fish that comes out with it, and the sack, which is
 * on the floor by them, or over the cask. The fish is Minecraft's cod, as big as in the sea.
 */
final class FishingView {
    private FishingView() {}

    private static final ResourceLocation FLOAT = ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");
    private static final ResourceLocation COD = ResourceLocation.withDefaultNamespace("textures/entity/fish/cod.png");
    /** How far out the float falls, and nearer where there is no water there; and how near they pull it, of that. */
    private static final double[] FAR = {4.5, 3.5, 2.5};
    private static final double PULLED = 0.75;
    /** How far the sack is from them. */
    private static final float SACK = 0.8f;
    /** They turn to it this fast. */
    private static final float TURNS = 9;
    private static ModelPart cod;

    static void reload() { cod = null; }

    private static boolean isOurs(Villager v, Gesture g) {
        return switch (g) {
            case CAST, FISH, REEL, STOW, EMPTY -> true;
            case KNEAD -> GestureModel.item(v).is(Items.COD);
            case null, default -> false;
        };
    }

    // ---------------------------------------------------------------- where things are

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** From 0 to 1 at its middle and back. */
    static float bend(float t, float middle, float whole) { return t < middle ? smooth(t / middle) : smooth((whole - t) / (whole - middle)); }

    /** How far round to the sack at their left they are, in degrees: with the body and the head. */
    static float turned(Villager v, float part) {
        if (GestureModel.of(v) != Gesture.STOW) return 0;
        float t = GestureModel.since(v) + part;
        return -90 * Math.min(smooth(t / TURNS), smooth((STOW - t) / TURNS));
    }

    private static Vec3 ahead(Villager v) {
        float yaw = v.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    /** Where the float lies, or null if there is no water before them. */
    private static Vec3 water(Villager v) {
        Vec3 to = ahead(v);
        for (double far : FAR) {
            Vec3 at = v.position().add(to.scale(far));
            for (int down = 0; down < 5; down++) {
                BlockPos p = BlockPos.containing(at).below(down);
                var s = v.level().getBlockState(p);
                if (!s.getFluidState().isEmpty() && s.getCollisionShape(v.level(), p).isEmpty()) return new Vec3(at.x, p.getY() + 0.9, at.z);
                if (!s.isAir()) break;
            }
        }
        return null;
    }

    private static Vec3 flight(Vec3 from, Vec3 to, float k, double high) { return from.lerp(to, k).add(0, high * 4 * k * (1 - k), 0); }

    /** Where the end of the line is, or null if there is no line to be seen. */
    private static Vec3 end(Gesture g, float t, boolean fish, Vec3 tip, Vec3 hand, Vec3 water, Vec3 man) {
        Vec3 loose = tip.add(0, -0.45, 0);
        if (water == null) return loose;
        float bob = 0.03f * Mth.sin(t * 0.13f);
        return switch (g) {
            case CAST -> t < RELEASE ? loose : t < LANDS ? flight(loose, water, (t - RELEASE) / (LANDS - RELEASE), 0.9) : water.add(0, -0.12 * bend(t - LANDS, 1, 4), 0);
            case FISH -> water.add(0, bob, 0);
            case REEL -> {
                if (t < STRIKE) yield water.add(0, -0.28 * Math.abs(Mth.sin(t * Mth.PI / 5)), 0);
                Vec3 near = man.lerp(new Vec3(water.x, man.y, water.z), PULLED);
                near = new Vec3(near.x, water.y, near.z);
                if (t < OUT) { // it fights: to one side and the other
                    float k = (t - STRIKE) / (OUT - STRIKE);
                    Vec3 along = water.subtract(near).normalize();
                    double side = (fish ? 0.45 : 0.05) * Mth.sin(t * 0.45f) * (1 - k);
                    yield water.lerp(near, k).add(-along.z * side, -0.05, along.x * side);
                }
                yield fish ? t < HAND ? flight(near, hand, (t - OUT) / (HAND - OUT), 0.5) : hand : t < HAND ? flight(near, loose, (t - OUT) / (HAND - OUT), 0.3) : loose;
            }
            case STOW -> t < PUTS ? hand : null;
            default -> null;
        };
    }

    // ---------------------------------------------------------------- drawn

    /** In the place of whatever else is held. False if this is not a fisherman at work. */
    static boolean draw(Villager v, GestureModel model, PoseStack pose, MultiBufferSource buffers, int light, float part) {
        Gesture g = GestureModel.of(v);
        boolean rod = v.getMainHandItem().is(Items.FISHING_ROD);
        if (rod && g == Gesture.CARRY) rod(v, model.leftArm, true, pose, buffers, light);
        if (!isOurs(v, g)) return false;
        float t = GestureModel.since(v) + part;
        boolean fish = GestureModel.item(v).is(Items.COD);
        Sack sack = GestureModel.sack(v);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 man = v.getPosition(part);

        // The sack on the floor, out of their way at the left: it does not turn with them.
        if (g != Gesture.EMPTY) {
            Vec3 to = ahead(v), at = man.add(to.z * SACK, low(sack), -to.x * SACK).subtract(eye);
            PoseStack there = new PoseStack();
            there.translate(at.x, at.y, at.z);
            there.mulPose(Axis.YP.rotationDegrees(-v.getYRot()));
            there.mulPose(Axis.XP.rotationDegrees(90));
            Props.draw(Props.sack(sack), there, buffers, light);
        } else over(pose, buffers, light, t, sack);

        if (g == Gesture.KNEAD) { // the one he salts, and the next
            for (int i = 0; i < 2; i++) {
                pose.pushPose();
                pose.translate(i == 0 ? 0 : 0.42f, 0.5f - 0.06f, -0.9f);
                pose.mulPose(Axis.YP.rotationDegrees(i == 0 ? 90 : 65));
                cod(pose, buffers, light);
                pose.popPose();
            }
            return true;
        }
        Vec3 hand = null;
        if (g == Gesture.REEL || g == Gesture.STOW) {
            pose.pushPose();
            model.leftArm.translateAndRotate(pose);
            pose.translate(1 / 16f, 11 / 16f, 0);
            hand = point(pose);
            // By the mouth, and it still moves.
            if (fish && (g == Gesture.STOW ? t < PUTS : t >= HAND)) hanging(hand, v, 20 * Mth.sin(t * 1.3f), buffers, light);
            pose.popPose();
        }
        if (!rod) return true;
        boolean busy = g == Gesture.EMPTY;
        Vec3 tip = rod(v, busy ? model.leftArm : model.rightArm, busy, pose, buffers, light);
        if (busy || g == Gesture.STOW && t >= PUTS) return true; // the line is wound up
        Vec3 water = water(v);
        Vec3 end = end(g, t, fish, tip, hand, water == null ? null : water.subtract(eye), man.subtract(eye));
        if (end == null) return true;
        boolean held = g == Gesture.STOW || g == Gesture.REEL && fish && t >= HAND;
        boolean slack = g == Gesture.FISH || g == Gesture.CAST && t >= RELEASE;
        line(tip, end, slack ? 0.35f : 0, buffers);
        if (g == Gesture.REEL && fish && t >= OUT && t < HAND) hanging(end, v, 25 * Mth.sin(t * 1.6f), buffers, light);
        else if (!held) bobber(end, buffers, light);
        return true;
    }

    /** From its middle to the floor, when it stands. */
    private static float low(Sack s) {
        return switch (s) {
            case SMALL -> 1 / 16f;
            case USUAL -> 5 / 16f;
            case LARGE -> 9 / 16f;
        };
    }

    /** Off the shoulder, mouth down over the cask, the fish out of it one by one, and back. */
    private static void over(PoseStack pose, MultiBufferSource buffers, int light, float t, Sack sack) {
        float k = Math.min(smooth(t / TIPS), smooth((EMPTY - t) / (EMPTY - EMPTIED)));
        pose.pushPose();
        pose.translate(Mth.lerp(k, -0.47f, 0), Mth.lerp(k, -0.17f, 0.02f), Mth.lerp(k, 0.12f, -0.68f));
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-62 * k + (t > FALLS && t < EMPTIED ? 5 * Mth.sin(t * 1.4f) : 0)));
        Props.draw(Props.sack(t < EMPTIED ? sack : Sack.SMALL), pose, buffers, light);
        pose.popPose();
        for (int i = 0; i < FISH; i++) {
            float falls = (t - FALLS - i * EACH) / 7;
            if (falls < 0 || falls > 1) continue;
            pose.pushPose();
            pose.translate(0.06f * (i % 2 == 0 ? 1 : -1), 0.25f + 0.5f * falls * falls, -0.92f - 0.08f * falls);
            pose.mulPose(Axis.XP.rotationDegrees(70 + 20 * i));
            cod(pose, buffers, light);
            pose.popPose();
        }
    }

    /** The rod, in this hand. Where its tip is, from the eye of who looks. */
    private static Vec3 rod(Villager v, ModelPart arm, boolean left, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack rod = v.getMainHandItem();
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        var how = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(left ? -0.0625f : 0.0625f, 0.125f, -0.625f);
        items.renderStatic(v, rod, how, left, pose, buffers, v.level(), light, OverlayTexture.NO_OVERLAY, v.getId());
        items.getModel(rod, v.level(), v, v.getId()).getTransforms().getTransform(how).apply(left, pose);
        pose.translate(0.46f, 0.46f, 0); // the corner of its drawing
        Vec3 tip = point(pose);
        pose.popPose();
        return tip;
    }

    private static Vec3 point(PoseStack pose) { return new Vec3(pose.last().pose().transformPosition(new Vector3f())); }

    /** With its middle where the pose is, on its side. */
    private static void cod(PoseStack pose, MultiBufferSource buffers, int light) {
        pose.mulPose(Axis.ZP.rotationDegrees(90));
        raw(pose, buffers, light, 2);
    }

    private static void raw(PoseStack pose, MultiBufferSource buffers, int light, float z) {
        if (cod == null) cod = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.COD);
        pose.translate(0, -22 / 16f, -z / 16);
        cod.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(COD)), light, OverlayTexture.NO_OVERLAY);
    }

    /** From its mouth, which is here. */
    private static void hanging(Vec3 at, Villager v, float flaps, MultiBufferSource buffers, int light) {
        PoseStack pose = new PoseStack();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-v.getYRot()));
        pose.mulPose(Axis.ZP.rotationDegrees(flaps));
        pose.scale(-1, -1, 1);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        raw(pose, buffers, light, -4);
    }

    private static void line(Vec3 from, Vec3 to, float sag, MultiBufferSource buffers) {
        VertexConsumer out = buffers.getBuffer(RenderType.lineStrip());
        PoseStack.Pose pose = new PoseStack().last();
        Vec3 before = from;
        for (int i = 0; i <= 16; i++) {
            float k = i / 16f;
            Vec3 at = from.lerp(to, k).add(0, -sag * 4 * k * (1 - k), 0), along = (i == 0 ? to.subtract(from) : at.subtract(before)).normalize();
            out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(0xFF000000).setNormal(pose, (float) along.x, (float) along.y, (float) along.z);
            before = at;
        }
    }

    /** Minecraft's own, one of its pixels a sixteenth of a block. */
    private static void bobber(Vec3 at, MultiBufferSource buffers, int light) {
        PoseStack stack = new PoseStack();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        PoseStack.Pose pose = stack.last();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(FLOAT));
        for (int[] c : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
            out.addVertex(pose, (c[0] - 0.5f) / 2, (c[1] - 0.5f) / 2, 0).setColor(-1).setUv(c[0], 1 - c[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    // ---------------------------------------------------------------- heard, and what splashes

    /** @param t ticks since the gesture began */
    static void tick(Villager v, Gesture g, long t) {
        if (!isOurs(v, g)) return;
        RandomSource random = v.getRandom();
        boolean fish = GestureModel.item(v).is(Items.COD), rod = v.getMainHandItem().is(Items.FISHING_ROD);
        switch (g) {
            case CAST -> {
                if (t == RELEASE) sound(v, v.getEyePosition(), SoundEvents.FISHING_BOBBER_THROW, 0.35f, 0.5f + random.nextFloat() * 0.1f);
                if (t == LANDS) splash(v, 5, 0.12f);
            }
            case REEL -> {
                if (t == 2 || t == 7) splash(v, 6, 0.18f);
                if (t == STRIKE) sound(v, v.getEyePosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, 0.35f, 0.6f);
                if (t == OUT && fish) splash(v, 14, 0.25f);
                if (fish && (t == HAND + 1 || t == HAND + 8)) sound(v, v.getEyePosition(), SoundEvents.COD_FLOP, 0.4f, 0.9f + random.nextFloat() * 0.3f);
            }
            case STOW -> { if (t == PUTS + 2) sound(v, v.position(), SoundEvents.COD_FLOP, 0.35f, 0.8f); }
            case EMPTY -> {
                if (t > FALLS && (t - FALLS) % EACH == 6 && (t - FALLS) / EACH < FISH) sound(v, v.getEyePosition(), SoundEvents.COD_FLOP, 0.45f, 0.7f + random.nextFloat() * 0.3f);
            }
            case KNEAD -> {
                if (t % 9 != 0) return;
                Vec3 at = v.position().add(ahead(v).scale(0.9));
                for (int i = 0; i < 2; i++) v.level().addParticle(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.SUGAR)),
                        at.x + random.nextGaussian() * 0.12, at.y + 1.25, at.z + random.nextGaussian() * 0.12, 0, 0, 0);
            }
            default -> {}
        }
        if (rod && g == Gesture.FISH && random.nextInt(90) == 0) { // a ring round the float
            Vec3 at = water(v);
            if (at != null) v.level().addParticle(ParticleTypes.FISHING, at.x, at.y, at.z, 0, 0, 0);
        }
    }

    private static void splash(Villager v, int drops, float volume) {
        Vec3 at = water(v);
        if (at == null || !v.getMainHandItem().is(Items.FISHING_ROD)) return;
        RandomSource random = v.getRandom();
        for (int i = 0; i < drops; i++) v.level().addParticle(ParticleTypes.SPLASH, at.x + random.nextGaussian() * 0.15, at.y + 0.1, at.z + random.nextGaussian() * 0.15, 0, 0.1, 0);
        sound(v, at, SoundEvents.FISHING_BOBBER_SPLASH, volume, 0.9f + random.nextFloat() * 0.3f);
    }

    private static void sound(Villager v, Vec3 at, net.minecraft.sounds.SoundEvent what, float volume, float pitch) {
        v.level().playLocalSound(at.x, at.y, at.z, what, SoundSource.NEUTRAL, volume, pitch, false);
    }
}
