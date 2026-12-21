package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A keeper's parcel for a neighbour (DESIGN.md 6, errands): it says who it is for and from whom. Giving it to the
 * right villager does the errand; what the errand is worth is kept on the server.
 */
public class ParcelItem extends Item {
    public ParcelItem(Properties properties) {
        super(properties);
    }

    public ItemStack of(UUID errand, UUID recipient, String recipientName, String keeperName) {
        ItemStack stack = new ItemStack(this);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("errand", errand);
        tag.putUUID("recipient", recipient);
        tag.putString("to", recipientName);
        tag.putString("from", keeperName);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static Optional<UUID> errand(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag.hasUUID("errand") ? Optional.of(tag.getUUID("errand")) : Optional.empty();
    }

    public static Optional<UUID> recipient(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag.hasUUID("recipient") ? Optional.of(tag.getUUID("recipient")) : Optional.empty();
    }

    public static String to(ItemStack stack) { return data(stack).getString("to"); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = data(stack);
        if (tag.contains("to")) tooltip.add(Component.translatable("busybusiness.parcel.to", tag.getString("to")));
        if (tag.contains("from")) tooltip.add(Component.translatable("busybusiness.parcel.from", tag.getString("from")));
    }
}
