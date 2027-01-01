package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTable;
import io.github.marcbalastegui.busybusiness.network.CardsAnswerPayload;
import io.github.marcbalastegui.busybusiness.network.CardsPayload;
import io.github.marcbalastegui.busybusiness.world.CardGame;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The card game of the saloon as it is seen ({@link CardGame}): the cards and the emeralds on the table, and for who
 * plays, their card and what they can do, under the eyes so that the others' faces can be looked at. The wheel chooses and the right
 * click does it.
 */
public final class CardsView {
    private CardsView() {}

    /** Their own drawings, 16 by 16; until they are there, Minecraft's paper. */
    private static final ResourceLocation BACK = own("card_back"), FACE = own("card_face"), PAPER = ResourceLocation.withDefaultNamespace("textures/item/paper.png");
    private static final int EDGE = 0xE02E1D10, WOOD = 0xE06B4A2B, GOLD = 0xFFFFC83D, PALE = 0xFFF2E3BD, INK = 0xFF2E1D10, RED = 0xFFC8432E, DARK = 0xB0201409;
    /** With nothing new for this long, it is no longer known how it goes (ticks). */
    private static final int STALE = 20 * 45;
    private static final float SIZE = 0.27f, OUT = 0.31f, TOP = 1.068f;

    private static CardsPayload now;
    private static long since;
    private static int chosen;
    private static boolean held;

