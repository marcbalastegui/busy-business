package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The counter (docs/GUI_TIENDA_Y_PAPELES.md): a spruce stall under a striped awning, the shop's name on a hanging
 * sign. On the left, yesterday's receipt (what sold, the total, what customers said; the wheel scrolls); on the
 * right, cards with the premises, today's presence, what it sells and the suppliers' notes, and the button to the
 * cash book. The text lines the server also sends show as tooltips.
 */
public final class CounterScreen extends Screen {
    private static final int W = 300;
    private static final int H = 196;
    /** Room above the panel for the awning. */
    private static final int TOP = 14;
    private static final int RECEIPT_X = 12;
    private static final int RECEIPT_Y = 28;
    private static final int RECEIPT_W = 138;
    private static final int RECEIPT_H = 156;
    private static final int CARDS_X = 156;
    private static final int CARDS_W = 132;
    private static final int SALE_ROW = 14;
    private static final int COMMENT_ROW = 13;
    private static final int NOTE_SLOTS = 2;
    /** The comments' tag behind the text. */
    private static final int TAG = 0xFFE4D4B0;

    private final CounterPayload data;
    private final TextPanel text = new TextPanel();
    private int px;
    private int py;
    private int scroll;

    CounterScreen(CounterPayload data) {
        super(data.title());
        this.data = data;
    }

    private boolean plain() { return data.state() == CounterPayload.State.TEXT; }

    /** The receipt shows yesterday's page only with the shop open; otherwise, why it is not. */
    private boolean open() { return data.state() == CounterPayload.State.OPEN; }

