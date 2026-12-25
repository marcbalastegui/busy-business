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

    private static final ResourceLocation COMMANDER =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/commander_golem.png");
    private static final ResourceLocation GOOD_PILLAGER =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/good_pillager.png");

    static boolean named(Entity e, String key) {
        Component name = e.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t && t.getKey().equals(key);
    }

    public static boolean isGoodPillager(Entity e) { return named(e, "busybusiness.good_pillager.name"); }

    /** The villagers with a whole texture of their own, by the key of their name, once the art is there. */
    private static final java.util.Map<String, ResourceLocation> OWN = java.util.Map.of(
            "busybusiness.good_pillager.name", GOOD_PILLAGER,
            "busybusiness.vagrant.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/vagrant.png"),
            "busybusiness.nomad.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/nomad.png"),
            "busybusiness.gibberish.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/gibberish_man.png"),
            "busybusiness.creepy.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/creepy_man.png"),
            "busybusiness.dealer.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/dealer.png"),
            "busybusiness.beerman.name", ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/beerman.png"));
    private static final java.util.Map<ResourceLocation, Boolean> THERE = new java.util.HashMap<>();

    /** The villager's own texture, if they have one and it has been drawn. */
    static ResourceLocation own(Entity e) {
        if (Visions.is(e)) return Visions.purple();
        Component name = e.getCustomName();
        if (name == null || !(name.getContents() instanceof TranslatableContents t)) return null;
        ResourceLocation tex = OWN.get(t.getKey());
        if (tex == null) return null;
        return THERE.computeIfAbsent(tex, x -> net.minecraft.client.Minecraft.getInstance().getResourceManager()
                .getResource(x).isPresent()) ? tex : null;
    }

    /** From a standing villager's feet to their seat, in blocks: the hips (12 pixels) less half a leg, as drawn. */
    static final double SIT_LOWER = 0.58;

    /** The benches by the fire (world/Town) are unseen armor stands; boats and carts stay as in Minecraft. */
    static boolean onBench(Entity e) {
        return e.getVehicle() instanceof net.minecraft.world.entity.decoration.ArmorStand seat && seat.isInvisible();
    }

    /** The iron golems: the commander wears his sash and badge. */
    public static final class Golems extends IronGolemRenderer {
        public Golems(EntityRendererProvider.Context context) {
            super(context);
            addLayer(new FirefighterLayer(this, context.bakeLayer(FirefighterLayer.MODEL)));
        }

        @Override
        public ResourceLocation getTextureLocation(IronGolem golem) {
            return named(golem, "busybusiness.commander.name") ? COMMANDER : super.getTextureLocation(golem);
        }
    }

    /**
     * The villagers: the good pillager is a whole texture of his own, so the biome and trade clothes are not drawn
     * over it.
     */
    public static final class Villagers extends VillagerRenderer {
        public Villagers(EntityRendererProvider.Context context) {
            super(context);
            this.model = new GestureModel(context.bakeLayer(GestureModel.LAYER));
            List<RenderLayer<Villager, VillagerModel<Villager>>> wrapped = new ArrayList<>();
            for (RenderLayer<Villager, VillagerModel<Villager>> layer : layers) {
                if (layer instanceof net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer<?, ?>) {
                    wrapped.add(new GestureItemLayer(this, context.getItemInHandRenderer()));
                    continue;
                }
                if (!(layer instanceof VillagerProfessionLayer<?, ?>)) {
                    wrapped.add(layer);
                    continue;
                }
                wrapped.add(new RenderLayer<>(this) {
                    @Override
                    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                        if (own(villager) != null) return;
                        layer.render(pose, buffers, light, villager, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
                    }
                });
            }
            layers.clear();
            layers.addAll(wrapped);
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
            return onBench(villager) ? offset.add(0, -SIT_LOWER, 0) : offset;
        }

        @Override
        public ResourceLocation getTextureLocation(Villager villager) {
            ResourceLocation tex = own(villager);
            return tex != null ? tex : super.getTextureLocation(villager);
        }
    }
}
