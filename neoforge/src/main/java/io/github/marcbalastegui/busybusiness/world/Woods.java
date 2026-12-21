package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Vagrants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The vagrants of the woods (DESIGN.md 6, paso 8): alone on their straw by a small fire, far from any village. One
 * who has eaten with the player follows them to a village, and there is a vagrant like the others ({@link Vagabonds}),
 * with those meals counted. The surly one follows nobody, and takes food from whoever is close at night.
 */
public final class Woods {
    private Woods() {}

    /** Chance every half minute that there is one near a player in the woods, far from everything. */
    public static double chance = 1 / 50.0;
    private static final int LOOK_EVERY = 20 * 30, MOST = 2, STAYS = 6, STORIES = 3;
    private static final double SURLY_SHARE = 0.25;
    /** Further than this from who they follow they catch up at once; further than this they have lost them. */
    private static final double CATCHES_UP = 28, LOST = 160;
    /** This near the bell of a village, they have arrived; this near at night, the surly one takes food. */
    private static final double ARRIVED = 40, TAKES = 5;

    /** Saved as JSON. */
    public static final class Wild {
        public String id, given, surname;
        /** Where they are (the foot of the straw, when there is one), and the last day they stay. */
        public long at;
        public int until;
        public boolean straw;
        public long fire;
        public int story, meals, lastFed = -1, lastTook = -1;
        /** Whom they follow. */
        public String follows;

