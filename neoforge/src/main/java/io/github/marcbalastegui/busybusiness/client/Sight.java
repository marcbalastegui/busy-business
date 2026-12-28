package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/** One of the mod's own ways of seeing the world: a shader over the whole picture, which remembers the one before. */
final class Sight {
    private final ResourceLocation file;
    private PostChain chain;
    private boolean broken;
    private int width, height;
    /** When the last picture was drawn; -1 with nothing to lag behind. */
    private long lastFrame = -1;
    /** Seconds since the last picture; negative if there was none. */
    private float since;

    Sight(String name) { file = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "shaders/post/" + name + ".json"); }

    boolean isBroken() { return broken; }

    /** The next picture will not drag anything of the last one. */
    void forget() { lastFrame = -1; }

    /** While drawing: how much is left of the picture before if it takes {@code lag} seconds to go, whatever the frame rate. */
    float keep(float lag) { return since < 0 ? 0 : (float) Math.exp(-since / lag); }

    /** Draws over the picture. Returns whether it could. */
    boolean draw(Consumer<PostChain> uniforms) {
        Minecraft mc = Minecraft.getInstance();
        if (broken) return false;
        var main = mc.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, file);
                width = height = 0;
            }
        } catch (Exception e) {
            broken = true; // without it, the rest of the effect goes on
            LogUtils.getLogger().error("The sight {} could not be loaded", file, e);
            return false;
        }
        if (width != main.width || height != main.height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
            lastFrame = -1;
        }
        long now = Util.getNanos();
        since = lastFrame < 0 ? -1 : (now - lastFrame) / 1e9f;
        lastFrame = now;
        uniforms.accept(chain);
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
