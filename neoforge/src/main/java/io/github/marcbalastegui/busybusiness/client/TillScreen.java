package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.TillPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;

/**
 * The till (docs/GUI_TIENDA_Y_PAPELES.md): a drawer lined with green felt. On the left a compartment with emeralds,
 * on the right what it holds and what stays written down, and the gold button to take the whole emeralds out. The
 * till keeps its account to the cent (decided by Marc): what does not make an emerald stays written down.
 */
public final class TillScreen extends Screen {
    private static final int W = 190;
    private static final int H = 120;
    /** The total, on the felt. */
    private static final int TOTAL = 0xAEF0B8;
    /** Where the emeralds lie in the compartment: placed by hand so they never touch (one for each 10). */
    private static final int[][] SPOTS = {{5, 5}, {21, 3}, {35, 8}, {9, 19}, {24, 20}, {38, 22}};

    private final TillPayload data;
    private int px;
    private int py;

    TillScreen(TillPayload data) {
        super(Component.translatable("block.busybusiness.till"));
        this.data = data;
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(10, (height - H) / 2);
        long emeralds = data.cents() / 100;
        var take = new OfficeUi.OfficeButton(px + 10, py + H - 32, W - 20, 20, OfficeUi.Wood.GOLD,
                Component.translatable("busybusiness.till.take", emeralds), () -> PacketDistributor.sendToServer(
                new ActionPayload(ActionPayload.Action.TAKE_FROM_TILL, data.pos(), Map.of())))
                .item(new ItemStack(Items.EMERALD));
        take.active = emeralds > 0;
        addRenderableWidget(take);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(OfficeUi.shop("till_pull"), px + (W - 34) / 2, py + H - 1, 34, 7);
        g.blitSprite(OfficeUi.shop("panel_till"), px, py, W, H);
        OfficeUi.banner(g, font, title, px + W / 2, py - 9, W - 40);

        // The compartment: one emerald for each 10 started, up to 6.
        int cx = px + 10, cy = py + 14;
        g.blitSprite(OfficeUi.shop("compartment"), cx, cy, 56, 40);
        long emeralds = data.cents() / 100;
        int shown = (int) Math.min(SPOTS.length, (emeralds + 9) / 10);
        ItemStack emerald = new ItemStack(Items.EMERALD);
        for (int i = 0; i < shown; i++) g.renderItem(emerald, cx + SPOTS[i][0], cy + SPOTS[i][1]);

        // What it holds and what stays written down.
        int rx = px + 74, rw = W - 74 - 10;
        OfficeUi.text(g, font, Component.translatable("busybusiness.till.have"), rx, py + 14, OfficeUi.ON_CLOTH, rw);
        String total = Money.format(data.cents());
        if (font.width(total) * 2 <= rw) {
            g.pose().pushPose();
            g.pose().translate(rx, py + 25, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, total, 0, 0, TOTAL, true);
            g.pose().popPose();
        } else {
            g.drawString(font, total, rx, py + 29, TOTAL, true);
        }
        OfficeUi.paper(g, rx, py + 46, rw, 18, false);
        OfficeUi.text(g, font, Component.translatable("busybusiness.till.noted", Money.format(data.cents() % 100)),
                rx + 5, py + 51, OfficeUi.INK, rw - 10);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (OfficeUi.in(mouseX, mouseY, px + 74, py + 46, W - 84, 18)) {
            setTooltipForNextRenderPass(Component.translatable("busybusiness.till.note"));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
