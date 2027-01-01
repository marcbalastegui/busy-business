package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.GesturePayload;
import io.github.marcbalastegui.busybusiness.world.Angling;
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

    /** What somebody is doing, by {@link #clock}; {@code start} is how the arms and the head were if it took the place of something else. */
    private record Doing(Gesture gesture, long from, long until, ItemStack item, io.github.marcbalastegui.busybusiness.world.Sack sack, float[] start) {}

    /** Ticks of this client. Not the world's time, which the server sets right every second: the arms jerked with it (Marc, 1 Jan). */
    private static long clock;
    /** How the arms and the head of each were drawn last. */
    private static final Map<Integer, float[]> LAST = new HashMap<>();

    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) clock++;
    }

    private static final Map<Integer, Doing> DOING = new HashMap<>();

    final ModelPart rightArm;
    final ModelPart leftArm;
    private final ModelPart folded, head, body, rightLeg, leftLeg;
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
        body = root.getChild("body");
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
        long now = clock;
        DOING.values().removeIf(d -> now >= d.until);
        LAST.keySet().retainAll(DOING.keySet());
        if (p.ticks() > 0 && p.gesture() == Gesture.DRINK) MUGS.add(p.entity());
        if (p.gesture() == Gesture.WIPE || p.gesture() == Gesture.SMASH) MUGS.remove(p.entity());
        Doing before = DOING.get(p.entity());
        if (p.ticks() <= 0) { // they leave it: the arms go back, and do not jump
            if (before != null) DOING.put(p.entity(), new Doing(before.gesture, before.from, Math.min(before.until, now + (long) EASE), before.item, before.sack, before.start));
            return;
        }
        // The same again goes on, unless the arms were already on their way back.
        boolean same = before != null && before.gesture == p.gesture() && before.until - now > EASE;
        float[] last = LAST.get(p.entity());
        DOING.put(p.entity(), new Doing(p.gesture(), same ? before.from : now, now + p.ticks(), new ItemStack(p.item()), p.sack(),
                same ? before.start : before == null || last == null ? null : last.clone()));
    }

    interface Seen { void at(Villager villager, Gesture gesture, long ticks); }

    /** Everybody who is doing something now, and for how long they have been. */
    static void each(net.minecraft.client.multiplayer.ClientLevel level, Seen seen) {
        DOING.forEach((id, d) -> {
            if (level.getEntity(id) instanceof Villager v && doing(v) == d) seen.at(v, d.gesture, clock - d.from);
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

    /** How big the sack on their shoulder is. */
    static io.github.marcbalastegui.busybusiness.world.Sack sack(Villager villager) {
        Doing d = doing(villager);
        return d == null ? io.github.marcbalastegui.busybusiness.world.Sack.USUAL : d.sack;
    }

    /** For how many ticks they have been at it. */
    static long since(Villager villager) {
        Doing d = doing(villager);
        return d == null ? 0 : clock - d.from;
    }

    /** Whether the beerman has the cloth in one hand and the bottle in the other. */
    static boolean wiping(Villager villager, float part) {
        Doing d = doing(villager);
        if (d == null || d.gesture != Gesture.WIPE) return false;
        float now = clock + part;
        return now - d.from >= TAKES && d.until - now >= TAKES;
    }

    /** Whether he hammers with what he carries: the farrier. */
    static boolean ownHammer(Villager villager) { return CharacterModels.of(villager) == CharacterModels.FARRIER; }

    /** Whether the iron in his tongs, or in a baker's or a smith's, is out of the fire. */
    static boolean isOut(float t) { return t % 40 >= 20; }

    /** Whether he goes about with a bottle to hit somebody with. */
    static boolean armed(Villager villager) {
        return villager.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE) && CharacterModels.of(villager) == CharacterModels.BEERMAN;
    }

    /** How far into the oven the long shovel is, from 0 to 1: in and out in two seconds. */
    static float push(float t) { return 0.5f - 0.5f * Mth.cos(t * Mth.TWO_PI / 40); }

    private static Doing doing(Villager villager) {
        Doing d = DOING.get(villager.getId());
        if (d == null || villager.isSleeping()) return null;
        return clock < d.until ? d : null;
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
        rightArm.yScale = leftArm.yScale = 1;
        if (!loose) lean(0);
        if (ownHammer(villager) && (d == null || atTheForge(d.gesture))) {
            smith(villager, d, limbSwing, limbSwingAmount, ageInTicks);
            return;
        }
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
            else if (CharacterModels.of(villager) == CharacterModels.CREEPY && !villager.getMainHandItem().isEmpty()) axes(villager, limbSwing, limbSwingAmount, ageInTicks);
            else if (loose) rest(limbSwing, limbSwingAmount);
            return;
        }
        float now = clock + ageInTicks - villager.tickCount;
        float t = Math.max(0, now - d.from);
        float in = smooth((d.start == null ? Math.min(t, d.until - now) : d.until - now) / EASE);
        // Hanging at the sides, swinging with the steps: whatever a gesture does not move.
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        set(rightArm, -step, 0, 0.06f);
        set(leftArm, step, 0, -0.06f);
        float headX = 0, headZ = 0;
        Bodies b = Bodies.of(villager);
        boolean hot = d.item.is(net.minecraft.world.item.Items.IRON_INGOT);
        switch (d.gesture) {
            case WAVE -> {
                if (Outfits.keepsTool(villager)) { // with the other hand, and the lantern stays where it was
                    keeper(villager, limbSwing, limbSwingAmount, ageInTicks);
                    set(leftArm, -0.15f, 0, -2.55f - 0.35f * Mth.sin(t * 0.65f));
                    headZ = -0.1f;
                    break;
                }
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
                if (hot) hold(leftArm, b, 4.5f, TOOL_Y, -b.front() - 4, in); // the tongs, over the anvil
                else set(leftArm, -0.7f, 0.35f, 0);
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
                lean(0.25f * push * in);
                float end = toolEnd(b, push);
                hold(rightArm, b, -2, TOOL_Y, end - 1.5f, in);
                hold(leftArm, b, 2, TOOL_Y + 0.5f, end - 4, in);
                headX = 0.12f;
            }
            case COVER -> {
                set(leftArm, -2.05f + 0.06f * Mth.sin(t * 0.5f), 0.62f, 0);
                set(rightArm, -1.25f + 0.25f * Mth.sin(t * 0.22f), 0.35f * Mth.sin(t * 0.13f), 0);
                headX = 0.3f;
            }
            case TOW -> {
                set(rightArm, -1.25f + 0.05f * Mth.sin(t * 0.3f), 0, 0);
                set(leftArm, 1.05f + 0.05f * Mth.sin(t * 0.4f), 0, -0.1f);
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
            case CLIMB -> {
                float[] c = PoleView.limbs(villager, ageInTicks - villager.tickCount);
                set(rightArm, c[0], -0.12f, 0);
                set(leftArm, c[1], 0.12f, 0);
                rightLeg.xRot = c[2];
                leftLeg.xRot = c[3];
                headX = -0.3f;
            }
            case CAST -> {
                // Back over the shoulder, and out with the whole arm.
                float back = smooth(t / Angling.BACK), out = smooth((t - Angling.BACK) / 5), rests = smooth((t - 20) / 12);
                float up = Mth.lerp(out, Mth.lerp(back, -1.05f, -2.7f), Mth.lerp(rests, -0.75f, -1.05f));
                set(rightArm, up, -0.2f, 0);
                set(leftArm, Mth.lerp(out, Mth.lerp(back, -0.9f, -1.7f), -0.9f), 0.5f, 0);
                lean((-0.12f * back * (1 - out) + 0.16f * out * (1 - rests)) * in);
                headX = 0.1f;
            }
            case FISH -> {
                float sway = 0.04f * Mth.sin(t * 0.09f);
                set(rightArm, -1.05f + sway, -0.2f, 0);
                set(leftArm, -0.9f + sway, 0.5f, 0);
                headX = 0.18f;
            }
            case REEL -> {
                // It bites: a pull, hand over hand until it is out, and the left one goes for it.
                boolean fish = !d.item.isEmpty();
                float strike = smooth((t - Angling.STRIKE) / 5), out = smooth((t - Angling.OUT) / 6), got = smooth((t - Angling.HAND + 4) / 6);
                float pull = strike * (1 - got), pumps = t > Angling.STRIKE && t < Angling.OUT ? Mth.sin((t - Angling.STRIKE) * 0.55f) : 0;
                set(rightArm, -1.05f - 0.45f * pull - 0.18f * pumps - 0.35f * out * (1 - got), -0.2f, 0);
                set(leftArm, -0.9f - 0.35f * pull + 0.22f * pumps - (fish ? 0.45f * out : 0), 0.5f - (fish ? 0.45f * out : 0), 0);
                lean(-0.14f * pull * in);
                headX = 0.18f - 0.1f * pull + 0.1f * got;
                if (!fish) headZ = 0.12f * got * Mth.sin(t * 0.7f); // nothing on it
            }
            case STOW -> {
                float bend = FishingView.bend(t, Angling.PUTS, Angling.STOW);
                lean(0.5f * bend * in);
                set(leftArm, -1.25f + 0.45f * bend, 0.1f, 0);
                set(rightArm, -1.05f, -0.2f, 0);
                headX = 0.25f + 0.3f * bend;
            }
            case EMPTY -> {
                float over = Math.min(smooth(t / Angling.TIPS), smooth((Angling.EMPTY - t) / (Angling.EMPTY - Angling.EMPTIED)));
                float shake = t > Angling.FALLS && t < Angling.EMPTIED ? 0.05f * Mth.sin(t * 1.4f) : 0;
                set(rightArm, Mth.lerp(over, -2.1f, -1.4f) + shake, Mth.lerp(over, 0.12f, -0.3f), 0);
                set(leftArm, Mth.lerp(over, 0, -1.3f) + shake, 0.3f * over, 0);
                lean(0.15f * over * in);
                headX = 0.3f * over;
                headZ = 0.12f * (1 - over);
            }
            case SHOE -> set(rightArm, -0.7f, 0, 0); // only the farrier does ({@link #smith})
            case GIVE -> set(rightArm, -1.3f, -0.15f, 0);
            case HOLD, BEAR -> {
                if (hot && d.gesture == Gesture.HOLD) {
                    float end = toolEnd(b, 0);
                    hold(rightArm, b, -2, TOOL_Y, end - 1.5f, in);
                    hold(leftArm, b, 2, TOOL_Y + 0.5f, end - 4, in);
                } else {
                    set(rightArm, -0.95f, -0.3f, 0);
                    set(leftArm, -0.95f, 0.3f, 0);
                }
            }
        }
        ease(rightArm, in, -1);
        ease(leftArm, in, 1);
        headX *= in;
        headZ *= in;
        if (d.start != null && t < EASE) { // from one thing to another, by the shortest way
            float k = smooth(t / EASE);
            float[] s = d.start;
            set(rightArm, Mth.lerp(k, s[0], rightArm.xRot), Mth.lerp(k, s[1], rightArm.yRot), Mth.lerp(k, s[2], rightArm.zRot));
            set(leftArm, Mth.lerp(k, s[3], leftArm.xRot), Mth.lerp(k, s[4], leftArm.yRot), Mth.lerp(k, s[5], leftArm.zRot));
            headX = Mth.lerp(k, s[6], headX);
            headZ = Mth.lerp(k, s[7], headZ);
        }
        head.xRot += headX;
        head.zRot += headZ;
        LAST.put(villager.getId(), new float[] {rightArm.xRot, rightArm.yRot, rightArm.zRot, leftArm.xRot, leftArm.yRot, leftArm.zRot, headX, headZ});
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** What is held in both hands, the long shovel and the tongs: how high, in pixels from the neck, and how much it slopes down. */
    static final float TOOL_Y = 8, TOOL_DOWN = 0.17f;

    /** Where the near end of it is, before the belly and never in it: in pixels, and further out as they push. */
    static float toolEnd(Bodies b, float push) { return -b.front() - 0.5f - 5 * push; }

    /** The hand of a villager's loose arm to this point of the model, in pixels; a long way off, the arm gives a little. */
    private void hold(ModelPart arm, Bodies b, float x, float y, float z, float in) {
        // The arm hangs a little out of its shoulder.
        float out = (arm == leftArm ? 1 : -1) * (b.arm / 2f - 1), yaw = 0, dx = x - arm.x, dy = y - arm.y, dz = z - arm.z, ex = dx, ez = dz;
        for (int i = 0; i < 3; i++) {
            ex = dx - out * Mth.cos(yaw);
            ez = dz + out * Mth.sin(yaw);
            yaw = (float) Mth.atan2(-ex, -ez);
        }
        float far = Mth.sqrt(ex * ex + dy * dy + ez * ez);
        arm.yScale = Mth.lerp(in, 1, Mth.clamp(far / 8.5f, 0.8f, 1.35f));
        set(arm, -(float) Math.acos(Mth.clamp(dy / far, -1, 1)), yaw, 0);
    }

    /** Forward from the hips: the trunk, and with it the head and the loose arms. */
    private void lean(float much) {
        float down = 12 * (1 - Mth.cos(much)), forth = -12 * Mth.sin(much);
        lower(body, down, forth);
        lower(head, down, forth);
        lower(rightArm, down, forth);
        lower(leftArm, down, forth);
        body.xRot = body.getInitialPose().xRot + much;
    }

    /** The beerman's right arm between gestures. */
    private float restX, restZ;

    /** At rest and walking: what is carried hardly moves. */
    /** The creepy man with an axe in each hand: both up as he runs, and one after the other as he strikes. */
    private void axes(Villager villager, float limbSwing, float limbSwingAmount, float ageInTicks) {
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.3f;
        if (!villager.isAggressive()) {
            set(rightArm, -1.9f - step, 0, 0.25f);
            set(leftArm, -1.9f + step, 0, -0.25f);
            return;
        }
        float turn = ageInTicks % 40 / 20;
        set(rightArm, chop(turn), -0.15f, 0.1f);
        set(leftArm, chop((turn + 1) % 2), 0.15f, -0.1f);
    }

    /** Down fast in the first half of its turn, and up slowly the rest. */
    private static float chop(float turn) {
        return turn < 0.4f ? Mth.lerp(turn / 0.4f, -2.7f, -0.5f) : Mth.lerp((turn - 0.4f) / 1.6f, -0.5f, -2.7f);
    }

    private void rest(float limbSwing, float limbSwingAmount) {
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        var right = rightArm.getInitialPose();
        var left = leftArm.getInitialPose();
        if (scarf != null) set(rightArm, restX - step * (restX == 0.06f ? 1 : 0.15f), 0, restZ);
        else set(rightArm, right.xRot - step * (prop != null ? 0.15f : 1), right.yRot, right.zRot);
        set(leftArm, left.xRot + step, left.yRot, left.zRot);
    }

    // ---------------------------------------------------------------- the farrier

    private static boolean atTheForge(Gesture g) { return g == Gesture.HAMMER || g == Gesture.HOLD || g == Gesture.PEEL || g == Gesture.SHOE; }

    /** How each farrier was in the last picture: he goes from one thing to the next without letting go of the iron. */
    private static final class Smith {
        final float[] is = new float[7];
        float at = Float.NaN;
    }

    private static final Map<Integer, Smith> SMITHS = new HashMap<>();
    /** The tongs in his left hand: to the side, down, and how far out, in pixels. For {@link GestureItemLayer}. */
    float tongsYaw, tongsPitch, tongsOut;

    /**
     * The hammer in the right hand and the tongs in the left, always. The figures make the hammer and the iron meet: on an
     * anvil a block before him, and at a hoof when he kneels.
     */
    private void smith(Villager villager, Doing d, float limbSwing, float limbSwingAmount, float ageInTicks) {
        float now = clock + ageInTicks - villager.tickCount, t = d == null ? 0 : Math.max(0, now - d.from);
        float step = Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.7f;
        // Right arm, down and in; left arm, down and in; the tongs, in, down and out; and whether he kneels.
        float right = -0.1f - 0.15f * step, rightIn = 0, left = -0.1f + step, leftIn = 0, yaw = 0, pitch = 0.9f, out = 0, knee = 0;
        if (d != null) {
            float beat = (t % 16) / 16, up = beat < 0.7f ? Mth.sin(beat / 0.7f * Mth.HALF_PI) : 1 - (beat - 0.7f) / 0.3f;
            switch (d.gesture) {
                case HAMMER -> { right = -0.74f - 1.3f * up; rightIn = -0.49f; left = -1.42f; leftIn = 0.4f; yaw = 0.49f; pitch = 0; }
                case SHOE -> { right = -0.32f - 0.8f * up; rightIn = -0.49f; left = -0.78f; leftIn = 0.4f; yaw = 0.49f; pitch = 0; out = 2; knee = 1; }
                case PEEL -> { left = -1.3f; leftIn = 0.35f; yaw = 0.35f; pitch = 0; out = -4 + 10 * push(t); }
                default -> { left = -1.0f + 0.1f * step; leftIn = 0.1f; yaw = 0.1f; pitch = 0; }
            }
        }
        Smith s = SMITHS.computeIfAbsent(villager.getId(), id -> new Smith());
        float gone = now - s.at;
        float slow = gone >= 0 && gone < 20 ? 1 - (float) Math.exp(-gone / 2.5f) : 1, fast = gone >= 0 && gone < 20 ? 1 - (float) Math.exp(-gone / 0.7f) : 1;
        s.at = now;
        float[] to = {right, rightIn, left, leftIn, yaw, pitch, knee};
        for (int i = 0; i < to.length; i++) s.is[i] += (to[i] - s.is[i]) * (i == 0 ? fast : slow);
        float k = s.is[6], zR = 0.1f * (1 - Mth.clamp(s.is[1] / -0.49f, 0, 1)), zL = -0.12f * (1 - Mth.clamp(s.is[3] / 0.4f, 0, 1));
        set(rightArm, s.is[0], s.is[1], zR);
        set(leftArm, s.is[2], s.is[3], zL);
        tongsYaw = s.is[4];
        tongsPitch = s.is[5];
        tongsOut = out;
        // On one knee, bent over it.
        lower(rightArm, 6.5f * k, -4.5f * k);
        lower(leftArm, 6.5f * k, -4.5f * k);
        lower(head, 6.5f * k, -4.5f * k);
        lower(body, 5 * k, 0);
        lower(rightLeg, 5 * k, 0);
        lower(leftLeg, 5 * k, 0);
        body.xRot = body.getInitialPose().xRot + 0.38f * k;
        rightLeg.xRot = Mth.lerp(k, rightLeg.xRot, 1.45f);
        leftLeg.xRot = Mth.lerp(k, leftLeg.xRot, -1.25f);
        head.xRot += d == null || d.gesture == Gesture.HOLD ? 0 : 0.25f + 0.15f * k;
    }

    private static void lower(ModelPart part, float down, float forth) {
        var rest = part.getInitialPose();
        part.y = rest.y + down;
        part.z = rest.z + forth;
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
                .rotateY((float) Math.toRadians(Mth.rotLerp(part, villager.yBodyRotO, villager.yBodyRot) - 180)).mul(-1, -1, 1).div(0.9375f)
                .add(loose ? -rightArm.x / 16 : b.shoulder() / 16f, 1.501f + (b.taller - rightArm.y) / 16f, 0);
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
