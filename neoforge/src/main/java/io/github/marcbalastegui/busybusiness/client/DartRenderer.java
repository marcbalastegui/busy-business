package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.world.DartEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** The tavern's darts: Minecraft's arrow with their own drawings, green the player's and red the beerman's. */
public final class DartRenderer extends ArrowRenderer<DartEntity> {
    private static final ResourceLocation GREEN = texture("dart"), RED = texture("dart_red");

    public DartRenderer(EntityRendererProvider.Context context) { super(context); }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/" + name + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(DartEntity dart) { return dart.isBeermans() ? RED : GREEN; }

    /** The beerman's, held in the middle, its point to -z. */
    static void inHand(PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.mulPose(Axis.XP.rotationDegrees(45));
        pose.scale(0.05625f, 0.05625f, 0.05625f);
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutout(RED));
        for (int side = 0; side < 4; side++) {
            pose.mulPose(Axis.XP.rotationDegrees(90));
            corner(pose, to, light, -8, -2, 0, 0);
            corner(pose, to, light, 8, -2, 0.5f, 0);
            corner(pose, to, light, 8, 2, 0.5f, 0.15625f);
            corner(pose, to, light, -8, 2, 0, 0.15625f);
        }
        pose.popPose();
    }

    private static void corner(PoseStack pose, VertexConsumer to, int light, float x, float y, float u, float v) {
        to.addVertex(pose.last(), x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose.last(), 0, 0, 1);
    }
}
