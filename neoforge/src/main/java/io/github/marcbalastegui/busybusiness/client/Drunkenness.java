package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Drunk, as the player feels it (DESIGN.md 6, paso 8; Marc, 21 Dec): the picture lags behind and is seen double, most
 * of all when the head turns; the camera sways; and the legs answer late and go off to one side. More, the drunker.
 */
public final class Drunkenness {
    private Drunkenness() {}

    private static final ResourceLocation CHAIN =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "shaders/post/drunk.json");

    private static PostChain chain;
    private static boolean broken;
    private static int width, height;
    /** When the last picture was drawn; -1 with nothing to lag behind. */
    private static long lastFrame = -1;
    /** Where the legs are really going. */
    private static float forward, left;

    /** 0 sober, 1 to 4 drunk. */
    private static int level() {
        var player = Minecraft.getInstance().player;
        var drunk = player == null ? null : player.getEffect(ModContent.DRUNK);
        return drunk == null ? 0 : Math.min(4, drunk.getAmplifier() + 1);
    }

    /** As the player has set Minecraft's distortion effects, but never nothing. */
    private static float strength() {
        return 0.35f + 0.65f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
    }

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        int drunk = level();
        if (drunk == 0) return;
        double t = (Minecraft.getInstance().player.tickCount + event.getPartialTick()) / 20.0;
        float sway = (1.5f + drunk * 1.8f) * strength();
        event.setRoll(event.getRoll() + (float) Math.sin(t * 1.3) * sway);
        event.setYaw(event.getYaw() + (float) Math.sin(t * 0.7) * sway * 0.6f);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 0.9) * sway * 0.3f);
    }

    // ---------------------------------------------------------------- the legs

    /** Each tick, what the keys say becomes what the legs do: late, veering off, and on a little after letting go. */
    public static void walk(MovementInputUpdateEvent event) {
        int drunk = level();
        Input in = event.getInput();
        if (drunk == 0) {
            forward = left = 0;
            return;
        }
        double t = event.getEntity().tickCount / 20.0;
        // Two slow waves that never quite meet: a pull to one side for a second or two, then to the other.
        double wave = 0.65 * Math.sin(t * 1.1) + 0.45 * Math.sin(t * 2.3 + 1.7);
        double turn = Math.toRadians(16 + 12 * drunk) * wave;
        float f = in.forwardImpulse, l = in.leftImpulse;
        float size = Mth.sqrt(f * f + l * l);
        float wantF = (float) (f * Math.cos(turn) - l * Math.sin(turn));
        float wantL = (float) (f * Math.sin(turn) + l * Math.cos(turn));
        // Trying to walk straight, they are also carried sideways; standing still, only a little.
        wantL += (float) (wave * (size > 0.01f ? 0.10 : 0.03) * drunk);
        float answers = Math.max(0.06f, 0.24f - 0.045f * drunk);
        forward += (wantF - forward) * answers;
        left += (wantL - left) * answers;
        in.forwardImpulse = Mth.clamp(forward, -1, 1);
        in.leftImpulse = Mth.clamp(left, -1, 1);
    }

    // ---------------------------------------------------------------- the eyes

    /** Over the world and under the screen's own things. */
    public static void eyes(RenderGuiEvent.Pre event) {
        int drunk = level();
        if (drunk == 0) {
            lastFrame = -1;
            return;
        }
        double t = Util.getMillis() / 1000.0;
        // The trail stays the same time whatever the frame rate.
        float lag = (0.10f + 0.07f * drunk) * strength();
        float apart = (float) ((0.0015 + 0.0022 * drunk) * strength() * (0.7 + 0.3 * Math.sin(t * 0.8)));
        draw(lag, apart);
    }

    /** Draws the picture before over this one. Returns whether it could. */
    static boolean draw(float lag, float apart) {
        Minecraft mc = Minecraft.getInstance();
        if (broken) return false;
        var main = mc.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, CHAIN);
                width = height = 0;
            }
        } catch (Exception e) {
            broken = true; // without the blur, the rest of the drunkenness goes on
            LogUtils.getLogger().error("The drunken sight could not be loaded", e);
            return false;
        }
        if (width != main.width || height != main.height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
            lastFrame = -1;
        }
        long now = Util.getNanos();
        float keep = lastFrame < 0 ? 0 : (float) Math.exp(-(now - lastFrame) / 1e9 / lag);
        lastFrame = now;
        chain.setUniform("Keep", Math.min(0.96f, keep));
        chain.setUniform("Apart", apart);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(0);
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        return true;
    }
}
