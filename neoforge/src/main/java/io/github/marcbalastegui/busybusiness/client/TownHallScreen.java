package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.TownHallActionPayload;
import io.github.marcbalastegui.busybusiness.network.TownHallActionPayload.Action;
import io.github.marcbalastegui.busybusiness.network.TownHallPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The town hall (docs/GUI_OFICINAS.md): the mayor's desk with the village's map on the left, drawn from the data
 * (zones are circles around the bell, as the town hall counts them), and a deed on the right: the land between
 * the player's boundary stones, a stall at one of their counters, or their plots.
 */
public final class TownHallScreen extends Screen {
    enum Section { STALLS, LAND, MINE }

    static Section lastSection = Section.LAND;

    // The map's colours (watercolour zones, land held, the player's stones).
    private static final int CENTRE = 0xFFE9CF96;
    private static final int QUARTER = 0xFFD6DCA0;
    private static final int OUTSKIRTS = 0xFFB9C98C;
    private static final int CENTRE_EDGE = 0xFFA08048;
    private static final int QUARTER_EDGE = 0xFF7A8A50;
    private static final int HELD = 0xFFC9A87A;
    private static final int HELD_EDGE = 0xFF5A4630;
    private static final int MINE_EDGE = 0xFF1D6B2D;
    private static final int STONES = 0xFFC0503C;
    private static final int STONES_EDGE = 0xFFA8301F;

    private final TownHallPayload data;
    private Section section;
    private int deed;
    private int counter;
    private int plot;
    private int px;
    private int py;
    // The map's area on screen and its scale.
    private int mapX;
    private int mapY;
    private int mapW;
    private int mapH;
    private double k;

    TownHallScreen(TownHallPayload data) {
        super(data.title());
        this.data = data;
        section = lastSection;
    }

    private List<TownHallPayload.Land> myPlots() {
        return data.land().stream().filter(l -> l.mine() && !l.stall()).toList();
    }

    private List<TownHallPayload.Land> myStalls() {
        return data.land().stream().filter(l -> l.mine() && l.stall()).toList();
    }

