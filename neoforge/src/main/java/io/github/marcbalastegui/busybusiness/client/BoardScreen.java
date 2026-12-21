package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.BoardPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The price board (docs/GUI_TIENDA_Y_PAPELES.md): a slate hanging from a nail, written in chalk. Each good the
 * shop may sell, the price the player writes in its chalk box (empty: not on sale), an arrow comparing it with the
 * lonja, the lonja's price and what is in the storerooms. More goods than fit: the wheel scrolls.
 */
public final class BoardScreen extends Screen {
    private static final int W = 300;
    private static final int H = 190;
    /** Room above the board for the cord and the nail. */
    private static final int HANG = 26;
    private static final int ROW = 26;
    private static final int FIRST_ROW = 30;
    private static final int VISIBLE = 4;

    // Chalk.
    private static final int CHALK = 0xE8EBE6;
    private static final int DIM = 0xA8AEA6;
    private static final int RED = 0xCF7D6C;

    // Columns, from the board's left edge.
    private static final int NAME = 34;
    private static final int BOX = 128;
    private static final int ARROW = 177;
    private static final int LONJA = 188;
    private static final int STORE = 236;

    private final BoardPayload data;
    private final List<EditBox> boxes = new ArrayList<>();
    private final List<String> typed = new ArrayList<>();
    private int scroll;
    private int px;
    private int py;

    BoardScreen(BoardPayload data) {
        super(Component.translatable("block.busybusiness.price_board"));
        this.data = data;
        for (BoardPayload.Row row : data.rows()) typed.add(row.price() > 0 ? Money.format(row.price()) : "");
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        int free = height - H - 6;
        py = free >= HANG ? HANG + (free - HANG) / 2 : Math.max(0, free / 2);
        if (!boxes.isEmpty()) {
            for (int i = 0; i < boxes.size(); i++) typed.set(i, boxes.get(i).getValue());
        }
        boxes.clear();
        for (int i = 0; i < data.rows().size(); i++) {
            EditBox box = new EditBox(font, 0, 0, 28, 10, Component.translatable("busybusiness.board.price"));
            box.setBordered(false);
            box.setTextColor(CHALK);
            box.setMaxLength(7);
            box.setFilter(s -> s.matches("[0-9]*([.,][0-9]{0,2})?"));
            box.setValue(typed.get(i));
            boxes.add(box);
            addRenderableWidget(box);
        }
        place();
        int by = py + H - 30;
        addRenderableWidget(new OfficeUi.OfficeButton(px + W - 132, by, 58, 20, OfficeUi.Wood.SPRUCE,
                Component.translatable("gui.cancel"), this::onClose));
        addRenderableWidget(new OfficeUi.OfficeButton(px + W - 70, by, 58, 20, OfficeUi.Wood.GOLD,
                Component.translatable("busybusiness.board.save"), this::save));
    }

