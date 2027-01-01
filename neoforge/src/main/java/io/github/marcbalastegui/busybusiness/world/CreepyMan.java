package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The creepy man (Marc, 17 and 31 Dec): in towns and cities, a house of reinforced wood, always locked, with somebody looking
 * out of its window. As a child he slipped out, pillagers nearly killed him, and killed his mother, who had gone to save him;
 * he got away with his face painted grey like theirs, and it never quite came off. He does not go out, but for one thing: when
 * pillagers come to the village, he goes for them with an axe in each hand. Those he takes alive are in the cells of his cellar,
 * under a trapdoor and a carpet. Whoever gets into his house he tries to kill, and nobody wins his trust. He may die, and then
 * he does not come back.
 */
public final class CreepyMan {
    private CreepyMan() {}

    public static final String KIND = "creepy", CAPTIVE = "captive", FREED = "freed";

    /** Saved as JSON; where the house stands is in {@link Town.Places}. */
    public static final class House {
        /** Dead: the house is nobody's. */
        public boolean solved;
        /** The pillagers he still keeps. */
        public int captives = CELLS;
        /** Whether the cellar has its cells: that of a house from before them is made again. */
        public boolean cells;
        /** Until which day of the village the pillagers are grateful for those let go, and seldom come. */
        public int gratefulUntil;
    }

    /** The house: across, over the ground, and from front to back; the cellar's floor and ceiling under it. */
    static final int W = 7, H = 5, D = 7;
    private static final int FLOOR = -6, CEILING = -2;
    private static final double SEEN = 64;
    /** His figures, all of them a proposal: cells, health, what a blow of his does, ticks between two and how far he reaches. */
    public static final int CELLS = 3;
    private static final float HEALTH = 60, BLOW = 8;
    private static final int EVERY = 20;
    private static final double REACH = 2.6, RUN = 0.65;
    /** Asleep, he wakes up if somebody who does not go on tiptoe is this near. */
    private static final double HEARS = 5;
    /** Ticks he takes to come down to the cellar or up from it, to go back home, and for who is let go to be out of sight. */
    private static final int STAIRS = 40, HOME = 1200, FLIGHT = 300, STUCK = 200;

    /** Days with few assaults for each pillager let go. A proposal. */
    public static final int GRATEFUL_DAYS = 10;

    static boolean grateful(ShopWorld world, ShopWorld.VillageEntry v, int today) {
        House h = world.odd.houses.get(String.valueOf(v.bell.asLong()));
        return h != null && today < h.gratefulUntil;
    }

    /** What he is at, if he is not at his window. Not saved: after loading he is at home. */
    private static final class Fury {
        /** Out of the house, because of a raid. */
        boolean out;
        /** The player he is after. */
        UUID foe;
        long nextBlow, apart, calm;
        /** The raider he is after, how near he has got and since when; and those he could not get at, until when. */
        UUID prey;
        double least;
        long since;
        final Map<UUID, Long> outOfReach = new HashMap<>();
        /** The doors he has opened and has still to shut behind him. */
        final Set<BlockPos> doors = new HashSet<>();
    }

    /** Those inside his house now, so that going in is told once; and him, by bell; and those who run. Not saved. */
    private static final Set<String> INSIDE = new HashSet<>();
    private static final Map<BlockPos, UUID> HIM = new HashMap<>();
    private static final Map<BlockPos, Fury> FURIES = new HashMap<>();
    private static final Map<UUID, Long> RUNNING = new HashMap<>();

    /** Whether he no longer lives there. */
    static boolean isGone(ServerLevel level, ShopWorld.VillageEntry v) {
        House h = ShopWorld.get(level).odd.houses.get(String.valueOf(v.bell.asLong()));
        return h == null || h.solved;
    }

