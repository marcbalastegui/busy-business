package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Optional;
import java.util.function.IntConsumer;

/**
 * An offer for emeralds whose seller also takes fake ones (DESIGN.md 6, paso 8), if the player puts them in the
 * payment slot by hand: clicking on the offer still moves only good ones. Only the server knows.
 */
final class EmeraldOffer extends MerchantOffer {
    private final IntConsumer onFakes;

    EmeraldOffer(ItemCost emeralds, Optional<ItemCost> other, ItemStack result, int maxUses, IntConsumer onFakes) {
        super(emeralds, other, result, maxUses, 0, 0f);
        this.onFakes = onFakes;
    }

    private boolean withFakes(ItemStack a, ItemStack b) {
        if (!a.is(ModContent.FAKE_EMERALD.get()) || a.getCount() < getCostA().getCount()) return false;
        Optional<ItemCost> other = getItemCostB();
        return other.isEmpty() ? b.isEmpty() : other.get().test(b) && b.getCount() >= other.get().count();
    }

    @Override
    public boolean satisfiedBy(ItemStack a, ItemStack b) { return super.satisfiedBy(a, b) || withFakes(a, b); }

    @Override
    public boolean take(ItemStack a, ItemStack b) {
        boolean fakes = withFakes(a, b);
        int units = getCostA().getCount();
        if (!super.take(a, b)) return false; // which asks satisfiedBy above
        if (fakes) onFakes.accept(units);
        return true;
    }
}
