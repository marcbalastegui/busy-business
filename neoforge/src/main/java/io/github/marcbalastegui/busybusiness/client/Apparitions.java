package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What is seen with visions and is not there. {@link Visions} says when. */
final class Apparitions {
    private Apparitions() {}

    /** Ids of their own, below zero, which the server never gives. */
    private static final int FIRST_ID = -7_000_000;
    private static int nextId = FIRST_ID;
    private static final List<Apparition> ALL = new ArrayList<>();
    private static final ParticleOptions ASH = new DustParticleOptions(new Vector3f(0.42f, 0.34f, 0.46f), 1.2f);
    private static final List<VillagerProfession> TRADES = List.of(VillagerProfession.NONE, VillagerProfession.FARMER, VillagerProfession.BUTCHER,
            VillagerProfession.LIBRARIAN, VillagerProfession.MASON, VillagerProfession.SHEPHERD, VillagerProfession.FLETCHER);

    static boolean is(Entity e) { return e.getId() <= FIRST_ID; }

    /** The one who stares. */
    static boolean isPurple(Entity e) { return is(e) && ALL.stream().anyMatch(a -> a instanceof Stare && a.bodies.contains(e)); }

    /** The one with its head upside down. */
    static boolean isCow(Entity e) { return is(e) && e.getType() == EntityType.COW; }

    // ---------------------------------------------------------------- all of them

    private abstract static class Apparition {
        final List<Entity> bodies = new ArrayList<>();
        final ClientLevel world;
        int age;

        Apparition(LocalPlayer player) { world = player.clientLevel; }

        /** Whether it goes on. */
        abstract boolean tick(LocalPlayer player);

        ParticleOptions remains() { return ParticleTypes.WITCH; }

        <T extends Entity> T add(T e, double x, double y, double z, float yaw) {
            e.setId(nextId--);
            e.setNoGravity(true);
            e.noPhysics = true;
            e.moveTo(x, y, z, yaw, 0);
            if (e instanceof LivingEntity living) face(living, yaw);
            e.setOldPosAndRot();
            world.addEntity(e);
            bodies.add(e);
            return e;
        }

        void remove(Entity e) {
            if (remains() != null) for (int i = 0; i < 24; i++) world.addParticle(remains(), e.getRandomX(0.8), e.getRandomY(), e.getRandomZ(0.8), 0, 0.02, 0);
            world.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
            bodies.remove(e);
        }

        void end() { for (Entity e : List.copyOf(bodies)) remove(e); }

        boolean near(LocalPlayer player, double d) { return bodies.stream().anyMatch(e -> e.distanceTo(player) < d); }
    }

    static void tick(LocalPlayer player) {
        for (Apparition a : List.copyOf(ALL)) {
            a.age++;
            if (a.tick(player)) continue;
            a.end();
            ALL.remove(a);
        }
    }

    static void end() {
        ALL.forEach(Apparition::end);
        ALL.clear();
    }

    /** The world they were in is gone. */
    static void forget() { ALL.clear(); }

    private static boolean has(Class<?> kind) { return ALL.stream().anyMatch(kind::isInstance); }

    private static boolean start(Apparition a) {
        if (a.bodies.isEmpty()) return false;
        ALL.add(a);
        return true;
    }

    static String report() {
        StringBuilder s = new StringBuilder("there:");
        for (Apparition a : ALL) {
            s.append(' ').append(a.getClass().getSimpleName()).append(' ').append(a.age);
            for (Entity e : a.bodies) s.append(" (%.1f %.1f %.1f)".formatted(e.getX(), e.getY(), e.getZ()));
        }
        return s.toString();
    }

    // ---------------------------------------------------------------- where they stand

