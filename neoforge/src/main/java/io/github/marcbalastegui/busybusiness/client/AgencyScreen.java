package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.AgencyActionPayload;
import io.github.marcbalastegui.busybusiness.network.AgencyPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The agency (docs/GUI_OFICINAS.md): the clerk's desk with the checklist on a clipboard and a card per sector on
 * the right. Without a company the clipboard holds the registration form. Also opened at the mayor where the town
 * hall acts as agency.
 */
public final class AgencyScreen extends Screen {
    private static final int STEP_H = 17;
    private static final ResourceLocation LICENCE_ICON =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/item/licence.png");

    private final AgencyPayload data;
    private final List<SectorCard> cards = new ArrayList<>();
    private String sector;
    private EditBox name;
    private OfficeButton goldButton;
    private int px;
    private int py;

    AgencyScreen(AgencyPayload data) {
        super(data.title());
        this.data = data;
    }

    @Override
    protected void init() {
        px = panelX(width);
        py = panelY(height);
        cards.clear();
        if (data.hasCompany()) agencyTabs(px, py, data.clerk(), data.townHall(), 0).forEach(this::addRenderableWidget);
        else if (data.townHall()) {
            // Without a company there are no suppliers yet; only the way back to the town hall.
            List<Tab> tabs = agencyTabs(px, py, data.clerk(), true, 0);
            tabs.get(0).setX(tabs.get(2).getX());
            addRenderableWidget(tabs.get(0));
            addRenderableWidget(tabs.get(3));
        }
        int y = py + 50;
        for (AgencyPayload.Sector s : data.sectors()) {
            SectorCard card = new SectorCard(px + 186, y, s);
            card.active = data.hasCompany() ? s.licence() == AgencyPayload.Licence.NONE : true;
            cards.add(addRenderableWidget(card));
            y += data.hasCompany() ? 17 : 28;
        }
        if (data.hasCompany()) {
            goldButton = addRenderableWidget(new OfficeButton(px + 186, py + 162, 102, 21, Wood.GOLD,
                    Component.translatable("busybusiness.agency.add").append(" (" + data.newSectorFee() / Money.SCALE + ")"), () -> {
                        if (sector != null) PacketDistributor.sendToServer(new AgencyActionPayload(
                                AgencyActionPayload.Action.ADD_SECTOR, data.clerk(), "", sector));
                    }));
        } else {
            name = new EditBox(font, px + 31, py + 85, 126, 12, Component.translatable("busybusiness.agency.name"));
            name.setMaxLength(data.nameMax());
            name.setBordered(false);
            name.setTextColor(INK);
            name.setHint(Component.translatable("busybusiness.agency.name_hint").withColor(FAINT));
            name.setResponder(s -> refresh());
            addRenderableWidget(name);
            setInitialFocus(name);
            goldButton = addRenderableWidget(new OfficeButton(px + 186, py + 162, 102, 21, Wood.GOLD,
                    Component.translatable("busybusiness.agency.register"), () -> {
                        if (sector != null) PacketDistributor.sendToServer(new AgencyActionPayload(
                                AgencyActionPayload.Action.REGISTER, data.clerk(), name.getValue().trim(), sector));
                    }));
        }
        refresh();
    }

    private void refresh() {
        if (goldButton == null) return;
        if (sector != null) goldButton.item(sectorItem(sector));
        goldButton.active = sector != null
                && (data.hasCompany() || (name != null && name.getValue().trim().length() >= data.nameMin()));
        for (SectorCard c : cards) c.chosen = c.sector.sector().equals(sector);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.clerk(), px + 238, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_agency"), px, py, PANEL_W, PANEL_H);
        banner(g, font, Component.translatable(data.townHall() ? "busybusiness.agency.banner_town_hall"
                : "busybusiness.agency.banner"), px + 130, py - 6, 200);
        clipboard(g, px + 12, py + 18, 164, 168);
        if (data.hasCompany()) drawChecklist(g);
        else drawForm(g);
        g.drawString(font, fit(font, Component.translatable(data.hasCompany() ? "busybusiness.agency.licences_title"
                : "busybusiness.agency.sector_title"), 100), px + 187, py + 38, ON_CLOTH, true);
        // Without a company the form already shows the grant.
        if (data.hasCompany()) g.drawString(font, fit(font, data.grantLine(), 102), px + 186, py + 136, ON_CLOTH, true);
        message(g, font, data.message(), px + 186, py + 151, 102);
    }

