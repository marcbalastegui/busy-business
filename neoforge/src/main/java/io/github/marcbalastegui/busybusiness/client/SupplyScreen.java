package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.SupplyActionPayload;
import io.github.marcbalastegui.busybusiness.network.SupplyPayload;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The suppliers, a bookmark of the agency (docs/gui/Contactos_GUI.png): a contact book with the village's producers
 * on the left, companies with their logo and villagers with their face, and the chosen one's card on the right,
 * which turns into the contract to sign. The bookmarks on the right edge filter the list; the last one holds the
 * contracts already signed. Nothing is typed.
 */
public final class SupplyScreen extends Screen {
    /** What the list shows. */
    enum Filter { ALL, COMPANIES, FOOD, MATERIALS, TOOLS, REMEDIES, CONTRACTS }

    private static final int ROWS = 5;
    private static final int ROW_H = 27;
    private static final int BOOK_X = 10, BOOK_Y = 15, BOOK_W = 266, BOOK_H = 162;
    /** The pages' text, inside the panel. */
    private static final int LEFT = 17, LEFT_END = 138, RIGHT = 149, RIGHT_END = 268;
    private static final int LIST_Y = 33;
    private static final int BUTTON_Y = 150;
    private static final int LIT = 0xFFEAD8AE;

    /** Kept while the server answers an action, which opens the screen again. */
    static Filter filter = Filter.ALL;
    static String chosen = "";
    private static int firstRow;

    private final SupplyPayload data;
    private int goodIndex;
    /** The right page is the contract to sign, not the card. */
    boolean signing;
    private int shop;
    /** Units a week, in hundredths. */
    private int amount;
    private int weeks = 2;
    private int px;
    private int py;
    private List<Tab> tabs = List.of();

    SupplyScreen(SupplyPayload data) {
        super(Component.translatable("busybusiness.supply.banner"));
        this.data = data;
        pickGood();
    }

    // ---------------------------------------------------------------- what is shown

    private boolean contractsShown() { return filter == Filter.CONTRACTS; }

    private static boolean matches(SupplyPayload.Offer o) {
        return switch (filter) {
            case FOOD -> o.sector().equals("food");
            case MATERIALS -> o.sector().equals("materials");
            case TOOLS -> o.sector().equals("tools");
            case REMEDIES -> o.sector().equals("remedies");
            default -> true;
        };
    }

    private List<SupplyPayload.Contact> contacts() {
        return data.contacts().stream().filter(c -> (filter != Filter.COMPANIES || c.who().isCompany())
                && c.offers().stream().anyMatch(SupplyScreen::matches)).toList();
    }

    /** The contracts, the newest first. */
    private List<SupplyPayload.ContractOption> contracts() { return data.contracts().reversed(); }

    private int size() { return contractsShown() ? contracts().size() : contacts().size(); }

