package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Government;
import io.github.marcbalastegui.busybusiness.core.life.Government.Law;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.network.GovActionPayload;
import io.github.marcbalastegui.busybusiness.network.GovPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Elections and laws in the world (DESIGN.md 6, "Elecciones y leyes"; the rules are in core's {@link Government}).
 * <ul>
 *   <li>The election board by the town hall: the candidates and their laws, and the player's vote.</li>
 *   <li>The government at the mayor's desk: standing for mayor and, for a player mayor, laws and public works.</li>
 *   <li>The desk follows the vote: whoever the village elected takes the mayor's trade, and the old mayor loses it.</li>
 *   <li>On the day of the vote the grown-ups walk to the town hall.</li>
 *   <li>Buying a vote (an emerald, crouching, to a villager), and the curfew, are crimes when somebody sees.</li>
 * </ul>
 */
public final class Elections {
    private Elections() {}

    /** How near the player must be to the board or the mayor. */
    private static final double REACH = 8;
    private static final int EVERY = 100;
    /** The curfew counts once a night per village; the key is the player and the bell. */
    private static final Map<String, Long> CURFEW_NIGHT = new HashMap<>();

    // ---------------------------------------------------------------- each moment

    /** Every few seconds: the desk follows the vote, and on voting day people go to the town hall. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || v.life.occupied()) continue;
            if (reconcile(level, v)) world.setDirty();
            goVote(level, v);
        }
    }

    /**
     * The villager at the desk is the one the village elected: the trade of mayor goes to them, and whoever had it
     * goes without a trade. A village whose mayor is not known yet takes the one it has.
     */
    public static boolean reconcile(ServerLevel level, ShopWorld.VillageEntry v) {
        Government gov = v.life.government();
        gov.takeChanges();
        AABB around = new AABB(v.bell).inflate(ShopService.VILLAGE_RADIUS);
        List<Villager> mayors = level.getEntitiesOfClass(Villager.class, around, TownHallService::isMayor);
        UUID desk = gov.atTheDesk();
        if (desk == null) {
            mayors.stream().filter(m -> v.life.person(m.getUUID()).isPresent()).findFirst()
                    .ifPresent(m -> gov.foundMayor(m.getUUID()));
            return false;
        }
        if (mayors.stream().anyMatch(m -> m.getUUID().equals(desk))) return false;
        if (!(level.getEntity(desk) instanceof Villager next) || next.isBaby()) return false; // not here now: later
        for (Villager m : mayors) setTrade(m, VillagerProfession.NONE, 0);
        if (next.getBrain().getMemory(MemoryModuleType.JOB_SITE).isPresent()) {
            next.releasePoi(MemoryModuleType.JOB_SITE);
            next.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
        }
        setTrade(next, ModContent.MAYOR.get(), 1);
        v.town.mayorMoved = false; // the town hall's desk is theirs now (Town.moveMayor)
        return true;
    }

    private static void setTrade(Villager who, VillagerProfession trade, int xp) {
        if (trade == VillagerProfession.NONE && who.getBrain().getMemory(MemoryModuleType.JOB_SITE).isPresent()) {
            who.releasePoi(MemoryModuleType.JOB_SITE);
            who.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
        }
        who.setVillagerData(who.getVillagerData().setProfession(trade).setLevel(1));
        who.setVillagerXp(xp); // an xp keeps the trade even without the desk; none lets them take another
    }

    /** The day of the vote, in the morning, the grown-ups walk to the town hall (proposal approved by Marc, 17 Dec). */
    private static void goVote(ServerLevel level, ShopWorld.VillageEntry v) {
        Government gov = v.life.government();
        long time = level.getDayTime() % 24000;
        if (!gov.campaignOpen() || today(v) != gov.voteDate() || time < 1000 || time > 9000) return;
        Optional<BlockPos> door = Town.hallDoor(v);
        if (door.isEmpty()) return;
        AABB around = new AABB(v.bell).inflate(ShopService.VILLAGE_RADIUS);
        for (Villager mc : level.getEntitiesOfClass(Villager.class, around, m -> !m.isBaby() && !m.isSleeping())) {
            if (v.life.person(mc.getUUID()).isEmpty() || mc.blockPosition().closerThan(door.get(), 5)) continue;
            mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(door.get(), 0.6f, 3));
        }
    }

    /** The date of the village's day, as the calendar (and the government) count it. */
    private static int today(ShopWorld.VillageEntry v) { return v.life.calendarDay(ShopService.today(v)); }

    /**
     * Out in the street at night under the curfew (DESIGN.md 6): a small fine if somebody sees, once a night. Indoors,
     * on one's own land or in creative, nothing.
     */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) return;
        if (player.tickCount % 40 != 0 || !Crimes.counts(player) || !Keys.isNight(level)) return;
        BlockPos at = player.blockPosition();
        Optional<ShopWorld.VillageEntry> found = Crimes.village(level, at);
        if (found.isEmpty() || !found.get().life.government().has(Law.CURFEW)) return;
        ShopWorld.VillageEntry v = found.get();
        if (!level.canSeeSky(at) || Crimes.ownLand(v, player, at)) return;
        String key = player.getUUID() + "@" + v.bell.asLong();
        long night = (level.getDayTime() + 12000) / 24000;
        if (CURFEW_NIGHT.getOrDefault(key, -1L) == night) return;
        if (Crimes.report(level, player, v, Crime.CURFEW, 0).outcome()
                != io.github.marcbalastegui.busybusiness.core.crime.Justice.Outcome.UNSEEN) {
            CURFEW_NIGHT.put(key, night);
        }
    }

    /**
     * A candidate gives a villager an emerald, crouching, for their vote: it counts, and it is a crime if somebody
     * else sees (DESIGN.md 6).
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) return;
        if (!(event.getTarget() instanceof Villager mc) || mc.isBaby()) return;
        var hand = player.getMainHandItem();
        if (!hand.is(Items.EMERALD)) return;
        Optional<ShopWorld.VillageEntry> found = Crimes.village(level, mc.blockPosition());
        if (found.isEmpty()) return;
        ShopWorld.VillageEntry v = found.get();
        Government gov = v.life.government();
        if (!gov.bribe(player.getUUID(), mc.getUUID())) return;
        if (!player.getAbilities().instabuild) hand.shrink(1);
        v.village.pocket(mc.getUUID(), Money.emeralds(1));
        player.sendSystemMessage(Component.translatable("busybusiness.gov.bribed", Crimes.nameOf(v, mc.getUUID())));
        Crimes.report(level, player, v, Crime.BRIBERY, 0, mc.getUUID());
        ShopWorld.get(level).setDirty();
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    // ---------------------------------------------------------------- the screen

    /** The election board was used. */
    public static void openBoard(ServerLevel level, BlockPos board, ServerPlayer player) {
        Crimes.village(level, board).ifPresentOrElse(v -> send(level, player, v, false, board.asLong(), Component.empty()),
                () -> player.displayClientMessage(Component.translatable("busybusiness.gov.no_village"), true));
    }

    /** "Government" at the mayor's desk. */
    public static void openDesk(ServerLevel level, Villager mayor, ServerPlayer player) {
        Crimes.village(level, mayor.blockPosition()).ifPresent(v ->
                send(level, player, v, true, mayor.getId(), Component.empty()));
    }

    static void send(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, boolean desk, long ref,
                     Component message) {
        Government gov = v.life.government();
        UUID me = player.getUUID();
        int today = today(v);
        Standing.Level level0 = v.life.standing().level(me);
        List<GovPayload.Candidate> candidates = new ArrayList<>();
        int myVote = -1;
        for (int i = 0; i < gov.candidates().size(); i++) {
            Government.Candidate c = gov.candidates().get(i);
            candidates.add(new GovPayload.Candidate(name(level, v, c.id(), c.player()), c.player(), c.id().equals(me),
                    names(c.laws())));
            if (gov.votedFor(me).map(c.id()::equals).orElse(false)) myVote = i;
        }
        Component whyNot = !gov.campaignOpen() ? Component.translatable("busybusiness.gov.why.no_vote")
                : level0 == Standing.Level.STRANGER ? Component.translatable("busybusiness.gov.why.stranger")
                : Component.empty();
        List<Component> last = new ArrayList<>();
        gov.lastResult().ifPresent(r -> {
            for (int i = 0; i < r.candidates().size(); i++) {
                Government.Candidate c = r.candidates().get(i);
                last.add(Component.translatable(i == r.winner() ? "busybusiness.gov.last.winner" : "busybusiness.gov.last.row",
                        name(level, v, c.id(), c.player()), r.votes().get(i)));
            }
        });
        UUID mayor = gov.mayor();
        if (player.connection == null || !player.connection.hasChannel(GovPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new GovPayload(desk, ref,
                mayor == null ? "" : name(level, v, mayor, gov.isPlayerMayor()), gov.isPlayerMayor(),
                gov.isPlayerMayor() && gov.atTheDesk() != null ? Crimes.nameOf(v, gov.atTheDesk()) : "",
                names(List.copyOf(gov.laws())), v.village.treasury(),
                gov.campaignOpen() ? Math.max(0, gov.voteDate() - today) : -1, gov.isEarly(),
                Calendar.SEASON - Calendar.dayOfSeason(today), candidates, myVote, whyNot,
                level0 == Standing.Level.HONOURED, gov.signedUp(me).map(Elections::names).orElse(null),
                gov.isMayor(me), last, message));
    }

    private static String name(ServerLevel level, ShopWorld.VillageEntry v, UUID id, boolean player) {
        return player ? Town.playerName(level, id) : Crimes.nameOf(v, id);
    }

    private static List<String> names(List<Law> laws) { return laws.stream().map(Enum::name).toList(); }

    private static List<Law> laws(String text) {
        if (text == null || text.isBlank()) return List.of();
        try {
            return Arrays.stream(text.split(",")).map(s -> Law.valueOf(s.trim().toUpperCase(Locale.ROOT))).toList();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A button of the government screen. Everything is checked again here. */
    public static void act(ServerPlayer player, GovActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        BlockPos where;
        if (p.desk()) {
            if (!(level.getEntity((int) p.ref()) instanceof Villager mayor) || !TownHallService.isMayor(mayor)
                    || player.distanceTo(mayor) > REACH) return;
            where = mayor.blockPosition();
        } else {
            where = BlockPos.of(p.ref());
            if (!level.getBlockState(where).is(ModContent.ELECTION_BOARD.get())
                    || player.distanceToSqr(where.getCenter()) > REACH * REACH) return;
        }
        Optional<ShopWorld.VillageEntry> found = Crimes.village(level, where);
        if (found.isEmpty()) return;
        ShopWorld.VillageEntry v = found.get();
        Government gov = v.life.government();
        UUID me = player.getUUID();
        int day = ShopService.today(v);
        String key;
        switch (p.action()) {
            case VOTE -> {
                int i;
                try {
                    i = Integer.parseInt(p.arg());
                } catch (NumberFormatException e) {
                    return;
                }
                if (i < 0 || i >= gov.candidates().size()) return;
                key = gov.vote(me, gov.candidates().get(i).id()) ? "voted" : "cannot_vote";
            }
            case SIGN_UP -> {
                List<Law> chosen = laws(p.arg());
                key = !p.desk() || chosen == null ? "bad_laws"
                        : !Law.fit(chosen) ? "bad_laws"
                        : gov.signUp(me, chosen) ? "signed_up" : "not_honoured";
            }
            case WITHDRAW -> {
                gov.withdraw(me);
                key = "withdrew";
            }
            case SET_LAWS -> {
                List<Law> chosen = laws(p.arg());
                key = !p.desk() || chosen == null || !Law.fit(chosen) ? "bad_laws"
                        : gov.setLaws(day, me, chosen) ? "laws_set" : "not_mayor";
            }
            case WORKS -> {
                long emeralds;
                try {
                    emeralds = Long.parseLong(p.arg());
                } catch (NumberFormatException e) {
                    return;
                }
                long spent = p.desk() ? gov.orderWorks(day, me, Money.emeralds(Math.max(0, Math.min(1000, emeralds)))) : 0;
                ShopWorld.get(level).setDirty();
                send(level, player, v, p.desk(), p.ref(), spent > 0
                        ? Component.translatable("busybusiness.gov.msg.works", Money.format(spent))
                        : Component.translatable("busybusiness.gov.msg.no_works"));
                return;
            }
            default -> {
                return;
            }
        }
        ShopWorld.get(level).setDirty();
        send(level, player, v, p.desk(), p.ref(), Component.translatable("busybusiness.gov.msg." + key));
    }

    /** Forgets the curfew nights of a player who left (so the map does not grow). */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        String id = event.getEntity().getUUID().toString();
        CURFEW_NIGHT.keySet().removeIf(k -> k.startsWith(id));
    }
}
