package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.MagnifierActionPayload;
import io.github.marcbalastegui.busybusiness.network.OverviewPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The village at a glance, with the magnifier (docs/gui/Lupa_resumen_GUI.png): its map on the left, where a click on
 * a villager's home follows them, and on the right its money, the lonja and what it has too much or too little of.
 */
public final class OverviewScreen extends Screen {
    private static final int ROWS = 5;
    private static final int ROW = 11;
    /** Goods shown on each side of the last paper, in rows of three. */
    private static final int SHOWN = 6;

    private final OverviewPayload data;
    private int px;
    private int py;
    private int first;
    private VillageMap map;

    OverviewScreen(OverviewPayload data) {
        super(Component.translatable("busybusiness.magnifier.overview"));
        this.data = data;
    }

    @Override
    protected void init() {
        px = panelX(width);
        // No villager peeks over this one: it only needs room for the banner and the line of help.
        py = Math.max(8, (height - PANEL_H) / 2);
        boolean diary = !data.diary().getString().isEmpty();
        map = new VillageMap(px + 16, py + 18, 130, diary ? 144 : 160, data.bellX(), data.bellZ(), data.centreRadius(),
                data.quarterRadius());
        if (diary) {
            addRenderableWidget(new OfficeButton(px + 16, py + 164, 130, 14, Wood.OAK,
                    Component.translatable("busybusiness.magnifier.open_diary", data.diary()),
                    () -> PacketDistributor.sendToServer(MagnifierActionPayload.of(MagnifierActionPayload.Action.DIARY))));
        }
    }

    // ---------------------------------------------------------------- the map

    /** A villager's home on the map: a little house of 7×7 around their bed. */
    private int[] house(OverviewPayload.Home h) {
        int x = map.sx(h.x() + 0.5), y = map.sz(h.z() + 0.5);
        return new int[]{x - 3, y - 3, x + 4, y + 4};
    }

    private boolean onMap(double mx, double my) {
        return in((int) mx, (int) my, map.x(), map.y(), map.w(), map.h());
    }

    /** The home under the mouse: where several beds are together, the nearest. */
    private Optional<OverviewPayload.Home> homeAt(double mx, double my) {
        if (!onMap(mx, my)) return Optional.empty();
        return data.homes().stream().filter(h -> VillageMap.inRect(mx, my, house(h)))
                .min(Comparator.comparingDouble(h -> Mth.lengthSquared(map.sx(h.x() + 0.5) - mx, map.sz(h.z() + 0.5) - my)));
    }

    private void drawMap(GuiGraphics g, int mouseX, int mouseY) {
        paper(g, px + 12, py + 14, 140, 170, false);
        g.enableScissor(map.x(), map.y(), map.x() + map.w(), map.y() + map.h());
        map.ground(g);
        for (OverviewPayload.Land l : data.land()) {
            map.held(g, map.onMap(l.x1(), l.z1(), l.x2(), l.z2()), l.mine() ? VillageMap.MINE_EDGE : VillageMap.HELD_EDGE);
        }
        map.bell(g);
        OverviewPayload.Home lit = homeAt(mouseX, mouseY).orElse(null);
        for (OverviewPayload.Home h : data.homes()) if (h != lit) house(g, h, false);
        if (lit != null) house(g, lit, true);
        g.disableScissor();
    }

    private void house(GuiGraphics g, OverviewPayload.Home h, boolean lit) {
        int[] r = house(h);
        int x = r[0], y = r[1], edge = lit ? 0xFFFFFFFF : VillageMap.HELD_EDGE;
        // The roof, one row wider each time, and the walls with their door.
        for (int i = 0; i < 4; i++) {
            g.fill(x + 3 - i, y + i, x + 4 + i, y + i + 1, edge);
            if (i > 0) g.fill(x + 4 - i, y + i, x + 3 + i, y + i + 1, h.followed() ? 0xFFE0A020 : 0xFFB0503C);
        }
        g.fill(x + 1, y + 4, x + 6, y + 7, edge);
        g.fill(x + 2, y + 4, x + 5, y + 6, 0xFFF0E0B8);
        g.fill(x + 3, y + 5, x + 4, y + 7, VillageMap.HELD_EDGE);
    }

    // ---------------------------------------------------------------- the figures

    private void money(GuiGraphics g, int y, ItemStack icon, String key, long cents) {
        int x = px + 162, right = px + 274;
        smallItem(g, icon, x, y - 2);
        smallItem(g, new ItemStack(Items.EMERALD), right + 1, y - 2);
        String amount = Money.format(cents);
        textRight(g, font, amount, right, y, INK);
        text(g, font, Component.translatable("busybusiness.magnifier." + key), x + 15, y, LABEL,
                right - font.width(amount) - x - 19);
    }

    private void drawLonja(GuiGraphics g) {
        int x = px + 162, right = px + 284;
        paper(g, px + 157, py + 52, 136, 74, false);
        g.drawString(font, Component.translatable("busybusiness.magnifier.lonja"), x, py + 57, INK, false);
        textRight(g, font, first + 1 + "-" + Math.min(first + ROWS, data.prices().size()) + "/" + data.prices().size(),
                right, py + 57, FAINT);
        for (int i = 0; i < ROWS && first + i < data.prices().size(); i++) {
            OverviewPayload.Price p = data.prices().get(first + i);
            int y = py + 68 + ROW * i;
            smallItem(g, goodItem(p.good()), x, y - 2);
            String price = Money.format(p.cents());
            textRight(g, font, price, right - 10, y, INK);
            dotted(g, x + 16, y + 6, right - 14 - font.width(price) - x - 16, 0xFFC9B070);
            trend(g, right - 6, y + 1, p.trend());
        }
    }

