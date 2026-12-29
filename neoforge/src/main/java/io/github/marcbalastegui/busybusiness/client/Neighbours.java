package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * With visions, what one sees of those who are really there: they stare while one does not look, and make as if nothing
 * when one does; later on they have no face, and the cows, the head upside down. It only changes out of sight.
 */
public final class Neighbours {
    private Neighbours() {}

    private static final double FAR = 24, STARE = 16;
    /** Half of what one sees, and somewhat more. */
    private static final double SEEN = Math.cos(Math.toRadians(58));
    /** Ticks since one looks at them: they are caught, look away, stay so, and go back to their things. */
    private static final int CAUGHT = 6, AWAY = 14, STAYS = 55, OVER = 70, SLOWER = 13;
    /** Of those one takes the eyes off, how many change. */
    private static final float FACELESS = 0.7f, UPSIDE_DOWN = 0.6f;

    private static final Map<Integer, Integer> LOOKED_AT = new HashMap<>();
    private static final Set<Integer> CHANGED = new HashSet<>();
    private static final Map<ResourceLocation, ResourceLocation> BLANK = new HashMap<>();

    static void clear() {
        LOOKED_AT.clear();
        CHANGED.clear();
    }

    static String report() { return "stared at by %d, changed %d".formatted(LOOKED_AT.values().stream().filter(t -> t == 0).count(), CHANGED.size()); }

