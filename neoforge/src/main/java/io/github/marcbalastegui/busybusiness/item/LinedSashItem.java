package io.github.marcbalastegui.busybusiness.item;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * The lined sash (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec, with Daemon Designer's limits): a sash with
 * three pockets on the inside, worn under the clothes, sixteen of a thing in each at most. Neither it nor what is in
 * it is taken in the cells, but only one sash a player carries is spared, and it drops on dying like everything else.
 */
public final class LinedSashItem extends Item {
    public static final int SIZE = 3, MAX = 16;

    public LinedSashItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack sash = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            Pockets pockets = new Pockets(sash);
            server.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, pockets, sash), sash.getHoverName()));
        }
        return InteractionResultHolder.sidedSuccess(sash, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
                                net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("item.busybusiness.lined_sash.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** The pockets, written back into the sash at every change. */
    static class Pockets extends SimpleContainer {
        private final ItemStack sash;

        Pockets(ItemStack sash) {
            super(SIZE);
            this.sash = sash;
            if (sash.isEmpty()) return;
            NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            sash.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
            for (int i = 0; i < SIZE; i++) super.setItem(i, items.get(i));
        }

        @Override
        public int getMaxStackSize() { return MAX; }

        @Override
        public void setChanged() {
            super.setChanged();
            if (!sash.isEmpty()) sash.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        }
    }

    /** No sash in a sash, nor a backpack or a shulker box: all they hold would be safe too. */
    private static boolean fits(ItemStack stack) {
        return !(stack.getItem() instanceof LinedSashItem) && stack.getItem().canFitInsideContainerItems();
    }

    /** A pocket: sixteen at most, and only what fits. */
    private static final class Pocket extends Slot {
        Pocket(Container c, int i, int x, int y) { super(c, i, x, y); }

        @Override
        public int getMaxStackSize() { return MAX; }

        @Override
        public boolean mayPlace(ItemStack stack) { return fits(stack); }
    }

    /** The three pockets over the player's inventory. The sash itself cannot be moved while it is open. */
    public static final class Menu extends AbstractContainerMenu {
        /** Where the pockets are on the screen (client.SashScreen draws them there). */
        public static final int POCKET_X = 62, POCKET_Y = 36, INVENTORY_Y = 86;
        private final ItemStack sash;
        private final Container pockets;

        Menu(int id, Inventory inv, Container pockets, ItemStack sash) {
            super(ModContent.SASH_MENU.get(), id);
            this.sash = sash;
            this.pockets = pockets;
            for (int i = 0; i < SIZE; i++) addSlot(new Pocket(pockets, i, POCKET_X + i * 18, POCKET_Y));
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, INVENTORY_Y + r * 18));
            }
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, INVENTORY_Y + 58));
        }

        /** On the player's side. */
        public static Menu client(int id, Inventory inv) {
            return new Menu(id, inv, new Pockets(ItemStack.EMPTY), ItemStack.EMPTY);
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (!sash.isEmpty()) {
                if (slot >= 0 && slot < slots.size() && slots.get(slot).getItem() == sash) return;
                if (type == ClickType.SWAP && button >= 0 && button < 9 && player.getInventory().getItem(button) == sash) return;
            }
            super.clicked(slot, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (index < SIZE) {
                if (!moveItemStackTo(stack, SIZE, slots.size(), true)) return ItemStack.EMPTY;
            } else if (!fits(stack) || !moveItemStackTo(stack, 0, SIZE, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            return before;
        }

        @Override
        public boolean stillValid(Player player) {
            if (sash.isEmpty()) return true;
            var inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == sash) return true;
            return false;
        }
    }
}
