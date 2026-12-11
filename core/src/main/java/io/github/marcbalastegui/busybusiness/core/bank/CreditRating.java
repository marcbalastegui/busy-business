package io.github.marcbalastegui.busybusiness.core.bank;

/**
 * What a bank thinks of a client (DESIGN.md 4.5). GOOD, NORMAL and BAD are the bank's own history
 * with the client; DEFAULTER means the bank has heard the client is on the defaulters' register.
 */
public enum CreditRating {
    GOOD, NORMAL, BAD, DEFAULTER;

    CreditRating better() {
        return switch (this) {
            case BAD -> NORMAL;
            case NORMAL, GOOD -> GOOD;
            case DEFAULTER -> DEFAULTER;
        };
    }
}
