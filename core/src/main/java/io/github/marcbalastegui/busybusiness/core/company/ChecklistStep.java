package io.github.marcbalastegui.busybusiness.core.company;

/**
 * One line of the agency's checklist (DESIGN.md 3): the tutorial the player carries on paper.
 *
 * @param optional the business works without it (hiring staff)
 */
public record ChecklistStep(Step step, boolean done, boolean optional) {
    public enum Step {
        REGISTERED, BANK_ACCOUNT, PREMISES, SHOP_PLACED, PRICES, GOODS, STAFF;

        /** Translation key ("agency.checklist." + key). */
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
}