    @Override
    protected void init() {
        clearWidgets();
        px = panelX(width);
        py = panelY(height);
        mapX = px + 18;
        mapY = py + 54;
        mapW = 138;
        mapH = 106;
        k = Math.min(mapW, mapH) / 2.0 / (data.quarterRadius() + 6);
        deed = Math.min(deed, Math.max(0, data.deeds().size() - 1));
        counter = Math.min(counter, Math.max(0, data.counters().size() - 1));
        plot = Math.min(plot, Math.max(0, myPlots().size() - 1));
        Section[] sections = Section.values();
        ItemStack[] icons = {new ItemStack(ModContent.COUNTER.get()), new ItemStack(ModContent.BOUNDARY_STONE.get()),
                new ItemStack(ModContent.SUPPLY_CONTRACT.get())};
        for (int i = 0; i < sections.length; i++) {
            Section s = sections[i];
            Tab tab = new Tab(px + 18 + 24 * i, py + 18, "tab_cloth_b", icons[i], Component.translatable(
                    "busybusiness.town_hall.tab." + s.name().toLowerCase(java.util.Locale.ROOT)), () -> {
                section = s;
                lastSection = s;
                init();
            });
            tab.selected = s == section;
            addRenderableWidget(tab);
        }
        if (data.agency()) {
            addRenderableWidget(new Tab(px + 18 + 24 * 3, py + 18, "tab_leather_r",
                    new ItemStack(ModContent.AGENCY_DESK.get()), Component.translatable("busybusiness.agency.banner"),
                    () -> send(Action.AGENCY, "")));
        }
        int dx = px + 178;
        OfficeButton gold;
        switch (section) {
            case LAND -> {
                if (data.deeds().size() > 1) {
                    addRenderableWidget(new OfficeButton(dx + 74, py + 22, 30, 12, Wood.DARK_OAK,
                            Component.literal((deed + 1) + "/" + data.deeds().size()), () -> {
                                deed = (deed + 1) % data.deeds().size();
                                init();
                            }));
                }
                TownHallPayload.Deed d = data.deeds().isEmpty() ? null : data.deeds().get(deed);
                gold = gold(d == null ? Component.translatable("busybusiness.town_hall.buy_short", "")
                                : Component.translatable("busybusiness.town_hall.buy_short", Money.format(d.price())),
                        () -> {
                            if (d != null) send(Action.BUY, d.x1() + "," + d.z1() + "," + d.x2() + "," + d.z2());
                        });
                gold.item(new ItemStack(ModContent.BOUNDARY_STONE.get()));
                gold.active = d != null && d.why().getString().isEmpty() && data.hasCompany();
            }
            case STALLS -> {
                if (data.counters().size() > 1) {
                    addRenderableWidget(new OfficeButton(dx + 74, py + 22, 30, 12, Wood.DARK_OAK,
                            Component.literal((counter + 1) + "/" + data.counters().size()), () -> {
                                counter = (counter + 1) % data.counters().size();
                                init();
                            }));
                }
                myStalls().stream().filter(l -> l.leaving() < 0).findFirst().ifPresent(l ->
                        addRenderableWidget(new OfficeButton(dx, py + 128, 104, 14, Wood.DARK_OAK,
                                Component.translatable("busybusiness.town_hall.leave_short"),
                                () -> send(Action.LEAVE_STALL, l.id()))));
                TownHallPayload.Counter c = data.counters().isEmpty() ? null : data.counters().get(counter);
                gold = gold(Component.translatable("busybusiness.town_hall.rent_short"),
                        () -> {
                            if (c != null) send(Action.RENT_STALL, Long.toString(c.pos()));
                        });
                gold.item(new ItemStack(ModContent.COUNTER.get()));
                gold.active = c != null && data.freeStalls() > 0;
            }
            case MINE -> {
                List<TownHallPayload.Land> mine = myPlots();
                for (int i = 0; i < Math.min(5, mine.size()); i++) {
                    int index = i;
                    OfficeButton row = addRenderableWidget(new OfficeButton(dx, py + 38 + 15 * i, 104, 14, Wood.DARK_OAK,
                            Component.translatable("busybusiness.town_hall.plot_row", size(mine.get(i)),
                                    zone(mine.get(i).zone())), () -> {
                                plot = index;
                                init();
                            }));
                    row.selected = i == plot;
                    row.centred = false;
                    if (mine.get(i).pledged()) row.icon("seal");
                }
                if (!mine.isEmpty() && !mine.get(plot).pledged()) {
                    TownHallPayload.Land l = mine.get(plot);
                    addRenderableWidget(new OfficeButton(dx, py + 128, 104, 14, Wood.DARK_OAK,
                            Component.translatable("busybusiness.town_hall.sell_short", Money.format(l.sellPrice())),
                            () -> send(Action.SELL, l.id())));
                }
            }
        }
    }

    private OfficeButton gold(Component label, Runnable action) {
        return addRenderableWidget(new OfficeButton(px + 172, py + 162, 117, 21, Wood.GOLD, label, action));
    }

    private void send(Action action, String arg) {
        PacketDistributor.sendToServer(new TownHallActionPayload(action, data.mayor(), arg));
    }

    private static Component zone(String key) {
        return Component.translatable("busybusiness.zone_name." + key);
    }

    private static String size(TownHallPayload.Land l) {
        return (l.x2() - l.x1() + 1) + "×" + (l.z2() - l.z1() + 1);
    }

    // ---------------------------------------------------------------- the map

    private int sx(double x) { return (int) Math.round(mapX + mapW / 2.0 + (x - data.bellX()) * k); }

    private int sz(double z) { return (int) Math.round(mapY + mapH / 2.0 + (z - data.bellZ()) * k); }

    /** A rectangle of blocks [x1..x2]×[z1..z2] on the map (at least 2 px). */
    private int[] onMap(int x1, int z1, int x2, int z2) {
        int a = sx(x1), b = sz(z1), c = Math.max(a + 2, sx(x2 + 1)), d = Math.max(b + 2, sz(z2 + 1));
        return new int[]{a, b, c, d};
    }

