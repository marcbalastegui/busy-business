package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.TillPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;

/**
 * The till keeps its account in writing, to the cent (decided by Marc): the player takes out whole emeralds and
 * what does not make an emerald stays written down.
 */
public final class TillScreen extends Screen {
    private final TillPayload data;

    TillScreen(TillPayload data) {
        super(Component.translatable("block.busybusiness.till"));
        this.data = data;
    }

    @Override
    protected void init() {
        long emeralds = data.cents() / 100;
        Button take = Button.builder(Component.translatable("busybusiness.till.take", emeralds), b ->
                PacketDistributor.sendToServer(new ActionPayload(ActionPayload.Action.TAKE_FROM_TILL, data.pos(), "",
                        Map.of()))).bounds(width / 2 - 80, height / 2, 160, 20).build();
        take.active = emeralds > 0;
        addRenderableWidget(take);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 50, height / 2 + 28, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 50, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("busybusiness.till.holds", Money.format(data.cents())),
                width / 2, height / 2 - 30, 0xE0E0E0);
        g.drawCenteredString(font, Component.translatable("busybusiness.till.note"), width / 2, height / 2 - 16,
                0xA0A0A0);
    }
}
