package io.github.marcbalastegui.busybusiness.core.caravan;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CaravanTest {
    private static final Caravan.Tuning T = Caravan.Tuning.defaults();

    @Test
    void paysWhatGetsThere() {
        assertEquals(Money.emeralds(15), Caravan.pay(12, true, T));
        assertEquals(Money.emeralds(11), Caravan.pay(11, true, T));
        assertEquals(0, Caravan.pay(0, true, T));
        assertEquals(Money.emeralds(6), Caravan.pay(12, false, T));
        assertEquals(Money.emeralds(15), Caravan.pay(12, true, false, T));
        assertEquals(Money.emeralds(15) / 2, Caravan.pay(12, true, true, T), "half if they are led");
        assertEquals(Money.emeralds(3), Caravan.pay(12, false, true, T));
    }

    @Test
    void goesToTheNearestThatIsFarEnough() {
        var near = new Caravan.Place("near", 299, 0);
        var good = new Caravan.Place("good", 0, 300);
        var other = new Caravan.Place("other", 900, 0);
        var far = new Caravan.Place("far", 1201, 0);
        assertEquals("good", Caravan.where(0, 0, List.of(far, other, near, good), T).orElseThrow().name());
        assertTrue(Caravan.where(0, 0, List.of(near, far), T).isEmpty());
    }

    @Test
    void comesOnceEveryThreeDays() {
        for (long village = 0; village < 50; village++) {
            int times = 0;
            for (int day = 0; day < 30; day++) if (Caravan.comesOn(day, village, T)) times++;
            assertEquals(10, times);
        }
    }

    @Test
    void balesFallAndGoBack() {
        int[] load = Caravan.load(T);
        assertEquals(12, Caravan.left(load));
        assertEquals(-1, Caravan.putBack(load, 0, T));
        assertTrue(Caravan.drop(load, 1));
        assertEquals(11, Caravan.left(load));
        assertEquals(1, Caravan.putBack(load, 0, T), "the first with room");
        for (int i = 0; i < 4; i++) assertTrue(Caravan.drop(load, 2));
        assertFalse(Caravan.drop(load, 2));
        assertEquals(2, Caravan.putBack(load, 2, T));
    }

    @Test
    void theAmbushIsInTheMiddle() {
        for (int i = 0; i < 200; i++) {
            double at = Caravan.ambush(new Random(i));
            assertTrue(at >= 0.35 && at <= 0.65);
        }
    }
}
