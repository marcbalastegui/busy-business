package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.BankbookPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The bankbook in the hand (docs/GUI_TIENDA_Y_PAPELES.md): the same green book as at the bank, without the desk.
 * Two bookmarks: the account (balance, loan, direct debits) and the loan (what is left, mortgages, bills not paid).
 * The right page lists the movements, newest first, a page at a time. An old bankbook (the account has a newer
 * one) shows faded and says so: the newest one is the one that counts.
 */
public final class BankbookScreen extends Screen {
    private static final int W = 240;
    private static final int H = 160;
    private static final int ROWS = 7;
    private static final int ROW_H = 15;
    private static final int PAGE_W = 100;

    private final BankbookPayload data;
    /** The movements, newest first. */
    private final List<BankbookPayload.Entry> moves;
    /** The open bookmark; it stays for the next time the bankbook is opened. */
    static boolean loanTab;
    private int page;
    private int bx;
    private int by;
    private OfficeButton back;
    private OfficeButton forward;
    private final List<OfficeUi.Tab> tabs = new ArrayList<>();

    BankbookScreen(BankbookPayload data) {
        super(Component.translatable("item.busybusiness.bankbook"));
        this.data = data;
        this.moves = new ArrayList<>(data.entries());
        java.util.Collections.reverse(moves);
    }

    private int pages() {
        return Math.max(1, (moves.size() + ROWS - 1) / ROWS);
    }

    @Override
    protected void init() {
        bx = (width - W) / 2;
        by = Math.max(24, (height - H) / 2);
        tabs.clear();
        tabs.add(addRenderableWidget(new OfficeUi.Tab(bx + 8, by - 19, "tab_leather_g",
                new ItemStack(io.github.marcbalastegui.busybusiness.ModContent.BANKBOOK.get()),
                Component.translatable("busybusiness.bankbook.tab.account"), () -> select(false))));
        tabs.add(addRenderableWidget(new OfficeUi.Tab(bx + 32, by - 19, "tab_leather_g", new ItemStack(Items.GOLD_INGOT),
                Component.translatable("busybusiness.bankbook.tab.loan"), () -> select(true))));
        back = addRenderableWidget(new OfficeButton(bx + W - 50, by + H - 24, 18, 14, Wood.DARK_OAK,
                Component.literal("<"), () -> turn(-1)));
        forward = addRenderableWidget(new OfficeButton(bx + W - 29, by + H - 24, 18, 14, Wood.DARK_OAK,
                Component.literal(">"), () -> turn(1)));
        select(loanTab);
        update();
    }

    private void select(boolean loan) {
        loanTab = loan;
        tabs.get(0).selected = !loan;
        tabs.get(1).selected = loan;
    }

    private void turn(int by) {
        page = Math.max(0, Math.min(pages() - 1, page + by));
        update();
    }

    private void update() {
        back.active = page > 0;
        forward.active = page + 1 < pages();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        openBook(g, "book_cover_leather_g", bx, by, W, H);
        int lx = bx + 10, ly = by + 10;
        // The company in blue, and whose account this is.
        g.drawString(font, fit(font, data.company(), PAGE_W), lx, ly, LetterScreen.BLUE, false);
        text(g, font, Component.translatable("busybusiness.bankbook.account"), lx, ly + 11, FAINT, PAGE_W);
        g.hLine(lx, lx + PAGE_W, ly + 22, 0xFF000000 | RULE);
        if (loanTab) loanPage(g, lx, ly + 27);
        else accountPage(g, lx, ly + 27);
        movesPage(g, bx + W / 2 + 6, ly);
        // An old bankbook: faded pages (the buttons, drawn later, stay as they are).
        if (data.voided()) g.fill(bx + 3, by + 3, bx + W - 4, by + H - 5, 0x99F4ECD8);
    }

    private void accountPage(GuiGraphics g, int x, int y) {
        Component label = Component.translatable("busybusiness.bank.balance_label");
        g.drawString(font, label, x, y, LABEL, false);
        String balance = Money.format(data.balance());
        int colour = data.balance() < 0 ? MONEY_OUT : MONEY_IN;
        if (font.width(balance) * 2 <= PAGE_W) big(g, font, balance, x, y + 13, colour, false);
        else g.drawString(font, balance, x, y + 17, colour, false);

        if (!data.voided()) g.renderItem(new ItemStack(Items.EMERALD), x + font.width(label) + 2, y - 4);
        g.drawString(font, fit(font, Component.translatable("busybusiness.bank.loan_label"), PAGE_W), x, y + 36, LABEL, false);
        if (data.loanLeft() > 0) {
            String left = Money.format(data.loanLeft());
            g.drawString(font, left, x, y + 46, MONEY_OUT, false);
            text(g, font, Component.translatable("busybusiness.bankbook.weeks", data.loanWeeks()),
                    x + font.width(left) + 6, y + 46, FAINT, PAGE_W - font.width(left) - 6);
        } else {
            text(g, font, Component.translatable("busybusiness.bank.none_m"), x, y + 46, FAINT, PAGE_W);
        }

        g.drawString(font, fit(font, Component.translatable("busybusiness.bankbook.debits"), PAGE_W), x, y + 60, LABEL, false);
        List<BankbookPayload.Debit> debits = data.debits();
        if (debits.isEmpty()) {
            text(g, font, Component.translatable("busybusiness.bankbook.no_debits"), x, y + 72, FAINT, PAGE_W);
            return;
        }
        for (int i = 0; i < Math.min(2, debits.size()); i++) {
            int dy = y + 69 + i * 17;
            if (i == 1 && debits.size() > 2) {
                text(g, font, Component.translatable("busybusiness.bankbook.more_debits", debits.size() - 1),
                        x + 2, dy + 5, FAINT, PAGE_W);
                break;
            }
            BankbookPayload.Debit d = debits.get(i);
            if (!data.voided()) g.renderItem(item(d.itemId()), x, dy);
            text(g, font, d.who(), x + 18, dy + 5, INK, PAGE_W - 18);
        }
    }

