package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * The things villagers work with (DESIGN.md 6, "VIDA"): drawn in {@code models/prop}, and not items. Their textures are
 * added to the blocks' atlas in {@code assets/minecraft/atlases/blocks.json}.
 */
final class Props {
    private Props() {}

    static final ModelResourceLocation BROOM = prop("broom"), HAMMER = prop("hammer"), SACK = prop("sack"), SACK_SMALL = prop("sack_small"), SACK_LARGE = prop("sack_large"),
            BALE_BROWN = prop("bale_brown"), BALE_ORANGE = prop("bale_orange"), LUTE = prop("lute"),
            BOTTLE = prop("bottle"), BOTTLE_PLAIN = prop("bottle_plain"), DOUGH = prop("dough"), HOT_IRON = prop("hot_iron");
    private static final ModelResourceLocation PEEL = prop("peel"), PEEL_PLAIN = prop("peel_plain"), TONGS = prop("tongs"), TONGS_PLAIN = prop("tongs_plain");
    /** Those whose own drawing is there: until it is, they are of one of Minecraft's. */
    private static final java.util.Set<ModelResourceLocation> DRAWN = new java.util.HashSet<>();

    private static ModelResourceLocation prop(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "prop/" + name));
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(BROOM);
        event.register(HAMMER);
        event.register(SACK);
        event.register(SACK_SMALL);
        event.register(SACK_LARGE);
        event.register(BALE_BROWN);
        event.register(BALE_ORANGE);
        event.register(LUTE);
        event.register(DOUGH);
        event.register(HOT_IRON);
        event.register(BOTTLE_PLAIN);
        event.register(PEEL_PLAIN);
        event.register(TONGS_PLAIN);
        DRAWN.clear();
        for (ModelResourceLocation p : new ModelResourceLocation[] {BOTTLE, PEEL, TONGS}) {
            if (Minecraft.getInstance().getResourceManager().getResource(p.id().withPath(path -> "textures/" + path + ".png")).isEmpty()) continue;
            event.register(p);
            DRAWN.add(p);
        }
    }

    static ModelResourceLocation sack(io.github.marcbalastegui.busybusiness.world.Sack s) {
        return switch (s) {
            case SMALL -> SACK_SMALL;
            case USUAL -> SACK;
            case LARGE -> SACK_LARGE;
        };
    }

    static ModelResourceLocation bottle() { return DRAWN.contains(BOTTLE) ? BOTTLE : BOTTLE_PLAIN; }

    static ModelResourceLocation peel() { return DRAWN.contains(PEEL) ? PEEL : PEEL_PLAIN; }

    static ModelResourceLocation tongs() { return DRAWN.contains(TONGS) ? TONGS : TONGS_PLAIN; }

    /** With its middle (8, 8, 8) where the pose is, and one of its pixels a sixteenth of a block. */
    static void draw(ModelResourceLocation prop, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(-0.5f, -0.5f, -0.5f);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(prop), ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, pose, buffers.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();
    }
}
