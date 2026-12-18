package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import io.github.marcbalastegui.busybusiness.core.crime.Justice;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.network.CrimePayload;
import io.github.marcbalastegui.busybusiness.network.ThievesPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Crime and punishment in the game (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec): the core decides what follows
 * ({@link Justice}); here the game says what the player did, who saw it, and carries out the verdict. Fines are paid
 * from the emeralds the player carries and then from their company's account; without enough, the cells. Grave crimes
 * empty the pockets, which come back on leaving or on paying the mayor. Who breaks out is wanted: the golems go for
 * them until they pay the fine twice over to the mayor.
 * <p>
 * Also the thieves among the villagers: hooded on the night after they stole, and caught with the exclusive magnifier;
 * and the cheating suppliers, caught the same way.
 */
public final class Crimes {
    private Crimes() {}

    /** Off in the game tests that do not test this, so that what they do does not land anybody in the cells. */
    public static boolean automatic = true;

    /** How long the mark "they saw you" stays on the screen, in ticks. */
    private static final int SEEN_TICKS = 100;
    /** How often the jailed and the wanted are looked after, in ticks. */
    private static final int EVERY = 10;
    /** How near the golems come for the wanted. */
    private static final double GOLEMS_REACH = 32;
    /** A player hitting the same villager again within this many ticks does not count twice. */
    private static final int ASSAULT_GAP = 100;

    /** A player in the cells (or whose things the village keeps until they pay). Saved with the world. */
    public static final class Record {
        public BlockPos bell;
        public boolean jailed;
        public int ticksLeft;
        public long fine;
        public ListTag items = new ListTag();

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("bell", bell.asLong());
            t.putBoolean("jailed", jailed);
            t.putInt("ticksLeft", ticksLeft);
            t.putLong("fine", fine);
            t.put("items", items);
            return t;
        }

