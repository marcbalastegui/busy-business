package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTuning;
import io.github.marcbalastegui.busybusiness.network.BarterActionPayload;
import io.github.marcbalastegui.busybusiness.network.BarterPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The barter of the tribe: on the left what they want, to pick what to offer; on the right what they have and, once
 * something is offered, what they would give for so many of it. No prices anywhere: there are none.
 */
public final class BarterScreen extends Screen {
    private static final int W = 316, H = 200;
    private static final int LEFT = 122, ROW = 28, DEAL = 17;
    /** From how tired they say they have had enough, and that they want no more, over 100. */
    private static final int TIRED = 34, SICK = 100;

    private final BarterPayload data;
    private int px, py;

    BarterScreen(BarterPayload data) {
        super(Component.translatable("busybusiness.barter.title"));
        this.data = data;
    }

    private int rightX() { return px + LEFT + 18; }

    private int rightW() { return W - LEFT - 28; }

    private void offer(String good, int units) {
        PacketDistributor.sendToServer(new BarterActionPayload(data.trader(), good, units, "", 0));
    }

    private int carried() {
        return data.wants().stream().filter(w -> w.good().equals(data.good())).mapToInt(BarterPayload.Wanted::carried).findFirst().orElse(0);
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = OfficeUi.panelY(height);
        int y = py + 26;
        for (BarterPayload.Wanted w : data.wants()) {
            var b = new OfficeUi.OfficeButton(px + 14, y, LEFT - 8, 18, OfficeUi.Wood.SPRUCE, OfficeUi.goodItem(w.good()).getHoverName(),
                    () -> offer(w.good(), Math.max(1, w.good().equals(data.good()) ? data.units() : 1))).item(OfficeUi.goodItem(w.good()));
            b.centred = false;
            b.selected = w.good().equals(data.good());
            b.active = w.carried() > 0;
            addRenderableWidget(b);
            y += ROW;
        }
        if (data.good().isEmpty() || data.units() < 1) return;
        int x = rightX() + 6, all = carried();
        step(x, "-", data.units() - 1, data.units() > 1, 18);
        step(x + 46, "+", data.units() + 1, data.units() < all, 18);
        step(x + 68, null, all, data.units() < all, rightW() - 80);
        y = py + 60;
        for (Deal d : data.deals()) {
            var b = new OfficeUi.OfficeButton(x + 38, y, rightW() - 50, DEAL - 1, OfficeUi.Wood.GOLD,
                    Component.translatable("busybusiness.barter.gives", d.gives(), OfficeUi.goodItem(d.ware()).getHoverName()),
                    () -> PacketDistributor.sendToServer(new BarterActionPayload(data.trader(), d.good(), d.takes(), d.ware(), d.gives())))
                    .item(OfficeUi.goodItem(d.ware()))
                    .tip(Component.translatable("busybusiness.barter.deal", d.takes(), OfficeUi.goodItem(d.good()).getHoverName(), d.gives(),
                            OfficeUi.goodItem(d.ware()).getHoverName()));
            b.centred = false;
            addRenderableWidget(b);
            y += DEAL;
        }
    }

    /** One of the buttons that change how many are offered; all of them, without a sign. */
    private void step(int x, String sign, int units, boolean active, int w) {
        var b = new OfficeUi.OfficeButton(x, py + 32, w, 16, OfficeUi.Wood.SPRUCE,
                sign == null ? Component.translatable("busybusiness.barter.all") : Component.empty(), () -> offer(data.good(), units));
        if (sign != null) b.icon(sign.equals("+") ? "plus" : "minus");
        b.active = active;
        addRenderableWidget(b);
    }

