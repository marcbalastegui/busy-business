package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Following a villager with the magnifier, and what the village has too much or too little of (DESIGN.md 5). */
class DiaryTest {
    private static final String BREAD = "minecraft:bread";
    private static final UUID PLAYER = new UUID(5, 5);

    private final Catalog catalog = DefaultCatalog.create();
    private final Village village = new Village("test", catalog, Tuning.defaults());

    private UUID villager(int n, String trade, long purse) {
        UUID id = new UUID(0, n);
        village.addVillager(new Villager(id, catalog.profession(trade).orElseThrow(), purse));
        return id;
    }

    private Shop bakery(long price, int stock) {
        Shop shop = new Shop("Bakery", "food");
        shop.setPrice(BREAD, price);
        shop.stock(BREAD, stock);
        shop.setPlayerPresence(1);
        village.addShop(shop);
        return shop;
    }

    @Test
    void everyCentOfTheDayIsWrittenDown() {
        UUID id = villager(1, "minecraft:librarian", 2000);
        Shop shop = bakery(50, 50);
        Diary d = village.follow(PLAYER, id, 600);
        assertEquals(2000, d.purse());
        village.visitCounter(id, shop, new Random(1), 635);
        village.payVillager(id, 300, Diary.Kind.DELIVERY);
        village.simulateDay(new Random(2));

        assertTrue(d.closed(), "the day is over");
        assertEquals(1, d.day());
        assertEquals(village.villager(id).orElseThrow().purse(), d.purseNow(), "the purse adds up");
        Diary.Entry bought = d.entries().get(0);
        assertEquals(Diary.Kind.BOUGHT, bought.kind());
        assertEquals(635, bought.time());
        assertEquals(shop.id(), bought.shop());
        assertEquals(-50L * bought.units(), bought.cents());
        Diary.Entry paid = d.entries().get(1);
        assertEquals(Diary.Kind.DELIVERY, paid.kind());
        assertTrue(paid.cents() > 0 && paid.cents() < 300, "after tax");
        assertTrue(d.entries().stream().anyMatch(e -> e.kind() == Diary.Kind.TRADE && e.time() == Diary.NIGHT));

        int written = d.entries().size();
        village.simulateDay(new Random(3));
        assertEquals(written, d.entries().size(), "only one day is followed");
        assertSame(d, village.diary(PLAYER).orElseThrow(), "and it can still be read");
    }

    @Test
    void leavingWithoutBuyingIsWrittenDownToo() {
        UUID id = villager(1, "minecraft:nitwit", 2000);
        Shop shop = bakery(5000, 50);
        Diary d = village.follow(PLAYER, id, 600);
        village.visitCounter(id, shop, new Random(1), 610);
        assertEquals(List.of(new Diary.Entry(610, Diary.Kind.TOO_DEAR, BREAD, 0, shop.id(), 0)), d.entries());
        assertTrue(Diary.Kind.TOO_DEAR.leftEmpty() && !Diary.Kind.BOUGHT.leftEmpty() && !Diary.Kind.EXTRAS.leftEmpty());
    }

    @Test
    void aPlayerFollowsOneVillagerAtATimeAndItIsSaved() {
        UUID first = villager(1, "minecraft:nitwit", 2000), second = villager(2, "minecraft:nitwit", 700);
        village.follow(PLAYER, first, 600);
        village.follow(PLAYER, second, 700);
        assertEquals(1, village.diaries().size());
        village.payVillager(second, 100, Diary.Kind.WAGE);

        Village back = Village.restore(village.snapshot(), catalog, Tuning.defaults());
        back.restoreDiaries(village.diaries().stream().map(Diary::snapshot).toList());
        Diary d = back.diary(PLAYER).orElseThrow();
        assertEquals(second, d.villager());
        assertEquals(village.diary(PLAYER).orElseThrow().entries(), d.entries());
        back.payVillager(second, 100, Diary.Kind.WAGE);
        assertEquals(2, d.entries().size(), "still being written");
        assertThrows(IllegalArgumentException.class, () -> village.follow(PLAYER, new UUID(9, 9), 0));
    }

    @Test
    void followingSomeoneChangesNothingInTheVillage() {
        Village other = new Village("test", catalog, Tuning.defaults());
        for (Village v : List.of(village, other)) {
            for (int i = 0; i < 6; i++) {
                v.addVillager(new Villager(new UUID(0, i), catalog.profession("minecraft:nitwit").orElseThrow(), 900));
            }
        }
        village.follow(PLAYER, new UUID(0, 1), 0);
        for (int d = 0; d < 5; d++) {
            village.simulateDay(new Random(d));
            other.simulateDay(new Random(d));
        }
        assertEquals(other.snapshot(), village.snapshot());
    }

    @Test
    void whatTheVillageLacksAndHasTooMuchOf() {
        for (int i = 0; i < 4; i++) villager(i, "minecraft:nitwit", 2000);
        int lacking = village.shortages().get(BREAD);
        assertTrue(lacking >= 4, "nobody has full pantries");
        assertTrue(village.leftovers().isEmpty());

        Shop shop = bakery(50, 1);
        assertEquals(lacking - 1, village.shortages().get(BREAD), "one loaf on sale");
        shop.stock(BREAD, lacking + 9);
        assertFalse(village.shortages().containsKey(BREAD));
        assertEquals(10, village.leftovers().get(BREAD));

        // Any food does for the food need: carrots on sale are left over too, at two a meal.
        Shop greengrocer = new Shop("Greengrocer", "food");
        greengrocer.setPrice("minecraft:carrot", 20);
        greengrocer.stock("minecraft:carrot", 6);
        village.addShop(greengrocer);
        assertEquals(6, village.leftovers().get("minecraft:carrot"));
    }

    @Test
    void theLonjaRemembersWhichWayPricesWent() {
        for (int i = 0; i < 4; i++) villager(i, "minecraft:nitwit", 2000);
        assertEquals(0, village.lonja().trend(BREAD), "no day yet");
        village.simulateDay(new Random(1));
        assertEquals(1, village.lonja().trend(BREAD), "wanted and nobody sells it");
        Village back = Village.restore(village.snapshot(), catalog, Tuning.defaults());
        assertEquals(0, back.lonja().trend(BREAD));
        back.lonja().restoreYesterday(village.lonja().yesterday());
        assertEquals(1, back.lonja().trend(BREAD));
    }
}
