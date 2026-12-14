package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.LicencePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * A licence, read from its paper (docs/GUI_TIENDA_Y_PAPELES.md): a parchment with a gilt border, the sector's item
 * in the middle, whose name it is in, the weekly fee and its standing, and a gold seal whose ribbons hang over the
 * bottom edge. A licence that no longer exists is paler and struck through in red, like a contract that ended.
 */
public final class LicenceScreen extends Screen {
    private static final int W = 240;
    private static final int H = 170;
    private static final int TITLE = 0x6E3410;

    private final LicencePayload data;
    private int x0;
    private int y0;

    LicenceScreen(LicencePayload data) {
        super(Component.translatable("busybusiness.licence.title"));
        this.data = data;
    }

    private boolean isVoid() { return data.status().equals("void"); }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(4, (height - H - 14) / 2);
        addRenderableWidget(new OfficeButton(x0 + 16, y0 + H - 34, 60, 20, Wood.OAK,
                Component.translatable("busybusiness.licence.close"), this::onClose));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(paperSprite("certificate"), x0, y0, W, H);

        // "LICENCE", at double size.
        String title = fit(font, this.title, (W - 40) / 2);
        g.pose().pushPose();
        g.pose().translate(x0 + (W - font.width(title) * 2) / 2f, y0 + 14, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, title, 0, 0, TITLE, false);
        g.pose().popPose();
        if (data.day() >= 0) {
            textRight(g, font, Component.translatable("busybusiness.letter.day", data.day()).getString(),
                    x0 + W - 16, y0 + 14, FAINT);
        }

        // The sector's item at 32x32, and the sector.
        g.pose().pushPose();
        g.pose().translate(x0 + W / 2f - 16, y0 + 34, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(sectorItem(data.sector()), 0, 0);
        g.pose().popPose();
        centred(g, Component.translatable("busybusiness.licence.sector",
                Component.translatable("busybusiness.sector." + data.sector())), y0 + 70, INK);

        // Whose it is.
        centred(g, Component.translatable("busybusiness.licence.in_name_of"), y0 + 84, LABEL);
        centred(g, Component.literal(data.company()), y0 + 95, LetterScreen.BLUE);

        // The terms: fee and standing.
        if (!isVoid()) {
            term(g, Component.translatable("busybusiness.licence.fee"),
                    Component.translatable("busybusiness.contract.per_week", Money.format(data.weeklyFee())),
                    INK, y0 + 112);
            boolean ok = data.status().equals("active");
            term(g, Component.translatable("busybusiness.licence.status"),
                    Component.translatable("busybusiness.licence.status." + data.status()),
                    ok ? MONEY_IN : MONEY_OUT, y0 + 124);
        }

        // The gold seal, its ribbons hanging over the bottom edge.
        g.blitSprite(paperSprite("gold_seal"), x0 + W - 46, y0 + H - 30, 25, 42);

        if (isVoid()) {
            g.fill(x0 + 2, y0 + 2, x0 + W - 4, y0 + H - 4, 0x70F4ECDC);
            for (int i = 0; i < W - 20; i++) {
                int py = y0 + 8 + i * (H - 20) / (W - 20);
                g.fill(x0 + 10 + i, py, x0 + 12 + i, py + 2, 0xFFB03020);
            }
            centred(g, Component.translatable("busybusiness.licence.status.void"), y0 + 118, 0xB03020);
        }
    }

    private void centred(GuiGraphics g, Component text, int y, int colour) {
        String s = fit(font, text, W - 40);
        g.drawString(font, s, x0 + (W - font.width(s)) / 2, y, colour, false);
    }

    /** "Label ........ value", between the border and the seal. */
    private void term(GuiGraphics g, Component label, Component value, int colour, int y) {
        int left = x0 + 30, right = x0 + W - 54;
        String l = fit(font, label, 80);
        String v = fit(font, value, right - left - font.width(l) - 8);
        g.drawString(font, l, left, y, LABEL, false);
        g.drawString(font, v, right - font.width(v), y, colour, false);
        for (int x = left + font.width(l) + 2; x < right - font.width(v) - 2; x += 2) {
            g.fill(x, y + 7, x + 1, y + 8, 0xFF000000 | FAINT);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
