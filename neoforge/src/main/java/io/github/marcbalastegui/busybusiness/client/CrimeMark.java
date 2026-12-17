package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.CrimePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The mark on the screen when the village has seen the player do something, while they are in the cells and while
 * they are wanted (DESIGN.md 6, "Delitos": Marc wants it like the stars of GTA, in the mod's own look). For now a
 * label of paper with the words; the drawing (an eye and seals of red wax, proposal of Claude) is asked of Daemon
 * Designer in docs/PROMPT_DISENO_DELITOS.md.
 */
public final class CrimeMark {
    private CrimeMark() {}

    private static final int PAPER = 0xF0EADBB8, EDGE = 0xFF5A4630, RED = 0x8A2020, INK = 0x3A2E1E;
    private static CrimePayload now = new CrimePayload(CrimePayload.State.NONE, 0, "");

    public static void show(CrimePayload p) { now = p; }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || now.stateOf() == CrimePayload.State.NONE) return;
        Font font = mc.font;
        Component line = switch (now.stateOf()) {
            case SEEN -> Component.translatable("busybusiness.crime.hud.seen");
            case JAILED -> Component.translatable("busybusiness.crime.hud.jailed",
                    String.format("%d:%02d", now.seconds() / 60, now.seconds() % 60), now.owed());
            case WANTED -> Component.translatable("busybusiness.crime.hud.wanted", now.owed());
            default -> Component.empty();
        };
        int w = font.width(line) + 10, h = 14;
        int x = g.guiWidth() - w - 6, y = 6;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, EDGE);
        g.fill(x, y, x + w, y + h, PAPER);
        boolean blink = now.stateOf() != CrimePayload.State.SEEN || (mc.level != null && mc.level.getGameTime() / 5 % 2 == 0);
        g.drawString(font, line, x + 5, y + 3, blink ? 0xFF000000 | RED : 0xFF000000 | INK, false);
    }
}
