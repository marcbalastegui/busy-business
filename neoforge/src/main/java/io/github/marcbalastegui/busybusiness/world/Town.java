package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Grave;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.tags.BlockTags;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The village's own town hall in the game (DESIGN.md 6, "El ayuntamiento propio"):
 * <ul>
 *   <li>the building on the square, near the bell, where the mayor moves with the desk, a lectern with the chronicle
 *   and the calendar on the wall outside;</li>
 *   <li>the calendar by the world's days, the market day and the holidays, told at dawn to whoever is in the village;</li>
 *   <li>the chronicle as a book, which the mayor and the lectern give and which writes itself afresh when opened;</li>
 *   <li>the cemetery, a fenced piece of ground off the square with a gravestone for each of the last dead;</li>
 *   <li>the campfire by the bell, where the villagers gather at dusk and the player who is there is thought better of.</li>
 * </ul>
 * Everything is built by the mod in plain blocks (the simple version: a template can replace it later).
 */
public final class Town {
    private Town() {}

    /** Where the village's own buildings stand: null while it has none. Saved with the village. */
    public static final class Places {
        Place hall, cemetery, cell, temple, tavern, creepy, track;
        /** The stable of the west, with its {@link Farrier}. */
        Place stable;
        /** How far from its bell the village reaches, if it was laid out in blocks ({@link TownPlan}); if not, 0. */
        int radius;
        /** What the last storm took, to be put back ({@link Wreckage}); and the plants under the water now. */
        final Map<BlockPos, BlockState> broken = new java.util.LinkedHashMap<>(), drowned = new HashMap<>();
        /** Whether its barrels are known to be nobody's work block (not saved: looked at once each time). */
        boolean casks;
        /** Its houses, and the land where the village puts up nothing else, if it was laid out in blocks. */
        final List<BoundingBox> houses = new ArrayList<>(), land = new ArrayList<>();
        /** What is put in the square for the night of a feast, to take it away ({@link Feasts}). */
        final List<BlockPos> feastBlocks = new ArrayList<>();
        /** The date of the last horse race, and the players who ran it ({@link HorseRace}). */
        int raceDay = Integer.MIN_VALUE;
        final Set<UUID> raced = new HashSet<>();
        /** The date the track was last tried (not saved). */
        int trackTried = Integer.MIN_VALUE;
        BlockPos fire;
        /** Whether the mayor has been moved to the town hall's desk (or brought, if the village had none). */
        boolean mayorMoved;
        /**
         * Whether the town hall is the big one, with the mayor's room at the back (Marc, 18 Dec). Those built before
         * stay as they were: small, and the mayor sleeps at home.
         */
        boolean bigHall;
        /** Whether the benches round the fire are put (Marc, 18 Dec). */
        boolean benches;
        /** Which of the tavern's furniture it has (24 Dec): the stools and the board, 1; the beerman's stool, 2; the four round the cards, 3. Older ones get it once. */
        int tavernFurnished;
        static final int TAVERN_FURNITURE = 3;
        /** The last day the cards were played in the saloon ({@link CardGame}): once a night. */
        int cardsDay = -1;
        /** The bed the beerman has in a house of the village ({@link BeermanHome}), or null. */
        BlockPos beermanBed;
        /** How many of the dead have been buried, and have their stone; the rest wait for the priest ({@link Rites}). -1: not known yet. */
        int buried = -1;
        /** Whether its buildings have been given the doors they lacked (those put up before 18 Dec). */
        boolean doors;
        /** Whether the mayor's bed is theirs already (not saved: looked at again after loading). */
        boolean mayorHomed;

        int hallW() { return bigHall ? BIG_HALL_W : HALL_W; }

        int hallD() { return bigHall ? BIG_HALL_D : HALL_D; }

        /** The head of the mayor's bed, in the big town hall. */
        BlockPos mayorBed() { return hall.spot("bed", BIG_HALL_W - 2, 0, BEDROOM_ROW); }

        /** Outside the town hall's door; and what stands before it: the election board and the calendar. */
        BlockPos hallDoor() { return hall.spot("door", hallW() / 2, 0, -1); }

        BlockPos board() { return hall.spot("board", 1, 0, -1); }

        BlockPos calendar() { return hall.spot("calendar", hallW() - 2, 1, -1); }

        /** The village's grocery and its eating house ({@link Premises}), and whether this one has ever opened. */
        Place grocery, eatery;
        /** Where its golems wait for a flood to pass ({@link Refuge}), and the day it was last tried (not saved). */
        Place refuge;
        /** The hospital ({@link Infirmary}), or null. */
        Place hospital;
        int refugeTried = Integer.MIN_VALUE;
        boolean eateryOpened;
        /** The day each was last tried, and the day somebody was last asked to keep the eating house (not saved). */
        int groceryTried = Integer.MIN_VALUE, premisesTried = Integer.MIN_VALUE, eateryAsked = Integer.MIN_VALUE;

        /** Whether this block is of one of the two. */
        boolean isPremises(BlockPos pos) {
            return grocery != null && Premises.box(grocery, true).isInside(pos) || eatery != null && Premises.box(eatery, false).isInside(pos);
        }

        /** The day the buildings were last tried, not to try every few seconds without room (not saved). */
        long tried = -1;
        /** What the calendar sign and the gravestones show now (not saved: they are written again after loading). */
        int calendarShown = Integer.MIN_VALUE, gravesShown = -1;

        public boolean hasHall() { return hall != null; }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            if (hall != null) t.put("hall", hall.save());
            if (cemetery != null) t.put("cemetery", cemetery.save());
            if (fire != null) t.putLong("fire", fire.asLong());
            if (cell != null) t.put("cell", cell.save());
            if (temple != null) t.put("temple", temple.save());
            if (tavern != null) t.put("tavern", tavern.save());
            if (stable != null) t.put("stable", stable.save());
            if (creepy != null) t.put("creepy", creepy.save());
            if (track != null) t.put("track", track.save());
            if (grocery != null) t.put("grocery", grocery.save());
            if (eatery != null) t.put("eatery", eatery.save());
            if (refuge != null) t.put("refuge", refuge.save());
            t.putBoolean("eateryOpened", eateryOpened);
            if (!feastBlocks.isEmpty()) t.putLongArray("feastBlocks", feastBlocks.stream().map(BlockPos::asLong).toList());
            t.putInt("raceDay", raceDay);
            if (!raced.isEmpty()) t.putString("raced", String.join(",", raced.stream().map(UUID::toString).toList()));
            if (radius > 0) t.putInt("radius", radius);
            if (!houses.isEmpty()) t.putIntArray("houses", numbers(houses));
            if (!land.isEmpty()) t.putIntArray("land", numbers(land));
            t.putBoolean("mayorMoved", mayorMoved);
            t.putBoolean("bigHall", bigHall);
            t.putBoolean("benchesLaid", benches);
            t.putInt("tavernFurnished", tavernFurnished);
            t.putInt("cardsDay", cardsDay);
            if (beermanBed != null) t.putLong("beermanBed", beermanBed.asLong());
            t.putBoolean("doors", doors);
            t.putInt("buried", buried);
            if (!broken.isEmpty()) t.put("broken", Wreckage.save(broken));
            if (!drowned.isEmpty()) t.put("drowned", Wreckage.save(drowned));
            return t;
        }

        void load(CompoundTag t) {
            if (t.contains("hall")) hall = Place.load(t.getCompound("hall"));
            if (t.contains("cemetery")) cemetery = Place.load(t.getCompound("cemetery"));
            if (t.contains("fire")) fire = BlockPos.of(t.getLong("fire"));
            if (t.contains("cell")) cell = Place.load(t.getCompound("cell"));
            if (t.contains("temple")) temple = Place.load(t.getCompound("temple"));
            if (t.contains("tavern")) tavern = Place.load(t.getCompound("tavern"));
            if (t.contains("stable")) stable = Place.load(t.getCompound("stable"));
            if (t.contains("creepy")) creepy = Place.load(t.getCompound("creepy"));
            if (t.contains("track")) track = Place.load(t.getCompound("track"));
            if (t.contains("grocery")) grocery = Place.load(t.getCompound("grocery"));
            if (t.contains("eatery")) eatery = Place.load(t.getCompound("eatery"));
            if (t.contains("refuge")) refuge = Place.load(t.getCompound("refuge"));
            eateryOpened = t.getBoolean("eateryOpened");
            for (long at : t.getLongArray("feastBlocks")) feastBlocks.add(BlockPos.of(at));
            if (t.contains("raceDay")) raceDay = t.getInt("raceDay");
            for (String id : t.getString("raced").split(",")) if (!id.isEmpty()) raced.add(UUID.fromString(id));
            radius = t.getInt("radius");
            boxes(t.getIntArray("houses"), houses);
            boxes(t.getIntArray("land"), land);
            mayorMoved = t.getBoolean("mayorMoved");
            bigHall = t.getBoolean("bigHall");
            benches = t.getBoolean("benchesLaid");
            tavernFurnished = t.getInt("tavernFurnished");
            if (t.contains("cardsDay")) cardsDay = t.getInt("cardsDay");
            if (t.contains("beermanBed")) beermanBed = BlockPos.of(t.getLong("beermanBed"));
            doors = t.getBoolean("doors");
            if (t.contains("buried")) buried = t.getInt("buried");
            Wreckage.load(t.getList("broken", 10), broken);
            Wreckage.load(t.getList("drowned", 10), drowned);
        }

        private static List<Integer> numbers(List<BoundingBox> boxes) {
            List<Integer> out = new ArrayList<>();
            for (BoundingBox b : boxes) out.addAll(List.of(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()));
            return out;
        }

        private static void boxes(int[] n, List<BoundingBox> out) {
            for (int i = 0; i + 5 < n.length; i += 6) out.add(new BoundingBox(n[i], n[i + 1], n[i + 2], n[i + 3], n[i + 4], n[i + 5]));
        }

        boolean isEmpty() { return broken.isEmpty() && drowned.isEmpty() && radius == 0 && hall == null && cemetery == null && fire == null && cell == null && temple == null && tavern == null
                && creepy == null && track == null && grocery == null && eatery == null && refuge == null; }

        /** Whether this block is of the creepy man's house, its cellar included. */
        public boolean isCreepy(BlockPos pos) { return creepy != null && CreepyMan.box(creepy).isInside(pos); }

        public boolean hasTavern() { return tavern != null; }

        public boolean hasStable() { return stable != null; }

        /** Where the beerman waits on his customers: behind the bar; in the mod's own tavern, at the open end of it. */
        public BlockPos barSpot() { return tavern.spot("barman", 1, 0, TAVERN_D - 3); }

        public Direction barLooks() { return tavern.facing("barman", Direction.NORTH); }

        /** Where the beerman sits to play: at the table by the door. */
        public BlockPos beermanSpot() { return tavern.spot("beerman", TAVERN_W / 2, 0, 2); }

        /** Which way he looks at his table. */
        Direction beermanLooks() { return tavern.facing("beerman", Direction.NORTH); }

        public BlockPos tavernDoor() { return tavern.spot("door", TAVERN_W / 2, 0, 0); }

        public BlockPos minstrelSpot() { return tavern.spot("minstrel", TAVERN_W / 2 + 1, 0, 1); }

        /** What the minstrel looks at. */
        BlockPos tavernMiddle() { return tavern.spot("middle", TAVERN_W / 2, 0, TAVERN_D / 2); }

        /** The table the dice are thrown on: its post. */
        BlockPos diceTable() { return tavern.spot("dice", 1, 0, 2); }

        public BlockPos dartboard() { return tavern.spot("board", TAVERN_W - 1, 1, TAVERN_D - 4); }

        /** Where the beerman throws his darts from. */
        BlockPos dartsLine() { return tavern.spot("line", 2, 0, TAVERN_D - 4); }

        /** Where the regulars drink: the stools and, in a tavern somebody designed, the bar. */
        public List<TavernLife.Place> tavernPlaces() {
            List<TavernLife.Place> out = new ArrayList<>();
            TownDesign d = tavern.design();
            if (d == null) {
                for (int a : new int[] {1, TAVERN_W - 2}) {
                    out.add(new TavernLife.Place(tavern.at(a, 0, 1), tavern.rotation.rotate(Direction.SOUTH), true, a));
                    out.add(new TavernLife.Place(tavern.at(a, 0, 3), tavern.rotation.rotate(Direction.NORTH), true, a));
                }
                return out;
            }
            // Two to a table, one after the other: seat0 and seat1, seat2 and seat3...
            for (int i = 0; d.spots().containsKey("seat" + i); i++) {
                out.add(new TavernLife.Place(tavern.spot("seat" + i, 0, 0, 0), tavern.facing("seat" + i, Direction.NORTH), true, i / 2));
            }
            for (int i = 0; d.spots().containsKey("bar" + i); i++) {
                out.add(new TavernLife.Place(tavern.spot("bar" + i, 0, 0, 0), tavern.facing("bar" + i, Direction.SOUTH), false, 100 + i / 2));
            }
            return out;
        }

