package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.marcbalastegui.busybusiness.world.TownStructure;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import org.spongepowered.asm.mixin.Mixin;

/** No lake of lava opens in one of our villages, nor at its door (Marc, 25 Dec). */
@Mixin(LakeFeature.class)
public abstract class LakeMixin {
    @WrapMethod(method = "place")
    private boolean busybusiness$notInATown(FeaturePlaceContext<LakeFeature.Configuration> context, Operation<Boolean> original) {
        return !TownStructure.isAbout(context.level(), context.origin()) && original.call(context);
    }
}
