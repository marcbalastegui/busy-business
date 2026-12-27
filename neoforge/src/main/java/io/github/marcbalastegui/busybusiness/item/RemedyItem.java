package io.github.marcbalastegui.busybusiness.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** What the apothecary makes (Marc, 27 Dec), which a player can use too. How much each does is a proposal. */
public final class RemedyItem extends Item {
    public enum Kind { BANDAGE, SYRUP, OINTMENT }

    private static final float BANDAGE_HEALS = 4;
    private static final int SOOTHES = 20 * 10, TAKES = 32, AGAIN = 20 * 5;

    private final Kind kind;

    public RemedyItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean needed = switch (kind) {
            case BANDAGE -> player.isHurt();
            case SYRUP -> isIll(player);
            case OINTMENT -> player.isHurt() && !player.hasEffect(MobEffects.REGENERATION);
        };
        if (!needed) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) { return TAKES; }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return kind == Kind.SYRUP ? UseAnim.DRINK : UseAnim.BRUSH; }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!(level instanceof ServerLevel)) return stack;
        switch (kind) {
            case BANDAGE -> who.heal(BANDAGE_HEALS);
            case SYRUP -> cure(who);
            case OINTMENT -> who.addEffect(new MobEffectInstance(MobEffects.REGENERATION, SOOTHES));
        }
        level.playSound(null, who.blockPosition(), kind == Kind.SYRUP ? SoundEvents.HONEY_DRINK : SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.7f, 1f);
        if (who instanceof Player p) p.getCooldowns().addCooldown(this, AGAIN);
        stack.consume(1, who);
        return stack;
    }

    /** Whether something bad is upon them. */
    public static boolean isIll(LivingEntity who) {
        return who.getActiveEffects().stream().anyMatch(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
    }

    public static void cure(LivingEntity who) {
        List.copyOf(who.getActiveEffects()).stream().filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                .forEach(e -> who.removeEffect(e.getEffect()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("busybusiness.remedy." + kind.name().toLowerCase(java.util.Locale.ROOT) + ".tip").withStyle(ChatFormatting.GRAY));
    }
}
