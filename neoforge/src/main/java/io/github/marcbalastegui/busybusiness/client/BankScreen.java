package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.BankActionPayload;
import io.github.marcbalastegui.busybusiness.network.BankPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The bank (docs/GUI_OFICINAS.md): the banker's desk with the company's passbook open on it and a sheet on the
 * right to put money in or take it out, borrow or mortgage a plot. Amounts are chosen with buttons, never typed.
 */
public final class BankScreen extends Screen {
    enum Section { ACCOUNT, LOANS, MORTGAGES }

    private static final int ENTRIES_PER_PAGE = 6;
    /** The section stays chosen when the bank answers and the screen opens again. */
    static Section lastSection = Section.ACCOUNT;
    private static boolean lastDepositing = true;
    private static int lastMortgage;

    private final BankPayload data;
    private Section section = lastSection;
    private boolean depositing = lastDepositing;
    private int amount;
    private int weeks;
    private int mortgage = lastMortgage;
    /** Pages back from the newest in the passbook. */
    private int pageBack;
    private int px;
    private int py;
    private OfficeButton goldButton;
    private OfficeButton putButton;
    private OfficeButton takeButton;

    BankScreen(BankPayload data) {
        super(data.title());
        this.data = data;
        if (mortgage >= data.mortgages().size()) mortgage = 0;
        if (data.stage() != BankPayload.Stage.ACCOUNT) section = Section.ACCOUNT;
    }

    @Override
    protected void init() {
        clearWidgets();
        px = panelX(width);
        py = panelY(height);
        if (data.stage() != BankPayload.Stage.ACCOUNT) {
            if (data.stage() == BankPayload.Stage.NO_ACCOUNT) {
                gold(Component.translatable("busybusiness.bank.open"), () -> send(BankActionPayload.Action.OPEN_ACCOUNT, 0, 0, ""), true)
                        .item(new ItemStack(ModContent.BANKBOOK.get()));
            }
            return;
        }
        Section[] sections = Section.values();
        ItemStack[] icons = {new ItemStack(ModContent.BANKBOOK.get()), new ItemStack(Items.GOLD_INGOT),
                new ItemStack(ModContent.SUPPLY_CONTRACT.get())};
        for (int i = 0; i < sections.length; i++) {
            Section s = sections[i];
            Tab tab = new Tab(px + 18 + 24 * i, py + 18, "tab_leather_g", icons[i],
                    Component.translatable("busybusiness.bank.tab." + s.name().toLowerCase(java.util.Locale.ROOT)),
                    () -> choose(s));
            tab.selected = s == section;
            addRenderableWidget(tab);
        }
        int sx = px + 193;
        switch (section) {
            case ACCOUNT -> {
                putButton = addRenderableWidget(new OfficeButton(sx, py + 25, 44, 17, Wood.DARK_OAK,
                        Component.translatable("busybusiness.bank.put"), () -> setDepositing(true)).icon("in"));
                takeButton = addRenderableWidget(new OfficeButton(sx + 46, py + 25, 44, 17, Wood.DARK_OAK,
                        Component.translatable("busybusiness.bank.take"), () -> setDepositing(false)).icon("out"));
                putButton.selected = depositing;
                takeButton.selected = !depositing;
                steps(sx, py + 84, this::maxAmount);
                addRenderableWidget(new OfficeButton(sx + 60, py + 102, 30, 14, Wood.DARK_OAK,
                        Component.translatable("busybusiness.bank.all"), () -> {
                            amount = maxAmount();
                            refresh();
                        }));
                addRenderableWidget(new OfficeButton(sx, py + 128, 90, 14, Wood.DARK_OAK,
                        Component.translatable("busybusiness.bank.new_bankbook", Money.format(data.bankbookFee())),
                        () -> send(BankActionPayload.Action.NEW_BANKBOOK, 0, 0, "")));
                amount = Math.min(maxAmount(), 10);
                goldButton = gold(Component.empty(), () -> send(depositing ? BankActionPayload.Action.DEPOSIT
                        : BankActionPayload.Action.WITHDRAW, amount * 100L, 0, ""), false);
                goldButton.item(new ItemStack(Items.EMERALD));
            }
            case LOANS -> {
                if (data.loanLeft() > 0) {
                    gold(Component.translatable("busybusiness.bank.repay_short", Money.format(data.repayCost())),
                            () -> send(BankActionPayload.Action.REPAY, 0, 0, ""), true).item(new ItemStack(Items.GOLD_INGOT));
                } else {
                    weeks = data.offerWeeks();
                    amount = Math.min(maxAmount(), 10);
                    if (data.offerMax() > 0) loanForm(sx, py + 24);
                    goldButton = gold(Component.translatable("busybusiness.bank.borrow_short"),
                            () -> send(BankActionPayload.Action.LOAN, amount * 100L, weeks, ""), data.offerMax() >= 100);
                    goldButton.item(new ItemStack(Items.GOLD_INGOT));
                }
            }
            case MORTGAGES -> {
                int y = py + 24;
                for (int i = 0; i < Math.min(2, data.mortgages().size()); i++) {
                    int index = i;
                    OfficeButton b = addRenderableWidget(new OfficeButton(sx, y, 90, 14, Wood.DARK_OAK,
                            data.mortgages().get(i).label(), () -> {
                                mortgage = index;
                                lastMortgage = index;
                                init();
                            }).icon("check"));
                    b.icon = mortgage == i ? icon("check") : null;
                    b.selected = mortgage == i;
                    b.tip(data.mortgages().get(i).label());
                    y += 15;
                }
                if (!data.mortgages().isEmpty()) {
                    BankPayload.Mortgage m = data.mortgages().get(mortgage);
                    weeks = m.weeks();
                    amount = Math.min(maxAmount(), 10);
                    loanForm(sx, y);
                }
                if (data.loanLeft() == 0 && data.repayCost() > 0) {
                    addRenderableWidget(new OfficeButton(sx, py + 128, 90, 14, Wood.DARK_OAK,
                            Component.translatable("busybusiness.bank.repay_short", Money.format(data.repayCost())),
                            () -> send(BankActionPayload.Action.REPAY, 0, 0, "")));
                }
                goldButton = gold(Component.translatable("busybusiness.bank.mortgage_do"), () -> send(
                        BankActionPayload.Action.LOAN, amount * 100L, weeks, data.mortgages().get(mortgage).plot()),
                        !data.mortgages().isEmpty());
                goldButton.item(new ItemStack(ModContent.SUPPLY_CONTRACT.get()));
            }
        }
        refresh();
    }

