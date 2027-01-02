package io.github.marcbalastegui.busybusiness.core.life;

import java.util.UUID;

/**
 * Something that happened in the village (DESIGN.md 6): for the chronicle, the rumours and the notices.
 *
 * @param who   the person it happened to
 * @param name  their name, since they may be gone by the time somebody reads it
 * @param other the other person (partner, heir, a parent), or null
 * @param store the store it is about, or null
 */
public record LifeEvent(int day, Kind kind, UUID who, String name, UUID other, UUID store) {
    public enum Kind {
        COUPLE, CAME_TO_LIVE, BORN, GREW_UP, TOOK_TO_THE_FIELDS, FELL_ILL, LEFT, DIED, DIED_OF_OLD_AGE,
        /** Somebody who lived alone lost everything and sleeps rough; and a vagrant who has a home again. */
        HOMELESS, HOUSED,
        STORE_OPENED, STORE_BROKE, STORE_INHERITED, STORE_FOR_SALE, STORE_SOLD, STORE_GONE,
        /** They have learnt all that is taught at the school, or at the library; and with it, they have a better trade. */
        GRADUATED, BETTER_TRADE,
        /**
         * The whole village is leaving today (DESIGN.md 6, "Entre aldeas"): the LEFT that follow go together, in a
         * column. {@code name} is the cause.
         */
        EXODUS
    }
}
