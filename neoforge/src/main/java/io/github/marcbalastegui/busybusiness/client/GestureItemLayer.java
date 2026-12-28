package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.world.item.Items;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import io.github.marcbalastegui.busybusiness.world.TavernGames;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * What a villager holds: as in Minecraft with the arms folded, and in the right hand during a gesture. The broom, the
 * hammer, the lute and the sack are not real items, only drawn ({@link Props}); so is the beerman's dart until he throws it.
 */
public final class GestureItemLayer extends CrossedArmsItemLayer<Villager, VillagerModel<Villager>> {
    private final ItemInHandRenderer items;

    public GestureItemLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent, ItemInHandRenderer items) {
        super(parent, items);
        this.items = items;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        Gesture gesture = GestureModel.of(villager);
        // His horn, his lantern and his shovel are drawn in his hand (Outfits).
        if (gesture == null && io.github.marcbalastegui.busybusiness.world.Windkeepers.isNamed(villager)) return;
        if (gesture == null && villager.getMainHandItem().is(ModContent.UMBRELLA.get()) && !villager.isInvisible()) {
            // Up over the head, its handle in the folded arms.
            pose.pushPose();
            pose.translate(0, -0.05f, -0.28f);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            items.renderItem(villager, villager.getMainHandItem(), ItemDisplayContext.NONE, false, pose, buffers, light);
            pose.popPose();
            return;
        }
        boolean loose = getParentModel() instanceof GestureModel g && g.loose;
        if (gesture == null && !loose || !(getParentModel() instanceof GestureModel model)) {
            super.render(pose, buffers, light, villager, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
            return;
        }
        if (villager.isInvisible()) return;
        pose.pushPose();
        if (gesture == Gesture.CARRY) {
            // Up on the right shoulder, the hand in front holding its knot.
            pose.translate(-0.47f - (Bodies.of(villager).shoulder() - 5) / 16, -0.17f, 0.12f);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            Props.draw(Props.SACK, pose, buffers, light);
            pose.popPose();
            return;
        }
        if (gesture == Gesture.LUTE) {
            // Across the chest: the round body under the right hand, the neck out to the left one.
            pose.translate(0, 0.56f, -0.54f);
            pose.mulPose(Axis.ZP.rotationDegrees(-18));
            pose.translate(0.06f, 0, 0);
            Props.draw(Props.LUTE, pose, buffers, light);
            pose.popPose();
            return;
        }
        model.rightArm.translateAndRotate(pose);
        switch (gesture) {
            case null -> {
                // The beerman at the board, his next dart ready; or whoever's arms are never folded.
                if (villager.getMainHandItem().is(Items.ARROW) && CharacterModels.of(villager) == CharacterModels.BEERMAN) {
                    pose.translate(-0.0625f, 0.6f, 0);
                    pose.mulPose(Axis.XP.rotation(-model.rightArm.xRot));
                    DartRenderer.inHand(pose, buffers, light);
                } else inHand(villager, villager.getMainHandItem(), pose, buffers, light);
            }
            case HAMMER -> {
                // By the grip, the flat face to where the arm goes.
                pose.translate(-0.0625f, 0.53f, -0.25f);
                Props.draw(Props.HAMMER, pose, buffers, light);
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
                pose.translate(0, 0.355f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                Props.draw(Props.BROOM, pose, buffers, light);
            }
            case THROW -> {
                if (GestureModel.since(villager) < TavernGames.RELEASE) {
                    pose.translate(-0.0625f, 0.6f, 0);
                    pose.mulPose(Axis.XP.rotation(-model.rightArm.xRot)); // level, whatever the arm does
                    DartRenderer.inHand(pose, buffers, light);
                }
            }
            default -> {
                ItemStack held = gesture == Gesture.DRINK || gesture == Gesture.TOAST ? new ItemStack(ModContent.BEER.get())
                        : GestureModel.item(villager).isEmpty() ? villager.getMainHandItem() : GestureModel.item(villager);
                inHand(villager, held, pose, buffers, light);
            }
        }
        pose.popPose();
    }

    private void inHand(Villager villager, ItemStack held, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(0.0625f, 0.125f, -0.625f);
        items.renderItem(villager, held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
    }

}