    /** Amount with −10…+10 and weeks with − / +, for a loan or a mortgage; {@code top} is the amount's label. */
    private void loanForm(int sx, int top) {
        steps(sx, top + 34, this::maxAmount);
        addRenderableWidget(new OfficeButton(sx, top + 54, 17, 14, Wood.DARK_OAK, Component.empty(),
                () -> weeks = Math.max(1, weeks - 1)).icon("minus"));
        addRenderableWidget(new OfficeButton(sx + 73, top + 54, 17, 14, Wood.DARK_OAK, Component.empty(),
                () -> weeks = Math.min(maxWeeks(), weeks + 1)).icon("plus"));
    }

    /** The row of −10, −1, +1, +10. */
    private void steps(int x, int y, java.util.function.IntSupplier max) {
        int[] by = {-10, -1, 1, 10};
        for (int i = 0; i < by.length; i++) {
            int step = by[i];
            addRenderableWidget(new OfficeButton(x + 23 * i, y, 21, 17, Wood.DARK_OAK,
                    Component.literal((step > 0 ? "+" : "−") + Math.abs(step)), () -> {
                        amount = Math.max(0, Math.min(max.getAsInt(), amount + step));
                        refresh();
                    }));
        }
    }

    private OfficeButton gold(Component label, Runnable action, boolean active) {
        OfficeButton b = new OfficeButton(px + 188, py + 162, 101, 21, Wood.GOLD, label, action);
        b.active = active;
        return addRenderableWidget(b);
    }

    private void choose(Section s) {
        section = s;
        lastSection = s;
        init();
    }

