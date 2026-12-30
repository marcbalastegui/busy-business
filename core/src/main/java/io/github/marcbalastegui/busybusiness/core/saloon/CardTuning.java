package io.github.marcbalastegui.busybusiness.core.saloon;

/**
 * Knobs of the card game of the saloon (DESIGN.md 6, the west). The rules and the figures of the table were approved by
 * Marc on 30 Dec; how the neighbours think ({@code raisesFrom}, {@code caution}) is balanced with
 * {@code Simulator cards}. Money here is in whole emeralds: it is what lies on the table.
 *
 * @param cards      the deck: one of each, from 1
 * @param ante       what each puts in to be dealt a card
 * @param raises     how many times the bet can go up in a hand, by one emerald each
 * @param hands      a game
 * @param brings     what each neighbour sits down with
 * @param least      nobody sits down with less than this in their purse
 * @param low        a card up to this one is a bad one
 * @param bluffs     how often they bluff with a bad card
 * @param tells      how often their gesture gives away a bluff, each time it is their turn
 * @param strays     how often they make it without bluffing
 * @param raisesFrom the card they raise with in earnest
 * @param caution    how much better than the price of staying in their chances have to look to them
 */
public record CardTuning(int cards, int ante, int raises, int hands, int brings, int least, int low, double bluffs, double tells,
                         double strays, int raisesFrom, double caution) {
    public CardTuning {
        if (cards < CardTable.SEATS || ante < 1 || raises < 0 || hands < 1) throw new IllegalArgumentException("no game to play");
        if (least < brings || brings < ante) throw new IllegalArgumentException("they bring " + brings + " out of " + least);
    }

    public static CardTuning defaults() {
        return new CardTuning(12, 1, 3, 8, 5, 8, 6, 0.3, 0.8, 0.15, 10, 1.5);
    }

    /** The same game with neighbours whose faces say this. */
    public CardTuning withTells(double tells, double strays) {
        return new CardTuning(cards, ante, raises, hands, brings, least, low, bluffs, tells, strays, raisesFrom, caution);
    }
}
