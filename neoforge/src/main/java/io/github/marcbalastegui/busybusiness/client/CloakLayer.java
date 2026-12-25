package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * The thief's cloak on who wears it (DESIGN.md 6, paso 8). It goes on the chest, but its hood covers the head too, and
 * Minecraft's own armour does not draw that: hence a layer. With something on the head, the hood is down.
 */
public final class CloakLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/thief_cloak_worn.png");

    private final HumanoidModel<AbstractClientPlayer> cloak;

    /** @param armour the shape of Minecraft's outer armour, that the drawing follows */
    public CloakLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ModelPart armour) {
        super(parent);
        cloak = new HumanoidModel<>(armour);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible() || !player.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.THIEF_CLOAK.get())) return;
        getParentModel().copyPropertiesTo(cloak);
        cloak.setAllVisible(false);
        cloak.body.visible = cloak.rightArm.visible = cloak.leftArm.visible = true;
        cloak.head.visible = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        cloak.renderToBuffer(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
    }
}
