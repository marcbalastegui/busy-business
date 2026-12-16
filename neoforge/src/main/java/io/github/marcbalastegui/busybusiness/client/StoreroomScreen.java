package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.block.StoreroomMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The storeroom (docs/GUI_TIENDA_Y_PAPELES.md): vanilla's grey chest, as Farmer's Delight does, with a crate lid on
 * top carrying its name on a paper label, "Oldest goes out first" under it, and a dot in the corner of each stack
 * that goes bad: green while it has more than half its life, yellow at 2 days or less (or half its life), red if
 * it goes bad tonight. The tooltip says how many days it has left.
 */
public final class StoreroomScreen extends AbstractContainerScreen<StoreroomMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int ROWS = 3;
    /** Room above the panel for the lid. */
    private static final int LID = 12;

    public StoreroomScreen(StoreroomMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + ROWS * 18;
        inventoryLabelY = imageHeight - 94;
        titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(LID, topPos + LID / 2);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, ROWS * 18 + 17);
        g.blit(BACKGROUND, leftPos, topPos + ROWS * 18 + 17, 0, 126, imageWidth, 96);
        // The lid, a little wider than the chest, with the name on a paper label.
        g.blitSprite(OfficeUi.shop("crate_lid"), leftPos - 4, topPos - LID, imageWidth + 8, 15);
        String name = OfficeUi.fit(font, title, imageWidth - 40);
        int w = font.width(name) + 10;
        OfficeUi.paper(g, leftPos + 6, topPos - LID + 1, w, 13, false);
        g.drawString(font, name, leftPos + 11, topPos - LID + 4, OfficeUi.INK, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, OfficeUi.fit(font, Component.translatable("busybusiness.storeroom.oldest_first"),
                imageWidth - 16), 8, titleLabelY, 0x404040, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        // The dots go over the items.
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        for (int i = 0; i < ROWS * 9; i++) {
            Slot slot = menu.slots.get(i);
            int days = daysLeft(i);
            if (days < 0) continue;
            g.blitSprite(OfficeUi.shop(dot(days, life(slot.getItem()))), slot.x - 1, slot.y - 1, 4, 4);
        }
        g.pose().popPose();
    }

    /** The goods that go bad get one more line: how many days they have left. */
    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (menu.getCarried().isEmpty() && hoveredSlot != null && hoveredSlot.hasItem()
                && hoveredSlot.index < ROWS * 9 && daysLeft(hoveredSlot.index) >= 0) {
            ItemStack stack = hoveredSlot.getItem();
            List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(stack));
            int days = daysLeft(hoveredSlot.index);
            lines.add(days == 0 ? Component.translatable("busybusiness.storeroom.expires_today").withStyle(ChatFormatting.RED)
                    : Component.translatable(days == 1 ? "busybusiness.storeroom.expires_day"
                    : "busybusiness.storeroom.expires_days", days).withStyle(days <= 2 ? ChatFormatting.GOLD
                    : ChatFormatting.GRAY));
            g.renderTooltip(font, lines, stack.getTooltipImage(), stack, x, y);
            return;
        }
        super.renderTooltip(g, x, y);
    }

    /** Days the stack in this slot can still be sold (its oldest unit), or -1 if it never goes bad. */
    private int daysLeft(int index) {
        ItemStack stack = menu.slots.get(index).getItem();
        if (stack.isEmpty()) return -1;
        String good = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        StoreroomMenu.Fresh fresh = menu.fresh().get(good);
        if (fresh == null || fresh.shelfLife() <= 0) return -1;
        int before = 0;
        for (int i = 0; i < index; i++) {
            ItemStack other = menu.slots.get(i).getItem();
            if (!other.isEmpty() && other.getItem() == stack.getItem()) before += other.getCount();
        }
        return fresh.daysLeftAt(before);
    }

    private int life(ItemStack stack) {
        StoreroomMenu.Fresh fresh = menu.fresh().get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return fresh == null ? 0 : fresh.shelfLife();
    }

    static String dot(int daysLeft, int life) {
        if (daysLeft == 0) return "fresh_today";
        if (StoreroomMenu.goesOffSoon(daysLeft, life)) return "fresh_soon";
        return "fresh_good";
    }
}
