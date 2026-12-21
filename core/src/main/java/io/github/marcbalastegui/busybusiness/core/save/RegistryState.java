package io.github.marcbalastegui.busybusiness.core.save;

import java.util.Set;

/** The world's company names and who had a company or a grant in which village, to save and load. */
public record RegistryState(Set<String> names, Set<String> companiesByPlayerAndVillage, Set<String> grants) {}
