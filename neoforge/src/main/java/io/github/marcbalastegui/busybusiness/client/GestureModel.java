package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.GesturePayload;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Minecraft's villager with two loose arms besides the folded ones (DESIGN.md 6, "VIDA"). The loose ones are only seen
 * during a gesture, and take their sleeves and hands from the same drawing as the folded ones, so every skin and
 * every trade's clothes fit them. Also bends the legs of who sits on a bench by the fire.
 */
public final class GestureModel extends VillagerModel<Villager> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "villager"), "main");

    /** The model of each body. */
    static ModelLayerLocation layerOf(Bodies b) {
        return b == Bodies.USUAL ? LAYER : new ModelLayerLocation(LAYER.getModel(), b.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Ticks from the folded arms to the gesture, and back. */
    private static final float EASE = 6;
    /** The loose arms where the folded ones are: a gesture starts and ends there. */
    private static final float FOLDED_X = -0.95f, FOLDED_Y = 0.6f;

    /** What somebody is doing, in the client's game time. */
    private record Doing(Gesture gesture, long from, long until, ItemStack item) {}

    private static final Map<Integer, Doing> DOING = new HashMap<>();

    final ModelPart rightArm;
    final ModelPart leftArm;
    private final ModelPart folded, head, rightLeg, leftLeg;
    /** Whoever has a body of their own never folds the arms: between gestures they are as their model has them. */
    final boolean loose;
    /** What they carry then, or null. */
    private final ModelPart prop;
    /** The beerman's cloth, round his neck and in his hand, or null. */
    private final ModelPart scarf, rag;
    /** The beermen with a mug in hand: from when they drink until they clean a bottle. */
    private static final java.util.Set<Integer> MUGS = new java.util.HashSet<>();
    /** Until his hand is at his neck, and from when it goes back there. */
    private static final float TAKES = 12;

    public GestureModel(ModelPart root) { this(root, false); }

    GestureModel(ModelPart root, boolean loose) {
        super(root);
        this.loose = loose;
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        folded = root.getChild("arms");
        head = root.getChild("head");
        // A hair wider than the coat of the thin ones, which came to the very same plane: the two flickered when they bowed (Marc, 28 Dec).
        head.xScale = 1.015f;
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        prop = rightArm.hasChild("prop") ? rightArm.getChild("prop") : null;
        scarf = head.hasChild("scarf") ? head.getChild("scarf") : null;
        rag = rightArm.hasChild("rag") ? rightArm.getChild("rag") : null;
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = VillagerModel.createBodyModel();
        mesh.getRoot().addOrReplaceChild("right_arm", arm(-3, false), PartPose.offset(-5, 2, 0));
        mesh.getRoot().addOrReplaceChild("left_arm", arm(-1, true), PartPose.offset(5, 2, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** The sleeve, as in the folded arms, and under it the hand, from the middle of where they meet. */
    private static CubeListBuilder arm(float x, boolean mirror) {
        return CubeListBuilder.create()
                .texOffs(44, 22).addBox(x, -2, -2, 4, 8, 4, mirror)
                .texOffs(44, 38).addBox(x, 6, -2, 4, 4, 4, mirror);
    }

    // ---------------------------------------------------------------- what the server says

    public static void show(GesturePayload p) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        DOING.values().removeIf(d -> now >= d.until || now < d.from);
        if (p.ticks() > 0 && p.gesture() == Gesture.DRINK) MUGS.add(p.entity());
        if (p.gesture() == Gesture.WIPE || p.gesture() == Gesture.SMASH) MUGS.remove(p.entity());
        Doing before = DOING.get(p.entity());
        long from = before != null && before.gesture == p.gesture() ? before.from : now;
        DOING.put(p.entity(), new Doing(p.gesture(), from, now + p.ticks(), new ItemStack(p.item())));
    }

    interface Seen { void at(Villager villager, Gesture gesture, long ticks); }

    /** Everybody who is doing something now, and for how long they have been. */
    static void each(net.minecraft.client.multiplayer.ClientLevel level, Seen seen) {
        DOING.forEach((id, d) -> {
            if (level.getEntity(id) instanceof Villager v && doing(v) == d) seen.at(v, d.gesture, level.getGameTime() - d.from);
        });
    }

    /** What this villager is doing now, or null. */
    static Gesture of(Villager villager) {
        Doing d = doing(villager);
        return d == null ? null : d.gesture;
    }

    /** What they are drawn with in their hands meanwhile, if anything. */
    static ItemStack item(Villager villager) {
        Doing d = doing(villager);
        return d == null ? ItemStack.EMPTY : d.item;
    }

    /** For how many ticks they have been at it. */
    static long since(Villager villager) {
        Doing d = doing(villager);
        return d == null ? 0 : villager.level().getGameTime() - d.from;
    }

    /** Whether the beerman has the cloth in one hand and the bottle in the other. */
    static boolean wiping(Villager villager, float part) {
        Doing d = doing(villager);
        if (d == null || d.gesture != Gesture.WIPE) return false;
        float now = villager.level().getGameTime() + part;
        return now - d.from >= TAKES && d.until - now >= TAKES;
    }

    /** Whether he hammers with what he carries: the farrier. */
    static boolean ownHammer(Villager villager) { return of(villager) == Gesture.HAMMER && CharacterModels.of(villager) == CharacterModels.FARRIER; }

    /** Whether he goes about with a bottle to hit somebody with. */
    static boolean armed(Villager villager) {
        return villager.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE) && CharacterModels.of(villager) == CharacterModels.BEERMAN;
    }

    /** How far into the oven the long shovel is, from 0 to 1: in and out in two seconds. */
    static float push(float t) { return 0.5f - 0.5f * Mth.cos(t * Mth.TWO_PI / 40); }

    private static Doing doing(Villager villager) {
        Doing d = DOING.get(villager.getId());
        if (d == null || villager.isSleeping()) return null;
        long now = villager.level().getGameTime();
        return now >= d.from && now < d.until ? d : null;
    }

    // ---------------------------------------------------------------- the poses

    @Override
    public void setupAnim(Villager villager, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                          float headPitch) {
        super.setupAnim(villager, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        nose.visible = !Neighbours.isFaceless(villager);
        boolean sitting = GuardianRenderers.onBench(villager);
        if (sitting) {
            // As a sitting player.
            rightLeg.xRot = leftLeg.xRot = -1.4137167F;
            rightLeg.yRot = (float) Math.PI / 10F;
            leftLeg.yRot = (float) -Math.PI / 10F;
        }
        Doing d = doing(villager);
        boolean keeper = io.github.marcbalastegui.busybusiness.world.Windkeepers.isNamed(villager);
        folded.visible = d == null && !keeper && !loose;
        rightArm.visible = leftArm.visible = d != null || keeper || loose;
        if (prop != null) prop.visible = (d == null || ownHammer(villager)) && villager.getMainHandItem().isEmpty()
                && villager.getOffhandItem().isEmpty() && !villager.isPassenger()
                && (scarf == null || MUGS.contains(villager.getId())); // not at a game: he had his mug and his dart by turns
        rightArm.yScale = 1;
        if (scarf != null) {
            rag.visible = wiping(villager, ageInTicks - villager.tickCount);
            scarf.visible = !rag.visible;
            // Without his mug the arm hangs as the other one; with the bottle it is up.
            if (armed(villager)) restX = -2.3f;
            else restX = MUGS.contains(villager.getId()) ? rightArm.getInitialPose().xRot : 0.06f;
            restZ = restX == 0.06f ? 0.2f : 0;
        }
        if (d == null) {
            if (keeper) keeper(villager, limbSwing, limbSwingAmount, ageInTicks);
            else if (loose) rest(limbSwing, limbSwingAmount);
            return;
        }
        float now = villager.level().getGameTime() + ageInTicks - villager.tickCount;
        float t = Math.max(0, now - d.from);
        float in = Mth.clamp(Math.min(t, d.until - now) / EASE, 0, 1);
        in = in * in * (3 - 2 * in);
        // Hanging at the sides, swinging with the steps: whatever a gesture does not move.
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        set(rightArm, -step, 0, 0.06f);
        set(leftArm, step, 0, -0.06f);
        float headX = 0, headZ = 0;
        switch (d.gesture) {
            case WAVE -> {
                set(rightArm, -0.15f, 0, 2.55f + 0.35f * Mth.sin(t * 0.65f));
                headZ = 0.1f;
            }
            case POINT -> set(rightArm, -Mth.HALF_PI + head.xRot, head.yRot, 0);
            case LAUGH -> {
                float shake = Mth.sin(t * 1.2f);
                // The hands on the belly, and in front of it if it is a big one.
                boolean fat = rightArm.x < -6;
                float up = fat ? -1.15f : -0.8f, across = fat ? 0.4f : 0.65f;
                set(rightArm, up + 0.06f * shake, -across, 0);
                set(leftArm, up + 0.06f * shake, across, 0);
                headX = -0.35f + 0.12f * shake;
            }
            case SHRUG -> {
                set(rightArm, -0.75f, 0.75f, 0.35f);
                set(leftArm, -0.75f, -0.75f, -0.35f);
                headZ = 0.22f;
            }
            case DRINK -> {
                // Up to the mouth, a sip, and down again.
                float sip = Mth.clamp(Mth.sin(t * Mth.TWO_PI / 60 - 0.6f) * 1.6f, 0, 1);
                set(rightArm, -0.95f - 0.85f * sip, -0.45f * sip, 0);
                headX = -0.3f * sip;
            }
            case EAT -> {
                // Three mouthfuls: down to the dish, up, and the head goes to meet it.
                float up = Mth.clamp(Mth.sin(t * Mth.TWO_PI / 20 - 1.2f) * 1.4f, -0.2f, 1);
                set(rightArm, -0.85f - 0.75f * up, -0.4f * Math.max(0, up), 0);
                headX = 0.28f - 0.3f * Math.max(0, up);
            }
            case SWEEP -> {
                float side = Mth.sin(t * 0.25f);
                set(rightArm, -0.8f, -0.25f + 0.35f * side, 0);
                set(leftArm, -1.0f, 0.55f + 0.35f * side, 0);
                headX = 0.3f;
            }
            case HAMMER -> {
                // Slowly up, quickly down.
                float beat = (t % 16) / 16;
                float up = beat < 0.7f ? Mth.sin(beat / 0.7f * Mth.HALF_PI) : 1 - (beat - 0.7f) / 0.3f;
                set(rightArm, -0.75f - 1.5f * up, -0.15f, 0);
                set(leftArm, d.item.is(net.minecraft.world.item.Items.IRON_INGOT) ? -1.2f : -0.7f, 0.35f, 0); // with the tongs, over the anvil
                headX = 0.25f;
            }
            case PRAY -> {
                set(rightArm, -1.25f, -0.5f, 0);
                set(leftArm, -1.25f, 0.5f, 0);
                headX = 0.45f + 0.04f * Mth.sin(t * 0.08f);
            }
            case DANCE -> {
                float beat = Mth.sin(t * Mth.TWO_PI / 24);
                set(rightArm, 0, 0, 2.2f + 0.6f * beat);
                set(leftArm, 0, 0, -2.2f + 0.6f * beat);
                headZ = 0.15f * beat;
                if (!sitting) {
                    rightLeg.xRot += Math.min(0, -0.6f * beat) * in;
                    leftLeg.xRot += Math.min(0, 0.6f * beat) * in;
                }
            }
            case CARRY -> {
                set(rightArm, -2.1f, 0.12f, 0);
                headZ = 0.12f; // away from the sack
            }
            case WORK -> {
                // Bent over the bench: one hand works, the other holds.
                float busy = Mth.sin(t * 0.45f);
                set(rightArm, -0.95f + 0.22f * busy, -0.25f + 0.15f * Mth.sin(t * 0.2f), 0);
                set(leftArm, -0.9f, 0.4f, 0);
                headX = 0.3f;
            }
            case TALK -> {
                float say = Mth.sin(t * 0.3f), stress = Mth.sin(t * 0.13f);
                set(rightArm, -0.85f + 0.3f * say, 0.15f + 0.25f * stress, 0.1f);
                set(leftArm, -0.45f - 0.35f * Math.max(0, stress), -0.1f, -0.1f);
                headX = 0.06f * say;
            }
            case TOAST -> {
                // The mug goes up and out to the others, knocks, and then to the mouth.
                float sip = Mth.clamp((t - 24) / 8, 0, 1);
                float knock = t > 10 && t < 18 ? 0.12f * Mth.sin((t - 10) / 8 * Mth.PI) : 0;
                set(rightArm, Mth.lerp(sip, -1.75f - knock, -1.8f), Mth.lerp(sip, 0, -0.45f), 0);
                headX = -0.3f * sip;
            }
            case THROW -> {
                // Back by the ear, and out.
                float out = Mth.clamp((t - 9) / 3, 0, 1);
                set(rightArm, Mth.lerp(out, -2.7f, -1.25f), 0, 0.1f * (1 - out));
            }
            case LUTE -> {
                set(rightArm, -0.85f + 0.14f * Mth.sin(t * Mth.TWO_PI / 12), -0.55f, 0);
                set(leftArm, -1.15f, 0.25f + 0.08f * Mth.sin(t * 0.13f), 0);
                headZ = 0.08f * Mth.sin(t * Mth.TWO_PI / 48);
                headX = 0.12f;
            }
            case ARM -> {
                // From the shoulder to the clasped hands, wherever they are. The other hand holds on to the edge.
                set(rightArm, -1.2f, -0.55f, 0);
                reach(villager, ageInTicks - villager.tickCount, in);
                set(leftArm, -1.0f, 0.35f, 0);
                headX = 0.12f + 0.02f * Mth.sin(t * 1.7f);
            }
            case LIE -> {
                set(rightArm, 0, 0, 0.9f);
                set(leftArm, -0.4f, -0.4f, 0);
                headZ = 0.35f;
            }
            case SLUMP -> {
                set(rightArm, 0, 0, 2.5f);
                set(leftArm, 0, 0, -0.5f);
                headZ = -0.3f;
            }
            case SMASH -> {
                // Further back, down on the head, and it stays there a moment.
                float back = Mth.clamp(t / 8, 0, 1), down = Mth.clamp((t - 12) / 4, 0, 1);
                set(rightArm, Mth.lerp(down, Mth.lerp(back, -2.3f, -2.9f), -0.95f), 0, 0);
                set(leftArm, -0.5f, 0, -0.35f);
                headX = 0.25f * down;
            }
            case WIPE -> {
                float left = d.until - now;
                if (t < TAKES || left < TAKES) {
                    set(rightArm, -2.25f, -0.75f, 0); // to his neck
                    headZ = -0.12f;
                } else {
                    // The bottle still before the belly, the cloth round and round it.
                    float rub = t * 0.55f;
                    set(rightArm, -1.3f + 0.12f * Mth.sin(rub), -0.42f + 0.1f * Mth.cos(rub), 0);
                    set(leftArm, -1.2f, 0.42f, 0);
                    headX = 0.3f;
                }
            }
            case KNEAD -> {
                // One fist and the other, with the weight of the shoulders.
                float push = Mth.sin(t * Mth.TWO_PI / 22);
                set(rightArm, -1.05f - 0.22f * push, -0.25f, 0);
                set(leftArm, -1.05f + 0.22f * push, 0.25f, 0);
                headX = 0.38f + 0.05f * Math.abs(push);
            }
            case PEEL -> {
                float push = push(t);
                set(rightArm, -0.75f - 0.35f * push, 0.05f, 0);
                set(leftArm, -1.0f - 0.35f * push, 0.75f - 0.25f * push, 0);
                headX = 0.12f;
            }
            case SCRATCH -> {
                // The hand behind the head, up and down, and the head gives way to it.
                float rub = Mth.sin(t * 0.9f);
                set(rightArm, -2.75f + 0.14f * rub, -0.35f, -0.25f);
                headX = 0.18f;
                headZ = 0.14f;
            }
            case DRUM -> {
                // On the table, tapping.
                set(rightArm, -1.05f - 0.13f * Math.abs(Mth.sin(t * Mth.PI / 5)), -0.1f, 0);
                headX = 0.1f;
            }
            case GIVE -> set(rightArm, -1.3f, -0.15f, 0);
            case HOLD, BEAR -> {
                set(rightArm, -0.95f, -0.3f, 0);
                set(leftArm, -0.95f, 0.3f, 0);
            }
        }
        ease(rightArm, in, -1);
        ease(leftArm, in, 1);
        head.xRot += headX * in;
        head.zRot += headZ * in;
    }

    /** The beerman's right arm between gestures. */
    private float restX, restZ;

    /** At rest and walking: what is carried hardly moves. */
    private void rest(float limbSwing, float limbSwingAmount) {
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        var right = rightArm.getInitialPose();
        var left = leftArm.getInitialPose();
        if (scarf != null) set(rightArm, restX - step * (restX == 0.06f ? 1 : 0.15f), 0, restZ);
        else set(rightArm, right.xRot - step * (prop != null ? 0.15f : 1), right.yRot, right.zRot);
        set(leftArm, left.xRot + step, left.yRot, left.zRot);
    }

    /** The windkeepers never fold their arms: they hang, or hold what they carry. */
    private void keeper(Villager villager, float limbSwing, float limbSwingAmount, float ageInTicks) {
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        var hand = villager.getMainHandItem();
        set(rightArm, 0.08f - step, 0, 0.07f);
        set(leftArm, -0.08f + step, 0, -0.07f);
        if (hand.is(net.minecraft.world.item.Items.GOAT_HORN)) {
            set(rightArm, -1.75f, -0.45f, 0);
            head.xRot -= 0.12f;
        } else if (hand.is(net.minecraft.world.item.Items.LANTERN)) {
            set(rightArm, -1.15f + 0.05f * Mth.sin(ageInTicks * 0.09f), 0, 0.02f * Mth.sin(ageInTicks * 0.07f));
        } else if (hand.is(net.minecraft.world.item.Items.IRON_SHOVEL)) {
            // Into the sand, and over the shoulder; on the way it is only carried.
            float dig = limbSwingAmount > 0.15f ? 0 : Mth.sin(ageInTicks * 0.28f);
            set(rightArm, -0.5f + 0.35f * dig, 0, 0);
            set(leftArm, -0.8f + 0.3f * dig, 0.4f, 0);
            head.xRot += limbSwingAmount > 0.15f ? 0 : 0.25f;
        }
    }

    /** His right arm to where his hand is on the table: the drawing of a villager, undone. */
    private void reach(Villager villager, float part, float in) {
        var hand = ArmView.handOf(villager, part);
        if (hand == null) return;
        var from = hand.subtract(villager.getPosition(part)).add(0, GuardianRenderers.onBench(villager) ? GuardianRenderers.seat(villager) : 0, 0);
        Bodies b = Bodies.of(villager);
        var m = new org.joml.Vector3f((float) from.x, (float) from.y, (float) from.z)
                .rotateY((float) Math.toRadians(Mth.rotLerp(part, villager.yBodyRotO, villager.yBodyRot) - 180)).mul(-1, -1, 1).div(0.9375f * b.size)
                .add(loose ? -rightArm.x / 16 : b.shoulder() / 16f, 1.501f - (loose ? rightArm.y : 2) / 16f, 0);
        float length = m.length();
        if (length < 0.1f || length > 2) return;
        m.div(length);
        rightArm.yScale = Mth.lerp(in, 1, Mth.clamp(length * 16 / 9.5f, 0.6f, 1.7f));
        set(rightArm, -(float) Math.acos(m.y), (float) Math.atan2(-m.x, -m.z), 0);
    }

    private static void set(ModelPart arm, float x, float y, float z) { arm.setRotation(x, y, z); }

    private void ease(ModelPart arm, float in, int side) {
        if (loose) {
            if (scarf != null && arm == rightArm) {
                arm.setRotation(Mth.lerp(in, restX, arm.xRot), Mth.lerp(in, 0, arm.yRot), Mth.lerp(in, restZ, arm.zRot));
                return;
            }
            var rest = arm.getInitialPose();
            arm.setRotation(Mth.lerp(in, rest.xRot, arm.xRot), Mth.lerp(in, rest.yRot, arm.yRot), Mth.lerp(in, rest.zRot, arm.zRot));
            return;
        }
        arm.setRotation(Mth.lerp(in, FOLDED_X, arm.xRot), Mth.lerp(in, side * FOLDED_Y, arm.yRot), Mth.lerp(in, 0, arm.zRot));
    }
}
