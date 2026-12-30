package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.BoardPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import io.github.marcbalastegui.busybusiness.network.TillPayload;
import net.minecraft.client.Minecraft;

/** Opens the shop screens when the server says so. Only ever called on the player's side. */
public final class ClientScreens {
    private ClientScreens() {}

    public static void counter(CounterPayload p) {
        Minecraft.getInstance().setScreen(new CounterScreen(p));
    }

    public static void till(TillPayload p) {
        Minecraft.getInstance().setScreen(new TillScreen(p));
    }

    public static void agency(io.github.marcbalastegui.busybusiness.network.AgencyPayload p) {
        Minecraft.getInstance().setScreen(new AgencyScreen(p));
    }

    public static void staff(io.github.marcbalastegui.busybusiness.network.StaffPayload p) {
        Minecraft.getInstance().setScreen(new StaffScreen(p));
    }

    public static void cashBook(io.github.marcbalastegui.busybusiness.network.CashBookPayload p) {
        Minecraft.getInstance().setScreen(new CashBookScreen(p));
    }

    public static void supply(io.github.marcbalastegui.busybusiness.network.SupplyPayload p) {
        Minecraft.getInstance().setScreen(new SupplyScreen(p));
    }

    public static void government(io.github.marcbalastegui.busybusiness.network.GovPayload p) {
        Minecraft.getInstance().setScreen(new GovernmentScreen(p));
    }

    public static void townHall(io.github.marcbalastegui.busybusiness.network.TownHallPayload p) {
        Minecraft.getInstance().setScreen(new TownHallScreen(p));
    }

    public static void bank(io.github.marcbalastegui.busybusiness.network.BankPayload p) {
        Minecraft.getInstance().setScreen(new BankScreen(p));
    }

    public static void bankbook(io.github.marcbalastegui.busybusiness.network.BankbookPayload p) {
        Minecraft.getInstance().setScreen(new BankbookScreen(p));
    }

    public static void contract(io.github.marcbalastegui.busybusiness.network.ContractPayload p) {
        Minecraft.getInstance().setScreen(new ContractScreen(p));
    }

    public static void overview(io.github.marcbalastegui.busybusiness.network.OverviewPayload p) {
        Minecraft.getInstance().setScreen(new OverviewScreen(p));
    }

    public static void diary(io.github.marcbalastegui.busybusiness.network.DiaryPayload p) {
        Minecraft.getInstance().setScreen(new DiaryScreen(p));
    }

    public static void guide() {
        Minecraft.getInstance().setScreen(new GuideScreen());
    }

    public static void licence(io.github.marcbalastegui.busybusiness.network.LicencePayload p) {
        Minecraft.getInstance().setScreen(new LicenceScreen(p));
    }

    /** The letter of introduction carries all it shows: it opens without asking the server. */
    public static void letter(net.minecraft.world.item.ItemStack stack) {
        Minecraft.getInstance().setScreen(new LetterScreen(LetterScreen.Data.of(stack)));
    }

    public static void barter(io.github.marcbalastegui.busybusiness.network.BarterPayload p) {
        Minecraft.getInstance().setScreen(new BarterScreen(p));
    }

    public static void board(BoardPayload p) {
        Minecraft.getInstance().setScreen(new BoardScreen(p));
    }
}