    /** Green up, red down, or a line: 7 px wide. */
    private static void trend(GuiGraphics g, int x, int y, int trend) {
        if (trend == 0) {
            g.fill(x + 1, y + 2, x + 6, y + 3, 0xFF8A7A5A);
            return;
        }
        for (int i = 0; i < 4; i++) {
            int row = trend > 0 ? y + i : y + 3 - i;
            g.fill(x + 3 - i, row, x + 4 + i, row + 1, trend > 0 ? 0xFF1D6B2D : 0xFFB0302A);
        }
    }

    private int amountX(boolean spare, int i) { return (spare ? px + 161 : px + 229) + 20 * (i % 3); }

    private int amountY(int i) { return py + 146 + 17 * (i / 3); }

    private void drawAmounts(GuiGraphics g, List<OverviewPayload.Amount> amounts, boolean spare) {
        for (int i = 0; i < Math.min(SHOWN, amounts.size()); i++) {
            ItemStack item = goodItem(amounts.get(i).good());
            int x = amountX(spare, i), y = amountY(i);
            g.renderItem(item, x, y);
            g.renderItemDecorations(font, item, x, y, amounts.get(i).units() > 999 ? "999" : "" + amounts.get(i).units());
        }
        if (amounts.isEmpty()) {
            g.drawString(font, Component.translatable("busybusiness.magnifier.nothing"), amountX(spare, 0), py + 148, FAINT, false);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(sprite("panel_magnifier"), px, py, PANEL_W, PANEL_H);
        banner(g, font, title, px + PANEL_W / 2, py - 6, 200);
        drawMap(g, mouseX, mouseY);
        paper(g, px + 157, py + 14, 136, 36, false);
        money(g, py + 20, new ItemStack(Items.GOLD_INGOT), "treasury", data.treasury());
        money(g, py + 34, new ItemStack(Items.BUNDLE), "average", data.average());
        drawLonja(g);
        paper(g, px + 157, py + 128, 136, 56, false);
        g.drawString(font, Component.translatable("busybusiness.magnifier.spare"), px + 162, py + 134, MONEY_IN, false);
        g.drawString(font, Component.translatable("busybusiness.magnifier.lacks"), px + 230, py + 134, MONEY_OUT, false);
        g.vLine(px + 225, py + 132, py + 178, 0xFFD9C48A);
        drawAmounts(g, data.spare(), true);
        drawAmounts(g, data.lacks(), false);
        // Under the board: what the village thinks of the player, and the line of help.
        int below = py + PANEL_H + 3;
        if (!data.standing().getString().isEmpty() && below + 9 <= height) {
            g.drawCenteredString(font, data.standing(), width / 2, below, 0xFFFFE8A0);
            below += 12;
        }
        if (below + 9 <= height) {
            g.drawCenteredString(font, Component.translatable("busybusiness.magnifier.overview_help",
                    MagnifierKey.KEY.getTranslatedKeyMessage()), width / 2, below, 0xF0F4E0);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        // The magnifier lies on the corner of the board.
        g.pose().pushPose();
        g.pose().translate(px + PANEL_W - 30, py - 14, 100);
        g.renderItem(new ItemStack(ModContent.MAGNIFIER.get()), 0, 0);
        g.pose().popPose();
        List<Component> tip = tip(mouseX, mouseY);
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    private List<Component> tip(int mouseX, int mouseY) {
        Optional<OverviewPayload.Home> home = homeAt(mouseX, mouseY);
        if (home.isPresent()) {
            List<Component> tip = new ArrayList<>();
            tip.add(home.get().name());
            tip.add(Component.translatable("busybusiness.magnifier.tip." + (home.get().followed() ? "followed" : "follow")));
            // Following somebody else drops the day that is being written.
            if (!home.get().followed() && data.following()) {
                tip.add(Component.translatable("busybusiness.magnifier.tip.drops", data.diary()));
            }
            return tip;
        }
        if (onMap(mouseX, mouseY)) {
            return data.land().stream().filter(l -> VillageMap.inRect(mouseX, mouseY,
                    map.onMap(l.x1(), l.z1(), l.x2(), l.z2()))).findFirst().map(l -> List.of(l.holder())).orElse(List.of());
        }
        if (in(mouseX, mouseY, px + 157, py + 32, 136, 16)) {
            return List.of(Component.translatable("busybusiness.magnifier.tip.average", data.villagers()));
        }
        if (in(mouseX, mouseY, px + 157, py + 67, 136, ROW * ROWS)) {
            int i = first + (mouseY - py - 67) / ROW;
            if (i < data.prices().size()) return List.of(goodItem(data.prices().get(i).good()).getHoverName());
        }
        for (boolean spare : new boolean[]{true, false}) {
            List<OverviewPayload.Amount> amounts = spare ? data.spare() : data.lacks();
            for (int i = 0; i < Math.min(SHOWN, amounts.size()); i++) {
                if (in(mouseX, mouseY, amountX(spare, i), amountY(i), 18, 17)) {
                    return List.of(goodItem(amounts.get(i).good()).getHoverName(), amounts.get(i).tip());
                }
            }
        }
        return List.of();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Optional<OverviewPayload.Home> home = homeAt(mouseX, mouseY);
        if (button == 0 && home.isPresent()) {
            PacketDistributor.sendToServer(new MagnifierActionPayload(MagnifierActionPayload.Action.FOLLOW, home.get().villager()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        first = Mth.clamp(first - (int) Math.signum(dy), 0, Math.max(0, data.prices().size() - ROWS));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (MagnifierKey.KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
