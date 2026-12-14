package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The guide book (DESIGN.md 5): a blue cloth book, two pages at a time, like the cash book. The first spread is the
 * index (each chapter opens with a click) and a few words on how to use it; each chapter starts on a left page; the
 * glossary at the end lists every concept from A to Z, and a click goes to it. The bookmark goes back to the index.
 */
public final class GuideScreen extends Screen {
    private static final int BOOK_W = 284;
    private static final int BOOK_H = 184;
    private static final int LINE_H = 10;

    /** A line of a page: its text, its colour and the leaf a click on it opens (-1: none). */
    private record Line(FormattedCharSequence text, int colour, int target) {}

    /** One side of the book. */
    private record Leaf(Component heading, List<Line> lines) {}

    private final List<Leaf> leaves = new ArrayList<>();
    private int spread;
    private int bx;
    private int by;
    private OfficeButton back;
    private OfficeButton forward;

    public GuideScreen() {
        this(0);
    }

    /** Opens at the spread that holds this leaf (the preview uses it). */
    GuideScreen(int leaf) {
        super(Component.translatable("item.busybusiness.guide_book"));
        this.spread = leaf / 2 * 2;
    }

    private int pageWidth() {
        return (BOOK_W - 10) / 2 - 16;
    }

    private int linesPerLeaf() {
        return (BOOK_H - 8 - 34) / LINE_H - 1; // one line less than the cash book: clear of the page number
    }

    @Override
    protected void init() {
        bx = (width - BOOK_W) / 2;
        by = Math.max(24, (height - BOOK_H) / 2);
        build();
        spread = Math.min(spread, lastSpread());
        OfficeUi.Tab index = addRenderableWidget(new OfficeUi.Tab(bx + 10, by - 19, "tab_cloth_b",
                new ItemStack(ModContent.GUIDE_BOOK.get()), Component.translatable("busybusiness.guide.index"),
                () -> go(0)));
        index.selected = true;
        back = addRenderableWidget(new OfficeButton(bx + 6, by + BOOK_H - 18, 18, 13, Wood.DARK_OAK,
                Component.literal("<"), () -> turn(-2)));
        forward = addRenderableWidget(new OfficeButton(bx + BOOK_W - 24, by + BOOK_H - 18, 18, 13, Wood.DARK_OAK,
                Component.literal(">"), () -> turn(2)));
        update();
    }

    /** Lays the whole book out: index, chapters (each on a left page) and glossary. */
    private void build() {
        leaves.clear();
        int w = pageWidth(), n = linesPerLeaf();
        // Where each chapter and concept starts: worked out in a first pass, used by the index and glossary.
        Map<String, Integer> start = new HashMap<>();
        for (int pass = 0; pass < 2; pass++) {
            leaves.clear();
            // Index (left) and how to use the book (right).
            List<Line> index = new ArrayList<>();
            int number = 1;
            for (GuideContent.Chapter c : GuideContent.CHAPTERS) {
                for (FormattedCharSequence s : font.split(Component.literal(number++ + ". ").append(c.title()), w)) {
                    index.add(new Line(s, INK, start.getOrDefault(c.id(), -1)));
                }
            }
            index.add(new Line(FormattedCharSequence.EMPTY, INK, -1));
            index.add(new Line(font.split(Component.translatable("busybusiness.guide.glossary"), w).get(0), INK,
                    start.getOrDefault("glossary", -1)));
            leaves.add(new Leaf(Component.translatable("busybusiness.guide.index"), index));
            List<Line> intro = new ArrayList<>();
            for (FormattedCharSequence s : font.split(Component.translatable("busybusiness.guide.intro"), w)) {
                intro.add(new Line(s, INK, -1));
            }
            leaves.add(new Leaf(Component.translatable("busybusiness.guide.how"), intro));

            for (GuideContent.Chapter c : GuideContent.CHAPTERS) {
                List<Line> lines = new ArrayList<>();
                Map<Integer, String> termAt = new HashMap<>();
                for (String term : c.terms()) {
                    if (!lines.isEmpty()) lines.add(new Line(FormattedCharSequence.EMPTY, INK, -1));
                    termAt.put(lines.size(), c.id() + "." + term);
                    for (FormattedCharSequence s : font.split(GuideContent.termTitle(c.id(), term)
                            .copy().withStyle(net.minecraft.ChatFormatting.BOLD), w)) {
                        lines.add(new Line(s, INK, -1));
                    }
                    for (FormattedCharSequence s : font.split(GuideContent.termText(c.id(), term), w)) {
                        lines.add(new Line(s, LABEL, -1));
                    }
                }
                if (leaves.size() % 2 == 1) leaves.add(new Leaf(Component.empty(), List.of()));
                start.put(c.id(), leaves.size());
                paginate(c.title(), lines, termAt, start, n);
            }

            // Glossary: every concept from A to Z.
            record Entry(String key, Component title) {}
            List<Entry> all = new ArrayList<>();
            for (GuideContent.Chapter c : GuideContent.CHAPTERS) {
                for (String t : c.terms()) all.add(new Entry(c.id() + "." + t, GuideContent.termTitle(c.id(), t)));
            }
            java.text.Collator collator = java.text.Collator.getInstance();
            all.sort(Comparator.comparing(e -> e.title().getString(), collator));
            List<Line> glossary = new ArrayList<>();
            for (Entry e : all) {
                glossary.add(new Line(Component.literal(fit(font, e.title(), w)).getVisualOrderText(), INK,
                        start.getOrDefault(e.key(), -1)));
            }
            if (leaves.size() % 2 == 1) leaves.add(new Leaf(Component.empty(), List.of()));
            start.put("glossary", leaves.size());
            paginate(Component.translatable("busybusiness.guide.glossary"), glossary, Map.of(), start, n);
        }
    }

