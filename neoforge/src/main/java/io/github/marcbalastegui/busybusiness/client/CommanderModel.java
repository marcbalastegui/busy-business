package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Crackiness;

import java.util.Map;

/**
 * The commander golem (Marc, 28 Dec): of bluish iron, bigger than the others, with few parts and vines like them. The
 * parts have the names of the iron golem's, so he moves like one.
 */
final class CommanderModel {
    private CommanderModel() {}

    static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "commander"), "main");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/commander_golem.png");
    /** Those of Minecraft are drawn for its own golem. */
    static final Map<Crackiness.Level, ResourceLocation> CRACKS = Map.of(Crackiness.Level.LOW, cracks("low"),
            Crackiness.Level.MEDIUM, cracks("medium"), Crackiness.Level.HIGH, cracks("high"));

    private static ResourceLocation cracks(String much) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/commander_golem_cracks_" + much + ".png");
    }

    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(26, 25).addBox(-5, -11, -5, 10, 12, 9) // head, the helmet painted on
                .texOffs(118, 0).addBox(-1.5f, -4, -7, 3, 6, 2) // nose
                .texOffs(0, 64).addBox(-1, -14, -5.5f, 2, 4, 11), // crest
                PartPose.offset(0, -13, -3));
        mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(26, 0).addBox(-10, -1, -6, 20, 13, 12) // chest
                .texOffs(68, 48).addBox(-6, 12, -4, 12, 8, 8), // waist and belt
                PartPose.offset(0, -13, 0));
        mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6, -3, -3.5f, 6, 28, 7) // arm and gauntlet
                .texOffs(0, 46).addBox(-7, -5, -4.5f, 8, 9, 9), // shoulder
                PartPose.offset(-10, -11, 0));
        mesh.getRoot().addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(0, -3, -3.5f, 6, 28, 7) // arm and gauntlet
                .texOffs(34, 46).addBox(-1, -5, -4.5f, 8, 9, 9), // shoulder
                PartPose.offset(10, -11, 0));
        mesh.getRoot().addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(90, 0).addBox(-3.5f, -3, -3.5f, 7, 17, 7), // leg
                PartPose.offset(-4.5f, 10, 0));
        mesh.getRoot().addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(90, 24).addBox(-3.5f, -3, -3.5f, 7, 17, 7), // leg
                PartPose.offset(4.5f, 10, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