    private void drawChecklist(GuiGraphics g) {
        int x = px + 26, right = px + 162;
        text(g, font, Component.translatable("busybusiness.agency.checklist_title"), x, py + 34, INK, 100);
        long required = data.steps().stream().filter(s -> !s.optional()).count();
        long done = data.steps().stream().filter(s -> !s.optional() && s.done()).count();
        textRight(g, font, done + "/" + required, right, py + 34, MONEY_IN);
        int y = py + 50;
        boolean firstPending = true;
        for (AgencyPayload.Step s : data.steps()) {
            g.blitSprite(icon(s.done() ? "checkbox_done" : s.optional() ? "checkbox_optional" : "checkbox_empty"),
                    x, y, 10, 10);
            stepIcon(g, s.key(), x + 12, y - 1);
            String t = fit(font, Component.translatable("busybusiness.checklist." + s.key()), right - x - 28);
            int tx = x + 27;
            g.drawString(font, t, tx, y + 1, s.done() ? FAINT : INK, false);
            if (s.done()) {
                g.hLine(tx, tx + font.width(t) - 1, y + 4, 0xFF000000 | FAINT);
            } else if (firstPending && !s.optional()) {
                g.hLine(tx, right, y + 11, 0xFFE0A020);
                firstPending = false;
            }
            g.hLine(x, right, y + 13, 0xFF000000 | RULE);
            y += STEP_H;
        }
    }

