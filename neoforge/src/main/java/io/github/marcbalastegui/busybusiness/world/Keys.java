package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The keys of the houses (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec). At night the doors of the village's
 * houses do not open without the key (the villagers come and go as ever); by day, only for those the owner thinks
 * well of. Who thinks very well of the player gives them the key of their house. A key can be stolen by day, crouched
 * and from behind a villager who is away from home: it comes off or not by luck, and failing, or being seen, is a
 * theft. Going in at night with a stolen key is going into somebody's house.
 * <p>
 * The owner of a door is the villager whose bed is nearest to it.
 */
public final class Keys {
    private Keys() {}

    /** Opinion to be let in by day, and to be given the key (proposals, 17 Dec). */
    static final double LET_IN = 10, GIVE_KEY = 30;
    /** A bed this near to a door makes it that villager's door; a villager this far from their bed is out. */
    private static final int HOUSE = 8, AWAY = 8;
    /** Chance that taking a key from behind comes off. */
    static final double STEAL_CHANCE = 0.3;
    private static final String KEY = "busybusiness_key";

    /** One try a day at each villager's key, and one count of going in at night for each door. */
    private static final Map<String, Long> TRIED = new HashMap<>();

    public static ItemStack key(UUID owner, String name, boolean stolen) {
        ItemStack stack = new ItemStack(ModContent.HOUSE_KEY.get());
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", owner);
        tag.putBoolean("stolen", stolen);
        CompoundTag data = new CompoundTag();
        data.put(KEY, tag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("busybusiness.key.of", name));
        return stack;
    }

    private static Optional<CompoundTag> keyData(ItemStack stack) {
        if (!stack.is(ModContent.HOUSE_KEY.get()) || !stack.has(DataComponents.CUSTOM_DATA)) return Optional.empty();
        CompoundTag t = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        return t.contains(KEY) ? Optional.of(t.getCompound(KEY)) : Optional.empty();
    }

