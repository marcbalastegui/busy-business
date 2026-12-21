package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;

import java.util.Locale;
import java.util.UUID;

/**
 * Something the agency did today for a company.
 *
 * @param detail what it is about (a sector, a paper), or ""
 * @param amount cents, 0 if it does not apply
 */
public record AgencyNotice(int day, Kind kind, UUID company, String detail, long amount) {
    public enum Kind {
        REGISTERED, GRANT_PAID, GRANT_KEPT, GRANT_TO_RETURN, LICENCE_BILLED, LICENCE_SUSPENDED, LICENCE_RESTORED,
        SECTOR_ADDED, PAPER_DONE, PAPER_FAILED
    }

    /** As a line for the cash book ("book.notice.agency." + kind, with detail and amount). */
    public Concept toConcept() {
        return Concept.of("book.notice.agency." + kind.name().toLowerCase(Locale.ROOT), detail, Long.toString(amount));
    }

    /** Whether it is worth a line in the cash book (routine billing is not). */
    public boolean worthNoting() {
        return kind != Kind.LICENCE_BILLED && kind != Kind.REGISTERED;
    }
}
