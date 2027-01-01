package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.EldersPayload;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Grey hair on the elders (DESIGN.md 6): in their last days a villager's eyebrows, temples and nape go grey, over the
 * skin and the clothes of any trade; the hats of the trades stay on top. Who is an elder, the server says.
 */
public final class ElderLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/villager/elder_overlay.png");
    /** The elders of each village the server told about, by bell. */
    private static final Map<Long, Set<Integer>> ELDERS = new HashMap<>(), TEENS = new HashMap<>(), EVERYBODY = new HashMap<>();
    private static final Map<Long, String> CULTURES = new HashMap<>();

    public ElderLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent) {
        super(parent);
    }

    public static void show(EldersPayload p) {
        if (p.ids().isEmpty()) ELDERS.remove(p.bell());
        else ELDERS.put(p.bell(), new HashSet<>(p.ids()));
        if (p.teens().isEmpty()) TEENS.remove(p.bell());
        else TEENS.put(p.bell(), new HashSet<>(p.teens()));
        EVERYBODY.put(p.bell(), new HashSet<>(p.all()));
        CULTURES.put(p.bell(), p.culture());
    }

    /** Another world has other ids. */
    public static void forget() {
        for (Map<Long, ?> m : java.util.List.of(ELDERS, TEENS, EVERYBODY, CULTURES)) m.clear();
    }

    /** The kind of village they are of, or "" if the server has not said. */
    static String culture(int entityId) {
        for (var e : EVERYBODY.entrySet()) if (e.getValue().contains(entityId)) return CULTURES.getOrDefault(e.getKey(), "");
        return "";
    }

    static boolean isTeen(int entityId) { return TEENS.values().stream().anyMatch(ids -> ids.contains(entityId)); }

    static boolean isElder(int entityId) {
        for (Set<Integer> ids : ELDERS.values()) {
            if (ids.contains(entityId)) return true;
        }
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager villager, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (villager.isInvisible() || villager.isBaby() || !isElder(villager.getId()) || CharacterModels.of(villager) != null) return;
        renderColoredCutoutModel(getParentModel(), Tailor.of(TEXTURE, Bodies.of(villager)), pose, buffers, light, villager, -1);
    }
}
