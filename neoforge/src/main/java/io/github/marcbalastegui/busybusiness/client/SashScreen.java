package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.item.LinedSashItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * The lined sash (Daemon Designer, docs/gui/Faja_GUI.png): the red lining with its three pockets over vanilla's grey
 * inventory, the name on a paper label, and "they cannot take it from you" under the pockets.
 */
public final class SashScreen extends AbstractContainerScreen<LinedSashItem.Menu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final ResourceLocation LINING = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime/sash_lining");
    private static final ResourceLocation POCKET = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime/pocket_slot");
    private static final int ROWS = 3, LID = 12, CREAM = 0xFFF2E6C8;

    public SashScreen(LinedSashItem.Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + ROWS * 18;
        inventoryLabelY = LinedSashItem.Menu.INVENTORY_Y - 11;
        titleLabelY = -1000; // the name goes on the label above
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
        // The lining over where a chest's rows would be, the pockets in the middle and the help under them.
        g.blitSprite(LINING, leftPos + 7, topPos + 7, imageWidth - 14, ROWS * 18 + 10);
        for (int i = 0; i < LinedSashItem.SIZE; i++) {
            g.blitSprite(POCKET, leftPos + LinedSashItem.Menu.POCKET_X - 1 + i * 18, topPos + LinedSashItem.Menu.POCKET_Y - 1, 18, 18);
        }
        Component safe = Component.translatable("busybusiness.sash.safe");
        g.drawString(font, safe, leftPos + (imageWidth - font.width(safe)) / 2, topPos + 58, CREAM, false);
        String name = OfficeUi.fit(font, title, imageWidth - 40);
        int w = font.width(name) + 10;
        int x = leftPos + (imageWidth - w) / 2;
        OfficeUi.paper(g, x, topPos - LID + 1, w, 13, false);
        g.drawString(font, name, x + 5, topPos - LID + 4, OfficeUi.INK, false);
    }
}
