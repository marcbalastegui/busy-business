package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.item.ParcelItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The player as a neighbour, in the world (DESIGN.md 6, "El jugador como vecino"). The village's opinion of each
 * player lives in the core ({@link Standing}); here is how it is asked for and shown:
 * <ul>
 *   <li>Talking to a keeper crouched: their errand of the day; again, to take it. Talking to them crouched with the
 *   goods in the bag hands them over.</li>
 *   <li>Using a parcel on the villager it is for delivers it.</li>
 *   <li>Talking to the clerk or the mayor crouched: the letter of a neighbour, if the village thinks well enough of
 *   the player.</li>
 * </ul>
 */
public final class Reputation {
    private Reputation() {}

    /** The errand last shown to each player, which talking to the keeper again takes. */
    private static final Map<UUID, UUID> SHOWN = new HashMap<>();

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Villager mc)
                || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || mc.isBaby()) return;
        ItemStack held = player.getMainHandItem();
        boolean handled = false;
        if (held.is(ModContent.PARCEL.get())) {
            handled = deliver(level, player, mc, held);
        } else if (player.isShiftKeyDown()) {
            if (AgencyService.isOffice(mc)) handled = askForLetter(level, player, mc);
            else handled = talkToKeeper(level, player, mc);
        }
        if (handled) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** The village whose people include this villager. */
    static Optional<ShopWorld.VillageEntry> villageOf(ServerLevel level, UUID person) {
        return ShopWorld.get(level).villages.values().stream()
                .filter(v -> v.life != null && v.life.person(person).isPresent()).findFirst();
    }

    private static String nameOf(ShopWorld.VillageEntry v, UUID person) {
        return v.life.person(person).map(Person::name).orElse("?");
    }

    // ---------------------------------------------------------------- errands

    /** Who gets the parcel: a neighbour here, or "Alba Trigal (Fuenteclara)" in another village. */
    private static String recipientOf(ShopWorld.VillageEntry v, Standing.Errand e) {
        return e.place() == null ? nameOf(v, e.recipient()) : e.recipientName() + " (" + e.place() + ")";
    }

    private static boolean talkToKeeper(ServerLevel level, ServerPlayer player, Villager mc) {
        Optional<ShopWorld.VillageEntry> found = villageOf(level, mc.getUUID());
        if (found.isEmpty()) return false;
        ShopWorld.VillageEntry v = found.get();
        Optional<LocalStore> store = v.life.stores().of(mc.getUUID());
        if (store.isEmpty() || mc.isSleeping()) return false;
        Standing standing = v.life.standing();
        int today = ShopService.today(v);
        String keeper = nameOf(v, mc.getUUID());
        Optional<Standing.Errand> mine = standing.errandOf(player.getUUID());
        if (mine.isPresent() && mine.get().store().equals(store.get().id())) {
            Standing.Errand e = mine.get();
            if (e.kind() == Standing.ErrandKind.DELIVER) {
                say(player, keeper, Component.translatable("busybusiness.errand.take_it", recipientOf(v, e)));
            } else if (count(player, ShopService.item(e.good())) < e.units()) {
                say(player, keeper, Component.translatable("busybusiness.errand.still_waiting", e.units(),
                        ShopService.item(e.good()).getDescription()));
            } else {
                take(player, ShopService.item(e.good()), e.units());
                finish(level, v, player, mc, today);
            }
            return true;
        }
        if (mine.isPresent()) {
            say(player, keeper, Component.translatable("busybusiness.errand.busy", nameOf(v, mine.get().keeper())));
            return true;
        }
        Optional<Standing.Errand> offer = standing.offerOf(today, store.get().id());
        if (offer.isEmpty()) {
            say(player, keeper, Component.translatable("busybusiness.errand.nothing"));
            return true;
        }
        Standing.Errand e = offer.get();
        if (!e.id().equals(SHOWN.get(player.getUUID()))) {
            SHOWN.put(player.getUUID(), e.id());
            say(player, keeper, describe(v, e));
            player.displayClientMessage(Component.translatable("busybusiness.errand.how_to_accept"), true);
            return true;
        }
        SHOWN.remove(player.getUUID());
        if (!standing.take(today, player.getUUID(), e.id())) return true;
        if (e.kind() == Standing.ErrandKind.DELIVER) {
            give(player, ModContent.PARCEL.get().of(e.id(), e.recipient(), recipientOf(v, e), keeper));
        }
        say(player, keeper, Component.translatable(e.dueDay() > today ? "busybusiness.errand.deal_tomorrow"
                : "busybusiness.errand.deal_tonight"));
        ShopWorld.get(level).setDirty();
        return true;
    }

    /** "Bring me 16 wheat; I pay 5 emeralds", or "Take this parcel to Alba Trigal; 1 emerald for you". */
    private static Component describe(ShopWorld.VillageEntry v, Standing.Errand e) {
        int emeralds = (int) (e.pay() / Money.SCALE);
        return e.kind() == Standing.ErrandKind.BRING
                ? Component.translatable("busybusiness.errand.bring", e.units(), ShopService.item(e.good()).getDescription(), emeralds)
                : e.place() != null
                ? Component.translatable("busybusiness.errand.deliver_far", e.recipientName(), e.place(), emeralds)
                : Component.translatable("busybusiness.errand.deliver", nameOf(v, e.recipient()), emeralds);
    }

    private static boolean deliver(ServerLevel level, ServerPlayer player, Villager mc, ItemStack parcel) {
        Optional<UUID> errand = ParcelItem.errand(parcel);
        if (villageOf(level, mc.getUUID()).isEmpty() || errand.isEmpty()) return false;
        // The errand is the keeper's: in their village, which may not be the recipient's (DESIGN.md 6, "Entre aldeas").
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.values().stream()
                .filter(x -> x.life != null && x.life.standing().errandOf(player.getUUID())
                        .filter(e -> e.id().equals(errand.get())).isPresent())
                .findFirst().orElse(null);
        Optional<Standing.Errand> mine = v == null ? Optional.empty()
                : v.life.standing().errandOf(player.getUUID()).filter(e -> e.id().equals(errand.get()));
        if (mine.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.errand.parcel_late"), true);
            parcel.shrink(1);
            return true;
        }
        if (!mc.getUUID().equals(mine.get().recipient())) {
            player.displayClientMessage(Component.translatable("busybusiness.errand.not_for_them", ParcelItem.to(parcel)), true);
            return true;
        }
        parcel.shrink(1);
        say(player, villageOf(level, mc.getUUID()).map(r -> nameOf(r, mc.getUUID())).orElse("?"),
                Component.translatable("busybusiness.errand.thanks"));
        finish(level, v, player, mc, ShopService.today(v));
        return true;
    }

    /** The errand is done: the keeper pays, in emeralds. */
    private static void finish(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, Villager mc, int today) {
        long paid = v.life.standing().done(today, player.getUUID()).orElse(0L);
        int emeralds = (int) (paid / Money.SCALE);
        if (emeralds > 0) give(player, new ItemStack(Items.EMERALD, emeralds));
        player.displayClientMessage(Component.translatable("busybusiness.errand.done", emeralds), true);
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
        ShopWorld.get(level).setDirty();
    }

    private static int count(ServerPlayer player, Item item) {
        int n = 0;
        for (ItemStack s : player.getInventory().items) if (s.is(item)) n += s.getCount();
        return n;
    }

    private static void take(ServerPlayer player, Item item, int units) {
        for (ItemStack s : player.getInventory().items) {
            if (units <= 0) break;
            if (!s.is(item)) continue;
            int n = Math.min(units, s.getCount());
            s.shrink(n);
            units -= n;
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void say(ServerPlayer player, String who, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", who, what));
    }

    // ---------------------------------------------------------------- the letter

    private static boolean askForLetter(ServerLevel level, ServerPlayer player, Villager office) {
        Optional<ShopWorld.VillageEntry> found = AgencyService.villageOf(level, ShopWorld.get(level), office);
        if (found.isEmpty() || found.get().life == null) return false;
        ShopWorld.VillageEntry v = found.get();
        Standing standing = v.life.standing();
        UUID me = player.getUUID();
        int today = ShopService.today(v);
        String who = office.hasCustomName() ? office.getCustomName().getString() : nameOf(v, office.getUUID());
        // With a town hall of its own, the letter is the mayor's to give; the clerk sends the player there.
        if (v.town.hasHall() && !TownHallService.isMayor(office)) {
            say(player, who, Component.translatable("busybusiness.letter.ask_mayor",
                    (int) Math.floor(standing.fame(me)), standing.nextAt(me).map(Double::intValue).orElse((int) standing.fame(me))));
            return true;
        }
        if (TownHallService.isMayor(office)) Town.giveChronicle(level, player, v);
        Optional<Standing.Level> got = standing.askForLetter(today, me);
        if (got.isPresent()) {
            String level0 = got.get() == Standing.Level.HONOURED ? "honoured" : "neighbour";
            give(player, ModContent.NEIGHBOUR_LETTER.get().of(player.getGameProfile().getName(), level0,
                    v.bell.getX(), v.bell.getZ(), today));
            say(player, who, Component.translatable("busybusiness.letter.given." + level0));
            level.playSound(null, office.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
            ShopWorld.get(level).setDirty();
        } else {
            String why = switch (standing.level(me)) {
                case STRANGER -> "busybusiness.letter.not_yet";
                case NEIGHBOUR -> "busybusiness.letter.not_yet_honour";
                case HONOURED -> "busybusiness.letter.already";
            };
            // How far they are, so that "not yet" is not a wall (fame is shown as a whole number).
            say(player, who, Component.translatable(why, (int) Math.floor(standing.fame(me)),
                    standing.nextAt(me).map(Double::intValue).orElse(0)));
        }
        return true;
    }

    /** Whether the player may buy land in this village: a neighbour, or someone who had land before (DESIGN.md 4.7). */
    static boolean mayBuyLand(ShopWorld.VillageEntry v, UUID player) {
        return v.life == null || v.life.standing().level(player) != Standing.Level.STRANGER;
    }

    /**
     * The first time a village is seen with this version: those who already have land there stay neighbours for good
     * (decided by Marc on 17 Dec).
     */
    static void settle(ShopWorld.VillageEntry v) {
        if (v.standingSettled || v.life == null) return;
        v.standingSettled = true;
        if (v.agency == null) return;
        for (Plot p : v.townHall.plots()) {
            if (p.kind() != Plot.Kind.PLOT || p.holder() == null) continue;
            v.agency.company(p.holder()).ifPresent(c -> v.life.standing().hadLandBefore(c.owner()));
        }
    }

    // ---------------------------------------------------------------- the night

    /** Tells the players who are on what happened tonight: an errand out of time, a letter taken back. */
    static void tell(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Standing.Note n : v.life.standing().takeNotes()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(n.player());
            if (player == null) continue;
            switch (n.kind()) {
                case ERRAND_FAILED -> player.sendSystemMessage(Component.translatable("busybusiness.errand.failed",
                        n.person() == null ? "?" : nameOf(v, n.person())));
                case LETTER_TAKEN_BACK -> player.sendSystemMessage(Component.translatable("busybusiness.letter.taken_back",
                        v.bell.getX(), v.bell.getZ()));
                default -> { }
            }
        }
    }

    /** "A neighbour here. They know you well. Think best of you: Alba Trigal, ..." for the magnifier's overview. */
    static Component overviewLine(ShopWorld.VillageEntry v, UUID player) {
        if (v.life == null) return Component.empty();
        Standing s = v.life.standing();
        double fame = s.fame(player);
        String words = fame >= 50 ? "admired" : fame >= 20 ? "liked" : fame >= 5 ? "known" : fame > -5 ? "unknown"
                : fame > -20 ? "doubted" : "disliked";
        Component level = Component.translatable("busybusiness.standing.level." + s.level(player).name().toLowerCase(java.util.Locale.ROOT));
        Component line = Component.translatable("busybusiness.standing.line", level,
                Component.translatable("busybusiness.standing.fame." + words));
        List<UUID> best = s.byOpinion(player, true, 2);
        if (!best.isEmpty()) {
            line = line.copy().append(" ").append(Component.translatable("busybusiness.standing.best",
                    String.join(", ", best.stream().map(id -> nameOf(v, id)).toList())));
        }
        return line;
    }
}