    /** The wheel offers one more or one less. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = data.units() + (int) Math.signum(scrollY);
        if (!data.good().isEmpty() && next >= 1 && next <= carried() && next != data.units()) {
            offer(data.good(), next);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        OfficeUi.villager(g, data.trader(), px + 14, py, mouseX, mouseY);
        g.blitSprite(OfficeUi.shop("panel_counter"), px, py, W, H);
        OfficeUi.banner(g, font, title, px + W / 2, py - 9, W - 100);

        OfficeUi.paper(g, px + 10, py + 12, LEFT, H - 46, false);
        OfficeUi.text(g, font, Component.translatable("busybusiness.barter.they_want"), px + 16, py + 16, OfficeUi.LABEL, LEFT - 12);
        int y = py + 45;
        for (BarterPayload.Wanted w : data.wants()) {
            boolean had = w.tired() >= TIRED;
            OfficeUi.text(g, font, w.tired() >= SICK ? Component.translatable("busybusiness.barter.sick") : had ? Component.translatable("busybusiness.barter.tired")
                    : Component.translatable("busybusiness.barter.carried", w.carried()), px + 18, y, had ? OfficeUi.MONEY_OUT : OfficeUi.FAINT, LEFT - 14);
            y += ROW;
        }

        int x = rightX(), w = rightW();
        OfficeUi.paper(g, x, py + 12, w, H - 46, false);
        if (data.good().isEmpty() || data.units() < 1) {
            OfficeUi.text(g, font, Component.translatable("busybusiness.barter.they_have"), x + 6, py + 16, OfficeUi.LABEL, w - 12);
            y = py + 28;
            for (BarterPayload.Has h : data.has()) {
                var item = OfficeUi.goodItem(h.good());
                g.renderItem(item, x + 6, y);
                OfficeUi.text(g, font, item.getHoverName(), x + 26, y + 5, h.stock() > 0 ? OfficeUi.INK : OfficeUi.FAINT, w - 56);
                OfficeUi.textRight(g, font, String.valueOf(h.stock()), x + w - 10, y + 5, h.stock() > 0 ? OfficeUi.INK : OfficeUi.MONEY_OUT);
                y += 18;
            }
        } else {
            OfficeUi.text(g, font, Component.translatable("busybusiness.barter.you_offer", OfficeUi.goodItem(data.good()).getHoverName()), x + 6, py + 18,
                    OfficeUi.LABEL, w - 12);
            String n = String.valueOf(data.units());
            g.drawString(font, n, x + 6 + 32 - font.width(n) / 2, py + 36, OfficeUi.INK, false);
            OfficeUi.text(g, font, Component.translatable("busybusiness.barter.for_it"), x + 6, py + 50, OfficeUi.LABEL, w - 12);
            y = py + 60;
            for (Deal d : data.deals()) {
                OfficeUi.smallItem(g, OfficeUi.goodItem(d.good()), x + 6, y + 1);
                g.drawString(font, "×" + d.takes(), x + 20, y + 4, OfficeUi.INK, false);
                y += DEAL;
            }
            if (data.deals().isEmpty()) {
                boolean sick = data.wants().stream().anyMatch(q -> q.good().equals(data.good()) && q.tired() >= SICK);
                g.drawWordWrap(font, Component.translatable(sick ? "busybusiness.barter.no_more" : "busybusiness.barter.too_little"), x + 8, py + 68, w - 16, OfficeUi.INK);
            }
        }

        // How much they trust the player, in their words, and the answer to the last thing done.
        double share = Math.min(1, data.trust() / TribeTuning.FULL_TRUST);
        g.blitSprite(OfficeUi.sprite("capacity_bar"), px + 12, py + H - 26, LEFT - 4, 8);
        if (share > 0) g.blitSprite(OfficeUi.sprite("capacity_bar_fill"), px + 13, py + H - 25, Math.max(2, (int) ((LEFT - 6) * share)), 6);
        OfficeUi.text(g, font, trust(), px + 12, py + H - 15, OfficeUi.WOOD_TEXT, LEFT);
        OfficeUi.message(g, font, data.message(), x, py + H - 22, w);
    }

    private Component trust() {
        int t = data.trust();
        return Component.translatable("busybusiness.barter.trust." + (t < 10 ? "stranger" : t < 40 ? "known" : t < 75 ? "trusted" : "friend"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (OfficeUi.in(mouseX, mouseY, px + 12, py + H - 28, LEFT - 4, 22)) setTooltipForNextRenderPass(Component.translatable("busybusiness.barter.trust.tip"));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