    /** The height at which somebody could stand there, near that one, or NaN. */
    private static double stand(ClientLevel world, double x, double y, double z) {
        BlockPos.MutableBlockPos at = BlockPos.containing(x, y + 3, z).mutable();
        for (int i = 0; i < 9; i++, at.move(0, -1, 0)) {
            var floor = world.getBlockState(at.below()).getCollisionShape(world, at.below());
            if (!floor.isEmpty() && world.getFluidState(at).isEmpty() && world.getBlockState(at).getCollisionShape(world, at).isEmpty()
                    && world.getBlockState(at.above()).getCollisionShape(world, at.above()).isEmpty()) return at.getY() - 1 + floor.max(net.minecraft.core.Direction.Axis.Y);
        }
        return Double.NaN;
    }

    /** A place so many degrees to one side of where they look, or null. */
    private static Vec3 place(LocalPlayer player, double degrees, double distance) {
        double a = Math.toRadians(player.getYRot() + 90 + degrees);
        double x = player.getX() + Math.cos(a) * distance, z = player.getZ() + Math.sin(a) * distance;
        double y = stand(player.clientLevel, x, player.getY(), z);
        return Double.isNaN(y) ? null : new Vec3(x, y, z);
    }

    /** Out of sight: they are there when one turns round. */
    private static Vec3 unseen(LocalPlayer player, double near, double far) {
        for (int i = 0; i < 6; i++) {
            Vec3 at = place(player, 75 + player.getRandom().nextInt(210), Mth.lerp(player.getRandom().nextDouble(), near, far));
            if (at != null) return at;
        }
        return null;
    }

