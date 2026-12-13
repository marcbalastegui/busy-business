package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.StaffActionPayload;
import io.github.marcbalastegui.busybusiness.network.StaffPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The staff, a bookmark of the agency (DESIGN.md 4.10, docs/GUI_OFICINAS.md style): the company's employees on the
 * clipboard (let go, the collector's days between trips), and on the right a sheet to hire one: the job, the
 * villager and, for a shop assistant, the counter. Wages are fixed in phase 1. Nothing is typed.
 */
public final class StaffScreen extends Screen {
    private static final int ROW_H = 26;
    private static final int MAX_ROWS = 4;

    private final StaffPayload data;
    private int job;
    private int candidate;
    private int counter;
    private int px;
    private int py;
    private OfficeButton jobButton;
    private OfficeButton candidateButton;
    private OfficeButton counterButton;
    private OfficeButton goldButton;

    StaffScreen(StaffPayload data) {
        super(data.title());
        this.data = data;
        // Start on the first job that can still be filled.
        for (int i = 0; i < data.jobs().size(); i++) {
            if (data.jobs().get(i).open()) {
                job = i;
                break;
            }
        }
        // And on the first counter without an assistant.
        for (int i = 0; i < data.counters().size(); i++) {
            if (!data.counters().get(i).staffed()) {
                counter = i;
                break;
            }
        }
    }

    static ItemStack roleItem(String role) {
        return switch (role) {
            case "shop_assistant" -> new ItemStack(ModContent.COUNTER.get());
            case "collector" -> new ItemStack(ModContent.TILL.get());
            default -> new ItemStack(ModContent.CASH_BOOK.get());
        };
    }

    private static Component roleName(String role) {
        return Component.translatable("busybusiness.staff.role." + role);
    }

    private StaffPayload.Job currentJob() {
        return data.jobs().get(job);
    }

    private boolean assistant() {
        return currentJob().role().equals("shop_assistant");
    }

    @Override
    protected void init() {
        px = panelX(width);
        py = panelY(height);
        agencyTabs(px, py, data.office(), data.townHall(), 2).forEach(this::addRenderableWidget);
        int sx = px + 190;
        jobButton = addRenderableWidget(new OfficeButton(sx, py + 42, 94, 18, Wood.OAK, Component.empty(), () -> {
            job = (job + 1) % data.jobs().size();
            refresh();
        }));
        jobButton.centred = false;
        if (!data.candidates().isEmpty()) {
            candidateButton = addRenderableWidget(new OfficeButton(sx, py + 76, 94, 14, Wood.OAK, Component.empty(),
                    () -> {
                        candidate = (candidate + 1) % data.candidates().size();
                        refresh();
                    }));
        }
        if (!data.counters().isEmpty()) {
            counterButton = addRenderableWidget(new OfficeButton(sx, py + 104, 94, 14, Wood.OAK, Component.empty(),
                    () -> {
                        counter = (counter + 1) % data.counters().size();
                        refresh();
                    }));
        }
        // On the clipboard: let go, and the collector's days.
        List<StaffPayload.Hired> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            StaffPayload.Hired h = rows.get(i);
            int y = py + 48 + ROW_H * i;
            addRenderableWidget(new OfficeButton(px + 150, y, 13, 12, Wood.OAK, Component.empty(),
                    () -> send(StaffActionPayload.Action.FIRE, h.id(), 0)).icon("minus")
                    .tip(Component.translatable("busybusiness.staff.fire_tip", Money.format(h.accrued()))));
            if (h.role().equals("collector")) {
                addRenderableWidget(new OfficeButton(px + 120, y + 12, 12, 11, Wood.OAK, Component.literal("−"),
                        () -> send(StaffActionPayload.Action.INTERVAL, h.id(), h.interval() - 1)));
                addRenderableWidget(new OfficeButton(px + 134, y + 12, 12, 11, Wood.OAK, Component.literal("+"),
                        () -> send(StaffActionPayload.Action.INTERVAL, h.id(), h.interval() + 1)));
            }
        }
        goldButton = addRenderableWidget(new OfficeButton(px + 186, py + 162, 102, 21, Wood.GOLD,
                Component.translatable("busybusiness.staff.hire"), this::hire));
        refresh();
    }

    private List<StaffPayload.Hired> rows() {
        List<StaffPayload.Hired> all = data.employees();
        return all.subList(0, Math.min(MAX_ROWS, all.size()));
    }

    private void refresh() {
        StaffPayload.Job j = currentJob();
        jobButton.setMessage(roleName(j.role()));
        jobButton.item(roleItem(j.role()));
        jobButton.tip(Component.translatable("busybusiness.staff.desc." + j.role()));
        if (candidateButton != null) {
            StaffPayload.Candidate c = data.candidates().get(candidate);
            candidateButton.setMessage(c.distance() < 0 ? c.trade()
                    : Component.translatable("busybusiness.staff.candidate", c.trade(), c.distance()));
        }
        if (counterButton != null) {
            StaffPayload.Counter c = data.counters().get(counter);
            counterButton.setMessage(c.label());
            counterButton.visible = assistant();
            counterButton.active = !c.staffed();
        }
        goldButton.item(roleItem(j.role()));
        goldButton.active = canHire();
    }

    private boolean canHire() {
        if (!currentJob().open() || data.candidates().isEmpty()) return false;
        if (assistant()) return !data.counters().isEmpty() && !data.counters().get(counter).staffed();
        return true;
    }

    private void hire() {
        if (!canHire()) return;
        long pos = assistant() ? data.counters().get(counter).pos() : 0;
        PacketDistributor.sendToServer(new StaffActionPayload(StaffActionPayload.Action.HIRE, data.office(),
                currentJob().role(), data.candidates().get(candidate).villager(), pos, "", 0));
    }

    private void send(StaffActionPayload.Action action, String employee, int days) {
        PacketDistributor.sendToServer(new StaffActionPayload(action, data.office(), "", "", 0, employee, days));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        villager(g, data.office(), px + 238, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_agency"), px, py, PANEL_W, PANEL_H);
        banner(g, font, Component.translatable(data.townHall() ? "busybusiness.agency.banner_town_hall"
                : "busybusiness.agency.banner"), px + 130, py - 6, 200);
        clipboard(g, px + 12, py + 18, 164, 168);
        int x = px + 26;
        text(g, font, Component.translatable("busybusiness.staff.list_title"), x, py + 34, INK, 120);
        List<StaffPayload.Hired> rows = rows();
        if (rows.isEmpty()) {
            List<net.minecraft.util.FormattedCharSequence> lines =
                    font.split(Component.translatable("busybusiness.staff.nobody"), 130);
            for (int i = 0; i < Math.min(4, lines.size()); i++) {
                g.drawString(font, lines.get(i), x, py + 52 + 10 * i, FAINT, false);
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            StaffPayload.Hired h = rows.get(i);
            int y = py + 48 + ROW_H * i;
            smallItem(g, roleItem(h.role()), x, y);
            // The wage on the right; if the role's name and the wage do not both fit, the wage goes without
            // "/day" or "/trip" (the tooltip says it in full).
            Component per = pay(h.role(), h.wage());
            if (font.width(roleName(h.role())) + font.width(per) + 4 > 106) per = Component.literal(Money.format(h.wage()));
            int perW = font.width(per);
            text(g, font, roleName(h.role()), x + 14, y + 2, INK, 102 - perW);
            g.drawString(font, per, px + 146 - perW, y + 2, LABEL, false);
            text(g, font, h.detail(), x + 14, y + 13, FAINT, h.role().equals("collector") ? 78 : 106);
            g.hLine(x, px + 162, y + ROW_H - 2, 0xFF000000 | RULE);
        }
        if (data.employees().size() > MAX_ROWS) {
            g.drawString(font, "+" + (data.employees().size() - MAX_ROWS), x, py + 48 + ROW_H * MAX_ROWS, FAINT, false);
        }

        // The sheet to hire (no heading: the bookmarks stand there, as on the suppliers' page).
        int sx = px + 190, w = 94;
        paper(g, px + 186, py + 38, 102, 110, true);
        StaffPayload.Job j = currentJob();
        text(g, font, j.open() ? pay(j.role(), j.wage()) : Component.translatable("busybusiness.staff.taken"), sx, py + 64,
                j.open() ? LABEL : MONEY_OUT, w);
        if (data.candidates().isEmpty()) {
            text(g, font, Component.translatable("busybusiness.staff.no_candidates"), sx, py + 79, MONEY_OUT, w);
        }
        if (assistant()) {
            if (data.counters().isEmpty()) {
                text(g, font, Component.translatable("busybusiness.supply.no_shop_short"), sx, py + 94, MONEY_OUT, w);
            } else {
                if (data.counters().get(counter).staffed()) {
                    text(g, font, Component.translatable("busybusiness.staff.counter_staffed"), sx, py + 120, MONEY_OUT, w);
                }
            }
        }
        text(g, font, Component.translatable("busybusiness.staff.commission", Money.format(data.commission())), sx,
                py + 130, FAINT, w);
        message(g, font, data.message(), px + 186, py + 151, 102);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> tip = new ArrayList<>();
        if (in(mouseX, mouseY, px + 26, py + 48, 120, ROW_H * rows().size())) {
            StaffPayload.Hired h = rows().get((mouseY - (py + 48)) / ROW_H);
            tip.add(roleName(h.role()));
            tip.add(pay(h.role(), h.wage()));
            tip.add(h.detail());
            tip.add(Component.translatable("busybusiness.staff.earned", Money.format(h.accrued())));
        } else if (in(mouseX, mouseY, px + 186, py + 124, 102, 22)) {
            tip.addAll(data.hints());
            if (data.readyDay() >= 0) tip.add(Component.translatable("busybusiness.town_hall.deed.ready", data.readyDay()));
        } else if (in(mouseX, mouseY, px + 186, py + 148, 102, 12) && font.width(data.message()) > 102) {
            tip.add(data.message());
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    /** "0.60/day", or "0.20/trip" for the collector. */
    private static Component pay(String role, long wage) {
        return Component.translatable(role.equals("collector") ? "busybusiness.staff.per_trip"
                : "busybusiness.staff.per_day", Money.format(wage));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
