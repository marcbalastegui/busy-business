package io.github.marcbalastegui.busybusiness.world;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.town.Tradition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The traditions there are in this world (DESIGN.md 6, paso 8, point 8), from the datapacks: one file each in
 * {@code data/<pack>/tradition/<name>.json}. What a file leaves out is as in any village.
 */
public final class Traditions extends SimpleJsonResourceReloadListener {
    private static volatile List<Tradition> all = Tradition.defaults();

    /** For the game tests: the older ones count on villages without a character of their own. */
    public static boolean automatic = true;

    private Traditions() { super(new Gson(), "tradition"); }

    public static List<Tradition> all() { return all; }

    public static void onReload(AddReloadListenerEvent event) { event.addListener(new Traditions()); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<Tradition> out = new ArrayList<>();
        files.forEach((id, json) -> {
            try {
                out.add(read(id.getPath(), GsonHelper.convertToJsonObject(json, "tradition")));
            } catch (RuntimeException e) {
                BusyBusiness.LOGGER.error("The tradition {} cannot be read: {}", id, e.getMessage());
            }
        });
        all = List.copyOf(out);
    }

    private static Tradition read(String id, JsonObject j) {
        return new Tradition(id, GsonHelper.getAsString(j, "opposite", null), figure(j, "work"), figure(j, "treats"),
                figure(j, "feast"), figure(j, "welcome"), figure(j, "thieves"), GsonHelper.getAsInt(j, "early", 0),
                GsonHelper.getAsBoolean(j, "temple", false));
    }

    private static double figure(JsonObject j, String name) { return Math.max(0, GsonHelper.getAsDouble(j, name, 1)); }

    /** The village has its two traditions, as the datapacks say they are now. */
    static void give(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!automatic) return;
        v.life.setTraditions(all, level.getSeed() ^ v.bell.asLong());
    }

    /** "early_rising" as words; a tradition of another datapack without a translation shows its name. */
    public static Component name(Tradition t) {
        return Component.translatableWithFallback("busybusiness.tradition." + t.id(), t.id().replace('_', ' '));
    }

    /** "Its traditions: early rising and devout.", or null without any. */
    public static Component line(ShopWorld.VillageEntry v) {
        List<Tradition> mine = v.life == null ? List.of() : v.life.traditions();
        if (mine.isEmpty()) return null;
        Component names = name(mine.get(0));
        for (int i = 1; i < mine.size(); i++) {
            names = Component.translatable("busybusiness.law.and", names, name(mine.get(i)));
        }
        return Component.translatable("busybusiness.tradition.line", names);
    }
}