    private static float yaw(Vec3 way) { return (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f; }

    private static void face(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
    }

    private static void lookAt(LivingEntity e, LocalPlayer player, boolean body) {
        float yaw = yaw(player.position().subtract(e.position()));
        if (body) {
            e.setYRot(yaw);
            e.setYBodyRot(yaw);
        }
        e.setYHeadRot(body ? yaw : e.yBodyRot + Mth.clamp(Mth.wrapDegrees(yaw - e.yBodyRot), -80, 80));
        e.setXRot((float) -Math.toDegrees(Math.atan2(player.getEyeY() - e.getEyeY(), e.position().subtract(player.position()).horizontalDistance())));
    }

    // ---------------------------------------------------------------- bad

    /** A purple villager a little off to one side, who does not stop looking. */
    static boolean stare(LocalPlayer player) {
        if (has(Stare.class)) return false;
        return start(new Stare(player));
    }

    private static final class Stare extends Apparition {
        Stare(LocalPlayer player) {
            super(player);
            Vec3 at = place(player, player.getRandom().nextBoolean() ? 25 : -25, 10 + player.getRandom().nextInt(6));
            Villager v = at == null ? null : EntityType.VILLAGER.create(world);
            if (v == null) return;
            add(v, at.x, at.y, at.z, yaw(player.position().subtract(at)));
            Visions.sound(at, SoundEvents.VILLAGER_AMBIENT, 1.5f, 0.4f);
        }

        @Override
        boolean tick(LocalPlayer player) {
            if (age > 240 || near(player, 5)) return false;
            lookAt((LivingEntity) bodies.get(0), player, true);
            return true;
        }
    }

    /** Three golems side by side, crossing in front, in step. */
    static boolean march(LocalPlayer player) {
        if (has(March.class)) return false;
        return start(new March(player));
    }

    private static final class March extends Apparition {
        private final Vec3 pace;

        March(LocalPlayer player) {
            super(player);
            double a = Math.toRadians(player.getYRot() + 90);
            Vec3 ahead = new Vec3(Math.cos(a), 0, Math.sin(a)), side = new Vec3(-ahead.z, 0, ahead.x);
            Vec3 across = player.getRandom().nextBoolean() ? side : side.scale(-1);
            pace = across.scale(0.11);
            Vec3 from = player.position().add(ahead.scale(16)).subtract(across.scale(12));
            for (int i = 0; i < 3; i++) {
                Vec3 at = from.add(ahead.scale(i * 2.5));
                double y = stand(world, at.x, player.getY(), at.z);
                var golem = EntityType.IRON_GOLEM.create(world);
                if (golem != null) add(golem, at.x, Double.isNaN(y) ? player.getY() : y, at.z, yaw(across));
            }
        }

        @Override
        boolean tick(LocalPlayer player) {
            if (age > 240 || near(player, 5)) return false;
            for (Entity e : bodies) {
                Vec3 to = e.position().add(pace);
                double y = stand(world, e.getX() + pace.x * 4, e.getY(), e.getZ() + pace.z * 4);
                e.lerpTo(to.x, Double.isNaN(y) ? e.getY() : e.getY() + Mth.clamp(y - e.getY(), -0.25, 0.25), to.z, yaw(pace), 0, 1);
                e.setYHeadRot(yaw(pace));
            }
            if (age % 14 == 0) Visions.sound(bodies.get(1).position(), SoundEvents.IRON_GOLEM_STEP, 1.4f, 0.6f);
            return true;
        }
    }

    /** A cow like any other, but for its head. */
    static boolean cow(LocalPlayer player) {
        if (has(OddCow.class)) return false;
        return start(new OddCow(player));
    }

    private static final class OddCow extends Apparition {
        OddCow(LocalPlayer player) {
            super(player);
            Vec3 at = unseen(player, 6, 10);
            var cow = at == null ? null : EntityType.COW.create(world);
            if (cow == null) return;
            add(cow, at.x, at.y, at.z, yaw(player.position().subtract(at)) + 60);
            Visions.sound(at, SoundEvents.COW_AMBIENT, 1.2f, 0.6f);
        }

        @Override
        boolean tick(LocalPlayer player) {
            if (age > 300 || near(player, 2.5)) return false;
            lookAt((LivingEntity) bodies.get(0), player, false);
            return true;
        }
    }

    /** Neighbours who do not exist, among those who do: they fall to dust when one comes near. */
    static boolean crowd(LocalPlayer player) {
        if (has(Crowd.class)) return false;
        return start(new Crowd(player));
    }

    private static final class Crowd extends Apparition {
        private static final int HOW_MANY = 5;
        private final java.util.Map<Entity, Vec3> ways = new java.util.HashMap<>();

        Crowd(LocalPlayer player) {
            super(player);
            for (int i = 0; i < HOW_MANY; i++) {
                Vec3 at = unseen(player, 8, 18);
                if (at != null) ways.put(add(neighbour(world, player.getRandom(), at), at.x, at.y, at.z, player.getRandom().nextInt(360)), Vec3.ZERO);
            }
        }

        @Override
        ParticleOptions remains() { return ASH; }

        @Override
        boolean tick(LocalPlayer player) {
            RandomSource random = player.getRandom();
            for (Entity e : List.copyOf(bodies)) {
                double d = e.distanceTo(player);
                if (d < 3.5) {
                    Visions.sound(e.position(), SoundEvents.SAND_BREAK, 1, 0.6f);
                    remove(e);
                    continue;
                }
                if (d > 40) {
                    remove(e);
                    continue;
                }
                // They stroll and stop, as anybody.
                if (random.nextInt(60) == 0) {
                    double a = random.nextDouble() * Math.PI * 2;
                    ways.put(e, random.nextInt(3) == 0 ? Vec3.ZERO : new Vec3(Math.cos(a), 0, Math.sin(a)));
                }
                Vec3 way = ways.get(e);
                if (way == Vec3.ZERO) continue;
                double y = stand(world, e.getX() + way.x * 0.6, e.getY(), e.getZ() + way.z * 0.6);
                if (Double.isNaN(y) || Math.abs(y - e.getY()) > 1.1) {
                    ways.put(e, way.scale(-1));
                    continue;
                }
                e.lerpTo(e.getX() + way.x * 0.07, e.getY() + Mth.clamp(y - e.getY(), -0.25, 0.25), e.getZ() + way.z * 0.07, yaw(way), 0, 1);
                e.setYHeadRot(yaw(way));
            }
            return !bodies.isEmpty() && Visions.phase() != Visions.Phase.MAD;
        }
    }

    /** One of here, of any trade. */
    private static Villager neighbour(ClientLevel world, RandomSource random, Vec3 at) {
        Villager v = new Villager(EntityType.VILLAGER, world, VillagerType.byBiome(world.getBiome(BlockPos.containing(at))));
        v.setVillagerData(new VillagerData(v.getVillagerData().getType(), TRADES.get(random.nextInt(TRADES.size())), 1 + random.nextInt(3)));
        return v;
    }

    // ---------------------------------------------------------------- mad

    /** People walking upside down over the sky. */
    static boolean sky(LocalPlayer player) {
        if (has(Sky.class) || !player.clientLevel.canSeeSky(player.blockPosition().above())) return false;
        return start(new Sky(player));
    }

    private static final class Sky extends Apparition {
        private final Vec3 across;

        Sky(LocalPlayer player) {
            super(player);
            RandomSource random = player.getRandom();
            double a = Math.toRadians(player.getYRot() + 90);
            Vec3 ahead = new Vec3(Math.cos(a), 0, Math.sin(a));
            across = new Vec3(-ahead.z, 0, ahead.x);
            for (int i = 0; i < 36; i++) {
                // The higher, the bigger: some are giants.
                double up = 7 + 26 * random.nextDouble() * random.nextDouble();
                Vec3 at = player.position().add(ahead.scale((random.nextDouble() * 2.6 - 0.8) * (up + 6))).add(across.scale((random.nextDouble() * 4 - 2) * (up + 4)));
                Villager v = neighbour(world, random, at);
                // The name with which Minecraft itself turns anybody upside down; it is not shown.
                v.setCustomName(Component.literal("Dinnerbone"));
                var scale = v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
                if (scale != null) scale.setBaseValue(Math.max(1, up / 7));
                add(v, at.x, player.getY() + up, at.z, yaw(across) + (i % 2 == 0 ? 0 : 180));
            }
        }

        @Override
        ParticleOptions remains() { return null; }

        @Override
        boolean tick(LocalPlayer player) {
            for (int i = 0; i < bodies.size(); i++) {
                Entity e = bodies.get(i);
                Vec3 way = across.scale((i % 2 == 0 ? 1 : -1) * (0.05 + 0.01 * (i % 4)));
                e.lerpTo(e.getX() + way.x, e.getY(), e.getZ() + way.z, yaw(way), 0, 1);
                lookAt((LivingEntity) e, player, false);
            }
            return age < 490;
        }
    }

    /** Oneself, in front. */
    static boolean twin(LocalPlayer player) {
        if (has(Twin.class) || twinSeen(player)) return false;
        return start(new Twin(player));
    }

    /** The game time at which the last one came: one in each madness. */
    private static long lastTwin = Long.MIN_VALUE / 2;

    private static boolean twinSeen(LocalPlayer player) {
        long since = player.clientLevel.getGameTime() - lastTwin;
        return since >= 0 && since < 700;
    }

    private static final class Copy extends RemotePlayer {
        private final LocalPlayer of;

        Copy(LocalPlayer of) {
            super(of.clientLevel, new com.mojang.authlib.GameProfile(UUID.randomUUID(), of.getGameProfile().getName()));
            this.of = of;
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, of.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
            getEntityData().set(DATA_PLAYER_MAIN_HAND, of.getEntityData().get(DATA_PLAYER_MAIN_HAND));
        }

        @Override public PlayerSkin getSkin() { return of.getSkin(); }
        @Override public boolean shouldShowName() { return false; }
        @Override public boolean isPushable() { return false; }
        @Override protected void pushEntities() {}
    }

    /** They do what one does, a little late and as in a mirror; until they do not, and come walking. */
    private static final class Twin extends Apparition {
        private static final int LATE = 14, COPIES = 240, STANDS = 45;
        private static final double PACE = 0.13;

        private record Move(double along, double aside, double up, Vec3 look, boolean crouched, boolean swung) {}

        private final ArrayDeque<Move> moves = new ArrayDeque<>();
        private Vec3 from, start, ahead, side;
        private double floor;

        Twin(LocalPlayer player) {
            super(player);
            Vec3 at = place(player, 0, 6);
            if (at == null || Math.abs(at.y - player.getY()) > 1.1) return;
            from = player.position();
            start = at;
            ahead = at.subtract(from).multiply(1, 0, 1).normalize();
            side = new Vec3(-ahead.z, 0, ahead.x);
            floor = player.getY();
            lastTwin = world.getGameTime();
            add(new Copy(player), at.x, at.y, at.z, yaw(ahead.scale(-1)));
        }

        @Override
        ParticleOptions remains() { return ParticleTypes.SMOKE; }

        @Override
        boolean tick(LocalPlayer player) {
            Copy twin = (Copy) bodies.get(0);
            double d = twin.distanceTo(player);
            if (d > 30 || age > 900) return false;
            for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY) twin.setItemSlot(slot, player.getItemBySlot(slot).copy());
            if (age <= COPIES && d > 1.5) {
                copy(player, twin);
                return true;
            }
            age = Math.max(age, COPIES + 1);
            if (twin.isShiftKeyDown()) crouch(twin, false);
            Vec3 to = player.position().subtract(twin.position()).multiply(1, 0, 1);
            int coming = age - COPIES - STANDS;
            Vec3 at = twin.position();
            if (coming > 0 && to.length() > 0.1) {
                at = at.add(to.normalize().scale(PACE));
                if (coming % Math.max(7, (int) (d * 3)) == 0) player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1.5f, 1);
            }
            double y = stand(world, at.x, twin.getY(), at.z);
            float pitch = (float) -Math.toDegrees(Math.atan2(player.getEyeY() - twin.getEyeY(), to.length()));
            twin.lerpTo(at.x, Double.isNaN(y) ? twin.getY() : twin.getY() + Mth.clamp(y - twin.getY(), -0.4, 0.5), at.z, yaw(to), pitch, 1);
            twin.lerpHeadTo(yaw(to), 1);
            if (d > 1.2) return true;
            Visions.blink();
            player.playSound(SoundEvents.PLAYER_BREATH, 1.5f, 0.5f);
            return false;
        }

