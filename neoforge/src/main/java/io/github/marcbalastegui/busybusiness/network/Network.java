package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.client.ClientScreens;
import io.github.marcbalastegui.busybusiness.world.AgencyService;
import io.github.marcbalastegui.busybusiness.world.BankService;
import io.github.marcbalastegui.busybusiness.world.SupplyService;
import io.github.marcbalastegui.busybusiness.world.TownHallService;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The messages between the shop screens (player) and the shop (server). */
public final class Network {
    private Network() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        // Client handlers are lambdas, so the screen classes are only loaded on the player's side.
        r.playToClient(CounterPayload.TYPE, CounterPayload.CODEC, (p, ctx) -> ClientScreens.counter(p));
        r.playToClient(TillPayload.TYPE, TillPayload.CODEC, (p, ctx) -> ClientScreens.till(p));
        r.playToClient(BoardPayload.TYPE, BoardPayload.CODEC, (p, ctx) -> ClientScreens.board(p));
        r.playToClient(SupplyPayload.TYPE, SupplyPayload.CODEC, (p, ctx) -> ClientScreens.supply(p));
        r.playToClient(StaffPayload.TYPE, StaffPayload.CODEC, (p, ctx) -> ClientScreens.staff(p));
        r.playToClient(CashBookPayload.TYPE, CashBookPayload.CODEC, (p, ctx) -> ClientScreens.cashBook(p));
        r.playToClient(BankbookPayload.TYPE, BankbookPayload.CODEC, (p, ctx) -> ClientScreens.bankbook(p));
        r.playToClient(ContractPayload.TYPE, ContractPayload.CODEC, (p, ctx) -> ClientScreens.contract(p));
        r.playToClient(LicencePayload.TYPE, LicencePayload.CODEC, (p, ctx) -> ClientScreens.licence(p));
        r.playToClient(EldersPayload.TYPE, EldersPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.ElderLayer.show(p));
        r.playToClient(ChoirPayload.TYPE, ChoirPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.Choir.show(p));
        r.playToClient(TumblePayload.TYPE, TumblePayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.Drunkenness.tumble(p));
        r.playToClient(LidsPayload.TYPE, LidsPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.Drunkenness.lids(p));
        r.playToClient(ThievesPayload.TYPE, ThievesPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.ThiefLayer.show(p));
        r.playToClient(GesturePayload.TYPE, GesturePayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.GestureModel.show(p));
        r.playToClient(ArmPayload.TYPE, ArmPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.ArmView.show(p));
        r.playToServer(ArmPushPayload.TYPE, ArmPushPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.ArmWrestle.push(player);
        });
        r.playToClient(KnockedOutPayload.TYPE, KnockedOutPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.Eyelids.show(p));
        r.playToClient(CardsPayload.TYPE, CardsPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.CardsView.show(p));
        r.playToServer(CardsAnswerPayload.TYPE, CardsAnswerPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.CardGame.answer(player, p.question(), p.answer());
        });
        r.playToClient(DartsPayload.TYPE, DartsPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.DartsTurn.show(p));
        r.playToServer(DartThrowPayload.TYPE, DartThrowPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.TavernGames.throwDart(player);
        });
        r.playToClient(SeenPayload.TYPE, SeenPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.CrimeMark.seen(p));
        r.playToClient(CrimePayload.TYPE, CrimePayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.CrimeMark.show(p));
        r.playToClient(MagnifierPayload.TYPE, MagnifierPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.MagnifierView.show(p));
        r.playToClient(StarPayload.TYPE, StarPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.GuidingStar.set(p));
        r.playToClient(StormPayload.TYPE, StormPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.StormSky.set(p));
        r.playToClient(LinkPayload.TYPE, LinkPayload.CODEC, (p, ctx) -> io.github.marcbalastegui.busybusiness.client.MagnifierView.link(p));
        r.playToClient(OverviewPayload.TYPE, OverviewPayload.CODEC, (p, ctx) -> ClientScreens.overview(p));
        r.playToClient(DiaryPayload.TYPE, DiaryPayload.CODEC, (p, ctx) -> ClientScreens.diary(p));
        r.playToServer(MagnifierActionPayload.TYPE, MagnifierActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.Analyst.act(player, p);
        });
        r.playToServer(StaffActionPayload.TYPE, StaffActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.StaffService.act(player, p);
        });
        r.playToServer(OpenBackpackPayload.TYPE, OpenBackpackPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.item.BackpackItem.openCarried(player);
        });
        r.playToServer(SupplyActionPayload.TYPE, SupplyActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) SupplyService.act(player, p);
        });
        r.playToClient(BarterPayload.TYPE, BarterPayload.CODEC, (p, ctx) -> ClientScreens.barter(p));
        r.playToServer(BarterActionPayload.TYPE, BarterActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.Tribe.act(player, p);
        });
        r.playToClient(GovPayload.TYPE, GovPayload.CODEC, (p, ctx) -> ClientScreens.government(p));
        r.playToServer(GovActionPayload.TYPE, GovActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) io.github.marcbalastegui.busybusiness.world.Elections.act(player, p);
        });
        r.playToClient(TownHallPayload.TYPE, TownHallPayload.CODEC, (p, ctx) -> ClientScreens.townHall(p));
        r.playToServer(TownHallActionPayload.TYPE, TownHallActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) TownHallService.act(player, p);
        });
        r.playToClient(BankPayload.TYPE, BankPayload.CODEC, (p, ctx) -> ClientScreens.bank(p));
        r.playToServer(BankActionPayload.TYPE, BankActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) BankService.act(player, p);
        });
        r.playToClient(AgencyPayload.TYPE, AgencyPayload.CODEC, (p, ctx) -> ClientScreens.agency(p));
        r.playToServer(AgencyActionPayload.TYPE, AgencyActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) AgencyService.act(player, p);
        });
        r.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            switch (p.action()) {
                case SET_PRICES -> ShopService.setPrices(player, p.pos(), p.prices());
                case TAKE_FROM_TILL -> ShopService.takeFromTill(player, p.pos());
                case OPEN_BOOK -> ShopService.openBook(player, p.pos());
            }
        });
    }
}
