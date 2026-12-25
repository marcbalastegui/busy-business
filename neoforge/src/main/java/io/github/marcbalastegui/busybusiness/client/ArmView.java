package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.network.ArmPayload;
import io.github.marcbalastegui.busybusiness.network.ArmPushPayload;
import io.github.marcbalastegui.busybusiness.world.ArmWrestle;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Arm wrestling as it is seen (DESIGN.md 6, "VIDA"): the two arms on the table with their hands clasped, falling to
 * one side or the other, and for who wrestles, the bar that leans and the two marks that close on its middle at the beat.
 */
public final class ArmView {
    private ArmView() {}

    /** The marks set out this long before the beat (ticks). */
    private static final int APPROACH = 22;
    private static final float HANDS = 0.36f, FALLS = 1.35f;
    private static final int WOOD = 0xFF6B4A2B, EDGE = 0xFF2E1D10, LIGHT = 0xFF9A7143, MARK = 0xFFF2E3BD, GOLD = 0xFFFFC83D, RED = 0xFFC8432E;

    private static ArmPayload now;
    private static long beaten;
    private static float shown, before;

    public static void show(ArmPayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (now == null || now.him() != p.him()) shown = before = 0;
        if (now != null && now.beat() == ArmWrestle.Beat.PUSH && p.beat() == ArmWrestle.Beat.FEINT) sound(p, 1.5f, 0.35f);
        now = p.over() ? null : p; // he gets up: no arm is left on the table
    }

    private static boolean mine() {
        Minecraft mc = Minecraft.getInstance();
        return now != null && mc.player != null && mc.player.getId() == now.player();
    }

    /** Somebody's arm is on the table: it is won. */
    private static boolean isDown() { return Math.abs(now.lean()) >= 1; }

    private static void sound(ArmPayload p, float pitch, float volume) {
        var level = Minecraft.getInstance().level;
        if (level != null) level.playLocalSound(p.table().getX() + 0.5, p.table().getY() + 1.2, p.table().getZ() + 0.5,
                SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, volume, pitch, false);
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (now == null) return;
        if (mc.level == null || mc.level.getEntity(now.him()) == null) {
            now = null;
            return;
        }
        if (mc.isPaused()) return;
        before = shown;
        shown += (now.lean() - shown) * (isDown() ? 0.4f : 0.25f);
        if (isDown()) return;
        // The beat is also heard: a low knock on the table.
        if (mc.level.getGameTime() >= now.at() && beaten != now.at()) {
            beaten = now.at();
            if (now.beat() != ArmWrestle.Beat.FEINT) mc.level.playLocalSound(now.table().getX() + 0.5, now.table().getY() + 1,
                    now.table().getZ() + 0.5, SoundEvents.WOOD_HIT, SoundSource.NEUTRAL, 0.7f, 0.6f, false);
        }
        if (!mine()) return;
        while (mc.options.keyJump.consumeClick()) if (mc.screen == null) PacketDistributor.sendToServer(new ArmPushPayload());
    }

    /** Their own hand is on the table. */
    public static void onHand(RenderHandEvent event) { if (mine()) event.setCanceled(true); }

    // ---------------------------------------------------------------- the arms

    private static ModelPart wide, slim;

    public static void reload() { wide = slim = null; }

    private static ModelPart arm(net.minecraft.client.model.geom.ModelLayerLocation layer) {
        ModelPart part = Minecraft.getInstance().getEntityModels().bakeLayer(layer).getChild("right_arm");
        part.setPos(0, 0, 0);
        part.setRotation(0, 0, 0);
        return part;
    }

    /** Where the clasped hands are, from the middle of the table's top; the player looks along +Z there, and their left is +X. */
    private static Vector3f hands(ClientLevel level, float part) {
        float lean = Mth.lerp(part, before, shown);
        // He strains with every push, and nobody's arm is quite still.
        if (!isDown()) {
            float to = now.at() - (level.getGameTime() + part);
            if (now.beat() != ArmWrestle.Beat.FEINT && to < 3 && to > -4) lean -= 0.07f * (1 - Math.abs(to + 0.5f) / 3.5f);
            lean += 0.015f * Mth.sin((level.getGameTime() % 1000 + part) * 1.7f);
        }
        float a = Mth.clamp(lean, -1, 1) * FALLS;
        return new Vector3f(Mth.sin(a) * HANDS, Mth.cos(a) * HANDS, 0);
    }

    private static Vec3 table() { return new Vec3(now.table().getX() + 0.5, now.table().getY() + 1.12, now.table().getZ() + 0.5); }

