package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ContractPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * A supply contract, read from its paper copy (docs/GUI_TIENDA_Y_PAPELES.md): the deal drawn as a strip (the
 * supplier, the good and how many a day, the counter), the terms with dotted leaders, and two signatures: the
 * company's and the supplier's cross. A contract that no longer runs is paler and struck through in red.
 */
public final class ContractScreen extends Screen {
    private static final int W = 220;
    private static final int H = 196;

    private final ContractPayload data;
    private int x0;
    private int y0;

    ContractScreen(ContractPayload data) {
        super(Component.translatable("busybusiness.contract.title"));
        this.data = data;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(4, (height - H - 26) / 2);
        addRenderableWidget(fold(width / 2, y0 + H + 4, this::onClose));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(paperSprite("sheet"), x0, y0, W, H);
        String title = fit(font, this.title, W - 50);
        g.drawString(font, title, x0 + (W - font.width(title)) / 2, y0 + 10, INK, false);
        g.fill(x0 + 40, y0 + 22, x0 + W - 40, y0 + 23, 0xFF000000 | FAINT);

        // The deal: supplier >>> good x N / day >>> counter.
        g.fill(x0 + 10, y0 + 28, x0 + W - 12, y0 + 60, 0xFFE8D8B0);
        boolean company = !data.producer().isEmpty();
        if (company) {
            g.blitSprite(sprite("logo_" + data.producer()), x0 + 13, y0 + 32, 24, 24);
        } else {
            g.pose().pushPose();
            g.pose().translate(x0 + 18, y0 + 34, 0);
            g.pose().scale(2, 2, 1);
            CounterScreen.face(g, data.professionId(), 0, 0);
            g.pose().popPose();
        }
        int x = x0 + 40;
        g.drawString(font, ">>>", x, y0 + 41, FAINT, false);
        x += font.width(">>>") + 4;
        g.renderItem(goodItem(data.goodId()), x, y0 + 36);
        x += 18;
        String perDay = Component.translatable(company ? "busybusiness.contract.units_week"
                : "busybusiness.contract.per_day", data.units()).getString();
        g.drawString(font, perDay, x, y0 + 41, INK, false);
        x += font.width(perDay) + 6;
        g.drawString(font, ">>>", x, y0 + 41, FAINT, false);
        g.renderItem(new ItemStack(ModContent.COUNTER.get()), Math.min(x + font.width(">>>") + 4, x0 + W - 34), y0 + 36);
        g.blitSprite(paperSprite("wax_seal_small"), x0 + W - 22, y0 + 20, 13, 13);

        // The terms.
        int y = y0 + 68;
        term(g, "busybusiness.contract.supplier", data.trade(), y);
        term(g, "busybusiness.contract.from", Component.translatable("busybusiness.contract.day", data.from()), y += 14);
        term(g, "busybusiness.contract.to", Component.translatable("busybusiness.contract.day", data.to()), y += 14);
        term(g, "busybusiness.contract.price", data.weekly() > 0
                ? Component.translatable("busybusiness.contract.per_week", Money.format(data.weekly()))
                : Component.literal("-"), y += 14);
        term(g, "busybusiness.contract.paid", Component.translatable("busybusiness.contract.by_bank"), y += 14);

        // Signatures: the company's wavy line, the supplier's cross.
        int sy = y0 + 148;
        text(g, font, Component.translatable("busybusiness.contract.company"), x0 + 14, sy, LABEL, 90);
        signature(g, x0 + 16, sy + 13, 30);
        signLine(g, x0 + 14, sy + 20, 86);
        text(g, font, data.trade(), x0 + 120, sy, LABEL, 86);
        if (company || !data.professionId().isEmpty()) g.blitSprite(paperSprite("mark_x"), x0 + 156, sy + 10, 9, 9);
        signLine(g, x0 + 120, sy + 20, 86);

        if (!data.running()) {
            // No longer runs: paler, and a red line from corner to corner.
            g.fill(x0 + 2, y0 + 2, x0 + W - 6, y0 + H - 6, 0x70F4ECDC);
            for (int i = 0; i < W - 16; i++) {
                int py = y0 + 6 + i * (H - 18) / (W - 16);
                g.fill(x0 + 6 + i, py, x0 + 8 + i, py + 2, 0xFFB03020);
            }
            Component why = Component.translatable("busybusiness.contract.status." + data.status());
            String s = fit(font, why, W - 30);
            g.drawString(font, s, x0 + (W - font.width(s)) / 2, y0 + H - 18, 0xB03020, false);
        }
    }

    /** "Label ........ value": the label on the left, the value on the right, dots between. */
    private void term(GuiGraphics g, String label, Component value, int y) {
        String l = fit(font, Component.translatable(label), 90);
        String v = fit(font, value, W - 40 - font.width(l));
        int left = x0 + 14, right = x0 + W - 14;
        g.drawString(font, l, left, y, LABEL, false);
        g.drawString(font, v, right - font.width(v), y, INK, false);
        for (int x = left + font.width(l) + 2; x < right - font.width(v) - 2; x += 2) {
            g.fill(x, y + 7, x + 1, y + 8, 0xFF000000 | FAINT);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
