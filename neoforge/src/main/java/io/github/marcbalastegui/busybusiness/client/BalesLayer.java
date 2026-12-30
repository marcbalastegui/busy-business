package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.world.Caravans;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The bales on a camel of the caravan, two at each side: as many as it "holds" ({@link Caravans#BALE}). */
public final class BalesLayer extends RenderLayer<Camel, CamelModel<Camel>> {
    /** In pixels: how big they are, and where along the body the front one and the back one hang. */
    private static final float SIZE = 9, FRONT = -19, BACK = -7, TOP = -10;
    private static final Block[] CLOTH = {Blocks.BROWN_WOOL, Blocks.ORANGE_WOOL, Blocks.ORANGE_WOOL, Blocks.BROWN_WOOL};

    public BalesLayer(RenderLayerParent<Camel, CamelModel<Camel>> parent) { super(parent); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Camel camel, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack held = camel.getMainHandItem();
        if (!held.is(Caravans.BALE) || camel.isInvisible() || camel.isBaby()) return;
        pose.pushPose();
        getParentModel().root().getChild("body").translateAndRotate(pose);
        for (int i = 0; i < Math.min(4, held.getCount()); i++) {
            pose.pushPose();
            // Left and right by turns, so that it never looks as if it would tip over.
            float x = i % 2 == 0 ? 7 : -7 - SIZE + 2, z = i < 2 ? FRONT : BACK;
            pose.translate(x / 16, TOP / 16, z / 16);
            pose.scale((SIZE - 2) / 16, SIZE / 16, SIZE / 16);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(CLOTH[i].defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY,
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
            pose.popPose();
        }
        pose.popPose();
    }
}