    /** Puts each chalk box on its row, hiding those scrolled out of sight. */
    private void place() {
        for (int i = 0; i < boxes.size(); i++) {
            EditBox box = boxes.get(i);
            int r = i - scroll;
            box.visible = r >= 0 && r < VISIBLE;
            box.setPosition(px + BOX + 14, py + FIRST_ROW + r * ROW + 9);
            if (!box.visible && box.isFocused()) {
                box.setFocused(false);
                setFocused(null);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, data.rows().size() - VISIBLE);
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            place();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void save() {
        Map<String, Long> prices = new HashMap<>();
        for (int i = 0; i < boxes.size(); i++) {
            prices.put(data.rows().get(i).goodId(), cents(boxes.get(i).getValue()));
        }
        PacketDistributor.sendToServer(new ActionPayload(ActionPayload.Action.SET_PRICES, data.pos(), prices));
        onClose();
    }

    private static long cents(String value) {
        String text = value.trim().replace(',', '.');
        if (text.isEmpty() || text.equals(".")) return 0;
        return Math.round(Double.parseDouble(text) * 100);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        // The cord from the board to the nail, then the board and its ledge with two pieces of chalk.
        int nx = px + W / 2, ny = py - HANG + 4;
        cord(g, px + 60, py, nx, ny + 2);
        cord(g, px + W - 60, py, nx, ny + 2);
        g.blitSprite(OfficeUi.shop("nail"), nx - 2, ny, 5, 5);
        g.blitSprite(OfficeUi.shop("panel_board"), px, py, W, H);
        g.blitSprite(OfficeUi.shop("board_ledge"), px - 4, py + H - 2, W + 8, 8);
        g.blitSprite(OfficeUi.shop("chalk_piece"), px + 28, py + H - 5, 10, 3);
        g.blitSprite(OfficeUi.shop("chalk_piece"), px + 44, py + H - 5, 10, 3);

        // Title and column heads.
        String title = OfficeUi.fit(font, Component.translatable("busybusiness.board.title"), BOX - 20);
        g.drawString(font, title, px + 14, py + 12, CHALK, false);
        for (int x = px + 14; x < px + 14 + font.width(title); x += 2) g.fill(x, py + 22, x + 1, py + 23, 0xFF000000 | DIM);
        OfficeUi.text(g, font, Component.translatable("busybusiness.board.lonja"), px + LONJA, py + 14, DIM, STORE - LONJA - 4);
        OfficeUi.text(g, font, Component.translatable("busybusiness.board.store"), px + STORE, py + 14, DIM, W - STORE - 12);

        if (data.rows().isEmpty()) {
            g.drawCenteredString(font, Component.translatable("busybusiness.board.empty"), px + W / 2, py + 70, CHALK);
            return;
        }
        ItemStack storeroom = new ItemStack(ModContent.STOREROOM.get());
        for (int r = 0; r < VISIBLE && r + scroll < data.rows().size(); r++) {
            int i = r + scroll;
            BoardPayload.Row row = data.rows().get(i);
            int y = py + FIRST_ROW + r * ROW;
            ItemStack good = OfficeUi.goodItem(row.goodId());
            g.renderItem(good, px + 12, y + 4);
            OfficeUi.text(g, font, good.getHoverName(), px + NAME, y + 9, CHALK, BOX - NAME - 4);

            EditBox box = boxes.get(i);
            g.blitSprite(OfficeUi.shop(box.isFocused() ? "chalk_box_focused" : "chalk_box"), px + BOX, y + 4, 44, 18);
            long price = cents(box.getValue());
            if (price > 0 || box.isFocused()) OfficeUi.smallItem(g, new ItemStack(Items.EMERALD), px + BOX + 2, y + 7);
            if (price > 0) {
                String arrow = price > row.lonja() * 1.2 ? "chalk_up" : price < row.lonja() ? "chalk_down" : "chalk_ok";
                g.blitSprite(OfficeUi.shop(arrow), px + ARROW, y + (arrow.equals("chalk_ok") ? 11 : 10), 5,
                        arrow.equals("chalk_ok") ? 3 : 5);
            }
            g.drawString(font, Money.format(row.lonja()), px + LONJA, y + 9, DIM, false);
            OfficeUi.smallItem(g, storeroom, px + STORE, y + 7);
            g.drawString(font, String.valueOf(row.stock()), px + STORE + 16, y + 9, row.stock() > 0 ? CHALK : RED, false);
        }
        if (scroll > 0) g.drawString(font, "▲", px + W - 16, py + FIRST_ROW, DIM, false);
        if (scroll + VISIBLE < data.rows().size()) {
            g.drawString(font, "▼", px + W - 16, py + FIRST_ROW + VISIBLE * ROW - 10, DIM, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        for (int r = 0; r < VISIBLE && r + scroll < data.rows().size(); r++) {
            int i = r + scroll;
            int y = py + FIRST_ROW + r * ROW;
            if (!OfficeUi.in(mouseX, mouseY, px + 10, y + 2, W - 20, ROW - 4)) continue;
            if (cents(boxes.get(i).getValue()) > 0) continue;
            Component tip = Component.translatable("busybusiness.board.empty_row");
            setTooltipForNextRenderPass(tip);
        }
    }

    /** A cord of 1 px from the board to the nail, with a lighter knot every 3 px. */
    private static void cord(GuiGraphics g, int x0, int y0, int x1, int y1) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int s = 0; s <= steps; s++) {
            int x = x0 + (x1 - x0) * s / steps, y = y0 + (y1 - y0) * s / steps;
            g.fill(x, y, x + 1, y + 1, s % 3 == 0 ? 0xFFB08850 : 0xFF8A6A3A);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
