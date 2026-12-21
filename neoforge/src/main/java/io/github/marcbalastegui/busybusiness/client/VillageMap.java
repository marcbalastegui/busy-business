package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.client.gui.GuiGraphics;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.icon;

/**
 * The village's map, drawn from the data in an area of the screen: its zones as circles around the bell, as the town
 * hall counts them. Shared by the town hall and the magnifier's view of the village.
 */
record VillageMap(int x, int y, int w, int h, int bellX, int bellZ, int centreRadius, int quarterRadius) {
    // Watercolour zones and land held.
    static final int CENTRE = 0xFFE9CF96;
    static final int QUARTER = 0xFFD6DCA0;
    static final int OUTSKIRTS = 0xFFB9C98C;
    private static final int CENTRE_EDGE = 0xFFA08048;
    private static final int QUARTER_EDGE = 0xFF7A8A50;
    private static final int HELD = 0xFFC9A87A;
    static final int HELD_EDGE = 0xFF5A4630;
    static final int MINE_EDGE = 0xFF1D6B2D;

    /** Pixels a block. */
    private double k() { return Math.min(w, h) / 2.0 / (quarterRadius + 6); }

    int sx(double blockX) { return (int) Math.round(x + w / 2.0 + (blockX - bellX) * k()); }

    int sz(double blockZ) { return (int) Math.round(y + h / 2.0 + (blockZ - bellZ) * k()); }

    /** A rectangle of blocks [x1..x2]×[z1..z2] on the map (at least 2 px). */
    int[] onMap(int x1, int z1, int x2, int z2) {
        int a = sx(x1), b = sz(z1), c = Math.max(a + 2, sx(x2 + 1)), d = Math.max(b + 2, sz(z2 + 1));
        return new int[]{a, b, c, d};
    }

    /** The zones and the streets that cross at the bell. Whoever draws on top of them cuts to the map's area. */
    void ground(GuiGraphics g) {
        g.fill(x, y, x + w, y + h, OUTSKIRTS);
        disc(g, quarterRadius, QUARTER);
        disc(g, centreRadius, CENTRE);
        ring(g, quarterRadius, QUARTER_EDGE);
        ring(g, centreRadius, CENTRE_EDGE);
        g.hLine(sx(bellX - quarterRadius), sx(bellX + quarterRadius), sz(bellZ + 0.5), 0x66A08048);
        g.vLine(sx(bellX + 0.5), sz(bellZ - quarterRadius), sz(bellZ + quarterRadius), 0x66A08048);
    }

    void bell(GuiGraphics g) { g.blitSprite(icon("bell"), sx(bellX + 0.5) - 3, sz(bellZ + 0.5) - 3, 7, 7); }

    /** Land somebody holds. */
    void held(GuiGraphics g, int[] r, int edge) {
        g.fill(r[0], r[1], r[2], r[3], HELD);
        int across = r[2] - r[0], down = r[3] - r[1], n = Math.max(across, down);
        for (int i = 0; i < n; i++) {
            int px = r[0] + i * across / n, py = r[1] + i * down / n;
            g.fill(px, py, px + 1, py + 1, HELD_EDGE);
        }
        g.hLine(r[0], r[2] - 1, r[1], edge);
        g.hLine(r[0], r[2] - 1, r[3] - 1, edge);
        g.vLine(r[0], r[1], r[3] - 1, edge);
        g.vLine(r[2] - 1, r[1], r[3] - 1, edge);
    }

    /** A filled circle of {@code radius} blocks around the bell, row by row. */
    private void disc(GuiGraphics g, int radius, int colour) {
        double cx = sx(bellX + 0.5), cz = sz(bellZ + 0.5), r = radius * k();
        for (int py = (int) Math.floor(cz - r); py <= (int) Math.ceil(cz + r); py++) {
            double dy = py + 0.5 - cz;
            if (Math.abs(dy) > r) continue;
            double half = Math.sqrt(r * r - dy * dy);
            g.fill((int) Math.round(cx - half), py, (int) Math.round(cx + half), py + 1, colour);
        }
    }

    /** The dotted edge of a zone. */
    private void ring(GuiGraphics g, int radius, int colour) {
        double cx = sx(bellX + 0.5), cz = sz(bellZ + 0.5), r = radius * k();
        int steps = (int) Math.max(24, Math.round(2 * Math.PI * r));
        for (int i = 0; i < steps; i += 2) {
            double t = 2 * Math.PI * i / steps;
            int px = (int) Math.floor(cx + Math.cos(t) * r), py = (int) Math.floor(cz + Math.sin(t) * r);
            g.fill(px, py, px + 1, py + 1, colour);
        }
    }

    static boolean inRect(double mx, double my, int[] r) {
        return mx >= r[0] - 1 && mx < r[2] + 1 && my >= r[1] - 1 && my < r[3] + 1;
    }
}