        static Record load(CompoundTag t) {
            Record r = new Record();
            r.bell = BlockPos.of(t.getLong("bell"));
            r.jailed = t.getBoolean("jailed");
            r.ticksLeft = t.getInt("ticksLeft");
            r.fine = t.getLong("fine");
            r.items = t.getList("items", Tag.TAG_COMPOUND);
            return r;
        }
    }

    public static CompoundTag save(Map<UUID, Record> records) {
        CompoundTag t = new CompoundTag();
        records.forEach((id, r) -> t.put(id.toString(), r.save()));
        return t;
    }

    public static void load(CompoundTag t, Map<UUID, Record> into) {
        for (String k : t.getAllKeys()) into.put(UUID.fromString(k), Record.load(t.getCompound(k)));
    }

    /** A chest or barrel the player has open, and what was in it. */
    private record Peek(BlockPos pos, ShopWorld.VillageEntry v, Map<String, Integer> before) {}

    private static final Map<UUID, Peek> PEEKS = new HashMap<>();
    private static final Map<UUID, Long> SEEN_UNTIL = new HashMap<>();
    private static final Map<String, Long> LAST_HIT = new HashMap<>();
    private static final Map<UUID, CrimePayload> SENT = new HashMap<>();

    // ---------------------------------------------------------------- what the player does

    /** Breaking a house of the village (not one's own land, nor the fields). */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!counts(player) || isJailed(level, player)) return;
        BlockPos pos = event.getPos();
        if (event.getState().is(ModContent.EVIDENCE_CHEST.get())) {
            village(level, pos).ifPresent(v -> report(level, player, v, Crime.GRAVE, 0));
            return;
        }
        if (!isBuildingBlock(event.getState())) return;
        Optional<ShopWorld.VillageEntry> creepy = village(level, pos).filter(v -> v.town.isCreepy(pos));
        if (creepy.isPresent()) {
            // His house is watched from inside: to break it is always heard, while he lives there.
            if (!CreepyMan.isGone(level, creepy.get())) caught(level, player, creepy.get(), Crime.BREAK_IN);
            return;
        }
        village(level, pos).filter(v -> isHouse(level, v, pos) && !ownLand(v, player, pos))
                .ifPresent(v -> report(level, player, v, Crime.BREAK_IN, 0));
    }

    /** Opening a chest or barrel of a house: what is missing when it is closed was stolen. */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        if (bail(level, player, pos)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (event.getHand() == InteractionHand.MAIN_HAND && level.getBlockState(pos).is(ModContent.EVIDENCE_CHEST.get())) {
            openEvidence(level, player, pos);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!counts(player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        var be = level.getBlockEntity(pos);
        if (!(be instanceof ChestBlockEntity) && !(be instanceof BarrelBlockEntity)) return;
        village(level, pos).filter(v -> isHouse(level, v, pos) && !ownLand(v, player, pos))
                .ifPresent(v -> PEEKS.put(player.getUUID(), new Peek(pos.immutable(), v, contents(level, pos))));
    }

    public static void onCloseContainer(PlayerContainerEvent.Close event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Peek peek = PEEKS.remove(player.getUUID());
        if (peek == null) return;
        ServerLevel level = player.serverLevel();
        Map<String, Integer> after = contents(level, peek.pos());
        long worth = 0;
        boolean took = false;
        for (var e : peek.before().entrySet()) {
            int missing = e.getValue() - after.getOrDefault(e.getKey(), 0);
            if (missing <= 0) continue;
            took = true;
            if (BusyBusiness.CATALOG.goods().stream().anyMatch(g -> g.id().equals(e.getKey()))) {
                worth += missing * peek.v().village.fairPrice(e.getKey());
            }
        }
        if (took) report(level, player, peek.v(), Crime.THEFT, worth);
    }

    /** Hurting a villager; a child is grave. A blow that kills is left to {@link #onDeath}. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer caught && event.getSource().getEntity() instanceof IronGolem
                && caught.level() instanceof ServerLevel golemLevel && arrest(golemLevel, caught)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof Villager mc) || !(mc.level() instanceof ServerLevel level)
                || !(event.getSource().getEntity() instanceof ServerPlayer player) || !counts(player)) return;
        if (event.getAmount() >= mc.getHealth()) return;
        String key = player.getUUID() + "/" + mc.getUUID();
        Long last = LAST_HIT.get(key);
        if (last != null && level.getGameTime() - last < ASSAULT_GAP) return;
        LAST_HIT.put(key, level.getGameTime());
        Reputation.villageOf(level, mc.getUUID()).or(() -> village(level, mc.blockPosition()))
                .ifPresent(v -> report(level, player, v, mc.isBaby() ? Crime.GRAVE : Crime.ASSAULT, 0));
    }

    /** Killing somebody is grave. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager mc) || !(mc.level() instanceof ServerLevel level)
                || !(event.getSource().getEntity() instanceof ServerPlayer player) || !counts(player)) return;
        Reputation.villageOf(level, mc.getUUID()).or(() -> village(level, mc.blockPosition()))
                .ifPresent(v -> report(level, player, v, Crime.GRAVE, 0));
    }

    static boolean counts(ServerPlayer player) {
        return automatic && !player.isCreative() && !player.isSpectator();
    }

    // ---------------------------------------------------------------- who saw it, and what follows

    /** The player did this here: who saw it decides what follows. Public for the game tests. */
    public static Justice.Verdict report(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Crime crime,
                                         long stolen) {
        return report(level, player, v, crime, stolen, null);
    }

    /** The same, with somebody who did not notice (whose key was taken from behind). */
    static Justice.Verdict report(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Crime crime,
                                  long stolen, UUID unaware) {
        List<UUID> witnesses = new ArrayList<>(witnesses(level, player, v));
        if (unaware != null) witnesses.remove(unaware);
        List<IronGolem> golems = golemsThatSaw(level, player);
        boolean golem = !golems.isEmpty();
        return follow(level, player, v, crime, stolen, witnesses, golems, golem);
    }

    /** Somebody caught the player at it, whoever else saw it (the beerman and his dice). */
    static Justice.Verdict caught(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Crime crime) {
        return follow(level, player, v, crime, 0, witnesses(level, player, v), golemsThatSaw(level, player), true);
    }

    private static Justice.Verdict follow(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Crime crime,
                                          long stolen, List<UUID> witnesses, List<IronGolem> golems, boolean golem) {
        Justice justice = v.life.justice();
        Justice.Verdict verdict = justice.report(ShopService.today(v), player.getUUID(), crime, stolen, witnesses, golem);
        if (verdict.outcome() == Justice.Outcome.UNSEEN) return verdict;
        SEEN_UNTIL.put(player.getUUID(), level.getGameTime() + SEEN_TICKS);
        seen(level, player, witnesses, golems);
        player.sendSystemMessage(Component.translatable("busybusiness.crime.seen",
                Component.translatable("busybusiness.crime.kind." + crime.name().toLowerCase(java.util.Locale.ROOT))));
        if (crime == Crime.CONTRABAND) Contraband.seize(player);
        if (verdict.outcome() == Justice.Outcome.FINE && pay(level, player, v, verdict.fine(), "crime.entry.fine")) {
            justice.finePaid(verdict.fine());
            player.sendSystemMessage(Component.translatable("busybusiness.crime.fined", Money.format(verdict.fine())));
        } else if (crime.isMinor()) {
            // A small thing: without money for it, a scolding, never the cells.
            player.sendSystemMessage(Component.translatable("busybusiness.crime.let_off"));
        } else {
            jail(level, player, v, verdict.fine(), verdict.confiscate());
        }
        ShopWorld.get(level).setDirty();
        update(level, player);
        return verdict;
    }

    /** Grown-ups of the village who are awake and can see the player, at 16 blocks by day and 8 in the dark. */
    static List<UUID> witnesses(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        double sight = sight(level, player);
        List<UUID> out = new ArrayList<>();
        for (Villager mc : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(sight))) {
            if (mc.isBaby() || mc.isSleeping() || Contraband.isAsleep(mc) || mc.distanceTo(player) > sight || !mc.hasLineOfSight(player)) continue;
            if (v.life.person(mc.getUUID()).isPresent()) out.add(mc.getUUID());
        }
        return out;
    }

    private static List<IronGolem> golemsThatSaw(ServerLevel level, ServerPlayer player) {
        double sight = sight(level, player);
        return level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(sight)).stream()
                .filter(g -> !Contraband.isAsleep(g) && g.distanceTo(player) <= sight && g.hasLineOfSight(player)).toList();
    }

    /** Chance that a villager who saw it whistles (proposal of Claude). */
    private static final double WHISTLE = 0.35;

    /**
     * Tells the player where they were seen from (the marks round the crosshair and the thump, on their side), and
     * now and then one who saw it whistles: two notes going up (Marc, 17 Dec).
     */
    private static void seen(ServerLevel level, ServerPlayer player, List<UUID> witnesses, List<IronGolem> golems) {
        List<net.minecraft.world.phys.Vec3> from = new ArrayList<>();
        Villager whistler = null;
        for (UUID id : witnesses) {
            if (level.getEntity(id) instanceof Villager mc) {
                from.add(mc.getEyePosition());
                if (whistler == null) whistler = mc;
            }
        }
        golems.forEach(g -> from.add(g.getEyePosition()));
        var payload = new io.github.marcbalastegui.busybusiness.network.SeenPayload(from);
        if (player.connection != null && player.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
        if (whistler != null && level.getRandom().nextDouble() < WHISTLE) {
            BlockPos at = whistler.blockPosition();
            level.playSound(null, at, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.NEUTRAL, 1.2f, 1.4f);
            var server = level.getServer();
            server.tell(new net.minecraft.server.TickTask(server.getTickCount() + 4, () ->
                    level.playSound(null, at, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.NEUTRAL, 1.2f, 1.9f)));
        }
    }

    private static double sight(ServerLevel level, ServerPlayer player) {
        var t = BusyBusiness.CRIME;
        double sight = level.getMaxLocalRawBrightness(player.blockPosition()) < 8 ? t.sightDark() : t.sightDay();
        return Keys.isNight(level) && Contraband.wearsCloak(player) ? sight / 2 : sight;
    }

    /** Pays from the emeralds carried, then from the company's account in this village. */
    private static boolean pay(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, long cents, String concept) {
        int carried = player.getInventory().countItem(Items.EMERALD);
        long whole = (cents + Money.SCALE - 1) / Money.SCALE;
        if (carried >= whole) {
            takeEmeralds(player, (int) whole);
            return true;
        }
        long rest = cents - carried * Money.SCALE;
        Optional<UUID> company = v.agency == null ? Optional.empty()
                : v.agency.companyOf(player.getUUID()).map(c -> c.id());
        if (company.isPresent() && v.bank.account(company.get()).isPresent()
                && v.bank.pay(company.get(), ShopService.today(v), Concept.of(concept), rest)) {
            takeEmeralds(player, carried);
            return true;
        }
        return false;
    }

    private static void takeEmeralds(ServerPlayer player, int n) {
        var inv = player.getInventory();
        int left = n;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(Items.EMERALD)) continue;
            int take = Math.min(left, s.getCount());
            s.shrink(take);
            left -= take;
        }
        inv.setChanged();
    }

    // ---------------------------------------------------------------- the cells

    private static void jail(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, long fine,
                             boolean confiscate) {
        ShopWorld world = ShopWorld.get(level);
        Record r = world.crimes.computeIfAbsent(player.getUUID(), k -> new Record());
        r.bell = v.bell;
        r.fine = fine;
        Contraband.seize(player); // they are searched, and nothing illegal is given back
        if (confiscate) {
            var inv = player.getInventory();
            boolean spared = false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                // One lined sash, and what is in it, is never found (DESIGN.md 6, "Delitos", Marc 17 Dec).
                if (s.isEmpty()) continue;
                if (!spared && s.is(ModContent.LINED_SASH.get())) {
                    spared = true;
                    continue;
                }
                r.items.add(s.save(level.registryAccess()));
                inv.setItem(i, ItemStack.EMPTY);
            }
            player.sendSystemMessage(Component.translatable("busybusiness.crime.confiscated"));
        }
        if (!v.town.hasCell()) {
            // No cells yet: wanted until they pay.
            r.jailed = false;
            v.life.justice().escaped(ShopService.today(v), player.getUUID(), fine);
            player.sendSystemMessage(Component.translatable("busybusiness.crime.no_cell",
                    Money.format(v.life.justice().owed(player.getUUID()).orElse(fine))));
            return;
        }
        r.jailed = true;
        r.ticksLeft = BusyBusiness.CRIME.jailSeconds() * 20;
        Town.rebar(level, v);
        BlockPos in = v.town.cellInside();
        player.stopRiding();
        player.teleportTo(level, in.getX() + 0.5, in.getY(), in.getZ() + 0.5, player.getYRot(), player.getXRot());
        calm(level, player); // in the cells the debt is being paid: nobody goes for them there
        player.sendSystemMessage(Component.translatable("busybusiness.crime.jailed",
                BusyBusiness.CRIME.jailSeconds() / 60, Money.format(BusyBusiness.CRIME.bail())));
    }

    /**
     * The golems are the police (DESIGN.md 6, "Delitos"): a wanted player a golem reaches is taken to the cells of
     * the village that wants them, not killed. Without cells there, the blow lands as usual.
     */
    static boolean arrest(ServerLevel level, ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || isJailed(level, player) || Contraband.hasPass(player)) return false;
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null || !v.town.hasCell() || !v.life.justice().isWanted(player.getUUID())
                    || !player.blockPosition().closerThan(v.bell, ShopService.VILLAGE_RADIUS + GOLEMS_REACH)) continue;
            long owed = v.life.justice().owed(player.getUUID()).orElse(0L);
            v.life.justice().settled(player.getUUID());
            player.sendSystemMessage(Component.translatable("busybusiness.crime.arrested"));
            jail(level, player, v, owed, false);
            ShopWorld.get(level).setDirty();
            update(level, player);
            return true;
        }
        return false;
    }

    public static boolean isJailed(ServerLevel level, ServerPlayer player) {
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        return r != null && r.jailed;
    }

    /** Test hook: the player clicks the bail sign of their cell. */
    public static boolean useBailSign(ServerLevel level, ServerPlayer player) {
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        ShopWorld.VillageEntry v = r == null ? null : ShopWorld.get(level).villages.get(r.bell);
        return v != null && v.town.hasCell() && bail(level, player, v.town.bailSign());
    }

    /** Test hook: whether a prisoner is still in the cell (and if not, they escaped). */
    public static void checkPrisoner(ServerLevel level, ServerPlayer player) {
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        ShopWorld.VillageEntry v = r == null ? null : ShopWorld.get(level).villages.get(r.bell);
        if (r != null && r.jailed && v != null && v.town.hasCell() && !v.town.inCell(player.position())) {
            escape(level, player, v, r);
        }
    }

    /** Test hook: the wanted player pays the mayor. */
    public static boolean payMayor(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        return v.life.justice().isWanted(player.getUUID()) && settle(level, player, v);
    }

    /** The bail sign in the cell: pays and lets them out. */
    private static boolean bail(ServerLevel level, ServerPlayer player, BlockPos pos) {
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        if (r == null || !r.jailed) return false;
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(r.bell);
        if (v == null || !v.town.hasCell() || !v.town.bailSign().equals(pos)) return false;
        long bail = BusyBusiness.CRIME.bail();
        if (!pay(level, player, v, bail, "crime.entry.bail")) {
            player.sendSystemMessage(Component.translatable("busybusiness.crime.no_money", Money.format(bail)));
            return true;
        }
        v.life.justice().finePaid(bail);
        release(level, player, v, "busybusiness.crime.bailed");
        return true;
    }

    private static void release(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, String why) {
        ShopWorld world = ShopWorld.get(level);
        Record r = world.crimes.get(player.getUUID());
        if (v.town.hasCell()) {
            BlockPos out = v.town.cellOutside();
            player.teleportTo(level, out.getX() + 0.5, out.getY(), out.getZ() + 0.5, player.getYRot(), player.getXRot());
        }
        player.sendSystemMessage(Component.translatable(why));
        if (r != null) handOver(level, player, v, r);
        world.setDirty();
        update(level, player);
    }

    /**
     * Free of the village: what it took waits in the town hall's evidence chest (Daemon Designer's proposal, approved
     * by Marc on 17 Dec), or comes straight back where there is none.
     */
    private static void handOver(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Record r) {
        r.jailed = false;
        if (r.items.isEmpty()) {
            ShopWorld.get(level).crimes.remove(player.getUUID());
        } else if (v.town.hasHall()) {
            player.sendSystemMessage(Component.translatable("busybusiness.crime.at_chest"));
        } else {
            ShopWorld.get(level).crimes.remove(player.getUUID());
            giveBack(level, player, r);
        }
    }

    /** The evidence chest: gives back what the village kept, once paid. Public for the game tests. */
    public static boolean openEvidence(ServerLevel level, ServerPlayer player, BlockPos pos) {
        Optional<ShopWorld.VillageEntry> v = village(level, pos);
        if (v.isEmpty()) return false;
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        if (r == null || !r.bell.equals(v.get().bell) || r.items.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.crime.chest_nothing"), true);
            return false;
        }
        if (r.jailed || v.get().life.justice().isWanted(player.getUUID())) {
            player.displayClientMessage(Component.translatable("busybusiness.crime.chest_pay_first"), true);
            return false;
        }
        ShopWorld.get(level).crimes.remove(player.getUUID());
        giveBack(level, player, r);
        ShopWorld.get(level).setDirty();
        return true;
    }

    private static void giveBack(ServerLevel level, ServerPlayer player, Record r) {
        if (r.items.isEmpty()) return;
        for (Tag t : r.items) {
            ItemStack.parse(level.registryAccess(), t).ifPresent(s -> {
                if (!player.getInventory().add(s)) player.drop(s, false);
            });
        }
        r.items = new ListTag();
        player.sendSystemMessage(Component.translatable("busybusiness.crime.returned"));
    }

    /** Every tick: time in the cells goes by, a prisoner out of the cell has escaped, the golems go for the wanted. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) return;
        ShopWorld world = ShopWorld.get(level);
        Record r = world.crimes.get(player.getUUID());
        if (r != null && r.jailed) {
            r.ticksLeft--;
            ShopWorld.VillageEntry v = world.villages.get(r.bell);
            if (v == null || v.life == null || !v.town.hasCell()) {
                world.crimes.remove(player.getUUID());
            } else if (r.ticksLeft <= 0) {
                release(level, player, v, "busybusiness.crime.served");
            } else if (player.tickCount % EVERY == 0 && !v.town.inCell(player.position())) {
                escape(level, player, v, r);
            }
        }
        if (player.tickCount % 20 != 0) return;
        if (!player.isCreative() && !player.isSpectator() && !Contraband.hasPass(player)) {
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                if (v.life == null || !v.life.justice().isWanted(player.getUUID())
                        || !player.blockPosition().closerThan(v.bell, ShopService.VILLAGE_RADIUS)) continue;
                for (IronGolem g : level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(GOLEMS_REACH))) {
                    g.setPersistentAngerTarget(player.getUUID());
                    g.startPersistentAngerTimer();
                    g.setTarget(player);
                }
            }
        }
        update(level, player);
    }

    private static void escape(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Record r) {
        r.jailed = false;
        v.life.justice().escaped(ShopService.today(v), player.getUUID(), r.fine);
        if (r.items.isEmpty()) ShopWorld.get(level).crimes.remove(player.getUUID());
        player.sendSystemMessage(Component.translatable("busybusiness.crime.escaped",
                Money.format(v.life.justice().owed(player.getUUID()).orElse(0L))));
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2f, 1f);
        ShopWorld.get(level).setDirty();
    }

    // ---------------------------------------------------------------- villagers: the mayor, thieves and cheats

    /**
     * The wanted pay what they owe to the mayor. With the exclusive magnifier in hand, a thief gives back what they
     * took and a cheating supplier loses the contracts and returns what they charged for goods they kept.
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getTarget() instanceof IronGolem golem
                && event.getLevel() instanceof ServerLevel golemLevel && event.getEntity() instanceof ServerPlayer payer) {
            if (payGolem(golemLevel, payer, golem)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Villager mc)
                || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || mc.isBaby()) return;
        Optional<ShopWorld.VillageEntry> found = Reputation.villageOf(level, mc.getUUID());
        if (found.isEmpty()) return;
        ShopWorld.VillageEntry v = found.get();
        boolean handled = false;
        if (TownHallService.isMayor(mc) && v.life.justice().isWanted(player.getUUID())) {
            if (Guardians.hasCommander(level, v)) {
                player.displayClientMessage(Component.translatable("busybusiness.commander.go_to_him"), true);
                handled = true;
            } else {
                handled = settle(level, player, v);
            }
        } else if (player.getMainHandItem().is(ModContent.EXCLUSIVE_MAGNIFIER.get())) {
            handled = catchThief(level, player, v, mc) | catchCheat(level, player, v, mc);
        }
        if (handled) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * The wanted can pay a golem what they owe, since the golems are on them and the mayor is far (Marc, 17 Dec): the
     * golem takes it to the mayor. Public for the game tests.
     */
    public static boolean payGolem(ServerLevel level, ServerPlayer player, IronGolem golem) {
        Optional<ShopWorld.VillageEntry> v = ShopWorld.get(level).villages.values().stream()
                .filter(x -> x.life != null && x.life.justice().isWanted(player.getUUID())
                        && x.bell.closerThan(golem.blockPosition(), ShopService.VILLAGE_RADIUS + 32))
                .findFirst();
        if (v.isEmpty()) return false;
        settle(level, player, v.get());
        if (!v.get().life.justice().isWanted(player.getUUID())) {
            player.sendSystemMessage(Component.translatable("busybusiness.crime.golem_paid"));
        }
        return true;
    }

    /** The golems of the village stop going for this player. */
    static void calm(ServerLevel level, ServerPlayer player) {
        for (IronGolem g : level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(GOLEMS_REACH * 2))) {
            if (player.getUUID().equals(g.getPersistentAngerTarget()) || g.getTarget() == player) {
                g.stopBeingAngry();
                g.setTarget(null);
            }
        }
    }

    private static boolean settle(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        long owed = v.life.justice().owed(player.getUUID()).orElse(0L);
        if (!pay(level, player, v, owed, "crime.entry.fine")) {
            player.sendSystemMessage(Component.translatable("busybusiness.crime.no_money", Money.format(owed)));
            return true;
        }
        v.life.justice().settled(player.getUUID());
        calm(level, player);
        player.sendSystemMessage(Component.translatable("busybusiness.crime.settled"));
        Record r = ShopWorld.get(level).crimes.get(player.getUUID());
        if (r != null && !r.jailed && r.bell.equals(v.bell)) handOver(level, player, v, r);
        ShopWorld.get(level).setDirty();
        update(level, player);
        return true;
    }

    static boolean catchThief(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Villager mc) {
        if (!v.life.justice().isThief(mc.getUUID())) return false;
        List<Justice.Theft> back = v.life.justice().catchThief(ShopService.today(v), mc.getUUID());
        List<Component> what = new ArrayList<>();
        for (Justice.Theft t : back) {
            what.add(t.good() == null ? Component.literal(Money.format(t.cents()))
                    : Component.literal(t.units() + " ").append(PageData.goodName(t.good())));
        }
        Component list = what.stream().reduce((a, b) -> a.copy().append(", ").append(b)).orElse(Component.empty());
        player.sendSystemMessage(Component.translatable("busybusiness.crime.thief_caught",
                Neighbours.nameAndTrade(v, mc), list));
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1f, 0.8f);
        ShopWorld.get(level).setDirty();
        return true;
    }

    private static boolean catchCheat(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Villager mc) {
        if (!v.suppliers.isCheating(mc.getUUID())) return false;
        List<SupplyNotice> notices = v.suppliers.catchCheat(mc.getUUID(), ShopService.today(v));
        long back = notices.stream().mapToLong(SupplyNotice::amount).sum();
        v.lateSupply.addAll(notices);
        player.sendSystemMessage(Component.translatable("busybusiness.crime.cheat_caught",
                Neighbours.nameAndTrade(v, mc), Money.format(back)));
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1f, 0.8f);
        ShopWorld.get(level).setDirty();
        return true;
    }

    /** The villagers who stole last night, hooded while it is dark, for the players near (every few seconds). */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % 100 != 0) return;
        long time = level.getDayTime() % 24000L;
        boolean night = time >= 13000 && time < 23000;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null) continue;
            for (Justice.Fakes f : v.life.justice().takeFound()) {
                if (level.getServer().getPlayerList().getPlayer(f.player()) instanceof ServerPlayer p) {
                    p.sendSystemMessage(Component.translatable("busybusiness.fakes.found", Regions.name(v), f.units(),
                            Money.format(v.life.justice().owed(f.player()).orElse(0L))));
                }
            }
            Forgery.tick(level, world, v);
            List<ServerPlayer> near = level.players().stream()
                    .filter(p -> p.blockPosition().closerThan(v.bell, ShopService.VILLAGE_RADIUS + 32)).toList();
            if (near.isEmpty()) continue;
            int today = ShopService.today(v);
            List<Integer> ids = new ArrayList<>();
            if (night) {
                for (Justice.Theft t : v.life.justice().thefts()) {
                    if (t.caught() || t.day() < today - 2) continue;
                    Entity e = level.getEntity(t.thief());
                    if (e instanceof Villager mc && !ids.contains(mc.getId())) ids.add(mc.getId());
                }
            }
            ThievesPayload payload = new ThievesPayload(v.bell.asLong(), ids);
            for (ServerPlayer p : near) {
                if (p.connection != null && p.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    // ---------------------------------------------------------------- the mark on the screen

    private static void update(ServerLevel level, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        CrimePayload now;
        Record r = world.crimes.get(player.getUUID());
        Optional<ShopWorld.VillageEntry> after = world.villages.values().stream()
                .filter(v -> v.life != null && v.life.justice().isWanted(player.getUUID())).findFirst();
        Optional<Long> owed = after.flatMap(v -> v.life.justice().owed(player.getUUID()));
        if (r != null && r.jailed) {
            now = new CrimePayload(CrimePayload.State.JAILED, Math.max(0, r.ticksLeft / 20),
                    Money.format(BusyBusiness.CRIME.bail()));
        } else if (owed.isPresent()) {
            // One seal of wax for each time they were caught there, up to three (Daemon Designer, 17 Dec).
            int seals = Math.max(1, Math.min(3, after.get().life.justice().offences(player.getUUID())));
            now = new CrimePayload(CrimePayload.State.WANTED, seals, Money.format(owed.get()));
        } else if (SEEN_UNTIL.getOrDefault(player.getUUID(), 0L) > level.getGameTime()) {
            now = new CrimePayload(CrimePayload.State.SEEN, 0, "");
        } else {
            now = new CrimePayload(CrimePayload.State.NONE, 0, "");
        }
        if (now.equals(SENT.get(player.getUUID()))) return;
        if (player.connection == null || !player.connection.hasChannel(now.type())) return;
        SENT.put(player.getUUID(), now);
        PacketDistributor.sendToPlayer(player, now);
    }

    // ---------------------------------------------------------------- where

    /** The known village (with its people) around this spot. */
    static Optional<ShopWorld.VillageEntry> village(ServerLevel level, BlockPos pos) {
        return ShopWorld.get(level).villages.values().stream()
                .filter(v -> v.life != null && v.bell.closerThan(pos, ShopService.VILLAGE_RADIUS))
                .min(java.util.Comparator.comparingDouble(v -> v.bell.distSqr(pos)));
    }

    /** A house of the village: a piece of the village as it was generated, or a building the village put up. */
    static boolean isHouse(ServerLevel level, ShopWorld.VillageEntry v, BlockPos pos) {
        return v.town.isBuilding(pos) || level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE).isValid();
    }

    /** What a house is made of: not the ground, the paths, the plants or the crops. */
    private static boolean isBuildingBlock(BlockState state) {
        if (state.canBeReplaced() || state.getDestroySpeed(null, BlockPos.ZERO) == 0) return false;
        if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.CROPS) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SNOW)) return false;
        return !state.is(Blocks.DIRT_PATH) && !state.is(Blocks.GRAVEL) && !state.is(Blocks.FARMLAND)
                && !state.is(Blocks.HAY_BLOCK) && !state.is(Blocks.PUMPKIN) && !state.is(Blocks.MELON);
    }

    /** Land the player or their company holds here: what is on it is theirs. */
    static boolean ownLand(ShopWorld.VillageEntry v, ServerPlayer player, BlockPos pos) {
        UUID company = v.agency == null ? null : v.agency.companyOf(player.getUUID()).map(c -> c.id()).orElse(null);
        return v.townHall.plots().stream().anyMatch(p -> p.holder() != null
                && (p.holder().equals(player.getUUID()) || p.holder().equals(company))
                && pos.getX() >= p.x1() && pos.getX() <= p.x2() && pos.getZ() >= p.z1() && pos.getZ() <= p.z2());
    }

    /** Units of each item in a chest (both halves of a double one) or a barrel. */
    private static Map<String, Integer> contents(ServerLevel level, BlockPos pos) {
        Map<String, Integer> out = new HashMap<>();
        BlockState state = level.getBlockState(pos);
        Container c = state.getBlock() instanceof ChestBlock chest
                ? ChestBlock.getContainer(chest, state, level, pos, true)
                : level.getBlockEntity(pos) instanceof Container x ? x : null;
        if (c == null) return out;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty()) out.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
        }
        return out;
    }

    /** The people's names, for messages. */
    static String nameOf(ShopWorld.VillageEntry v, UUID person) {
        return v.life.person(person).map(Person::name).orElse("?");
    }
}
