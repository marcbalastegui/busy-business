package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The guide book (DESIGN.md 5, asked for by Marc on 13 Dec): every procedure and concept explained. Everything it
 * says is in the language files and the mod's settings, so it opens on the player's side without asking the server.
 */
public final class GuideBookItem extends Item {
    public GuideBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // A lambda, so the screen class is only loaded on the player's side.
            Runnable open = io.github.marcbalastegui.busybusiness.client.ClientScreens::guide;
            open.run();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
