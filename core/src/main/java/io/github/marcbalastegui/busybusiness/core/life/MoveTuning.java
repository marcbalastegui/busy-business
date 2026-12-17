package io.github.marcbalastegui.busybusiness.core.life;

/**
 * Knobs of the exodus (DESIGN.md 6, "Entre aldeas"). ALL PLACEHOLDERS (Claude's proposals of 17 Dec).
 *
 * @param exodusShare  the village empties when this share of its grown-ups left within...
 * @param exodusDays   ...these days
 * @param exodusAdults and only if it had at least these grown-ups: a hamlet just shrinks
 * @param exodusEvery  days between one exodus and the next
 */
public record MoveTuning(double exodusShare, int exodusDays, int exodusAdults, int exodusEvery) {
    public static MoveTuning defaults() { return new MoveTuning(1 / 3.0, 7, 6, 28); }
}