    private void setDepositing(boolean value) {
        depositing = value;
        lastDepositing = value;
        putButton.selected = value;
        takeButton.selected = !value;
        amount = Math.min(amount, maxAmount());
        refresh();
    }

    /** Whole emeralds the chosen action allows. */
    private int maxAmount() {
        return switch (section) {
            case ACCOUNT -> depositing ? data.carried() : (int) Math.max(0, data.balance() / 100);
            case LOANS -> (int) (data.offerMax() / 100);
            case MORTGAGES -> data.mortgages().isEmpty() ? 0 : (int) (data.mortgages().get(mortgage).max() / 100);
        };
    }

    private int maxWeeks() {
        return section == Section.MORTGAGES && !data.mortgages().isEmpty() ? data.mortgages().get(mortgage).weeks()
                : data.offerWeeks();
    }

    private double rate() {
        return section == Section.MORTGAGES && !data.mortgages().isEmpty() ? data.mortgages().get(mortgage).rate()
                : data.offerRate();
    }

    private void refresh() {
        if (goldButton == null) return;
        if (section == Section.ACCOUNT) {
            goldButton.setMessage(Component.translatable(depositing ? "busybusiness.bank.do_deposit"
                    : "busybusiness.bank.do_withdraw", amount));
            goldButton.active = amount > 0;
        } else if (section == Section.MORTGAGES || data.loanLeft() == 0) {
            goldButton.active = amount > 0 && maxAmount() > 0;
        }
    }

    private void send(BankActionPayload.Action action, long cents, int w, String plot) {
        PacketDistributor.sendToServer(new BankActionPayload(action, data.banker(), cents, w, plot));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.banker(), px + 238, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_bank"), px, py, PANEL_W, PANEL_H);
        banner(g, font, Component.translatable("busybusiness.bank.banner"), px + 130, py - 6, 200);
        if (data.stage() != BankPayload.Stage.ACCOUNT) {
            drawClosed(g);
            return;
        }
        drawPassbook(g);
        paper(g, px + 188, py + 18, 100, 128, true);
        int sx = px + 193;
        switch (section) {
            case ACCOUNT -> {
                label(g, Component.translatable("busybusiness.bank.amount"), sx, py + 47);
                amountBox(g, sx, py + 58);
                text(g, font, Component.translatable("busybusiness.bank.carried", data.carried()), sx, py + 105, FAINT, 58);
                long after = data.balance() + (depositing ? 100L : -100L) * amount;
                text(g, font, Component.translatable("busybusiness.bank.after", Money.format(after)), sx, py + 118, FAINT, 90);
            }
            case LOANS -> {
                if (data.loanLeft() > 0) {
                    label(g, Component.translatable("busybusiness.bank.loan_active"), sx, py + 26);
                    big(g, font, Money.format(data.loanLeft()), sx, py + 38, MONEY_OUT, false);
                    text(g, font, Component.translatable("busybusiness.bank.weeks_left", data.loanWeeks()), sx, py + 60, LABEL, 90);
                    text(g, font, Component.translatable("busybusiness.bank.repay_today", Money.format(data.repayCost())),
                            sx, py + 74, FAINT, 90);
                } else if (data.offerMax() > 0) {
                    loanSheet(g, sx, py + 24);
                } else {
                    text(g, font, Component.translatable("busybusiness.bank.no_loan_offer"), sx, py + 26, LABEL, 90);
                }
            }
            case MORTGAGES -> {
                if (data.mortgages().isEmpty()) {
                    text(g, font, Component.translatable("busybusiness.bank.no_mortgages"), sx, py + 26, LABEL, 90);
                } else {
                    loanSheet(g, sx, py + 24 + 15 * Math.min(2, data.mortgages().size()));
                }
            }
        }
        drawMessage(g);
    }