    private static ResourceLocation own(String name) { return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/prop/" + name + ".png"); }

    private static ResourceLocation drawn(ResourceLocation own) {
        return Minecraft.getInstance().getResourceManager().getResource(own).isPresent() ? own : PAPER;
    }

    public static void show(CardsPayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        // Playing on, or staying in, is what is offered first.
        if (now == null || now.question() != p.question()) chosen = p.phase() == CardGame.Phase.ASK ? CardGame.PLAY : CardTable.Move.CALL.ordinal();
        now = p.over() ? null : p;
        since = level.getGameTime();
        if (now != null && now.options() != 0 && !can(chosen)) scroll(1);
    }

    private static boolean mine() { return now != null && now.yours(); }

    private static boolean can(int option) { return (now.options() >> option & 1) != 0; }

    /** To the next of what can be done, to the right or to the left. */
    static void scroll(int by) {
        if (now == null || now.options() == 0) return;
        do chosen = Math.floorMod(chosen + by, 3); while (!can(chosen));
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        held = mc.options.keyUse.isDown();
        if (now != null && (mc.level == null || mc.level.getGameTime() - since > STALE)) now = null;
    }

    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!mine() || now.options() == 0 || event.getScrollDeltaY() == 0) return;
        event.setCanceled(true);
        scroll(event.getScrollDeltaY() > 0 ? -1 : 1);
    }

    /** While they play, the hands are for the cards: a click on a neighbour opened their trades. */
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!mine() || !event.isUseItem() && !event.isAttack()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!event.isUseItem() || held || now.options() == 0) return;
        PacketDistributor.sendToServer(new CardsAnswerPayload(now.question(), chosen));
    }

    // ---------------------------------------------------------------- on the table

    /** Where each sits from the middle of the table; the player looks along +Z there, and their left is +X. */
    private static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (now == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || now.phase() == CardGame.Phase.ASK) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 at = Vec3.atBottomCenterOf(now.table()).add(0, TOP, 0).subtract(event.getCamera().getPosition());
        float t = mc.level.getGameTime() - since + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int light = LevelRenderer.getLightColor(mc.level, now.table().above());
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-now.looks().toYRot()));
        for (int i = 0; i < SIDES.length; i++) {
            if ((now.live() >> i & 1) == 0) continue;
            // Dealt one after the other, from the middle.
            float out = now.phase() == CardGame.Phase.DEAL ? Mth.clamp((t - i * 5) / 6, 0, 1) : 1;
            if (out <= 0) continue;
            pose.pushPose();
            pose.translate(SIDES[i][0] * OUT * out, 0.002f * i, SIDES[i][1] * OUT * out);
            pose.mulPose(Axis.YP.rotationDegrees(180)); // as the player reads it: right is right
            pose.mulPose(Axis.XP.rotationDegrees(90));
            int card = now.cards()[i];
            card(pose, buffers, light, drawn(card > 0 ? FACE : BACK));
            if (card > 0) {
                String n = Integer.toString(card);
                float s = SIZE / 18;
                pose.translate(0, 0, -0.003f);
                pose.scale(s, s, s);
                mc.font.drawInBatch(n, -mc.font.width(n) / 2f + 0.5f, -3.5f, INK, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
            }
            pose.popPose();
        }
        // What is at stake, in a small heap.
        ItemStack emerald = new ItemStack(Items.EMERALD);
        for (int i = 0; i < Math.min(now.pot(), 16); i++) {
            float a = i * 2.4f, r = 0.032f * Mth.sqrt(i);
            pose.pushPose();
            pose.translate(r * Mth.cos(a), 0.012f + 0.004f * i, r * Mth.sin(a));
            pose.mulPose(Axis.YP.rotation(a));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.17f, 0.17f, 0.17f);
            mc.getItemRenderer().renderStatic(emerald, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, i);
            pose.popPose();
        }
        pose.popPose();
        buffers.endBatch();
    }

    private static void card(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation texture) {
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        float h = SIZE / 2;
        corner(pose, to, light, -h, -h, 0, 0);
        corner(pose, to, light, -h, h, 0, 1);
        corner(pose, to, light, h, h, 1, 1);
        corner(pose, to, light, h, -h, 1, 0);
    }

    private static void corner(PoseStack pose, VertexConsumer to, int light, float x, float y, float u, float v) {
        to.addVertex(pose.last(), x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose.last(), 0, 0, -1);
    }

    // ---------------------------------------------------------------- before the player

    /** The chat goes up meanwhile: it was written over the card and the buttons (Marc, 30 Dec). */
    public static void onChat(CustomizeGuiOverlayEvent.Chat event) {
        if (mine()) event.setPosY(event.getPosY() - 100);
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!mine() || mc.level == null || mc.options.hideGui) return;
        int x = g.guiWidth() / 2, y = g.guiHeight() - 76;
        boolean ask = now.phase() == CardGame.Phase.ASK;
        // Their card, to the left of the rest and as big as two rows of it.
        if (now.mine() > 0) {
            int size = 48, left = x - 164, top = y - 26;
            g.blit(drawn(FACE), left, top, size, size, 0, 0, 16, 16, 16, 16);
            String n = Integer.toString(now.mine());
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(left + size / 2f + 1, top + size / 2f, 0);
            pose.scale(2, 2, 1);
            g.drawString(mc.font, n, -mc.font.width(n) / 2, -4, INK, false);
            pose.popPose();
        }
        // With nothing to choose they go down, off the cards on the table.
        int down = now.options() == 0 ? 32 : 0;
        Component state = ask ? Component.translatable("busybusiness.cards.hand", now.hand(), CardGame.TUNING.hands())
                : Component.translatable("busybusiness.cards.state", now.hand(), CardGame.TUNING.hands(), now.pot());
        int top = above(g, mc.font, state, x, y - 2 + down, GOLD);
        top = above(g, mc.font, now.line(), x, top, PALE);
        if (now.options() == 0) return;
        // What the one chosen means: not everybody knows how to play.
        above(g, mc.font, hint(ask), x, top, 0xFFFFFFFF);
        int count = ask ? 2 : 3, gap = 4, wide = 0;
        Component[] says = new Component[count];
        for (int i = 0; i < count; i++) {
            says[i] = says(i, ask);
            wide = Math.max(wide, mc.font.width(says[i]) + 12);
        }
        int left = x - (count * wide + (count - 1) * gap) / 2;
        for (int i = 0; i < count; i++) {
            int from = left + i * (wide + gap);
            boolean on = i == chosen;
            g.fill(from, y, from + wide, y + 16, on ? GOLD : EDGE);
            g.fill(from + 1, y + 1, from + wide - 1, y + 15, WOOD);
            g.drawCenteredString(mc.font, says[i], from + wide / 2, y + 4, !can(i) ? 0xFF8A7A66 : on ? GOLD : PALE);
        }
        // How long there is to answer.
        float t = now.until() - mc.level.getGameTime() - delta.getGameTimeDeltaPartialTick(false), all = Math.max(1, now.until() - since);
        int full = count * wide + (count - 1) * gap, rest = Math.round(full * Mth.clamp(t / all, 0, 1));
        g.fill(left, y + 18, left + full, y + 20, EDGE);
        g.fill(left, y + 18, left + rest, y + 20, t < 20 * 8 ? RED : GOLD);
    }

    private static Component hint(boolean ask) {
        String key = ask ? chosen == CardGame.PLAY ? "play" : "leave" : switch (CardTable.Move.values()[chosen]) {
            case RAISE -> "raise";
            case CALL -> now.owed() == 0 ? "check" : "call";
            case FOLD -> "fold";
        };
        return Component.translatable("busybusiness.cards.hint." + key, now.owed());
    }

    private static Component says(int option, boolean ask) {
        if (ask) return option == CardGame.PLAY ? Component.translatable("busybusiness.cards.play", CardGame.TUNING.ante()) : Component.translatable("busybusiness.cards.leave");
        return switch (CardTable.Move.values()[option]) {
            case RAISE -> Component.translatable("busybusiness.cards.raise", now.owed() + 1);
            case CALL -> now.owed() == 0 ? Component.translatable("busybusiness.cards.check") : Component.translatable("busybusiness.cards.call", now.owed());
            case FOLD -> Component.translatable("busybusiness.cards.fold");
        };
    }

    /** Wider than this it goes on in another line: with a large interface the rules went across the whole screen (Marc, 1 Jan). */
    private static final int WIDEST = 216; // clear of the card

    /** One thing over another, its last line just over {@code bottom}. How high the next one has to end. */
    private static int above(GuiGraphics g, Font font, Component what, int x, int bottom, int colour) {
        var lines = font.split(what, Math.min(WIDEST, g.guiWidth() - 24));
        int half = lines.stream().mapToInt(font::width).max().orElse(0) / 2 + 4, top = bottom - 10 * lines.size() - 2;
        g.fill(x - half, top, x + half, bottom, DARK);
        for (int i = 0; i < lines.size(); i++) g.drawCenteredString(font, lines.get(i), x, top + 2 + 10 * i, colour);
        return top - 2;
    }
}
