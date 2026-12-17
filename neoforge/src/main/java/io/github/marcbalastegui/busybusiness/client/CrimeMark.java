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
 *   <li>seen: an eye that blinks open;</li>
 *   <li>in the cells: the folded fine and the time left;</li>
 *   <li>wanted: the eye and three places for seals of red wax, one for each time caught, and what is owed.</li>
 * </ul>
 */
public final class CrimeMark {
    private CrimeMark() {}

    private static final ResourceLocation FRAME = sprite("frame"), EYE_OPEN = sprite("eye_open"),
            EYE_HALF = sprite("eye_half"), SEAL_FULL = sprite("seal_full"), SEAL_EMPTY = sprite("seal_empty"),
            FINE = sprite("fine");
    private static final int INK = 0xFF3A2E1E, PAD = 3, H = 22;

    private static CrimePayload now = new CrimePayload(CrimePayload.State.NONE, 0, "");
    /** When the eye last opened, to blink twice. */
    private static long seenAt = -1;

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime/" + name);
    }

    public static void show(CrimePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.stateOf() == CrimePayload.State.SEEN && now.stateOf() != CrimePayload.State.SEEN && mc.level != null) {
            seenAt = mc.level.getGameTime();
        }
        now = p;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || now.stateOf() == CrimePayload.State.NONE) return;
        Font font = mc.font;
        long t = mc.level.getGameTime();
        switch (now.stateOf()) {
            case SEEN -> {
                // Open, half, open, half, open: it blinks twice, then stays open.
                long since = t - seenAt;
                boolean half = since < 16 && since / 4 % 2 == 1;
                int x = g.guiWidth() - H - 6;
                g.blitSprite(FRAME, x, 6, H, H);
                g.blitSprite(half ? EYE_HALF : EYE_OPEN, x + PAD, 6 + PAD, 16, 16);
            }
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
