package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.network.BarterActionPayload;
import io.github.marcbalastegui.busybusiness.world.Neighbours;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import io.github.marcbalastegui.busybusiness.world.Town;
import io.github.marcbalastegui.busybusiness.world.TownStructure;
import io.github.marcbalastegui.busybusiness.world.Tribe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.List;

/** The village of the tribe (Marc, 27 Dec) in a real world without a head: its trees, its bridges and who lives up there. */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TribeGameTests {
    private TribeGameTests() {}

    /** The runner only says that it failed: why goes to the log. */
    private static void fail(GameTestHelper helper, String why) {
        BusyBusiness.LOGGER.info("The tribe, not yet: {}", why);
        helper.fail(why);
    }

    /**
     * The world is kept between runs, and a village put on top of the one of the last run climbs a few blocks each time,
     * with the old beds under it: these chunks become again like one that nobody has touched.
     */
    private static void clear(ServerLevel level, List<ChunkPos> chunks) {
        var untouched = level.getChunk(2300, 1800).getSections();
        for (ChunkPos cp : chunks) {
            var chunk = level.getChunk(cp.x, cp.z);
            List.copyOf(chunk.getBlockEntities().keySet()).forEach(chunk::removeBlockEntity);
            level.getPoiManager().getInChunk(k -> true, cp, PoiManager.Occupancy.ANY).map(PoiRecord::getPos).toList().forEach(level.getPoiManager()::remove);
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                sections[i] = new LevelChunkSection(level.registryAccess().registryOrThrow(Registries.BIOME));
                for (int b = 0; b < 4096 && !untouched[i].hasOnlyAir(); b++) {
                    sections[i].setBlockState(b & 15, b >> 8, b >> 4 & 15, untouched[i].getBlockState(b & 15, b >> 8, b >> 4 & 15), false);
                }
            }
            Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
            chunk.setUnsaved(true);
        }
    }

    /** The floors of the trees are this much over the ground, at least. */
    private static final int UP = 6;
    /** They gather round the fire until 16000: past that, everybody goes to bed. And how long they have for it. */
    private static final int LATE = 16050, IN_BED = 4500;

    /** It has none of what the other villages have, says so, and nobody else gets its layouts. */
    @GameTest(template = "floor", batch = "busybusiness_tribe_layouts", timeoutTicks = 200)
    public static void theTribeHasAVillageOfItsOwn(GameTestHelper helper) {
        var own = TownStructure.layouts("tribe");
        helper.assertTrue(!own.isEmpty() && own.stream().allMatch(n -> n.startsWith("tribe_")), "of the tribe: " + own);
        for (String other : List.of("plains", "desert", "savanna", "taiga", "snowy", "west")) {
            helper.assertTrue(TownStructure.layouts(other).stream().noneMatch(own::contains), other + " has one of the tribe's");
        }
        for (String name : own) {
            var kinds = TownStructure.kinds(name);
            for (String k : List.of("square", "barter", "healer")) helper.assertTrue(kinds.getKey().contains(k), name + " has no " + k);
            for (String k : List.of("hall", "cell", "cemetery", "temple", "tavern", "market", "producers", "golems")) {
                helper.assertTrue(!kinds.getKey().contains(k) && kinds.getValue().contains(k), name + " does not say it goes without a " + k);
            }
        }
        helper.succeed();
    }

    /**
     * Every bed and place can be walked to. Then all of them are taken down to the fire at night, and everybody
     * who has a bed ends up asleep in it, most of them in the trees: they have gone up by themselves, and nobody has died of it.
     */
    @GameTest(template = "floor", batch = "busybusiness_tribe_ring", timeoutTicks = 6500)
    public static void theTribeGoesUpToItsBeds(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new ChunkPos(2200, 1800);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        AABB all = new AABB(middle).inflate(150, 60, 150);
        long began = level.getGameTime(), day = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000;
        var step = new Object() { int n, people; long from; BlockPos bell; ShopWorld.VillageEntry v; };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            level.setDayTime(step.n < 3 ? day + 3000 + t : day + LATE + level.getGameTime() - step.from);
            if (step.n == 0 && t > 60) {
                level.getEntitiesOfClass(Entity.class, all, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                clear(level, chunks);
                step.bell = TownStructure.layOut(level, "tribe_ring", "tribe", 1, middle);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(step.bell);
                if (step.v == null) return;
                Neighbours.start(level, step.v);
                step.n = 2;
            }
        });
        helper.succeedWhen(() -> {
            long t = level.getGameTime() - began;
            helper.assertTrue(step.n >= 2 && t > 700 && (step.n == 3 || t % 200 == 0), "it is not a village yet: " + step.n + ", bell " + step.bell);
            var people = level.getEntitiesOfClass(Villager.class, new AABB(step.bell).inflate(90, 40, 90), Entity::isAlive);
            if (step.n == 2) {
                var wrong = Town.outOfReach(level, step.v, ShopGameTests.walked(level, step.bell.offset(0, -1, 3), 75)).stream()
                        .filter(w -> !w.equals("no town hall")).toList();
                if (!wrong.isEmpty()) fail(helper, wrong.size() + " out of reach: " + wrong.stream().limit(20).toList());
                if (people.size() < 12) fail(helper, "only " + people.size() + " people");
                // Not one day later either: that is when a village puts up what it is missing.
                if (!Town.build(level, step.v).isEmpty() || step.v.town.hasHall() || step.v.town.hasTavern() || step.v.town.hasTemple()) fail(helper, "it has put up a building of the other villages");
                if (!step.v.life.culture().equals("tribe")) fail(helper, "it is of " + step.v.life.culture());
                if (!level.getEntitiesOfClass(IronGolem.class, new AABB(step.bell).inflate(20)).isEmpty()) fail(helper, "a golem");
                step.people = people.size();
                for (int i = 0; i < people.size(); i++) {
                    Villager mc = people.get(i);
                    if (mc.isSleeping()) mc.stopSleeping();
                    mc.teleportTo(step.bell.getX() + 0.5 + i % 5 - 2, step.bell.getY() - 1, step.bell.getZ() + 2.5 + i / 5);
                }
                step.from = level.getGameTime();
                step.n = 3;
            }
            long asleep = people.stream().filter(mc -> mc.isSleeping() && mc.getY() > step.bell.getY() + UP - 2).count();
            boolean enough = asleep >= step.people * 0.7 && people.stream()
                    .noneMatch(mc -> !mc.isSleeping() && mc.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME));
            if (enough || level.getGameTime() - step.from == IN_BED) {
                people.stream().filter(mc -> !mc.isSleeping()).forEach(mc -> BusyBusiness.LOGGER.info("Not in bed: {} {} at {}, home {}, health {}, bell " + step.bell, mc.getName().getString(), mc.isBaby(), mc.blockPosition().subtract(step.bell),
                        mc.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME).map(h -> h.pos().subtract(step.bell) + " " + level.getBlockState(h.pos())), mc.getHealth()));
            }
            helper.assertTrue(enough, asleep + " asleep in the trees, of " + people.size());
            helper.assertTrue(people.size() >= step.people, people.size() + " left of " + step.people);
            for (BlockPos p : BlockPos.betweenClosed(step.bell.offset(-60, -3, -60), step.bell.offset(60, 32, 60))) {
                var s = level.getBlockState(p);
                if (s.is(Blocks.LIME_TERRACOTTA) || s.is(Blocks.GREEN_TERRACOTTA) || s.is(Blocks.LIGHT_GRAY_TERRACOTTA) || s.is(Blocks.OAK_PLANKS)) fail(helper, s + " at " + p.subtract(step.bell));
            }
            BusyBusiness.LOGGER.info("The tribe: {} of {} asleep up there after {} ticks, least health {}", asleep, step.people, level.getGameTime() - step.from,
                    people.stream().map(Villager::getHealth).min(Float::compare).orElse(0f));
            level.getEntitiesOfClass(Entity.class, all, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
            world.forgetVillage(step.bell);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /**
     * One of them goes to the post by day, and a player barters there: the things change hands, the deal cannot be taken
     * twice nor from afar, there is not one emerald in it, and it is still so after saving. Then they live ten days with
     * neither stores nor hunger.
     */
    @GameTest(template = "floor", batch = "busybusiness_tribe_barter", timeoutTicks = 3500)
    public static void theTribeBartersAtItsPost(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new ChunkPos(2200, 1900);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        AABB all = new AABB(middle).inflate(150, 60, 150);
        long began = level.getGameTime(), day = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000;
        var step = new Object() { int n; BlockPos bell; ShopWorld.VillageEntry v; };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            level.setDayTime(day + 2000 + t);
            if (step.n == 0 && t > 60) {
                level.getEntitiesOfClass(Entity.class, all, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                clear(level, chunks);
                step.bell = TownStructure.layOut(level, "tribe_ring", "tribe", 0, middle);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                step.v = world.villages().get(step.bell);
                if (step.v == null) return;
                Neighbours.start(level, step.v);
                step.n = 2;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2, "it is not a village yet");
            Villager mc = Tribe.atThePost(level, step.bell).orElse(null);
            helper.assertTrue(mc != null, "nobody is at the post");
            var v = step.v;
            var bag = player.getInventory();
            bag.clearContent();
            bag.add(new ItemStack(Items.IRON_INGOT, 10));
            bag.add(new ItemStack(Items.BREAD, 5));
            player.setPos(mc.getX(), mc.getY(), mc.getZ() + 2.5);

            // Vanilla's own trades never open, with whoever it is.
            var other = level.getEntitiesOfClass(Villager.class, new AABB(step.bell).inflate(90, 40, 90), x -> x != mc && x.isAlive() && !x.isBaby()).get(0);
            for (Villager x : List.of(mc, other)) {
                player.interactOn(x, net.minecraft.world.InteractionHand.MAIN_HAND);
                if (x.getTradingPlayer() != null || player.containerMenu != player.inventoryMenu) fail(helper, "it trades for emeralds");
            }

            var shown = Tribe.payload(v, mc, player, "minecraft:iron_ingot", 5, Component.empty());
            if (shown.trust() != 0 || shown.deals().isEmpty()) fail(helper, "nothing for five ingots: " + shown);
            Deal deal = shown.deals().get(0);
            var ware = BuiltInRegistries.ITEM.get(ResourceLocation.parse(deal.ware()));
            int stock = Tribe.tradeOf(v).stock(deal.ware());
            var take = new BarterActionPayload(mc.getId(), deal.good(), deal.takes(), deal.ware(), deal.gives());
            var better = new BarterActionPayload(mc.getId(), deal.good(), deal.takes(), deal.ware(), deal.gives() + 1);
            Tribe.act(player, better);
            if (bag.countItem(Items.IRON_INGOT) != 10 || bag.countItem(ware) != 0) fail(helper, "a deal nobody offered");
            Vec3 here = player.position();
            player.setPos(here.x + 30, here.y, here.z);
            Tribe.act(player, take);
            if (bag.countItem(Items.IRON_INGOT) != 10) fail(helper, "from afar");
            player.setPos(here);
            Tribe.act(player, take);
            if (bag.countItem(Items.IRON_INGOT) != 10 - deal.takes() || bag.countItem(ware) != deal.gives()) fail(helper, "the things did not change hands: " + bag.items);
            if (Tribe.tradeOf(v).stock(deal.ware()) != stock - deal.gives()) fail(helper, "their stock is the same");

            // The bread they take is shared out among them; without the things there is no deal.
            var bread = Tribe.payload(v, mc, player, "minecraft:bread", 5, Component.empty()).deals().stream().findFirst().orElse(null);
            if (bread == null) fail(helper, "nothing for the bread");
            double had = v.village.villagers().stream().mapToDouble(x -> x.atHome("minecraft:bread")).sum();
            Tribe.act(player, new BarterActionPayload(mc.getId(), bread.good(), bread.takes(), bread.ware(), bread.gives()));
            double has = v.village.villagers().stream().mapToDouble(x -> x.atHome("minecraft:bread")).sum();
            if (Math.abs(has - had - bread.takes()) > 1e-6) fail(helper, "the bread was not shared out: " + had + ", " + has);
            bag.clearContent();
            var next = Tribe.tradeOf(v).offer(player.getUUID(), "minecraft:coal", 16);
            if (!next.isEmpty()) Tribe.act(player, new BarterActionPayload(mc.getId(), "minecraft:coal", next.get(0).takes(), next.get(0).ware(), next.get(0).gives()));
            if (next.isEmpty() || !bag.isEmpty()) fail(helper, "something for nothing: " + bag.items);

            // Ten days: they trust the player from the next one, eat what they grow and open no store.
            ShopService.liveDays(level, world, v, 1, null);
            double trust = Tribe.tradeOf(v).trust(player.getUUID());
            if (!(trust > 0)) fail(helper, "they do not trust the player any more than before");
            ShopWorld back = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()));
            var kept = Tribe.tradeOf(back.villages().get(step.bell));
            if (Math.abs(kept.trust(player.getUUID()) - trust) > 1e-9 || kept.stock(deal.ware()) != Tribe.tradeOf(v).stock(deal.ware())) fail(helper, "it was not saved");
            for (int i = 0; i < 9; i++) ShopService.liveDays(level, world, v, 1, null);
            if (!v.life.stores().all().isEmpty() || v.life.government().mayor() != null) fail(helper, "a store or a mayor");
            if (v.life.people().stream().anyMatch(p -> p.hunger() > 0)) fail(helper, "somebody is hungry");
            BusyBusiness.LOGGER.info("The barter: {} of {} for {} of {}, trust {}", deal.takes(), deal.good(), deal.gives(), deal.ware(), trust);
            bag.clearContent();
            level.getEntitiesOfClass(Entity.class, all, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
            world.forgetVillage(step.bell);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }
}
