package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.network.CrimePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The mark on the screen (DESIGN.md 6, "Delitos": Marc wants it like the stars of GTA, in the mod's own look), drawn by
 * Daemon Designer on 17 Dec: a card of paper in the top right corner.
 * <ul>
 *   <li>seen: marks round the crosshair that point to who saw it (Marc, 17 Dec, like the footsteps in Fortnite):
 *   orange for one in front, whom the player can see, red for one beside or behind; with a deep thump and a
 *   heartbeat, as if the heart stopped;</li>
 *   <li>in the cells: the folded fine and the time left;</li>
 *   <li>wanted: the eye and three places for seals of red wax, one for each time caught, and what is owed.</li>
 * </ul>
 */
public final class CrimeMark {
    private CrimeMark() {}

    private static final ResourceLocation FRAME = sprite("frame"), EYE_OPEN = sprite("eye_open"),
            SEAL_FULL = sprite("seal_full"), SEAL_EMPTY = sprite("seal_empty"),
            FINE = sprite("fine");
    private static final int INK = 0xFF3A2E1E, PAD = 3, H = 22;

    private static CrimePayload now = new CrimePayload(CrimePayload.State.NONE, 0, "");

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime/" + name);
    }

    /** Where the player was seen from, and when (game time). */
    private static final java.util.List<net.minecraft.world.phys.Vec3> FROM = new java.util.ArrayList<>();
    private static long fromAt = -1;
    /** How long the marks stay, and how long they take to fade, in ticks. */
    private static final int MARKS = 70, FADE = 25, RADIUS = 16;
    private static final int ORANGE = 0xE8892A, SCARLET = 0xD42A1E;

    public static void seen(io.github.marcbalastegui.busybusiness.network.SeenPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        FROM.clear();
        FROM.addAll(p.from());
        fromAt = mc.level.getGameTime();
        var sounds = mc.getSoundManager();
        sounds.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), 0.45f, 0.35f));
        sounds.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, 0.7f, 1.0f));
    }

    /** The marks round the crosshair, each pointing where one who saw it stands. */
    private static void marks(GuiGraphics g, Minecraft mc) {
        if (fromAt < 0 || mc.player == null) return;
        long age = mc.level.getGameTime() - fromAt;
        if (age > MARKS) return;
        int alpha = age < MARKS - FADE ? 255 : (int) (255 * (MARKS - age) / (double) FADE);
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        var me = mc.player.getEyePosition();
        for (var at : FROM) {
            double dx = at.x - me.x, dz = at.z - me.z;
            float towards = (float) (net.minecraft.util.Mth.atan2(dz, dx) * (180 / Math.PI)) - 90f;
            float rel = net.minecraft.util.Mth.wrapDegrees(towards - mc.player.getYRot());
            int colour = (alpha << 24) | (Math.abs(rel) < 60 ? ORANGE : SCARLET);
            var pose = g.pose();
            for (int i = -3; i <= 3; i++) {
                pose.pushPose();
                pose.translate(cx, cy, 0);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rel + i * 5));
                int thick = i == 0 ? 4 : Math.abs(i) == 3 ? 2 : 3;
                g.fill(-1, -RADIUS - thick, 2, -RADIUS, colour);
                pose.popPose();
            }
        }
    }

    public static void show(CrimePayload p) {
        now = p;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null) return;
        marks(g, mc);
        if (now.stateOf() == CrimePayload.State.NONE) return;
        Font font = mc.font;
        switch (now.stateOf()) {
            case SEEN -> { } // the marks round the crosshair say it
            case JAILED -> {
                String time = String.format("%d:%02d", now.seconds() / 60, now.seconds() % 60);
                int w = PAD + 16 + 3 + font.width(time) + PAD + 1;
                int x = g.guiWidth() - w - 6;
                g.blitSprite(FRAME, x, 6, w, H);
                g.blitSprite(FINE, x + PAD, 6 + PAD, 16, 16);
                g.drawString(font, time, x + PAD + 19, 6 + 7, INK, false);
            }
            case WANTED -> {
                String owed = now.owed();
                int w = PAD + 16 + 2 + 3 * 10 + 3 + font.width(owed) + 1 + 16 + PAD;
                int x = g.guiWidth() - w - 6;
                g.blitSprite(FRAME, x, 6, w, H);
                g.blitSprite(EYE_OPEN, x + PAD, 6 + PAD, 16, 16);
                for (int i = 0; i < 3; i++) {
                    g.blitSprite(i < now.seconds() ? SEAL_FULL : SEAL_EMPTY, x + PAD + 18 + i * 10, 6 + 7, 9, 9);
                }
                int tx = x + PAD + 18 + 30 + 3;
                g.drawString(font, owed, tx, 6 + 7, INK, false);
                g.renderItem(new ItemStack(Items.EMERALD), tx + font.width(owed) + 1, 6 + PAD);
            }
            default -> { }
        }
    }
}