    /** Where in the world his hand is, if he is the one who wrestles: his own arm reaches for it ({@link GestureModel}). */
    static Vec3 handOf(Villager him, float part) {
        if (now == null || now.him() != him.getId() || !(him.level() instanceof ClientLevel level)) return null;
        Vector3f h = hands(level, part).rotateY((float) Math.toRadians(-now.looks().toYRot()));
        return table().add(h.x, h.y, h.z);
    }

    /** Seen from outside, the player's arm is the one on the table and no other. */
    public static void onPlayer(RenderPlayerEvent.Pre event) {
        if (now == null || event.getEntity().getId() != now.player()) return;
        event.getRenderer().getModel().rightArm.visible = event.getRenderer().getModel().rightSleeve.visible = false;
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (now == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(now.player()) instanceof AbstractClientPlayer player)) return;
        if (wide == null) {
            wide = arm(ModelLayers.PLAYER);
            slim = arm(ModelLayers.PLAYER_SLIM);
        }
        float part = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 at = table().subtract(event.getCamera().getPosition());
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        int light = LevelRenderer.getLightColor(mc.level, now.table().above());
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-now.looks().toYRot()));
        PlayerSkin skin = player.getSkin();
        boolean narrow = skin.model() == PlayerSkin.Model.SLIM;
        ModelPart arm = narrow ? slim : wide;
        // All of it, from the shoulder: a bare forearm looked like somebody else's.
        Vector3f shoulder = new Vector3f(-0.3f, 0.08f, -0.68f), way = hands(mc.level, part).sub(shoulder);
        float length = way.length() + 0.06f;
        pose.translate(shoulder.x, shoulder.y, shoulder.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way.normalize()));
        pose.scale(0.75f, length / 0.75f, 0.75f);
        // The arm of the model goes from 2 above its pivot to 10 below it, and is a pixel off its middle.
        pose.translate((narrow ? 0.5f : 1) / 16f, 2 / 16f, 0);
        arm.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture())), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        buffers.endBatch();
    }

    // ---------------------------------------------------------------- the bar

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!mine() || mc.level == null || mc.options.hideGui) return;
        float part = delta.getGameTimeDeltaPartialTick(false);
        float lean = Mth.lerp(part, before, shown), to = now.at() - (mc.level.getGameTime() + part);
        int half = 80, x = g.guiWidth() / 2, y = g.guiHeight() - 74;
        boolean last = now.beat() == ArmWrestle.Beat.YOURS || now.beat() == ArmWrestle.Beat.HIS, feint = now.beat() == ArmWrestle.Beat.FEINT;
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(1.3f, 1.3f, 1);
        pose.mulPose(Axis.ZP.rotationDegrees(-lean * 9)); // the player's side is the left one, as their arm falls
        g.fill(-half - 2, -5, half + 2, 5, EDGE);
        g.fill(-half, -3, half, 3, WOOD);
        g.fill(-half, -3, half, -2, LIGHT);
        // Where the marks have to meet, and how far the arm has gone.
        int close = ArmWrestle.Bout.GOOD * half / APPROACH;
        g.fill(-close - 1, -5, close + 1, 5, last ? now.beat() == ArmWrestle.Beat.YOURS ? GOLD : RED : LIGHT);
        g.fill(-1, -5, 1, 5, EDGE);
        int knob = Math.round(-lean * half);
        g.fill(knob - 3, -8, knob + 3, -4, EDGE);
        g.fill(knob - 2, -7, knob + 2, -5, lean >= 0 ? GOLD : RED);
        if (to < APPROACH && to > -ArmWrestle.Bout.LATE) {
            int off = Math.round(Math.max(0, to) * half / APPROACH), drop = feint ? 5 : 0;
            int colour = feint ? 0xFF7A6F66 : last ? now.beat() == ArmWrestle.Beat.YOURS ? GOLD : RED : MARK;
            for (int side = -1; side <= 1; side += 2) g.fill(side * off - 1, -7 + drop, side * off + 1, 7 + drop, colour);
        }
        pose.popPose();
        Component say = switch (now.beat()) {
            case PUSH -> Component.translatable("busybusiness.arm.push", mc.options.keyJump.getTranslatedKeyMessage());
            case FEINT -> Component.translatable("busybusiness.arm.feint");
            case YOURS -> Component.translatable("busybusiness.arm.yours");
            case HIS -> Component.translatable("busybusiness.arm.his");
        };
        if (!isDown()) g.drawCenteredString(mc.font, say, x, y - 32, feint ? 0xFFB9AEA4 : last ? now.beat() == ArmWrestle.Beat.YOURS ? GOLD : 0xFFFF6B52 : MARK);
    }
}
