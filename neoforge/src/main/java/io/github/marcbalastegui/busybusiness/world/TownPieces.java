package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** What a {@link TownStructure} is made of: first its ground and streets, and then each block of buildings on its own. */
public final class TownPieces {
    private TownPieces() {}

    /** Fences, eaves and steps go this far over the pavement; the templates begin that much before, and this deep. */
    private static final int OVER = 3, DEEP = 3;
    /** The slopes at the edge of the village come no further than this. */
    private static final int SKIRT = TownGround.MOST_SLOPE;
    /** How deep a gap under the village is filled. */
    private static final int FILL = 40;
    /** The highest a building may have a garden over the ground. */
    private static final int HIGH = 40;
    private static final int QUIET = 2 | 16;

    /** The ground, levelled where a block goes and sloped round it, and the streets with their lamps and trees. */
    public static final class Ground extends StructurePiece {
        /** Null if the datapack does not have its layout any more. */
        final TownGround town;
        private final CompoundTag saved;
        private final AtomicBoolean told = new AtomicBoolean();

        Ground(TownGround town) {
            super(ModContent.TOWN_GROUND.get(), 0, around(town));
            this.town = town;
            saved = new CompoundTag();
            saved.putString("layout", town.id().toString());
            if (town.culture() != null) saved.putString("culture", town.culture());
            saved.putInt("turn", town.turn());
            saved.putInt("x", town.x());
            saved.putInt("z", town.z());
            saved.putIntArray("levels", town.levels());
        }

        public Ground(StructurePieceSerializationContext context, CompoundTag tag) {
            super(ModContent.TOWN_GROUND.get(), tag);
            saved = tag.getCompound("town");
            TownGround t = TownGround.at(ResourceLocation.parse(saved.getString("layout")),
                    saved.contains("culture") ? saved.getString("culture") : null, saved.getInt("turn"), saved.getInt("x"), saved.getInt("z"));
            int[] levels = saved.getIntArray("levels");
            if (t != null && t.levels().length == levels.length) System.arraycopy(levels, 0, t.levels(), 0, levels.length);
            else t = null;
            town = t;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) { tag.put("town", saved); }

        private static BoundingBox around(TownGround t) {
            int x0 = Integer.MAX_VALUE, z0 = x0, x1 = Integer.MIN_VALUE, z1 = x1, low = x0, high = x1;
            for (TownGround.Rect r : t.rects()) {
                x0 = Math.min(x0, r.x());
                z0 = Math.min(z0, r.z());
                x1 = Math.max(x1, r.x() + r.w() - 1);
                z1 = Math.max(z1, r.z() + r.d() - 1);
            }
            for (int l : t.levels()) {
                low = Math.min(low, l);
                high = Math.max(high, l);
            }
            return new BoundingBox(x0 - SKIRT, low - SKIRT, z0 - SKIRT, x1 + SKIRT, high + SKIRT, z1 + SKIRT);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                                BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            if (town == null) return;
            if (told.compareAndSet(false, true)) TownStructure.found(level.getLevel(), town);
            int x0 = Math.max(box.minX(), boundingBox.minX()), x1 = Math.min(box.maxX(), boundingBox.maxX());
            int z0 = Math.max(box.minZ(), boundingBox.minZ()), z1 = Math.min(box.maxZ(), boundingBox.maxZ());
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) column(level, x, z);
            for (int x = x0 - 3; x <= x1 + 3; x++) {
                for (int z = z0 - 3; z <= z1 + 3; z++) {
                    char c = town.cell(x, z);
                    if (c == 'T' && !town.isBeforeTheTemple(x, z)) tree(level, box, new BlockPos(x, town.height(x, z), z));
                    else if (c == 'L' && box.isInside(x, box.minY(), z)) lamp(level, new BlockPos(x, town.height(x, z), z));
                }
            }
        }