    private void stepIcon(GuiGraphics g, String key, int x, int y) {
        if (key.equals("registered")) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.blit(LICENCE_ICON, 0, 0, 0, 0, 16, 16, 16, 16);
            g.pose().popPose();
            return;
        }
        smallItem(g, switch (key) {
            case "bank_account" -> new ItemStack(ModContent.BANKBOOK.get());
            case "premises" -> new ItemStack(ModContent.BOUNDARY_STONE.get());
            case "shop_placed" -> new ItemStack(ModContent.COUNTER.get());
            case "prices" -> new ItemStack(ModContent.PRICE_BOARD.get());
            case "goods" -> new ItemStack(ModContent.STOREROOM.get());
            case "staff" -> new ItemStack(Items.NAME_TAG);
            default -> new ItemStack(Items.PAPER);
        }, x, y);
    }

    private void drawForm(GuiGraphics g) {
        int x = px + 26, w = 136;
        text(g, font, Component.translatable("busybusiness.agency.form_title"), x, py + 34, INK, w);
        text(g, font, data.grantLine(), x, py + 47, MONEY_IN, w);
        text(g, font, Component.translatable("busybusiness.agency.name"), x, py + 70, LABEL, w);
        g.fill(x + 1, py + 81, x + w + 1, py + 99, 0xFFC9B9A0);
        g.fill(x + 2, py + 82, x + w, py + 98, 0xFFFBF6EA);
        text(g, font, Component.translatable("busybusiness.agency.sector_label"), x, py + 108, LABEL, w);
        text(g, font, sector == null ? Component.translatable("busybusiness.agency.choose_sector")
                : Component.translatable("busybusiness.sector." + sector), x, py + 120, sector == null ? FAINT : INK, w);
        if (data.townHall()) {
            text(g, font, Component.translatable("busybusiness.agency.town_hall_short"), x, py + 160, FAINT, w);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> tip = new ArrayList<>();
        if (data.hasCompany() && in(mouseX, mouseY, px + 26, py + 48, 140, STEP_H * data.steps().size())) {
            int i = (mouseY - (py + 48)) / STEP_H;
            if (i >= 0 && i < data.steps().size()) {
                // The step's whole name (the row may cut it), then how to do it if it is still to do.
                tip.add(Component.translatable("busybusiness.checklist." + data.steps().get(i).key()));
                if (!data.steps().get(i).done()) {
                    tip.add(Component.translatable("busybusiness.checklist.how." + data.steps().get(i).key())
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            }
        } else if (!data.hasCompany() && in(mouseX, mouseY, px + 20, py + 30, 148, 150) && !name.isMouseOver(mouseX, mouseY)) {
            tip.addAll(data.hints());
        } else if (in(mouseX, mouseY, px + 186, py + 134, 102, 12)) {
            tip.addAll(data.hints());
        } else if (in(mouseX, mouseY, px + 186, py + 148, 102, 12) && font.width(data.message()) > 102) {
            tip.add(data.message());
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** A licence card: paper with the sector's item, its name and the licence's state. Click to choose it. */
    private final class SectorCard extends AbstractButton {
        final AgencyPayload.Sector sector;
        boolean chosen;

        SectorCard(int x, int y, AgencyPayload.Sector sector) {
            super(x, y, 102, data.hasCompany() ? 17 : 25, Component.translatable("busybusiness.sector." + sector.sector()));
            this.sector = sector;
            if (data.hasCompany()) setTooltip(net.minecraft.client.gui.components.Tooltip.create(getMessage().copy().append(": ").append(state())));
        }

        private Component state() {
            return switch (sector.licence()) {
                case ACTIVE -> Component.translatable("busybusiness.agency.licence_active");
                case SUSPENDED -> Component.translatable("busybusiness.agency.licence_suspended");
                default -> Component.literal("+ " + Money.format(data.newSectorFee()));
            };
        }

        @Override
        public void onPress() {
            AgencyScreen.this.sector = sector.sector();
            refresh();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            if (data.hasCompany()) {
                renderRow(g, x, y);
                return;
            }
            g.blitSprite(sprite("paper"), x, y, 102, 25);
            if (chosen || (active && isHovered())) {
                int c = chosen ? 0xFFE0A020 : 0x80E0A020;
                g.hLine(x, x + 99, y, c);
                g.hLine(x, x + 99, y + 22, c);
                g.vLine(x, y, y + 22, c);
                g.vLine(x + 99, y, y + 22, c);
            }
            g.renderItem(sectorItem(sector.sector()), x + 4, y + 3);
            var font = Minecraft.getInstance().font;
            text(g, font, getMessage(), x + 23, y + 3, INK, 64);
            Component state;
            int color;
            switch (sector.licence()) {
                case ACTIVE -> {
                    state = Component.translatable("busybusiness.agency.licence_active");
                    color = MONEY_IN;
                    g.blitSprite(icon("seal"), x + 86, y + 7, 9, 9);
                }
                case SUSPENDED -> {
                    state = Component.translatable("busybusiness.agency.licence_suspended");
                    color = MONEY_OUT;
                }
                default -> {
                    state = data.hasCompany() ? Component.literal("+ " + Money.format(data.newSectorFee()))
                            : Component.translatable("busybusiness.agency.licence_included");
                    color = data.hasCompany() ? FAINT : MONEY_IN;
                }
            }
            text(g, font, state, x + 23, y + 13, color, 62);
        }

        /** With a company there is one more, and the grant below: a line each. In red, the one suspended; the rest is said on hovering. */
        private void renderRow(GuiGraphics g, int x, int y) {
            var font = Minecraft.getInstance().font;
            g.blitSprite(sprite("paper"), x, y, 102, 18);
            if (chosen || (active && isHovered())) g.renderOutline(x, y, 100, 16, chosen ? 0xFFE0A020 : 0x80E0A020);
            g.renderItem(sectorItem(sector.sector()), x + 2, y);
            text(g, font, getMessage(), x + 21, y + 4, sector.licence() == AgencyPayload.Licence.SUSPENDED ? MONEY_OUT : INK,
                    sector.licence() == AgencyPayload.Licence.NONE ? 76 : 64);
            if (sector.licence() == AgencyPayload.Licence.ACTIVE) g.blitSprite(icon("seal"), x + 87, y + 3, 9, 9);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
