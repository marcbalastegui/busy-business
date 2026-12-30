package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.marcbalastegui.busybusiness.network.StarPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;

/** The star that shows a caravan of the desert the way (Marc, 30 Dec): brighter than the others, over the place, and higher the nearer one is. */
public final class GuidingStar {
    private GuidingStar() {}

    /** How high over the place it would be, in blocks; and between which angles it is seen. */
    private static final double HIGH = 220, LOWEST = 18, HIGHEST = 62;
    /** The server says it every few seconds: without news, it goes out. In milliseconds. */
    private static final long STALE = 15000;

    private static StarPayload now = StarPayload.NONE;
    private static long said;
    private static float seen;

    public static void set(StarPayload p) {
        if (p.on() || !now.on()) now = p;
        said = p.on() ? System.currentTimeMillis() : 0;
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || !now.on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD) return;
        boolean lit = System.currentTimeMillis() - said < STALE;
        seen = Mth.clamp(seen + (lit ? 0.01f : -0.02f), 0, 1);
        if (seen == 0) {
            now = StarPayload.NONE;
            return;
        }
        float part = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float bright = seen * Mth.clamp(0.45f + mc.level.getStarBrightness(part) * 1.3f, 0, 1);
        double time = (mc.level.getGameTime() % 24000 + part) / 20;
        float twinkle = (float) (1 + 0.1 * Math.sin(time * 3.1) + 0.06 * Math.sin(time * 7.3));
        Vec3 eye = event.getCamera().getPosition();
        double dx = now.x() + 0.5 - eye.x, dz = now.z() + 0.5 - eye.z, far = Math.hypot(dx, dz);
        double up = Math.toRadians(Mth.clamp(Math.toDegrees(Math.atan2(HIGH, far)), LOWEST, HIGHEST)), round = Math.atan2(dz, dx);
        Vec3 at = new Vec3(Math.cos(round) * Math.cos(up), Math.sin(up), Math.sin(round) * Math.cos(up)).scale(100);
        Vec3 side = new Vec3(-Math.sin(round), 0, Math.cos(round)), top = side.cross(at).normalize();

        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // A square, as the others are, and four rays that come and go.
        box(b, at, side, top, 2.2, 2.2, 0xFFE9B0, bright * 0.22f);
        box(b, at, side, top, 0.28, 5.2 * twinkle, 0xFFF3D0, bright * 0.5f);
        box(b, at, side, top, 4.2 * twinkle, 0.28, 0xFFF3D0, bright * 0.5f);
        box(b, at, side, top, 0.95, 0.95, 0xFFFFFF, bright);
        var mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void box(BufferBuilder b, Vec3 at, Vec3 side, Vec3 top, double wide, double high, int colour, float alpha) {
        int c = colour | (int) (255 * Mth.clamp(alpha, 0, 1)) << 24;
        for (int[] k : new int[][] {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}}) {
            Vec3 p = at.add(side.scale(k[0] * wide)).add(top.scale(k[1] * high));
            b.addVertex((float) p.x, (float) p.y, (float) p.z).setColor(c);
        }
    }
}
