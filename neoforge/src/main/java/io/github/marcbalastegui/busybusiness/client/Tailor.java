package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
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
     * @param grow  how much bigger all round, for clothes
     */
    private record Piece(String part, int u, int v, int w0, int h0, int d0, float x, float y, float z, int w, int h, int d,
                         float grow, boolean mirror) {
        boolean sameDrawing(Piece o) {
            return u == o.u && v == o.v && w0 == o.w0 && h0 == o.h0 && w == o.w && h == o.h && d == o.d;
        }
    }

    private static List<Piece> pattern(Bodies b) {
        int w = b.width, d = b.depth, l = b.leg, a = b.arm;
        float x = -w / 2f, z = -d / 2f;
        List<Piece> out = new ArrayList<>();
        out.add(new Piece("head", 0, 0, 8, 10, 8, -4, -10, -4, 8, 10, 8, 0, false));
        out.add(new Piece("hat", 32, 0, 8, 10, 8, -4, -10, -4, 8, 10, 8, 0.51f, false));
        out.add(new Piece("hat_rim", 30, 47, 16, 16, 1, -8, -8, -6, 16, 16, 1, 0, false));
        out.add(new Piece("nose", 24, 0, 2, 4, 2, -1, -1, -6, 2, 4, 2, 0, false));
        out.add(new Piece("body", 16, 20, 8, 12, 6, x, b.down(), z, w, 12, d, 0, false));
        out.add(new Piece("jacket", 0, 38, 8, 20, 6, x, b.down(), z, w, 20 + b.taller, d, 0.5f, false));
        // The gem of their level, the same pixels on everybody (Marc, 26 Dec).
        out.add(new Piece(GEM, 9, 53, 4, 4, 1, 0, GEM_Y, z - 0.56f, 4, 4, 1, 0, false));
        out.add(new Piece("arms", 44, 22, 4, 8, 4, x - a, -2, -2, a, 8, 4, 0, false));
        out.add(new Piece("arms", 44, 22, 4, 8, 4, -x, -2, -2, a, 8, 4, 0, true));
        out.add(new Piece("arms", 40, 38, 8, 4, 4, x, 2, -2, w, 4, 4, 0, false));
        out.add(new Piece("right_leg", 0, 22, 4, 12, 4, -l / 2f, 0, -l / 2f, l, 12 + b.taller, l, 0, false));
        out.add(new Piece("left_leg", 0, 22, 4, 12, 4, -l / 2f, 0, -l / 2f, l, 12 + b.taller, l, 0, true));
        out.add(new Piece("right_arm", 44, 22, 4, 8, 4, 1 - a, -2, -2, a, 8, 4, 0, false));
        out.add(new Piece("right_arm", 44, 38, 4, 4, 4, 1 - a, 6, -2, a, 4, 4, 0, false));
        out.add(new Piece("left_arm", 44, 22, 4, 8, 4, -1, -2, -2, a, 8, 4, 0, true));
        out.add(new Piece("left_arm", 44, 38, 4, 4, 4, -1, 6, -2, a, 4, 4, 0, true));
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
        root.addOrReplaceChild("arms", cubes.get("arms"), PartPose.offsetAndRotation(0, 3, -1 - b.forth(), -0.75f, 0, 0));
        float hip = Math.max(b.leg / 2f, b.width / 4f);
        root.addOrReplaceChild("right_leg", cubes.get("right_leg"), PartPose.offset(-hip, 12, 0));
        root.addOrReplaceChild("left_leg", cubes.get("left_leg"), PartPose.offset(hip, 12, 0));
        root.addOrReplaceChild("right_arm", cubes.get("right_arm"), PartPose.offset(-b.shoulder(), 2, 0));
        root.addOrReplaceChild("left_arm", cubes.get("left_arm"), PartPose.offset(b.shoulder(), 2, 0));
        return LayerDefinition.create(mesh, SIZE, SIZE);
    }

    // ---------------------------------------------------------------- the drawings

    /** Something worn that has boxes of its own, cut to a body: its model, and its drawing. */
    record Worn(ModelPart part, ResourceLocation drawing) {}

    private static final Map<Bodies, Map<ResourceLocation, Worn>> WORN = new EnumMap<>(Bodies.class);

    /**
     * What goes round the trunk is let out or taken in as the coat is, and what hangs from it moves out with it.
     *
     * @param usual the boxes, for the usual body: where the drawing is, the size, the place and how much bigger all round
     */
    static Worn worn(ResourceLocation drawing, Bodies b, List<Outfits.Box> usual) {
        return WORN.computeIfAbsent(b, k -> new HashMap<>()).computeIfAbsent(drawing, k -> {
            int wide = b.width - 8, deep = b.depth - 6;
            List<Piece> pieces = new ArrayList<>();
            for (Outfits.Box o : usual) {
                boolean round = o.w() >= 8 && o.d() >= 6, across = o.w() >= 8;
                int w = o.w() + (across ? wide : 0), d = o.d() + (round ? deep : 0);
                float side = across ? -wide / 2f : o.x() + o.w() / 2f > 3 ? wide / 2f : o.x() + o.w() / 2f < -3 ? -wide / 2f : 0;
                float out = round ? -deep / 2f : o.z() + o.d() / 2f > 2 ? deep / 2f : o.z() + o.d() / 2f < -2 ? -deep / 2f : 0;
                pieces.add(new Piece("worn", o.u(), o.v(), o.w(), o.h(), o.d(), o.x() + side, o.y(), o.z() + out, w, o.h(), d, o.grow(), false));
            }
            List<int[]> places = places(pieces);
            CubeListBuilder cubes = CubeListBuilder.create();
            for (int i = 0; i < pieces.size(); i++) {
                Piece p = pieces.get(i);
                cubes.texOffs(places.get(i)[0], places.get(i)[1]).addBox(p.x, p.y, p.z, p.w, p.h, p.d, new CubeDeformation(p.grow));
            }
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("all", cubes, PartPose.ZERO);
            ResourceLocation made = drawing;
            try (var in = Minecraft.getInstance().getResourceManager().open(drawing); NativeImage image = NativeImage.read(in)) {
                made = Minecraft.getInstance().getTextureManager().register(BusyBusiness.MOD_ID + "_worn", new DynamicTexture(cut(image, b, pieces, false)));
            } catch (java.io.IOException e) {
                BusyBusiness.LOGGER.warn("No drawing for {}", drawing);
            }
            return new Worn(LayerDefinition.create(mesh, SIZE, SIZE).bakeRoot(), made);
        });
    }

    private static final Map<Bodies, Map<ResourceLocation, ResourceLocation>> CUT = new EnumMap<>(Bodies.class);

    /** The resource packs have changed: they are cut again. */
    static void reload() {
        CUT.forEach((b, m) -> m.forEach((from, to) -> {
            if (!to.equals(from)) Minecraft.getInstance().getTextureManager().release(to);
        }));
        CUT.clear();
        WORN.values().forEach(m -> m.forEach((from, to) -> {
            if (!to.drawing.equals(from)) Minecraft.getInstance().getTextureManager().release(to.drawing);
        }));
        WORN.clear();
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
    private static NativeImage cut(NativeImage from, Bodies b, boolean gem) { return cut(from, b, pattern(b), gem); }

    private static NativeImage cut(NativeImage from, Bodies b, List<Piece> pieces, boolean gem) {
        int k = Math.max(1, from.getWidth() / 64); // a pack may draw them finer
        NativeImage to = new NativeImage(SIZE * k, SIZE * k, true);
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
        boolean aside = side == Side.RIGHT || side == Side.LEFT;
        int col = fit(i, aside ? p.d : p.w, aside ? p.d0 : p.w0);
        return new int[] {p.u + side.x(p.w0, p.d0) + col, p.v + (side.flat() ? fit(j, p.d, p.d0) : p.d0 + fit(j, p.h, p.h0))};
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
        switch (p.part) {
            case "head" -> {
                if (side == Side.FRONT) {
                    boolean cheek = (i == 1 || i == 6) && (j == 7 || j == 8);
                    if (cheek && b.fat) return new float[] {1.05f, 0.86f, 0.84f}; // red-cheeked
                    if (cheek && b == Bodies.TALL) l = 0.86f; // hollow ones
                    if (b == Bodies.BROAD && j >= 8 || b == Bodies.SHORT && j == 9) l = 0.84f; // needs a shave
                    if (b == Bodies.TEEN && (i == 2 && j == 3 || i == 5 && j == 2 || i == 1 && j == 7)) return new float[] {1.05f, 0.75f, 0.72f}; // spots
                } else if (b == Bodies.BROAD && !side.flat() && side != Side.BACK && j >= 8) l = 0.86f;
            }
            case "body", "jacket" -> {
                if (!side.flat() && p.part.equals("jacket")) {
                    if (b.fat && (side == Side.RIGHT || side == Side.LEFT) && j >= 7 && (j - 7) % 4 == 0 && i % 3 != 1) l = 0.86f; // creases round it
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