    private void drawMap(GuiGraphics g) {
        paper(g, px + 12, py + 36, 150, 146, false);
        text(g, font, Component.translatable("busybusiness.town_hall.map_title"), px + 20, py + 43, INK, 130);
        g.enableScissor(mapX, mapY, mapX + mapW, mapY + mapH);
        g.fill(mapX, mapY, mapX + mapW, mapY + mapH, OUTSKIRTS);
        disc(g, data.quarterRadius(), QUARTER);
        disc(g, data.centreRadius(), CENTRE);
        ring(g, data.quarterRadius(), QUARTER_EDGE);
        ring(g, data.centreRadius(), CENTRE_EDGE);
        int cx = sx(data.bellX() + 0.5), cz = sz(data.bellZ() + 0.5);
        g.hLine(sx(data.bellX() - data.quarterRadius()), sx(data.bellX() + data.quarterRadius()), cz, 0x66A08048);
        g.vLine(cx, sz(data.bellZ() - data.quarterRadius()), sz(data.bellZ() + data.quarterRadius()), 0x66A08048);
        for (TownHallPayload.Point p : data.points()) {
            int x = sx(p.x()), z = sz(p.z());
            g.fill(x, z, x + 2, z + 2, 0xFF7A6A4A);
        }
        TownHallPayload.Land chosenPlot = section == Section.MINE && !myPlots().isEmpty() ? myPlots().get(plot) : null;
        for (TownHallPayload.Land l : data.land()) {
            int[] r = onMap(l.x1(), l.z1(), l.x2(), l.z2());
            g.fill(r[0], r[1], r[2], r[3], HELD);
            diagonal(g, r, HELD_EDGE);
            frame(g, r, l == chosenPlot ? 0xFFE0A020 : l.mine() ? MINE_EDGE : HELD_EDGE);
        }
        if (section == Section.LAND) {
            for (int i = 0; i < data.deeds().size(); i++) {
                TownHallPayload.Deed d = data.deeds().get(i);
                int[] r = onMap(d.x1(), d.z1(), d.x2(), d.z2());
                if (i == deed) hatch(g, r, STONES);
                dashed(g, r, STONES_EDGE);
                if (i == deed) {
                    for (int[] c : new int[][]{{r[0], r[1]}, {r[2], r[1]}, {r[0], r[3]}, {r[2], r[3]}}) {
                        g.blitSprite(icon("marker"), c[0] - 2, c[1] - 2, 5, 5);
                    }
                }
            }
        } else if (section == Section.STALLS) {
            for (int i = 0; i < data.counters().size(); i++) {
                TownHallPayload.Counter c = data.counters().get(i);
                int[] r = onMap(c.x() - 1, c.z() - 1, c.x() + 1, c.z() + 1);
                if (i == counter) hatch(g, r, STONES);
                dashed(g, r, STONES_EDGE);
            }
        }
        g.blitSprite(icon("bell"), cx - 3, cz - 3, 7, 7);
        g.disableScissor();
        // The legend: price per block of each zone.
        int[] colours = {CENTRE, QUARTER, OUTSKIRTS};
        int lx = px + 20;
        for (int i = 0; i < 3 && i < data.zonePrices().size(); i++) {
            g.fill(lx, py + 166, lx + 7, py + 173, 0xFF5A4630);
            g.fill(lx + 1, py + 167, lx + 6, py + 172, colours[i]);
            String price = Money.format(data.zonePrices().get(i));
            g.drawString(font, price, lx + 9, py + 166, INK, false);
            lx += 46;
        }
    }

    /** A filled circle of {@code radius} blocks around the bell, row by row. */
    private void disc(GuiGraphics g, int radius, int colour) {
        double cx = sx(data.bellX() + 0.5), cz = sz(data.bellZ() + 0.5), r = radius * k;
        for (int y = (int) Math.floor(cz - r); y <= (int) Math.ceil(cz + r); y++) {
            double dy = y + 0.5 - cz;
            if (Math.abs(dy) > r) continue;
            double half = Math.sqrt(r * r - dy * dy);
            g.fill((int) Math.round(cx - half), y, (int) Math.round(cx + half), y + 1, colour);
        }
    }

