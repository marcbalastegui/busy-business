package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;

import java.util.List;
import java.util.Map;

/**
 * One shop's part of a detailed page (only written when there is an accountant, DESIGN.md 4.9).
 *
 * @param shopName   the shop
 * @param sales      what was sold, per good
 * @param received   what the suppliers brought, per good, and what they failed to bring
 * @param leftover   units left in the storeroom tonight, per good
 * @param spoiled    what went bad tonight, with its value at cost
 * @param unmet      what customers asked for and did not get, and why
 * @param comments   the most repeated customer comments (at most a few)
 * @param reputation the shop's reputation tonight, -100..+100
 */
public record ShopSection(String shopName, List<Sale> sales, List<Received> received, Map<String, Integer> leftover,
                          List<Spoiled> spoiled, List<Unmet> unmet, List<Comment> comments, double reputation) {

    /** "Bread: 11 at 0.50 · Lonja: 0.36". */
    public record Sale(String goodId, int units, long revenue, long averagePrice, long lonjaPrice) {}

    public record Received(String goodId, int units, double missedUnits) {}

    public record Spoiled(String goodId, int units, long valueAtCost) {}

    public record Unmet(String goodId, ShopDayLedger.Missed reason, int customers) {}

    /**
     * "3 villagers complained about the price of bread".
     *
     * @param professionId the customers' profession if they all had the same one, "" otherwise
     */
    public record Comment(ShopDayLedger.Reaction reaction, String goodId, String professionId, int customers) {}
}