    /** The key of this owner's house the player carries: empty if none; its "stolen" if it was stolen. */
    static Optional<Boolean> carries(ServerPlayer player, UUID owner) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            Optional<CompoundTag> k = keyData(inv.getItem(i));
            if (k.isPresent() && k.get().hasUUID("owner") && k.get().getUUID("owner").equals(owner)) {
                return Optional.of(k.get().getBoolean("stolen"));
            }
        }
        return Optional.empty();
    }

    static boolean isNight(ServerLevel level) {
        long t = level.getDayTime() % 24000L;
        return t >= 13000 && t < 23000;
    }

    /** The villager whose bed is nearest to this door, if any is near enough. */
    static Optional<Villager> ownerOf(ServerLevel level, BlockPos door) {
        return level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(door).inflate(48)).stream()
                .filter(v -> !v.isBaby() && home(v).filter(h -> h.closerThan(door, HOUSE)).isPresent())
                .min(Comparator.comparingDouble(v -> home(v).get().distSqr(door)));
    }

    private static Optional<BlockPos> home(Villager v) {
        return v.getBrain().getMemory(MemoryModuleType.HOME).map(GlobalPos::pos);
    }

    // ---------------------------------------------------------------- doors

    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || event.getHand() != InteractionHand.MAIN_HAND) return;
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof DoorBlock)) return;
        if (player.isShiftKeyDown() && tryKey(level, player, pos)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!Crimes.counts(player)) return;
        // An open door can always be shut (Marc, 18 Dec); to open it again is another matter.
        if (level.getBlockState(pos).getValue(DoorBlock.OPEN)) {
            heard(level, player, pos);
            return;
        }
        Optional<ShopWorld.VillageEntry> v = Crimes.village(level, pos)
                .filter(x -> Crimes.isHouse(level, x, pos) && !Crimes.ownLand(x, player, pos));
        if (v.isEmpty() || !mayOpen(level, player, v.get(), pos)) {
            if (v.isEmpty()) {
                heard(level, player, pos);
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 1f);
            if (!v.get().town.isCreepy(pos)) tried(level, player, v.get(), pos);
            player.displayClientMessage(Component.translatable(v.get().town.isCreepy(pos) ? "busybusiness.creepy.locked"
                    : isNight(level) ? "busybusiness.key.locked"
                    : "busybusiness.key.not_welcome"), true);
            return;
        }
        heard(level, player, pos);
    }

    /**
     * The player's own screen does not open a door before the server says so, or a locked one would flash open (Marc,
     * 18 Dec). Only the click is told; the server opens it, and plays the sound that the screen did not.
     */
    public static void onUseDoor(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() || !handDoor(event.getEntity(), event.getPos())) return;
        if (event.getEntity().isCreative() || event.getEntity().isSpectator()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** A door that this click would open or close. */
    private static boolean handDoor(net.minecraft.world.entity.player.Player player, BlockPos pos) {
        boolean places = player.isSecondaryUseActive()
                && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty());
        return !places && player.level().getBlockState(pos).getBlock() instanceof DoorBlock door && door.type().canOpenByHand();
    }

    private static void heard(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (!handDoor(player, pos) || player.connection == null) return;
        var state = level.getBlockState(pos);
        var type = ((DoorBlock) state.getBlock()).type();
        var sound = state.getValue(DoorBlock.OPEN) ? type.doorClose() : type.doorOpen();
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.BLOCKS,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1f, level.getRandom().nextFloat() * 0.1f + 0.9f,
                level.getRandom().nextLong()));
    }

    /** Tries at locked doors, by player: how many in a row, and when the last was (game time). */
    private static final Map<UUID, long[]> TRIES = new HashMap<>();
    /**
     * At the twentieth somebody calls a golem (Marc, 18 Dec). Holding the button down is one try every few ticks, and
     * after a minute in peace it is forgotten.
     */
    public static final int TOO_MANY = 20;
    private static final int SAME_TRY = 5, FORGET = 1200;
    /** The tries at which they say something, louder each time; and from how far a door being forced is heard. */
    private static final int[] WARNED_AT = {4, 10, 16};
    private static final double HEARD = 24;

    /**
     * The player tries a locked door. Those who hear it, asleep or not, look at them crossly and tell them off; if they
     * go on, one calls a golem. Public for the game tests.
     */
    public static void tried(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, BlockPos door) {
        long now = level.getGameTime();
        long[] t = TRIES.computeIfAbsent(player.getUUID(), k -> new long[] {0, now - FORGET});
        if (now - t[1] < SAME_TRY) return;
        if (now - t[1] >= FORGET) t[0] = 0;
        t[1] = now;
        t[0]++;
        java.util.List<Villager> near = hear(level, player, v, door);
        if (near.isEmpty()) return;
        int warning = java.util.Arrays.binarySearch(WARNED_AT, (int) t[0]);
        // The first warning wakes the house; from then on they do not take their eyes off the player.
        if (t[0] >= WARNED_AT[0]) {
            for (Villager mc : near.subList(0, Math.min(4, near.size()))) glare(mc, player, warning >= 0 || t[0] >= TOO_MANY);
        }
        Villager speaker = near.get(0);
        Component who = Component.literal(Crimes.nameOf(v, speaker.getUUID()));
        if (t[0] >= TOO_MANY) {
            t[0] = 0;
            level.playSound(null, speaker.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.5f, 0.8f);
            Oddfolk.say(player, who, Component.translatable("busybusiness.key.calls_golem"));
            Crimes.callGolem(level, player, v, Crime.TRESPASS, near.stream().limit(4).map(Villager::getUUID).toList());
        } else if (warning >= 0) {
            level.playSound(null, speaker.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1f, 1f);
            Oddfolk.say(player, who, Component.translatable("busybusiness.key.caught_trying." + (warning + 1)));
            Crimes.seen(level, player, java.util.List.of(speaker.getUUID()), java.util.List.of());
        }
    }

    /** The grown-ups of the village who hear the door, the owner first and then the nearest. */
    private static java.util.List<Villager> hear(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, BlockPos door) {
        UUID owner = ownerOf(level, door).map(Villager::getUUID).orElse(null);
        return level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(door).inflate(HEARD),
                        mc -> mc.isAlive() && !mc.isBaby() && !Contraband.isAsleep(mc) && v.life.person(mc.getUUID()).isPresent())
                .stream().sorted(Comparator.comparing((Villager mc) -> !mc.getUUID().equals(owner))
                        .thenComparingDouble(mc -> mc.distanceToSqr(player))).toList();
    }

    /** They wake, turn to the player and look at them crossly (shaking the head only when they say something). */
    private static void glare(Villager mc, ServerPlayer player, boolean shake) {
        if (mc.isSleeping()) mc.stopSleeping();
        mc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET,
                new net.minecraft.world.entity.ai.behavior.EntityTracker(player, true));
        mc.getLookControl().setLookAt(player, 30, 30);
        if (!shake) return;
        mc.setUnhappyCounter(40);
        mc.level().broadcastEntityEvent(mc, (byte) 13); // the angry puffs over the head
    }

    /**
     * Crouched with a key in hand, a click on a door says whether it is that key's (Marc, 17 Dec): a lock that turns,
     * or one that does not.
     */
    private static boolean tryKey(ServerLevel level, ServerPlayer player, BlockPos door) {
        Optional<CompoundTag> k = keyData(player.getMainHandItem());
        if (k.isEmpty() || !k.get().hasUUID("owner")) return false;
        boolean fits = ownerOf(level, door).filter(o -> o.getUUID().equals(k.get().getUUID("owner"))).isPresent();
        if (fits) {
            level.playSound(null, door, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.8f, 1.6f);
            level.playSound(null, door, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8f, 1.2f);
        } else {
            level.playSound(null, door, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 1f);
        }
        player.displayClientMessage(Component.translatable(fits ? "busybusiness.key.fits" : "busybusiness.key.not_this",
                player.getMainHandItem().getHoverName()), true);
        return true;
    }

    /** Whether this door is locked to the player now, for the lockpick (asking has no consequences). */
    static boolean isLocked(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, BlockPos door) {
        if (level.getBlockState(door).getBlock() instanceof DoorBlock && level.getBlockState(door).getValue(DoorBlock.OPEN)) return false;
        if (v.town.isCreepy(door)) return !CreepyMan.isGone(level, v);
        if (v.town.isTavern(door)) return false; // night is when they go there: whoever was in could not get out (Marc, 1 Jan)
        Optional<Villager> owner = ownerOf(level, door);
        if (owner.flatMap(o -> carries(player, o.getUUID())).isPresent()) return false;
        return isNight(level) || !welcome(level, player, v, door, owner);
    }

    /**
     * Whether they let the player in by day: the owner, if they think well of them; in a house without anybody's bed,
     * the village (Marc, 18 Dec: some houses opened to somebody who had just arrived). Public buildings are open.
     */
    private static boolean welcome(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, BlockPos door,
                                   Optional<Villager> owner) {
        if (isPublic(level, v, door)) return true;
        var standing = v.life.standing();
        return (owner.isPresent() ? standing.opinion(player.getUUID(), owner.get().getUUID())
                : standing.fame(player.getUUID())) >= LET_IN;
    }

    /** The town hall, the tavern, the temples, the offices and the producers' buildings: anybody may go in by day. */
    private static boolean isPublic(ServerLevel level, ShopWorld.VillageEntry v, BlockPos door) {
        if (v.town.isBuilding(door)) return true;
        // The rooms over a shop are somebody's house, and the shop is not.
        if (!v.town.isHouse(door) && TownPlan.hasBuildingAt(level, v.bell, door)) return true;
        var start = level.structureManager().getStructureWithPieceAt(door, net.minecraft.tags.StructureTags.VILLAGE);
        if (!start.isValid()) return false;
        for (var piece : start.getPieces()) {
            if (!piece.getBoundingBox().isInside(door)
                    || !(piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece p)) continue;
            String name = p.getElement().toString();
            if (name.contains("temple") || name.contains(io.github.marcbalastegui.busybusiness.BusyBusiness.MOD_ID + ":")) return true;
        }
        return false;
    }

    /** For the game tests: the doors of public buildings, this near to the bell, that this player finds shut by day. */
    public static java.util.List<String> shutByDay(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, int reach) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(v.bell.offset(-reach, -8, -reach), v.bell.offset(reach, 12, reach))) {
            if (!(level.getBlockState(p).getBlock() instanceof DoorBlock) || level.getBlockState(p.below()).getBlock() instanceof DoorBlock) continue;
            if (!v.town.isHouse(p) && !v.town.isCreepy(p) && !mayOpen(level, player, v, p)) {
                out.add(p.subtract(v.bell).toShortString());
            }
        }
        return out;
    }

    /** Whether the door opens for the player; going in at night with a stolen key is reported. Public for the tests. */
    public static boolean mayOpen(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, BlockPos door) {
        // The creepy man's is locked night and day (DESIGN.md 6); once he is gone, it is nobody's.
        if (v.town.isCreepy(door)) return CreepyMan.isGone(level, v);
        if (v.town.isTavern(door)) return true;
        Optional<Villager> owner = ownerOf(level, door);
        Optional<Boolean> key = owner.flatMap(o -> carries(player, o.getUUID()));
        if (isNight(level)) {
            if (key.isEmpty()) return false;
            if (key.get()) {
                String once = player.getUUID() + "/door/" + door.asLong() + "/" + level.getDayTime() / 24000L;
                if (TRIED.putIfAbsent(once, level.getGameTime()) == null) {
                    Crimes.report(level, player, v, Crime.TRESPASS, 0);
                }
            }
            return true;
        }
        return key.isPresent() || welcome(level, player, v, door, owner);
    }

    // ---------------------------------------------------------------- given or stolen

    /**
     * Crouched, empty-handed, by day and from behind a villager away from home: a try at their key. Otherwise, one
     * who thinks very well of the player gives it to them the first time they talk.
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Villager mc)
                || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || mc.isBaby() || mc.isSleeping()) return;
        Optional<ShopWorld.VillageEntry> found = Reputation.villageOf(level, mc.getUUID());
        if (found.isEmpty() || home(mc).isEmpty() || carries(player, mc.getUUID()).isPresent()) return;
        ShopWorld.VillageEntry v = found.get();
        if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && Crimes.counts(player)
                && !isNight(level) && (behind(player, mc) || Contraband.isAsleep(mc)) && !home(mc).get().closerThan(mc.blockPosition(), AWAY)) {
            steal(level, player, v, mc);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        String given = player.getUUID() + "/" + mc.getUUID();
        if (!ShopWorld.get(level).keysGiven.contains(given)
                && v.life.standing().opinion(player.getUUID(), mc.getUUID()) >= GIVE_KEY) {
            ShopWorld.get(level).keysGiven.add(given);
            ShopWorld.get(level).setDirty();
            String name = Crimes.nameOf(v, mc.getUUID());
            give(player, key(mc.getUUID(), name, false));
            player.sendSystemMessage(Component.translatable("busybusiness.key.given", name));
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
        }
    }

    /** Whether the player is behind the villager (the villager looks the other way). */
    static boolean behind(ServerPlayer player, Villager mc) {
        Vec3 facing = Vec3.directionFromRotation(0, mc.getYHeadRot());
        Vec3 toPlayer = player.position().subtract(mc.position()).multiply(1, 0, 1).normalize();
        return facing.dot(toPlayer) < -0.3;
    }

    /** One try a day: it comes off or not by luck. Failing, the villager noticed; succeeding, others may have seen. */
    public static boolean steal(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, Villager mc) {
        String once = player.getUUID() + "/key/" + mc.getUUID() + "/" + level.getDayTime() / 24000L;
        if (TRIED.putIfAbsent(once, level.getGameTime()) != null) {
            player.displayClientMessage(Component.translatable("busybusiness.key.wary"), true);
            return false;
        }
        String name = Crimes.nameOf(v, mc.getUUID());
        if (!Contraband.isAsleep(mc) && level.getRandom().nextDouble() >= STEAL_CHANCE) {
            player.sendSystemMessage(Component.translatable("busybusiness.key.noticed", name));
            Crimes.report(level, player, v, Crime.THEFT, 0);
            return false;
        }
        give(player, key(mc.getUUID(), name, true));
        player.sendSystemMessage(Component.translatable("busybusiness.key.stolen", name));
        Crimes.report(level, player, v, Crime.THEFT, 0, mc.getUUID());
        return true;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}