    @Override
    protected void init() {
        if (plain()) {
            text.set(font, data.lines(), Math.min(320, width - 40));
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(width / 2 - 50, height - 28, 100, 20).build());
            return;
        }
        px = (width - W) / 2;
        int free = height - H;
        py = free >= TOP ? TOP + (free - TOP) / 2 : Math.max(0, free / 2);
        var book = new OfficeUi.OfficeButton(px + CARDS_X, py + H - 30, CARDS_W, 20, OfficeUi.Wood.SPRUCE,
                Component.translatable("busybusiness.counter.book"), () -> PacketDistributor.sendToServer(
                new ActionPayload(ActionPayload.Action.OPEN_BOOK, data.pos(), Map.of())))
                .item(new ItemStack(ModContent.CASH_BOOK.get()));
        book.active = data.hasBook();
        addRenderableWidget(book);
    }

    // ---------------------------------------------------------------- the receipt's content

    /** Height of everything under the receipt's header, for the scroll. */
    private int contentHeight() {
        if (data.day() < 0) return 40;
        return Math.max(1, data.sales().size()) * SALE_ROW + 28 + data.comments().size() * COMMENT_ROW + 4;
    }

    private int visibleHeight() { return RECEIPT_H - 21 - 10; }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (plain()) {
            text.scroll(scrollY, height - 80);
            return true;
        }
        int max = Math.max(0, contentHeight() - visibleHeight());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY) * COMMENT_ROW));
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (plain()) return;
        g.blitSprite(OfficeUi.shop("panel_counter"), px, py, W, H);
        g.blitSprite(OfficeUi.shop("awning"), px - 6, py - TOP, W + 12, 22);
        sign(g);
        receipt(g);
        if (data.state() != CounterPayload.State.NO_VILLAGE && data.state() != CounterPayload.State.REGISTER_FIRST) {
            cards(g);
        }
    }

    /** The shop's name on a sign hanging from two chains under the awning. */
    private void sign(GuiGraphics g) {
        String name = OfficeUi.fit(font, title, W - 80);
        int w = font.width(name) + 16, x = px + (W - w) / 2, y = py + 10;
        g.blitSprite(OfficeUi.shop("chain"), x + 5, y - 6, 3, 6);
        g.blitSprite(OfficeUi.shop("chain"), x + w - 8, y - 6, 3, 6);
        g.blitSprite(OfficeUi.shop("sign"), x, y, w, 14);
        g.drawString(font, name, x + 8, y + 3, 0x3A2412, false);
    }

    private void receipt(GuiGraphics g) {
        int rx = px + RECEIPT_X, ry = py + RECEIPT_Y;
        g.blitSprite(OfficeUi.shop("receipt"), rx, ry, RECEIPT_W, RECEIPT_H);
        if (!open()) {
            notice(g, rx, ry);
            return;
        }
        g.drawString(font, Component.translatable("busybusiness.counter.yesterday"), rx + 6, ry + 6, OfficeUi.INK, false);
        if (data.day() >= 0) {
            OfficeUi.textRight(g, font, Component.translatable("busybusiness.counter.day", data.day()).getString(),
                    rx + RECEIPT_W - 6, ry + 6, OfficeUi.FAINT);
        }
        g.fill(rx + 5, ry + 17, rx + RECEIPT_W - 5, ry + 18, 0xFF000000 | OfficeUi.RULE);

        int top = ry + 21, bottom = top + visibleHeight();
        g.enableScissor(rx, top, rx + RECEIPT_W, bottom);
        int y = top - scroll;
        if (data.day() < 0) {
            for (FormattedCharSequence line : font.split(Component.translatable("busybusiness.counter.no_page"),
                    RECEIPT_W - 12)) {
                g.drawString(font, line, rx + 6, y + 2, OfficeUi.FAINT, false);
                y += 10;
            }
            g.disableScissor();
            return;
        }
        int right = rx + RECEIPT_W - 6;
        long total = 0;
        if (data.sales().isEmpty()) {
            OfficeUi.text(g, font, Component.translatable("busybusiness.page.nothing_sold"), rx + 6, y + 3,
                    OfficeUi.FAINT, RECEIPT_W - 12);
            y += SALE_ROW;
        }
        for (CounterPayload.Sale s : data.sales()) {
            total += s.cents();
            ItemStack good = OfficeUi.goodItem(s.goodId());
            OfficeUi.smallItem(g, good, rx + 5, y);
            String money = "+" + Money.format(s.cents());
            String units = "×" + s.units();
            int moneyX = right - font.width(money);
            int unitsX = moneyX - 6 - font.width(units);
            OfficeUi.text(g, font, good.getHoverName(), rx + 20, y + 3, OfficeUi.INK, unitsX - 4 - (rx + 20));
            g.drawString(font, units, unitsX, y + 3, OfficeUi.LABEL, false);
            g.drawString(font, money, moneyX, y + 3, OfficeUi.MONEY_IN, false);
            y += SALE_ROW;
        }
        for (int x = rx + 5; x < right; x += 2) g.fill(x, y, x + 1, y + 1, 0xFF000000 | OfficeUi.FAINT);
        y += 4;
        g.drawString(font, Component.translatable("busybusiness.counter.total"), rx + 6, y, OfficeUi.INK, false);
        OfficeUi.textRight(g, font, "+" + Money.format(total), right, y, OfficeUi.MONEY_IN);
        y += 12;
        g.drawString(font, Component.translatable(data.customers() == 1 ? "busybusiness.counter.customer"
                : "busybusiness.counter.customers", data.customers()), rx + 6, y, OfficeUi.LABEL, false);
        y += 12;
        for (CounterPayload.Comment c : data.comments()) {
            face(g, c.professionId(), rx + 5, y);
            String s = OfficeUi.fit(font, comment(c), RECEIPT_W - 24);
            g.fill(rx + 16, y, rx + 18 + font.width(s) + 2, y + 10, TAG);
            g.drawString(font, s, rx + 18, y + 1, c.good() ? OfficeUi.MONEY_IN : OfficeUi.MONEY_OUT, false);
            y += COMMENT_ROW;
        }
        g.disableScissor();
        if (scroll > 0) g.drawString(font, "▲", rx + RECEIPT_W - 12, top, OfficeUi.FAINT, false);
        if (scroll < contentHeight() - visibleHeight()) {
            g.drawString(font, "▼", rx + RECEIPT_W - 12, bottom - 8, OfficeUi.FAINT, false);
        }
    }

    /** Without a village, a company or own land: one notice with its icon, in the middle of the receipt. */
    private void notice(GuiGraphics g, int rx, int ry) {
        int cx = rx + RECEIPT_W / 2;
        g.pose().pushPose();
        g.pose().translate(cx - 16, ry + 18, 0);
        g.pose().scale(2, 2, 1);
        switch (data.state()) {
            case NO_VILLAGE -> g.renderItem(new ItemStack(Items.BELL), 0, 0);
            case REGISTER_FIRST -> g.blit(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID,
                    "textures/item/licence.png"), 0, 0, 0, 0, 16, 16, 16, 16);
            default -> g.renderItem(new ItemStack(ModContent.BOUNDARY_STONE.get()), 0, 0);
        }
        g.pose().popPose();
        int y = ry + 60;
        for (FormattedCharSequence line : font.split(noticeText(), RECEIPT_W - 16)) {
            g.drawString(font, line, cx - font.width(line) / 2, y, OfficeUi.INK, false);
            y += 10;
        }
    }

    private Component noticeText() {
        return switch (data.state()) {
            case NO_VILLAGE -> data.lines().isEmpty() ? Component.empty() : data.lines().get(0);
            case REGISTER_FIRST -> data.lines().isEmpty() ? Component.empty() : data.lines().get(data.lines().size() - 1);
            default -> Component.translatable("busybusiness.counter.no_premises");
        };
    }

    private static Component comment(CounterPayload.Comment c) {
        return Component.translatable("busybusiness.comment." + c.reaction(),
                OfficeUi.goodItem(c.goodId()).getHoverName());
    }

    /** A villager's face (8 x 10) from the villager texture, with their profession's clothes if known. */
    static void face(GuiGraphics g, String professionId, int x, int y) {
        g.blit(ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png"), x, y, 8, 8, 8, 10, 64, 64);
        ResourceLocation id = professionId.isEmpty() || professionId.endsWith(":none") ? null
                : ResourceLocation.tryParse(professionId);
        if (id == null) return;
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                "textures/entity/villager/profession/" + id.getPath() + ".png");
        if (Minecraft.getInstance().getResourceManager().getResource(tex).isPresent()) {
            g.blit(tex, x, y, 8, 8, 8, 10, 64, 64);
        }
    }

    // ---------------------------------------------------------------- the cards

    private void cards(GuiGraphics g) {
        int x = px + CARDS_X, y = py + RECEIPT_Y;
        // The premises.
        OfficeUi.paper(g, x, y, CARDS_W, 22, false);
        ItemStack premisesIcon = new ItemStack(switch (data.premises()) {
            case "stall" -> ModContent.COUNTER.get().asItem();
            case "plot" -> ModContent.BOUNDARY_STONE.get().asItem();
            default -> Items.BARRIER;
        });
        g.renderItem(premisesIcon, x + 3, y + 3);
        String key = switch (data.premises()) {
            case "stall" -> "busybusiness.counter.stall";
            case "plot" -> "busybusiness.counter.plot";
            default -> "busybusiness.counter.no_local";
        };
        boolean hasPremises = !data.premises().isEmpty();
        String reach = hasPremises ? data.reach() + " %" : "";
        OfficeUi.textRight(g, font, reach, x + CARDS_W - 6, y + 7, OfficeUi.MONEY_IN);
        OfficeUi.text(g, font, Component.translatable(key), x + 22, y + 7,
                hasPremises ? OfficeUi.INK : OfficeUi.MONEY_OUT, CARDS_W - 30 - font.width(reach));

        // Today's presence.
        y += 26;
        OfficeUi.paper(g, x, y, CARDS_W, 22, false);
        g.renderItem(new ItemStack(Items.CLOCK), x + 3, y + 3);
        OfficeUi.text(g, font, Component.translatable("busybusiness.counter.here_today"), x + 22, y + 3,
                OfficeUi.INK, CARDS_W - 28);
        int barW = CARDS_W - 28;
        g.fill(x + 22, y + 14, x + 22 + barW, y + 17, 0xFFC9B48A);
        g.fill(x + 22, y + 14, x + 22 + barW * Math.max(0, Math.min(100, data.presence())) / 100, y + 17, 0xFFE8B020);

        // What it sells.
        y += 26;
        OfficeUi.paper(g, x, y, CARDS_W, 22, false);
        String sells = Component.translatable("busybusiness.counter.sells_label").getString();
        g.drawString(font, sells, x + 5, y + 7, OfficeUi.LABEL, false);
        int ix = x + 9 + font.width(sells);
        for (String sector : data.sectors()) {
            if (ix + 16 > x + CARDS_W - 3) break;
            g.renderItem(OfficeUi.sectorItem(sector), ix, y + 3);
            ix += 17;
        }

        // The suppliers' notes, pinned.
        y += 26;
        List<CounterPayload.Note> notes = data.notes();
        for (int i = 0; i < Math.min(NOTE_SLOTS, notes.size()); i++, y += 30) {
            OfficeUi.paper(g, x, y + 2, CARDS_W, 26, true);
            if (i == NOTE_SLOTS - 1 && notes.size() > NOTE_SLOTS) {
                OfficeUi.text(g, font, Component.translatable("busybusiness.counter.more_notes",
                        notes.size() - NOTE_SLOTS + 1), x + 6, y + 11, OfficeUi.LABEL, CARDS_W - 12);
                continue;
            }
            CounterPayload.Note n = notes.get(i);
            g.renderItem(OfficeUi.goodItem(n.goodId()), x + 3, y + 7);
            OfficeUi.text(g, font, n.trade(), x + 22, y + 6, OfficeUi.INK, CARDS_W - 28);
            OfficeUi.text(g, font, Component.translatable("busybusiness.counter.note." + n.kind(), n.amount()),
                    x + 22, y + 16, noteColour(n.kind()), CARDS_W - 28);
        }
    }

    private static int noteColour(String kind) {
        return switch (kind) {
            case "delivered", "resumed", "breakdown_over" -> OfficeUi.MONEY_IN;
            case "billed", "ended" -> OfficeUi.LABEL;
            default -> OfficeUi.MONEY_OUT;
        };
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (plain()) {
            g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
            text.draw(g, font, width / 2 - Math.min(320, width - 40) / 2, 34, height - 80);
            return;
        }
        tooltips(g, mouseX, mouseY);
    }

    private void tooltips(GuiGraphics g, int mx, int my) {
        int rx = px + RECEIPT_X, ry = py + RECEIPT_Y;
        if (open() && OfficeUi.in(mx, my, rx, ry, RECEIPT_W, 18) && !data.pageLines().isEmpty()) {
            g.renderComponentTooltip(font, data.pageLines(), mx, my);
            return;
        }
        if (open() && data.day() >= 0) {
            int top = ry + 21;
            int y = top - scroll + Math.max(1, data.sales().size()) * SALE_ROW + 28;
            for (CounterPayload.Comment c : data.comments()) {
                if (my >= top && my < top + visibleHeight() && OfficeUi.in(mx, my, rx, y, RECEIPT_W, COMMENT_ROW)) {
                    setTooltipForNextRenderPass(Component.translatable("busybusiness.page.comment", comment(c), c.count()));
                    return;
                }
                y += COMMENT_ROW;
            }
        }
        if (data.state() == CounterPayload.State.NO_VILLAGE || data.state() == CounterPayload.State.REGISTER_FIRST) return;
        int x = px + CARDS_X, y = py + RECEIPT_Y;
        if (OfficeUi.in(mx, my, x, y, CARDS_W, 22)) {
            setTooltipForNextRenderPass(data.premisesLine());
        } else if (OfficeUi.in(mx, my, x, y + 26, CARDS_W, 22)) {
            setTooltipForNextRenderPass(data.presenceLine());
        } else if (OfficeUi.in(mx, my, x, y + 52, CARDS_W, 22)) {
            setTooltipForNextRenderPass(data.sectorsLine());
        } else {
            List<CounterPayload.Note> notes = data.notes();
            for (int i = 0; i < Math.min(NOTE_SLOTS, notes.size()); i++) {
                if (!OfficeUi.in(mx, my, x, y + 78 + i * 30, CARDS_W, 30)) continue;
                if (i == NOTE_SLOTS - 1 && notes.size() > NOTE_SLOTS) {
                    List<Component> rest = new ArrayList<>();
                    for (int j = i; j < notes.size(); j++) rest.add(notes.get(j).full());
                    g.renderComponentTooltip(font, rest, mx, my);
                } else {
                    setTooltipForNextRenderPass(notes.get(i).full());
                }
            }
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** Lines of text wrapped to a width, drawn with a scroll offset (the bankbook, for now). */
    static final class TextPanel {
        static final int LINE = 11;
        private final List<FormattedCharSequence> wrapped = new ArrayList<>();
        private int scroll;

        void set(Font font, List<Component> lines, int width) {
            wrapped.clear();
            for (Component line : lines) {
                if (line.getString().isEmpty()) wrapped.add(FormattedCharSequence.EMPTY);
                else wrapped.addAll(font.split(line, width));
            }
            scroll = 0;
        }

        void scroll(double amount, int height) {
            int max = Math.max(0, wrapped.size() - Math.max(1, height / LINE));
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
        }

        void draw(GuiGraphics g, Font font, int x, int y, int height) {
            int end = Math.min(wrapped.size(), scroll + Math.max(1, height / LINE));
            for (int i = scroll; i < end; i++) {
                g.drawString(font, wrapped.get(i), x, y, 0xE0E0E0);
                y += LINE;
            }
        }
    }
}
