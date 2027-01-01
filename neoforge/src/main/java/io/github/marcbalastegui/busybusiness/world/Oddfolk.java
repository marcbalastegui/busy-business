package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.block.MatBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the odd characters of DESIGN.md 6, paso 8, share: the vagrant ({@link Vagabonds}), the nomad ({@link Nomads}),
 * the gibberish man ({@link Gibberish}) and the creepy man ({@link CreepyMan}). Like the beerman they are villagers
 * of the mod, no neighbours, and are not saved: what is saved is {@link State}, and they are brought again from it.
 */
public final class Oddfolk {
    private Oddfolk() {}

    /** Which of them somebody is. */
    static final String TAG = BusyBusiness.MOD_ID + ":odd";

    /** Saved with the world, as JSON: plain fields only. */
    public static final class State {
        /** Where each vagrant's straw bed lies (its foot), by vagrant. */
        public Map<String, Long> mats = new HashMap<>();
        public Nomads.Nomad nomad;
        /** The vagrants of the woods, by their id. */
        public Map<String, Woods.Wild> woods = new HashMap<>();
        /** How well the nomad knows each player, what they did for him and which day, and who has his bed roll. */
        public Map<String, Integer> friends = new HashMap<>();
        public Map<String, Integer> favours = new HashMap<>();
        public Set<String> rolls = new HashSet<>();
        /** The buried chest of each village, by its bell; and the errands the gibberish man gave, by player. */
        public Map<String, Long> chests = new HashMap<>();
        public Map<String, Gibberish.Mission> missions = new HashMap<>();
        /** The creepy man of each village, by its bell. */
        public Map<String, CreepyMan.House> houses = new HashMap<>();
        /** Until when the mules that bring the goods to a player's shops are well shod, by bell and player ({@link Farrier}). */
        public Map<String, Long> mules = new HashMap<>();
        /** The caravans there are, and the last day one came, by the bell of their village; and what is owed to whom ({@link Caravans}). */
        public Map<String, Caravans.Trip> caravans = new HashMap<>();
        public Map<String, Long> caravanDays = new HashMap<>();
        public Map<String, Caravans.Owed> owed = new HashMap<>();
    }

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % 20 != 0) return;
        Vagabonds.tick(level, world);
        Woods.tick(level, world);
        Nomads.tick(level, world);
        Gibberish.tick(level, world);
        CreepyMan.tick(level, world);
        Muleteers.tick(level, world);
        Farrier.tick(level, world);
        Caravans.tick(level, world);
    }

    /** They do not come back from the save: what is saved brings them. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(TAG) || !event.getLevel().isClientSide() && Caravans.isStray(event.getEntity())) event.setCanceled(true);
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        Entity target = event.getTarget();
        String kind = target.getPersistentData().getString(TAG);
        boolean hand = event.getHand() == InteractionHand.MAIN_HAND;
        if (kind.isEmpty()) {
            if (!hand || !(target instanceof Villager mc)) return;
            if (!Gibberish.flower(level, player, mc) && !Forgery.interact(level, player, mc)) return;
        } else if (hand) {
            switch (kind) {
                case "vagrant" -> Vagabonds.talk(level, player, target);
                case "nomad" -> Nomads.talk(level, player);
                case "gibberish" -> Gibberish.talk(level, player, target);
                case Farrier.KIND -> Farrier.talk(level, player, target);
                case Caravans.MAN, Caravans.BEAST -> Caravans.talk(level, player, target);
                case CreepyMan.KIND, CreepyMan.CAPTIVE -> CreepyMan.talk(level, player, target, kind);
                case Fisheries.KIND -> Fisheries.talk(level, player, target);
                case Muleteers.MAN, Muleteers.MULE -> Muleteers.talk(level, player, target);
                case Auctions.AUCTIONEER, Auctions.SCAMMER -> Auctions.talk(level, player, target, kind);
                default -> { }
            }
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    static boolean is(Entity e, String kind) { return e != null && kind.equals(e.getPersistentData().getString(TAG)); }

    // ---------------------------------------------------------------- them

    /** One of them standing at this spot; the name's translation key also gives the look (GuardianRenderers). */
    static Villager stand(ServerLevel level, UUID id, String kind, Component name, double x, double y, double z) {
        Villager mc = EntityType.VILLAGER.create(level);
        if (id != null) mc.setUUID(id);
        mc.setVillagerData(mc.getVillagerData().setProfession(VillagerProfession.NITWIT));
        mc.setCustomName(name);
        mc.setNoAi(true);
        mc.setInvulnerable(true);
        mc.getPersistentData().putString(TAG, kind);
        mc.moveTo(x, y, z, 0, 0);
        level.addFreshEntity(mc);
        return mc;
    }

    static void turn(Villager mc, float yaw) {
        mc.setYRot(yaw);
        mc.setYHeadRot(yaw);
        mc.setYBodyRot(yaw);
    }

    /** Looks at the nearest player within {@code reach}, if any. */
    static void watch(ServerLevel level, Villager mc, double reach) {
        var p = level.getNearestPlayer(mc, reach);
        if (p != null) turn(mc, (float) Math.toDegrees(Math.atan2(p.getZ() - mc.getZ(), p.getX() - mc.getX())) - 90f);
    }

    static void vanish(ServerLevel level, Entity e) {
        level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        e.discard();
    }

    /** Lies down on the bed whose head is here, or gets up. */
    static void sleep(Villager mc, BlockPos head, boolean asleep) {
        if (asleep && !mc.isSleeping() && mc.level().getBlockState(head).getBlock() instanceof BedBlock) {
            mc.startSleeping(head);
            MatBlock.lower(mc, head);
        } else if (!asleep && mc.isSleeping()) {
            mc.stopSleeping();
        }
    }

    // ---------------------------------------------------------------- beds on the ground

    /** Puts a two-block bed with its foot at {@code foot}, if both blocks are free. Returns its head. */
    static Optional<BlockPos> lay(ServerLevel level, Block bed, BlockPos foot) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos head = foot.relative(d);
            if (!free(level, foot) || !free(level, head)) continue;
            BlockState s = bed.defaultBlockState().setValue(BedBlock.FACING, d);
            level.setBlock(foot, s.setValue(BedBlock.PART, BedPart.FOOT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(head, s.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            return Optional.of(head);
        }
        return Optional.empty();
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).canBeReplaced() && level.getBlockState(p).getFluidState().isEmpty()
                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
    }

    /** The head of the bed lying with its foot here, if it still does. */
    static Optional<BlockPos> head(ServerLevel level, Block bed, BlockPos foot) {
        BlockState s = level.getBlockState(foot);
        return s.is(bed) ? Optional.of(foot.relative(s.getValue(BedBlock.FACING))) : Optional.empty();
    }

    static void pickUp(ServerLevel level, Block bed, BlockPos foot) {
        Optional<BlockPos> head = head(level, bed, foot);
        if (head.isEmpty()) return;
        for (BlockPos p : List.of(head.get(), foot)) {
            if (level.getBlockState(p).is(bed)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    // ---------------------------------------------------------------- talking

    static void say(ServerPlayer player, Component who, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", who, what));
    }

    static MutableComponent option(String command, Component text, Component hint) {
        return Component.literal("[").append(text).append("]").withStyle(s -> s.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hint)));
    }

    static void options(ServerPlayer player, List<MutableComponent> options) {
        if (options.isEmpty()) return;
        MutableComponent line = Component.literal(" ");
        options.forEach(o -> line.append(o).append(" "));
        player.sendSystemMessage(line);
    }

    static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    static boolean playerNear(ServerLevel level, BlockPos at, double reach) {
        return level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), reach, false) != null;
    }

    static BlockPos surface(ServerLevel level, BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    static long flat(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
