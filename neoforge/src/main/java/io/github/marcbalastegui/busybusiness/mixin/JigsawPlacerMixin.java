package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.marcbalastegui.busybusiness.world.Kiosk;
import io.github.marcbalastegui.busybusiness.world.OfficeBuilding;
import io.github.marcbalastegui.busybusiness.world.ProducerBuildings;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * One village office per village (DESIGN.md 4.11). When a village picks what goes on a house plot, the office is
 * tried first until it has been placed (so it stands near the square), and after that it is never offered again.
 * In a big village, the producers' buildings are tried next (DESIGN.md 5, {@link StructureMixin}), and then, in some
 * villages, the kiosk.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement$Placer")
public abstract class JigsawPlacerMixin {
    @Shadow
    @Final
    private List<? super PoolElementStructurePiece> pieces;

    @ModifyExpressionValue(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool;getShuffledTemplates(Lnet/minecraft/util/RandomSource;)Ljava/util/List;"))
    private List<StructurePoolElement> busybusiness$oneOffice(List<StructurePoolElement> shuffled) {
        if (!shuffled.contains(OfficeBuilding.ELEMENT)) return shuffled;
        boolean placed = pieces.stream().anyMatch(p -> p instanceof PoolElementStructurePiece piece
                && OfficeBuilding.isOffice(piece.getElement()));
        List<StructurePoolElement> out = new ArrayList<>(shuffled.size());
        if (!placed) out.add(OfficeBuilding.ELEMENT);
        out.addAll(ProducerBuildings.toTry(pieces));
        out.addAll(Kiosk.toTry(pieces));
        for (StructurePoolElement e : shuffled) {
            if (!OfficeBuilding.isOffice(e)) out.add(e);
        }
        return out;
    }
}
