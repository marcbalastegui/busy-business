package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.life.Hospital;
import io.github.marcbalastegui.busybusiness.world.AgencyService;
import io.github.marcbalastegui.busybusiness.world.Infirmary;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The hospital (Marc, 27 Dec) in a real world without a head: its building, its people, its patients and its suppliers. */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HospitalGameTests {
    private HospitalGameTests() {}

    private static Villager one(net.minecraft.server.level.ServerLevel level, BlockPos bell, net.minecraft.world.entity.npc.VillagerProfession trade) {
        return level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(bell).inflate(70, 20, 70), x -> x.isAlive() && x.getVillagerData().getProfession() == trade)
                .stream().findFirst().orElse(null);
    }

    /** It is put up whole, its people come, somebody badly hurt walks to a bed and lies in it, heals there and leaves. */
    @GameTest(template = "floor", batch = "busybusiness_hospital_beds", timeoutTicks = 4000)
    public static void theHospitalTakesInTheWounded(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = ShopGameTests.meadow(level, 131600, 12600);
        List<Villager> people = ShopGameTests.hamlet(helper, bell, 12, 1500);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        long day = Math.floorDiv(level.getDayTime(), 24000L);
        Villager hurt = people.get(3), atHome = people.get(4);
        var step = new Object() { int n; long at; };
        helper.succeedWhen(() -> {
            if (world.villages().get(bell) == null || world.villages().get(bell).village.villagers().size() < people.size()) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v != null && v.life == null && v.village.villagers().size() >= people.size()) io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
            helper.assertTrue(v != null && v.life != null && v.village.villagers().size() >= 12, "the village is known");
            if (step.n == 0) {
                BlockPos door = Infirmary.build(level, v).orElse(null);
                if (door == null) helper.fail("there is room for it on a meadow");
                for (int i = 0; i < 10; i++) {
                    BlockPos bed = Infirmary.bed(v, i);
                    var s = level.getBlockState(bed);
                    helper.assertTrue(s.is(ModContent.HOSPITAL_BED.get()) && s.getValue(BedBlock.PART) == BedPart.HEAD, "bed " + i + " " + s);
                    var foot = level.getBlockState(bed.relative(BedBlock.getConnectedDirection(s)));
                    helper.assertTrue(foot.is(ModContent.HOSPITAL_BED.get()) && foot.getValue(BedBlock.PART) == BedPart.FOOT, "the foot of bed " + i + " " + foot);
                }
                var poi = level.getPoiManager().getInRange(h -> true, door, 40, PoiManager.Occupancy.ANY).filter(r -> Infirmary.isInside(v, r.getPos())).toList();
                helper.assertTrue(poi.isEmpty(), "nothing in it is a home or gives a trade: " + poi.stream().map(r -> r.getPoiType() + " " + r.getPos()).toList());
                helper.assertTrue(Infirmary.staff(level, v) == 3, "with nobody idle, three come from outside");
                helper.assertTrue(Infirmary.staff(level, v) == 0, "and no more");
                ShopService.liveDays(level, world, v, 1, null); // they are written in the books
                helper.assertTrue(v.life.hospital().beds() == 10, "ten beds: " + Infirmary.report(level, v));
                hurt.setHealth(20);
                hurt.hurt(level.damageSources().generic(), 16);
                helper.assertTrue(v.life.hospital().isPatient(hurt.getUUID()) && v.life.person(hurt.getUUID()).orElseThrow().woundDays() == 8, "a bad blow is a wound: " + Infirmary.report(level, v));
                v.life.wound(atHome.getUUID(), 0);
                helper.assertTrue(!v.life.person(atHome.getUUID()).orElseThrow().isWounded(), "the others are well");
                level.setDayTime(day * 24000L + 1500);
                step.at = level.getGameTime();
                step.n = 1;
            }
            if (step.n > 0 && level.getGameTime() % 200 == 0) BusyBusiness.LOGGER.info("The hospital, step {}: {} {}, {}", step.n, hurt.blockPosition().toShortString(), hurt.getBrain().getActiveNonCoreActivity(), Infirmary.report(level, v));
            if (step.n == 1) {
                if (level.getGameTime() - step.at > 2200) helper.fail("not in bed: " + Infirmary.report(level, v));
                helper.assertTrue(hurt.isSleeping() && Infirmary.isInside(v, hurt.blockPosition()), "in bed: " + Infirmary.report(level, v));
                BusyBusiness.LOGGER.info("The hospital: in bed after {} ticks, {}", level.getGameTime() - step.at, Infirmary.report(level, v));
                step.at = level.getGameTime();
                step.n = 2;
            }
            if (step.n == 2) {
                level.setDayTime(day * 24000L + 5500);
                Villager nurse = one(level, bell, ModContent.NURSE.get()), doctor = one(level, bell, ModContent.DOCTOR.get()), apothecary = one(level, bell, ModContent.APOTHECARY.get());
                if (level.getGameTime() - step.at > 1200) helper.fail("not at work: " + Infirmary.report(level, v));
                helper.assertTrue(level.getGameTime() - step.at > 300 && hurt.isSleeping(), "they stay in bed");
                for (Villager x : List.of(nurse, doctor, apothecary)) helper.assertTrue(Infirmary.isInside(v, x.blockPosition()), "at work: " + Infirmary.report(level, v));
                helper.assertTrue(hurt.getHealth() > 4, "getting better: " + hurt.getHealth());
                hurt.hurt(level.damageSources().generic(), 1);
                helper.assertTrue(!hurt.isSleeping(), "whoever is hit in bed wakes up");
                step.at = level.getGameTime();
                step.n = 3;
            }
            if (step.n == 3) {
                if (level.getGameTime() - step.at > 1300) helper.fail("not back in bed: " + Infirmary.report(level, v));
                helper.assertTrue(level.getGameTime() - step.at > 60 && hurt.isSleeping(), "and lies down again: " + Infirmary.report(level, v));
                for (int i = 0; i < 8 && v.life.hospital().isPatient(hurt.getUUID()); i++) ShopService.liveDays(level, world, v, 1, null);
                helper.assertTrue(!v.life.person(hurt.getUUID()).orElseThrow().isWounded(), "healed: " + Infirmary.report(level, v));
                step.at = level.getGameTime();
                step.n = 4;
            }
            helper.assertTrue(level.getGameTime() - step.at > 45 && !hurt.isSleeping() && !hurt.isNoAi(), "and up: " + Infirmary.report(level, v));
            helper.assertTrue(hurt.getHealth() == hurt.getMaxHealth(), "as well as ever");
            ShopGameTests.raze(helper, bell);
        });
    }

    /** A player's shop of remedies signs with the apothecary, the hospital takes what was agreed, and the doctor cures them for a price. */
    @GameTest(template = "floor", batch = "busybusiness_hospital_deal", timeoutTicks = 1500)
    public static void aPlayerSuppliesTheHospitalAndIsCured(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = ShopGameTests.meadow(level, 132200, 12600);
        List<Villager> people = ShopGameTests.hamlet(helper, bell, 10, 1500);
        people.get(1).setVillagerData(people.get(1).getVillagerData().setProfession(ModContent.CLERK.get()));
        people.get(1).setVillagerXp(1); // without a desk they would lose the trade
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        var once = new Object() { RuntimeException wrong; };
        helper.succeedWhen(() -> {
            if (once.wrong != null) throw once.wrong; // it is all done in one go: the first thing that went wrong
            if (world.villages().get(bell) == null || world.villages().get(bell).village.villagers().size() < people.size()) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v != null && v.life == null && v.village.villagers().size() >= people.size()) io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
            helper.assertTrue(v != null && v.life != null && v.village.villagers().size() >= 10, "the village is known");
            try {
            // Its shop, by the bell.
            BlockPos counter = bell.offset(3, 0, 3);
            level.setBlockAndUpdate(counter, ModContent.COUNTER.get().defaultBlockState());
            level.setBlockAndUpdate(counter.east(), ModContent.STOREROOM.get().defaultBlockState());
            StoreroomBlockEntity room = (StoreroomBlockEntity) level.getBlockEntity(counter.east());
            room.setItem(0, new ItemStack(ModContent.BANDAGE.get(), 20));
            ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
            var r = AgencyService.register(level, people.get(1), player.getUUID(), ShopGameTests.name("Botica"), DefaultCatalog.REMEDIES);
            if (!r.ok()) helper.fail("the sector of remedies can be had: " + r.message().getString());
            ShopWorld.ShopEntry shop = world.shops().get(counter);
            if (shop.shop == null) helper.fail("the shop opens");
            Villager banker = people.get(2);
            banker.setVillagerData(banker.getVillagerData().setProfession(ModContent.BANKER.get()));
            banker.setVillagerXp(1);
            var bank = io.github.marcbalastegui.busybusiness.world.BankService.openAccount(level, banker, player);
            if (!bank.ok()) helper.fail("an account: " + bank.message().getString());
            player.setPos(people.get(0).position());
            var stall = io.github.marcbalastegui.busybusiness.world.TownHallService.rentStall(level, people.get(0), player, counter);
            if (!stall.ok()) helper.fail("a stall: " + stall.message().getString());
            for (int i = 0; i < 4 && !shop.shop.hasPremises(); i++) ShopService.liveDays(level, world, v, 1, null);
            if (!shop.shop.hasPremises()) helper.fail("its own stall");
            if (Infirmary.build(level, v).isEmpty()) helper.fail("room for it");
            Infirmary.staff(level, v);
            ShopService.liveDays(level, world, v, 1, null);
            if (!v.life.hospital().isOpen() || v.life.hospital().beds() == 0) helper.fail("open");
            Villager apothecary = one(level, bell, ModContent.APOTHECARY.get()), doctor = one(level, bell, ModContent.DOCTOR.get());

            if (Infirmary.sign(player, bell.asLong(), counter.asLong(), DefaultCatalog.BANDAGE) != 0 && player.distanceTo(apothecary) > 16) helper.fail("not from afar");
            player.setPos(apothecary.position());
            if (Infirmary.sign(player, bell.asLong(), counter.asLong(), DefaultCatalog.BANDAGE) != 1) helper.fail("signed");
            if (Infirmary.sign(player, bell.asLong(), counter.asLong(), DefaultCatalog.BANDAGE) != 0) helper.fail("only once");
            if (Infirmary.sign(player, bell.asLong(), counter.asLong(), "minecraft:bread") != 0) helper.fail("not what the shop has no licence for");
            v.village.addToTreasury(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(100));
            Hospital.Contract c = v.life.hospital().contracts().get(0);
            int before = room.getItem(0).getCount();
            long till = shop.shop.till();
            // At night a neighbour may help themself to a part of it.
            java.util.function.LongSupplier stolen = () -> v.life.justice().thefts().stream().filter(t -> t.shop().equals(shop.shop.id()) && t.good() == null && !t.caught()).mapToLong(t -> t.cents()).sum();
            long taken = stolen.getAsLong();
            ShopService.liveDays(level, world, v, 1, null);
            int now = room.getItem(0).getCount();
            if (now > before - c.perDay()) helper.fail("it takes them from the storeroom: " + before + " " + now);
            if (shop.shop.till() + stolen.getAsLong() - taken < till + c.perDay() * c.price()) helper.fail("and pays into the till: " + shop.shop.till());
            if (shop.supplyCards.stream().noneMatch(n -> n.kind().equals("hospital"))) helper.fail("it is noted at the counter");

            player.setPos(doctor.position());
            player.setHealth(player.getMaxHealth());
            player.removeAllEffects();
            if (Infirmary.price(player) != 0 || Infirmary.heal(player, bell.asLong()) != 0) helper.fail("nothing to cure");
            player.setHealth(9);
            player.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600));
            if (Infirmary.price(player) != 5) helper.fail("three for the health and two for the poison: " + Infirmary.price(player));
            player.getInventory().clearContent();
            if (Infirmary.heal(player, bell.asLong()) != 0 || player.getHealth() != 9) helper.fail("not for free");
            player.getInventory().add(new ItemStack(Items.EMERALD, 8));
            if (Infirmary.heal(player, bell.asLong()) != 5) helper.fail("cured");
            if (player.getHealth() != player.getMaxHealth() || player.hasEffect(MobEffects.POISON) || !player.hasEffect(MobEffects.NIGHT_VISION)) helper.fail("only what is bad goes");
            if (player.getInventory().countItem(Items.EMERALD) != 3) helper.fail("and paid: " + player.getInventory().countItem(Items.EMERALD));

            // It is there when the world is loaded again.
            var saved = world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
            if (!saved.toString().contains("hospital")) helper.fail("saved");
            ShopGameTests.raze(helper, bell);
            } catch (RuntimeException e) {
                once.wrong = e;
                throw e;
            }
        });
    }
}
