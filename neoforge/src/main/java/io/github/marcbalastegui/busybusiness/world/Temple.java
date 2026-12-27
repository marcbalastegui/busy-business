package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The temple and its priest (DESIGN.md 6, paso 8, point 5). Towns and cities raise one ({@link Town}); inside, a chant
 * is heard. The priest stands before the altar: he marries the player to a villager who thinks very well of them
 * (Marc, 17 Dec), for a few emeralds. The weddings, births and burials of the village go in its chronicle already.
 * <p>
 * The priest is not one of the villagers: like the estate's foreman, he is not saved, and stands there again when a
 * player comes near.
 */
public final class Temple {
    private Temple() {}

    public static final String PRIEST = BusyBusiness.MOD_ID + ":priest";
    public static final String COMMAND = BusyBusiness.MOD_ID + "_wed";
    /** What the wedding costs, in emeralds. */
    public static final int FEE = 5;
    /** Every how many ticks the temples are looked at, and those inside told that the choir sings. */
    public static final int EVERY = 40;
    private static final int NEAR = 64;

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !v.town.hasTemple() || !Presence.ready(level, v.town.priestSpot(), 1)) continue;
            if (level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), NEAR, false) == null) continue;
            // Out with a burial or a procession: nobody stands in for him.
            if (Rites.priest(level, v.bell).isEmpty() && Presence.only(priests(level, v), v.town.priestSpot()).isEmpty()) stand(level, v);
            chant(level, v);
        }
    }

    public static Optional<Villager> priestOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return Rites.priest(level, v.bell).or(() -> priests(level, v).stream().findFirst());
    }

    private static List<Villager> priests(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Villager.class, new AABB(v.town.priestSpot()).inflate(16),
                x -> x.isAlive() && x.getPersistentData().contains(PRIEST));
    }

    /** The priest stands before the altar, facing the pews. */
    public static Villager stand(ServerLevel level, ShopWorld.VillageEntry v) {
        Villager x = EntityType.VILLAGER.create(level);
        BlockPos at = v.town.priestSpot();
        x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.CLERIC).setLevel(5));
        x.setCustomName(Component.translatable("busybusiness.priest.name"));
        x.setNoAi(true);
        x.setInvulnerable(true);
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        // Looking down the aisle, to the door.
        BlockPos door = v.town.templeDoor();
        float yaw = (float) Math.toDegrees(Math.atan2(-(door.getX() - at.getX()), door.getZ() - at.getZ()));
        x.setYRot(yaw);
        x.setYHeadRot(yaw);
        x.setYBodyRot(yaw);
        x.getPersistentData().putLong(PRIEST, v.bell.asLong());
        level.addFreshEntity(x);
        return x;
    }

    /** The evening prayer of a devout village, in ticks of the day, and who is where. */
    private static final int PRAYER_FROM = 11000, PRAYER_UNTIL = 12000;

    private record Prayer(ServerLevel level, java.util.Map<UUID, BlockPos> places, BlockPos towards) {}

    private static final java.util.Map<BlockPos, Prayer> PRAYERS = new java.util.HashMap<>();

    /** Every tick: where they are devout the neighbours fill the temple every evening; without one, round the bell. */
    static void steer(ServerLevel level, ShopWorld world) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        boolean hour = time >= PRAYER_FROM && time < PRAYER_UNTIL;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            Prayer p = PRAYERS.get(v.bell);
            if (p != null && p.level != level) continue;
            if (!hour || v.life == null || !v.life.devout() || !level.isLoaded(v.bell) || Pillagers.occupied(v)
                    || Rites.now(v.bell).isPresent()) {
                if (p == null) continue;
                PRAYERS.remove(v.bell);
                p.places.keySet().forEach(id -> { if (level.getEntity(id) instanceof Villager mc) CustomerVisits.release(mc); });
                continue;
            }
            if (p == null) PRAYERS.put(v.bell, p = pray(level, v));
            for (var e : p.places.entrySet()) {
                if (!(level.getEntity(e.getKey()) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping() || mc.isPassenger()
                        || Parade.isIn(e.getKey())) continue;
                var brain = mc.getBrain();
                if (brain.isActive(net.minecraft.world.entity.schedule.Activity.PANIC) || brain.isActive(net.minecraft.world.entity.schedule.Activity.HIDE)
                        || brain.isActive(net.minecraft.world.entity.schedule.Activity.RAID)) continue;
                CustomerVisits.hold(mc, e.getValue(), p.towards);
                if (mc.blockPosition().closerThan(e.getValue(), 1.5)) Gestures.hold(level, mc, Gesture.PRAY);
            }
        }
    }

    private static Prayer pray(ServerLevel level, ShopWorld.VillageEntry v) {
        boolean temple = v.town.hasTemple() && level.isLoaded(v.town.priestSpot());
        List<BlockPos> spots = new java.util.ArrayList<>();
        if (temple) {
            spots.addAll(v.town.pews());
        } else {
            for (int r = 2; r <= 3; r++) {
                for (BlockPos at : BlockPos.betweenClosed(v.bell.offset(-r, 0, -r), v.bell.offset(r, 0, r))) {
                    if (Math.max(Math.abs(at.getX() - v.bell.getX()), Math.abs(at.getZ() - v.bell.getZ())) != r || (at.getX() + at.getZ()) % 2 != 0) continue;
                    BlockPos s = CustomerVisits.standable(level, at.immutable());
                    if (s != null) spots.add(s);
                }
            }
        }
        java.util.Map<UUID, BlockPos> out = new java.util.HashMap<>();
        for (var x : v.life.people()) {
            if (out.size() >= spots.size()) break;
            if (x.isChild() || !(level.getEntity(x.id()) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping()
                    || mc.isPassenger() || StaffService.hasTag(mc)) continue;
            out.put(x.id(), spots.get(out.size()));
        }
        return new Prayer(level, out, temple ? v.town.priestSpot().above() : v.bell);
    }

    /** How many are at the evening prayer now (for the game tests). */
    public static int praying(ShopWorld.VillageEntry v) {
        Prayer p = PRAYERS.get(v.bell);
        return p == null ? 0 : p.places.size();
    }

    /** Whoever is inside hears the choir: their side sings it, and lets it die away when this stops coming. */
    private static void chant(ServerLevel level, ShopWorld.VillageEntry v) {
        var payload = new io.github.marcbalastegui.busybusiness.network.ChoirPayload(v.town.priestSpot());
        for (ServerPlayer p : listeners(level, v)) {
            // Only to a real player whose game has the mod: a test player has no such channel.
            if (p.connection != null && p.connection.hasChannel(payload.type())) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    /** The players inside the temple. */
    public static List<ServerPlayer> listeners(ServerLevel level, ShopWorld.VillageEntry v) {
        var inside = v.town.templeInside();
        return level.players().stream().filter(p -> inside.isInside(p.blockPosition())).toList();
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(PRIEST)) event.setCanceled(true);
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(PRIEST)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(target.getPersistentData().getLong(PRIEST)));
        if (v == null || v.life == null) return;
        Component name = target.getCustomName();
        if (Rites.now(v.bell).isPresent()) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.priest.busy"));
            return;
        }
        Optional<UUID> spouse = v.life.spouseOf(player.getUUID());
        if (spouse.isPresent()) {
            player.sendSystemMessage(Component.translatable("busybusiness.errand.says", name,
                    Component.translatable("busybusiness.priest.married", nameOf(v, spouse.get()))));
            return;
        }
        List<UUID> suitors = v.life.suitors(player.getUUID());
        if (suitors.isEmpty()) {
            player.sendSystemMessage(Component.translatable("busybusiness.errand.says", name,
                    Component.translatable("busybusiness.priest.nobody")));
            return;
        }
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", name,
                Component.translatable("busybusiness.priest.who", FEE)));
        MutableComponent line = Component.literal(" ");
        for (UUID s : suitors.subList(0, Math.min(5, suitors.size()))) {
            Component text = Component.literal(nameOf(v, s));
            line.append(Component.literal("[").append(text).append("] ").withStyle(st -> st.withColor(ChatFormatting.GOLD)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + v.bell.asLong() + " " + s))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            Component.translatable("busybusiness.priest.marry", text)))));
        }
        player.sendSystemMessage(line);
    }

    private static String nameOf(ShopWorld.VillageEntry v, UUID person) {
        return v.life.people().stream().filter(p -> p.id().equals(person)).map(p -> p.name()).findFirst().orElse("?");
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("person", StringArgumentType.word())
                                .executes(ctx -> wed(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"),
                                        UUID.fromString(StringArgumentType.getString(ctx, "person")))))));
    }

    /** The wedding: the player pays the priest, and the bells ring. Public for the tests. */
    public static int wed(ServerPlayer player, long bell, UUID person) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(bell));
        if (v == null || v.life == null) return 0;
        Optional<Villager> priest = priestOf(level, v);
        if (priest.isEmpty() || priest.get().distanceTo(player) > 8) return 0;
        if (player.getInventory().countItem(Items.EMERALD) < FEE && !player.getAbilities().instabuild) {
            player.displayClientMessage(Component.translatable("busybusiness.estate.no_money", FEE), true);
            return 0;
        }
        if (!v.life.marry(ShopService.today(v), player.getUUID(), person)) return 0;
        int left = player.getAbilities().instabuild ? 0 : FEE;
        for (var s : player.getInventory().items) {
            if (left <= 0) break;
            if (!s.is(Items.EMERALD)) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        v.village.addToTreasury(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(FEE));
        Component says = Component.translatable("busybusiness.errand.says", priest.get().getCustomName(),
                Component.translatable("busybusiness.priest.wedded", player.getDisplayName(), nameOf(v, person)));
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 32)) p.sendSystemMessage(says);
        }
        level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 1f);
        level.playSound(null, priest.get().blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 1f);
        world.setDirty();
        return 1;
    }
}
