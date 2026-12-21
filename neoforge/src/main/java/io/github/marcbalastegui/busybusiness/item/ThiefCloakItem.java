package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The thief's cloak (DESIGN.md 6, paso 8): worn on the chest, at night they see you at half the distance. */
public class ThiefCloakItem extends Item implements Equipable {
    public ThiefCloakItem(Properties properties) { super(properties); }

    @Override
    public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.CHEST; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }
}
