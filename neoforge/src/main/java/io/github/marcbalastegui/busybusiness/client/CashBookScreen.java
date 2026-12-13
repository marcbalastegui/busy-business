package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.CashBookPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The company's cash book (DESIGN.md 4.9), open on the desk: two pages at a time, a day or a weekly summary on each
 * (a long day goes on over the next page). It opens at the last page; the arrows, the mouse wheel and the arrow
 * keys turn the pages.
 */
public final class CashBookScreen extends Screen {
    private static final int BOOK_W = 284;
    private static final int BOOK_H = 184;
    private static final int LINE_H = 10;

    /** One side of the book: a heading and the lines that fit. */
    private record Leaf(Component heading, boolean summary, boolean continued, List<FormattedCharSequence> lines) {}

    private final CashBookPayload data;
    private final List<Leaf> leaves = new ArrayList<>();
    /** The left leaf of the open spread (always even). */
    private int spread;
    private int bx;
    private int by;
    private OfficeButton back;
    private OfficeButton forward;

    CashBookScreen(CashBookPayload data) {
        super(data.title());
        this.data = data;
    }

    private int pageWidth() {
        return (BOOK_W - 10) / 2 - 16;
    }

    private int linesPerLeaf() {
        return (BOOK_H - 8 - 34) / LINE_H;
    }

    @Override
    protected void init() {
        bx = (width - BOOK_W) / 2;
        by = Math.max(14, (height - BOOK_H) / 2);
        boolean first = leaves.isEmpty();
        leaves.clear();
        for (CashBookPayload.Page p : data.pages()) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (Component c : p.lines()) {
                if (c.getString().isEmpty()) lines.add(FormattedCharSequence.EMPTY);
                else lines.addAll(font.split(c, pageWidth()));
            }
            int n = linesPerLeaf();
            boolean continued = false;
            do {
                List<FormattedCharSequence> part = lines.subList(0, Math.min(n, lines.size()));
                leaves.add(new Leaf(p.heading(), p.summary(), continued, List.copyOf(part)));
                lines = new ArrayList<>(lines.subList(part.size(), lines.size()));
                continued = true;
            } while (!lines.isEmpty());
        }
        if (first) spread = Math.max(0, (leaves.size() - 1) / 2 * 2);
        spread = Math.min(spread, Math.max(0, (leaves.size() - 1) / 2 * 2));
        back = addRenderableWidget(new OfficeButton(bx + 6, by + BOOK_H - 18, 18, 13, Wood.DARK_OAK,
                Component.literal("<"), () -> turn(-2)));
        forward = addRenderableWidget(new OfficeButton(bx + BOOK_W - 24, by + BOOK_H - 18, 18, 13, Wood.DARK_OAK,
                Component.literal(">"), () -> turn(2)));
        update();
    }

    private void turn(int by) {
        spread = Math.max(0, Math.min(Math.max(0, (leaves.size() - 1) / 2 * 2), spread + by));
        update();
    }

    private void update() {
        back.active = spread > 0;
        forward.active = spread + 2 < leaves.size();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        openBook(g, "book_cover_leather_r", bx, by, BOOK_W, BOOK_H);
        int half = (BOOK_W - 10) / 2;
        for (int side = 0; side < 2; side++) {
            int i = spread + side;
            if (i >= leaves.size()) break;
            Leaf leaf = leaves.get(i);
            int x = bx + 12 + side * (half + 2);
            int y = by + 12;
            Component heading = leaf.continued()
                    ? Component.translatable("busybusiness.book.continued", leaf.heading()) : leaf.heading();
            g.drawString(font, fit(font, heading, pageWidth()), x, y, leaf.summary() ? MONEY_IN : INK, false);
            g.hLine(x, x + pageWidth(), y + 10, 0xFF000000 | RULE);
            int ly = y + 15;
            for (FormattedCharSequence line : leaf.lines()) {
                g.drawString(font, line, x, ly, INK, false);
                ly += LINE_H;
            }
            String number = (i + 1) + "/" + leaves.size();
            int nx = side == 0 ? x + 18 : x + pageWidth() - font.width(number) - 18;
            g.drawString(font, number, nx, by + BOOK_H - 16, FAINT, false);
        }
        banner(g, font, data.title(), bx + BOOK_W / 2, by - 8, BOOK_W - 20);
        if (!data.accountant()) {
            Component note = Component.translatable("busybusiness.book.no_accountant");
            g.drawString(font, fit(font, note, BOOK_W), bx + (BOOK_W - Math.min(BOOK_W, font.width(note))) / 2,
                    by + BOOK_H + 4, 0xFFFFFFFF, true);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            turn(scrollY > 0 ? -2 : 2);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            turn(-2);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(2);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