    /** No account yet: the book closed, with the bankbook on its cover, and a short word on the sheet. */
    private void drawClosed(GuiGraphics g) {
        g.blitSprite(sprite("book_cover_leather_g"), px + 12, py + 36, 172, 150);
        g.pose().pushPose();
        g.pose().translate(px + 12 + 86 - 24, py + 36 + 75 - 24, 0);
        g.pose().scale(3, 3, 1);
        g.renderItem(new ItemStack(ModContent.BANKBOOK.get()), 0, 0);
        g.pose().popPose();
        paper(g, px + 188, py + 18, 100, 60, true);
        Component word = Component.translatable(data.stage() == BankPayload.Stage.NO_COMPANY
                ? "busybusiness.bank.short.no_company" : "busybusiness.bank.short.no_account");
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(word, 88);
        int y = py + 26;
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            g.drawString(font, lines.get(i), px + 194, y, INK, false);
            y += 10;
        }
        drawMessage(g);
    }

    private void drawPassbook(GuiGraphics g) {
        int bx = px + 12, by = py + 36;
        openBook(g, "book_cover_leather_g", bx, by, 172, 150);
        int lx = bx + 9, ly = by + 9, pageW = 72;
        // Left page: balance, loan, mortgages, trust.
        label(g, Component.translatable("busybusiness.bank.balance_label"), lx, ly);
        g.pose().pushPose();
        g.pose().translate(lx + font.width(Component.translatable("busybusiness.bank.balance_label")) + 3, ly - 1, 0);
        g.pose().scale(0.625f, 0.625f, 1);
        g.renderItem(new ItemStack(Items.EMERALD), 0, 0);
        g.pose().popPose();
        String balance = Money.format(data.balance());
        int color = data.balance() < 0 ? MONEY_OUT : MONEY_IN;
        if (font.width(balance) * 2 <= pageW) big(g, font, balance, lx, ly + 12, color, false);
        else g.drawString(font, balance, lx, ly + 16, color, false);
        g.hLine(lx, lx + pageW, ly + 32, 0xFF000000 | RULE);
        label(g, Component.translatable("busybusiness.bank.loan_label"), lx, ly + 37);
        if (data.loanLeft() > 0) {
            text(g, font, Component.translatable("busybusiness.bank.loan_value", Money.format(data.loanLeft()),
                    data.loanWeeks()), lx, ly + 47, MONEY_OUT, pageW);
        } else {
            text(g, font, Component.translatable("busybusiness.bank.none_m"), lx, ly + 47, FAINT, pageW);
        }
        label(g, Component.translatable("busybusiness.bank.mortgages_label"), lx, ly + 61);
        text(g, font, data.pledged().isEmpty() ? Component.translatable("busybusiness.bank.none_f")
                : Component.translatable("busybusiness.bank.mortgages_count", data.pledged().size()),
                lx, ly + 71, data.pledged().isEmpty() ? FAINT : MONEY_OUT, pageW);
        if (data.rating() >= 0) {
            label(g, Component.translatable("busybusiness.bank.trust"), lx, ly + 88);
            for (int i = 0; i < 5; i++) {
                int x = lx + i * 13, y = ly + 99;
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                g.pose().scale(0.625f, 0.625f, 1);
                g.renderItem(new ItemStack(Items.EMERALD), 0, 0);
                g.pose().popPose();
                // The ones not earned, greyed out: the page's colour over them, at 70 %.
                if (i >= data.rating()) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.fill(x, y, x + 10, y + 10, 0xB3F4ECD8);
                    g.pose().popPose();
                }
            }
        }
        if (!data.openBills().isEmpty()) {
            text(g, font, Component.translatable("busybusiness.bank.open_bills", data.openBills().size()),
                    lx, ly + 116, MONEY_OUT, pageW);
        }
        // Right page: the passbook's lines, a page at a time.
        int rx = bx + 91, rw = 72;
        label(g, Component.translatable("busybusiness.bank.moves"), rx, ly);
        List<BankPayload.Entry> page = page();
        int y = ly + 13;
        for (BankPayload.Entry e : page) {
            String amountText = e.amount() == 0 ? "·" : (e.amount() > 0 ? "+" : "") + Money.format(e.amount());
            int aw = font.width(amountText);
            text(g, font, e.concept(), rx, y, INK, rw - aw - 3);
            textRight(g, font, amountText, rx + rw, y, e.amount() > 0 ? MONEY_IN : e.amount() < 0 ? MONEY_OUT : FAINT);
            g.hLine(rx, rx + rw, y + 10, 0xFF000000 | RULE);
            y += 15;
        }
        if (data.entries().isEmpty()) text(g, font, Component.translatable("busybusiness.passbook.empty"), rx, y, FAINT, rw);
        int pages = pages();
        if (pages > 1) {
            textRight(g, font, (pages - pageBack) + "/" + pages, rx + rw, by + 150 - 17, FAINT);
        }
    }

    /** The amount box: white, with the emerald and the amount at double size. */
    private void amountBox(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 90, y + 22, 0xFFC9B9A0);
        g.fill(x + 1, y + 1, x + 89, y + 21, 0xFFFBF6EA);
        g.renderItem(new ItemStack(Items.EMERALD), x + 3, y + 3);
        big(g, font, Integer.toString(amount), x + 86, y + 4, INK, true);
    }

    /** Amount, weeks and the installment, for a loan or a mortgage; {@code top} is the amount's label. */
    private void loanSheet(GuiGraphics g, int x, int top) {
        label(g, Component.translatable("busybusiness.bank.loan_amount"), x, top);
        textRight(g, font, "≤ " + Money.format(maxAmount() * 100L), x + 90, top, FAINT);
        amountBox(g, x, top + 10);
        String w = Component.translatable("busybusiness.bank.weeks_value", weeks).getString();
        g.drawString(font, w, x + 45 - font.width(w) / 2, top + 57, INK, false);
        long total = amount * 100L + Math.round(amount * 100L * rate());
        long installment = weeks <= 0 ? 0 : Math.round(total / (double) weeks);
        text(g, font, Component.translatable("busybusiness.bank.installment", Money.format(installment)), x, top + 73, LABEL, 90);
    }

    private void label(GuiGraphics g, Component text, int x, int y) {
        text(g, font, text, x, y, LABEL, 90);
    }

    /** The answer to the last action, one line over the gold button (cut with "…"; whole in its tooltip). */
    private void drawMessage(GuiGraphics g) {
        if (data.message().getString().isEmpty()) return;
        String s = fit(font, data.message(), 101);
        g.drawString(font, s, px + 289 - font.width(s), py + 151, MESSAGE, true);
    }

    private int pages() {
        return Math.max(1, (data.entries().size() + ENTRIES_PER_PAGE - 1) / ENTRIES_PER_PAGE);
    }

    /** The lines of the page shown: pages count back from the newest. */
    private List<BankPayload.Entry> page() {
        List<BankPayload.Entry> all = data.entries();
        int end = Math.max(0, all.size() - pageBack * ENTRIES_PER_PAGE);
        int start = Math.max(0, end - ENTRIES_PER_PAGE);
        return all.subList(start, end);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        pageBack = Math.max(0, Math.min(pages() - 1, pageBack + (scrollY > 0 ? 1 : -1)));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> tip = tooltipAt(mouseX, mouseY);
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    /** Long sentences live in tooltips: over the passbook's lines, the balance, the sheet, the message. */
    private List<Component> tooltipAt(int mx, int my) {
        List<Component> tip = new ArrayList<>();
        if (in(mx, my, px + 188, py + 148, 101, 13) && font.width(data.message()) > 101) {
            tip.add(data.message());
        } else if (data.stage() != BankPayload.Stage.ACCOUNT) {
            if (in(mx, my, px + 188, py + 18, 100, 60) || in(mx, my, px + 12, py + 36, 172, 150)) tip.addAll(data.hints());
        } else if (in(mx, my, px + 103, py + 45, 72, 15 * ENTRIES_PER_PAGE + 13)) {
            int i = (my - (py + 45 + 13)) / 15;
            List<BankPayload.Entry> page = page();
            if (i >= 0 && i < page.size()) tip.add(page.get(i).full());
        } else if (in(mx, my, px + 21, py + 45, 72, 32)) {
            tip.addAll(data.openBills());
        } else if (in(mx, my, px + 21, py + 95, 72, 20)) {
            tip.addAll(data.pledged());
        } else if (in(mx, my, px + 21, py + 122, 72, 24) && data.rating() >= 0) {
            tip.add(Component.translatable("busybusiness.bank.rating", data.ratingName()));
        }
        return tip;
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