    /** The dotted edge of a zone. */
    private void ring(GuiGraphics g, int radius, int colour) {
        double cx = sx(data.bellX() + 0.5), cz = sz(data.bellZ() + 0.5), r = radius * k;
        int steps = (int) Math.max(24, Math.round(2 * Math.PI * r));
        for (int i = 0; i < steps; i += 2) {
            double t = 2 * Math.PI * i / steps;
            int x = (int) Math.floor(cx + Math.cos(t) * r), y = (int) Math.floor(cz + Math.sin(t) * r);
            g.fill(x, y, x + 1, y + 1, colour);
        }
    }

    private static void frame(GuiGraphics g, int[] r, int colour) {
        g.hLine(r[0], r[2] - 1, r[1], colour);
        g.hLine(r[0], r[2] - 1, r[3] - 1, colour);
        g.vLine(r[0], r[1], r[3] - 1, colour);
        g.vLine(r[2] - 1, r[1], r[3] - 1, colour);
    }

    private static void dashed(GuiGraphics g, int[] r, int colour) {
        for (int x = r[0]; x < r[2]; x++) {
            if ((x - r[0]) % 3 == 2) continue;
            g.fill(x, r[1], x + 1, r[1] + 1, colour);
            g.fill(x, r[3] - 1, x + 1, r[3], colour);
        }
        for (int y = r[1]; y < r[3]; y++) {
            if ((y - r[1]) % 3 == 2) continue;
            g.fill(r[0], y, r[0] + 1, y + 1, colour);
            g.fill(r[2] - 1, y, r[2], y + 1, colour);
        }
    }

    /** Diagonal stripes every 2 px: the land the player is about to take. */
    private static void hatch(GuiGraphics g, int[] r, int colour) {
        for (int y = r[1]; y < r[3]; y++) {
            for (int x = r[0]; x < r[2]; x++) {
                if (((x + y) & 1) == 0) g.fill(x, y, x + 1, y + 1, colour);
            }
        }
    }

    private static void diagonal(GuiGraphics g, int[] r, int colour) {
        int w = r[2] - r[0], h = r[3] - r[1];
        int n = Math.max(w, h);
        for (int i = 0; i < n; i++) {
            int x = r[0] + i * w / n, y = r[1] + i * h / n;
            g.fill(x, y, x + 1, y + 1, colour);
        }
    }

