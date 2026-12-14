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
 * A paper of a company (the letter of introduction, the bankbook): it carries the company's id and name. The
 * paper only says whose it is; what it is worth is kept on the server.
 */
public class PaperItem extends Item {
    public PaperItem(Properties properties) {
        super(properties);
    }

    /** A paper of this kind for a company; {@code extra} adds more to its data. */
    public ItemStack forCompany(UUID company, String name, java.util.function.Consumer<CompoundTag> extra) {
        ItemStack stack = new ItemStack(this);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("company", company);
        tag.putString("companyName", name);
        extra.accept(tag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static Optional<UUID> company(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag.hasUUID("company") ? Optional.of(tag.getUUID("company")) : Optional.empty();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = data(stack);
        if (tag.contains("companyName")) {
            tooltip.add(Component.translatable("busybusiness.paper.of", tag.getString("companyName")));
        }
        if (tag.contains("sector")) { // a licence
            tooltip.add(Component.translatable("busybusiness.licence.tooltip",
                    Component.translatable("busybusiness.sector." + tag.getString("sector"))));
        }
        if (tag.contains("good")) { // a supply contract
            var good = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("good"));
            Component name = good == null ? Component.literal(tag.getString("good"))
                    : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(good).getDescription();
            Component trade = tag.getString("trade").isEmpty() ? Component.translatable("busybusiness.supply.gone")
                    : Component.translatable(tag.getString("trade"));
            tooltip.add(Component.translatable("busybusiness.contract.terms", tag.getString("units"), name, trade));
            tooltip.add(Component.translatable("busybusiness.contract.days", tag.getInt("from"), tag.getInt("to")));
        }
    }
}