        private void column(WorldGenLevel level, int x, int z) {
            char c = town.cell(x, z);
            int out = town.outside(x, z), natural = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            boolean street = TownGround.LAID.indexOf(c) >= 0, built = out <= 0 || street;
            if (!built && town.far(x, z) >= town.slope(x, z)) {
                if (c == 'p') path(level, new BlockPos(x, natural - 1, z));
                return;
            }
            int height = town.height(x, z), want = built ? height : town.blend(x, z, natural);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, natural - 1, z);
            BlockState top = level.getBlockState(at);
            boolean isWest = "west".equals(town.culture()); // green or red, the slopes round it are of the land it stands on
            if (!built && natural >= want && !top.getFluidState().isEmpty()) return; // a pond by the village stays
            if (built || want != natural) {
                for (int y = natural + 1; y >= want; y--) level.setBlock(at.setY(y), Blocks.AIR.defaultBlockState(), QUIET);
                for (int k = 1; k <= FILL; k++) {
                    BlockState s = level.getBlockState(at.setY(want - k));
                    boolean solid = !s.canBeReplaced() && s.getFluidState().isEmpty();
                    if (k > 3 && solid) break;
                    if (k == 1) level.setBlock(at, !built && (top.is(BlockTags.SAND) || isWest && !top.canBeReplaced() && top.getFluidState().isEmpty()) ? top : built ? lawn(at) : of(Blocks.GRASS_BLOCK, at), QUIET);
                    else if (!solid || k == 2 && s.is(Blocks.GRASS_BLOCK)) level.setBlock(at, of(Blocks.DIRT, at), QUIET);
                }
            }
            if (c == 'p') path(level, at.setY(want - 1));
            if (!street) return;
            RandomSource r = RandomSource.create(net.minecraft.util.Mth.getSeed(x, 0, z));
            boolean worn = town.isWorn(x, z);
            BlockState floor = worn ? lawn(at) : c == 's' ? (r.nextInt(5) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH).defaultBlockState()
                    : c == 'T' || c == 'g' || c == 'h' ? lawn(at) : (out == 3 ? Blocks.STONE_BRICKS : Blocks.STONE).defaultBlockState();
            level.setBlock(at.setY(want - 1), town.palette().swap(floor, at), QUIET);
            if (c == 'h') { // the hedge round an estate, too high to jump
                BlockState leaves = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                for (int k = 0; k < 2; k++) level.setBlock(at.setY(want + k), leaves, QUIET);
            }
            if (c != 's' && c != 'w' || worn) return;
            for (Direction d : Direction.Plane.HORIZONTAL) { // up to the next level, a stair
                int nx = x + d.getStepX(), nz = z + d.getStepZ();
                if (town.cell(nx, nz) == '.' || town.outside(nx, nz) <= 0 || town.height(nx, nz) <= want) continue;
                if (c == 's') level.setBlock(at.setY(want - 1), of(Blocks.COBBLESTONE, at), QUIET);
                level.setBlock(at.setY(want), of(Blocks.COBBLESTONE_STAIRS, at).setValue(StairBlock.FACING, d), QUIET);
                break;
            }
        }

        /** This block, or what the village has instead where it is. */
        private BlockState of(net.minecraft.world.level.block.Block block, BlockPos at) {
            return town.palette().swap(block.defaultBlockState(), at);
        }

        /** The ground of the village where nothing is built, while the world is being made. */
        private BlockState lawn(BlockPos at) { return town.palette().early(of(Blocks.GRASS_BLOCK, at)); }

        private void path(WorldGenLevel level, BlockPos at) {
            BlockState s = level.getBlockState(at);
            if (s.is(of(Blocks.GRASS_BLOCK, at).getBlock()) || town.palette().isHeld(s)) level.setBlock(at, of(Blocks.DIRT_PATH, at), QUIET);
        }

        /** The wild plants of this chunk have grown: the ground of the village that waited for them is itself again. */
        void release(LevelChunk chunk) {
            if (town == null) return;
            TownPalette palette = town.palette();
            int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                LevelChunkSection section = chunk.getSection(i);
                int low = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                if (low + 15 < boundingBox.minY() || low > boundingBox.maxY() + HIGH || !section.maybeHas(palette::isHeld)) continue;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (town.outside(x0 + x, z0 + z) > OVER && TownGround.LAID.indexOf(town.cell(x0 + x, z0 + z)) < 0) continue;
                        int from = town.height(x0 + x, z0 + z) - DEEP;
                        for (int y = Math.max(0, from - low); y < 16; y++) {
                            BlockState s = section.getBlockState(x, y, z);
                            if (!palette.isHeld(s)) continue;
                            BlockState now = palette.released(s);
                            if (now.hasProperty(BlockStateProperties.SNOWY)) {
                                BlockState over = chunk.getBlockState(new BlockPos(x0 + x, low + y + 1, z0 + z));
                                now = now.setValue(BlockStateProperties.SNOWY, over.is(BlockTags.SNOW));
                            }
                            section.setBlockState(x, y, z, now, false);
                            chunk.setUnsaved(true);
                        }
                    }
                }
            }
        }

        private void lamp(WorldGenLevel level, BlockPos at) {
            level.setBlock(at, of(Blocks.STONE_BRICK_WALL, at), QUIET);
            level.setBlock(at.above(), of(Blocks.OAK_FENCE, at), QUIET);
            level.setBlock(at.above(2), of(Blocks.OAK_FENCE, at), QUIET);
            level.setBlock(at.above(3), Blocks.LANTERN.defaultBlockState(), QUIET);
        }

        /** Seven leaves across, hanging at the ends: how far from the trunk, how much lower. */
        private static final int[][] FRONDS = {{0, 0, 0}, {1, 0, 0}, {2, 0, 0}, {3, 0, 1}, {1, 1, 0}, {2, 2, 1}};

        private void palm(WorldGenLevel level, BoundingBox box, BlockPos at) {
            int tall = 5 + RandomSource.create(net.minecraft.util.Mth.getSeed(at)).nextInt(3);
            BlockState leaves = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int[] f : FRONDS) {
                for (Rotation r : Rotation.values()) {
                    BlockPos p = at.offset(new BlockPos(f[0], tall - f[2], f[1]).rotate(r));
                    if (box.isInside(p) && level.isEmptyBlock(p)) level.setBlock(p, leaves, QUIET);
                }
            }
            if (!box.isInside(at)) return;
            for (int k = 0; k < tall; k++) level.setBlock(at.above(k), Blocks.JUNGLE_LOG.defaultBlockState(), QUIET);
        }

        private void tree(WorldGenLevel level, BoundingBox box, BlockPos at) {
            if (town.palette().hasPalms()) {
                palm(level, box, at);
                return;
            }
            int tall = 5;
            RandomSource r = RandomSource.create(net.minecraft.util.Mth.getSeed(at));
            BlockState leaves = town.palette().swap(Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), at, true);
            for (int k = tall - 2; k <= tall + 1; k++) {
                int wide = k >= tall ? 1 : 2;
                for (int a = -wide; a <= wide; a++) {
                    for (int b = -wide; b <= wide; b++) {
                        boolean corner = Math.abs(a) == wide && Math.abs(b) == wide && (wide == 2 || r.nextBoolean());
                        BlockPos p = at.offset(a, k, b);
                        if (!corner && box.isInside(p) && level.isEmptyBlock(p)) level.setBlock(p, leaves, QUIET);
                    }
                }
            }
            if (!box.isInside(at)) return;
            for (int k = 0; k < tall; k++) level.setBlock(at.above(k), town.palette().swap(Blocks.OAK_LOG.defaultBlockState(), at, true), QUIET);
        }
    }

    /** Puts the materials of the biome instead of those the buildings are drawn with. Never saved: it goes with the piece. */
    private static final class Materials extends StructureProcessor {
        private final TownPalette palette;
        private final java.util.Set<BlockPos> trees;

        Materials(TownPalette palette, TownLayout.Blk block) {
            this.palette = palette;
            trees = block == null ? java.util.Set.of() : block.trees();
        }

        @Override
        public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                StructureTemplate.StructureBlockInfo drawn, StructureTemplate.StructureBlockInfo placed, StructurePlaceSettings settings) {
            BlockState was = placed.state(), now = palette.early(palette.swap(was, placed.pos(),
                    trees.contains(drawn.pos()) || was.getBlock() instanceof LeavesBlock));
            return now == was ? placed : new StructureTemplate.StructureBlockInfo(placed.pos(), now, placed.nbt());
        }

        @Override
        protected StructureProcessorType<?> getType() { return StructureProcessorType.NOP; }
    }

    /** A block of buildings, from its template, and the people who live there. */
    public static final class Block extends StructurePiece {
        private final String name;
        /** The kind of village it is in; null if nobody says. */
        private final String culture;
        /** The corner of its ground, at the height of the first air. */
        private final BlockPos corner;
        private final int turn;
        private final StructureTemplate template;

        Block(StructureTemplateManager templates, TownGround town, int i) {
            this(templates, town.layout().blocks().get(i).name(), town.culture(),
                    new BlockPos(town.rects().get(i).x(), town.levels()[i], town.rects().get(i).z()), town.blockTurn(i));
        }

        private Block(StructureTemplateManager templates, String name, String culture, BlockPos corner, int turn) {
            super(ModContent.TOWN_BLOCK.get(), 0, boxOf(templates.getOrCreate(template(name)), corner, turn));
            this.name = name;
            this.culture = culture;
            this.corner = corner;
            this.turn = turn;
            template = templates.getOrCreate(template(name));
        }

        public Block(StructurePieceSerializationContext context, CompoundTag tag) {
            super(ModContent.TOWN_BLOCK.get(), tag);
            name = tag.getString("name");
            culture = tag.contains("culture") ? tag.getString("culture") : null;
            corner = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
            turn = tag.getInt("turn") & 3;
            template = context.structureTemplateManager().getOrCreate(template(name));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("name", name);
            if (culture != null) tag.putString("culture", culture);
            tag.putInt("x", corner.getX());
            tag.putInt("y", corner.getY());
            tag.putInt("z", corner.getZ());
            tag.putInt("turn", turn);
        }

        private static ResourceLocation template(String name) {
            return ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town/" + name);
        }

        private static BoundingBox boxOf(StructureTemplate t, BlockPos corner, int turn) {
            var size = t.getSize(Rotation.values()[turn]);
            return BoundingBox.fromCorners(corner.offset(-OVER, -DEEP, -OVER),
                    corner.offset(size.getX() - 1 - OVER, size.getY() - 1 - DEEP, size.getZ() - 1 - OVER));
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                                BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            Rotation rotation = Rotation.values()[turn];
            BlockPos from = template.getZeroPositionWithTransform(corner.offset(-OVER, -DEEP, -OVER), net.minecraft.world.level.block.Mirror.NONE, rotation);
            TownLayout.Blk b = TownLayout.blk(name);
            template.placeInWorld(level, from, from, new StructurePlaceSettings().addProcessor(new Materials(TownPalette.of(culture), b))
                    .setRotation(rotation).setBoundingBox(box)
                    .setKnownShape(true).setIgnoreEntities(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING), random, QUIET);
            if (b == null) return;
            Town.Place place = new Town.Place(new BlockPos(turn == 1 || turn == 2 ? corner.getX() + b.width(turn) - 1 : corner.getX(),
                    corner.getY(), turn >= 2 ? corner.getZ() + b.depth(turn) - 1 : corner.getZ()), rotation);
            for (int[] h : b.houses()) {
                BoundingBox house = BoundingBox.fromCorners(place.at(h[0], h[1], h[2]), place.at(h[3], h[4], h[5]));
                if (!house.intersects(box)) continue;
                for (BlockPos p : BlockPos.betweenClosed(Math.max(house.minX(), box.minX()), house.minY(), Math.max(house.minZ(), box.minZ()),
                        Math.min(house.maxX(), box.maxX()), house.maxY(), Math.min(house.maxZ(), box.maxZ()))) {
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD
                            && TownStructure.bornHere(RandomSource.create(net.minecraft.util.Mth.getSeed(p) ^ level.getSeed()))) {
                        born(level, EntityType.VILLAGER, p, 0.6);
                    }
                }
            }
            if (b.bell() == null) return;
            BlockPos bell = place.at(b.bell()[0], 0, b.bell()[2] + 4);
            if (box.isInside(bell) && !"tribe".equals(culture)) born(level, EntityType.IRON_GOLEM, bell, 0);
        }

        private static void born(WorldGenLevel level, EntityType<? extends Mob> type, BlockPos at, double up) {
            Mob m = type.create(level.getLevel());
            if (m == null) return;
            m.moveTo(at.getX() + 0.5, at.getY() + up, at.getZ() + 0.5, 0, 0);
            m.setPersistenceRequired();
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
            if (m instanceof net.minecraft.world.entity.npc.Villager mc) mc.setVillagerData(mc.getVillagerData().setType(Neighbours.looks(level.getBiome(at))));
            level.addFreshEntityWithPassengers(m);
        }
    }
}
