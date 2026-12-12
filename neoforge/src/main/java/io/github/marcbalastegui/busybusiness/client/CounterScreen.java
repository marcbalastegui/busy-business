package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The counter: choose the shop's sector the first time; afterwards, yesterday's page (scrolls with the wheel). */
public final class CounterScreen extends Screen {
    private static final int LINE = 11;
    private final CounterPayload data;
    private final List<FormattedCharSequence> wrapped = new ArrayList<>();
    private int scroll;

    CounterScreen(CounterPayload data) {
        super(data.title());
        this.data = data;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        if (data.needsSector()) {
            List<String> sectors = BusyBusiness.CATALOG.goods().stream().map(Good::sector).distinct().toList();
            int y = height / 2 - sectors.size() * 12;
            for (String sector : sectors) {
                addRenderableWidget(Button.builder(Component.translatable("busybusiness.sector." + sector), b -> {
                    PacketDistributor.sendToServer(new ActionPayload(ActionPayload.Action.CHOOSE_SECTOR, data.pos(),
                            sector, Map.of()));
                }).bounds(cx - 80, y, 160, 20).build());
                y += 24;
            }
        } else {
            wrapped.clear();
            for (Component line : data.lines()) {
                if (line.getString().isEmpty()) wrapped.add(FormattedCharSequence.EMPTY);
                else wrapped.addAll(font.split(line, Math.min(320, width - 40)));
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    private int visibleLines() {
        return Math.max(1, (height - 80) / LINE);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, wrapped.size() - visibleLines());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        if (data.needsSector()) {
            g.drawCenteredString(font, Component.translatable("busybusiness.counter.choose_sector"), width / 2,
                    height / 2 - 60, 0xE0E0E0);
            return;
        }
        int x = width / 2 - Math.min(320, width - 40) / 2;
        int y = 34;
        int end = Math.min(wrapped.size(), scroll + visibleLines());
        for (int i = scroll; i < end; i++) {
            g.drawString(font, wrapped.get(i), x, y, 0xE0E0E0);
            y += LINE;
        }
    }
}