    /** Splits a chapter over leaves, never leaving a concept's title at the foot of a page. */
    private void paginate(Component heading, List<Line> lines, Map<Integer, String> termAt, Map<String, Integer> start,
                          int n) {
        List<Line> page = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            boolean blank = line.text() == FormattedCharSequence.EMPTY;
            if (page.isEmpty() && blank) continue; // no blank line at the top of a page
            // A concept's title needs room for itself and a couple of lines under it.
            boolean titleAtFoot = termAt.containsKey(i) && page.size() >= n - 3;
            if (page.size() >= n || titleAtFoot) {
                leaves.add(new Leaf(heading, page));
                page = new ArrayList<>();
                if (blank) continue;
            }
            if (termAt.containsKey(i)) start.put(termAt.get(i), leaves.size());
            page.add(line);
        }
        if (!page.isEmpty()) leaves.add(new Leaf(heading, page));
    }

    private int lastSpread() {
        return Math.max(0, (leaves.size() - 1) / 2 * 2);
    }

    private void go(int leaf) {
        spread = Math.max(0, Math.min(lastSpread(), leaf / 2 * 2));
        update();
    }

    private void turn(int by) {
        go(spread + by);
    }

    private void update() {
        if (back == null) return;
        back.active = spread > 0;
        forward.active = spread + 2 < leaves.size();
    }

    private int pageX(int side) {
        return bx + 12 + side * ((BOOK_W - 10) / 2 + 2);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        openBook(g, "book_cover_cloth_b", bx, by, BOOK_W, BOOK_H);
        for (int side = 0; side < 2; side++) {
            int i = spread + side;
            if (i >= leaves.size()) break;
            Leaf leaf = leaves.get(i);
            int x = pageX(side), y = by + 12;
            if (!leaf.heading().getString().isEmpty()) {
                g.drawString(font, fit(font, leaf.heading(), pageWidth()), x, y, LetterScreen.BLUE, false);
                g.hLine(x, x + pageWidth(), y + 10, 0xFF000000 | RULE);
            }
            int ly = y + 15;
            for (Line line : leaf.lines()) {
                boolean hover = line.target() >= 0 && in(mouseX, mouseY, x, ly - 1, pageWidth(), LINE_H);
                g.drawString(font, line.text(), x, ly, hover ? LetterScreen.BLUE : line.colour(), false);
                if (hover) g.hLine(x, x + font.width(line.text()), ly + 8, 0xFF000000 | LetterScreen.BLUE);
                ly += LINE_H;
            }
            String number = (i + 1) + "/" + leaves.size();
            int nx = side == 0 ? x + 18 : x + pageWidth() - font.width(number) - 18;
            g.drawString(font, number, nx, by + BOOK_H - 16, FAINT, false);
        }
        banner(g, font, this.title, bx + BOOK_W / 2, by - 8, BOOK_W - 80);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int side = 0; side < 2; side++) {
                int i = spread + side;
                if (i >= leaves.size()) break;
                int x = pageX(side), ly = by + 12 + 15;
                for (Line line : leaves.get(i).lines()) {
                    if (line.target() >= 0 && in((int) mouseX, (int) mouseY, x, ly - 1, pageWidth(), LINE_H)) {
                        go(line.target());
                        return true;
                    }
                    ly += LINE_H;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            turn(scrollY > 0 ? -2 : 2);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            turn(-2);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(2);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            go(0);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
