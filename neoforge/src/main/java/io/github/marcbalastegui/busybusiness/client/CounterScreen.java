package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** The counter: the shop's state and yesterday's page (scrolls with the wheel). */
public final class CounterScreen extends Screen {
    private final CounterPayload data;
    private final TextPanel text = new TextPanel();

    CounterScreen(CounterPayload data) {
        super(data.title());
        this.data = data;
    }

    @Override
    protected void init() {
        text.set(font, data.lines(), Math.min(320, width - 40));
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        text.scroll(scrollY, height - 80);
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        text.draw(g, font, width / 2 - Math.min(320, width - 40) / 2, 34, height - 80);
    }

    /** Lines of text wrapped to a width, drawn with a scroll offset. */
    static final class TextPanel {
        static final int LINE = 11;
        private final List<FormattedCharSequence> wrapped = new ArrayList<>();
        private int scroll;

        void set(net.minecraft.client.gui.Font font, List<Component> lines, int width) {
            wrapped.clear();
            for (Component line : lines) {
                if (line.getString().isEmpty()) wrapped.add(FormattedCharSequence.EMPTY);
                else wrapped.addAll(font.split(line, width));
            }
            scroll = 0;
        }

        int lines() { return wrapped.size(); }

        void scroll(double amount, int height) {
            int max = Math.max(0, wrapped.size() - Math.max(1, height / LINE));
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
        }

        void draw(GuiGraphics g, net.minecraft.client.gui.Font font, int x, int y, int height) {
            int end = Math.min(wrapped.size(), scroll + Math.max(1, height / LINE));
            for (int i = scroll; i < end; i++) {
                g.drawString(font, wrapped.get(i), x, y, 0xE0E0E0);
                y += LINE;
            }
        }
    }
}
