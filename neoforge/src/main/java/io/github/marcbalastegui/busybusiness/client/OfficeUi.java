package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * The pieces of the office screens (docs/GUI_OFICINAS.md): "the desk is the interface". The villager's desk is the
 * panel, the information lies on paper on top, a banner carries the office's name and the villager peeks over it.
 * Sprites are in textures/gui/sprites/office/; those with a .mcmeta stretch (nine-slice).
 */
final class OfficeUi {
    private OfficeUi() {}

    static final int PANEL_W = 300;
    static final int PANEL_H = 196;
    /** Room above the panel for the banner and the villager. */
    static final int TOP_ROOM = 46;

    // Colours of the design.
    static final int INK = 0x4A3A22;
    static final int LABEL = 0x6C5A36;
    static final int FAINT = 0x8A7A5A;
    static final int MONEY_IN = 0x1D6B2D;
    static final int MONEY_OUT = 0x8A2020;
    static final int ON_CLOTH = 0xF6D9C0;
    static final int RULE = 0xC9B9A0;
    static final int MESSAGE = 0xFFE070;
    static final int GOLD_TEXT = 0x4A2502;
    static final int WOOD_TEXT = 0xF6ECD0;
    static final int WOOD_TEXT_HOVER = 0xFFF4A0;

    static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "office/" + name);
    }

    /** A sprite of the shop's blocks (textures/gui/sprites/shop/, docs/GUI_TIENDA_Y_PAPELES.md). */
    static ResourceLocation shop(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "shop/" + name);
    }

    static ResourceLocation icon(String name) {
        return sprite("icon/" + name);
    }

    /** The panel's corner: centred, leaving room above for the banner and the villager if the screen has it. */
    static int panelX(int screenW) { return (screenW - PANEL_W) / 2; }

    static int panelY(int screenH) {
        int free = screenH - PANEL_H;
        return free >= TOP_ROOM ? TOP_ROOM + (free - TOP_ROOM) / 2 : Math.max(0, free / 2);
    }

    /** Text cut to fit {@code width}, with "…" when it does not. */
    static String fit(Font font, Component text, int width) {
        String s = text.getString();
        if (font.width(s) <= width) return s;
        return font.plainSubstrByWidth(s, Math.max(0, width - font.width("…"))) + "…";
    }

    static void text(GuiGraphics g, Font font, Component text, int x, int y, int color, int width) {
        g.drawString(font, fit(font, text, width), x, y, color, false);
    }

    /** Right-aligned within [.., right]. */
    static void textRight(GuiGraphics g, Font font, String text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    /** A figure at double size (the balance, the amount). */
    static void big(GuiGraphics g, Font font, String text, int x, int y, int color, boolean rightAligned) {
        g.pose().pushPose();
        int w = font.width(text) * 2;
        g.pose().translate(rightAligned ? x - w : x, y, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** The parchment banner with the office's name, centred on {@code cx}, its top at {@code y}. */
    static void banner(GuiGraphics g, Font font, Component title, int cx, int y, int maxWidth) {
        String s = fit(font, title, maxWidth - 24);
        int w = font.width(s) + 24;
        g.blitSprite(sprite("banner"), cx - w / 2, y, w, 18);
        g.drawString(font, s, cx - font.width(s) / 2, y + 5, INK, false);
    }

    /** A sheet of paper (its shadow included), with a pin on top in the middle if {@code pinned}. */
    static void paper(GuiGraphics g, int x, int y, int w, int h, boolean pinned) {
        g.blitSprite(sprite("paper"), x, y, w, h);
        if (pinned) g.blitSprite(icon("pin"), x + w / 2 - 2, y - 1, 3, 3);
    }

    /** An open book: the cover, two pages and the spine. */
    static void openBook(GuiGraphics g, String cover, int x, int y, int w, int h) {
        g.blitSprite(sprite(cover), x, y, w, h);
        int pw = (w - 2 - 6 - 2) / 2;
        g.blitSprite(sprite("page"), x + 3, y + 3, pw + 1, h - 8);
        g.blitSprite(sprite("page"), x + 3 + pw + 1, y + 3, pw + 1, h - 8);
        g.fill(x + 3 + pw + 1, y + 4, x + 3 + pw + 2, y + h - 6, 0xFF8A7448);
    }

    /**
     * The villager peeking over the desk, following the mouse: only head and shoulders show, the panel (drawn
     * afterwards) hides the rest. Not drawn if not loaded or if there is no room above the panel.
     */
    static void villager(GuiGraphics g, int entityId, int x, int panelY, int mouseX, int mouseY) {
        if (panelY < TOP_ROOM || Minecraft.getInstance().level == null) return;
        if (!(Minecraft.getInstance().level.getEntity(entityId) instanceof LivingEntity e)) return;
        int size = 30;
        int top = panelY - TOP_ROOM;
        // The body's middle goes about 10 px above the panel's edge, so the head shows above it.
        int bottom = 2 * (panelY - 8) - top;
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, top, x + 40, bottom, size, 0.0625f, mouseX, mouseY, e);
    }

    /** Wood or gold: the kinds of button of the design (spruce is the shop's). */
    enum Wood {
        DARK_OAK("office/button_dark_oak"), OAK("office/button_oak"), GOLD("office/button_gold"),
        SPRUCE("shop/button_spruce");

        final String sprite;

        Wood(String sprite) { this.sprite = sprite; }
    }

    /**
     * A button drawn with the office sprites: wood (dark oak, oak) or gold for the main action. It may carry an
     * icon glyph or an item on its left, and act as a toggle ({@link #selected}).
     */
    static class OfficeButton extends AbstractButton {
        private final Wood wood;
        private final Runnable action;
        ResourceLocation icon;
        ItemStack item = ItemStack.EMPTY;
        boolean selected;
        boolean centred = true;

        OfficeButton(int x, int y, int w, int h, Wood wood, Component label, Runnable action) {
            super(x, y, w, h, label);
            this.wood = wood;
            this.action = action;
        }

        OfficeButton icon(String name) {
            this.icon = OfficeUi.icon(name);
            return this;
        }

        OfficeButton item(ItemStack stack) {
            this.item = stack;
            return this;
        }

        OfficeButton tip(Component text) {
            if (text != null && !text.getString().isEmpty()) setTooltip(Tooltip.create(text));
            return this;
        }

        @Override
        public void onPress() { action.run(); }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean lit = active && (isHoveredOrFocused() || selected);
            String suffix = !active ? "_disabled" : lit ? "_highlighted" : "";
            g.blitSprite(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, wood.sprite + suffix), getX(), getY(), getWidth(), getHeight());
            if (getMessage().getString().isEmpty()) {
                // Only an icon: centre it.
                if (icon != null) g.blitSprite(icon, getX() + (getWidth() - 10) / 2, getY() + (getHeight() - 10) / 2, 10, 10);
                else if (!item.isEmpty()) g.renderItem(item, getX() + (getWidth() - 16) / 2, getY() + (getHeight() - 16) / 2);
                return;
            }
            Font font = Minecraft.getInstance().font;
            // Small buttons (the bank's steps, "All") need every pixel: the wood's border is 3 px.
            int pad = getWidth() < 34 ? 1 : wood == Wood.GOLD ? 4 : 3;
            int left = getX() + pad;
            if (icon != null) {
                g.blitSprite(icon, left, getY() + (getHeight() - 10) / 2, 10, 10);
                left += 11;
            } else if (!item.isEmpty()) {
                g.renderItem(item, left - 1, getY() + (getHeight() - 16) / 2);
                left += 17;
            }
            int room = getX() + getWidth() - pad - left;
            String s = fit(font, getMessage(), room);
            int x = centred ? left + (room - font.width(s)) / 2 : left;
            int y = getY() + (getHeight() - 8) / 2 + 1;
            if (wood == Wood.GOLD) {
                g.drawString(font, s, x, y, active ? GOLD_TEXT : 0x8A6A3A, false);
            } else {
                g.drawString(font, s, x, y, !active ? 0xA09A90 : lit ? WOOD_TEXT_HOVER : WOOD_TEXT, true);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** A bookmark that changes section: an item on a leather or cloth tab, 3 px higher when selected. */
    static final class Tab extends AbstractButton {
        private final String kind;
        private final ItemStack item;
        private final Runnable action;
        boolean selected;
        /** A drawn icon instead of the item, or null. */
        ResourceLocation icon;

        Tab(int x, int y, String kind, ItemStack item, Component name, Runnable action) {
            super(x, y - 3, 22, 23, name);
            this.kind = kind;
            this.item = item;
            this.action = action;
            setTooltip(Tooltip.create(name));
        }

        @Override
        public void onPress() { action.run(); }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int y = selected ? getY() : getY() + 3;
            g.blitSprite(sprite(kind + (selected ? "_selected" : "")), getX(), y, 22, 20);
            if (icon != null) g.blitSprite(icon, getX() + 3, y + (selected ? 1 : 2), 16, 16);
            else g.renderItem(item, getX() + 3, y + (selected ? 1 : 2));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // ---------------------------------------------------------------- the agency's family of screens

    /**
     * The bookmarks of the agency's screens, at the top right of the panel: Papers, Suppliers and, where the town
     * hall acts as agency, back to the Town hall. {@code selected} is the index of the screen shown.
     */
    static java.util.List<Tab> agencyTabs(int px, int py, int office, boolean townHall, int selected) {
        java.util.List<Tab> tabs = new java.util.ArrayList<>();
        int n = townHall ? 4 : 3;
        int x = px + PANEL_W - 12 - 24 * n;
        tabs.add(new Tab(x, py + 16, "tab_leather_r",
                new ItemStack(io.github.marcbalastegui.busybusiness.ModContent.INTRODUCTION_LETTER.get()),
                Component.translatable("busybusiness.agency.tab.papers"), () -> net.neoforged.neoforge.network.PacketDistributor
                .sendToServer(new io.github.marcbalastegui.busybusiness.network.AgencyActionPayload(
                        io.github.marcbalastegui.busybusiness.network.AgencyActionPayload.Action.OPEN, office, "", ""))));
        tabs.add(new Tab(x + 24, py + 16, "tab_leather_r",
                new ItemStack(io.github.marcbalastegui.busybusiness.ModContent.SUPPLY_CONTRACT.get()),
                Component.translatable("busybusiness.supply.open"), () -> net.neoforged.neoforge.network.PacketDistributor
                .sendToServer(io.github.marcbalastegui.busybusiness.network.SupplyActionPayload.open(office))));
        tabs.add(new Tab(x + 48, py + 16, "tab_leather_r", new ItemStack(net.minecraft.world.item.Items.NAME_TAG),
                Component.translatable("busybusiness.staff.tab"), () -> net.neoforged.neoforge.network.PacketDistributor
                .sendToServer(io.github.marcbalastegui.busybusiness.network.StaffActionPayload.open(office))));
        if (townHall) {
            tabs.add(new Tab(x + 72, py + 16, "tab_cloth_b",
                    new ItemStack(io.github.marcbalastegui.busybusiness.ModContent.TOWN_HALL_DESK.get()),
                    Component.translatable("busybusiness.town_hall.banner"), () -> net.neoforged.neoforge.network.PacketDistributor
                    .sendToServer(new io.github.marcbalastegui.busybusiness.network.TownHallActionPayload(
                            io.github.marcbalastegui.busybusiness.network.TownHallActionPayload.Action.OPEN, office, ""))));
        }
        tabs.get(selected).selected = true;
        return tabs;
    }

    /** The clipboard of the agency with its clip and a sheet of paper on it. */
    static void clipboard(GuiGraphics g, int x, int y, int w, int h) {
        g.blitSprite(sprite("clipboard"), x, y, w, h);
        g.blitSprite(sprite("paper"), x + 8, y + 12, w - 14, h - 16);
        g.blitSprite(sprite("clip"), x + w / 2 - 15, y - 8, 30, 20);
    }

    /** An item drawn smaller (scale 0.75: 12 px), for lists. */
    static void smallItem(GuiGraphics g, ItemStack stack, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** The item that stands for a sector on its licence card. */
    static ItemStack sectorItem(String sector) {
        return new ItemStack(switch (sector) {
            case "food" -> net.minecraft.world.item.Items.BREAD;
            case "tools" -> net.minecraft.world.item.Items.IRON_SWORD;
            case "fishery" -> net.minecraft.world.item.Items.COD;
            case "remedies" -> io.github.marcbalastegui.busybusiness.ModContent.SYRUP.get();
            case "materials" -> net.minecraft.world.item.Items.BRICK;
            default -> net.minecraft.world.item.Items.PAPER;
        });
    }

    /** An item of the game by its id ("minecraft:bread"), or paper if unknown. */
    static ItemStack goodItem(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? new ItemStack(net.minecraft.world.item.Items.PAPER)
                : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl));
    }

    /** One line of text over the gold button, in the right column: the answer to the last action. */
    static void message(GuiGraphics g, Font font, Component message, int x, int y, int width) {
        if (message.getString().isEmpty()) return;
        String s = fit(font, message, width);
        g.drawString(font, s, x + width - font.width(s), y, MESSAGE, true);
    }

    // ---- papers (docs/GUI_TIENDA_Y_PAPELES.md)

    /** A sprite of the papers (textures/gui/sprites/paper/). */
    static ResourceLocation paperSprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "paper/" + name);
    }

    /** The company's signature: a wavy ink line of 1 px over the line to sign on. */
    static void signature(GuiGraphics g, int x, int y, int w) {
        int[] wave = {2, 1, 0, 1, 2, 3, 2, 1, 0, 0, 1, 2, 3, 3, 2, 1, 0, 1, 2, 3};
        for (int i = 0; i < Math.min(w, wave.length * 2); i++) {
            g.fill(x + i, y + wave[i % wave.length], x + i + 1, y + wave[i % wave.length] + 1, 0xFF2C3A6A);
        }
    }

    /** The line to sign on. */
    static void signLine(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, 0xFF8A7A5A);
    }

    /** A dotted line of 1 px. */
    static void dotted(GuiGraphics g, int x, int y, int w, int colour) {
        for (int i = 0; i < w; i += 2) g.fill(x + i, y, x + i + 1, y + 1, colour);
    }

    /** The button under a paper that closes it ("Fold"). */
    static OfficeButton fold(int cx, int y, Runnable close) {
        return new OfficeButton(cx - 30, y, 60, 20, Wood.OAK, Component.translatable("busybusiness.paper.fold"), close);
    }

    static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
