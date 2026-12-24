package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a villager holds: as in Minecraft with the arms folded, and in the right hand during a gesture. The broom, the
 * hammer, the lute and the sack are not real items, only drawn, put together from blocks until they have art of their own.
 */
public final class GestureItemLayer extends CrossedArmsItemLayer<Villager, VillagerModel<Villager>> {
    private static final ItemStack WOOD = new ItemStack(Items.SPRUCE_PLANKS), IRON = new ItemStack(Items.IRON_BLOCK),
            STRAW = new ItemStack(Items.HAY_BLOCK), DARK = new ItemStack(Items.DARK_OAK_PLANKS), CLOTH = new ItemStack(Items.PACKED_MUD);

    private final ItemInHandRenderer items;

    public GestureItemLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent, ItemInHandRenderer items) {
        super(parent, items);
        this.items = items;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        Gesture gesture = GestureModel.of(villager);
        if (gesture == null || !(getParentModel() instanceof GestureModel model)) {
            super.render(pose, buffers, light, villager, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
            return;
        }
        if (villager.isInvisible()) return;
        pose.pushPose();
        if (gesture == Gesture.CARRY) {
            // Up on the right shoulder, the hand in front holding its knot.
            piece(villager, CLOTH, pose, buffers, light, -0.47f, -0.17f, 0.12f, 0.4f, 0.4f, 0.62f);
            piece(villager, CLOTH, pose, buffers, light, -0.47f, -0.17f, -0.25f, 0.17f, 0.17f, 0.14f);
            pose.popPose();
            return;
        }
        if (gesture == Gesture.LUTE) {
            // Across the chest: the round body under the right hand, the neck out to the left one.
            pose.translate(0, 0.45f, -0.42f);
            pose.mulPose(Axis.ZP.rotationDegrees(-18));
            piece(villager, WOOD, pose, buffers, light, -0.12f, 0, 0, 0.36f, 0.3f, 0.13f);
            piece(villager, WOOD, pose, buffers, light, -0.12f, 0, 0, 0.26f, 0.4f, 0.12f);
            piece(villager, DARK, pose, buffers, light, -0.08f, 0, -0.065f, 0.1f, 0.1f, 0.02f);
            piece(villager, DARK, pose, buffers, light, 0.27f, 0, -0.01f, 0.46f, 0.06f, 0.05f);
            piece(villager, WOOD, pose, buffers, light, 0.52f, 0, 0.02f, 0.09f, 0.1f, 0.06f);
            pose.popPose();
            return;
        }
        model.rightArm.translateAndRotate(pose);
        switch (gesture) {
            case HAMMER -> {
                piece(villager, WOOD, pose, buffers, light, -0.0625f, 0.53f, -0.25f, 0.07f, 0.07f, 0.65f);
                piece(villager, IRON, pose, buffers, light, -0.0625f, 0.53f, -0.55f, 0.17f, 0.36f, 0.17f);
            }
            case HOLD -> {
                // Between both hands, upright.
                pose.popPose();
                pose.pushPose();
                pose.translate(0, 0.42f, -0.62f);
                pose.mulPose(Axis.XP.rotationDegrees(180));
                pose.scale(1.1f, 1.1f, 1.1f);
                items.renderItem(villager, GestureModel.item(villager), ItemDisplayContext.GROUND, false, pose, buffers, light);
            }
            case SWEEP -> {
                pose.translate(-0.0625f, 0.55f, 0);
                pose.mulPose(Axis.XP.rotation(0.65f)); // upright, whatever the arm does
                piece(villager, WOOD, pose, buffers, light, 0, 0.2f, 0, 0.07f, 1.2f, 0.07f);
                piece(villager, STRAW, pose, buffers, light, 0, 0.85f, 0, 0.36f, 0.26f, 0.14f);
            }
            default -> {
                ItemStack held = gesture == Gesture.DRINK || gesture == Gesture.TOAST ? new ItemStack(ModContent.BEER.get())
                        : GestureModel.item(villager).isEmpty() ? villager.getMainHandItem() : GestureModel.item(villager);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate(0.0625f, 0.125f, -0.625f);
                items.renderItem(villager, held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
            }
        }
        pose.popPose();
    }

    /** A block squeezed into this size, its middle here. */
    private void piece(Villager villager, ItemStack block, PoseStack pose, MultiBufferSource buffers, int light,
                       float x, float y, float z, float width, float height, float depth) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(width, height, depth);
        items.renderItem(villager, block, ItemDisplayContext.NONE, false, pose, buffers, light);
        pose.popPose();
    }
}
