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

    static final ModelResourceLocation BROOM = prop("broom"), HAMMER = prop("hammer"), SACK = prop("sack"), LUTE = prop("lute");

    private static ModelResourceLocation prop(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "prop/" + name));
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(BROOM);
        event.register(HAMMER);
        event.register(SACK);
        event.register(LUTE);
    }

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
