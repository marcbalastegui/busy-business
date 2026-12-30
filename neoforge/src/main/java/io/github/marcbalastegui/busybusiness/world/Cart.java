package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The producers' cart (DESIGN.md 5: bigger, with two mules). Minecraft has no cart, so it is made of block displays
 * (blocks drawn at any size that nobody can touch), all at the same place and turned together; each one's offset is
 * in its transformation. It rolls behind the mules like a trailer: {@link #follow} is called every tick.
 */
final class Cart {
    /** From the mules to the middle of the cart. */
    private static final double SHAFT = 2.6;
    /**
     * The displays stand this much over the ground (and draw lower): they take the light of the block they are in,
     * and at ground level any slope would leave the cart in the dark of the earth.
     */
    private static final float LIFT = 1;

    /** A box of one block: centre and size in blocks, with z towards the mules, and a tilt round the axle. */
    record Part(BlockState block, float x, float y, float z, float w, float h, float d, float tilt, boolean cargo) {}

    static final List<Part> PARTS = parts();
    /** How many of them are goods. */
    static final int CARGO = (int) PARTS.stream().filter(Part::cargo).count();

    private static List<Part> parts() {
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState beam = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        BlockState wheel = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
        List<Part> out = new ArrayList<>();
        out.add(new Part(planks, 0, 0.70f, 0, 1.3f, 0.12f, 2.2f, 0, false));
        for (int side : new int[] {-1, 1}) {
            out.add(new Part(planks, side * 0.61f, 0.96f, 0, 0.08f, 0.40f, 2.2f, 0, false));
            out.add(new Part(planks, 0, 0.94f, side * 1.06f, 1.14f, 0.36f, 0.08f, 0, false));
            // Four planks crossed, each as wide as one side of an octagon, make a wheel of eight sides. Each a bit
            // thinner than the last, so that their faces do not flicker.
            for (int i = 0; i < 4; i++) {
                out.add(new Part(wheel, side * 0.74f, 0.5f, -0.15f, 0.13f - 0.01f * i, 1f, 0.414f, i * Mth.PI / 4, false));
            }
            out.add(new Part(beam, side * 0.45f, 0.68f, 1.85f, 0.09f, 0.09f, 1.6f, 0, false));
        }
        out.add(new Part(beam, 0, 0.5f, -0.15f, 1.5f, 0.1f, 0.1f, 0, false)); // the axle
        out.add(new Part(barrel, -0.27f, 1.08f, 0.62f, 0.5f, 0.64f, 0.5f, 0, true));
        out.add(new Part(barrel, 0.27f, 1.08f, 0.62f, 0.5f, 0.64f, 0.5f, 0, true));
        out.add(new Part(Blocks.HAY_BLOCK.defaultBlockState(), 0, 1.04f, -0.1f, 1.05f, 0.56f, 0.7f, 0, true));
        out.add(new Part(barrel, -0.27f, 1.08f, -0.75f, 0.5f, 0.64f, 0.5f, 0, true));
        out.add(new Part(barrel, 0.27f, 1.08f, -0.75f, 0.5f, 0.64f, 0.5f, 0, true));
        return List.copyOf(out);
    }

    private final List<Display.BlockDisplay> displays = new ArrayList<>();
    private final List<Display.BlockDisplay> cargo = new ArrayList<>(), toCome = new ArrayList<>();
    private Vec3 at;
    private float yaw;

    /** A cart behind these mules, which are about to go towards {@code to}; empty until it is loaded, or full. */
    Cart(ServerLevel level, Vec3 mules, Vec3 to, boolean empty) {
        Vec3 ahead = new Vec3(to.x - mules.x, 0, to.z - mules.z);
        ahead = ahead.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : ahead.normalize();
        at = mules.subtract(ahead.scale(SHAFT));
        yaw = yaw(ahead);
        for (Part part : PARTS) {
            Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
            if (d == null) continue;
            d.load(tag(part)); // a display's block and shape can only be set this way
            d.getPersistentData().putBoolean(Carters.TAG, true);
            d.moveTo(at.x, at.y + LIFT, at.z, yaw, 0);
            if (empty && part.cargo) {
                toCome.add(d);
                continue;
            }
            level.addFreshEntity(d);
            displays.add(d);
            if (part.cargo) cargo.add(d);
        }
    }

    /** How many things it still has room for. */
    int room() { return toCome.size(); }

    /** The next of its things goes up. */
    void load(ServerLevel level) {
        if (toCome.isEmpty()) return;
        Display.BlockDisplay d = toCome.remove(0);
        d.moveTo(at.x, at.y + LIFT, at.z, yaw, 0);
        level.addFreshEntity(d);
        displays.add(d);
        cargo.add(d);
    }

    private static CompoundTag tag(Part p) {
        CompoundTag t = new CompoundTag();
        t.put("block_state", NbtUtils.writeBlockState(p.block));
        t.putInt("teleport_duration", 2); // drawn smoothly from one tick to the next
        Quaternionf turn = new Quaternionf().rotationX(p.tilt);
        // The block is drawn from its corner: the corner goes where the middle ends up in its place.
        Vector3f corner = turn.transform(new Vector3f(p.w / 2, p.h / 2, p.d / 2)).negate().add(p.x, p.y - LIFT, p.z);
        CompoundTag shape = new CompoundTag();
        shape.put("translation", floats(corner.x, corner.y, corner.z));
        shape.put("left_rotation", floats(turn.x, turn.y, turn.z, turn.w));
        shape.put("scale", floats(p.w, p.h, p.d));
        shape.put("right_rotation", floats(0, 0, 0, 1));
        t.put("transformation", shape);
        return t;
    }

    /** The same for a single block of this size, on the ground and by its middle. */
    static CompoundTag shape(CompoundTag t, float size) {
        CompoundTag shape = new CompoundTag();
        shape.put("translation", floats(-size / 2, 0, -size / 2));
        shape.put("left_rotation", floats(0, 0, 0, 1));
        shape.put("scale", floats(size, size, size));
        shape.put("right_rotation", floats(0, 0, 0, 1));
        t.put("transformation", shape);
        return t;
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) list.add(FloatTag.valueOf(v));
        return list;
    }

    private static float yaw(Vec3 ahead) {
        return (float) (Mth.atan2(-ahead.x, ahead.z) * Mth.RAD_TO_DEG);
    }

    /** Rolls behind the mules: it keeps its distance and points at them, so it follows them round the corners. */
    void follow(ServerLevel level, Vec3 mules) {
        // On the ground where it is, not where the mules are: they may be a step up or down already.
        BlockPos ground = CustomerVisits.standable(level, BlockPos.containing(at.x, at.y + 0.5, at.z));
        double y = ground == null ? mules.y : ground.getY();
        Vec3 ahead = new Vec3(mules.x - at.x, 0, mules.z - at.z);
        double distance = ahead.length();
        if (distance > SHAFT) { // they pull; when they step back, it stays
            ahead = ahead.scale(1 / distance);
            at = new Vec3(mules.x - ahead.x * SHAFT, Mth.lerp(0.25, at.y, y), mules.z - ahead.z * SHAFT);
            yaw = yaw(ahead);
        } else if (Math.abs(at.y - y) > 0.01) {
            at = new Vec3(at.x, Mth.lerp(0.25, at.y, y), at.z);
        } else {
            return;
        }
        for (Display.BlockDisplay d : displays) d.moveTo(at.x, at.y + LIFT, at.z, yaw, 0);
    }

    Vec3 position() { return at; }

    /** What it carried is in the storeroom now: it goes back empty. */
    void unload() {
        toCome.clear();
        cargo.forEach(net.minecraft.world.entity.Entity::discard);
        displays.removeAll(cargo);
        cargo.clear();
    }

    void discard() {
        displays.forEach(net.minecraft.world.entity.Entity::discard);
        displays.clear();
    }

    boolean has(net.minecraft.world.entity.Entity e) { return displays.contains(e); }
}
