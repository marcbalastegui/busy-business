package io.github.marcbalastegui.busybusiness.item;

import io.github.marcbalastegui.busybusiness.world.Drinks;
import io.github.marcbalastegui.busybusiness.world.TavernLife;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Wine, beer and cider from the tavern (DESIGN.md 6, paso 8): a little food, and three in a short while make you drunk
 * ({@link Drinks}). The bottles come back empty; the beer comes in a mug that is drunk to the bottom.
 */
public class DrinkItem extends Item {
    private final boolean bottle;

    public DrinkItem(Properties properties, boolean bottle) {
        super(properties);
        this.bottle = bottle;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) { return 32; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            player.getFoodData().eat(1, 0.1f);
            Drinks.drank(player);
            TavernLife.cheers(player.serverLevel(), player.blockPosition());
        }
        if (entity instanceof Player p && p.getAbilities().instabuild) return stack;
        stack.shrink(1);
        if (!bottle) return stack;
        if (stack.isEmpty()) return new ItemStack(Items.GLASS_BOTTLE);
        if (entity instanceof Player p && !p.getInventory().add(new ItemStack(Items.GLASS_BOTTLE))) {
            p.drop(new ItemStack(Items.GLASS_BOTTLE), false);
        }
        return stack;
    }
}
