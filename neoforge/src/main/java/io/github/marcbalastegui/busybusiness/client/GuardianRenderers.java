package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.IronGolemRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;

import java.util.ArrayList;
import java.util.List;

/**
 * The looks of the commander golem and the good pillager (art by the designer, 17 Dec). The client does not see
 * the server's tags, so they are known by their name, which the server gives as a translation key.
 */
public final class GuardianRenderers {
    private GuardianRenderers() {}

    private static final ResourceLocation GOOD_PILLAGER =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/good_pillager.png");

    static boolean named(Entity e, String key) {
        Component name = e.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t && t.getKey().equals(key);
    }

    public static boolean isGoodPillager(Entity e) { return named(e, "busybusiness.good_pillager.name"); }

    /** Whether over a drawing of his own he wears what is worn there: the good pillager, but on the plains his is that of the plains (Marc, 27 Dec). */
    static boolean dressesAsThere(Villager x) { return x.getVillagerData().getType() != net.minecraft.world.entity.npc.VillagerType.PLAINS && isGoodPillager(x); }

    private static final String FARRIER = "busybusiness.farrier.name";
    /** One plain colour, until his own is drawn: no other fits his body. */
    private static final ResourceLocation CLAY = ResourceLocation.withDefaultNamespace("textures/block/terracotta.png");

