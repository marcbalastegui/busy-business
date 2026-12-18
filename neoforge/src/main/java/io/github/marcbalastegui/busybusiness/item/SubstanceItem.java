package io.github.marcbalastegui.busybusiness.item;

import io.github.marcbalastegui.busybusiness.world.Contraband;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * The dealer's made-up substances (DESIGN.md 6, paso 8): each gives something for a while and, when it wears off,
 * something bad ({@link Contraband#onExpired}). Being seen taking one is a crime.
 */
public class SubstanceItem extends Item {
    private final Holder<MobEffect> effect;
    private final int ticks;
    private final UseAnim anim;

    public SubstanceItem(Properties properties, Holder<MobEffect> effect, int ticks, UseAnim anim) {
        super(properties);
        this.effect = effect;
        this.ticks = ticks;
        this.anim = anim;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return anim; }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) { return 32; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            player.addEffect(new MobEffectInstance(effect, ticks));
            stack.consume(1, player);
            Contraband.used(player, null);
        }
        return stack;
    }
}
