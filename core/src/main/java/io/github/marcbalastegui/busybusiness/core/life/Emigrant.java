package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.save.LifeState;

/**
 * Somebody on the road to another village (DESIGN.md 6, "Entre aldeas"): who they are, with their family ties, and
 * the savings they carry. A child carries nothing.
 */
public record Emigrant(LifeState.PersonState person, long purse) {}
