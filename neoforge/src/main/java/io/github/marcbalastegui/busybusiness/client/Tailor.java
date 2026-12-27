package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cuts the villagers' skin and clothes to each of the {@link Bodies} (Marc, 26 Dec: the bodies were only stretched, and the
 * pixels with them). A body has its own boxes, all measured in whole pixels, and its own drawing: made from the game's,
 * or a resource pack's, by letting out or taking in the plain part of each side, and leaving the edges, the buttons and
 * the face as they are. Then come the lights and folds of that body. It works for any trade and any kind of village.
 */
final class Tailor {
    private Tailor() {}

    private static final int SIZE = 128;
    private static final String GEM = "gem";
    /** How far down the coat the gem is. */
    private static final int GEM_Y = 10;

    /**
     * A box of the body.
     *
     * @param part  the piece of the model it belongs to
     * @param u     where its drawing is in the villager's, and v, w0, h0 and d0 the measures it has there
     * @param row   for what sticks out of the front, the row of that drawing it starts at; -1 for whole boxes, and less for what is
     *              below the neck, by the rows left out
     * @param grow  how much bigger all round, for clothes
     */
    private record Piece(String part, int u, int v, int w0, int h0, int d0, int row, float x, float y, float z, int w, int h, int d,
                         float grow, boolean mirror) {
        /** The rows of the drawing that belong to the neck above. */
        int skip() { return Math.max(0, -1 - row); }

        boolean sameDrawing(Piece o) {
            return u == o.u && v == o.v && w0 == o.w0 && h0 == o.h0 && row == o.row && w == o.w && h == o.h && d == o.d;
        }
    }

    private static List<Piece> pattern(Bodies b) {
        int w = b.width, d = b.depth, l = b.leg, a = b.arm;
        float x = -w / 2f, z = -d / 2f;
        List<Piece> out = new ArrayList<>();
        out.add(new Piece("head", 0, 0, 8, 10, 8, -1, -4, -10, -4, 8, 10, 8, 0, false));
        out.add(new Piece("hat", 32, 0, 8, 10, 8, -1, -4, -10, -4, 8, 10, 8, 0.51f, false));
        out.add(new Piece("hat_rim", 30, 47, 16, 16, 1, -1, -8, -8, -6, 16, 16, 1, 0, false));
        out.add(new Piece("nose", 24, 0, 2, 4, 2, -1, -1, -1, -6, 2, 4, 2, 0, false));
        int s = b.slope();
        if (s > 0) {
            out.add(new Piece("body", 16, 20, 8, s, 6, -1, -4, 0, -3, 8, s, 6, 0, false));
            out.add(new Piece("jacket", 0, 38, 8, s, 6, -1, -4, 0, -3, 8, s, 6, 0.5f, false));
        }
        out.add(new Piece("body", 16, 20, 8, 12 - s, 6, -1 - s, x, s, z, w, 12 - s, d, 0, false));
        out.add(new Piece("jacket", 0, 38, 8, 20 - s, 6, -1 - s, x, s, z, w, 20 - s, d, 0.5f, false));
        for (int i = 0; i < b.front.length; i++) {
            int[] f = b.front[i];
            // Over the skin and over the clothes, each with its drawing.
            out.add(new Piece("body", 16, 20, 8, 12, 6, f[1], -f[0] / 2f, f[1], z - 1.4f - i, f[0], Math.min(f[2], 12 - f[1]), 2, 0, false));
            out.add(new Piece("jacket", 0, 38, 8, 20, 6, f[1], -f[0] / 2f, f[1], z - 1.5f - i, f[0], f[2], 2, 0.02f, false));
        }
        // The gem of their level, the same pixels on everybody (Marc, 26 Dec): in front of whatever there is at the belt.
        int over = 0;
        for (int i = 0; i < b.front.length; i++) if (b.front[i][1] + b.front[i][2] > GEM_Y) over = i + 1;
        out.add(new Piece(GEM, 9, 53, 4, 4, 1, -1, 0, GEM_Y, z - 0.56f - over, 4, 4, 1, 0, false));
        out.add(new Piece("arms", 44, 22, 4, 8, 4, -1, x - a, -2, -2, a, 8, 4, 0, false));
        out.add(new Piece("arms", 44, 22, 4, 8, 4, -1, -x, -2, -2, a, 8, 4, 0, true));
        out.add(new Piece("arms", 40, 38, 8, 4, 4, -1, x, 2, -2, w, 4, 4, 0, false));
        out.add(new Piece("right_leg", 0, 22, 4, 12, 4, -1, -l / 2f, 0, -l / 2f, l, 12, l, 0, false));
        out.add(new Piece("left_leg", 0, 22, 4, 12, 4, -1, -l / 2f, 0, -l / 2f, l, 12, l, 0, true));
        out.add(new Piece("right_arm", 44, 22, 4, 8, 4, -1, 1 - a, -2, -2, a, 8, 4, 0, false));
        out.add(new Piece("right_arm", 44, 38, 4, 4, 4, -1, 1 - a, 6, -2, a, 4, 4, 0, false));
        out.add(new Piece("left_arm", 44, 22, 4, 8, 4, -1, -1, -2, -2, a, 8, 4, 0, true));
        out.add(new Piece("left_arm", 44, 38, 4, 4, 4, -1, -1, 6, -2, a, 4, 4, 0, true));
        return out;
    }

