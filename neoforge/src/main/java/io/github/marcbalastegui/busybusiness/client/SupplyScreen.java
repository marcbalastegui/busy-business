package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.SupplyActionPayload;
import io.github.marcbalastegui.busybusiness.network.SupplyPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The suppliers: the company's contracts (scroll with the wheel), and a form to sign one: producer and good
 * (click to go through them), the counter it goes to, units a day and weeks.
 */
public final class SupplyScreen extends Screen {
    private final SupplyPayload data;
    private final CounterScreen.TextPanel text = new CounterScreen.TextPanel();
    private int offer;
    private int shop;
    private EditBox units;
    private EditBox weeks;
    private Button offerButton;
    private Button shopButton;
    private int controlsTop;

    SupplyScreen(SupplyPayload data) {
        super(data.title());
        this.data = data;
    }

    private int panelWidth() { return Math.min(360, width - 40); }

    @Override
    protected void init() {
        int cx = width / 2;
        text.set(font, data.lines(), panelWidth());
        int notices = Math.min(3, data.contracts().size());
        boolean form = !data.offers().isEmpty() && !data.shops().isEmpty();
        controlsTop = height - 36 - notices * 22 - (form ? 72 : 0);
        int y = controlsTop;
        if (form) {
            offerButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
                offer = (offer + 1) % data.offers().size();
                refresh();
            }).bounds(cx - 160, y, 320, 20).build());
            y += 24;
            shopButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
                shop = (shop + 1) % data.shops().size();
                refresh();
            }).bounds(cx - 160, y, 320, 20).build());
            y += 24;
            units = new EditBox(font, cx - 160, y, 60, 20, Component.translatable("busybusiness.supply.units"));
            units.setFilter(s -> s.matches("\\d{0,3}([.,]\\d{0,2})?"));
            units.setHint(Component.translatable("busybusiness.supply.units"));
            addRenderableWidget(units);
            weeks = new EditBox(font, cx - 96, y, 50, 20, Component.translatable("busybusiness.bank.weeks"));
            weeks.setFilter(s -> s.matches("\\d{0,2}"));
            weeks.setHint(Component.translatable("busybusiness.bank.weeks"));
            addRenderableWidget(weeks);
            addRenderableWidget(Button.builder(Component.translatable("busybusiness.supply.sign"), b -> sign())
                    .bounds(cx - 40, y, 200, 20).build());
            y += 28;
            refresh();
        }
        for (int i = 0; i < notices; i++) {
            SupplyPayload.ContractOption c = data.contracts().get(i);
            addRenderableWidget(Button.builder(c.label(), b -> PacketDistributor.sendToServer(
                    new SupplyActionPayload(SupplyActionPayload.Action.NOTICE, data.office(), "", "", 0, 0, 0, c.id())))
                    .bounds(cx - 160, y, 320, 20).build());
            y += 22;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    private void refresh() {
        offerButton.setMessage(data.offers().get(offer).label());
        shopButton.setMessage(data.shops().get(shop).label());
    }

    private void sign() {
        int hundredths;
        int w;
        try {
            hundredths = (int) Math.round(Double.parseDouble(units.getValue().replace(',', '.')) * 100);
            w = Integer.parseInt(weeks.getValue());
        } catch (NumberFormatException e) {
            return;
        }
        SupplyPayload.Offer o = data.offers().get(offer);
        PacketDistributor.sendToServer(new SupplyActionPayload(SupplyActionPayload.Action.SIGN, data.office(),
                o.producer(), o.good(), data.shops().get(shop).counter(), hundredths, w, ""));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        text.scroll(scrollY, controlsTop - 52);
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        text.draw(g, font, width / 2 - panelWidth() / 2, 32, controlsTop - 52);
        if (!data.message().getString().isEmpty()) {
            g.drawCenteredString(font, data.message(), width / 2, controlsTop - 14, 0xFFE070);
        }
    }
}