    static void tick(ClientLevel world, LocalPlayer player) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        Set<Integer> here = new HashSet<>();
        for (Entity e : world.entitiesForRendering()) {
            boolean cow = e.getType() == EntityType.COW;
            if (!cow && !(e instanceof Villager) || Apparitions.is(e) || e.distanceToSqr(player) > FAR * FAR) continue;
            int id = e.getId();
            here.add(id);
            boolean seen = e.getEyePosition().subtract(eye).normalize().dot(look) > SEEN;
            Integer before = LOOKED_AT.get(id);
            LOOKED_AT.put(id, seen ? Math.min(OVER + SLOWER, before == null ? OVER + SLOWER : before + 1) : 0);
            // They have just gone out of sight, or were never in it.
            if (!seen && (before == null || before > 0 || player.tickCount % 40 == 0) && Visions.phase().ordinal() >= Visions.Phase.BAD.ordinal()) {
                if (player.getRandom().nextFloat() < (cow ? UPSIDE_DOWN : FACELESS)) CHANGED.add(id);
                else CHANGED.remove(id);
            }
        }
        LOOKED_AT.keySet().retainAll(here);
        CHANGED.retainAll(here);
    }

    // ---------------------------------------------------------------- the stares

    /** How the head was before, to leave it so. */
    record Head(float yaw, float yawBefore, float pitch, float pitchBefore) {
        void back(Villager v) {
            v.yHeadRot = yaw;
            v.yHeadRotO = yawBefore;
            v.setXRot(pitch);
            v.xRotO = pitchBefore;
        }
    }

    /** Before drawing one of them: turns their head as it has to be. Null if they are as they are. */
    static Head turn(Villager v, float partial) {
        Integer ticks = LOOKED_AT.get(v.getId());
        LocalPlayer player = Minecraft.getInstance().player;
        if (ticks == null || ticks >= OVER + SLOWER || player == null || v.isSleeping() || v.distanceToSqr(player) > STARE * STARE) return null;
        // Not all at once: some are slower to notice.
        float t = ticks == 0 ? 0 : Math.max(0, ticks + partial - Math.floorMod(v.getId() * 5, SLOWER));
        Vec3 to = player.getEyePosition(partial).subtract(v.getEyePosition(partial));
        float body = Mth.rotLerp(partial, v.yBodyRotO, v.yBodyRot);
        float at = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90 - body), -85, 85);
        float up = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
        float own = Mth.wrapDegrees(Mth.rotLerp(partial, v.yHeadRotO, v.yHeadRot) - body), ownUp = Mth.lerp(partial, v.xRotO, v.getXRot());
        float aside = at > 0 ? at - 75 : at + 75;
        float turned, raised;
        if (t < AWAY) {
            float f = smooth((t - CAUGHT) / (AWAY - CAUGHT));
            turned = Mth.lerp(f, at, aside);
            raised = Mth.lerp(f, up, 12);
        } else {
            float f = smooth((t - STAYS) / (OVER - STAYS));
            turned = Mth.lerp(f, aside, own);
            raised = Mth.lerp(f, 12, ownUp);
        }
        Head was = new Head(v.yHeadRot, v.yHeadRotO, v.getXRot(), v.xRotO);
        v.yHeadRot = v.yHeadRotO = body + turned;
        v.setXRot(raised);
        v.xRotO = raised;
        return was;
    }

    private static float smooth(float f) {
        f = Mth.clamp(f, 0, 1);
        return f * f * (3 - 2 * f);
    }

    /** How much taller, and thinner, they look: they grow and shrink, each in their own time. */
    static float stretch(Villager v, float partial) {
        return 1 + 0.28f * Math.max(0, Melting.trip() - 0.4f) / 0.6f * Mth.sin((v.tickCount + partial) * 0.045f + v.getId() * 1.7f);
    }

    // ---------------------------------------------------------------- the faces

    static boolean isFaceless(Villager v) { return CHANGED.contains(v.getId()) && GuardianRenderers.own(v) == null; }

    /** The resource packs have changed: they are made again. */
    static void reload() {
        BLANK.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        BLANK.clear();
    }

    /** This skin of a villager, without a face. */
    static ResourceLocation blank(ResourceLocation skin) {
        ResourceLocation done = BLANK.get(skin);
        if (done != null) return done;
        Minecraft mc = Minecraft.getInstance();
        NativeImage image;
        try {
            if (mc.getTextureManager().getTexture(skin, null) instanceof DynamicTexture t && t.getPixels() != null) {
                image = new NativeImage(t.getPixels().getWidth(), t.getPixels().getHeight(), true);
                image.copyFrom(t.getPixels());
            } else try (var in = mc.getResourceManager().open(skin)) {
                image = NativeImage.read(in);
            }
        } catch (java.io.IOException e) {
            return skin;
        }
        // The front of the head is in the same place in the game's drawing and in those cut for each body, which are twice as big.
        int k = skin.getPath().startsWith("dynamic/") && image.getWidth() % 128 == 0 && isCut(skin) ? image.getWidth() / 128 : image.getWidth() / 64;
        int[] all = new int[80 * k * k];
        int n = 0;
        for (int x = 8 * k; x < 16 * k; x++) for (int y = 8 * k; y < 18 * k; y++) all[n++] = image.getPixelRGBA(x, y);
        // Of all its colours, one of the lightest: that of the skin, not of the brows, the eyes or the mouth.
        int plain = java.util.Arrays.stream(all).boxed().sorted(java.util.Comparator.comparingInt(c -> (c & 255) + (c >> 8 & 255))).toList().get(n * 6 / 10);
        for (int x = 8 * k; x < 16 * k; x++) for (int y = 8 * k; y < 18 * k; y++) {
            // Sunk in a little where the eyes were.
            float shade = y / k == 12 && (x / k == 9 || x / k == 10 || x / k == 13 || x / k == 14) ? 0.9f : y / k > 15 ? 0.95f : 1;
            image.setPixelRGBA(x, y, plain & 0xFF000000 | (int) ((plain >> 16 & 255) * shade) << 16 | (int) ((plain >> 8 & 255) * shade) << 8
                    | (int) ((plain & 255) * shade));
        }
        done = mc.getTextureManager().register(BusyBusiness.MOD_ID + "_blank", new DynamicTexture(image));
        BLANK.put(skin, done);
        return done;
    }

    /** One of those of {@link Tailor}, by the name it gives them. */
    private static boolean isCut(ResourceLocation skin) {
        for (Bodies b : Bodies.values()) if (skin.getPath().contains(BusyBusiness.MOD_ID + "_" + b.name().toLowerCase(java.util.Locale.ROOT))) return true;
        return false;
    }

    // ---------------------------------------------------------------- the cows

    private static boolean isUpsideDown(LivingEntity e) { return Apparitions.isCow(e) || e.getType() == EntityType.COW && CHANGED.contains(e.getId()); }

    public static void beforeCow(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getRenderer().getModel() instanceof CowModel<?> model) model.getHead().zRot = isUpsideDown(event.getEntity()) ? Mth.PI : 0;
    }

    public static void afterCow(RenderLivingEvent.Post<?, ?> event) {
        if (event.getRenderer().getModel() instanceof CowModel<?> model) model.getHead().zRot = 0;
    }
}