        /** The stool across the beerman's table, left for players; the mod's own tavern has none. */
        Optional<TavernLife.Place> guestStool() {
            TownDesign d = tavern.design();
            return d == null || !d.spots().containsKey("guest") ? Optional.empty()
                    : Optional.of(new TavernLife.Place(tavern.spot("guest", 0, 0, 0), tavern.facing("guest", Direction.WEST), true, -1));
        }

        /** The table of the card game; only the saloon of the west has one. */
        Optional<CardGame.Seats> cardSeats() {
            TownDesign d = tavern == null ? null : tavern.design();
            if (d == null || !d.spots().containsKey("card0")) return Optional.empty();
            List<TavernLife.Place> out = new ArrayList<>();
            for (int i = 0; i < 4; i++) out.add(new TavernLife.Place(tavern.spot("card" + i, 0, 0, 0), tavern.facing("card" + i, Direction.NORTH), true, TavernLife.CARDS));
            return Optional.of(new CardGame.Seats(out, tavern.spot("cards", 0, 0, 0)));
        }

        /** Where one arm wrestles: his table and the stool across, or in the mod's own tavern the two of the first table. */
        Optional<ArmWrestle.Seats> armSeats() {
            if (tavern.design() != null) {
                return guestStool().map(p -> new ArmWrestle.Seats(new TavernLife.Place(beermanSpot(), beermanLooks(), true, -1), p, diceTable()));
            }
            List<TavernLife.Place> places = tavernPlaces();
            return Optional.of(new ArmWrestle.Seats(places.get(1), places.get(0), diceTable()));
        }