    /** The villagers with a whole texture of their own, by the key of their name, once the art is there. */
    private static final java.util.Map<String, ResourceLocation> OWN = java.util.Map.of(
            "busybusiness.good_pillager.name", GOOD_PILLAGER,
            "busybusiness.vagrant.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/vagrant.png"),
            "busybusiness.nomad.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/nomad.png"),
            "busybusiness.gibberish.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/gibberish_man.png"),
            "busybusiness.creepy.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/creepy_man.png"),
            "busybusiness.dealer.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/dealer.png"),
            "busybusiness.beerman.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/beerman.png"),
            FARRIER, ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/farrier.png"));
    private static final java.util.Map<ResourceLocation, Boolean> THERE = new java.util.HashMap<>();

    /** The villager's own texture, if they have one and it has been drawn. */
    static ResourceLocation own(Entity e) {
        if (Apparitions.isPurple(e)) return Visions.purple();
        Component name = e.getCustomName();
        if (name == null || !(name.getContents() instanceof TranslatableContents t)) return null;
        ResourceLocation tex = OWN.get(t.getKey());
        if (tex == null) return null;
        return THERE.computeIfAbsent(tex, x -> net.minecraft.client.Minecraft.getInstance().getResourceManager()
                .getResource(x).isPresent()) ? tex : t.getKey().equals(FARRIER) ? CLAY : null;
    }

    /** From a standing villager's feet to their seat, in blocks: the hips (12 pixels) less half a leg, as drawn. */
    private static final double SIT_LOWER = 0.58, PIXEL = 0.9375 / 16;

    /** The same for this one, whose hips are higher or lower with their legs. */
    static double seat(Villager villager) { return SIT_LOWER + PIXEL * Bodies.of(villager).taller; }

    /** The benches by the fire (world/Town) are unseen armor stands; boats and carts stay as in Minecraft. And on a camel they sit too (Marc, 1 Jan). */
    static boolean onBench(Entity e) {
        return e.getVehicle() instanceof net.minecraft.world.entity.animal.camel.Camel || e.getVehicle() instanceof net.minecraft.world.entity.decoration.ArmorStand seat && seat.isInvisible();
    }

    /** The iron golems: the commander and the firefighters are each of another make. */
    public static final class Golems extends IronGolemRenderer {
        private final net.minecraft.client.model.IronGolemModel<IronGolem> usual, slim, commander;

        public Golems(EntityRendererProvider.Context context) {
            super(context);
            usual = model;
            slim = new net.minecraft.client.model.IronGolemModel<>(context.bakeLayer(FirefighterModel.LAYER));
            commander = new net.minecraft.client.model.IronGolemModel<>(context.bakeLayer(CommanderModel.LAYER));
            // The cracks and the poppy are drawn for the usual one.
            List<RenderLayer<IronGolem, net.minecraft.client.model.IronGolemModel<IronGolem>>> wrapped = new ArrayList<>();
            for (RenderLayer<IronGolem, net.minecraft.client.model.IronGolemModel<IronGolem>> layer : layers) {
                wrapped.add(new RenderLayer<>(this) {
                    @Override
                    public void render(PoseStack pose, MultiBufferSource buffers, int light, IronGolem golem, float limbSwing,
                                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                        if (!isFirefighter(golem) && !isCommander(golem)) layer.render(pose, buffers, light, golem, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
                    }
                });
            }
            layers.clear();
            layers.addAll(wrapped);
            layers.add(new RenderLayer<>(this) { // the commander's own cracks
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, IronGolem golem, float limbSwing,
                                   float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                    ResourceLocation cracks = CommanderModel.CRACKS.get(golem.getCrackiness());
                    if (cracks != null && isCommander(golem) && !golem.isInvisible()) renderColoredCutoutModel(getParentModel(), cracks, pose, buffers, light, golem, -1);
                }
            });
        }

        private static boolean isFirefighter(IronGolem golem) { return io.github.marcbalastegui.busybusiness.world.Firefighters.isNamed(golem); }

        private static boolean isCommander(IronGolem golem) { return named(golem, "busybusiness.commander.name"); }

        @Override
        public void render(IronGolem golem, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            model = isFirefighter(golem) ? slim : isCommander(golem) ? commander : usual;
            super.render(golem, yaw, partialTick, pose, buffers, light);
        }

        /** Over the crest. */
        @Override
        protected void renderNameTag(IronGolem golem, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
            pose.pushPose();
            if (isCommander(golem)) pose.translate(0, 0.5, 0);
            super.renderNameTag(golem, name, pose, buffers, light, partialTick);
            pose.popPose();
        }

        @Override
        protected float getShadowRadius(IronGolem golem) { return isFirefighter(golem) ? 0.45f : isCommander(golem) ? 0.95f : super.getShadowRadius(golem); }

        @Override
        public ResourceLocation getTextureLocation(IronGolem golem) {
            return isFirefighter(golem) ? FirefighterModel.TEXTURE : isCommander(golem) ? CommanderModel.TEXTURE : super.getTextureLocation(golem);
        }
    }

    /** The villagers: each with the model of their body, and the clothes cut to it. */
    public static final class Villagers extends VillagerRenderer {
        private final java.util.Map<Bodies, GestureModel> models = new java.util.EnumMap<>(Bodies.class);
        private final java.util.Map<CharacterModels, GestureModel> characters = new java.util.EnumMap<>(CharacterModels.class);

        public Villagers(EntityRendererProvider.Context context) {
            super(context);
            for (Bodies b : Bodies.values()) models.put(b, new GestureModel(context.bakeLayer(GestureModel.layerOf(b))));
            for (CharacterModels c : CharacterModels.values()) characters.put(c, new GestureModel(context.bakeLayer(c.layer), true));
            this.model = models.get(Bodies.USUAL);
            List<RenderLayer<Villager, VillagerModel<Villager>>> wrapped = new ArrayList<>();
            for (RenderLayer<Villager, VillagerModel<Villager>> layer : layers) {
                if (layer instanceof net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer<?, ?>) {
                    wrapped.add(new GestureItemLayer(this, context.getItemInHandRenderer()));
                    continue;
                }
                wrapped.add(layer instanceof VillagerProfessionLayer<?, ?> ? new ClothesLayer(this, context.getResourceManager()) : layer);
            }
            layers.clear();
            layers.addAll(wrapped);
        }

        @Override
        public void render(Villager villager, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            CharacterModels character = CharacterModels.of(villager);
            model = character != null ? characters.get(character) : models.get(Bodies.of(villager));
            Neighbours.Head was = Neighbours.turn(villager, partialTick);
            float round = FishingView.turned(villager, partialTick); // to the sack at a fisherman's side
            if (round == 0) super.render(villager, yaw, partialTick, pose, buffers, light);
            else {
                float body = villager.yBodyRot, bodyO = villager.yBodyRotO, head = villager.yHeadRot, headO = villager.yHeadRotO;
                villager.yBodyRot += round;
                villager.yBodyRotO += round;
                villager.yHeadRot += round;
                villager.yHeadRotO += round;
                super.render(villager, yaw, partialTick, pose, buffers, light);
                villager.yBodyRot = body;
                villager.yBodyRotO = bodyO;
                villager.yHeadRot = head;
                villager.yHeadRotO = headO;
            }
            if (was != null) was.back(villager);
        }

        /** Who lies in the street falls down, on their back or on their face, over the place where they stand. */
        @Override
        protected void setupRotations(Villager villager, PoseStack pose, float bob, float bodyYaw, float partialTick, float scale) {
            super.setupRotations(villager, pose, bob, bodyYaw, partialTick, scale);
            var gesture = GestureModel.of(villager);
            if (gesture == io.github.marcbalastegui.busybusiness.world.Gesture.BEAR) {
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
                return;
            }
            if (gesture == io.github.marcbalastegui.busybusiness.world.Gesture.COVER || gesture == io.github.marcbalastegui.busybusiness.world.Gesture.TOW) {
                // Against the wind, or with somebody's weight behind.
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-11 * net.minecraft.util.Mth.clamp((GestureModel.since(villager) + partialTick) / 8, 0, 1)));
                return;
            }
            boolean back = gesture == io.github.marcbalastegui.busybusiness.world.Gesture.LIE;
            if (!back && gesture != io.github.marcbalastegui.busybusiness.world.Gesture.SLUMP) return;
            float down = net.minecraft.util.Mth.clamp((GestureModel.since(villager) + partialTick) / 10, 0, 1);
            down *= down;
            pose.translate(0, 0.3f * down, 0);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees((back ? 90 : -90) * down));
            pose.translate(0, -0.9f * down, 0);
        }

        /** On a bench they are drawn lower, so that they sit on the log their feet stand on for the server. */
        @Override
        public net.minecraft.world.phys.Vec3 getRenderOffset(Villager villager, float partialTick) {
            var offset = super.getRenderOffset(villager, partialTick);
            return onBench(villager) ? offset.add(0, -seat(villager), 0) : offset;
        }

        @Override
        protected void scale(Villager villager, PoseStack pose, float partialTick) {
            super.scale(villager, pose, partialTick);
            float stretch = Neighbours.stretch(villager, partialTick);
            pose.scale(1 / stretch, stretch, 1 / stretch);
            if (CharacterModels.of(villager) == null) pose.translate(0, -Bodies.of(villager).taller / 16f, 0); // on their feet, whatever the legs
        }

        @Override
        protected float getShadowRadius(Villager villager) {
            Bodies b = Bodies.of(villager);
            CharacterModels character = CharacterModels.of(villager);
            return super.getShadowRadius(villager) * (character != null ? character.shadow : b.width / 8f);
        }

        @Override
        public ResourceLocation getTextureLocation(Villager villager) {
            ResourceLocation tex = own(villager);
            if (tex == null) tex = SkinTones.of(villager);
            ResourceLocation skin = Tailor.of(tex != null ? tex : super.getTextureLocation(villager), Bodies.of(villager));
            return Neighbours.isFaceless(villager) ? Neighbours.blank(skin) : skin;
        }
    }
}
