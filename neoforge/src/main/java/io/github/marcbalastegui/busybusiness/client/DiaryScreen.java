package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.DiaryPayload;
import io.github.marcbalastegui.busybusiness.network.MagnifierActionPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The diary of the villager the player follows (docs/gui/Lupa_seguir_GUI.png): a ruled sheet with a red margin on a
 * board. Every line is something they did with their money that day, with the hour, and what it added or took.
 */
public final class DiaryScreen extends Screen {
    private static final int ROW = 13;
    private static final int ROWS = 9;
    /** From the panel's left edge: the sheet's text, the column after the margin and the right edge of the figures. */
    private static final int LEFT = 14;
    private static final int COLUMN = 53;
    private static final int RIGHT = 284;

    private final DiaryPayload data;
    private int px;
    private int py;
    private int first;

    DiaryScreen(DiaryPayload data) {
        super(Component.translatable("busybusiness.magnifier.diary", data.name()));
        this.data = data;
        first = Math.max(0, data.lines().size() - ROWS); // the last things first in sight
    }

    @Override
    protected void init() {
        px = panelX(width);
        py = Math.max(8, (height - PANEL_H - 16) / 2);
        if (py + PANEL_H + 18 <= height) {
            addRenderableWidget(new OfficeButton(px + PANEL_W - 76, py + PANEL_H + 1, 70, 16, Wood.OAK,
                    Component.translatable("busybusiness.magnifier.to_overview"),
                    () -> PacketDistributor.sendToServer(MagnifierActionPayload.of(MagnifierActionPayload.Action.OVERVIEW))));
        }
    }

    static String clock(int minutes) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("busybusiness.magnifier.diary." + key, args);
    }

    private void emerald(GuiGraphics g, int y) { smallItem(g, new ItemStack(Items.EMERALD), px + RIGHT - 10, y - 2); }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(sprite("clipboard"), px, py, PANEL_W + 3, PANEL_H + 3);
        banner(g, font, title, px + PANEL_W / 2, py - 6, 220);
        paper(g, px + 8, py + 14, PANEL_W - 14, PANEL_H - 20, false);
        int x = px + LEFT, column = px + COLUMN, right = px + RIGHT - 12;
        // The head of the sheet: the day, the columns and what they started with.
        g.drawString(font, t("day", data.day()), x, py + 19, INK, false);
        g.drawString(font, t("what"), column, py + 19, FAINT, false);
        textRight(g, font, t("how_much").getString(), px + RIGHT, py + 19, FAINT);
        g.drawString(font, clock(data.start()), x, py + 31, LABEL, false);
        smallItem(g, new ItemStack(Items.BUNDLE), column, py + 29);
        g.drawString(font, t("starts"), column + 15, py + 31, LABEL, false);
        textRight(g, font, Money.format(data.purse()), right, py + 31, INK);
        emerald(g, py + 31);
        int top = py + 41;
        for (int i = 0; i <= ROWS; i++) g.hLine(px + 10, px + PANEL_W - 9, top + ROW * i, 0xFFC4D0E4);
        g.vLine(px + COLUMN - 4, py + 15, py + PANEL_H - 8, 0xFFE0A0A0);
        for (int i = 0; i < ROWS && first + i < data.lines().size(); i++) {
            DiaryPayload.Line l = data.lines().get(first + i);
            int y = top + 4 + ROW * i;
            g.drawString(font, l.time() < 0 ? t("night").getString() : clock(l.time()), x, y, LABEL, false);
            smallItem(g, goodItem(l.item()), column, y - 2);
            String amount = l.cents() == 0 ? "" : (l.cents() > 0 ? "+" : "-") + Money.format(Math.abs(l.cents()));
            int room = right - font.width(amount) - 4 - column - 15;
            text(g, font, l.text(), column + 15, y, l.cents() == 0 ? FAINT : INK, room);
            if (l.cents() == 0) continue;
            textRight(g, font, amount, right, y, l.cents() > 0 ? MONEY_IN : MONEY_OUT);
            emerald(g, y);
        }
        if (data.lines().isEmpty()) {
            g.drawString(font, t("nothing_yet"), column, top + 4, FAINT, false);
        }
        int end = top + ROW * ROWS + 4;
        g.hLine(px + 10, px + PANEL_W - 9, end - 1, 0xFF8A7448);
        smallItem(g, new ItemStack(Items.BUNDLE), column, end + 3);
        g.drawString(font, t(data.closed() ? "ends" : "so_far"), column + 15, end + 5, LABEL, false);
        textRight(g, font, Money.format(data.now()), right, end + 5, INK);
        emerald(g, end + 5);
        if (data.lines().size() > ROWS) {
            g.drawString(font, (first + ROWS) + "/" + data.lines().size(), x, end + 5, FAINT, false);
        }
        if (py + PANEL_H + 14 <= height) {
            g.drawString(font, fit(font, t("your_shops", data.purchases(), data.leftEmpty()), 218), px + 4, py + PANEL_H + 6, 0xF0F4E0);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().pushPose();
        g.pose().translate(px + PANEL_W - 30, py - 14, 100);
        g.renderItem(new ItemStack(ModContent.MAGNIFIER.get()), 0, 0);
        g.pose().popPose();
        int row = Math.floorDiv(mouseY - py - 42, ROW);
        if (in(mouseX, mouseY, px + COLUMN, py + 42, RIGHT - COLUMN, ROW * ROWS) && first + row < data.lines().size()) {
            DiaryPayload.Line l = data.lines().get(first + row);
            // Only when it did not fit.
            if (font.width(l.text()) > RIGHT - COLUMN - 60) g.renderTooltip(font, l.text(), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        first = Mth.clamp(first - (int) Math.signum(dy), 0, Math.max(0, data.lines().size() - ROWS));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (MagnifierKey.KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
