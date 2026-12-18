package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Justice;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.world.PageData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The fake seal (DESIGN.md 6, paso 8; Marc, 18 Dec): with it in hand, the player signs a delivery with a villager in
 * the name of a neighbour's store. The goods are for the player and that store pays them each night, until some days
 * later it comes to light. The core keeps the orders ({@link Justice.Forged}).
 */
public final class Forgery {
    private Forgery() {}

    public static final String COMMAND = BusyBusiness.MOD_ID + "_seal";
    /** Units a day at most, and the nights until it is found out (proposals of Claude). */
    private static final int MOST = 8, DAYS_FROM = 4, DAYS_TO = 6;
    private static final int OPTIONS = 6;

    /** With the seal in hand, what can be signed here; otherwise, what waits for the player. */
    static boolean interact(ServerLevel level, ServerPlayer player, Villager mc) {
        Optional<ShopWorld.VillageEntry> v = Reputation.villageOf(level, mc.getUUID());
        if (v.isEmpty() || mc.isBaby()) return false;
        if (player.getMainHandItem().is(ModContent.FAKE_SEAL.get())) {
            offer(v.get(), player, mc);
            return true;
        }
        return collect(level, v.get(), player, mc);
    }

    /** What this villager makes and has to spare, by day. */
    public static int daily(ShopWorld.VillageEntry v, UUID producer, Good g) {
        if (v.village.villager(producer).isEmpty()) return 0;
        return (int) Math.min(MOST, v.suppliers.freeCapacity(producer, g.id()));
    }

    private static void offer(ShopWorld.VillageEntry v, ServerPlayer player, Villager mc) {
        List<MutableComponent> options = new ArrayList<>();
        for (Good g : BusyBusiness.CATALOG.goods()) {
            int daily = daily(v, mc.getUUID(), g);
            if (daily < 1) continue;
            for (LocalStore s : v.life.stores().all()) {
                if (s.isForSale() || s.keeper().equals(mc.getUUID()) || !s.shop().covers(g.sector())) continue;
                Component text = Component.translatable("busybusiness.seal.option", daily, PageData.goodName(g.id()),
                        Neighbours.nameOf(v, s));
                options.add(Oddfolk.option(COMMAND + " " + mc.getUUID() + " " + s.id() + " \"" + g.id() + "\"", text,
                        Component.translatable("busybusiness.seal.hint")));
            }
        }
        player.sendSystemMessage(Component.translatable(options.isEmpty() ? "busybusiness.seal.nothing"
                : "busybusiness.seal.whose", mc.getDisplayName()));
        options.stream().limit(OPTIONS).forEach(o -> player.sendSystemMessage(Component.literal(" ").append(o)));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("producer", StringArgumentType.word())
                        .then(Commands.argument("store", StringArgumentType.word())
                                .then(Commands.argument("good", StringArgumentType.string())
                                        .executes(ctx -> sign(ctx.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(ctx, "producer"),
                                                StringArgumentType.getString(ctx, "store"),
                                                StringArgumentType.getString(ctx, "good")))))));
    }

    /** Signs, using up the seal in hand. Public for the game tests. */
    public static int sign(ServerPlayer player, String producerId, String storeId, String goodId) {
        ServerLevel level = player.serverLevel();
        ItemStack seal = player.getMainHandItem();
        if (!seal.is(ModContent.FAKE_SEAL.get())) return 0;
        UUID producer, store;
        try {
            producer = UUID.fromString(producerId);
            store = UUID.fromString(storeId);
        } catch (IllegalArgumentException e) {
            return 0;
        }
        Optional<ShopWorld.VillageEntry> found = Reputation.villageOf(level, producer);
        Optional<Good> good = BusyBusiness.CATALOG.goods().stream().filter(g -> g.id().equals(goodId)).findFirst();
        if (found.isEmpty() || good.isEmpty() || !(level.getEntity(producer) instanceof Villager mc)
                || mc.distanceTo(player) > 8) return 0;
        ShopWorld.VillageEntry v = found.get();
        Optional<LocalStore> paying = v.life.stores().all().stream().filter(s -> s.id().equals(store) && !s.isForSale()
                && s.shop().covers(good.get().sector())).findFirst();
        int daily = daily(v, producer, good.get());
        if (paying.isEmpty() || daily < 1) return 0;
        seal.shrink(1);
        int days = DAYS_FROM + level.getRandom().nextInt(DAYS_TO - DAYS_FROM + 1);
        v.life.justice().forge(ShopService.today(v), player.getUUID(), paying.get().keeper(), store, producer, goodId,
                daily, days);
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.NEUTRAL, 1f, 0.9f);
        player.sendSystemMessage(Component.translatable("busybusiness.seal.signed", daily, PageData.goodName(goodId),
                Neighbours.nameOf(v, paying.get()), mc.getDisplayName()));
        // Whoever signs believes it; whoever looks on may not.
        Contraband.used(player, producer);
        ShopWorld.get(level).setDirty();
        return 1;
    }

    /** The producer hands over what the other store has paid for. */
    private static boolean collect(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, Villager mc) {
        boolean any = false;
        for (Justice.Forged f : v.life.justice().forged()) {
            if (!f.player().equals(player.getUUID()) || !f.producer().equals(mc.getUUID()) || f.waiting() <= 0) continue;
            int n = v.life.justice().takeForged(f, f.waiting());
            Oddfolk.give(player, new ItemStack(ShopService.item(f.good()), n));
            player.sendSystemMessage(Component.translatable("busybusiness.seal.collected", mc.getDisplayName(), n,
                    PageData.goodName(f.good())));
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
            ShopWorld.get(level).setDirty();
            any = true;
        }
        return any;
    }

    /** What waits goes to the player's shop in the village, if it fits; and what came to light is told. */
    static void tick(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        Justice justice = v.life.justice();
        for (Justice.Forged f : justice.forged()) {
            if (f.waiting() <= 0) continue;
            for (ShopWorld.ShopEntry s : world.shops.values()) {
                if (s.shop == null || !f.player().equals(s.owner) || !v.bell.equals(s.bell)) continue;
                int in = ShopService.deliverFromOutside(level, world, s, f.good(), f.waiting());
                if (in <= 0) continue;
                justice.takeForged(f, in);
                if (level.getServer().getPlayerList().getPlayer(f.player()) instanceof ServerPlayer p) {
                    p.sendSystemMessage(Component.translatable("busybusiness.seal.delivered", in, PageData.goodName(f.good())));
                }
                world.setDirty();
                break;
            }
        }
        for (Justice.Forged f : justice.takeFoundForged()) {
            if (!(level.getServer().getPlayerList().getPlayer(f.player()) instanceof ServerPlayer p)) continue;
            p.sendSystemMessage(f.paid() <= 0 ? Component.translatable("busybusiness.seal.fell_through", Regions.name(v))
                    : Component.translatable("busybusiness.seal.found", Regions.name(v), Money.format(f.paid()),
                    Money.format(justice.owed(f.player()).orElse(0L))));
        }
    }
}
