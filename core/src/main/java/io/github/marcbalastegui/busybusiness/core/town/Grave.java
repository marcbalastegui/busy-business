package io.github.marcbalastegui.busybusiness.core.town;

import java.util.UUID;

/**
 * A grave in the village cemetery (DESIGN.md 6, Marc 17 Dec): name, dates and trade on the stone.
 *
 * @param born  day they were born; before day 0 for somebody who was already grown up when the player came
 * @param trade the profession id they had
 * @param old   whether they died of old age (otherwise, of hunger or killed)
 * @param killed whether somebody or something killed them
 */
public record Grave(UUID who, String name, int born, int died, String trade, boolean old, boolean killed) {
    public Grave(UUID who, String name, int born, int died, String trade, boolean old) { this(who, name, born, died, trade, old, false); }
}
