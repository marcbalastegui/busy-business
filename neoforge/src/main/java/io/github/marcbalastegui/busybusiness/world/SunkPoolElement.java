package io.github.marcbalastegui.busybusiness.world;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;
import java.util.Optional;

/**
 * A village building whose lowest layers are dug into the ground (the quarry and its pit, DESIGN.md 5). The streets
 * claim the ground of the house plots, so a piece that reached into it would never be placed: this one claims only
 * what is above the ground, and puts its template {@code sink} blocks lower.
 */
public final class SunkPoolElement extends SinglePoolElement {
    public static final MapCodec<SunkPoolElement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            templateCodec(), processorsCodec(), projectionCodec(), overrideLiquidSettingsCodec(),
            Codec.INT.fieldOf("sink").forGetter((SunkPoolElement e) -> e.sink)).apply(i, SunkPoolElement::new));

    private final int sink;

    private SunkPoolElement(Either<ResourceLocation, StructureTemplate> template, Holder<StructureProcessorList> processors,
                            StructureTemplatePool.Projection projection, Optional<LiquidSettings> liquids, int sink) {
        super(template, processors, projection, liquids);
        this.sink = sink;
    }

    /** @param sink how many of the template's layers go under the ground */
    public static SunkPoolElement of(ResourceLocation template, int sink) {
        return new SunkPoolElement(Either.left(template), Holder.direct(new StructureProcessorList(List.of())),
                StructureTemplatePool.Projection.RIGID, Optional.empty(), sink);
    }

    @Override
    public StructurePoolElementType<?> getType() { return ModContent.SUNK_PIECE.get(); }

    @Override
    public List<StructureTemplate.StructureBlockInfo> getShuffledJigsawBlocks(StructureTemplateManager templates,
            BlockPos pos, Rotation rotation, RandomSource random) {
        return super.getShuffledJigsawBlocks(templates, pos.below(sink), rotation, random);
    }

    @Override
    public BoundingBox getBoundingBox(StructureTemplateManager templates, BlockPos pos, Rotation rotation) {
        BoundingBox whole = super.getBoundingBox(templates, pos.below(sink), rotation);
        return new BoundingBox(whole.minX(), whole.minY() + sink, whole.minZ(), whole.maxX(), whole.maxY(), whole.maxZ());
    }

    @Override
    public boolean place(StructureTemplateManager templates, WorldGenLevel level, StructureManager structures,
            ChunkGenerator generator, BlockPos offset, BlockPos pos, Rotation rotation, BoundingBox box,
            RandomSource random, LiquidSettings liquids, boolean keepJigsaws) {
        return super.place(templates, level, structures, generator, offset.below(sink), pos.below(sink), rotation, box,
                random, liquids, keepJigsaws);
    }
}
