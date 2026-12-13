package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.SupplyActionPayload;
import io.github.marcbalastegui.busybusiness.network.SupplyPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The suppliers, a bookmark of the agency (docs/GUI_OFICINAS.md style): the company's contracts on the clipboard,
 * and on the right a sheet to sign one: producer and good, counter, units a day and weeks. Nothing is typed.
 */
public final class SupplyScreen extends Screen {
    private static final int ROW_H = 17;
    private static final int MAX_ROWS = 7;

    private final SupplyPayload data;
    private int offer;
    private int shop;
    /** Units a day in tenths. */
    private int tenths = 10;
    private int weeks = 2;
    private int px;
    private int py;
    private OfficeButton offerButton;
    private OfficeButton shopButton;
    private OfficeButton goldButton;

    SupplyScreen(SupplyPayload data) {
        super(data.title());
        this.data = data;
    }

    private boolean canSign() {
        return !data.offers().isEmpty() && !data.shops().isEmpty();
    }

    @Override
    protected void init() {
        px = panelX(width);
        py = panelY(height);
        agencyTabs(px, py, data.office(), data.townHall(), 1).forEach(this::addRenderableWidget);
        int sx = px + 190;
        if (canSign()) {
            offerButton = addRenderableWidget(new OfficeButton(sx, py + 42, 94, 18, Wood.OAK, Component.empty(), () -> {
                offer = (offer + 1) % data.offers().size();
                tenths = Math.min(tenths, maxTenths());
                refresh();
            }));
            offerButton.centred = false;
            shopButton = addRenderableWidget(new OfficeButton(sx, py + 74, 94, 14, Wood.OAK, Component.empty(), () -> {
                shop = (shop + 1) % data.shops().size();
                refresh();
            }));
            int[] by = {-10, -1, 1, 10};
            String[] names = {"−1", "−0,1", "+0,1", "+1"};
            for (int i = 0; i < by.length; i++) {
                int step = by[i];
                addRenderableWidget(new OfficeButton(sx + 24 * i, py + 102, 22, 14, Wood.OAK, Component.literal(names[i]),
                        () -> {
                            tenths = Math.max(1, Math.min(maxTenths(), tenths + step));
                            refresh();
                        }));
            }
            addRenderableWidget(new OfficeButton(sx, py + 124, 17, 14, Wood.OAK, Component.empty(),
                    () -> weeks = Math.max(1, weeks - 1)).icon("minus"));
            addRenderableWidget(new OfficeButton(sx + 77, py + 124, 17, 14, Wood.OAK, Component.empty(),
                    () -> weeks = Math.min(52, weeks + 1)).icon("plus"));
        }
        // Notice buttons, one per running contract on the clipboard.
        List<SupplyPayload.ContractOption> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            SupplyPayload.ContractOption c = rows.get(i);
            if (!c.canNotice()) continue;
            addRenderableWidget(new OfficeButton(px + 150, py + 49 + ROW_H * i, 13, 12, Wood.OAK, Component.empty(),
                    () -> PacketDistributor.sendToServer(new SupplyActionPayload(SupplyActionPayload.Action.NOTICE,
                            data.office(), "", "", 0, 0, 0, c.id()))).icon("minus")
                    .tip(Component.translatable("busybusiness.supply.notice_tip")));
        }
        goldButton = addRenderableWidget(new OfficeButton(px + 186, py + 162, 102, 21, Wood.GOLD,
                Component.translatable("busybusiness.supply.sign"), this::sign));
        goldButton.active = canSign();
        if (canSign()) refresh();
    }

    private List<SupplyPayload.ContractOption> rows() {
        List<SupplyPayload.ContractOption> all = data.contracts();
        return all.subList(Math.max(0, all.size() - MAX_ROWS), all.size());
    }

    private int maxTenths() {
        return Math.max(1, (int) Math.floor(data.offers().get(offer).free() * 10 + 1e-6));
    }

    private void refresh() {
        SupplyPayload.Offer o = data.offers().get(offer);
        offerButton.setMessage(o.trade());
        offerButton.item(goodItem(o.good()));
        offerButton.tip(o.label());
        shopButton.setMessage(data.shops().get(shop).label());
        goldButton.item(goodItem(o.good()));
    }

    private void sign() {
        if (!canSign()) return;
        SupplyPayload.Offer o = data.offers().get(offer);
        PacketDistributor.sendToServer(new SupplyActionPayload(SupplyActionPayload.Action.SIGN, data.office(),
                o.producer(), o.good(), data.shops().get(shop).counter(), tenths * 10, weeks, ""));
    }

    private static String units(int tenths) {
        return tenths % 10 == 0 ? Integer.toString(tenths / 10) : String.format(Locale.ROOT, "%d,%d", tenths / 10, tenths % 10);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.office(), px + 238, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_agency"), px, py, PANEL_W, PANEL_H);
        banner(g, font, Component.translatable(data.townHall() ? "busybusiness.agency.banner_town_hall"
                : "busybusiness.agency.banner"), px + 130, py - 6, 200);
        clipboard(g, px + 12, py + 18, 164, 168);
        int x = px + 26, right = px + 162;
        text(g, font, Component.translatable("busybusiness.supply.contracts_title"), x, py + 34, INK, 110);
        List<SupplyPayload.ContractOption> rows = rows();
        int y = py + 50;
        for (SupplyPayload.ContractOption c : rows) {
            boolean running = c.status().equals("active") || c.status().equals("suspended");
            smallItem(g, goodItem(c.good()), x, y - 2);
            int color = c.status().equals("suspended") || c.status().equals("rescinded_unpaid") ? MONEY_OUT
                    : running ? INK : FAINT;
            String end = Component.translatable("busybusiness.supply.until", c.endDay()).getString();
            int textRight = right - (c.canNotice() ? 16 : 0) - font.width(end) - 3;
            text(g, font, Component.translatable("busybusiness.supply.row", c.units(), c.trade()), x + 14, y, color,
                    textRight - x - 14);
            textRight(g, font, end, right - (c.canNotice() ? 16 : 0), y, FAINT);
            g.hLine(x, right, y + 12, 0xFF000000 | RULE);
            y += ROW_H;
        }
        if (rows.isEmpty()) text(g, font, Component.translatable("busybusiness.supply.no_contracts"), x, y, FAINT, 130);
        // The sheet to sign a contract.
        paper(g, px + 186, py + 38, 102, 108, true);
        int sx = px + 190;
        if (!canSign()) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable(
                    data.shops().isEmpty() ? "busybusiness.supply.no_shop_short" : "busybusiness.supply.no_offers_short"), 92);
            int ly = py + 46;
            for (int i = 0; i < Math.min(6, lines.size()); i++) {
                g.drawString(font, lines.get(i), sx, ly, INK, false);
                ly += 10;
            }
        } else {
            SupplyPayload.Offer o = data.offers().get(offer);
            text(g, font, Component.translatable("busybusiness.supply.free_price", units((int) Math.floor(o.free() * 10 + 1e-6)),
                    Money.format(o.price())), sx, py + 63, FAINT, 94);
            text(g, font, Component.translatable("busybusiness.supply.units_value", units(tenths)), sx, py + 92, LABEL, 94);
            String w = Component.translatable("busybusiness.bank.weeks_value", weeks).getString();
            g.drawString(font, w, sx + 47 - font.width(w) / 2, py + 127, INK, false);
        }
        message(g, font, data.message(), px + 186, py + 151, 102);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> tip = new ArrayList<>();
        List<SupplyPayload.ContractOption> rows = rows();
        if (in(mouseX, mouseY, px + 26, py + 48, 122, ROW_H * rows.size())) {
            int i = (mouseY - (py + 48)) / ROW_H;
            if (i >= 0 && i < rows.size()) tip.add(rows.get(i).full());
        } else if (in(mouseX, mouseY, px + 20, py + 30, 148, 16)) {
            tip.addAll(data.lines());
        } else if (in(mouseX, mouseY, px + 186, py + 148, 102, 12) && font.width(data.message()) > 102) {
            tip.add(data.message());
        } else if (canSign() && in(mouseX, mouseY, px + 186, py + 160, 102, 24)) {
            SupplyPayload.Offer o = data.offers().get(offer);
            tip.add(Component.translatable("busybusiness.supply.week_cost", Money.format(Math.round(o.price() * tenths * 7 / 10.0))));
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
