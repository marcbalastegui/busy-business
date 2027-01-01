package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.resources.metadata.animation.VillagerMetaDataSection.Hat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;

/**
 * The villagers' clothes, of their biome and of their trade, cut to the body of each ({@link Tailor}). What goes over what
 * is as in Minecraft. The good pillager is a whole drawing of his own and wears none.
 */
final class ClothesLayer extends VillagerProfessionLayer<Villager, VillagerModel<Villager>> {
    private static final String[] BADGES = {"stone", "iron", "gold", "emerald", "diamond"};
    private final Object2ObjectMap<VillagerType, Hat> typeHats = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectMap<VillagerProfession, Hat> tradeHats = new Object2ObjectOpenHashMap<>();

    /** The trades with a hat of their own, as they are drawn. */
    private static final java.util.Map<VillagerProfession, Boolean> HATS = new java.util.HashMap<>();

    static boolean hasTradeHat(Villager villager) { return HATS.getOrDefault(villager.getVillagerData().getProfession(), false); }

    ClothesLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent, ResourceManager resources) {
        super(parent, resources, "villager");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        boolean pillager = GuardianRenderers.dressesAsThere(villager);
        if (GuardianRenderers.own(villager) != null && !pillager) return;
        Bodies b = Bodies.of(villager);
        Outfits.Outfit outfit = Outfits.of(villager);
        if (b == Bodies.USUAL && outfit == null && !pillager) {
            super.render(pose, buffers, light, villager, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
            return;
        }
        if (villager.isInvisible()) return;
        VillagerData data = villager.getVillagerData();
        // These two are nitwits only so as not to take a trade: no green coat over their own.
        boolean plain = pillager || outfit == Outfits.Outfit.AUCTIONEER || outfit == Outfits.Outfit.SCAMMER;
        VillagerProfession trade = plain ? VillagerProfession.NONE : data.getProfession();
        Hat ofType = getHatData(typeHats, "type", BuiltInRegistries.VILLAGER_TYPE, data.getType());
        Hat ofTrade = getHatData(tradeHats, "profession", BuiltInRegistries.VILLAGER_PROFESSION, trade);
        HATS.put(trade, ofTrade != Hat.NONE);
        VillagerModel<Villager> model = getParentModel();
        model.hatVisible(ofTrade == Hat.NONE || ofTrade == Hat.PARTIAL && ofType != Hat.FULL && outfit == null);
        if (outfit != null) renderColoredCutoutModel(model, Tailor.of(outfit.drawing, b), pose, buffers, light, villager, -1);
        else draw(model, "type", BuiltInRegistries.VILLAGER_TYPE.getKey(data.getType()), b, pose, buffers, light, villager);
        model.hatVisible(true);
        if (trade == VillagerProfession.NONE || pillager) return;
        draw(model, "profession", BuiltInRegistries.VILLAGER_PROFESSION.getKey(trade), b, pose, buffers, light, villager);
        if (trade == VillagerProfession.NITWIT) return;
        draw(model, "profession_level", ResourceLocation.withDefaultNamespace(BADGES[Math.max(1, Math.min(BADGES.length, data.getLevel())) - 1]),
                b, pose, buffers, light, villager);
    }

    private static void draw(VillagerModel<Villager> model, String folder, ResourceLocation name, Bodies b, PoseStack pose, MultiBufferSource buffers,
                             int light, Villager villager) {
        ResourceLocation drawing = name.withPath(p -> "textures/entity/villager/" + folder + "/" + p + ".png");
        renderColoredCutoutModel(model, Tailor.of(drawing, b), pose, buffers, light, villager, -1);
    }
}
