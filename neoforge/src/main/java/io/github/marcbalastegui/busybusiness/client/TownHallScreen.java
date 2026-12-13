package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.TownHallActionPayload;
import io.github.marcbalastegui.busybusiness.network.TownHallPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The town hall: the village's land and the player's (scroll with the wheel), with a button for each option. */
public final class TownHallScreen extends Screen {
    private static final int BUTTON_W = 300;
    private final TownHallPayload data;
    private final CounterScreen.TextPanel text = new CounterScreen.TextPanel();
    private int controlsTop;

    TownHallScreen(TownHallPayload data) {
        super(data.title());
        this.data = data;
    }

    private int panelWidth() { return Math.min(360, width - 40); }

    @Override
    protected void init() {
        int cx = width / 2;
        text.set(font, data.lines(), panelWidth());
        int shown = Math.min(data.options().size(), Math.max(1, (height - 120) / 2 / 22));
        controlsTop = height - 36 - shown * 22;
        int y = controlsTop;
        int w = Math.min(BUTTON_W, width - 20);
        for (int i = 0; i < shown; i++) {
            TownHallPayload.Option o = data.options().get(i);
            addRenderableWidget(Button.builder(o.label(), b -> PacketDistributor.sendToServer(
                    new TownHallActionPayload(o.action(), data.mayor(), o.arg()))).bounds(cx - w / 2, y, w, 20).build());
            y += 22;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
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
