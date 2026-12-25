package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.IronGolem;

/** The firefighter golem's leather helmet and the wooden bucket in its hand. */
public final class FirefighterLayer extends RenderLayer<IronGolem, IronGolemModel<IronGolem>> {
    public static final ModelLayerLocation MODEL =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "firefighter"), "main");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/firefighter_gear.png");

    private final ModelPart helmet, bucket;

    public FirefighterLayer(RenderLayerParent<IronGolem, IronGolemModel<IronGolem>> parent, ModelPart root) {
        super(parent);
        helmet = root.getChild("helmet");
        bucket = root.getChild("bucket");
    }

    /** Each in the space of the part that wears it: the golem's head, and its right arm. */
    public static LayerDefinition model() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("helmet", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.5f, -14, -6, 9, 5, 9)
                .texOffs(0, 14).addBox(-6, -9, -7.5f, 12, 1, 13)
                .texOffs(36, 0).addBox(-1, -16, -5.5f, 2, 3, 8)
                .texOffs(0, 28).addBox(-2, -13.5f, -7, 4, 4, 1), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("bucket", CubeListBuilder.create()
                .texOffs(0, 34).addBox(-14, 20, -9.5f, 6, 7, 6)
                .texOffs(24, 34).addBox(-14, 17.5f, -7, 6, 1, 1)
                .texOffs(24, 37).addBox(-14, 18.5f, -7, 1, 2, 1)
                .texOffs(24, 37).addBox(-9, 18.5f, -7, 1, 2, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, IronGolem golem, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (golem.isInvisible() || !GuardianRenderers.named(golem, "busybusiness.firefighter.name")) return;
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(golem, 0);
        pose.pushPose();
        getParentModel().root().getChild("head").translateAndRotate(pose);
        helmet.render(pose, to, light, overlay);
        pose.popPose();
        pose.pushPose();
        getParentModel().getFlowerHoldingArm().translateAndRotate(pose);
        bucket.render(pose, to, light, overlay);
        pose.popPose();
    }
}