        /** The heads of the beds of the tavern; the mod's own has none. */
        List<BlockPos> tavernBeds(ServerLevel level) {
            List<BlockPos> out = new ArrayList<>();
            BoundingBox b = tavern.box(TAVERN_W, TAVERN_H, TAVERN_D);
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                var s = level.getBlockState(p);
                if (s.getBlock() instanceof net.minecraft.world.level.block.BedBlock && !(s.getBlock() instanceof io.github.marcbalastegui.busybusiness.block.MatBlock)
                        && s.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD) out.add(p.immutable());
            }
            return out;
        }

        /** The blocks over the floor of its room. */
        List<BlockPos> tavernFloor() {
            List<BlockPos> out = new ArrayList<>();
            BoundingBox b = tavern.box(TAVERN_W, TAVERN_H, TAVERN_D);
            int y = tavernMiddle().getY();
            for (BlockPos p : BlockPos.betweenClosed(b.minX() + 1, y, b.minZ() + 1, b.maxX() - 1, y, b.maxZ() - 1)) out.add(p.immutable());
            return out;
        }

        BoundingBox tavernBox() { return tavern.box(TAVERN_W, TAVERN_H, TAVERN_D); }

        /** Whether this block is in the tavern. */
        public boolean isTavern(BlockPos pos) { return tavern != null && tavern.box(TAVERN_W, TAVERN_H, TAVERN_D).isInside(pos); }


        boolean isCemetery(BlockPos pos) { return cemetery != null && cemetery.box(CEMETERY_W, 2, CEMETERY_D).isInside(pos); }

        public boolean hasTemple() { return temple != null; }

        /** Where the priest stands: before the altar, facing the door. */
        public BlockPos priestSpot() { return temple.spot("priest", TEMPLE_W / 2, 0, TEMPLE_D - 3); }

        /** Where they stand to pray: behind each pew, the rows nearest to the altar first. */
        public List<BlockPos> pews() {
            List<BlockPos> out = new ArrayList<>();
            if (temple.design() != null) {
                for (int[] p : temple.design().pews()) out.add(temple.at(p[0], p[1], p[2]));
                return out;
            }
            for (int b = TEMPLE_D - 4; b >= 3; b -= 2) {
                for (int a : new int[] {1, 2, TEMPLE_W - 3, TEMPLE_W - 2}) out.add(temple.at(a, 0, b));
            }
            return out;
        }

        public BlockPos templeDoor() { return temple.spot("door", TEMPLE_W / 2, 0, 0); }

        /** Inside the temple, where the chant is heard. */
        public BoundingBox templeInside() {
            if (temple.inside() != null) return temple.inside();
            return BoundingBox.fromCorners(temple.at(1, 0, 1), temple.at(TEMPLE_W - 2, TEMPLE_H - 3, TEMPLE_D - 2));
        }

        public boolean hasCell() { return cell != null; }

        /** Where a prisoner stands, in the middle of the cell. */
        public BlockPos cellInside() { return cell.spot("inside", CELL_W / 2, 0, CELL_D / 2); }

        /** Where they come out: in front of the bars. */
        public BlockPos cellOutside() { return cell.spot("outside", CELL_W / 2, 0, -1); }

        /** Where the commander golem stands: a little way from the door, for it is wider than a block. */
        BlockPos commanderPost() { return cell.spot("commander", CELL_W / 2, 0, -3); }

        /** The cell's door, its lower half. */
        public BlockPos cellDoor() { return cell.spot("door", CELL_W / 2, 0, 0); }

        /** Whether this spot is inside the cell (with a little room for the bars). */
        public boolean inCell(net.minecraft.world.phys.Vec3 at) {
            BoundingBox b = cell.inside() != null ? cell.inside()
                    : BoundingBox.fromCorners(cell.at(1, 0, 1), cell.at(CELL_W - 2, CELL_H - 2, CELL_D - 2));
            return new net.minecraft.world.phys.AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1,
                    b.maxZ() + 1).inflate(0.6).contains(at);
        }

        /** Where the evidence chest stands in the town hall, by the door. */
        public BlockPos evidenceChest() { return hall.spot("evidence", 1, 0, 1); }

        /** The sign inside the cell that takes the bail. */
        public BlockPos bailSign() { return cell.spot("bail", CELL_W / 2, 1, CELL_D - 2); }

        /** Whether this block is of one of its houses, in a village laid out in blocks. */
        boolean isHouse(BlockPos pos) { return houses.stream().anyMatch(b -> b.isInside(pos)); }

        /** One more house, for the game tests. */
        public void addHouse(BlockPos from, BlockPos to) { houses.add(BoundingBox.fromCorners(from, to)); }

        /** Whether this block is part of the village's own buildings (to break it is to break into a house). */
        public boolean isBuilding(BlockPos pos) {
            return hall != null && hall.box(hallW(), HALL_H, hallD()).isInside(pos)
                    || cell != null && cell.box(CELL_W, CELL_H, CELL_D).isInside(pos)
                    || temple != null && temple.box(TEMPLE_W, TEMPLE_H, TEMPLE_D).isInside(pos)
                    || tavern != null && tavern.box(TAVERN_W, TAVERN_H, TAVERN_D).isInside(pos)
                    || isCreepy(pos) || isPremises(pos) || refuge != null && Refuge.box(refuge).isInside(pos)
                    || hospital != null && Infirmary.box(hospital).isInside(pos);
        }

        void taken(List<BoundingBox> out) {
            if (hall != null) out.add(hall.box(hallW(), HALL_H, hallD()));
            if (cemetery != null) out.add(cemetery.box(CEMETERY_W, 2, CEMETERY_D));
            if (cell != null) out.add(cell.box(CELL_W, CELL_H, CELL_D));
            if (temple != null) out.add(temple.box(TEMPLE_W, TEMPLE_H, TEMPLE_D));
            if (tavern != null) out.add(tavern.box(TAVERN_W, TAVERN_H, TAVERN_D));
            if (creepy != null) out.add(CreepyMan.box(creepy));
            if (track != null) out.add(HorseRace.box(track));
            for (Place p : new Place[] {grocery, eatery, refuge, hospital}) {
                if (p == null) continue;
                out.add((p == refuge ? Refuge.box(p) : p == hospital ? Infirmary.box(p) : Premises.box(p, p == grocery)).inflatedBy(1));
                BlockPos door = p.spot("door", 0, 0, 0), street = door.relative(p.rotation.rotate(Direction.NORTH), 1 + BuildingSite.TO_THE_STREET);
                out.add(BoundingBox.fromCorners(door, street).inflatedBy(1)); // the way in
            }
            out.addAll(land);
            if (fire != null) out.add(new BoundingBox(fire).inflatedBy(BENCH_RING));
        }
    }

    /** A building's ground-level corner (a 0, b 0) and how it is turned; b 0 is the front, towards the bell. */
    record Place(BlockPos origin, Rotation rotation, String designId) {
        /** One of the mod's own buildings. */
        Place(BlockPos origin, Rotation rotation) { this(origin, rotation, null); }

        /** What is known of it, if somebody else designed it; null for the mod's own. */
        TownDesign design() { return TownDesign.of(designId); }

        /** Where this is in the design; in the mod's own building, at these coordinates. */
        BlockPos spot(String name, int a, int y, int b) {
            TownDesign d = design();
            int[] s = d == null ? null : d.spots().get(name);
            return s == null ? at(a, y, b) : at(s[0], s[1], s[2]);
        }

        /** Which way what is there looks, in the world; in the mod's own building, this way in its frame. */
        Direction facing(String name, Direction own) {
            TownDesign d = design();
            return rotation.rotate(d == null ? own : d.facing().getOrDefault(name, own));
        }

        /** The room that matters in a design, or null. */
        BoundingBox inside() {
            TownDesign d = design();
            return d == null || d.inside() == null ? null : corners(d.inside());
        }

        private BoundingBox corners(int[] c) { return BoundingBox.fromCorners(at(c[0], c[1], c[2]), at(c[3], c[4], c[5])); }

        BlockPos at(int a, int y, int b) { return origin.offset(new BlockPos(a, 0, b).rotate(rotation)).above(y); }

        /** The whole building: as large as the design says, or as the mod's own is. */
        BoundingBox box(int w, int h, int d) {
            TownDesign made = design();
            if (made != null) return corners(made.box());
            return BoundingBox.fromCorners(at(0, -1, 0), at(w - 1, h - 1, d - 1));
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("origin", origin.asLong());
            t.putInt("turn", rotation.ordinal());
            if (designId != null) t.putString("design", designId);
            return t;
        }

        static Place load(CompoundTag t) {
            return new Place(BlockPos.of(t.getLong("origin")), Rotation.values()[t.getInt("turn") & 3],
                    t.contains("design") ? t.getString("design") : null);
        }
    }

    /** How near to the bell a player hears what kind of day it is. */
    private static final int NEAR = 96;
    /** The buildings go up with a player this near to the bell, so that all the ground round it is loaded. */
    private static final int BUILD_NEAR = 64;
    private static final int CHECK_EVERY_TICKS = 100;
    /** The town hall: blocks across, over the ground (floor and roof included) and from the front to the back. */
    private static final int HALL_W = 7, HALL_H = 6, HALL_D = 7;
    /**
     * The big town hall (Marc, 18 Dec: bigger, and with a bed for the mayor to live there): the office in front, as
     * before, and behind a wall the mayor's room. The desk is on the same row in both ({@link #DESK_ROW}).
     */
    private static final int BIG_HALL_W = 9, BIG_HALL_D = 11, DESK_ROW = 5, PARTITION = 6, BEDROOM_ROW = 8;
    /** The cells (DESIGN.md 6, "Delitos"): one cell inside walls of stone, with reinforced bars in front. */
    private static final int CELL_W = 5, CELL_H = 4, CELL_D = 5;
    /** The temple (DESIGN.md 6, paso 8, point 5): towns and cities have one. */
    private static final int TEMPLE_W = 7, TEMPLE_H = 8, TEMPLE_D = 11;
    /** For trying it out ({@code /busybusiness townhall all}): the temple and tavern go up in a village of any size. */
    public static boolean anySize;
    /** The tavern (DESIGN.md 6, paso 8): towns and cities have one, with the beerman. */
    private static final int TAVERN_W = 7, TAVERN_H = 6, TAVERN_D = 8;
    /** The cemetery, and how far from the bell it keeps at least (not on the square). */
    private static final int CEMETERY_W = 7, CEMETERY_D = 10, CEMETERY_OFF = 20;
    /** Where the gravestones go, in the cemetery's own coordinates: the last dead, as many as there are places. */
    private static final int[] GRAVE_A = {1, 2, 4, 5}, GRAVE_B = {2, 4, 6, 8};
    /** When the villagers gather round the fire, in ticks of the day (dusk), and when it is counted who was there. */
    private static final int GATHER_FROM = 12000, GATHER_UNTIL = 16000, COUNT_AT = 13000;
    /** How long whoever had their bench broken glares at who did it before going home (ticks). */
    private static final int HUFF = 45;
    /** The fire burns from dusk to dawn. */
    private static final int FIRE_FROM = 12000, FIRE_UNTIL = 23500;
    /** How near to the fire one has to be to count as being there. */
    private static final double BY_THE_FIRE = 8;
    /** The benches: logs this far from the fire (the villagers stand nearer, between them and the fire). */
    private static final int BENCH_RING = 3;
    /** The tag of the unseen seat a player sits on, on a bench. */
    public static final String SEAT = "busybusiness_seat";
    /** The tag of the chronicle book: the bell of its village. */
    private static final String CHRONICLE = "busybusiness_chronicle";
    /** Entries on a page of the chronicle, and the most pages a book takes. */
    private static final int PER_PAGE = 3, MAX_PAGES = 100;

    // ---------------------------------------------------------------- the calendar

    /** The world's day of the day a village is about to live. */
    static long worldDay(ServerLevel level, ShopWorld.VillageEntry v) {
        return v.lastDay >= 0 ? v.lastDay + 1 : level.getDayTime() / 24000L;
    }

    /**
     * Before the village lives a morning: its calendar goes by the world's days, its market has its own day (from the
     * world seed and the bell) and its suppliers rest on holidays.
     */
    static void sync(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.life == null) return;
        // Once: the village and the world go a day at a time together. (At the dawn after a batch of days the world's
        // day is not written down yet, so it could not be worked out again there.)
        if (!v.life.calendarKnown()) v.life.setCalendarOffset(ShopWorld.get(level).asDate(worldDay(level, v)) - ShopService.today(v));
        Traditions.give(level, v);
        if (!v.life.marketKnown()) v.life.setMarketSeed(level.getSeed() ^ v.bell.asLong());
        v.suppliers.setHoliday(v.life::isHoliday);
    }

    /** "Thursday, day 14 of spring, year 2". */
    public static Component date(int day) {
        return Component.translatable("busybusiness.calendar.date", weekday(Calendar.weekday(day)),
                Calendar.dayOfSeason(day), season(Calendar.season(day)), Calendar.year(day));
    }

    /** "day 14 of spring, year 2". */
    static Component day(int day) {
        return Component.translatable("busybusiness.calendar.day", Calendar.dayOfSeason(day),
                season(Calendar.season(day)), Calendar.year(day));
    }

    public static Component weekday(int weekday) {
        return Component.translatable("busybusiness.calendar.weekday." + weekday);
    }

    public static Component season(Calendar.Season season) {
        return Component.translatable("busybusiness.calendar.season." + season.name().toLowerCase(Locale.ROOT));
    }

    /** At dawn, to the players in the village: a market day, a holiday or a new season. */
    static void announce(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.life == null) return;
        int today = ShopService.today(v);
        int date = v.life.calendarDay(today);
        List<Component> lines = new ArrayList<>();
        if (Calendar.seasonStarts(date)) {
            lines.add(Component.translatable("busybusiness.town.season."
                    + Calendar.season(date).name().toLowerCase(Locale.ROOT), Calendar.year(date)));
        }
        if (v.life.isFeast(today)) lines.add(Component.translatable("busybusiness.town.feast", Feasts.name(v)));
        else if (v.life.isHoliday(today)) lines.add(Component.translatable("busybusiness.town.holiday"));
        if (v.life.isMarketDay(today)) lines.add(Component.translatable("busybusiness.town.market_day"));
        if (lines.isEmpty()) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.blockPosition().closerThan(v.bell, NEAR)) continue;
            lines.forEach(p::sendSystemMessage);
        }
    }

    /** For the debug command: today's date, the market day and the next holiday. */
    public static Component describe(ShopWorld.VillageEntry v) {
        int today = ShopService.today(v);
        int next = today;
        while (!v.life.isHoliday(next)) next++;
        Component out = Component.translatable("commands.busybusiness.calendar", date(v.life.calendarDay(today)),
                weekday(v.life.marketWeekday()), date(v.life.calendarDay(next)));
        Component traditions = Traditions.line(v);
        return traditions == null ? out : out.copy().append("\n").append(traditions);
    }

    // ---------------------------------------------------------------- building

    /**
     * For the game tests: which of the places of this village nobody could go to, if these blocks are all that can be
     * walked: its desks, seats, stalls, beds and graves, by their name and seen from the bell.
     */
    public static List<String> outOfReach(ServerLevel level, ShopWorld.VillageEntry v, java.util.Set<BlockPos> walked) {
        List<String> out = new ArrayList<>();
        java.util.function.BiConsumer<String, BlockPos> look = (name, p) -> {
            for (BlockPos near : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) if (walked.contains(near)) return;
            out.add(name + " " + p.subtract(v.bell).toShortString());
        };
        Places t = v.town;
        for (TownPlan plan : ShopWorld.get(level).plans) {
            if (!plan.bell().equals(v.bell)) continue;
            for (TownPlan.Piece piece : plan.pieces) {
                Place p = piece.place();
                TownDesign d = p.design();
                d.spots().forEach((name, at) -> {
                    // Those that are on a wall or in a locked room are not walked to.
                    if (!List.of("bell", "bail", "board", "calendar", "cellar", "bed", "window", "middle", "inside", "fire").contains(name) || d.kind().equals("hall") && name.equals("bed")) {
                        look.accept(d.kind() + "." + name, p.at(at[0], at[1], at[2]));
                    }
                });
                d.pews().forEach(at -> look.accept("pew", p.at(at[0], at[1], at[2])));
                d.graves().forEach(at -> look.accept("grave", p.at(at[0], at[1], at[2])));
            }
            for (BoundingBox h : plan.houseBoxes()) {
                for (BlockPos p : BlockPos.betweenClosed(h.minX(), h.minY(), h.minZ(), h.maxX(), h.maxY(), h.maxZ())) {
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof net.minecraft.world.level.block.BedBlock && s.getValue(net.minecraft.world.level.block.BedBlock.PART)
                            == net.minecraft.world.level.block.state.properties.BedPart.HEAD) look.accept("a bed", p.immutable());
                }
            }
        }
        if (t.hall == null) out.add("no town hall");
        return out;
    }

    /** Every few seconds: the buildings of villages with a player near, the mayor's move, the signs and the fire. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        long today = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            boolean near = level.players().stream().anyMatch(p -> !p.isSpectator()
                    && p.blockPosition().closerThan(v.bell, BUILD_NEAR));
            if (!near) continue;
            Places t = v.town;
            if (Market.automatic && t.tried != today && (t.hall == null || t.cemetery == null || t.fire == null
                    || t.cell == null)
                    && Neighbours.inView(level, v.bell, 48)) {
                t.tried = today;
                build(level, v);
            }
            if (t.hall != null && !t.doors) hangMissing(level, v);
            if (t.hall != null && !t.mayorMoved && level.isLoaded(t.hall.origin())) moveMayor(level, v);
            if (t.fire != null && !t.benches && level.isLoaded(t.fire) && level.getBlockState(t.fire).is(Blocks.CAMPFIRE)) {
                putBenches(level, v);
            }
            if (t.hall != null && t.bigHall && t.mayorMoved && !t.mayorHomed && level.isLoaded(t.mayorBed())) homeMayor(level, v);
            if (t.hall != null && level.isLoaded(t.board())
                    && !level.getBlockState(t.board()).is(ModContent.ELECTION_BOARD.get())) {
                putUpBoard(level, t);
            }
            if (t.hall != null && level.isLoaded(t.evidenceChest()) && level.getBlockState(t.evidenceChest()).isAir()) {
                level.setBlock(t.evidenceChest(), ModContent.EVIDENCE_CHEST.get().defaultBlockState()
                        .setValue(io.github.marcbalastegui.busybusiness.block.EvidenceChestBlock.FACING,
                                t.hall.facing("evidence", Direction.EAST)), Block.UPDATE_ALL);
            }
            showCalendar(level, v);
            showGraves(level, v);
            light(level, v);
        }
    }

    /** Puts up what the village is missing: the town hall, the campfire and the cemetery. Returns what went up. */
    public static List<String> build(ServerLevel level, ShopWorld.VillageEntry v) {
        List<String> built = new ArrayList<>();
        Places t = v.town;
        if (t.hall == null && !TownPlan.isWithout(level, v.bell, "hall")) {
            // The big one if there is room; if not, the small one, as before (a cramped village keeps its hall).
            var big = site(level, v, BIG_HALL_W, BIG_HALL_D, HALL_H, List.of());
            t.bigHall = big.isPresent();
            big.or(() -> site(level, v, HALL_W, HALL_D, HALL_H, List.of())).ifPresent(p -> {
                t.hall = p;
                raiseHall(level, v, p);
                built.add("hall");
            });
        }
        if (t.cell == null && t.hall != null && !TownPlan.isWithout(level, v.bell, "cell")) {
            site(level, v, CELL_W, CELL_D, CELL_H, List.of()).ifPresent(p -> {
                t.cell = p;
                raiseCell(level, p, Palette.of(v));
                built.add("cell");
            });
        }
        if (t.temple == null && t.hall != null && v.life != null && !TownPlan.isWithout(level, v.bell, "temple")
                && (anySize || v.life.size() != io.github.marcbalastegui.busybusiness.core.life.VillageLife.Size.VILLAGE)) {
            site(level, v, TEMPLE_W, TEMPLE_D, TEMPLE_H, List.of()).ifPresent(p -> {
                t.temple = p;
                raiseTemple(level, p, Palette.of(v));
                built.add("temple");
            });
        }
        if (t.tavern == null && t.hall != null && v.life != null && !TownPlan.isWithout(level, v.bell, "tavern")
                && (anySize || v.life.size() != io.github.marcbalastegui.busybusiness.core.life.VillageLife.Size.VILLAGE)) {
            site(level, v, TAVERN_W, TAVERN_D, TAVERN_H, List.of()).ifPresent(p -> {
                t.tavern = p;
                raiseTavern(level, p, Palette.of(v));
                built.add("tavern");
            });
        }
        if (t.creepy == null && t.tavern != null && v.life != null
                && (anySize || v.life.size() != io.github.marcbalastegui.busybusiness.core.life.VillageLife.Size.VILLAGE)
                && CreepyMan.build(level, v).isPresent()) built.add("creepy");
        if (t.fire == null) {
            fireSpot(level, v).ifPresent(p -> {
                t.fire = p;
                level.setBlock(p, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, isNight(level)),
                        Block.UPDATE_ALL);
                built.add("fire");
            });
        }
        if (t.cemetery == null && !TownPlan.isWithout(level, v.bell, "cemetery")) {
            List<BoundingBox> square = List.of(new BoundingBox(v.bell).inflatedBy(CEMETERY_OFF));
            site(level, v, CEMETERY_W, CEMETERY_D, 3, square).ifPresent(p -> {
                t.cemetery = p;
                raiseCemetery(level, p);
                t.gravesShown = -1;
                built.add("cemetery");
            });
        }
        if (!built.isEmpty()) ShopWorld.get(level).setDirty();
        return built;
    }

    /**
     * The village takes the buildings it was laid out with ({@link TownPlan}) as its own: they get the mod's blocks and
     * it puts up no others in their place. Returns what each one is. Public for the game tests.
     */
    public static List<String> adopt(ServerLevel level, ShopWorld.VillageEntry v, TownPlan plan) {
        List<String> taken = new ArrayList<>();
        Places t = v.town;
        t.radius = plan.radius;
        t.houses.addAll(plan.houseBoxes());
        t.land.addAll(plan.landBoxes());
        for (TownPlan.Piece piece : plan.pieces) {
            Place p = piece.place();
            TownDesign d = p.design();
            if (d == null) {
                io.github.marcbalastegui.busybusiness.BusyBusiness.LOGGER.error("No such town building: {}", piece.design);
                continue;
            }
            BoundingBox b = p.box(0, 0, 0);
            for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) {
                for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) level.getChunk(x, z);
            }
            d.furnish(level, p);
            switch (d.kind()) {
                case "hall" -> {
                    t.hall = p;
                    t.bigHall = d.spots().containsKey("bed");
                }
                case "cell" -> {
                    t.cell = p;
                    writeBail(level, t.bailSign());
                }
                case "temple" -> t.temple = p;
                case "tavern" -> t.tavern = p;
                case "stable" -> t.stable = p;
                case "cemetery" -> t.cemetery = p;
                case "creepy" -> {
                    t.creepy = p;
                    CreepyMan.raise(level, v, p);
                }
                case "square" -> t.fire = p.spot("fire", 0, 0, 0);
                case "market" -> Market.build(level, v);
                default -> { continue; }
            }
            taken.add(d.kind());
        }
        t.doors = true;
        ShopWorld.get(level).setDirty();
        return taken;
    }

    static Optional<Place> site(ServerLevel level, ShopWorld.VillageEntry v, int w, int d, int h,
                                        List<BoundingBox> alsoTaken) {
        List<BoundingBox> taken = new ArrayList<>(ProducerBuildings.taken(level, v));
        taken.addAll(alsoTaken);
        var found = BuildingSite.find(level, v.bell, w, d, h, taken);
        if (found.isEmpty()) return Optional.empty();
        BuildingSite.prepare(level, found.get(), h);
        return Optional.of(new Place(StructureTemplate.getZeroPositionWithTransform(found.get().corner(), Mirror.NONE,
                found.get().rotation(), w, d), found.get().rotation()));
    }

    static void set(ServerLevel level, Place p, int a, int y, int b, Block block) {
        set(level, p, a, y, b, block.defaultBlockState());
    }

    /** A block given as in the building's own frame (front to the north): it is turned with the building. */
    static void set(ServerLevel level, Place p, int a, int y, int b, BlockState state) {
        BlockPos at = p.at(a, y, b);
        BlockState turned = state.rotate(level, at, p.rotation());
        level.setBlock(at, Block.updateFromNeighbourShapes(turned, level, at), Block.UPDATE_ALL);
    }

    /**
     * The materials of the village's own buildings, by its biome (DESIGN.md 6, paso 8, point 3): oak in the plains,
     * sandstone in the desert, acacia in the savanna, spruce in the taiga and spruce under snow in the snow. Only what
     * goes up from now on: what is built stays as it is.
     */
    public record Palette(Block floor, Block plinth, Block wall, Block corner, Block roof, Block roofTop, Block door,
                          Block sign, Block cellWall, Block cellTop, Block cellFloor) {
        public static Palette of(String culture) {
            return switch (culture) {
                case "desert" -> new Palette(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE,
                        Blocks.CHISELED_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.BIRCH_DOOR,
                        Blocks.BIRCH_WALL_SIGN, Blocks.SANDSTONE, Blocks.SANDSTONE_SLAB, Blocks.SMOOTH_SANDSTONE);
                case "savanna" -> new Palette(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ORANGE_TERRACOTTA,
                        Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB, Blocks.ACACIA_DOOR,
                        Blocks.ACACIA_WALL_SIGN, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.COBBLESTONE);
                case "taiga", "west" -> new Palette(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.SPRUCE_PLANKS,
                        Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_DOOR,
                        Blocks.SPRUCE_WALL_SIGN, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.COBBLESTONE);
                case "rich" -> new Palette(Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.CALCITE,
                        Blocks.SMOOTH_QUARTZ, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR,
                        Blocks.DARK_OAK_WALL_SIGN, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.POLISHED_ANDESITE);
                case "snowy" -> new Palette(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.WHITE_TERRACOTTA,
                        Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SNOW_BLOCK, Blocks.SPRUCE_DOOR,
                        Blocks.SPRUCE_WALL_SIGN, Blocks.STONE_BRICKS, Blocks.SNOW_BLOCK, Blocks.COBBLESTONE);
                default -> new Palette(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.WHITE_TERRACOTTA,
                        Blocks.STRIPPED_OAK_LOG, Blocks.OAK_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_DOOR,
                        Blocks.OAK_WALL_SIGN, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.COBBLESTONE);
            };
        }

        public static Palette of(ShopWorld.VillageEntry v) {
            return of(v.life == null ? Names.PLAINS : v.life.culture());
        }
    }

    /** The town hall: a small stone and timber house with the mayor's desk, a lectern and the calendar outside. */
    private static void raiseHall(ServerLevel level, ShopWorld.VillageEntry v, Place p) {
        Palette k = Palette.of(v);
        boolean big = v.town.bigHall;
        final int HALL_W = v.town.hallW(), HALL_D = v.town.hallD();
        for (int a = 0; a < HALL_W; a++) {
            for (int b = 0; b < HALL_D; b++) {
                set(level, p, a, -1, b, k.floor());
                boolean wall = a == 0 || a == HALL_W - 1 || b == 0 || b == HALL_D - 1;
                boolean corner = (a == 0 || a == HALL_W - 1) && (b == 0 || b == HALL_D - 1);
                for (int y = 0; y < 4; y++) {
                    set(level, p, a, y, b, !wall ? Blocks.AIR : corner ? k.corner()
                            : y == 0 ? k.plinth() : k.wall());
                }
                set(level, p, a, 4, b, k.roof());
                set(level, p, a, 5, b, wall ? Blocks.AIR : k.roofTop());
            }
        }
        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int y = 1; y <= 2; y++) {
            set(level, p, 1, y, 0, pane);
            if (big) set(level, p, HALL_W - 2, y, 0, pane);
            for (int b : big ? new int[] {2, 4, BEDROOM_ROW} : new int[] {2, 4}) {
                set(level, p, 0, y, b, pane);
                set(level, p, HALL_W - 1, y, b, pane);
            }
        }
        int door = HALL_W / 2;
        hang(level, p, door, 0, k.door());
        // The wall between the office and the mayor's room, with its own door at one side.
        if (big) {
        for (int a = 1; a < HALL_W - 1; a++) {
            for (int y = 0; y < 4; y++) set(level, p, a, y, PARTITION, y == 0 ? k.plinth() : k.wall());
        }
        hang(level, p, 2, PARTITION, k.door());
        // The mayor's room: the bed, a chest and a light.
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        raw(level, p, HALL_W - 2, 0, BEDROOM_ROW, bed.setValue(BedBlock.PART, BedPart.HEAD));
        raw(level, p, HALL_W - 3, 0, BEDROOM_ROW, bed.setValue(BedBlock.PART, BedPart.FOOT));
        set(level, p, 1, 0, HALL_D - 2, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        set(level, p, HALL_W - 2, 0, HALL_D - 2, Blocks.POTTED_POPPY);
        set(level, p, door, 3, BEDROOM_ROW, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        // In the office, along the partition: a bookshelf, the lectern with the chronicle, the desk and a flower;
        // the way through to the room is left free.
        int row = DESK_ROW;
        set(level, p, 1, 0, row, Blocks.BOOKSHELF);
        set(level, p, 1, 1, row, Blocks.BOOKSHELF);
        set(level, p, door - 1, 0, row, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
        set(level, p, door, 0, row, ModContent.TOWN_HALL_DESK.get());
        set(level, p, door + 1, 0, row, Blocks.POTTED_RED_TULIP);
        set(level, p, HALL_W - 2, 0, row, Blocks.BOOKSHELF);
        set(level, p, HALL_W - 2, 1, row, Blocks.BOOKSHELF);
        set(level, p, door, 3, 3, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(level, p, 1, 0, 1, ModContent.EVIDENCE_CHEST.get().defaultBlockState()
                .setValue(io.github.marcbalastegui.busybusiness.block.EvidenceChestBlock.FACING, Direction.EAST));
        // Outside: the name over the door and the calendar beside it.
        BlockState sign = k.sign().defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH);
        set(level, p, door, 2, -1, sign);
        write(level, p.at(door, 2, -1), Component.empty(), Component.translatable("busybusiness.town.hall"),
                Component.empty(), Component.empty());
        set(level, p, HALL_W - 2, 1, -1, sign);
        v.town.calendarShown = Integer.MIN_VALUE;
        BuildingSite.freeTrapped(level, p.box(HALL_W, HALL_H, HALL_D));
        v.town.mayorHomed = false;
    }

    /**
     * The cell: old stone walls with a barred window on each side, bars and an iron door in front, and inside a bunk,
     * a water butt, straw, cobwebs and the bail sign at the back (Marc, 18 Dec: more detailed, with a door).
     */
    private static void raiseCell(ServerLevel level, Place p, Palette k) {
        for (int a = 0; a < CELL_W; a++) {
            for (int b = 0; b < CELL_D; b++) {
                set(level, p, a, -1, b, k.cellFloor());
                boolean wall = a == 0 || a == CELL_W - 1 || b == 0 || b == CELL_D - 1;
                for (int y = 0; y < CELL_H - 1; y++) set(level, p, a, y, b, wall ? worn(k.cellWall(), a, y, b) : Blocks.AIR);
                set(level, p, a, CELL_H - 1, b, k.cellTop());
            }
        }
        rebar(level, p);
        for (int a : new int[] {0, CELL_W - 1}) set(level, p, a, 1, CELL_D / 2, ModContent.REINFORCED_BARS.get());
        set(level, p, 1, 0, CELL_D - 2, Blocks.HAY_BLOCK);
        set(level, p, 1, 1, CELL_D - 2, Blocks.SKELETON_SKULL);
        set(level, p, 1, 2, CELL_D - 2, Blocks.COBWEB);
        set(level, p, 1, 0, 1, Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 2));
        for (int b = CELL_D - 3; b < CELL_D - 1; b++) set(level, p, CELL_W - 2, 0, b, Blocks.SPRUCE_SLAB);
        set(level, p, CELL_W - 2, 2, 1, Blocks.CHAIN);
        set(level, p, CELL_W - 2, 2, CELL_D - 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(level, p, CELL_W / 2, 1, CELL_D - 2,
                k.sign().defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH));
        writeBail(level, p.at(CELL_W / 2, 1, CELL_D - 2));
        // Outside: the sign over the door and a torch on each side, where nothing is in the way.
        putOutside(level, p, CELL_W / 2, 2, k.sign().defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH));
        if (level.getBlockState(p.at(CELL_W / 2, 2, -1)).is(k.sign())) {
            write(level, p.at(CELL_W / 2, 2, -1), Component.empty(), Component.translatable("busybusiness.cell.sign"),
                    Component.empty(), Component.empty());
        }
        for (int a : new int[] {0, CELL_W - 1}) {
            putOutside(level, p, a, 1, Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, Direction.NORTH));
        }
        BuildingSite.freeTrapped(level, p.box(CELL_W, CELL_H, CELL_D));
    }

    private static void writeBail(ServerLevel level, BlockPos at) {
        write(level, at, Component.translatable("busybusiness.crime.sign.1"),
                Component.translatable("busybusiness.crime.sign.2"), Component.translatable("busybusiness.crime.sign.3"),
                Component.translatable("busybusiness.crime.sign.4"));
    }

    private static void putOutside(ServerLevel level, Place p, int a, int y, BlockState state) {
        if (level.getBlockState(p.at(a, y, -1)).isAir()) set(level, p, a, y, -1, state);
    }

    /** Here and there the stone of the cell is cracked or mossy, always in the same places. */
    private static Block worn(Block wall, int a, int y, int b) {
        int mix = Math.floorMod(a * 31 + y * 17 + b * 13 + a * b * 7, 10);
        if (wall == Blocks.SANDSTONE) return mix < 3 ? Blocks.CUT_SANDSTONE : wall;
        return mix < 2 ? Blocks.CRACKED_STONE_BRICKS : mix < 4 ? Blocks.MOSSY_STONE_BRICKS : mix == 4 ? Blocks.COBBLESTONE : wall;
    }

    /** Opens or shuts the cell's door, with its sound. False if it has none (broken, or a cell from before). */
    static boolean cellDoor(ServerLevel level, ShopWorld.VillageEntry v, boolean open) {
        BlockPos at = v.town.cellDoor();
        BlockState s = level.getBlockState(at);
        if (!(s.getBlock() instanceof DoorBlock door)) return false;
        if (s.getValue(DoorBlock.OPEN) != open) door.setOpen(null, level, s, at, open);
        return true;
    }

    /**
     * The temple: a long hall with the door at the front, tall windows on the sides, two rows of pews either side of
     * an aisle, and the altar at the back with candles. Generic, with no creed (DESIGN.md 6).
     */
    private static void raiseTemple(ServerLevel level, Place p, Palette k) {
        for (int a = 0; a < TEMPLE_W; a++) {
            for (int b = 0; b < TEMPLE_D; b++) {
                set(level, p, a, -1, b, a == TEMPLE_W / 2 ? k.plinth() : k.floor());
                boolean wall = a == 0 || a == TEMPLE_W - 1 || b == 0 || b == TEMPLE_D - 1;
                boolean corner = (a == 0 || a == TEMPLE_W - 1) && (b == 0 || b == TEMPLE_D - 1);
                for (int y = 0; y < 5; y++) {
                    set(level, p, a, y, b, !wall ? Blocks.AIR : corner ? k.corner() : y == 0 ? k.plinth() : k.wall());
                }
                set(level, p, a, 5, b, k.roof());
                set(level, p, a, 6, b, wall ? Blocks.AIR : k.roofTop());
                set(level, p, a, 7, b, Blocks.AIR);
            }
        }
        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int b = 2; b < TEMPLE_D - 1; b += 2) {
            for (int y = 1; y <= 3; y++) {
                set(level, p, 0, y, b, pane);
                set(level, p, TEMPLE_W - 1, y, b, pane);
            }
        }
        // A round window over the door, and the door.
        set(level, p, TEMPLE_W / 2, 3, 0, pane);
        int door = TEMPLE_W / 2;
        hang(level, p, door, 0, k.door());
        // The pews, facing the altar.
        BlockState pew = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        for (int b = 2; b <= TEMPLE_D - 5; b += 2) {
            for (int a : new int[] {1, 2, TEMPLE_W - 3, TEMPLE_W - 2}) set(level, p, a, 0, b, pew);
        }
        // The altar: a lectern between two lit candles, and lanterns hanging.
        int altar = TEMPLE_D - 2;
        set(level, p, door, 0, altar, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
        for (int a : new int[] {door - 1, door + 1}) {
            set(level, p, a, 0, altar, k.corner());
            set(level, p, a, 1, altar, Blocks.WHITE_CANDLE.defaultBlockState()
                    .setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        }
        for (int b : new int[] {3, TEMPLE_D - 4}) {
            set(level, p, door, 4, b, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        BlockState sign = k.sign().defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH);
        set(level, p, door, 2, -1, sign);
        write(level, p.at(door, 2, -1), Component.empty(), Component.translatable("busybusiness.temple.sign"),
                Component.empty(), Component.empty());
        BuildingSite.freeTrapped(level, p.box(TEMPLE_W, TEMPLE_H, TEMPLE_D));
    }

    /**
     * The tavern: one room with the counter and the barrels at the back, two tables with stools, and the beerman's
     * table by the door.
     */
    private static void raiseTavern(ServerLevel level, Place p, Palette k) {
        for (int a = 0; a < TAVERN_W; a++) {
            for (int b = 0; b < TAVERN_D; b++) {
                set(level, p, a, -1, b, k.roof());
                boolean wall = a == 0 || a == TAVERN_W - 1 || b == 0 || b == TAVERN_D - 1;
                boolean corner = (a == 0 || a == TAVERN_W - 1) && (b == 0 || b == TAVERN_D - 1);
                for (int y = 0; y < 4; y++) {
                    set(level, p, a, y, b, !wall ? Blocks.AIR : corner ? k.corner() : y == 0 ? k.plinth() : k.wall());
                }
                set(level, p, a, 4, b, k.roof());
                set(level, p, a, 5, b, wall ? Blocks.AIR : k.roofTop());
            }
        }
        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int y = 1; y <= 2; y++) {
            set(level, p, 0, y, 3, pane);
            set(level, p, TAVERN_W - 1, y, 3, pane);
            set(level, p, 1, y, 0, pane);
            set(level, p, TAVERN_W - 2, y, 0, pane);
        }
        int door = TAVERN_W / 2;
        hang(level, p, door, 0, k.door());
        // The counter across the back, with a gap at one end, and the barrels behind it.
        int counter = TAVERN_D - 3;
        for (int a = 2; a < TAVERN_W - 1; a++) set(level, p, a, 0, counter, k.corner());
        for (int a = 1; a < TAVERN_W - 1; a++) {
            set(level, p, a, 0, TAVERN_D - 2, ModContent.CASK.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.NORTH));
            if (a % 2 == 1) set(level, p, a, 1, TAVERN_D - 2, ModContent.CASK.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.NORTH));
        }
        // Two tables (a post and a plate) with stools, either side of the door.
        for (int a : new int[] {1, TAVERN_W - 2}) {
            set(level, p, a, 0, 2, Blocks.OAK_FENCE);
            set(level, p, a, 1, 2, Blocks.OAK_PRESSURE_PLATE);
        }
        stools(level, p);
        set(level, p, door, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(level, p, door, 3, TAVERN_D - 3, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        BlockState sign = k.sign().defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH);
        set(level, p, door, 2, -1, sign);
        write(level, p.at(door, 2, -1), Component.empty(), Component.translatable("busybusiness.tavern.sign"),
                Component.empty(), Component.empty());
        BuildingSite.freeTrapped(level, p.box(TAVERN_W, TAVERN_H, TAVERN_D));
    }

    /** Two stools to each table, their backs away from it, and the dartboard in the wall. */
    private static void stools(ServerLevel level, Place p) {
        BlockState stool = Blocks.OAK_STAIRS.defaultBlockState();
        for (int a : new int[] {1, TAVERN_W - 2}) {
            set(level, p, a, 0, 1, stool.setValue(StairBlock.FACING, Direction.NORTH));
            set(level, p, a, 0, 3, stool.setValue(StairBlock.FACING, Direction.SOUTH));
        }
        set(level, p, TAVERN_W - 1, 1, TAVERN_D - 4, Blocks.TARGET);
    }

    /** What a tavern from before the evenings lacks: put once, and what a player breaks later stays broken. */
    static void furnishTavern(ServerLevel level, ShopWorld.VillageEntry v) {
        TownDesign d = v.town.tavern.design();
        if (d != null) d.furnish(level, v.town.tavern);
        else stools(level, v.town.tavern);
        v.town.tavernFurnished = Places.TAVERN_FURNITURE;
        ShopWorld.get(level).setDirty();
    }

    /** Puts the whole cell back, walls, floor and bars: whoever was in it may have broken any of it. */
    public static void mendCell(ServerLevel level, ShopWorld.VillageEntry v) {
        Place p = v.town.cell;
        if (p == null) return;
        if (p.design() == null) {
            raiseCell(level, p, Palette.of(v));
            return;
        }
        p.design().furnish(level, p);
        writeBail(level, v.town.bailSign());
    }

    private static void rebar(ServerLevel level, Place p) {
        for (int a = 1; a < CELL_W - 1; a++) {
            if (a == CELL_W / 2) continue;
            for (int y = 0; y < 2; y++) set(level, p, a, y, 0, ModContent.REINFORCED_BARS.get());
        }
        hang(level, p, CELL_W / 2, 0, ModContent.CELL_DOOR.get());
    }

    private static BlockPos deskOf(Places t) { return t.hall.spot("desk", t.hallW() / 2, 0, DESK_ROW); }

    private static BlockPos lecternOf(Places t) { return t.hall.spot("lectern", t.hallW() / 2 - 1, 0, DESK_ROW); }

    /** A block put as it is, without fitting it to what is around yet (the two halves of a bed). */
    static void raw(ServerLevel level, Place p, int a, int y, int b, BlockState state) {
        BlockPos at = p.at(a, y, b);
        level.setBlock(at, state.rotate(level, at, p.rotation()), Block.UPDATE_ALL);
    }

    /** A door, both halves as they are: fitted one by one to what is around, the lone half would vanish. */
    static void hang(ServerLevel level, Place p, int a, int b, Block door) {
        BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        raw(level, p, a, 0, b, lower);
        raw(level, p, a, 1, b, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** The buildings put up before 18 Dec were left without doors: they get them, once, where the gap is free. */
    private static void hangMissing(ServerLevel level, ShopWorld.VillageEntry v) {
        Places t = v.town;
        for (Place p : java.util.Arrays.asList(t.hall, t.temple, t.tavern)) {
            if (p != null && !level.isLoaded(p.origin())) return;
        }
        Block door = Palette.of(v).door();
        if (t.hall != null) {
            hangIfFree(level, t.hall, t.hallW() / 2, 0, door);
            if (t.bigHall) hangIfFree(level, t.hall, 2, PARTITION, door);
        }
        if (t.temple != null) hangIfFree(level, t.temple, TEMPLE_W / 2, 0, door);
        if (t.tavern != null) hangIfFree(level, t.tavern, TAVERN_W / 2, 0, door);
        t.doors = true;
        ShopWorld.get(level).setDirty();
    }

    private static void hangIfFree(ServerLevel level, Place p, int a, int b, Block door) {
        if (level.getBlockState(p.at(a, 0, b)).isAir() && level.getBlockState(p.at(a, 1, b)).isAir()) hang(level, p, a, b, door);
    }

    /**
     * The mayor sleeps in the town hall: the bed is made theirs (whoever had taken it gives it back). Not before the
     * mayor is at the desk.
     */
    private static void homeMayor(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos bed = v.town.mayorBed();
        var poi = level.getPoiManager();
        if (!level.getBlockState(bed).is(BlockTags.BEDS) || poi.getType(bed).isEmpty()) return;
        BlockPos desk = deskOf(v.town);
        AABB around = new AABB(v.bell).inflate(ShopService.radius(v));
        Villager mayor = level.getEntitiesOfClass(Villager.class, around, TownHallService::isMayor).stream()
                .filter(m -> m.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(g -> g.pos().equals(desk)).isPresent())
                .findFirst().orElse(null);
        if (mayor == null) return;
        var brain = mayor.getBrain();
        if (brain.getMemory(MemoryModuleType.HOME).filter(g -> g.pos().equals(bed)).isEmpty()) {
            for (Villager other : level.getEntitiesOfClass(Villager.class, around, x -> x != mayor
                    && x.getBrain().getMemory(MemoryModuleType.HOME).filter(g -> g.pos().equals(bed)).isPresent())) {
                other.getBrain().eraseMemory(MemoryModuleType.HOME);
                poi.release(bed);
            }
            if (poi.getFreeTickets(bed) <= 0) return;
            if (brain.hasMemoryValue(MemoryModuleType.HOME)) mayor.releasePoi(MemoryModuleType.HOME);
            poi.take(h -> h.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), (h, x) -> x.equals(bed), bed, 1);
            brain.setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
        }
        v.town.mayorHomed = true;
    }

    /** The fenced cemetery, with a path up the middle; the gravestones are put by {@link #showGraves}. */
    private static void raiseCemetery(ServerLevel level, Place p) {
        for (int a = 0; a < CEMETERY_W; a++) {
            for (int b = 0; b < CEMETERY_D; b++) {
                int mix = Math.floorMod(a * 31 + b * 17 + a * b * 7, 10);
                set(level, p, a, -1, b, a == CEMETERY_W / 2 ? Blocks.GRAVEL : mix < 2 ? Blocks.PODZOL : Blocks.GRASS_BLOCK);
                boolean edge = a == 0 || a == CEMETERY_W - 1 || b == 0 || b == CEMETERY_D - 1;
                set(level, p, a, 0, b, edge ? Blocks.SPRUCE_FENCE : Blocks.AIR);
                set(level, p, a, 1, b, Blocks.AIR);
            }
        }
        set(level, p, CEMETERY_W / 2, 0, 0, Blocks.SPRUCE_FENCE_GATE.defaultBlockState()
                .setValue(FenceGateBlock.FACING, Direction.NORTH));
        set(level, p, CEMETERY_W / 2, 0, CEMETERY_D - 1, Blocks.SPRUCE_LOG);
        set(level, p, CEMETERY_W / 2, 1, CEMETERY_D - 1, Blocks.LANTERN);
        BuildingSite.freeTrapped(level, p.box(CEMETERY_W, 2, CEMETERY_D));
    }

    /** A spot near the bell for the campfire: free, on firm ground, with room round it to sit. */
    private static Optional<BlockPos> fireSpot(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BoundingBox> taken = ProducerBuildings.taken(level, v);
        for (int r = 3; r <= 7; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        BlockPos p = v.bell.offset(dx, dy, dz);
                        if (taken.stream().anyMatch(b -> b.inflatedBy(1).isInside(p))) continue;
                        BlockState here = level.getBlockState(p);
                        if (!here.canBeReplaced() || !here.getFluidState().isEmpty()
                                || !level.getBlockState(p.above()).isAir()
                                || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) continue;
                        if (seats(level, p).size() >= 5) return Optional.of(p);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static final int[][] AROUND = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 1}, {2, -1}, {-2, 1}, {-2, -1},
            {1, 2}, {-1, 2}, {1, -2}, {-1, -2}};

    /** Where villagers can stand round the fire. */
    private static List<BlockPos> seats(ServerLevel level, BlockPos fire) {
        List<BlockPos> out = new ArrayList<>();
        for (int[] o : AROUND) {
            BlockPos s = CustomerVisits.standable(level, fire.offset(o[0], 0, o[1]));
            if (s != null) out.add(s);
        }
        return out;
    }

    // ---------------------------------------------------------------- the mayor moves

    /** The mayor who has lost their desk (Minecraft forgets it if they look before it is noted) has it back. */
    private static void keepTheDesk(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos desk = deskOf(v.town);
        var poi = level.getPoiManager();
        if (poi.getType(desk).filter(h -> h.is(ModContent.TOWN_HALL_DESK_POI.getKey())).isEmpty()) return;
        List<Villager> mayors = level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v)), TownHallService::isMayor);
        if (mayors.size() != 1) return;
        var brain = mayors.get(0).getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.JOB_SITE)) return;
        // Minecraft made him forget it and left it taken: nobody could have it again, he neither.
        if (poi.getFreeTickets(desk) == 0) poi.release(desk);
        poi.take(h -> h.is(ModContent.TOWN_HALL_DESK_POI.getKey()), (h, p) -> p.equals(desk), desk, 1);
        brain.setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), desk));
        brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
    }

    /**
     * The mayor leaves the office's desk for the town hall's (the office keeps the agency and the bank). A village
     * without a mayor gets one. Done after the desk is built: Minecraft notes a new job site a moment later.
     */
    private static void moveMayor(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos desk = deskOf(v.town);
        if (!level.getBlockState(desk).is(ModContent.TOWN_HALL_DESK.get())) return;
        var poi = level.getPoiManager();
        if (poi.getType(desk).isEmpty()) return; // not noted yet: next time
        AABB around = new AABB(v.bell).inflate(ShopService.radius(v));
        Villager mayor = level.getEntitiesOfClass(Villager.class, around, TownHallService::isMayor).stream()
                .min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(desk.getX(), desk.getY(), desk.getZ())))
                .orElse(null);
        if (mayor == null) {
            mayor = EntityType.VILLAGER.create(level);
            if (mayor == null) return;
            BlockPos spot = v.town.hall.spot("mayor", v.town.hallW() / 2, 0, DESK_ROW - 1);
            mayor.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
            mayor.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.STRUCTURE, null);
            mayor.setVillagerData(mayor.getVillagerData().setType(Neighbours.looks(level.getBiome(desk)))
                    .setProfession(ModContent.MAYOR.get()).setLevel(1));
            mayor.setVillagerXp(1); // keeps the trade even if the desk were lost
            level.addFreshEntity(mayor);
        }
        var brain = mayor.getBrain();
        Optional<GlobalPos> old = brain.getMemory(MemoryModuleType.JOB_SITE);
        if (old.isPresent() && old.get().pos().equals(desk)) {
            v.town.mayorMoved = true;
            return;
        }
        if (poi.getFreeTickets(desk) <= 0) {
            // Spoken for by who was going to take it and never did (the mayor too): only somebody at work there keeps it.
            if (level.getEntitiesOfClass(Villager.class, around, m -> m.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                    .filter(s -> s.pos().equals(desk)).isPresent()).isEmpty()) poi.release(desk);
            else return;
        }
        if (old.isPresent()) mayor.releasePoi(MemoryModuleType.JOB_SITE);
        poi.take(h -> h.is(ModContent.TOWN_HALL_DESK_POI.getKey()), (h, p) -> p.equals(desk), desk, 1);
        brain.setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), desk));
        brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        // The old desk in the office goes: a bookshelf in its place, so nobody else takes the mayor's trade there.
        if (old.isPresent() && old.get().dimension() == level.dimension()
                && level.getBlockState(old.get().pos()).is(ModContent.TOWN_HALL_DESK.get())) {
            level.setBlock(old.get().pos(), Blocks.BOOKSHELF.defaultBlockState(), Block.UPDATE_ALL);
        }
        v.town.mayorMoved = true;
        ShopWorld.get(level).setDirty();
    }

    /** Moves the mayor and writes the signs now, without waiting for a player near (for the game tests). */
    public static boolean settle(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.hall != null && !v.town.mayorMoved) moveMayor(level, v);
        else if (v.town.hall != null) keepTheDesk(level, v);
        if (v.town.hall != null && v.town.bigHall && v.town.mayorMoved && !v.town.mayorHomed) homeMayor(level, v);
        if (v.town.fire != null && !v.town.benches) putBenches(level, v);
        if (v.town.hall != null) putUpBoard(level, v.town);
        showCalendar(level, v);
        showGraves(level, v);
        return v.town.mayorMoved;
    }

    /** Where the mayor's desk of the village's own town hall is, if it has one. */
    public static Optional<BlockPos> desk(ShopWorld.VillageEntry v) {
        return Optional.ofNullable(v.town.hall).map(h -> deskOf(v.town));
    }

    public static Optional<BlockPos> fire(ShopWorld.VillageEntry v) { return Optional.ofNullable(v.town.fire); }

    /** The mayor's bed, in a big town hall. */
    public static Optional<BlockPos> mayorBed(ShopWorld.VillageEntry v) {
        return v.town.hall != null && v.town.bigHall ? Optional.of(v.town.mayorBed()) : Optional.empty();
    }

    /** How many logs of the benches round the fire are there (for the game tests). */
    public static int benchLogs(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.fire == null) return 0;
        int n = 0;
        for (int dx = -BENCH_RING; dx <= BENCH_RING; dx++) {
            for (int dz = -BENCH_RING; dz <= BENCH_RING; dz++) {
                BlockPos p = v.town.fire.offset(dx, 0, dz);
                if (isBench(level, p) && level.getBlockState(p).is(BlockTags.LOGS)) n++;
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- signs

    static void write(ServerLevel level, BlockPos at, Component... lines) {
        if (!(level.getBlockEntity(at) instanceof SignBlockEntity sign)) return;
        SignText text = new SignText();
        for (int i = 0; i < 4 && i < lines.length; i++) text = text.setMessage(i, lines[i]);
        sign.setText(text, true);
        sign.setWaxed(true);
        sign.setChanged();
        level.sendBlockUpdated(at, sign.getBlockState(), sign.getBlockState(), Block.UPDATE_ALL);
    }

    /** The calendar beside the town hall's door: today's date and the market day. */
    private static void showCalendar(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.hall == null) return;
        int date = v.life.calendarDay(ShopService.today(v));
        if (v.town.calendarShown == date) return;
        BlockPos at = v.town.calendar();
        if (!level.isLoaded(at)) return;
        write(level, at, weekday(Calendar.weekday(date)),
                Component.translatable("busybusiness.calendar.sign.day", Calendar.dayOfSeason(date),
                        season(Calendar.season(date))),
                Component.translatable("busybusiness.calendar.sign.year", Calendar.year(date)),
                Component.translatable("busybusiness.calendar.sign.market", weekday(v.life.marketWeekday())));
        v.town.calendarShown = date;
    }

    /** One gravestone for each of the last dead, with their name, trade and dates. */
    static void showGraves(ServerLevel level, ShopWorld.VillageEntry v) {
        Place c = v.town.cemetery;
        if (c == null) return;
        List<Grave> graves = Rites.withStone(level, v);
        if (v.town.gravesShown == graves.size() || !level.isLoaded(c.origin())) return;
        if (c.design() != null) {
            showGraves(level, c, graves);
            v.town.gravesShown = graves.size();
            return;
        }
        int places = GRAVE_A.length * GRAVE_B.length;
        List<Grave> shown = graves.subList(Math.max(0, graves.size() - places), graves.size());
        BlockState sign = Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH);
        int i = 0;
        for (int b : GRAVE_B) {
            for (int a : GRAVE_A) {
                if (i < shown.size()) {
                    Grave g = shown.get(i);
                    set(level, c, a, 0, b, g.old() ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
                    set(level, c, a, 0, b - 1, sign);
                    write(level, c.at(a, 0, b - 1), Component.literal(g.name()), trade(g.trade()),
                            born(g.born()), Component.translatable("busybusiness.grave.died", shortDay(g.died())));
                } else {
                    set(level, c, a, 0, b - 1, Blocks.AIR);
                    set(level, c, a, 0, b, Blocks.AIR);
                }
                i++;
            }
        }
        v.town.gravesShown = graves.size();
    }

    /** In a cemetery somebody designed: the last dead under its stones; those left over are of people from before. */
    private static void showGraves(ServerLevel level, Place c, List<Grave> graves) {
        TownDesign d = c.design();
        List<Grave> shown = graves.subList(Math.max(0, graves.size() - d.graves().size()), graves.size());
        for (int i = 0; i < shown.size(); i++) {
            Grave g = shown.get(i);
            int[] s = d.graves().get(i);
            BlockPos stone = c.at(s[0], s[1], s[2]);
            Direction side = c.rotation().rotate(d.graveSigns().get(i));
            level.setBlock(stone, (g.old() ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(stone.relative(side), Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, side), Block.UPDATE_ALL);
            write(level, stone.relative(side), Component.literal(g.name()), trade(g.trade()),
                    born(g.born()), Component.translatable("busybusiness.grave.died", shortDay(g.died())));
        }
    }

    /** Where somebody is buried: their stone, the side its sign is on, where the priest stands, and the way in. */
    public record Plot(BlockPos stone, Direction side, BlockPos path, BlockPos gate) {}

    /** Writes the stones now, and tells where the last of the dead lies or will lie (for the game tests). */
    public static Plot graves(ServerLevel level, ShopWorld.VillageEntry v) {
        showGraves(level, v);
        return plot(v, Math.max(1, v.life.graves().size()));
    }

    /** Where the last of so many dead lies: the place {@link #showGraves} gives them. */
    static Plot plot(ShopWorld.VillageEntry v, int dead) {
        Place c = v.town.cemetery;
        TownDesign d = c.design();
        if (d != null) {
            int i = Math.min(dead, d.graves().size()) - 1;
            int[] s = d.graves().get(i);
            Direction side = c.rotation().rotate(d.graveSigns().get(i));
            BlockPos stone = c.at(s[0], s[1], s[2]);
            return new Plot(stone, side, stone.relative(side, 2), c.spot("gate", 0, 0, 0));
        }
        int i = Math.min(dead, GRAVE_A.length * GRAVE_B.length) - 1;
        int a = GRAVE_A[i % GRAVE_A.length], b = GRAVE_B[i / GRAVE_A.length];
        return new Plot(c.at(a, 0, b), c.rotation().rotate(Direction.NORTH), c.at(CEMETERY_W / 2, 0, b - 1), c.at(CEMETERY_W / 2, 0, 0));
    }

    static Component trade(String id) {
        var key = net.minecraft.resources.ResourceLocation.parse(id);
        return Component.translatable("entity.minecraft.villager." + ("minecraft".equals(key.getNamespace())
                ? key.getPath() : key.getNamespace() + "." + key.getPath()));
    }

    private static Component born(int day) {
        return Calendar.year(day) < 1 ? Component.translatable("busybusiness.grave.born_before")
                : Component.translatable("busybusiness.grave.born", shortDay(day));
    }

    /** "14 spr. y.2", for a gravestone. */
    private static Component shortDay(int day) {
        return Component.translatable("busybusiness.calendar.short", Calendar.dayOfSeason(day),
                Component.translatable("busybusiness.calendar.season_short."
                        + Calendar.season(day).name().toLowerCase(Locale.ROOT)), Calendar.year(day));
    }

    // ---------------------------------------------------------------- the campfire

    private static boolean isNight(ServerLevel level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return t >= FIRE_FROM && t < FIRE_UNTIL;
    }

    /** The fire burns at night and is out by day. */
    private static void light(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos fire = v.town.fire;
        if (fire == null || !level.isLoaded(fire)) return;
        BlockState s = level.getBlockState(fire);
        if (!s.is(Blocks.CAMPFIRE)) return; // somebody took it away: so be it
        boolean night = isNight(level);
        if (s.getValue(CampfireBlock.LIT) != night) level.setBlock(fire, s.setValue(CampfireBlock.LIT, night), Block.UPDATE_ALL);
    }

    /** A place by the fire: where one stands, and the log behind it to sit on (null: that one stands). */
    private record Spot(BlockPos stand, BlockPos log) {}

    /** Who is where round a village's fire tonight. */
    private record Gathering(ServerLevel level, Map<UUID, Spot> seats, Map<UUID, Long> leaving) {
        Gathering(ServerLevel level, Map<UUID, Spot> seats) { this(level, seats, new HashMap<>()); }
    }

    private static final Map<BlockPos, Gathering> GATHERINGS = new HashMap<>();
    /** The last night counted at each village's fire (by its bell). */

    /** Whether they are at the fire of this village tonight, or at its tavern. */
    static boolean isGathered(ShopWorld.VillageEntry v, UUID id) {
        Gathering g = GATHERINGS.get(v.bell);
        return g != null && g.seats.containsKey(id) || TavernLife.isHere(id) || Rites.isIn(id);
    }

    /** Every tick: at dusk the villagers go to the fire and stay a while; then they go to bed. */
    static void steer(ServerLevel level, ShopWorld world) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        boolean dusk = time >= GATHER_FROM && time < GATHER_UNTIL;
        sweepSeats(level);
        // A village that is no more (forgotten, or one of two bells) leaves no gathering behind.
        GATHERINGS.entrySet().removeIf(e -> e.getValue().level == level && !world.villages.containsKey(e.getKey()));
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            BlockPos fire = v.town.fire;
            if (v.life == null || fire == null || !level.isLoaded(fire)) continue;
            Gathering g = GATHERINGS.get(v.bell);
            boolean gathering = dusk || time >= GATHER_FROM && Feasts.isOn(level, v); // a feast goes on to midnight
            if (!gathering || !level.getBlockState(fire).is(Blocks.CAMPFIRE)) {
                if (g != null && g.level == level) {
                    for (UUID id : g.seats.keySet()) {
                        if (!(level.getEntity(id) instanceof Villager mc)) continue;
                        getUp(mc);
                        CustomerVisits.release(mc);
                    }
                    Fireside.over(v.bell, g.seats.keySet());
                    ASIDE_UNTIL.keySet().removeAll(g.seats.keySet());
                    GATHERINGS.remove(v.bell);
                }
                continue;
            }
            if (g != null && v.town.benches && !g.seats.isEmpty() && g.seats.values().stream().allMatch(sp -> sp.log == null)
                    && level.getGameTime() % 100 == 0 && hasBench(level, fire)) {
                // The benches were put after they had gathered: they find their places again, on the logs.
                g.seats.keySet().forEach(id -> { if (level.getEntity(id) instanceof Villager mc) CustomerVisits.release(mc); });
                g = null;
            }
            if (g == null || g.level != level) {
                g = new Gathering(level, gather(level, v, fire));
                GATHERINGS.put(v.bell, g);
            }
            List<Villager> company = new ArrayList<>();
            for (var e : g.seats.entrySet()) {
                if (!(level.getEntity(e.getKey()) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping()) continue;
                var brain = mc.getBrain();
                if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID)) {
                    getUp(mc);
                    continue;
                }
                if (g.leaving.containsKey(mc.getUUID())) continue;
                Spot spot = e.getValue();
                if (spot.log != null && !level.getBlockState(spot.log).is(BlockTags.LOGS)) {
                    // Somebody broke the bench: whoever sat there gets up, cross, and goes home (Marc, 18 Dec).
                    if (mc.isPassenger()) {
                        getUp(mc);
                        Fireside.seatBroken(level, v, mc, breakerOf(level, spot.log));
                        g.leaving.put(mc.getUUID(), level.getGameTime() + HUFF);
                        continue;
                    }
                    spot = new Spot(spot.stand, null);
                    e.setValue(spot);
                }
                if (mc.isPassenger()) {
                    company.add(mc);
                    continue;
                }
                if (spot.log != null && mc.position().closerThan(Vec3.atBottomCenterOf(spot.stand), 1)
                        && level.getBlockState(spot.log).is(BlockTags.LOGS) && sit(level, mc, spot.log, fire)) continue;
                if (!makesWay(level, g, mc)) CustomerVisits.hold(mc, spot.stand, fire);
                if (mc.position().closerThan(Vec3.atBottomCenterOf(spot.stand), 1.5)) company.add(mc);
            }
            for (var it = g.leaving.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                if (!(level.getEntity(e.getKey()) instanceof Villager mc)) {
                    it.remove();
                    continue;
                }
                if (level.getGameTime() < e.getValue()) {
                    Fireside.glare(level, mc);
                    continue;
                }
                // Out of the gathering: at this hour their own ways take them home and to bed.
                it.remove();
                g.seats.remove(e.getKey());
                CustomerVisits.release(mc);
                Fireside.over(null, List.of(e.getKey()));
            }
            Fireside.tick(level, v, fire, company);
            long night = level.getDayTime() / 24000L;
            // Whoever is by the fire while they are gathered is thought better of, once a night.
            if (time >= COUNT_AT && level.getGameTime() % 20 == 0 && !company.isEmpty()) count(level, v, fire, (int) night);
        }
    }

    /** How near somebody passing has to come for who stands by the fire to step aside, and for how long (ticks). */
    private static final double MAKE_WAY = 1.6;
    private static final int ASIDE = 40;
    /** Who stands aside now by the fire, and until when (game time). */
    private static final Map<UUID, Long> ASIDE_UNTIL = new HashMap<>();

    /**
     * Whoever stands by the fire lets those who pass go by: held to their spot, they were a wall, and those who were
     * not at the gathering got stuck against them (Marc's test, 20 Dec). They step aside and come back after a while.
     */
    private static boolean makesWay(ServerLevel level, Gathering g, Villager mc) {
        long now = level.getGameTime();
        Long until = ASIDE_UNTIL.get(mc.getUUID());
        if (until != null && now < until) return true;
        ASIDE_UNTIL.remove(mc.getUUID());
        Villager passing = level.getEntitiesOfClass(Villager.class, mc.getBoundingBox().inflate(MAKE_WAY), x -> x != mc
                && x.isAlive() && !x.isPassenger() && !x.getNavigation().isDone() && !g.seats.containsKey(x.getUUID())).stream().findFirst().orElse(null);
        if (passing == null) return false;
        ASIDE_UNTIL.put(mc.getUUID(), now + ASIDE);
        // A step to the side of the way the other one goes, so that they do not walk into each other again.
        Vec3 away = mc.position().subtract(passing.position()).multiply(1, 0, 1);
        Vec3 way = passing.getDeltaMovement().multiply(1, 0, 1);
        Vec3 side = way.lengthSqr() > 1e-4 ? new Vec3(-way.z, 0, way.x).normalize() : away.normalize();
        if (side.dot(away) < 0) side = side.scale(-1);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        // On level ground: not up on the bench.
        BlockPos to = BlockPos.containing(mc.position().add(side.scale(2)));
        BlockPos stand = CustomerVisits.standable(level, to);
        if (stand != null && (stand.getY() != mc.getBlockY() || level.getBlockState(stand.below()).is(BlockTags.LOGS))) stand = null;
        mc.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
        if (stand != null) mc.getNavigation().moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0.6);
        return true;
    }

    /** The grown-ups of the village who are about and free, nearest first, one to each place round the fire. */
    private static Map<UUID, Spot> gather(ServerLevel level, ShopWorld.VillageEntry v, BlockPos fire) {
        List<Spot> seats = spots(level, fire);
        List<Villager> who = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (p.isChild() || !(level.getEntity(p.id()) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping()
                    || mc.isPassenger() || StaffService.hasTag(mc) || TavernLife.isHere(p.id()) || Parade.isIn(p.id()) || !mc.blockPosition().closerThan(fire, 48)) continue;
            who.add(mc);
        }
        who.sort(java.util.Comparator.comparingDouble(mc -> mc.distanceToSqr(fire.getX(), fire.getY(), fire.getZ())));
        Map<UUID, Spot> out = new HashMap<>();
        // At a feast only some sit: the rest dance.
        int sit = Feasts.isOn(level, v) ? Math.min(seats.size(), who.size() / 3) : seats.size();
        for (int i = 0; i < who.size() && i < sit; i++) out.put(who.get(i).getUUID(), seats.get(i));
        return out;
    }

    /** Who has a place by this village's fire now. */
    public static Set<UUID> seated(BlockPos bell) {
        Gathering g = GATHERINGS.get(bell);
        return g == null ? Set.of() : g.seats.keySet();
    }

    /** The players by the fire: who is there thinks a little better of them, and they hear the news. */
    private static void count(ServerLevel level, ShopWorld.VillageEntry v, BlockPos fire, int night) {
        AABB near = new AABB(fire).inflate(BY_THE_FIRE);
        Set<UUID> present = new HashSet<>();
        for (Villager mc : level.getEntitiesOfClass(Villager.class, near)) {
            v.life.person(mc.getUUID()).filter(p -> !p.isChild()).ifPresent(p -> present.add(p.id()));
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !near.contains(player.position())) continue;
            if (!(Feasts.isOn(level, v) ? v.life.feastNight(night, player.getUUID(), present)
                    : v.life.campfire(night, player.getUUID(), present))) continue;
            player.level().playSound(null, fire, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 1f, 1f);
            ShopWorld.get(level).setDirty();
            // What there is to tell, they tell one by one (Fireside).
            player.sendSystemMessage(Component.translatable("busybusiness.campfire.sit", present.size()));
        }
    }

    // ---------------------------------------------------------------- the benches round the fire

    /**
     * Four benches of logs round the fire, one on each side, where there is room (Marc, 18 Dec: logs to sit on).
     * The villagers sit at the ends of each bench (client/GuardianRenderers bends their legs) and leave the middle for
     * the player, who sits with a right click.
     */
    private static void putBenches(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos fire = v.town.fire;
        if (hasBench(level, fire)) { // whoever drew the square drew them too
            v.town.benches = true;
            ShopWorld.get(level).setDirty();
            return;
        }
        Block log = switch (v.life.culture()) {
            case "desert" -> Blocks.STRIPPED_JUNGLE_LOG;
            case "savanna" -> Blocks.ACACIA_LOG;
            case "taiga", "snowy", "west" -> Blocks.SPRUCE_LOG;
            default -> Blocks.OAK_LOG;
        };
        for (int side = 0; side < 4; side++) {
            for (int along = -1; along <= 1; along++) {
                int dx = side == 0 ? along : side == 1 ? along : side == 2 ? BENCH_RING : -BENCH_RING;
                int dz = side == 0 ? -BENCH_RING : side == 1 ? BENCH_RING : along;
                BlockPos at = fire.offset(dx, 0, dz);
                BlockState here = level.getBlockState(at);
                if (!here.canBeReplaced() || !here.getFluidState().isEmpty() || !level.getBlockState(at.above()).isAir()
                        || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
                level.setBlock(at, log.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                        side < 2 ? Direction.Axis.X : Direction.Axis.Z), Block.UPDATE_ALL);
            }
        }
        v.town.benches = true;
        ShopWorld.get(level).setDirty();
    }

    /** The places round the fire: the ends of the benches, then standing at the corners; without benches, all stand. */
    private static List<Spot> spots(ServerLevel level, BlockPos fire) {
        List<Spot> out = new ArrayList<>();
        for (int along : new int[] {-1, 1}) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos log = fire.relative(side, BENCH_RING).relative(side.getClockWise(), along);
                if (!level.getBlockState(log).is(BlockTags.LOGS) || !level.getBlockState(log.above()).isAir()) continue;
                BlockPos stand = CustomerVisits.standable(level, log.relative(side.getOpposite()));
                if (stand != null) out.add(new Spot(stand, log));
            }
        }
        if (out.isEmpty()) {
            for (BlockPos s : seats(level, fire)) out.add(new Spot(s, null));
            return out;
        }
        for (int[] o : new int[][] {{2, 2}, {-2, -2}, {2, -2}, {-2, 2}}) {
            BlockPos s = CustomerVisits.standable(level, fire.offset(o[0], 0, o[1]));
            if (s != null) out.add(new Spot(s, null));
        }
        return out;
    }

    private static boolean hasBench(ServerLevel level, BlockPos fire) { return spots(level, fire).stream().anyMatch(s -> s.log != null); }

    /** Just over the benches of this village's fire: nowhere to stand. */
    static List<BlockPos> benchTops(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos fire = v.town.fire;
        if (fire == null || !level.isLoaded(fire)) return out;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int along = -1; along <= 1; along++) {
                BlockPos log = fire.relative(side, BENCH_RING).relative(side.getClockWise(), along);
                if (level.getBlockState(log).is(BlockTags.LOGS)) out.add(log.above());
            }
        }
        return out;
    }

    /** Whether this log is one of the benches of a village's fire. */
    private static boolean isBench(ServerLevel level, BlockPos pos) { return fireOf(level, pos).isPresent(); }

    /** The fire this log is a bench of. */
    private static Optional<BlockPos> fireOf(ServerLevel level, BlockPos pos) {
        return ShopWorld.get(level).villages.values().stream().map(v -> v.town.fire).filter(f -> f != null
                && f.getY() == pos.getY()
                && Math.max(Math.abs(f.getX() - pos.getX()), Math.abs(f.getZ() - pos.getZ())) == BENCH_RING
                && Math.min(Math.abs(f.getX() - pos.getX()), Math.abs(f.getZ() - pos.getZ())) <= 1).findFirst();
    }

    /** Who broke each bench log last, until somebody asks. */
    private static final Map<BlockPos, UUID> BROKEN = new HashMap<>();

    public static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getPlayer() instanceof ServerPlayer player
                && event.getState().is(BlockTags.LOGS) && isBench(level, event.getPos())) {
            BROKEN.put(event.getPos().immutable(), player.getUUID());
        }
    }

    private static ServerPlayer breakerOf(ServerLevel level, BlockPos log) {
        UUID who = BROKEN.remove(log);
        return who == null ? null : (ServerPlayer) level.getPlayerByUUID(who);
    }

    /** The unseen seats in the world, to take them away when nobody sits on them. */
    private static final Set<Entity> SEATS = new HashSet<>();

    /**
     * Takes away the seats nobody sits on, and gets up the villagers who are at no gathering (the game was closed with
     * them sitting). Not while somebody is getting up: Minecraft is still moving them then.
     */
    private static void sweepSeats(ServerLevel level) {
        for (Entity seat : List.copyOf(SEATS)) {
            if (seat.level() != level) continue;
            // Saved sitting and not let back in (the beerman, a traveller): nobody is there, but the seat still counts them.
            if (seat.tickCount > 1 && level.isPositionEntityTicking(seat.blockPosition()) && seat.getFirstPassenger() != null
                    && level.getEntity(seat.getFirstPassenger().getId()) != seat.getFirstPassenger()) seat.ejectPassengers();
            if (seat.getFirstPassenger() instanceof Villager mc
                    && GATHERINGS.values().stream().noneMatch(g -> g.seats.containsKey(mc.getUUID()))
                    && !TavernLife.isHere(mc.getUUID()) && !OfficeLife.isIn(mc.getUUID()) && !Workers.isAtTable(mc.getUUID()) && !Auctions.isIn(mc.getUUID()) && !Travellers.is(mc) && !mc.getPersistentData().contains(Tavern.BEERMAN)) mc.stopRiding();
            // A player whose bench is broken is on their feet too.
            if (seat.getFirstPassenger() instanceof ServerPlayer player && seat.tickCount > 1) {
                BlockPos under = BlockPos.containing(seat.getX(), seat.getY() - 0.5, seat.getZ());
                if (!level.getBlockState(under).is(BlockTags.LOGS) && !TavernLife.isStool(level, under)) player.stopRiding();
            }
            if (seat.getPassengers().isEmpty() && seat.tickCount > 1) seat.discard();
            if (seat.isRemoved()) SEATS.remove(seat);
        }
    }

    /** A villager gets up from the bench, if they are on one (not from a boat). */
    static void getUp(Villager mc) {
        if (mc.getVehicle() != null && mc.getVehicle().getTags().contains(SEAT)) mc.stopRiding();
    }

    /** Somebody sits on the bench, looking at the fire: on an unseen seat. False if it is taken. */
    static boolean sit(ServerLevel level, net.minecraft.world.entity.LivingEntity who, BlockPos log, BlockPos fire) {
        int dx = fire.getX() - log.getX(), dz = fire.getZ() - log.getZ();
        return sit(level, who, log, Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST
                : dz > 0 ? Direction.SOUTH : Direction.NORTH, SEAT_HEIGHT);
    }

    /** Whether somebody sits on this block already. */
    static boolean isTaken(ServerLevel level, BlockPos at) {
        return !level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, new AABB(at).inflate(0.1),
                s -> s.getTags().contains(SEAT) && s.isVehicle()).isEmpty();
    }

    /** Somebody sits on this block, this high, looking this way. False if it is taken. */
    static boolean sit(ServerLevel level, net.minecraft.world.entity.LivingEntity who, BlockPos at, Direction looks, double height) {
        return sit(level, who, at, looks, height, 0);
    }

    /** @param forward how much nearer than the middle of the block, the way they look */
    static boolean sit(ServerLevel level, net.minecraft.world.entity.LivingEntity who, BlockPos at, Direction looks, double height, double forward) {
        if (isTaken(level, at)) return false;
        var seat = new net.minecraft.world.entity.decoration.ArmorStand(level, at.getX() + 0.5 + looks.getStepX() * forward,
                at.getY() + height, at.getZ() + 0.5 + looks.getStepZ() * forward);
        seat.setInvisible(true);
        seat.setNoGravity(true);
        seat.setInvulnerable(true);
        seat.setSilent(true);
        seat.addTag(SEAT);
        CompoundTag marker = new CompoundTag();
        seat.addAdditionalSaveData(marker);
        marker.putBoolean("Marker", true);
        seat.readAdditionalSaveData(marker);
        float yaw = looks.toYRot();
        seat.setYRot(yaw);
        seat.setYBodyRot(yaw);
        if (!level.addFreshEntity(seat)) return false;
        if (!who.startRiding(seat, true)) {
            seat.discard();
            return false;
        }
        who.setYBodyRot(yaw);
        if (who instanceof Villager mc) {
            // The body took the way they had come, and the head cannot turn far from it: it was askew all evening (Marc, 1 Jan).
            mc.setYRot(yaw);
            mc.setYHeadRot(yaw);
            mc.getNavigation().stop();
        }
        return true;
    }

    /** Where the seat stands over the log, so that the player sitting on it sits on the log. */
    private static final double SEAT_HEIGHT = 1.0;

    /** Notes every seat, also those saved with the world: {@link #sweepSeats} takes them away. */
    public static void onEntityJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity().getTags().contains(SEAT)) SEATS.add(event.getEntity());
    }

    /** A villager sits on the first bench log with a place, and how many sit by the fire (for the game tests). */
    public static boolean trySit(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        return spots(level, v.town.fire).stream().anyMatch(s -> s.log != null && sit(level, mc, s.log, v.town.fire));
    }

    /** How many unseen seats there are round this bell (for the game tests). */
    public static long seatsIn(ServerLevel level, BlockPos bell) {
        return SEATS.stream().filter(s -> s.level() == level && !s.isRemoved() && s.blockPosition().closerThan(bell, 200)).count();
    }

    // ---------------------------------------------------------------- the chronicle

    /** What the chronicle says of one entry, without the date. */
    static Component line(ServerLevel level, Chronicle.Entry e) {
        String key = "busybusiness.chronicle." + e.kind().name().toLowerCase(Locale.ROOT);
        return switch (e.kind()) {
            case SEASON -> {
                String[] parts = e.extra().split(":");
                Calendar.Season s = Calendar.Season.valueOf(parts[0]);
                yield Component.translatable(key, season(s), parts.length > 1 ? parts[1] : "");
            }
            case FEAST -> Component.translatable(key, Feasts.name(e.extra()));
            case PLAYER_NEIGHBOUR, PLAYER_HONOURED, PLAYER_RACE_WON, PLAYER_OPENED_SHOP, PLAYER_JAILED, PLAYER_ESCAPED -> Component.translatable(key, playerName(level, e.who()));
            case PLAYER_WEDDING -> Component.translatable(key, playerName(level, e.who()), e.name());
            case GREW, SHRANK -> Component.translatable(key, Component.translatable(
                    "busybusiness.size." + e.extra().toLowerCase(Locale.ROOT)));
            case RAID_REPELLED, ASSAULT_REPELLED -> {
                List<String> names = new ArrayList<>();
                for (String n : e.other().split(", ")) {
                    if (n.startsWith("@")) names.add(playerName(level, UUID.fromString(n.substring(1))));
                }
                yield names.isEmpty() ? Component.translatable(key + "_alone") : Component.translatable(key, String.join(", ", names));
            }
            case GOOD_PILLAGER_CAME, TRAITOR_MARKED -> Component.translatable(key, e.name());
            case BOUGHT_LAND -> Component.translatable(key, e.name(), e.extra());
            case LIBERATED -> e.who() == null ? Component.translatable(key + "_alone")
                    : Component.translatable(key, playerName(level, e.who()));
            case CAMPAIGN, SNAP_ELECTION -> {
                List<String> names = new ArrayList<>();
                for (String n : e.other().split(", ")) {
                    names.add(n.startsWith("@") ? playerName(level, UUID.fromString(n.substring(1))) : n);
                }
                yield Component.translatable(key, String.join(", ", names));
            }
            case ELECTED -> {
                String[] parts = e.extra().split("\\|", -1);
                String[] votes = parts[0].split("/");
                yield Component.translatable(key, e.name().isEmpty() ? playerName(level, e.who()) : e.name(),
                        votes[0], votes.length > 1 ? votes[1] : "", lawsLine(parts.length > 1 ? parts[1] : ""));
            }
            case LAWS_CHANGED -> Component.translatable(key, playerName(level, e.who()), lawsLine(e.extra()));
            case WORKS_ORDERED -> Component.translatable(key, playerName(level, e.who()),
                    io.github.marcbalastegui.busybusiness.core.econ.Money.format(Long.parseLong(e.extra())));
            case EXODUS -> {
                String[] parts = e.extra().split(":");
                yield Component.translatable(key, Component.translatable("busybusiness.exodus.cause."
                        + parts[0].toLowerCase(Locale.ROOT)), parts.length > 1 ? parts[1] : "");
            }
            case MOVED_IN -> Component.translatable(key, e.name(),
                    io.github.marcbalastegui.busybusiness.core.region.Camp.CAMP.equals(e.other())
                            ? Component.translatable("busybusiness.hiker.from_camp") : Component.literal(e.other()));
            default -> Component.translatable(key, e.name(), e.other());
        };
    }

    static String playerName(ServerLevel level, UUID id) {
        if (id == null) return "?";
        var online = level.getServer().getPlayerList().getPlayer(id);
        if (online != null) return online.getGameProfile().getName();
        var cache = level.getServer().getProfileCache();
        return cache == null ? "?" : cache.get(id).map(p -> p.getName()).orElse("?");
    }

    /** The laws, as words: "impuestos bajos y toque de queda", or "ninguna ley". */
    static Component lawsLine(String laws) {
        List<String> names = java.util.Arrays.stream(laws.split(",")).filter(s -> !s.isBlank()).toList();
        if (names.isEmpty()) return Component.translatable("busybusiness.law.none");
        Component out = Component.translatable("busybusiness.law." + names.get(0).toLowerCase(Locale.ROOT));
        if (names.size() > 1) {
            out = Component.translatable("busybusiness.law.and", out,
                    Component.translatable("busybusiness.law." + names.get(1).toLowerCase(Locale.ROOT)));
        }
        return out;
    }

    /** Where the town hall's door is (outside it), if the village has its own. */
    public static Optional<BlockPos> hallDoor(ShopWorld.VillageEntry v) {
        return Optional.ofNullable(v.town.hall).map(h -> v.town.hallDoor());
    }

    /** Where the election board stands: before the town hall, left of the door. */
    public static Optional<BlockPos> board(ShopWorld.VillageEntry v) {
        return Optional.ofNullable(v.town.hall).map(h -> v.town.board());
    }

    private static void putUpBoard(ServerLevel level, Places t) {
        BlockPos at = t.board();
        if (!level.getBlockState(at).canBeReplaced()) return;
        // Whatever took it may have left a hole: the ground is filled before it goes up again.
        if (!level.getBlockState(at.below()).isSolid()) level.setBlock(at.below(), Blocks.COARSE_DIRT.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(at, ModContent.ELECTION_BOARD.get().defaultBlockState()
                .setValue(io.github.marcbalastegui.busybusiness.block.ElectionBoardBlock.FACING,
                        t.hall.facing("board", Direction.NORTH)), Block.UPDATE_ALL);
    }

    /** Whether this is the chronicle of some village. */
    public static boolean isChronicle(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && stack.has(DataComponents.CUSTOM_DATA)
                && stack.get(DataComponents.CUSTOM_DATA).contains(CHRONICLE);
    }

    private static boolean isChronicleOf(ItemStack stack, ShopWorld.VillageEntry v) {
        return isChronicle(stack) && stack.get(DataComponents.CUSTOM_DATA).copyTag().getLong(CHRONICLE) == v.bell.asLong();
    }

    /** Gives the player the village's chronicle, unless they carry it already. Returns whether it was given. */
    public static boolean giveChronicle(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        if (v.life == null) return false;
        for (ItemStack s : player.getInventory().items) if (isChronicleOf(s, v)) return false;
        if (isChronicleOf(player.getOffhandItem(), v)) return false;
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = new CompoundTag();
        tag.putLong(CHRONICLE, v.bell.asLong());
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("busybusiness.chronicle.title", v.village.name())
                .withStyle(s -> s.withItalic(false)));
        writeChronicle(level, book, v);
        if (!player.getInventory().add(book)) player.drop(book, false);
        player.sendSystemMessage(Component.translatable("busybusiness.chronicle.given"));
        return true;
    }

    /** The pages of the chronicle, as they are now: the first entry, then the latest that fit in a book. */
    private static void writeChronicle(ServerLevel level, ItemStack book, ShopWorld.VillageEntry v) {
        List<Chronicle.Entry> all = v.life.chronicle().entries();
        int room = PER_PAGE * (MAX_PAGES - 1);
        List<Chronicle.Entry> entries = new ArrayList<>();
        if (all.size() > room) {
            entries.add(all.get(0));
            entries.addAll(all.subList(all.size() - room + 1, all.size()));
        } else {
            entries.addAll(all);
        }
        List<Filterable<Component>> pages = new ArrayList<>();
        Component traditions = Traditions.line(v);
        if (traditions != null && !entries.isEmpty()) {
            pages.add(Filterable.passThrough(Component.empty().append(Component.literal(Regions.name(v))
                    .withStyle(net.minecraft.ChatFormatting.BOLD)).append("\n\n").append(traditions)));
        }
        for (int i = 0; i < entries.size(); i += PER_PAGE) {
            var page = Component.empty();
            for (int j = i; j < Math.min(entries.size(), i + PER_PAGE); j++) {
                Chronicle.Entry e = entries.get(j);
                if (j > i) page.append("\n\n");
                page.append(day(e.day()).copy().withStyle(net.minecraft.ChatFormatting.BOLD)).append(": ")
                        .append(line(level, e));
            }
            pages.add(Filterable.passThrough(page));
        }
        if (pages.isEmpty()) pages.add(Filterable.passThrough(Component.translatable("busybusiness.chronicle.empty")));
        String name = Regions.name(v);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(name.length() > 32 ? name.substring(0, 32) : name), name, 0, pages, true));
    }

    /** Opening a chronicle brings it up to date first (DESIGN.md 6). */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        if (!isChronicle(stack)) return;
        BlockPos bell = BlockPos.of(stack.get(DataComponents.CUSTOM_DATA).copyTag().getLong(CHRONICLE));
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(bell);
        if (v == null || v.life == null) return;
        writeChronicle(level, stack, v);
        player.containerMenu.broadcastChanges();
    }

    /** The lectern of the town hall hands out the chronicle. */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (state.is(BlockTags.LOGS) && !player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                && !player.isPassenger() && isBench(level, pos)) {
            fireOf(level, pos).ifPresent(f -> sit(level, player, pos, f));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        // A stool of the tavern, the same.
        if (state.getBlock() instanceof StairBlock && !player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && !player.isPassenger()) {
            Optional<Direction> looks = TavernLife.stoolAt(level, pos);
            if (looks.isPresent() && sit(level, player, pos, looks.get(), 0.5, CardGame.isSeat(level, pos) ? CardGame.BACK : 0)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }
        if (!state.is(Blocks.LECTERN) || state.getValue(BlockStateProperties.HAS_BOOK)) return;
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.town.hall == null || !lecternOf(v.town).equals(pos)) continue;
            if (!giveChronicle(level, player, v)) player.sendSystemMessage(Component.translatable("busybusiness.chronicle.have"));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
    }
}
