package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.ActionPayload;
import io.github.marcbalastegui.busybusiness.network.BoardPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The price board: each good the shop may sell, the price the player writes (empty: not on sale), and next to it
 * the lonja's price and what is in the storerooms.
 */
public final class BoardScreen extends Screen {
    private static final int ROW = 24;
    private final BoardPayload data;
    private final List<EditBox> boxes = new ArrayList<>();

    BoardScreen(BoardPayload data) {
        super(Component.translatable("block.busybusiness.price_board"));
        this.data = data;
    }

    private int left() { return width / 2 - 150; }
    private int top() { return 40; }

    @Override
    protected void init() {
        boxes.clear();
        for (int i = 0; i < data.rows().size(); i++) {
            BoardPayload.Row row = data.rows().get(i);
            EditBox box = new EditBox(font, left() + 130, top() + i * ROW, 50, 18,
                    Component.translatable("busybusiness.board.price"));
            box.setMaxLength(7);
            box.setFilter(s -> s.matches("[0-9]*([.,][0-9]{0,2})?"));
            box.setValue(row.price() > 0 ? Money.format(row.price()) : "");
            boxes.add(box);
            addRenderableWidget(box);
        }
        int y = top() + data.rows().size() * ROW + 8;
        addRenderableWidget(Button.builder(Component.translatable("busybusiness.board.save"), b -> save())
                .bounds(width / 2 - 104, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(width / 2 + 4, y, 100, 20).build());
    }

    private void save() {
        Map<String, Long> prices = new HashMap<>();
        for (int i = 0; i < boxes.size(); i++) {
            String text = boxes.get(i).getValue().trim().replace(',', '.');
            long cents = 0;
            if (!text.isEmpty() && !text.equals(".")) cents = Math.round(Double.parseDouble(text) * 100);
            prices.put(data.rows().get(i).goodId(), cents);
        }
        PacketDistributor.sendToServer(new ActionPayload(ActionPayload.Action.SET_PRICES, data.pos(), "", prices));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        g.drawString(font, Component.translatable("busybusiness.board.header"), left() + 190, top() - 12, 0xA0A0A0);
        if (data.rows().isEmpty()) {
            g.drawCenteredString(font, Component.translatable("busybusiness.board.empty"), width / 2, top(), 0xE0E0E0);
        }
        for (int i = 0; i < data.rows().size(); i++) {
            BoardPayload.Row row = data.rows().get(i);
            int y = top() + i * ROW;
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(row.goodId())));
            g.renderItem(stack, left(), y + 1);
            g.drawString(font, stack.getHoverName(), left() + 20, y + 5, 0xFFFFFF);
            g.drawString(font, Component.translatable("busybusiness.board.row", Money.format(row.lonja()), row.stock()),
                    left() + 190, y + 5, 0xC0C0C0);
        }
    }
}
