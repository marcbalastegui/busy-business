package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.List;

/**
 * What a passbook line or a bill is for, as a translation key plus arguments, so the game can show it
 * in Spanish, Catalan or English (for example key "bank.entry.rent", args ["Plaza stall"]).
 */
public record Concept(String key, List<String> args) {
    public Concept {
        args = List.copyOf(args);
    }

    public static Concept of(String key, String... args) {
        return new Concept(key, List.of(args));
    }

    @Override
    public String toString() {
        return args.isEmpty() ? key : key + args;
    }
}
