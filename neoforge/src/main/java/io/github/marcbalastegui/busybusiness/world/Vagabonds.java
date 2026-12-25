package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.Vagrants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The vagrants in the world (DESIGN.md 6, paso 8): each has a straw bed in some corner of the village, stands on it
 * by day and sleeps at night. Fed on three days and with a free bed in the village, they are a neighbour again; now
 * and then they give something they found. The core decides who falls and who steals ({@link Vagrants}).
 */
public final class Vagabonds {
    private Vagabonds() {}

    public static final String COMMAND = BusyBusiness.MOD_ID + "_vagrant";
    private static final double SEEN = 96;
    /** Chance that they give something they found, when fed; and what a neighbour again thinks of who helped. */
    private static final double FINDS = 0.5, THANKS = 25;
    private static final List<Item> FOUND = List.of(Items.STRING, Items.IRON_NUGGET, Items.LEATHER, Items.FEATHER,
            Items.GLASS_BOTTLE, Items.GOLD_NUGGET, Items.COAL, Items.BOOK, Items.COMPASS, Items.EMERALD);

    static void tick(ServerLevel level, ShopWorld world) {
        Set<String> alive = new HashSet<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null) continue;
            for (Vagrants.Vagrant x : v.life.vagrants().all()) {
                alive.add(x.id().toString());
                // Not while the neighbour they were is still in the world.
                if (v.moves.containsKey(x.id()) || !level.isLoaded(v.bell)
                        || !Oddfolk.playerNear(level, v.bell, SEEN)) continue;
                look(level, world, v, x);
            }
        }
        for (Map.Entry<String, Long> e : List.copyOf(world.odd.mats.entrySet())) {
            if (alive.contains(e.getKey()) || Travellers.sleepsHere(e.getKey()) || !level.isLoaded(BlockPos.of(e.getValue()))) continue;
            clear(level, world, UUID.fromString(e.getKey()));
        }
    }

    /** Their bed is there, and they on it: standing by day, asleep at night. */
    private static void look(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Vagrants.Vagrant x) {
        Long at = world.odd.mats.get(x.id().toString());
        BlockPos foot = at == null ? null : BlockPos.of(at);
        if (foot != null && !Presence.ready(level, foot)) return;
        Optional<BlockPos> head = foot == null ? Optional.empty()
                : Oddfolk.head(level, ModContent.STRAW_BED.get(), foot);
        if (head.isEmpty()) {
            // Never had one, or somebody took it away: they find another corner.
            for (int i = 0; i < 4 && head.isEmpty(); i++) {
                foot = Dealer.alley(level, v, x.id().getLeastSignificantBits() + i).orElse(null);
                if (foot != null) head = Oddfolk.lay(level, ModContent.STRAW_BED.get(), foot);
            }
            if (head.isEmpty()) return;
            world.odd.mats.put(x.id().toString(), foot.asLong());
            world.setDirty();
        }
        Entity there = level.getEntity(x.id());
        if (there != null && !Oddfolk.is(there, "vagrant")) return;
        Villager mc = there != null ? (Villager) there : Oddfolk.stand(level, x.id(), "vagrant",
                Component.translatable("busybusiness.vagrant.name", x.name()),
                foot.getX() + 0.5, foot.getY() + 0.25, foot.getZ() + 0.5);
        boolean asleep = Keys.isNight(level) && !x.surly(); // the surly one is up to something
        Oddfolk.sleep(mc, head.get(), asleep);
        if (!asleep) {
            mc.setPos(foot.getX() + 0.5, foot.getY() + 0.25, foot.getZ() + 0.5);
            Oddfolk.watch(level, mc, 12);
        }
    }

    private static void clear(ServerLevel level, ShopWorld world, UUID id) {
        Long at = world.odd.mats.remove(id.toString());
        if (at != null) Oddfolk.pickUp(level, ModContent.STRAW_BED.get(), BlockPos.of(at));
        Entity e = level.getEntity(id);
        if (Oddfolk.is(e, "vagrant")) Oddfolk.vanish(level, e);
        world.setDirty();
    }

    private static Optional<ShopWorld.VillageEntry> villageOf(ServerLevel level, UUID id) {
        return ShopWorld.get(level).villages.values().stream()
                .filter(v -> v.life != null && v.life.vagrants().get(id).isPresent()).findFirst();
    }

    // ---------------------------------------------------------------- with the player

    static void talk(ServerLevel level, ServerPlayer player, Entity target) {
        if (Woods.talk(level, player, target)) return;
        UUID id = target.getUUID();
        ShopWorld.VillageEntry v = villageOf(level, id).orElse(null);
        if (v == null) return;
        if (player.getMainHandItem().is(ModContent.EXCLUSIVE_MAGNIFIER.get()) && v.life.justice().isThief(id)) {
            Crimes.catchThief(level, player, v, (Villager) target);
            v.life.vagrants().remove(id);
            clear(level, ShopWorld.get(level), id);
            player.sendSystemMessage(Component.translatable("busybusiness.vagrant.driven_out"));
            return;
        }
        Vagrants.Vagrant x = v.life.vagrants().get(id).orElseThrow();
        Component name = target.getDisplayName();
        if (Hikers.foodOf(player.getMainHandItem()).isPresent()) {
            feed(level, player, v, x, name);
            return;
        }
        if (x.surly()) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.surly"));
            return;
        }
        Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.story."
                + x.cause().name().toLowerCase(Locale.ROOT)));
        if (!x.trusts()) {
            player.sendSystemMessage(Component.translatable("busybusiness.vagrant.hungry", x.meals(), Vagrants.MEALS));
        } else if (!v.life.freeBed()) {
            player.sendSystemMessage(Component.translatable("busybusiness.vagrant.no_bed"));
        } else {
            Oddfolk.options(player, List.of(Oddfolk.option(COMMAND + " " + id,
                    Component.translatable("busybusiness.vagrant.offer"),
                    Component.translatable("busybusiness.vagrant.offer.hint"))));
        }
    }

    private static void feed(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Vagrants.Vagrant x,
                             Component name) {
        if (!v.life.vagrants().feed(ShopService.today(v), x.id())) {
            Oddfolk.say(player, name, Component.translatable(x.surly() ? "busybusiness.vagrant.refuses"
                    : "busybusiness.vagrant.enough"));
            return;
        }
        player.getMainHandItem().consume(1, player);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 1f, 1f);
        int meals = v.life.vagrants().get(x.id()).map(Vagrants.Vagrant::meals).orElse(0);
        Oddfolk.say(player, name, Component.translatable(meals < Vagrants.MEALS ? "busybusiness.vagrant.thanks"
                : "busybusiness.vagrant.trusts", meals, Vagrants.MEALS));
        if (level.getRandom().nextDouble() < FINDS) {
            ItemStack found = new ItemStack(FOUND.get(level.getRandom().nextInt(FOUND.size())));
            Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.found", found.getHoverName()));
            Oddfolk.give(player, found);
        }
        ShopWorld.get(level).setDirty();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("who", StringArgumentType.word())
                .executes(ctx -> house(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "who")))));
    }

    /** They take the free bed and are a neighbour again. Public for the game tests. */
    public static int house(ServerPlayer player, String who) {
        ServerLevel level = player.serverLevel();
        UUID id;
        try {
            id = UUID.fromString(who);
        } catch (IllegalArgumentException e) {
            return 0;
        }
        Optional<Integer> wild = Woods.choose(player, id);
        if (wild.isPresent()) return wild.get();
        ShopWorld.VillageEntry v = villageOf(level, id).orElse(null);
        Entity e = level.getEntity(id);
        if (v == null || e == null || e.distanceTo(player) > 8 || !v.life.house(ShopService.today(v), id)) return 0;
        BlockPos at = e.blockPosition();
        e.discard(); // first: the neighbour has the same id
        clear(level, ShopWorld.get(level), id);
        Villager mc = Lives.create(level, id, at);
        // If they cannot be put there now, they arrive walking, as any newcomer.
        if (mc == null) v.moves.put(id, new Lives.Move(Lives.Move.Kind.ARRIVE, ShopService.today(v)));
        v.life.standing().touch(player.getUUID(), id, THANKS);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5,
                12, 0.4, 0.6, 0.4, 0);
        player.sendSystemMessage(Component.translatable("busybusiness.vagrant.housed",
                v.life.person(id).map(Person::name).orElse("?")));
        return 1;
    }

    /** For trying it out ({@code /busybusiness vagrant}): somebody who lives alone loses everything now. */
    public static Optional<UUID> make(ServerLevel level, ShopWorld.VillageEntry v, boolean surly) {
        int today = ShopService.today(v);
        for (Person p : List.copyOf(v.life.people())) {
            if (p.isChild() || p.partner() != null || v.steady.contains(p.id()) || v.life.stores().of(p.id()).isPresent()
                    || v.life.government().isMayor(p.id()) || v.village.villager(p.id()).isEmpty()
                    || Vagrants.surly(p.id()) != surly) continue;
            String name = p.name();
            v.life.fall(today, p.id(), Vagrants.Cause.BROKE);
            Lives.record(v, List.of(new LifeEvent(today, LifeEvent.Kind.HOMELESS, p.id(), name, null, null)), today);
            ShopWorld.get(level).setDirty();
            return Optional.of(p.id());
        }
        return Optional.empty();
    }
}
