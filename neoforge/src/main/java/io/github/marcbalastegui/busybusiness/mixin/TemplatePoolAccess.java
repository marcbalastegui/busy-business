package io.github.marcbalastegui.busybusiness.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the mod add the village office to the vanilla house pools (their list of pieces is private). */
@Mixin(StructureTemplatePool.class)
public interface TemplatePoolAccess {
    @Accessor("templates")
    ObjectArrayList<StructurePoolElement> busybusiness$templates();
}
