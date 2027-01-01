package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.marcbalastegui.busybusiness.world.TownStructure;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.VinesFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;

/** The jungle's vines do not take hold of what is built in our villages: one hung from a drum, in mid-air (Marc, 1 Jan). */
@Mixin(VinesFeature.class)
public abstract class VinesMixin {
    @WrapMethod(method = "place")
    private boolean busybusiness$notInATown(FeaturePlaceContext<NoneFeatureConfiguration> context, Operation<Boolean> original) {
        return !TownStructure.isAbout(context.level(), context.origin()) && original.call(context);
    }
}
