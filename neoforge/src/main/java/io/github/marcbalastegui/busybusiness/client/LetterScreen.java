package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.item.PaperItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import static io.github.marcbalastegui.busybusiness.client.OfficeUi.*;

/**
 * The letter of introduction, read (docs/GUI_TIENDA_Y_PAPELES.md): a sheet that was folded in three, with the
 * office's letterhead, a short text to the bank, the clerk's (or mayor's) signature and a wax seal. Everything
 * comes from the paper; reading it changes nothing. Letters from before the letterhead was kept show without it.
 */
public final class LetterScreen extends Screen {
    private static final int W = 220;
    private static final int H = 196;
    static final int BLUE = 0x1D4A8A;

    /** What the letter says: the company, the day and office it was written in, and the bell ("x, z"). */
    record Data(String company, int day, String office, String bell) {
        static Data of(ItemStack stack) {
            CompoundTag tag = PaperItem.data(stack);
            return new Data(tag.getString("companyName"), tag.contains("day") ? tag.getInt("day") : -1,
                    tag.getString("office"), tag.getString("bell"));
        }

        boolean townHall() { return office.equals("town_hall"); }
    }

    private final Data data;
    private int x0;
    private int y0;

    LetterScreen(Data data) {
        super(Component.translatable("item.busybusiness.introduction_letter"));
        this.data = data;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(4, (height - H - 26) / 2);
        addRenderableWidget(fold(width / 2, y0 + H + 4, this::onClose));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.blitSprite(paperSprite("sheet"), x0, y0, W, H);
        // Folded in three.
        dotted(g, x0 + 6, y0 + H / 3, W - 14, 0xFFE2D6BC);
        dotted(g, x0 + 6, y0 + 2 * H / 3, W - 14, 0xFFE2D6BC);

        // Letterhead.
        g.blit(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/item/licence.png"),
                x0 + 10, y0 + 10, 0, 0, 16, 16, 16, 16);
        String office = data.townHall() ? "busybusiness.letter.town_hall" : "busybusiness.letter.agency";
        text(g, font, Component.translatable(office), x0 + 30, y0 + 10, INK, 120);
        if (!data.bell().isEmpty()) {
            text(g, font, Component.translatable("busybusiness.letter.bell", data.bell()), x0 + 30, y0 + 20, FAINT, 120);
        }
        if (data.day() >= 0) {
            textRight(g, font, Component.translatable("busybusiness.letter.day", data.day()).getString(),
                    x0 + W - 12, y0 + 10, FAINT);
        }
        dotted(g, x0 + 10, y0 + 32, W - 22, 0xFF000000 | FAINT);

        // The text.
        int x = x0 + 14, y = y0 + 40, w = W - 30;
        y = para(g, Component.translatable("busybusiness.letter.to"), x, y, w, INK) + 6;
        y = para(g, Component.translatable("busybusiness.letter.introduce"), x, y, w, INK);
        y = para(g, Component.literal(data.company() + ","), x, y, w, BLUE);
        y = para(g, Component.translatable(data.townHall() ? "busybusiness.letter.registered_town_hall"
                : "busybusiness.letter.registered_agency"), x, y, w, INK) + 6;
        para(g, Component.translatable("busybusiness.letter.may_open"), x, y, w, INK);

        // Signed and sealed.
        g.drawString(font, Component.translatable("busybusiness.letter.regards"), x, y0 + 146, INK, false);
        signature(g, x + 2, y0 + 160, 30);
        signLine(g, x, y0 + 166, 96);
        CounterScreen.face(g, data.townHall() ? "busybusiness:mayor" : "busybusiness:clerk", x, y0 + 171);
        text(g, font, Component.translatable(data.townHall() ? "busybusiness.letter.signer_town_hall"
                : "busybusiness.letter.signer_agency"), x + 12, y0 + 172, FAINT, 120);
        g.blitSprite(paperSprite("wax_seal"), x0 + W - 40, y0 + H - 42, 19, 19);
    }

    /** A paragraph wrapped to {@code w}: returns the y under it. */
    private int para(GuiGraphics g, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.drawString(font, line, x, y, colour, false);
            y += 11;
        }
        return y;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