    // ---------------------------------------------------------------- the deed

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.mayor(), px + 18, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_town_hall"), px, py, PANEL_W, PANEL_H);
        banner(g, font, Component.translatable("busybusiness.town_hall.banner"), px + 170, py - 6, 220);
        drawMap(g);
        paper(g, px + 172, py + 18, 116, 128, true);
        int dx = px + 178, w = 104;
        switch (section) {
            case LAND -> drawDeed(g, dx, w);
            case STALLS -> drawStall(g, dx, w);
            case MINE -> drawMine(g, dx, w);
        }
        message(g, font, data.message(), px + 172, py + 151, 117);
    }

    private void title(GuiGraphics g, Component text, int dx, int w) {
        String s = fit(font, text, w - (section != Section.MINE && hasCycle() ? 32 : 0));
        g.drawString(font, s, dx, py + 24, INK, false);
        g.hLine(dx, dx + w, py + 35, 0xFF000000 | 0x8A7448);
    }

    private boolean hasCycle() {
        return section == Section.LAND ? data.deeds().size() > 1 : data.counters().size() > 1;
    }

    /** A line of the deed: label, dot leaders, value on the right. */
    private void row(GuiGraphics g, Component label, String value, int dx, int w, int y, int valueColour) {
        String l = fit(font, label, w - font.width(value) - 6);
        g.drawString(font, l, dx, y, LABEL, false);
        int vx = dx + w - font.width(value);
        for (int x = dx + font.width(l) + 2; x < vx - 2; x += 2) g.fill(x, y + 7, x + 1, y + 8, 0xFFA89878);
        g.drawString(font, value, vx, y, valueColour, false);
    }

    private void wrapped(GuiGraphics g, Component text, int dx, int w, int y, int colour, int maxLines) {
        List<FormattedCharSequence> lines = font.split(text, w);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            g.drawString(font, lines.get(i), dx, y + 10 * i, colour, false);
        }
    }

    private void drawDeed(GuiGraphics g, int dx, int w) {
        title(g, Component.translatable("busybusiness.town_hall.deed_title"), dx, w);
        if (!data.hasCompany()) {
            wrapped(g, Component.translatable("busybusiness.town_hall.short.no_company"), dx, w, py + 40, INK, 6);
            return;
        }
        if (data.deeds().isEmpty()) {
            wrapped(g, Component.translatable("busybusiness.town_hall.short.no_stones"), dx, w, py + 40, INK, 8);
            return;
        }
        TownHallPayload.Deed d = data.deeds().get(deed);
        g.renderItem(new ItemStack(ModContent.BOUNDARY_STONE.get()), dx, py + 39);
        g.drawString(font, (d.x2() - d.x1() + 1) + " × " + (d.z2() - d.z1() + 1), dx + 20, py + 39, INK, false);
        text(g, font, zone(d.zone()), dx + 20, py + 48, LABEL, w - 20);
        int area = (d.x2() - d.x1() + 1) * (d.z2() - d.z1() + 1);
        row(g, Component.translatable("busybusiness.town_hall.deed.blocks"), Integer.toString(area), dx, w, py + 62, INK);
        row(g, Component.translatable("busybusiness.town_hall.deed.price"), Money.format(d.price()), dx, w, py + 73, INK);
        row(g, Component.translatable("busybusiness.town_hall.deed.tax"), Money.format(d.tax()), dx, w, py + 84, INK);
        row(g, Component.translatable("busybusiness.town_hall.deed.commission"), Money.format(d.commission()), dx, w,
                py + 95, INK);
        if (!d.why().getString().isEmpty()) {
            wrapped(g, d.why(), dx, w, py + 110, OfficeUi.MONEY_OUT, 3);
            return;
        }
        if (d.readyDay() >= 0) {
            text(g, font, Component.translatable("busybusiness.town_hall.deed.ready", d.readyDay()), dx, py + 110, FAINT, w);
        }
        String sign = Component.translatable("busybusiness.town_hall.deed.sign").getString();
        g.drawString(font, sign, dx, py + 128, LABEL, false);
        g.hLine(dx + font.width(sign) + 2, dx + w, py + 135, 0xFF000000 | 0x8A7448);
    }

    private void drawStall(GuiGraphics g, int dx, int w) {
        title(g, Component.translatable("busybusiness.town_hall.stall_title"), dx, w);
        row(g, Component.translatable("busybusiness.town_hall.deed.free"), data.freeStalls() + "/" + data.stallCount(),
                dx, w, py + 40, data.freeStalls() > 0 ? INK : OfficeUi.MONEY_OUT);
        row(g, Component.translatable("busybusiness.town_hall.deed.rent"), Money.format(data.stallRent()), dx, w, py + 51, INK);
        if (!data.hasCompany()) {
            wrapped(g, Component.translatable("busybusiness.town_hall.short.no_company"), dx, w, py + 66, INK, 4);
        } else if (data.counters().isEmpty()) {
            wrapped(g, Component.translatable("busybusiness.town_hall.short.no_counter"), dx, w, py + 66, INK, 4);
        } else {
            TownHallPayload.Counter c = data.counters().get(counter);
            row(g, Component.translatable("busybusiness.town_hall.deed.counter"), c.x() + ", " + c.z(), dx, w, py + 62, INK);
            row(g, Component.translatable("busybusiness.town_hall.deed.zone"), zone(c.zone()).getString(), dx, w, py + 73, INK);
            row(g, Component.translatable("busybusiness.town_hall.deed.commission"), Money.format(c.commission()), dx, w,
                    py + 84, INK);
            if (c.readyDay() >= 0) {
                text(g, font, Component.translatable("busybusiness.town_hall.deed.ready", c.readyDay()), dx, py + 97, FAINT, w);
            }
        }
        myStalls().stream().filter(l -> l.leaving() >= 0).findFirst().ifPresent(l -> text(g, font,
                Component.translatable("busybusiness.town_hall.leaving_on", l.leaving()), dx, py + 117, FAINT, w));
    }

    private void drawMine(GuiGraphics g, int dx, int w) {
        List<TownHallPayload.Land> mine = myPlots();
        title(g, Component.translatable("busybusiness.town_hall.mine_title"), dx, w);
        if (mine.isEmpty()) {
            wrapped(g, Component.translatable("busybusiness.town_hall.short.no_plots"), dx, w, py + 40, INK, 6);
            return;
        }
        // The list is made of buttons (init); under it, the chosen plot's figures.
        TownHallPayload.Land l = mine.get(plot);
        int y = py + 38 + 15 * Math.min(5, mine.size()) + 2;
        if (y + 22 <= py + 126) {
            row(g, Component.translatable("busybusiness.town_hall.deed.tax"), Money.format(l.tax()), dx, w, y, INK);
            if (l.failedTax() > 0) {
                row(g, Component.translatable("busybusiness.town_hall.deed.unpaid"), Integer.toString(l.failedTax()), dx, w,
                        y + 11, OfficeUi.MONEY_OUT);
            } else if (l.pledged()) {
                text(g, font, Component.translatable("busybusiness.town_hall.deed.pledged"), dx, y + 11, FAINT, w);
            }
        }
    }

    // ---------------------------------------------------------------- mouse

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (!in((int) mouseX, (int) mouseY, mapX, mapY, mapW, mapH)) return false;
        if (section == Section.LAND) {
            for (int i = 0; i < data.deeds().size(); i++) {
                TownHallPayload.Deed d = data.deeds().get(i);
                if (inRect(mouseX, mouseY, onMap(d.x1(), d.z1(), d.x2(), d.z2()))) {
                    deed = i;
                    init();
                    return true;
                }
            }
        } else if (section == Section.STALLS) {
            for (int i = 0; i < data.counters().size(); i++) {
                TownHallPayload.Counter c = data.counters().get(i);
                if (inRect(mouseX, mouseY, onMap(c.x() - 1, c.z() - 1, c.x() + 1, c.z() + 1))) {
                    counter = i;
                    init();
                    return true;
                }
            }
        } else {
            List<TownHallPayload.Land> mine = myPlots();
            for (int i = 0; i < mine.size(); i++) {
                TownHallPayload.Land l = mine.get(i);
                if (inRect(mouseX, mouseY, onMap(l.x1(), l.z1(), l.x2(), l.z2()))) {
                    plot = i;
                    init();
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean inRect(double mx, double my, int[] r) {
        return mx >= r[0] - 1 && mx < r[2] + 1 && my >= r[1] - 1 && my < r[3] + 1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> tip = new ArrayList<>();
        if (in(mouseX, mouseY, mapX, mapY, mapW, mapH)) {
            for (TownHallPayload.Land l : data.land()) {
                if (inRect(mouseX, mouseY, onMap(l.x1(), l.z1(), l.x2(), l.z2()))) {
                    tip.add(l.holder());
                    tip.add(Component.translatable(l.stall() ? "busybusiness.town_hall.tip.stall"
                            : "busybusiness.town_hall.tip.plot", size(l), zone(l.zone())));
                    break;
                }
            }
        } else if (in(mouseX, mouseY, px + 18, py - TOP_ROOM, 40, TOP_ROOM) || in(mouseX, mouseY, px + 60, py - 6, 220, 18)) {
            tip.add(Component.translatable("busybusiness.town_hall.treasury_short", Money.format(data.treasury())));
            tip.add(data.title());
        } else if (in(mouseX, mouseY, px + 172, py + 18, 116, 20)) {
            tip.addAll(data.hints());
        } else if (in(mouseX, mouseY, px + 172, py + 148, 117, 12) && font.width(data.message()) > 117) {
            tip.add(data.message());
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
