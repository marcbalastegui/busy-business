package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The colour of the villagers' skin (Marc, 26 Dec): there are all of them everywhere, more of some or of others by the
 * biome their village is of. Each has always the same, from who they are, so nothing is saved nor sent. They are made
 * from whatever villager texture the player has; the clothes are drawn over it and do not change. The figures are a proposal.
 */
public final class SkinTones {
    private SkinTones() {}

    /** How much red, green and blue is left of the game's own skin: fair, the game's, tanned, brown and dark. */
    private static final float[][] TONES = {{1.13f, 1.22f, 1.26f}, {1, 1, 1}, {0.79f, 0.74f, 0.68f}, {0.59f, 0.53f, 0.49f}, {0.41f, 0.37f, 0.37f}};
    private static final int AS_THEY_COME = 1, BROWN_EYES_FROM = 2;

    /** Of each hundred, how many of each tone. */
    private static final Map<VillagerType, int[]> SHARES = Map.of(
            VillagerType.PLAINS, new int[]{35, 35, 15, 9, 6},
            VillagerType.DESERT, new int[]{4, 14, 52, 25, 5},
            VillagerType.SAVANNA, new int[]{3, 10, 22, 35, 30},
            VillagerType.JUNGLE, new int[]{5, 20, 45, 22, 8},
            VillagerType.SWAMP, new int[]{20, 35, 25, 12, 8},
            VillagerType.SNOW, new int[]{58, 30, 6, 4, 2},
            VillagerType.TAIGA, new int[]{14, 24, 10, 22, 30});

    private static final Map<Integer, ResourceLocation> MADE = new HashMap<>();

    /** The resource packs have changed: they are made again. */
    static void reload() { MADE.clear(); }

    /** The villager's skin, or null if it is as the game draws it. */
    static ResourceLocation of(Villager villager) {
        int tone = tone(villager.getUUID(), villager.getVillagerData().getType());
        return tone == AS_THEY_COME ? null : MADE.computeIfAbsent(tone, SkinTones::make);
    }

    /** Which of the tones is theirs. */
    static int tone(UUID who, VillagerType type) {
        int[] shares = SHARES.getOrDefault(type, SHARES.get(VillagerType.PLAINS));
        long mixed = (who.getMostSignificantBits() ^ who.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        int n = (int) Long.remainderUnsigned(mixed >>> 20, 100);
        for (int i = 0; i < shares.length; i++) if ((n -= shares[i]) < 0) return i;
        return AS_THEY_COME;
    }

    private static ResourceLocation make(int tone) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation plain = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
        try (var in = mc.getResourceManager().open(plain)) {
            NativeImage image = NativeImage.read(in);
            float[] t = TONES[tone];
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int c = image.getPixelRGBA(x, y); // alpha, blue, green, red
                    int r = c & 255, g = c >> 8 & 255, b = c >> 16 & 255;
                    if (r > 100 && r > g && g >= b && r - b > 40) { // skin, not cloth nor hair
                        r = Math.min(255, (int) (r * t[0]));
                        g = Math.min(255, (int) (g * t[1]));
                        b = Math.min(255, (int) (b * t[2]));
                    } else if (tone >= BROWN_EYES_FROM && g > 100 && g > 2 * r && g > 2 * b) {
                        r = 84;
                        g = 52;
                        b = 24;
                    } else continue;
                    image.setPixelRGBA(x, y, c & 0xFF000000 | b << 16 | g << 8 | r);
                }
            }
            return mc.getTextureManager().register(BusyBusiness.MOD_ID + "_skin_" + tone, new DynamicTexture(image));
        } catch (java.io.IOException e) {
            return plain;
        }
    }
}