    /** For trying it out ({@code /busybusiness creepy}) and the game tests: his house now. */
    public static Optional<BlockPos> build(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.creepy != null) return Optional.empty();
        Town.site(level, v, W, D, H, List.of()).ifPresent(p -> {
            v.town.creepy = p;
            raise(level, v, p);
        });
        return Optional.ofNullable(v.town.creepy).map(p -> p.spot("door", 2, 0, 0));
    }

    /** Where things are in his house, for the game tests: the window he looks out of, the trapdoor and the cellar. */
    public static BlockPos spot(ShopWorld.VillageEntry v, int a, int y, int b) { return v.town.creepy.at(a, y, b); }

    static BoundingBox box(Town.Place p) {
        if (p.design() != null) return p.box(W, H, D);
        return BoundingBox.fromCorners(p.at(0, FLOOR, 0), p.at(W - 1, H - 1, D - 1));
    }

    /** The cellar's own frame: that of the house, or in a house somebody else designed, where its "cellar" is. */
    private static Town.Place cellarOf(Town.Place p) {
        return p.design() == null ? p : new Town.Place(p.spot("cellar", 0, 0, 0), p.rotation());
    }

    // ---------------------------------------------------------------- the house

    /** Puts up his house here. Called by the town, and by the debug command. */
    static void raise(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p) {
        House h = new House();
        Block wood = ModContent.REINFORCED_PLANKS.get();
        // In a house somebody else designed, only what is under the floor is made here.
        boolean designed = p.design() != null;
        Town.Place house = p;
        p = cellarOf(p);
        for (int a = 0; a < W; a++) {
            for (int b = 0; b < D; b++) {
                boolean wall = a == 0 || a == W - 1 || b == 0 || b == D - 1;
                for (int y = FLOOR; y < (designed ? 0 : H); y++) {
                    Block block = y == FLOOR ? Blocks.COBBLED_DEEPSLATE
                            : y < CEILING ? wall ? Blocks.COBBLED_DEEPSLATE : Blocks.AIR
                            : y < 0 ? wood : y < 3 ? wall ? wood : Blocks.AIR
                            : y == 3 ? wood : wall ? Blocks.AIR : Blocks.DARK_OAK_SLAB;
                    Town.set(level, p, a, y, b, block);
                }
            }
        }
        if (!designed) {
        // The window he looks out of, by the door; another at the back.
        BlockState pane = Blocks.GRAY_STAINED_GLASS_PANE.defaultBlockState();
        Town.set(level, p, 5, 1, 0, pane);
        Town.set(level, p, 4, 1, 0, pane);
        Town.set(level, p, 1, 1, D - 1, pane);
        Town.hang(level, p, 2, 0, ModContent.REINFORCED_DOOR.get());
        Town.set(level, p, 3, 2, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        Town.set(level, p, 5, 0, 2, Blocks.COBWEB);
        Town.set(level, p, 1, 0, 1, Blocks.COMPOSTER);
        Town.set(level, p, 1, 2, 1, Blocks.COBWEB);
        BlockState bed = ModContent.STRAW_BED.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
        Town.raw(level, p, 1, 0, 4, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        Town.raw(level, p, 1, 0, 5, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
        // The way down: a ladder against the back wall, a trapdoor in the floor, and a carpet over it all.
        for (int y = FLOOR + 1; y <= CEILING; y++) {
            Town.set(level, p, 5, y, 5, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        }
        Town.raw(level, p, 5, -1, 5, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, Direction.NORTH)
                .setValue(TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        for (int a = 3; a <= 5; a++) {
            for (int b = 4; b <= 5; b++) Town.raw(level, p, a, 0, b, Blocks.BROWN_CARPET.defaultBlockState());
        }
        furnish(level, p);
        h.cells = true;
        BuildingSite.freeTrapped(level, house.box(W, H, D));
        ShopWorld.get(level).odd.houses.put(String.valueOf(v.bell.asLong()), h);
        ShopWorld.get(level).setDirty();
    }

    /** Where whoever is in this cell stands. */
    static BlockPos cell(Town.Place p, int i) { return cellarOf(p).at(1, FLOOR + 1, 1 + 2 * i); }

    /** Three cells along a wall, and what he has for those in them. */
    private static void furnish(ServerLevel level, Town.Place p) {
        int y = FLOOR + 1;
        Block bars = ModContent.REINFORCED_BARS.get();
        for (int a = 1; a < W - 1; a++) {
            for (int b = 1; b < D - 1; b++) {
                Town.set(level, p, a, FLOOR, b, Blocks.COBBLED_DEEPSLATE);
                if (a == 5 && b == 5) continue; // the ladder
                for (int i = 0; i < CEILING - y; i++) {
                    BlockPos at = p.at(a, y + i, b);
                    if (level.getBlockEntity(at) instanceof net.minecraft.world.Container c) net.minecraft.world.Containers.dropContents(level, at, c);
                    Town.set(level, p, a, y + i, b, a == 1 && b % 2 == 0 ? Blocks.COBBLED_DEEPSLATE : a == 2 ? bars : Blocks.AIR);
                }
            }
        }
        for (int b = 1; b < D - 1; b += 2) Town.set(level, p, 1, FLOOR, b, Blocks.HAY_BLOCK);
        Town.set(level, p, 3, CEILING - 1, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        Town.set(level, p, 5, y, 1, Blocks.GRINDSTONE.defaultBlockState().setValue(
                net.minecraft.world.level.block.GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        Town.set(level, p, 4, y, 1, Blocks.CAULDRON);
        Town.set(level, p, 5, CEILING - 1, 2, Blocks.CHAIN);
        Town.set(level, p, 5, CEILING - 1, 3, Blocks.CHAIN);
        Town.set(level, p, 5, y, 3, Blocks.COBWEB);
    }

    // ---------------------------------------------------------------- him

    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            House h = world.odd.houses.get(String.valueOf(v.bell.asLong()));
            Town.Place p = v.town.creepy;
            if (h == null || p == null || v.life == null || !Presence.ready(level, p.origin(), 1)) continue;
            if (!Oddfolk.playerNear(level, p.origin(), SEEN)) continue;
            if (!h.cells) {
                // Of before the cells: whatever he hid there is no more, and neither is he if he had been found out.
                if (h.solved) h.captives = 0;
                else furnish(level, cellarOf(p));
                h.cells = true;
                world.setDirty();
            }
            captives(level, v, h, p);
            if (h.solved) continue;
            Villager him = him(level, v, p);
            Fury f = FURIES.computeIfAbsent(v.bell, k -> new Fury());
            if (!f.out && danger(level, v)) goOut(level, v, p, him, f);
            if (f.out) continue;
            visitors(level, v, p, him, f);
            if (f.foe != null) continue;
            boolean feast = Feasts.isOn(level, v);
            Oddfolk.sleep(him, p.spot("bed", 1, 0, 5), Keys.isNight(level) && !feast);
            if (!him.isSleeping() && !feast) {
                BlockPos window = p.spot("window", 5, 0, 1);
                him.setPos(window.getX() + 0.5, window.getY(), window.getZ() + 0.5);
                Oddfolk.watch(level, him, 24);
            }
        }
    }

    /** Ticks for one turn of his round of the room, and for one spin on himself; how often he shouts, more or less. */
    private static final int ROUND = 60, SPIN = 16, SHOUTS = 70;

    /** Every tick: he fights, if he has to; and the music of the feast drives him mad, and he goes round and round his house shouting (Marc, 21 Dec). */
    static void steer(ServerLevel level, ShopWorld world) {
        flee(level);
        for (var e : HIM.entrySet()) {
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || v.town.creepy == null || !(level.getEntity(e.getValue()) instanceof Villager him) || !him.isAlive()) continue;
            Fury f = FURIES.get(e.getKey());
            if (f != null && (f.out || f.foe != null)) {
                rage(level, v, him, f);
                continue;
            }
            if (him.isSleeping() || !Feasts.isOn(level, v)) continue;
            long t = level.getGameTime();
            double a = Math.PI * 2 * (t % ROUND) / ROUND;
            BlockPos middle = v.town.creepy.spot("middle", 3, 0, 3);
            him.setPos(middle.getX() + 0.5 + Math.cos(a) * 1.1, middle.getY(), middle.getZ() + 0.5 + Math.sin(a) * 1.1);
            Oddfolk.turn(him, (t % SPIN) * 360f / SPIN);
            if (level.random.nextInt(SHOUTS) != 0) continue;
            level.playSound(null, him.blockPosition(), level.random.nextBoolean() ? SoundEvents.VILLAGER_HURT : SoundEvents.VILLAGER_NO,
                    SoundSource.NEUTRAL, 2.5f, 0.45f + level.random.nextFloat() * 0.3f);
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, him.getX(), him.getY() + 2, him.getZ(), 4, 0.4, 0.2, 0.4, 0);
            for (ServerPlayer near : level.players()) {
                if (near.distanceTo(him) < 16) Oddfolk.say(near, him.getDisplayName(),
                        Component.translatable("busybusiness.creepy.feast." + level.random.nextInt(3)));
            }
        }
    }

    private static Villager him(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p) {
        // Out in the village he may be a long way from his window.
        if (HIM.get(v.bell) != null && level.getEntity(HIM.get(v.bell)) instanceof Villager mc && mc.isAlive()) return mc;
        FURIES.remove(v.bell);
        BlockPos at = p.spot("window", 5, 0, 1);
        Optional<Villager> there = Presence.only(level.getEntitiesOfClass(Villager.class,
                new net.minecraft.world.phys.AABB(at).inflate(16), x -> x.isAlive() && Oddfolk.is(x, KIND)), at);
        if (there.isPresent()) {
            HIM.put(v.bell, there.get().getUUID());
            return there.get();
        }
        Villager mc = Oddfolk.stand(level, null, KIND, Component.translatable("busybusiness.creepy.name"),
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mc.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
        mc.setInvulnerable(false);
        mc.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
        mc.setHealth(HEALTH);
        HIM.put(v.bell, mc.getUUID());
        return mc;
    }

    /** Going in smells; and whoever he sees in his house, or hears while he sleeps, he goes for. */
    private static void visitors(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p, Villager him, Fury f) {
        BoundingBox all = box(p);
        for (ServerPlayer player : level.players()) {
            String key = v.bell.asLong() + "/" + player.getUUID();
            if (player.isSpectator() || !all.isInside(player.blockPosition())) {
                INSIDE.remove(key);
                continue;
            }
            if (INSIDE.add(key)) player.displayClientMessage(Component.translatable("busybusiness.creepy.smell"), true);
            level.sendParticles(player, ParticleTypes.MYCELIUM, false, player.getX(), player.getY() + 1, player.getZ(), 12, 1.5, 0.8, 1.5, 0);
            if (f.foe != null || !Crimes.counts(player) || Math.abs(player.getY() - him.getY()) > 2.5) continue;
            if (him.isSleeping() ? player.isCrouching() || player.distanceTo(him) > HEARS : !him.hasLineOfSight(player)) continue;
            Crimes.caught(level, player, v, Crime.BREAK_IN);
            goFor(level, him, f, player);
        }
    }

    // ---------------------------------------------------------------- the two axes

    /** Pillagers are at the village: a raid, or a band. */
    private static boolean danger(ServerLevel level, ShopWorld.VillageEntry v) {
        Raid raid = level.getRaidAt(v.bell);
        return raid != null && raid.isStarted() && !raid.isOver() && !raid.isStopped() || !Assaults.band(level, v).isEmpty();
    }

    private static Optional<LivingEntity> nearest(ServerLevel level, ShopWorld.VillageEntry v, Villager him, Fury f) {
        List<LivingEntity> all = new ArrayList<>(Assaults.band(level, v));
        Raid raid = level.getRaidAt(v.bell);
        if (raid != null) all.addAll(raid.getAllRaiders());
        return all.stream().filter(x -> x.isAlive() && x.level() == level && f.outOfReach.getOrDefault(x.getUUID(), 0L) < level.getGameTime())
                .min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(him)));
    }

    private static void arm(ServerLevel level, Villager him) {
        if (him.isSleeping()) him.stopSleeping();
        him.setNoAi(false);
        still(level, him);
        him.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        him.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.IRON_AXE));
        him.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(96); // how far he finds his way
        him.setDropChance(EquipmentSlot.MAINHAND, 0);
        him.setDropChance(EquipmentSlot.OFFHAND, 0);
        level.playSound(null, him.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.HOSTILE, 2.5f, 0.5f);
    }

    /** A villager's own mind would have him run from them. */
    @SuppressWarnings("unchecked")
    private static void still(ServerLevel level, Villager him) {
        var brain = (net.minecraft.world.entity.ai.Brain<Villager>) (net.minecraft.world.entity.ai.Brain<?>) him.getBrain();
        brain.stopAll(level, him);
        brain.removeAllBehaviors();
    }

    private static void goFor(ServerLevel level, Villager him, Fury f, ServerPlayer player) {
        if (f.foe == null) Oddfolk.say(player, him.getDisplayName(), Component.translatable("busybusiness.creepy.shouts"));
        f.foe = player.getUUID();
        f.apart = 0;
        arm(level, him);
    }

    private static void goOut(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p, Villager him, Fury f) {
        BlockPos door = p.spot("out", 2, 0, -2), out = CustomerVisits.standable(level, door);
        if (out == null) return;
        f.out = true;
        f.foe = null;
        f.calm = 0;
        arm(level, him);
        him.setPos(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        level.playSound(null, out, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 2f, 0.6f);
        for (ServerPlayer near : level.players()) {
            if (near.blockPosition().closerThan(out, SEEN)) near.displayClientMessage(Component.translatable("busybusiness.creepy.out"), true);
        }
    }

    private static void goHome(ServerLevel level, ShopWorld.VillageEntry v, Villager him, Fury f) {
        f.out = false;
        f.foe = null;
        him.getNavigation().stop();
        for (BlockPos door : f.doors) shut(level, him, door);
        f.doors.clear();
        him.setAggressive(false);
        him.setNoAi(true);
        him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        him.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        him.setHealth(HEALTH);
        BlockPos window = v.town.creepy.spot("window", 5, 0, 1);
        him.setPos(window.getX() + 0.5, window.getY(), window.getZ() + 0.5);
    }

    private static void rage(ServerLevel level, ShopWorld.VillageEntry v, Villager him, Fury f) {
        still(level, him);
        doors(level, him, f);
        Town.Place p = v.town.creepy;
        if (f.foe != null) {
            ServerPlayer foe = level.getServer().getPlayerList().getPlayer(f.foe);
            boolean here = foe != null && foe.level() == level && foe.isAlive() && Crimes.counts(foe)
                    && (f.out ? foe.distanceTo(him) < 24 : box(p).isInside(foe.blockPosition()));
            if (!here) {
                f.foe = null;
                if (!f.out) goHome(level, v, him, f);
                return;
            }
            if (!f.out && Math.abs(foe.getY() - him.getY()) > 2.5) {
                // By the ladder, which he does not take well by himself.
                him.getNavigation().stop();
                if (++f.apart < STAIRS) return;
                BlockPos to = foe.getY() < him.getY() ? cellarOf(p).at(4, FLOOR + 1, 5) : p.spot("middle", 3, 0, 3);
                him.setPos(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                level.playSound(null, to, SoundEvents.LADDER_STEP, SoundSource.HOSTILE, 2f, 0.6f);
            }
            f.apart = 0;
            strike(level, him, f, foe);
            return;
        }
        Optional<LivingEntity> prey = nearest(level, v, him, f);
        if (prey.isPresent()) {
            f.calm = 0;
            LivingEntity x = prey.get();
            double d = x.distanceTo(him);
            if (!x.getUUID().equals(f.prey) || d < f.least - 1 || d < REACH) {
                f.prey = x.getUUID();
                f.least = d;
                f.since = level.getGameTime();
            } else if (level.getGameTime() - f.since > STUCK) {
                f.outOfReach.put(f.prey, level.getGameTime() + STUCK); // up on a roof, say: another one
                f.prey = null;
                return;
            }
            strike(level, him, f, x);
            return;
        }
        him.setAggressive(false);
        if (danger(level, v)) return; // more of them are on their way
        BlockPos door = p.spot("out", 2, 0, -2);
        if (++f.calm > HOME || him.blockPosition().closerThan(door, 3)) goHome(level, v, him, f);
        else if (f.calm % 20 == 1) him.getNavigation().moveTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, RUN);
    }

    /** Opening doors is a thing of the villager's mind he has not got while in a rage: he opens those on his way, and shuts them behind him. */
    private static void doors(ServerLevel level, Villager him, Fury f) {
        f.doors.removeIf(door -> {
            boolean past = !door.closerToCenterThan(him.position(), 2.5);
            if (past) shut(level, him, door);
            return past;
        });
        var path = him.getNavigation().getPath();
        if (path == null || path.isDone()) return;
        for (int i = Math.max(0, path.getNextNodeIndex() - 1); i <= path.getNextNodeIndex() && i < path.getNodeCount(); i++) {
            BlockPos at = path.getNodePos(i);
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof DoorBlock door) || !door.type().canOpenByHand() || state.getValue(DoorBlock.OPEN)
                    || !at.closerToCenterThan(him.position(), 2)) continue;
            door.setOpen(him, level, state, at, true);
            f.doors.add(at);
        }
    }

    private static void shut(ServerLevel level, Villager him, BlockPos at) {
        BlockState state = level.getBlockState(at);
        if (state.getBlock() instanceof DoorBlock door && state.getValue(DoorBlock.OPEN)) door.setOpen(him, level, state, at, false);
    }

    private static void strike(ServerLevel level, Villager him, Fury f, LivingEntity at) {
        him.getLookControl().setLookAt(at, 60, 60);
        boolean near = him.distanceTo(at) < REACH && him.hasLineOfSight(at);
        him.setAggressive(near);
        long now = level.getGameTime();
        if (!near) {
            if (now % (him.distanceTo(at) > 16 ? 20 : 5) == 0) him.getNavigation().moveTo(at, RUN);
            return;
        }
        him.getNavigation().stop();
        if (now < f.nextBlow) return;
        f.nextBlow = now + EVERY;
        at.hurt(level.damageSources().mobAttack(him), BLOW);
        level.playSound(null, him.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 1f, 0.7f);
    }

    /** Within his four walls only a player can hurt him, and pays for it. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!Oddfolk.is(event.getEntity(), KIND) || !(event.getEntity() instanceof Villager him) || !(him.level() instanceof ServerLevel level)
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Fury f = FURIES.computeIfAbsent(BlockPos.of(him.getPersistentData().getLong(Oddfolk.TAG + "_bell")), k -> new Fury());
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            if (Crimes.counts(player) && f.foe == null) goFor(level, him, f, player);
        } else if (!f.out) event.setCanceled(true);
    }

    /** He is dead, and does not come back; those in the cells wait for somebody to open them. */
    public static void onDeath(LivingDeathEvent event) {
        if (!Oddfolk.is(event.getEntity(), KIND) || !(event.getEntity().level() instanceof ServerLevel level)) return;
        ShopWorld world = ShopWorld.get(level);
        BlockPos bell = BlockPos.of(event.getEntity().getPersistentData().getLong(Oddfolk.TAG + "_bell"));
        House h = world.odd.houses.get(String.valueOf(bell.asLong()));
        if (h == null) return;
        h.solved = true;
        HIM.remove(bell);
        FURIES.remove(bell);
        world.setDirty();
        for (ServerPlayer near : level.players()) {
            if (near.distanceTo(event.getEntity()) < SEEN) near.sendSystemMessage(Component.translatable("busybusiness.creepy.dead"));
        }
    }

    // ---------------------------------------------------------------- those in the cells

    private static void captives(ServerLevel level, ShopWorld.VillageEntry v, House h, Town.Place p) {
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return; // the game itself would take them away, over and over
        List<Pillager> there = level.getEntitiesOfClass(Pillager.class, new net.minecraft.world.phys.AABB(cell(p, 1)).inflate(6),
                x -> x.isAlive() && Oddfolk.is(x, CAPTIVE));
        for (int i = CELLS - h.captives; i < CELLS; i++) {
            BlockPos at = cell(p, i);
            List<Pillager> in = there.stream().filter(x -> x.blockPosition().equals(at)).toList();
            for (int k = 1; k < in.size(); k++) in.get(k).discard();
            if (!in.isEmpty()) continue;
            Pillager x = EntityType.PILLAGER.create(level);
            x.setNoAi(true);
            x.setInvulnerable(true);
            x.setCanJoinRaid(false);
            x.setPersistenceRequired();
            x.getPersistentData().putString(Oddfolk.TAG, CAPTIVE);
            x.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
            float yaw = cellarOf(p).rotation().rotate(Direction.EAST).toYRot();
            x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
            x.setYHeadRot(yaw);
            x.setYBodyRot(yaw);
            level.addFreshEntity(x);
        }
    }

    /** Nobody goes for those in the cells, nor for the ones let go: the golems would stand over the cellar for good. */
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity to = event.getNewAboutToBeSetTarget();
        if (Oddfolk.is(to, CAPTIVE) || Oddfolk.is(to, FREED) || Oddfolk.is(event.getEntity(), FREED)) event.setCanceled(true);
    }

    /** Let go, he makes for the country without looking back. */
    private static void free(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, House h, ServerPlayer player, Pillager x) {
        // Always from the first cell on, so that how many are left says which.
        List<Pillager> all = new ArrayList<>(level.getEntitiesOfClass(Pillager.class, x.getBoundingBox().inflate(6), y -> y.isAlive() && Oddfolk.is(y, CAPTIVE)));
        BlockPos first = cell(v.town.creepy, CELLS - h.captives);
        all.stream().filter(y -> y != x && y.blockPosition().equals(first)).forEach(y -> y.setPos(x.position()));
        h.captives--;
        int today = ShopService.today(v);
        h.gratefulUntil = Math.max(h.gratefulUntil, today) + GRATEFUL_DAYS;
        if (h.captives == 0) player.sendSystemMessage(Component.translatable("busybusiness.creepy.grateful", h.gratefulUntil - today));
        world.setDirty();
        Oddfolk.say(player, x.getDisplayName(), Component.translatable("busybusiness.creepy.freed." + level.random.nextInt(3)));
        level.playSound(null, x.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1f, 1.2f);
        x.getPersistentData().putString(Oddfolk.TAG, FREED);
        BlockPos out = CustomerVisits.standable(level, v.town.creepy.spot("out", 2, 0, -2));
        if (out == null) {
            Oddfolk.vanish(level, x);
            return;
        }
        x.removeAllGoals(g -> true);
        x.targetSelector.removeAllGoals(g -> true);
        x.setNoAi(false);
        x.setPos(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        RUNNING.put(x.getUUID(), level.getGameTime() + FLIGHT);
    }

    private static void flee(ServerLevel level) {
        for (var it = RUNNING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!(level.getEntity(e.getKey()) instanceof Pillager x)) {
                if (level.getGameTime() > e.getValue()) it.remove();
                continue;
            }
            if (level.getGameTime() > e.getValue()) {
                Oddfolk.vanish(level, x);
                it.remove();
            } else if (level.getGameTime() % 20 == 0) {
                ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(x.getPersistentData().getLong(Oddfolk.TAG + "_bell")));
                if (v == null) continue;
                Vec3 from = Vec3.atBottomCenterOf(v.bell);
                Vec3 to = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(x, 16, 7, from);
                if (to != null) x.getNavigation().moveTo(to.x, to.y, to.z, 1.1);
            }
        }
    }

    // ---------------------------------------------------------------- talking

    static void talk(ServerLevel level, ServerPlayer player, Entity target, String kind) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(target.getPersistentData().getLong(Oddfolk.TAG + "_bell")));
        House h = v == null ? null : world.odd.houses.get(String.valueOf(v.bell.asLong()));
        if (h == null || v.life == null) return;
        if (kind.equals(CAPTIVE) && target instanceof Pillager x) {
            if (h.captives > 0) free(level, world, v, h, player, x);
        } else if (kind.equals(KIND) && !h.solved) {
            Oddfolk.say(player, target.getDisplayName(), Component.translatable("busybusiness.creepy.says"));
        }
    }
}