        private void copy(LocalPlayer player, Copy twin) {
            Vec3 moved = player.position().subtract(from);
            if (player.onGround()) floor = player.getY();
            moves.add(new Move(moved.dot(ahead), moved.dot(side), Math.max(0, player.getY() - floor), player.getLookAngle(), player.isCrouching(),
                    player.swinging && player.swingTime == 0));
            if (moves.size() <= LATE) return;
            Move m = moves.poll();
            Vec3 at = start.subtract(ahead.scale(m.along)).add(side.scale(m.aside));
            double y = stand(world, at.x, twin.getY() - m.up, at.z);
            if (Double.isNaN(y)) { // there is something there: they stay where they are
                at = twin.position();
                y = twin.getY();
            } else y += m.up;
            Vec3 look = m.look.subtract(ahead.scale(2 * m.look.dot(ahead)));
            float yaw = yaw(look), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
            twin.lerpTo(at.x, y, at.z, yaw, pitch, 1);
            twin.lerpHeadTo(yaw, 1);
            if (twin.isShiftKeyDown() != m.crouched) crouch(twin, m.crouched);
            if (m.swung) twin.swing(InteractionHand.MAIN_HAND);
        }

        private static void crouch(Copy twin, boolean down) {
            twin.setShiftKeyDown(down);
            twin.setPose(down ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
        }
    }

