package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.network.BankActionPayload;
import io.github.marcbalastegui.busybusiness.network.BankPayload;
import io.github.marcbalastegui.busybusiness.world.BankService;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The bank: the account's balance, loan, bills and latest passbook lines (scroll with the wheel), with buttons to
 * open the account, pay in, take out, borrow, repay and get a new bankbook.
 */
public final class BankScreen extends Screen {
    private final BankPayload data;
    private final CounterScreen.TextPanel text = new CounterScreen.TextPanel();
    private EditBox amount;
    private EditBox loanAmount;
    private EditBox loanWeeks;
    /** Where the buttons start: the text panel ends above. */
    private int controlsTop;

    BankScreen(BankPayload data) {
        super(data.title());
        this.data = data;
    }

    private int panelWidth() { return Math.min(340, width - 40); }

    @Override
    protected void init() {
        int cx = width / 2;
        text.set(font, data.lines(), panelWidth());
        int rows = switch (data.stage()) {
            case NO_COMPANY -> 0;
            case NO_ACCOUNT -> 1;
            case ACCOUNT -> 3 + Math.min(2, data.mortgagePlots().size());
        };
        controlsTop = height - 52 - rows * 24;
        int y = controlsTop;
        switch (data.stage()) {
            case NO_COMPANY -> { }
            case NO_ACCOUNT -> addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.open"),
                    b -> send(BankActionPayload.Action.OPEN_ACCOUNT, 0, 0)).bounds(cx - 80, y, 160, 20).build());
            case ACCOUNT -> {
                amount = new EditBox(font, cx - 160, y, 60, 20, Component.translatable("busybusiness.bank.emeralds"));
                amount.setHint(Component.translatable("busybusiness.bank.emeralds"));
                amount.setFilter(s -> s.matches("\\d{0,5}"));
                addRenderableWidget(amount);
                addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.deposit"),
                        b -> send(BankActionPayload.Action.DEPOSIT, cents(amount.getValue(), true), 0))
                        .bounds(cx - 96, y, 82, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.withdraw"),
                        b -> send(BankActionPayload.Action.WITHDRAW, cents(amount.getValue(), true), 0))
                        .bounds(cx - 10, y, 82, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.new_bankbook",
                                Money.format(BankService.NEW_BANKBOOK_FEE)),
                        b -> send(BankActionPayload.Action.NEW_BANKBOOK, 0, 0)).bounds(cx + 76, y, 84, 20).build());
                y += 24;
                if (data.offerMax() > 0) {
                    loanAmount = new EditBox(font, cx - 160, y, 60, 20, Component.translatable("busybusiness.bank.emeralds"));
                    loanAmount.setHint(Component.literal(Money.format(data.offerMax())));
                    loanAmount.setFilter(s -> s.matches("\\d{0,4}([.,]\\d{0,2})?"));
                    addRenderableWidget(loanAmount);
                    loanWeeks = new EditBox(font, cx - 96, y, 40, 20, Component.translatable("busybusiness.bank.weeks"));
                    loanWeeks.setHint(Component.literal(Integer.toString(data.offerWeeks())));
                    loanWeeks.setFilter(s -> s.matches("\\d{0,2}"));
                    addRenderableWidget(loanWeeks);
                    addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.borrow"),
                            b -> send(BankActionPayload.Action.LOAN, cents(loanAmount.getValue(), false),
                                    weeks(loanWeeks.getValue()))).bounds(cx - 52, y, 212, 20).build());
                }
                y += 24;
                for (int i = 0; i < Math.min(2, data.mortgagePlots().size()); i++) {
                    String plot = data.mortgagePlots().get(i);
                    if (loanAmount == null) {
                        // No unsecured offer: the fields for amount and weeks go on the first mortgage's row.
                        loanAmount = new EditBox(font, cx - 160, y, 60, 20, Component.translatable("busybusiness.bank.emeralds"));
                        loanAmount.setFilter(s -> s.matches("\\d{0,4}([.,]\\d{0,2})?"));
                        addRenderableWidget(loanAmount);
                        loanWeeks = new EditBox(font, cx - 96, y, 40, 20, Component.translatable("busybusiness.bank.weeks"));
                        loanWeeks.setFilter(s -> s.matches("\\d{0,2}"));
                        addRenderableWidget(loanWeeks);
                    }
                    addRenderableWidget(Button.builder(data.mortgageLabels().get(i),
                            b -> send(BankActionPayload.Action.LOAN, cents(loanAmount.getValue(), false),
                                    weeks(loanWeeks.getValue()), plot)).bounds(cx - 52, y, 212, 20).build());
                    y += 24;
                }
                if (data.repayCost() > 0) {
                    addRenderableWidget(Button.builder(Component.translatable("busybusiness.bank.repay",
                                    Money.format(data.repayCost())),
                            b -> send(BankActionPayload.Action.REPAY, 0, 0)).bounds(cx - 110, y, 220, 20).build());
                }
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 50, height - 28, 100, 20).build());
    }

    private void send(BankActionPayload.Action action, long amount, int weeks) {
        send(action, amount, weeks, "");
    }

    private void send(BankActionPayload.Action action, long amount, int weeks, String plot) {
        PacketDistributor.sendToServer(new BankActionPayload(action, data.banker(), amount, weeks, plot));
    }

    /** Emeralds typed in, in cents (0 if nothing valid). Deposits and withdrawals are whole emeralds. */
    private static long cents(String typed, boolean whole) {
        try {
            double v = Double.parseDouble(typed.replace(',', '.'));
            return whole ? Math.round(Math.floor(v)) * 100 : Math.round(v * 100);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int weeks(String typed) {
        try {
            return Integer.parseInt(typed);
        } catch (NumberFormatException e) {
            return data.offerWeeks() > 0 ? data.offerWeeks() : 8;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        text.scroll(scrollY, controlsTop - 52);
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        text.draw(g, font, width / 2 - panelWidth() / 2, 32, controlsTop - 52);
        if (!data.message().getString().isEmpty()) {
            g.drawCenteredString(font, data.message(), width / 2, controlsTop - 14, 0xFFE070);
        }
    }
}
