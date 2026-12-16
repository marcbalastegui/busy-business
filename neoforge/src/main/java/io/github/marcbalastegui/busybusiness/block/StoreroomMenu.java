package io.github.marcbalastegui.busybusiness.block;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The storeroom's menu: a chest of 27 slots like vanilla's, with its own type so it has its own screen
 * (docs/GUI_TIENDA_Y_PAPELES.md). The player's side also gets, when it opens, how fresh the goods are: the
 * expiry is kept by the shop in batches, not on the items, so the screen works out which slot holds which batch.
 */
public final class StoreroomMenu extends ChestMenu {
    /**
     * How fresh one good is in this storeroom. {@code skip}: units of it in the shop's storerooms before this one
     * (those go first); {@code batches}: units and days left, oldest first, as the shop's books say.
     */
    public record Fresh(int shelfLife, int skip, List<int[]> batches) {
        /** Days left for the unit at this position among this storeroom's units of the good; fresh if not in the books. */
        public int daysLeftAt(int position) {
            int p = skip + position;
            for (int[] b : batches) {
                if (p < b[0]) return b[1];
                p -= b[0];
            }
            return Math.max(0, shelfLife - 1); // put in since the books were last updated: arrives as new
        }
    }

    private final Map<String, Fresh> fresh;

    /** On the server. */
    public StoreroomMenu(int id, Inventory inventory, Container storeroom) {
        this(id, inventory, storeroom, Map.of());
    }

    public StoreroomMenu(int id, Inventory inventory, Container storeroom, Map<String, Fresh> fresh) {
        super(ModContent.STOREROOM_MENU.get(), id, inventory, storeroom, 3);
        this.fresh = fresh;
    }

    /** On the player's side, from what the server wrote when it opened. */
    public static StoreroomMenu client(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        return new StoreroomMenu(id, inventory, new SimpleContainer(StoreroomBlockEntity.SIZE), read(buf));
    }

    public Map<String, Fresh> fresh() { return fresh; }

    public static void write(RegistryFriendlyByteBuf buf, Map<String, Fresh> fresh) {
        buf.writeVarInt(fresh.size());
        fresh.forEach((good, f) -> {
            buf.writeUtf(good);
            buf.writeVarInt(f.shelfLife());
            buf.writeVarInt(f.skip());
            buf.writeVarInt(f.batches().size());
            for (int[] b : f.batches()) {
                buf.writeVarInt(b[0]);
                buf.writeVarInt(b[1]);
            }
        });
    }

    static Map<String, Fresh> read(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        Map<String, Fresh> out = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            String good = buf.readUtf();
            int life = buf.readVarInt();
            int skip = buf.readVarInt();
            int m = buf.readVarInt();
            List<int[]> batches = new ArrayList<>(m);
            for (int j = 0; j < m; j++) batches.add(new int[]{buf.readVarInt(), buf.readVarInt()});
            out.put(good, new Fresh(life, skip, batches));
        }
        return out;
    }

    /** Whether a good with this many days left (and this shelf life) should be sold soon. */
    public static boolean goesOffSoon(int daysLeft, int life) { return daysLeft <= 2 || daysLeft * 2 <= life; }
}
