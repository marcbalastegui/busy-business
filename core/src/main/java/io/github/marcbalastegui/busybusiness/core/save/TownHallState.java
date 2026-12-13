package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * What the town hall collects besides land (licence fees, grants given back) and who it put on the register.
 * Plots and their bills are not here yet: they come with the land in the game.
 */
public record TownHallState(List<UUID> otherBills, List<UUID> collectedBills, List<BankState.ListedState> listed) {}
