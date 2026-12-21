package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Predicate;

/**
 * The nomad's backpack (DESIGN.md 6, paso 8): two rows of things, in the hand or worn on the back where a chestplate
 * would go. It hides nothing: it is searched and taken like everything else, which is what the lined sash is for.
 */
public final class BackpackItem extends Item implements Equipable {
    public static final int SIZE = 18;

    public BackpackItem(Properties properties) { super(properties); }

    @Override
    public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.CHEST; }

    /** Opens it; crouching, puts it on. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) return swapWithEquipmentSlot(this, level, player, hand);
        ItemStack pack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) open(server, pack);
        return InteractionResultHolder.sidedSuccess(pack, level.isClientSide());
    }

    /** The one on their back, or else the first they carry. For the key. */
    public static void openCarried(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive() || player.containerMenu != player.inventoryMenu) return;
        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
        if (worn.getItem() instanceof BackpackItem) {
            open(player, worn);
            return;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() instanceof BackpackItem) {
                open(player, inv.getItem(i));
                return;
            }
        }
    }

    private static void open(ServerPlayer player, ItemStack pack) {
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                player.getSoundSource(), 0.6f, 1f);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, new Inside(pack), pack), pack.getHoverName()));
    }

    /** Takes out what matches. Returns whether there was any. */
    public static boolean remove(ItemStack pack, Predicate<ItemStack> what) {
        Inside inside = new Inside(pack);
        boolean any = false;
        for (int i = 0; i < SIZE; i++) {
            if (inside.getItem(i).isEmpty() || !what.test(inside.getItem(i))) continue;
            inside.setItem(i, ItemStack.EMPTY);
            any = true;
        }
        return any;
    }

    /** Not in a shulker box, a bundle, the lined sash or another backpack. */
    @Override
    public boolean canFitInsideContainerItems() { return false; }

    /** Burnt on the ground, it drops what it held, as a shulker box does. */
    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemContainerContents inside = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != null) ItemUtils.onContainerDestroyed(entity, inside.nonEmptyItemsCopy());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.busybusiness.backpack.tip").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.busybusiness.backpack.tip.key", Component.keybind("key.busybusiness.backpack"))
                .withStyle(ChatFormatting.GRAY));
        long used = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().count();
        if (used > 0) lines.add(Component.translatable("item.busybusiness.backpack.used", used, SIZE).withStyle(ChatFormatting.GRAY));
    }

    /** What it holds, written back into it at every change. */
    private static final class Inside extends SimpleContainer {
        private final ItemStack pack;

        Inside(ItemStack pack) {
            super(SIZE);
            this.pack = pack;
            NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
            for (int i = 0; i < SIZE; i++) getItems().set(i, items.get(i));
        }

        @Override
        public void setChanged() {
            super.setChanged();
            pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        }
    }

    /**
     * Minecraft's own two-row chest for the player, so it needs no screen of ours; the server refuses what does not
     * fit in a backpack and keeps the backpack itself still while it is open.
     */
    private static final class Menu extends AbstractContainerMenu {
        private final ItemStack pack;

        Menu(int id, Inventory inv, Container inside, ItemStack pack) {
            super(MenuType.GENERIC_9x2, id);
            this.pack = pack;
            for (int i = 0; i < SIZE; i++) {
                addSlot(new Slot(inside, i, 0, 0) {
                    @Override
                    public boolean mayPlace(ItemStack stack) { return stack.getItem().canFitInsideContainerItems(); }
                });
            }
            for (int i = 9; i < 36; i++) addSlot(new Slot(inv, i, 0, 0));
            for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, 0, 0));
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (slot >= 0 && slot < slots.size() && slots.get(slot).getItem() == pack
                    || type == ClickType.SWAP && button >= 0 && player.getInventory().getItem(button) == pack) {
                sendAllDataToRemote(); // the player's side has already moved it
                return;
            }
            super.clicked(slot, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (!(index < SIZE ? moveItemStackTo(stack, SIZE, slots.size(), true) : moveItemStackTo(stack, 0, SIZE, false))) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            return before;
        }

        @Override
        public boolean stillValid(Player player) {
            Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == pack) return true;
            return false;
        }
    }
}
