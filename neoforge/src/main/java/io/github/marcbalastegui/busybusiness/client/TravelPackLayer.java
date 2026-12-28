package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;

/**
 * The travel pack on the back of who leaves in the exodus column (DESIGN.md 6, "Entre aldeas"): worn while they hold
 * the bundle on a stick or the chest the column gives them, so the client needs nothing else from the server. One
 * pack for each kind of village; swamp and jungle wear the plains one.
 */
public final class TravelPackLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    private static final ResourceLocation PLAINS = texture("travel_pack");
    private static final ResourceLocation SAVANNA = texture("travel_pack_savanna");
    private static final ResourceLocation TAIGA = texture("travel_pack_taiga");
    private static final ResourceLocation DESERT = texture("travel_pack_desert");

    public TravelPackLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent) {
        super(parent);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/villager/" + name + ".png");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (villager.isInvisible() || villager.isBaby() || CharacterModels.of(villager) != null) return;
        if (GuardianRenderers.named(villager, "busybusiness.nomad.name")) return; // he has his own (BackpackLayer)
        var hand = villager.getMainHandItem();
        // A villager never holds a chest otherwise.
        if (!villager.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModContent.TRAVEL_BUNDLE.get())
                && !hand.is(ModContent.TRAVEL_BUNDLE.get()) && !hand.is(net.minecraft.world.item.Items.CHEST)) return;
        VillagerType type = villager.getVillagerData().getType();
        ResourceLocation tex = type == VillagerType.SAVANNA ? SAVANNA
                : type == VillagerType.TAIGA || type == VillagerType.SNOW ? TAIGA
                : type == VillagerType.DESERT ? DESERT : PLAINS;
        renderColoredCutoutModel(getParentModel(), Tailor.of(tex, Bodies.of(villager)), pose, buffers, light, villager, -1);
    }
}
