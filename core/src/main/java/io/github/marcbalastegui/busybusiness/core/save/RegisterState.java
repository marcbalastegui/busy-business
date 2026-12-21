package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/** The defaulters' register: every listing and clearing, with where and when it happened. */
public record RegisterState(List<EventState> events) {
    public record EventState(UUID client, String source, int x, int z, int day, boolean listed) {}
}
