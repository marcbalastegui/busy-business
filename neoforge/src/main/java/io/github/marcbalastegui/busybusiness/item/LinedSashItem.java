package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * The lined sash (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec): a sash with pockets on the inside, worn under
 * the clothes. It keeps nine stacks, and neither the sash nor what is in it is ever taken in the cells. Opened with a
 * right click, like a row of a chest.
 */
public final class LinedSashItem extends Item {
    public static final int SIZE = 9;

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

    /** The pockets, written back into the sash at every change. */
    private static final class Pockets extends SimpleContainer {
        private final ItemStack sash;

        Pockets(ItemStack sash) {
            super(SIZE);
            this.sash = sash;
            NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            sash.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
            for (int i = 0; i < SIZE; i++) setItem(i, items.get(i));
        }

        @Override
        public void setChanged() {
            super.setChanged();
            sash.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        }
    }

    /** A row of a chest that will not let the sash itself be moved, nor a sash be put into it. */
    private static final class Menu extends ChestMenu {
        private final ItemStack sash;
        private final Pockets pockets;

        Menu(int id, Inventory inv, Pockets pockets, ItemStack sash) {
            super(MenuType.GENERIC_9x1, id, inv, pockets, 1);
            this.sash = sash;
            this.pockets = pockets;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (slot >= 0 && slot < slots.size() && slots.get(slot).getItem() == sash) return;
            if (type == ClickType.SWAP && button >= 0 && button < 9 && player.getInventory().getItem(button) == sash) return;
            super.clicked(slot, button, type, player);
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            // No sash in a sash: back to the pocket of the player.
            for (int i = 0; i < SIZE; i++) {
                ItemStack s = pockets.getItem(i);
                if (s.getItem() instanceof LinedSashItem) {
                    pockets.setItem(i, ItemStack.EMPTY);
                    if (!player.getInventory().add(s)) player.drop(s, false);
                }
            }
            pockets.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            if (sash.isEmpty()) return false;
            var inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == sash) return true;
            return false;
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
                                net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("item.busybusiness.lined_sash.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
