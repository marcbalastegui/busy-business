package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.ThievesPayload;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The thieves' hood (DESIGN.md 6, "Delitos"): on the night after they stole, a villager goes about with a hood and a
 * scarf, and their eyes shine in the dark, so that something is seen to be wrong without the magnifier. Who, the
 * server says. Drawn by the designer (15 Dec).
 */
public final class ThiefLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    private static final ResourceLocation HOOD =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/villager/thief_overlay.png");
    private static final ResourceLocation EYES =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/villager/thief_eyes.png");
    private static final Map<Long, Set<Integer>> THIEVES = new HashMap<>();

    public ThiefLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent) {
        super(parent);
    }

    public static void show(ThievesPayload p) {
        if (p.ids().isEmpty()) THIEVES.remove(p.bell());
        else THIEVES.put(p.bell(), new HashSet<>(p.ids()));
    }

    static boolean isThief(int entityId) {
        for (Set<Integer> ids : THIEVES.values()) {
            if (ids.contains(entityId)) return true;
        }
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (villager.isInvisible() || villager.isBaby() || !isThief(villager.getId()) || CharacterModels.of(villager) != null) return;
        renderColoredCutoutModel(getParentModel(), Tailor.of(HOOD, Bodies.of(villager)), pose, buffers, light, villager, -1);
        getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(Tailor.of(EYES, Bodies.of(villager)))), 0xF000F0,
                OverlayTexture.NO_OVERLAY);
    }
}
