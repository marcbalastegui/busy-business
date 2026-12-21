package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.List;

/**
 * A child in their parent's bed is drawn beside them, one to each side: Minecraft puts everybody in the middle of the
 * bed. Only drawn there; for the server they are both in the same place.
 */
public final class ChildInBed {
    private ChildInBed() {}

    private static final float ASIDE = 0.34f, UP = 0.04f;

    public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        if (!(event.getEntity() instanceof Villager child) || !child.isBaby() || !child.isSleeping()) return;
        BlockPos bed = child.getSleepingPos().orElse(null);
        Direction way = child.getBedOrientation();
        if (bed == null || way == null) return;
        List<Villager> there = child.level().getEntitiesOfClass(Villager.class, new AABB(bed).inflate(1),
                x -> x.getSleepingPos().filter(bed::equals).isPresent());
        if (there.stream().allMatch(Villager::isBaby)) return;
        long before = there.stream().filter(x -> x.isBaby() && x.getId() < child.getId()).count();
        Direction side = before % 2 == 0 ? way.getClockWise() : way.getCounterClockWise();
        event.getPoseStack().translate(side.getStepX() * ASIDE, UP, side.getStepZ() * ASIDE);
    }
}
