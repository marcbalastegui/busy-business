package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.AgencyActionPayload;
import io.github.marcbalastegui.busybusiness.network.AgencyPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The agency: the registration form (name and sector), or the company's licences, grant and checklist with
 * buttons to add sectors.
 */
public final class AgencyScreen extends Screen {
    private final AgencyPayload data;
    private final CounterScreen.TextPanel text = new CounterScreen.TextPanel();
    private final List<Button> sectorButtons = new ArrayList<>();
    private EditBox name;
    private String sector;
    private int textTop;

    AgencyScreen(AgencyPayload data) {
        super(data.title());
        this.data = data;
    }

    private int panelWidth() { return Math.min(320, width - 40); }

    @Override
    protected void init() {
        int cx = width / 2;
        text.set(font, data.lines(), panelWidth());
        textTop = 34;
        int y = textTop + text.lines() * CounterScreen.TextPanel.LINE + 10;
        if (!data.hasCompany()) {
            name = new EditBox(font, cx - 100, y, 200, 20, Component.translatable("busybusiness.agency.name"));
            name.setMaxLength(CompanyTuning.defaults().maxNameLength());
            name.setHint(Component.translatable("busybusiness.agency.name"));
            addRenderableWidget(name);
            y += 26;
            List<String> sectors = BusyBusiness.CATALOG.goods().stream().map(Good::sector).distinct().toList();
            sectorButtons.clear();
            int x = cx - sectors.size() * 52 + 2;
            for (String s : sectors) {
                Button b = Button.builder(Component.translatable("busybusiness.sector." + s), btn -> {
                    sector = s;
                    refreshSectorButtons(sectors);
                }).bounds(x, y, 100, 20).build();
                sectorButtons.add(b);
                addRenderableWidget(b);
                x += 104;
            }
            refreshSectorButtons(sectors);
            y += 26;
            addRenderableWidget(Button.builder(Component.translatable("busybusiness.agency.register"), b -> {
                if (sector == null) return;
                PacketDistributor.sendToServer(new AgencyActionPayload(AgencyActionPayload.Action.REGISTER,
                        data.clerk(), name.getValue(), sector));
            }).bounds(cx - 80, y, 160, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("busybusiness.supply.open"), b ->
                    PacketDistributor.sendToServer(io.github.marcbalastegui.busybusiness.network.SupplyActionPayload
                            .open(data.clerk()))).bounds(cx - 110, y, 220, 20).build());
            y += 24;
            for (String s : data.addableSectors()) {
                addRenderableWidget(Button.builder(Component.translatable("busybusiness.agency.add_sector",
                        Component.translatable("busybusiness.sector." + s),
                        Money.format(CompanyTuning.defaults().newSectorFee())), b ->
                        PacketDistributor.sendToServer(new AgencyActionPayload(AgencyActionPayload.Action.ADD_SECTOR,
                                data.clerk(), "", s))).bounds(cx - 110, y, 220, 20).build());
                y += 24;
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    /** The chosen sector shows between brackets. */
    private void refreshSectorButtons(List<String> sectors) {
        for (int i = 0; i < sectorButtons.size(); i++) {
            Component label = Component.translatable("busybusiness.sector." + sectors.get(i));
            sectorButtons.get(i).setMessage(sectors.get(i).equals(sector)
                    ? Component.literal("[ ").append(label).append(" ]") : label);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        text.draw(g, font, width / 2 - panelWidth() / 2, textTop, height);
        if (!data.message().getString().isEmpty()) {
            g.drawCenteredString(font, data.message(), width / 2, height - 44, 0xFFE070);
        }
    }
}
