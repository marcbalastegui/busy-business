package io.github.marcbalastegui.busybusiness.client;

import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.LinkPayload;
import io.github.marcbalastegui.busybusiness.network.MagnifierPayload;
import io.github.marcbalastegui.busybusiness.world.Magnifier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/**
 * Draws what the magnifier shows (docs/gui/Lupa_mundo.png): paper cards floating over things, and the green line
 * between a counter and its storerooms. The server decides what they say ({@code world.Magnifier}); here they are
 * drawn on the screen, over the spot of the world they belong to, so they are as sharp as any menu and walls do not
 * hide them.
 */
public final class MagnifierView {
    private MagnifierView() {}

    private static final int LINE = 11;
    /** An icon or item and the gap after it. */
    private static final int PICTURE = 12;
    private static final int PAD_X = 6;
    private static final int PAD_TOP = 5;
    private static final int PAD_BOTTOM = 6;
    private static final int INK = 0x3A2A16;
    /** Room at the bottom for the hotbar and the hearts. */
    private static final int HOTBAR = 50;
    /** How long the green line stays, in milliseconds. */
    private static final long LINK_MS = 10_000;
    /** Nearer than this to the player's eye (or behind it), a point has no place on the screen. */
    private static final float NEAR = 0.1f;

    private static List<MagnifierPayload.Card> cards = List.of();
    private static LinkPayload link;
    private static long linkUntil;

    /** From the world to the screen, as the last frame was drawn. */
    private static final Matrix4f VIEW = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;

    public static void show(MagnifierPayload p) { cards = p.cards(); }

    public static void link(LinkPayload p) {
        link = p;
        linkUntil = System.currentTimeMillis() + LINK_MS;
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        VIEW.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        camera = event.getCamera().getPosition();
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !Magnifier.holds(mc.player)) {
            cards = List.of(); // what was seen before may not be true any more
            link = null;
            return;
        }
        if (mc.options.hideGui) return;
        if (link != null && System.currentTimeMillis() < linkUntil) {
            for (var room : link.storerooms()) line(g, Vec3.atCenterOf(link.counter()), Vec3.atCenterOf(room));
        }
        // The small ones first: the card of what the player looks at goes over them.
        for (var c : cards) if (c.small()) card(mc, g, c, delta);
        for (var c : cards) if (!c.small()) card(mc, g, c, delta);
    }

    // ---------------------------------------------------------------- cards

    private static void card(Minecraft mc, GuiGraphics g, MagnifierPayload.Card c, DeltaTracker delta) {
        Vec3 over;
        if (c.entity() >= 0) {
            Entity e = mc.level.getEntity(c.entity());
            if (e == null) return;
            over = e.getPosition(delta.getGameTimeDeltaPartialTick(true)).add(0, e.getBbHeight() + 0.35, 0);
        } else {
            over = Vec3.atBottomCenterOf(c.block()).add(0, 1.15, 0);
        }
        Vector4f p = project(over);
        if (p.w < NEAR) return;
        int x = Math.round(screenX(g, p));
        int y = Math.round(screenY(g, p));
        Font font = mc.font;
        int w = font.width(c.title());
        for (var r : c.rows()) w = Math.max(w, width(font, r));
        w += 2 * PAD_X;
        int h = PAD_TOP + PAD_BOTTOM + (c.small() ? 0 : LINE) + c.rows().size() * LINE - 2;
        int left = x - w / 2;
        int top = y - h - 5;
        if (!c.small()) { // kept whole on the screen, however close the thing is
            left = Mth.clamp(left, 2, Math.max(2, g.guiWidth() - w - 2));
            top = Mth.clamp(top, 2, Math.max(2, g.guiHeight() - h - HOTBAR));
        } else if (left + w < 0 || left > g.guiWidth() || top + h < 0 || top > g.guiHeight()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, c.small() ? 0 : 200); // over the items of other cards, which stand out of the paper
        g.blitSprite(sprite("tag"), left, top, w, h);
        g.blitSprite(sprite("tag_pointer"), Mth.clamp(x - 3, left + 4, Math.max(left + 4, left + w - 11)), top + h - 2, 7, 5);
        int ly = top + PAD_TOP;
        if (!c.small()) {
            g.drawString(font, c.title(), left + PAD_X, ly, INK, false);
            ly += LINE;
        }
        for (var r : c.rows()) {
            row(g, font, r, left + PAD_X, ly);
            ly += LINE;
        }
        g.pose().popPose();
    }

    private static int width(Font font, MagnifierPayload.Row r) {
        int pictures = ((r.icon().isEmpty() ? 0 : 1) + r.items().size()) * PICTURE;
        int text = font.width(r.text());
        return text == 0 ? pictures - (PICTURE - 9) : pictures + text;
    }

    private static void row(GuiGraphics g, Font font, MagnifierPayload.Row r, int x, int y) {
        if (!r.icon().isEmpty()) {
            g.blitSprite(sprite("icon_" + r.icon()), x, y - 1, 9, 9);
            x += PICTURE;
        }
        for (String id : r.items()) {
            g.pose().pushPose();
            g.pose().translate(x, y - 1, 0);
            g.pose().scale(9 / 16f, 9 / 16f, 9 / 16f);
            g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))), 0, 0);
            g.pose().popPose();
            x += PICTURE;
        }
        g.drawString(font, r.text(), x, y, INK, false);
    }

    // ---------------------------------------------------------------- the green line

    private static void line(GuiGraphics g, Vec3 from, Vec3 to) {
        Vector4f a = project(from);
        Vector4f b = project(to);
        if (a.w < NEAR && b.w < NEAR) return;
        // An end behind the player is brought to just in front.
        if (a.w < NEAR) a.lerp(b, (NEAR - a.w) / (b.w - a.w));
        else if (b.w < NEAR) b.lerp(a, (NEAR - b.w) / (a.w - b.w));
        float x = screenX(g, a);
        float y = screenY(g, a);
        float dx = screenX(g, b) - x;
        float dy = screenY(g, b) - y;
        float length = Mth.sqrt(dx * dx + dy * dy);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        // An end brought from behind can be very far off the screen: no need to draw all the way.
        for (int at = 0; at < Math.min(length, 4000); at += 8) {
            g.blitSprite(sprite("link_dash"), 8, 3, 0, 0, at, -1, (int) Math.min(8, Math.ceil(length - at)), 3);
        }
        g.pose().popPose();
        end(g, Math.round(x), Math.round(y));
        end(g, Math.round(x + dx), Math.round(y + dy));
    }

    /** The little green square at each end. */
    private static void end(GuiGraphics g, int x, int y) {
        g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF1D6B2D);
        g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF9BEF9B);
    }

    // ---------------------------------------------------------------- from the world to the screen

    private static Vector4f project(Vec3 at) {
        Vec3 d = at.subtract(camera);
        return VIEW.transform(new Vector4f((float) d.x, (float) d.y, (float) d.z, 1));
    }

    private static float screenX(GuiGraphics g, Vector4f p) { return (p.x / p.w + 1) / 2 * g.guiWidth(); }

    private static float screenY(GuiGraphics g, Vector4f p) { return (1 - p.y / p.w) / 2 * g.guiHeight(); }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "magnifier/" + name);
    }
}
