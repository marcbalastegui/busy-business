package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of a village that lives on its own (DESIGN.md 6). ALL PLACEHOLDERS, to be balanced with the simulator.
 *
 * <p>Stores run by villagers:
 * @param secondStoreAt     adults a village needs for a second store
 * @param thirdStoreAt      ...and for a third
 * @param startingTill      money in the till of the stores a village starts with
 * @param openingCost       savings a villager puts in to open one later (they become its first till)
 * @param rentPerWeek       what a store pays the town hall every 7 days
 * @param fullRentAt       adults from which it is the full rent; below, in proportion
 * @param keeperWage        what a keeper takes home each day if the till has it
 * @param wholesaleFactor   producers sell to stores at fair price * this (the same as to the player)
 * @param importFactor      goods nobody makes here cost base value * this...
 * @param foodImportFactor  ...and food from outside, this
 * @param foodImport        meals a day that can come from outside, for any village...
 * @param foodImportPerHead ...and more for each villager
 * @param importEvery       days between carts with goods other than food
 * @param minMarkup         each keeper asks for the fair price times something between this...
 * @param maxMarkup         ...and this, always the same for the same keeper
 * @param minMargin         no keeper sells below what it cost them times this
 * @param foodDays          days of food a keeper likes to have in store
 * @param badDaysToClose    days in a row with nothing to sell and no money to buy until the store closes
 * @param unpaidToClose     weeks of unpaid rent until it closes
 * @param gapDays           days with a store missing before somebody opens one
 * @param urgentGapDays     ...and with nobody selling food at all
 * @param auctionDays       days a store without an heir waits for a buyer
 * @param auctionPrice      the least the town hall takes for it
 *
 * <p>Hunger, in days without food; a day with food takes one off (decided by Marc on 16 Dec):
 * @param failedHarvest     below this harvest, not even the farmers get their own food from the fields
 * @param weakAt            they work worse
 * @param sickAt            they fall ill
 * @param leaveAt           they leave, if they can
 * @param dieAt             they die, only with the player around
 * @param weakWork          share of their work done when weak
 * @param sickWork          ...and when ill
 * @param tiredWork         ...and without a bed
 * @param holdOut           adults who never leave
 * @param fieldHands        a village with fewer farmers than one for this many adults...
 * @param fieldDays         ...during these days sends somebody to the fields
 *
 * <p>Families:
 * @param startingCouples   share of the first villagers who already live with somebody
 * @param coupleChance      chance a day that a single villager finds a partner in the village, or, if there is
 *                          nobody for them, brings one from outside
 * @param newcomerPurse     what somebody who comes to live brings along
 * @param birthChance       chance a day of a child, for a couple with a spare bed and food
 * @param calmDays          days without hunger at home before having a child
 * @param childMeals        meals a child eats a day
 * @param childDays         days until a child is grown up
 * @param maxChildren       children a couple raises at the same time
 * @param minLifespan       days an adult lives, at least...
 * @param maxLifespan       ...and at most
 * @param greyDays          days before the end when their hair goes grey (and they have no more children)
 */
public record LifeTuning(
        int secondStoreAt, int thirdStoreAt, long startingTill, long openingCost, long rentPerWeek, int fullRentAt, long keeperWage,
        double wholesaleFactor, double importFactor, double foodImportFactor, double foodImport, double foodImportPerHead,
        int importEvery, double minMarkup, double maxMarkup, double minMargin, double foodDays,
        int badDaysToClose, int unpaidToClose, int gapDays, int urgentGapDays, int auctionDays, long auctionPrice,
        double failedHarvest, int weakAt, int sickAt, int leaveAt, int dieAt, double weakWork, double sickWork, double tiredWork,
        int holdOut, int fieldHands, int fieldDays,
        double startingCouples, double coupleChance, long newcomerPurse, double birthChance, int calmDays, double childMeals,
        int childDays, int maxChildren,
        int minLifespan, int maxLifespan, int greyDays) {

    public static LifeTuning defaults() {
        return new LifeTuning(10, 26, Money.emeralds(12), Money.emeralds(6), Money.emeralds(5), 12, Money.emeralds(0.6),
                0.60, 0.75, 1.1, 4, 0.2,
                3, 1.0, 1.25, 1.1, 2,
                7, 2, 14, 3, 3, Money.emeralds(4),
                0.2, 2, 4, 6, 10, 0.7, 0.4, 0.8,
                4, 10, 3,
                0.6, 0.03, Money.emeralds(3), 0.04, 7, 0.5,
                14, 2,
                240, 360, 40);
    }
}