        boolean surly() { return Vagrants.surly(UUID.fromString(id)); }
        Component name() { return Component.translatable("busybusiness.vagrant.name", given + " " + surname); }
    }

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        for (Wild w : List.copyOf(world.odd.woods.values())) look(level, world, w);
        if (!Regions.enabled || level.getGameTime() % LOOK_EVERY != 0) return;
        for (ServerPlayer p : level.players()) {
            if (world.odd.woods.size() >= MOST) return;
            if (p.isSpectator() || level.random.nextDouble() >= chance || !woods(level, p.blockPosition())
                    || Hikers.nearAnything(world, p.blockPosition())) continue;
            camp(level, world, p, level.random.nextDouble() < SURLY_SHARE, true);
        }
    }

    private static boolean woods(ServerLevel level, BlockPos at) {
        var biome = level.getBiome(at);
        return biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA);
    }

    /** One lies down near this player, 16 to 32 blocks away; none if there is no such place. */
    public static Optional<Wild> camp(ServerLevel level, ShopWorld world, ServerPlayer player, boolean surly, boolean inWoods) {
        for (int tries = 0; tries < 16; tries++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            int d = 16 + level.random.nextInt(17);
            BlockPos guess = player.blockPosition().offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            if (!level.isLoaded(guess) || inWoods && !woods(level, guess)) continue;
            BlockPos ground = Oddfolk.surface(level, guess);
            if (!level.getBlockState(ground.below()).is(BlockTags.DIRT)) continue; // not up a tree
            Wild w = new Wild();
            UUID id = UUID.randomUUID();
            while (Vagrants.surly(id) != surly) id = UUID.randomUUID();
            Random random = new Random(id.getLeastSignificantBits());
            String culture = Neighbours.culture(level, ground);
            w.id = id.toString();
            w.given = Names.given(culture, random);
            w.surname = Names.surname(culture, random);
            w.story = random.nextInt(STORIES);
            w.until = FarVillages.date(level) + STAYS;
            w.at = ground.asLong();
            if (!settle(level, w)) continue;
            world.odd.woods.put(w.id, w);
            world.setDirty();
            return Optional.of(w);
        }
        return Optional.empty();
    }

    /** Puts the straw and the fire down where they are. Returns whether there was room for the straw. */
    private static boolean settle(ServerLevel level, Wild w) {
        BlockPos at = Oddfolk.surface(level, BlockPos.of(w.at));
        w.at = at.asLong();
        w.straw = Oddfolk.lay(level, ModContent.STRAW_BED.get(), at).isPresent();
        if (!w.straw) return false;
        for (int[] d : new int[][] {{2, 1}, {-2, 1}, {1, -2}, {-1, 2}}) {
            BlockPos fire = Oddfolk.surface(level, at.offset(d[0], 0, d[1]));
            if (Math.abs(fire.getY() - at.getY()) > 1 || !level.getBlockState(fire).canBeReplaced()
                    || !level.getBlockState(fire).getFluidState().isEmpty()
                    || !level.getBlockState(fire.below()).is(BlockTags.DIRT)) continue;
            level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            w.fire = fire.asLong();
            break;
        }
        return true;
    }

    private static void strike(ServerLevel level, Wild w) {
        if (w.straw) Oddfolk.pickUp(level, ModContent.STRAW_BED.get(), BlockPos.of(w.at));
        if (w.fire != 0 && level.getBlockState(BlockPos.of(w.fire)).is(Blocks.CAMPFIRE)) {
            level.setBlockAndUpdate(BlockPos.of(w.fire), Blocks.AIR.defaultBlockState());
        }
        w.straw = false;
        w.fire = 0;
    }

    private static void look(ServerLevel level, ShopWorld world, Wild w) {
        if (w.follows == null && FarVillages.date(level) > w.until) {
            leave(level, world, w);
            return;
        }
        if (w.follows != null) {
            if (level.getPlayerByUUID(UUID.fromString(w.follows)) instanceof ServerPlayer p && p.isAlive()) follow(level, world, w, p);
            return;
        }
        BlockPos at = BlockPos.of(w.at);
        if (!Presence.ready(level, at) || !Oddfolk.playerNear(level, at, 96)) return;
        Villager mc = there(level, w);
        if (mc == null) return;
        mc.setNoAi(true);
        Optional<BlockPos> head = w.straw ? Oddfolk.head(level, ModContent.STRAW_BED.get(), at) : Optional.empty();
        boolean asleep = Keys.isNight(level) && head.isPresent() && !w.surly();
        if (head.isPresent()) Oddfolk.sleep(mc, head.get(), asleep);
        else if (mc.isSleeping()) mc.stopSleeping();
        if (asleep) return;
        mc.setPos(at.getX() + 0.5, at.getY() + (head.isPresent() ? 0.25 : 0), at.getZ() + 0.5);
        Oddfolk.watch(level, mc, 12);
        if (w.surly() && Keys.isNight(level)) take(level, world, w, mc);
    }

    private static Villager there(ServerLevel level, Wild w) {
        UUID id = UUID.fromString(w.id);
        Entity e = level.getEntity(id);
        if (e != null) return Oddfolk.is(e, "vagrant") ? (Villager) e : null;
        BlockPos at = BlockPos.of(w.at);
        return Oddfolk.stand(level, id, "vagrant", w.name(), at.getX() + 0.5, at.getY() + 0.25, at.getZ() + 0.5);
    }

    private static void leave(ServerLevel level, ShopWorld world, Wild w) {
        strike(level, w);
        Entity e = level.getEntity(UUID.fromString(w.id));
        if (Oddfolk.is(e, "vagrant")) Oddfolk.vanish(level, e);
        world.odd.woods.remove(w.id);
        world.setDirty();
    }

    /** Once a night, something to eat from whoever is within reach. */
    private static void take(ServerLevel level, ShopWorld world, Wild w, Villager mc) {
        int date = FarVillages.date(level);
        if (w.lastTook == date || !(level.getNearestPlayer(mc, TAKES) instanceof ServerPlayer p) || !p.gameMode.isSurvival()) return;
        for (ItemStack s : p.getInventory().items) {
            if (Hikers.foodOf(s).isEmpty()) continue;
            Component what = s.getHoverName();
            s.shrink(1);
            w.lastTook = date;
            world.setDirty();
            level.playSound(null, mc.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 1f, 0.8f);
            p.sendSystemMessage(Component.translatable("busybusiness.vagrant.wild.took", w.name(), what));
            return;
        }
    }

    // ---------------------------------------------------------------- following the player

    private static void follow(ServerLevel level, ShopWorld world, Wild w, ServerPlayer p) {
        BlockPos at = BlockPos.of(w.at);
        if (Oddfolk.flat(at, p.blockPosition()) > LOST * LOST) {
            stay(level, world, w);
            p.sendSystemMessage(Component.translatable("busybusiness.vagrant.wild.lost", w.name()));
            return;
        }
        ShopWorld.VillageEntry v = world.villages.values().stream()
                .filter(x -> x.life != null && Oddfolk.flat(x.bell, p.blockPosition()) < ARRIVED * ARRIVED)
                .min(Comparator.comparingLong(x -> Oddfolk.flat(x.bell, p.blockPosition()))).orElse(null);
        if (v != null) {
            settleIn(level, world, w, v, p);
            return;
        }
        if (!level.isLoaded(at)) {
            if (!p.onGround()) return;
            w.at = p.blockPosition().asLong();
        }
        Villager mc = there(level, w);
        if (mc == null) return;
        mc.stopSleeping();
        mc.setNoAi(false);
        if (mc.distanceTo(p) > CATCHES_UP && p.onGround()) {
            // Behind the player if there is room, else right by them: never into a wall.
            var behind = p.position().subtract(p.getViewVector(1f).multiply(1, 0, 1).normalize().scale(3));
            BlockPos spot = BlockPos.containing(behind.x, p.getY(), behind.z);
            boolean free = level.getBlockState(spot).getCollisionShape(level, spot).isEmpty()
                    && level.getBlockState(spot.above()).getCollisionShape(level, spot.above()).isEmpty()
                    && level.getBlockState(spot.below()).isSolid();
            if (free) mc.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            else mc.teleportTo(p.getX(), p.getY(), p.getZ());
        }
        w.at = mc.blockPosition().asLong();
        world.setDirty();
        if (mc.distanceTo(p) > 4) mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(p, 0.75f, 3));
        else mc.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    /** They stop following and lie down where they are. */
    private static void stay(ServerLevel level, ShopWorld world, Wild w) {
        w.follows = null;
        w.until = FarVillages.date(level) + STAYS;
        settle(level, w);
        world.setDirty();
    }

    /** In a village at last: from now on they are one of its vagrants, with the meals they have had. */
    private static void settleIn(ServerLevel level, ShopWorld world, Wild w, ShopWorld.VillageEntry v, ServerPlayer p) {
        UUID id = UUID.fromString(w.id);
        v.life.takeIn(ShopService.today(v), id, w.given, w.surname, w.meals, w.lastFed == FarVillages.date(level),
                new Random(id.getMostSignificantBits()));
        leave(level, world, w);
        Oddfolk.say(p, w.name(), Component.translatable("busybusiness.vagrant.wild.arrived"));
        p.sendSystemMessage(Component.translatable("busybusiness.vagrant.wild.arrived.how", w.meals, Vagrants.MEALS));
    }

    // ---------------------------------------------------------------- talking

    /** Returns false if they are not one of the woods. Public for the game tests. */
    public static boolean talk(ServerLevel level, ServerPlayer player, Entity target) {
        ShopWorld world = ShopWorld.get(level);
        Wild w = world.odd.woods.get(target.getUUID().toString());
        if (w == null) return false;
        Component name = w.name();
        boolean food = Hikers.foodOf(player.getMainHandItem()).isPresent();
        if (w.surly()) {
            Oddfolk.say(player, name, Component.translatable(food ? "busybusiness.vagrant.refuses" : "busybusiness.vagrant.surly"));
            return true;
        }
        int date = FarVillages.date(level);
        if (food && w.lastFed == date) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.enough"));
        } else if (food) {
            player.getMainHandItem().consume(1, player);
            w.lastFed = date;
            w.meals = Math.min(Vagrants.MEALS, w.meals + 1);
            w.until = date + STAYS;
            world.setDirty();
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 1f, 1f);
            Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.thanks", w.meals, Vagrants.MEALS));
        } else if (w.follows == null) {
            Oddfolk.say(player, name, Component.translatable("busybusiness.vagrant.wild.story." + w.story));
        }
        if (w.meals == 0) {
            player.sendSystemMessage(Component.translatable("busybusiness.vagrant.wild.hungry"));
            return true;
        }
        String say = w.follows == null ? "busybusiness.vagrant.wild.come" : "busybusiness.vagrant.wild.wait";
        Oddfolk.options(player, List.of(Oddfolk.option(Vagabonds.COMMAND + " " + w.id,
                Component.translatable(say), Component.translatable(say + ".hint"))));
        return true;
    }

    /** They come with the player, or stop coming. Empty if they are not one of the woods. */
    static Optional<Integer> choose(ServerPlayer player, UUID id) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Wild w = world.odd.woods.get(id.toString());
        if (w == null) return Optional.empty();
        Entity e = level.getEntity(id);
        if (e == null || e.distanceTo(player) > 8 || w.surly() || w.meals == 0) return Optional.of(0);
        if (w.follows == null) {
            strike(level, w);
            w.follows = player.getUUID().toString();
            world.setDirty();
            Oddfolk.say(player, w.name(), Component.translatable("busybusiness.vagrant.wild.follows"));
        } else if (w.follows.equals(player.getUUID().toString())) {
            stay(level, world, w);
            Oddfolk.say(player, w.name(), Component.translatable("busybusiness.vagrant.wild.waits"));
        } else {
            return Optional.of(0);
        }
        return Optional.of(1);
    }
}
