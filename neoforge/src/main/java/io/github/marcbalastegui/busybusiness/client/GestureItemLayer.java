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
            Bodies b = Bodies.of(villager);
            pose.pushPose();
            pose.translate(0, 0, -b.forth() / 16); // where the folded arms are
            super.render(pose, buffers, light, villager, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
            pose.popPose();
            return;
        }
        if (villager.isInvisible()) return;
        if (FishingView.draw(villager, model, pose, buffers, light, partialTick)) return;
        pose.pushPose();
        if (GestureModel.ownHammer(villager)) {
            // The tongs, in his left hand whatever it does, by where it holds them; the iron at their end lies under the hammer.
            boolean iron = GestureModel.item(villager).is(Items.IRON_INGOT) && (gesture != Gesture.PEEL || GestureModel.isOut(GestureModel.since(villager) + partialTick));
            var arm = model.leftArm;
            arm.translateAndRotate(pose);
            pose.translate(2 / 16f, 9 / 16f, 0);
            pose.mulPose(new org.joml.Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).conjugate());
            pose.mulPose(Axis.YP.rotation(model.tongsYaw));
            pose.mulPose(Axis.XP.rotation(model.tongsPitch));
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.translate(0, 0, -model.tongsOut / 16);
            tongs(pose, buffers, light, iron);
            pose.popPose();
            return;
        }
        if (gesture == Gesture.CARRY) {
            // Up on the right shoulder, the hand in front holding its knot.
            pose.translate(-0.47f - (Bodies.of(villager).shoulder() - 5) / 16, -0.17f, 0.12f);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            var sack = GestureModel.sack(villager);
            if (sack == io.github.marcbalastegui.busybusiness.world.Sack.LARGE) pose.translate(1 / 16f, 0, 0); // out from the head
            Props.draw(Props.sack(sack), pose, buffers, light);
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
        if (gesture == Gesture.WIPE) {
            if (GestureModel.wiping(villager, partialTick)) {
                model.leftArm.translateAndRotate(pose);
                pose.translate(0.07f, 0.62f, -0.12f);
                pose.mulPose(Axis.XP.rotation(-model.leftArm.xRot)); // upright, whatever the arm does
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                Props.draw(Props.bottle(), pose, buffers, light);
            }
            pose.popPose();
            return;
        }
        boolean hot = GestureModel.item(villager).is(Items.IRON_INGOT);
        if (gesture == Gesture.PEEL) {
            // In both hands, before the belly, and in and out with them.
            float t = GestureModel.since(villager) + partialTick, push = GestureModel.push(t);
            boolean out = GestureModel.isOut(t);
            inBothHands(pose, villager, push, hot ? 6 : 8);
            if (hot) {
                tongs(pose, buffers, light, out);
            } else {
                Props.draw(Props.peel(), pose, buffers, light);
                pose.translate(0, 0.06f, -0.5f);
                if (GestureModel.item(villager).is(Items.BREAD)) {
                    if (out) {
                        pose.mulPose(Axis.XP.rotationDegrees(90));
                        pose.scale(1.2f, 1.2f, 1.2f);
                        pose.translate(0, -0.12f, 0);
                        items.renderItem(villager, GestureModel.item(villager), ItemDisplayContext.GROUND, false, pose, buffers, light);
                    }
                } else if (!out) Props.draw(Props.DOUGH, pose, buffers, light);
            }
            pose.popPose();
            return;
        }
        if (hot && gesture == Gesture.HOLD) {
            inBothHands(pose, villager, 0, 6);
            tongs(pose, buffers, light, true);
            pose.popPose();
            return;
        }
        if (hot && gesture == Gesture.HAMMER) {
            // The other hand keeps the iron on the anvil.
            pose.pushPose();
            pose.translate(3.4f / 16, GestureModel.TOOL_Y / 16, -(Bodies.of(villager).front() + 7) / 16);
            pose.mulPose(Axis.YP.rotationDegrees(14));
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            tongs(pose, buffers, light, true);
            pose.popPose();
        }
        if (gesture == null && CharacterModels.of(villager) == CharacterModels.CREEPY) {
            // An axe in each hand, at the end of arms longer than anybody's.
            for (boolean left : new boolean[] {false, true}) {
                ItemStack held = left ? villager.getOffhandItem() : villager.getMainHandItem();
                if (held.isEmpty()) continue;
                pose.pushPose();
                (left ? model.leftArm : model.rightArm).translateAndRotate(pose);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate(left ? -0.0625f : 0.0625f, 0.125f, -0.9f);
                items.renderItem(villager, held, left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose, buffers, light);
                pose.popPose();
            }
            pose.popPose();
            return;
        }
        model.rightArm.translateAndRotate(pose);
        if (GestureModel.armed(villager) && (gesture == null || gesture == Gesture.SMASH)) {
            // By the neck, the rest of it out before the fist.
            pose.translate(-0.09f, 0.58f, -0.26f);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            Props.draw(Props.bottle(), pose, buffers, light);
            pose.popPose();
            return;
        }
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
                if (GestureModel.item(villager).is(Items.IRON_PICKAXE)) {
                    inHand(villager, GestureModel.item(villager), pose, buffers, light);
                    break;
                }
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
                if (Outfits.keepsTool(villager)) break; // it has its own drawing
                ItemStack held = gesture == Gesture.DRINK || gesture == Gesture.TOAST ? new ItemStack(ModContent.BEER.get())
                        : GestureModel.item(villager).isEmpty() ? villager.getMainHandItem() : GestureModel.item(villager);
                inHand(villager, held, pose, buffers, light);
            }
        }
        pose.popPose();
    }

    /** @param back how far behind its middle the near end of it is, in pixels */
    private static void inBothHands(PoseStack pose, Villager villager, float push, float back) {
        pose.translate(0, GestureModel.TOOL_Y / 16, GestureModel.toolEnd(Bodies.of(villager), push) / 16);
        pose.mulPose(Axis.XP.rotation(GestureModel.TOOL_DOWN));
        pose.translate(0, 0, -back / 16);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
    }

    /** With the iron in them or without; it shines by itself. */
    private static void tongs(PoseStack pose, MultiBufferSource buffers, int light, boolean iron) {
        Props.draw(Props.tongs(), pose, buffers, light);
        if (iron) Props.draw(Props.HOT_IRON, pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
    }

    private void inHand(Villager villager, ItemStack held, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(0.0625f, 0.125f, -0.625f);
        items.renderItem(villager, held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
    }

}