    /** A door in the middle of nowhere, and light behind it. */
    static boolean door(LocalPlayer player) {
        if (has(Door.class)) return false;
        return start(new Door(player));
    }

    private static final class Door extends Apparition {
        private Vec3 at, facing;
        private float yaw;
        private boolean open;
        private double side;

        Door(LocalPlayer player) {
            super(player);
            for (int i = 0; i < 12 && at == null; i++) {
                Vec3 p = place(player, player.getRandom().nextInt(80) - 40, 8 + player.getRandom().nextInt(6));
                if (p != null && Math.abs(p.y - player.getY()) < 3 && clear(p)) at = p;
            }
            if (at == null) return;
            facing = player.position().subtract(at).multiply(1, 0, 1).normalize();
            yaw = yaw(facing);
            BlockState frame = Blocks.DARK_OAK_PLANKS.defaultBlockState();
            part(half(DoubleBlockHalf.LOWER), -0.5f, 0, -0.09f, 1, 1, 1);
            part(half(DoubleBlockHalf.UPPER), -0.5f, 1, -0.09f, 1, 1, 1);
            part(Blocks.SNOW_BLOCK.defaultBlockState(), -0.5f, 0, -0.12f, 1, 2, 0.02f);
            part(frame, -0.625f, 0, -0.125f, 0.125f, 2.125f, 0.25f);
            part(frame, 0.5f, 0, -0.125f, 0.125f, 2.125f, 0.25f);
            part(frame, -0.5f, 2, -0.125f, 1, 0.125f, 0.25f);
            side = side(player);
        }

