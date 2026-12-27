package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Windkeepers;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * What they wear in the villages of the desert (Marc, 27 Dec): six outfits, always the same one for each neighbour, and that
 * of the windkeepers. The painted part goes where the clothes of the biome go ({@link ClothesLayer}), cut to each body; what
 * sticks out of the head and the shoulders has boxes of its own, drawn here, and so do the scarf and what a windkeeper carries.
 */
final class Outfits extends RenderLayer<Villager, VillagerModel<Villager>> {
    /** A box of its own: where its drawing is, its size, where it goes in the part of the body it moves with, and how much it is let out. */
    private record Box(int u, int v, int w, int h, int d, float x, float y, float z, float grow) {}

    enum Outfit {
        TURBAN(List.of(new Box(0, 0, 9, 3, 9, -4.5f, -11, -4.5f, 0.6f), new Box(36, 0, 2, 2, 1, -1, -11, -5.9f, 0.05f), new Box(42, 0, 3, 7, 1, 1, -8, 4.7f, 0)), List.of()),
        INDIGO(List.of(new Box(0, 0, 9, 3, 9, -4.5f, -11, -4.5f, 0.5f)), List.of(new Box(0, 12, 9, 2, 7, -4.5f, -0.5f, -3.5f, 0.4f))),
        CHECKS(List.of(new Box(0, 0, 9, 5, 1, -4.5f, -0.2f, 3.3f, 0), new Box(20, 0, 1, 4, 5, -5, -0.2f, -1.5f, 0), new Box(20, 0, 1, 4, 5, 4, -0.2f, -1.5f, 0)), List.of()),
        VEIL(List.of(), List.of(new Box(0, 0, 9, 5, 7, -4.5f, -0.6f, -3.5f, 0.45f))),
        STRAW(List.of(new Box(0, 0, 14, 1, 14, -7, -8.2f, -7, 0), new Box(0, 15, 8, 3, 8, -4, -11, -4, 0.55f)), List.of()),
        FEZ(List.of(new Box(0, 0, 6, 4, 6, -3, -13.6f, -3, 0.3f), new Box(24, 0, 1, 4, 1, 3.3f, -13.4f, -0.5f, 0)), List.of()),
        WINDKEEPER(List.of(new Box(0, 0, 9, 3, 9, -4.5f, -11, -4.5f, 0.5f), new Box(36, 0, 10, 3, 1, -5, -7.2f, -5.2f, 0.05f)),
                List.of(new Box(0, 12, 10, 3, 8, -5, -0.8f, -4, 0.3f), new Box(36, 12, 7, 8, 3, -3.5f, 2, 3.5f, 0), new Box(0, 23, 11, 3, 3, -5.5f, -1.2f, 3.7f, 0),
                        new Box(28, 23, 1, 14, 1, -5, -4, 5, 0), new Box(32, 23, 1, 14, 1, -6.2f, -4, 5.6f, 0), new Box(36, 23, 2, 3, 2, 4.6f, 8.5f, -1.5f, 0),
                        new Box(44, 23, 1, 2, 1, 5.1f, 11.5f, -1, 0)));

        final ResourceLocation drawing = texture(name().toLowerCase(java.util.Locale.ROOT)), more = texture(name().toLowerCase(java.util.Locale.ROOT) + "_more");
        private final ModelPart head, body;

        Outfit(List<Box> head, List<Box> body) {
            this.head = head.isEmpty() ? null : bake(head);
            this.body = body.isEmpty() ? null : bake(body);
        }
    }

    private static final int NEIGHBOURS = Outfit.WINDKEEPER.ordinal();

    /** What a windkeeper has in the right hand, as drawn for them. */
    private enum Tool {
        HORN(new Box(0, 0, 2, 2, 4, -1.5f, 9.6f, -6, 0), new Box(12, 0, 4, 4, 2, -2.5f, 8.6f, -8, 0)),
        LANTERN(new Box(0, 0, 4, 5, 4, -2.5f, 10.5f, -5, 0), new Box(16, 0, 1, 1, 3, -1, 10, -3.5f, 0)),
        SPADE(new Box(0, 0, 1, 18, 1, -1, 1, -3, 0), new Box(4, 0, 4, 5, 1, -2.5f, 18, -3, 0));