    private SupplyPayload.Contact contact() {
        List<SupplyPayload.Contact> all = contacts();
        return all.stream().filter(c -> c.id().equals(chosen)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
    }

    private SupplyPayload.ContractOption contract() {
        List<SupplyPayload.ContractOption> all = contracts();
        return all.stream().filter(c -> c.id().equals(chosen)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
    }

    private SupplyPayload.Offer offer() { return contact().offers().get(goodIndex); }

    /** The most and the least that can be signed, in hundredths a week: whole units with a company, tenths a day with a villager. */
    private int most() {
        SupplyPayload.Offer o = offer();
        return contact().who().isCompany() ? (int) Math.floor(o.free() * 7 + 1e-6) * 100
                : (int) Math.floor(o.free() * 10 + 1e-6) * 70;
    }

    private int least() { return contact().who().isCompany() ? offer().minWeekly() * 100 : 70; }

    private boolean canSign() { return !data.shops().isEmpty() && most() >= least(); }

    /** The first good of the chosen contact that the bookmark is about. */
    private void pickGood() {
        goodIndex = 0;
        SupplyPayload.Contact c = contractsShown() ? null : contact();
        if (c == null) return;
        while (goodIndex < c.offers().size() - 1 && !matches(c.offers().get(goodIndex))) goodIndex++;
        startAmount();
    }

    private void startAmount() {
        int wish = contact().who().isCompany() ? least() : 700;
        amount = Math.max(least(), Math.min(most(), wish));
    }

    // ---------------------------------------------------------------- widgets

    @Override
    protected void init() {
        px = panelX(width);
        py = panelY(height);
        firstRow = Math.max(0, Math.min(firstRow, size() - ROWS));
        // Above the panel, which hides their feet: drawn with the background.
        tabs = agencyTabs(px, py, data.office(), data.townHall(), 1);
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setPosition(px + 13 + 24 * i, py - 20);
        tabs.forEach(this::addWidget);
        Filter[] filters = Filter.values();
        for (int i = 0; i < filters.length; i++) {
            addRenderableWidget(new ContactTab(px + BOOK_X + BOOK_W - 3, py + 22 + 19 * i, filters[i]));
        }
        for (int i = 0; i < Math.min(ROWS, size()); i++) {
            addRenderableWidget(new Row(px + 13, py + LIST_Y + ROW_H * i, firstRow + i));
        }
        if (size() == 0) return;
        if (!contractsShown()) {
            if (signing) signingWidgets();
            else cardWidgets();
            return;
        }
        SupplyPayload.ContractOption c = contract();
        if (!c.canNotice()) return;
        addRenderableWidget(new OfficeButton(px + RIGHT, py + BUTTON_Y, RIGHT_END - RIGHT, 18, Wood.OAK,
                Component.translatable("busybusiness.supply.notice"),
                () -> PacketDistributor.sendToServer(new SupplyActionPayload(SupplyActionPayload.Action.NOTICE,
                        data.office(), "", "", 0, 0, 0, c.id()))))
                .tip(Component.translatable("busybusiness.supply.notice_tip"));
    }

    private void cardWidgets() {
        List<SupplyPayload.Offer> offers = contact().offers();
        for (int i = 0; offers.size() > 1 && i < offers.size(); i++) {
            int index = i;
            OfficeButton b = new OfficeButton(px + RIGHT + 21 * i, py + 55, 19, 18, Wood.OAK, Component.empty(), () -> {
                goodIndex = index;
                startAmount();
                rebuildWidgets();
            }).item(goodItem(offers.get(i).good())).tip(goodName(offers.get(i).good()));
            b.selected = i == goodIndex;
            addRenderableWidget(b);
        }
        OfficeButton hire = addRenderableWidget(new OfficeButton(px + RIGHT, py + BUTTON_Y, RIGHT_END - RIGHT, 18,
                Wood.GOLD, Component.translatable("busybusiness.supply.hire"), () -> {
            signing = true;
            rebuildWidgets();
        }).item(new ItemStack(ModContent.SUPPLY_CONTRACT.get())));
        hire.active = canSign();
        if (!hire.active) {
            hire.tip(Component.translatable(data.shops().isEmpty() ? "busybusiness.supply.no_shop"
                    : "busybusiness.supply.error.too_much"));
        }
    }

    private void signingWidgets() {
        int lot = offer().lot();
        boolean company = contact().who().isCompany();
        int[] by = company ? new int[]{-400 * lot, -100 * lot, 100 * lot, 400 * lot} : new int[]{-700, -70, 70, 700};
        String[] names = company ? new String[]{"−" + 4 * lot, "−" + lot, "+" + lot, "+" + 4 * lot}
                : new String[]{"−1", "−0.1", "+0.1", "+1"};
        for (int i = 0; i < by.length; i++) {
            int step = by[i];
            addRenderableWidget(new OfficeButton(px + RIGHT + 30 * i, py + 67, 29, 14, Wood.OAK,
                    Component.literal(names[i]), () -> amount = Math.max(least(), Math.min(most(), amount + step))));
        }
        addRenderableWidget(new OfficeButton(px + RIGHT_END - 58, py + 84, 14, 13, Wood.OAK, Component.empty(),
                () -> weeks = Math.max(1, weeks - 1)).icon("minus"));
        addRenderableWidget(new OfficeButton(px + RIGHT_END - 14, py + 84, 14, 13, Wood.OAK, Component.empty(),
                () -> weeks = Math.min(52, weeks + 1)).icon("plus"));
        Component counter = data.shops().get(shop).label();
        addRenderableWidget(new OfficeButton(px + RIGHT, py + 100, RIGHT_END - RIGHT, 14, Wood.OAK,
                Component.translatable("busybusiness.supply.deliver_to", counter), () -> {
            shop = (shop + 1) % data.shops().size();
            rebuildWidgets();
        }).tip(Component.translatable("busybusiness.supply.shop", counter)));
        addRenderableWidget(new OfficeButton(px + RIGHT, py + BUTTON_Y, 20, 18, Wood.OAK, Component.literal("<"), () -> {
            signing = false;
            rebuildWidgets();
        }).tip(Component.translatable("gui.back")));
        addRenderableWidget(new OfficeButton(px + RIGHT + 23, py + BUTTON_Y, RIGHT_END - RIGHT - 23, 18, Wood.GOLD,
                Component.translatable("busybusiness.supply.sign"), () -> PacketDistributor.sendToServer(
                new SupplyActionPayload(SupplyActionPayload.Action.SIGN, data.office(), contact().id(), offer().good(),
                        data.shops().get(shop).counter(), amount, weeks, ""))));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int to = Math.max(0, Math.min(size() - ROWS, firstRow - (int) Math.signum(scrollY)));
        if (to != firstRow) {
            firstRow = to;
            rebuildWidgets();
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    private static Component goodName(String id) { return goodItem(id).getHoverName(); }

    /** A quantity in hundredths, without needless decimals. */
    private static String units(long hundredths) {
        if (hundredths % 100 == 0) return Long.toString(hundredths / 100);
        return String.format(Locale.ROOT, hundredths % 10 == 0 ? "%.1f" : "%.2f", hundredths / 100.0);
    }

    /** The company's logo, or the villager's face, in a square of this size. */
    private static void portrait(GuiGraphics g, SupplyPayload.Who who, int x, int y, int size) {
        if (who.isCompany()) {
            g.blitSprite(sprite("logo_" + who.company()), x, y, size, size);
            return;
        }
        g.fill(x, y, x + size, y + size, 0xFFB89868);
        g.pose().pushPose();
        g.pose().translate(x + size / 6f, y + size / 12f, 0);
        g.pose().scale(size / 12f, size / 12f, 1);
        CounterScreen.face(g, who.professionId(), 0, 0);
        g.pose().popPose();
    }

    /** Wrapped text of so many lines at most; returns how many it took. */
    private int lines(GuiGraphics g, Component text, int x, int y, int width, int max, int color) {
        List<FormattedCharSequence> lines = font.split(text, width);
        for (int i = 0; i < Math.min(max, lines.size()); i++) g.drawString(font, lines.get(i), x, y + 10 * i, color, false);
        return Math.min(max, lines.size());
    }

    /** A label on the left of the right page and a value on its right, with dots between. */
    private void term(GuiGraphics g, Component label, String value, int y, int color) {
        int x = px + RIGHT, end = px + RIGHT_END;
        String l = fit(font, label, end - x - font.width(value) - 6);
        g.drawString(font, l, x, y, LABEL, false);
        textRight(g, font, value, end, y, color);
        int from = x + font.width(l) + 2;
        dotted(g, from, y + 7, end - font.width(value) - 3 - from, 0xFF000000 | RULE);
    }

    private void rule(GuiGraphics g, int y) { g.hLine(px + RIGHT, px + RIGHT_END - 1, y, 0xFF000000 | RULE); }

    private static Component weekly(Object amount) {
        return Component.translatable("busybusiness.contract.per_week", amount);
    }

    private static Component kind(SupplyPayload.Who who) {
        return Component.translatable("busybusiness.producer." + who.company());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.office(), px + 238, py, mouseX, mouseY);
        tabs.forEach(t -> t.render(g, mouseX, mouseY, partialTick));
        g.blitSprite(sprite("panel_agency"), px, py, PANEL_W, PANEL_H);
        banner(g, font, title, px + 166, py - 6, 166);
        openBook(g, "book_cover_leather_r", px + BOOK_X, py + BOOK_Y, BOOK_W, BOOK_H);

        text(g, font, Component.translatable(contractsShown() ? "busybusiness.supply.contracts_title"
                : "busybusiness.supply.contacts_title"), px + LEFT, py + 22, LABEL, 100);
        textRight(g, font, Integer.toString(size()), px + LEFT_END, py + 22, FAINT);
        g.hLine(px + LEFT, px + LEFT_END - 1, py + 31, 0xFF000000 | RULE);
        if (size() == 0) {
            String key = contractsShown() ? "no_contracts" : data.shops().isEmpty() ? "no_shop_short"
                    : filter == Filter.ALL ? "no_offers_short" : "no_match";
            lines(g, Component.translatable("busybusiness.supply." + key), px + LEFT, py + 38, LEFT_END - LEFT, 8, FAINT);
        } else if (contractsShown()) {
            contractPage(g);
        } else if (signing) {
            signingPage(g);
        } else {
            cardPage(g);
        }
        if (size() > ROWS) { // how far down the list is
            int track = ROWS * ROW_H - 4, bar = Math.max(8, track * ROWS / size());
            int y = py + LIST_Y + 1 + (track - bar) * firstRow / (size() - ROWS);
            g.fill(px + LEFT_END + 2, y, px + LEFT_END + 3, y + bar, 0xFF000000 | FAINT);
        }
        message(g, font, data.message(), px + 14, py + 180, 262);
    }

    /** Portrait, name and what it is: the top of both the card and a contract. */
    private void header(GuiGraphics g, SupplyPayload.Who who, Component below, int color) {
        portrait(g, who, px + RIGHT, py + 20, 32);
        int x = px + RIGHT + 36, w = RIGHT_END - RIGHT - 36;
        int n = lines(g, who.name(), x, py + 21, w, 2, INK);
        text(g, font, below, x, py + 22 + 10 * n, color, w);
        rule(g, py + 53);
    }

    private void cardPage(GuiGraphics g) {
        SupplyPayload.Contact c = contact();
        SupplyPayload.Offer o = offer();
        boolean company = c.who().isCompany();
        boolean several = c.offers().size() > 1;
        // A breakdown that is coming or going on matters more than what it is, which the logo tells.
        boolean breakdown = c.breakdown() >= 0;
        header(g, c.who(), breakdown ? Component.translatable("busybusiness.supply.breakdown", c.breakdown())
                : company ? kind(c.who()) : c.where(), breakdown ? MONEY_OUT : FAINT);
        int y = py + (several ? 76 : 60);
        int nameX = px + RIGHT;
        if (!several) {
            g.renderItem(goodItem(o.good()), nameX, y - 4);
            nameX += 19;
        }
        String free = weekly(units(most())).getString();
        textRight(g, font, free, px + RIGHT_END, y, most() >= least() ? MONEY_IN : MONEY_OUT);
        text(g, font, goodName(o.good()), nameX, y, INK, px + RIGHT_END - font.width(free) - 4 - nameX);
        y += several ? 12 : 16;
        Component unit = Component.translatable("busybusiness.supply.price_unit");
        if (!company) {
            term(g, unit, Money.format(o.price()), y, INK);
            return;
        }
        text(g, font, o.lot() == 1 ? unit : Component.translatable("busybusiness.supply.price_lot", o.lot()),
                px + RIGHT, y, LABEL, RIGHT_END - RIGHT);
        y += 10;
        price(g, o, o.minWeekly(), 0, y);
        for (SupplyPayload.Tier t : o.tiers()) price(g, o, t.fromWeekly(), t.rate(), y += 9);
        y += several ? 10 : 13;
        term(g, Component.translatable("busybusiness.supply.minimum"), weekly(o.minWeekly()).getString(), y, MONEY_OUT);
    }

    /** "From this many a week, a lot costs...": the row of the amount chosen is highlighted. */
    private void price(GuiGraphics g, SupplyPayload.Offer o, int from, double rate, int y) {
        if (Math.abs(o.rate(amount / 100.0) - rate) < 1e-9) {
            g.fill(px + RIGHT - 2, y - 1, px + RIGHT_END + 2, y + 8, LIT);
        }
        term(g, Component.literal(from + "+"), Money.format(Math.round(o.price() * o.lot() * (1 - rate))), y, INK);
    }

    private void signingPage(GuiGraphics g) {
        SupplyPayload.Contact c = contact();
        SupplyPayload.Offer o = offer();
        portrait(g, c.who(), px + RIGHT, py + 20, 16);
        lines(g, c.who().name(), px + RIGHT + 20, py + 20, RIGHT_END - RIGHT - 38, 2, INK);
        g.renderItem(goodItem(o.good()), px + RIGHT_END - 16, py + 20);
        rule(g, py + 42);
        // A company sells by the week; a villager, by the day.
        boolean company = c.who().isCompany();
        String week = weekly(units(amount)).getString();
        String day = Component.translatable("busybusiness.supply.per_day",
                units(Math.round(amount / 70.0) * 10)).getString();
        String main = company ? week : day;
        textRight(g, font, main, px + RIGHT_END, py + 46, INK);
        text(g, font, goodName(o.good()), px + RIGHT, py + 46, INK, RIGHT_END - RIGHT - font.width(main) - 4);
        textRight(g, font, company ? "≈ " + day : week, px + RIGHT_END, py + 56, FAINT);
        text(g, font, Component.translatable("busybusiness.supply.weeks"), px + RIGHT, py + 87, LABEL, 58);
        String w = Integer.toString(weeks);
        g.drawString(font, w, px + RIGHT_END - 29 - font.width(w) / 2, py + 87, INK, false);
        double full = o.price() * amount / 100.0;
        double rate = o.rate(amount / 100.0);
        int y = py + 118;
        if (rate > 0) {
            term(g, Component.translatable("busybusiness.supply.discount"), "−" + Math.round(rate * 100) + " %", y, MONEY_IN);
            y += 10;
        }
        term(g, Component.translatable("busybusiness.supply.cost"), Money.format(Math.round(full * (1 - rate))), y, INK);
        term(g, Component.translatable("busybusiness.supply.commission"), Money.format(Math.round(full * c.commission())),
                y + 10, INK);
    }

    private void contractPage(GuiGraphics g) {
        SupplyPayload.ContractOption c = contract();
        header(g, c.who(), c.who().isCompany() ? kind(c.who()) : goodName(c.good()), FAINT);
        g.renderItem(goodItem(c.good()), px + RIGHT, py + 56);
        String amount = weekly(c.weekly()).getString();
        textRight(g, font, amount, px + RIGHT_END, py + 60, INK);
        text(g, font, goodName(c.good()), px + RIGHT + 19, py + 60, INK, RIGHT_END - RIGHT - 23 - font.width(amount));
        term(g, Component.translatable("busybusiness.contract.from"),
                Component.translatable("busybusiness.contract.day", c.startDay()).getString(), py + 76, INK);
        term(g, Component.translatable("busybusiness.contract.to"),
                Component.translatable("busybusiness.contract.day", c.endDay()).getString(), py + 87, INK);
        term(g, Component.translatable("busybusiness.supply.delivered"), Integer.toString(c.delivered()), py + 98, INK);
        term(g, Component.translatable("busybusiness.supply.owed"), Money.format(c.owed()), py + 109, INK);
        int color = c.status().equals("active") ? MONEY_IN : c.status().equals("ended") ? FAINT : MONEY_OUT;
        lines(g, Component.translatable("busybusiness.supply.status." + c.status()), px + RIGHT, py + 123,
                RIGHT_END - RIGHT, 2, color);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (in(mouseX, mouseY, px + LEFT, py + 20, LEFT_END - LEFT, 11)) {
            List<FormattedCharSequence> tip = new ArrayList<>();
            data.lines().forEach(l -> tip.addAll(font.split(l, 200)));
            g.renderTooltip(font, tip, mouseX, mouseY);
        } else if (in(mouseX, mouseY, px + 14, py + 178, 262, 12) && font.width(data.message()) > 262) {
            g.renderTooltip(font, font.split(data.message(), 200), mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** A line of the list: a contact or a contract. */
    private final class Row extends AbstractButton {
        private final int index;

        Row(int x, int y, int index) {
            super(x, y, LEFT_END - 12, ROW_H - 1, Component.empty());
            this.index = index;
            setMessage(contractsShown() ? contracts().get(index).who().name() : contacts().get(index).who().name());
        }

        @Override
        public void onPress() {
            chosen = contractsShown() ? contracts().get(index).id() : contacts().get(index).id();
            signing = false;
            pickGood();
            rebuildWidgets();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX() + 4, y = getY(), end = px + LEFT_END;
            boolean on = contractsShown() ? contracts().get(index) == contract() : contacts().get(index) == contact();
            if (on) g.fill(getX(), y, end + 1, y + ROW_H - 1, LIT);
            else if (isHoveredOrFocused()) g.fill(getX(), y, end + 1, y + ROW_H - 1, 0x60EAD8AE);
            if (on) g.fill(getX(), y, getX() + 2, y + ROW_H - 1, 0xFFD89020);
            g.hLine(x, end - 1, y + ROW_H - 1, 0xFF000000 | RULE);
            if (contractsShown()) contractRow(g, contracts().get(index), x, y, end);
            else contactRow(g, contacts().get(index), x, y, end);
        }

        private void contactRow(GuiGraphics g, SupplyPayload.Contact c, int x, int y, int end) {
            portrait(g, c.who(), x, y + 5, 16);
            List<SupplyPayload.Offer> shown = c.offers().stream().filter(SupplyScreen::matches).toList();
            // Who sells several goods shows them in turn.
            SupplyPayload.Offer o = shown.get((int) (Util.getMillis() / 1500 % shown.size()));
            g.renderItem(goodItem(o.good()), end - 17, y + 5);
            int textX = x + 20, w = end - 19 - textX;
            if (c.who().isCompany()) {
                g.blitSprite(sprite("company_badge"), x + 9, y + 14, 9, 9);
                boolean oneLine = font.split(c.who().name(), w).size() == 1;
                lines(g, c.who().name(), textX, y + (oneLine ? 9 : 4), w, 2, INK);
                return;
            }
            text(g, font, c.who().name(), textX, y + 4, INK, w);
            // How much they have left a week, out of what they make for businesses.
            int bar = w - 24;
            g.blitSprite(sprite("capacity_bar"), textX, y + 16, bar, 5);
            int fill = (int) Math.round((bar - 2) * Math.min(1, o.free() / o.offered()));
            if (fill > 1) g.blitSprite(sprite("capacity_bar_fill"), textX + 1, y + 17, fill, 3);
            g.drawString(font, units((long) Math.floor(o.free() * 10 + 1e-6) * 70), textX + bar + 3, y + 15, FAINT, false);
        }

        private void contractRow(GuiGraphics g, SupplyPayload.ContractOption c, int x, int y, int end) {
            portrait(g, c.who(), x, y + 5, 16);
            g.renderItem(goodItem(c.good()), end - 17, y + 5);
            int color = !c.running() ? FAINT : c.status().equals("active") ? INK : MONEY_OUT;
            int w = end - 19 - (x + 20);
            text(g, font, c.who().name(), x + 20, y + 4, color, w);
            text(g, font, weekly(c.weekly()), x + 20, y + 15, FAINT, w);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }

    /** A bookmark on the book's right edge: what the list shows. */
    private final class ContactTab extends AbstractButton {
        private final Filter shows;

        ContactTab(int x, int y, Filter shows) {
            super(x, y, 17, 16, Component.translatable("busybusiness.supply.filter." + shows.name().toLowerCase(Locale.ROOT)));
            this.shows = shows;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        public void onPress() {
            filter = shows;
            firstRow = 0;
            signing = false;
            pickGood();
            rebuildWidgets();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean on = filter == shows;
            g.blitSprite(sprite(on ? "contact_tab_selected" : "contact_tab"), getX(), getY(), on ? 17 : 14, 16);
            int x = getX() + (on ? 4 : 2), y = getY() + 3;
            if (shows == Filter.COMPANIES) {
                g.blitSprite(sprite("company_badge"), x, y, 9, 9);
                return;
            }
            ItemStack item = switch (shows) {
                case FOOD -> sectorItem("food");
                case MATERIALS -> sectorItem("materials");
                case TOOLS -> sectorItem("tools");
                case REMEDIES -> sectorItem("remedies");
                case CONTRACTS -> new ItemStack(ModContent.SUPPLY_CONTRACT.get());
                default -> new ItemStack(Items.BOOK);
            };
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.625f, 0.625f, 1);
            g.renderItem(item, 0, 0);
            g.pose().popPose();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
