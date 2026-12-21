package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.GovActionPayload;
import io.github.marcbalastegui.busybusiness.network.GovActionPayload.Action;
import io.github.marcbalastegui.busybusiness.network.GovPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The village's government (DESIGN.md 6, "Elecciones y leyes"). On the left, who governs, the laws, the treasury and
 * when the village votes. On the right, at the election board, the candidates (a click votes); at the mayor's desk,
 * the laws to choose: to stand for mayor with them or, for a player mayor, to put them in force; and public works.
 */
public final class GovernmentScreen extends Screen {
    private static final String[] LAWS = {"TAX_HIGH", "TAX_LOW", "FOOD_CAP", "CURFEW", "POOR_RELIEF", "MORE_HOLIDAYS",
            "FEWER_HOLIDAYS", "DEAR_LICENCES"};

    private final GovPayload data;
    private final List<String> chosen = new ArrayList<>();
    private int px;
    private int py;

    GovernmentScreen(GovPayload data) {
        super(Component.translatable(data.desk() ? "busybusiness.gov.title.desk" : "busybusiness.gov.title.board"));
        this.data = data;
        if (data.desk()) chosen.addAll(data.amMayor() ? data.laws() : data.standing() != null ? data.standing() : List.of());
    }

    @Override
    protected void init() {
        clearWidgets();
        px = panelX(width);
        py = panelY(height);
        int dx = px + 178;
        if (!data.desk()) {
            for (int i = 0; i < Math.min(4, data.candidates().size()); i++) {
                GovPayload.Candidate c = data.candidates().get(i);
                int index = i;
                OfficeButton row = addRenderableWidget(new OfficeButton(dx, py + 40 + 26 * i, 104, 14, Wood.DARK_OAK,
                        Component.literal(c.name()), () -> send(Action.VOTE, Integer.toString(index))));
                row.selected = i == data.myVote();
                row.centred = false;
                row.active = data.whyNot().getString().isEmpty();
                row.tip(row.active ? Component.translatable("busybusiness.gov.vote_for", c.name()) : data.whyNot());
            }
            return;
        }
        for (int i = 0; i < LAWS.length; i++) {
            String law = LAWS[i];
            OfficeButton b = addRenderableWidget(new OfficeButton(dx + (i % 2) * 53, py + 40 + (i / 2) * 16, 51, 14,
                    Wood.DARK_OAK, Component.translatable(lawKey(law) + ".short"), () -> toggle(law)));
            b.selected = chosen.contains(law);
            b.tip(Component.translatable(lawKey(law) + ".tip"));
        }
        if (data.amMayor()) {
            for (int i = 0; i < 2; i++) {
                int emeralds = i == 0 ? 5 : 20;
                addRenderableWidget(new OfficeButton(dx + i * 53, py + 116, 51, 14, Wood.OAK,
                        Component.translatable("busybusiness.gov.works_short", emeralds),
                        () -> send(Action.WORKS, Integer.toString(emeralds))))
                        .tip(Component.translatable("busybusiness.gov.works_tip"));
            }
            gold(Component.translatable("busybusiness.gov.set_laws"), () -> send(Action.SET_LAWS, String.join(",", chosen)));
        } else if (data.standing() != null) {
            addRenderableWidget(new OfficeButton(dx, py + 128, 104, 14, Wood.DARK_OAK,
                    Component.translatable("busybusiness.gov.withdraw"), () -> send(Action.WITHDRAW, "")));
            gold(Component.translatable("busybusiness.gov.update_stand"), () -> send(Action.SIGN_UP, String.join(",", chosen)));
        } else {
            OfficeButton stand = gold(Component.translatable("busybusiness.gov.stand"),
                    () -> send(Action.SIGN_UP, String.join(",", chosen)));
            stand.active = data.honoured();
            if (!data.honoured()) stand.tip(Component.translatable("busybusiness.gov.why.not_honoured"));
        }
    }

    private void toggle(String law) {
        if (chosen.remove(law)) {
            init();
            return;
        }
        chosen.removeIf(l -> l.equals(opposite(law)));
        if (chosen.size() >= 2) chosen.remove(0);
        chosen.add(law);
        init();
    }

    private static String opposite(String law) {
        return switch (law) {
            case "TAX_HIGH" -> "TAX_LOW";
            case "TAX_LOW" -> "TAX_HIGH";
            case "MORE_HOLIDAYS" -> "FEWER_HOLIDAYS";
            case "FEWER_HOLIDAYS" -> "MORE_HOLIDAYS";
            default -> "";
        };
    }

