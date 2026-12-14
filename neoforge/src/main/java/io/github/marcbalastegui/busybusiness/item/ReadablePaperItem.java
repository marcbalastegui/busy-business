package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A paper that opens its own screen when used (docs/GUI_TIENDA_Y_PAPELES.md): the letter of introduction, which
 * carries everything it shows, opens on the player's side; the supply contract asks the server, which knows its
 * price and whether it still runs; the licence too, for its fee and whether it is suspended.
 */
public final class ReadablePaperItem extends PaperItem {
    public enum Kind { LETTER, CONTRACT, LICENCE }

    private final Kind kind;

    public ReadablePaperItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind == Kind.LETTER && level.isClientSide) {
            // A lambda, so the screen class is only loaded on the player's side.
            Runnable open = () -> io.github.marcbalastegui.busybusiness.client.ClientScreens.letter(stack);
            open.run();
        } else if (kind == Kind.CONTRACT && level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
            io.github.marcbalastegui.busybusiness.world.SupplyService.showContract(server, sp, stack);
        } else if (kind == Kind.LICENCE && level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
            io.github.marcbalastegui.busybusiness.world.AgencyService.showLicence(server, sp, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
