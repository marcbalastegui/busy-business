package io.github.marcbalastegui.busybusiness.core.save;

import java.util.Map;
import java.util.UUID;

/** The school and the library of a village, to save and load. What each one has learnt goes with the person. */
public record EducationState(boolean school, boolean library, long fund, Map<UUID, Long> donors, UUID founder, long earned) {}