        final ResourceLocation drawing = texture("windkeeper_" + name().toLowerCase(java.util.Locale.ROOT));
        final ModelPart part;

        Tool(Box... boxes) { part = bake(List.of(boxes)); }
    }

    private static final ResourceLocation SCARF = texture("scarf"), SCARF_MORE = texture("scarf_more");
    private static final ModelPart ROUND_THE_NECK = bake(List.of(new Box(0, 0, 9, 3, 7, -4.5f, -0.9f, -3.5f, 0.62f), new Box(32, 0, 3, 7, 1, 0.5f, 0, 3.7f, 0)));

    Outfits(RenderLayerParent<Villager, VillagerModel<Villager>> parent) { super(parent); }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/villager/outfit/" + name + ".png");
    }

    private static ModelPart bake(List<Box> boxes) {
        CubeListBuilder cubes = CubeListBuilder.create();
        for (Box b : boxes) cubes.texOffs(b.u, b.v).addBox(b.x, b.y, b.z, b.w, b.h, b.d, new CubeDeformation(b.grow));
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("all", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    /** What this villager wears in place of the clothes of the biome, or null. */
    static Outfit of(Villager villager) {
        if (Windkeepers.isNamed(villager)) return Outfit.WINDKEEPER;
        if (villager.getVillagerData().getType() != VillagerType.DESERT) return null;
        var id = villager.getUUID();
        long mix = (id.getMostSignificantBits() ^ id.getLeastSignificantBits() * 31) * 0x9E3779B97F4A7C15L;
        return Outfit.values()[(int) Math.floorMod(mix >>> 32, (long) NEIGHBOURS)];
    }

    /** The thing in the hand of a windkeeper, or null. */
    private static Tool tool(Villager villager) {
        ItemStack hand = villager.getMainHandItem();
        return hand.is(Items.GOAT_HORN) ? Tool.HORN : hand.is(Items.LANTERN) ? Tool.LANTERN : hand.is(Items.IRON_SHOVEL) ? Tool.SPADE : null;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (villager.isInvisible() || GuardianRenderers.own(villager) != null && !GuardianRenderers.dressesAsThere(villager)) return;
        VillagerModel<Villager> model = getParentModel();
        Bodies b = Bodies.of(villager);
        Outfit o = of(villager);
        ModelPart body = model.root().getChild("body");
        if (o != null) {
            // Whoever wears the hat of their trade has nothing else on the head.
            if (o.head != null && !ClothesLayer.hasTradeHat(villager)) draw(o.head, model.getHead(), 1, 1, o.more, pose, buffers, light);
            if (o.body != null) draw(o.body, body, b.slope() > 0 ? 1 : b.width / 8f, b.slope() > 0 ? 1 : b.depth / 6f, o.more, pose, buffers, light);
        }
        if (o == Outfit.WINDKEEPER && model instanceof GestureModel arms && arms.rightArm.visible && GestureModel.of(villager) == null) {
            Tool tool = tool(villager);
            if (tool != null) draw(tool.part, arms.rightArm, 1, 1, tool.drawing, pose, buffers, tool == Tool.LANTERN ? LightTexture.FULL_BRIGHT : light);
        }
        if (villager.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.SCARF.get())) {
            renderColoredCutoutModel(model, Tailor.of(SCARF, b), pose, buffers, light, villager, -1);
            draw(ROUND_THE_NECK, body, b.slope() > 0 ? 1 : b.width / 8f, b.slope() > 0 ? 1 : b.depth / 6f, SCARF_MORE, pose, buffers, light);
        }
    }

    private static void draw(ModelPart what, ModelPart on, float wide, float deep, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        on.translateAndRotate(pose);
        pose.scale(wide, 1, deep);
        what.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
