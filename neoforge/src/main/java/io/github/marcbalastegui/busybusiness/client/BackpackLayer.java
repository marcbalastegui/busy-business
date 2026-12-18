package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.item.BackpackItem;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;

import java.util.function.Function;

/**
 * The backpack on the back (DESIGN.md 6, paso 8; drawn by Daemon Designer, docs/ENTREGA_DISENO_VECINOS.md): on a
 * player who wears one, and on the nomad always.
 */
public final class BackpackLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    public static final ModelLayerLocation MODEL = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "backpack"), "main");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/backpack.png");

    private final ModelPart pack;
    private final Function<M, ModelPart> body;
    /** From the middle of the body to its back, in pixels. */
    private final float back;

    public BackpackLayer(RenderLayerParent<T, M> parent, ModelPart pack, Function<M, ModelPart> body, float back) {
        super(parent);
        this.pack = pack;
        this.body = body;
        this.back = back;
    }

    /** The three cubes of the drawing. Turned round, so that the flap and buckles ("front") look away from the back. */
    public static LayerDefinition model() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pack", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, 1, -4, 8, 10, 4)
                .texOffs(0, 14).addBox(-3, 6, -6, 6, 4, 2)
                .texOffs(0, 22).addBox(-5, -3, -4, 10, 4, 4), PartPose.rotation(0, (float) Math.PI, 0));
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || entity.isBaby()) return;
        boolean has = entity instanceof Villager ? GuardianRenderers.named(entity, "busybusiness.nomad.name")
                : entity.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof BackpackItem;
        if (!has) return;
        pose.pushPose();
        body.apply(getParentModel()).translateAndRotate(pose);
        pose.translate(0, 0, back / 16f);
        pack.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