        /** With room round it, and on flat ground. */
        private boolean clear(Vec3 p) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (stand(world, p.x + x, p.y, p.z + z) != p.y) return false;
            }
            return world.getBlockState(BlockPos.containing(p).above(2)).isAir();
        }

        private BlockState half(DoubleBlockHalf half) {
            return Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, net.minecraft.core.Direction.SOUTH)
                    .setValue(DoorBlock.HALF, half).setValue(DoorBlock.OPEN, open);
        }

        private void part(BlockState state, float x, float y, float z, float w, float h, float d) {
            var e = EntityType.BLOCK_DISPLAY.create(world);
            if (e == null) return;
            CompoundTag tag = new CompoundTag(), shape = new CompoundTag(), light = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(state));
            shape.put("translation", floats(x, y, z));
            shape.put("scale", floats(w, h, d));
            shape.put("left_rotation", floats(0, 0, 0, 1));
            shape.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", shape);
            light.putInt("block", 15);
            light.putInt("sky", 15);
            tag.put("brightness", light);
            e.load(tag);
            add(e, at.x, at.y, at.z, yaw);
        }

        private static ListTag floats(float... all) {
            ListTag list = new ListTag();
            for (float f : all) list.add(FloatTag.valueOf(f));
            return list;
        }

        /** Before it or behind it, and how far. */
        private double side(LocalPlayer player) { return player.position().subtract(at).dot(facing); }

        @Override
        boolean tick(LocalPlayer player) {
            double d = player.position().distanceTo(at);
            if (d > 32) return false;
            if (!open && d < 3.5) {
                open = true;
                remove(bodies.get(0));
                remove(bodies.get(0));
                part(half(DoubleBlockHalf.LOWER), -0.5f, 0, -0.09f, 1, 1, 1);
                part(half(DoubleBlockHalf.UPPER), -0.5f, 1, -0.09f, 1, 1, 1);
                Visions.sound(at, SoundEvents.WOODEN_DOOR_OPEN, 1, 0.7f);
            }
            // Knocks, so that one finds it.
            int beat = age % 90;
            if (!open && (beat == 10 || beat == 18 || beat == 26)) Visions.sound(at.add(0, 1, 0), SoundEvents.WOOD_HIT, 2, 0.6f);
            double now = side(player);
            boolean through = now * side <= 0 && now != side && Math.abs(player.position().subtract(at).dot(new Vec3(-facing.z, 0, facing.x))) < 0.6
                    && Math.abs(player.getY() - at.y) < 1.5;
            side = now;
            if (through) Visions.through(player);
            return !through;
        }

        @Override
        ParticleOptions remains() { return null; }
    }
}
