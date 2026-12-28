package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The great feast of each season (DESIGN.md 6, paso 8, point 6): from dusk to midnight the village's fire is a big
 * bonfire, two minstrels play on a stage, some neighbours sit and the rest dance round in a ring. The music is heard
 * {@link #HEARD} blocks away, and nobody sleeps within that (Marc, 17 Dec). Whoever comes is thought better of, as at
 * any campfire but more ({@link Town}). The minstrels are no neighbours and are not saved; the blocks put for the
 * night are noted in the village, and taken away when it is over or after loading.
 */
public final class Feasts {
    private Feasts() {}

    public static final String MINSTREL = BusyBusiness.MOD_ID + ":minstrel";
    /** The feast, in ticks of the day: from dusk to midnight. */
    static final int FROM = 12000, UNTIL = 18000;
    /** How far the music is heard: a sound of volume 3 carries 48 blocks in Minecraft. */
    static final int HEARD = 48;
    /** It waits this long for the minstrels if they are still on their way through the village ({@link Parade}). */
    static final int WAITS = 600;
    /** From the fire to the stage they take no longer than this. */
    private static final int CLIMB = 300;
    private static final float VOLUME = HEARD / 16f;
    /** How far from the fire the dancers go round, and how many ticks they take from one place to the next. */
    private static final int RING = 5, STEP_TICKS = 25;
    /** The stage: blocks across and deep. */
    private static final int STAGE_W = 3, STAGE_D = 2;

    /** One night's feast in one village. */
    private static final class Party {
        final ServerLevel level;
        final BlockPos fire;
        final List<BlockPos> ring;
        final List<UUID> dancers;
        final List<UUID> minstrels = new ArrayList<>();
        /** Those on their way to their place on the stage. */
        final Map<UUID, BlockPos> climbing = new HashMap<>();
        BlockPos stage;
        long since;

        Party(ServerLevel level, BlockPos fire, List<BlockPos> ring, List<UUID> dancers) {
            this.level = level;
            this.fire = fire;
            this.ring = ring;
            this.dancers = dancers;
            this.since = level.getGameTime();
        }
    }

    private static final Map<BlockPos, Party> PARTIES = new HashMap<>();
    /** For the debug command and the tests: until when (in game time, which no /time changes) this village has a feast whatever the date. */
    private static final Map<BlockPos, Long> FORCED = new HashMap<>();

    /** Today is a feast in this village, whatever its calendar says. */
    public static void force(ServerLevel level, ShopWorld.VillageEntry v) {
        FORCED.put(v.bell, level.getGameTime() + 24000L);
    }

    static boolean isForced(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getGameTime() < FORCED.getOrDefault(v.bell, 0L);
    }

    /** Whether today is the village's great feast. */
    static boolean isToday(ServerLevel level, ShopWorld.VillageEntry v) {
        return v.life != null && (v.life.isFeast(ShopService.today(v)) || isForced(level, v));
    }

    /** Whether the feast is on now: it is the night of the day, there is a fire and nobody has taken the village. */
    static boolean isOn(ServerLevel level, ShopWorld.VillageEntry v) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return time >= FROM && time < UNTIL && v.town.fire != null && isToday(level, v) && !Pillagers.occupied(v);
    }

    /** The feast's own name: "la Noche de las Hogueras". */
    static Component name(ShopWorld.VillageEntry v) { return name(v.life.feastName(ShopService.today(v))); }

    static Component name(String feast) { return Component.translatable("busybusiness.feast." + feast); }

    // ---------------------------------------------------------------- the night

    /** Every tick, after the gathering round the fire. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            BlockPos fire = v.town.fire;
            if (v.life == null || fire == null || !level.isLoaded(fire)) continue;
            Party p = PARTIES.get(v.bell);
            if (p != null && p.level != level) continue;
            if (!isOn(level, v) || !level.getBlockState(fire).is(Blocks.CAMPFIRE)) {
                if (p != null) end(level, v, p);
                else if (!v.town.feastBlocks.isEmpty()) clear(level, v); // the game was closed during a feast
                continue;
            }
            if (p == null) {
                if (Parade.stage(v.bell).orElse(null) == Parade.Stage.WALK && Math.floorMod(level.getDayTime(), 24000L) < FROM + WAITS) continue;
                p = start(level, v, fire);
                PARTIES.put(v.bell, p);
            }
            dance(level, p);
            if (climb(level, p)) play(level, p, v.life.culture());
        }
    }

    private static Party start(ServerLevel level, ShopWorld.VillageEntry v, BlockPos fire) {
        clear(level, v);
        List<Villager> here = Parade.handOver(level, v.bell);
        // The bonfire: four more fires round the village's, and its smoke seen from far off.
        level.setBlock(fire, level.getBlockState(fire).setValue(CampfireBlock.LIT, true)
                .setValue(CampfireBlock.SIGNAL_FIRE, true), Block.UPDATE_ALL);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos at = fire.relative(d);
            if (free(level, at)) put(level, v, at, Blocks.CAMPFIRE.defaultBlockState());
        }
        BlockPos[] stage = stage(level, v, fire);
        List<BlockPos> ring = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            double a = Math.PI * 2 * i / 32;
            BlockPos at = CustomerVisits.standable(level, fire.offset((int) Math.round(Math.cos(a) * RING), 0,
                    (int) Math.round(Math.sin(a) * RING)));
            if (at != null && !ring.contains(at) && !v.town.feastBlocks.contains(at.below())) ring.add(at);
        }
        List<UUID> dancers = new ArrayList<>();
        Set<UUID> seated = Town.seated(v.bell);
        for (Person x : v.life.people()) {
            if (x.isChild() || seated.contains(x.id()) || !(level.getEntity(x.id()) instanceof Villager mc) || !mc.isAlive()
                    || mc.isSleeping() || StaffService.hasTag(mc) || Mourning.isMourning(mc) || !mc.blockPosition().closerThan(fire, ShopService.radius(v))) continue;
            dancers.add(mc.getUUID());
        }
        // As many as fit with room to move.
        while (dancers.size() > ring.size() / 2) dancers.remove(dancers.size() - 1);
        Party p = new Party(level, fire, ring, dancers);
        for (int i = 0; i < 2; i++) {
            BlockPos at = stage != null ? stage[i] : i < ring.size() ? ring.get(i * ring.size() / 2) : null;
            if (at == null) continue;
            Villager m = here.isEmpty() ? minstrel(level, v, at, fire, Items.AIR) : here.get(i);
            if (m != null && !here.isEmpty()) p.climbing.put(m.getUUID(), at);
            if (m != null) p.minstrels.add(m.getUUID());
            p.stage = at;
        }
        if (p.stage == null) {
            p.stage = fire;
            here.forEach(Villager::discard);
        }
        tell(level, fire, Component.translatable("busybusiness.feast.starts", name(v)));
        ShopWorld.get(level).setDirty();
        return p;
    }

    /** Those who came through the village get up on the stage; whether both are there. */
    private static boolean climb(ServerLevel level, Party p) {
        for (UUID id : List.copyOf(p.climbing.keySet())) {
            BlockPos to = p.climbing.get(id);
            Vec3 at = Vec3.atBottomCenterOf(to);
            if (!(level.getEntity(id) instanceof Villager x)) {
                p.climbing.remove(id);
            } else if (x.position().closerThan(at, 0.6) || level.getGameTime() - p.since > CLIMB) {
                x.getNavigation().stop();
                x.setNoAi(true);
                x.setDeltaMovement(Vec3.ZERO);
                x.moveTo(at.x, at.y, at.z);
                Oddfolk.turn(x, (float) Math.toDegrees(Math.atan2(p.fire.getZ() - to.getZ(), p.fire.getX() - to.getX())) - 90f);
                p.climbing.remove(id);
            } else {
                Rites.own(level, x);
                Rites.go(level, x, at, 0.5, 20);
            }
        }
        for (int i = 0; i < p.minstrels.size(); i++) {
            if (p.climbing.containsKey(p.minstrels.get(i)) || !(level.getEntity(p.minstrels.get(i)) instanceof Villager x)) continue;
            Gestures.hold(level, x, i == 0 ? Gesture.LUTE : Gesture.HOLD, i == 0 ? Items.AIR : Items.NOTE_BLOCK);
        }
        return p.climbing.isEmpty();
    }

    private static void end(ServerLevel level, ShopWorld.VillageEntry v, Party p) {
        PARTIES.remove(v.bell);
        for (UUID id : p.minstrels) {
            Entity e = level.getEntity(id);
            if (e != null) e.discard();
        }
        for (UUID id : p.dancers) if (level.getEntity(id) instanceof Villager mc) CustomerVisits.release(mc);
        clear(level, v);
        tell(level, p.fire, Component.translatable("busybusiness.feast.ends"));
    }

    private static void tell(ServerLevel level, BlockPos fire, Component text) {
        for (ServerPlayer x : level.players()) {
            if (!x.isSpectator() && x.blockPosition().closerThan(fire, 96)) x.sendSystemMessage(text);
        }
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        BlockState here = level.getBlockState(at);
        return here.canBeReplaced() && here.getFluidState().isEmpty() && level.getBlockState(at.above()).isAir()
                && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    private static void put(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at, BlockState state) {
        level.setBlock(at, state, Block.UPDATE_ALL);
        v.town.feastBlocks.add(at.immutable());
    }

    /** Takes away what was put for the night, if it is still what was put. */
    private static void clear(ServerLevel level, ShopWorld.VillageEntry v) {
        Block boards = Town.Palette.of(v).roof();
        for (BlockPos at : v.town.feastBlocks) {
            BlockState s = level.getBlockState(at);
            if (s.is(Blocks.CAMPFIRE) || s.is(boards)) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (!v.town.feastBlocks.isEmpty()) ShopWorld.get(level).setDirty();
        v.town.feastBlocks.clear();
        BlockState fire = level.getBlockState(v.town.fire);
        if (fire.is(Blocks.CAMPFIRE) && fire.getValue(CampfireBlock.SIGNAL_FIRE)
                && !level.getBlockState(v.town.fire.below()).is(Blocks.HAY_BLOCK)) {
            level.setBlock(v.town.fire, fire.setValue(CampfireBlock.SIGNAL_FIRE, false), Block.UPDATE_ALL);
        }
    }

    /** A low stage of boards near the fire, where there is room: the two places on it, or null. */
    private static BlockPos[] stage(ServerLevel level, ShopWorld.VillageEntry v, BlockPos fire) {
        List<BoundingBox> taken = ProducerBuildings.taken(level, v);
        BoundingBox ring = new BoundingBox(fire).inflatedBy(RING);
        for (int r = RING + 1; r <= RING + 6; r++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                Direction along = side.getClockWise();
                for (int off = -4; off <= 4; off++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        List<BlockPos> boards = new ArrayList<>();
                        for (int a = -(STAGE_W / 2); a <= STAGE_W / 2; a++) {
                            for (int b = 0; b < STAGE_D; b++) {
                                BlockPos at = fire.relative(side, r + b).relative(along, off + a).above(dy);
                                if (free(level, at) && level.getBlockState(at.above(2)).isAir() && !ring.isInside(at)
                                        && at.distManhattan(v.bell) > 2
                                        && taken.stream().noneMatch(t -> t.intersects(at.getX(), at.getZ(), at.getX(), at.getZ()))) {
                                    boards.add(at);
                                }
                            }
                        }
                        if (boards.size() < STAGE_W * STAGE_D) continue;
                        BlockState board = Town.Palette.of(v).roof().defaultBlockState();
                        boards.forEach(at -> put(level, v, at, board));
                        BlockPos middle = fire.relative(side, r).relative(along, off).above(dy + 1);
                        return new BlockPos[] {middle.relative(along, -1), middle.relative(along, 1)};
                    }
                }
            }
        }
        return null;
    }

    static Villager minstrel(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at, BlockPos fire, net.minecraft.world.item.Item plays) {
        Villager x = EntityType.VILLAGER.create(level);
        if (x == null) return null;
        x.setVillagerData(x.getVillagerData().setType(Neighbours.looks(level.getBiome(at))).setProfession(VillagerProfession.NITWIT));
        x.setCustomName(Component.translatable("busybusiness.minstrel.name"));
        x.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(plays));
        x.setNoAi(true);
        x.setInvulnerable(true);
        float yaw = (float) Math.toDegrees(Math.atan2(-(fire.getX() - at.getX()), fire.getZ() - at.getZ()));
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        x.setYHeadRot(yaw);
        x.setYBodyRot(yaw);
        x.getPersistentData().putLong(MINSTREL, v.bell.asLong());
        level.addFreshEntity(x);
        return x;
    }

    /** The dancers go round the fire in a ring, hopping. */
    private static void dance(ServerLevel level, Party p) {
        int size = p.ring.size();
        if (size == 0) return;
        long step = (level.getGameTime() - p.since) / STEP_TICKS;
        for (int i = 0; i < p.dancers.size(); i++) {
            if (!(level.getEntity(p.dancers.get(i)) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping() || mc.isPassenger()) continue;
            var brain = mc.getBrain();
            if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID)) continue;
            BlockPos to = p.ring.get((int) ((step + (long) i * size / p.dancers.size()) % size));
            CustomerVisits.hold(mc, to, p.fire);
            if (mc.blockPosition().closerThan(p.fire, RING + 3)) Gestures.hold(level, mc, Gesture.DANCE);
            if (mc.onGround() && mc.blockPosition().closerThan(p.fire, RING + 3) && level.random.nextInt(50) == 0) mc.getJumpControl().jump();
        }
        if (level.getGameTime() % 5 == 0) {
            level.sendParticles(ParticleTypes.FLAME, p.fire.getX() + 0.5, p.fire.getY() + 1.2, p.fire.getZ() + 0.5, 8, 0.6, 0.7, 0.6, 0.02);
        }
        if (level.getGameTime() % 90 == 0 && !p.dancers.isEmpty()
                && level.getEntity(p.dancers.get(level.random.nextInt(p.dancers.size()))) instanceof Villager mc) {
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, mc.getVoicePitch());
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mc.getX(), mc.getY() + 2, mc.getZ(), 5, 0.3, 0.3, 0.3, 0);
        }
    }

    // ---------------------------------------------------------------- the music

    /** The tune (an original one), in steps of the village's scale; R is a rest. Six to a bar, each half played twice. */
    private static final int R = -1;
    private static final int[] TUNE_A = {0, 2, 4, 4, 3, 2, 3, R, 1, 1, R, R, 0, 2, 4, 7, 6, 4, 5, R, 4, 4, R, R};
    private static final int[] TUNE_B = {7, R, 7, 6, 5, 4, 5, R, 3, 3, R, R, 4, 3, 2, 3, 2, 1, 0, R, 0, 0, R, R};
    private static final int[] BASS_A = {0, 4, 0, 4}, BASS_B = {0, 3, 4, 0};
    private static final int NOTE_TICKS = 4;

    /** The scale of each village's music, in semitones. */
    static int[] scale(String culture) {
        return switch (culture) {
            case "desert" -> new int[] {0, 1, 4, 5, 7, 8, 10, 12};
            case "savanna" -> new int[] {0, 2, 4, 5, 7, 9, 11, 12};
            case "taiga" -> new int[] {0, 2, 3, 5, 7, 9, 10, 12};
            case "snowy" -> new int[] {0, 2, 3, 5, 7, 8, 10, 12};
            default -> new int[] {0, 2, 4, 5, 7, 9, 10, 12};
        };
    }

    static SoundEvent lead(String culture) {
        return (switch (culture) {
            case "desert" -> SoundEvents.NOTE_BLOCK_GUITAR;
            case "savanna" -> SoundEvents.NOTE_BLOCK_XYLOPHONE;
            case "snowy" -> SoundEvents.NOTE_BLOCK_CHIME;
            case "west" -> SoundEvents.NOTE_BLOCK_BANJO;
            default -> SoundEvents.NOTE_BLOCK_FLUTE;
        }).value();
    }

    private static void play(ServerLevel level, Party p, String culture) {
        long t = level.getGameTime() - p.since;
        if (t % NOTE_TICKS != 0) return;
        int beat = (int) (t / NOTE_TICKS % (4 * TUNE_A.length));
        boolean second = beat >= 2 * TUNE_A.length;
        int i = beat % TUNE_A.length, bar = i / 6;
        int[] scale = scale(culture);
        int degree = (second ? TUNE_B : TUNE_A)[i];
        if (degree != R) {
            note(level, p.stage, lead(culture), 5 + scale[degree], 1);
            level.sendParticles(ParticleTypes.NOTE, p.stage.getX() + 0.5, p.stage.getY() + 2.3, p.stage.getZ() + 0.5, 0,
                    degree / 8.0, 0, 0, 1);
        }
        if (i % 6 == 0) {
            note(level, p.stage, SoundEvents.NOTE_BLOCK_BASS.value(), 5 + scale[(second ? BASS_B : BASS_A)[bar]], 0.9f);
            note(level, p.stage, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 10, 0.8f);
        } else if (i % 3 == 0) {
            note(level, p.stage, SoundEvents.NOTE_BLOCK_SNARE.value(), 12, 0.5f);
        }
    }

    /** @param share how loud, over the loudest: below 1 it does not carry as far */
    private static void note(ServerLevel level, BlockPos at, SoundEvent sound, int note, float share) {
        level.playSound(null, at, sound, SoundSource.RECORDS, VOLUME * share, (float) Math.pow(2, (note - 12) / 12.0));
    }

    // ---------------------------------------------------------------- what the noise does

    /** The fire of a feast that is heard from here. */
    static Optional<BlockPos> heardFrom(ServerLevel level, BlockPos at) {
        return PARTIES.values().stream().filter(p -> p.level == level && p.fire.closerThan(at, HEARD)).map(p -> p.fire).findFirst();
    }

    /** Nobody sleeps with that music (Marc, 17 Dec). */
    public static void onSleep(CanPlayerSleepEvent event) {
        if (event.getProblem() != null || !(event.getLevel() instanceof ServerLevel level)
                || heardFrom(level, event.getPos()).isEmpty()) return;
        event.setProblem(Player.BedSleepingProblem.OTHER_PROBLEM);
        event.getEntity().displayClientMessage(Component.translatable("busybusiness.feast.no_sleep"), true);
    }

    /** With so much light and noise no monster turns up near: the neighbours are out of doors until midnight. */
    public static void onSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL || !(event.getEntity() instanceof Enemy)
                || !(event.getLevel() instanceof ServerLevel level)) return;
        if (heardFrom(level, BlockPos.containing(event.getX(), event.getY(), event.getZ())).isPresent()) event.setSpawnCancelled(true);
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(MINSTREL)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- for the game tests

    /** How many dance and how many play in this village now; {-1, -1} without a feast. */
    public static int[] partyOf(ShopWorld.VillageEntry v) {
        Party p = PARTIES.get(v.bell);
        return p == null ? new int[] {-1, -1} : new int[] {p.dancers.size(), p.minstrels.size()};
    }

    /** How many blocks are put for the night. */
    public static int blocksPut(ShopWorld.VillageEntry v) { return v.town.feastBlocks.size(); }

    /** How far from the fire the nearest dancer is, or -1. */
    public static double nearestDancer(ServerLevel level, ShopWorld.VillageEntry v) {
        Party p = PARTIES.get(v.bell);
        if (p == null) return -1;
        return p.dancers.stream().map(level::getEntity).filter(java.util.Objects::nonNull)
                .mapToDouble(e -> e.position().distanceTo(Vec3.atBottomCenterOf(p.fire))).min().orElse(-1);
    }
}
