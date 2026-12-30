package io.github.marcbalastegui.busybusiness.core.saloon;

import io.github.marcbalastegui.busybusiness.core.saloon.CardTable.Move;
import io.github.marcbalastegui.busybusiness.core.sim.CardsScenario;
import io.github.marcbalastegui.busybusiness.core.sim.CardsScenario.Way;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CardTableTest {
    private final CardTuning tuning = CardTuning.defaults();

    private CardTable table(int purse) {
        CardTable t = new CardTable(tuning);
        t.setStack(CardTable.PLAYER, purse);
        return t;
    }

    private static int money(CardTable t) {
        int sum = t.isOver() ? 0 : t.pot();
        for (int i = 0; i < CardTable.SEATS; i++) sum += t.stack(i);
        return sum;
    }

    @Test
    void theHighestCardLeftTakesItAllAndNoMoneyIsMade() {
        Random random = new Random(3);
        for (int game = 0; game < 2000; game++) {
            CardTable t = table(20);
            int all = money(t);
            while (t.canDeal()) {
                t.deal(random);
                Set<Integer> dealt = new HashSet<>();
                for (int i = 0; i < CardTable.SEATS; i++) if (t.isLive(i)) assertTrue(t.card(i) >= 1 && t.card(i) <= 12 && dealt.add(t.card(i)), "one of each");
                for (int moves = 0; !t.isOver(); moves++) {
                    assertTrue(moves < 40, "a hand ends");
                    assertTrue(t.isLive(t.turn()));
                    t.act(t.turn() == CardTable.PLAYER ? Move.values()[random.nextInt(3)] : t.decide());
                    assertEquals(all, money(t));
                }
                int sum = 0;
                for (int i = 0; i < CardTable.SEATS; i++) {
                    sum += t.change(i);
                    assertTrue(t.change(i) >= -4, "nobody loses more than four in a hand");
                    assertTrue(t.stack(i) >= 0);
                    if (t.isLive(i)) assertTrue(t.card(i) <= t.card(t.winner()));
                }
                assertEquals(0, sum);
            }
            assertTrue(t.hand() <= tuning.hands() && t.stack(CardTable.PLAYER) <= 20 + 15);
        }
    }

    @Test
    void whenTheOthersFoldNoCardIsShown() {
        CardTable t = table(9);
        t.deal(new Random(1));
        while (!t.isOver()) t.act(t.turn() == 2 ? Move.RAISE : Move.FOLD);
        assertEquals(2, t.winner());
        assertFalse(t.isShown());
        assertEquals(-1, t.turn());
        assertThrows(IllegalStateException.class, () -> t.act(Move.CALL));
    }

    @Test
    void theBetStopsAtThreeRaisesOrAtThePoorest() {
        CardTable t = table(20);
        t.deal(new Random(1));
        while (!t.isOver()) t.act(Move.RAISE);
        assertTrue(t.isShown());
        for (int i = 0; i < CardTable.SEATS; i++) assertEquals(4, t.staked(i));

        CardTable poor = table(2);
        poor.deal(new Random(1));
        while (!poor.isOver()) poor.act(Move.RAISE);
        for (int i = 0; i < CardTable.SEATS; i++) assertEquals(2, poor.staked(i));

        CardTable last = table(1); // only the ante: nobody can raise
        last.deal(new Random(1));
        assertFalse(last.canRaise());
        while (!last.isOver()) last.act(Move.CALL);
        assertEquals(4, last.pot());
    }

    @Test
    void whoHasNothingLeftIsNotDealtIn() {
        CardTable t = table(20);
        t.setStack(1, 0);
        t.setStack(3, 0);
        t.deal(new Random(1));
        assertTrue(t.isLive(0) && !t.isLive(1) && t.isLive(2) && !t.isLive(3));
        assertEquals(2, t.pot());
        t.leave(new Random(1));
        assertEquals(2, t.winner());
        t.setStack(2, 0);
        assertFalse(t.canDeal(), "nobody to play with");
        assertFalse(table(0).canDeal(), "nothing to play with");
    }

    @Test
    void whoGetsUpLosesWhatIsOnTheTableAndNoMore() {
        Random random = new Random(8);
        for (int i = 0; i < 200; i++) {
            CardTable t = table(20);
            t.deal(random);
            while (!t.isOver() && t.turn() != CardTable.PLAYER) t.act(t.decide());
            int staked = t.staked(CardTable.PLAYER);
            if (t.isOver()) continue;
            t.leave(random);
            assertTrue(t.isOver());
            assertEquals(-staked, t.change(CardTable.PLAYER));
        }
    }

    @Test
    void theyBluffAndGiveThemselvesAwayAsOftenAsSaid() {
        Random random = new Random(4);
        int bad = 0, bluffs = 0, asked = 0, told = 0, honest = 0, strays = 0;
        for (int i = 0; i < 20000; i++) {
            CardTable t = table(20);
            t.deal(random);
            for (int s = 1; s < CardTable.SEATS; s++) {
                if (t.card(s) > tuning.low()) assertFalse(t.isBluffing(s));
                else {
                    bad++;
                    if (t.isBluffing(s)) bluffs++;
                }
            }
            while (!t.isOver()) {
                int s = t.turn();
                boolean seen = t.tells(random);
                if (s == CardTable.PLAYER) assertFalse(seen);
                else if (t.isBluffing(s)) {
                    asked++;
                    if (seen) told++;
                } else {
                    honest++;
                    if (seen) strays++;
                }
                t.act(s == CardTable.PLAYER ? Move.CALL : t.decide());
            }
        }
        assertEquals(tuning.bluffs(), bluffs / (double) bad, 0.02);
        assertEquals(tuning.tells(), told / (double) asked, 0.02);
        assertEquals(tuning.strays(), strays / (double) honest, 0.02);
    }

    @Test
    void eachHasTheirOwnGestureForLife() {
        Map<Tell, Integer> n = new EnumMap<>(Tell.class);
        Random random = new Random(6);
        for (int i = 0; i < 4000; i++) {
            UUID who = new UUID(random.nextLong(), random.nextLong());
            assertEquals(Tell.of(who), Tell.of(who));
            n.merge(Tell.of(who), 1, Integer::sum);
        }
        for (Tell t : Tell.values()) assertEquals(1000, n.get(t), 150);
    }

    @Test
    void readingTheirFacesPaysAndNeverTooMuch() {
        CardsScenario s = new CardsScenario(tuning);
        double calls = s.run(Way.CALLS, 8000, 5).mean(), thinks = s.run(Way.THINKS, 8000, 5).mean(), reads = s.run(Way.READS, 8000, 5).mean();
        assertTrue(calls < -1, "calling everything loses: " + calls);
        assertTrue(reads > thinks + 0.5, "it pays to look at them: " + thinks + ", " + reads);
        assertTrue(reads < 3, "a good shop makes 2.7 a day: " + reads);
        // With faces that say nothing, looking at them is worth nothing.
        CardsScenario blank = new CardsScenario(tuning.withTells(0.3, 0.3));
        assertEquals(blank.run(Way.THINKS, 8000, 5).mean(), blank.run(Way.READS, 8000, 5).mean(), 0.4);
    }
}