    private void loanPage(GuiGraphics g, int x, int y) {
        g.drawString(font, fit(font, Component.translatable("busybusiness.bankbook.loan_left"), PAGE_W), x, y, LABEL, false);
        if (data.loanLeft() > 0) {
            String left = Money.format(data.loanLeft());
            if (font.width(left) * 2 <= PAGE_W) big(g, font, left, x, y + 11, MONEY_OUT, false);
            else g.drawString(font, left, x, y + 15, MONEY_OUT, false);
            text(g, font, Component.translatable("busybusiness.bankbook.installment", Money.format(data.loanWeekly())),
                    x, y + 30, INK, PAGE_W);
            text(g, font, Component.translatable("busybusiness.bankbook.weeks_left", data.loanWeeks()),
                    x, y + 40, FAINT, PAGE_W);
        } else {
            text(g, font, Component.translatable("busybusiness.bank.none_m"), x, y + 13, FAINT, PAGE_W);
        }
        // Mortgages and unpaid bills: a count on the label's line; the lines themselves in the tooltip.
        count(g, "busybusiness.bank.mortgages_label", data.pledged().size(), x, y + 56);
        count(g, "busybusiness.bankbook.unpaid", data.openBills().size(), x, y + 70);
    }

    private void count(GuiGraphics g, String label, int n, int x, int y) {
        String number = Integer.toString(n);
        g.drawString(font, fit(font, Component.translatable(label), PAGE_W - font.width(number) - 4), x, y, LABEL, false);
        textRight(g, font, number, x + PAGE_W, y, n == 0 ? FAINT : MONEY_OUT);
        g.hLine(x, x + PAGE_W, y + 10, 0xFF000000 | RULE);
    }

    private void movesPage(GuiGraphics g, int x, int y) {
        g.drawString(font, fit(font, Component.translatable("busybusiness.bank.moves"), PAGE_W - 24), x, y, LABEL, false);
        textRight(g, font, (page + 1) + "/" + pages(), x + PAGE_W, y, FAINT);
        int ry = y + 14;
        if (moves.isEmpty()) text(g, font, Component.translatable("busybusiness.passbook.empty"), x, ry, FAINT, PAGE_W);
        for (BankbookPayload.Entry e : pageMoves()) {
            String day = Integer.toString(e.day());
            String amount = e.amount() == 0 ? "·" : (e.amount() > 0 ? "+" : "") + Money.format(e.amount());
            int aw = font.width(amount);
            g.drawString(font, day, x, ry, FAINT, false);
            int cx = x + Math.max(14, font.width(day) + 4);
            text(g, font, e.concept(), cx, ry, INK, x + PAGE_W - aw - 3 - cx);
            textRight(g, font, amount, x + PAGE_W, ry, e.amount() > 0 ? MONEY_IN : e.amount() < 0 ? MONEY_OUT : FAINT);
            g.hLine(x, x + PAGE_W, ry + 10, 0xFF000000 | RULE);
            ry += ROW_H;
        }
    }

    private List<BankbookPayload.Entry> pageMoves() {
        int from = Math.min(moves.size(), page * ROWS);
        return moves.subList(from, Math.min(moves.size(), from + ROWS));
    }

    private static ItemStack item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        // Tooltips: a movement's full line, and the debits that did not fit.
        int x = bx + W / 2 + 6, ry = by + 10 + 14;
        for (BankbookPayload.Entry e : pageMoves()) {
            if (in(mouseX, mouseY, x, ry - 2, PAGE_W, ROW_H)) g.renderTooltip(font, e.full(), mouseX, mouseY);
            ry += ROW_H;
        }
        if (!loanTab && data.debits().size() > 2 && in(mouseX, mouseY, bx + 10, by + 37 + 69 + 17, PAGE_W, 16)) {
            List<Component> rest = new ArrayList<>();
            for (BankbookPayload.Debit d : data.debits().subList(1, data.debits().size())) rest.add(d.who());
            g.renderComponentTooltip(font, rest, mouseX, mouseY);
        }
        if (loanTab && !data.pledged().isEmpty() && in(mouseX, mouseY, bx + 10, by + 37 + 54, PAGE_W, 12)) {
            g.renderComponentTooltip(font, data.pledged(), mouseX, mouseY);
        }
        if (loanTab && !data.openBills().isEmpty() && in(mouseX, mouseY, bx + 10, by + 37 + 68, PAGE_W, 12)) {
            g.renderComponentTooltip(font, data.openBills(), mouseX, mouseY);
        }
        if (data.voided()) {
            // The stamp on the left page, over everything.
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            Component voided = Component.translatable("busybusiness.bankbook.voided");
            String s = fit(font, voided, PAGE_W - 8);
            int left = bx + 10, top = by + 64;
            g.fill(left, top, left + PAGE_W, top + 18, 0xFFFBF6EA);
            g.renderOutline(left, top, PAGE_W, 18, 0xFF000000 | MONEY_OUT);
            g.drawString(font, s, left + (PAGE_W - font.width(s)) / 2, top + 5, MONEY_OUT, false);
            g.pose().popPose();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            turn(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            turn(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
