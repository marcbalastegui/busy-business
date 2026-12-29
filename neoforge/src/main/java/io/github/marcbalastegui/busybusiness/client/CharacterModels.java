package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;

import java.util.function.Supplier;

/**
 * The villagers with a body of their own (Marc, 28 Dec): the fat beerman, the creepy man with his head hanging, and the
 * hunchback who talks gibberish. A dozen boxes each at most, the rest painted. The parts have the names of the
 * villager's, so they walk, sit and gesture as the others do ({@link GestureModel}); their arms are never folded, and
 * what they carry ("prop") is put away while they do something with their hands.
 */
enum CharacterModels {
    BEERMAN("beerman", 1.6f, CharacterModels::beerman),
    CREEPY("creepy", 1, CharacterModels::creepy),
    GIBBERISH("gibberish", 1.2f, CharacterModels::gibberish),
    FARRIER("farrier", 1.5f, CharacterModels::farrier);

    final ModelLayerLocation layer;
    /** How much bigger than the villagers' their shadow is. */
    final float shadow;
    final Supplier<LayerDefinition> make;
    private final String key;

    CharacterModels(String name, float shadow, Supplier<LayerDefinition> make) {
        layer = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, name), "main");
        key = "busybusiness." + name + ".name";
        this.shadow = shadow;
        this.make = make;
    }

    /** Which of them this villager is, or null. */
    static CharacterModels of(Villager villager) {
        if (Visions.is(villager)) return null;
        for (CharacterModels c : values()) if (GuardianRenderers.named(villager, c.key)) return c;
        return null;
    }

    /** What the villager's model asks for and these do not have: the hat, the nose apart and the folded arms. */
    private static PartDefinition root(MeshDefinition mesh, CubeListBuilder head, PartPose at) {
        PartDefinition root = mesh.getRoot(), h = root.addOrReplaceChild("head", head, at);
        h.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO).addOrReplaceChild("hat_rim", CubeListBuilder.create(), PartPose.ZERO);
        h.addOrReplaceChild("nose", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("arms", CubeListBuilder.create(), PartPose.ZERO);
        return root;
    }

    private static LayerDefinition beerman() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = root(mesh, CubeListBuilder.create()
                .texOffs(56, 18).addBox(-4, -10, -4, 8, 10, 8)
                .texOffs(88, 18).addBox(-2, -3.6f, -7, 4, 4, 3), PartPose.ZERO); // nose
        // Apart: he takes it off to clean a bottle with it.
        root.getChild("head").addOrReplaceChild("scarf", CubeListBuilder.create().texOffs(0, 41).addBox(-5.5f, -1.2f, -5, 11, 3, 10), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(48, 0).addBox(-6, 0, -4, 12, 5, 8) // chest
                .texOffs(0, 18).addBox(-8, 4, -7, 16, 11, 12), PartPose.ZERO); // belly and apron
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 0).addBox(-3, 0, -3, 6, 12, 6), PartPose.offset(-3.6f, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(24, 0).addBox(-3, 0, -3, 6, 12, 6), PartPose.offset(3.6f, 12, 0));
        PartDefinition right = root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(42, 41).addBox(-4, -2, -2.5f, 5, 12, 5), PartPose.offsetAndRotation(-7, 2.5f, 0, -1, 0, 0));
        right.addOrReplaceChild("rag", CubeListBuilder.create().texOffs(10, 43).addBox(-2, 0, -0.5f, 4, 6, 1), PartPose.offsetAndRotation(-1.5f, 8.5f, -2.5f, 0.35f, 0, 0)); // the scarf's own cloth
        right.addOrReplaceChild("prop", CubeListBuilder.create().texOffs(82, 41).addBox(-3, -6, -5, 6, 8, 6), PartPose.offsetAndRotation(-1.5f, 9, -1, 1, 0, 0)); // mug
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(62, 41).addBox(-1, -2, -2.5f, 5, 12, 5), PartPose.offsetAndRotation(7, 2.5f, 0, 0.06f, 0, -0.2f));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static LayerDefinition creepy() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = root(mesh, CubeListBuilder.create(), PartPose.offset(0, 1, -2));
        // The game turns the head to where he looks; the one that hangs is inside.
        root.getChild("head").addOrReplaceChild("hanging", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-4, -10, -4.5f, 8, 10, 8)
                .texOffs(94, 0).addBox(-1, -4.5f, -7.5f, 2, 6, 3), PartPose.rotation(0.3f, 0, 0)); // nose
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(32, 0).addBox(-4.5f, 0, -3, 9, 20, 6), PartPose.ZERO); // coat
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 0).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-2.2f, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 0).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(2.2f, 12, 0));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(104, 0).addBox(-3, -2, -2, 4, 17, 4), PartPose.offsetAndRotation(-5.5f, 2, 0, -0.12f, 0, 0.05f));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(0, 26).addBox(-1, -2, -2, 4, 17, 4), PartPose.offsetAndRotation(5.5f, 2, 0, -0.12f, 0, -0.05f));
        return LayerDefinition.create(mesh, 128, 64);
    }

    /** Low and wide, with one arm far bigger than the other. */
    private static LayerDefinition farrier() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = root(mesh, CubeListBuilder.create()
                .texOffs(46, 0).addBox(-4, -10, -4, 8, 10, 8)
                .texOffs(118, 0).addBox(-1, -3, -6, 2, 4, 2) // nose
                .texOffs(46, 18).addBox(-4, -3, -5.05f, 8, 3, 1), PartPose.offset(0, 5, -3)); // moustache
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-7, -15, -4.5f, 14, 15, 9), PartPose.offsetAndRotation(0, 18, 0, 0.12f, 0, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 24).addBox(-2.5f, 0, -2.5f, 5, 7, 5), PartPose.offset(-3.5f, 17, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(20, 24).addBox(-2.5f, 0, -2.5f, 5, 7, 5), PartPose.offset(3.5f, 17, 0));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(78, 0).addBox(-6, -2, -3, 6, 14, 6), PartPose.offsetAndRotation(-7, 5, 0, -0.1f, 0, 0.1f))
                .addOrReplaceChild("prop", CubeListBuilder.create()
                        .texOffs(40, 24).addBox(-4, 8.5f, -14, 2, 2, 12)
                        .texOffs(68, 24).addBox(-5.5f, 5.5f, -18, 5, 8, 5), PartPose.ZERO); // hammer
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(102, 0).addBox(0, -2, -2, 4, 12, 4), PartPose.offsetAndRotation(7, 5, 0, -0.1f, 0, -0.12f));
        return LayerDefinition.create(mesh, 128, 64);
    }

    private static LayerDefinition gibberish() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = root(mesh, CubeListBuilder.create()
                .texOffs(0, 17).addBox(-4, -10, -4, 8, 10, 8)
                .texOffs(32, 17).addBox(-1, -4.5f, -7, 2, 5, 3) // nose
                .texOffs(42, 17).addBox(-7, -10, -7, 14, 1, 14) // brim
                .texOffs(0, 35).addBox(-4, -15.5f, -4, 8, 6, 8), PartPose.offset(0, 1.5f, -6)); // crown
        root.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(32, 0).addBox(-5, 0, -4, 10, 8, 8), PartPose.offset(0, 9, 1));
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(68, 0).addBox(-4.5f, -11, -3, 9, 11, 6)
                .texOffs(98, 0).addBox(-3.5f, -11.5f, 3, 7, 8, 5), PartPose.offsetAndRotation(0, 10, 1.5f, 0.5f, 0, 0)); // hump
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 0).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-2.3f, 12, 1));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 0).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(2.3f, 12, 1));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(32, 35).addBox(-3, -2, -2, 4, 14, 4), PartPose.offsetAndRotation(-5.5f, 3.5f, -3, -0.75f, 0, 0))
                .addOrReplaceChild("prop", CubeListBuilder.create().texOffs(64, 35).addBox(-8, -22.5f, -1, 9, 36, 1), PartPose.offsetAndRotation(-1, 10.5f, -1, 0.75f, 0, 0)); // crook and bell
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(48, 35).addBox(-1, -2, -2, 4, 14, 4), PartPose.offsetAndRotation(5.5f, 3.5f, -3, 0.05f, 0, -0.1f));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