    /** Where each box has its drawing in the new one: in rows, and the same ones in the same place. */
    private static List<int[]> places(List<Piece> pieces) {
        List<int[]> out = new ArrayList<>();
        int x = 0, y = 0, high = 0;
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            int[] at = null;
            for (int j = 0; j < i && at == null; j++) if (p.sameDrawing(pieces.get(j))) at = out.get(j);
            if (at == null) {
                int w = 2 * (p.w + p.d), h = p.h + p.d;
                if (x + w > SIZE) {
                    x = 0;
                    y += high;
                    high = 0;
                }
                at = new int[] {x, y};
                x += w;
                high = Math.max(high, h);
                if (y + high > SIZE) throw new IllegalStateException("The drawing does not fit");
            }
            out.add(at);
        }
        return out;
    }

    static LayerDefinition layer(Bodies b) {
        List<Piece> pieces = pattern(b);
        List<int[]> places = places(pieces);
        Map<String, CubeListBuilder> cubes = new HashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            cubes.computeIfAbsent(p.part, k -> CubeListBuilder.create()).texOffs(places.get(i)[0], places.get(i)[1]).mirror(p.mirror)
                    .addBox(p.x, p.y, p.z, p.w, p.h, p.d, new CubeDeformation(p.grow));
        }
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", cubes.get("head"), PartPose.ZERO);
        head.addOrReplaceChild("hat", cubes.get("hat"), PartPose.ZERO)
                .addOrReplaceChild("hat_rim", cubes.get("hat_rim"), PartPose.rotation((float) (-Math.PI / 2), 0, 0));
        head.addOrReplaceChild("nose", cubes.get("nose"), PartPose.offset(0, -2, 0));
        PartDefinition body = root.addOrReplaceChild("body", cubes.get("body"), PartPose.ZERO);
        body.addOrReplaceChild("jacket", cubes.get("jacket"), PartPose.ZERO);
        body.addOrReplaceChild(GEM, cubes.get(GEM), PartPose.ZERO);
        root.addOrReplaceChild("arms", cubes.get("arms"), PartPose.offsetAndRotation(0, b.hasBelly() ? 2.5f : 3,
                -1 - (b.depth - 6) / 2f - (b.front.length > 0 ? 1 : 0), -0.75f, 0, 0));
        float hip = Math.max(b.leg / 2f, b.width / 4f);
        root.addOrReplaceChild("right_leg", cubes.get("right_leg"), PartPose.offset(-hip, 12, 0));
        root.addOrReplaceChild("left_leg", cubes.get("left_leg"), PartPose.offset(hip, 12, 0));
        root.addOrReplaceChild("right_arm", cubes.get("right_arm"), PartPose.offset(-b.shoulder(), 2 + b.slope() / 2f, 0));
        root.addOrReplaceChild("left_arm", cubes.get("left_arm"), PartPose.offset(b.shoulder(), 2 + b.slope() / 2f, 0));
        return LayerDefinition.create(mesh, SIZE, SIZE);
    }

    // ---------------------------------------------------------------- the drawings

    private static final Map<Bodies, Map<ResourceLocation, ResourceLocation>> CUT = new EnumMap<>(Bodies.class);

    /** The resource packs have changed: they are cut again. */
    static void reload() {
        CUT.forEach((b, m) -> m.forEach((from, to) -> {
            if (!to.equals(from)) Minecraft.getInstance().getTextureManager().release(to);
        }));
        CUT.clear();
    }

    /** This drawing of a villager, of the skin or of any clothes, for this body. */
    static ResourceLocation of(ResourceLocation drawing, Bodies b) {
        if (b == Bodies.USUAL) return drawing;
        Map<ResourceLocation, ResourceLocation> cut = CUT.computeIfAbsent(b, k -> new HashMap<>());
        ResourceLocation done = cut.get(drawing);
        if (done == null) cut.put(drawing, done = cut(drawing, b));
        return done;
    }

    private static ResourceLocation cut(ResourceLocation drawing, Bodies b) {
        Minecraft mc = Minecraft.getInstance();
        NativeImage made;
        if (mc.getTextureManager().getTexture(drawing, null) instanceof DynamicTexture t && t.getPixels() != null) {
            made = cut(t.getPixels(), b, false); // a skin of another tone
        } else {
            try (var in = mc.getResourceManager().open(drawing); NativeImage image = NativeImage.read(in)) {
                made = cut(image, b, drawing.getPath().contains("/profession_level/"));
            } catch (java.io.IOException e) {
                return drawing;
            }
        }
        return mc.getTextureManager().register(BusyBusiness.MOD_ID + "_" + b.name().toLowerCase(java.util.Locale.ROOT), new DynamicTexture(made));
    }

    /** @param gem the drawing is that of the gem, which has its own place and is of one size */
    private static NativeImage cut(NativeImage from, Bodies b, boolean gem) {
        int k = Math.max(1, from.getWidth() / 64); // a pack may draw them finer
        NativeImage to = new NativeImage(SIZE * k, SIZE * k, true);
        List<Piece> pieces = pattern(b);
        List<int[]> places = places(pieces);
        for (int n = 0; n < pieces.size(); n++) {
            Piece p = pieces.get(n);
            if (p.part.equals(GEM) != gem) continue;
            int u = places.get(n)[0], v = places.get(n)[1];
            for (Side side : Side.values()) {
                if (gem && side != Side.FRONT) continue;
                int w = side.wide(p), h = side.high(p), x0 = u + side.x(p), y0 = v + side.y(p);
                for (int i = 0; i < w; i++) {
                    for (int j = 0; j < h; j++) {
                        int[] s = source(b, p, side, i, j);
                        float[] light = light(b, p, side, i, j);
                        for (int dx = 0; dx < k; dx++) for (int dy = 0; dy < k; dy++) {
                            if (s[1] * k + dy >= from.getHeight()) continue;
                            to.setPixelRGBA((x0 + i) * k + dx, (y0 + j) * k + dy, lit(from.getPixelRGBA(s[0] * k + dx, s[1] * k + dy), light));
                        }
                    }
                }
            }
        }
        return to;
    }

    /** The six sides of a box, where Minecraft has their drawing. */
    private enum Side {
        TOP, BOTTOM, RIGHT, FRONT, LEFT, BACK;

        boolean flat() { return this == TOP || this == BOTTOM; }
        int wide(Piece p) { return this == RIGHT || this == LEFT ? p.d : p.w; }
        int high(Piece p) { return flat() ? p.d : p.h; }
        int x(Piece p) { return x(p.w, p.d); }
        int x(int w, int d) {
            return switch (this) {
                case TOP, FRONT -> d;
                case BOTTOM, LEFT -> d + w;
                case RIGHT -> 0;
                case BACK -> 2 * d + w;
            };
        }
        int y(Piece p) { return flat() ? 0 : p.d; }
    }

    /** The pixel of the villager's drawing that goes here. */
    private static int[] source(Bodies b, Piece p, Side side, int i, int j) {
        if (p.row >= 0) {
            // It goes on with the front it comes out of, column by column and row by row; and round the edges, with the last one.
            int col = side == Side.RIGHT ? 0 : side == Side.LEFT ? p.w - 1 : i, row = side == Side.TOP ? 0 : side == Side.BOTTOM ? p.h - 1 : j;
            return new int[] {p.u + p.d0 + fit(col + (b.width - p.w) / 2, b.width, p.w0), p.v + p.d0 + Math.min(p.row + row, p.h0 - 1)};
        }
        boolean aside = side == Side.RIGHT || side == Side.LEFT;
        int col = fit(i, aside ? p.d : p.w, aside ? p.d0 : p.w0);
        // The shoulders are of what is in front of them: the drawing of the top is that of the neck.
        if (p.skip() > 0 && side == Side.TOP) return new int[] {p.u + p.d0 + col, p.v + p.d0 + p.skip()};
        return new int[] {p.u + side.x(p.w0, p.d0) + col, p.v + (side.flat() ? fit(j, p.d, p.d0) : p.d0 + p.skip() + fit(j, p.h, p.h0))};
    }

    /** Which of the n0 columns goes in this one of n: a quarter in from each edge it is let out, or taken in. */
    private static int fit(int i, int n, int n0) {
        if (n == n0) return i;
        int more = n - n0, left = more / 2, right = more - left, q = n0 / 4, r = n0 - 1 - n0 / 4;
        if (more < 0) {
            int s = i < q ? i : i - left;
            return Math.max(0, Math.min(n0 - 1, s > r + right ? s - right : s));
        }
        if (i < q) return i;
        if (i < q + left) return q + (i - q) % 2;
        int s = i - left;
        if (s <= r) return s;
        if (s <= r + right) return r - (s - r) % 2;
        return s - right;
    }

    private static final float[] PLAIN = {1, 1, 1};

    /** The lights, folds and faces of each body: how much red, green and blue is left. */
    private static float[] light(Bodies b, Piece p, Side side, int i, int j) {
        float l = 1;
        if (!side.flat()) j += p.skip();
        switch (p.part) {
            case "head" -> {
                if (side == Side.FRONT) {
                    boolean cheek = (i == 1 || i == 6) && (j == 7 || j == 8);
                    if (cheek && b.hasBelly()) return new float[] {1.05f, 0.86f, 0.84f}; // red-cheeked
                    if (cheek && b == Bodies.TALL) l = 0.86f; // hollow ones
                    if (b == Bodies.BROAD && j >= 8 || b == Bodies.SHORT && j == 9) l = 0.84f; // needs a shave
                    if (b == Bodies.TEEN && (i == 2 && j == 3 || i == 5 && j == 2 || i == 1 && j == 7)) return new float[] {1.05f, 0.75f, 0.72f}; // spots
                } else if (b == Bodies.BROAD && !side.flat() && side != Side.BACK && j >= 8) l = 0.86f;
            }
            case "body", "jacket" -> {
                if (p.row >= 0) {
                    if (side == Side.TOP) l = 1.1f;
                    else if (side == Side.BOTTOM) l = 0.66f;
                    else if (side != Side.FRONT) l = 0.86f;
                    else if (j == 0) l = 1.08f;
                    else if (j == p.h - 1) l = 0.8f;
                    else if (i == 0 || i == p.w - 1) l = 0.92f;
                    else if (b.chest && (i == p.w / 2 || j == p.h - 2)) l = 0.88f;
                } else if (side == Side.FRONT && b.front.length > 0) {
                    int under = b.front[0][1] + b.front[0][2];
                    if (j == under) l = 0.72f; // in the shade of it
                    else if (j == under + 1) l = 0.86f;
                } else if (!side.flat() && p.part.equals("jacket")) {
                    if (b.hasBelly() && (side == Side.RIGHT || side == Side.LEFT) && j >= 7 && (j - 7) % 4 == 0 && i % 3 != 1) l = 0.86f; // creases round it
                    if (b == Bodies.TALL && j > 8 && i % 3 == 1) l = 0.88f; // it hangs in folds
                    if (b == Bodies.SHORT && j >= p.h - 2) l = j == p.h - 1 ? 0.74f : 0.88f; // dragging on the ground
                }
            }
            case "arms", "right_arm", "left_arm" -> {
                if (!side.flat() && b.arm > 4 && p.h == 8 && j == 4) l = 0.86f; // the sleeve is tight
            }
            default -> { }
        }
        return l == 1 ? PLAIN : grey(l);
    }

    private static float[] grey(float l) { return new float[] {l, l, l}; }

    /** The colour is kept as alpha, blue, green and red. */
    private static int lit(int c, float[] l) {
        if (l == PLAIN || c >>> 24 == 0) return c;
        int r = Math.min(255, (int) ((c & 255) * l[0])), g = Math.min(255, (int) ((c >> 8 & 255) * l[1])), b = Math.min(255, (int) ((c >> 16 & 255) * l[2]));
        return c & 0xFF000000 | b << 16 | g << 8 | r;
    }
}
