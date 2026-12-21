package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.LicencePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * A licence, read from its paper (docs/GUI_TIENDA_Y_PAPELES.md): a certificate with an orange border, the sector's
 * item in the middle, whose it is, the fee a week and whether it is in order. A gold seal with ribbons hangs at the
 * bottom right; "Close" sits inside the border, bottom left.
 */
public final class LicenceScreen extends Screen {
    private static final int W = 240;
    private static final int H = 170;
    private static final int TITLE = 0x6E3410;

    private final LicencePayload data;
    private int x0;
    private int y0;

    LicenceScreen(LicencePayload data) {
        super(Component.translatable("item.busybusiness.licence"));
        this.data = data;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(4, (height - H) / 2);
        addRenderableWidget(new OfficeButton(x0 + 14, y0 + H - 34, 76, 20, Wood.OAK,
                Component.translatable("busybusiness.licence.close"), this::onClose));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(paperSprite("certificate"), x0, y0, W, H);
        int cx = x0 + W / 2;
        centred(g, Component.translatable("busybusiness.licence.title"), cx, y0 + 16, TITLE);
        // The sector's item at 32 x 32.
        g.pose().pushPose();
        g.pose().translate(cx - 16, y0 + 30, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(sectorItem(data.sector()), 0, 0);
        g.pose().popPose();
        centred(g, Component.translatable("busybusiness.licence.sector",
                Component.translatable("busybusiness.sector." + data.sector())), cx, y0 + 68, INK);
        centred(g, Component.translatable("busybusiness.licence.holder"), cx, y0 + 82, FAINT);
        centred(g, Component.literal(data.company()), cx, y0 + 93, LetterScreen.BLUE);

        int lx = x0 + 16, vx = x0 + 70;
        g.drawString(font, fit(font, Component.translatable("busybusiness.licence.fee"), vx - lx - 4), lx, y0 + 110, LABEL, false);
        text(g, font, Component.translatable("busybusiness.contract.per_week", Money.format(data.weekly())),
                vx, y0 + 110, INK, 90);
        g.drawString(font, fit(font, Component.translatable("busybusiness.licence.status"), vx - lx - 4), lx, y0 + 122, LABEL, false);
        text(g, font, Component.translatable("busybusiness.licence.status." + data.status()), vx, y0 + 122,
                data.status().equals("active") ? MONEY_IN : MONEY_OUT, 90);
        // The gold seal, its ribbons hanging out over the bottom edge.
        g.blitSprite(paperSprite("gold_seal"), x0 + W - 52, y0 + H - 34, 25, 42);
        if (!data.status().equals("active")) {
            // Not in order: the certificate is paler (the button, drawn later, stays as it is).
            g.fill(x0 + 4, y0 + 4, x0 + W - 6, y0 + H - 6, 0x50F4ECDC);
        }
    }

    private void centred(GuiGraphics g, Component text, int cx, int y, int colour) {
        String s = fit(font, text, W - 40);
        g.drawString(font, s, cx - font.width(s) / 2, y, colour, false);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
