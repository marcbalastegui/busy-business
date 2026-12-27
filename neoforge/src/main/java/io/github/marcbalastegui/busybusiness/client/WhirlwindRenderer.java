package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.world.Whirlwind;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** A whirlwind of sand: thousands of specks going round, as in the drawing of it, with whatever it has taken along. */
public final class WhirlwindRenderer extends EntityRenderer<Whirlwind> {
    private static final ResourceLocation DUST = ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/whirlwind.png");
    private static final int SPECKS = 1500, BITS = 26;
    private static final int[] COLOURS = {0xBE3228, 0xF0EBE1, 0xE88C28, 0x6E4A28};

    public WhirlwindRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public ResourceLocation getTextureLocation(Whirlwind w) { return DUST; }

    /** The same figures for the same speck, always. */
    private static float dice(int i, int k) {
        int mix = (i * 73428767 ^ k * 91278353) * 1274126177;
        mix ^= mix >>> 15;
        return (mix * 0x2545F491 >>> 8) / (float) (1 << 24);
    }

    @Override
    public void render(Whirlwind w, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float time = w.tickCount + partialTick, high = (float) Whirlwind.HIGH, wide = (float) Whirlwind.WIDE;
        // It rises when it starts.
        float grown = Mth.clamp(time / 30, 0, 1);
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucentCull(DUST));
        var turn = entityRenderDispatcher.cameraOrientation();
        Vector3f right = new Vector3f(1, 0, 0).rotate(turn), up = new Vector3f(0, 1, 0).rotate(turn);
        PoseStack.Pose at = pose.last();
        for (int i = 0; i < SPECKS + BITS; i++) {
            boolean bit = i >= SPECKS;
            float a = dice(i, 1), b = dice(i, 2), c = dice(i, 3), d = dice(i, 4);
            float y = (bit ? 1.5f + a * (high - 2.5f) : (float) Math.pow((a + time * 0.004f) % 1, 0.8) * high) * grown;
            float turns = b * Mth.TWO_PI + y * 1.1f - time * (0.34f - 0.012f * y);
            float far = 0.35f + wide * (float) Math.pow(y / high, 1.25);
            far = bit ? 1 + far * 1.1f : far * (0.72f + c * 0.42f) + (y < 1.2f ? d * 1.6f : 0);
            float x = Mth.sin(y * 0.35f + time * 0.06f) * 0.7f + Mth.cos(turns) * far, z = Mth.sin(turns) * far;
            float half = bit ? 0.13f + 0.08f * c : 0.09f + d * 0.17f, shade = 0.76f + 0.24f * Mth.sin(turns + 0.6f) + 0.12f * (d - 0.5f);
            int colour = bit ? COLOURS[i % COLOURS.length] : 0xD6AC6C, alpha = bit ? 255 : 150;
            int rgb = alpha << 24 | (int) ((colour >> 16 & 255) * Math.min(1, shade)) << 16 | (int) ((colour >> 8 & 255) * Math.min(1, shade)) << 8 | (int) ((colour & 255) * Math.min(1, shade));
            float u0 = bit ? 0.5f : 0, u1 = u0 + 0.5f;
            corner(to, at, x, y, z, right, up, -half, -half, u0, 1, rgb, light);
            corner(to, at, x, y, z, right, up, half, -half, u1, 1, rgb, light);
            corner(to, at, x, y, z, right, up, half, half, u1, 0, rgb, light);
            corner(to, at, x, y, z, right, up, -half, half, u0, 0, rgb, light);
        }
    }

    private static void corner(VertexConsumer to, PoseStack.Pose at, float x, float y, float z, Vector3f right, Vector3f up, float a, float b, float u, float v, int colour, int light) {
        to.addVertex(at, x + right.x * a + up.x * b, y + right.y * a + up.y * b, z + right.z * a + up.z * b).setColor(colour).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, 0, 1, 0);
    }
}
