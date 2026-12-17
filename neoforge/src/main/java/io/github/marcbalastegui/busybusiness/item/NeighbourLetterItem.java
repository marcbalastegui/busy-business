package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

/**
 * The letter of a neighbour (DESIGN.md 6): the mayor, or the clerk until there is a town hall, gives it to a player
 * the village thinks well enough of. The paper only says who and where; whether it still holds is kept on the server.
 */
public class NeighbourLetterItem extends Item {
    public NeighbourLetterItem(Properties properties) {
        super(properties);
    }

    /** @param level "neighbour" or "honoured" */
    public ItemStack of(String holder, String level, int bellX, int bellZ, int day) {
        ItemStack stack = new ItemStack(this);
        CompoundTag tag = new CompoundTag();
        tag.putString("holder", holder);
        tag.putString("level", level);
        tag.putInt("x", bellX);
        tag.putInt("z", bellZ);
        tag.putInt("day", day);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains("level")) return;
        tooltip.add(Component.translatable("busybusiness.letter." + tag.getString("level"), tag.getString("holder")));
        tooltip.add(Component.translatable("busybusiness.letter.where", tag.getInt("x"), tag.getInt("z"), tag.getInt("day")));
    }
}