    private static String lawKey(String law) { return "busybusiness.law." + law.toLowerCase(Locale.ROOT); }

    private OfficeButton gold(Component label, Runnable action) {
        return addRenderableWidget(new OfficeButton(px + 172, py + 162, 117, 21, Wood.GOLD, label, action));
    }

    private void send(Action action, String arg) {
        PacketDistributor.sendToServer(new GovActionPayload(action, data.desk(), data.ref(), arg));
    }

    private Component laws(List<String> laws) {
        if (laws.isEmpty()) return Component.translatable("busybusiness.law.none");
        Component out = Component.translatable(lawKey(laws.get(0)));
        return laws.size() < 2 ? out : Component.translatable("busybusiness.law.and", out, Component.translatable(lawKey(laws.get(1))));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (data.desk()) villager(g, (int) data.ref(), px + 18, py, mouseX, mouseY);
        g.blitSprite(sprite("panel_town_hall"), px, py, PANEL_W, PANEL_H);
        banner(g, font, title, px + 150, py - 6, 220);
        // Left: who governs and when the village votes.
        paper(g, px + 12, py + 18, 150, 164, false);
        int x = px + 20, y = py + 26, w = 134;
        y = line(g, Component.translatable("busybusiness.gov.mayor"), x, y, w, 0xFF8A7448);
        y = line(g, data.mayor().isEmpty() ? Component.translatable("busybusiness.gov.nobody")
                : Component.literal(data.mayor()), x, y, w, INK);
        if (!data.clerk().isEmpty()) y = line(g, Component.translatable("busybusiness.gov.clerk", data.clerk()), x, y, w, INK);
        y += 3;
        y = line(g, Component.translatable("busybusiness.gov.laws"), x, y, w, 0xFF8A7448);
        for (var l : font.split(laws(data.laws()), w)) {
            g.drawString(font, l, x, y, INK, false);
            y += 10;
        }
        y += 3;
        y = line(g, Component.translatable("busybusiness.gov.treasury", Money.format(data.treasury())), x, y, w, INK);
        y += 3;
        Component when = data.voteIn() < 0 ? Component.translatable("busybusiness.gov.next", data.nextIn())
                : data.voteIn() == 0 ? Component.translatable("busybusiness.gov.today")
                : Component.translatable(data.early() ? "busybusiness.gov.early_in" : "busybusiness.gov.vote_in", data.voteIn());
        for (var l : font.split(when, w)) {
            g.drawString(font, l, x, y, 0xFF7A2E1E, false);
            y += 10;
        }
        if (!data.last().isEmpty() && y < py + 150) {
            y += 3;
            y = line(g, Component.translatable("busybusiness.gov.last"), x, y, w, 0xFF8A7448);
            for (Component c : data.last()) {
                if (y > py + 172) break;
                y = line(g, c, x, y, w, INK);
            }
        }
        // Right: the candidates, or the laws to choose.
        paper(g, px + 172, py + 18, 116, 128, true);
        int dx = px + 178;
        Component head = !data.desk() ? Component.translatable(data.candidates().isEmpty() ? "busybusiness.gov.no_candidates"
                : "busybusiness.gov.candidates")
                : data.amMayor() ? Component.translatable("busybusiness.gov.your_laws")
                : Component.translatable("busybusiness.gov.stand_with");
        text(g, font, head, dx, py + 24, INK, 104);
        g.hLine(dx, dx + 104, py + 35, 0xFF8A7448);
        if (!data.desk()) {
            for (int i = 0; i < Math.min(4, data.candidates().size()); i++) {
                GovPayload.Candidate c = data.candidates().get(i);
                g.pose().pushPose();
                g.pose().translate(dx, py + 55 + 26 * i, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.drawString(font, fit(font, laws(c.laws()), 138), 0, 0, 0xFF6A5A3A, false);
                g.pose().popPose();
            }
        } else if (data.amMayor()) {
            text(g, font, Component.translatable("busybusiness.gov.works"), dx, py + 105, 0xFF8A7448, 104);
        } else {
            text(g, font, Component.translatable(data.standing() != null ? "busybusiness.gov.standing" : "busybusiness.gov.stand_hint"),
                    dx, py + 108, 0xFF8A7448, 104);
        }
        message(g, font, data.message(), px + 172, py + 151, 117);
    }

    private int line(GuiGraphics g, Component text, int x, int y, int w, int colour) {
        text(g, font, text, x, y, colour, w);
        return y + 10;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
