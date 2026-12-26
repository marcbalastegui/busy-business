package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * The firefighter golem (Marc, 26 Dec): slim, two blocks high with its helmet, so that it goes in by any door. It has the
 * parts of the iron golem by the same names, and so it moves as it does.
 */
final class FirefighterModel {
    private FirefighterModel() {}

    static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "firefighter"), "main");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/firefighter_golem.png");

    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3, -7, -3, 6, 7, 6) // head
                .texOffs(8, 42).addBox(-1, -4, -5, 2, 4, 2) // nose
                .texOffs(0, 24).addBox(-3.5f, -8, -3.5f, 7, 3, 7) // helmet
                .texOffs(24, 0).addBox(-4, -5, -4.5f, 8, 1, 10) // brim
                .texOffs(40, 24).addBox(-0.5f, -9, -3.5f, 1, 1, 7) // crest
                .texOffs(10, 49).addBox(-1.5f, -8, -4.5f, 3, 3, 1), // badge
                PartPose.offset(0, 1, -0.5f));
        mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 13).addBox(-4, 0, -2.5f, 8, 6, 5) // chest
                .texOffs(16, 42).addBox(-2, 6, -1.5f, 4, 3, 3) // waist
                .texOffs(30, 42).addBox(-3.5f, 9, -2, 7, 2, 4) // belt
                .texOffs(26, 13).addBox(-2.5f, -1, 2.5f, 5, 8, 3) // water tank
                .texOffs(26, 49).addBox(-1, -2, 3.5f, 2, 1, 1) // valve
                .texOffs(0, 49).addBox(-2, 7, 2, 4, 4, 1), // hose
                PartPose.offset(0, 1, 0));
        mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(44, 34).addBox(-2, -1.5f, -2, 3, 3, 4) // shoulder
                .texOffs(52, 42).addBox(-1, 1.5f, -1, 2, 4, 2) // arm
                .texOffs(28, 24).addBox(-1.5f, 5, -1.5f, 3, 7, 3) // forearm
                .texOffs(0, 34).addBox(-2.75f, 14, -2, 4, 4, 4) // bucket
                .texOffs(18, 49).addBox(-2.25f, 12, -0.5f, 3, 2, 1), // handle
                PartPose.offset(-5, 2, 0));
        mesh.getRoot().addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(44, 34).addBox(-1, -1.5f, -2, 3, 3, 4) // shoulder
                .texOffs(52, 42).addBox(-1, 1.5f, -1, 2, 4, 2) // arm
                .texOffs(28, 24).addBox(-1.5f, 5, -1.5f, 3, 7, 3), // forearm
                PartPose.offset(5, 2, 0));
        mesh.getRoot().addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 42).addBox(-1, 0, -1, 2, 5, 2) // thigh
                .texOffs(16, 34).addBox(-1.5f, 4, -1.5f, 3, 5, 3) // shin
                .texOffs(28, 34).addBox(-1.5f, 9, -3, 3, 3, 5), // boot
                PartPose.offset(-2, 12, 0));
        mesh.getRoot().addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(0, 42).addBox(-1, 0, -1, 2, 5, 2) // thigh
                .texOffs(16, 34).addBox(-1.5f, 4, -1.5f, 3, 5, 3) // shin
                .texOffs(28, 34).addBox(-1.5f, 9, -3, 3, 3, 5), // boot
                PartPose.offset(2, 12, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }
}
